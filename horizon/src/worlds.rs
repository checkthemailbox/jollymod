//! The five dimensions. Horizon makes a mod's dimension exist only when its code registers it; the shape, sky, fog and
//! rules then come from the same files the Fabric version uses, which replace these settings: the terrain's from a data
//! pack this brings along (gen_content.py writes it), since Horizon reads a mod's own terrain only from there.
use mod_api::{AddPackFindersEvent, DimensionSettings, Identifier, PackPosition, PackRegistration, PackType, Registrar, Text};

pub const DIMENSIONS: [&str; 5] = ["frostgrave", "bloodmire", "hollow_woods", "crystal_depths", "ashen_void"];

pub fn register(r: &mut dyn Registrar) {
    for name in DIMENSIONS {
        let id = format!("jollymod:{name}");
        let mut shape = DimensionSettings { noise_settings: "minecraft:amplified".into(), biome: id.clone(), ..Default::default() };
        // the same as in their dimension_type files: players' games go by these, and would show the land 64 blocks off
        if ["crystal_depths", "ashen_void"].contains(&name) {
            let cave = name == "crystal_depths";
            (shape.min_y, shape.height, shape.logical_height) = (0, 256, if cave { 128 } else { 256 });
            (shape.has_ceiling, shape.has_skylight) = (cave, !cave);
        }
        r.register_dimension(&id, shape);
    }
}

pub fn packs(event: &mut AddPackFindersEvent<'_>) {
    let Ok(place) = Identifier::parse("jollymod:assets/jollymod/terrain") else { return };
    let mut pack = PackRegistration::new(place, PackType::ServerData, Text::literal("Jolly Mod terrain"));
    (pack.always_active, pack.hidden, pack.position) = (true, true, PackPosition::Bottom);
    if let Err(e) = event.packs.add_pack_finders(pack) {
        eprintln!("Jolly Mod: the dimensions keep plain terrain: {e}");
    }
}
