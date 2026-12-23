"""Animates the two visits while you sleep beside a Christmas tree, and a few small things, with build_anims.py's bones and keys:

    visit_santa      he drops in, hushes you, tiptoes to the tree, fights with his sack, leaves presents, laughs and shoots up again
    visit_herobrine  the lights go out and somebody else is there, with a Christmas hat and a present of his own
    steve_dance      the jig from that visit, over and over
    cannon_fire      what a shot does to the snowball cannon, to who holds it and to the view

Space: blocks, y up; the tree stands at 0, 0, 0 and all of it happens in front of it, at z > 0. "eye" and "aim" are where the view is
from and what it looks at (their numbers: how much closer it is zoomed, how far it is rolled), "dark" is how dark the picture is.
What hangs loose (the tip of a hat, a beard, a belly) is not keyed but swings after the rest by itself, see swing().

    blender --background blender/jolly_christmas.blend --python blender/build_visits.py
"""
import importlib
import math
import os
import sys

import bpy
from mathutils import Euler, Matrix, Vector

ROOT = globals().get("ROOT") or os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(ROOT, "blender"))
import build_anims as a  # noqa: E402

RIGHT, LEFT, PX = a.RIGHT, a.LEFT, a.PX
RED, SKIN = (0.55, 0.02, 0.02), (0.8, 0.4, 0.24)
a.COLOURS["santa"] = (RED, RED, SKIN)
a.COLOURS["herobrine"] = a.COLOURS["steve"] = ((0.0, 0.42, 0.42), (0.13, 0.13, 0.42), (0.45, 0.27, 0.18))
UPRIGHT = Matrix.Rotation(-math.pi / 2, 4, "X")  # from build_mobs.py's scenes into this space


# ---------------------------------------------------------------- bodies

def wear(c, scene, bone, holder, scale=1.0):
    """Hangs the boxes of one bone of a model from build_christmas.py on something, to look at here; the game does the same."""
    src = bpy.data.scenes.get(scene)
    if not src:
        return
    pivot = next(o for o in src.objects if o.name.split(".")[1] == bone)
    turn = bpy.data.objects.new("turn", None)
    c.scene.collection.objects.link(turn)
    turn.parent, turn.matrix_local = holder, UPRIGHT @ Matrix.Scale(scale, 4)
    for o in src.objects:
        if o.parent == pivot and o.type == "MESH":
            n = o.copy()
            c.scene.collection.objects.link(n)
            n.parent = turn


def loose(c, person, name, at, holder):
    """A bone that swings: made here, moved by swing()."""
    o = a.empty(f"{person.name}_{name}", holder, 1)
    o.location = at
    c.track(f"{person.name}.{name}", o, person.root)
    return o


def santa(c):
    p = a.Person(c, "santa")
    p.IDLE = (8.6, 14.2, -1.6)
    p.belly = loose(c, p, "belly", (0, 5, -1), p.torso)
    p.beard = loose(c, p, "beard", (0, 2, -3), p.head)
    p.tip = loose(c, p, "tip", (0, 10.2, 0), p.head)
    for bone, holder in (("body", p.body), ("head", p.head), ("belly", p.belly), ("beard", p.beard), ("tip", p.tip), ("right_arm", p.arm[1]), ("left_arm", p.arm[-1]),
                         ("right_leg", p.leg[1]), ("left_leg", p.leg[-1])):
        wear(c, "JollySanta", bone, holder)
        if holder.type == "MESH" and bpy.data.scenes.get("JollySanta"):
            holder.data.materials.clear()
            holder.display_type, holder.hide_render = "WIRE", True
    return p


def herobrine(c, name="herobrine"):
    p = a.Person(c, name)
    p.tip = loose(c, p, "tip", (0, 10.6, 0), p.head)
    wear(c, "JollyJollyHat", "head", p.head)
    wear(c, "JollyJollyHat", "tip", p.tip)
    for x in (-2, 2):
        eye = a.cube("white_eye", p.head, (x - 1, 3, -4.1), (x + 1, 4, -3.9), (1, 1, 1))
        eye.active_material.node_tree.nodes["Principled BSDF"].inputs["Emission Strength"].default_value = 4
        eye.active_material.node_tree.nodes["Principled BSDF"].inputs["Emission Color"].default_value = (1, 1, 1, 1)
    return p


def thing(c, bone, scale=1 / 16):
    """One of the things on the floor: a track in blocks; its number is whether it is there."""
    o = a.empty(bone, c.space, 0.2)
    wear(c, "JollyVisitThings", bone, o, scale)
    c.track(bone, o)
    return o


def carry(ob, holder, offset, turn, t0, t1, space, step=0.04):
    """Keys ob so that it stays at an offset of something from t0 to t1. Once all else is keyed."""
    s = bpy.context.scene
    was = ob.rotation_euler.copy()
    t = t0
    while t < t1 + 1e-6:
        s.frame_set(int(t * s.render.fps), subframe=t * s.render.fps % 1)
        m = space.matrix_world.inverted() @ holder.matrix_world
        rot = (m.to_quaternion() @ Euler([math.radians(x) for x in turn]).to_quaternion()).to_euler("XYZ", was)
        was = rot
        a.key(ob, t, tuple(m @ Vector(offset)), [math.degrees(x) for x in rot], 1, "LINEAR")
        t += step


def swing(c, ob, rest, stiff, damp, most, slide=False):
    """Lets ob swing after what it hangs on: a weight on a spring, rest pixels away from it. slide: it is pushed about instead of turned."""
    s, fps = c.scene, c.scene.render.fps
    home, up = ob.location.copy(), rest[1] > 0
    p = v = None
    keys = []
    for f in range(s.frame_end + 1):
        s.frame_set(f)
        m = c.space.matrix_world.inverted() @ ob.parent.matrix_world
        want = m @ (home + Vector(rest))
        if p is None or (want - p).length > 1.2:  # it was somewhere else a moment ago
            p, v = want.copy(), Vector()
        for _ in range(4):
            v += ((want - p) * stiff - v * damp) / fps / 4
            p += v / fps / 4
        off = m.inverted() @ p - home - Vector(rest)
        if off.length > most:
            off *= most / off.length
        keys.append(off)
    long = Vector(rest).length
    for f, off in enumerate(keys):
        if slide:
            ob.location = home + off
            ob.keyframe_insert("location", frame=f)
        else:
            sign = 1 if up else -1
            ob.rotation_euler = (sign * off.z / long, 0, -sign * off.x / long)
            ob.keyframe_insert("rotation_euler", frame=f)


def view(c, keys):
    """keys: (t, eye, aim, zoom, roll)."""
    eye, aim = a.empty("eye", c.space), a.empty("aim", c.space)
    cam = bpy.data.objects.new(c.name + "_camera", bpy.data.cameras.new(c.name))
    c.scene.collection.objects.link(cam)
    cam.parent = eye
    cam.data.angle = 2 * math.atan(math.tan(math.radians(51)) / 1.25)
    cam.data.clip_start = 0.02
    to = cam.constraints.new("TRACK_TO")
    to.target, to.track_axis, to.up_axis = aim, "TRACK_NEGATIVE_Z", "UP_Y"
    c.scene.camera = cam
    for t, e, at, zoom, roll in keys:
        a.key(eye, t, e, None, zoom * 1.25)
        a.key(aim, t, at, None, roll)
    c.track("eye", eye)
    c.track("aim", aim)
    return eye, aim


def level(c, name, keys):
    o = a.empty(name, c.space)
    for t, x, *ease in keys:
        a.key(o, t, amount=x, ease=ease[0] if ease else None)
    c.track(name, o)


def tree(c):
    src = bpy.data.scenes.get("JollyChristmasTree")
    if src:
        o = a.empty("tree", c.space)
        wear(c, "JollyChristmasTree", "root", o, 1 / 16)


def throw(ob, t0, start, t1, end, high, turn, bounce):
    """From one place to another in an arc, turning on the way, with a hop and a wobble as it lands."""
    n = 12
    for i in range(n + 1):
        u = i / n
        at = Vector(start).lerp(Vector(end), u)
        at.y += 4 * high * u * (1 - u)
        a.key(ob, t0 + (t1 - t0) * u, tuple(at), [x * (1 - u) for x in turn], 1, "LINEAR")
    x, y, z = end
    a.key(ob, t1 + 0.09, (x, y + bounce, z), (-7, 0, 9), 1)
    a.key(ob, t1 + 0.19, (x, y, z), (4, 0, -5), 1)
    a.key(ob, t1 + 0.26, (x, y + bounce * 0.25, z), (-2, 0, 2), 1)
    a.key(ob, t1 + 0.34, (x, y, z), (0, 0, 0), 1)


CAMERA = -121  # which way they turn to look at you, from where they mostly stand


# ---------------------------------------------------------------- Santa

def visit_santa():
    c = a.Clip("visit_santa", 14.4, 60)
    tree(c)
    p = santa(c)
    sack, big, green, blue = (thing(c, n) for n in ("sack", "gift1", "gift2", "gift3"))
    for g in (sack, big, green, blue):
        a.key(g, 0, (0, -3, 0), (0, 0, 0), 0, "CONSTANT")
    spot, near = (-1.6, 0, 1.95), (-0.78, 0, 1.25)

    def both(t, x, y, z):
        for s in (RIGHT, LEFT):
            p.reach(s, t, (x * s, y, z))

    # down the chimney he never needed: a fall, a deep landing, a wobble
    p.go(0, (spot[0], 9, spot[2]), CAMERA, 0, "CONSTANT")
    p.go(1.24, (spot[0], 3.6, spot[2]), CAMERA + 30, 1, "QUAD")
    p.go(1.56, spot, CAMERA - 6, 1)
    both(0, 11, 30, 0)
    p.bend(0)
    p.look(0)
    p.step(0, 10, -14, 6)
    both(1.5, 12, 31, 1)  # his arms are still up there
    p.bend(1.54, forward=-6)
    p.step(1.54, 14, -12, 8)
    p.bend(1.66, forward=34, low=5.2)
    p.step(1.66, 34, -30, 14)
    both(1.7, 13.5, 15, -4)
    p.look(1.7, up=-20)
    p.bend(1.94, forward=-9, right=5, low=-0.5)
    p.step(1.94, 0, 0, 5)
    both(1.96, 11.5, 21, 3)
    p.look(1.98, up=12, tilt=-6)
    p.bend(2.16, forward=5, right=-4, low=0.4)
    p.look(2.2, up=-2, tilt=4)
    p.idle(2.2)
    p.bend(2.36)
    # a quick look over each shoulder, then he sees you: hush
    p.look(2.42, left=52, tilt=5)
    p.look(2.62, left=50, tilt=5)
    p.bend(2.6, twist=12)
    p.look(2.8, left=-50, tilt=-5)
    p.look(2.98, left=-46, tilt=-5)
    p.bend(2.96, twist=-14, low=0.3)
    p.idle(2.9)
    p.look(3.18, up=8, tilt=0)
    p.bend(3.16, forward=-8, low=-0.3)
    p.go(3.0, spot, CAMERA - 6, 1)
    p.reach(RIGHT, 3.14, (9, 18, -7))
    p.reach(RIGHT, 3.36, (3, 23.6, -8.4))
    p.reach(LEFT, 3.36, (9.6, 14.6, 0.4))
    p.bend(3.42, forward=15, right=3, low=0.8)
    p.look(3.46, up=8, tilt=-9)
    p.go(3.42, spot, CAMERA, 1)
    p.reach(RIGHT, 3.54, (2.2, 24.2, -8))
    p.reach(RIGHT, 3.94, (2.4, 24, -8.1))
    p.look(3.96, up=6, tilt=-11)
    p.bend(3.96, forward=17, right=4, low=1)

    # on tiptoe: up on one leg, wait, and down, the shoulders at his ears
    p.go(4.02, spot, CAMERA + 10, 1)
    way = [Vector(spot).lerp(Vector(near), u) for u in (0, 0.3, 0.62, 1)]
    t = 4.3
    p.go(t, spot, -58, 1)
    p.bend(4.24, forward=6, low=0)
    p.look(4.26, up=0, left=-12)
    for i, to in enumerate(way[1:]):
        leg = 1 if i % 2 == 0 else -1
        lift, down = t + 0.2, t + 0.44
        p.go(lift, tuple(Vector(way[i]).lerp(to, 0.35) + Vector((0, 0.1, 0))), -52 + 7 * leg, 1)
        p.step(lift, 62 if leg > 0 else -10, 62 if leg < 0 else -10)
        p.bend(lift, forward=-7, right=-7 * leg, low=-0.4)
        p.look(lift, up=6, left=-14 * leg, tilt=6 * leg)
        for s in (RIGHT, LEFT):
            p.reach(s, lift, (7.5 * s, 21.5, -7.5) if s == RIGHT else (-6.4, 23.6, -5.4))
        p.step(lift + 0.1, 58 if leg > 0 else -10, 58 if leg < 0 else -10)
        p.go(down, tuple(to), -46 - 4 * leg, 1)
        p.step(down, 16 if leg > 0 else -16, 16 if leg < 0 else -16)
        p.bend(down, forward=18, right=3 * leg, low=1.8)
        p.reach(RIGHT, down, (8.4, 18.4, -8))
        c.mark(f"tiptoe{i}", down)
        t = down + 0.06
    # t = 5.8. the sack comes off his back
    p.step(5.98, 4, -4, 3)
    p.bend(5.94, forward=-4, right=-10, twist=-14)
    p.look(5.96, up=0, left=20)
    floor = (-1.62, 0, 1.62)
    p.go(5.95, near, -30, 1)
    p.reach(LEFT, 5.86, (-6, 26, -3))
    p.reach(LEFT, 6.05, (-13, 22, -5))
    p.reach(LEFT, 6.2, (-13.4, 15, -6))
    p.reach(RIGHT, 6.1, (8, 18, -6))
    p.bend(6.2, forward=24, right=-12, twist=6, low=1.4)
    p.go(6.3, (-0.96, 0, 1.12), -230, 1)
    c.mark("sack", 6.22)

    # in with both arms, up to the shoulders
    c.mark("rummage", 6.5)
    p.bend(6.46, forward=52, low=2)
    p.look(6.46, up=-14)
    p.reach(LEFT, 6.4, (-4.6, 15, -11))
    p.reach(RIGHT, 6.4, (4.6, 16, -11))
    for i in range(6):
        k = 6.56 + i * 0.13
        s = 1 if i % 2 else -1
        p.bend(k, forward=60 + 4 * s, right=5 * s, twist=11 * s, low=2.6 + 0.4 * s)
        p.look(k + 0.03, up=-8 + 6 * s, tilt=12 * s)
        p.reach(RIGHT, k, (3.4, 9.6 + 2.6 * s, -12.5 - s))
        p.reach(LEFT, k, (-3.4, 9.6 - 2.6 * s, -12.5 + s))
        p.step(k, 4 + 6 * s, 4 - 6 * s, 4)
    # it is stuck: he pulls, with one boot against the sack
    p.bend(7.46, forward=34, low=2.4, ahead=-1)
    p.look(7.44, up=18)
    p.step(7.44, 54, -14, 3)
    for k, back in ((7.46, 0), (7.58, 3), (7.68, 0.5), (7.82, 4.5), (7.9, 2)):
        p.bend(k, forward=34 - back * 5, right=back, low=2.4, ahead=-1 - back * 0.5)
        both(k, 3.6, 13.5 + back * 0.7, -12 + back * 0.6)
    c.mark("pull", 7.5)
    # and out it comes, with him behind it
    out = 8.0
    c.mark("pop", out)
    p.go(7.92, (-0.96, 0, 1.12), -230, 1)
    p.go(out + 0.16, (-0.7, 0, 1.2), -214, 1)
    p.go(out + 0.44, (-0.46, 0, 1.5), CAMERA - 8, 1)
    p.bend(out + 0.1, forward=-24, right=6, low=0.6)
    p.look(out + 0.12, up=24)
    p.step(out + 0.12, -34, 30, 4)
    both(out + 0.12, 4.6, 32, -5)
    p.step(out + 0.28, 24, -26, 4)
    p.bend(out + 0.34, forward=4, right=-5, low=1.4)
    p.step(out + 0.46, 0, 0, 5)
    both(out + 0.4, 4.6, 34.5, -4.4)
    p.look(out + 0.42, up=34, tilt=8)
    p.bend(out + 0.56, forward=-7, right=2, low=-0.3)
    both(out + 0.62, 4.6, 33.8, -4.8)
    p.look(out + 0.8, up=32, tilt=-6)
    p.go(out + 0.74, (-0.46, 0, 1.5), CAMERA, 1)
    # under the tree with it, and two pats
    down = 9.2
    both(8.86, 4.7, 33, -5.2)
    p.bend(8.86, forward=-9)
    p.go(9.04, (-0.34, 0, 1.62), -24, 1)
    p.bend(down, forward=62, low=4.4, ahead=-1)
    p.step(down, 40, -28, 5)
    p.look(down, up=22)
    both(down, 4.7, 8.6, -14.6)
    c.mark("put", down)
    p.bend(9.3, forward=48, low=3.4)
    for k, y in ((9.3, 14), (9.4, 10), (9.52, 14), (9.62, 10)):
        p.reach(RIGHT, k, (0.8, y, -14))
    p.reach(LEFT, 9.36, (-8, 12, -5))
    p.look(9.5, up=16, tilt=8)
    c.mark("pat0", 9.4)
    c.mark("pat1", 9.62)

    # the others he does not even look at: over the shoulder with them
    p.step(9.86, 0, 0, 6)
    p.bend(9.84, forward=-3)
    p.go(9.7, (-0.34, 0, 1.62), -24, 1)
    p.go(9.98, (-0.55, 0, 1.72), CAMERA, 1)
    p.look(9.96, up=4, tilt=-4)
    both(9.9, 9, 14.5, -3)
    for k, s in ((10.12, RIGHT), (10.46, LEFT)):
        p.reach(s, k - 0.1, (9 * s, 11.5, 1.5))
        p.bend(k - 0.06, right=6 * s, twist=10 * s, low=1.2, forward=4)
        p.reach(s, k + 0.04, (12 * s, 21, -4))
        p.reach(s, k + 0.14, (7.4 * s, 33, 3.4))
        p.bend(k + 0.14, right=-5 * s, twist=-12 * s, low=-0.4, forward=-5)
        p.look(k + 0.12, up=6, tilt=9 * s)
        p.reach(s, k + 0.36, (9 * s, 15, -3))
    c.mark("toss0", 10.2)
    c.mark("toss1", 10.54)
    throw(green, 10.22, (-0.3, 1.7, 1.75), 10.78, (0.86, 0, 0.72), 0.75, (420, 90, -300), 0.12)
    throw(blue, 10.56, (-0.8, 1.7, 1.75), 11.16, (-0.02, 0.56, 1.02), 0.85, (-400, -120, 330), 0.1)
    c.mark("land0", 10.78)
    c.mark("land1", 11.16)
    p.bend(10.98)
    p.look(11.0, up=-2, left=-14, tilt=8)  # one ear for how they land
    p.look(11.2, up=2, left=-10, tilt=8)

    # ho, ho, ho
    laugh = 11.34
    c.mark("hoho", laugh)
    for s in (RIGHT, LEFT):
        p.reach(s, laugh, (9.6 * s, 16.6, -6))
        p.reach(s, laugh + 0.14, (5.4 * s, 16.6, -9.4))
    p.bend(laugh + 0.04, forward=8, low=0.8)
    p.look(laugh + 0.06, up=-8)
    for i in range(4):
        k = laugh + 0.16 + i * 0.27
        strong = (1, 0.92, 1.1, 0.8)[i]
        p.bend(k, forward=-15 * strong, low=-0.8, right=2 * (-1) ** i)
        p.look(k + 0.03, up=17 * strong, tilt=6 * (-1) ** i)
        p.step(k, -3, -3, 5)
        both(k, 5.6, 17.2, -9.6)
        p.bend(k + 0.13, forward=-5, low=1.3, right=1.4 * (-1) ** i)
        p.look(k + 0.16, up=-3)
        both(k + 0.13, 5.2, 15.2, -9)
    # a finger to his nose, and up
    off = 13.02
    p.bend(12.56, forward=3)
    p.look(12.58, up=4, tilt=0)
    p.reach(LEFT, 12.6, (-9, 15, -2))
    p.reach(RIGHT, 12.5, (7.6, 21, -9))
    p.reach(RIGHT, 12.66, (2.8, 25, -8.8))
    p.look(12.72, up=2, tilt=12)  # a nod to you
    p.look(12.86, up=-10, tilt=4)
    p.go(12.8, (-0.55, 0, 1.72), CAMERA, 1)
    p.bend(off - 0.05, forward=30, low=5.4)
    p.step(off - 0.05, 32, -28, 12)
    p.look(off - 0.02, up=18)
    p.go(off, (-0.55, 0, 1.72), CAMERA - 16, 1, "EXPO")
    c.mark("off", off)
    p.bend(off + 0.12, forward=-4, low=-1)
    p.step(off + 0.14, -6, 8, 2)
    both(off + 0.14, 6.5, 12, 3)
    p.go(off + 0.34, (-0.55, 5.2, 1.72), CAMERA + 340, 1, "CONSTANT")
    p.go(off + 0.36, (-0.55, 9, 1.72), CAMERA + 340, 0, "CONSTANT")

    # the present in his hands, and the sack on his back; the sack then stands, shakes and follows him
    for t0, t1 in ((out, down),):
        carry(big, p.root, (0, 0, 0), (0, 0, 0), t0, t0, c.space)
        s, t = bpy.context.scene, t0
        while t <= t1 + 1e-6:
            s.frame_set(int(t * 60), subframe=t * 60 % 1)
            inv = c.space.matrix_world.inverted()
            hands = [inv @ p.arm[k].matrix_world @ Vector((0, -a.PALM - 1, 0)) for k in (RIGHT, LEFT)]
            m = inv @ p.root.matrix_world
            mid = (hands[0] + hands[1]) / 2
            lift = min(1, max(0, (mid.y - 0.62) / 0.6))
            a.key(big, t, (mid.x, max(0, mid.y - 0.12 - 0.28 * (1 - lift)), mid.z), (0, math.degrees(m.to_euler().y), 6 * math.sin(t * 9) * lift), 1, "LINEAR")
            t += 0.04
    rest = (-0.42, 0, 1.0)
    a.key(big, down + 0.06, rest, (0, 14, 0), 1)
    for k, squash in ((9.4, -4), (9.5, 0), (9.62, 4), (9.72, 0)):
        a.key(big, k, rest, (squash, 14, 0), 1)
    a.key(big, 11.16, rest, (0, 14, 0), 1)
    a.key(big, 11.2, (rest[0], 0, rest[2]), (0, 16, -4), 1)
    a.key(big, 11.32, rest, (0, 14, 0), 1)
    carry(sack, p.torso, (-3.5, -3.5, 9.5), (14, 0, 6), 1.24, 6.0, c.space)
    a.key(sack, 6.24, floor, (0, 24, 0), 1)
    a.key(sack, 6.32, (floor[0], 0.05, floor[2]), (0, 24, -7), 1)
    a.key(sack, 6.42, floor, (0, 24, 3), 1)
    for i in range(6):
        k, s = 6.56 + i * 0.13, 1 if i % 2 else -1
        a.key(sack, k, (floor[0], 0.03 if i % 2 else 0, floor[2]), (5 * s, 24 + 3 * s, 7 * s), 1)
    for k, z, lean in ((7.46, 0, 0), (7.58, 0.05, 9), (7.68, 0, 2), (7.82, 0.08, 14), (7.92, 0.02, 4), (8.02, 0.1, 16), (8.14, 0, -12), (8.26, 0, 7), (8.38, 0, -3), (8.48, 0, 0)):
        a.key(sack, k, (floor[0] + z, 0, floor[2] + z), (-lean * 0.5, 24, -lean), 1)
    a.key(sack, off + 0.02, floor, (0, 24, 0), 1, "QUAD")
    a.key(sack, off + 0.16, (-1.0, 0.7, 1.4), (30, 90, -40), 1, "LINEAR")
    a.key(sack, off + 0.36, (-0.6, 5.4, 1.7), (60, 300, -30), 1, "CONSTANT")
    a.key(sack, off + 0.38, (0, -3, 0), (0, 0, 0), 0, "CONSTANT")

    swing(c, p.tip, (0, 6, 1), 260, 9, 6)
    swing(c, p.beard, (0, -6, -1), 330, 11, 2.2)
    swing(c, p.belly, (0, 0, -4), 420, 10, 1.7, True)

    view(c, [
        (0, (2.6, 1.42, 3.5), (0, 1.12, 0.3), 1, 0), (1.3, (2.48, 1.38, 3.4), (-0.35, 1.2, 0.7), 1, 0),
        (1.56, (2.47, 1.37, 3.4), (-0.7, 1.05, 1.1), 1, 0), (1.62, (2.47, 1.3, 3.42), (-0.7, 0.9, 1.1), 1, 1.6), (1.7, (2.46, 1.41, 3.38), (-0.72, 1.12, 1.1), 1, -1.2),
        (1.8, (2.46, 1.34, 3.4), (-0.74, 1.03, 1.1), 1, 0.5), (1.95, (2.45, 1.36, 3.39), (-0.75, 1.08, 1.1), 1, 0), (3.1, (2.36, 1.38, 3.3), (-0.85, 1.12, 1.2), 1.02, 0),
        (3.5, (1.5, 1.46, 3.1), (-1.2, 1.3, 1.7), 1.12, -1), (4.0, (1.42, 1.46, 3.06), (-1.2, 1.3, 1.7), 1.14, -1), (4.6, (1.9, 1.2, 3.3), (-0.8, 0.98, 1.2), 1, 0),
        (6.2, (1.75, 1.2, 3.15), (-0.7, 0.9, 1.0), 1.02, 0), (7.4, (1.2, 1.32, 3.1), (-1.05, 0.78, 1.15), 1.1, 1.5), (7.98, (1.12, 1.3, 3.06), (-1.05, 0.8, 1.15), 1.14, 2.4),
        (8.2, (1.62, 1.3, 3.4), (-0.6, 1.25, 1.2), 0.98, -1), (8.8, (1.6, 1.28, 3.4), (-0.45, 1.32, 1.1), 1, 0), (9.2, (1.5, 1.02, 3.2), (-0.3, 0.62, 0.9), 1.08, 0),
        (9.7, (1.45, 1.02, 3.15), (-0.3, 0.64, 0.9), 1.1, 0), (10.1, (1.8, 1.16, 3.6), (-0.15, 0.95, 0.9), 1, 0), (11.2, (1.7, 1.12, 3.5), (-0.1, 0.92, 0.9), 1.02, 0),
        (11.5, (1.25, 0.9, 3.25), (-0.45, 1.12, 1.4), 1.08, -2), (12.5, (1.1, 0.92, 3.15), (-0.45, 1.14, 1.4), 1.14, -2), (13.0, (1.15, 0.98, 3.2), (-0.45, 1.06, 1.4), 1.1, 0),
        (13.18, (1.2, 1.0, 3.25), (-0.4, 1.9, 1.4), 1, 1), (13.5, (1.15, 1.0, 3.15), (-0.2, 1.7, 1.1), 1, 0), (14.4, (0.75, 0.82, 2.7), (-0.05, 0.62, 0.8), 1.1, 0)])
    level(c, "dark", [(0, 1), (0.7, 0), (13.8, 0), (14.4, 1)])
    c.mark("bells", 0.15)
    c.mark("dust", 0.95)
    c.mark("land", 1.56)
    c.mark("hush", 3.4)
    c.mark("fade", 13.8)
    return c


# ---------------------------------------------------------------- Herobrine

def jig(p, t, beats, beat, at, turn):
    """Hops from one leg to the other with his arms up, on the beat and with a stop on every one, like somebody who has only read about it."""
    for i in range(beats):
        s = 1 if i % 2 == 0 else -1
        k = t + i * beat
        p.go(k + beat * 0.3, (at[0] + 0.07 * s, at[1] + 0.2, at[2]), turn + 9 * s, 1)
        p.go(k + beat * 0.62, (at[0] + 0.13 * s, at[1], at[2]), turn + 13 * s, 1)
        p.go(k + beat * 0.95, (at[0] + 0.13 * s, at[1], at[2]), turn + 13 * s, 1)
        p.step(k + beat * 0.3, -8 if s > 0 else 58, 58 if s > 0 else -8, 4)
        p.step(k + beat * 0.62, 4 if s > 0 else 46, 46 if s > 0 else 4, 10)
        p.step(k + beat * 0.9, 4 if s > 0 else 44, 44 if s > 0 else 4, 10)
        p.bend(k + beat * 0.3, right=-5 * s, low=-0.3)
        p.bend(k + beat * 0.66, right=9 * s, twist=-9 * s, low=1.3, forward=3)
        p.look(k + beat * 0.4, tilt=-6 * s)
        p.look(k + beat * 0.7, up=4, tilt=15 * s)
        up, low = (RIGHT, LEFT) if s > 0 else (LEFT, RIGHT)
        p.reach(up, k + beat * 0.5, (12 * up, 30, -3))
        p.reach(low, k + beat * 0.5, (9.6 * low, 15.6, -5.4))
        p.reach(up, k + beat * 0.7, (9.4 * up, 32, -3))
        p.reach(low, k + beat * 0.7, (8.6 * low, 16.6, -4.4))


def visit_herobrine():
    c = a.Clip("visit_herobrine", 15.4, 60)
    tree(c)
    p = herobrine(c)
    big = thing(c, "gift1")
    a.key(big, 0, (0, -3, 0), (0, 0, 0), 0, "CONSTANT")
    beside, front = (-0.95, 0, 1.0), (-0.62, 0, 1.5)

    # the lights fail, and he is there, with his back to you
    p.go(0, (0, 9, 0), 0, 0, "CONSTANT")
    p.go(2.1, beside, 62, 1, "CONSTANT")
    p.bend(0)
    p.look(0)
    p.step(0, 0, 0)
    p.idle(0)
    p.bend(2.1)
    p.look(3.5)
    p.look(4.1, left=-24)  # only his head, and too far
    p.look(4.16, left=-24)
    p.look(4.26, left=-58)
    p.look(4.34, left=-55, tilt=0)
    p.idle(4.4)
    # right before you
    eye = Vector((2.0, 1.42, 3.05))
    face = eye + Vector((-0.66, 0, -0.76)).normalized() * 0.98
    p.go(4.5, (face.x, eye.y - 1.6, face.z), CAMERA - 18, 1, "CONSTANT")
    p.look(4.5, up=0)
    p.bend(4.5, forward=6)
    p.look(5.2, up=0)
    p.look(5.3, up=2, tilt=4)
    p.bend(5.2, forward=6)
    p.look(5.62, up=2, tilt=4)
    p.look(5.78, up=3, tilt=24)  # like a dog that heard a word it knows
    p.look(5.9, up=3, tilt=21)
    p.look(6.2, up=3, tilt=22)
    # and back at the tree, with something in his arms
    p.go(6.35, front, CAMERA, 1, "CONSTANT")
    p.bend(6.35)
    p.look(6.35)

    def hold(t, x=0.0, y=0.0, z=0.0):
        for s in (RIGHT, LEFT):
            p.reach(s, t, (5 * s + x, 17.6 + y, -8.6 + z))

    hold(6.35)
    p.step(6.35, 0, 0, 3)
    hold(6.86)
    p.look(6.86)
    # he shakes it beside his ear
    p.bend(6.98, forward=5, low=0.6)
    hold(6.98, y=-1.6)
    hold(7.18, 7.6, 9.4, 3.4)
    p.look(7.16, up=2, left=4, tilt=-16)
    p.bend(7.18, right=5, twist=-10)
    for i in range(5):
        k = 7.28 + i * 0.11
        hold(k, 7.6 + (1.7 if i % 2 else -1.7), 9.4 + (0.9 if i % 2 else 0), 3.4)
        p.look(k + 0.02, up=2, left=4, tilt=-16 + (4 if i % 2 else -2))
    c.mark("rattle", 7.26)
    hold(7.95, 7.4, 9.2, 3.4)
    p.look(7.94, up=0, left=-10, tilt=-10)
    p.look(8.02, up=-14, tilt=0)  # it will do
    p.look(8.14, up=4)
    p.look(8.24, up=-10)
    p.look(8.36)
    p.bend(8.2)
    hold(8.24)
    # to the tree in three steps of the clock
    p.go(8.44, front, CAMERA, 1)
    p.go(8.52, front, -80, 1)
    p.go(8.64, front, -80, 1)
    p.go(8.72, (-0.56, 0, 1.56), -24, 1)
    p.go(8.86, (-0.56, 0, 1.56), -24, 1)
    p.bend(8.88)
    hold(8.88)
    p.look(8.88)
    p.bend(9.04, forward=66, low=4, ahead=-1)
    p.step(9.04, 38, -26, 4)
    p.look(9.04, up=28)
    for s in (RIGHT, LEFT):
        p.reach(s, 9.04, (4.8 * s, 8.4, -14.4))
    c.mark("put", 9.04)
    p.bend(9.34, forward=64, low=4, ahead=-1)
    p.step(9.34, 38, -26, 4)
    # up, and round
    p.bend(9.5, forward=-5, low=-0.4)
    p.step(9.5, 0, 0, 3)
    p.look(9.52, up=4)
    p.idle(9.54)
    p.go(9.52, (-0.56, 0, 1.56), -24, 1)
    p.go(9.6, (-0.62, 0, 1.66), CAMERA, 1)
    p.bend(9.62)
    p.look(9.68)
    # he has heard that people do this
    c.mark("jig", 9.8)
    jig(p, 9.8, 8, 0.33, (-0.62, 0, 1.66), CAMERA)
    stop = 9.8 + 8 * 0.33
    p.go(stop + 0.08, (-0.62, 0, 1.66), CAMERA, 1)
    p.step(stop + 0.08, 0, 0, 0)
    p.bend(stop + 0.08)
    p.look(stop + 0.08)
    p.idle(stop + 0.1)
    p.look(stop + 0.4)
    p.idle(stop + 0.42)
    # and a very small wave
    p.reach(RIGHT, stop + 0.54, (8.2, 22, -7.4))
    p.look(stop + 0.6, tilt=8)
    for i in range(4):
        p.reach(RIGHT, stop + 0.66 + i * 0.13, (8.2 + (2.6 if i % 2 == 0 else -0.4), 23.6, -7))
    c.mark("wave", stop + 0.55)
    gone = stop + 1.3  # 13.74
    p.go(gone, (0, 9, 0), 0, 0, "CONSTANT")

    # the present
    s, t = bpy.context.scene, 6.35
    while t <= 9.04 + 1e-6:
        s.frame_set(int(t * 60), subframe=t * 60 % 1)
        inv = c.space.matrix_world.inverted()
        hands = [inv @ p.arm[k].matrix_world @ Vector((0, -a.PALM - 1, 0)) for k in (RIGHT, LEFT)]
        mid, way = (hands[0] + hands[1]) / 2, hands[0] - hands[1]
        turn = math.degrees(math.atan2(-way.z, way.x))
        beside_ear = min(1, max(0, (t - 6.98) / 0.2), max(0, (8.24 - t) / 0.25))
        mid += way.normalized() * 0.3 * beside_ear  # or it would be before his face
        a.key(big, t, (mid.x, max(0, mid.y - 0.2 - 0.2 * min(1, max(0, (1.0 - mid.y) / 0.5))), mid.z), (0, turn, 0), 1, "LINEAR")
        t += 0.04
    rest = (-0.36, 0, 0.98)
    a.key(big, 9.1, rest, (0, -20, 0), 1)

    # his hat stays a moment longer than he does
    hat = a.empty("hat", c.space, 0.2)
    hat.scale = (PX, PX, PX)
    head = a.empty("hat_head", hat, 1)
    head.location = (0, 24, 0)
    tip = a.empty("hat_tip", head, 1)
    tip.location = (0, 10.6, 0)
    wear(c, "JollyJollyHat", "head", head)
    wear(c, "JollyJollyHat", "tip", tip)
    drop = -30.6 * PX  # so that its brim is at 0
    a.key(hat, 0, (0, -5, 0), (0, 0, 0), 0, "CONSTANT")
    a.key(hat, gone, (-0.62, 0, 1.66), (0, CAMERA, 0), 1, "CONSTANT")
    a.key(hat, gone + 0.42, (-0.62, 0, 1.66), (0, CAMERA, 0), 1, "QUAD")  # it has not noticed yet
    top = 0.58 + drop
    a.key(hat, gone + 0.72, (rest[0], top, rest[2]), (0, CAMERA + 40, 0), 1)
    a.key(hat, gone + 0.82, (rest[0], top + 0.13, rest[2]), (3, CAMERA + 44, -5), 1)
    a.key(hat, gone + 0.92, (rest[0], top, rest[2]), (0, CAMERA + 46, 3), 1)
    a.key(hat, gone + 1.0, (rest[0], top, rest[2]), (0, CAMERA + 46, 0), 1)
    for n, o in (("root", hat), ("head", head), ("tip", tip)):
        c.track("hat." + n, o, None if n == "root" else hat)

    swing(c, p.tip, (0, 6, 1), 210, 6, 7)
    swing(c, tip, (0, 6, 1), 210, 6, 7)

    # the same picture as when it is Santa, until it is not
    view(c, [
        (0, (2.6, 1.42, 3.5), (0, 1.12, 0.3), 1, 0), (1.9, (2.46, 1.38, 3.38), (-0.3, 1.12, 0.6), 1, 0), (2.2, (2.4, 1.42, 3.3), (-0.5, 1.15, 0.8), 1, 0), (4.4, tuple(eye + Vector((0.1, 0, 0.1))), (-0.7, 1.3, 0.9), 1.16, 0),
        (4.49, tuple(eye + Vector((0.1, 0, 0.1))), (-0.7, 1.3, 0.9), 1.16, 0), (4.5, tuple(eye), (face.x, eye.y + 0.02, face.z), 1.1, 3),
        (4.56, tuple(eye + Vector((0.09, 0.02, 0.1))), (face.x, eye.y + 0.05, face.z), 1, -3), (4.7, tuple(eye + Vector((0.05, 0, 0.06))), (face.x, eye.y + 0.02, face.z), 1.02, 1), (6.3, tuple(eye), (face.x, eye.y + 0.03, face.z), 1.1, 2.5),
        (6.34, tuple(eye), (face.x, eye.y + 0.03, face.z), 1.1, 2.5), (6.35, (1.55, 1.3, 3.3), (-0.5, 1.12, 1.1), 1, 0), (8.4, (1.45, 1.26, 3.2), (-0.5, 1.12, 1.1), 1.06, 0),
        (9.1, (1.4, 1.05, 3.1), (-0.4, 0.75, 1.0), 1.06, 0), (9.6, (1.5, 1.15, 3.4), (-0.45, 1.1, 1.1), 0.9, 0), (12.4, (1.35, 1.1, 3.35), (-0.45, 1.12, 1.2), 0.94, 0), (12.9, (1.1, 1.16, 3.1), (-0.5, 1.3, 1.3), 1, 0),
        (13.7, (1.04, 1.16, 3.06), (-0.5, 1.32, 1.3), 1.03, 0), (14.2, (1.04, 1.16, 3.06), (-0.5, 1.3, 1.3), 1.03, 0), (14.5, (0.9, 0.92, 2.7), (-0.36, 0.6, 0.98), 1.12, 0), (15.4, (0.72, 0.86, 2.4), (-0.34, 0.55, 0.96), 1.2, 0)])
    flick = "CONSTANT"
    level(c, "dark", [
        (0, 1), (0.7, 0), (1.1, 0, flick), (1.14, 0.7, flick), (1.2, 0.1, flick), (1.42, 0.55, flick), (1.47, 0, flick), (1.7, 0.85, flick), (1.76, 0.3, flick), (1.82, 0.95, flick), (1.88, 1, flick),
        (2.5, 0.35, flick), (2.55, 0.9, flick), (2.62, 0.3, flick), (4.3, 0.3, flick), (4.4, 1, flick), (4.52, 0.12, flick), (6.22, 0.8, flick), (6.26, 0.2, flick), (6.31, 1, flick), (6.46, 0.1, flick), (6.5, 0.5, flick), (6.55, 0, flick),
        (gone - 0.06, 0.7, flick), (gone - 0.02, 1, flick), (gone + 0.1, 0.05, flick), (gone + 0.14, 0.5, flick), (gone + 0.18, 0), (14.9, 0), (15.4, 1)])
    for name, t in (("bells", 0.15), ("flicker", 1.1), ("out", 1.86), ("there", 2.5), ("face", 4.5), ("flop", 5.74), ("back", 6.31), ("gone", gone), ("plop", gone + 0.72), ("fade", 14.9)):
        c.mark(name, t)
    return c


def dance():
    c = a.Clip("steve_dance", 8 * 0.36, 60)
    p = a.Person(c, "steve")
    jig(p, 0, 8, 0.36, (0, 0, 0), 0)
    return c


def cannon():
    c = a.Clip("cannon_fire", 1.1, 60)
    g, body, look = (a.empty(n, c.space) for n in ("gun", "body", "view"))
    for t, back, up, muzzle, right, roll in ((0, 0, 0, 0, 0, 0), (0.04, 0.2, 0.01, 7, 0, 0), (0.11, 0.27, 0.07, 27, 2.4, -7), (0.26, 0.1, 0.04, 13, 1, -3), (0.42, -0.03, -0.03, -6, -0.6, 3),
                                             (0.6, 0.012, 0.008, 2.4, 0, -1), (0.8, -0.004, 0, -0.6, 0, 0), (1.1, 0, 0, 0, 0, 0)):
        a.key(g, t, (0, up, back), (muzzle, -right, roll))
    for t, z, lean in ((0, 0, 0), (0.05, 1.6, 6), (0.13, 2.2, 11), (0.34, 0.6, 3), (0.5, -0.4, -2), (0.75, 0, 0)):
        a.key(body, t, (0, 0, z), (lean, 0, 0))
    for t, up, side, roll in ((0, 0, 0, 0), (0.04, 1.6, 0.4, 0.8), (0.1, 2.4, 0.6, -0.8), (0.28, 0.9, 0.2, 0.3), (0.5, -0.3, 0, 0), (0.75, 0, 0, 0)):
        a.key(look, t, None, (up, side, roll))
    for n, o in (("gun", g), ("body", body), ("view", look)):
        c.track(n, o)
    return c


def main():
    return {c.name: c.export() for c in (visit_santa(), visit_herobrine(), dance(), cannon())}


if __name__ == "__main__":
    main()
    bpy.ops.wm.save_as_mainfile(filepath=os.path.join(ROOT, "blender/jolly_christmas.blend"))
