"""Builds the 2.1 things in Blender and exports them: the snowball cannon and its snowball, the sled, the grappling hook, the
Christmas tree, Santa with his sack and presents, the hats and glasses, the Jolly Eats bag, the heist's drill and loot, and the signs.

    blender --background --python blender/build_christmas.py

Same boxes and space as build_mobs.py (1 unit = 1 pixel, y up, the front at -z). Blocks and items have a palette of
their own (textures/block/jolly_palette2.png). The two night visits are in build_visits.py, on Santa's bones.
"""
import importlib.util
import math
import os
import sys

import bpy

ROOT = globals().get("ROOT") or os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(ROOT, "blender"))
import build_mobs as mobs  # noqa: E402
from build_mobs import BULBS, Build, ball, block_model, faces, wave  # noqa: E402

spec = importlib.util.spec_from_file_location("roadside_kit", os.path.join(ROOT, "blender/build_roadside.py"))  # by another name it builds nothing
roadside = importlib.util.module_from_spec(spec)
spec.loader.exec_module(roadside)
roadside.FONT.update({"N": ["##.", "#.#", "#.#", "#.#", "#.#"], "U": ["#.#", "#.#", "#.#", "#.#", "###"], "I": ["###", ".#.", ".#.", ".#.", "###"], "B": ["##.", "#.#", "##.", "#.#", "##."],
                      "K": ["#.#", "#.#", "##.", "#.#", "#.#"], "D": ["##.", "#.#", "#.#", "#.#", "##."], "H": ["#.#", "#.#", "###", "#.#", "#.#"]})

RED, DARK_RED, WHITE, SNOW, SHADE = "#c62828", "#8e1b1b", "#f4f4f0", "#f6fbff", "#cfe3f2"
GOLD, BRASS, BLACK, STEEL, IRON = "#f2c230", "#b98a2a", "#1d1d22", "#9a9aa6", "#5d5f6a"
WOOD, DARK_WOOD, ROPE, SKIN = "#8a5a34", "#5a3b22", "#c9a56a", "#e8a987"


def tube(b, bone, y, z0, z1, r, color):
    """A round barrel lying along z."""
    z, long = (z0 + z1) / 2, z1 - z0
    b.box(bone, (0, y, z), (r * 1.1, r * 2, long), color)
    b.box(bone, (0, y, z), (r * 2, r * 1.1, long - 0.02), color)
    b.box(bone, (0, y, z), (r * 1.6, r * 1.6, long - 0.04), color)


# ---------------------------------------------------------------- the snowball cannon

def snowball_cannon(b):
    y = 8
    # a candy cane barrel with a brass mouth
    for i in range(6):
        tube(b, "root", y, -11 + i * 2.6, -8.4 + i * 2.6, 4, RED if i % 2 else WHITE)
    tube(b, "root", y, -13.4, -11, 5.2, BRASS)
    tube(b, "root", y, -13.8, -13.2, 4.4, GOLD)
    b.box("root", (0, y, -13.75), (5.2, 5.2, 0.4), BLACK)
    b.box("root", (0, y, -13.8), (3.4, 6.4, 0.4), BLACK)
    b.box("root", (0, y, -13.8), (6.4, 3.4, 0.4), BLACK)
    # the chamber
    tube(b, "root", y, 4.6, 11, 5, IRON)
    tube(b, "root", y, 5.2, 6, 5.4, GOLD)
    tube(b, "root", y, 9.4, 10.2, 5.4, GOLD)
    for s in (-1, 1):
        for z in (7, 8.6):
            b.box("root", (4.9 * s, y, z), (0.6, 0.9, 0.9), STEEL)
    # the hopper, full of snow
    b.box("root", (0, 13.6, 7.6), (4.4, 1.8, 4.4), BRASS)
    for sx, sz, w, d in ((0, -4, 9, 1), (0, 4, 9, 1), (-4, 0, 1, 7), (4, 0, 1, 7)):
        b.box("root", (sx, 16.6, 7.6 + sz), (w, 4.6, d), WOOD)
    b.box("root", (0, 14.8, 7.6), (7, 1, 7), DARK_WOOD)
    for x, h, z in ((-1.8, 18.2, 6), (1.9, 18, 6.2), (-1.7, 18.1, 9.2), (1.7, 18.4, 9), (0.1, 20, 7.6)):
        b.box("root", (x, h, z), (3.4, 3.4, 3.4), SNOW)
        b.box("root", (x, h - 1, z), (3.6, 1.2, 3.6), SHADE)
    # stock, grips and a pressure gauge
    b.box("root", (0, 7, 13.4), (3, 5, 5), DARK_WOOD)
    b.box("root", (0, 6.2, 16.6), (3.4, 7, 1.8), RED)
    b.box("root", (0, 2, 6.4), (2.2, 5, 2.6), WOOD, (-14, 0, 0))
    b.box("root", (0, 3.4, 3.6), (0.8, 1.8, 0.8), GOLD)
    b.box("root", (0, 2.4, -5.6), (2.4, 4, 2.4), WOOD)
    b.box("root", (0, 3.9, -5.6), (3.4, 1, 3.4), BRASS)
    b.box("root", (-5.6, 10.6, 2.6), (1.2, 3.6, 3.6), BRASS)
    b.box("root", (-6.3, 10.6, 2.6), (0.4, 2.8, 2.8), WHITE)
    b.box("root", (-6.6, 11, 2.9), (0.2, 1.7, 0.4), RED, (40, 0, 0))
    # a bow, as it is Christmas
    b.box("root", (0, 12.7, -2.2), (1.6, 1.4, 1.6), GOLD)
    b.pair("root", (2, 13, -2.2), (2.8, 1.8, 1.4), GOLD, (0, 0, 18))


def huge_snowball(b):
    b.bone("ball", "root", (0, 8, 0))
    long, mid, short = 16, 13, 9.4
    for size in ((long, short, short), (short, long, short), (short, short, long), (mid, mid, short + 1), (short + 1, mid, mid), (mid, short + 1, mid), (11.6, 11.6, 11.6)):
        b.box("ball", (0, 8, 0), size, SNOW)
    # lumps, a few twigs and a carrot that got rolled in
    for x, y, z, w in ((6, 12.4, 3, 3.4), (-6.4, 5, 3.6, 3), (3, 2.6, -6, 3.2), (-3.4, 12.8, -5, 3.4), (5.6, 5, -5, 2.8), (-5.4, 10.8, -2, 3)):
        b.box("ball", (x, y, z), (w, w, w), SHADE)
    b.box("ball", (3, 13, 5.4), (0.9, 5, 0.9), DARK_WOOD, (34, 0, -20))
    b.box("ball", (-7.6, 8, -2), (4, 0.8, 0.8), DARK_WOOD, (0, 20, 14))
    b.box("ball", (1.4, 8.6, -8.8), (1.8, 1.8, 3.4), "#e8842c", (8, 10, 0))


# ---------------------------------------------------------------- the sled

def sled(b, bone="root"):
    """28 pixels long; the riders sit on the planks at y = 7."""
    for s in (-1, 1):
        x = 5.6 * s
        b.box(bone, (x, 0.7, 1), (1.4, 1.4, 22), STEEL)  # the runner, and its curl at the front
        b.box(bone, (x, 1.7, 1), (1.8, 1, 21), DARK_WOOD)
        b.box(bone, (x, 1.9, -11.4), (1.4, 1.4, 4), STEEL, (38, 0, 0))
        b.box(bone, (x, 4.4, -13.4), (1.4, 4, 1.4), STEEL, (16, 0, 0))
        b.box(bone, (x, 6.9, -13), (1.4, 1.4, 2.6), STEEL, (-30, 0, 0))
        b.box(bone, (x, 7.3, -11.3), (1.6, 1.6, 1.6), GOLD)
        for z in (-7, 1, 9):
            b.box(bone, (x, 3.9, z), (1.3, 3.8, 1.6), WOOD)
    for z in (-7, 1, 9):
        b.box(bone, (0, 5.2, z), (12.6, 1.1, 1.9), DARK_WOOD)
    for i, x in enumerate((-5.4, -2.7, 0, 2.7, 5.4)):
        long = 21 if i in (1, 2, 3) else 18.5
        b.box(bone, (x, 6.3, 1.2 - (long - 18.5) / 2), (2.4, 1.1, long), RED if i % 2 else "#a86a3c")
    b.box(bone, (0, 7, -10.6), (13, 1, 1.4), DARK_WOOD)  # the bar for the feet, with the rope
    for s in (-1, 1):
        b.box(bone, (5.2 * s, 8, -7.6), (0.7, 0.7, 6.4), ROPE, (22 * 1, -10 * s, 0))
    b.box(bone, (0, 9.3, -4.8), (9.6, 0.8, 0.8), ROPE)
    b.box(bone, (0, 9.4, 11.4), (12, 5, 1.2), RED)  # a backrest with a snowflake
    b.box(bone, (0, 12.2, 11.4), (12.6, 1, 1.6), GOLD)
    for turn in (0, 60, -60):
        b.box(bone, (0, 9.4, 10.7), (0.7, 4, 0.3), WHITE, (0, 0, turn))


# ---------------------------------------------------------------- the grappling hook

def hook(b, bone, y, s=1.0):
    """The iron itself, pointing up from (0, y, 0)."""
    b.box(bone, (0, y + 3 * s, 0), (1.8 * s, 8 * s, 1.8 * s), IRON)
    b.box(bone, (0, y + 7.2 * s, 0), (2.8 * s, 1.6 * s, 2.8 * s), GOLD)
    b.box(bone, (0, y + 8.6 * s, 0), (1.2 * s, 2 * s, 1.2 * s), STEEL)
    for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        side = lambda r, h, w, t: b.box(bone, (dx * r * s, y + h * s, dz * r * s), ((w if dx else 1.5) * s, t * s, (w if dz else 1.5) * s), STEEL)
        side(2.4, 7.4, 3.4, 1.5)
        side(4.5, 6.4, 1.6, 3.2)
        side(5.3, 4.4, 1.4, 2.2)
        b.box(bone, (dx * 5.9 * s, y + 3 * s, dz * 5.9 * s), (1 * s, 1.4 * s, 1 * s), WHITE)


def grappling_hook(b):
    hook(b, "root", 6)
    # a coil of rope around its handle
    for i in range(4):
        b.box("root", (0, 1.2 + i * 1.5, 0), (5.4 - (i % 2) * 0.8, 1.4, 5.4 - (i % 2) * 0.8), ROPE if i % 2 else "#a9854c")
    b.box("root", (0, -0.6, 0), (2, 3, 2), RED)
    b.box("root", (3.4, 1.4, 0), (1, 4.4, 1), ROPE, (0, 0, 24))


def grapple_hook(b):
    """The one that flies: its point goes first, towards -z."""
    b.bone("hook", "root", (0, 0, 0))
    b.box("hook", (0, 0, 1), (1.8, 1.8, 8), IRON)
    b.box("hook", (0, 0, 5.4), (2.6, 2.6, 1.4), RED)
    b.box("hook", (0, 0, -3.2), (2.8, 2.8, 1.6), GOLD)
    b.box("hook", (0, 0, -4.8), (1.2, 1.2, 2), STEEL)
    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        for r, z, w, long in ((2.4, -3.4, 3.4, 1.5), (4.5, -2.4, 1.6, 3.2), (5.3, -0.4, 1.4, 2.2)):
            b.box("hook", (dx * r, dy * r, z), (w if dx else 1.5, w if dy else 1.5, long), STEEL)
        b.box("hook", (dx * 5.9, dy * 5.9, 1), (1, 1, 1.4), WHITE)


# ---------------------------------------------------------------- the Christmas tree

def christmas_tree(b):
    """Two blocks tall in a red pot."""
    greens = ["#1f6330", "#26743a", "#2f8644", "#3a9a50"]
    b.box("root", (0, 1.9, 0), (8, 3.8, 8), RED)
    b.box("root", (0, 3.7, 0), (9, 1, 9), GOLD)
    b.box("root", (0, 0.4, 0), (7, 0.8, 7), DARK_RED)
    b.box("root", (0, 5, 0), (3, 3, 3), DARK_WOOD)
    tiers = ((7.4, 20), (12.4, 16.6), (17.2, 13), (21.6, 9.4), (25.4, 5.6))
    for i, (y, w) in enumerate(tiers):
        g = greens[min(i, 3)]
        b.box("root", (0, y, 0), (w - 3, 2, w - 3), g)
        b.box("root", (0, y + 1.7, 0), (w - 6 if w > 8 else 3, 2.2, w - 6 if w > 8 else 3), greens[min(i + 1, 3)])
        n = 12 if w > 12 else 8
        for k in range(n):  # the branches hang a little, every other one further out
            a = 2 * math.pi * (k + 0.5 * (i % 2)) / n
            r = w / 2 - (1.7 if k % 2 else 0.9)
            x, z = r * math.cos(a), r * math.sin(a)
            b.box("root", (x, y - 0.8 - 0.5 * (k % 2), z), (3, 2.2, 3), greens[(i + k) % 4])
            if (k * 5 + i) % 6 == 0:
                b.box("root", (x, y + 0.5, z), (2.8, 0.6, 2.8), SNOW)
    # a golden garland and lights all around it
    turns, steps = 4.6, 46
    for i in range(steps):
        u = i / (steps - 1)
        a, y = 2 * math.pi * turns * u, 7.2 + 18.6 * u
        r = 10.1 * (1 - u) + 2.6 * u
        x, z = r * math.cos(a), r * math.sin(a)
        if i % 3:
            b.box("root", (x, y - 0.5 * math.sin(i * 1.1), z), (1.5, 0.7, 1.5), GOLD)
        else:
            b.box("root", (x, y, z), (1.3, 1.6, 1.3), BULBS[i // 3 % 5], glow=True)
    for i, (a, y, r) in enumerate(((0.4, 9.2, 9.6), (2.1, 8.8, 9.8), (3.9, 9.4, 9.4), (5.4, 8.9, 9.6), (1.2, 14.2, 7.9), (3.1, 14, 8), (4.7, 14.4, 7.8), (0.2, 19, 6), (2.5, 18.8, 6.2), (4.2, 19.2, 6))):
        x, z = r * math.cos(a), r * math.sin(a)  # baubles
        b.box("root", (x, y - 2.6, z), (2.2, 2.2, 2.2), ("#d8322f", "#3a78d8", GOLD)[i % 3])
        b.box("root", (x, y - 1.2, z), (0.8, 0.7, 0.8), BRASS)
    for turn, long in ((0, 6), (72, 6), (-72, 6), (36, 4.4), (-36, 4.4)):
        b.box("root", (0, 29, 0), (1.5, long, 1.2), "#ffd84a", (0, 0, turn), glow=True)
    b.box("root", (0, 29, 0), (2.4, 2.4, 1.6), "#fff0a8", glow=True)


# ---------------------------------------------------------------- Santa

def santa():
    """On the bones build_anims.Person moves: x > 0 is his right. The tip of his hat, his beard and his belly swing on their own."""
    b = Build("santa")
    fur, trim, beard = RED, "#fbfbf6", "#f3f1ea"
    b.bone("body", "root", (0, 24, 0))
    b.box("body", (0, 18.4, 0), (8.6, 11.2, 5.4), fur)
    b.box("body", (0, 23.6, 0), (9.4, 1.6, 5.8), trim)
    b.box("body", (0, 11.4, 0), (10.8, 2.6, 8.2), trim)
    b.bone("belly", "root", (0, 17, -1))
    b.box("belly", (0, 16.2, -1.2), (10, 7.4, 8), fur)
    b.box("belly", (0, 16.4, -2.4), (8.4, 6, 7.4), fur)
    b.box("belly", (0, 17.4, -4.9), (2, 6.4, 2.6), trim)
    b.box("belly", (0, 13.4, -1.2), (10.6, 1.9, 8.8), BLACK)
    b.box("belly", (0, 13.4, -5.8), (3.6, 2.8, 0.8), GOLD)
    b.box("belly", (0, 13.4, -6.1), (1.9, 1.2, 0.5), BLACK)
    b.bone("head", "root", (0, 24, 0))
    b.box("head", (0, 27.6, 0), (7.6, 7.2, 7.4), SKIN)
    b.pair("head", (4, 27.6, 0.2), (0.8, 2, 1.6), SKIN)
    b.box("head", (0, 27.3, -4.4), (2.1, 1.9, 1.8), "#e07b66")  # the nose
    b.pair("head", (2.5, 26.9, -3.75), (1.9, 1.4, 0.5), "#ef8f7c")  # rosy cheeks
    b.pair("head", (1.9, 28.7, -3.7), (1.5, 1.6, 0.4), WHITE)
    b.pair("head", (1.75, 28.6, -3.95), (0.9, 1.1, 0.3), "#24344f")
    b.pair("head", (2, 29, -4.1), (0.35, 0.35, 0.2), "#ffffff")
    b.pair("head", (2, 30.2, -3.9), (2.5, 0.9, 0.9), beard, (0, 0, 10))
    b.box("head", (0, 26.4, 3.7), (7.8, 5, 1), beard)  # his hair
    b.pair("head", (3.9, 26.2, 1.6), (0.9, 5, 3.6), beard)
    b.bone("beard", "root", (0, 26, -3))
    b.box("beard", (0, 23.4, -4), (7.8, 5.4, 2.6), beard)
    b.box("beard", (0, 20.4, -4.4), (6, 3.4, 2.4), beard)
    b.box("beard", (0, 18.4, -4.6), (3.4, 2.2, 2), "#e4e0d6")
    b.pair("beard", (3.7, 25.4, -2.6), (1.4, 3.6, 2.6), beard)
    b.box("beard", (0, 25, -5.2), (2, 0.9, 0.5), "#7c2a24")  # the mouth
    b.pair("beard", (1.9, 25.9, -5.1), (3.7, 1.5, 1.7), "#ffffff", (0, 0, 12))
    b.box("head", (0, 31.4, 0), (9, 2.2, 8.8), trim)
    b.box("head", (0, 33.4, 0), (7.6, 2.4, 7.4), fur)
    b.bone("tip", "root", (0, 34.2, 0))
    b.box("tip", (0.4, 35.4, 0.6), (5.6, 2.4, 5.4), fur)
    b.box("tip", (1.6, 37.2, 1.4), (3.8, 2, 3.8), "#b71f1f", (0, 0, -18))
    b.box("tip", (3.8, 37.4, 2), (3, 1.8, 2.6), "#b71f1f", (0, 0, -34))
    b.box("tip", (5.8, 35.8, 2.2), (2.8, 2.8, 2.8), "#ffffff")
    for s, n in ((1, "right"), (-1, "left")):
        b.bone(n + "_arm", "root", (5 * s, 22, 0))
        b.box(n + "_arm", (5.9 * s, 19.4, 0), (4.4, 8.4, 4.6), fur)
        b.box(n + "_arm", (5.9 * s, 14.7, 0), (5, 2, 5.2), trim)
        b.box(n + "_arm", (5.9 * s, 12.4, 0), (3.9, 3.4, 4.1), BLACK)
        b.box(n + "_arm", (3.7 * s, 12.9, -0.8), (1.3, 2, 1.7), BLACK)
        b.bone(n + "_leg", "root", (1.9 * s, 12, 0))
        b.box(n + "_leg", (2.3 * s, 8.6, 0), (4.5, 7, 5), fur)
        b.box(n + "_leg", (2.3 * s, 5.3, 0), (5, 1.7, 5.4), trim)
        b.box(n + "_leg", (2.3 * s, 2.6, 0), (4.4, 4, 4.8), BLACK)
        b.box(n + "_leg", (2.3 * s, 0.9, -1.4), (4.6, 1.8, 7.4), BLACK)
    b.export()


def visit_things():
    """What is in the two night visits besides the two of them: the sack, three presents, and Herobrine's hat."""
    b = Build("visit_things")
    b.bone("sack", "root", (0, 0, 0))
    cloth, dark = "#7d4a2a", "#63391f"
    b.box("sack", (0, 4.6, 0), (12, 9, 11), cloth)
    b.box("sack", (0, 1, 0), (13, 2, 12), dark)
    b.box("sack", (0, 9.6, 0), (9.6, 3, 9), cloth)
    b.box("sack", (0, 11.6, 0), (7, 1.4, 6.6), ROPE)
    b.box("sack", (0, 13, 0), (9.4, 2.2, 8.8), cloth)
    b.box("sack", (0, 14.2, 0), (7.6, 0.4, 7), "#2b170c")
    b.box("sack", (-3, 5.4, -5.7), (4.4, 4, 0.5), "#a8372c", (0, 0, 8))  # a patch
    b.box("sack", (2, 14.8, 1), (3.6, 3, 3.6), "#2f8644", (12, 20, 0))
    b.box("sack", (2, 14.9, 1), (1, 3.3, 3.8), GOLD, (12, 20, 0))
    b.box("sack", (-2, 14.8, -1.4), (3, 2.8, 3), "#3a78d8", (0, -16, 14))
    for i, (w, h, paper, ribbon) in enumerate(((9, 8, RED, GOLD), (7, 6, "#2f8644", WHITE), (6, 6.6, "#3a78d8", GOLD))):
        n = f"gift{i + 1}"
        b.bone(n, "root", (0, 0, 0))
        b.box(n, (0, h / 2 - 0.5, 0), (w, h - 1, w), paper)
        b.box(n, (0, h - 0.8, 0), (w + 0.8, 1.8, w + 0.8), paper)
        for size in ((1.6, h + 0.3, w + 1), (w + 1, h + 0.3, 1.6)):
            b.box(n, (0, h / 2, 0), size, ribbon)
        b.pair(n, (1.5, h + 1, 0), (2.6, 1.8, 1.3), ribbon, (0, 0, 24))
        b.box(n, (0, h + 0.7, 0), (1.4, 1.2, 1.4), ribbon)
    b.export()
    b = Build("jolly_hat")  # on a player's head
    b.bone("head", "root", (0, 24, 0))
    b.box("head", (0, 31.6, 0), (9.4, 2.4, 9.4), "#fbfbf6")
    b.box("head", (0, 33.7, 0), (8.2, 2.4, 8.2), RED)
    b.bone("tip", "root", (0, 34.6, 0))
    b.box("tip", (0.4, 35.8, 0.5), (6, 2.4, 6), RED)
    b.box("tip", (1.7, 37.7, 1.2), (4, 2.1, 4), "#b71f1f", (0, 0, -18))
    b.box("tip", (4, 38, 1.8), (3.2, 1.9, 2.8), "#b71f1f", (0, 0, -34))
    b.box("tip", (6.2, 36.3, 2), (3, 3, 3), "#ffffff")
    b.export()


# ---------------------------------------------------------------- what Jabbas wear

def santa_hat(b, bone="root", y=0.0):
    b.box(bone, (0, y + 0.8, 0.6), (9.4, 2.2, 9), "#fbfbf6")
    b.box(bone, (0, y + 2.9, 0.7), (8, 2.2, 7.8), RED)
    b.box(bone, (0.4, y + 4.8, 1), (5.8, 1.9, 5.6), RED)
    b.box(bone, (1.7, y + 6.3, 1.5), (3.8, 1.8, 3.8), "#b71f1f", (0, 0, -18))
    b.box(bone, (3.9, y + 6.5, 1.9), (3, 1.7, 2.6), "#b71f1f", (0, 0, -34))
    b.box(bone, (5.9, y + 5, 2.1), (2.7, 2.7, 2.7), "#ffffff")


def sunglasses(b, bone="root", y=0.0, z=0.0):
    """Centred on the bridge of the nose."""
    b.box(bone, (0, y + 1, z), (13, 1.1, 1), BLACK)
    b.pair(bone, (3.4, y - 0.6, z), (5.2, 3.2, 1), "#101016")
    b.pair(bone, (3.4, y - 2.4, z), (3.6, 0.8, 1), "#101016")
    b.pair(bone, (4.4, y + 0.1, z - 0.55), (1.2, 0.9, 0.2), "#5a6a92")
    b.pair(bone, (3.2, y - 1, z - 0.55), (0.9, 0.8, 0.2), "#3b4668")
    b.pair(bone, (6.7, y + 0.8, z + 3.2), (0.8, 0.9, 6), BLACK)
    b.pair(bone, (6.6, y + 0.9, z - 0.5), (0.7, 0.7, 0.3), GOLD)


def top_hat(b, bone="root", y=0.0):
    b.box(bone, (0, y + 0.5, 0.6), (12.6, 1, 12.2), BLACK)
    b.box(bone, (0, y + 4.6, 0.6), (8, 7.4, 7.8), BLACK)
    b.box(bone, (0, y + 1.9, 0.6), (8.4, 1.8, 8.2), RED)
    b.box(bone, (0, y + 8.4, 0.6), (8.6, 0.8, 8.4), "#2b2b33")
    b.box(bone, (3, y + 2.6, -3.8), (2.4, 0.9, 0.6), "#2f8644", (0, 0, 24))  # holly
    b.box(bone, (1.5, y + 2.2, -3.9), (1.1, 1.1, 0.7), "#e0312b")


# ---------------------------------------------------------------- the rest

def jolly_eats_bag(b):
    paper, green = "#c99a5e", "#1f8a4c"
    b.box("root", (0, 5, 0), (9, 10, 6), paper)
    b.box("root", (0, 10.4, 0), (8.6, 1, 2.4), "#a87c45")
    b.box("root", (0, 11, 0), (4, 0.8, 0.8), DARK_WOOD)
    faces(b, 6, (0, 5, 5, 5, green), (0, 4.6, 3, 1, WHITE), (-1.1, 6.1, 0.9, 0.9, WHITE), (1.1, 6.1, 0.9, 0.9, WHITE), (0, 3.6, 1.6, 0.8, WHITE))
    b.box("root", (2.6, 11.4, 0.6), (1.4, 4, 1.4), "#e9c47a", (0, 0, -12))  # a loaf that looks out
    b.box("root", (-2, 11, 0.4), (2, 2.4, 2), "#d8322f")


def loot_bag(b):
    cloth = "#4c5a45"
    for y, w, h in ((3.4, 11, 6.8), (7.4, 9, 2.2), (9, 5, 1.6)):
        b.box("root", (0, y, 0), (w, h, w), cloth)
    b.box("root", (0, 9.7, 0), (4.4, 1, 4.4), ROPE)
    b.box("root", (0, 11, 0), (6, 1.8, 6), cloth)
    b.box("root", (0, 12, 0), (4, 0.5, 4), "#2f7d4a")
    faces(b, 11, (0, 3.6, 0.9, 5, GOLD), (0, 5.2, 3.2, 0.9, GOLD), (0, 3.6, 3.2, 0.9, GOLD), (0, 2, 3.2, 0.9, GOLD), (-1.2, 4.4, 0.9, 1, GOLD), (1.2, 2.8, 0.9, 1, GOLD))
    b.box("root", (4.4, 1, -5.4), (3, 0.8, 1.6), "#4fae6a", (0, 24, 0))


def heist_drill(b):
    """Stands on the ground before a vault door, its bit towards the north."""
    for x, z in ((-4, 3), (4, 3), (0, -3)):
        b.box("root", (x, 3, z), (1.2, 6.4, 1.2), IRON, (0, 0, -x * 3))
        b.box("root", (x * 1.3, 0.4, z), (2.4, 0.8, 2.4), BLACK)
    tube(b, "root", 9, -2, 6, 3.4, GOLD)
    tube(b, "root", 9, 0, 1.2, 3.7, BLACK)
    tube(b, "root", 9, 3, 4.2, 3.7, BLACK)
    tube(b, "root", 9, -4, -2, 2.4, STEEL)
    for i in range(4):
        b.box("root", (0, 9, -4.8 - i * 0.9), (2 - i * 0.4, 2 - i * 0.4, 0.9), STEEL if i % 2 else IRON, (0, 0, i * 22))
    b.box("root", (0, 9, -8.2), (0.5, 0.5, 0.5), "#ff8a2a", glow=True)
    b.box("root", (0, 13.4, 3), (4.4, 2, 5), BLACK)
    b.box("root", (0, 14.5, 3), (3.4, 0.3, 3.6), "#7dff8a", glow=True)
    b.box("root", (4.2, 8.4, 4), (0.8, 0.8, 6), "#d8322f", (0, 14, 0))


def heist_board(b):
    """Hangs on the wall behind it (south): a map, photographs and red string."""
    b.box("root", (0, 8, 7.4), (30, 15, 1.2), "#b98a56")
    for x, y, w, h in ((0, 15.6, 31, 1.2), (0, 0.4, 31, 1.2)):
        b.box("root", (x, y, 7.2), (w, h, 1.6), DARK_WOOD)
    b.pair("root", (15, 8, 7.2), (1.2, 16, 1.6), DARK_WOOD)
    b.box("root", (3, 8.4, 6.7), (11, 9, 0.3), "#8fc0d8")
    for x, y, w, h in ((3, 10, 11, 0.7), (3, 6.4, 11, 0.7), (0.4, 8.4, 0.7, 9), (5.6, 8.4, 0.7, 9)):
        b.box("root", (x, y, 6.55), (w, h, 0.2), WHITE)
    for x, y, tone in ((-6, 12, "#3b4668"), (-10.4, 11, "#8a5a34"), (-8, 5, "#2f8644"), (11.6, 11.6, RED), (11.4, 5, "#3b4668")):
        b.box("root", (x, y, 6.6), (3.8, 4.4, 0.3), WHITE, (0, 0, (x * 7) % 11 - 5))
        b.box("root", (x, y + 0.4, 6.4), (2.8, 2.8, 0.2), tone, (0, 0, (x * 7) % 11 - 5))
    for x, y, long, turn in ((-3, 11, 7, 16), (-4.6, 6.4, 7.6, -20), (8.4, 10.6, 6, 14), (8.2, 6.4, 6.4, -18)):
        b.box("root", (x, y, 6.2), (long, 0.4, 0.2), "#ff2d2d", (0, 0, turn))


def tuning_sign(b):
    """Over the tuning shop's door, in neon."""
    pink, blue = "#ff4fd0", "#38e0ff"
    b.box("root", (0, 8, 0), (44, 14, 2), "#15131c")
    for y in (15.3, 0.7):
        b.box("root", (0, y, 0), (45, 0.8, 2.6), pink, glow=True)
    for x in (-22.2, 22.2):
        b.box("root", (x, 8, 0), (0.8, 15, 2.6), pink, glow=True)
    for z in (-1.2, 1.2):
        n = len(b.parts)
        roadside.text(b, "TUNING", 11.6, z, 1.35, blue, 0.4)
        for p in b.parts[n:]:
            p["glow"] = True
            if z > 0:
                b.objects[p["name"]].location.x *= -1


THING = "jollymod:item/christmas_item"


def one(shape, folder=None, parent=None, mesh=False, name=None):
    b = Build(name or shape.__name__)
    shape(b)
    if folder:
        block_model(b, folder, parent, "jolly_palette2")
    if mesh:
        b.export()


def main():
    mobs.PALETTE.clear()
    one(snowball_cannon, "item", "jollymod:item/cannon_item")
    one(huge_snowball, mesh=True)
    one(sled, "item", "jollymod:item/sled_item", mesh=True)
    one(grappling_hook, "item", "jollymod:item/hook_item")
    one(grapple_hook, mesh=True)
    one(christmas_tree, "block")
    santa()
    visit_things()
    for shape in (santa_hat, sunglasses, top_hat):
        one(lambda b: shape(b, y=4 if shape is not sunglasses else 9), "item", THING, name="jabba_" + shape.__name__)
        one(shape, mesh=True, name="cap_" + shape.__name__)
    one(jolly_eats_bag, "item", THING)
    one(loot_bag, "item", THING)
    one(heist_drill, "block")
    one(heist_board, "block")
    one(tuning_sign, "block")
    mobs.save_palette("jolly_palette2")


if __name__ in ("__main__", "build_christmas"):
    main()
