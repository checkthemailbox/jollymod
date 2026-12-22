//! Trees, ruins and plants of the dimensions: blender/worlds/relics.py cuts each into one-block pieces and writes them to
//! `assets/jollymod/relics/NAME.bin` ("JREL"), which the Fabric version reads too. Each piece is the model
//! `jollymod:block/relic/NAME/PIECE` (gen_content.py writes it with `"loader": "jollymod:relic"`), and the block
//! state's variant turns it. The file's colour of each corner becomes a tint: Horizon's quads take no corner colours,
//! so every relic gets a palette of its quads' colours, one constant tint layer each.
use mod_api::{BlockTintSources, ModelLoaderQuad, TintLayer, VanillaTint};
use std::collections::HashMap;
use std::sync::OnceLock;

pub const LOADER: &str = "jollymod:relic";
/// The textures of the file's texture numbers (`#0` to `#6` in the model).
const QUAD: usize = 2 + 4 * 26;
/// The files are lit at 170 of 255 (RelicModel.TINT in the Fabric version).
const LIT: f32 = 255.0 / 170.0;

struct Quad {
    texture: u8,
    positions: [[f32; 3]; 4],
    uvs: [[f32; 2]; 4],
    colour: u32,
}

struct Relic {
    pieces: Vec<Vec<Quad>>,
    palette: Vec<u32>,
}

fn relics() -> &'static HashMap<&'static str, Relic> {
    static RELICS: OnceLock<HashMap<&'static str, Relic>> = OnceLock::new();
    RELICS.get_or_init(|| crate::relic_files::FILES.iter().map(|(name, bytes)| (*name, read(bytes))).collect())
}

fn read(b: &[u8]) -> Relic {
    let u32_at = |o: usize| u32::from_le_bytes(b[o..o + 4].try_into().unwrap());
    let f32_at = |o: usize| f32::from_le_bytes(b[o..o + 4].try_into().unwrap());
    assert_eq!(u32_at(0), 0x4C45524A, "not a relic file");
    let mut at = 8;
    let mut pieces = Vec::new();
    for _ in 0..u32_at(4) {
        at += 10; // cell, light and box: the server's business
        let count = u32_at(at) as usize;
        at += 4;
        let quads = (0..count)
            .map(|q| {
                let o = at + q * QUAD;
                let corner = |k: usize| o + 2 + k * 26;
                let mut sum = [0u32; 3];
                for k in 0..4 {
                    for c in 0..3 {
                        sum[c] += b[corner(k) + 23 + c] as u32;
                    }
                }
                // shortcut: one colour per quad (the average of its corners), quantised to 5 bits a channel
                let channel = |c: usize| ((sum[c] as f32 / 4.0 * LIT).min(255.0) as u32) & 0xF8;
                Quad {
                    texture: b[o],
                    positions: std::array::from_fn(|k| [f32_at(corner(k)), f32_at(corner(k) + 4), f32_at(corner(k) + 8)]),
                    uvs: std::array::from_fn(|k| [f32_at(corner(k) + 12), f32_at(corner(k) + 16)]),
                    colour: channel(0) << 16 | channel(1) << 8 | channel(2),
                }
            })
            .collect();
        at += count * QUAD;
        pieces.push(quads);
    }
    let mut palette: Vec<u32> = pieces.iter().flatten().map(|q: &Quad| q.colour).collect();
    palette.sort_unstable();
    palette.dedup();
    Relic { pieces, palette }
}

/// The quads of model `jollymod:block/relic/NAME/PIECE`, or none for another model.
pub fn bake(model: &str, quads: &mut Vec<ModelLoaderQuad>) {
    let Some((name, piece)) = model.strip_prefix("jollymod:block/relic/").and_then(|p| p.split_once('/')) else { return };
    let (Some(relic), Ok(piece)) = (relics().get(name), piece.parse::<usize>()) else { return };
    let Some(piece) = relic.pieces.get(piece) else { return };
    for q in piece {
        quads.push(ModelLoaderQuad {
            positions: q.positions,
            uvs: q.uvs,
            texture: q.texture.to_string(),
            cull: None,
            tint_index: relic.palette.binary_search(&q.colour).map_or(-1, |i| i as i32),
            shade: true,
        });
    }
}

/// Every relic block's palette, as tint layers.
pub fn tints(sources: &mut dyn BlockTintSources) {
    for (name, relic) in relics() {
        let layers = relic.palette.iter().map(|&c| TintLayer::Vanilla(VanillaTint::Constant(0xFF00_0000 | c))).collect();
        sources.register(layers, vec![format!("jollymod:{name}")]);
    }
}

#[cfg(test)]
mod tests {
    #[test]
    fn every_piece_bakes_with_a_palette_colour() {
        for (name, _) in crate::relic_files::FILES {
            let relic = &super::relics()[name];
            for i in 0..relic.pieces.len() {
                let mut quads = Vec::new();
                super::bake(&format!("jollymod:block/relic/{name}/{i}"), &mut quads);
                assert_eq!(quads.len(), relic.pieces[i].len());
                assert!(quads.iter().all(|q| q.tint_index >= 0 && (q.texture.parse::<u8>().unwrap()) < 7), "{name} {i}");
            }
        }
    }
}
