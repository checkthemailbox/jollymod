//! /tpa, /tpahere, /tpaccept, /tpdeny and /tpacancel: a teleport the other player agrees to, 5 seconds later unless you move
//! or get hurt (feature/Tpa of the Fabric version).
use crate::keys::particle;
use crate::phone::net::{self, News, Tpa};
use mod_api::{Command, CommandArgumentValue, CommandInvocation, PlayerRef, ServerHost, SoundSource, Text,
    text::{TextClick, TextStyle},
};
use std::sync::Mutex;

const WARMUP: i32 = 5;
const EXPIRES: u32 = 60 * 20;

struct Request {
    from: u128,
    to: u128,
    /// The one who was asked is pulled to the one who asked, instead of the other way round.
    here: bool,
    age: u32,
}

struct Waiting {
    mover: u128,
    to: u128,
    start: [f64; 3],
    health: f32,
    left: i32,
}

/// Newest last.
static ASKED: Mutex<Vec<Request>> = Mutex::new(Vec::new());
static WAITING: Mutex<Vec<Waiting>> = Mutex::new(Vec::new());

pub fn commands(all: &mut Vec<Command>) {
    all.extend(["tpa <player:player>", "tpahere <player:player>", "tpaccept [player:player]", "tpdeny [player:player]", "tpacancel"].map(Command::new));
}

pub fn text(words: &str, colour: &str) -> Text {
    let mut style = TextStyle::default();
    style.color = Some(colour.into());
    Text::literal(words).with_style(style)
}

fn button(label: &str, colour: &str, command: String) -> Text {
    let mut style = TextStyle::default();
    (style.color, style.bold, style.click) = (Some(colour.into()), Some(true), Some(TextClick::RunCommand(command)));
    Text::literal(format!("[{label}]")).with_style(style)
}

fn tell(host: &mut dyn ServerHost, player: PlayerRef, words: Text) {
    let _ = player.tell(host, Text::literal("").append(text("[TPA] ", "gold")).append(words));
}

fn name(host: &dyn ServerHost, player: PlayerRef) -> String {
    player.name(host).unwrap_or_default()
}

/// True if it was one of these commands.
pub fn run(host: &mut dyn ServerHost, command: &CommandInvocation, me: Option<PlayerRef>) -> bool {
    let Some(what) = command.literals.first().map(String::as_str).filter(|c| ["tpa", "tpahere", "tpaccept", "tpdeny", "tpacancel"].contains(c)) else { return false };
    let Some(me) = me else { return true }; // the console goes nowhere
    let other = match command.argument("player") {
        Some(&CommandArgumentValue::Player(p)) => Some(p),
        _ => None,
    };
    let what = match what {
        "tpa" => Tpa::To,
        "tpahere" => Tpa::Here,
        "tpaccept" => Tpa::Accept,
        "tpdeny" => Tpa::Deny,
        _ => Tpa::Cancel,
    };
    phone(host, me, what, other);
    true
}

/// The same from the phone.
pub fn phone(host: &mut dyn ServerHost, me: PlayerRef, what: Tpa, other: Option<PlayerRef>) {
    match (what, other) {
        (Tpa::To | Tpa::Here, Some(other)) => ask(host, me, other, what == Tpa::Here),
        (Tpa::To | Tpa::Here, None) => tell(host, me, text("They are not online.", "red")),
        (Tpa::Accept, _) => accept(host, me, other),
        (Tpa::Deny, _) => match take(me, other) {
            Some(r) => {
                tell(host, me, Text::literal("Request declined."));
                if let Some(from) = host.player(r.from) {
                    let words = text(&format!("{} declined your request.", name(host, me)), "red");
                    tell(host, from, words);
                }
            }
            None => tell(host, me, text("No pending request.", "red")),
        },
        _ => {
            let (mut asked, mut waiting) = (ASKED.lock().unwrap(), WAITING.lock().unwrap());
            let before = asked.len() + waiting.len();
            asked.retain(|r| r.from != me.uuid());
            waiting.retain(|w| w.mover != me.uuid());
            let any = asked.len() + waiting.len() != before;
            drop((asked, waiting));
            tell(host, me, Text::literal(if any { "Cancelled." } else { "Nothing to cancel." }));
        }
    }
}

fn ask(host: &mut dyn ServerHost, me: PlayerRef, other: PlayerRef, here: bool) {
    if me == other {
        return tell(host, me, text("You can't teleport to yourself.", "red"));
    }
    let mut asked = ASKED.lock().unwrap();
    asked.retain(|r| (r.from, r.to) != (me.uuid(), other.uuid()));
    asked.push(Request { from: me.uuid(), to: other.uuid(), here, age: 0 });
    drop(asked);
    let (mine, theirs) = (name(host, me), name(host, other));
    tell(host, me, Text::literal(format!("Request sent to {theirs}. ")).append(button("Cancel", "gray", "/tpacancel".into())));
    let words = Text::literal("")
        .append(text(&mine, "yellow"))
        .append(Text::literal(if here { " wants you to teleport to them. " } else { " wants to teleport to you. " }))
        .append(button("Accept", "green", format!("/tpaccept {mine}")))
        .append(Text::literal(" "))
        .append(button("Decline", "red", format!("/tpdeny {mine}")));
    tell(host, other, words);
    net::tell(host, other, &News::Asked { from: mine, here });
    sound(host, other, "minecraft:block.note_block.pling", 1.5);
}

fn sound(host: &mut dyn ServerHost, player: PlayerRef, name: &str, pitch: f32) {
    if let (Some(level), Some(at)) = (player.entity().level(host), player.entity().position(host)) {
        level.play_sound(host, name, at, SoundSource::Players, 1.0, pitch);
    }
}

/// The newest request to a player, or the one from somebody.
fn take(me: PlayerRef, from: Option<PlayerRef>) -> Option<Request> {
    let mut asked = ASKED.lock().unwrap();
    let found = asked.iter().rposition(|r| r.to == me.uuid() && from.is_none_or(|f| f.uuid() == r.from))?;
    Some(asked.remove(found))
}

fn accept(host: &mut dyn ServerHost, me: PlayerRef, from: Option<PlayerRef>) {
    let Some((r, from)) = take(me, from).and_then(|r| Some((host.player(r.from)?, r))).map(|(p, r)| (r, p)) else { return tell(host, me, text("No pending request.", "red")) };
    let (mover, to) = if r.here { (me, from) } else { (from, me) };
    let (Some(start), Some(health)) = (mover.entity().position(host), host.living(mover.entity()).and_then(|l| l.health(host))) else { return };
    let mut waiting = WAITING.lock().unwrap();
    waiting.retain(|w| w.mover != mover.uuid());
    waiting.push(Waiting { mover: mover.uuid(), to: to.uuid(), start, health, left: WARMUP * 20 });
    drop(waiting);
    tell(host, mover, text(&format!("Teleporting in {WARMUP} seconds - don't move!"), "aqua"));
    let words = Text::literal(format!("{} accepted.", name(host, me)));
    tell(host, if mover == me { from } else { me }, words);
}

pub fn tick(host: &mut dyn ServerHost) {
    ASKED.lock().unwrap().retain_mut(|r| {
        r.age += 1;
        r.age < EXPIRES
    });
    let all = std::mem::take(&mut *WAITING.lock().unwrap());
    let still: Vec<Waiting> = all.into_iter().filter_map(|w| wait(host, w)).collect();
    WAITING.lock().unwrap().extend(still);
}

/// One tick of the wait; None once it is over.
fn wait(host: &mut dyn ServerHost, mut w: Waiting) -> Option<Waiting> {
    let (mover, to) = (host.player(w.mover)?, host.player(w.to)?);
    let (level, at, health) = (mover.entity().level(host)?, mover.entity().position(host)?, host.living(mover.entity())?.health(host)?);
    if (0..3).map(|k| (at[k] - w.start[k]).powi(2)).sum::<f64>() > 0.36 || health < w.health {
        if health > 0.0 {
            tell(host, mover, text("Teleport cancelled - you moved or took damage.", "red"));
        }
        return None;
    }
    if w.left % 20 == 0 && w.left > 0 {
        let _ = mover.action_bar(host, text(&format!("Teleporting in {}...", w.left / 20), "aqua"));
        sound(host, mover, "minecraft:block.note_block.chime", 0.8 + (WARMUP - w.left / 20) as f32 * 0.15);
    }
    let middle = [at[0], at[1] + 1.0, at[2]];
    level.send_particles(host, &particle("portal"), None, middle, [0.4, 0.8, 0.4], 0.2, 4);
    w.left -= 1;
    if w.left > 0 {
        return Some(w);
    }
    level.send_particles(host, &particle("reverse_portal"), None, middle, [0.4, 0.8, 0.4], 0.1, 40);
    let there = to.entity().level(host)?.dimension().id(host)?;
    let (place, turned) = (to.entity().position(host)?, to.entity().rotation(host));
    if mover.entity().teleport_to_level(host, &there, place, turned) {
        sound(host, to, "minecraft:entity.enderman.teleport", 1.0);
        let _ = mover.action_bar(host, text("Whoosh!", "green"));
    }
    None
}
