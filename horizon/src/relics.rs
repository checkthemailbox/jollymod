//! Where the trees, ruins and plants of the dimensions stand (src/relic.rs draws them): the world generation that puts them on
//! a dimension's own land, placing one by hand, and what falls when one is cut (world/RelicFeature and RelicBlock of the
//! Fabric version).
use crate::relic_files::FILES;
use mod_api::{
    BlockKey, BlockPart, BlockState, BlockUpdateFlags, BreakBlockEvent, DatapackField, DatapackFieldKind, DatapackValue, FeatureContext, FeatureError, FeatureType, HostBlockStates, LevelRef, Registrar, ServerHost,
    SetPlacedByEvent,
};
use std::collections::{HashMap, HashSet};
use std::sync::{Mutex, OnceLock};

/// Quarter turns clockwise from north, and the order of the block's states.
const TURNS: [&str; 4] = ["north", "east", "south", "west"];
const STATES: [&str; 4] = ["north", "south", "west", "east"];

type Cell = [i32; 3];

struct Relic {
    /// Where each piece is, seen from the first block, facing north.
    cells: Vec<Cell>,
}

static RELICS: OnceLock<HashMap<BlockKey, Relic>> = OnceLock::new();

/// Where the pieces are, as relic files hold them.
fn cells(b: &[u8]) -> Vec<Cell> {
    let int = |at: usize| i32::from_le_bytes(b[at..at + 4].try_into().unwrap());
    let mut at = 8;
    (0..int(4))
        .map(|_| {
            let cell = std::array::from_fn(|k| b[at + k] as i8 as i32);
            at += 14 + int(at + 10) as usize * 106;
            cell
        })
        .collect()
}

fn turned([x, y, z]: Cell, turn: usize) -> Cell {
    (0..turn).fold([x, y, z], |[x, y, z], _| [-z, y, x])
}

fn plus(a: Cell, b: Cell) -> Cell {
    std::array::from_fn(|k| a[k] + b[k])
}

pub fn register(r: &mut dyn Registrar) {
    let names: HashMap<String, BlockKey> = FILES.iter().map(|(name, _)| (format!("jollymod:{name}"), r.block_key(&format!("jollymod:{name}")))).collect();
    for &key in names.values() {
        r.block_part(key, Relics);
    }
    let _ = RELICS.set(FILES.iter().map(|(name, bytes)| (names[&format!("jollymod:{name}")], Relic { cells: cells(bytes) })).collect());
    let ground = ["frostgrave", "bloodmire", "hollow_woods", "crystal_depths", "ashen_void"].iter().flat_map(|d| ["ground", "rock"].map(|g| format!("jollymod:{d}_{g}")));
    let ground = ground.map(|g| r.block_key(&g)).collect();
    let list = DatapackField::required("relics", DatapackFieldKind::List { element: Box::new(DatapackFieldKind::Identifier), max_len: 64 });
    r.register_feature_type("relic", vec![list], Scatter { names, ground });
}

/// Puts one of some relics on the dimension's own land.
struct Scatter {
    names: HashMap<String, BlockKey>,
    ground: HashSet<BlockKey>,
}

impl FeatureType for Scatter {
    fn place(&self, cx: &mut dyn FeatureContext, origin: [i32; 3]) -> Result<bool, FeatureError> {
        let names: Vec<BlockKey> = match cx.config().get("relics") {
            Some(DatapackValue::List(all)) => all.iter().filter_map(|v| if let DatapackValue::Text(name) = v { self.names.get(name).copied() } else { None }).collect(),
            _ => return Ok(false),
        };
        let empty = |cx: &mut dyn FeatureContext, p: Cell| cx.block(p).is_some_and(|s| cx.is_air(s));
        let Some(ground) = cx.block(plus(origin, [0, -1, 0])).filter(|g| self.ground.contains(&g.block())) else { return Ok(false) };
        if names.is_empty() || !empty(cx, origin) {
            return Ok(false);
        }
        let key = names[cx.random().next_int_bound(names.len() as i32) as usize];
        let turn = cx.random().next_int_bound(4) as usize;
        let flags = BlockUpdateFlags::CLIENTS | BlockUpdateFlags::KNOWN_SHAPE;
        for (i, &cell) in RELICS.get().unwrap()[&key].cells.iter().enumerate() {
            let pos = plus(origin, turned(cell, turn));
            if !cx.ensure_can_write(pos) || !empty(cx, pos) {
                continue; // inside something
            }
            let state = cx.state_with(key, &[("facing", TURNS[turn]), ("part", &i.to_string())]);
            cx.set_block(pos, state, flags);
            if cell[1] > 0 {
                continue;
            }
            for down in 1..=4 {
                let below = plus(pos, [0, -down, 0]);
                if !empty(cx, below) {
                    break;
                }
                cx.set_block(below, ground, flags); // on a slope it would hang in the air
            }
        }
        Ok(true)
    }
}

/// The turn and the piece of a relic's state.
fn read(relic: &Relic, state: BlockState) -> (usize, usize) {
    let parts = relic.cells.len().max(2);
    let facing = STATES[state.ordinal() as usize / parts % 4];
    (TURNS.iter().position(|&t| t == facing).unwrap(), (state.ordinal() as usize % parts).min(relic.cells.len() - 1))
}

fn state(host: &dyn ServerHost, key: BlockKey, relic: &Relic, turn: usize, part: usize) -> Option<BlockState> {
    let facing = STATES.iter().position(|&s| s == TURNS[turn])?;
    host.block_states().states_of(key)?.iter().nth(facing * relic.cells.len().max(2) + part)
}

struct Relics;

#[mod_api::horizon_part]
impl BlockPart for Relics {
    /// The item places the first piece; the rest follows.
    fn set_placed_by(&self, host: &mut dyn ServerHost, event: &mut SetPlacedByEvent<'_>) {
        let key = event.state.block();
        let (Some(relic), Some(air)) = (RELICS.get().and_then(|r| r.get(&key)), host.block_states().states_of(crate::keys::block_key("minecraft:air")).map(|s| s.first())) else { return };
        // from the player's side: the block copied does not turn by itself
        let yaw = event.placer.and_then(|p| p.rotation(host)).map_or(0.0, |r| r[0]);
        let turn = (yaw / 90.0).round().rem_euclid(4.0) as usize;
        let _ = event.level.set_block(host, event.pos, air, BlockUpdateFlags::CLIENTS);
        for (i, &cell) in relic.cells.iter().enumerate() {
            let pos = plus(event.pos, turned(cell, turn));
            let free = event.level.block_state(host, pos).is_some_and(|s| host.block_states().replaceable(s) == Some(true));
            if let Some(piece) = state(host, key, relic, turn, i).filter(|_| free) {
                let _ = event.level.set_block(host, pos, piece, BlockUpdateFlags::CLIENTS | BlockUpdateFlags::NEIGHBORS);
            }
        }
    }
}

/// Pieces players broke since the last tick, and whether what falls drops itself.
static BROKEN: Mutex<Vec<(LevelRef, Cell, BlockState, bool)>> = Mutex::new(Vec::new());

/// shortcut: only what a player cuts brings the rest down; explosions leave it standing
pub fn broken(host: &mut dyn ServerHost, event: &BreakBlockEvent<'_>) {
    if !RELICS.get().is_some_and(|r| r.contains_key(&event.state.block())) {
        return;
    }
    let Some(player) = host.players().acting_player() else { return };
    if let Some(level) = player.entity().level(host) {
        BROKEN.lock().unwrap().push((level, event.pos, event.state, player.is_creative(host) != Some(true)));
    }
}

/// For each level in its own tick: Horizon changes no blocks in another one.
pub fn tick(host: &mut dyn ServerHost, here: LevelRef) {
    let broken: Vec<_> = BROKEN.lock().unwrap().extract_if(.., |b| b.0 == here).collect();
    for (level, gone, was, drop) in broken {
        fall(host, level, gone, was, drop);
    }
}

/// Brings down what is no longer joined to a piece on the ground.
fn fall(host: &mut dyn ServerHost, level: LevelRef, gone: Cell, was: BlockState, drop: bool) {
    let key = was.block();
    let Some(relic) = RELICS.get().and_then(|r| r.get(&key)) else { return };
    if level.block_state(host, gone).is_some_and(|s| s == was) {
        return; // it was not broken after all
    }
    let (turn, part) = read(relic, was);
    let offset = turned(relic.cells[part], turn);
    let origin = [gone[0] - offset[0], gone[1] - offset[1], gone[2] - offset[2]];
    let mut loose: HashMap<Cell, bool> = HashMap::new();
    for (i, &cell) in relic.cells.iter().enumerate() {
        let pos = plus(origin, turned(cell, turn));
        if level.block_state(host, pos).is_some_and(|s| Some(s) == state(host, key, relic, turn, i)) {
            loose.insert(pos, cell[1] == 0);
        }
    }
    let mut firm: Vec<Cell> = loose.iter().filter(|(_, ground)| **ground).map(|(p, _)| *p).collect();
    loose.retain(|_, ground| !*ground);
    while let Some(at) = firm.pop() {
        for (x, y, z) in (0..27).map(|i| (i % 3 - 1, i / 3 % 3 - 1, i / 9 - 1)) {
            let next = plus(at, [x, y, z]);
            if loose.remove(&next).is_some() {
                firm.push(next);
            }
        }
    }
    for pos in loose.into_keys() {
        let _ = level.destroy_block(host, pos, drop, None, false);
    }
}

#[cfg(test)]
mod tests {
    #[test]
    fn a_quarter_turn_takes_north_to_east() {
        assert_eq!(super::turned([0, 2, -3], 1), [3, 2, 0]);
        assert_eq!(super::turned([1, 0, -3], 4), [1, 0, -3]);
    }

    #[test]
    fn every_relic_stands_on_the_ground() {
        for (name, bytes) in super::FILES {
            assert!(super::cells(bytes).iter().any(|c| c[1] == 0), "{name}");
        }
    }
}
