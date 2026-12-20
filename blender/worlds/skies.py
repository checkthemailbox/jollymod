"""Renders what is around the dimensions: the sky all the way round (2:1), with what stands on the horizon. textures/environment/NAME.png

The horizon has the colour of the fog, so the land fades into it."""
import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).parent))
from common import *


def heavens(fog, zenith, cloud, amount, scale, below=None, seed=0.0, streak=2.5):
    """The sky itself: fog at the horizon, clouds above."""
    w = background(rgb(fog))
    nt = w.node_tree
    new, link = nt.nodes.new, nt.links.new
    bg = nt.nodes["Background"]
    tc, sep = new("ShaderNodeTexCoord"), new("ShaderNodeSeparateXYZ")
    link(tc.outputs["Generated"], sep.inputs[0])
    def ramp(src, stops):
        r = new("ShaderNodeValToRGB")
        while len(r.color_ramp.elements) < len(stops):
            r.color_ramp.elements.new(0.5)
        for e, (at, c) in zip(r.color_ramp.elements, stops):
            e.position = at
            e.color = (*linear(rgb(c)), 1)
        link(src, r.inputs[0])
        return r.outputs[0]
    up = new("ShaderNodeMapRange"); up.inputs[1].default_value, up.inputs[2].default_value = -1, 1
    link(sep.outputs[2], up.inputs[0])
    base = ramp(up.outputs[0], [(0.0, below or fog), (0.44, fog), (0.515, fog), (0.72, zenith), (1.0, zenith)])
    # clouds are laid on a flat sheet overhead, so they run together at the horizon
    div = new("ShaderNodeMath"); div.operation = "MAXIMUM"; div.inputs[1].default_value = 0.05
    link(sep.outputs[2], div.inputs[0])
    flat = new("ShaderNodeVectorMath"); flat.operation = "DIVIDE"
    comb = new("ShaderNodeCombineXYZ")
    for i in range(3):
        link(div.outputs[0], comb.inputs[i])
    link(tc.outputs["Generated"], flat.inputs[0]); link(comb.outputs[0], flat.inputs[1])
    mp = new("ShaderNodeMapping"); mp.inputs["Scale"].default_value = (1, streak, 1); mp.inputs["Location"].default_value = (seed, seed * 2, 0)
    link(flat.outputs[0], mp.inputs[0])
    n = new("ShaderNodeTexNoise"); n.inputs["Scale"].default_value = scale; n.inputs["Detail"].default_value = 11; n.inputs["Roughness"].default_value = 0.62; n.inputs["Distortion"].default_value = 0.6
    link(mp.outputs[0], n.inputs["Vector"])
    cover = new("ShaderNodeMapRange"); cover.inputs[1].default_value, cover.inputs[2].default_value = 0.62 - amount * 0.3, 0.78 - amount * 0.1
    link(n.outputs["Fac"], cover.inputs[0])
    fade = new("ShaderNodeMapRange"); fade.inputs[1].default_value, fade.inputs[2].default_value = 0.03, 0.3
    link(sep.outputs[2], fade.inputs[0])
    both = new("ShaderNodeMath"); both.operation = "MULTIPLY"
    link(cover.outputs[0], both.inputs[0]); link(fade.outputs[0], both.inputs[1])
    mixer = new("ShaderNodeMix"); mixer.data_type = "RGBA"
    link(both.outputs[0], mixer.inputs[0]); link(base, mixer.inputs[6])
    mixer.inputs[7].default_value = (*linear(rgb(cloud)), 1)
    link(mixer.outputs[2], bg.inputs[0])


def shining(name, colour, strength=1.0, alpha=None):
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    nt = m.node_tree
    nt.nodes.clear()
    e, o = nt.nodes.new("ShaderNodeEmission"), nt.nodes.new("ShaderNodeOutputMaterial")
    e.inputs[0].default_value, e.inputs[1].default_value = (*linear(rgb(colour)), 1), strength
    if alpha is None:
        nt.links.new(e.outputs[0], o.inputs[0])
        return m, nt, e
    t, x = nt.nodes.new("ShaderNodeBsdfTransparent"), nt.nodes.new("ShaderNodeMixShader")
    nt.links.new(t.outputs[0], x.inputs[1]); nt.links.new(e.outputs[0], x.inputs[2]); nt.links.new(x.outputs[0], o.inputs[0])
    alpha(nt, x.inputs[0])
    return m, nt, e


def disc(azimuth, height, size, material, distance=400):
    a, h = math.radians(azimuth), math.radians(height)
    at = Vector((math.sin(a) * math.cos(h), math.cos(a) * math.cos(h), math.sin(h))) * distance
    bpy.ops.mesh.primitive_plane_add(size=2, location=at, rotation=(-at).to_track_quat("Z", "Y").to_euler())
    o = bpy.context.object
    o.scale = [math.tan(math.radians(size)) * distance] * 3
    o.data.materials.append(material)


def ring(inner, power):
    """Bright at a circle, fading outwards with ragged rays."""
    def alpha(nt, out):
        tc, ln = nt.nodes.new("ShaderNodeTexCoord"), nt.nodes.new("ShaderNodeVectorMath")
        ln.operation = "LENGTH"
        nt.links.new(tc.outputs["Object"], ln.inputs[0])
        nm, ns = nt.nodes.new("ShaderNodeVectorMath"), nt.nodes.new("ShaderNodeTexNoise")
        nm.operation = "NORMALIZE"
        ns.inputs["Scale"].default_value, ns.inputs["Detail"].default_value = 4, 6
        nt.links.new(tc.outputs["Object"], nm.inputs[0]); nt.links.new(nm.outputs[0], ns.inputs["Vector"])
        e = nt.nodes.new("ShaderNodeMath")
        e.operation = "MULTIPLY_ADD"; e.inputs[1].default_value, e.inputs[2].default_value = 0.9, 0.55
        nt.links.new(ns.outputs["Fac"], e.inputs[0])
        r = nt.nodes.new("ShaderNodeMapRange"); r.inputs[1].default_value, r.inputs[3].default_value, r.inputs[4].default_value = inner, 1, 0
        nt.links.new(ln.outputs["Value"], r.inputs[0]); nt.links.new(e.outputs[0], r.inputs[2])
        p = nt.nodes.new("ShaderNodeMath"); p.operation = "POWER"; p.inputs[1].default_value = power
        nt.links.new(r.outputs[0], p.inputs[0]); nt.links.new(p.outputs[0], out)
    return alpha


def moon(azimuth, height, size, colour, halo, strength=1.0):
    m, nt, e = shining("moon", colour, strength, lambda nt, out: round_edge(nt, out))
    n = nt.nodes.new("ShaderNodeTexNoise"); n.inputs["Scale"].default_value, n.inputs["Detail"].default_value = 2.2, 8
    tc = nt.nodes.new("ShaderNodeTexCoord"); nt.links.new(tc.outputs["Object"], n.inputs["Vector"])
    r = nt.nodes.new("ShaderNodeValToRGB"); r.color_ramp.elements[0].position, r.color_ramp.elements[1].position = 0.35, 0.65
    r.color_ramp.elements[0].color = (*linear(rgb(colour) * 0.62), 1); r.color_ramp.elements[1].color = (*linear(rgb(colour)), 1)
    nt.links.new(n.outputs["Fac"], r.inputs[0]); nt.links.new(r.outputs[0], e.inputs[0])
    disc(azimuth, height, size * 4, shining("halo", halo, 1.0, ring(0.1, 2.4))[0], 420)
    disc(azimuth, height, size, m)


def round_edge(nt, out):
    tc, ln, r = nt.nodes.new("ShaderNodeTexCoord"), nt.nodes.new("ShaderNodeVectorMath"), nt.nodes.new("ShaderNodeMapRange")
    ln.operation = "LENGTH"
    r.inputs[1].default_value, r.inputs[2].default_value, r.inputs[3].default_value, r.inputs[4].default_value = 0.97, 1.0, 1, 0
    nt.links.new(tc.outputs["Object"], ln.inputs[0]); nt.links.new(ln.outputs["Value"], r.inputs[0]); nt.links.new(r.outputs[0], out)


def eclipse(azimuth, height, size, fire, glow):
    disc(azimuth, height, size * 5, shining("glow", glow, 1.1, ring(0.12, 2.0))[0], 430)
    disc(azimuth, height, size * 2.2, shining("fire", fire, 3.0, ring(0.42, 1.6))[0], 420)
    disc(azimuth, height, size, shining("dark", "#050202", 1.0, round_edge)[0])


def silhouettes(shapes, dark, fog, reach):
    """Things on the horizon, lost in fog towards the ground."""
    m, nt, e = shining("far", dark)
    g, s, r = nt.nodes.new("ShaderNodeNewGeometry"), nt.nodes.new("ShaderNodeSeparateXYZ"), nt.nodes.new("ShaderNodeValToRGB")
    d = nt.nodes.new("ShaderNodeMath"); d.operation = "DIVIDE"; d.inputs[1].default_value = reach * 1.5
    r.color_ramp.elements[0].color, r.color_ramp.elements[1].color = (*linear(rgb(fog)), 1), (*linear(rgb(dark)), 1)
    r.color_ramp.elements[0].position = 0.04
    nt.links.new(g.outputs["Position"], s.inputs[0]); nt.links.new(s.outputs[2], d.inputs[0]); nt.links.new(d.outputs[0], r.inputs[0]); nt.links.new(r.outputs[0], e.inputs[0])
    for s_ in shapes:
        o = s_.obj(smooth=False)
        o.scale = (1, 1, 1.5)  # over the hills around you
        o.data.materials.append(m)


def around(azimuth, distance):
    a = math.radians(azimuth)
    return Matrix.Translation((math.sin(a) * distance, math.cos(a) * distance, 0)) @ Matrix.Rotation(-a, 4, "Z")


def castle(rng, towers, width, height, ruin=0.2):
    """Towers, walls and spires."""
    s = Shape()
    s.add(*moved(slab((width, 10, height * 0.3), bevel=0, cuts=0), Matrix()), (0, 0, 0))
    for k in range(towers):
        x = (k / (towers - 1) - 0.5) * width + rng.gauss(0, width * 0.02)
        mid = 1 - abs(x) / width * 1.3
        h = height * (0.35 + 0.55 * mid * rng.uniform(0.7, 1.15))
        w = width * rng.uniform(0.025, 0.06)
        s.add(*moved(tube([(0, 0, 0), (0, 0, h)], [w, w * 0.9], 8), Matrix.Translation((x, 0, 0))), (0, 0, 0))
        if rng.random() > ruin:
            s.add(*moved(tube([(0, 0, h), (0, 0, h + w * 5.5)], [w * 1.25, 0.05], 8), Matrix.Translation((x, 0, 0))), (0, 0, 0))
        for j in range(3):
            s.add(*moved(tube([(w * 1.1 * (j - 1), -w, h * 0.6), (w * 1.1 * (j - 1), -w, h * 0.6 + w * 2.6)], [w * 0.3, 0.02], 4), Matrix.Translation((x, 0, 0))), (0, 0, 0))
        if k and rng.random() > 0.35:
            s.add(*moved(slab((width / towers * 1.15, w, h * rng.uniform(0.35, 0.6)), bevel=0, cuts=0), Matrix.Translation((x - width / towers / 2, 0, 0))), (0, 0, 0))
    return s


def mountains(rng, azimuth, width, height, distance):
    n, s = 60, Shape()
    top = [height * max(0.02, (0.5 + 0.8 * noise.noise((k * 0.11, distance, 0)) + 0.35 * noise.noise((k * 0.4, distance, 3)) + 0.12 * rng.uniform(-1, 1)) * math.sin(math.pi * k / n) ** 0.6) for k in range(n + 1)]
    v = []
    for k in range(n + 1):
        a = math.radians(azimuth + (k / n - 0.5) * width)
        for z in (-5, top[k]):
            v.append((math.sin(a) * distance, math.cos(a) * distance, z))
    return s.add(v, [(2 * k, 2 * k + 2, 2 * k + 3, 2 * k + 1) for k in range(n)], (0, 0, 0))


def great_tree(rng, height, r):
    s = Shape()
    def grow(at, way, l, r, level):
        p = wander(rng, at, way, l, 6, 0.16, (0, 0, 0.03))
        s.add(*tube(p, taper(r, r * 0.35, 7), 7), (0, 0, 0))
        if level:
            for _ in range(4):
                q = rng.randint(3, 6)
                grow(p[q], ((p[q] - p[q - 1]).normalized() + Vector((rng.gauss(0, 0.8), rng.gauss(0, 0.5), rng.uniform(-0.1, 0.5)))).normalized(), l * rng.uniform(0.4, 0.62), r * 0.4, level - 1)
    grow((0, 0, -5), (rng.gauss(0, 0.1), 0, 1), height, r, 3)
    for k in range(5):
        s.add(*tube([(0, 0, height * 0.12), ((k - 2) * r * 1.4, -r, -3)], [r * 0.6, r * 0.2], 6), (0, 0, 0))
    return s


def placed(shape, azimuth, distance):
    return Shape().join(shape, around(azimuth, distance))


def frostgrave():
    rng = random.Random(4)
    fog = "#6b7782"
    heavens(fog, "#343e49", "#8d99a4", 0.8, 0.5, "#6b7782", 1.3)
    moon(40, 47, 6, "#dfe8ee", "#b9c6d0")
    silhouettes([mountains(rng, a, 130, h, d) for a, h, d in ((0, 60, 300), (120, 75, 300), (240, 55, 300), (60, 34, 220), (190, 40, 220), (310, 36, 220))], "#47525d", fog, 70)
    silhouettes([placed(castle(rng, 13, 110, 78), 25, 200), placed(castle(rng, 6, 40, 45, 0.6), 150, 190), placed(castle(rng, 5, 34, 52, 0.4), 255, 190)], "#2a323b", fog, 60)


def bloodmire():
    rng = random.Random(8)
    fog = "#47140f"
    heavens(fog, "#150404", "#7c1d14", 0.75, 0.7, "#2c0a08", 5.1, 3.5)
    eclipse(-20, 34, 6, "#ff4a22", "#a51c10")
    teeth = []
    for k in range(34):
        a = k * 360 / 34 + rng.uniform(-4, 4)
        h, w = rng.uniform(16, 62), rng.uniform(4, 9)
        lean = rng.uniform(-14, 14)
        teeth.append(placed(Shape().add(*tube([(0, 0, -5), (lean * 0.25, 0, h * 0.5), (lean, 0, h)], [w, w * 0.62, 0.1], 6), (0, 0, 0)), a, rng.uniform(170, 290)))
    ribs = Shape()
    for k in range(7):
        for side in (-1, 1):
            x = (k - 3) * 17
            ribs.add(*tube([(x + side * 2, side * 26 * math.sin(a), 46 * (0.5 + 0.55 * math.cos(a))) for a in (0.1, 0.7, 1.3, 1.9, 2.6)], [3.2, 3, 2.4, 1.8, 0.4], 6), (0, 0, 0))
    ribs.add(*tube([(-75, 0, 30), (-30, 0, 47), (30, 0, 48), (80, 0, 34)], [1.5, 3.6, 3.6, 1.2], 7), (0, 0, 0))
    silhouettes([*teeth, placed(ribs, 60, 210), placed(castle(rng, 9, 70, 62, 0.3), -22, 230)], "#1a0504", fog, 48)


def hollow_woods():
    rng = random.Random(12)
    fog = "#39402f"
    heavens(fog, "#12160f", "#4c5540", 0.7, 0.6, "#20251b", 9.4)
    moon(70, 38, 4.2, "#cfd6b0", "#7d8a5c")
    far = [placed(great_tree(rng, rng.uniform(60, 130), rng.uniform(4, 9)), k * 360 / 17 + rng.uniform(-6, 6), rng.uniform(150, 290)) for k in range(17)]
    silhouettes([*far, placed(castle(rng, 7, 46, 66, 0.4), 66, 260)], "#10140d", fog, 75)


def ashen_void():
    rng = random.Random(16)
    fog = "#54443a"
    heavens(fog, "#17110f", "#86604a", 0.75, 0.55, "#1c0f0a", 14.2, 4)
    eclipse(0, 40, 8, "#ffb050", "#c2541c")
    far = []
    for k in range(15):
        a, d = k * 24 + rng.uniform(-7, 7), rng.uniform(180, 300)
        island, z, w = Shape(), rng.uniform(-20, 40), rng.uniform(22, 60)
        island.add(*blob((0, 0, 0), w * 0.6, k, 0.45, 3, (1, 0.5, 0.28)), (0, 0, 0))
        island.add(*blob((0, 0, -w * 0.25), w * 0.36, k + 50, 0.6, 3, (1, 0.5, 1.2)), (0, 0, 0))
        if k % 2 == 0:
            island.join(castle(rng, rng.randint(4, 8), w * 0.9, w * 1.0, 0.35), Matrix.Translation((0, 0, w * 0.08)))
        far.append(Shape().join(island, Matrix.Translation((0, 0, z)) @ around(a, d)))
    silhouettes(far, "#1b1411", "#54443a", 30)


SKIES = {"frostgrave": frostgrave, "bloodmire": bloodmire, "hollow_woods": hollow_woods, "ashen_void": ashen_void}
(ASSETS / "textures/environment").mkdir(parents=True, exist_ok=True)
for name in ARGS or SKIES:
    fresh()
    SKIES[name]()
    sc = cycles(2048, 1024, 24)
    sc.cycles.transparent_max_bounces = 16
    c = bpy.data.cameras.new("c")
    c.type, c.panorama_type, c.clip_end = "PANO", "EQUIRECTANGULAR", 2000
    o = bpy.data.objects.new("c", c)
    o.location, o.rotation_euler = (0, 0, 2), (math.pi / 2, 0, 0)
    sc.collection.objects.link(o)
    sc.camera = o
    render(ASSETS / f"textures/environment/{name}.png")
    print("SKY", name, flush=True)
