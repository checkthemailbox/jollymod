"""Models, colours and rigs the creatures of the dimensions, and writes them as skinned Jolly meshes (see JollySkinnedMesh, "JMSU").

Flesh is built from tubes and lumps that are melted into one skin, then hard parts (plates, horns, weapons) go on top. Each part
knows its bone: while modelling, a shape's "material" is the number of the bone. What glows goes into a second mesh, NAME_glow.bin.
Creatures look along -y in Blender, and stand on z = 0. Their bones are the same for every creature of a kind, so one animation
(CreaturePose.java) fits all of them.
"""
import pathlib
import struct
import sys

sys.path.insert(0, str(pathlib.Path(__file__).parent))
from common import *
from mathutils.kdtree import KDTree

ROOT_, SPINE, HEAD, R_ARM, R_FORE, L_ARM, L_FORE, R_THIGH, R_SHIN, L_THIGH, L_SHIN, CAPE = range(12)  # two legs; his right is -x
BODY, NECK, QHEAD, FR, FR2, FL, FL2, BR, BR2, BL, BL2, TAIL = range(12)  # four legs
RNG = random.Random(1)


class Creature:
    def __init__(self, bones, voxel, budget):
        self.bones, self.voxel, self.budget = bones, voxel, budget  # bones: (parent, head, tail)
        self.soft, self.hard, self.glow = Shape(), Shape(), Shape()

    def limb(self, bone, pts, radii, colour, sides=9, hard=False, flat=1.0):
        (self.hard if hard else self.soft).add(*tube(pts, radii, sides, flat=flat), rgb(colour), bone)

    def lump(self, bone, at, r, colour, squash=(1, 1, 1), rough=0.12, hard=False, detail=2, seed=None):
        (self.hard if hard else self.soft).add(*blob(at, r, RNG.random() * 99 if seed is None else seed, rough, detail, squash), rgb(colour), bone)

    def eye(self, bone, at, r, colour, squash=(1, 1, 1)):
        self.glow.add(*blob(at, r, 1, 0.02, 1, squash), rgb(colour), bone)

    def plate(self, bone, at, size, colour, way=(0, 0, 1), dome=0.5, cover=0.55, sides=10):
        """A piece of armour: part of a shell, with a rim."""
        m = aim(at, way)
        rings = [(math.sin(a), math.cos(a)) for a in (0.02, 0.45, 0.9, 1.3, 1.3 + cover)]
        v, f = [], []
        for k, (r, z) in enumerate(rings):
            grow = 1.06 if k == len(rings) - 1 else 1
            v += [Vector((math.cos(i / sides * math.tau) * r * size[0] * grow, math.sin(i / sides * math.tau) * r * size[1] * grow, z * size[2])) for i in range(sides)]
        for k in range(len(rings) - 1):
            f += [(k * sides + i, k * sides + (i + 1) % sides, (k + 1) * sides + (i + 1) % sides, (k + 1) * sides + i) for i in range(sides)]
        both = f + [tuple(reversed(x)) for x in f]
        self.hard.add(*moved((v, [tuple(reversed(x)) for x in f]), m), rgb(colour), bone)
        self.hard.add(*moved(([p * 0.95 for p in v], f), m), rgb(colour) * 0.4, bone)

    def rag(self, bone, at, way, out, length, width, colour, rows=4):
        """A torn strip of cloth."""
        at, way, out = Vector(at), Vector(way).normalized() * width / 2, Vector(out)
        v = []
        for k in range(rows + 1):
            t = k / rows
            c = at + Vector((0, 0, -length * t)) + out * t ** 1.5 * length
            j = RNG.uniform(0.75, 1.05) * (1 - 0.35 * t ** 3)
            v += [c - way * j + Vector((0, 0, RNG.uniform(-0.1, 0.1) * width * t)), c + Vector((0, 0.02 * width, 0)), c + way * j + Vector((0, 0, RNG.uniform(-0.1, 0.1) * width * t))]
        v.append(at + Vector((RNG.gauss(0, 0.1) * width, 0, -length * 1.12)) + out * 1.15 * length)
        f = [(k * 3 + i, k * 3 + i + 1, k * 3 + i + 4, k * 3 + i + 3) for k in range(rows) for i in range(2)] + [(rows * 3, rows * 3 + 1, len(v) - 1), (rows * 3 + 1, rows * 3 + 2, len(v) - 1)]
        self.hard.add(v, f, rgb(colour) * RNG.uniform(0.85, 1.1), bone)
        self.hard.add([p + Vector((0, 0.012, 0)) for p in v], [tuple(reversed(x)) for x in f], rgb(colour) * 0.6, bone)

    def spikes(self, bone, points, length, r, colour, way=(0, 0, 1), spread=0.5, hard=True, sides=5):
        for p in points:
            d = (Vector(way) + Vector([RNG.gauss(0, spread) for _ in range(3)])).normalized()
            l = length * RNG.uniform(0.5, 1.2)
            self.limb(bone, [Vector(p) - d * r, Vector(p) + d * l * 0.5, Vector(p) + d * l + Vector((0, 0, -0.1 * l))], [r, r * 0.6, 0.004], colour, sides, hard)

    def shards(self, bone, points, length, r, colours, way=(0, 0, 1), spread=0.35, glow=True):
        for p in points:
            d = Vector(way) + Vector([RNG.gauss(0, spread) for _ in range(3)])
            (self.glow if glow else self.hard).add(*moved(crystal(length * RNG.uniform(0.45, 1.15), r * RNG.uniform(0.7, 1.2), 5, RNG), aim(Vector(p) - d.normalized() * r, d)), rgb(RNG.choice(colours)), bone)

    def antler(self, bone, at, way, length, r, colour, side, tines=4, glow=None):
        pts = wander(RNG, at, way, length, 6, 0.05, (side * 0.1, 0.06, 0.12))
        self.limb(bone, pts, taper(r, r * 0.3, 7), colour, 6, True)
        for k in range(tines):
            p = pts[1 + k % 5]
            e = p + Vector((side * RNG.uniform(-0.05, 0.3), -RNG.uniform(0.1, 0.4), RNG.uniform(0.5, 1))).normalized() * length * RNG.uniform(0.25, 0.45)
            self.limb(bone, [p, p.lerp(e, 0.5) + Vector((0, -0.02, 0)), e], [r * 0.6, r * 0.4, 0.004], colour, 5, True)
            if glow:
                self.eye(bone, e, r * 0.75, glow)

    def blade(self, bone, hand, way, length, width, colour, glow=None, axe=0):
        m = aim(hand, way)
        t = width * 0.25
        v = [(-width, 0, 0.08), (0, -t, 0.08), (width, 0, 0.08), (0, t, 0.08), (-width * 0.8, 0, length * 0.85), (0, -t, length * 0.85), (width * 0.8, 0, length * 0.85), (0, t, length * 0.85), (0, 0, length)]
        f = [(0, 1, 5, 4), (1, 2, 6, 5), (2, 3, 7, 6), (3, 0, 4, 7), (4, 5, 8), (5, 6, 8), (6, 7, 8), (7, 4, 8)]
        if axe:
            self.hard.add(*moved(tube([(0, 0, -length * 0.4), (0, 0, length)], [width * 0.22, width * 0.2], 6), m), rgb("#3a2a20"), bone)
            for s in (-1, 1) if axe > 1 else (1,):
                e = [(s * math.sin(a) * width * 2.2, math.cos(a) * width * 2.6) for a in (0.35, 0.8, 1.25, 1.7, 2.2, 2.7)]
                v = [(0, t, length * 0.8 + width * 0.7), (0, -t, length * 0.8 + width * 0.7), (0, t, length * 0.8 - width * 0.7), (0, -t, length * 0.8 - width * 0.7)] + [(x, 0, length * 0.8 + z * 0.8) for x, z in e]
                f = [(0, 4 + k, 5 + k) if k < 3 else (2, 4 + k, 5 + k) for k in range(5)] + [(0, 7, 2)]
                g = [(1, 5 + k, 4 + k) if k < 3 else (3, 5 + k, 4 + k) for k in range(5)] + [(1, 3, 7)]
                self.hard.add(*moved((v, f + g + [tuple(reversed(x)) for x in f + g]), m), rgb(colour), bone)
            self.hard.add(*moved(tube([(0, 0, length * 0.95), (0, 0, length * 1.2)], [width * 0.35, 0.005], 4), m), rgb(colour), bone)
            return
        (self.glow if glow else self.hard).add(*moved((v, f), m), rgb(glow or colour), bone)
        self.hard.add(*moved(tube([(-width * 2.6, 0, 0), (0, 0, 0.06), (width * 2.6, 0, 0)], [width * 0.25, width * 0.5, width * 0.25], 6), m), rgb(colour) * 0.55, bone)
        self.hard.add(*moved(tube([(0, 0, 0.05), (0, 0, -length * 0.2)], [width * 0.34, width * 0.3], 6), m), rgb("#33241a"), bone)
        self.hard.add(*moved(blob((0, 0, -length * 0.22), width * 0.5, 1, 0.1, 1), m), rgb(colour) * 0.7, bone)


# ---------------------------------------------------------------- two legs

def two_legs(h, shoulder=0.13, hip=0.06, arm=0.40, hunch=0.0, knee=0.02):
    """Joints of a standing figure. hunch pushes chest and head forward."""
    s, p = shoulder * h, hip * h
    j = dict(pelvis=(0, 0, 0.5 * h), waist=(0, -hunch * 0.15 * h, 0.58 * h), chest=(0, -hunch * 0.5 * h, 0.73 * h), neck=(0, -hunch * 0.85 * h, 0.83 * h), head=(0, -hunch * 1.2 * h, 0.91 * h))
    for side, x in (("r", -1), ("l", 1)):
        j[side + "_shoulder"] = (x * s, -hunch * 0.6 * h, 0.79 * h)
        j[side + "_elbow"] = (x * (s + 0.05 * h), -hunch * 0.6 * h + 0.02 * h, (0.79 - arm * 0.47) * h)
        j[side + "_hand"] = (x * (s + 0.06 * h), -hunch * 0.6 * h - 0.05 * h, (0.79 - arm) * h)
        j[side + "_hip"] = (x * p, 0, 0.49 * h)
        j[side + "_knee"] = (x * p * 1.15, -knee * h, 0.265 * h)
        j[side + "_foot"] = (x * p * 1.2, 0.01 * h, 0.035 * h)
    j = {k: Vector(v) for k, v in j.items()}
    bones = [(-1, j["pelvis"], j["waist"]), (0, j["waist"], j["neck"]), (1, j["neck"], j["head"] + Vector((0, 0, 0.06 * h)))]
    for s_ in ("r", "l"):
        bones += [(1, j[s_ + "_shoulder"], j[s_ + "_elbow"]), (len(bones), j[s_ + "_elbow"], j[s_ + "_hand"])]
    for s_ in ("r", "l"):
        bones += [(0, j[s_ + "_hip"], j[s_ + "_knee"]), (len(bones), j[s_ + "_knee"], j[s_ + "_foot"])]
    bones.append((1, j["neck"] + Vector((0, 0.06 * h, -0.03 * h)), j["pelvis"] + Vector((0, 0.12 * h, -0.2 * h))))
    return j, bones


def flesh(c, j, h, colour, bulk=1.0, limb=1.0, chest=1.0, foot=True, hands=True):
    b = h * 0.05 * bulk
    c.limb(ROOT_, [j["pelvis"] - Vector((0, 0, b * 0.8)), j["pelvis"], j["waist"]], [b * 1.25, b * 1.6, b * 1.35], colour, flat=0.85)
    c.limb(SPINE, [j["waist"], j["waist"].lerp(j["chest"], 0.5), j["chest"], j["neck"] - Vector((0, 0, b * 0.5)), j["neck"]], [b * 1.35, b * 1.7 * chest, b * 2.1 * chest, b * 1.3, b * 0.75], colour, flat=0.78)
    for s, a, f, t, sh in (("r", R_ARM, R_FORE, R_THIGH, R_SHIN), ("l", L_ARM, L_FORE, L_THIGH, L_SHIN)):
        S, E, H, P, K, F = (j[f"{s}_{k}"] for k in ("shoulder", "elbow", "hand", "hip", "knee", "foot"))
        r = h * 0.03 * limb
        c.lump(a, S, r * 1.5 * (0.5 + 0.5 * bulk), colour)
        c.limb(a, [j["chest"].lerp(S, 0.55) + Vector((0, 0, r * 0.6)), S, S.lerp(E, 0.35), S.lerp(E, 0.75), E], [r * 1.3, r * 1.35, r * 1.25, r * 0.9, r * 0.85], colour)
        c.limb(f, [E, E.lerp(H, 0.3), E.lerp(H, 0.8), H], [r * 0.85, r * 1.05, r * 0.7, r * 0.6], colour)
        if hands:
            c.lump(f, H - Vector((0, 0, r * 0.7)), r * 1.05, colour, (0.75, 0.9, 1.2))
            for k in range(4):
                x = (k - 1.5) * r * 0.45
                c.limb(f, [H + Vector((0, x, -r * 1.2)), H + Vector((0, x - r * 0.25, -r * 2.2)), H + Vector((0, x - r * 0.6, -r * 2.9))], [r * 0.3, r * 0.25, r * 0.14], colour, 5)
        c.limb(t, [P + Vector((0, 0, r)), P.lerp(K, 0.35), P.lerp(K, 0.8), K], [r * 1.6, r * 1.75, r * 1.2, r * 1.1], colour)
        c.limb(sh, [K, K.lerp(F, 0.3) + Vector((0, r * 0.4, 0)), K.lerp(F, 0.8), F], [r * 1.1, r * 1.25, r * 0.8, r * 0.75], colour)
        if foot:
            c.limb(sh, [F + Vector((0, r * 0.9, -r * 0.3)), F + Vector((0, -r, -r * 0.35)), F + Vector((0, -r * 3.0, -r * 0.65))], [r * 0.8, r * 0.95, r * 0.5], colour, 8)


def armour(c, j, h, steel, trim, cloth, bulk=1.0, helm="slit", glow="#7fd0ff"):
    u = h * 0.05 * bulk
    n = len(c.hard.v)
    P, W_, C, N, H = (j[k] for k in ("pelvis", "waist", "chest", "neck", "head"))
    c.limb(SPINE, [W_, W_.lerp(C, 0.45), C, C.lerp(N, 0.55), N], [u * 1.75, u * 2.15, u * 2.75, u * 2.3, u * 1.15], steel, 12, True, 0.8)
    c.limb(SPINE, [C + Vector((0, -u * 2.0, -u * 1.6)), C + Vector((0, -u * 2.4, 0)), N + Vector((0, -u * 1.1, -u * 0.2))], [u * 0.12, u * 0.3, u * 0.12], trim, 6, True)
    c.limb(ROOT_, [P + Vector((0, 0, -u * 0.4)), W_ + Vector((0, 0, u * 0.2))], [u * 2.1, u * 1.85], "#2c211a", 12, True, 0.85)
    for k in range(10):  # skirt
        a = k / 10 * math.tau
        d = Vector((math.cos(a) * 1.0, math.sin(a) * 0.85, 0))
        bone = R_THIGH if d.x < -0.45 else L_THIGH if d.x > 0.45 else ROOT_
        c.rag(bone, P + d * u * 2.0 + Vector((0, 0, u * 0.3)), (-d.y, d.x, 0), d * 0.22, h * RNG.uniform(0.2, 0.3), u * 1.5, cloth)
    for s, x, a, f, t, sh in (("r", -1, R_ARM, R_FORE, R_THIGH, R_SHIN), ("l", 1, L_ARM, L_FORE, L_THIGH, L_SHIN)):
        S, E, Hd, Pp, K, F = (j[f"{s}_{k}"] for k in ("shoulder", "elbow", "hand", "hip", "knee", "foot"))
        for k in range(3):
            c.plate(a, S + Vector((x * u * 0.35 * k, 0, u * 0.55 - k * u * 0.65)), (u * (1.55 - k * 0.15), u * (1.6 - k * 0.15), u * 1.15), steel if k else trim, (x * 0.75, 0, 1))
        c.limb(a, [S.lerp(E, 0.3), S.lerp(E, 0.9)], [u * 0.95, u * 0.8], steel, 8, True)
        c.plate(a, E, (u * 0.95, u * 0.95, u * 0.8), steel, (x * 0.4, 1, 0))
        c.limb(f, [E.lerp(Hd, 0.12), E.lerp(Hd, 0.3), E.lerp(Hd, 0.95)], [u * 0.82, u * 0.98, u * 0.72], steel, 8, True)
        c.lump(f, Hd - Vector((0, 0, u * 0.4)), u * 0.75, steel, (0.8, 0.95, 1.1), 0.1, True)
        c.limb(t, [Pp.lerp(K, 0.2), Pp.lerp(K, 0.9)], [u * 1.25, u * 0.95], steel, 8, True)
        c.plate(sh, K + Vector((0, -u * 0.2, 0)), (u * 1.0, u * 1.0, u * 0.9), trim, (0, -1, 0.25))
        c.limb(sh, [K.lerp(F, 0.1), K.lerp(F, 0.35), F], [u * 0.9, u * 1.05, u * 0.75], steel, 8, True)
        c.limb(sh, [F + Vector((0, u * 0.8, -u * 0.1)), F + Vector((0, -u * 0.9, -u * 0.1)), F + Vector((0, -u * 2.2, -u * 0.35))], [u * 0.7, u * 0.8, u * 0.25], steel, 8, True, 0.8)
    r = h * 0.066 * (0.6 + 0.4 * bulk)
    if helm == "slit":
        c.limb(HEAD, [N + Vector((0, 0, -r * 0.1)), H + Vector((0, 0, -r * 0.5)), H + Vector((0, 0, r * 0.35)), H + Vector((0, 0.1 * r, r * 1.05)), H + Vector((0, 0.15 * r, r * 1.35))], [r * 0.85, r * 1.08, r * 1.12, r * 0.75, r * 0.1], steel, 12, True)
        c.limb(HEAD, [H + Vector((0, -r * 1.05, r * 1.0)), H + Vector((0, -r * 1.28, 0)), H + Vector((0, -r * 1.0, -r * 0.8))], [r * 0.08, r * 0.17, r * 0.08], trim, 5, True)
        for x in (-1, 1):
            c.hard.add(*blob(H + Vector((x * r * 0.5, -r * 0.93, r * 0.16)), r * 0.36, 1, 0.02, 1, (1.2, 0.45, 0.42)), rgb("#050505"), HEAD)
            c.eye(HEAD, H + Vector((x * r * 0.48, -r * 1.06, r * 0.16)), r * 0.15, glow, (1.5, 0.6, 0.65))
        for k in range(6):
            c.lump(HEAD, H + Vector(((k % 3 - 1) * r * 0.3, -r * 1.1 + abs(k % 3 - 1) * 0.06 * r, -r * (0.35 + 0.22 * (k // 3)))), r * 0.06, "#050505", hard=True, detail=1)


def cape(c, j, h, colour, length=0.62, width=0.3, strips=5):
    for k in range(strips):
        x = (k / (strips - 1) - 0.5) * width * h
        c.rag(CAPE, j["neck"] + Vector((x, 0.07 * h, -0.02 * h)), (1, 0, 0), (x * 0.25, 0.2, 0), h * length * RNG.uniform(0.85, 1.05), width * h / strips * 1.5, colour, 6)


def knight(h, steel, trim, cloth, glow, weapon="sword", bulk=1.0, shield=True, skin="#5a5048"):
    j, bones = two_legs(h, 0.125 * (0.7 + 0.3 * bulk), 0.06, 0.39)
    c = Creature(bones, h / 70, 7500)
    flesh(c, j, h, skin, 0.9 * bulk)
    armour(c, j, h, steel, trim, cloth, bulk, "slit", glow)
    cape(c, j, h, cloth)
    H = j["r_hand"] - Vector((0, 0.02 * h, 0.03 * h))
    if weapon == "sword":
        c.blade(R_FORE, H, (0, -1, 0.28), h * 0.55, h * 0.026, steel)
    else:
        c.blade(R_FORE, H, (0, -0.75, 0.75), h * 0.7, h * 0.075, steel, axe=2)
    if shield:
        m = Matrix.Translation(j["l_hand"] + Vector((0.07 * h, -0.02 * h, 0.06 * h))) @ Matrix.Rotation(math.pi / 2, 4, "Z") @ Matrix.Rotation(-0.1, 4, "X")
        outline = [(-0.1, 0.17), (0, 0.2), (0.1, 0.17), (0.115, 0), (0.075, -0.15), (0, -0.25), (-0.075, -0.15), (-0.115, 0)]
        v = [Vector((x * h, 0, z * h)) for x, z in outline] + [Vector((0, -0.04 * h, 0)), Vector((0, 0.015 * h, 0))]
        f = [(k, (k + 1) % 8, 8) for k in range(8)] + [((k + 1) % 8, k, 9) for k in range(8)]
        c.hard.add(*moved((v, f), m), rgb(steel) * 0.9, L_FORE)
        for k in range(8):
            c.hard.add(*moved(tube([v[k], v[(k + 1) % 8]], [h * 0.009] * 2, 5), m), rgb(trim), L_FORE)
        c.hard.add(*moved(blob((0, -0.04 * h, 0), h * 0.03, 1, 0.05, 1), m), rgb(trim), L_FORE)
    return c


def king(h, steel, trim, cloth, glow, sword_glow, crown, growth):
    """A boss: a knight grown huge, with a crown."""
    c = knight(h, steel, trim, cloth, glow, "none-", 1.35, False)
    c.hard = Shape()
    c.glow = Shape()
    j, c.bones = two_legs(h, 0.15, 0.065, 0.42, 0.06)
    c.soft = Shape()
    c.voxel, c.budget = h / 80, 13000
    flesh(c, j, h, "#4c443e", 1.2, 1.15)
    armour(c, j, h, steel, trim, cloth, 1.35, "slit", glow)
    cape(c, j, h, cloth, 0.78, 0.42, 7)
    H = j["head"]
    r = h * 0.075
    for k in range(9):
        a = math.pi * (0.5 + k / 9 * 2)
        d = Vector((math.cos(a), math.sin(a), 0))
        p = H + d * r * 1.05 + Vector((0, 0, r * 0.65))
        (c.glow if crown.startswith("!") else c.hard).add(*tube([p, p + d * r * 0.25 + Vector((0, 0, r * 0.8)), p + d * r * (0.45 + 0.2 * (k % 2)) + Vector((0, 0, r * (1.5 + (k % 2) * 0.9)))], [r * 0.2, r * 0.15, 0.005], 5), rgb(crown.lstrip("!")), HEAD)
    c.limb(HEAD, [H + Vector((math.cos(a) * r * 1.12, math.sin(a) * r * 1.12, r * 0.62)) for a in [k / 12 * math.tau for k in range(13)]], [r * 0.13] * 13, trim, 5, True)
    for side, b in ((-1, R_ARM), (1, L_ARM)):
        S = j["r_shoulder" if side < 0 else "l_shoulder"]
        c.shards(b, [S + Vector((side * 0.03 * h, RNG.uniform(-0.04, 0.05) * h, 0.04 * h)) for _ in range(6)], h * 0.13, h * 0.014, growth, (side * 0.8, 0.2, 1), 0.4, False)
    c.blade(R_FORE, j["r_hand"] - Vector((0, 0.02 * h, 0.03 * h)), (0, -1, 0.22), h * 0.78, h * 0.04, steel, sword_glow)
    return c


def ghoul(h, skin, dark, glow):
    """Flayed and bent over, with arms down to the ground and a head that is all mouth."""
    j, bones = two_legs(h, 0.12, 0.06, 0.56, 0.2, 0.06)
    c = Creature(bones, h / 85, 7000)
    flesh(c, j, h, skin, 0.75, 0.8, 1.1)
    N, H, C = j["neck"], j["head"], j["chest"]
    r = h * 0.07
    for k in range(7):  # spine and ribs show through
        p = j["pelvis"].lerp(j["neck"], k / 6) + Vector((0, h * 0.068, h * 0.01))
        c.limb(SPINE if k > 1 else ROOT_, [p, p + Vector((0, h * 0.045, h * 0.02))], [h * 0.016, h * 0.005], "#c9b490", 5, True)
        if 1 < k < 6:
            for s in (-1, 1):
                c.limb(SPINE, [p + Vector((0, -0.01 * h, 0)), p + Vector((s * h * 0.085, -h * 0.05, -h * 0.015)), p + Vector((s * h * 0.06, -h * 0.13, -h * 0.03))], [h * 0.011, h * 0.012, h * 0.006], "#b89a7c", 5)
    c.limb(HEAD, [N, H, H + Vector((0, -r * 0.5, r * 0.2))], [r * 0.6, r * 0.75, r * 0.9], skin)
    for k in range(9):  # the mouth opens like a flower
        a = k / 9 * math.tau
        d = Vector((math.cos(a), -0.35, math.sin(a)))
        p = H + Vector((0, -r * 0.6, r * 0.1))
        e = p + d * r * 1.5 + Vector((0, -r * 1.1, 0))
        c.limb(HEAD, [p, p + d * r * 1.0 + Vector((0, -r * 0.4, 0)), e], [r * 0.4, r * 0.36, r * 0.1], dark, 6)
        for t in (0.45, 0.65, 0.85):
            q = p.lerp(e, t) + d * r * 0.2
            c.limb(HEAD, [q, q + Vector((-d.x * r * 0.5, -r * 0.18, -d.z * r * 0.5))], [r * 0.085, 0.003], "#e0d2ac", 4, True)
    c.eye(HEAD, H + Vector((0, -r * 1.0, r * 0.1)), r * 0.42, glow, (1, 0.5, 1))
    for s, b in (("r", R_FORE), ("l", L_FORE)):
        q = j[s + "_hand"]
        for k in range(4):
            x = (k - 1.5) * h * 0.016
            c.limb(b, [q + Vector((0, x, -h * 0.05)), q + Vector((0, x - h * 0.03, -h * 0.11)), q + Vector((0, x - h * 0.07, -h * 0.16))], [h * 0.013, h * 0.011, 0.002], "#d9c9a0", 5, True)
    return c


def treeman(h, bark, pale, glow, crown=False):
    j, bones = two_legs(h, 0.14, 0.075, 0.5, 0.1, 0.03)
    c = Creature(bones, h / 80, 12000 if crown else 8000)
    flesh(c, j, h, bark, 1.25, 1.0, 1.0, False, False)
    def strand(bone, a, b, r, n=4):
        for _ in range(n):  # wood fibres wound round a limb
            o = [Vector([RNG.gauss(0, r * 0.8) for _ in range(3)]) for _ in range(3)]
            c.limb(bone, [a + o[0], a.lerp(b, 0.5) + o[1], b + o[2]], [r * 0.5, r * 0.62, r * 0.36], RNG.choice([bark, pale]), 6)
    for a, b, bone, r in ((j["pelvis"], j["chest"], SPINE, 0.05), (j["chest"], j["neck"], SPINE, 0.045), (j["r_shoulder"], j["r_elbow"], R_ARM, 0.026), (j["r_elbow"], j["r_hand"], R_FORE, 0.028), (j["l_shoulder"], j["l_elbow"], L_ARM, 0.026), (j["l_elbow"], j["l_hand"], L_FORE, 0.028),
                          (j["r_hip"], j["r_knee"], R_THIGH, 0.034), (j["r_knee"], j["r_foot"], R_SHIN, 0.032), (j["l_hip"], j["l_knee"], L_THIGH, 0.034), (j["l_knee"], j["l_foot"], L_SHIN, 0.032)):
        strand(bone, a, b, r * h, 5 if bone == SPINE else 4)
    for s, f, sh in (("r", R_FORE, R_SHIN), ("l", L_FORE, L_SHIN)):
        for k in range(5):
            a = k / 5 * math.tau
            q = j[s + "_foot"]
            c.limb(sh, [q + Vector((0, 0, 0.04 * h)), q + Vector((math.cos(a) * 0.06 * h, math.sin(a) * 0.06 * h, 0)), q + Vector((math.cos(a) * 0.12 * h, math.sin(a) * 0.12 * h, -0.03 * h))], [0.025 * h, 0.018 * h, 0.004 * h], bark, 6)
            q = j[s + "_hand"]
            e = q + Vector((RNG.gauss(0, 0.03), RNG.gauss(-0.03, 0.03), -RNG.uniform(0.1, 0.17))) * h
            c.limb(f, [q, q.lerp(e, 0.5) + Vector((0, -0.015 * h, 0)), e], [0.02 * h, 0.013 * h, 0.002 * h], pale, 5, True)
    H, r = j["head"], 0.07 * h
    c.limb(HEAD, [j["neck"], H, H + Vector((0, 0, r * 0.9)), H + Vector((0, 0.2 * r, r * 1.6))], [r * 0.8, r * 1.05, r * 0.85, r * 0.3], bark)
    for x in (-1, 1):
        c.lump(HEAD, H + Vector((x * r * 0.42, -r * 0.92, r * 0.3)), r * 0.34, "#090806", (1, 0.5, 1.1), 0.1, True)
        c.eye(HEAD, H + Vector((x * r * 0.42, -r * 1.05, r * 0.28)), r * 0.15, glow)
    c.lump(HEAD, H + Vector((0, -r * 0.95, -r * 0.35)), r * 0.4, "#090806", (0.9, 0.45, 1.3), 0.2, True)
    for side in (-1, 1):
        for k in range(3 if crown else 1):
            c.antler(HEAD, H + Vector((side * r * 0.5, 0.1 * r * k, r * 0.9)), (side * (0.6 + 0.4 * k), 0.15 * k, 1), h * (0.28 if crown else 0.16), h * 0.016, pale, side, 5, glow if crown else None)
    for _ in range(14 if crown else 8):  # branches on his back
        p = j["waist"].lerp(j["neck"], RNG.random()) + Vector((RNG.gauss(0, 0.06), 0.07, 0)) * h
        q = wander(RNG, p, (RNG.gauss(0, 0.6), 1, RNG.uniform(0.2, 1.2)), h * RNG.uniform(0.12, 0.3), 4, 0.25)
        c.limb(SPINE, q, taper(0.016 * h, 0.003 * h, 5), pale, 5, True)
    for _ in range(16):  # moss
        p = j["chest"].lerp(RNG.choice([j["l_elbow"], j["r_elbow"], j["pelvis"]]), RNG.random())
        c.rag(SPINE, p + Vector((RNG.gauss(0, 0.04), -0.09, 0)) * h, (1, RNG.gauss(0, 0.5), 0), (0, 0, 0), h * RNG.uniform(0.06, 0.16), h * 0.035, "#4b5a2a", 2)
    return c


def golem(h, stone, light, crystals_, boss=False):
    j, bones = two_legs(h, 0.2, 0.1, 0.56, 0.08, 0.02)
    c = Creature(bones, h / 70, 11000 if boss else 7500)
    def rock(bone, a, r, sq=(1, 1, 1)):
        c.hard.add(*blob(a, r * h, RNG.random() * 99, 0.45, 2, sq), rgb(stone) * RNG.uniform(0.75, 1.25), bone)
    c.limb(SPINE, [j["pelvis"], j["chest"], j["neck"]], [0.08 * h, 0.1 * h, 0.05 * h], stone)
    for k in range(9):
        a = k / 9 * math.tau
        rock(SPINE, j["chest"] + Vector((math.cos(a) * 0.11, math.sin(a) * 0.08, RNG.uniform(-0.06, 0.06))) * h, 0.085)
    rock(SPINE, j["chest"] + Vector((0, 0, 0.05 * h)), 0.15, (1.15, 0.85, 0.8))
    for k in range(5):
        a = k / 5 * math.tau
        rock(ROOT_, j["pelvis"] + Vector((math.cos(a) * 0.07, math.sin(a) * 0.06, 0.02)) * h, 0.075)
    for s, a, f, t, sh in (("r", R_ARM, R_FORE, R_THIGH, R_SHIN), ("l", L_ARM, L_FORE, L_THIGH, L_SHIN)):
        S, E, H_, P, K, F = (j[f"{s}_{k}"] for k in ("shoulder", "elbow", "hand", "hip", "knee", "foot"))
        rock(a, S + Vector((0, 0, 0.02 * h)), 0.095); rock(a, S.lerp(E, 0.6), 0.06, (0.9, 0.9, 1.2)); rock(f, E.lerp(H_, 0.25), 0.066); rock(f, E.lerp(H_, 0.7), 0.085, (1, 1, 1.1))
        rock(f, H_ - Vector((0, 0.01 * h, 0.02 * h)), 0.08)
        rock(t, P.lerp(K, 0.4), 0.075, (0.9, 0.95, 1.3)); rock(sh, K.lerp(F, 0.3), 0.072, (0.9, 1, 1.2)); rock(sh, F + Vector((0, -0.02 * h, 0.02 * h)), 0.08, (1, 1.35, 0.6))
        for p0, p1, b in ((S, E, a), (E, H_, f), (P, K, t), (K, F, sh)):
            c.limb(b, [p0, p1], [0.035 * h, 0.032 * h], light)
        x = -1 if s == "r" else 1
        c.shards(f, [E.lerp(H_, RNG.uniform(0.2, 0.9)) + Vector((x * 0.05, 0.02, 0)) * h for _ in range(5)], 0.13 * h, 0.016 * h, crystals_, (x, 0.4, 0.5))
        c.shards(a, [S + Vector((x * 0.02, RNG.uniform(-0.04, 0.05), 0.05)) * h for _ in range(5)], 0.17 * h, 0.02 * h, crystals_, (x * 0.7, 0.2, 1))
    c.shards(SPINE, [j["waist"].lerp(j["neck"], RNG.uniform(0.2, 1)) + Vector((RNG.gauss(0, 0.07), 0.09, 0.02)) * h for _ in range(20 if boss else 12)], (0.34 if boss else 0.24) * h, 0.026 * h, crystals_, (0, 0.9, 0.9), 0.45)
    H, r = j["head"], 0.075 * h
    rock(HEAD, H, 0.078, (0.95, 1, 1)); rock(HEAD, H + Vector((0, -0.6 * r, -0.5 * r)), 0.05, (1.2, 0.9, 0.7)); rock(HEAD, H + Vector((0, -0.75 * r, 0.6 * r)), 0.036, (2.0, 0.8, 0.6))
    for x in (-1, 1):
        c.eye(HEAD, H + Vector((x * 0.42 * r, -1.02 * r, 0.14 * r)), 0.2 * r, crystals_[1], (1.2, 0.7, 0.7))
    c.eye(SPINE, j["chest"] + Vector((0, -0.145 * h, 0.01 * h)), 0.045 * h, crystals_[1], (1, 0.6, 1.3))
    if boss:
        for k in range(9):
            a = k / 9 * math.tau
            c.shards(HEAD, [H + Vector((math.cos(a) * 0.7 * r, math.sin(a) * 0.7 * r, 0.6 * r))], 0.2 * h, 0.014 * h, crystals_, (math.cos(a) * 0.6, math.sin(a) * 0.6, 1), 0.08)
    return c


def wraith(h, cloth, glow):
    j, bones = two_legs(h, 0.12, 0.06, 0.42, 0.12)
    c = Creature(bones, h / 80, 7000)
    N, H, C, P = j["neck"], j["head"], j["chest"], j["pelvis"]
    c.limb(SPINE, [P, j["waist"], C, N], [0.06 * h, 0.07 * h, 0.1 * h, 0.05 * h], cloth, 10, flat=0.8)
    c.limb(HEAD, [N + Vector((0, 0.02 * h, -0.03 * h)), H + Vector((0, 0.025 * h, 0)), H + Vector((0, 0.01 * h, 0.08 * h)), H + Vector((0, -0.05 * h, 0.115 * h))], [0.085 * h, 0.088 * h, 0.07 * h, 0.012 * h], cloth, 12)
    c.lump(HEAD, H + Vector((0, -0.055 * h, 0)), 0.062 * h, "#050404", (0.85, 0.6, 1.2), 0.03, True)
    skull_ = Shape(); skull(skull_, H + Vector((0, -0.055 * h, 0.0)), 0.105 * h, rgb("#8d8370"), glow=glow)
    for f, col, g in zip(skull_.f, skull_.c, skull_.g):
        (c.glow if g else c.hard).add([skull_.v[i] for i in f], [tuple(range(len(f)))], col, HEAD)
    for ring_, (r0, l, out) in enumerate(((0.1, 0.5, 0.2), (0.075, 0.62, 0.1), (0.12, 0.34, 0.3))):  # the robe, in rags
        for k in range(13):
            a = (k + ring_ * 0.5) / 13 * math.tau
            d = Vector((math.cos(a), math.sin(a) * 0.85, 0))
            bone = (R_THIGH if d.y < 0 else R_SHIN) if d.x < 0 else (L_THIGH if d.y < 0 else L_SHIN)
            c.rag(bone, P + d * r0 * h + Vector((0, 0, 0.06 * h)), (-d.y, d.x, 0), d * out, h * l * RNG.uniform(0.8, 1.1), 0.075 * h, cloth, 6)
    for s, a, f in (("r", R_ARM, R_FORE), ("l", L_ARM, L_FORE)):
        S, E, Hd = j[s + "_shoulder"], j[s + "_elbow"], j[s + "_hand"]
        c.limb(a, [C.lerp(S, 0.6), S, E], [0.05 * h, 0.05 * h, 0.04 * h], cloth)
        c.limb(f, [E, E.lerp(Hd, 0.6), E.lerp(Hd, 0.9)], [0.04 * h, 0.055 * h, 0.07 * h], cloth, 10)
        for k in range(5):
            x = (k - 2) / 2
            c.rag(f, E.lerp(Hd, 0.75) + Vector((x * 0.04 * h, 0.02 * h, 0)), (1, 0, 0), (0, 0.15, 0), h * RNG.uniform(0.12, 0.26), 0.04 * h, cloth, 3)
        for k in range(4):
            q = Hd + Vector(((k - 1.5) * 0.012 * h, 0, 0))
            c.limb(f, [E.lerp(Hd, 0.8), q, q + Vector((0, -0.02 * h, -0.06 * h))], [0.01 * h, 0.008 * h, 0.002 * h], "#b3a88f", 5, True)
    hand = j["r_hand"]
    way = Vector((0, -0.35, 1)).normalized()
    c.limb(R_FORE, [hand - way * 0.45 * h, hand, hand + way * 0.55 * h], [0.012 * h, 0.014 * h, 0.012 * h], "#33271d", 6, True)
    top = hand + way * 0.54 * h
    pts = [top + Vector((0, 0.03 * h, 0)), top + Vector((0, -0.12 * h, 0.07 * h)), top + Vector((0, -0.3 * h, 0.04 * h)), top + Vector((0, -0.43 * h, -0.1 * h))]
    v = [p + Vector((s * 0.006 * h * (1 - k / 4), 0, 0)) for k, p in enumerate(pts) for s in (-1, 1)] + [p + Vector((0, 0.01 * h, -0.07 * h * (1 - k / 3))) for k, p in enumerate(pts)]
    f = [(2 * k, 2 * k + 2, 9 + k, 8 + k) for k in range(3)] + [(2 * k + 3, 2 * k + 1, 8 + k, 9 + k) for k in range(3)] + [(2 * k + 1, 2 * k + 3, 2 * k + 2, 2 * k) for k in range(3)]
    c.hard.add(v, f + [tuple(reversed(x)) for x in f], rgb("#8f9499"), R_FORE)
    return c


# ---------------------------------------------------------------- four legs

def four_legs(h, length, fur, belly, hoof, glow, leg=0.55, bulk=1.0, neck=0.5, head=1.0, muzzle=1.0, tail=0.3):
    """h: height of the back. Joints of a beast that looks along -y."""
    b, l = h * leg, length
    chest, rump = Vector((0, -l * 0.34, h * 0.82)), Vector((0, l * 0.34, h * 0.84))
    nape = chest + Vector((0, -l * 0.14, neck * h * 0.62))
    face = nape + Vector((0, -h * 0.2 * head, h * 0.02))
    w = h * 0.13 * bulk
    bones = [(-1, Vector((0, 0, h * 0.8)), rump), (0, chest, nape), (1, nape, face)]
    feet = []
    for y, x in ((chest.y, -w), (chest.y, w), (rump.y, -w), (rump.y, w)):
        back = y > 0
        hip, knee, foot = Vector((x, y, h * 0.74)), Vector((x * 1.08, y + (h * 0.05 if back else -h * 0.02), b * 0.62)), Vector((x * 1.08, y + (h * 0.02 if back else 0), 0.03 * h))
        feet.append((hip, knee, foot, back))
        bones += [(0, hip, knee), (len(bones), knee, foot)]
    bones.append((0, rump + Vector((0, h * 0.1, h * 0.02)), rump + Vector((0, h * (0.1 + tail), -h * 0.2))))
    c = Creature(bones, h / 55, 6500)
    r = h * 0.2 * bulk
    c.limb(BODY, [chest + Vector((0, -r * 0.5, 0)), chest, Vector((0, 0, h * 0.8)), rump, rump + Vector((0, r * 0.6, 0))], [r * 0.7, r * 1.12, r * 0.98, r * 1.02, r * 0.6], fur, 12)
    c.lump(BODY, Vector((0, -l * 0.1, h * 0.72)), r * 0.92, belly, (0.85, 1.6, 0.9))
    c.limb(NECK, [chest + Vector((0, -r * 0.2, r * 0.25)), chest.lerp(nape, 0.55), nape], [r * 0.95, r * 0.66, r * 0.5], fur, 10)
    q = h * 0.1 * head
    c.lump(QHEAD, nape + Vector((0, -q * 0.3, q * 0.1)), q * 1.15, fur, (0.85, 1.1, 1))
    c.limb(QHEAD, [nape + Vector((0, -q * 0.5, 0)), nape + Vector((0, -q * (0.8 + muzzle), -q * 0.35)), nape + Vector((0, -q * (1.1 + 1.6 * muzzle), -q * 0.55))], [q * 0.85, q * 0.58, q * 0.42], fur, 9)
    for k, (hip, knee, foot, back) in enumerate(feet):
        u, d = 3 + 2 * k, 4 + 2 * k
        t = h * 0.06 * (0.6 + 0.4 * bulk)
        c.limb(u, [hip + Vector((0, 0, t)), hip.lerp(knee, 0.4), knee], [t * (2.3 if back else 1.9), t * 1.5, t * 0.95], fur)
        c.limb(d, [knee, knee.lerp(foot, 0.5) + Vector((0, h * 0.03 if back else 0, 0)), foot + Vector((0, 0, t * 0.5))], [t * 0.95, t * 0.62, t * 0.62], fur, 8)
        c.limb(d, [foot + Vector((0, t * 0.2, t * 0.5)), foot + Vector((0, -t * 0.5, -t * 0.3))], [t * 0.75, t * 0.9], hoof, 8, True)
    for x in (-1, 1):
        c.eye(QHEAD, nape + Vector((x * q * 0.72, -q * 1.0, q * 0.12)), q * 0.16, glow)
        c.limb(QHEAD, [nape + Vector((x * q * 0.6, q * 0.1, q * 0.8)), nape + Vector((x * q * 1.3, q * 0.3, q * 1.5))], [q * 0.3, 0.004], fur, 6)
    c.info = dict(chest=chest, rump=rump, nape=nape, q=q, r=r, h=h)
    return c


def tufted(c, bone, a, b, n, length, r, colour, way, spread=0.3, width=0.06):
    c.spikes(bone, [Vector(a).lerp(Vector(b), RNG.random()) + Vector((RNG.gauss(0, width), RNG.gauss(0, width * 0.5), RNG.gauss(0, width * 0.5))) for _ in range(n)], length, r, colour, way, spread)


def wolf():
    c = four_legs(1.0, 1.5, "#7e8891", "#a6afb5", "#2a2d31", "#8fe0ff", 0.62, 1.15, 0.28, 1.35, 1.0, 0.5)
    i = c.info
    tufted(c, NECK, i["chest"] + Vector((0, 0, 0.12)), i["nape"], 60, 0.24, 0.035, "#b9c3ca", (0, 0.9, 0.5), 0.5, 0.11)
    tufted(c, BODY, i["chest"] + Vector((0, 0, 0.2)), i["rump"] + Vector((0, 0, 0.17)), 55, 0.17, 0.03, "#69737c", (0, 0.9, 0.6), 0.35, 0.07)
    tufted(c, TAIL, i["rump"] + Vector((0, 0.1, 0.04)), i["rump"] + Vector((0, 0.55, -0.2)), 34, 0.2, 0.04, "#8f9aa3", (0, 1, -0.4), 0.3, 0.02)
    n, q = i["nape"], i["q"]
    c.limb(QHEAD, [n + Vector((0, -q * 0.7, -q * 0.7)), n + Vector((0, -q * 2.4, -q * 1.25))], [q * 0.42, q * 0.22], "#4c545b", 8)
    for k in range(7):
        for x in (-1, 1):
            t = n + Vector((x * q * 0.33, -q * (1.2 + k * 0.2), -q * 0.72))
            c.limb(QHEAD, [t, t + Vector((0, 0, -q * 0.38))], [q * 0.08, 0.003], "#e6e0cf", 4, True)
    c.shards(BODY, [i["chest"] + Vector((RNG.gauss(0, 0.07), 0.1, 0.18)) for _ in range(6)], 0.24, 0.028, ["#a9dcf5", "#d4f0ff"], (0, 0.5, 1), 0.3, False)
    return c


def elk(fur, mane, horn, glow, tips=None, h=1.6):
    c = four_legs(h, h * 1.15, fur, fur, "#1a1715", glow, 0.66, 0.85, 0.75, 1.15, 1.25, 0.16)
    i = c.info
    k = h / 1.6
    tufted(c, NECK, i["chest"] + Vector((0, -0.1 * k, 0.05 * k)), i["nape"] + Vector((0, -0.02, -0.1 * k)), 60, 0.27 * k, 0.035 * k, mane, (0, -0.35, -1), 0.35, 0.08 * k)
    tufted(c, BODY, i["chest"] + Vector((0, 0, 0.26 * k)), i["rump"] + Vector((0, 0, 0.24 * k)), 36, 0.16 * k, 0.03 * k, mane, (0, 1, 0.1), 0.35, 0.05)
    for s in (-1, 1):
        c.antler(QHEAD, i["nape"] + Vector((s * 0.06 * k, 0.02, 0.14 * k)), (s * 0.75, 0.35, 0.8), 0.95 * k, 0.04 * k, horn, s, 7, tips)
    return c


def hog():
    c = four_legs(0.72, 1.15, "#9c5650", "#c08a78", "#d5c7a2", "#ffce5a", 0.42, 1.7, 0.02, 1.7, 0.9, 0.12)
    i = c.info
    n, q = i["nape"], i["q"]
    skull_ = Shape()
    c.limb(QHEAD, [n + Vector((0, -q * 0.2, q * 0.55)), n + Vector((0, -q * 1.4, q * 0.18)), n + Vector((0, -q * 2.5, -q * 0.35))], [q * 0.62, q * 0.5, q * 0.4], "#d8caa6", 8, True)
    for x in (-1, 1):
        for k in (0, 1):
            t = n + Vector((x * q * 0.4, -q * (2.1 - k * 0.5), -q * 0.6))
            c.limb(QHEAD, [t, t + Vector((x * q * 0.5, -q * 0.2, q * 0.1)), t + Vector((x * q * 0.55, -q * 0.4, q * 0.9))], [q * 0.16, q * 0.14, 0.004], "#e2d6b4", 6, True)
    for k in range(6):
        y = -0.26 + k * 0.11
        for x in (-1, 1):
            c.limb(BODY, [Vector((x * 0.02, y, 0.86)), Vector((x * 0.2, y, 0.78)), Vector((x * 0.24, y + 0.02, 0.6)), Vector((x * 0.12, y, 0.44))], [0.02, 0.026, 0.024, 0.01], "#d8caa6", 5, True)
        c.limb(BODY, [Vector((0, y, 0.84)), Vector((0, y + 0.03, 0.96))], [0.035, 0.006], "#d8caa6", 5, True)
    return c


def ram():
    c = four_legs(1.15, 1.35, "#3d3835", "#2c2826", "#141212", "#ff8a2a", 0.5, 1.5, 0.35, 1.35, 1.0, 0.1)
    i = c.info
    n, q = i["nape"], i["q"]
    tufted(c, BODY, i["chest"] + Vector((0, 0, 0.05)), i["rump"] + Vector((0, 0, 0.05)), 150, 0.15, 0.055, "#55504b", (0, 0.3, -0.4), 1.1, 0.17)
    tufted(c, NECK, i["chest"], n, 60, 0.18, 0.05, "#4a4541", (0, -0.2, -1), 0.6, 0.12)
    for s in (-1, 1):
        pts = [n + Vector((s * (q * 0.5 + q * 0.16 * t), q * 0.5 + math.sin(t) * q * 1.5 * (1 - t * 0.09), q * 0.8 + (math.cos(t) - 1) * q * 1.5 * (1 - t * 0.09))) for t in np.linspace(0, 5.6, 13)]
        c.limb(QHEAD, pts, taper(q * 0.55, q * 0.07, 13), "#8d8069", 8, True)
        for k in range(2, 11, 2):
            c.eye(QHEAD, pts[k] + Vector((s * q * 0.42, 0, 0)), q * 0.1, "#ff6a1a")
    c.spikes(BODY, [Vector((RNG.gauss(0, 0.12), RNG.uniform(-0.4, 0.4), 1.1)) for _ in range(8)], 0.1, 0.03, "#1c1a19")
    for _ in range(14):
        a = RNG.random() * math.tau
        c.eye(BODY, Vector((math.cos(a) * 0.29, RNG.uniform(-0.4, 0.4), 0.92 + math.sin(a) * 0.22)), 0.028, "#ff6a1a")
    return c


# ---------------------------------------------------------------- many legs

def crawler(size, legs, skin, leg_colour, spread=1.0, rise=0.55, reach=1.25, voxel=70, budget=7000, body=(0.9, 1.1, 0.75), abdomen=1.0):
    """size: how high the body hangs. Bones: body, head, abdomen, then two for each leg, right and left in turn from the front."""
    z = size
    bones = [(-1, Vector((0, 0, z)), Vector((0, 0.1, z))), (0, Vector((0, -size * 0.45, z)), Vector((0, -size * 0.95, z))), (0, Vector((0, size * 0.35, z)), Vector((0, size * 1.1, z * 1.1)))]
    joints = []
    for k in range(legs // 2):
        a = math.pi * (0.24 + 0.52 * k / max(1, legs // 2 - 1))
        for s in (-1, 1):
            d = Vector((s * math.sin(a), -math.cos(a), 0))
            hip = Vector((0, 0, z)) + d * size * 0.35
            knee = hip + d * size * reach * 0.62 * spread + Vector((0, 0, size * rise))
            foot = hip + d * size * reach * 1.35 * spread
            foot.z = 0
            bones += [(0, hip, knee), (len(bones), knee, foot)]
            joints.append((hip, knee, foot))
    c = Creature(bones, size / voxel, budget)
    c.lump(0, (0, 0, z), size * 0.42, skin, body, 0.2, detail=3)
    for k, (hip, knee, foot) in enumerate(joints):
        u = 3 + 2 * k
        r = size * 0.1
        c.limb(u, [hip, hip.lerp(knee, 0.5), knee], [r * 1.15, r * 0.85, r * 0.75], leg_colour, 8)
        c.limb(u + 1, [knee, knee.lerp(foot, 0.4) + Vector((0, 0, size * 0.08)), foot], [r * 0.8, r * 0.5, r * 0.06], leg_colour, 8)
    c.info = dict(z=z, s=size, joints=joints)
    return c


def maw(c, at, r, depth, teeth, flesh_, tooth_, bone=1, glow=None, tall=1.0):
    """A round mouth full of teeth, looking along -y."""
    at = Vector(at)
    n = 14
    ring_ = [at + Vector((math.cos(a) * r, 0, math.sin(a) * r * tall)) for a in [k / n * math.tau for k in range(n + 1)]]
    c.limb(bone, ring_, [r * 0.3] * (n + 1), flesh_, 7)
    c.lump(bone, at + Vector((0, r * 0.35, 0)), r * 0.9, "#120404", (1, 0.4, tall), 0.05, True)
    for row in range(2):
        for k in range(teeth):
            a = (k + row * 0.5) / teeth * math.tau
            d = Vector((math.cos(a), 0, math.sin(a) * tall))
            p = at + d * r * (0.98 - row * 0.2) + Vector((0, -r * 0.16 + row * r * 0.3, 0))
            c.limb(bone, [p, p - d * r * 0.3 + Vector((0, -r * 0.3, 0)), p - d * r * 0.62 + Vector((0, -r * 0.34, 0))], [r * 0.1, r * 0.07, 0.004], tooth_, 5, True)
    if glow:
        c.eye(bone, at + Vector((0, r * 0.1, 0)), r * 0.4, glow, (1, 0.4, tall))


def flesh_crawler(size=0.75, legs=6, boss=False):
    c = crawler(size, legs, "#7a2a28", "#8f4a40", 1.0, 0.6, 1.3, 60 if not boss else 75, 12000 if boss else 7000, (1.1, 1.2, 0.95))
    s = size
    c.limb(1, [(0, -s * 0.2, s), (0, -s * 0.6, s * 1.02)], [s * 0.4, s * 0.36], "#7a2a28", 10)
    maw(c, (0, -s * 0.78, s * 1.02), s * 0.33, 0, 11, "#a03c36", "#e4d6ae", 1, "#ff3a1a" if boss else None, 1.25 if boss else 1.0)
    c.lump(2, (0, s * 0.62, s * 1.15), s * 0.5, "#8d322e", (0.95, 1.25, 0.9), 0.25, detail=3)
    for k in range(10 if not boss else 22):  # eyes all over
        a, b = RNG.uniform(0.2, math.pi - 0.2), RNG.uniform(-0.6, 1.4)
        p = Vector((math.cos(a) * s * 0.46, -s * 0.15 + b * s * 0.6, s * 1.08 + math.sin(a) * s * 0.42))
        c.hard.add(*blob(p, s * 0.085, 1, 0.02, 1), rgb("#e6dac0"), 2 if b > 0.7 else 0)
        c.eye(2 if b > 0.7 else 0, p + (p - Vector((0, p.y, s))).normalized() * s * 0.06, s * 0.048, "#ffb52e")
    c.spikes(2, [Vector((RNG.gauss(0, 0.2), RNG.uniform(0.3, 1.0), 1.55)) * s for _ in range(12)], s * 0.36, s * 0.045, "#d8c8a0", (0, 0.5, 1), 0.4)
    for hip, knee, foot in c.info["joints"]:
        i = 3 + 2 * c.info["joints"].index((hip, knee, foot))
        c.limb(i + 1, [knee + Vector((0, 0, s * 0.22)), knee, knee.lerp(foot, 0.6)], [0.004, s * 0.075, s * 0.03], "#d8c8a0", 6, True)
        c.limb(i + 1, [knee.lerp(foot, 0.55), foot + Vector((0, 0, -0.01))], [s * 0.05, 0.004], "#d8c8a0", 6, True)
    return c


def thorn_stalker():
    s = 0.8
    c = crawler(s, 8, "#33291c", "#4a3c28", 1.1, 0.75, 1.35, 60, 8000, (0.8, 1.2, 0.7))
    for _ in range(26):
        a = RNG.random() * math.tau
        p = wander(RNG, (math.cos(a) * 0.2, RNG.uniform(-0.3, 0.7), s + math.sin(a) * 0.16), (math.cos(a) * 0.4, 1, math.sin(a) * 0.3), 0.6, 4, 0.35)
        c.limb(RNG.choice((0, 2)), p, taper(0.045, 0.012, 5), RNG.choice(["#4a3c28", "#2a2116", "#5d4d33"]), 6)
    c.lump(2, (0, 0.55, s * 1.05), 0.34, "#2f2618", (0.9, 1.3, 0.85), 0.35, detail=3)
    for hip, knee, foot in c.info["joints"]:
        i = 3 + 2 * c.info["joints"].index((hip, knee, foot))
        c.spikes(i, [hip.lerp(knee, RNG.uniform(0.3, 1)) for _ in range(4)], 0.14, 0.018, "#6b5a3d", (0, 0, 1), 0.7)
        c.spikes(i + 1, [knee.lerp(foot, RNG.uniform(0, 0.7)) for _ in range(4)], 0.11, 0.015, "#6b5a3d", (0, 0, 1), 0.9)
    # it wears the skull of a deer
    at = Vector((0, -0.62, s * 1.12))
    c.limb(1, [at + Vector((0, 0.42, -0.1)), at + Vector((0, 0.1, 0))], [0.13, 0.1], "#33291c", 8)
    c.limb(1, [at + Vector((0, 0.1, 0.03)), at, at + Vector((0, -0.18, -0.09)), at + Vector((0, -0.42, -0.21))], [0.1, 0.135, 0.085, 0.05], "#cfc2a0", 9, True)
    for x in (-1, 1):
        c.lump(1, at + Vector((x * 0.095, -0.07, 0.02)), 0.05, "#070605", hard=True, detail=1)
        c.eye(1, at + Vector((x * 0.115, -0.1, 0.02)), 0.026, "#9dff6a")
        c.antler(1, at + Vector((x * 0.07, 0.06, 0.1)), (x * 0.9, 0.3, 0.8), 0.62, 0.028, "#b5a684", x, 5)
    return c


def crystal_spider(size=0.6, legs=8):
    cols = ["#8a5cff", "#b48cff", "#5aa0ff"]
    c = crawler(size, legs, "#241d38", "#342a52", 1.15, 0.8, 1.5, 55, 6500, (0.85, 1, 0.7))
    s = size
    c.limb(1, [(0, -s * 0.2, s), (0, -s * 0.62, s * 0.98)], [s * 0.26, s * 0.24], "#2c2445", 9)
    for x in (-1, 1):
        for k in range(3):
            c.eye(1, (x * s * (0.07 + 0.07 * k), -s * (0.84 - 0.05 * k), s * (1.04 + 0.07 * (k % 2))), s * (0.05 - 0.008 * k), "#d9b8ff")
        c.limb(1, [(x * s * 0.1, -s * 0.78, s * 0.9), (x * s * 0.16, -s * 1.0, s * 0.8), (x * s * 0.06, -s * 1.05, s * 0.58)], [s * 0.07, s * 0.055, 0.003], "#8f7fc0", 6, True)
    c.lump(2, (0, s * 0.72, s * 1.15), s * 0.46, "#241d38", (0.95, 1.2, 0.9), 0.2, detail=3)
    c.shards(2, [Vector((RNG.gauss(0, 0.2), RNG.uniform(0.35, 1.1), 1.42)) * s for _ in range(16)], s * 0.75, s * 0.075, cols, (0, 0.45, 1), 0.4)
    for hip, knee, foot in c.info["joints"]:
        c.shards(3 + 2 * c.info["joints"].index((hip, knee, foot)) + 1, [knee], s * 0.26, s * 0.04, cols, (0, 0, 1), 0.3)
    return c


def beetle():
    s = 0.34
    c = crawler(s, 6, "#2e2746", "#3f3660", 1.0, 0.25, 1.3, 45, 4500, (1.1, 1.3, 0.8))
    c.lump(0, (0, s * 0.25, s * 1.2), s * 0.8, "#3a3158", (0.95, 1.25, 0.72), 0.08, detail=3)
    c.limb(1, [(0, -s * 0.5, s), (0, -s * 1.05, s * 0.95)], [s * 0.42, s * 0.34], "#4a3f70", 9)
    for x in (-1, 1):
        c.eye(1, (x * s * 0.2, -s * 1.28, s * 1.1), s * 0.1, "#c9fff4")
        c.limb(1, wander(RNG, (x * s * 0.15, -s * 1.25, s * 1.2), (x * 0.7, -1, 0.9), s * 1.2, 4, 0.1, (x * 0.1, 0, 0.1)), taper(s * 0.05, s * 0.02, 5), "#6b5fa0", 5, True)
        c.eye(1, (x * s * 0.85, -s * 2.0, s * 2.0), s * 0.09, "#7ff0e0")
    c.shards(0, [Vector((RNG.gauss(0, 0.3), RNG.uniform(-0.3, 0.9), 1.7)) * s for _ in range(13)], s * 0.8, s * 0.13, ["#59e6d2", "#8ff7ff", "#b48cff"], (0, 0.3, 1), 0.5)
    return c


# ---------------------------------------------------------------- the creatures

VIOLET = ["#8a5cff", "#c9a8ff", "#5a8cff"]
CREATURES = {
    "hollow_knight": lambda: knight(1.95, "#6e7882", "#8f9aa3", "#2c3640", "#8fdcff"), "frost_wolf": wolf, "snow_elk": lambda: elk("#4d443d", "#c9ccc9", "#a39780", "#a8e6ff"),
    "frozen_king": lambda: king(4.2, "#5d6a77", "#a9bccb", "#1f2b38", "#9fe4ff", "#a8e4ff", "#cfeeff", ["#a9dcf5", "#d4f0ff", "#7fb8dc"]),
    "flayed_one": lambda: ghoul(2.15, "#8a3430", "#a8463c", "#ff5a2a"), "flesh_crawler": flesh_crawler, "bone_hog": hog, "great_maw": lambda: flesh_crawler(1.9, 8, True),
    "bark_walker": lambda: treeman(2.4, "#33291d", "#5e4d36", "#b6ff5a"), "thorn_stalker": thorn_stalker, "lantern_deer": lambda: elk("#3a3323", "#59622f", "#6b5c40", "#d8ff8a", "#ffd76a", 1.35),
    "elder_root": lambda: treeman(4.8, "#2a2218", "#54452f", "#d4ff5a", True), "crystal_golem": lambda: golem(2.3, "#2e2742", "#4a3f70", VIOLET), "crystal_spider": crystal_spider, "glow_beetle": beetle,
    "crystal_titan": lambda: golem(4.6, "#251f38", "#4a3f70", VIOLET, True), "ash_knight": lambda: knight(2.1, "#33302e", "#5c4a3a", "#1c1513", "#ff7a1e", "axe", 1.15, False, "#1c1816"),
    "ash_wraith": lambda: wraith(2.3, "#26211f", "#ff9a3a"), "cinder_ram": ram, "lord_of_ash": lambda: king(4.5, "#2b2725", "#6b4a30", "#1a1210", "#ff8a1e", "!#ff8a26".lstrip("!"), "!#ff7a1a", ["#1c1817", "#332c29", "#0f0d0c"]),
}


def write(name, c, data):
    with open(ASSETS / f"meshes/{name}.bin", "wb") as fh:
        fh.write(b"JMSU" + struct.pack("<i", len(c.bones)))
        for parent, head, tail in c.bones:
            fh.write(struct.pack("<i3f", parent, head[0], head[2], -head[1]))
        fh.write(struct.pack("<i", len(data)) + b"".join(data))


def far(me, corners):
    """The same creature in a fifth of the triangles, for the distance. Colours and bones come from the nearest corner of the full one."""
    tree = KDTree(len(corners))
    for i in corners:
        tree.insert(me.vertices[i].co, i)
    tree.balance()
    o = bpy.data.objects.new("far", me.copy())
    bpy.context.scene.collection.objects.link(o)
    d = o.modifiers.new("d", "DECIMATE")
    d.ratio, d.use_collapse_triangulate = 0.2, True
    apply(o)
    data = []
    for p in o.data.polygons:
        for i in p.vertices:
            v, n = o.data.vertices[i].co, o.data.vertices[i].normal
            argb, b, other, w, u_, v_ = corners[tree.find(v)[1]]
            data.append(struct.pack("<3fI3fBBH2f", v.x, v.z, -v.y, argb, n.x, n.z, -n.y, b, other, w, u_, v_))
    bpy.data.objects.remove(o)
    return data


def finish(name, c):
    objects = []
    if c.soft.v:
        o = c.soft.obj()
        remesh(o, c.voxel, 3)
        n = len(o.data.polygons) * 2
        want = max(1200, int(c.budget * 0.62) - sum(len(f) - 2 for f in c.hard.f))
        if n > want:
            d = o.modifiers.new("d", "DECIMATE"); d.ratio = want / n
            apply(o)
        objects.append(o)
    if c.hard.v:
        objects.append(c.hard.obj())
    s = join(objects)
    fresh()
    size = max(v[2] for v in s.v)
    out = []
    for shape, glow in ((s, False), (c.glow, True)):
        if not shape.v:
            continue
        me = shape.mesh(name, True)
        bm = bmesh.new(); bm.from_mesh(me); bmesh.ops.triangulate(bm, faces=bm.faces); bm.to_mesh(me)
        tree = BVHTree.FromBMesh(bm); bm.free()
        co = np.array([v.co for v in me.vertices])
        normals = [v.normal.copy() for v in me.vertices]
        opening = np.ones(len(co)) if glow else occlusion(co, normals, tree, size * 0.11, 20)
        bone_of = np.zeros(len(me.polygons), np.int32); me.attributes["mat"].data.foreach_get("value", bone_of)
        tint = np.zeros(len(me.polygons) * 4, np.float32); me.attributes["tint"].data.foreach_get("color", tint); tint = tint.reshape(-1, 4)[:, :3]
        data, corners = [], {}
        wide = max(co.max(0) - co.min(0))
        centre = (co.max(0) + co.min(0)) / 2
        for p in me.polygons:
            b = int(bone_of[p.index])
            parent, head, tail = c.bones[b]
            mean = sum(normals[i].dot(p.normal) for i in p.vertices) / 3
            for i in p.vertices:
                v = Vector(co[i])
                w0, other = 1.0, b
                if parent >= 0 and not glow:  # near its joint the skin goes along with the parent bone as well
                    r = max((Vector(tail) - Vector(head)).length * 0.24, 1e-4)
                    along = (v - Vector(head)).dot((Vector(tail) - Vector(head)).normalized())
                    if along < r:
                        w0, other = float(np.clip(0.5 + along / r * 0.5, 0.0, 1.0)), parent
                n = normals[i] if mean > 0.8 else p.normal
                col = tint[p.index].copy()
                if not glow:
                    k = noise.noise(v * 9 / size * 2) * 0.16 + noise.noise(v * 40 / size * 2) * 0.12
                    col = col * (0.28 + 0.8 * opening[i] ** 1.3) * (1 + k) * (0.8 + 0.2 * min(1, v.z / size * 2.5))
                col = np.clip(col * 255, 0, 255).astype(int)
                argb = (255 << 24) | (int(col[0]) << 16) | (int(col[1]) << 8) | int(col[2])
                a = np.abs(p.normal)
                axes = (1, 2) if a[0] >= max(a[1], a[2]) else (0, 2) if a[1] >= a[2] else (0, 1)
                uv, middle = np.array(v)[list(axes)], centre[list(axes)]
                u_, v_ = np.clip((np.array(uv) - middle) / wide * 0.96 + 0.5, 0, 1) if not glow else (0.5, 0.5)
                corners[i] = (argb, b, other, int(round(w0 * 65535)), u_, v_)
                data.append(struct.pack("<3fI3fBBH2f", v.x, v.z, -v.y, argb, n.x, n.z, -n.y, b, other, int(round(w0 * 65535)), u_, v_))
        write(name + ('_glow' if glow else ''), c, data)
        if not glow:
            write(name + '_far', c, far(me, corners))
        out.append((me, len(data) // 3))
    print("CREATURE", name, "height %.2f" % size, "triangles", [n for _, n in out], flush=True)
    return [me for me, _ in out], size


def look(name, meshes, size):
    for me, strength in zip(meshes, (0, 1)):
        o = bpy.data.objects.new(name, me)
        bpy.context.scene.collection.objects.link(o)
        me.materials.clear()
        m = painted(f"p{strength}", 0.7, 0)
        if strength:
            m.node_tree.nodes["Principled BSDF"].inputs["Emission Strength"].default_value = 1.5
            for l in list(m.node_tree.links):
                if l.to_socket.name == "Emission Strength":
                    m.node_tree.links.remove(l)
        me.materials.append(m)
    cycles(256, 256, 20, True)
    background(rgb("#8a93a0"), 0.5)
    l = bpy.data.lights.new("sun", "SUN"); l.energy = 3.5
    so = bpy.data.objects.new("sun", l); so.rotation_euler = (0.9, -0.5, 0); bpy.context.scene.collection.objects.link(so)
    co = np.concatenate([np.array([v.co for v in me.vertices]) for me in meshes])
    mid, span = Vector((co.min(0) + co.max(0)) / 2), max(co.max(0) - co.min(0))
    cam = bpy.data.objects.new("c", bpy.data.cameras.new("c"))
    way = Vector((0.62, -1, 0.22)).normalized()
    cam.location = mid + way * span * 1.9
    cam.rotation_euler = (-way).to_track_quat("-Z", "Y").to_euler()
    bpy.context.scene.collection.objects.link(cam)
    bpy.context.scene.camera = cam
    render(OUT / f"creature_{name}.png")


names = [a for a in ARGS if not a.startswith("-")]
for name in names or CREATURES:
    fresh()
    RNG.seed(name)
    meshes, size = finish(name, CREATURES[name]())
    if "--look" in ARGS:
        look(name, meshes, size)
