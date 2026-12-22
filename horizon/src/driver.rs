//! Whoever sits in a car leans with it, in their own seat, and the driver's hands turn the wheel: on every player's model, on
//! the villagers, and in your own view (DriverArms, CarTilt and RiderLeanMixin of the Fabric version).
use crate::math::{Mat, wrap};
use crate::sync::CarState;
use crate::{car, car_mesh, phone, render, view};
use mod_api::{BlockEntityDrawContext, CameraPoseEvent, ClientHost, EntityRef, LivingModelPosedEvent, ModelPart, PartPose};
use std::f32::consts::PI;
use std::sync::Mutex;
use std::sync::atomic::{AtomicU32, Ordering::Relaxed};

/// Each car's seats: to the left, up, forwards, in blocks. The game sits everybody in the same places in every car
/// (gen_content.py), so riders are drawn moved from there.
const SEATS: [&[[f32; 3]]; 8] = [
    &[[0.3438, 0.1875, -0.1875], [-0.3438, 0.1875, -0.1875], [0.3438, 0.1875, -0.75], [-0.3438, 0.1875, -0.75]],
    &[[0.3438, 0.1562, -0.4375], [-0.3438, 0.1562, -0.4375], [0.3438, 0.1562, -1.0], [-0.3438, 0.1562, -1.0]],
    &[[0.4062, 0.4062, 0.4375], [-0.4062, 0.4062, 0.4375], [0.4688, 0.4062, -0.375], [-0.4688, 0.4062, -0.375]],
    &[[0.3438, 0.1875, -0.375], [-0.3438, 0.1875, -0.375], [0.3438, 0.1875, -0.875], [-0.3438, 0.1875, -0.875]],
    &[[0.3438, 0.1562, -0.5625], [-0.3438, 0.1562, -0.5625]],
    &[[0.3438, 0.25, -0.0625], [-0.3438, 0.25, -0.0625], [0.3438, 0.25, -0.875], [-0.3438, 0.25, -0.875]],
    &[[0.375, 0.0938, -0.125], [-0.375, 0.0938, -0.125]],
    &[[0.375, 0.0938, -0.25], [-0.375, 0.0938, -0.25]],
];
/// How far a rider's feet are below the seat.
const FEET: f32 = 0.6;
/// The size a player's model is drawn at, and how far down its arm (in pixels) the hand closes.
const SCALE: f32 = 0.9375;
const PALM: f32 = 9.0;
/// Your own arms are drawn thinner in your own view, or they would hide the dashboard.
const VIEW: f32 = 0.6;

/// Somebody in a car, as they are drawn.
#[derive(Clone, Copy)]
pub struct Rider {
    /// From the frame of somebody who looks along the car's front, with the origin at the feet, to the world's axes with the
    /// origin where the game has the rider.
    pub place: Mat,
    /// Where the car points, in degrees.
    pub yaw: f32,
    /// The left hand's and the right hand's place on the steering wheel, for a driver whose hands are free.
    pub hands: [Option<[f32; 3]>; 2],
}

/// How the body of a car leans and lifts, in the frame of a car that points along z.
pub fn body(c: &CarState) -> Mat {
    let up = Mat::ONE.translate(0.0, 0.7 + c.ride + car::lift(c.flip, c.nose), 0.0);
    up.x(-c.nose.to_radians()).z(c.flip.to_radians()).translate(0.0, -0.7, 0.0)
}

fn feet(kind: usize, place: usize) -> [f32; 3] {
    let seats = SEATS[kind % SEATS.len()];
    let [x, y, z] = seats[place.min(seats.len() - 1)];
    [x, y - FEET, z]
}

/// `off` is where the game has the rider's feet, from the car.
fn place(c: &CarState, yaw: f32, seat: usize, off: [f32; 3]) -> Mat {
    let [x, y, z] = feet(c.kind as usize, seat);
    Mat::ONE.translate(-off[0], -off[1], -off[2]).y(-yaw.to_radians()).mul(&body(c)).translate(x, y, z)
}

/// Whoever sits in a car that is in view.
pub fn rider(host: &dyn ClientHost, entity: EntityRef, partial: f32) -> Option<Rider> {
    let car = entity.vehicle(host)?;
    let c = render::car_at(car.id(), partial)?;
    let yaw = view::yaw(host, car, partial)?;
    let (at, from) = (entity.position_at(host, partial)?, car.position_at(host, partial)?);
    let seat = car.passengers(host)?.iter().position(|&p| p == entity)?;
    let free = seat == 0 && host.living(entity).and_then(|l| l.item_use_remaining(host)).unwrap_or(0) <= 0;
    let hands = [-1.0, 1.0].map(|side| if free { hand(&c, side) } else { None });
    Some(Rider { place: place(&c, yaw, seat, std::array::from_fn(|k| (at[k] - from[k]) as f32)), yaw, hands })
}

/// Where a hand is on the wheel (side: -1 left, 1 right), in the pixels of the driver's own model (y down, x to the left).
fn hand(c: &CarState, side: f32) -> Option<[f32; 3]> {
    let kind = c.kind as usize % SEATS.len();
    let [px, py, pz] = car_mesh::car(car::KINDS[kind].id)?.pivots[car::PARTS + 2];
    let turned = Mat::ONE.x(-render::TILT.to_radians()).z((c.steer * 3.0).to_radians());
    let [gx, gy, gz] = turned.point([side * 2.95 / 16.0, 0.03, 0.0]);
    let [sx, sy, sz] = feet(kind, 0);
    Some([-(gx + px + sx), 1.501 * SCALE - (gy + py - sy), gz + pz + sz].map(|v| v * 16.0 / SCALE))
}

/// Points an arm at its place on the wheel, and moves it so that the palm is right there: its joint, in pixels, and its turns
/// about x and y.
pub fn reach(hand: [f32; 3], side: f32, slim: bool, wide: f32) -> ([f32; 3], [f32; 2]) {
    let middle = side * if slim { -0.5 } else { -1.0 } * wide; // the arm's middle is that far from its joint
    let to = [hand[0] - (side * -5.0 + middle), hand[1] - 2.0, hand[2]];
    let far = to.iter().map(|v| v * v).sum::<f32>().sqrt().max(1e-3);
    let turn = [-(to[1] / far).clamp(-1.0, 1.0).acos(), (-to[0]).atan2(-to[2])];
    let palm = Mat::ONE.y(turn[1]).x(turn[0]).point([middle, PALM, 0.0]);
    (std::array::from_fn(|k| hand[k] - palm[k]), turn)
}

/// The frame a player's model is made in (y down, in blocks), from one with the origin at the feet and the front along z.
fn model() -> Mat {
    Mat::ONE.y(PI).mul(&Mat([[-SCALE, 0.0, 0.0, 0.0], [0.0, -SCALE, 0.0, 0.0], [0.0, 0.0, SCALE, 0.0]])).translate(0.0, -1.501, 0.0)
}

fn unmodel() -> Mat {
    let s = 1.0 / SCALE;
    Mat::ONE.translate(0.0, 1.501, 0.0).mul(&Mat([[-s, 0.0, 0.0, 0.0], [0.0, -s, 0.0, 0.0], [0.0, 0.0, s, 0.0]])).y(-PI)
}

fn moved(by: &Mat, mut p: PartPose) -> PartPose {
    let m = by.mul(&Mat::ONE.translate(p.x / 16.0, p.y / 16.0, p.z / 16.0).z(p.z_rot).y(p.y_rot).x(p.x_rot)).0;
    (p.x, p.y, p.z) = (m[0][3] * 16.0, m[1][3] * 16.0, m[2][3] * 16.0);
    (p.x_rot, p.y_rot, p.z_rot) = (m[2][1].atan2(m[2][2]), (-m[2][0]).clamp(-1.0, 1.0).asin(), m[1][0].atan2(m[0][0]));
    p
}

/// Puts a player's model, and what it wears, into the seat.
pub fn pose(event: &mut LivingModelPosedEvent<'_>) {
    if !event.layer.starts_with("minecraft:player") {
        return;
    }
    let (Some(living), Some(rider)) = (&event.entity.living, render::rider_of(event.entity.id)) else { return };
    // the game turns the model by the body's own angle, which lags behind the car's
    let by = unmodel().y((living.body_rot).to_radians()).mul(&rider.place).mul(&model());
    let slim = event.layer.starts_with("minecraft:player_slim");
    for name in ["head", "body", "right_arm", "left_arm", "right_leg", "left_leg", "left_wing", "right_wing"] {
        let Some(mut p) = event.model.pose_by_name(name) else { continue };
        if name == "head" {
            p.y_rot += wrap(living.body_rot - rider.yaw).to_radians();
        }
        let side = if name == "right_arm" { 1 } else { 0 };
        if let Some(hand) = rider.hands[side].filter(|_| name.ends_with("_arm")) {
            let (at, turn) = reach(hand, side as f32 * 2.0 - 1.0, slim, 1.0);
            ([p.x, p.y, p.z], [p.x_rot, p.y_rot, p.z_rot]) = (at, [turn[0], turn[1], 0.0]);
        }
        event.model.set_pose_by_name(name, moved(&by, p));
    }
}

/// The car whose wheel the player's own hands are drawn on in this frame, or 0.
static AT_WHEEL: AtomicU32 = AtomicU32::new(0);
/// The player's own two arms (left, right), the picture they wear, and whether they are the slim ones.
static ARMS: Mutex<Option<([ModelPart; 2], String, bool)>> = Mutex::new(None);
static ROLL: Mutex<f32> = Mutex::new(0.0);

pub fn at_wheel() -> bool {
    AT_WHEEL.load(Relaxed) != 0
}

/// The renderers cannot ask for the player's skin, so it is kept for them.
pub fn tick(host: &mut dyn ClientHost) {
    let Some((sprite, slim)) = host.local_player_arm_skin().map(|(s, slim)| (s.to_string(), slim)).filter(|_| view::car(host).is_some()) else { return };
    let mut arms = ARMS.lock().unwrap();
    if arms.as_ref().is_some_and(|a| a.1 == sprite && a.2 == slim) {
        return;
    }
    let body = host.bake_layer(if slim { "minecraft:player_slim#main" } else { "minecraft:player#main" });
    *arms = body.and_then(|b| Some(([b.get_child("left_arm")?.clone(), b.get_child("right_arm")?.clone()], sprite, slim)));
}

/// Your own arms, drawn at the pose of the car (its front towards +z).
pub fn arms(car: u32, c: &CarState, draw: &mut dyn BlockEntityDrawContext) {
    if AT_WHEEL.load(Relaxed) != car {
        return;
    }
    let mut arms = ARMS.lock().unwrap();
    let Some((both, sprite, slim)) = arms.as_mut() else { return };
    let [x, y, z] = feet(c.kind as usize, 0);
    draw.push();
    draw.translate([x, y, z]);
    draw.rotate_about([0.0, 1.0, 0.0], 180.0, [0.0; 3]);
    draw.scale([-SCALE, -SCALE, SCALE]);
    draw.translate([0.0, -1.501, 0.0]);
    for (arm, side) in both.iter_mut().zip([-1.0, 1.0]) {
        let Some(hand) = hand(c, side).filter(|_| side < 0.0 || !phone::hides_hand()) else { continue };
        let (at, turn) = reach(hand, side, *slim, VIEW); // the palm stays on the wheel
        ([arm.x, arm.y, arm.z], [arm.x_rot, arm.y_rot, arm.z_rot]) = (at, [turn[0], turn[1], 0.0]);
        (arm.x_scale, arm.z_scale) = (VIEW, VIEW);
        draw.model_part(arm, sprite, 0xFFFFFF);
    }
    draw.pop();
}

/// The view out of a car leans with it, from the eyes of whoever sits in that seat.
pub fn camera(host: &dyn ClientHost, event: &mut CameraPoseEvent<'_>) {
    *ROLL.lock().unwrap() = 0.0;
    AT_WHEEL.store(0, Relaxed);
    let Some((me, car)) = host.local_player().map(|p| p.entity()).zip(view::car(host)) else { return };
    if !host.camera_type().is_first_person() || host.camera_entity().is_some_and(|c| c != me) {
        return;
    }
    let (Some(r), Some(at), Some(c)) = (rider(host, me, event.partial), me.position_at(host, event.partial), render::car_at(car.id(), event.partial)) else { return };
    if r.hands[0].is_some() && me.is_invisible(host) != Some(true) {
        AT_WHEEL.store(car.id(), Relaxed);
    }
    let eyes = r.place.point([0.0, (event.position[1] - at[1]) as f32, 0.0]);
    *event.position = std::array::from_fn(|k| at[k] + eyes[k] as f64);
    let turn = Mat::ONE.y(-r.yaw.to_radians()).x(-c.nose.to_radians()).z(c.flip.to_radians()).y(r.yaw.to_radians());
    let (yaw, pitch, roll) = leaned(&turn, event.yaw, event.pitch);
    // the look itself goes on where it was: whole turns must not jump
    (event.yaw, event.pitch) = (event.yaw + wrap(yaw - event.yaw), pitch);
    *ROLL.lock().unwrap() = roll;
}

pub fn roll() -> f32 {
    *ROLL.lock().unwrap()
}

/// A view turned by a car: its new yaw, pitch and roll, in degrees.
fn leaned(turn: &Mat, yaw: f32, pitch: f32) -> (f32, f32, f32) {
    // ahead, up and to the right of a view
    let axes = |yaw: f32, pitch: f32| {
        let m = Mat::ONE.y(-yaw.to_radians()).x(pitch.to_radians());
        [m.point([0.0, 0.0, 1.0]), m.point([0.0, 1.0, 0.0]), m.point([-1.0, 0.0, 0.0])]
    };
    let [ahead, up, _] = axes(yaw, pitch).map(|v| turn.point(v));
    let (yaw, pitch) = ((-ahead[0]).atan2(ahead[2]).to_degrees(), -ahead[1].clamp(-1.0, 1.0).asin().to_degrees());
    let [_, level, right] = axes(yaw, pitch);
    let dot = |a: [f32; 3], b: [f32; 3]| (0..3).map(|k| a[k] * b[k]).sum::<f32>();
    (yaw, pitch, dot(up, right).atan2(dot(up, level)).to_degrees())
}

#[cfg(test)]
mod tests {
    use super::*;

    fn near(a: [f32; 3], b: [f32; 3]) -> bool {
        (0..3).all(|k| (a[k] - b[k]).abs() < 0.01)
    }

    #[test]
    fn the_palm_lands_on_the_wheel() {
        let c = CarState { kind: 3, steer: 20.0, ..CarState::NEW };
        for side in [-1.0, 1.0] {
            let hand = hand(&c, side).unwrap();
            assert!(hand[2] < 0.0 && hand[0] * side < 0.0, "in front, on its own side: {hand:?}");
            let (at, turn) = reach(hand, side, false, 1.0);
            let palm = Mat::ONE.translate(at[0], at[1], at[2]).y(turn[1]).x(turn[0]).point([-side, PALM, 0.0]);
            assert!(near(palm, hand), "{palm:?} {hand:?}");
        }
    }

    #[test]
    fn a_rider_sits_in_the_seat_of_the_car() {
        let mut c = CarState { kind: 0, ..CarState::NEW };
        let off = [0.36, -0.4, -0.25];
        let p = place(&c, 0.0, 0, off).point([0.0; 3]);
        assert!(near(p, [0.3438 - 0.36, 0.1875 - 0.6 + 0.4, -0.1875 + 0.25]), "{p:?}");
        c.flip = 180.0; // on the roof, heads hang down
        let m = place(&c, 0.0, 0, off);
        assert!(m.point([0.0, 1.0, 0.0])[1] < m.point([0.0; 3])[1]);
        assert!(near(unmodel().mul(&model()).point([0.3, 0.2, 0.1]), [0.3, 0.2, 0.1]));
    }

    #[test]
    fn the_view_leans_with_the_car() {
        let (yaw, pitch, roll) = leaned(&Mat::ONE, 30.0, 10.0);
        assert!((yaw - 30.0).abs() < 0.01 && (pitch - 10.0).abs() < 0.01 && roll.abs() < 0.01);
        // leaning a quarter turn to its right, the world's up is at the left of the picture
        let (_, _, roll) = leaned(&Mat::ONE.z(90f32.to_radians()), 0.0, 0.0);
        assert!((roll - 90.0).abs() < 0.01, "{roll}");
    }
}
