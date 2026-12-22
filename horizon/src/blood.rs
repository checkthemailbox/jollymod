//! Whoever is made of flesh bleeds when hit: Blood of the Fabric version.
use crate::keys::{dice, particle};
use crate::math::Mat;
use mod_api::{
    ClientHost, ClipBlock, ClipFluid, EntityRef, Identifier, LightCoords, LightLayer, LivingDamagePostEvent, ModParticle, ModelInstance, ModelRef, Overlay, ParticleProvider, RenderAssets, RenderLevelStage, RenderLevelStageEvent,
    ServerHost,
};
use std::f32::consts::FRAC_PI_2;
use std::sync::Mutex;

/// Bones, metal, slime, ghosts, plants, gingerbread: nothing to bleed.
const BLOODLESS: [&str; 51] = [
    "armor_stand", "skeleton", "stray", "bogged", "parched", "wither_skeleton", "skeleton_horse", "wither", "iron_golem", "snow_golem", "copper_golem", "slime", "magma_cube", "sulfur_cube",
    "blaze", "breeze", "ghast", "happy_ghast", "vex", "allay", "shulker", "creaking", "warden", "phantom", "creeper", "enderman", "endermite", "ender_dragon", "strider", "car", "gingerbread_man",
    "nutcracker", "evergrim", "hollow_knight", "frozen_king", "bark_walker", "thorn_stalker", "elder_root", "crystal_golem", "crystal_spider", "glow_beetle", "crystal_titan", "ash_knight",
    "ash_wraith", "lord_of_ash", "krampus", "silverfish", "guardian", "elder_guardian", "ghastling", "mannequin",
];

/// The wounds since the last tick (the damage hook may only listen): who, and how many drops.
static WOUNDS: Mutex<Vec<(u32, i32)>> = Mutex::new(Vec::new());

pub fn hurt(event: &LivingDamagePostEvent<'_>) {
    let (taken, how) = (event.container.health_damage(), event.source.damage_type);
    let name = event.kind.split_once(':').map_or(event.kind, |k| k.1);
    let how = how.strip_prefix("minecraft:").unwrap_or(how);
    let wound = event.source.direct != 0 || ["fall", "explosion", "player_explosion", "fly_into_wall"].contains(&how);
    let burns = how.contains("fire") || how.contains("magic") || how == "lava" || how == "hot_floor";
    if taken > 0.0 && wound && !burns && !BLOODLESS.contains(&name) {
        WOUNDS.lock().unwrap().push((event.entity as u32, (4.0 + taken * 2.5).min(40.0) as i32));
    }
}

pub fn tick(host: &mut dyn ServerHost) {
    let wounds = std::mem::take(&mut *WOUNDS.lock().unwrap());
    for (id, drops) in wounds {
        if let Some(entity) = host.entity(id) {
            bleed(host, entity, drops);
        }
    }
}

fn bleed(host: &mut dyn ServerHost, entity: EntityRef, drops: i32) {
    let (Some(level), Some([x, y, z]), Some([width, height])) = (entity.level(host), entity.position(host), entity.dimensions(host)) else { return };
    let dead = host.living(entity).and_then(|l| l.health(host)).is_some_and(|h| h <= 0.0);
    let spread = [width * 0.2, height * 0.15, width * 0.2];
    level.send_particles(host, &particle("blood"), None, [x, y + height * 0.6, z], spread, 0.12, if dead { 45 } else { drops });
}

// From here on, what each player's own game does with the drops (BloodParticle of the Fabric version). The particles are only
// drawn and know nothing of the world, so where a drop will land is worked out once, when it appears.

/// The models of the stains, which gen_content.py writes.
pub const STAINS: [&str; 4] = ["blood/1", "blood/2", "blood/3", "blood/4"];
static MODELS: Mutex<Vec<ModelRef>> = Mutex::new(Vec::new());
const PULL: f64 = 0.044;
const DRAG: f64 = 0.98;
/// The most ticks a drop flies.
const FLIES: i32 = 100;
/// The most stains there are at once; then the oldest go.
const MOST: usize = 1500;

/// Drops that just appeared: their number, where they are and where they go.
static NEW: Mutex<Vec<(u32, [f64; 3], [f64; 3])>> = Mutex::new(Vec::new());
/// The age at which drops land, by their number, until they have.
static LANDS: Mutex<Vec<(u32, i32)>> = Mutex::new(Vec::new());
static SPOTS: Mutex<Vec<Stain>> = Mutex::new(Vec::new());

/// A drop on its way.
pub struct Drop;

impl ParticleProvider for Drop {
    fn tick(&self, p: &mut ModParticle) {
        if p.age <= 1 {
            let number = (dice() * 1e9) as u32 + 1;
            p.velocity[1] += 0.08;
            (p.state[0], p.lifetime, p.frame) = (number as f64, FLIES, 0);
            p.size = 0.03 + dice() as f32 * 0.04;
            p.rgba = [0.62 * (0.75 + dice() as f32 * 0.25), 0.02, 0.02, 1.0];
            NEW.lock().unwrap().push((number, p.position, p.velocity));
        }
        let mut lands = LANDS.lock().unwrap();
        if let Some(i) = lands.iter().position(|l| l.0 == p.state[0] as u32 && p.age >= l.1) {
            lands.swap_remove(i);
            p.removed = true;
            return;
        }
        drop(lands);
        fly(&mut p.position, &mut p.velocity);
    }
}

fn fly(at: &mut [f64; 3], velocity: &mut [f64; 3]) {
    velocity[1] -= PULL;
    for k in 0..3 {
        at[k] += velocity[k];
        velocity[k] *= DRAG;
    }
}

struct Stain {
    at: [f64; 3],
    /// Which way the ground or the wall it is on faces.
    face: [f32; 3],
    turn: f32,
    size: f32,
    red: f32,
    model: usize,
    /// Below 0 while the drop still flies.
    age: i32,
    lifetime: i32,
}

/// Follows a drop until `hit` finds something between two spots: where and which way that faces; and after how many ticks.
fn lands(mut at: [f64; 3], mut velocity: [f64; 3], hit: impl Fn([f64; 3], [f64; 3]) -> Option<([f64; 3], [f32; 3])>) -> Option<([f64; 3], [f32; 3], i32)> {
    for tick in 1..=FLIES {
        let from = at;
        fly(&mut at, &mut velocity);
        if let Some((at, face)) = hit(from, at) {
            return Some((at, face, tick));
        }
    }
    None
}

pub fn client_tick(host: &mut dyn ClientHost) {
    let new = std::mem::take(&mut *NEW.lock().unwrap());
    let mut spots = SPOTS.lock().unwrap();
    let Some(level) = host.local_player().and_then(|p| p.entity().level(host)) else {
        spots.clear();
        LANDS.lock().unwrap().clear();
        return;
    };
    if host.is_paused() {
        return;
    }
    spots.retain_mut(|s| {
        s.age += 1;
        s.age <= s.lifetime
    });
    let host = &*host;
    let hit = |from, to| {
        let hit = level.clip(host, from, to, ClipBlock::Collider, ClipFluid::None).filter(|h| !h.miss && !h.inside)?;
        Some((hit.location, crate::jabba::menu::step(hit.face).map(|v| v as f32)))
    };
    let mut ages = LANDS.lock().unwrap();
    for (number, at, velocity) in new {
        let Some((at, face, ticks)) = lands(at, velocity, hit) else { continue };
        ages.push((number, ticks));
        if face[1] < 0.0 {
            continue; // nothing sticks to a ceiling
        }
        // shortcut: on a slope of a road it lies on the step, a little below or above the smooth ground that is drawn
        let off = 0.008 + dice() * 0.012; // stains on top of each other must not flicker
        spots.push(Stain {
            at: std::array::from_fn(|k| at[k] + face[k] as f64 * off),
            face,
            turn: dice() as f32 * std::f32::consts::TAU,
            size: 0.14 + (dice() * dice()) as f32 * 0.6,
            red: 0.62 * (0.75 + dice() as f32 * 0.25),
            model: (dice() * STAINS.len() as f64) as usize,
            age: -ticks,
            lifetime: 700 + (dice() * 300.0) as i32,
        });
    }
    let (many, waiting) = (spots.len(), ages.len());
    spots.drain(..many.saturating_sub(MOST));
    ages.drain(..waiting.saturating_sub(MOST)); // of drops whose particle the game dropped
}

pub fn reload(assets: &dyn RenderAssets) {
    *MODELS.lock().unwrap() = STAINS.iter().filter_map(|m| assets.model(&Identifier::parse(&format!("jollymod:{m}")).ok()?).ok()).collect();
}

pub fn draw(host: &dyn ClientHost, event: &mut RenderLevelStageEvent<'_>) {
    if event.stage != RenderLevelStage::AfterOpaqueBlocks {
        return;
    }
    let (models, spots) = (MODELS.lock().unwrap(), SPOTS.lock().unwrap());
    let Some(level) = host.local_player().and_then(|p| p.entity().level(host)).filter(|_| models.len() == STAINS.len()) else { return };
    let mut copies: [Vec<ModelInstance>; 4] = Default::default();
    for s in spots.iter().filter(|s| s.age >= 0) {
        if (0..3).map(|k| (s.at[k] - event.view.camera[k]).powi(2)).sum::<f64>() > 48.0 * 48.0 {
            continue;
        }
        let wide = 2.0 * s.size * (0.4 + s.age as f32 / 12.0).min(1.0); // it spreads
        // the model lies flat, 16 pixels wide; on a wall it is tipped over to face the way the wall does
        let m = Mat::ONE;
        let m = if s.face[1] > 0.5 { m } else { m.y(s.face[0].atan2(s.face[2])).x(FRAC_PI_2) }.y(s.turn);
        let m = m.mul(&Mat([[wide, 0.0, 0.0, 0.0], [0.0, 1.0, 0.0, 0.0], [0.0, 0.0, wide, 0.0]])).translate(-0.5, 0.0, -0.5).0;
        let spot: [i32; 3] = std::array::from_fn(|k| (s.at[k] + s.face[k] as f64 * 0.1).floor() as i32);
        let light = |layer| level.brightness(host, layer, spot).unwrap_or(15).clamp(0, 15) as u8;
        let Some(light) = LightCoords::new(light(LightLayer::Block), light(LightLayer::Sky)) else { continue };
        let red = s.red * 0.9985f32.powi(s.age.min(400)); // it dries darker
        let alpha = ((s.lifetime - s.age) as f32 / 100.0).min(1.0);
        let mut copy = ModelInstance::new(s.at, std::array::from_fn(|i| m[i / 4][i % 4]), 0xFFFF_FFFF, light, Overlay::NONE);
        copy.color = ((alpha * 255.0) as u32) << 24 | ((red * 255.0) as u32) << 16 | 0x0505;
        copies[s.model.min(3)].push(copy);
    }
    for (model, copies) in models.iter().zip(&copies).filter(|c| !c.1.is_empty()) {
        let _ = event.draw.draw_model_instances(*model, copies);
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_drop_lands_on_the_ground_or_on_a_wall() {
        let ground = |from: [f64; 3], to: [f64; 3]| (to[1] <= 0.0).then(|| ([from[0], 0.0, from[2]], [0.0, 1.0, 0.0]));
        let (at, face, ticks) = lands([0.0, 1.2, 0.0], [0.05, 0.1, 0.0], ground).unwrap();
        assert!(at[0] > 0.2 && at[1] == 0.0 && face[1] == 1.0 && (5..30).contains(&ticks), "{at:?} {ticks}");
        assert!(lands([0.0, 1.2, 0.0], [0.1; 3], |_, _| None).is_none());
    }
}
