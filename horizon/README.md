# Jolly Mod for Horizon

The version of Jolly Mod for [Horizon](https://github.com/horizon-rust/horizon) (Minecraft 26.3 in Rust), on its own branch next to the Fabric version it takes its assets and data from.

- **Install:** put `jollymod-<version>.hmod` in the instance's `horizon-native-mods/` folder. The launcher compiles it on your computer. It changes the game itself, so it only builds against the Horizon build named in `horizon-mod.toml`.
- **Servers:** Horizon servers with this mod, and Fabric servers that run only Fabric API and Jolly Mod. Driving on a Fabric server needs Jolly Mod 1.19.2 or newer there.
- **Updates:** the game tells you when a new version is out; you install it yourself.
- **Missing here:** hiding inventories from invsee commands, the "what changed" chat message after an update, and high-resolution maps in the hand.

Build: `python3 gen_content.py` after content changes, then `./build.sh`, which copies the Fabric version's assets and packs `target/horizon-mod/jollymod.hmod`. Its own compile step stops at the mixins; the launcher's `native-build` compiles the mod.
