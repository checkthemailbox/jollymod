//! The server's side of the phones: passes messages on, tells each phone who is online and where its owner's Jabbas are, and
//! looks after the pockets (PhoneServer, Pockets and JabbaCam of the Fabric version).
use super::net::{self, Contact, Jabba, MAX_PHOTO, News, Order};
use super::state;
use crate::{clock, jabba, roadside, tpa};
use mod_api::{
    AttachmentCodec, AttachmentError, AttachmentType, ChunkPos, GameRuleValue, Hand, Holder, ITEM_STACKS, ItemResource, ItemStack, LevelRef, LivingDeathEvent, PlayerRef, ServerHost, SoundSource, StackList,
    Tag, VarInt, VarLong,
};
use std::collections::HashMap;
use std::sync::{LazyLock, Mutex};

/// What a player has in the left and the right pocket.
pub static POCKETS: AttachmentType<StackList<ItemResource>> =
    AttachmentType { namespace: "jollymod", name: "pockets", default: Vec::new, codec: Some(ITEM_STACKS), copy_on_death: true, sync: true };
/// The phone is in the player's hand.
pub static OUT: AttachmentType<bool> = AttachmentType {
    namespace: "jollymod",
    name: "phone_out",
    default: || false,
    codec: Some(AttachmentCodec {
        encode: |out| Ok([("out".into(), Tag::Byte(*out as i8))].into()),
        decode: |c| if let Some(Tag::Byte(b)) = c.get(&"out".into()) { Ok(*b != 0) } else { Err(AttachmentError::Decode) },
    }),
    copy_on_death: false,
    sync: true,
};

#[derive(Default)]
struct Desk {
    orders: Vec<(u128, Order)>,
    /// Photos still coming in, and when each player last sent a text and a photo.
    coming: HashMap<u128, Vec<u8>>,
    last: HashMap<u128, [u64; 2]>,
    /// Who looks through which Jabba's goggles, for how many ticks more.
    watching: HashMap<u128, (u128, u32)>,
    time: u32,
}

static DESK: LazyLock<Mutex<Desk>> = LazyLock::new(Default::default);

fn desk<T>(f: impl FnOnce(&mut Desk) -> T) -> T {
    f(&mut DESK.lock().unwrap_or_else(|e| e.into_inner()))
}

pub fn took(player: u128, order: Order) {
    desk(|d| d.orders.push((player, order)));
}

pub fn left(host: &mut dyn ServerHost, player: u128) {
    let _ = OUT.set(host, Holder::Player(player), false);
    desk(|d| {
        d.orders.retain(|o| o.0 != player);
        d.coming.remove(&player);
        d.last.remove(&player);
        d.watching.remove(&player);
    });
}

pub fn stopped() {
    desk(|d| *d = Desk::default());
}

/// Pockets change what a player holds, which only the tick of the player's own world can.
pub fn level_tick(host: &mut dyn ServerHost, level: LevelRef) {
    let swaps: Vec<_> = desk(|d| d.orders.extract_if(.., |(p, o)| matches!(o, Order::Pocket(_)) && host.player(*p).is_none_or(|p| p.entity().level(host) == Some(level))).collect());
    for (player, order) in swaps {
        if let (Some(p), Order::Pocket(which)) = (host.player(player), order) {
            swap(host, level, p, which.0 as usize);
        }
    }
}

fn swap(host: &mut dyn ServerHost, level: LevelRef, p: PlayerRef, which: usize) -> Option<()> {
    let living = host.living(p.entity())?;
    if which > 1 || p.is_spectator(host)? || !p.entity().is_alive(host)? {
        return None;
    }
    let me = Holder::Player(p.uuid());
    let mut pockets = POCKETS.get(host, me).ok()?;
    pockets.resize(2, None);
    let held = living.hand_item(host, Hand::Main).map(|s| (ItemResource::of(&s), s.count()));
    if held.is_none() && pockets[which].is_none() {
        return None;
    }
    let taken = std::mem::replace(&mut pockets[which], held).and_then(|(item, count)| item.to_stack(count));
    // the hand first: should it refuse, both keep what they have
    living.set_hand_item(host, Hand::Main, taken).ok()?;
    let _ = POCKETS.set(host, me, pockets);
    let at = p.entity().position(host)?;
    level.play_sound(host, "minecraft:item.armor.equip_leather", at, SoundSource::Players, 0.7, 1.3);
    Some(())
}

pub fn died(host: &mut dyn ServerHost, event: &LivingDeathEvent<'_>) {
    if event.kind != "minecraft:player" {
        return;
    }
    let Some(p) = host.players().server_players().into_iter().find(|p| p.entity().id() == event.entity as u32) else { return };
    let Some(level) = p.entity().level(host) else { return };
    if level.game_rule(host, "minecraft:keep_inventory") == Ok(Some(GameRuleValue::Bool(true))) {
        return;
    }
    let me = Holder::Player(p.uuid());
    let all: Vec<ItemStack> = POCKETS.get(host, me).unwrap_or_default().into_iter().flatten().filter_map(|(item, count)| item.to_stack(count)).collect();
    if all.is_empty() {
        return;
    }
    let _ = POCKETS.set(host, me, Vec::new());
    if let Some(living) = host.living(p.entity()) {
        for stack in all {
            let _ = living.drop(host, stack, true, true);
        }
    }
}

pub fn tick(host: &mut dyn ServerHost) {
    let (orders, time) = desk(|d| {
        d.time += 1;
        (d.orders.extract_if(.., |o| !matches!(o.1, Order::Pocket(_))).collect::<Vec<_>>(), d.time)
    });
    for (player, order) in orders {
        if let Some(p) = host.player(player) {
            answer(host, p, order);
        }
    }
    watch(host, time);
    if time % 20 == 0 {
        let players = host.players().server_players();
        for &p in &players {
            let at = p.entity().block_position(host).filter(|_| p.entity().level(host) == host.level("minecraft:overworld"));
            let (gas, garage) = at.map_or((None, None), |at| roadside::found(host, at));
            net::tell(host, p, &News::Roadside { gas, garage });
        }
        if time % 40 == 0 {
            roster(host, &players);
        }
    }
}

fn dim(host: &dyn ServerHost, p: PlayerRef) -> String {
    let id = p.entity().level(host).and_then(|l| l.dimension().id(host)).unwrap_or_default();
    id.rsplit(':').next().unwrap_or_default().into()
}

fn roster(host: &mut dyn ServerHost, players: &[PlayerRef]) {
    let all: Vec<Contact> = players.iter().map(|&p| Contact { name: p.name(host).unwrap_or_default(), dim: dim(host, p), ping: VarInt(p.latency(host).unwrap_or(0)) }).collect();
    let [santa, x, z] = crate::christmas::santa().map(VarInt);
    for &p in players {
        net::tell(host, p, &News::Roster { players: all.clone(), santa, x, z });
        let mut mine: Vec<Jabba> = jabba::trips::with(host, |t| {
            let own = t.seen.iter().filter(|s| s.1.owner == p.uuid());
            own.map(|(id, s)| {
                let ([x, y, z], dim) = (s.at.map(VarInt), s.dim.rsplit(':').next().unwrap_or_default().into());
                Jabba { id: format!("{id:x}"), name: s.name.clone(), dim, x, y, z, doing: s.doing.clone(), goggles: s.goggles }
            })
            .collect()
        });
        mine.sort_by(|a, b| (&a.name, &a.id).cmp(&(&b.name, &b.id)));
        net::tell(host, p, &News::Jabbas(mine));
    }
}

fn by_name(host: &dyn ServerHost, name: &str) -> Option<PlayerRef> {
    host.players().server_players().into_iter().find(|p| p.name(host).is_some_and(|n| n.eq_ignore_ascii_case(name)))
}

fn answer(host: &mut dyn ServerHost, me: PlayerRef, order: Order) {
    let id = me.uuid();
    match order {
        Order::Text { to, text } => {
            let text: String = text.chars().filter(|&c| super::look::allowed(c)).take(240).collect();
            if text.trim().is_empty() || !patient(id, 0, 400) {
                return;
            }
            let news = News::Text { from: me.name(host).unwrap_or_default(), to: to.clone(), text: text.trim().into(), time: VarLong(clock::millis() as i64) };
            deliver(host, me, &to, &news);
        }
        Order::Photo { to, size, piece } => {
            let size = size.0.max(0) as usize;
            let whole = desk(|d| {
                let file = d.coming.entry(id).or_default();
                if size > MAX_PHOTO || piece.is_empty() || file.len() + piece.len() > size {
                    d.coming.remove(&id);
                    return None;
                }
                file.extend_from_slice(&piece);
                if file.len() == size { d.coming.remove(&id) } else { None }
            });
            // it is only passed on, never read here; phones look at its size before they read one
            let Some(jpeg) = whole.filter(|j| j.starts_with(&[0xFF, 0xD8, 0xFF])) else { return };
            if !patient(id, 1, 3000) {
                return net::notify(host, me, "Messages", "Not delivered", "Wait a few seconds between photos.");
            }
            let news = News::Photo { from: me.name(host).unwrap_or_default(), to: to.clone(), jpeg, time: VarLong(clock::millis() as i64) };
            deliver(host, me, &to, &news);
        }
        Order::Out(out) => _ = OUT.set(host, Holder::Player(me.uuid()), out),
        Order::Pocket(_) => {}
        Order::Back(stack) => crate::elytra::asked(me.uuid(), stack),
        Order::Tpa { what, who } => {
            let other = by_name(host, &who);
            tpa::phone(host, me, what, other);
        }
        Order::Bring => jabba::trips::summon(host, me),
        Order::Whistle => jabba::trips::whistle(host, me),
        Order::Bag { jabba } => {
            let Ok(which) = u128::from_str_radix(&jabba, 16) else { return };
            let (problem, health, most, items) = match jabba::bag(host, me, which) {
                Ok((health, most, items)) => (String::new(), health, most, state::pack(items)),
                Err(problem) => (problem.into(), 0.0, 0.0, Vec::new()),
            };
            let [health, most] = [health, most].map(|v| VarInt((v * 10.0) as i32));
            net::tell(host, me, &News::Bag { jabba, problem, health, most, items });
        }
        Order::Look { jabba } => match u128::from_str_radix(&jabba, 16).ok() {
            None => stop(host, me),
            Some(which) => match jabba::eyes(host, me, which) {
                Ok(_) => _ = desk(|d| d.watching.insert(id, (which, 60))),
                Err(problem) => {
                    stop(host, me);
                    net::tell(host, me, &News::Blind { problem: problem.into() });
                }
            },
        },
    }
}

/// Whether so many milliseconds went by since the player's last message of this kind.
fn patient(player: u128, kind: usize, wait: u64) -> bool {
    let now = clock::millis();
    desk(|d| {
        let last = &mut d.last.entry(player).or_default()[kind];
        let ok = now - *last >= wait;
        if ok {
            *last = now;
        }
        ok
    })
}

fn deliver(host: &mut dyn ServerHost, from: PlayerRef, to: &str, news: &News) {
    if to.is_empty() {
        for p in host.players().server_players() {
            net::tell(host, p, news);
        }
        return;
    }
    let Some(other) = by_name(host, to) else { return net::notify(host, from, "Messages", "Not delivered", &format!("{to} is offline.")) };
    net::tell(host, other, news);
    if other != from {
        net::tell(host, from, news);
    }
}

/// Those who look through goggles are sent the land around their Jabba instead of their own.
fn watch(host: &mut dyn ServerHost, time: u32) {
    if desk(|d| d.watching.is_empty()) {
        return;
    }
    let all: Vec<(u128, u128, u32)> = desk(|d| {
        d.watching.values_mut().for_each(|w| w.1 = w.1.saturating_sub(1));
        d.watching.iter().map(|(&p, &(j, left))| (p, j, left)).collect()
    });
    for (player, jabba, left) in all {
        let Some(p) = host.player(player) else {
            desk(|d| d.watching.remove(&player));
            continue;
        };
        let there = p.entity().level(host).and_then(|l| l.entity_by_uuid(host, mod_api::EntityUuid(jabba))).filter(|e| e.is_alive(host) == Some(true));
        match there.and_then(|e| Some((e, e.position(host)?))) {
            Some((e, [x, y, z])) if left > 0 => {
                if time % 10 == 0 {
                    p.set_view_center(host, Some(ChunkPos::new((x as i32) >> 4, (z as i32) >> 4)));
                }
                if let Some([x, y, z, yaw, pitch]) = eyes(host, e) {
                    net::tell(host, p, &News::Eyes { x, y, z, yaw: yaw as f32, pitch: pitch as f32 });
                }
            }
            _ => stop(host, p),
        }
    }
}

/// Where his eyes are, and how far they are turned.
pub fn eyes(host: &dyn mod_api::Host, e: mod_api::EntityRef) -> Option<[f64; 5]> {
    let [x, y, z] = e.position(host)?;
    let yaw = e.head_yaw(host).unwrap_or(0.0) as f64;
    let pitch = e.rotation(host).map_or(0.0, |r| r[1]) as f64;
    // from before his face, or it would be in the way
    let (sin, cos) = yaw.to_radians().sin_cos();
    Some([x - sin * 0.7, y + e.eye_height(host).unwrap_or(1.0) as f64, z + cos * 0.7, yaw, pitch])
}

fn stop(host: &mut dyn ServerHost, p: PlayerRef) {
    if desk(|d| d.watching.remove(&p.uuid())).is_some() {
        p.set_view_center(host, None);
    }
}
