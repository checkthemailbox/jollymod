//! The view of somebody in a car swings round the corner with it.
use crate::math::wrap;
use mod_api::{CameraPoseEvent, ClientHost, EntityRef, PlayerTurnEvent};
use std::sync::Mutex;

/// The car the player is in and where it pointed, and how far the player's own look is behind: the game lets a mod turn the
/// player only when the mouse moves, so until then the camera alone is turned.
static BEHIND: Mutex<(Option<(u32, f32)>, f32)> = Mutex::new((None, 0.0));

/// The car the player sits in.
pub fn car(host: &dyn ClientHost) -> Option<EntityRef> {
    host.local_player()?.entity().vehicle(host).filter(|&v| v.kind(host).is_some_and(|k| k.id(host) == crate::car::ID))
}

/// Where something points between two ticks, in degrees.
pub fn yaw(host: &dyn ClientHost, of: EntityRef, partial: f32) -> Option<f32> {
    let [now, _] = of.rotation(host)?;
    let before = of.previous_rotation(host).map_or(now, |r| r[0]);
    Some(before + wrap(now - before) * partial)
}

pub fn follow(host: &dyn ClientHost, event: &mut CameraPoseEvent<'_>) {
    let mut behind = BEHIND.lock().unwrap();
    let now = car(host).and_then(|c| Some((c.id(), yaw(host, c, event.partial)?)));
    if let (Some((id, yaw)), Some((was, from))) = (now, behind.0) {
        if id == was {
            behind.1 = wrap(behind.1 + yaw - from);
        }
    }
    behind.0 = now;
    event.yaw += behind.1;
}

pub fn turned(event: &mut PlayerTurnEvent) {
    event.xo += std::mem::take(&mut BEHIND.lock().unwrap().1) as f64 / 0.15;
}
