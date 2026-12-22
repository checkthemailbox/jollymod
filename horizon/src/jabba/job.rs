//! A tame Jabba's job (JabbaJob of the Fabric version): he crawls far out into land nobody lives in, breaks real blocks there
//! with the tools he was given and carries what they drop back to his owner. `trips` remembers where he is.
use super::goods::{self, Choice, Good, Kind, SURFACE};
use super::plan::Plan;
use super::{files, trips, TICKETS};
use crate::keys::dice;
use mod_api::{
    BlockKey, BlockShapeKind, BlockState, BlockUpdateFlags, BiomeSearch, ChunkRequestTicket, ChunkTicketState, Compound, EntityRef, Hand, Heightmap, HostBlockStates, ItemStack, LevelRef,
    LivingRef, MobRef, PlayerRef, Registrar, ServerHost, SoundSource, Tag, Text, TicketOwner,
};
use std::collections::HashMap;
use std::sync::OnceLock;

/// The worlds he works in, numbered as in `Good::level`.
pub const WORLDS: [&str; 3] = ["minecraft:overworld", "minecraft:the_nether", "minecraft:the_end"];
/// Blocks he goes at least before he starts.
const FAR: f64 = 800.0;
/// For a schematic he breaks at most this many of a kind himself; the rest only takes him time. Two hours of crafting at most.
const BY_HAND: u32 = 256;
const CRAFTING: f64 = 144_000.0;
/// Ticks for each block he builds, and for each he clears away or puts back.
const BUILD_PACE: i32 = 8;
const CLEAR_PACE: i32 = 4;
/// Ticks he works at most (ten minutes).
const SHIFT: i32 = 12000;
/// Players were near this land for longer than this many ticks in all: it may be somebody's base.
const LIVED_IN: f32 = 3600.0;
const SPEED: f64 = 0.6;
/// How far from here a Nether portal may be, as far as the game looks for one too.
const PORTAL: i32 = 128;
const REACH: i32 = 3;
const ORE_REACH: i32 = 6;
/// Full chunks around him, in chunks: he works within this distance.
pub const RADIUS: i32 = 3;
const SITE: i32 = RADIUS * 16 - 8;
const LANE: i32 = 11;
/// Builds he can remember: every one is a file of up to 4 MB.
const MEMORY: usize = 32;
/// Ticks he waits for the land on the other side of a portal.
const WAIT: i32 = 60 * 20;

/// A builder comes back with his materials, is Ready until his owner picks the spot, and then does his Building.
#[derive(Clone, Copy, PartialEq, Eq, Debug, Default)]
pub enum Phase {
    #[default]
    Out,
    Work,
    Back,
    Ready,
    Building,
}

pub const PHASES: [Phase; 5] = [Phase::Out, Phase::Work, Phase::Back, Phase::Ready, Phase::Building];

/// One place he goes to: what he breaks there (none: nothing), how many, and the ticks he crafts then.
#[derive(Clone, Copy)]
struct Stop {
    level: usize,
    choice: Option<usize>,
    need: u32,
    craft: i32,
}

#[derive(Clone, Default)]
pub struct Built {
    pub id: u128,
    pub name: String,
    pub dim: String,
    pub at: [i32; 3],
    pub turn: i32,
    pub blocks: i32,
}

type Pos = [i32; 3];

/// Him and the world, for one tick.
pub struct Cx<'a> {
    pub host: &'a mut dyn ServerHost,
    pub e: EntityRef,
    pub level: LevelRef,
    pub dim: String,
    pub at: [f64; 3],
    pub id: u128,
    pub owner: Option<PlayerRef>,
}

#[derive(Default)]
pub struct Job {
    pub kind: Kind,
    pub phase: Phase,
    home: Pos,
    site: Pos,
    worked: i32,
    moves: i32,
    /// Bits of the choices his owner picked. None of a kind: whatever he finds.
    pub picked: u32,
    /// Which pick he is after now, or the stop he is at; the blocks he broke.
    turn: usize,
    broken: i32,
    /// Ticks he still has to come home by himself; then he is teleported to his owner.
    patience: i32,
    /// What he was asked to get, how many, and how many blocks for it he has.
    fetch: Option<&'static Good>,
    fetch_count: u32,
    fetched: u32,
    crafted: i32,
    /// Where he goes for it all, worked out again after a restart.
    stops: Option<Vec<Stop>>,
    /// The Nether portal near where he set off.
    gate: Option<Pos>,
    /// This trip goes through a portal to here (the Nether or the End), where he gets what he was sent for.
    away: Option<usize>,
    /// Waiting for the land on the other side of the portal, for how long already, or just through it.
    waited: i32,
    waiting: Vec<ChunkRequestTicket>,
    landed: Option<Landing>,
    /// What he builds; read from his file again after a restart.
    plan: Option<Plan>,
    plan_name: String,
    gathered: bool,
    corner: Pos,
    /// A quarter turn each; what he does now (see `build`), how far he is, and what he put right on this round.
    plan_turn: i32,
    stage: i32,
    cursor: usize,
    repaired: i32,
    /// What he has built, oldest first. The schematic of each is kept in a file named after its id.
    pub builds: Vec<Built>,
    /// The one he tears down now, and what was there before it, by cell of its plan.
    wreck: u128,
    land: Option<Vec<BlockState>>,
    // mining: a shaft down, then tunnels side by side
    trail: Vec<Pos>,
    heading: usize,
    deep: bool,
    turn_right: bool,
    lane: i32,
    stuck: i32,
    aside: i32,
    // not saved: found again after a restart
    queue: Vec<Pos>,
    breaking: Option<Pos>,
    next: Option<Pos>,
    roam: Option<Pos>,
    bare: Option<Pos>,
    pace: i32,
    break_ticks: i32,
    break_time: i32,
    check: i32,
    climb: i32,
    last_distance: f64,
    /// Which land is kept loaded for him.
    kept: Option<(String, [i32; 2])>,
}

/// What he does once he is through a portal.
#[derive(Clone, Copy, PartialEq)]
enum Landing {
    Here,
    /// In the Overworld, on to another portal.
    Onward(usize, Pos),
}

const HEADINGS: [[i32; 2]; 4] = [[0, -1], [1, 0], [0, 1], [-1, 0]];

struct Keys {
    air: BlockKey,
    nether_portal: BlockKey,
    end_portal: BlockKey,
    dirt: Vec<BlockKey>,
    better: Vec<BlockKey>,
}
static KEYS: OnceLock<Keys> = OnceLock::new();

pub fn register(r: &mut dyn Registrar) {
    let mut all = |names: &[&str]| names.iter().map(|n| r.block_key(&format!("minecraft:{n}"))).collect::<Vec<_>>();
    let one = all(&["air", "nether_portal", "end_portal"]);
    let dirt = all(&["dirt", "grass_block", "coarse_dirt", "podzol", "rooted_dirt", "mycelium", "farmland", "dirt_path"]);
    let better = all(&["sand", "red_sand", "suspicious_sand", "gravel", "clay", "mud"]);
    let _ = KEYS.set(Keys { air: one[0], nether_portal: one[1], end_portal: one[2], dirt, better });
}

fn keys() -> &'static Keys {
    KEYS.get().unwrap()
}

pub fn end_portal() -> BlockKey {
    keys().end_portal
}

fn flat(a: Pos, b: Pos) -> f64 {
    ((a[0] - b[0]) as f64).hypot((a[2] - b[2]) as f64)
}

fn far(a: [f64; 3], b: [f64; 3]) -> f64 {
    (0..3).map(|k| (a[k] - b[k]).powi(2)).sum::<f64>().sqrt()
}

fn sqr(a: Pos, b: Pos) -> i64 {
    (0..3).map(|k| (a[k] as i64 - b[k] as i64).pow(2)).sum()
}

fn block_of(at: [f64; 3]) -> Pos {
    at.map(|v| v.floor() as i32)
}

/// The middle of a block's floor.
fn foot(p: Pos) -> [f64; 3] {
    [p[0] as f64 + 0.5, p[1] as f64, p[2] as f64 + 0.5]
}

fn up(p: Pos, by: i32) -> Pos {
    [p[0], p[1] + by, p[2]]
}

fn cut(text: &str, most: usize) -> String {
    if text.chars().count() <= most { text.into() } else { text.chars().take(most - 3).collect::<String>() + "..." }
}

fn quiet() -> BlockUpdateFlags {
    BlockUpdateFlags::CLIENTS | BlockUpdateFlags::KNOWN_SHAPE | BlockUpdateFlags::SUPPRESS_DROPS
}

/// The name players know an item by.
fn title(_host: &dyn ServerHost, id: &str) -> String {
    let id = if id.contains(':') { id.to_string() } else { format!("minecraft:{id}") };
    goods::name(&id)
}

impl Cx<'_> {
    pub fn block(&self) -> Pos {
        block_of(self.at)
    }

    fn mob(&self) -> MobRef {
        MobRef::new(self.e)
    }

    pub fn living(&self) -> Option<LivingRef> {
        self.host.living(self.e)
    }

    fn state(&self, p: Pos) -> Option<BlockState> {
        self.level.block_state(self.host, p)
    }

    fn is(&self, p: Pos, block: BlockKey) -> bool {
        self.state(p).is_some_and(|s| s.block() == block)
    }

    fn is_air(&self, s: BlockState) -> bool {
        self.host.block_states().is_air(s) == Some(true)
    }

    /// Whether the land at a block is finished.
    fn ready(&self, x: i32, z: i32) -> bool {
        self.level.is_loaded(self.host, [x, 64, z])
    }

    fn wet(&self, p: Pos) -> bool {
        self.level.fluid_height(self.host, p).is_some_and(|h| h > 0.0)
    }

    fn tagged(&self, s: BlockState, tag: &str) -> bool {
        self.host.block_in_tag(s.block(), tag) == Some(true)
    }

    fn overworld(&self) -> bool {
        self.dim == WORLDS[0]
    }

    pub fn tell(&mut self, what: &str) {
        self.say(Text::literal(what));
    }

    fn say(&mut self, what: Text) {
        let Some(owner) = self.owner else { return };
        let name = self.e.name(self.host).unwrap_or_else(|| "Jabba".into());
        let _ = owner.tell(self.host, crate::tpa::text(&format!("{name} "), "green").append(what));
    }

    fn swing(&mut self) {
        if let Some(l) = self.living() {
            l.swing(self.host, Hand::Main, false);
        }
    }

    fn face(&mut self, x: f64, z: f64) {
        let yaw = z.atan2(x).to_degrees() as f32 - 90.0;
        self.e.set_rotation(self.host, yaw, 0.0);
        let _ = self.e.set_body_yaw(self.host, yaw);
        self.e.set_head_yaw(self.host, yaw);
    }

    /// Moves him a little straight towards a point, through anything. True once he is there.
    fn step(&mut self, to: [f64; 3]) -> bool {
        let way: [f64; 3] = std::array::from_fn(|k| to[k] - self.at[k]);
        let distance = far(to, self.at);
        self.mob().stop(self.host);
        self.e.set_no_gravity(self.host, true);
        self.e.set_no_physics(self.host, true);
        self.e.set_velocity(self.host, [0.0; 3]);
        self.e.reset_fall_distance(self.host);
        if way[0] * way[0] + way[2] * way[2] > 0.001 {
            self.face(way[0], way[2]);
        }
        let part = if distance <= SPEED { 1.0 } else { SPEED / distance };
        let there: [f64; 3] = std::array::from_fn(|k| self.at[k] + way[k] * part);
        if !self.ready(there[0].floor() as i32, there[2].floor() as i32) {
            return false; // still being made
        }
        if distance > 1e-6 {
            self.e.move_self(self.host, way.map(|w| w * part));
            self.at = self.e.position(self.host).unwrap_or(there);
        }
        distance <= SPEED
    }

    fn stay(&mut self) {
        self.step(self.at);
    }

    /// The same in the Nether and the End, where he has to wait for the land ahead.
    fn fly(&mut self, to: [f64; 3]) -> bool {
        let distance = far(to, self.at).max(1e-6);
        let ahead: [f64; 3] = std::array::from_fn(|k| self.at[k] + (to[k] - self.at[k]) / distance * 16.0);
        if !self.ready(ahead[0].floor() as i32, ahead[2].floor() as i32) {
            self.stay();
            return false;
        }
        self.step(to)
    }

    pub fn let_go(&mut self) {
        if self.e.no_physics(self.host) == Some(true) {
            self.e.set_no_gravity(self.host, false);
            self.e.set_no_physics(self.host, false);
        }
    }

    fn top(&self, kind: Heightmap, x: i32, z: i32) -> Option<i32> {
        let all = self.level.chunk_ref(self.host, [x >> 4, z >> 4])?.heightmap(self.host, kind)?;
        all.get(((x & 15) + (z & 15) * 16) as usize).map(|&h| h as i32)
    }

    /// Where he can stand in a column: on the ground or on water, not on top of trees.
    fn surface(&self, x: i32, z: i32) -> i32 {
        let Some(mut y) = self.top(Heightmap::MotionBlockingNoLeaves, x, z) else { return self.at[1].floor() as i32 };
        let low = self.level.height(self.host).map_or(-64, |h| h.0);
        while y > low {
            if self.state([x, y, z]).is_some_and(|s| !self.is_air(s) && !self.tagged(s, "minecraft:logs") && !self.tagged(s, "minecraft:leaves")) {
                break;
            }
            y -= 1;
        }
        y + 1
    }

    fn standing(&self) -> Pos {
        let [x, _, z] = self.block();
        [x, self.surface(x, z), z]
    }

    fn in_border(&self, x: i32, z: i32) -> bool {
        // the edges, west, north, east and south, with 64 blocks to spare
        self.level.world_border(self.host).is_none_or(|b| {
            let (x, z) = (x as f64, z as f64);
            x > b[0] + 64.0 && z > b[1] + 64.0 && x < b[2] - 64.0 && z < b[3] - 64.0
        })
    }

    /// The nearest place with the land that a pick is found in.
    fn right_land(&self, from: Pos, pick: Option<&Choice>) -> Option<Pos> {
        let Some((pick, land)) = pick.and_then(|p| Some((p, p.land.as_ref()?))) else { return Some(from) };
        // coarse on purpose: the server stands still while it looks. Only caves need a look at every height
        let (step, tall) = if pick.depth < SURFACE { (128, 128) } else if matches!(pick.icon, "gravel" | "clay") { (32, 4096) } else { (64, 4096) };
        let found = self.level.find_closest_biome(self.host, &format!("#{land}"), BiomeSearch::new([from[0], 64, from[2]], 4000, step, tall))?.position;
        self.in_border(found[0], found[2]).then_some(found)
    }

    fn on_land(&self, at: Pos, pick: &Choice) -> bool {
        let Some(land) = &pick.land else { return true };
        self.level.biome_at(self.host, at).is_some_and(|b| self.level.biome_in_tag(self.host, &b, land) == Some(true))
    }

    /// The chunks around him that players spent time in. The game only tells how hard it is there, which that time adds to.
    fn lived_in(&self) -> Vec<[i32; 2]> {
        let [x, y, z] = self.block();
        let around = (-RADIUS..=RADIUS).flat_map(|dx| (-RADIUS..=RADIUS).map(move |dz| [(x >> 4) + dx, (z >> 4) + dz]));
        let hard: Vec<([i32; 2], mod_api::Difficulty)> =
            around.filter(|c| self.ready(c[0] << 4, c[1] << 4)).filter_map(|c| Some((c, self.level.local_difficulty(self.host, [c[0] << 4, y, c[1] << 4])?))).collect();
        let least = hard.iter().map(|h| h.1.effective).fold(f32::MAX, f32::min);
        let ticks = |d: &mod_api::Difficulty| (d.effective - least) / d.base.max(1) as f32 / [1.0, 0.375, 0.75, 1.0][d.base.min(3) as usize] * 3_600_000.0;
        hard.iter().filter(|h| ticks(&h.1) > LIVED_IN).map(|h| h.0).collect()
    }

    /// Looks in many directions and takes the spot farthest from every player and their bed, in the right land.
    fn far_away(&self, pick: Option<&Choice>) -> Option<Pos> {
        let home = self.block();
        let mut people = vec![home];
        for p in self.host.players().server_players() {
            if p.entity().level(self.host) == Some(self.level) {
                people.extend(p.entity().block_position(self.host));
            }
            if let Some(Some(bed)) = p.respawn_config(self.host) {
                if bed.position.dimension().to_string() == WORLDS[0] {
                    let b = bed.position.pos();
                    people.push([b.x, b.y, b.z]);
                }
            }
        }
        let distance = |p: Pos| people.iter().map(|&q| flat(p, q)).fold(f64::MAX, f64::min);
        let mut spots: Vec<Pos> = (0..24)
            .map(|_| {
                let (angle, r) = (dice() * std::f64::consts::TAU, FAR * (1.0 + dice() * 0.5));
                [home[0] + (angle.cos() * r) as i32, home[1], home[2] + (angle.sin() * r) as i32]
            })
            .filter(|p| self.in_border(p[0], p[2]))
            .collect();
        spots.sort_by(|&a, &b| distance(b).total_cmp(&distance(a)));
        spots.iter().take(4).find_map(|&spot| self.right_land(spot, pick).filter(|&p| distance(p) >= (FAR * 0.9).min(distance(spot))))
    }

    /// Every block of a kind in the loaded land around a place.
    fn find_all(&self, at: Pos, reach: i32, wanted: &[BlockKey]) -> Vec<Pos> {
        let mut found = Vec::new();
        for cx in at[0] - reach >> 4..=at[0] + reach >> 4 {
            for cz in at[2] - reach >> 4..=at[2] + reach >> 4 {
                if !self.ready(cx << 4, cz << 4) {
                    continue;
                }
                let Some(chunk) = self.level.chunk_ref(self.host, [cx, cz]) else { continue };
                let mut sections: Vec<i32> = wanted.iter().filter_map(|&b| chunk.sections_with_block(self.host, b)).flatten().collect();
                sections.sort();
                sections.dedup();
                for s in sections.into_iter().filter(|s| (s * 16 + 15 >= at[1] - reach) && s * 16 <= at[1] + reach) {
                    for i in 0..4096 {
                        let p = [(cx << 4) + (i & 15), s * 16 + (i >> 8), (cz << 4) + (i >> 4 & 15)];
                        if (0..3).all(|k| (p[k] - at[k]).abs() <= reach) && self.state(p).is_some_and(|s| wanted.contains(&s.block())) {
                            found.push(p);
                        }
                    }
                }
            }
        }
        found
    }

    /// The nearest Nether portal, at its foot.
    fn portal(&self) -> Option<Pos> {
        let at = self.block();
        let mut found = self.find_all(at, PORTAL, &[keys().nether_portal]).into_iter().min_by_key(|&p| sqr(p, at))?;
        while self.is(up(found, -1), keys().nether_portal) {
            found[1] -= 1;
        }
        Some(found)
    }

    fn open(&self, p: Pos) -> bool {
        self.state(p).is_some_and(|s| self.level.block_shape(self.host, s, p, BlockShapeKind::Collision).is_some_and(|b| b.is_empty())) && !self.wet(p)
    }

    fn hard(&self, s: BlockState) -> bool {
        self.host.block_states().destroy_speed(s).is_none_or(|v| v < 0.0)
    }

    /// A natural block he may break without letting water or lava in.
    fn safe(&self, p: Pos) -> bool {
        let Some(s) = self.state(p) else { return false };
        if self.host.block_states().has_block_entity(s) != Some(false) || self.hard(s) || self.wet(p) {
            return false;
        }
        if !self.tagged(s, "minecraft:mineable/pickaxe") && !self.tagged(s, "minecraft:mineable/shovel") {
            return false;
        }
        [[1, 0, 0], [-1, 0, 0], [0, 1, 0], [0, -1, 0], [0, 0, 1], [0, 0, -1]].iter().all(|d| !self.wet(std::array::from_fn(|k| p[k] + d[k])))
    }

    /// Whether a tool gets what a block drops.
    fn drops_for(&self, s: BlockState, tool: Option<&ItemStack>) -> bool {
        let all = self.host.block_states();
        all.requires_correct_tool(s) != Some(true) || tool.is_some_and(|t| all.is_correct_tool_for_drops(s, t) == Some(true))
    }

    fn clear(&mut self, p: Pos) {
        if let Some(air) = self.host.block_states().states_of(keys().air) {
            let _ = self.level.set_block(self.host, p, air.first(), quiet());
        }
    }

    fn stand_up(&mut self) {
        self.e.stop_riding(self.host);
        self.e.detach_leash(self.host, true);
        super::sit(self.host, self.e, false);
    }
}

impl Job {
    pub fn active(&self) -> bool {
        self.kind != Kind::None
    }

    /// At work, and not just waiting for his owner to pick a spot.
    pub fn busy(&self) -> bool {
        self.active() && self.phase != Phase::Ready
    }

    fn errand(kind: Kind) -> bool {
        matches!(kind, Kind::Fetch | Kind::Build)
    }

    fn abroad(&self, dim: &str) -> bool {
        self.away.is_some_and(|a| WORLDS[a] == dim)
    }

    /// Where he goes straight through everything, lava and water too.
    pub fn hardy(&mut self, dim: &str) -> bool {
        self.abroad(dim) || self.active() && Self::errand(self.kind) && self.phase == Phase::Work && self.task() == Kind::Gather
    }

    /// The kind of work he does now.
    fn task(&mut self) -> Kind {
        if Self::errand(self.kind) { self.leg().choice.map_or(Kind::None, |c| goods::choices()[c].kind) } else { self.kind }
    }

    fn leg(&mut self) -> Stop {
        let turn = self.turn;
        let stops = self.stops();
        stops[turn.min(stops.len() - 1)]
    }

    fn stops(&mut self) -> &[Stop] {
        if self.stops.is_none() {
            self.stops = Some(self.work_out(self.kind));
        }
        self.stops.as_ref().unwrap()
    }

    /// Every block he has to break, each in its own land: first the Overworld, then the Nether, then the End.
    fn work_out(&self, job: Kind) -> Vec<Stop> {
        let items: Vec<(&Good, u32)> = match job {
            Kind::Fetch => self.fetch.map(|f| (f, self.fetch_count)).into_iter().collect(),
            _ => self.plan.iter().flat_map(|p| p.items.iter()).filter_map(|(name, &n)| Some((goods::good(name)?, n))).collect(),
        };
        let pace = if job == Kind::Build { 5.0 } else { 20.0 }; // many things at once go faster
        let craft: f64 = items.iter().map(|(g, n)| *n as f64 * g.seconds * pace).sum();
        let share = if job == Kind::Build && craft > CRAFTING { CRAFTING / craft } else { 1.0 };
        let (mut mined, mut found): (Vec<Stop>, [Option<i32>; 3]) = (Vec::new(), [None; 3]);
        for (good, n) in items {
            let ticks = (n as f64 * good.seconds * pace * share) as i32;
            match good.source {
                None => *found[good.level].get_or_insert(0) += ticks,
                Some(source) => {
                    let need = (n as f64 * good.each).ceil() as u32;
                    match mined.iter_mut().find(|s| s.choice == Some(source)) {
                        Some(s) => (s.need, s.craft) = (s.need + need, s.craft + ticks),
                        None => mined.push(Stop { level: good.level, choice: Some(source), need, craft: ticks }),
                    }
                }
            }
        }
        let mut all = Vec::new();
        for level in 0..WORLDS.len() {
            for s in mined.iter().filter(|s| s.level == level) {
                let extra = s.need.saturating_sub(BY_HAND) as i32;
                all.push(if job == Kind::Build && extra > 0 { Stop { need: BY_HAND, craft: s.craft + (extra * 10).min(CRAFTING as i32 / 4), ..*s } } else { *s });
            }
            all.extend(found[level].map(|craft| Stop { level, choice: None, need: 0, craft }));
        }
        if all.is_empty() {
            all.push(Stop { level: 0, choice: None, need: 0, craft: 100 });
        }
        all
    }

    /// What he was sent for, from the top down.
    fn picks(&mut self, job: Kind) -> Vec<&'static Choice> {
        let all = goods::choices();
        if Self::errand(job) {
            return self.leg().choice.map(|c| &all[c]).into_iter().collect();
        }
        let mut picks: Vec<&Choice> = all.iter().take(goods::PICKS).enumerate().filter(|(i, c)| self.picked >> i & 1 != 0 && c.kind == job).map(|(_, c)| c).collect();
        picks.sort_by_key(|c| -c.depth);
        picks
    }

    /// The pick he is after now: each gets the same share of his time and tools. None if nothing was picked.
    fn focus(&mut self) -> Option<&'static Choice> {
        let picks = self.picks(self.kind);
        let turn = if Self::errand(self.kind) { 0 } else { self.turn.min(picks.len().max(1) - 1) };
        picks.get(turn).copied()
    }

    fn progress(&mut self, host: &dyn ServerHost) -> String {
        let stop = self.leg();
        match stop.choice {
            Some(c) if self.fetched < stop.need => format!("Getting {}/{} {}", self.fetched, stop.need, title(host, goods::choices()[c].icon)),
            _ => format!("Crafting {}%", (100 * self.crafted as i64 / stop.craft.max(1) as i64).max(0)),
        }
    }

    /// For the tracker on the phone.
    pub fn doing(&mut self, host: &dyn ServerHost, sitting: bool) -> String {
        if !self.active() {
            return if sitting { "Sitting" } else { "Following you" }.into();
        }
        let name = self.plan_name.clone();
        let share = |done: usize, all: usize| 100 * done / all.max(1);
        let words = match (self.kind, self.phase) {
            (_, Phase::Back) => "Coming back".into(),
            (Kind::Fetch, phase) => {
                let what = self.fetch.map_or(String::new(), |f| format!("{} {}", self.fetch_count, title(host, f.name)));
                if phase == Phase::Out { format!("Going out for {what}") } else { format!("{} for {what}", self.progress(host)) }
            }
            (Kind::Build, Phase::Ready) => format!("Waiting for a spot: {name}"),
            (Kind::Build, Phase::Building) => match (&self.plan, self.stage) {
                (Some(p), 0) => format!("Building {name}, {}% cleared", share(self.cursor, p.clearing.len())),
                (Some(p), 1) => format!("Building {name}, {}%", share(self.cursor, p.building.len())),
                _ => format!("Building {name}"),
            },
            (Kind::Build, phase) => {
                let (turn, stops) = (self.turn + 1, self.stops().len());
                format!("{turn}/{stops} {} for {name}", if phase == Phase::Out { "Going out".into() } else { self.progress(host) })
            }
            (Kind::Destroy, Phase::Out) => format!("Going to tear down {name}"),
            (Kind::Destroy, _) => match (&self.plan, self.stage) {
                (Some(p), 0) => format!("Tearing down {name}, {}%", share(self.cursor, p.clearing.len())),
                _ => format!("Tearing down {name}"),
            },
            (kind, Phase::Out) => format!("Going out to {}", kind.label().to_lowercase()),
            (kind, _) => format!("Working: {}", kind.label().to_lowercase()),
        };
        cut(&words, 60)
    }

    pub fn distance(&self, at: Pos, dim: &str) -> i32 {
        if self.active() && !self.abroad(dim) { sqr(at, self.home).isqrt() as i32 } else { 0 }
    }

    /// Sends him off to find or craft something.
    pub fn fetch(&mut self, cx: &mut Cx, item: &str, count: u32) -> Result<(), String> {
        if self.active() {
            return Err("Jabba is already working.".into());
        }
        let good = goods::good(item).filter(|g| g.listed && (1..=g.most).contains(&count)).ok_or("Jabba can't get that.")?;
        (self.fetch, self.fetch_count) = (Some(good), count);
        self.begin(cx, Kind::Fetch)
    }

    /// Sends him off for the materials of a schematic.
    pub fn build(&mut self, cx: &mut Cx, name: &str, file: &[u8]) -> Result<(), String> {
        if self.active() {
            return Err("Jabba is already working.".into());
        }
        let plan = Plan::read(cx.host, file).map_err(|e| format!("Jabba can't read {name}: {e}."))?;
        if plan.building.is_empty() {
            return Err("There is nothing in it that Jabba could build.".into());
        }
        files::write(cx.host, &files::plan(cx.id), file).ok_or("The server could not save the schematic.")?;
        (self.plan, self.plan_name, self.gathered) = (Some(plan), cut(name, 28), false);
        if let Err(problem) = self.begin(cx, Kind::Build) {
            self.forget_plan(cx);
            return Err(problem);
        }
        let stops = self.stops();
        let (minutes, mine, places) = (stops.iter().map(|s| s.craft).sum::<i32>() / 1200, stops.iter().map(|s| s.need).sum::<u32>(), stops.len());
        let plan = self.plan.as_ref().unwrap();
        let time = if minutes < 1 { "less than a minute".into() } else { format!("about {minutes} min") };
        let left = if plan.impossible == 0 {
            String::new()
        } else {
            format!(" He leaves out {} that nobody can have in survival, that are too precious, or that this server does not know.", plan.impossible)
        };
        let words = format!("needs {} blocks of {} kinds for {}: {mine} blocks to break in {places} places, and {time} of crafting.{left}", plan.building.len(), plan.items.len(), self.plan_name);
        cx.tell(&words);
        Ok(())
    }

    /// The schematic he works with, read again after a restart.
    fn plan(&mut self, cx: &mut Cx) -> bool {
        if self.plan.is_none() {
            let id = if self.kind == Kind::Destroy { self.wreck } else { cx.id };
            self.plan = files::read(cx.host, &files::plan(id)).and_then(|f| Plan::read(cx.host, &f).ok());
            self.gathered &= self.plan.is_some();
        }
        self.plan.is_some()
    }

    fn forget_plan(&mut self, cx: &mut Cx) {
        (self.plan, self.gathered) = (None, false);
        files::delete(cx.host, &files::plan(cx.id));
    }

    /// Keeps the schematic and the spot, so that he can tear it down one day, also if he is stopped halfway; and what stands
    /// there now, without what is in chests: that falls out when he clears the spot.
    fn remember(&mut self, cx: &mut Cx) {
        let Some(plan) = &self.plan else { return };
        let id = (0..4).fold(0u128, |id, _| id << 32 | (dice() * u32::MAX as f64) as u128);
        let mut states: HashMap<BlockState, i32> = HashMap::new();
        let mut palette = Vec::new();
        let mut cells = Vec::with_capacity(plan.clearing.len());
        for cell in 0..plan.clearing.len() as i32 {
            let state = cx.state(plan.pos(self.corner, cell, self.plan_turn));
            cells.push(state.map_or(-1, |state| {
                *states.entry(state).or_insert_with(|| {
                    palette.push(Tag::Compound(cx.host.block_state_nbt(state).unwrap_or_default()));
                    palette.len() as i32 - 1
                })
            }));
        }
        let land = Tag::compound([("palette", Tag::List(palette)), ("cells", Tag::IntArray(cells))]);
        let kept = files::read(cx.host, &files::plan(cx.id)).and_then(|f| files::write(cx.host, &files::plan(id), &f)).and_then(|()| files::write(cx.host, &files::land(id), &land.to_network_bytes().ok()?));
        if kept.is_none() {
            return cx.tell("will not remember this one: the server could not save it.");
        }
        self.builds.push(Built { id, name: self.plan_name.clone(), dim: cx.dim.clone(), at: self.corner, turn: self.plan_turn, blocks: plan.building.len() as i32 });
        if self.builds.len() > MEMORY {
            let first = self.builds[0].clone();
            cx.tell(&format!("can't remember more than {MEMORY} builds, and forgets {}.", first.name));
            self.forget_build(cx, first.id);
        }
    }

    fn forget_build(&mut self, cx: &mut Cx, id: u128) {
        self.builds.retain(|b| b.id != id);
        files::delete(cx.host, &files::plan(id));
        files::delete(cx.host, &files::land(id));
    }

    /// He is dead, and his memory with him.
    pub fn forget_builds(&mut self, cx: &mut Cx) {
        for build in self.builds.clone() {
            self.forget_build(cx, build.id);
        }
    }

    /// What was there before the build he tears down, if he knows.
    fn read_land(&mut self, cx: &mut Cx) {
        if self.land.is_some() {
            return;
        }
        let Some((tag, _)) = files::read(cx.host, &files::land(self.wreck)).and_then(|f| Tag::from_network_bytes(&f, Some(128 << 20)).ok()) else { return };
        let (Some(Tag::List(palette)), Some(Tag::IntArray(cells)), Some(plan)) = (tag.get("palette"), tag.get("cells"), &self.plan) else { return };
        let Some(air) = cx.host.block_states().states_of(keys().air).map(|s| s.first()) else { return };
        let palette: Vec<BlockState> = palette.iter().map(|t| if let Tag::Compound(c) = t { cx.host.block_state_from_nbt(c).unwrap_or(air) } else { air }).collect();
        if cells.len() == plan.clearing.len() {
            self.land = Some(cells.iter().map(|&i| palette.get(i as usize).copied().unwrap_or(air)).collect());
        }
    }

    /// Only one Jabba of a player works at a time, and not too many of everybody's.
    fn room(cx: &Cx) -> Result<(), String> {
        let owner = cx.living().and_then(|l| l.owner(cx.host));
        trips::with(cx.host, |t| {
            if t.seen.iter().any(|(&id, s)| s.working && id != cx.id && Some(s.owner) == owner) {
                Err("Only one of your Jabbas can work at a time.".into())
            } else if t.seen.iter().filter(|(id, s)| s.working && **id != cx.id).count() >= trips::MAX {
                Err("Too many Jabbas are out working already.".into())
            } else {
                Ok(())
            }
        })
    }

    /// Sends him to tear down something he built.
    pub fn destroy(&mut self, cx: &mut Cx, player: PlayerRef, id: u128) -> Result<(), String> {
        if self.active() {
            return Err("Jabba is already working.".into());
        }
        let build = self.builds.iter().find(|b| b.id == id).cloned().ok_or("Jabba does not remember that.")?;
        if build.dim != cx.dim {
            return Err("That is in another dimension. Take Jabba there first.".into());
        }
        Self::room(cx)?;
        (self.kind, self.wreck, self.away, self.land, self.plan) = (Kind::Destroy, id, None, None, None);
        (self.plan_name, self.plan_turn, self.corner, self.site, self.home) = (build.name, build.turn, build.at, build.at, cx.block());
        // shortcut: read on the game's own thread, a short hitch for huge ones; move it to another thread if that bothers anybody
        let problem = if self.plan(cx) { self.forbidden(cx, player, self.corner, self.plan_turn) } else { Err(format!("Jabba forgot what {} looked like.", self.plan_name)) };
        if problem.is_err() {
            self.end(cx);
            return problem;
        }
        self.reset();
        (self.stage, self.cursor, self.repaired) = (0, 0, 0);
        self.phase = if cx.overworld() && flat(self.corner, self.home) > 40.0 { Phase::Out } else { Phase::Building };
        cx.stand_up();
        let [x, y, z] = self.corner;
        cx.tell(&format!("goes to tear down {} at {x} {y} {z}.", self.plan_name));
        Ok(())
    }

    /// Whether a player may change the land that a build stands on.
    fn forbidden(&self, cx: &Cx, player: PlayerRef, at: Pos, turn: i32) -> Result<(), String> {
        let Some(plan) = &self.plan else { return Ok(()) };
        let (x, z) = if turn & 1 == 0 { (plan.size[0], plan.size[2]) } else { (plan.size[2], plan.size[0]) };
        let mut spots = (0..x + 8).step_by(8).flat_map(|dx| (0..z + 8).step_by(8).map(move |dz| [at[0] + dx.min(x - 1), at[1], at[2] + dz.min(z - 1)]));
        // spawn protection, world border
        if player.may_build(cx.host) == Some(false) || spots.any(|p| player.may_interact(cx.host, p) == Some(false)) { Err("You can't build here.".into()) } else { Ok(()) }
    }

    /// The size of what he is going to build, to pick the spot for.
    pub fn to_place(&mut self, cx: &mut Cx) -> Option<(String, [i32; 3])> {
        if self.kind != Kind::Build || self.phase != Phase::Ready || !self.plan(cx) {
            return None;
        }
        Some((self.plan_name.clone(), self.plan.as_ref()?.size))
    }

    /// Begins to build at the spot his owner picked.
    pub fn place(&mut self, cx: &mut Cx, player: PlayerRef, at: Pos, turn: i32) -> Result<(), String> {
        if self.kind != Kind::Build || self.phase != Phase::Ready || !(0..4).contains(&turn) || !self.plan(cx) {
            return Err("Jabba has nothing to build.".into());
        }
        let [sx, sy, sz] = self.plan.as_ref().unwrap().size;
        let size = if turn & 1 == 0 { [sx, sy, sz] } else { [sz, sy, sx] };
        let eye = player.entity().position(cx.host).unwrap_or_default();
        let gap = (0..3).map(|k| (at[k] as f64 - eye[k]).max(eye[k] - at[k] as f64 - size[k] as f64).max(0.0).powi(2)).sum::<f64>();
        if gap > 64.0 * 64.0 || player.entity().level(cx.host) != Some(cx.level) {
            return Err("That is too far away from you.".into());
        }
        if cx.level.height(cx.host).is_none_or(|(low, tall)| at[1] < low || at[1] + sy > low + tall) {
            return Err("It does not fit there: too high or too low.".into());
        }
        self.forbidden(cx, player, at, turn)?;
        (self.corner, self.home, self.plan_turn, self.away) = (at, at, turn, None);
        (self.stage, self.cursor, self.repaired) = (0, 0, 0);
        self.phase = Phase::Building;
        self.forget();
        cx.stand_up();
        cx.tell(&format!("starts to build {}.", self.plan_name));
        self.remember(cx);
        Ok(())
    }

    fn reset(&mut self) {
        (self.worked, self.moves, self.lane, self.stuck, self.aside, self.broken) = (0, 0, 0, 0, 0, 0);
        (self.fetched, self.crafted, self.deep, self.turn_right) = (0, 0, false, false);
        self.trail.clear();
        self.forget();
    }

    fn forget(&mut self) {
        self.queue.clear();
        (self.breaking, self.next, self.roam, self.bare) = (None, None, None, None);
        (self.check, self.climb, self.last_distance) = (0, 0, f64::MAX);
    }

    /// Sends him off.
    pub fn begin(&mut self, cx: &mut Cx, job: Kind) -> Result<(), String> {
        if self.active() {
            return Err("Jabba is already working.".into());
        }
        if !cx.overworld() {
            return Err("Jabba only works in the Overworld.".into());
        }
        if job == Kind::None || job == Kind::Fetch && self.fetch.is_none() {
            return Err("Jabba needs to know what to get.".into());
        }
        if job.tools().is_some() && !self.take_tool(cx, job) {
            let tool = ["", "a pickaxe", "an axe", "a shovel"][job as usize];
            return Err(format!("Jabba needs {tool}{}", if self.picks(job).is_empty() { " for that." } else { " that is good enough for what you picked." }));
        }
        Self::room(cx)?;
        self.turn = 0;
        self.stops = Self::errand(job).then(|| self.work_out(job));
        let picks = self.picks(job);
        let goes = |to: usize| self.stops.iter().flatten().any(|s| s.level == to);
        let (nether, end) = (goes(1), goes(2));
        let first = self.stops.iter().flatten().next().map_or(0, |s| s.level);
        let (gate, end_gate) = (nether.then(|| cx.portal()).flatten(), end.then(|| trips::end_portal(cx.host, cx.block())).flatten());
        let what = |one: &'static str, many: &'static str| if job == Kind::Fetch { one } else { many };
        if end && end_gate.is_none() {
            return Err(format!("Jabba needs a lit End portal for {} If there is one, go near it once so that he knows the way.", what("that.", "the End blocks in it.")));
        }
        if nether && gate.is_none() {
            return Err(format!("Jabba needs a Nether portal within {PORTAL} blocks for {}", what("that.", "the Nether blocks in it.")));
        }
        let goal = match first {
            2 => end_gate,
            1 => gate,
            // if there is no such land near he goes on from there until he finds it
            _ => cx.far_away(picks.first().copied()).or_else(|| cx.far_away(None)),
        };
        let goal = goal.ok_or("Jabba can't get out of here.")?;
        self.reset();
        (self.kind, self.phase, self.home, self.site, self.gate) = (job, Phase::Out, cx.block(), goal, gate);
        self.away = (first > 0).then_some(first);
        (self.waited, self.landed) = (0, None);
        cx.stand_up();
        cx.mob().set_persistence_required(cx.host);
        let words = match first {
            0 => format!("sets off to {} far away from here.", job.label().to_lowercase()),
            _ => format!("sets off to the {} portal at {} {} {}.", ["", "Nether", "End"][first], goal[0], goal[1], goal[2]),
        };
        cx.tell(&words);
        Ok(())
    }

    /// Through the portal at his site, once the land on the other side is there. None while he waits, false if there is no way.
    fn cross(&mut self, cx: &mut Cx, then: Phase) -> Option<bool> {
        let out = then == Phase::Work;
        let to = if out { WORLDS[self.away?] } else { WORLDS[0] };
        cx.stay();
        self.waited += 1;
        if self.waited > WAIT {
            self.stop_waiting(cx);
            return Some(false);
        }
        let Some(level) = cx.host.level(to) else {
            // nobody has been there since the server started: a command that looks there opens it, for the next tick
            cx.host.commands().run_command(&format!("execute in {to} run seed"));
            return None;
        };
        // where the game would come out: an eighth as far in the Nether, on the platform in the End; home again the way he came
        let near = match (out, self.away) {
            (true, Some(1)) => [self.site[0].div_euclid(8), self.site[1], self.site[2].div_euclid(8)],
            (true, _) => [100, 49, 0],
            (false, Some(1)) => self.gate.unwrap_or(self.home),
            _ => self.home,
        };
        if self.waiting.is_empty() {
            let reach = 2;
            let around = (-reach..=reach).flat_map(|x| (-reach..=reach).map(move |z| [(near[0] >> 4) + x, (near[2] >> 4) + z]));
            self.waiting = around.filter_map(|c| level.request_chunk(cx.host, c, *TICKETS.get()?, true)).collect();
        }
        if self.waiting.iter().any(|t| t.state(cx.host) != Some(ChunkTicketState::Ready)) {
            return None;
        }
        let there = if out {
            let size = cx.e.dimensions(cx.host).unwrap_or([0.95, 1.6]);
            match cx.level.find_or_create_portal_exit(cx.host, self.site, size) {
                Ok(exit) => exit.pos,
                Err(mod_api::PortalError::ChunksNotLoaded) => return None,
                Err(_) => {
                    self.stop_waiting(cx);
                    return Some(false);
                }
            }
        } else {
            foot(near)
        };
        self.release(cx);
        cx.let_go();
        if !cx.e.teleport_to_level(cx.host, to, there, None) {
            self.stop_waiting(cx);
            return Some(false);
        }
        self.phase = then;
        self.landed = Some(Landing::Here);
        self.patience = 1200 + 2 * PORTAL * 6; // enough to get home from the portal
        Some(true)
    }

    fn stop_waiting(&mut self, cx: &mut Cx) {
        self.waited = 0;
        for ticket in self.waiting.drain(..) {
            ticket.release(cx.host);
        }
    }

    /// Keeps the land around him loaded while he works, also after a restart, and lets go of it when he is done.
    fn keep(&mut self, cx: &mut Cx) {
        let [x, _, z] = cx.block();
        let now = (cx.dim.clone(), [x >> 4, z >> 4]);
        if self.kept.as_ref() == Some(&now) {
            return;
        }
        let around = |c: [i32; 2]| (-RADIUS..=RADIUS).flat_map(move |x| (-RADIUS..=RADIUS).map(move |z| [c[0] + x, c[1] + z]));
        let old: Vec<[i32; 2]> = self.kept.iter().filter(|k| k.0 == now.0).flat_map(|k| around(k.1)).collect();
        for c in around(now.1).filter(|c| !old.contains(c)) {
            force(cx, c, true);
        }
        for c in old.into_iter().filter(|c| (0..2).any(|k| (c[k] - now.1[k]).abs() > RADIUS)) {
            force(cx, c, false);
        }
        self.kept = Some(now);
    }

    fn release(&mut self, cx: &mut Cx) {
        if self.kept.take().is_none() {
            return;
        }
        let Some(&controller) = TICKETS.get() else { return };
        for (owner, chunk, _) in cx.level.mod_forced_chunks(cx.host, controller).unwrap_or_default() {
            if owner == TicketOwner::Entity(cx.id) {
                force(cx, chunk, false);
            }
        }
    }

    /// Stops working and comes home.
    pub fn recall(&mut self, cx: &mut Cx, why: &str) {
        if !self.active() || self.phase == Phase::Back {
            return;
        }
        if self.phase == Phase::Ready {
            cx.tell(&format!("forgets about {}.", self.plan_name));
            return self.end(cx);
        }
        if self.phase == Phase::Building {
            self.gathered = false; // not to be built again somewhere else
        }
        if let Some(p) = self.breaking {
            cx.level.set_break_progress(cx.host, cx.e.id() as i32, p, -1);
        }
        self.stop_waiting(cx);
        self.phase = Phase::Back;
        let owner = cx.owner.filter(|o| o.entity().level(cx.host) == Some(cx.level)).and_then(|o| o.entity().position(cx.host));
        let home = self.distance(cx.block(), &cx.dim);
        // a minute, and 0.3 seconds for each block: 5 minutes from 800 blocks away
        self.patience = 1200 + (owner.map_or(home as f64, |o| far(o, cx.at)) * 6.0) as i32;
        self.forget();
        let from = if self.abroad(&cx.dim) { format!("the {}", if self.away == Some(2) { "End" } else { "Nether" }) } else { format!("{home} blocks away") };
        cx.tell(&format!("{why} Coming home from {from}."));
    }

    pub fn tick(&mut self, cx: &mut Cx) {
        if !self.busy() {
            self.release(cx);
            return;
        }
        if let Some(landing) = self.landed.take() {
            self.stop_waiting(cx);
            self.site = cx.block();
            if let Landing::Onward(to, portal) = landing {
                (self.away, self.site) = (Some(to), portal);
            }
        }
        self.keep(cx);
        match self.phase {
            Phase::Out => {
                if self.overland(cx, self.site) && (self.away.is_none() || cx.step(foot(self.site))) {
                    self.arrive(cx);
                }
            }
            Phase::Work if Self::errand(self.kind) => self.supply(cx),
            Phase::Work => {
                self.worked += 1;
                if self.worked > SHIFT { self.recall(cx, "worked long enough.") } else { self.work(cx) }
            }
            Phase::Building if self.kind == Kind::Destroy => self.tear_down(cx),
            Phase::Building => self.put_up(cx),
            Phase::Ready => {}
            Phase::Back => self.come_back(cx),
        }
    }

    fn come_back(&mut self, cx: &mut Cx) {
        self.patience -= 1;
        if self.abroad(&cx.dim) {
            // back to where he came out
            if self.waited > 0 || cx.fly(foot(self.site)) || self.patience <= 0 {
                if self.cross(cx, Phase::Back) == Some(false) {
                    self.patience = 200; // no way yet: again in a while
                }
            }
            return;
        }
        let owner = cx.owner.filter(|o| o.entity().level(cx.host) == Some(cx.level) && o.is_spectator(cx.host) != Some(true));
        let there = owner.and_then(|o| o.entity().position(cx.host));
        if let (true, Some(at)) = (self.patience <= 0, there) {
            // while the owner flies or swims he crawls on and tries again
            if owner.is_some_and(|o| o.entity().on_ground(cx.host) == Some(true)) {
                cx.let_go();
                if cx.e.teleport_to(cx.host, at, None) {
                    cx.at = at;
                    return self.finish(cx, true);
                }
            }
        }
        if let Some(&last) = self.trail.last() {
            if cx.step(foot(last)) {
                self.trail.pop();
            }
            return;
        }
        let goal = there.map_or(self.home, block_of);
        if !self.overland(cx, goal) {
            return;
        }
        let ground = owner.is_some_and(|o| o.entity().on_ground(cx.host) == Some(true));
        let to = match there {
            Some(at) if ground => at,
            Some(_) => foot(cx.standing()),
            None => foot(self.home),
        };
        if cx.step(to) {
            self.finish(cx, there.is_some());
        }
    }

    fn arrive(&mut self, cx: &mut Cx) {
        if self.kind == Kind::Destroy {
            self.phase = Phase::Building;
            return self.forget();
        }
        if let Some(away) = self.away {
            if !cx.is(self.site, [keys().air, keys().nether_portal, keys().end_portal][away]) {
                self.recall(cx, "found the portal gone.");
            } else if self.cross(cx, Phase::Work) == Some(false) {
                self.recall(cx, "can't get through the portal.");
            }
            return;
        }
        let ground = [self.site[0], cx.surface(self.site[0], self.site[2]), self.site[2]];
        if self.focus().is_some_and(|f| !cx.on_land(ground, f)) {
            return self.go_farther(cx, 1000); // not this land yet
        }
        if !cx.lived_in().is_empty() || self.task() == Kind::Mine && cx.wet(up(ground, -1)) {
            return self.go_farther(cx, 96);
        }
        (self.site, self.phase) = (ground, Phase::Work);
        self.forget();
        if self.task() == Kind::Mine {
            self.next = Some(self.site);
        }
    }

    fn go_farther(&mut self, cx: &mut Cx, blocks: i32) {
        if Self::errand(self.kind) && self.moves >= 12 {
            return self.settle(cx);
        }
        self.trail.clear();
        self.deep = false;
        let blocks = (blocks + self.moves * 32) as f64; // the same kind of land again would lead him back to the same spot
        let (x, z) = ((self.site[0] - self.home[0]) as f64, (self.site[2] - self.home[2]) as f64);
        let d = x.hypot(z).max(1.0);
        let far = [self.site[0] + (x / d * blocks) as i32, self.site[1], self.site[2] + (z / d * blocks) as i32];
        let on = cx.right_land(far, self.focus()).unwrap_or(far);
        self.moves += 1;
        if !cx.in_border(on[0], on[2]) {
            return self.recall(cx, "is at the end of the world.");
        }
        (self.site, self.phase) = (on, Phase::Out);
        self.forget();
    }

    // ---------------------------------------------------------------- crawling

    /// Crawls over land towards a place. True once he is there (horizontally).
    fn overland(&mut self, cx: &mut Cx, to: Pos) -> bool {
        let (x, z) = (to[0] as f64 + 0.5 - cx.at[0], to[2] as f64 + 0.5 - cx.at[2]);
        let distance = x.hypot(z);
        if distance < 1.5 {
            return true;
        }
        let (x, z) = (x / distance, z / distance);
        if self.climb > 0 {
            self.climb -= 1;
            self.climb_over(cx, x, z);
            return false;
        }
        cx.let_go();
        if self.check % 10 == 0 {
            // looking for a way is slow, above all where there is none
            let ahead = distance.min(14.0);
            let (wx, wz) = ((cx.at[0] + x * ahead).floor() as i32, (cx.at[2] + z * ahead).floor() as i32);
            if cx.ready(wx, wz) {
                let y = cx.surface(wx, wz);
                cx.mob().move_to(cx.host, foot([wx, y, wz]), 2.0);
            }
        }
        self.check += 1;
        if self.check >= 40 {
            // hardly got anywhere in two seconds: a cliff, water or a wall
            if self.last_distance - distance < 5.0 {
                self.climb = 50;
            }
            (self.last_distance, self.check) = (distance, 0);
        }
        false
    }

    /// Like a slug: straight up cliffs and walls, and across water.
    fn climb_over(&mut self, cx: &mut Cx, x: f64, z: f64) {
        let (at, to) = (cx.at, [cx.at[0] + x * SPEED, cx.at[2] + z * SPEED]);
        let (bx, bz) = (to[0].floor() as i32, to[1].floor() as i32);
        if !cx.ready(bx, bz) {
            return; // still being made
        }
        let ground = cx.surface(bx, bz) as f64;
        if ground > at[1] + SPEED {
            self.climb = self.climb.max(10); // all the way over the top, or he falls back down and starts again
            cx.step([at[0], ground, at[2]]);
        } else {
            cx.step([to[0], ground.max(at[1] - SPEED), to[1]]);
        }
        cx.face(x, z);
    }

    // ---------------------------------------------------------------- working

    /// Breaks what he needs at this stop, crafts, and goes on to the next one.
    fn supply(&mut self, cx: &mut Cx) {
        if self.waited > 0 {
            return self.onward(cx); // on his way through a portal
        }
        if self.kind == Kind::Build && !self.plan(cx) {
            return self.recall(cx, "lost the schematic.");
        }
        let stop = self.leg();
        let hardy = self.hardy(&cx.dim);
        if self.fetched < stop.need {
            self.worked += 1;
            if self.worked > 2 * SHIFT {
                self.settle(cx);
            } else if hardy {
                self.hunt(cx);
            } else {
                self.work(cx);
            }
            return;
        }
        if hardy { cx.stay() } else { cx.let_go() }
        if self.crafted % 20 == 0 {
            cx.swing();
        }
        self.crafted += 1;
        if self.crafted < stop.craft {
            return;
        }
        if self.turn + 1 < self.stops().len() {
            return self.onward(cx);
        }
        if self.kind == Kind::Build {
            self.gathered = true;
            let words = format!("has everything for {}.", self.plan_name);
            return self.recall(cx, &words);
        }
        let mut room = true;
        if let Some(item) = self.fetch.and_then(|f| goods::item(cx.host, &format!("minecraft:{}", f.name))) {
            let (mut left, most) = (self.fetch_count, cx.host.max_stack_size(item).unwrap_or(64).max(1));
            while left > 0 {
                let now = left.min(most);
                room &= ItemStack::new(item, now).is_none_or(|s| super::store(cx.host, cx.e, s).is_none());
                left -= now;
            }
        }
        self.recall(cx, if room { "has everything you asked for." } else { "can't carry any more." });
    }

    /// To the next stop, in this world or through a portal.
    fn onward(&mut self, cx: &mut Cx) {
        let to = self.turn + 1;
        let next = self.stops()[to].level;
        if WORLDS[next] == cx.dim {
            self.turn += 1;
            self.reset();
            if self.abroad(&cx.dim) {
                return;
            }
            let (at, pick) = (cx.block(), self.focus());
            (self.site, self.phase) = (cx.right_land(at, pick).unwrap_or(at), Phase::Out);
            return;
        }
        let portal = if next == 2 { trips::end_portal(cx.host, self.home) } else { self.gate };
        let Some(portal) = portal else { return self.recall(cx, "does not find the portal any more.") };
        if self.abroad(&cx.dim) {
            match self.cross(cx, Phase::Out) {
                None => return,
                Some(false) => return self.recall(cx, "can't get through the portal."),
                Some(true) => self.landed = Some(Landing::Onward(next, portal)),
            }
        } else {
            (self.away, self.site, self.phase) = (Some(next), portal, Phase::Out);
        }
        self.turn += 1;
        self.reset();
    }

    /// He does not find enough here: the rest only takes him time, longer than it would have to break it.
    fn settle(&mut self, cx: &mut Cx) {
        let stop = self.leg();
        self.phase = Phase::Work;
        self.forget();
        self.moves = 0;
        self.crafted = -((stop.need.saturating_sub(self.fetched) * if self.kind == Kind::Build { 40 } else { 240 }).min(72_000) as i32);
        self.fetched = stop.need;
        let what = stop.choice.map_or(String::new(), |c| title(cx.host, goods::choices()[c].icon));
        cx.tell(&format!("does not find enough {what} and tries to get the rest some other way."));
    }

    /// The Nether, the End, plants and caves: through rock and over lava to every block he wants.
    fn hunt(&mut self, cx: &mut Cx) {
        if self.breaking.is_some() {
            return self.break_on(cx);
        }
        let Some(focus) = self.focus() else { return };
        if focus.icon == "white_wool" && self.shear(cx) {
            return;
        }
        if let Some(&target) = self.queue.last() {
            if !cx.state(target).is_some_and(|s| focus.is.contains(&s.block())) {
                self.queue.pop();
            } else if far(cx.at, foot(target)) > REACH as f64 {
                cx.fly(foot(target));
            } else {
                self.queue.pop();
                self.start(cx, target);
            }
            return;
        }
        if let Some(roam) = self.roam {
            let there = cx.fly(foot(roam));
            self.check += 1;
            if !there && self.check % 40 != 0 {
                return;
            }
            if self.look(cx, focus) || there {
                self.roam = None;
            }
            return;
        }
        let (at, abroad) = (cx.block(), self.abroad(&cx.dim));
        if !abroad && focus.depth < SURFACE && (cx.at[1] - focus.depth as f64).abs() > 24.0 && focus.land.is_none() {
            self.roam = Some([at[0], focus.depth, at[2]]);
            return;
        }
        if self.look(cx, focus) {
            return;
        }
        self.moves += 1;
        if self.moves > 80 {
            return self.settle(cx);
        }
        let right = if cx.on_land(at, focus) { None } else { cx.right_land(at, Some(focus)).filter(|&r| sqr(r, at) > 256) };
        self.roam = Some(match right {
            Some(r) if abroad => r,
            Some(r) => [r[0], if focus.depth < SURFACE { r[1].max(-40) } else { 80 }, r[2]],
            None if self.away == Some(2) && self.moves == 1 => [56, 60, 0], // the edge of the island
            None => {
                // on, away from where he came in
                let way = if flat(at, self.site) < 8.0 { dice() * 6.28 } else { ((at[2] - self.site[2]) as f64).atan2((at[0] - self.site[0]) as f64) };
                let angle = way + dice() - 0.5;
                let (x, z) = (at[0] + (angle.cos() * 40.0) as i32, at[2] + (angle.sin() * 40.0) as i32);
                let y = match (abroad, self.away) {
                    (true, Some(2)) => 60,
                    (true, _) => 35 + (dice() * 60.0) as i32,
                    _ if focus.depth != SURFACE => focus.depth,
                    _ if cx.ready(x, z) => cx.surface(x, z),
                    _ => at[1],
                };
                [x, y, z]
            }
        });
    }

    /// Goes to the nearest sheep and shears it, but none that somebody keeps. False if there is none.
    fn shear(&mut self, cx: &mut Cx) -> bool {
        let near = cx.level.entities_in(cx.host, cx.at.map(|v| v - 40.0), cx.at.map(|v| v + 40.0)).unwrap_or_default();
        let lived_in = cx.lived_in();
        let mut best: Option<(f64, EntityRef, [f64; 3])> = None;
        for e in near {
            if e.kind(cx.host).is_none_or(|k| k.id(cx.host) != "minecraft:sheep") || super::leashed(cx.host, e) || !matches!(e.custom_name(cx.host), Ok(None)) {
                continue;
            }
            let (Some(at), Some(nbt)) = (e.position(cx.host), e.nbt(cx.host)) else { continue };
            let shorn = matches!(nbt.get(&"Sheared".into()), Some(Tag::Byte(1)));
            let baby = cx.host.living(e).and_then(|l| l.baby(cx.host)) == Some(true);
            let d = far(at, cx.at);
            if !shorn && !baby && !lived_in.contains(&[at[0].floor() as i32 >> 4, at[2].floor() as i32 >> 4]) && best.is_none_or(|b| d < b.0) {
                best = Some((d, e, at));
            }
        }
        let Some((d, sheep, at)) = best else { return false };
        (self.moves, self.roam) = (0, None);
        if d > REACH as f64 {
            cx.fly(at);
            return true;
        }
        cx.swing();
        cx.level.play_sound(cx.host, "minecraft:entity.sheep.shear", at, SoundSource::Neutral, 1.0, 1.0);
        sheep.merge_nbt(cx.host, [("Sheared".into(), Tag::Byte(1))].into_iter().collect());
        self.fetched += 1 + (dice() * 3.0) as u32;
        true
    }

    /// Fills the queue with what he wants around him, nearest last, but not from where somebody lives.
    fn look(&mut self, cx: &mut Cx, focus: &Choice) -> bool {
        let (at, lived_in) = (cx.block(), cx.lived_in());
        let mut found = cx.find_all(at, 16, &focus.is);
        found.retain(|p| !lived_in.contains(&[p[0] >> 4, p[2] >> 4]));
        found.sort_by_key(|&p| std::cmp::Reverse(sqr(p, at)));
        let extra = found.len().saturating_sub(64);
        self.queue = found.split_off(extra);
        if !self.queue.is_empty() {
            self.moves = 0;
        }
        !self.queue.is_empty()
    }

    /// Builds it block by block: stage 0 clears the spot, 1 puts every block in its place, 2 and 3 put right what is not as
    /// drawn, and 4 counts what is still missing.
    fn put_up(&mut self, cx: &mut Cx) {
        if !self.plan(cx) {
            return self.recall(cx, "lost the schematic.");
        }
        let plan = self.plan.as_ref().unwrap();
        let blocks = plan.building.len();
        if self.stage == 4 {
            let gone = |&&cell: &&i32| {
                let p = plan.pos(self.corner, cell, self.plan_turn);
                cx.ready(p[0], p[2]) && plan.state(cx.host, cell, self.plan_turn).is_some_and(|w| !cx.is(p, w.block()))
            };
            let missing = plan.building.iter().filter(gone).count();
            self.gathered = false;
            let name = &self.plan_name;
            let words = if missing == 0 {
                format!("finished {name}: all {blocks} blocks are in their place.")
            } else {
                format!("finished {name}: {} of {blocks} blocks are in their place, {missing} would not stay.", blocks - missing)
            };
            return self.recall(cx, &words);
        }
        let order = if self.stage == 0 { &plan.clearing } else { &plan.building };
        let mut changes = changes(plan);
        self.pace += 1;
        let now = self.stage > 1 || self.pace % if self.stage == 0 { CLEAR_PACE } else { BUILD_PACE } == 0;
        let mut looked = 0;
        while now && looked < 4096 && changes > 0 && self.cursor < order.len() {
            looked += 1;
            let cell = order[self.cursor];
            let p = plan.pos(self.corner, cell, self.plan_turn);
            if !cx.ready(p[0], p[2]) || flat(p, cx.block()) > 40.0 {
                break; // he has to get there first
            }
            self.cursor += 1;
            let (Some(wanted), Some(there)) = (plan.state(cx.host, cell, self.plan_turn), cx.state(p)) else { continue };
            if wanted == there || cx.hard(there) {
                continue;
            }
            if self.stage == 0 {
                if cx.is_air(there) {
                    continue;
                }
                cx.clear(p);
            } else {
                // somebody took it: no second one for free
                if self.stage > 1 && goods::good(&wanted.block().id(cx.host)).is_some_and(|g| g.seconds >= 40.0) {
                    continue;
                }
                let _ = cx.level.set_block(cx.host, p, wanted, quiet());
                if self.stage == 1 && self.cursor % 4 == 0 {
                    if let Some(sound) = cx.host.block_states().sound(wanted) {
                        let (name, pitch) = (sound.place.to_string(), sound.pitch);
                        cx.level.play_sound(cx.host, &name, foot(p), SoundSource::Blocks, 0.4, pitch * 0.8);
                    }
                }
                self.repaired += 1;
            }
            changes -= 1;
        }
        if self.cursor < order.len() {
            let to = foot(up(plan.pos(self.corner, order[self.cursor], self.plan_turn), 1));
            cx.step(to);
            if now {
                cx.swing();
            }
            return;
        }
        self.stage = if self.stage >= 2 && self.repaired == 0 { 4 } else { self.stage + 1 };
        (self.cursor, self.repaired) = (0, 0);
    }

    /// Makes the place what it was: stage 0 takes everything away from the top to the ground, 1 puts the old land back, 2 lets
    /// the land around notice, so that water runs off and nothing hangs in the air. His own blocks are gone for good; what
    /// somebody else put there falls out as an item. Without the old land he only takes his own blocks.
    fn tear_down(&mut self, cx: &mut Cx) {
        if !self.plan(cx) {
            let words = format!("forgot what {} looked like.", self.plan_name);
            return self.recall(cx, &words);
        }
        self.read_land(cx);
        if self.stage == 1 && self.land.is_none() {
            self.stage = 2;
        }
        let plan = self.plan.as_ref().unwrap();
        let order = if self.stage == 2 { &plan.building } else { &plan.clearing };
        let mut changes = changes(plan);
        self.pace += 1;
        let now = self.stage == 2 || self.pace % CLEAR_PACE == 0;
        let at = |cursor: usize| order[if self.stage == 0 { cursor } else { order.len() - 1 - cursor }];
        let mut looked = 0;
        while now && looked < if self.stage < 2 { 4096 } else { 512 } && changes > 0 && self.cursor < order.len() {
            looked += 1;
            let cell = at(self.cursor);
            let p = plan.pos(self.corner, cell, self.plan_turn);
            if !cx.ready(p[0], p[2]) || flat(p, cx.block()) > 40.0 {
                break; // he has to get there first
            }
            self.cursor += 1;
            let Some(there) = cx.state(p) else { continue };
            if self.stage == 2 {
                let _ = cx.level.place_block(cx.host, p, there, true);
                let _ = cx.level.update_neighbors(cx.host, p, there, mod_api::NeighbourUpdate::Neighbours);
                continue;
            }
            let Some(built) = plan.state(cx.host, cell, self.plan_turn).filter(|_| !cx.hard(there)) else { continue }; // he left that alone
            let before = self.land.as_ref().map(|l| l[cell as usize]);
            if self.stage == 1 {
                if let Some(before) = before.filter(|&b| b != there) {
                    let _ = cx.level.set_block(cx.host, p, before, quiet());
                    changes -= 1;
                }
                continue;
            }
            if cx.is_air(there) || before == Some(there) {
                continue;
            }
            let his = !cx.is_air(built) && same(cx, built, there);
            if !his && before.is_none() {
                self.broken += (!cx.is_air(built) && !cx.wet(p)) as i32;
                continue;
            }
            if his {
                self.repaired += 1;
                let _ = cx.level.block_break_effect(cx.host, p, there);
            } else {
                for drop in cx.level.block_drops(cx.host, p, None, None).ok().flatten().unwrap_or_default() {
                    let _ = cx.level.pop_resource(cx.host, p, drop);
                }
            }
            cx.clear(p);
            changes -= 1;
        }
        if self.cursor < order.len() {
            let to = foot(up(plan.pos(self.corner, at(self.cursor), self.plan_turn), 1));
            cx.step(to);
            if now {
                cx.swing();
            }
            return;
        }
        self.cursor = 0;
        self.stage += 1;
        if self.stage <= 2 {
            return;
        }
        self.forget_build(cx, self.wreck);
        let rest = if self.land.is_some() { ", and the land is as it was.".into() } else if self.broken == 0 { ".".into() } else { format!(", {} that were changed since stay.", self.broken) };
        let words = format!("tore down {}: {} blocks are gone{rest}", self.plan_name, self.repaired);
        self.recall(cx, &words);
    }

    fn work(&mut self, cx: &mut Cx) {
        let errand = Self::errand(self.kind);
        if !errand {
            if !self.take_tool(cx, self.kind) {
                return self.recall(cx, "has no tool left for this.");
            }
            if self.breaking.is_none() && super::pack(cx.host, cx.e).iter().all(Option::is_some) {
                return self.recall(cx, "can't carry any more.");
            }
        }
        if self.breaking.is_some() {
            return self.break_on(cx);
        }
        let picks = self.picks(self.kind).len();
        let now = (self.worked as f64 / SHIFT as f64 * picks as f64) as usize;
        if !errand && now > self.turn && now < picks {
            // on to the next pick: deeper down, or in another land
            self.turn = now;
            (self.deep, self.lane, self.aside) = (false, 0, 0);
            self.forget();
            if self.focus().is_some_and(|f| !cx.on_land(self.site, f)) {
                self.site = cx.block();
                return self.go_farther(cx, 0);
            }
        }
        if let Some(next) = self.next {
            if !cx.step(foot(next)) {
                return;
            }
            if self.task() == Kind::Mine {
                self.trail.push(next);
            }
            self.next = None;
        } else if self.task() == Kind::Mine {
            self.mine(cx);
        } else {
            self.gather(cx);
        }
    }

    fn tool(&mut self, cx: &mut Cx) -> Option<ItemStack> {
        if !Self::errand(self.kind) {
            return super::gear(cx.host, cx.e, super::TOOL);
        }
        let name = match self.task() {
            Kind::Chop => "iron_axe",
            Kind::Dig => "iron_shovel",
            Kind::Gather => "diamond_pickaxe",
            _ => "iron_pickaxe",
        };
        goods::item(cx.host, &format!("minecraft:{name}")).map(ItemStack::of)
    }

    /// Puts a fitting tool from his pack into his tool slot, if there is none.
    fn take_tool(&mut self, cx: &mut Cx, job: Kind) -> bool {
        let held = super::gear(cx.host, cx.e, super::TOOL);
        if held.as_ref().is_some_and(|h| self.fits(cx, h, job)) {
            return true;
        }
        let mut pack = super::pack(cx.host, cx.e);
        let Some(i) = (0..pack.len()).find(|&i| pack[i].as_ref().is_some_and(|s| self.fits(cx, s, job))) else { return false };
        let tool = std::mem::replace(&mut pack[i], held);
        super::set_pack(cx.host, cx.e, pack);
        super::set_gear(cx.host, cx.e, super::TOOL, tool);
        true
    }

    fn fits(&mut self, cx: &Cx, stack: &ItemStack, job: Kind) -> bool {
        job.tools().is_some_and(|t| super::item_in_tag(cx.host, stack.item(), t))
            && self.picks(job).iter().all(|c| cx.host.block_states().states_of(c.is[0]).is_none_or(|s| cx.drops_for(s.first(), Some(stack))))
    }

    fn mine(&mut self, cx: &mut Cx) {
        let at = cx.block();
        let tool = self.tool(cx);
        let focus = self.focus();
        let picks = self.picks(self.kind);
        if self.bare != Some(at) {
            let mut ore: Option<(i64, Pos)> = None;
            for i in 0..(2 * ORE_REACH + 1).pow(3) {
                let side = 2 * ORE_REACH + 1;
                let p = [at[0] + i % side - ORE_REACH, at[1] + i / side / side - ORE_REACH, at[2] + i / side % side - ORE_REACH];
                let Some(s) = cx.state(p) else { continue };
                let block = s.block();
                let wanted = focus.is_some_and(|f| f.is.contains(&block)) || goods::ore(block) && (picks.is_empty() || picks.iter().any(|c| c.is.contains(&block)));
                let d = sqr(p, at);
                if wanted && ore.is_none_or(|o| d < o.0) && cx.drops_for(s, tool.as_ref()) && cx.safe(p) {
                    ore = Some((d, p));
                }
            }
            if let Some((_, p)) = ore {
                return self.start(cx, p);
            }
            self.bare = Some(at);
        }
        if !self.deep && self.aside == 0 {
            let good_for = |name: &str| cx.host.block_states().states_of(goods::choices().iter().find(|c| c.icon == name).map_or(keys().air, |c| c.is[0])).is_some_and(|s| cx.drops_for(s.first(), tool.as_ref()));
            let depth = match focus {
                Some(f) => f.depth.min(self.site[1] - 4),
                None if good_for("diamond_ore") => -50,
                None if good_for("iron_ore") => 16,
                None => 44,
            };
            let below = up(at, -1);
            if at[1] <= depth || cx.state(below).is_none_or(|s| cx.hard(s)) {
                self.deep = true; // deep enough, or bedrock
            } else if cx.open(below) {
                self.next = Some(below);
            } else if cx.safe(below) {
                self.start(cx, below);
            } else if at[1] > self.site[1] - 12 {
                self.go_farther(cx, 48); // water right under the surface: another place
            } else {
                self.stuck += 1;
                if self.stuck > 12 { self.deep = true } else { self.aside = 4 } // round the water or lava
            }
            return;
        }
        self.moves = 0;
        let [dx, dz] = HEADINGS[self.heading];
        let ahead = [at[0] + dx, at[1], at[2] + dz];
        for p in [up(ahead, 1), ahead] {
            if cx.open(p) {
                continue;
            }
            if !cx.safe(p) {
                return self.turn(cx, true);
            }
            return self.start(cx, p);
        }
        if (ahead[0] - self.site[0]).abs().max((ahead[2] - self.site[2]).abs()) > SITE {
            return self.turn(cx, true);
        }
        self.next = Some(ahead);
        if self.aside > 0 {
            self.aside -= 1;
        } else if self.lane > 0 {
            self.lane -= 1;
            if self.lane == 0 {
                self.turn(cx, false);
            }
        }
    }

    /// At the end of a tunnel: a few blocks sideways, then back the other way.
    fn turn(&mut self, cx: &mut Cx, end: bool) {
        self.stuck += end as i32;
        if end && self.stuck > 40 {
            self.stuck = 0;
            return self.go_farther(cx, 48);
        }
        if end && self.lane > 0 {
            // the way aside is blocked as well: the other side then
            self.turn_right = !self.turn_right;
            self.heading = (self.heading + 2) % 4;
        } else {
            self.heading = (self.heading + if self.turn_right { 1 } else { 3 }) % 4;
        }
        if end { self.lane = LANE } else { self.turn_right = !self.turn_right }
    }

    /// Trees for the axe; sand, gravel and clay for the shovel.
    fn gather(&mut self, cx: &mut Cx) {
        if self.queue.is_empty() && !self.scan(cx) {
            return self.go_farther(cx, 48);
        }
        let target = *self.queue.last().unwrap();
        if !cx.state(target).is_some_and(|s| self.wanted(cx, s)) {
            self.queue.pop();
        } else if flat(target, cx.block()) > 2.5 {
            let (x, z) = (target[0] as f64 + 0.5 - cx.at[0], target[2] as f64 + 0.5 - cx.at[2]);
            let d = x.hypot(z);
            self.climb_over(cx, x / d, z / d);
        } else if (target[1] as f64 - cx.at[1]).abs() > REACH as f64 {
            cx.step([cx.at[0], target[1] as f64, cx.at[2]]);
        } else {
            self.queue.pop();
            self.start(cx, target);
        }
    }

    fn wanted(&mut self, cx: &Cx, s: BlockState) -> bool {
        let (picks, block) = (self.picks(self.kind), s.block());
        if !picks.is_empty() {
            return picks.iter().any(|c| c.is.contains(&block));
        }
        match self.task() {
            Kind::Mine => goods::ore(block),
            Kind::Chop => cx.tagged(s, "minecraft:logs"),
            // the ground itself only when there is nothing better anywhere
            _ => keys().better.contains(&block) || self.moves >= 6 && keys().dirt.contains(&block),
        }
    }

    /// Fills the queue with what he wants around here, nearest last.
    fn scan(&mut self, cx: &mut Cx) -> bool {
        let (at, task) = (cx.block(), self.task());
        let mut heights: HashMap<[i32; 2], Option<[Vec<i16>; 2]>> = HashMap::new();
        for x in at[0] - 20..=at[0] + 20 {
            for z in at[2] - 20..=at[2] + 20 {
                let map = heights.entry([x >> 4, z >> 4]).or_insert_with(|| {
                    let chunk = cx.level.chunk_ref(cx.host, [x >> 4, z >> 4]).filter(|_| cx.ready(x, z))?;
                    Some([chunk.heightmap(cx.host, Heightmap::MotionBlocking)?, chunk.heightmap(cx.host, Heightmap::OceanFloor)?])
                });
                let Some([crown, floor]) = map else { continue };
                let k = ((x & 15) + (z & 15) * 16) as usize;
                let (crown, floor) = (crown[k] as i32, floor[k] as i32);
                if task == Kind::Dig && crown - floor > REACH {
                    continue; // under deep water, or a tree
                }
                let mut top = if task == Kind::Dig { floor } else { crown };
                if cx.state([x, top, z]).is_none_or(|s| cx.is_air(s)) {
                    top -= 1;
                }
                // only trees that grew: wood under leaves that nobody placed
                if task == Kind::Chop {
                    let grew = |s: BlockState| cx.tagged(s, "minecraft:leaves") && s.property(&cx.host.block_states(), "persistent").ok().flatten() == Some("false");
                    if !cx.state([x, top, z]).is_some_and(grew) {
                        continue;
                    }
                }
                for y in (top - if task == Kind::Chop { 31 } else { 2 }..=top).rev() {
                    if cx.state([x, y, z]).is_some_and(|s| self.wanted(cx, s)) {
                        self.queue.push([x, y, z]);
                    } else if task == Kind::Dig {
                        break;
                    }
                }
            }
        }
        // shovel from the top down, chop from the bottom up
        self.queue.sort_by_key(|&p| std::cmp::Reverse((flat(p, at) as i32, if task == Kind::Dig { -p[1] } else { p[1] })));
        if !self.queue.is_empty() {
            self.moves = 0;
        }
        !self.queue.is_empty()
    }

    fn start(&mut self, cx: &mut Cx, p: Pos) {
        let Some(s) = cx.state(p) else { return };
        let tool = self.tool(cx);
        let fits = cx.drops_for(s, tool.as_ref());
        let hard = cx.host.block_states().destroy_speed(s).unwrap_or(1.0);
        let fast = cx.level.block_break_speed(cx.host, p, tool.as_ref()).unwrap_or(1.0).max(1.0);
        (self.breaking, self.break_ticks, self.bare) = (Some(p), 0, None);
        // as fast as a player when he is sent for things, else twice as fast
        let slow = if fits { 15.0 } else { 50.0 } * if Self::errand(self.kind) { 2.0 } else { 1.0 };
        self.break_time = ((hard * slow / fast).ceil() as i32).clamp(2, 100);
    }

    fn break_on(&mut self, cx: &mut Cx) {
        let Some(p) = self.breaking else { return };
        cx.stay();
        cx.mob().look_at(cx.host, p.map(|v| v as f64 + 0.5));
        if self.break_ticks % 8 == 0 {
            cx.swing();
        }
        self.break_ticks += 1;
        let me = cx.e.id() as i32;
        if self.break_ticks < self.break_time {
            cx.level.set_break_progress(cx.host, me, p, self.break_ticks * 10 / self.break_time);
            return;
        }
        self.breaking = None;
        cx.level.set_break_progress(cx.host, me, p, -1);
        let Some(s) = cx.state(p).filter(|&s| !cx.is_air(s)) else { return };
        let tool = self.tool(cx);
        let drops = if cx.drops_for(s, tool.as_ref()) { cx.level.block_drops(cx.host, p, tool.as_ref(), Some(cx.e)).ok().flatten().unwrap_or_default() } else { Vec::new() };
        if !matches!(cx.level.destroy_block_with_entity(cx.host, p, false, Some(cx.e), tool.as_ref(), false), Ok(Some(_))) {
            return;
        }
        if self.broken == 0 {
            let words = format!("starts to {} at {}, {}, {} blocks away.", self.kind.label().to_lowercase(), self.site[0], self.site[2], self.distance(cx.block(), &cx.dim));
            cx.tell(&words);
        }
        self.broken += 1;
        let wanted = self.wanted(cx, s);
        if Self::errand(self.kind) {
            self.fetched += wanted as u32; // it goes into what he crafts
            return;
        }
        // what he only dug through: a stack of each kind is enough, and nothing if he was sent for something else
        let enough = if wanted { u32::MAX } else if self.focus().is_some() { 0 } else { 64 };
        for drop in drops {
            let has: u32 = super::pack(cx.host, cx.e).iter().flatten().filter(|s| s.item() == drop.item()).map(|s| s.count()).sum();
            let left = if has >= enough { Some(drop) } else { super::store(cx.host, cx.e, drop) };
            if let Some(left) = left {
                let _ = cx.level.pop_resource(cx.host, p, left);
            }
        }
    }

    // ---------------------------------------------------------------- home again

    /// Back to his owner wherever they are now, or to where he left and sits down there.
    fn finish(&mut self, cx: &mut Cx, there: bool) {
        cx.let_go();
        if self.kind == Kind::Build && self.gathered {
            self.phase = Phase::Ready;
            self.forget();
            self.release(cx);
            cx.tell(&format!("is back with everything for {}. Sneak and right-click him and press Build to pick the spot.", self.plan_name));
        } else {
            if self.kind != Kind::Build {
                let mut haul: Vec<(String, u32)> = Vec::new();
                for stack in super::pack(cx.host, cx.e).into_iter().flatten().filter(|s| cx.host.max_damage(s.item()).unwrap_or(0) == 0) {
                    let name = goods::name(&stack.item().id(cx.host));
                    match haul.iter_mut().find(|h| h.0 == name) {
                        Some(h) => h.1 += stack.count(),
                        None => haul.push((name, stack.count())),
                    }
                }
                let list: Vec<String> = haul.iter().map(|(name, n)| format!("{n} {name}")).collect();
                cx.tell(&format!("is back with {}.", if list.is_empty() { "nothing".into() } else { list.join(", ") }));
            }
            self.end(cx);
        }
        super::sit(cx.host, cx.e, !there);
    }

    /// Forgets the job without another word.
    pub fn end(&mut self, cx: &mut Cx) {
        if !self.active() {
            return;
        }
        if self.kind == Kind::Build {
            self.forget_plan(cx);
        }
        self.stop_waiting(cx);
        self.release(cx);
        cx.let_go();
        (self.plan, self.stops, self.land, self.landed, self.away) = (None, None, None, None, None);
        self.kind = Kind::None;
        self.trail.clear();
        self.forget();
    }

    // ---------------------------------------------------------------- saving

    pub fn save(&self) -> Compound {
        let list = |all: &[Pos]| Tag::IntArray(all.concat());
        let id = |id: u128| Tag::IntArray((0..4).rev().map(|k| (id >> (32 * k)) as i32).collect());
        let built = |b: &Built| {
            Tag::compound([
                ("id", id(b.id)), ("name", Tag::String(b.name.as_str().into())), ("dim", Tag::String(b.dim.as_str().into())), ("at", list(&[b.at])), ("turn", Tag::Int(b.turn)), ("blocks", Tag::Int(b.blocks)),
            ])
        };
        let mut out = vec![("picks", Tag::Int(self.picked as i32)), ("builds", Tag::List(self.builds.iter().map(built).collect()))];
        if self.active() {
            let numbers = [
                self.kind as i32, self.phase as i32, self.worked, self.moves, self.lane, self.stuck, self.deep as i32, self.turn_right as i32, self.aside, self.turn as i32, self.broken, self.crafted, self.patience,
                self.fetch_count as i32, self.fetched as i32, self.away.map_or(0, |a| a as i32), self.heading as i32, self.gathered as i32, self.plan_turn, self.stage, self.cursor as i32, self.repaired,
            ];
            out.extend([
                ("numbers", Tag::IntArray(numbers.to_vec())), ("places", list(&[self.home, self.site, self.corner, self.gate.unwrap_or([i32::MIN; 3])])), ("trail", list(&self.trail)), ("wreck", id(self.wreck)),
                ("plan", Tag::String(self.plan_name.as_str().into())), ("fetch", Tag::String(self.fetch.map_or("", |f| f.name).into())),
            ]);
            if let Some(Landing::Onward(to, p)) = self.landed {
                out.push(("onward", Tag::IntArray(vec![to as i32, p[0], p[1], p[2]])));
            }
        }
        out.into_iter().map(|(k, v)| (k.into(), v)).collect()
    }

    pub fn load(saved: &Compound) -> Job {
        let ints = |t: Option<&Tag>| if let Some(Tag::IntArray(v)) = t { v.clone() } else { Vec::new() };
        let places = |t: Option<&Tag>| ints(t).chunks_exact(3).map(|p| [p[0], p[1], p[2]]).collect::<Vec<Pos>>();
        let words = |t: Option<&Tag>| if let Some(Tag::String(s)) = t { s.to_string_lossy() } else { String::new() };
        let id = |t: Option<&Tag>| ints(t).iter().fold(0u128, |id, &v| id << 32 | v as u32 as u128);
        let int = |t: Option<&Tag>| if let Some(&Tag::Int(v)) = t { v } else { 0 };
        let get = |k: &str| saved.get(&k.into());
        let mut job = Job { picked: int(get("picks")) as u32, last_distance: f64::MAX, ..Job::default() };
        if let Some(Tag::List(all)) = get("builds") {
            job.builds = all
                .iter()
                .map(|b| Built { id: id(b.get("id")), name: words(b.get("name")), dim: words(b.get("dim")), at: places(b.get("at")).first().copied().unwrap_or_default(), turn: int(b.get("turn")) & 3, blocks: int(b.get("blocks")) })
                .collect();
        }
        let (Ok(n), Ok(p)) = (<[i32; 22]>::try_from(ints(get("numbers"))), <[Pos; 4]>::try_from(places(get("places")))) else { return job };
        job.kind = Kind::ALL.get(n[0] as usize).copied().unwrap_or_default();
        job.phase = PHASES.get(n[1] as usize).copied().unwrap_or(Phase::Back);
        [job.worked, job.moves, job.lane, job.stuck] = [n[2], n[3], n[4], n[5]];
        (job.deep, job.turn_right, job.aside, job.turn, job.broken) = (n[6] != 0, n[7] != 0, n[8], n[9].max(0) as usize, n[10]);
        (job.crafted, job.patience, job.fetch_count, job.fetched) = (n[11], n[12], n[13] as u32, n[14] as u32);
        (job.away, job.heading, job.gathered) = ((1..3).contains(&n[15]).then_some(n[15] as usize), n[16] as usize & 3, n[17] != 0);
        (job.plan_turn, job.stage, job.cursor, job.repaired) = (n[18] & 3, n[19].clamp(0, 4), n[20].max(0) as usize, n[21]);
        [job.home, job.site, job.corner] = [p[0], p[1], p[2]];
        job.gate = (p[3][0] != i32::MIN).then_some(p[3]);
        (job.trail, job.wreck, job.plan_name) = (places(get("trail")), id(get("wreck")), words(get("plan")));
        job.fetch = goods::good(&format!("minecraft:{}", words(get("fetch")))).filter(|g| g.listed);
        if let [to, x, y, z] = ints(get("onward"))[..] {
            job.landed = Some(Landing::Onward((to as usize).min(2), [x, y, z]));
        }
        if job.kind == Kind::Fetch && job.fetch.is_none() {
            job.phase = Phase::Back; // the item is gone from the game, or from his list
        }
        if job.kind == Kind::Mine && job.phase == Phase::Work {
            job.next = Some(job.trail.last().copied().unwrap_or(job.site));
        }
        job
    }
}

/// How many blocks he does at once: big ones would take him days.
fn changes(plan: &Plan) -> usize {
    (plan.building.len().max(plan.clearing.len() / 8) / 12000).max(1)
}

/// Still the block he put there, if perhaps overgrown, trodden or rusty by now.
fn same(cx: &Cx, put: BlockState, there: BlockState) -> bool {
    let (a, b) = (put.block(), there.block());
    if a == b || keys().dirt.contains(&a) && keys().dirt.contains(&b) {
        return true;
    }
    let bare = |k: BlockKey| {
        let id = k.id(cx.host).replace("waxed_", "");
        ["exposed_", "weathered_", "oxidized_"].iter().fold(id, |id, age| id.replace(age, "")).replace("copper_block", "copper")
    };
    let (a, b) = (bare(a), bare(b));
    a == b && a.contains("copper")
}

fn force(cx: &mut Cx, chunk: [i32; 2], on: bool) {
    let Some(&controller) = TICKETS.get() else { return };
    if let Some(c) = cx.level.chunk_ref(cx.host, chunk) {
        c.set_mod_forced(cx.host, controller, TicketOwner::Entity(cx.id), on, false);
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_job_survives_saving() {
        let mut job = Job { kind: Kind::Fetch, phase: Phase::Work, home: [1, 2, 3], site: [-4, 70, 9], fetch: goods::good("minecraft:stone"), fetch_count: 64, fetched: 7, turn: 1, ..Job::default() };
        job.trail = vec![[1, 1, 1], [2, 2, 2]];
        job.gate = Some([5, 6, 7]);
        job.away = Some(1);
        job.builds.push(Built { id: 1 << 100 | 5, name: "hut".into(), dim: WORLDS[0].into(), at: [7, 8, 9], turn: 3, blocks: 12 });
        let back = Job::load(&job.save());
        assert_eq!(back.save(), job.save());
        assert_eq!((back.kind, back.phase, back.fetched, back.gate, back.away), (Kind::Fetch, Phase::Work, 7, Some([5, 6, 7]), Some(1)));
        assert_eq!(back.builds[0].id, 1 << 100 | 5);
    }

    #[test]
    fn an_errand_goes_through_the_worlds_in_order() {
        let job = Job { fetch: goods::good("minecraft:quartz_block"), fetch_count: 10, ..Job::default() };
        let stops = job.work_out(Kind::Fetch);
        assert_eq!(stops.iter().map(|s| s.level).collect::<Vec<_>>(), [1]);
        assert!(stops[0].need >= 10);
    }
}
