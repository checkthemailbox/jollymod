//! Jolly Gas stations and garages, now and then on flat land off the roads, and the Jabbas who work there (feature/Roadside,
//! feature/Shop and entity/JabbaWorker of the Fabric version). Both face south (+z), the way out.
use crate::items;
use crate::jabba::files;
use crate::keys;
use crate::phone::net::Spot;
use crate::roads::Roads;
use crate::sync::CAR;
use mod_api::{
    AttachmentCodec, AttachmentError, AttachmentType, AttackEntityEvent, BlockKey, BlockMetadata, BlockPart, BoundingBox, Compound, EntityInteractEvent, EntityPart, EntityRef, FoundStructure, GeneralEntityTickEvent, GenerationContext, HeightmapType, Holder, InteractionResult, ItemStack, LevelRef, MobRef,
    PieceContext, PlayerRef, Registrar, ServerHost, SoundSource, StructureError, StructurePiece, StructureType, Tag, Text, UseWithoutItemEvent, VarInt,
};
use std::collections::HashMap;
use std::sync::{Arc, Mutex, OnceLock};

pub const WORKER: &str = "jollymod:jabba_worker";
const FRAME: &str = "minecraft:glow_item_frame";
pub const MECHANIC: &str = "Jabba the Mechanic";
/// What the store sells: an item, its price in emeralds, how many you get.
const GOODS: [(&str, i32, u32); 10] = [
    ("jollymod:candy_cane", 1, 4),
    ("jollymod:peppermint", 1, 4),
    ("jollymod:gumdrop", 1, 4),
    ("jollymod:gingerbread_cookie", 1, 3),
    ("jollymod:hot_cocoa", 1, 2),
    ("jollymod:hot_coffee", 1, 2),
    ("jollymod:star_cookie", 2, 1),
    ("jollymod:golden_walnut", 3, 1),
    ("jollymod:green_apple", 1, 2),
    ("minecraft:coal", 1, 8),
];
/// How long the attendant and the mechanic take, and how far from the attendant the car can be.
const FILL: u32 = 60;
const REPAIR: u32 = 400;
const FILL_RANGE: f64 = 40.0;

#[derive(Clone, Copy, Debug, PartialEq)]
enum Kind {
    GasStation,
    Garage,
}

impl Kind {
    /// Blocks along x and z.
    fn size(self) -> [i32; 2] {
        if self == Kind::GasStation { [21, 17] } else { [15, 15] }
    }
}

const NAMES: [&str; 29] = [
    "air", "dirt", "bedrock", "gray_concrete", "white_concrete", "green_concrete", "yellow_concrete", "glass_pane", "sea_lantern", "polished_diorite", "smooth_quartz", "lectern", "barrel", "red_wool", "cauldron",
    "candle", "spruce_planks", "spruce_slab", "smooth_stone", "stone_bricks", "polished_andesite", "stone_brick_slab", "anvil", "smithing_table", "crafting_table", "lantern", "grindstone", "blast_furnace", "iron_block",
];
static BLOCKS: OnceLock<HashMap<&'static str, BlockKey>> = OnceLock::new();

pub fn register(r: &mut dyn Registrar) {
    let mut blocks: HashMap<&str, BlockKey> = NAMES.iter().map(|&n| (n, r.block_key(&format!("minecraft:{n}")))).collect();
    blocks.insert("iron_chain", r.block_key("minecraft:iron_chain"));
    for name in ["gas_pump", "jolly_gas_sign", "garage_sign"] {
        blocks.insert(name, r.block_key(&format!("jollymod:{name}")));
    }
    r.block_part(blocks["gas_pump"], Pump);
    r.entity_part(WORKER, Worker);
    let _ = BLOCKS.set(blocks);
    r.register_structure_type("gas_station", Site(Kind::GasStation));
    r.register_structure_type("garage", Site(Kind::Garage));
}

/// Where stations and garages stand, for the phone's Roadside app.
#[derive(Default)]
struct Built {
    /// Since the last look; the world is made on other threads.
    new: Vec<(Kind, [i32; 2])>,
    /// As in the file of the world, once that has been read.
    all: Option<Vec<(Kind, [i32; 2])>>,
}

static BUILT: Mutex<Built> = Mutex::new(Built { new: Vec::new(), all: None });
const FILE: &str = "roadside.nbt";

/// The nearest gas station and garage that have been built.
pub fn found(host: &dyn ServerHost, at: [i32; 3]) -> (Option<Spot>, Option<Spot>) {
    let mut built = BUILT.lock().unwrap();
    let new = std::mem::take(&mut built.new);
    let all = built.all.get_or_insert_with(|| {
        let file = files::read(host, FILE).unwrap_or_default();
        let Ok((tag, _)) = Tag::from_network_bytes(&file, Some(16 << 20)) else { return Vec::new() };
        let Some(Tag::IntArray(v)) = tag.get("all") else { return Vec::new() };
        v.chunks_exact(3).map(|v| (if v[0] == 0 { Kind::GasStation } else { Kind::Garage }, [v[1], v[2]])).collect()
    });
    let before = all.len();
    for place in new {
        if !all.contains(&place) {
            all.push(place);
        }
    }
    if all.len() != before {
        let flat = all.iter().flat_map(|(k, [x, z])| [(*k == Kind::Garage) as i32, *x, *z]).collect();
        if let Ok(bytes) = Tag::compound([("all", Tag::IntArray(flat))]).to_network_bytes() {
            let _ = files::write(host, FILE, &bytes);
        }
    }
    let one = |kind| {
        let near = all.iter().filter(|b| b.0 == kind).min_by_key(|(_, [x, z])| (*x as i64 - at[0] as i64).pow(2) + (*z as i64 - at[2] as i64).pow(2));
        near.map(|&(_, [x, z])| Spot { x: VarInt(x), z: VarInt(z) })
    };
    (one(Kind::GasStation), one(Kind::Garage))
}

pub fn stopped() {
    *BUILT.lock().unwrap() = Built::default();
    JOBS.lock().unwrap().clear();
    ASKED.lock().unwrap().clear();
    WALKS.lock().unwrap().clear();
}

struct Site(Kind);

/// Its north-west corner, on the ground.
#[derive(Debug)]
struct Building(Kind, [i32; 3]);

impl StructureType for Site {
    /// Flat dry land, a few blocks up or down at most, and not on a road.
    fn find_generation_point(&self, cx: &mut dyn GenerationContext) -> Option<FoundStructure> {
        let [width, depth] = self.0.size();
        let corner = [cx.chunk().x * 16, cx.chunk().z * 16];
        let middle = [corner[0] as f64 + width as f64 / 2.0, corner[1] as f64 + depth as f64 / 2.0];
        let roads = Roads { seed: cx.seed() };
        for along_z in [true, false] {
            let k = roads.nearest(along_z, middle[0], middle[1]);
            // wide enough that a road's slopes do not cut into it either
            if roads.across(along_z, k, middle[0], middle[1]).abs() < width as f64 / 2.0 + 24.0 {
                return None;
            }
        }
        let mut heights = Vec::new();
        for (dx, dz) in (0..9).map(|i| (i % 3, i / 3)) {
            let (x, z) = (corner[0] + dx * width / 2, corner[1] + dz * depth / 2);
            let y = cx.base_height(x, z, HeightmapType::WorldSurfaceWg);
            if cx.base_height(x, z, HeightmapType::OceanFloorWg) != y {
                return None;
            }
            heights.push(y);
        }
        heights.sort();
        if heights[8] - heights[0] > 4 {
            return None;
        }
        let at = [corner[0], heights[4], corner[1]];
        Some(FoundStructure { position: at, pieces: vec![Arc::new(Building(self.0, at))] })
    }

    fn load_piece(&self, _: &dyn BlockMetadata, tag: &Compound) -> Result<Arc<dyn StructurePiece>, StructureError> {
        match tag.get(&"at".into()) {
            Some(Tag::IntArray(v)) if v.len() == 3 => Ok(Arc::new(Building(self.0, [v[0], v[1], v[2]]))),
            _ => Err(StructureError("a roadside building without its place".into())),
        }
    }
}

impl StructurePiece for Building {
    fn bounding_box(&self) -> BoundingBox {
        let ([x, y, z], [width, depth]) = (self.1, self.0.size());
        BoundingBox::new([x - 1, y - 8, z - 1], [x + width, y + 10, z + depth])
    }

    fn add_additional_save_data(&self, tag: &mut Compound) {
        tag.insert("at".into(), Tag::IntArray(self.1.to_vec()));
    }

    fn post_process(&self, cx: &mut dyn PieceContext) -> Result<(), StructureError> {
        let place = (self.0, [self.1[0] + self.0.size()[0] / 2, self.1[2] + self.0.size()[1] / 2]);
        let mut built = BUILT.lock().unwrap();
        if !built.new.contains(&place) {
            built.new.push(place);
        }
        drop(built);
        let mut b = Builder { cx, corner: self.1 };
        match self.0 {
            Kind::GasStation => b.gas_station(),
            Kind::Garage => b.garage(),
        }
        Ok(())
    }
}

/// Places blocks relative to a corner, those in the chunk being built.
struct Builder<'a> {
    cx: &'a mut dyn PieceContext,
    corner: [i32; 3],
}

const PANE_X: &[(&str, &str)] = &[("east", "true"), ("west", "true")];
const PANE_Z: &[(&str, &str)] = &[("north", "true"), ("south", "true")];

impl Builder<'_> {
    fn at(&self, x: i32, y: i32, z: i32) -> [i32; 3] {
        [self.corner[0] + x, self.corner[1] + y, self.corner[2] + z]
    }

    fn here(&self, x: i32, z: i32) -> bool {
        let (at, chunk) = (self.at(x, 0, z), self.cx.chunk());
        at[0].div_euclid(16) == chunk.x && at[2].div_euclid(16) == chunk.z
    }

    fn put(&mut self, x: i32, y: i32, z: i32, block: &str, properties: &[(&str, &str)]) {
        if self.here(x, z) {
            let state = self.cx.state_with(BLOCKS.get().unwrap()[block], properties);
            self.cx.set_block(self.at(x, y, z), state);
        }
    }

    fn set(&mut self, x: i32, y: i32, z: i32, block: &str) {
        self.put(x, y, z, block, &[]);
    }

    fn fill(&mut self, from: [i32; 3], to: [i32; 3], block: &str) {
        for x in from[0]..=to[0] {
            for z in from[2]..=to[2] {
                for y in from[1]..=to[1] {
                    self.set(x, y, z, block);
                }
            }
        }
    }

    /// Walls all round, then empty inside.
    fn walls(&mut self, x: i32, y: i32, z: i32, block: &str) {
        self.fill([0, 0, 0], [x, y, z], block);
        self.fill([1, 0, 1], [x - 1, y, z - 1], "air");
    }

    /// The pad, with earth under it where the land dips and nothing over it.
    fn ground(&mut self, width: i32, depth: i32) {
        self.fill([-1, -1, -1], [width, -1, depth], "gray_concrete");
        self.fill([-1, 0, -1], [width, 10, depth], "air");
        for (x, z) in (-1..=width).flat_map(|x| (-1..=depth).map(move |z| (x, z))) {
            for y in (-8..=-2).rev() {
                let there = self.cx.block(self.at(x, y, z)).filter(|_| self.here(x, z));
                if there.is_none_or(|s| self.cx.solid_render(s)) {
                    break;
                }
                self.set(x, y, z, "dirt");
            }
        }
    }

    fn worker(&mut self, x: i32, z: i32, name: &str, offers: Vec<Tag>) {
        if !self.here(x, z) {
            return;
        }
        let text = |t: &str| Tag::String(t.into());
        let mut nbt = entity(WORKER, self.at(x, 0, z), 0.0);
        nbt.insert("NoAI".into(), Tag::Byte(1));
        nbt.insert("Invulnerable".into(), Tag::Byte(1));
        nbt.insert("PersistenceRequired".into(), Tag::Byte(1));
        nbt.insert("CustomName".into(), text(name));
        nbt.insert("Offers".into(), Tag::Compound([("Recipes".into(), Tag::List(offers))].into()));
        self.cx.entity(nbt);
    }

    fn gas_station(&mut self) {
        self.ground(21, 17);
        for x in (10..=20).step_by(2) {
            self.set(x, -1, 5, "white_concrete");
            self.set(x, -1, 11, "white_concrete");
        }
        // the store, its door in front
        self.walls(8, 3, 12, "white_concrete");
        self.fill([0, 4, 0], [8, 4, 12], "green_concrete");
        self.fill([0, 4, 0], [8, 4, 0], "white_concrete");
        for (x, z) in [(2, 4), (6, 4), (2, 9), (6, 9)] {
            self.set(x, 4, z, "sea_lantern");
        }
        self.fill([1, -1, 1], [7, -1, 11], "polished_diorite");
        self.fill([5, 0, 12], [6, 1, 12], "air");
        self.fill([5, -1, 12], [6, -1, 12], "polished_diorite");
        for x in [1, 2, 3, 7] {
            self.put(x, 1, 12, "glass_pane", PANE_X);
        }
        for z in [2, 3, 5, 6, 8, 9, 10] {
            self.put(0, 1, z, "glass_pane", PANE_Z);
            self.put(8, 1, z, "glass_pane", PANE_Z);
        }
        // the counter with the till, the stock and the coffee
        self.fill([1, 0, 3], [3, 0, 3], "smooth_quartz");
        self.put(3, 1, 3, "lectern", &[("facing", "north")]);
        self.fill([5, 0, 1], [7, 0, 1], "barrel");
        self.set(6, 1, 1, "red_wool");
        self.set(7, 0, 10, "cauldron");
        self.put(7, 1, 10, "candle", &[("lit", "true")]);
        // the shelf, with the goods on show on both sides
        self.fill([4, 0, 5], [4, 1, 9], "spruce_planks");
        self.fill([4, 2, 5], [4, 2, 9], "spruce_slab");
        for i in 0..GOODS.len() {
            let (west, z) = (i < 5, 5 + (i % 5) as i32);
            for y in 0..=1 {
                self.frame(if west { 3 } else { 5 }, y, z, west, i);
            }
        }
        // the canopy on its pillars
        for (x, z) in [(10, 3), (20, 3), (10, 13), (20, 13)] {
            self.fill([x, 0, z], [x, 3, z], "white_concrete");
        }
        self.fill([9, 4, 2], [21, 4, 14], "green_concrete");
        self.fill([9, 5, 2], [21, 5, 2], "white_concrete");
        self.fill([9, 5, 14], [21, 5, 14], "white_concrete");
        for (x, z) in [(12, 5), (15, 5), (18, 5), (12, 11), (15, 11), (18, 11)] {
            self.set(x, 4, z, "sea_lantern");
        }
        self.fill([12, -1, 8], [18, -1, 8], "smooth_stone");
        self.put(13, 0, 8, "gas_pump", &[("facing", "south")]);
        self.put(17, 0, 8, "gas_pump", &[("facing", "north")]);
        self.put(3, 0, 15, "jolly_gas_sign", &[("facing", "south")]);
        let stack = |id: &str, count: i32| Tag::Compound([("id".into(), Tag::String(id.into())), ("count".into(), Tag::Int(count))].into());
        let offers = GOODS.iter().map(|&(id, price, count)| {
            let whole = [("maxUses", i32::MAX), ("uses", 0), ("xp", 0)].map(|(k, v)| (k.into(), Tag::Int(v)));
            let mut offer: Compound = [("buy".into(), stack("minecraft:emerald", price)), ("sell".into(), stack(id, count as i32)), ("rewardExp".into(), Tag::Byte(0))].into();
            offer.extend(whole);
            Tag::Compound(offer)
        });
        self.worker(2, 2, "Jabba · Jolly Gas", offers.collect());
    }

    /// A good on display in a frame nobody can take down: left-click it to buy.
    fn frame(&mut self, x: i32, y: i32, z: i32, west: bool, good: usize) {
        if !self.here(x, z) {
            return;
        }
        let (id, price, count) = GOODS[good];
        let text = |t: String| Tag::String(t.as_str().into());
        let times = if count > 1 { format!(" ×{count}") } else { String::new() };
        let name: Compound = [
            ("translate".into(), text(key(id))),
            ("extra".into(), Tag::List(vec![text(format!("{times} · {}", emeralds(price)))])),
            ("color".into(), text("green".into())),
            ("italic".into(), Tag::Byte(0)),
        ]
        .into();
        let data: Compound = [("jolly_shop".into(), Tag::Int(good as i32))].into();
        let components: Compound = [("minecraft:custom_name".into(), Tag::Compound(name)), ("minecraft:custom_data".into(), Tag::Compound(data))].into();
        let item: Compound = [("id".into(), text(id.into())), ("count".into(), Tag::Int(1)), ("components".into(), Tag::Compound(components))].into();
        let mut nbt = entity(FRAME, self.at(x, y, z), 0.0);
        nbt.insert("block_pos".into(), Tag::IntArray(self.at(x, y, z).to_vec()));
        nbt.insert("Facing".into(), Tag::Byte(if west { 4 } else { 5 }));
        nbt.insert("Fixed".into(), Tag::Byte(1));
        nbt.insert("Item".into(), Tag::Compound(item));
        self.cx.entity(nbt);
    }

    fn garage(&mut self) {
        self.ground(15, 15);
        // the workshop, its big door in front
        self.walls(14, 4, 12, "stone_bricks");
        self.fill([0, 5, 0], [14, 5, 12], "stone_brick_slab");
        self.fill([1, -1, 1], [13, -1, 11], "polished_andesite");
        self.fill([4, 0, 12], [10, 3, 12], "air");
        self.fill([4, -1, 12], [10, -1, 12], "polished_andesite");
        for x in [1, 2, 12, 13] {
            self.put(x, 2, 12, "glass_pane", PANE_X);
        }
        // the bay, marked out in yellow
        self.fill([4, -1, 2], [10, -1, 2], "yellow_concrete");
        self.fill([4, -1, 2], [4, -1, 10], "yellow_concrete");
        self.fill([10, -1, 2], [10, -1, 10], "yellow_concrete");
        for (x, z) in [5, 7, 9].into_iter().flat_map(|x| [3, 6, 9].map(|z| (x, z))) {
            self.set(x, 5, z, "sea_lantern");
        }
        for (x, y, z, block) in [
            (1, 0, 2, "anvil"), (1, 0, 4, "smithing_table"), (1, 0, 5, "crafting_table"), (1, 0, 6, "barrel"), (1, 1, 6, "lantern"), (13, 0, 2, "blast_furnace"), (13, 0, 3, "iron_block"), (13, 0, 4, "iron_chain"),
        ] {
            self.set(x, y, z, block);
        }
        self.put(1, 0, 8, "grindstone", &[("face", "floor")]);
        self.put(7, 4, 13, "garage_sign", &[("facing", "south")]);
        self.worker(2, 3, MECHANIC, Vec::new());
    }
}

fn entity(id: &str, at: [i32; 3], yaw: f32) -> Compound {
    let place = [at[0] as f64 + 0.5, at[1] as f64, at[2] as f64 + 0.5].map(|v| Tag::Double(v.to_bits())).to_vec();
    [("id".into(), Tag::String(id.into())), ("Pos".into(), Tag::List(place)), ("Rotation".into(), Tag::List([yaw, 0.0].map(|v: f32| Tag::Float(v.to_bits())).to_vec()))].into()
}

/// The name of an item in the language files.
fn key(id: &str) -> String {
    format!("item.{}", id.replace(':', "."))
}

pub fn emeralds(n: i32) -> String {
    format!("{n} emerald{}", if n == 1 { "" } else { "s" })
}

/// Fills the nearest car, for free.
struct Pump;

#[mod_api::horizon_part]
impl BlockPart for Pump {
    fn use_without_item(&self, host: &mut dyn ServerHost, event: &mut UseWithoutItemEvent<'_>) -> Option<InteractionResult> {
        let player = host.player(event.click.player)?;
        let level = player.entity().level(host)?;
        let at = event.click.pos.map(|v| v as f64 + 0.5);
        let words = match nearest(host, level, at, 7.0, |_| true) {
            None => "Park a car by the pump to fill it up",
            Some(car) if !empty(host, car) => "The tank is already full",
            Some(car) => {
                fill(host, car);
                level.play_sound(host, "minecraft:item.bucket.fill_lava", at, SoundSource::Blocks, 1.0, 1.3);
                "Filled up! Fuel: 100% (free at Jolly Gas)"
            }
        };
        let _ = player.action_bar(host, Text::literal(words));
        Some(InteractionResult::Success)
    }
}

/// The nearest car to a spot that will do.
fn nearest(host: &mut dyn ServerHost, level: LevelRef, at: [f64; 3], range: f64, will_do: impl Fn(&crate::sync::CarState) -> bool) -> Option<EntityRef> {
    let mut best = None;
    for e in level.entities_in(host, at.map(|v| v - range), at.map(|v| v + range)).unwrap_or_default() {
        if e.kind(host).is_none_or(|k| k.id(host) != crate::car::ID) {
            continue;
        }
        let (Some(p), Some(c)) = (e.position(host), crate::car::state(host, e)) else { continue };
        let d: f64 = (0..3).map(|k| (p[k] - at[k]).powi(2)).sum();
        if d < range * range && will_do(&c) && best.is_none_or(|(other, _)| d < other) {
            best = Some((d, e));
        }
    }
    best.map(|(_, e)| e)
}

fn empty(host: &mut dyn ServerHost, car: EntityRef) -> bool {
    crate::car::state(host, car).is_some_and(|c| c.fuel < 0.99)
}

fn fill(host: &mut dyn ServerHost, car: EntityRef) {
    if let Some(mut c) = crate::car::state(host, car) {
        c.fuel = 1.0;
        let _ = CAR.set(host, Holder::Entity(car.id()), c);
    }
}

/// What the workers are doing: the worker, the car, who asked, and for how long he has worked on it already.
#[derive(Clone, Copy)]
struct Job {
    worker: u32,
    car: EntityRef,
    player: u128,
    mechanic: bool,
    ticks: u32,
}
static JOBS: Mutex<Vec<Job>> = Mutex::new(Vec::new());
/// Repairs asked for since the mechanic's last tick: the player, the mechanic and the car.
static ASKED: Mutex<Vec<(u128, u32, u128)>> = Mutex::new(Vec::new());

/// Where a worker waits: remembered from the first time he leaves it, so that he also finds back after a restart.
static POST: AttachmentType<[i32; 3]> = AttachmentType {
    namespace: "jollymod",
    name: "post",
    default: || [0; 3],
    codec: Some(AttachmentCodec {
        encode: |p| Ok([("at".into(), Tag::IntArray(p.to_vec()))].into()),
        decode: |c| match c.get(&"at".into()) {
            Some(Tag::IntArray(v)) if v.len() == 3 => Ok([v[0], v[1], v[2]]),
            _ => Err(AttachmentError::Decode),
        },
    }),
    copy_on_death: false,
    sync: false,
};

/// How a worker gets on with the way he crawls.
#[derive(Clone, Copy)]
struct Walk {
    check: u32,
    left: f64,
    /// Ticks he still slithers straight ahead.
    straight: u32,
}
static WALKS: Mutex<Vec<(u32, Walk)>> = Mutex::new(Vec::new());

/// The mechanic is at work on this car: nobody gets in, and nothing happens to it.
pub fn locked(car: EntityRef) -> bool {
    JOBS.lock().unwrap().iter().any(|j| j.mechanic && j.car == car)
}

pub fn repair(player: u128, worker: u32, car: u128) {
    ASKED.lock().unwrap().push((player, worker, car));
}

fn say(host: &mut dyn ServerHost, player: PlayerRef, mechanic: bool, words: &str) {
    let _ = player.tell(host, Text::literal(format!("<{}> {words}", if mechanic { MECHANIC } else { "Jabba · Jolly Gas" })));
}

fn name(kind: i32) -> &'static str {
    crate::car::KINDS[kind.max(0) as usize % crate::car::KINDS.len()].label
}

/// Somebody talks to a worker: the attendant fills up their car if it needs it, or else opens the shop (None); the mechanic
/// shows them their cars.
pub fn asked(host: &mut dyn ServerHost, event: &EntityInteractEvent<'_>) -> Option<InteractionResult> {
    let player = host.players().acting_player()?;
    let worker = host.entity(event.entity as u32)?;
    let level = worker.level(host)?;
    let mechanic = is_mechanic(host, worker);
    if event.hand != mod_api::Hand::Main {
        return Some(InteractionResult::Consume);
    }
    let job = JOBS.lock().unwrap().iter().find(|j| j.worker == worker.id()).copied();
    if mechanic {
        let car = job.and_then(|j| Some((j, crate::car::state(host, j.car)?)));
        let busy = car.map_or(String::new(), |(j, c)| format!("Working on a {}, {} s left", name(c.kind), (REPAIR.saturating_sub(j.ticks) / 20).max(1)));
        crate::mechanic::show(host, player, worker, busy);
        return Some(InteractionResult::Success);
    }
    let car = theirs(host, level, worker, player).filter(|_| job.is_none())?;
    let kind = crate::car::state(host, car)?.kind;
    JOBS.lock().unwrap().push(Job { worker: worker.id(), car, player: player.uuid(), mechanic, ticks: 0 });
    say(host, player, false, &format!("Coming! I'll fill up your {}, on the house. Ask me again for the shop.", name(kind)));
    Some(InteractionResult::Success)
}

fn is_mechanic(host: &dyn ServerHost, worker: EntityRef) -> bool {
    worker.custom_name(host).ok().flatten().is_some_and(|n| n.plain() == MECHANIC)
}

/// The car a player wants filled up: the one they sit in, else their nearest, else one of nobody's that they stand by.
fn theirs(host: &mut dyn ServerHost, level: LevelRef, worker: EntityRef, player: PlayerRef) -> Option<EntityRef> {
    let (from, at) = (worker.position(host)?, player.entity().position(host)?);
    let mut best: Option<(f64, EntityRef)> = None;
    for e in level.entities_in(host, from.map(|v| v - FILL_RANGE), from.map(|v| v + FILL_RANGE)).unwrap_or_default() {
        if e.kind(host).is_none_or(|k| k.id(host) != crate::car::ID) || locked(e) {
            continue;
        }
        let Some((p, _)) = e.position(host).zip(crate::car::state(host, e).filter(|c| !c.traffic && c.fuel < 0.99)) else { continue };
        let owner = crate::mechanic::deed(host, e).map(|d| d.owner);
        let mut d: f64 = (0..3).map(|k| (p[k] - at[k]).powi(2)).sum();
        if e.passengers(host).is_some_and(|all| all.contains(&player.entity())) {
            d = -1.0;
        } else if owner != Some(player.uuid()) && !(owner.is_none() && d < 64.0) {
            continue;
        }
        if best.is_none_or(|b| d < b.0) {
            best = Some((d, e));
        }
    }
    best.map(|b| b.1)
}

struct Worker;

#[mod_api::horizon_part]
impl EntityPart for Worker {
    fn general_entity_tick(&self, host: &mut dyn ServerHost, event: &mut GeneralEntityTickEvent<'_>) {
        let me = event.entity;
        let wanted: Vec<_> = ASKED.lock().unwrap().extract_if(.., |a| a.1 == me.id()).collect();
        for (player, _, car) in wanted {
            fetch(host, me, player, car);
        }
        let job = JOBS.lock().unwrap().iter().find(|j| j.worker == me.id()).copied();
        if let Some(job) = job {
            // it stays on the list meanwhile: that keeps the car locked
            let still = work(host, me, job);
            let mut jobs = JOBS.lock().unwrap();
            jobs.retain(|j| j.worker != me.id());
            jobs.extend(still);
            return;
        }
        let home = POST.get_existing(host, Holder::Entity(me.id())).ok().flatten().map(|p| [p[0] as f64 + 0.5, p[1] as f64, p[2] as f64 + 0.5]);
        if home.is_some_and(|home| !go(host, me, home)) {
            return;
        }
        watch(host, me);
    }
}

/// He has no mind of his own at his post, so he is turned to whoever is near.
fn watch(host: &mut dyn ServerHost, me: EntityRef) {
    if me.tick_count(host).unwrap_or(0) % 5 != 0 {
        return;
    }
    let (Some(level), Some(from)) = (me.level(host), me.position(host)) else { return };
    let mut near: Option<(f64, [f64; 3])> = None;
    for player in host.players().server_players() {
        let Some(at) = player.entity().position(host).filter(|_| player.entity().level(host) == Some(level)) else { continue };
        let d: f64 = (0..3).map(|k| (at[k] - from[k]).powi(2)).sum();
        if d < 64.0 && near.is_none_or(|n| d < n.0) {
            near = Some((d, at));
        }
    }
    if let Some((_, at)) = near {
        turn(host, me, heading(from, at));
    }
}

fn heading(from: [f64; 3], to: [f64; 3]) -> f32 {
    (from[0] - to[0]).atan2(to[2] - from[2]).to_degrees() as f32
}

fn turn(host: &mut dyn ServerHost, me: EntityRef, yaw: f32) {
    me.set_rotation(host, yaw, 0.0);
    me.set_head_yaw(host, yaw);
    let _ = me.set_body_yaw(host, yaw);
}

/// Crawls towards a spot; true once he is there. If he gets stuck, he slithers straight over (or through) the way.
fn go(host: &mut dyn ServerHost, me: EntityRef, to: [f64; 3]) -> bool {
    let Some(at) = me.position(host) else { return false };
    let mob = MobRef::new(me);
    let left = (to[0] - at[0]).hypot(to[2] - at[2]);
    let mut walks = WALKS.lock().unwrap();
    let known = walks.iter().position(|w| w.0 == me.id());
    if left < 1.2 {
        if let Some(i) = known {
            walks.swap_remove(i);
        }
        if mob.no_ai(host) != Some(true) {
            mob.stop(host);
            mob.set_no_ai(host, true);
        }
        return true;
    }
    let i = known.unwrap_or_else(|| {
        walks.push((me.id(), Walk { check: 0, left: f64::MAX, straight: 0 }));
        walks.len() - 1
    });
    let walk = &mut walks[i].1;
    if walk.straight > 0 {
        walk.straight -= 1;
        mob.set_no_ai(host, true);
        let way: [f64; 3] = std::array::from_fn(|k| to[k] - at[k]);
        let far = way.iter().map(|w| w * w).sum::<f64>().sqrt().max(0.2);
        let yaw = heading(at, to);
        me.teleport_to(host, std::array::from_fn(|k| at[k] + way[k] * 0.2 / far), Some([yaw, 0.0]));
        let _ = me.set_body_yaw(host, yaw);
        return false;
    }
    if walk.check % 10 == 0 {
        mob.set_no_ai(host, false);
        // what a trader does of its own accord he does not
        for goal in mob.goals(host).unwrap_or_default() {
            mob.remove_goal(host, goal.id);
        }
        mob.move_to(host, to, 1.0);
    }
    walk.check += 1;
    if walk.check >= 40 {
        if walk.left - left < 1.0 {
            walk.straight = 60;
        }
        (walk.left, walk.check) = (left, 0);
    }
    false
}

/// Remembers where a worker stands before he leaves for the first time.
fn post(host: &mut dyn ServerHost, me: EntityRef) -> Option<[i32; 3]> {
    let holder = Holder::Entity(me.id());
    if let Some(post) = POST.get_existing(host, holder).ok().flatten() {
        return Some(post);
    }
    let post = me.position(host)?.map(|v| v.floor() as i32);
    POST.set(host, holder, post).ok()?;
    Some(post)
}

/// The mechanic fetches a player's car into his garage, from wherever it is.
fn fetch(host: &mut dyn ServerHost, me: EntityRef, player: u128, id: u128) -> Option<()> {
    let player = host.player(player)?;
    let (level, at, theirs) = (me.level(host)?, me.position(host)?, player.entity().position(host)?);
    if player.entity().level(host) != Some(level) || (0..3).map(|k| (at[k] - theirs[k]).powi(2)).sum::<f64>() > 100.0 || !is_mechanic(host, me) {
        return None;
    }
    let record = crate::mechanic::get(host, id).filter(|r| r.owner == player.uuid())?;
    if JOBS.lock().unwrap().iter().any(|j| j.worker == me.id()) {
        say(host, player, true, "I'm working on another car right now. Come back in a bit!");
        return None;
    }
    let car = name(record.kind);
    if record.wear <= 0.0 && record.lost == 0 {
        say(host, player, true, &format!("Your {car} is in perfect shape!"));
        return None;
    }
    let post = post(host, me)?;
    // the middle of the bay beside his post (see Builder::garage); its door is to the south
    let bay = [post[0] as f64 + 5.5, post[1] as f64, post[2] as f64 + 3.5];
    let near = level.entities_in(host, [bay[0] - 2.5, bay[1] - 1.0, bay[2] - 3.5], [bay[0] + 2.5, bay[1] + 2.0, bay[2] + 3.5]).unwrap_or_default();
    for other in near {
        if other.kind(host).is_some_and(|k| k.id(host) == crate::car::ID) && crate::mechanic::deed(host, other).is_none_or(|d| d.id != id) {
            say(host, player, true, "There's still a car in my garage. Drive it out first!");
            return None;
        }
    }
    let state = crate::sync::CarState { kind: record.kind, fuel: record.fuel, wear: record.wear, lost: record.lost, gear: 0, ..crate::sync::CarState::NEW };
    let new = crate::car::spawn(host, level, bay, 0.0, state)?;
    // only now that the new one is there does the old one go
    let copy = crate::mechanic::fetch(host, id)?;
    crate::mechanic::sign(host, new, crate::mechanic::Deed { owner: record.owner, id, copy });
    crate::mechanic::update(host, new, &state);
    level.play_sound(host, "minecraft:block.piston.extend", bay, SoundSource::Blocks, 0.8, 0.6);
    JOBS.lock().unwrap().push(Job { worker: me.id(), car: new, player: player.uuid(), mechanic: true, ticks: 0 });
    say(host, player, true, &format!("Got it, your {car} is in my garage now. Give me about 20 seconds!"));
    Some(())
}

/// One tick of a job; None once it is over, or the car is gone.
fn work(host: &mut dyn ServerHost, me: EntityRef, mut j: Job) -> Option<Job> {
    let (level, from, at) = (me.level(host)?, me.position(host)?, j.car.position(host)?);
    let player = host.player(j.player);
    if !j.mechanic && (0..3).any(|k| (from[k] - at[k]).abs() > FILL_RANGE + 20.0) || j.car.level(host) != Some(level) {
        if let Some(player) = player {
            say(host, player, j.mechanic, "Hey, where are you going? I'm not done yet!");
        }
        return None;
    }
    post(host, me)?;
    // beside the driver's door
    let (s, c) = (j.car.rotation(host)?[0] as f64).to_radians().sin_cos();
    if !go(host, me, [at[0] + c * 1.9, at[1], at[2] + s * 1.9]) {
        return Some(j);
    }
    j.ticks += 1;
    if j.ticks % 20 == 1 {
        turn(host, me, heading(from, at));
    }
    if j.mechanic {
        if j.ticks % 30 == 0 {
            let sound = if j.ticks % 90 == 0 { "minecraft:block.anvil.use" } else { "minecraft:block.smithing_table.use" };
            level.play_sound(host, sound, at, SoundSource::Neutral, 0.5, 1.1 + keys::dice() as f32 * 0.3);
            level.send_particles(host, &keys::particle("crit"), None, [at[0], at[1] + 0.8, at[2]], [0.8, 0.3, 0.8], 0.2, 8);
        }
        if j.ticks < REPAIR {
            return Some(j);
        }
    } else {
        if j.ticks % 20 == 0 {
            level.play_sound(host, "minecraft:item.bucket.empty", at, SoundSource::Neutral, 0.5, 0.7);
        }
        if j.ticks < FILL {
            return Some(j);
        }
    }
    let mut c = crate::car::state(host, j.car)?;
    if j.mechanic {
        crate::car::mend(host, j.car);
        (c.wear, c.lost) = (0.0, 0);
        level.play_sound(host, "minecraft:block.anvil.use", at, SoundSource::Neutral, 0.8, 1.2);
    } else {
        c.fuel = 1.0;
        level.play_sound(host, "minecraft:item.bucket.fill_lava", at, SoundSource::Neutral, 0.8, 1.3);
    }
    let _ = CAR.set(host, Holder::Entity(j.car.id()), c);
    crate::mechanic::update(host, j.car, &c);
    if let Some(player) = player {
        let car = name(c.kind);
        let words = if j.mechanic { format!("Your {car} is fixed, good as new! It's waiting in my garage, come and drive it out.") } else { format!("Your {car} is filled up! Have a jolly day.") };
        say(host, player, j.mechanic, &words);
    }
    None
}

/// Left-clicking a good on the shelf buys it. True if it was one. In creative, sneaking takes the frame down.
pub fn bought(host: &mut dyn ServerHost, event: &AttackEntityEvent<'_>) -> bool {
    if event.kind != FRAME {
        return false;
    }
    let (Some(player), Some(frame)) = (host.players().acting_player(), host.entity(event.entity as u32)) else { return false };
    let Some(good) = frame.nbt(host).and_then(|n| good(&n)) else { return false };
    let creative = player.is_creative(host) == Some(true);
    if creative && player.entity().is_crouching(host) == Some(true) {
        return false;
    }
    let (id, price, count) = GOODS[good];
    let Some(level) = player.entity().level(host) else { return true };
    let sound = |host: &mut dyn ServerHost, name: &str, volume: f32, pitch: f32| level.play_sound(host, name, event.pos, SoundSource::Neutral, volume, pitch);
    let Some(item) = items::item(id) else { return true };
    if !creative {
        let purse: Vec<(u32, ItemStack)> = player.inventory_slots(host).unwrap_or_default().into_iter().filter(|(_, s)| s.item().id(host) == "minecraft:emerald").collect();
        let have: i32 = purse.iter().map(|(_, s)| s.count() as i32).sum();
        if have < price {
            let _ = player.action_bar(host, Text::literal(format!("Not enough emeralds: this costs {}, you have {have}", emeralds(price))));
            sound(host, "minecraft:entity.villager.no", 0.6, 1.2);
            return true;
        }
        let mut left = price;
        for (slot, stack) in purse {
            let take = left.min(stack.count() as i32);
            if take > 0 && player.set_inventory_slot(host, slot, stack.shrink(take as u32)).is_err() {
                return true; // nothing for nothing
            }
            left -= take;
        }
    }
    if let Some(stack) = ItemStack::new(item, count) {
        let _ = player.give_stack(host, stack);
    }
    sound(host, "minecraft:entity.experience_orb.pickup", 0.5, 1.4);
    let words = Text::literal(format!("Bought {count}× ")).append(Text::translate(key(id), Vec::new())).append(Text::literal(format!(" for {}", emeralds(price))));
    let _ = player.action_bar(host, words);
    true
}

/// Which good a frame shows, if it is a store's.
fn good(frame: &Compound) -> Option<usize> {
    let mut at = frame;
    for step in ["Item", "components", "minecraft:custom_data"] {
        let Some(Tag::Compound(inner)) = at.get(&step.into()) else { return None };
        at = inner;
    }
    match at.get(&"jolly_shop".into()) {
        Some(&Tag::Int(i)) if (0..GOODS.len() as i32).contains(&i) => Some(i as usize),
        _ => None,
    }
}

/// What a stack from a frame of the store is, its price, and how many you get.
pub fn on_offer(host: &dyn mod_api::ClientHost, shown: &ItemStack) -> Option<(String, i32, u32)> {
    let Some(Tag::Compound(data)) = shown.components()?.as_nbt().get(&"minecraft:custom_data".into()) else { return None };
    let Some(&Tag::Int(i)) = data.get(&"jolly_shop".into()) else { return None };
    let &(id, price, count) = GOODS.get(usize::try_from(i).ok()?)?;
    Some((host.hover_name(&ItemStack::new(items::item(id)?, 1)?), price, count))
}

/// The items the store sells.
pub fn goods() -> impl Iterator<Item = &'static str> {
    GOODS.iter().map(|g| g.0)
}
