//! Tells the player when a newer Horizon build of the Jolly Mod is out. The Fabric version's updater takes the release's
//! `.jar`; this one looks only for its `.hmod`, so each version only ever offers its own file. A mod can't replace
//! its own package (Horizon's HTTP is capped at 1 MiB and follows no redirects), so it points to the download instead.
use mod_api::{ClientHost, ClientHttpResponseEvent, HttpOutcome, ModToast, Text};
use std::sync::atomic::{AtomicU8, Ordering};

const LATEST: &str = "https://api.github.com/repos/checkthemailbox/jollymod/releases/latest";
const TOKEN: u64 = 0x4a4f4c4c59;
/// Client ticks to wait after start-up, so the toast shows on the title screen rather than during loading.
const DELAY: u8 = 100;

#[derive(Default)]
pub struct Check {
    /// Ticks waited, then `DELAY` once asked, and `u8::MAX` once answered.
    state: AtomicU8,
}

impl Check {
    pub fn tick(&self, host: &mut dyn ClientHost) {
        let waited = self.state.load(Ordering::Relaxed);
        if waited >= DELAY {
            return;
        }
        self.state.store(waited + 1, Ordering::Relaxed);
        if waited + 1 == DELAY && host.http_get(LATEST, TOKEN).is_err() {
            self.state.store(u8::MAX, Ordering::Relaxed); // http not allowed here: no check
        }
    }

    pub fn answer(&self, host: &mut dyn ClientHost, event: &mut ClientHttpResponseEvent<'_>) {
        if event.token != TOKEN {
            return;
        }
        self.state.store(u8::MAX, Ordering::Relaxed);
        let HttpOutcome::Response { status: 200, body } = event.outcome else { return };
        let Ok(body) = std::str::from_utf8(body) else { return };
        let Some(latest) = newer(body, version()) else { return };
        let mut toast = ModToast::new(Text::literal(format!("Jolly Mod {latest} is out")));
        toast.description = Some(Text::literal("Get jollymod.hmod from github.com/checkthemailbox/jollymod/releases"));
        toast.display_time = Some(15_000);
        let _ = host.add_toast(toast);
    }
}

/// This build's version, from its manifest (the launcher builds without Cargo, so there is no CARGO_PKG_VERSION).
fn version() -> &'static str {
    let toml = include_str!("../horizon-mod.toml");
    toml.lines().find_map(|l| l.strip_prefix("version = \"")).and_then(|v| v.strip_suffix('"')).unwrap_or("0")
}

/// The latest release's version, if it is newer than `current` and has a Horizon file.
fn newer(release: &str, current: &str) -> Option<String> {
    let tag = field(release, "tag_name")?;
    let latest = tag.trim_start_matches('v');
    if !release.contains(".hmod\"") || parse(latest)? <= parse(current)? {
        return None;
    }
    Some(latest.to_string())
}

/// The string value of a top-level JSON field (GitHub writes `"name":"value"` with no spaces).
fn field<'a>(json: &'a str, name: &str) -> Option<&'a str> {
    let start = json.find(&format!("\"{name}\":\""))? + name.len() + 4;
    Some(&json[start..start + json[start..].find('"')?])
}

fn parse(version: &str) -> Option<Vec<u32>> {
    version.split('.').map(|n| n.parse().ok()).collect()
}

#[cfg(test)]
mod tests {
    use super::newer;

    #[test]
    fn offers_only_newer_horizon_builds() {
        let with = r#"{"tag_name":"v1.18.0","assets":[{"name":"jollymod-1.18.0.jar"},{"name":"jollymod-1.18.0.hmod"}]}"#;
        let without = r#"{"tag_name":"v1.18.0","assets":[{"name":"jollymod-1.18.0.jar"}]}"#;
        assert_eq!(newer(with, "1.17.1").as_deref(), Some("1.18.0"));
        assert_eq!(newer(with, "1.18.0"), None);
        assert_eq!(newer(with, "1.18.1"), None);
        assert_eq!(newer(without, "1.17.1"), None);
    }
}
