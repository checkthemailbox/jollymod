//! Settings: groups of rows with switches and sliders, and the pages behind some of them (SettingsApp of the Fabric version).
use super::canvas::*;
use super::look::{WALLPAPERS, avatar, inside, toggle, wallpaper};
use super::state::{Settings, State};
use super::{App, Cx, FRAMES, H, STATUS, W, header, photos};
use crate::clock;
use mod_api::ClientHost;

#[derive(Clone, Copy, PartialEq, Default)]
enum Page {
    #[default]
    Main,
    Wallpaper,
    Color,
    About,
    Display,
    Sounds,
}

enum What {
    Switch(fn(&mut Settings) -> &mut bool),
    /// A value from 0 to 1.
    Slider(fn(&Settings) -> f32, fn(&mut Settings, f32)),
    Link(String, Page),
    Info(String),
}

use What::*;

struct Row(&'static str, u32, What);

const HIGH: f32 = 26.0;
const SLIDER: f32 = 36.0;
const GAP: f32 = 12.0;

impl Row {
    fn high(&self) -> f32 {
        if matches!(self.2, Slider(..)) { SLIDER } else { HIGH }
    }
}

#[derive(Default)]
pub struct SettingsApp {
    page: Page,
    scroll: f32,
    sliding: Option<fn(&mut Settings, f32)>,
    /// How far the page goes down.
    long: f32,
}

fn server(host: &dyn ClientHost) -> String {
    match host.client_session().client_server() {
        None => "Not connected".into(),
        Some(s) if s.integrated_local => "Singleplayer".into(),
        Some(s) => s.address.unwrap_or_else(|| "Multiplayer".into()),
    }
}

/// The rows of a page, in groups.
fn rows(page: Page, host: &dyn ClientHost, s: &State) -> Vec<Vec<Row>> {
    let none = String::new;
    match page {
        Page::Main => vec![
            vec![
                Row("Airplane Mode", ORANGE, Switch(|s| &mut s.airplane)),
                Row("Wi-Fi", BLUE, Info(server(host))),
                Row("Notifications", RED, Switch(|s| &mut s.notifications)),
                Row("Sounds & Haptics", PINK, Link(none(), Page::Sounds)),
                Row("Do Not Disturb", INDIGO, Switch(|s| &mut s.quiet)),
            ],
            vec![
                Row("Display & Brightness", BLUE, Link(none(), Page::Display)),
                Row("Wallpaper", TEAL, Link(WALLPAPERS[s.set.wallpaper % WALLPAPERS.len()].into(), Page::Wallpaper)),
                Row("Phone Color", 0xFFB4232F, Link(FRAMES[s.set.phone_color % FRAMES.len()].0.into(), Page::Color)),
                Row("Lock Screen", GRAY, Switch(|s| &mut s.lock)),
                Row("Battery Percentage", GREEN, Switch(|s| &mut s.battery_percent)),
            ],
            vec![Row("Show Pockets on HUD", 0xFFA2845E, Switch(|s| &mut s.pockets)), Row("General / About", GRAY, Link(none(), Page::About))],
        ],
        Page::Display => vec![vec![
            Row("Dark Mode", 0xFF1C1C1E, Switch(|s| &mut s.dark)),
            Row("Brightness", BLUE, Slider(|s| s.brightness, |s, v| s.brightness = v.max(0.3))),
            Row("Phone Size", TEAL, Slider(|s| (s.size - 0.6) / 0.6, |s, v| s.size = 0.6 + 0.6 * v)),
            Row("24-Hour Time", ORANGE, Switch(|s| &mut s.clock24)),
            Row("Snow on Wallpaper", 0xFF7FB8FF, Switch(|s| &mut s.snow)),
        ]],
        Page::Sounds => vec![vec![Row("Message Sounds", PINK, Switch(|s| &mut s.sounds)), Row("Keyboard Clicks", PURPLE, Switch(|s| &mut s.haptics))]],
        Page::About => vec![
            [
                ("Name", if s.set.device.is_empty() { format!("{}'s JollyPhone", s.me) } else { s.set.device.clone() }),
                ("Model", "JollyPhone 17 Pro (Christmas Edition)".into()),
                ("Software", concat!("JollyOS ", env!("CARGO_PKG_VERSION")).into()),
                ("Minecraft", host.game_version().into()),
                ("Server", server(host)),
                ("Players Online", s.roster.len().to_string()),
                ("Photos", photos::list(host).len().to_string()),
                ("Browser Engine", crate::web::name()),
                ("Battery", format!("{:.0}%", s.battery * 100.0)),
            ]
            .map(|(name, value)| Row(name, 0, Info(value)))
            .into(),
        ],
        _ => Vec::new(),
    }
}

const THUMB: [f32; 2] = [(W - 36.0) / 3.0, (W - 36.0) / 3.0 * 2.1];

/// The box of a wallpaper or a colour to choose.
fn choice(page: Page, i: usize, y: f32) -> [f32; 4] {
    let (column, row) = ((i % 3) as f32, (i / 3) as f32);
    if page == Page::Wallpaper {
        [12.0 + column * (THUMB[0] + 6.0), y + row * (THUMB[1] + 20.0), THUMB[0], THUMB[1]]
    } else {
        [20.0 + (column + 0.5) * (W - 40.0) / 3.0 - 20.0, y + 10.0 + row * 80.0, 40.0, 70.0]
    }
}

impl SettingsApp {
    fn top(&self) -> f32 {
        STATUS + 34.0 - self.scroll + if self.page == Page::Main { 56.0 } else { 0.0 }
    }

    fn slide(c: &mut Cx, set: fn(&mut Settings, f32)) {
        set(&mut c.s.set, ((c.mouse[0] - 36.0) / (W - 60.0)).clamp(0.0, 1.0));
        c.s.save();
    }
}

impl App for SettingsApp {
    fn back(&mut self, _c: &mut Cx) -> bool {
        self.scroll = 0.0;
        std::mem::take(&mut self.page) != Page::Main
    }

    fn draw(&mut self, g: &mut Canvas, c: &mut Cx) {
        let title = match self.page {
            Page::Main => "Settings",
            Page::Wallpaper => "Wallpaper",
            Page::Color => "Phone Color",
            Page::About => "About",
            Page::Display => "Display",
            Page::Sounds => "Sounds & Haptics",
        };
        let under = header(g, title, (self.page != Page::Main).then_some("Settings"));
        g.clip(0.0, under, W, H - 12.0);
        let mut y = self.top();
        if self.page == Page::Main {
            let at = y - 56.0;
            g.round(8.0, at, W - 16.0, 46.0, 12.0, g.card());
            avatar(g, &c.s.me, 30.0, at + 23.0, 15.0);
            g.text(&c.s.me, 52.0, at + 12.0, g.ink(), 1.0);
            g.text("JollyID, Presents & Snow", 52.0, at + 26.0, g.sub(), 0.7);
        }
        if self.page == Page::Wallpaper {
            for (i, name) in WALLPAPERS.iter().enumerate() {
                let [x, top, w, h] = choice(self.page, i, y);
                if i == c.s.set.wallpaper {
                    g.fill(x - 2.0, top - 2.0, x + w + 2.0, top + h + 2.0, BLUE);
                }
                g.clip(x, top, x + w, top + h);
                g.push();
                g.translate(x, top);
                g.scale(w / W, h / H);
                wallpaper(g, i, W, H, (clock::millis() % 1_000_000) as f32 / 50.0, false);
                g.pop();
                g.unclip();
                g.centered(name, x + w / 2.0, top + h + 5.0, g.ink(), 0.6);
            }
        }
        if self.page == Page::Color {
            for (i, (name, col)) in FRAMES.iter().enumerate() {
                let [x, top, ..] = choice(self.page, i, y);
                let cx = x + 20.0;
                g.round(cx - 16.0, top, 32.0, 56.0, 8.0, *col);
                g.round(cx - 13.0, top + 3.0, 26.0, 50.0, 6.0, 0xFF111114);
                g.centered(name, cx, top + 60.0, g.ink(), 0.55);
                if i == c.s.set.phone_color {
                    g.circle(cx, top + 70.0, 3.0, BLUE);
                }
            }
        }
        for group in rows(self.page, c.host, c.s) {
            g.round(8.0, y, W - 16.0, group.iter().map(Row::high).sum(), 10.0, g.card());
            for (i, row) in group.iter().enumerate() {
                let Row(label, col, what) = row;
                let x = if *col == 0 { 16.0 } else { 36.0 };
                if *col != 0 {
                    g.round(14.0, y + 5.0, 16.0, 16.0, 4.0, *col);
                }
                g.text(label, x, y + 9.0, g.ink(), 0.85);
                match what {
                    Switch(get) => toggle(g, W - 40.0, y + 6.0, *get(&mut c.s.set)),
                    Link(value, _) => {
                        g.text("›", W - 20.0, y + 7.0, g.sub(), 1.1);
                        g.right(&ellipsize(value, 60.0, 0.75), W - 26.0, y + 10.0, g.sub(), 0.75);
                    }
                    Info(value) => g.right(&ellipsize(value, W - 100.0, 0.75), W - 16.0, y + 10.0, g.sub(), 0.75),
                    Slider(get, _) => {
                        let (v, wide) = (get(&c.s.set).clamp(0.0, 1.0), W - 60.0);
                        g.round(36.0, y + 24.0, wide, 4.0, 2.0, g.sep());
                        g.round(36.0, y + 24.0, wide * v, 4.0, 2.0, BLUE);
                        g.circle(36.0 + wide * v, y + 26.0, 6.4, 0x40000000);
                        g.circle(36.0 + wide * v, y + 26.0, 6.0, WHITE);
                    }
                }
                y += row.high();
                if i + 1 < group.len() {
                    g.fill(x, y - 1.0, W - 8.0, y, g.sep());
                }
            }
            y += GAP;
        }
        if self.page == Page::Main {
            g.centered("❄ Merry Christmas from Jolly Mod ❄", W / 2.0, y + 2.0, g.sub(), 0.65);
        }
        self.long = y + self.scroll + 24.0;
        g.unclip();
    }

    fn click(&mut self, c: &mut Cx, _button: i32) {
        let m = c.mouse;
        if m[1] < STATUS + 34.0 {
            if m[1] < STATUS + 14.0 {
                self.back(c);
            }
            return;
        }
        let mut y = self.top();
        if let Page::Wallpaper | Page::Color = self.page {
            let hit = (0..6).find(|&i| {
                let [x, y, w, h] = choice(self.page, i, y);
                inside(m, x, y, w, h)
            });
            if let Some(i) = hit {
                *if self.page == Page::Color { &mut c.s.set.phone_color } else { &mut c.s.set.wallpaper } = i;
                c.s.click();
                c.s.save();
            }
            return;
        }
        for group in rows(self.page, c.host, c.s) {
            for row in group {
                if inside(m, 8.0, y, W - 16.0, row.high()) {
                    match row.2 {
                        Switch(get) => *get(&mut c.s.set) ^= true,
                        Slider(_, set) => {
                            self.sliding = Some(set);
                            Self::slide(c, set);
                        }
                        Link(_, page) => (self.page, self.scroll) = (page, 0.0),
                        Info(_) => return,
                    }
                    c.s.click();
                    return c.s.save();
                }
                y += row.high();
            }
            y += GAP;
        }
    }

    fn drag(&mut self, c: &mut Cx, by: [f32; 2]) {
        match self.sliding {
            Some(set) => Self::slide(c, set),
            None => self.scroll(c, by[1] / 18.0),
        }
    }

    fn release(&mut self, _c: &mut Cx, _button: i32) {
        self.sliding = None;
    }

    fn scroll(&mut self, _c: &mut Cx, by: f32) {
        self.scroll = (self.scroll - by * 18.0).min(self.long - H + 12.0).max(0.0);
    }
}
