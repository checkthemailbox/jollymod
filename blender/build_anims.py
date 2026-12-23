"""Makes the mod's keyframed animations and exports them for the game (assets/jollymod/anims/NAME.bin, see Clip.java):

    fire_GUN     what a shot does to a gun, to who holds it and to the view, and the empty case that flies out
    raise        a gun coming up to the eye (one second long; the game plays it as fast as it needs)
    steal_door   somebody opens a car's door, drags the driver out and gets in
    steal_smash  the same through the broken window
    ride_in      Jensen drives up, the player gets in, they drive off
    ride_out     they arrive, the player gets out, he drives away
    phone_out    your own view: the phone comes out of the pocket, both hands take it, its screen goes on
    phone_in     and back into the pocket
    phone_tap    the right hand goes to a point on the screen, taps it and goes back
    phone_body   how all that looks on the player's model

Every animation is a scene of its own: open jolly_anims.blend and press play. Run it inside Blender, or
    blender --background --python "$PWD/blender/build_anims.py"

Space: that of the car models, in blocks: y up, the front towards -z, the driver on the -x side; everything hangs on an empty
called "space" that turns this into Blender's z-up. People are the game's: flat boxes in pixels, no elbows; an arm reaches for
an empty (its hand) through two constraints.
"""
import json
import math
import os
import struct
import sys

import bpy
from mathutils import Matrix, Vector

ROOT = globals().get("ROOT") or os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(ROOT, "blender"))
import build_cars as cars  # noqa: E402
import car_kit as kit  # noqa: E402

PX = 0.9375 / 16  # a player's pixel, in blocks
PALM = 9  # how far down the arm the hand closes, as in DriverArms.java
RIGHT, LEFT = 1, -1  # the side of x their arms and legs are on


# ---------------------------------------------------------------- keys

def curves(ob):
    a = ob.animation_data.action
    if hasattr(a, "fcurves"):
        return list(a.fcurves)
    return [c for layer in a.layers for strip in layer.strips for bag in strip.channelbags if bag.slot == ob.animation_data.action_slot for c in bag.fcurves]


def key(ob, t, loc=None, rot=None, amount=None, ease=None):
    """One key at t seconds: a place, a turn in degrees, a number. ease: how it goes on from here (Blender's names)."""
    f = t * bpy.context.scene.render.fps
    paths = []
    if loc is not None:
        ob.location = loc
        paths.append("location")
    if rot is not None:
        ob.rotation_euler = [math.radians(a) for a in rot]
        paths.append("rotation_euler")
    if amount is not None:
        ob["amount"] = float(amount)
        paths.append('["amount"]')
    for p in paths:
        ob.keyframe_insert(p, frame=f)
    if ease:
        for c in curves(ob):
            if c.data_path in paths:
                for k in c.keyframe_points:
                    if abs(k.co.x - f) < 1e-3:
                        k.interpolation = ease


def empty(name, parent=None, size=0.1):
    o = bpy.data.objects.new(name, None)
    o.empty_display_size = size
    o["amount"] = 0.0
    bpy.context.scene.collection.objects.link(o)
    o.parent = parent
    return o


class Clip:
    def __init__(self, name, seconds, fps):
        old = bpy.data.scenes.get(name)
        self.scene = s = bpy.data.scenes.new(name + "_new")
        bpy.context.window.scene = s
        if old:
            for o in list(old.objects):
                bpy.data.objects.remove(o)
            bpy.data.scenes.remove(old)
        s.name = name
        s.render.fps, s.frame_start, s.frame_end = fps, 0, round(seconds * fps)
        self.name, self.tracks, self.marks = name, [], []
        self.space = empty("space")
        self.space.rotation_euler = (math.pi / 2, 0, 0)

    def track(self, name, ob, base=None):
        """ob's place in the game's space, or relative to another object."""
        self.tracks.append((name, ob, base or self.space))

    def mark(self, name, t):
        self.scene.timeline_markers.new(name, frame=round(t * self.scene.render.fps))
        self.marks.append((name, t))

    def export(self):
        s = self.scene
        n = s.frame_end + 1
        rows = [[] for _ in self.tracks]
        for f in range(n):
            s.frame_set(f)
            for row, (_, ob, base) in zip(rows, self.tracks):
                m = base.matrix_world.inverted() @ ob.matrix_world
                q = m.to_quaternion()
                if row and sum(a * b for a, b in zip((q.x, q.y, q.z, q.w), row[-1][3:7])) < 0:
                    q.negate()
                row.append((*m.translation, q.x, q.y, q.z, q.w, ob.get("amount", 0.0)))
        text = lambda x: struct.pack("<B", len(x)) + x.encode()
        out = os.path.join(ROOT, "src/main/resources/assets/jollymod/anims")
        os.makedirs(out, exist_ok=True)
        with open(os.path.join(out, self.name + ".bin"), "wb") as fh:
            fh.write(b"JANM" + struct.pack("<4i", s.render.fps, n, len(self.tracks), len(self.marks)))
            for name, t in self.marks:
                fh.write(text(name) + struct.pack("<f", t))
            for (name, _, _), row in zip(self.tracks, rows):
                fh.write(text(name))
                for r in row:
                    fh.write(struct.pack("<8f", *r))
        return {"seconds": (n - 1) / s.render.fps, "tracks": len(self.tracks)}


# ---------------------------------------------------------------- guns

# pixels per centimetre as in build_guns.py, how far part 2 travels (blocks), and where the cases come out (centimetres)
GUNS = {"pistol": (0.27, 0.06, (1.4, 6.9, -3)), "smg": (0.235, 0.05, (2.0, 8.2, -4.5)), "rifle": (0.23, 0.12, (1.9, 8.0, -6)),
        "shotgun": (0.22, 0.12, (2.0, 7.0, -10.5)), "sniper": (0.215, 0.115, (1.9, 8.2, -7))}
# (seconds, back, up in blocks; muzzle up, muzzle right, roll in degrees): the blow, the top of the kick, the way back, a little too far, still
KICKS = {
    "pistol": [(0, 0, 0, 0, 0, 0), (0.03, 0.05, 0.004, 5, 0.6, 0), (0.075, 0.066, 0.016, 17, 1.6, -3), (0.17, 0.022, 0.006, 6, 0.4, -1.5), (0.27, -0.008, -0.003, -2.4, -0.3, 0.8), (0.42, 0, 0, 0, 0, 0)],
    "smg": [(0, 0, 0, 0, 0, 0), (0.025, 0.022, 0.001, 0.8, 0.5, 0.4), (0.055, 0.028, 0.002, 1.7, 0.8, -0.8), (0.12, 0.008, 0, 0.5, -0.3, 0.5), (0.19, -0.004, 0, -0.4, -0.1, 0), (0.3, 0, 0, 0, 0, 0)],
    "rifle": [(0, 0, 0, 0, 0, 0), (0.025, 0.034, 0.002, 1.2, 0.5, 0.5), (0.06, 0.044, 0.004, 2.9, 1.0, -1.2), (0.14, 0.013, 0.001, 0.9, -0.4, 0.6), (0.22, -0.006, 0, -0.7, -0.1, 0), (0.36, 0, 0, 0, 0, 0)],
    "shotgun": [(0, 0, 0, 0, 0, 0), (0.035, 0.085, 0.004, 4, 0.5, 0), (0.09, 0.115, 0.02, 11.5, 1.8, -4), (0.22, 0.04, 0.006, 4, 0.5, -2), (0.32, 0.0, -0.012, -4.5, 0, -7), (0.42, 0.022, -0.016, -5.5, -1, -9),
                (0.56, -0.018, -0.01, -3, 0.5, -5), (0.72, 0.004, 0.002, 0.8, 0, 1), (0.95, 0, 0, 0, 0, 0)],
    "sniper": [(0, 0, 0, 0, 0, 0), (0.035, 0.1, 0.004, 3, 0.4, 0), (0.1, 0.135, 0.018, 8.5, 1.2, -3), (0.26, 0.045, 0.004, 2.6, 0.2, -1), (0.4, 0.006, -0.004, -1.4, 0, 0), (0.55, 0.008, -0.006, -1, -1.2, 5), (0.68, 0.026, -0.008, 0.6, -1.4, 6),
               (0.86, 0.004, -0.006, -0.6, -0.6, 4), (1.02, 0, 0, -0.3, 0, 1), (1.25, 0, 0, 0, 0, 0)],
}


def fire(gun):
    scale, travel, port = GUNS[gun]
    kicks = KICKS[gun]
    long = max(kicks[-1][0], 0.7)
    c = Clip("fire_" + gun, long, 60)
    g, slide, case, body, view, flash, bolt = (empty(n, c.space) for n in ("gun", "slide", "case", "body", "view", "flash", "bolt"))
    slide.parent = case.parent = g
    for t, back, up, muzzle, right, roll in kicks:
        key(g, t, (0, up, back), (muzzle, -right, roll))
    strong = {"pistol": 0.5, "smg": 0.3, "rifle": 0.45, "shotgun": 1.15, "sniper": 1.3}[gun]  # through the shoulder into the body
    for t, z, lean in ((0, 0, 0), (0.05, 1, 2.6), (0.11, 1.15, 4), (0.26, 0.35, 1.2), (0.4, -0.12, -0.5), (0.58, 0, 0)):
        key(body, t, (0, 0, z * strong), (lean * strong, 0, 0))
    for t, up, side, roll in ((0, 0, 0, 0), (0.035, 0.75, 0.5, 0.5), (0.075, 1, 1, -0.4), (0.17, 0.62, 0.7, 0.2), (0.32, 0.22, 0.35, 0), (0.55, 0.12, 0.25, 0)):  # most of it comes back by itself
        key(view, t, None, (up, side, roll))
    for t, a in ((0, 1), (0.045, 1), (0.09, 0)):
        key(flash, t, amount=a, ease="LINEAR")
    out = 0.02
    if gun == "shotgun":
        out = 0.4
        for t, z in ((0, 0), (0.27, 0), (0.41, travel), (0.46, travel), (0.6, 0)):
            key(slide, t, (0, 0, z), (0, 0, 0))
    elif gun == "sniper":  # up, back, forwards, down, with the right hand on it
        out = 0.66
        for t, z, turn in ((0, 0, 0), (0.44, 0, 0), (0.54, 0, 60), (0.57, 0, 60), (0.67, travel, 60), (0.72, travel, 60), (0.84, 0, 60), (0.87, 0, 60), (0.97, 0, 0)):
            key(slide, t, (0, 0, z), (0, 0, turn))
        for t, a in ((0, 0), (0.26, 0), (0.42, 1), (0.99, 1), (1.16, 0)):
            key(bolt, t, amount=a)
    elif gun != "smg":  # its cocking handle stays where it is
        for t, z in ((0, 0), (0.028, travel), (0.05, travel), (0.1, 0)):
            key(slide, t, (0, 0, z), (0, 0, 0))
    else:
        key(slide, 0, (0, 0, 0), (0, 0, 0))
    # the empty case: out to the right, spinning, and down
    p = Vector(port) * scale / 16
    v = Vector((1.9, 1.5, 0.7)) if gun != "shotgun" else Vector((1.5, 1.0, 0.5))
    key(case, 0, tuple(p), (0, 0, 0), 0, "CONSTANT")
    n = 14
    for i in range(n + 1):
        t = i * 0.55 / n
        if out + t > long:
            break
        key(case, out + t, tuple(p + v * t + Vector((0, -5.2 * t * t, 0))), (900 * t, 260 * t, 500 * t), 1, "LINEAR")
    if out + 0.55 < long:
        key(case, out + 0.56, amount=0, ease="CONSTANT")
    for name, ob in (("gun", g), ("body", body), ("view", view), ("flash", flash), ("bolt", bolt)):
        c.track(name, ob)
    c.track("slide", slide, g)
    c.track("case", case, g)
    bring_gun(gun, g, slide)
    return c


def raise_():
    c = Clip("raise", 1, 60)
    g, blend = empty("gun", c.space), empty("blend", c.space)
    for t, a in ((0, 0), (0.12, 0.02), (0.5, 0.62), (0.8, 1.035), (1, 1)):
        key(blend, t, amount=a)
    for t, back, up, muzzle, roll in ((0, 0, 0, 0, 0), (0.3, 0.03, -0.02, -9, 9), (0.62, 0.0, 0.012, -3, 4), (0.82, 0.022, 0.008, 2.6, -1.5), (1, 0, 0, 0, 0)):
        key(g, t, (0, up, back), (muzzle, 0, roll))
    c.track("gun", g)
    c.track("blend", blend)
    return c


# ---------------------------------------------------------------- models to look at

def load_mesh(name):
    return open(os.path.join(cars.MESHES, name + ".bin"), "rb").read()


def mesh_object(name, raw, parts, holder, pivot):
    import numpy as np
    n, nv, nt = np.frombuffer(raw, "<i4", 3, 4)
    at = 16 + 12 * n
    rec = np.frombuffer(raw, np.dtype([("p", "<i2", 3), ("n", "i1", 3), ("c", "u1", 4), ("gloss", "u1"), ("glow", "u1"), ("part", "u1")]), nv, at)
    q = np.frombuffer(raw, "<i4", nt * 4, at + nv * rec.dtype.itemsize + 4).reshape(-1, 4)
    q = np.concatenate([q[:, [0, 1, 2]], q[:, [2, 3, 0]]])
    q = q[(q[:, 0] != q[:, 1]) & (q[:, 1] != q[:, 2]) & np.isin(rec["part"][q[:, 0]], parts)]
    me = bpy.data.meshes.new(name)
    me.from_pydata((rec["p"] / 8192 - np.array(pivot)).tolist(), [], q.tolist())
    a = me.color_attributes.new("Col", "FLOAT_COLOR", "POINT")
    a.data.foreach_set("color", ((rec["c"] / 255.0) ** np.array([2.2, 2.2, 2.2, 1])).astype(np.float32).ravel())
    m = bpy.data.materials.get("anim_mesh")
    if not m:
        m = bpy.data.materials.new("anim_mesh")
        m.use_nodes = True
        b = next(x for x in m.node_tree.nodes if x.type == "BSDF_PRINCIPLED")
        v = m.node_tree.nodes.new("ShaderNodeVertexColor")
        v.layer_name = "Col"
        m.node_tree.links.new(v.outputs[0], b.inputs["Base Color"])
        m.node_tree.links.new(v.outputs[1], b.inputs["Alpha"])
    me.materials.append(m)
    o = bpy.data.objects.new(name, me)
    bpy.context.scene.collection.objects.link(o)
    o.parent = holder
    return o


def bring_gun(gun, body, slide):
    """The model itself, to see it move here."""
    raw = load_mesh("gun_" + gun)
    mesh_object(gun + "_body", raw, (0, 1), body, (0, 0, 0))
    mesh_object(gun + "_slide", raw, (2,), slide, (0, 0, 0))


class Car:
    """A car with its two front doors on hinges. Their "amount" is how far they are open, in radians."""

    def __init__(self, c, name):
        self.at = empty("car", c.space, 0.5)
        raw = load_mesh("car_" + name)
        doors = {}
        for side in "lr":
            i = kit.ID["door_" + side]
            pivot = struct.unpack_from("<3f", raw, 16 + 12 * i)
            pivot = tuple(q / 16 for q in pivot)
            h = empty("door_" + side, self.at)
            h.location = pivot
            mesh_object("door_mesh_" + side, raw, (i, kit.ID["mirror_" + side]), h, pivot)
            doors[side] = h
        gone = {kit.ID[p] for p in ("door_l", "door_r", "mirror_l", "mirror_r", "glass")}
        mesh_object("body", raw, [i for i in range(40) if i not in gone], self.at, (0, 0, 0))
        self.doors = doors

    def door(self, side, t, angle, ease=None):
        key(self.doors[side], t, None, (0, -angle if side == "l" else angle, 0), math.radians(angle), ease)

    def grip(self, side, angle, along, y, out=0.06):
        """A point on the door, so far behind its hinge, when it is open so many degrees. out: outside of it, or (below 0) inside."""
        h, s, a = self.doors[side].location, -1 if side == "l" else 1, math.radians(angle)
        return h.x + s * (along * math.sin(a) + out * math.cos(a)), y, h.z + along * math.cos(a) - out * math.sin(a)


# ---------------------------------------------------------------- people

COLOURS = {"thief": ((0.1, 0.35, 0.6), (0.12, 0.12, 0.3), (0.7, 0.48, 0.36)), "victim": ((0.6, 0.3, 0.12), (0.25, 0.2, 0.15), (0.72, 0.5, 0.4)),
           "jensen": ((0.02, 0.02, 0.02), (0.03, 0.03, 0.05), (0.75, 0.55, 0.42)), "rider": ((0.1, 0.35, 0.6), (0.12, 0.12, 0.3), (0.7, 0.48, 0.36))}


def cube(name, parent, lo, hi, colour):
    v = [(x, y, z) for x in (lo[0], hi[0]) for y in (lo[1], hi[1]) for z in (lo[2], hi[2])]
    me = bpy.data.meshes.new(name)
    me.from_pydata(v, [], [(0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3)])
    m = bpy.data.materials.get(name) or bpy.data.materials.new(name)
    m.use_nodes = True
    next(x for x in m.node_tree.nodes if x.type == "BSDF_PRINCIPLED").inputs["Base Color"].default_value = (*colour, 1)
    m.diffuse_color = (*colour, 1)
    me.materials.append(m)
    o = bpy.data.objects.new(name, me)
    o["amount"] = 0.0
    bpy.context.scene.collection.objects.link(o)
    o.parent = parent
    return o


class Person:
    """root: where the feet are and which way they face; hip, torso: how they bend; hand[side]: what an arm reaches for, in pixels from the feet."""
    IDLE = (6.4, 13.2, -0.6)

    def __init__(self, c, name, parent=None):
        self.c, self.name = c, name
        shirt, legs, skin = COLOURS[name]
        self.root = empty(name, parent or c.space, 4)
        self.root.scale = (PX, PX, PX)
        self.hip = empty(name + "_hip", self.root, 2)
        self.hip.location = (0, 12, 0)
        self.torso = empty(name + "_torso", self.hip, 2)
        self.body = cube(name + "_body", self.torso, (-4, -12, -2), (4, 0, 2), shirt)
        self.head = cube(name + "_head", self.torso, (-4, 0, -4), (4, 8, 4), skin)
        self.body.location = self.head.location = (0, 12, 0)
        self.arm, self.leg, self.hand = {}, {}, {}
        for s in (RIGHT, LEFT):
            side = "right" if s > 0 else "left"
            h = self.hand[s] = empty(f"{name}_{side}_hand", self.root, 1)
            a = self.arm[s] = cube(f"{name}_{side}_arm", self.torso, (min(-s, 3 * s), -10, -2), (max(-s, 3 * s), 2, 2), shirt)
            a.location = (5 * s, 10, 0)
            near = a.constraints.new("LIMIT_DISTANCE")  # the shoulder gives a little so that the hand is really there
            near.target, near.distance, near.limit_mode = h, PALM * PX, "LIMITDIST_ONSURFACE"
            to = a.constraints.new("DAMPED_TRACK")
            to.target, to.track_axis = h, "TRACK_NEGATIVE_Y"
            b = self.leg[s] = cube(f"{name}_{side}_leg", self.hip, (-2, -12, -2), (2, 0, 2), legs)
            b.location = (1.9 * s, 0, 0)
        c.track(name + ".root", self.root)
        for part, ob in (("head", self.head), ("body", self.body), ("right_arm", self.arm[1]), ("left_arm", self.arm[-1]), ("right_leg", self.leg[1]), ("left_leg", self.leg[-1])):
            c.track(f"{name}.{part}", ob, self.root)

    def go(self, t, at, turn, seat=0, ease=None):
        """seat: how much of the way into the car they are up or down with (1: they sit in it)."""
        key(self.root, t, at, (0, turn, 0), seat, ease)

    def bend(self, t, forward=0, right=0, twist=0, low=0, ahead=0):
        """Bends at the hips, in degrees; low: how many pixels the hips are lower than when standing."""
        key(self.torso, t, None, (-forward, twist, -right))
        key(self.hip, t, (0, 12 - low, -ahead))

    def look(self, t, up=0, left=0, tilt=0):
        key(self.head, t, None, (up, left, tilt))

    def step(self, t, right, left, open_=0):
        """How far each leg swings forward, in degrees."""
        key(self.leg[1], t, None, (right, -open_, 0))
        key(self.leg[-1], t, None, (left, open_, 0))

    def walk(self, t0, t1, steps, swing=26, first=1):
        for i in range(steps + 1):
            a = 0 if i in (0, steps) else swing * first * (1 if i % 2 else -1)
            self.step(t0 + (t1 - t0) * i / steps, a, -a)

    def reach(self, side, t, me=None, car=None):
        """me: a place in pixels from their feet; car: one in the car's space, in blocks (key the root first)."""
        if car is not None:
            s = bpy.context.scene
            s.frame_set(int(t * s.render.fps), subframe=t * s.render.fps % 1)
            me = self.root.matrix_world.inverted() @ (self.c.space.matrix_world @ Vector(car))
        key(self.hand[side], t, tuple(me))

    def idle(self, t):
        for s in (RIGHT, LEFT):
            self.reach(s, t, (self.IDLE[0] * s, *self.IDLE[1:]))

    def sit(self, t):
        self.bend(t)
        self.step(t, 81, 81, 18)
        self.look(t)


# ---------------------------------------------------------------- stealing a car

SEAT = (-0.3438, 0.1875 - 0.6, 0.1875)  # the feet of the Civic's driver, for whom these are made; the game moves it all to the other cars' seats
WHEEL = {RIGHT: (-0.19, 0.72, -0.36), LEFT: (-0.5, 0.72, -0.36)}


def steal(smash):
    o = 1.0 if smash else 0.0  # the window takes that much longer
    c = Clip("steal_smash" if smash else "steal_door", 3.7 + o, 30)
    car = Car(c, "civic_type_r")
    c.track("door_l", car.doors["l"], car.at)
    a, v = Person(c, "thief"), Person(c, "victim")
    handle = 0.98  # behind the hinge

    # the door
    car.door("l", 0, 0)
    car.door("l", 0.26 + o, 0)
    car.door("l", 0.42 + o, 22)
    car.door("l", 0.72 + o, 66)
    car.door("l", 0.9 + o, 62)
    car.door("l", 2.5 + o, 62)
    car.door("l", 2.62 + o, 44)
    car.door("l", 2.86 + o, 0, "LINEAR")
    for name, t in (("open", 0.27), ("grab", 0.86), ("out", 1.0), ("land", 1.72), ("close", 2.86), ("seated", 3.05)):
        c.mark(name, t + o)

    # the thief's feet
    if smash:
        a.go(0, (-1.5, 0, 0.12), -90)
        a.go(0.3, (-1.62, 0, 0.16), -72)
        a.go(0.46, (-1.34, 0, 0.1), -98)
        a.go(1.05, (-1.36, 0, 0.1), -92)
    else:
        a.go(0, (-1.55, 0, 0.1), -90)
    a.go(0.27 + o, (-1.5, 0, 0.1), -90)
    a.go(0.6 + o, (-1.72, 0, 0.5), -78)
    a.go(0.86 + o, (-1.42, 0, 0.3), -84)
    a.go(1.0 + o, (-1.44, 0, 0.34), -80)
    a.go(1.28 + o, (-1.62, 0, 0.72), -25)
    a.go(1.52 + o, (-1.55, 0, 0.88), 48)
    a.go(1.75 + o, (-1.45, 0, 0.72), 10)
    a.go(2.0 + o, (-1.2, 0, 0.36), -8, 0)
    a.go(2.24 + o, (-0.78, -0.12, 0.24), -4, 0.4)
    a.go(2.46 + o, SEAT, 0, 1)
    # and the rest of them
    for t, forward, right, twist, low in ((0, 0, 0, 0, 0), (0.27, 6, 0, 0, 0), (0.6, 0, 0, -8, 0), (0.86, 36, 0, 0, 0.6), (1.0, 40, 0, 0, 0.8), (1.28, 10, 0, 14, 0.4), (1.52, 16, 0, 22, 0.6), (1.75, 6, 0, 0, 0),
                                          (2.0, 20, 14, 0, 0.6), (2.24, 34, 24, 0, 1.2), (2.46, 8, -4, 0, 0), (2.6, 6, -24, 0, 0), (2.86, 2, -8, 0, 0), (3.05, 0, 0, 0, 0)):
        if t or not smash:
            a.bend(t + o, forward, right, twist, low)
    a.look(0, -6)
    a.look(0.27 + o, -14)
    a.look(0.86 + o, 14)
    a.look(1.28 + o, 0, 10)
    a.look(1.52 + o, -12, 4)
    a.look(1.75 + o, 0, -20)
    a.look(2.24 + o, 16, 0, 10)
    a.look(2.6 + o, -10, 34)
    a.look(3.05 + o)
    for t, r, l in ((0.27, 4, -4), (0.42, -20, 18), (0.6, 14, -14), (0.72, 24, -20), (0.86, -14, 26), (1.0, -18, 26), (1.15, 14, -18), (1.28, -20, 20), (1.52, -26, 28), (1.64, 18, -14), (1.75, -20, 18), (1.88, 20, -20), (2.0, 34, -4), (2.24, 78, 14)):
        a.step(t + o, r, l)
    a.step(2.46 + o, 81, 70, 12)
    a.step(2.58 + o, 81, 81, 18)

    if smash:
        for t, forward, right, twist in ((0, 0, 0, 0), (0.3, -4, 0, -34), (0.46, 12, 0, 30), (0.62, 6, 0, 16), (0.84, 26, 0, 6), (1.02, 24, 0, 4)):
            a.bend(t, forward, right, twist, 0.3)
        for t, r, l in ((0, 0, 0), (0.3, -22, 18), (0.46, 10, 24), (0.7, 4, 14), (1.0, 4, 8)):
            a.step(t, r, l)
        a.idle(0)
        a.reach(RIGHT, 0.3, (9.5, 24, 6.5))
        a.reach(RIGHT, 0.4, (8, 24, -4))
        a.reach(RIGHT, 0.46, car=(-0.78, 1.16, 0.08))
        a.reach(RIGHT, 0.56, car=(-0.7, 1.14, 0.06))
        a.reach(RIGHT, 0.7, car=(-0.98, 1.2, 0.1))
        a.reach(RIGHT, 0.88, car=(-0.68, 0.86, 0.06))  # in through the hole to the lock
        a.reach(RIGHT, 1.02, car=(-0.7, 0.9, 0.06))
        a.reach(RIGHT, 1.12, car=(-1.06, 1.12, 0.08))
        a.reach(LEFT, 0.3, (-7, 21, -7))
        a.reach(LEFT, 0.46, (-8, 17, 2))
        a.reach(LEFT, 0.8, car=(-1.0, 1.02, -0.32))  # on the sill
        a.reach(LEFT, 1.05, car=(-1.0, 1.02, -0.32))
        c.mark("smash", 0.46)
        c.mark("unlock", 0.95)
    else:
        a.idle(0)
    a.reach(RIGHT, 0.2 + o, car=car.grip("l", 0, handle, 0.7))
    a.reach(RIGHT, 0.27 + o, car=car.grip("l", 0, handle, 0.7))
    a.reach(RIGHT, 0.42 + o, car=car.grip("l", 22, handle, 0.7))
    a.reach(RIGHT, 0.58 + o, (8, 17, -5))
    a.reach(LEFT, 0.3 + o, (-6.5, 14, -2))
    a.reach(LEFT, 0.6 + o, (-7, 19, -7))
    # the grip on the driver's jacket, and the swing
    hold = {RIGHT: (-0.7, 0.86, 0.34), LEFT: (-0.7, 0.84, 0.06)}
    for s in (RIGHT, LEFT):
        a.reach(s, 0.86 + o, car=hold[s])
        a.reach(s, 1.0 + o, car=hold[s])

    # the driver
    v.go(0, SEAT, 0, 1)
    v.go(0.92 + o, SEAT, 0, 1)
    v.go(1.12 + o, (-0.78, -0.28, 0.2), 14, 0.6)
    v.go(1.3 + o, (-1.35, 0.02, 0.16), 48 if not smash else -30, 0)
    v.go(1.5 + o, (-2.0, 0, 0.08), 82 if not smash else -72, 0)
    v.go(1.72 + o, (-2.5, 0, 0.0), 88 if not smash else -84, 0)
    v.go(1.95 + o, (-2.72, 0, -0.02), 90 if not smash else -88, 0)
    v.go(2.6 + o, (-2.72, 0, -0.02), 90 if not smash else -88, 0)
    v.go(3.25 + o, (-2.8, 0, 0.0), 40 if not smash else -80, 0)
    v.go(3.7 + o, (-2.8, 0, 0.0), -70, 0)
    v.sit(0)
    hands = lambda t, r, l: (v.reach(RIGHT, t, r), v.reach(LEFT, t, l))
    wheel = ((3.2, 18.8, -8.6), (-3.2, 18.8, -8.6))
    hands(0, *wheel)
    if smash:  # ducks away from the glass
        v.bend(0.42)
        v.look(0.42, 0, 50)
        hands(0.42, *wheel)
        v.bend(0.56, 12, 26)
        v.look(0.56, -16, -30, -14)
        hands(0.56, (4, 27, -8), (-5, 28, -5))
        v.bend(1.1, 8, 20)
        v.look(1.1, -4, 26, -8)
        hands(1.1, (4, 24, -9), (-6, 25, -6))
    else:  # sees who opens the door
        v.look(0.2, 0, 0)
        v.look(0.45, 4, 62)
        v.bend(0.45)
        v.bend(0.8, 0, 12)
        hands(0.5, *wheel)
        hands(0.8, (5, 22, -9), (-5, 24, -7))
    v.step(0.92 + o, 81, 81, 18)
    v.bend(0.92 + o, 0, 6)
    v.look(0.92 + o, 6, 50)
    v.bend(1.12 + o, 14, -30)
    v.step(1.12 + o, 70, 62, 10)
    hands(1.12 + o, (8, 26, -8), (-10, 25, -5))
    v.look(1.3 + o, 14, 10)
    if not smash:  # forwards, onto the hands and the belly
        v.bend(1.3 + o, 26, -14, 0, 2)
        v.step(1.3 + o, 34, -10)
        hands(1.3 + o, (10, 27, -6), (-10, 22, -8))
        v.bend(1.5 + o, 46, 0, 0, 3.5)
        v.step(1.5 + o, -28, 30)
        hands(1.5 + o, (8, 16, -14), (-8, 17, -14))
        v.bend(1.72 + o, 86, 0, 0, 9.6)
        v.step(1.72 + o, -86, -78)
        v.look(1.72 + o, 34)
        hands(1.72 + o, (9, 0.8, -15), (-9, 0.8, -15))
        v.bend(1.95 + o, 88, 0, 0, 9.8)
        v.step(1.95 + o, -90, -88)
        v.look(1.95 + o, 6, 24)
        hands(1.95 + o, (9.5, 0.8, -14), (-9.5, 0.8, -14))
        v.bend(2.35 + o, 88, 0, 0, 9.8)
        v.step(2.35 + o, -90, -88)
        v.look(2.35 + o, 20, -10)
        hands(2.35 + o, (8, 0.8, -12), (-8, 0.8, -12))
        v.bend(2.7 + o, 58, 0, 0, 6.5)  # up on the hands, a knee, both feet
        v.step(2.7 + o, -74, -20)
        v.look(2.7 + o, 30)
        hands(2.7 + o, (6.5, 1, -12), (-6.5, 1, -12))
        v.bend(3.0 + o, 34, 0, 0, 3)
        v.step(3.0 + o, -36, 32)
        hands(3.0 + o, (7, 10, -9), (-7, 11, -8))
    else:  # backwards, into a sitting slide on the back
        v.bend(1.3 + o, 10, -10, 0, 2)
        v.step(1.3 + o, 30, 10)
        hands(1.3 + o, (9, 27, -7), (-9, 26, -7))
        v.bend(1.5 + o, -22, 0, 0, 4)
        v.step(1.5 + o, 40, 8)
        hands(1.5 + o, (11, 24, -5), (-11, 25, -4))
        v.bend(1.72 + o, -74, 0, 0, 9.8)
        v.step(1.72 + o, 100, 82)
        v.look(1.72 + o, -36)
        hands(1.72 + o, (11, 3, 9), (-11, 3, 9))
        v.bend(1.95 + o, -84, 0, 0, 9.9)
        v.step(1.95 + o, 88, 86, 8)
        v.look(1.95 + o, -10, 14)
        hands(1.95 + o, (11, 1, 7), (-11, 1, 7))
        v.bend(2.35 + o, -80, 0, 0, 9.9)
        v.step(2.35 + o, 88, 86, 8)
        v.look(2.35 + o, -30, -8)
        hands(2.35 + o, (9, 1, 6), (-9, 1, 6))
        v.bend(2.7 + o, -18, 0, 0, 9.4)  # sits up, then onto the feet
        v.step(2.7 + o, 84, 60, 6)
        hands(2.7 + o, (8, 2.4, 6), (-8, 2.4, 6))
        v.bend(3.0 + o, 30, 0, 0, 4)
        v.step(3.0 + o, 46, -14)
        hands(3.0 + o, (8, 12, -5), (-8, 11, -4))
    v.look(3.0 + o, 0, -20)
    v.bend(3.3 + o, 6)
    v.step(3.3 + o, -8, 8)
    v.look(3.3 + o, 0, 0)
    hands(3.3 + o, (7, 17, -5), (-6.6, 14, -2))
    v.bend(3.5 + o, 4, 0, 14)
    hands(3.5 + o, (7, 27, -6), (-6.6, 13.4, -1))  # a fist after the car
    v.bend(3.7 + o)
    v.step(3.7 + o, 0, 0)
    hands(3.7 + o, (6.4, 13.2, -0.6), (-6.4, 13.2, -0.6))

    # the hands stay on the jacket until they let go
    fps = c.scene.render.fps
    for f in range(math.ceil((1.03 + o) * fps), int((1.46 + o) * fps) + 1, 2):
        t = f / fps
        c.scene.frame_set(f)
        for s in (RIGHT, LEFT):
            grab = v.torso.matrix_world @ Vector((-6.2 * (0.7 if s > 0 else 1), 9.4, 2.4 * s))
            a.reach(s, t, car=c.space.matrix_world.inverted() @ grab)
    a.reach(RIGHT, 1.6 + o, (7, 19, -8))
    a.reach(LEFT, 1.6 + o, (-9, 20, -7))
    # in: a hand on the roof, one on the wheel, and the door shut
    a.reach(LEFT, 1.85 + o, (-7, 18, -5))
    a.reach(RIGHT, 1.85 + o, (7, 17, -6))
    a.reach(RIGHT, 2.1 + o, car=(-0.62, 1.0, -0.2))
    a.reach(RIGHT, 2.3 + o, car=WHEEL[RIGHT])
    a.reach(RIGHT, 3.05 + o, car=WHEEL[RIGHT])
    a.reach(LEFT, 2.1 + o, car=(-0.98, 1.1, -0.1))
    a.reach(LEFT, 2.36 + o, car=(-0.9, 1.0, -0.1))
    for t, angle in ((2.62, 44), (2.74, 22), (2.86, 0)):
        a.reach(LEFT, t + o, car=car.grip("l", angle, 0.66, 0.68, -0.14))
    a.reach(LEFT, 3.05 + o, car=WHEEL[LEFT])
    return c


# ---------------------------------------------------------------- the ride home

RIDE = "rtx"
RIDE_SEAT = (0.3438, 0.1562 - 0.6, 0.5625)  # the passenger's feet
STAND = (1.7, 0, 0.72)  # where the player is when the car stops


def ride(home):
    c = Clip("ride_out" if home else "ride_in", 7.4 if home else 7.2, 30)
    car = Car(c, RIDE)
    c.track("car", car.at)
    c.track("door_r", car.doors["r"], car.at)
    j, p = Person(c, "jensen", car.at), Person(c, "rider")
    driver = (-RIDE_SEAT[0], *RIDE_SEAT[1:])
    j.go(0, driver, 0, 1)
    j.sit(0)
    wheel = {RIGHT: (3.0, 18.6, -8.4), LEFT: (-3.0, 18.6, -8.4)}
    for s in (RIGHT, LEFT):
        j.reach(s, 0, wheel[s])
    stop, off = (2.4, 4.85) if home else (2.5, 4.75)
    # in fast, on the brakes, a last nod; and off again
    far = 40
    key(car.at, 0, (0, 0, far), (0, 0, 0), ease="LINEAR")
    key(car.at, 1.1, (0, 0, far * 0.36), (0, 0, 0))
    key(car.at, 1.5, None, (-2.6, 0, 0))
    key(car.at, stop - 0.1, None, (-3.0, 0, 0))
    key(car.at, stop, (0, 0, 0))
    key(car.at, stop + 0.16, None, (1.0, 0, 0))
    key(car.at, stop + 0.4, None, (0, 0, 0))
    key(car.at, off, (0, 0, 0), (0, 0, 0), ease="QUAD")
    for cu in curves(car.at):  # it speeds up all the way
        for q in cu.keyframe_points:
            if q.interpolation == "QUAD":
                q.easing = "EASE_IN"
    key(car.at, off + 0.35, None, (2.4, 0, 0))
    key(car.at, off + 2.3, (0, 0, -62), (1.2, 0, 0))
    rides = p.root.constraints.new("CHILD_OF")  # they go with the car while they sit in it; it stands at zero when that changes
    rides.target = car.at
    rides.inverse_matrix = Matrix.Rotation(math.pi / 2, 4, "X").inverted()
    path = 'constraints["%s"].influence' % rides.name

    def rides_along(t, on):
        rides.influence = on
        p.root.keyframe_insert(path, frame=t * c.scene.render.fps)
        for cu in curves(p.root):
            if cu.data_path == path:
                for q in cu.keyframe_points:
                    q.interpolation = "CONSTANT"

    door = lambda *keys: [car.door("r", t, angle) for t, angle in keys]
    idle = lambda t: p.idle(t)
    if not home:
        rides_along(0, 0)
        rides_along(4.4, 1)
        c.mark("brake", 1.3)
        c.mark("open", 2.72)
        c.mark("close", 4.46)
        c.mark("off", off)
        c.mark("fade", 5.6)
        c.mark("gone", 6.6)
        door((0, 0), (2.7, 0), (3.15, 64), (4.12, 62), (4.46, 0))
        # watches it come, then walks round the door and sits down
        p.go(0, STAND, 90)
        p.go(0.4, STAND, 96)
        p.look(0, 0, 0)
        p.look(0.5, 0, 58)
        p.look(1.4, 0, 60)
        p.look(2.5, -8, -10)
        p.go(2.95, STAND, 88)
        p.go(3.3, (1.46, 0, 0.74), 62)
        p.go(3.52, (1.2, 0, 0.66), 26, 0)
        p.go(3.76, (0.78, -0.14, 0.6), 8, 0.4)
        p.go(4.0, RIDE_SEAT, 0, 1)
        for t, forward, right in ((0, 0, 0), (2.95, 0, 0), (3.3, 6, 0), (3.52, 20, -14), (3.76, 36, -24), (4.0, 8, 4), (4.2, 4, 10), (4.6, 0, 0)):
            p.bend(t, forward, right, 0, 0.8 if t == 3.76 else 0)
        p.step(0, 0, 0)
        p.step(2.95, 0, 0)
        p.step(3.12, 22, -20)
        p.step(3.3, -20, 22)
        p.step(3.52, -4, 34)
        p.step(3.76, 14, 78)
        p.step(4.0, 70, 81, 12)
        p.step(4.14, 81, 81, 18)
        p.look(3.3, -6, 10)
        p.look(3.76, 14, 0, -10)
        p.look(4.15, -4, -30)
        p.look(4.6, 0, 40)
        p.look(5.3, 2, 30)
        p.look(5.9, 0, 0)
        idle(0)
        idle(2.95)
        p.reach(LEFT, 3.3, (-6.6, 16, -5))
        p.reach(RIGHT, 3.3, (6.6, 16, -5))
        p.reach(LEFT, 3.6, car=(0.6, 1.04, 0.2))
        p.reach(RIGHT, 3.6, car=(0.99, 1.14, 0.24))
        p.reach(RIGHT, 3.86, car=(0.92, 1.0, 0.26))
        p.reach(RIGHT, 4.14, car=car.grip("r", 52, 0.62, 0.62, -0.14))
        p.reach(RIGHT, 4.3, car=car.grip("r", 22, 0.62, 0.62, -0.14))
        p.reach(RIGHT, 4.46, car=car.grip("r", 0, 0.62, 0.62, -0.14))
        for t in (4.0, 4.75):
            p.reach(LEFT, t, (-3.4, 13.4, -7.4))
        p.reach(RIGHT, 4.75, (3.4, 13.4, -7.4))
        hello = 2.75
    else:
        rides_along(0, 1)
        rides_along(2.75, 0)
        c.mark("brake", 1.2)
        c.mark("open", 2.6)
        c.mark("free", 3.95)
        c.mark("close", 4.3)
        c.mark("off", off)
        door((0, 0), (2.58, 0), (3.02, 64), (3.92, 62), (4.3, 0))
        p.go(0, RIDE_SEAT, 0, 1)
        p.go(2.8, RIDE_SEAT, 0, 1)
        p.go(3.04, (0.7, -0.2, 0.6), -24, 0.5)
        p.go(3.26, (1.12, 0, 0.7), -50, 0)
        p.go(3.55, (1.56, 0, 0.78), -20, 0)
        p.go(3.95, STAND, 88, 0)
        p.sit(0)
        for t, forward, right in ((2.7, 0, 0), (2.8, 6, 6), (3.04, 34, 16), (3.26, 16, 4), (3.55, 2, 0), (3.95, 0, 0)):
            p.bend(t, forward, right, 0, 0.8 if t == 3.04 else 0)
        p.step(2.74, 81, 81, 18)
        p.step(2.92, 81, 60, 26)
        p.step(3.04, 66, 24)
        p.step(3.26, 8, -20)
        p.step(3.42, -20, 22)
        p.step(3.6, 18, -16)
        p.step(3.78, -10, 10)
        p.step(3.95, 0, 0)
        p.look(0.9, 0, 0)
        p.look(1.5, 0, 36)
        p.look(2.3, 0, 30)
        p.look(2.8, 0, -40)
        p.look(3.04, 16, -10)
        p.look(3.55, 0, 0)
        p.look(3.95, -8, 0)
        for t in (0, 2.6):
            p.reach(LEFT, t, (-3.4, 13.4, -7.4))
            p.reach(RIGHT, t, (3.4, 13.4, -7.4))
        p.reach(RIGHT, 2.84, car=(0.9, 0.98, 0.26))
        p.reach(RIGHT, 3.04, car=(0.98, 1.1, 0.24))
        p.reach(LEFT, 3.04, car=(0.42, 0.62, 0.3))
        p.reach(LEFT, 3.26, (-7, 16, -4))
        p.reach(RIGHT, 3.3, (7, 17, -4))
        idle(3.95)
        hello = 3.45
    # Jensen looks over and lifts a hand off the wheel
    j.look(hello - 0.35)
    j.look(hello, 0, -56)
    j.look(hello + 1.15, 0, -50)
    j.look(hello + 1.5)
    j.reach(RIGHT, hello - 0.1, wheel[RIGHT])
    for i, x in enumerate((8.6, 6.8, 8.8, 6.8, 8.6)):
        j.reach(RIGHT, hello + 0.14 + i * 0.16, (x, 26.4, -7))
    j.reach(RIGHT, hello + 1.15, wheel[RIGHT])
    j.bend(hello - 0.2)
    j.bend(hello + 0.1, 0, 7)
    j.bend(hello + 1.1, 0, 5)
    j.bend(hello + 1.4)
    return c


# ---------------------------------------------------------------- phone

# your own view, seen from the middle of the raised phone: x right, y up, z towards your eyes; the phone is 0.5 blocks high
PHONE_W, PHONE_H = 0.2465, 0.5
HOLD_L, HOLD_R = (-0.128, -0.15, -0.012), (0.142, -0.165, 0.012)  # the hands while nothing happens


def box(name, size, colour, parent, at=(0, 0, 0)):
    x, y, z = (a / 2 for a in size)
    me = bpy.data.meshes.new(name)
    me.from_pydata([(a * x + at[0], b * y + at[1], c * z + at[2]) for a in (-1, 1) for b in (-1, 1) for c in (-1, 1)], [],
                   [(0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3)])
    m = bpy.data.materials.get("phone_" + name) or bpy.data.materials.new("phone_" + name)
    m.diffuse_color = (*colour, 1)
    me.materials.append(m)
    o = bpy.data.objects.new(name, me)
    bpy.context.scene.collection.objects.link(o)
    o.parent = parent
    return o


def view_scene(name, seconds):
    """The phone and the two hands, with arms to look at that come from the shoulders as in the game."""
    c = Clip(name, seconds, 60)
    phone, right, left = (empty(n, c.space, 0.03) for n in ("phone", "right", "left"))
    box("case", (PHONE_W, PHONE_H, 0.02), (0.35, 0.02, 0.05), phone, (0, 0, -0.011))
    box("glass", (PHONE_W * 0.94, PHONE_H * 0.97, 0.002), (0.02, 0.02, 0.03), phone)
    for hand, side in ((right, 1), (left, -1)):
        shoulder = empty("shoulder", c.space, 0.02)
        shoulder.location = (side * 0.3, -0.5, 0.5)
        arm = box("arm", (0.09, 0.09, 0.75), (0.55, 0.33, 0.22), hand, (0, 0, 0.375))
        turn = arm.constraints.new("DAMPED_TRACK")
        turn.target, turn.track_axis = shoulder, "TRACK_Z"
    c.track("phone", phone)
    c.track("right", right)
    c.track("left", left)
    return c, phone, right, left


def phone_out():
    c, phone, right, left = view_scene("phone_out", 0.95)
    # out of the pocket on the right, a turn of the wrist on the way up, a little too far, and still
    path = [(0, (0.24, -0.62, 0.16), (-62, 38, -58)), (0.1, (0.24, -0.56, 0.16), (-60, 40, -56)), (0.3, (0.14, -0.27, 0.12), (-38, 34, -30)),
            (0.48, (0.02, 0.018, 0.035), (-9, 10, -6)), (0.6, (-0.004, 0.006, 0.0), (3, -3, 1.5)), (0.72, (0, 0, 0), (0, 0, 0)), (0.95, (0, 0, 0), (0, 0, 0))]
    for t, at, turn in path:
        key(phone, t, at, turn)
        if t <= 0.6:  # the right hand has it by its lower edge
            grip = Matrix.Translation(at) @ (Matrix.Rotation(math.radians(turn[2]), 4, "Z") @ Matrix.Rotation(math.radians(turn[1]), 4, "Y") @ Matrix.Rotation(math.radians(turn[0]), 4, "X"))
            key(right, t, tuple(grip @ Vector((0.11, -0.17, 0.012))))
    key(right, 0.72, (0.165, -0.19, 0.03))
    key(right, 0.88, HOLD_R)
    for t, at in ((0, (-0.3, -0.6, 0.2)), (0.26, (-0.3, -0.52, 0.16)), (0.5, (-0.17, -0.19, 0.0)), (0.6, HOLD_L), (0.95, HOLD_L)):
        key(left, t, at)
    for t, on in ((0, 0), (0.58, 0), (0.68, 0.3), (0.72, 0.18), (0.9, 1)):  # the screen
        key(phone, t, amount=on, ease="LINEAR")
    c.mark("on", 0.58)
    return c


def phone_in():
    c, phone, right, left = view_scene("phone_in", 0.42)
    for t, at, turn in ((0, (0, 0, 0), (0, 0, 0)), (0.08, (0, 0.012, 0), (4, -3, 0)), (0.24, (0.13, -0.24, 0.1), (-30, 28, -26)), (0.42, (0.26, -0.66, 0.16), (-62, 38, -58))):
        key(phone, t, at, turn)
    for t, at in ((0, HOLD_R), (0.08, (0.125, -0.165, 0.012)), (0.24, (0.16, -0.44, 0.12)), (0.42, (0.28, -0.86, 0.2))):
        key(right, t, at)
    for t, at in ((0, HOLD_L), (0.08, HOLD_L), (0.24, (-0.2, -0.34, 0.06)), (0.42, (-0.3, -0.66, 0.2))):
        key(left, t, at)
    for t, on in ((0, 1), (0.1, 0)):
        key(phone, t, amount=on, ease="LINEAR")
    return c


def phone_tap():
    """hand: from the point on the screen to the fingertip; its amount: how far it is on the way there from its hold."""
    c = Clip("phone_tap", 0.95, 60)
    hand = empty("hand", c.space, 0.03)
    for t, at in ((0, (0, 0, 0.02)), (0.06, (0.012, -0.014, 0.075)), (0.12, (0, 0, 0)), (0.17, (0, 0, -0.002)), (0.27, (0.012, -0.016, 0.06)), (0.55, (0.014, -0.02, 0.055)), (0.95, (0, 0, 0))):
        key(hand, t, at)
    for t, a in ((0, 0), (0.12, 1), (0.5, 1), (0.95, 0)):
        key(hand, t, amount=a)
    box("tip", (0.0225, 0.0225, 0.07), (0.55, 0.33, 0.22), hand, (0, 0, 0.035))
    box("glass", (PHONE_W * 0.94, PHONE_H * 0.97, 0.002), (0.02, 0.02, 0.03), c.space)
    c.track("hand", hand)
    c.mark("touch", 0.12)
    return c


def phone_body():
    """hand: the right hand from the feet, in pixels, its amount: how much of the arm is the animation; head: how far they look down."""
    c = Clip("phone_body", 0.95, 60)
    hand, head = empty("hand", c.space, 1), empty("head", c.space, 1)
    for t, at, a in ((0, (6, 13.5, 0), 0), (0.16, (6.6, 13.2, 1.2), 1), (0.3, (6.6, 13.6, 0.6), 1), (0.62, (2.6, 21.6, -7.6), 1), (0.78, (2.2, 20.8, -8), 1), (0.95, (2.2, 21, -8), 1)):
        key(hand, t, at, amount=a)
    for t, down, side in ((0, 0, 0), (0.18, 14, -12), (0.45, 18, -8), (0.8, 24, 0), (0.95, 23, 0)):
        key(head, t, None, (down, side, 0))
    key(hand, 0, None, (0, 0, 0))
    c.track("hand", hand)
    c.track("head", head)
    c.mark("grab", 0.24)
    return c


# ----------------------------------------------------------------

def picture(c, times, out, eye=(-4.2, 2.6, 2.6), to=(-1.2, 0.6, 0.2), size=(480, 300)):
    """Stills of a scene, to look it over."""
    s = bpy.context.window.scene = c.scene
    cam = bpy.data.objects.new("cam", bpy.data.cameras.new("cam"))
    s.collection.objects.link(cam)
    m = Matrix.Rotation(math.pi / 2, 3, "X")
    cam.location = m @ Vector(eye)
    cam.rotation_euler = (m @ (Vector(to) - Vector(eye))).to_track_quat("-Z", "Y").to_euler()
    cam.data.lens = 30
    s.camera = cam
    s.render.engine = "BLENDER_WORKBENCH"
    s.display.shading.color_type = "MATERIAL"
    s.display.shading.show_cavity = True
    s.render.resolution_x, s.render.resolution_y = size
    files = []
    for t in times:
        s.frame_set(round(t * s.render.fps))
        s.render.filepath = os.path.join(out, f"{s.name}_{int(t * 100):03d}.png")
        bpy.ops.render.render(write_still=True)
        files.append(s.render.filepath)
    return files


def build(*names):
    """Names from the list on top; none: all of them."""
    made = {f"fire_{g}": (lambda g=g: fire(g)) for g in GUNS} | {"raise": raise_, "steal_door": lambda: steal(False), "steal_smash": lambda: steal(True), "phone_out": phone_out, "phone_in": phone_in, "phone_tap": phone_tap, "phone_body": phone_body, "ride_in": lambda: ride(False), "ride_out": lambda: ride(True)}
    clips = {n: made[n]() for n in names or made}
    return clips, {n: c.export() for n, c in clips.items()}


if __name__ == "__main__":
    print(json.dumps(build()[1]))
    bpy.ops.wm.save_as_mainfile(filepath=os.path.join(ROOT, "blender/jolly_anims.blend"))
