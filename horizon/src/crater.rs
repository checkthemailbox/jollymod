//! A dent that is only there for a few seconds (Crater of the Fabric version). It spreads out from the middle; every batch of
//! blocks, chests with what is in them included, is written to the world's folder before it is taken away. Creatures in it
//! are not hurt by the fall and are put back where they stood. If the server stops meanwhile, the saved batches are put back
//! when it runs again, so the world is never left with the hole.
use crate::jabba::files;
use crate::keys::{self, particle};
use mod_api::{BlockState, BlockUpdateFlags, Compound, Heightmap, HostBlockStates, LevelRef, ServerHost, SoundSource, Tag};
use std::collections::HashMap;
use std::f64::consts::TAU;
use std::sync::Mutex;

/// About a normal view distance: farther out nobody sees it.
const RADIUS: i32 = 192;
const DEPTH: f64 = 28.0;
/// By the clock on the wall: after a hiccup the server runs its ticks faster.
const LASTS: u64 = 5000;
/// Blocks taken away or put back in a tick, so that the server does not stand still.
const BUDGET: usize = 15_000;
const LIMIT: u64 = 256 << 20;

#[derive(Clone, Copy, PartialEq)]
enum Phase {
    /// The server just started: there may be one to put back.
    Unknown,
    Idle,
    Blasting,
    Waiting(u64),
    Restoring,
}

struct Dent {
    phase: Phase,
    dimension: String,
    middle: [i32; 3],
    /// Every column in it, the nearest first.
    columns: Vec<[i32; 2]>,
    next: usize,
    /// Parts written so far: 0.., all there until they are put back.
    parts: usize,
    caught: Vec<u32>,
}

static DENT: Mutex<Dent> = Mutex::new(Dent { phase: Phase::Unknown, dimension: String::new(), middle: [0; 3], columns: Vec::new(), next: 0, parts: 0, caught: Vec::new() });

const META: &str = "crater/meta";

fn part(i: usize) -> String {
    format!("crater/part_{i:04}")
}

pub fn busy() -> bool {
    DENT.lock().unwrap().phase != Phase::Idle
}

pub fn stopped() {
    let mut d = DENT.lock().unwrap();
    (d.phase, d.columns, d.caught) = (Phase::Unknown, Vec::new(), Vec::new());
}

/// Nobody is hurt by the fall into it.
pub fn spares(entity: u32, how: &str) -> bool {
    how == "minecraft:fall" && DENT.lock().unwrap().caught.contains(&entity)
}

/// Whether something that hangs there stays up although its wall is away for a moment.
pub fn holds_up(dimension: &str, pos: [i32; 3]) -> bool {
    let Ok(d) = DENT.try_lock() else { return true };
    !matches!(d.phase, Phase::Unknown | Phase::Idle) && d.dimension == dimension && (pos[0] - d.middle[0]).pow(2) + (pos[2] - d.middle[2]).pow(2) <= (RADIUS + 2).pow(2)
}

fn write(host: &dyn ServerHost, name: &str, tag: Tag) -> Option<()> {
    files::write(host, name, &tag.to_network_bytes().ok()?)
}

fn read(host: &dyn ServerHost, name: &str) -> Option<Compound> {
    match Tag::from_network_bytes(&files::read(host, name)?, Some(LIMIT)).ok()?.0 {
        Tag::Compound(c) => Some(c),
        _ => None,
    }
}

fn numbers(c: &Compound, key: &str) -> Vec<i32> {
    if let Some(Tag::IntArray(v)) = c.get(&key.into()) { v.clone() } else { Vec::new() }
}

fn list<'a>(c: &'a Compound, key: &str) -> &'a [Tag] {
    if let Some(Tag::List(v)) = c.get(&key.into()) { v } else { &[] }
}

/// Starts one. False if there is one already, or if nothing can be saved.
pub fn blast(host: &mut dyn ServerHost, level: LevelRef, middle: [i32; 3]) -> bool {
    let mut d = DENT.lock().unwrap();
    if d.phase != Phase::Idle || files::read(host, META).is_some() {
        return false;
    }
    let Some(dimension) = level.dimension().id(host).map(|k| k.to_string()) else { return false };
    let mut columns: Vec<[i32; 2]> = (-RADIUS..=RADIUS).flat_map(|x| (-RADIUS..=RADIUS).map(move |z| [x, z])).filter(|c| c[0] * c[0] + c[1] * c[1] <= RADIUS * RADIUS).collect();
    columns.sort_by_key(|c| c[0] * c[0] + c[1] * c[1]);
    let reach = [RADIUS as f64 + 8.0, 400.0, RADIUS as f64 + 8.0];
    let near = level.entities_in(host, std::array::from_fn(|k| middle[k] as f64 - reach[k]), std::array::from_fn(|k| middle[k] as f64 + reach[k])).unwrap_or_default();
    let mut creatures = Vec::new();
    d.caught.clear();
    for e in near {
        let (Some(_), Some(id), Some(at)) = (host.living(e), e.uuid(host), e.position(host)) else { continue };
        let turn = e.rotation(host).unwrap_or_default();
        let bits = |v: f64| [(v.to_bits() >> 32) as i32, v.to_bits() as i32];
        let mut all: Vec<i32> = (0..4).map(|i| (id >> (96 - 32 * i)) as i32).collect();
        all.extend(at.iter().flat_map(|&v| bits(v)));
        all.extend(turn.map(|v| v.to_bits() as i32));
        creatures.push(Tag::IntArray(all));
        d.caught.push(e.id());
    }
    if write(host, META, Tag::compound([("dim", Tag::String(dimension.as_str().into())), ("at", Tag::IntArray(middle.to_vec())), ("ent", Tag::List(creatures))])).is_none() {
        return false;
    }
    (d.phase, d.dimension, d.middle, d.columns, d.next, d.parts) = (Phase::Blasting, dimension, middle, columns, 0, 0);
    true
}

pub fn level_tick(host: &mut dyn ServerHost, level: LevelRef) {
    let mut d = DENT.lock().unwrap();
    if d.phase == Phase::Idle {
        return;
    }
    if d.phase == Phase::Unknown {
        // one that a stop or a crash left behind
        let Some(meta) = read(host, META) else {
            d.phase = Phase::Idle;
            return;
        };
        d.dimension = if let Some(Tag::String(s)) = meta.get(&"dim".into()) { s.to_string_lossy() } else { "minecraft:overworld".into() };
        d.middle = numbers(&meta, "at").try_into().unwrap_or_default();
        d.parts = (0..).take_while(|&i| files::read(host, &part(i)).is_some()).count();
        d.phase = Phase::Restoring;
    }
    if host.level(&d.dimension) != Some(level) {
        return;
    }
    match d.phase {
        Phase::Blasting => {
            if take(host, level, &mut d).is_none() {
                d.phase = Phase::Restoring; // it could not be saved: put back what is gone
            } else if d.next >= d.columns.len() {
                d.columns = Vec::new();
                d.phase = Phase::Waiting(crate::clock::millis() + LASTS);
            }
        }
        Phase::Waiting(until) if crate::clock::millis() >= until => d.phase = Phase::Restoring,
        Phase::Restoring => {
            // the last part first: a stop in between leaves parts 0.. for the next start
            if d.parts > 0 {
                if put_back(host, level, &part(d.parts - 1)) {
                    d.parts -= 1;
                }
            } else {
                finish(host, level);
                (d.phase, d.caught) = (Phase::Idle, Vec::new());
            }
        }
        _ => {}
    }
}

/// Saves the next batch of columns, then takes them away. None if they could not be saved.
fn take(host: &mut dyn ServerHost, level: LevelRef, d: &mut Dent) -> Option<()> {
    let air = keys::block(host, "minecraft:air")?;
    let (low, _) = level.height(host)?;
    let mut tops: HashMap<[i32; 2], Option<[Vec<i32>; 2]>> = HashMap::new();
    let (mut palette, mut names): (HashMap<BlockState, i32>, Vec<Tag>) = Default::default();
    let mut blocks: Vec<([i32; 3], i32)> = Vec::new();
    let mut reach = 0.0;
    while d.next < d.columns.len() && blocks.len() < BUDGET {
        let [dx, dz] = d.columns[d.next];
        d.next += 1;
        let (x, z) = (d.middle[0] + dx, d.middle[2] + dz);
        let heights = tops.entry([x >> 4, z >> 4]).or_insert_with(|| {
            if !level.is_loaded(host, [x, 64, z]) {
                return None;
            }
            let c = level.chunk_ref(host, [x >> 4, z >> 4])?;
            let of = |kind| c.heightmap(host, kind).map(|h| h.iter().map(|&v| v as i32).collect::<Vec<i32>>());
            Some([of(Heightmap::MotionBlockingNoLeaves)?, of(Heightmap::WorldSurface)?])
        });
        let Some([grounds, surface]) = heights else { continue };
        let i = ((x & 15) + (z & 15) * 16) as usize;
        let r = ((dx * dx + dz * dz) as f64).sqrt() / RADIUS as f64;
        reach = r;
        // a bowl: deepest in the middle, shallow at the rim
        let bottom = (grounds[i] - (DEPTH * (1.0 - r * r)).round() as i32 - 1).max(low + 1);
        for y in bottom..=surface[i] {
            let Some(state) = level.block_state(host, [x, y, z]).filter(|&s| host.block_states().is_air(s) != Some(true)) else { continue };
            let known = match palette.get(&state) {
                Some(&n) => n,
                None => {
                    names.push(Tag::Compound(host.block_state_nbt(state)?));
                    palette.insert(state, names.len() as i32 - 1);
                    names.len() as i32 - 1
                }
            };
            blocks.push(([x, y, z], known));
        }
    }
    if blocks.is_empty() {
        return Some(());
    }
    let entities: HashMap<BlockState, bool> = palette.keys().map(|&s| (s, host.block_states().has_block_entity(s) != Some(false))).collect();
    let has: Vec<bool> = { let mut v = vec![false; names.len()]; palette.iter().for_each(|(s, &n)| v[n as usize] = entities[s]); v };
    let mut kept = Vec::new();
    for &(at, n) in blocks.iter().filter(|b| has[b.1 as usize]) {
        if let Some(data) = host.block_entity(level, at).and_then(|b| b.data(host)) {
            kept.push(Tag::compound([("at", Tag::IntArray(at.to_vec())), ("data", Tag::Compound(data))]));
        }
        let _ = n;
    }
    let all = [
        ("palette", Tag::List(names)),
        ("pos", Tag::IntArray(blocks.iter().flat_map(|b| b.0).collect())),
        ("state", Tag::IntArray(blocks.iter().map(|b| b.1).collect())),
        ("be", Tag::List(kept)),
    ];
    write(host, &part(d.parts), Tag::compound(all))?;
    d.parts += 1;
    let quiet = BlockUpdateFlags::CLIENTS | BlockUpdateFlags::KNOWN_SHAPE | BlockUpdateFlags::SUPPRESS_DROPS | BlockUpdateFlags::SKIP_BLOCK_ENTITY_SIDE_EFFECTS;
    for &(at, _) in blocks.iter().rev() {
        let _ = level.set_block(host, at, air, quiet);
    }
    let ring = reach * RADIUS as f64;
    for i in 0..24 {
        let (sin, cos) = (i as f64 / 24.0 * TAU + reach * 7.0).sin_cos();
        let at = [d.middle[0] as f64 + cos * ring, d.middle[1] as f64 + 1.0, d.middle[2] as f64 + sin * ring];
        level.send_particles_forced(host, &particle("explosion_emitter"), None, at, [1.0; 3], 0.0, 1);
    }
    if d.parts % 8 == 1 {
        level.play_sound(host, "minecraft:entity.generic.explode", d.middle.map(|v| v as f64), SoundSource::Weather, 30.0, 0.4);
    }
    Some(())
}

/// Puts back one part and deletes its file. False if some of it could not be set yet: then it is tried again.
fn put_back(host: &mut dyn ServerHost, level: LevelRef, name: &str) -> bool {
    let Some(saved) = read(host, name) else { return true };
    let palette: Vec<Option<BlockState>> = list(&saved, "palette").iter().map(|t| if let Tag::Compound(c) = t { host.block_state_from_nbt(c) } else { None }).collect();
    let (places, states) = (numbers(&saved, "pos"), numbers(&saved, "state"));
    let quiet = BlockUpdateFlags::CLIENTS | BlockUpdateFlags::KNOWN_SHAPE | BlockUpdateFlags::SKIP_ON_PLACE;
    let mut whole = true;
    let mut near = [i32::MAX; 2];
    for (at, &n) in places.chunks_exact(3).zip(&states) {
        let Some(Some(state)) = palette.get(n as usize) else { continue };
        let at = [at[0], at[1], at[2]];
        if near != [at[0] >> 4, at[2] >> 4] {
            near = [at[0] >> 4, at[2] >> 4];
            if !level.is_loaded(host, at) {
                level.load_chunk(host, near);
            }
        }
        whole &= level.set_block(host, at, *state, quiet).is_ok();
    }
    for kept in list(&saved, "be") {
        let Tag::Compound(kept) = kept else { continue };
        let (at, Some(Tag::Compound(data))) = (numbers(kept, "at"), kept.get(&"data".into())) else { continue };
        if let Some(b) = <[i32; 3]>::try_from(at).ok().and_then(|at| host.block_entity(level, at)) {
            whole &= b.replace_data(host, data.clone()).is_ok();
        }
    }
    if whole {
        files::delete(host, name);
    }
    whole
}

/// Puts the creatures back where they stood.
fn finish(host: &mut dyn ServerHost, level: LevelRef) {
    let meta = read(host, META).unwrap_or_default();
    let all: HashMap<u128, _> = level.all_entities(host).unwrap_or_default().into_iter().filter_map(|e| Some((e.uuid(host)?, e))).collect();
    for c in list(&meta, "ent") {
        let Tag::IntArray(v) = c else { continue };
        if v.len() != 12 {
            continue;
        }
        let id = v[..4].iter().fold(0u128, |all, &i| all << 32 | i as u32 as u128);
        let place = |k: usize| f64::from_bits((v[4 + k * 2] as u32 as u64) << 32 | v[5 + k * 2] as u32 as u64);
        if let Some(e) = all.get(&id) {
            e.teleport_to(host, [place(0), place(1), place(2)], Some([f32::from_bits(v[10] as u32), f32::from_bits(v[11] as u32)]));
            e.set_velocity(host, [0.0; 3]);
        }
    }
    files::delete(host, META);
}
