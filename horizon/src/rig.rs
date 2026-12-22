//! The skinned meshes of the creatures and of Jabba (`meshes/NAME.bin`, "JMSU", which the Fabric version's
//! JollySkinnedMesh reads too): bones and three corners per triangle, each bound to up to two bones, posed every frame.
use crate::math::{Mat, Turns};
use mod_api::{BlockEntityDrawContext, RenderTypeRef};

pub struct Rig {
    parent: Vec<i32>,
    heads: Vec<[f32; 3]>,
    corners: Vec<Corner>,
    /// One colour per triangle: quads take no corner colours.
    tints: Vec<u32>,
}

struct Corner {
    at: [f32; 3],
    bones: [usize; 2],
    weight: f32,
    uv: [f32; 2],
}

/// The average of colours as the files hold them (0xAARRGGBB), as 0xRRGGBB.
fn average(colours: [u32; 3]) -> u32 {
    let channel = |shift: u32| colours.iter().map(|c| c >> shift & 255).sum::<u32>() / 3;
    channel(16) << 16 | channel(8) << 8 | channel(0)
}

impl Rig {
    pub fn read(b: &[u8]) -> Rig {
        let int = |o: usize| i32::from_le_bytes(b[o..o + 4].try_into().unwrap());
        let float = |o: usize| f32::from_le_bytes(b[o..o + 4].try_into().unwrap());
        assert_eq!(&b[..4], b"JMSU", "not a textured rig");
        let bones = int(4) as usize;
        let parent = (0..bones).map(|i| int(8 + i * 16)).collect();
        let heads = (0..bones).map(|i| std::array::from_fn(|k| float(12 + i * 16 + k * 4))).collect();
        let start = 12 + bones * 16;
        let count = int(start - 4) as usize;
        let at = |v: usize| start + v * 40;
        let corners = (0..count)
            .map(|v| {
                let o = at(v);
                Corner {
                    at: std::array::from_fn(|k| float(o + k * 4)),
                    bones: [b[o + 28] as usize, b[o + 29] as usize],
                    weight: u16::from_le_bytes([b[o + 30], b[o + 31]]) as f32 / 65535.0,
                    uv: [float(o + 32), float(o + 36)],
                }
            })
            .collect();
        let tints = (0..count / 3).map(|t| average(std::array::from_fn(|k| int(at(t * 3 + k) + 12) as u32))).collect();
        Rig { parent, heads, corners, tints }
    }

    pub fn bones(&self) -> usize {
        self.parent.len()
    }

    /// The top of what mostly moves with a bone: its middle and height, and how wide it is.
    pub fn top(&self, bone: usize) -> ([f32; 3], f32) {
        let on = || self.corners.iter().filter(|c| c.bones[0] == bone && c.weight >= 0.6).map(|c| c.at);
        let low = |k: usize| on().map(|a| a[k]).fold(f32::MAX, f32::min);
        let high = |k: usize| on().map(|a| a[k]).fold(f32::MIN, f32::max);
        ([(low(0) + high(0)) / 2.0, high(1), (low(2) + high(2)) / 2.0], high(0) - low(0))
    }

    /// Each bone turned about its own head, carried by its parent.
    pub fn matrices(&self, turns: &Turns) -> Vec<Mat> {
        let mut out: Vec<Mat> = Vec::with_capacity(self.bones());
        for (i, turn) in turns.0.iter().enumerate() {
            let [x, y, z] = self.heads[i];
            let above = usize::try_from(self.parent[i]).map_or(Mat::ONE, |p| out[p]);
            out.push(above.translate(x, y, z).mul(turn).translate(-x, -y, -z));
        }
        out
    }

    pub fn draw(&self, draw: &mut dyn BlockEntityDrawContext, skin: RenderTypeRef, bones: &[Mat], hurt: bool) {
        for (corners, &tint) in self.corners.chunks_exact(3).zip(&self.tints) {
            let place = |c: &Corner| {
                let (a, b) = (bones[c.bones[0]].point(c.at), bones[c.bones[1]].point(c.at));
                std::array::from_fn(|k| a[k] * c.weight + b[k] * (1.0 - c.weight))
            };
            let [a, b, c]: [[f32; 3]; 3] = std::array::from_fn(|k| place(&corners[k]));
            let uv = [corners[0].uv, corners[1].uv, corners[2].uv, corners[2].uv];
            let tint = if hurt { tint & 0xFF0000 | (tint & 0xFEFEFE) >> 1 & 0xFFFF } else { tint };
            draw.textured_quad(skin, [a, b, c, c], uv, tint);
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn every_rig_reads_and_stays_in_shape_when_it_does_not_move() {
        for (name, bytes) in crate::files::RIGS {
            let rig = Rig::read(bytes);
            assert!(rig.corners.iter().all(|c| c.bones.iter().all(|&b| b < rig.bones())), "{name}");
            for (m, c) in rig.matrices(&Turns::new(rig.bones())).iter().zip([[1.0, 2.0, 3.0]; 20]) {
                assert!(m.point(c).iter().zip(c).all(|(a, b)| (a - b).abs() < 1e-3), "{name}");
            }
        }
    }
}
