//! The TV: /tv play LINK and /tv stop for the one you look at, its own menu, and videos that play for everyone near it.
//! YouTube links become the id of the video. Of any other link the server first makes sure that there is a video in it.
use crate::clock;
use crate::tpa::text;
use mod_api::{
    BlockEntityEvent, BlockEntityPart, BlockEntityRef, BlockEntityRenderBoundingBoxEvent, BlockEntitySubmitEvent, BlockEntityUpdateTagEvent, BlockEntityViewDistanceEvent,
    BlockKey, BlockPart, ClientHost, Command, CommandArgumentValue, CommandInvocation, Compound, DimensionKey, Hand, Host, HostSide, InteractionResult, IsPathfindableEvent,
    LevelRef, LevelSide, PayloadCodec, PayloadId, PlayerRef, Registrar, RightClickBlockEvent, ServerHost, Tag, ToServer, VarInt,
};
use std::borrow::Cow;
use std::collections::HashMap;
use std::sync::{Mutex, OnceLock};

mod link;
mod menu;
pub mod watch;

const NAME: &str = "jollymod:tv";
const LOOK: &str = "Look at a TV (within 8 blocks) first.";

static TV: OnceLock<BlockKey> = OnceLock::new();
static REMOTE: OnceLock<ToServer<Remote>> = OnceLock::new();

/// "Play on TV", or "Turn off" with no link, from the TV's own menu.
#[derive(PayloadCodec)]
pub struct Remote {
    pub x: VarInt,
    pub y: VarInt,
    pub z: VarInt,
    pub link: String,
}

/// What a player wants. It waits for the tick of their dimension, which alone may change it.
struct Ask {
    who: u128,
    /// The TV of the menu; none for the one they look at.
    at: Option<[i32; 3]>,
    /// Nothing turns the TV off.
    link: String,
}

struct Checked {
    who: u128,
    level: DimensionKey,
    at: [i32; 3],
    end: Result<link::Video, String>,
}

static ASKED: Mutex<Vec<Ask>> = Mutex::new(Vec::new());
static CHECKED: Mutex<Vec<Checked>> = Mutex::new(Vec::new());
/// When each player last used a TV's menu.
static LAST: Mutex<Option<HashMap<u128, u64>>> = Mutex::new(None);

struct Part;

#[mod_api::horizon_part]
impl BlockPart for Part {
    fn is_pathfindable(&self, _host: &dyn Host, event: &mut IsPathfindableEvent) {
        event.pathfindable = false;
    }
}

#[mod_api::horizon_part]
impl BlockEntityPart for Part {
    fn block_entity(&self, _level: LevelSide, _event: &mut BlockEntityEvent<'_>) -> Option<Compound> {
        Some(playing("", 0))
    }

    fn block_entity_update_tag(&self, event: &mut BlockEntityUpdateTagEvent<'_>) -> Option<Compound> {
        Some(event.entity.nbt.clone())
    }

    fn block_entity_view_distance(&self, _host: &dyn ClientHost, event: &mut BlockEntityViewDistanceEvent<'_>) {
        event.distance = 48.0;
    }

    /// It plays on while you look away.
    fn block_entity_render_bounding_box(&self, _host: &dyn ClientHost, event: &mut BlockEntityRenderBoundingBoxEvent<'_>) {
        *event.bounds = [f32::NEG_INFINITY, f32::NEG_INFINITY, f32::NEG_INFINITY, f32::INFINITY, f32::INFINITY, f32::INFINITY];
    }

    fn block_entity_submit(&self, host: &dyn ClientHost, event: &mut BlockEntitySubmitEvent<'_>) {
        watch::draw(host, event);
    }
}

pub fn register(r: &mut dyn Registrar) {
    let _ = TV.set(r.block_key(NAME));
    let kind = r.block_entity_type("tv").blocks(&["tv"]).build();
    r.block_entity_part(&kind, Part).expect("the TV's block entity is this mod's own");
    let mut payloads = r.payload_handlers();
    let remote = payloads.registrar("1").optional().play_to_server_typed::<Remote>(PayloadId("jollymod:tv_remote".into()), |value, cx| {
        let who = cx.player().map_err(|e| format!("{e:?}"))?.uuid();
        let now = clock::millis();
        let last = LAST.lock().unwrap().get_or_insert_default().insert(who, now);
        if value.link.len() <= link::LONGEST && last.is_none_or(|last| now.saturating_sub(last) >= 1000) {
            ASKED.lock().unwrap().push(Ask { who, at: Some([value.x.0, value.y.0, value.z.0]), link: value.link.trim().into() });
        }
        Ok(())
    });
    let _ = REMOTE.set(remote);
}

fn send(host: &mut dyn ClientHost, at: [i32; 3], link: String) {
    if let Some(remote) = REMOTE.get() {
        let [x, y, z] = at.map(VarInt);
        let _ = remote.send(host, &Remote { x, y, z, link });
    }
}

// ---- what it plays

fn playing(video: &str, started: u64) -> Compound {
    [("video".into(), Tag::String(video.into())), ("started".into(), Tag::Long(started as i64))].into()
}

/// What is on: a YouTube id, a page, or `media:` and a video file. Nothing if the TV is off. With when it began.
fn on(data: &Compound) -> Option<(Cow<'_, str>, u64)> {
    match (data.get(&"video".into()), data.get(&"started".into())) {
        (Some(Tag::String(video)), Some(&Tag::Long(started))) if !video.0.is_empty() => Some((video.to_string_lossy().into(), started.max(0) as u64)),
        _ => None,
    }
}

fn tv(host: &dyn Host, level: LevelRef, at: [i32; 3]) -> Option<BlockEntityRef> {
    host.block_entity(level, at).filter(|_| level.block(host, at).as_ref() == TV.get())
}

// ---- the server

pub fn commands(all: &mut Vec<Command>) {
    all.extend(["tv play <link:text>", "tv stop"].map(Command::new));
}

/// True if it was one of these commands.
pub fn run(command: &CommandInvocation, me: Option<PlayerRef>) -> bool {
    if command.literals.first().is_none_or(|c| c != "tv") {
        return false;
    }
    let link = match command.argument("link") {
        Some(CommandArgumentValue::String(link)) => link.trim().to_string(),
        _ => String::new(),
    };
    if let Some(me) = me {
        ASKED.lock().unwrap().push(Ask { who: me.uuid(), at: None, link });
    }
    true
}

pub fn level_tick(host: &mut dyn ServerHost, level: LevelRef) {
    let mut mine = Vec::new();
    ASKED.lock().unwrap().retain_mut(|a| match host.player(a.who).map(|p| p.entity().level(host)) {
        Some(Some(at)) if at == level => {
            mine.push(Ask { who: a.who, at: a.at, link: std::mem::take(&mut a.link) });
            false
        }
        Some(_) => true,
        None => false,
    });
    for ask in mine {
        asked(host, level, ask);
    }
    let here = level.dimension();
    let done: Vec<Checked> = CHECKED.lock().unwrap().extract_if(.., |c| c.level == here).collect();
    for c in done {
        let Some(tv) = tv(host, level, c.at) else { continue };
        match c.end {
            Ok(video) => {
                play(host, tv, c.who, &video.what);
                if !video.checked {
                    tell(host, c.who, "It was not checked for a video: this server has no curl.", "gray");
                }
            }
            Err(why) => tell(host, c.who, &why, "red"),
        }
    }
}

fn tell(host: &mut dyn ServerHost, who: u128, words: &str, colour: &str) {
    if let Some(player) = host.player(who) {
        let _ = player.tell(host, text(words, colour));
    }
}

fn play(host: &mut dyn ServerHost, tv: BlockEntityRef, who: u128, video: &str) {
    if tv.merge_data(host, playing(video, clock::millis())).is_ok() {
        let (words, colour) = if video.is_empty() { ("📺 TV turned off.", "white") } else { ("📺 Now playing on the TV.", "green") };
        tell(host, who, words, colour);
    }
}

fn asked(host: &mut dyn ServerHost, level: LevelRef, ask: Ask) {
    let Some(me) = host.player(ask.who).map(|p| p.entity()) else { return };
    let at = match ask.at {
        Some(at) => me.position(host).filter(|p| (0..3).map(|i| (at[i] as f64 + 0.5 - p[i]).powi(2)).sum::<f64>() <= 100.0).map(|_| at),
        None => looked_at(host, level, me),
    };
    let Some((at, tv)) = at.and_then(|at| Some((at, tv(host, level, at)?))) else {
        if ask.at.is_none() {
            tell(host, ask.who, LOOK, "red");
        }
        return;
    };
    if ask.link.is_empty() {
        return play(host, tv, ask.who, "");
    }
    if let Some(id) = link::youtube(&ask.link) {
        return play(host, tv, ask.who, id);
    }
    if link::parse(&ask.link).is_none() {
        return tell(host, ask.who, "That isn't a video link (use an http or https link).", "red");
    }
    tell(host, ask.who, "📺 Checking the link for a video…", "gray");
    let level = level.dimension();
    std::thread::spawn(move || {
        let end = link::check(ask.link);
        CHECKED.lock().unwrap().push(Checked { who: ask.who, level, at, end });
    });
}

/// The TV closest to where the player looks. The screen is wider than the block, so no exact hit is needed.
fn looked_at(host: &dyn ServerHost, level: LevelRef, me: mod_api::EntityRef) -> Option<[i32; 3]> {
    let (eye, look, feet) = (me.eye_position(host)?, me.view_vector(host)?, me.position(host)?.map(|v| v.floor() as i32));
    let near = level.block_entities(host, [feet[0] - 8, feet[1] - 4, feet[2] - 8], [feet[0] + 8, feet[1] + 5, feet[2] + 8])?;
    let aim = |at: [i32; 3]| {
        // the middle of the screen, which is two blocks high
        let to = [at[0] as f64 + 0.5 - eye[0], at[1] as f64 + 1.15 - eye[1], at[2] as f64 + 0.5 - eye[2]];
        let far = to.iter().map(|v| v * v).sum::<f64>().sqrt();
        (far <= 8.0).then(|| (0..3).map(|i| to[i] * look[i]).sum::<f64>() / far.max(1e-9)).filter(|&dot| dot > 0.9)
    };
    near.iter().filter(|b| b.id == NAME).filter_map(|b| Some((aim(b.pos)?, b.pos))).max_by(|a, b| a.0.total_cmp(&b.0)).map(|b| b.1)
}

pub fn left(player: u128) {
    LAST.lock().unwrap().get_or_insert_default().remove(&player);
}

pub fn stopped() {
    ASKED.lock().unwrap().clear();
    CHECKED.lock().unwrap().clear();
}

// ---- both

/// Right-clicking a TV opens its menu, unless the player sneaks to put a block against it. True if the click is used up.
pub fn clicked(host: &mut HostSide, event: &mut RightClickBlockEvent<'_>) -> bool {
    let click = event.click;
    if click.hand != Hand::Main {
        return false;
    }
    let is = |host: &dyn Host, player: PlayerRef| {
        let block = player.entity().level(host).and_then(|l| l.block(host, click.pos));
        block.as_ref() == TV.get() && !(click.stack.is_some() && player.is_secondary_use_active(host) == Some(true))
    };
    let used = match host {
        HostSide::Server(host) => host.player(click.player).is_some_and(|p| is(&**host, p)),
        HostSide::Client(host) => {
            let used = host.local_player().is_some_and(|p| is(&**host, p));
            if used {
                menu::open(click.pos);
            }
            used
        }
    };
    if used {
        *event.cancellation_result = InteractionResult::Success;
    }
    used
}
