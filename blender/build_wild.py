"""Builds and animates the animals and monsters of the new biomes and caves, one scene each, and exports them for JollyModel.

    blender --background --python blender/build_wild.py

It also runs inside an open Blender (exec): it only makes its own scenes and leaves everything else alone.
The box kit and the space positions are given in are those of build_mobs.py: x = the creature's left, y up, front = -z,
1 unit = 1 pixel, and a positive x turn swings a hanging limb forwards and tips a head up.
"""
import math
import os
import sys

import bpy

HERE = os.environ.get("JOLLY_BLENDER") or os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from build_mobs import Build, wave  # noqa: E402


def eyes(b, bone, at, size, color="#0e0b0a", glow=False):
    """A pair of eyes on the front of a face, with a glint unless they glow."""
    b.pair(bone, at, (size, size * 1.15, 0.3), color, glow=glow)
    if not glow:
        b.pair(bone, (at[0] + size * 0.22, at[1] + size * 0.3, at[2] - 0.17), (size * 0.35, size * 0.35, 0.1), "#ffffff")


def side_eyes(b, bone, at, size, color="#0e0b0a"):
    """Eyes on the sides of a long head."""
    b.pair(bone, at, (0.3, size * 1.1, size), color)
    b.pair(bone, (at[0] + 0.17, at[1] + size * 0.28, at[2] - size * 0.2), (0.1, size * 0.35, size * 0.35), "#ffffff")


def legs4(b, x, front, back, top, *parts):
    """Four legs; parts: (height of the middle, size, colour, forward) from the thigh down."""
    for n, s, z in (("leg_fl", 1, front), ("leg_fr", -1, front), ("leg_bl", 1, back), ("leg_br", -1, back)):
        b.bone(n, "root", (x * s, top, z))
        for y, size, color, forward in parts:
            b.box(n, (x * s, y, z - forward), size, color)


def trot(frames, swing, **more):
    return {"leg_fl": {"rx": wave(frames, swing)}, "leg_br": {"rx": wave(frames, swing, 0.05)},
            "leg_fr": {"rx": wave(frames, -swing)}, "leg_bl": {"rx": wave(frames, -swing, 0.05)}, **more}


# ---------------------------------------------------------------- animals

def grizzly_bear():
    b = Build("grizzly_bear")
    fur, dark, light, muzzle = "#6e4526", "#4d2f19", "#8a5c36", "#b08a5e"
    b.bone("body", "root", (0, 12, 0))
    b.box("body", (0, 15, 3), (13, 12, 14), fur)
    b.box("body", (0, 15.6, -5.6), (13.8, 12.4, 8), fur)
    b.box("body", (0, 22.2, -4.8), (9, 3, 8), light)            # the hump over the shoulders
    b.box("body", (0, 21.2, 4), (10, 1.4, 11), light)
    b.box("body", (0, 9.2, 1), (10.4, 1.2, 16), dark)
    b.pair("body", (6.8, 13, -5.6), (1, 8, 6.4), dark)
    b.pair("body", (6.6, 13, 6), (1, 8, 6.6), dark)
    b.box("body", (0, 14.6, 10.4), (10, 9.6, 2), dark)
    for i in range(5):                                          # shaggy edge
        b.pair("body", (6.4, 8.8 - i % 2 * 0.5, -7 + i * 4), (1, 2.2, 2.4), dark)
    b.box("body", (0, 17.6, 11.6), (3, 3, 1.8), fur)
    b.bone("head", "body", (0, 17.5, -9))
    b.box("head", (0, 17.6, -10.6), (9.8, 9.4, 4), fur)
    b.box("head", (0, 18.6, -14), (9, 8, 6), fur)
    b.box("head", (0, 22.4, -13.6), (6.4, 1, 5), light)
    b.box("head", (0, 16.6, -18.4), (5, 4.4, 4.4), muzzle)
    b.box("head", (0, 18.9, -17.6), (4, 1, 3), light)
    b.box("head", (0, 18.2, -20.7), (2.8, 1.7, 0.8), "#17100c")
    b.pair("head", (4.6, 15.6, -13), (1, 4.6, 3.6), light)
    eyes(b, "head", (2.7, 20, -17.1), 1.1)
    b.pair("head", (2.7, 21.1, -17.1), (1.9, 0.7, 0.5), dark, (0, 0, -10))
    b.pair("head", (4, 23.2, -12.2), (3, 3, 1.6), fur)
    b.pair("head", (4, 23, -13.1), (1.8, 1.8, 0.4), muzzle)
    b.bone("jaw", "head", (0, 15, -16))
    b.box("jaw", (0, 14.2, -18), (4.2, 1.2, 3.8), "#8f6c46")
    b.pair("jaw", (1.5, 15.1, -19.4), (0.6, 0.9, 0.6), "#f3ecd9")
    legs4(b, 4.4, -5.8, 6.8, 12, (8.6, (4.8, 7.4, 5.4), fur, 0), (3.8, (4.2, 4.4, 4.6), dark, 0), (1, (4.8, 2, 6), dark, 0.8))
    for n, s, z in (("leg_fl", 1, -5.8), ("leg_fr", -1, -5.8), ("leg_bl", 1, 6.8), ("leg_br", -1, 6.8)):
        for t in (-1.5, 0, 1.5):
            b.box(n, (4.4 * s + t, 0.6, z - 4.2), (0.7, 0.8, 1.4), "#e2d6bd")
    b.action("walk", 28, trot(28, 26, body={"y": wave(28, 0.5, 0.125, 2), "rz": wave(28, 3), "ry": wave(28, 2.5, 0.25)},
                              head={"rx": wave(28, 5, 0, 2), "ry": wave(28, -4, 0.25)}))
    b.action("idle", 100, {
        "body": {"y": wave(100, 0.2, 0, 2)},
        "head": {"rx": [(0, 0), (20, -4), (40, -26), (60, -26), (76, 6), (100, 0)], "ry": [(0, 0), (30, 10), (50, -8), (64, 8), (100, 0)]},
        "jaw": {"rx": [(0, 0), (42, 0), (46, -16), (50, 0), (54, -16), (58, 0), (100, 0)]}})
    b.action("attack", 14, {
        "body": {"rx": [(0, 0), (5, 24), (8, 14), (13, 0)], "y": [(0, 0), (5, 3), (8, 1), (13, 0)]},
        "head": {"rx": [(0, 0), (5, 10), (8, -20), (13, 0)]}, "jaw": {"rx": [(0, 0), (4, -42), (8, -8), (13, 0)]},
        "leg_fr": {"rx": [(0, 0), (5, 110), (9, 20), (13, 0)]}, "leg_fl": {"rx": [(0, 0), (6, 60), (9, 10), (13, 0)]}})
    b.export()


def moose():
    b = Build("moose")
    fur, dark, light, horn = "#4a3222", "#33211a", "#7a5c42", "#cdb68c"
    b.bone("body", "root", (0, 20, 0))
    b.box("body", (0, 24, 1.5), (10, 11, 18), fur)
    b.box("body", (0, 26, -7), (10.6, 12, 7), fur)
    b.box("body", (0, 32.4, -6.4), (6.6, 2.6, 8), dark)          # hump
    b.box("body", (0, 30, 2.6), (6, 1.4, 14), dark)
    b.box("body", (0, 18.2, 1), (8, 1.2, 16), light)
    b.box("body", (0, 24, 11), (8.4, 9, 1.6), dark)
    b.box("body", (0, 26.6, 12.2), (2, 3.4, 1.2), light)
    b.bone("head", "body", (0, 29, -9.6))
    b.box("head", (0, 30.4, -12), (6, 8, 6.6), fur, (-24, 0, 0))
    b.box("head", (0, 33.6, -16.4), (6, 6.4, 6), fur)
    b.box("head", (0, 31.8, -21.6), (5.2, 5, 6), fur, (12, 0, 0))
    b.box("head", (0, 30.4, -25.4), (6, 5.2, 4), light)            # the big soft nose
    b.box("head", (0, 28.4, -24.4), (4.6, 1.4, 4), dark)
    b.pair("head", (1.7, 31.4, -27.5), (1.1, 1.1, 0.4), "#17100c")
    b.box("head", (0, 25.6, -14), (2.4, 6, 2), dark)               # the bell under the throat
    b.box("head", (0, 22, -14), (1.4, 2, 1.4), dark)
    side_eyes(b, "head", (3.05, 34.8, -17.6), 1.3)
    b.pair("head", (4.6, 36.2, -13.6), (3.8, 2, 1.2), fur, (0, 20, 24))
    b.pair("head", (4.7, 36.1, -14.2), (2.6, 1.1, 0.3), light, (0, 20, 24))
    for s in (1, -1):                                              # palms with tines
        b.box("head", (4.6 * s, 38, -15), (5, 1.6, 1.6), horn, (0, 0, 14 * s))
        b.box("head", (10.4 * s, 41, -14.6), (8, 1.2, 7), horn, (0, 0, 32 * s))
        b.box("head", (14.6 * s, 45, -14), (5, 1.1, 8), "#dac69f", (0, 0, 62 * s))
        for i, (x, y, z) in enumerate(((8, 40.6, -18.6), (12, 43, -18.8), (15.2, 47.6, -17.4), (16.4, 49.6, -14.4), (15.6, 48.6, -10.6), (11.6, 44, -10))):
            b.box("head", (x * s, y, z), (1, 3.6, 1), "#e6d7b4", ((38, 0, 0) if i < 2 else (0, 0, -10 * s) if i < 5 else (-30, 0, 0)))
    legs4(b, 3.2, -6.4, 8, 20, (15.4, (3.8, 10, 4.6), fur, 0), (7, (2.4, 8, 2.8), light, 0), (1.4, (3, 2.8, 3.6), "#1c1410", 0.3))
    b.action("walk", 26, trot(26, 28, body={"y": wave(26, 0.5, 0.125, 2), "rz": wave(26, 1.5)}, head={"rx": wave(26, 5, 0, 2)}))
    b.action("idle", 110, {
        "body": {"y": wave(110, 0.15, 0, 2)},
        "head": {"rx": [(0, 0), (24, 3), (44, -38), (54, -34), (62, -38), (72, -34), (90, 2), (110, 0)], "ry": [(0, 0), (20, 12), (40, 0), (92, -12), (110, 0)]}})
    b.export()


def capybara():
    b = Build("capybara")
    fur, dark, light = "#94683c", "#6f4a28", "#b08650"
    b.bone("body", "root", (0, 5, 0))
    b.box("body", (0, 9, 1), (9.4, 8.6, 14), fur)
    b.box("body", (0, 9.4, 1.6), (10.2, 6.6, 11.6), fur)
    b.box("body", (0, 13.6, 1.4), (6.8, 1, 11), dark)
    b.box("body", (0, 4.5, 1), (7.6, 0.8, 12), light)
    b.box("body", (0, 8.6, 8.4), (7.6, 6.6, 1.4), dark)
    for i in range(4):
        b.pair("body", (5.2, 6.6 + i % 2 * 2.6, -2.6 + i * 2.6), (0.4, 1.2, 2.2), dark)
    b.bone("head", "body", (0, 11, -5.6))
    b.box("head", (0, 12, -7), (7, 7, 4), fur)
    b.box("head", (0, 13.4, -10.4), (6.2, 6.4, 5), fur)
    b.box("head", (0, 12.6, -14), (5.4, 5.4, 3.4), light)           # the square snout
    b.box("head", (0, 13.6, -15.9), (4, 2.2, 0.5), dark)
    b.pair("head", (1.1, 13.8, -16.2), (0.8, 0.7, 0.3), "#17100c")
    b.box("head", (0, 11.2, -15.8), (2.6, 0.4, 0.3), "#4c3119")
    b.box("head", (0, 16.8, -9.8), (4.6, 0.6, 4.6), dark)
    side_eyes(b, "head", (3.15, 14.9, -10.9), 1)
    b.pair("head", (3.15, 15.7, -10.9), (0.4, 0.5, 1.6), dark)       # sleepy lids
    b.pair("head", (2.8, 17.3, -8), (1.7, 1.8, 1), dark)
    b.bone("bird", "head", (0, 17, -8.6))                            # a friend rides along
    b.box("bird", (0, 18.3, -8.4), (1.9, 1.9, 2.7), "#f0c832")
    b.box("bird", (0, 19.9, -9.4), (1.5, 1.5, 1.5), "#f7d94e")
    b.box("bird", (0, 19.7, -10.5), (0.6, 0.5, 0.8), "#e8792a")
    b.pair("bird", (0.8, 20.2, -9.7), (0.1, 0.4, 0.4), "#15100c")
    b.box("bird", (0, 18.6, -6.6), (1, 0.5, 1.6), "#b8921c", (20, 0, 0))
    legs4(b, 2.9, -3.6, 5.6, 5.4, (3, (2.8, 5, 3), dark, 0), (0.6, (3, 1.2, 3.8), "#4c3119", 0.4))
    b.action("walk", 20, trot(20, 30, body={"y": wave(20, 0.25, 0.125, 2), "rz": wave(20, 2)}, head={"rx": wave(20, 4, 0, 2)}, bird={"y": wave(20, 0.3, 0.2, 2, 0.3)}))
    b.action("idle", 120, {
        "body": {"y": wave(120, 0.12, 0, 3)},
        "head": {"rx": [(0, 0), (50, -4), (60, -4), (100, 0), (120, 0)], "ry": [(0, 0), (60, 0), (70, 14), (96, 14), (106, 0), (120, 0)]},
        "bird": {"ry": [(0, 0), (20, 0), (23, 50), (40, 50), (43, -40), (60, -40), (63, 0), (120, 0)], "rx": [(0, 0), (80, 0), (83, -34), (86, 0), (89, -34), (92, 0), (120, 0)]}})
    b.export()


def flamingo():
    b = Build("flamingo")
    pink, deep, pale, leg = "#f58ea6", "#e65f80", "#fbb8c6", "#e88398"
    b.bone("body", "root", (0, 15, 0))
    b.box("body", (0, 18, 0.6), (6.4, 6, 9), pink)
    b.box("body", (0, 17.6, -3.8), (5, 5, 2), pale)
    b.box("body", (0, 20.6, 2), (5, 1.2, 7.6), deep)
    b.box("body", (0, 19.4, 6.6), (4, 2.6, 4.4), deep, (-18, 0, 0))
    b.box("body", (0, 18.4, 8.6), (2.4, 1.2, 2.6), "#2a2024", (-26, 0, 0))
    b.bone("neck", "body", (0, 19, -4))
    b.box("neck", (0, 20, -5.4), (2, 2.4, 3.4), pink, (20, 0, 0))
    b.box("neck", (0, 23, -7), (1.9, 5, 1.9), pink, (-8, 0, 0))
    b.box("neck", (0, 27, -6.6), (1.8, 4.6, 1.8), pink, (12, 0, 0))
    b.box("neck", (0, 30.6, -5.6), (1.8, 4, 1.8), pale, (10, 0, 0))
    b.bone("head", "neck", (0, 32, -5.4))
    b.box("head", (0, 33.4, -6.4), (2.8, 2.8, 3.8), pale)
    b.box("head", (0, 33, -9.2), (1.8, 1.8, 2.2), "#f6e3da")
    b.box("head", (0, 31.9, -10.6), (1.5, 2.4, 1.4), "#1d181b", (-20, 0, 0))
    side_eyes(b, "head", (1.45, 34, -7.2), 0.8, "#d8b52a")
    for s, n in ((1, "l"), (-1, "r")):
        b.bone("arm_" + n, "body", (3.2 * s, 20.4, -1.6))
        b.box("arm_" + n, (3.6 * s, 18, 1), (0.9, 4.8, 7.4), deep)
        b.box("arm_" + n, (3.7 * s, 17.4, 5), (0.7, 3, 3), "#c9476a")
        b.box("arm_" + n, (3.7 * s, 16, 2.4), (0.6, 1.2, 6.4), "#2a2024")
        b.bone("leg_" + n, "root", (1.5 * s, 15.4, 0.6))
        b.box("leg_" + n, (1.5 * s, 11.4, 0.6), (1, 8, 1), leg)
        b.box("leg_" + n, (1.5 * s, 7.4, 0.6), (1.5, 1.5, 1.5), deep)
        b.box("leg_" + n, (1.5 * s, 4, 0.6), (0.9, 7, 0.9), leg)
        b.box("leg_" + n, (1.5 * s, 0.3, -0.7), (2.8, 0.6, 3.4), deep)
    b.action("walk", 24, {
        "leg_l": {"rx": wave(24, 34)}, "leg_r": {"rx": wave(24, -34)}, "body": {"y": wave(24, 0.4, 0.125, 2)},
        "neck": {"rx": wave(24, 8, 0, 2)}, "head": {"rx": wave(24, -8, 0, 2)}})
    b.action("idle", 140, {  # stands on one leg, then looks for shrimps
        "body": {"y": wave(140, 0.15, 0, 3), "rz": [(0, 0), (12, 4), (60, 4), (70, 0), (140, 0)]},
        "leg_r": {"rx": [(0, 0), (12, 78), (60, 78), (70, 0), (140, 0)], "y": [(0, 0), (12, 0.6), (60, 0.6), (70, 0), (140, 0)]},
        "neck": {"rx": [(0, 0), (76, 0), (90, -96), (112, -96), (126, 0), (140, 0)]},
        "head": {"rx": [(0, 0), (76, 0), (90, 30), (96, 16), (102, 30), (108, 16), (126, 0), (140, 0)], "ry": [(0, 0), (20, 26), (40, 26), (54, -22), (70, 0), (140, 0)]},
        "arm_l": {"rz": [(0, 0), (126, 0), (130, 40), (134, 6), (140, 0)]}, "arm_r": {"rz": [(0, 0), (126, 0), (130, -40), (134, -6), (140, 0)]}})
    b.export()


def raccoon():
    b = Build("raccoon")
    fur, dark, light, black = "#7d7a78", "#5a5654", "#cfcac4", "#1f1c1d"
    b.bone("body", "root", (0, 5, 0))
    b.box("body", (0, 7.6, 0.8), (6.4, 5.8, 9.6), fur)
    b.box("body", (0, 8, 2), (7.2, 5, 6.4), fur)
    b.box("body", (0, 10.7, 1), (4.2, 0.7, 8.6), dark)
    b.box("body", (0, 4.7, 0.6), (4.8, 0.6, 8.4), light)
    b.bone("tail", "body", (0, 8.6, 5.4))
    for i in range(6):
        b.box("tail", (0, 9 + i * 0.7, 6.4 + i * 1.7), (3 - (i == 5) * 0.8, 3 - (i == 5) * 0.8, 1.8), black if i % 2 else fur, (-22, 0, 0))
    b.bone("head", "body", (0, 9, -3.8))
    b.box("head", (0, 9.8, -5.6), (6.8, 5.8, 4.6), fur)
    b.pair("head", (3.6, 8.6, -5.6), (1.2, 3, 3), light)
    b.box("head", (0, 9.6, -8), (6.6, 1.9, 0.6), black)              # the mask
    b.pair("head", (3.2, 9, -7.4), (1, 1.6, 1.4), black)
    b.box("head", (0, 11.5, -8), (5.6, 1, 0.5), light)
    b.box("head", (0, 8.6, -9), (2.6, 2.4, 2.4), light)
    b.box("head", (0, 9.6, -8.8), (1, 1.2, 2.2), dark)
    b.box("head", (0, 9.3, -10.4), (1.2, 0.9, 0.6), "#0f0d0d")
    b.pair("head", (1.7, 9.9, -8.4), (0.8, 0.9, 0.3), "#3b2a1c")
    b.pair("head", (1.85, 10.1, -8.58), (0.3, 0.3, 0.1), "#ffffff")
    b.pair("head", (2.4, 13.2, -5.2), (2, 2.2, 1), dark)
    b.pair("head", (2.4, 13.2, -5.8), (1.2, 1.4, 0.3), light)
    legs4(b, 2.1, -2.6, 4, 5.6, (3.4, (2, 4.4, 2.2), dark, 0), (0.6, (2.1, 1.2, 3), black, 0.4))
    b.action("walk", 16, trot(16, 36, body={"y": wave(16, 0.3, 0.125, 2), "rz": wave(16, 3)}, head={"rx": wave(16, 4, 0, 2)}, tail={"ry": wave(16, 14)}))
    b.action("idle", 100, {  # sits up and rubs its hands
        "body": {"rx": [(0, 0), (20, 0), (30, 42), (74, 42), (84, 0), (100, 0)], "y": [(0, 0), (20, 0), (30, -0.8), (74, -0.8), (84, 0), (100, 0)]},
        "head": {"rx": [(0, 0), (20, 0), (30, -38), (74, -38), (84, 0), (100, 0)], "ry": [(0, 0), (10, 18), (20, 0), (100, 0)]},
        "leg_fl": {"rx": [(0, 0), (20, 0), (30, 70), (36, 84), (42, 66), (48, 84), (54, 66), (60, 84), (66, 66), (74, 70), (84, 0), (100, 0)],
                   "y": [(0, 0), (20, 0), (30, 3), (74, 3), (84, 0), (100, 0)], "rz": [(0, 0), (20, 0), (30, -18), (74, -18), (84, 0), (100, 0)]},
        "leg_fr": {"rx": [(0, 0), (20, 0), (30, 84), (36, 66), (42, 84), (48, 66), (54, 84), (60, 66), (66, 84), (74, 70), (84, 0), (100, 0)],
                   "y": [(0, 0), (20, 0), (30, 3), (74, 3), (84, 0), (100, 0)], "rz": [(0, 0), (20, 0), (30, 18), (74, 18), (84, 0), (100, 0)]},
        "tail": {"ry": wave(100, 16, 0, 2), "rx": [(0, 0), (20, 0), (30, -30), (74, -30), (84, 0), (100, 0)]}})
    b.export()


def yak():
    b = Build("yak")
    fur, dark, light, horn = "#4b3a32", "#33261f", "#8d7a6b", "#d9cdb4"
    b.bone("body", "root", (0, 11, 0))
    b.box("body", (0, 16, 2), (12, 11, 16), fur)
    b.box("body", (0, 17.4, -6), (12.8, 12, 7), fur)
    b.box("body", (0, 24, -5.4), (8, 2.6, 7.4), dark)
    b.box("body", (0, 22, 3), (7, 1.4, 13), light)
    b.box("body", (0, 16, 10.4), (10, 9, 1.6), dark)
    for i in range(8):                                               # long hair, almost to the ground
        h = 8 + (i * 5 % 3)
        b.pair("body", (6.4, 12.6 - h / 2, -8 + i * 2.5), (1.4, h, 2.6), [fur, dark][i % 2])
        b.pair("body", (6.7, 13, -8 + i * 2.5), (1.2, 3, 2.5), [dark, fur][i % 2])
    for x in (-4, -1.4, 1.4, 4):
        b.box("body", (x, 7.6, -9), (2.4, 7, 1.2), dark if x in (-4, 1.4) else fur)
        b.box("body", (x, 8, 10.8), (2.4, 7, 1), dark if x in (-1.4, 4) else fur)
    b.bone("tail", "body", (0, 20, 11))
    b.box("tail", (0, 16.6, 11.8), (1.6, 7, 1.4), dark, (-8, 0, 0))
    b.box("tail", (0, 11, 12.4), (3.4, 6, 2.6), light, (-8, 0, 0))
    b.bone("head", "body", (0, 18, -9.4))
    b.box("head", (0, 17.6, -11.6), (7.6, 8.4, 5), fur)
    b.box("head", (0, 16, -15), (5.8, 6.4, 4), dark)
    b.box("head", (0, 13.8, -17), (5, 3.6, 2), light)
    b.pair("head", (1.3, 14.4, -18.1), (1, 0.9, 0.3), "#17100c")
    b.box("head", (0, 21.8, -13.4), (6.4, 3, 4), fur, (14, 0, 0))     # fringe
    for x in (-2, 0, 2):
        b.box("head", (x, 19.6, -15.2), (1.7, 3.6 - abs(x) * 0.4, 0.8), dark, (-10, 0, 0))
    side_eyes(b, "head", (2.95, 17.4, -15.4), 1)
    b.pair("head", (5.2, 18.8, -11), (3.2, 1.7, 1.1), dark, (0, 15, -18))
    for s in (1, -1):
        b.box("head", (5.2 * s, 22, -12), (4, 1.8, 1.8), horn, (0, 0, 8 * s))
        b.box("head", (8.2 * s, 23.6, -12.4), (1.6, 3.8, 1.6), horn, (0, 0, -16 * s))
        b.box("head", (8.2 * s, 26.6, -12.8), (1.1, 3, 1.1), "#3a3029", (10, 0, 12 * s))
    b.bone("jaw", "head", (0, 13, -14.6))
    b.box("jaw", (0, 12, -16), (4, 1.2, 3.4), dark)
    b.box("jaw", (0, 9.8, -15.4), (2, 3.6, 1.4), light)
    legs4(b, 3.8, -5.4, 6.8, 11, (7.4, (4, 7.6, 4.4), dark, 0), (2.4, (3, 3, 3.4), light, 0), (0.8, (3.4, 1.6, 3.8), "#17100c", 0.2))
    b.action("walk", 28, trot(28, 22, body={"y": wave(28, 0.4, 0.125, 2), "rz": wave(28, 2)}, head={"rx": wave(28, 4, 0, 2)}, tail={"rz": wave(28, 10)}))
    b.action("idle", 90, {
        "body": {"y": wave(90, 0.15, 0, 2)}, "head": {"rx": [(0, 0), (30, -8), (60, -8), (90, 0)]},
        "jaw": {"rx": [(0, 0)] + [(6 + i * 6, -14 if i % 2 == 0 else 0) for i in range(12)] + [(90, 0)], "x": wave(90, 0.5, 0, 6)},
        "tail": {"rz": [(0, 0), (50, 0), (56, 34), (64, -34), (72, 26), (80, 0), (90, 0)]}})
    b.export()


def cave_snail():
    b = Build("cave_snail")
    skin, dark, shell, band, glow = "#9fae8c", "#7d8c6d", "#5a4a86", "#7d69b3", "#7dffd6"
    b.bone("body", "root", (0, 0, 0))
    b.box("body", (0, 1.4, 0), (6.4, 2.8, 18), skin)
    b.box("body", (0, 0.4, 0.6), (7.8, 0.8, 19), dark)
    b.box("body", (0, 1, 10.4), (4, 1.6, 3.6), skin)
    b.box("body", (0, 3.4, -6.4), (5.6, 3, 5), skin)
    b.bone("shell", "body", (0, 3, 2))
    for w, r, c in ((6.4, 12.4, shell), (7.6, 9.4, band), (8.6, 6.2, shell), (9.4, 3, glow)):      # a coil, wider in the middle
        b.box("shell", (0, 9, 2.4), (w, r, r * 0.72), c, glow=c == glow)
        b.box("shell", (0, 9, 2.4), (w - 0.1, r * 0.72, r), c, glow=c == glow)
    b.box("shell", (0, 5, -2.6), (6.8, 4.6, 3), band, (-20, 0, 0))
    for y, z in ((15.4, 2.4), (13.6, 7), (13.6, -2.2), (9, 8.8)):
        b.pair("shell", (2, y, z), (1.2, 1.2, 1.2), glow, glow=True)
    b.bone("head", "body", (0, 4, -7.6))
    b.box("head", (0, 5, -9.4), (5.2, 4.6, 4.4), skin)
    b.box("head", (0, 3.6, -11.8), (3.4, 1.4, 0.8), dark)
    b.pair("head", (2, 3, -12), (0.8, 0.8, 1.8), dark, (-12, 0, 0))
    for s, n in ((1, "l"), (-1, "r")):
        b.bone("stalk_" + n, "head", (1.5 * s, 7, -10.4))
        b.box("stalk_" + n, (1.7 * s, 9.6, -10.8), (0.9, 5.4, 0.9), skin, (-6, 0, -6 * s))
        b.box("stalk_" + n, (2 * s, 12.8, -11.1), (1.9, 1.9, 1.9), "#f0f4e6")
        b.box("stalk_" + n, (2 * s, 12.8, -12.1), (0.9, 1.1, 0.3), "#12100f")
    b.action("walk", 40, {
        "body": {"z": wave(40, 0.7), "y": wave(40, 0.1, 0.25, 1, 0.1)}, "shell": {"rz": wave(40, 5), "rx": wave(40, 4, 0.25)},
        "head": {"rx": wave(40, 5, 0.2)}, "stalk_l": {"rx": wave(40, 9)}, "stalk_r": {"rx": wave(40, 9, 0.3)}})
    b.action("idle", 100, {
        "shell": {"y": wave(100, 0.15, 0, 2)}, "head": {"ry": wave(100, 10)},
        "stalk_l": {"rz": wave(100, 10), "rx": wave(100, 12, 0.2, 2)}, "stalk_r": {"rz": wave(100, 10, 0.4), "rx": wave(100, 12, 0.6, 2)}})
    b.export()


def flyer(name, wings, edge, spots, fuzz, glow):
    """A butterfly or a moth, flapping whatever it does. Bigger than life, so it can be seen."""
    b = Build(name)
    b.bone("body", "root", (0, 5, 0))
    b.box("body", (0, 5, 0), (1.5, 1.6, 3.4), fuzz)
    b.box("body", (0, 4.7, 3.4), (1.1, 1.2, 4), edge, (-8, 0, 0))
    b.bone("head", "body", (0, 5.2, -1.6))
    b.box("head", (0, 5.4, -2.4), (1.6, 1.6, 1.5), fuzz)
    b.pair("head", (0.75, 5.7, -2.9), (0.6, 0.8, 0.7), "#120f14" if not glow else spots, glow=glow)
    for s in (1, -1):
        b.box("head", (0.7 * s, 7.4, -3.8), (0.25, 3.4, 0.25), edge, (-40, 0, -14 * s))
        b.box("head", (1.1 * s, 8.7, -4.9), (0.6, 0.7, 0.6), spots, glow=glow)
    for s, n in ((1, "l"), (-1, "r")):
        b.bone("wing_" + n, "body", (0.6 * s, 5.6, 0))
        for x, z, w, d, c in ((4, -2.2, 6.4, 5.4, wings), (7.2, -3.4, 2.6, 5.4, edge), (4, -5.1, 5, 0.8, edge), (3.2, 2.6, 4.8, 4.6, wings), (5.8, 3, 1.2, 3.8, edge), (3.2, 5.2, 4, 1, edge)):
            b.box("wing_" + n, (x * s, 5.6 + (c == edge) * 0.03, z), (w, 0.3, d), c)
        for x, z, r in ((4.4, -2.6, 1.7), (7.3, -4.4, 0.8), (7.3, -2.6, 0.8), (3.4, 2.8, 1.4)):
            b.box("wing_" + n, (x * s, 5.6, z), (r, 0.45, r), spots, glow=glow)
    flap = {"wing_l": {"rz": wave(60, 52, 0, 12, 12)}, "wing_r": {"rz": wave(60, -52, 0, 12, -12)}, "body": {"y": wave(60, 0.6, 0.5, 12), "rx": wave(60, 6, 0, 2, 8)}}
    b.action("walk", 60, flap)
    b.action("idle", 60, flap)
    b.export()


def butterfly():
    flyer("butterfly", "#6a5ae0", "#1d1838", "#ffd45e", "#2c2440", False)


def glow_moth():
    flyer("glow_moth", "#3e5f6e", "#22363f", "#7dffe0", "#d9e4d8", True)


# ---------------------------------------------------------------- monsters

def cave_troll():
    b = Build("cave_troll")
    skin, dark, light, cloth, bone = "#6f7a6a", "#4f584c", "#8d9886", "#5b4028", "#e4dac2"
    b.bone("body", "root", (0, 15, 0))
    b.box("body", (0, 17, 0), (12, 6, 8.4), dark)
    b.box("body", (0, 24, -0.6), (15, 11, 10), skin)
    b.box("body", (0, 21.4, -5.4), (10, 7, 2), light)                  # belly
    b.box("body", (0, 31.6, 1), (17, 5.4, 9), skin, (-10, 0, 0))
    b.pair("body", (4, 28.4, -5.4), (6, 3.6, 1.4), light)
    for x, y, z, r in ((-5, 34.6, 2, 3), (3, 35, 3, 4), (6.4, 33.6, 0.6, 2.6), (-1.4, 34.8, 4.4, 2.4)):     # stones and moss grown into the back
        b.box("body", (x, y, z), (r, r * 0.7, r), "#77797c", (10, 20, 12))
        b.box("body", (x + 0.4, y + r * 0.38, z), (r * 0.7, 0.5, r * 0.7), "#5d8a3c", (10, 20, 12))
    b.box("body", (0, 14.6, 0), (12.8, 2.4, 9), cloth)
    for x in (-4, 0, 4):
        b.box("body", (x, 11.2, -4.4), (3.6, 5.4 - abs(x) * 0.3, 0.6), cloth, (4, 0, x))
        b.box("body", (x, 11.4, 4.4), (3.6, 5, 0.6), cloth)
    b.box("body", (0, 14.6, -4.9), (2.8, 2.8, 1), bone)                 # a skull for a buckle
    b.pair("body", (0.7, 14.9, -5.5), (0.7, 0.8, 0.2), "#15110e")
    b.bone("head", "body", (0, 31.6, -4.6))
    b.box("head", (0, 33.4, -7.6), (8.6, 8, 7.4), skin)
    b.box("head", (0, 37.4, -7.2), (6.6, 1.2, 5.6), dark)
    b.box("head", (0, 35, -11.6), (8, 1.6, 1.2), dark)                   # brow
    b.pair("head", (2.2, 33.5, -11.5), (1.5, 1.2, 0.3), "#ffb52e", glow=True)
    b.box("head", (0, 32, -12.4), (3, 3.4, 2.6), light)
    b.pair("head", (0.8, 30.9, -13.7), (0.7, 0.7, 0.2), "#1b1a17")
    b.pair("head", (5.6, 34.4, -6.8), (3.4, 2.4, 1), light, (0, 25, 16))
    b.pair("head", (3, 38.8, -8), (1.5, 3, 1.5), bone, (0, 0, -14))
    b.bone("jaw", "head", (0, 30.6, -6))
    b.box("jaw", (0, 29.4, -9), (8, 2.4, 6.4), dark)
    b.pair("jaw", (2.9, 31.6, -11.7), (1.1, 3, 1.1), bone)
    b.pair("jaw", (1, 30.8, -11.8), (0.9, 1.2, 0.8), bone)
    for s, n in ((1, "l"), (-1, "r")):
        b.bone("arm_" + n, "body", (9 * s, 31.6, 0))
        b.box("arm_" + n, (10.6 * s, 31, 0), (5.6, 6, 6.6), skin)
        b.box("arm_" + n, (11 * s, 25, 0), (4.6, 7.4, 5.2), skin)
        b.box("arm_" + n, (11 * s, 17.4, -0.6), (5.6, 8.4, 6), light)
        b.box("arm_" + n, (11 * s, 20.6, -0.6), (6, 1.4, 6.4), cloth)
        b.box("arm_" + n, (11 * s, 11.6, -1), (5.4, 4, 6), dark)
        b.bone("leg_" + n, "root", (3.8 * s, 14.6, 0))
        b.box("leg_" + n, (3.8 * s, 10.6, 0), (5.8, 8, 6.4), skin)
        b.box("leg_" + n, (3.8 * s, 4.6, 0), (5, 5.6, 5.6), dark)
        b.box("leg_" + n, (3.8 * s, 1.2, -1.2), (6, 2.4, 8), dark)
        for t in (-1.9, 0, 1.9):
            b.box("leg_" + n, (3.8 * s + t, 0.8, -5.4), (1.3, 1.2, 0.8), bone)
    # a club cut from a dripstone, held up by its thin end
    b.box("arm_r", (-11, 11.4, -4.6), (1.8, 1.8, 6), "#7a5a48")
    b.box("arm_r", (-11, 11.4, -10.4), (3, 3, 6.4), "#8c6a55")
    b.box("arm_r", (-11, 11.4, -16.4), (4.4, 4.4, 6.4), "#9b7863")
    for x, y in ((2.4, 0), (-2.4, 0), (0, 2.4), (0, -2.4)):
        b.box("arm_r", (-11 + x, 11.4 + y, -17), (1.4, 1.4, 1.4), bone, (0, 0, 45))
    b.action("walk", 32, {
        "leg_l": {"rx": wave(32, 28)}, "leg_r": {"rx": wave(32, -28)}, "arm_l": {"rx": wave(32, -24), "rz": wave(32, 3, 0, 1, 5)}, "arm_r": {"rx": wave(32, 14, 0, 1, 14), "rz": wave(32, 3, 0, 1, -5)},
        "body": {"y": wave(32, 0.6, 0.125, 2), "rz": wave(32, 5), "ry": wave(32, 5, 0.25)}, "head": {"rz": wave(32, -4)}})
    b.action("idle", 90, {
        "body": {"y": wave(90, 0.3, 0, 2), "rx": wave(90, 1.5, 0, 2)}, "head": {"ry": [(0, 0), (20, 20), (40, 20), (54, -20), (74, -20), (90, 0)]},
        "arm_l": {"rx": wave(90, 4), "rz": wave(90, 2, 0, 1, 5)}, "arm_r": {"rx": wave(90, 4, 0.3, 1, 12), "rz": wave(90, 2, 0, 1, -5)}, "jaw": {"rx": wave(90, 5, 0, 2, -6)}})
    b.action("attack", 16, {
        "arm_r": {"rx": [(0, 12), (6, 170), (9, 30), (12, 20), (15, 12)]}, "arm_l": {"rx": [(0, 0), (6, 60), (9, -20), (15, 0)], "rz": [(0, 5), (6, 30), (15, 5)]},
        "body": {"rx": [(0, 0), (6, 14), (9, -26), (12, -20), (15, 0)]}, "head": {"rx": [(0, 0), (6, -8), (9, 18), (15, 0)]}, "jaw": {"rx": [(0, -4), (5, -34), (10, -30), (15, -4)]}})
    b.export()


def lost_miner():
    b = Build("lost_miner")
    skin, dark, shirt, trousers, metal = "#8fa08a", "#6a7a66", "#8a4a34", "#3a4358", "#8b9097"
    b.bone("body", "root", (0, 12, 0))
    b.box("body", (0, 18, 0), (8, 12, 4), shirt)
    b.box("body", (0, 15, -0.1), (8.3, 6, 4.4), trousers)
    b.pair("body", (2.6, 21, -0.1), (1.4, 6.4, 4.5), trousers)            # braces
    b.pair("body", (2.6, 18.6, -2.4), (1, 1, 0.3), "#d3a941")
    b.box("body", (1.6, 21.4, -2.1), (2.6, 2.4, 0.3), dark)               # a torn shirt
    for y in (20.8, 21.9):
        b.box("body", (1.6, y, -2.3), (2.4, 0.5, 0.3), "#e2dcc8")
    b.box("body", (0, 12.4, 0), (8.6, 1.2, 4.7), "#4a3320")
    b.box("body", (0, 18.6, 3.4), (7, 8, 3), "#6b5434")                   # his pack, with a roll on top
    b.box("body", (0, 23.4, 3.6), (8.6, 2.4, 2.4), "#a8906a")
    b.pair("body", (2, 16.4, 5), (2, 2.4, 0.5), "#54401f")
    b.bone("head", "body", (0, 24, 0))
    b.box("head", (0, 28, 0), (8, 8, 8), skin)
    b.box("head", (0, 25, -4.2), (6.4, 2.6, 0.8), "#b9b4a4")               # beard
    b.box("head", (0, 23.2, -4), (4.6, 1.6, 0.8), "#a49f8f")
    b.pair("head", (1.9, 28.4, -4.05), (1.8, 1.4, 0.3), "#171a16")
    b.pair("head", (1.9, 28.4, -4.22), (0.8, 0.7, 0.2), "#c9ff6a", glow=True)
    b.box("head", (0, 27.2, -4.4), (1.4, 1.8, 1), dark)
    b.box("head", (-2.6, 26.6, -4.1), (1.6, 0.5, 0.2), "#5b2f2a")
    b.box("head", (0, 31.4, 0), (9.2, 1.6, 9.2), "#d49b2c")                # helmet with a lamp
    b.box("head", (0, 33, 0), (7.8, 2, 7.8), "#e0aa38")
    b.box("head", (0, 34.2, 0), (2, 0.9, 7), "#c08a22")
    b.box("head", (0, 30.9, -5.2), (7, 0.7, 1.8), "#c08a22")
    b.box("head", (0, 32.9, -4.6), (2.8, 2.8, 1.4), metal)
    b.box("head", (0, 32.9, -5.5), (2, 2, 0.6), "#fff3b0", glow=True)
    for s, n in ((1, "l"), (-1, "r")):
        b.bone("arm_" + n, "body", (5 * s, 22.4, 0))
        b.box("arm_" + n, (6 * s, 20.6, 0), (3.9, 7, 4.1), shirt)
        b.box("arm_" + n, (6 * s, 14.8, 0), (3.6, 5.4, 3.8), skin)
        b.box("arm_" + n, (6 * s, 17, 0), (4.1, 0.8, 4.3), "#6d3826")
        b.bone("leg_" + n, "root", (2.05 * s, 12, 0))
        b.box("leg_" + n, (2.05 * s, 7.8, 0), (3.9, 8.4, 4), trousers)
        b.box("leg_" + n, (2.05 * s, 1.9, -0.3), (4.2, 3.8, 5), "#33241a")
    b.box("leg_l", (2.05, 7, -2.1), (2, 2, 0.3), "#6b7690")
    # the pickaxe he still swings
    b.box("arm_r", (-6, 13, -5.4), (1, 1, 13), "#7a5630")
    b.box("arm_r", (-6, 13, -11.4), (1.4, 2.2, 2), metal)
    b.box("arm_r", (-6, 15.4, -11), (1.1, 4, 1.5), metal, (-12, 0, 0))
    b.box("arm_r", (-6, 10.6, -11), (1.1, 4, 1.5), metal, (12, 0, 0))
    b.box("arm_r", (-6, 18, -10.2), (0.8, 1.8, 1), "#b9bec4", (-24, 0, 0))
    b.box("arm_r", (-6, 8, -10.2), (0.8, 1.8, 1), "#b9bec4", (24, 0, 0))
    # a lantern in the other hand
    b.box("arm_l", (6, 11.4, -1.6), (0.5, 1.6, 0.5), metal)
    b.box("arm_l", (6, 8.4, -1.6), (3, 0.7, 3), metal)
    b.box("arm_l", (6, 6.6, -1.6), (2.4, 3, 2.4), "#ffc85a", glow=True)
    b.box("arm_l", (6, 4.8, -1.6), (3, 0.7, 3), metal)
    b.action("walk", 28, {  # one leg drags
        "leg_l": {"rx": wave(28, 32)}, "leg_r": {"rx": wave(28, -20, 0, 1, -6)}, "arm_l": {"rx": wave(28, -18, 0, 1, 10)}, "arm_r": {"rx": wave(28, 12, 0, 1, 24)},
        "body": {"rz": wave(28, 5), "y": wave(28, 0.4, 0.125, 2), "rx": wave(28, 2, 0, 1, -6)}, "head": {"rz": wave(28, -7, 0.1), "rx": wave(28, 3, 0, 2)}})
    b.action("idle", 100, {
        "body": {"rx": wave(100, 2, 0, 2, -5)}, "head": {"rz": [(0, 6), (40, 6), (46, -10), (50, 4), (54, 6), (100, 6)], "ry": wave(100, 14)},
        "arm_l": {"rx": wave(100, 5, 0, 1, 24)}, "arm_r": {"rx": wave(100, 3, 0.4, 1, 12)}})
    b.action("attack", 12, {
        "arm_r": {"rx": [(0, 14), (4, 165), (7, 34), (11, 14)], "rz": [(0, 0), (4, -10), (7, 12), (11, 0)]}, "arm_l": {"rx": [(0, 20), (5, 50), (11, 20)]},
        "body": {"rx": [(0, -4), (4, 10), (7, -20), (11, -4)], "ry": [(0, 0), (4, -16), (7, 14), (11, 0)]}})
    b.export()


def crystal_crawler():
    b = Build("crystal_crawler")
    shell, dark, stone, gem, pale = "#4a4358", "#332d40", "#6d6580", "#b06cff", "#e4c8ff"
    b.bone("body", "root", (0, 7, 0))
    b.box("body", (0, 7.6, -1), (8, 4.6, 8), shell)
    b.box("body", (0, 9, 7), (11, 7.4, 10), shell)
    b.box("body", (0, 13, 7), (8.4, 1.4, 7.6), stone)
    b.box("body", (0, 5, 7), (8, 1, 8), dark)
    b.box("body", (0, 9, 12.6), (7, 5, 1.8), dark)
    for x, y, z, h, w, tx, tz in ((0, 17.6, 7, 9, 2.6, -14, 0), (3, 16, 5, 6.4, 2, 6, -26), (-3.2, 16.4, 6, 7, 2.2, 4, 28), (1.6, 15.8, 10.4, 6.4, 2, -38, -12), (-2.4, 15.2, 10.8, 5, 1.7, -40, 20), (5, 13, 8, 4.4, 1.6, 0, -56), (-5, 13, 8.4, 4.4, 1.6, 0, 56), (0.4, 14.6, 3, 4, 1.6, 26, 0)):
        b.box("body", (x, y, z), (w, h, w), gem, (tx, 0, tz), glow=True)
        a, c = math.radians(tx), math.radians(tz)                        # a pale tip on every crystal
        up = (-math.sin(c) * math.cos(a), math.cos(c) * math.cos(a), math.sin(a))
        b.box("body", tuple(p + u * (h / 2 + w * 0.2) for p, u in zip((x, y, z), up)), (w * 0.6, w * 0.7, w * 0.6), pale, (tx, 0, tz), glow=True)
    b.bone("head", "body", (0, 7.6, -5))
    b.box("head", (0, 7.6, -7.6), (6.4, 5, 5.4), shell)
    b.box("head", (0, 10.4, -7.4), (4.8, 0.9, 4.2), stone)
    for x, y, r in ((1.1, 8.4, 1.2), (2.5, 9.2, 0.9), (2.6, 7.6, 0.7)):
        b.pair("head", (x, y, -10.4), (r, r, 0.4), "#ff5fd2", glow=True)
    b.pair("head", (1.2, 12, -7), (1, 2.6, 1), gem, (-10, 0, -14), glow=True)
    for s, n in ((1, "l"), (-1, "r")):
        b.bone("fang_" + n, "head", (1.5 * s, 5.8, -10))
        b.box("fang_" + n, (1.5 * s, 4.8, -10.8), (1.1, 2.8, 1.3), dark, (-14, 0, 0))
        b.box("fang_" + n, (1.4 * s, 3.2, -11), (0.7, 1.4, 0.7), pale, (6, 0, 0))
        for i, (z, yaw) in enumerate(((-3.6, 34), (-1.4, 12), (0.8, -12), (3, -34))):
            leg = f"leg_{n}{i}"
            b.bone(leg, "root", (3.6 * s, 7, z))
            a = math.radians(yaw)
            at = lambda out, y: ((3.6 + out * math.cos(a)) * s, y, z - out * math.sin(a))
            b.box(leg, at(3.4, 9.2), (8, 1.6, 1.6), shell, (0, yaw * s, 32 * s))
            b.box(leg, at(6.8, 11.4), (2, 2, 2), gem, (0, yaw * s, 45 * s), glow=True)
            b.box(leg, at(9.2, 5.8), (1.4, 12, 1.4), dark, (0, yaw * s, 20 * s))
    crawl = {}
    for i in range(4):
        for s, n in ((1, "l"), (-1, "r")):
            phase = (i % 2) * 0.5 + (s < 0) * 0.5
            crawl[f"leg_{n}{i}"] = {"ry": wave(16, 18, phase), "rz": wave(16, 9 * s, phase + 0.25)}
    b.action("walk", 16, crawl | {"body": {"y": wave(16, 0.3, 0, 2), "rz": wave(16, 2)}, "head": {"ry": wave(16, 4)}})
    b.action("idle", 80, {
        "body": {"y": wave(80, 0.4, 0, 2)}, "head": {"ry": [(0, 0), (30, 0), (34, 18), (50, 18), (54, -14), (70, -14), (80, 0)]},
        "fang_l": {"rz": wave(80, 10, 0, 4)}, "fang_r": {"rz": wave(80, -10, 0, 4)}, "leg_l0": {"rz": [(0, 0), (56, 0), (60, 18), (64, 0), (68, 18), (72, 0), (80, 0)]}})
    b.action("attack", 12, {
        "body": {"rx": [(0, 0), (4, 22), (7, -10), (11, 0)], "z": [(0, 0), (4, 2), (7, -5), (11, 0)]}, "head": {"rx": [(0, 0), (4, 16), (7, -14), (11, 0)]},
        "leg_l0": {"rz": [(0, 0), (4, 60), (7, 0), (11, 0)]}, "leg_r0": {"rz": [(0, 0), (4, -60), (7, 0), (11, 0)]},
        "fang_l": {"rz": [(0, 0), (4, 34), (7, -10), (11, 0)]}, "fang_r": {"rz": [(0, 0), (4, -34), (7, 10), (11, 0)]}})
    b.export()


def frost_ghoul():
    b = Build("frost_ghoul")
    ice, deep, pale, rag, glow = "#8fc3e6", "#5f97c4", "#d8effa", "#4a5a72", "#7ff4ff"
    b.bone("body", "root", (0, 15, 0))
    b.box("body", (0, 17, 0.4), (6, 5, 3.6), deep)
    b.box("body", (0, 23, -0.6), (9, 8, 5.4), ice, (-12, 0, 0))
    b.box("body", (0, 23.4, -2.2), (3, 4, 3), glow, (-12, 0, 0), glow=True)      # a cold heart behind the ribs
    for y in (20.8, 22.8, 24.8):
        b.pair("body", (2.9, y, -3.6 - (y - 20) * 0.12), (3.2, 0.9, 0.8), pale, (0, 0, 8))
    b.box("body", (0, 27, 1), (11, 2.6, 5.4), rag)
    for i, x in enumerate((-4.4, -2, 0.6, 3, 4.8)):                                # a torn cloak
        h = 13 + i * 5 % 7
        b.box("body", (x, 27 - h / 2, 3.6), (2.5, h, 0.7), rag if i % 2 else "#3b495e", (-4, 0, x * 0.6))
    for x, y, tz in ((3.6, 30, -18), (5.4, 29.4, -34), (-3.4, 30.4, 14), (-5.4, 29.4, 34)):
        b.box("body", (x, y, 1.6), (1.3, 5, 1.3), pale, (-14, 0, tz))
    b.box("body", (0, 14.4, 0), (6.6, 1.6, 4.2), rag)
    for x in (-2, 0, 2):
        b.box("body", (x, 11.4, -2), (1.9, 5 - abs(x) * 0.5, 0.5), "#3b495e", (3, 0, 0))
    b.bone("head", "body", (0, 28, -2))
    b.box("head", (0, 31.4, -3.4), (6.4, 6.8, 6.4), ice)
    b.box("head", (0, 35.2, -2.8), (5, 1.2, 5), pale)
    b.pair("head", (1.6, 31.8, -6.7), (1.9, 1.9, 0.3), "#16283a")
    b.pair("head", (1.6, 31.8, -6.9), (1, 1, 0.3), glow, glow=True)
    b.box("head", (0, 30, -6.8), (1, 1.2, 0.3), "#16283a")
    for i, (x, h) in enumerate(((-2.6, 4), (-1, 5.6), (0.8, 6.4), (2.6, 4.6))):      # a crown of icicles
        b.box("head", (x, 35.6 + h / 2, -3 + i % 2 * 2), (1.2, h, 1.2), pale, (-6, 0, -x * 5))
    b.bone("jaw", "head", (0, 28.8, -2))
    b.box("jaw", (0, 27.6, -4.2), (5.2, 1.8, 5), deep)
    for x in (-1.8, -0.6, 0.6, 1.8):
        b.box("jaw", (x, 28.8, -6.4), (0.7, 1.2, 0.5), pale)
        b.box("head", (x, 28.2, -6.5), (0.7, 1.4, 0.5), pale)
    b.pair("jaw", (1.4, 25.8, -5.4), (0.8, 2.6, 0.8), pale)
    for s, n in ((1, "l"), (-1, "r")):
        b.bone("arm_" + n, "body", (5.6 * s, 26.4, -0.4))
        b.box("arm_" + n, (6.4 * s, 22, -0.4), (2.4, 9.4, 2.4), ice)
        b.box("arm_" + n, (6.4 * s, 17.2, -0.4), (2.9, 1.8, 2.9), pale)
        b.box("arm_" + n, (6.4 * s, 12.6, -0.6), (2, 8.6, 2.2), deep)
        for t in (-1.1, 0, 1.1):
            b.box("arm_" + n, (6.4 * s + t, 6.6, -1.2), (0.7, 4.6, 0.8), pale, (10, 0, t * 6))
        b.bone("leg_" + n, "root", (2 * s, 15, 0.4))
        b.box("leg_" + n, (2 * s, 11, 0.4), (2.6, 8, 2.8), ice)
        b.box("leg_" + n, (2 * s, 4, 0.6), (2, 7, 2.2), deep)
        b.box("leg_" + n, (2 * s, 0.6, -0.8), (2.8, 1.2, 5), pale)
    b.action("walk", 24, {
        "leg_l": {"rx": wave(24, 34)}, "leg_r": {"rx": wave(24, -34)}, "arm_l": {"rx": wave(24, -14, 0, 1, 42), "rz": wave(24, 4, 0, 1, 6)}, "arm_r": {"rx": wave(24, 14, 0, 1, 42), "rz": wave(24, 4, 0, 1, -6)},
        "body": {"y": wave(24, 0.5, 0.125, 2), "rx": wave(24, 3, 0, 2, -10)}, "head": {"rx": wave(24, 4, 0.2, 2, 10), "rz": wave(24, 5)}})
    b.action("idle", 80, {
        "body": {"y": wave(80, 0.4), "rx": wave(80, 3, 0.25, 1, -5)}, "head": {"rz": [(0, 0), (30, 0), (33, 24), (52, 24), (55, 0), (80, 0)]},
        "arm_l": {"rx": wave(80, 6, 0, 1, 14), "rz": wave(80, 3, 0, 1, 6)}, "arm_r": {"rx": wave(80, 6, 0.5, 1, 14), "rz": wave(80, 3, 0, 1, -6)}, "jaw": {"rx": wave(80, 8, 0, 2, -9)}})
    b.action("attack", 12, {
        "arm_l": {"rx": [(0, 30), (4, 150), (7, 40), (11, 30)], "rz": [(0, 6), (4, 24), (7, -16), (11, 6)]}, "arm_r": {"rx": [(0, 30), (5, 150), (8, 40), (11, 30)], "rz": [(0, -6), (5, -24), (8, 16), (11, -6)]},
        "body": {"rx": [(0, -5), (4, 10), (8, -26), (11, -5)]}, "jaw": {"rx": [(0, -8), (4, -46), (8, -30), (11, -8)]}})
    b.export()


def ember_golem():
    b = Build("ember_golem")
    rock, dark, ash, lava, hot = "#3a3436", "#262224", "#575052", "#ff7a1a", "#ffd25a"
    b.bone("body", "root", (0, 12, 0))
    b.box("body", (0, 15, 0), (8, 5, 6), lava, glow=True)                        # molten inside, plates of rock outside
    b.box("body", (0, 23, 0), (13, 11, 8), lava, glow=True)
    b.pair("body", (3.7, 25.6, -3.4), (6.4, 6, 2.6), rock, (0, 0, 3))
    b.pair("body", (3.5, 19.6, -3.4), (6, 4.6, 2.4), dark, (0, 0, -4))
    b.pair("body", (3.7, 25, 3.4), (6.6, 7, 2.6), rock)
    b.pair("body", (3.4, 19, 3.4), (6, 4, 2.4), ash)
    b.pair("body", (6.4, 22.6, 0), (1.8, 9, 5.6), dark)
    b.pair("body", (3.4, 14.6, 0), (4, 4, 6.8), rock)
    b.box("body", (0, 29, 0.6), (11, 2.2, 7), ash)
    for x, z, h in ((-4, 2.4, 5), (-1, 3, 7), (2.6, 2.6, 5.6), (5, 1.6, 3.6)):           # chimneys on the back
        b.box("body", (x, 29.6 + h / 2, z), (2.6, h, 2.6), dark, (-12, 0, -x * 2))
        b.box("body", (x + x * 0.05, 30 + h, z + h * 0.12), (1.5, 0.8, 1.5), hot, (-12, 0, -x * 2), glow=True)
    b.bone("head", "body", (0, 28.6, -3))
    b.box("head", (0, 30.6, -4.8), (6.4, 6, 5.4), rock)
    b.box("head", (0, 34, -4.4), (5, 1.4, 4), ash)
    b.pair("head", (1.6, 31.4, -7.6), (1.7, 1.1, 0.4), hot, (0, 0, -14), glow=True)
    b.pair("head", (3, 34.6, -5), (1.6, 3.4, 1.6), dark, (0, 0, -22))
    b.bone("jaw", "head", (0, 28.2, -3))
    b.box("jaw", (0, 28.2, -5), (5, 0.8, 4.6), lava, glow=True)
    b.box("jaw", (0, 27, -5.2), (6, 1.8, 5.2), dark)
    for s, n in ((1, "l"), (-1, "r")):
        b.bone("arm_" + n, "body", (7.4 * s, 27, 0))
        b.box("arm_" + n, (9.4 * s, 27.4, 0), (5.4, 5.4, 6), rock, (0, 0, -8 * s))
        b.box("arm_" + n, (9.6 * s, 22, 0), (2.8, 6, 3), lava, glow=True)
        b.box("arm_" + n, (9.8 * s, 15.6, -0.4), (6, 8.4, 6.6), rock)
        b.box("arm_" + n, (9.8 * s, 15.4, -3.9), (1, 6, 0.4), hot, glow=True)
        b.box("arm_" + n, (9.8 * s, 9.8, -0.4), (5, 3.6, 5.6), dark)
        b.box("arm_" + n, (9.8 * s, 8, -0.4), (3.4, 0.6, 4), lava, glow=True)
        b.bone("leg_" + n, "root", (3.4 * s, 12, 0))
        b.box("leg_" + n, (3.4 * s, 9.6, 0), (3, 5, 3), lava, glow=True)
        b.box("leg_" + n, (3.4 * s, 10.6, 0), (4.8, 3.4, 5), dark)
        b.box("leg_" + n, (3.4 * s, 3.6, -0.4), (5.4, 7.2, 6.4), rock)
        b.box("leg_" + n, (3.4 * s, 3.6, -3.7), (0.8, 5, 0.3), hot, glow=True)
    b.action("walk", 32, {
        "leg_l": {"rx": wave(32, 24)}, "leg_r": {"rx": wave(32, -24)}, "arm_l": {"rx": wave(32, -22), "rz": wave(32, 2, 0, 1, 4)}, "arm_r": {"rx": wave(32, 22), "rz": wave(32, 2, 0, 1, -4)},
        "body": {"y": wave(32, 0.7, 0.125, 2), "rz": wave(32, 4)}, "head": {"rz": wave(32, -3)}})
    b.action("idle", 70, {
        "body": {"y": wave(70, 0.35)}, "head": {"ry": wave(70, 14)}, "jaw": {"rx": wave(70, 6, 0, 2, -8)},
        "arm_l": {"rz": wave(70, 3, 0, 1, 6)}, "arm_r": {"rz": wave(70, -3, 0, 1, -6)}})
    b.action("attack", 16, {
        "arm_l": {"rx": [(0, 0), (6, 172), (9, 40), (12, 30), (15, 0)]}, "arm_r": {"rx": [(0, 0), (6, 172), (9, 40), (12, 30), (15, 0)]},
        "body": {"rx": [(0, 0), (6, 14), (9, -30), (12, -24), (15, 0)], "y": [(0, 0), (6, 1.5), (9, -1), (15, 0)]}, "jaw": {"rx": [(0, -6), (6, -44), (15, -6)]}})
    b.export()


def spore_walker():
    b = Build("spore_walker")
    stem, dark, cap, spot, glow = "#d9cdb8", "#a99a82", "#a83a5e", "#f4dfe6", "#c8ff7a"
    b.bone("body", "root", (0, 9, 0))
    b.box("body", (0, 14, 0), (7.6, 11, 6.6), stem)
    b.box("body", (0, 10, 0), (8.6, 4, 7.6), dark)
    for i, x in enumerate((-3, -1, 1, 3)):
        b.box("body", (x, 14, -3.5), (0.6, 9 - i % 2 * 3, 0.3), dark)
        b.box("body", (x, 14, 3.5), (0.6, 7 + i % 2 * 2, 0.3), dark)
    b.box("body", (0, 18.6, 0), (9.6, 1.2, 8.6), "#c4b59b")                      # the ring round the stem
    b.pair("body", (4.6, 17.6, 0), (0.7, 1.8, 7.6), "#c4b59b")
    for x, y, z in ((4.2, 13, 2), (-4.2, 11.6, -1.4)):                             # small ones growing on it
        b.box("body", (x, y, z), (1.6, 1.4, 1.4), stem)
        b.box("body", (x * 1.24, y + 1, z), (2.6, 1.2, 2.8), glow, glow=True)
    b.bone("head", "body", (0, 19.4, 0))
    b.box("head", (0, 21, 0), (6.6, 4, 6), stem)
    b.pair("head", (1.7, 21.4, -3.1), (1.5, 1.9, 0.3), "#1b1218")
    b.pair("head", (1.7, 21.2, -3.3), (0.8, 0.9, 0.2), glow, glow=True)
    b.box("head", (0, 19.6, -3.15), (3.4, 0.9, 0.3), "#1b1218")
    b.box("head", (0, 23.6, 0), (15, 1.4, 15), "#e6b9c6")                          # gills
    b.box("head", (0, 25.6, 0), (17, 3.4, 17), cap)
    b.box("head", (0, 28.4, 0), (14, 2.6, 14), cap)
    b.box("head", (0, 30.4, 0), (9.6, 1.8, 9.6), "#c04a70")
    for x, y, z, w, h, d in ((-4, 29.8, -3, 3, 0.8, 3), (4.4, 29.8, 2.4, 3.4, 0.8, 3.4), (0.6, 31.4, 0.4, 3, 0.6, 3), (3.6, 25.8, -8.6, 3, 2, 0.5), (-5, 25.8, -8.6, 2, 1.6, 0.5), (8.6, 25.8, 3, 0.5, 2, 3), (-8.6, 25.6, -1, 0.5, 2, 3), (-3, 25.8, 8.6, 3.4, 2, 0.5)):
        b.box("head", (x, y, z), (w, h, d), spot)
    for i in range(8):                                                               # spores hang from the brim
        a = math.pi * i / 4
        b.box("head", (6.6 * math.cos(a), 22.4 - i % 2, 6.6 * math.sin(a)), (0.7, 1.6, 0.7), glow, glow=True)
    for s, n in ((1, "l"), (-1, "r")):
        b.bone("arm_" + n, "body", (4 * s, 16.4, 0))
        b.box("arm_" + n, (5.2 * s, 13.6, 0), (2, 6.6, 2.2), stem)
        b.box("arm_" + n, (5.4 * s, 9, -0.4), (2.8, 4, 3), dark)
        for t in (-1, 0, 1):
            b.box("arm_" + n, (5.4 * s + t, 6.4, -1), (0.7, 2, 0.8), stem)
        b.bone("leg_" + n, "root", (2.3 * s, 9, 0))
        b.box("leg_" + n, (2.3 * s, 5.4, 0), (3.2, 7, 3.4), stem)
        b.box("leg_" + n, (2.3 * s, 1, -0.6), (4, 2, 5), dark)
    b.action("walk", 24, {
        "leg_l": {"rx": wave(24, 32)}, "leg_r": {"rx": wave(24, -32)}, "arm_l": {"rx": wave(24, -26), "rz": wave(24, 4, 0, 1, 10)}, "arm_r": {"rx": wave(24, 26), "rz": wave(24, 4, 0, 1, -10)},
        "body": {"rz": wave(24, 7), "y": wave(24, 0.5, 0.125, 2)}, "head": {"rz": wave(24, -9, 0.1), "y": wave(24, 0.4, 0.3, 2)}})
    b.action("idle", 80, {
        "body": {"rz": wave(80, 2.5)}, "head": {"rz": wave(80, 4, 0.2), "y": wave(80, 0.4, 0, 2)}, "arm_l": {"rz": wave(80, 6, 0, 1, 12)}, "arm_r": {"rz": wave(80, 6, 0.1, 1, -12)}})
    b.action("attack", 14, {  # butts with the cap, spores flying
        "head": {"rx": [(0, 0), (4, 24), (8, -62), (10, -56), (13, 0)], "z": [(0, 0), (8, -3), (13, 0)]}, "body": {"rx": [(0, 0), (4, 14), (8, -28), (13, 0)]},
        "arm_l": {"rx": [(0, 0), (5, -50), (8, 60), (13, 0)]}, "arm_r": {"rx": [(0, 0), (5, -50), (8, 60), (13, 0)]}})
    b.export()


def ash_hound():
    b = Build("ash_hound")
    coat, dark, bone, ember, hot = "#2f2b2d", "#1e1b1d", "#8f8780", "#ff6a1f", "#ffd25a"
    b.bone("body", "root", (0, 11, 0))
    b.box("body", (0, 14.6, -3.6), (7.4, 7.6, 8), coat)
    b.box("body", (0, 14, 4), (5.6, 5.6, 9), coat)
    for i in range(4):                                                    # embers between the ribs
        b.pair("body", (2.95, 13.8, 0.8 + i * 1.9), (0.4, 4, 0.7), ember, glow=True)
        b.pair("body", (3.1, 13.8, 1.75 + i * 1.9), (0.7, 4.6, 0.9), bone)
    for i in range(7):                                                    # spines along the back
        h = 4.4 - abs(i - 2) * 0.55
        b.box("body", (0, 18.4 + h / 3 - max(0, i - 2) * 0.35, -6 + i * 2.3), (1, h, 1.4), dark if i % 2 else bone, (-28, 0, 0))
    b.box("body", (0, 10.6, -3.6), (5, 0.8, 6), bone)
    b.bone("tail", "body", (0, 16, 8.4))
    b.box("tail", (0, 16.6, 11), (1.6, 1.6, 6), dark, (-16, 0, 0))
    b.box("tail", (0, 18.6, 15), (1.2, 1.2, 5), dark, (-28, 0, 0))
    b.box("tail", (0, 20, 17.4), (1.8, 1.8, 2.2), ember, (-30, 0, 0), glow=True)
    b.box("tail", (0, 21, 18.8), (1, 1, 1.4), hot, (-30, 0, 0), glow=True)
    b.bone("head", "body", (0, 17, -7))
    b.box("head", (0, 17.4, -8.6), (5, 5.4, 4.4), coat, (-14, 0, 0))
    b.box("head", (0, 19.4, -12), (6, 5.4, 5), coat)
    b.box("head", (0, 18.8, -16.4), (3.6, 2.8, 5), dark)
    b.box("head", (0, 20.4, -15.8), (2, 0.8, 4), bone)
    b.box("head", (0, 19.6, -19), (1.8, 1.2, 0.6), "#0c0a0a")
    b.pair("head", (1.9, 20.4, -14.6), (1.4, 0.9, 0.4), hot, (0, 0, -16), glow=True)
    b.pair("head", (2.2, 23.4, -10.8), (1.6, 3.6, 1.2), dark, (10, 0, -10))
    for z in (-15, -16.6, -18.2):
        b.pair("head", (1.5, 17.2, z), (0.5, 1.2, 0.6), "#efe6d2")
    b.bone("jaw", "head", (0, 17.4, -13.4))
    b.box("jaw", (0, 16.6, -16), (3, 1.1, 5), coat)
    b.box("jaw", (0, 17.3, -15.6), (1.8, 0.4, 4), ember, glow=True)
    b.pair("jaw", (1.2, 17.4, -17.8), (0.5, 1, 0.5), "#efe6d2")
    legs4(b, 2.6, -5, 6.6, 12, (9, (2.6, 6.6, 3.4), coat, 0), (4, (1.7, 5, 1.9), dark, 0), (0.7, (2.4, 1.4, 3.2), dark, 0.5))
    for n, s, z in (("leg_fl", 1, -5), ("leg_fr", -1, -5), ("leg_bl", 1, 6.6), ("leg_br", -1, 6.6)):
        b.box(n, (2.6 * s, 6.4, z), (2, 0.6, 2.2), ember, glow=True)
    b.action("walk", 16, trot(16, 40, body={"y": wave(16, 0.6, 0.125, 2), "rx": wave(16, 3, 0, 2)}, head={"rx": wave(16, 5, 0.2, 2)}, tail={"rz": wave(16, 12)}))
    b.action("idle", 70, {
        "body": {"y": wave(70, 0.2, 0, 3)}, "jaw": {"rx": wave(70, 7, 0, 5, -11)}, "tail": {"ry": wave(70, 18, 0, 2)},
        "head": {"ry": [(0, 0), (20, 0), (24, 24), (40, 24), (44, -16), (60, -16), (70, 0)]}})
    b.action("attack", 10, {
        "body": {"rx": [(0, 0), (3, 16), (6, -8), (9, 0)], "z": [(0, 0), (3, 1.5), (6, -4), (9, 0)]}, "head": {"rx": [(0, 0), (3, 22), (6, -16), (9, 0)], "rz": [(0, 0), (6, 18), (9, 0)]},
        "jaw": {"rx": [(0, -8), (3, -50), (6, 0), (9, -8)]}, "leg_fl": {"rx": [(0, 0), (4, 50), (9, 0)]}, "leg_fr": {"rx": [(0, 0), (4, 50), (9, 0)]}})
    b.export()


WILD = (grizzly_bear, moose, capybara, flamingo, raccoon, yak, cave_snail, butterfly, glow_moth,
        cave_troll, lost_miner, crystal_crawler, frost_ghoul, ember_golem, spore_walker, ash_hound)


def build():
    for make in WILD:
        make()
    # only our own scenes go into the file, whatever else is open
    bpy.data.libraries.write(os.path.join(HERE, "jolly_wild.blend"),
                             {bpy.data.scenes["Jolly" + "".join(w.capitalize() for w in make.__name__.split("_"))] for make in WILD}, fake_user=True)


if __name__ in ("__main__", "wild"):
    build()
