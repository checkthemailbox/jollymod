#!/usr/bin/env python3
"""Writes the item models of the Alpha world: python3 tools/alpha_items.py ASSETS, a folder with the game's own items/ and models/.

They only name textures. The pictures come out of the old game file that every player's game fetches from Mojang
(dev.jolly.client.alpha.AlphaPack); the two tables here say where they lie in its sheets, and are written out for it too.
"""
import json, pathlib, sys

BLOCKS = {0: "grass_block_top", 1: "stone", 2: "dirt", 3: "grass_block_side", 4: "oak_planks", 5: "smooth_stone_slab_side", 6: "smooth_stone", 7: "bricks", 8: "tnt_side", 9: "tnt_top",
    10: "tnt_bottom", 11: "cobweb", 12: "poppy", 13: "dandelion", 15: "oak_sapling", 16: "cobblestone", 17: "bedrock", 18: "sand", 19: "gravel", 20: "oak_log", 21: "oak_log_top", 22: "iron_block",
    23: "gold_block", 24: "diamond_block", 28: "red_mushroom", 29: "brown_mushroom", 32: "gold_ore", 33: "iron_ore", 34: "coal_ore", 35: "bookshelf", 36: "mossy_cobblestone", 37: "obsidian",
    43: "crafting_table_top", 44: "furnace_front", 45: "furnace_side", 48: "sponge", 49: "glass", 50: "diamond_ore", 51: "redstone_ore", 52: "oak_leaves", 59: "crafting_table_side",
    60: "crafting_table_front", 61: "furnace_front_on", 64: "white_wool", 65: "spawner", 66: "snow", 67: "ice", 68: "grass_block_snow", 69: "cactus_top", 70: "cactus_side", 71: "cactus_bottom",
    72: "clay", 73: "sugar_cane", 74: "jukebox_side", 75: "jukebox_top", 80: "torch", 81: "oak_door_top", 82: "iron_door_top", 83: "ladder", 86: "farmland_moist", 87: "farmland",
    96: "lever", 97: "oak_door_bottom", 98: "iron_door_bottom", 99: "redstone_torch", 112: "rail_corner", 115: "redstone_torch_off", 128: "rail"}
BLOCKS |= {88 + i: f"wheat_stage{i}" for i in range(8)} | {240 + i: f"destroy_stage_{i}" for i in range(10)}
ITEMS = {5: "flint_and_steel", 6: "flint", 7: "coal", 8: "string", 9: "wheat_seeds", 10: "apple", 11: "golden_apple", 12: "egg", 14: "snowball", 21: "bow", 22: "brick", 23: "iron_ingot", 24: "feather",
    25: "wheat", 26: "painting", 27: "sugar_cane", 30: "slime_ball", 37: "arrow", 39: "gold_ingot", 40: "gunpowder", 41: "bread", 42: "oak_sign", 43: "oak_door", 44: "iron_door", 53: "stick",
    54: "compass", 55: "diamond", 56: "redstone", 57: "clay_ball", 58: "paper", 59: "book", 69: "fishing_rod", 71: "bowl", 72: "mushroom_stew", 74: "bucket", 75: "water_bucket", 76: "lava_bucket",
    77: "milk_bucket", 87: "porkchop", 88: "cooked_porkchop", 103: "leather", 104: "saddle", 135: "minecart", 136: "oak_boat", 151: "chest_minecart", 167: "furnace_minecart"}
for row, piece in enumerate(["helmet", "chestplate", "leggings", "boots"]):
    ITEMS |= {row * 16 + i: f"{m}_{piece}" for i, m in enumerate(["leather", "chainmail", "iron", "diamond", "golden"])}
for row, tool in zip([64, 80, 96, 112, 128], ["sword", "shovel", "pickaxe", "axe", "hoe"]):
    ITEMS |= {row + i: f"{m}_{tool}" for i, m in enumerate(["wooden", "stone", "iron", "diamond", "golden"])}
NEW = {name.replace("diamond", "netherite") for name in ITEMS.values() if name.startswith("diamond_")} # AlphaPack paints these over the old diamond ones
OLD = {"grass_block_side_overlay": "none", "grass_block_top_overlay": "none", "furnace_top": "stone"} # there was only one layer of grass, and stone on top of furnaces
SHAPES = {"clock"} # nothing of these is old

def main(assets):
    assets = pathlib.Path(assets) / "assets/minecraft"
    out = pathlib.Path(__file__).parent.parent / "src/main/resources/assets/jollymod"
    names = {f"block/{n}": f"block/alpha/{n}" for n in BLOCKS.values()} | {f"block/{a}": f"block/alpha/{b}" for a, b in OLD.items()} | {f"item/{n}": f"item/alpha/{n}" for n in {*ITEMS.values()} | NEW}
    def write(path, o):
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps(o) + "\n")
    done = []
    for file in sorted((assets / "items").glob("*.json")):
        model = json.loads(file.read_text())["model"]
        while model["type"] in ("minecraft:condition", "minecraft:range_dispatch", "minecraft:select"): # a bow is never drawn there, and the rest has one picture
            model = model.get("on_false") or model.get("fallback") or model["entries"][0]["model"]
        name = file.stem
        if name in SHAPES: continue
        if name in {*ITEMS.values()} | NEW and model["type"] != "minecraft:model": model = {"model": "minecraft:item/" + name}
        if "model" not in model or not isinstance(model["model"], str): continue
        path = model["model"].split(":")[1]
        full = json.loads((assets / f"models/{path}.json").read_text())
        textures = {}
        for key, t in full.get("textures", {}).items():
            sprite = (t["sprite"] if isinstance(t, dict) else t).removeprefix("minecraft:")
            if name in {*ITEMS.values()} | NEW and key == "layer0": sprite = "item/" + name
            if sprite in names: textures[key] = "jollymod:" + names[sprite] if not isinstance(t, dict) else dict(t, sprite="jollymod:" + names[sprite])
        if not textures: continue
        if "layer0" in full.get("textures", {}): textures.pop("layer1", None) # no dye on leather
        parent = full["parent"] if "layer0" in textures and "display" not in full else "minecraft:" + path
        write(out / f"models/item/alpha/{name}.json", {"parent": parent, "textures": textures})
        write(out / f"items/alpha/{name}.json", {"model": {"type": "minecraft:model", "model": f"jollymod:item/alpha/{name}"}})
        done.append(name)
    write(out / "alpha_sheets.json", {"block": {n: i for i, n in BLOCKS.items()}, "item": {n: i for i, n in ITEMS.items()}})
    print(len(done), "items:", " ".join(done))

main(sys.argv[1])
