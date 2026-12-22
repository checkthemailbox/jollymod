//! The JollyPhone: a phone held up over the game, with its lock screen, home screen and apps (PhoneScreen of the Fabric version).
//! It is drawn in units of its own, 200 by 420, at the real pixels of the window.
mod apps;
pub mod browser;
pub mod canvas;
pub mod look;
mod messages;
pub mod net;
pub mod photos;
pub mod server;
mod settings;
pub mod state;

use crate::ui::{self, Page};
use crate::clock;
use canvas::*;
use look::{glyph, icon, inside};
use mod_api::{CameraPoseEvent, ClientHost, DrawContext, Holder, KeyRegistration, Registrar, RenderGuiPostEvent};
use state::State;
use std::sync::Mutex;
use tiny_skia::{FillRule, PathBuilder, Rect};

pub const W: f32 = 200.0;
pub const H: f32 = 420.0;
const BEZEL: f32 = 7.0;
/// The height of the bar with the time and the battery.
pub const STATUS: f32 = 20.0;
const FRAME_R: f32 = 36.0;
const SCREEN_R: f32 = 30.0;
/// Room around the frame for its shadow and buttons.
const PAD: f32 = 6.0;
const ICON: f32 = 38.0;
pub const FRAMES: [(&str, u32); 6] =
    [("Christmas Red", 0xFF9E1B32), ("Silver", 0xFFD9D9DE), ("Midnight", 0xFF2C2C30), ("Gold", 0xFFE3C58A), ("Pine Green", 0xFF1F5C3A), ("Frost Blue", 0xFF5B7DB1)];

/// Each app's name, symbol and colour. The last four are in the dock.
const APPS: [(&str, &str, u32); 17] = [
    ("Contacts", "people", 0xFF8E8E93),
    ("Teleport", "teleport", PURPLE),
    ("Santa", "santa", 0xFFD62D3A),
    ("Weather", "weather", 0xFF3A8DFF),
    ("Clock", "clock", 0xFF1C1C1E),
    ("Maps", "maps", 0xFF34C759),
    ("Photos", "photos", WHITE),
    ("Calculator", "calculator", 0xFF1C1C1E),
    ("Notes", "notes", 0xFFFFD60A),
    ("Jabbas", "jabba", 0xFF6B8E3A),
    ("Jabba Cam", "jabbacam", 0xFF2B2B30),
    ("Jabba Bag", "jabbabag", 0xFF4E6B2C),
    ("Roadside", "roadside", 0xFF2E9E4F),
    ("Messages", "messages", GREEN),
    ("Browser", "browser", 0xFF1E90FF),
    ("Camera", "camera", 0xFF3A3A3C),
    ("Settings", "settings", 0xFF8E8E93),
];
const DOCK: usize = 13;

/// What an app may use while it draws or is touched.
pub struct Cx<'a> {
    pub host: &'a dyn ClientHost,
    pub s: &'a mut State,
    pub mouse: [f32; 2],
    /// The left and the top of the screen in pixels of the window, and how many of them a unit is.
    pub place: [f32; 3],
    /// The app to go to, and for Messages whose chat to open.
    pub go: Option<(&'static str, Option<String>)>,
}

/// An app. Places are in units of the phone, from the top left of its screen.
pub trait App: Send {
    fn draw(&mut self, g: &mut Canvas, c: &mut Cx);
    fn open(&mut self, _c: &mut Cx, _with: Option<String>) {}
    fn close(&mut self, _s: &mut State) {}
    fn tick(&mut self, _host: &mut dyn ClientHost, _s: &mut State) {}
    fn badge(&self, _s: &State) -> u32 {
        0
    }
    /// White letters in the bar at the top?
    fn light(&self, dark: bool) -> bool {
        dark
    }
    fn click(&mut self, _c: &mut Cx, _button: i32) {}
    fn release(&mut self, _c: &mut Cx, _button: i32) {}
    fn drag(&mut self, _c: &mut Cx, _by: [f32; 2]) {}
    fn scroll(&mut self, _c: &mut Cx, _by: f32) {}
    fn key(&mut self, _c: &mut Cx, _key: &str, _modifiers: u32) -> bool {
        false
    }
    fn key_up(&mut self, _c: &mut Cx, _key: &str, _modifiers: u32) {}
    fn typed(&mut self, _c: &mut Cx, _letter: char) {}
    fn dropped(&mut self, _files: &[std::path::PathBuf]) {}
    /// One step back within the app. False if there is none, and the phone goes home.
    fn back(&mut self, _c: &mut Cx) -> bool {
        false
    }
    /// What only the game can draw, over the rest: `place` turns units of the phone into the interface's pixels.
    fn over(&mut self, _g: &mut dyn DrawContext, _s: &State, _place: &dyn Fn(f32, f32) -> [f32; 2], _scale: f32) {}
}

fn all_apps() -> Vec<Box<dyn App>> {
    vec![
        Box::new(apps::People::default()),
        Box::new(apps::Teleport),
        Box::new(apps::Santa),
        Box::new(apps::Weather),
        Box::new(apps::Clock::default()),
        Box::new(apps::Maps),
        Box::new(apps::Photos::default()),
        Box::new(apps::Calculator::default()),
        Box::new(apps::Notes::default()),
        Box::new(apps::Jabbas::default()),
        Box::new(apps::JabbaCam::default()),
        Box::new(apps::JabbaBag::default()),
        Box::new(apps::Roadside),
        Box::new(messages::Messages::default()),
        Box::new(browser::Browser::default()),
        Box::new(apps::Camera::default()),
        Box::new(settings::SettingsApp::default()),
    ]
}

/// The title of an app, and the way back if there is one. Gives the height under it.
pub fn header(g: &mut Canvas, title: &str, back: Option<&str>) -> f32 {
    if let Some(back) = back {
        g.text(&format!("‹ {back}"), 8.0, STATUS + 2.0, BLUE, 0.95);
    }
    g.text(title, 12.0, STATUS + 16.0, g.ink(), 1.75);
    STATUS + 34.0
}

/// The app that was open when the phone was put away.
static LAST: Mutex<Option<usize>> = Mutex::new(None);

struct Phone {
    screen: Canvas,
    frame: Canvas,
    /// The size and colour the frame was drawn with.
    framed: Option<(u32, usize)>,
    apps: Vec<Box<dyn App>>,
    app: Option<usize>,
    /// The app that has been told it is open.
    running: bool,
    locked: bool,
    opened: u64,
    closing: Option<u64>,
    /// When the app or the home screen came up.
    since: u64,
    unlocking: Option<u64>,
    pressed: Option<[f32; 2]>,
    last: [f32; 2],
    /// Where it is, in pixels of the interface, and how many of them a unit is.
    left: f32,
    top: f32,
    scale: f32,
    place: [f32; 3],
}

fn ease(from: u64, long: f32) -> f32 {
    (clock::millis().saturating_sub(from) as f32 / long).clamp(0.0, 1.0)
}

fn lerp(t: f32, a: f32, b: f32) -> f32 {
    a + (b - a) * t
}

/// The left side of a column of icons.
fn column(i: usize) -> f32 {
    let gap = (W - 4.0 * ICON) / 5.0;
    (gap + i as f32 * (ICON + gap)).round()
}

fn place(app: usize) -> [f32; 2] {
    if app >= DOCK { [column(app - DOCK), H - 57.0] } else { [column(app % 4), 106.0 + (app / 4) as f32 * (ICON + 22.0)] }
}

/// The symbol and the colour of an app, by the name in a notification.
fn look_of(name: &str) -> (&'static str, u32) {
    let name = if name == "Santa Tracker" { "Santa" } else { name };
    APPS.iter().find(|a| a.0 == name).map_or(("messages", GREEN), |a| (a.1, a.2))
}

impl Phone {
    fn new() -> Phone {
        let now = clock::millis();
        Phone {
            screen: Canvas::new("jollymod:phone"),
            frame: Canvas::new("jollymod:phone_frame"),
            framed: None,
            apps: all_apps(),
            app: *LAST.lock().unwrap(),
            running: false,
            locked: state::with(|s| s.set.lock),
            opened: now,
            closing: None,
            since: now,
            unlocking: None,
            pressed: None,
            last: [0.0; 2],
            left: 0.0,
            top: 0.0,
            scale: 1.0,
            place: [0.0; 3],
        }
    }

    fn at(&self, mouse: [f32; 2]) -> [f32; 2] {
        [(mouse[0] - self.left) / self.scale - BEZEL, (mouse[1] - self.top) / self.scale - BEZEL]
    }

    /// The app that is on the screen.
    fn active(&mut self) -> Option<&mut Box<dyn App>> {
        if self.locked { None } else { self.app.map(|i| &mut self.apps[i]) }
    }

    /// Lets the app do something, and goes where it wants to.
    fn give<T>(&mut self, host: &dyn ClientHost, mouse: [f32; 2], f: impl FnOnce(&mut dyn App, &mut Cx) -> T) -> Option<T> {
        let mouse = self.at(mouse);
        let place = self.place;
        let app = self.app.filter(|_| !self.locked)?;
        state::with(|s| {
            let mut c = Cx { host, s, mouse, place, go: None };
            let done = f(&mut *self.apps[app], &mut c);
            let go = c.go.take();
            if let Some((name, with)) = go {
                self.launch(host, s, APPS.iter().position(|a| a.0 == name).unwrap(), with);
            }
            Some(done)
        })
    }

    fn launch(&mut self, host: &dyn ClientHost, s: &mut State, app: usize, with: Option<String>) {
        self.home(s);
        self.app = Some(app);
        self.running = true;
        s.click();
        self.apps[app].open(&mut Cx { host, s, mouse: [-1.0; 2], place: [0.0; 3], go: None }, with);
    }

    fn home(&mut self, s: &mut State) {
        if let Some(app) = self.app.take().filter(|_| self.running) {
            self.apps[app].close(s);
        }
        self.running = false;
        self.since = clock::millis();
    }

    fn put_away(&mut self) {
        self.closing.get_or_insert_with(clock::millis);
    }

    fn layout(&mut self, [w, h]: [f32; 2], size: f32) {
        let total = H + BEZEL * 2.0;
        self.scale = (h * 0.9 / total * size).max(0.4).min((h - 4.0) / total);
        let slide = self.closing.map_or_else(|| 1.0 - ease(self.opened, 220.0), |c| ease(c, 180.0)).powi(2);
        self.left = (w - (W + BEZEL * 2.0) * self.scale) / 2.0;
        self.top = h - total * self.scale - h * 0.03 + slide * h;
    }

    fn picture(&mut self, host: &dyn ClientHost, s: &mut State, mouse: [f32; 2]) {
        let place = self.place;
        let g = &mut self.screen;
        g.dark = s.set.dark;
        g.fill(0.0, 0.0, W, H, BLACK);
        let light = self.locked || self.app.is_none_or(|a| self.apps[a].light(s.set.dark));
        if self.locked {
            self.lock_screen(s);
        } else if let Some(app) = self.app {
            let t = ease(self.since, 180.0);
            let k = lerp(t * (2.0 - t), 0.6, 1.0);
            let g = &mut self.screen;
            g.push();
            g.translate(W / 2.0 * (1.0 - k), H / 2.0 * (1.0 - k));
            g.scale(k, k);
            g.fill(0.0, 0.0, W, H, g.bg());
            self.apps[app].draw(g, &mut Cx { host, s, mouse, place, go: None });
            g.pop();
        } else {
            self.home_screen(s, mouse);
        }
        self.status_bar(host, s, light);
        island(&mut self.screen, s);
        let g = &mut self.screen;
        g.round(W / 2.0 - 34.0, H - 7.5, 68.0, 3.5, 1.75, if light { WHITE } else { BLACK });
        if s.set.brightness < 1.0 {
            g.fill(0.0, 0.0, W, H, alpha(BLACK, (1.0 - s.set.brightness) * 0.75));
        }
        // the corners outside the round screen
        let mut corners = PathBuilder::from_rect(Rect::from_xywh(-1.0, -1.0, W + 2.0, H + 2.0).unwrap());
        let mut both = PathBuilder::new();
        both.push_path(&corners);
        push_rounded(&mut both, 0.0, 0.0, W, H, SCREEN_R);
        corners = both.finish().unwrap();
        for (x, y) in [(0.0, 0.0), (W - SCREEN_R, 0.0), (0.0, H - SCREEN_R), (W - SCREEN_R, H - SCREEN_R)] {
            g.clip(x, y, x + SCREEN_R, y + SCREEN_R);
            g.clear(Some(corners.clone()), FillRule::EvenOdd);
            g.unclip();
        }
    }

    fn lock_screen(&mut self, s: &mut State) {
        let (now, g) = (clock::now(), &mut self.screen);
        look::wallpaper(g, s.set.wallpaper, W, H, (clock::millis() % 1_000_000) as f32 / 50.0, s.set.snow);
        g.gradient(0.0, 0.0, W, 160.0, 0x50000000, 0);
        let date = format!("{}, {} {}", clock::DAYS[now.weekday as usize], clock::MONTHS[now.month as usize - 1], now.day);
        g.centered(&date, W / 2.0, 46.0, WHITE, 1.0);
        g.centered(&now.time(s.set.clock24), W / 2.0, 58.0, WHITE, 5.2);
        let open = self.unlocking.is_some();
        g.round(W / 2.0 - 5.0, 31.0, 10.0, 8.0, 2.0, WHITE);
        g.arc(W / 2.0, if open { 26.5 } else { 29.5 }, [3.2, 4.5], 0.0, if open { 150.0 } else { 180.0 }, 1.4, WHITE);
        for (i, n) in s.history.iter().take(4).enumerate() {
            let y = 118.0 + i as f32 * 44.0;
            let (kind, col) = look_of(&n.app);
            g.round(10.0, y, W - 20.0, 40.0, 14.0, 0x90303036);
            icon(g, kind, col, 16.0, y + 8.0, 22.0);
            g.text(&n.app.to_uppercase(), 44.0, y + 6.0, 0xFFD0D0D5, 0.6);
            g.text(&ellipsize(&n.title, W - 64.0, 0.8), 44.0, y + 15.0, WHITE, 0.8);
            g.text(&ellipsize(&n.body, W - 64.0, 0.7), 44.0, y + 26.0, 0xFFE0E0E5, 0.7);
        }
        if s.history.is_empty() {
            g.centered("No Notifications", W / 2.0, 140.0, 0xA0FFFFFF, 0.8);
        }
        g.circle(34.0, H - 44.0, 16.0, 0x70303036);
        g.centered("☀", 34.0, H - 49.0, WHITE, 1.1);
        g.circle(W - 34.0, H - 44.0, 16.0, 0x70303036);
        glyph(g, "camera", W - 47.0, H - 57.0, 26.0);
        let pulse = 0.6 + 0.4 * ((clock::millis() % 1_000_000) as f32 / 300.0).sin();
        g.centered(if open { "Face ID ✔" } else { "Click or swipe up to unlock" }, W / 2.0, H - 24.0, alpha(WHITE, pulse), 0.7);
        if self.unlocking.is_some_and(|u| ease(u, 350.0) >= 1.0) {
            (self.locked, self.unlocking, self.since) = (false, None, clock::millis());
        }
    }

    fn home_screen(&mut self, s: &mut State, mouse: [f32; 2]) {
        let g = &mut self.screen;
        look::wallpaper(g, s.set.wallpaper, W, H, (clock::millis() % 1_000_000) as f32 / 50.0, s.set.snow);
        let k = lerp(ease(self.since, 200.0), 1.08, 1.0);
        g.push();
        g.translate(W / 2.0 * (1.0 - k), H / 2.0 * (1.0 - k));
        g.scale(k, k);
        let now = clock::now();
        g.round(14.0, 30.0, W - 28.0, 64.0, 20.0, 0x60202028);
        let date = format!("{} {} {}", &clock::DAYS[now.weekday as usize][..3], now.day, &clock::MONTHS[now.month as usize - 1][..3]).to_uppercase();
        g.text(&date, 26.0, 40.0, RED, 0.75);
        let days = clock::days(now.year + (now.month == 12 && now.day > 25) as i64, 12, 25) - now.days();
        let left = match days {
            0 => "Merry Christmas!".into(),
            1 => "1 day to Christmas".into(),
            _ => format!("{days} days to Christmas"),
        };
        g.text(&left, 26.0, 53.0, WHITE, 1.05);
        let santa = ["❄ Stay cozy out there", "Santa is coming tonight", "Santa is in the sky now!"][s.santa[0].clamp(0, 2) as usize];
        g.text(santa, 26.0, 70.0, 0xFFE0E0E5, 0.75);
        g.round(8.0, H - 66.0, W - 16.0, 56.0, 24.0, 0x50E8E8F0);
        for (i, &(name, kind, col)) in APPS.iter().enumerate() {
            let [x, y] = place(i);
            icon(g, kind, col, x, y, ICON);
            if inside(mouse, x, y, ICON, ICON) {
                g.path(squircle(x, y, ICON), 0x26000000);
            }
            if i < DOCK {
                g.centered(name, x + ICON / 2.0, y + ICON + 4.5, 0x60000000, 0.7);
                g.centered(name, x + ICON / 2.0, y + ICON + 4.0, WHITE, 0.7);
            }
            let badge = self.apps[i].badge(s);
            if badge > 0 {
                let count = if badge > 99 { "99+".into() } else { badge.to_string() };
                let wide = (width(&count, 0.72) + 8.0).max(15.0);
                g.round(x + ICON - wide + 5.0, y - 5.0, wide, 15.0, 7.5, RED);
                g.centered(&count, x + ICON - wide / 2.0 + 5.0, y - 1.5, WHITE, 0.72);
            }
        }
        g.pop();
    }

    fn status_bar(&mut self, host: &dyn ClientHost, s: &State, light: bool) {
        let g = &mut self.screen;
        let c = if light { WHITE } else { BLACK };
        if !self.locked {
            g.centered(&clock::now().time(s.set.clock24), 36.0, 9.0, c, 1.02);
        }
        let x = W - 22.0;
        g.stroke(rounded(x - 19.0, 9.5, 17.5, 8.5, 2.2), 0.8, alpha(c, 0.4));
        g.round(x - 1.0, 12.3, 1.6, 3.0, 0.8, alpha(c, 0.4));
        g.round(x - 17.8, 10.7, 15.1 * s.battery, 6.1, 0.9, if s.battery < 0.2 { RED } else { c });
        if s.set.battery_percent {
            g.centered(&((s.battery * 100.0).round() as i32).to_string(), x - 10.3, 11.1, if light { BLACK } else { WHITE }, 0.6);
        }
        let x = x - 26.0;
        if s.set.airplane {
            return g.text("✈", x - 4.0, 9.0, c, 0.95);
        }
        for i in 0..3 {
            let r = 3.0 + i as f32 * 2.6;
            g.arc(x, 17.0, [r, r], 50.0, 80.0, 1.5, c);
        }
        g.circle(x, 16.6, 1.1, c);
        let bars = match host.client_session().client_latency() {
            None => 0,
            Some(..80) => 4,
            Some(..150) => 3,
            Some(..300) => 2,
            Some(_) => 1,
        };
        for i in 0..4 {
            let high = 3.0 + i as f32 * 2.0;
            g.round(x - 22.0 + i as f32 * 3.6, 17.5 - high, 2.6, high, 0.9, if i < bars { c } else { alpha(c, 0.3) });
        }
    }
}

/// The black pill at the top of the screen, which grows to show a notification.
fn island(g: &mut Canvas, s: &mut State) {
    let Some(n) = s.banner(3500) else {
        g.round(W / 2.0 - 32.0, 6.0, 64.0, 18.0, 9.0, BLACK);
        g.circle(W / 2.0 + 21.0, 15.0, 3.2, 0xFF1A1A2A);
        g.circle(W / 2.0 + 21.0, 15.0, 1.4, 0xFF2A3050);
        return;
    };
    let t = ease(n.at, 250.0);
    let (w, h) = (lerp(t, 64.0, W - 16.0), lerp(t, 18.0, 46.0));
    let x = (W - w) / 2.0;
    g.round(x, 5.0, w, h, 22.0, BLACK);
    if t > 0.8 {
        let (kind, col) = look_of(&n.app);
        icon(g, kind, col, x + 9.0, 13.0, 30.0);
        g.text(&ellipsize(&n.title, w - 56.0, 0.85), x + 46.0, 15.0, WHITE, 0.85);
        g.text(&ellipsize(&n.body, w - 56.0, 0.75), x + 46.0, 28.0, 0xFFB0B0B5, 0.75);
    }
}

/// The metal edge, the side buttons and the black rim, with a hole for the screen.
fn frame(g: &mut Canvas, c: u32) {
    let (w, h) = (W + BEZEL * 2.0, H + BEZEL * 2.0);
    g.pix.fill(tiny_skia::Color::TRANSPARENT);
    g.translate(PAD, PAD);
    for i in (1..5).rev().map(|i| i as f32) {
        g.round(-i * 0.6, i * 0.8, w + i * 1.2, h, FRAME_R + i, alpha(0x30000000, 1.0 / i));
    }
    let dark = mix(c, BLACK, 0.25);
    for (x, y, high) in [(-2.5, 66.0, 12.0), (-2.5, 90.0, 22.0), (-2.5, 118.0, 22.0), (w - 1.5, 100.0, 34.0)] {
        g.round(x, y, 4.0, high, 1.5, dark);
    }
    let (edge, shine) = (mix(c, BLACK, 0.3), mix(c, WHITE, 0.35));
    let metal = shaded([0.0, 0.0], [w, 0.0], &[(0.0, edge), (0.08, shine), (0.5, c), (0.92, shine), (1.0, edge)]);
    g.draw(&rounded(0.0, 0.0, w, h, FRAME_R).unwrap(), &metal, None, FillRule::Winding, Default::default());
    g.stroke(rounded(1.2, 1.2, w - 2.4, h - 2.4, FRAME_R - 1.0), 0.6, 0x50FFFFFF);
    g.round(2.6, 2.6, w - 5.2, h - 5.2, FRAME_R - 2.6, 0xFF0A0A0B);
    g.clear(rounded(BEZEL, BEZEL, W, H, SCREEN_R), FillRule::Winding);
    plain(&mut g.pix);
}

/// The window in pixels of the interface, and how many real ones each is.
fn window(host: &dyn ClientHost) -> Option<([f32; 2], f32)> {
    let ([w, h], scale) = (host.window_size()?, host.gui_scale()?.max(1) as f32);
    Some(([(w as f32 / scale).ceil(), (h as f32 / scale).ceil()], scale))
}

impl Page for Phone {
    fn frame(&mut self, host: &mut dyn ClientHost) {
        let Some((size, real)) = window(host).filter(|_| !photos::shooting()) else { return };
        let mouse = host.cursor();
        state::with(|s| {
            self.layout(size, s.set.size);
            let scale = self.scale * real;
            self.place = [(self.left + BEZEL * self.scale) * real, (self.top + BEZEL * self.scale) * real, scale];
            let color = s.set.phone_color % FRAMES.len();
            let key = (scale.to_bits(), color);
            if self.framed != Some(key) {
                self.framed = Some(key);
                self.frame.begin(W + (BEZEL + PAD) * 2.0, H + (BEZEL + PAD) * 2.0, scale);
                frame(&mut self.frame, FRAMES[color].1);
                self.frame.upload(host);
            }
            self.screen.begin(W, H, scale);
            let mouse = self.at(mouse);
            self.picture(host, s, mouse);
        });
        self.screen.upload(host);
    }

    fn draw(&mut self, _host: &dyn ClientHost, g: &mut dyn DrawContext, _mouse: [f32; 2]) {
        if photos::shooting() {
            return;
        }
        let (k, left, top) = (self.scale, self.left, self.top);
        // on whole pixels of the window, or the letters would blur
        self.screen.show(g, [left + BEZEL * k, top + BEZEL * k, W * k, H * k]);
        self.frame.show(g, [left - PAD * k, top - PAD * k, (W + (BEZEL + PAD) * 2.0) * k, (H + (BEZEL + PAD) * 2.0) * k]);
        if let Some(app) = self.active() {
            state::with(|s| app.over(g, s, &|x, y| [left + (BEZEL + x) * k, top + (BEZEL + y) * k], k));
        }
    }

    fn press(&mut self, host: &dyn ClientHost, at: [f32; 2], button: i32, _modifiers: u32) {
        let m = self.at(at);
        (self.pressed, self.last) = (Some(m), m);
        if !inside(m, 0.0, 0.0, W, H) {
            if m[0] < -BEZEL - 20.0 || m[0] > W + BEZEL + 20.0 {
                self.put_away();
            }
        } else if self.locked || self.app.is_some() && m[1] > H - 14.0 {
            // unlocking and going home happen when the button is let go
        } else if self.app.is_some() {
            self.give(host, at, |app, c| app.click(c, button));
        } else if let Some(app) = (0..APPS.len()).find(|&i| inside(m, place(i)[0], place(i)[1], ICON, ICON)) {
            state::with(|s| self.launch(host, s, app, None));
        }
    }

    fn release(&mut self, host: &dyn ClientHost, at: [f32; 2], button: i32) {
        let (m, Some(from)) = (self.at(at), self.pressed.take()) else { return };
        let up = from[1] - m[1] > 40.0;
        if self.locked {
            if inside(from, 0.0, 0.0, W, H) {
                self.unlocking.get_or_insert_with(clock::millis);
                state::with(|s| s.click());
            }
        } else if self.app.is_some() && from[1] > H - 30.0 && (up || from[1] > H - 14.0 && m[1] > H - 14.0) {
            state::with(|s| self.home(s));
        } else {
            self.give(host, at, |app, c| app.release(c, button));
        }
    }

    fn drag(&mut self, host: &dyn ClientHost, at: [f32; 2], _button: i32) {
        let m = self.at(at);
        let by = [m[0] - self.last[0], m[1] - self.last[1]];
        self.last = m;
        self.give(host, at, |app, c| app.drag(c, by));
    }

    fn scroll(&mut self, host: &dyn ClientHost, at: [f32; 2], by: f32) {
        self.give(host, at, |app, c| app.scroll(c, by));
    }

    fn key(&mut self, host: &dyn ClientHost, key: &str, modifiers: u32) -> bool {
        let at = host.cursor();
        if self.give(host, at, |app, c| app.key(c, key, modifiers)) == Some(true) {
            return true;
        }
        if key == "key.keyboard.escape" {
            if self.locked || self.app.is_none() {
                self.put_away();
            } else if self.give(host, at, |app, c| app.back(c)) != Some(true) {
                state::with(|s| self.home(s));
            }
        } else if host.mod_key(ui::MOD, "phone").is_some_and(|k| k.0 == key) {
            self.put_away();
        } else if self.locked && look::enter(key) {
            self.unlocking.get_or_insert_with(clock::millis);
        }
        true // the game's own keys do nothing while the phone is out
    }

    fn key_up(&mut self, host: &dyn ClientHost, key: &str, modifiers: u32) {
        self.give(host, host.cursor(), |app, c| app.key_up(c, key, modifiers));
    }

    fn typed(&mut self, host: &dyn ClientHost, letter: char) {
        self.give(host, host.cursor(), |app, c| app.typed(c, letter));
    }

    fn dropped(&mut self, files: &[std::path::PathBuf]) {
        if let Some(app) = self.active() {
            app.dropped(files);
        }
    }

    fn tick(&mut self, host: &mut dyn ClientHost) -> bool {
        state::with(|s| {
            // an app that was open before the lock screen, or when the phone was put away
            if let Some(app) = self.app.filter(|_| !self.locked && !self.running) {
                self.running = true;
                self.apps[app].open(&mut Cx { host, s, mouse: [-1.0; 2], place: [0.0; 3], go: None }, None);
            }
            if let Some(app) = self.active() {
                app.tick(host, s);
            }
        });
        self.closing.is_none_or(|c| ease(c, 180.0) < 1.0)
    }

    fn closed(&mut self, host: &mut dyn ClientHost) {
        *LAST.lock().unwrap() = self.app;
        state::with(|s| {
            self.home(s);
            s.out.push(net::Order::Out(false));
            s.save();
        });
        self.screen.free(host);
        self.frame.free(host);
        OPEN.store(false, std::sync::atomic::Ordering::Relaxed);
    }
}

static OPEN: std::sync::atomic::AtomicBool = std::sync::atomic::AtomicBool::new(false);
static BANNER: Mutex<Option<Canvas>> = Mutex::new(None);

pub fn is_open() -> bool {
    OPEN.load(std::sync::atomic::Ordering::Relaxed)
}

pub fn register(r: &mut dyn Registrar) {
    net::register(r);
    for (id, key, label) in [("phone", "j", "key.jollymod.phone"), ("whistle", "z", "key.jollymod.whistle"), ("left_pocket", "v", "key.jollymod.pocket_left"), ("right_pocket", "x", "key.jollymod.right_pocket")] {
        let _ = r.register_key_mapping(KeyRegistration::new(id, &format!("key.keyboard.{key}")).label(label));
    }
}

/// Once a client tick.
pub fn tick(host: &mut dyn ClientHost) {
    static LOADED: std::sync::Once = std::sync::Once::new();
    LOADED.call_once(|| state::load(host));
    photos::tick(host);
    browser::tick();
    state::with(|s| {
        if host.local_player().is_none() {
            return;
        }
        s.tick(host, is_open(), browser::seen());
        if host.consume_click(ui::MOD, "phone") && !is_open() {
            OPEN.store(true, std::sync::atomic::Ordering::Relaxed);
            s.out.push(net::Order::Out(true));
            // it asks for the state itself
        }
        while host.consume_click(ui::MOD, "whistle") {
            s.out.push(net::Order::Whistle);
        }
        for (which, id) in ["left_pocket", "right_pocket"].into_iter().enumerate() {
            while host.consume_click(ui::MOD, id) {
                s.out.push(net::Order::Pocket(mod_api::VarInt(which as i32)));
            }
        }
    });
    static SHOWN: std::sync::atomic::AtomicBool = std::sync::atomic::AtomicBool::new(false);
    if is_open() && !SHOWN.swap(is_open(), std::sync::atomic::Ordering::Relaxed) {
        ui::open(Box::new(Phone::new()), false);
    } else if !is_open() {
        SHOWN.store(false, std::sync::atomic::Ordering::Relaxed);
    }
}

pub fn left() {
    browser::left();
    state::with(|s| s.left());
}

/// The player's own hand is out of the picture: on photos, and while the eyes are a Jabba's.
pub fn hides_hand() -> bool {
    photos::shooting() || state::with(|s| s.view()).is_some()
}

/// Whether a layer of the game's interface gives way to the phone.
pub fn covers(layer: &str) -> bool {
    is_open() && ["hotbar", "player_health", "contextual_info_bar", "contextual_info_bar_background", "experience_level", "selected_item_name", "armor_level", "food_level", "air_level", "vehicle_health", "crosshair"].contains(&layer.rsplit(':').next().unwrap_or_default())
}

/// The view through a Jabba's goggles.
pub fn look_through(event: &mut CameraPoseEvent<'_>) {
    if let Some(eyes) = state::with(|s| s.view()) {
        *event.position = eyes.at;
        (event.yaw, event.pitch) = (eyes.yaw, eyes.pitch);
    }
}

/// A notification's banner, drawn while the phone is away.
pub fn frame_banner(host: &mut dyn ClientHost) {
    if is_open() || host.local_player().is_none() {
        return;
    }
    let Some((_, real)) = window(host) else { return };
    let Some(n) = state::with(|s| s.banner(4500)) else { return };
    let mut banner = BANNER.lock().unwrap();
    let g = banner.get_or_insert_with(|| Canvas::new("jollymod:banner"));
    g.begin(190.0, 40.0, real);
    g.pix.fill(tiny_skia::Color::TRANSPARENT);
    g.round(0.0, 0.0, 190.0, 40.0, 14.0, 0xEB1C1C1E);
    let (kind, col) = look_of(&n.app);
    icon(g, kind, col, 7.0, 7.0, 26.0);
    g.text(&ellipsize(&n.title, 100.0, 0.82), 40.0, 8.0, WHITE, 0.82);
    g.text(&ellipsize(&n.body, 142.0, 0.72), 40.0, 22.0, 0xFFB0B0B5, 0.72);
    g.text("now", 168.0, 8.0, GRAY, 0.62);
    plain(&mut g.pix);
    g.upload(host);
}

/// The banner, and what is in the pockets beside the hotbar.
pub fn hud(host: &dyn ClientHost, event: &mut RenderGuiPostEvent<'_>) {
    if is_open() {
        return;
    }
    let g = &mut *event.draw;
    let [w, h] = g.size();
    let (note, pockets) = state::with(|s| (s.banner(4500), s.set.pockets));
    if let (Some(n), Some(banner)) = (note, BANNER.lock().unwrap().as_ref()) {
        let age = clock::millis().saturating_sub(n.at) as f32 / 1000.0;
        let slide = (age / 0.25).min((4.5 - age) / 0.25).clamp(0.0, 1.0);
        banner.show(g, [((w - 190.0) / 2.0).round(), lerp(slide, -46.0, 6.0), 190.0, 40.0]);
    }
    let spectator = host.local_player().is_none_or(|p| p.is_spectator(host) != Some(false));
    if !pockets || spectator {
        return;
    }
    let stacks = POCKETS.lock().unwrap();
    for (i, (x, id)) in [((w / 2.0).floor() - 143.0, "left_pocket"), ((w / 2.0).floor() + 121.0, "right_pocket")].into_iter().enumerate() {
        let y = h - 20.0;
        g.fill([x, y, 20.0, 20.0], 0x90000000);
        if let Some(stack) = &stacks[i] {
            g.gui_draw_item_with(stack, [x + 2.0, y + 2.0], None);
        }
        let key = host.mod_key(ui::MOD, id).map(|k| k.0).unwrap_or_default();
        let key = key.rsplit('.').next().unwrap_or_default().to_uppercase();
        g.text_scaled(&key, [x + 1.0, y - 6.0], 0xFFE0E0E0, true, 0.6);
    }
}

/// What the player has in the pockets. Attachments can be read only in the tick, and are drawn between.
static POCKETS: Mutex<[Option<mod_api::ItemStack>; 2]> = Mutex::new([None, None]);

pub fn see_pockets(host: &mut dyn ClientHost) {
    let Some(me) = host.local_player().and_then(|p| p.entity().known_uuid(host)) else { return };
    let mut all = server::POCKETS.get_existing(host, Holder::Player(me)).ok().flatten().unwrap_or_default().into_iter().map(|s| s.and_then(|(item, count)| item.to_stack(count)));
    *POCKETS.lock().unwrap() = std::array::from_fn(|_| all.next().flatten());
}
