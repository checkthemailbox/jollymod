"""The tools build_cars.py models with: smooth surfaces from distance fields, crisp lines and panels cut into them, small
parts, baked shadows, and the export the game reads (assets/jollymod/meshes/car_NAME.bin, see CarMesh.java).

Space: 1 unit = 1 pixel (16 a block), y up from the ground, the front towards -z, the driver on the -x side.
"""
import math
import os
import struct

import bmesh
import bpy
import numpy as np
from mathutils import Matrix, Vector
from mathutils.bvhtree import BVHTree

LOD = 0  # 0: the car up close, 1: the simple one for far away and for the item
MATS = []  # (r, g, b, a, gloss, glow), by number


def mat(color, gloss=0.0, glow=False, alpha=255):
    """A material: "#rrggbb", how much it mirrors the sky (0 to 1), whether it shines by itself, and glass's alpha."""
    m = (int(color[1:3], 16), int(color[3:5], 16), int(color[5:7], 16), alpha, gloss, glow)
    if m not in MATS:
        MATS.append(m)
    return MATS.index(m)


# ---------------------------------------------------------------- distance fields (negative inside), on numpy arrays

def rmax(a, b, r):
    """Both a and b, the edge between them rounded with radius r."""
    if r <= 0:
        return np.maximum(a, b)
    return np.minimum(np.maximum(a, b), -r) + np.hypot(np.maximum(a + r, 0), np.maximum(b + r, 0))


def smin(a, b, k):
    """Either a or b, melted together over a distance k."""
    h = np.maximum(k - np.abs(a - b), 0) / k
    return np.minimum(a, b) - h * h * k * 0.25


def smax(a, b, k):
    return -smin(-a, -b, k)


def rbox(x, y, z, c, h, r):
    """A box around c with half sizes h, its edges rounded."""
    qx, qy, qz = np.abs(x - c[0]) - h[0] + r, np.abs(y - c[1]) - h[1] + r, np.abs(z - c[2]) - h[2] + r
    out = np.sqrt(np.maximum(qx, 0) ** 2 + np.maximum(qy, 0) ** 2 + np.maximum(qz, 0) ** 2)
    return out + np.minimum(np.maximum(qx, np.maximum(qy, qz)), 0) - r


def ellipsoid(x, y, z, c, h):
    k = np.sqrt(((x - c[0]) / h[0]) ** 2 + ((y - c[1]) / h[1]) ** 2 + ((z - c[2]) / h[2]) ** 2)
    return (k - 1) * min(h)


def fillet(points, steps=6):
    """A closed outline [(a, b, radius)] with its corners rounded."""
    out, n = [], len(points)
    for i, p in enumerate(points):
        a, b, c = (np.array(points[(i + k) % n][:2], float) for k in (-1, 0, 1))
        r = p[2] if len(p) > 2 else 0
        u, v = a - b, c - b
        lu, lv = np.linalg.norm(u), np.linalg.norm(v)
        u, v = u / lu, v / lv
        half = math.acos(max(-1, min(1, float(u @ v)))) / 2
        t = min(r / max(math.tan(half), 1e-6), 0.48 * lu, 0.48 * lv)
        if t < 0.02 or half > 1.569:
            out.append(tuple(b))
            continue
        for s in np.linspace(0, 1, steps):
            out.append(tuple((b + u * t) * (1 - s) ** 2 + b * 2 * s * (1 - s) + (b + v * t) * s * s))
    return out


def outline(poly):
    """The signed distance to a closed outline, as a function of two arrays."""
    P = np.array(poly, float)
    Q = np.roll(P, -1, 0)

    def f(a, b):
        a, b = np.broadcast_arrays(np.asarray(a, float), np.asarray(b, float))
        best, inside = np.full(a.shape, 1e9), np.zeros(a.shape, bool)
        for (px, py), (qx, qy) in zip(P, Q):
            ex, ey = qx - px, qy - py
            wx, wy = a - px, b - py
            t = np.clip((wx * ex + wy * ey) / max(ex * ex + ey * ey, 1e-12), 0, 1)
            np.minimum(best, (wx - ex * t) ** 2 + (wy - ey * t) ** 2, out=best)
            if py != qy:
                inside ^= ((py > b) != (qy > b)) & (a < (qx - px) * (b - py) / (qy - py) + px)
        return np.where(inside, -1, 1) * np.sqrt(best)
    return f


def line(points):
    """A smooth curve through [(t, value)]."""
    t, v = np.array([p[0] for p in points], float), np.array([p[1] for p in points], float)
    if len(points) < 3:
        return lambda x: np.interp(x, t, v)
    d = np.diff(v) / np.diff(t)
    m = np.concatenate([[d[0]], np.where(d[1:] * d[:-1] > 0, 2 * d[1:] * d[:-1] / np.where(d[1:] + d[:-1] == 0, 1, d[1:] + d[:-1]), 0), [d[-1]]])

    def f(x):
        x = np.clip(x, t[0], t[-1])
        i = np.clip(np.searchsorted(t, x) - 1, 0, len(t) - 2)
        h = t[i + 1] - t[i]
        s = (x - t[i]) / h
        return (v[i] * (1 + 2 * s) * (1 - s) ** 2 + h * m[i] * s * (1 - s) ** 2 + v[i + 1] * s * s * (3 - 2 * s) + h * m[i + 1] * s * s * (s - 1))
    return f


def gradient(f, p, e=0.06):
    g = np.empty_like(p)
    for i in range(3):
        d = np.zeros(3)
        d[i] = e
        a, b = p + d, p - d
        g[:, i] = f(a[:, 0], a[:, 1], a[:, 2]) - f(b[:, 0], b[:, 1], b[:, 2])
    return g / (2 * e)


def nets(f, lo, hi, h):
    """The surface f = 0 inside a box, as quads (naive surface nets)."""
    ax = [np.arange(a, b + h, h) for a, b in zip(lo, hi)]
    F = f(ax[0][:, None, None], ax[1][None, :, None], ax[2][None, None, :])
    F = np.broadcast_to(F, tuple(len(a) for a in ax))
    S = F < 0
    shape = tuple(n - 1 for n in F.shape)
    count, total = np.zeros(shape), np.zeros(shape + (3,))
    corner = lambda A, c: A[tuple(slice(c[i], A.shape[i] - 1 + c[i]) for i in range(3))]
    base = np.stack(np.meshgrid(*[np.arange(n) for n in shape], indexing="ij"), -1).astype(float)
    for axis in range(3):
        for o in ((0, 0), (0, 1), (1, 0), (1, 1)):
            c0 = list(o)
            c0.insert(axis, 0)
            c1 = list(c0)
            c1[axis] = 1
            a, b = corner(F, c0), corner(F, c1)
            cross = (a < 0) != (b < 0)
            t = np.where(cross, a / np.where(a == b, 1, a - b), 0)
            for i in range(3):
                total[..., i] += np.where(cross, t if i == axis else c0[i], 0)
            count += cross
    used = count > 0
    ids = np.full(shape, -1)
    ids[used] = np.arange(used.sum())
    verts = (base[used] + total[used] / count[used][:, None]) * h + np.array(lo)
    faces = []
    for axis in range(3):
        u, v = (axis + 1) % 3, (axis + 2) % 3
        sl = lambda d: tuple(slice(d, F.shape[i] - 1 + d) if i == axis else slice(1, F.shape[i] - 1) for i in range(3))
        a, b = S[sl(0)], S[sl(1)]
        at = np.argwhere(a != b)
        at[:, u] += 1
        at[:, v] += 1
        flip = a[a != b]
        q = []
        for du, dv in ((1, 1), (0, 1), (0, 0), (1, 0)):
            c = at.copy()
            c[:, u] -= du
            c[:, v] -= dv
            q.append(ids[c[:, 0], c[:, 1], c[:, 2]])
        q = np.stack(q, 1)
        q[~flip] = q[~flip][:, ::-1]
        faces.append(q[(q >= 0).all(1)])
    return verts, np.concatenate(faces)


def inside(poly, a, b):
    odd = False
    for i in range(len(poly)):
        (px, py), (qx, qy) = poly[i - 1], poly[i]
        if (py > b) != (qy > b) and a < (qx - px) * (b - py) / (qy - py) + px:
            odd = not odd
    return odd


AXES = {"x": (2, 1, 0), "z": (0, 1, 2), "y": (0, 2, 1)}  # looking along x: outlines are (z, y); along z: (x, y); along y: (x, z)


def stroke(points, w, closed=False):
    """The outline of a line of width w through points."""
    P = [np.array(p, float) for p in points]
    n, left, right = len(P), [], []
    for i in range(n):
        a = P[i - 1] if i or closed else None
        b = P[(i + 1) % n] if i < n - 1 or closed else None
        d1 = (P[i] - a) / np.linalg.norm(P[i] - a) if a is not None else None
        d2 = (b - P[i]) / np.linalg.norm(b - P[i]) if b is not None else None
        d1 = d2 if d1 is None else d1
        d2 = d1 if d2 is None else d2
        n1, n2 = np.array([-d1[1], d1[0]]), np.array([-d2[1], d2[0]])
        m = (n1 + n2) / max(1 + float(n1 @ n2), 0.35)
        left.append(tuple(P[i] + m * w / 2))
        right.append(tuple(P[i] - m * w / 2))
    return left, right


class Skin:
    """A smooth surface of a distance field: the half with x >= 0, mirrored when it is added to the car. Lines and panels are
    cut into it sharply; its shading always comes from the field, so cuts never dent it."""

    def __init__(self, f, lo, hi, h, m, keep=1.0, inward=False, sharp=False):
        self.f, self.inward, self.sharp, self.only = f, inward, sharp, None  # only: cut nothing but faces of this material
        if LOD:
            h, keep = h * 2.2, keep * 0.6
        v, q = nets(f, (-1.6 * h, lo[1], lo[2]), hi, h)
        if sharp:  # hard edges: each corner goes where the planes around it meet
            around = np.array([(a, b, c) for a in (-1, 0, 1) for b in (-1, 0, 1) for c in (-1, 0, 1)], float) * h * 0.7
            for _ in range(3):
                A, B = np.eye(3)[None] * 0.02, np.zeros((len(v), 3))
                for o in around:
                    q0 = v + o
                    g = gradient(f, q0)
                    g /= np.maximum(np.linalg.norm(g, axis=1), 1e-6)[:, None]
                    A = A + g[:, :, None] * g[:, None, :]
                    B += g * ((g * o).sum(1) - f(q0[:, 0], q0[:, 1], q0[:, 2]))[:, None]
                v = v + np.clip(np.linalg.solve(A, B[..., None])[..., 0], -h * 0.6, h * 0.6)
        me = bpy.data.meshes.new("skin")
        me.from_pydata(v.tolist(), [], q.tolist())
        if keep < 1:
            ob = bpy.data.objects.new("skin", me)
            bpy.context.scene.collection.objects.link(ob)
            mod = ob.modifiers.new("d", "DECIMATE")
            mod.ratio = keep
            me2 = bpy.data.meshes.new_from_object(ob.evaluated_get(bpy.context.evaluated_depsgraph_get()))
            bpy.data.objects.remove(ob)
            bpy.data.meshes.remove(me)
            me = me2
        self.bm = bm = bmesh.new()
        bm.from_mesh(me)
        bpy.data.meshes.remove(me)
        p = np.array([w.co for w in bm.verts])
        for _ in range(4):  # onto the exact surface
            g = gradient(f, p)
            d = f(p[:, 0], p[:, 1], p[:, 2])
            step = (d / np.maximum((g * g).sum(1), 0.2))[:, None] * g
            p -= np.clip(step, -h, h)
        for w, c in zip(bm.verts, p):
            w.co = c
        geom = bm.verts[:] + bm.edges[:] + bm.faces[:]
        bmesh.ops.bisect_plane(bm, geom=geom, dist=1e-4, plane_co=(0, 0, 0), plane_no=(-1, 0, 0), clear_outer=True)
        self.paint = m
        self.m = bm.faces.layers.int.new("m")
        self.flat = bm.faces.layers.int.new("flat")
        self.g = bm.faces.layers.int.new("g")  # part number + 1, 0: by where it is
        for fc in bm.faces:
            fc[self.m] = m
        bm.normal_update()

    def split(self, co, no, faces=None):
        faces = self.bm.faces[:] if faces is None else faces
        geom = list({e for fc in faces for e in fc.edges}) + list({w for fc in faces for w in fc.verts}) + list(faces)
        bmesh.ops.bisect_plane(self.bm, geom=geom, dist=1e-4, plane_co=co, plane_no=no)

    def cut(self, poly, axis, where):
        """Splits the faces along an outline seen along an axis, and returns those inside it. where(centre, normal) picks faces."""
        ia, ib, ic = AXES[axis]
        bm = self.bm
        lo = [min(p[i] for p in poly) - 0.01 for i in (0, 1)]
        hi = [max(p[i] for p in poly) + 0.01 for i in (0, 1)]

        def near():
            out = []
            for fc in bm.faces:
                if self.only is not None and fc[self.m] != self.only:
                    continue
                A, B = [w.co[ia] for w in fc.verts], [w.co[ib] for w in fc.verts]
                if max(A) >= lo[0] and min(A) <= hi[0] and max(B) >= lo[1] and min(B) <= hi[1] and fc.normal.length > 0 and where(fc.calc_center_median(), fc.normal):
                    out.append(fc)
            return out
        faces = near()
        for i in range(len(poly)):
            p, q = poly[i - 1], poly[i]
            dx, dy = q[0] - p[0], q[1] - p[1]
            L = math.hypot(dx, dy)
            if L < 1e-6:
                continue
            dx, dy = dx / L, dy / L
            hit = []
            for fc in faces:
                S = [(w.co[ia] - p[0]) * -dy + (w.co[ib] - p[1]) * dx for w in fc.verts]
                if max(S) < 1e-4 or min(S) > -1e-4:
                    continue
                T = [(w.co[ia] - p[0]) * dx + (w.co[ib] - p[1]) * dy for w in fc.verts]
                if max(T) > -1e-3 and min(T) < L + 1e-3:
                    hit.append(fc)
            if not hit:
                continue
            co, no = [0, 0, 0], [0, 0, 0]
            co[ia], co[ib], no[ia], no[ib] = p[0], p[1], -dy, dx
            before = set(faces) - set(hit)
            geom = list({e for fc in hit for e in fc.edges}) + list({w for fc in hit for w in fc.verts}) + hit
            r = bmesh.ops.bisect_plane(bm, geom=geom, dist=1e-4, plane_co=co, plane_no=no)
            faces = list(before | {g for g in r["geom"] if isinstance(g, bmesh.types.BMFace)} | {fc for fc in hit if fc.is_valid})
        out = []
        for fc in faces:
            if fc.is_valid:
                c = fc.calc_center_median()
                if inside(poly, c[ia], c[ib]):
                    out.append(fc)
        return out

    def region(self, poly, axis, where, m, depth=0.0, wall=None, group=None):
        """Paints a panel, pressed in by depth (or standing out, when negative)."""
        if LOD:
            depth = 0
        faces = self.cut(poly, axis, where)
        for fc in faces:
            fc[self.m] = m
            if group is not None:
                fc[self.g] = group + 1
        if depth and faces:
            r = bmesh.ops.extrude_face_region(self.bm, geom=faces)
            top = [g for g in r["geom"] if isinstance(g, bmesh.types.BMFace)]
            vs = [g for g in r["geom"] if isinstance(g, bmesh.types.BMVert)]
            p = np.array([w.co for w in vs])
            n = gradient(self.f, p)
            n /= np.maximum(np.linalg.norm(n, axis=1), 1e-6)[:, None]
            for w, c in zip(vs, p - n * depth):
                w.co = c
            bmesh.ops.delete(self.bm, geom=[fc for fc in faces if fc.is_valid], context="FACES_ONLY")
            tops = set(top)
            sides = {fc for w in vs for fc in w.link_faces if fc not in tops}
            for fc in sides:
                if all(w in vs or any(e.other_vert(w) in vs for e in w.link_edges) for w in fc.verts) and len(fc.verts) == 4 and sum(w in vs for w in fc.verts) == 2:
                    fc[self.m] = m if wall is None else wall
                    fc[self.flat] = 1
                    if group is not None:
                        fc[self.g] = group + 1
            faces = top
            self.bm.normal_update()
        return faces

    def seam(self, points, axis, where, m, w=0.22, closed=False):
        """A thin line (a panel gap, a stitch) through points. Left out of the far model."""
        if LOD:
            return
        left, right = stroke(points, w, closed)
        n = len(points)
        for i in range(n if closed else n - 1):
            j = (i + 1) % n
            for fc in self.cut([left[i], left[j], right[j], right[i]], axis, where):
                fc[self.m] = m

    def triangles(self):
        bm = self.bm
        for fc in bm.faces:
            fc.material_index = fc[self.m] * 40 + fc[self.g] * 2 + fc[self.flat]
        # what the cuts split for nothing grows together again
        bmesh.ops.dissolve_limit(bm, angle_limit=math.radians(9 if LOD else 3.2), use_dissolve_boundaries=False, verts=bm.verts[:], edges=bm.edges[:], delimit={"MATERIAL"})
        bmesh.ops.triangulate(bm, faces=bm.faces[:])
        bm.normal_update()
        fs = [fc for fc in bm.faces if fc.calc_area() > 1e-6 and any(abs(w.co.x) > 1e-3 for w in fc.verts)]  # no walls down the middle
        P = np.array([[w.co for w in fc.verts] for fc in fs]).reshape(-1, 3)
        N = gradient(self.f, P)
        N /= np.maximum(np.linalg.norm(N, axis=1), 1e-9)[:, None]
        N = N.reshape(-1, 3, 3)
        P = P.reshape(-1, 3, 3)
        F = np.array([fc.normal for fc in fs])
        flat = np.array([fc[self.flat] or self.sharp for fc in fs], bool)
        turned = np.einsum("ij,ikj->ik", F, N) < 0.2  # at a sharp edge the field cannot say which side it is on
        N = np.where((flat[:, None] | turned)[..., None], F[:, None, :], N)
        if self.inward:
            P, N = P[:, ::-1], -N[:, ::-1]
        return P, N, np.array([fc[self.m] for fc in fs]), np.array([fc[self.g] - 1 for fc in fs])


# ---------------------------------------------------------------- small parts: (vertices, faces)

def box(lo, hi, r=0.0, seg=2):
    """A box, its edges bevelled by r."""
    bm = bmesh.new()
    bmesh.ops.create_cube(bm, size=1)
    for w in bm.verts:
        w.co = [(a + b) / 2 + c * (b - a) for a, b, c in zip(lo, hi, w.co)]
    r = min(r, 0.49 * min(b - a for a, b in zip(lo, hi)))
    if r > (9 if LOD else 0.03):
        bmesh.ops.bevel(bm, geom=bm.edges[:], offset=r, segments=1 if LOD else seg, profile=0.5, affect="EDGES")
    bm.verts.index_update()
    out = [tuple(w.co) for w in bm.verts], [tuple(w.index for w in fc.verts) for fc in bm.faces]
    bm.free()
    return out


def tube(points, r, n=8, closed=False):
    """A pipe through points; r may be a list."""
    n = max(4, n // 2) if LOD else n
    P = [Vector(p) for p in points]
    R = r if isinstance(r, (list, tuple)) else [r] * len(P)
    v, f, k = [], [], len(P)
    up = None
    for i in range(k):
        a, b = P[i - 1] if i or closed else P[i], P[(i + 1) % k] if i < k - 1 or closed else P[i]
        d = (b - a).normalized()
        if up is None:
            up = Vector((0, 1, 0)) if abs(d.y) < 0.9 else Vector((1, 0, 0))
        s = d.cross(up).normalized()
        up = s.cross(d)
        for j in range(n):
            t = 2 * math.pi * j / n
            v.append(tuple(P[i] + (s * math.cos(t) + up * math.sin(t)) * R[i]))
    for i in range(k if closed else k - 1):
        for j in range(n):
            a, b = i * n, ((i + 1) % k) * n
            f.append((a + j, b + j, b + (j + 1) % n, a + (j + 1) % n))
    if not closed:
        f += [tuple(range(n)), tuple(reversed(range((k - 1) * n, k * n)))]
    return fix(v, f)


def lathe(profile, n=24, axis="x"):
    """A closed profile [(radius, along)] spun about an axis."""
    n = max(8, n // 2) if LOD else n
    v, f, k = [], [], len(profile)
    for i in range(n):
        t = 2 * math.pi * i / n
        c, s = math.cos(t), math.sin(t)
        for r, a in profile:
            v.append({"x": (a, r * c, r * s), "y": (r * s, a, r * c), "z": (r * c, r * s, a)}[axis])
    for i in range(n):
        for j in range(k):
            a, b = i * k, ((i + 1) % n) * k
            f.append((a + j, a + (j + 1) % k, b + (j + 1) % k, b + j))
    return fix(v, f)


def disc(r, depth, n=20, axis="z"):
    return lathe([(0.0001, -depth / 2), (r, -depth / 2), (r, depth / 2), (0.0001, depth / 2)], n, axis)


def prism(poly, lo, hi, axis="x"):
    """An outline pushed out along an axis from lo to hi."""
    ia, ib, ic = AXES[axis]
    v = []
    for c in (lo, hi):
        for a, b in poly:
            p = [0, 0, 0]
            p[ia], p[ib], p[ic] = a, b, c
            v.append(tuple(p))
    n = len(poly)
    return fix(v, [tuple(range(n)), tuple(range(n, 2 * n))] + [(i, (i + 1) % n, n + (i + 1) % n, n + i) for i in range(n)])


def fix(v, f):
    """Turns every face of a closed shape outwards."""
    bm = bmesh.new()
    vs = [bm.verts.new(p) for p in v]
    for fc in f:
        try:
            bm.faces.new([vs[i] for i in fc])
        except ValueError:
            pass
    bmesh.ops.remove_doubles(bm, verts=bm.verts[:], dist=5e-4)
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces[:])
    bm.verts.index_update()
    out = [tuple(w.co) for w in bm.verts], [tuple(w.index for w in fc.verts) for fc in bm.faces]
    bm.free()
    return out


def moved(shape, at=(0, 0, 0), rx=0, ry=0, rz=0, scale=1):
    m = Matrix.Translation(at) @ Matrix.Rotation(ry, 4, "Y") @ Matrix.Rotation(rx, 4, "X") @ Matrix.Rotation(rz, 4, "Z") @ Matrix.Scale(scale, 4)
    return [tuple(m @ Vector(p)) for p in shape[0]], shape[1]


def smooth(v, f, angle=38):
    """Triangles with shading that is smooth except over edges sharper than angle."""
    bm = bmesh.new()
    vs = [bm.verts.new(p) for p in v]
    for fc in f:
        try:
            bm.faces.new([vs[i] for i in fc])
        except ValueError:
            pass
    bm.normal_update()
    limit = math.cos(math.radians(angle))
    P, N = [], []
    for fc in bm.faces:
        if fc.calc_area() < 1e-7:
            continue
        ns = []
        for w in fc.verts:
            s = Vector()
            for o in w.link_faces:
                if o.normal.dot(fc.normal) > limit:
                    s += o.normal * o.calc_area()
            ns.append(tuple(s.normalized()) if s.length > 0 else tuple(fc.normal))
        cs = [tuple(w.co) for w in fc.verts]
        for i in range(1, len(cs) - 1):
            P.append((cs[0], cs[i], cs[i + 1]))
            N.append((ns[0], ns[i], ns[i + 1]))
    bm.free()
    return np.array(P, float).reshape(-1, 3, 3), np.array(N, float).reshape(-1, 3, 3)


GLYPHS = {
    "0": ("111", "101", "101", "101", "111"), "1": ("010", "110", "010", "010", "111"), "2": ("111", "001", "111", "100", "111"),
    "3": ("111", "001", "111", "001", "111"), "4": ("101", "101", "111", "001", "001"), "5": ("111", "100", "111", "001", "111"),
    "6": ("111", "100", "111", "101", "111"), "7": ("111", "001", "010", "010", "010"), "8": ("111", "101", "111", "101", "111"),
    "9": ("111", "101", "111", "001", "111"), ":": ("0", "1", "0", "1", "0"), "P": ("111", "101", "111", "100", "100"),
    "D": ("110", "101", "101", "101", "110"), "R": ("111", "101", "110", "101", "101"), "%": ("101", "001", "010", "100", "101"),
}


class Panel:
    """A flat screen: draws shining shapes on it, in its own (u, v) from its middle, u to the driver's right."""

    def __init__(self, car, at, tilt, turn=0.0, group=None):
        self.car, self.group, self.n = car, group, 0
        self.m = Matrix.Translation(at) @ Matrix.Rotation(turn, 4, "Y") @ Matrix.Rotation(-tilt, 4, "X")

    def poly(self, pts, color, glow=True, gloss=0.0):
        self.n += 1
        z = 0.012 * self.n + 0.02
        area = sum(pts[i - 1][0] * pts[i][1] - pts[i][0] * pts[i - 1][1] for i in range(len(pts)))
        pts = pts if area > 0 else pts[::-1]
        self.car.add(([tuple(self.m @ Vector((u, v, z))) for u, v in pts], [tuple(range(len(pts)))]), mat(color, gloss, glow), self.group, tuck=False)

    def rect(self, u0, v0, u1, v1, color, **k):
        self.poly([(u0, v0), (u1, v0), (u1, v1), (u0, v1)], color, **k)

    def path(self, pts, w, color):
        left, right = stroke(pts, w)
        for i in range(len(pts) - 1):
            self.poly([left[i], left[i + 1], right[i + 1], right[i]], color)
            self.n -= 1
        self.n += 1

    def arc(self, u, v, r, a0, a1, w, color, n=14):
        self.path([(u + r * math.cos(math.radians(a0 + (a1 - a0) * i / n)), v + r * math.sin(math.radians(a0 + (a1 - a0) * i / n))) for i in range(n + 1)], w, color)

    def dot(self, u, v, r, color, n=10):
        self.poly([(u + r * math.cos(2 * math.pi * i / n), v + r * math.sin(2 * math.pi * i / n)) for i in range(n)], color)

    def text(self, u, v, s, words, color):
        """Pixel letters, s a pixel, their top left at (u, v)."""
        for ch in words:
            g = GLYPHS.get(ch)
            if g is None:
                u += 2 * s
                continue
            for j, row in enumerate(g):
                for i, on in enumerate(row):
                    if on == "1":
                        self.rect(u + i * s, v - (j + 1) * s, u + (i + 1) * s, v - j * s, color)
                        self.n -= 1
            u += (len(g[0]) + 1) * s
        self.n += 1


# ---------------------------------------------------------------- the car

# Parts, in the order of Car.PARTS in the game, then the ones that never come off (CarMesh.java has the same list)
PARTS = ["front", "rear", "mirror_l", "mirror_r", "glass", "trim", "wheel_fl", "wheel_fr", "wheel_bl", "wheel_br",
         "hood", "trunk", "door_l", "door_r",
         "body", "shifter", "steering", "hub_fl", "hub_fr", "bay_front", "bay_back"]  # the bays only show without their lids
ID = {p: i for i, p in enumerate(PARTS)}
ACROSS = np.array([ID[{"_r": p[:-2] + "_l", "fr": p[:-2] + "fl", "br": p[:-2] + "bl"}.get(p[-2:], p)] for p in PARTS])  # each part on the other side


def quads(tris):
    """Pairs triangles that share an edge: the game draws quads, split from corner 0 to corner 2, so a pair costs half as much."""
    edges, out, used = {}, [], set()
    tris = [t for t in tris.tolist() if len(set(t)) == 3]
    for i, t in enumerate(tris):
        for j in range(3):
            edges[t[j], t[(j + 1) % 3]] = i
    for i, t in enumerate(tris):
        if i in used:
            continue
        used.add(i)
        for j in range(3):
            a, b, c = t[j], t[(j + 1) % 3], t[(j + 2) % 3]
            o = edges.get((b, a))
            if o is not None and o not in used:
                used.add(o)
                out.append([b, c, a, next(w for w in tris[o] if w not in (a, b))])
                break
        else:
            out.append(t + [t[2]])
    return out


class Car:
    def __init__(self, name, nose, tail):
        self.name, self.nose, self.tail = name, nose, tail  # the nose and tail break off in front of and behind these
        self.P, self.N, self.M, self.G = [], [], [], []
        self.pivot = {p: (0, 0, 0) for p in PARTS}
        self.shell = None

    def _put(self, P, N, M, G):
        self.P.append(P)
        self.N.append(N)
        self.M.append(M)
        self.G.append(G)

    def add(self, shape, m, group=None, mirror=False, angle=38, tuck=True):
        """A small part. group None: the body, or the nose or tail if it is there. mirror: another one on the other side."""
        v, f = shape
        if LOD and max(max(p[i] for p in v) - min(p[i] for p in v) for i in range(3)) < 1.3:
            return
        if tuck and self.shell and group is None:  # nothing inside pokes out through the body
            v = self.tucked(v)
        P, N = smooth(v, f, angle)
        if not len(P):
            return
        self.put(P, N, np.full(len(P), m), np.full(len(P), -1 if group is None else ID[group]), mirror)

    def put(self, P, N, M, G, mirror):
        z = P[:, :, 2].mean(1)
        by = np.where(z < self.nose, ID["front"], np.where(z > self.tail, ID["rear"], ID["body"]))
        G = np.where(G < 0, by, G)
        self._put(P, N, M, G)
        if mirror:
            flip = np.array([-1, 1, 1])
            H = ACROSS[G]
            self._put(P[:, ::-1] * flip, N[:, ::-1] * flip, M, H)

    def skin(self, s, at=(0, 0, 0), group=None, mirror=False, turn=0.0, tilt=0.0):
        """A Skin with both its halves, moved to at. mirror: and another one across the car."""
        P, N, M, G = s if isinstance(s, tuple) else s.triangles()
        if group is not None:
            G = np.where(G < 0, ID[group], G)
        flip = np.array([-1, 1, 1])
        P, N = np.concatenate([P, P[:, ::-1] * flip]), np.concatenate([N, N[:, ::-1] * flip])
        r = np.array((Matrix.Rotation(turn, 3, "Y") @ Matrix.Rotation(-tilt, 3, "X")).transposed())
        self.put(P @ r + np.array(at), N @ r, np.concatenate([M, M]), np.concatenate([G, np.where(G < 0, G, ACROSS[G])]), mirror)

    def tucked(self, v, d=0.9):
        p = np.array(v, float)
        f = self.shell.f
        for _ in range(5):
            e = f(p[:, 0], p[:, 1], p[:, 2]) + d
            out = e > 0
            if not out.any():
                break
            g = gradient(f, p[out])
            p[out] -= (e[out] / np.maximum((g * g).sum(1), 0.3))[:, None] * g
        return p.tolist()

    def export(self, path):
        P, N, M, G = (np.concatenate(a) for a in (self.P, self.N, self.M, self.G))
        table = np.array(MATS, float)
        glass = table[M, 3] < 255
        # shadows: how much of the sky each corner sees, in what is not glass
        solid = ~glass
        rolls = (G >= ID["wheel_fl"]) & (G <= ID["wheel_br"])
        lids, bay = (G == ID["hood"]) | (G == ID["trunk"]), G >= ID["bay_front"]
        light = np.where(rolls, 1, np.where(bay, 2, 0))  # what shades what: wheels only themselves, a bay is lit as if its lid were off
        q = np.round(np.concatenate([P, N * 40], 2).reshape(-1, 6) * 20).astype(np.int64)
        u, first, back = np.unique(np.concatenate([q, np.repeat(light, 3)[:, None]], 1), axis=0, return_index=True, return_inverse=True)
        p, n = P.reshape(-1, 3)[first], N.reshape(-1, 3)[first]
        tree = lambda keep: BVHTree.FromPolygons(P[keep].reshape(-1, 3).tolist(), np.arange(keep.sum() * 3).reshape(-1, 3).tolist())
        trees = [tree(solid), tree(solid & rolls), tree(solid & ~lids)]
        rng = np.random.default_rng(1)
        rays = rng.normal(size=(20, 3))
        rays /= np.linalg.norm(rays, axis=1)[:, None]
        ao = np.ones(len(u))
        for i in range(len(u)):
            nn = n[i]
            t = trees[u[i, 6]]
            o = Vector(p[i] + nn * 0.12)
            seen = 0.0
            for r in rays:
                d = r + nn * 1.02
                hit = t.ray_cast(o, Vector(d).normalized(), 9.0)
                seen += 1 if hit[0] is None else min(1, hit[3] / 9.0) ** 0.7
            ao[i] = seen / len(rays)
        ao = (0.4 + 0.6 * ao)[back.reshape(-1)].reshape(-1, 3)
        ao[glass | (table[M, 5] > 0)] = 1
        if self.shell.sharp:  # flat steel: a shadow would smear over its few big triangles
            ao[M == self.shell.paint] = 1
        rgb = np.clip(table[M, None, :3] * ao[..., None], 0, 255)
        out = np.concatenate([np.round(P * 512), np.round(N * 127), np.round(rgb), np.repeat(table[M, None, 3:4], 3, 1),
                              np.round(np.repeat(table[M, None, 4:5], 3, 1) * 255 * np.clip(ao[..., None] * 1.6 - 0.6, 0, 1)), np.repeat(table[M, None, 5:6], 3, 1)], 2).reshape(-1, 12).astype(np.int64)
        key = np.concatenate([out, np.repeat(G, 3)[:, None]], 1)
        verts, back = np.unique(key, axis=0, return_inverse=True)
        idx = back.reshape(-1, 3)
        rec = np.zeros(len(verts), dtype=[("p", "<i2", 3), ("n", "i1", 3), ("c", "u1", 4), ("gloss", "u1"), ("glow", "u1"), ("part", "u1")])
        rec["p"], rec["n"], rec["c"], rec["gloss"], rec["glow"], rec["part"] = verts[:, :3], verts[:, 3:6], verts[:, 6:10], verts[:, 10], verts[:, 11], verts[:, 12]
        with open(path, "wb") as fh:
            first, last = quads(idx[solid]), quads(idx[glass])  # the glass last
            fh.write(b"JCAR" + struct.pack("<3i", len(PARTS), len(verts), len(first) + len(last)))
            for name in PARTS:
                fh.write(struct.pack("<3f", *self.pivot[name]))
            fh.write(rec.tobytes())
            fh.write(struct.pack("<i", len(first)))
            fh.write(np.array(first + last, "<i4").tobytes())
        return {"quads": len(first) + len(last), "triangles": len(idx), "corners": len(verts), "groups": sorted({PARTS[g] for g in set(G.tolist())})}
