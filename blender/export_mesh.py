"""Writes the meshes of a Blender scene as a Jolly triangle mesh (used by NukeRenderer).

In Blender's Python console or from the command line:
    blender --background jolly_models.blend --python blender/export_mesh.py -- JollyNuke out.bin out.png

Format (little-endian): "JMSH", vertex count, then per vertex x y z u v nx ny nz as floats.
Coordinates are Minecraft-style (Y up, metres), centred on X/Z with the lowest point at Y = 0.
Each material's viewport colour becomes one 4x4 cell of the palette texture.
"""
import struct
import sys

import bmesh
import bpy
from mathutils import Matrix

TO_MC = Matrix(((1, 0, 0, 0), (0, 0, 1, 0), (0, -1, 0, 0), (0, 0, 0, 1)))  # Blender Z up -> Y up
CELL = 4


def export(scene_name, out_bin, out_png):
    scene = bpy.data.scenes[scene_name]
    mats, tris = [], []
    deps = bpy.context.evaluated_depsgraph_get()
    for ob in scene.objects:
        if ob.type != 'MESH':
            continue
        bm = bmesh.new()
        bm.from_mesh(ob.evaluated_get(deps).to_mesh())
        bmesh.ops.triangulate(bm, faces=bm.faces)
        m = TO_MC @ ob.matrix_world
        n3 = m.to_3x3().inverted().transposed()
        for f in bm.faces:
            mat = ob.material_slots[f.material_index].material if ob.material_slots else None
            if mat not in mats:
                mats.append(mat)
            cell = mats.index(mat)
            tri = []
            for loop in f.loops:
                p = m @ loop.vert.co
                nn = (n3 @ (loop.vert.normal if f.smooth else f.normal)).normalized()
                tri.append([p.x, p.y, p.z, cell, nn.x, nn.y, nn.z])
            tris.append(tri)
        bm.free()
    width = CELL * len(mats)
    xs = [v[0] for t in tris for v in t]; ys = [v[1] for t in tris for v in t]; zs = [v[2] for t in tris for v in t]
    cx, cz, y0 = (min(xs) + max(xs)) / 2, (min(zs) + max(zs)) / 2, min(ys)
    with open(out_bin, "wb") as fh:
        fh.write(b"JMSH" + struct.pack("<i", len(tris) * 3))
        for t in tris:
            for x, y, z, cell, nx, ny, nz in t:
                fh.write(struct.pack("<8f", x - cx, y - y0, z - cz, (cell + 0.5) * CELL / width, 0.5, nx, ny, nz))
    img = bpy.data.images.new("jolly_mesh_palette", width, CELL)
    px = []
    for _ in range(CELL):
        for mat in mats:
            px += list(mat.diffuse_color[:3]) + [1.0] if mat else [1, 0, 1, 1]
            px += (list(mat.diffuse_color[:3]) + [1.0] if mat else [1, 0, 1, 1]) * (CELL - 1)
    img.pixels = px
    img.filepath_raw = out_png
    img.file_format = 'PNG'
    img.save()
    bpy.data.images.remove(img)
    return {"triangles": len(tris), "length": max(ys) - y0, "materials": [m.name if m else None for m in mats]}


if "--" in sys.argv:
    print(export(*sys.argv[sys.argv.index("--") + 1:][:3]))
