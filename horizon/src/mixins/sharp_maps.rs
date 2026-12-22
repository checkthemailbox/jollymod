// A map picture in a frame is drawn from its 512 x 512 texture instead of the 128 x 128 map.
fn sharp_maps(
    game: &Game<'_>,
    id: i32,
    framed: bool,
    m: glam::Mat4,
    light: u32,
    out: &mut Vec<horizon_client_render::render_geometry::Vertex>,
) -> ::core::ops::ControlFlow<()> {
    if !framed {
        return ::core::ops::ControlFlow::Continue(());
    }
    let Some(name) = mod_jollymod::map_art::sharp(id) else {
        return ::core::ops::ControlFlow::Continue(());
    };
    let Some((handle, _)) = game.dynamic_textures.lookup(&name) else {
        return ::core::ops::ControlFlow::Continue(());
    };
    for (corner, uv) in [([0.0, 128.0], [0.0, 1.0]), ([128.0, 128.0], [1.0, 1.0]), ([128.0, 0.0], [1.0, 0.0]), ([0.0, 0.0], [0.0, 0.0])] {
        out.push(horizon_client_render::render_geometry::Vertex {
            normal: [0; 4],
            pos: m.transform_point3(glam::Vec3::new(corner[0], corner[1], -0.01)).to_array(),
            uv,
            layer: horizon_client::gfx::DYNAMIC_OPAQUE_OVERLAY,
            color: 0xFFFF_FFFF,
            light,
            glint_uv: horizon_client::gfx::encode_dynamic_texture_handle(handle),
        });
    }
    ::core::ops::ControlFlow::Break(())
}
