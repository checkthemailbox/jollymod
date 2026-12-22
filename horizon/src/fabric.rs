//! Playing on a server that runs the Fabric version of this mod: its numbers and messages as this version's own, and
//! back. src/mixins/fabric_bridge.rs sits between the game and such a server and asks this for every packet that matters.
use crate::jabba::{self, State};
use crate::jabba::orders::{self, Answer};
use crate::phone::net::{Contact, Jabba, News, Order, Spot, Tpa};
use crate::phone::state::{pack, unpack};
use crate::sync::{ACT, Act, CAR, CarState, LOOK};
use crate::{animals, car, elytra, map_art, mechanic, net, phone, tv};
use mod_api::{Compound, ItemResource, ItemStack, PayloadCodec, VarInt, VarLong, decode_payload, encode_payload};
use std::collections::HashMap;

/// The messages this side takes. `car_shove` is missing on purpose: who does not take it cannot move a car themselves,
/// so the server does it for them (Car.java).
pub const TAKES: [&str; 13] = [
    "jabba_place_s2c", "jabba_builds_s2c", "phone_msg_s2c", "roster", "jabbas", "roadside", "jabba_bag_s2c", "jabba_cam_s2c", "phone_image_s2c", "hd_map",
    "tpa_prompt", "notify", "worker",
];
/// What the server may sync about players.
pub const ATTACHMENTS: [&str; 3] = ["jollymod:back_elytra", "jollymod:pockets", "jollymod:phone_out"];

/// The player's own slots start here in Jabba's menu on Fabric; this version has three hidden ones before them, as
/// Horizon wants whole rows.
pub const PACK_END: i16 = 33;
pub const HIDDEN: i16 = 3;

/// What the hook on joining a server leaves for the one on opening the connection: both know the game's own types, which
/// this crate does not.
pub static JOINING: std::sync::Mutex<Option<Box<dyn std::any::Any + Send>>> = std::sync::Mutex::new(None);

struct In<'a>(&'a [u8]);

impl<'a> In<'a> {
    fn take(&mut self, n: usize) -> Option<&'a [u8]> {
        self.0.split_off(..n)
    }
    fn varint(&mut self) -> Option<i32> {
        let mut v = 0u32;
        for shift in (0..35).step_by(7) {
            let b = self.take(1)?[0];
            v |= ((b & 0x7F) as u32) << shift;
            if b & 0x80 == 0 {
                return Some(v as i32);
            }
        }
        None
    }
    fn count(&mut self) -> Option<usize> {
        usize::try_from(self.varint()?).ok()
    }
    fn text(&mut self) -> Option<&'a str> {
        let n = self.count()?;
        std::str::from_utf8(self.take(n)?).ok()
    }
}

pub type Names = HashMap<String, i32>;

/// The server's ids by registry and name, as Fabric API sends them.
pub fn registries(data: &[u8]) -> Option<HashMap<String, Names>> {
    fn full(space: &str, path: &str) -> String {
        format!("{}:{path}", if space.is_empty() { "minecraft" } else { space })
    }
    let mut r = In(data);
    let mut all = HashMap::new();
    for _ in 0..r.count()? {
        let space = r.text()?;
        for _ in 0..r.count()? {
            let registry = full(space, r.text()?);
            r.take(1)?; // its attributes
            let (mut names, mut last) = (Names::new(), 0i32);
            for _ in 0..r.count()? {
                let space = r.text()?;
                for _ in 0..r.count()? {
                    let mut id = last.checked_add(r.varint()?)?.checked_sub(1)?;
                    for _ in 0..r.count()? {
                        id = id.checked_add(1)?;
                        names.insert(full(space, r.text()?), id);
                    }
                    last = id;
                }
            }
            all.insert(registry, names);
        }
    }
    Some(all)
}

pub type Run = (u16, u16, u16);

/// Pairs of ids as runs `(from, to, how many)`, in order.
pub fn runs(mut pairs: Vec<(i32, i32)>) -> Vec<Run> {
    pairs.sort_unstable();
    let mut out: Vec<Run> = Vec::new();
    for (from, to) in pairs {
        let (Ok(from), Ok(to)) = (u16::try_from(from), u16::try_from(to)) else { continue };
        match out.last_mut() {
            Some((f, t, n)) if *f + *n == from && *t + *n == to => *n += 1,
            _ => out.push((from, to, 1)),
        }
    }
    out
}

/// How many states a block that has `ours` here has there, and which of them each of theirs is.
fn inside(block: &str, ours: i32) -> (i32, fn(i32) -> i32) {
    match block {
        // no waterlogged ones, which is the last to count here, and "true" comes first
        "jollymod:christmas_lights" => (ours / 2, |i| i * 2 + 1),
        // it has the asphalt's five kinds of lines, unused
        "jollymod:grass_slope" => (ours * 5, |i| i / 5),
        // a stage less
        "jollymod:green_apple_plant" => (ours - 1, |i| i),
        _ => (ours, |i| i),
    }
}

/// Which block state of ours each of theirs is. Theirs are numbered block by block, in the order of the blocks' ids;
/// inside a block both games count alike, but for [`inside`]. Nothing if they have a block that we don't, as its states can't be counted.
pub fn states(theirs: &Names, ours: &[&str]) -> Option<Vec<(i32, i32)>> {
    let mut at: HashMap<&str, (i32, i32)> = HashMap::new();
    for (i, block) in ours.iter().enumerate() {
        at.entry(block).or_insert((i as i32, 0)).1 += 1;
    }
    let mut blocks: Vec<(&i32, &String)> = theirs.iter().map(|(name, id)| (id, name)).collect();
    blocks.sort_unstable();
    let (mut next, mut pairs) = (0, Vec::with_capacity(ours.len()));
    for (_, name) in blocks {
        let &(first, count) = at.get(name.as_str())?;
        let (count, which) = inside(name, count);
        pairs.extend((0..count).map(|i| (next + i, first + which(i))));
        next += count;
    }
    Some(pairs)
}

#[derive(Clone, Copy, PartialEq, Debug)]
pub enum Number {
    Byte(i8),
    Int(i32),
    Float(f32),
    Bool(bool),
}

/// Something synced to put on an entity: the attachment's name and value.
pub type Synced = (&'static str, Compound);

/// What to send.
pub enum Out {
    /// A message of the mod: its channel after `jollymod:`, and the data.
    Mod(&'static str, Vec<u8>),
    Command(&'static str),
    /// A click on the slot for wings, with what the cursor holds in creative mode.
    Back(Option<ItemStack>),
}

/// What has to be known of the world on the way.
#[derive(Default)]
pub struct Link {
    pub me: i32,
    pub creative: bool,
    kinds: HashMap<i32, String>,
    cars: HashMap<i32, CarState>,
    acts: HashMap<i32, i32>,
    jabbas: HashMap<i32, State>,
    /// The entity that was clicked last: whose menu opens next.
    pub clicked: i32,
    /// The number of Jabba's menu, while it is open, and whose it is.
    pub menu: Option<(i32, i32)>,
    riding: Option<i32>,
    /// Files that go out in pieces on this side and in one on the other.
    photo: Vec<u8>,
    plan: Vec<u8>,
    upload: (i32, i32),
}

#[derive(PayloadCodec, Clone, Copy)]
struct Id {
    high: i64,
    low: i64,
}

impl Id {
    fn read(hex: &str) -> Option<Id> {
        let v = u128::from_str_radix(hex, 16).ok()?;
        Some(Id { high: (v >> 64) as i64, low: v as i64 })
    }
    fn hex(self) -> String {
        format!("{:x}", (self.high as u64 as u128) << 64 | self.low as u64 as u128)
    }
}

/// A block's place in one number.
#[derive(PayloadCodec)]
struct At(i64);

impl At {
    fn new([x, y, z]: [VarInt; 3]) -> At {
        At((x.0 as i64 & 0x3FF_FFFF) << 38 | (z.0 as i64 & 0x3FF_FFFF) << 12 | (y.0 as i64 & 0xFFF))
    }
    fn split(&self) -> [VarInt; 3] {
        [self.0 >> 38, self.0 << 52 >> 52, self.0 << 26 >> 38].map(|v| VarInt(v as i32))
    }
}

mod wire {
    //! The Fabric version's messages (Net.java).
    use super::{At, Id};
    use mod_api::{PayloadCodec, VarInt, VarLong};

    #[derive(PayloadCodec)]
    pub struct Fetch { pub menu: VarInt, pub item: VarInt, pub count: VarInt }
    #[derive(PayloadCodec)]
    pub struct Build { pub menu: VarInt, pub name: String, pub file: Vec<u8> }
    #[derive(PayloadCodec)]
    pub struct Place { pub jabba: VarInt, pub corner: At, pub turn: VarInt }
    #[derive(PayloadCodec)]
    pub struct Destroy { pub menu: VarInt, pub build: Id }
    #[derive(PayloadCodec)]
    pub struct Tpa { pub action: VarInt, pub target: String }
    #[derive(PayloadCodec)]
    pub struct Text { pub to: String, pub text: String }
    #[derive(PayloadCodec)]
    pub struct Photo { pub to: String, pub jpeg: Vec<u8> }
    #[derive(PayloadCodec)]
    pub struct Remote { pub at: At, pub link: String }
    #[derive(PayloadCodec)]
    pub struct Upload { pub id: VarInt, pub part: VarInt, pub parts: VarInt, pub data: Vec<u8> }
    #[derive(PayloadCodec)]
    pub struct Gear { pub car: VarInt, pub gear: VarInt }
    #[derive(PayloadCodec)]
    pub struct Button { pub worker: VarInt, pub action: VarInt, pub car: String }

    #[derive(PayloadCodec)]
    pub struct PlaceAsk { pub jabba: VarInt, pub name: String, pub x: VarInt, pub y: VarInt, pub z: VarInt }
    #[derive(PayloadCodec)]
    pub struct Built { pub id: Id, pub name: String, pub at: At, pub here: bool, pub blocks: VarInt }
    #[derive(PayloadCodec)]
    pub struct Builds { pub menu: VarInt, pub builds: Vec<Built> }
    #[derive(PayloadCodec)]
    pub struct Message { pub from: String, pub to: String, pub text: String, pub time: VarLong }
    #[derive(PayloadCodec)]
    pub struct Player { pub id: Id, pub name: String, pub dim: String, pub ping: VarInt, pub hidden: bool }
    #[derive(PayloadCodec)]
    pub struct Roster { pub players: Vec<Player>, pub santa: VarInt, pub x: VarInt, pub z: VarInt }
    #[derive(PayloadCodec)]
    pub struct Jabba { pub id: Id, pub name: String, pub dim: String, pub x: VarInt, pub y: VarInt, pub z: VarInt, pub doing: String, pub goggles: bool }
    #[derive(PayloadCodec)]
    pub struct Roadside { pub gas: bool, pub gx: VarInt, pub gz: VarInt, pub garage: bool, pub mx: VarInt, pub mz: VarInt }
    #[derive(PayloadCodec)]
    pub struct Cam { pub entity: VarInt, pub problem: String }
    #[derive(PayloadCodec)]
    pub struct Image { pub from: String, pub to: String, pub jpeg: Vec<u8>, pub time: VarLong }
    #[derive(PayloadCodec)]
    pub struct Map { pub map: VarInt, pub png: Vec<u8> }
    #[derive(PayloadCodec)]
    pub struct Asked { pub from: String, pub here: bool }
    #[derive(PayloadCodec)]
    pub struct Notify { pub app: String, pub title: String, pub body: String }
    #[derive(PayloadCodec)]
    pub struct Car { pub id: String, pub kind: String, pub wear: f32, pub lost: VarInt, pub fuel: f32, pub place: String }
    #[derive(PayloadCodec)]
    pub struct Worker { pub worker: VarInt, pub role: VarInt, pub busy: String, pub cars: Vec<Car> }
}

const MOST: usize = 1 << 26;

fn message<T: PayloadCodec>(channel: &'static str, value: &T) -> Vec<Out> {
    encode_payload(value, MOST).map(|data| vec![Out::Mod(channel, data)]).unwrap_or_default()
}

fn read<T: PayloadCodec>(data: &[u8]) -> Option<T> {
    decode_payload(data).ok()
}

/// Puts a piece of a file to the rest; the whole file once it is complete.
fn whole(file: &mut Vec<u8>, piece: &[u8], size: i32) -> Option<Vec<u8>> {
    file.extend_from_slice(piece);
    (file.len() >= size.max(0) as usize).then(|| std::mem::take(file))
}

fn stacks(all: Vec<Option<ItemStack>>) -> Compound {
    let list = all.into_iter().map(|s| s.map(|s| (ItemResource::of(&s), s.count()))).collect();
    (mod_api::ITEM_STACKS.encode)(&list).unwrap_or_default()
}

fn value<T: 'static>(kind: &mod_api::AttachmentType<T>, value: &T) -> Option<Synced> {
    Some((kind.name, (kind.codec.as_ref()?.encode)(value).ok()?))
}

impl Link {
    pub fn kind(&self, id: i32) -> &str {
        self.kinds.get(&id).map_or("", String::as_str)
    }

    /// An entity of the mod came into view. What the server does not say is as it was at the start.
    pub fn spawned(&mut self, id: i32, kind: &str) -> Option<Synced> {
        self.gone(id);
        let kind = kind.strip_prefix("jollymod:")?;
        self.kinds.insert(id, kind.into());
        (kind == "car").then(|| {
            let c = CarState { kind: 0, ..CarState::NEW };
            self.cars.insert(id, c);
            value(&CAR, &c)
        })?
    }

    pub fn gone(&mut self, id: i32) {
        self.kinds.remove(&id);
        self.cars.remove(&id);
        self.acts.remove(&id);
        self.jabbas.remove(&id);
    }

    /// Whether the game may see this number of an entity: those of the mod's own classes mean something else to it.
    pub fn plain(&self, id: i32, index: u8, number: Option<Number>) -> bool {
        index <= match self.kind(id) {
            "car" | "santa_sleigh" | "nuke" => 7,
            "motorist" | "krampus" => 15,
            "duck" | "jabba_worker" => 17,
            "jabba" => 19,
            "" => u8::MAX,
            _ if index == 16 && matches!(number, Some(Number::Byte(_))) => 15,
            _ => u8::MAX,
        }
    }

    /// The numbers of an entity that changed.
    pub fn numbers(&mut self, id: i32, all: &[(u8, Number)]) -> Option<Synced> {
        use Number::*;
        let kind = self.kinds.get(&id)?.as_str();
        if let Some(c) = self.cars.get_mut(&id) {
            let was = *c;
            for &(index, n) in all {
                match (index, n) {
                    (11, Int(v)) => c.kind = v,
                    (12, Int(v)) => c.gear = v,
                    (13, Float(v)) => c.fuel = v,
                    (14, Float(v)) => c.wear = v,
                    (15, Int(v)) => c.lost = v,
                    (17, Bool(v)) => c.tumbling = v,
                    (18, Float(v)) => c.flip = v,
                    (19, Float(v)) => c.nose = v,
                    (20, Int(v)) => c.police = v,
                    _ => {}
                }
            }
            return (was != *c).then(|| value(&CAR, c))?;
        }
        for &(index, n) in all {
            match (kind, index, n) {
                ("motorist", 16, Int(v)) => return value(&LOOK, &v),
                ("duck", 18, Bool(v)) => return value(&animals::HAS_CARD, &v),
                ("jabba", 18, Byte(flags)) => {
                    let s = self.jabbas.entry(id).or_default();
                    s.sits = flags & 1 != 0;
                    return value(&jabba::STATE, s);
                }
                ("krampus", 16, Int(v)) => return self.act(id, v),
                (_, 16, Byte(v)) => return self.act(id, v as i32),
                _ => {}
            }
        }
        None
    }

    fn act(&mut self, id: i32, what: i32) -> Option<Synced> {
        let count = self.acts.entry(id).or_default();
        *count += (what != 0) as i32;
        (what != 0).then(|| value(&ACT, &Act { what, count: *count }))?
    }

    /// Jabba's menu keeps what he does in numbers of its own.
    pub fn menu_number(&mut self, menu: i32, index: i16, v: i16) -> Option<(i32, Synced)> {
        let (_, jabba) = self.menu.filter(|m| m.0 == menu)?;
        let s = self.jabbas.entry(jabba).or_default();
        let v = v as i32;
        match index {
            0 => s.kind = v,
            1 => s.phase = v,
            2 => s.away = v,
            3..=5 => {
                let shift = (index - 3) * 15;
                s.picked = (s.picked as i64 & !(0x7FFF << shift) | (v as i64 & 0x7FFF) << shift) as i32;
            }
            6 => s.end = v != 0,
            _ => return None,
        }
        Some((jabba, value(&jabba::STATE, s)?))
    }

    pub fn sits_in(&mut self, vehicle: i32, riders: &[i32]) {
        if riders.contains(&self.me) {
            self.riding = Some(vehicle);
        } else if self.riding == Some(vehicle) {
            self.riding = None;
        }
    }

    /// What of a player the server synced: `items` reads so many stacks.
    pub fn attached(name: &str, set: bool, data: &[u8], items: &dyn Fn(&[u8], usize) -> Option<Vec<Option<ItemStack>>>) -> Option<Synced> {
        match name {
            "jollymod:back_elytra" => Some((elytra::BACK.name, stacks(if set { items(data, 1)? } else { Vec::new() }))),
            "jollymod:pockets" => Some((phone::server::POCKETS.name, stacks(if set { items(data, 2)? } else { Vec::new() }))),
            "jollymod:phone_out" => value(&phone::server::OUT, &(set && data.first() == Some(&1))),
            _ => None,
        }
    }

    /// What a Jabba wears and holds, for `jabba_pack`: by the numbers of the game's equipment slots.
    pub fn worn(slots: Vec<(u8, Option<ItemStack>)>, had: &mut [Option<ItemStack>; 6]) -> Synced {
        for (slot, stack) in slots {
            let place = match slot {
                0 => jabba::WEAPON,
                1 => jabba::TOOL,
                2..=5 => 5 - slot as usize, // boots to helmet; his gear starts with the helmet
                _ => continue,
            };
            had[place] = stack;
        }
        (jabba::PACK.name, stacks(had.to_vec()))
    }

    /// A message of the server as this version's. The channel is without `jollymod:`.
    pub fn from_server(&mut self, channel: &str, data: &[u8], items: &dyn Fn(&[u8], usize) -> Option<Vec<Option<ItemStack>>>) -> Option<Vec<Out>> {
        let news = |n: News| message("phone_news", &n);
        Some(match channel {
            "phone_msg_s2c" => {
                let m: wire::Message = read(data)?;
                news(News::Text { from: m.from, to: m.to, text: m.text, time: m.time })
            }
            "phone_image_s2c" => {
                let m: wire::Image = read(data)?;
                news(News::Photo { from: m.from, to: m.to, jpeg: m.jpeg, time: m.time })
            }
            "roster" => {
                let r: wire::Roster = read(data)?;
                let players = r.players.into_iter().map(|p| Contact { name: p.name, dim: p.dim, ping: p.ping }).collect();
                news(News::Roster { players, santa: r.santa, x: r.x, z: r.z })
            }
            "jabbas" => {
                let all: Vec<wire::Jabba> = read(data)?;
                news(News::Jabbas(all.into_iter().map(|j| Jabba { id: j.id.hex(), name: j.name, dim: j.dim, x: j.x, y: j.y, z: j.z, doing: j.doing, goggles: j.goggles }).collect()))
            }
            "roadside" => {
                let r: wire::Roadside = read(data)?;
                news(News::Roadside { gas: r.gas.then_some(Spot { x: r.gx, z: r.gz }), garage: r.garage.then_some(Spot { x: r.mx, z: r.mz }) })
            }
            "jabba_bag_s2c" => {
                let mut r = In(data);
                let id = u128::from_be_bytes(r.take(16)?.try_into().ok()?);
                let problem = r.text()?.into();
                let [health, most] = [r.take(4)?, r.take(4)?].map(|b| VarInt((f32::from_be_bytes([b[0], b[1], b[2], b[3]]) * 10.0) as i32));
                let count = r.count()?;
                news(News::Bag { jabba: format!("{id:x}"), problem, health, most, items: pack(items(r.0, count)?) })
            }
            "jabba_cam_s2c" => {
                let c: wire::Cam = read(data)?;
                news(if c.entity.0 < 0 { News::Blind { problem: c.problem } } else { News::Through { entity: c.entity } })
            }
            "tpa_prompt" => {
                let a: wire::Asked = read(data)?;
                news(News::Asked { from: a.from, here: a.here })
            }
            "notify" => {
                let n: wire::Notify = read(data)?;
                news(News::Notify { app: n.app, title: n.title, body: n.body })
            }
            "jabba_place_s2c" => {
                let p: wire::PlaceAsk = read(data)?;
                message("jabba_answer", &Answer::Place(orders::Place { jabba: p.jabba, name: p.name, x: p.x, y: p.y, z: p.z }))
            }
            "jabba_builds_s2c" => {
                let b: wire::Builds = read(data)?;
                let all = b.builds.into_iter().map(|b| {
                    let [x, y, z] = b.at.split();
                    orders::Entry { id: b.id.hex(), name: b.name, x, y, z, here: b.here, blocks: b.blocks }
                });
                message("jabba_answer", &Answer::Builds(all.collect()))
            }
            "hd_map" => {
                let m: wire::Map = read(data)?;
                let size = VarInt(m.png.len() as i32);
                m.png.chunks(map_art::PIECE).flat_map(|p| message("map_sharp", &map_art::Sharp { map: m.map, size, data: p.to_vec() })).collect()
            }
            "worker" => {
                let w: wire::Worker = read(data)?;
                if w.role.0 == 0 {
                    message("station", &mechanic::Station { worker: w.worker, busy: w.busy })
                } else {
                    let kind = |id: &str| VarInt(car::KINDS.iter().position(|k| k.id == id).unwrap_or(0) as i32);
                    // the ids keep their dashes: they go back as they came
                    let cars = w.cars.into_iter().map(|c| mechanic::Entry { kind: kind(&c.kind), id: c.id, wear: c.wear, lost: c.lost, place: c.place });
                    message("garage", &mechanic::Garage { worker: w.worker, busy: w.busy, cars: cars.take(mechanic::MOST).collect() })
                }
            }
            _ => Vec::new(),
        })
    }

    /// A message of this version as the server's. `item` gives the server's number of an item.
    pub fn to_server(&mut self, channel: &str, data: &[u8], item: &dyn Fn(&str) -> Option<i32>) -> Option<Vec<Out>> {
        let menu = VarInt(self.menu.map_or(-1, |m| m.0));
        Some(match channel {
            "shift" => {
                let by = read::<net::Shift>(data)?.by.0.signum();
                let car = self.riding?;
                let c = self.cars.get_mut(&car)?;
                c.gear = (c.gear + by).clamp(-1, 5); // the server's answer may lag behind a quick run through the gears
                message("car_gear", &wire::Gear { car: VarInt(car), gear: VarInt(c.gear) })
            }
            "phone_order" => match read::<Order>(data)? {
                Order::Text { to, text } => message("phone_msg_c2s", &wire::Text { to, text }),
                Order::Photo { to, size, piece } => match whole(&mut self.photo, &piece, size.0) {
                    Some(jpeg) => message("phone_image_c2s", &wire::Photo { to, jpeg }),
                    None => Vec::new(),
                },
                Order::Out(out) => message("phone_state", &out),
                Order::Pocket(which) => message("pocket_swap", &which),
                Order::Tpa { what, who } => {
                    let action = match what {
                        Tpa::To => 0,
                        Tpa::Here => 1,
                        Tpa::Accept => 2,
                        Tpa::Deny => 3,
                        Tpa::Cancel => 4,
                    };
                    message("tpa", &wire::Tpa { action: VarInt(action), target: who })
                }
                Order::Bring => vec![Out::Mod("jabba_summon_c2s", Vec::new())],
                Order::Whistle => vec![Out::Command("jabba")],
                Order::Bag { jabba } => message("jabba_bag_c2s", &Id::read(&jabba)?),
                Order::Look { jabba } => message("jabba_cam_c2s", &Id::read(&jabba)),
                Order::Back(stack) => vec![Out::Back(unpack(&stack).and_then(|s| s.into_iter().next()?))],
            },
            "jabba_order" => match read::<orders::Order>(data)? {
                orders::Order::Fetch { item: name, count } => message("jabba_fetch_c2s", &wire::Fetch { menu, item: VarInt(item(&name)?), count }),
                orders::Order::Piece { name, size, bytes } => match whole(&mut self.plan, &bytes, size.0) {
                    Some(file) => message("jabba_build_c2s", &wire::Build { menu, name, file }),
                    None => Vec::new(),
                },
                orders::Order::Destroy { build } => message("jabba_destroy_c2s", &wire::Destroy { menu, build: Id::read(&build)? }),
                orders::Order::Place { jabba, x, y, z, turn } => message("jabba_place_c2s", &wire::Place { jabba, corner: At::new([x, y, z]), turn }),
            },
            "repair" => {
                let r: mechanic::Repair = read(data)?;
                message("worker_action", &wire::Button { worker: r.worker, action: VarInt(2), car: r.car })
            }
            "station_pick" => {
                let p: mechanic::Pick = read(data)?;
                message("worker_action", &wire::Button { worker: p.worker, action: VarInt(p.shop as i32), car: String::new() })
            }
            "tv_remote" => {
                let r: tv::Remote = read(data)?;
                message("tv_remote", &wire::Remote { at: At::new([r.x, r.y, r.z]), link: r.link })
            }
            "map_ask" => vec![Out::Mod("hd_map_request", data.to_vec())],
            "map_part" => {
                let p: map_art::Part = read(data)?;
                if self.upload.0 != p.upload.0 {
                    self.upload = (p.upload.0, 0);
                    self.plan.clear();
                }
                // the server takes few and big parts
                self.plan.extend_from_slice(&p.data);
                let sent = self.upload.1 as usize * UPLOAD_PART;
                let last = sent + self.plan.len() >= p.size.0.max(0) as usize;
                let mut out = Vec::new();
                while self.plan.len() >= UPLOAD_PART || last && !self.plan.is_empty() {
                    let part = self.plan.drain(..self.plan.len().min(UPLOAD_PART)).collect();
                    let parts = VarInt((p.size.0.max(0) as usize).div_ceil(UPLOAD_PART) as i32);
                    out.extend(message("map_upload", &wire::Upload { id: p.upload, part: VarInt(self.upload.1), parts, data: part }));
                    self.upload.1 += 1;
                }
                out
            }
            _ => Vec::new(),
        })
    }
}

const UPLOAD_PART: usize = 1 << 20;

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_registry_list_is_read_and_becomes_runs() {
        // one namespace group, one registry "block": minecraft air=0, stone=1; jollymod b=3, a=4
        let mut d = vec![1, 0, 1, 5];
        d.extend(b"block\x00\x02\x00\x01\x00\x02\x03air\x05stone\x08jollymod\x01\x02\x02\x01b\x01a");
        let all = registries(&d).unwrap();
        let theirs = &all["minecraft:block"];
        assert_eq!([theirs["minecraft:air"], theirs["minecraft:stone"], theirs["jollymod:b"], theirs["jollymod:a"]], [0, 1, 3, 4]);
        assert!(registries(&d[..d.len() - 1]).is_none());
        // two states of a, one of b: theirs are air, stone, b, a, a
        let ours = ["minecraft:air", "minecraft:stone", "jollymod:a", "jollymod:a", "jollymod:b"];
        assert_eq!(runs(states(theirs, &ours).unwrap()), [(0, 0, 2), (2, 4, 1), (3, 2, 2)]);
        assert!(states(theirs, &ours[..2]).is_none());
        let lights = Names::from([("jollymod:christmas_lights".to_owned(), 0), ("jollymod:grass_slope".to_owned(), 1)]);
        let ours: Vec<&str> = [["jollymod:christmas_lights"; 48].as_slice(), &["jollymod:grass_slope"; 8]].concat();
        let pairs = states(&lights, &ours).unwrap();
        assert_eq!((pairs.len(), pairs[1], pairs[24 + 39]), (64, (1, 3), (63, 55)));
    }

    #[test]
    fn numbers_of_the_mods_entities_become_their_looks() {
        let mut l = Link { me: 7, ..Link::default() };
        assert_eq!(l.spawned(1, "jollymod:car").unwrap().0, "car");
        assert!(l.spawned(2, "minecraft:cow").is_none() && l.plain(2, 20, None) && !l.plain(1, 8, None));
        assert!(l.numbers(1, &[(11, Number::Int(3)), (14, Number::Float(0.5))]).is_some());
        assert!(l.numbers(1, &[(11, Number::Int(3))]).is_none(), "nothing changed");
        assert_eq!((l.cars[&1].kind, l.cars[&1].wear), (3, 0.5));
        l.spawned(3, "jollymod:ash_knight");
        assert!(!l.plain(3, 16, Some(Number::Byte(2))) && l.plain(3, 16, Some(Number::Bool(true))));
        assert_eq!(l.numbers(3, &[(16, Number::Byte(2))]).unwrap().0, "act");
        // the gears need a car to sit in
        let shift = encode_payload(&net::Shift { by: VarInt(1) }, 99).unwrap();
        assert!(l.to_server("shift", &shift, &|_| None).is_none());
        l.sits_in(1, &[7]);
        let out = l.to_server("shift", &shift, &|_| None).unwrap();
        assert!(matches!(&out[..], [Out::Mod("car_gear", d)] if d == &[1, 2]));
        // his menu
        l.spawned(4, "jollymod:jabba");
        l.menu = Some((5, 4));
        l.menu_number(5, 3, 0x7FFF);
        l.menu_number(5, 4, 1);
        assert_eq!(l.jabbas[&4].picked, 0xFFFF);
    }

    #[test]
    fn messages_go_both_ways() {
        let mut l = Link::default();
        for at in [[1, -60, 3], [-30_000_000, 319, 29_999_999]] {
            assert_eq!(At::new(at.map(VarInt)).split(), at.map(VarInt));
        }
        let id = Id::read("123456789abcdef0fedcba9876543210").unwrap();
        assert_eq!(id.hex(), "123456789abcdef0fedcba9876543210");
        let data = encode_payload(&vec![wire::Jabba { id, name: "J".into(), dim: "d".into(), x: VarInt(1), y: VarInt(2), z: VarInt(3), doing: "".into(), goggles: true }], 999).unwrap();
        let out = l.from_server("jabbas", &data, &|_, _| None).unwrap();
        let [Out::Mod("phone_news", d)] = &out[..] else { panic!() };
        assert!(matches!(read::<News>(d), Some(News::Jabbas(j)) if j[0].id == id.hex() && j[0].goggles));
        // a picture of 2.5 MiB in small pieces becomes three parts
        let size = 5 << 19;
        let mut parts = Vec::new();
        for piece in vec![9u8; size].chunks(map_art::PIECE) {
            let p = encode_payload(&map_art::Part { upload: VarInt(4), size: VarInt(size as i32), data: piece.to_vec() }, MOST).unwrap();
            parts.extend(l.to_server("map_part", &p, &|_| None).unwrap());
        }
        let parts: Vec<wire::Upload> = parts.iter().map(|p| if let Out::Mod(_, d) = p { read(d).unwrap() } else { panic!() }).collect();
        assert_eq!(parts.iter().map(|p| (p.part.0, p.parts.0, p.data.len())).collect::<Vec<_>>(), [(0, 3, 1 << 20), (1, 3, 1 << 20), (2, 3, 1 << 19)]);
    }
}
