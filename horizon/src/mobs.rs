//! How the mod's monsters fight: Fiend of the Fabric version. Every attack is seen coming: it only lands some time after it
//! began, and not on somebody who is out of reach by then. Bosses have a health bar, strike the ground and call others.
use crate::keys::{dice, particle};
use crate::pose::Move;
use crate::sync::{ACT, Act};
use mod_api::{AttachmentType, BossBarColor, EntityPart, EntityRef, Flow, GeneralEntityTickEvent, Holder, LevelRef, LivingIncomingDamageEvent, MobRef, Registrar, ServerHost, SoundSource, SpawnReason, Text};
use std::cell::Cell;
use std::collections::HashMap;
use std::sync::{Mutex, OnceLock};

pub const BOSSES: [&str; 5] = ["frozen_king", "great_maw", "elder_root", "crystal_titan", "lord_of_ash"];
const FIENDS: [&str; 15] = [
    "hollow_knight", "frost_wolf", "frozen_king", "flayed_one", "flesh_crawler", "great_maw", "bark_walker", "thorn_stalker", "elder_root", "crystal_golem", "crystal_spider", "crystal_titan",
    "ash_knight", "ash_wraith", "lord_of_ash",
];
/// These strike at once, and only show it.
const CHRISTMAS: [&str; 3] = ["gingerbread_man", "nutcracker", "evergrim"];
const REACH: f64 = 7.0;
const BETWEEN_SLAMS: i32 = 110;

fn boss(name: &str) -> Option<(BossBarColor, &'static str, &'static str)> {
    Some(match name {
        "frozen_king" => (BossBarColor::Blue, "Frozen King", "hollow_knight"),
        "great_maw" => (BossBarColor::Red, "Great Maw", "flesh_crawler"),
        "elder_root" => (BossBarColor::Green, "Elder Root", "bark_walker"),
        "crystal_titan" => (BossBarColor::Purple, "Crystal Titan", "crystal_spider"),
        "lord_of_ash" => (BossBarColor::Yellow, "Lord of Ash", "ash_knight"),
        _ => return None,
    })
}

/// What a monster remembers between ticks.
#[derive(Clone, Default)]
struct Mind {
    /// Which move it makes and for how many ticks already.
    doing: Move,
    time: i32,
    struck: Option<u32>,
    slam: i32,
    helped: bool,
    angry: bool,
}

static MIND: AttachmentType<Mind> = AttachmentType { namespace: "jollymod", name: "mind", default: Mind::default, codec: None, copy_on_death: false, sync: false };

thread_local! {
    /// The code itself is hurting somebody: the hit is a landing one, not the start of an attack.
    static LANDING: Cell<bool> = const { Cell::new(false) };
}

/// Which entities are monsters of the mod, and which: the damage hook has no way to ask.
fn known() -> &'static Mutex<HashMap<u32, String>> {
    static KNOWN: OnceLock<Mutex<HashMap<u32, String>>> = OnceLock::new();
    KNOWN.get_or_init(Default::default)
}

/// Attacks that began since the last tick: the monster and whom it struck at.
static BEGUN: Mutex<Vec<(u32, u32)>> = Mutex::new(Vec::new());

fn bars() -> &'static Mutex<HashMap<u32, mod_api::BossBarRef>> {
    static BARS: OnceLock<Mutex<HashMap<u32, mod_api::BossBarRef>>> = OnceLock::new();
    BARS.get_or_init(Default::default)
}

pub fn register(r: &mut dyn Registrar) {
    for name in FIENDS.iter().chain(&CHRISTMAS) {
        r.entity_part(&format!("jollymod:{name}"), Monster);
    }
}

/// A monster's hit comes in: it is only the beginning of its attack, which `Monster` lands.
pub fn strikes(event: &LivingIncomingDamageEvent<'_>) -> Flow {
    let known = known().lock().unwrap();
    let Some(name) = known.get(&(event.source.causing as u32)).map(String::as_str) else { return Flow::Continue };
    if LANDING.get() || event.source.direct != event.source.causing || !FIENDS.contains(&name) && !CHRISTMAS.contains(&name) {
        return Flow::Continue;
    }
    BEGUN.lock().unwrap().push((event.source.causing as u32, event.entity as u32));
    if CHRISTMAS.contains(&name) { Flow::Continue } else { Flow::Cancel }
}

/// Once a tick, before the monsters: takes note of the attacks that began, and the bars of bosses that are gone.
pub fn tick(host: &mut dyn ServerHost) {
    let begun = std::mem::take(&mut *BEGUN.lock().unwrap());
    for (id, victim) in begun {
        let Some(e) = host.entity(id) else { continue };
        let Ok(mut mind) = MIND.get(host, Holder::Entity(id)) else { continue };
        if mind.doing == Move::None {
            mind.struck = Some(victim);
            let what = if dice() < 0.5 { Move::Chop } else { Move::Sweep };
            begin(host, e, &mut mind, what);
            let _ = MIND.set(host, Holder::Entity(id), mind);
        }
    }
    known().lock().unwrap().retain(|&id, _| host.entity(id).is_some());
    let mut bars = bars().lock().unwrap();
    bars.retain(|&id, &mut bar| {
        let alive = host.entity(id).is_some_and(|e| e.is_alive(host) == Some(true));
        if !alive {
            bar.remove(host);
        }
        alive
    });
}

fn begin(host: &mut dyn ServerHost, e: EntityRef, mind: &mut Mind, what: Move) {
    (mind.doing, mind.time) = (what, 0);
    let count = ACT.get(host, Holder::Entity(e.id())).map_or(0, |a| a.count) + 1;
    let what = Move::ALL.iter().position(|&m| m == what).unwrap_or(0) as i32;
    let _ = ACT.set(host, Holder::Entity(e.id()), Act { what, count });
}

struct Monster;

#[mod_api::horizon_part]
impl EntityPart for Monster {
    fn general_entity_tick(&self, host: &mut dyn ServerHost, event: &mut GeneralEntityTickEvent<'_>) {
        let e = event.entity;
        let name = event.kind.strip_prefix("jollymod:").unwrap_or("").to_string();
        let (Some(level), Some(at), Some(living), Ok(mut mind)) = (e.level(host), e.position(host), host.living(e), MIND.get(host, Holder::Entity(e.id()))) else { return };
        if living.health(host).unwrap_or(0.0) <= 0.0 {
            return;
        }
        known().lock().unwrap().entry(e.id()).or_insert_with(|| name.clone());
        let boss = boss(&name);
        let mob = MobRef::new(e);
        let target = mob.target(host).map(|t| t.entity());
        let gap = |host: &dyn ServerHost, to: EntityRef| to.position(host).map_or(f64::MAX, |p| (0..3).map(|k| (p[k] - at[k]).powi(2)).sum::<f64>().sqrt());
        if mind.doing != Move::None {
            mind.time += 1;
            let (ticks, plain) = (mind.doing.ticks(boss.is_some()) as i32, CHRISTMAS.contains(&name.as_str()));
            let lands = (ticks as f32 * mind.doing.lands()) as i32;
            if !plain {
                mob.stop(host); // it stands its ground meanwhile
            }
            if mind.doing == Move::Slam && mind.time == lands {
                slam(host, level, e, at);
            } else if let Some(victim) = mind.struck.and_then(|v| host.entity(v)).filter(|_| !plain) {
                if mind.time == lands - 4 {
                    if let Some(there) = victim.position(host) {
                        let (dx, dz) = (there[0] - at[0], there[2] - at[2]);
                        let far = dx.hypot(dz).max(1e-6);
                        e.push(host, [dx / far * 0.35, 0.0, dz / far * 0.35]);
                    }
                }
                if mind.time == lands {
                    level.play_sound(host, "minecraft:entity.player.attack.sweep", at, SoundSource::Hostile, 1.0, 0.7);
                    let wide = |e: EntityRef| e.dimensions(host).map_or(0.6, |d| d[0]);
                    let reach = (wide(e) + wide(victim)) / 2.0 + 1.2;
                    if gap(host, victim) < reach + 0.5 {
                        hit(host, e, victim, 1.0);
                    }
                }
            }
            if mind.time >= ticks {
                begin(host, e, &mut mind, Move::None);
                mind.struck = None;
            }
        } else if let Some(target) = target.filter(|_| !mind.angry && !CHRISTMAS.contains(&name.as_str())) {
            if gap(host, target) > 4.0 {
                roar(host, e, &mut mind);
            }
        }
        mind.angry = target.is_some();
        if let Some((colour, title, helper)) = boss {
            let (health, most) = (living.health(host).unwrap_or(0.0), living.max_health(host).unwrap_or(1.0));
            show_bar(host, level, e, at, colour, title, health, most);
            mind.slam -= 1;
            if mind.slam <= 0 && mind.doing == Move::None && target.is_some_and(|t| gap(host, t) < REACH) {
                begin(host, e, &mut mind, Move::Slam);
                level.play_sound(host, "minecraft:entity.warden.sonic_charge", at, SoundSource::Hostile, 2.0, 1.4);
                mind.slam = BETWEEN_SLAMS;
            }
            if !mind.helped && health < most / 2.0 {
                mind.helped = true;
                roar(host, e, &mut mind);
                for _ in 0..3 {
                    let [dx, dz] = [0; 2].map(|_: i32| dice() * 8.0 - 4.0);
                    if let Some(help) = level.spawn_mob(host, &format!("jollymod:{helper}"), [at[0] + dx, at[1] + 1.0, at[2] + dz], SpawnReason::MobSummoned) {
                        let prey = target.and_then(|t| host.living(t));
                        MobRef::new(help).set_target(host, prey);
                    }
                }
            }
        }
        let _ = MIND.set(host, Holder::Entity(e.id()), mind);
    }
}

fn hit(host: &mut dyn ServerHost, e: EntityRef, victim: EntityRef, share: f64) -> bool {
    let damage = host.living(e).and_then(|l| l.attribute_value(host, "minecraft:attack_damage")).unwrap_or(3.0);
    LANDING.set(true);
    let hurt = victim.hurt(host, "minecraft:mob_attack", (damage * share) as f32, Some(e), Some(e)) == Some(true);
    LANDING.set(false);
    hurt
}

fn roar(host: &mut dyn ServerHost, e: EntityRef, mind: &mut Mind) {
    mind.struck = None;
    begin(host, e, mind, Move::Roar);
    e.play_sound(host, "minecraft:entity.ravager.roar", 1.5, 0.6);
}

/// Strikes the ground: everybody near who does not jump is hurt and thrown.
fn slam(host: &mut dyn ServerHost, level: LevelRef, e: EntityRef, at: [f64; 3]) {
    level.send_particles(host, &particle("cloud"), None, [at[0], at[1] + 0.3, at[2]], [REACH / 2.0, 0.2, REACH / 2.0], 0.15, 160);
    level.play_sound(host, "minecraft:entity.generic.explode", at, SoundSource::Hostile, 2.0, 0.6);
    for player in host.players().server_players() {
        let p = player.entity();
        let Some(there) = p.position(host).filter(|_| p.level(host) == Some(level) && p.on_ground(host) == Some(true)) else { continue };
        let to: [f64; 3] = std::array::from_fn(|k| there[k] - at[k]);
        let far = to.iter().map(|d| d * d).sum::<f64>().sqrt().max(1e-6);
        if far < REACH && hit(host, e, p, 0.6) {
            p.push(host, [to[0] / far * 0.9, to[1] / far * 0.9 + 0.6, to[2] / far * 0.9]);
        }
    }
}

#[allow(clippy::too_many_arguments)]
fn show_bar(host: &mut dyn ServerHost, level: LevelRef, e: EntityRef, at: [f64; 3], colour: BossBarColor, title: &str, health: f32, most: f32) {
    let known = bars().lock().unwrap().get(&e.id()).copied();
    let bar = match known {
        Some(bar) => bar,
        None => {
            let Ok(Some(bar)) = host.create_boss_bar(&format!("jollymod:boss_{}", e.id()), Text::literal(title)) else { return };
            bar.set_color(host, colour);
            bar.set_max(host, most as i32);
            bars().lock().unwrap().insert(e.id(), bar);
            bar
        }
    };
    bar.set_value(host, health.ceil() as i32);
    let shown = bar.players(host).unwrap_or_default();
    for player in host.players().server_players() {
        let near = player.entity().level(host) == Some(level) && player.entity().position(host).is_some_and(|p| (p[0] - at[0]).hypot(p[2] - at[2]) < 80.0);
        if near && !shown.contains(&player) {
            bar.add_player(host, player);
        } else if !near && shown.contains(&player) {
            bar.remove_player(host, player);
        }
    }
}
