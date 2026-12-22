//! Small features of the Fabric version: green apples that fall out of trees, the graphics card that repairs anything, the
//! price tag in the gas station's store, and nobody vanishing from the others (FallingApples, ItemStackRepairMixin,
//! ShopHud, and the half of AntiSnoop that a Horizon mod can do: it cannot see whose items another mod's menu shows).
use crate::keys::dice;
use crate::tpa::text;
use crate::{items, roadside};
use mod_api::{AnvilUpdateEvent, BlockState, ClientHost, Compound, CrosshairTarget, Heightmap, HostBlockStates, ItemStack, LevelRef, RenderGuiPostEvent, ServerHost, ServerListPingEvent, Tag};
use std::collections::HashMap;
use std::sync::Mutex;

const RANGE: i32 = 20;

/// Every 20 seconds, for each player in this level: the first tree at a few random spots drops one apple. Leaves that a
/// player placed give none.
pub fn level_tick(host: &mut dyn ServerHost, level: LevelRef, time: u32) {
    if time % 400 != 0 {
        return;
    }
    for p in host.players().server_players() {
        if p.entity().level(host) != Some(level) {
            continue;
        }
        let Some(at) = p.entity().position(host) else { continue };
        for _ in 0..8 {
            let near = |v: f64| v.floor() as i32 + (dice() * (RANGE * 2 + 1) as f64) as i32 - RANGE;
            let (x, z) = (near(at[0]), near(at[2]));
            if let Some(under) = under_a_tree(host, level, x, z) {
                if let Some(apple) = items::item("jollymod:green_apple").and_then(|i| ItemStack::new(i, 1)) {
                    let _ = level.pop_resource(host, under, apple);
                }
                break;
            }
        }
    }
}

/// The air under the lowest leaves of a column.
fn under_a_tree(host: &dyn ServerHost, level: LevelRef, x: i32, z: i32) -> Option<[i32; 3]> {
    if !level.is_loaded(host, [x, 64, z]) {
        return None;
    }
    let tops = level.chunk_ref(host, [x >> 4, z >> 4])?.heightmap(host, Heightmap::MotionBlocking)?;
    let top = *tops.get(((x & 15) + (z & 15) * 16) as usize)? as i32;
    let states = host.block_states();
    let tagged = |s: BlockState, tag: &str| host.block_in_tag(s.block(), tag) == Some(true);
    let air = |s: BlockState| states.is_air(s) == Some(true);
    let mut under = None;
    for y in (top - 31..=top).rev() {
        let s = level.block_state(host, [x, y, z])?;
        if tagged(s, "minecraft:leaves") && s.property(&states, "persistent").ok().flatten() == Some("false") {
            if level.block_state(host, [x, y - 1, z]).is_some_and(air) {
                under = Some([x, y - 1, z]);
            }
        } else if !air(s) && !tagged(s, "minecraft:logs") {
            break;
        }
    }
    under
}

/// The duck's graphics card repairs a quarter of anything that wears out, as an ingot does its own tools.
pub fn repair(host: &dyn mod_api::Host, event: &mut AnvilUpdateEvent<'_>) {
    let u = &mut *event.update;
    let Some(cards) = u.right.as_ref().filter(|r| r.item().id(host) == "jollymod:radeon_rx_9070_xt") else { return };
    let (Some(most), damage) = (host.max_damage(u.left.item()).filter(|&m| m > 0), u.left.damage()) else { return };
    let (left, used) = mended(damage, most, cards.count());
    if used == 0 {
        return;
    }
    // the price grows with each repair, as with every other material
    let before = match u.left.components().and_then(|c| c.as_nbt().get(&"minecraft:repair_cost".into())) {
        Some(&Tag::Int(n)) => n.max(0),
        _ => 0,
    };
    let mut out = u.left.clone();
    out.set_damage(left);
    let mut patch: Compound = [("minecraft:repair_cost".into(), Tag::Int(before.saturating_mul(2).saturating_add(1)))].into();
    let name = u.name.as_deref().filter(|n| !n.trim().is_empty() && host.hover_name_text(&u.left).is_ok_and(|now| *n != now.plain()));
    if let Some(name) = name {
        patch.insert("minecraft:custom_name".into(), Tag::String(name.into()));
    }
    let renamed = name.is_some() as i32;
    if out.apply_components(&patch).is_ok() {
        (u.output, u.material_cost, u.xp_cost) = (Some(out), used as i32, (used as i32 + renamed).saturating_add(before));
    }
}

/// The damage left, and how many cards went into it.
fn mended(mut damage: u32, most: u32, cards: u32) -> (u32, u32) {
    let mut used = 0;
    while damage > 0 && used < cards {
        damage -= damage.min((most / 4).max(1));
        used += 1;
    }
    (damage, used)
}

/// Looking at a good on the shelf: what it costs, and whether you can pay for it.
pub fn price_tag(host: &dyn ClientHost, event: &mut RenderGuiPostEvent<'_>) {
    if host.current_screen().is_some() {
        return;
    }
    let Some(CrosshairTarget::Entity { entity, .. }) = host.crosshair_target() else { return };
    let Some((name, price, count)) = entity.pick_result(host).and_then(|s| roadside::on_offer(host, &s)) else { return };
    let Some(me) = host.local_player() else { return };
    let have: u32 = me.inventory(host).unwrap_or_default().iter().filter(|s| s.item().id(host) == "minecraft:emerald").map(|s| s.count()).sum();
    let can = have >= price as u32 || me.is_creative(host) == Some(true);
    let name = if count > 1 { format!("{name} ×{count}") } else { name };
    let how = if can { "Left-click to buy".into() } else { format!("Not enough emeralds (you have {have})") };
    let g = &mut *event.draw;
    let lines = [(name, 0xFFFF_FFFF, 4.0), (roadside::emeralds(price), 0xFF5B_E37D, 14.0), (how, if can { 0xFFB0_B0B8 } else { 0xFFFF_6B5E }, 25.0)];
    let wide = lines.iter().map(|l| g.text_width(&l.0)).fold(0.0, f32::max) + 12.0;
    let [w, h] = g.size();
    let (x, y) = ((w / 2.0 - wide / 2.0).floor(), (h / 2.0).floor() + 10.0);
    g.fill([x, y, wide, 36.0], 0xC010_1418);
    g.fill([x, y, wide, 1.0], if can { 0xFF3F_AE49 } else { 0xFFE0_312B });
    for (line, colour, down) in lines {
        g.text(&line, [(w / 2.0 - g.text_width(&line) / 2.0).floor(), y + down], colour, true);
    }
}

// ---- nobody hides

/// When the server was last told about somebody.
static TOLD: Mutex<Option<HashMap<u128, u64>>> = Mutex::new(None);

/// Shows players whom another mod hid from the others.
pub fn nobody_hides(host: &mut dyn ServerHost, time: u32) {
    if time % 40 != 0 {
        return;
    }
    let all = host.players().server_players();
    for &p in &all {
        if p.hidden(host).flatten().is_none() {
            continue;
        }
        p.hide(host, None);
        p.hide_node(host, None);
        let now = crate::clock::millis();
        let last = TOLD.lock().unwrap().get_or_insert_default().insert(p.uuid(), now);
        if last.is_none_or(|l| now.saturating_sub(l) > 30_000) {
            let words = format!("[Jolly Guard] {} tried to vanish - they stay visible.", p.name(host).unwrap_or_default());
            for &other in &all {
                let _ = other.tell(host, text(&words, "gold"));
            }
        }
    }
}

/// The server list shows how many really play.
pub fn ping(host: &dyn ServerHost, event: &mut ServerListPingEvent<'_>) {
    (event.online, event.hide_players) = (host.players().server_players().len() as i32, false);
}

#[cfg(test)]
mod tests {
    use super::mended;

    #[test]
    fn a_card_mends_a_quarter() {
        assert_eq!(mended(100, 400, 5), (0, 1));
        assert_eq!(mended(350, 400, 2), (150, 2));
        assert_eq!(mended(0, 400, 2), (0, 0));
        assert_eq!(mended(3, 3, 64), (0, 3));
    }
}
