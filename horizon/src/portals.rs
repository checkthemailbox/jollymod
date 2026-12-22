//! The portals to the mod's own dimensions (feature/Dimensions of the Fabric version): a frame of an ordinary block, lit with
//! flint and steel or a fire charge. A place in one is as far out as in the world it belongs to.
use crate::items;
use mod_api::{
    AttachmentCodec, AttachmentType, AttributeModifier, AttributeOperation, BlockKey, BlockPart, BlockState, BlockUpdateFlags, ChunkRequestTicket, ChunkTicketState, EntityInsideEvent, EquipmentSlot,
    Hand, Heightmap, Holder, HostBlockStates, HostSide, Identifier, InteractionResult, LevelRandomHost, LevelRef, LevelTicksHost, ModifierLifetime, PlayerRef, Registrar, RightClickBlockEvent,
    ServerHost, SoundSource, Tag, TicketController, UpdateShapeEvent,
};
use std::collections::{HashMap, HashSet};
use std::sync::{Mutex, OnceLock};

/// A dimension, the block its portals are framed with, and the world it belongs to.
const PLACES: [(&str, &str, &str); 5] = [
    ("jollymod:frostgrave", "minecraft:snow_block", "minecraft:overworld"),
    ("jollymod:bloodmire", "minecraft:bone_block", "minecraft:overworld"),
    ("jollymod:hollow_woods", "minecraft:moss_block", "minecraft:overworld"),
    ("jollymod:crystal_depths", "minecraft:amethyst_block", "minecraft:overworld"),
    ("jollymod:ashen_void", "minecraft:purpur_block", "minecraft:the_end"),
];
/// The biggest portal, in blocks; how far an existing one is looked for; how far out room for a new one, and how far if
/// that is on open water; how long to wait for the land there; and how long to stand in one.
const BIGGEST: usize = 21 * 21;
const SEARCH: i32 = 64;
const ROOM: i32 = 16;
const SHORE: i32 = 60; // less than SEARCH, or the way back would not find the first portal
const PATIENCE: u32 = 30 * 20;
const STAND: u32 = 80;

struct Keys {
    portals: Vec<BlockKey>,
    frames: Vec<BlockKey>,
    air: BlockKey,
    fire: BlockKey,
    tickets: TicketController,
}
static KEYS: OnceLock<Keys> = OnceLock::new();

/// Every portal lit or built: which place's, 1 if it stands in that place and 0 in the world it belongs to, and a block of it.
static KNOWN: AttachmentType<Vec<[i32; 5]>> = AttachmentType {
    namespace: "jollymod",
    name: "portals",
    default: Vec::new,
    codec: Some(AttachmentCodec {
        encode: |all| Ok([("all".into(), Tag::IntArray(all.concat()))].into()),
        decode: |c| match c.get(&"all".into()) {
            Some(Tag::IntArray(all)) => Ok(all.chunks_exact(5).filter(|p| (0..PLACES.len() as i32).contains(&p[0])).map(|p| p.try_into().unwrap()).collect()),
            _ => Ok(Vec::new()),
        },
    }),
    copy_on_death: false,
    sync: false,
};
/// The state of air, which a block part cannot look up.
static AIR: OnceLock<BlockState> = OnceLock::new();
/// Portals to forget.
static GONE: Mutex<Vec<[i32; 5]>> = Mutex::new(Vec::new());
static LIT: Mutex<Vec<[i32; 5]>> = Mutex::new(Vec::new());
/// Entities inside a portal since the last tick, and which one.
static INSIDE: Mutex<Vec<(u32, [i32; 3], BlockKey)>> = Mutex::new(Vec::new());

struct Trip {
    /// Where to come out, once a portal is found or built there.
    exit: Option<[i32; 3]>,
    place: usize,
    into: bool,
    at: [i32; 3],
    /// How far out the land is loaded.
    reach: i32,
    tickets: Vec<ChunkRequestTicket>,
    waited: u32,
}

#[derive(Default)]
struct Travellers {
    /// How long each player has stood in a portal, whether they just came out of it, and for how long they have been off it.
    standing: HashMap<u128, (u32, bool, u32)>,
    trips: HashMap<u128, Trip>,
}
static TRAVELLERS: Mutex<Option<Travellers>> = Mutex::new(None);

struct Portal {
    frame: BlockKey,
}

#[mod_api::horizon_part]
impl BlockPart for Portal {
    /// Goes out when its frame is broken.
    fn update_shape(&self, _level: &mut dyn LevelTicksHost, event: &mut UpdateShapeEvent) -> Option<BlockState> {
        let near = event.neighbour.block();
        let (from, to) = (event.pos, event.neighbour_pos);
        let step = [to.x - from.x, to.y - from.y, to.z - from.z];
        let along_x = event.state.ordinal() == 0; // its only property is the axis: x, then z
        let across = step[1] == 0 && (step[0] == 0) == along_x;
        let whole = across || near == event.state.block() || near == self.frame;
        Some(if whole { event.state } else { *AIR.get()? })
    }

    fn entity_inside(&self, _level: &mut dyn LevelRandomHost, event: &mut EntityInsideEvent<'_>) {
        INSIDE.lock().unwrap().push((event.entity as u32, [event.pos.x, event.pos.y, event.pos.z], event.state.block()));
    }
}

pub fn register(r: &mut dyn Registrar) {
    let portals: Vec<BlockKey> = PLACES.iter().map(|(name, ..)| r.block_key(&format!("{name}_portal"))).collect();
    let frames: Vec<BlockKey> = PLACES.iter().map(|(_, frame, _)| r.block_key(frame)).collect();
    for (&portal, &frame) in portals.iter().zip(&frames) {
        r.block_part(portal, Portal { frame });
    }
    let _ = KEYS.set(Keys { portals, frames, air: r.block_key("minecraft:air"), fire: r.block_key("minecraft:fire"), tickets: r.register_ticket_controller("portals", false) });
}

fn at(p: [i32; 3], x: i32, y: i32, z: i32) -> [i32; 3] {
    [p[0] + x, p[1] + y, p[2] + z]
}

/// Lights a portal when somebody clicks the inside of a whole frame. True if it did.
pub fn clicked(host: HostSide, event: &mut RightClickBlockEvent<'_>) -> bool {
    let click = event.click;
    let HostSide::Server(host) = host else { return false };
    let (Some(keys), Some(player), Some(stack)) = (KEYS.get(), host.player(click.player), click.stack) else { return false };
    let tool = stack.item().id(host);
    let Some(level) = player.entity().level(host).filter(|_| ["minecraft:flint_and_steel", "minecraft:fire_charge"].contains(&tool.as_str())) else { return false };
    let Some(frame) = level.block_state(host, click.pos).map(|s| s.block()) else { return false };
    let from = at(click.pos, click.hit.face[0], click.hit.face[1], click.hit.face[2]);
    if player.may_build(host) == Some(false) || !light(host, level, from, frame, keys) {
        return false;
    }
    level.play_sound(host, "minecraft:item.flintandsteel.use", from.map(|v| v as f64 + 0.5), SoundSource::Blocks, 1.0, 1.0);
    if tool == "minecraft:fire_charge" {
        items::use_one(host, player);
    } else if let Some(hand) = host.living(player.entity()) {
        let slot = if click.hand == Hand::Main { EquipmentSlot::MainHand } else { EquipmentSlot::OffHand };
        let _ = hand.hurt_and_break(host, slot, 1);
    }
    *event.cancellation_result = InteractionResult::Success;
    true
}

/// The state of a portal along x or z.
fn lit(host: &dyn ServerHost, portal: BlockKey, along_x: bool) -> Option<BlockState> {
    host.block_states().states_of(portal)?.iter().nth(!along_x as usize)
}

/// The blocks are set so that they do not look at each other yet, or the first would go out for want of the rest.
fn quiet() -> BlockUpdateFlags {
    BlockUpdateFlags::CLIENTS | BlockUpdateFlags::KNOWN_SHAPE
}

/// Fills the frame around a spot with the portal that belongs to it. False if there is no whole frame, or not in this world.
fn light(host: &mut dyn ServerHost, level: LevelRef, from: [i32; 3], frame: BlockKey, keys: &Keys) -> bool {
    let here = level.dimension().id(host).unwrap_or_default();
    let Some(place) = keys.frames.iter().position(|&f| f == frame).filter(|&p| here == PLACES[p].0 || here == PLACES[p].2) else { return false };
    for along_x in [true, false] {
        let (Some(inside), Some(state)) = (inside(host, level, from, along_x, frame, keys), lit(host, keys.portals[place], along_x)) else { continue };
        for &p in &inside {
            let _ = level.set_block(host, p, state, quiet());
        }
        let low = inside.iter().min_by_key(|p| p[1]).copied().unwrap_or(from);
        LIT.lock().unwrap().push([place as i32, (here == PLACES[place].0) as i32, low[0], low[1], low[2]]);
        return true;
    }
    false
}

/// The empty blocks inside a frame standing along an axis, of any shape with room for a player; None if it is open.
fn inside(host: &dyn ServerHost, level: LevelRef, start: [i32; 3], along_x: bool, frame: BlockKey, keys: &Keys) -> Option<HashSet<[i32; 3]>> {
    let side = |p: [i32; 3], by: i32| if along_x { at(p, by, 0, 0) } else { at(p, 0, 0, by) };
    let (mut found, mut open) = (HashSet::new(), vec![start]);
    while let Some(p) = open.pop() {
        let there = level.block_state(host, p)?.block();
        if there == frame || found.contains(&p) {
            continue;
        }
        if ![keys.air, keys.fire].contains(&there) || found.len() >= BIGGEST {
            return None;
        }
        found.insert(p);
        open.extend([at(p, 0, 1, 0), at(p, 0, -1, 0), side(p, 1), side(p, -1)]);
    }
    let room = |&p: &[i32; 3]| [at(p, 0, 1, 0), at(p, 0, 2, 0), side(p, 1), at(side(p, 1), 0, 1, 0)].iter().all(|n| found.contains(n));
    found.iter().any(room).then_some(found)
}

pub fn tick(host: &mut dyn ServerHost) {
    let Some(keys) = KEYS.get() else { return };
    if let Some(air) = host.block_states().states_of(keys.air).filter(|_| AIR.get().is_none()) {
        let _ = AIR.set(air.first());
    }
    let new = std::mem::take(&mut *LIT.lock().unwrap());
    let gone = std::mem::take(&mut *GONE.lock().unwrap());
    if !new.is_empty() {
        let mut all = KNOWN.get(host, Holder::Level).unwrap_or_default();
        all.retain(|k| !gone.contains(k) && !new.contains(k));
        all.extend(new);
        let _ = KNOWN.set(host, Holder::Level, all);
    }
    let mut touching: HashMap<u32, ([i32; 3], BlockKey)> = HashMap::new();
    for (entity, pos, block) in std::mem::take(&mut *INSIDE.lock().unwrap()) {
        touching.insert(entity, (pos, block));
    }
    // shortcut: only players travel; the block is a nether portal to the game, which this keeps from taking anything there
    for &entity in touching.keys() {
        if let Some(e) = host.entity(entity) {
            e.set_portal_cooldown(host, 20);
        }
    }
    let mut guard = TRAVELLERS.lock().unwrap();
    let all = guard.get_or_insert_default();
    let players = host.players().server_players();
    for &player in &players {
        stride(host, player);
        let id = player.uuid();
        let Some(&(pos, block)) = touching.get(&player.entity().id()) else {
            // between two worlds they are in no portal for a moment
            if let Some((stood, arrived, off)) = all.standing.get_mut(&id) {
                (*stood, *off) = (0, *off + 1);
                *arrived &= *off < 40;
            }
            continue;
        };
        let (stood, arrived, off) = all.standing.entry(id).or_default();
        (*stood, *off) = (*stood + 1, 0);
        let wait = if player.is_creative(host) == Some(true) { 1 } else { STAND };
        if *arrived || *stood < wait || all.trips.contains_key(&id) {
            continue;
        }
        let (Some(place), Some(level)) = (keys.portals.iter().position(|&p| p == block), player.entity().level(host)) else { continue };
        let into = level.dimension().id(host).is_none_or(|d| d != PLACES[place].0);
        let near = KNOWN.get(host, Holder::Level).unwrap_or_default().into_iter().filter(|k| k[0] == place as i32 && k[1] == into as i32);
        let far = |k: &[i32; 5]| ((k[2] - pos[0]) as i64).pow(2) + ((k[4] - pos[2]) as i64).pow(2);
        let known = near.filter(|k| (k[2] - pos[0]).abs() <= SEARCH && (k[4] - pos[2]).abs() <= SEARCH).min_by_key(far);
        let to = known.map_or(pos, |k| [k[2], k[3], k[4]]);
        let there = if into { PLACES[place].0 } else { PLACES[place].2 };
        let Some(there) = host.level(there) else {
            // nobody has been there since the server started: a command that looks there opens it, for the next tick
            host.commands().run_command(&format!("execute in {there} run seed"));
            continue;
        };
        let tickets = load(host, there, to, ROOM, keys);
        all.trips.insert(id, Trip { exit: None, place, into, at: to, reach: ROOM, tickets, waited: 0 });
    }
    let mut over = Vec::new();
    for (&id, trip) in &mut all.trips {
        trip.waited += 1;
        let player = host.player(id).filter(|p| touching.contains_key(&p.entity().id()));
        if player.is_some() && trip.exit.is_none() && trip.waited < PATIENCE {
            continue;
        }
        if let (Some(player), Some(exit)) = (player, trip.exit) {
            arrive(host, player, trip, exit);
            all.standing.insert(id, (0, true, 0)); // it takes nobody back before they have stepped out of it
        }
        for ticket in trip.tickets.drain(..) {
            ticket.release(host);
        }
        over.push(id);
    }
    for id in over {
        all.trips.remove(&id);
    }
}

/// Finds or builds the portals to come out of, in the level that is being ticked: Horizon takes no blocks in another one.
pub fn level_tick(host: &mut dyn ServerHost, level: LevelRef) {
    let (Some(keys), Some(here)) = (KEYS.get(), level.dimension().id(host)) else { return };
    let mut guard = TRAVELLERS.lock().unwrap();
    for trip in guard.iter_mut().flat_map(|t| t.trips.values_mut()) {
        let to = if trip.into { PLACES[trip.place].0 } else { PLACES[trip.place].2 };
        if here != to || trip.exit.is_some() || trip.tickets.iter().any(|t| t.state(host) != Some(ChunkTicketState::Ready)) {
            continue;
        }
        let portal = keys.portals[trip.place];
        let is_portal = |host: &dyn ServerHost, p: [i32; 3]| level.block_state(host, p).is_some_and(|s| s.block() == portal);
        let mut exit = trip.at;
        if !is_portal(host, exit) {
            let entry = |p: [i32; 3]| [trip.place as i32, trip.into as i32, p[0], p[1], p[2]];
            let Some(built) = build(host, level, trip, keys) else {
                if trip.reach == ROOM {
                    trip.reach = SHORE;
                    trip.tickets = load(host, level, trip.at, SHORE, keys);
                }
                continue;
            };
            LIT.lock().unwrap().push(entry(built));
            GONE.lock().unwrap().push(entry(exit)); // if there was one, it is broken by now
            exit = built;
        }
        while is_portal(host, at(exit, 0, -1, 0)) {
            exit[1] -= 1;
        }
        trip.exit = Some(exit);
    }
}

/// Takes a player to the other side.
fn arrive(host: &mut dyn ServerHost, player: PlayerRef, trip: &Trip, exit: [i32; 3]) {
    let dimension = if trip.into { PLACES[trip.place].0 } else { PLACES[trip.place].2 };
    let to = [exit[0] as f64 + 0.5, exit[1] as f64, exit[2] as f64 + 0.5];
    if player.entity().teleport_to_level(host, dimension, to, None) {
        if let Some(level) = host.level(dimension) {
            level.play_sound(host, "minecraft:block.portal.travel", to, SoundSource::Blocks, 0.25, 1.0);
        }
    }
}

/// Loads the land around a place.
fn load(host: &mut dyn ServerHost, level: LevelRef, at: [i32; 3], reach: i32, keys: &Keys) -> Vec<ChunkRequestTicket> {
    let chunks = |k: usize| (at[k] - reach - 1).div_euclid(16)..=(at[k] + reach + 2).div_euclid(16);
    chunks(0).flat_map(|x| chunks(2).map(move |z| [x, z])).filter_map(|c| level.request_chunk(host, c, keys.tickets, true)).collect()
}

/// Builds a portal near a place, on firm ground under the sky if there is any. Returns a block of it.
fn build(host: &mut dyn ServerHost, level: LevelRef, trip: &Trip, keys: &Keys) -> Option<[i32; 3]> {
    let (near, place, reach) = (trip.at, trip.place, trip.reach);
    let shape = level.dimension_shape(host)?;
    let top = shape.min_y + shape.logical_height - 7;
    let columns: Vec<(i32, i32)> = (-reach..=reach).flat_map(|x| (-reach..=reach).map(move |z| (near[0] + x, near[2] + z))).collect();
    let mut chunks: HashMap<[i32; 2], Vec<i16>> = HashMap::new();
    let mut heights = Vec::new();
    for &(x, z) in &columns {
        let chunk = [x.div_euclid(16), z.div_euclid(16)];
        if !chunks.contains_key(&chunk) {
            chunks.insert(chunk, level.chunk_ref(host, chunk)?.heightmap(host, Heightmap::MotionBlockingNoLeaves)?);
        }
        heights.push(chunks[&chunk][(x.rem_euclid(16) + z.rem_euclid(16) * 16) as usize] as i32);
    }
    let surface = |k: usize| heights[k].min(top);
    let mut spots: Vec<[i32; 3]> = Vec::new();
    for (k, &(x, z)) in columns.iter().enumerate() {
        // under a roof any cave will do, else only the land under the sky
        let highest = surface(k) + 1;
        spots.extend((if shape.has_ceiling { shape.min_y + 6 } else { highest - 1 }..=highest).map(|y| [x, y - 1, z]));
    }
    spots.sort_by_key(|p| (0..3).filter(|&k| k != 1 || shape.has_ceiling).map(|k| ((p[k] - near[k]) as i64).pow(2)).sum::<i64>());
    let found = spots.into_iter().find(|&p| room(host, level, p));
    if found.is_none() && reach == ROOM {
        return None;
    }
    let floor = found.unwrap_or([near[0], if shape.has_ceiling { near[1] } else { surface(columns.len() / 2) }.clamp(top.min(64), top), near[2]]);
    let frame = host.block_states().states_of(keys.frames[place])?.first();
    let air = host.block_states().states_of(keys.air)?.first();
    let portal = lit(host, keys.portals[place], true)?;
    let all = BlockUpdateFlags::CLIENTS | BlockUpdateFlags::NEIGHBORS;
    for x in -1..=2 {
        for z in -1..=1 {
            for y in found.is_some() as i32..=4 {
                let _ = level.set_block(host, at(floor, x, y, z), if y == 0 { frame } else { air }, all);
            }
        }
        for y in (0..=4).filter(|&y| !(0..=1).contains(&x) || y == 0 || y == 4) {
            let _ = level.set_block(host, at(floor, x, y, 0), frame, all);
        }
    }
    for x in 0..=1 {
        for y in 1..=3 {
            let _ = level.set_block(host, at(floor, x, y, 0), portal, quiet());
        }
    }
    Some(at(floor, 0, 1, 0))
}

/// Firm ground four wide and three deep, and nothing but air or plants above it.
fn room(host: &dyn ServerHost, level: LevelRef, floor: [i32; 3]) -> bool {
    let states = host.block_states();
    (-1..=2).all(|x| {
        (-1..=1).all(|z| {
            level.block_state(host, at(floor, x, 0, z)).is_some_and(|s| states.is_solid_render(s) == Some(true))
                && (1..=4).all(|y| level.block_state(host, at(floor, x, y, z)).is_some_and(|s| states.replaceable(s) == Some(true) && level.fluid_height(host, at(floor, x, y, z)).is_none_or(|h| h <= 0.0)))
        })
    })
}

/// In the mod's dimensions players walk up a whole block: the land looks smooth there, so having to jump feels wrong.
fn stride(host: &mut dyn ServerHost, player: PlayerRef) {
    let (Some(living), Some(level), Ok(id)) = (host.living(player.entity()), player.entity().level(host), Identifier::parse("jollymod:stride")) else { return };
    let here = level.dimension().id(host).is_some_and(|d| PLACES.iter().any(|p| p.0 == d));
    const STEP: &str = "minecraft:step_height";
    let has = living.attribute_modifiers(host, STEP).unwrap_or_default().iter().any(|m| m.id == id);
    if here && !has {
        living.add_attribute_modifier(host, STEP, AttributeModifier::new(id, 0.5, AttributeOperation::AddValue), ModifierLifetime::Transient);
    } else if !here && has {
        living.remove_attribute_modifier(host, STEP, &id);
    }
}
