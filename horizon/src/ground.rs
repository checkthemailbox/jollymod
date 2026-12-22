//! The ground that is drawn as one surface instead of cubes: the land of the dimensions, rounded, and the roads and the grass
//! beside them, sloped (SmoothModel and SlopeModel of the Fabric version). The blocks themselves have empty models.
use crate::worlds::DIMENSIONS;
use mod_api::{BlockAndTintGetter, BlockState, ClientHost, ColorResolver, BlockMetadata, HostBlockStates, LightLayer, SectionGeometry, SectionGeometryContext, SectionQuad};
use std::collections::HashMap;
use std::sync::OnceLock;

#[derive(Clone, Copy, PartialEq, Debug)]
enum Kind {
    Open,
    Solid,
    /// Rounded land: its picture, and the one for where it is steep, in `SPRITES`.
    Land(u16, u16),
    /// A slope: how many eighths high, the painted line on it, and whether it is grass.
    Slope(u8, Line, bool),
}

#[derive(Clone, Copy, PartialEq, Debug)]
enum Line {
    None,
    YellowX,
    YellowZ,
    WhiteX,
    WhiteZ,
}

// The game loads only pictures that a block's model names, so what these blocks do not break into is the game's own.
struct Blocks {
    kinds: HashMap<BlockState, Kind>,
    sprites: Vec<String>,
}

static BLOCKS: OnceLock<Blocks> = OnceLock::new();

/// Looks every block up once, before a world is open: the threads that draw the land cannot.
pub fn prepare(host: &dyn ClientHost) {
    BLOCKS.get_or_init(|| {
        let (all, mut kinds, mut sprites) = (host.block_states(), HashMap::new(), Vec::new());
        let mut sprite = |name: String| {
            sprites.push(format!("jollymod:block/{name}"));
            sprites.len() as u16 - 1
        };
        for key in host.block_keys() {
            let (Ok(id), Some(states)) = (all.name(key), all.states_of(key)) else { continue };
            let name = id.strip_prefix("jollymod:").unwrap_or("");
            let land = DIMENSIONS.iter().find_map(|d| Some((d, name.strip_prefix(d)?)));
            for state in states.iter() {
                let value = |property| state.property(&all, property).ok().flatten();
                let kind = match land {
                    Some((d, part @ ("_ground" | "_rock"))) => Kind::Land(sprite(format!("{d}{part}")), sprite(format!("{d}_rock"))),
                    Some((d, "_ore")) => {
                        let ore = sprite(format!("{d}_ore_{}", value("ore").unwrap_or("iron")));
                        Kind::Land(ore, ore)
                    }
                    _ if name == "asphalt" || name == "grass_slope" => {
                        let line = match value("line") {
                            Some("yellow_x") => Line::YellowX,
                            Some("yellow_z") => Line::YellowZ,
                            Some("white_x") => Line::WhiteX,
                            Some("white_z") => Line::WhiteZ,
                            _ => Line::None,
                        };
                        Kind::Slope(value("layers").and_then(|v| v.parse().ok()).unwrap_or(8), line, name == "grass_slope")
                    }
                    _ if all.is_solid_render(state) == Some(true) => Kind::Solid,
                    _ => continue,
                };
                kinds.insert(state, kind);
            }
        }
        Blocks { kinds, sprites }
    });
}

pub struct Ground;

impl SectionGeometry for Ground {
    fn add(&self, origin: [i32; 3], context: &mut dyn SectionGeometryContext) {
        let Some(blocks) = BLOCKS.get() else { return };
        let mut found = Vec::new();
        {
            let level = context.level();
            let mut last = None;
            for i in 0..4096 {
                let at = [i >> 8, i >> 4 & 15, i & 15];
                let state = level.block_state(add(origin, at));
                let kind = match last {
                    Some((same, kind)) if same == state => kind,
                    _ => blocks.kinds.get(&state).copied().unwrap_or(Kind::Open),
                };
                last = Some((state, kind));
                if matches!(kind, Kind::Land(..) | Kind::Slope(..)) {
                    found.push((at, kind));
                }
            }
        }
        if found.is_empty() {
            return;
        }
        let mut out = Vec::new();
        {
            let mut section = Section { blocks, level: context.level(), origin, kinds: vec![None; 20 * 20 * 20], corners: vec![None; 17 * 17 * 17] };
            for (at, kind) in found {
                match kind {
                    Kind::Land(flat, steep) => section.land(at, flat, steep, &mut out),
                    Kind::Slope(height, line, grass) => section.slope(at, height, line, grass, &mut out),
                    _ => {}
                }
            }
        }
        for (sprite, quad) in out {
            if !context.add(sprite, quad) {
                return;
            }
        }
    }
}

fn add(a: [i32; 3], b: [i32; 3]) -> [i32; 3] {
    std::array::from_fn(|i| a[i] + b[i])
}

/// A corner of the rounded land.
#[derive(Clone, Copy)]
struct Corner {
    at: [f32; 3],
    up: f32,
    shade: f32,
    /// Sky and block light.
    light: [f32; 2],
}

struct Section<'a, 'b> {
    blocks: &'b Blocks,
    level: &'a dyn BlockAndTintGetter,
    origin: [i32; 3],
    /// From two blocks before the section to two behind it.
    kinds: Vec<Option<Kind>>,
    corners: Vec<Option<Corner>>,
}

/// For each direction (down, up, north, south, west, east), the corners of that side (x, y, z as bits 4, 2, 1), anticlockwise from outside.
const SIDES: [[i32; 4]; 6] = [[1, 0, 4, 5], [2, 3, 7, 6], [6, 4, 0, 2], [3, 1, 5, 7], [2, 0, 1, 3], [7, 5, 4, 6]];
const STEPS: [[i32; 3]; 6] = [[0, -1, 0], [0, 1, 0], [0, 0, -1], [0, 0, 1], [-1, 0, 0], [1, 0, 0]];
/// How many blocks a picture is wide on the land.
const TILE: i32 = 4;
const ROUNDING: f32 = 2.0;
const FARTHEST: f32 = 0.48;
const ROUGH: f32 = 0.08;
const NEAR: [f32; 4] = [0.125, 0.375, 0.375, 0.125];
/// Ground that is steeper than this shows the rock under it.
const STEEP: f32 = 0.62;
const SUN: [f32; 3] = [0.36, 0.86, -0.36];

type Quads<'b> = Vec<(&'b str, SectionQuad)>;

impl<'b> Section<'_, 'b> {
    /// What is at a place in or up to two blocks beside the section.
    fn kind(&mut self, at: [i32; 3]) -> Kind {
        let i = ((at[0] + 2) * 400 + (at[1] + 2) * 20 + at[2] + 2) as usize;
        let (blocks, level, origin) = (self.blocks, self.level, self.origin);
        *self.kinds[i].get_or_insert_with(|| blocks.kinds.get(&level.block_state(add(origin, at))).copied().unwrap_or(Kind::Open))
    }

    /// Sky and block light.
    fn light(&self, at: [i32; 3]) -> [f32; 2] {
        let at = add(self.origin, at);
        [LightLayer::Sky, LightLayer::Block].map(|layer| self.level.brightness(layer, at) as f32)
    }

    /// Every corner moves towards the air or the land, depending on which there is more of in the 4 x 4 x 4 blocks around it.
    /// Neighbours agree about that, so no gaps open. Next to an ordinary block the corners stay where they are.
    fn corner(&mut self, c: [i32; 3]) -> Corner {
        let slot = (c[0] * 289 + c[1] * 17 + c[2]) as usize;
        if let Some(known) = self.corners[slot] {
            return known;
        }
        let (mut count, mut lit, mut light, mut fixed, mut n, mut land) = (0, 0.0, [0.0; 2], false, [0f32; 3], 0f32);
        for i in 0..64 {
            let d = [i >> 4, i >> 2 & 3, i & 3];
            let at = std::array::from_fn(|k| c[k] - 2 + d[k]);
            let touches = d.iter().all(|v| v % 3 != 0);
            match self.kind(at) {
                Kind::Open | Kind::Slope(..) => {
                    if touches {
                        let l = self.light(at);
                        light = [light[0] + l[0], light[1] + l[1]];
                        lit += 1.0;
                    }
                }
                kind => {
                    let weight = NEAR[d[0] as usize] * NEAR[d[1] as usize] * NEAR[d[2] as usize];
                    land += weight;
                    for k in 0..3 {
                        n[k] -= if d[k] < 2 { -weight } else { weight };
                    }
                    if touches {
                        count += 1;
                        fixed |= kind == Kind::Solid;
                    }
                }
            }
        }
        let length = (n[0] * n[0] + n[1] * n[1] + n[2] * n[2]).sqrt().max(1e-3);
        let n = n.map(|v| v / length);
        let world = add(self.origin, c);
        let mut at = c.map(|v| v as f32);
        if !fixed {
            let out = ((land - 0.5) * ROUNDING).clamp(-FARTHEST, FARTHEST);
            let hash = seed(world);
            for k in 0..3 {
                // the game takes nothing that sticks out of the section, so its border planes stay flat
                if c[k] % 16 != 0 {
                    at[k] += n[k] * out + ((hash >> (8 * k) & 255) as f32 / 255.0 - 0.5) * 2.0 * ROUGH;
                }
            }
        }
        let shade = (0.66 + 0.34 * (n[0] * SUN[0] + n[1] * SUN[1] + n[2] * SUN[2])) * (1.0 - (count - 4).max(0) as f32 * 0.12) * patchy(world);
        let known = Corner { at, up: n[1], shade, light: light.map(|v| if lit == 0.0 { 0.0 } else { v / lit }) };
        self.corners[slot] = Some(known);
        known
    }

    fn land(&mut self, at: [i32; 3], flat: u16, steep: u16, out: &mut Quads<'b>) {
        for (side, step) in STEPS.iter().enumerate() {
            if !matches!(self.kind(add(at, *step)), Kind::Open | Kind::Slope(..)) {
                continue;
            }
            let bits = SIDES[side].map(|c| [c >> 2 & 1, c >> 1 & 1, c & 1]);
            let corners = bits.map(|b| self.corner(add(at, b)));
            let up = corners.iter().map(|c| c.up).sum::<f32>() / 4.0;
            let sprite = &self.blocks.sprites[if up < STEEP { steep } else { flat } as usize];
            let tile = add(self.origin, at).map(|v| v & (TILE - 1));
            let uvs = bits.map(|b| {
                let [x, y, z] = [tile[0] + b[0], TILE - tile[1] - b[1], tile[2] + b[2]].map(|v| v as f32 / TILE as f32);
                [if step[0] != 0 { z } else { x }, if step[1] != 0 { z } else { y }]
            });
            // a quad has one colour and one light, so four small ones keep the shading soft
            for part in 0..4 {
                let (i, j) = ((part & 1) as f32 / 2.0, (part >> 1) as f32 / 2.0);
                let spots = [[i, j], [i, j + 0.5], [i + 0.5, j + 0.5], [i + 0.5, j]];
                let middle = [i + 0.25, j + 0.25];
                let grey = (blend(corners.map(|c| [c.shade]), middle)[0] * 255.0).clamp(0.0, 255.0) as u32;
                out.push((sprite, SectionQuad {
                    positions: spots.map(|s| blend(corners.map(|c| c.at), s).map(|v| v.clamp(0.0, 16.0))),
                    uvs: spots.map(|s| blend(uvs, s)),
                    color: 0xFF000000 | grey * 0x010101,
                    light: blend(corners.map(|c| c.light), middle).map(|v| v.round() as u8),
                    translucent: false,
                }));
            }
        }
    }

    /// How high the slope next to (or at) a block is, seen from that block's bottom, and how many blocks up it is.
    fn height(&mut self, at: [i32; 3], dx: i32, dz: i32) -> Option<(f32, i32)> {
        [1, 0, -1].into_iter().find_map(|dy| match self.kind(add(at, [dx, dy, dz])) {
            Kind::Slope(height, ..) => Some((dy as f32 + height as f32 / 8.0, dy)),
            _ => None,
        })
    }

    /// How far to the side the same line goes on in the next row (row: -1 or 1).
    fn shift(&mut self, at: [i32; 3], line: Line, along_x: bool, row: i32) -> Option<f32> {
        [0, -1, 1, -2, 2].into_iter().find(|&side| {
            let (dx, dz) = if along_x { (row, side) } else { (side, row) };
            [1, 0, -1].iter().any(|&dy| matches!(self.kind(add(at, [dx, dy, dz])), Kind::Slope(_, l, _) if l == line))
        }).map(|side| side as f32)
    }

    /// Every corner is as high as the up to four columns around it are on average, so steps of an eighth of a block become a
    /// slope. A painted line lies on top of it.
    fn slope(&mut self, at: [i32; 3], height: u8, line: Line, grass: bool, out: &mut Quads<'b>) {
        if matches!(self.kind(add(at, [0, 1, 0])), Kind::Slope(..)) {
            return; // the one on top shows
        }
        let mine = height as f32 / 8.0;
        let around: [Option<(f32, i32)>; 9] = std::array::from_fn(|i| if i == 4 { Some((mine, 0)) } else { self.height(at, i as i32 / 3 - 1, i as i32 % 3 - 1) });
        let lights: [[f32; 2]; 9] = std::array::from_fn(|i| self.light(add(at, [i as i32 / 3 - 1, 1, i as i32 % 3 - 1])));
        // the corners, by x * 2 + z
        let cells = |c: usize| [0, 1, 2, 3].map(|i| ((c >> 1) + (i >> 1)) * 3 + (c & 1) + (i & 1));
        let h: [f32; 4] = std::array::from_fn(|c| {
            let near: Vec<(f32, i32)> = cells(c).iter().filter_map(|&i| around[i]).filter(|(other, _)| (other - mine).abs() < 0.8).collect();
            // where columns of two sections meet, both sides keep to the plane between them
            if let Some(&(_, dy)) = near.iter().find(|(_, dy)| !(0..16).contains(&(at[1] + dy))) {
                return if dy > 0 { 1.0 } else { 0.0 };
            }
            near.iter().map(|n| n.0).sum::<f32>() / near.len() as f32
        });
        let light: [[f32; 2]; 4] = std::array::from_fn(|c| {
            let lit: Vec<[f32; 2]> = cells(c).iter().map(|&i| lights[i]).filter(|l| *l != [0.0; 2]).collect();
            [0, 1].map(|k| lit.iter().map(|l| l[k]).sum::<f32>() / lit.len().max(1) as f32)
        });
        let light = [0, 1].map(|k| (light.iter().map(|l| l[k]).sum::<f32>() / 4.0).round() as u8);
        let place = add(self.origin, at);
        let tint = if grass { self.level.block_tint(place, ColorResolver::Grass) } else { 0xFFFFFF };
        let (nx, nz) = ((h[0] + h[1] - h[2] - h[3]) / 2.0, (h[0] + h[2] - h[1] - h[3]) / 2.0);
        let length = (nx * nx + 1.0 + nz * nz).sqrt();
        let shade = (0.4 + 0.6 / length + nx / length * 0.25 - nz / length * 0.1).min(1.0);
        let top = |x: f32, z: f32| (h[0] * (1.0 - x) + h[2] * x) * (1.0 - z) + (h[1] * (1.0 - x) + h[3] * x) * z;
        let local = |x: f32, y: f32, z: f32| [at[0] as f32 + x, at[1] as f32 + y, at[2] as f32 + z].map(|v| v.clamp(0.0, 16.0));
        const SQUARE: [[f32; 2]; 4] = [[0.0, 0.0], [0.0, 1.0], [1.0, 1.0], [1.0, 0.0]];
        let (above, beside) = if grass { ("jollymod:block/grass_slope", "minecraft:block/dirt") } else { ("jollymod:block/asphalt", "jollymod:block/asphalt") };
        out.push((above, SectionQuad { positions: SQUARE.map(|[x, z]| local(x, top(x, z), z)), uvs: SQUARE, color: colour(tint, shade), light, translucent: false }));
        if line != Line::None {
            let along_x = matches!(line, Line::YellowX | Line::WhiteX);
            let paint = if matches!(line, Line::YellowX | Line::YellowZ) { 0xFFC828 } else { 0xFFFFFF };
            // it runs on into the painted blocks of the rows before and after, so it stays one line where the road goes at a slant
            let (before, after) = (self.shift(at, line, along_x, -1), self.shift(at, line, along_x, 1));
            let a = 0.5 + before.or(after.map(|v| -v)).unwrap_or(0.0) / 2.0;
            let b = 0.5 + after.or(before.map(|v| -v)).unwrap_or(0.0) / 2.0;
            let positions = SQUARE.map(|[x, z]| {
                let (along, aside) = if along_x { (x, z) } else { (z, x) };
                let across = a + (b - a) * along + (aside - 0.5) * 0.2;
                let (x, z) = if along_x { (x, across) } else { (across, z) };
                local(x, top(x, z) + 0.006, z)
            });
            out.push(("minecraft:block/white_concrete", SectionQuad { positions, uvs: [[0.5; 2]; 4], color: colour(paint, shade), light, translucent: false }));
        }
        // the sides that stand free: a direction, and its left and right corner seen from outside
        for (step, a, b) in [([0, 0, -1], 2, 0), ([0, 0, 1], 1, 3), ([-1, 0, 0], 0, 1), ([1, 0, 0], 3, 2)] {
            let next = add(at, step);
            if matches!(self.kind(next), Kind::Solid | Kind::Land(..)) {
                continue;
            }
            let ([ax, az], [bx, bz]) = ([a >> 1, a & 1].map(|v| v as f32), [b >> 1, b & 1].map(|v| v as f32));
            let low = h[a as usize].min(h[b as usize]).min(0.0);
            let [left, right] = [a, b].map(|c| (1.0 - h[c as usize]).clamp(0.0, 1.0));
            out.push((beside, SectionQuad {
                positions: [local(ax, h[a as usize], az), local(ax, low, az), local(bx, low, bz), local(bx, h[b as usize], bz)],
                uvs: [[0.0, left], [0.0, 1.0], [1.0, 1.0], [1.0, right]],
                color: colour(0xFFFFFF, if step[0] != 0 { 0.6 } else { 0.8 }),
                light: self.light(next).map(|v| v as u8),
                translucent: false,
            }));
        }
    }
}

/// The value at a spot of a square, from those at its corners (0,0), (0,1), (1,1), (1,0).
fn blend<const N: usize>(corners: [[f32; N]; 4], [x, z]: [f32; 2]) -> [f32; N] {
    std::array::from_fn(|k| (corners[0][k] * (1.0 - z) + corners[1][k] * z) * (1.0 - x) + (corners[3][k] * (1.0 - z) + corners[2][k] * z) * x)
}

fn colour(rgb: u32, shade: f32) -> u32 {
    [16, 8, 0].iter().fold(0xFF000000, |all, &shift| all | (((rgb >> shift & 255) as f32 * shade) as u32) << shift)
}

/// The game's own number for a place (Mth.getSeed).
fn seed([x, y, z]: [i32; 3]) -> i64 {
    let v = (x.wrapping_mul(3129871) as i64) ^ (z as i64).wrapping_mul(116129781) ^ y as i64;
    v.wrapping_mul(v).wrapping_mul(42317861).wrapping_add(v.wrapping_mul(11)) >> 16
}

/// Lighter and darker stretches some 30 blocks wide, so that the repeating texture does not show from afar.
fn patchy([x, y, z]: [i32; 3]) -> f32 {
    let (x, y, z) = (x as f32, y as f32, z as f32);
    0.88 + 0.08 * (x * 0.21 + 1.7 * (z * 0.13).sin()).sin() + 0.08 * (z * 0.17 + 1.9 * (x * 0.09 + y * 0.2).sin()).sin()
}

#[cfg(test)]
mod tests {
    use super::*;

    struct World(HashMap<[i32; 3], BlockState>, BlockState);
    impl BlockAndTintGetter for World {
        fn block_state(&self, pos: [i32; 3]) -> BlockState {
            *self.0.get(&pos).unwrap_or(&self.1)
        }
        fn fluid_state(&self, _: [i32; 3]) -> Option<mod_api::FluidState> {
            None
        }
        fn brightness(&self, _: LightLayer, _: [i32; 3]) -> i32 {
            15
        }
        fn raw_brightness(&self, _: [i32; 3], _: i32) -> i32 {
            15
        }
        fn can_see_sky(&self, _: [i32; 3]) -> bool {
            true
        }
        fn shade(&self, _: mod_api::Direction) -> f32 {
            1.0
        }
        fn block_tint(&self, _: [i32; 3], _: ColorResolver) -> u32 {
            0xFFFFFFFF
        }
        fn min_y(&self) -> i32 {
            0
        }
        fn height(&self) -> i32 {
            256
        }
    }

    /// Two sections next to each other must put the corners they share at the same places, or gaps open between them.
    #[test]
    fn sections_meet_without_gaps() {
        // no game gives out keys here, and nothing looks this one up
        let block = unsafe { std::mem::transmute::<u32, mod_api::BlockKey>(0) };
        let state = |n: u16| BlockState::from(mod_api::BlockStateRecord::new(block, n));
        let blocks = Blocks { kinds: HashMap::from([(state(1), Kind::Land(0, 0))]), sprites: vec!["a".into()] };
        // a bumpy hill across the border at x = 16
        let mut world = World(HashMap::new(), state(0));
        for x in 0..32 {
            for z in -2..18 {
                for y in 0..(6 + (x * 7 + z * 3) % 4) {
                    world.0.insert([x, y, z], state(1));
                }
            }
        }
        let mut section = |origin| Section { blocks: &blocks, level: &world, origin, kinds: vec![None; 8000], corners: vec![None; 4913] };
        let (mut left, mut right) = (section([0, 0, 0]), section([16, 0, 0]));
        for i in 0..289 {
            let (a, b) = (left.corner([16, i / 17, i % 17]).at, right.corner([0, i / 17, i % 17]).at);
            assert_eq!([a[0] - 16.0, a[1], a[2]], b);
        }
        let mut quads = Vec::new();
        left.land([5, 5, 5], 0, 0, &mut quads);
        assert!(quads.iter().all(|(_, q)| q.positions.iter().flatten().all(|v| (0.0..=16.0).contains(v)) && q.uvs.iter().flatten().all(|v| (0.0..=1.0).contains(v))));
    }
}
