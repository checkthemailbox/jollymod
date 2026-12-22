//! Builds the roads (src/roads.rs) as the world generates, and parks a car here and there. Both are structures, the road
//! one that starts in every chunk a road runs through: RoadFeature of the Fabric version. It builds asphalt with lines,
//! grass shoulders and slopes cut into or heaped against the land, lamps, bridges over water and dips, and tunnels.
use crate::roads::{HALF, Laid, Roads};
use mod_api::{BlockKey, BlockMetadata, BlockState, BoundingBox, Compound, FoundStructure, GenerationContext, HeightmapType, PieceContext, Registrar, StructureError, StructurePiece, StructureType, Tag};
use std::sync::Arc;

const SHOULDER: f64 = 7.0;
const SIDE: f64 = 22.0;
const HEADROOM: i32 = 7;

#[derive(Clone, Copy, Debug)]
struct Blocks {
    asphalt: BlockKey,
    grass_slope: BlockKey,
    smooth_stone: BlockKey,
    gravel: BlockKey,
    stone_bricks: BlockKey,
    dirt: BlockKey,
    stone: BlockKey,
    air: BlockKey,
    fence: BlockKey,
    lantern: BlockKey,
    sea_lantern: BlockKey,
    bedrock: BlockKey,
    water: BlockKey,
    lava: BlockKey,
    /// Ground that carries plants.
    soil: [BlockKey; 6],
}

pub fn register(r: &mut dyn Registrar) {
    let mut key = |name: &str| r.block_key(name);
    let blocks = Blocks {
        asphalt: key("jollymod:asphalt"),
        grass_slope: key("jollymod:grass_slope"),
        smooth_stone: key("minecraft:smooth_stone"),
        gravel: key("minecraft:gravel"),
        stone_bricks: key("minecraft:stone_bricks"),
        dirt: key("minecraft:dirt"),
        stone: key("minecraft:stone"),
        air: key("minecraft:air"),
        fence: key("minecraft:dark_oak_fence"),
        lantern: key("minecraft:lantern"),
        sea_lantern: key("minecraft:sea_lantern"),
        bedrock: key("minecraft:bedrock"),
        water: key("minecraft:water"),
        lava: key("minecraft:lava"),
        soil: ["dirt", "grass_block", "podzol", "mycelium", "coarse_dirt", "rooted_dirt"].map(|n| key(&format!("minecraft:{n}"))),
    };
    r.register_structure_type("road", Road { blocks });
    r.register_structure_type("parked_car", ParkedCar);
}

struct Road {
    blocks: Blocks,
}

/// One road's part of a chunk: which one it is, and how high it lies and whether it is in a tunnel at each s of the chunk.
#[derive(Clone, Debug)]
struct Stretch {
    k: i32,
    /// In thousandths of a block.
    heights: Vec<i32>,
    tunnel: Vec<i32>,
}

#[derive(Debug)]
struct Piece {
    blocks: Blocks,
    seed: i64,
    corner: [i32; 2],
    /// The road along z and the one along x.
    stretches: [Option<Stretch>; 2],
}

impl StructureType for Road {
    fn find_generation_point(&self, cx: &mut dyn GenerationContext) -> Option<FoundStructure> {
        let roads = Roads { seed: cx.seed() };
        let corner = [cx.chunk().x * 16, cx.chunk().z * 16];
        let [x, z] = corner.map(|c| c as f64 + 8.0);
        let sea = cx.sea_level();
        let mut land = |x: i32, z: i32| cx.base_height(x, z, HeightmapType::WorldSurfaceWg);
        let mut laid = Laid { roads, sea, land: &mut land };
        let stretches = [true, false].map(|along_z| {
            let k = roads.nearest(along_z, x, z);
            if roads.across(along_z, k, x, z).abs() >= SIDE + 13.0 {
                return None;
            }
            let places = (0..16).map(|i| corner[along_z as usize] as f64 + i as f64 + 0.5);
            let heights = places.clone().map(|s| (laid.height(along_z, k, s) * 1000.0).round() as i32).collect();
            Some(Stretch { k, heights, tunnel: places.map(|s| laid.tunnel(along_z, k, s) as i32).collect() })
        });
        let y = stretches.iter().flatten().next()?.heights[8] / 1000;
        Some(FoundStructure { position: [corner[0] + 8, y, corner[1] + 8], pieces: vec![Arc::new(Piece { blocks: self.blocks, seed: roads.seed, corner, stretches })] })
    }

    fn load_piece(&self, _: &dyn BlockMetadata, tag: &Compound) -> Result<Arc<dyn StructurePiece>, StructureError> {
        let missing = |what: &str| StructureError(format!("a road piece without its {what}"));
        let ints = |key: &str| match tag.get(&key.into()) {
            Some(Tag::IntArray(v)) => Some(v.to_vec()),
            _ => None,
        };
        let Some(Tag::Long(seed)) = tag.get(&"seed".into()) else { return Err(missing("seed")) };
        let corner = ints("corner").and_then(|c| c.try_into().ok()).ok_or(missing("corner"))?;
        let stretch = |name: &str| {
            let v = ints(name).filter(|v| v.len() == 33)?;
            Some(Stretch { k: v[0], heights: v[1..17].to_vec(), tunnel: v[17..].to_vec() })
        };
        Ok(Arc::new(Piece { blocks: self.blocks, seed: *seed, corner, stretches: [stretch("along_z"), stretch("along_x")] }))
    }
}

impl StructurePiece for Piece {
    fn bounding_box(&self) -> BoundingBox {
        let [x, z] = self.corner;
        BoundingBox::new([x, -60, z], [x + 15, 300, z + 15])
    }

    fn add_additional_save_data(&self, tag: &mut Compound) {
        tag.insert("seed".into(), Tag::Long(self.seed));
        tag.insert("corner".into(), Tag::IntArray(self.corner.to_vec()));
        for (name, stretch) in ["along_z", "along_x"].into_iter().zip(&self.stretches) {
            if let Some(s) = stretch {
                tag.insert(name.into(), Tag::IntArray([&[s.k][..], &s.heights, &s.tunnel].concat()));
            }
        }
    }

    fn post_process(&self, cx: &mut dyn PieceContext) -> Result<(), StructureError> {
        let roads = Roads { seed: self.seed };
        for x in self.corner[0]..self.corner[0] + 16 {
            for z in self.corner[1]..self.corner[1] + 16 {
                let (mx, mz) = (x as f64 + 0.5, z as f64 + 0.5);
                let [a, b] = [0, 1].map(|i| self.stretches[i].as_ref().map_or(99.0, |s| roads.across(i == 0, s.k, mx, mz)));
                let along_z = a.abs() <= b.abs();
                let d = if along_z { a } else { b };
                let Some(stretch) = self.stretches[!along_z as usize].as_ref().filter(|_| d.abs() <= SIDE) else { continue };
                let s = if along_z { z } else { x };
                let i = (s - self.corner[along_z as usize]) as usize;
                let wide = 1f64.hypot(roads.lean(along_z, stretch.k, s as f64 + 0.5));
                let other = a.abs().max(b.abs());
                let column = Column {
                    b: &self.blocks,
                    x,
                    z,
                    d,
                    left: d * wide - 0.5,
                    edge: (HALF - 0.5) * wide,
                    s,
                    height: stretch.heights[i] as f64 / 1000.0,
                    along_z,
                    crossing: other < 8.0,
                    tunnel: stretch.tunnel[i] != 0 && other > SIDE,
                };
                column.build(cx);
            }
        }
        Ok(())
    }
}

/// One column of blocks on or beside a road.
struct Column<'a> {
    b: &'a Blocks,
    x: i32,
    z: i32,
    /// From the middle of the road, straight across it.
    d: f64,
    /// From the middle of the road to the block's side of smaller x (or z), straight along x (or z), and to the white line.
    left: f64,
    edge: f64,
    s: i32,
    height: f64,
    along_z: bool,
    crossing: bool,
    tunnel: bool,
}

/// The block the surface at a height lies in, and how many eighths of it are filled.
fn eighths(height: f64) -> (i32, i32) {
    let all = (height * 8.0).round() as i32;
    let y = (all - 1).div_euclid(8);
    (y, all - y * 8)
}

impl Column<'_> {
    fn put(&self, cx: &mut dyn PieceContext, y: i32, state: BlockState) {
        let at = [self.x, y, self.z];
        if cx.block(at).is_some_and(|there| there.block() != self.b.bedrock) {
            cx.set_block(at, state);
        }
    }

    fn fill(&self, cx: &mut dyn PieceContext, y: i32, block: BlockKey) {
        let state = cx.state(block);
        self.put(cx, y, state);
    }

    fn build(&self, cx: &mut dyn PieceContext) {
        let b = self.b;
        let away = self.d.abs();
        let (y, layers) = eighths(self.height);
        // the first free block above solid ground, and above ground or water
        let (Some(ground), Some(top)) = (cx.height(HeightmapType::OceanFloorWg, self.x, self.z), cx.height(HeightmapType::WorldSurfaceWg, self.x, self.z)) else { return };
        let bridge = !self.tunnel && (top > ground || ground < y - 6);
        let mut land = cx.block([self.x, ground - 1, self.z]).unwrap_or(cx.state(b.stone));
        let grass = b.soil.contains(&land.block());
        if cx.is_air(land) || [b.water, b.lava].contains(&land.block()) {
            land = cx.state(b.stone);
        }
        if away < HALF || away < SHOULDER && bridge {
            let asphalt = away < HALF;
            let under = if bridge { b.smooth_stone } else { b.gravel };
            if asphalt {
                let state = cx.state_with(b.asphalt, &[("layers", &layers.to_string()), ("line", self.line())]);
                self.put(cx, y, state);
            } else {
                self.fill(cx, y, b.smooth_stone);
            }
            self.fill(cx, y - 1, under);
            let railing = bridge && away >= SHOULDER - 1.2;
            if bridge {
                self.fill(cx, y - 2, under);
                if self.s.rem_euclid(24) < 2 && away < 5.5 && away > 3.0 {
                    for h in ground - 1..=y - 3 {
                        self.fill(cx, h, b.stone_bricks);
                    }
                }
                if railing {
                    self.fill(cx, y + 1, b.stone_bricks);
                }
            } else {
                for h in ground..=y - 2 {
                    self.fill(cx, h, b.dirt);
                }
            }
            self.clear(cx, y + 1 + railing as i32, if self.tunnel { y + HEADROOM - 1 } else { top.max(y + HEADROOM) });
            if self.tunnel {
                self.roof(cx, y, away);
            }
            return;
        }
        if self.tunnel {
            if away < SHOULDER {
                for h in y - 1..y + HEADROOM {
                    self.fill(cx, h, b.stone_bricks);
                }
                self.roof(cx, y, away);
            }
            return;
        }
        if bridge {
            return;
        }
        // beside the road: level for a bit, then the land may rise or fall away only so fast
        let over = (away - SHOULDER).max(0.0);
        let wanted = (ground as f64).clamp(self.height - over * 0.5, self.height + over * 0.75 + over * over * 0.05);
        if over > 0.0 && wanted == ground as f64 {
            return;
        }
        let (y, layers) = eighths(wanted);
        for h in ground.min(y - 1)..y {
            let state = if h == y - 1 && !grass { land } else { cx.state(b.dirt) };
            self.put(cx, h, state);
        }
        self.clear(cx, y + 1, top.max(y + 1));
        let state = if grass {
            cx.state_with(b.grass_slope, &[("layers", &layers.to_string())])
        } else if layers >= 4 {
            land
        } else {
            cx.state(b.air)
        };
        self.put(cx, y, state);
        if self.s.rem_euclid(40) == if self.d > 0.0 { 0 } else { 20 } && (5.6..6.6).contains(&away) && !self.crossing {
            // a lamp every 20 blocks, on alternating sides
            for h in 1..=4 {
                self.fill(cx, y + h, b.fence);
            }
            self.fill(cx, y + 5, b.lantern);
        }
    }

    /// Each line is one block wide in every row.
    fn line(&self) -> &'static str {
        let one = |from: f64| self.left <= from && self.left > from - 1.0;
        match (self.crossing, self.along_z) {
            (true, _) => "none",
            (_, z) if one(0.0) && self.s.rem_euclid(6) < 3 => if z { "yellow_z" } else { "yellow_x" },
            (_, z) if one(self.edge) || one(-self.edge) => if z { "white_z" } else { "white_x" },
            _ => "none",
        }
    }

    fn roof(&self, cx: &mut dyn PieceContext, y: i32, away: f64) {
        self.fill(cx, y + HEADROOM, if away < 1.0 && self.s.rem_euclid(10) == 0 { self.b.sea_lantern } else { self.b.stone_bricks });
    }

    /// Makes room, and walls off any water or lava beside or above it: it would run onto the road.
    fn clear(&self, cx: &mut dyn PieceContext, from: i32, to: i32) {
        let (air, stone) = (cx.state(self.b.air), cx.state(self.b.stone));
        for h in from..=to {
            let at = [self.x, h, self.z];
            if cx.block(at).is_some_and(|there| !cx.is_air(there)) {
                self.put(cx, h, air);
            }
            for [dx, dy, dz] in [[1, 0, 0], [-1, 0, 0], [0, 0, 1], [0, 0, -1], [0, 1, 0]] {
                let next = [at[0] + dx, at[1] + dy, at[2] + dz];
                if (dy == 0 || h == to) && cx.block(next).is_some_and(|there| [self.b.water, self.b.lava].contains(&there.block())) {
                    cx.set_block(next, stone);
                }
            }
        }
    }
}

/// A car somebody left in the wild.
struct ParkedCar;

#[derive(Debug)]
struct ParkingSpot([i32; 3]);

impl StructureType for ParkedCar {
    fn find_generation_point(&self, cx: &mut dyn GenerationContext) -> Option<FoundStructure> {
        let (x, z) = (cx.chunk().x * 16 + 4 + cx.random().next_int_bound(8), cx.chunk().z * 16 + 4 + cx.random().next_int_bound(8));
        let y = cx.base_height(x, z, HeightmapType::WorldSurfaceWg);
        let dry = cx.base_height(x, z, HeightmapType::OceanFloorWg) == y;
        dry.then(|| FoundStructure { position: [x, y, z], pieces: vec![Arc::new(ParkingSpot([x, y, z]))] })
    }

    fn load_piece(&self, _: &dyn BlockMetadata, tag: &Compound) -> Result<Arc<dyn StructurePiece>, StructureError> {
        match tag.get(&"at".into()) {
            Some(Tag::IntArray(v)) if v.len() == 3 => Ok(Arc::new(ParkingSpot([v[0], v[1], v[2]]))),
            _ => Err(StructureError("a parked car without its place".into())),
        }
    }
}

impl StructurePiece for ParkingSpot {
    fn bounding_box(&self) -> BoundingBox {
        BoundingBox::new(self.0, self.0)
    }

    fn add_additional_save_data(&self, tag: &mut Compound) {
        tag.insert("at".into(), Tag::IntArray(self.0.to_vec()));
    }

    fn post_process(&self, cx: &mut dyn PieceContext) -> Result<(), StructureError> {
        let [x, _, z] = self.0;
        let Some(y) = cx.height(HeightmapType::WorldSurfaceWg, x, z) else { return Ok(()) };
        let yaw = cx.random().next_float() * 360.0;
        let place = [x as f64 + 0.5, y as f64 + 0.2, z as f64 + 0.5].map(|v: f64| Tag::Double(v.to_bits())).to_vec();
        cx.entity([("id".into(), Tag::String(crate::car::ID.into())), ("Pos".into(), Tag::List(place)), ("Rotation".into(), Tag::List([yaw, 0.0].map(|v: f32| Tag::Float(v.to_bits())).to_vec()))].into());
        Ok(())
    }
}
