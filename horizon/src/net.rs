//! What the client tells the server.
use mod_api::{ClientHost, PayloadCodec, PayloadId, Registrar, ToServer, VarInt};
use std::sync::OnceLock;

/// The driver turned the mouse wheel.
#[derive(PayloadCodec)]
pub struct Shift {
    pub by: VarInt,
}

static SHIFT: OnceLock<ToServer<Shift>> = OnceLock::new();

pub fn register(r: &mut dyn Registrar) {
    let mut payloads = r.payload_handlers();
    let mut view = payloads.registrar("1").optional();
    let shift = view.play_to_server_typed::<Shift>(PayloadId("jollymod:shift".into()), |value, cx| {
        let player = cx.player().map_err(|e| format!("{e:?}"))?;
        crate::car::shifted_by(player.uuid(), value.by.0);
        Ok(())
    });
    let _ = SHIFT.set(shift);
}

pub fn shift(host: &mut dyn ClientHost, by: i32) {
    if let Some(shift) = SHIFT.get() {
        let _ = shift.send(host, &Shift { by: VarInt(by) });
    }
}
