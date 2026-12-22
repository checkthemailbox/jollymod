//! What the phone knows while the game runs, and its settings (PhoneState and PhoneSettings of the Fabric version).
use super::net::{Contact, Jabba, News, Order, Spot};
use super::photos;
use crate::{clock, jabba};
use mod_api::{AttachmentCodec, ClientHost, ConfigPath, ITEM_STACKS, ItemStack, SoundPlay, Tag};
use serde_json::{Value, json};
use std::collections::{HashMap, VecDeque};
use std::sync::{Arc, LazyLock, Mutex};
use tiny_skia::Pixmap;

const FILE: &str = "phone.json";

pub struct Settings {
    pub wallpaper: usize,
    pub phone_color: usize,
    pub dark: bool,
    pub brightness: f32,
    pub size: f32,
    pub sounds: bool,
    pub haptics: bool,
    pub quiet: bool,
    pub airplane: bool,
    pub notifications: bool,
    pub battery_percent: bool,
    pub clock24: bool,
    pub lock: bool,
    pub pockets: bool,
    pub snow: bool,
    pub homepage: String,
    pub device: String,
    pub notes: Vec<String>,
    pub bookmarks: Vec<String>,
}

impl Settings {
    /// Anything that is missing or of the wrong kind is as on a new phone. The names are those of the Fabric version's file.
    fn read(v: &Value) -> Settings {
        let yes = |k: &str, or: bool| v[k].as_bool().unwrap_or(or);
        let real = |k: &str| v[k].as_f64().unwrap_or(1.0) as f32;
        let whole = |k: &str| v[k].as_u64().unwrap_or(0) as usize;
        let words = |k: &str, or: &str| v[k].as_str().unwrap_or(or).to_string();
        let list = |k: &str, or: &[&str]| match v[k].as_array() {
            Some(all) => all.iter().filter_map(|s| s.as_str()).map(String::from).collect(),
            None => or.iter().map(|s| s.to_string()).collect(),
        };
        Settings {
            wallpaper: whole("wallpaper"),
            phone_color: whole("phoneColor"),
            dark: yes("darkMode", true),
            brightness: real("brightness").clamp(0.3, 1.0),
            size: real("phoneSize").clamp(0.6, 1.2),
            sounds: yes("sounds", true),
            haptics: yes("haptics", true),
            quiet: yes("doNotDisturb", false),
            airplane: yes("airplaneMode", false),
            notifications: yes("notifications", true),
            battery_percent: yes("batteryPercent", true),
            clock24: yes("clock24h", false),
            lock: yes("lockScreen", true),
            pockets: yes("showPocketsHud", true),
            snow: yes("snowOnWallpaper", true),
            homepage: words("homepage", "https://www.google.com"),
            device: words("deviceName", ""),
            notes: list("notes", &["Christmas list:\n- presents for everyone\n- cookies for Santa\n- carrots for Rudolph"]),
            bookmarks: list("bookmarks", &["https://www.google.com", "https://www.youtube.com", "https://minecraft.wiki", "https://www.noradsanta.org"]),
        }
    }

    fn write(&self) -> Value {
        json!({
            "wallpaper": self.wallpaper, "phoneColor": self.phone_color, "darkMode": self.dark, "brightness": self.brightness, "phoneSize": self.size,
            "sounds": self.sounds, "haptics": self.haptics, "doNotDisturb": self.quiet, "airplaneMode": self.airplane, "notifications": self.notifications,
            "batteryPercent": self.battery_percent, "clock24h": self.clock24, "lockScreen": self.lock, "showPocketsHud": self.pockets,
            "snowOnWallpaper": self.snow, "homepage": self.homepage, "deviceName": self.device, "notes": self.notes, "bookmarks": self.bookmarks,
        })
    }
}

#[derive(Clone)]
pub struct Message {
    pub from: String,
    pub text: String,
    pub time: u64,
    pub mine: bool,
    pub image: Option<Arc<Pixmap>>,
}

#[derive(Clone)]
pub struct Note {
    pub app: String,
    pub title: String,
    pub body: String,
    pub at: u64,
}

pub struct Bag {
    pub jabba: String,
    pub problem: String,
    pub health: f32,
    pub most: f32,
    pub items: Vec<Option<ItemStack>>,
}

#[derive(Clone, Copy)]
pub struct Eyes {
    pub at: [f64; 3],
    pub yaw: f32,
    pub pitch: f32,
    pub time: u64,
}

pub struct State {
    pub set: Settings,
    pub me: String,
    /// By the other's name, or the empty one for everybody; oldest message first.
    pub chats: HashMap<String, Vec<Message>>,
    pub unread: HashMap<String, u32>,
    /// The chat that is being looked at.
    pub reading: Option<String>,
    pub roster: Vec<Contact>,
    pub jabbas: Vec<Jabba>,
    pub gas: Option<Spot>,
    pub garage: Option<Spot>,
    pub bag: Option<Bag>,
    /// The Jabba whose eyes to look through, and until when unless the app asks again.
    pub watched: Option<(String, u64)>,
    /// Where his eyes were at the last two ticks, and when that arrived.
    pub eyes: [Option<Eyes>; 2],
    /// The entity they belong to, when this side follows it.
    pub through: Option<u32>,
    pub blind: String,
    pub santa: [i32; 3],
    pub banners: VecDeque<Note>,
    pub history: Vec<Note>,
    /// Who wants a teleport, and whether it is this player who would go.
    pub asked: Option<(String, bool)>,
    pub battery: f32,
    /// To be sent at the next tick: only then may a mod send anything.
    pub out: Vec<Order>,
    changed: bool,
    sounds: Vec<(&'static str, f32, f32)>,
}

static STATE: LazyLock<Mutex<State>> = LazyLock::new(|| {
    Mutex::new(State {
        set: Settings::read(&Value::Null),
        me: String::new(),
        chats: HashMap::new(),
        unread: HashMap::new(),
        reading: None,
        roster: Vec::new(),
        jabbas: Vec::new(),
        gas: None,
        garage: None,
        bag: None,
        watched: None,
        eyes: [None; 2],
        through: None,
        blind: String::new(),
        santa: [0; 3],
        banners: VecDeque::new(),
        history: Vec::new(),
        asked: None,
        battery: 0.87,
        out: Vec::new(),
        changed: false,
        sounds: Vec::new(),
    })
});

pub fn with<T>(f: impl FnOnce(&mut State) -> T) -> T {
    f(&mut STATE.lock().unwrap_or_else(|e| e.into_inner()))
}

pub fn load(host: &dyn ClientHost) {
    let file = ConfigPath::new(FILE).ok().and_then(|p| host.data_files().read(&p).ok()).unwrap_or_default();
    with(|s| s.set = Settings::read(&serde_json::from_slice(&file).unwrap_or_default()));
}

impl State {
    /// The settings are to be written down.
    pub fn save(&mut self) {
        self.changed = true;
    }

    /// Forgets what belongs to a server that was left.
    pub fn left(&mut self) {
        self.chats.clear();
        self.unread.clear();
        self.roster.clear();
        self.jabbas.clear();
        self.banners.clear();
        self.history.clear();
        self.out.clear();
        (self.gas, self.garage, self.bag, self.watched, self.asked, self.santa, self.eyes) = (None, None, None, None, None, [0; 3], [None; 2]);
    }

    pub fn told(&mut self, news: News) {
        match news {
            News::Text { from, to, text, time } => self.message(from, to, text, time.0 as u64, None),
            News::Photo { from, to, jpeg, time } => {
                if let Some(image) = photos::received(&jpeg) {
                    self.message(from, to, "📷 Photo".into(), time.0 as u64, Some(Arc::new(image)));
                }
            }
            News::Roster { players, santa, x, z } => (self.roster, self.santa) = (players, [santa.0, x.0, z.0]),
            News::Jabbas(all) => self.jabbas = all,
            News::Roadside { gas, garage } => (self.gas, self.garage) = (gas, garage),
            News::Bag { jabba, problem, health, most, items } => {
                let mut items = unpack(&items).unwrap_or_default();
                items.resize(jabba::GEAR + jabba::STORAGE, None); // empty ones at the end are not sent
                self.bag = Some(Bag { jabba, problem, health: health.0 as f32 / 10.0, most: most.0 as f32 / 10.0, items });
            }
            News::Eyes { x, y, z, yaw, pitch } => self.eyes = [self.eyes[1], Some(Eyes { at: [x, y, z], yaw, pitch, time: clock::millis() })],
            News::Blind { problem } => (self.blind, self.eyes, self.through) = (problem, [None; 2], None),
            News::Through { entity } => self.through = Some(entity.0 as u32),
            News::Asked { from, here } => {
                let words = if here { "wants you to teleport to them" } else { "wants to teleport to you" };
                self.notify("Teleport", &from, words);
                self.asked = Some((from, here));
            }
            News::Notify { app, title, body } => self.notify(&app, &title, &body),
        }
    }

    fn message(&mut self, from: String, to: String, text: String, time: u64, image: Option<Arc<Pixmap>>) {
        if self.set.airplane {
            return;
        }
        let mine = from == self.me;
        let chat = if to.is_empty() || mine { to } else { from.clone() };
        if !mine && self.reading.as_ref() != Some(&chat) {
            *self.unread.entry(chat.clone()).or_default() += 1;
            let title = if chat.is_empty() { format!("{from} (Everyone)") } else { from.clone() };
            self.notify("Messages", &title, &text);
        }
        self.chats.entry(chat).or_default().push(Message { from, text, time, mine, image });
    }

    pub fn notify(&mut self, app: &str, title: &str, body: &str) {
        let note = Note { app: app.into(), title: title.into(), body: body.into(), at: clock::millis() };
        self.history.insert(0, note.clone());
        self.history.truncate(30);
        if !self.set.notifications || self.set.quiet {
            return;
        }
        self.banners.push_back(note);
        if self.set.sounds {
            self.sounds.extend([("minecraft:block.note_block.chime", 1.6, 0.6), ("minecraft:block.note_block.bell", 2.0, 0.4)]);
        }
    }

    /// The view through the goggles, if there is one just now.
    pub fn view(&self) -> Option<Eyes> {
        let now = clock::millis();
        let new = self.eyes[1].filter(|e| self.watched.is_some() && now < e.time + 1000)?;
        let old = self.eyes[0].filter(|o| (0..3).all(|k| (o.at[k] - new.at[k]).abs() < 4.0)).unwrap_or(new);
        let t = ((now - new.time) as f64 / 50.0).min(1.0);
        let turn = (new.yaw - old.yaw + 180.0).rem_euclid(360.0) - 180.0;
        let at = std::array::from_fn(|k| old.at[k] + (new.at[k] - old.at[k]) * t);
        Some(Eyes { at, yaw: old.yaw + turn * t as f32, pitch: old.pitch + (new.pitch - old.pitch) * t as f32, time: new.time })
    }

    /// The banner to show, for so many milliseconds; the next one's time starts when it is its turn.
    pub fn banner(&mut self, long: u64) -> Option<Note> {
        let now = clock::millis();
        if self.banners.front()?.at + long < now {
            self.banners.pop_front();
            self.banners.front_mut()?.at = now;
        }
        self.banners.front().cloned()
    }

    pub fn click(&mut self) {
        if self.set.haptics {
            self.sounds.push(("minecraft:ui.button.click", 1.8, 0.25));
        }
    }

    pub fn play(&mut self, sound: &'static str, pitch: f32, volume: f32) {
        self.sounds.push((sound, pitch, volume));
    }

    /// The battery drains while the phone is out, faster in the browser, and charges in the pocket.
    pub fn tick(&mut self, host: &mut dyn ClientHost, out: bool, browsing: bool) {
        self.battery = (self.battery + if !out { 0.0002 } else if browsing { -0.00012 } else { -0.00005 }).clamp(0.05, 1.0);
        if let Some(me) = host.local_player().map(|p| p.uuid()) {
            if let Some(name) = host.client_session().client_tab_list().and_then(|l| l.entries.into_iter().find(|e| e.uuid == me)).map(|e| e.name) {
                self.me = name;
            }
        }
        for (name, pitch, volume) in self.sounds.drain(..) {
            let mut sound = SoundPlay::ui(name);
            (sound.pitch, sound.volume) = (pitch, volume);
            let _ = host.play_local_sound(&sound, 0);
        }
        let now = clock::millis();
        if self.watched.as_ref().is_some_and(|w| w.1 < now) {
            self.watched = None;
            (self.eyes, self.through) = ([None; 2], None);
            self.out.push(Order::Look { jabba: String::new() });
        } else if let Some((jabba, _)) = self.watched.clone().filter(|_| now / 50 % 10 == 0) {
            self.out.push(Order::Look { jabba });
        }
        if let Some([x, y, z, yaw, pitch]) = self.through.and_then(|id| super::server::eyes(host, host.entity(id)?)) {
            self.told(News::Eyes { x, y, z, yaw: yaw as f32, pitch: pitch as f32 });
        }
        for order in self.out.drain(..) {
            super::net::send(host, &order);
        }
        if std::mem::take(&mut self.changed) {
            if let (Ok(path), Ok(text)) = (ConfigPath::new(FILE), serde_json::to_vec_pretty(&self.set.write())) {
                let _ = host.data_files().write(&path, &text);
            }
        }
    }
}

const STACKS: AttachmentCodec<mod_api::StackList<mod_api::ItemResource>> = ITEM_STACKS;

pub fn pack(items: Vec<Option<ItemStack>>) -> Vec<u8> {
    let list = items.into_iter().map(|s| s.map(|s| (mod_api::ItemResource::of(&s), s.count()))).collect();
    (STACKS.encode)(&list).ok().and_then(|c| Tag::Compound(c).to_network_bytes().ok()).unwrap_or_default()
}

pub fn unpack(bytes: &[u8]) -> Option<Vec<Option<ItemStack>>> {
    let (Tag::Compound(c), _) = Tag::from_network_bytes(bytes, Some(1 << 20)).ok()? else { return None };
    Some((STACKS.decode)(&c).ok()?.into_iter().map(|s| s.and_then(|(item, count)| item.to_stack(count))).collect())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn settings_survive_and_bad_ones_are_replaced() {
        let mut s = Settings::read(&Value::Null);
        assert!(s.dark && s.notes.len() == 1 && s.bookmarks.len() == 4);
        (s.wallpaper, s.dark, s.notes) = (3, false, vec!["a\nb".into()]);
        let back = Settings::read(&s.write());
        assert!(back.wallpaper == 3 && !back.dark && back.notes == ["a\nb"]);
        let odd = Settings::read(&json!({"brightness": 0, "phoneSize": 99, "notes": 4}));
        assert_eq!((odd.brightness, odd.size, odd.notes.len()), (0.3, 1.2, 1));
    }

    #[test]
    fn messages_find_their_chat() {
        with(|s| {
            s.me = "Me".into();
            let text = |from: &str, to: &str| News::Text { from: from.into(), to: to.into(), text: "hi".into(), time: mod_api::VarLong(1) };
            [text("Ann", "Me"), text("Me", "Ann"), text("Ann", "")].into_iter().for_each(|n| s.told(n));
            assert_eq!((s.chats["Ann"].len(), s.chats[""].len(), s.unread["Ann"], s.unread[""]), (2, 1, 1, 1));
            s.left();
        });
    }
}
