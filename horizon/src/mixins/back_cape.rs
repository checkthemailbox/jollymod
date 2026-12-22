// No cape under the wings on the back.
fn back_cape(game: &Game<'_>, m: &Mob) -> ::core::ops::ControlFlow<()> {
    let id = if m.id == 0 { game.own_entity_id() as u32 } else { m.id };
    if mod_jollymod::worn::wings(id).is_some() {
        return ::core::ops::ControlFlow::Break(());
    }
    ::core::ops::ControlFlow::Continue(())
}
