// Where it would rain it snows, on any land. Water does not freeze for that, and new land is not made white.
fn snow_on_land(level: &GameLevel<'_>, info: Option<horizon_world::level::Precipitation>) -> Option<horizon_world::level::Precipitation> {
    let mut info = info?;
    if info.kind != horizon_world::level::PrecipitationKind::Rain {
        return Some(info);
    }
    info.kind = horizon_world::level::PrecipitationKind::Snow;
    let b = level.behaviours;
    let below = level.block_state(horizon_core::position::BlockPos::new(info.top.x, info.top.y - 1, info.top.z));
    let there = level.block_state(info.top);
    let facts = level.facts.get(below);
    info.snows_at_top = level.block_light(info.top) < 10
        && (b.is_air(there) || level.facts.get(there).name.as_ref() == "minecraft:snow")
        && (facts.full_collision || facts.name.ends_with("_leaves"))
        && !b.tags.cannot_support_snow_layer.contains(b.block(below));
    Some(info)
}
