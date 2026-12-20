# Jolly Mod (Minecraft 26.3, Fabric)

A Christmas mod for a friends' server. Install the same jar on the server and on every player's client.

- **Requires:** Fabric Loader 0.20.1+, Fabric API 0.169.4+26.3, Java 25.
- **Bundled:** [MCEF Modern](https://modrinth.com/mod/mcef-modern) (LGPL-2.1, unmodified, by DimasKama) ships inside the jar for the phone's web browser. At first launch it downloads Chromium (about 150 MB) in the background. Its source is at https://github.com/DimasKama/mcef-modern; to swap in your own build, drop a newer `mcef-modern` jar in `mods/` (Fabric uses the higher version).
- **Ad blocking:** every website in the phone and TV browsers is filtered with the lists uBlock Origin uses (its own lists, EasyList and EasyPrivacy). The game downloads them from uBlock Origin's server every 4 days into `config/jollymod-adblock/`.

## Keybinds (change them under Controls → Jolly Mod)

| Key | Action |
|-----|--------|
| `J` | Take out the JollyPhone (press again or Esc to put it away) |
| `Z` | Whistle: your working Jabbas come back early (same as `/jabba`) |
| `V` | Swap your held item with your left pocket |
| `X` | Swap your held item with your right pocket |

## Features

### JollyPhone
An iPhone-style phone that opens from a keybind. It is not an inventory item. Other players see it in your hand while it is out.
- **Messages:** private chats with anyone online, plus an "Everyone" group. Players without the mod receive messages in chat.
  - Tap **+** to send a photo: one from the phone's camera roll, or any picture from your computer. Photos are shrunk to a small JPEG (512 px, 256 KB max) before sending.
- **Holding it:** the phone comes up in both hands in first person, and the hotbar and health bars hide while it is out. The UI is drawn with smooth, anti-aliased shapes and your system font at full screen resolution.
- **Browser:** a real Chromium browser (Google by default) drawn inside the game, with a URL bar, back/forward, bookmarks and reload. It never opens an external browser. Powered by the bundled MCEF.
- **Settings:** works like iOS. Airplane mode, notifications, Do Not Disturb, sounds and haptics, dark mode, brightness, phone size, 6 wallpapers, 6 frame colours, lock screen with Face ID, battery percentage, 24-hour clock, homepage, and device name.
- **Other apps:** People (the server-verified player list), Teleport, Santa Tracker, Jabbas (where each of your Jabbas is, what he is doing and which way to go), Jabba Cam (see through the goggles of your Jabba), Jabba Bag (what your Jabba wears and carries, and his health), Weather, Clock (with a stopwatch), Maps (coordinates, compass and a nearby-player radar), Camera (a live viewfinder of what you look at; photos contain only the world, with no HUD, hand or phone, and are saved to `.minecraft/jollymod/photos/`), Photos, Calculator and Notes.
- Notifications appear in the Dynamic Island and as a banner on your HUD while the phone is put away.

### Elytra slot
The inventory has an extra slot for an elytra, above the off hand. Wear a chestplate with it: both work and both show. It wears out and drops on death like other gear. Mending does not reach it there; put the elytra in the chest slot or your hand for that.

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

### Dimensions
Build a portal frame like a nether portal (any size with room for 2 x 3 blocks inside, up to 441) from the block below and light the inside with flint and steel or a fire charge. A portal leads to the same coordinates on the other side and back. The Jolly Dimensions tab of the advancements shows them all.

| Frame | Dimension | What is there | Monsters | Animal | Boss |
| --- | --- | --- | --- | --- | --- |
| Snow blocks | **Frostgrave** | a graveyard among huge mountains, frozen pines, ice spikes, ruins | Hollow Knight, Frost Wolf | Snow Elk | The Frozen King |
| Bone blocks | **Bloodmire** | hills of flesh and pools of blood under an eclipse, giant ribs and skulls | Flayed One, Flesh Crawler | Bone Hog | The Great Maw |
| Moss blocks | **Hollow Woods** | a dead forest with lanterns, statues and glowing mushrooms | Bark Walker, Thorn Stalker | Lantern Deer | The Elder Root |
| Blocks of amethyst | **Crystal Depths** | one endless cave, lit by its crystals | Crystal Golem, Crystal Spider | Glow Beetle | The Crystal Titan |
| Purpur blocks, **lit in the End** | **Ashen Void** | burning islands with the ruins of a kingdom | Ash Knight, Ash Wraith | Cinder Ram | The Lord of Ash |

- Land, trees, ruins, plants, skies and creatures are all made in Blender. The land is drawn as a smooth surface, but you mine and build with it block by block as usual.
- It is never day there, so monsters come at any time. They wind up before they strike: step back and they miss. Bosses also leap and strike the ground (jump, or get 7 blocks away), and call for help at half health. They are rare, and drop diamonds, netherite and more.
- **Bonfires** heal you, and you come back there when you die. You can craft one: an iron sword over bone, coal, bone over three stones.
- **Coffins** hold treasure, and sometimes an Ash Wraith.
- Every world has its own iron, gold, diamond and soul ore (soul ore gives bottles of experience). Its wood makes planks and its rock works as cobblestone.
- Felling the foot of a tree or ruin brings all of it down.

The models, textures and skies come from the scripts in `blender/worlds`; `tools/make_dimensions.py` writes the data files.

### Christmas world
- It snows instead of raining, as often as it normally rains. Snow lies at most one layer deep, and water only freezes in snowy biomes. Deep snow and lake ice that older versions left in warm biomes disappear around players.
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
- Right-click a TV to open its menu. Scroll through the apps (YouTube, Twitch, Vimeo, Browser, Turn off), browse in the TV's own browser (YouTube ads are blocked), and press **▶ Play on TV** to show the page's video on that TV.
- Look at a TV and run `/tv play <link>`. Everyone nearby watches the same video, in sync. `/tv stop` turns it off.
- Links can be YouTube, a video file (`.webm`, `.mp4`, …) or any web page with a video on it, such as an attachment or an embedded player.
  The server opens the link first and refuses it if there is no video (pictures, audio, plain pages) or if it points to a private network address.
- YouTube ads are skipped automatically.
- The built-in Chromium can't decode H.264, so most `.mp4` files show "This video format can't be played here". YouTube and WebM always work.
- Sound gets quieter with distance and follows your Jukebox/Note Blocks volume. Up to 4 TVs play at once on each client.

### Mallard ducks
- Ducks replace chickens: they spawn wherever chickens would, and also by rivers and in swamps. Chickens already in a world stay, and thrown eggs still hatch chickens. Each one carries an AMD Radeon RX 9070 XT strapped to its back.
- Right-click a duck with an empty hand to take its card. It gets a new one 5 to 10 minutes later. Killing a duck also drops the card.
- In an anvil the card repairs any tool, weapon or armour piece by 25%, like any other repair material.
- The card is a 3D model with spinning fans, in your hand, in the inventory and on the duck's back.
- Seeds tempt ducks and make them breed. Ducklings hatch without a card and grow one later.
- Ducks lay eggs every 5 to 10 minutes, like chickens.

### Elves
- Up to 3 elves move into any village a player is in. They stay near the villager they arrived next to.
- Right-click an elf for a wrapped present, once per player per in-game day.
- Elf sounds are CC0 recordings from Freesound, credited in [CREDITS.md](CREDITS.md).

### Christmas animals
They spawn naturally by day and by night, breed, and drop Christmas treats. Every treat can always be eaten and gives a short effect.

| Animal | Where | Breeds with | Drops |
|---|---|---|---|
| Penguin (Santa hat and scarf) | Where sheep or pigs live, beaches, rivers, snowy plains | Raw cod | Hot Cocoa (Regeneration) |
| Reindeer (fairy lights on its antlers) | Where sheep or pigs live | Wheat | Gingerbread Cookie (Regeneration) |
| Christmas Hedgehog (a walking Christmas tree) | Where sheep or pigs live | Sweet berries | Peppermint (Haste) |
| Candy Cane Walrus | Where sheep or pigs live, beaches, rivers, snowy plains | Raw salmon | Candy Cane (Speed) |

### Christmas monsters
They spawn naturally in the dark, at night or in caves, in every biome where creepers do.

| Monster | Attack | Drops |
|---|---|---|
| Gingerbread Man | Fast, weak punches | Gumdrop (Jump Boost) |
| Nutcracker | Sabre | Golden Walnut (Absorption) |
| Evergrim, a Christmas tree | Slow, but hits hard | Star Cookie (Night Vision) |

### Jabba the Hutt
- Lives where sheep or pigs live, and in deserts. He crawls fast, makes a quiet noise about once a minute, leaves slime behind and lays a Jabba Egg every 5 to 10 minutes.
- Use a Jabba Egg on the ground to hatch a little Jabba, which stays little.
- Feed him green apples until hearts show (1 in 3 per apple): then he is yours. He follows you, sits when you right-click him, and green apples heal him. Two grown tame ones fed with green apples make an egg.
- Tame ones, big and little, spit at monsters within 12 blocks for 4 hearts. They never attack players, and the spit does not hurt any player or your other pets.
- **Inventory:** sneak and right-click your Jabba. He wears armor (it protects him, but you don't see it on him), fights with the weapon you give him (and still spits on the way), and has 27 slots to carry things. If he dies, he drops everything.
- **Goggles:** craft Jabba Goggles (leather, redstone, leather over glass pane, iron ingot, glass pane; the recipe unlocks when you first use something on a Jabba) and right-click your Jabba with them, or put them in his helmet slot. The phone's Jabba Cam app then shows what he sees, also when he works far away. You have to stand on the ground in the same dimension, and the picture stops when something hurts you.
- **Health:** hurt ones eat any food you hand them, eat food from their own pack, and slowly heal by themselves without any (1 health every 4 seconds).
- **Jobs:** give him a pickaxe, axe or shovel and press Mine, Chop or Dig. He crawls at least 800 blocks away from you, every player online and their beds, skips places where people have lived, and breaks real blocks there. There is no limit to how far he goes. He comes back to you, wherever you are then, when his pack is full or ten minutes of work are over, and tells you what he got. Press Home to call him back early. If he takes too long on his way back, he is teleported to you: after 1 minute plus 0.3 seconds for each block he is away, so 5 minutes from 800 blocks. If you are offline or in another dimension, he waits where he started.
- **Get items:** press Items in the same screen, search for almost anything in the game, choose how many and press Send. He crawls far out, finds or crafts it there and brings it back. He needs no tool; better things take him longer (2 seconds for common ones, 4 minutes for netherite), at most ten minutes for one trip plus the way.
- **Pick blocks:** click the blocks in the same screen that he should get. He goes to the depth or the biome where they are, shares his time and tools between them, and brings nothing else. With none picked he takes any ore, tree or sand, gravel, clay and mud.
- **Build schematics:** put a Litematica file (`.litematic`), a `.schem` or a structure `.nbt` into `.minecraft/schematics`, press Build in the same screen, pick the file and press Send. He goes out for all the blocks and comes back with them. Press Build again: you see the outline where you look, left-click turns it, right-click starts the work. He clears the spot (what was there is gone), builds the schematic block by block, checks it, puts right what is missing and tells you how many blocks are in their place. Files up to 4 MB and 4 million blocks of space work. What is inside chests, text on signs, and entities such as item frames are left out, and so are blocks nobody can have in survival. You can place the build in any dimension. Litematica itself is not needed.
- He only gets things in the Overworld, and 8 Jabbas can be out at once on a server.

### Green apples
- Leaves of any tree sometimes drop Green Apple Seeds (5%), both when you break them and when they decay. Plant the seeds on farmland.
- The plant grows in three stages. A fully grown one gives 5 green apples and 1 or 2 seeds; breaking it early gives the seed back. Bone meal works.
- Whole green apples fall out of trees near you now and then, and leaves sometimes drop one (2%).
- Green apples can be eaten, like red ones.
- Say "Green Apple" in chat and a 36-second video plays full screen, only for you. Press Enter to skip it. If you have a menu open, it waits until you close it.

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

## Updates for players
When a newer Jolly Mod is out, the title screen asks whether to install it. "Install" downloads it in the background and puts it in place when you close the game; "Not now" asks again the next time you start the game. `"autoUpdate": false` in `config/jollymod-server.json` turns the question off.

## Auto-update (dedicated servers)
- Every time the server starts, before Minecraft loads, the mod checks this repository's latest GitHub release.
- If it is newer, it downloads the jar, checks that it really is Jolly Mod of that version, puts it in place of the old jar and restarts the server into it. It runs in the same console window with the same exit code, so `start.bat` and restart loops keep working.
- While the server runs, it checks again every hour. If a new version is out and nobody is online, it saves and restarts into it straight away. If players are online, operators get a message with a button (or `/jollyupdate`) to restart now; otherwise it installs once the last player leaves.
- During that launch, everyone who joins sees what was added, taken from the release notes. The console shows them too.
- Turn it off with `"autoUpdate": false` in `config/jollymod-server.json`. `updateRepo` picks the GitHub repository.
- Players still need the same version on their own game, so send them the new jar.

## Configuration
- `config/jollymod-server.json` (server): turn each feature on or off, plus light density, Santa chance, presents per player, TPA warm-up and expiry, map-art limits and auto-update.
- `config/jollymod-phone.json` (client): the phone's settings. They are saved automatically.

## Building
```bash
./gradlew build
```
The output jar is `build/libs/jollymod-1.6.0.jar`. `libs/jcef-api.jar` is used only at compile time; it is extracted from the MCEF jar.

### Automated in-game test
```bash
JOLLY_TEST_IMAGE=/path/to/picture.png ./gradlew runClientGameTest
```
Add `JOLLY_TEST_NEW_ONLY=1` to test only the Christmas mobs, Jabba, green apples and their video, `JOLLY_TEST_NEW_ONLY=jobs` for Jabba's trips alone, or `JOLLY_TEST_NEW_ONLY=goggles` for his goggles, `build` for a schematic, or `dims` for the dimensions and Krampus.

This boots the game and creates a world. It then calls Santa, opens the phone apps, plays a video on a TV, cuts up two mobs and makes a map from the picture. It saves a screenshot of each step to `build/run/clientGameTest/screenshots/`.

### Models
The Christmas animals and monsters, their drops and the green apple plant are built, animated and exported by a script:
```bash
blender --background blender/jolly_models.blend --python blender/build_mobs.py
```
Jabba is a downloaded model (see `CREDITS.md`), bent, reduced and rigged by `blender/rig_jabba.py`, then made lighter by `blender/lighten_jabba.py`.

The phone, the TV, the duck, the elf, the graphics card and the Santa sleigh (with Santa, 5 reindeer and Rudolph) were modelled and animated in Blender. Source: `blender/jolly_models.blend`. They are exported as box models to `assets/jollymod/jollymodels/*.json`, and the mod builds their geometry, texture and the 20-frame flying animation at runtime.
