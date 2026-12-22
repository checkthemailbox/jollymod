//! The phone's web browser, with real pages in it (BrowserApp of the Fabric version).
use super::canvas::*;
use super::look::{Field, enter, glyph, inside, symbol};
use super::state::State;
use super::{App, Cx, H, STATUS, W};
use crate::web::{self, Page};
use crate::clock;
use mod_api::ClientHost;
use std::sync::Mutex;

/// The height of the bar with the address and the buttons, at the bottom.
const BAR: f32 = 64.0;
const HIGH: f32 = H - STATUS - BAR;
/// How wide a site believes this phone to be.
const WIDE: f32 = 390.0;
const LINE: f32 = 24.0;

/// The page stays for a minute after the phone was put away. With it, when it was last seen.
static PAGE: Mutex<(Option<Page>, u64)> = Mutex::new((None, 0));

pub struct Browser {
    address: Field,
    /// Typing goes to the page.
    focused: bool,
    bookmarks: bool,
    /// Where the page was told the mouse is, and whether a button is down.
    mouse: [f32; 2],
    pressed: bool,
}

impl Default for Browser {
    fn default() -> Self {
        Browser { address: Field::new("Search Google or type a URL", 512), focused: false, bookmarks: false, mouse: [-1.0; 2], pressed: false }
    }
}

fn page<T>(f: impl FnOnce(&Page) -> T) -> Option<T> {
    PAGE.lock().unwrap().0.as_ref().map(f)
}

/// Where the browser keeps its profile and the ad filters.
pub fn folder(host: &dyn ClientHost) -> std::path::PathBuf {
    host.instance_dir().join("horizon-mod-data").join(crate::ui::MOD)
}

/// A place on the page in its pixels, if the mouse is there.
fn on_page(c: &Cx) -> Option<[f32; 2]> {
    inside(c.mouse, 0.0, STATUS, W, HIGH).then(|| [c.mouse[0] * c.place[2], (c.mouse[1] - STATUS) * c.place[2]])
}

fn info(g: &mut Canvas, title: &str, text: &str) {
    g.circle(W / 2.0, 120.0, 26.0, 0xFF1E90FF);
    glyph(g, "browser", W / 2.0 - 26.0, 94.0, 52.0);
    g.centered(title, W / 2.0, 160.0, g.ink(), 1.1);
    for (i, line) in wrap(text, W - 40.0, 0.7).iter().enumerate() {
        g.centered(line, W / 2.0, 176.0 + i as f32 * 9.0, g.sub(), 0.7);
    }
}

impl Browser {
    fn go(&mut self, s: &State, to: &str) {
        page(|p| p.load(&web::address(to, &s.set.homepage)));
        self.address.focused = false;
        self.focused = true;
    }

    /// The top of the sheet of bookmarks.
    fn sheet(s: &State) -> f32 {
        H - BAR - 50.0 - s.set.bookmarks.len() as f32 * LINE
    }

    fn typing(&self) -> bool {
        self.focused && !self.address.focused && !self.bookmarks
    }
}

impl App for Browser {
    fn close(&mut self, _s: &mut State) {
        (self.focused, self.address.focused, self.bookmarks) = (false, false, false);
    }

    fn tick(&mut self, host: &mut dyn ClientHost, s: &mut State) {
        let mut held = PAGE.lock().unwrap();
        held.1 = clock::millis();
        if held.0.as_ref().is_some_and(Page::closed) {
            held.0 = None;
        }
        // its size is told once it is drawn
        if held.0.is_none() && !s.set.airplane && web::status(&folder(host)).is_none() {
            held.0 = Page::open(&s.set.homepage, [390, 655], 1.0, true);
        }
        let Some(p) = &held.0 else { return };
        if !self.address.focused {
            self.address.set(&p.url());
        }
        if let Some(text) = p.copied() {
            host.set_clipboard_text(&text);
        }
    }

    fn draw(&mut self, g: &mut Canvas, c: &mut Cx) {
        g.fill(0.0, 0.0, W, H, if g.dark { 0xFF1C1C1E } else { 0xFFF9F9F9 });
        let held = PAGE.lock().unwrap();
        let open = held.0.as_ref();
        if c.s.set.airplane {
            info(g, "You're offline", "Turn off Airplane Mode in Settings.");
        } else if let Some(p) = open {
            let k = c.place[2];
            p.resize([(W * k).round() as u32, (HIGH * k).round() as u32], (W * k / WIDE).min(2.0));
            g.fill(0.0, STATUS, W, H - BAR, WHITE);
            match p.picture() {
                Some(img) => g.pixels(&img.rgba, img.size, 0.0, STATUS),
                None => g.centered("Loading...", W / 2.0, STATUS + HIGH / 2.0, GRAY, 0.9),
            }
            if let Some(at) = on_page(c).filter(|at| *at != self.mouse && !self.bookmarks) {
                self.mouse = at;
                p.mouse_move(at, self.pressed);
            }
        } else if web::failed() {
            info(g, "Browser needs help", &format!("{} Then press the round arrow below.", web::status(&folder(c.host)).unwrap_or_default()));
        } else {
            info(g, "Browser", "Starting the browser...");
        }

        let y = H - BAR;
        g.fill(0.0, y, W, H, g.card());
        g.fill(0.0, y, W, y + 1.0, g.sep());
        self.address.draw(g, 8.0, y + 6.0, W - 16.0, 22.0, if g.dark { 0xFF2C2C2E } else { 0xFFE3E3E8 }, g.ink());
        if open.is_some_and(Page::loading) {
            let x = 8.0 + (W - 40.0) * (clock::millis() % 1200) as f32 / 1200.0;
            g.fill(x, y + 27.0, x + 24.0, y + 28.0, BLUE);
        }
        let can = [open.is_some_and(|p| p.can_go(-1)), open.is_some_and(|p| p.can_go(1)), true, true, true];
        for (i, kind) in ["back", "forward", "home", "star", "reload"].into_iter().enumerate() {
            let x = W * (2 * i + 1) as f32 / 10.0;
            let hover = inside(c.mouse, x - 14.0, y + 32.0, 28.0, 20.0);
            symbol(g, kind, x, y + 42.0, 12.0, if !can[i] { alpha(BLUE, 0.35) } else if hover { mix(BLUE, WHITE, 0.3) } else { BLUE });
        }
        if self.bookmarks {
            let list = &c.s.set.bookmarks;
            let top = Self::sheet(c.s);
            g.round(6.0, top, W - 12.0, H - BAR - top, 14.0, g.card());
            g.text("Bookmarks", 16.0, top + 10.0, g.ink(), 1.0);
            g.right("+ Add this page", W - 16.0, top + 12.0, BLUE, 0.75);
            for (i, b) in list.iter().enumerate() {
                let y = top + 30.0 + i as f32 * LINE;
                if inside(c.mouse, 6.0, y, W - 12.0, LINE) {
                    g.fill(6.0, y, W - 6.0, y + LINE, alpha(g.sep(), 0.6));
                }
                g.text("★", 16.0, y + 7.0, ORANGE, 0.9);
                let short = b.split_once("://").map_or(b.as_str(), |b| b.1);
                g.text(&ellipsize(short.strip_prefix("www.").unwrap_or(short), W - 60.0, 0.8), 30.0, y + 8.0, g.ink(), 0.8);
                g.text("×", W - 24.0, y + 7.0, GRAY, 0.9);
            }
        }
    }

    fn click(&mut self, c: &mut Cx, button: i32) {
        let [x, y] = c.mouse;
        let bar = H - BAR;
        if self.bookmarks {
            let top = Self::sheet(c.s);
            let row = ((y - top - 30.0) / LINE).floor();
            if inside(c.mouse, W / 2.0, top, W / 2.0, 26.0) {
                if let Some(url) = page(Page::url).filter(|u| !c.s.set.bookmarks.contains(u)) {
                    c.s.set.bookmarks.push(url);
                    c.s.save();
                }
                return;
            }
            if row >= 0.0 && (row as usize) < c.s.set.bookmarks.len() {
                if x > W - 34.0 {
                    c.s.set.bookmarks.remove(row as usize);
                    c.s.save();
                } else {
                    let to = c.s.set.bookmarks[row as usize].clone();
                    self.go(c.s, &to);
                }
            }
            self.bookmarks = false;
        } else if inside(c.mouse, 8.0, bar + 6.0, W - 16.0, 22.0) {
            if !self.address.focused {
                self.address.set(""); // what is typed would be added to the old address
            }
            (self.address.focused, self.focused) = (true, false);
        } else if y >= bar + 30.0 {
            c.s.click();
            match (x / (W / 5.0)) as i32 {
                0 => _ = page(|p| p.go(-1)),
                1 => _ = page(|p| p.go(1)),
                2 => self.go(c.s, ""),
                3 => self.bookmarks = true,
                _ if web::failed() => web::retry(),
                _ => _ = page(Page::reload),
            }
        } else if let Some(at) = on_page(c) {
            (self.address.focused, self.focused, self.pressed) = (false, true, button == 0);
            page(|p| p.mouse_button(at, button, true));
        }
    }

    fn release(&mut self, c: &mut Cx, button: i32) {
        // also outside the page, or it would go on dragging
        if std::mem::take(&mut self.pressed) || on_page(c).is_some() {
            page(|p| p.mouse_button(on_page(c).unwrap_or(self.mouse), button, false));
        }
    }

    fn scroll(&mut self, c: &mut Cx, by: f32) {
        if let Some(at) = on_page(c).filter(|_| !self.bookmarks) {
            page(|p| p.scroll(at, by));
        }
    }

    fn key(&mut self, c: &mut Cx, key: &str, modifiers: u32) -> bool {
        if key == "key.keyboard.escape" {
            return false; // see back
        }
        if self.address.focused {
            if enter(key) {
                let to = self.address.text.clone();
                self.go(c.s, &to);
                return true;
            }
            return self.address.key(c.host, key, modifiers);
        }
        if self.typing() {
            page(|p| p.key(key, modifiers, true, || c.host.clipboard_text()));
        }
        self.typing()
    }

    fn key_up(&mut self, _c: &mut Cx, key: &str, modifiers: u32) {
        if self.typing() {
            page(|p| p.key(key, modifiers, false, || None));
        }
    }

    fn typed(&mut self, _c: &mut Cx, letter: char) {
        if self.address.focused {
            self.address.typed(&letter.to_string());
        } else if self.typing() {
            page(|p| p.typed(letter));
        }
    }

    fn back(&mut self, _c: &mut Cx) -> bool {
        std::mem::take(&mut self.bookmarks) || std::mem::take(&mut self.address.focused)
    }
}

/// The browser is on the screen.
pub fn seen() -> bool {
    clock::millis() - PAGE.lock().unwrap().1 < 200
}

/// Once a client tick, also while the phone is away.
pub fn tick() {
    let mut held = PAGE.lock().unwrap();
    if held.0.is_some() && clock::millis() - held.1 > 60_000 {
        held.0 = None;
    }
    drop(held);
    web::tick();
}

/// The player left the game or the server.
pub fn left() {
    PAGE.lock().unwrap().0 = None;
}
