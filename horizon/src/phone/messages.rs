//! Messages: chats with everyone at once or with one player, and photos in them (MessagesApp of the Fabric version).
use super::canvas::*;
use super::look::{self, Field, avatar, inside, symbol};
use super::net::{self, Order};
use super::state::{self, State};
use super::{App, Cx, H, STATUS, W, header, photos};
use crate::{clock, pick};
use mod_api::ClientHost;
use std::path::PathBuf;

/// The height of the bar over a chat.
const BAR: f32 = 46.0;
const INPUT: f32 = H - 36.0;
const LIST: f32 = STATUS + 34.0;
const COLUMNS: usize = 3;
const CELL: f32 = (W - 20.0) / 3.0;

pub struct Messages {
    chat: Option<String>,
    input: Field,
    /// How far up the chat, and how far down the list of chats.
    up: f32,
    down: f32,
    /// The sheet to choose a photo from, with the last ones.
    picking: Option<Vec<String>>,
}

impl Default for Messages {
    fn default() -> Self {
        Messages { chat: None, input: Field::new("iMessage", 240), up: 0.0, down: 0.0, picking: None }
    }
}

/// Everyone, then those with a chat, the latest first, then the others who are online.
fn chats(s: &State) -> Vec<String> {
    let mut all = vec![String::new()];
    let mut old: Vec<_> = s.chats.iter().filter(|c| !c.0.is_empty()).collect();
    old.sort_by_key(|c| std::cmp::Reverse(c.1.last().map_or(0, |m| m.time)));
    all.extend(old.into_iter().map(|c| c.0.clone()));
    for p in &s.roster {
        if p.name != s.me && !all.contains(&p.name) {
            all.push(p.name.clone());
        }
    }
    all
}

fn title(chat: &str) -> &str {
    if chat.is_empty() { "Everyone" } else { chat }
}

fn sheet(photos: usize) -> f32 {
    H - 94.0 - photos.div_ceil(COLUMNS) as f32 * (CELL + 2.0)
}

/// Makes a picture small and sends it. Not for the game's own threads.
fn send_photo(to: &str, file: Option<Vec<u8>>) {
    let jpeg = file.and_then(|f| photos::to_send(&f));
    state::with(|s| match jpeg {
        Some(jpeg) => s.out.extend(net::photo(to, &jpeg)),
        None => s.notify("Messages", "Not sent", "That file isn't a picture the phone can read."),
    });
}

/// A picture file from the computer, unless it is far too large for one.
fn from_disk(path: PathBuf) -> Option<Vec<u8>> {
    std::fs::metadata(&path).ok().filter(|m| m.is_file() && m.len() < 64 << 20)?;
    std::fs::read(path).ok()
}

impl Messages {
    fn show(&mut self, s: &mut State, chat: String) {
        s.unread.remove(&chat);
        s.reading = Some(chat.clone());
        (self.chat, self.up, self.input.focused) = (Some(chat), 0.0, true);
    }

    fn list(&mut self, g: &mut Canvas, c: &mut Cx) {
        let top = header(g, "Messages", None);
        if c.s.set.airplane {
            return g.centered("Airplane Mode is on", W / 2.0, top + 20.0, g.sub(), 0.85);
        }
        g.clip(0.0, top, W, H - 14.0);
        for (i, chat) in chats(c.s).iter().enumerate() {
            let y = top + i as f32 * 40.0 - self.down;
            if inside(c.mouse, 0.0, y, W, 40.0) {
                g.fill(0.0, y, W, y + 40.0, alpha(g.sep(), 0.5));
            }
            if c.s.unread.get(chat).is_some_and(|&n| n > 0) {
                g.circle(6.0, y + 20.0, 3.0, BLUE);
            }
            avatar(g, chat, 28.0, y + 20.0, 14.0);
            g.text(&ellipsize(title(chat), W - 110.0, 0.95), 50.0, y + 8.0, g.ink(), 0.95);
            let last = c.s.chats.get(chat).and_then(|m| m.last());
            let preview = match last {
                None if chat.is_empty() => "Group chat with everyone online".into(),
                None => "Say hi!".into(),
                Some(m) if m.mine => format!("You: {}", m.text),
                Some(m) if chat.is_empty() => format!("{}: {}", m.from, m.text),
                Some(m) => m.text.clone(),
            };
            g.text(&ellipsize(&preview, W - 60.0, 0.75), 50.0, y + 22.0, g.sub(), 0.75);
            if let Some(m) = last {
                g.right(&clock::at(m.time).time(c.s.set.clock24), W - 8.0, y + 9.0, g.sub(), 0.65);
            }
            g.fill(50.0, y + 39.0, W, y + 40.0, g.sep());
        }
        g.unclip();
    }

    fn talk(&mut self, g: &mut Canvas, c: &mut Cx, chat: &str) {
        let (top, bottom) = (STATUS + BAR + 1.0, INPUT - 4.0);
        let none = Vec::new();
        let all = c.s.chats.get(chat).unwrap_or(&none);
        g.clip(0.0, top, W, bottom);
        let most = W * 2.0 / 3.0;
        let mut y = bottom + self.up;
        for (i, m) in all.iter().enumerate().rev() {
            let named = chat.is_empty() && !m.mine && (i == 0 || all[i - 1].from != m.from);
            let x;
            if let Some(img) = &m.image {
                let k = (most / img.width() as f32).min(150.0 / img.height() as f32);
                let (w, h) = (img.width() as f32 * k, img.height() as f32 * k);
                y -= h + 4.0;
                x = if m.mine { W - 8.0 - w } else { 8.0 };
                g.picture(img, x, y, w, h, 9.0);
            } else {
                let lines = wrap(&m.text, most - 14.0, 0.85);
                let w = lines.iter().map(|l| width(l, 0.85)).fold(0.0, f32::max) + 14.0;
                let h = lines.len() as f32 * 9.0 + 8.0;
                y -= h + 4.0;
                x = if m.mine { W - 8.0 - w } else { 8.0 };
                let bubble = if m.mine { BLUE } else if g.dark { 0xFF26252A } else { 0xFFE9E9EB };
                g.round(x, y, w, h, 9.0, bubble);
                for (i, l) in lines.iter().enumerate() {
                    g.text(l, x + 7.0, y + 4.0 + i as f32 * 9.0, if m.mine { WHITE } else { g.ink() }, 0.85);
                }
            }
            if named {
                y -= 9.0;
                g.text(&m.from, x + 6.0, y + 1.0, g.sub(), 0.6);
            }
            if y < top {
                break;
            }
        }
        // no further up than to the first message
        self.up = if y > top + 4.0 { (self.up - (y - top - 4.0)).max(0.0) } else { self.up };
        if all.is_empty() {
            let words = if chat.is_empty() { "Messages here go to everyone online" } else { "No messages yet" };
            g.centered(words, W / 2.0, (top + bottom) / 2.0, g.sub(), 0.75);
        }
        g.unclip();
        g.fill(0.0, 0.0, W, STATUS + BAR, alpha(g.card(), 0.96));
        g.text("‹", 8.0, STATUS + 10.0, BLUE, 2.0);
        avatar(g, chat, W / 2.0, STATUS + 16.0, 11.0);
        g.centered(title(chat), W / 2.0, STATUS + 31.0, g.ink(), 0.7);
        g.fill(0.0, STATUS + BAR, W, top, g.sep());
        g.fill(0.0, bottom, W, H, alpha(g.card(), 0.96));
        g.circle(21.0, INPUT + 11.0, 10.0, if g.dark { 0xFF3A3A3C } else { 0xFFE5E5EA });
        g.centered("+", 21.0, INPUT + 5.5, g.sub(), 1.4);
        self.input.draw(g, 36.0, INPUT, W - 72.0, 22.0, if g.dark { 0xFF1C1C1E } else { 0xFFF2F2F7 }, g.ink());
        g.circle(W - 22.0, INPUT + 11.0, 10.0, if self.input.text.trim().is_empty() { GRAY } else { BLUE });
        symbol(g, "up", W - 22.0, INPUT + 11.0, 10.0, WHITE);
    }

    /// The sheet with the phone's photos and the computer's file window.
    fn sheet(&self, g: &mut Canvas, host: &dyn ClientHost, all: &[String]) {
        g.fill(0.0, 0.0, W, H, 0x66000000);
        let top = sheet(all.len());
        g.round(0.0, top, W, H - top + 20.0, 14.0, g.card());
        g.centered("Send a photo", W / 2.0, top + 8.0, g.ink(), 0.85);
        for (i, name) in all.iter().enumerate() {
            if let Some(img) = photos::load(host, name, 256) {
                g.picture(&img, 8.0 + (i % COLUMNS) as f32 * (CELL + 2.0), top + 24.0 + (i / COLUMNS) as f32 * (CELL + 2.0), CELL, CELL, 6.0);
            }
        }
        if all.is_empty() {
            g.centered("No photos yet. Take one with the Camera!", W / 2.0, top + 16.0, g.sub(), 0.65);
        }
        g.round(8.0, H - 66.0, W - 16.0, 26.0, 9.0, BLUE);
        g.centered("Choose from computer…", W / 2.0, H - 58.0, WHITE, 0.85);
        g.centered("Cancel", W / 2.0, H - 30.0, BLUE, 0.85);
    }

    fn pick(&mut self, c: &mut Cx, all: &[String]) {
        let ([x, y], top) = (c.mouse, sheet(all.len()));
        let to = self.chat.clone().unwrap_or_default();
        if inside(c.mouse, 8.0, H - 66.0, W - 16.0, 26.0) {
            std::thread::spawn(move || match pick::picture("Send a photo") {
                Ok(Some(path)) => send_photo(&to, from_disk(path)),
                Ok(None) => {}
                Err(why) => state::with(|s| s.notify("Messages", "Not sent", why)),
            });
        } else if y >= top + 24.0 && x >= 8.0 {
            let (row, column) = (((y - top - 24.0) / (CELL + 2.0)) as usize, ((x - 8.0) / (CELL + 2.0)) as usize);
            if let Some(name) = all.get(row * COLUMNS + column).filter(|_| column < COLUMNS) {
                let file = photos::file(c.host, name);
                std::thread::spawn(move || send_photo(&to, file));
                c.s.click();
            }
        }
    }

    fn send(&mut self, s: &mut State) {
        let text = self.input.text.trim().to_string();
        if let Some(to) = self.chat.clone().filter(|_| !text.is_empty()) {
            s.out.push(Order::Text { to, text });
            self.input.set("");
            self.up = 0.0;
            s.click();
        }
    }
}

impl App for Messages {
    fn badge(&self, s: &State) -> u32 {
        s.unread.values().sum()
    }

    fn open(&mut self, c: &mut Cx, with: Option<String>) {
        if let Some(chat) = with.or_else(|| self.chat.clone()) {
            self.show(c.s, chat);
        }
    }

    fn close(&mut self, s: &mut State) {
        (self.picking, self.input.focused, s.reading) = (None, false, None);
    }

    fn back(&mut self, c: &mut Cx) -> bool {
        if self.picking.take().is_some() {
            return true;
        }
        (c.s.reading, self.input.focused) = (None, false);
        self.chat.take().is_some()
    }

    fn draw(&mut self, g: &mut Canvas, c: &mut Cx) {
        match self.chat.clone() {
            Some(chat) => self.talk(g, c, &chat),
            None => self.list(g, c),
        }
        if let Some(all) = &self.picking {
            self.sheet(g, c.host, all);
        }
    }

    fn click(&mut self, c: &mut Cx, _button: i32) {
        let [x, y] = c.mouse;
        if let Some(all) = self.picking.take() {
            return self.pick(c, &all);
        }
        if self.chat.is_none() {
            let row = ((y - LIST + self.down) / 40.0) as usize;
            if let Some(chat) = chats(c.s).get(row).filter(|_| y >= LIST && !c.s.set.airplane) {
                self.show(c.s, chat.clone());
                c.s.click();
            }
        } else if y < STATUS + BAR && x < 40.0 {
            self.back(c);
        } else if inside(c.mouse, W - 34.0, INPUT, 26.0, 24.0) {
            self.send(c.s);
        } else if inside(c.mouse, 9.0, INPUT, 24.0, 22.0) {
            let mut all = photos::list(c.host);
            all.truncate(12);
            (self.picking, self.input.focused) = (Some(all), false);
            c.s.click();
        } else {
            self.input.focused = y > INPUT - 4.0;
        }
    }

    fn scroll(&mut self, c: &mut Cx, by: f32) {
        if self.chat.is_some() {
            self.up = (self.up + by * 20.0).max(0.0);
        } else {
            self.down = (self.down - by * 20.0).min(chats(c.s).len() as f32 * 40.0 - (H - LIST - 14.0)).max(0.0);
        }
    }

    fn key(&mut self, c: &mut Cx, key: &str, modifiers: u32) -> bool {
        if self.chat.is_none() || key == "key.keyboard.escape" {
            return false;
        }
        if look::enter(key) {
            self.send(c.s);
            return true;
        }
        self.input.key(c.host, key, modifiers)
    }

    fn typed(&mut self, _c: &mut Cx, letter: char) {
        if self.chat.is_some() && self.picking.is_none() {
            self.input.focused = true;
            self.input.typed(&letter.to_string());
        }
    }

    fn dropped(&mut self, files: &[PathBuf]) {
        if let (Some(to), Some(path)) = (self.chat.clone(), files.first().cloned()) {
            std::thread::spawn(move || send_photo(&to, from_disk(path)));
        }
    }
}
