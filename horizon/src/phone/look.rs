//! The phone's icons, its wallpapers and its text fields (Ui, Wallpapers and TextField of the Fabric version).
use super::canvas::*;
use crate::clock;
use mod_api::ClientHost;
use std::f32::consts::PI;
use std::sync::Arc;
use tiny_skia::{FillRule, PathBuilder, Pixmap, Transform};

pub fn inside(m: [f32; 2], x: f32, y: f32, w: f32, h: f32) -> bool {
    m[0] >= x && m[1] >= y && m[0] < x + w && m[1] < y + h
}

/// A text of one line that can be typed into.
pub struct Field {
    pub text: String,
    hint: &'static str,
    max: usize,
    pub focused: bool,
    /// Where typing goes, in bytes.
    pub cursor: usize,
}

/// What may be typed or pasted.
pub fn allowed(c: char) -> bool {
    !c.is_control() && c != '§'
}

impl Field {
    pub fn new(hint: &'static str, max: usize) -> Field {
        Field { text: String::new(), hint, max, focused: false, cursor: 0 }
    }

    pub fn set(&mut self, text: &str) {
        self.text = text.chars().take(self.max).collect();
        self.cursor = self.text.len();
    }

    pub fn draw(&self, g: &mut Canvas, x: f32, y: f32, w: f32, h: f32, bg: u32, fg: u32) {
        const S: f32 = 0.9;
        g.round(x, y, w, h, h / 2.0, bg);
        let top = y + (h - 8.0) / 2.0 + 1.0;
        g.clip(x + 6.0, y, x + w - 6.0, y + h);
        if self.text.is_empty() && !self.focused {
            g.text(self.hint, x + 7.0, top, GRAY, S);
        } else {
            let before = width(&self.text[..self.cursor], S);
            // the start shows while nobody types, and the place of typing otherwise
            let gone = if self.focused { (before - (w - 16.0)).max(0.0) } else { 0.0 };
            g.text(&self.text, x + 7.0 - gone, top, fg, S);
            if self.focused && clock::millis() / 500 % 2 == 0 {
                let at = x + 7.0 - gone + before;
                g.fill(at, y + 3.0, at + 1.0, y + h - 3.0, BLUE);
            }
        }
        g.unclip();
    }

    pub fn typed(&mut self, text: &str) {
        let room = self.max.saturating_sub(self.text.chars().count());
        let new: String = text.chars().filter(|&c| allowed(c)).take(room).collect();
        self.text.insert_str(self.cursor, &new);
        self.cursor += new.len();
    }

    fn before(&self) -> usize {
        self.text[..self.cursor].char_indices().next_back().map_or(0, |c| c.0)
    }

    /// True if the key was for the field. Enter and Escape are its owner's.
    pub fn key(&mut self, host: &dyn ClientHost, key: &str, modifiers: u32) -> bool {
        if !self.focused {
            return false;
        }
        let control = modifiers & (2 | 8) != 0;
        match key.strip_prefix("key.keyboard.").unwrap_or(key) {
            "v" if control => self.typed(&host.clipboard_text().unwrap_or_default()),
            "c" if control => _ = host.set_clipboard_text(&self.text),
            "a" if control => self.cursor = self.text.len(),
            "backspace" => {
                let from = if control { self.text[..self.before()].rfind(' ').map_or(0, |i| i + 1) } else { self.before() };
                self.text.replace_range(from..self.cursor, "");
                self.cursor = from;
            }
            "delete" => {
                if let Some(c) = self.text[self.cursor..].chars().next() {
                    self.text.replace_range(self.cursor..self.cursor + c.len_utf8(), "");
                }
            }
            "left" => self.cursor = self.before(),
            "right" => self.cursor += self.text[self.cursor..].chars().next().map_or(0, char::len_utf8),
            "home" => self.cursor = 0,
            "end" => self.cursor = self.text.len(),
            "enter" | "keypad.enter" | "escape" => return false,
            _ => {}
        }
        true
    }
}

pub fn enter(key: &str) -> bool {
    matches!(key, "key.keyboard.enter" | "key.keyboard.keypad.enter")
}

pub fn toggle(g: &mut Canvas, x: f32, y: f32, on: bool) {
    let off = if g.dark { 0xFF39393D } else { 0xFFE9E9EA };
    g.round(x, y, 22.0, 13.0, 6.5, if on { GREEN } else { off });
    let at = if on { x + 15.5 } else { x + 6.5 };
    g.circle(at, y + 6.5, 5.4, 0x30000000);
    g.circle(at, y + 6.3, 5.2, WHITE);
}

/// A round picture with the first letter of a name. Everyone has the empty name.
pub fn avatar(g: &mut Canvas, name: &str, x: f32, y: f32, r: f32) {
    const COLORS: [u32; 8] = [RED, ORANGE, GREEN, TEAL, BLUE, INDIGO, PURPLE, PINK];
    g.circle(x, y, r, if name.is_empty() { 0xFF34C759 } else { COLORS[hash(name).rem_euclid(8) as usize] });
    let first = name.chars().next().unwrap_or('★').to_uppercase().to_string();
    g.centered(&first, x + 0.5, y - r * 0.45, WHITE, r / 7.0);
}

/// Thin symbols of a toolbar.
pub fn symbol(g: &mut Canvas, kind: &str, x: f32, y: f32, s: f32, c: u32) {
    let (h, wide) = (s / 2.0, s * 0.12);
    match kind {
        "back" | "forward" => {
            let d = if kind == "back" { h } else { -h };
            g.stroke(poly(&[[x + d * 0.35, y - h * 0.8], [x - d * 0.4, y], [x + d * 0.35, y + h * 0.8]], false), wide, c);
        }
        "home" => {
            g.stroke(poly(&[[x - h * 0.9, y - h * 0.05], [x, y - h * 0.85], [x + h * 0.9, y - h * 0.05]], false), wide, c);
            g.stroke(poly(&[[x - h * 0.62, y - h * 0.3], [x - h * 0.62, y + h * 0.8], [x + h * 0.62, y + h * 0.8], [x + h * 0.62, y - h * 0.3]], false), wide, c);
        }
        "star" => {
            let points: Vec<_> = (0..10).map(|i| (i as f32 * PI / 5.0 - PI / 2.0, if i % 2 == 0 { h * 0.95 } else { h * 0.42 })).map(|(a, r)| [x + a.cos() * r, y + a.sin() * r]).collect();
            g.stroke(poly(&points, true), wide, c);
        }
        "up" => {
            g.line(x, y + h * 0.7, x, y - h * 0.7, wide, c);
            g.stroke(poly(&[[x - h * 0.55, y - h * 0.15], [x, y - h * 0.7], [x + h * 0.55, y - h * 0.15]], false), wide, c);
        }
        _ => {
            let r = h * 0.75;
            g.arc(x, y, [r, r], 70.0, 290.0, wide, c);
            let (ax, ay) = (x + r * 70f32.to_radians().cos(), y - r * 70f32.to_radians().sin());
            g.stroke(poly(&[[ax - h * 0.45, ay - h * 0.3], [ax, ay], [ax - h * 0.35, ay + h * 0.4]], false), wide, c);
        }
    }
}

/// An app's icon. All but the clock, whose hands move, are drawn once and kept.
pub fn icon(g: &mut Canvas, kind: &'static str, c: u32, x: f32, y: f32, s: f32) {
    let k = g.t.sx;
    let key = Kept(kind, c, (s * k * 8.0).round() as u32, 0);
    let kept = g.kept.get(&key).filter(|_| kind != "clock").cloned();
    let img = kept.unwrap_or_else(|| {
        let mut own = Canvas::new("jollymod:icon");
        own.begin(s + 1.0 / k, s + 1.0 / k, k);
        whole_icon(&mut own, kind, c, s);
        // the corners of what was drawn over the edge
        let mut cut = PathBuilder::from_rect(tiny_skia::Rect::from_xywh(-1.0, -1.0, s + 4.0, s + 4.0).unwrap());
        if let Some(shape) = squircle(0.0, 0.0, s) {
            let mut both = PathBuilder::new();
            both.push_path(&cut);
            both.push_path(&shape);
            cut = both.finish().unwrap();
        }
        own.clear(Some(cut), FillRule::EvenOdd);
        let img = Arc::new(own.pix);
        if kind != "clock" {
            if g.kept.len() > 200 {
                g.kept.clear();
            }
            g.kept.insert(key, img.clone());
        }
        img
    });
    g.stamp(&img, x, y);
}

fn whole_icon(g: &mut Canvas, kind: &str, c: u32, s: f32) {
    let [top, bottom] = match kind {
        "photos" | "notes" => [WHITE, 0xFFF2F2F2],
        "clock" | "calculator" => [0xFF1C1C1E, BLACK],
        _ => [mix(c, WHITE, 0.28), mix(c, BLACK, 0.08)],
    };
    g.gradient(0.0, 0.0, s, s, top, bottom);
    glyph(g, kind, 0.0, 0.0, s);
}

/// The symbol in an icon, in a box of s by s.
pub fn glyph(g: &mut Canvas, kind: &str, x: f32, y: f32, s: f32) {
    let (c, m) = (x + s / 2.0, y + s / 2.0);
    // parts of the box
    let (px, py) = (|v: f32| x + s * v, |v: f32| y + s * v);
    match kind {
        "messages" => {
            g.oval(px(0.17), py(0.22), s * 0.66, s * 0.52, WHITE);
            let mut tail = PathBuilder::new();
            tail.move_to(px(0.27), py(0.62));
            tail.quad_to(px(0.26), py(0.76), px(0.17), py(0.8));
            tail.quad_to(px(0.36), py(0.79), px(0.43), py(0.7));
            tail.close();
            g.path(tail.finish(), WHITE);
        }
        "browser" => {
            g.circle(c, m, s * 0.38, WHITE);
            for i in 0..24 {
                let (sin, cos) = (i as f32 * PI / 12.0).sin_cos();
                let r = s * if i % 2 == 0 { 0.3 } else { 0.33 };
                g.line(c + cos * r, m + sin * r, c + cos * s * 0.36, m + sin * s * 0.36, s * 0.012, 0x55A0A0A8);
            }
            let n = [std::f32::consts::FRAC_1_SQRT_2, -std::f32::consts::FRAC_1_SQRT_2];
            let (len, half) = (s * 0.26, s * 0.05);
            for (way, col) in [(1.0, 0xFFFF3B30), (-1.0, 0xFFD9D9DE)] {
                g.path(poly(&[[c + n[0] * len * way, m + n[1] * len * way], [c - n[1] * half, m + n[0] * half], [c + n[1] * half, m - n[0] * half]], true), col);
            }
        }
        "settings" => {
            let gear: Vec<_> = (0..24).map(|i| (i as f32 * PI / 12.0, s * if i % 2 == 0 { 0.38 } else { 0.31 })).map(|(a, r)| [c + a.cos() * r, m + a.sin() * r]).collect();
            g.path(poly(&gear, true), 0xFF3A3A3C);
            g.circle(c, m, s * 0.25, 0xFF8E8E93);
            g.circle(c, m, s * 0.1, 0xFF3A3A3C);
        }
        "people" => {
            g.circle(c, py(0.4), s * 0.15, WHITE);
            g.oval(px(0.2), py(0.6), s * 0.6, s * 0.5, WHITE);
        }
        "teleport" => {
            g.stroke(oval(px(0.18), py(0.18), s * 0.64, s * 0.64), s * 0.05, 0xB0FFFFFF);
            g.stroke(oval(px(0.31), py(0.31), s * 0.38, s * 0.38), s * 0.05, WHITE);
            g.circle(c, m, s * 0.07, WHITE);
        }
        "camera" => {
            g.round(px(0.16), py(0.32), s * 0.68, s * 0.44, s * 0.08, 0xFF2C2C2E);
            g.round(px(0.38), py(0.25), s * 0.24, s * 0.12, s * 0.04, 0xFF2C2C2E);
            g.circle(c, py(0.54), s * 0.15, 0xFF8E8E93);
            g.circle(c, py(0.54), s * 0.1, 0xFF1C1C1E);
            g.circle(px(0.47), py(0.51), s * 0.03, 0x80FFFFFF);
        }
        "photos" => {
            const PETALS: [u32; 8] = [0xD0FF9F0A, 0xD0FFD60A, 0xD030D158, 0xD040C8E0, 0xD00A84FF, 0xD05E5CE6, 0xD0BF5AF2, 0xD0FF375F];
            for (i, col) in PETALS.into_iter().enumerate() {
                if let Some(p) = oval(px(0.41), py(0.14), s * 0.18, s * 0.3) {
                    g.draw(&p, &solid(col), None, FillRule::Winding, Transform::from_rotate_at(i as f32 * 45.0, c, m));
                }
            }
        }
        "weather" => {
            g.circle(px(0.4), py(0.4), s * 0.16, YELLOW);
            g.round(px(0.24), py(0.5), s * 0.56, s * 0.2, s * 0.1, WHITE);
            g.circle(px(0.44), py(0.52), s * 0.13, WHITE);
            g.circle(px(0.6), py(0.5), s * 0.1, WHITE);
        }
        "clock" => {
            const INK: u32 = 0xFF1C1C1E;
            g.circle(c, m, s * 0.4, WHITE);
            for i in 0..12 {
                let (sin, cos) = (i as f32 * PI / 6.0).sin_cos();
                g.line(c + cos * s * 0.32, m + sin * s * 0.32, c + cos * s * 0.37, m + sin * s * 0.37, s * 0.02, INK);
            }
            let now = clock::now();
            let (hour, minute) = ((now.hour % 12) as f32 + now.minute as f32 / 60.0, now.minute as f32);
            for (a, len, wide) in [(hour * PI / 6.0, 0.18, 0.045), (minute * PI / 30.0, 0.28, 0.035)] {
                g.line(c, m, c + a.sin() * s * len, m - a.cos() * s * len, s * wide, INK);
            }
            g.circle(c, m, s * 0.03, ORANGE);
        }
        "calculator" => {
            for (i, j) in (0..9).map(|n| (n % 3, n / 3)) {
                let col = if j > 0 { 0xFF505050 } else if i == 2 { ORANGE } else { 0xFFA5A5A5 };
                g.circle(px(0.27 + i as f32 * 0.23), py(0.27 + j as f32 * 0.23), s * 0.09, col);
            }
        }
        "notes" => {
            g.fill(x, y, x + s, py(0.26), 0xFFFFD60A);
            for i in 0..4 {
                let v = 0.42 + i as f32 * 0.13;
                g.fill(px(0.14), py(v), px(0.86), py(v + 0.015), 0xFFC7C7CC);
            }
        }
        "santa" => {
            let mut hat = PathBuilder::new();
            hat.move_to(px(0.22), py(0.64));
            hat.cubic_to(px(0.3), py(0.3), px(0.55), py(0.18), px(0.74), py(0.3));
            hat.line_to(px(0.68), py(0.42));
            hat.cubic_to(px(0.7), py(0.5), px(0.74), py(0.58), px(0.78), py(0.64));
            hat.close();
            g.path(hat.finish(), 0xFFC81E1E);
            g.round(px(0.18), py(0.6), s * 0.64, s * 0.14, s * 0.07, WHITE);
            g.circle(px(0.74), py(0.3), s * 0.08, WHITE);
        }
        "jabba" => {
            g.oval(px(0.12), py(0.5), s * 0.76, s * 0.36, 0xFF3F5E1F);
            g.oval(px(0.24), py(0.18), s * 0.52, s * 0.56, 0xFF3F5E1F);
            for eye in [0.38, 0.62] {
                g.circle(px(eye), py(0.37), s * 0.07, 0xFFFFC23C);
                g.circle(px(eye), py(0.37), s * 0.03, BLACK);
            }
            g.line(px(0.32), py(0.56), px(0.68), py(0.56), s * 0.04, 0xFFD9C48A);
        }
        "roadside" => {
            g.round(px(0.24), py(0.22), s * 0.34, s * 0.6, s * 0.05, WHITE);
            g.fill(px(0.3), py(0.3), px(0.52), py(0.44), 0xFF2E9E4F);
            g.fill(px(0.18), py(0.8), px(0.64), py(0.86), WHITE);
            g.stroke(poly(&[[0.58, 0.34], [0.72, 0.4], [0.72, 0.66], [0.64, 0.72]].map(|p: [f32; 2]| [px(p[0]), py(p[1])]), false), s * 0.05, WHITE);
        }
        "jabbabag" => {
            g.round(px(0.34), py(0.14), s * 0.32, s * 0.3, s * 0.1, 0xFF5A3A22);
            g.round(px(0.18), py(0.26), s * 0.64, s * 0.6, s * 0.14, 0xFF9A6A3C);
            g.round(px(0.18), py(0.26), s * 0.64, s * 0.26, s * 0.1, 0xFF7A4F2A);
            g.round(px(0.43), py(0.46), s * 0.14, s * 0.14, s * 0.03, 0xFFFFD35A);
        }
        "jabbacam" => {
            g.oval(px(0.16), py(0.16), s * 0.68, s * 0.72, 0xFF6B8E3A);
            g.line(px(0.1), py(0.44), px(0.9), py(0.44), s * 0.08, 0xFF5A3A22);
            for eye in [0.34, 0.66] {
                g.circle(px(eye), py(0.44), s * 0.16, 0xFFC9744F);
                g.circle(px(eye), py(0.44), s * 0.11, 0xFF6FD3F5);
            }
        }
        "maps" => {
            g.fill(x, y, x + s, y + s, 0xFFB8E3A6);
            g.fill(x, py(0.62), x + s, y + s, 0xFF8FD0F5);
            g.line(px(-0.1), py(0.85), px(1.1), py(0.2), s * 0.1, WHITE);
            g.line(px(0.3), py(-0.1), px(0.45), py(1.1), s * 0.07, 0xFFFFD60A);
            g.circle(px(0.64), py(0.38), s * 0.12, 0xFFFF3B30);
            g.circle(px(0.64), py(0.38), s * 0.045, WHITE);
        }
        _ => g.circle(c, m, s / 4.0, WHITE),
    }
}

// ---- wallpapers

pub const WALLPAPERS: [&str; 6] = ["Winter Night", "Candy Cane", "Aurora", "Pine Forest", "Cozy Fire", "Ocean Glow"];

/// The wallpaper in a box of w by h. What does not move is drawn once for each size.
pub fn wallpaper(g: &mut Canvas, which: usize, w: f32, h: f32, t: f32, falling: bool) {
    let which = which % WALLPAPERS.len();
    let size = [w * g.t.sx, h * g.t.sy].map(|v| v.round().max(1.0));
    let key = Kept("wallpaper", which as u32, size[0] as u32, size[1] as u32);
    let base = g.kept.get(&key).cloned().unwrap_or_else(|| {
        let mut own = Canvas::new("jollymod:wallpaper");
        own.begin(size[0], size[1], 1.0);
        own.t = Transform::from_scale(size[0] / w, size[1] / h);
        layer(&mut own, which, w, h, 0.0, true);
        let img: Arc<Pixmap> = Arc::new(own.pix);
        // sizes that were only passed through are of no more use
        if g.kept.keys().filter(|k| k.0 == "wallpaper").count() > 8 {
            g.kept.retain(|k, _| k.0 != "wallpaper");
        }
        g.kept.insert(key, img.clone());
        img
    });
    g.stamp(&base, 0.0, 0.0);
    layer(g, which, w, h, t, false);
    if falling {
        for i in 0..70 {
            let speed = 0.3 + (dice(i * 97) % 100) as f32 / 140.0;
            let y = (t * speed + (dice(i * 53) % h as i32) as f32) % (h + 10.0) - 5.0;
            let x = (dice(i * 29) % w as i32) as f32 + (t * 0.03 + i as f32).sin() * 6.0;
            g.circle(x, y, if i % 5 == 0 { 1.3 } else { 0.8 }, 0xD0FFFFFF);
        }
    }
}

fn dice(mut i: i32) -> i32 {
    i ^= i << 13;
    i ^= ((i as u32) >> 17) as i32;
    i ^= i << 5;
    i & 0x7FFF_FFFF
}

fn layer(g: &mut Canvas, which: usize, w: f32, h: f32, t: f32, base: bool) {
    match which {
        0 if base => {
            g.gradient(0.0, 0.0, w, h, 0xFF0B1030, 0xFF3A2A6B);
            g.glow(w - 46.0, 70.0, 40.0, 0x40F4F1D8);
            g.circle(w - 46.0, 70.0, 16.0, 0xFFF4F1D8);
            g.circle(w - 40.0, 66.0, 14.0, 0xFF1F1D4E);
            hill(g, w, h, h * 0.70, 14.0, 0.03, 0.0, 0xFFB8C7E8);
            hill(g, w, h, h * 0.80, 10.0, 0.05, 2.0, 0xFFE8F0FF);
            let (x, y) = (40.0, h * 0.765);
            g.fill(x, y - 14.0, x + 24.0, y, 0xFF5A3A28);
            g.path(poly(&[[x - 3.0, y - 13.0], [x + 12.0, y - 26.0], [x + 27.0, y - 13.0]], true), 0xFFF4F8FF);
            g.glow(x + 11.0, y - 6.5, 12.0, 0x60FFC85A);
            g.fill(x + 8.0, y - 9.0, x + 14.0, y - 4.0, 0xFFFFC85A);
        }
        0 => stars(g, w, h * 0.6, t, 70),
        1 if base => {
            g.fill(0.0, 0.0, w, h, 0xFFF8F4F0);
            let mut s = -h;
            while s < w + h {
                g.path(poly(&[[s, 0.0], [s + 16.0, 0.0], [s + 16.0 + h / 2.0, h], [s + h / 2.0, h]], true), 0xFFD3122F);
                s += 36.0;
            }
            g.gradient(0.0, 0.0, w, h, 0x10000000, 0x40000000);
        }
        2 if base => {
            g.gradient(0.0, 0.0, w, h, 0xFF04121C, 0xFF0B2A33);
            hill(g, w, h, h * 0.85, 6.0, 0.07, 0.0, 0xFFDCE9F2);
        }
        2 => {
            stars(g, w, h * 0.8, t, 40);
            for i in 0..w as i32 / 4 {
                let x = i as f32 * 4.0;
                let a = (x * 0.04 + t * 0.03).sin() * 30.0 + (x * 0.011 + t * 0.017).sin() * 40.0;
                let top = h * 0.25 + a;
                g.gradient(x, top, x + 4.0, top + 110.0, 0x9032FF9E, 0x0032FF9E);
                let top = h * 0.32 + a * 0.6 + 20.0;
                g.gradient(x, top, x + 4.0, top + 80.0, 0x60B05CFF, 0x00B05CFF);
            }
        }
        3 => {
            const TREES: [(f32, f32); 7] = [(20.0, 300.0), (70.0, 310.0), (120.0, 295.0), (165.0, 305.0), (45.0, 350.0), (100.0, 345.0), (150.0, 355.0)];
            const LAMPS: [u32; 4] = [0xFFFF4040, 0xFFFFD84A, 0xFF4AA8FF, 0xFF4AFF7A];
            if base {
                g.gradient(0.0, 0.0, w, h, 0xFF0E2238, 0xFF29506B);
            } else {
                stars(g, w, h * 0.4, t, 30);
            }
            for (i, (x, b)) in TREES.into_iter().enumerate() {
                let (size, b) = (if i < 4 { 26.0 } else { 34.0 }, b * h / 420.0);
                if !base {
                    for k in 0..6 {
                        let lx = x - size / 3.0 + (dice(i as i32 * 31 + k) % (size as i32 * 2 / 3)) as f32;
                        let ly = b - size * 2.0 + 10.0 + (dice(i as i32 * 17 + k) % size as i32) as f32;
                        if ((t / 10.0) as i32 + k + i as i32) % 3 != 0 {
                            let col = LAMPS[(k as usize + i) % 4];
                            g.glow(lx, ly, 3.5, alpha(col, 0.5));
                            g.circle(lx, ly, 1.1, col);
                        }
                    }
                    continue;
                }
                for l in 0..3 {
                    let (top, half) = (b - size * 2.0 + l as f32 * size / 2.0, size / 2.0 + l as f32 * size / 5.0);
                    g.path(poly(&[[x, top], [x + half, top + size], [x - half, top + size]], true), if i < 4 { 0xFF153A2A } else { 0xFF0F2A1E });
                }
                g.circle(x, b - size * 2.0 - 1.0, 2.2, 0xFFFFE066);
            }
            if base {
                hill(g, w, h, h * 0.88, 3.0, 0.05, 1.0, 0xFFE6EEF8);
            }
        }
        4 if base => {
            g.gradient(0.0, 0.0, w, h, 0xFF2A0E08, 0xFF7A2A10);
            g.glow(w / 2.0, h - 60.0, 90.0, 0x70FF8A30);
            g.glow(w / 2.0, h - 60.0, 45.0, 0x80FFB040);
        }
        4 => {
            for i in 0..30 {
                let speed = 0.5 + (dice(i * 3) % 100) as f32 / 100.0;
                let y = h - (t * speed * 2.0 + (dice(i * 5) % h as i32) as f32) % h;
                g.circle((dice(i * 11) % w as i32) as f32, y, 1.2, alpha(0xFFFFB040, y / h));
            }
        }
        5 if base => {
            g.gradient(0.0, 0.0, w, h, 0xFF0A3D91, 0xFF00172E);
            g.glow(w * 0.3, h * 0.3, 90.0, 0x704AA8FF);
            g.glow(w * 0.7, h * 0.6, 110.0, 0x608A5CFF);
        }
        _ => {}
    }
}

/// A band from a wavy line down.
#[allow(clippy::too_many_arguments)]
fn hill(g: &mut Canvas, w: f32, h: f32, y: f32, high: f32, often: f32, from: f32, c: u32) {
    let line = (0..=w as i32 / 4).map(|i| i as f32 * 4.0).map(|x| [x, y + (x * often + from).sin() * high]);
    let all: Vec<_> = std::iter::once([0.0, h]).chain(line).chain([[w, h]]).collect();
    g.path(poly(&all, true), c);
}

fn stars(g: &mut Canvas, w: f32, h: f32, t: f32, count: i32) {
    for i in 0..count {
        let (x, y) = (dice(i * 7 + 1) % w as i32, dice(i * 13 + 5) % h as i32);
        let bright = 0.5 + 0.5 * (t * 0.08 + i as f32).sin();
        g.circle(x as f32, y as f32, if i % 7 == 0 { 0.9 } else { 0.55 }, alpha(WHITE, 0.3 + bright * 0.7));
    }
}
