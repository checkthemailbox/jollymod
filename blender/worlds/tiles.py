"""Renders the ground, rock, wood and stone of the dimensions: small sculpted scenes seen from above, each four blocks wide and without a seam."""
import math
import pathlib
import random
import sys

sys.path.insert(0, str(pathlib.Path(__file__).parent))
from common import *

SIZE, PIXELS, N = 4.0, 256, 384  # blocks, pixels, height samples per tile


def field(seed, low, high, beta=1.5):
    """Noise from 0 to 1 that repeats, with waves from low to high per tile."""
    rng = np.random.default_rng(seed)
    f = np.fft.fft2(rng.normal(size=(N, N)))
    k = np.hypot(*np.meshgrid(np.fft.fftfreq(N, 1 / N), np.fft.fftfreq(N, 1 / N)))
    f *= np.where((k >= low) & (k <= high), np.maximum(k, 1) ** -beta, 0)
    h = np.fft.ifft2(f).real
    lo, hi = np.percentile(h, (1, 99))
    return np.clip((h - lo) / (hi - lo), 0, 1)


def cells(seed, count, warp=0.0, stretch=1.0):
    """Repeating Voronoi cells: distance to the nearest edge (0 in a crack) and a random number per cell."""
    rng = np.random.default_rng(seed)
    p = rng.random((count, 2))
    y, x = np.mgrid[0:N, 0:N] / N
    if warp:
        x = x + (field(seed + 1, 2, 12) - 0.5) * warp
        y = y + (field(seed + 2, 2, 12) - 0.5) * warp
    d = np.stack([np.hypot(((x - a + 0.5) % 1 - 0.5), ((y - b + 0.5) % 1 - 0.5) * stretch) for a, b in p])
    order = np.argsort(d, 0)[:2]
    two = np.take_along_axis(d, order, 0)
    return np.clip((two[1] - two[0]) * math.sqrt(count), 0, 1), rng.random(count)[order[0]]


def land(height, colour, rough=0.9, glow=None):
    """The floor: a grid that goes on past the edges of the picture."""
    reps = range(-N // 4, N + N // 4 + 1, 2)
    idx = np.array(list(reps))
    n = len(idx)
    xs = idx / N * SIZE
    gx, gy = np.meshgrid(xs, xs)
    h = height[np.ix_(idx % N, idx % N)]
    verts = np.stack([gx, gy, h], -1).reshape(-1, 3)
    i = np.arange(n * n).reshape(n, n)
    faces = np.stack([i[:-1, :-1], i[:-1, 1:], i[1:, 1:], i[1:, :-1]], -1).reshape(-1, 4)
    me = bpy.data.meshes.new("land")
    me.from_pydata(verts.tolist(), [], faces.tolist())
    c = np.clip(colour[np.ix_(idx % N, idx % N)], 0, 1).reshape(-1, 3)
    a = me.attributes.new("tint", "FLOAT_COLOR", "POINT")
    a.data.foreach_set("color", np.hstack([c, np.ones((len(c), 1))]).astype(np.float32).ravel())
    g = np.zeros(len(c), np.float32) if glow is None else glow[np.ix_(idx % N, idx % N)].reshape(-1).astype(np.float32)
    a = me.attributes.new("glow", "FLOAT", "POINT")
    a.data.foreach_set("value", g)
    me.polygons.foreach_set("use_smooth", [True] * len(me.polygons))
    o = bpy.data.objects.new("land", me)
    me.materials.append(painted("land", rough))
    bpy.context.scene.collection.objects.link(o)


def scatter(height, seed, count, make, gap=0.0, smooth=True, rough=0.7):
    """Puts shapes on the floor. Those near an edge come out again on the other side."""
    rng = random.Random(seed)
    taken = []
    for _ in range(count * 8):
        if len(taken) >= count:
            break
        x, y = rng.random() * SIZE, rng.random() * SIZE
        if any(math.hypot((x - a + 2) % SIZE - 2, (y - b + 2) % SIZE - 2) < gap for a, b in taken):
            continue
        taken.append((x, y))
        s = Shape()
        make(s, rng)
        me = s.mesh("thing", smooth)
        me.materials.append(painted("things%s" % rough, rough))
        z = height[int(y / SIZE * N) % N, int(x / SIZE * N) % N]
        turn = rng.random() * math.tau
        for dx in (-SIZE, 0, SIZE):
            for dy in (-SIZE, 0, SIZE):
                if -1.2 < x + dx < SIZE + 1.2 and -1.2 < y + dy < SIZE + 1.2:
                    o = bpy.data.objects.new("thing", me)
                    o.matrix_world = Matrix.Translation((x + dx, y + dy, z)) @ Matrix.Rotation(turn, 4, "Z")
                    bpy.context.scene.collection.objects.link(o)


def shoot(name, light="#ffffff", transparent=False, sun=2.2, sky=0.75):
    cycles(PIXELS * 2, PIXELS * 2, 40, transparent)
    background(rgb(light), sky)
    l = bpy.data.lights.new("sun", "SUN")
    l.energy, l.angle = sun, 0.35
    o = bpy.data.objects.new("sun", l)
    o.rotation_euler = (0.55, 0.35, 0)
    bpy.context.scene.collection.objects.link(o)
    c = bpy.data.cameras.new("c")
    c.type, c.ortho_scale = "ORTHO", SIZE
    o = bpy.data.objects.new("c", c)
    o.location = (SIZE / 2, SIZE / 2, 8)
    bpy.context.scene.collection.objects.link(o)
    bpy.context.scene.camera = o
    path = OUT / f"tile_{name}.png"
    render(path)
    img = bpy.data.images.load(str(path))
    img.scale(PIXELS, PIXELS)
    img.filepath_raw = str(path)
    img.file_format = "PNG"
    img.save()


def shade(h, dark, light, power=1.0):
    return mix(rgb(dark), rgb(light), np.clip(h, 0, 1) ** power)


# ---------------------------------------------------------------- what lies around

def pebble(colours, small=0.05, big=0.16):
    def make(s, rng):
        r = rng.uniform(small, big)
        s.add(*blob((0, 0, 0), r, rng.random() * 99, 0.5, 2, (1, rng.uniform(0.6, 1), 0.55)), rgb(rng.choice(colours)) * rng.uniform(0.8, 1.15))
    return make


def leaf(colours):
    def make(s, rng):
        l, w = rng.uniform(0.12, 0.24), rng.uniform(0.04, 0.08)
        pts = [(-l, 0, 0.01), (-l * 0.4, w, 0.05), (l * 0.4, w * 0.8, 0.04), (l, 0, 0.0), (l * 0.4, -w * 0.8, 0.05), (-l * 0.4, -w, 0.04), (0, 0, 0.015)]
        t = Matrix.Rotation(rng.gauss(0, 0.3), 4, "X") @ Matrix.Rotation(rng.gauss(0, 0.3), 4, "Y")
        s.add([t @ Vector(p) + Vector((0, 0, rng.uniform(0.01, 0.08))) for p in pts], [(0, 1, 6), (1, 2, 6), (2, 3, 6), (3, 4, 6), (4, 5, 6), (5, 0, 6)], rgb(rng.choice(colours)) * rng.uniform(0.7, 1.2))
    return make


def bones(colour):
    def make(s, rng):
        k = rng.random()
        if k < 0.22:
            skull(s, (0, 0, 0.03), rng.uniform(0.2, 0.3), rgb(colour), 0, -1.3 + rng.gauss(0, 0.3))
        elif k < 0.4:
            for i in range(5):
                a = 0.12 * (i - 2)
                s.add(*tube([(a, -0.25, -0.05), (a, -0.16, 0.09), (a, 0, 0.13), (a, 0.16, 0.09), (a, 0.25, -0.05)], [0.018] * 5, 5), rgb(colour))
        else:
            l = rng.uniform(0.15, 0.3)
            bone(s, (-l, 0, 0.0), (l, 0, 0.03), rng.uniform(0.025, 0.04), rgb(colour) * rng.uniform(0.75, 1))
    return make


def root(colours, r=0.07, length=2.2, wobble=0.22, glow=False):
    def make(s, rng):
        n = 14
        pts = [Vector((p.x, p.y, 0.04 * math.sin(i))) for i, p in enumerate(wander(rng, (-length / 2, 0, 0), (1, 0, 0), length, n - 1, wobble))]
        w = rng.uniform(0.5, 1) * r
        s.add(*tube(pts, [w * (0.35 + 0.65 * math.sin(math.pi * (i + 0.6) / n)) for i in range(n)], 7), rgb(rng.choice(colours)) * rng.uniform(0.8, 1.15), 0, glow)
    return make


def shard(colours, glow=False, lean=0.9):
    def make(s, rng):
        for _ in range(rng.randint(2, 5)):
            g = crystal(rng.uniform(0.12, 0.4), rng.uniform(0.03, 0.08), 6, rng)
            s.add(*moved(g, aim((rng.gauss(0, 0.06), rng.gauss(0, 0.06), -0.04), (rng.gauss(0, lean), rng.gauss(0, lean), 1))), rgb(rng.choice(colours)), 0, glow)
    return make


def tooth(colour):
    def make(s, rng):
        l = rng.uniform(0.1, 0.22)
        d = Vector((rng.gauss(0, 0.5), rng.gauss(0, 0.5), 1)).normalized()
        s.add(*tube([(0, 0, -0.05), d * l * 0.5, d * l + Vector((0.04, 0, 0))], [0.05, 0.035, 0.003], 7), rgb(colour) * rng.uniform(0.8, 1.05))
        s.add(*blob((0, 0, 0), 0.075, 2, 0.1, 1, (1, 1, 0.5)), rgb("#6d1a1c"))
    return make


# ---------------------------------------------------------------- the tiles

def frost_ground():
    h = field(11, 1, 5, 1.6) * 0.22 + field(12, 6, 60, 1.1) * 0.05
    c = shade(field(13, 2, 40, 1.1), "#7f8d9c", "#c9d3da") * (0.75 + h[..., None] * 1.2)
    crack, _ = cells(14, 9, 0.12)
    ice = field(15, 2, 7) + field(16, 8, 60, 0.8) * 0.12 > 1.0
    c = np.where(ice[..., None], shade(crack, "#20344a", "#5d8196", 0.5), c)
    h = np.where(ice, 0.05 + np.minimum(crack, 0.2) * 0.1, h)
    land(h, c, 0.6)
    scatter(h, 1, 7, pebble(["#6d7986", "#57636f"], 0.03, 0.1), 0.7)
    scatter(h, 2, 2, bones("#b9b4a4"), 1.4)


def frost_rock():
    crack, r = cells(21, 16, 0.18, 0.55)
    lay = (np.mgrid[0:N, 0:N][0] / N * 9 + field(22, 1, 4) * 2) % 1
    h = np.minimum(crack * 2.2, 1) * 0.16 + r * 0.16 + lay * 0.05 + field(23, 8, 90, 1.0) * 0.07
    c = shade(field(24, 2, 70, 0.9) * 0.6 + r * 0.4, "#1a2029", "#4b5866")
    frost = np.clip(field(25, 3, 60, 1.0) * 1.6 - 1.0 + r * 0.3, 0, 1)
    land(h, mix(c, rgb("#a9bccb"), frost), 0.6)


def blood_ground():
    h = field(31, 1, 6, 1.5) * 0.3 + field(32, 10, 80, 1.0) * 0.03
    pores, r = cells(33, 60, 0.06)
    h += np.minimum(pores, 0.5) * 0.08
    c = shade(field(34, 1, 30, 1.1), "#3b0b0e", "#8d2f2c") * (0.7 + np.minimum(pores, 0.6)[..., None] * 0.7)
    fat = np.clip(field(35, 2, 14) * 4 - 2.9, 0, 1)
    land(h, mix(c, rgb("#b98a6c"), fat * 0.6), 0.28)
    scatter(h, 1, 9, root(["#5a1016", "#7c1b22", "#38203c"], 0.06, 2.6, 0.3), 0.3, rough=0.3)
    scatter(h, 2, 12, tooth("#c9b995"), 0.35, rough=0.4)
    scatter(h, 3, 3, bones("#c2ad88"), 1.2)


def blood_rock():
    y = np.mgrid[0:N, 0:N][0] / N
    strand = (y * 7 + field(41, 1, 5) * 2.4) % 1
    h = np.sin(strand * math.pi) ** 0.7 * 0.24 + field(42, 8, 90, 1.0) * 0.06
    c = shade(np.sin(strand * math.pi) * 0.6 + field(43, 3, 80, 0.8) * 0.4, "#1d0608", "#6b201f")
    sinew = np.clip(field(44, 3, 40, 0.9) * 4 - 2.9, 0, 1)
    land(h, mix(c, rgb("#96735c"), sinew * 0.7), 0.4)
    scatter(h, 5, 5, root(["#8a6a55", "#4d1216"], 0.05, 2.4, 0.2), 0.5, rough=0.4)


def woods_ground():
    h = field(51, 1, 6, 1.5) * 0.25 + field(52, 10, 90, 1.0) * 0.05
    c = shade(field(53, 2, 70, 0.9), "#14110c", "#37301f")
    moss = np.clip(field(54, 2, 30, 1.0) * 3 - 1.8, 0, 1)
    land(h, mix(c, shade(field(55, 10, 90, 0.7), "#1c2410", "#4a5524"), moss), 0.95)
    scatter(h, 1, 10, root(["#2c2218", "#3d3022", "#1d1712"], 0.08, 2.6), 0.4, rough=0.9)
    scatter(h, 2, 190, leaf(["#3d2a17", "#4a3119", "#2c2014", "#4a2415", "#34331a", "#231b14"]), 0, rough=0.8)
    scatter(h, 3, 12, pebble(["#4a4a42", "#33342e"]), 0.4)


def woods_rock():
    crack, r = cells(61, 14, 0.16, 0.8)
    h = np.minimum(crack * 2, 1) * 0.2 + r * 0.14 + field(62, 6, 90, 1.0) * 0.1
    c = shade(field(63, 2, 80, 0.8) * 0.6 + r * 0.4, "#1b1c18", "#55564a")
    moss = np.clip(field(64, 2, 50, 1.0) * 3.2 - 1.9 + (1 - np.minimum(crack * 3, 1)) * 0.5, 0, 1)
    land(h + moss * 0.04, mix(c, shade(field(65, 10, 90, 0.6), "#1a2310", "#3f4a1f"), moss), 0.95)


def crystal_ground():
    crack, r = cells(71, 26, 0.1)
    h = np.minimum(crack * 2, 1) * 0.12 + r * 0.14 + field(72, 6, 80, 1.0) * 0.06
    c = shade(field(73, 2, 70, 0.9) * 0.6 + r * 0.4, "#100d1a", "#3a3350")
    land(h, c, 0.35)
    scatter(h, 1, 14, shard(["#6b4bb0", "#8f6fe0", "#4a3290", "#b9a4ff"]), 0.5, False, 0.15)
    scatter(h, 2, 20, pebble(["#262038", "#3d3459"]), 0.3, False, 0.4)


def crystal_rock():
    crack, r = cells(81, 12, 0.08, 0.7)
    h = np.minimum(crack * 1.5, 1) * 0.22 + r * 0.24 + field(82, 6, 90, 1.0) * 0.06
    c = shade(field(83, 2, 80, 0.8) * 0.5 + r * 0.5, "#0c0a15", "#332c49")
    vein = np.clip(1 - crack * 9, 0, 1) * (field(84, 1, 4) > 0.55)
    land(h, mix(c, rgb("#7d5be0"), vein), 0.3, vein * 0.5)


def ash_ground():
    h = field(91, 1, 5, 1.6) * 0.2 + field(92, 5, 70, 1.1) * 0.05
    crack, r = cells(93, 16, 0.14)
    hot = np.clip(1 - crack * 12, 0, 1) * np.clip(field(94, 1, 4) * 5 - 3.2, 0, 1)
    h -= np.clip(1 - crack * 5, 0, 1) * 0.1
    c = shade(field(95, 2, 80, 0.8), "#252321", "#6a6560")
    land(h, mix(c, rgb("#ff6a1a"), hot), 0.95, hot * 0.9)
    scatter(h, 1, 24, pebble(["#1b1918", "#34302d", "#4a4540"]), 0.3)
    scatter(h, 2, 5, bones("#8c857a"), 0.9)


def ash_rock():
    crack, r = cells(101, 18, 0.06, 0.45)
    h = np.minimum(crack * 2, 1) * 0.16 + r * 0.22 + field(102, 8, 90, 1.0) * 0.06
    c = shade(field(103, 2, 80, 0.8) * 0.5 + r * 0.5, "#0f0e0e", "#3d3937")
    hot = np.clip(1 - crack * 13, 0, 1) * np.clip(field(104, 1, 4) * 6 - 4.6, 0, 1)
    land(h, mix(c, rgb("#b23a0c"), hot * 0.6), 0.8, hot * 0.22)


def bark(dark, light, seed, glow=None, rough=0.9):
    def make():
        x = np.mgrid[0:N, 0:N][1] / N
        ridge = np.abs(((x * 13 + field(seed, 1, 5) * 2.2 + field(seed + 1, 4, 16) * 0.5) % 1) * 2 - 1)
        h = ridge ** 0.7 * 0.2 + field(seed + 2, 6, 90, 0.9) * 0.08
        c = shade(ridge * 0.6 + field(seed + 3, 3, 90, 0.8) * 0.4, dark, light)
        g = None
        if glow:
            g = np.clip(1 - ridge * 7, 0, 1) * (field(seed + 4, 1, 5) > 0.6)
            c = mix(c, rgb(glow), g)
        land(h, c, rough, g)
    return make


def ruin():
    """Old masonry: courses of worn stones."""
    rows, h = 6, np.zeros((N, N))
    y, x = np.mgrid[0:N, 0:N] / N
    warp = (field(111, 2, 10) - 0.5) * 0.02
    v = (y + warp) * rows
    row = np.floor(v) % rows
    u = (x + warp) * 4 + (row % 2) * 0.5 + np.array([0, 0.1, -0.12, 0.05, 0.14, -0.06])[row.astype(int)]
    col = np.floor(u) % 4
    edge = np.minimum(np.minimum(v % 1, 1 - v % 1) * 4, np.minimum(u % 1, 1 - u % 1) * 6)
    r = np.random.default_rng(5).random((rows, 4))[row.astype(int), col.astype(int)]
    h = np.clip(edge * 2, 0, 1) ** 0.5 * 0.16 + r * 0.06 + field(112, 5, 90, 1.0) * 0.1
    c = shade(field(113, 2, 90, 0.8) * 0.5 + r * 0.5, "#4b4944", "#98938a") * (0.45 + 0.55 * np.clip(edge * 3, 0, 1)[..., None])
    land(h, c, 0.95)


def plain(dark, light, seed, rough, bump=0.08):
    """Bone, iron, crystal: one material for the shapes themselves."""
    def make():
        a = field(seed, 2, 90, 0.9)
        pit = np.clip(field(seed + 1, 3, 40, 0.8) * 4 - 3, 0, 1)
        land(a * bump - pit * 0.06, shade(a, dark, light) * (1 - pit[..., None] * 0.45), rough)
    return make


def facets():
    """Cloudy crystal, with veils inside and fine lines along its length."""
    lines = np.repeat(field(131, 4, 90, 0.5)[:1], N, 0)
    veil = np.clip(field(132, 1, 8, 1.4) * 1.5 - 0.3, 0, 1)
    flaw, _ = cells(133, 7, 0.25, 0.4)
    c = shade(veil * 0.6 + lines * 0.3 + np.clip(1 - flaw * 16, 0, 1) * 0.35, "#62627c", "#ffffff")
    land(veil * 0.04 + lines * 0.03, c, 0.1)


TILES = {"frostgrave_ground": frost_ground, "frostgrave_rock": frost_rock, "frostgrave_wood": bark("#12151a", "#4a525c", 201),
    "bloodmire_ground": blood_ground, "bloodmire_rock": blood_rock, "bloodmire_wood": bark("#2a0a0c", "#8a4a40", 211, None, 0.35),
    "hollow_woods_ground": woods_ground, "hollow_woods_rock": woods_rock, "hollow_woods_wood": bark("#17120d", "#5a4a38", 221),
    "crystal_depths_ground": crystal_ground, "crystal_depths_rock": crystal_rock, "crystal_depths_wood": bark("#120f1e", "#544a78", 231, "#8f6cff", 0.3),
    "ashen_void_ground": ash_ground, "ashen_void_rock": ash_rock, "ashen_void_wood": bark("#0d0c0c", "#3a3532", 241, "#ff6a1a"),
    "ruin": ruin, "bone": plain("#8f8673", "#d8cfb8", 121, 0.7), "iron": plain("#4d4a48", "#b0aaa4", 125, 0.4), "crystal": facets}
NUGGETS = {"iron": ["#b08a6e", "#8a5f45", "#d0aa8c"], "gold": ["#d9a520", "#f5cf4a", "#9c6c10"], "diamond": ["#5fe0dc", "#bdf7f2", "#2fa5a8"], "soul": ["#eaf6ff", "#9fd2ff", "#ffffff"]}

for name in ARGS or [*TILES, *("ore_" + n for n in NUGGETS)]:
    fresh()
    if name.startswith("ore_"):
        kind = name[4:]
        flat = np.zeros((N, N))
        scatter(flat, 7, 40, shard(NUGGETS[kind], kind == "soul", 0.7) if kind in ("diamond", "soul") else pebble(NUGGETS[kind], 0.07, 0.17), 0.5, kind == "iron", 0.25)
        shoot(name, transparent=True)
    else:
        TILES[name]()
        shoot(name)
    print("TILE", name, flush=True)
