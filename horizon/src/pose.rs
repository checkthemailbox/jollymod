//! How the creatures of the dimensions move: CreaturePose of the Fabric version. The bones are those of
//! blender/worlds/creatures.py. Turning about x by a positive angle moves what hangs down backwards.
use crate::math::{Turns, lerp};
use std::f32::consts::{FRAC_PI_2, PI};

#[derive(Clone, Copy, PartialEq)]
pub enum Kind {
    Biped,
    Floating,
    FourLegs,
    ManyLegs,
}

/// What a monster does with its whole body: Fiend.Move. It lasts some ticks (longer for a boss) and lands after this
/// part of them.
#[derive(Clone, Copy, Default, PartialEq, Debug)]
pub enum Move {
    #[default]
    None,
    Chop,
    Sweep,
    Slam,
    Roar,
}

impl Move {
    pub const ALL: [Move; 5] = [Move::None, Move::Chop, Move::Sweep, Move::Slam, Move::Roar];

    pub fn ticks(self, boss: bool) -> i64 {
        let ticks = [1, 17, 17, 24, 24][self as usize];
        if boss { ticks * 3 / 2 } else { ticks }
    }

    pub fn lands(self) -> f32 {
        [2.0, 0.5, 0.5, 0.62, 2.0][self as usize]
    }
}

/// Everything a pose depends on.
pub struct Now {
    /// How far it has walked, and 0 standing to 1 running.
    pub walk: f32,
    pub go: f32,
    pub age: f32,
    /// In radians.
    pub head_yaw: f32,
    pub head_pitch: f32,
    /// 0 for a nimble one, 1 for a giant.
    pub heavy: f32,
    pub act: Move,
    /// 0 to 1 through its move.
    pub time: f32,
    /// 1 when just hurt.
    pub flinch: f32,
    /// 0 to 1.
    pub death: f32,
}

/// A value that moves smoothly through (time, value) pairs.
fn key(t: f32, keys: &[(f32, f32)]) -> f32 {
    if t <= keys[0].0 {
        return keys[0].1;
    }
    for pair in keys.windows(2) {
        let ((from, a), (to, b)) = (pair[0], pair[1]);
        if t <= to {
            let f = (t - from) / (to - from);
            return lerp(f * f * (3.0 - 2.0 * f), a, b);
        }
    }
    keys[keys.len() - 1].1
}

/// How high it is in the air: it leaps before it strikes the ground.
pub fn leap(now: &Now) -> f32 {
    if now.act != Move::Slam {
        return 0.0;
    }
    key(now.time, &[(0.28, 0.0), (0.48, 0.9 + now.heavy * 0.5), (0.62, 0.0)])
}

/// Attacks, on top of how it walks. They land at [`Move::lands`].
fn fight(q: &mut Turns, kind: Kind, act: Move, t: f32, age: f32) {
    let shake = (age * 1.9).sin() * 0.07 * key(t, &[(0.2, 0.0), (0.35, 1.0), (0.75, 1.0), (1.0, 0.0)]);
    let howl = || key(t, &[(0.0, 0.0), (0.3, 1.0), (0.75, 1.0), (1.0, 0.0)]);
    match kind {
        Kind::Biped | Kind::Floating => {
            match act {
                Move::Chop => {
                    // over the head and down
                    q.x(3, key(t, &[(0.0, 0.0), (0.34, -2.75), (0.43, -2.85), (0.53, -0.55), (0.72, -0.35), (1.0, 0.0)]));
                    q.x(4, key(t, &[(0.0, 0.0), (0.34, -0.9), (0.43, -0.9), (0.53, 0.1), (1.0, 0.0)]));
                    q.x(5, key(t, &[(0.0, 0.0), (0.4, -0.5), (0.53, 0.6), (1.0, 0.0)]));
                    q.x(1, key(t, &[(0.0, 0.0), (0.4, -0.3), (0.53, 0.6), (0.75, 0.5), (1.0, 0.0)]));
                    q.y(1, key(t, &[(0.0, 0.0), (0.4, 0.3), (0.53, -0.35), (1.0, 0.0)]));
                    q.x(2, key(t, &[(0.0, 0.0), (0.4, 0.2), (0.53, -0.4), (1.0, 0.0)]));
                }
                Move::Sweep => {
                    // from one side to the other
                    q.x(3, key(t, &[(0.0, 0.0), (0.34, -1.35), (0.7, -1.35), (1.0, 0.0)]));
                    q.z(3, key(t, &[(0.0, 0.0), (0.34, -0.9), (0.43, -1.0), (0.56, 0.9), (0.75, 0.8), (1.0, 0.0)]));
                    q.x(4, key(t, &[(0.0, 0.0), (0.36, -0.7), (0.53, 0.1), (1.0, 0.0)]));
                    q.x(5, key(t, &[(0.0, 0.0), (0.36, -0.8), (0.55, 0.5), (1.0, 0.0)]));
                    q.y(1, key(t, &[(0.0, 0.0), (0.36, 0.85), (0.43, 0.9), (0.56, -0.85), (0.75, -0.7), (1.0, 0.0)]));
                    q.x(1, key(t, &[(0.0, 0.0), (0.53, 0.3), (1.0, 0.0)]));
                    q.y(2, key(t, &[(0.0, 0.0), (0.36, -0.7), (0.56, 0.7), (1.0, 0.0)]));
                }
                Move::Slam => {
                    let arms = key(t, &[(0.0, 0.0), (0.3, -2.4), (0.5, -3.0), (0.62, -0.6), (0.8, -0.5), (1.0, 0.0)]);
                    q.x(3, arms).x(5, arms);
                    q.x(1, key(t, &[(0.0, 0.0), (0.25, 0.4), (0.48, -0.45), (0.62, 0.85), (0.8, 0.75), (1.0, 0.0)]));
                    q.x(2, key(t, &[(0.0, 0.0), (0.48, 0.2), (0.62, -0.5), (1.0, 0.0)]));
                }
                Move::Roar => {
                    let open = howl();
                    q.x(1, -0.35 * open).x(2, -0.55 * open + shake);
                    q.x(3, 0.35 * open + shake).z(3, -0.95 * open);
                    q.x(5, 0.35 * open - shake).z(5, 0.95 * open);
                    q.x(4, -0.5 * open).x(6, -0.5 * open);
                }
                Move::None => {}
            }
            if kind == Kind::Biped && act != Move::Roar {
                // a step into the blow, knees bent
                let step = key(t, &[(0.1, 0.0), (0.36, -0.25), (act.lands() + 0.03, 0.55), (0.8, 0.45), (1.0, 0.0)]);
                q.x(7, step * 0.8).x(9, -step).x(8, step.max(0.0) * 0.3).x(10, step.max(0.0) * 0.9);
            }
        }
        Kind::FourLegs => {
            if act == Move::Roar {
                let up = howl();
                q.x(1, -0.75 * up).x(2, -0.5 * up + shake);
                return;
            }
            let turn = if act == Move::Sweep { 1.0 } else { 0.0 };
            let crouch = key(t, &[(0.0, 0.0), (0.38, 1.0), (0.5, -1.0), (0.65, -0.5), (1.0, 0.0)]);
            q.x(0, crouch * 0.22);
            q.x(1, key(t, &[(0.0, 0.0), (0.38, -0.5), (0.5, 0.55), (0.7, 0.45), (1.0, 0.0)]));
            q.y(1, turn * key(t, &[(0.0, 0.0), (0.38, 0.6), (0.5, -0.6), (1.0, 0.0)]));
            q.x(2, key(t, &[(0.0, 0.0), (0.38, -0.35), (0.5, 0.35), (1.0, 0.0)]));
            q.z(2, turn * key(t, &[(0.45, 0.0), (0.58, 0.5), (0.7, -0.5), (0.82, 0.3), (1.0, 0.0)])); // it tears at you
            for leg in 0..4 {
                let front = leg < 2;
                q.x(3 + leg * 2, (if front { -0.75 } else { 0.6 }) * (-crouch).max(0.0) + (if front { -0.2 } else { 0.3 }) * crouch.max(0.0));
                q.x(4 + leg * 2, 0.5 * crouch.max(0.0));
            }
        }
        Kind::ManyLegs => {
            let rear = if act == Move::Roar {
                howl()
            } else {
                key(t, &[(0.0, 0.0), (act.lands() * 0.75, 1.0), (act.lands(), -0.35), (0.8, -0.2), (1.0, 0.0)])
            };
            let turn = if act == Move::Sweep { key(t, &[(0.0, 0.0), (0.38, 0.6), (0.52, -0.6), (1.0, 0.0)]) } else { 0.0 };
            q.x(0, -0.5 * rear).y(0, turn).x(1, -0.3 * rear + shake);
            for right in [false, true] {
                // the front legs reach up, then come down
                let side = if right { 1.0 } else { -1.0 };
                for i in 0..2 {
                    let bone = 3 + i * 4 + if right { 2 } else { 0 };
                    q.z(bone, side * (rear * (if i == 0 { 0.95 } else { 0.5 }) + shake * 2.0)).y(bone, -side * (-rear).max(0.0) * 1.2);
                    q.z(bone + 1, -side * rear * 0.35);
                }
            }
        }
    }
}

/// Dying: the legs give way.
fn collapse(q: &mut Turns, kind: Kind, death: f32) {
    let f = (death * 1.6).min(1.0);
    if kind == Kind::ManyLegs {
        for i in (3..q.0.len() - 1).step_by(2) {
            let side = if (i - 3) / 2 % 2 == 0 { -1.0 } else { 1.0 };
            q.z(i, side * 0.7 * f).z(i + 1, -side * 1.5 * f);
        }
        return;
    }
    q.x(1, 0.35 * f).x(2, 0.5 * f);
    if kind == Kind::Biped {
        for i in [7, 9] {
            q.x(i, -0.5 * f).x(i + 1, 1.3 * f);
        }
    }
}

pub fn pose(kind: Kind, bones: usize, now: &Now) -> Turns {
    let mut turns = Turns::new(bones);
    let q = &mut turns;
    let &Now { walk, go, age, head_yaw, head_pitch, heavy, act, time, flinch, death } = now;
    let breath = (age * 0.07).sin();
    match kind {
        Kind::Biped | Kind::Floating => {
            let p = walk * 0.62;
            let stride = p.cos() * 0.62 * go;
            q.y(0, stride * 0.16).z(0, p.sin() * 0.04 * go * (1.0 + heavy));
            q.x(1, 0.04 + breath * 0.025 + 0.12 * go).y(1, -stride * 0.2);
            q.y(2, head_yaw).x(2, head_pitch - 0.08 * go + breath * 0.02);
            q.x(3, stride * 0.65 - 0.05).z(3, -0.08 - breath * 0.03).x(4, -0.22 - 0.2 * go);
            q.x(5, -stride * 0.65 - 0.05).z(5, 0.08 + breath * 0.03).x(6, -0.28 - 0.2 * go);
            if kind == Kind::Floating {
                // its robe drags behind and flutters
                for i in 7..=10 {
                    let k = i as f32;
                    q.x(i, 0.5 * go + (age * 0.11 + k * 1.7).sin() * 0.09).z(i, (age * 0.08 + k).cos() * 0.05);
                }
                q.x(3, -0.25).x(5, -0.5);
            } else {
                q.x(7, -stride).x(9, stride);
                q.x(8, (-(p + 0.4).sin()).max(0.0) * 0.85 * go + 0.03).x(10, (p + 0.4).sin().max(0.0) * 0.85 * go + 0.03);
            }
            q.x(11, 0.05 + 0.45 * go + (age * 0.13).sin() * 0.05);
        }
        Kind::FourLegs => {
            let p = walk * 0.75;
            for leg in 0..4 {
                let at = p + if leg == 0 || leg == 3 { 0.0 } else { PI };
                q.x(3 + leg * 2, at.cos() * 0.6 * go).x(4 + leg * 2, at.sin().max(0.0) * 0.75 * go);
            }
            q.x(0, (p * 2.0).sin() * 0.03 * go);
            q.x(1, (p * 2.0 + 0.8).sin() * 0.06 * go + breath * 0.03 + 0.1 * go).y(1, head_yaw * 0.4);
            q.y(2, head_yaw * 0.6).x(2, head_pitch * 0.8);
            q.y(11, (age * 0.12).sin() * 0.25).x(11, -0.2 * go);
        }
        Kind::ManyLegs => {
            let p = walk * 1.1;
            for i in 0..(bones - 3) / 4 {
                for right in [false, true] {
                    let side = if right { 1.0 } else { -1.0 };
                    let bone = 3 + i * 4 + if right { 2 } else { 0 };
                    let at = p + if (i + right as usize) % 2 == 0 { 0.0 } else { PI } + i as f32 * 0.25;
                    let lift = at.sin().max(0.0) * 0.38 * go;
                    q.y(bone, at.cos() * 0.34 * go * -side).z(bone, side * lift);
                    q.z(bone + 1, -side * lift * 0.7 + side * breath * 0.02);
                }
            }
            q.z(0, p.sin() * 0.03 * go);
            q.y(1, head_yaw * 0.5).x(1, head_pitch * 0.4 + breath * 0.04);
            q.x(2, breath * 0.06).y(2, p.sin() * 0.08 * go);
        }
    }
    if act != Move::None {
        fight(q, kind, act, time, age);
    }
    if flinch > 0.0 {
        q.x(1, -0.3 * flinch).z(1, 0.18 * flinch).x(2, -0.25 * flinch);
    }
    if death > 0.0 {
        collapse(q, kind, death);
    }
    turns
}

/// Jabba's: JabbaRenderer.pose. `spit` is 0 to 1 through spitting.
pub fn jabba(bones: usize, now: &Now, spit: f32, sitting: bool) -> Turns {
    let mut turns = Turns::new(bones);
    let q = &mut turns;
    let (phase, go, idle, age) = (now.walk * 0.9, now.go, 1.0 - now.go, now.age);
    // crawling: he leans into it, rolls from side to side and pulls himself along with his arms
    q.z(0, (phase * 0.5).sin() * 0.06 * go);
    q.x(1, (0.16 + phase.sin() * 0.12) * go + (age * 0.09).sin() * 0.02 * idle).y(1, (phase * 0.5).sin() * 0.1 * go);
    let (pull, sway) = ((phase * 0.5).sin() * 0.5 * go, (age * 0.06).sin() * 0.06 * idle);
    q.x(3, pull + sway).x(5, -pull - sway);
    q.x(4, -pull.abs() * 0.5).y(4, sway * 2.0).x(6, -pull.abs() * 0.5).y(6, sway * 2.0);
    q.y(2, now.head_yaw).x(2, now.head_pitch - (0.14 + (phase - 0.6).sin() * 0.1) * go);
    // a wave runs down the tail while he crawls; at rest only the tip twitches; sitting, he curls it round himself
    for i in 0..5 {
        let (k, far) = (i as f32, (i as f32 + 1.0) / 5.0);
        let curl = if sitting { 0.42 } else { 0.0 };
        q.y(7 + i, (phase * 0.5 - k * 0.9).sin() * (0.12 + far * 0.22) * go + (age * 0.05 - k * 0.5).sin() * 0.1 * far * idle + curl);
        let tip = if i == 4 { (age * 0.11).sin().max(0.0) * 0.3 * idle } else { 0.0 };
        q.x(7 + i, (phase - k * 1.2).sin().max(0.0) * 0.1 * go + tip);
    }
    if spit > 0.0 {
        // rears back, then snaps forward
        let k = if spit < 0.4 {
            -(spit / 0.4 * FRAC_PI_2).sin()
        } else {
            ((spit - 0.4) / 0.6 * PI).sin() * 1.3 - (1.0 - (spit - 0.4) / 0.15).max(0.0)
        };
        q.x(1, k * 0.22).x(2, k * 0.3);
    }
    turns
}

/// Krampus's walk and chase: KrampusPose. Also how high he bobs.
pub fn krampus(now: &Now, chasing: bool) -> (Turns, f32) {
    let mut turns = Turns::new(15);
    let q = &mut turns;
    let age = now.age;
    let run = if chasing { 1.0 } else { 0.6 };
    let speed = (now.go * if chasing { 1.0 } else { 1.6 }).min(1.0);
    let phase = now.walk * if chasing { 0.5 } else { 0.6662 };
    let (swing, step) = (phase.sin() * run * speed, phase.cos());
    let (right, left) = (step.max(0.0) * run * speed, (-step).max(0.0) * run * speed);
    let breath = (age * 0.08).sin();
    // legs: thighs swing, knees fold back as the leg comes forward, hooves stay flat
    q.x(8, -swing * 0.75).x(11, swing * 0.75).x(9, right * 0.9).x(12, left * 0.9).x(10, -right * 0.5).x(13, -left * 0.5);
    // body: a hunched walk, a low lean when he runs, breathing when he stands
    q.x(1, if chasing { 0.38 } else { 0.06 + breath * 0.02 }).y(1, swing * 0.12).z(0, swing * 0.05);
    let (fast, wide) = if chasing { (0.35, 0.5) } else { (0.09, 0.3) };
    q.y(14, (age * fast).sin() * wide).x(14, (age * 0.07).sin() * 0.12);
    if chasing {
        // he reaches out for you
        q.x(3, -1.25 + swing * 0.35).z(3, -0.15).x(4, -0.35).x(6, -swing * 0.2);
    } else {
        q.x(3, swing * 0.6 + breath * 0.03).x(4, -swing.abs() * 0.25).x(6, -swing * 0.15);
    }
    q.y(2, now.head_yaw.clamp(-1.1, 1.1)).x(2, now.head_pitch.clamp(-0.7, 0.7));
    (turns, step.abs() * 0.07 * run * speed)
}
