# Jolly Mod (Minecraft 26.3, Fabric)

A Christmas mod for a friends' server. Install the same jar on the server and on every player's client.

- **Requires:** Fabric Loader 0.20.1+, Fabric API 0.169.4+26.3, Java 25.
- **Bundled:** [MCEF Modern](https://modrinth.com/mod/mcef-modern) (LGPL-2.1, unmodified, by DimasKama) ships inside the jar for the phone's web browser. At first launch it downloads Chromium (about 150 MB) in the background. Its source is at https://github.com/DimasKama/mcef-modern; to swap in your own build, drop a newer `mcef-modern` jar in `mods/` (Fabric uses the higher version).
- **Ad blocking:** every website in the phone and TV browsers is filtered with the lists uBlock Origin uses (its own lists, EasyList and EasyPrivacy). The game downloads them from uBlock Origin's server every 4 days into `config/jollymod-adblock/`.

## Keybinds (change them under Controls → Jolly Mod)

| Key | Action |
|-----|--------|
| `J` | Take out the JollyPhone (press again or Esc to put it away) |
| `Z` | Call your gubbies (same as `/gubby`) |
| `V` | Swap your held item with your left pocket |
| `X` | Swap your held item with your right pocket |

## Features

### JollyPhone
<img src="docs/gifs/phone.gif" width="480" alt="Taking out the phone and tapping an app">

An iPhone-style phone that opens from a keybind. It is not an inventory item. Other players see it in your hand while it is out.
- **Messages:** private chats with anyone online, plus an "Everyone" group. Players without the mod receive messages in chat.
  - Tap **+** to send a photo: one from the phone's camera roll, or any picture from your computer. Photos are shrunk to a small JPEG (512 px, 256 KB max) before sending.
- **Holding it:** you take the phone out of your pocket, it comes up in both hands and the screen turns on. Your finger taps what you click, and an app opens when the finger touches it. Other players see you take it out and put it away. The hands are animated in Blender (`blender/build_anims.py`). While it is out, the hotbar and health bars are hidden. The UI is drawn with smooth, anti-aliased shapes and your system font at full screen resolution.
- **Browser:** a real Chromium browser (Google by default) drawn inside the game, with a URL bar, back/forward, bookmarks and reload. It never opens an external browser. Powered by the bundled MCEF.
- **Settings:** works like iOS. Airplane mode, notifications, Do Not Disturb, sounds and haptics, dark mode, brightness, phone size, 6 wallpapers, 6 frame colours, lock screen with Face ID, battery percentage, 24-hour clock, homepage, and device name.
- **Other apps:** People (the server-verified player list), Teleport, Santa Tracker, Weather, Clock (with a stopwatch), Maps (coordinates, compass and a nearby-player radar), Camera (a live viewfinder of what you look at; photos contain only the world, with no HUD, hand or phone, and are saved to `.minecraft/jollymod/photos/`), Photos, Calculator and Notes.
- Notifications appear in the Dynamic Island and as a banner on your HUD while the phone is put away.

### Elytra slot
<img src="docs/gifs/elytra.gif" width="400" alt="An elytra goes into its own slot, over a chestplate">
<img src="docs/gifs/glide.gif" width="400" alt="Gliding in diamond armor">

The inventory has an extra slot for an elytra, above the off hand. Wear a chestplate with it: both work and both show. It wears out and drops on death like other gear. Mending does not reach it there; put the elytra in the chest slot or your hand for that.

### Pockets
<img src="docs/gifs/pockets.gif" width="480" alt="A sword and a torch go into the pockets">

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

### Sword blocking and parries
<img src="docs/gifs/parry.gif" width="400" alt="Parrying a hit">
<img src="docs/gifs/arrow.gif" width="400" alt="Parrying an arrow">
<img src="docs/gifs/swing.gif" width="400" alt="Swinging at the ground while blocking, as in 1.7">

Hold right click with any sword to block, everywhere: half the damage from the front, no wear on the sword, and you walk slowly. What is in your second hand goes first, so shields and torches still work.

- **1.7 animations:** the sword is held across the body like in 1.7. Hold left click as well and it keeps hitting the block you look at, for other players too. It is only for show: nothing breaks.
- **Parry:** raise the sword just before you are hit (within 0.3 seconds) and nothing gets through. The picture freezes for a moment under a white flash.
- **Hits:** attackers within 6 blocks, mobs or players, are thrown back and get 1.5 times their own damage.
- **Arrows and other projectiles** fly to where you look, faster, and count as yours. Ender pearls and fishing hooks can't be parried.
- Clicking fast does not help: raised again within 0.6 seconds, the sword only blocks. After a parry the next one can follow at once.
- Minecraft's *Hide Lightning Flashes* setting also makes the white flash faint.

### Shield bash
<img src="docs/gifs/bash.gif" width="400" alt="Shield bash">

The shield still blocks everything from the front, and does one thing a sword can't. Hold right click to raise it, then:

- **Left click: bash.** You lunge forwards and hit everything in front of you for 3 damage. Enemies are pushed back, slowed, and can't hit for a second; players also can't block for 1.5 seconds. Once a second.
- Each hit costs the shield one point of durability. A sword can parry the bash.

### Christmas world
<img src="docs/gifs/santa.gif" width="480" alt="Santa flies over and drops presents">

- It snows instead of raining, as often as it normally rains. Snow lies at most one layer deep, and water only freezes in snowy biomes. Deep snow and lake ice that older versions left in warm biomes disappear around players.
- Trees near players get twinkling Christmas lights in 4 styles: multicolour, warm white, red/green and blue/white. You can also place lights yourself from the "Jolly Mod" creative tab.
- **Santa:**
  - Each night there is a chance (30% by default) that Santa visits. On Dec 24 and 25 he always comes.
  - His animated sleigh flies over each group of players, plays Jingle Bells, and drops presents.
  - Right-click a present to open it. Some hold the Festive Disc: put it in a jukebox to hear "Last Christmas" on note blocks.
  - If you sleep through his visit, you find presents next to you in the morning.
- **Christmas tree:** `_ gold _` / `red dye, spruce sapling, red dye` / `_ spruce log _` (it unlocks with your first spruce sapling). Put it within 8 blocks of your bed with some room in front and go to sleep: you watch Santa sneak in and leave three presents. One visit a night; leave the bed and it is over.
- **Sled:** `string _ _` / 3 planks / 3 iron ingots. Fast on snow and ice, slow on anything else, and best downhill.
- Admin commands: `/jolly santa` (call Santa now) and `/jolly decorate <radius>`.

### Players in VR
Play in VR with [Vivecraft](https://github.com/Vivecraft/VivecraftMod) (a separate mod, not included) and everybody else with Jolly Mod sees your head, hands, arms and body move, on an ordinary screen and without Vivecraft. The server and the player in VR need Jolly Mod too. In Vivecraft's seated mode you look like any other player.

With our own fork of Vivecraft, players in VR have no legs and move by pushing themselves along with their hands. Everybody with Jolly Mod sees that, too. They mine as fast in the air as on the ground.

Controls in VR:
- **Radial menu** (B): our fork adds the phone, the call for your gubbies and both pockets to its free places, once. With the original Vivecraft, add them yourself in its radial menu settings.
- **Phone:** point at it with your main hand and pull the trigger. It is in your other hand with our fork, and floats in front of you with the original. The keyboard opens when you tap a text field; on web pages, open it yourself (hold Y).
- **Cars:** the grips shift up (left) and down (right).

### TV
<img src="docs/gifs/tv.gif" width="480" alt="A video on the TV">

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
<img src="docs/gifs/ducks.gif" width="480" alt="Mallard ducks and an elf">

- Ducks replace chickens: they spawn wherever chickens would, and also by rivers and in swamps. Chickens already in a world stay, and thrown eggs still hatch chickens. Each one carries an AMD Radeon RX 9070 XT strapped to its back.
- Right-click a duck with an empty hand to take its card. It gets a new one 5 to 10 minutes later. Killing a duck also drops the card.
- In an anvil the card repairs any tool, weapon or armour piece by 25%, like any other repair material.
- The card is a 3D model with spinning fans, in your hand, in the inventory and on the duck's back.
- Seeds tempt ducks and make them breed. Ducklings hatch without a card and grow one later.
- Ducks lay eggs every 5 to 10 minutes, like chickens.

### Gubbies
White, rabbit-like pets that live where sheep or pigs do.

- **Taming:** give one carrots until hearts appear. Carrots also heal it, and two tame ones breed.
- It follows you. Right-click it to make it sit, and again to get up.
- **Bring them:** press `Z` or run `/gubby` and all your gubbies come to you, from anywhere. Those that sit stay sitting.

### Elves
- Up to 3 elves move into any village a player is in. They stay near the villager they arrived next to.
- Right-click an elf for a wrapped present, once per player per in-game day.
- Elf sounds are CC0 recordings from Freesound, credited in [CREDITS.md](CREDITS.md).

### Christmas animals
<img src="docs/gifs/animals.gif" width="480" alt="The Christmas animals">

They spawn naturally by day and by night, breed, and drop Christmas treats. Every treat can always be eaten and gives a short effect.

| Animal | Where | Breeds with | Drops |
|---|---|---|---|
| Penguin (Santa hat and scarf) | Where sheep or pigs live, beaches, rivers, snowy plains | Raw cod | Hot Cocoa (Regeneration) |
| Reindeer (fairy lights on its antlers) | Where sheep or pigs live | Wheat | Gingerbread Cookie (Regeneration) |
| Christmas Hedgehog (a walking Christmas tree) | Where sheep or pigs live | Sweet berries | Peppermint (Haste) |
| Candy Cane Walrus | Where sheep or pigs live, beaches, rivers, snowy plains | Raw salmon | Candy Cane (Speed) |

### Cars
<img src="docs/gifs/drift.gif" width="400" alt="Drifting">
<img src="docs/gifs/crash.gif" width="400" alt="Crashing into a wall">

Eight real cars, modelled in Blender at real size (1 block = 1 metre): smooth, shiny bodies with real grilles, lights and wheels, and a full interior of its own in each one, with seats, a dashboard, glowing screens, a gear lever that tilts as you shift and a steering wheel that turns as you steer, with the driver's hands on it. The wheels spin, the front ones steer, and the body leans out of bends, squats when you speed up and dips its nose when you brake. The windows are tinted glass, so you can see who is inside.

- **Driving:** right-click a car to get in. **W** gas, **S** brake, **A/D** steer, **Space** handbrake (tap it for a quick pull, hold it to keep it on), **Shift** get out.
- **Manual gearbox:** while you drive, the **scroll wheel** shifts gears instead of changing your hotbar slot: scroll up to go R → N → 1 → 2 → 3 → 4 → 5, down to come back. Each gear has its own top speed (1st about a quarter of the car's top speed, 5th all of it), and low gears pull hardest. In **N** the engine just revs. In **R**, W drives backwards. Shift down at speed and the engine brakes you down to that gear's speed. A dashboard at the bottom right shows your speed, the gear, the fuel and the car's condition.
- **Fuel:** cars run on fuel. A full tank lasts roughly 6,500 to 11,000 blocks depending on the car (the Trans Am, the Revuelto and the Jesko are thirstiest). Right-click a car with **coal or charcoal** to add an eighth of a tank, or a **block of coal** for a full tank and a bit. With an empty tank it won't drive.
- **Breaking things in your way:** small things don't stop a car. It drives straight through bamboo, cactus, sugar cane, flowers, grass, saplings, bushes, cobwebs, mushrooms, vines, dripleaves and dripstone, and breaks them (they drop as items). Crops and anything solid still stop it.
- **Crashes:** hit a wall or another car hard and the car is damaged where it was hit: a knock in the nose bends the front bumper and pops the hood, one in the side takes the door and its mirror. A damaged part first bends and hangs loose. Hit it again, or harder, and it breaks off and flies away: bumpers, hood, trunk lid, front doors, mirrors, the glass (it shatters), the wing or star, and in a big crash even a wheel. At speed the wind can tear off a loose hood, trunk lid, door or bumper too. Under the hood and the trunk lid there is an engine or a luggage space. A bent wheel pulls the car to its side and grips less, and a worn car is slower. It all stays that way until you repair the car. People inside get hurt in a hard crash. A badly damaged car smokes, and a wrecked one (or one missing a wheel) burns and won't drive.
- **Repairs:** right-click a car with iron ingots. Each one takes away a quarter of its damage, and parts that fell off are back once it is whole. A picked-up car keeps its fuel and damage on the item.
- **Passengers:** right-click a car someone is already in to take the next free seat. Players and mobs can ride along. The first one in drives. If the driver gets out, the next passenger takes the wheel. Everyone gets out beside their own seat.
- **Handling:** cars have weight and tyres that slip. The steering wheel takes a moment to turn, and less of it is used the faster you go, so brake before a tight bend. Too fast, and the car runs wide. Pulling or braking hard leaves less grip for turning. Off the gas a car rolls on for a long way, and hills slow it down or pull it along. Sports cars and up grip better. From behind, the view trails the car and swings out in bends.
- **Drifting:** hold Space while you steer at speed. The back loses grip and slides out, with tyre smoke and screeching tyres that get louder the harder you slide. The front wheels steer against the slide by themselves. Let go of Space and the steering keys to straighten out. The handbrake also slows the car, a little less than the foot brake.
- **Engine sounds:** every car has its own engine: the Civic's buzzy turbo four, the Trans Am's lumpy old V8, the Mustang's burbling V8, the Supra's straight six, the Maybach's hushed V12, the Revuelto's smooth V12 and the Jesko's hard twin-turbo V8. The Cybertruck has no engine: its motors hum and need no starter. They are all tuned deep and soft, so long drives don't grate. The engine cranks and starts when someone takes the wheel, and dies away when they get out. The revs climb with your speed in each gear, drop when you shift up, run free in neutral, fall off when you lift off the gas and flare in a drift.
- **Hills, jumps and rolling over:** a car leans with the slope it is on. Go over a crest fast enough and it takes off; a hard landing damages it. A hard hit in the side, or launching off a steep bank, rolls it over, onto its side or its roof, and the view from inside rolls with it. A car on its side doesn't drive: hold **A** or **D** to rock it back onto its wheels, or get out and right-click it to push it over. A crash also shoves and spins the other car.
- Cars climb one block, don't take fall damage, and run over animals, monsters and players in the way, harder the faster you go: most animals die at once, and mobs no longer stop the car. Punch one 5 times (or once in creative) to pick it up as an item. Use the item on the ground to park it.
- **Getting one:** cars are crafted, see below.

| Car | Class | Top speed | Seats | Engine (crafting) |
|---|---|---|---|---|
| Honda Civic Type R | Normal | 220 km/h | 4 | Engine |
| 1981 Pontiac Firebird Trans Am | Normal | 190 km/h | 4 | Engine |
| Tesla Cybertruck | Normal | 209 km/h | 5 | Engine |
| Ford Mustang GT | Sports car | 290 km/h | 4 | Turbo Engine |
| 2026 Toyota GR Supra | Sports car | 295 km/h | 2 | Turbo Engine |
| Mercedes-Maybach S 680 | Sports car | 270 km/h | 4 | Turbo Engine |
| Lamborghini Revuelto | Supercar | 350 km/h | 2 | V12 Engine |
| Koenigsegg Jesko | Hypercar | 500 km/h | 2 | V12 Engine |

**Crafting** (all shaped, in a crafting table):
- **Wheel** ×4: coal or charcoal on the 4 sides of an iron ingot.
- **Engine:** `iron iron iron` / `piston furnace piston` / `iron redstone iron`.
- **Turbo Engine:** `gold, redstone block, gold` / `blaze powder, engine, blaze powder` / `gold, redstone block, gold`.
- **V12 Engine:** `diamond, blaze rod, diamond` / `ender pearl, turbo engine, ender pearl` / `diamond, blaze rod, diamond`.
- **Every car:** `wheel, glass pane, wheel` / `iron, ENGINE, iron` / `wheel, EXTRA, wheel`, with the engine and extra item below.

| Car | Engine | Extra (bottom middle) |
|---|---|---|
| Honda Civic Type R | Engine | Red dye |
| 1981 Pontiac Firebird Trans Am | Engine | Gold ingot |
| Tesla Cybertruck | Engine | Block of iron |
| Ford Mustang GT | Turbo Engine | Blue dye |
| 2026 Toyota GR Supra | Turbo Engine | Redstone |
| Mercedes-Maybach S 680 | Turbo Engine | Block of gold |
| Lamborghini Revuelto | V12 Engine | Diamond |
| Koenigsegg Jesko | V12 Engine | Netherite ingot |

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
The output jar is `build/libs/jollymod-3.0.0.jar`. `libs/jcef-api.jar` is used only at compile time; it is extracted from the MCEF jar.

### Automated in-game test
```bash
JOLLY_TEST_IMAGE=/path/to/picture.png ./gradlew runClientGameTest
```
Set `JOLLY_TEST_NEW_ONLY` to run one test: `gubby`, `phone`, `cars`, `cardamage`, `drive`, `flip`, `shield`, `parry`, `elytra`, `disc`, `sled`, `visit`, `vr` and others (see `JollyClientGameTest.runTest`). `-PtestDir=NAME` gives a test its own folder in `build/run`, so that two can run at the same time.

This boots the game and creates a world. It then calls Santa, opens the phone apps, plays a video on a TV and makes a map from the picture. It saves a screenshot of each step to `build/run/clientGameTest/screenshots/`.

### Models
The Christmas animals and their drops are built, animated and exported by a script:
```bash
blender --background blender/jolly_models.blend --python blender/build_mobs.py
```
The gubby is a downloaded model (see `CREDITS.md`), cut into parts that move by `blender/convert_gubby.py`.

The eight cars are built by `blender/build_cars.py` (source: `blender/jolly_cars.blend`, preview: `blender/cars_preview.png`), and their engine and tyre sounds are synthesised by `blender/build_car_sounds.py`:
```bash
blender --background blender/jolly_cars.blend --python blender/build_cars.py
blender --background --python blender/build_car_sounds.py
blender --background --python "$PWD/blender/build_anims.py"
```

`build_anims.py` makes the animations of the phone (source: `blender/jolly_anims.blend`) and exports them to `assets/jollymod/anims/*.bin`; the game plays them on its own models.

The phone, the TV, the duck, the elf, the graphics card and the Santa sleigh (with Santa, 5 reindeer and Rudolph) were modelled and animated in Blender. Source: `blender/jolly_models.blend`. They are exported as box models to `assets/jollymod/jollymodels/*.json`, and the mod builds their geometry, texture and the 20-frame flying animation at runtime.
