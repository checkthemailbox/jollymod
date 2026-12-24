"""Turns gubby.glb (Sketchfab, CC-BY-4.0, see CREDITS.md) into the mesh and texture of the gubby:

    python3 -I blender/convert_gubby.py gubby.glb

Written in the format of rig_jabba.py ("JMSU"), with a bone for the body, the head and each leg. y up, its front at +z, its feet at 0, one block tall.
The model has no plain colours in its picture, so the texture is that picture with a strip of the body's colour below it.
"""
import io
import json
import struct
import sys

import numpy as np
from PIL import Image

OUT = "src/main/resources/assets/jollymod/"
TURN = 1  # quarter turns about y until it looks at +z
BODY, HEAD, LEGS = 0, 1, 2  # legs: front left, front right, back left, back right
BONES = [(-1, 0, 0.4, 0), (0, 0, 0.56, 0.2)] + [(0, x, 0.27, z) for z in (0.21, -0.31) for x in (0.17, -0.17)]

raw = open(sys.argv[1], "rb").read()
size = struct.unpack("<I", raw[12:16])[0]
gltf, blob = json.loads(raw[20:20 + size]), raw[28 + size:]


def view(i):
    v = gltf["bufferViews"][i]
    return blob[v.get("byteOffset", 0):v.get("byteOffset", 0) + v["byteLength"]]


def read(i):
    a = gltf["accessors"][i]
    n = {"SCALAR": 1, "VEC2": 2, "VEC3": 3}[a["type"]]
    kind = {5125: "<u4", 5126: "<f4"}[a["componentType"]]
    return np.frombuffer(view(a["bufferView"]), kind, a["count"] * n, a.get("byteOffset", 0)).reshape(-1, n)


face = Image.open(io.BytesIO(view(gltf["images"][0]["bufferView"]))).convert("RGBA")
w, h = face.size
strip = max(4, h // 16)
corners = []
for mesh in gltf["meshes"]:
    p = mesh["primitives"][0]
    order = read(p["indices"])[:, 0]
    at, normal, uv = (read(p["attributes"][k])[order].astype(float) for k in ("POSITION", "NORMAL", "TEXCOORD_0"))
    material = gltf["materials"][p["material"]]["pbrMetallicRoughness"]
    if "baseColorTexture" in material:
        uv = np.stack([uv[:, 0] % 1.0, (uv[:, 1] % 1.0) * h / (h + strip)], 1)
    else:
        colour = tuple(round(255 * c ** (1 / 2.2)) for c in material["baseColorFactor"][:3]) + (255,)  # linear in glTF
        uv = np.tile([0.5, (h + strip / 2) / (h + strip)], (len(at), 1))
    corners.append(np.hstack([at, uv, normal]))
all_ = np.vstack(corners)
for i in (0, 5):  # z up to y up, as the model's root node does, and then to the front
    x, y, z = all_[:, i].copy(), all_[:, i + 2].copy(), -all_[:, i + 1].copy()
    for _ in range(TURN):
        x, z = z, -x
    all_[:, i], all_[:, i + 1], all_[:, i + 2] = x, y, z
low, high = all_[:, :3].min(0), all_[:, :3].max(0)
all_[:, :3] = (all_[:, :3] - [(low[0] + high[0]) / 2, low[1], (low[2] + high[2]) / 2]) / (high[1] - low[1])
print("size", (high - low) / (high[1] - low[1]), "triangles", len(all_) // 3, "picture", face.size, "colour", colour)
picture = Image.new("RGBA", (w, h + strip), colour)
picture.paste(face, (0, 0))
picture.save(OUT + "textures/entity/gubby.png")

# its parts are not joined: find them, thin out the legs and haunches, and tell which bone each hangs on
tris = all_.reshape(-1, 3, 8)
_, ids = np.unique(np.round(tris[:, :, :3].reshape(-1, 3), 4), axis=0, return_inverse=True)
ids = ids.reshape(-1, 3)
up = list(range(ids.max() + 1))


def root(a):
    while up[a] != a:
        up[a] = up[up[a]]
        a = up[a]
    return a


for a, b, c in ids:
    up[root(a)] = root(b)
    up[root(b)] = root(c)
part = np.array([root(t[0]) for t in ids])
parts = []
for k in np.unique(part):
    t = tris[part == k].copy()
    if len(t) > 600:
        cell = 0.035
        flat = t.reshape(-1, 8)
        _, near = np.unique(np.round(flat[:, :3] / cell), axis=0, return_inverse=True)
        near = near.reshape(-1)
        for i in (0, 1, 2, 5, 6, 7):
            flat[:, i] = (np.bincount(near, flat[:, i]) / np.bincount(near))[near]
        near = near.reshape(-1, 3)
        t = flat.reshape(-1, 3, 8)[(near[:, 0] != near[:, 1]) & (near[:, 1] != near[:, 2]) & (near[:, 0] != near[:, 2])]
        _, one = np.unique(np.sort(near[(near[:, 0] != near[:, 1]) & (near[:, 1] != near[:, 2]) & (near[:, 0] != near[:, 2])], 1), axis=0, return_index=True)
        t = t[one]
    points = t[:, :, :3].reshape(-1, 3)
    middle = (points.min(0) + points.max(0)) / 2
    if points[:, 1].min() < 0.01:
        bone = LEGS + (0 if middle[2] > 0 else 2) + (0 if middle[0] > 0 else 1)
    else:
        bone = HEAD if points[:, 1].max() > 0.7 else BODY
    parts.append((bone, t))
count = sum(len(t) for _, t in parts) * 3
with open(OUT + "meshes/gubby.bin", "wb") as f:
    f.write(b"JMSU" + struct.pack("<i", len(BONES)))
    for b in BONES:
        f.write(struct.pack("<i3f", *b))
    f.write(struct.pack("<i", count))
    for bone, t in parts:
        for x, y, z, u, v, nx, ny, nz in t.reshape(-1, 8):
            f.write(struct.pack("<3fi3fbbH2f", x, y, z, -1, nx, ny, nz, bone, bone, 65535, u, v))
print("thinned to", count // 3, "triangles, bones", sorted(b for b, _ in parts))
