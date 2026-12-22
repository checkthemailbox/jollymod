// Wings on the back glide like wings on the chest.
fn back_glides(game: &mut Game<'_>) -> ::core::ops::ControlFlow<bool> {
    let player = game.lan_acting_uuid.unwrap_or_else(|| game.own_uuid());
    if mod_jollymod::elytra::wears(player) {
        return ::core::ops::ControlFlow::Break(true);
    }
    ::core::ops::ControlFlow::Continue(())
}
