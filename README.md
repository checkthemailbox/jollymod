# Jolly Mod (Minecraft 26.3, Fabric)

A Christmas mod for a friends' server. Install the same jar on the server and on every player's client.

- **Requires:** Fabric Loader 0.20.1+, Fabric API 0.169.4+26.3, Java 25.
- **Bundled:** [MCEF Modern](https://modrinth.com/mod/mcef-modern) (LGPL-2.1, unmodified, by DimasKama) ships inside the jar for the phone's web browser. At first launch it downloads Chromium (about 150 MB) in the background. Its source is at https://github.com/DimasKama/mcef-modern; to swap in your own build, drop a newer `mcef-modern` jar in `mods/` (Fabric uses the higher version).

## Keybinds (change them under Controls → Jolly Mod)

| Key | Action |
|-----|--------|
| `J` | Take out the JollyPhone (press again or Esc to put it away) |
| `Z` | Swap your held item with your left pocket |
| `X` | Swap your held item with your right pocket |

## Features

### JollyPhone
An iPhone-style phone that opens from a keybind. It is not an inventory item. Other players see it in your hand while it is out.
- **Messages:** private chats with anyone online, plus an "Everyone" group. Players without the mod receive messages in chat.
- **Holding it:** the phone comes up in both hands in first person, and the hotbar and health bars hide while it is out. The UI is drawn with smooth, anti-aliased shapes and your system font at full screen resolution.
- **Browser:** a real Chromium browser (Google by default) drawn inside the game, with a URL bar, back/forward, bookmarks and reload. It never opens an external browser. Powered by the bundled MCEF.
- **Settings:** works like iOS. Airplane mode, notifications, Do Not Disturb, sounds and haptics, dark mode, brightness, phone size, 6 wallpapers, 6 frame colours, lock screen with Face ID, battery percentage, 24-hour clock, homepage, and device name.
- **Other apps:** People (the server-verified player list), Teleport, Santa Tracker, Weather, Clock (with a stopwatch), Maps (coordinates, compass and a nearby-player radar), Camera (a live viewfinder of what you look at; photos contain only the world, with no HUD, hand or phone, and are saved to `.minecraft/jollymod/photos/`), Photos, Calculator and Notes.
- Notifications appear in the Dynamic Island and as a banner on your HUD while the phone is put away.

### Pockets
Each player has two pockets. Your pocket items show on your thighs to everyone and next to your hotbar to you. Pockets drop on death unless `keepInventory` is on.

### /tpa
`/tpa <player>`, `/tpahere <player>`, `/tpaccept [player]`, `/tpdeny [player]` and `/tpacancel`.
- Requests have clickable [Accept] and [Decline] buttons in chat, and in the phone's Teleport app.
- After someone accepts, there is a 5-second warm-up. Moving or taking damage cancels it.

### /png2map (client command)
- `/png2map` opens your system's file picker (Windows, macOS, or Linux with zenity, kdialog, yad or qarma). Pick an image and you get maps of it.
- `/png2map <cols> <rows>` sets the grid size.
- `/png2map … wall` places the maps on the wall you're looking at, in invisible item frames.
- `/png2map file <path>` skips the picker.
- Players with the mod see each map at 512×512 HD. Players without the mod see a dithered vanilla map.

### Christmas world
- Every overworld biome snows. Snow piles up to 3 layers on the ground and falls faster near players.
- Water in the open will slowly freeze over, the same as in vanilla cold biomes.
- Trees near players get twinkling Christmas lights in 4 styles: multicolour, warm white, red/green and blue/white. You can also place lights yourself from the "Jolly Mod" creative tab.
- **Santa:**
  - Each night there is a chance (30% by default) that Santa visits. On Dec 24 and 25 he always comes.
  - His animated sleigh flies over each group of players, plays Jingle Bells, and drops presents.
  - Right-click a present to open it.
  - If you sleep through his visit, you find presents next to you in the morning.
- Admin commands: `/jolly santa` (call Santa now) and `/jolly decorate <radius>`.

### TV
- A 3 by 2 block flat screen with a 1080p picture. Craft it from vanilla items:
  ```
  iron ingot | glass pane     | iron ingot
  iron ingot | redstone lamp  | iron ingot
             | smooth stone slab |
  ```
- Look at a TV and run `/tv play <link>`. Everyone nearby watches the same video, in sync. `/tv stop` turns it off.
- Links can be YouTube, a video file (`.webm`, `.mp4`, …) or any web page with a video on it, such as an attachment or an embedded player.
  The server opens the link first and refuses it if there is no video (pictures, audio, plain pages) or if it points to a private network address.
- YouTube ads are skipped automatically.
- The built-in Chromium can't decode H.264, so most `.mp4` files show "This video format can't be played here". YouTube and WebM always work.
- Sound gets quieter with distance and follows your Jukebox/Note Blocks volume. Up to 4 TVs play at once on each client.

### Mallard ducks
- Ducks spawn in rivers, swamps, plains and forests. Each one carries an AMD Radeon RX 9070 XT strapped to its back.
- Right-click a duck with an empty hand to take its card. It gets a new one 5 to 10 minutes later. Killing a duck also drops the card.
- In an anvil the card repairs any tool, weapon or armour piece by 25%, like any other repair material.
- Seeds tempt ducks and make them breed.

### Elves
- Up to 3 elves move into any village a player is in. They stay near the villager they arrived next to.
- Right-click an elf for a wrapped present, once per player per in-game day.
- Elf sounds are CC0 recordings from Freesound, credited in [CREDITS.md](CREDITS.md).

### Gore
- Kill a mob or animal with a sword or axe and it either loses its head or is cut in half, with blood.
- The pieces fly, tumble and lie on the ground for 30 seconds. They are client-side only, so they cost the server nothing.
- Players and bosses are never cut.

### Anti-snoop (server side)
- **Anti-invsee:** a server mod or plugin cannot open another player's inventory or ender chest. Attempts are blocked and announced.
- **Anti-vanish:**
  - Every online player always stays in the tab list and in the server-list player count.
  - Every online player stays visible to other players.
  - Plugins that hide players are overridden, and the People app flags anyone who was caught hiding.
- **Anti-xray:**
  - Any stone, deepslate, netherrack or ore block that touches no air, water or other see-through block is hidden: real ores are sent as plain stone, and about 15% of all hidden blocks are sent as fake ores. An x-ray pack or mod sees ores everywhere inside the rock and can't tell which ones are real.
  - Everything a player can actually see is real. The moment a block is opened up, its true state is sent.
  - Built to cost the server almost nothing: each chunk section is disguised once and the result is reused for every player until a block in it changes. Sections with nothing to hide are skipped without reading a block, and neighbouring chunks are never loaded for it.
  - `antiXrayFakeOreChance` in the server config sets the share of fake ores (0 = only hide real ores).

## Auto-update (dedicated servers)
- Every time the server starts, before Minecraft loads, the mod checks this repository's latest GitHub release.
- If it is newer, it downloads the jar, checks that it really is Jolly Mod of that version, puts it in place of the old jar and restarts the server into it. It runs in the same console window with the same exit code, so `start.bat` and restart loops keep working.
- During that launch, everyone who joins sees what was added, taken from the release notes. The console shows them too.
- Turn it off with `"autoUpdate": false` in `config/jollymod-server.json`. `updateRepo` picks the GitHub repository.
- Players still need the same version on their own game, so send them the new jar.

## Configuration
- `config/jollymod-server.json` (server): turn each feature on or off, plus snow depth, light density, Santa chance, presents per player, TPA warm-up and expiry, map-art limits, the share of anti-xray fake ores, and auto-update.
- `config/jollymod-phone.json` (client): the phone's settings. They are saved automatically.

## Building
```bash
./gradlew build
```
The output jar is `build/libs/jollymod-1.4.0.jar`. `libs/jcef-api.jar` is used only at compile time; it is extracted from the MCEF jar.

### Automated in-game test
```bash
JOLLY_TEST_IMAGE=/path/to/picture.png ./gradlew runClientGameTest
```
This boots the game and creates a world. It then calls Santa, opens the phone apps, checks anti-xray, plays a video on a TV, cuts up two mobs and makes a map from the picture. It saves a screenshot of each step to `build/run/clientGameTest/screenshots/`.

### Models
The phone, the TV, the duck, the elf and the Santa sleigh (with Santa, 5 reindeer and Rudolph) were modelled and animated in Blender. Source: `blender/jolly_models.blend`. They are exported as box models to `assets/jollymod/jollymodels/*.json`, and the mod builds their geometry, texture and the 20-frame flying animation at runtime.
