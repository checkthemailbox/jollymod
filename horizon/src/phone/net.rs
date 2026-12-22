//! What the phones and the server tell each other.
use super::{server, state};
use mod_api::{ClientHost, PayloadCodec, PayloadId, PlayerRef, Registrar, ServerHost, ToClient, ToServer, VarInt, VarLong};
use std::sync::OnceLock;

/// The largest photo that may be sent, and how much of one goes in a message: the game takes no big ones from a client.
pub const MAX_PHOTO: usize = 256 * 1024;
const PIECE: usize = 30_000;

#[derive(PayloadCodec, Clone, Copy, PartialEq, Debug)]
pub enum Tpa {
    To,
    Here,
    Accept,
    Deny,
    Cancel,
}

/// From a phone.
#[derive(PayloadCodec, Clone)]
pub enum Order {
    /// To a player by name, or to everyone with an empty one.
    Text { to: String, text: String },
    Photo { to: String, size: VarInt, piece: Vec<u8> },
    /// The phone is out, or put away.
    Out(bool),
    /// Swap what is in the hand with the left (0) or right (1) pocket.
    Pocket(VarInt),
    Tpa { what: Tpa, who: String },
    Bring,
    Whistle,
    Bag { jabba: String },
    /// Look through his goggles, asked again and again; an empty name ends it.
    Look { jabba: String },
    /// A click on the slot for wings; the stack is the cursor's in creative mode, which only the client knows.
    Back(Vec<u8>),
}

#[derive(PayloadCodec, Clone, Debug, PartialEq)]
pub struct Contact {
    pub name: String,
    pub dim: String,
    pub ping: VarInt,
}

#[derive(PayloadCodec, Clone, Debug, PartialEq)]
pub struct Jabba {
    pub id: String,
    pub name: String,
    pub dim: String,
    pub x: VarInt,
    pub y: VarInt,
    pub z: VarInt,
    pub doing: String,
    pub goggles: bool,
}

#[derive(PayloadCodec, Clone, Debug, PartialEq)]
pub struct Spot {
    pub x: VarInt,
    pub z: VarInt,
}

/// To a phone.
#[derive(PayloadCodec, Clone)]
pub enum News {
    Text { from: String, to: String, text: String, time: VarLong },
    Photo { from: String, to: String, jpeg: Vec<u8>, time: VarLong },
    /// Who is online, straight from the server; 1 if Santa comes tonight and 2 while he flies, and where he is then.
    Roster { players: Vec<Contact>, santa: VarInt, x: VarInt, z: VarInt },
    Jabbas(Vec<Jabba>),
    /// The nearest gas station and garage that were found.
    Roadside { gas: Option<Spot>, garage: Option<Spot> },
    /// Health in tenths. The items are packed as they are saved.
    Bag { jabba: String, problem: String, health: VarInt, most: VarInt, items: Vec<u8> },
    /// Where the eyes are that the player looks through, every tick.
    Eyes { x: f64, y: f64, z: f64, yaw: f32, pitch: f32 },
    /// Why there are none.
    Blind { problem: String },
    /// Somebody wants to teleport here, or wants this player there.
    Asked { from: String, here: bool },
    Notify { app: String, title: String, body: String },
    /// Whose eyes to look through, from a server that leaves it to the game to follow them.
    Through { entity: VarInt },
}

static ORDER: OnceLock<ToServer<Order>> = OnceLock::new();
static NEWS: OnceLock<ToClient<News>> = OnceLock::new();

pub fn register(r: &mut dyn Registrar) {
    let mut payloads = r.payload_handlers();
    let mut view = payloads.registrar("1").optional();
    let order = view.play_to_server_typed::<Order>(PayloadId("jollymod:phone_order".into()), |value, cx| {
        let player = cx.player().map_err(|e| format!("{e:?}"))?;
        server::took(player.uuid(), value);
        Ok(())
    });
    let news = view.play_to_client_typed::<News>(PayloadId("jollymod:phone_news".into()), |value, _| {
        state::with(|s| s.told(value));
        Ok(())
    });
    let _ = (ORDER.set(order), NEWS.set(news));
}

pub fn send(host: &mut dyn ClientHost, order: &Order) {
    if let Some(to) = ORDER.get() {
        let _ = to.send(host, order);
    }
}

pub fn tell(host: &mut dyn ServerHost, player: PlayerRef, news: &News) {
    if let Some(to) = NEWS.get() {
        let _ = to.send(host, player, news);
    }
}

pub fn notify(host: &mut dyn ServerHost, player: PlayerRef, app: &str, title: &str, body: &str) {
    tell(host, player, &News::Notify { app: app.into(), title: title.into(), body: body.into() });
}

/// A photo as the messages it is sent in.
pub fn photo(to: &str, jpeg: &[u8]) -> Vec<Order> {
    jpeg.chunks(PIECE).map(|piece| Order::Photo { to: to.into(), size: VarInt(jpeg.len() as i32), piece: piece.to_vec() }).collect()
}
