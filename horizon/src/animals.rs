//! What the peaceful mobs do of themselves: the elves and their presents, the duck and its graphics card, and the animals,
//! which follow their food and have young (Elf, Duck and ChristmasAnimal of the Fabric version). The game only lets a mod
//! copy a few vanilla mobs, none of them an animal that breeds, so breeding is done here.
use crate::christmas;
use crate::items;
use crate::keys::{dice, particle};
use mod_api::{
    AttachmentCodec, AttachmentError, AttachmentType, EntityInteractEvent, EntityPart, EntityRef, EquipmentSlot, GeneralEntityTickEvent, GoalSpec, Hand, Holder, HostSide, InteractionResult, ItemDrop,
    ItemStack, LevelRef, LivingDropsEvent, MobRef, PlayerRef, Registrar, ServerHost, SoundSource, SpawnReason, Tag, Text,
};

const SEEDS: [&str; 6] = ["wheat_seeds", "melon_seeds", "pumpkin_seeds", "beetroot_seeds", "torchflower_seeds", "pitcher_pod"];
/// Each animal and what it eats.
const ANIMALS: [(&str, &[&str]); 10] = [
    ("duck", &SEEDS), ("penguin", &["cod"]), ("reindeer", &["wheat"]), ("christmas_hedgehog", &["sweet_berries"]), ("candy_cane_walrus", &["salmon"]), ("snow_elk", &["wheat"]),
    ("bone_hog", &["rotten_flesh"]), ("lantern_deer", &["brown_mushroom"]), ("glow_beetle", &["amethyst_shard"]), ("cinder_ram", &["charcoal"]),
];
const ELVES_PER_VILLAGE: usize = 3;
const LOVE: i32 = 600;
const REST: i32 = 6000;
const CARD: &str = "jollymod:radeon_rx_9070_xt";

/// What an animal remembers. Not saved: after a restart it may breed again at once.
#[derive(Clone, Copy, Default)]
struct Mind {
    settled: bool,
    love: i32,
    rest: i32,
}

static MIND: AttachmentType<Mind> = AttachmentType { namespace: "jollymod", name: "animal", default: Mind::default, codec: None, copy_on_death: false, sync: false };

fn number(c: &mod_api::Compound, key: &str) -> Result<i32, AttachmentError> {
    if let Some(&Tag::Int(v)) = c.get(&key.into()) { Ok(v) } else { Err(AttachmentError::Decode) }
}

/// Whether a duck carries its card. The clients see it.
pub static HAS_CARD: AttachmentType<bool> = AttachmentType {
    namespace: "jollymod",
    name: "duck_card",
    default: || true,
    codec: Some(AttachmentCodec { encode: |&v| Ok([("card".into(), Tag::Int(v as i32))].into()), decode: |c| Ok(number(c, "card")? != 0) }),
    copy_on_death: false,
    sync: true,
};

/// Ticks until a duck has a new card, and until its next egg (0: not decided yet).
static DUCK: AttachmentType<[i32; 2]> = AttachmentType {
    namespace: "jollymod",
    name: "duck",
    default: || [0; 2],
    codec: Some(AttachmentCodec { encode: |v| Ok([("card".into(), Tag::Int(v[0])), ("egg".into(), Tag::Int(v[1]))].into()), decode: |c| Ok([number(c, "card")?, number(c, "egg")?]) }),
    copy_on_death: false,
    sync: false,
};

/// The day on which an elf last gave a player something.
static GIFT_DAY: AttachmentType<i32> = AttachmentType {
    namespace: "jollymod",
    name: "elf_gift_day",
    default: || -1,
    codec: Some(AttachmentCodec { encode: |&v| Ok([("day".into(), Tag::Int(v))].into()), decode: |c| number(c, "day") }),
    copy_on_death: true,
    sync: false,
};

pub fn register(r: &mut dyn Registrar) {
    for (name, food) in ANIMALS {
        r.entity_part(&format!("jollymod:{name}"), Animal { food });
    }
    r.entity_part("jollymod:elf", Elf);
}

fn food_of(kind: &str) -> Option<&'static [&'static str]> {
    let name = kind.strip_prefix("jollymod:")?;
    ANIMALS.iter().find(|a| a.0 == name).map(|a| a.1)
}

/// Its own goals instead of those of the mob it copies.
fn settle(host: &mut dyn ServerHost, mob: MobRef, panic: f64, stroll: f64, food: Option<&[&str]>) {
    for goal in mob.goals(host).unwrap_or_default().iter().filter(|g| g.id != "float") {
        mob.remove_goal(host, goal.id);
    }
    mob.add_goal(host, 0, &GoalSpec::Float);
    mob.add_goal(host, 1, &GoalSpec::Panic { speed: panic, water_range: None });
    if let Some(food) = food {
        mob.add_goal(host, 3, &GoalSpec::Tempt { speed: 1.1, items: food.iter().map(|f| format!("minecraft:{f}")).collect(), can_scare: false });
    }
    mob.add_goal(host, 5, &GoalSpec::Stroll { speed: stroll, interval: 120, water_avoiding: Some(0.001), swim: false, flying: false });
    mob.add_goal(host, 6, &GoalSpec::LookAtPlayer { range: 7.0, probability: 0.02, only_horizontal: false, mobs: false, only: None });
    mob.add_goal(host, 7, &GoalSpec::RandomLookAround);
}

struct Animal {
    food: &'static [&'static str],
}

#[mod_api::horizon_part]
impl EntityPart for Animal {
    fn general_entity_tick(&self, host: &mut dyn ServerHost, event: &mut GeneralEntityTickEvent<'_>) {
        let (e, holder) = (event.entity, Holder::Entity(event.entity.id()));
        let (Ok(mut mind), Some(living)) = (MIND.get(host, holder), host.living(e)) else { return };
        if living.health(host).unwrap_or(0.0) <= 0.0 {
            return;
        }
        let before = (mind.love, mind.rest, mind.settled);
        let baby = living.baby(host) == Some(true);
        if !mind.settled {
            mind.settled = true;
            settle(host, MobRef::new(e), 1.45, 1.0, Some(self.food));
        }
        if event.kind == "jollymod:duck" {
            duck(host, e, baby);
        }
        (mind.love, mind.rest) = ((mind.love - 1).max(0), (mind.rest - 1).max(0));
        if mind.love > 0 {
            court(host, e, event.kind, &mut mind);
        } else if baby && (e.id() as i64 + host.players().server_players().len() as i64 + mind.rest as i64) % 2 == 0 && dice() < 0.05 {
            follow(host, e, event.kind);
        }
        if before != (mind.love, mind.rest, mind.settled) {
            let _ = MIND.set(host, holder, mind);
        }
    }
}

fn same_kind(host: &dyn ServerHost, level: LevelRef, e: EntityRef, kind: &str, within: f64) -> Vec<(f64, EntityRef, [f64; 3])> {
    let Some(at) = e.position(host) else { return Vec::new() };
    let all = level.entities_in(host, at.map(|v| v - within), at.map(|v| v + within)).unwrap_or_default();
    let mut near: Vec<_> = all
        .into_iter()
        .filter(|&o| o != e && o.kind(host).is_some_and(|k| k.id(host) == kind))
        .filter_map(|o| o.position(host).map(|there| ((0..3).map(|k| (there[k] - at[k]).powi(2)).sum::<f64>().sqrt(), o, there)))
        .collect();
    near.sort_by(|a, b| a.0.total_cmp(&b.0));
    near
}

/// Goes to another one in love; the two have a young one.
fn court(host: &mut dyn ServerHost, e: EntityRef, kind: &str, mind: &mut Mind) {
    let (Some(level), Some(at)) = (e.level(host), e.position(host)) else { return };
    if mind.love % 10 == 0 {
        level.send_particles(host, &particle("heart"), None, [at[0], at[1] + 0.9, at[2]], [0.3; 3], 0.0, 1);
    }
    if mind.love % 10 != 5 {
        return;
    }
    let ready = |host: &mut dyn ServerHost, o: EntityRef| MIND.get_existing(host, Holder::Entity(o.id())).ok().flatten().is_some_and(|m| m.love > 0);
    let Some((far, other, there)) = same_kind(host, level, e, kind, 8.0).into_iter().find(|o| ready(host, o.1)) else { return };
    if far > 2.5 {
        MobRef::new(e).move_to(host, there, 1.0);
        return;
    }
    let tired = Mind { settled: true, love: 0, rest: REST };
    *mind = tired;
    let _ = MIND.set(host, Holder::Entity(other.id()), tired);
    let Some(young) = level.spawn_mob(host, kind, at, SpawnReason::Breeding) else { return };
    MobRef::new(young).set_baby(host, true);
    if kind == "jollymod:duck" {
        // ducklings are born without a card and grow one later
        let _ = HAS_CARD.set(host, Holder::Entity(young.id()), false);
        let _ = DUCK.set(host, Holder::Entity(young.id()), [24000, 0]);
    }
    level.award_experience(host, at[0], at[1], at[2], 1 + (dice() * 7.0) as u32);
}

/// A young one keeps near a grown one.
fn follow(host: &mut dyn ServerHost, e: EntityRef, kind: &str) {
    let Some(level) = e.level(host) else { return };
    let grown = |host: &dyn ServerHost, o: EntityRef| host.living(o).and_then(|l| l.baby(host)) == Some(false);
    if let Some((far, _, there)) = same_kind(host, level, e, kind, 8.0).into_iter().find(|o| grown(host, o.1)) {
        if far > 3.0 {
            MobRef::new(e).move_to(host, there, 1.1);
        }
    }
}

/// Every 5 to 10 minutes an egg, and as long for a new card.
fn duck(host: &mut dyn ServerHost, e: EntityRef, baby: bool) {
    let holder = Holder::Entity(e.id());
    let some_time = || 6000 + (dice() * 6000.0) as i32;
    let Ok([mut card, mut egg]) = DUCK.get(host, holder) else { return };
    if HAS_CARD.get(host, holder) == Ok(false) {
        card -= 1;
        if card <= 0 {
            let _ = HAS_CARD.set(host, holder, true);
        }
    }
    if egg == 0 {
        egg = some_time();
    } else if !baby {
        egg -= 1;
        if egg == 0 {
            egg = some_time();
            if let Some(stack) = items::item("minecraft:egg").and_then(|i| ItemStack::new(i, 1)) {
                let _ = e.spawn_at_location(host, stack, 0.0);
            }
            e.play_sound(host, "minecraft:entity.chicken.egg", 1.0, 0.8 + dice() as f32 * 0.4);
        }
    }
    let _ = DUCK.set(host, holder, [card, egg]);
}

fn acting(host: &dyn ServerHost, event: &EntityInteractEvent<'_>) -> Option<(PlayerRef, EntityRef)> {
    Some((host.players().acting_player()?, host.entity(event.entity as u32)?))
}

/// A right-click on an elf or an animal. None if it is nothing to them.
pub fn clicked(host: &mut HostSide<'_>, event: &EntityInteractEvent<'_>) -> Option<InteractionResult> {
    if event.kind == "jollymod:elf" {
        if let (HostSide::Server(host), Hand::Main) = (host, event.hand) {
            if let Some((p, elf)) = acting(&**host, event) {
                gift(&mut **host, p, elf);
            }
        }
        return Some(InteractionResult::Success);
    }
    let food = food_of(event.kind)?;
    let Some(stack) = event.stack else {
        if event.kind == "jollymod:duck" && event.hand == Hand::Main {
            if let HostSide::Server(host) = host {
                if let Some((p, duck)) = acting(&**host, event) {
                    take_card(&mut **host, p, duck);
                }
            }
            return Some(InteractionResult::Success);
        }
        return None;
    };
    let id = match host {
        HostSide::Server(host) => stack.item().id(&**host),
        HostSide::Client(host) => stack.item().id(&**host),
    };
    if !id.strip_prefix("minecraft:").is_some_and(|i| food.contains(&i)) {
        return None;
    }
    if let HostSide::Server(host) = host {
        let (p, e) = acting(&**host, event)?;
        feed(&mut **host, p, e, stack, event.hand);
    }
    Some(InteractionResult::Success)
}

fn feed(host: &mut dyn ServerHost, p: PlayerRef, e: EntityRef, stack: &ItemStack, hand: Hand) {
    let holder = Holder::Entity(e.id());
    let (Ok(mut mind), Some(living)) = (MIND.get(host, holder), host.living(e)) else { return };
    if living.baby(host) == Some(true) {
        // a tenth of the time that it has left to grow
        let Some(&Tag::Int(age)) = e.nbt(host).as_ref().and_then(|n| n.get(&"Age".into())) else { return };
        e.merge_nbt(host, [("Age".into(), Tag::Int(age - age / 10))].into());
    } else if mind.love == 0 && mind.rest == 0 {
        mind.love = LOVE;
        let _ = MIND.set(host, holder, mind);
    } else {
        return;
    }
    e.play_sound(host, "minecraft:entity.generic.eat", 0.6, 1.2);
    if p.is_creative(host) != Some(true) {
        if let Some(me) = host.living(p.entity()) {
            let slot = if hand == Hand::Main { EquipmentSlot::MainHand } else { EquipmentSlot::OffHand };
            let _ = me.set_equipment(host, slot, stack.clone().shrink(1));
        }
    }
}

fn take_card(host: &mut dyn ServerHost, p: PlayerRef, duck: EntityRef) {
    let holder = Holder::Entity(duck.id());
    if HAS_CARD.get(host, holder) != Ok(true) {
        return;
    }
    let Some(card) = items::item(CARD).and_then(|i| ItemStack::new(i, 1)) else { return };
    let egg = DUCK.get(host, holder).map_or(0, |d| d[1]);
    let _ = HAS_CARD.set(host, holder, false);
    let _ = DUCK.set(host, holder, [6000 + (dice() * 6000.0) as i32, egg]);
    christmas::hand_over(host, p, card);
    duck.play_sound(host, "minecraft:entity.item.pickup", 0.8, 1.0);
    duck.play_sound(host, "jollymod:duck.hurt", 0.8, 1.0);
}

/// A duck that dies with its card leaves it.
pub fn drops(event: &mut LivingDropsEvent<'_>, host: &mut dyn ServerHost) {
    if event.kind != "jollymod:duck" || HAS_CARD.get(host, Holder::Entity(event.entity)) != Ok(true) {
        return;
    }
    let at = host.entity(event.entity).and_then(|e| e.position(host));
    if let (Some(at), Some(stack)) = (at, items::item(CARD).and_then(|i| ItemStack::new(i, 1))) {
        event.drops.push(ItemDrop::new(stack, at, [0.0, 0.2, 0.0], 10));
    }
}

// ---- elves

struct Elf;

#[mod_api::horizon_part]
impl EntityPart for Elf {
    fn general_entity_tick(&self, host: &mut dyn ServerHost, event: &mut GeneralEntityTickEvent<'_>) {
        let (e, holder) = (event.entity, Holder::Entity(event.entity.id()));
        if MIND.get(host, holder).is_ok_and(|m| !m.settled) {
            settle(host, MobRef::new(e), 1.3, 0.6, None);
            MobRef::new(e).set_persistence_required(host);
            let _ = MIND.set(host, holder, Mind { settled: true, ..Default::default() });
        }
        if dice() < 1.0 / 2400.0 {
            e.play_sound(host, "jollymod:elf.sing", 1.0, 1.0);
        }
    }
}

fn gift(host: &mut dyn ServerHost, p: PlayerRef, elf: EntityRef) {
    let holder = Holder::Player(p.uuid());
    let Some(day) = host.level("minecraft:overworld").and_then(|l| l.clock_time(host)).map(|t| t.div_euclid(24000) as i32) else { return };
    if GIFT_DAY.get(host, holder).is_ok_and(|last| last >= day) {
        let _ = p.action_bar(host, Text::literal("The elf already gave you a present today."));
        elf.play_sound(host, "jollymod:elf.ambient", 1.0, 1.0);
        return;
    }
    let Some(present) = christmas::present() else { return };
    let _ = GIFT_DAY.set(host, holder, day);
    christmas::hand_over(host, p, present);
    let _ = p.action_bar(host, Text::literal("🎁 The elf gives you a present!"));
    elf.play_sound(host, "jollymod:elf.gift", 0.8, 1.0);
    elf.play_sound(host, "jollymod:elf.laugh", 1.0, 1.0);
}

/// Every 20 seconds villages with a player in them get elves, next to a villager.
pub fn level_tick(host: &mut dyn ServerHost, level: LevelRef, ticks: u32) {
    if ticks % 400 != 7 || host.level("minecraft:overworld") != Some(level) {
        return;
    }
    for p in host.players().server_players() {
        let Some(at) = p.entity().position(host).filter(|_| p.entity().level(host) == Some(level) && p.is_spectator(host) != Some(true)) else { continue };
        if level.is_village(host, at.map(|v| v.floor() as i32)) != Ok(true) {
            continue;
        }
        let reach = [48.0, 16.0, 48.0];
        let all = level.entities_in(host, std::array::from_fn(|k| at[k] - reach[k]), std::array::from_fn(|k| at[k] + reach[k])).unwrap_or_default();
        let of = |host: &dyn ServerHost, kind: &str| all.iter().copied().filter(|e| e.kind(host).is_some_and(|k| k.id(host) == kind)).collect::<Vec<_>>();
        let villagers = of(host, "minecraft:villager");
        if villagers.is_empty() || of(host, "jollymod:elf").len() >= ELVES_PER_VILLAGE {
            continue;
        }
        let near = villagers[(dice() * villagers.len() as f64) as usize % villagers.len()];
        let Some(home) = near.position(host) else { continue };
        if let Some(elf) = level.spawn_mob(host, "jollymod:elf", home, SpawnReason::Event) {
            MobRef::new(elf).restrict_to(host, home.map(|v| v.floor() as i32), 32); // stays in the village
            level.play_sound(host, "jollymod:elf.laugh", home, SoundSource::Neutral, 1.0, 1.0);
        }
    }
}
