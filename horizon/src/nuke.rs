//! A harmless joke (Nuke of the Fabric version): something huge drifts down out of the sky, then a flash and a cloud. Nobody
//! is hurt. The plain one breaks nothing, the other leaves a dent that src/crater.rs puts back. One at a time per server.
use crate::keys::particle;
use crate::tpa::text;
use crate::{crater, files};
use mod_api::{Command, CommandInvocation, EntityPart, GeneralEntityTickEvent, Heightmap, LevelRef, MobRef, PlayerRef, Registrar, ServerHost, SoundSource, SpawnReason};
use std::f64::consts::TAU;
use std::sync::{LazyLock, Mutex};

pub const ID: &str = "jollymod:nuke";
const FALL_SPEED: f64 = 0.3;
const START_HEIGHT: f64 = 140.0;
const CLOUD_TICKS: i32 = 260;

#[derive(Clone, Copy)]
struct Show {
    level: LevelRef,
    /// None while it falls and for as long as nobody is asked for.
    entity: Option<u32>,
    at: [f64; 3],
    ground: f64,
    dent: bool,
    /// Ticks since it fell, and since it landed.
    time: i32,
    landed: Option<i32>,
}

static SHOW: Mutex<Option<Show>> = Mutex::new(None);
/// Who called one, for the tick of their level.
static CALLED: Mutex<Option<(u128, bool)>> = Mutex::new(None);

pub fn commands(all: &mut Vec<Command>) {
    all.extend(["nukeworld", "nukeworldxtroll"].map(Command::new));
}

/// True if it was one of these.
pub fn run(host: &mut dyn ServerHost, command: &CommandInvocation, me: Option<PlayerRef>) -> bool {
    let dent = match command.literals.first().map(String::as_str) {
        Some("nukeworld") => false,
        Some("nukeworldxtroll") => true,
        _ => return false,
    };
    let Some(me) = me else { return true };
    let mut called = CALLED.lock().unwrap();
    if called.is_some() || SHOW.lock().unwrap().is_some() || crater::busy() {
        let _ = me.tell(host, mod_api::Text::literal("☢ A nuke is already on its way. Wait for it to land."));
    } else {
        *called = Some((me.uuid(), dent));
    }
    true
}

pub fn register(r: &mut dyn Registrar) {
    r.entity_part(ID, Falling);
}

/// Left over from before a restart it goes: the show is over then.
struct Falling;

#[mod_api::horizon_part]
impl EntityPart for Falling {
    fn general_entity_tick(&self, host: &mut dyn ServerHost, event: &mut GeneralEntityTickEvent<'_>) {
        if SHOW.lock().unwrap().is_none_or(|s| s.entity != Some(event.entity.id())) {
            event.entity.discard(host);
        }
    }
}

pub fn stopped() {
    (*SHOW.lock().unwrap(), *CALLED.lock().unwrap()) = (None, None);
}

pub fn level_tick(host: &mut dyn ServerHost, level: LevelRef) {
    let called = *CALLED.lock().unwrap();
    if let Some((who, dent)) = called {
        match host.player(who) {
            None => *CALLED.lock().unwrap() = None,
            Some(p) if p.entity().level(host) == Some(level) => {
                *CALLED.lock().unwrap() = None;
                *SHOW.lock().unwrap() = start(host, level, p, dent);
            }
            _ => {}
        }
    }
    let Some(mut s) = SHOW.lock().unwrap().filter(|s| s.level == level) else { return };
    s.time += 1;
    let over = match s.landed {
        None => !fall(host, &mut s),
        Some(t) => {
            cloud(host, &s, t);
            s.landed = Some(t + 1);
            t > CLOUD_TICKS
        }
    };
    *SHOW.lock().unwrap() = Some(s).filter(|_| !over);
}

fn start(host: &mut dyn ServerHost, level: LevelRef, p: PlayerRef, dent: bool) -> Option<Show> {
    let at = p.entity().position(host)?;
    let c = [at[0].floor() as i32, at[2].floor() as i32];
    let ground = level.chunk_ref(host, [c[0] >> 4, c[1] >> 4])?.heightmap(host, Heightmap::MotionBlocking)?[((c[0] & 15) + (c[1] & 15) * 16) as usize] as f64;
    let (low, tall) = level.height(host)?;
    let at = [at[0], (ground + START_HEIGHT).min((low + tall - 2) as f64), at[2]];
    let e = level.spawn_mob(host, ID, at, SpawnReason::Command)?;
    MobRef::new(e).set_no_ai(host, true);
    e.set_no_gravity(host, true);
    e.set_no_physics(host, true);
    let words = text(&format!("☢ {} launched a nuke! Look up!", p.name(host).unwrap_or_default()), "red");
    for p in host.players().server_players() {
        let _ = p.tell(host, words.clone());
    }
    level.play_sound(host, "minecraft:entity.wither.spawn", at, SoundSource::Weather, 30.0, 0.6);
    Some(Show { level, entity: Some(e.id()), at, ground, dent, time: 0, landed: None })
}

/// False once it is gone.
fn fall(host: &mut dyn ServerHost, s: &mut Show) -> bool {
    let Some(e) = s.entity.and_then(|id| host.entity(id)) else { return false };
    e.move_self(host, [0.0, -FALL_SPEED, 0.0]);
    s.at[1] -= FALL_SPEED;
    if s.time % 20 == 0 {
        s.level.play_sound(host, "minecraft:entity.firework_rocket.launch", s.at, SoundSource::Weather, 12.0, 0.5);
    }
    if s.at[1] <= s.ground {
        s.at[1] = s.ground;
        e.discard(host);
        (s.entity, s.landed) = (None, Some(0));
        boom(host, s);
    }
    true
}

fn boom(host: &mut dyn ServerHost, s: &Show) {
    let (level, at) = (s.level, s.at);
    let dent = s.dent && crater::blast(host, level, at.map(|v| v.floor() as i32));
    for (count, spread) in [(30, [8.0, 4.0, 8.0]), (60, [18.0, 3.0, 18.0])] {
        level.send_particles_forced(host, &particle("explosion_emitter"), None, [at[0], at[1] + 2.0, at[2]], spread, 0.0, count);
    }
    for (sound, pitch) in [("entity.generic.explode", 0.5), ("entity.lightning_bolt.thunder", 0.6), ("entity.dragon_fireball.explode", 0.5)] {
        level.play_sound(host, &format!("minecraft:{sound}"), at, SoundSource::Weather, 40.0, pitch);
    }
    for p in host.players().server_players() {
        let near = p.entity().level(host) == Some(level) && p.entity().position(host).is_some_and(|q| (0..3).map(|k| (q[k] - at[k]).powi(2)).sum::<f64>() < 160_000.0);
        if near {
            p.title_times(host, 0, 50, 20);
            let _ = p.subtitle(host, text(if dent { "(relax, it all comes back in 5 seconds)" } else { "(relax, nothing was destroyed)" }, "gray"));
            let _ = p.title(host, text("☢ BOOM ☢", "gold"));
        }
    }
}

/// A rising stem, a widening cap and a ring along the ground.
fn cloud(host: &mut dyn ServerHost, s: &Show, t: i32) {
    let (level, [x, y, z], time) = (s.level, s.at, t as f64);
    let (top, wide) = ((8.0 + time * 0.6).min(70.0), (6.0 + time * 0.25).min(30.0));
    let mut puff = |name: &str, at: [f64; 3], spread: [f64; 3], speed: f64, count: i32| {
        level.send_particles_forced(host, &particle(name), None, at, spread, speed, count);
    };
    if t < 40 {
        for i in 0..48 {
            let (sin, cos) = (i as f64 / 48.0 * TAU).sin_cos();
            puff("cloud", [x + cos * time * 2.5, y + 1.0, z + sin * time * 2.5], [0.5, 0.2, 0.5], 0.02, 1);
        }
    }
    if t % 2 == 0 {
        // big particles: the small ones are specks from a distance
        puff("campfire_signal_smoke", [x, y + top * 0.5, z], [3.5, top * 0.3, 3.5], 0.01, 20);
        puff("campfire_signal_smoke", [x, y + top, z], [wide * 0.6, 5.0, wide * 0.6], 0.01, 45);
        if t < 100 {
            puff("explosion", [x, y + top - 2.0, z], [wide * 0.5, 4.0, wide * 0.5], 0.0, 12);
        }
        if t < 50 {
            puff("explosion", [x, y + top * 0.4, z], [3.0, top * 0.3, 3.0], 0.0, 8);
        }
        if t < 60 {
            puff("lava", [x, y + 2.0, z], [6.0, 1.0, 6.0], 0.0, 10);
        }
    }
    if t % 30 == 0 && t < 150 {
        level.play_sound(host, "minecraft:entity.generic.explode", s.at, SoundSource::Weather, 20.0, 0.3);
    }
}

/// The mesh from Blender: for each corner of its triangles the place (metres, nose down) and the place in the picture.
pub fn mesh() -> Vec<[([f32; 3], [f32; 2]); 3]> {
    let number = |i: usize| f32::from_le_bytes(files::NUKE[8 + i * 4..12 + i * 4].try_into().unwrap());
    let corner = |i: usize| (std::array::from_fn(|k| number(i * 8 + k)), [number(i * 8 + 3), number(i * 8 + 4)]);
    (0..(files::NUKE.len() - 8) / 96).map(|t| std::array::from_fn(|k| corner(t * 3 + k))).collect()
}

#[cfg(test)]
mod tests {
    #[test]
    fn the_mesh_is_read() {
        let mesh = super::mesh();
        assert!(mesh.len() > 5000);
        assert!(mesh.iter().flatten().all(|c| c.0.iter().all(|v| v.abs() < 5.0) && c.1.iter().all(|v| (-0.01..1.01).contains(v))));
    }
}
