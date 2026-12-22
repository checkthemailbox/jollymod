//! Jabba: he can be tamed, fights for his owner, wears and carries things, lays eggs and goes out to work (Jabba of the Fabric
//! version). The wolf he is made from only gives him its bond to an owner; the rest is here.
pub mod files;
pub mod goods;
pub mod job;
pub mod menu;
pub mod orders;
mod plan;
pub mod trips;

use crate::keys::{dice, particle};
use crate::sync::{ACT, Act};
use job::{Cx, Job, Phase};
use goods::Kind;
use mod_api::{
    AttachedItems, AttachmentCodec, AttachmentType, Compound, ENTITY_ITEMS, EntityPart, EntityRef, Flow, GeneralEntityTickEvent, GoalSpec, Holder, Host, ITEM_STACKS, ItemDrop, ItemKey, ItemResource,
    ItemStack, LevelRef, LivingDeathEvent, LivingDropsEvent, LivingIncomingDamageEvent, LivingRef, MenuReplace, MenuSlotPlace, MobCategory, MobRef, PermissionLevel, PlayerRef, Registrar, ResourceHandler, ServerHost, SoundSource,
    SpawnReason, StackList, Tag, Text, TicketController, Transaction,
};
use std::collections::HashMap;
use std::sync::{Mutex, OnceLock};

pub const ID: &str = "jollymod:jabba";
pub const STORAGE: usize = 27;
/// The slots for what he wears and holds: head, chest, legs, feet, weapon and tool. His pack comes after them.
pub const GEAR: usize = 6;
/// The game takes a menu's slots for full rows of nine, so three that nobody can use follow.
pub const SLOTS: usize = 36;
pub const WEAPON: usize = 4;
pub const TOOL: usize = 5;
const BITE: f32 = 3.0;
const SPIT_DAMAGE: f32 = 8.0;
const VOICE: f32 = 0.35;

pub static TICKETS: OnceLock<TicketController> = OnceLock::new();
static KEYS: OnceLock<Keys> = OnceLock::new();

struct Keys {
    apple: ItemKey,
    goggles: ItemKey,
    egg: ItemKey,
}

/// What he wears and holds, and his pack. It is not the game's own equipment: Horizon knows no attributes for the mobs of
/// mods, so armour would do nothing on him, and it complains about it every tick.
pub static PACK: AttachmentType<StackList<ItemResource>> =
    AttachmentType { namespace: "jollymod", name: "jabba_pack", default: Vec::new, codec: Some(ITEM_STACKS), copy_on_death: false, sync: true };
static MIND: AttachmentType<Compound> = AttachmentType {
    namespace: "jollymod", name: "jabba_mind", default: Compound::new, codec: Some(AttachmentCodec { encode: |c| Ok(c.clone()), decode: |c| Ok(c.clone()) }), copy_on_death: false, sync: false,
};

/// What his menu and his looks need to know of him.
#[derive(Clone, Copy, Default, PartialEq, Debug)]
pub struct State {
    pub kind: i32,
    pub phase: i32,
    pub away: i32,
    pub picked: i32,
    /// He knows a lit End portal.
    pub end: bool,
    pub sits: bool,
}

pub static STATE: AttachmentType<State> = AttachmentType {
    namespace: "jollymod",
    name: "jabba",
    default: State::default,
    codec: Some(AttachmentCodec {
        encode: |s| Ok([("all".into(), Tag::IntArray(vec![s.kind, s.phase, s.away, s.picked, s.end as i32 | (s.sits as i32) << 1]))].into()),
        decode: |c| match c.get(&"all".into()) {
            Some(Tag::IntArray(v)) if v.len() == 5 => Ok(State { kind: v[0], phase: v[1], away: v[2], picked: v[3], end: v[4] & 1 != 0, sits: v[4] & 2 != 0 }),
            _ => Err(mod_api::AttachmentError::Decode),
        },
    }),
    copy_on_death: false,
    sync: true,
};

/// What somebody wants of him, for his next tick: only then can his world be changed.
pub enum Ask {
    Click,
    Button(i32),
    Whistle,
    Fetch(String, u32),
    Build(String, Vec<u8>),
    Destroy(u128),
    Place([i32; 3], i32),
}

static ASKED: Mutex<Vec<(u32, u128, Ask)>> = Mutex::new(Vec::new());

pub fn ask(jabba: u32, player: u128, what: Ask) {
    ASKED.lock().unwrap().push((jabba, player, what));
}

/// Which Jabba's menu each player has open.
fn open() -> &'static Mutex<HashMap<u128, u32>> {
    static OPEN: OnceLock<Mutex<HashMap<u128, u32>>> = OnceLock::new();
    OPEN.get_or_init(Default::default)
}

/// To the Jabba whose menu a player has open.
pub fn ask_open(player: u128, what: Ask) {
    let jabba = open().lock().unwrap().get(&player).copied();
    if let Some(jabba) = jabba {
        ask(jabba, player, what);
    }
}

pub fn closed(player: u128) {
    open().lock().unwrap().remove(&player);
}

/// What the damage hook has to know, which cannot ask the game.
#[derive(Clone, Copy, Default)]
struct Fighter {
    busy: bool,
    hardy: bool,
    prey: Option<u32>,
    /// What his armour takes off a hit.
    armor: f32,
    tough: f32,
}

#[derive(Default)]
struct Mind {
    job: Job,
    sits: bool,
    /// Ticks to the next egg, in love, until he can be again, and to his next words.
    egg: i32,
    love: i32,
    tired: i32,
    talk: i32,
    /// Ticks until he spits and bites again, and that he still shows it.
    spit: i32,
    bite: i32,
    acting: i32,
    prey: Option<u32>,
    /// Which goals of the game he has now: none of his own while he is busy, and those of a wild or tame one.
    goals: Option<(bool, bool)>,
    hurt: bool,
    fighter: Fighter,
}

fn minds() -> &'static Mutex<HashMap<u128, Mind>> {
    static MINDS: OnceLock<Mutex<HashMap<u128, Mind>>> = OnceLock::new();
    MINDS.get_or_init(Default::default)
}

fn fighters() -> &'static Mutex<HashMap<u32, Fighter>> {
    static FIGHTERS: OnceLock<Mutex<HashMap<u32, Fighter>>> = OnceLock::new();
    FIGHTERS.get_or_init(Default::default)
}

pub fn register(r: &mut dyn Registrar) {
    goods::register(r);
    job::register(r);
    orders::register(r);
    let _ = TICKETS.set(r.register_ticket_controller("jabbas", false));
    let _ = KEYS.set(Keys { apple: r.item_key("jollymod:green_apple"), goggles: r.item_key("jollymod:jabba_goggles"), egg: r.item_key("jollymod:jabba_egg") });
    r.entity_part(ID, Part);
    r.menu_part(ID, menu::Menu);
    r.entity_capability_before_game(&ENTITY_ITEMS, ID, |_, e, ()| Some(Box::new(Bag(e)) as Box<dyn ResourceHandler<ItemResource>>));
}

pub fn stopped() {
    minds().lock().unwrap().clear();
    fighters().lock().unwrap().clear();
    open().lock().unwrap().clear();
    ASKED.lock().unwrap().clear();
    trips::stopped();
}

/// Forgets the fighters that are gone.
pub fn tick(host: &mut dyn ServerHost, time: u32) {
    trips::tick(host, time);
    if time % 20 == 0 {
        fighters().lock().unwrap().retain(|&id, _| host.entity(id).is_some());
        ASKED.lock().unwrap().retain(|a| host.entity(a.0).is_some());
    }
}

// ---------------------------------------------------------------- what he carries

/// His gear and his pack as one storage, for his menu.
struct Bag(EntityRef);

impl Bag {
    fn items(&self) -> AttachedItems {
        AttachedItems::new(&PACK, Holder::Entity(self.0.id()), SLOTS, 64, |_| true).unwrap()
    }
}

impl ResourceHandler<ItemResource> for Bag {
    fn size(&self, _: &mut dyn ServerHost) -> usize {
        SLOTS
    }

    fn resource(&self, host: &mut dyn ServerHost, index: usize) -> Option<ItemResource> {
        self.items().resource(host, index)
    }

    fn amount(&self, host: &mut dyn ServerHost, index: usize) -> u32 {
        self.items().amount(host, index)
    }

    fn capacity(&self, host: &mut dyn ServerHost, index: usize, resource: &ItemResource) -> u32 {
        if !fits(host, index, resource.as_stack()) {
            0
        } else if index < GEAR {
            1
        } else {
            self.items().capacity(host, index, resource)
        }
    }

    fn insert(&self, host: &mut dyn ServerHost, tx: &Transaction, index: usize, resource: &ItemResource, amount: u32) -> u32 {
        let room = self.capacity(host, index, resource).saturating_sub(self.amount(host, index));
        self.items().insert(host, tx, index, resource, amount.min(room))
    }

    fn extract(&self, host: &mut dyn ServerHost, tx: &Transaction, index: usize, resource: &ItemResource, amount: u32) -> u32 {
        self.items().extract(host, tx, index, resource, amount)
    }
}

pub fn item_in_tag(host: &dyn Host, item: ItemKey, tag: &str) -> bool {
    mod_api::Identifier::parse(tag).ok().and_then(|id| host.tags().key(&id)).is_some_and(|key| host.tags().is_in_tag(item, key) == Some(true))
}

fn component(host: &dyn Host, stack: &ItemStack, id: &str) -> Option<Tag> {
    ItemResource::of(stack).value(host, &mod_api::ComponentId::new(id)?)
}

/// What the attribute modifiers of an item add up to.
fn modifiers(host: &dyn Host, stack: &ItemStack, attribute: &str) -> f32 {
    let Some(Tag::List(all)) = component(host, stack, "minecraft:attribute_modifiers") else { return 0.0 };
    let is = |m: &&Tag| matches!(m.get("type"), Some(Tag::String(t)) if t.to_string_lossy() == attribute);
    all.iter().filter(is).map(|m| match m.get("amount") {
            Some(&Tag::Double(v)) => f64::from_bits(v) as f32,
            Some(&Tag::Float(v)) => f32::from_bits(v),
            Some(&Tag::Int(v)) => v as f32,
            _ => 0.0,
        })
        .sum()
}

/// Whether a stack may go into one of his slots.
pub fn fits(host: &dyn Host, slot: usize, stack: &ItemStack) -> bool {
    if slot >= GEAR {
        return slot < GEAR + STORAGE;
    }
    let is = |tag| item_in_tag(host, stack.item(), tag);
    let digger = is("minecraft:pickaxes") || is("minecraft:shovels");
    match slot {
        TOOL => digger || is("minecraft:axes"),
        WEAPON => !digger && !is("minecraft:hoes") && component(host, stack, "minecraft:weapon").is_some(),
        _ => component(host, stack, "minecraft:equippable").is_some_and(|wear| {
            let here = matches!(wear.get("slot"), Some(Tag::String(s)) if s.to_string_lossy() == ["head", "chest", "legs", "feet"][slot]);
            here && (wear.get("allowed_entities").is_none() || stack.item() == KEYS.get().unwrap().goggles)
        }),
    }
}

fn slots(host: &mut dyn ServerHost, e: EntityRef) -> Vec<Option<ItemStack>> {
    let mut all: Vec<_> = PACK.get(host, Holder::Entity(e.id())).unwrap_or_default().into_iter().map(|s| s.and_then(|(r, n)| r.to_stack(n))).collect();
    all.resize(GEAR + STORAGE, None);
    all
}

fn set_slots(host: &mut dyn ServerHost, e: EntityRef, all: Vec<Option<ItemStack>>) {
    let _ = PACK.set(host, Holder::Entity(e.id()), all.into_iter().map(|s| s.map(|s| (ItemResource::of(&s), s.count()))).collect());
}

pub fn gear(host: &mut dyn ServerHost, e: EntityRef, slot: usize) -> Option<ItemStack> {
    slots(host, e).swap_remove(slot)
}

pub fn set_gear(host: &mut dyn ServerHost, e: EntityRef, slot: usize, stack: Option<ItemStack>) {
    let mut all = slots(host, e);
    all[slot] = stack;
    set_slots(host, e, all);
}

pub fn pack(host: &mut dyn ServerHost, e: EntityRef) -> Vec<Option<ItemStack>> {
    slots(host, e).split_off(GEAR)
}

pub fn set_pack(host: &mut dyn ServerHost, e: EntityRef, pack: Vec<Option<ItemStack>>) {
    let mut all = slots(host, e);
    all.truncate(GEAR);
    all.extend(pack);
    set_slots(host, e, all);
}

/// Puts a stack into his pack. What does not fit comes back.
pub fn store(host: &mut dyn ServerHost, e: EntityRef, stack: ItemStack) -> Option<ItemStack> {
    let (kind, mut left) = (ItemResource::of(&stack), stack.count());
    let most = host.max_stack_size(stack.item()).unwrap_or(64).max(1);
    let mut all = pack(host, e);
    for empty in [false, true] {
        for slot in &mut all {
            let has = slot.as_ref().map_or(0, |s| s.count());
            if left > 0 && if empty { slot.is_none() } else { slot.as_ref().is_some_and(|s| kind.matches(s)) } && has < most {
                let now = left.min(most - has);
                *slot = kind.to_stack(has + now);
                left -= now;
            }
        }
    }
    set_pack(host, e, all);
    if left > 0 { kind.to_stack(left) } else { None }
}

pub fn sit(host: &mut dyn ServerHost, e: EntityRef, sits: bool) {
    e.merge_nbt(host, [("Sitting".into(), Tag::Byte(sits as i8))].into_iter().collect());
    if let Some(l) = host.living(e) {
        l.set_in_sitting_pose(host, sits);
    }
}

// ---------------------------------------------------------------- his life

fn load(host: &mut dyn ServerHost, e: EntityRef) -> Mind {
    let saved = MIND.get(host, Holder::Entity(e.id())).unwrap_or_default();
    let int = |key: &str| if let Some(&Tag::Int(v)) = saved.get(&key.into()) { Some(v) } else { None };
    Mind { job: Job::load(&saved), sits: int("sits") == Some(1), egg: int("egg").unwrap_or_else(until_egg), tired: int("tired").unwrap_or(0), talk: (dice() * 1200.0) as i32, ..Mind::default() }
}

fn keep(host: &mut dyn ServerHost, e: EntityRef, mind: &Mind) {
    let mut all = mind.job.save();
    for (key, value) in [("sits", mind.sits as i32), ("egg", mind.egg), ("tired", mind.tired)] {
        all.insert(key.into(), Tag::Int(value));
    }
    let _ = MIND.set(host, Holder::Entity(e.id()), all);
}

fn until_egg() -> i32 {
    6000 + (dice() * 6000.0) as i32
}

fn say(host: &mut dyn ServerHost, level: LevelRef, at: [f64; 3], what: &str, volume: f32) {
    level.play_sound(host, &format!("jollymod:jabba.{what}"), at, SoundSource::Neutral, volume, 0.9 + dice() as f32 * 0.2);
}

struct Part;

#[mod_api::horizon_part]
impl EntityPart for Part {
    fn general_entity_tick(&self, host: &mut dyn ServerHost, event: &mut GeneralEntityTickEvent<'_>) {
        let e = event.entity;
        let (Some(id), Some(level), Some(at), Some(living)) = (e.uuid(host), e.level(host), e.position(host), host.living(e)) else { return };
        if living.health(host).unwrap_or(0.0) <= 0.0 || e.is_alive(host) == Some(false) {
            return;
        }
        let known = minds().lock().unwrap().remove(&id);
        let mut mind = known.unwrap_or_else(|| load(host, e));
        let owner = living.owner(host);
        let dim = level.dimension().id(host).unwrap_or_default().to_string();
        let mut cx = Cx { e, level, dim, at, id, owner: owner.and_then(|o| host.player(o)), host };
        let asked: Vec<_> = ASKED.lock().unwrap().extract_if(.., |a| a.0 == e.id()).collect();
        for (_, player, what) in asked {
            if let Some(player) = cx.host.player(player) {
                answer(&mut cx, &mut mind, player, what);
            }
        }
        live(&mut cx, &mut mind);
        minds().lock().unwrap().insert(id, mind);
    }
}

fn live(cx: &mut Cx, mind: &mut Mind) {
    let (e, age) = (cx.e, cx.e.tick_count(cx.host).unwrap_or(0));
    let Some(living) = cx.living() else { return };
    let (tame, baby) = (living.is_tamed(cx.host) == Some(true), living.baby(cx.host) == Some(true));
    if mind.goals.is_none() {
        e.set_silent(cx.host, true); // his own voice is below, and quieter
        sit(cx.host, e, mind.sits);
    }
    let was_busy = mind.job.busy();
    let hardy = mind.job.hardy(&cx.dim.clone());
    let fights = tame && !hardy && (!mind.sits || was_busy) && fight(cx, mind, living);
    let goals = (was_busy || fights, tame);
    if mind.goals != Some(goals) {
        set_goals(cx.host, MobRef::new(e), goals);
        mind.goals = Some(goals);
    }
    if fights {
        cx.let_go();
    } else {
        mind.job.tick(cx);
    }
    if was_busy && !mind.job.busy() {
        mind.sits = cx.living().and_then(|l| l.is_in_sitting_pose(cx.host)).unwrap_or(false);
    }
    let armor = (age % 20 == 0).then(|| {
        let worn = slots(cx.host, e);
        ["minecraft:armor", "minecraft:armor_toughness"].map(|a| worn[..WEAPON].iter().flatten().map(|s| modifiers(cx.host, s, a)).sum())
    });
    let mut all = fighters().lock().unwrap();
    let me = all.entry(e.id()).or_default();
    (me.busy, me.hardy, me.prey) = (mind.job.busy(), hardy, mind.prey);
    if let Some([armor, tough]) = armor {
        (me.armor, me.tough) = (armor, tough);
    }
    drop(all);

    // his body
    if mind.acting > 0 {
        mind.acting -= 1;
        if mind.acting == 0 {
            act(cx.host, e, 0);
        }
    }
    mind.talk -= 1;
    if mind.talk <= 0 {
        mind.talk = 900 + (dice() * 600.0) as i32;
        say(cx.host, cx.level, cx.at, "ambient", VOICE);
    }
    let hurt = e.hurt_time(cx.host).unwrap_or(0) > 0;
    if hurt && !mind.hurt {
        say(cx.host, cx.level, cx.at, "hurt", VOICE);
    }
    mind.hurt = hurt;
    if age % 4 == 0 && e.on_ground(cx.host) == Some(true) && e.velocity(cx.host).is_some_and(|v| v[0].hypot(v[2]) > 0.02) {
        cx.level.send_particles(cx.host, &particle("item_slime"), None, [cx.at[0], cx.at[1] + 0.1, cx.at[2]], [0.3, 0.0, 0.3], 0.0, 1); // leaves slime behind
    }
    let (health, most) = (living.health(cx.host).unwrap_or(30.0), living.max_health(cx.host).unwrap_or(30.0));
    if tame && health < most && age % 40 == 0 && !eat_from_pack(cx.host, e, living) && age % 80 == 0 {
        living.heal(cx.host, 1.0);
    }
    mind.tired = (mind.tired - 1).max(0);
    if !baby {
        mind.egg -= 1;
        if mind.egg <= 0 {
            lay_egg(cx);
            mind.egg = until_egg();
        }
        if mind.love > 0 && !goals.0 {
            mind.love -= 1;
            court(cx, mind);
        }
    }
    if age % 20 != 0 {
        return;
    }
    close_far_menus(cx);
    let picked = mind.job.picked as i32;
    let now = State {
        kind: mind.job.kind as i32, phase: mind.job.phase as i32, away: mind.job.distance(cx.block(), &cx.dim), picked, end: trips::knows_end_portal(cx.host), sits: mind.sits,
    };
    let holder = Holder::Entity(e.id());
    if STATE.get(cx.host, holder).ok() != Some(now) {
        let _ = STATE.set(cx.host, holder, now);
    }
    if tame || mind.goals.is_some() {
        keep(cx.host, e, mind);
    }
    if let (true, Some(owner)) = (tame, living.owner(cx.host)) {
        remember(cx, mind, owner);
    }
}

fn remember(cx: &mut Cx, mind: &mut Mind, owner: u128) {
    let goggles = gear(cx.host, cx.e, 0).is_some_and(|s| s.item() == KEYS.get().unwrap().goggles);
    let now = trips::Seen {
        owner, name: cx.e.name(cx.host).unwrap_or_else(|| "Jabba".into()).chars().take(64).collect(), dim: cx.dim.clone(), at: cx.block(), doing: mind.job.doing(cx.host, mind.sits), goggles, working: mind.job.busy(),
    };
    trips::seen(cx.host, cx.id, now);
}

/// The game's own goals only when he has nothing to do: then he sits, follows his owner and strolls about like any pet.
fn set_goals(host: &mut dyn ServerHost, mob: MobRef, (busy, tame): (bool, bool)) {
    mob.reset_goals(host);
    let keep: &[&str] = if busy || !tame { &["float"] } else { &["float", "sit_when_ordered_to", "follow_owner"] };
    for goal in mob.goals(host).unwrap_or_default().iter().filter(|g| !keep.contains(&g.id)) {
        mob.remove_goal(host, goal.id);
    }
    for goal in mob.target_goals(host).unwrap_or_default() {
        mob.remove_target_goal(host, goal.id);
    }
    mob.set_target(host, None);
    if busy {
        mob.stop(host);
        return;
    }
    if !tame {
        mob.add_goal(host, 1, &GoalSpec::Panic { speed: 1.2, water_range: None });
    }
    mob.add_goal(host, 7, &GoalSpec::Tempt { speed: 0.8, items: vec!["jollymod:green_apple".into()], can_scare: false });
    mob.add_goal(host, 8, &GoalSpec::Stroll { speed: 0.8, interval: 120, water_avoiding: Some(0.001), swim: false, flying: false });
    mob.add_goal(host, 9, &GoalSpec::LookAtPlayer { range: 8.0, probability: 0.02, only_horizontal: false, mobs: false, only: None });
    mob.add_goal(host, 9, &GoalSpec::RandomLookAround);
}

fn act(host: &mut dyn ServerHost, e: EntityRef, what: i32) {
    let count = ACT.get(host, Holder::Entity(e.id())).map_or(0, |a| a.count) + 1;
    let _ = ACT.set(host, Holder::Entity(e.id()), Act { what, count });
}

fn nutrition(host: &dyn Host, stack: &ItemStack) -> Option<f32> {
    match component(host, stack, "minecraft:food")?.get("nutrition")? {
        Tag::Int(n) => Some(*n as f32),
        _ => None,
    }
}

fn eat_from_pack(host: &mut dyn ServerHost, e: EntityRef, living: LivingRef) -> bool {
    let mut all = pack(host, e);
    let Some((i, food)) = all.iter().enumerate().find_map(|(i, s)| Some((i, nutrition(host, s.as_ref()?)?))) else { return false };
    let stack = all[i].take().unwrap();
    let bowl = component(host, &stack, "minecraft:use_remainder").and_then(|r| if let Some(Tag::String(s)) = r.get("id") { goods::item(host, &s.to_string_lossy()) } else { None });
    all[i] = stack.shrink(1);
    set_pack(host, e, all);
    if let Some(left) = bowl.and_then(|b| store(host, e, ItemStack::of(b))) {
        let _ = e.spawn_at_location(host, left, 0.0);
    }
    living.heal(host, 2.0 * food);
    true
}

fn lay_egg(cx: &mut Cx) {
    let _ = cx.e.spawn_at_location(cx.host, ItemStack::of(KEYS.get().unwrap().egg), 0.0);
    cx.level.play_sound(cx.host, "minecraft:block.sniffer_egg.plop", cx.at, SoundSource::Neutral, VOICE, 0.8);
}

/// In love: to the nearest other one who is as well, and then there is an egg.
fn court(cx: &mut Cx, mind: &mut Mind) {
    if mind.love % 10 != 0 {
        return;
    }
    cx.level.send_particles(cx.host, &particle("heart"), None, [cx.at[0], cx.at[1] + 1.2, cx.at[2]], [0.4, 0.3, 0.4], 0.0, 1);
    let near = cx.level.entities_in(cx.host, cx.at.map(|v| v - 8.0), cx.at.map(|v| v + 8.0)).unwrap_or_default();
    for other in near.into_iter().filter(|&o| o != cx.e) {
        let (Some(id), Some(there)) = (other.uuid(cx.host), other.position(cx.host)) else { continue };
        let mut all = minds().lock().unwrap();
        let Some(love) = all.get_mut(&id).filter(|m| m.love > 0) else { continue };
        if (0..3).map(|k| (there[k] - cx.at[k]).powi(2)).sum::<f64>() > 9.0 {
            drop(all);
            MobRef::new(cx.e).move_to(cx.host, there, 0.8);
            return;
        }
        (love.love, love.tired, mind.love, mind.tired) = (0, 6000, 0, 6000);
        drop(all);
        return lay_egg(cx);
    }
}

// ---------------------------------------------------------------- fighting

/// Somebody he may attack: never a player, nor another pet of his owner.
fn may_attack(host: &dyn ServerHost, me: EntityRef, owner: Option<u128>, e: EntityRef) -> bool {
    e != me && e.is_alive(host) == Some(true) && host.living(e).is_some_and(|l| l.player(host).is_none() && (owner.is_none() || l.owner(host) != owner)) && e.kind(host).is_some_and(|k| ![crate::krampus::ID, crate::car::ID].contains(&k.id(host).as_str()))
}

/// Defends his owner and himself, and goes for monsters. True while he is at it.
fn fight(cx: &mut Cx, mind: &mut Mind, living: LivingRef) -> bool {
    (mind.spit, mind.bite) = (mind.spit - 1, mind.bite - 1);
    let (host, e, at) = (&mut *cx.host, cx.e, cx.at);
    let owner = living.owner(host);
    let range = if mind.job.busy() { 12.0 } else { 24.0 };
    let gap = |host: &dyn ServerHost, o: EntityRef| o.position(host).map_or(f64::MAX, |p| (0..3).map(|k| (p[k] - at[k]).powi(2)).sum::<f64>().sqrt());
    let valid = |host: &dyn ServerHost, o: EntityRef| o.level(host) == Some(cx.level) && gap(host, o) < range && may_attack(host, e, owner, o);
    if mind.prey.is_some_and(|p| host.entity(p).is_none_or(|p| !valid(host, p))) {
        mind.prey = None;
    }
    if mind.prey.is_none() && e.tick_count(host).unwrap_or(0) % 10 == 0 {
        let boss = cx.owner.and_then(|o| host.living(o.entity()));
        let owed = [living.last_attacker(host), boss.and_then(|b| b.last_attacker(host)), boss.and_then(|b| b.last_hurt_mob(host)).map(|h| h.0)];
        let mut found = owed.into_iter().flatten().find(|&o| valid(host, o));
        if found.is_none() {
            // not endermen or zombified piglins: those leave the owner alone until somebody starts it
            const NEUTRAL: [&str; 2] = ["minecraft:enderman", "minecraft:zombified_piglin"];
            let near = cx.level.entities_in(host, at.map(|v| v - range), at.map(|v| v + range)).unwrap_or_default();
            let hostile = near.into_iter().filter(|&o| o.classification(host) == Some(MobCategory::Monster) && valid(host, o) && o.kind(host).is_some_and(|k| !NEUTRAL.contains(&k.id(host).as_str())));
            found = hostile.filter(|&o| living.has_line_of_sight(host, o) == Some(true)).min_by(|&a, &b| gap(host, a).total_cmp(&gap(host, b)));
        }
        mind.prey = found.map(|o| o.id());
    }
    let Some(prey) = mind.prey.and_then(|p| host.entity(p)) else { return false };
    let Some(there) = prey.position(host) else { return false };
    let mob = MobRef::new(e);
    let away = gap(host, prey);
    let sees = living.has_line_of_sight(host, prey) == Some(true);
    let creeper = prey.kind(host).is_some_and(|k| k.id(host) == "minecraft:creeper");
    let close = gear(host, e, WEAPON).is_some() && !creeper;
    let reaches = away < 2.1; // `in_melee_range` never says yes for him
    mob.look_at(host, [there[0], there[1] + 0.8, there[2]]);
    if close && !reaches || !close && (away > 11.0 || !sees) {
        if mind.bite % 5 == 0 {
            mob.move_to(host, there, if close { 1.2 } else { 1.0 });
        }
    } else {
        mob.stop(host);
    }
    if close && reaches && sees && mind.bite <= 0 {
        mind.bite = 20;
        (mind.acting, _) = (12, act(host, e, 1));
        let weapon = gear(host, e, WEAPON);
        let blow = weapon.map_or(0.0, |w| {
            let plain = modifiers(host, &w, "minecraft:attack_damage");
            plain + ItemResource::of(&w).attack_damage_bonus(host, living, prey, BITE + plain).unwrap_or(0.0)
        });
        prey.hurt(host, "minecraft:mob_attack", BITE + blow, Some(e), Some(e));
    } else if sees && away < 12.0 && !(close && reaches) && mind.spit <= 0 {
        mind.spit = if close { 30 } else { 20 };
        (mind.acting, _) = (12, act(host, e, 1));
        spit(host, cx.level, cx.id, e, at, prey, there);
    }
    true
}

/// A llama's spit, which the damage hook makes his own.
fn spit(host: &mut dyn ServerHost, level: LevelRef, id: u128, e: EntityRef, at: [f64; 3], prey: EntityRef, there: [f64; 3]) {
    let (yaw, [wide, tall]) = (e.head_yaw(host).unwrap_or(0.0).to_radians() as f64, e.dimensions(host).unwrap_or([0.95, 1.6]));
    let mouth = [at[0] - yaw.sin() * wide * 0.7, at[1] + tall * 0.7, at[2] + yaw.cos() * wide * 0.7];
    let (x, z) = (there[0] - mouth[0], there[2] - mouth[2]);
    let y = there[1] + prey.dimensions(host).map_or(1.0, |d| d[1]) * 0.5 + x.hypot(z) * 0.12 - mouth[1];
    let far = (x * x + y * y + z * z).sqrt().max(1e-6) / 1.6;
    let owner: Vec<String> = (0..4).rev().map(|k| ((id >> (32 * k)) as i32).to_string()).collect();
    let line = format!(
        "summon minecraft:llama_spit {:.3} {:.3} {:.3} {{Motion:[{:.4}d,{:.4}d,{:.4}d],Owner:[I;{}]}}",
        mouth[0], mouth[1], mouth[2], x / far, y / far, z / far, owner.join(",")
    );
    e.run_command_silent(host, &line, PermissionLevel::Gamemasters);
    say(host, level, at, "spit", 0.3);
}

/// Damage to him, and by his spit. None if it is neither.
pub fn hurt(event: &mut LivingIncomingDamageEvent<'_>) -> Option<Flow> {
    let how = event.source.damage_type;
    let all = fighters().lock().unwrap();
    if matches!(how, "minecraft:spit" | "minecraft:thrown") {
        if let Some(jabba) = all.get(&(event.source.causing as u32)) {
            if jabba.prey != Some(event.entity as u32) {
                return Some(Flow::Cancel); // flies past players and the owner's pets
            }
            event.container.set_new_damage(SPIT_DAMAGE);
        }
    }
    if event.kind != ID {
        return None;
    }
    let me = all.get(&(event.entity as u32)).copied().unwrap_or_default();
    let how = how.strip_prefix("minecraft:").unwrap_or(how);
    let spared = how == "fall" || me.busy && how == "in_wall" || me.hardy && matches!(how, "lava" | "in_fire" | "on_fire" | "hot_floor" | "drown");
    if spared {
        return Some(Flow::Cancel); // he just goes splat
    }
    if how != "generic_kill" {
        let mut damage = event.container.new_damage();
        if matches!(how, "mob_attack" | "mob_attack_no_aggro" | "player_attack" | "arrow" | "trident" | "mob_projectile" | "fireball" | "unattributed_fireball" | "explosion" | "player_explosion" | "thorns" | "lava" | "in_fire" | "hot_floor" | "lightning_bolt" | "cactus" | "sweet_berry_bush" | "falling_block" | "falling_anvil" | "sting" | "spit" | "wind_charge" | "mace_smash" | "spear") {
            // shortcut: enchantments on his armour do not count, add them when Horizon knows attributes for mobs of mods
            damage *= 1.0 - (me.armor - damage / (2.0 + me.tough / 4.0)).clamp(me.armor * 0.2, 20.0) / 25.0;
        }
        event.container.set_new_damage(damage * 0.75);
    }
    Some(Flow::Continue)
}

/// What the dead ones carried, until the game asks what they drop.
static LEFT: Mutex<Vec<(u32, Vec<ItemStack>)>> = Mutex::new(Vec::new());

pub fn died(host: &mut dyn ServerHost, event: &LivingDeathEvent<'_>) {
    let Some(e) = host.entity(event.entity).filter(|_| event.kind == ID) else { return };
    let (Some(id), Some(level), Some(at), Some(living)) = (e.uuid(host), e.level(host), e.position(host), host.living(e)) else { return };
    let known = minds().lock().unwrap().remove(&id);
    let mut mind = known.unwrap_or_else(|| load(host, e));
    let things: Vec<ItemStack> = slots(host, e).into_iter().flatten().collect();
    set_slots(host, e, Vec::new());
    LEFT.lock().unwrap().push((event.entity, things));
    say(host, level, at, "death", VOICE);
    let owner = living.owner(host).and_then(|o| host.player(o));
    let dim = level.dimension().id(host).unwrap_or_default().to_string();
    let mut cx = Cx { e, level, dim, at, id, owner, host };
    if mind.job.active() {
        let [x, y, z] = cx.block();
        cx.tell(&format!("died at {x}, {y}, {z}. His things lie there."));
    }
    mind.job.end(&mut cx);
    mind.job.forget_builds(&mut cx);
    trips::gone(cx.host, id);
}

pub fn drops(event: &mut LivingDropsEvent<'_>, host: &dyn ServerHost) {
    let Some(at) = host.entity(event.entity).and_then(|e| e.position(host)) else { return };
    let left: Vec<_> = LEFT.lock().unwrap().extract_if(.., |l| l.0 == event.entity).collect();
    for stack in left.into_iter().flat_map(|l| l.1) {
        event.drops.push(ItemDrop::new(stack, [at[0], at[1] + 0.3, at[2]], [dice() * 0.2 - 0.1, 0.2, dice() * 0.2 - 0.1], 10));
    }
}

// ---------------------------------------------------------------- his owner

/// Whether the game should see to a click itself: leads, name tags and spawn eggs work on every animal.
pub fn leaves_alone(host: &dyn Host, stack: Option<&ItemStack>) -> bool {
    stack.is_some_and(|s| {
        let id = s.item().id(host);
        id == "minecraft:lead" || id == "minecraft:name_tag" || id.ends_with("_spawn_egg")
    })
}

pub fn leashed(host: &dyn Host, e: EntityRef) -> bool {
    e.leash_holder(host).is_some_and(|h| h != mod_api::LeashHolder::Unleashed)
}

fn answer(cx: &mut Cx, mind: &mut Mind, player: PlayerRef, what: Ask) {
    let Some(living) = cx.living() else { return };
    let mine = living.is_tamed(cx.host) == Some(true) && living.owner(cx.host) == Some(player.uuid());
    let near = player.entity().level(cx.host) == Some(cx.level) && player.entity().position(cx.host).is_some_and(|p| (0..3).map(|k| (p[k] - cx.at[k]).powi(2)).sum::<f64>() < 64.0 * 64.0);
    let result = match what {
        Ask::Click => return clicked(cx, mind, player, living, mine),
        _ if !mine => return,
        Ask::Whistle => {
            if mind.job.phase != Phase::Building {
                mind.job.recall(cx, "heard you."); // Home in his screen stops him there
            }
            return;
        }
        _ if !near => return,
        Ask::Button(0) => {
            mind.job.recall(cx, "stops working.");
            return;
        }
        Ask::Button(b) if (10..10 + goods::PICKS as i32).contains(&b) => {
            if !mind.job.active() {
                mind.job.picked ^= 1 << (b - 10);
            }
            Err(String::new())
        }
        Ask::Button(b) if b == Kind::Build as i32 => {
            if let Some((name, size)) = mind.job.to_place(cx) {
                orders::place(cx.host, player, cx.e.id(), name, size);
            }
            return;
        }
        Ask::Button(b) if b == Kind::Destroy as i32 => return orders::builds(cx.host, player, &mind.job.builds, &cx.dim),
        Ask::Button(b @ 1..=3) => mind.job.begin(cx, Kind::ALL[b as usize]),
        Ask::Button(_) => return,
        Ask::Fetch(item, count) => mind.job.fetch(cx, &item, count),
        Ask::Build(name, file) => mind.job.build(cx, &name, &file),
        Ask::Destroy(build) => mind.job.destroy(cx, player, build),
        Ask::Place(corner, turn) => mind.job.place(cx, player, corner, turn),
    };
    match result {
        Ok(()) => {
            mind.sits = false;
            cx.host.close_menu(player.uuid());
            remember(cx, mind, player.uuid());
        }
        Err(problem) if !problem.is_empty() => {
            let _ = player.tell(cx.host, Text::literal(&problem));
        }
        Err(_) => {}
    }
    let picked = mind.job.picked as i32;
    let holder = Holder::Entity(cx.e.id());
    let now = State { picked, kind: mind.job.kind as i32, phase: mind.job.phase as i32, sits: mind.sits, ..STATE.get(cx.host, holder).unwrap_or_default() };
    let _ = STATE.set(cx.host, holder, now);
    keep(cx.host, cx.e, mind);
}

fn clicked(cx: &mut Cx, mind: &mut Mind, player: PlayerRef, living: LivingRef, mine: bool) {
    let keys = KEYS.get().unwrap();
    let held = crate::items::held(cx.host, player);
    let tame = living.is_tamed(cx.host) == Some(true);
    if mine && player.is_secondary_use_active(cx.host) == Some(true) {
        return open_menu(cx, mind, player);
    }
    let holds = |key| held.as_ref().is_some_and(|s| s.item() == key);
    if mine && holds(keys.goggles) && gear(cx.host, cx.e, 0).is_none() {
        set_gear(cx.host, cx.e, 0, Some(ItemStack::of(keys.goggles)));
        return crate::items::use_one(cx.host, player);
    }
    if !tame {
        if !holds(keys.apple) {
            return;
        }
        if trips::has(cx.host, player.uuid()) {
            let _ = player.action_bar(cx.host, Text::literal("You already have a Jabba, and nobody can have two."));
            return;
        }
        crate::items::use_one(cx.host, player);
        munch(cx);
        let tamed = dice() < 1.0 / 3.0;
        if tamed {
            tame_to(cx.host, cx.e, living, player.uuid());
            (mind.sits, mind.goals) = (false, None);
            remember(cx, mind, player.uuid());
            keep(cx.host, cx.e, mind);
        }
        cx.e.broadcast_event(cx.host, if tamed { 7 } else { 6 }); // hearts or smoke
        return;
    }
    if let Some(food) = held.as_ref().and_then(|s| nutrition(cx.host, s)).filter(|_| living.health(cx.host) < living.max_health(cx.host)) {
        crate::items::use_one(cx.host, player); // he eats anything
        munch(cx);
        living.heal(cx.host, 2.0 * food);
        return;
    }
    if holds(keys.apple) && living.baby(cx.host) != Some(true) && mind.tired == 0 && mind.love == 0 {
        crate::items::use_one(cx.host, player);
        munch(cx);
        mind.love = 600;
        return;
    }
    if mine && !mind.job.busy() {
        mind.sits = !mind.sits;
        mind.prey = None;
        MobRef::new(cx.e).stop(cx.host);
        sit(cx.host, cx.e, mind.sits);
        let holder = Holder::Entity(cx.e.id());
        let now = State { sits: mind.sits, ..STATE.get(cx.host, holder).unwrap_or_default() };
        let _ = STATE.set(cx.host, holder, now);
    }
}

fn munch(cx: &mut Cx) {
    cx.level.play_sound(cx.host, "minecraft:entity.generic.eat", cx.at, SoundSource::Neutral, 0.6, 0.9);
}

fn tame_to(host: &mut dyn ServerHost, e: EntityRef, living: LivingRef, owner: u128) {
    let id = Tag::IntArray((0..4).rev().map(|k| (owner >> (32 * k)) as i32).collect());
    e.merge_nbt(host, [("Owner".into(), id)].into_iter().collect());
    living.set_tamed(host, true);
    // a tame wolf's would be other numbers
    for (attribute, base) in [("minecraft:max_health", 30.0), ("minecraft:step_height", 1.1), ("minecraft:follow_range", 24.0)] {
        living.set_attribute_base(host, attribute, base);
    }
    MobRef::new(e).set_persistence_required(host);
}

fn open_menu(cx: &mut Cx, mind: &Mind, player: PlayerRef) {
    let title = Text::literal(&cx.e.name(cx.host).unwrap_or_else(|| "Jabba".into()));
    let holder = Holder::Entity(cx.e.id());
    let now = State {
        kind: mind.job.kind as i32, phase: mind.job.phase as i32, away: mind.job.distance(cx.block(), &cx.dim), picked: mind.job.picked as i32, end: trips::knows_end_portal(cx.host), sits: mind.sits,
    };
    let _ = STATE.set(cx.host, holder, now);
    let Some(menu) = cx.host.menu_keys().into_iter().find(|k| k.id(cx.host) == ID) else { return };
    let Ok(Some(window)) = player.open_mod_menu(cx.host, menu, title, cx.e.id().to_be_bytes().to_vec(), None, MenuReplace::CloseFirst) else { return };
    let slots = (0..SLOTS).map(|slot| MenuSlotPlace::EntityItems { entity: cx.e, slot }).collect();
    if player.back_mod_menu_slots(cx.host, window, slots).is_err() {
        cx.host.close_menu(player.uuid());
        return;
    }
    open().lock().unwrap().insert(player.uuid(), cx.e.id());
}

fn close_far_menus(cx: &mut Cx) {
    let mine: Vec<u128> = open().lock().unwrap().iter().filter(|o| *o.1 == cx.e.id()).map(|o| *o.0).collect();
    for player in mine {
        let Some(p) = cx.host.player(player) else {
            closed(player);
            continue;
        };
        let near = p.entity().level(cx.host) == Some(cx.level) && p.entity().distance_to_sqr(cx.host, cx.at).is_some_and(|d| d < 64.0);
        if !near {
            cx.host.close_menu(p.uuid());
            closed(player);
        }
    }
}

/// An egg used on the ground hatches a little Jabba that never grows up.
pub fn hatch(host: &mut dyn ServerHost, level: LevelRef, at: [f64; 3]) -> bool {
    let Some(little) = level.spawn_mob(host, ID, at, SpawnReason::SpawnItemUse) else { return false };
    MobRef::new(little).set_baby(host, true);
    little.merge_nbt(host, [("AgeLocked".into(), Tag::Byte(1))].into_iter().collect());
    level.play_sound(host, "minecraft:block.sniffer_egg.hatch", at, SoundSource::Neutral, 1.0, 1.2);
    true
}

/// What a player's Jabba wears, holds and carries, for the phone; or why that is not known.
pub fn bag(host: &mut dyn ServerHost, owner: PlayerRef, id: u128) -> Result<(f32, f32, Vec<Option<ItemStack>>), &'static str> {
    let Some(e) = owner.entity().level(host).and_then(|l| l.entity_by_uuid(host, mod_api::EntityUuid(id))) else { return Err(trips::wake(host, owner, id)) };
    let living = host.living(e).filter(|l| l.owner(host) == Some(owner.uuid()) && e.is_alive(host) == Some(true)).ok_or("He is gone.")?;
    let items = slots(host, e);
    Ok((living.health(host).unwrap_or(0.0), living.max_health(host).unwrap_or(0.0), items))
}

/// The Jabba whose goggles a player looks through on the phone; or why that is not possible.
pub fn eyes(host: &mut dyn ServerHost, owner: PlayerRef, id: u128) -> Result<EntityRef, &'static str> {
    let me = owner.entity();
    if me.is_alive(host) != Some(true) || me.on_ground(host) != Some(true) || me.is_passenger(host) == Some(true) {
        return Err("Stand on the ground first.");
    }
    let Some(e) = me.level(host).and_then(|l| l.entity_by_uuid(host, mod_api::EntityUuid(id))) else { return Err(trips::wake(host, owner, id)) };
    host.living(e).filter(|l| l.owner(host) == Some(owner.uuid()) && e.is_alive(host) == Some(true)).ok_or("He is gone.")?;
    if gear(host, e, 0).is_some_and(|s| s.item() == KEYS.get().unwrap().goggles) { Ok(e) } else { Err("He is not wearing his goggles.") }
}
