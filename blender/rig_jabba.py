"""Turns the downloaded Jabba model into the game's rigged, textured mesh (assets/jollymod/meshes/jabba.bin, "JMSU").

    blender --background --python blender/rig_jabba.py -- downloads/jabba/theo.glb

Source: "jabba" by Theo_Helias, https://sketchfab.com/3d-models/37185e824e9d4aecbed91ecc4f50ef90, CC BY 4.0.
He sits with his tail out to the side there; here it is bent round to trail behind him, so that he can crawl forwards.

Same layout as rig_krampus.py's "JMSK", with two floats u, v after each vertex's weight.
"""
import math
import os
import struct
import sys

import bpy
import numpy as np

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "src/main/resources/assets/jollymod")
SOURCE = os.path.abspath(sys.argv[sys.argv.index("--") + 1])
TRIANGLES = 7000
SCALE = 0.062          # model units to blocks: about 1.7 blocks tall
PIVOT = (12.0, 1.5)    # the middle of his belly, seen from above
FLOOR = -8.2           # flattens his underside, so that he lies on the ground

# name, parent, head (model units after the bend; he faces -Y, his right is -X)
BONES = [
    ("body", -1, (12, 1.5, FLOOR)), ("chest", 0, (12, 1.5, -2)), ("head", 1, (12.5, 1, 6)),
    ("r_arm", 1, (3, 2, 5)), ("r_forearm", 3, (0, -5, 2)), ("l_arm", 1, (21.5, 1, 5)), ("l_forearm", 5, (25, -4, 2)),
    ("tail1", 0, (12, 12, FLOOR)), ("tail2", 7, (11.5, 19, FLOOR)), ("tail3", 8, (10.5, 25.5, FLOOR)),
    ("tail4", 9, (8, 32, FLOOR)), ("tail5", 10, (3.5, 37, FLOOR)),
]


def smooth(x, a, b):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def bend(co, edges):
    """Turns the tail (and, less and less towards the front, the belly it grows out of) 75 degrees round to the back."""
    x, y, z = co[:, 0] - PIVOT[0], co[:, 1] - PIVOT[1], co[:, 2]
    r = np.hypot(x, y)
    a = np.degrees(np.arctan2(y, x))
    a = np.where(a < -90, a + 360, a)  # -90 is his front, 90 his back, the tail was at 125 to 185
    turn = -75 * np.where(a < 125, smooth(a, -90, 125), 1 - smooth(a, 185, 270))
    low = 1 - smooth(z, -3, 6)
    far = smooth(r, 8, 15) * np.maximum(smooth(co[:, 1], 0, 4), smooth(-co[:, 0], 3, 6)) * (1 - smooth(z, 6, 10))  # the tail, but not the right arm
    turn = turn * np.maximum(low, far)
    # spread the turn over the skin, so that nothing creases; the arm and the tail itself stay as they are
    fixed = (co[:, 0] < -9) | (z > 11) | ((z > -1) & (co[:, 1] < 1.5) & (co[:, 0] > -5))
    count = np.maximum(np.bincount(edges.ravel(), minlength=len(co)), 1)
    for _ in range(700):
        mean = (np.bincount(edges[:, 0], turn[edges[:, 1]], len(co)) + np.bincount(edges[:, 1], turn[edges[:, 0]], len(co))) / count
        turn = np.where(fixed, turn, mean)
    turn = np.radians(turn)
    lift = 3.6 * smooth(-co[:, 0], 22, 30)            # the tip hung over an edge
    return np.stack([PIVOT[0] + x * np.cos(turn) - y * np.sin(turn), PIVOT[1] + x * np.sin(turn) + y * np.cos(turn),
                     np.maximum(z + lift, FLOOR)], 1)


def weights(co, arm):
    """arm: -1 for his right, 1 for his left, 0 for neither."""
    x, y, z = co.T
    w = np.zeros((len(co), len(BONES)))
    up = smooth(z, -6, 1)
    head = smooth(z, 4.5, 8)
    w[:, 0], w[:, 1], w[:, 2] = 1 - up, up * (1 - head), up * head
    back = y + 0.35 * np.maximum(0, 8 - x) * smooth(y, 20, 40)  # measured along the curled tip
    centres = [8, 15.5, 22, 29, 35, 41]   # body, tail1..5
    w_tail = np.zeros((len(co), 6))
    for k in range(6):
        left = np.ones(len(co)) if k == 0 else smooth(back, centres[k - 1], centres[k])
        right = np.zeros(len(co)) if k == 5 else smooth(back, centres[k], centres[k + 1])
        w_tail[:, k] = left - right
    w[:, :3] *= w_tail[:, :1]
    w[:, 7:12] = w_tail[:, 1:]
    for side, upper in ((-1, 3), (1, 5)):
        out = (3.5 - x) if side < 0 else (x - 20.5)
        t = smooth(out, -1.5, 2) * (arm == side)
        fore = smooth(-y, 2, 7)
        w *= (1 - t)[:, None]
        w[:, upper] += t * (1 - fore)
        w[:, upper + 1] += t * fore
    return w / w.sum(1, keepdims=True)


def main():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    bpy.ops.import_scene.gltf(filepath=SOURCE)
    parts = [o for o in bpy.context.scene.objects if o.type == "MESH"]
    skin, eyes = (next(m for m in bpy.data.materials if m.name == n) for n in ("Jaba", "Eyes"))
    for o in parts:
        world = o.matrix_world.copy()
        o.parent = None
        o.matrix_world = world
    bpy.ops.object.select_all(action='DESELECT')
    body = [o for o in parts if o.data.materials[0] == skin]
    eye = next(o for o in parts if o.data.materials[0] == eyes)
    for o in parts:
        o.select_set(True)
    bpy.context.view_layer.objects.active = body[0]
    bpy.ops.object.transform_apply(location=True, rotation=True, scale=True)

    bpy.ops.object.select_all(action='DESELECT')
    for o in body:
        o.select_set(True)
    bpy.ops.object.join()
    body = body[0]
    for o, share in ((body, 0.93), (eye, 0.07)):
        bpy.context.view_layer.objects.active = o
        o.data.validate()
        bpy.ops.object.mode_set(mode='EDIT')
        bpy.ops.mesh.select_all(action='SELECT')
        bpy.ops.mesh.remove_doubles(threshold=0.0005)
        bpy.ops.object.mode_set(mode='OBJECT')
        co = np.empty(len(o.data.vertices) * 3)
        o.data.vertices.foreach_get("co", co)
        co = co.reshape(-1, 3)
        if o == body:
            edges = np.empty(len(o.data.edges) * 2, np.int32)
            o.data.edges.foreach_get("vertices", edges)
            o.data.vertices.foreach_set("co", bend(co, edges.reshape(-1, 2)).ravel())
        o.data.update()
        o.data.calc_loop_triangles()
        m = o.modifiers.new("less", 'DECIMATE')
        m.ratio = TRIANGLES * share / len(o.data.loop_triangles)
        bpy.ops.object.modifier_apply(modifier=m.name)

    # one texture: skin on the left, eyes on the right
    size = 1024
    atlas = np.ones((size, size + size // 2, 4), np.float32)
    for mat, at, step in ((skin, 0, 1), (eyes, size, 2)):
        image = next(n.image for n in mat.node_tree.nodes if n.type == 'TEX_IMAGE' and n.outputs[0].links and n.outputs[0].links[0].to_socket.name == 'Base Color')
        px = np.empty(size * size * 4, np.float32)
        image.pixels.foreach_get(px)
        px = px.reshape(size, size, 4)[::step, ::step]
        atlas[:px.shape[0], at:at + px.shape[1], :3] = px[..., :3]
    out = bpy.data.images.new("jabba", atlas.shape[1], size)
    out.pixels.foreach_set(atlas.ravel())
    out.filepath_raw, out.file_format = os.path.join(ASSETS, "textures/entity/jabba.png"), 'PNG'
    out.save()

    mc = lambda p: ((p[0] - PIVOT[0]) * SCALE, (p[2] - FLOOR) * SCALE, -(p[1] - PIVOT[1]) * SCALE)
    data = []
    for o in (body, eye):
        me = o.data
        me.calc_loop_triangles()
        co = np.array([v.co for v in me.vertices])
        if o == body:
            x, y, z = co.T
            arm = np.where((z > -1.5) & (z < 9) & (x < 5) & (y < 6), -1, np.where((z > -2.5) & (z < 9) & (x > 19) & (y < 6), 1, 0))
            w = weights(co, arm)
        else:
            w = np.zeros((len(co), len(BONES)))
            w[:, 2] = 1
        top = np.argsort(-w, 1)[:, :2]
        uvs = me.uv_layers[0].data
        for t in me.loop_triangles:
            for loop in t.loops:
                v = me.loops[loop].vertex_index
                n, uv = me.vertices[v].normal, uvs[loop].uv
                a, b = top[v]
                u, vv = (uv[0] % 1.0 if uv[0] != 1 else 1), (uv[1] % 1.0 if uv[1] != 1 else 1)
                if o == body:
                    u = u * 2 / 3
                else:
                    u, vv = 2 / 3 + u / 3, vv / 2
                data.append(struct.pack("<3fI3fBBH2f", *mc(co[v]), 0xFFFFFFFF, n.x, n.z, -n.y, int(a), int(b),
                                        int(round(w[v, a] / (w[v, a] + w[v, b]) * 65535)), u, 1 - vv))
    with open(os.path.join(ASSETS, "meshes/jabba.bin"), "wb") as fh:
        fh.write(b"JMSU" + struct.pack("<i", len(BONES)))
        for _, parent, head in BONES:
            fh.write(struct.pack("<i3f", parent, *mc(head)))
        fh.write(struct.pack("<i", len(data)) + b"".join(data))
    print("jabba", len(data) // 3, "triangles")
    bpy.ops.wm.save_as_mainfile(filepath=os.path.join(ROOT, "downloads/jabba/rigged.blend"))


main()
