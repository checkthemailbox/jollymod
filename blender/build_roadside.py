"""Builds the roadside things in jolly_models.blend: the Jolly Gas pump and sign, the garage sign, the hot coffee and the
caps the working Jabbas wear, and exports them (block and item models on the shared palette, the caps as box models).

    blender --background blender/jolly_models.blend --python blender/build_roadside.py

The palette (textures/block/jolly_palette.png) is shared with build_mobs.py's blocks and items, so this rebuilds those
too, first and in the same order, and every colour keeps its place.
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import build_mobs  # noqa: E402
from build_mobs import Build, block_model, faces  # noqa: E402

# colours already on the palette where they fit (it holds 64): only the steel, concrete and screen green are new
GAS_GREEN, GAS_DARK, WHITE, RED, BLACK, STEEL, CONCRETE = "#3fae49", "#2a7636", "#f4f4f0", "#e0312b", "#16161b", "#9a9aa6", "#6e6e78"
SCREEN, YELLOW = "#7dff8a", "#ffd60a"

# a 3 x 5 pixel font: rows top to bottom, # = filled
FONT = {
    "J": ["..#", "..#", "..#", "#.#", "###"], "O": ["###", "#.#", "#.#", "#.#", "###"], "L": ["#..", "#..", "#..", "#..", "###"],
    "Y": ["#.#", "#.#", ".#.", ".#.", ".#."], "G": ["###", "#..", "#.#", "#.#", "###"], "A": ["###", "#.#", "###", "#.#", "#.#"],
    "S": ["###", "#..", "###", "..#", "###"], "R": ["##.", "#.#", "##.", "#.#", "#.#"], "E": ["###", "#..", "##.", "#..", "###"],
    "C": ["###", "#..", "#..", "#..", "###"], "F": ["###", "#..", "##.", "#..", "#.."], "P": ["###", "#.#", "###", "#..", "#.."],
    "T": ["###", ".#.", ".#.", ".#.", ".#."], "N": ["#.#", "###", "###", "#.#", "#.#"], " ": ["...", "...", "...", "...", "..."],
}


def text(b, words, top, z, px, color, depth=0.6):
    """Writes words in block letters on a face that looks north (-z), centred on x = 0, each pixel px wide. Seen from
    the front, east (+x) is on the left, so the letters run from +x to -x. Runs of pixels in a row are one box."""
    width = len(words) * 4 - 1
    left = width / 2 * px
    for i, ch in enumerate(words):
        for row, line in enumerate(FONT[ch]):
            col = 0
            while col < 3:
                if line[col] != "#":
                    col += 1
                    continue
                run = col
                while run < 3 and line[run] == "#":
                    run += 1
                x0 = left - (i * 4 + col) * px
                x1 = left - (i * 4 + run) * px
                b.box("root", ((x0 + x1) / 2, top - (row + 0.5) * px, z), (x0 - x1, px, depth), color)
                col = run


def drop(b, x, y, z, s, color, depth=0.3):
    """The Jolly Gas logo: a fuel drop (point up), s pixels tall."""
    b.box("root", (x, y - s * 0.15, z), (s * 0.7, s * 0.6, depth), color)
    b.box("root", (x, y + s * 0.25, z), (s * 0.42, s * 0.3, depth), color)
    b.box("root", (x, y + s * 0.45, z), (s * 0.18, s * 0.16, depth), color)


def gas_pump(b):
    """Two blocks tall, its screen and nozzle facing north."""
    b.box("root", (0, 1, 0), (12, 2, 10), CONCRETE)
    b.box("root", (0, 13, 0), (10, 22, 8), GAS_GREEN)
    b.box("root", (0, 13, 0), (10.4, 1, 8.4), GAS_DARK)  # a seam
    b.box("root", (0, 26.5, 0), (11, 5, 9), WHITE)
    b.box("root", (0, 24.6, 0), (11.2, 1.2, 9.2), RED)
    drop(b, 0, 27, -4.6, 3.6, GAS_GREEN)
    drop(b, 0, 27, 4.6, 3.6, GAS_GREEN)
    b.box("root", (0, 31, 0), (6, 2, 5), RED, glow=True)  # the lamp on top
    # the screen with its numbers, and the buttons
    b.box("root", (0, 19.5, -4.15), (7, 5, 0.4), BLACK)
    b.box("root", (0, 20.3, -4.4), (5, 1.2, 0.2), SCREEN, glow=True)
    b.box("root", (0, 18.5, -4.4), (3.2, 0.9, 0.2), SCREEN, glow=True)
    for x in (-2, 0, 2):
        b.box("root", (x, 15, -4.3), (1.2, 1.2, 0.6), WHITE)
    b.box("root", (0, 8, -4.2), (6, 4, 0.4), GAS_DARK)  # a panel
    # the nozzle in its holster on the side, and the hose
    b.box("root", (5.6, 15, -1.5), (1.4, 5, 3), BLACK)
    b.box("root", (6.2, 17.5, -1.5), (1.2, 1.4, 4), STEEL)
    b.box("root", (6.6, 17.3, -4), (0.7, 0.7, 2.2), STEEL)
    b.box("root", (5.8, 9.5, 2), (0.9, 11, 0.9), BLACK)
    b.box("root", (5.8, 3.6, 0.5), (0.9, 0.9, 3.8), BLACK)


def jolly_gas_sign(b):
    """A big sign on two legs, 3 blocks wide and 2 tall: the name and the drop on both sides."""
    for x in (-14, 14):
        b.box("root", (x, 8, 0), (2, 16, 2), STEEL)
    b.box("root", (0, 23, 0), (44, 16, 2), GAS_GREEN)
    b.box("root", (0, 31.3, 0), (45, 1.4, 2.6), WHITE)
    b.box("root", (0, 14.7, 0), (45, 1.4, 2.6), WHITE)
    for z, sign in ((-1.1, -1), (1.1, 1)):
        b.box("root", (-sign * 16.6, 23, z), (8, 11, 0.4), WHITE)
    drop(b, 16.6, 23, -1.3, 8, GAS_GREEN, 0.4)  # left of the name, seen from the front
    drop(b, -16.6, 23, 1.3, 8, GAS_GREEN, 0.4)
    text(b, "JOLLY", 28.6, -1.2, 1.2, WHITE, 0.4)
    text(b, "GAS", 20.8, -1.2, 1.6, YELLOW, 0.4)
    # the back says it too, mirrored so it reads right from there (the text runs the other way)
    for words, top, px, color in (("JOLLY", 28.6, 1.2, WHITE), ("GAS", 20.8, 1.6, YELLOW)):
        n = len(b.parts)
        text(b, words, top, 1.2, px, color, 0.4)
        for p in b.parts[n:]:  # flip to the back: x mirrored
            ob = b.objects[p["name"]]
            ob.location.x = -ob.location.x


def garage_sign(b):
    """Hangs over the garage door: GARAGE in yellow on black, with a spanner."""
    b.box("root", (0, 8, 0), (44, 14, 2), BLACK)
    b.box("root", (0, 15.4, 0), (45, 1, 2.4), YELLOW)
    b.box("root", (0, 0.6, 0), (45, 1, 2.4), YELLOW)
    for z in (-1.2, 1.2):
        n = len(b.parts)
        text(b, "GARAGE", 11.5, z, 1.2, YELLOW, 0.4)
        if z > 0:
            for p in b.parts[n:]:
                ob = b.objects[p["name"]]
                ob.location.x = -ob.location.x
        for s in (-1, 1):  # spanners at both ends
            x = s * 18.5
            b.box("root", (x, 8, z), (1.4, 8, 0.4), STEEL)
            b.box("root", (x, 12.6, z), (3.4, 1.6, 0.4), STEEL)
            b.box("root", (x, 3.4, z), (3.4, 1.6, 0.4), STEEL)


def hot_coffee(b):
    """A paper cup with a lid and a sleeve, steaming."""
    cup, sleeve, lid = "#fbf6ec", "#8a5a34", WHITE
    b.box("root", (0, 0.5, 0), (6, 1, 6), cup)
    b.box("root", (0, 4.5, 0), (7, 7, 7), cup)
    b.box("root", (0, 4.5, 0), (7.4, 3.4, 7.4), sleeve)
    b.box("root", (0, 8.6, 0), (8, 1.2, 8), lid)
    b.box("root", (0, 9.6, 0), (6.6, 0.8, 6.6), lid)
    b.box("root", (0, 10.1, -2), (1.6, 0.4, 1.2), BLACK)  # the sip hole
    faces(b, 7.4, (0, 4.5, 2.6, 2, RED))  # a little logo on the sleeve
    for x, y, z in ((0.6, 12, 0), (-0.6, 13.6, 0.4), (0.4, 15, -0.2)):
        b.box("root", (x, y, z), (1.2, 1.2, 1.2), "#eef6fb")


def cap(b, crown, brim, logo):
    """A cap for Jabba's head: built around (0, 0, 0) = the top middle of his head, the brim forwards (-z)."""
    b.bone("cap", "root", (0, 0, 0))
    b.box("cap", (0, 1.4, 0.6), (8.4, 2.8, 8.2), crown)
    b.box("cap", (0, 3.2, 0.6), (6.6, 1, 6.6), crown)
    b.box("cap", (0, 3.9, 0.6), (1.4, 0.6, 1.4), brim)  # the button
    b.box("cap", (0, 0.4, -5), (7.6, 0.6, 4.4), brim)
    if logo:
        b.box("cap", (0, 1.7, -3.5), (3.6, 2.4, 0.3), WHITE)
        b.box("cap", (0, 1.5, -3.7), (1.6, 1.2, 0.2), GAS_GREEN)
        b.box("cap", (0, 2.3, -3.7), (0.8, 0.6, 0.2), GAS_GREEN)


def roadside():
    for shape, folder, parent in ((gas_pump, "block", None), (jolly_gas_sign, "block", None), (garage_sign, "block", None),
                                  (hot_coffee, "item", "jollymod:item/christmas_item")):
        b = Build(shape.__name__)
        shape(b)
        block_model(b, folder, parent)
    for name, crown, brim, logo in (("cap_attendant", WHITE, RED, True), ("cap_mechanic", BLACK, "#2a2a30", False)):
        b = Build(name)
        cap(b, crown, brim, logo)
        b.export()


def main():
    build_mobs.PALETTE.clear()
    build_mobs.apple_plant()
    build_mobs.items()
    roadside()
    build_mobs.save_palette()


if __name__ in ("__main__", "build_roadside"):
    main()
