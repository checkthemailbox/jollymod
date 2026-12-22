//! What the mod adds to a player's looks: the phone in the right hand and the pockets' items on the thighs (JollyPlayerLayer
//! of the Fabric version).
use crate::boxes::Model;
use crate::phone::server::{OUT, POCKETS};
use mod_api::{BlockEntityDrawContext, ClientHost, EntityRenderLayer, EntityRenderState, Holder, HumanoidPart, ItemDisplayContext, ItemStack, LayerTarget, PlayerModel, PosedParts, RegisterEntityLayersEvent};
use std::collections::HashMap;
use std::sync::{Arc, LazyLock, Mutex};

#[derive(Default)]
struct Worn {
    pockets: [Option<ItemStack>; 2],
    phone: bool,
    /// Wings on the back, and whether they are enchanted.
    wings: Option<bool>,
    unseen: bool,
}

/// By the entity's number. A layer cannot ask the game itself.
static WORN: LazyLock<Mutex<HashMap<u32, Worn>>> = LazyLock::new(Default::default);

pub fn tick(host: &mut dyn ClientHost) {
    let mut all = WORN.lock().unwrap();
    all.retain(|&id, _| host.entity(id).is_some());
    for (&id, w) in all.iter_mut() {
        let Some(e) = host.entity(id) else { continue };
        w.unseen = e.is_invisible(host) == Some(true);
        let Some(me) = e.known_uuid(host).map(Holder::Player) else { continue };
        let mut pockets = POCKETS.get_existing(host, me).ok().flatten().unwrap_or_default().into_iter().map(|s| s.and_then(|(item, count)| item.to_stack(count)));
        w.pockets = std::array::from_fn(|_| pockets.next().flatten());
        w.phone = OUT.get_existing(host, me).ok().flatten() == Some(true);
        if let Holder::Player(me) = me {
            let stack = crate::elytra::read(host, me);
            crate::elytra::note(host, me, stack);
            w.wings = crate::elytra::looks(me);
        }
    }
}

pub fn wings(entity: u32) -> Option<bool> {
    WORN.lock().unwrap().get(&entity).and_then(|w| w.wings)
}

struct Layer;

/// Moves the pose to a part of the body.
fn to_part(draw: &mut dyn BlockEntityDrawContext, parts: &PosedParts, part: HumanoidPart) -> bool {
    let Some(p) = HumanoidPart::ALL.iter().position(|p| *p == part).and_then(|i| parts.parts[i].as_ref()).map(|p| p.pose) else { return false };
    draw.translate([p.x / 16.0, p.y / 16.0, p.z / 16.0]);
    for (axis, angle) in [([0.0, 0.0, 1.0], p.z_rot), ([0.0, 1.0, 0.0], p.y_rot), ([1.0, 0.0, 0.0], p.x_rot)] {
        draw.rotate_about(axis, angle.to_degrees(), [0.0; 3]);
    }
    true
}

impl EntityRenderLayer for Layer {
    fn submit(&self, entity: &EntityRenderState, parts: Option<&PosedParts>, draw: &mut dyn BlockEntityDrawContext) -> Result<(), String> {
        let mut all = WORN.lock().unwrap();
        let worn = all.entry(entity.id).or_default(); // a new one is filled at the next tick
        let Some(parts) = parts.filter(|_| !worn.unseen && draw.model_frame()) else { return Ok(()) };
        for (item, leg, side) in [(&worn.pockets[0], HumanoidPart::LeftLeg, 1.0), (&worn.pockets[1], HumanoidPart::RightLeg, -1.0)] {
            let Some(item) = item else { continue };
            draw.push();
            if to_part(draw, parts, leg) {
                // on the outside of the thigh, a little below the hip, turned to be seen from the front and the side
                draw.translate([side * 2.3 / 16.0, 3.2 / 16.0, 0.0]);
                draw.rotate_about([0.0, 1.0, 0.0], side * 45.0, [0.0; 3]);
                draw.rotate_about([0.0, 0.0, 1.0], 180.0, [0.0; 3]);
                draw.scale([0.6; 3]);
                draw.item(item, ItemDisplayContext::Ground, None, 0);
            }
            draw.pop();
        }
        if let Some(phone) = Model::named("phone").filter(|_| worn.phone) {
            draw.push();
            if to_part(draw, parts, HumanoidPart::RightArm) {
                draw.translate([-1.0 / 16.0, 9.0 / 16.0, -2.5 / 16.0]);
                draw.rotate_about([1.0, 0.0, 0.0], -110.0, [0.0; 3]);
                draw.rotate_about([0.0, 0.0, 1.0], 180.0, [0.0; 3]);
                draw.rotate_about([0.0, 1.0, 0.0], 180.0, [0.0; 3]);
                phone.rest().draw(draw, false);
            }
            draw.pop();
        }
        Ok(())
    }
}

pub fn register(event: &mut RegisterEntityLayersEvent<'_>) {
    let layer = Arc::new(Layer);
    for model in [PlayerModel::Wide, PlayerModel::Slim] {
        let _ = event.layers.add(LayerTarget::Player(model), layer.clone());
    }
}
