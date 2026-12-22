//! Draws the mod's mobs and cars. A renderer cannot ask the game anything, so a modifier, which runs just before it with
//! the client at hand, leaves what the server synced (src/sync.rs) in `SEEN`.
use crate::boxes::Model;
use crate::math::{Mat, Turns, wrap};
use crate::pose::{self, Kind, Move, Now};
use crate::rig::Rig;
use crate::sync::{ACT, Act, CAR, CarState, LOOK};
use crate::{car, car_client, car_mesh, driver, files, view};
use mod_api::{ItemDisplayContext, LightLayer, RenderLevelStage, RenderLevelStageEvent, WorldDepth, WorldQuad, ItemStack, SpecialModelPart, SpecialModelRenderer, Tag, BlockEntityDrawContext, ClientHost, EntityRef, EntityRenderState, EntityRenderStateModifier, EntityRenderStateValues, EntityRenderer, Holder, Identifier, LivingRenderState, RenderAssets, RenderTypeRef};
use std::collections::HashMap;
use std::f32::consts::{FRAC_PI_2, PI, TAU};
use std::sync::{Arc, Mutex, OnceLock, RwLock};

/// What is known of an entity in view, and what a client keeps for its looks.
#[derive(Clone, Copy, Default)]
struct Seen {
    /// Squared, in blocks.
    away: f64,
    at: [f64; 3],
    act: Act,
    /// The number of the act that is playing, and the age at which it began.
    playing: i32,
    act_since: f32,
    hurt_since: f32,
    hurt: bool,
    /// Sits in something.
    rides: bool,
    /// Where they sit, if that is a car.
    rider: Option<driver::Rider>,
    /// A player with the phone in the right hand.
    phone: bool,
    mechanic: bool,
    /// A tame Jabba was told to stay.
    sits: bool,
    /// A duck without its graphics card.
    bare: bool,
    look: i32,
    car: Option<CarState>,
    /// The same a tick ago, and how far the picture is between the two.
    before: Option<CarState>,
    partial: f32,
    /// A car's wheels (radians), and where it was and at which age when they were last turned.
    spin: f32,
    rolled: Option<([f64; 3], f32)>,
}

impl Seen {
    /// The car between two ticks.
    fn car_now(&self) -> Option<CarState> {
        self.car_at(self.partial)
    }

    fn car_at(&self, partial: f32) -> Option<CarState> {
        let mut c = self.car.filter(|c| c.kind >= 0)?;
        if let Some(b) = self.before {
            let turn = |from: f32, to: f32| from + wrap(to - from) * partial;
            (c.flip, c.nose, c.steer, c.ride) = (turn(b.flip, c.flip), turn(b.nose, c.nose), turn(b.steer, c.steer), b.ride + (c.ride - b.ride) * partial);
        }
        Some(c)
    }
}

fn seen() -> &'static Mutex<HashMap<u32, Seen>> {
    static SEEN: OnceLock<Mutex<HashMap<u32, Seen>>> = OnceLock::new();
    SEEN.get_or_init(Default::default)
}

/// What Jabbas hold in their right and left hands and wear on their eyes, by entity.
fn gear() -> &'static Mutex<HashMap<u32, [Option<ItemStack>; 3]>> {
    static GEAR: OnceLock<Mutex<HashMap<u32, [Option<ItemStack>; 3]>>> = OnceLock::new();
    GEAR.get_or_init(Default::default)
}

/// The car with this id between two ticks, if it is in view.
pub fn car_at(id: u32, partial: f32) -> Option<CarState> {
    seen().lock().unwrap().get(&id)?.car_at(partial)
}

/// Where somebody sits, if that is in a car.
pub fn rider_of(id: u32) -> Option<driver::Rider> {
    seen().lock().unwrap().get(&id)?.rider
}

struct Watch;

impl EntityRenderStateModifier for Watch {
    fn modify(&self, host: &dyn ClientHost, entity: EntityRef, _values: &mut EntityRenderStateValues) -> Result<(), String> {
        let camera = host.camera();
        let rider = camera.as_ref().and_then(|c| driver::rider(host, entity, c.partial_tick));
        let mut all = seen().lock().unwrap();
        if all.len() > 1024 {
            all.clear(); // entities long gone; the ones in view come straight back
        }
        let s = all.entry(entity.id()).or_default();
        s.rides = entity.vehicle(host).is_some();
        s.rider = rider;
        if let Some(r) = s.rider.as_mut().filter(|_| s.phone) {
            r.hands[1] = None;
        }
        s.mechanic = entity.custom_name(host).ok().flatten().is_some_and(|n| n.plain() == crate::roadside::MECHANIC);
        if let Some(camera) = camera {
            s.partial = camera.partial_tick;
            s.at = entity.position_at(host, camera.partial_tick).unwrap_or(camera.position);
            s.away = (0..3).map(|k| (s.at[k] - camera.position[k]).powi(2)).sum();
        }
        Ok(())
    }
}

/// The skins as textures, by name. Made on the first tick, once the client can hold them.
fn skins() -> &'static RwLock<HashMap<&'static str, RenderTypeRef>> {
    static SKINS: OnceLock<RwLock<HashMap<&'static str, RenderTypeRef>>> = OnceLock::new();
    SKINS.get_or_init(Default::default)
}

fn skin(name: &str) -> Option<RenderTypeRef> {
    skins().read().unwrap().get(name).copied()
}

pub fn make_skins(host: &mut dyn ClientHost) {
    if !skins().read().unwrap().is_empty() {
        return;
    }
    let mut made = HashMap::new();
    for &(name, width, height, pixels) in files::SKINS {
        let id = Identifier::parse(&format!("jollymod:skin/{name}")).unwrap();
        if host.create_dynamic_texture(&id, width, height, pixels).is_ok() {
            made.insert(name, host.render_assets().entity_cutout(&id));
        }
    }
    *skins().write().unwrap() = made;
}

/// The skins' handles and the baked parts, after a load of the resources.
pub fn reload(assets: &dyn RenderAssets) {
    car_mesh::resolve(assets);
    for (name, handle) in skins().write().unwrap().iter_mut() {
        *handle = assets.entity_cutout(&Identifier::parse(&format!("jollymod:skin/{name}")).unwrap());
    }
}

/// How its body moves, and what the client remembers of it.
fn now(entity: &EntityRenderState, living: &LivingRenderState, heavy: f32, boss: bool) -> (Now, Seen) {
    let mut all = seen().lock().unwrap();
    let s = all.entry(entity.id).or_default();
    if living.has_red_overlay && !s.hurt {
        s.hurt_since = entity.age;
    }
    s.hurt = living.has_red_overlay;
    if s.playing != s.act.count {
        (s.playing, s.act_since) = (s.act.count, entity.age);
    }
    let act = Move::ALL.get(s.act.what as usize).copied().unwrap_or(Move::None);
    let dying = living.death_time > 0.0;
    let now = Now {
        walk: living.walk_animation_pos / (1.0 + heavy * 0.8),
        go: (living.walk_animation_speed * 1.6).min(1.0),
        age: entity.age,
        head_yaw: wrap(living.y_rot).clamp(-55.0, 55.0).to_radians(),
        head_pitch: living.x_rot.clamp(-35.0, 35.0).to_radians(),
        heavy,
        act,
        time: ((entity.age - s.act_since) / act.ticks(boss) as f32).clamp(0.0, 1.0),
        flinch: if s.hurt && !dying { (1.0 - (entity.age - s.hurt_since) / 10.0).clamp(0.0, 1.0) * (1.0 - heavy * 0.6) } else { 0.0 },
        death: (living.death_time / 16.0).min(1.0),
    };
    (now, *s)
}

/// Reads what the server synced about the entities in view, and forgets those that are gone.
pub fn tick(host: &mut dyn ClientHost) {
    let mut all = seen().lock().unwrap();
    all.retain(|&id, _| host.entity(id).is_some());
    gear().lock().unwrap().retain(|id, _| all.contains_key(id));
    for (&id, s) in all.iter_mut() {
        let holder = Holder::Entity(id);
        s.act = ACT.get_existing(host, holder).ok().flatten().unwrap_or_default();
        s.look = LOOK.get_existing(host, holder).ok().flatten().unwrap_or(0);
        s.bare = crate::animals::HAS_CARD.get_existing(host, holder).ok().flatten() == Some(false);
        s.sits = crate::jabba::STATE.get_existing(host, holder).ok().flatten().is_some_and(|j| j.sits);
        // for a player's Jabba only: the others have none
        let has = crate::jabba::PACK.get_existing(host, holder).ok().flatten().unwrap_or_default();
        let worn = |slot: usize| has.get(slot)?.as_ref().map(|(item, _)| item.as_stack().clone());
        let goggles = worn(0).filter(|s| s.item().id(host) == "jollymod:jabba_goggles");
        gear().lock().unwrap().insert(id, [worn(crate::jabba::WEAPON), worn(crate::jabba::TOOL), goggles]);
        let player = host.entity(id).filter(|_| s.rider.is_some()).and_then(|e| e.known_uuid(host));
        s.phone = player.and_then(|p| crate::phone::server::OUT.get_existing(host, Holder::Player(p)).ok().flatten()) == Some(true);
        let mut car = CAR.get_existing(host, holder).ok().flatten();
        if let Some(c) = &mut car {
            c.flip -= car_client::lean(id); // sliding makes it lean outwards
        }
        s.before = s.car.or(car);
        s.car = car;
    }
}

/// A creature of the dimensions: a skinned mesh, and a second one for the parts that glow.
struct Creature {
    near: Rig,
    far: Rig,
    glow: Rig,
    skin: &'static str,
    kind: Kind,
    heavy: f32,
    /// Lit a little by its own crystals: it lives where no other light is.
    shimmers: bool,
}

/// From this many blocks on the simpler mesh does.
const FAR: f64 = 18.0;

impl EntityRenderer for Creature {
    fn submit(&self, entity: &EntityRenderState, draw: &mut dyn BlockEntityDrawContext) -> Result<(), String> {
        let (Some(living), Some(skin), Some(white)) = (&entity.living, skin(self.skin), skin("white")) else { return Ok(()) };
        let (now, seen) = now(entity, living, self.heavy, self.heavy > 0.0);
        draw.push();
        draw.rotate_about([0.0, 1.0, 0.0], -living.body_rot, [0.0; 3]);
        let bob = match self.kind {
            Kind::Floating => 0.22 + (now.age * 0.08).sin() * 0.08,
            Kind::Biped => -(now.walk * 0.62).sin().abs() * 0.05 * now.go,
            _ => 0.0,
        };
        draw.translate([0.0, bob + pose::leap(&now), 0.0]);
        if now.death > 0.0 {
            // people fall on their face, beasts and crawlers on their side or back
            let people = matches!(self.kind, Kind::Biped | Kind::Floating);
            draw.rotate_about(if people { [1.0, 0.0, 0.0] } else { [0.0, 0.0, 1.0] }, now.death * now.death * 88.0, [0.0; 3]);
        }
        draw.scale([living.scale * living.age_scale; 3]);
        if self.shimmers {
            draw.set_light(draw.light() & 0xFF | (draw.light() >> 8 & 0xFF).max(13 * 16) << 8);
        }
        let bones = self.near.matrices(&pose::pose(self.kind, self.near.bones(), &now));
        let away = FAR * (1.0 + self.heavy as f64);
        let mesh = if seen.away > away * away { &self.far } else { &self.near };
        mesh.draw(draw, skin, &bones, seen.hurt);
        draw.unlit(true);
        self.glow.draw(draw, white, &bones, false);
        draw.unlit(false);
        draw.pop();
        Ok(())
    }
}

struct Jabba {
    near: Rig,
    far: Rig,
    /// He wears the cap of his job.
    works: bool,
}

impl EntityRenderer for Jabba {
    fn submit(&self, entity: &EntityRenderState, draw: &mut dyn BlockEntityDrawContext) -> Result<(), String> {
        let (Some(living), Some(skin)) = (&entity.living, skin("jabba")) else { return Ok(()) };
        let (mut now, seen) = now(entity, living, 0.0, false);
        now.go = living.walk_animation_speed.min(1.0);
        let death = (living.death_time / 18.0).min(1.0);
        // he moves like a slug: bunches up, then shoots forward long and flat; dead, he melts into a puddle
        let stretch = (now.walk * 0.9).sin() * 0.16 * now.go;
        let breath = (now.age * 0.09).sin() * 0.012 * (1.0 - now.go);
        let wide = (1.0 - stretch * 0.5 + breath) * (1.0 + death * 0.35);
        let size = living.scale * if living.is_baby { 0.45 } else { 1.0 };
        draw.push();
        draw.rotate_about([0.0, 1.0, 0.0], -living.body_rot, [0.0; 3]);
        draw.translate([0.0, 0.0, stretch * 0.6 * size]);
        draw.scale([size * wide, size * (1.0 - stretch * 0.6 + breath) * (1.0 - death * 0.75), size * (1.0 + stretch) * (1.0 + death * 0.2)]);
        let spit = if now.act == Move::None { 0.0 } else { now.time };
        let bones = self.near.matrices(&pose::jabba(self.near.bones(), &now, spit, seen.sits));
        (if seen.away > 256.0 { &self.far } else { &self.near }).draw(draw, skin, &bones, seen.hurt);
        if let Some([weapon, tool, goggles]) = gear().lock().unwrap().get(&entity.id) {
            const HEAD: usize = 2;
            // the middles of his hands in the mesh, and which bones they hang on
            let hands = [(weapon, 4, [-0.6, 0.7, 0.82], ItemDisplayContext::ThirdPersonRightHand), (tool, 6, [0.63, 0.56, 0.78], ItemDisplayContext::ThirdPersonLeftHand)];
            for (item, bone, hand, display) in hands {
                let Some(item) = item else { continue };
                draw.push();
                apply(draw, &bones[bone]);
                draw.translate(hand);
                draw.rotate_about([0.0, 1.0, 0.0], 180.0, [0.0; 3]); // items are made for models that face the other way
                draw.rotate_about([1.0, 0.0, 0.0], -25.0, [0.0; 3]);
                draw.scale([1.2; 3]);
                draw.item(item, display, None, 0);
                draw.pop();
            }
            if let Some(goggles) = goggles {
                draw.push();
                apply(draw, &bones[HEAD]);
                draw.translate([0.02, 1.33, 0.5]);
                draw.item(goggles, ItemDisplayContext::None, None, 0);
                draw.pop();
            }
        }
        if let Some(cap) = self.works.then(|| Model::named(if seen.mechanic { "cap_mechanic" } else { "cap_attendant" })).flatten() {
            const HEAD: usize = 2;
            let ([x, y, z], wide) = self.near.top(HEAD);
            draw.push();
            apply(draw, &bones[HEAD]);
            draw.translate([x, y - 0.14, z + 0.04]); // sits down on the dome of his head
            draw.rotate_about([0.0, 1.0, 0.0], 180.0, [0.0; 3]);
            draw.rotate_about([1.0, 0.0, 0.0], -8.0, [0.0; 3]); // tipped back a little, the brim up
            draw.scale([(wide * 1.05).clamp(0.9, 1.3); 3]);
            cap.rest().draw(draw, seen.hurt);
            draw.pop();
        }
        draw.pop();
        Ok(())
    }
}

/// Krampus: his mesh is too fine to pose corner by corner, so every bone carries a baked piece of it.
struct Krampus;

impl EntityRenderer for Krampus {
    fn submit(&self, entity: &EntityRenderState, draw: &mut dyn BlockEntityDrawContext) -> Result<(), String> {
        let Some(living) = &entity.living else { return Ok(()) };
        let (now, seen) = now(entity, living, 0.0, false);
        let (turns, lift) = pose::krampus(&now, living.walk_animation_speed > 0.7);
        draw.push();
        // in your face the server says which way he looks; his body's own turn would follow his step towards you
        let yaw = if seen.act.what == 2 { entity.yaw } else { living.body_rot };
        draw.rotate_about([0.0, 1.0, 0.0], -yaw, [0.0; 3]);
        draw.translate([0.0, lift, 0.0]);
        if now.death > 0.0 {
            draw.rotate_about([1.0, 0.0, 0.0], now.death * 88.0, [0.0; 3]);
        }
        let mut bones: Vec<Mat> = Vec::new();
        for (i, (parent, [x, y, z])) in car_mesh::krampus_bones().iter().copied().enumerate() {
            let above = usize::try_from(parent).map_or(Mat::ONE, |p| bones[p]);
            bones.push(above.translate(x, y, z).mul(&turns.0[i]).translate(-x, -y, -z));
            if let Some(model) = car_mesh::baked(&format!("krampus/{i}")) {
                draw.push();
                apply(draw, &bones[i]);
                draw.model(model, 0xFFFF_FFFF).map_err(|e| format!("{e:?}"))?;
                draw.pop();
            }
        }
        if let Some(head) = bones.get(2) {
            apply(draw, head); // his glowing eyes move with his head
            draw.unlit(true);
            for [x, y, z] in [[0.327, 2.168, 0.578], [0.21, 2.16, 0.61]] {
                let at = [x * 16.0, y * 16.0, z * 16.0 + 0.2f32];
                draw.cube(at.map(|v| v - 0.35), at.map(|v| v + 0.35), [Some(mod_api::CubeFace::new("jollymod:entity/white")); 6], 0xFF3010);
            }
            draw.unlit(false);
        }
        draw.pop();
        Ok(())
    }
}

/// Puts a turn and a move on the pose.
fn apply(draw: &mut dyn BlockEntityDrawContext, m: &Mat) {
    let r = &m.0;
    draw.translate([r[0][3], r[1][3], r[2][3]]);
    // about z, then y, then x
    let y = (-r[2][0]).clamp(-1.0, 1.0).asin();
    let (z, x) = (r[1][0].atan2(r[0][0]), r[2][1].atan2(r[2][2]));
    for (axis, angle) in [([0.0, 0.0, 1.0], z), ([0.0, 1.0, 0.0], y), ([1.0, 0.0, 0.0], x)] {
        draw.rotate_about(axis, angle.to_degrees(), [0.0; 3]);
    }
}

/// A mob made of boxes in Blender.
struct Boxes {
    model: &'static Model,
    size: f32,
}

impl EntityRenderer for Boxes {
    fn submit(&self, entity: &EntityRenderState, draw: &mut dyn BlockEntityDrawContext) -> Result<(), String> {
        let Some(living) = &entity.living else { return Ok(()) };
        let (now, seen) = now(entity, living, 0.0, false);
        let mut pose = self.model.rest();
        if self.model.animations.is_empty() {
            let stride = if self.size == 1.0 { 0.8 } else { 1.0 };
            let swing = (living.walk_animation_pos * 0.6662).cos() * 1.4 * stride * living.walk_animation_speed;
            for (name, by) in [("leg_l", swing), ("leg_r", -swing), ("arm_l", -swing * 0.7), ("arm_r", swing * 0.7)] {
                if let Some(part) = pose.part(name) {
                    part[3] = by;
                }
            }
            if seen.bare {
                pose.hidden.push("gpu");
            }
            for (i, fan) in ["gpu_fan0", "gpu_fan1", "gpu_fan2"].iter().enumerate() {
                if let Some(part) = pose.part(fan) {
                    part[4] = entity.age * 0.9 + i as f32; // they spin
                }
            }
        } else {
            pose.animate("idle", entity.age, 1.0);
            let cycle = living.walk_animation_pos * 0.6662 / TAU;
            pose.animate("walk", cycle * self.model.frames("walk") as f32, (living.walk_animation_speed * 2.5).min(1.0));
            if now.act != Move::None {
                let edge = (now.time.min(1.0 - now.time) * 5.0).clamp(0.0, 1.0); // blends in and out of the walk
                pose.animate("attack", now.time * self.model.frames("attack").saturating_sub(1) as f32, edge);
            }
        }
        if let Some(head) = pose.part("head") {
            head[4] -= now.head_yaw;
            head[3] -= now.head_pitch;
        }
        draw.push();
        draw.rotate_about([0.0, 1.0, 0.0], 180.0 - living.body_rot, [0.0; 3]);
        if living.death_time > 0.0 {
            draw.rotate_about([0.0, 0.0, 1.0], (living.death_time / 20.0 * 1.6).sqrt().min(1.0) * 90.0, [0.0; 3]);
        }
        draw.scale([self.size * living.scale * living.age_scale; 3]);
        pose.draw(draw, seen.hurt);
        draw.pop();
        Ok(())
    }
}

struct Cars;

/// How far a car's steering wheel leans back, and how many times further it turns than the wheels.
pub const TILT: f32 = 22.0;
/// Which way the gear lever leans in each gear, in radians (to the right, backwards): R, N, 1 to 5 in an H.
const SHIFT: [[f32; 2]; 7] = [[0.3, 0.3], [0.0, 0.0], [-0.3, -0.3], [-0.3, 0.3], [0.0, -0.3], [0.0, 0.3], [0.3, -0.3]];
const BODY: usize = car::PARTS;

/// How a part moves on top of the pose of the car.
fn part_pose(mesh: &car_mesh::Car, p: usize, c: &CarState, spin: f32) -> Mat {
    let rolls = car::is_wheel(p);
    let loose = p < car::PARTS && car::loose(c.lost, p);
    let steers = p == car::WHEEL_FL || p == car::WHEEL_FR || p == BODY + 3 || p == BODY + 4;
    let shake = 0.04 * (spin * 1.7).sin(); // what hangs loose rattles while the car rolls
    let [x, y, z] = mesh.pivots[p];
    let mut m = Mat::ONE.translate(x, y, z);
    if steers {
        m = m.y(c.steer.to_radians());
    }
    if loose {
        let left = if (p - car::WHEEL_FL.min(p)) % 2 == 0 { 1.0 } else { -1.0 };
        m = match p {
            car::HOOD => m.x(0.32 + shake), // it hangs on its hinge at the windscreen, the trunk lid at the back window
            car::TRUNK => m.x(-0.3 - shake),
            car::DOOR_L => m.y(-0.35 - shake * 2.0),
            car::DOOR_R => m.y(0.35 + shake * 2.0),
            car::MIRROR_L => m.z(0.5 + shake),
            car::MIRROR_R => m.z(-0.5 - shake),
            car::TRIM => {
                let [x, y, z] = mesh.centres[p];
                m.translate(x, y, z).z(0.1 + shake).translate(-x, -y, -z)
            }
            _ => m.z(if rolls { left * 0.16 } else { 0.07 + shake * 0.3 }), // a bent axle; a bumper hanging down on one side
        };
    }
    if rolls {
        m = m.x(-spin); // the model's front is -z, so rolling forwards turns the wheels backwards about x
    }
    if p == BODY + 2 {
        m = m.x(-TILT.to_radians()).z((c.steer * 3.0).to_radians()).x(TILT.to_radians());
    }
    if p == BODY + 1 {
        let [right, back] = SHIFT[(c.gear + 1).clamp(0, 6) as usize];
        m = m.x(back).z(-right);
    }
    m.translate(-x, -y, -z)
}

/// Whether a part is there to see.
fn shown(lost: i32, p: usize) -> bool {
    let open = lost | lost >> car::PARTS;
    match p {
        _ if p == BODY + 5 => car::gone(open, car::HOOD), // what is under the hood and the trunk lid
        _ if p == BODY + 6 => car::gone(open, car::TRUNK),
        _ => p >= car::PARTS || !car::gone(lost, p),
    }
}

/// The windows of the cars. As a part of the model they would hide everybody inside who is drawn after the car.
pub fn windows(host: &dyn ClientHost, event: &mut RenderLevelStageEvent<'_>) {
    if event.stage != RenderLevelStage::AfterTranslucentBlocks {
        return;
    }
    let all = seen().lock().unwrap();
    for (&id, s) in all.iter().filter(|(_, s)| s.away < 128.0 * 128.0) {
        let (Some(c), Some(entity)) = (s.car_now(), host.entity(id)) else { continue };
        let partial = event.view.partial_tick;
        let (Some(at), Some(yaw)) = (entity.position_at(host, partial), view::yaw(host, entity, partial)) else { continue };
        let name = car::KINDS[c.kind as usize % car::KINDS.len()].id;
        let Some(mesh) = car_mesh::car(&if s.away > 64.0 { format!("{name}_far") } else { name.to_string() }) else { continue };
        let body = Mat::ONE.y(-yaw.to_radians()).mul(&driver::body(&c)).y(PI);
        let poses: Vec<Mat> = (0..mesh.pivots.len()).map(|p| body.mul(&part_pose(mesh, p, &c, s.spin))).collect();
        if s.away < 64.0 {
            shine(host, event, mesh, &c, at, &poses);
        }
        if car::gone(c.lost, car::GLASS) {
            continue;
        }
        let panes = mesh.glass(c.lost).filter(|&(p, ..)| shown(c.lost, p));
        let quads: Vec<WorldQuad> = panes
            .map(|(p, corners, [r, g, b])| {
                let corners = corners.map(|v| poses[p].point(v)).map(|v| std::array::from_fn(|k| at[k] + v[k] as f64));
                WorldQuad::new(corners, 0x5000_0000 | r << 16 | g << 8 | b, WorldDepth::Tested)
            })
            .collect();
        let _ = event.draw.quads(&quads); // too much glass in view: this car looks open
    }
}

/// What paint and chrome mirror at the edges, and the glint of the sun: it changes with the view, so it is laid over the
/// baked colours of a car that is close.
fn shine(host: &dyn ClientHost, event: &mut RenderLevelStageEvent<'_>, mesh: &car_mesh::Car, c: &CarState, at: [f64; 3], poses: &[Mat]) {
    const SUN: [f32; 3] = [0.3536, 0.8587, 0.3708];
    /// The most faces of one car: a view takes 4096 in all.
    const MOST: usize = 1000;
    let dot = |a: [f32; 3], b: [f32; 3]| (0..3).map(|k| a[k] * b[k]).sum::<f32>();
    let Some(level) = host.local_player().and_then(|p| p.entity().level(host)) else { return };
    let spot = [at[0], at[1] + 1.0, at[2]].map(|v| v.floor() as i32);
    let sky = (level.brightness(host, LightLayer::Sky, spot).unwrap_or(15) - level.get_sky_darken(host).unwrap_or(0)).max(0) as f32 / 15.0;
    let light = sky.max(level.brightness(host, LightLayer::Block, spot).unwrap_or(0) as f32 / 15.0);
    let from: [f32; 3] = std::array::from_fn(|k| (event.view.camera[k] - at[k]) as f32);
    let shown: Vec<bool> = (0..poses.len()).map(|p| shown(c.lost, p) && !(p < car::PARTS && car::loose(c.lost, p))).collect();
    let mut quads: Vec<(u32, WorldQuad)> = Vec::new();
    for (p, corners, normal, gloss) in mesh.glossy().filter(|q| shown[q.0]) {
        let m = &poses[p].0;
        let n: [f32; 3] = std::array::from_fn(|r| dot([m[r][0], m[r][1], m[r][2]], normal));
        let v = poses[p].point(corners[0]);
        let eye: [f32; 3] = std::array::from_fn(|k| from[k] - v[k]);
        let far = dot(eye, eye).sqrt().max(0.01);
        let eye = eye.map(|e| e / far);
        let d = dot(n, eye);
        if d <= 0.0 {
            continue;
        }
        let mirror = gloss * 0.62 * (1.0 - d.min(1.0)).powi(4);
        let glint = (2.0 * d * dot(n, SUN) - dot(eye, SUN) - 0.8).max(0.0);
        let sun = (gloss * glint * glint * 13.75 * sky).min(1.0);
        let alpha = ((mirror + sun) * light).min(1.0);
        if alpha < 0.08 {
            continue;
        }
        let up = ((2.0 * d * n[1] - eye[1]) * 2.5 + 0.4).clamp(0.0, 1.0);
        let mixed = |sky: f32, sun_colour: f32| ((sky * mirror + sun_colour * sun) / (mirror + sun)) as u32;
        let rgb = mixed(70.0 + 130.0 * up, 255.0) << 16 | mixed(72.0 + 148.0 * up, 250.0) << 8 | mixed(76.0 + 172.0 * up, 235.0);
        let alpha = (alpha * 255.0) as u32;
        // a hair in front of the paint
        let place = corners.map(|v| poses[p].point(v)).map(|v| std::array::from_fn(|k| at[k] + (v[k] + n[k] * 0.003) as f64));
        quads.push((alpha, WorldQuad::new(place, alpha << 24 | rgb, WorldDepth::Tested)));
    }
    quads.sort_by_key(|q| std::cmp::Reverse(q.0));
    let quads: Vec<WorldQuad> = quads.into_iter().take(MOST).map(|q| q.1).collect();
    let _ = event.draw.quads(&quads); // no room left in this view: this car is only as shiny as its colours
}

impl EntityRenderer for Cars {
    fn submit(&self, entity: &EntityRenderState, draw: &mut dyn BlockEntityDrawContext) -> Result<(), String> {
        // a car is turned by the server, and the body of a mob that stands would not follow
        let yaw = entity.yaw;
        let (c, spin, away) = {
            let mut all = seen().lock().unwrap();
            let s = all.entry(entity.id).or_default();
            let Some(c) = s.car_now() else { return Ok(()) };
            if let Some((from, _)) = s.rolled {
                let forwards = (s.at[0] - from[0]) * -(yaw.to_radians().sin() as f64) + (s.at[2] - from[2]) * yaw.to_radians().cos() as f64;
                if forwards.abs() < 5.0 {
                    s.spin = (s.spin + forwards as f32 / 0.34) % (TAU * 100.0);
                }
            }
            s.rolled = Some((s.at, entity.age));
            (c, s.spin, s.away)
        };
        let kind = &car::KINDS[c.kind as usize % car::KINDS.len()];
        let name = if away > 64.0 { format!("{}_far", kind.id) } else { kind.id.to_string() };
        let Some(mesh) = car_mesh::car(&name) else { return Err(format!("no mesh for {name}")) };
        draw.push();
        draw.rotate_about([0.0, 1.0, 0.0], -yaw, [0.0; 3]);
        draw.translate([0.0, 0.7 + c.ride + car::lift(c.flip, c.nose), 0.0]);
        draw.rotate_about([1.0, 0.0, 0.0], -c.nose, [0.0; 3]);
        draw.rotate_about([0.0, 0.0, 1.0], c.flip, [0.0; 3]);
        draw.translate([0.0, -0.7, 0.0]);
        draw.rotate_about([0.0, 1.0, 0.0], 180.0, [0.0; 3]); // the Blender model's front is -z
        for kind in ["", "g"] {
            draw.unlit(kind == "g");
            for p in (0..mesh.pivots.len()).filter(|&p| shown(c.lost, p)) {
                let dented = if p < car::PARTS && car::loose(c.lost, p) { car_mesh::baked(&format!("{name}/{p}{kind}d")) } else { None };
                let Some(model) = dented.or_else(|| car_mesh::baked(&format!("{name}/{p}{kind}"))) else { continue };
                draw.push();
                apply(draw, &part_pose(mesh, p, &c, spin));
                let drawn = draw.model(model, 0xFFFF_FFFF);
                draw.pop();
                drawn.map_err(|e| format!("{e:?}"))?;
            }
        }
        draw.unlit(false);
        if c.police > 0 {
            draw.push();
            police(draw, mesh, c.police > 1, entity.age);
            draw.pop();
        }
        draw.rotate_about([0.0, 1.0, 0.0], 180.0, [0.0; 3]);
        driver::arms(entity.id, &c, draw);
        draw.pop();
        Ok(())
    }
}

/// A car as an item: its own model, shrunk to about a block.
pub struct CarItem;

impl SpecialModelRenderer for CarItem {
    fn extract(&self, _host: &dyn ClientHost, _stack: &ItemStack, config: &Tag) -> Result<Vec<SpecialModelPart>, String> {
        let Tag::Compound(config) = config else { return Err("no car named".into()) };
        let Some(Tag::String(kind)) = config.get(&"car".into()) else { return Err("no car named".into()) };
        let name = format!("{}_far", kind.to_string_lossy());
        let mesh = car_mesh::car(&name).ok_or_else(|| format!("no mesh for {name}"))?;
        let s = 0.95 / mesh.length();
        // centred in the item's block, and turned round: the Blender model's front is -z
        let place = [-s, 0.0, 0.0, 0.5, 0.0, s, 0.0, 0.3, 0.0, 0.0, -s, 0.5];
        let shown = ["", "g", "t"].into_iter().flat_map(|kind| (0..mesh.pivots.len()).filter(|&p| p != BODY + 5 && p != BODY + 6).map(move |p| (p, kind)));
        let parts = shown.map(|(p, kind)| format!("{name}/{p}{kind}")).filter(|part| crate::files::PARTS.contains(&part.as_str()));
        Ok(parts.map(|part| SpecialModelPart::new(format!("jollymod:parts/{part}")).with_transform(place)).collect())
    }
}

/// The models of the graphics card: itself and its fans.
pub const GPU: [&str; 4] = ["gpu/card", "gpu/fan0", "gpu/fan1", "gpu/fan2"];

/// The Radeon as an item, its fans spinning.
pub struct GpuItem;

impl SpecialModelRenderer for GpuItem {
    fn extract(&self, _host: &dyn ClientHost, _stack: &ItemStack, _config: &Tag) -> Result<Vec<SpecialModelPart>, String> {
        let turn = (crate::clock::millis() % 3_600_000) as f32 / 1000.0 * 18.0 % TAU; // about 3 turns a second
        let place = |i: usize| match i {
            0 => Mat::ONE,
            _ => {
                let along = crate::gpu::FANS[i - 1];
                Mat::ONE.translate(along, 0.0, 0.5).y(turn + i as f32).translate(-along, 0.0, -0.5)
            }
        };
        let part = |(i, name): (usize, &&str)| {
            let m = place(i).0;
            SpecialModelPart::new(format!("jollymod:{name}")).with_transform(std::array::from_fn(|k| m[k / 4][k % 4])).with_tints(crate::gpu::COLOURS.to_vec())
        };
        Ok(GPU.iter().enumerate().map(part).collect())
    }
}

/// The bar of lights on the roof of a police car.
fn police(draw: &mut dyn BlockEntityDrawContext, mesh: &car_mesh::Car, on: bool, age: f32) {
    let (roof, at) = mesh.roof();
    let white = Some(mod_api::CubeFace::new("jollymod:entity/white"));
    draw.translate([0.0, roof, at]);
    draw.cube([-6.0, 0.0, -1.5], [6.0, 0.5, 1.5], [white; 6], 0x202020);
    let red = age as i32 / 5 % 2 == 0;
    for (from, to, lit, bright, dark) in [(-6.0, -0.5, red, 0xFF2020, 0x601010), (0.5, 6.0, !red, 0x3060FF, 0x102060)] {
        draw.unlit(on && lit);
        draw.cube([from, 0.5, -1.2], [to, 2.0, 1.2], [white; 6], if on && lit { bright } else { dark });
    }
    draw.unlit(false);
}

/// A villager at the wheel: a tall head with a nose, an outfit or a police uniform with a cap.
struct Motorist;

impl EntityRenderer for Motorist {
    fn submit(&self, entity: &EntityRenderState, draw: &mut dyn BlockEntityDrawContext) -> Result<(), String> {
        let Some(living) = &entity.living else { return Ok(()) };
        let (now, seen) = now(entity, living, 0.0, false);
        let look = seen.look.clamp(0, 4);
        let Some(skin) = skin(["motorist_0", "motorist_1", "motorist_2", "motorist_3", "motorist_4"][look as usize]) else { return Ok(()) };
        let sits = seen.rides;
        let swing = (living.walk_animation_pos * 0.6662).cos() * 1.4 * living.walk_animation_speed;
        draw.push();
        if let Some(rider) = &seen.rider {
            apply(draw, &rider.place);
        }
        draw.rotate_about([0.0, 1.0, 0.0], 180.0 - if seen.rider.is_some() { 0.0 } else { living.body_rot }, [0.0; 3]);
        draw.scale([-0.9375, -0.9375, 0.9375]); // the model hangs head down, as the game's own do
        draw.translate([0.0, -1.501, 0.0]);
        let mut turns = Turns::new(6);
        turns.y(0, now.head_yaw).x(0, now.head_pitch);
        let (leg, arm) = if sits { (-FRAC_PI_2 * 0.9, -1.1) } else { (swing, -swing * 0.7) };
        turns.x(2, arm).x(3, if sits { arm } else { -arm });
        turns.x(4, leg).x(5, if sits { leg } else { -leg });
        let tall = if !sits { 1.0 } else if look == 3 { 0.72 } else { 0.8 }; // a villager's tall head has to fit under the roof
        let shoulder = if sits { 3.2 } else { 5.0 }; // or an elbow sticks out of the door
        // bone, pivot, corner, size, place on the texture
        type Box = (usize, [f32; 3], [f32; 3], [f32; 3], [f32; 2]);
        let boxes: [Box; 9] = [
            (0, [0.0; 3], [-4.0, -10.0, -4.0], [8.0, 10.0, 8.0], [0.0, 0.0]),
            (0, [0.0; 3], [-1.0, -3.0, -6.0], [2.0, 4.0, 2.0], [24.0, 0.0]),
            (0, [0.0; 3], [-4.5, -11.0, -4.5], [9.0, 4.0, 9.0], [64.0, 0.0]),
            (0, [0.0; 3], [-4.5, -7.6, -7.5], [9.0, 1.0, 3.0], [64.0, 14.0]),
            (1, [0.0; 3], [-4.0, 0.0, -3.0], [8.0, 12.0, 6.0], [16.0, 20.0]),
            (2, [-shoulder, 2.0, 0.0], [-3.0, -2.0, -2.0], [4.0, 12.0, 4.0], [44.0, 22.0]),
            (3, [shoulder, 2.0, 0.0], [-1.0, -2.0, -2.0], [4.0, 12.0, 4.0], [44.0, 22.0]),
            (4, [-1.9, 12.0, 0.0], [-2.0, 0.0, -2.0], [4.0, 12.0, 4.0], [0.0, 22.0]),
            (5, [1.9, 12.0, 0.0], [-2.0, 0.0, -2.0], [4.0, 12.0, 4.0], [0.0, 22.0]),
        ];
        for (i, (bone, pivot, from, size, uv)) in boxes.into_iter().enumerate() {
            if (i == 2 || i == 3) && look != 3 {
                continue; // the cap is the police's
            }
            draw.push();
            // bone 2 is the right arm, 3 the left one
            let hand = seen.rider.filter(|_| bone == 2 || bone == 3).and_then(|r| r.hands[3 - bone]);
            if let Some(hand) = hand {
                let (at, [x, y]) = driver::reach(hand, if bone == 2 { 1.0 } else { -1.0 }, false, 1.0);
                draw.translate(at.map(|p| p / 16.0));
                apply(draw, &Mat::ONE.y(y).x(x));
            } else {
                draw.translate(pivot.map(|p| p / 16.0));
                apply(draw, &turns.0[bone]);
            }
            if bone == 0 {
                draw.scale([1.0, tall, 1.0]);
            }
            textured_box(draw, skin, from, size, uv, if seen.hurt { 0xFF8080 } else { 0xFFFFFF });
            draw.pop();
        }
        draw.pop();
        Ok(())
    }
}

/// A box laid out on a 128 by 64 texture as the game's own models are, in pixels.
fn textured_box(draw: &mut dyn BlockEntityDrawContext, skin: RenderTypeRef, from: [f32; 3], size: [f32; 3], uv: [f32; 2], tint: u32) {
    let ([x0, y0, z0], [w, h, d], [u, v]) = (from.map(|f| f / 16.0), size, uv);
    let [x1, y1, z1] = [x0 + w / 16.0, y0 + h / 16.0, z0 + d / 16.0];
    // corners from the top left round to the bottom left as the texture shows them, and the texture's rectangle
    let faces = [
        ([[x0, y0, z0], [x1, y0, z0], [x1, y1, z0], [x0, y1, z0]], [u + d, v + d, w, h]),
        ([[x1, y0, z1], [x0, y0, z1], [x0, y1, z1], [x1, y1, z1]], [u + d * 2.0 + w, v + d, w, h]),
        ([[x0, y0, z1], [x0, y0, z0], [x0, y1, z0], [x0, y1, z1]], [u, v + d, d, h]),
        ([[x1, y0, z0], [x1, y0, z1], [x1, y1, z1], [x1, y1, z0]], [u + d + w, v + d, d, h]),
        ([[x0, y0, z1], [x1, y0, z1], [x1, y0, z0], [x0, y0, z0]], [u + d, v, w, d]),
        ([[x0, y1, z0], [x1, y1, z0], [x1, y1, z1], [x0, y1, z1]], [u + d + w, v, w, d]),
    ];
    for (c, [u, v, w, h]) in faces {
        let (u0, v0, u1, v1) = (u / 128.0, v / 64.0, (u + w) / 128.0, (v + h) / 64.0);
        draw.textured_quad(skin, [c[0], c[3], c[2], c[1]], [[u0, v0], [u0, v1], [u1, v1], [u1, v0]], tint);
    }
}

/// Santa's sleigh and its reindeer.
struct Sleigh(&'static Model);

impl EntityRenderer for Sleigh {
    fn submit(&self, entity: &EntityRenderState, draw: &mut dyn BlockEntityDrawContext) -> Result<(), String> {
        let Some(living) = &entity.living else { return Ok(()) };
        let mut pose = self.0.rest();
        pose.animate("fly", entity.age, 1.0);
        draw.push();
        draw.rotate_about([0.0, 1.0, 0.0], 180.0 - living.body_rot, [0.0; 3]);
        draw.scale([2.2; 3]); // so that it reads from the ground
        // lit by its own lanterns, against the night sky
        draw.set_light(draw.light() & 0xFF00 | (draw.light() & 0xFF).max(12 * 16));
        pose.draw(draw, false);
        draw.pop();
        Ok(())
    }
}

/// src/nuke.rs's, about 33 blocks tall.
struct Falling(Vec<[([f32; 3], [f32; 2]); 3]>);

impl EntityRenderer for Falling {
    fn submit(&self, entity: &EntityRenderState, draw: &mut dyn BlockEntityDrawContext) -> Result<(), String> {
        let Some(skin) = skin("nuke") else { return Ok(()) };
        let spin = entity.age * 0.6;
        draw.push();
        draw.rotate_about([0.0, 1.0, 0.0], spin, [0.0; 3]);
        draw.rotate_about([0.0, 0.0, 1.0], (spin * 0.05).sin() * 4.0, [0.0; 3]); // a slow wobble on the way down
        draw.scale([10.0; 3]);
        draw.set_light(0xF0F0);
        for [a, b, c] in &self.0 {
            draw.textured_quad(skin, [a.0, b.0, c.0, c.0], [a.1, b.1, c.1, c.1], 0xFFFFFF);
        }
        draw.pop();
        Ok(())
    }
}

/// Every renderer by the entity it draws.
pub fn renderers() -> Vec<(String, Arc<dyn EntityRenderer>)> {
    let rigs: HashMap<&str, &[u8]> = files::RIGS.iter().copied().collect();
    let rig = |name: &str| Rig::read(rigs[name]);
    let mut out: Vec<(String, Arc<dyn EntityRenderer>)> = Vec::new();
    for (name, _) in files::RIGS.iter().filter(|(n, _)| rigs.contains_key(format!("{n}_glow").as_str())) {
        let skin = match *name {
            "flayed_one" | "flesh_crawler" | "bone_hog" | "great_maw" => "skin_flesh",
            "bark_walker" | "thorn_stalker" | "elder_root" => "skin_bark",
            "crystal_golem" | "crystal_spider" | "crystal_titan" | "glow_beetle" => "skin_rock",
            "hollow_knight" | "frozen_king" | "ash_knight" | "lord_of_ash" => "skin_iron",
            _ => "skin_fur",
        };
        let kind = match *name {
            "ash_wraith" => Kind::Floating,
            "frost_wolf" | "snow_elk" | "bone_hog" | "lantern_deer" | "cinder_ram" => Kind::FourLegs,
            "flesh_crawler" | "great_maw" | "thorn_stalker" | "crystal_spider" | "glow_beetle" => Kind::ManyLegs,
            _ => Kind::Biped,
        };
        let creature = Creature {
            near: rig(name),
            far: rig(&format!("{name}_far")),
            glow: rig(&format!("{name}_glow")),
            skin,
            kind,
            heavy: if crate::mobs::BOSSES.contains(name) { 1.0 } else { 0.0 },
            shimmers: name.starts_with("crystal") || *name == "glow_beetle",
        };
        out.push((format!("jollymod:{name}"), Arc::new(creature)));
    }
    for name in ["jabba", "jabba_worker"] {
        out.push((format!("jollymod:{name}"), Arc::new(Jabba { near: rig("jabba"), far: rig("jabba_far"), works: name == "jabba_worker" })));
    }
    for (name, model) in crate::box_models::MODELS.iter().filter(|(n, _)| !n.starts_with("cap_") && *n != "santa_sleigh") {
        out.push((format!("jollymod:{name}"), Arc::new(Boxes { model, size: if *name == "elf" { 0.75 } else { 1.0 } })));
    }
    if let Some((name, model)) = crate::box_models::MODELS.iter().find(|m| m.0 == "santa_sleigh") {
        out.push((format!("jollymod:{name}"), Arc::new(Sleigh(model))));
    }
    out.push((crate::nuke::ID.into(), Arc::new(Falling(crate::nuke::mesh()))));
    out.push(("jollymod:krampus".into(), Arc::new(Krampus)));
    out.push(("jollymod:car".into(), Arc::new(Cars)));
    out.push(("jollymod:motorist".into(), Arc::new(Motorist)));
    out
}

/// The entities whose synced data the renderers need.
pub fn watch() -> Arc<dyn EntityRenderStateModifier> {
    Arc::new(Watch)
}
