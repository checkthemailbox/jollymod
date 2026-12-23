"""Models the eight cars, smooth outside with a whole cabin inside, and exports them for the game (CarMesh.java):

    blender --background --factory-startup --python blender/build_cars.py -- [names...] [--render DIR] [--save]

--save also keeps them all, lined up, in blender/jolly_cars.blend. --render draws each one from outside and from the
driver's seat.

Every car is a real one at real size (1 block = 1 metre, 16 pixels). Its body is the meeting of three outlines, as a car
designer's three views: "lower" (nose, hood, belt line, tail) and "green" (the glass house) from the side, and how wide
it is at each height and length. Windows, lights, grilles and panel gaps are cut into that surface. The cabin's lining is
the same surface a little further in, so doors, pillars and roof always fit the outside.

The seats' hip points, the wheels and the parts that break off are the game's (Car.Kind, Car.PARTS). A sitting player's
eyes are 16.3 pixels above the hips and the top of the head 3 more. The model's x is mirrored in the game's seats.
"""
import math
import os
import sys

import bpy
import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import car_kit as k  # noqa: E402
from car_kit import Panel, Skin, box, disc, ellipsoid, fillet, lathe, line, mat, moved, outline, prism, rbox, rmax, smax, smin, tube  # noqa: E402

HERE = os.path.dirname(os.path.abspath(__file__))
MESHES = os.path.join(HERE, "..", "src", "main", "resources", "assets", "jollymod", "meshes")
TILT = math.radians(22)  # how far the steering wheel leans back (CarMesh.java turns it about the same axis)

BLACK, GAP = mat("#131417", 0.35), mat("#08080a")
RUBBER, DARK = mat("#17171a"), mat("#0c0c0f")
CHROME, STEEL = mat("#d3d7de", 0.95), mat("#8d929b", 0.6)
CARBON, CARBON2 = mat("#1b1c20", 0.6), mat("#2c2e34", 0.6)
LENS = mat("#0d0f14", 0.7)
LED, WARM, RED = mat("#f4f9ff", 0, True), mat("#ffe9b0", 0, True), mat("#ff1f1a", 0, True)
DIMRED, AMBER = mat("#7d0d10", 0.7), mat("#ff9a1f", 0, True)
PLATE = mat("#ececea")
CLEAR, PRIVACY = mat("#101820", 1.0, alpha=62), mat("#07090c", 1.0, alpha=150)

front = lambda c, n: n.z < -0.2 and c.z < -20
back = lambda c, n: n.z > 0.2 and c.z > 20
side = lambda c, n: n.x > 0.3
top = lambda c, n: n.y > 0.2


def body_field(s):
    """The outside of the car as a distance field."""
    low, green = outline(fillet(s["lower"])), outline(fillet(s["green"]))
    hw, sec, plan = s["hw"], line(s["sec"]), line(s.get("plan", [(-1, 0), (1, 0)]))
    gw, gplan = line(s["gw"]), line(s.get("gplan", [(-1, 0), (1, 0)]))
    zf, zb = min(p[0] for p in s["lower"]), max(p[0] for p in s["lower"])
    ga, gb = min(p[0] for p in s["green"]), max(p[0] for p in s["green"])
    bow_f, bow_b = s.get("bow", (4.5, 3))
    gbow_f, gbow_b = s.get("gbow", (3.0, 2.0))
    crown, gcrown, bubble = s.get("crown", 0.9), s.get("gcrown", 1.0), s.get("bubble", 0)
    fade = lambda t: np.clip(t, 0, 1) ** 2 * (3 - 2 * np.clip(t, 0, 1))

    def f(x, y, z):
        a = np.abs(x)
        u2 = np.minimum(a / hw, 1.15) ** 2
        zz = z - bow_f * u2 * fade(1 - (z - zf) / 26) + bow_b * u2 * fade(1 - (zb - z) / 26)
        d = rmax(low(zz, y + crown * u2), a - hw - sec(y) - plan(z), s.get("edge", 1.6))
        zg = z - gbow_f * u2 * fade(1 - (z - ga) / 22) + gbow_b * u2 * fade(1 - (gb - z) / 22)
        if "wedge" in s:  # Cybertruck: the sides lean in from the shoulder line
            z0, y0, z1, y1, lean = s["wedge"]
            w = hw - 0.3 - lean * np.maximum(y - (y0 + (y1 - y0) * (z - z0) / (z1 - z0)), 0)
        else:
            w = gw(y) + gplan(z)
        g = rmax(green(zg, y + gcrown * u2 + bubble * np.exp(-(a / 2.6) ** 2)), (a - w) * 0.94, s.get("gedge", 2.4))
        d = smin(d, g, s.get("blend", 0.8))
        for axle, (out, more, soft) in ((s["axle_f"], s["flare_f"]), (s["axle_b"], s["flare_b"])):
            if out is None:
                continue
            c = np.hypot(z - axle, y - s["r"]) - (s["r"] + more)
            c = rmax(c, a - hw - out, 1.1)
            c = rmax(np.maximum(c, s["r"] * 0.55 - y), s.get("flare_in", 5) - a, 1.5)
            d = smin(d, c, soft)
        return d
    return f


def at_x(f, z, y, d=0.0, hi=20.0):
    """How far out the surface f = -d is at (z, y)."""
    xs = np.linspace(0, hi, 161)
    v = f(xs, np.full(161, float(y)), np.full(161, float(z))) + d
    inn = np.nonzero(v < 0)[0]
    return float(xs[inn[-1]]) if len(inn) else 0.0


def at_y(f, z, x=0.0, d=0.0):
    ys = np.linspace(2, 30, 281)
    v = f(np.full(281, float(x)), ys, np.full(281, float(z))) + d
    inn = np.nonzero(v < 0)[0]
    return float(ys[inn[-1]]) if len(inn) else 0.0


class Build:
    """One car being put together."""

    def __init__(self, name, s):
        self.s, self.name = s, name
        self.c = c = k.Car(name, s["nose"], s["tail"])
        self.f = body_field(s)
        zf, zb = min(p[0] for p in s["lower"]), max(p[0] for p in s["lower"])
        self.zf, self.zb = zf, zb
        self.paint = mat(s["paint"], s.get("gloss", 0.75))
        self.c0 = s["screen"][0]
        self.belt = at_y(lambda x, y, z: outline(fillet(s["lower"]))(z, y), self.c0)
        self.shell = c.shell = Skin(self.f, (0, 0, zf - 2), (s["hw"] + 3, 31, zb + 2), 0.9, self.paint, keep=0.5, sharp="wedge" in s)
        self.holes, self.door = [], None
        self.trims()
        self.windows()

    # ------------------------------------------------ outside

    def trims(self):
        """The dark belly and sills."""
        s, sh = self.s, self.shell
        low, m = s.get("sill", (2.6, BLACK))
        sh.split((0, low, 0), (0, 1, 0))
        for fc in sh.bm.faces:
            c = fc.calc_center_median()
            if fc.normal.y < -0.6 and c.y < 7:
                fc[sh.m] = DARK
            elif c.y < low:
                fc[sh.m] = m
        if "tone" in s:
            y, colour = s["tone"]
            sh.split((0, y, 0), (0, 1, 0))
            for fc in sh.bm.faces:
                if fc.calc_center_median().y > y and fc[sh.m] == self.paint:
                    fc[sh.m] = mat(colour, 0.85)

    def windows(self):
        s, sh = self.s, self.shell
        glass_where = lambda c, n: n.x > 0.25 and c.x > 5
        for poly in s["windows"]:
            poly = fillet(poly, 4)
            sh.seam(poly, "x", glass_where, s.get("trim", BLACK), s.get("trim_w", 0.7), closed=True)
            sh.region(poly, "x", glass_where, PRIVACY if min(p[0] for p in poly) > s.get("privacy", 99) else CLEAR, group=k.ID["glass"])
            self.holes.append((poly, "x", glass_where))
        gw, crown = line(s["gw"]), s.get("gcrown", 1.0)
        for key, sign in (("screen", -1), ("rear", 1)):
            if key not in s:
                continue
            z0, y0, z1, y1 = s[key][:4]
            pillar = s[key][4] if len(s[key]) > 4 else 1.9
            wide = lambda y: (gw(y) if "wedge" not in s else s["wide"](y)) - pillar
            hw = s["hw"]
            pts = [(0, y0 - 0.0)] + [(wide(y0) * t, y0 - 0.7 * crown * (wide(y0) * t / hw) ** 2) for t in (0.35, 0.7, 1)]
            pts += [(wide(y0 + (y1 - y0) * t), y0 + (y1 - y0) * t - 0.6 * crown * (wide(y1) / hw) ** 2 * t) for t in (0.33, 0.66)]
            pts += [(wide(y1) * t, y1 - crown * (wide(y1) * t / hw) ** 2) for t in (1, 0.7, 0.35)] + [(0, y1)]
            sweep = s.get("gbow", (3.0, 2.0))[sign > 0]

            def where(c, n, z0=z0, y0=y0, z1=z1, y1=y1, sign=sign, sweep=sweep):  # on the glass itself, not a fender in front of it
                z = z0 + (z1 - z0) * (c.y - y0) / (y1 - y0) - sign * sweep * (c.x / hw) ** 2
                return n.z * sign > 0.02 and n.y > -0.3 and abs(c.z - z) < 3.5
            sh.seam(pts, "z", where, BLACK, 1.1)
            sh.region(pts, "z", where, CLEAR if sign < 0 or not s.get("privacy") else PRIVACY, group=k.ID["glass"])
            if sign < 0:  # the thin front pillars get a trim of their own
                rail = []
                for t in np.linspace(-0.04, 1.0, 7):
                    y = y0 + (y1 - y0) * t - 0.6 * crown * (wide(y1) / hw) ** 2 * max(t, 0)
                    z = z0 + (z1 - z0) * t + s.get("gbow", (3.0, 0))[0] * (wide(y) / hw) ** 2 * (1 - 0.35 * t)
                    rail.append((wide(y) + 0.75, y - 0.2, z + 0.5))
                self.rail = rail
            else:
                self.holes.append((pts, "z", where))
        for poly in s.get("roof_glass", []):
            sh.seam(poly, "y", top, BLACK, 0.6, closed=True)
            sh.region(poly, "y", top, PRIVACY, group=k.ID["glass"])
            self.holes.append((poly, "y", top))

    def grille(self, poly, axis, where, m, bars=None, depth=0.7, cross=None, w=0.25):
        """An opening with bars across it: bars and cross are how far apart the rows and the columns are."""
        self.shell.region(poly, axis, where, DARK, depth)
        if k.LOD:
            return
        self.shell.only = DARK
        a0, a1 = min(p[0] for p in poly), max(p[0] for p in poly)
        b0, b1 = min(p[1] for p in poly), max(p[1] for p in poly)
        if bars:
            n = max(1, int((b1 - b0) / bars))
            for i in range(1, n):
                y = b0 + (b1 - b0) * i / n
                self.shell.seam([(a0 - 0.1, y), (a1 + 0.1, y)], axis, where, m, w)
        if cross:
            n = max(1, int((a1 - a0) / cross))
            for i in range(1, n):
                x = a0 + (a1 - a0) * i / n
                self.shell.seam([(x, b0 - 0.1), (x, b1 + 0.1)], axis, where, m, w)
        self.shell.only = None

    def reach(self, points):
        """Points moved out to just under the body."""
        p, f = np.array(points), self.f
        for _ in range(3):
            g = k.gradient(f, p)
            p -= ((f(p[:, 0], p[:, 1], p[:, 2]) + 0.08) / np.maximum((g * g).sum(1), 0.3))[:, None] * g
        return p

    def tail_at(self, x, y):
        """z of the tail at (x, y)."""
        zs = np.linspace(20, 48, 281)
        inn = np.nonzero(self.f(np.full(281, float(x)), np.full(281, float(y)), zs) < 0)[0]
        return float(zs[inn[-1]]) if len(inn) else self.zb

    def on(self, z, y, d=0.0):
        """x of the outside at (z, y)."""
        return at_x(self.f, z, y, d)

    def handle(self, z, y, m=None, flush=True):
        x = self.on(z, y)
        if flush:
            self.shell.region(fillet([(z - 1.6, y - 0.35, 0.3), (z + 1.6, y - 0.35, 0.3), (z + 1.6, y + 0.35, 0.3), (z - 1.6, y + 0.35, 0.3)], 3), "x", side, GAP, 0.25)
        self.c.add(box((x - 0.35, y - 0.22, z - 1.4), (x + (0.05 if flush else 0.35), y + 0.22, z + 1.4), 0.12), self.paint if m is None else m, "door_r" if z < self.s["door"][1] + 1 else "body", mirror=True)

    def tip(self, x, y, r, m=CHROME, out=0.9, squash=1.0, z=None, mirror=True):
        """An exhaust: a hollow pipe out of the tail."""
        z = self.tail_at(x, y) if z is None else z
        v, f = lathe([(r, -3), (r, out), (r * 0.82, out), (r * 0.78, -2.5), (0.001, -2.5), (0.001, -3)], 18, "z")
        self.c.add(([(p[0] * squash + x, p[1] + y, p[2] + z) for p in v], f), m, "rear", mirror=mirror)
        self.c.add(([(p[0] * squash + x, p[1] + y, p[2] + z) for p in disc(r * 0.8, 0.1, 14)[0]], disc(r * 0.8, 0.1, 14)[1]), DARK, "rear", mirror=mirror)

    def arches(self):
        """Cuts the wheel arches and lines them."""
        s, sh = self.s, self.shell
        r, ix = s["r"], s["hw"] - s["ww"] - 1.6
        self.ix = ix
        for i, axle in enumerate((s["axle_f"], s["axle_b"])):
            R = r + 1.05
            shape = s.get("arch")
            if shape:  # Cybertruck: straight-edged arches
                poly = [(axle + a, b) for a, b in shape]
            else:
                poly = [(axle + R * math.cos(t), r + R * math.sin(t)) for t in np.linspace(-1.2, math.pi + 1.2, 29)]
            near = [fc for fc in sh.bm.faces if abs(fc.calc_center_median().z - axle) < R + 3 and fc.calc_center_median().y < 2 * r]
            sh.split((ix, 0, 0), (1, 0, 0), near)
            faces = sh.cut(poly, "x", lambda c, n: c.x > ix and n.x > -0.15)  # not the inner side of a high fender
            k.bmesh.ops.delete(sh.bm, geom=faces, context="FACES")
            # the well: a dark half barrel and its back wall
            pts = [(a + (a - axle) * 0.012, b + (b - r) * 0.012) for a, b in poly]
            v = [tuple(p) for p in self.c.tucked([(ix, b, a) for a, b in pts], 0.3)] + [tuple(p) for p in self.c.tucked([(s["hw"] + 1.2, b, a) for a, b in pts], 0.12)]
            n = len(pts)
            for shape_f, no in (([(j, j + 1, n + j + 1, n + j) for j in range(n - 1)], None), ([tuple(range(n))], (1, 0, 0))):
                P, N = k.smooth(v, shape_f, 60)
                want = np.array(no, float) if no else np.stack([np.zeros(len(P)), r - P[:, :, 1].mean(1), axle - P[:, :, 2].mean(1)], 1)
                turn = np.einsum("ij,ij->i", np.cross(P[:, 1] - P[:, 0], P[:, 2] - P[:, 0]), np.broadcast_to(want, (len(P), 3))) < 0
                P[turn] = P[turn][:, ::-1]
                N[turn] = -N[turn][:, ::-1]
                self.c.put(P, N, np.full(len(P), DARK), np.full(len(P), k.ID["body"]), True)

    def ends(self):
        """The nose and the tail as parts that can come off, and what is behind them."""
        sh, c, s = self.shell, self.c, self.s
        for z, sign, part in ((c.nose, -1, "front"), (c.tail, 1, "rear")):
            sh.split((0, 0, z), (0, 0, 1))
            rim = sorted({tuple(round(q, 3) for q in w.co) for w in sh.bm.verts if abs(w.co.z - z) < 1e-3 and w.link_faces}, key=lambda p: math.atan2(p[0], p[1] - 8))
            v = [(0, 8, z)] + rim
            f = [(0, i, i + 1) if sign > 0 else (0, i + 1, i) for i in range(1, len(rim))]
            P, N = k.smooth(v, f)
            c.put(P + np.array([0, 0, -sign * 0.15]), N, np.full(len(P), DARK), np.full(len(P), k.ID["body"]), True)
            w = s["hw"] - 5
            bar = lambda *a: (c.tucked(box(*a)[0], 0.5), box(*a)[1])
            c.add(bar((-w, 4.0, min(z, z + sign * 1.2)), (w, 5.8, max(z, z + sign * 1.2)), 0.3), STEEL, "body")  # the crash bar
            if part == "front":
                c.add(bar((-w + 2, 3, z - 0.4), (w - 2, 8, z), 0.1), mat("#3b3e45", 0.2), "body")  # the radiator

    def panels(self):
        """The hood, the trunk lid and the front doors as parts that can come off, and what is behind them."""
        sh, c, s = self.shell, self.c, self.s
        for part, bay, hinge in (("hood", "bay_front", 1), ("trunk", "bay_back", 0)):
            z0, z1, rim = s[part][:3]
            wide = line(sorted((z, x) for x, z in rim))
            edge = [(float(wide(z)), float(z)) for z in np.linspace(z0, z1, 7)]
            poly = [(0, z0)] + edge + [(0, z1)]
            low = min(at_y(self.f, z, x) for x, z in poly) - 1.5
            up = lambda p, n: n.y > -0.3 and p.y > low and p.y > at_y(self.f, p.z, p.x) - 1.3  # not the nose, the tail or a fender below the edge
            for q in ((poly[:2], poly[-2:]) if len(s[part]) < 4 else (poly,)):  # most cars have the lines along the sides already
                sh.seam(q, "y", up, GAP, 0.18)
            for fc in sh.cut([(-1, z0)] + edge + [(-1, z1)], "y", up):
                fc[sh.g] = k.ID[part] + 1
            z = s[part][hinge]
            c.pivot[part] = (0, at_y(self.f, z), z)
            self.bay(part, bay, [(x, z0) for x in np.linspace(0, edge[0][0], 4)[:-1]] + edge + [(x, z1) for x in np.linspace(edge[-1][0], 0, 4)[1:]], z0, z1)
        c.pivot["front"], c.pivot["rear"] = (s["hw"] - 2, 8, c.nose), (-s["hw"] + 2, 8, c.tail)
        poly = self.doorway()
        for fc in sh.cut(poly, "x", lambda p, n: p.x > 6 and n.x > (0.35 if p.y > self.belt + 1 else -0.3) and p.x > self.on(p.z, p.y) - 1.2):  # not the windscreen next to it
            fc[sh.g] = k.ID["door_r"] + 1
        z, y = self.door[1]
        c.pivot["door_r"], c.pivot["door_l"] = (self.on(z, y), y, z), (-self.on(z, y), y, z)

    def doorway(self, low=0):
        """The outline of a front door: its gap in the side, then up and over its window. low: nothing below that."""
        w = fillet(self.s["windows"][0], 4)
        zs, (z0, y0) = [p[0] for p in w], min(w)

        def over(z):
            ys = [p[1] + (q[1] - p[1]) * (z - p[0]) / (q[0] - p[0]) for p, q in zip(w, w[1:] + w[:1]) if min(p[0], q[0]) <= z <= max(p[0], q[0]) and p[0] != q[0]]
            return max(ys)
        back = self.door[-1][0]
        chain = [(float(z), over(float(np.clip(z, z0 + 0.01, max(zs) - 0.01))) + 0.9) for z in np.linspace(back, z0, 9)]
        return [(z, max(y, low)) for z, y in self.door] + chain + [(z0 - 0.9, y0 + 0.2)]

    def bay(self, part, group, rim, z0, z1):
        """What is under a lid: an open box down from its edge, narrower between the wheels, with an engine, or a carpet."""
        s, c, r = self.s, self.c, self.s["r"]
        inn = min(self.ix - 0.8, max(x for x, z in rim))
        engine = s["engine"] == part
        rings = [[(x, at_y(self.f, z, x) - d, z) for x, z in rim] for d in (0.1, 0.9)]
        ledge = min(min(p[1] for p in rings[1]), 2 * r + 2.2)
        floor = 4.2 if engine else max(4.2, ledge - 7)
        rings.append([(x, min(y, ledge), z) for x, y, z in rings[1]])
        rings.append([(min(x, inn), ledge, z) for x, z in rim])
        rings.append([(min(x, inn), floor, z) for x, z in rim])
        n = len(rim)
        v = rings[0] + c.tucked([p for q in rings[1:] for p in q], 0.6)
        f = [(a * n + i, a * n + i + 1, a * n + n + i + 1, a * n + n + i) for a in range(4) for i in range(n - 1)] + [tuple(range(4 * n, 5 * n))]
        P, N = k.smooth(v, f, 20)
        middle = np.array([0, ledge + 6, (z0 + z1) / 2])
        turn = np.einsum("ij,ij->i", np.cross(P[:, 1] - P[:, 0], P[:, 2] - P[:, 0]), middle - P.mean(1)) < 0
        P[turn] = P[turn][:, ::-1]
        N[turn] = -N[turn][:, ::-1]
        c.put(P, N, np.full(len(P), mat("#2b2d32", 0.1) if engine else mat("#3a3c42")), np.full(len(P), k.ID[group]), True)
        put = lambda sh, m, mirror=False: c.add(sh, m, group, mirror=mirror)
        roof = min(p[1] for p in rings[1]) - 0.5
        mid, half = (z0 + z1) / 2, (z1 - z0) / 2 - 1
        if engine:
            h, w = roof - 1.6, min(3.0, inn - 3)
            L = min(half - 0.8, 7.5)
            put(box((-w, floor, mid - L), (w, h - 1.2, mid + L), 0.5), STEEL)  # the block
            cover = mat(s["paint"] if s["paint"] not in ("#111215", "#15161b", "#eff1f3", "#f3f3f0") else "#c4121b", 0.6)
            put(moved(box((-1.3, -0.7, -L + 0.4), (1.3, 0.8, L - 0.4), 0.4), (w - 0.6, h - 0.9, mid), rz=-0.35), cover, True)
            put(box((-1.1, h - 1.2, mid - L + 0.8), (1.1, h + 0.5, mid + L - 0.8), 0.4), mat("#1b1c20", 0.5))  # the intake
            for i in range(4):
                z = mid - L + 1.6 + i * (2 * L - 3.2) / 3
                put(tube([(0.9, h, z), (w * 0.6, h + 0.5, z), (w + 0.3, h - 0.4, z)], 0.36, 7), CHROME, True)
                put(tube([(w - 0.3, h - 2.0, z), (w + 1.0, h - 2.8, z), (w + 1.3, h - 4.5, z + 0.4)], 0.34, 6), mat("#8a6a4c", 0.5), True)
            put(tube([(-inn + 0.2, roof - 0.3, mid + L * 0.6), (inn - 0.2, roof - 0.3, mid + L * 0.6)], 0.32, 8), mat("#c9ccd2", 0.8))  # the strut brace
            x = inn - 1.6
            put(box((x - 1.3, h - 3.4, mid - half + 0.6), (x + 1.3, h - 0.8, mid - half + 3.6), 0.2), mat("#17181b", 0.3))  # the battery
            put(box((x - 0.9, h - 0.9, mid - half + 1.0), (x - 0.4, h - 0.5, mid - half + 1.5), 0.05), mat("#d22a22"))
            put(box((-x - 1.0, h - 3.2, mid - half + 0.8), (-x + 1.0, h - 1.2, mid - half + 2.8), 0.4), mat("#e9e4cf", 0.3))  # coolant
            put(box((-x - 0.45, h - 1.25, mid - half + 1.35), (-x + 0.45, h - 0.85, mid - half + 2.25), 0.15), mat("#2468c8", 0.3))
        else:
            put(box((-inn + 0.5, floor, z0 + 0.6), (inn - 0.5, floor + 0.35, z1 - 0.6), 0.15), mat("#1c1d21"))

    def jamb(self):
        """The painted frame around a doorway, between the outside and the cabin's lining, and the edge of the door in it."""
        a, b = self.doorway(), self.doorway(self.s["floor"] + 1.2)
        n = len(a)
        gw, gplan = line(self.s["gw"]), line(self.s.get("gplan", [(-1, 0), (1, 0)]))
        glass = lambda z, y: y > self.belt + 0.5 and "wedge" not in self.s  # up there the surface at (z, y) may be the windscreen instead of the side
        out = [(gw(y) + gplan(z) if glass(z, y) else self.on(z, y), y, z) for z, y in a]
        inn = [(x - 1 if glass(z, y) or self.wall_x(z, y) < 6 else min(self.wall_x(z, y), x), y, z) for (x, _, _), (z, y) in zip(out, b)]
        out, inn = self.c.tucked(out, 0.12), self.c.tucked(inn, 0.7)
        f = [(i, (i + 1) % n, n + (i + 1) % n, n + i) for i in range(n)]
        mid = np.array([0, np.mean([p[1] for p in a]), np.mean([p[0] for p in a])])
        P, N = k.smooth(out + inn, f, 30)
        to = mid - P.mean(1)
        to[:, 0] = 0
        turn = np.einsum("ij,ij->i", np.cross(P[:, 1] - P[:, 0], P[:, 2] - P[:, 0]), to) < 0
        P[turn] = P[turn][:, ::-1]
        N[turn] = -N[turn][:, ::-1]
        paint = mat(self.s["paint"], 0.4)
        M = np.where(P[:, :, 1].mean(1) > self.belt + 0.3, BLACK, paint)  # dark around the window, as it shows past the pillar
        self.c.put(P, N, M, np.full(len(P), k.ID["body"]), True)
        self.c.put(P[:, ::-1], -N[:, ::-1], M, np.full(len(P), k.ID["door_r"]), True)

    def wheels(self):
        s, c = self.s, self.c
        r, ww, style = s["r"], s["ww"], s["wheel"]
        x = s["hw"] - ww / 2 - 0.1
        rim, cap = mat(s.get("rim", "#2a2b30"), 0.8), mat(s.get("cap", "#9a9ea6"), 0.8)
        R, h = r * s.get("rim_size", 0.76), ww / 2
        for name, z in (("fr", s["axle_f"]), ("br", s["axle_b"])):
            g = "wheel_" + name
            for q, sx in ((g, 1), (g[:-1] + "l", -1)):
                c.pivot[q] = (sx * x, r, z)
            put = lambda shape, m, angle=38: c.add(([(a + x, b + r, d + z) for a, b, d in shape[0]], shape[1]), m, g, mirror=True, angle=angle)
            put(lathe([(R, h - 0.35), (R + 0.25, h - 0.05), (r - 0.7, h), (r - 0.18, h - 0.5), (r, h - 1.1), (r, -h + 1.1), (r - 0.18, -h + 0.5), (r - 0.7, -h), (R, -h)], 32), RUBBER)
            if not k.LOD:
                for t in range(3):  # tread grooves
                    a = (t - 1) * ww * 0.2
                    put(lathe([(r + 0.012, a - 0.1), (r + 0.012, a + 0.1), (r - 0.1, a + 0.1), (r - 0.1, a - 0.1)], 32), GAP)
            put(lathe([(R, h - 0.3), (R + 0.02, h + 0.02), (R - 0.32, h + 0.02), (R - 0.45, h - 0.5), (R - 0.5, -h + 0.3), (R, -h + 0.3)], 32), rim)
            put(([(a - h * 0.75, b, d) for a, b, d in disc(R - 0.3, 0.2, 24, "x")[0]], disc(R - 0.3, 0.2, 24, "x")[1]), DARK)
            put(([(a - h * 0.05, b, d) for a, b, d in disc(R * 0.78, 0.28, 24, "x")[0]], disc(R * 0.78, 0.28, 24, "x")[1]), STEEL)  # the brake disc
            face = h - 0.25
            hub = R * 0.2

            def spoke(t, w0, w1, bend=0.0, d=0.7, r0=None, r1=None, m=rim, lift=0.0):
                """A bar from the hub to the rim, at angle t, w0 wide in and w1 out."""
                r0, r1 = hub * 0.7 if r0 is None else r0, R - 0.25 if r1 is None else r1
                P = []
                for i in range(4):
                    q = i / 3
                    rad, w, a = r0 + (r1 - r0) * q, w0 + (w1 - w0) * q, t + bend * q
                    dish = face + lift - 0.55 * math.sin(math.pi * (1 - q) * 0.5)
                    cs, sn = math.cos(a), math.sin(a)
                    for e, xx in ((-w / 2, dish - d), (-w / 2, dish - 0.12), (-w * 0.3, dish), (w * 0.3, dish), (w / 2, dish - 0.12), (w / 2, dish - d)):
                        P.append((xx, rad * cs - e * sn, rad * sn + e * cs))
                F = [(i * 6 + j, i * 6 + (j + 1) % 6, i * 6 + 6 + (j + 1) % 6, i * 6 + 6 + j) for i in range(3) for j in range(6)] + [tuple(range(6)), tuple(range(18, 24))]
                put(k.fix(P, F), m)
            turn = 2 * math.pi
            if style == "twin5":
                for i in range(5):
                    for e in (-0.15, 0.15):
                        spoke(turn * i / 5 + e, 0.62, 0.5, e * 0.9)
            elif style == "y5":
                for i in range(5):
                    spoke(turn * i / 5, 0.95, 0.7, 0, r1=R * 0.62)
                    for e in (-0.3, 0.3):
                        spoke(turn * i / 5 + e * 0.12, 0.55, 0.45, e, r0=R * 0.52)
            elif style == "multi":
                for i in range(10):
                    spoke(turn * i / 10, 0.5, 0.42, 0.12)
            elif style == "snow":  # the Trans Am's gold snowflake
                for i in range(8):
                    spoke(turn * i / 8, 0.62, 0.85)
                    spoke(turn * i / 8 + 0.2, 0.3, 0.3, 0.2, r0=R * 0.55)
                    spoke(turn * i / 8 - 0.2, 0.3, 0.3, -0.2, r0=R * 0.55)
            elif style == "dish":  # Maybach: a polished plate with round holes
                put(lathe([(R - 0.3, face - 0.1), (R * 0.6, face + 0.1), (0.01, face - 0.05), (0.01, face - 0.5), (R - 0.3, face - 0.5)], 32), rim)
                for i in range(12):
                    t = turn * i / 12
                    d = disc(R * 0.1, 0.1, 12, "x")
                    put(([(a + face + 0.03, b + R * 0.72 * math.cos(t), e + R * 0.72 * math.sin(t)) for a, b, e in d[0]], d[1]), DARK)
            elif style == "cover":  # Cybertruck: seven dark blades
                put(lathe([(R - 0.1, face - 0.35), (0.01, face - 0.35), (0.01, face - 0.6), (R - 0.1, face - 0.6)], 28), BLACK)
                for i in range(7):
                    spoke(turn * i / 7, 0.7, 1.9, 0.1, d=0.4, lift=0.1)
            elif style == "blade":  # turbine blades
                for i in range(12):
                    spoke(turn * i / 12, 0.42, 0.62, 0.5)
            put(([(a + face - 0.25, b, d) for a, b, d in lathe([(0.01, 0.35), (hub * 0.8, 0.3), (hub, 0.05), (hub, -0.6), (0.01, -0.6)], 16)[0]], lathe([(0.01, 0.35), (hub * 0.8, 0.3), (hub, 0.05), (hub, -0.6), (0.01, -0.6)], 16)[1]), rim)
            put(([(a + face + 0.12, b, d) for a, b, d in disc(hub * 0.55, 0.12, 12, "x")[0]], disc(hub * 0.55, 0.12, 12, "x")[1]), cap)
            if not k.LOD:
                for i in range(5):  # the nuts
                    t = turn * i / 5 + 0.3
                    d = disc(0.13, 0.2, 6, "x")
                    put(([(a + face + 0.0, b + hub * 0.8 * math.cos(t), e + hub * 0.8 * math.sin(t)) for a, b, e in d[0]], d[1]), CHROME)
            # the brake caliper turns with the steering but does not spin
            q = "hub_fr" if name == "fr" else "body"
            if name == "fr":
                c.pivot["hub_fr"], c.pivot["hub_fl"] = (x, r, z), (-x, r, z)
            arc = [(R * 0.62 * math.cos(t), R * 0.62 * math.sin(t)) for t in np.linspace(-0.5, 0.5, 5)]
            sgn = 1 if name == "fr" else -1
            c.add(tube([(x + h * 0.02, r + a * 0.35 + b * 1.0, z + sgn * a) for a, b in arc], [0.45, 0.62, 0.66, 0.62, 0.45], 8), mat(s.get("caliper", "#c81e1e"), 0.5), q, mirror=True)

    def mirrors(self, z, y, out=2.6, m=None, size=(1.5, 1.0, 1.15), lens=True):
        x = self.on(z, y - 1.2)
        cx = x + out
        self.c.pivot["mirror_r"], self.c.pivot["mirror_l"] = (x, y - 1.3, z), (-x, y - 1.3, z)
        sk = lambda px, py, pz: np.maximum(rbox(px, py, pz, (0, 0, 0), size, 0.8), pz - size[2] * 0.75)
        s = Skin(sk, (0, -2.5, -2.5), (2.6, 2.5, 2.5), 0.4, self.paint if m is None else m)
        self.c.skin(s, (cx, y, z), "mirror_r", mirror=True)
        self.c.add(tube([(x - 0.8, y - 1.3, z + 0.2), (x + out * 0.5, y - 0.9, z), (cx - 0.3, y - 0.4, z)], [0.45, 0.35, 0.35], 8), BLACK, "mirror_r", mirror=True)
        self.c.add(box((cx - size[0] * 0.82, y - size[1] * 0.75, z + size[2] * 0.72), (cx + size[0] * 0.82, y + size[1] * 0.75, z + size[2] * 0.82), 0.05), mat("#9fb4c6", 1.0), "mirror_r", mirror=True)

    def wipers(self):
        z0, y0, z1, y1 = self.s["screen"][:4]
        L = math.hypot(z1 - z0, y1 - y0)
        dz, dy = (z1 - z0) / L, (y1 - y0) / L
        for x0, x1 in ((-9, -1.5), (0.5, 8)):
            pts = []
            for i in range(4):
                t = i / 3
                x, up = x0 + (x1 - x0) * t, 0.5 + 2.2 * t
                pts.append((x, up))
            v = []
            for x, up in pts:
                z = z0 + dz * up + 3 * (x / self.s["hw"]) ** 2
                v.append((x, at_y(self.f, z, abs(x)) + 0.18, z))
            self.c.add(tube(v, 0.13, 5), BLACK, "body")

    # ------------------------------------------------ inside

    def cabin(self):
        s, c, t = self.s, self.c, self.s["inside"]
        dx, hip, sz = s["seats"][0]
        rear = s.get("rear_seats", [])
        floor, z0, z1 = s["floor"], self.c0 - 0.5, s["cabin_end"]
        self.main, self.accent = mat(t["main"], 0.12), mat(t["accent"], t.get("accent_gloss", 0.12))
        self.stitch, self.soft = mat(t["stitch"]), mat(t.get("soft", "#232429"), 0.05)
        self.glow = mat(t["glow"], 0, True)
        head, metal = mat(t.get("roof", "#26272b")), mat(t.get("metal", "#b9bdc6"), 0.8)
        self.metal = metal
        f, hw, r, ix = self.f, s["hw"], s["r"], self.ix

        def lining(x, y, z):
            a = np.abs(x)
            d = rmax(f(x, y, z) + 1.0, a - hw + 2.3, 0.6)
            d = rmax(d, np.maximum(floor - y, np.maximum(z0 - z, z - z1)), 0.8)
            for axle in (s["axle_f"], s["axle_b"]):
                well = np.maximum(np.hypot(z - axle, y - r) - (r + 1.9 if "arch" not in s else r + 5), ix - 0.5 - a)
                d = smax(d, -well, 0.8)
            return d
        self.lining = lining
        li = Skin(lining, (0, floor - 1, z0 - 1), (hw, 31, z1 + 1), 0.95, self.main, keep=0.6, inward=True)
        belt = s.get("sill_line", self.belt)
        li.split((0, belt - 0.6, 0), (0, 1, 0))
        li.split((0, floor + 0.35, 0), (0, 1, 0))
        li.split((0, 0, sz - 13.6), (0, 0, 1))
        for fc in li.bm.faces:
            y = fc.calc_center_median().y
            if y > belt - 0.6:
                fc[li.m] = head
            elif fc.calc_center_median().z < sz - 13.6:  # ahead of the dashboard
                fc[li.m] = self.soft
            elif y < floor + 0.35:
                fc[li.m] = mat(t.get("carpet", "#1b1b1f"))
        # the door card: a soft panel with a stitched edge, a pocket and a speaker
        door = s["door"]
        d0, d1 = max(door[0], z0 + 3) + 0.8, door[1] - 0.8
        wall = lambda p, n: n.x > 0.5
        card = fillet([(d0, hip + 4.6, 0.8), (d1, hip + 5.4, 0.8), (d1, belt - 1.2, 0.8), (d0, belt - 1.2, 0.8)], 3)
        li.region(card, "x", wall, self.accent)
        li.seam([(d0 + 0.5, hip + 5.1), (d1 - 0.5, hip + 5.9)], "x", wall, self.stitch, 0.12)
        li.seam([(d0 + 0.5, belt - 1.7), (d1 - 0.5, belt - 1.7)], "x", wall, self.stitch, 0.12)
        li.region(fillet([(d0 + 1, hip + 0.2, 0.6), (d1 - 1.5, hip + 0.2, 0.6), (d1 - 2.5, hip + 2.2, 0.6), (d0 + 1, hip + 2.2, 0.6)], 3), "x", wall, DARK, -0.6)
        for poly, axis, where in self.holes:  # the windows go right through; dark frames close the gap to the outside
            faces = li.cut(poly, axis, where)
            keep = {w for fc in faces for w in fc.verts}
            r_ = k.bmesh.ops.extrude_face_region(li.bm, geom=faces)
            vs = [g for g in r_["geom"] if isinstance(g, k.bmesh.types.BMVert)]
            tops = {g for g in r_["geom"] if isinstance(g, k.bmesh.types.BMFace)}
            if vs:
                for w, q in zip(vs, self.reach([w.co for w in vs])):
                    w.co = q
                for fc in {fc for w in vs for fc in w.link_faces if fc not in tops}:
                    if len(fc.verts) == 4:
                        fc[li.m], fc[li.flat] = BLACK, 1
            k.bmesh.ops.delete(li.bm, geom=[x for x in set(faces) | tops if x.is_valid], context="FACES")
        # the windscreen: the lining ends in front of the header, and its edge reaches out to the body
        sz0, sy0, sz1, sy1 = s["screen"][:4]
        L = math.hypot(sz1 - sz0, sy1 - sy0)
        no = (0, -(sz1 - sz0) / L, (sy1 - sy0) / L)
        co = (0, sy0 + no[1] * 1.7, sz0 + no[2] * 1.7)
        ga, gbow, gcrown = min(p[0] for p in s["green"]), s.get("gbow", (3.0, 2.0))[0], s.get("gcrown", 1.0)

        def bend(z, u2):  # how far the glass is swept back at the sides, as in body_field
            t = min(max(1 - (z - ga) / 22, 0), 1)
            return gbow * u2 * t * t * (3 - 2 * t)
        for w in li.bm.verts:  # cut in a space where the windscreen is flat
            u2 = min(abs(w.co.x) / hw, 1.15) ** 2
            w.co.y += gcrown * u2
            w.co.z -= bend(w.co.z, u2)
        li.split(co, no)
        li.split((0, sy0 - 0.4, 0), (0, 1, 0))
        ahead = lambda p: (p[1] - co[1]) * no[1] + (p[2] - co[2]) * no[2]
        k.bmesh.ops.delete(li.bm, geom=[fc for fc in li.bm.faces if fc.calc_center_median().y > sy0 - 0.4 and ahead(fc.calc_center_median()) < 0], context="FACES")
        rim = [e for e in li.bm.edges if len(e.link_faces) == 1 and all((abs(ahead(w.co)) < 1e-2 and w.co.y > sy0 - 0.5) or (abs(w.co.y - sy0 + 0.4) < 1e-2 and ahead(w.co) < 1e-2) for w in e.verts)]
        for w in li.bm.verts:
            u2, flat_z = min(abs(w.co.x) / hw, 1.15) ** 2, w.co.z
            w.co.y -= gcrown * u2
            for _ in range(12):
                w.co.z = flat_z + bend(w.co.z, u2)
        if rim:
            r_ = k.bmesh.ops.extrude_edge_only(li.bm, edges=rim)
            vs = [g for g in r_["geom"] if isinstance(g, k.bmesh.types.BMVert)]
            for w, q in zip(vs, self.reach([w.co for w in vs])):
                w.co = q
            for fc in (g for g in r_["geom"] if isinstance(g, k.bmesh.types.BMFace)):
                fc[li.m], fc[li.flat] = BLACK, 1
        li.bm.normal_update()
        for fc in li.cut(self.doorway(floor + 1.2), "x", lambda p, n: p.x > 6):
            fc[li.g] = k.ID["door_r"] + 1
        c.skin(li, group="body")
        c.add((c.tucked(tube(self.rail, 1.0, 8)[0], 0.12), tube(self.rail, 1.0, 8)[1]), head, "body", mirror=True)
        self.li = li
        wall_x = lambda z, y: at_x(lining, z, y)
        self.wall_x = wall_x

        # armrest, handle, switches, speaker and a line of light on each door
        ay = hip + 3.4
        ax = wall_x(sz - 2, ay)
        c.add(box((ax - 1.5, ay - 0.5, sz - 7), (ax + 0.6, ay + 0.55, sz + 3), 0.45), self.accent if t.get("arm") else self.main, "door_r", mirror=True)
        c.add(box((ax - 1.25, ay + 0.5, sz - 6.4), (ax - 0.2, ay + 0.68, sz - 3.6), 0.08), BLACK, "door_r", mirror=True)
        if not k.LOD:
            for i in range(3):
                c.add(box((ax - 1.05, ay + 0.65, sz - 6.1 + i * 0.8), (ax - 0.45, ay + 0.85, sz - 5.6 + i * 0.8), 0.06), metal, "door_r", mirror=True)
        hx = wall_x(sz - 5, belt - 2.4)
        c.add(tube([(hx + 0.2, belt - 2.3, sz - 7), (hx - 0.7, belt - 2.3, sz - 6.6), (hx - 0.7, belt - 2.3, sz - 4.2), (hx + 0.2, belt - 2.3, sz - 3.8)], 0.17, 6), metal, "door_r", mirror=True)
        spx, spz, spy = None, max(d0 + 2.6, sz - 11), hip + 3.4
        spx = wall_x(spz, spy)
        c.add(([(a + spx - 0.1, b + spy, d + spz) for a, b, d in lathe([(1.5, -0.25), (1.75, 0), (1.5, 0.2), (1.35, 0)], 20)[0]], lathe([(1.5, -0.25), (1.75, 0), (1.5, 0.2), (1.35, 0)], 20)[1]), metal, "door_r", mirror=True)
        c.add(([(a + spx - 0.05, b + spy, d + spz) for a, b, d in disc(1.45, 0.3, 18, "x")[0]], disc(1.45, 0.3, 18, "x")[1]), BLACK, "door_r", mirror=True)
        gy = hip + 6.9 if belt - hip > 9 else hip + 6.2
        zs = np.linspace(d0 + 0.6, d1 - 0.6, 7)
        c.add(tube([(wall_x(z, gy) - 0.02, gy, z) for z in zs], 0.13, 5), self.glow, "door_r", mirror=True)

        self.dash(dx, hip, sz)
        self.console(dx, hip, sz)
        kinds = {}
        for i, (x, y, z) in enumerate(s["seats"] + rear):
            back_row = i >= len(s["seats"])
            if back_row not in kinds:
                kinds[back_row] = self.seat(floor - y, back_row).triangles()
            narrow = 0.8 if back_row and len(rear) > 2 else 1.0
            P, N, M, G = kinds[back_row]
            c.skin((P * np.array([narrow, 1, 1]), N, M, G), (x, y, z), "body")
        # seat belts on the pillars
        for x, y, z in s["seats"] if not k.LOD else []:
            if x > 0:
                wx = wall_x(z + 5, y + 11.5) - 0.35
                if wx > x + 2:
                    c.add(tube([(wx, y + 12, z + 5.5), (wx + 0.1, y + 7, z + 5.6), (min(wx + 0.3, ax), y + 1, z + 5.2)], 0.28, 4), mat(t.get("belt", "#2b2c31")), "body", mirror=True)
                c.add(box((x - 4.7, y + 0.5, z + 1.2), (x - 4.2, y + 2.4, z + 2.2), 0.12), BLACK, "body", mirror=True)
                c.add(box((x - 4.62, y + 2.3, z + 1.35), (x - 4.28, y + 2.6, z + 2.05), 0.05), mat("#d62222"), "body", mirror=True)
        # the ceiling: visors, a lamp, the mirror
        tz = s["screen"][2]
        ry = at_y(lining, tz + 2.2, 0)
        for x0 in (-1, 1):
            vx = x0 * 5.2
            vy = at_y(lining, tz + 2.4, 5.2)
            c.add(moved(box((-2.8, -0.2, -1.0), (2.8, 0.15, 1.0), 0.15), (vx, vy - 0.25, tz + 2.6), rx=-0.12), head, "body")
        c.add(box((-1.1, ry - 0.45, tz + 1.4), (1.1, ry + 0.2, tz + 3.4), 0.2), head, "body")
        c.add(box((-0.7, ry - 0.52, tz + 1.8), (0.7, ry - 0.4, tz + 2.8), 0.03), mat("#fff3d6", 0, True), "body")
        my, mz = at_y(lining, tz - 0.6, 0) - 1.5, tz + 0.2
        c.add(tube([(0, my + 1.6, mz - 0.6), (0, my + 0.2, mz)], 0.16, 5), BLACK, "body")
        c.add(moved(box((-2.1, -0.62, -0.3), (2.1, 0.62, 0.22), 0.25), (0, my, mz), ry=-0.12, rx=0.1), BLACK, "body")
        c.add(moved(box((-1.9, -0.48, 0.2), (1.9, 0.48, 0.27), 0.03), (0, my, mz), ry=-0.12, rx=0.1), mat("#a9bccb", 1.0), "body")
        if rear and s.get("shelf"):  # the shelf under the back window
            z, y = s["shelf"]
            w = wall_x(z + 1, y - 0.4)
            c.add(box((-w - 0.4, y - 0.6, z), (w + 0.4, y, z1 + 0.6), 0.2), self.soft)
            for sx in (-1, 1):
                d = lathe([(1.3, -0.1), (1.55, 0.08), (1.3, 0.14), (0.01, 0.04), (0.01, -0.1)], 18, "y")
                c.add(([(a + sx * w * 0.6, b + y, e + z + 2.4) for a, b, e in d[0]], d[1]), metal, "body")
        if not k.LOD:  # pedals
            for x, w in ((dx + 1.9, 0.55), (dx + 0.1, 0.8), (dx - 1.7, 0.55)) if s.get("gears") == "manual" else ((dx + 1.6, 0.55), (dx - 0.6, 1.1)):
                c.add(moved(box((-w, -1.0, -0.12), (w, 1.0, 0.12), 0.08), (x, floor + 2.3, max(z0 + 1.6, sz - 14.2)), rx=-0.5), metal, "body")

    def seat(self, low, back_row):
        """A seat around its hip point: cushion, bolsters, back with wings and a head rest, stitched."""
        t = self.s["inside"]
        kind = t["seat"] if not back_row else ("bench" if t["seat"] != "lounge" else "lounge")
        wing = {"bucket": 1.35, "sport": 1.0, "classic": 0.35, "lounge": 0.55, "bench": 0.4, "slab": 0.35}[kind]
        lean, soft = 0.17, {"bucket": 0.9, "lounge": 1.5}.get(kind, 1.1)
        head_low = kind == "bench"

        def f(x, y, z):
            a = np.abs(x)
            cush = rbox(a, y, z, (0, -2.0, -2.0), (3.9, 2.0, 4.7), soft)
            bol = rbox(a, y, z, (3.75, -1.6, -1.6), (0.8, 1.6 + wing, 4.1), 0.7)
            d = smin(cush, bol, 0.9)
            zz = z - np.maximum(y, 0) * lean
            w = np.interp(y, [0, 6, 9.5, 12], [3.9, 4.1, 3.9, 2.9])
            b = rmax(rbox(a, y, zz, (0, 5.2, 3.6), (6, 6.4, 1.25), 1.0), a - w, 1.0)
            wi = rbox(a, y, zz, (3.75, 4.6, 2.9), (0.75, 4.3, 1.1 + wing * 0.75), 0.7)
            d = smin(d, smin(b, wi, 0.9), 0.7)
            if kind == "bucket":  # one piece, shoulders and all
                sh = rbox(a, y, zz, (2.6, 9.6, 3.0), (1.3, 1.4, 1.3), 0.8)
                h = rmax(rbox(a, y, zz, (0, 13.4, 3.9), (6, 3.6, 0.95), 0.9), a - np.interp(y, [10, 14, 17], [2.7, 2.3, 1.7]), 0.9)
                d = smin(smin(d, sh, 0.8), h, 1.0)
            else:
                y0 = 13.2 if head_low else 14.2
                d = np.minimum(d, rbox(a, y, zz, (0, y0, 3.9), (2.5 if kind == "lounge" else 2.1, 1.7, 1.0), 0.8))
                d = np.minimum(d, np.maximum(np.hypot(a - 1.1, zz - 4.0) - 0.16, np.abs(y - 12) - 1.4))
            return np.maximum(d, low - y)
        sk = Skin(f, (0, min(low, -4) - 0.6, -7.6), (5.4, 18, 8.6), 0.62, self.main, keep=0.62)
        fwd, up = lambda c, n: n.z < -0.25 and c.y > 0.6 and n.x < 0.75, lambda c, n: n.y > 0.4 and c.y < 2.2
        w = 2.55
        sk.region(fillet([(0, 1.0), (w, 1.0, 0.6), (w + 0.1, 9.4, 1.0), (0, 10.0)], 4), "z", fwd, self.accent)
        sk.region(fillet([(0, -6.0), (w, -6.0, 0.8), (w, 1.6, 0.5), (0, 1.6)], 4), "y", up, self.accent)
        sk.seam([(w, 1.0), (w + 0.1, 9.0), (1.8, 9.9), (0, 10.0)], "z", fwd, self.stitch, 0.16)
        sk.seam([(w, 1.6), (w, -5.6), (1.8, -6.1), (0, -6.1)], "y", up, self.stitch, 0.16)
        pattern, dark = t.get("pattern", "rows"), mat(t.get("groove", "#101114"))
        sk.only = self.accent
        if pattern == "quilt":
            for i in range(-3, 9):
                for sgn in (1, -1):
                    sk.seam([(0, i * 1.7 + 1), (w, i * 1.7 + 1 + sgn * w)], "z", fwd, dark, 0.13)
                    sk.seam([(0, i * 1.7 - 6), (w, i * 1.7 - 6 + sgn * w)], "y", up, dark, 0.13)
        elif pattern == "rows":
            for i in range(1, 6):
                sk.seam([(0, 1 + i * 1.5), (w + 0.2, 1 + i * 1.5)], "z", fwd, dark, 0.15)
                sk.seam([(0, -6 + i * 1.3), (w + 0.2, -6 + i * 1.3)], "y", up, dark, 0.15)
        elif pattern == "flutes":
            for i in range(1, 4):
                sk.seam([(i * 0.65, 0.9), (i * 0.65, 10)], "z", fwd, dark, 0.13)
                sk.seam([(i * 0.65, -6.1), (i * 0.65, 1.7)], "y", up, dark, 0.13)
        elif pattern == "hex":
            for j in range(4):
                for i in range(3):
                    cx, cy, r = i * 1.05, 2.4 + j * 1.75 + (i % 2) * 0.88, 0.62
                    ring = [(max(0, cx + r * math.cos(q)), cy + r * math.sin(q)) for q in np.linspace(0, 2 * math.pi, 7)[:-1]]
                    sk.region(ring, "z", fwd, dark)
        sk.only = None
        hy = 13.9 if kind != "bench" else 12.9
        sk.region(fillet([(0, hy - 0.55), (0.8, hy - 0.4, 0.2), (0.8, hy + 0.4, 0.2), (0, hy + 0.55)], 3), "z", fwd, self.stitch if t.get("crest", True) else self.main)
        return sk

    def dash(self, dx, hip, sz):
        s, c, t = self.s, self.c, self.s["inside"]
        style = t["dash"]
        eyes = hip + 16.3
        dt = min(self.belt + 0.4, eyes - 5.2)
        dz = sz - 10.6
        c0 = self.c0
        self.dt, self.dz = dt, dz
        W = s["hw"] - 2.1
        flat = style in ("slab", "wide")
        sec = outline(fillet([(c0 - 1.5, dt - 2.0), (dz - 2.2, dt, 2.2), (dz, dt - (0.6 if flat else 1.1), 0.8), (dz - (0.2 if flat else 0.9), dt - 3.0, 0.7), (dz - 2.6, dt - 5.6, 1.4), (dz - 4.6, dt - 6.4, 1), (c0 - 1.5, dt - 6.6)]))
        curl = 0 if flat else 1.6

        def f(x, y, z):
            a = np.abs(x)
            d = rmax(sec(z - curl * (a / W) ** 2, y + 0.4 * (a / W) ** 2), a - W, 0.8)
            stack = rbox(a, y, z, (0, dt - 5.4, dz - 1.6), (2.5, 3.4, 1.9), 0.8)  # the middle, down to the console
            return d if flat else smin(d, stack, 1.2)
        sk = Skin(f, (0, dt - 10, c0 - 3), (W + 1, dt + 1.5, dz + 3), 0.75, self.soft, keep=0.6)
        fwd = lambda p, n: n.z > 0.2
        strip = mat(t.get("strip", t["accent"]), t.get("strip_gloss", 0.5))
        y0, y1 = dt - 2.9, dt - 1.7
        sk.region([(0, y0), (W + 1, y0 - 0.3), (W + 1, y1 - 0.4), (0, y1)], "z", fwd, strip)
        sk.seam([(0, y0 - 0.05), (W + 1, y0 - 0.35)], "z", fwd, self.glow if t.get("strip_glow", True) else self.metal, 0.12)
        sk.seam([(0, dt - 3.9), (W + 1, dt - 4.2)], "z", fwd, self.stitch, 0.12)
        sk.region([(0, dt - 5.6), (W + 1, dt - 5.8), (W + 1, dt - 4.25), (0, dt - 3.95)], "z", fwd, self.accent)
        deck = lambda p, n: n.y > 0.6
        sk.seam([(0, dz - 2.6), (W + 1, dz - 1.4)], "y", deck, self.stitch, 0.12)
        if style != "slab":
            vents = {"honey": [(0.6, 8.6)], "round": [], "jet": [(8.6, 11.6)], "hex": [(3.3, 5.0), (9.4, 11.8)], "wide": [(1.0, 4.4), (8.8, 11.8)]}[style]
            for a, b in vents:
                sk.region(fillet([(a, y0 + 0.15, 0.2), (b, y0 + 0.1, 0.2), (b - 0.1, y1 - 0.2, 0.2), (a, y1 - 0.12, 0.2)], 3), "z", fwd, DARK, 0.35)
                sk.only = DARK
                n = int((b - a) / 0.55)
                for i in range(1, n):
                    x = a + (b - a) * i / n
                    if style == "honey":
                        sk.seam([(x - 0.25, y0), (x + 0.25, y1)], "z", fwd, self.metal, 0.09)
                        sk.seam([(x + 0.25, y0), (x - 0.25, y1)], "z", fwd, self.metal, 0.09)
                    else:
                        sk.seam([(x, y0), (x, y1)], "z", fwd, self.metal, 0.12)
                sk.only = None
        c.skin(sk, group="body")
        if style in ("round", "jet"):  # turbine vents standing in the dashboard
            for x in ((3.9, 10.6) if style == "jet" else (10.4,)):
                y, z = dt - 2.4, dz - 0.5 + curl * (x / W) ** 2
                ring = lathe([(1.05, -0.5), (1.15, 0.25), (0.95, 0.35), (0.85, 0.0), (0.01, 0.0), (0.01, -0.5)], 20, "z")
                c.add(([(a + x, b + y, e + z) for a, b, e in ring[0]], ring[1]), self.metal, "body", mirror=True)
                hole = disc(0.86, 0.06, 18)
                c.add(([(a + x, b + y, e + z + 0.04) for a, b, e in hole[0]], hole[1]), DARK, "body", mirror=True)
                for i in range(4):
                    q = math.pi * i / 4
                    c.add(moved(box((-0.82, -0.05, -0.02), (0.82, 0.05, 0.12), 0), (x, y, z + 0.06), rz=q), self.metal, "body", mirror=True)
        self.instruments(dx, hip, sz, dt, dz)
        # glove box line and button on the passenger's side
        c.add(box((-dx - 0.6, dt - 5.0, dz - 1.75), (-dx + 0.6, dt - 4.75, dz - 1.35), 0.05), self.metal, "body")
        self.steering(dx, hip, sz, dt)

    def instruments(self, dx, hip, sz, dt, dz):
        """The screens, by the car's own layout."""
        c, t = self.c, self.s["inside"]
        style, a = t["screens"], t["glow"]
        dim, white = "#23303f", "#eef4ff"
        bezel = BLACK

        def cluster(p, w, h):
            p.rect(-w, -h, w, h, t.get("screen", "#070b12"))
            for u, top_, col in ((-w * 0.56, 0.78, a), (w * 0.56, 0.42, white)):
                r = h * 0.8
                p.arc(u, -h * 0.05, r, 220, -40, h * 0.1, dim)
                p.arc(u, -h * 0.05, r, 220, 220 - 260 * top_, h * 0.13, col)
                p.arc(u, -h * 0.05, r, 5, -40, h * 0.13, "#ff2a20", 5)
                for i in range(9):
                    q = math.radians(220 - 260 * i / 8)
                    p.path([(u + r * 0.7 * math.cos(q), -h * 0.05 + r * 0.7 * math.sin(q)), (u + r * 0.86 * math.cos(q), -h * 0.05 + r * 0.86 * math.sin(q))], h * 0.05, white)
                q = math.radians(220 - 260 * top_)
                p.path([(u, -h * 0.05), (u + r * 0.8 * math.cos(q), -h * 0.05 + r * 0.8 * math.sin(q))], h * 0.09, "#ff5a30")
                p.dot(u, -h * 0.05, h * 0.13, "#dfe6f0")
            p.text(-h * 0.1, h * 0.7, h * 0.1, "D", white)
            p.rect(-w * 0.14, -h * 0.55, w * 0.14, -h * 0.42, a)
            p.rect(-w * 0.14, -h * 0.75, w * 0.05, -h * 0.65, "#43e07a")

        def infotainment(p, w, h):
            p.rect(-w, -h, w, h, "#0a1018")
            left = -w + w * 0.24
            p.rect(left, -h, w, h, "#16222c")
            for pts, wd in (([(left, -h * 0.5), (w * 0.1, -h * 0.2), (w, -h * 0.45)], 0.16), ([(-w * 0.2, -h), (-w * 0.05, h)], 0.14), ([(left, h * 0.5), (w, h * 0.35)], 0.12), ([(w * 0.55, -h), (w * 0.45, h)], 0.12)):
                p.path(pts, wd * h * 0.8, "#3a4d5c")
            p.rect(w * 0.6, -h * 0.25, w * 0.95, h * 0.2, "#1f5a34")
            p.path([(-w * 0.13, -h * 0.9), (-w * 0.08, -h * 0.28), (w * 0.12, -h * 0.2), (w * 0.49, -h * 0.32), (w * 0.47, h * 0.4), (w * 0.95, h * 0.36)], h * 0.1, "#39a0ff")
            p.poly([(-w * 0.13 - 0.16, -h * 0.75), (-w * 0.13 + 0.16, -h * 0.75), (-w * 0.13, -h * 0.4)], white)
            for i, col in enumerate(("#34c759", "#ff9f0a", "#0a84ff", "#ff375f")):
                p.dot(-w + w * 0.12, h * 0.72 - i * h * 0.47, min(w * 0.075, h * 0.16), col)
            p.rect(left + w * 0.06, h * 0.62, left + w * 0.62, h * 0.9, "#0a1018")
            p.text(left + w * 0.1, h * 0.86, h * 0.04, "12:47", white)

        def slab(at, w, h, tilt, draw, turn=0.0, thick=0.35):
            sh = moved(box((-w - 0.18, -h - 0.18, -thick), (w + 0.18, h + 0.18, 0.0), 0.12), at, ry=turn, rx=-tilt)
            c.add(sh, bezel, "body")
            draw(Panel(c, at, tilt, turn, "body"), w, h)
        cy, cz = dt + 0.1, dz - 0.9
        if style in ("twin", "tablet", "classic"):  # a hooded cluster in front of the driver
            hood = lambda x, y, z: np.maximum(rbox(x, y, z, (0, 0, 0), (4.1, 1.75, 1.9), 0.9), -rbox(x, y, z, (0, -0.35, 1.6), (3.65, 1.5, 2.0), 0.5))
            c.skin(Skin(hood, (0, -2.6, -2.8), (5, 2.6, 2.8), 0.45, self.soft, keep=0.7), (dx, cy, cz + 0.3), "body")
        if style == "classic":  # round dials in a brushed plate
            p = Panel(c, (dx, cy - 0.35, cz + 0.1), 0.25, 0, "body")
            p.rect(-3.5, -1.35, 3.5, 1.35, "#8b8f96", glow=False, gloss=0.5)
            for u, r in ((-1.55, 1.02), (0.95, 1.02), (2.6, 0.5), (-0.3, 0.42)):
                p.dot(u, 0, r, "#0a0a0c", 18)
                p.arc(u, 0, r * 0.93, 0, 360, r * 0.08, "#c9ccd2", 20)
                for i in range(9):
                    q = math.radians(225 - 270 * i / 8)
                    p.path([(u + r * 0.66 * math.cos(q), r * 0.66 * math.sin(q)), (u + r * 0.84 * math.cos(q), r * 0.84 * math.sin(q))], r * 0.07, "#ffd9a0")
                q = math.radians(150 if r > 1 else 60)
                p.path([(u, 0), (u + r * 0.72 * math.cos(q), r * 0.72 * math.sin(q))], r * 0.09, "#ff4a20")
            y = dt - 4.4  # a radio with its buttons
            c.add(box((-2.3, y - 0.75, dz - 0.9), (2.3, y + 0.75, dz + 0.5), 0.12), BLACK, "body")
            p = Panel(c, (0, y, dz + 0.5), 0, 0, "body")
            p.rect(-1.2, -0.05, 1.2, 0.5, "#10240f")
            p.text(-0.95, 0.42, 0.08, "98:5", "#63ff7a")
            for sx in (-1, 1):
                d = disc(0.38, 0.4, 14)
                c.add(([(q + sx * 1.8, w + y, e + dz + 0.6) for q, w, e in d[0]], d[1]), CHROME, "body")
            for i in range(5):
                p.rect(-1.15 + i * 0.48, -0.5, -0.8 + i * 0.48, -0.25, "#c9ccd2", glow=False)
        elif style == "twin":  # one long curved screen: dials, then the map
            slab((dx, cy - 0.2, cz + 0.55), 3.3, 1.25, 0.18, cluster)
            slab((0.6, cy + 0.1, dz - 0.1), 3.4, 1.5, 0.18, infotainment, -0.18)
        elif style == "tablet":
            slab((dx, cy - 0.3, cz + 0.55), 3.2, 1.2, 0.18, cluster)
            slab((0.3, dt + 0.7, dz - 0.2), 2.9, 1.65, 0.15, infotainment, -0.2)
        elif style == "wide":  # from pillar to pillar
            slab((dx, cy, cz + 0.75), 3.9, 1.35, 0.15, cluster)
            slab((0.35, cy + 0.1, cz + 0.85), 2.9, 1.7, 0.15, infotainment)
            slab((-dx + 0.6, cy, cz + 0.75), 3.3, 1.35, 0.15, infotainment)
        elif style == "one":  # a single big screen and nothing else
            slab((0.6, dt + 0.9, dz + 0.5), 4.3, 2.5, 0.12, infotainment, -0.12)
        elif style == "pod":  # a little pod for the driver, a tall screen in the middle
            slab((dx, dt + 0.35, cz + 0.6), 2.7, 1.15, 0.15, cluster)
            slab((0, dt - 3.2, dz + 0.75), 1.9, 2.3, 0.35, infotainment)
            slab((-dx, dt - 1.0, dz + 0.7), 2.6, 0.6, 0.1, lambda p, w, h: (p.rect(-w, -h, w, h, "#070b12"), [p.rect(-w * 0.85 + i * 0.42, -h * 0.4, -w * 0.85 + i * 0.42 + 0.28, h * 0.4, a if i < 7 else dim) for i in range(11)]))

    def steering(self, dx, hip, sz, dt):
        """The steering wheel, made flat and facing +z, then leant back; on its own bone, which the game turns."""
        c, t = self.c, self.s["inside"]
        at = (dx, max(dt - 3.0, hip + 7.4), sz - 7.6)
        c.pivot["steering"] = at
        R, style = 2.95, t.get("wheel", "round")
        put = lambda sh, m, angle=38: c.add(moved(sh, at, rx=-TILT), m, "steering", angle=angle)
        ring = []
        for i in range(36):
            q = 2 * math.pi * i / 36
            x, y = R * math.cos(q), R * math.sin(q)
            if style == "flat":
                y = max(y, -R * 0.74)
            elif style == "yoke":
                e = 0.55
                x, y = R * 1.08 * math.copysign(abs(math.cos(q)) ** e, math.cos(q)), R * 0.72 * math.copysign(abs(math.sin(q)) ** e, math.sin(q))
            ring.append((x, y, 0))
        put(tube(ring, 0.36 if style != "thin" else 0.26, 10, closed=True), mat(t.get("rim", "#1a1b1f"), 0.15))
        if t.get("rim2"):  # a second colour at the top and the bottom
            m2 = mat(t["rim2"], 0.3)
            put(tube([p for p in ring[7:12]], 0.375, 10), m2)
        spokes = {"round": (0, math.pi, -math.pi / 2), "flat": (0.05, math.pi - 0.05, -math.pi / 2), "thin": (0, math.pi, -math.pi / 2), "yoke": (0, math.pi)}[style]
        for q in spokes:
            r1 = R * (0.74 if style == "flat" and q < -1 else 1.05 if style == "yoke" else 1)
            for e in ((-0.32, 0.32) if q < -1 or style == "thin" else (0,)):
                sh = box((0.5, e - (0.16 if e else 0.36), -0.22), (r1 - 0.1, e + (0.16 if e else 0.36), 0.1), 0.1)
                put(moved(sh, rz=q), self.metal)
        hub = (lambda x, y, z: rbox(x, y, z, (0, 0, 0.05), (1.25, 0.95, 0.4), 0.38)) if style != "thin" else (lambda x, y, z: ellipsoid(x, y, z, (0, 0, 0.05), (0.9, 0.9, 0.42)))
        c.skin(Skin(hub, (0, -1.4, -0.7), (1.7, 1.4, 0.8), 0.24, self.main), at, "steering", tilt=TILT)
        d = disc(0.36, 0.14, 16)
        put(([(a, b, e + 0.45) for a, b, e in d[0]], d[1]), mat(t.get("badge", "#d3d7de"), 0.9))
        if style != "thin" and not k.LOD:
            for sx in (-1, 1):
                put(box((sx * 1.72 - 0.35, -0.28, 0.05), (sx * 1.72 + 0.35, 0.28, 0.22), 0.08), BLACK)
                for j in (-0.12, 0.12):
                    put(box((sx * 1.72 - 0.2, j - 0.05, 0.2), (sx * 1.72 + 0.2, j + 0.05, 0.27)), mat("#c9d2dc", 0, True))
                if t.get("paddles", True):
                    put(box((sx * 1.9 - 0.32, 0.3, -0.55), (sx * 1.9 + 0.32, 1.75, -0.4), 0.06), self.metal)
        c.add(tube([(at[0], at[1] - 0.2, at[2] - 0.2), (at[0], at[1] - 1.7, at[2] - 4.2)], [0.7, 0.85], 10), BLACK, "body")
        for sx, col in ((-1, BLACK), (1, BLACK)):  # stalks
            c.add(tube([(at[0], at[1] - 0.45, at[2] - 0.9), (at[0] + sx * 2.3, at[1] - 0.1, at[2] - 1.0)], [0.2, 0.14], 6), col, "body")

    def console(self, dx, hip, sz):
        s, c, t = self.s, self.c, self.s["inside"]
        dt, dz, floor = self.dt, self.dz, s["floor"]
        w, y, z0, z1 = 1.35, hip + 2.0, dz - 2.4, sz + 4.5
        if t.get("console", True):
            rise = max(dt - 5.2 - y, 0)
            f = lambda x, py, z: np.maximum(rmax(np.abs(x) - w, np.maximum(py - y - rise * np.clip((dz + 4 - z) / 6, 0, 1) ** 1.5, np.maximum(z0 - z, z - z1)), 0.35), floor - py)
            sk = Skin(f, (0, floor - 0.5, z0 - 0.5), (2, dt, z1 + 0.6), 0.55, self.soft, keep=0.6)
            up = lambda p, n: n.y > 0.5
            sk.region(fillet([(0, dz + 1.2), (1.05, dz + 1.2, 0.3), (1.05, sz + 0.2, 0.3), (0, sz + 0.2)], 3), "y", up, mat(t.get("strip", t["accent"]), t.get("strip_gloss", 0.5)))
            sk.seam([(1.12, dz + 1), (1.12, sz + 0.4)], "y", up, self.metal, 0.09)
            c.skin(sk, group="body")
            c.add(box((-1.2, y - 0.2, sz + 0.5), (1.2, y + 0.75, sz + 4.4), 0.35), self.main, "body")  # the arm rest
        gz = sz - 4.6
        c.pivot["shifter"] = (0, y, gz)
        put = lambda sh, m: c.add(([(a, b + y, d + gz) for a, b, d in sh[0]], sh[1]), m, "shifter")
        gears = s.get("gears", "auto")
        if gears == "manual":
            c.add(([(a, b + y, d + gz) for a, b, d in lathe([(0.01, -0.1), (1.15, -0.1), (1.1, 0.25), (0.01, 0.9)], 14, "y")[0]], lathe([(0.01, -0.1), (1.15, -0.1), (1.1, 0.25), (0.01, 0.9)], 14, "y")[1]), self.main, "body")
            put(lathe([(0.01, 0.0), (0.17, 0.0), (0.14, 3.0), (0.01, 3.0)], 8, "y"), CHROME)
            put(lathe([(0.01, 2.8), (0.3, 2.85), (0.56, 3.3), (0.5, 3.8), (0.01, 4.0)], 14, "y"), mat(t.get("knob", "#d3d7de"), 0.8))
        elif gears == "auto":
            c.add(box((-0.75, y - 0.1, gz - 1.4), (0.75, y + 0.12, gz + 1.4), 0.06), BLACK, "body")
            put(lathe([(0.01, 0.0), (0.3, 0.0), (0.24, 1.6), (0.01, 1.6)], 8, "y"), self.metal)
            put(box((-0.5, 1.4, -0.75), (0.5, 2.5, 0.65), 0.3), mat(t.get("knob", "#1a1b1f"), 0.5))
            put(box((-0.2, 2.45, -0.5), (0.2, 2.56, -0.1)), self.glow)
        if k.LOD or not t.get("console", True):
            return
        for i in range(2):  # cup holders
            q = lathe([(0.62, -0.05), (0.62, 0.14), (0.5, 0.14), (0.46, 0.03), (0.01, 0.03), (0.01, -0.05)], 14, "y")
            zz = sz - 1.9 + i * 1.35
            c.add(([(a, b + y, d + zz) for a, b, d in q[0]], q[1]), self.metal, "body")
            q = disc(0.46, 0.04, 12, "y")
            c.add(([(a, b + y + 0.05, d + zz) for a, b, d in q[0]], q[1]), DARK, "body")
        yy = lambda z: y + max(dt - 5.2 - y, 0) * min(1, max(0, (dz + 4 - z) / 6)) ** 1.5
        q = disc(0.42, 0.2, 16, "y")
        bz = gz - 2.5
        c.add(([(a, b + yy(bz) + 0.05, d + bz) for a, b, d in q[0]], q[1]), mat("#e0211d", 0.5), "body")  # the start button
        q = lathe([(0.45, -0.1), (0.56, -0.1), (0.56, 0.14), (0.45, 0.14)], 16, "y")
        c.add(([(a, b + yy(bz) + 0.05, d + bz) for a, b, d in q[0]], q[1]), CHROME, "body")

    def finish(self):
        self.arches()
        self.ends()
        self.panels()
        P, N, M, G = self.shell.triangles()
        self.c.put(P, N, M, G, True)
        lid = (G == k.ID["hood"]) | (G == k.ID["trunk"])  # the underside of the lids
        self.c.put((P - N * 0.3)[lid][:, ::-1], -N[lid][:, ::-1], np.full(lid.sum(), CARBON2), G[lid], True)
        self.wheels()
        self.wipers()
        self.cabin()
        self.jamb()

    def check(self):
        """Every player fits: the corners of each head are under the ceiling."""
        for x, y, z in self.s["seats"] + self.s.get("rear_seats", []):
            n = [(a, y + 19.3, b) for a in (abs(x) - 3.6, abs(x) + 3.6) for b in (z - 3.6, z + 3.6)]
            p = np.array(n, float)
            room = -(self.f(p[:, 0], p[:, 1], p[:, 2]) + 1.0)
            yield round(float(room.min()), 2)


# ---------------------------------------------------------------- what makes each car itself

def lamp(b, poly, where, drl=(), dots=(), axis="z", group=None, lens=LENS, light=LED, depth=0.35, w=0.3):
    """A light: a dark lens set into the body, with shining lines and round projectors in it."""
    sh = b.shell
    sh.region(poly, axis, where, lens, depth)
    if k.LOD:
        for pts in drl:
            left, right = k.stroke(pts, w * 1.5)
            sh.region(left + right[::-1], axis, where, light)
        for x, y, r in dots:
            sh.region([(x - r, y - r), (x + r, y - r), (x + r, y + r), (x - r, y + r)], axis, where, light)
        return
    sh.only = lens
    for pts in drl:
        sh.seam(pts, axis, where, light, w)
    for x, y, r in dots:
        ring = [(x + r * math.cos(q), y + r * math.sin(q)) for q in np.linspace(0, 2 * math.pi, 13)[:-1]]
        sh.region(ring, axis, where, light)
    sh.only = None


def doors(b, *lines):
    b.door = lines[0]
    for pts in lines:
        b.shell.seam(pts, "x", side, GAP, 0.2)


def plate(b, y, x=2.6, h=0.75):
    z = max(b.tail_at(0, y - h), b.tail_at(0, y), b.tail_at(0, y + h)) + 0.25
    b.c.add(box((-x, y - h, z - 0.4), (x, y + h, z + 0.12), 0.08), PLATE, "rear")
    b.c.add(box((-x * 0.7, y - h * 0.35, z + 0.1), (x * 0.7, y + h * 0.35, z + 0.15)), mat("#20304a"), "rear")


def wing(b, z, y, span, chord, m, thick=0.45, rake=0.12, lip=0.5, plates=None, posts=(), post_m=None, tilt_tip=0.0):
    """A wing on posts, with a curved section and end plates."""
    prof = [(-chord / 2, 0), (-chord * 0.3, thick * 0.75), (chord * 0.15, thick * 0.8), (chord / 2, thick * 0.3 + lip), (chord / 2, lip), (chord * 0.1, 0), (-chord * 0.3, -thick * 0.35)]
    prof = [(z + a, y + c + a * rake) for a, c in prof]
    n, v = 9, []
    for i in range(n):
        x = -span + 2 * span * i / (n - 1)
        v += [(x, c + tilt_tip * (x / span) ** 2, a + 0.9 * (x / span) ** 2) for a, c in prof]
    q = len(prof)
    f = [(i * q + j, i * q + (j + 1) % q, i * q + q + (j + 1) % q, i * q + q + j) for i in range(n - 1) for j in range(q)] + [tuple(range(q)), tuple(range((n - 1) * q, n * q))]
    b.c.add(k.fix(v, f), m, "trim")
    if plates:
        up, down = plates
        poly = [(z - chord * 0.62, y - down), (z + chord * 0.8, y - down * 0.7), (z + chord * 0.85, y + up), (z - chord * 0.35, y + up * 0.7)]
        b.c.add(prism(fillet([(*p, 0.4) for p in poly], 3), span - 0.05, span + 0.3), m, "trim", mirror=True)
    for x, z0, y0 in posts:
        b.c.add(k.fix(*prism([(z0 - 1.0, y0 - 0.6), (z0 + 1.0, y0 - 0.6), (z + chord * 0.25, y + 0.05), (z - chord * 0.2, y + 0.05)], x - 0.22, x + 0.22)), post_m or m, "trim", mirror=True)


def lip(b, x, z0, z1, y0, y1, m=BLACK, group=None, rear=False, bow=4.0):
    """A splitter (or a diffuser's floor) following the bumper's curve."""
    n, v = 9, []
    for i in range(n):
        q = -1 + 2 * i / (n - 1)
        d = bow * q * q * (-1 if rear else 1)
        e = z1 if abs(z1 - z0) > bow + 0.5 else z1 + d
        v += [(q * x, y0, z0 + d), (q * x, y1, z0 + d), (q * x, y1, e), (q * x, y0, e)]
    f = [(i * 4 + j, i * 4 + (j + 1) % 4, i * 4 + 4 + (j + 1) % 4, i * 4 + 4 + j) for i in range(n - 1) for j in range(4)] + [(0, 1, 2, 3), tuple(range(n * 4 - 4, n * 4))]
    b.c.add(k.fix(v, f), m, group or ("rear" if rear else "front"))


def fins(b, xs, z0, z1, y0, y1, m=BLACK, t=0.14):
    for x in xs:
        b.c.add(prism([(z0, y0 + 0.5), (z1 - 0.3, y0), (z1, y0 + 0.4), (z1 - 0.4, y1), (z0, y1)], x - t, x + t), m, "rear", mirror=x > 0)


def skirts(b, z0, z1, y0, y1, m=BLACK, out=0.5):
    x = b.on((z0 + z1) / 2, y1)
    b.c.add(box((x - 1.6, y0, z0), (x + out, y1, z1), 0.25), m, "body", mirror=True)


def stripe(b, x0, x1, m, zs=None):
    """A racing stripe over the whole car."""
    z0, z1 = zs or (b.zf + 1, b.zb - 1)
    on = lambda c, n: n.y > 0.12 and c.y > 7
    b.shell.only = b.paint
    b.shell.region([(x0, z0), (x1, z0), (x1, z1), (x0, z1)], "y", on, m)
    b.shell.only = None


def vent(b, poly, axis="y", where=top, m=BLACK, bars=3, depth=0.4):
    b.shell.region(poly, axis, where, DARK, depth)
    if k.LOD or not bars:
        return
    b.shell.only = DARK
    b0, b1 = min(p[1] for p in poly), max(p[1] for p in poly)
    a0, a1 = min(p[0] for p in poly), max(p[0] for p in poly)
    for i in range(1, bars + 1):
        y = b0 + (b1 - b0) * i / (bars + 1)
        b.shell.seam([(a0 - 0.1, y), (a1 + 0.1, y)], axis, where, m, 0.22)
    b.shell.only = None


def civic(b):
    s, sh = b.s, b.shell
    b.grille(fillet([(0, 2.6), (9.5, 2.6, 0.6), (8.6, 6.6, 0.6), (0, 6.9)], 3), "z", front, CARBON2, 0.7, cross=0.9)
    b.grille(fillet([(0, 7.6), (6.0, 7.7, 0.3), (5.6, 9.2, 0.4), (0, 9.4)], 3), "z", front, CARBON2, 0.55, cross=0.8, depth=0.4)
    b.grille(fillet([(10.4, 3.0, 0.4), (12.9, 3.4, 0.4), (12.6, 6.4, 0.5), (10.9, 5.8, 0.4)], 3), "z", front, BLACK, 0.8)
    lamp(b, fillet([(6.4, 8.0, 0.3), (13.9, 8.6, 0.4), (14.2, 10.6, 0.6), (7.4, 9.7, 0.3)], 3), front, [[(6.9, 9.4), (13.8, 10.2)]], [(8.6, 8.8, 0.38), (10.2, 8.95, 0.38), (11.8, 9.1, 0.38)])
    b.c.add(box((-0.75, 7.95, b.zf - 0.2), (0.75, 9.05, b.zf + 0.7), 0.1), mat("#d01818", 0.7), "front")
    lip(b, 13.2, b.zf - 1.0, b.zf + 5, 1.6, 2.1)
    lip(b, 13.0, b.zf - 1.05, b.zf + 0.4, 2.1, 2.3, mat("#d01818", 0.4))
    vent(b, fillet([(0, -30.0), (3.0, -30.0, 0.5), (2.4, -26.8, 0.4), (0, -26.8)], 3), bars=2, depth=0.6)
    sh.seam([(12.0, -34), (11.4, -28), (11.8, -17.5)], "y", top, GAP, 0.18)
    sh.seam([(4.6, -32), (6.0, -18)], "y", top, mat("#d9d9d6", 0.7), 0.35)
    doors(b, [(-13.6, 15.2), (-14.2, 9), (-13.2, 3), (3.2, 3), (4.2, 9), (4.0, 16)], [(4.0, 16), (4.2, 9), (3.4, 3), (13.8, 3), (16.6, 8), (18.6, 11.5), (19.5, 16.8)], [(-13.8, 11.9), (0, 12.5), (16, 13.0), (29, 13.4)])
    b.handle(1.2, 13.6)
    b.handle(16.4, 14.1)
    skirts(b, -13, 15, 1.7, 3.0)
    b.c.add(box((b.on(0, 2.6) - 0.6, 2.9, -13), (b.on(0, 2.6) + 0.45, 3.05, 15), 0.03), mat("#d01818", 0.4), "body", mirror=True)
    vent(b, fillet([(-13.0, 7.4, 0.4), (-11.4, 7.6, 0.4), (-11.0, 11.0, 0.4), (-12.6, 11.2, 0.4)], 3), "x", side, bars=3)
    b.mirrors(-12.2, 17.6, m=BLACK)
    lamp(b, fillet([(5.5, 13.2, 0.3), (13.9, 13.0, 0.5), (13.7, 15.4, 0.5), (5.5, 14.9, 0.3)], 3), back, [[(6, 14.4), (13.0, 14.7), (12.8, 13.5), (8, 13.6)]], light=RED, lens=DIMRED)
    sh.region([(0, 13.4), (5.5, 13.2), (5.5, 14.9), (0, 14.9)], "z", back, BLACK, 0.2)
    b.grille(fillet([(9.5, 4.0, 0.4), (13.2, 4.4, 0.4), (13.0, 7.4, 0.4), (10.6, 6.8, 0.4)], 3), "z", back, BLACK, 0.8)
    sh.region(fillet([(0, 2.4), (9.8, 2.4, 0.4), (8.0, 5.6, 0.5), (0, 5.8)], 3), "z", back, BLACK, 0.5)
    fins(b, (4.2, 6.4), b.zb - 4, b.zb + 0.5, 1.7, 4.2)
    for x, r in ((0, 1.0), (2.5, 1.25)):
        b.tip(x, 3.7, r, mirror=x > 0)
    plate(b, 10.4)
    wing(b, b.zb - 3.6, 22.4, 13.2, 5.4, BLACK, plates=(1.5, 2.6), posts=((7.2, b.zb - 4.2, 17.4),))


def mustang(b):
    s, sh = b.s, b.shell
    b.grille(fillet([(0, 5.6), (9.6, 5.8, 0.8), (10.4, 9.2, 0.8), (9.0, 10.6, 0.8), (0, 10.8)], 4), "z", front, CARBON2, 0.75, cross=1.2)
    b.grille(fillet([(0, 2.4), (8.4, 2.6, 0.4), (7.6, 4.6, 0.5), (0, 4.6)], 3), "z", front, BLACK, 0.6)
    b.grille(fillet([(9.4, 2.8, 0.4), (13.2, 3.4, 0.4), (13.2, 6.0, 0.6), (10.4, 5.2, 0.5)], 3), "z", front, BLACK, 0.8)
    lamp(b, fillet([(10.7, 7.4, 0.5), (14.3, 7.8, 0.4), (14.4, 10.4, 0.6), (10.2, 10.9, 0.5)], 3), front, [[(x, 8.1), (x - 0.25, 10.2)] for x in (11.6, 12.6, 13.6)], w=0.42)
    b.c.add(moved(box((-0.95, -0.35, -0.3), (0.95, 0.35, 0.25), 0.2), (0, 8.4, b.zf + 0.5), rz=0.15), CHROME, "front")
    lip(b, 13.4, b.zf - 0.6, b.zf + 5, 1.7, 2.3)
    for x in (4.6,):
        vent(b, fillet([(x - 1.5, -31.5, 0.4), (x + 1.7, -30.5, 0.4), (x + 1.4, -26.5, 0.4), (x - 1.3, -27, 0.4)], 3), bars=3, depth=0.5)
    stripe(b, 1.0, 3.4, mat("#101114", 0.6))
    sh.seam([(12.2, -35), (11.6, -28), (12.0, -13.5)], "y", top, GAP, 0.18)
    doors(b, [(-10.6, 15.6), (-11.2, 9), (-10.4, 3), (9.8, 3), (11.6, 9), (11.4, 16.4)], [(-31, 11.6), (-10, 11.9), (6, 11.2)], [(9, 12.4), (18, 14.0), (36, 14.4)])
    b.handle(8.4, 13.4)
    vent(b, fillet([(13.4, 9.6, 0.5), (15.4, 11.6, 0.5), (15.0, 13.6, 0.5), (13.0, 12.4, 0.5)], 3), "x", side, bars=0, depth=0.5)
    skirts(b, -15, 11, 1.7, 3.0)
    b.mirrors(-8.6, 17.8, m=BLACK)
    sh.region(fillet([(0, 11.2), (14.2, 11.2, 0.6), (14.4, 15.8, 0.8), (0, 16.4)], 3), "z", back, BLACK, 0.3)
    sh.only = BLACK
    for x in (7.0, 9.4, 11.8):
        sh.region(fillet([(x, 11.9, 0.2), (x + 1.5, 11.9, 0.2), (x + 1.7, 15.3, 0.2), (x + 0.2, 15.3, 0.2)], 3), "z", back, DIMRED)
    sh.only = DIMRED
    for x in (7.0, 9.4, 11.8):
        sh.region(fillet([(x + 0.35, 12.3, 0.2), (x + 1.15, 12.3, 0.2), (x + 1.35, 15.0, 0.2), (x + 0.55, 15.0, 0.2)], 3), "z", back, RED)
    sh.only = None
    c = lathe([(0.01, 0), (1.35, 0), (1.35, 0.35), (1.0, 0.45), (0.01, 0.4)], 20, "z")
    b.c.add(([(p[0], p[1] + 13.8, p[2] + b.zb - 0.5) for p in c[0]], c[1]), CHROME, "rear")
    sh.region(fillet([(0, 2.4), (13, 2.6, 0.5), (11.6, 5.4, 0.6), (0, 5.6)], 3), "z", back, BLACK, 0.45)
    fins(b, (0, 3.0, 6.0), b.zb - 4, b.zb + 0.2, 1.7, 4.2)
    for x in (8.2, 10.6):
        b.tip(x, 3.8, 1.0)
    plate(b, 8.2)
    y = at_y(b.f, b.zb - 2)
    wing(b, b.zb - 2.2, y + 0.55, 12.6, 3.6, mat("#101114", 0.6), thick=0.35, lip=0.45, posts=((9, b.zb - 2.4, y),))


def trans_am(b):
    s, sh = b.s, b.shell
    gold, amber = mat("#d8a62a", 0.7), mat("#e8701e", 0.5)
    for x0, x1 in ((1.1, 9.4),):  # the split grilles in the beak
        b.grille(fillet([(x0, 4.0, 0.4), (x1, 4.0, 0.4), (x1 - 0.4, 6.0, 0.4), (x0 + 0.1, 6.4, 0.4)], 3), "z", front, gold, 0.55, cross=1.1, w=0.14)
    lamp(b, fillet([(4.4, 7.0, 0.3), (13.2, 7.0, 0.4), (13.0, 9.7, 0.4), (4.8, 9.7, 0.3)], 3), front, lens=BLACK, depth=0.6)
    sh.only = BLACK
    for x in (5.1, 9.1):
        sh.region(fillet([(x, 7.4, 0.2), (x + 3.5, 7.4, 0.2), (x + 3.5, 9.4, 0.2), (x, 9.4, 0.2)], 3), "z", front, CHROME, 0.0)
    sh.only = CHROME
    for x in (5.35, 9.35):
        sh.region(fillet([(x, 7.65, 0.2), (x + 3.0, 7.65, 0.2), (x + 3.0, 9.15, 0.2), (x, 9.15, 0.2)], 3), "z", front, WARM)
    sh.only = None
    lip(b, 13.2, b.zf + 0.6, b.zf + 6, 1.5, 2.6)
    # the bird on the hood: feathers fanning out from its body, a head and a tail
    sh.only = b.paint
    for i, (angle, length) in enumerate(((28, 8.0), (47, 10.2), (66, 11.0), (85, 10.4), (104, 8.6))):
        for grow, m in ((1.0, gold), (0.5, amber)):
            left, right = [], []
            for t in (0.0, 0.3, 0.6, 0.85):
                q, d = math.radians(angle - 16 * t * t), 1.6 + length * (t * (0.7 + 0.3 * grow) + 0.1 * (1 - grow))
                x, z = d * math.sin(q), -28.0 - d * math.cos(q)
                w = (0.35 + 1.3 * t * (1.25 - t)) * grow
                left.append((x + w * math.cos(q), z + w * math.sin(q)))
                right.append((x - w * math.cos(q), z - w * math.sin(q)))
            q, d = math.radians(angle - 16), 1.6 + length * (0.7 + 0.3 * grow)
            sh.only = b.paint if m == gold else gold
            sh.region(left + [(d * math.sin(q), -28.0 - d * math.cos(q))] + right[::-1], "y", top, m)
    sh.only = b.paint
    sh.region(fillet([(0, -35.6), (0.9, -34.4, 0.5), (0.6, -32.4, 0.5), (1.3, -28.5, 1), (0.7, -25.5, 1), (2.6, -21.2), (1.1, -22.4), (0.5, -20.0), (0, -21.6)], 3), "y", top, gold)
    sh.only = None
    f = lambda x, y, z: rmax(outline(fillet([(-19.4, 9, 0), (-19.4, 15.0, 0.8), (-18.4, 16.0, 1.2), (-11.6, 15.4, 1.4), (-10.6, 13, 0.4), (-10.6, 9, 0)]))(z, y), np.abs(x) - 4.2 + 0.05 * (z + 19), 0.7)
    sc = Skin(f, (0, 11, -21), (5, 17, -9), 0.6, b.paint, keep=0.7)
    sc.region(fillet([(0, 13.9), (3.5, 13.9, 0.3), (3.3, 15.3, 0.4), (0, 15.4)], 3), "z", lambda c, n: n.z < -0.4, DARK, 0.6)
    b.c.skin(sc, group="hood")
    sh.seam([(12.2, -37), (11.8, -28), (12.2, -9.5)], "y", top, GAP, 0.18)
    doors(b, [(-7.4, 13.4), (-8.0, 8), (-7.2, 3), (9.8, 3), (10.8, 8), (10.6, 14)])
    sh.only = b.paint
    sh.seam([(-36, 11.2), (-10, 12.4), (24, 12.9), (37, 12.9)], "x", side, gold, 0.22)
    for i in range(3):
        sh.seam([(-14.4 + i * 1.1, 8.0), (-13.2 + i * 1.1, 11.0)], "x", side, gold, 0.24)
    sh.only = None
    b.handle(8.4, 11.6, CHROME)
    b.mirrors(-5.6, 15.4, m=b.paint, size=(1.4, 0.9, 1.4))
    sh.region(fillet([(0, 7.6), (14.0, 7.6, 0.5), (14.0, 12.0, 0.5), (0, 12.0)], 3), "z", back, BLACK, 0.4)
    sh.only = BLACK
    for y in (8.1, 9.4, 10.7):
        sh.region([(3.2, y), (13.4, y), (13.4, y + 0.85), (3.2, y + 0.85)], "z", back, RED if y != 9.4 else DIMRED)
    sh.only = None
    b.c.add(box((-0.9, 9.0, b.zb - 0.9), (0.9, 10.6, b.zb - 0.2), 0.2), gold, "rear")
    b.tip(10.4, 3.4, 0.85)
    b.tip(12.3, 3.4, 0.85)
    plate(b, 5.6)
    y = at_y(b.f, b.zb - 3)
    n, v = 9, []
    for i in range(n):  # the ducktail, its ends wrapped forwards
        q = -1 + 2 * i / (n - 1)
        x, e = 14.0 * q, 3.2 * abs(q) ** 3
        v += [(x, y - 0.6, b.zb - 5 - e), (x, y + 1.9 + 0.2 * abs(q), b.zb - 1.4 - e * 0.4), (x, y + 1.8, b.zb - 0.6 - e * 0.4), (x, y - 0.8, b.zb - 1.0 - e * 0.4)]
    f = [(i * 4 + j, i * 4 + (j + 1) % 4, i * 4 + 4 + (j + 1) % 4, i * 4 + 4 + j) for i in range(n - 1) for j in range(4)] + [(0, 1, 2, 3), tuple(range(n * 4 - 4, n * 4))]
    b.c.add(k.fix(v, f), b.paint, "trim")


def supra(b):
    s, sh = b.s, b.shell
    b.grille(fillet([(0.5, 2.2, 0.3), (6.6, 2.2, 0.5), (5.8, 6.2, 0.8), (0.5, 6.8, 0.3)], 3), "z", front, CARBON2, 0.6, cross=0.8)
    b.grille(fillet([(8.2, 2.4, 0.5), (13.0, 3.0, 0.5), (12.4, 6.6, 0.8), (9.4, 5.6, 0.7)], 3), "z", front, BLACK, 0.8)
    lamp(b, fillet([(7.4, 7.6, 0.4), (12.6, 8.0, 0.5), (14.6, 11.2, 0.8), (12.0, 10.6, 0.8), (8.4, 8.9, 0.5)], 3), front, [[(8.2, 8.3), (11.6, 9.6), (13.8, 10.7)]], [(9.3, 8.2, 0.33), (10.6, 8.5, 0.33), (11.9, 8.8, 0.33)])
    z = b.zf + 2.4  # the badge lies on the nose
    slope = math.atan2(at_y(b.f, z + 0.6) - at_y(b.f, z - 0.6), 1.2)
    b.c.add(moved(disc(0.7, 0.3, 18), (0, at_y(b.f, z) + 0.02, z), rx=slope - math.pi / 2), CHROME, "front")
    lip(b, 13.0, b.zf - 0.7, b.zf + 5, 1.2, 1.7)
    vent(b, fillet([(5.2, -27.5, 0.5), (7.6, -26.0, 0.5), (7.2, -21.8, 0.4), (5.6, -22.5, 0.4)], 3), bars=2, depth=0.5)
    sh.seam([(12.2, -30), (11.0, -22), (11.8, -8)], "y", top, GAP, 0.18)
    sh.seam([(2.4, -31), (4.4, -18), (5.2, -9)], "y", top, mat(s.get("line", "#a81018"), 0.75), 0.3)
    doors(b, [(-4.6, 13.6), (-5.4, 8), (-4.4, 2.8), (11.4, 2.8), (13.6, 8), (13.8, 15.0)], [(-12, 10.4), (2, 9.6), (12, 11.0), (17, 13.6)], [(-8, 4.6), (4, 5.4), (13, 5.2)])
    b.handle(11.0, 12.6)
    vent(b, fillet([(11.4, 6.4, 0.5), (14.8, 9.4, 0.6), (14.6, 11.4, 0.6), (12.4, 9.4, 0.5)], 3), "x", side, bars=0, depth=0.6)
    vent(b, fillet([(-12.6, 8.8, 0.4), (-9.6, 9.6, 0.4), (-9.6, 10.6, 0.3), (-12.4, 10.6, 0.3)], 3), "x", side, bars=0, depth=0.4)
    skirts(b, -11, 13, 1.2, 2.5)
    b.mirrors(-3.2, 15.8, m=BLACK)
    lamp(b, fillet([(7.6, 12.6, 0.4), (14.0, 11.2, 0.5), (14.4, 13.4, 0.8), (8.0, 14.4, 0.5)], 3), back, [[(8.2, 13.7), (13.6, 12.8), (13.2, 11.8), (9.6, 12.7)]], light=RED, lens=DIMRED)
    sh.region(fillet([(0, 2.4), (12.2, 2.6, 0.5), (10.4, 5.8, 0.8), (0, 6.2)], 3), "z", back, BLACK, 0.5)
    fins(b, (1.6, 6.6), b.zb - 4, b.zb + 0.2, 1.4, 4.4)
    sh.region([(0, 4.4), (0.7, 4.4), (0.4, 5.5), (0, 5.5)], "z", back, RED)
    b.tip(4.2, 3.8, 1.25)
    b.grille(fillet([(11.2, 6.2, 0.4), (13.8, 5.6, 0.4), (13.9, 9.4, 0.5), (12.6, 9.0, 0.4)], 3), "z", back, BLACK, 0.9)
    plate(b, 9.2)
    y = at_y(b.f, b.zb - 2)
    wing(b, b.zb - 1.9, y + 0.15, 11.6, 3.2, CARBON, thick=0.4, lip=0.7)


def cybertruck(b):
    s, sh = b.s, b.shell
    clad = mat("#1c1d20", 0.15)
    line_ = mat("#7e848a", 0.8)
    sh.region([(0, 15.9), (16.2, 15.9), (16.2, 16.6), (0, 16.6)], "z", front, LED)
    sh.region([(0, 4.6), (16.2, 4.6), (16.2, 9.4), (0, 9.4)], "z", front, clad, -0.3)
    lamp(b, [(9.0, 7.4), (14.2, 7.4), (14.2, 8.7), (9.0, 8.7)], front, [], [(10.2, 8.05, 0.42), (11.6, 8.05, 0.42), (13.0, 8.05, 0.42)])
    sh.seam([(0, 12.6), (16.2, 12.6)], "z", front, GAP, 0.16)
    sh.seam([(13.8, -44), (13.0, -25)], "y", top, GAP, 0.18)
    sh.seam([(0, -26.0), (13.2, -26.0)], "y", top, GAP, 0.18)
    for axle in (s["axle_f"], s["axle_b"]):  # angular flares
        out, inn = [(axle + a, y) for a, y in s["arch"]], None
        big = [(axle - 13.0, 5.0), (axle - 12.0, 9.5), (axle - 7.2, 17.0), (axle + 7.2, 17.0), (axle + 12.0, 9.5), (axle + 13.0, 5.0)]
        sh.region(big, "x", side, clad, -0.5)
    sh.region([(-15.8, 5.0), (15.8, 5.0), (15.8, 7.4), (-15.8, 7.4)], "x", side, clad, -0.4)
    doors(b, [(-15.4, 7.6), (-16.2, 12), (-15.6, 20.0)], [(-0.4, 7.6), (-0.4, 21.6)], [(15.2, 7.6), (13.4, 12.6), (13.8, 23.2)], [(-44, 12.8), (45, 12.8)])
    b.door = [(-15.6, 20.0), (-16.2, 12), (-15.4, 7.6), (-0.4, 7.6), (-0.4, 21.6)]
    b.c.add(box((b.on(-3, 19) - 0.3, 18.6, -3.6), (b.on(-3, 19) + 0.12, 19.0, -1.6), 0.05), BLACK, "door_r", mirror=True)
    b.c.add(box((b.on(11, 20.4) - 0.3, 20.2, 9.8), (b.on(11, 20.4) + 0.12, 20.6, 11.8), 0.05), BLACK, "body", mirror=True)
    b.mirrors(-17.4, 20.2, m=clad, size=(1.5, 1.2, 0.9), out=2.4)
    n = 14
    for i in range(1, n):  # the shutter over the bed
        z = 18.4 + i * (43.6 - 18.4) / n
        sh.seam([(0, z), (12.4 - 0.05 * i, z)], "y", top, mat("#3a3d42", 0.3), 0.3)
    sh.seam([(12.6, 18.4), (11.8, 44)], "y", top, GAP, 0.2)
    sh.region([(0, 19.6), (16.2, 18.6), (16.2, 19.4), (0, 20.4)], "z", back, RED)
    sh.region([(0, 4.6), (16.2, 4.6), (16.2, 9.0), (0, 9.0)], "z", back, clad, -0.3)
    sh.seam([(12.6, 9.0), (12.6, 18.6)], "z", back, GAP, 0.2)
    sh.seam([(0, 9.3), (12.6, 9.3)], "z", back, GAP, 0.2)
    plate(b, 7.0)


def maybach(b):
    s, sh = b.s, b.shell
    zf = b.zf
    f = fillet([(0, 5.6), (5.0, 5.6, 0.8), (5.8, 9, 3), (5.2, 13.6, 1.2), (0, 14.2)], 4)
    sh.region(f, "z", front, CHROME, -0.35)
    sh.only = CHROME
    sh.region(fillet([(0, 6.2), (4.5, 6.2, 0.6), (5.2, 9, 3), (4.6, 13.0, 1.0), (0, 13.5)], 4), "z", front, DARK, 0.5)
    sh.only = DARK
    for i in range(0, 9):
        x = 0.28 + i * 0.58
        sh.seam([(x, 6.0), (x, 13.6)], "z", front, CHROME, 0.2)
    sh.only = None
    lamp(b, fillet([(7.4, 9.6, 0.6), (13.6, 10.2, 0.6), (14.4, 13.6, 1.0), (8.0, 13.2, 0.8)], 4), front, [[(8.2, 12.6), (13.8, 13.0)], [(8.0, 10.4), (9.0, 11.6)], [(10.4, 10.6), (11.4, 11.8)]], [(9.4, 11.0, 0.42), (11.8, 11.3, 0.42)])
    b.grille(fillet([(6.6, 3.2, 0.5), (13.2, 3.8, 0.6), (12.8, 7.2, 0.8), (7.2, 6.4, 0.6)], 3), "z", front, CHROME, 0.75)
    b.grille(fillet([(0, 2.9), (5.6, 2.9, 0.3), (5.2, 4.5, 0.3), (0, 4.5)], 3), "z", front, CHROME, 0.5)
    b.c.add(tube([(0, at_y(b.f, zf + 4) - 0.2, zf + 4), (0, at_y(b.f, zf + 4) + 0.7, zf + 4)], 0.1, 6), CHROME, "trim")
    star = [(0.75 * (1 if i % 2 == 0 else 0.22) * math.sin(math.pi * i / 3), 0.75 * (1 if i % 2 == 0 else 0.22) * math.cos(math.pi * i / 3)) for i in range(6)]
    sy = at_y(b.f, zf + 4) + 1.4
    b.c.add(([(a, c + sy, d + zf + 4) for a, c, d in prism(star, -0.07, 0.07, "z")[0]], prism(star, -0.07, 0.07, "z")[1]), CHROME, "trim")
    b.c.add(([(a, c + sy, d + zf + 4) for a, c, d in lathe([(0.7, -0.07), (0.82, -0.07), (0.82, 0.07), (0.7, 0.07)], 20, "z")[0]], lathe([(0.7, -0.07), (0.82, -0.07), (0.82, 0.07), (0.7, 0.07)], 20, "z")[1]), CHROME, "trim")
    sh.seam([(0, zf + 6), (0.01, -18)], "y", top, CHROME, 0.3)
    sh.seam([(12.6, -40), (11.8, -30), (12.4, -17.5)], "y", top, GAP, 0.18)
    sh.seam([(5.4, -39), (6.4, -18)], "y", top, mat("#8f9399", 0.85), 0.25)
    sh.seam([(-41, 13.95), (42, 13.95)], "x", side, CHROME, 0.3)
    doors(b, [(-14.2, 16.4), (-14.8, 10), (-13.8, 3.4), (3.0, 3.4), (3.4, 10), (3.2, 17)], [(3.2, 17), (3.4, 10), (3.2, 3.4), (16.4, 3.4), (18.8, 8), (20.6, 12), (21.0, 17.4)], )
    sh.seam([(-36, 5.0), (40, 5.2)], "x", side, CHROME, 0.3)
    b.handle(0.8, 12.9, CHROME, flush=False)
    b.handle(18.2, 12.9, CHROME, flush=False)
    vent(b, fillet([(-17.2, 9.4, 0.3), (-15.6, 9.6, 0.3), (-15.8, 11.6, 0.3), (-17.2, 11.4, 0.3)], 3), "x", side, m=CHROME, bars=2)
    b.mirrors(-13.4, 18.6, m=mat(s["tone"][1], 0.85))
    lamp(b, fillet([(5.8, 12.4, 0.5), (14.0, 11.2, 0.6), (14.4, 13.8, 0.8), (6.2, 14.6, 0.5)], 3), back, [[(6.6, 14.0), (13.6, 13.3), (13.4, 12.0)], [(7.4, 13.2), (12.6, 12.6)]], light=RED, lens=DIMRED)
    sh.seam([(0, 14.9), (6.2, 14.8)], "z", back, CHROME, 0.35)
    sh.region(fillet([(6.6, 3.4, 0.5), (12.6, 3.4, 0.6), (12.2, 5.4, 0.6), (7.0, 5.4, 0.5)], 3), "z", back, CHROME, -0.2)
    sh.only = CHROME
    sh.region(fillet([(7.1, 3.8, 0.4), (12.1, 3.8, 0.4), (11.8, 5.0, 0.4), (7.4, 5.0, 0.4)], 3), "z", back, DARK, 0.4)
    sh.only = None
    sh.seam([(0, 6.4), (13.8, 6.6)], "z", back, CHROME, 0.25)
    plate(b, 9.4)


def jesko(b):
    s, sh = b.s, b.shell
    lime = mat("#a6d92a", 0.5)
    b.grille(fillet([(0, 2.0), (6.4, 2.0, 0.5), (5.4, 4.6, 0.8), (0, 4.9)], 3), "z", front, CARBON2, 0.6, cross=1.0)
    b.grille(fillet([(8.4, 1.9, 0.4), (14.0, 2.3, 0.5), (13.6, 4.2, 0.6), (9.0, 4.0, 0.5)], 3), "z", front, CARBON2, 0.7)
    lamp(b, fillet([(8.6, 5.4, 0.5), (14.0, 5.6, 0.5), (15.2, 9.6, 1), (12.2, 9.0, 0.8)], 3), front, [[(9.6, 6.0), (13.4, 6.3), (14.5, 9.0)]], [(11.4, 7.0, 0.35), (12.6, 7.8, 0.35)])
    lip(b, 14.6, b.zf - 1.4, b.zf + 7, 0.7, 1.2, CARBON)
    for y, x0 in ((2.6, 13.4), (4.4, 13.9)):
        b.c.add(moved(box((-0.2, -0.08, -1.6), (1.6, 0.08, 1.4), 0.05), (x0, y, b.zf + 6.4), rz=0.2, rx=-0.15), CARBON, "front", mirror=True)
    vent(b, fillet([(0, -31.5), (4.6, -30.5, 0.6), (3.6, -26.0, 0.8), (0, -25.4)], 3), bars=0, depth=1.0)
    vent(b, fillet([(11.4, -25.0, 0.4), (14.2, -25.0, 0.4), (14.2, -17.6, 0.4), (11.4, -17.6, 0.4)], 3), m=CARBON, bars=5, depth=0.5)
    sh.region(fillet([(0, -20.5), (3.2, -20.5, 0.6), (4.6, -13.5, 0.5), (0, -13.8)], 3), "y", top, CARBON)
    doors(b, [(-13.0, 11.6), (-13.4, 7), (-10.6, 3.2), (6.6, 3.2), (9.0, 7.4), (10.6, 12.0)], [(-14, 9.0), (0, 8.0), (9, 8.8)])
    vent(b, fillet([(8.8, 4.4, 0.8), (14.6, 5.2, 0.8), (15.0, 10.4, 1), (11.2, 10.6, 1)], 3), "x", side, bars=0, depth=1.1)
    sh.region([(-14.4, 1.2), (14.8, 1.2), (14.8, 3.0), (-14.4, 3.0)], "x", side, CARBON)
    sh.seam([(-14.4, 3.1), (14.8, 3.1)], "x", side, lime, 0.25)
    b.c.add(box((b.on(0, 2) - 1, 0.7, -14), (b.on(0, 2) + 1.0, 1.1, 14.6), 0.08), CARBON, "body", mirror=True)
    b.mirrors(-11.4, 14.8, m=CARBON, size=(1.6, 0.75, 1.0), out=3.0)
    sh.region(fillet([(0, 12.0), (6.4, 12.4, 0.8), (4.0, 27, 2), (2.0, 34, 1), (0, 34)], 3), "y", lambda c, n: n.y > 0.3 and c.z > 11.5, CARBON)
    for i in range(5):
        vent(b, fillet([(0.9, 15.2 + i * 2.6, 0.2), (4.6 - i * 0.35, 14.6 + i * 2.6, 0.2), (4.5 - i * 0.35, 15.6 + i * 2.6, 0.2), (0.9, 16.4 + i * 2.6, 0.2)], 2), where=lambda c, n: n.y > 0.3, bars=0, depth=0.4)
    sh.region(fillet([(0, 5.6), (13.8, 6.0, 0.8), (14.4, 10.8, 0.8), (0, 11.2)], 3), "z", back, DARK, 0.6)
    sh.only = DARK
    for x in (8.4, 11.6):
        ring = lambda q: [(x + q * math.cos(a), 8.6 + q * math.sin(a)) for a in np.linspace(0, 2 * math.pi, 17)[:-1]]
        sh.region(ring(1.25), "z", back, RED)
        sh.only = RED
        sh.region(ring(0.75), "z", back, DIMRED)
        sh.only = DARK
    sh.only = None
    lip(b, 13.4, b.zb + 0.3, b.zb - 7, 0.9, 1.4, CARBON, rear=True, bow=3)
    fins(b, (2.6, 5.2, 7.8, 10.4), b.zb - 6, b.zb + 0.6, 1.0, 5.0, CARBON)
    b.tip(0, 8.0, 1.7, mirror=False, squash=1.15)
    wing(b, b.zb - 4.4, 20.4, 14.6, 5.8, CARBON, thick=0.5, plates=(1.2, 4.0), tilt_tip=-0.6)
    for x in (6.6,):  # the boomerang uprights hold it from above
        pts = [(x, at_y(b.f, b.zb - 13, x) - 0.5, b.zb - 13), (x, 18.6, b.zb - 11.4), (x, 22.6, b.zb - 7.6), (x, 22.9, b.zb - 5.2), (x, 21.0, b.zb - 4.2)]
        for i in range(4):
            a, e = pts[i], pts[i + 1]
            b.c.add(tube([a, e], [0.55 - i * 0.07, 0.48 - i * 0.07], 6), CARBON, "trim", mirror=True)
    b.c.add(prism(fillet([(6, 13.8, 0.2), (b.zb - 6, 13.2, 0.2), (b.zb - 8, 17.4, 1.5), (14, 19.2, 1.5)], 4), -0.16, 0.16), CARBON, "trim")


def revuelto(b):
    s, sh = b.s, b.shell
    b.grille([(3.2, 1.9), (8.6, 1.7), (13.4, 2.4), (12.4, 4.6), (7.4, 4.1)], "z", front, CARBON2, 0.7, cross=1.2)
    sh.region([(0, 1.8), (2.6, 1.8), (1.8, 3.4), (0, 3.5)], "z", front, DARK, 0.4)
    lip(b, 14.0, b.zf - 0.9, b.zf + 6, 0.8, 1.3, CARBON, bow=5)
    lens = [(7.0, -34.6), (13.2, -31.2), (14.8, -25.4), (12.0, -26.8), (8.6, -31.0)]
    sh.region(lens, "y", lambda c, n: n.y > 0.1 and c.z < -20, LENS, 0.3)
    sh.only = LENS
    for pts in ([(11.2, -29.6), (13.6, -27.2)], [(11.2, -29.6), (8.4, -32.6)], [(11.2, -29.6), (12.9, -31.2)]):  # the Y
        sh.seam(pts, "y", lambda c, n: n.y > 0.1 and c.z < -20, LED, 0.55)
    sh.only = None
    vent(b, [(3.0, -30.5), (5.4, -29.0), (5.8, -23.0), (3.6, -24.8)], bars=0, depth=0.8)
    sh.seam([(2.2, -37), (2.8, -30), (5.2, -18)], "y", top, mat("#5f9d1f", 0.7), 0.3)
    sh.seam([(12.0, -24), (11.0, -19.0), (0, -20.4)], "y", top, GAP, 0.18)
    doors(b, [(-15.6, 11.2), (-16.0, 7), (-13.0, 3.0), (4.0, 3.0), (7.6, 8.4), (8.6, 14.0)], [(-15, 8.6), (-4, 6.6), (6, 7.6)], [(-14, 4.6), (4, 5.4)])
    vent(b, [(6.4, 4.2), (14.6, 3.8), (15.4, 8.4), (12.8, 12.4), (9.0, 9.4)], "x", side, bars=0, depth=1.3)
    sh.region([(-14.6, 1.2), (15.0, 1.2), (15.0, 3.0), (-14.6, 2.6)], "x", side, CARBON)
    b.c.add(prism([(-14, 0.8), (15, 0.8), (14, 2.2), (4, 1.5), (-13, 1.2)], b.on(0, 2) - 0.6, b.on(0, 2) + 0.7), CARBON, "body", mirror=True)
    b.mirrors(-14.2, 14.4, m=BLACK, size=(1.7, 0.8, 1.0), out=3.0)
    sh.region([(0, 9.8), (7.4, 9.8), (8.6, 14), (6.4, 34), (0, 36)], "y", lambda c, n: n.y > 0.3 and c.z > 9.4, BLACK)
    for i in range(5):  # louvres over the V12
        z = 12 + i * 3.6
        vent(b, [(0.0, z), (6.4 - i * 0.2, z + 1.2), (6.3 - i * 0.2, z + 2.6), (0.0, z + 1.4)], where=lambda c, n: n.y > 0.3, bars=0, depth=0.5)
    sh.region([(0, 6.4), (14.0, 6.2), (15.0, 11.4), (0, 12.4)], "z", back, DARK, 0.5)
    sh.only = DARK
    for pts in ([(9.6, 9.0), (13.8, 10.8)], [(9.6, 9.0), (6.8, 10.8)], [(9.6, 9.0), (10.2, 6.8)]):
        sh.seam(pts, "z", back, RED, 0.6)
    sh.only = None
    hexa = lambda r: [(r * math.cos(a), r * math.sin(a)) for a in np.linspace(math.pi / 6, 2 * math.pi + math.pi / 6, 7)[:-1]]
    for r, z0, z1, m in ((2.0, -1.5, 0.9, STEEL), (1.6, 0.5, 0.95, DARK), (1.1, 0.6, 1.0, mat("#ff7a1c", 0, True))):
        p = prism(hexa(r), z0, z1, "z")
        b.c.add(([(a + 2.4, c + 9.4, d + b.zb) for a, c, d in p[0]], p[1]), m, "rear", mirror=True)
    lip(b, 13.6, b.zb + 0.4, b.zb - 7, 0.9, 1.4, CARBON, rear=True, bow=3)
    fins(b, (2.2, 5.0, 7.8, 10.6), b.zb - 6, b.zb + 0.8, 1.0, 5.6, CARBON)
    y = at_y(b.f, b.zb - 3)
    wing(b, b.zb - 3.2, y + 1.6, 12.8, 4.4, CARBON, thick=0.4, lip=0.4, posts=((7.6, b.zb - 4.2, y),))


def rtx(b):
    """The car that takes players home from the other dimensions: the Supra's body as a graphics card, black with green light."""
    s, sh = b.s, b.shell
    green, fan, deep = mat("#76ff2a", 0, True), mat("#24262b", 0.5), mat("#0a0b0d", 0.2)
    supra(b)
    for p in ([(12.2, -29.5), (10.8, -21), (11.4, -9)], [(3.4, 18.5), (3.0, 29)]):  # strips of light along its edges
        sh.seam(p, "y", top, green, 0.32)
    sh.seam([(-12.0, 4.0), (0, 3.6), (13.0, 4.2)], "x", side, green, 0.4)
    sh.seam([(-17, 11.6), (-4, 10.4), (10, 11.4)], "x", side, green, 0.26)
    for z, x in ((-23.6, 0), (-14.6, 0)):  # two fans let into the hood
        y = at_y(b.f, z, x)
        lean = math.atan2(at_y(b.f, z + 1.5) - at_y(b.f, z - 1.5), 3)
        put = lambda shape: moved(shape, (x, y + 0.12, z), rx=-lean)
        b.c.add(put(lathe([(3.5, -0.3), (4.0, -0.3), (4.0, 0.25), (3.7, 0.4), (3.5, 0.25)], 28, "y")), fan, "hood")
        b.c.add(put(lathe([(3.22, 0.0), (3.5, 0.0), (3.5, 0.2), (3.22, 0.2)], 28, "y")), green, "hood")
        b.c.add(put(disc(3.4, 0.1, 28, "y")), deep, "hood")
        b.c.add(put(disc(1.05, 0.7, 18, "y")), fan, "hood")
        for i in range(9):
            a = i * 2 * math.pi / 9
            blade = tube([(math.cos(a) * 0.9, 0.12, math.sin(a) * 0.9), (math.cos(a + 0.35) * 2.0, 0.2, math.sin(a + 0.35) * 2.0), (math.cos(a + 0.9) * 3.1, 0.12, math.sin(a + 0.9) * 3.1)], [0.22, 0.34, 0.3], 6)
            b.c.add(put(blade), fan, "hood")
    # RTX on the plate, in light
    z = max(b.tail_at(0, 8.5), b.tail_at(0, 9.2), b.tail_at(0, 9.9)) + 0.42
    b.c.add(box((-2.6, 8.42, z - 0.2), (2.6, 10.0, z - 0.04), 0.05), deep, "rear")
    for x0, lines in ((-1.75, [((0, 0), (0, 1)), ((0, 1), (0.8, 1)), ((0.8, 1), (0.8, 0.5)), ((0.8, 0.5), (0, 0.5)), ((0.35, 0.5), (0.8, 0))]), (-0.45, [((0, 1), (0.9, 1)), ((0.45, 1), (0.45, 0))]), (0.85, [((0, 0), (0.85, 1)), ((0, 1), (0.85, 0))])):
        for (x1, y1), (x2, y2) in lines:
            b.c.add(tube([(x0 + x1, 8.72 + y1, z), (x0 + x2, 8.72 + y2, z)], 0.11, 6), green, "rear")


FLARE = (0.35, 2.0, 2.0)
CARS = {
    "civic_type_r": (civic, dict(
        hood=(-31.4, -17.0, [(12.0, -34), (11.4, -28), (11.8, -17.5)]), trunk=(30.6, 35.6, [(11.5, 30), (11.0, 36)], True), engine="hood",
        hw=15, axle_f=-21, axle_b=23, r=5.5, ww=4.5, floor=2.5, nose=-31.5, tail=32,
        lower=[(-36, 2, 1), (-37.6, 4.5, 2), (-37.2, 9, 2), (-34.6, 11.8, 3), (-26, 13.4, 10), (-15, 15, 10), (12, 16.2, 30), (30, 17.2, 6), (36.2, 17, 2), (37.4, 15, 1.5), (36.6, 9, 2), (37.4, 6, 1.5), (35.5, 2.2, 1.5)],
        green=[(-19, 13, 0), (-1.5, 24.2, 7), (7, 25.2, 20), (17, 24.6, 14), (29, 18.6, 5), (34.5, 16.6, 1), (34, 10, 0), (-19, 10, 0)],
        sec=[(2, -1.0), (5, -0.2), (9, 0), (13, -0.3), (16, -0.9), (18, -1.6)], gw=[(12, 13.6), (16, 13.2), (20, 12.2), (25, 10.9)], gplan=[(-19, 0), (12, 0), (34, -1.6)],
        flare_f=(0.4, 2.2, 2.2), flare_b=(0.5, 2.4, 2.4), sill=(3.2, BLACK), screen=(-15.6, 15.7, -2.6, 23.4), rear=(29.4, 18.6, 19.2, 23.6), privacy=6,
        windows=[[(-13.6, 16.6, 0.4), (-2.8, 22.0, 1.4), (4.2, 22.8, 0.4), (4.2, 16.9, 0.4)], [(5.4, 16.9, 0.4), (5.4, 22.8, 0.4), (14.6, 22.5, 2.2), (20.6, 19.6, 1.0), (21.4, 17.6, 0.6)]],
        cabin_end=30.5, door=(-13.6, 4), seats=[(-5.5, 3, 3), (5.5, 3, 3)], rear_seats=[(-5.5, 3, 12), (5.5, 3, 12)], shelf=(20.5, 15.5), gears="manual",
        paint="#f3f3f0", rim="#1b1c20", cap="#c81e1e", wheel="multi", caliper="#d01818",
        inside=dict(main="#1d1e22", accent="#b3151c", stitch="#e2383c", seat="bucket", pattern="rows", groove="#7d0c12", dash="honey", screens="tablet", glow="#ff3b30", strip="#8f949c", carpet="#9c1218", knob="#d8dbe0", badge="#d01818", wheel="flat", rim="#1a1a1d"))),
    "mustang": (mustang, dict(
        hood=(-32.9, -13.3, [(12.2, -35), (11.6, -28), (12.0, -13.5)]), trunk=(32.6, 36.2, [(11.8, 32), (11.4, 38)], True), engine="hood",
        hw=15, axle_f=-24, axle_b=20, r=5.5, ww=5, floor=2.5, nose=-33, tail=34,
        lower=[(-36.5, 2.2, 1), (-38.8, 5.4, 2), (-38.8, 10.8, 1.4), (-35.6, 13.0, 3), (-26, 14.2, 12), (-12, 15.4, 12), (10, 16, 30), (28, 17.4, 14), (37.6, 18.4, 1.0), (39.2, 16.6, 1), (37.8, 9, 2), (38.8, 5.4, 1.5), (36.5, 2.2, 1.5)],
        green=[(-15.5, 13, 0), (2.5, 24.2, 8), (9, 25.1, 20), (17.5, 24.6, 16), (35, 17.4, 8), (36, 11, 0), (-15.5, 11, 0)],
        sec=[(2, -1.2), (5, -0.3), (9, 0), (12.5, 0.1), (15, -0.6), (18, -1.6)], gw=[(12, 13.4), (16, 13.0), (20, 11.8), (25, 10.4)], gplan=[(-16, 0), (14, 0), (36, -2.4)],
        plan=[(-12, 0), (4, -0.5), (16, 0.3)], flare_f=(0.4, 2.2, 2.4), flare_b=(0.9, 2.8, 3.0), sill=(2.9, BLACK), screen=(-11.8, 15.9, 1.4, 23.2), rear=(31.4, 19.3, 20.0, 23.4),
        windows=[[(-9.4, 16.8, 0.4), (1.8, 21.8, 1.6), (11.0, 22.6, 0.5), (11.0, 17.1, 0.4)], [(12.2, 17.2, 0.4), (12.2, 22.6, 0.4), (16.4, 22.0, 1.0), (21.0, 18.8, 0.6)]],
        cabin_end=33, door=(-10.6, 11), seats=[(-5.5, 3, 6), (5.5, 3, 6)], rear_seats=[(-5.5, 3, 14), (5.5, 3, 14)], shelf=(22.5, 16.0), gears="manual",
        paint="#1673d6", rim="#202125", cap="#c9ccd2", wheel="y5", caliper="#f2c21a",
        inside=dict(main="#1b1c20", accent="#2b2e35", stitch="#4fa3ff", seat="sport", pattern="rows", dash="wide", screens="twin", glow="#2f8dff", strip="#a5abb4", knob="#eef0f2", badge="#d3d7de", wheel="flat"))),
    "trans_am": (trans_am, dict(
        hood=(-34.4, -8.5, [(12.2, -37), (11.8, -28), (12.2, -9.5)]), trunk=(31.1, 37.4, [(12.2, 31), (12.0, 38)], True), engine="hood",
        hw=15, axle_f=-25, axle_b=19, r=5.5, ww=4.5, floor=2.5, nose=-34.5, tail=35,
        lower=[(-37.5, 2.6, 1.5), (-39.4, 5.2, 1.5), (-40.2, 8.6, 1.0), (-37.6, 10.8, 2), (-28, 12.4, 12), (-8, 13.6, 14), (24, 14.4, 30), (38.2, 14.6, 1.2), (40.2, 13.0, 0.8), (39.6, 7, 1.5), (38, 3.4, 1.5), (34, 2.4, 1.5)],
        green=[(-10.8, 11, 0), (3.0, 23.7, 5), (10, 24.8, 20), (20.5, 24.4, 7), (32, 14.0, 4), (32.5, 9, 0), (-10.8, 9, 0)],
        sec=[(2, -1.8), (5, -0.6), (9, 0.1), (12, 0.0), (14, -0.8), (16, -1.6)], gw=[(10, 13.6), (14, 13.0), (19, 11.9), (24, 11.0)], gplan=[(-11, 0), (18, 0), (33, -1.4)],
        plan=[(-20, 0.2), (0, -0.7), (14, 0.2)], crown=0.6, flare_f=(0.4, 2.0, 2.2), flare_b=(0.6, 2.2, 2.6), sill=(2.8, BLACK), screen=(-7.0, 14.6, 2.6, 22.2), rear=(30.0, 15.4, 22.0, 22.4),
        roof_glass=[fillet([(1.4, 4.6, 0.6), (8.6, 5.4, 0.8), (8.6, 13.0, 0.8), (1.4, 13.4, 0.6)], 3)],
        windows=[[(-5.8, 14.8, 0.4), (3.4, 21.4, 1.4), (11.6, 21.8, 0.5), (11.6, 15.0, 0.4)], [(13.0, 15.0, 0.4), (13.0, 21.8, 0.4), (18.6, 21.4, 1.4), (22.8, 17.4, 0.6), (21.6, 15.2, 0.4)]],
        cabin_end=31, door=(-7.4, 10.4), seats=[(-5.5, 2.5, 7), (5.5, 2.5, 7)], rear_seats=[(-5.5, 2.5, 16), (5.5, 2.5, 16)], shelf=(24.0, 13.0), gears="manual",
        paint="#111215", rim="#d8a62a", cap="#111215", wheel="snow", caliper="#4a4c52", gloss=0.95,
        inside=dict(main="#6b3f22", accent="#8a5732", stitch="#d9b27a", seat="classic", pattern="flutes", groove="#4a2a15", dash="round", screens="classic", glow="#ffb347", strip="#a9adb4", strip_gloss=0.7, strip_glow=False, soft="#1e1a18", carpet="#3b2415", roof="#c9b08c", knob="#141416", wheel="thin", metal="#c9ccd2", badge="#d8a62a", paddles=False, rim="#141416", crest=False))),
    "gr_supra": (supra, dict(
        hood=(-29.4, -7.6, [(12.2, -30), (11.0, -22), (11.8, -8)]), trunk=(29.2, 33.4, [(10.6, 29), (10.2, 34)], True), engine="hood",
        hw=15, axle_f=-19, axle_b=21, r=5.5, ww=5, floor=2, nose=-29.5, tail=30.5,
        lower=[(-32.5, 1.6, 1), (-35.2, 4.2, 2), (-34.8, 7.6, 3), (-29, 10.8, 8), (-17, 12.8, 12), (-6, 13.6, 14), (10, 14.4, 24), (22, 16.4, 14), (32, 17.8, 1.5), (35.4, 16.6, 0.8), (33.8, 10, 3), (34.6, 5, 1.5), (32, 1.8, 1)],
        green=[(-9.5, 11.6, 0), (4.6, 23.8, 7), (11, 24.7, 20), (17.5, 23.7, 14), (31, 16.0, 8), (31.5, 10, 0), (-9.5, 10, 0)], bubble=0.7,
        sec=[(1.5, -1.0), (4, -0.4), (8, -0.2), (11, 0.1), (14, -0.6), (17, -1.4)], gw=[(11, 13.0), (14, 12.6), (18.5, 11.4), (24, 10.7)], gplan=[(-10, 0), (12, 0), (31, -3.4)],
        plan=[(-10, 0.2), (3, -1.1), (14, 0.2)], flare_f=(0.5, 2.6, 3.0), flare_b=(1.3, 3.2, 3.6), sill=(2.4, BLACK), screen=(-6.2, 14.3, 4.4, 22.6), rear=(28.0, 17.6, 18.8, 22.2),
        windows=[[(-3.6, 15.2, 0.4), (4.8, 21.0, 1.6), (12.6, 21.9, 2.0), (18.4, 19.4, 0.8), (17.0, 16.4, 0.5)]],
        cabin_end=27, door=(-4.6, 13.6), seats=[(-5.5, 2.5, 9), (5.5, 2.5, 9)], shelf=(17.5, 14.5),
        paint="#c4121b", rim="#1d1e22", cap="#c9ccd2", wheel="twin5", caliper="#1c1d21",
        inside=dict(main="#1a1b1f", accent="#a5121a", stitch="#e7e7e7", seat="sport", pattern="rows", groove="#6e0b11", dash="jet", screens="tablet", glow="#ff4b3a", strip="#2c2e34", strip_gloss=0.6, wheel="round", badge="#d3d7de"))),
    "cybertruck": (cybertruck, dict(
        hood=(-43.4, -33.2, [(13.8, -44), (13.0, -25)]), trunk=(18.6, 43.8, [(12.6, 18.4), (11.8, 44)]), engine="none",
        hw=16, axle_f=-29, axle_b=29, r=7, ww=6, floor=5.5, nose=-39.5, tail=40.5, edge=0.15, gedge=0.15, blend=0.1, crown=0, gcrown=0, bow=(0, 0), gbow=(0, 0),
        lower=[(-43.6, 4.8, 0.3), (-45.4, 9.2, 0.3), (-44.8, 16.9, 0.2), (46, 21.0, 0.2), (45.4, 9.2, 0.3), (43.6, 5.0, 0.3)],
        green=[(-45, 16.4, 0), (-3.5, 29.8, 0.3), (46, 21.0, 0), (45, 15, 0), (-44, 13, 0)], wedge=(-45, 17.0, 46, 21.0, 0.52), wide=lambda y: 16 - 0.52 * (y - 18.6),
        sec=[(4, -1.2), (12.8, 0), (22, -0.9)], gw=[(10, 15), (30, 10)], flare_f=(None, 0, 0), flare_b=(None, 0, 0),
        arch=[(-9.4, 4.6), (-9.4, 9.0), (-5.6, 15.2), (5.6, 15.2), (9.4, 9.0), (9.4, 4.6)], sill=(4.9, BLACK), screen=(-32.0, 20.75, -5.6, 29.0, 2.0),
        windows=[[(-15.4, 20.0, 0.1), (-15.4, 21.4, 0.1), (-3.2, 27.2, 0.1), (-1.0, 27.1, 0.1), (-1.0, 20.4, 0.1)], [(0.2, 20.4, 0.1), (0.2, 27.0, 0.1), (14.6, 24.8, 0.1), (13.6, 21.0, 0.1)]], privacy=0,
        roof_glass=[[(0, -2.4), (9.0, -2.4), (8.4, 13.0), (0, 13.0)]],
        cabin_end=16.5, sill_line=19.6, door=(-15.4, -0.6), seats=[(-6.5, 6.5, -7), (6.5, 6.5, -7)], rear_seats=[(-7.5, 6.5, 6), (0, 6.5, 6), (7.5, 6.5, 6)], shelf=None, gears="none",
        paint="#b4b9be", gloss=0.6, rim="#2a2b2f", cap="#4a4c52", wheel="cover", caliper="#4a4c52", rim_size=0.68,
        inside=dict(main="#d9dadc", accent="#c4c6ca", stitch="#8d9198", seat="slab", pattern="rows", groove="#a4a7ad", dash="slab", screens="one", glow="#dfe9ff", strip="#ececee", strip_gloss=0.1, soft="#3a3c41", carpet="#2a2b2f", roof="#d3d4d7", wheel="yoke", rim="#1a1b1f", paddles=False, crest=False))),
    "maybach": (maybach, dict(
        hood=(-37.4, -17.6, [(12.6, -40), (11.8, -30), (12.4, -17.5)]), trunk=(33.3, 41.6, [(12.2, 33), (11.8, 42)], True), engine="hood",
        hw=15, axle_f=-28, axle_b=26, r=6, ww=5, floor=3, nose=-37.5, tail=38.5,
        lower=[(-41.4, 2.8, 1.5), (-43.4, 6, 1.5), (-43.4, 12.8, 1.8), (-40, 15.2, 3), (-28, 16.4, 12), (-16, 17, 12), (10, 17.6, 30), (32, 18.2, 14), (42.4, 17.4, 2), (44, 14.8, 1.5), (43.2, 8, 2), (43.6, 5.4, 1.5), (41.6, 2.8, 1.5)],
        green=[(-19.5, 14.6, 0), (-2, 25.8, 7), (8, 26.6, 24), (19, 25.6, 14), (35, 17.4, 7), (35.5, 12, 0), (-19.5, 12, 0)],
        sec=[(2.6, -1.0), (6, -0.2), (10, 0), (14, -0.2), (17, -0.9), (19, -1.8)], gw=[(13, 13.4), (17, 13.0), (21, 11.9), (26, 11.0)], gplan=[(-20, 0), (16, 0), (36, -1.8)],
        flare_f=(0.2, 1.8, 2.4), flare_b=(0.3, 1.9, 2.6), sill=(3.2, BLACK), tone=(13.95, "#b4b8be"), screen=(-16.0, 17.4, -2.6, 24.6), rear=(32.0, 18.8, 21.4, 24.4), trim=CHROME, trim_w=0.8, privacy=4,
        roof_glass=[fillet([(0, 1.0), (6.6, 1.4, 0.8), (6.6, 6.6, 0.8), (0, 6.6)], 3), fillet([(0, 8.2), (6.6, 8.2, 0.8), (6.4, 15.4, 0.8), (0, 15.8)], 3)],
        windows=[[(-13.4, 18.2, 0.4), (-2.4, 23.3, 1.4), (3.2, 24.0, 0.4), (3.2, 18.6, 0.4)], [(4.6, 18.6, 0.4), (4.6, 24.0, 0.4), (16.6, 23.6, 1.4), (19.0, 21.4, 0.6), (18.6, 18.8, 0.5)], [(20.2, 19.0, 0.3), (20.2, 21.8, 0.4), (25.2, 19.4, 0.5)]],
        cabin_end=32.5, door=(-14, 3.4), seats=[(-5.5, 4, 1), (5.5, 4, 1)], rear_seats=[(-5.5, 4, 14), (5.5, 4, 14)], shelf=(22.6, 17.0),
        paint="#15161b", gloss=0.95, rim="#dfe2e7", cap="#c9ccd2", wheel="dish", caliper="#6b6e75",
        inside=dict(main="#e3d9c6", accent="#efe7d8", stitch="#a88f63", seat="lounge", pattern="quilt", groove="#b9a98c", dash="wide", screens="pod", glow="#b98cff", strip="#4a2a18", strip_gloss=0.85, soft="#3a2b24", carpet="#cdbf a6".replace(" ", ""), roof="#e6ddcd", wheel="round", rim="#3a2b24", rim2="#5a3319", metal="#d9c9a4", knob="#4a2a18", arm=True, badge="#d3d7de"))),
    "jesko": (jesko, dict(
        hood=(-31.4, -15.2, [(8.6, -32), (8.8, -15)], True), trunk=(14.0, 31.6, [(8.0, 14), (8.0, 26), (6.6, 32)], True), engine="trunk",
        hw=16, axle_f=-21, axle_b=22, r=6, ww=5.5, floor=1.5, nose=-31.5, tail=32, bow=(5.5, 3),
        lower=[(-35, 1.1, 0.6), (-37.4, 2.8, 1), (-36.8, 5.6, 2), (-30, 8.8, 8), (-20, 10.6, 10), (-8, 12, 14), (14, 13.6, 24), (28, 14.6, 12), (36, 13.6, 1.2), (37.4, 11.4, 1), (35.6, 6, 3), (33, 1.3, 1)],
        green=[(-19, 9, 0), (-3, 22.5, 7), (4, 24.0, 16), (11, 22.8, 14), (30, 13.4, 10), (30, 8, 0), (-19, 8, 0)], gbow=(7.0, 2.0), gcrown=1.6, gedge=3.2,
        sec=[(1, -1.0), (4, -0.4), (8, -0.6), (11, -0.4), (14, -1.6)], gw=[(9, 13.6), (13, 12.8), (17.5, 11.8), (23, 11.1)], gplan=[(-19, 0), (6, 0), (20, -4.4), (30, -7.0)],
        plan=[(-14, 0.4), (-2, -1.6), (12, -0.4), (22, 0.4)], flare_f=(0.4, 2.9, 3.4), flare_b=(0.5, 3.0, 4.0), sill=(1.7, CARBON), screen=(-13.6, 12.6, -1.8, 21.4, 1.3),
        flare_in=9.5,
        windows=[[(-10.4, 14.2, 0.6), (-2.4, 19.4, 2.4), (5.6, 20.2, 2.4), (10.4, 17.4, 1.0), (8.6, 14.4, 0.8)]],
        cabin_end=13, door=(-12.6, 8), seats=[(-6, 1.5, 4), (6, 1.5, 4)],
        paint="#eff1f3", rim="#17181b", cap="#a6d92a", wheel="blade", caliper="#a6d92a", gloss=0.9,
        inside=dict(main="#17181c", accent="#26282e", stitch="#a6d92a", seat="bucket", pattern="hex", groove="#a6d92a", dash="jet", screens="pod", glow="#b4ff3a", strip="#1b1c20", strip_gloss=0.7, metal="#c9ccd2", wheel="flat", rim="#17181c", rim2="#a6d92a", badge="#a6d92a"))),
    "revuelto": (revuelto, dict(
        hood=(-33.4, -20.4, [(6.6, -33.4), (8.0, -30.6), (9.4, -28.0), (9.6, -20.4)], True), trunk=(12.0, 34.0, [(8.0, 12), (8.0, 28), (6.6, 34)], True), engine="trunk",
        hw=16, axle_f=-22, axle_b=23, r=6, ww=5.5, floor=1.5, nose=-33.5, tail=34.5, edge=0.9, gedge=1.6, bow=(6.5, 2.5),
        lower=[(-36, 1.1, 0.4), (-39.4, 2.4, 0.4), (-39.0, 4.2, 0.6), (-30, 8.0, 5), (-18, 11.0, 10), (5, 13.6, 20), (20, 15.6, 10), (34, 15.2, 1.5), (39.6, 13.4, 0.4), (39.2, 10.6, 0.5), (36.4, 4, 1), (35, 1.2, 0.8)],
        green=[(-22.5, 8.8, 0), (-5, 22.0, 8), (2, 23.4, 12), (8.6, 22.2, 8), (31, 14.6, 8), (31, 8, 0), (-22.5, 8, 0)], gbow=(6.0, 2.0),
        sec=[(1, -1.2), (4, -0.2), (7, -1.0), (11, 0.0), (14, -1.0), (17, -2.4)], gw=[(9, 13.8), (13.5, 13.0), (18, 11.4), (23, 10.2)], gplan=[(-22, 0), (6, 0), (20, -3.0), (31, -5.4)],
        plan=[(-15, 0.4), (-4, -1.4), (10, 0.0), (22, 0.6)], flare_f=(0.5, 2.8, 2.6), flare_b=(0.6, 3.0, 2.8), sill=(1.7, CARBON), screen=(-17.4, 12.8, -3.6, 21.6, 1.5), trim=BLACK,
        flare_in=9.5,
        windows=[[(-13.4, 14.0, 0.3), (-3.6, 19.8, 1.2), (3.4, 20.4, 0.6), (8.8, 17.6, 0.4), (6.6, 14.8, 0.4)]],
        cabin_end=11, door=(-15, 6.4), seats=[(-6, 1.5, 2), (6, 1.5, 2)],
        paint="#6fc51f", rim="#1a1b1f", cap="#d6a92c", wheel="twin5", caliper="#6fc51f", gloss=0.9,
        inside=dict(main="#16171b", accent="#1f2126", stitch="#7be02a", seat="bucket", pattern="hex", groove="#5fae1b", dash="hex", screens="pod", glow="#7dff2a", strip="#1b1c20", strip_gloss=0.7, metal="#a9adb5", wheel="flat", rim="#16171b", rim2="#5fae1b", badge="#d6a92c", crest=True))),
}
CARS["rtx"] = (rtx, {**CARS["gr_supra"][1], "paint": "#0e0f12", "line": "#26282d", "gloss": 0.95, "rim": "#17181b", "cap": "#76b900", "caliper": "#76b900",
                     "inside": {**CARS["gr_supra"][1]["inside"], "accent": "#1d2a12", "stitch": "#76ff2a", "groove": "#4c7a10", "glow": "#76ff2a", "strip": "#76b900", "badge": "#76b900"}})


def build(name, lod):
    k.LOD = lod
    bpy.ops.wm.read_factory_settings(use_empty=True)
    extras, spec = CARS[name]
    b = Build(name, spec)
    extras(b)
    b.finish()
    info = b.c.export(os.path.join(MESHES, f"car_{name}{'_far' if lod else ''}.bin"))
    return b, info


# ---------------------------------------------------------------- pictures

def load(path):
    """Reads an exported car back: what the game sees."""
    raw = open(path, "rb").read()
    parts, nv, nt = np.frombuffer(raw, "<i4", 3, 4)
    at = 16 + 12 * parts
    rec = np.frombuffer(raw, np.dtype([("p", "<i2", 3), ("n", "i1", 3), ("c", "u1", 4), ("gloss", "u1"), ("glow", "u1"), ("part", "u1")]), nv, at)
    at += nv * rec.dtype.itemsize
    q = np.frombuffer(raw, "<i4", nt * 4, at + 4).reshape(-1, 4)
    q = np.concatenate([q[:, [0, 1, 2]], q[:, [2, 3, 0]]])
    return rec, q[(q[:, 0] != q[:, 1]) & (q[:, 1] != q[:, 2])]


def show(name, scene, at=(0, 0, 0), far=False, off=()):
    rec, idx = load(os.path.join(MESHES, f"car_{name}{'_far' if far else ''}.bin"))
    idx = idx[~np.isin(rec["part"][idx[:, 0]], [k.ID[p] for p in off])]
    P, N = rec["p"] / 512 / 16, rec["n"] / 127.0
    to = lambda a: np.stack([a[:, 0], -a[:, 2], a[:, 1]], 1)  # Blender's z is up
    me = bpy.data.meshes.new("car_" + name)
    me.from_pydata(to(P).tolist(), [], idx.tolist())
    me.normals_split_custom_set_from_vertices(to(N).tolist())
    lin = np.where(rec["c"][:, :3] / 255 <= 0.04045, rec["c"][:, :3] / 255 / 12.92, ((rec["c"][:, :3] / 255 + 0.055) / 1.055) ** 2.4)
    for key, v in (("Col", np.concatenate([lin, rec["c"][:, 3:] / 255], 1)), ("Fx", np.stack([rec["gloss"] / 255, rec["glow"], rec["part"] / 20, np.ones(len(rec))], 1))):
        a = me.color_attributes.new(key, "FLOAT_COLOR", "POINT")
        a.data.foreach_set("color", v.astype(np.float32).ravel())
    m = bpy.data.materials.get("Car") or bpy.data.materials.new("Car")
    if not m.get("done"):
        m["done"] = 1
        m.use_nodes = True
        t = m.node_tree
        p = next(n for n in t.nodes if n.type == "BSDF_PRINCIPLED")
        c, fx, sep, inv = (t.nodes.new(n) for n in ("ShaderNodeVertexColor", "ShaderNodeVertexColor", "ShaderNodeSeparateColor", "ShaderNodeMath"))
        c.layer_name, fx.layer_name, inv.operation = "Col", "Fx", "SUBTRACT"
        t.links.new(c.outputs[0], p.inputs["Base Color"])
        t.links.new(c.outputs[1], p.inputs["Alpha"])
        t.links.new(fx.outputs[0], sep.inputs[0])
        inv.inputs[0].default_value = 0.8
        t.links.new(sep.outputs[0], inv.inputs[1])
        t.links.new(inv.outputs[0], p.inputs["Roughness"])
        t.links.new(c.outputs[0], p.inputs["Emission Color"])
        t.links.new(sep.outputs[1], p.inputs["Emission Strength"])
        m.use_backface_culling = True
    me.materials.append(m)
    ob = bpy.data.objects.new("car_" + name, me)
    ob.location = at
    scene.collection.objects.link(ob)
    return ob


def stage(scene):
    world = bpy.data.worlds.new("Sky")
    scene.world = world
    world.use_nodes = True
    bg = next(n for n in world.node_tree.nodes if n.type == "BACKGROUND")
    bg.inputs[0].default_value, bg.inputs[1].default_value = (0.55, 0.68, 0.85, 1), 0.9
    sun = bpy.data.objects.new("Sun", bpy.data.lights.new("Sun", "SUN"))
    sun.data.energy, sun.rotation_euler = 3.0, (0.7, 0.25, 0.5)
    scene.collection.objects.link(sun)
    me = bpy.data.meshes.new("ground")
    me.from_pydata([(-60, -60, 0), (60, -60, 0), (60, 60, 0), (-60, 60, 0)], [], [(0, 1, 2, 3)])
    g = bpy.data.materials.new("ground")
    g.diffuse_color = (0.2, 0.2, 0.2, 1)
    g.use_nodes = True
    next(n for n in g.node_tree.nodes if n.type == "BSDF_PRINCIPLED").inputs["Base Color"].default_value = (0.16, 0.17, 0.18, 1)
    me.materials.append(g)
    scene.collection.objects.link(bpy.data.objects.new("ground", me))


def picture(name, out, far=False, off=()):
    from mathutils import Vector
    bpy.ops.wm.read_factory_settings(use_empty=True)
    scene = bpy.context.scene
    stage(scene)
    show(name, scene, far=far, off=off)
    s = CARS[name][1]
    x, y, z = (q / 16 for q in s["seats"][0])
    eye = Vector((x, -z, y + 16.3 / 16))
    cam = bpy.data.objects.new("Cam", bpy.data.cameras.new("Cam"))
    scene.collection.objects.link(cam)
    scene.camera = cam
    cam.data.clip_start = 0.02
    scene.render.engine = "BLENDER_EEVEE"
    scene.eevee.taa_render_samples = 16
    scene.view_settings.view_transform = "Standard"
    scene.render.resolution_x, scene.render.resolution_y = 900, 560
    views = {"front": (Vector((-3.6, 5.2, 2.1)), Vector((0, 0.2, 0.62)), 38), "back": (Vector((3.7, -5.4, 2.3)), Vector((0, -0.1, 0.65)), 38), "side": (Vector((-8.5, 0, 1.3)), Vector((0, 0, 0.7)), 42),
             "driver": (eye, eye + Vector((0.12, 1, -0.38)), 17), "seats": (Vector((0.0, -z + 1.1, y + 1.15)), Vector((0.1, -z - 0.6, y + 0.42)), 16), "top": (Vector((-2.4, 2.2, 5.6)), Vector((0, 0, 0.5)), 32)}
    if off:
        views = {"open_front": (Vector((-2.6, 4.2, 2.9)), Vector((0, 0.7, 0.6)), 34), "open_back": (Vector((2.6, -4.4, 3.0)), Vector((0, -0.8, 0.7)), 34), "open_side": (Vector((-4.6, 0.9, 1.5)), Vector((0, 0.2, 0.7)), 34)}
    for v, (at, to, lens) in views.items():
        cam.location, cam.data.lens = at, lens
        cam.rotation_euler = (to - at).to_track_quat("-Z", "Y").to_euler()
        scene.render.filepath = os.path.join(out, f"{name}_{v}.png")
        bpy.ops.render.render(write_still=True)


def main():
    args = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else []
    out = None
    if "--render" in args:
        i = args.index("--render")
        out = args[i + 1]
        del args[i:i + 2]
    save = "--save" in args
    names = [a for a in args if not a.startswith("--")] or list(CARS)
    for name in names:
        for lod in (0, 1):
            b, info = build(name, lod)
            room = list(b.check())
            print("CAR", name, "far" if lod else "near", info, "head room", room, flush=True)
            assert lod or min(room) >= 0 or "--rough" in args, f"{name}: a head goes through the roof: {room}"
        if out:
            picture(name, out, "--far" in args)
            picture(name, out, "--far" in args, ("hood", "trunk", "door_l", "door_r", "mirror_l", "mirror_r", "trim"))
    if save:
        bpy.ops.wm.read_factory_settings(use_empty=True)
        stage(bpy.context.scene)
        for i, name in enumerate(CARS):
            show(name, bpy.context.scene, ((i % 4) * 3.4 - 5, (i // 4) * -7, 0))
        bpy.ops.wm.save_as_mainfile(filepath=os.path.join(HERE, "jolly_cars.blend"))


if __name__ == "__main__":
    main()
