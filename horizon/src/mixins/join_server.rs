// A server may run the Fabric version of the mod. Who joins is known here, but the connection is opened elsewhere
// (open_server.rs), so it is left where that finds it, with what goes between the two (fabric_bridge.rs).
fn join_server(game: &Game<'_>, address: &str, name: &str, local: &Option<horizon_protocol::connection::Pipe>, cookies: &Option<horizon_client::net::Cookies>, lan: bool) {
    let auth = game.auth();
    let name = auth.as_ref().map_or(name, |a| a.name.as_str()).to_owned();
    let between: fn(_, _, _, &::std::path::Path) = crate::game::remote::jolly_fabric::between;
    let joining = (address.to_owned(), name, auth, cookies.clone(), lan, game.options.resources.clone(), between);
    *mod_jollymod::fabric::JOINING.lock().unwrap() = local.is_none().then(|| Box::new(joining) as Box<dyn ::core::any::Any + Send>);
}
