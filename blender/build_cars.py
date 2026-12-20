"""Builds the eight blocky cars in jolly_cars.blend, one scene each, and exports them as box models
(assets/jollymod/jollymodels/car_NAME.json) for CarRenderer.

    blender --background blender/jolly_cars.blend --python blender/build_cars.py

Every car is a real one, at real size (1 block = 1 metre, so 16 pixels a metre, the scale of a Minecraft player), built
from its side profile: the body's top line (nose, hood, belt line, trunk), the greenhouse's roof line, the wheel arches
and the corners rounded off in plan. The profile is sliced into 1 pixel columns and every column becomes a few boxes,
which are merged with their neighbours, so slopes come out as Minecraft-style steps. Then each car gets its own details
(lights, grille, wings, decals, exhausts) in its extras function. Only the roofs are higher than the real cars where a
sitting player would not fit under them (main() checks every seat).

Same space as build_mobs.py: 1 unit = 1 pixel, y up from the ground, the front towards -z. The driver sits on the -x
side. Every car has a "body" bone and four wheel bones (wheel_fl, wheel_fr, wheel_bl, wheel_br) on their axles, which
the game spins and steers. Glass is a colour with an alpha ("#rrggbbaa"): the game draws it clear like a glass block,
with a few glints. Glowing boxes (lights) are drawn full-bright.

Parts that break off in a crash (CarRenderer hides them, and they fly off): every box goes on the "body" bone unless it
is glass ("glass"), within 4 pixels of the nose ("front": bumper, grille, lights) or the tail ("rear"), a mirror
("mirror_l" on the driver's side, "mirror_r"), or made inside `with trim():` ("trim": a car's wing, scoop or star).
The "shifter" bone holds the gear lever's stick and knob, which the game moves through the gears' H pattern.

Seats: the points printed for each car are where sitting players' hips go (Car.Kind's seats, in blocks: x to the
driver's side, y up, z forwards), driver first. A sitting player's eyes are 16.3 pixels above it and the top of the head
3 more.
"""
import math
import os
import sys
from contextlib import contextmanager

import bpy

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from build_mobs import Build  # noqa: E402  (the shared box exporter; importing it builds nothing)

GLASS = "#d8eef880"  # marks glass: the game draws it clear, with a few glints in this colour (JollyModel.paintGlass)
TYRE, RIM, CAP = "#1c1c1f", "#b9bdc5", "#3a3c42"
INTERIOR, SEAT, DASH = "#2c2d32", "#45474f", "#232428"
CHROME, BLACK, CARBON = "#c9ccd2", "#18191c", "#232427"
HEAD, TAIL = "#fff4c4", "#ff2b22"
HEAD_ROOM = 19.3  # a sitting player's hips to the top of their head


GROUPS = ("front", "rear", "glass", "mirror_l", "mirror_r", "trim", "shifter")  # bones of parts that break off (and the gear lever)
TRIM = []  # while it holds a name, body boxes go on that bone instead (see trim())
ENDS = {}  # the car being built: its nose and tail


@contextmanager
def trim(name="trim"):
    """Boxes made inside this go on a part that can break off in a crash."""
    TRIM.append(name)
    try:
        yield
    finally:
        TRIM.pop()


def route(parent, lo, hi, color):
    """Which bone a body box goes on: the part of the car that breaks off with it, if any."""
    if parent != "body":
        return parent
    if TRIM:
        return TRIM[-1]
    if color == GLASS:
        return "glass"
    if hi[2] <= ENDS["front"] + 4:
        return "front"
    if lo[2] >= ENDS["back"] - 4:
        return "rear"
    return "body"


def block(b, parent, lo, hi, color, glow=False):
    """A box from its low corner to its high corner."""
    if hi[0] - lo[0] <= 1e-3 or hi[1] - lo[1] <= 1e-3 or hi[2] - lo[2] <= 1e-3:
        return
    b.box(route(parent, lo, hi, color), tuple((a + c) / 2 for a, c in zip(lo, hi)), tuple(c - a for a, c in zip(lo, hi)), color, glow=glow)


def both(b, lo, hi, color, glow=False):
    """The box on the +x side (lo..hi) and its mirror on the -x side, on the body."""
    block(b, "body", lo, hi, color, glow)
    block(b, "body", (-hi[0], lo[1], lo[2]), (-lo[0], hi[1], hi[2]), color, glow)


def one(b, lo, hi, color, glow=False):
    block(b, "body", lo, hi, color, glow)


def interp(points, z):
    """The line through points [(z, y)], straight between them. Two points at one z make a step."""
    if z <= points[0][0]:
        return points[0][1]
    for (z0, y0), (z1, y1) in zip(points, points[1:]):
        if z0 <= z <= z1 and z1 > z0:
            return y0 + (y1 - y0) * (z - z0) / (z1 - z0)
    return points[-1][1]


class Shape:
    """A car's profile: where its surfaces are, column by column (z is a column's front edge, 1 pixel wide)."""

    def __init__(self, s):
        self.s = s

    def top(self, z):
        return round(interp(self.s["body"], z + 0.5))

    def half(self, z):
        return self.s["hw"] - round(2 * interp(self.s.get("taper", [(0, 0)]), z + 0.5)) / 2

    def roof(self, z):
        return round(interp(self.s["roof"], z + 0.5))

    def in_cabin(self, z):
        return self.s["cabin"][0] <= z < self.s["cabin"][1]

    def arch(self, z):
        """Where the wheel arch cuts this column: (inner x of the cut, its top), or None."""
        s = self.s
        for axle in (s["axle_f"], s["axle_b"]):
            dz, R = abs(z + 0.5 - axle), s["r"] + 1.5
            if dz < R:
                return s["hw"] - s["ww"] - 1, min(self.top(z) - 1, round(s["r"] + math.sqrt(R * R - dz * dz)))
        return None


def painted(s, x0, x1, y0, y1, color):
    """A painted piece, split at the lower trim line and the two-tone line."""
    if color != s["paint"]:
        return [(x0, x1, y0, y1, color, False)]
    bands = [(-99, s["lower"][1] if "lower" in s else color)]
    if "lower" in s:
        bands.append((s["lower"][0], color))
    if "tone" in s:
        bands.append((s["tone"][0], s["tone"][1]))
    out = []
    for i, (start, c) in enumerate(bands):
        end = bands[i + 1][0] if i + 1 < len(bands) else 999
        lo, hi = max(y0, start), min(y1, end)
        if hi > lo:
            out.append((x0, x1, lo, hi, c, False))
    return out


def column(sh, z):
    """The boxes of one column (x0, x1, y0, y1, colour, glow), and the cabin's ceiling there."""
    s = sh.s
    paint, door = s["paint"], s.get("door_paint", s["paint"])
    pillar = s.get("pillar", s.get("roof_paint", paint))
    sill, top, hwz, arch = s["sill"], sh.top(z), sh.half(z), sh.arch(z)
    out = []

    def pair(x0, x1, y0, y1, color):
        pieces = painted(s, x0, x1, y0, y1, color)
        out.extend(pieces)
        out.extend((-p[1], -p[0], p[2], p[3], p[4], p[5]) for p in pieces)

    if not sh.in_cabin(z):
        if arch is None:
            out.extend(painted(s, -hwz, hwz, sill, top, paint))
        else:
            ax, ay = arch
            out.extend(painted(s, -ax, ax, sill, top, paint))
            pair(ax, hwz, ay, top, paint)
        return out, None

    R = sh.roof(z)
    hg = hwz - s.get("roof_inset", 2)
    floor = s["floor"]
    wall = min(hg - 1, hwz - 2)
    fx = min(wall, arch[0]) if arch else wall
    out.append((-fx, fx, sill, floor, INTERIOR, False))
    pair(wall, hwz, arch[1] if arch else sill, top, door)
    if R <= top:
        return out, top
    f0, f1 = s["roof_flat"]
    c0, c1 = s["cabin"]
    if z < f0:  # windscreen: one step of a glass staircase, filling down to the step in front of it
        lower = sh.roof(z - 1) if z - 1 >= c0 else sh.top(z - 1)
        y0, cap = max(top, min(lower, R - 1)), "glass"
    elif z >= f1:  # back window, stepping down towards the back
        lower = sh.roof(z + 1) if z + 1 < c1 else sh.top(z + 1)
        y0, cap = max(top, min(lower, R - 1)), "glass"
    else:
        y0, cap = R - 1, "roof"
    if cap == "glass":
        out.append((-(hg - 1), hg - 1, y0, R, GLASS, False))
        pair(hg - 1, hg, y0, R, pillar)
    else:
        roof_paint = s.get("roof_paint", paint)
        x = -hg
        for g0, g1 in sorted(s.get("roof_glass", [])):  # glass roof panels (T-tops)
            out.append((x, g0, y0, R, roof_paint, False))
            out.append((g0, g1, y0, R, GLASS, False))
            x = g1
        out.append((x, hg, y0, R, roof_paint, False))
    glass = any(a <= z < b for a, b in s["side_glass"])
    pair(hg - 1, hg, top, y0, GLASS if glass else pillar)
    return out, y0


def car(name, s, extras=None):
    """Builds and exports one car. Returns its seats' hip points and how much head room each has."""
    b = Build("car_" + name)
    sh = Shape(s)
    b.bone("body", "root", (0, 0, 0))
    zf, zb = s["front"], s["back"]
    ENDS.update(front=zf, back=zb)
    for g in GROUPS:
        if g != "shifter":
            b.bone(g, "body", (0, 0, 0))

    # ---- the body and greenhouse, column by column, merged into runs of identical boxes
    runs, ceiling = {}, {}
    for z in range(zf, zb + 1):
        if z < zb:
            pieces, ceiling[z] = column(sh, z)
            current = set(pieces)
        else:
            current = set()
        for p in [p for p in runs if p not in current]:
            x0, x1, y0, y1, color, glow = p
            block(b, "body", (x0, y0, runs.pop(p)), (x1, y1, z), color, glow)
        for p in current:
            runs.setdefault(p, z)

    # ---- inside: dashboard, steering wheel, seats
    c0 = s["cabin"][0]
    belt = sh.top(c0)
    hw = s["hw"]
    seats, rear = s["seats"], s.get("rear", [])
    dx, dy, sz = seats[0]
    eyes = dy + 16.3
    # dashboard and steering wheel stay well under the driver's eyes, so the road ahead is clear
    dash_top = min(belt + 0.5, eyes - 5)
    block(b, "body", (-(hw - 2), dash_top - 3.5, c0), (hw - 2, dash_top, c0 + 3), DASH)
    wz = max(c0 + 3, sz - 8)
    block(b, "body", (dx - 2.5, eyes - 9.5, wz), (dx + 2.5, eyes - 6, wz + 1), DASH)  # steering wheel
    block(b, "body", (dx - 1, eyes - 8.5, wz + 1), (dx + 1, eyes - 7, wz + 1.5), CHROME)
    floor = s["floor"]
    seat_color = s.get("seat", SEAT)
    for i, (x, cushion, z) in enumerate(seats + rear):
        w = 3.5 if i < len(seats) or len(rear) < 3 else 3
        block(b, "body", (x - w, floor, z - 4), (x + w, max(floor + 0.3, cushion), z + 3), seat_color)
        block(b, "body", (x - w, floor, z + 3), (x + w, cushion + 9, z + 5), seat_color)
        block(b, "body", (x - 2, cushion + 9, z + 3.5), (x + 2, cushion + 11.5, z + 5), seat_color)  # head rest
    mirror = s.get("mirror", s.get("roof_paint", s["paint"]))
    mx = sh.half(c0 + 2)
    block(b, "mirror_r", (mx, belt + 1, c0 + 1), (mx + 2.5, belt + 3.5, c0 + 3), mirror)
    block(b, "mirror_l", (-mx - 2.5, belt + 1, c0 + 1), (-mx, belt + 3.5, c0 + 3), mirror)

    # ---- the gear lever on a console between the front seats: a boot, then the stick and knob on the "shifter" bone
    gx = (seats[0][0] + seats[1][0]) / 2 if len(seats) > 1 else 0
    gz, top = sz - 5, seats[0][1] + 1.5
    block(b, "body", (gx - 1.5, floor, gz - 2.5), (gx + 1.5, top, gz + 2.5), DASH)
    b.bone("shifter", "body", (gx, top, gz))
    block(b, "shifter", (gx - 0.3, top, gz - 0.3), (gx + 0.3, top + 4, gz + 0.3), CHROME)
    block(b, "shifter", (gx - 0.8, top + 4, gz - 0.8), (gx + 0.8, top + 5.4, gz + 0.8), BLACK)

    # ---- wheels: an octagon of three crossed boxes, spokes and a hub, so the spin shows, in the arches
    r, ww = s["r"], s["ww"]
    wx = hw - ww / 2
    rim = s.get("rim", RIM)
    for wheel, x, z in (("fl", -wx, s["axle_f"]), ("fr", wx, s["axle_f"]), ("bl", -wx, s["axle_b"]), ("br", wx, s["axle_b"])):
        bone = "wheel_" + wheel
        b.bone(bone, "body", (x, r, z))
        b.box(bone, (x, r, z), (ww, 2 * r, 1.16 * r), TYRE)
        b.box(bone, (x, r, z), (ww, 1.16 * r, 2 * r), TYRE)
        b.box(bone, (x, r, z), (ww - 0.2, 1.4 * r, 1.4 * r), TYRE)
        b.box(bone, (x, r, z), (ww + 0.3, 1.1 * r, 0.5 * r), rim)  # spokes, crossed
        b.box(bone, (x, r, z), (ww + 0.3, 0.5 * r, 1.1 * r), rim)
        b.box(bone, (x, r, z), (ww + 0.5, 0.3 * r, 0.3 * r), s.get("cap", CAP))

    if extras:
        extras(b, s, sh)
    b.export()

    hips = [(x, y, z) for x, y, z in seats + rear]
    room = []
    for x, y, z in hips:
        tops = [ceiling[c] for c in range(int(z - 3), int(z + 3)) if ceiling.get(c) is not None]
        room.append(round(min(tops) - (y + HEAD_ROOM), 2) if tops else None)
    groups = sorted({p["parent"] for p in b.parts if "size" in p and p["parent"] in GROUPS})
    return {"hips": hips, "room": room, "parts": len(b.parts), "groups": groups}


# ---------------------------------------------------------------- detail helpers

def front(b, s, x0, x1, y0, y1, color, glow=False, out=0.4, mirror=True):
    """A panel on the nose, standing out a little (on both sides unless mirror is False)."""
    z = s["front"]
    (both if mirror else one)(b, (x0, y0, z - out), (x1, y1, z + 0.6), color, glow)


def back(b, s, x0, x1, y0, y1, color, glow=False, out=0.4, mirror=True):
    """A panel on the tail."""
    z = s["back"]
    (both if mirror else one)(b, (x0, y0, z - 0.6), (x1, y1, z + out), color, glow)


def side(b, sh, z0, z1, y0, y1, color, glow=False, out=0.3):
    """A strip on both flanks."""
    x = min(sh.half(z) for z in range(int(z0), int(math.ceil(z1))))
    both(b, (x - 0.2, y0, z0), (x + out, y1, z1), color, glow)


def on_top(b, sh, x0, x1, z0, z1, color, h=0.15, glow=False, mirror=False, surface=None):
    """A decal (or vent, stripe, scoop) lying on the body's top surface, following its steps."""
    surface = surface or sh.top
    z = z0
    while z < z1:
        y, end = surface(z), z + 1
        while end < z1 and surface(end) == y:
            end += 1
        (both if mirror else one)(b, (x0, y, z), (x1, y + h, end), color, glow)
        z = end


def exhaust(b, s, x, y, size=1.5):
    """A pair of round-ish chrome exhaust tips."""
    zb = s["back"]
    both(b, (x - size, y - size / 2, zb - 1), (x + size, y + size / 2, zb + 1.2), CHROME)
    both(b, (x - size + 0.5, y - size / 2 + 0.4, zb + 1), (x + size - 0.5, y + size / 2 - 0.4, zb + 1.3), BLACK)


# ---------------------------------------------------------------- the eight cars

def civic_extras(b, s, sh):
    """Honda Civic Type R (FL5): Championship White, black aero, the big wing, three centre exhausts."""
    hw, zf, zb = s["hw"], s["front"], s["back"]
    front(b, s, 0, 10, 2, 7, BLACK, out=0.3)  # the wide lower mouth
    for x in (2, 5, 8):  # its honeycomb
        front(b, s, x, x + 1.2, 3, 6, "#2d2f33", out=0.5)
    front(b, s, 0, 5, 8, 10, BLACK, out=0.3)  # upper grille
    front(b, s, -1.2, 1.2, 8.3, 9.7, "#d9211f", out=0.5, mirror=False)  # the red H
    front(b, s, 5, 12, 9.5, 11, HEAD, glow=True)  # slim headlights
    front(b, s, 5, 12, 8.8, 9.5, BLACK, out=0.5)
    one(b, (-(hw - 2), 1, zf - 1.5), (hw - 2, 2, zf + 3), BLACK)  # splitter
    one(b, (-(hw - 3), 1.4, zf - 1.6), (hw - 3, 1.8, zf - 1.4), "#d9211f")  # its red pin line
    on_top(b, sh, -3, 3, zf + 7, zf + 12, BLACK, h=0.8)  # hood scoop
    # rear: the wing on two black uprights over the hatch, with end plates
    with trim():
        for x in (-7, 7):
            one(b, (x - 0.5, sh.top(zb - 4), zb - 5), (x + 0.5, 21.5, zb - 3), BLACK)
        one(b, (-(hw - 0.5), 21, zb - 7), (hw - 0.5, 22, zb - 1), BLACK)
        both(b, (hw - 1, 19.5, zb - 7.5), (hw - 0.5, 23, zb - 0.5), BLACK)
    back(b, s, 4, 12.5, 13, 14.5, TAIL, glow=True)  # thin taillights
    back(b, s, 10.5, 12.5, 11.5, 14.5, TAIL, glow=True)
    back(b, s, 0, 4, 13.2, 14.2, BLACK)
    back(b, s, 0, 11, 1, 3.5, BLACK, out=0.6)  # diffuser
    for x in (-2.8, 2.8):  # the two big exhausts and the small one between them
        one(b, (x - 1.4, 2.5, zb - 1), (x + 1.4, 5.3, zb + 1.2), CHROME)
        one(b, (x - 0.9, 3, zb + 1), (x + 0.9, 4.8, zb + 1.3), BLACK)
    one(b, (-0.8, 3, zb - 1), (0.8, 4.5, zb + 1.2), CHROME)
    back(b, s, 0, 3, 7, 9, "#e9e9e4", out=0.3)  # plate


def mustang_extras(b, s, sh):
    """Ford Mustang GT (S650): shark nose, trapezoid grille, tri-bar lights front and back, black stripes."""
    hw, zf, zb = s["hw"], s["front"], s["back"]
    front(b, s, 0, 9, 3, 9.5, BLACK)  # the big trapezoid grille
    front(b, s, 0, 7, 2, 3, BLACK)
    front(b, s, -1.2, 1.2, 6, 7.5, CHROME, out=0.6, mirror=False)  # the pony
    front(b, s, 9, 12, 8.5, 10, HEAD, glow=True)  # headlights
    for x in (9.5, 11):  # and their LED bars
        front(b, s, x - 0.4, x + 0.4, 5.5, 8, HEAD, glow=True)
    one(b, (-(hw - 3), 1, zf - 1), (hw - 3, 2, zf + 2), BLACK)
    for x in (-5, 5):  # hood vents
        on_top(b, sh, x - 2, x + 2, zf + 12, zf + 17, BLACK, h=0.3)
    roof = sh.roof
    for x0 in (-4.5, 1.5):  # over-the-top stripes on hood, roof and deck
        on_top(b, sh, x0, x0 + 3, zf + 1, s["cabin"][0], BLACK)
        on_top(b, sh, x0, x0 + 3, s["roof_flat"][0], s["roof_flat"][1], BLACK, surface=roof)
        on_top(b, sh, x0, x0 + 3, s["cabin"][1], zb, BLACK)
    # rear: black panel with the tri-bar taillights, ducktail, four exhausts
    back(b, s, 0, 13.5, 11, 15.5, BLACK, out=0.3)
    for x in (6, 8.5, 11):
        back(b, s, x, x + 1.5, 11.5, 15, TAIL, glow=True, out=0.5)
    with trim():  # the ducktail
        one(b, (-(hw - 2), sh.top(zb - 1), zb - 3), (hw - 2, sh.top(zb - 1) + 1, zb), s["paint"])
    for x in (8, 11):
        exhaust(b, s, x, 3, 1.3)
    back(b, s, 0, 6, 1.5, 3.5, BLACK, out=0.5)


def trans_am_extras(b, s, sh):
    """1981 Pontiac Firebird Trans Am: black and gold, the beak, quad headlights, the hood bird, shaker scoop."""
    hw, zf, zb = s["hw"], s["front"], s["back"]
    gold = "#d6a92c"
    one(b, (-5, 5.5, zf - 1.5), (5, 9, zf + 1), s["paint"])  # the beak
    one(b, (-1.5, 7, zf - 1.7), (1.5, 8.5, zf - 1.4), gold)  # its badge
    front(b, s, 5.5, 12, 6, 9.5, "#0b0b0c", out=0.2)  # headlight bezels
    front(b, s, 6, 8.7, 6.5, 9, HEAD, glow=True, out=0.3)  # quad rectangular headlights
    front(b, s, 9.2, 11.7, 6.5, 9, HEAD, glow=True, out=0.3)
    front(b, s, 2, 10, 2.5, 5, BLACK, out=0.3)  # the two grilles under the bumper
    one(b, (-(hw - 3), 1.5, zf - 1), (hw - 3, 2.5, zf + 4), BLACK)  # air dam
    # the bird: wings spread across the hood in gold, body and head down the middle
    wings = [(-31, 3), (-30, 6), (-29, 9), (-28, 11), (-27, 12), (-26, 12), (-25, 11), (-24, 9), (-23, 7), (-22, 5), (-21, 3)]
    for z, x in wings:
        on_top(b, sh, -x, x, z, z + 1, gold, h=0.12)
    for z, x in [(-30, 8), (-28, 10), (-26, 10.5), (-24, 8)]:  # feather tips
        on_top(b, sh, x - 1.5, x, z, z + 1, "#e8701e", h=0.18, mirror=True)
    on_top(b, sh, -1.5, 1.5, -34, -20, gold, h=0.14)
    on_top(b, sh, -1, 1, -36, -34, "#e8701e", h=0.16)
    # the shaker scoop poking up through the hood
    zs = -18
    with trim():
        one(b, (-4, sh.top(zs), zs), (4, sh.top(zs) + 2.5, zs + 6), BLACK)
        one(b, (-3.5, sh.top(zs) + 0.5, zs - 0.2), (3.5, sh.top(zs) + 2, zs + 0.2), "#050505")
    side(b, sh, -15, -11, 8, 11, BLACK, out=0.4)  # fender air extractors
    for y in (8.6, 9.8):
        side(b, sh, -15, -11, y, y + 0.4, gold, out=0.5)
    side(b, sh, zf + 4, zb - 3, 12.4, 12.9, gold)  # gold pinstripe
    # rear: the full-width blacked-out taillights, the spoiler, exhausts
    back(b, s, 0, 13.5, 7, 12, "#0b0b0c", out=0.3)
    for y in (7.6, 9.8):
        back(b, s, 3.5, 13, y, y + 1.6, TAIL, glow=True, out=0.45)
    back(b, s, -2.5, 2.5, 9.2, 10, gold, out=0.5, mirror=False)
    one(b, (-(hw - 1), sh.top(zb - 1), zb - 4), (hw - 1, sh.top(zb - 1) + 2, zb), s["paint"])  # ducktail spoiler
    both(b, (hw - 1.5, sh.top(zb - 1), zb - 6), (hw - 1, sh.top(zb - 1) + 2.5, zb), s["paint"])
    for x in (9, 12):
        exhaust(b, s, x, 2.5, 1.0)


def supra_extras(b, s, sh):
    """2026 Toyota GR Supra: long hood, double-bubble roof, big central mouth, ducktail."""
    hw, zf, zb = s["hw"], s["front"], s["back"]
    front(b, s, 0, 7, 1.5, 6, BLACK)  # central mouth
    front(b, s, -0.6, 0.6, 1.5, 6, s["paint"], out=0.6, mirror=False)  # its centre bar
    front(b, s, 8, 11, 2, 6, BLACK)  # side intakes
    front(b, s, 7, 11, 6.5, 7.5, HEAD, glow=True)  # the headlights
    front(b, s, 9, 11, 5.8, 6.5, HEAD, glow=True)
    one(b, (-(hw - 2), 1, zf - 1.5), (hw - 2, 1.6, zf + 3), BLACK)  # splitter
    for x in (-5, 5):
        on_top(b, sh, x - 2, x + 2, zf + 9, zf + 14, BLACK, h=0.3)  # hood vents
    side(b, sh, s["axle_f"] + 7, s["axle_f"] + 11, 5, 8, BLACK, out=0.4)  # door scallops
    side(b, sh, s["axle_b"] + 7, s["axle_b"] + 10, 6, 8, BLACK, out=0.4)  # rear fender vents
    # double bubble: two humps on the roof with a dip down the middle
    f0, f1 = s["roof_flat"]
    on_top(b, sh, -(hw - 3), -2, f0, f1, s["paint"], h=0.6, surface=sh.roof)
    on_top(b, sh, 2, hw - 3, f0, f1, s["paint"], h=0.6, surface=sh.roof)
    # rear
    with trim():
        one(b, (-(hw - 2), sh.top(zb - 1), zb - 5), (hw - 2, sh.top(zb - 1) + 1.2, zb), CARBON)  # carbon ducktail
    back(b, s, 7, 13, 12, 13.5, TAIL, glow=True)
    back(b, s, 11, 13, 9.5, 13.5, TAIL, glow=True)
    back(b, s, 0, 7, 12.3, 13.2, BLACK)
    back(b, s, 0, 11, 1, 3.5, BLACK, out=0.6)  # diffuser
    back(b, s, -0.6, 0.6, 2, 3, TAIL, glow=True, out=0.8, mirror=False)  # fog light
    exhaust(b, s, 4.5, 2.8, 1.3)


def cybertruck_extras(b, s, sh):
    """Tesla Cybertruck: stainless wedge, light bars across front and back, black arches and cladding."""
    hw, zf, zb = s["hw"], s["front"], s["back"]
    clad = "#1d1e21"
    front(b, s, -(hw - 1), hw - 1, 16, 16.8, HEAD, glow=True, mirror=False, out=0.3)  # the light bar
    front(b, s, 0, hw - 0.5, 5, 9, clad, out=0.3)  # black lower bumper
    back(b, s, -(hw - 1), hw - 1, 19.6, 20.4, TAIL, glow=True, mirror=False, out=0.3)
    back(b, s, 0, hw - 0.5, 5, 9, clad, out=0.3)
    for axle in (s["axle_f"], s["axle_b"]):  # angular black wheel-arch flares
        r = s["r"]
        both(b, (hw - 0.6, 2 * r, axle - r - 3), (hw + 0.6, 2 * r + 2, axle + r + 3), clad)
        both(b, (hw - 0.6, r, axle - r - 4), (hw + 0.6, 2 * r, axle - r - 2.5), clad)
        both(b, (hw - 0.6, r, axle + r + 2.5), (hw + 0.6, 2 * r, axle + r + 4), clad)
    side(b, sh, -1, 0, 8, 19, "#8d9196", out=0.2)  # door seams
    side(b, sh, 15, 16, 8, 19, "#8d9196", out=0.2)
    for z in range(s["cabin"][1] + 3, zb - 2, 4):  # the tonneau cover's slats
        on_top(b, sh, -(hw - 2), hw - 2, z, z + 1, "#8d9196", h=0.15)


def maybach_extras(b, s, sh):
    """Mercedes-Maybach S 680: two-tone, the tall chrome grille with vertical bars, the star, chrome everywhere."""
    hw, zf, zb = s["hw"], s["front"], s["back"]
    front(b, s, -5, 5, 6, 13.5, CHROME, mirror=False, out=0.5)  # grille frame
    front(b, s, -4, 4, 7, 12.5, BLACK, mirror=False, out=0.6)
    for x in (-3, -1, 1, 3):
        front(b, s, x - 0.3, x + 0.3, 7, 12.5, CHROME, mirror=False, out=0.75)
    with trim():
        one(b, (-0.6, sh.top(zf + 2), zf + 1), (0.6, sh.top(zf + 2) + 2, zf + 2), CHROME)  # the standing star
    on_top(b, sh, -0.3, 0.3, zf + 3, s["cabin"][0] - 2, CHROME, h=0.5)  # chrome fin down the hood
    front(b, s, 7, 13, 10.5, 12.5, HEAD, glow=True)  # headlights
    front(b, s, 6, 12.5, 4, 7, BLACK)  # lower intakes, chrome rimmed
    front(b, s, 6, 12.5, 7, 7.4, CHROME, out=0.5)
    side(b, sh, zf + 3, zb - 3, s["tone"][0] - 0.2, s["tone"][0] + 0.2, CHROME, out=0.35)  # where the colours meet
    side(b, sh, s["cabin"][0], s["cabin"][1], sh.top(0) - 0.4, sh.top(0), CHROME, out=0.35)  # window line
    side(b, sh, 18, 19, 20, 21, CHROME, out=0.35)  # the logo on the pillar
    back(b, s, 6, 13, 12, 14, TAIL, glow=True)
    back(b, s, -6, 6, 12.6, 13.2, CHROME, mirror=False)
    back(b, s, 7.5, 11.5, 3, 4.5, CHROME, out=0.5)  # exhaust trims
    back(b, s, 0, 3, 7, 9, "#e9e9e4", out=0.3)


def jesko_extras(b, s, sh):
    """Koenigsegg Jesko: white with carbon, the huge wing hung from boomerang uprights, one central exhaust."""
    hw, zf, zb = s["hw"], s["front"], s["back"]
    one(b, (-(hw - 2), 0.8, zf - 2), (hw - 2, 1.6, zf + 6), CARBON)  # splitter
    both(b, (hw - 5, 2, zf + 2), (hw, 3, zf + 4), CARBON)  # canards
    front(b, s, 0, 6, 1.6, 4.5, BLACK, out=0.3)  # central intake
    front(b, s, 7, 12, 4.5, 6, HEAD, glow=True)  # narrow headlights
    on_top(b, sh, 8, hw - 1, s["axle_f"] - 6, s["axle_f"] + 6, s["paint"], h=1.5, mirror=True)  # high front fenders
    on_top(b, sh, -4, 4, zf + 6, zf + 11, BLACK, h=0.3)  # hood vent
    side(b, sh, 12, 18, 5, 10, BLACK, out=0.4)  # big side intakes
    side(b, sh, zf + 8, zb - 8, 3.6, 4, "#a8d42a", out=0.35)  # lime pin line
    side(b, sh, zf + 8, zb - 8, 1.5, 3.6, CARBON, out=0.3)  # carbon skirts
    # the wing: uprights rise from the engine cover, arch back and hold it from above
    with trim():
        for x in (-8, 8):
            one(b, (x - 0.5, sh.top(zb - 10), zb - 10), (x + 0.5, 24, zb - 9), CARBON)
            one(b, (x - 0.5, 23, zb - 10), (x + 0.5, 24, zb - 3), CARBON)
            one(b, (x - 0.5, 21.5, zb - 4), (x + 0.5, 23, zb - 3), CARBON)
        one(b, (-(hw - 1), 20.5, zb - 8), (hw - 1, 21.5, zb - 1), CARBON)
        both(b, (hw - 1.5, 18, zb - 8.5), (hw - 1, 23, zb - 0.5), CARBON)
    # rear: round taillights, central exhaust, big diffuser with fins
    back(b, s, 7.5, 13, 6.5, 9.5, TAIL, glow=True)
    back(b, s, 9, 11.5, 7.3, 8.7, BLACK, out=0.5)
    one(b, (-2.5, 6.5, zb - 1), (2.5, 9.5, zb + 1), CHROME)
    one(b, (-1.8, 7.2, zb + 0.9), (1.8, 8.8, zb + 1.2), BLACK)
    back(b, s, 0, hw - 3, 1, 4.5, CARBON, out=0.8)
    for x in (-9, -5, 5, 9):
        one(b, (x - 0.3, 1, zb - 4), (x + 0.3, 5, zb + 1.3), CARBON)


def revuelto_extras(b, s, sh):
    """Lamborghini Revuelto: wedge, Y lights front and back, hexagon exhausts high in the middle, black roof."""
    hw, zf, zb = s["hw"], s["front"], s["back"]
    front(b, s, 5, 11, 1, 3.5, BLACK, out=0.3)  # intakes in the nose
    front(b, s, -4, 4, 1, 2.5, BLACK, mirror=False, out=0.3)
    one(b, (-(hw - 4), 0.6, zf - 1.5), (hw - 4, 1.2, zf + 4), CARBON)
    # the Y headlights, lying on the front of the hood
    on_top(b, sh, 7.5, 14, zf + 3, zf + 8, BLACK, h=0.2, mirror=True)
    on_top(b, sh, 10.5, 11.5, zf + 5.5, zf + 7.5, HEAD, h=0.3, glow=True, mirror=True)
    on_top(b, sh, 8.5, 10.5, zf + 3.5, zf + 5.5, HEAD, h=0.3, glow=True, mirror=True)
    on_top(b, sh, 11.5, 13.5, zf + 3.5, zf + 5.5, HEAD, h=0.3, glow=True, mirror=True)
    side(b, sh, 6, 17, 6, 12, BLACK, out=0.4)  # the huge side intakes
    side(b, sh, zf + 8, zb - 8, 1.5, 4, CARBON, out=0.3)
    for z in range(14, 30, 3):  # louvres over the V12
        on_top(b, sh, -9, 9, z, z + 1, BLACK, h=0.4)
    with trim():
        one(b, (-(hw - 3), sh.top(zb - 2) + 1, zb - 5), (hw - 3, sh.top(zb - 2) + 2, zb - 0.5), CARBON)  # active wing
        both(b, (6, sh.top(zb - 2), zb - 3), (7, sh.top(zb - 2) + 1, zb - 2), CARBON)
    # rear: Y taillights, hexagon exhausts high in the middle (hot), big diffuser
    back(b, s, 6, 13.5, 7, 11.5, BLACK, out=0.3)
    back(b, s, 9.8, 11, 7.5, 9.5, TAIL, glow=True, out=0.5)
    back(b, s, 7, 9.8, 9.5, 10.8, TAIL, glow=True, out=0.5)
    back(b, s, 11, 13, 9.5, 10.8, TAIL, glow=True, out=0.5)
    back(b, s, 0.6, 4.6, 8.5, 11.5, CARBON, out=0.8)
    back(b, s, 1.3, 3.9, 9.2, 10.8, "#ff8a1c", glow=True, out=0.9)
    back(b, s, 0, hw - 3, 1, 6, CARBON, out=0.6)
    for x in (-8, -4, 4, 8):
        one(b, (x - 0.3, 1, zb - 4), (x + 0.3, 6, zb + 1.1), BLACK)


# Specs: sizes in pixels (16 a metre). body: the top line [(z, y)] of the hood, belt line and trunk; roof: the
# greenhouse's top line over the cabin (z from cabin[0] to cabin[1]), metal between roof_flat's ends and glass before
# (windscreen) and after (back window); side_glass: where the side windows are (else pillars); taper: how much the
# corners are rounded off in plan; seats and rear: (x, cushion top, z) of every seat; tone: (y, colour) above which the
# body is a second colour; lower: (y, colour) below which it is trim.
CARS = {
    "civic_type_r": (dict(
        hw=15, front=-37, back=37, axle_f=-21, axle_b=23, r=5.5, ww=4.5, sill=2, floor=2.5,
        body=[(-37, 10), (-34, 12), (-16, 15), (10, 16), (30, 17), (35, 17), (37, 15)],
        taper=[(-37, 2.5), (-33, 0), (33, 0), (37, 2)],
        cabin=(-16, 30), roof=[(-16, 15), (0, 24), (15, 24), (30, 17)], roof_flat=(0, 15),
        side_glass=[(-16, 3), (5, 15)], seats=[(-5.5, 3, 3), (5.5, 3, 3)], rear=[(-5.5, 3, 12), (5.5, 3, 12)],
        paint="#f1f1ee", lower=(3.5, BLACK), rim="#202125", mirror=BLACK), civic_extras),
    "mustang": (dict(
        hw=15, front=-38, back=39, axle_f=-24, axle_b=20, r=5.5, ww=5, sill=2, floor=2.5,
        body=[(-38, 11), (-35, 13), (-12, 15), (12, 16.5), (30, 17), (37, 18), (39, 17)],
        taper=[(-38, 3), (-34, 0), (35, 0), (39, 1.5)],
        cabin=(-12, 30), roof=[(-12, 15), (3, 24), (17, 24), (30, 17)], roof_flat=(3, 17),
        side_glass=[(-12, 8), (10, 16)], seats=[(-5.5, 3, 6), (5.5, 3, 6)], rear=[(-5.5, 3, 14), (5.5, 3, 14)],
        paint="#1f7fd8", rim="#2c2d31", mirror=BLACK), mustang_extras),
    "trans_am": (dict(
        hw=15, front=-40, back=40, axle_f=-25, axle_b=19, r=5.5, ww=4.5, sill=2, floor=2.5,
        body=[(-40, 9), (-37, 11), (-8, 13.5), (27, 14.5), (40, 14.5)],
        taper=[(-40, 3), (-35, 0), (37, 0), (40, 1)],
        cabin=(-8, 28), roof=[(-8, 13.5), (4, 23), (19, 23), (28, 14.5)], roof_flat=(4, 19),
        roof_glass=[(-11.5, -1.5), (1.5, 11.5)],  # T-tops
        side_glass=[(-8, 9), (11, 19)], seats=[(-5.5, 2.5, 7), (5.5, 2.5, 7)], rear=[(-5.5, 2.5, 16), (5.5, 2.5, 16)],
        paint="#121315", rim="#d6a92c", cap="#b8901f", mirror="#121315"), trans_am_extras),
    "gr_supra": (dict(
        hw=15, front=-35, back=35, axle_f=-19, axle_b=21, r=5.5, ww=5, sill=1.5, floor=2,
        body=[(-35, 8), (-31, 10), (-6, 13), (20, 14.5), (26, 15), (33, 16), (35, 15)],
        taper=[(-35, 3.5), (-30, 0), (31, 0), (35, 2)],
        cabin=(-6, 26), roof=[(-6, 13), (5, 23), (14, 23), (26, 15)], roof_flat=(5, 14),
        side_glass=[(-6, 15)], seats=[(-5.5, 2.5, 9), (5.5, 2.5, 9)],
        paint="#c0141c", lower=(3, BLACK), rim="#2a2b2e", mirror=BLACK), supra_extras),
    "cybertruck": (dict(
        hw=16, front=-45, back=46, axle_f=-29, axle_b=29, r=7, ww=6, sill=5, floor=5.5,
        body=[(-45, 17), (-24, 23), (-24, 19), (16, 19), (16, 26), (46, 21)],
        cabin=(-24, 16), roof=[(-24, 23), (-3, 29), (46, 21)], roof_flat=(-5, 4),
        side_glass=[(-24, -1), (0, 16)], seats=[(-6.5, 6.5, -7), (6.5, 6.5, -7)], rear=[(-7.5, 6.5, 6), (0, 6.5, 6), (7.5, 6.5, 6)],
        paint="#b9bdc1", lower=(7, "#1d1e21"), rim="#2a2b2f", cap="#4a4c52", mirror="#1d1e21", pillar="#9fa3a8"), cybertruck_extras),
    "maybach": (dict(
        hw=15, front=-43, back=44, axle_f=-28, axle_b=26, r=6, ww=5, sill=2.5, floor=3,
        body=[(-43, 13), (-40, 15), (-16, 16.5), (30, 17.5), (40, 17.5), (44, 16)],
        taper=[(-43, 2), (-39, 0), (40, 0), (44, 2)],
        cabin=(-16, 30), roof=[(-16, 16.5), (-2, 25), (17, 25), (30, 17.5)], roof_flat=(-2, 17),
        side_glass=[(-16, 2), (4, 14), (15, 17)], seats=[(-5.5, 4, 1), (5.5, 4, 1)], rear=[(-5.5, 4, 14), (5.5, 4, 14)],
        paint="#141518", tone=(14, "#a9adb3"), roof_paint="#a9adb3", pillar="#141518", rim="#d9dce1", cap="#a9adb3",
        seat="#d8d2c4", mirror="#a9adb3"), maybach_extras),
    "jesko": (dict(
        hw=16, front=-37, back=37, axle_f=-21, axle_b=22, r=6, ww=5.5, sill=1, floor=1.5,
        body=[(-37, 6), (-31, 9), (-14, 11), (14, 14), (31, 14), (37, 12)],
        taper=[(-37, 3.5), (-31, 0), (32, 0), (37, 2)],
        cabin=(-14, 16), roof=[(-14, 11), (1, 22), (8, 22), (16, 14)], roof_flat=(1, 8),
        side_glass=[(-14, 10)], seats=[(-6, 1.5, 4), (6, 1.5, 4)],
        paint="#eef0f2", lower=(1.5, CARBON), roof_paint=CARBON, rim="#1c1c1f", cap="#a8d42a", mirror=CARBON), jesko_extras),
    "revuelto": (dict(
        hw=16, front=-39, back=40, axle_f=-22, axle_b=23, r=6, ww=5.5, sill=1, floor=1.5,
        body=[(-39, 5), (-18, 11), (12, 15), (32, 14.5), (40, 12)],
        taper=[(-39, 4), (-33, 0), (35, 0), (40, 2)],
        cabin=(-18, 13), roof=[(-18, 11), (-1, 22), (6, 22), (13, 16)], roof_flat=(-1, 6),
        side_glass=[(-18, 5)], seats=[(-6, 1.5, 2), (6, 1.5, 2)],
        paint="#78c42a", lower=(1.5, CARBON), roof_paint=BLACK, pillar=BLACK, rim="#1c1c1f", cap="#d6a92c", mirror=BLACK), revuelto_extras),
}


def main():
    out = {}
    for name, (spec, extras) in CARS.items():
        info = car(name, spec, extras)
        # Car.Kind seats: x to the driver's side (-x here), y up, z forwards (-z here); blocks
        seats = [[round(-x / 16, 4), round(y / 16, 4), round(-z / 16, 4)] for x, y, z in info["hips"]]
        out[name] = {"seats": seats, "room": info["room"], "parts": info["parts"], "groups": info["groups"]}
    for name, o in out.items():
        print("CAR", name, o)
    for name, o in out.items():
        for seat, room in zip(o["seats"], o["room"]):
            assert room is not None and room >= 0, f"{name}: the seat at {seat} is {room} pixels short of head room"
    return out


def preview():
    """A "CarPreview" scene with all the cars lined up (as collection instances) and a camera, for a quick render."""
    scene = bpy.data.scenes.get("CarPreview") or bpy.data.scenes.new("CarPreview")
    for ob in list(scene.objects):
        bpy.data.objects.remove(ob, do_unlink=True)
    keep = {"JollyCar" + "".join(w.capitalize() for w in n.split("_")) for n in CARS}
    for col in list(bpy.data.collections):  # cars that are gone
        if col.name.startswith("car_") and col.name[4:] not in CARS:
            bpy.data.collections.remove(col)
    for sc in list(bpy.data.scenes):
        if sc.name.startswith("JollyCar") and sc.name not in keep:
            for ob in list(sc.objects):
                bpy.data.objects.remove(ob, do_unlink=True)
            bpy.data.scenes.remove(sc)
    for i, name in enumerate(CARS):
        built = bpy.data.scenes["JollyCar" + "".join(w.capitalize() for w in name.split("_"))]
        col = bpy.data.collections.get("car_" + name) or bpy.data.collections.new("car_" + name)
        for ob in list(col.objects):
            col.objects.unlink(ob)
        for ob in built.collection.objects:
            col.objects.link(ob)
        show = bpy.data.objects.new("show_" + name, None)
        show.instance_type, show.instance_collection = 'COLLECTION', col
        show.location = ((i % 4) * 60 - 90, (i // 4) * -120, 0)
        show.rotation_euler = (0, 0, math.radians(235))
        scene.collection.objects.link(show)
    for m in bpy.data.materials:  # see-through glass in the viewport too
        if m.name.startswith("Jolly #") and len(m.name.split()[1]) == 9:
            m.diffuse_color = (*m.diffuse_color[:3], 0.35)
    cam = bpy.data.objects.new("CarPreviewCam", bpy.data.cameras.get("CarPreviewCam") or bpy.data.cameras.new("CarPreviewCam"))
    cam.data.clip_end, cam.data.lens = 5000, 40
    cam.location, cam.rotation_euler = (130, -330, 165), (math.radians(63), 0, math.radians(26))
    scene.collection.objects.link(cam)
    scene.camera = cam
    scene.render.engine = 'BLENDER_WORKBENCH'
    scene.display.shading.color_type = 'MATERIAL'
    scene.display.shading.show_shadows = scene.display.shading.show_cavity = True
    scene.render.resolution_x, scene.render.resolution_y = 1600, 900
    return scene


if __name__ == "__main__":
    main()
    preview()
    if bpy.data.filepath:
        bpy.ops.wm.save_mainfile()
