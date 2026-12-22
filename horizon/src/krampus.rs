//! Krampus of the Fabric version: he lurks in dark caves and in the night, one per server. He comes closer, runs at you,
//! screams in your face and vanishes in a puff of smoke. He never hurts anyone and cannot be hurt.
use crate::keys::{dice, particle};
use crate::sync::{ACT, Act};
use mod_api::{AttachmentType, EntityPart, EntityRef, GeneralEntityTickEvent, Holder, LevelRef, LightLayer, MobRef, PlayerRef, ServerHost, SoundSource, SpawnReason};
use std::sync::Mutex;

pub const ID: &str = "jollymod:krampus";
/// How long he screams in your face.
const SCARE_TICKS: i32 = 30;
/// How far in front of him you are then, and his eyes in that pose, in his own frame (z ahead): where your camera is held.
const HOLD_Z: f64 = 1.5;
const EYES: [f64; 3] = [0.18, 1.92, 0.8];
const SPAWN_EVERY: i64 = 400;
const LIFETIME: i32 = 3 * 60 * 20;
const CHASE_TIMEOUT: i32 = 30 * 20;
const SPOT_RANGE: f64 = 40.0;
const RUSH_RANGE: f64 = 14.0;

#[derive(Clone, Copy, Default, PartialEq)]
enum State {
    #[default]
    Lurking,
    Chasing,
    Scaring,
}

#[derive(Clone, Copy, Default)]
struct Mind {
    state: State,
    ticks: i32,
    target: Option<u128>,
    /// Where he holds you, and where he stands and looks then.
    grab: [f64; 3],
    hold: [f64; 3],
    yaw: f32,
}

static MIND: AttachmentType<Mind> = AttachmentType { namespace: "jollymod", name: "krampus_mind", default: Mind::default, codec: None, copy_on_death: false, sync: false };

/// Which entity he is, and the day he last came. Forgotten on a restart, so he may come a second time that night.
static CURRENT: Mutex<(Option<u32>, i64)> = Mutex::new((None, -1));

fn prey(host: &dyn ServerHost, level: LevelRef, p: PlayerRef) -> Option<[f64; 3]> {
    let fair = p.entity().is_alive(host) == Some(true) && p.is_spectator(host) != Some(true) && p.is_creative(host) != Some(true);
    p.entity().position(host).filter(|_| fair && p.entity().level(host) == Some(level))
}

fn gap(a: [f64; 3], b: [f64; 3]) -> f64 {
    (0..3).map(|k| (a[k] - b[k]).powi(2)).sum::<f64>().sqrt()
}

pub struct Krampus;

#[mod_api::horizon_part]
impl EntityPart for Krampus {
    fn general_entity_tick(&self, host: &mut dyn ServerHost, event: &mut GeneralEntityTickEvent<'_>) {
        let e = event.entity;
        let holder = Holder::Entity(e.id());
        let (Some(level), Some(at), Ok(mut mind)) = (e.level(host), e.position(host), MIND.get(host, holder)) else { return };
        let mob = MobRef::new(e);
        mind.ticks += 1;
        e.set_saved(host, false); // a restart sends him away
        mob.set_target(host, None); // he is a zombie underneath, and must not fight
        let target = mind.target.and_then(|id| host.player(id));
        match mind.state {
            State::Lurking => {
                let mut nearest: Option<(PlayerRef, [f64; 3], f64)> = None;
                for p in host.players().server_players() {
                    let Some(there) = prey(host, level, p) else { continue };
                    let far = gap(there, at);
                    if far > SPOT_RANGE {
                        continue;
                    }
                    if nearest.is_none_or(|n| far < n.2) {
                        nearest = Some((p, there, far));
                    }
                    if far < 3.0 || spotted(host, e, p, far) {
                        mind = Mind { state: State::Chasing, target: Some(p.uuid()), ..Mind::default() };
                        show(host, e, 1);
                        break;
                    }
                }
                if let Some((_, there, _)) = nearest {
                    if mind.ticks % 20 == 0 {
                        mob.move_to(host, there, 0.8); // he comes closer
                    }
                }
                if mind.state == State::Lurking && (mind.ticks > LIFETIME || nearest.is_none() && mind.ticks > 20 * 20) {
                    return poof(host, level, e, at);
                }
            }
            State::Chasing => {
                let Some((p, there)) = target.and_then(|p| Some((p, prey(host, level, p)?))).filter(|_| mind.ticks <= CHASE_TIMEOUT) else { return poof(host, level, e, at) };
                if mind.ticks % 4 == 0 {
                    mob.move_to(host, there, 2.4);
                }
                if gap(there, at) < 2.2 {
                    scare(host, level, e, p, there, at, &mut mind);
                }
            }
            State::Scaring => {
                let Some(p) = target.filter(|p| p.entity().level(host) == Some(level)) else { return poof(host, level, e, at) };
                hold(host, e, p, &mind);
                if mind.ticks >= SCARE_TICKS {
                    level.play_sound(host, "jollymod:krampus.voice", [at[0], at[1] + 2.0, at[2]], SoundSource::Hostile, 2.5, 1.0);
                    return poof(host, level, e, at);
                }
            }
        }
        let _ = MIND.set(host, holder, mind);
    }
}

/// He runs at you once you look him in the eyes, or when he has come close enough.
fn spotted(host: &dyn ServerHost, e: EntityRef, p: PlayerRef, far: f64) -> bool {
    let (Some(eyes), Some(from), Some(view), Some(living)) = (e.eye_position(host), p.entity().eye_position(host), p.entity().view_vector(host), host.living(p.entity())) else { return false };
    let to = gap(eyes, from).max(1e-6);
    let dot: f64 = (0..3).map(|k| (eyes[k] - from[k]) / to * view[k]).sum();
    (far < RUSH_RANGE || dot > 7f64.to_radians().cos()) && living.has_line_of_sight(host, e) == Some(true)
}

fn show(host: &mut dyn ServerHost, e: EntityRef, what: i32) {
    let count = ACT.get(host, Holder::Entity(e.id())).map_or(0, |a| a.count) + 1;
    let _ = ACT.set(host, Holder::Entity(e.id()), Act { what, count });
}

/// A point in his frame (x to his left, z ahead) as a world offset.
fn local(yaw: f32, x: f64, z: f64) -> [f64; 2] {
    let (s, c) = (yaw as f64).to_radians().sin_cos();
    [x * c - z * s, x * s + z * c]
}

/// Right in front of the player, face to face.
fn scare(host: &mut dyn ServerHost, level: LevelRef, e: EntityRef, p: PlayerRef, there: [f64; 3], at: [f64; 3], mind: &mut Mind) {
    MobRef::new(e).stop(host);
    let yaw = (-(there[0] - at[0])).atan2(there[2] - at[2]).to_degrees() as f32;
    let [dx, dz] = local(yaw, 0.0, HOLD_Z);
    *mind = Mind { state: State::Scaring, ticks: 0, target: Some(p.uuid()), grab: there, hold: [there[0] - dx, there[1], there[2] - dz], yaw };
    e.set_no_gravity(host, true);
    e.set_no_physics(host, true);
    MobRef::new(e).set_no_ai(host, true);
    show(host, e, 2);
    for (sound, pitch) in [("minecraft:entity.ghast.hurt", 0.5), ("minecraft:entity.ravager.roar", 1.3)] {
        level.play_sound(host, sound, [at[0], at[1] + 2.0, at[2]], SoundSource::Hostile, 3.0, pitch);
    }
    hold(host, e, p, mind);
}

/// Each tick of the scare: holds both still, the player looking him in the eyes.
fn hold(host: &mut dyn ServerHost, e: EntityRef, p: PlayerRef, mind: &Mind) {
    e.teleport_to(host, mind.hold, Some([mind.yaw, 0.0]));
    let _ = e.set_body_yaw(host, mind.yaw);
    e.set_head_yaw(host, mind.yaw);
    let [dx, dz] = local(mind.yaw, EYES[0], EYES[2]);
    let tall = p.entity().eye_height(host).unwrap_or(1.62);
    let look = [mind.hold[0] + dx - mind.grab[0], mind.hold[1] + EYES[1] - mind.grab[1] - tall, mind.hold[2] + dz - mind.grab[2]];
    let shake = 8.0 * (1.0 - mind.ticks as f32 / SCARE_TICKS as f32);
    let [a, b] = [0; 2].map(|_: i32| (dice() as f32 - 0.5) * shake);
    let yaw = (-look[0]).atan2(look[2]).to_degrees() as f32 + a;
    let pitch = -look[1].atan2(look[0].hypot(look[2])).to_degrees() as f32 + b;
    p.entity().teleport_to(host, mind.grab, Some([yaw, pitch]));
    p.entity().set_velocity(host, [0.0; 3]);
}

fn poof(host: &mut dyn ServerHost, level: LevelRef, e: EntityRef, at: [f64; 3]) {
    level.send_particles(host, &particle("large_smoke"), None, [at[0], at[1] + 1.3, at[2]], [0.5, 1.0, 0.5], 0.03, 60);
    level.play_sound(host, "minecraft:entity.evoker.cast_spell", at, SoundSource::Hostile, 1.5, 0.5);
    e.discard(host);
}

/// Once every third night he appears near a player who is in a dark cave or outside.
pub fn tick(host: &mut dyn ServerHost) {
    let Some(level) = host.level("minecraft:overworld") else { return };
    if level.game_time(host).unwrap_or(1) % SPAWN_EVERY != 0 {
        return;
    }
    let (current, last) = *CURRENT.lock().unwrap();
    if current.and_then(|id| host.entity(id)).and_then(|e| e.kind(host)).is_some_and(|k| k.id(host) == ID) {
        return; // only one at a time
    }
    let time = level.day_time(host).unwrap_or(0);
    let (day, night) = (time / 24000, (13000..23000).contains(&(time % 24000)));
    if day % 3 != 2 || day == last || !night || dice() > 1.0 / 6.0 {
        return;
    }
    let all: Vec<[f64; 3]> = host.players().server_players().into_iter().filter_map(|p| prey(host, level, p)).filter(|&p| scary(host, level, p)).collect();
    if all.is_empty() {
        return;
    }
    let pick = all[(dice() * (all.len() as i32) as f64) as i32 as usize];
    if let Some(e) = spawn_near(host, level, pick) {
        *CURRENT.lock().unwrap() = (Some(e.id()), day);
    }
}

/// A dark cave, or under the open sky (it is night).
fn scary(host: &dyn ServerHost, level: LevelRef, at: [f64; 3]) -> bool {
    let pos = at.map(|v| v.floor() as i32);
    level.can_see_sky(host, pos) == Some(true) || pos[1] < 55 && level.brightness(host, LightLayer::Sky, pos) == Some(0)
}

fn spawn_near(host: &mut dyn ServerHost, level: LevelRef, near: [f64; 3]) -> Option<EntityRef> {
    for _ in 0..40 {
        let angle = dice() * std::f64::consts::TAU;
        let far = 14.0 + dice() * 14.0;
        let (x, z) = ((near[0] + angle.cos() * far).floor(), (near[2] + angle.sin() * far).floor());
        let mut y = near[1].floor() + (dice() * (13) as f64) as i32 as f64 - 6.0;
        let solid = |host: &dyn ServerHost, y: f64| level.has_collisions(host, [x + 0.1, y - 0.6, z + 0.1, x + 0.9, y - 0.4, z + 0.9]).unwrap_or(true);
        for _ in 0..8 {
            if !solid(host, y) {
                y -= 1.0;
            }
        }
        let clear = level.has_collisions(host, [x + 0.05, y + 0.05, z + 0.05, x + 0.95, y + 2.9, z + 0.95]) == Some(false);
        let pos = [x as i32, y as i32, z as i32];
        // he only shows up where it is dark
        if !solid(host, y) || !clear || level.brightness(host, LightLayer::Block, pos).is_none_or(|l| l > 4) {
            continue;
        }
        let e = level.spawn_mob(host, ID, [x + 0.5, y, z + 0.5], SpawnReason::Event)?;
        e.set_rotation(host, angle.to_degrees() as f32 + 90.0, 0.0);
        MobRef::new(e).set_persistence_required(host);
        return Some(e);
    }
    None
}
