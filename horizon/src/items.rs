//! Items with code: the cars, which keep their fuel and damage when they are picked up.
use crate::car::{self, KINDS};
use crate::keys;
use crate::mechanic::{self, Deed};
use crate::sync::CarState;
use mod_api::{Compound, EquipmentSlot, HostSide, InteractionResult, ItemKey, ItemPart, ItemStack, LevelRef, PlayerRef, Registrar, ServerHost, Tag, UseOnEvent};
use std::collections::HashMap;
use std::sync::{Mutex, OnceLock};

/// The item of a car, with what it was like.
pub fn car_stack(c: &CarState, deed: Option<Deed>) -> ItemStack {
    let mut stack = ItemStack::of(keys::cars()[c.kind.max(0) as usize % KINDS.len()]);
    let mut data: Compound = [("fuel".into(), Tag::Float(c.fuel.to_bits())), ("wear".into(), Tag::Float(c.wear.to_bits())), ("lost".into(), Tag::Int(c.lost))].into();
    if let Some(deed) = deed {
        data.insert("deed".into(), Tag::Compound(deed.write()));
    }
    let _ = stack.apply_components(&[("minecraft:custom_data".into(), Tag::Compound(data))].into());
    stack
}

/// The car in an item: a new one, or as it was picked up.
fn car_in(stack: &ItemStack) -> Option<(CarState, Option<Deed>)> {
    let kind = keys::cars().iter().position(|&k| k == stack.item())?;
    let mut c = CarState { kind: kind as i32, ..CarState::NEW };
    let mut deed = None;
    if let Some(Tag::Compound(data)) = stack.components().and_then(|all| all.as_nbt().get(&"minecraft:custom_data".into())) {
        let real = |key: &str, or: f32| match data.get(&key.into()) {
            Some(&Tag::Float(v)) if f32::from_bits(v).is_finite() => f32::from_bits(v).clamp(0.0, 1.0),
            _ => or,
        };
        (c.fuel, c.wear) = (real("fuel", 1.0), real("wear", 0.0));
        if let Some(Tag::Int(lost)) = data.get(&"lost".into()) {
            c.lost = *lost;
        }
        if let Some(Tag::Compound(kept)) = data.get(&"deed".into()) {
            deed = Deed::read(kept);
        }
    }
    Some((c, deed))
}

pub fn held(host: &dyn ServerHost, player: PlayerRef) -> Option<ItemStack> {
    host.living(player.entity())?.equipment(host, EquipmentSlot::MainHand)
}

/// Takes one of what a player holds, unless they are in creative mode.
pub fn use_one(host: &mut dyn ServerHost, player: PlayerRef) {
    if player.is_creative(host) == Some(true) {
        return;
    }
    if let (Some(stack), Some(slot)) = (held(host, player), player.selected_slot(host)) {
        let _ = player.set_inventory_slot(host, slot as u32, stack.shrink(1));
    }
}

/// Cars to put down, in the next tick: the player and where they clicked.
static PLACED: Mutex<Vec<(u128, [i32; 3])>> = Mutex::new(Vec::new());

/// Eggs used on the ground, likewise.
static LAID: Mutex<Vec<(u128, [i32; 3])>> = Mutex::new(Vec::new());

struct Egg;

#[mod_api::horizon_part]
impl ItemPart for Egg {
    fn use_on(&self, host: HostSide, event: &mut UseOnEvent<'_>) -> Option<InteractionResult> {
        if let HostSide::Server(_) = host {
            LAID.lock().unwrap().push((event.player, std::array::from_fn(|k| event.pos[k] + event.face[k])));
        }
        Some(InteractionResult::Success)
    }
}

struct CarItem;

#[mod_api::horizon_part]
impl ItemPart for CarItem {
    fn use_on(&self, host: HostSide, event: &mut UseOnEvent<'_>) -> Option<InteractionResult> {
        if let HostSide::Server(_) = host {
            PLACED.lock().unwrap().push((event.player, std::array::from_fn(|k| event.pos[k] + event.face[k])));
        }
        Some(InteractionResult::Success)
    }
}

static GOODS: OnceLock<HashMap<&'static str, ItemKey>> = OnceLock::new();

/// An item the gas stations sell.
pub fn item(id: &str) -> Option<ItemKey> {
    GOODS.get()?.get(id).copied()
}

pub fn register(r: &mut dyn Registrar) {
    let _ = GOODS.set(crate::roadside::goods().chain(["jollymod:green_apple", "jollymod:radeon_rx_9070_xt", "minecraft:egg"]).map(|id| (id, r.item_key(id))).collect());
    let egg = r.item_key("jollymod:jabba_egg");
    r.item_part(egg, Egg);
    for &key in keys::cars() {
        r.item_part(key, CarItem);
    }
}

/// For each level in its own tick: Horizon adds nothing to another one.
pub fn tick(host: &mut dyn ServerHost, here: LevelRef) {
    let mine = |player: u128| host.player(player).is_none_or(|p| p.entity().level(host).is_none_or(|l| l == here));
    let laid: Vec<_> = LAID.lock().unwrap().extract_if(.., |p| mine(p.0)).collect();
    let placed: Vec<_> = PLACED.lock().unwrap().extract_if(.., |p| mine(p.0)).collect();
    for (player, at) in laid {
        let Some(player) = host.player(player) else { continue };
        let holds = held(host, player).is_some_and(|s| s.item().id(host) == "jollymod:jabba_egg");
        if holds && crate::jabba::hatch(host, here, [at[0] as f64 + 0.5, at[1] as f64, at[2] as f64 + 0.5]) {
            use_one(host, player);
        }
    }
    for (player, at) in placed {
        let Some(player) = host.player(player) else { continue };
        let (Some((c, deed)), Some(level), Some([yaw, _])) = (held(host, player).as_ref().and_then(car_in), player.entity().level(host), player.entity().rotation(host)) else { continue };
        let [x, y, z] = [at[0] as f64 + 0.5, at[1] as f64, at[2] as f64 + 0.5];
        if level.has_collisions(host, [x - 1.0, y + 0.01, z - 1.0, x + 1.0, y + 1.5, z + 1.0]) != Some(false) {
            continue; // no room here
        }
        if let Some(car) = car::spawn(host, level, [x, y, z], yaw, c) {
            // the owner stays the owner, whoever puts it down; one picked up was struck off the list, so it starts there anew
            mechanic::sign(host, car, deed.map_or_else(|| Deed::new(player.uuid()), |d| Deed { copy: 0, ..d }));
            use_one(host, player);
        }
    }
}
