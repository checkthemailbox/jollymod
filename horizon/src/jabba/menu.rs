//! Jabba's screens: his things and jobs (JabbaScreen of the Fabric version), what he shall get, build or tear down, and
//! picking the spot for a schematic.
use super::goods::{self, Good, Kind};
use super::job::{PHASES, Phase};
use super::orders::{self, Entry, Place};
use super::{GEAR, SLOTS, STATE, STORAGE, State, WEAPON, fits};
use crate::ui::{self, DARK, Page, WHITE, bar, cut, inside, panel, scrolled, slot, wrap};
use mod_api::client::widgets::{Button, Outcome, TextField, WidgetId, Widgets};
use mod_api::{
    BlockFace, ClientFolder, ClientHost, ConfigPath, DrawContext, Flow, HostBlockStates, Holder, Host, InteractionAttempt, InteractionKey, InteractionKeyMappingTriggeredEvent, ItemStack, MenuContainer, MenuPart, MenuScreenClickEvent, MenuScreenDrawEvent,
    MenuScreenEvent, MenuScreenTooltipEvent, MenuSlotRulesEvent, RenderLevelStage, RenderLevelStageEvent, Screen, ScreenSlot, Text, WorldDepth, WorldQuad,
};
use std::sync::Mutex;

const ICONS: [&str; 6] = ["helmet", "chestplate", "leggings", "boots", "sword", "pickaxe"];
const NEEDS: [&str; 4] = [
    "He stops working and comes home.",
    "Needs a pickaxe. He digs down and tunnels for ore: an iron one or better goes down to the diamonds.",
    "Needs an axe. He fells trees.",
    "Needs a shovel. He digs sand, gravel, clay and mud.",
];
const PANEL: f32 = 178.0;
const COLUMNS: usize = 5;
const CELL: f32 = 18.0;
/// From here on the buttons pick a block; below they are kinds of work.
const PICK: i32 = 10;

/// What the server wants shown.
pub enum Show {
    Builds(Vec<Entry>),
    Place(Place),
    Fetch(bool),
    Build,
}

static SHOW: Mutex<Vec<Show>> = Mutex::new(Vec::new());

pub fn show(what: Show) {
    SHOW.lock().unwrap().push(what);
}

pub struct Menu;

/// The Jabba whose menu is open: what he does, and his name. Only a tick may look it up.
static OPEN: Mutex<Option<(State, String)>> = Mutex::new(None);

fn state() -> (State, String) {
    OPEN.lock().unwrap().clone().unwrap_or_default()
}

fn look(host: &mut dyn ClientHost) {
    let id = host.screen_extra_data().and_then(|d| d.first_chunk::<4>().map(|b| u32::from_be_bytes(*b)));
    *OPEN.lock().unwrap() = id.map(|id| {
        let state = STATE.get_existing(host, Holder::Entity(id)).ok().flatten().unwrap_or_default();
        (state, host.entity(id).and_then(|e| e.name(host)).unwrap_or_else(|| "Jabba".into()))
    });
}

fn ready(s: &State) -> bool {
    s.kind == Kind::Build as i32 && s.phase == Phase::Ready as i32
}

/// Where the button of a pick is, and the heights of the headings; the last one is that of the words below.
fn picks() -> (Vec<(usize, [f32; 4])>, Vec<(&'static str, f32)>) {
    let (mut cells, mut heads, mut y) = (Vec::new(), Vec::new(), 6.0);
    for (kind, head) in [(Kind::Mine, "Ores and stone"), (Kind::Chop, "Trees"), (Kind::Dig, "Ground")] {
        heads.push((head, y));
        y += 11.0;
        let all: Vec<usize> = (0..goods::PICKS).filter(|&i| goods::choices()[i].kind == kind).collect();
        for (n, &i) in all.iter().enumerate() {
            cells.push((i, [PANEL + (n % COLUMNS) as f32 * CELL, y + (n / COLUMNS) as f32 * CELL, CELL, CELL]));
        }
        y += all.len().div_ceil(COLUMNS) as f32 * CELL + 4.0;
    }
    heads.push(("", y));
    (cells, heads)
}

struct Knob {
    id: i32,
    rect: [f32; 4],
    label: &'static str,
    active: bool,
    tip: String,
}

const FETCH: i32 = Kind::Fetch as i32;
const BUILD: i32 = Kind::Build as i32;
const DESTROY: i32 = Kind::Destroy as i32;

fn knobs(s: &State) -> Vec<Knob> {
    let working = s.kind != 0;
    let mut all: Vec<Knob> = (0..4)
        .map(|i| {
            let column = if i == 0 { 4 } else { i - 1 }; // "come home" goes last
            let trip = if i == 0 { "" } else { " He travels far away first, and brings everything back here." };
            Knob { id: i as i32, rect: [7.0 + column as f32 * 33.0, 39.0, 31.0, 16.0], label: if i == 0 { "Home" } else { Kind::ALL[i].label() }, active: working == (i == 0), tip: NEEDS[i].to_string() + trip }
        })
        .collect();
    let tip = "Send him out for building blocks. Needs no tool. For blocks from the Nether he needs a Nether portal near here, and for those from the End a lit End portal.";
    all.push(Knob { id: FETCH, rect: [136.0, 18.0, 34.0, 16.0], label: "Items", active: !working, tip: tip.into() });
    let tip = "Give him a schematic. He gets the materials, comes back, and builds it where you want it.";
    all.push(Knob { id: BUILD, rect: [106.0, 39.0, 31.0, 16.0], label: "Build", active: !working || ready(s), tip: tip.into() });
    if !working {
        // the text beside it needs the room otherwise
        all.push(Knob { id: DESTROY, rect: [124.0, 57.0, 46.0, 15.0], label: "Destroy", active: true, tip: "He remembers what he built. Pick one and he tears it down again.".into() });
    }
    all
}

#[mod_api::horizon_part]
impl MenuPart for Menu {
    fn menu_slot_rules(&self, host: &dyn Host, event: &mut MenuSlotRulesEvent<'_>) {
        if event.container == MenuContainer::Main {
            event.may_place &= fits(host, event.slot, event.stack);
            if event.slot < GEAR {
                event.max_stack = 1;
            }
        }
    }

    fn menu_button_click(&self, _host: &mut dyn mod_api::ServerHost, event: &mut mod_api::MenuButtonClickEvent<'_>) {
        super::ask_open(event.context.player, super::Ask::Button(event.context.id));
    }

    fn menu_screen(&self, _host: &dyn ClientHost, _event: &mut MenuScreenEvent<'_>) -> Option<Screen> {
        let gear = (0..GEAR).map(|i| {
            let x = 8.0 + i as f32 * CELL + if i >= WEAPON { CELL } else { 0.0 };
            Some(ScreenSlot { position: [x, 18.0], no_item_icon: Some(format!("minecraft:container/slot/{}", ICONS[i])) })
        });
        let pack = (0..STORAGE).map(|i| Some(ScreenSlot { position: [8.0 + (i % 9) as f32 * CELL, 76.0 + (i / 9) as f32 * CELL], no_item_icon: None }));
        Some(Screen { width: PANEL + COLUMNS as f32 * CELL + 8.0, height: 226.0, slots: gear.chain(pack).chain((GEAR + STORAGE..SLOTS).map(|_| Some(ScreenSlot { position: [-9999.0; 2], no_item_icon: None }))).collect(), inventory_x: 8.0, inventory_y: 144.0, own_labels: true, own_background: true, ..Screen::default() })
    }

    fn menu_screen_draw(&self, host: &dyn ClientHost, event: &mut MenuScreenDrawEvent<'_>) {
        let ([x, y], g, (s, name)) = (event.origin, &mut *event.draw, state());
        let mouse = host.cursor();
        let at = [mouse[0] - x, mouse[1] - y];
        panel(g, [x, y, PANEL + COLUMNS as f32 * CELL + 8.0, 226.0]);
        for i in 0..GEAR {
            slot(g, x + 7.0 + i as f32 * CELL + if i >= WEAPON { CELL } else { 0.0 }, y + 17.0, 0xFF8B_8B8B);
        }
        for i in 0..STORAGE * 2 + 9 {
            let row = i / 9;
            slot(g, x + 7.0 + (i % 9) as f32 * CELL, y + [75.0, 143.0, 147.0][row / 3] + (row % 3 + if row == 6 { 3 } else { 0 }) as f32 * CELL, 0xFF8B_8B8B);
        }
        g.text(cut(g, &name, 160.0).to_string().as_str(), [x + 8.0, y + 6.0], DARK, false);
        g.text("Inventory", [x + 8.0, y + 132.0], DARK, false);
        for k in knobs(&s) {
            let r = k.rect;
            let _ = g.widget_button([x + r[0], y + r[1], r[2], r[3]], &Text::literal(k.label), k.active, inside(at, r));
        }
        let (cells, heads) = picks();
        for (i, r) in cells {
            let on = s.picked >> i & 1 != 0;
            g.fill([x + r[0], y + r[1], CELL, CELL], if on { 0xFF1E_7A1E } else if inside(at, r) { WHITE } else { 0xFF8B_8B8B });
            g.fill([x + r[0] + 1.0, y + r[1] + 1.0, CELL - 2.0, CELL - 2.0], if on { 0xFF6F_E06F } else { 0xFFA8_A8A8 });
            if let Some(item) = goods::item(host, &format!("minecraft:{}", goods::choices()[i].icon)) {
                g.item(item, [x + r[0] + 1.0, y + r[1] + 1.0], 16.0);
            }
        }
        let away = format!(", {} blocks away", s.away);
        let doing = match (Kind::ALL[s.kind.rem_euclid(8) as usize], PHASES[s.phase.rem_euclid(5) as usize]) {
            (Kind::None, _) => "Give him a job.".into(),
            _ if ready(&s) => "Press Build to pick the spot.".into(),
            (_, Phase::Out) => format!("Leaving{away}"),
            (_, Phase::Work) => format!("Working{away}"),
            (Kind::Destroy, Phase::Building) => format!("Tearing down{away}"),
            (_, Phase::Building) => format!("Building{away}"),
            _ => format!("Coming home{away}"),
        };
        g.text(&doing, [x + 8.0, y + 60.0], DARK, false);
        for (head, hy) in &heads {
            g.text(head, [x + PANEL, y + hy], DARK, false);
        }
        let (below, words) = (y + heads.last().unwrap().1, if s.picked != 0 { ["He goes only", "for green ones."] } else { ["Pick blocks, or", "he takes any."] });
        g.text(words[0], [x + PANEL, below + 2.0], DARK, false);
        g.text(words[1], [x + PANEL, below + 12.0], DARK, false);
    }

    fn menu_screen_click(&self, _host: &dyn ClientHost, event: &mut MenuScreenClickEvent<'_>) -> Option<i32> {
        if event.right {
            return None;
        }
        let (s, _) = state();
        if s.kind == 0 {
            if let Some((i, _)) = picks().0.into_iter().find(|c| inside(event.at, c.1)) {
                return Some(PICK + i as i32);
            }
        }
        let knob = knobs(&s).into_iter().find(|k| k.active && inside(event.at, k.rect))?;
        match knob.id {
            FETCH => show(Show::Fetch(s.end)),
            BUILD if !ready(&s) => show(Show::Build),
            id => return Some(id),
        }
        None
    }

    fn menu_screen_tooltip(&self, host: &dyn ClientHost, event: &mut MenuScreenTooltipEvent<'_>) {
        let (s, _) = state();
        if let Some(k) = knobs(&s).into_iter().find(|k| inside(event.at, k.rect)) {
            // the game does not break lines here
            let mut line = String::new();
            for word in k.tip.split(' ') {
                if line.len() + word.len() > 34 {
                    event.lines.push(std::mem::take(&mut line));
                }
                line += if line.is_empty() { "" } else { " " };
                line += word;
            }
            event.lines.push(line);
        } else if let Some((i, _)) = picks().0.into_iter().find(|c| inside(event.at, c.1)) {
            event.lines.extend(item_name(host, goods::choices()[i].icon));
        }
    }
}

fn item_name(host: &dyn ClientHost, name: &str) -> Option<String> {
    Some(host.hover_name(&ItemStack::of(goods::item(host, &format!("minecraft:{name}"))?)))
}

/// Opens what was asked for, and works on the spot for a build.
pub fn tick(host: &mut dyn ClientHost) {
    look(host);
    for what in std::mem::take(&mut *SHOW.lock().unwrap()) {
        match what {
            Show::Fetch(end) => ui::open(Box::new(Fetch::new(host, end)), true),
            Show::Build => ui::open(Box::new(Build::new(host)), true),
            Show::Builds(all) => ui::open(Box::new(Builds::new(all)), true),
            Show::Place(what) => {
                *PLACING.lock().unwrap() = Some(Placing { what, turn: 0, quiet: 10, corner: None, chosen: false });
                host.close_screen();
            }
        }
    }
    placing(host);
}

// ---------------------------------------------------------------- lists

/// The upper left corner of a screen in the middle.
fn corner(g: &dyn DrawContext, w: f32, h: f32) -> [f32; 2] {
    let [gw, gh] = g.size();
    [((gw - w) / 2.0).floor(), ((gh - h) / 2.0).floor()]
}

fn field(what: &str) -> TextField {
    let mut field = TextField::new([0.0; 4], 60);
    field.suggestion = Some("Search...".into());
    field.message = what.into();
    field
}

/// The words in the search field, and its grey hint only while it is empty.
fn searched(widgets: &mut Widgets, id: WidgetId) -> String {
    let Some(field) = widgets.text_field_mut(id) else { return String::new() };
    let words = field.value().trim().to_lowercase();
    field.suggestion = field.value().is_empty().then(|| "Search...".into());
    words
}

struct Fetch {
    widgets: Widgets,
    search: WidgetId,
    steps: [WidgetId; 4],
    send: WidgetId,
    all: Vec<(&'static Good, ItemStack, String)>,
    found: Vec<usize>,
    picked: Option<usize>,
    count: u32,
    row: usize,
    at: [f32; 2],
    go: bool,
}

const STEPS: [i32; 4] = [-16, -1, 1, 16];
const ACROSS: usize = 9;
const ROWS: usize = 6;

impl Fetch {
    /// `end`: whether he knows a way there; its blocks are not on the list otherwise.
    fn new(host: &dyn ClientHost, end: bool) -> Fetch {
        let mut widgets = Widgets::new();
        let search = widgets.add_text_field(field("Search"));
        let steps = STEPS.map(|s| widgets.add_button(Button::new([0.0; 4], Text::literal(format!("{s:+}")))));
        let send = widgets.add_button(Button::new([0.0; 4], Text::literal("Send")));
        widgets.set_focus(host, Some(search));
        let all: Vec<_> = goods::goods().iter().filter(|g| g.listed && (end || g.level != 2)).filter_map(|g| Some((g, ItemStack::of(goods::item(host, &format!("minecraft:{}", g.name))?), item_name(host, g.name)?))).collect();
        Fetch { widgets, search, steps, send, found: (0..all.len()).collect(), all, picked: None, count: 1, row: 0, at: [0.0; 2], go: false }
    }

    fn rows(&self) -> usize {
        self.found.len().div_ceil(ACROSS)
    }

    fn under(&self, at: [f32; 2]) -> Option<usize> {
        let (c, r) = ((at[0] - self.at[0] - 8.0) / CELL, (at[1] - self.at[1] - 40.0) / CELL);
        let inside = (0.0..ACROSS as f32).contains(&c) && (0.0..ROWS as f32).contains(&r);
        inside.then(|| self.found.get((self.row + r as usize) * ACROSS + c as usize).copied()).flatten()
    }

    fn did(&mut self, what: Outcome) {
        match what {
            Outcome::Changed(_) => {
                let wanted = searched(&mut self.widgets, self.search);
                self.found = (0..self.all.len()).filter(|&i| self.all[i].2.to_lowercase().contains(&wanted)).collect();
                self.row = 0;
            }
            Outcome::Pressed(id) if id == self.send => self.go = true,
            Outcome::Pressed(id) => {
                if let (Some(i), Some(p)) = (self.steps.iter().position(|&s| s == id), self.picked) {
                    let count = if STEPS[i] == 16 && self.count == 1 { 16 } else { self.count as i32 + STEPS[i] };
                    self.count = count.clamp(1, self.all[p].0.most as i32) as u32;
                }
            }
            _ => {}
        }
    }
}

impl Page for Fetch {
    fn draw(&mut self, host: &dyn ClientHost, g: &mut dyn DrawContext, mouse: [f32; 2]) {
        const W: f32 = 190.0;
        self.at = corner(g, W, 208.0);
        let [x, y] = self.at;
        panel(g, [x, y, W, 208.0]);
        g.text("What should Jabba get?", [x + 8.0, y + 8.0], DARK, false);
        if let Some(f) = self.widgets.text_field_mut(self.search) {
            f.rect = [x + 8.0, y + 20.0, W - 16.0, 16.0];
        }
        for (i, id) in self.steps.into_iter().enumerate() {
            let b = self.widgets.button_mut(id).unwrap();
            (b.rect, b.active) = ([x + 8.0 + i as f32 * 26.0 + if i < 2 { 0.0 } else { 28.0 }, y + 184.0, 24.0, 16.0], self.picked.is_some());
        }
        let b = self.widgets.button_mut(self.send).unwrap();
        (b.rect, b.active) = ([x + W - 50.0, y + 184.0, 42.0, 16.0], self.picked.is_some());
        let over = self.under(mouse);
        for i in 0..ACROSS * ROWS {
            let item = self.found.get(self.row * ACROSS + i).copied();
            let [sx, sy] = [x + 8.0 + (i % ACROSS) as f32 * CELL, y + 40.0 + (i / ACROSS) as f32 * CELL];
            slot(g, sx, sy, if item.is_some() && item == self.picked { 0xFF5F_A83C } else if item.is_some() && item == over { 0xFFB5_B5B5 } else { 0xFF8B_8B8B });
            if let Some(n) = item {
                g.item_stack(&self.all[n].1, [sx + 1.0, sy + 1.0], 16.0);
            }
        }
        bar(g, [x + 174.0, y + 40.0, 6.0, ROWS as f32 * CELL], self.row, ROWS, self.rows());
        match self.picked.map(|p| &self.all[p]) {
            None => g.text("Click an item to pick it.", [x + 8.0, y + 155.0], DARK, false),
            Some((good, stack, name)) => {
                g.item_stack(stack, [x + 8.0, y + 154.0], 16.0);
                g.text(cut(g, name, W - 40.0).to_string().as_str(), [x + 28.0, y + 153.0], DARK, false);
                let seconds = (good.seconds * self.count as f64) as i32;
                let craft = if seconds == 0 { String::new() } else if seconds < 60 { format!(", {seconds} s") } else { format!(", {} min", (seconds + 30) / 60) };
                let trip = [format!(", most {}", good.most), ", Nether trip".into(), ", End trip".into()][good.level].clone();
                g.text(&format!("Mining{craft}{trip}"), [x + 28.0, y + 164.0], 0xFF60_6060, false);
                let count = self.count.to_string();
                g.text(&count, [x + 73.0 - g.text_width(&count) / 2.0, y + 188.0], WHITE, true);
            }
        }
        let _ = self.widgets.draw(g, host, mouse);
        if let Some(n) = over {
            let _ = g.gui_tooltip(&[Text::literal(&self.all[n].2)], mouse);
        }
    }

    fn press(&mut self, host: &dyn ClientHost, at: [f32; 2], button: i32, modifiers: u32) {
        if let Some(n) = self.under(at) {
            (self.picked, self.count) = (Some(n), self.count.min(self.all[n].0.most));
            return;
        }
        let what = self.widgets.mouse_pressed(host, at, button, modifiers);
        self.did(what);
    }

    fn scroll(&mut self, _: &dyn ClientHost, _: [f32; 2], by: f32) {
        self.row = scrolled(self.row, by, ROWS, self.rows());
    }

    fn key(&mut self, host: &dyn ClientHost, key: &str, modifiers: u32) -> bool {
        let what = self.widgets.key_pressed(host, key, modifiers);
        self.did(what);
        key != "key.keyboard.escape"
    }

    fn typed(&mut self, host: &dyn ClientHost, c: char) {
        let what = self.widgets.char_typed(host, c);
        self.did(what);
    }

    fn tick(&mut self, host: &mut dyn ClientHost) -> bool {
        if let Some(p) = self.picked.filter(|_| self.go) {
            orders::fetch(host, &format!("minecraft:{}", self.all[p].0.name), self.count); // the server closes the menu when he goes
        }
        !self.go
    }
}

/// The schematics are in the mod's own folder: Horizon lets a mod read no other one.
struct Build {
    widgets: Widgets,
    search: WidgetId,
    folder: WidgetId,
    send: WidgetId,
    all: Vec<(String, u64)>,
    found: Vec<usize>,
    picked: Option<usize>,
    row: usize,
    at: [f32; 2],
    problem: &'static str,
    show: bool,
    go: bool,
}

const LIST: f32 = 204.0;

impl Build {
    fn new(host: &dyn ClientHost) -> Build {
        let mut widgets = Widgets::new();
        let search = widgets.add_text_field(field("Search"));
        let folder = widgets.add_button(Button::new([0.0; 4], Text::literal("Open folder")));
        let send = widgets.add_button(Button::new([0.0; 4], Text::literal("Send")));
        widgets.set_focus(host, Some(search));
        let mut build = Build { widgets, search, folder, send, all: Vec::new(), found: Vec::new(), picked: None, row: 0, at: [0.0; 2], problem: "", show: false, go: false };
        build.list(host);
        build
    }

    fn list(&mut self, host: &dyn ClientHost) {
        let files = host.data_files();
        let mut after: Option<String> = None;
        self.all.clear();
        while let Ok(page) = files.list(&ConfigPath::root(), after.as_deref(), 256) {
            let Some(last) = page.last() else { break };
            after = Some(last.name.clone());
            self.all.extend(page.into_iter().filter(|e| [".litematic", ".schem", ".nbt"].iter().any(|end| e.name.to_lowercase().ends_with(end))).map(|e| (e.name, e.stat.len)));
        }
        self.filter();
    }

    fn filter(&mut self) {
        let wanted = searched(&mut self.widgets, self.search);
        self.found = (0..self.all.len()).filter(|&i| self.all[i].0.to_lowercase().contains(&wanted)).collect();
        self.row = 0;
    }

    fn did(&mut self, what: Outcome) {
        match what {
            Outcome::Changed(_) => self.filter(),
            Outcome::Pressed(id) if id == self.folder => self.show = true,
            Outcome::Pressed(id) if id == self.send => self.go = true,
            _ => {}
        }
    }

    fn send(&mut self, host: &mut dyn ClientHost) -> bool {
        self.go = false;
        let Some((name, size)) = self.picked.map(|p| self.all[p].clone()) else { return false };
        if size > super::plan::MAX_FILE as u64 {
            self.problem = "Too big: at most 4 MB.";
            return false;
        }
        let Some(file) = ConfigPath::new(&name).ok().and_then(|p| host.data_files().read(&p).ok()).filter(|f| !f.is_empty()) else {
            self.problem = "Can't read that file.";
            return false;
        };
        orders::build(host, name.rsplit_once('.').map_or(&name, |n| n.0), &file); // the server closes the menu when he goes
        true
    }
}

/// The row of a list under the mouse.
fn row_at(corner: [f32; 2], top: f32, high: f32, shown: usize, at: [f32; 2]) -> Option<usize> {
    inside(at, [corner[0] + 8.0, corner[1] + top, LIST, high * shown as f32]).then(|| ((at[1] - corner[1] - top) / high) as usize)
}

/// The background of a row: picked, under the mouse, or none.
fn mark(g: &mut dyn DrawContext, rect: [f32; 4], picked: bool, over: bool) {
    if picked || over {
        g.fill(rect, if picked { 0xFF3F_7A28 } else { 0xFF6E_6E6E });
    }
}

impl Page for Build {
    fn draw(&mut self, host: &dyn ClientHost, g: &mut dyn DrawContext, mouse: [f32; 2]) {
        self.at = corner(g, 230.0, 200.0);
        let [x, y] = self.at;
        panel(g, [x, y, 230.0, 200.0]);
        g.text("What should Jabba build?", [x + 8.0, y + 8.0], DARK, false);
        self.widgets.text_field_mut(self.search).unwrap().rect = [x + 8.0, y + 20.0, 214.0, 16.0];
        self.widgets.button_mut(self.folder).unwrap().rect = [x + 8.0, y + 176.0, 74.0, 16.0];
        let send = self.widgets.button_mut(self.send).unwrap();
        (send.rect, send.active) = ([x + 180.0, y + 176.0, 42.0, 16.0], self.picked.is_some());
        g.fill([x + 8.0, y + 40.0, LIST, 126.0], 0xFF8B_8B8B);
        let over = row_at(self.at, 40.0, 14.0, 9, mouse);
        for (i, &n) in self.found.iter().skip(self.row).take(9).enumerate() {
            let ry = y + 40.0 + i as f32 * 14.0;
            mark(g, [x + 8.0, ry, LIST, 14.0], self.picked == Some(n), over == Some(i));
            g.text(cut(g, &self.all[n].0, LIST - 6.0).to_string().as_str(), [x + 11.0, ry + 3.0], WHITE, false);
        }
        if self.found.is_empty() {
            let words = if self.all.is_empty() { "Press Open folder, put .litematic, .schem or structure .nbt files there, then open this again." } else { "Nothing found." };
            for (i, line) in wrap(g, words, LIST - 12.0).iter().enumerate() {
                g.text(line, [x + 14.0, y + 48.0 + i as f32 * 9.0], WHITE, false);
            }
        }
        bar(g, [x + 216.0, y + 40.0, 6.0, 126.0], self.row, 9, self.found.len());
        g.text(cut(g, self.problem, 92.0), [x + 86.0, y + 180.0], 0xFFA0_1010, false);
        let _ = self.widgets.draw(g, host, mouse);
    }

    fn press(&mut self, host: &dyn ClientHost, at: [f32; 2], button: i32, modifiers: u32) {
        if let Some(&n) = row_at(self.at, 40.0, 14.0, 9, at).and_then(|r| self.found.get(self.row + r)) {
            (self.picked, self.problem) = (Some(n), "");
            return;
        }
        let what = self.widgets.mouse_pressed(host, at, button, modifiers);
        self.did(what);
    }

    fn scroll(&mut self, _: &dyn ClientHost, _: [f32; 2], by: f32) {
        self.row = scrolled(self.row, by, 9, self.found.len());
    }

    fn key(&mut self, host: &dyn ClientHost, key: &str, modifiers: u32) -> bool {
        let what = self.widgets.key_pressed(host, key, modifiers);
        self.did(what);
        key != "key.keyboard.escape"
    }

    fn typed(&mut self, host: &dyn ClientHost, c: char) {
        let what = self.widgets.char_typed(host, c);
        self.did(what);
    }

    fn tick(&mut self, host: &mut dyn ClientHost) -> bool {
        if std::mem::take(&mut self.show) {
            host.open_folder(ClientFolder::Data);
        }
        !(self.go && self.send(host))
    }
}

struct Builds {
    widgets: Widgets,
    destroy: WidgetId,
    all: Vec<Entry>,
    picked: Option<usize>,
    /// The first press only asks.
    sure: bool,
    row: usize,
    at: [f32; 2],
    go: bool,
}

impl Builds {
    fn new(all: Vec<Entry>) -> Builds {
        let mut widgets = Widgets::new();
        let destroy = widgets.add_button(Button::new([0.0; 4], Text::literal("Destroy")));
        Builds { widgets, destroy, all, picked: None, sure: false, row: 0, at: [0.0; 2], go: false }
    }

    fn did(&mut self, what: Outcome) {
        if matches!(what, Outcome::Pressed(_)) {
            (self.go, self.sure) = (self.sure, true);
        }
    }
}

impl Page for Builds {
    fn draw(&mut self, host: &dyn ClientHost, g: &mut dyn DrawContext, mouse: [f32; 2]) {
        self.at = corner(g, 230.0, 180.0);
        let [x, y] = self.at;
        panel(g, [x, y, 230.0, 180.0]);
        g.text("What should Jabba destroy?", [x + 8.0, y + 8.0], DARK, false);
        g.fill([x + 8.0, y + 22.0, LIST, 120.0], 0xFF8B_8B8B);
        let over = row_at(self.at, 22.0, 24.0, 5, mouse);
        for (i, b) in self.all.iter().skip(self.row).take(5).enumerate() {
            let ry = y + 22.0 + i as f32 * 24.0;
            mark(g, [x + 8.0, ry, LIST, 24.0], self.picked == Some(self.row + i), over == Some(i));
            g.text(cut(g, &b.name, LIST - 6.0).to_string().as_str(), [x + 11.0, ry + 3.0], WHITE, false);
            let place = if b.here { format!("at {} {} {}", b.x.0, b.y.0, b.z.0) } else { "in another dimension".into() };
            g.text(&format!("{} blocks, {place}", b.blocks.0), [x + 11.0, ry + 13.0], 0xFFD8_D8D8, false);
        }
        if self.all.is_empty() {
            for (i, line) in wrap(g, "He has not built anything that he remembers. Press Build and give him a schematic.", LIST - 12.0).iter().enumerate() {
                g.text(line, [x + 14.0, y + 30.0 + i as f32 * 9.0], WHITE, false);
            }
        }
        bar(g, [x + 216.0, y + 22.0, 6.0, 120.0], self.row, 5, self.all.len());
        let b = self.widgets.button_mut(self.destroy).unwrap();
        (b.rect, b.active, b.label) = ([x + 132.0, y + 154.0, 90.0, 16.0], self.picked.is_some(), Text::literal(if self.sure { "Sure? Destroy!" } else { "Destroy" }));
        let _ = self.widgets.draw(g, host, mouse);
    }

    fn press(&mut self, host: &dyn ClientHost, at: [f32; 2], button: i32, modifiers: u32) {
        if let Some(n) = row_at(self.at, 22.0, 24.0, 5, at).map(|r| self.row + r).filter(|&n| n < self.all.len()) {
            (self.picked, self.sure) = (Some(n), false);
            return;
        }
        let what = self.widgets.mouse_pressed(host, at, button, modifiers);
        self.did(what);
    }

    fn scroll(&mut self, _: &dyn ClientHost, _: [f32; 2], by: f32) {
        self.row = scrolled(self.row, by, 5, self.all.len());
    }

    fn key(&mut self, host: &dyn ClientHost, key: &str, modifiers: u32) -> bool {
        let what = self.widgets.key_pressed(host, key, modifiers);
        self.did(what);
        what.handled()
    }

    fn tick(&mut self, host: &mut dyn ClientHost) -> bool {
        if let Some(p) = self.picked.filter(|_| self.go) {
            orders::destroy(host, &self.all[p].id);
        }
        !self.go
    }
}

// ---------------------------------------------------------------- picking the spot

pub fn step(face: BlockFace) -> [i32; 3] {
    match face {
        BlockFace::Down => [0, -1, 0],
        BlockFace::Up => [0, 1, 0],
        BlockFace::North => [0, 0, -1],
        BlockFace::South => [0, 0, 1],
        BlockFace::West => [-1, 0, 0],
        _ => [1, 0, 0],
    }
}

struct Placing {
    what: Place,
    /// Quarter turns.
    turn: i32,
    /// Ticks in which clicks do not count yet, or do nothing any more.
    quiet: i32,
    /// Its lowest corner, when it stands centred on the block that the player looks at.
    corner: Option<[i32; 3]>,
    chosen: bool,
}

impl Placing {
    fn size(&self) -> [i32; 3] {
        let (x, y, z) = (self.what.x.0, self.what.y.0, self.what.z.0);
        if self.turn & 1 == 0 { [x, y, z] } else { [z, y, x] }
    }
}

static PLACING: Mutex<Option<Placing>> = Mutex::new(None);

fn placing(host: &mut dyn ClientHost) {
    let mut placing = PLACING.lock().unwrap();
    let Some(p) = placing.as_mut() else { return };
    p.quiet = (p.quiet - 1).max(0);
    let Some(player) = host.local_player().filter(|_| p.quiet > 0 || host.current_screen().is_none()) else {
        *placing = None; // opening any menu cancels
        return;
    };
    if p.what.name.is_empty() && p.quiet == 0 {
        *placing = None;
        return;
    }
    if p.what.name.is_empty() {
        return; // built already: only the click must not do anything else
    }
    let _ = host.show_action_bar(Text::literal("Right-click: build here. Left-click: turn. E: cancel."));
    let e = player.entity();
    p.corner = e.pick(host, 60.0).filter(|h| !h.miss).and_then(|hit| {
        let state = e.level(host)?.block_state(host, hit.block)?;
        let mut at = hit.block;
        if host.block_states().replaceable(state) != Some(true) {
            let n = step(hit.face);
            at = std::array::from_fn(|k| at[k] + n[k]);
        }
        let size = p.size();
        Some([at[0] - size[0] / 2, at[1], at[2] - size[2] / 2])
    });
    if let (true, Some(at)) = (std::mem::take(&mut p.chosen), p.corner) {
        orders::placed(host, p.what.jabba.0, at, p.turn);
        (p.what.name, p.corner, p.quiet) = (String::new(), None, 10);
    }
}

/// The mouse buttons turn and place it.
pub fn clicked(event: &mut InteractionKeyMappingTriggeredEvent) -> Flow {
    let mut placing = PLACING.lock().unwrap();
    let Some(p) = placing.as_mut() else { return Flow::Continue };
    if p.quiet == 0 && event.attempt == InteractionAttempt::Press {
        match event.key {
            InteractionKey::Attack => p.turn = (p.turn + 1) % 4,
            InteractionKey::Use => p.chosen = true,
            _ => {}
        }
    }
    event.swing_hand = false;
    Flow::Cancel
}

/// The outline of what he will build, and in red the corner where the schematic's own north-west is, so that the turn shows.
pub fn outline(event: &mut RenderLevelStageEvent<'_>) {
    if event.stage != RenderLevelStage::AfterTranslucentBlocks {
        return;
    }
    let placing = PLACING.lock().unwrap();
    let Some((p, at)) = placing.as_ref().and_then(|p| Some((p, p.corner?))) else { return };
    let (lo, size) = (at.map(|v| v as f64), p.size().map(|v| v as f64));
    let hi: [f64; 3] = std::array::from_fn(|k| lo[k] + size[k]);
    let mut quads = Vec::new();
    let mut solid = |lo: [f64; 3], hi: [f64; 3], color: u32| {
        for axis in 0..3 {
            let (u, v) = ((axis + 1) % 3, (axis + 2) % 3);
            for side in [lo[axis], hi[axis]] {
                let corners = [(lo[u], lo[v]), (hi[u], lo[v]), (hi[u], hi[v]), (lo[u], hi[v])].map(|(a, b)| {
                    let mut c = [side; 3];
                    (c[u], c[v]) = (a, b);
                    c
                });
                quads.push(WorldQuad::new(corners, color, WorldDepth::ThroughWalls));
            }
        }
    };
    solid(lo, hi, 0x306F_E06F);
    const THIN: f64 = 0.04;
    for axis in 0..3 {
        let (u, v) = ((axis + 1) % 3, (axis + 2) % 3);
        for (a, b) in [(lo[u], lo[v]), (hi[u], lo[v]), (lo[u], hi[v]), (hi[u], hi[v])] {
            let (mut from, mut to) = (lo, hi);
            (from[u], to[u], from[v], to[v]) = (a - THIN, a + THIN, b - THIN, b + THIN);
            solid(from, to, 0xFF6F_E06F);
        }
    }
    let x = if p.turn == 1 || p.turn == 2 { hi[0] - 1.0 } else { lo[0] };
    let z = if p.turn >= 2 { hi[2] - 1.0 } else { lo[2] };
    solid([x, lo[1], z], [x + 1.0, lo[1] + 1.0, z + 1.0], 0xC0FF_4040);
    let _ = event.draw.quads(&quads);
}
