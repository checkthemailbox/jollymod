//! A surface to draw smooth shapes and letters on, at the real pixels of the screen (Canvas and Ui of the Fabric version, which
//! use Java2D). Everything is in units of the phone or the TV, which the canvas scales.
use ab_glyph::{Font, FontRef, GlyphId, PxScale};
use mod_api::{ClientHost, Identifier};
use std::collections::HashMap;
use std::sync::{Arc, OnceLock};
use tiny_skia::*;

pub const BLUE: u32 = 0xFF0A84FF;
pub const GREEN: u32 = 0xFF30D158;
pub const RED: u32 = 0xFFFF453A;
pub const ORANGE: u32 = 0xFFFF9F0A;
pub const YELLOW: u32 = 0xFFFFD60A;
pub const PURPLE: u32 = 0xFFBF5AF2;
pub const PINK: u32 = 0xFFFF375F;
pub const TEAL: u32 = 0xFF40C8E0;
pub const GRAY: u32 = 0xFF8E8E93;
pub const INDIGO: u32 = 0xFF5E5CE6;
pub const WHITE: u32 = 0xFFFFFFFF;
pub const BLACK: u32 = 0xFF000000;

/// The letters of Noto Sans, and symbols it does not have (written by gen_content.py).
fn fonts() -> &'static [FontRef<'static>; 3] {
    static FONTS: OnceLock<[FontRef<'static>; 3]> = OnceLock::new();
    FONTS.get_or_init(|| {
        [&include_bytes!("../../assets/jollymod/code/fonts/regular.ttf")[..], include_bytes!("../../assets/jollymod/code/fonts/bold.ttf"), include_bytes!("../../assets/jollymod/code/fonts/symbols.ttf")].map(|f| FontRef::try_from_slice(f).unwrap())
    })
}

/// Which font has a letter; none for what cannot be drawn, like most emoji.
fn find(c: char, bold: bool) -> Option<(usize, GlyphId)> {
    [bold as usize, 2].into_iter().find_map(|f| Some((f, fonts()[f].glyph_id(c))).filter(|g| g.1.0 != 0))
}

/// Text of scale 1 is as high as the game's own. Big text is bold, like titles on a phone.
fn em(scale: f32) -> (f32, bool) {
    (9.4 * scale, scale >= 1.3)
}

fn advance(f: usize, id: GlyphId, em: f32) -> f32 {
    let font = &fonts()[f];
    font.h_advance_unscaled(id) / font.units_per_em().unwrap_or(1000.0) * em
}

pub fn width(text: &str, scale: f32) -> f32 {
    let (em, bold) = em(scale);
    text.chars().filter_map(|c| find(c, bold)).map(|(f, id)| advance(f, id, em)).sum()
}

pub fn ellipsize(text: &str, wide: f32, scale: f32) -> String {
    if width(text, scale) <= wide {
        return text.into();
    }
    let mut cut = text.to_string();
    while cut.chars().count() > 1 && width(&cut, scale) + width("…", scale) > wide {
        cut.pop();
    }
    cut + "…"
}

/// Lines no wider than so much; a word that is wider is broken.
pub fn wrap(text: &str, wide: f32, scale: f32) -> Vec<String> {
    let mut lines = Vec::new();
    let mut line = String::new();
    for word in text.split(' ') {
        let next = if line.is_empty() { word.to_string() } else { format!("{line} {word}") };
        if width(&next, scale) <= wide {
            line = next;
            continue;
        }
        if !line.is_empty() {
            lines.push(std::mem::take(&mut line));
        }
        for c in word.chars() {
            line.push(c);
            if width(&line, scale) > wide && line.chars().count() > 1 {
                line.pop();
                lines.push(std::mem::replace(&mut line, c.into()));
            }
        }
    }
    lines.push(line);
    lines
}

pub fn mix(a: u32, b: u32, t: f32) -> u32 {
    (0..4).map(|k| k * 8).map(|s| ((((a >> s & 255) as f32) * (1.0 - t) + ((b >> s & 255) as f32) * t) as u32) << s).sum()
}

pub fn alpha(c: u32, a: f32) -> u32 {
    (((c >> 24) as f32 * a) as u32) << 24 | c & 0xFF_FFFF
}

/// A colour that repeats for a name.
pub fn hash(text: &str) -> i32 {
    text.encode_utf16().fold(0i32, |h, c| h.wrapping_mul(31).wrapping_add(c as i32))
}

pub fn color(c: u32) -> Color {
    Color::from_rgba8((c >> 16) as u8, (c >> 8) as u8, c as u8, (c >> 24) as u8)
}

struct Letter {
    left: i32,
    top: i32,
    wide: i32,
    cover: Vec<u8>,
}

/// A small picture that is always drawn the same way, kept so that it is drawn only once.
#[derive(PartialEq, Eq, Hash, Clone)]
pub struct Kept(pub &'static str, pub u32, pub u32, pub u32);

pub struct Canvas {
    pub pix: Pixmap,
    pub t: Transform,
    saved: Vec<Transform>,
    /// Where drawing shows, in pixels: left, top, right, bottom.
    clip: [f32; 4],
    clips: Vec<[f32; 4]>,
    mask: Option<Mask>,
    letters: HashMap<(usize, u16, u32, u8), Letter>,
    pub kept: HashMap<Kept, Arc<Pixmap>>,
    pub dark: bool,
    texture: Identifier,
    /// The size of the texture on the graphics card, once there is one.
    uploaded: Option<[u32; 2]>,
}

impl Canvas {
    /// The name is that of the texture it is shown with.
    pub fn new(texture: &str) -> Canvas {
        Canvas {
            pix: Pixmap::new(1, 1).unwrap(),
            t: Transform::identity(),
            saved: Vec::new(),
            clip: [0.0, 0.0, 1.0, 1.0],
            clips: Vec::new(),
            mask: None,
            letters: HashMap::new(),
            kept: HashMap::new(),
            dark: true,
            texture: Identifier::parse(texture).unwrap(),
            uploaded: None,
        }
    }

    /// Starts a picture of so many units at so many pixels each. What was drawn before is still there.
    pub fn begin(&mut self, w: f32, h: f32, scale: f32) {
        let size = [w, h].map(|v| ((v * scale).round() as u32).clamp(1, 4096));
        if [self.pix.width(), self.pix.height()] != size {
            self.pix = Pixmap::new(size[0], size[1]).unwrap();
            self.mask = None;
            self.kept.clear();
        }
        self.t = Transform::from_scale(size[0] as f32 / w, size[1] as f32 / h);
        self.saved.clear();
        self.clips.clear();
        self.set_clip([0.0, 0.0, size[0] as f32, size[1] as f32]);
        if self.letters.len() > 4000 {
            self.letters.clear(); // sizes that were only passed through while something grew
        }
    }

    /// Sends the picture to the graphics card.
    pub fn upload(&mut self, host: &mut dyn ClientHost) {
        let size = [self.pix.width(), self.pix.height()];
        let done = if self.uploaded.is_none() {
            host.create_dynamic_texture(&self.texture, size[0], size[1], self.pix.data())
        } else {
            host.update_dynamic_texture(&self.texture, size[0], size[1], self.pix.data())
        };
        if done.is_ok() {
            self.uploaded = Some(size);
        } else {
            self.uploaded = None;
        }
    }

    /// Draws the uploaded picture in pixels of the game's interface.
    pub fn show(&self, g: &mut dyn mod_api::DrawContext, at: [f32; 4]) {
        if let Some([w, h]) = self.uploaded {
            g.sprite(&self.texture.to_string(), [0.0, 0.0, w as f32, h as f32], at, None);
        }
    }

    pub fn free(&mut self, host: &mut dyn ClientHost) {
        if self.uploaded.take().is_some() {
            let _ = host.free_dynamic_texture(&self.texture);
        }
    }

    // ---- where to draw

    pub fn push(&mut self) {
        self.saved.push(self.t);
    }

    pub fn pop(&mut self) {
        self.t = self.saved.pop().unwrap_or_default();
    }

    pub fn translate(&mut self, x: f32, y: f32) {
        self.t = self.t.pre_translate(x, y);
    }

    pub fn scale(&mut self, x: f32, y: f32) {
        self.t = self.t.pre_scale(x, y);
    }

    fn set_clip(&mut self, clip: [f32; 4]) {
        if self.clip != clip {
            self.clip = clip;
            self.mask = None;
        }
    }

    fn device(&self, x0: f32, y0: f32, x1: f32, y1: f32) -> [f32; 4] {
        let (t, a, b) = (self.t, (x0.min(x1), y0.min(y1)), (x0.max(x1), y0.max(y1)));
        [a.0 * t.sx + t.tx, a.1 * t.sy + t.ty, b.0 * t.sx + t.tx, b.1 * t.sy + t.ty]
    }

    /// Only what is drawn in this box shows, until `unclip`.
    pub fn clip(&mut self, x0: f32, y0: f32, x1: f32, y1: f32) {
        self.clips.push(self.clip);
        let ([a, b, c, d], n) = (self.clip, self.device(x0, y0, x1, y1).map(f32::round));
        self.set_clip([a.max(n[0]), b.max(n[1]), c.min(n[2]).max(a), d.min(n[3]).max(b)]);
    }

    pub fn unclip(&mut self) {
        if let Some(clip) = self.clips.pop() {
            self.set_clip(clip);
        }
    }

    // ---- shapes

    pub fn draw(&mut self, path: &Path, paint: &Paint, stroke: Option<&Stroke>, rule: FillRule, more: Transform) {
        let t = self.t.pre_concat(more);
        let grow = stroke.map_or(0.0, |s| s.width) * t.sx.abs().max(t.kx.abs()).max(1.0) + 1.0;
        let Some(b) = path.bounds().transform(t) else { return };
        let [x0, y0, x1, y1] = self.clip;
        if b.left() - grow >= x1 || b.right() + grow <= x0 || b.top() - grow >= y1 || b.bottom() + grow <= y0 {
            return;
        }
        let whole = [0.0, 0.0, self.pix.width() as f32, self.pix.height() as f32] == self.clip;
        let within = whole || b.left() - grow >= x0 && b.right() + grow <= x1 && b.top() - grow >= y0 && b.bottom() + grow <= y1;
        if !within && self.mask.is_none() {
            let mut mask = Mask::new(self.pix.width(), self.pix.height()).unwrap();
            if let Some(r) = Rect::from_ltrb(x0, y0, x1, y1).filter(|r| r.width() > 0.0 && r.height() > 0.0) {
                mask.fill_path(&PathBuilder::from_rect(r), FillRule::Winding, false, Transform::identity());
            }
            self.mask = Some(mask);
        }
        let mask = if within { None } else { self.mask.as_ref() };
        match stroke {
            Some(s) => self.pix.stroke_path(path, paint, s, t, mask),
            None => self.pix.fill_path(path, paint, rule, t, mask),
        }
    }

    pub fn path(&mut self, path: Option<Path>, c: u32) {
        if let Some(p) = path {
            self.draw(&p, &solid(c), None, FillRule::Winding, Transform::identity());
        }
    }

    pub fn stroke(&mut self, path: Option<Path>, wide: f32, c: u32) {
        if let Some(p) = path {
            let s = Stroke { width: wide, line_cap: LineCap::Round, line_join: LineJoin::Round, ..Stroke::default() };
            self.draw(&p, &solid(c), Some(&s), FillRule::Winding, Transform::identity());
        }
    }

    /// Corners, not a size.
    pub fn fill(&mut self, x0: f32, y0: f32, x1: f32, y1: f32, c: u32) {
        let ([a, b, r, d], n) = (self.clip, self.device(x0, y0, x1, y1));
        if let Some(rect) = Rect::from_ltrb(n[0].max(a), n[1].max(b), n[2].min(r), n[3].min(d)).filter(|r| r.width() > 0.0 && r.height() > 0.0) {
            self.pix.fill_rect(rect, &solid(c), Transform::identity(), None);
        }
    }

    pub fn gradient(&mut self, x0: f32, y0: f32, x1: f32, y1: f32, top: u32, bottom: u32) {
        let Some(rect) = Rect::from_ltrb(x0, y0, x1, y1) else { return };
        self.draw(&PathBuilder::from_rect(rect), &shaded([0.0, y0], [0.0, y1], &[(0.0, top), (1.0, bottom)]), None, FillRule::Winding, Transform::identity());
    }

    pub fn round(&mut self, x: f32, y: f32, w: f32, h: f32, r: f32, c: u32) {
        self.path(rounded(x, y, w, h, r), c);
    }

    pub fn circle(&mut self, x: f32, y: f32, r: f32, c: u32) {
        self.path(PathBuilder::from_circle(x, y, r), c);
    }

    pub fn oval(&mut self, x: f32, y: f32, w: f32, h: f32, c: u32) {
        self.path(oval(x, y, w, h), c);
    }

    pub fn glow(&mut self, x: f32, y: f32, r: f32, c: u32) {
        let stops = vec![GradientStop::new(0.0, color(c)), GradientStop::new(1.0, color(c & 0xFF_FFFF))];
        let at = Point::from_xy(x, y);
        let Some(shader) = RadialGradient::new(at, at, r, stops, SpreadMode::Pad, Transform::identity()) else { return };
        if let Some(p) = PathBuilder::from_circle(x, y, r) {
            self.draw(&p, &Paint { shader, ..Paint::default() }, None, FillRule::Winding, Transform::identity());
        }
    }

    pub fn line(&mut self, x0: f32, y0: f32, x1: f32, y1: f32, wide: f32, c: u32) {
        self.stroke(poly(&[[x0, y0], [x1, y1]], false), wide, c);
    }

    /// A part of a circle: from an angle on, counterclockwise from the right, in degrees.
    pub fn arc(&mut self, x: f32, y: f32, r: [f32; 2], from: f32, by: f32, wide: f32, c: u32) {
        let steps = (by.abs() / 10.0).ceil().max(1.0) as i32;
        let points: Vec<_> = (0..=steps).map(|i| (from + by * i as f32 / steps as f32).to_radians()).map(|a| [x + a.cos() * r[0], y - a.sin() * r[1]]).collect();
        self.stroke(poly(&points, false), wide, c);
    }

    /// Everything there is taken away inside this path: the game behind shows through.
    pub fn clear(&mut self, path: Option<Path>, rule: FillRule) {
        if let Some(p) = path {
            self.draw(&p, &Paint { blend_mode: BlendMode::Clear, ..Paint::default() }, None, rule, Transform::identity());
        }
    }

    // ---- pictures

    /// A picture in a box with round corners, or square ones. It fills the box, and what sticks out is cut off.
    pub fn picture(&mut self, img: &Pixmap, x: f32, y: f32, w: f32, h: f32, r: f32) {
        let k = (w / img.width() as f32).max(h / img.height() as f32);
        let place = Transform::from_row(k, 0.0, 0.0, k, x + (w - img.width() as f32 * k) / 2.0, y + (h - img.height() as f32 * k) / 2.0);
        let paint = Paint { shader: Pattern::new(img.as_ref(), SpreadMode::Pad, FilterQuality::Bilinear, 1.0, place), ..Paint::default() };
        if let Some(p) = rounded(x, y, w, h, r) {
            self.draw(&p, &paint, None, FillRule::Winding, Transform::identity());
        }
    }

    /// A picture made for the pixels of this canvas, with its corner near a point.
    pub fn stamp(&mut self, img: &Pixmap, x: f32, y: f32) {
        let [x, y, ..] = self.device(x, y, x, y).map(|v| v.round() as i32);
        if [x, y] == [0, 0] && [img.width(), img.height()] == [self.pix.width(), self.pix.height()] && self.clips.is_empty() {
            self.pix.data_mut().copy_from_slice(img.data());
        } else {
            let b = self.clip.map(|v| v as i32);
            blend(&mut self.pix, img, x, y, b);
        }
    }

    /// Pixels that hide what is under them, as they come from a browser: four bytes each.
    pub fn pixels(&mut self, rgba: &[u8], size: [usize; 2], x: f32, y: f32) {
        let [x, y, ..] = self.device(x, y, x, y).map(|v| v.round().max(0.0) as usize);
        let (wide, high) = (self.pix.width() as usize, self.pix.height() as usize);
        let across = size[0].min(wide.saturating_sub(x)) * 4;
        for (row, line) in rgba.chunks_exact(size[0].max(1) * 4).take(high.saturating_sub(y)).enumerate() {
            let at = ((y + row) * wide + x) * 4;
            self.pix.data_mut()[at..at + across].copy_from_slice(&line[..across]);
        }
    }

    // ---- text

    pub fn text(&mut self, text: &str, x: f32, y: f32, c: u32, scale: f32) {
        let (em, bold) = em(scale);
        let px = em * self.t.sx;
        let mut at = x * self.t.sx + self.t.tx;
        let base = ((y + 7.2 * scale) * self.t.sy + self.t.ty).round();
        let key = (px * 16.0).round() as u32;
        if key == 0 || c >> 24 == 0 {
            return;
        }
        let clip = self.clip.map(|v| v as i32);
        let wide = self.pix.width() as i32;
        let [a, r, g, b] = [c >> 24, c >> 16 & 255, c >> 8 & 255, c & 255];
        for (f, id) in text.chars().filter_map(|c| find(c, bold)) {
            // letters sit at quarters of a pixel, or their distances would look uneven
            let quarter = (at.rem_euclid(1.0) * 4.0) as u8;
            let letter = self.letters.entry((f, id.0, key, quarter)).or_insert_with(|| {
                let font = &fonts()[f];
                let high = key as f32 / 16.0 * font.height_unscaled() / font.units_per_em().unwrap_or(1000.0);
                let glyph = id.with_scale_and_position(PxScale::from(high), ab_glyph::point(quarter as f32 / 4.0, 0.0));
                let Some(outline) = font.outline_glyph(glyph) else { return Letter { left: 0, top: 0, wide: 0, cover: Vec::new() } };
                let b = outline.px_bounds();
                let wide = b.width() as usize;
                let mut cover = vec![0; wide * b.height() as usize];
                outline.draw(|x, y, v| cover[y as usize * wide + x as usize] = (v * 255.0).min(255.0) as u8);
                Letter { left: b.min.x as i32, top: b.min.y as i32, wide: wide as i32, cover }
            });
            let (left, top) = (at.floor() as i32 + letter.left, base as i32 + letter.top);
            at += advance(f, id, px);
            if letter.wide == 0 {
                continue;
            }
            let data = self.pix.data_mut();
            for (row, line) in letter.cover.chunks_exact(letter.wide as usize).enumerate() {
                let y = top + row as i32;
                if y < clip[1] || y >= clip[3] {
                    continue;
                }
                for (col, &cover) in line.iter().enumerate() {
                    let x = left + col as i32;
                    if cover == 0 || x < clip[0] || x >= clip[2] {
                        continue;
                    }
                    let k = cover as u32 * a / 255;
                    let p = &mut data[((y * wide + x) * 4) as usize..][..4];
                    for (p, v) in p.iter_mut().zip([r, g, b, 255]) {
                        *p = ((v * k + *p as u32 * (255 - k) + 127) / 255) as u8;
                    }
                }
            }
        }
    }

    pub fn centered(&mut self, text: &str, x: f32, y: f32, c: u32, scale: f32) {
        self.text(text, x - width(text, scale) / 2.0, y, c, scale);
    }

    /// With its end at this place.
    pub fn right(&mut self, text: &str, x: f32, y: f32, c: u32, scale: f32) {
        self.text(text, x - width(text, scale), y, c, scale);
    }

    // ---- the colours of the phone's own style

    fn shade(&self, dark: u32, light: u32) -> u32 {
        if self.dark { dark } else { light }
    }

    pub fn bg(&self) -> u32 {
        self.shade(BLACK, 0xFFF2F2F7)
    }

    pub fn card(&self) -> u32 {
        self.shade(0xFF1C1C1E, WHITE)
    }

    pub fn ink(&self) -> u32 {
        self.shade(WHITE, BLACK)
    }

    pub fn sub(&self) -> u32 {
        self.shade(0xFF98989F, 0xFF6C6C70)
    }

    pub fn sep(&self) -> u32 {
        self.shade(0xFF38383A, 0xFFD1D1D6)
    }
}

fn blend(to: &mut Pixmap, img: &Pixmap, x: i32, y: i32, clip: [i32; 4]) {
    let (wide, iw) = (to.width() as i32, img.width() as i32);
    let (from, till) = (clip[0].max(x), clip[2].min(x + iw));
    if from >= till {
        return;
    }
    for row in clip[1].max(y)..clip[3].min(y + img.height() as i32) {
        let a = &img.data()[(((row - y) * iw + from - x) * 4) as usize..][..((till - from) * 4) as usize];
        let b = &mut to.data_mut()[((row * wide + from) * 4) as usize..][..a.len()];
        for (b, a) in b.chunks_exact_mut(4).zip(a.chunks_exact(4)) {
            if a[3] == 255 {
                b.copy_from_slice(a);
            } else if a[3] > 0 {
                let rest = 255 - a[3] as u32;
                b.iter_mut().zip(a).for_each(|(b, &a)| *b = (a as u32 + (*b as u32 * rest + 127) / 255).min(255) as u8);
            }
        }
    }
}

pub fn solid(c: u32) -> Paint<'static> {
    Paint { shader: Shader::SolidColor(color(c)), ..Paint::default() }
}

pub fn shaded(from: [f32; 2], to: [f32; 2], stops: &[(f32, u32)]) -> Paint<'static> {
    let all = stops.iter().map(|&(at, c)| GradientStop::new(at, color(c))).collect();
    let shader = LinearGradient::new(Point::from_xy(from[0], from[1]), Point::from_xy(to[0], to[1]), all, SpreadMode::Pad, Transform::identity());
    Paint { shader: shader.unwrap_or(Shader::SolidColor(color(stops[0].1))), ..Paint::default() }
}

pub fn oval(x: f32, y: f32, w: f32, h: f32) -> Option<Path> {
    PathBuilder::from_oval(Rect::from_xywh(x, y, w, h)?)
}

pub fn poly(points: &[[f32; 2]], closed: bool) -> Option<Path> {
    let mut p = PathBuilder::new();
    p.move_to(points[0][0], points[0][1]);
    points[1..].iter().for_each(|q| p.line_to(q[0], q[1]));
    if closed {
        p.close();
    }
    p.finish()
}

/// Adds a box with round corners to a path.
pub fn push_rounded(p: &mut PathBuilder, x: f32, y: f32, w: f32, h: f32, r: f32) {
    let r = r.min(w / 2.0).min(h / 2.0).max(0.0);
    let k = r * 0.4477; // what is left of the radius beside the handle of a quarter circle
    let (e, f) = (x + w, y + h);
    p.move_to(x + r, y);
    p.line_to(e - r, y);
    p.cubic_to(e - k, y, e, y + k, e, y + r);
    p.line_to(e, f - r);
    p.cubic_to(e, f - k, e - k, f, e - r, f);
    p.line_to(x + r, f);
    p.cubic_to(x + k, f, x, f - k, x, f - r);
    p.line_to(x, y + r);
    p.cubic_to(x, y + k, x + k, y, x + r, y);
    p.close();
}

pub fn rounded(x: f32, y: f32, w: f32, h: f32, r: f32) -> Option<Path> {
    if w <= 0.0 || h <= 0.0 {
        return None;
    }
    if r <= 0.0 {
        return Rect::from_xywh(x, y, w, h).map(PathBuilder::from_rect);
    }
    let mut p = PathBuilder::new();
    push_rounded(&mut p, x, y, w, h, r);
    p.finish()
}

/// The shape of an app's icon.
pub fn squircle(x: f32, y: f32, s: f32) -> Option<Path> {
    let (k, c) = (s * 0.5, s * 0.06);
    let mut p = PathBuilder::new();
    p.move_to(x + k, y);
    p.cubic_to(x + s - c, y, x + s, y + c, x + s, y + k);
    p.cubic_to(x + s, y + s - c, x + s - c, y + s, x + k, y + s);
    p.cubic_to(x + c, y + s, x, y + s - c, x, y + k);
    p.cubic_to(x, y + c, x + c, y, x + k, y);
    p.close();
    p.finish()
}

/// Premultiplied colours back to plain ones, for a texture with soft edges.
pub fn plain(pix: &mut Pixmap) {
    for p in pix.data_mut().chunks_exact_mut(4) {
        let a = p[3] as u32;
        if a != 0 && a != 255 {
            p[..3].iter_mut().for_each(|v| *v = (*v as u32 * 255 / a).min(255) as u8);
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn draws_within_its_clip() {
        let mut g = Canvas::new("jollymod:test");
        g.begin(50.0, 40.0, 2.0);
        g.fill(0.0, 0.0, 50.0, 40.0, BLACK);
        g.clip(10.0, 10.0, 20.0, 20.0);
        g.circle(15.0, 15.0, 30.0, WHITE);
        g.text("Merry", 0.0, 0.0, RED, 3.0);
        g.unclip();
        let lit = |x, y| g.pix.pixel(x, y).unwrap().red() > 100;
        assert!(lit(21, 21) && lit(39, 39) && !lit(19, 21) && !lit(40, 39) && !lit(30, 41));
    }

    #[test]
    fn text_is_measured_and_wrapped() {
        assert!(width("Jolly", 1.0) > 15.0 && width("Jolly", 1.0) < 35.0);
        let lines = wrap("a cozy winter supercalifragilisticexpialidocious night", 60.0, 1.0);
        assert!(lines.len() > 3 && lines.iter().all(|l| width(l, 1.0) <= 60.0));
        assert_eq!(lines.concat().replace(' ', ""), "acozywintersupercalifragilisticexpialidociousnight");
        assert!(ellipsize("Santa is coming to town", 40.0, 1.0).ends_with('…'));
    }
}
