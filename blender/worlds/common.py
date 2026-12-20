"""Shapes, colours and exports shared by the scripts that make the dimensions (tiles.py, skies.py, relics.py, creatures.py).

All of them run in Blender without its window:
    blender -b --factory-startup -P blender/worlds/tiles.py -- [names...]
Units are blocks. Blender's z is up; MC x = x, y = z, z = -y.
"""
import math
import pathlib
import random
import sys

import bmesh
import bpy
import numpy as np
from mathutils import Matrix, Vector, noise
from mathutils.bvhtree import BVHTree

ROOT = pathlib.Path(__file__).resolve().parent.parent.parent
ASSETS = ROOT / "src/main/resources/assets/jollymod"
OUT = ROOT / "build/blender"
OUT.mkdir(parents=True, exist_ok=True)
ARGS = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else []


def rgb(h):
    h = h.lstrip("#")
    return np.array([int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)])


def linear(c):
    c = np.asarray(c, float)
    return np.where(c <= 0.04045, c / 12.92, ((c + 0.055) / 1.055) ** 2.4)


def mix(a, b, t):
    t = np.asarray(t)[..., None] if np.ndim(t) else t
    return a * (1 - t) + b * t


def fresh():
    bpy.ops.wm.read_factory_settings(use_empty=True)


# ---------------------------------------------------------------- shapes: (vertices, faces, colour per vertex)

class Shape:
    """Geometry being put together: vertices, faces, and a colour (sRGB), a material and a glow for each face."""

    def __init__(self):
        self.v, self.f, self.c, self.m, self.g = [], [], [], [], []

    def add(self, verts, faces, colour, mat=0, glow=False):
        base = len(self.v)
        self.v.extend(tuple(map(float, p)) for p in verts)
        for f in faces:
            self.f.append(tuple(base + i for i in f))
            self.c.append(tuple(colour))
            self.m.append(mat)
            self.g.append(glow)
        return self

    def join(self, other, matrix=None):
        base = len(self.v)
        m = matrix or Matrix()
        self.v.extend(tuple(m @ Vector(p)) for p in other.v)
        self.f.extend(tuple(base + i for i in f) for f in other.f)
        self.c += other.c
        self.m += other.m
        self.g += other.g
        return self

    def mesh(self, name="shape", smooth=True):
        me = bpy.data.meshes.new(name)
        me.from_pydata(self.v, [], self.f)
        for k, vals in (("mat", self.m), ("glow", [int(x) for x in self.g])):
            a = me.attributes.new(k, "INT", "FACE")
            a.data.foreach_set("value", vals)
        a = me.attributes.new("tint", "FLOAT_COLOR", "FACE")
        a.data.foreach_set("color", np.array([(*c, 1) for c in self.c], np.float32).ravel())
        if smooth:
            me.polygons.foreach_set("use_smooth", [True] * len(me.polygons))
        me.update()
        return me

    def obj(self, name="shape", smooth=True):
        o = bpy.data.objects.new(name, self.mesh(name, smooth))
        bpy.context.scene.collection.objects.link(o)
        return o


def tube(points, radii, sides=6, twist=0.0, ends=True, flat=1.0):
    """A tube through points. Returns vertices and faces."""
    pts = [Vector(p) for p in points]
    verts, faces = [], []
    up = None
    for i, p in enumerate(pts):
        d = (pts[min(i + 1, len(pts) - 1)] - pts[max(i - 1, 0)]).normalized()
        if up is None:
            up = d.orthogonal().normalized()
        up = (up - d * up.dot(d)).normalized()
        side = d.cross(up)
        for k in range(sides):
            a = 2 * math.pi * k / sides + twist * i
            verts.append(p + (up * math.cos(a) * flat + side * math.sin(a)) * radii[i])
    for i in range(len(pts) - 1):
        for k in range(sides):
            a, b = i * sides + k, i * sides + (k + 1) % sides
            faces.append((a, b, b + sides, a + sides))
    if ends:
        faces.append(tuple(reversed(range(sides))))
        faces.append(tuple((len(pts) - 1) * sides + k for k in range(sides)))
    return verts, faces


def wander(rng, start, direction, length, steps, wobble, pull=(0, 0, 0)):
    """Points of a crooked line, such as a root or a branch."""
    p, d = Vector(start), Vector(direction).normalized()
    out = [p.copy()]
    for _ in range(steps):
        d = (d + Vector([rng.gauss(0, wobble) for _ in range(3)]) + Vector(pull)).normalized()
        p = p + d * (length / steps)
        out.append(p.copy())
    return out


def taper(a, b, n, power=1.0):
    return [a + (b - a) * (i / (n - 1)) ** power for i in range(n)]


def blob(centre, radius, seed=0, rough=0.25, detail=2, squash=(1, 1, 1), scale=1.6):
    """A lumpy ball: stones, heads, bodies."""
    bm = bmesh.new()
    bmesh.ops.create_icosphere(bm, subdivisions=detail, radius=1)
    r = np.ones(3) * radius
    verts = []
    for v in bm.verts:
        n = noise.noise(v.co * scale + Vector((seed * 7.3, seed * 3.1, seed))) + 0.5 * noise.noise(v.co * scale * 2.3 + Vector((seed, 0, 5)))
        p = v.co * (1 + rough * n)
        verts.append(Vector(centre) + Vector((p.x * r[0] * squash[0], p.y * r[1] * squash[1], p.z * r[2] * squash[2])))
    faces = [tuple(v.index for v in f.verts) for f in bm.faces]
    bm.free()
    return verts, faces


def slab(size, rng=None, chip=0.0, bevel=0.04, cuts=1):
    """A worn stone block standing on z = 0, centred in x and y."""
    bm = bmesh.new()
    bmesh.ops.create_cube(bm, size=1)
    bmesh.ops.scale(bm, vec=size, verts=bm.verts)
    bmesh.ops.translate(bm, vec=(0, 0, size[2] / 2), verts=bm.verts)
    if cuts:
        bmesh.ops.subdivide_edges(bm, edges=[e for e in bm.edges if e.calc_length() > 0.45], cuts=cuts, use_grid_fill=True)
    if bevel:
        sharp = [e for e in bm.edges if len(e.link_faces) == 2 and e.calc_face_angle(0) > 0.5]
        bmesh.ops.bevel(bm, geom=sharp, offset=bevel, segments=1, affect="EDGES")
    if chip and rng:
        for v in bm.verts:
            v.co += Vector([rng.gauss(0, chip) for _ in range(3)])
    bm.verts.ensure_lookup_table()
    bm.verts.index_update()
    out = [v.co.copy() for v in bm.verts], [tuple(v.index for v in f.verts) for f in bm.faces]
    bm.free()
    return out


def crystal(length, radius, sides=6, rng=None, tip=0.3):
    """A crystal growing along z from 0."""
    rng = rng or random
    j = [rng.uniform(0.8, 1.2) for _ in range(sides)]
    verts = []
    for z, r in ((0, 0.75), (length * (1 - tip), 1.0)):
        verts += [Vector((math.cos(2 * math.pi * k / sides) * radius * r * j[k], math.sin(2 * math.pi * k / sides) * radius * r * j[k], z + (rng.uniform(-0.1, 0.1) * length if z else 0))) for k in range(sides)]
    verts.append(Vector((rng.uniform(-0.3, 0.3) * radius, rng.uniform(-0.3, 0.3) * radius, length)))
    faces = [(k, (k + 1) % sides, sides + (k + 1) % sides, sides + k) for k in range(sides)]
    faces += [(sides + k, sides + (k + 1) % sides, 2 * sides) for k in range(sides)] + [tuple(reversed(range(sides)))]
    return verts, faces


def moved(geometry, matrix):
    v, f = geometry
    return [matrix @ Vector(p) for p in v], f


def aim(at, direction, spin=0.0):
    """Turns +z to a direction and moves there."""
    return Matrix.Translation(Vector(at)) @ Vector(direction).to_track_quat("Z", "Y").to_matrix().to_4x4() @ Matrix.Rotation(spin, 4, "Z")


def bone(s, a, b, r, colour, mat=0):
    """A long bone with knuckles."""
    a, b = Vector(a), Vector(b)
    s.add(*tube([a, a.lerp(b, 0.15), a.lerp(b, 0.5), a.lerp(b, 0.85), b], [r * 1.3, r * 0.8, r * 0.65, r * 0.8, r * 1.3], 6), colour, mat)
    side = (b - a).orthogonal().normalized() * r * 0.7
    for end in (a, b):
        for sign in (-1, 1):
            s.add(*blob(end + side * sign, r * 0.95, 1, 0.1, 1), colour, mat)


def skull(s, at, size, colour, turn=0.0, tilt=0.0, mat=0, eyes="#080606", glow=None):
    """A human skull looking along -y."""
    m = Matrix.Translation(Vector(at)) @ Matrix.Rotation(turn, 4, "Z") @ Matrix.Rotation(tilt, 4, "X") @ Matrix.Scale(size, 4)
    s.add(*moved(blob((0, 0.06, 0.12), 0.5, 3, 0.06, 2, (0.82, 1, 0.86)), m), colour, mat)
    s.add(*moved(blob((0, -0.26, -0.2), 0.3, 4, 0.08, 2, (0.9, 0.75, 0.75)), m), np.array(colour) * 0.93, mat)
    for x in (-0.16, 0.16):
        s.add(*moved(blob((x, -0.37, 0.05), 0.115, 5, 0.05, 2), m), rgb(eyes), mat)
        if glow:
            s.add(*moved(blob((x, -0.46, 0.04), 0.045, 5, 0.05, 1), m), rgb(glow), mat, True)
    s.add(*moved(blob((0, -0.47, -0.1), 0.05, 5, 0.05, 1, (0.8, 1, 1.6)), m), rgb(eyes), mat)
    for k in range(7):
        x = (k - 3) * 0.06
        s.add(*moved(slab((0.05, 0.05, 0.1), bevel=0, cuts=0), m @ Matrix.Translation((x, -0.45 + abs(x) * 0.5, -0.4))), np.array(colour) * 1.05, mat)


# ---------------------------------------------------------------- finishing

def occlusion(points, normals, tree, reach, rays=24, seed=1):
    """How open each point is, 0 to 1."""
    rng = random.Random(seed)
    dirs = []
    for _ in range(rays):
        u, a = rng.random(), rng.random() * math.tau
        r = math.sqrt(u)
        dirs.append(Vector((r * math.cos(a), r * math.sin(a), math.sqrt(1 - u))))
    out = np.empty(len(points))
    for i, (p, n) in enumerate(zip(points, normals)):
        n = Vector(n)
        if n.length < 1e-6:
            out[i] = 1
            continue
        q = n.to_track_quat("Z", "Y")
        start = Vector(p) + n * 0.02
        hidden = 0.0
        for d in dirs:
            hit = tree.ray_cast(start, q @ d, reach)
            if hit[0] is not None:
                hidden += 1 - hit[3] / reach * 0.7
        out[i] = 1 - hidden / rays
    return out


def apply(o):
    """The object's mesh with its modifiers."""
    deps = bpy.context.evaluated_depsgraph_get()
    me = bpy.data.meshes.new_from_object(o.evaluated_get(deps), preserve_all_data_layers=True, depsgraph=deps)
    o.modifiers.clear()
    o.data = me
    return o


def remesh(o, voxel, smooth=0, ratio=1.0):
    """Melts overlapping parts into one skin. Colours come back from the old mesh, by the nearest face."""
    src = o.data.copy()
    bm = bmesh.new()
    bm.from_mesh(src)
    tree = BVHTree.FromBMesh(bm)
    bm.free()
    mod = o.modifiers.new("r", "REMESH")
    mod.mode = "VOXEL"
    mod.voxel_size = voxel
    if smooth:
        s = o.modifiers.new("s", "SMOOTH")
        s.iterations, s.factor = smooth, 0.5
    if ratio < 1:
        d = o.modifiers.new("d", "DECIMATE")
        d.ratio = ratio
    apply(o)
    me = o.data
    me.polygons.foreach_set("use_smooth", [True] * len(me.polygons))
    near = [tree.find_nearest(p.center)[2] for p in me.polygons]
    near = [n if n is not None else 0 for n in near]
    for k in ("mat", "glow"):
        vals = np.zeros(len(src.polygons), np.int32)
        src.attributes[k].data.foreach_get("value", vals)
        a = me.attributes.get(k) or me.attributes.new(k, "INT", "FACE")
        a.data.foreach_set("value", vals[near])
    vals = np.zeros(len(src.polygons) * 4, np.float32)
    src.attributes["tint"].data.foreach_get("color", vals)
    if me.attributes.get("tint"):
        me.attributes.remove(me.attributes["tint"])
    a = me.attributes.new("tint", "FLOAT_COLOR", "FACE")
    a.data.foreach_set("color", vals.reshape(-1, 4)[near].ravel())
    return o


def join(objects):
    """Several objects as one, colours and all."""
    s = Shape()
    for o in objects:
        me = o.data
        m = np.zeros(len(me.polygons), np.int32); me.attributes["mat"].data.foreach_get("value", m)
        g = np.zeros(len(me.polygons), np.int32); me.attributes["glow"].data.foreach_get("value", g)
        c = np.zeros(len(me.polygons) * 4, np.float32); me.attributes["tint"].data.foreach_get("color", c)
        base = len(s.v)
        s.v += [tuple(o.matrix_world @ v.co) for v in me.vertices]
        s.f += [tuple(base + i for i in p.vertices) for p in me.polygons]
        s.c += [tuple(x[:3]) for x in c.reshape(-1, 4)]
        s.m += list(map(int, m))
        s.g += list(map(bool, g))
    return s


# ---------------------------------------------------------------- pictures

def cycles(width, height, samples=48, transparent=False):
    sc = bpy.context.scene
    sc.render.engine = "CYCLES"
    sc.cycles.samples = samples
    sc.cycles.use_denoising = True
    sc.render.resolution_x, sc.render.resolution_y = width, height
    sc.render.resolution_percentage = 100
    sc.render.film_transparent = transparent
    sc.view_settings.view_transform = "Standard"
    sc.render.image_settings.file_format = "PNG"
    sc.render.image_settings.color_mode = "RGBA" if transparent else "RGB"
    prefs = bpy.context.preferences.addons["cycles"].preferences
    for kind in ("HIP", "OPTIX", "CUDA"):
        try:
            prefs.compute_device_type = kind
            prefs.get_devices()
            if any(d.type == kind for d in prefs.devices):
                for d in prefs.devices:
                    d.use = d.type == kind
                sc.cycles.device = "GPU"
                break
        except TypeError:
            pass
    return sc


def background(colour, strength=1.0):
    w = bpy.data.worlds.new("w")
    bpy.context.scene.world = w
    w.use_nodes = True
    b = w.node_tree.nodes["Background"]
    b.inputs[0].default_value = (*linear(colour), 1)
    b.inputs[1].default_value = strength
    return w


def painted(name="painted", rough=0.8, glow=4.0):
    """A material that takes its colour from the mesh ("tint"), and shines where "glow" is set."""
    m = bpy.data.materials.get(name)
    if m:
        return m
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    nt = m.node_tree
    p = nt.nodes["Principled BSDF"]
    p.inputs["Roughness"].default_value = rough
    a = nt.nodes.new("ShaderNodeAttribute"); a.attribute_name = "tint"
    g = nt.nodes.new("ShaderNodeAttribute"); g.attribute_name = "glow"
    gam = nt.nodes.new("ShaderNodeGamma"); gam.inputs[1].default_value = 2.2
    mul = nt.nodes.new("ShaderNodeMath"); mul.operation = "MULTIPLY"; mul.inputs[1].default_value = glow
    nt.links.new(a.outputs["Color"], gam.inputs[0])
    nt.links.new(gam.outputs[0], p.inputs["Base Color"])
    nt.links.new(gam.outputs[0], p.inputs["Emission Color"])
    nt.links.new(g.outputs["Fac"], mul.inputs[0])
    nt.links.new(mul.outputs[0], p.inputs["Emission Strength"])
    return m


def render(path):
    bpy.context.scene.render.filepath = str(path)
    bpy.ops.render.render(write_still=True)
