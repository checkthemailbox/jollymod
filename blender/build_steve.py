"""Animates the Steve of the Alpha world, who brings you home, and exports it like build_anims.py does (which has the bones and the keys):

    steve_idle   he stands, breathes and stares; once in a while his head tilts
    steve_wave   hello
    steve_open   his hand draws a line up into the air beside him and pulls it open; portal_high and portal_wide say how far
    steve_show   he holds his arm out to the open portal, over and over
    steve_bye    goodbye, with the other hand
    steve_fight  he is about to close the portal when Herobrine comes, and closes it after all; stiff and on game ticks, like the game itself

He walks like everybody in the game does.

Run it inside Blender, or: flatpak run org.blender.Blender --background --python "$PWD/blender/build_steve.py"
"""
import json
import math
import os
import sys

import bpy

ROOT = globals().get("ROOT") or os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(ROOT, "blender"))
import build_anims as a  # noqa: E402

RIGHT, LEFT = a.RIGHT, a.LEFT
a.COLOURS["steve"] = ((0.0, 0.42, 0.42), (0.13, 0.13, 0.42), (0.45, 0.27, 0.18))
AT = (1.75, 0, -0.35)  # the middle of the portal's foot, from his feet, in blocks; as in Glimpse.java
WIDE, HIGH = 2.0, 3.0


def start(name, seconds, fps=60):
    c = a.Clip(name, seconds, fps)
    return c, a.Person(c, "steve")


def stand(p, t):
    p.go(t, (0, 0, 0), 0)
    p.bend(t)
    p.look(t)
    p.step(t, 0, 0)
    p.idle(t)


def hang(p, t, sway=0.0, front=0.0, sides=(RIGHT, LEFT)):
    """Arms that hang and swing a little: sway to his right, front ahead."""
    for side in sides:
        p.reach(side, t, (6.6 * side + sway, 13.2 + abs(sway) * 0.15 + abs(front) * 0.1, -0.5 - front))


def idle():
    c, p = start("steve_idle", 6)
    stand(p, 0)
    # he breathes, and shifts his weight from one leg to the other
    for t, low, right in ((0.9, 0.25, 0.8), (1.9, 0.05, 1.6), (3.0, 0.3, 0.2), (4.1, 0.05, -1.4), (5.1, 0.25, -0.8), (6, 0, 0)):
        p.bend(t, low=low, right=right, twist=right * 1.5, forward=low * 4)
        p.step(t, right * 1.2, -right * 1.2)
        hang(p, t + 0.12 if t < 6 else t, sway=-right * 0.35, front=low * 1.5)
    for t, tilt, left in ((1.2, 1, 2), (2.6, -1, -3), (3.0, 9, -2), (4.4, 10, 1), (4.8, 0, 2), (6, 0, 0)):
        p.look(t, tilt=tilt, left=left)
    return c


def greet(p, side, t, swings, beat, wide):
    """Waves with one hand from t on, with all of him; gives back when he is done."""
    s = side
    stand(p, 0)
    # down a little and away from it first
    p.bend(t + 0.14, forward=4, right=3 * s, twist=5 * s, low=0.7)
    p.look(t + 0.18, up=-4, left=-2 * s)
    p.reach(s, t + 0.14, (5.6 * s, 13.4, 2.2))
    p.step(t + 0.14, 3 * s, -3 * s)
    # up, the hand last
    p.bend(t + 0.44, forward=-4, right=-6 * s, twist=-7 * s, low=0)
    p.reach(s, t + 0.34, (13.6 * s, 20.5, -5.4))
    p.reach(s, t + 0.58, (8.4 * s, 32.4, -2.2))
    p.look(t + 0.5, up=8, tilt=-8 * s)
    p.step(t + 0.5, -4 * s, 5 * s)
    t += 0.58
    for i in range(swings):
        t += beat * (1 + 0.06 * i)  # it gets slower
        out, last = i % 2 == 0, 1 - 0.09 * i
        p.reach(s, t, ((8.6 + wide * last) * s, 32.2 - wide * last * 0.55, -2.8) if out else (8.2 * s, 32.4, -2.0))
        p.bend(t + 0.05, forward=-3, right=(-8 if out else -3) * s, twist=(-9 if out else -4) * s, low=0.35 if out else 0)
        p.look(t + 0.08, up=6, tilt=(-11 if out else -4) * s, left=(2 if out else -1) * s)
        hang(p, t + 0.1, sway=(-1.3 if out else -0.2) * s, front=0.6 if out else -0.3, sides=(-s,))
    # and it falls, swings past and comes to rest
    p.reach(s, t + 0.24, (13.2 * s, 21.5, -4.6))
    p.bend(t + 0.3, forward=3, right=2 * s, twist=4 * s, low=0.6)
    p.look(t + 0.34, up=-7)  # with a nod
    p.step(t + 0.4, 1 * s, -1 * s)
    p.reach(s, t + 0.44, (6.0 * s, 13.3, 2.0))
    p.look(t + 0.58, up=2)
    p.reach(s, t + 0.66, (6.9 * s, 13.2, -1.6))
    p.bend(t + 0.62, right=-0.6 * s, twist=-1 * s)
    stand(p, t + 0.95)
    return t + 0.95


def wave():
    c, p = start("steve_wave", 3.4)
    greet(p, RIGHT, 0, 7, 0.21, 6.5)
    stand(p, 3.4)
    c.mark("hello", 0.8)
    return c


def bye():
    c, p = start("steve_bye", 3.6)
    greet(p, LEFT, 0, 7, 0.24, 7.5)
    stand(p, 3.6)
    return c


def show_pose(p, t, sway=0.0):
    p.go(t, (0, 0, 0), 0)
    p.bend(t, right=3 + sway * 0.6, twist=-10 - sway, low=0.15 * abs(sway), forward=1)
    p.look(t, left=8 + sway, tilt=3 - sway * 0.6)
    p.step(t, 4, -3)
    p.reach(RIGHT, t, (14.6, 20.2 + sway * 0.45, -3.4 - sway * 0.2))
    p.reach(LEFT, t, (-6.7 + sway * 0.25, 13.2, -0.6 + sway * 0.3))


def open_():
    c, p = start("steve_open", 3)
    high, wide = a.empty("portal_high", c.space), a.empty("portal_wide", c.space)
    high.location = wide.location = AT
    stand(p, 0)
    # a look at the place, then down to the ground on his right, with a knee bent and the other arm out behind
    p.look(0.24, left=-36, up=-6)
    p.bend(0.16, right=-3, twist=5, forward=-2)
    p.reach(RIGHT, 0.2, (5.6, 13.6, 2.4))
    p.bend(0.62, forward=27, right=13, twist=-26, low=2.7, ahead=0.4)
    p.step(0.55, 20, -15)
    p.reach(RIGHT, 0.4, (12.6, 13.5, -3.8))
    p.reach(RIGHT, 0.66, (15.5, 8.2, -5.2))
    p.reach(LEFT, 0.6, (-11.5, 16.8, 3.4))
    p.look(0.66, left=-28, up=-14)
    p.bend(0.85, forward=29, right=14, twist=-26, low=3.0, ahead=0.4)
    p.reach(RIGHT, 0.85, (15.8, 7.4, -5.4))
    # up, slowly and then fast, with the light behind his hand; he gets onto his toes
    p.bend(1.25, forward=12, right=8, twist=-20, low=1.2)
    p.reach(RIGHT, 1.25, (15.6, 17.5, -6.2))
    p.look(1.25, left=-32, up=4)
    p.bend(1.6, forward=-6, right=-1, twist=-15, low=-0.5)
    p.step(1.6, -4, 6)
    p.reach(RIGHT, 1.6, (13.2, 32.2, -4.6))
    p.reach(LEFT, 1.55, (-8.6, 13.8, -3.6))
    p.look(1.66, left=-26, up=28)
    p.bend(1.78, forward=-7, right=-3, twist=-12, low=-0.4)
    p.reach(RIGHT, 1.78, (12.6, 32.8, -4.2))
    # and pulled open, with a jerk that goes through all of him
    p.bend(2.0, forward=8, right=13, twist=-31, low=1.5)
    p.step(2.0, 13, -11)
    p.reach(RIGHT, 1.98, (18.0, 21.5, -4.4))
    p.reach(LEFT, 2.04, (-12.4, 17.6, 2.6))
    p.look(2.06, left=-22, up=-2, tilt=6)
    p.bend(2.28, forward=-2, right=0, twist=-6, low=0)
    p.reach(RIGHT, 2.26, (13.8, 19.4, -3.0))
    p.reach(LEFT, 2.36, (-6.0, 13.4, -2.4))
    p.step(2.4, 5, -4)
    p.look(2.42, left=-12, up=3)
    p.bend(2.58, right=4.4, twist=-12, forward=2, low=0.2)
    p.reach(LEFT, 2.66, (-7.2, 13.2, 0.4))
    p.reach(RIGHT, 2.58, (14.9, 20.6, -3.7))
    for t, x in ((0, 0), (0.85, 0), (1.25, 0.3), (1.6, 1), (3, 1)):
        a.key(high, t, amount=x)
    for t, x in ((0, 0), (0.85, 0), (0.95, 0.03), (1.78, 0.03), (2.0, 1.06), (2.24, 0.96), (2.5, 1), (3, 1)):
        a.key(wide, t, amount=x)
    show_pose(p, 3)
    c.track("portal_high", high)
    c.track("portal_wide", wide)
    c.mark("cut", 0.85)
    c.mark("pull", 1.78)
    c.mark("open", 2.3)
    pane = a.cube("steve_portal", c.space, (AT[0] - WIDE / 2, 0, AT[2] - 0.02), (AT[0] + WIDE / 2, HIGH, AT[2] + 0.02), (0.3, 0.6, 1.0))  # to see it in Blender
    pane.animation_data_clear()
    for i, (track, axis) in enumerate(((wide, 0), (high, 1))):
        d = pane.driver_add("scale", axis).driver
        v = d.variables.new()
        v.targets[0].id, v.targets[0].data_path = track, '["amount"]'
        d.expression = "var"
    d = pane.driver_add("location", 0).driver
    v = d.variables.new()
    v.targets[0].id, v.targets[0].data_path = wide, '["amount"]'
    d.expression = f"{AT[0]} * (1 - var)"
    return c


def show():
    c, p = start("steve_show", 4)
    for t, sway in ((0, 0), (1.1, 3), (2.3, -1.5), (3.2, 1.5), (4, 0)):
        show_pose(p, t, sway)
    return c


# ---------------------------------------------------------------- the fight, moved the way the game moves people

a.COLOURS["herobrine"] = ((0.0, 0.42, 0.42), (0.13, 0.13, 0.42), (0.45, 0.27, 0.18))
HALF = {RIGHT: "right", LEFT: "left"}


class Doll:
    """Six stiff boxes that turn at their joints and nothing else. Every key goes straight to the next one, and all fall on game ticks."""

    def __init__(self, c, name):
        shirt, legs, skin = a.COLOURS[name]
        self.root = a.empty(name, c.space, 4)
        self.root.scale = (a.PX,) * 3
        self.head = a.cube(name + "_head", self.root, (-4, 0, -4), (4, 8, 4), skin)
        self.body = a.cube(name + "_body", self.root, (-4, -12, -2), (4, 0, 2), shirt)
        self.head.location = self.body.location = (0, 24, 0)
        self.arm, self.leg = {}, {}
        for s in (RIGHT, LEFT):
            self.arm[s] = a.cube(f"{name}_{HALF[s]}_arm", self.root, (min(-s, 3 * s), -10, -2), (max(-s, 3 * s), 2, 2), shirt)
            self.arm[s].location = (5 * s, 22, 0)
            self.leg[s] = a.cube(f"{name}_{HALF[s]}_leg", self.root, (-2, -12, -2), (2, 0, 2), legs)
            self.leg[s].location = (1.9 * s, 12, 0)
        c.track(name + ".root", self.root)
        for part, ob in (("head", self.head), ("body", self.body), ("right_arm", self.arm[1]), ("left_arm", self.arm[-1]), ("right_leg", self.leg[1]), ("left_leg", self.leg[-1])):
            c.track(f"{name}.{part}", ob, self.root)

    def go(self, t, x, y, z, turn=0, pitch=0, roll=0, there=1, ease="LINEAR"):
        """turn: 0 looks at the hole, 90 to the left. there: 0 when nobody is to be seen."""
        a.key(self.root, t, (x, y, z), (pitch, turn, roll), there, ease)

    def look(self, t, up=0, left=0, tilt=0, ease="LINEAR"):
        a.key(self.head, t, None, (up, left, tilt), ease=ease)

    def raise_(self, side, t, forward=0, out=0, ease="LINEAR"):
        """How far an arm is up, in degrees: forward, and to its side."""
        f = math.radians(forward)
        a.key(self.arm[side], t, None, (forward, -out * side * math.sin(f), out * side * math.cos(f)), ease=ease)

    def step(self, t, right=0, left=0):
        a.key(self.leg[1], t, None, (right, 0, 0), ease="LINEAR")
        a.key(self.leg[-1], t, None, (left, 0, 0), ease="LINEAR")

    def still(self, t, arms=True):
        self.step(t)
        for s in (RIGHT, LEFT) if arms else ():
            self.raise_(s, t)

    def walk(self, t0, t1, swing, beat, arms=(RIGHT, LEFT)):
        """The game's own walk: arms and legs on a sine. beat: seconds for two steps."""
        self.step(t0)
        for i in range(1, round((t1 - t0) * 20)):
            w = math.sin(i / 20 / beat * 2 * math.pi) * swing
            self.step(t0 + i / 20, w, -w)
            for s in arms:
                self.raise_(s, t0 + i / 20, -w * s * 0.8)
        self.still(t1, False)
        for s in arms:
            self.raise_(s, t1)

    def fly(self, t0, t1, a0, a1, high, spin=0, turn=0):
        """Thrown from one place to another, in the curve that things fall in."""
        n = round((t1 - t0) * 20)
        for i in range(n + 1):
            f = i / n
            x, y, z = (p + (q - p) * f for p, q in zip(a0, a1))
            self.go(t0 + i / 20, x, y + 4 * high * f * (1 - f), z, turn, spin * f)


def fight():
    """Steve begins to push the hole shut. Herobrine is behind him, throws him away and walks up to the hole; a sword stops him.
    The hole's foot is the middle, the player is at -z."""
    c = a.Clip("steve_fight", 12.4, 20)
    steve, hero = Doll(c, "steve"), Doll(c, "herobrine")
    sword = a.empty("sword", c.space, 0.4)
    high, wide = a.empty("portal_high", c.space), a.empty("portal_wide", c.space)

    # Steve puts both hands to the hole, and it gets narrower
    steve.go(0, 0, 0, 1.7)
    steve.go(1.75, 0, 0, 1.7)
    steve.still(0)
    steve.look(0)
    for s in (RIGHT, LEFT):
        steve.raise_(s, 0.2)
        steve.raise_(s, 0.4, 90, 50)
        steve.raise_(s, 0.7, 90, 50)
        steve.raise_(s, 1.2, 90, 22)
        steve.raise_(s, 1.5, 90, 22)
        steve.raise_(s, 1.6, 20, 8)
        steve.raise_(s, 1.75, 0, 0)
    steve.step(0.7)
    steve.step(0.8, -18, 18)
    steve.step(1.5, -18, 18)
    # somebody is there, over his shoulder; he looks round
    hero.go(0, 1.0, 0, 2.9, 14, there=0, ease="CONSTANT")
    hero.go(1.1, 1.0, 0, 2.9, 14, there=1)
    hero.still(0)
    hero.look(0, -8)
    steve.look(1.3)
    steve.look(1.4, 0, -55)
    steve.look(1.75, 0, -55)
    # and turns: a fist, and he is lifted by the throat
    steve.go(1.85, 0, 0, 1.7, -140)
    steve.look(1.85)
    hero.go(1.75, 1.0, 0, 2.9, 14)
    hero.go(1.85, 0.62, 0, 2.45, 40)
    hero.step(1.75)
    hero.step(1.85, 35, -35)
    hero.step(2.0)
    hero.raise_(RIGHT, 1.7, -40)
    hero.raise_(RIGHT, 1.85, 100)
    hero.raise_(RIGHT, 1.95, 90)
    hero.go(2.1, 0.62, 0, 2.45, 40)
    hero.raise_(RIGHT, 2.1, 90)
    hero.raise_(RIGHT, 2.25, 135)
    hero.look(2.1, 0)
    hero.look(2.25, 25)
    steve.go(2.1, 0, 0, 1.7, -140)
    steve.go(2.25, 0.12, 0.75, 1.75, -140, -8)
    steve.step(2.1)
    for i in range(12):  # his legs kick
        k = 40 if i % 2 else -40
        steve.step(2.25 + i * 0.1, k, -k)
        steve.raise_(RIGHT, 2.25 + i * 0.1, 120 + k / 4)
        steve.raise_(LEFT, 2.25 + i * 0.1, 120 - k / 4)
    steve.go(3.35, 0.12, 0.75, 1.75, -140, -8)
    hero.go(3.2, 0.62, 0, 2.45, 40)
    # he swings him round once and lets go
    hero.raise_(RIGHT, 3.2, 135)
    hero.raise_(RIGHT, 3.35, 115)
    for i in range(1, 7):
        turn = 40 + i * 60
        r = math.radians(turn)
        hero.go(3.35 + i * 0.05, 0.62, 0, 2.45, turn)
        steve.go(3.35 + i * 0.05, 0.62 - 0.95 * math.sin(r), 0.9, 2.45 - 0.95 * math.cos(r), turn - 180, 35)
    hero.raise_(RIGHT, 3.65, 95)
    hero.raise_(RIGHT, 3.75, 60)
    hero.go(3.8, 0.62, 0, 2.45, 440)
    steve.fly(3.65, 4.4, (0.0, 0.9, 2.0), (-6.2, 0.15, 8.5), 1.9, 440, 200)
    for s in (RIGHT, LEFT):
        steve.raise_(s, 3.45, 170, 30)
        steve.raise_(s, 4.4, 170, 50)
    steve.step(3.45, 30, -10)
    steve.step(4.4, 10, -10)
    steve.go(4.5, -6.6, 0.5, 9.0, 200, 450)
    steve.go(4.6, -7.0, 0.13, 9.4, 200, 450)
    steve.go(5.4, -7.0, 0.13, 9.4, 200, 450, ease="CONSTANT")
    # now it is the player's turn: he looks at them, and comes
    hero.raise_(RIGHT, 4.3, 60)
    hero.raise_(RIGHT, 4.4)
    hero.go(4.4, 0.62, 0, 2.45, 440)
    hero.look(4.4, 25)
    hero.look(4.45, 0, 0)
    hero.look(4.6, 0, 0)
    hero.look(4.65, 0, -78)  # only the head at first
    hero.look(5.15, 0, -78)
    hero.look(5.25)
    hero.go(5.15, 0.62, 0, 2.45, 440)
    hero.go(5.25, 0.62, 0, 2.45, 374)
    hero.go(5.45, 0.62, 0, 2.45, 374)
    hero.walk(5.45, 7.05, 28, 0.8)
    hero.go(7.05, 0, 0, 0.5, 374)
    hero.go(7.15, 0, 0, 0.5, 360)
    hero.look(7.15, 0)
    hero.look(7.3, 0, 0, 12)  # his head tips to one side
    hero.look(7.7, 0, 0, 12)
    hero.look(7.75)
    # a hand comes through, a foot
    hero.raise_(RIGHT, 7.3)
    hero.raise_(RIGHT, 7.5, 88)
    hero.go(7.75, 0, 0, 0.5, 360)
    hero.step(7.75)
    hero.step(7.9, 32, -20)
    hero.step(8.15)
    hero.go(8.15, 0, 0, -0.12, 360)
    hero.raise_(LEFT, 7.75)
    hero.raise_(LEFT, 7.95, 88)
    # Steve is back, at a run, with a sword; a jump, and it flies
    steve.go(5.45, -5.6, 0, 10, -65)
    steve.still(5.45)
    steve.look(5.45)
    steve.go(7.0, -5.6, 0, 10, -65)
    steve.walk(7.0, 7.85, 60, 0.4, (LEFT,))
    steve.raise_(RIGHT, 7.0, 25)
    steve.raise_(RIGHT, 7.85, 25)
    steve.go(7.85, -1.6, 0, 6.4, -40)
    steve.fly(7.85, 8.45, (-1.6, 0, 6.4), (-1.25, 0, 4.9), 1.25, 0, -15)
    steve.step(7.95, 45, -45)
    steve.step(8.4, 45, -45)
    steve.still(8.5, False)
    steve.raise_(RIGHT, 8.05, 190)
    steve.raise_(RIGHT, 8.15, 190)
    steve.raise_(RIGHT, 8.25, 45)
    steve.raise_(RIGHT, 8.5, 45)
    steve.raise_(RIGHT, 8.6)
    steve.go(9.7, -1.25, 0, 4.9, -15)
    # the sword turns over and over, and stays in his back
    a.key(sword, 0, (0, 0, 0), (0, 0, 0), 0, "CONSTANT")
    a.key(sword, 7.0, (0, 0, 0), (0, 0, 0), 1, "CONSTANT")  # 1: in his hand
    p, q = (-1.1, 2.6, 5.2), (0, 1.25, 0.2)
    for i in range(6):
        f = i / 5
        a.key(sword, 8.2 + i * 0.05, tuple(u + (v - u) * f for u, v in zip(p, q)), (-90 - 360 * (1 - f), 0, 0), 2, "LINEAR")
    for t, z in ((8.5, 0.1), (8.55, 0.02), (9.2, 0.02)):
        a.key(sword, t, (0, 1.25, z), (-90, 0, 0), 2, "LINEAR")
    hero.go(8.45, 0, 0, -0.12, 360)
    hero.go(8.5, 0, 0, -0.3, 360, 12)
    hero.go(8.6, 0, 0, -0.3, 360, -4)
    hero.look(8.45)
    hero.look(8.5, 40)
    hero.look(8.8, 40)
    for s in (RIGHT, LEFT):
        hero.raise_(s, 8.45, 88)
        hero.raise_(s, 8.5, 40, 60)
        hero.raise_(s, 8.75, 0, 20)
    # he looks down at it, shakes, and is gone
    hero.look(8.85, -45)
    for i in range(6):
        hero.go(8.9 + i * 0.05, 0.04 if i % 2 else -0.04, 0, -0.3, 360)
    hero.go(9.2, 0, 0, -0.3, 360, there=0, ease="CONSTANT")
    for t, y, lie in ((9.25, 1.2, -90), (9.4, 0.9, -60), (9.5, 0.45, -20), (9.55, 0.04, 0), (10.5, 0.04, 0)):
        a.key(sword, t, (0, y, 0.35), (lie - 90, 0, 0), 2, "LINEAR")
    # Steve comes for it, looks at the player, nods, and shuts the hole for good
    steve.look(9.55)
    steve.look(9.7, -12)
    steve.walk(9.7, 10.5, 45, 0.5)
    steve.go(10.5, 0, 0, 1.5, -15)
    steve.go(10.6, 0, 0, 1.5)
    a.key(sword, 10.55, (0, 0, 0), (0, 0, 0), 1, "CONSTANT")
    a.key(sword, 11.0, (0, 0, 0), (0, 0, 0), 0, "CONSTANT")
    steve.look(10.5, -12)
    steve.look(10.6)
    steve.look(10.75)
    steve.look(10.8, -25)
    steve.look(10.9)
    for s in (RIGHT, LEFT):
        steve.raise_(s, 11.05)
        steve.raise_(s, 11.2, 90, 55)
        steve.raise_(s, 11.4, 90, 55)
        steve.raise_(s, 11.55, 90, -8)
        steve.raise_(s, 11.9, 90, -8)
        steve.raise_(s, 12.0)
    for t, x in ((0, 1), (0.7, 1), (1.2, 0.5), (1.45, 0.45), (1.55, 1.08), (1.65, 0.97), (1.75, 1), (11.4, 1), (11.55, 0.04), (12.4, 0)):
        a.key(wide, t, amount=x, ease="LINEAR")
    for t, x in ((0, 1), (11.6, 1), (11.75, 0), (12.4, 0)):
        a.key(high, t, amount=x, ease="LINEAR")
    for name, ob in (("sword", sword), ("portal_high", high), ("portal_wide", wide)):
        c.track(name, ob)
    for name, t in (("shut", 0.7), ("appear", 1.1), ("spring", 1.5), ("punch", 1.85), ("lift", 2.25), ("throw", 3.65), ("land", 4.4), ("stare", 4.65), ("run", 7.0), ("sword", 8.2), ("hit", 8.45), ("poof", 9.2),
                    ("fall", 9.55), ("take", 10.5), ("close", 11.4), ("gone", 11.75)):
        c.mark(name, t)
    return c


def build():
    clips = [f() for f in (idle, wave, open_, show, bye, fight)]
    return clips, {c.name: c.export() for c in clips}


if __name__ == "__main__":
    print(json.dumps(build()[1]))
    bpy.ops.wm.save_as_mainfile(filepath=os.path.join(ROOT, "blender/jolly_steve.blend"))
