//! Files of the open world, in `world/jollymod/`, so that a backup of the world carries them.
use mod_api::ServerHost;
use std::fs;

pub fn plan(id: u128) -> String {
    format!("schematics/{id:032x}")
}

pub fn land(id: u128) -> String {
    format!("schematics/{id:032x}.land")
}

pub fn read(host: &dyn ServerHost, name: &str) -> Option<Vec<u8>> {
    fs::read(host.world_dir()?.join("jollymod").join(name)).ok()
}

/// All of it or nothing: a crash halfway leaves the old file.
pub fn write(host: &dyn ServerHost, name: &str, bytes: &[u8]) -> Option<()> {
    let path = host.world_dir()?.join("jollymod").join(name);
    fs::create_dir_all(path.parent()?).ok()?;
    let half = path.with_extension("tmp");
    fs::write(&half, bytes).ok()?;
    fs::rename(&half, &path).ok()
}

pub fn delete(host: &dyn ServerHost, name: &str) {
    if let Some(dir) = host.world_dir() {
        let _ = fs::remove_file(dir.join("jollymod").join(name));
    }
}
