// Stands between the game and a server with Fabric API: it answers what Fabric asks a client that joins, and turns the
// numbers and messages of the mod's Fabric version into this version's (mod_jollymod::fabric) and back. Until a server
// says that it runs Fabric everything passes as it is.
// shortcut: the server may run no other mods with blocks of their own; their blocks would have to be skipped by number.
use horizon_mod_runtime::attachments::{AttachmentSync, Holder};
use horizon_protocol::adapter::ids::{self, Ids, Quirks, Remap, Substitutes, Way};
use horizon_protocol::buf::{Codec, Reader, Writer};
use horizon_protocol::chunk::{BLOCKS, ChunkData, Paletted, Section, Strategy};
use horizon_protocol::connection::{Connection, ConnReader, ConnWriter, Pipe};
use horizon_protocol::entity_data::{MOD_PARTICLE_ID, Particle, ParticleData, Value};
use horizon_protocol::ids::{configuration, play as play_ids};
use horizon_protocol::item::Stack;
use horizon_protocol::packets::{configuration as cfg, play};
use horizon_protocol::payload_negotiation::{self as offers, Control, Manifest, RegistrationPhase};
use horizon_protocol::registry::{Builtin, Dynamic};
use horizon_protocol::{attachment_sync, menu_extra};
use mod_jollymod::fabric::{self, HIDDEN, Link, Number, Out, PACK_END, Synced};
use std::collections::HashMap;
use std::sync::{Arc, Condvar, Mutex};
use std::time::Duration;

/// Fabric's limit for a message of a client in one piece.
const PIECE: usize = 32_767;
const ELYTRA_SLOT: i16 = 46;

type Bad = Box<dyn std::error::Error + Send + Sync>;
type Try<T> = Result<T, Bad>;

/// The two games' numbers.
struct Tables {
    ids: &'static Ids,
    /// The names of the server's sounds and particles.
    sounds: HashMap<i32, String>,
    particles: HashMap<i32, String>,
    items: fabric::Names,
}

#[derive(Default)]
struct State {
    fabric: bool,
    /// The game has heard which of the mod's messages there are.
    offered: bool,
    tables: Option<Arc<Tables>>,
    link: Link,
    synced: Dynamic,
    players: HashMap<i32, u128>,
    worn: HashMap<i32, [Option<mod_api::ItemStack>; 6]>,
    /// The state number of the player's own inventory menu.
    inventory: i32,
    /// A message that comes in pieces: its size and what is there.
    pieces: Option<(usize, Vec<u8>)>,
}

struct Bridge {
    me: u128,
    root: std::path::PathBuf,
    builtin: Builtin,
    blocks: Vec<String>,
    state: Mutex<State>,
    offered: Condvar,
    to_game: Mutex<ConnWriter>,
    to_server: Mutex<ConnWriter>,
}

/// Goes between the game and the server that `me` has logged in to.
pub fn between(game: Connection, real: Connection, me: u128, root: &std::path::Path) {
    let builtin = Builtin::find(root).and_then(|p| Builtin::load(&p).ok()).unwrap_or_default();
    let (from_server, to_server) = real.split();
    let (from_game, to_game) = game.split();
    let bridge = Arc::new(Bridge {
        me,
        root: root.to_owned(),
        builtin,
        blocks: block_names(root).unwrap_or_default(),
        state: Mutex::default(),
        offered: Condvar::new(),
        to_game: Mutex::new(to_game),
        to_server: Mutex::new(to_server),
    });
    let other = bridge.clone();
    std::thread::spawn(move || bridge.pump(from_server, true));
    std::thread::spawn(move || other.pump(from_game, false));
}

/// The block of every state of this game.
fn block_names(root: &std::path::Path) -> Option<Vec<String>> {
    let facts: serde_json::Value = serde_json::from_slice(&std::fs::read(root.join("facts.json")).ok()?).ok()?;
    facts["states"].as_array()?.iter().map(|s| Some(s[4]["id"].as_str()?.to_owned())).collect()
}

/// Puts in what a server leaves out of a registry because the game has it, as the game's own (private) function does.
fn fill(r: &mut cfg::RegistryData, root: &std::path::Path) {
    let file = |id: &str| -> Option<(String, String)> {
        let (space, path) = id.split_once(':').unwrap_or(("minecraft", id));
        // these names come from the server
        let fine = |b: u8| b.is_ascii_lowercase() || b.is_ascii_digit() || b"_-/".contains(&b);
        (space.bytes().chain(path.bytes()).all(fine) && !path.starts_with('/')).then(|| (space.to_owned(), path.to_owned()))
    };
    let Some((space, path)) = file(&r.registry) else { return };
    let dir = if space == "minecraft" { path } else { format!("{space}/{path}") };
    for entry in r.entries.iter_mut().filter(|e| e.data.is_none()) {
        let json = file(&entry.id).and_then(|(space, path)| std::fs::read(root.join(format!("data/{space}/{dir}/{path}.json"))).ok());
        entry.data = json.and_then(|b| serde_json::from_slice(&b).ok()).map(|j| horizon_client::lan::data::json_to_nbt(&j));
    }
}

fn body(id: i32, write: impl FnOnce(&mut Writer)) -> Vec<u8> {
    let mut w = Writer::new();
    w.varint(id);
    write(&mut w);
    w.data
}

fn custom(id: i32, channel: &str, data: &[u8]) -> Vec<u8> {
    body(id, |w| {
        w.string(channel);
        w.bytes(data);
    })
}

fn leak<T>(v: Vec<T>) -> &'static [T] {
    v.leak()
}

impl Bridge {
    fn pump(&self, mut from: ConnReader, down: bool) {
        let mut configuring = true;
        loop {
            let went = from.recv().map_err(Bad::from).and_then(|(id, payload)| if down { self.down(id, payload, &mut configuring) } else { self.up(id, payload, &mut configuring) });
            if let Err(e) = went {
                log::info!("jollymod: the connection ended: {e}");
                break;
            }
        }
        for w in [&self.to_game, &self.to_server] {
            if let Ok(closer) = w.lock().unwrap().closer() {
                closer.close();
            }
        }
    }

    fn game(&self, body: &[u8]) -> Try<()> {
        Ok(self.to_game.lock().unwrap().send(body)?)
    }

    fn server(&self, body: &[u8]) -> Try<()> {
        Ok(self.to_server.lock().unwrap().send(body)?)
    }

    /// A message to the server, in Fabric's pieces if it is too big for one.
    fn message(&self, id: i32, channel: &str, data: &[u8]) -> Try<()> {
        let whole = custom(id, channel, data);
        if whole.len() < PIECE {
            return self.server(&whole);
        }
        let mut all = Writer::new();
        all.varint(whole.len() as i32);
        all.bytes(&whole);
        all.data.chunks(PIECE).try_for_each(|piece| self.server(&custom(id, "fabric:split", piece)))
    }

    // ---- from the server ----

    fn down(&self, id: i32, payload: Vec<u8>, configuring: &mut bool) -> Try<()> {
        let message = if *configuring { configuration::clientbound::CUSTOM_PAYLOAD } else { play_ids::clientbound::CUSTOM_PAYLOAD };
        let mut st = self.state.lock().unwrap();
        if id == message {
            let mut r = Reader::new(&payload);
            let channel = r.string(32_767)?;
            if channel == "fabric:split" {
                let (size, mut got) = match st.pieces.take() {
                    Some(p) => p,
                    None => (r.count(1 << 28)?, Vec::new()),
                };
                got.extend_from_slice(r.rest());
                if got.len() < size {
                    st.pieces = Some((size, got));
                    return Ok(());
                }
                drop(st);
                let mut r = Reader::new(&got);
                let id = r.varint()?;
                return self.down(id, r.rest().to_vec(), configuring);
            }
            let taken = if *configuring { self.asked(&mut st, &channel, &mut r)? } else { st.fabric && self.heard(&mut st, &channel, &mut r) };
            if taken {
                return Ok(());
            }
            drop(st);
            return self.game(&body(id, |w| w.bytes(&payload)));
        }
        if *configuring {
            use configuration::clientbound as cb;
            match id {
                cb::FINISH_CONFIGURATION => {
                    if st.fabric && !st.offered {
                        drop(self.offered.wait_timeout_while(st, Duration::from_secs(5), |s| !s.offered).unwrap());
                    }
                    *configuring = false;
                }
                cb::REGISTRY_DATA if st.fabric => {
                    if let Ok(cfg::Clientbound::RegistryData(mut r)) = cfg::Clientbound::decode(id, &payload) {
                        fill(&mut r, &self.root);
                        let _ = st.synced.try_add(r);
                    }
                }
                cb::UPDATE_TAGS => {
                    if let Some(t) = &st.tables {
                        let mut p = cfg::Clientbound::decode(id, &payload)?;
                        if let cfg::Clientbound::UpdateTags(all) = &mut p {
                            tags(t.ids, &mut all.registries);
                        }
                        return self.game(&p.encode());
                    }
                }
                _ => {}
            }
            return self.game(&body(id, |w| w.bytes(&payload)));
        }
        if id == play_ids::clientbound::START_CONFIGURATION {
            *configuring = true;
            (st.offered, st.synced) = (false, Dynamic::default());
        }
        let Some(tables) = st.tables.clone() else {
            drop(st);
            return self.game(&body(id, |w| w.bytes(&payload)));
        };
        let out = match self.translated(&mut st, &tables, id, &payload) {
            Ok(out) => out,
            Err(e) => {
                // better without it than without the server
                log::warn!("jollymod: left out packet {id} of the Fabric server: {e}");
                return Ok(());
            }
        };
        drop(st);
        out.iter().try_for_each(|b| self.game(b))
    }

    /// Fabric's questions to a client that joins. True if the game need not see it.
    fn asked(&self, st: &mut State, channel: &str, r: &mut Reader) -> Try<bool> {
        let id = configuration::serverbound::CUSTOM_PAYLOAD;
        match channel {
            "minecraft:register" => {
                if !st.fabric {
                    st.fabric = true;
                    st.link = Link::default();
                }
                self.server(&custom(id, channel, b"c:version\0c:register\0fabric:registry/sync\0fabric:accepted_attachments_v1\0fabric:split"))?;
                let to_game = configuration::clientbound::CUSTOM_PAYLOAD;
                self.game(&custom(to_game, offers::CHANNEL, &Control::Query.encode()?))?;
                self.game(&custom(to_game, menu_extra::CHANNEL, &menu_extra::query()))?;
            }
            "c:version" => self.server(&custom(id, channel, r.rest()))?,
            "c:register" => {
                let version = r.varint()?;
                let mut w = Writer::new();
                w.varint(version);
                w.string("play");
                w.varint(fabric::TAKES.len() as i32 + 2);
                w.string("fabric:attachment_sync_v1");
                w.string("fabric:split");
                fabric::TAKES.iter().for_each(|c| w.string(&format!("jollymod:{c}")));
                self.server(&custom(id, channel, &w.data))?;
            }
            "fabric:registry/sync" => {
                let theirs = fabric::registries(r.rest()).ok_or("the server's list of blocks and items can't be read")?;
                st.tables = Some(Arc::new(self.tables(&theirs)));
                self.server(&custom(id, "fabric:registry/sync/complete", &[]))?;
            }
            "fabric:accepted_attachments_v1" => {
                let mut w = Writer::new();
                w.varint(fabric::ATTACHMENTS.len() as i32);
                fabric::ATTACHMENTS.iter().for_each(|a| w.string(a));
                self.server(&custom(id, channel, &w.data))?;
            }
            _ => return Ok(false),
        }
        Ok(true)
    }

    fn tables(&self, all: &HashMap<String, fabric::Names>) -> Tables {
        let runs = |pairs: Vec<(i32, i32)>| Remap::Runs { down: leak(fabric::runs(pairs.iter().map(|&(a, b)| (b, a)).collect())), up: leak(fabric::runs(pairs)) };
        let remap = |registry: &str| match (all.get(registry), self.builtin.get(registry)) {
            (Some(theirs), Some(ours)) => runs(theirs.iter().filter_map(|(name, &id)| Some((id, ours.id(name)?))).collect()),
            _ => Remap::Same,
        };
        let names = |registry: &str| all.get(registry).map(|n| n.iter().map(|(name, &id)| (id, name.clone())).collect()).unwrap_or_default();
        let ours: Vec<&str> = self.blocks.iter().map(String::as_str).collect();
        let states = all.get("minecraft:block").and_then(|b| fabric::states(b, &ours));
        if states.is_none() {
            log::warn!("jollymod: the server's blocks are not this version's: it has another version of the Jolly Mod, or more mods with blocks");
        }
        // it is needed as long as the connection's packets are read, and a player joins few servers
        let ids = Box::leak(Box::new(Ids {
            quirks: Quirks::NONE,
            states: (states.as_ref().map_or(ours.len(), Vec::len) as u32, ours.len() as u32),
            block_state: states.map_or(Remap::Same, runs),
            item: remap("minecraft:item"),
            entity_type: remap("minecraft:entity_type"),
            particle_type: remap("minecraft:particle_type"),
            sound_event: remap("minecraft:sound_event"),
            data_component_type: remap("minecraft:data_component_type"),
            command_argument_type: remap("minecraft:command_argument_type"),
            custom_stat: remap("minecraft:custom_stat"),
            map_decoration_type: Remap::Same,
            block: remap("minecraft:block"),
            block_entity_type: remap("minecraft:block_entity_type"),
            menu: remap("minecraft:menu"),
            mob_effect: remap("minecraft:mob_effect"),
            attribute: remap("minecraft:attribute"),
            stat_type: Remap::Same,
            fluid: remap("minecraft:fluid"),
            game_event: remap("minecraft:game_event"),
            recipe_serializer: Remap::Same,
            slot_display: Remap::Same,
            recipe_display: Remap::Same,
            recipe_book_category: remap("minecraft:recipe_book_category"),
            villager_type: remap("minecraft:villager_type"),
            villager_profession: remap("minecraft:villager_profession"),
            position_source_type: Remap::Same,
            consume_effect_type: Remap::Same,
            enchantment_effect_component_type: Remap::Same,
            dropped_components: &[],
            entity_data_serializer: Remap::Same,
            substitutes: Substitutes::NONE,
        }));
        Tables { ids, sounds: names("minecraft:sound_event"), particles: names("minecraft:particle_type"), items: all.get("minecraft:item").cloned().unwrap_or_default() }
    }

    /// `n` stacks at the start of `data`, for the mod.
    fn stacks(&self, synced: &Dynamic, ids: &'static Ids, data: &[u8], n: usize) -> Option<Vec<Option<mod_api::ItemStack>>> {
        let _up = ids::renumbering(ids, Way::Up);
        let mut r = Reader::new(data);
        (0..n).map(|_| Some(self.stack(synced, &<horizon_protocol::item::Slot as Codec<Option<Stack>>>::read(&mut r).ok()?))).collect()
    }

    fn stack(&self, synced: &Dynamic, stack: &Option<Stack>) -> Option<mod_api::ItemStack> {
        let stack = horizon_client::item_sync::from_network(stack.as_ref()?, &self.builtin, synced);
        let mut out = mod_api::ItemStack::new(mod_api::__private::item_key(&stack.item)?, stack.count)?;
        if stack.carries_component(None, "minecraft:damage") {
            out.set_damage(stack.damage);
        }
        if let Some(horizon_core::nbt::Tag::Compound(patch)) = horizon_client::item_data::encode_extra_components(&stack) {
            out.set_components(patch).ok()?;
        }
        Some(out)
    }

    /// A message of the mod or of Fabric while playing. True if the game need not see it.
    fn heard(&self, st: &mut State, channel: &str, r: &mut Reader) -> bool {
        let Some(tables) = st.tables.clone() else { return false };
        let State { link, synced, players, .. } = st;
        let items = |data: &[u8], n: usize| self.stacks(synced, tables.ids, data, n);
        if channel == "fabric:attachment_sync_v1" {
            let mut put = || -> Option<()> {
                if r.u8().ok()? != 1 {
                    return None;
                }
                let holder = Holder::Player(*players.get(&r.varint().ok()?)?);
                let (name, set) = (r.string(256).ok()?, r.bool().ok()?);
                self.game(&sync(holder, Link::attached(&name, set, r.rest(), &items)?)).ok()
            };
            put();
            return true;
        }
        let Some(name) = channel.strip_prefix("jollymod:") else { return channel.starts_with("fabric:") || channel.starts_with("c:") || channel == "minecraft:register" };
        match link.from_server(name, r.rest(), &items) {
            Some(all) => {
                for out in all {
                    if let Out::Mod(name, data) = out {
                        let _ = self.game(&custom(play_ids::clientbound::CUSTOM_PAYLOAD, &format!("jollymod:{name}"), &data));
                    }
                }
            }
            None => log::warn!("jollymod: can't read {channel} of the Fabric server"),
        }
        true
    }

    /// A packet while playing, as this game numbers things, with what is synced after it.
    fn translated(&self, st: &mut State, t: &Tables, id: i32, payload: &[u8]) -> Try<Vec<Vec<u8>>> {
        use play::Clientbound as P;
        use play_ids::clientbound as cb;
        let as_is = || Ok(vec![body(id, |w| w.bytes(payload))]);
        let decode = || {
            let _up = ids::renumbering(t.ids, Way::Up);
            P::decode(id, payload)
        };
        let state = |s: i32| t.ids.block_state.up(s).unwrap_or(0);
        let entity = |id: i32, s: Synced| sync(Holder::Entity(id as u32), s);
        let mut more: Vec<Vec<u8>> = Vec::new();
        let mut before: Vec<Vec<u8>> = Vec::new();
        match id {
            cb::SOUND | cb::SOUND_ENTITY => {
                let mut r = Reader::new(payload);
                let sound = r.varint()? - 1;
                return Ok(vec![body(id, |w| {
                    match (t.ids.sound_event.up(sound), t.sounds.get(&sound)) {
                        (None, Some(name)) if sound >= 0 => {
                            w.varint(0);
                            w.string(name);
                            w.bool(false);
                        }
                        (ours, _) => w.varint(ours.unwrap_or(sound) + 1),
                    }
                    w.bytes(r.rest());
                })]);
            }
            cb::LEVEL_PARTICLES => {
                let mut r = Reader::new(payload);
                let kind = r.varint()?;
                if t.ids.particle_type.up(kind).is_none() {
                    // the mod's own have nothing after their number
                    let name = t.particles.get(&kind).ok_or("an unknown particle")?;
                    return Ok(vec![body(id, |w| {
                        Particle::write(&Particle { id: MOD_PARTICLE_ID, data: Some(ParticleData::Mod(name.clone())) }, w);
                        w.bytes(r.rest());
                    })]);
                }
            }
            cb::LEVEL_CHUNK_WITH_LIGHT => return Ok(vec![chunk(t.ids, id, payload)?]),
            // everything that names no block, item or entity type, or none by number
            cb::ADD_ENTITY | cb::ADD_TRANSIENT_BLOCK | cb::BLOCK_ENTITY_DATA | cb::BLOCK_UPDATE | cb::BLOCK_EVENT | cb::SECTION_BLOCKS_UPDATE | cb::LEVEL_EVENT | cb::UPDATE_ADVANCEMENTS
            | cb::EXPLODE | cb::CONTAINER_SET_CONTENT | cb::CONTAINER_SET_SLOT | cb::CONTAINER_SET_DATA | cb::CONTAINER_CLOSE | cb::SET_CURSOR_ITEM | cb::SET_PLAYER_INVENTORY
            | cb::SET_ENTITY_DATA | cb::SET_EQUIPMENT | cb::MERCHANT_OFFERS | cb::RECIPE_BOOK_ADD | cb::PLACE_GHOST_RECIPE | cb::UPDATE_RECIPES | cb::AWARD_STATS | cb::UPDATE_TAGS
            | cb::OPEN_SCREEN | cb::LOGIN | cb::RESPAWN | cb::GAME_EVENT | cb::REMOVE_ENTITIES | cb::SET_PASSENGERS => {}
            _ => return as_is(),
        }
        let mut p = decode()?;
        match &mut p {
            P::Login(l) => {
                st.link.me = l.player_id;
                st.link.creative = l.spawn.game_type == 1;
                st.players.insert(l.player_id, self.me);
                return as_is();
            }
            P::Respawn(r) => {
                st.link.creative = r.spawn.game_type == 1;
                return as_is();
            }
            P::GameEvent(e) => {
                if e.event == 3 {
                    st.link.creative = e.param == 1.0;
                }
                return as_is();
            }
            P::RemoveEntities(all) => {
                for id in &all.ids {
                    st.link.gone(*id);
                    st.players.remove(id);
                    st.worn.remove(id);
                }
                return as_is();
            }
            P::SetPassengers(s) => {
                st.link.sits_in(s.vehicle, &s.passengers);
                return as_is();
            }
            P::ContainerClose(_) => {
                st.link.menu = None;
                return as_is();
            }
            P::UpdateTags(all) => tags(t.ids, &mut all.registries),
            P::AddEntity(e) => {
                let kind = t.ids.entity_type.up(e.kind).ok_or("an unknown kind of entity")?;
                let name = self.builtin.get("minecraft:entity_type").and_then(|all| all.name(kind)).unwrap_or_default();
                if name == "minecraft:falling_block" {
                    e.data = state(e.data);
                } else if name == "minecraft:player" {
                    st.players.insert(e.id, e.uuid);
                }
                e.kind = kind;
                st.worn.remove(&e.id);
                more.extend(st.link.spawned(e.id, name).map(|s| entity(e.id, s)));
            }
            P::BlockEntityData(b) => b.kind = t.ids.block_entity_type.up(b.kind).ok_or("an unknown block entity")?,
            P::BlockUpdate(b) => b.state = state(b.state),
            P::AddTransientBlock(b) => b.state = state(b.state),
            P::BlockEvent(b) => b.block = t.ids.block.up(b.block).unwrap_or(0),
            P::SectionBlocksUpdate(s) => {
                for change in &mut s.changes {
                    *change = i64::from(state((*change >> 12) as i32)) << 12 | (*change & 0xFFF);
                }
            }
            P::LevelEvent(e) if matches!(e.kind, 2001 | 3008) => e.data = state(e.data),
            P::Explode(e) => {
                if e.sound.0 == -1 && e.sound.1.is_none() {
                    // a sound of the mod: its name is under the number that was sent
                    if let Ok(P::Explode(raw)) = P::decode(id, payload) {
                        e.sound.1 = t.sounds.get(&raw.sound.0).map(|name| (name.clone(), None));
                    }
                    if e.sound.1.is_none() {
                        e.play_sound = false;
                        e.sound.1 = Some(("minecraft:entity.generic.explode".into(), None));
                    }
                }
            }
            P::OpenScreen(s) => {
                s.menu = t.ids.menu.up(s.menu).ok_or("an unknown menu")?;
                let jabba = self.builtin.get("minecraft:menu").and_then(|all| all.name(s.menu)) == Some("jollymod:jabba");
                st.link.menu = jabba.then_some((s.container, st.link.clicked));
                if jabba {
                    let extra = menu_extra::encode(&menu_extra::Message { window: s.container, pos: None, data: st.link.clicked.to_be_bytes().to_vec() })?;
                    before.push(custom(cb::CUSTOM_PAYLOAD, menu_extra::CHANNEL, &extra));
                }
            }
            P::ContainerSetContent(c) => {
                if c.container == 0 {
                    st.inventory = c.state;
                    c.items.truncate(ELYTRA_SLOT as usize);
                } else if st.link.menu.is_some_and(|m| m.0 == c.container) && c.items.len() >= PACK_END as usize {
                    let at = PACK_END as usize;
                    c.items.splice(at..at, (0..HIDDEN).map(|_| None));
                }
            }
            P::ContainerSetSlot(c) => {
                if c.container == 0 {
                    st.inventory = c.state;
                    if c.slot == ELYTRA_SLOT {
                        return Ok(Vec::new());
                    }
                } else if st.link.menu.is_some_and(|m| m.0 == c.container) && c.slot >= PACK_END {
                    c.slot += HIDDEN;
                }
            }
            P::ContainerSetData(c) => {
                if st.link.menu.is_some_and(|m| m.0 == c.container) {
                    return Ok(st.link.menu_number(c.container, c.id, c.value).map(|(id, s)| entity(id, s)).into_iter().collect());
                }
            }
            P::SetEquipment(e) if st.link.kind(e.id) == "jabba" => {
                let slots = e.slots.iter().map(|(slot, s)| (*slot, self.stack(&st.synced, s))).collect();
                return Ok(vec![entity(e.id, Link::worn(slots, st.worn.entry(e.id).or_default()))]);
            }
            P::SetEntityData(d) if !st.link.kind(d.id).is_empty() => {
                let number = |v: &Value| match v {
                    Value::Byte(v) => Some(Number::Byte(*v)),
                    Value::Int(v) => Some(Number::Int(*v)),
                    Value::Float(v) => Some(Number::Float(*v)),
                    Value::Bool(v) => Some(Number::Bool(*v)),
                    _ => None,
                };
                let all: Vec<(u8, Number)> = d.values.iter().filter_map(|(index, _, v)| Some((*index, number(v)?))).collect();
                more.extend(st.link.numbers(d.id, &all).map(|s| entity(d.id, s)));
                d.values.retain(|(index, _, v)| st.link.plain(d.id, *index, number(v)));
                if d.values.is_empty() {
                    return Ok(more);
                }
            }
            _ => {}
        }
        before.push(p.encode());
        before.extend(more);
        Ok(before)
    }

    // ---- from the game ----

    fn up(&self, id: i32, payload: Vec<u8>, configuring: &mut bool) -> Try<()> {
        let mut st = self.state.lock().unwrap();
        let as_is = body(id, |w| w.bytes(&payload));
        if *configuring {
            use configuration::serverbound as sb;
            if id == sb::FINISH_CONFIGURATION {
                *configuring = false;
            }
            if id == sb::CUSTOM_PAYLOAD && st.fabric {
                let mut r = Reader::new(&payload);
                let channel = r.string(32_767)?;
                if channel == offers::CHANNEL {
                    if let Control::Offer(all) = Control::decode(r.rest())? {
                        self.game(&custom(configuration::clientbound::CUSTOM_PAYLOAD, offers::CHANNEL, &Control::Offer(answer(&all)?).encode()?))?;
                        st.offered = true;
                        self.offered.notify_all();
                    }
                }
                if channel.starts_with("horizon:") {
                    return Ok(());
                }
            }
            drop(st);
            return self.server(&as_is);
        }
        use play_ids::serverbound as sb;
        if id == sb::CONFIGURATION_ACKNOWLEDGED {
            *configuring = true;
        }
        let Some(t) = st.tables.clone() else {
            drop(st);
            return self.server(&as_is);
        };
        match id {
            sb::CUSTOM_PAYLOAD => {
                let mut r = Reader::new(&payload);
                let channel = r.string(32_767)?;
                if channel.starts_with("horizon:") {
                    return Ok(());
                }
                if let Some(name) = channel.strip_prefix("jollymod:") {
                    let all = st.link.to_server(name, r.rest(), &|item| t.items.get(item).copied()).unwrap_or_default();
                    let (creative, inventory) = (st.link.creative, st.inventory);
                    drop(st);
                    return all.into_iter().try_for_each(|out| match out {
                        Out::Mod(name, data) => self.message(id, &format!("jollymod:{name}"), &data),
                        Out::Command(command) => self.server(&play::Serverbound::ChatCommand(play::ChatCommand { command: command.into() }).encode()),
                        // shortcut: wings from the creative menu go on without enchantments; the game keeps how it writes those to itself
                        Out::Back(stack) if creative => {
                            let item = stack.and_then(|s| t.items.get(mod_api::__private::item_key_id(s.item())?).copied()).map(|item| Stack::new(item, 1));
                            self.server(&play::Serverbound::SetCreativeModeSlot(play::SetCreativeModeSlot { slot: ELYTRA_SLOT, item }).encode())
                        }
                        Out::Back(_) => {
                            let click = play::ContainerClick { container: 0, state: inventory, slot: ELYTRA_SLOT, button: 0, input: 0, changed: Vec::new(), carried: None };
                            self.server(&play::Serverbound::ContainerClick(click).encode())
                        }
                    });
                }
            }
            sb::INTERACT => st.link.clicked = Reader::new(&payload).varint()?,
            sb::CONTAINER_CLOSE => st.link.menu = None,
            sb::SET_CREATIVE_MODE_SLOT | sb::CONTAINER_CLICK => {
                let mut p = play::Serverbound::decode(id, &payload)?;
                if let play::Serverbound::ContainerClick(c) = &mut p {
                    if st.link.menu.is_some_and(|m| m.0 == c.container) {
                        let theirs = |slot: i16| if slot >= PACK_END + HIDDEN { slot - HIDDEN } else { slot };
                        c.slot = theirs(c.slot);
                        c.changed.iter_mut().for_each(|s| s.0 = theirs(s.0));
                    }
                }
                drop(st);
                let packet = {
                    let _down = ids::renumbering(t.ids, Way::Down);
                    p.encode()
                };
                return self.server(&packet);
            }
            _ => {}
        }
        drop(st);
        self.server(&as_is)
    }
}

/// Of what the game offers, what works here: the mod's own messages, and what is synced about entities.
fn answer(all: &Manifest) -> Try<Manifest> {
    let mut ours = Manifest::builder();
    for e in all.entries() {
        if e.id().starts_with("jollymod:") || e.id() == attachment_sync::CHANNEL || !e.optional() {
            let phase = match e.phase() {
                offers::Phase::Configuration => RegistrationPhase::Configuration,
                offers::Phase::Play => RegistrationPhase::Play,
            };
            ours.register(phase, e.id(), e.flow(), e.version(), e.optional())?;
        }
    }
    Ok(ours.finish()?)
}

fn sync(holder: Holder, (name, value): Synced) -> Vec<u8> {
    let change = AttachmentSync { namespace: "jollymod".into(), name: name.into(), value: Some(value) };
    let data = attachment_sync::encode(&attachment_sync::Message { holder, replace: false, changes: vec![change] }).unwrap_or_default();
    custom(play_ids::clientbound::CUSTOM_PAYLOAD, attachment_sync::CHANNEL, &data)
}

fn tags(ids: &Ids, registries: &mut [cfg::RegistryTags]) {
    for registry in registries {
        let remap = ids.by_registry(&registry.registry);
        for tag in &mut registry.tags {
            tag.ids = tag.ids.iter().filter_map(|&id| remap.up(id)).collect();
        }
    }
}

fn chunk(ids: &Ids, id: i32, payload: &[u8]) -> Try<Vec<u8>> {
    let mut p = play::Clientbound::decode(id, payload)?;
    let play::Clientbound::LevelChunkWithLight(c) = &mut p else { return Err("not a chunk".into()) };
    let (old, new) = ids.state_bits();
    let up = |s: i32| ids.block_state.up(s).unwrap_or(0);
    let mut r = Reader::new(&c.chunk.buffer);
    let mut sections = Vec::new();
    while r.remaining() > 0 {
        let mut s = Section::read(&mut r, old, 0)?;
        if s.states.palette.is_empty() {
            let all: Vec<i32> = (0..BLOCKS).map(|i| up(s.states.get(i))).collect();
            s.states = Paletted::from_values(&all, Strategy::Blocks, new);
        } else {
            s.states.palette.iter_mut().for_each(|p| *p = up(*p));
        }
        sections.push(s);
    }
    c.chunk.buffer = ChunkData::from_sections(&sections);
    c.chunk.block_entities.retain_mut(|b| ids.block_entity_type.up(b.kind).map(|k| b.kind = k).is_some());
    Ok(p.encode())
}
