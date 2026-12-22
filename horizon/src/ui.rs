//! The mod's own screens: Horizon gives each mod one, whose pictures and input go to the page that is open.
use mod_api::{ClientHost, DrawContext, Flow};
use std::sync::Mutex;

pub const MOD: &str = "jollymod";
pub const DARK: u32 = 0xFF40_4040;
pub const WHITE: u32 = 0xFFFF_FFFF;

/// What a screen shows. Only `tick` can change the game; the others remember what is to be done then.
pub trait Page: Send {
    fn draw(&mut self, host: &dyn ClientHost, g: &mut dyn DrawContext, mouse: [f32; 2]);
    /// Before every picture: the place to change textures.
    fn frame(&mut self, _host: &mut dyn ClientHost) {}
    fn press(&mut self, _host: &dyn ClientHost, _at: [f32; 2], _button: i32, _modifiers: u32) {}
    fn release(&mut self, _host: &dyn ClientHost, _at: [f32; 2], _button: i32) {}
    fn drag(&mut self, _host: &dyn ClientHost, _at: [f32; 2], _button: i32) {}
    fn scroll(&mut self, _host: &dyn ClientHost, _at: [f32; 2], _by: f32) {}
    /// A key by the game's name for it, `key.keyboard.e`. True keeps the game from using it, to close the screen for example.
    fn key(&mut self, _host: &dyn ClientHost, _key: &str, _modifiers: u32) -> bool {
        false
    }
    fn key_up(&mut self, _host: &dyn ClientHost, _key: &str, _modifiers: u32) {}
    fn typed(&mut self, _host: &dyn ClientHost, _c: char) {}
    /// Files dropped on the window.
    fn dropped(&mut self, _files: &[std::path::PathBuf]) {}
    /// False closes the screen.
    fn tick(&mut self, _host: &mut dyn ClientHost) -> bool {
        true
    }
    fn closed(&mut self, _host: &mut dyn ClientHost) {}
}

static PAGE: Mutex<Option<Box<dyn Page>>> = Mutex::new(None);
/// The page to open next, and whether over the menu that is open.
static NEXT: Mutex<Option<(Box<dyn Page>, bool)>> = Mutex::new(None);

pub fn open(page: Box<dyn Page>, over_menu: bool) {
    *NEXT.lock().unwrap() = Some((page, over_menu));
}

fn mine(host: &dyn ClientHost) -> bool {
    host.mod_screen() == Some(MOD)
}

/// Does something with the page that is on screen.
pub fn with(host: &dyn ClientHost, f: impl FnOnce(&mut dyn Page)) -> Flow {
    if !mine(host) {
        return Flow::Continue;
    }
    if let Some(page) = PAGE.lock().unwrap().as_mut() {
        f(&mut **page);
    }
    Flow::Cancel
}

pub fn key(host: &dyn ClientHost, key: &str, modifiers: u32) -> Flow {
    let mut used = false;
    with(host, |page| used = page.key(host, key, modifiers));
    if used { Flow::Cancel } else { Flow::Continue }
}

/// Before a picture of the game is made.
pub fn frame(host: &mut dyn ClientHost) {
    if mine(host) {
        if let Some(page) = PAGE.lock().unwrap().as_mut() {
            page.frame(host);
        }
    }
}

pub fn tick(host: &mut dyn ClientHost) {
    let mut page = PAGE.lock().unwrap().take();
    if let Some(p) = &mut page {
        let open = mine(host);
        if !open || !p.tick(host) {
            if open {
                host.mod_screen_close(MOD);
            }
            p.closed(host);
            page = None;
        }
    }
    if let Some((next, over_menu)) = NEXT.lock().unwrap().take() {
        if let Some(mut old) = page.take() {
            old.closed(host);
        }
        if mine(host) || if over_menu { host.mod_screen_open_over_menu(MOD) } else { host.mod_screen_open(MOD) } {
            page = Some(next);
        }
    }
    *PAGE.lock().unwrap() = page;
}

pub fn inside(at: [f32; 2], [x, y, w, h]: [f32; 4]) -> bool {
    at[0] >= x && at[0] < x + w && at[1] >= y && at[1] < y + h
}

/// The start of a text that is no wider than so many pixels.
pub fn cut<'a>(g: &dyn DrawContext, text: &'a str, wide: f32) -> &'a str {
    if g.text_width(text) <= wide {
        return text;
    }
    let mut end = 0;
    for (i, c) in text.char_indices() {
        if g.text_width(&text[..i + c.len_utf8()]) > wide {
            break;
        }
        end = i + c.len_utf8();
    }
    &text[..end]
}

/// A text in lines no wider than so many pixels; a word that is wider is broken.
pub fn wrap(g: &dyn DrawContext, text: &str, wide: f32) -> Vec<String> {
    let mut lines = Vec::new();
    for paragraph in text.split('\n') {
        let mut line = String::new();
        for word in paragraph.split(' ') {
            let longer = if line.is_empty() { word.to_string() } else { format!("{line} {word}") };
            if g.text_width(&longer) <= wide {
                line = longer;
                continue;
            }
            if !line.is_empty() {
                lines.push(std::mem::take(&mut line));
            }
            let mut rest = word;
            while g.text_width(rest) > wide {
                let part = cut(g, rest, wide).len().max(rest.chars().next().map_or(1, char::len_utf8));
                lines.push(rest[..part].into());
                rest = &rest[part..];
            }
            line = rest.into();
        }
        lines.push(line);
    }
    lines
}

/// The grey panel of the game's containers.
pub fn panel(g: &mut dyn DrawContext, [x, y, w, h]: [f32; 4]) {
    g.fill([x + 1.0, y, w - 2.0, h], 0xFF00_0000);
    g.fill([x, y + 1.0, w, h - 2.0], 0xFF00_0000);
    g.fill([x + 1.0, y + 1.0, w - 2.0, h - 2.0], WHITE);
    g.fill([x + 3.0, y + 3.0, w - 4.0, h - 4.0], 0xFF55_5555);
    g.fill([x + 3.0, y + 3.0, w - 6.0, h - 6.0], 0xFFC6_C6C6);
}

/// The frame of a slot, its inside in a colour.
pub fn slot(g: &mut dyn DrawContext, x: f32, y: f32, inside: u32) {
    g.fill([x, y, 18.0, 18.0], WHITE);
    g.fill([x, y, 17.0, 17.0], 0xFF37_3737);
    g.fill([x + 1.0, y + 1.0, 16.0, 16.0], inside);
}

/// The bar beside a list: `shown` of `all` rows, from `row` on.
pub fn bar(g: &mut dyn DrawContext, [x, y, w, h]: [f32; 4], row: usize, shown: usize, all: usize) {
    let hidden = all.saturating_sub(shown);
    let thumb = (h * shown as f32 / (hidden + shown).max(1) as f32).max(10.0);
    g.fill([x, y, w, h], 0xFF8B_8B8B);
    g.fill([x, y + if hidden == 0 { 0.0 } else { (h - thumb) * row as f32 / hidden as f32 }, w, thumb], DARK);
}

/// A row further up or down, for a turn of the mouse wheel.
pub fn scrolled(row: usize, by: f32, shown: usize, all: usize) -> usize {
    (row as i64 - by.signum() as i64).clamp(0, all.saturating_sub(shown) as i64) as usize
}
