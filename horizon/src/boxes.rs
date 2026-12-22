//! The box models made in Blender (`jollymodels/NAME.json`): every part is a bone, or a box with one colour. gen_content.py
//! turns them into the tables of src/box_models.rs.
use mod_api::{BlockEntityDrawContext, CubeFace};
use std::collections::HashMap;

pub struct Part {
    pub name: &'static str,
    /// The part it hangs on, or -1.
    pub parent: i32,
    pub pivot: [f32; 3],
    pub rot: [f32; 3],
    /// All 0 for a bone.
    pub size: [f32; 3],
    pub colour: u32,
    pub glow: bool,
}

pub struct Animation {
    pub name: &'static str,
    pub fps: f32,
    /// Per moving part: x, y, z and the turns about them, for each frame.
    pub tracks: &'static [(usize, &'static [[f32; 6]])],
}

pub struct Model {
    pub parts: &'static [Part],
    pub animations: &'static [Animation],
}

/// Where each part of a model is: x, y, z in pixels and the turns about them in radians.
pub struct Pose {
    model: &'static Model,
    pub at: Vec<[f32; 6]>,
    pub hidden: Vec<&'static str>,
}

fn turn(from: f32, to: f32, t: f32) -> f32 {
    use std::f32::consts::{PI, TAU};
    from + ((to - from + PI).rem_euclid(TAU) - PI) * t
}

impl Model {
    pub fn named(name: &str) -> Option<&'static Model> {
        crate::box_models::MODELS.iter().find(|(n, _)| *n == name).map(|(_, m)| m)
    }

    pub fn rest(&'static self) -> Pose {
        let at = self.parts.iter().map(|p| [p.pivot[0], p.pivot[1], p.pivot[2], p.rot[0], p.rot[1], p.rot[2]]).collect();
        Pose { model: self, at, hidden: Vec::new() }
    }

    /// How many frames an animation has; 0 if there is none.
    pub fn frames(&self, animation: &str) -> usize {
        self.animations.iter().find(|a| a.name == animation).map_or(0, |a| a.tracks[0].1.len())
    }
}

impl Pose {
    /// Blends towards an animation at a time in ticks; weight 1 takes the animated parts' place.
    pub fn animate(&mut self, name: &str, ticks: f32, weight: f32) {
        let Some(animation) = self.model.animations.iter().find(|a| a.name == name) else { return };
        for (part, frames) in animation.tracks {
            let frame = (ticks * animation.fps / 20.0).rem_euclid(frames.len() as f32);
            let (from, t) = (frame as usize % frames.len(), frame.fract());
            let to = (from + 1) % frames.len();
            for k in 0..6 {
                let (a, b, now) = (frames[from][k], frames[to][k], &mut self.at[*part][k]);
                *now = if k < 3 { *now + (a + (b - a) * t - *now) * weight } else { turn(*now, turn(a, b, t), weight) };
            }
        }
    }

    pub fn part(&mut self, name: &str) -> Option<&mut [f32; 6]> {
        self.model.parts.iter().position(|p| p.name == name).map(|i| &mut self.at[i])
    }

    /// Draws it with its feet at the origin and its front towards -z.
    pub fn draw(&self, draw: &mut dyn BlockEntityDrawContext, hurt: bool) {
        let mut children: HashMap<i32, Vec<usize>> = HashMap::new();
        for (i, part) in self.model.parts.iter().enumerate() {
            children.entry(part.parent).or_default().push(i);
        }
        self.draw_under(-1, &children, draw, hurt);
    }

    fn draw_under(&self, parent: i32, children: &HashMap<i32, Vec<usize>>, draw: &mut dyn BlockEntityDrawContext, hurt: bool) {
        for &i in children.get(&parent).into_iter().flatten() {
            let (part, [x, y, z, rx, ry, rz]) = (&self.model.parts[i], self.at[i]);
            if self.hidden.contains(&part.name) {
                continue;
            }
            draw.push();
            draw.translate([x / 16.0, y / 16.0, z / 16.0]);
            for (axis, angle) in [([0.0, 0.0, 1.0], rz), ([0.0, 1.0, 0.0], ry), ([1.0, 0.0, 0.0], rx)] {
                if angle != 0.0 {
                    draw.rotate_about(axis, angle.to_degrees(), [0.0; 3]);
                }
            }
            if part.size != [0.0; 3] {
                let half = part.size.map(|s| s / 2.0);
                let grain = CubeFace::new(if part.glow { "jollymod:entity/white" } else { "jollymod:entity/grain" }).with_uv([0.0, 0.0, 16.0, 16.0]);
                let tint = if hurt { part.colour & 0xFF0000 | (part.colour & 0xFEFEFE) >> 1 & 0xFFFF } else { part.colour };
                draw.unlit(part.glow);
                draw.cube(half.map(|h| -h), half, [Some(grain); 6], tint);
                draw.unlit(false);
            }
            self.draw_under(i as i32, children, draw, hurt);
            draw.pop();
        }
    }
}
