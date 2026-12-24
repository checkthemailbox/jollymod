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
<img src="docs/gifs/phone.gif" width="480" alt="Taking out the phone and tapping an app">

An iPhone-style phone that opens from a keybind. It is not an inventory item. Other players see it in your hand while it is out.
- **Messages:** private chats with anyone online, plus an "Everyone" group. Players without the mod receive messages in chat.
  - Tap **+** to send a photo: one from the phone's camera roll, or any picture from your computer. Photos are shrunk to a small JPEG (512 px, 256 KB max) before sending.
- **Holding it:** you take the phone out of your pocket, it comes up in both hands and the screen turns on. Your finger taps what you click, and an app opens when the finger touches it. Other players see you take it out and put it away. The hands are animated in Blender (`blender/build_anims.py`). While it is out, the hotbar and health bars are hidden. The UI is drawn with smooth, anti-aliased shapes and your system font at full screen resolution.
- **Browser:** a real Chromium browser (Google by default) drawn inside the game, with a URL bar, back/forward, bookmarks and reload. It never opens an external browser. Powered by the bundled MCEF.
- **Settings:** works like iOS. Airplane mode, notifications, Do Not Disturb, sounds and haptics, dark mode, brightness, phone size, 6 wallpapers, 6 frame colours, lock screen with Face ID, battery percentage, 24-hour clock, homepage, and device name.
- **Other apps:** People (the server-verified player list), Teleport, Santa Tracker, Jabbas (where each of your Jabbas is, what he is doing and which way to go), Jabba Cam (see through the goggles of your Jabba), Jabba Bag (what your Jabba wears and carries, and his health), Weather, Clock (with a stopwatch), Maps (coordinates, compass and a nearby-player radar), Camera (a live viewfinder of what you look at; photos contain only the world, with no HUD, hand or phone, and are saved to `.minecraft/jollymod/photos/`), Photos, Calculator and Notes.
- **Jolly Eats:** order food and pay with ores: coal, copper, iron, gold, redstone, lapis, quartz, amethyst, emeralds, diamonds or ancient debris, as items, raw or as ore blocks. An elf brings it in a bag; right-click the bag to take the food out.
- **Jabba Races:** call five Jabbas and they put up a race track on flat, untouched land near you. Bet up to 64 of any ore on one of them; the odds show how good each one is, and a win pays in the same ore. When you leave, the track goes and the land is as it was.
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

### Calora
<img src="docs/gifs/arrive.gif" width="400" alt="Going through the portal and swooping down to the city">
<img src="docs/gifs/wheel.gif" width="400" alt="The weapon wheel">
<img src="docs/gifs/guns.gif" width="400" alt="Firing and reloading a rifle">
<img src="docs/gifs/steal.gif" width="400" alt="Dragging a driver out of a car">

Calora is a dimension with an endless sunny coast: a big city with towers, a neon hotel strip and beaches, and around it suburbs, docks, farms, marshes and parks, joined by roads with traffic. Build a portal frame like a nether portal (any size with room for 2 x 3 blocks inside) from **pink concrete** and light the inside with flint and steel. You arrive in the street.

- **Arriving:** a sunset fades in over your view in the portal (two seconds, in every game mode), then you swoop down to the city from the sky. Moving makes it faster. With Distortion Effects (Accessibility Settings) at 0% there is only the fade.
- **Third person:** the camera sits over your shoulder and follows smoothly. F5 still changes it.
- **Guns:** pistol, SMG, rifle, shotgun and sniper rifle. Hold right-click to aim down the sights (the sniper rifle has a scope), left-click to fire, R to reload. You see both hands on the gun, also in first person: the magazine comes out, a fresh one goes in and the slide or bolt is pulled, and the shotgun is loaded shell by shell. You start with a pistol. Hits to the head count double.
- **Weapon wheel:** in Calora, hold **Left Alt** (you can change the key in Controls), point at a gun with the mouse and let go. It finds guns in your whole inventory, and the bottom slice puts the gun away.
- **Stores:** gas stations (F on the radar) and gun shops (G) have a clerk, and gas stations have customers and goods on the shelves. With no gun in your hand, right-click the clerk to buy with emeralds, or left-click something on a shelf.
- **Robberies:** aim at a clerk until the till is empty. The alarm brings two stars, also when you stop halfway. Some gun shop clerks shoot back. A till fills up again after ten minutes.
- **Offices:** the towers and apartment blocks have desks on every floor. People in suits type, talk on the phone and take breaks at the water cooler, and run when there is trouble. Towers from an older version get their desks when you come near; a floor where you built something stays as it is.
- **People** run and scream when you aim at them, shoot or hurt somebody. Some put their hands up or drop to the ground, drivers leave their cars, and they jump out of the way of a fast car.
- **Stars:** crimes earn one to six stars. Police come by car and on foot, and from four stars on SWAT comes too. Stay out of sight to lose them. Get caught and you wake at the police station, get knocked out and you wake at the hospital. One stolen car brings nobody; three within a few minutes do.
- **Radar:** the map in the corner shows streets, police, hospitals (H), police stations (P), gun shops, gas stations and the way home (E).
- **Calora app:** in the city the phone has an app for work, homes and heists. The way is marked with "!" on the radar.
  - **Jobs:** drive as a courier (three deliveries) or a taxi driver, and get paid in emeralds.
  - **Apartments:** buy a flat by the beach. It comes furnished, with a bed and a heist board, and it stays yours.
  - **Heists:** a hotel, a bank and the police's evidence room each have a vault. Put the drill on it, get it going again when it jams, hold off the police, and carry the bags to the drop-off.
- **Way home:** while you are there, the phone (`J`) has one more app. Stand on open ground and tap it: it takes you back to where you entered Calora, or to your spawn point if you came by command. The pink portals at gas stations in older worlds still work, but new ones are no longer built.
- **Stealing a car:** right-click a stopped car with somebody in it. You walk to the driver's door, open it (or break the window, always with a gun in your hand), drag the driver out and get in. The driver ends up on the street. If there is no room at the door, the driver gets out at once.
- **Look:** sun shadows, reflections on the streets, waves and foam on the water, glow, sun rays and film colors, only in Calora. Turn it off with `caloraShaders` in the config. It turns itself off while an Iris shader pack is in use.

Worlds that used the five older dimensions (Frostgrave, Bloodmire, Hollow Woods, Crystal Depths, Ashen Void) lose them, with their blocks, items and creatures.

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

### Grappling hook
`_ iron ingot, tripwire hook` / `_ lead, iron ingot` / `stick _ _` (it unlocks with your first lead or tripwire hook). Right-click throws it up to 42 blocks. In a wall or a ledge it pulls you up to it; in a mob it pulls the mob to you, small and normal ones only: the wither, the ender dragon and other big ones shake it off.

### Shield bash and throw
<img src="docs/gifs/bash.gif" width="400" alt="Shield bash">
<img src="docs/gifs/throw.gif" width="400" alt="Shield throw">

The shield still blocks everything from the front, and does two things a sword can't. Hold right click to raise it, then:

- **Left click: bash.** You lunge forwards and hit everything in front of you for 3 damage. Enemies are pushed back, slowed, and can't hit for a second; players also can't block for 1.5 seconds. Once a second.
- **Sneak + left click: throw.** It deals 7 damage, bounces to up to three enemies and flies back into your hand, through walls if it must. Pets, team mates and bystanders are not picked as targets. Without it you can't block.
- Each hit costs the shield one point of durability. Banners stay on it in the air. A sword can parry both.
- If you change dimension, leave the game or die while it flies, you get it back.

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
- **Snowball cannon:** `3 iron ingots` / `snow block, dispenser, leather` / `_ _ leather`. Sneak and right-click to fill it with up to 64 snowballs (or click snowballs onto it in the inventory). Right-click presses four of them into one huge snowball that knocks over whatever is near where it lands.
- Admin commands: `/jolly santa` (call Santa now) and `/jolly decorate <radius>`.

### Players in VR
Play in VR with [Vivecraft](https://github.com/Vivecraft/VivecraftMod) (a separate mod, not included) and everybody else with Jolly Mod sees your head, hands, arms and body move, on an ordinary screen and without Vivecraft. The server and the player in VR need Jolly Mod too. In Vivecraft's seated mode you look like any other player.

With our own fork of Vivecraft, players in VR have no legs and move by pushing themselves along with their hands. Everybody with Jolly Mod sees that, too. They mine as fast in the air as on the ground.

Controls in VR:
- **Guns, snowball cannon, grappling hook and thrown shield** go where your hand points. A spot of light shows where a gun aims. The trigger fires, and the button for "use" (A) reloads.
- **Radial menu** (B): our fork adds the phone, weapon wheel, reload, whistle and both pockets to its free places, once. With the original Vivecraft, add them yourself in its radial menu settings. Whistle beside your Jabba opens his menu (inventory, mining, building).
- **Phone:** point at it with your main hand and pull the trigger. It is in your other hand with our fork, and floats in front of you with the original. The keyboard opens when you tap a text field; on web pages, open it yourself (hold Y).
- **Weapon wheel:** point at a gun and pull the trigger.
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

### Christmas monsters
<img src="docs/gifs/monsters.gif" width="480" alt="The Christmas monsters at night">

They spawn naturally in the dark, at night or in caves, in every biome where creepers do.

| Monster | Attack | Drops |
|---|---|---|
| Gingerbread Man | Fast, weak punches | Gumdrop (Jump Boost) |
| Nutcracker | Sabre | Golden Walnut (Absorption) |
| Evergrim, a Christmas tree | Slow, but hits hard | Star Cookie (Night Vision) |

### Jabba the Hutt
<img src="docs/gifs/farm.gif" width="480" alt="Jabba harvests a farm and plants it again">

- Lives where sheep or pigs live, and in deserts. He crawls fast, makes a quiet noise about once a minute, leaves slime behind and lays a Jabba Egg every 5 to 10 minutes.
- Use a Jabba Egg on the ground to hatch a little Jabba, which stays little.
- Feed him green apples until hearts show (1 in 3 per apple): then he is yours. He follows you, sits when you right-click him, and green apples heal him. **One Jabba for each player:** while yours lives you can't tame another. Those who had several before keep them, but only one can work at a time.
- Tame ones, big and little, spit at monsters within 12 blocks for 4 hearts. They never attack players, and the spit does not hurt any player or your other pets.
- **Inventory:** sneak and right-click your Jabba. He wears armor (it protects him, but you don't see it on him), fights with the weapon you give him (and still spits on the way), and has 27 slots to carry things. If he dies, he drops everything.
- **Outfits:** craft him a Santa hat, sunglasses or a top hat (the recipes unlock when you first use something on a Jabba) and right-click him with it. Shears take them off again.
- **Goggles:** craft Jabba Goggles (leather, redstone, leather over glass pane, iron ingot, glass pane; the recipe unlocks when you first use something on a Jabba) and right-click your Jabba with them, or put them in his helmet slot. The phone's Jabba Cam app then shows what he sees, also when he works far away. You have to stand on the ground in the same dimension, and the picture stops when something hurts you.
- **Health:** hurt ones eat any food you hand them, eat food from their own pack, and slowly heal by themselves without any (1 health every 4 seconds).
- **Jobs:** give him a pickaxe, axe or shovel and press Mine, Chop or Dig. He crawls at least 800 blocks away from you, every player online and their beds, skips places where people have lived, and breaks real blocks there. There is no limit to how far he goes. He comes back to you, wherever you are then, when his pack is full or ten minutes of work are over, and tells you what he got. Press Home to call him back early. If he takes too long on his way back, he is teleported to you: after 1 minute plus 0.3 seconds for each block he is away, so 5 minutes from 800 blocks. If you are offline or in another dimension, he waits where he started.
- **Farm:** take him to your farm and press Farm. He puts down a chest of his own beside it, harvests what is ripe within 24 blocks (6 up or down), plants it again from the seeds and puts the harvest into the chest. He knows wheat, carrots, potatoes, beetroots, nether wart, cocoa, sweet berries, green apples, pumpkins, melons, sugar cane, cactus and bamboo. When a chest is full he puts down another, up to four. He stays there, also after a restart, until you press Home or whistle, and it works in every dimension. Like the plants themselves he only works while the land around the farm is loaded.
- **Get items:** press Items in the same screen, search for a building block, choose how many and press Send. He crawls far out to where the raw block is found, breaks it there one by one (an iron tool at the speed of a player, no tool of yours needed), crafts the rest out of it and brings it back: oak logs for oak planks, sand for glass, quartz ore for quartz blocks. Crafting takes 4 seconds for each common block and more for better ones. Plants, leaves, mushrooms, ice, coral, moss and cave blocks he gathers in their own land, and for wool he shears wild sheep (none on a leash or with a name). Bone meal he composts from leaves, 21 for each, so 48 is the most for one trip; dyes he makes from flowers. The few things he has no way to, such as prismarine, sponges, honey and candles, take him 12 seconds each or more, and so does the rest when he does not find enough. At most 256 blocks to break (1024 leaves) and an hour of crafting for one trip. He works on while you are offline, as long as the server runs. If he finds too little he brings what he has. On the list are the game's own building and decoration blocks, and bone meal, sticks, flint, clay balls, bricks, paper, charcoal and dyes: no swords, tools, armor, bows or food, and no ore, blocks of metal or gems, TNT or machines.
- **Nether and End blocks:** for blocks from the Nether (netherrack, quartz, glowstone, crimson and warped wood and so on) he goes through a Nether portal within 128 blocks. For blocks from the End (end stone, purpur, chorus, end rods) he goes through a lit End portal, which he knows once somebody has lit it or been near it since version 1.15.0; until then they are not on the list. Without the portal he can't get them, nor a schematic with such blocks in it.
- **Pick blocks:** click the blocks in the same screen that he should get. He goes to the depth or the biome where they are, shares his time and tools between them, and brings nothing else. With none picked he takes any ore, tree or sand, gravel, clay and mud.
- **Build schematics:** put a Litematica file (`.litematic`), a `.schem` or a structure `.nbt` into `.minecraft/schematics`, press Build in the same screen, pick the file and press Send. He goes from place to place for the blocks, first in the Overworld, then through the portals to the Nether and the End if it needs blocks from there, and comes back when he has them all. He breaks up to 256 of each kind himself; more only takes him longer. Press Build again: you see the outline where you look, left-click turns it, right-click starts the work. He remembers the land, clears the spot (nobody gets those blocks; what is in chests falls out), builds the schematic block by block (about 2 or 3 blocks a second, faster from 12,000 blocks on), checks it, puts right what is missing and tells you how many blocks are in their place. Files up to 4 MB and 4 million blocks of space work. What is inside chests, text on signs, and entities such as item frames are left out, and so are blocks nobody can have in survival. You can place the build in any dimension. Litematica itself is not needed.
- **Destroy builds:** Jabba remembers the last 32 things he built and the land that was there before, also when you stopped him halfway. Press Destroy in the same screen, pick a build and press Destroy twice. He goes there from anywhere in the same dimension, takes everything away from the top down and puts the old land back: stone, trees and all. His own blocks are gone for good; blocks that somebody added since, and what is in chests, fall out as items. What was in chests before he built does not come back into them. For builds from before version 1.16.0 he does not know the land, and only takes his own blocks away. His memory dies with him.
- He sets off for things only in the Overworld, and 8 Jabbas can be out at once on a server.

### Cars
<img src="docs/gifs/drift.gif" width="400" alt="Drifting">
<img src="docs/gifs/crash.gif" width="400" alt="Crashing into a wall">

Eight real cars, modelled in Blender at real size (1 block = 1 metre): smooth, shiny bodies with real grilles, lights and wheels, and a full interior of its own in each one, with seats, a dashboard, glowing screens, a gear lever that tilts as you shift and a steering wheel that turns as you steer, with the driver's hands on it. The wheels spin, the front ones steer, and the body leans out of bends, squats when you speed up and dips its nose when you brake. The windows are tinted glass, so you can see who is inside.

- **Driving:** right-click a car to get in. **W** gas, **S** brake, **A/D** steer, **Space** handbrake (tap it for a quick pull, hold it to keep it on), **Shift** get out.
- **Manual gearbox:** while you drive, the **scroll wheel** shifts gears instead of changing your hotbar slot: scroll up to go R → N → 1 → 2 → 3 → 4 → 5, down to come back. Each gear has its own top speed (1st about a quarter of the car's top speed, 5th all of it), and low gears pull hardest. In **N** the engine just revs. In **R**, W drives backwards. Shift down at speed and the engine brakes you down to that gear's speed. A dashboard at the bottom right shows your speed, the gear, the fuel and the car's condition.
- **Fuel:** cars run on fuel. A full tank lasts roughly 6,500 to 11,000 blocks depending on the car (the Trans Am, the Revuelto and the Jesko are thirstiest). Right-click a car with **coal or charcoal** to add an eighth of a tank, or a **block of coal** for a full tank and a bit. With an empty tank it won't drive. Cars found in the wild have some fuel left, plus a few dents.
- **Breaking things in your way:** small things don't stop a car. It drives straight through bamboo, cactus, sugar cane, flowers, grass, saplings, bushes, cobwebs, mushrooms, vines, dripleaves and dripstone, and breaks them (they drop as items). Crops and anything solid still stop it.
- **Crashes:** hit a wall or another car hard and the car is damaged where it was hit: a knock in the nose bends the front bumper and pops the hood, one in the side takes the door and its mirror. A damaged part first bends and hangs loose. Hit it again, or harder, and it breaks off and flies away: bumpers, hood, trunk lid, front doors, mirrors, the glass (it shatters), the wing or star, and in a big crash even a wheel. At speed the wind can tear off a loose hood, trunk lid, door or bumper too. Under the hood and the trunk lid there is an engine or a luggage space. A bent wheel pulls the car to its side and grips less, and a worn car is slower. It all stays that way until a mechanic fixes the car. People inside get hurt in a hard crash. A badly damaged car smokes, and a wrecked one (or one missing a wheel) burns and won't drive.
- **Ownership:** the first player to drive a car (or to park one from an item) owns it. A picked-up car keeps its fuel, damage and owner on the item.
- **Passengers:** right-click a car someone is already in to take the next free seat. Players and mobs can ride along. The first one in drives. If the driver gets out, the next passenger takes the wheel. Everyone gets out beside their own seat.
- **Handling:** cars have weight and tyres that slip. The steering wheel takes a moment to turn, and less of it is used the faster you go, so brake before a tight bend. Too fast, and the car runs wide. Pulling or braking hard leaves less grip for turning. Off the gas a car rolls on for a long way, and hills slow it down or pull it along. Sports cars and up grip better. From behind, the view trails the car and swings out in bends.
- **Drifting:** hold Space while you steer at speed. The back loses grip and slides out, with tyre smoke and screeching tyres that get louder the harder you slide. The front wheels steer against the slide by themselves. Let go of Space and the steering keys to straighten out. The handbrake also slows the car, a little less than the foot brake.
- **Engine sounds:** every car has its own engine: the Civic's buzzy turbo four, the Trans Am's lumpy old V8, the Mustang's burbling V8, the Supra's straight six, the Maybach's hushed V12, the Revuelto's smooth V12 and the Jesko's hard twin-turbo V8. The Cybertruck has no engine: its motors hum and need no starter. They are all tuned deep and soft, so long drives don't grate. The engine cranks and starts when someone takes the wheel, and dies away when they get out. The revs climb with your speed in each gear, drop when you shift up, run free in neutral, fall off when you lift off the gas and flare in a drift.
- **Hills, jumps and rolling over:** a car leans with the slope it is on. Go over a crest fast enough and it takes off; a hard landing damages it. A hard hit in the side, or launching off a steep bank, rolls it over, onto its side or its roof, and the view from inside rolls with it. A car on its side doesn't drive: hold **A** or **D** to rock it back onto its wheels, or get out and right-click it to push it over. A crash also shoves and spins the other car.
- Cars climb one block, don't take fall damage, and run over animals, Jabbas, monsters and players in the way, harder the faster you go: most animals die at once, and mobs no longer stop the car. Punch one 5 times (or once in creative) to pick it up as an item. Use the item on the ground to park it.
- **Finding them:** about one new overworld chunk in 200 has a car parked in it. Usually a Civic, Trans Am or Cybertruck, sometimes a Mustang, Supra or Maybach, very rarely the Revuelto or the Jesko. `"naturalCars": false` in `config/jollymod-server.json` turns this off.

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

### Roads and traffic
New overworld land has a net of roads about 500 blocks apart: two lanes with painted lines, street lamps, crossings, hills with crests to jump over, cuttings with grass banks, bridges over rivers, lakes and whole seas and tunnels through mountains. They never end: they swing out around villages and other big buildings, so you can keep driving as far as you like. Everything else about the world stays as it was. Land you have already explored gets no roads.

- **Drivers:** villagers drive along the roads near players. They keep right, slow down for crossings and bends, turn off now and then and stop for whatever is in their way. When a car stands still you can right-click it to pull the driver out and take it.
- **Road ragers:** a few drivers lose their temper when you drive near them. They chase your car and ram it, twice at most, until they calm down.
- **Slopes to build with:** **asphalt** (3 gravel + coal or charcoal makes 32) and **grass slopes** (1 grass block makes 8) are one eighth of a block high and stack like snow. Next to each other they look like one smooth slope.
- `"roads": false` and `"trafficPerPlayer": 0` in `config/jollymod-server.json` turn off roads in new land and the traffic. `trafficPerPlayer` is how many cars drive around each player (7).

### Blood
<img src="docs/gifs/blood.gif" width="480" alt="Blood on the ground">

Whoever is made of flesh bleeds when hurt: drops fly from the wound and leave stains on the ground and walls that dry and fade within a minute. Skeletons, golems, slimes and the like don't. `"blood": false` in `config/jollymod-server.json` turns it off.

### Gas stations and garages
<img src="docs/gifs/gas.gif" width="400" alt="A Jolly Gas station">
<img src="docs/gifs/mechanic.gif" width="400" alt="The mechanic arrives in his car">

New overworld land gets gas stations and garages beside its roads, facing the road with asphalt up to it, at least 400 blocks from others of the same kind. Without roads they stand on flat land now and then (`"naturalCars": false` turns these off too).
- **Jolly Gas station:** two pumps under a green canopy, a big Jolly Gas sign and a store with an aisle. Right-click a **pump** to fill up the car parked nearest to it, for free. Or right-click **Jabba**, the attendant in his Jolly Gas cap, and choose:
  - **Fill up my car:** he crawls out to your car (the one you're in, or your nearest one) and fills it up, free.
  - **Shop:** a normal trading screen. For emeralds he sells candy canes, peppermints and gumdrops (4 for 1), gingerbread cookies (3 for 1), hot cocoa and the new **Hot Coffee** (2 for 1, Haste), star cookies (1 for 2), golden walnuts (1 for 3), green apples, and coal (8 for 1).
- **The store's aisle:** a shelf of goods on show in glow item frames, the same goods Jabba sells, each on both sides. Look at one to see what it is and its price; **left-click** it to buy it. It takes the emeralds from your inventory, or says no if you don't have enough (the price tag under your crosshair turns red and tells you how many you have). The frames can't be turned, emptied or broken, except in creative by sneaking while you hit them.
- **Garage:** a stone-brick workshop with a wide door, a marked bay and a workbench. Right-click **Jabba the Mechanic** (black cap) to see all your cars, how damaged each is and how many parts are missing. Click one and it is brought into his bay, wherever it was, even far away or in unloaded land. He crawls over, works on it for 20 seconds (sparks, clanking), and then it is like new. He doesn't hand it to you: walk to the bay, get in and drive it out. Repairs are free. Only one car at a time, and only once the bay is clear.
- **Calling the mechanic:** stand by your damaged car and press **Call the mechanic** in the phone's **Roadside** app. Jabba drives up in his own car with his music on. Right-click his car to get in: he tows you and your car to his garage, fixes it there, then drives you both back and sets your car down where you can drive it (or take your own car from the garage). If there is no garage nearby he puts one up on free natural ground close to you, and once you are back it disappears again and the land is put back as it was. Nobody can break blocks of such a garage. On a road he follows the road.
- **Tuning shop:** Jabba the Tuner makes the car in his bay faster (engine), better in bends (tyres), paints it in 16 colours and puts neon under it, for emeralds. You see it on the car before you pay. Shops stand beside roads and next to Calora's gas stations; the Roadside app finds them, and `/jolly spawn tuning_shop` builds one.
- The working Jabbas stay at their posts, can't be tamed or hurt (except in creative), and never lay eggs. The pump, the Jolly Gas sign and the garage sign are blocks too (in the creative tab).

**Spawning one (ops only):** `/jolly spawn gas_station` or `/jolly spawn garage` (also `/jolly spawn mechanic`) builds one right where you are, opening toward you, just north of where you stand. It comes with its Jabba, and the phone's Roadside app finds it.

**Finding them:** the phone's **Roadside** app shows the nearest gas station and the nearest garage: how far away each is, an arrow that points the way (it turns as you turn), the compass direction and the coordinates. It only knows places that have already been built in new land, so explore to find more. They are only in the Overworld.
### Green apples
- Leaves of any tree sometimes drop Green Apple Seeds (5%), both when you break them and when they decay. Plant the seeds on farmland.
- The plant grows in three stages. A fully grown one gives 5 green apples and 1 or 2 seeds; breaking it early gives the seed back. Bone meal works.
- Whole green apples fall out of trees near you now and then, and leaves sometimes drop one (2%).
- Green apples can be eaten, like red ones.
- Say "Green Apple" in chat and a 36-second video plays full screen, only for you. Press Enter to skip it. If you have a menu open, it waits until you close it.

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
The moving pictures in this file come from `JOLLY_TEST_NEW_ONLY=gifs` and `tools/readme_gifs.py`.

Add `JOLLY_TEST_NEW_ONLY=1` to test only the Christmas mobs, Jabba, green apples and their video, `JOLLY_TEST_NEW_ONLY=phone` for taking out the phone and tapping an app, `JOLLY_TEST_NEW_ONLY=parry` for sword blocking and parries, `JOLLY_TEST_NEW_ONLY=shield` for the shield's bash and throw, `JOLLY_TEST_NEW_ONLY=guns` for the guns, their reloads and the weapon wheel, `JOLLY_TEST_NEW_ONLY=fire` for what a shot looks like, `JOLLY_TEST_NEW_ONLY=steal` for stealing cars, `JOLLY_TEST_NEW_ONLY=tow`, `towroad` or `towcity` for the mechanic who comes when called (on flat land, on a road, in Calora), `JOLLY_TEST_NEW_ONLY=farm` for the farming Jabba, `JOLLY_TEST_NEW_ONLY=speed` for the cars' top speeds, `JOLLY_TEST_NEW_ONLY=drive` for how they drive, `JOLLY_TEST_NEW_ONLY=flip` for jumps, crashes and rolling over, `JOLLY_TEST_NEW_ONLY=roads` for roads, traffic, police, ragers and blood, `JOLLY_TEST_NEW_ONLY=endless` for roads over the sea and past villages without a gap, `JOLLY_TEST_NEW_ONLY=rules` for a quick check (half a minute) of what Jabba may get, his portal trips, one for each player, destroying a build and running over mobs, `JOLLY_TEST_NEW_ONLY=sources` for a trip for every block Jabba can break (add `JOLLY_TEST_SOURCES=oak_log,stone` for only some), `JOLLY_TEST_NEW_ONLY=carspawn` for how rare wild cars are, `JOLLY_TEST_NEW_ONLY=jobs` for Jabba's trips alone, `JOLLY_TEST_NEW_ONLY=goggles` for his goggles, `JOLLY_TEST_NEW_ONLY=build` for a schematic, `JOLLY_TEST_NEW_ONLY=dims` for the portals and Krampus, `JOLLY_TEST_NEW_ONLY=calora` for the city, guns, stars and police, `JOLLY_TEST_NEW_ONLY=arrive` for the way into it, `JOLLY_TEST_NEW_ONLY=offices` for the people at work in its towers, `JOLLY_TEST_NEW_ONLY=stores` for its stores, people, water and way home, or `JOLLY_TEST_NEW_ONLY=cars` for the cars (driving, the scroll-wheel gearbox, drifting, tyre screech, engine sounds, passengers, recipes, wild cars, coal, driving through bamboo, a crash with parts flying off, stopping dead at a wall, a gas station and a garage with their Jabbas, the op command, buying from the aisle with and without emeralds, a fill-up, a repair, the handbrake and the phone's Roadside app).

This boots the game and creates a world. It then calls Santa, opens the phone apps, plays a video on a TV and makes a map from the picture. It saves a screenshot of each step to `build/run/clientGameTest/screenshots/`.

### Models
The Christmas animals and monsters, their drops and the green apple plant are built, animated and exported by a script:
```bash
blender --background blender/jolly_models.blend --python blender/build_mobs.py
```
Jabba is a downloaded model (see `CREDITS.md`), bent, reduced and rigged by `blender/rig_jabba.py`, then made lighter by `blender/lighten_jabba.py`.

The eight cars are built by `blender/build_cars.py` (source: `blender/jolly_cars.blend`, preview: `blender/cars_preview.png`), and their engine and tyre sounds are synthesised by `blender/build_car_sounds.py`:
```bash
blender --background blender/jolly_cars.blend --python blender/build_cars.py
blender --background --python blender/build_car_sounds.py
blender --background blender/jolly_models.blend --python blender/build_roadside.py
blender --background --python blender/build_guns.py
blender --background --python "$PWD/blender/build_anims.py"
```

`build_anims.py` makes the animations of the phone, shots and car thefts (source: `blender/jolly_anims.blend`) and exports them to `assets/jollymod/anims/*.bin`; the game plays them on its own models.

The phone, the TV, the duck, the elf, the graphics card and the Santa sleigh (with Santa, 5 reindeer and Rudolph) were modelled and animated in Blender. Source: `blender/jolly_models.blend`. They are exported as box models to `assets/jollymod/jollymodels/*.json`, and the mod builds their geometry, texture and the 20-frame flying animation at runtime.
