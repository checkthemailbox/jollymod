"""Turns the Blender TV export (jollymodels/tv.json) into the TV's block model, using vanilla textures.
Run from the repo root: python3 blender/tv_block_model.py"""
import json

R = "src/main/resources/assets/jollymod"
src = json.load(open(f"{R}/jollymodels/tv.json"))
TEX = {  # Blender colour -> vanilla texture
    "#232328": "gray_concrete", "#2a2a30": "gray_concrete", "#8e8e98": "light_gray_concrete",
    "#9a9aa6": "iron_block", "#16161a": "black_concrete", "#0d0d10": "black_concrete",
    "#0b0b0d": "black_concrete", "#040406": "black_concrete", "#e8e8f0": "white_concrete",
    "#ff2a2a": "redstone_block",
}
textures, elements = {"particle": "minecraft:block/black_concrete"}, []
for p in src["parts"]:
    if "size" not in p:
        continue
    # export: x right, y up, front = -z; block: centred on x 8, screen facing north (-z)
    (cx, cy, cz), (sx, sy, sz) = p["pivot"], p["size"]
    bx, by, bz = 8 + cx, cy, 8 - cz
    key = TEX[p["color"]]
    textures[key] = "minecraft:block/" + key
    frm = [round(bx - sx / 2, 3), round(by - sy / 2, 3), round(bz - sz / 2, 3)]
    to = [round(bx + sx / 2, 3), round(by + sy / 2, 3), round(bz + sz / 2, 3)]
    assert all(-16 <= v <= 32 for v in frm + to), f"{p['name']} is outside the block model limits"
    # explicit uv: the TV is 3 blocks wide, so position-based uvs would run past the texture
    faces = {f: {"texture": "#" + key, "uv": [0, 0, 16, 16]} for f in ("north", "south", "east", "west", "up", "down")}
    e = {"name": p["name"], "from": frm, "to": to, "faces": faces}
    if p["glow"]:
        e["light_emission"] = 15
    elements.append(e)
model = {"textures": textures, "elements": elements, "display": {
    "gui": {"rotation": [20, 200, 0], "translation": [0, -2, 0], "scale": [0.3, 0.3, 0.3]},
    "ground": {"translation": [0, 2, 0], "scale": [0.2, 0.2, 0.2]},
    "fixed": {"rotation": [0, 180, 0], "scale": [0.3, 0.3, 0.3]},
    "thirdperson_righthand": {"rotation": [75, 225, 0], "translation": [0, 2.5, 0], "scale": [0.2, 0.2, 0.2]},
    "firstperson_righthand": {"rotation": [0, 225, 0], "scale": [0.2, 0.2, 0.2]}}}
json.dump(model, open(f"{R}/models/block/tv.json", "w"), indent=2)
print(len(elements), "elements")
