// The connection to a server goes through src/mixins/fabric_bridge.rs, in case it runs Fabric: this logs in as the game
// would, and the game logs in to this. Nothing for the server list's pings, and for servers of older versions, which the
// game translates itself.
fn open_server(host: &str, port: u16) -> ::core::ops::ControlFlow<horizon_protocol::Result<(Connection, String, u16)>> {
    use ::core::ops::ControlFlow::{Break, Continue};
    type Between = fn(Connection, Connection, u128, &::std::path::Path);
    /// What join_server.rs left.
    type Joining = (String, String, Option<Arc<crate::auth::AuthSession>>, Option<Cookies>, bool, ::std::path::PathBuf, Between);

    fn join((address, name, auth, cookies, lan, root, between): Joining, mut game: Connection) -> horizon_protocol::Result<()> {
        game.recv()?; // where it wants to go
        game.recv()?; // and who it is
        let lang = load_language(&root);
        let (send, _events) = event_channel();
        let transferred = cookies.is_some();
        let attempt = login_once(
            None, &address, &name, auth.as_deref(), &lang, &send, &Mutex::default(), &cookies.unwrap_or_default(), transferred, lan, &AtomicU8::default(), &AtomicBool::default(), &mut 0,
        );
        let why = match attempt {
            Ok(LoginAttempt::LoggedIn(real, profile)) => {
                let me = profile.uuid;
                game.send(&login::Clientbound::LoginFinished(login::LoginFinished { profile, session: 0 }).encode())?;
                game.recv()?; // it has understood
                between(game, real, me, &root);
                return Ok(());
            }
            Ok(LoginAttempt::Ended(Ok(why) | Err(why))) | Err(why) => why.text.to_string(),
            Ok(LoginAttempt::RateLimited(_)) => "The session servers are busy. Try again in a minute.".to_owned(),
        };
        game.send(&login::Clientbound::Disconnect(login::Disconnect { reason_json: serde_json::json!({ "text": why }).to_string() }).encode())
    }

    // the login's own connection is opened on a thread with another name
    if ::std::thread::current().name() != Some("horizon-net") {
        return Continue(());
    }
    let Some(joining) = mod_jollymod::fabric::JOINING.lock().unwrap().take().and_then(|j| j.downcast::<Joining>().ok()) else { return Continue(()) };
    if older_server(&joining.0).is_some() {
        return Continue(());
    }
    let (game, ours) = horizon_protocol::connection::Pipe::pair();
    ::std::thread::spawn(move || {
        if let Err(e) = join(*joining, Connection::local(ours)) {
            log::info!("jollymod: could not join: {e}");
        }
    });
    Break(Ok((Connection::local(game), host.to_owned(), port)))
}
