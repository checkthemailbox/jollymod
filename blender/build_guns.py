"""Models Calora's five guns and writes meshes/gun_NAME.bin (the format of the cars, see car_kit.py).

Run: blender --background --python blender/build_guns.py (or exec it in Blender with ROOT set to the project's folder).

Everything is in centimetres: x to the right, y up, the muzzle towards -z, and 0 where the palm lies on the grip.
Parts: 0 the gun, 1 the magazine, 2 what slides (slide, cocking handle, bolt, pump), 3 a shell. Part 2's pivot is what it
turns about. The points after them have no shape: 4 the right palm, 5 the left one, 6 where the left hand takes the
magazine (or loads a shell), 7 where a hand pulls part 2, 8 the muzzle, 9 the eye behind the sights.
"""
import math
import os
import struct
import sys

import bmesh
import bpy
import numpy as np
from mathutils import Matrix, Vector, noise
from mathutils.bvhtree import BVHTree

ROOT = globals().get("ROOT") or os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(ROOT, "blender"))
from car_kit import box, fillet, lathe, moved, prism, quads, tube  # noqa: E402

BODY, MAG, SLIDE, SHELL = range(4)
# r, g, b, alpha, gloss, glow, and what its worn edges look like (or None)
MATS = {
    "blued": (34, 36, 41, 255, 0.62, 0, "worn"), "worn": (104, 107, 113, 255, 0.75, 0, None), "matte": (27, 28, 30, 255, 0.28, 0, "rubbed"),
    "rubbed": (58, 60, 64, 255, 0.45, 0, None), "polymer": (23, 24, 26, 255, 0.16, 0, "edge"), "edge": (42, 43, 46, 255, 0.2, 0, None),
    "steel": (142, 146, 152, 255, 0.85, 0, "bright"), "bright": (190, 193, 198, 255, 0.9, 0, None), "dark": (7, 7, 8, 255, 0.05, 0, None),
    "wood": (112, 58, 26, 255, 0.42, 0, "woodedge"), "woodedge": (146, 86, 44, 255, 0.4, 0, None), "bakelite": (92, 38, 18, 255, 0.5, 0, "woodedge"),
    "olive": (74, 78, 54, 255, 0.14, 0, "oliveedge"), "oliveedge": (98, 102, 74, 255, 0.18, 0, None), "rubber": (15, 15, 16, 255, 0.05, 0, None),
    "brass": (198, 150, 62, 255, 0.85, 0, None), "copper": (176, 98, 58, 255, 0.8, 0, None), "red": (150, 22, 20, 255, 0.35, 0, None),
    "flame": (255, 176, 60, 255, 0, 1, None), "core": (255, 246, 206, 255, 0, 1, None),
    "dot": (235, 240, 232, 255, 0.1, 1, None), "ember": (255, 60, 40, 255, 0.1, 1, None), "lens": (60, 90, 140, 40, 0.9, 0, None), "line": (4, 4, 4, 255, 0, 0, None),
}
NAMES = list(MATS)
GRAIN = {"wood", "woodedge", "bakelite"}


class Gun:
    def __init__(self, name, scale, points):
        self.name, self.scale, self.points = name, scale, points  # scale: pixels per centimetre (0.16 is real size)
        self.items = []

    def add(self, shape, mat, part=BODY, bevel=0.0, flip=False):
        """bevel: rounds the edges by that much and shows wear on them. flip: also a copy on the other side."""
        for side in (1, -1) if flip else (1,):
            bm = bmesh.new()
            vs = [bm.verts.new((p[0] * side, p[1], p[2])) for p in shape[0]]
            for f in shape[1]:
                try:
                    bm.faces.new([vs[i] for i in (f if side > 0 else reversed(f))])
                except ValueError:
                    pass
            bmesh.ops.remove_doubles(bm, verts=bm.verts[:], dist=1e-3)
            bmesh.ops.recalc_face_normals(bm, faces=bm.faces[:])
            worn = []
            wear = bm.faces.layers.int.new("wear")
            if bevel:
                sharp = [e for e in bm.edges if len(e.link_faces) == 2 and e.calc_face_angle(0) > 0.5]
                if sharp:
                    out = bmesh.ops.bevel(bm, geom=sharp, offset=bevel, segments=1, profile=0.5, affect="EDGES", clamp_overlap=True)
                    worn = [f for f in out["faces"] if f.is_valid]
            for f in worn:
                f[wear] = 1
            # cuts for the shadows and the grain, which are colours of corners
            lo, hi = [[g(v.co[k] for v in bm.verts) for k in range(3)] for g in (min, max)]
            for k, step in ((2, 3.0), (1, 0.6 if mat in GRAIN else 2.2)):
                n = int((hi[k] - lo[k]) / step)
                for i in range(1, n + 1):
                    at = Vector((0, 0, 0))
                    at[k] = lo[k] + (hi[k] - lo[k]) * i / (n + 1)
                    way = Vector((0, 0, 0))
                    way[k] = 1
                    bmesh.ops.bisect_plane(bm, geom=bm.verts[:] + bm.edges[:] + bm.faces[:], plane_co=at, plane_no=way, dist=1e-3)
            bmesh.ops.triangulate(bm, faces=bm.faces[:], quad_method="BEAUTY", ngon_method="EAR_CLIP")
            self.items.append((bm, mat, part))

    def triangles(self):
        P, N, M, G = [], [], [], []
        limit = math.cos(math.radians(36))
        for bm, mat, part in self.items:
            bm.normal_update()
            wear = bm.faces.layers.int["wear"]
            for f in bm.faces:
                if f.calc_area() < 1e-6:
                    continue
                m = NAMES.index(MATS[mat][6] if f[wear] and MATS[mat][6] else mat)
                ns = []
                for w in f.verts:
                    s = Vector()
                    for o in w.link_faces:
                        if o.normal.dot(f.normal) > limit:
                            s += o.normal * o.calc_area()
                    ns.append(tuple(s.normalized()) if s.length > 0 else tuple(f.normal))
                cs = [tuple(w.co) for w in f.verts]
                for i in range(1, len(cs) - 1):
                    P.append((cs[0], cs[i], cs[i + 1]))
                    N.append((ns[0], ns[i], ns[i + 1]))
                    M.append(m)
                    G.append(part)
        return np.array(P, float), np.array(N, float), np.array(M), np.array(G)

    def export(self, path):
        P, N, M, G = self.triangles()
        table = np.array([MATS[n][:6] for n in NAMES], float)
        glass = table[M, 3] < 255
        flat, normals = P.reshape(-1, 3), N.reshape(-1, 3)
        tree = BVHTree.FromPolygons(P[~glass].reshape(-1, 3).tolist(), np.arange((~glass).sum() * 3).reshape(-1, 3).tolist())
        rng = np.random.default_rng(1)
        rays = rng.normal(size=(24, 3))
        rays /= np.linalg.norm(rays, axis=1)[:, None]
        seen = {}
        ao = np.ones(len(flat))
        for i, (p, n) in enumerate(zip(flat, normals)):
            key = tuple(np.round(np.concatenate([p * 20, n * 20])).astype(int))
            if key not in seen:
                total = 0.0
                for r in rays:
                    hit = tree.ray_cast(Vector(p + n * 0.05), Vector(r + n * 1.02).normalized(), 5.0)
                    total += 1 if hit[0] is None else min(1, hit[3] / 5.0) ** 0.6
                seen[key] = total / len(rays)
            ao[i] = seen[key]
        ao = 0.42 + 0.58 * ao
        mat = np.repeat(M, 3)
        ao[(table[mat, 5] > 0) | (table[mat, 3] < 255)] = 1
        shade = np.ones(len(flat))
        for i, m in enumerate(mat):
            x, y, z = flat[i]
            if NAMES[m] in GRAIN:  # long streaks along the wood
                shade[i] = 1 + 0.42 * noise.noise((x * 0.5, y * 1.5 + 0.25 * math.sin(z * 0.16), z * 0.05)) + 0.12 * noise.noise((x, y * 4, z * 0.2))
            elif table[m, 3] == 255 and not table[m, 5]:  # handled metal is never one even colour
                shade[i] = 1 + 0.12 * noise.noise((x * 0.6, y * 0.6, z * 0.35))
        rgb = np.clip(table[mat, :3] * (ao * shade)[:, None], 0, 255)
        out = np.concatenate([np.round(flat * self.scale * 512), np.round(normals * 127), np.round(rgb), table[mat, 3:4],
                              np.round(table[mat, 4:5] * 255 * np.clip(ao * 1.6 - 0.6, 0.1, 1)[:, None]), table[mat, 5:6], np.repeat(G, 3)[:, None]], 1).astype(np.int64)
        assert np.abs(out[:, :3]).max() < 32768
        verts, back = np.unique(out, axis=0, return_inverse=True)
        idx = back.reshape(-1, 3)
        rec = np.zeros(len(verts), dtype=[("p", "<i2", 3), ("n", "i1", 3), ("c", "u1", 4), ("gloss", "u1"), ("glow", "u1"), ("part", "u1")])
        rec["p"], rec["n"], rec["c"], rec["gloss"], rec["glow"], rec["part"] = verts[:, :3], verts[:, 3:6], verts[:, 6:10], verts[:, 10], verts[:, 11], verts[:, 12]
        first, last = quads(idx[~glass]), quads(idx[glass]) if glass.any() else []
        with open(path, "wb") as fh:
            fh.write(b"JCAR" + struct.pack("<3i", len(self.points), len(verts), len(first) + len(last)))
            for p in self.points:
                fh.write(struct.pack("<3f", *(c * self.scale for c in p)))
            fh.write(rec.tobytes())
            fh.write(struct.pack("<i", len(first)))
            fh.write(np.array(first + last, "<i4").tobytes())
        return {"triangles": len(P), "corners": len(verts), "length": round(float(np.ptp(flat[:, 2])), 1), "parts": sorted(set(G.tolist()))}

    def show(self, at):
        """The same thing as an object in Blender (z up there), to look at and for the .blend file."""
        P, N, M, G = self.triangles()
        for part in sorted(set(G.tolist())):
            keep = G == part
            mesh = bpy.data.meshes.new(f"gun_{self.name}_{part}")
            mesh.from_pydata(P[keep].reshape(-1, 3).tolist(), [], np.arange(keep.sum() * 3).reshape(-1, 3).tolist())
            for n in NAMES:
                m = bpy.data.materials.get("gun_" + n) or bpy.data.materials.new("gun_" + n)
                m.use_nodes = True
                b = next(x for x in m.node_tree.nodes if x.type == "BSDF_PRINCIPLED")
                r, g, bl, a, gloss, glow, _ = MATS[n]
                b.inputs["Base Color"].default_value = (*((c / 255) ** 2.2 for c in (r, g, bl)), 1)
                b.inputs["Roughness"].default_value = 0.75 - 0.55 * gloss
                b.inputs["Metallic"].default_value = 0.9 if n in ("blued", "worn", "steel", "bright", "brass", "copper", "matte", "rubbed") else 0
                b.inputs["Alpha"].default_value = a / 255
                mesh.materials.append(m)
            mesh.polygons.foreach_set("material_index", M[keep])
            mesh.polygons.foreach_set("use_smooth", [True] * int(keep.sum()))
            mesh.normals_split_custom_set(N[keep].reshape(-1, 3).tolist())
            o = bpy.data.objects.new(mesh.name, mesh)
            o.matrix_world = Matrix.Translation(at) @ Matrix.Rotation(math.pi / 2, 4, "X") @ Matrix.Scale(0.01, 4)
            bpy.data.collections["Guns"].objects.link(o)


def ring(outer, inner, z0, z1, x=0, y=0, n=20):
    return moved(lathe([(inner, z0), (outer, z0), (outer, z1), (inner, z1)], n, "z"), (x, y, 0))


def rod(r, z0, z1, x=0, y=0, n=16):
    return moved(lathe([(1e-4, z0), (r, z0), (r, z1), (1e-4, z1)], n, "z"), (x, y, 0))


def pin(r, x, y, z, n=12):
    """A pin through the gun from side to side, x wide."""
    return moved(lathe([(1e-4, -x), (r, -x), (r, x), (1e-4, x)], n, "x"), (0, y, z))


def round_(kind, r, long, at=(0, 0, 0)):
    """A cartridge pointing forwards: its case and its bullet."""
    case = moved(lathe([(1e-4, 0), (r, 0), (r, -long * 0.66), (r * 0.72, -long * 0.74), (1e-4, -long * 0.74)], 12, "z"), at)
    tip = moved(lathe([(1e-4, -long * 0.7), (r * 0.68, -long * 0.7), (r * 0.62, -long * 0.85), (r * 0.25, -long * 0.98), (1e-4, -long)], 12, "z"), at)
    return case, tip


def guard(g, z0, z1, top, low, r=0.28, mat="blued"):
    """A trigger guard from z0 (front) to z1, and the trigger in it."""
    g.add(tube([(0, top, z0), (0, low + 1, z0 - 0.2), (0, low, z0 + 1), (0, low, z1 - 1), (0, low + 0.8, z1)], r, 8), mat)
    m = (z0 + z1) / 2 + 0.7
    g.add(tube([(0, top + 0.3, m - 0.3), (0, top - 0.8, m - 0.1), (0, top - 1.7, m - 0.5), (0, top - 2.3, m - 1.1)], [0.32, 0.34, 0.3, 0.2], 8), "matte")


def curved(points, w, lo, hi, n):
    """A curved magazine: a strip of width w (front to back) along points (z, y), from lo to hi in x."""
    front, back = [], []
    for i, (z, y) in enumerate(points):
        a, b = points[max(0, i - 1)], points[min(len(points) - 1, i + 1)]
        d = math.hypot(b[0] - a[0], b[1] - a[1])
        nz, ny = -(b[1] - a[1]) / d, (b[0] - a[0]) / d
        front.append((z - nz * w / 2, y - ny * w / 2))
        back.append((z + nz * w / 2, y + ny * w / 2))
    return prism(front + back[::-1], lo, hi)


def pistol():
    g = Gun("pistol", 0.27, [(0, 0, 0), (0, 0, 0), (0, 5.6, 0), (0, 0, 0), (0, -5.6, 1.6), (0.8, -6.6, -0.6), (-3, -8, 8), (0, 6.3, 4), (0, 5.9, -13.6), (0, 8.3, 26)])
    # the frame: one outline from the dust cover to the grip
    frame = fillet([(-12.2, 2.9, 0.4), (-12.2, 4.5, 0), (5.6, 4.5, 0.2), (6.4, 3.4, 0.4), (4.4, 2.2, 1), (4.6, -1, 2), (6.4, -7.2, 0.3), (1.2, -7.6, 0.4), (-0.6, -2, 2), (-1.2, 1.6, 1), (-6.4, 2.0, 1), (-7, 2.9, 0.4)])
    g.add(prism(frame, -1.35, 1.35), "polymer", bevel=0.35)
    guard(g, -6.4, -1.0, 2.2, -1.4, 0.34, "polymer")
    for i in range(9):  # the ribs of the grip, on its sides and its back
        y = 0.6 - i * 0.85
        z = 1.6 + (0.6 - y) * 0.27
        g.add(moved(box((-0.12, -0.2, -1.7), (0.12, 0.2, 1.9), 0.08, 1), (1.38, y, z), rx=-0.12), "edge", flip=True)
        g.add(moved(box((-0.8, -0.16, -0.12), (0.8, 0.16, 0.12), 0.06, 1), (0, y - 0.6, z + 2.75)), "edge")
    for i in range(3):  # the rail
        g.add(box((-1.1, 2.55, -11.6 + i * 1.4), (1.1, 2.95, -10.8 + i * 1.4), 0.08, 1), "polymer")
    g.add(pin(0.22, 1.42, 2.7, -0.6), "steel")
    g.add(pin(0.25, 1.42, 3.4, -6.6), "steel")
    g.add(box((-1.62, 3.7, -3.4), (-1.3, 4.3, 1.4), 0.12, 1), "blued", bevel=0.05)  # the slide stop
    g.add(moved(lathe([(1e-4, -1.6), (0.5, -1.6), (0.5, 1.6), (1e-4, 1.6)], 12, "x"), (0, 1.0, -0.7)), "matte")  # the magazine button
    # the slide
    cut = [(-1.4, 4.5), (1.4, 4.5), (1.4, 6.9), (0.85, 7.6), (-0.85, 7.6), (-1.4, 6.9)]
    g.add(prism(cut, -12.6, 5.8, "z"), "blued", SLIDE, bevel=0.12)
    for z0, n in ((1.2, 7), (-11.2, 4)):  # its serrations
        for i in range(n):
            g.add(moved(box((-0.05, -1.05, -0.13), (0.05, 1.05, 0.13)), (1.42, 5.75, z0 + i * 0.6), rx=0.2), "dark", SLIDE, flip=True)
    g.add(box((0.5, 5.7, -5.2), (1.44, 7.63, -0.8), 0.1, 1), "dark", SLIDE)  # the port, and the barrel in it
    g.add(box((0.45, 5.8, -4.9), (1.46, 7.66, -1.3), 0.15, 1), "steel", SLIDE)
    g.add(box((1.3, 6.0, -0.8), (1.52, 6.5, 1.0), 0.06, 1), "steel", SLIDE)  # the extractor
    g.add(ring(0.62, 0.45, -13.5, -12.0, 0, 5.9), "steel")
    g.add(rod(0.46, -13.0, -12.4, 0, 5.9), "dark")
    g.add(rod(0.32, -12.75, -12.3, 0, 4.95), "steel", SLIDE)
    g.add(box((-0.2, 7.5, -12.0), (0.2, 8.15, -11.2), 0.05, 1), "matte", SLIDE)
    g.add(box((-0.13, 7.85, -11.22), (0.13, 8.1, -11.16)), "dot", SLIDE)
    for s in (-1, 1):
        g.add(box((s * 0.65 - 0.38, 7.5, 3.8), (s * 0.65 + 0.38, 8.2, 4.7), 0.06, 1), "matte", SLIDE)
        g.add(box((s * 0.6 - 0.13, 7.85, 4.68), (s * 0.6 + 0.13, 8.1, 4.74)), "dot", SLIDE)
    # the magazine: it slides out along the grip
    lean = 0.27
    g.add(prism([(-0.2, 2.6), (3.3, 2.6), (3.3 + lean * 10.4, -7.8), (-0.2 + lean * 10.4 + 0.2, -7.8)], -0.95, 0.95), "blued", MAG, bevel=0.12)
    g.add(prism(fillet([(1.0, -7.5, 0.2), (6.9, -7.1, 0.3), (7.1, -8.3, 0.3), (0.9, -8.6, 0.4)]), -1.4, 1.4), "polymer", MAG, bevel=0.2)
    for i in range(4):
        g.add(pin(0.17, 0.97, 0.6 - i * 1.9, 2.3 + i * 0.5), "brass", MAG)
    for y, x in ((2.75, 0), (2.2, 0.25)):
        case, tip = round_("9mm", 0.45, 2.9, (x, y, 3.0))
        g.add(case, "brass", MAG)
        g.add(tip, "copper", MAG)
    return g


def smg():
    g = Gun("smg", 0.235, [(0, 0, 0), (0, 0, 0), (-1.2, 9.3, -19), (0, 0, 0), (0, -5.4, 1.0), (0, -4.6, -18), (-4, -15, -7.5), (-2.6, 9.6, -20.5), (0, 7.2, -31), (0, 11.75, 27)])
    # the receiver: a pressed steel shell, narrower at the top, with its long ribs
    shell = fillet([(-2.0, 4.4, 0.3), (2.0, 4.4, 0.3), (2.1, 7.6, 0.8), (1.55, 9.9, 0.9), (-1.55, 9.9, 0.9), (-2.1, 7.6, 0.8)], 3)
    g.add(prism(shell, -16.5, 13.5, "z"), "matte", bevel=0.15)
    for y, z0, z1 in ((8.9, -15, 2.5), (5.9, -9, 11)):
        g.add(moved(tube([(1.95 if y < 8 else 1.72, y, z0), (1.95 if y < 8 else 1.72, y, z1)], 0.28, 8), (0, 0, 0)), "matte", flip=True)
    g.add(box((1.55, 7.3, -7.5), (2.16, 9.0, -1.5), 0.15, 1), "dark")  # the port, and the bolt in it
    g.add(box((1.5, 7.5, -7.1), (2.2, 8.8, -2.6), 0.2, 1), "steel")
    g.add(ring(2.25, 1.3, 12.6, 14.2, 0, 7.2, 24), "matte", bevel=0.1)
    # the lower: the grip and its housing
    low = fillet([(-6.8, 4.6, 0.2), (10.5, 4.6, 0.3), (10.5, 3.4, 0.6), (4.4, 2.4, 1.2), (4.2, -1, 2), (6.2, -7.4, 0.6), (2.0, -8.2, 0.6), (-0.6, -2, 2), (-1.2, 2.2, 1), (-6.8, 2.8, 0.4)])
    g.add(prism(low, -1.55, 1.55), "polymer", bevel=0.4)
    for i in range(7):
        g.add(moved(box((-0.1, -0.18, -1.5), (0.1, 0.18, 1.6), 0.06, 1), (1.58, -0.6 - i * 0.9, 1.9 + i * 0.26), rx=-0.12), "edge", flip=True)
    guard(g, -6.6, -1.0, 2.8, -0.9, 0.3, "polymer")
    g.add(pin(0.55, 1.85, 3.4, 0.6), "matte", bevel=0.08)  # the selector
    g.add(moved(box((-0.12, -0.3, -2.2), (0.12, 0.3, 0.3), 0.08, 1), (-1.85, 3.4, 0.6), rx=0.35), "matte")
    for i, c in enumerate(("dot", "red", "red")):
        g.add(moved(box((-0.03, -0.16, -0.16), (0.03, 0.16, 0.16)), (-1.57, 2.7 + i * 0.7, -2.6)), c)
    g.add(pin(0.3, 1.66, 4.0, 9.4), "steel")
    g.add(pin(0.3, 1.66, 3.9, -5.6), "steel")
    # the magazine well, the handguard and the cocking tube over it
    g.add(prism(fillet([(-14.6, 5.2, 0.2), (-8.4, 5.2, 0.2), (-8.6, 1.8, 0.4), (-14.8, 1.8, 0.4)]), -1.75, 1.75), "matte", bevel=0.25)
    hand = fillet([(-15.4, 8.2, 0.4), (-15.2, 4.6, 0.6), (-17, 3.4, 1), (-25.2, 3.6, 1), (-26.6, 4.8, 0.5), (-26.6, 8.2, 0.4)])
    g.add(prism(hand, -2.1, 2.1), "polymer", bevel=0.7)
    for i in range(6):
        g.add(box((2.02, 4.7, -24.8 + i * 1.5), (2.24, 7.4, -24.0 + i * 1.5), 0.1, 1), "edge", flip=True)
    g.add(rod(1.15, -28.6, -15.5, 0, 9.3), "matte", bevel=0.12)
    g.add(box((-1.22, 9.0, -25.5), (-0.7, 9.7, -17.5)), "dark")
    g.add(tube([(-0.6, 9.3, -19), (-2.0, 9.4, -19.1), (-3.2, 9.6, -19.8)], [0.42, 0.42, 0.55], 10), "matte", SLIDE)
    # the barrel, its lugs, and the hooded front sight
    g.add(ring(0.78, 0.45, -31.4, -26, 0, 7.2), "blued", bevel=0.06)
    g.add(rod(0.46, -30.8, -30, 0, 7.2), "dark")
    for a in (0, 2.09, 4.19):
        g.add(moved(box((-0.2, 0.6, -0.5), (0.2, 1.05, 0.5), 0.05, 1), (0, 7.2, -29.6), rz=a), "blued")
    g.add(box((-0.7, 7.6, -28.4), (0.7, 11.0, -26.6), 0.2, 1), "matte", bevel=0.05)
    g.add(ring(1.15, 0.9, -28.2, -26.6, 0, 11.6, 24), "matte")
    g.add(box((-0.1, 10.6, -27.6), (0.1, 11.6, -27.3)), "matte")
    # the drum of the rear sight
    g.add(box((-0.9, 9.7, 8.4), (0.9, 10.5, 11.6), 0.1, 1), "matte", bevel=0.05)
    g.add(moved(ring(1.05, 0.42, -0.7, 0.7, 0, 0, 20), (0, 11.6, 10)), "matte", bevel=0.05)
    # the stock: two rails and the butt
    for s in (-1, 1):
        g.add(tube([(s * 1.75, 6.4, 6), (s * 1.75, 6.4, 30.5)], 0.36, 10), "blued")
    g.add(prism(fillet([(30, 8.6, 0.5), (31.8, 8.8, 0.5), (32.4, 0.4, 0.8), (30.6, 0.2, 0.6), (29.8, 4.4, 1.5)]), -1.7, 1.7), "polymer", bevel=0.4)
    for i in range(6):
        g.add(box((-1.4, 1.2 + i * 1.2, 31.6), (1.4, 1.6 + i * 1.2, 32.4), 0.1, 1), "rubber")
    # the magazine, curved forwards
    arc = [(-11.6 - 0.0032 * t * t * 1.4, 4.6 - t) for t in np.linspace(0, 23, 9)]
    g.add(curved(arc, 3.7, -1.1, 1.1, 0), "blued", MAG, bevel=0.2)
    for i in range(5):
        t = 6.5 + i * 3.6
        g.add(moved(box((-0.06, -0.14, -1.2), (0.06, 0.14, 1.2), 0.05, 1), (1.12, 4.6 - t, -11.6 - 0.0045 * t * t), rx=0.009 * t), "worn", MAG, flip=True)
    g.add(moved(box((-1.3, -0.5, -2.1), (1.3, 0.4, 2.1), 0.15, 1), (0, -18.6, -13.95), rx=0.2), "matte", MAG, bevel=0.05)
    for y, x in ((4.9, 0.2), (4.3, -0.25)):
        case, tip = round_("9mm", 0.45, 2.9, (x, y, -10.3))
        g.add(case, "brass", MAG)
        g.add(tip, "copper", MAG)
    return g


def rifle():
    g = Gun("rifle", 0.23, [(0, 0, 0), (0, 0, 0), (0, 7.4, -4), (0, 0, 0), (0, -5.6, 1.4), (0, -4.4, -26), (-4, -12, -11.5), (3.4, 7.6, -7), (0, 6.6, -60), (0, 11.4, 22)])
    # the receiver
    g.add(prism(fillet([(-19, 3.6, 0.2), (-19, 7.6, 0.2), (8.4, 7.6, 0.2), (8.4, 4.4, 0.4), (5, 3.3, 0.6)]), -1.7, 1.7), "blued", bevel=0.18)
    cover = [(1.62 * math.cos(a), 7.3 + 2.3 * math.sin(a)) for a in np.linspace(0, math.pi, 13)]
    g.add(prism(cover, -11.4, 8.3, "z"), "blued", bevel=0.08)
    for i in range(6):  # the ribs pressed into the cover
        a = np.linspace(0.12, math.pi - 0.12, 11)
        g.add(tube([(1.63 * math.cos(t), 7.3 + 2.31 * math.sin(t), -9 + i * 2.7) for t in a], 0.17, 6), "blued")
    g.add(box((0.6, 7.2, -11.2), (1.76, 9.0, -1.0), 0.1, 1), "dark")
    # the bolt carrier with the handle
    g.add(box((0.4, 7.3, -10.9), (1.85, 8.7, -1.6), 0.2, 1), "steel", SLIDE, bevel=0.08)
    g.add(tube([(1.4, 7.9, -7.2), (2.7, 7.9, -7.2), (3.7, 8.2, -7.8)], [0.5, 0.45, 0.55], 10), "steel", SLIDE)
    # the long lever of the safety, rivets, the magazine catch
    g.add(prism(fillet([(6.6, 5.4, 0.4), (6.6, 6.9, 0.4), (-2, 7.3, 0.4), (-6.8, 7.0, 0.3), (-6.8, 6.3, 0.3), (-1, 6.2, 0.6)]), 1.7, 1.95), "blued", bevel=0.05)
    g.add(pin(0.75, 2.02, 6.1, 5.6), "blued", bevel=0.06)
    for y, z in ((4.4, -17.5), (6.4, -17.5), (5.4, -15.6), (4.4, 3.2), (6.8, 7.4), (4.9, 7.4), (4.5, -2.2)):
        g.add(pin(0.27, 1.82, y, z), "worn")
    guard(g, -8.2, -1.2, 3.5, 0.0, 0.28)
    g.add(tube([(0, 3.4, -9.0), (0, 1.9, -9.4), (0, 1.0, -8.8)], [0.5, 0.4, 0.35], 8), "blued")
    # the grip
    g.add(prism(fillet([(-1.4, 3.6, 0.2), (3.0, 3.6, 0.3), (3.6, 0, 3), (5.8, -7.6, 0.8), (2.4, -8.6, 0.8), (-0.2, -2, 3)]), -1.45, 1.45), "bakelite", bevel=0.55)
    # the wood: the stock and both handguards
    stock = fillet([(8.2, 7.4, 0.2), (13, 7.6, 3), (30, 6.2, 0.8), (31, -5.4, 0.8), (27, -5.2, 2), (14, 2.6, 6), (8.2, 3.7, 0.3)])
    g.add(prism(stock, -1.75, 1.75), "wood", bevel=0.6)
    g.add(prism(fillet([(30.0, 6.4, 0.4), (30.8, 6.3, 0.3), (31.7, -5.5, 0.3), (30.6, -5.6, 0.4)]), -1.7, 1.7), "blued", bevel=0.12)
    g.add(moved(lathe([(1e-4, -1.9), (0.8, -1.9), (0.8, 1.9), (1e-4, 1.9)], 14, "x"), (0, -1.0, 25)), "blued")
    low = [(-2.2, 6.5), (-2.3, 5.0), (-1.7, 3.7), (1.7, 3.7), (2.3, 5.0), (2.2, 6.5)]
    g.add(prism(low, -36.5, -19.2, "z"), "wood", bevel=0.4)
    for y in (4.7, 5.6):
        g.add(tube([(2.28 if y < 5 else 2.24, y, -34.5), (2.28 if y < 5 else 2.24, y, -21.5)], 0.13, 6), "dark", flip=True)
    up = [(2.0 * math.cos(a), 6.9 + 3.0 * math.sin(a)) for a in np.linspace(0, math.pi, 13)]
    g.add(prism(up, -35.8, -20.6, "z"), "wood", bevel=0.25)
    for z in (-37.0, -20.4):  # the steel that holds them
        g.add(box((-2.3, 3.6, z - 0.5), (2.3, 7.0, z + 0.7), 0.3, 1), "blued", bevel=0.06)
    # the rear sight, barrel, gas tube and front sight
    g.add(prism(fillet([(-20.0, 7.4, 0.2), (-20.0, 9.8, 0.4), (-15.4, 10.4, 0.3), (-11.6, 9.4, 0.3), (-11.6, 7.4, 0.2)]), -1.2, 1.2), "blued", bevel=0.12)
    g.add(moved(box((-0.75, 0, -4.2), (0.75, 0.35, 3.0), 0.08, 1), (0, 10.2, -15.0), rx=-0.05), "blued", bevel=0.04)
    for s in (-1, 1):
        g.add(box((s * 0.5 - 0.27, 10.3, -12.3), (s * 0.5 + 0.27, 11.05, -11.8), 0.05, 1), "blued")
    g.add(rod(0.8, -58.5, -19, 0, 6.6), "blued")
    g.add(rod(0.95, -42.5, -36, 0, 8.9), "blued")
    g.add(prism(fillet([(-45, 5.6, 0.2), (-41.4, 5.6, 0.2), (-41.4, 9.8, 0.4), (-43.4, 9.8, 0.6), (-45, 7.6, 0.4)]), -1.15, 1.15), "blued", bevel=0.15)
    g.add(prism(fillet([(-56, 5.5, 0.2), (-52.4, 5.5, 0.2), (-53, 9.9, 0.6), (-55.6, 9.9, 0.6)]), -1.0, 1.0), "blued", bevel=0.15)
    g.add(ring(1.25, 1.0, -55.2, -53.6, 0, 10.7, 20), "blued")
    g.add(box((-0.11, 9.3, -54.6), (0.11, 10.85, -54.3)), "worn")
    g.add(rod(0.26, -57.2, -36, 0, 4.9, 8), "steel")  # the cleaning rod
    g.add(ring(1.15, 0.5, -61.4, -57.6, 0, 6.6), "blued", bevel=0.1)
    g.add(moved(box((-0.75, -0.2, -1.3), (0.75, 0.5, 1.4), 0.1, 1), (0, 5.7, -60.8), rx=0.45), "blued")
    g.add(rod(0.52, -60.6, -59.8, 0, 6.6), "dark")
    # the magazine: a strong curve, with its three ribs
    arc = [(-13.4 - 0.0165 * t * t, 4.2 - t) for t in np.linspace(0, 18.5, 11)]
    g.add(curved(arc, 5.6, -1.25, 1.25, 0), "blued", MAG, bevel=0.22)
    for off in (-1.7, 0, 1.7):
        rib = []
        for t in np.linspace(4.5, 17, 8):
            lean = math.atan(0.033 * t)
            rib.append((1.27, 4.2 - t - off * math.sin(lean), -13.4 - 0.0165 * t * t + off * math.cos(lean)))
        g.add(tube(rib, 0.2, 6), "blued", MAG, flip=True)
    g.add(moved(box((-1.45, -0.35, -3.3), (1.45, 0.35, 3.3), 0.15, 1), (0, -14.4, -19.2), rx=0.55), "blued", MAG, bevel=0.06)
    for y, x in ((4.6, 0.25), (3.9, -0.3)):
        case, tip = round_("7.62", 0.56, 5.6, (x, y, -10.8))
        g.add(case, "brass", MAG)
        g.add(tip, "copper", MAG)
    return g


def shotgun():
    g = Gun("shotgun", 0.22, [(0, 0, 0), (0, 0, 0), (0, 4.5, -29), (0, 0, 0), (0, -4.8, 2.2), (0, -5.4, -28), (0, -5.4, -12), (0, 0.6, -29), (0, 7.6, -65), (0, 10.6, 24)])
    # the receiver, with the loading port under it and the ejection port on its right
    g.add(prism(fillet([(-18, 3.2, 0.2), (-18, 8.9, 0.4), (-1, 9.1, 1), (4.6, 7.0, 1), (4.6, 3.6, 0.6), (0, 2.6, 0.6)]), -1.85, 1.85), "blued", bevel=0.35)
    g.add(box((-1.1, 2.4, -16.5), (1.1, 3.4, -6.5), 0.2, 1), "dark")
    g.add(moved(box((-0.95, -0.12, -4), (0.95, 0.12, 4), 0.1, 1), (0, 2.95, -11.2), rx=0.03), "steel")
    g.add(box((1.4, 5.8, -14.5), (1.92, 8.2, -6.5), 0.2, 1), "dark")
    g.add(box((1.35, 6.0, -14.0), (1.96, 8.0, -7.2), 0.25, 1), "steel")
    for z in (-3.4, -16.8):
        g.add(pin(0.28, 1.95, 4.3, z), "worn")
    g.add(pin(0.35, 2.05, 3.6, -0.2), "red")  # the safety
    # shells on the side of the receiver
    g.add(box((-2.05, 3.6, -14.6), (-1.8, 8.4, -2.6), 0.08, 1), "polymer")
    for i in range(5):
        z = -13.5 + i * 2.45
        g.add(moved(lathe([(1e-4, -2.4), (1.0, -2.4), (1.0, 2.9), (1e-4, 2.9)], 14, "y"), (-3.0, 5.9, z)), "red")
        g.add(moved(lathe([(1e-4, -3.4), (1.1, -3.4), (1.1, -3.1), (1.03, -3.1), (1.03, -1.8), (1e-4, -1.8)], 14, "y"), (-3.0, 5.9, z)), "brass")
        g.add(moved(ring(1.16, 0.95, -0.5, 0.5, 0, 0, 14), (-3.0, 6.0, z), rx=math.pi / 2), "polymer")
    # the barrel and the tube under it
    g.add(ring(1.15, 0.92, -66, -17.5, 0, 7.6, 20), "blued", bevel=0.05)
    g.add(rod(0.94, -64, -63, 0, 7.6), "dark")
    g.add(rod(1.35, -56, -17.5, 0, 4.5, 20), "blued", bevel=0.05)
    g.add(moved(lathe([(1e-4, -58.6), (0.7, -58.6), (1.1, -58.0), (1.5, -57.4), (1.5, -55.4), (1e-4, -55.4)], 20, "z"), (0, 4.5, 0)), "matte")
    for i in range(3):
        g.add(ring(1.56, 1.3, -57.2 + i * 0.6, -56.95 + i * 0.6, 0, 4.5), "rubbed")
    g.add(box((-1.3, 4.6, -54.6), (1.3, 7.4, -53.0), 0.3, 1), "blued", bevel=0.08)
    g.add(moved(lathe([(1e-4, -0.35), (0.25, -0.25), (0.35, 0), (0.25, 0.25), (1e-4, 0.35)], 10, "z"), (0, 8.95, -64.4)), "brass")
    g.add(box((-0.35, 8.6, -65), (0.35, 8.8, -18), 0.05, 1), "blued")  # the rib along the barrel
    # the pump
    fore = [(-1.7, 6.2), (-2.35, 5.2), (-2.35, 3.6), (-1.5, 2.3), (1.5, 2.3), (2.35, 3.6), (2.35, 5.2), (1.7, 6.2)]
    g.add(prism(fore, -38, -21, "z"), "wood", SLIDE, bevel=0.35)
    for i in range(12):  # its grooves run round it
        g.add(prism([(x * 1.03, 4.25 + (y - 4.25) * 1.04) for x, y in fore], -36.6 + i * 1.25, -36.1 + i * 1.25, "z"), "woodedge", SLIDE)
    for s in (-1, 1):
        g.add(box((s * 1.45 - 0.15, 3.9, -21.5), (s * 1.45 + 0.15, 4.9, -11), 0.05, 1), "steel", SLIDE)
    guard(g, -5.6, 1.2, 2.8, -0.6, 0.3)
    # the stock, with a grip of its own, and the rubber behind it
    stock = fillet([(4.2, 7.4, 0.3), (8, 7.0, 3), (33, 4.8, 0.6), (33.6, -7.6, 0.8), (28, -7.2, 3), (12, 0.2, 5), (6.4, -4.4, 1.5), (3.0, -4.6, 1.5), (0.8, 2.8, 2)])
    g.add(prism(stock, -1.75, 1.75), "wood", bevel=0.65)
    g.add(prism(fillet([(32.8, 5.0, 0.3), (35.2, 4.8, 0.8), (35.8, -7.6, 0.8), (33.4, -7.8, 0.3)]), -1.7, 1.7), "rubber", bevel=0.35)
    # the shell in the hand
    g.add(moved(lathe([(1e-4, -4.6), (0.85, -4.6), (1.0, -4.3), (1.0, 0), (1e-4, 0)], 16, "z"), (0, 1.9, -9)), "red", SHELL)
    g.add(moved(lathe([(1e-4, -0.6), (1.04, -0.6), (1.04, 1.4), (1.16, 1.4), (1.16, 1.7), (1e-4, 1.7)], 16, "z"), (0, 1.9, -9)), "brass", SHELL)
    return g


def sniper():
    g = Gun("sniper", 0.215, [(0, 0, 0), (0, 0, 0), (0, 7.4, 0), (0, 0, 0), (0, -5.6, 1.8), (0, -5.2, -26), (-4, -5, -5.5), (4.8, 3.6, -0.4), (0, 7.4, -84), (0, 13.6, 7.5)])
    # the stock: olive, with a hole for the thumb and a cheek rest
    fore = fillet([(-42, 6.6, 0.4), (-42, 4.2, 1), (-20, 3.0, 2), (-16.8, 2.4, 0.6), (-6.2, 2.2, 0.4), (-1.4, 3.2, 0.6), (3.6, 3.2, 0.5), (5.8, 6.6, 0.4)])
    g.add(prism(fore, -2.3, 2.3), "olive", bevel=0.8)
    g.add(prism(fillet([(-1.6, 3.8, 0.3), (3.4, 3.8, 0.6), (3.6, -1, 3), (6.0, -8.2, 0.8), (1.6, -8.8, 0.8), (-0.4, -2.2, 3)]), -1.6, 1.6), "olive", bevel=0.6)
    butt = fillet([(2.6, 7.4, 0.5), (7, 7.4, 1.5), (11, 8.4, 2), (31, 8.0, 0.6), (31.6, -5.6, 0.8), (27, -5.4, 1.5), (13, -1.6, 4), (5.2, -5.4, 1), (4.4, -3.4, 0.8), (10.6, 0.8, 2.5), (10.2, 3.8, 2), (3.6, 4.2, 1)])
    g.add(prism(butt, -1.8, 1.8), "olive", bevel=0.6)
    g.add(prism(fillet([(12, 8.0, 0.4), (13, 9.7, 1), (25.4, 9.7, 1), (26.4, 8.0, 0.4)]), -1.6, 1.6), "polymer", bevel=0.5)
    g.add(prism(fillet([(31.0, 8.2, 0.3), (33.4, 8.0, 0.8), (34, -5.6, 0.8), (31.6, -5.8, 0.3)]), -1.75, 1.75), "rubber", bevel=0.35)
    for z in (14.5, 24):
        g.add(pin(0.7, 1.95, 6.8, z), "matte", bevel=0.08)
    for i in range(7):
        g.add(moved(box((-0.1, -0.2, -1.5), (0.1, 0.2, 1.6), 0.06, 1), (1.62, -0.8 - i * 0.95, 1.9 + i * 0.27), rx=-0.12), "oliveedge", flip=True)
    for i in range(5):
        g.add(box((2.24, 4.2, -38 + i * 3.4), (2.4, 5.8, -36.2 + i * 3.4), 0.1, 1), "dark", flip=True)
    # the action
    g.add(rod(1.75, -21, 5.5, 0, 7.4, 24), "matte", bevel=0.12)
    g.add(box((0.5, 7.2, -10.5), (1.85, 9.0, -3.5), 0.2, 1), "dark")
    g.add(rod(0.95, -12, 8.6, 0, 7.4, 18), "steel", SLIDE)
    g.add(rod(1.25, 5.6, 9.4, 0, 7.4, 18), "matte", SLIDE, bevel=0.15)
    g.add(tube([(0.6, 7.2, 1.6), (2.4, 6.6, 1.6), (4.3, 5.7, 1.2)], [0.42, 0.4, 0.42], 10), "steel", SLIDE)
    g.add(moved(lathe([(1e-4, -1.2), (0.7, -1.05), (1.05, -0.4), (1.05, 0.4), (0.7, 1.05), (1e-4, 1.2)], 14, "x"), (4.9, 5.5, 1.1)), "polymer", SLIDE)
    guard(g, -6.0, 0.2, 2.6, -0.6, 0.3, "matte")
    # the heavy barrel: its flutes, and the brake at its end
    g.add(moved(lathe([(1e-4, -20.5), (1.6, -20.5), (1.45, -30), (1.2, -44), (1.1, -76), (1e-4, -76)], 20, "z"), (0, 7.4, 0)), "matte")
    for i in range(6):
        a = i * math.pi / 3 + 0.3
        g.add(tube([(1.12 * math.cos(a), 7.4 + 1.12 * math.sin(a), -73), (1.24 * math.cos(a), 7.4 + 1.24 * math.sin(a), -46)], 0.2, 6), "dark")
    g.add(ring(1.7, 0.6, -84.4, -75.5, 0, 7.4, 20), "matte", bevel=0.2)
    for i in range(3):
        g.add(box((1.2, 6.7, -83 + i * 2.3), (1.8, 8.1, -81.7 + i * 2.3), 0.1, 1), "dark", flip=True)
    g.add(rod(0.62, -83.6, -82.6, 0, 7.4), "dark")
    # the rail, the rings and the scope: a real tube to look through, with its hairlines
    g.add(box((-1.05, 8.8, -20), (1.05, 9.7, 5), 0.1, 1), "matte", bevel=0.06)
    for i in range(17):
        g.add(box((-1.12, 9.6, -19.6 + i * 1.45), (1.12, 9.95, -18.9 + i * 1.45), 0.05, 1), "matte")
    Y = 13.6
    outside = [(2.15, 3.4), (2.2, 2.8), (2.2, -1.6), (1.55, -3.6), (1.55, -17), (2.0, -20), (2.85, -23.6), (2.95, -29.6), (2.85, -30.0)]
    inside = [(2.6, -30.0), (2.55, -24), (1.35, -17.5), (1.35, -4), (1.9, -1.4), (1.9, 3.4)]
    g.add(moved(lathe(outside + inside, 28, "z"), (0, Y, 0)), "matte", bevel=0.0)
    g.add(rod(2.58, -28.9, -28.8, 0, Y, 28), "lens")
    g.add(rod(1.92, 2.3, 2.4, 0, Y, 28), "lens")
    for a in range(4):
        g.add(moved(box((-0.035, 0.18, -0.01), (0.035, 1.36, 0.01)), (0, Y, -8), rz=a * math.pi / 2), "line")
    g.add(box((-0.05, Y - 0.05, -8.02), (0.05, Y + 0.05, -7.98)), "ember")
    for z in (-15.4, -4.6):
        g.add(ring(2.0, 1.5, z - 0.9, z + 0.9, 0, Y, 24), "matte", bevel=0.1)
        g.add(box((-1.2, 9.6, z - 0.9), (1.2, 12.2, z + 0.9), 0.2, 1), "matte", bevel=0.06)
        g.add(box((1.8, Y - 0.5, z - 0.5), (2.4, Y + 0.5, z + 0.5), 0.1, 1), "blued", flip=True)
    turret = lathe([(1e-4, 0), (1.15, 0), (1.15, 0.9), (1.3, 1.0), (1.3, 2.2), (1.15, 2.4), (1e-4, 2.4)], 20, "y")
    g.add(moved(turret, (0, Y + 1.3, -10)), "matte")
    g.add(moved(turret, (1.3, Y, -10), rz=-math.pi / 2), "matte")
    for i in range(10):
        a = i * math.pi / 5
        g.add(box((1.3 * math.cos(a) - 0.1, Y + 2.4, -10 + 1.3 * math.sin(a) - 0.1), (1.3 * math.cos(a) + 0.1, Y + 3.4, -10 + 1.3 * math.sin(a) + 0.1)), "rubbed")
    # the bipod, folded forwards
    g.add(box((-1.6, 2.6, -41), (1.6, 4.4, -38), 0.3, 1), "matte", bevel=0.08)
    for s in (-1, 1):
        g.add(tube([(s * 1.5, 3.2, -39.6), (s * 1.9, 3.0, -52), (s * 2.1, 2.9, -61)], [0.55, 0.5, 0.38], 10), "matte")
        g.add(moved(lathe([(1e-4, -1), (0.75, -0.8), (0.8, 0.6), (1e-4, 0.9)], 12, "z"), (s * 2.1, 2.9, -61.6)), "rubber")
    # the magazine
    g.add(prism(fillet([(-16.2, 5.2, 0.2), (-7.4, 5.2, 0.2), (-7.0, -2.6, 0.4), (-16.0, -3.4, 0.5)]), -1.3, 1.3), "matte", MAG, bevel=0.2)
    g.add(prism(fillet([(-16.5, -2.9, 0.3), (-6.6, -2.2, 0.3), (-6.6, -3.2, 0.3), (-16.5, -4.0, 0.3)]), -1.5, 1.5), "polymer", MAG, bevel=0.12)
    for i in range(3):
        g.add(moved(box((-0.06, -2.4, -0.25), (0.06, 2.4, 0.25), 0.05, 1), (1.32, 1.0, -14 + i * 2.4)), "rubbed", MAG, flip=True)
    for y, x in ((5.7, 0.25), (4.9, -0.3)):
        case, tip = round_("338", 0.62, 7.6, (x, y, -7.9))
        g.add(case, "brass", MAG)
        g.add(tip, "copper", MAG)
    return g


def flash():
    """The fire at a muzzle, 0 at the barrel's end: a long tongue forwards and shorter ones to the sides."""
    g = Gun("flash", 0.22, [(0, 0, 0)])
    tongue = lambda a, out, ahead, r: tube([(0, 0, 0), (math.cos(a) * out * 0.4, math.sin(a) * out * 0.4, -ahead * 0.45), (math.cos(a) * out, math.sin(a) * out, -ahead)], [r * 0.6, r, 0.05], 6)
    g.add(tongue(0, 0, 17, 2.1), "flame")
    g.add(tongue(0, 0, 9, 3.0), "core")
    for i, (out, ahead, r) in enumerate(((8, 6, 1.3), (6, 8, 1.1), (8.5, 5, 1.3), (5, 7, 1.0), (7, 7, 1.2))):
        g.add(tongue(i * 2 * math.pi / 5 + 0.3, out, ahead, r), "flame")
        g.add(tongue(i * 2 * math.pi / 5 + 0.3, out * 0.6, ahead * 0.6, r * 1.3), "core")
    return g


def case():
    """An empty case, its middle at 0, the mouth forwards."""
    g = Gun("case", 0.27, [(0, 0, 0)])
    g.add(moved(lathe([(1e-4, 1.3), (0.62, 1.3), (0.62, 1.1), (0.52, 1.0), (0.6, 0.9), (0.56, -1.3), (0.44, -1.3), (0.44, 0.8), (1e-4, 0.8)], 12, "z"), (0, 0, 0)), "brass")
    return g


def build(names=("pistol", "smg", "rifle", "shotgun", "sniper", "flash", "case")):
    done = {}
    if "Guns" not in bpy.data.collections:
        bpy.context.scene.collection.children.link(bpy.data.collections.new("Guns"))
    for i, name in enumerate(names):
        for o in [o for o in bpy.data.collections["Guns"].objects if o.name.startswith("gun_" + name)]:
            bpy.data.objects.remove(o)
        g = globals()[name]()
        done[name] = g.export(os.path.join(ROOT, "src/main/resources/assets/jollymod/meshes", f"gun_{name}.bin"))
        g.show((0, 0, -0.32 * i))
        for bm, _, _ in g.items:
            bm.free()
    return done


if __name__ == "__main__":
    print(build())
