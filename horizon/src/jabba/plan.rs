//! A schematic for a Jabba to build (JabbaPlan of the Fabric version): Litematica's .litematic, Sponge's .schem (WorldEdit) or
//! the game's own structure .nbt. Only the blocks: what is in chests or written on signs, and entities, are left out, since
//! anybody could put anything in there.
use super::goods;
use mod_api::{BlockState, Compound, Host, HostBlockStates, StructureRotation, Tag};
use std::collections::{BTreeMap, HashMap};

pub const MAX_FILE: usize = 4 << 20;
const MAX_VOLUME: i64 = 4_000_000;
const TILE: i32 = 16;
const MAX_NBT: usize = 128 << 20;
/// Counts that mean several of an item in one block.
const COUNTS: [&str; 6] = ["candles", "pickles", "layers", "eggs", "flower_amount", "segment_amount"];

pub struct Plan {
    pub size: [i32; 3],
    palette: Vec<Option<BlockState>>,
    /// Which palette entry goes where; -1 is left as it is.
    cells: Vec<i32>,
    /// Cells from the top down and from the bottom up, one 16x16 tile after the other so that he need not run about.
    pub clearing: Vec<i32>,
    pub building: Vec<i32>,
    /// What he needs and how many, by name.
    pub items: BTreeMap<&'static str, u32>,
    /// Blocks he can't build: not to be had in survival, or unknown to this server.
    pub impossible: usize,
}

type Fail = String;

fn broken() -> Fail {
    "it is broken".into()
}

fn whole(tag: Option<&Tag>) -> Option<i64> {
    Some(match tag? {
        Tag::Byte(v) => *v as i64,
        Tag::Short(v) => *v as i64,
        Tag::Int(v) => *v as i64,
        Tag::Long(v) => *v,
        _ => return None,
    })
}

fn xyz(tag: Option<&Tag>) -> [i32; 3] {
    let get = |k| tag.and_then(|t| whole(t.get(k))).unwrap_or(0).clamp(-30_000_000, 30_000_000) as i32;
    [get("x"), get("y"), get("z")]
}

fn list(tag: Option<&Tag>) -> &[Tag] {
    match tag {
        Some(Tag::List(all)) => all,
        _ => &[],
    }
}

impl Plan {
    fn new(size: [i64; 3]) -> Result<Plan, Fail> {
        let [x, y, z] = size;
        if size.iter().any(|&s| !(1..=MAX_VOLUME).contains(&s)) || x * y * z > MAX_VOLUME {
            return Err(format!("it is empty or too big ({x} x {y} x {z})"));
        }
        Ok(Plan {
            size: size.map(|s| s as i32), palette: Vec::new(), cells: vec![-1; (x * y * z) as usize], clearing: Vec::new(), building: Vec::new(), items: BTreeMap::new(), impossible: 0,
        })
    }

    pub fn read(host: &dyn Host, file: &[u8]) -> Result<Plan, Fail> {
        let mut bytes = if file.starts_with(&[0x1f, 0x8b]) { gunzip(file, MAX_NBT).ok_or_else(broken)? } else { file.to_vec() };
        // a file names its first tag, what the network sends does not
        let name = bytes.get(1..3).map(|n| u16::from_be_bytes([n[0], n[1]]) as usize).ok_or_else(broken)?;
        if bytes[0] != 10 || bytes.len() < 3 + name {
            return Err("it is no .litematic, .schem or structure .nbt".into());
        }
        bytes.drain(1..3 + name);
        let (tag, _) = Tag::from_network_bytes(&bytes, Some(MAX_NBT as u64)).map_err(|_| broken())?;
        drop(bytes);
        let mut plan = if tag.get("Regions").is_some() {
            Plan::litematic(host, &tag)?
        } else if tag.get("blocks").is_some() && tag.get("size").is_some() {
            Plan::structure(host, &tag)?
        } else {
            Plan::sponge(host, tag.get("Schematic").unwrap_or(&tag))?
        };
        plan.prepare(host);
        Ok(plan)
    }

    fn litematic(host: &dyn Host, tag: &Tag) -> Result<Plan, Fail> {
        let Some(Tag::Compound(regions)) = tag.get("Regions") else { return Err(broken()) };
        let regions: Vec<(&Tag, [i32; 3], [i32; 3])> = regions
            .iter()
            .map(|(_, r)| {
                let (at, size) = (xyz(r.get("Position")), xyz(r.get("Size")));
                // a region may be given from any of its corners: its size is negative then
                (r, std::array::from_fn(|i| if size[i] < 0 { at[i] + size[i] + 1 } else { at[i] }), size.map(i32::abs))
            })
            .collect();
        if regions.is_empty() {
            return Err("it is empty".into());
        }
        let min: [i32; 3] = std::array::from_fn(|i| regions.iter().map(|r| r.1[i]).min().unwrap());
        let max: [i32; 3] = std::array::from_fn(|i| regions.iter().map(|r| r.1[i] + r.2[i]).max().unwrap());
        let mut plan = Plan::new(std::array::from_fn(|i| max[i] as i64 - min[i] as i64))?;
        for (region, at, [w, h, l]) in regions {
            let palette = plan.palette(host, list(region.get("BlockStatePalette")));
            let Some(Tag::LongArray(bits)) = region.get("BlockStates") else { return Err(broken()) };
            let width = (32 - (palette.len().max(1) as u32 - 1).leading_zeros()).max(2) as usize;
            let mask = (1u64 << width) - 1;
            for i in 0..w as i64 * h as i64 * l as i64 {
                let bit = i as usize * width; // entries run on from one long into the next
                let (word, shift) = (bit >> 6, bit & 63);
                let mut value = *bits.get(word).ok_or_else(broken)? as u64 >> shift;
                if shift + width > 64 {
                    value |= (*bits.get(word + 1).ok_or_else(broken)? as u64) << (64 - shift);
                }
                let id = *palette.get((value & mask) as usize).ok_or_else(broken)?;
                let (i, w, l) = (i as i32, w, l);
                plan.set([at[0] - min[0] + i % w, at[1] - min[1] + i / (w * l), at[2] - min[2] + i / w % l], id)?;
            }
        }
        Ok(plan)
    }

    fn structure(host: &dyn Host, tag: &Tag) -> Result<Plan, Fail> {
        let three = |t: Option<&Tag>| -> [i64; 3] { std::array::from_fn(|i| whole(list(t).get(i)).unwrap_or(0)) };
        let mut plan = Plan::new(three(tag.get("size")))?;
        let palette = plan.palette(host, list(tag.get("palette")));
        for block in list(tag.get("blocks")) {
            let id = *palette.get(whole(block.get("state")).unwrap_or(0) as usize).ok_or_else(broken)?;
            plan.set(three(block.get("pos")).map(|v| v as i32), id)?;
        }
        Ok(plan)
    }

    fn sponge(host: &dyn Host, tag: &Tag) -> Result<Plan, Fail> {
        let blocks = tag.get("Blocks").unwrap_or(tag); // version 3, or 2
        let Some(Tag::ByteArray(data)) = blocks.get("Data").or_else(|| blocks.get("BlockData")) else { return Err("it is no .litematic, .schem or structure .nbt".into()) };
        let side = |k| whole(tag.get(k)).unwrap_or(0) & 0xFFFF;
        let mut plan = Plan::new([side("Width"), side("Height"), side("Length")])?;
        let Some(Tag::Compound(names)) = blocks.get("Palette") else { return Err(broken()) };
        let mut palette = HashMap::new();
        for (name, id) in names.iter() {
            palette.insert(whole(Some(id)).unwrap_or(-1), plan.add(host, &state(&name.to_string_lossy())));
        }
        let mut data = data.iter();
        for cell in 0..plan.cells.len() {
            let (mut value, mut shift) = (0i64, 0);
            loop {
                let b = *data.next().ok_or_else(broken)? as i64;
                value |= (b & 127) << shift;
                shift += 7;
                if b & 128 == 0 || shift > 28 {
                    break;
                }
            }
            plan.cells[cell] = *palette.get(&value).ok_or_else(broken)?;
        }
        Ok(plan)
    }

    fn palette(&mut self, host: &dyn Host, all: &[Tag]) -> Vec<i32> {
        all.iter().map(|t| if let Tag::Compound(c) = t { self.add(host, c) } else { -1 }).collect()
    }

    /// Its place in the palette, or -1 for "leave this as it is".
    // shortcut: blocks renamed since the schematic was made count as unknown; use the game's data fixer once Horizon offers it
    fn add(&mut self, host: &dyn Host, tag: &Compound) -> i32 {
        let state = host.block_state_from_nbt(tag);
        let name = state.map(|s| s.block().id(host)).unwrap_or_default();
        if name == "minecraft:structure_void" {
            return -1;
        }
        let air = matches!(name.as_str(), "minecraft:air" | "minecraft:cave_air" | "minecraft:void_air");
        self.palette.push(state.filter(|_| air || goods::part(&name).is_some_and(|p| p.kind >= 0)));
        self.palette.len() as i32 - 1
    }

    fn set(&mut self, at: [i32; 3], id: i32) -> Result<(), Fail> {
        if (0..3).any(|i| at[i] < 0 || at[i] >= self.size[i]) {
            return Err(broken());
        }
        self.cells[((at[1] * self.size[2] + at[2]) * self.size[0] + at[0]) as usize] = id;
        Ok(())
    }

    fn prepare(&mut self, host: &dyn Host) {
        let mut counts = vec![0u32; self.palette.len()];
        for cell in &mut self.cells {
            if *cell < 0 {
                continue;
            }
            if self.palette[*cell as usize].is_none() {
                self.impossible += 1;
                *cell = -1;
            } else {
                counts[*cell as usize] += 1;
            }
        }
        let mut kind = vec![-1; self.palette.len()]; // whole blocks first, then what hangs on them, water and lava last
        for (i, state) in self.palette.iter().enumerate() {
            let Some(state) = state.filter(|_| counts[i] > 0) else { continue };
            let Some(part) = goods::part(&state.block().id(host)).filter(|p| p.kind >= 0) else { continue };
            kind[i] = part.kind;
            let mut each = 1;
            let mut other_half = false;
            let _ = state.visit_properties(&host.block_states(), |key, value| match key {
                "type" if value == "double" => each = 2,
                "half" if value == "upper" => other_half = true, // comes with the other half
                "part" if value == "head" => other_half = true,
                _ if COUNTS.contains(&key) => each = value.parse().unwrap_or(1).max(1),
                _ => {}
            });
            for item in part.items.iter().filter(|_| !other_half) {
                *self.items.entry(item).or_default() += each * counts[i];
            }
        }
        let [sx, sy, sz] = self.size;
        for pass in -1..3 {
            for tx in (0..sx).step_by(TILE as usize) {
                for tz in (0..sz).step_by(TILE as usize) {
                    for h in 0..sy {
                        for z in tz..(tz + TILE).min(sz) {
                            for x in tx..(tx + TILE).min(sx) {
                                let cell = ((if pass < 0 { sy - 1 - h } else { h }) * sz + z) * sx + x;
                                if pass < 0 {
                                    self.clearing.push(cell);
                                } else if self.cells[cell as usize] >= 0 && kind[self.cells[cell as usize] as usize] == pass {
                                    self.building.push(cell);
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    /// What belongs in a cell, turned a number of quarter turns; None to leave it alone.
    pub fn state(&self, host: &dyn Host, cell: i32, turn: i32) -> Option<BlockState> {
        let state = self.palette[usize::try_from(self.cells[cell as usize]).ok()?]?;
        let turn = [StructureRotation::None, StructureRotation::Clockwise90, StructureRotation::Clockwise180, StructureRotation::Counterclockwise90][turn as usize & 3];
        Some(host.block_states().rotated(state, [0; 3], turn).unwrap_or(state))
    }

    pub fn pos(&self, corner: [i32; 3], cell: i32, turn: i32) -> [i32; 3] {
        let [sx, _, sz] = self.size;
        let (x, y, z) = (cell % sx, cell / (sx * sz), cell / sx % sz);
        let [dx, dz] = [[x, z], [sz - 1 - z, x], [sx - 1 - x, sz - 1 - z], [z, sx - 1 - x]][turn as usize & 3];
        [corner[0] + dx, corner[1] + y, corner[2] + dz]
    }
}

/// "minecraft:oak_stairs[facing=east,half=top]" as the game saves it.
fn state(text: &str) -> Compound {
    let (name, rest) = text.split_once('[').unwrap_or((text, ""));
    let pairs = rest.trim_end_matches(']').split(',').filter_map(|p| p.split_once('='));
    let properties: Compound = pairs.map(|(k, v)| (k.into(), Tag::String(v.into()))).collect();
    [("Name".into(), Tag::String(name.into())), ("Properties".into(), Tag::Compound(properties))].into_iter().collect()
}

/// Unpacks a gzip file, or None if it is broken or bigger than `most`.
fn gunzip(file: &[u8], most: usize) -> Option<Vec<u8>> {
    let flags = *file.get(3)?;
    let mut at = 10;
    if flags & 4 != 0 {
        at += 2 + u16::from_le_bytes([*file.get(at)?, *file.get(at + 1)?]) as usize;
    }
    for text in [8, 16] {
        if flags & text != 0 {
            at += file.get(at..)?.iter().position(|&b| b == 0)? + 1;
        }
    }
    inflate(file.get(at + if flags & 2 != 0 { 2 } else { 0 }..)?, most)
}

struct Bits<'a> {
    data: &'a [u8],
    at: usize,
    held: u32,
    count: u32,
}

impl Bits<'_> {
    fn take(&mut self, n: u32) -> Option<u32> {
        while self.count < n {
            self.held |= (*self.data.get(self.at)? as u32) << self.count;
            self.at += 1;
            self.count += 8;
        }
        let v = self.held & ((1 << n) - 1);
        self.held >>= n;
        self.count -= n;
        Some(v)
    }
}

/// A Huffman code: how many codes there are of each length, and the symbols in order.
struct Code {
    counts: [u16; 16],
    symbols: Vec<u16>,
}

impl Code {
    fn new(lengths: &[u8]) -> Code {
        let mut counts = [0; 16];
        lengths.iter().for_each(|&l| counts[l as usize] += 1);
        counts[0] = 0;
        let mut symbols: Vec<u16> = (0..lengths.len() as u16).filter(|&s| lengths[s as usize] > 0).collect();
        symbols.sort_by_key(|&s| lengths[s as usize]);
        Code { counts, symbols }
    }

    fn read(&self, bits: &mut Bits<'_>) -> Option<u16> {
        let (mut code, mut first, mut index) = (0i32, 0i32, 0i32);
        for length in 1..16 {
            code |= bits.take(1)? as i32;
            let count = self.counts[length] as i32;
            if code - count < first {
                return self.symbols.get((index + code - first) as usize).copied();
            }
            index += count;
            first = (first + count) << 1;
            code <<= 1;
        }
        None
    }
}

fn inflate(data: &[u8], most: usize) -> Option<Vec<u8>> {
    const LENGTHS: [u16; 29] = [3, 4, 5, 6, 7, 8, 9, 10, 11, 13, 15, 17, 19, 23, 27, 31, 35, 43, 51, 59, 67, 83, 99, 115, 131, 163, 195, 227, 258];
    const FAR: [u16; 30] = [1, 2, 3, 4, 5, 7, 9, 13, 17, 25, 33, 49, 65, 97, 129, 193, 257, 385, 513, 769, 1025, 1537, 2049, 3073, 4097, 6145, 8193, 12289, 16385, 24577];
    const ORDER: [usize; 19] = [16, 17, 18, 0, 8, 7, 9, 6, 10, 5, 11, 4, 12, 3, 13, 2, 14, 1, 15];
    let mut bits = Bits { data, at: 0, held: 0, count: 0 };
    let mut out = Vec::new();
    loop {
        let last = bits.take(1)? == 1;
        let (codes, fars) = match bits.take(2)? {
            0 => {
                (bits.held, bits.count) = (0, 0);
                let size = u16::from_le_bytes([*data.get(bits.at)?, *data.get(bits.at + 1)?]) as usize;
                out.extend_from_slice(data.get(bits.at + 4..bits.at + 4 + size)?);
                bits.at += 4 + size;
                if last {
                    return Some(out);
                }
                continue;
            }
            1 => {
                let fixed: Vec<u8> = (0..288).map(|s| if s < 144 { 8 } else if s < 256 { 9 } else if s < 280 { 7 } else { 8 }).collect();
                (Code::new(&fixed), Code::new(&[5; 30]))
            }
            2 => {
                let (n, d, c) = (bits.take(5)? as usize + 257, bits.take(5)? as usize + 1, bits.take(4)? as usize + 4);
                let mut lengths = [0u8; 19];
                for &k in &ORDER[..c] {
                    lengths[k] = bits.take(3)? as u8;
                }
                let how = Code::new(&lengths);
                let mut lengths: Vec<u8> = Vec::with_capacity(n + d);
                while lengths.len() < n + d {
                    let (value, times) = match how.read(&mut bits)? {
                        16 => (*lengths.last()?, 3 + bits.take(2)?),
                        17 => (0, 3 + bits.take(3)?),
                        18 => (0, 11 + bits.take(7)?),
                        l => (l as u8, 1),
                    };
                    lengths.extend(std::iter::repeat_n(value, times as usize));
                }
                (Code::new(&lengths[..n]), Code::new(&lengths[n..n + d]))
            }
            _ => return None,
        };
        loop {
            let symbol = codes.read(&mut bits)? as usize;
            match symbol {
                0..256 => out.push(symbol as u8),
                256 => break,
                _ => {
                    let k = symbol - 257;
                    let extra = if (8..28).contains(&k) { (k as u32 - 4) / 4 } else { 0 };
                    let length = *LENGTHS.get(k)? as usize + bits.take(extra)? as usize;
                    let k = fars.read(&mut bits)? as usize;
                    let extra = if k < 4 { 0 } else { (k as u32 - 2) / 2 };
                    let far = *FAR.get(k)? as usize + bits.take(extra)? as usize;
                    let from = out.len().checked_sub(far)?;
                    for i in 0..length {
                        out.push(out[from + i]);
                    }
                }
            }
            if out.len() > most {
                return None;
            }
        }
        if last {
            return Some(out);
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn unpacks_gzip() {
        // python3: gzip.compress(b"jabba the hutt, " * 40 + bytes(range(256)))
        let text: Vec<u8> = b"jabba the hutt, ".repeat(40).into_iter().chain(0..=255).collect();
        assert_eq!(gunzip(include_bytes!("test.gz"), 1 << 20).as_deref(), Some(&text[..]));
        assert_eq!(gunzip(include_bytes!("test.gz"), 100), None);
        assert_eq!(gunzip(&include_bytes!("test.gz")[..60], 1 << 20), None);
    }
}
