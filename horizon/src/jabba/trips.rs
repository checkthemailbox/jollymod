//! Every tame Jabba of the world, whoever he belongs to and wherever he is (JabbaTrips of the Fabric version): for the limits
//! on how many there may be, for the tracker on the phone, and to bring back those that were left behind.
use super::job::{self, WORLDS};
use super::{ID, TICKETS, files};
use mod_api::{ChunkRequestTicket, LevelRef, MobRef, PlayerRef, ServerHost, SoundSource, Tag, Text, TicketOwner};
use std::collections::HashMap;
use std::sync::Mutex;

/// How many work at once: each keeps 7x7 chunks loaded and makes new land as he goes.
pub const MAX: usize = 8;
/// Past this many blocks a Jabba who follows his owner is teleported to them, and those the phone called sooner.
const FOLLOW: f64 = 200.0;
const SUMMON: f64 = 4.0;
const FILE: &str = "jabbas.nbt";

#[derive(Clone, PartialEq, Debug)]
pub struct Seen {
    pub owner: u128,
    pub name: String,
    pub dim: String,
    pub at: [i32; 3],
    pub doing: String,
    pub goggles: bool,
    pub working: bool,
}

#[derive(Default)]
pub struct Trips {
    pub seen: HashMap<u128, Seen>,
    /// Lit End portals in the Overworld that somebody came near.
    portals: Vec<[i32; 3]>,
    dirty: bool,
    /// Those at work who are not there, for how many seconds already.
    missing: HashMap<u128, i32>,
    /// Jabbas whose land is no longer to be kept, though they could not see to it themselves.
    lost: Vec<u128>,
    /// Players who called theirs from the phone, for so many seconds more.
    called: HashMap<u128, i32>,
    /// Land loaded to look for one, and for how many seconds more.
    looking: Vec<(ChunkRequestTicket, i32)>,
}

static TRIPS: Mutex<Option<Trips>> = Mutex::new(None);

pub fn with<T>(host: &dyn ServerHost, f: impl FnOnce(&mut Trips) -> T) -> T {
    f(TRIPS.lock().unwrap().get_or_insert_with(|| files::read(host, FILE).and_then(|f| load(&f)).unwrap_or_default()))
}

fn save(t: &Trips) -> Option<Vec<u8>> {
    let words = |s: &str| Tag::String(s.into());
    let id = |v: u128| words(&format!("{v:032x}"));
    let seen = t.seen.iter().map(|(&k, s)| {
        let bits = s.goggles as i32 | (s.working as i32) << 1;
        Tag::compound([("id", id(k)), ("owner", id(s.owner)), ("name", words(&s.name)), ("dim", words(&s.dim)), ("at", Tag::IntArray(s.at.to_vec())), ("doing", words(&s.doing)), ("bits", Tag::Int(bits))])
    });
    Tag::compound([("seen", Tag::List(seen.collect())), ("portals", Tag::IntArray(t.portals.concat()))]).to_network_bytes().ok()
}

fn load(file: &[u8]) -> Option<Trips> {
    let (tag, _) = Tag::from_network_bytes(file, Some(16 << 20)).ok()?;
    let words = |t: Option<&Tag>| if let Some(Tag::String(s)) = t { Some(s.to_string_lossy()) } else { None };
    let id = |t: Option<&Tag>| u128::from_str_radix(&words(t)?, 16).ok();
    let places = |t: Option<&Tag>| if let Some(Tag::IntArray(v)) = t { v.chunks_exact(3).map(|p| [p[0], p[1], p[2]]).collect() } else { Vec::new() };
    let mut trips = Trips { portals: places(tag.get("portals")), ..Trips::default() };
    if let Some(Tag::List(all)) = tag.get("seen") {
        for s in all {
            let bits = if let Some(&Tag::Int(b)) = s.get("bits") { b } else { 0 };
            let (goggles, working) = (bits & 1 != 0, bits & 2 != 0);
            let seen = Seen { owner: id(s.get("owner"))?, name: words(s.get("name"))?, dim: words(s.get("dim"))?, at: *places(s.get("at")).first()?, doing: words(s.get("doing"))?, goggles, working };
            trips.seen.insert(id(s.get("id"))?, seen);
        }
    }
    Some(trips)
}

fn store(host: &dyn ServerHost, t: &mut Trips) {
    if t.dirty && save(t).and_then(|bytes| files::write(host, FILE, &bytes)).is_some() {
        t.dirty = false;
    }
}

pub fn stopping(host: &dyn ServerHost) {
    if let Some(t) = TRIPS.lock().unwrap().as_mut() {
        store(host, t);
    }
}

pub fn stopped() {
    *TRIPS.lock().unwrap() = None;
}

pub fn has(host: &dyn ServerHost, owner: u128) -> bool {
    with(host, |t| t.seen.values().any(|s| s.owner == owner))
}

pub fn knows_end_portal(host: &dyn ServerHost) -> bool {
    with(host, |t| !t.portals.is_empty())
}

/// The nearest lit End portal that is still there.
pub fn end_portal(host: &dyn ServerHost, from: [i32; 3]) -> Option<[i32; 3]> {
    let level = host.level(WORLDS[0])?;
    with(host, |t| {
        let all = t.portals.len();
        // where the land is not loaded, nobody can have broken it since
        t.portals.retain(|&p| level.block_state(host, p).is_none_or(|s| s.block() == job::end_portal()));
        t.dirty |= t.portals.len() != all;
        t.portals.iter().copied().min_by_key(|p| (0..3).map(|k| (p[k] as i64 - from[k] as i64).pow(2)).sum::<i64>())
    })
}

/// Remembers a tame Jabba, so that his owner can find him when nobody is near him.
pub fn seen(host: &dyn ServerHost, id: u128, now: Seen) {
    with(host, |t| {
        t.missing.remove(&id);
        if t.seen.get(&id) != Some(&now) {
            t.seen.insert(id, now);
            t.dirty = true;
        }
    });
}

pub fn gone(host: &dyn ServerHost, id: u128) {
    with(host, |t| {
        t.dirty |= t.seen.remove(&id).is_some();
        t.lost.push(id);
    });
}

/// The phone's Bring button.
pub fn summon(host: &mut dyn ServerHost, owner: PlayerRef) {
    with(host, |t| t.called.insert(owner.uuid(), 5));
    let _ = owner.action_bar(host, Text::literal("Calling your Jabbas..."));
}

/// Loads the land around a Jabba that nobody is near, for some seconds. What to tell his owner.
pub fn wake(host: &mut dyn ServerHost, owner: PlayerRef, id: u128) -> &'static str {
    let Some(s) = with(host, |t| t.seen.get(&id).filter(|s| s.owner == owner.uuid()).cloned()) else { return "He is gone." };
    let Some(level) = owner.entity().level(host).filter(|&l| Some(l) == host.level(&s.dim)) else { return "He is in another dimension." };
    look(host, level, s.at);
    "Looking for him..."
}

fn look(host: &mut dyn ServerHost, level: LevelRef, at: [i32; 3]) {
    let Some(&controller) = TICKETS.get() else { return };
    let around = (-1..2).flat_map(|x| (-1..2).map(move |z| [(at[0] >> 4) + x, (at[2] >> 4) + z]));
    let tickets: Vec<_> = around.filter_map(|c| level.request_chunk(host, c, controller, false)).collect();
    with(host, |t| t.looking.extend(tickets.into_iter().map(|c| (c, 4))));
}

/// The ticks of one world, in which its land and entities can be changed.
pub fn level_tick(host: &mut dyn ServerHost, level: LevelRef, time: u32) {
    if time % 20 != 0 {
        return;
    }
    let Some(dim) = WORLDS.iter().copied().find(|d| host.level(d) == Some(level)) else { return pull(host, level) };
    let lost: Vec<u128> = with(host, |t| t.lost.clone());
    if !lost.is_empty() {
        for (owner, chunk, _) in TICKETS.get().and_then(|&c| level.mod_forced_chunks(host, c)).unwrap_or_default() {
            if let (TicketOwner::Entity(id), Some(land), Some(&controller)) = (owner, level.chunk_ref(host, chunk), TICKETS.get()) {
                if lost.contains(&id) {
                    land.set_mod_forced(host, controller, owner, false, false);
                }
            }
        }
        if dim == WORLDS[2] || host.level(WORLDS[2]).is_none() {
            with(host, |t| t.lost.retain(|id| !lost.contains(id))); // the last of the worlds has been through it
        }
    }
    if dim == WORLDS[0] && time % 100 == 0 {
        notice_portals(host, level);
    }
    pull(host, level);
}

fn notice_portals(host: &mut dyn ServerHost, level: LevelRef) {
    for player in host.players().server_players() {
        let e = player.entity();
        let Some(at) = e.block_position(host).filter(|_| e.level(host) == Some(level)) else { continue };
        for i in 0..81 {
            let c = [(at[0] >> 4) + i % 9 - 4, (at[2] >> 4) + i / 9 - 4];
            let Some(sections) = level.chunk_ref(host, c).and_then(|chunk| chunk.sections_with_block(host, job::end_portal())) else { continue };
            for s in sections {
                let found = (0..4096).map(|i| [(c[0] << 4) + (i & 15), s * 16 + (i >> 8), (c[1] << 4) + (i >> 4 & 15)]).find(|&p| level.block_state(host, p).is_some_and(|s| s.block() == job::end_portal()));
                with(host, |t| {
                    if let Some(p) = found.filter(|p| t.portals.iter().all(|q| (0..3).any(|k| (p[k] - q[k]).abs() > 8))) {
                        t.portals.push(p);
                        t.dirty = true;
                    }
                });
            }
        }
    }
}

/// Brings the Jabbas that follow somebody in this world back to them if they are too far behind, loading their land first.
fn pull(host: &mut dyn ServerHost, level: LevelRef) {
    for player in host.players().server_players() {
        let e = player.entity();
        let (Some(at), Some(to), true) = (e.block_position(host), e.position(host), e.level(host) == Some(level)) else { continue };
        let owner = player.uuid();
        let (far, all): (f64, Vec<_>) = with(host, |t| (if t.called.contains_key(&owner) { SUMMON } else { FOLLOW }, t.seen.iter().filter(|s| s.1.owner == owner).map(|(&k, s)| (k, s.clone())).collect()));
        for (id, s) in all {
            let away = (0..3).map(|k| (s.at[k] - at[k]) as f64).map(|d| d * d).sum::<f64>().sqrt();
            if host.level(&s.dim) != Some(level) || away < far || s.doing != "Following you" {
                continue;
            }
            let Some(jabba) = level.entity_by_uuid(host, mod_api::EntityUuid(id)) else {
                look(host, level, s.at); // he loads in by the next check
                continue;
            };
            if jabba.is_alive(host) != Some(true) || jabba.is_passenger(host) == Some(true) || super::leashed(host, jabba) {
                continue;
            }
            MobRef::new(jabba).stop(host);
            jabba.teleport_to(host, to, None);
        }
    }
}

/// Once a tick, with the whole server at hand.
pub fn tick(host: &mut dyn ServerHost, time: u32) {
    if time % 20 != 0 {
        return;
    }
    let old: Vec<_> = with(host, |t| {
        t.called.retain(|_, left| std::mem::replace(left, *left - 1) > 1);
        t.looking.iter_mut().for_each(|l| l.1 -= 1);
        t.looking.extract_if(.., |l| l.1 <= 0).collect()
    });
    for (ticket, _) in old {
        ticket.release(host);
    }
    // a minute without one who should be at work: he is not there any more
    let working: Vec<(u128, String)> = with(host, |t| t.seen.iter().filter(|s| s.1.working).map(|(&k, s)| (k, s.dim.clone())).collect());
    for (id, dim) in working {
        let there = host.level(&dim).is_none_or(|l| l.entity_by_uuid(host, mod_api::EntityUuid(id)).is_some());
        with(host, |t| {
            let missing = t.missing.entry(id).or_default();
            *missing = if there { 0 } else { *missing + 1 };
            if *missing > 60 {
                t.missing.remove(&id);
                t.lost.push(id);
                t.dirty = true;
                if let Some(s) = t.seen.get_mut(&id) {
                    s.working = false;
                }
            }
        });
    }
    if time % 100 == 0 {
        with(host, |t| store(host, t));
    }
}

/// /jabba: calls all of a player's working Jabbas back.
pub fn whistle(host: &mut dyn ServerHost, player: PlayerRef) {
    if let (Some(level), Some(at)) = (player.entity().level(host), player.entity().position(host)) {
        level.play_sound(host, "minecraft:block.note_block.flute", at, SoundSource::Players, 1.0, 1.8);
    }
    let out: Vec<(u128, String)> = with(host, |t| t.seen.iter().filter(|s| s.1.owner == player.uuid() && s.1.working).map(|(&k, s)| (k, s.dim.clone())).collect());
    let mut called = 0;
    for (id, dim) in out {
        if let Some(e) = host.level(&dim).and_then(|l| l.entity_by_uuid(host, mod_api::EntityUuid(id))).filter(|e| e.kind(host).is_some_and(|k| k.id(host) == ID)) {
            super::ask(e.id(), player.uuid(), super::Ask::Whistle);
            called += 1;
        }
    }
    let _ = player.action_bar(host, Text::literal(if called == 0 { "You have no Jabba out working" } else { "Jabba is on his way back" }));
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_record_survives_saving() {
        let mut t = Trips { portals: vec![[1, 2, 3]], ..Trips::default() };
        t.seen.insert(7, Seen { owner: 1 << 90, name: "Jabba".into(), dim: WORLDS[1].into(), at: [-5, 60, 9], doing: "Sitting".into(), goggles: true, working: false });
        let back = load(&save(&t).unwrap()).unwrap();
        assert_eq!((back.seen, back.portals), (t.seen, t.portals));
    }
}
