//! What Jabba's screens tell the server, and what it answers.
use super::job::Built;
use super::plan::MAX_FILE;
use super::{Ask, menu};
use mod_api::{ClientHost, PayloadCodec, PayloadId, PlayerRef, Registrar, ServerHost, ToClient, ToServer, VarInt};
use std::collections::HashMap;
use std::sync::{Mutex, OnceLock};

/// A schematic goes in pieces: the game takes no big messages from a client.
const PIECE: usize = 30_000;

#[derive(PayloadCodec)]
pub enum Order {
    Fetch { item: String, count: VarInt },
    Piece { name: String, size: VarInt, bytes: Vec<u8> },
    Destroy { build: String },
    Place { jabba: VarInt, x: VarInt, y: VarInt, z: VarInt, turn: VarInt },
}

#[derive(PayloadCodec, Clone, PartialEq)]
pub struct Entry {
    pub id: String,
    pub name: String,
    pub x: VarInt,
    pub y: VarInt,
    pub z: VarInt,
    /// In the dimension he is in.
    pub here: bool,
    pub blocks: VarInt,
}

#[derive(PayloadCodec, Clone)]
pub struct Place {
    pub jabba: VarInt,
    pub name: String,
    pub x: VarInt,
    pub y: VarInt,
    pub z: VarInt,
}

#[derive(PayloadCodec)]
pub enum Answer {
    Builds(Vec<Entry>),
    Place(Place),
}

static ORDER: OnceLock<ToServer<Order>> = OnceLock::new();
static ANSWER: OnceLock<ToClient<Answer>> = OnceLock::new();

/// Schematics that are still coming in, by player.
fn coming() -> &'static Mutex<HashMap<u128, Vec<u8>>> {
    static COMING: OnceLock<Mutex<HashMap<u128, Vec<u8>>>> = OnceLock::new();
    COMING.get_or_init(Default::default)
}

fn took(player: u128, order: Order) {
    match order {
        Order::Fetch { item, count } => super::ask_open(player, Ask::Fetch(item, count.0.max(0) as u32)),
        Order::Piece { name, size, bytes } => {
            let mut all = coming().lock().unwrap();
            let file = all.entry(player).or_default();
            let size = size.0.max(0) as usize;
            if size > MAX_FILE || bytes.is_empty() || file.len() + bytes.len() > size {
                all.remove(&player);
                return;
            }
            file.extend_from_slice(&bytes);
            if file.len() == size {
                let file = all.remove(&player).unwrap();
                super::ask_open(player, Ask::Build(name.chars().take(40).collect(), file));
            }
        }
        Order::Destroy { build } => {
            if let Ok(id) = u128::from_str_radix(&build, 16) {
                super::ask_open(player, Ask::Destroy(id));
            }
        }
        Order::Place { jabba, x, y, z, turn } => super::ask(jabba.0 as u32, player, Ask::Place([x.0, y.0, z.0], turn.0)),
    }
}

pub fn left(player: u128) {
    coming().lock().unwrap().remove(&player);
    super::closed(player);
}

pub fn register(r: &mut dyn Registrar) {
    let mut payloads = r.payload_handlers();
    let mut view = payloads.registrar("1").optional();
    let order = view.play_to_server_typed::<Order>(PayloadId("jollymod:jabba_order".into()), |value, cx| {
        let player = cx.player().map_err(|e| format!("{e:?}"))?;
        took(player.uuid(), value);
        Ok(())
    });
    let answer = view.play_to_client_typed::<Answer>(PayloadId("jollymod:jabba_answer".into()), |value, _| {
        match value {
            Answer::Builds(all) => menu::show(menu::Show::Builds(all)),
            Answer::Place(what) => menu::show(menu::Show::Place(what)),
        }
        Ok(())
    });
    let _ = (ORDER.set(order), ANSWER.set(answer));
}

fn send(host: &mut dyn ClientHost, order: &Order) {
    if let Some(to) = ORDER.get() {
        let _ = to.send(host, order);
    }
}

pub fn fetch(host: &mut dyn ClientHost, item: &str, count: u32) {
    send(host, &Order::Fetch { item: item.into(), count: VarInt(count as i32) });
}

pub fn build(host: &mut dyn ClientHost, name: &str, file: &[u8]) {
    for piece in file.chunks(PIECE) {
        send(host, &Order::Piece { name: name.into(), size: VarInt(file.len() as i32), bytes: piece.to_vec() });
    }
}

pub fn destroy(host: &mut dyn ClientHost, build: &str) {
    send(host, &Order::Destroy { build: build.into() });
}

pub fn placed(host: &mut dyn ClientHost, jabba: i32, at: [i32; 3], turn: i32) {
    let [x, y, z] = at.map(VarInt);
    send(host, &Order::Place { jabba: VarInt(jabba), x, y, z, turn: VarInt(turn) });
}

fn answer(host: &mut dyn ServerHost, player: PlayerRef, what: &Answer) {
    if let Some(to) = ANSWER.get() {
        let _ = to.send(host, player, what);
    }
}

pub fn place(host: &mut dyn ServerHost, player: PlayerRef, jabba: u32, name: String, size: [i32; 3]) {
    let [x, y, z] = size.map(VarInt);
    answer(host, player, &Answer::Place(Place { jabba: VarInt(jabba as i32), name, x, y, z }));
}

/// Newest first.
pub fn builds(host: &mut dyn ServerHost, player: PlayerRef, all: &[Built], dim: &str) {
    let entry = |b: &Built| Entry { id: format!("{:x}", b.id), name: b.name.clone(), x: VarInt(b.at[0]), y: VarInt(b.at[1]), z: VarInt(b.at[2]), here: b.dim == dim, blocks: VarInt(b.blocks) };
    answer(host, player, &Answer::Builds(all.iter().rev().map(entry).collect()));
}
