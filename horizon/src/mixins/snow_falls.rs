// The sky shows snow where it would show rain.
fn snow_falls(game: &Game<'_>, x: i32, y: i32, z: i32) -> ::core::ops::ControlFlow<Option<bool>> {
    let Some(chunk) = game.world.chunks.get(&(x >> 4, z >> 4)) else {
        return ::core::ops::ControlFlow::Break(None);
    };
    ::core::ops::ControlFlow::Break(game.res.biomes().get(chunk.biome(x, y, z)).precipitation.then_some(true))
}
