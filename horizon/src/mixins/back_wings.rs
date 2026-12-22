// Draws the wings on the back, a little further out over a chestplate.
fn back_wings(
    game: &Game<'_>,
    m: &Mob,
    chest: Option<&str>,
    camera: glam::DVec3,
    partial: f32,
    light: u32,
    out: &mut Vec<horizon_client_render::render_geometry::Vertex>,
) -> ::core::ops::ControlFlow<()> {
    let id = if m.id == 0 { game.own_entity_id() as u32 } else { m.id };
    let Some(shiny) = mod_jollymod::worn::wings(id) else {
        return ::core::ops::ControlFlow::Continue(());
    };
    let mut base = horizon_client::mobs::render::base_transform(m, partial, camera);
    if chest.is_some() {
        base *= glam::Mat4::from_translation(glam::Vec3::new(0.0, 0.0, 0.0625));
    }
    game.wings_geometry(
        Some(m),
        partial,
        Some("minecraft:elytra"),
        None,
        m.cape.as_deref(),
        false,
        base,
        m.extra.elytra.angles(partial),
        m.extra.crouching,
        light,
        if shiny { horizon_client::mobs::render::ARMOR_GLINT } else { 0 },
        out,
    );
    ::core::ops::ControlFlow::Break(())
}
