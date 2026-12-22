//! A drivable car: Car of the Fabric version. The server moves it here (there, the driver's own game does), from the keys
//! the driver holds. W: gas, S: brake, A/D: steer, Space: handbrake, and the scroll wheel shifts the gears.
//!
//! It runs on fuel (coal), and it can crash: hitting something hard wears it and damages the parts near where it was hit. A
//! damaged part first hangs loose, then breaks off. It has weight: it follows the slope of the ground, takes off over a
//! crest when it is fast enough, and hitting something sideways, sliding sideways too fast or landing askew rolls it over.
use crate::keys::{block, dice, particle};
use crate::math::{Mat, wrap};
use crate::sync::{CAR, CarState};
use crate::mechanic::{self, Deed};
use crate::{items, roadside, traffic};
use mod_api::{AttachmentType, BlockState, ClipBlock, ClipFluid, EntityPart, EntityRef, GeneralEntityTickEvent, Holder, LevelRef, LivingDeathEvent, MobRef, PlayerRef, ServerHost, SoundSource, Text};
use std::collections::HashMap;
use std::sync::{Mutex, OnceLock};

pub const ID: &str = "jollymod:car";

pub struct Kind {
    pub id: &'static str,
    pub label: &'static str,
    /// Its engine: sounds/car/engine_NAME.ogg.
    pub sound: &'static str,
    /// In blocks per tick, and per tick.
    pub max_speed: f64,
    pub accel: f64,
    /// How much sideways sliding each tick removes (1 = none left).
    pub grip: f64,
    /// Degrees per tick at full lock.
    pub turn: f64,
    /// How often it is the one that drives by (weights).
    pub weight: f64,
    /// Blocks it goes on a full tank.
    pub range: f64,
    pub trim: bool,
    pub seats: usize,
}

const fn kind(id: &'static str, label: &'static str, sound: &'static str, n: [f64; 6], trim: bool, seats: usize) -> Kind {
    Kind { id, label, sound, max_speed: n[0], accel: n[1], grip: n[2], turn: n[3], weight: n[4], range: n[5], trim, seats }
}

// shortcut: Horizon seats every car's riders in the same places (content's passenger_attachments), so the Cybertruck takes 4
pub const KINDS: [Kind; 8] = [
    kind("civic_type_r", "Civic Type R", "i4_turbo", [0.78, 0.018, 0.84, 5.2, 16.0, 2600.0], true, 4),
    kind("trans_am", "Trans Am", "v8_classic", [0.70, 0.015, 0.74, 4.4, 14.0, 1800.0], true, 4),
    kind("cybertruck", "Cybertruck", "electric", [0.74, 0.019, 0.82, 3.8, 14.0, 3200.0], false, 4),
    kind("mustang", "Mustang", "v8", [1.05, 0.025, 0.74, 4.8, 6.0, 2000.0], true, 4),
    kind("gr_supra", "GR Supra", "i6", [1.10, 0.026, 0.78, 5.2, 5.0, 2200.0], true, 2),
    kind("maybach", "Maybach", "v12_lux", [1.00, 0.022, 0.84, 4.0, 4.0, 2000.0], true, 4),
    kind("revuelto", "Revuelto", "v12", [1.55, 0.036, 0.76, 5.2, 1.5, 1500.0], true, 2),
    kind("jesko", "Jesko", "v8_hyper", [1.95, 0.042, 0.74, 5.4, 0.5, 1400.0], true, 2),
];
pub const MUSTANG: i32 = 3;
const MAYBACH: i32 = 5;

/// Each gear's top speed, as a share of the car's, and how hard it pulls (low gears pull hardest).
const GEAR_TOP: [f64; 5] = [0.25, 0.42, 0.6, 0.8, 1.0];
const GEAR_PULL: [f64; 5] = [1.6, 1.3, 1.0, 0.8, 0.65];
const REVERSE_TOP: f64 = 0.3;
/// Sideways grip with the handbrake on: almost none, so the car slides.
const DRIFT_GRIP: f64 = 0.06;

impl Kind {
    pub fn gear_top(&self, gear: i32) -> f64 {
        match gear {
            0 => 0.0,
            ..0 => self.max_speed * REVERSE_TOP,
            _ => self.max_speed * GEAR_TOP[gear.min(5) as usize - 1],
        }
    }

    pub fn by_id(id: &str) -> Option<i32> {
        KINDS.iter().position(|k| k.id == id).map(|i| i as i32)
    }
}

/// The parts that can break off, in the order of the mesh.
pub const PARTS: usize = 14;
pub const FRONT: usize = 0;
pub const REAR: usize = 1;
pub const MIRROR_L: usize = 2;
pub const MIRROR_R: usize = 3;
pub const GLASS: usize = 4;
pub const TRIM: usize = 5;
pub const WHEEL_FL: usize = 6;
pub const WHEEL_FR: usize = 7;
const WHEEL_BR: usize = 9;
pub const HOOD: usize = 10;
pub const TRUNK: usize = 11;
pub const DOOR_L: usize = 12;
pub const DOOR_R: usize = 13;
const WHEELS: i32 = 0b1111 << WHEEL_FL;
/// Where each part is (blocks to the left and forwards of the middle) and how easily it breaks.
const PLACE: [[f64; 3]; PARTS] = [
    [0.0, 2.3, 1.2], [0.0, -2.3, 1.2], [1.0, 0.8, 1.3], [-1.0, 0.8, 1.3], [0.0, 0.3, 0.8], [0.0, -2.0, 0.9], [0.85, 1.4, 0.6], [-0.85, 1.4, 0.6],
    [0.85, -1.4, 0.6], [-0.85, -1.4, 0.6], [0.0, 1.6, 1.2], [0.0, -1.9, 1.2], [0.95, 0.2, 1.0], [-0.95, 0.2, 1.0],
];

pub fn gone(lost: i32, part: usize) -> bool {
    lost & 1 << part != 0
}

pub fn loose(lost: i32, part: usize) -> bool {
    lost & 1 << (part + PARTS) != 0
}

pub fn is_wheel(part: usize) -> bool {
    (WHEEL_FL..=WHEEL_BR).contains(&part)
}

/// `lost` with one more part broken off, and what is mounted on it: a door's mirror, the wing on the trunk.
fn break_off(lost: i32, part: usize, kind: i32) -> i32 {
    let lost = lost & !(1 << (part + PARTS)) | 1 << part;
    match part {
        DOOR_L => break_off(lost, MIRROR_L, kind),
        DOOR_R => break_off(lost, MIRROR_R, kind),
        TRUNK if KINDS[kind as usize].trim && kind != MAYBACH => break_off(lost, TRIM, kind),
        _ => lost,
    }
}

impl CarState {
    /// Too broken to drive: worn out, or a wheel came off.
    pub fn wrecked(&self) -> bool {
        self.wear >= 1.0 || self.lost & WHEELS != 0
    }

    /// On its side or its roof: no driving like that.
    pub fn overturned(&self) -> bool {
        wrap(self.flip).abs() > 50.0 || self.nose.abs() > 60.0
    }
}

/// How much the body must rise for its lowest corner to rest on the ground. Leaning with a slope needs none.
pub fn lift(flip: f32, nose: f32) -> f32 {
    let over = |a: f32| (wrap(a).abs() - 30.0).max(0.0) / 150.0;
    let most = over(flip).max(over(nose));
    if most == 0.0 {
        return 0.0;
    }
    let lean = Mat::ONE.translate(0.0, 0.7, 0.0).x(-nose.to_radians()).z(flip.to_radians()).translate(0.0, -0.7, 0.0);
    let low = (0..8).map(|i| {
        let pick = |bit: i32, a: f32, b: f32| if i & bit == 0 { a } else { b };
        lean.point([pick(1, 0.95, -0.95), pick(2, 0.05, 1.3), pick(4, 2.1, -2.1)])[1]
    });
    -low.fold(0.0, f32::min) * (most * 6.0).min(1.0)
}

/// What the server remembers of a car between ticks, besides what everybody sees.
#[derive(Clone)]
pub struct Run {
    pub velocity: [f64; 3],
    /// How it moved over the ground in the last tick.
    pub moved: [f64; 3],
    flip_speed: f32,
    nose_speed: f32,
    ground_flip: f32,
    ground_nose: f32,
    ground_ride: f32,
    /// Turning on its own after a hit (degrees per tick).
    spin: f64,
    /// How fast it goes up or down with the ground: what it takes off with.
    climb: f64,
    air_ticks: u32,
    bounce_ticks: u32,
    cooldown: u32,
    damage: [f32; PARTS],
    /// Punched: at 40 it becomes an item again.
    punched: f32,
    told_empty: bool,
    told_over: bool,
    pub age: u32,
    /// A player drove it in the last tick.
    driven: bool,
    /// The villager who drives it, if one does.
    pub bot: traffic::Bot,
}

static RUN: AttachmentType<Run> = AttachmentType {
    namespace: "jollymod",
    name: "car_run",
    default: || Run {
        velocity: [0.0; 3], moved: [0.0; 3], flip_speed: 0.0, nose_speed: 0.0, ground_flip: 0.0, ground_nose: 0.0, ground_ride: 0.0, spin: 0.0, climb: 0.0,
        air_ticks: 0, bounce_ticks: 0, cooldown: 0, damage: [0.0; PARTS], punched: 0.0, told_empty: false, told_over: false, age: 0, driven: false, bot: traffic::Bot::default(),
    },
    codec: None,
    copy_on_death: false,
    sync: false,
};

pub fn run(host: &mut dyn ServerHost, car: EntityRef) -> Option<Run> {
    RUN.get(host, Holder::Entity(car.id())).ok()
}

pub fn state(host: &mut dyn ServerHost, car: EntityRef) -> Option<CarState> {
    CAR.get_existing(host, Holder::Entity(car.id())).ok().flatten()
}

fn keep(host: &mut dyn ServerHost, car: EntityRef, state: CarState, run: Run) {
    // an attachment that cannot be stored belongs to a car that is gone
    let _ = CAR.set(host, Holder::Entity(car.id()), state);
    let _ = RUN.set(host, Holder::Entity(car.id()), run);
}

/// Gives a new car's driver something to go by.
pub fn remember(host: &mut dyn ServerHost, car: EntityRef, bot: traffic::Bot) {
    if let Some(r) = run(host, car) {
        let _ = RUN.set(host, Holder::Entity(car.id()), Run { bot, ..r });
    }
}

/// A repaired car has forgotten the blows it took.
pub fn mend(host: &mut dyn ServerHost, car: EntityRef) {
    if let Some(r) = run(host, car) {
        let _ = RUN.set(host, Holder::Entity(car.id()), Run { damage: [0.0; PARTS], ..r });
    }
}

/// What is destroyed is on nobody's list any more.
pub fn died(host: &mut dyn ServerHost, event: &LivingDeathEvent<'_>) {
    if event.kind != ID {
        return;
    }
    if let Some(deed) = host.entity(event.entity as u32).and_then(|car| mechanic::deed(host, car)) {
        mechanic::forget(host, deed.id);
    }
}

/// The keys each player holds, as the server last heard: vanilla's `Input` flags.
#[derive(Clone, Copy, Default)]
struct Keys(i32);

impl Keys {
    fn has(self, bit: i32) -> bool {
        self.0 & bit != 0
    }
}
const FORWARD: i32 = 1;
const BACKWARD: i32 = 2;
const LEFT: i32 = 4;
const RIGHT: i32 = 8;
const JUMP: i32 = 16;
const SNEAK: i32 = 32;

fn keys() -> &'static Mutex<HashMap<u128, i32>> {
    static KEYS: OnceLock<Mutex<HashMap<u128, i32>>> = OnceLock::new();
    KEYS.get_or_init(Default::default)
}

pub fn hold_keys(player: u128, flags: i32) {
    keys().lock().unwrap().insert(player, flags);
    if flags & JUMP != 0 {
        TAPPED.lock().unwrap().push((player, 4));
    }
}

/// Who pressed the handbrake, and for how many ticks it still holds: a short tap must not get lost between two ticks.
static TAPPED: Mutex<Vec<(u128, u32)>> = Mutex::new(Vec::new());

/// Punches at cars since their last tick (the damage hook cannot change them itself): car, by whom, damage.
fn punches() -> &'static Mutex<Vec<(u32, u32, f32)>> {
    static PUNCHES: OnceLock<Mutex<Vec<(u32, u32, f32)>>> = OnceLock::new();
    PUNCHES.get_or_init(Default::default)
}

pub fn punch(car: u32, by: u32, damage: f32) {
    punches().lock().unwrap().push((car, by, damage));
}

/// Players by the entity they are, to tell who sits in a car.
pub fn player_of(host: &dyn ServerHost, entity: EntityRef) -> Option<PlayerRef> {
    host.players().server_players().into_iter().find(|p| p.entity() == entity)
}

/// Puts a car somewhere.
pub fn spawn(host: &mut dyn ServerHost, level: LevelRef, at: [f64; 3], yaw: f32, state: CarState) -> Option<EntityRef> {
    let car = level.spawn_mob(host, ID, at, mod_api::SpawnReason::Event)?;
    car.set_rotation(host, yaw, 0.0);
    let _ = car.set_body_yaw(host, yaw);
    let _ = CAR.set(host, Holder::Entity(car.id()), state);
    settle(host, car);
    if state.traffic {
        car.set_saved(host, false);
    }
    Some(car)
}

/// A car has no will of its own.
fn settle(host: &mut dyn ServerHost, car: EntityRef) {
    let mob = MobRef::new(car);
    mob.set_no_ai(host, true);
    mob.set_persistence_required(host);
    car.set_no_gravity(host, true);
}

/// Small things a car drives straight through and breaks: plants, bamboo, cactus, cobwebs. Not crops, which somebody planted.
fn breakable(name: &str) -> bool {
    const ALSO: [&str; 22] = [
        "bamboo", "bamboo_sapling", "cactus", "cactus_flower", "sugar_cane", "sweet_berry_bush", "cobweb", "pointed_dripstone", "dead_bush", "big_dripleaf", "big_dripleaf_stem", "small_dripleaf",
        "sea_pickle", "brown_mushroom", "red_mushroom", "glow_lichen", "scaffolding", "short_grass", "tall_grass", "fern", "large_fern", "bush",
    ];
    const FLOWERS: [&str; 24] = [
        "dandelion", "poppy", "blue_orchid", "allium", "azure_bluet", "red_tulip", "orange_tulip", "white_tulip", "pink_tulip", "oxeye_daisy", "cornflower", "lily_of_the_valley",
        "sunflower", "lilac", "rose_bush", "peony", "pink_petals", "wildflowers", "leaf_litter", "firefly_bush", "short_dry_grass", "tall_dry_grass", "vine", "torchflower",
    ];
    let name = name.strip_prefix("minecraft:").unwrap_or(name);
    ALSO.contains(&name) || FLOWERS.contains(&name) || name.ends_with("_sapling") || name.starts_with("potted_") || name.ends_with("_leaves")
}

fn grown(b: [[f64; 3]; 2], side: f64, up: f64) -> [f64; 6] {
    [b[0][0] - side, b[0][1] - up, b[0][2] - side, b[1][0] + side, b[1][1] + up, b[1][2] + side]
}

fn shifted(b: [f64; 6], by: [f64; 3]) -> [f64; 6] {
    std::array::from_fn(|i| b[i] + by[i % 3])
}

fn meets(a: &[f64; 6], b: &[f64; 6]) -> bool {
    (0..3).all(|k| a[k] < b[k + 3] && a[k + 3] > b[k])
}

/// The other cars in a box.
pub fn cars_in(host: &dyn ServerHost, level: LevelRef, car: EntityRef, b: [f64; 6]) -> Vec<EntityRef> {
    let all = level.entities_in(host, [b[0], b[1], b[2]], [b[3], b[4], b[5]]).unwrap_or_default();
    all.into_iter().filter(|&e| e != car && e.kind(host).is_some_and(|k| k.id(host) == ID)).collect()
}

/// One tick of one car, with everything about it at hand.
struct Tick<'a> {
    host: &'a mut dyn ServerHost,
    car: EntityRef,
    level: LevelRef,
    c: CarState,
    r: Run,
    yaw: f32,
    at: [f64; 3],
}

pub struct CarPart;

#[mod_api::horizon_part]
impl EntityPart for CarPart {
    fn general_entity_tick(&self, host: &mut dyn ServerHost, event: &mut GeneralEntityTickEvent<'_>) {
        let car = event.entity;
        let (Some(level), Some(at), Some([yaw, _])) = (car.level(host), car.position(host), car.rotation(host)) else { return };
        let holder = Holder::Entity(car.id());
        let (Ok(mut c), Ok(r)) = (CAR.get(host, holder), RUN.get(host, holder)) else { return };
        if r.age == 0 {
            settle(host, car); // these two are not saved with it
            if c.kind < 0 {
                // somebody left it here: part of a tank, a few dents
                c.kind = pick();
                c.fuel = 0.2 + dice() as f32 * 0.5;
                c.wear = dice() as f32 * 0.3;
            }
        }
        c.kind = c.kind.clamp(0, KINDS.len() as i32 - 1);
        let mut tick = Tick { host, car, level, c, r, yaw, at };
        if tick.all() {
            let Tick { c, r, .. } = tick;
            keep(host, car, c, r);
        }
    }
}

/// One of the cars, the common ones more often.
pub fn pick() -> i32 {
    let sum: f64 = KINDS.iter().map(|k| k.weight).sum();
    let mut left = dice() * sum;
    KINDS.iter().position(|k| { left -= k.weight; left < 0.0 }).unwrap_or(0) as i32
}

impl Tick<'_> {
    fn kind(&self) -> &'static Kind {
        &KINDS[self.c.kind as usize]
    }

    fn chance(&mut self) -> f64 {
        dice()
    }

    fn sound(&mut self, name: &str, volume: f32, pitch: f32) {
        self.level.play_sound(self.host, name, self.at, SoundSource::Neutral, volume, pitch);
    }

    /// The directions it faces and to its left.
    fn axes(&self) -> ([f64; 2], [f64; 2]) {
        let (s, c) = (self.yaw as f64).to_radians().sin_cos();
        ([-s, c], [c, s])
    }

    fn bounds(&self) -> [f64; 6] {
        self.car.bounding_box(self.host).map_or([0.0; 6], |b| grown(b, 0.0, 0.0))
    }

    /// Everything a car does in a tick; false when it is gone.
    fn all(&mut self) -> bool {
        self.r.age += 1;
        self.r.cooldown = self.r.cooldown.saturating_sub(1);
        self.r.punched = (self.r.punched - 1.0).max(0.0);
        let deed = mechanic::deed(self.host, self.car);
        if deed.is_some_and(|d| !mechanic::current(self.host, &d)) {
            // the mechanic has fetched it since
            self.car.eject_passengers(self.host);
            self.car.discard(self.host);
            return false;
        }
        if !self.punched(deed) {
            return false;
        }
        let riders = self.car.passengers(self.host).unwrap_or_default();
        let driver = riders.first().copied();
        let player = driver.and_then(|d| player_of(self.host, d));
        if player.is_some() && self.c.traffic {
            self.c.traffic = false; // somebody's now
            self.c.police = 0;
            self.car.set_saved(self.host, true);
        }
        if let Some(player) = player.filter(|_| deed.is_none()) {
            mechanic::sign(self.host, self.car, Deed::new(player.uuid())); // whoever drives it first owns it
        }
        let driven = player.is_some();
        if self.r.age == 1 || driven != self.r.driven || self.r.age % if driven { 100 } else { 400 } == 0 {
            mechanic::update(self.host, self.car, &self.c);
        }
        self.r.driven = driven;
        if self.c.traffic && self.r.age % 200 == 0 && riders.is_empty() && !traffic::somebody_near(self.host, self.level, self.at, 40.0) {
            self.car.discard(self.host);
            return false;
        }
        let tapped = player.is_some_and(|p| TAPPED.lock().unwrap().iter().any(|t| t.0 == p.uuid()));
        let mut held = Keys(player.map_or(0, |p| keys().lock().unwrap().get(&p.uuid()).copied().unwrap_or(0)) | if tapped { JUMP } else { 0 });
        let mut steer = held.has(LEFT) as i32 as f64 - held.has(RIGHT) as i32 as f64;
        if let (None, Some(villager)) = (player, driver) {
            let Some(does) = traffic::drive(self.host, self.level, self.car, villager, &mut self.c, &mut self.r, self.at, self.yaw) else { return false };
            steer = does.steer;
            held = Keys(if does.gas { FORWARD } else { 0 } | if does.brake { BACKWARD } else { 0 });
        }
        self.drive(held, steer, riders.is_empty());
        self.body(held, player);
        self.over_the_ground(driver, player);
        true
    }

    /// Its punches; false when it broke into an item.
    fn punched(&mut self, deed: Option<Deed>) -> bool {
        let mut all = punches().lock().unwrap();
        let mine: Vec<_> = all.extract_if(.., |p| p.0 == self.car.id()).collect();
        drop(all);
        self.r.punched += mine.iter().map(|p| p.2).sum::<f32>() * 2.5;
        // in creative mode one punch does it, and it leaves no item
        let at_once = mine.iter().any(|p| self.host.entity(p.1).and_then(|e| player_of(self.host, e)).is_some_and(|p| p.is_creative(self.host) == Some(true)));
        if self.r.punched <= 40.0 && !at_once || roadside::locked(self.car) {
            return true;
        }
        self.car.eject_passengers(self.host);
        if let Some(deed) = deed {
            mechanic::forget(self.host, deed.id);
        }
        if !at_once {
            let [x, y, z] = self.at;
            let _ = self.level.spawn_item(self.host, x, y + 0.5, z, items::car_stack(&self.c, deed), 10);
        }
        self.car.discard(self.host);
        false
    }

    /// On the ground, or just over the next step down of a slope: the springs reach that far.
    fn touches_ground(&self) -> bool {
        let v = self.r.velocity;
        let down = -0.1 - 0.12 * v[0].hypot(v[2]).min(1.5);
        self.car.on_ground(self.host).unwrap_or(false) || self.level.has_collisions(self.host, shifted(self.bounds(), [0.0, down, 0.0])).unwrap_or(false)
    }

    fn drive(&mut self, held: Keys, steer: f64, empty: bool) {
        let k = self.kind();
        let (forward, side) = self.axes();
        let v = self.r.velocity;
        let (mut speed, mut slide) = (v[0] * forward[0] + v[2] * forward[1], v[0] * side[0] + v[2] * side[1]);
        if empty && !self.c.tumbling && self.r.age > 20 && v == [0.0; 3] && self.r.spin == 0.0 && self.r.climb == 0.0 && self.r.age % 20 != 0 {
            return; // parked: it only looks now and then whether the ground is still there
        }
        let (gas, brake, handbrake) = (held.has(FORWARD), held.has(BACKWARD), held.has(JUMP));
        let gear = self.c.gear;
        let health = 1.0 - 0.4 * ((self.c.wear as f64 - 0.3) / 0.7).clamp(0.0, 1.0); // a worn engine is weaker
        let (top, accel) = (k.gear_top(gear) * health, k.accel * health);
        let bent = (self.c.lost >> PARTS & WHEELS).count_ones() as f64;
        let (power, over) = (self.c.fuel > 0.0 && !self.c.wrecked(), self.c.overturned());
        let grounded = self.touches_ground();
        self.r.air_ticks = if grounded { 0 } else { self.r.air_ticks + 1 };
        let mut turned = 0.0;
        if self.r.bounce_ticks > 0 {
            // bouncing back off a wall or a car: it rolls back, slowing, whatever the pedals say
            self.r.bounce_ticks -= 1;
            speed *= 0.86;
            slide *= 0.86;
        } else if self.c.tumbling && self.r.air_ticks < 4 {
            // it grinds along on its side or roof
            let drag = if over { 0.93 } else { 0.96 };
            speed *= drag;
            slide *= drag;
        } else if self.r.air_ticks < 4 {
            if gas && !brake && power && gear != 0 {
                let dir = if gear > 0 { 1.0 } else { -1.0 };
                let mut along = speed * dir;
                if along < 0.0 {
                    along = (along + k.accel * 3.0).min(0.0); // still rolling the other way: that stops it first
                } else if along < top {
                    let pull = if gear > 0 { GEAR_PULL[gear as usize - 1] } else { 1.0 };
                    along = (along + accel * pull * (1.0 - (along / top).powi(2)).max(0.15)).min(top);
                }
                speed = along * dir;
            } else if brake && !gas {
                speed = speed.signum() * (speed.abs() - k.accel * 3.0).max(0.0);
            } else {
                speed *= if gear == 0 || !power { 0.985 } else { 0.97 }; // rolling to a stop; in gear the engine holds it back
                if speed.abs() < 0.003 {
                    speed = 0.0;
                }
            }
            // too fast for the gear it is in (shifted down): the engine brakes it down to that gear's top speed
            if power && gear > 0 && speed > top {
                speed = (speed - k.accel * 1.5).max(top);
            }
            if power && gear < 0 && speed < -top {
                speed = (speed + k.accel * 1.5).min(-top);
            }
            // the handbrake locks the back wheels: it brakes (less than the foot brake), and they slide
            if handbrake {
                speed = speed.signum() * (speed.abs() - k.accel * 1.4).max(0.0);
            }
            speed = speed.clamp(-k.max_speed * REVERSE_TOP, k.max_speed);
            // steering needs the car to roll; it turns less at top speed, and the handbrake swings the back out
            if steer != 0.0 && speed != 0.0 {
                let rolling = (speed.abs() / 0.2).min(1.0);
                turned = -steer * k.turn * rolling / (1.0 + speed.abs() * 0.5) * if handbrake { 1.6 } else { 1.0 } * speed.signum();
            }
            for part in (WHEEL_FL..=WHEEL_BR).filter(|&p| loose(self.c.lost, p)) {
                // a bent wheel pulls the car to its side
                turned -= PLACE[part][0].signum() * if part <= WHEEL_FR { 0.5 } else { 0.2 } * (speed / 0.3).clamp(-1.0, 1.0);
            }
            let before = slide;
            slide *= 1.0 - if handbrake { DRIFT_GRIP } else { k.grip * (1.0 - 0.1 * bent) };
            // the tyres bite while it still slides sideways fast: that trips it, and it rolls the way it was sliding
            if before.abs() - slide.abs() > 0.62 {
                self.tumble(-before * 16.0, 0.0);
                self.r.climb = 0.08 + before.abs() * 0.22;
                slide = before * 0.7;
            }
        } else {
            speed *= 0.995; // in the air: keep going, no grip to steer with
            slide *= 0.995;
        }
        // on the ground it goes up and down with the land, and leaves it where the land falls away faster than the car does
        let up = if grounded { self.r.climb - 0.08 } else { (v[1] - 0.08) * 0.98 };
        if self.r.spin.abs() > 0.2 {
            turned += self.r.spin;
            self.r.spin *= if grounded { 0.88 } else { 0.98 };
        } else {
            self.r.spin = 0.0;
        }
        if self.car.is_in_water(self.host).unwrap_or(false) {
            speed *= 0.7;
            slide *= 0.7;
        }
        let lock = if steer != 0.0 { steer * 30.0 / (1.0 + speed.abs() * 0.5) } else { 0.0 };
        self.c.steer += (lock as f32 - self.c.steer) * 0.4;
        if self.c.steer.abs() < 0.5 && lock == 0.0 {
            self.c.steer = 0.0;
        }

        self.yaw = wrap(self.yaw + turned as f32);
        // the velocity keeps its direction when the car turns: grip then pulls it round, which is what makes it slide
        let motion = [forward[0] * speed + side[0] * slide, up, forward[1] * speed + side[1] * slide];
        if turned != 0.0 {
            self.car.set_rotation(self.host, self.yaw, 0.0);
            let _ = self.car.set_body_yaw(self.host, self.yaw);
            self.car.set_head_yaw(self.host, self.yaw);
        }
        self.advance(motion, grounded);
    }

    /// Moves it, and works out what it ran into.
    fn advance(&mut self, motion: [f64; 3], grounded: bool) {
        let flat = motion[0].hypot(motion[2]);
        let before = self.at;
        if flat > 0.05 {
            self.clear_plants(motion);
        }
        // in pieces of half a block: the game climbs only the first step in the way, so at speed a slope would count as a wall
        let mut left = motion;
        let mut other = None;
        // the game moves no car that a mob sits in, so they get out for as long as that takes
        let mobs: Vec<EntityRef> = self.car.passengers(self.host).unwrap_or_default().into_iter().filter(|&p| player_of(self.host, p).is_none()).collect();
        for m in &mobs {
            m.stop_riding(self.host);
        }
        for _ in 0..12 {
            let rest = left[0].hypot(left[2]);
            let share = if rest > 0.5 { 0.5 / rest } else { 1.0 };
            let piece = left.map(|d| d * share);
            if flat > 1e-3 {
                let ahead = shifted(self.bounds(), [piece[0], 0.05, piece[2]]);
                let apart = self.bounds();
                other = cars_in(self.host, self.level, self.car, ahead)
                    .into_iter()
                    .find(|&o| o.bounding_box(self.host).is_some_and(|b| !meets(&apart, &grown(b, 0.0, 0.0)) && meets(&ahead, &grown(b, 0.0, 0.0))));
            }
            if other.is_some() {
                break;
            }
            let from = self.car.position(self.host).unwrap_or(self.at);
            self.car.move_self(self.host, piece);
            let now = self.car.position(self.host).unwrap_or(from);
            let went = [now[0] - from[0], now[1] - from[1], now[2] - from[2]];
            left = [left[0] - went[0], left[1] - piece[1], left[2] - went[2]];
            if left[0].hypot(left[2]) < 1e-3 || went[0].hypot(went[2]) < 0.02 {
                break;
            }
        }
        for m in mobs {
            m.start_riding(self.host, self.car, true);
        }
        self.at = self.car.position(self.host).unwrap_or(self.at);
        let went: [f64; 3] = std::array::from_fn(|k| self.at[k] - before[k]);
        self.r.moved = [went[0], 0.0, went[2]];
        let touches = self.touches_ground();
        let mut velocity = motion;
        if touches && self.r.air_ticks > 2 && motion[1] < -0.2 {
            // landing: the springs throw it up again, and a hard one bends what is under it
            self.r.climb = -motion[1] * 0.38 + 0.08;
            if motion[1] < -0.85 {
                let (forward, _) = self.axes();
                self.crash((-motion[1] - 0.5) * 0.9, forward, [forward[0] * 0.8, forward[1] * 0.8]);
            }
        } else if touches {
            // one step up counts as a slope, no steeper than the car is fast
            let most = flat * 0.55;
            self.r.climb += (went[1].clamp(-most, most) - self.r.climb) * 0.45;
            if self.r.climb.abs() < 1e-3 {
                self.r.climb = 0.0;
            }
        } else {
            self.r.climb = 0.0;
        }
        if grounded && touches && flat == 0.0 {
            velocity[1] = 0.0;
        }
        // an axis it was stopped on loses all its speed, however far it still got this tick (a scrape keeps the other one)
        let stopped = |k: usize| if other.is_some() || (motion[k] - went[k]).abs() > 1e-3 { motion[k] } else { 0.0 };
        let into = [stopped(0), stopped(2)];
        let blocked = other.is_some() || self.car.horizontal_collision(self.host).unwrap_or(false) && into[0].hypot(into[1]) > 1e-3;
        if blocked {
            velocity = self.hit(motion, into, other);
        }
        self.r.velocity = velocity;
    }

    /// It ran into something: how it goes on from there.
    fn hit(&mut self, motion: [f64; 3], into: [f64; 2], other: Option<EntityRef>) -> [f64; 3] {
        let after = [motion[0] - into[0], motion[2] - into[1]];
        let impact = motion[0].hypot(motion[2]) - after[0].hypot(after[1]);
        let deep = into[0].hypot(into[1]).max(1e-6);
        let toward = [into[0] / deep, into[1] / deep];
        // it bounces back off it, farther the harder it hit (a scrape along a wall just slows it)
        let mut velocity = if impact > 0.12 {
            self.r.bounce_ticks = 10;
            let back = -(impact * 0.5 + 0.08).min(0.6);
            [after[0] * 0.5 + toward[0] * back, motion[1], after[1] * 0.5 + toward[1] * back]
        } else {
            [after[0] * 0.3, motion[1], after[1] * 0.3]
        };
        if impact <= 0.25 || self.r.cooldown > 0 {
            return velocity;
        }
        self.r.cooldown = 10;
        let flat = motion[0].hypot(motion[2]);
        let dir = [motion[0] / flat, motion[2] / flat];
        let at = self.touching(dir, other);
        self.crash(impact, dir, at);
        let (_, side) = self.axes();
        // a hit on its side tips it over what it hit, a very hard one on the nose lifts its tail; off the middle it spins
        let sideways = (toward[0] * side[0] + toward[1] * side[1]) * impact;
        if sideways.abs() > 0.5 {
            self.tumble(-sideways * 17.0, 0.0);
        } else if impact > 1.15 {
            self.tumble(0.0, -impact * 7.0);
        }
        if sideways.abs() > 0.5 || impact > 1.15 {
            velocity[1] += 0.12 + impact * 0.14;
            self.r.climb = velocity[1] + 0.08;
        }
        self.r.spin += ((at[1] * dir[0] - at[0] * dir[1]) * impact * 9.0).clamp(-14.0, 14.0);
        if let Some(other) = other {
            self.run_into(other, impact, dir, at);
        }
        velocity
    }

    /// The other car's share of a crash: it is shoved off, spins when hit off its middle, and rolls over when hit hard in the side.
    fn run_into(&mut self, other: EntityRef, impact: f64, dir: [f64; 2], at: [f64; 2]) {
        let holder = Holder::Entity(other.id());
        let (Ok(c), Ok(r)) = (CAR.get(self.host, holder), RUN.get(self.host, holder)) else { return };
        let (Some(place), Some([yaw, _])) = (other.position(self.host), other.rotation(self.host)) else { return };
        if c.kind < 0 {
            return; // it has not ticked yet
        }
        let mine = self.at;
        let mut victim = Tick { host: &mut *self.host, car: other, level: self.level, c, r, yaw, at: place };
        let there = [at[0] + mine[0] - place[0], at[1] + mine[2] - place[2]];
        victim.crash(impact * 0.8, [-dir[0], -dir[1]], there);
        let (_, side) = victim.axes();
        let sideways = (dir[0] * side[0] + dir[1] * side[1]) * impact;
        let rolls = sideways.abs() > 0.65;
        let push = (impact * 0.65).min(1.2);
        let v = &mut victim.r.velocity;
        *v = [v[0] + dir[0] * push, v[1] + if rolls { 0.12 + impact * 0.12 } else { 0.03 }, v[2] + dir[1] * push];
        if rolls {
            victim.r.climb = v[1] + 0.08;
            victim.tumble(-sideways * 15.0, 0.0);
        }
        victim.r.spin += ((there[0] * dir[1] - there[1] * dir[0]) * impact * 9.0).clamp(-14.0, 14.0);
        victim.r.bounce_ticks = 0;
        victim.r.cooldown = 8;
        let Tick { c, r, .. } = victim;
        keep(self.host, other, c, r);
        traffic::crashed(self.host, self.level, self.car, other, &mut self.r, impact);
    }

    /// The middle of what it touches in a direction, from the middle of the car: a wall's edge at one corner, or all of its front.
    fn touching(&self, dir: [f64; 2], other: Option<EntityRef>) -> [f64; 2] {
        let mut b = shifted(self.bounds(), [dir[0] * 0.15, 0.0, dir[1] * 0.15]);
        b[1] += 0.05;
        let all = match other {
            Some(o) => o.bounding_box(self.host).map(|b| grown(b, 0.3, 0.0)).into_iter().collect(),
            None => self.level.collision_boxes(self.host, b).unwrap_or_default(),
        };
        let (mut sum, mut weight) = ([0.0; 2], 0.0);
        for one in all.iter().filter(|one| meets(one, &b)) {
            let span: [[f64; 2]; 3] = std::array::from_fn(|k| [one[k].max(b[k]), one[k + 3].min(b[k + 3])]);
            let size: f64 = span.iter().map(|s| s[1] - s[0]).product();
            sum = [sum[0] + (span[0][0] + span[0][1]) / 2.0 * size, sum[1] + (span[2][0] + span[2][1]) / 2.0 * size];
            weight += size;
        }
        if weight < 1e-6 { dir } else { [sum[0] / weight - self.at[0], sum[1] / weight - self.at[2]] }
    }

    /// A crash. `impact`: how much speed it lost; `from`: towards what it hit; `hit`: where, from the middle of the car. Wears
    /// the car, bends and breaks off the parts around there, and hurts whoever is inside a little on a hard one.
    fn crash(&mut self, impact: f64, from: [f64; 2], hit: [f64; 2]) {
        if impact < 0.25 || roadside::locked(self.car) {
            return;
        }
        let (forward, left) = self.axes();
        // the box that hits things is square and the body longer than wide, so what touches the box is stretched onto the body
        let along = |axis: [f64; 2]| (hit[0] * axis[0] + hit[1] * axis[1]).clamp(-1.0, 1.0);
        let (f, s) = (along(forward) * 2.3, along(left) * 0.95);
        let was_wrecked = self.c.wrecked();
        self.c.wear = (self.c.wear + ((impact - 0.2) * 0.45) as f32).min(1.0);
        let before = self.c.lost;
        let reach = 0.8 + impact * 0.7;
        for (part, [x, z, weak]) in PLACE.into_iter().enumerate() {
            if gone(self.c.lost, part) || part == TRIM && !self.kind().trim {
                continue;
            }
            let z = if part == TRIM && self.c.kind == MAYBACH { 2.3 } else { z }; // the Maybach's trim is the star on its nose
            let near = (-((s - x).powi(2) + (f - z).powi(2)) / (reach * reach)).exp();
            if loose(self.c.lost, part) {
                self.r.damage[part] = self.r.damage[part].max(0.4);
            }
            self.r.damage[part] += ((impact - 0.2) * 1.6 * weak * near * (0.85 + self.chance() * 0.3)) as f32;
            if self.r.damage[part] >= 1.0 {
                self.c.lost = break_off(self.c.lost, part, self.c.kind);
            } else if self.r.damage[part] >= 0.4 && part != GLASS {
                self.c.lost |= 1 << (part + PARTS);
            }
        }
        let loud = impact.clamp(0.4, 1.5) as f32;
        self.sound("minecraft:entity.zombie.attack_iron_door", loud, 0.75);
        if impact > 0.8 {
            self.sound("minecraft:block.anvil.land", loud * 0.6, 0.6);
        }
        let [x, y, z] = self.at;
        if self.c.lost & !before & 1 << GLASS != 0 {
            self.sound("minecraft:block.glass.break", 1.2, 0.9);
        }
        let sparks = particle("crit");
        self.level.send_particles(self.host, &sparks, None, [x + from[0], y + 0.6, z + from[1]], [0.4, 0.3, 0.4], 0.3, (impact * 20.0) as i32);
        // a part that comes off goes to pieces
        let broken = (self.c.lost & !before & ((1 << PARTS) - 1)).count_ones() as i32;
        if broken > 0 {
            let iron = block(self.host, "minecraft:iron_block");
            self.level.send_particles(self.host, &particle("block"), iron, [x + hit[0], y + 0.6, z + hit[1]], [0.4, 0.3, 0.4], 0.2, broken * 12);
        }
        let riders = self.car.passengers(self.host).unwrap_or_default();
        if impact > 0.7 {
            for &rider in &riders {
                rider.hurt(self.host, "minecraft:fly_into_wall", ((impact - 0.7) * 8.0).min(10.0) as f32, None, None);
            }
        }
        if self.c.wrecked() && !was_wrecked {
            self.tell(riders.first(), if self.c.lost & WHEELS != 0 { "A wheel came off!" } else { "The car is wrecked!" });
        }
        mechanic::update(self.host, self.car, &self.c);
    }

    fn tell(&mut self, who: Option<&EntityRef>, text: &str) {
        if let Some(player) = who.and_then(|&e| player_of(self.host, e)) {
            let _ = player.action_bar(self.host, Text::literal(text));
        }
    }

    fn tumble(&mut self, roll: f64, pitch: f64) {
        self.c.tumbling = true;
        self.r.flip_speed = (self.r.flip_speed + roll as f32).clamp(-32.0, 32.0);
        self.r.nose_speed = (self.r.nose_speed + pitch as f32).clamp(-22.0, 22.0);
    }

    /// The height of the ground at a place beside the car, from its own height; far down: -0.8.
    fn ground_at(&self, left: f64, forwards: f64) -> f64 {
        let (f, s) = self.axes();
        let (x, z) = (self.at[0] + s[0] * left + f[0] * forwards, self.at[2] + s[1] * left + f[1] * forwards);
        let (from, to) = ([x, self.at[1] + 1.4, z], [x, self.at[1] - 1.2, z]);
        match self.level.clip(self.host, from, to, ClipBlock::Collider, ClipFluid::None) {
            Some(hit) if !hit.miss => if hit.inside { 0.0 } else { hit.location[1] - self.at[1] },
            _ => -0.8,
        }
    }

    /// Leans the car with the ground, or lets it tumble.
    fn body(&mut self, held: Keys, player: Option<PlayerRef>) {
        let grounded = self.r.air_ticks < 2;
        let v = self.r.velocity;
        let moves = self.r.moved != [0.0; 3] || self.r.spin != 0.0;
        if grounded && !self.c.overturned() && (moves || self.r.age % 20 == 0 || self.r.age < 5) {
            let [fl, fr, bl, br] = [(0.8, 1.35), (-0.8, 1.35), (0.8, -1.35), (-0.8, -1.35)].map(|(x, z)| self.ground_at(x, z));
            self.r.ground_nose = ((fl + fr - bl - br) / 2.0).atan2(2.7).to_degrees().clamp(-35.0, 35.0) as f32;
            self.r.ground_flip = ((fl + bl - fr - br) / 2.0).atan2(1.6).to_degrees().clamp(-30.0, 30.0) as f32;
            self.r.ground_ride = ((fl + fr + bl + br) / 4.0).clamp(-0.7, 0.3) as f32;
        }
        let ride = if grounded && !self.c.tumbling { self.r.ground_ride } else { 0.0 };
        self.c.ride += (ride - self.c.ride) * 0.4;
        if self.c.tumbling {
            self.tumbling(grounded, held, player);
            return;
        }
        let (r, c) = (&mut self.r, &mut self.c);
        if grounded {
            r.flip_speed = (r.flip_speed * 0.5 + (r.ground_flip - c.flip) * 0.28).clamp(-9.0, 9.0);
            r.nose_speed = (r.nose_speed * 0.5 + (r.ground_nose - c.nose) * 0.28).clamp(-9.0, 9.0);
        } else {
            // in the air it points where it flies; leaving the ground askew and fast, it turns over
            let fast = v[0].hypot(v[2]);
            if r.air_ticks == 3 && fast > 0.7 && r.ground_flip.abs() > 18.0 {
                c.tumbling = true;
                r.flip_speed += r.ground_flip * 0.5;
            }
            r.flip_speed *= 0.5;
            let flies = v[1].atan2(fast + 0.2).to_degrees().clamp(-40.0, 40.0) as f32;
            r.nose_speed = r.nose_speed * 0.6 + (flies - c.nose) * 0.06;
        }
        c.flip += r.flip_speed;
        c.nose += r.nose_speed;
        if (c.flip - r.ground_flip).abs() > 42.0 || (c.nose - r.ground_nose).abs() > 48.0 {
            c.tumbling = true;
        } else if (c.flip - r.ground_flip).abs() < 0.05 && (c.nose - r.ground_nose).abs() < 0.05 && (ride - c.ride).abs() < 0.01 && grounded {
            // at rest: nothing more to send
            (c.flip, c.nose, c.ride, r.flip_speed, r.nose_speed) = (r.ground_flip, r.ground_nose, ride, 0.0, 0.0);
        }
    }

    fn tumbling(&mut self, grounded: bool, held: Keys, player: Option<PlayerRef>) {
        let (_, side) = self.axes();
        let v = self.r.velocity;
        let slide = v[0] * side[0] + v[2] * side[1];
        let (rest, level) = ((self.c.flip / 90.0).round() * 90.0, (self.c.nose / 180.0).round() * 180.0);
        if grounded {
            if slide.abs() > 0.1 {
                self.r.flip_speed += ((-slide * 55.0) as f32 - self.r.flip_speed) * 0.12; // it rolls along the way it slides
            }
            let falling = (rest - self.c.flip).abs() < 14.0 && self.r.flip_speed.abs() > 7.0;
            self.r.flip_speed = self.r.flip_speed * 0.9 + (rest - self.c.flip) * 0.07;
            self.r.nose_speed = self.r.nose_speed * 0.9 + (level - self.c.nose) * 0.05;
            if falling && self.r.cooldown == 0 {
                // slams down on a side
                self.r.cooldown = 9;
                let to = side.map(|s| if self.r.flip_speed > 0.0 { -s } else { s });
                self.crash(0.32 + self.r.flip_speed.abs() as f64 * 0.014, to, to.map(|s| s * 0.7));
                self.r.flip_speed *= 0.8;
            }
            // the driver throws it about until it falls back onto its wheels
            if let Some(player) = player.filter(|_| self.c.overturned() && v[0].hypot(v[2]) < 0.2) {
                let push = held.has(RIGHT) as i32 - held.has(LEFT) as i32;
                self.r.flip_speed = (self.r.flip_speed + push as f32 * 3.8).clamp(-16.0, 16.0);
                if !self.r.told_over {
                    self.r.told_over = true;
                    let _ = player.action_bar(self.host, Text::literal("Hold A or D to roll the car back onto its wheels"));
                }
            }
        } else {
            self.r.flip_speed *= 0.99;
            self.r.nose_speed *= 0.99;
        }
        self.c.flip += self.r.flip_speed;
        self.c.nose += self.r.nose_speed;
        let turning = self.r.flip_speed.abs() > 0.6 || self.r.nose_speed.abs() > 0.6;
        if !grounded || turning || (rest - self.c.flip).abs() > 4.0 || (level - self.c.nose).abs() > 4.0 {
            return;
        }
        // it lies still
        if (self.c.nose / 180.0).round() as i32 % 2 != 0 {
            // it went over its nose: the same as lying the other way round, turned over
            self.c.flip += 180.0;
            self.yaw = wrap(self.yaw + 180.0);
            self.car.set_rotation(self.host, self.yaw, 0.0);
            let _ = self.car.set_body_yaw(self.host, self.yaw);
        }
        self.c.nose -= level;
        (self.r.flip_speed, self.r.nose_speed) = (0.0, 0.0);
        self.c.flip = wrap(self.c.flip);
        if self.c.flip.abs() < 10.0 {
            self.c.tumbling = false;
            self.r.told_over = false;
        }
    }

    /// Breaks the small things in the way.
    fn clear_plants(&mut self, motion: [f64; 3]) {
        let b = self.bounds();
        let low: [i32; 3] = std::array::from_fn(|k| (b[k] + motion[k].min(0.0) - if k == 1 { 0.0 } else { 0.25 }).floor() as i32);
        let high: [i32; 3] = std::array::from_fn(|k| (b[k + 3] + motion[k].max(0.0) + if k == 1 { 0.0 } else { 0.25 }).floor() as i32);
        let low = [low[0], b[1].floor() as i32, low[2]];
        for x in low[0]..=high[0] {
            for y in low[1]..=high[1] {
                for z in low[2]..=high[2] {
                    let state: Option<BlockState> = self.level.block_state(self.host, [x, y, z]);
                    if state.is_some_and(|s| breakable(&s.block().id(self.host))) {
                        let _ = self.level.destroy_block(self.host, [x, y, z], true, None, false);
                    }
                }
            }
        }
    }

    /// Hits whoever is in the way, burns fuel, and at speed the wind tears off what hangs loose.
    fn over_the_ground(&mut self, driver: Option<EntityRef>, player: Option<PlayerRef>) {
        let moved = self.r.moved;
        let speed = moved[0].hypot(moved[2]);
        if speed > 0.15 && speed < 5.0 {
            self.ram(moved, speed, driver, player);
        }
        if speed > 0.55 && self.chance() < 1.0 / 80.0 {
            if let Some(part) = [HOOD, TRUNK, DOOR_L, DOOR_R, FRONT, REAR].into_iter().find(|&p| loose(self.c.lost, p)) {
                self.c.lost = break_off(self.c.lost, part, self.c.kind);
                self.sound("minecraft:entity.zombie.attack_iron_door", 0.6, 1.1);
            }
        }
        if player.is_some() && !self.c.wrecked() {
            let k = self.kind();
            if self.c.fuel > 0.0 {
                let used = 1.0 / 36000.0 + speed.min(3.0) / k.range * (0.6 + 0.4 * (speed / k.max_speed).min(1.0));
                self.c.fuel = (self.c.fuel - used as f32).max(0.0);
                self.r.told_empty = false;
            } else if !self.r.told_empty {
                self.r.told_empty = true;
                self.tell(driver.as_ref(), "Out of fuel! Right-click the car with coal");
            }
        }
        // a damaged engine smokes, a wrecked one burns
        let wear = self.c.wear as f64;
        if wear > 0.45 && self.r.age % 4 == 0 && self.chance() < wear {
            let (f, _) = self.axes();
            let hood = [self.at[0] + f[0] * 1.4, self.at[1] + 0.9, self.at[2] + f[1] * 1.4];
            let smoke = particle(if wear > 0.75 { "large_smoke" } else { "smoke" });
            self.level.send_particles(self.host, &smoke, None, hood, [0.2, 0.05, 0.2], 0.02, 2);
            if wear >= 1.0 && self.chance() < 0.3 {
                self.level.send_particles(self.host, &particle("flame"), None, hood, [0.2, 0.05, 0.2], 0.01, 1);
            }
        }
        // tyre smoke while it slides
        let (_, side) = self.axes();
        if (moved[0] * side[0] + moved[2] * side[1]).abs() > 0.12 && self.r.air_ticks == 0 && self.r.age % 2 == 0 {
            self.level.send_particles(self.host, &particle("cloud"), None, [self.at[0], self.at[1] + 0.1, self.at[2]], [0.7, 0.0, 0.7], 0.01, 2);
        }
    }

    /// Mobs and players in the way get hit, harder the faster you go.
    fn ram(&mut self, moved: [f64; 3], speed: f64, driver: Option<EntityRef>, player: Option<PlayerRef>) {
        let mut b = grown([[0.0; 3]; 2], 0.0, 0.0);
        let here = self.bounds();
        for k in 0..3 {
            b[k] = here[k] - if k == 1 { 0.0 } else { 0.3 + moved[k].max(0.0) };
            b[k + 3] = here[k + 3] + if k == 1 { 0.0 } else { 0.3 - moved[k].min(0.0) };
        }
        let riders = self.car.passengers(self.host).unwrap_or_default();
        let near = self.level.entities_in(self.host, [b[0], b[1], b[2]], [b[3], b[4], b[5]]).unwrap_or_default();
        for target in near {
            let kind = target.kind(self.host).map(|k| k.id(self.host).to_string()).unwrap_or_default();
            if target == self.car || kind == ID || riders.contains(&target) || self.host.living(target).is_none() || target.vehicle(self.host).is_some() {
                continue;
            }
            // a cow is dead at a quarter of a block per tick
            let damage = if kind == "minecraft:player" { (speed - 0.25) * 14.0 } else { speed * 40.0 };
            let source = if player.is_some() { "minecraft:player_attack" } else if driver.is_some() { "minecraft:mob_attack" } else { "minecraft:generic" };
            if damage > 0.0 && target.hurt(self.host, source, damage as f32, driver, driver) == Some(true) {
                let push = (speed * 2.0).min(3.0) * 0.6;
                target.push(self.host, [moved[0] / speed * push, 0.3, moved[2] / speed * push]);
                if let Some(player) = player.filter(|_| kind == "jollymod:motorist" || kind == "minecraft:villager" || kind == "minecraft:wandering_trader") {
                    traffic::offence(self.host, self.level, player, self.at);
                }
            }
        }
    }
}

/// What players did to cars since the last tick: turned the wheel to shift, or right-clicked one.
enum Did {
    Shift(i32),
    Click(u32),
}
static DONE: Mutex<Vec<(u128, Did)>> = Mutex::new(Vec::new());

pub fn shifted_by(player: u128, by: i32) {
    DONE.lock().unwrap().push((player, Did::Shift(by)));
}

pub fn clicked_by(player: u128, car: u32) {
    DONE.lock().unwrap().push((player, Did::Click(car)));
}

pub fn tick(host: &mut dyn ServerHost) {
    let done = std::mem::take(&mut *DONE.lock().unwrap());
    for (player, did) in done {
        let Some(player) = host.player(player) else { continue };
        match did {
            Did::Shift(by) => shift(host, player, by),
            Did::Click(car) => {
                let near = |a: [f64; 3], b: [f64; 3]| (0..3).map(|k| (a[k] - b[k]).powi(2)).sum::<f64>() < 64.0;
                let Some(car) = host.entity(car).filter(|&c| c.level(host) == player.entity().level(host)) else { continue };
                if let (Some(a), Some(b)) = (car.position(host), player.entity().position(host)) {
                    if near(a, b) {
                        clicked(host, player, car);
                    }
                }
            }
        }
    }
    TAPPED.lock().unwrap().retain_mut(|t| {
        t.1 -= 1;
        t.1 > 0
    });
    let here: Vec<u128> = host.players().server_players().iter().map(|p| p.uuid()).collect();
    keys().lock().unwrap().retain(|p, _| here.contains(p));
}

/// Shifts the gear of the car a player drives.
fn shift(host: &mut dyn ServerHost, player: PlayerRef, by: i32) {
    let Some(car) = player.entity().vehicle(host) else { return };
    if car.passengers(host).is_none_or(|p| p.first() != Some(&player.entity())) {
        return;
    }
    if let Some(mut c) = state(host, car) {
        c.gear = (c.gear + by.signum()).clamp(-1, 5);
        let _ = CAR.set(host, Holder::Entity(car.id()), c);
    }
}

/// A player right-clicks a car: coal goes in the tank, an overturned one is pushed upright, a villager at the wheel is thrown
/// out, and else they get in.
fn clicked(host: &mut dyn ServerHost, player: PlayerRef, car: EntityRef) {
    let (Some(mut c), Some(mut r)) = (state(host, car), run(host, car)) else { return };
    let (Some(level), Some(at)) = (car.level(host), car.position(host)) else { return };
    if roadside::locked(car) {
        return; // the mechanic's
    }
    let held = items::held(host, player);
    let eighths = match held.map(|s| s.item().id(host)).as_deref() {
        Some("minecraft:coal" | "minecraft:charcoal") => 1,
        Some("minecraft:coal_block") => 9,
        _ => 0,
    };
    if eighths > 0 && c.fuel < 0.99 {
        c.fuel = (c.fuel + eighths as f32 / 8.0).min(1.0);
        items::use_one(host, player);
        level.play_sound(host, "minecraft:item.bucket.empty_lava", at, SoundSource::Neutral, 0.7, 1.4);
        let _ = player.action_bar(host, Text::literal(format!("Fuel: {}%", (c.fuel * 100.0).round())));
        let _ = CAR.set(host, Holder::Entity(car.id()), c);
        return;
    }
    let riders = car.passengers(host).unwrap_or_default();
    if c.overturned() && riders.is_empty() {
        r.flip_speed = if c.flip > 0.0 { -21.0 } else { 21.0 };
        c.tumbling = true;
        keep(host, car, c, r);
        level.play_sound(host, "minecraft:entity.iron_golem.step", at, SoundSource::Neutral, 1.0, 0.7);
        return;
    }
    if keys().lock().unwrap().get(&player.uuid()).is_some_and(|k| k & SNEAK != 0) {
        return;
    }
    if let Some(&driver) = riders.first().filter(|&&d| player_of(host, d).is_none()) {
        if r.moved[0].hypot(r.moved[2]) <= 0.12 {
            traffic::thrown_out(host, level, driver, player, at);
        }
        return;
    }
    if riders.len() < KINDS[c.kind.max(0) as usize % KINDS.len()].seats {
        player.entity().start_riding(host, car, true);
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_car_rests_on_its_lowest_corner() {
        assert_eq!(lift(10.0, 5.0), 0.0);
        assert!((lift(180.0, 0.0) - (1.3 - 1.4 + 0.0f32).abs()).abs() < 0.2); // on its roof, a little higher or lower
        assert!(lift(90.0, 0.0) > 0.2);
    }

    #[test]
    fn a_door_takes_its_mirror_along() {
        let lost = break_off(1 << (DOOR_L + PARTS), DOOR_L, MUSTANG);
        assert!(gone(lost, DOOR_L) && gone(lost, MIRROR_L) && !loose(lost, DOOR_L));
        assert!(gone(break_off(0, TRUNK, MUSTANG), TRIM) && !gone(break_off(0, TRUNK, MAYBACH), TRIM));
    }

    #[test]
    fn gears_go_up_to_the_top_speed() {
        for k in &KINDS {
            assert_eq!(k.gear_top(5), k.max_speed);
            assert!((1..5).all(|g| k.gear_top(g) < k.gear_top(g + 1)) && k.gear_top(0) == 0.0);
        }
    }
}
