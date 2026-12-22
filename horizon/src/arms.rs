//! The player's own arms in the first-person view: both hands hold the phone (FirstPersonHandsMixin of the Fabric version).
use mod_api::{BlockEntityDrawContext, ClientHost, Hand, ModelPart, RenderHandEvent};
use std::sync::Mutex;

/// The arms of the wide and the slim model, right and left; baking them is slow.
static ARMS: Mutex<[Option<[ModelPart; 2]>; 2]> = Mutex::new([None, None]);

/// Draws one of the player's arms, with its sleeve, posed first.
pub fn arm(host: &dyn ClientHost, draw: &mut dyn BlockEntityDrawContext, right: bool, pose: impl FnOnce(&mut ModelPart, bool)) -> Option<()> {
    let (skin, slim) = host.local_player_arm_skin()?;
    let mut all = ARMS.lock().unwrap();
    if all[slim as usize].is_none() {
        let body = host.bake_layer(if slim { "minecraft:player_slim#main" } else { "minecraft:player#main" })?;
        all[slim as usize] = Some([body.get_child("right_arm")?.clone(), body.get_child("left_arm")?.clone()]);
    }
    let mut arm = all[slim as usize].as_ref()?[!right as usize].clone();
    pose(&mut arm, slim);
    draw.model_part(&arm, skin, 0xFF_FFFF);
    Some(())
}

/// Vanilla's empty-hand pose, pulled in and up so that each hand grips a side of the phone.
pub fn hold_phone(host: &dyn ClientHost, event: &mut RenderHandEvent<'_, '_>) {
    if event.render.hand != Hand::Main || host.local_player().is_none_or(|p| p.entity().is_invisible(host) == Some(true)) {
        return;
    }
    let draw = &mut *event.draw;
    for (right, side) in [(true, 1.0), (false, -1.0)] {
        draw.push();
        draw.translate([side * 0.36, -0.48, -0.72]);
        draw.rotate_about([0.0, 1.0, 0.0], side * 25.0, [0.0; 3]);
        draw.translate([-side, 3.6, 3.5]);
        draw.rotate_about([0.0, 0.0, 1.0], side * 120.0, [0.0; 3]);
        draw.rotate_about([1.0, 0.0, 0.0], 200.0, [0.0; 3]);
        draw.rotate_about([0.0, 1.0, 0.0], side * -135.0, [0.0; 3]);
        draw.translate([side * 5.6, 0.0, 0.0]);
        arm(host, draw, right, |arm, _| arm.z_rot = side * 0.1);
        draw.pop();
    }
}
