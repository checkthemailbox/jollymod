//! An extra inventory slot for an elytra, so that a chestplate can be worn with it (BackElytra of the Fabric version).
//! The mixins in src/mixins ask `wears` and `looks` when the game glides, wears the wings out and draws them.
use crate::phone::{net::Order, state};
use mod_api::{
    AttachmentStore, AttachmentType, ClientHost, ContainerClickEvent, DrawContext, Flow, GameRuleValue, Holder, Host, ITEM_STACKS, ItemResource, ItemStack, LevelRef, LivingDeathEvent, PlayerRef, ScreenView, ServerHost,
    SoundSource, StackList,
};
use std::collections::HashMap;
use std::sync::{LazyLock, Mutex};

pub static BACK: AttachmentType<StackList<ItemResource>> =
    AttachmentType { namespace: "jollymod", name: "back_elytra", default: Vec::new, codec: Some(ITEM_STACKS), copy_on_death: true, sync: true };

/// What each player has on the back. The game's own code cannot read attachments.
static WORN: LazyLock<Mutex<HashMap<u128, Wings>>> = LazyLock::new(Default::default);
static JOBS: Mutex<Vec<(u128, Job)>> = Mutex::new(Vec::new());

struct Wings {
    stack: ItemStack,
    glides: bool,
}

enum Job {
    /// The slot was clicked: a stack goes from the cursor onto the back, or the one there into the inventory. In creative mode
    /// only the player's own game knows the cursor, and tells it.
    Click(Vec<u8>),
    /// From an inventory slot onto the back.
    Put(u32),
    Wear,
}

/// Whether the wings on the back can carry the player.
pub fn wears(player: u128) -> bool {
    WORN.lock().unwrap().get(&player).is_some_and(|w| w.glides)
}

/// Whether there are wings to draw, and whether they are enchanted.
pub fn looks(player: u128) -> Option<bool> {
    WORN.lock().unwrap().get(&player).map(|w| !w.stack.enchantments().is_empty())
}

/// The wings on the back are to wear by one.
pub fn worn_out(player: u128) {
    JOBS.lock().unwrap().push((player, Job::Wear));
}

pub fn read<S: AttachmentStore + ?Sized>(store: &mut S, player: u128) -> Option<ItemStack> {
    let (item, count) = BACK.get_existing(store, Holder::Player(player)).ok()??.into_iter().flatten().next()?;
    item.to_stack(count)
}

/// Remembers what is on a player's back.
pub fn note(host: &dyn Host, player: u128, stack: Option<ItemStack>) {
    let mut all = WORN.lock().unwrap();
    match stack {
        // like an elytra on the chest, one that would break at the next wear does not glide
        Some(stack) => _ = all.insert(player, Wings { glides: host.max_damage(stack.item()).is_none_or(|most| most == 0 || stack.damage() + 1 < most), stack }),
        None => _ = all.remove(&player),
    }
}

fn glider(host: &dyn Host, stack: &ItemStack) -> bool {
    mod_api::ComponentId::new("minecraft:glider").is_some_and(|id| ItemResource::of(stack).value(host, &id).is_some())
}

fn set(host: &mut dyn ServerHost, player: u128, stack: Option<ItemStack>) -> bool {
    let done = BACK.set(host, Holder::Player(player), stack.iter().map(|s| Some((ItemResource::of(s), s.count()))).collect()).is_ok();
    if done {
        note(host, player, stack);
    }
    done
}

// ---- the server's side ----

pub fn asked(player: u128, stack: Vec<u8>) {
    JOBS.lock().unwrap().push((player, Job::Click(stack)));
}

/// A shift-click on wings in the inventory puts them on the back, when there are none.
pub fn clicked(event: &ContainerClickEvent<'_>, host: &dyn Host) -> Flow {
    let (Some(stack), 0, 1, 9..=44) = (event.clicked, event.window, event.mode, event.slot) else { return Flow::Continue };
    if !glider(host, stack) || WORN.lock().unwrap().contains_key(&event.player) {
        return Flow::Continue;
    }
    JOBS.lock().unwrap().push((event.player, Job::Put(event.slot as u32 % 36)));
    Flow::Cancel
}

pub fn left(player: u128) {
    JOBS.lock().unwrap().retain(|j| j.0 != player);
    WORN.lock().unwrap().remove(&player);
}

/// Stacks change only in the tick of the player's own world.
pub fn level_tick(host: &mut dyn ServerHost, level: LevelRef) {
    for p in host.players().server_players() {
        if p.entity().level(host) == Some(level) && !WORN.lock().unwrap().contains_key(&p.uuid()) {
            let stack = read(host, p.uuid());
            note(host, p.uuid(), stack);
        }
    }
    let jobs: Vec<_> = JOBS.lock().unwrap().extract_if(.., |j| host.player(j.0).is_none_or(|p| p.entity().level(host) == Some(level))).collect();
    for (player, job) in jobs {
        if let Some(p) = host.player(player) {
            work(host, level, p, job);
        }
    }
}

fn work(host: &mut dyn ServerHost, level: LevelRef, p: PlayerRef, job: Job) -> Option<()> {
    if p.is_spectator(host)? || !p.entity().is_alive(host)? {
        return None;
    }
    let me = p.uuid();
    let had = WORN.lock().unwrap().get(&me).map(|w| w.stack.clone());
    let new = match job {
        Job::Wear => {
            let stack = had?;
            let at = p.entity().position(host)?;
            let left = stack.hurt_and_break(host, level, 1, Some(p)).ok()?;
            if left.is_none() {
                level.play_sound(host, "minecraft:entity.item.break", at, SoundSource::Players, 0.8, 1.0);
            }
            set(host, me, left);
            return Some(());
        }
        Job::Put(slot) => {
            let stack = p.inventory_slots(host)?.into_iter().find(|s| s.0 == slot)?.1;
            if had.is_some() || !glider(host, &stack) {
                return None;
            }
            let rest = stack.clone().shrink(1);
            p.set_inventory_slot(host, slot, rest).ok()?;
            let split = stack.split(1);
            Some(split.taken?)
        }
        Job::Click(bytes) => {
            let creative = p.is_creative(host)?;
            let menu = p.container_menu(host);
            let cursor = if creative { state::unpack(&bytes).and_then(|s| s.into_iter().flatten().next()) } else { menu.and_then(|m| m.carried(host)).flatten() };
            match cursor {
                // shortcut: a stack of wings loses its rest, none of the game's stacks
                Some(stack) if glider(host, &stack) && stack.count() == 1 => {
                    if !creative {
                        menu?.discard_carried(host)?.then_some(())?;
                    }
                    Some(stack)
                }
                Some(_) => return None,
                None => {
                    had.as_ref()?;
                    None
                }
            }
        }
    };
    let sound = new.is_some();
    let at = p.entity().position(host)?;
    if !set(host, me, new.clone()) {
        let _ = p.give_stack(host, new?);
        return None;
    }
    if let Some(old) = had {
        let _ = p.give_stack(host, old);
    }
    if sound {
        level.play_sound(host, "minecraft:item.armor.equip_elytra", at, SoundSource::Players, 1.0, 1.0);
    }
    Some(())
}

pub fn died(host: &mut dyn ServerHost, event: &LivingDeathEvent<'_>) {
    if event.kind != "minecraft:player" {
        return;
    }
    let Some(p) = host.players().server_players().into_iter().find(|p| p.entity().id() == event.entity as u32) else { return };
    let Some(level) = p.entity().level(host) else { return };
    let Some(stack) = WORN.lock().unwrap().get(&p.uuid()).map(|w| w.stack.clone()) else { return };
    if level.game_rule(host, "minecraft:keep_inventory") == Ok(Some(GameRuleValue::Bool(true))) || !set(host, p.uuid(), None) {
        return;
    }
    if let Some(living) = host.living(p.entity()) {
        let _ = living.drop(host, stack, true, true);
    }
}

// ---- the inventory screen ----

/// Where the slot is, when the screen shows what the player wears.
fn place(host: &dyn ClientHost, screen: &ScreenView<'_>) -> Option<[f32; 4]> {
    let at = match screen.id {
        "inventory" if screen.menu.is_none() => [77.0, 44.0],
        "creative" if host.local_player()?.container_menu(host)?.inventory_type(host).as_deref() == Some("inventory") => [127.0, 20.0],
        _ => return None,
    };
    Some([screen.rect[0] + at[0], screen.rect[1] + at[1], 16.0, 16.0])
}

pub fn draw(host: &dyn ClientHost, g: &mut dyn DrawContext, screen: &ScreenView<'_>) {
    let Some([x, y, ..]) = place(host, screen) else { return };
    let (x, y) = (x - 1.0, y - 1.0);
    for (rect, color) in [([x, y, 18.0, 18.0], 0xFFFF_FFFF), ([x, y, 17.0, 17.0], 0xFF37_3737), ([x + 1.0, y + 1.0, 16.0, 16.0], 0xFF8B_8B8B)] {
        g.fill(rect, color);
    }
    let at = [x + 1.0, y + 1.0];
    match host.local_player().and_then(|p| WORN.lock().unwrap().get(&p.uuid()).map(|w| w.stack.clone())) {
        Some(stack) => _ = g.gui_draw_item_with(&stack, at, None),
        None => _ = g.sprite("jollymod:container/slot/elytra", [0.0, 0.0, 16.0, 16.0], [at[0], at[1], 16.0, 16.0], None),
    }
    if crate::ui::inside(screen.mouse, [at[0], at[1], 16.0, 16.0]) {
        g.fill([at[0], at[1], 16.0, 16.0], 0x80FF_FFFF);
    }
}

/// A click on the slot, which is not one of the game's.
pub fn press(host: &dyn ClientHost, screen: &ScreenView<'_>) -> Flow {
    if !place(host, screen).is_some_and(|at| crate::ui::inside(screen.mouse, at)) {
        return Flow::Continue;
    }
    PRESSED.store(true, std::sync::atomic::Ordering::Relaxed);
    Flow::Cancel
}

static PRESSED: std::sync::atomic::AtomicBool = std::sync::atomic::AtomicBool::new(false);

pub fn tick(host: &mut dyn ClientHost) {
    let Some(me) = host.local_player() else { return };
    let stack = read(host, me.uuid());
    note(host, me.uuid(), stack);
    if !PRESSED.swap(false, std::sync::atomic::Ordering::Relaxed) {
        return;
    }
    let mut cursor = None;
    if me.is_creative(host) == Some(true) {
        if let Some(menu) = me.container_menu(host) {
            cursor = menu.carried(host).flatten();
            if cursor.as_ref().is_some_and(|s| glider(host, s) && s.count() == 1) {
                menu.destroy_carried(host);
            }
        }
    }
    state::with(|s| s.out.push(Order::Back(state::pack(vec![cursor]))));
}
