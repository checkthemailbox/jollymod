//! The cars of blender/build_cars.py (`meshes/car_NAME.bin` and `_far.bin`, "JCAR") and Krampus's mesh ("JMSK"), cut into
//! the parts that move. Each part is a model the game bakes once (gen_content.py lists them): its solid faces, those
//! that glow ("g") and its glass ("t"). Quads take no corner colours, so a face's colour is a texel of a palette
//! texture that holds every colour with 5 bits a channel.
use crate::{car, files};
use mod_api::{Identifier, ModelLoaderQuad, ModelRef, RenderAssets};
use std::collections::HashMap;
use std::sync::{OnceLock, RwLock};

pub const LOADER: &str = "jollymod:parts";

pub struct Car {
    /// Where each part turns, and the middle of what it holds, in blocks.
    pub pivots: Vec<[f32; 3]>,
    pub centres: Vec<[f32; 3]>,
    quads: Vec<Quad>,
}

impl Car {
    pub fn length(&self) -> f32 {
        let along = || self.quads.iter().flat_map(|q| q.corners).map(|c| c[2]);
        along().fold(f32::MIN, f32::max) - along().fold(f32::MAX, f32::min)
    }

    /// The panes: part, corners and colour. Those in a bent door are dented with it.
    pub fn glass(&self, lost: i32) -> impl Iterator<Item = (usize, [[f32; 3]; 4], [u32; 3])> {
        self.quads.iter().filter(|q| q.kind == "t").map(move |q| {
            let bent = q.part < car::PARTS && car::loose(lost, q.part) && !car::is_wheel(q.part);
            (q.part, if bent { self.dented(q) } else { q.corners }, q.colour)
        })
    }

    /// What mirrors: part, corners, which way it faces, and how much (0 to 1).
    pub fn glossy(&self) -> impl Iterator<Item = (usize, &[[f32; 3]; 4], [f32; 3], f32)> {
        self.quads.iter().filter(|q| q.kind.is_empty() && q.gloss > 0.5).map(|q| (q.part, &q.corners, q.normal, q.gloss))
    }

    /// Dents in a damaged part: each corner is pushed in, all of one place the same way, or it would tear.
    fn dented(&self, q: &Quad) -> [[f32; 3]; 4] {
        let axis = match q.part {
            car::HOOD | car::TRUNK => 1,
            car::FRONT | car::REAR => 2,
            _ => 0,
        };
        let inwards = if axis == 1 { 1.0 } else { self.centres[q.part][axis].signum() };
        q.corners.map(|mut c| {
            let (x, y, z) = (c[0] * 11.0, c[1] * 13.0, c[2] * 9.0);
            c[axis] -= inwards * 0.03 * (1.0 + (x + y).sin() * (z - y).cos());
            c
        })
    }

    /// The top of the roof, and how far along it is, in blocks.
    pub fn roof(&self) -> (f32, f32) {
        let body = self.quads.iter().filter(|q| q.part == car::PARTS).flat_map(|q| q.corners);
        let top = body.filter(|c| c[0].abs() < 0.3 && c[2].abs() < 0.8).max_by(|a, b| a[1].total_cmp(&b[1]));
        top.map_or((1.3, 0.0), |c| (c[1], c[2]))
    }
}

struct Quad {
    part: usize,
    /// "", "g" or "t".
    kind: &'static str,
    corners: [[f32; 3]; 4],
    colour: [u32; 3],
    normal: [f32; 3],
    /// How much of the sky it mirrors, 0 to 1.
    gloss: f32,
}

/// The colour with the clear coat's mirror of the sky in it, as seen straight on. What it mirrors at the edges and of the
/// sun changes with the view: see `render::shine`.
fn coated(colour: [u32; 3], up: f32, gloss: f32) -> [u32; 3] {
    let sky = (up * 2.5 + 0.4).clamp(0.0, 1.0);
    let seen = [70.0 + 130.0 * sky, 72.0 + 148.0 * sky, 76.0 + 172.0 * sky];
    std::array::from_fn(|k| crate::math::lerp(gloss * 0.08, colour[k] as f32, seen[k]) as u32)
}

fn read(b: &[u8]) -> Car {
    let int = |o: usize| i32::from_le_bytes(b[o..o + 4].try_into().unwrap()) as usize;
    let float = |o: usize| f32::from_le_bytes(b[o..o + 4].try_into().unwrap());
    assert_eq!(&b[..4], &0x5241434Au32.to_le_bytes(), "not a car mesh");
    let (parts, corners, quads) = (int(4), int(8), int(12));
    let pivots = (0..parts).map(|p| std::array::from_fn(|k| float(16 + (p * 3 + k) * 4) / 16.0)).collect();
    // per corner: 3 shorts, a normal, 4 colour bytes, gloss, glow, part
    let corner = |i: usize| 16 + parts * 12 + i * 16;
    let at = |i: usize| -> [f32; 3] {
        std::array::from_fn(|k| i16::from_le_bytes([b[corner(i) + k * 2], b[corner(i) + k * 2 + 1]]) as f32 / 8192.0)
    };
    let solid = int(corner(corners));
    let list = corner(corners) + 4;
    let quads: Vec<Quad> = (0..quads)
        .map(|q| {
            let c: [usize; 4] = std::array::from_fn(|k| int(list + (q * 4 + k) * 4));
            let glows = b[corner(c[0]) + 14] != 0;
            let whole = |o: usize| c.iter().map(|&i| b[corner(i) + o] as u32).sum::<u32>();
            let normal: [f32; 3] = std::array::from_fn(|k| c.iter().map(|&i| b[corner(i) + 6 + k] as i8 as f32).sum());
            let size = normal.iter().map(|n| n * n).sum::<f32>().sqrt().max(1.0);
            let (normal, gloss) = (normal.map(|n| n / size), if glows || q >= solid { 0.0 } else { whole(13) as f32 / 1020.0 });
            Quad {
                part: b[corner(c[0]) + 15] as usize,
                kind: if q >= solid { "t" } else if glows { "g" } else { "" },
                corners: c.map(at),
                colour: coated(std::array::from_fn(|k| whole(9 + k) / 4), normal[1], gloss),
                normal,
                gloss,
            }
        })
        .collect();
    let centres = (0..parts)
        .map(|p| {
            let mut span = [[f32::MAX; 3], [f32::MIN; 3]];
            for at in quads.iter().filter(|q| q.part == p).flat_map(|q| q.corners) {
                for k in 0..3 {
                    span[0][k] = span[0][k].min(at[k]);
                    span[1][k] = span[1][k].max(at[k]);
                }
            }
            if span[0][0] > span[1][0] { [0.0; 3] } else { std::array::from_fn(|k| (span[0][k] + span[1][k]) / 2.0) }
        })
        .collect();
    Car { pivots, centres, quads }
}

/// The mesh called `NAME` or `NAME_far`.
pub fn car(name: &str) -> Option<&'static Car> {
    static CARS: OnceLock<HashMap<&'static str, Car>> = OnceLock::new();
    CARS.get_or_init(|| files::CARS.iter().map(|(name, bytes)| (*name, read(bytes))).collect()).get(name)
}

/// Krampus's triangles by bone. One that hangs on two bones goes with both, which closes the joints.
fn krampus(bone: usize) -> Vec<([[f32; 3]; 4], [u32; 3])> {
    let b = files::KRAMPUS;
    let int = |o: usize| i32::from_le_bytes(b[o..o + 4].try_into().unwrap()) as usize;
    let float = |o: usize| f32::from_le_bytes(b[o..o + 4].try_into().unwrap());
    let start = 12 + int(4) * 16;
    let at = |v: usize| start + v * 32;
    let on = |v: usize| {
        let weight = u16::from_le_bytes([b[at(v) + 30], b[at(v) + 31]]) as f32 / 65535.0;
        b[at(v) + 28] as usize == bone && weight > 0.3 || b[at(v) + 29] as usize == bone && weight < 0.7
    };
    (0..int(start - 4) / 3)
        .map(|t| [t * 3, t * 3 + 1, t * 3 + 2, t * 3 + 2])
        .filter(|t| t.iter().any(|&v| on(v)))
        .map(|t| (t.map(|v| std::array::from_fn(|k| float(at(v) + k * 4))), std::array::from_fn(|k| t[..3].iter().map(|&v| b[at(v) + 14 - k] as u32).sum::<u32>() / 3)))
        .collect()
}

/// The heads of Krampus's bones, and which bone each hangs on.
pub fn krampus_bones() -> &'static [(i32, [f32; 3])] {
    static BONES: OnceLock<Vec<(i32, [f32; 3])>> = OnceLock::new();
    BONES.get_or_init(|| {
        let word = |o: usize| files::KRAMPUS[o..o + 4].try_into().unwrap();
        (0..15).map(|i| 8 + i * 16).map(|o| (i32::from_le_bytes(word(o)), std::array::from_fn(|k| f32::from_le_bytes(word(o + 4 + k * 4))))).collect()
    })
}

fn quad(corners: [[f32; 3]; 4], colour: [u32; 3], glass: bool) -> ModelLoaderQuad {
    let texel = colour[0] >> 3 | (colour[1] >> 3) << 5 | (colour[2] >> 3) << 10;
    let uv = [((texel & 255) as f32 + 0.5) / 256.0, ((texel >> 8) as f32 + 0.5) / 128.0];
    ModelLoaderQuad { positions: corners, uvs: [uv; 4], texture: "0".into(), cull: None, tint_index: if glass { 0 } else { -1 }, shade: true }
}

/// The quads of model `jollymod:parts/MESH/PART`.
pub fn bake(model: &str, quads: &mut Vec<ModelLoaderQuad>) {
    let Some((mesh, part)) = model.strip_prefix("jollymod:parts/").and_then(|p| p.split_once('/')) else { return };
    let (part, dented) = part.strip_suffix('d').map_or((part, false), |p| (p, true));
    let digits = part.trim_end_matches(['g', 't']);
    let Ok(number) = digits.parse::<usize>() else { return };
    if mesh == "krampus" {
        quads.extend(krampus(number).into_iter().map(|(corners, colour)| quad(corners, colour, false)));
    } else if let Some(car) = self::car(mesh) {
        let kind = &part[digits.len()..];
        quads.extend(car.quads.iter().filter(|q| q.part == number && q.kind == kind).map(|q| quad(if dented { car.dented(q) } else { q.corners }, q.colour, kind == "t")));
    }
}

fn handles() -> &'static RwLock<HashMap<&'static str, ModelRef>> {
    static HANDLES: OnceLock<RwLock<HashMap<&'static str, ModelRef>>> = OnceLock::new();
    HANDLES.get_or_init(Default::default)
}

/// Looks every part's baked model up again: after each load of the resources.
pub fn resolve(assets: &dyn RenderAssets) {
    let found = files::PARTS.iter().filter_map(|name| Some((*name, assets.model(&Identifier::parse(&format!("jollymod:parts/{name}")).ok()?).ok()?))).collect();
    *handles().write().unwrap() = found;
}

pub fn baked(name: &str) -> Option<ModelRef> {
    handles().read().unwrap().get(name).copied()
}

#[cfg(test)]
mod tests {
    #[test]
    fn every_listed_part_has_faces_and_no_face_is_left_out() {
        let mut faces = std::collections::HashMap::<&str, usize>::new();
        for name in crate::files::PARTS {
            let mut quads = Vec::new();
            super::bake(&format!("jollymod:parts/{name}"), &mut quads);
            assert!(!quads.is_empty(), "{name}");
            if name.ends_with('d') {
                continue; // a dented copy
            }
            *faces.entry(name.split_once('/').unwrap().0).or_default() += quads.len();
        }
        for (name, _) in crate::files::CARS {
            assert_eq!(faces[name], super::car(name).unwrap().quads.len(), "{name}");
        }
        assert!(faces["krampus"] >= 45406);
    }
}
