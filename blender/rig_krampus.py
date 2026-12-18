"""Rigs the in-game Krampus mesh and writes it as a skinned Jolly mesh ("JMSK") for the mod to animate.

Run inside Blender with the KrampusGame object (vertex-coloured, Blender units = blocks, facing -Y) in the scene:
    exec(open("blender/rig_krampus.py").read()); export(bpy.data.objects["KrampusGame"], broom_mask, OUT)

File layout (little endian):
    "JMSK", int bones, per bone: int parent, 3 floats head (MC coordinates),
    int vertices, per vertex: 3 floats position, int ARGB, 3 floats normal, byte bone0, byte bone1, ushort weight0.
Three vertices per triangle. bone1 takes the rest of the weight. MC coordinates: x = blender x, y = up, z = -blender y
(he faces +Z), centred on X/Z with his hooves at y = 0, like export_mesh.py.
"""
import struct

import bmesh
import numpy as np

# name, parent, head, tail (Blender coordinates, measured on the model); his right is -X
BONES = [
    ("root", -1, (0.0, 0.05, 1.20), (0.0, 0.05, 1.40)),
    ("spine", 0, (0.0, 0.05, 1.30), (0.0, -0.15, 1.88)),
    ("head", 1, (0.06, -0.33, 1.93), (0.17, -0.47, 2.36)),
    ("r_arm", 1, (-0.356, -0.16, 1.913), (-0.50, -0.20, 1.55)),
    ("r_forearm", 3, (-0.50, -0.20, 1.55), (-0.608, -0.266, 1.237)),
    ("r_hand", 4, (-0.608, -0.266, 1.237), (-0.665, -0.33, 1.06)),
    ("l_arm", 1, (0.50, 0.02, 1.95), (0.62, 0.11, 1.61)),
    ("l_forearm", 6, (0.62, 0.11, 1.61), (0.45, -0.30, 1.84)),
    ("r_thigh", 0, (-0.20, 0.05, 1.15), (-0.15, -0.22, 0.80)),
    ("r_shin", 8, (-0.15, -0.22, 0.80), (-0.20, 0.0, 0.40)),
    ("r_foot", 9, (-0.20, 0.0, 0.40), (-0.20, -0.30, 0.05)),
    ("l_thigh", 0, (0.27, 0.10, 1.15), (0.26, 0.33, 0.72)),
    ("l_shin", 11, (0.26, 0.33, 0.72), (0.16, 0.74, 0.45)),
    ("l_foot", 12, (0.16, 0.74, 0.45), (0.25, 0.66, 0.05)),
    ("tail", 0, (0.05, 0.40, 1.10), (0.05, 0.95, 0.90)),
]
NAMES = [b[0] for b in BONES]


def seg_dist(co, a, b):
    a = np.array(a); b = np.array(b); ab = b - a
    t = np.clip(((co - a) @ ab) / (ab @ ab), 0, 1)
    return np.linalg.norm(co - (a + t[:, None] * ab), axis=1)


def weights(co, broom):
    """Per vertex weights over BONES: nearest bones win, but only bones of the body part the vertex is in."""
    x, y, z = co[:, 0], co[:, 1], co[:, 2]
    n = len(co)
    allow = np.zeros((n, len(BONES)), bool)
    i = {k: NAMES.index(k) for k in NAMES}
    r_arm = (x < -0.28) & (z > 0.95) & (z < 2.05) & (y < 0.0)
    l_arm = (x > 0.33) & (z > 1.45) & (z < 2.1) & (y < 0.2)
    sack = (y > 0.0) & (z > 1.3) & ~l_arm
    head = (z > 1.88) & (y < -0.12) & ~r_arm & ~l_arm
    legs = z < 1.3
    tail = (y > 0.35) & (z > 0.75) & (z < 1.3) & (np.abs(x) < 0.25)
    upper = ~legs
    for k in ("root", "spine"): allow[upper, i[k]] = True
    allow[upper & (z < 1.45), i["r_thigh"]] = True
    allow[upper & (z < 1.45), i["l_thigh"]] = True
    allow[head | (upper & (z > 1.85) & (y < 0.05) & ~r_arm & ~l_arm), i["head"]] = True
    for k in ("r_arm", "r_forearm", "r_hand"): allow[r_arm, i[k]] = True
    for k in ("l_arm", "l_forearm"): allow[l_arm, i[k]] = True
    allow[legs, i["root"]] = True
    right, left = legs & (x < 0.0), legs & (x >= 0.0)
    for k in ("r_thigh", "r_shin", "r_foot"): allow[right, i[k]] = True
    for k in ("l_thigh", "l_shin", "l_foot"): allow[left, i[k]] = True
    allow[legs & (np.abs(x) < 0.08), i["r_thigh"]] = True
    allow[legs & (np.abs(x) < 0.08), i["l_thigh"]] = True
    allow[tail | (legs & (y > 0.35) & (z > 0.7)), i["tail"]] = True
    allow[sack] = False
    allow[sack, i["spine"]] = True
    allow[r_arm & ~legs & (z < 1.3), i["root"]] = False
    d = np.stack([seg_dist(co, b[2], b[3]) for b in BONES], 1)
    # where his hand hangs by his thigh, each vertex goes wholly to the arm or wholly to the leg, never between
    arm_ids = [i["r_arm"], i["r_forearm"], i["r_hand"]]
    near = r_arm & legs
    to_arm = near & (d[:, arm_ids].min(1) < d[:, i["r_thigh"]])
    allow[to_arm] = False
    allow[np.ix_(to_arm, arm_ids)] = True
    allow[np.ix_(near & ~to_arm, arm_ids)] = False
    w = np.exp(-(d / 0.07) ** 2) * allow + 1e-12 * allow
    w[~allow.any(1), i["spine"]] = 1
    w[broom] = 0
    w[broom, i["r_hand"]] = 1
    return w / w.sum(1, keepdims=True)


def export(obj, broom, out_bin):
    me = obj.data
    n = len(me.vertices)
    co = np.empty(n * 3, dtype=np.float32); me.vertices.foreach_get("co", co); co = co.reshape(-1, 3)
    w = weights(co, broom)
    top = np.argsort(-w, 1)[:, :2]
    w0 = w[np.arange(n), top[:, 0]]; w1 = w[np.arange(n), top[:, 1]]
    w0 = w0 / np.maximum(w0 + w1, 1e-9)
    cx = (co[:, 0].min() + co[:, 0].max()) / 2
    z0 = co[:, 2].min()
    cz = (-co[:, 1].min() + -co[:, 1].max()) / 2
    mc = lambda p: (p[0] - cx, p[2] - z0, -p[1] - cz)
    bm = bmesh.new(); bm.from_mesh(me); bmesh.ops.triangulate(bm, faces=bm.faces)
    col = bm.loops.layers.color.active
    out = []
    main = w.argmax(1)
    arm = set(NAMES.index(k) for k in ("r_arm", "r_forearm", "r_hand"))
    dropped = 0
    for f in bm.faces:
        ids = [l.vert.index for l in f.loops]
        # the remesh fused a few bristles onto his leg: such faces would stretch when the arm moves
        if any(broom[v] for v in ids) and not all(broom[v] or main[v] in arm for v in ids):
            dropped += 1
            continue
        for loop in f.loops:
            v = loop.vert.index
            c = loop[col]
            argb = (255 << 24) | (int(c[0] * 255) << 16) | (int(c[1] * 255) << 8) | int(c[2] * 255)
            nn = loop.vert.normal if f.smooth else f.normal
            p = mc(co[v])
            out.append(struct.pack("<3fI3fBBH", *p, argb, nn.x, nn.z, -nn.y, int(top[v, 0]), int(top[v, 1]), int(round(w0[v] * 65535))))
    bm.free()
    with open(out_bin, "wb") as fh:
        fh.write(b"JMSK" + struct.pack("<i", len(BONES)))
        for name, parent, head, tail in BONES:
            fh.write(struct.pack("<i3f", parent, *mc(head)))
        fh.write(struct.pack("<i", len(out)))
        fh.write(b"".join(out))
    return {"triangles": len(out) // 3, "dropped": dropped, "offset": [float(cx), float(z0), float(cz)], "mc": mc, "weights": w}
