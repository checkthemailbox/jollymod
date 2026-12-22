//! /png2map: a picture from the computer becomes maps, sharp ones for players with the mod (feature/MapArt and MapArtClient
//! of the Fabric version). The upload is the same: "JMAP", columns, rows, whether to hang it on the wall, then for each tile
//! the 128 x 128 colours of the vanilla map, the length of a 512 x 512 PNG and the PNG.
use crate::clock::millis;
use crate::pick;
use crate::tpa::text;
use image::imageops::{self, FilterType};
use image::{ExtendedColorType, ImageEncoder, ImageReader, Rgba, RgbaImage};
use mod_api::{
    BlockFace, ClientHost, ClipBlock, ClipFluid, Command, Compound, HostBlockStates, Identifier, ItemKey, ItemStack, LevelRef, PayloadCodec, PayloadId, PermissionLevel, PlayerRef, Registrar,
    ServerHost, SoundSource, Tag, ToClient, ToServer, VarInt,
};
use std::collections::{HashMap, HashSet, VecDeque};
use std::io::Cursor;
use std::path::PathBuf;
use std::sync::{LazyLock, Mutex, OnceLock};

const MAGIC: &[u8; 4] = b"JMAP";
const HD: u32 = 512;
const SIDE: u32 = 128;
const COLOURS: usize = (SIDE * SIDE) as usize;
const MOST: u32 = 8;
const MAX_PNG: usize = 3 << 20;
/// The whole upload; 64 tiles of noise would be larger, and are refused.
const MAX_UPLOAD: usize = 64 << 20;
pub const PIECE: usize = 30_000;
/// So many pieces go out in a tick, or a big picture would hold up everything else.
const A_TICK: usize = 16;
const PATIENCE: u64 = 10_000;

/// A piece of an upload; the first one of a new number starts it.
#[derive(PayloadCodec)]
pub struct Part {
    pub upload: VarInt,
    pub size: VarInt,
    pub data: Vec<u8>,
}

#[derive(PayloadCodec)]
struct Ask {
    map: VarInt,
}

#[derive(PayloadCodec)]
pub struct Sharp {
    pub map: VarInt,
    pub size: VarInt,
    pub data: Vec<u8>,
}

static MAP: OnceLock<ItemKey> = OnceLock::new();
static PART: OnceLock<ToServer<Part>> = OnceLock::new();
static ASK: OnceLock<ToServer<Ask>> = OnceLock::new();
static SHARP: OnceLock<ToClient<Sharp>> = OnceLock::new();

pub fn register(r: &mut dyn Registrar) {
    let _ = MAP.set(r.item_key("minecraft:filled_map"));
    let mut payloads = r.payload_handlers();
    let mut view = payloads.registrar("1").optional();
    let part = view.play_to_server_typed::<Part>(PayloadId("jollymod:map_part".into()), |value, cx| {
        let who = cx.player().map_err(|e| format!("{e:?}"))?.uuid();
        desk(|d| d.part(who, value));
        Ok(())
    });
    let ask = view.play_to_server_typed::<Ask>(PayloadId("jollymod:map_ask".into()), |value, cx| {
        let who = cx.player().map_err(|e| format!("{e:?}"))?.uuid();
        // once each, so that nobody can keep the server busy with it
        desk(|d| if d.served.entry(who).or_default().insert(value.map.0) { d.asked.push((who, value.map.0)) });
        Ok(())
    });
    let sharp = view.play_to_client_typed::<Sharp>(PayloadId("jollymod:map_sharp".into()), |value, _| {
        PICTURES.lock().unwrap().came(value);
        Ok(())
    });
    let _ = (PART.set(part), ASK.set(ask), SHARP.set(sharp));
}

// ---- the server

#[derive(Default)]
struct Desk {
    /// Number, size and what has come of each player's upload.
    coming: HashMap<u128, (i32, usize, Vec<u8>)>,
    last: HashMap<u128, u64>,
    served: HashMap<u128, HashSet<i32>>,
    asked: Vec<(u128, i32)>,
    /// Whole ones, waiting for the tick of their player's level.
    done: Vec<(u128, Vec<u8>)>,
    refused: Vec<(u128, &'static str)>,
    out: HashMap<u128, VecDeque<Sharp>>,
}

static DESK: LazyLock<Mutex<Desk>> = LazyLock::new(Default::default);

fn desk<T>(with: impl FnOnce(&mut Desk) -> T) -> T {
    with(&mut DESK.lock().unwrap())
}

impl Desk {
    fn part(&mut self, who: u128, p: Part) {
        let size = p.size.0.max(0) as usize;
        if self.coming.get(&who).is_none_or(|c| c.0 != p.upload.0) {
            let now = millis();
            if self.last.get(&who).is_some_and(|l| now.saturating_sub(*l) < PATIENCE) {
                if self.refused.iter().all(|r| r.0 != who) {
                    self.refused.push((who, "Slow down! Wait a few seconds between uploads."));
                }
                return;
            }
            self.last.insert(who, now);
            self.coming.insert(who, (p.upload.0, size, Vec::new()));
        }
        let c = self.coming.get_mut(&who).unwrap();
        // one that went wrong stays, so that the rest of it is not taken for a new one
        if size != c.1 || size > MAX_UPLOAD || p.data.is_empty() || c.2.len() + p.data.len() > size {
            if c.1 != 0 {
                self.refused.push((who, "Upload got mixed up, try again."));
            }
            (c.1, c.2) = (0, Vec::new());
            return;
        }
        c.2.extend_from_slice(&p.data);
        if c.2.len() == size {
            let whole = std::mem::take(&mut c.2);
            c.1 = 0;
            self.done.push((who, whole));
        }
    }
}

pub fn left(player: u128) {
    desk(|d| {
        d.coming.remove(&player);
        d.served.remove(&player);
        d.out.remove(&player);
    });
}

pub fn stopped() {
    desk(|d| *d = Desk::default());
}

fn tell(host: &mut dyn ServerHost, player: PlayerRef, words: &str, colour: &str) {
    let _ = player.tell(host, text("[png2map] ", "gold").append(text(words, colour)));
}

fn folder(host: &dyn ServerHost) -> Option<PathBuf> {
    Some(host.world_dir()?.join("jollymod_hdmaps"))
}

pub fn tick(host: &mut dyn ServerHost) {
    let (asked, refused) = desk(|d| (std::mem::take(&mut d.asked), std::mem::take(&mut d.refused)));
    for (who, why) in refused {
        if let Some(p) = host.player(who) {
            tell(host, p, why, "red");
        }
    }
    for (who, map) in asked {
        let Some(png) = folder(host).and_then(|f| std::fs::read(f.join(format!("map_{map}.png"))).ok()) else { continue };
        let pieces = png.chunks(PIECE).map(|data| Sharp { map: VarInt(map), size: VarInt(png.len() as i32), data: data.to_vec() });
        desk(|d| d.out.entry(who).or_default().extend(pieces));
    }
    let now: Vec<(u128, Vec<Sharp>)> = desk(|d| {
        d.out.retain(|_, o| !o.is_empty());
        d.out.iter_mut().map(|(who, o)| (*who, o.drain(..o.len().min(A_TICK)).collect())).collect()
    });
    let Some(sharp) = SHARP.get() else { return };
    for (who, pieces) in now {
        let Some(p) = host.player(who) else { continue };
        for piece in pieces {
            let _ = sharp.send(host, p, &piece);
        }
    }
}

pub fn level_tick(host: &mut dyn ServerHost, level: LevelRef) {
    let ready: Vec<(u128, Vec<u8>)> = desk(|d| d.done.extract_if(.., |(who, _)| host.player(*who).is_none_or(|p| p.entity().level(host) == Some(level))).collect());
    for (who, blob) in ready {
        let Some(player) = host.player(who) else { continue };
        if make(host, level, player, &blob).is_none() {
            tell(host, player, "Could not read that image upload.", "red");
        }
    }
}

struct Upload<'a> {
    cols: usize,
    rows: usize,
    wall: bool,
    tiles: Vec<(&'a [u8], &'a [u8])>,
}

/// Nothing in it is trusted: sizes are checked, and each PNG must say it is one of 512 x 512.
fn read(mut blob: &[u8]) -> Option<Upload<'_>> {
    let mut take = |n: usize| blob.split_off(..n);
    if take(4)? != MAGIC {
        return None;
    }
    let (cols, rows) = (number(take(4)?), number(take(4)?));
    let wall = take(1)?[0] != 0;
    if !(1..=MOST).contains(&cols) || !(1..=MOST).contains(&rows) {
        return None;
    }
    let mut tiles = Vec::new();
    for _ in 0..cols * rows {
        let colours = take(COLOURS)?;
        let size = number(take(4)?) as usize;
        let png = take(Some(size).filter(|&s| s <= MAX_PNG)?)?;
        if png_size(png)? != (HD, HD) {
            return None;
        }
        tiles.push((colours, png));
    }
    Some(Upload { cols: cols as usize, rows: rows as usize, wall, tiles })
}

fn number(four: &[u8]) -> u32 {
    u32::from_be_bytes(four.try_into().unwrap())
}

fn png_size(png: &[u8]) -> Option<(u32, u32)> {
    ImageReader::with_format(Cursor::new(png), image::ImageFormat::Png).into_dimensions().ok()
}

fn make(host: &mut dyn ServerHost, level: LevelRef, player: PlayerRef, blob: &[u8]) -> Option<()> {
    let up = read(blob)?;
    let at = player.entity().position(host)?;
    let dir = folder(host)?;
    std::fs::create_dir_all(&dir).ok()?;
    let mut maps = Vec::new();
    for (colours, png) in &up.tiles {
        // the last base colour is 61
        let colours: Vec<u8> = colours.iter().map(|&c| if c >> 2 < 62 { c } else { 0 }).collect();
        let id = level.new_map(host, [at[0] as i32, at[2] as i32], 0, &colours)?;
        level.set_map_locked(host, id, true);
        std::fs::write(dir.join(format!("map_{id}.png")), png).ok()?;
        maps.push(id);
    }
    let placed = up.wall && hang(host, level, player, &maps, up.cols, up.rows).is_some();
    if !placed {
        let item = *MAP.get()?;
        for (i, &id) in maps.iter().enumerate() {
            let mut stack = ItemStack::new(item, 1)?;
            let words = |t: &str| Tag::String(t.into());
            let name: Compound = [("text".into(), words(&title(i, up.cols))), ("color".into(), words("aqua"))].into();
            stack.apply_components(&[("minecraft:map_id".into(), Tag::Int(id)), ("minecraft:custom_name".into(), Tag::Compound(name))].into()).ok()?;
            let _ = player.give_stack(host, stack);
        }
    }
    level.play_sound(host, "minecraft:ui.cartography_table.take_result", at, SoundSource::Players, 1.0, 1.0);
    let end = if placed { " and hung them on the wall!" } else if up.wall { ". No room on that wall, so they're in your inventory." } else { ". Check your inventory!" };
    tell(host, player, &format!("Made {} HD map{} ({}x{}){end}", maps.len(), if maps.len() == 1 { "" } else { "s" }, up.cols, up.rows), "green");
    Some(())
}

fn title(i: usize, cols: usize) -> String {
    format!("Picture {},{}", i % cols + 1, i / cols + 1)
}

/// Hangs the maps on the wall that the player looks at, the block they look at being the lowest left one.
fn hang(host: &mut dyn ServerHost, level: LevelRef, player: PlayerRef, maps: &[i32], cols: usize, rows: usize) -> Option<()> {
    let me = player.entity();
    let (eye, look) = (me.eye_position(host)?, me.view_vector(host)?);
    let hit = level.clip(host, eye, std::array::from_fn(|i| eye[i] + look[i] * 8.0), ClipBlock::Collider, ClipFluid::None).filter(|h| !h.miss)?;
    // which way it faces, and where right is for somebody in front of it
    let (facing, out, right) = match hit.face {
        BlockFace::North => (2, [0, -1], [-1, 0]),
        BlockFace::South => (3, [0, 1], [1, 0]),
        BlockFace::West => (4, [-1, 0], [0, 1]),
        BlockFace::East => (5, [1, 0], [0, -1]),
        _ => return None,
    };
    let mut places = Vec::new();
    let states = host.block_states();
    for r in 0..rows as i32 {
        for c in 0..cols as i32 {
            let wall = [hit.block[0] + right[0] * c, hit.block[1] + rows as i32 - 1 - r, hit.block[2] + right[1] * c];
            let at = [wall[0] + out[0], wall[1], wall[2] + out[1]];
            let firm = level.block_state(host, wall).is_some_and(|s| states.is_solid_render(s) == Some(true));
            let free = level.block_state(host, at).is_some_and(|s| states.replaceable(s) == Some(true));
            let used = level.entities_in(host, at.map(|v| v as f64 + 0.3), at.map(|v| v as f64 + 0.7))?.into_iter().any(|e| e.hanging_direction(host).is_some());
            if !firm || !free || used {
                return None;
            }
            places.push(at);
        }
    }
    for (i, [x, y, z]) in places.into_iter().enumerate() {
        // the one way a mod has to make an item frame
        let line = format!(
            "summon minecraft:glow_item_frame {x} {y} {z} {{Facing:{facing}b,Invisible:1b,Item:{{id:\"minecraft:filled_map\",count:1,components:{{\"minecraft:map_id\":{},\"minecraft:custom_name\":{{text:\"{}\",color:\"aqua\"}}}}}}}}",
            maps[i],
            title(i, cols)
        );
        me.run_command_silent(host, &line, PermissionLevel::Gamemasters);
    }
    Some(())
}

// ---- the client

#[derive(Default)]
struct Pictures {
    /// Maps in frames, without a sharp picture yet; none once it was asked for.
    wanted: HashSet<i32>,
    asked: HashSet<i32>,
    coming: HashMap<i32, Vec<u8>>,
    /// Decoded, for the next picture of the game.
    ready: Vec<(i32, RgbaImage)>,
    shown: HashMap<i32, String>,
    made: u32,
    /// What the converting thread has to say, and the upload.
    news: Vec<(String, &'static str)>,
    out: VecDeque<Part>,
}

static PICTURES: LazyLock<Mutex<Pictures>> = LazyLock::new(Default::default);

impl Pictures {
    fn came(&mut self, p: Sharp) {
        let (map, size) = (p.map.0, p.size.0.max(0) as usize);
        let file = self.coming.entry(map).or_default();
        if size > MAX_PNG || file.len() + p.data.len() > size {
            self.coming.remove(&map);
            return;
        }
        file.extend_from_slice(&p.data);
        if file.len() == size {
            let png = self.coming.remove(&map).unwrap();
            std::thread::spawn(move || {
                let good = png_size(&png) == Some((HD, HD));
                if let Some(image) = image::load_from_memory_with_format(&png, image::ImageFormat::Png).ok().filter(|_| good) {
                    PICTURES.lock().unwrap().ready.push((map, image.to_rgba8()));
                }
            });
        }
    }
}

/// The texture of a map in a frame, for src/mixins/sharp_maps.rs; the first time it is only asked for.
/// shortcut: maps in the hand stay as coarse as vanilla's: the game draws nothing but its own textures there.
pub fn sharp(map: i32) -> Option<String> {
    let mut all = PICTURES.lock().unwrap();
    if let Some(name) = all.shown.get(&map) {
        return Some(name.clone());
    }
    if !all.asked.contains(&map) {
        all.wanted.insert(map);
    }
    None
}

pub fn frame(host: &mut dyn ClientHost) {
    let mut all = PICTURES.lock().unwrap();
    for (map, image) in std::mem::take(&mut all.ready) {
        all.made += 1;
        let name = format!("jollymod:map/{}", all.made);
        if Identifier::parse(&name).is_ok_and(|id| host.create_dynamic_texture(&id, HD, HD, &image).is_ok()) {
            all.shown.insert(map, name);
        }
    }
}

pub fn client_tick(host: &mut dyn ClientHost) {
    let mut all = PICTURES.lock().unwrap();
    for (words, colour) in std::mem::take(&mut all.news) {
        let _ = host.chat_line(text("[png2map] ", "gold").append(text(&words, colour)));
    }
    if host.local_player().is_none() {
        return;
    }
    if let Some(ask) = ASK.get() {
        for map in std::mem::take(&mut all.wanted) {
            // only a locked map can be a picture; one that has not come yet is looked at again
            if let Some(data) = host.map_data(map) {
                all.asked.insert(map);
                if data.locked {
                    let _ = ask.send(host, &Ask { map: VarInt(map) });
                }
            }
        }
    }
    if let Some(part) = PART.get() {
        for _ in 0..A_TICK.min(all.out.len()) {
            let _ = part.send(host, &all.out.pop_front().unwrap());
        }
    }
}

pub fn client_left(host: &mut dyn ClientHost) {
    let mut all = PICTURES.lock().unwrap();
    for name in all.shown.values() {
        if let Ok(id) = Identifier::parse(name) {
            let _ = host.free_dynamic_texture(&id);
        }
    }
    *all = Pictures { made: all.made, ..Default::default() };
}

pub fn commands(all: &mut Vec<Command>) {
    all.extend(["png2map", "png2map wall", "png2map file <path:text>", "png2map <cols:int> <rows:int>", "png2map <cols:int> <rows:int> wall"].map(Command::new));
}

struct Wish {
    /// None to go by the shape of the picture.
    tiles: Option<(u32, u32)>,
    wall: bool,
    file: Option<String>,
}

fn parse(line: &str) -> Option<Result<Wish, &'static str>> {
    let rest = line.trim().strip_prefix("png2map").filter(|r| r.is_empty() || r.starts_with(' '))?.trim();
    let mut wish = Wish { tiles: None, wall: false, file: None };
    if let Some(path) = rest.strip_prefix("file ") {
        wish.file = Some(path.trim().into());
        return Some(Ok(wish));
    }
    let mut words: Vec<&str> = rest.split_whitespace().collect();
    if words.last() == Some(&"wall") {
        words.pop();
        wish.wall = true;
    }
    let side = |w: &str| w.parse::<u32>().ok().filter(|n| (1..=MOST).contains(n));
    match words[..] {
        [] => {}
        [cols, rows] => match (side(cols), side(rows)) {
            (Some(c), Some(r)) => wish.tiles = Some((c, r)),
            _ => return Some(Err("Columns and rows go from 1 to 8.")),
        },
        _ => return Some(Err("Use /png2map, /png2map wall, /png2map 3 2 wall or /png2map file PATH.")),
    }
    Some(Ok(wish))
}

/// True if it was this command.
pub fn run(host: &dyn ClientHost, line: &str) -> bool {
    let Some(wish) = parse(line) else { return false };
    let wish = match wish {
        Ok(wish) => wish,
        Err(why) => {
            say(why, "red");
            return true;
        }
    };
    let colours = palette(&host.map_palette());
    std::thread::spawn(move || match convert(&wish, &colours) {
        Ok(Some(blob)) => {
            say(&format!("Uploading {} KB...", blob.len() / 1024), "yellow");
            let upload = VarInt((millis() & 0x7FFF_FFFF) as i32);
            let parts = blob.chunks(PIECE).map(|data| Part { upload: VarInt(upload.0), size: VarInt(blob.len() as i32), data: data.to_vec() });
            PICTURES.lock().unwrap().out.extend(parts);
        }
        Ok(None) => say("No image picked.", "gray"),
        Err(why) => say(&why, "red"),
    });
    true
}

fn say(words: &str, colour: &'static str) {
    PICTURES.lock().unwrap().news.push((words.into(), colour));
}

fn convert(wish: &Wish, colours: &[Option<[f32; 3]>]) -> Result<Option<Vec<u8>>, String> {
    let file = match &wish.file {
        Some(file) => PathBuf::from(file),
        None => match pick::picture("Pick an image for your map")? {
            Some(file) => file,
            None => return Ok(None),
        },
    };
    let picture = ImageReader::open(&file)
        .and_then(|r| r.with_guessed_format())
        .map_err(|_| "Can't open that file.".to_string())?
        .decode()
        .map_err(|_| "That file isn't an image I can read (try PNG or JPG).".to_string())?
        .to_rgba8();
    let (cols, rows) = wish.tiles.unwrap_or_else(|| shape(picture.width(), picture.height()));
    let name = file.file_name().map(|n| n.to_string_lossy().into_owned()).unwrap_or_default();
    say(&format!("Converting {name} into {cols}x{rows} HD map{}...", if cols * rows > 1 { "s" } else { "" }), "yellow");
    let blob = pack(&picture, cols, rows, wish.wall, colours).ok_or("Something went wrong with that image.")?;
    if blob.len() > MAX_UPLOAD {
        return Err("That picture is too detailed for so many maps. Try fewer.".into());
    }
    Ok(Some(blob))
}

/// One or two maps along the longer side.
fn shape(w: u32, h: u32) -> (u32, u32) {
    let along = |a: u32, b: u32| (a as f64 / b as f64).min(2.0).round().max(1.0) as u32;
    if w >= h { (along(w, h), 1) } else { (1, along(h, w)) }
}

fn pack(picture: &RgbaImage, cols: u32, rows: u32, wall: bool, colours: &[Option<[f32; 3]>]) -> Option<Vec<u8>> {
    let (w, h) = (cols * HD, rows * HD);
    let scale = (w as f64 / picture.width() as f64).min(h as f64 / picture.height() as f64);
    let fit = |v: u32| ((v as f64 * scale).round() as u32).max(1);
    let small = imageops::resize(picture, fit(picture.width()), fit(picture.height()), FilterType::Triangle);
    // it keeps its shape, with nothing where it does not fill the maps
    let mut whole = RgbaImage::new(w, h);
    imageops::replace(&mut whole, &small, ((w - small.width().min(w)) / 2) as i64, ((h - small.height().min(h)) / 2) as i64);
    let mut out = MAGIC.to_vec();
    out.extend(cols.to_be_bytes());
    out.extend(rows.to_be_bytes());
    out.push(wall as u8);
    for r in 0..rows {
        for c in 0..cols {
            let tile = imageops::crop_imm(&whole, c * HD, r * HD, HD, HD).to_image();
            out.extend(dither(&imageops::resize(&tile, SIDE, SIDE, FilterType::Triangle), colours));
            let mut png = Vec::new();
            image::codecs::png::PngEncoder::new(&mut png).write_image(&tile, HD, HD, ExtendedColorType::Rgba8).ok()?;
            out.extend((png.len() as u32).to_be_bytes());
            out.extend(png);
        }
    }
    Some(out)
}

/// What each colour number of a map looks like: the game's base colours in four shades.
fn palette(base: &[u32]) -> Vec<Option<[f32; 3]>> {
    base.iter()
        .enumerate()
        .flat_map(|(i, &argb)| [180, 220, 255, 135].map(|shade| (i > 0 && argb >> 24 != 0).then(|| [16, 8, 0].map(|s| ((argb >> s & 255) * shade / 255) as f32))))
        .collect()
}

/// Floyd and Steinberg's dithering, to the colour that looks nearest ("redmean").
fn dither(tile: &RgbaImage, colours: &[Option<[f32; 3]>]) -> Vec<u8> {
    let n = SIDE as usize;
    let mut off = vec![[0f32; 3]; n * n];
    let mut out = vec![0; n * n];
    for i in 0..n * n {
        let (x, y) = (i % n, i / n);
        let &Rgba([r, g, b, a]) = tile.get_pixel(x as u32, y as u32);
        if a < 128 {
            continue;
        }
        let want: [f32; 3] = std::array::from_fn(|k| ([r, g, b][k] as f32 + off[i][k]).clamp(0.0, 255.0));
        let far = |p: &[f32; 3]| {
            let (mean, d) = ((want[0] + p[0]) / 2.0, [0, 1, 2].map(|k| (want[k] - p[k]).powi(2)));
            (2.0 + mean / 256.0) * d[0] + 4.0 * d[1] + (2.0 + (255.0 - mean) / 256.0) * d[2]
        };
        let Some((best, near)) = colours.iter().enumerate().filter_map(|(k, p)| Some((k, p.as_ref()?))).min_by(|a, b| far(a.1).total_cmp(&far(b.1))) else { continue };
        out[i] = best as u8;
        for (dx, dy, part) in [(1, 0, 7.0), (-1, 1, 3.0), (0, 1, 5.0), (1, 1, 1.0)] {
            let (x, y) = (x as i32 + dx, y + dy);
            if (0..n as i32).contains(&x) && y < n {
                for k in 0..3 {
                    off[y * n + x as usize][k] += (want[k] - near[k]) * part / 16.0;
                }
            }
        }
    }
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    fn colours() -> Vec<Option<[f32; 3]>> {
        palette(&[0, 0xFFFF_0000, 0xFFFF_FFFF, 0xFF00_00FF])
    }

    #[test]
    fn a_picture_survives_the_way() {
        let red = RgbaImage::from_pixel(300, 100, Rgba([255, 0, 0, 255]));
        assert_eq!(shape(300, 100), (2, 1));
        let blob = pack(&red, 2, 1, true, &colours()).unwrap();
        let up = read(&blob).unwrap();
        assert_eq!((up.cols, up.rows, up.wall, up.tiles.len()), (2, 1, true, 2));
        let tile = up.tiles[0].0;
        assert_eq!((tile[0], tile[64 * 128 + 100]), (0, 6)); // nothing above it; full red in the middle
        assert!(read(&blob[..blob.len() - 1]).is_none());
        let mut wrong = blob.clone();
        wrong[7] = 200;
        assert!(read(&wrong).is_none());
    }

    #[test]
    fn uploads_are_put_together() {
        let part = |upload, size, data: &[u8]| Part { upload: VarInt(upload), size: VarInt(size), data: data.to_vec() };
        let mut d = Desk::default();
        d.part(1, part(7, 5, b"abc"));
        d.part(1, part(7, 5, b"de"));
        assert_eq!(d.done, [(1, b"abcde".to_vec())]);
        d.part(1, part(8, 5, b"abc")); // too soon
        assert_eq!((d.done.len(), d.refused.len()), (1, 1));
        d.part(2, part(1, 2, b"abc")); // more than it said
        d.part(2, part(1, 2, b"ab"));
        assert_eq!((d.done.len(), d.refused.len()), (1, 2));
    }

    #[test]
    fn the_command() {
        let ok = |l: &str| parse(l).unwrap().ok().map(|w| (w.tiles, w.wall, w.file));
        assert_eq!(ok("png2map"), Some((None, false, None)));
        assert_eq!(ok("png2map 3 2 wall"), Some((Some((3, 2)), true, None)));
        assert_eq!(ok("png2map file /a b.png"), Some((None, false, Some("/a b.png".into()))));
        assert!(ok("png2map 9 1").is_none() && parse("png2mapx").is_none());
    }
}
