//! Lights on the trees, presents, and Santa's nightly visits (Christmas, SantaSleigh, PresentBlock and ChristmasLightsBlock
//! of the Fabric version).
use crate::keys::{dice, particle};
use crate::phone::net;
use crate::tpa::text;
use crate::clock;
use mod_api::{
    AttachmentCodec, AttachmentType, BlockKey, BlockPart, BlockPos, BlockState, BlockStates, BlockUpdateFlags, CanSurviveEvent, Command, CommandArgumentValue, CommandInvocation, Direction, EntityPart,
    GeneralEntityTickEvent, Heightmap, Holder, Host, HostBlockStates, InteractionResult, IsPathfindableEvent, ItemKey, ItemStack, LevelHost, LevelRef, LevelTicksHost, MobRef, PlayerRef, Registrar,
    ServerHost, SoundSource, SpawnReason, StateForPlacementEvent, Tag, Text, UpdateShapeEvent, UseWithoutItemEvent,
};
use std::sync::{Mutex, OnceLock};

const DENSITY: f64 = 0.10;
const CHANCE_PER_NIGHT: f64 = 0.30;
const PRESENTS: usize = 3;
const SPEED: f64 = 0.75;
const LIFETIME: i32 = 20 * 30;
pub const SLEIGH: &str = "jollymod:santa_sleigh";
const COLOURS: [&str; 3] = ["red", "green", "blue"];
/// Jingle Bells (public domain): note-block pitch steps, -1 = rest. 4 ticks per step.
const JINGLE: [i32; 32] = [10, 10, 10, -1, 10, 10, 10, -1, 10, 13, 6, 8, 10, -1, -1, -1, 11, 11, 11, 11, 11, 10, 10, 10, 10, 8, 8, 10, 8, -1, 13, -1];

/// What can be in a present: the item, at least, at most, and how likely it is.
const GIFTS: [(&str, u32, u32, u32); 19] = [
    ("diamond", 1, 3, 8), ("emerald", 2, 8, 10), ("gold_ingot", 3, 8, 10), ("iron_ingot", 4, 12, 12), ("cookie", 8, 24, 14), ("cake", 1, 1, 6), ("golden_apple", 1, 3, 6),
    ("enchanted_golden_apple", 1, 1, 1), ("firework_rocket", 8, 24, 10), ("music_disc_cat", 1, 1, 2), ("name_tag", 1, 2, 4), ("totem_of_undying", 1, 1, 1), ("experience_bottle", 4, 12, 8),
    ("snowball", 16, 16, 6), ("spyglass", 1, 1, 3), ("pumpkin_pie", 4, 8, 6), ("netherite_scrap", 1, 2, 2), ("elytra", 1, 1, 1),
    ("coal", 1, 3, 5), // naughty list
];

struct Keys {
    gifts: Vec<ItemKey>,
    presents: Vec<(ItemKey, BlockKey)>,
    lights: BlockKey,
}

static KEYS: OnceLock<Keys> = OnceLock::new();

/// A chunk whose trees have their lights.
static DECORATED: AttachmentType<bool> = AttachmentType {
    namespace: "jollymod",
    name: "decorated",
    default: || false,
    codec: Some(AttachmentCodec { encode: |&v| Ok([("done".into(), Tag::Byte(v as i8))].into()), decode: |c| Ok(c.get(&"done".into()) == Some(&Tag::Byte(1))) }),
    copy_on_death: false,
    sync: false,
};

#[derive(Clone, Default)]
struct Flight {
    speed: [f64; 2],
    life: i32,
    gifted: Vec<u128>,
}

/// Not saved: a sleigh from before a restart has none, and goes.
static FLIGHT: AttachmentType<Flight> = AttachmentType { namespace: "jollymod", name: "flight", default: Flight::default, codec: None, copy_on_death: false, sync: false };

#[derive(Default)]
struct Santa {
    /// 0 no visit planned, 1 he comes tonight, 2 he is in the sky.
    state: i32,
    at: [i32; 2],
    planned: Option<i64>,
    visit: i64,
    /// Until which tick he is in the sky at most, and his sleighs.
    until: u32,
    sleighs: Vec<u32>,
    /// Players he flies over next, those who find presents at their bed, and chunks to decorate.
    over: Vec<u128>,
    slept: Vec<u128>,
    decorate: Vec<(u128, i32)>,
}

static SANTA: Mutex<Option<Santa>> = Mutex::new(None);

fn with<T>(f: impl FnOnce(&mut Santa) -> T) -> T {
    f(SANTA.lock().unwrap().get_or_insert_default())
}

/// For the phone: what he is up to, and where.
pub fn santa() -> [i32; 3] {
    with(|s| [s.state, s.at[0], s.at[1]])
}

pub fn stopped() {
    *SANTA.lock().unwrap() = None;
}

pub fn register(r: &mut dyn Registrar) {
    let presents: Vec<_> = COLOURS.iter().map(|c| format!("jollymod:{c}_present")).map(|id| (r.item_key(&id), r.block_key(&id))).collect();
    for &(_, block) in &presents {
        r.block_part(block, Present);
    }
    let lights = r.block_key("jollymod:christmas_lights");
    r.block_part(lights, Lights);
    r.entity_part(SLEIGH, Sleigh);
    let _ = KEYS.set(Keys { gifts: GIFTS.iter().map(|g| r.item_key(&format!("minecraft:{}", g.0))).collect(), presents, lights });
}

fn one_of(n: usize) -> usize {
    ((dice() * n as f64) as usize).min(n - 1)
}

// ---- presents

/// A wrapped present of any colour.
pub fn present() -> Option<ItemStack> {
    let keys = KEYS.get()?;
    ItemStack::new(keys.presents[one_of(keys.presents.len())].0, 1)
}

/// The gift whose turn it is, by a number from 0 to 1.
fn pick(roll: f64) -> usize {
    let mut left = (roll * GIFTS.iter().map(|g| g.3).sum::<u32>() as f64) as i64;
    GIFTS.iter().position(|g| {
        left -= g.3 as i64;
        left < 0
    }).unwrap_or(4)
}

struct Present;

#[mod_api::horizon_part]
impl BlockPart for Present {
    /// It pops into a random gift.
    fn use_without_item(&self, host: &mut dyn ServerHost, event: &mut UseWithoutItemEvent<'_>) -> Option<InteractionResult> {
        let (player, pos, i) = (host.player(event.click.player)?, event.click.pos, pick(dice()));
        let level = player.entity().level(host)?;
        let (name, least, most, _) = GIFTS[i];
        let count = least + one_of((most - least + 1) as usize) as u32;
        let gift = ItemStack::new(KEYS.get()?.gifts[i], count)?;
        let words = host.hover_name_text(&gift).unwrap_or_else(|_| Text::literal(name));
        if !level.remove_block(host, pos, false) {
            return Some(InteractionResult::Success);
        }
        let _ = level.pop_resource(host, pos, gift);
        let at = pos.map(|v| v as f64 + 0.5);
        level.send_particles(host, &particle("happy_villager"), None, at, [0.4; 3], 0.05, 20);
        level.send_particles(host, &particle("firework"), None, at, [0.2, 0.3, 0.2], 0.08, 15);
        level.play_sound(host, "minecraft:entity.player.levelup", at, SoundSource::Blocks, 0.6, 1.6);
        level.play_sound(host, "minecraft:block.wool.break", at, SoundSource::Blocks, 1.0, 1.0);
        let _ = player.action_bar(host, Text::literal("🎁 You unwrapped: ").append(words).append(Text::literal(format!(" x{count}"))));
        Some(InteractionResult::Success)
    }

    /// Not a full block, so without this mobs try to walk through it and get stuck.
    fn is_pathfindable(&self, _host: &dyn Host, event: &mut IsPathfindableEvent) {
        event.pathfindable = false;
    }
}

// ---- lights

struct Lights;

const SIDES: [(&str, Direction, [i32; 3]); 6] = [
    ("down", Direction::Down, [0, -1, 0]), ("up", Direction::Up, [0, 1, 0]), ("north", Direction::North, [0, 0, -1]), ("south", Direction::South, [0, 0, 1]), ("west", Direction::West, [-1, 0, 0]),
    ("east", Direction::East, [1, 0, 0]),
];

/// The state of lights that face away from what holds them.
fn lights(states: BlockStates<'_>, side: &str, style: usize) -> Option<BlockState> {
    states.states_of(KEYS.get()?.lights)?.iter().find(|s| {
        let is = |k: &str, v: &str| s.property(&states, k).ok().flatten().is_none_or(|now| now == v);
        is("facing", side) && is("style", &style.to_string()) && is("waterlogged", "false")
    })
}

/// Any block holds them, also leaves.
fn holds(states: BlockStates<'_>, state: BlockState) -> bool {
    states.is_air(state) == Some(false) && Some(state.block()) != KEYS.get().map(|k| k.lights) && states.replaceable(state) != Some(true)
}

fn faces(states: BlockStates<'_>, state: BlockState) -> Option<(Direction, [i32; 3])> {
    let facing = state.property(&states, "facing").ok().flatten()?;
    SIDES.iter().find(|s| s.0 == facing).map(|s| (s.1, s.2))
}

fn behind(pos: BlockPos, out: [i32; 3]) -> [i32; 3] {
    [pos.x - out[0], pos.y - out[1], pos.z - out[2]]
}

#[mod_api::horizon_part]
impl BlockPart for Lights {
    fn can_survive(&self, level: &dyn LevelHost, event: &mut CanSurviveEvent) -> Option<bool> {
        let (_, out) = faces(level.block_states(), event.state)?;
        Some(level.block_state(behind(event.pos, out)).is_some_and(|s| holds(level.block_states(), s)))
    }

    fn update_shape(&self, level: &mut dyn LevelTicksHost, event: &mut UpdateShapeEvent) -> Option<BlockState> {
        let (_, out) = faces(level.block_states(), event.state)?;
        let (from, to) = (event.pos, event.neighbour_pos);
        let held = [to.x, to.y, to.z] != behind(from, out) || holds(level.block_states(), event.neighbour);
        if held { Some(event.state) } else { level.block_states().states_of(crate::keys::block_key("minecraft:air")).map(|s| s.first()) }
    }

    fn state_for_placement(&self, level: &dyn LevelHost, event: &mut StateForPlacementEvent<'_>) -> Option<Option<BlockState>> {
        let side = SIDES.iter().find(|s| s.1 == event.context.face)?;
        let held = level.block_state(behind(event.context.pos, side.2)).is_some_and(|s| holds(level.block_states(), s));
        Some(if held { lights(level.block_states(), side.0, one_of(4)) } else { None })
    }
}

/// Strings lights on the outside of the trees of a chunk.
fn decorate(host: &mut dyn ServerHost, level: LevelRef, chunk: [i32; 2]) -> Option<()> {
    let _ = DECORATED.set(host, Holder::Chunk(chunk), true);
    let c = level.chunk_ref(host, chunk)?;
    let (tops, grounds) = (c.heightmap(host, Heightmap::MotionBlocking)?, c.heightmap(host, Heightmap::MotionBlockingNoLeaves)?);
    for i in 0..256usize {
        let (x, z) = (chunk[0] * 16 + (i & 15) as i32, chunk[1] * 16 + (i >> 4) as i32);
        for y in grounds[i] as i32..=tops[i] as i32 {
            if !level.block_state(host, [x, y, z]).is_some_and(|s| host.block_in_tag(s.block(), "minecraft:leaves") == Some(true)) {
                continue;
            }
            for (name, _, out) in SIDES.iter().filter(|s| s.0 != "up") {
                let at = [x + out[0], y + out[1], z + out[2]];
                if dice() < DENSITY && level.is_loaded(host, at) && level.block_state(host, at).is_some_and(|s| host.block_states().is_air(s) == Some(true)) {
                    if let Some(state) = lights(host.block_states(), name, one_of(4)) {
                        let _ = level.set_block(host, at, state, BlockUpdateFlags::CLIENTS);
                    }
                }
            }
        }
    }
    Some(())
}

fn chunk_of(host: &dyn ServerHost, p: PlayerRef) -> Option<[i32; 2]> {
    p.entity().position(host).map(|at| [at[0].floor() as i32 >> 4, at[2].floor() as i32 >> 4])
}

fn around(c: [i32; 2], r: i32) -> impl Iterator<Item = [i32; 2]> {
    let mut all: Vec<[i32; 2]> = (-r..=r).flat_map(|dx| (-r..=r).map(move |dz| [dx, dz])).collect();
    all.sort_by_key(|d| d[0].abs().max(d[1].abs()));
    all.into_iter().map(move |d| [c[0] + d[0], c[1] + d[1]])
}

// ---- Santa

pub fn commands(all: &mut Vec<Command>) {
    all.extend(["jolly santa", "jolly decorate <radius:int>"].map(|c| Command::op(c, 2)));
}

/// True if it was one of these.
pub fn run(host: &mut dyn ServerHost, command: &CommandInvocation, me: Option<PlayerRef>) -> bool {
    let words: Vec<&str> = command.literals.iter().map(String::as_str).collect();
    match words[..] {
        ["jolly", "santa"] => {
            launch(host);
            if let Some(me) = me {
                let _ = me.tell(host, Text::literal("🎅 Santa is on his way!"));
            }
        }
        ["jolly", "decorate"] => {
            let r = match command.argument("radius") {
                Some(&CommandArgumentValue::Integer(r)) => (r as i32).clamp(0, 8),
                _ => 2,
            };
            if let Some(me) = me {
                with(|s| s.decorate.push((me.uuid(), r)));
            }
        }
        _ => return false,
    }
    true
}

fn launch(host: &dyn ServerHost) {
    let over = host.players().server_players().into_iter().filter(|p| p.is_spectator(host) != Some(true)).map(|p| p.uuid()).collect();
    with(|s| s.over = over);
}

fn notify_all(host: &mut dyn ServerHost, title: &str, body: &str) {
    for p in host.players().server_players() {
        net::notify(host, p, "Santa Tracker", title, body);
    }
}

fn christmas_eve() -> bool {
    let now = clock::now();
    now.month == 12 && (now.day == 24 || now.day == 25)
}

/// Whether he comes tonight, and when.
pub fn tick(host: &mut dyn ServerHost, ticks: u32) {
    let Some(level) = host.level("minecraft:overworld") else { return };
    let Some(clock) = level.clock_time(host) else { return };
    let (night, time) = (clock.div_euclid(24000), clock.rem_euclid(24000));
    let mut santa = SANTA.lock().unwrap();
    let s = santa.get_or_insert_default();
    if s.state == 2 {
        s.sleighs.retain(|&id| host.entity(id).is_some());
        if let Some(at) = s.sleighs.first().and_then(|&id| host.entity(id)?.position(host)) {
            s.at = [at[0] as i32, at[2] as i32];
        }
        if s.sleighs.is_empty() || ticks > s.until {
            s.state = 0;
            for id in std::mem::take(&mut s.sleighs) {
                if let Some(e) = host.entity(id) {
                    e.discard(host);
                }
            }
        }
        return;
    }
    if (12500..23000).contains(&time) && s.planned != Some(night) {
        let coming = christmas_eve() || dice() < CHANCE_PER_NIGHT;
        (s.planned, s.state, s.visit) = (Some(night), coming as i32, 16000 + one_of(4000) as i64);
        drop(santa);
        if coming {
            notify_all(host, "Santa is coming tonight!", "Stay outside around midnight and watch the sky 🎅");
        }
        return;
    }
    if s.state != 1 {
        return;
    }
    if (s.visit..23000).contains(&time) {
        drop(santa);
        launch(host);
    } else if time < 12000 && s.planned != Some(night) {
        // everybody slept through the night
        s.state = 0;
        s.slept = host.players().server_players().into_iter().map(|p| p.uuid()).collect();
    }
}

pub fn level_tick(host: &mut dyn ServerHost, level: LevelRef, ticks: u32) {
    let here = |host: &dyn ServerHost, id: u128| host.player(id).filter(|p| p.entity().level(host) == Some(level));
    let (over, slept, chunks) = with(|s| {
        let gone = |host: &dyn ServerHost, id: u128| host.player(id).is_none();
        let host = &*host;
        s.decorate.retain(|d| !gone(host, d.0));
        let over: Vec<_> = s.over.extract_if(.., |id| gone(host, *id) || here(host, *id).is_some()).collect();
        let slept: Vec<_> = s.slept.extract_if(.., |id| gone(host, *id) || here(host, *id).is_some()).collect();
        let chunks: Vec<_> = s.decorate.extract_if(.., |d| here(host, d.0).is_some()).collect();
        (over, slept, chunks)
    });
    for (id, r) in chunks {
        let Some(p) = here(host, id) else { continue };
        let Some(c) = chunk_of(host, p) else { continue };
        let done = around(c, r).filter(|&c| level.is_loaded(host, [c[0] * 16, 64, c[1] * 16]) && decorate(host, level, c).is_some()).count();
        let _ = p.tell(host, Text::literal(format!("Decorated {done} chunks.")));
    }
    for id in slept {
        if let Some(p) = here(host, id) {
            by_the_bed(host, level, p);
        }
    }
    if !over.is_empty() {
        let over = over.into_iter().filter_map(|id| here(host, id)).collect();
        fly_over(host, level, over, ticks);
    }
    if ticks % 10 == 0 && host.level("minecraft:overworld") == Some(level) {
        let mut budget = 2;
        for p in host.players().server_players() {
            let Some(c) = here(host, p.uuid()).and_then(|p| chunk_of(host, p)) else { continue };
            for c in around(c, 5) {
                if budget == 0 {
                    return;
                }
                if level.is_loaded(host, [c[0] * 16, 64, c[1] * 16]) && DECORATED.get_existing(host, Holder::Chunk(c)).ok().flatten() != Some(true) {
                    decorate(host, level, c);
                    budget -= 1;
                }
            }
        }
    }
}

fn by_the_bed(host: &mut dyn ServerHost, level: LevelRef, p: PlayerRef) {
    let (Some(at), Some(keys)) = (p.entity().position(host), KEYS.get()) else { return };
    let me = at.map(|v| v.floor() as i32);
    let mut placed = 0;
    for _ in 0..30 {
        let spot = [me[0] + one_of(5) as i32 - 2, me[1], me[2] + one_of(5) as i32 - 2];
        let free = |y: i32| level.block_state(host, [spot[0], y, spot[2]]).and_then(|s| host.block_states().replaceable(s));
        if placed == PRESENTS || spot == me || free(spot[1]) != Some(true) || free(spot[1] - 1) != Some(false) {
            continue;
        }
        let Some(state) = host.block_states().states_of(keys.presents[one_of(3)].1).map(|s| s.first()) else { return };
        if level.set_block(host, spot, state, BlockUpdateFlags::CLIENTS | BlockUpdateFlags::NEIGHBORS) == Ok(true) {
            placed += 1;
        }
    }
    if placed > 0 {
        let _ = p.tell(host, text(&format!("🎅 Santa visited while you were sleeping and left {placed} presents next to you!"), "red"));
        level.play_sound(host, "minecraft:block.note_block.bell", at, SoundSource::Neutral, 1.0, 1.2);
    }
}

/// One sleigh for each group of players, straight over them.
fn fly_over(host: &mut dyn ServerHost, level: LevelRef, players: Vec<PlayerRef>, ticks: u32) {
    let mut served: Vec<[f64; 3]> = Vec::new();
    for p in players {
        let Some(at) = p.entity().position(host).filter(|at| served.iter().all(|s| (0..3).map(|k| (s[k] - at[k]).powi(2)).sum::<f64>() >= 1600.0)) else { continue };
        served.push(at);
        let (z, x) = (dice() * std::f64::consts::TAU).sin_cos();
        let c = [at[0].floor() as i32, at[2].floor() as i32];
        let top = level.chunk_ref(host, [c[0] >> 4, c[1] >> 4]).and_then(|k| k.heightmap(host, Heightmap::MotionBlocking)).map_or(at[1], |h| h[((c[0] & 15) + (c[1] & 15) * 16) as usize] as f64);
        let roof = level.height(host).map_or(320, |(low, tall)| low + tall) as f64;
        let y = (at[1].max(top) + 22.0).min(roof - 4.0);
        // from land where things move, or it would hang frozen out of reach
        let start = |far: f64| [at[0] - x * far, y, at[2] - z * far];
        let moves = |far: f64| { let s = start(far); level.can_spawn_entities_in_chunk(host, [s[0].floor() as i32 >> 4, s[2].floor() as i32 >> 4]) == Some(true) };
        let far = (2..=11).rev().map(|n| n as f64 * 10.0).find(|&far| moves(far)).unwrap_or(20.0);
        let Some(e) = level.spawn_mob(host, SLEIGH, start(far), SpawnReason::Event) else { continue };
        MobRef::new(e).set_no_ai(host, true);
        e.set_no_gravity(host, true);
        e.set_no_physics(host, true);
        let _ = FLIGHT.set(host, Holder::Entity(e.id()), Flight { speed: [x * SPEED, z * SPEED], ..Default::default() });
        with(|s| {
            (s.state, s.until) = (2, ticks + LIFETIME as u32 + 40);
            s.sleighs.push(e.id());
        });
        net::notify(host, p, "Santa Tracker", "Santa is overhead!", "Look up! 🦌🛷");
    }
    for p in host.players().server_players() {
        let _ = p.tell(host, text("🔔 You hear sleigh bells in the distance...", "gold"));
    }
}

struct Sleigh;

#[mod_api::horizon_part]
impl EntityPart for Sleigh {
    fn general_entity_tick(&self, host: &mut dyn ServerHost, event: &mut GeneralEntityTickEvent<'_>) {
        let (e, holder) = (event.entity, Holder::Entity(event.entity.id()));
        let (Some(level), Ok(Some(mut f)), Some(at)) = (e.level(host), FLIGHT.get_existing(host, holder), e.position(host)) else {
            e.discard(host);
            return;
        };
        f.life += 1;
        if f.life > LIFETIME {
            e.discard(host);
            return;
        }
        let [vx, vz] = f.speed;
        e.move_self(host, [vx, (f.life as f64 * 0.08).sin() * 0.03, vz]);
        let yaw = (-vx).atan2(vz).to_degrees() as f32;
        let _ = e.set_body_yaw(host, yaw);
        e.set_head_yaw(host, yaw);
        if f.life % 2 == 0 {
            let back = [at[0] - vx / SPEED * 3.5, at[1] + 0.4, at[2] - vz / SPEED * 3.5];
            for name in ["end_rod", "snowflake"] {
                level.send_particles_forced(host, &particle(name), None, back, [0.1; 3], 0.0, 1);
            }
        }
        if f.life % 4 == 0 {
            let note = JINGLE[(f.life / 4) as usize % JINGLE.len()];
            if note >= 0 {
                let pitch = 2f32.powf((note - 12) as f32 / 12.0);
                level.play_sound(host, "minecraft:block.note_block.bell", at, SoundSource::Neutral, 4.0, pitch);
                if f.life % 8 == 0 {
                    level.play_sound(host, "minecraft:block.note_block.chime", at, SoundSource::Neutral, 2.0, pitch);
                }
            }
        }
        for p in host.players().server_players() {
            let Some(there) = p.entity().position(host).filter(|_| p.entity().level(host) == Some(level)) else { continue };
            if (there[0] - at[0]).hypot(there[2] - at[2]) < 10.0 && !f.gifted.contains(&p.uuid()) {
                f.gifted.push(p.uuid());
                drop_presents(host, level, at, p, there);
            }
        }
        let _ = FLIGHT.set(host, holder, f);
    }
}

fn drop_presents(host: &mut dyn ServerHost, level: LevelRef, at: [f64; 3], p: PlayerRef, there: [f64; 3]) {
    for _ in 0..PRESENTS {
        let Some(present) = present() else { return };
        let aim = |k: usize| (there[k] - at[k]) * 0.04 + (dice() + dice() - 1.0) * 0.2;
        let motion = [aim(0), -0.1, aim(2)];
        if let Ok(Some(item)) = level.spawn_item_with_motion(host, at[0], at[1] - 1.0, at[2], present, motion, 10) {
            item.set_glowing(host, true);
        }
    }
    level.send_particles(host, &particle("firework"), None, at, [1.5, 0.5, 1.5], 0.1, 40);
    let name = p.name(host).unwrap_or_default();
    let _ = p.tell(host, text(&format!("🎅 Ho ho ho! Merry Christmas, {name}! Look up!"), "red"));
    level.play_sound(host, "minecraft:entity.player.levelup", there, SoundSource::Neutral, 1.0, 0.6);
    net::notify(host, p, "Santa Tracker", &format!("Santa dropped {PRESENTS} presents!"), "Catch them before they land in the snow 🎁");
}

/// Gives a player an item, or drops it before them if their pockets are full.
pub fn hand_over(host: &mut dyn ServerHost, p: PlayerRef, stack: ItemStack) {
    if p.give_stack(host, stack.clone()).is_err() {
        let _ = p.entity().spawn_at_location(host, stack, 0.5);
    }
}


#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn every_gift_comes_up() {
        let mut seen = [false; GIFTS.len()];
        for i in 0..1000 {
            seen[pick(i as f64 / 1000.0)] = true;
        }
        assert!(seen.iter().all(|&s| s));
        assert_eq!((pick(0.0), pick(0.99999)), (0, GIFTS.len() - 1));
    }

    #[test]
    fn nearest_chunks_first() {
        let all: Vec<_> = around([3, 4], 1).collect();
        assert_eq!((all.len(), all[0]), (9, [3, 4]));
    }
}
