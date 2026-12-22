//! What Jabba can be sent for and where he gets it: JabbaFetch and the choices of JabbaJob. The tables were written out by the
//! Fabric version, so that both versions agree.
use mod_api::{BlockKey, Host, ItemKey, Registrar};
use std::collections::HashMap;
use std::sync::OnceLock;

/// The kinds of work, numbered like the buttons of his screen.
#[derive(Clone, Copy, PartialEq, Eq, Debug, Default)]
pub enum Kind {
    #[default]
    None,
    Mine,
    Chop,
    Dig,
    Fetch,
    Build,
    Destroy,
    /// Only as a stop of an errand: plants, what lies in caves, and wool.
    Gather,
}

impl Kind {
    pub const ALL: [Kind; 8] = [Kind::None, Kind::Mine, Kind::Chop, Kind::Dig, Kind::Fetch, Kind::Build, Kind::Destroy, Kind::Gather];

    pub fn label(self) -> &'static str {
        ["Rest", "Mine", "Chop", "Dig", "Get items", "Get materials", "Tear down", "Gather"][self as usize]
    }

    /// The item tag of the tools he needs for it.
    pub fn tools(self) -> Option<&'static str> {
        match self {
            Kind::Mine => Some("minecraft:pickaxes"),
            Kind::Chop => Some("minecraft:axes"),
            Kind::Dig => Some("minecraft:shovels"),
            _ => None,
        }
    }
}

/// On the ground, not at a height of its own.
pub const SURFACE: i32 = 999;
/// The first so many choices can be picked in his screen; the others are only stops of an errand.
pub const PICKS: usize = 32;

/// A block to send him for: which blocks count, how deep it lies, and whether it is only in some land (the biome tag `land`).
pub struct Choice {
    pub kind: Kind,
    pub icon: &'static str,
    pub depth: i32,
    pub is: Vec<BlockKey>,
    pub land: Option<String>,
}

/// An item: whether it can be asked for, its world (0 the Overworld, 1 the Nether, 2 the End), the choice it is made of and
/// how many of those each takes, the seconds of crafting, and how many he gets at most.
pub struct Good {
    pub name: &'static str,
    pub listed: bool,
    pub level: usize,
    pub source: Option<usize>,
    pub each: f64,
    pub seconds: f64,
    pub most: u32,
}

/// A block of a schematic: -1 nobody can have it in survival, 0 whole, 1 it hangs on others, 2 a liquid; and its items.
pub struct Part {
    pub kind: i32,
    pub items: Vec<&'static str>,
}

static CHOICES: OnceLock<Vec<Choice>> = OnceLock::new();
static ORES: OnceLock<Vec<BlockKey>> = OnceLock::new();

pub fn choices() -> &'static [Choice] {
    CHOICES.get().map_or(&[], |c| c)
}

pub fn ore(block: BlockKey) -> bool {
    ORES.get().is_some_and(|all| all.contains(&block))
}

pub fn register(r: &mut dyn Registrar) {
    let all = include_str!("../../assets/jollymod/code/jabba/choices.txt").lines().map(|line| {
        let f: Vec<&'static str> = line.split(' ').collect();
        let kind = Kind::ALL.into_iter().find(|k| format!("{k:?}").eq_ignore_ascii_case(f[0])).unwrap();
        let is = f[3].split(',').map(|b| r.block_key(&format!("minecraft:{b}"))).collect();
        Choice { kind, icon: f[1], depth: f[2].parse().unwrap(), is, land: (f[4] != "-").then(|| format!("jollymod:jabba/{}", f[1])) }
    });
    let _ = CHOICES.set(all.collect());
    let ores = include_str!("../../assets/jollymod/code/jabba/blocks.txt").lines().filter_map(|l| l.split(' ').next()).filter(|b| b.ends_with("_ore") || b.ends_with(":ancient_debris"));
    let _ = ORES.set(ores.filter(|b| b.starts_with("minecraft:")).map(|b| r.block_key(b)).collect());
}

pub fn goods() -> &'static [Good] {
    static ALL: OnceLock<Vec<Good>> = OnceLock::new();
    ALL.get_or_init(|| {
        let one = |line: &'static str| {
            let f: Vec<&'static str> = line.split(' ').collect();
            Good { name: f[0], listed: f[1] == "1", level: f[2].parse().unwrap(), source: f[3].parse().ok(), each: f[4].parse().unwrap(), seconds: f[5].parse().unwrap(), most: f[6].parse().unwrap() }
        };
        include_str!("../../assets/jollymod/code/jabba/items.txt").lines().map(one).collect()
    })
}

/// By its whole name, `minecraft:stone`.
pub fn good(id: &str) -> Option<&'static Good> {
    static BY_NAME: OnceLock<HashMap<&'static str, &'static Good>> = OnceLock::new();
    BY_NAME.get_or_init(|| goods().iter().map(|g| (g.name, g)).collect()).get(id.strip_prefix("minecraft:")?).copied()
}

pub fn part(id: &str) -> Option<&'static Part> {
    static ALL: OnceLock<HashMap<&'static str, Part>> = OnceLock::new();
    let one = |line: &'static str| {
        let f: Vec<&'static str> = line.split(' ').collect();
        (f[0], Part { kind: f[1].parse().unwrap(), items: f[2].split(',').filter(|i| *i != "-").collect() })
    };
    ALL.get_or_init(|| include_str!("../../assets/jollymod/code/jabba/blocks.txt").lines().map(one).collect()).get(id)
}

/// An item's name in chat: a server has only its id to go by, and the English names follow from those.
pub fn name(id: &str) -> String {
    let words = id.split_once(':').map_or(id, |i| i.1).split('_');
    words.map(|w| w[..1.min(w.len())].to_uppercase() + w.get(1..).unwrap_or("")).collect::<Vec<_>>().join(" ")
}

/// Any item of the game by its whole name.
pub fn item(host: &dyn Host, id: &str) -> Option<ItemKey> {
    static ALL: OnceLock<HashMap<String, ItemKey>> = OnceLock::new();
    ALL.get_or_init(|| host.item_keys().into_iter().map(|k| (k.id(host), k)).collect()).get(id).copied()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn tables_are_whole() {
        assert_eq!(goods().iter().filter(|g| g.name == "stone").count(), 1);
        let choices = include_str!("../../assets/jollymod/code/jabba/choices.txt").lines().count();
        assert!(goods().iter().all(|g| g.source.is_none_or(|s| s < choices)));
        assert!(include_str!("../../assets/jollymod/code/jabba/choices.txt").lines().take(PICKS).all(|l| !l.starts_with("GATHER")));
        assert_eq!(part("minecraft:water").unwrap().kind, 2);
        assert_eq!(part("minecraft:bedrock").unwrap().kind, -1);
    }
}
