// Without wings on the chest those on the back wear out.
fn back_wears(game: &mut Game<'_>) -> ::core::ops::ControlFlow<()> {
    let player = game.lan_acting_uuid.unwrap_or_else(|| game.own_uuid());
    if mod_jollymod::elytra::wears(player) && !game.gliding_in_slot(1) {
        mod_jollymod::elytra::worn_out(player);
        return ::core::ops::ControlFlow::Break(());
    }
    ::core::ops::ControlFlow::Continue(())
}
