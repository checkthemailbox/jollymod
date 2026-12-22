"""Makes the guns' item models (boxes on a small palette), the outfits of Calora's people and the stars.

    python3 tools/make_guns.py

A gun points to -z (north), y is up, and it is held where its grip is: around (8, 5, 10).
"""
import colorsys
import json
import os

from PIL import Image, ImageDraw

A = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src/main/resources/assets/jollymod/")
COLORS = {"steel": "#2b2d33", "dark": "#17181c", "light": "#6d727c", "wood": "#7a4a26", "tan": "#b0935f", "red": "#ff3040", "glass": "#4fc8ff", "brass": "#d8a63a"}


def dump(path, data):
    with open(A + path, "w") as f:
        json.dump(data, f, indent="\t")
        f.write("\n")


def palette():
    image = Image.new("RGB", (32, 32))
    for i, c in enumerate(COLORS.values()):  # 8 x 8 each, a little brighter at the top edge like worn metal
        for x in range(8):
            for y in range(8):
                k = 1.35 if y == 0 else 1.12 if (x + y) % 5 == 0 else 1
                rgb = [min(255, int(int(c[n:n + 2], 16) * k)) for n in (1, 3, 5)]
                image.putpixel((i % 4 * 8 + x, i // 4 * 8 + y), tuple(rgb))
    image.save(A + "textures/item/guns.png")


def box(x, y, z, w, h, d, color, tilt=0):
    """Centred on x; y and z are its lowest corner. tilt: leans back about its own top, in degrees."""
    i = list(COLORS).index(color)
    u, v = i % 4 * 4, i // 4 * 4
    side = lambda a, b: {"uv": [u, v, u + min(4, max(0.5, a / 2)), v + min(4, max(0.5, b / 2))], "texture": "#0"}
    e = {"from": [8 + x - w / 2, y, z], "to": [8 + x + w / 2, y + h, z + d],
         "faces": {"north": side(w, h), "south": side(w, h), "east": side(d, h), "west": side(d, h), "up": side(w, d), "down": side(w, d)}}
    if tilt:
        e["rotation"] = {"origin": [8, y + h, z + d / 2], "axis": "x", "angle": tilt}
    return e


GUNS = {
    "pistol": [box(0, 8, 2, 1.4, 1.6, 9, "steel"), box(0, 7, 3, 1.2, 1, 7, "dark"), box(0, 3.2, 8, 1.2, 4, 2.4, "dark", 22.5), box(0, 9.6, 2.4, 0.3, 0.4, 0.6, "light"), box(0, 9.6, 10, 0.9, 0.4, 0.5, "light"),
               box(0, 8.4, 1.6, 0.8, 0.8, 0.5, "dark"), box(0, 5.8, 6, 0.4, 0.3, 2, "steel"), box(0, 5.8, 5.8, 0.4, 1.2, 0.3, "steel"), box(0.75, 8.6, 5, 0.1, 0.7, 2, "light"), box(0, 6.2, 7, 0.3, 0.9, 0.3, "light")],
    "smg": [box(0, 7, 0, 1.8, 2.6, 11, "steel"), box(0, 7.6, -3, 0.9, 0.9, 3, "dark"), box(0, 2.6, 8, 1.3, 4.6, 2.2, "dark", 22.5), box(0, 1, 2.6, 1.1, 6.2, 1.8, "light"), box(0, 7.6, 11, 0.5, 0.5, 5, "light"), box(0, 5, 15.6, 0.7, 3.6, 0.6, "dark"),
            box(0, 9.6, 1, 0.8, 0.5, 8, "dark"), box(0, 10.1, 1.2, 0.3, 0.7, 0.4, "light"), box(0, 10.1, 8.4, 0.9, 0.7, 0.4, "light"), box(0, 5.6, 5, 0.4, 0.3, 3, "steel"), box(0.95, 8, 5, 0.1, 0.9, 2.4, "light")],
    "rifle": [box(0, 6.8, 2, 1.8, 2.8, 9, "steel"), box(0, 7, -6, 1.7, 1.9, 8, "tan"), box(0, 7.5, -12, 0.8, 0.8, 6, "dark"), box(0, 7.3, -13.4, 1.1, 1.1, 1.6, "steel"), box(0, 2.6, 8.4, 1.3, 4.4, 2.1, "tan", 22.5), box(0, 1.6, 3.2, 1.2, 5.4, 2.4, "dark", -22.5),
              box(0, 7.4, 11, 1, 1.2, 5, "dark"), box(0, 5.2, 15, 1.4, 4, 3, "tan"), box(0, 9.6, -5, 0.8, 0.5, 14, "dark"), box(0, 10.1, 4, 1.3, 1.7, 3.4, "dark"), box(0, 10.4, 3.9, 0.9, 1, 0.1, "red"), box(0, 10.1, -4.6, 0.4, 1.2, 0.5, "light"),
              box(0, 5.4, 5.6, 0.4, 0.3, 3, "steel"), box(0.95, 8, 4.6, 0.1, 0.8, 2.6, "brass"), box(0, 4.6, -3.6, 1, 2.6, 1.4, "dark")],
    "shotgun": [box(0, 7, 3, 1.8, 2.4, 7, "steel"), box(0, 8.2, -12, 1.1, 1.1, 15, "dark"), box(0, 6.9, -9, 1, 1, 12, "dark"), box(0, 6.4, -6, 1.8, 1.9, 6, "wood"), box(0, 5.8, 9.6, 1.4, 2.6, 4, "wood", 22.5), box(0, 4, 12.4, 1.5, 3.4, 6, "wood"), box(0, 3.8, 18.2, 1.6, 3.7, 0.5, "dark"),
                box(0, 9.3, -11.8, 0.3, 0.5, 0.4, "brass"), box(0, 5.6, 6, 0.4, 0.3, 2.6, "steel"), box(0.95, 7.8, 5, 0.1, 1, 2.6, "red"), box(0.95, 7.8, 8, 0.1, 0.8, 0.8, "brass")],
    "sniper": [box(0, 7, 2, 1.7, 2.2, 9, "steel"), box(0, 7.6, -14, 0.9, 0.9, 16, "dark"), box(0, 7.3, -15.8, 1.4, 1.4, 2, "steel"), box(0, 6.4, -5, 1.8, 1.7, 8, "wood"), box(0, 2.8, 9, 1.3, 4.4, 2.1, "wood", 22.5), box(0, 5, 11, 1.6, 3.6, 8, "wood"), box(0, 8.4, 12, 1.3, 0.9, 4, "dark"), box(0, 4.8, 18.8, 1.7, 4, 0.6, "dark"),
               box(0, 10.6, 0, 1.4, 1.4, 9, "dark"), box(0, 10.4, -2, 1.8, 1.8, 2.2, "steel"), box(0, 10.4, 8.6, 1.7, 1.7, 1.6, "steel"), box(0, 10.7, -2.1, 1.2, 1.2, 0.1, "glass"), box(0, 10.7, 10.2, 1.1, 1.1, 0.1, "glass"), box(0, 9.2, 2, 0.8, 1.5, 0.8, "light"), box(0, 9.2, 6.4, 0.8, 1.5, 0.8, "light"),
               box(0, 4, 4, 1.1, 3, 2.6, "dark"), box(1.3, 8.2, 8, 1.6, 0.5, 0.5, "light"), box(-0.8, 3.4, -4.6, 0.4, 3.4, 0.4, "light"), box(0.8, 3.4, -4.6, 0.4, 3.4, 0.4, "light")],
}


def guns():
    for name, boxes in GUNS.items():
        front, back = min(b["from"][2] for b in boxes), max(b["to"][2] for b in boxes)
        size = min(0.95, 15 / (back - front))  # so that it fits in a slot
        middle = 8 - (front + back) / 2
        small = {"pistol": 0.7, "smg": 0.75}.get(name, 0.8)
        dump(f"models/item/{name}.json", {
            "textures": {"0": "jollymod:item/guns", "particle": "jollymod:item/guns"}, "gui_light": "front", "elements": boxes,
            "display": {
                "gui": {"rotation": [0, 90, 0], "translation": [middle * size, 1, 0], "scale": [size] * 3},
                "ground": {"translation": [0, 3, 0], "scale": [0.5] * 3}, "fixed": {"rotation": [0, 90, 0], "scale": [size] * 3},
                "thirdperson_righthand": {"translation": [0, 2.5, 0], "scale": [small] * 3},
                "thirdperson_lefthand": {"translation": [0, 2.5, 0], "scale": [small] * 3},
                "firstperson_righthand": {"translation": [0, 3.4, -1], "scale": [0.7] * 3},
                "firstperson_lefthand": {"translation": [0, 3.4, -1], "scale": [0.7] * 3}}})
        dump(f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"jollymod:item/{name}"}})
    icon = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(icon)
    for x in (2, 7, 12):
        d.rectangle((x - 1, 6, x + 1, 13), fill="#d8a63a")
        d.line((x - 1, 6, x - 1, 13), fill="#f4cf74")
        d.rectangle((x - 1, 3, x + 1, 5), fill="#b8683a")
        d.point((x, 2), fill="#d98a58")
        d.line((x - 1, 14, x + 1, 14), fill="#8a6620")
    icon.save(A + "textures/item/bullets.png")
    dump("models/item/bullets.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "jollymod:item/bullets"}})
    dump("items/bullets.json", {"model": {"type": "minecraft:model", "model": "jollymod:item/bullets"}})


def people():
    path = A + "textures/entity/motorist_%d.png"
    armour = Image.open(path % 3).convert("RGBA")
    for x in range(armour.width):
        for y in range(armour.height):
            r, g, b, a = armour.getpixel((x, y))
            if a and (y >= 20 or x >= 64):  # not the face
                k = int((r + g + b) / 3 * 0.38 + 14)
                armour.putpixel((x, y), (k, k + 2, k + 6, a))
    armour.save(path % 5)
    for n in range(6):  # the beach's colours on the ordinary outfits
        shirt = Image.open(path % (n % 3)).convert("RGBA")
        hue = [0.92, 0.5, 0.13, 0.75, 0.35, 0.02][n]
        for x in range(shirt.width):
            for y in range(20, shirt.height):
                r, g, b, a = shirt.getpixel((x, y))
                h, s, v = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
                if not a or 0.02 < h < 0.11 and 0.25 < s < 0.62 and v > 0.55:  # skin
                    continue
                legs = x < 16
                rgb = colorsys.hsv_to_rgb((hue + (0.5 if legs else 0)) % 1, 0.3 if legs else 0.62, min(1, v * 1.1 + 0.3))
                shirt.putpixel((x, y), tuple(int(c * 255) for c in rgb) + (a,))
        shirt.save(path % (6 + n))
    clerk = Image.open(path % 9).convert("RGBA")  # an apron over the shirt
    for x in range(16, 44):
        for y in range(26, 44):
            r, g, b, a = clerk.getpixel((x, y))
            if a and 21 <= x < 32:
                k = 0.85 + 0.15 * ((x * 7 + y * 3) % 5) / 4
                clerk.putpixel((x, y), (int(220 * k), int(48 * k), int(70 * k), 255) if y > 29 or x in (23, 28) else (r, g, b, a))
    clerk.save(path % 12)
    for n in range(2):  # for the office: a dark suit, and shirt sleeves; both with a tie
        suit = Image.open(path % n).convert("RGBA")
        for x in range(suit.width):
            for y in range(20, suit.height):
                r, g, b, a = suit.getpixel((x, y))
                h, s, v = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
                if not a or 0.02 < h < 0.11 and 0.25 < s < 0.62 and v > 0.55 and not 16 <= x < 44:  # hands
                    continue
                k = 0.92 + 0.08 * ((x * 5 + y * 3) % 4) / 3
                front = 22 <= x < 30 and 26 <= y < 38
                colour = (44, 48, 62) if x < 16 else (52, 60, 84) if n == 0 else (222, 230, 240)
                if front and 24 <= x <= 27 and y < 26 + (28 - abs(x * 2 - 51)) // 3:
                    colour = (236, 238, 242)
                if front and x in (25, 26) and y < 35:
                    colour = (176, 38, 60) if n == 0 else (40, 92, 150)
                if front and y == 37:
                    colour = (28, 24, 24)
                suit.putpixel((x, y), tuple(int(c * k) for c in colour) + (255,))
        suit.save(path % (13 + n))


def computer():
    import json, random
    rnd = random.Random(4)
    case = Image.new("RGBA", (16, 16), "#23252b")
    ImageDraw.Draw(case).rectangle((0, 0, 15, 15), outline="#2f323a")
    case.save(A + "textures/block/computer_case.png")
    keys = Image.new("RGBA", (16, 16), "#1b1d22")
    for y in range(1, 15, 3):
        for x in range(1, 15, 2):
            keys.putpixel((x, y), (205, 210, 220, 255))
            keys.putpixel((x, y + 1), (150, 156, 168, 255))
    keys.save(A + "textures/block/computer_keys.png")
    # a table that fills up line by line beside a chart that moves
    frames = 12
    screen = Image.new("RGBA", (32, 32 * frames), "#0f2742")
    d = ImageDraw.Draw(screen)
    lines = [rnd.randint(6, 15) for _ in range(12)]
    for f in range(frames):
        o = 32 * f
        d.rectangle((0, o, 31, o + 3), fill="#2f7fd6")
        for x in (26, 28, 30):
            d.point((x, o + 1), fill="#ffffff")
        for i in range(f + 1):
            d.line((2, o + 6 + i * 2, 1 + lines[i], o + 6 + i * 2), fill="#bfe3ff" if i % 3 else "#7dffb0")
        for i in range(5):
            tall = 4 + int(7 * abs(((f + i * 3) % 12) / 6 - 1))
            d.rectangle((19 + i * 2, o + 18 - tall, 19 + i * 2, o + 18), fill="#ffb347" if i % 2 else "#ff5fb8")
        d.rectangle((19, o + 21, 29, o + 28), fill="#17406b")
    screen.save(A + "textures/block/computer_screen.png")
    with open(A + "textures/block/computer_screen.png.mcmeta", "w") as f:
        json.dump({"animation": {"frametime": 14}}, f)
        f.write("\n")


def stars():
    import math
    big = Image.new("RGBA", (32 * 8, 16 * 8))
    d = ImageDraw.Draw(big)
    for i, (inner, rim) in enumerate((("#ff5fb8", "#ffe9a8"), ("#2a2a3480", "#8a8a9890"))):
        def star(r):
            return [(i * 128 + 60 + math.sin(k * math.pi / 5) * r * (1 if k % 2 == 0 else 0.5), 62 - math.cos(k * math.pi / 5) * r * (1 if k % 2 == 0 else 0.5)) for k in range(10)]
        d.polygon(star(60), fill=rim)
        d.polygon(star(43), fill=inner)
    os.makedirs(A + "textures/gui", exist_ok=True)
    big.resize((32, 16), Image.LANCZOS).save(A + "textures/gui/city_star.png")


palette()
guns()
people()
computer()
stars()
