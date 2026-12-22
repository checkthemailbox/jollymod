//! Villagers driving on the roads near players: Traffic and Motorist of the Fabric version. They keep right, slow down for
//! bends and crossings, turn off now and then and stop behind what is in their way. Some are police: they chase whoever
//! crashes into people, runs them over or steals a car, and fine them. A few are road ragers, who come after a player's car
//! and ram it, until the police get them.
use crate::car::{self, KINDS, MUSTANG, Run, player_of};
use crate::keys::{block_key, dice, particle};
use crate::math::wrap;
use crate::roads::{LANE, Roads};
use crate::sync::{CarState, LOOK};
use mod_api::{EntityPart, EntityRef, GeneralEntityTickEvent, Holder, LevelRef, PlayerRef, ServerHost, SoundSource, SpawnReason, Text};
use std::collections::HashMap;
use std::sync::{Mutex, OnceLock};

pub const MOTORIST: &str = "jollymod:motorist";
/// Ordinary ones wear one of three outfits.
const OUTFITS: i32 = 3;
const COP: i32 = 3;
const RAGER: i32 = 4;

/// At most this many around each player; farther than FAR from every player they disappear.
const MOST: usize = 7;
const FAR: f64 = 150.0;
const CRUISE: f64 = 0.5;
const HURRY: f64 = 1.05;
const CHASE: i32 = 60 * 20;
const FINE: u32 = 8;

/// What a villager at the wheel has in mind.
#[derive(Clone, Default)]
pub struct Bot {
    /// The road they follow: its direction and number, and whether they go up or down it.
    along_z: bool,
    road: i32,
    way: i32,
    /// The crossing they last decided at, how long they have been standing, and for how long they still back up.
    crossing: Option<i32>,
    stuck: i32,
    back: i32,
    /// Whom a cop or a rager is after, for how long still, and how often the rager hit them.
    prey: Option<u32>,
    chase: i32,
    hits: i32,
    near: i32,
    calm: i32,
    alone: i32,
}

pub struct Does {
    pub steer: f64,
    pub gas: bool,
    pub brake: bool,
}

/// Who the police are after, and until which tick.
fn wanted_list() -> &'static Mutex<HashMap<u128, i64>> {
    static WANTED: OnceLock<Mutex<HashMap<u128, i64>>> = OnceLock::new();
    WANTED.get_or_init(Default::default)
}

fn wanted(host: &dyn ServerHost, level: LevelRef, player: PlayerRef) -> bool {
    let mut all = wanted_list().lock().unwrap();
    let still = all.get(&player.uuid()).is_some_and(|&until| level.game_time(host).unwrap_or(i64::MAX) < until) && player.entity().is_alive(host) == Some(true);
    if !still {
        all.remove(&player.uuid());
    }
    still
}

fn away(a: [f64; 3], b: [f64; 3]) -> f64 {
    (0..3).map(|k| (a[k] - b[k]).powi(2)).sum::<f64>().sqrt()
}

fn motorists(host: &dyn ServerHost, level: LevelRef, at: [f64; 3], within: f64) -> Vec<EntityRef> {
    let all = level.entities_in(host, at.map(|v| v - within), at.map(|v| v + within)).unwrap_or_default();
    all.into_iter().filter(|&e| e.kind(host).is_some_and(|k| k.id(host) == MOTORIST)).collect()
}

fn look(host: &mut dyn ServerHost, villager: EntityRef) -> i32 {
    LOOK.get_existing(host, Holder::Entity(villager.id())).ok().flatten().unwrap_or(0)
}

pub fn somebody_near(host: &dyn ServerHost, level: LevelRef, at: [f64; 3], within: f64) -> bool {
    host.players().server_players().into_iter().any(|p| p.entity().level(host) == Some(level) && p.entity().position(host).is_some_and(|there| away(there, at) < within))
}

// ---------- coming and going ----------

/// Once a second: new cars on the roads around each player.
pub fn tick(host: &mut dyn ServerHost) {
    let Some(level) = host.level("minecraft:overworld") else { return };
    if level.game_time(host).unwrap_or(0) % 20 != 11 {
        return;
    }
    let Some(seed) = level.seed(host) else { return };
    let roads = Roads { seed };
    for player in host.players().server_players() {
        let Some(at) = player.entity().position(host).filter(|_| player.entity().level(host) == Some(level) && player.is_spectator(host) != Some(true)) else { continue };
        let around = motorists(host, level, at, FAR);
        if around.iter().filter(|&&m| m.vehicle(host).is_some()).count() >= MOST {
            continue;
        }
        let chased = wanted(host, level, player);
        for _ in 0..4 {
            let mut roll = [0.0; 6];
            roll.fill_with(|| dice());
            let along_z = roll[0] < 0.5;
            let ahead = (48.0 + roll[1] * 72.0) * if roll[2] < 0.5 { 1.0 } else { -1.0 };
            let (across, along) = if along_z { (at[0], at[2]) } else { (at[2], at[0]) };
            let s = along + ahead;
            let k = if along_z { roads.nearest(true, across, s) } else { roads.nearest(false, s, across) };
            if (roads.centre(along_z, k, s) - across).abs() > 110.0 {
                continue;
            }
            let role = if roll[3] < if chased { 0.6 } else { 0.13 } { COP } else if roll[4] < 0.08 { RAGER } else { (roll[5] * OUTFITS as f64) as i32 };
            // they come towards the player
            if put(host, level, roads, along_z, k, s, if ahead > 0.0 { -1 } else { 1 }, role, at[1]).is_some() {
                break;
            }
        }
    }
}

/// The height of the asphalt at a place, looked for from a height up and down; none where there is no road (yet).
fn asphalt(host: &dyn ServerHost, level: LevelRef, x: f64, z: f64, about: f64, reach: i32) -> Option<i32> {
    let (x, about, z) = (x.floor() as i32, about.floor() as i32, z.floor() as i32);
    let road = block_key("jollymod:asphalt");
    if level.entity_ticking(host, [x, about, z]) != Some(true) {
        return None;
    }
    (0..=reach).flat_map(|d| [about + d, about - d]).find(|&y| level.block_state(host, [x, y, z]).is_some_and(|s| s.block() == road))
}

/// Puts a driver in a car on a road, if there is asphalt and room.
#[allow(clippy::too_many_arguments)]
pub fn put(host: &mut dyn ServerHost, level: LevelRef, roads: Roads, along_z: bool, road: i32, s: f64, way: i32, role: i32, about: f64) -> Option<EntityRef> {
    let across = roads.centre(along_z, road, s) + lane(along_z, way);
    let (x, z) = if along_z { (across, s) } else { (s, across) };
    let at = [x, asphalt(host, level, x, z, about, 60)? as f64 + 1.05, z];
    let room = [x - 1.0, at[1] + 0.05, z - 1.0, x + 1.0, at[1] + 1.5, z + 1.0];
    let near = level.entities_in(host, [x - 7.0, at[1] - 6.0, z - 7.0], [x + 7.0, at[1] + 7.5, z + 7.0])?;
    if level.has_collisions(host, room)? || near.iter().any(|&e| e.kind(host).is_some_and(|k| k.id(host) == car::ID)) {
        return None;
    }
    let muscle = role == COP || role == RAGER && (dice() < 0.5);
    let kind = if muscle { MUSTANG } else { car::pick() };
    let yaw = if along_z { heading(0.0, way as f64) } else { heading(way as f64, 0.0) };
    let state = CarState { kind, traffic: true, police: (role == COP) as i32, ..CarState::NEW };
    let driver = level.spawn_mob(host, MOTORIST, at, SpawnReason::Event)?;
    let Some(vehicle) = car::spawn(host, level, at, yaw, state) else {
        driver.discard(host);
        return None;
    };
    driver.set_saved(host, false);
    driver.set_rotation(host, yaw, 0.0);
    let _ = LOOK.set(host, Holder::Entity(driver.id()), role);
    car::remember(host, vehicle, Bot { along_z, road, way, ..Bot::default() });
    driver.start_riding(host, vehicle, true);
    Some(driver)
}

/// People drive on the right.
fn lane(along_z: bool, way: i32) -> f64 {
    if along_z { -way as f64 * LANE } else { way as f64 * LANE }
}

fn heading(dx: f64, dz: f64) -> f32 {
    (-dx).atan2(dz).to_degrees() as f32
}

/// Gone, with the car if it is one that nobody took.
fn leave(host: &mut dyn ServerHost, villager: EntityRef, vehicle: EntityRef, c: &CarState) {
    villager.discard(host);
    if c.traffic {
        vehicle.discard(host);
    }
}

fn angry(host: &mut dyn ServerHost, level: LevelRef, villager: EntityRef) {
    let Some([x, y, z]) = villager.position(host) else { return };
    let pitch = if look(host, villager) == RAGER { 0.7 } else { 1.0 };
    level.play_sound(host, "minecraft:entity.villager.no", [x, y, z], SoundSource::Neutral, 1.0, pitch);
    level.send_particles(host, &particle("angry_villager"), None, [x, y + 2.0, z], [0.3, 0.2, 0.3], 0.0, 4);
}

/// Somebody pulled them out of the car.
pub fn thrown_out(host: &mut dyn ServerHost, level: LevelRef, villager: EntityRef, thief: PlayerRef, at: [f64; 3]) {
    villager.stop_riding(host);
    angry(host, level, villager);
    offence(host, level, thief, at);
}

// ---------- driving ----------

/// One tick at the wheel. None: driver and car are gone.
#[allow(clippy::too_many_arguments)]
pub fn drive(host: &mut dyn ServerHost, level: LevelRef, vehicle: EntityRef, villager: EntityRef, c: &mut CarState, r: &mut Run, at: [f64; 3], yaw: f32) -> Option<Does> {
    const NOTHING: Does = Does { steer: 0.0, gas: false, brake: false };
    if r.age % 20 == 0 {
        r.bot.alone = if somebody_near(host, level, at, FAR) { 0 } else { r.bot.alone + 1 };
        if r.bot.alone > 1 {
            leave(host, villager, vehicle, c);
            return None;
        }
    }
    let Some(seed) = level.seed(host) else { return Some(NOTHING) };
    let roads = Roads { seed };
    if c.wrecked() || !c.tumbling && c.overturned() {
        r.bot.stuck += 1;
        if r.bot.stuck > 30 {
            // it doesn't drive any more: out
            villager.stop_riding(host);
            angry(host, level, villager);
        }
        return Some(NOTHING);
    }
    if c.fuel < 0.2 {
        c.fuel = 1.0; // they fill up somewhere
    }
    let ([x, _, z], speed) = (at, r.velocity[0].hypot(r.velocity[2]));
    let look = look(host, villager);
    if look >= COP {
        hunt(host, level, roads, vehicle, villager, look == COP, c, r, at);
    }
    let prey = r.bot.prey.and_then(|id| host.entity(id)).and_then(|e| Some((e, e.position(host)?)));
    let b = &mut r.bot;
    let (target, mut wish);
    if let Some((prey, there)) = prey {
        let gap = (there[0] - x).hypot(there[2] - z);
        let moves = prey.vehicle(host).and_then(|v| car::run(host, v)).map_or([0.0; 3], |theirs| theirs.moved);
        let soon = (gap / speed.max(0.4)).min(20.0); // where they will be
        target = [there[0] + moves[0] * soon, there[2] + moves[2] * soon];
        wish = if look == COP && gap < 12.0 { ((gap - 6.0) * 0.08).clamp(0.0, HURRY) } else { HURRY };
    } else {
        let mut s = if b.along_z { z } else { x };
        let next = roads.before(b.along_z, s) + (b.way > 0) as i32;
        let left = (roads.line(!b.along_z, next) - s) * b.way as f64;
        if left < 7.0 && b.crossing != Some(next) {
            // at a crossing: straight on, or into the other road
            b.crossing = Some(next);
            if dice() < 0.4 {
                b.crossing = Some(b.road);
                b.along_z = !b.along_z;
                b.road = next;
                b.way = if dice() < 0.5 { 1 } else { -1 };
                s = if b.along_z { z } else { x };
            }
        }
        let ahead = s + b.way as f64 * (6.0 + speed * 9.0);
        let across = roads.centre(b.along_z, b.road, ahead) + lane(b.along_z, b.way);
        target = if b.along_z { [across, ahead] } else { [ahead, across] };
        wish = if left < 22.0 { 0.3 } else { CRUISE };
        // no road further on (not loaded yet, or land from before the roads): turn round
        if r.age % 10 == 0 {
            let further = s + b.way as f64 * 12.0;
            let middle = roads.centre(b.along_z, b.road, further);
            let (fx, fz) = if b.along_z { (middle, further) } else { (further, middle) };
            if asphalt(host, level, fx, fz, at[1], 10).is_none() {
                b.way = -b.way;
                b.crossing = None;
            }
        }
    }
    let off = wrap(heading(target[0] - x, target[1] - z) - yaw) as f64;
    wish *= (1.0 - off.abs() / 70.0).clamp(0.3, 1.0);
    if prey.is_none() || look == COP {
        wish = wish.min(room(host, level, vehicle, prey.map(|p| p.0), at, yaw, speed));
    }
    let mut does = Does { steer: (-off / 10.0).clamp(-1.0, 1.0), gas: speed < wish, brake: speed > wish + 0.04 };
    if b.stuck > 0 && b.stuck % 110 == 0 && (prey.is_none() || wish > 0.1) {
        b.back = 25; // nose to nose with something: back off and try again
    }
    c.gear = 1;
    if b.back > 0 {
        b.back -= 1;
        does = Does { steer: -does.steer, gas: speed < 0.2, brake: false };
        c.gear = -1;
    } else {
        let kind = &KINDS[c.kind as usize];
        while c.gear < 5 && kind.gear_top(c.gear) * 0.92 < speed {
            c.gear += 1;
        }
    }
    // standing still for too long: hoot, then give up when nobody is watching
    b.stuck = if speed < 0.03 { b.stuck + 1 } else { 0 };
    let stuck = b.stuck;
    if stuck % 100 == 60 && prey.is_none() {
        level.play_sound(host, "minecraft:block.note_block.didgeridoo", at, SoundSource::Neutral, 1.5, 1.4);
    }
    if stuck > 1200 || stuck > 300 && !somebody_near(host, level, at, 24.0) {
        leave(host, villager, vehicle, c);
        return None;
    }
    Some(does)
}

/// How fast it may go for what stands or drives in its way.
fn room(host: &dyn ServerHost, level: LevelRef, vehicle: EntityRef, prey: Option<EntityRef>, at: [f64; 3], yaw: f32, speed: f64) -> f64 {
    let (sin, cos) = (yaw as f64).to_radians().sin_cos();
    let forward = [-sin, cos];
    let reach = 6.0 + speed * 16.0;
    let far = [at[0] + forward[0] * reach, at[2] + forward[1] * reach];
    let low = [at[0].min(far[0]) - 2.0, at[1] - 1.0, at[2].min(far[1]) - 2.0];
    let high = [at[0].max(far[0]) + 2.0, at[1] + 2.5, at[2].max(far[1]) + 2.0];
    let mut most = 9.0f64;
    for e in level.entities_in(host, low, high).unwrap_or_default() {
        if e == vehicle || Some(e) == prey || host.living(e).is_none() || e.vehicle(host).is_some() {
            continue;
        }
        let Some(there) = e.position(host) else { continue };
        let is_car = e.kind(host).is_some_and(|k| k.id(host) == car::ID);
        let to = [there[0] - at[0], there[1] - at[1], there[2] - at[2]];
        let ahead = to[0] * forward[0] + to[2] * forward[1];
        let beside = (to[0] * forward[1] - to[2] * forward[0]).abs();
        if ahead < 1.0 || beside > if is_car { 1.9 } else { 1.5 } || to[1].abs() > 3.0 {
            continue;
        }
        let mut free = ((ahead - if is_car { 6.2 } else { 4.0 }) * 0.075).max(0.0);
        // where two cross each other's way one of them goes first, or both would wait for ever
        let theirs = e.rotation(host).map_or(yaw, |r| r[0]);
        let driven = is_car && e.passengers(host).is_some_and(|p| p.first().is_some_and(|&d| player_of(host, d).is_none()));
        if driven && wrap(theirs - yaw).abs() > 35.0 && vehicle.id() < e.id() {
            free = free.max(0.15);
        }
        most = most.min(free);
    }
    most
}

// ---------- police and ragers ----------

/// A player did something wrong on the road: any police near enough to notice come after them.
pub fn offence(host: &mut dyn ServerHost, level: LevelRef, player: PlayerRef, at: [f64; 3]) {
    let mut police = false;
    for m in motorists(host, level, at, 90.0) {
        police |= m.vehicle(host).is_some() && look(host, m) == COP;
    }
    if !police {
        return;
    }
    if !wanted(host, level, player) {
        let _ = player.tell(host, Text::literal("The police are after you!"));
    }
    let until = level.game_time(host).unwrap_or(0) + CHASE as i64;
    wanted_list().lock().unwrap().insert(player.uuid(), until);
}

/// Car a, with its state, drove into car b.
pub fn crashed(host: &mut dyn ServerHost, level: LevelRef, a: EntityRef, b: EntityRef, mine: &mut Run, impact: f64) {
    if impact < 0.3 {
        return;
    }
    let driver = |car: EntityRef| car.passengers(host).unwrap_or_default().first().copied();
    let (hitter, victim) = (driver(a), driver(b));
    if let Some(victim) = victim.filter(|&v| player_of(host, v).is_none()) {
        angry(host, level, victim);
        if let (Some(player), Some(at)) = (hitter.and_then(|h| player_of(host, h)), b.position(host)) {
            offence(host, level, player, at);
        }
    }
    if mine.bot.prey.is_some() {
        mine.bot.hits += 1;
    }
}

/// Whom a cop or a rager goes after.
#[allow(clippy::too_many_arguments)]
fn hunt(host: &mut dyn ServerHost, level: LevelRef, roads: Roads, vehicle: EntityRef, villager: EntityRef, cop: bool, c: &mut CarState, r: &mut Run, at: [f64; 3]) {
    r.bot.calm = (r.bot.calm - 1).max(0);
    if let Some(id) = r.bot.prey {
        r.bot.chase -= 1;
        let prey = host.entity(id).filter(|&p| p.is_alive(host) == Some(true) && p.level(host) == Some(level));
        let there = prey.and_then(|p| p.position(host)).filter(|&p| away(p, at) < 110.0);
        let mut over = r.bot.chase <= 0;
        match (prey, there) {
            (Some(prey), Some(there)) => {
                let player = player_of(host, prey);
                let ride = prey.vehicle(host);
                over |= if cop { player.is_some_and(|p| !wanted(host, level, p)) } else { r.bot.hits >= 2 || ride.is_none() };
                if cop && !over {
                    let moves = ride.and_then(|v| car::run(host, v)).map_or(0.0, |theirs| theirs.moved[0].hypot(theirs.moved[2]));
                    // beside somebody who stopped, for two seconds
                    r.bot.near = if away(there, at) < 9.0 && moves < 0.12 { r.bot.near + 1 } else { 0 };
                    if r.bot.near >= 40 {
                        arrest(host, level, prey, player, there, at);
                        over = true;
                    }
                }
            }
            _ => over = true,
        }
        if over {
            (r.bot.prey, r.bot.near, r.bot.hits) = (None, 0, 0);
            r.bot.calm = if cop { 40 } else { 20 * 40 };
            if cop {
                c.police = 1;
            }
            // back to the nearest road
            let (a, b) = (roads.nearest(true, at[0], at[2]), roads.nearest(false, at[0], at[2]));
            r.bot.along_z = roads.across(true, a, at[0], at[2]).abs() < roads.across(false, b, at[0], at[2]).abs();
            r.bot.road = if r.bot.along_z { a } else { b };
            r.bot.crossing = None;
        } else if cop && r.age % 10 == 0 {
            level.play_sound(host, "minecraft:block.note_block.bit", at, SoundSource::Neutral, 3.0, if r.age % 20 == 0 { 1.19 } else { 0.89 }); // the siren
        } else if !cop && r.age % 50 == 0 {
            angry(host, level, villager);
            level.play_sound(host, "minecraft:block.note_block.didgeridoo", at, SoundSource::Neutral, 2.0, 1.4);
        }
        return;
    }
    if r.bot.calm > 0 || r.age % 20 != 0 {
        return;
    }
    if cop {
        for other in motorists(host, level, at, 70.0) {
            if look(host, other) == RAGER && other.vehicle(host).filter(|&v| v != vehicle).and_then(|v| car::run(host, v)).is_some_and(|theirs| theirs.bot.prey.is_some()) {
                r.bot.prey = Some(other.id());
            }
        }
    } else if dice() > 0.25 {
        return;
    }
    for player in host.players().server_players() {
        let e = player.entity();
        let near = e.level(host) == Some(level) && e.position(host).is_some_and(|p| away(p, at) < if cop { 90.0 } else { 55.0 });
        let drives = || e.vehicle(host).is_some_and(|v| v.kind(host).is_some_and(|k| k.id(host) == car::ID) && v.passengers(host).is_some_and(|p| p.first() == Some(&e)));
        if near && if cop { wanted(host, level, player) } else { drives() } {
            r.bot.prey = Some(e.id());
        }
    }
    if r.bot.prey.is_some() {
        r.bot.chase = if cop { CHASE } else { 35 * 20 };
        if cop {
            c.police = 2;
        } else {
            angry(host, level, villager);
        }
    }
}

/// A fine for a player, and a rager is taken away.
fn arrest(host: &mut dyn ServerHost, level: LevelRef, prey: EntityRef, player: Option<PlayerRef>, there: [f64; 3], at: [f64; 3]) {
    if let Some(player) = player {
        let mut left = FINE;
        for (slot, stack) in player.inventory_slots(host).unwrap_or_default() {
            if left > 0 && stack.item().id(host) == "minecraft:emerald" {
                let takes = left.min(stack.count());
                if player.set_inventory_slot(host, slot, stack.shrink(takes)).is_ok() {
                    left -= takes;
                }
            }
        }
        let paid = FINE - left;
        let says = if paid > 0 {
            format!("<Officer> That's a fine of {paid} {}. Drive carefully!", if paid == 1 { "emerald" } else { "emeralds" })
        } else {
            "<Officer> No emeralds on you? A warning, then. Drive carefully!".into()
        };
        let _ = player.tell(host, Text::literal(says));
        wanted_list().lock().unwrap().remove(&player.uuid());
    } else {
        level.send_particles(host, &particle("poof"), None, [there[0], there[1] + 1.0, there[2]], [0.3, 0.5, 0.3], 0.02, 12);
        prey.discard(host);
    }
    level.play_sound(host, "minecraft:entity.villager.yes", at, SoundSource::Neutral, 1.0, 0.9);
}

/// On foot, after a crash: they walk about, and are gone some time after nobody is near.
pub struct Motorist;

#[mod_api::horizon_part]
impl EntityPart for Motorist {
    fn general_entity_tick(&self, host: &mut dyn ServerHost, event: &mut GeneralEntityTickEvent<'_>) {
        let e = event.entity;
        if e.tick_count(host).unwrap_or(1) % 400 != 0 || e.vehicle(host).is_some() {
            return;
        }
        if let (Some(level), Some(at)) = (e.level(host), e.position(host)) {
            if !somebody_near(host, level, at, 64.0) {
                e.discard(host);
            }
        }
    }
}
