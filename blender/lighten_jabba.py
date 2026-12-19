"""Makes lighter copies of the mesh from rig_jabba.py, keeping its texture and bones.

    blender --background --python blender/lighten_jabba.py -- FULL.bin TRIANGLES OUT.bin [TRIANGLES OUT.bin ...]

The game's jabba.bin (up close) has 1600 triangles and jabba_far.bin 400, both made from rig_jabba.py's 7000.
"""
import struct
import sys

import bpy
import numpy as np

args = sys.argv[sys.argv.index("--") + 1:]
raw = open(args[0], "rb").read()
bones = struct.unpack_from("<i", raw, 4)[0]
at = 8 + bones * 16
VERTEX = np.dtype([("co", "<f4", 3), ("color", "<u4"), ("n", "<f4", 3), ("a", "u1"), ("b", "u1"), ("w", "<u2"), ("uv", "<f4", 2)])
soup = np.frombuffer(raw, VERTEX, struct.unpack_from("<i", raw, at)[0], at + 4)

points, first, index = np.unique(soup["co"], axis=0, return_index=True, return_inverse=True)
faces = index.reshape(-1, 3)
keep = (faces[:, 0] != faces[:, 1]) & (faces[:, 1] != faces[:, 2]) & (faces[:, 0] != faces[:, 2])
uvs = soup["uv"].reshape(-1, 3, 2)[keep]

for triangles, out in zip(args[1::2], args[2::2]):
    bpy.ops.wm.read_factory_settings(use_empty=True)
    me = bpy.data.meshes.new("jabba")
    me.from_pydata(points.tolist(), [], faces[keep].tolist())
    me.uv_layers.new(name="uv").data.foreach_set("uv", uvs.ravel())
    o = bpy.data.objects.new("jabba", me)
    bpy.context.collection.objects.link(o)
    bpy.context.view_layer.objects.active = o
    groups = [o.vertex_groups.new(name=str(i)) for i in range(bones)]
    for v, s in enumerate(soup[first]):
        w = int(s["w"]) / 65535
        groups[s["a"]].add([v], w, 'ADD')
        groups[s["b"]].add([v], 1 - w, 'ADD')
    m = o.modifiers.new("less", 'DECIMATE')
    m.ratio = int(triangles) / len(me.polygons)
    bpy.ops.object.modifier_apply(modifier=m.name)
    me = o.data
    me.calc_loop_triangles()
    data = []
    for t in me.loop_triangles:
        for loop in t.loops:
            v = me.vertices[me.loops[loop].vertex_index]
            top = sorted(((g.weight, g.group) for g in v.groups), reverse=True)[:2]
            (wa, a), (wb, b) = top if len(top) == 2 else (top[0], (0, top[0][1]))
            data.append(struct.pack("<3fI3fBBH2f", *v.co, 0xFFFFFFFF, *v.normal, a, b, round(wa / (wa + wb) * 65535), *me.uv_layers[0].data[loop].uv))
    with open(out, "wb") as fh:
        fh.write(raw[:at] + struct.pack("<i", len(data)) + b"".join(data))
    print(out, len(data) // 3, "triangles,", len(me.vertices), "vertices")
