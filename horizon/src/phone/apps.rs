//! The phone's small apps, each as in the Fabric version.
use super::canvas::*;
use super::look::{avatar, glyph, inside};
use super::net::{Contact, Jabba, Order, Spot, Tpa};
use super::state::State;
use super::{App, Cx, H, STATUS, W, header, look, photos};
use crate::clock;
use mod_api::{ClientHost, DrawContext, LevelRef};

const LIST: f32 = STATUS + 34.0;
const ROW: f32 = 36.0;

/// Where the player stands and looks.
fn me(host: &dyn ClientHost) -> Option<([f64; 3], f32)> {
    let e = host.local_player()?.entity();
    Some((e.position(host)?, e.rotation(host)?[0]))
}

fn level(host: &dyn ClientHost) -> Option<LevelRef> {
    host.local_player()?.entity().level(host)
}

fn dim(host: &dyn ClientHost) -> String {
    let id = level(host).and_then(|l| l.dimension().id(host)).unwrap_or_default();
    id.rsplit(':').next().unwrap_or_default().into()
}

fn pretty(dim: &str) -> String {
    match dim {
        "overworld" => "Overworld".into(),
        "the_nether" => "Nether".into(),
        "the_end" => "The End".into(),
        _ => capital(&dim.replace('_', " ")),
    }
}

fn capital(s: &str) -> String {
    let mut c = s.chars();
    c.next().map_or_else(String::new, |f| f.to_uppercase().chain(c).collect())
}

/// How far a place is, and its direction: straight up on the phone (0) is the way the player looks, to the right is more.
fn way(host: &dyn ClientHost, x: f64, z: f64) -> Option<(f64, f32, [f64; 2])> {
    let ([px, _, pz], yaw) = me(host)?;
    let (dx, dz) = (x - px, z - pz);
    Some((dx.hypot(dz), dz.atan2(dx) as f32 - (yaw + 90.0).to_radians(), [dx, dz]))
}

/// The first row to show of a list that may be longer than the screen.
fn scrolled(first: &mut i32, rows: usize, fit: f32) -> usize {
    *first = (*first).min(rows as i32 - fit as i32).max(0);
    *first as usize
}

fn no_jabba(g: &mut Canvas, y: f32) {
    g.text("You have no Jabba. Tame one with green apples.", 12.0, y, g.sub(), 0.65);
}

/// A list of Jabbas to choose from.
fn choices(g: &mut Canvas, all: &[&Jabba], first: &mut i32) {
    let from = scrolled(first, all.len(), (H - LIST - 16.0) / ROW);
    for (i, j) in all[from..].iter().take(((H - LIST - 16.0) / ROW) as usize).enumerate() {
        let y = LIST + i as f32 * ROW;
        g.round(10.0, y, W - 20.0, ROW - 4.0, 10.0, g.card());
        g.text(&ellipsize(&j.name, W - 50.0, 0.85), 18.0, y + 5.0, g.ink(), 0.85);
        g.text(&j.doing, 18.0, y + 18.0, g.sub(), 0.65);
        g.text("›", W - 24.0, y + 9.0, g.sub(), 1.2);
    }
}

fn chosen(m: [f32; 2], first: i32, all: &[&Jabba]) -> Option<String> {
    let row = ((m[1] - LIST) / ROW).floor();
    (row >= 0.0 && m[1] < H - 16.0).then(|| all.get(first as usize + row as usize).map(|j| j.id.clone()))?
}

// ---- Contacts: everyone who is really online, straight from the server

#[derive(Default)]
pub struct People {
    selected: Option<Contact>,
    scroll: f32,
}

impl App for People {
    fn back(&mut self, _c: &mut Cx) -> bool {
        self.selected.take().is_some()
    }

    fn scroll(&mut self, c: &mut Cx, by: f32) {
        self.scroll = (self.scroll - by * 20.0).min(c.s.roster.len() as f32 * 34.0 - 300.0).max(0.0);
    }

    fn draw(&mut self, g: &mut Canvas, c: &mut Cx) {
        if let Some(p) = &self.selected {
            g.text("‹ Contacts", 8.0, STATUS + 4.0, BLUE, 0.9);
            avatar(g, &p.name, W / 2.0, 80.0, 30.0);
            g.centered(&p.name, W / 2.0, 118.0, g.ink(), 1.4);
            g.centered(&format!("{} • ping {} ms", pretty(&p.dim), p.ping.0), W / 2.0, 136.0, g.sub(), 0.7);
            for (i, (label, col)) in [("message", BLUE), ("teleport", PURPLE), ("bring here", TEAL)].into_iter().enumerate() {
                let (third, x) = ((W - 28.0) / 3.0, 14.0 + i as f32 * (W - 28.0) / 3.0);
                let wide = third - 6.0;
                let card = if inside(c.mouse, x, 152.0, wide, 44.0) { mix(g.card(), col, 0.15) } else { g.card() };
                g.round(x, 152.0, wide, 44.0, 10.0, card);
                g.circle(x + wide / 2.0, 166.0, 8.0, col);
                g.centered(label, x + wide / 2.0, 180.0, col, 0.65);
            }
            g.round(14.0, 206.0, W - 28.0, 50.0, 10.0, g.card());
            g.text("Teleports ask them first and wait", 22.0, 216.0, g.sub(), 0.65);
            g.text("5 seconds. Don't move!", 22.0, 226.0, g.sub(), 0.65);
            return;
        }
        let top = header(g, "Contacts", None);
        g.text(&format!("{} online now (server verified)", c.s.roster.len()), 12.0, top - 1.0, g.sub(), 0.65);
        g.clip(0.0, top + 10.0, W, H - 14.0);
        for (i, p) in c.s.roster.iter().enumerate() {
            let y = top + 10.0 + i as f32 * 34.0 - self.scroll;
            if inside(c.mouse, 0.0, y, W, 34.0) {
                g.fill(0.0, y, W, y + 34.0, alpha(g.sep(), 0.5));
            }
            avatar(g, &p.name, 24.0, y + 17.0, 12.0);
            let me = if p.name == c.s.me { " (me)" } else { "" };
            g.text(&format!("{}{me}", p.name), 44.0, y + 7.0, g.ink(), 0.9);
            g.text(&format!("{} • {} ms", pretty(&p.dim), p.ping.0), 44.0, y + 19.0, g.sub(), 0.65);
            g.fill(44.0, y + 33.0, W, y + 34.0, g.sep());
        }
        g.unclip();
    }

    fn click(&mut self, c: &mut Cx, _button: i32) {
        let [x, y] = c.mouse;
        if let Some(p) = self.selected.clone() {
            if y < STATUS + 16.0 {
                self.selected = None;
            } else if (152.0..196.0).contains(&y) {
                c.s.click();
                match ((x - 14.0) / ((W - 28.0) / 3.0)).floor() as i32 {
                    0 => c.go = Some(("Messages", Some(p.name))),
                    1 => teleport(c.s, Tpa::To, &p.name),
                    2 => teleport(c.s, Tpa::Here, &p.name),
                    _ => {}
                }
            }
            return;
        }
        let row = ((y - LIST - 10.0 + self.scroll) / 34.0).floor();
        if y >= LIST + 10.0 {
            if let Some(p) = c.s.roster.get(row as usize) {
                self.selected = Some(p.clone());
                c.s.click();
            }
        }
    }
}

// ---- Teleport: /tpa and the like

fn teleport(s: &mut State, what: Tpa, who: &str) {
    if matches!(what, Tpa::Accept | Tpa::Deny) {
        s.asked = None;
    }
    let words = match what {
        Tpa::To => format!("Asked {who} if you can teleport to them"),
        Tpa::Here => format!("Asked {who} to teleport to you"),
        Tpa::Accept => "Accepted - hold still for 5 seconds".into(),
        Tpa::Deny => "Declined".into(),
        Tpa::Cancel => "Cancelled".into(),
    };
    s.out.push(Order::Tpa { what, who: who.into() });
    s.notify("Teleport", "Teleport", &words);
}

pub struct Teleport;

impl App for Teleport {
    fn badge(&self, s: &State) -> u32 {
        s.asked.is_some() as u32
    }

    fn draw(&mut self, g: &mut Canvas, c: &mut Cx) {
        let mut y = header(g, "Teleport", None);
        let half = (W - 46.0) / 2.0;
        if let Some((from, here)) = &c.s.asked {
            g.round(10.0, y, W - 20.0, 84.0, 14.0, mix(g.card(), PURPLE, 0.2));
            avatar(g, from, 32.0, y + 24.0, 14.0);
            g.text(from, 52.0, y + 12.0, g.ink(), 1.0);
            g.text(if *here { "wants you to come to them" } else { "wants to teleport to you" }, 52.0, y + 25.0, g.sub(), 0.7);
            g.round(18.0, y + 48.0, half, 26.0, 13.0, RED);
            g.centered("Decline", 18.0 + half / 2.0, y + 57.0, WHITE, 0.85);
            g.round(28.0 + half, y + 48.0, half, 26.0, 13.0, GREEN);
            g.centered("Accept", 28.0 + half * 1.5, y + 57.0, WHITE, 0.85);
            y += 94.0;
        }
        g.text("PLAYERS", 14.0, y, g.sub(), 0.65);
        y += 10.0;
        for p in c.s.roster.iter().filter(|p| p.name != c.s.me) {
            if y + 34.0 > H - 46.0 {
                break;
            }
            g.round(10.0, y, W - 20.0, 30.0, 9.0, g.card());
            avatar(g, &p.name, 26.0, y + 15.0, 9.0);
            g.text(&ellipsize(&p.name, 60.0, 0.8), 40.0, y + 11.0, g.ink(), 0.8);
            for (x, label, col) in [(W - 98.0, "Go to", PURPLE), (W - 54.0, "Bring", TEAL)] {
                g.round(x, y + 6.0, 40.0, 18.0, 9.0, col);
                g.centered(label, x + 20.0, y + 11.0, WHITE, 0.65);
            }
            y += 34.0;
        }
        if c.s.roster.len() <= 1 {
            g.centered("Nobody else is online", W / 2.0, y + 10.0, g.sub(), 0.75);
        }
        g.round(10.0, H - 44.0, W - 20.0, 24.0, 12.0, g.card());
        g.centered("Cancel my requests", W / 2.0, H - 36.0, RED, 0.8);
    }

    fn click(&mut self, c: &mut Cx, _button: i32) {
        let m = c.mouse;
        let mut y = LIST;
        c.s.click();
        if let Some((from, _)) = c.s.asked.clone() {
            if inside(m, 0.0, y + 48.0, W, 26.0) {
                return teleport(c.s, if m[0] < W / 2.0 { Tpa::Deny } else { Tpa::Accept }, &from);
            }
            y += 94.0;
        }
        y += 10.0;
        if inside(m, 0.0, H - 44.0, W, 24.0) {
            return teleport(c.s, Tpa::Cancel, "");
        }
        let others: Vec<String> = c.s.roster.iter().map(|p| p.name.clone()).filter(|n| *n != c.s.me).collect();
        for name in others {
            if inside(m, W - 98.0, y + 6.0, 40.0, 18.0) {
                teleport(c.s, Tpa::To, &name);
            } else if inside(m, W - 54.0, y + 6.0, 40.0, 18.0) {
                teleport(c.s, Tpa::Here, &name);
            }
            y += 34.0;
        }
    }
}

// ---- Santa Tracker

const FACTS: [&str; 6] = [
    "Rudolph's nose glows brighter in snowstorms.",
    "Santa can only visit at night. Stay up!",
    "Sleep through the night and he leaves gifts by your bed.",
    "Unwrap presents by right-clicking them.",
    "Some presents contain coal. Be nice!",
    "Christmas lights grow on trees all by themselves here.",
];

pub struct Santa;

impl App for Santa {
    fn light(&self, _dark: bool) -> bool {
        true
    }

    fn draw(&mut self, g: &mut Canvas, c: &mut Cx) {
        g.gradient(0.0, 0.0, W, H, 0xFF0B1A3A, 0xFF1E3D6B);
        g.text("Santa Tracker", 12.0, 30.0, WHITE, 1.5);
        let left = clock::now().to_christmas();
        let left = if left <= 0 { "IT'S CHRISTMAS!".into() } else { format!("{}d {}h {}m {}s", left / 86400, left / 3600 % 24, left / 60 % 60, left % 60) };
        g.round(10.0, 52.0, W - 20.0, 44.0, 12.0, 0x40FFFFFF);
        g.text("COUNTDOWN TO CHRISTMAS", 18.0, 58.0, 0xFFFFD0D0, 0.6);
        g.text(&left, 18.0, 70.0, WHITE, 1.3);
        let [state, x, z] = c.s.santa;
        let words = match state {
            2 => "Santa is flying over the server right now!",
            1 => "Santa is coming tonight! Stay up late.",
            _ => "No sleigh sighted tonight... yet.",
        };
        g.round(10.0, 104.0, W - 20.0, 26.0, 12.0, if state > 0 { 0xC0C8202E } else { 0x40FFFFFF });
        g.centered(words, W / 2.0, 113.0, WHITE, 0.65);
        let (cx, cy, r) = (W / 2.0, 222.0, 70.0);
        for i in (1..=3).rev() {
            g.circle(cx, cy, r * i as f32 / 3.0, if i == 3 { 0x5030D158 } else { 0x3030D158 });
        }
        g.fill(cx - r, cy, cx + r, cy + 1.0, 0x6030D158);
        g.fill(cx, cy - r, cx + 1.0, cy + r, 0x6030D158);
        let (sin, cos) = ((clock::millis() % 3_769_911) as f32 / 600.0).sin_cos();
        g.line(cx, cy, cx + cos * r, cy + sin * r, 2.0, 0xA030D158);
        g.circle(cx, cy, 3.0, WHITE);
        match way(c.host, x as f64, z as f64).filter(|_| state == 2) {
            Some((far, a, _)) => {
                let d = (far as f32 / 2.0).min(r - 6.0);
                let (sx, sy) = (cx + a.sin() * d, cy - a.cos() * d);
                g.circle(sx, sy, 5.0, 0xFFFF3030);
                g.circle(sx, sy, 2.0, WHITE);
                g.centered(&format!("{far:.0} blocks away"), W / 2.0, cy + r + 8.0, WHITE, 0.8);
            }
            None => g.centered("Radar shows Santa when he's in the sky", W / 2.0, cy + r + 8.0, 0xB0FFFFFF, 0.6),
        }
        g.round(10.0, H - 62.0, W - 20.0, 34.0, 12.0, 0x40FFFFFF);
        g.text("❄ DID YOU KNOW", 18.0, H - 56.0, 0xFFBFD7FF, 0.55);
        let fact = FACTS[(clock::millis() / 6000) as usize % FACTS.len()];
        g.text(&ellipsize(fact, W - 36.0, 0.65), 18.0, H - 44.0, WHITE, 0.65);
    }
}

// ---- Weather where the player stands

pub struct Weather;

impl App for Weather {
    fn light(&self, _dark: bool) -> bool {
        true
    }

    fn draw(&mut self, g: &mut Canvas, c: &mut Cx) {
        let host = c.host;
        let (Some(level), Some(([x, y, z], _))) = (level(host), me(host)) else { return };
        let pos = [x.floor() as i32, y.floor() as i32, z.floor() as i32];
        let biome = level.client_biome(host, pos).unwrap_or_default();
        let base = level.biome_properties(host, &biome).map_or(0.8, |b| b.temperature);
        let wet = level.is_raining(host) == Some(true);
        // it gets colder with height, as the game has it
        let snowing = wet && base - (y as f32 - level.sea_level(host).unwrap_or(63) as f32 - 17.0).max(0.0) * 0.00125 < 0.15;
        let time = level.day_time(host).unwrap_or(0).rem_euclid(24000);
        let night = (13000..23000).contains(&time);
        let (top, bottom) = if night { (0xFF0B1430, 0xFF243B6B) } else if snowing { (0xFF6F8AA8, 0xFFB8C6D6) } else { (0xFF2F80ED, 0xFF7CC4FF) };
        g.gradient(0.0, 0.0, W, H, top, bottom);
        let name = biome.rsplit(':').next().unwrap_or_default().replace('_', " ");
        let warm = (base * 30.0 - 8.0 - if night { 5.0 } else { 0.0 } - (y as f32 - 90.0).max(0.0) / 8.0).round() as i32;
        g.centered(&capital(&name), W / 2.0, 44.0, WHITE, 1.3);
        g.centered(&format!("{warm}°"), W / 2.0 + 4.0, 62.0, WHITE, 5.0);
        let sky = match (snowing, wet, night) {
            (true, ..) => "Snow",
            (_, true, _) if level.is_thundering(host) == Some(true) => "Thunderstorms",
            (_, true, _) => "Rain",
            (.., true) => "Clear Night",
            _ => "Sunny",
        };
        g.centered(sky, W / 2.0, 108.0, WHITE, 1.0);
        g.centered(&format!("H:{}°  L:{}°", warm + 3, warm - 6), W / 2.0, 121.0, 0xE0FFFFFF, 0.85);
        g.round(10.0, 142.0, W - 20.0, 74.0, 14.0, 0x30000000);
        g.text(if snowing { "Snow will keep piling up. Bring a shovel!" } else { "Bundle up, it's winter out there." }, 18.0, 150.0, WHITE, 0.6);
        g.fill(18.0, 161.0, W - 18.0, 162.0, 0x40FFFFFF);
        for i in 0..6 {
            let x = 20.0 + i as f32 * (W - 36.0) / 6.0;
            let hour = (time / 1000 + 6 + i) % 24;
            let dark = !(6..19).contains(&hour);
            g.text(&if i == 0 { "Now".into() } else { format!("{hour:02}") }, x, 168.0, WHITE, 0.65);
            if wet {
                g.text(if snowing { "❄" } else { "☂" }, x + 1.0, 182.0, WHITE, 1.0);
            } else {
                g.circle(x + 5.0, 186.0, 4.0, if dark { 0xFFE8E8F0 } else { YELLOW });
            }
            g.text(&format!("{}°", warm - if dark { 4 } else { 0 }), x, 198.0, WHITE, 0.65);
        }
        let half = (W - 26.0) / 2.0;
        let minutes = (time + 6000) % 24000 * 1440 / 24000;
        for (x, title, value) in [(10.0, "WORLD TIME", format!("{:02}:{:02}", minutes / 60, minutes % 60)), (16.0 + half, "ALTITUDE", format!("Y {}", pos[1]))] {
            g.round(x, 224.0, half, 60.0, 14.0, 0x30000000);
            g.text(title, x + 8.0, 232.0, 0xC0FFFFFF, 0.55);
            g.text(&value, x + 8.0, 246.0, WHITE, 1.6);
        }
    }
}

// ---- Clock with a stopwatch

#[derive(Default)]
pub struct Clock {
    start: Option<u64>,
    before: u64,
}

impl App for Clock {
    fn light(&self, _dark: bool) -> bool {
        true
    }

    fn draw(&mut self, g: &mut Canvas, c: &mut Cx) {
        g.fill(0.0, 0.0, W, H, BLACK);
        g.text("Clock", 12.0, 30.0, WHITE, 1.5);
        let (cx, cy, r) = (W / 2.0, 130.0, 62.0);
        g.circle(cx, cy, r, 0xFFF2F2F7);
        for i in 0..12 {
            let (sin, cos) = (i as f32 * std::f32::consts::PI / 6.0).sin_cos();
            g.circle(cx + sin * (r - 8.0), cy - cos * (r - 8.0), 1.2, BLACK);
        }
        let t = clock::now();
        let second = t.second as f32 + (clock::millis() % 1000) as f32 / 1000.0;
        let minute = t.minute as f32 + second / 60.0;
        for (part, long, col, wide) in [((t.hour % 12) as f32 / 12.0 + minute / 720.0, 0.5, BLACK, 2.6), (minute / 60.0, 0.75, BLACK, 2.0), (second / 60.0, 0.85, ORANGE, 1.0)] {
            let (sin, cos) = (part * std::f32::consts::TAU).sin_cos();
            g.line(cx, cy, cx + sin * r * long, cy - cos * r * long, wide, col);
        }
        g.circle(cx, cy, 3.0, ORANGE);
        g.centered(&t.time(c.s.set.clock24), W / 2.0, cy + r + 8.0, WHITE, 1.2);
        let ms = self.before + self.start.map_or(0, |s| clock::millis() - s);
        g.centered(&format!("{:02}:{:02}.{:02}", ms / 60000, ms / 1000 % 60, ms / 10 % 100), W / 2.0, 240.0, WHITE, 2.6);
        let on = self.start.is_some();
        g.circle(50.0, 300.0, 24.0, 0xFF333336);
        g.centered("Reset", 50.0, 296.0, if on { GRAY } else { WHITE }, 0.8);
        g.circle(W - 50.0, 300.0, 24.0, if on { 0xFF4A1A17 } else { 0xFF0E3A1B });
        g.centered(if on { "Stop" } else { "Start" }, W - 50.0, 296.0, if on { RED } else { GREEN }, 0.8);
    }

    fn click(&mut self, c: &mut Cx, _button: i32) {
        if inside(c.mouse, W - 74.0, 276.0, 48.0, 48.0) {
            match self.start.take() {
                Some(s) => self.before += clock::millis() - s,
                None => self.start = Some(clock::millis()),
            }
            c.s.click();
        } else if inside(c.mouse, 26.0, 276.0, 48.0, 48.0) && self.start.is_none() {
            self.before = 0;
            c.s.click();
        }
    }
}

// ---- Maps: a compass and the players in sight

pub struct Maps;

impl App for Maps {
    fn draw(&mut self, g: &mut Canvas, c: &mut Cx) {
        let host = c.host;
        let Some(([x, y, z], yaw)) = me(host) else { return };
        let top = header(g, "Maps", None);
        g.round(10.0, top, W - 20.0, 46.0, 12.0, g.card());
        g.text("YOU ARE AT", 18.0, top + 7.0, g.sub(), 0.6);
        g.text(&format!("{}, {}, {}", x.floor(), y.floor(), z.floor()), 18.0, top + 19.0, g.ink(), 1.2);
        g.right(&pretty(&dim(host)), W - 18.0, top + 10.0, g.sub(), 0.7);
        let (cx, cy, r) = (W / 2.0, top + 140.0, 80.0);
        g.circle(cx, cy, r, if g.dark { 0xFF1E2B1E } else { 0xFFDDEFD5 });
        g.circle(cx, cy, r - 1.0, if g.dark { 0xFF243A24 } else { 0xFFE9F6E2 });
        for (i, name) in ["S", "W", "N", "E"].into_iter().enumerate() {
            let (sin, cos) = (i as f32 * 90.0 - yaw).to_radians().sin_cos();
            g.centered(name, cx + sin * (r - 10.0), cy - cos * (r - 10.0) - 4.0, if i == 2 { RED } else { g.ink() }, 0.9);
        }
        let mine = host.local_player();
        for p in level(host).and_then(|l| l.online_players(host)).unwrap_or_default().into_iter().filter(|p| Some(*p) != mine) {
            let (Some(at), Some(name)) = (p.entity().position(host), p.name(host)) else { continue };
            let Some((far, a, _)) = way(host, at[0], at[2]) else { continue };
            let d = (far as f32).min(r - 18.0);
            let (px, py) = (cx + a.sin() * d, cy - a.cos() * d);
            avatar(g, &name, px, py, 5.0);
            g.centered(&format!("{name} {far:.0}m"), px, py + 7.0, g.ink(), 0.5);
        }
        g.path(poly(&[[cx, cy - 5.0], [cx + 4.0, cy + 4.0], [cx, cy + 2.0], [cx - 4.0, cy + 4.0]], true), BLUE);
        let names = ["South", "South-West", "West", "North-West", "North", "North-East", "East", "South-East"];
        g.text(&format!("Facing {}", names[(yaw / 45.0).round().rem_euclid(8.0) as usize % 8]), 14.0, cy + r + 8.0, g.sub(), 0.75);
    }
}

// ---- Photos taken with the camera

#[derive(Default)]
pub struct Photos {
    files: Vec<String>,
    viewing: Option<usize>,
    scroll: f32,
}

const CELL: f32 = (W - 4.0) / 3.0;

impl App for Photos {
    fn open(&mut self, c: &mut Cx, _with: Option<String>) {
        *self = Photos { files: photos::list(c.host), ..Photos::default() };
    }

    fn back(&mut self, _c: &mut Cx) -> bool {
        self.viewing.take().is_some()
    }

    fn light(&self, dark: bool) -> bool {
        self.viewing.is_some() || dark
    }

    fn draw(&mut self, g: &mut Canvas, c: &mut Cx) {
        if let Some(i) = self.viewing {
            g.fill(0.0, 0.0, W, H, BLACK);
            if let Some(img) = photos::load(c.host, &self.files[i], 1024) {
                let high = W * img.height() as f32 / img.width() as f32;
                g.picture(&img, 0.0, (H - high) / 2.0, W, high, 0.0);
            }
            g.text("‹ Library", 8.0, STATUS + 4.0, BLUE, 0.95);
            return g.centered(&format!("{} of {}", i + 1, self.files.len()), W / 2.0, H - 30.0, 0xFFB0B0B5, 0.65);
        }
        let top = header(g, "Photos", None);
        let n = self.files.len();
        g.text(&format!("{n} photo{}", if n == 1 { "" } else { "s" }), 12.0, top - 1.0, g.sub(), 0.68);
        if n == 0 {
            g.centered("Take one with the Camera app!", W / 2.0, top + 40.0, g.sub(), 0.85);
        }
        g.clip(0.0, top + 9.0, W, H - 12.0);
        for (i, name) in self.files.iter().enumerate() {
            let (x, y) = (1.0 + (i % 3) as f32 * (CELL + 1.0), top + 9.0 + (i / 3) as f32 * (CELL + 1.0) - self.scroll);
            if y + CELL >= top && y <= H {
                if let Some(img) = photos::load(c.host, name, 256) {
                    g.picture(&img, x, y, CELL, CELL, 0.0);
                }
            }
        }
        g.unclip();
    }

    fn click(&mut self, c: &mut Cx, _button: i32) {
        let [x, y] = c.mouse;
        if let Some(i) = self.viewing {
            self.viewing = if y < STATUS + 16.0 { None } else if x > W / 2.0 { Some((i + 1).min(self.files.len() - 1)) } else { Some(i.saturating_sub(1)) };
            return;
        }
        let top = LIST + 9.0;
        let i = ((y - top + self.scroll) / (CELL + 1.0)) as usize * 3 + (x / (CELL + 1.0)).clamp(0.0, 2.0) as usize;
        if y >= top && i < self.files.len() {
            self.viewing = Some(i);
            c.s.click();
        }
    }

    fn scroll(&mut self, _c: &mut Cx, by: f32) {
        let most = self.files.len().div_ceil(3) as f32 * (CELL + 1.0) - (H - LIST - 21.0);
        self.scroll = (self.scroll - by * 24.0).min(most).max(0.0);
    }
}

// ---- Calculator

const KEYS: [[&str; 4]; 5] = [["AC", "+/-", "%", "÷"], ["7", "8", "9", "×"], ["4", "5", "6", "-"], ["1", "2", "3", "+"], ["0", "", ".", "="]];
const KEY: f32 = (W - 50.0) / 4.0;

pub struct Calculator {
    display: String,
    before: Option<f64>,
    op: Option<&'static str>,
    /// The next number starts anew.
    fresh: bool,
}

impl Default for Calculator {
    fn default() -> Self {
        Calculator { display: "0".into(), before: None, op: None, fresh: true }
    }
}

/// A number with ten digits at most, so that 0.1 + 0.2 is 0.3.
fn digits(v: f64) -> String {
    let s = format!("{v:.9e}").parse::<f64>().map_or_else(|_| "Error".into(), |v| v.to_string());
    if !v.is_finite() {
        "Error".into()
    } else if s.len() <= 12 {
        s
    } else {
        format!("{:e}", format!("{v:.5e}").parse::<f64>().unwrap())
    }
}

impl Calculator {
    fn press(&mut self, key: &'static str) {
        if self.display == "Error" {
            *self = Calculator::default();
        }
        let now: f64 = self.display.parse().unwrap_or(0.0);
        match key {
            "AC" => *self = Calculator::default(),
            "+/-" => self.display = self.display.strip_prefix('-').map_or_else(|| format!("-{}", self.display), String::from),
            "%" => self.display = digits(now / 100.0),
            "÷" | "×" | "-" | "+" | "=" => {
                let done = match (self.before, self.op) {
                    (Some(a), Some(op)) if !self.fresh => match op {
                        "+" => a + now,
                        "-" => a - now,
                        "×" => a * now,
                        _ => a / now,
                    },
                    _ => now,
                };
                self.display = digits(done);
                (self.before, self.op, self.fresh) = (Some(done).filter(|d| d.is_finite()), Some(key).filter(|&k| k != "="), true);
            }
            "." if self.fresh => (self.display, self.fresh) = ("0.".into(), false),
            "." if self.display.contains('.') => {}
            _ => {
                if self.fresh || self.display == "0" && key != "." {
                    self.display = key.into();
                } else if self.display.len() < 12 {
                    self.display += key;
                }
                self.fresh = false;
            }
        }
    }
}

impl App for Calculator {
    fn light(&self, _dark: bool) -> bool {
        true
    }

    fn draw(&mut self, g: &mut Canvas, c: &mut Cx) {
        g.fill(0.0, 0.0, W, H, BLACK);
        let size = if self.display.len() > 9 { 2.2 } else { 3.4 };
        g.right(&self.display, W - 14.0, 150.0 - size * 8.0, WHITE, size);
        for (r, row) in KEYS.iter().enumerate() {
            for (i, key) in row.iter().enumerate().filter(|k| !k.1.is_empty()) {
                let (x, y) = (10.0 + i as f32 * (KEY + 10.0), 170.0 + r as f32 * (KEY + 10.0));
                let wide = if *key == "0" { KEY * 2.0 + 10.0 } else { KEY };
                let held = i == 3 && self.op == Some(key) && self.fresh;
                let mut col = match (i, r) {
                    (3, _) => if held { WHITE } else { ORANGE },
                    (_, 0) => 0xFFA5A5A5,
                    _ => 0xFF333333,
                };
                if inside(c.mouse, x, y, wide, KEY) {
                    col = mix(col, WHITE, 0.25);
                }
                g.round(x, y, wide, KEY, KEY / 2.0, col);
                let ink = if held { ORANGE } else if r == 0 && i < 3 { BLACK } else { WHITE };
                g.centered(key, x + KEY / 2.0, y + KEY / 2.0 - 6.0, ink, 1.4);
            }
        }
    }

    fn click(&mut self, c: &mut Cx, _button: i32) {
        let (r, i) = ((c.mouse[1] - 170.0) / (KEY + 10.0), (c.mouse[0] - 10.0) / (KEY + 10.0));
        if (0.0..5.0).contains(&r) && (0.0..4.0).contains(&i) {
            let key = KEYS[r as usize][i as usize];
            c.s.click();
            self.press(if key.is_empty() { "0" } else { key });
        }
    }

    fn key(&mut self, c: &mut Cx, key: &str, _modifiers: u32) -> bool {
        if look::enter(key) {
            c.s.click();
            self.press("=");
        }
        look::enter(key)
    }

    fn typed(&mut self, c: &mut Cx, letter: char) {
        let name = match letter {
            '*' => "×".into(),
            '/' => "÷".into(),
            'c' | 'C' => "AC".into(),
            _ => letter.to_string(),
        };
        if let Some(key) = KEYS.iter().flatten().find(|k| **k == name) {
            c.s.click();
            self.press(key);
        }
    }
}

// ---- Notes, saved on the computer

const NOTE: usize = 4000;

#[derive(Default)]
pub struct Notes {
    editing: Option<usize>,
    scroll: f32,
}

impl Notes {
    fn done(&mut self, s: &mut State) -> bool {
        let Some(i) = self.editing.take() else { return false };
        if s.set.notes.get(i).is_some_and(|n| n.trim().is_empty()) {
            s.set.notes.remove(i);
        }
        self.scroll = 0.0;
        s.save();
        true
    }

    fn write(&mut self, c: &mut Cx, text: &str) {
        if let Some(n) = self.editing.and_then(|i| c.s.set.notes.get_mut(i)) {
            let room = NOTE.saturating_sub(n.chars().count());
            n.extend(text.chars().filter(|&l| look::allowed(l) || l == '\n').take(room));
        }
    }
}

impl App for Notes {
    fn back(&mut self, c: &mut Cx) -> bool {
        self.done(c.s)
    }

    fn close(&mut self, s: &mut State) {
        self.done(s);
    }

    fn draw(&mut self, g: &mut Canvas, c: &mut Cx) {
        let notes = &c.s.set.notes;
        if let Some(text) = self.editing.and_then(|i| notes.get(i)) {
            g.text("‹ Notes", 8.0, STATUS + 4.0, ORANGE, 0.9);
            g.text("Done", W - 32.0, STATUS + 4.0, ORANGE, 0.9);
            let lines: Vec<String> = text.split('\n').flat_map(|p| wrap(p, W - 24.0, 0.9)).collect();
            // the end of a long note stays in sight while it is written
            let top = STATUS + 22.0 - (lines.len() as f32 * 10.0 - (H - STATUS - 40.0)).max(0.0);
            g.clip(0.0, STATUS + 18.0, W, H - 14.0);
            for (i, l) in lines.iter().enumerate() {
                g.text(l, 12.0, top + i as f32 * 10.0, g.ink(), 0.9);
            }
            if clock::millis() / 500 % 2 == 0 {
                let (x, y) = (12.0 + width(lines.last().map_or("", String::as_str), 0.9), top + lines.len().max(1) as f32 * 10.0);
                g.fill(x, y - 10.0, x + 1.0, y - 1.0, ORANGE);
            }
            return g.unclip();
        }
        let top = header(g, "Notes", None);
        g.clip(0.0, top, W, H - 48.0);
        g.round(10.0, top - self.scroll, W - 20.0, (notes.len() as f32 * 34.0).max(30.0), 12.0, g.card());
        for (i, n) in notes.iter().enumerate() {
            let y = top + i as f32 * 34.0 - self.scroll;
            let (title, rest) = n.split_once('\n').unwrap_or((n, "No additional text"));
            g.text(&ellipsize(if title.is_empty() { "New Note" } else { title }, W - 40.0, 0.9), 18.0, y + 7.0, g.ink(), 0.9);
            g.text(&ellipsize(&rest.replace('\n', " "), W - 40.0, 0.7), 18.0, y + 20.0, g.sub(), 0.7);
            if i + 1 < notes.len() {
                g.fill(18.0, y + 33.0, W - 10.0, y + 34.0, g.sep());
            }
        }
        g.unclip();
        g.centered(&format!("{} Notes", notes.len()), W / 2.0, H - 36.0, g.sub(), 0.7);
        g.text("✎", W - 30.0, H - 40.0, ORANGE, 1.4);
    }

    fn scroll(&mut self, c: &mut Cx, by: f32) {
        self.scroll = (self.scroll - by * 20.0).min(c.s.set.notes.len() as f32 * 34.0 - (H - 48.0 - LIST)).max(0.0);
    }

    fn click(&mut self, c: &mut Cx, _button: i32) {
        let y = c.mouse[1];
        if self.editing.is_some() {
            if y < STATUS + 16.0 {
                self.done(c.s);
            }
            return;
        }
        let row = ((y - LIST + self.scroll) / 34.0) as usize;
        if inside(c.mouse, W - 40.0, H - 48.0, 34.0, 30.0) {
            c.s.set.notes.insert(0, String::new());
            self.editing = Some(0);
        } else if (LIST..H - 48.0).contains(&y) && row < c.s.set.notes.len() {
            self.editing = Some(row);
        } else {
            return;
        }
        c.s.click();
    }

    fn key(&mut self, c: &mut Cx, key: &str, modifiers: u32) -> bool {
        if self.editing.is_none() || key == "key.keyboard.escape" {
            return false;
        }
        if key == "key.keyboard.v" && modifiers & (2 | 8) != 0 {
            self.write(c, &c.host.clipboard_text().unwrap_or_default().replace("\r\n", "\n"));
        } else if key == "key.keyboard.backspace" {
            self.editing.and_then(|i| c.s.set.notes.get_mut(i)).and_then(String::pop);
        } else if look::enter(key) {
            self.write(c, "\n");
        }
        true
    }

    fn typed(&mut self, c: &mut Cx, letter: char) {
        self.write(c, &letter.to_string());
    }
}

// ---- Jabbas: where each of the player's is, what he is doing, and the way there

const TALL: f32 = 46.0;
const BRING: [f32; 4] = [W - 54.0, STATUS + 16.0, 44.0, 18.0];

#[derive(Default)]
pub struct Jabbas {
    first: i32,
}

impl App for Jabbas {
    fn click(&mut self, c: &mut Cx, _button: i32) {
        let [x, y, w, h] = BRING;
        if inside(c.mouse, x, y, w, h) {
            c.s.out.push(Order::Bring);
            c.s.click();
        }
    }

    fn scroll(&mut self, _c: &mut Cx, by: f32) {
        self.first -= by.signum() as i32;
    }

    fn draw(&mut self, g: &mut Canvas, c: &mut Cx) {
        let top = header(g, "Jabbas", None);
        let [x, y, w, h] = BRING;
        g.round(x, y, w, h, 9.0, if inside(c.mouse, x, y, w, h) { 0xFF3D8BFF } else { BLUE });
        g.centered("Bring", x + w / 2.0, y + 5.0, WHITE, 0.7);
        if c.s.jabbas.is_empty() {
            no_jabba(g, top);
        }
        let fit = (H - top - 20.0) / TALL;
        let first = scrolled(&mut self.first, c.s.jabbas.len(), fit);
        let here = dim(c.host);
        for (i, j) in c.s.jabbas[first..].iter().take(fit as usize).enumerate() {
            let y = top + i as f32 * TALL;
            g.round(10.0, y, W - 20.0, TALL - 4.0, 10.0, g.card());
            g.text(&ellipsize(&j.name, 130.0, 0.85), 18.0, y + 5.0, g.ink(), 0.85);
            g.text(&j.doing, 18.0, y + 17.0, g.sub(), 0.65);
            g.text(&format!("{}, {}, {}", j.x.0, j.y.0, j.z.0), 18.0, y + 28.0, g.ink(), 0.65);
            let cx = W - 34.0;
            match way(c.host, j.x.0 as f64 + 0.5, j.z.0 as f64 + 0.5).filter(|_| here == j.dim) {
                Some((far, a, _)) => {
                    let (sx, sy, cy) = (a.sin() * 8.0, -a.cos() * 8.0, y + 14.0);
                    g.line(cx - sx, cy - sy, cx + sx, cy + sy, 2.0, BLUE);
                    g.circle(cx + sx, cy + sy, 3.0, BLUE);
                    g.centered(&format!("{far:.0}m"), cx, y + 28.0, g.ink(), 0.65);
                }
                None => g.centered(&pretty(&j.dim), cx, y + 17.0, g.sub(), 0.6),
            }
        }
    }
}

// ---- Jabba Cam: what a Jabba with goggles sees

#[derive(Default)]
pub struct JabbaCam {
    watching: Option<String>,
    first: i32,
}

const VIEW: [f32; 4] = [0.0, 50.0, W, H - 90.0];

impl JabbaCam {
    fn stop(&mut self, s: &mut State) -> bool {
        // its time is over: the next tick tells the server
        s.watched.iter_mut().for_each(|w| w.1 = 0);
        self.watching.take().is_some()
    }
}

impl App for JabbaCam {
    fn light(&self, dark: bool) -> bool {
        self.watching.is_some() || dark
    }

    fn close(&mut self, s: &mut State) {
        self.stop(s);
    }

    fn back(&mut self, c: &mut Cx) -> bool {
        self.stop(c.s)
    }

    fn scroll(&mut self, _c: &mut Cx, by: f32) {
        self.first -= by.signum() as i32;
    }

    fn draw(&mut self, g: &mut Canvas, c: &mut Cx) {
        let hurt = c.host.local_player().and_then(|p| p.entity().hurt_time(c.host)).unwrap_or(0) > 0;
        if hurt && self.stop(c.s) {
            c.s.notify("Jabba Cam", "Look out!", "Something is hurting you.");
        }
        if let Some(id) = &self.watching {
            c.s.watched = Some((id.clone(), clock::millis() + 1000));
            g.fill(0.0, 0.0, W, H, BLACK);
            g.text("‹ Back", 8.0, 32.0, BLUE, 0.95);
            if c.s.view().is_some() {
                // shortcut: the whole window shows his view and the phone is open there; a picture of its own needs a second
                // camera, which Horizon does not give a mod
                let [x, y, w, h] = VIEW;
                g.clear(rounded(x, y, w, h, 0.0), tiny_skia::FillRule::Winding);
            } else {
                g.centered(if c.s.blind.is_empty() { "Connecting..." } else { &c.s.blind }, W / 2.0, H / 2.0, WHITE, 0.8);
            }
            if let Some(j) = c.s.jabbas.iter().find(|j| j.id == *id) {
                g.centered(&ellipsize(&j.name, W - 20.0, 0.8), W / 2.0, H - 34.0, WHITE, 0.8);
                g.centered(&j.doing, W / 2.0, H - 22.0, 0xFFB0B0B5, 0.65);
            }
            return;
        }
        header(g, "Jabba Cam", None);
        let all: Vec<&Jabba> = c.s.jabbas.iter().filter(|j| j.goggles).collect();
        if all.is_empty() {
            g.text("No Jabba of yours wears goggles.", 12.0, LIST, g.sub(), 0.65);
            g.text("Craft Jabba Goggles and use them on him.", 12.0, LIST + 11.0, g.sub(), 0.65);
        }
        choices(g, &all, &mut self.first);
    }

    fn click(&mut self, c: &mut Cx, _button: i32) {
        if self.watching.is_some() {
            if inside(c.mouse, 0.0, 26.0, 60.0, 22.0) {
                self.stop(c.s);
            }
            return;
        }
        let all: Vec<&Jabba> = c.s.jabbas.iter().filter(|j| j.goggles).collect();
        self.watching = chosen(c.mouse, self.first, &all);
        if self.watching.is_some() {
            c.s.blind.clear();
            c.s.click();
        }
    }
}

// ---- Jabba Bag: what each Jabba wears, holds and carries, only to look at

const SLOT: f32 = 20.0;
const GEAR: usize = 6;
const GEAR_Y: f32 = 112.0;
const PACK_Y: f32 = 152.0;

#[derive(Default)]
pub struct JabbaBag {
    shown: Option<String>,
    first: i32,
    asked: u64,
}

fn slot(i: usize) -> [f32; 2] {
    if i < GEAR { [10.0 + i as f32 * SLOT, GEAR_Y] } else { [10.0 + ((i - GEAR) % 9) as f32 * SLOT, PACK_Y + ((i - GEAR) / 9) as f32 * SLOT] }
}

impl App for JabbaBag {
    fn close(&mut self, _s: &mut State) {
        self.shown = None;
    }

    fn back(&mut self, _c: &mut Cx) -> bool {
        self.shown.take().is_some()
    }

    fn scroll(&mut self, _c: &mut Cx, by: f32) {
        self.first -= by.signum() as i32;
    }

    fn draw(&mut self, g: &mut Canvas, c: &mut Cx) {
        let Some(id) = &self.shown else {
            header(g, "Jabba Bag", None);
            if c.s.jabbas.is_empty() {
                no_jabba(g, LIST);
            }
            let all: Vec<&Jabba> = c.s.jabbas.iter().collect();
            return choices(g, &all, &mut self.first);
        };
        let now = clock::millis();
        if now - self.asked > 500 {
            self.asked = now;
            c.s.out.push(Order::Bag { jabba: id.clone() });
        }
        g.text("‹ Back", 8.0, 32.0, BLUE, 0.95);
        if let Some(j) = c.s.jabbas.iter().find(|j| j.id == *id) {
            g.text(&ellipsize(&j.name, W - 24.0, 1.2), 12.0, 50.0, g.ink(), 1.2);
            g.text(&format!("{} at {}, {}, {}", j.doing, j.x.0, j.y.0, j.z.0), 12.0, 68.0, g.sub(), 0.65);
        }
        let bag = match c.s.bag.as_ref().filter(|b| b.jabba == *id) {
            Some(b) if b.problem.is_empty() => b,
            b => return g.text(b.map_or("Loading...", |b| &b.problem), 12.0, 84.0, g.sub(), 0.75),
        };
        g.text(&format!("Health {:.0} / {:.0}", bag.health, bag.most), 12.0, 80.0, g.ink(), 0.75);
        g.text("Armor, weapon and tool", 12.0, GEAR_Y - 11.0, g.sub(), 0.65);
        g.text("Pack", 12.0, PACK_Y - 11.0, g.sub(), 0.65);
        for (i, stack) in bag.items.iter().enumerate() {
            let [x, y] = slot(i);
            g.round(x, y, SLOT - 2.0, SLOT - 2.0, 4.0, g.card());
            if let Some(stack) = stack.as_ref().filter(|_| inside(c.mouse, x, y, SLOT, SLOT)) {
                let name = c.host.hover_name(stack);
                g.text(&ellipsize(&format!("{} {name}", stack.count()), W - 24.0, 0.8), 12.0, PACK_Y + 3.0 * SLOT + 8.0, g.ink(), 0.8);
            }
        }
    }

    fn over(&mut self, g: &mut dyn DrawContext, s: &State, place: &dyn Fn(f32, f32) -> [f32; 2], scale: f32) {
        let Some(bag) = s.bag.as_ref().filter(|b| Some(&b.jabba) == self.shown.as_ref()) else { return };
        for (i, stack) in bag.items.iter().enumerate() {
            let Some(stack) = stack else { continue };
            let [x, y] = slot(i);
            g.item_stack(stack, place(x + 1.0, y + 1.0), 16.0 * scale);
            if stack.count() > 1 {
                let count = stack.count().to_string();
                let [right, bottom] = place(x + 18.0, y + 18.0);
                g.text_scaled(&count, [right - g.text_width(&count) * scale, bottom - 8.0 * scale], WHITE, true, scale);
            }
        }
    }

    fn click(&mut self, c: &mut Cx, _button: i32) {
        if self.shown.is_some() {
            if inside(c.mouse, 0.0, 26.0, 60.0, 22.0) {
                self.shown = None;
            }
            return;
        }
        let all: Vec<&Jabba> = c.s.jabbas.iter().collect();
        self.shown = chosen(c.mouse, self.first, &all);
        if self.shown.is_some() {
            self.asked = 0;
            c.s.click();
        }
    }
}

// ---- Roadside: the way to the nearest gas station and garage that have been built

pub struct Roadside;

/// The compass direction, by east and south.
fn compass([dx, dz]: [f64; 2]) -> &'static str {
    let names = ["East", "South-East", "South", "South-West", "West", "North-West", "North", "North-East"];
    names[((dz.atan2(dx) / std::f64::consts::FRAC_PI_4).round() as i32).rem_euclid(8) as usize]
}

impl App for Roadside {
    fn draw(&mut self, g: &mut Canvas, c: &mut Cx) {
        let mut y = header(g, "Roadside", None);
        const HIGH: f32 = 92.0;
        for (title, what, col, at) in [("JOLLY GAS STATION", "Free fuel, snacks and coal", 0xFF3FAE49, &c.s.gas), ("MECHANIC", "Free repairs, about 20 s", 0xFFF2C230, &c.s.garage)] {
            g.round(10.0, y, W - 20.0, HIGH, 12.0, g.card());
            g.round(10.0, y, 6.0, HIGH, 3.0, col);
            g.text(title, 24.0, y + 8.0, g.sub(), 0.62);
            g.text(what, 24.0, y + 19.0, g.sub(), 0.55);
            let found = at.as_ref().and_then(|Spot { x, z }| Some((x.0, z.0, way(c.host, x.0 as f64 + 0.5, z.0 as f64 + 0.5)?)));
            if let Some((x, z, (far, a, by))) = found {
                let far = if far < 1000.0 { format!("{far:.0} m") } else { format!("{:.1} km", far / 1000.0) };
                g.text(&far, 24.0, y + 34.0, g.ink(), 1.6);
                g.text(&format!("{} · {x}, {z}", compass(by)), 24.0, y + 64.0, g.sub(), 0.6);
                let (cx, cy) = (W - 44.0, y + HIGH / 2.0);
                g.circle(cx, cy, 22.0, if g.dark { 0xFF2C2C2E } else { 0xFFF2F2F7 });
                let (sx, sy) = (a.sin(), -a.cos());
                let tip = [cx + sx * 13.0, cy + sy * 13.0];
                g.line(cx - sx * 13.0, cy - sy * 13.0, tip[0], tip[1], 3.0, col);
                for side in [7.0, -7.0] {
                    g.line(tip[0], tip[1], cx + sx * 5.0 - sy * side, cy + sy * 5.0 + sx * side, 3.0, col);
                }
            } else {
                g.text(if dim(c.host) == "overworld" { "None found yet" } else { "Only in the Overworld" }, 24.0, y + 42.0, g.ink(), 0.95);
            }
            y += HIGH + 8.0;
        }
        g.text("Only places that have been found in new land", 14.0, y + 2.0, g.sub(), 0.55);
        g.text("count. Explore to find more!", 14.0, y + 11.0, g.sub(), 0.55);
    }
}

// ---- Camera

#[derive(Default)]
pub struct Camera {
    flash: u64,
    last: Option<String>,
}

const FINDER: [f32; 4] = [0.0, 60.0, W, H - 164.0];

impl App for Camera {
    fn light(&self, _dark: bool) -> bool {
        true
    }

    fn open(&mut self, c: &mut Cx, _with: Option<String>) {
        self.last = photos::list(c.host).into_iter().next();
    }

    fn draw(&mut self, g: &mut Canvas, c: &mut Cx) {
        g.fill(0.0, 0.0, W, H, BLACK);
        let [x, y, w, h] = FINDER;
        // shortcut: what is behind the phone shows, not the whole view made small; see Jabba Cam
        g.clear(rounded(x, y, w, h, 0.0), tiny_skia::FillRule::Winding);
        for i in [1.0, 2.0] {
            g.fill(w * i / 3.0, y, w * i / 3.0 + 0.7, y + h, 0x40FFFFFF);
            g.fill(0.0, y + h * i / 3.0, w, y + h * i / 3.0 + 0.7, 0x40FFFFFF);
        }
        let bottom = y + h + 8.0;
        g.centered("PHOTO", W / 2.0, bottom, YELLOW, 0.72);
        g.centered("VIDEO", W / 2.0 - 50.0, bottom, 0xFFB0B0B5, 0.72);
        g.centered("PORTRAIT", W / 2.0 + 54.0, bottom, 0xFFB0B0B5, 0.72);
        g.circle(W / 2.0, H - 46.0, 25.0, WHITE);
        g.circle(W / 2.0, H - 46.0, 22.5, BLACK);
        g.circle(W / 2.0, H - 46.0, 20.5, if inside(c.mouse, W / 2.0 - 24.0, H - 70.0, 48.0, 48.0) { 0xFFDDDDDD } else { WHITE });
        g.round(26.0, H - 62.0, 32.0, 32.0, 7.0, 0xFF2C2C2E);
        match self.last.as_ref().and_then(|name| photos::load(c.host, name, 256)) {
            Some(img) => g.picture(&img, 26.0, H - 62.0, 32.0, 32.0, 6.0),
            None => glyph(g, "photos", 26.0, H - 62.0, 32.0),
        }
        let since = clock::millis().saturating_sub(self.flash);
        if since < 300 {
            g.fill(x, y, w, y + h, alpha(WHITE, 1.0 - since as f32 / 300.0));
        }
        if since < 2000 && !photos::shooting() {
            self.last = photos::list(c.host).into_iter().next();
        }
    }

    fn click(&mut self, c: &mut Cx, _button: i32) {
        if inside(c.mouse, W / 2.0 - 24.0, H - 70.0, 48.0, 48.0) {
            let ([left, top, k], [x, y, w, h]) = (c.place, FINDER);
            photos::shoot([left + x * k, top + y * k, w * k, h * k].map(|v| v.max(0.0) as u32));
            self.flash = clock::millis();
            c.s.play("minecraft:ui.cartography_table.take_result", 2.0, 0.8);
        } else if inside(c.mouse, 26.0, H - 62.0, 32.0, 32.0) {
            c.go = Some(("Photos", None));
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn after(keys: &[&'static str]) -> String {
        let mut c = Calculator::default();
        keys.iter().for_each(|k| c.press(k));
        c.display
    }

    #[test]
    fn the_calculator_counts() {
        assert_eq!(after(&[".", "1", "+", ".", "2", "="]), "0.3");
        assert_eq!(after(&["2", "+", "3", "×", "4", "="]), "20");
        assert_eq!(after(&["7", "+/-", "-", "1", "="]), "-8");
        assert_eq!(after(&["5", "÷", "0", "="]), "Error");
        assert_eq!(after(&["5", "÷", "0", "=", "4"]), "4");
        assert_eq!(after(&["5", "0", "%"]), "0.5");
        assert_eq!(after(&["1", "÷", "3", "="]), "0.3333333333");
        assert_eq!(after(&["5", "+", "×", "2", "="]), "10");
    }

    #[test]
    fn north_is_minus_z() {
        assert_eq!([compass([0.0, -5.0]), compass([5.0, 0.1]), compass([-4.0, 4.0])], ["North", "East", "South-West"]);
    }
}
