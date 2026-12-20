"""Models the trees, ruins and plants of the dimensions and cuts them into block-sized pieces (assets/jollymod/relics/NAME.bin, "JREL").

Each is one block in the game with a piece number, so that the world can light, hide and break it like any other blocks.
relics.json lists them. File (little endian): "JREL", int pieces, then for each piece: 3 bytes place, byte light, 6 bytes box of what
stops you (sixteenths, all 0 for nothing), int quads, each: byte texture, byte glow, 4 x (3 floats place, 2 floats uv, 3 signed bytes normal, 3 bytes tint).
"""
import json
import pathlib
import struct
import sys

sys.path.insert(0, str(pathlib.Path(__file__).parent))
from common import *

WOOD, ROCK, RUIN, BONE, IRON, CRYSTAL, GROUND = range(7)
THIN = 100  # added to a material: you can walk through it
W = np.ones(3)


# ---------------------------------------------------------------- trees

def knots(rng, radii, amount=0.14):
    return [r * rng.uniform(1 - amount, 1 + amount) for r in radii]


def branch(s, rng, at, way, length, r, level, wobble=0.25, pull=(0, 0, 0.02), colour=W, split=3, mat=WOOD, tip=None):
    """A branch with smaller ones on it."""
    steps = max(3, min(7, int(length * 1.6)))
    pts = wander(rng, at, way, length, steps, wobble, pull)
    radii = knots(rng, taper(r, r * 0.22, steps + 1))
    s.add(*tube(pts, radii, 7 if r > 0.22 else 5 if r > 0.09 else 3), colour, mat if r > 0.16 else mat + THIN)
    if tip:
        tip(s, rng, pts[-1], (pts[-1] - pts[-2]).normalized(), level)
    if level <= 0:
        return pts
    for _ in range(split):
        i = rng.randint(max(1, steps // 3), steps)
        d = (pts[i] - pts[i - 1]).normalized()
        side = Vector((rng.gauss(0, 1), rng.gauss(0, 1), rng.gauss(0.1, 0.6))).normalized()
        branch(s, rng, pts[i], (d * 0.7 + side * 0.9).normalized(), length * rng.uniform(0.4, 0.65), radii[i] * 0.62, level - 1, wobble, pull, colour, split, mat, tip)
    return pts


def roots(s, rng, count, r, reach, colour=W, mat=WOOD, height=0.7):
    for i in range(count):
        a = math.tau * (i + rng.uniform(-0.3, 0.3)) / count
        d = Vector((math.cos(a), math.sin(a), 0))
        l = reach * rng.uniform(0.7, 1.15)
        side = Vector((-d.y, d.x, 0)) * rng.gauss(0, 0.3)
        pts = [d * r * 0.3 + Vector((0, 0, height)), d * (r * 0.8 + l * 0.22) + Vector((0, 0, height * 0.42)), d * (r + l * 0.5) + side * 0.5 + Vector((0, 0, 0.12)), d * (r + l) + side + Vector((0, 0, -0.35))]
        s.add(*tube(pts, knots(rng, [r * 0.62, r * 0.46, r * 0.3, r * 0.1]), 6), colour, mat)


def trunk(s, rng, height, r, lean=(0, 0, 1), wobble=0.1, end=0.4, sides=9, colour=W, mat=WOOD, steps=None):
    steps = steps or max(5, int(height * 0.9))
    pts = wander(rng, (0, 0, -0.35), lean, height, steps, wobble, (0, 0, 0.05))
    radii = knots(rng, taper(r, r * end, steps + 1, 0.8), 0.1)
    s.add(*tube(pts, radii, sides, 0.12), colour, mat)
    return pts, radii


def dead_pine(height, seed):
    def make(s, rng):
        pts, radii = trunk(s, rng, height, height * 0.035 + 0.12, wobble=0.035, end=0.12, sides=7)
        roots(s, rng, 5, radii[0], 1.2)
        n = int(height * 2.9)
        for k in range(n):
            t = 0.22 + 0.76 * k / n
            i = t * (len(pts) - 1)
            p = pts[int(i)].lerp(pts[min(int(i) + 1, len(pts) - 1)], i % 1)
            a = k * 2.4 + rng.gauss(0, 0.3)
            l = (1.05 - t) * (height * 0.2 + 1.6) * rng.uniform(0.6, 1.15)
            d = Vector((math.cos(a), math.sin(a), -0.28))
            q = wander(rng, p, d, l, 4, 0.1, (0, 0, -0.05))
            s.add(*tube(q, taper(0.075 * (1.2 - t) + 0.02, 0.012, 5), 4), W * 0.85, WOOD + THIN)
            for j in (1, 2, 3):  # hanging twigs, heavy with ice
                for sign in (-1, 1):
                    e = q[j] + Vector((-d.y, d.x, 0)) * sign * l * 0.16 * rng.uniform(0.6, 1.2) + Vector((0, 0, -l * 0.2 * rng.uniform(0.6, 1.5)))
                    s.add(*tube([q[j], q[j].lerp(e, 0.5) + Vector((0, 0, 0.04)), e], [0.035, 0.03, 0.006], 3), W * 0.8, WOOD + THIN)
            c = [q[1], q[2], q[3]]
            s.add(*tube([x + Vector((0, 0, 0.05)) for x in c], [0.04, 0.15, 0.03], 4, flat=0.5), rgb("#dfeaf2") * 1.15, BONE + THIN)
    return make


def twisted(height, r, seed, level=2, crown=5, spread=0.55, colour=W, tip=None, wobble=0.22, lean=0.25, root=6, pull=(0, 0, 0.02), trunk_wobble=0.16):
    def make(s, rng):
        pts, radii = trunk(s, rng, height, r, (rng.gauss(0, lean), rng.gauss(0, lean), 1), trunk_wobble, 0.42, 9, colour)
        roots(s, rng, root, r, r * 3.4, colour, height=r * 1.5)
        n = len(pts) - 1
        for k in range(crown):
            i = n if k < 2 else rng.randint(n // 2, n)
            a = math.tau * (k + rng.uniform(-0.25, 0.25)) / crown
            d = Vector((math.cos(a), math.sin(a), rng.uniform(0.15, 0.9)))
            branch(s, rng, pts[i], d, height * spread * rng.uniform(0.7, 1.1), radii[i] * 0.72, level, wobble, pull, colour, 3, WOOD, tip)
    return make


def moss_rags(s, rng, at, way, level):
    for _ in range(2):
        p = Vector(at) - Vector(way) * rng.uniform(0, 0.5)
        l, w = rng.uniform(0.5, 1.6), rng.uniform(0.05, 0.12)
        a = rng.random() * math.tau
        d = Vector((math.cos(a), math.sin(a), 0)) * w
        sway = Vector((rng.gauss(0, 0.08), rng.gauss(0, 0.08), 0))
        v = [p - d, p + d, p + d * 0.8 + sway + Vector((0, 0, -l * 0.55)), p - d * 0.8 + sway + Vector((0, 0, -l * 0.5)), p + sway * 2 + Vector((0, 0, -l))]
        for flip in (False, True):
            f = [(0, 1, 2, 3), (3, 2, 4)]
            s.add(v, [tuple(reversed(x)) for x in f] if flip else f, rgb("#5f6a3c") * rng.uniform(0.6, 1.1), BONE + THIN)


def sacs(s, rng, at, way, level):
    if rng.random() < 0.45:
        r = rng.uniform(0.1, 0.24)
        c = Vector(at) + Vector((0, 0, -r * 1.2))
        if rng.random() < 0.45:  # an eye that looks down at you
            s.add(*blob(c, r, 1, 0.03, 2), rgb("#e8dcc4"), BONE + THIN)
            look = Vector((rng.gauss(0, 1), rng.gauss(0, 1), -0.6)).normalized()
            s.add(*blob(c + look * r * 0.62, r * 0.52, 1, 0.02, 1), rgb("#120404"), BONE + THIN)
            s.add(*blob(c + look * r * 1.02, r * 0.2, 1, 0.02, 1), rgb("#ff7a1a"), BONE + THIN, True)
        else:
            s.add(*blob(c, r, rng.random() * 9, 0.2, 1, (1, 1, 1.5)), rgb("#c2453c"), GROUND + THIN)


def embers(s, rng, at, way, level):
    if rng.random() < 0.4:
        s.add(*blob(at, rng.uniform(0.03, 0.07), 2, 0.3, 1), rgb("#ff7a20"), CRYSTAL + THIN, True)


# ---------------------------------------------------------------- crystals, stones, bones

def crystals(count, size, r, colours, lean=0.5, glow=True, spread=0.5, thin=False):
    def make(s, rng):
        for k in range(count):
            big = 1.0 if k == 0 else rng.uniform(0.3, 0.75)
            a = rng.random() * math.tau
            at = Vector((math.cos(a), math.sin(a), 0)) * (0 if k == 0 else spread * rng.uniform(0.5, 1)) + Vector((0, 0, -0.3))
            way = Vector((at.x * lean * 1.5 / max(spread, 0.1) + rng.gauss(0, 0.1), at.y * lean * 1.5 / max(spread, 0.1) + rng.gauss(0, 0.1), 1))
            s.add(*moved(crystal(size * big, r * (0.5 + big * 0.5), rng.choice((5, 6)), rng), aim(at, way, rng.random())), rgb(rng.choice(colours)), CRYSTAL + (THIN if thin else 0), glow)
    return make


def stalagmite(height, r):
    def make(s, rng):
        n = 8
        pts = wander(rng, (0, 0, -0.4), (0, 0, 1), height, n, 0.05, (0, 0, 0.2))
        s.add(*tube(pts, knots(rng, taper(r, 0.03, n + 1, 0.6), 0.2), 8), W, ROCK)
        for k in range(3):
            a = rng.random() * math.tau
            s.add(*tube([(math.cos(a) * r, math.sin(a) * r, -0.3), (math.cos(a) * r * 0.9, math.sin(a) * r * 0.9, height * rng.uniform(0.15, 0.4))], [r * 0.5, 0.02], 6), W, ROCK)
    return make


def grave(kind):
    def make(s, rng):
        t = Matrix.Rotation(rng.gauss(0, 0.12), 4, "Y") @ Matrix.Rotation(rng.gauss(0.05, 0.1), 4, "X")
        s.add(*slab((0.95, 0.5, 0.16), rng, 0.01), W * 0.9, RUIN)
        if kind == 0:  # rounded top
            s.add(*moved(slab((0.72, 0.2, 0.95), rng, 0.008), t), W, RUIN)
            s.add(*moved(tube([(0, -0.1, 0.94), (0, 0.1, 0.94)], [0.36, 0.36], 12), t), W, RUIN)
            s.add(*moved(slab((0.08, 0.05, 0.5), bevel=0.01), t @ Matrix.Translation((0, -0.11, 0.45))), W * 0.7, IRON)
            s.add(*moved(slab((0.32, 0.05, 0.08), bevel=0.01), t @ Matrix.Translation((0, -0.11, 0.72))), W * 0.7, IRON)
        elif kind == 1:  # cross
            s.add(*moved(slab((0.22, 0.2, 1.7), rng, 0.008), t), W, RUIN)
            s.add(*moved(slab((0.95, 0.19, 0.22), rng, 0.008), t @ Matrix.Translation((0, 0, 1.12))), W, RUIN)
            s.add(*moved(blob((0, -0.02, 1.23), 0.17, 1, 0.05, 1, (1, 0.8, 1)), t), W, RUIN)
        else:  # a sword for a cross
            sword(s, t @ Matrix.Translation((0, 0, 1.75)) @ Matrix.Rotation(math.pi, 4, "X"), 1.5, 0.07)
            s.add(*blob((0, 0, 0.05), 0.42, 3, 0.4, 2, (1, 0.8, 0.5)), W, ROCK)
    return make


def sword(s, m, length, width, tint=W, glow=None, mat=IRON):
    """A sword pointing along +z with its guard at 0."""
    w, t = width, width * 0.28
    v = [(-w, 0, 0), (0, -t, 0), (w, 0, 0), (0, t, 0), (-w * 0.82, 0, length * 0.86), (0, -t, length * 0.86), (w * 0.82, 0, length * 0.86), (0, t, length * 0.86), (0, 0, length)]
    f = [(0, 1, 5, 4), (1, 2, 6, 5), (2, 3, 7, 6), (3, 0, 4, 7), (4, 5, 8), (5, 6, 8), (6, 7, 8), (7, 4, 8)]
    s.add(*moved((v, f), m), rgb(glow) if glow else tint, mat, bool(glow))
    s.add(*moved(tube([(-w * 3.4, 0, -w * 0.5), (-w * 2, 0, 0), (0, 0, -w * 0.3), (w * 2, 0, 0), (w * 3.4, 0, -w * 0.5)], [w * 0.3, w * 0.36, w * 0.5, w * 0.36, w * 0.3], 6), m), tint * 0.6, mat)
    s.add(*moved(tube([(0, 0, 0), (0, 0, -length * 0.22)], [w * 0.36, w * 0.32], 6), m), rgb("#4a3226"), mat)
    s.add(*moved(blob((0, 0, -length * 0.25), w * 0.6, 1, 0.1, 1), m), tint * 0.7, mat)


def big_sword(s, rng):
    sword(s, Matrix.Rotation(0.2, 4, "Y") @ Matrix.Rotation(0.08, 4, "X") @ Matrix.Translation((0, 0, 8)) @ Matrix.Rotation(math.pi, 4, "X"), 8.6, 0.55, W * 0.75)
    for k in range(9):
        a = rng.random() * math.tau
        s.add(*blob((math.cos(a) * rng.uniform(0.6, 1.6), math.sin(a) * rng.uniform(0.6, 1.6), 0), rng.uniform(0.3, 0.7), k, 0.5, 2, (1, 1, 0.7)), W, ROCK)


def arch(broken):
    """The west front of something that was once a cathedral."""
    def make(s, rng):
        for side in (-1, 1):
            x, tall = side * 3.0, 9.5 if side < 0 or not broken else 5.2
            s.add(*moved(slab((1.5, 1.5, 0.5), rng, 0.02), Matrix.Translation((x, 0, -0.2))), W, RUIN)
            z = 0.3
            while z < tall:
                h = rng.uniform(0.9, 1.3)
                s.add(*moved(slab((1.08, 1.08, h), rng, 0.02, 0.05), Matrix.Translation((x + rng.gauss(0, 0.015), rng.gauss(0, 0.015), z)) @ Matrix.Rotation(rng.gauss(0, 0.012), 4, "Z")), W * rng.uniform(0.85, 1.05), RUIN)
                z += h
            for dx, dy in ((-0.55, -0.55), (0.55, -0.55), (-0.55, 0.55), (0.55, 0.55)):
                s.add(*tube([(x + dx, dy, 0.2), (x + dx, dy, tall * 0.62)], [0.13, 0.12], 6), W, RUIN)
            s.add(*moved(slab((1.5, 1.5, 0.35), rng, 0.02), Matrix.Translation((x, 0, tall * 0.62))), W, RUIN)
            if tall > 8:
                s.add(*tube([(x, 0, tall), (x, 0, tall + 1.0), (x, 0, tall + 2.8)], [0.62, 0.4, 0.04], 4), W * 0.8, RUIN)
        for side in (-1, 1):  # the pointed arch, stone by stone
            stones = 8
            for k in range(stones):
                if broken and side > 0 and k > 1:
                    break
                a0, a1 = k / stones * 1.12, (k + 0.94) / stones * 1.12
                c, r = -side * 1.6, 4.1
                v = []
                for a in (a0, a1):
                    for rr in (r - 0.42, r + 0.42):
                        for y in (-0.42, 0.42):
                            v.append((c + side * rr * math.cos(a), y + rng.gauss(0, 0.02), 5.4 + rr * math.sin(a)))
                f = [(0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3)]
                s.add(v, f if side > 0 else [tuple(reversed(x)) for x in f], W * rng.uniform(0.85, 1.05), RUIN)
        for k in range(10):
            s.add(*moved(slab((rng.uniform(0.4, 1), rng.uniform(0.4, 0.8), rng.uniform(0.3, 0.6)), rng, 0.04), Matrix.Translation((rng.uniform(-2.2, 3.2), rng.uniform(-1.6, 1.6), -0.15)) @ Matrix.Rotation(rng.random() * 3, 4, "Z") @ Matrix.Rotation(rng.gauss(0, 0.25), 4, "X")), W * 0.9, RUIN)
    return make


def pillar(height, fallen=False):
    def make(s, rng):
        s.add(*moved(slab((1.5, 1.5, 0.45), rng, 0.02), Matrix.Translation((0, 0, -0.15))), W, RUIN)
        z = 0.3
        while z < height:
            h = rng.uniform(0.9, 1.4)
            v, f = tube([(0, 0, z), (0, 0, z + h * 0.97)], [0.52, 0.5], 10)
            s.add([p + Vector((rng.gauss(0, 0.02), rng.gauss(0, 0.02), 0)) for p in v], f, W * rng.uniform(0.85, 1.05), RUIN)
            z += h
        s.add(*blob((rng.gauss(0, 0.1), 0, z), 0.42, 4, 0.5, 1, (1, 1, 0.6)), W * 0.9, RUIN)
        if fallen:
            for k in range(3):
                s.add(*tube([(1.1 + k * 1.15, 0.7, 0.36), (2.1 + k * 1.15, 0.8 + k * 0.1, 0.34)], [0.5, 0.49], 10), W * 0.9, RUIN)
    return make


def ribcage(s, rng):
    n = 5
    spine = [(0, (k - 2) * 1.7, 5.6 - abs(k - 2) ** 2 * 0.25) for k in range(n)]
    s.add(*tube([(0, -5.2, 3.4), *spine, (0, 5.0, 3.2), (0, 6.4, 0.6)], [0.2, 0.34, 0.42, 0.46, 0.42, 0.34, 0.26, 0.1], 7), rgb("#cdbf9f"), BONE)
    for x, y, z in spine:
        for k in range(3):
            s.add(*blob((0, y + (k - 1) * 0.55, z + 0.25), 0.3, k, 0.3, 1, (0.7, 0.7, 1.3)), rgb("#c5b694"), BONE)
        for side in (-1, 1):
            w = rng.uniform(3.0, 3.7)
            pts = [(side * w * math.sin(a), y + rng.gauss(0, 0.1), z * (0.5 + 0.5 * math.cos(a)) - (0.4 if a > 2.6 else 0)) for a in (0.1, 0.6, 1.1, 1.6, 2.1, 2.7)]
            s.add(*tube(pts, knots(rng, [0.3, 0.3, 0.27, 0.23, 0.18, 0.06], 0.08), 6), rgb("#d6c9a8") * rng.uniform(0.85, 1), BONE)


def great_skull(s, rng):
    skull(s, (0, 0, 1.6), 4.2, rgb("#cabd9c"), 0.15, 0.25, BONE, "#1a0a08", "#ff3a1a")


def teeth(s, rng):
    for k in range(6):
        a = k / 6 * math.tau
        d = Vector((math.cos(a), math.sin(a), 0))
        l = rng.uniform(0.5, 1.1)
        s.add(*tube([d * 0.28 + Vector((0, 0, -0.2)), d * 0.34 + Vector((0, 0, l * 0.5)), d * 0.16 + Vector((0, 0, l))], [0.13, 0.09, 0.01], 6), rgb("#d8c79d"), BONE)
    s.add(*blob((0, 0, -0.05), 0.42, 4, 0.3, 2, (1, 1, 0.5)), W, GROUND)


def tufts(colours, blades=22, height=0.55, width=0.016, mat=BONE, droop=0.5):
    def make(s, rng):
        for _ in range(blades):
            a, l = rng.random() * math.tau, height * rng.uniform(0.5, 1.2)
            at = Vector((rng.uniform(-0.38, 0.38), rng.uniform(-0.38, 0.38), -0.15))
            d = Vector((math.cos(a), math.sin(a), 0))
            side = Vector((-d.y, d.x, 0)) * width
            m, e = at + d * l * 0.12 + Vector((0, 0, l * 0.6 + 0.15)), at + d * l * droop + Vector((0, 0, l + 0.15))
            c = rgb(rng.choice(colours)) * rng.uniform(0.7, 1.15)
            for f in ([(0, 1, 2, 3), (3, 2, 4)], [(3, 2, 1, 0), (4, 2, 3)]):
                s.add([at - side, at + side, m + side * 0.6, m - side * 0.6, e], f, c, mat + THIN)
    return make


def veins(s, rng):
    for k in range(7):
        a = rng.random() * math.tau
        p = wander(rng, (rng.uniform(-0.3, 0.3), rng.uniform(-0.3, 0.3), -0.2), (math.cos(a) * 0.4, math.sin(a) * 0.4, 1), rng.uniform(0.5, 1.0), 4, 0.3)
        s.add(*tube(p, taper(0.05, 0.012, 5), 4), rgb(rng.choice(["#a33530", "#7a2026", "#c46a58"])), BONE + THIN)
        if rng.random() < 0.5:
            s.add(*blob(p[-1], 0.06, 1, 0.1, 1), rgb("#ff8a3a"), BONE + THIN, True)


def mushrooms(s, rng):
    for k in range(6):
        at = Vector((rng.uniform(-0.36, 0.36), rng.uniform(-0.36, 0.36), -0.1))
        h, r = rng.uniform(0.2, 0.55), rng.uniform(0.07, 0.17)
        s.add(*tube([at, at + Vector((0.02, 0, h))], [0.03, 0.022], 5), rgb("#9aa58f"), BONE + THIN)
        top = at + Vector((0.02, 0, h))
        v, f = tube([top + Vector((0, 0, -r * 0.35)), top + Vector((0, 0, r * 0.12)), top + Vector((0, 0, r * 0.5))], [r, r * 0.72, r * 0.1], 8)
        s.add(v, f, rgb("#58e0c0"), BONE + THIN, True)


def lantern(s, rng):
    s.add(*tube(wander(rng, (0, 0, -0.4), (0.06, 0.02, 1), 3.3, 5, 0.05), knots(rng, taper(0.13, 0.08, 6)), 6), W * 0.8, WOOD)
    s.add(*tube([(0.1, 0, 2.6), (0.5, 0, 2.75), (0.85, 0, 2.6)], [0.06, 0.05, 0.04], 5), W * 0.8, WOOD + THIN)
    s.add(*tube([(0.8, 0, 2.6), (0.8, 0, 2.3)], [0.015, 0.015], 4), W * 0.6, IRON + THIN)
    s.add(*moved(slab((0.34, 0.34, 0.05), bevel=0), Matrix.Translation((0.8, 0, 1.78))), W * 0.5, IRON + THIN)
    s.add(*tube([(0.8, 0, 2.2), (0.8, 0, 2.36)], [0.24, 0.03], 4), W * 0.5, IRON + THIN)
    for dx in (-0.14, 0.14):
        for dy in (-0.14, 0.14):
            s.add(*tube([(0.8 + dx, dy, 1.8), (0.8 + dx, dy, 2.22)], [0.018, 0.018], 4), W * 0.5, IRON + THIN)
    s.add(*blob((0.8, 0, 1.98), 0.1, 2, 0.1, 2, (0.8, 0.8, 1.5)), rgb("#ffb347"), CRYSTAL + THIN, True)


def candles(s, rng):
    for k in range(7):
        x, y, h = rng.uniform(-0.36, 0.36), rng.uniform(-0.36, 0.36), rng.uniform(0.12, 0.5)
        s.add(*tube([(x, y, -0.1), (x, y, h)], [0.06, 0.05], 7), rgb("#cdbf9c"), BONE + THIN)
        s.add(*blob((x, y, 0), 0.09, k, 0.4, 1, (1, 1, 0.4)), rgb("#bfb08c"), BONE + THIN)
        s.add(*blob((x, y, h + 0.07), 0.03, 1, 0.05, 1, (0.8, 0.8, 2.2)), rgb("#ffc765"), CRYSTAL + THIN, True)


def figure(s, rng, kneel=True):
    """A hooded stone figure, praying."""
    b = Shape()
    b.add(*tube([(0, 0, 0.2), (0, 0.02, 0.9), (0, 0, 1.5), (0, -0.02, 2.0), (0, 0, 2.25)], [0.62, 0.5, 0.36, 0.42, 0.2], 12), W, RUIN)
    b.add(*blob((0, -0.1, 2.5), 0.27, 2, 0.05, 2, (0.9, 1.05, 1.15)), W, RUIN)
    b.add(*tube([(0, 0.14, 2.15), (0, 0.12, 2.5), (0, -0.02, 2.88)], [0.3, 0.33, 0.06], 10), W, RUIN)
    for side in (-1, 1):
        b.add(*tube([(side * 0.42, 0, 2.02), (side * 0.5, -0.12, 1.6), (side * 0.06, -0.48, 1.72)], [0.17, 0.15, 0.09], 8), W, RUIN)
    b.add(*tube([(0, -0.5, 1.62), (0, -0.52, 1.95)], [0.08, 0.05], 6), W, RUIN)
    for k in range(9):
        a = k / 9 * math.tau
        b.add(*tube([(math.cos(a) * 0.66, math.sin(a) * 0.66, 0.15), (math.cos(a) * 0.5, math.sin(a) * 0.5, 0.9), (math.cos(a) * 0.36, math.sin(a) * 0.36, 1.45)], [0.1, 0.07, 0.04], 5), W, RUIN)
    o = remesh(b.obj(), 0.05, 2, 0.16)
    s.join(join([o]))
    bpy.data.objects.remove(o)
    s.add(*moved(blob((0, -0.36, 2.47), 0.15, 3, 0.05, 1, (0.9, 0.25, 1.1)), Matrix()), rgb("#0c0b0b"), RUIN)
    s.add(*slab((1.5, 1.5, 0.35), rng, 0.02), W, RUIN)


def bonfire(s, rng):
    s.add(*blob((0, 0, -0.1), 0.46, 2, 0.35, 2, (1, 1, 0.6)), rgb("#8a8580"), RUIN)
    for k in range(11):
        a = rng.random() * math.tau
        d = Vector((math.cos(a), math.sin(a), 0))
        bone(s, d * 0.44 + Vector((0, 0, 0.04)), d * -0.05 + Vector((0, 0, rng.uniform(0.2, 0.32))), 0.03, rgb("#a89c84"), BONE + THIN)
    skull(s, (0.3, -0.28, 0.16), 0.22, rgb("#b5a98e"), 0.7, -0.2, BONE + THIN)
    sword(s, Matrix.Rotation(0.09, 4, "Y") @ Matrix.Translation((0, 0, 1.5)) @ Matrix.Rotation(math.pi, 4, "X"), 1.35, 0.055, rgb("#7a5a48") * 1.3, mat=IRON + THIN)
    for k in range(9):
        a, r = rng.random() * math.tau, rng.uniform(0.05, 0.26)
        x, y, h = math.cos(a) * r, math.sin(a) * r, rng.uniform(0.25, 0.75)
        s.add(*tube([(x, y, 0.15), (x * 1.15 + 0.03, y * 1.15, 0.15 + h * 0.35), (x * 0.5, y * 0.5 + 0.03, 0.15 + h * 0.75), (x * 0.3, y * 0.3, 0.15 + h)], [0.05, 0.085, 0.045, 0.004], 5), rgb(rng.choice(["#ff8a1e", "#ffb03a", "#ff5a10"])), CRYSTAL + THIN, True)


def coffin(opened):
    def make(s, rng):
        shape = [(-0.3, -0.95), (0.3, -0.95), (0.48, 0.35), (0.3, 1.0), (-0.3, 1.0), (-0.48, 0.35)]
        def body(z0, z1, grow, mat, m=Matrix(), colour=W):
            v = [(x * grow, y * grow, z) for z in (z0, z1) for x, y in shape]
            f = [tuple(reversed(range(6))), tuple(range(6, 12))] + [(k, (k + 1) % 6, 6 + (k + 1) % 6, 6 + k) for k in range(6)]
            s.add(*moved((v, f), m), colour, mat)
        body(-0.1, 0.12, 1.06, RUIN)
        body(0.1, 0.62, 0.94, RUIN)
        lid = Matrix.Translation((0.52, 0, -0.12)) @ Matrix.Rotation(0.7, 4, "Y") if opened else Matrix()
        body(0.6, 0.78, 1.04, RUIN, lid, W * 0.9)
        s.add(*moved(slab((0.1, 1.2, 0.05), bevel=0.01), lid @ Matrix.Translation((0, 0, 0.77))), W * 0.8, IRON)
        s.add(*moved(slab((0.5, 0.1, 0.05), bevel=0.01), lid @ Matrix.Translation((0, 0.35, 0.77))), W * 0.8, IRON)
        if opened:
            v = [(x * 0.8, y * 0.86, 0.625) for x, y in shape]
            s.add(v, [tuple(range(6))], rgb("#0b0a0a"), RUIN)
            skull(s, (0, 0.6, 0.6), 0.3, rgb("#bdb096"), math.pi, -1.2, BONE)
    return make


def ember_shrub(s, rng):
    for k in range(5):
        a = rng.random() * math.tau
        branch(s, rng, (rng.gauss(0, 0.12), rng.gauss(0, 0.12), -0.15), (math.cos(a) * 0.6, math.sin(a) * 0.6, 1), rng.uniform(0.5, 0.9), 0.035, 1, 0.3, split=2, tip=embers)


def rocks(count, size):
    def make(s, rng):
        for k in range(count):
            r = size * (1 if k == 0 else rng.uniform(0.25, 0.6))
            a = rng.random() * math.tau
            s.add(*blob((math.cos(a) * size * (0 if k == 0 else 1.1), math.sin(a) * size * (0 if k == 0 else 1.1), r * 0.25), r, rng.random() * 50, 0.6, 3 if r > 1 else 2, (1, rng.uniform(0.7, 1), rng.uniform(0.7, 1.2))), W * rng.uniform(0.85, 1.05), ROCK)
    return make


ICE, VIOLET = ["#9fd0f0", "#c8e8ff", "#6fa8d8"], ["#8a5cff", "#b48cff", "#6a3ce0", "#5aa0ff"]
F, B, H, C, A = "frostgrave", "bloodmire", "hollow_woods", "crystal_depths", "ashen_void"
# name: (dimension whose textures it uses, kind, light, colour on top, how much, make)
RELICS = {
    "frozen_pine": (F, "wood", 0, "#dce8f2", 0.75, dead_pine(13, 1)), "tall_frozen_pine": (F, "wood", 0, "#dce8f2", 0.75, dead_pine(18, 2)),
    "frozen_oak": (F, "wood", 0, "#dce8f2", 0.8, twisted(8.5, 0.6, 3, 2, 7, 0.6, pull=(0, 0, 0.06))),
    "gravestone": (F, "stone", 0, "#dce8f2", 0.7, grave(0)), "grave_cross": (F, "stone", 0, "#dce8f2", 0.7, grave(1)), "sword_grave": (F, "stone", 0, "#dce8f2", 0.6, grave(2)),
    "ice_spikes": (F, "stone", 7, None, 0, crystals(8, 6.5, 0.6, ICE, 0.35, False, 1.2)), "frozen_grass": (F, "plant", 0, None, 0, tufts(["#8fa0ac", "#b8c8d2", "#5e6b75"])),
    "frost_ruin": (F, "stone", 0, "#dce8f2", 0.8, arch(False)),
    "tendon_tree": (B, "wood", 9, None, 0, twisted(11, 0.85, 1, 2, 8, 0.55, tip=sacs, wobble=0.35, pull=(0, 0, -0.04), trunk_wobble=0.24)),
    "flayed_tree": (B, "wood", 9, None, 0, twisted(6.5, 0.65, 5, 2, 7, 0.8, tip=sacs, wobble=0.4, pull=(0, 0, -0.08), trunk_wobble=0.3, lean=0.5)),
    "great_ribs": (B, "stone", 0, None, 0, ribcage), "great_skull": (B, "stone", 10, None, 0, great_skull), "teeth": (B, "stone", 0, None, 0, teeth), "veins": (B, "plant", 6, None, 0, veins),
    "hollow_oak": (H, "wood", 0, "#5a6a30", 0.6, twisted(12, 1.25, 1, 2, 9, 0.58, tip=moss_rags)), "crooked_oak": (H, "wood", 0, "#5a6a30", 0.6, twisted(8, 0.9, 2, 2, 8, 0.75, tip=moss_rags, trunk_wobble=0.3, lean=0.5)),
    "gaunt_tree": (H, "wood", 0, "#5a6a30", 0.4, twisted(17, 0.8, 4, 2, 10, 0.36, tip=moss_rags, trunk_wobble=0.1)),
    "dead_grass": (H, "plant", 0, None, 0, tufts(["#5a4c2c", "#776238", "#3d3a22"], 26, 0.7)), "ghost_mushrooms": (H, "plant", 8, None, 0, mushrooms), "gallows_lantern": (H, "wood", 14, None, 0, lantern),
    "praying_statue": (H, "stone", 0, "#4a5628", 0.5, figure), "mossy_boulder": (H, "stone", 0, "#4a5628", 0.8, rocks(4, 1.3)), "woods_ruin": (H, "stone", 0, "#4a5628", 0.7, arch(True)),
    "crystal_spire": (C, "stone", 13, None, 0, crystals(9, 10, 0.95, VIOLET, 0.3, True, 1.5)), "crystal_cluster": (C, "stone", 12, None, 0, crystals(7, 2.6, 0.32, VIOLET, 0.6, True, 0.5)),
    "crystal_sprouts": (C, "plant", 9, None, 0, crystals(6, 0.55, 0.07, VIOLET, 0.8, True, 0.28, True)), "stalagmite": (C, "stone", 0, None, 0, stalagmite(5.5, 0.75)), "crystal_tree": (C, "wood", 9, None, 0, twisted(8, 0.6, 8, 2, 7, 0.5, tip=lambda s, rng, at, way, level: s.add(*moved(crystal(rng.uniform(0.4, 0.9), 0.1, 5, rng), aim(at, way)), rgb(rng.choice(VIOLET)), CRYSTAL + THIN, True))),
    "burnt_tree": (A, "wood", 6, None, 0, twisted(10, 0.7, 1, 2, 8, 0.5, tip=embers, lean=0.3)), "ember_shrub": (A, "plant", 5, None, 0, ember_shrub), "ash_grass": (A, "plant", 0, None, 0, tufts(["#4a4642", "#2c2a28", "#6e6760"], 20, 0.45)),
    "broken_pillar": (A, "stone", 0, "#6a6560", 0.4, pillar(4.5, True)), "pillar": (A, "stone", 0, "#6a6560", 0.4, pillar(9)), "ash_ruin": (A, "stone", 0, "#6a6560", 0.5, arch(True)), "great_sword": (A, "stone", 0, None, 0, big_sword),
    "bonfire": (A, "bonfire", 15, None, 0, bonfire), "candles": (A, "plant", 12, None, 0, candles), "coffin": (A, "coffin", 0, None, 0, coffin(False)), "open_coffin": (A, "stone", 0, None, 0, coffin(True)),
}


# ---------------------------------------------------------------- cutting

def clip(poly, axis, at, keep_low):
    """The part of a polygon on one side of a plane. A corner is an array: place, normal, openness."""
    out = []
    for i, p in enumerate(poly):
        q = poly[(i + 1) % len(poly)]
        a, b = p[axis] - at, q[axis] - at
        if keep_low:
            a, b = -a, -b
        if a >= -1e-6:
            out.append(p)
        if (a > 1e-6 and b < -1e-6) or (a < -1e-6 and b > 1e-6):
            out.append(p + (q - p) * (a / (a - b)))
    return out


def pieces(poly):
    """A polygon (MC coordinates) cut along the block grid: (cell, polygon)."""
    parts = [poly]
    for axis in range(3):
        nxt = []
        for p in parts:
            lo, hi = min(v[axis] for v in p), max(v[axis] for v in p)
            first, last = math.floor(lo + 1e-5), math.ceil(hi - 1e-5) - 1
            if axis == 1:
                first = max(first, 0)  # roots reach into the ground: they belong to the block above it
            for c in range(first, max(first, last) + 1):
                q = p
                if c > first:
                    q = clip(q, axis, c, False)
                if c < last:
                    q = clip(q, axis, c + 1, True)
                if len(q) >= 3:
                    nxt.append(q)
        parts = nxt
    for p in parts:
        m = np.mean([v[:3] for v in p], 0)
        yield (math.floor(m[0]), max(0, math.floor(m[1])), math.floor(m[2])), p


def export(name, dimension, kind, light, top, amount, make):
    fresh()
    s = Shape()
    make(s, random.Random(name))
    me = s.mesh()
    bm = bmesh.new(); bm.from_mesh(me); tree = BVHTree.FromBMesh(bm); bm.free()
    normals = [v.normal.copy() for v in me.vertices]
    opening = occlusion([v.co for v in me.vertices], normals, tree, 1.6 if kind != "plant" else 0.4)
    cellmap = {}
    for p in me.polygons:
        n = p.normal
        mat, glow, tint = s.m[p.index], s.g[p.index], np.array(s.c[p.index])
        base = mat % THIN
        flat = base in (CRYSTAL, RUIN, IRON) or kind == "bonfire"
        poly = []
        for i in p.vertices:
            v, vn = me.vertices[i].co, n if flat else normals[i]
            poly.append(np.array([v.x + 0.5, v.z, -v.y + 0.5, vn.x, vn.z, -vn.y, opening[i]]))
        fn = (n.x, n.z, -n.y)
        axis = int(np.argmax(np.abs(fn)))
        for cell, part in pieces(poly):
            cellmap.setdefault(cell, []).append((part, axis, base, mat >= THIN, glow, tint))
    top = rgb(top) if top else None
    blob_, n_quads, kept = b"", 0, 0
    for cell in sorted(cellmap, key=lambda c: (c[1], c[0], c[2])):
        quads, solid, lit, area = [], [], False, 0.0
        for part, axis, mat, thin, glow, tint in cellmap[cell]:
            pts = np.array([v[:3] for v in part]) - cell
            area += sum(np.linalg.norm(np.cross(pts[i] - pts[0], pts[i + 1] - pts[0])) / 2 for i in range(1, len(pts) - 1))
            lit |= glow
            if not thin and kind != "plant":
                solid.append(pts)
            data = b""
            rows = []
            for v, q in zip(part, pts):
                if axis == 0: uv = (q[2] + cell[2] % 4, 1 - q[1] + (-cell[1]) % 4)
                elif axis == 1: uv = (q[0] + cell[0] % 4, q[2] + cell[2] % 4)
                else: uv = (q[0] + cell[0] % 4, 1 - q[1] + (-cell[1]) % 4)
                nn = v[3:6] / max(np.linalg.norm(v[3:6]), 1e-6)
                c = tint if glow else tint * (0.35 + 0.65 * v[6])
                if top is not None and not glow:
                    t = np.clip((nn[1] - 0.35) * 2.2, 0, 1) * amount
                    c = mix(c, top * 1.35 * (0.5 + 0.5 * v[6]), t)
                rows.append(struct.pack("<5f3b3B", *q, *(np.clip(np.array(uv) / 4, 0, 1)), *(int(x * 127) for x in nn), *(int(x) for x in np.clip(c * 170, 0, 255))))
            for i in range(1, len(rows) - 1, 2):  # quads, fanned out from the first corner
                quads.append(struct.pack("<2B", mat, glow) + rows[0] + rows[i] + rows[i + 1] + rows[min(i + 2, len(rows) - 1)])
        if area < 0.012:
            continue
        box = [0] * 6
        if solid:
            a = np.concatenate(solid)
            lo, hi = np.clip(a.min(0), 0, 1), np.clip(a.max(0), 0, 1)
            if (hi - lo).min() > 0.12:
                box = [*np.floor(lo * 16).astype(int), *np.ceil(hi * 16).astype(int)]
        blob_ += struct.pack("<3bB6Bi", *cell, light if lit or (light and kind == "stone" and name == "ice_spikes") else 0, *box, len(quads)) + b"".join(quads)
        kept += 1
        n_quads += len(quads)
    (ASSETS / "relics").mkdir(exist_ok=True)
    (ASSETS / f"relics/{name}.bin").write_bytes(b"JREL" + struct.pack("<i", kept) + blob_)
    print("RELIC", name, "pieces", kept, "quads", n_quads, "kB", len(blob_) // 1024, flush=True)
    if "--look" in ARGS:
        look(name, dimension, me)


def look(name, dimension, me):
    """A picture of it with its textures, to judge it by."""
    tiles = [f"{dimension}_wood", f"{dimension}_rock", "ruin", "bone", "iron", "crystal", f"{dimension}_ground"]
    o = bpy.data.objects.new(name, me)
    bpy.context.scene.collection.objects.link(o)
    for k, t in enumerate(tiles):
        m = bpy.data.materials.new(t)
        m.use_nodes = True
        nt = m.node_tree
        p = nt.nodes["Principled BSDF"]
        i = nt.nodes.new("ShaderNodeTexImage")
        i.image = bpy.data.images.load(str(OUT / f"tile_{t}.png"))
        i.projection = "BOX"
        c = nt.nodes.new("ShaderNodeTexCoord")
        mp = nt.nodes.new("ShaderNodeMapping"); mp.inputs["Scale"].default_value = (0.25, 0.25, 0.25)
        a = nt.nodes.new("ShaderNodeAttribute"); a.attribute_name = "tint"
        g = nt.nodes.new("ShaderNodeAttribute"); g.attribute_name = "glow"
        x = nt.nodes.new("ShaderNodeMix"); x.data_type = "RGBA"; x.blend_type = "MULTIPLY"; x.inputs[0].default_value = 1
        nt.links.new(c.outputs["Object"], mp.inputs[0]); nt.links.new(mp.outputs[0], i.inputs[0])
        nt.links.new(i.outputs[0], x.inputs[6]); nt.links.new(a.outputs["Color"], x.inputs[7])
        nt.links.new(x.outputs[2], p.inputs["Base Color"]); nt.links.new(x.outputs[2], p.inputs["Emission Color"])
        nt.links.new(g.outputs["Fac"], p.inputs["Emission Strength"])
        me.materials.append(m)
    me.polygons.foreach_set("material_index", [me.attributes["mat"].data[p.index].value % THIN for p in me.polygons])
    cycles(256, 256, 16, True)
    background(rgb("#8a93a0"), 0.7)
    l = bpy.data.lights.new("sun", "SUN"); l.energy = 3
    so = bpy.data.objects.new("sun", l); so.rotation_euler = (0.7, 0.5, 0); bpy.context.scene.collection.objects.link(so)
    size = max(o.dimensions)
    mid = sum((Vector(b) for b in o.bound_box), Vector()) / 8
    cam = bpy.data.objects.new("c", bpy.data.cameras.new("c"))
    way = Vector((0.55, -1, 0.35)).normalized()
    cam.location = mid + way * size * 2.1
    cam.rotation_euler = (-way).to_track_quat("-Z", "Y").to_euler()
    bpy.context.scene.collection.objects.link(cam)
    bpy.context.scene.camera = cam
    render(OUT / f"relic_{name}.png")


wanted = [a for a in ARGS if not a.startswith("-")]
for name, relic in RELICS.items():
    if not wanted or name in wanted:
        export(name, *relic)
(ASSETS / "relics/relics.json").write_text(json.dumps({n: {"dimension": r[0], "kind": r[1]} for n, r in RELICS.items()}, indent="\t") + "\n")
