//! Whose car is whose, and where each was last, so that the mechanic can list a player's cars and fetch one from anywhere,
//! also from land nobody has loaded (CarRecords and WorkerScreen of the Fabric version). When he fetches a car its copy
//! number goes up: an older copy that is out there, or that loads later, sees it is out of date and goes.
use crate::car::{KINDS, PARTS};
use crate::jabba::files;
use crate::keys::dice;
use crate::sync::CarState;
use crate::ui::{self, Page, inside};
use mod_api::{
    AttachmentCodec, AttachmentError, AttachmentType, ClientHost, Compound, DrawContext, EntityRef, Holder, PayloadCodec, PayloadId, PlayerRef, Registrar, ServerHost, Tag, ToClient, ToServer, VarInt,
};
use std::collections::HashMap;
use std::sync::{Mutex, OnceLock};

/// Whose a car is (0: nobody's), which car it is, and which copy of it.
#[derive(Clone, Copy, Default, PartialEq, Debug)]
pub struct Deed {
    pub owner: u128,
    pub id: u128,
    pub copy: i32,
}

fn long(v: u128) -> Tag {
    Tag::IntArray((0..4).map(|i| (v >> (96 - i * 32)) as u32 as i32).collect())
}

fn number(c: &Compound, key: &str) -> Option<u128> {
    match c.get(&key.into()) {
        Some(Tag::IntArray(v)) if v.len() == 4 => Some(v.iter().fold(0, |all, &i| all << 32 | i as u32 as u128)),
        _ => None,
    }
}

fn int(c: &Compound, key: &str) -> Option<i32> {
    match c.get(&key.into()) {
        Some(&Tag::Int(v)) => Some(v),
        _ => None,
    }
}

impl Deed {
    pub fn new(owner: u128) -> Deed {
        let part = || (dice() * u32::MAX as f64) as u32 as u128;
        Deed { owner, id: part() << 96 | part() << 64 | part() << 32 | part(), copy: 0 }
    }

    pub fn write(&self) -> Compound {
        [("owner".into(), long(self.owner)), ("id".into(), long(self.id)), ("copy".into(), Tag::Int(self.copy))].into()
    }

    pub fn read(c: &Compound) -> Option<Deed> {
        Some(Deed { owner: number(c, "owner")?, id: number(c, "id")?, copy: int(c, "copy")? })
    }
}

static DEED: AttachmentType<Deed> = AttachmentType {
    namespace: "jollymod",
    name: "car_deed",
    default: Deed::default,
    codec: Some(AttachmentCodec { encode: |d| Ok(d.write()), decode: |c| Deed::read(c).ok_or(AttachmentError::Decode) }),
    copy_on_death: false,
    sync: false,
};

pub fn deed(host: &mut dyn ServerHost, car: EntityRef) -> Option<Deed> {
    DEED.get_existing(host, Holder::Entity(car.id())).ok().flatten().filter(|d| d.owner != 0)
}

pub fn sign(host: &mut dyn ServerHost, car: EntityRef, deed: Deed) {
    let _ = DEED.set(host, Holder::Entity(car.id()), deed);
}

/// How a car was when it was last heard of.
#[derive(Clone, PartialEq, Debug)]
pub struct Record {
    pub owner: u128,
    pub copy: i32,
    pub kind: i32,
    pub fuel: f32,
    pub wear: f32,
    pub lost: i32,
    pub dimension: String,
    pub at: [i32; 3],
}

impl Record {
    fn write(&self, id: u128) -> Tag {
        let mut c = Deed { owner: self.owner, id, copy: self.copy }.write();
        // by name: the list of cars may grow
        c.insert("kind".into(), Tag::String(KINDS[self.kind as usize % KINDS.len()].id.into()));
        c.insert("fuel".into(), Tag::Float(self.fuel.to_bits()));
        c.insert("wear".into(), Tag::Float(self.wear.to_bits()));
        c.insert("lost".into(), Tag::Int(self.lost));
        c.insert("dimension".into(), Tag::String(self.dimension.as_str().into()));
        c.insert("at".into(), Tag::IntArray(self.at.to_vec()));
        Tag::Compound(c)
    }

    fn read(tag: &Tag) -> Option<(u128, Record)> {
        let Tag::Compound(c) = tag else { return None };
        let text = |key: &str| match c.get(&key.into()) {
            Some(Tag::String(s)) => Some(s.to_string_lossy().to_string()),
            _ => None,
        };
        let part = |key: &str| match c.get(&key.into()) {
            Some(&Tag::Float(v)) if f32::from_bits(v).is_finite() => Some(f32::from_bits(v).clamp(0.0, 1.0)),
            _ => None,
        };
        let Some(Tag::IntArray(at)) = c.get(&"at".into()) else { return None };
        let deed = Deed::read(c)?;
        let kind = crate::car::Kind::by_id(&text("kind")?)?;
        Some((
            deed.id,
            Record { owner: deed.owner, copy: deed.copy, kind, fuel: part("fuel")?, wear: part("wear")?, lost: int(c, "lost")?, dimension: text("dimension")?, at: at.as_slice().try_into().ok()? },
        ))
    }
}

#[derive(Default)]
struct Book {
    cars: HashMap<u128, Record>,
    /// Changed since it was written.
    changed: bool,
}

/// The records of the open world, once they have been read.
static BOOK: Mutex<Option<Book>> = Mutex::new(None);
const FILE: &str = "cars.nbt";

fn book<T>(host: &dyn ServerHost, f: impl FnOnce(&mut Book) -> T) -> T {
    let mut book = BOOK.lock().unwrap();
    let book = book.get_or_insert_with(|| {
        let file = files::read(host, FILE).unwrap_or_default();
        let cars = match Tag::from_network_bytes(&file, Some(16 << 20)) {
            Ok((tag, _)) => match tag.get("cars") {
                Some(Tag::List(all)) => all.iter().filter_map(Record::read).collect(),
                _ => HashMap::new(),
            },
            Err(_) => HashMap::new(),
        };
        Book { cars, changed: false }
    });
    f(book)
}

/// Writes the records down, if there is something new.
pub fn save(host: &dyn ServerHost) {
    let mut book = BOOK.lock().unwrap();
    let Some(book) = book.as_mut().filter(|b| b.changed) else { return };
    let all = book.cars.iter().map(|(&id, r)| r.write(id)).collect();
    if let Ok(bytes) = Tag::compound([("cars", Tag::List(all))]).to_network_bytes() {
        book.changed = files::write(host, FILE, &bytes).is_none();
    }
}

pub fn stopped() {
    *BOOK.lock().unwrap() = None;
}

/// A car's latest state.
pub fn update(host: &mut dyn ServerHost, car: EntityRef, c: &CarState) {
    let Some(deed) = deed(host, car) else { return };
    let (Some(level), Some(at)) = (car.level(host), car.position(host)) else { return };
    let dimension = level.dimension().id(host).unwrap_or_default().to_string();
    let new = Record { owner: deed.owner, copy: deed.copy, kind: c.kind, fuel: c.fuel, wear: c.wear, lost: c.lost, dimension, at: at.map(|v| v.floor() as i32) };
    book(host, |b| {
        // an old copy has nothing to tell
        if b.cars.get(&deed.id).is_none_or(|old| old.copy == deed.copy && *old != new) {
            b.cars.insert(deed.id, new);
            b.changed = true;
        }
    });
}

/// False for an old copy of a car the mechanic has fetched since.
pub fn current(host: &dyn ServerHost, deed: &Deed) -> bool {
    book(host, |b| b.cars.get(&deed.id).is_none_or(|r| r.copy == deed.copy))
}

pub fn forget(host: &dyn ServerHost, id: u128) {
    book(host, |b| b.changed |= b.cars.remove(&id).is_some());
}

pub fn get(host: &dyn ServerHost, id: u128) -> Option<Record> {
    book(host, |b| b.cars.get(&id).cloned())
}

/// Takes a car away from where it is, to be put somewhere else: the number its new copy gets.
pub fn fetch(host: &dyn ServerHost, id: u128) -> Option<i32> {
    book(host, |b| {
        let r = b.cars.get_mut(&id)?;
        r.copy += 1;
        b.changed = true;
        Some(r.copy)
    })
}

#[derive(PayloadCodec, Clone)]
pub struct Entry {
    pub id: String,
    pub kind: VarInt,
    pub wear: f32,
    pub lost: VarInt,
    pub place: String,
}

/// The mechanic's list of a player's cars, and what he is busy with.
#[derive(PayloadCodec, Clone)]
pub struct Garage {
    pub worker: VarInt,
    pub busy: String,
    pub cars: Vec<Entry>,
}

#[derive(PayloadCodec)]
pub struct Repair {
    pub worker: VarInt,
    pub car: String,
}

/// What the attendant of a server with the Fabric version asks; this version's own fills up a car that needs it, and
/// else opens his shop.
#[derive(PayloadCodec, Clone)]
pub struct Station {
    pub worker: VarInt,
    pub busy: String,
}

#[derive(PayloadCodec)]
pub struct Pick {
    pub worker: VarInt,
    pub shop: bool,
}

static STATION: OnceLock<ToClient<Station>> = OnceLock::new();
static PICK: OnceLock<ToServer<Pick>> = OnceLock::new();

static GARAGE: OnceLock<ToClient<Garage>> = OnceLock::new();
static REPAIR: OnceLock<ToServer<Repair>> = OnceLock::new();
/// The most cars he shows.
pub const MOST: usize = 7;

pub fn register(r: &mut dyn Registrar) {
    let mut payloads = r.payload_handlers();
    let mut view = payloads.registrar("1").optional();
    let garage = view.play_to_client_typed::<Garage>(PayloadId("jollymod:garage".into()), |value, _| {
        ui::open(Box::new(List { garage: value, rows: Vec::new(), picked: None }), false);
        Ok(())
    });
    let repair = view.play_to_server_typed::<Repair>(PayloadId("jollymod:repair".into()), |value, cx| {
        let player = cx.player().map_err(|e| format!("{e:?}"))?;
        if let Ok(car) = u128::from_str_radix(&value.car, 16) {
            crate::roadside::repair(player.uuid(), value.worker.0 as u32, car);
        }
        Ok(())
    });
    let station = view.play_to_client_typed::<Station>(PayloadId("jollymod:station".into()), |value, _| {
        ui::open(Box::new(Counter { station: value, rows: [[0.0; 4]; 2], picked: None }), false);
        Ok(())
    });
    let pick = view.play_to_server_typed::<Pick>(PayloadId("jollymod:station_pick".into()), |_, _| Ok(()));
    let _ = (GARAGE.set(garage), REPAIR.set(repair), STATION.set(station), PICK.set(pick));
}

/// Shows a player their cars.
pub fn show(host: &mut dyn ServerHost, player: PlayerRef, worker: EntityRef, busy: String) {
    let me = player.uuid();
    let mut mine: Vec<(u128, Record)> = book(host, |b| b.cars.iter().filter(|c| c.1.owner == me).map(|(id, r)| (*id, r.clone())).collect());
    mine.sort_by_key(|(id, r)| (r.kind, *id));
    mine.truncate(MOST);
    let here = worker.level(host).and_then(|l| l.dimension().id(host)).unwrap_or_default().to_string();
    let at = worker.position(host).unwrap_or_default();
    let cars = mine.into_iter().map(|(id, r)| {
        let away = (0..3).map(|k| (r.at[k] as f64 + 0.5 - at[k]).powi(2)).sum::<f64>().sqrt();
        let place = if r.dimension == here { format!("{away:.0} blocks away") } else { "in another dimension".into() };
        Entry { id: format!("{id:x}"), kind: VarInt(r.kind), wear: r.wear, lost: VarInt(r.lost), place }
    });
    let garage = Garage { worker: VarInt(worker.id() as i32), busy, cars: cars.collect() };
    if let Some(to) = GARAGE.get() {
        let _ = to.send(host, player, &garage);
    }
}

struct List {
    garage: Garage,
    /// Where the cars that can be picked are on the screen.
    rows: Vec<([f32; 4], usize)>,
    picked: Option<usize>,
}

fn label(e: &Entry) -> String {
    let off = (e.lost.0 & ((1 << PARTS) - 1)).count_ones();
    let bent = (e.lost.0 >> PARTS & ((1 << PARTS) - 1)).count_ones();
    let mut text = format!("{}: {:.0}% damage", KINDS[e.kind.0.max(0) as usize % KINDS.len()].label, e.wear * 100.0);
    if off > 0 {
        text += &format!(", {off} part{} off", if off == 1 { "" } else { "s" });
    }
    if bent > 0 {
        text += &format!(", {bent} bent");
    }
    text
}

impl Page for List {
    fn draw(&mut self, _host: &dyn ClientHost, g: &mut dyn DrawContext, mouse: [f32; 2]) {
        const W: f32 = 300.0;
        const ROW: f32 = 24.0;
        const YELLOW: u32 = 0xFFF2_C230;
        let [wide, high] = g.size();
        let rows = self.garage.cars.len().max(1) as f32 * ROW;
        let (x, top) = ((wide / 2.0 - W / 2.0).floor(), (high / 2.0 - (50.0 + rows) / 2.0).floor());
        g.fill([0.0, 0.0, wide, high], 0x8000_0000);
        g.fill([x, top, W, 54.0 + rows], 0xF014_1418);
        g.fill([x, top, W, 3.0], YELLOW);
        let middle = |g: &mut dyn DrawContext, text: &str, y: f32, colour: u32| g.text(text, [(wide / 2.0 - g.text_width(text) / 2.0).floor(), y], colour, true);
        middle(g, crate::roadside::MECHANIC, top + 9.0, YELLOW);
        let line = match self.garage.busy.as_str() {
            "" if self.garage.cars.is_empty() => "You don't have any cars yet. Drive one and it's yours!",
            "" => "Which car should I fix? (free, about 20 s)",
            busy => busy,
        };
        middle(g, line, top + 24.0, 0xFFD0_D0D8);
        self.rows.clear();
        for (i, e) in self.garage.cars.iter().enumerate() {
            let y = top + 44.0 + i as f32 * ROW;
            let fine = e.wear <= 0.0 && e.lost.0 == 0;
            let can = !fine && self.garage.busy.is_empty();
            let place = [x + 8.0, y, W - 16.0, 20.0];
            if can {
                self.rows.push((place, i));
            }
            g.fill(place, if can && inside(mouse, place) { 0xFF5A_5A66 } else if can { 0xFF3A_3A44 } else { 0xFF22_2228 });
            let text = label(e) + if fine { " ✔" } else { "" };
            middle(g, &text, y + 6.0, if can { 0xFFFF_FFFF } else { 0xFF8E_8E93 });
            g.text(&e.place, [x + W + 6.0, y + 6.0], 0xFF8E_8E93, true);
        }
    }

    fn press(&mut self, _host: &dyn ClientHost, at: [f32; 2], _button: i32, _modifiers: u32) {
        self.picked = self.rows.iter().find(|r| inside(at, r.0)).map(|r| r.1);
    }

    fn tick(&mut self, host: &mut dyn ClientHost) -> bool {
        let Some(e) = self.picked.and_then(|i| self.garage.cars.get(i)) else { return true };
        if let Some(to) = REPAIR.get() {
            let _ = to.send(host, &Repair { worker: self.garage.worker, car: e.id.clone() });
        }
        false
    }
}

struct Counter {
    station: Station,
    rows: [[f32; 4]; 2],
    picked: Option<usize>,
}

impl Page for Counter {
    fn draw(&mut self, _host: &dyn ClientHost, g: &mut dyn DrawContext, mouse: [f32; 2]) {
        const W: f32 = 240.0;
        const GREEN: u32 = 0xFF3F_BF5F;
        let [wide, high] = g.size();
        let (x, top) = ((wide / 2.0 - W / 2.0).floor(), (high / 2.0 - 48.0).floor());
        g.fill([0.0, 0.0, wide, high], 0x8000_0000);
        g.fill([x, top, W, 96.0], 0xF014_1418);
        g.fill([x, top, W, 3.0], GREEN);
        let middle = |g: &mut dyn DrawContext, text: &str, y: f32, colour: u32| g.text(text, [(wide / 2.0 - g.text_width(text) / 2.0).floor(), y], colour, true);
        middle(g, "Jolly Gas", top + 9.0, GREEN);
        middle(g, if self.station.busy.is_empty() { "What can I do for you?" } else { &self.station.busy }, top + 24.0, 0xFFD0_D0D8);
        for (i, text) in ["Fill up my car (free)", "Shop: candy, drinks & coal"].into_iter().enumerate() {
            let place = [x + 20.0, top + 42.0 + i as f32 * 24.0, W - 40.0, 20.0];
            self.rows[i] = place;
            g.fill(place, if inside(mouse, place) { 0xFF5A_5A66 } else { 0xFF3A_3A44 });
            middle(g, text, place[1] + 6.0, 0xFFFF_FFFF);
        }
    }

    fn press(&mut self, _host: &dyn ClientHost, at: [f32; 2], _button: i32, _modifiers: u32) {
        self.picked = self.rows.iter().position(|r| inside(at, *r));
    }

    fn tick(&mut self, host: &mut dyn ClientHost) -> bool {
        let Some(i) = self.picked else { return true };
        if let Some(to) = PICK.get() {
            let _ = to.send(host, &Pick { worker: self.station.worker, shop: i == 1 });
        }
        false
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_record_survives_being_written_down() {
        let r = Record { owner: u128::MAX - 5, copy: 3, kind: 2, fuel: 0.5, wear: 0.25, lost: 1 << 10 | 1 << 15, dimension: "minecraft:the_nether".into(), at: [-5, 70, 900] };
        let id = 1 << 100 | 7;
        assert_eq!(Record::read(&r.write(id)), Some((id, r)));
    }

    #[test]
    fn the_label_counts_the_parts() {
        let e = Entry { id: String::new(), kind: VarInt(3), wear: 0.4, lost: VarInt(1 | 1 << (PARTS + 2) | 1 << (PARTS + 3)), place: String::new() };
        assert_eq!(label(&e), "Mustang: 40% damage, 1 part off, 2 bent");
    }
}
