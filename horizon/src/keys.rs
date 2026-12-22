//! Items, blocks and particles the code uses by name, looked up once while the game loads.
use mod_api::{HostBlockStates, BlockKey, BlockState, ItemKey, ParticleKey, ParticleOptions, Registrar, ServerHost};
use std::collections::HashMap;
use std::sync::OnceLock;
use std::sync::atomic::{AtomicU64, Ordering};
use std::time::{SystemTime, UNIX_EPOCH};

const PARTICLES: [&str; 23] = ["end_rod", "snowflake", "firework", "happy_villager", "explosion_emitter", "explosion", "campfire_signal_smoke", "lava", "item_slime", "heart", "crit", "portal", "reverse_portal", "block", "cloud", "smoke", "large_smoke", "flame", "poof", "angry_villager", "dust", "sweep_attack", "blood"];

static PARTICLE_KEYS: OnceLock<HashMap<&'static str, ParticleKey>> = OnceLock::new();
static BLOCKS: OnceLock<HashMap<&'static str, BlockKey>> = OnceLock::new();
static CARS: OnceLock<Vec<ItemKey>> = OnceLock::new();

pub fn register(r: &mut dyn Registrar) {
    let _ = PARTICLE_KEYS.set(PARTICLES.iter().map(|&n| (n, r.particle_key(&format!("{}:{n}", if n == "blood" { "jollymod" } else { "minecraft" })))).collect());
    let _ = BLOCKS.set(["minecraft:air", "minecraft:iron_block", "jollymod:asphalt"].iter().map(|&n| (n, r.block_key(n))).collect());
    let _ = CARS.set(crate::car::KINDS.iter().map(|k| r.item_key(&format!("jollymod:{}", k.id))).collect());
}

pub fn particle(name: &str) -> ParticleOptions {
    ParticleOptions::simple(PARTICLE_KEYS.get().unwrap()[name])
}

pub fn block_key(name: &str) -> BlockKey {
    BLOCKS.get().unwrap()[name]
}

pub fn block(host: &dyn ServerHost, name: &str) -> Option<BlockState> {
    host.block_states().states_of(block_key(name)).map(|all| all.first())
}

/// The items of the cars, in the order of `car::KINDS`.
pub fn cars() -> &'static [ItemKey] {
    CARS.get().unwrap()
}

/// A number from 0 to 1.
pub fn dice() -> f64 {
    static STATE: AtomicU64 = AtomicU64::new(0);
    if STATE.load(Ordering::Relaxed) == 0 {
        let now = SystemTime::now().duration_since(UNIX_EPOCH).map_or(1, |d| d.as_nanos() as u64);
        STATE.store(now | 1, Ordering::Relaxed);
    }
    let mut z = STATE.fetch_add(0x9E3779B97F4A7C15, Ordering::Relaxed);
    z = (z ^ z >> 30).wrapping_mul(0xBF58476D1CE4E5B9);
    z = (z ^ z >> 27).wrapping_mul(0x94D049BB133111EB);
    ((z ^ z >> 31) >> 11) as f64 / (1u64 << 53) as f64
}
