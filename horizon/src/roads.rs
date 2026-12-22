//! Where the overworld's roads run, worked out from the seed alone, so every chunk agrees without knowing its neighbours:
//! Roads of the Fabric version. A net of winding roads about `SPACING` blocks apart, north-south (along z) and east-west,
//! that cross each other level. "s" is how far along a road something is (its z or its x), and a road's number is k. A road
//! follows the land smoothed out, with extra crests in it, through tunnels and over bridges where the land is too steep or
//! under water, and swings out around villages. It never ends.
use std::collections::HashMap;
use std::f64::consts::PI;
use std::sync::{Mutex, OnceLock};

const SPACING: i32 = 512;
/// Half the width of the asphalt, and the middle of a lane, in blocks from the middle of the road.
pub const HALF: f64 = 4.5;
pub const LANE: f64 = 2.3;
/// The land's height is looked at every so many blocks, and a road climbs at most so much between two of those.
const NODE: i32 = 16;
const REACH: i32 = 26;
const CLIMB: f64 = 2.5;

#[derive(Clone, Copy)]
pub struct Roads {
    pub seed: i64,
}

/// The seed, the direction, a road and a place on it.
type Key = (i64, bool, i32, i32);

fn remember<T: Copy>(map: &'static OnceLock<Mutex<HashMap<Key, T>>>, key: Key, most: usize, find: impl FnOnce() -> T) -> T {
    let map = map.get_or_init(Default::default);
    if let Some(&known) = map.lock().unwrap().get(&key) {
        return known;
    }
    let found = find(); // not under the lock: other chunks generate meanwhile
    let mut map = map.lock().unwrap();
    if map.len() > most {
        map.clear();
    }
    map.insert(key, found);
    found
}

impl Roads {
    fn hash(&self, a: i64, b: i32, c: i32) -> f64 {
        let mut h = self.seed as u64
            ^ (a as u64).wrapping_mul(0x9E3779B97F4A7C15)
            ^ (b as i64 as u64).wrapping_mul(0xC2B2AE3D27D4EB4F)
            ^ (c as i64 as u64).wrapping_mul(0x165667B19E3779F9);
        h = (h ^ h >> 30).wrapping_mul(0xBF58476D1CE4E5B9);
        h = (h ^ h >> 27).wrapping_mul(0x94D049BB133111EB);
        ((h ^ h >> 31) >> 11) as f64 / (1u64 << 53) as f64
    }

    /// Where road k lies at its crossings: it winds in between.
    pub fn line(&self, along_z: bool, k: i32) -> f64 {
        (k * SPACING) as f64 + (self.hash(if along_z { 1 } else { 2 }, k, 0) * 120.0 - 60.0).floor()
    }

    /// The number of the last road of the other direction at or before s.
    pub fn before(&self, along_z: bool, s: f64) -> i32 {
        let j = (s / SPACING as f64).floor() as i32;
        if self.line(!along_z, j) > s {
            j - 1
        } else if self.line(!along_z, j + 1) <= s {
            j + 1
        } else {
            j
        }
    }

    /// The road of a direction nearest to a place.
    pub fn nearest(&self, along_z: bool, x: f64, z: f64) -> i32 {
        let (across, s) = if along_z { (x, z) } else { (z, x) };
        let k = (across / SPACING as f64).floor() as i32;
        let off = |k: i32| (self.centre(along_z, k, s) - across).abs();
        (k - 1..=k + 1).min_by(|&a, &b| off(a).total_cmp(&off(b))).unwrap()
    }

    /// How the road between two crossings winds: t from 0 to 1, and how far it swings out.
    fn wind(&self, along_z: bool, k: i32, j: i32, t: f64, bend: f64) -> f64 {
        let twist = (self.hash(if along_z { 5 } else { 6 }, k, j) * 2.0 - 1.0) * 30.0;
        (PI * t).sin().powi(2) * (bend + twist * (2.0 * PI * t).sin())
    }

    /// The middle of a road (x for one along z, z for one along x).
    pub fn centre(&self, along_z: bool, k: i32, s: f64) -> f64 {
        let j = self.before(along_z, s);
        let from = self.line(!along_z, j);
        let t = (s - from) / (self.line(!along_z, j + 1) - from);
        self.line(along_z, k) + self.wind(along_z, k, j, t, self.bend(along_z, k, j))
    }

    /// How far a road swings out between two crossings: a little, or as far as it takes to get past a village.
    fn bend(&self, along_z: bool, k: i32, j: i32) -> f64 {
        static BENDS: OnceLock<Mutex<HashMap<Key, f64>>> = OnceLock::new();
        remember(&BENDS, (self.seed, along_z, k, j), 10_000, || {
            let usual = (self.hash(if along_z { 3 } else { 4 }, k, j) * 2.0 - 1.0) * 45.0;
            let (middle, from) = (self.line(along_z, k), self.line(!along_z, j));
            let length = self.line(!along_z, j + 1) - from;
            let villages = if along_z {
                self.villages([middle - 280.0, from - 100.0], [middle + 280.0, from + length + 100.0])
            } else {
                self.villages([from - 100.0, middle - 280.0], [from + length + 100.0, middle + 280.0])
            };
            let mut best = (usual, f64::MIN);
            for tried in [usual, 80.0, -80.0, 140.0, -140.0] {
                let mut room = 0.0f64;
                for [x, z] in &villages {
                    for i in 0..=(length / 8.0) as i32 {
                        let s = i as f64 * 8.0;
                        let c = middle + self.wind(along_z, k, j, s / length, tried);
                        let at = if along_z { [c, from + s] } else { [from + s, c] };
                        room = room.min((at[0] - x).hypot(at[1] - z) - 80.0);
                    }
                }
                if room > best.1 {
                    best = (tried, room);
                }
            }
            best.0
        })
    }

    /// Where villages may stand in an area: the game's own draw for them (one try in every 34 by 34 chunks), without asking
    /// whether the land there suits one, which needs no more than the seed.
    fn villages(&self, low: [f64; 2], high: [f64; 2]) -> Vec<[f64; 2]> {
        let cell = |v: f64| ((v / 16.0).floor() as i32).div_euclid(34);
        let mut out = Vec::new();
        for gx in cell(low[0])..=cell(high[0]) {
            for gz in cell(low[1])..=cell(high[1]) {
                let mut draw = JavaRandom::new((gx as i64).wrapping_mul(341873128712).wrapping_add((gz as i64).wrapping_mul(132897987541)).wrapping_add(self.seed).wrapping_add(10387312));
                let x = (gx * 34 + draw.below(26)) * 16;
                let z = (gz * 34 + draw.below(26)) * 16;
                if (low[0]..=high[0]).contains(&(x as f64)) && (low[1]..=high[1]).contains(&(z as f64)) {
                    out.push([x as f64, z as f64]);
                }
            }
        }
        out
    }

    /// Half the difference in the middle of a road one block on and one block back.
    pub fn lean(&self, along_z: bool, k: i32, s: f64) -> f64 {
        (self.centre(along_z, k, s + 1.0) - self.centre(along_z, k, s - 1.0)) / 2.0
    }

    /// Blocks from the middle of a road, measured straight across it: positive on the side of larger x (or z).
    pub fn across(&self, along_z: bool, k: i32, x: f64, z: f64) -> f64 {
        let (across, s) = if along_z { (x, z) } else { (z, x) };
        (across - self.centre(along_z, k, s)) / 1f64.hypot(self.lean(along_z, k, s))
    }
}

/// java.util.Random, as far as villages need it.
struct JavaRandom(u64);

impl JavaRandom {
    fn new(seed: i64) -> JavaRandom {
        JavaRandom((seed as u64 ^ 0x5DEECE66D) & ((1 << 48) - 1))
    }

    fn below(&mut self, bound: i32) -> i32 {
        loop {
            self.0 = self.0.wrapping_mul(0x5DEECE66D).wrapping_add(11) & ((1 << 48) - 1);
            let bits = (self.0 >> 17) as i32;
            let value = bits % bound;
            if bits.wrapping_sub(value).wrapping_add(bound - 1) >= 0 {
                return value;
            }
        }
    }
}

/// The roads together with the land they lie on, which only the world generator knows.
pub struct Laid<'a> {
    pub roads: Roads,
    pub sea: i32,
    /// The first free height at a place.
    pub land: &'a mut dyn FnMut(i32, i32) -> i32,
}

impl Laid<'_> {
    fn land(&mut self, along_z: bool, k: i32, n: i32) -> f64 {
        static LAND: OnceLock<Mutex<HashMap<Key, i32>>> = OnceLock::new();
        let (roads, land) = (self.roads, &mut self.land);
        remember(&LAND, (roads.seed, along_z, k, n), 200_000, || {
            let s = n * NODE;
            let c = roads.centre(along_z, k, s as f64).floor() as i32;
            if along_z { land(c, s) } else { land(s, c) }
        }) as f64
    }

    /// Whether it goes through the mountain there: a cutting would be too deep.
    pub fn tunnel(&mut self, along_z: bool, k: i32, s: f64) -> bool {
        let n = (s / NODE as f64).floor();
        let (a, b) = (self.land(along_z, k, n as i32), self.land(along_z, k, n as i32 + 1));
        a + (b - a) * (s / NODE as f64 - n) > self.height(along_z, k, s) + 14.0
    }

    /// The road's height at a node before smoothing: between the lowest and the highest line that never climbs too fast.
    fn envelope(&mut self, along_z: bool, k: i32, n: i32) -> f64 {
        let (mut low, mut high) = (f64::MAX, f64::MIN);
        for m in -REACH..=REACH {
            let y = self.land(along_z, k, n + m).clamp(self.sea as f64 + 1.0, self.sea as f64 + 65.0);
            let slack = CLIMB * m.abs() as f64;
            low = low.min(y + slack);
            high = high.max(y - slack);
        }
        low * 0.7 + high * 0.3
    }

    fn node(&mut self, along_z: bool, k: i32, n: i32) -> f64 {
        static NODES: OnceLock<Mutex<HashMap<Key, f64>>> = OnceLock::new();
        let seed = self.roads.seed;
        remember(&NODES, (seed, along_z, k, n), 200_000, || (self.envelope(along_z, k, n - 1) + 2.0 * self.envelope(along_z, k, n) + self.envelope(along_z, k, n + 1)) / 4.0)
    }

    fn base(&mut self, along_z: bool, k: i32, s: f64) -> f64 {
        let n = (s / NODE as f64).floor();
        let t = s / NODE as f64 - n;
        let [a, b, c, d] = [-1, 0, 1, 2].map(|i| self.node(along_z, k, n as i32 + i));
        0.5 * (2.0 * b + (c - a) * t + (2.0 * a - 5.0 * b + 4.0 * c - d) * t * t + (3.0 * b - a - 3.0 * c + d) * t * t * t)
    }

    /// A crest in about half of all stretches of 80 blocks: at speed a car takes off over it.
    fn crest(&self, along_z: bool, k: i32, s: f64) -> f64 {
        let cell = (s / 80.0).floor() as i32;
        let roll = self.roads.hash(if along_z { 7 } else { 8 }, k, cell);
        let u = (s - cell as f64 * 80.0 - 10.0 - 30.0 * self.roads.hash(if along_z { 9 } else { 10 }, k, cell)) / 30.0;
        if roll > 0.55 || u <= 0.0 || u >= 1.0 { 0.0 } else { (2.0 + 1.5 * roll / 0.55) * (PI * u).sin().powi(2) }
    }

    /// How high the asphalt is, in blocks.
    pub fn height(&mut self, along_z: bool, k: i32, s: f64) -> f64 {
        let first = self.roads.before(along_z, s);
        let (from, to) = (self.roads.line(!along_z, first), self.roads.line(!along_z, first + 1));
        let (j, cross) = if to - s < s - from { (first + 1, to) } else { (first, from) };
        let away = (s - cross).abs();
        // both roads meet at one height: each bends to it on the way there
        let mine = self.base(along_z, k, cross);
        let level = (mine + self.base(!along_z, j, self.roads.line(along_z, k))) / 2.0;
        let y = self.base(along_z, k, s) + (level - mine) * (1.0 - smooth(10.0, 190.0, away)) + self.crest(along_z, k, s);
        level + (y - level) * smooth(9.0, 45.0, away)
    }
}

fn smooth(from: f64, to: f64, x: f64) -> f64 {
    let t = ((x - from) / (to - from)).clamp(0.0, 1.0);
    t * t * (3.0 - 2.0 * t)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn roads_go_on_without_a_step() {
        let mut hills = |x: i32, z: i32| 80 + ((x as f64 / 60.0).sin() * 25.0 + (z as f64 / 45.0).cos() * 20.0) as i32;
        let mut laid = Laid { roads: Roads { seed: 12345 }, sea: 63, land: &mut hills };
        for along_z in [true, false] {
            let (mut c, mut h) = (laid.roads.centre(along_z, 0, 0.0), laid.height(along_z, 0, 0.0));
            for s in 1..3000 {
                let (c2, h2) = (laid.roads.centre(along_z, 0, s as f64), laid.height(along_z, 0, s as f64));
                assert!((c2 - c).abs() < 1.6 && (h2 - h).abs() < 0.75, "at {s}: {c} to {c2}, {h} to {h2}");
                (c, h) = (c2, h2);
            }
        }
    }

    #[test]
    fn crossing_roads_meet_at_one_height() {
        let mut slope = |x: i32, z: i32| 90 + (x + z) / 40;
        let mut laid = Laid { roads: Roads { seed: -7 }, sea: 63, land: &mut slope };
        for (k, j) in [(0, 0), (-1, 2), (3, -2)] {
            let (x, z) = (laid.roads.line(true, k), laid.roads.line(false, j));
            assert!((laid.height(true, k, z) - laid.height(false, j, x)).abs() < 1e-6);
            assert_eq!((laid.roads.centre(true, k, z), laid.roads.centre(false, j, x)), (x, z));
        }
    }

    #[test]
    fn draws_like_java() {
        let mut r = JavaRandom::new(42); // new Random(42).nextInt(10): 0, 3, 8
        assert_eq!([r.below(10), r.below(10), r.below(10)], [0, 3, 8]);
    }
}
