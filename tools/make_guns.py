"""Makes the guns' item files (their models come from blender/build_guns.py), the weapon wheel, the outfits of Calora's people and the stars.

    python3 tools/make_guns.py
"""
import colorsys
import json
import os

from PIL import Image, ImageDraw

A = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src/main/resources/assets/jollymod/")


def dump(path, data):
    with open(A + path, "w") as f:
        json.dump(data, f, indent="\t")
        f.write("\n")


def guns():
    dump("models/item/gun.json", {
        "textures": {"particle": "minecraft:block/iron_block"}, "gui_light": "side",
        "display": {
            "gui": {"rotation": [0, 90, 0]}, "ground": {"translation": [0, 3, 0], "scale": [0.7] * 3}, "fixed": {"rotation": [0, 90, 0]},
            "thirdperson_righthand": {"translation": [0, 2.5, 0], "scale": [0.9] * 3}, "thirdperson_lefthand": {"translation": [0, 2.5, 0], "scale": [0.9] * 3},
            "firstperson_righthand": {"translation": [0, 3.4, -1], "scale": [0.7] * 3}, "firstperson_lefthand": {"translation": [0, 3.4, -1], "scale": [0.7] * 3}}})
    for name in ("pistol", "smg", "rifle", "shotgun", "sniper"):
        dump(f"items/{name}.json", {"model": {"type": "minecraft:special", "base": "jollymod:item/gun", "model": {"type": "jollymod:gun", "gun": name}}})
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


def jensen():
    """The driver who takes players home: a 64x64 player skin with grey hair, glasses and a black leather jacket."""
    import random
    rnd = random.Random(7)
    skin = Image.new("RGBA", (64, 64))
    px = skin.putpixel

    def fill(x0, y0, w, h, colour, noise=6):
        for x in range(x0, x0 + w):
            for y in range(y0, y0 + h):
                k = rnd.randint(-noise, noise)
                px((x, y), tuple(max(0, min(255, c + k)) for c in colour) + (255,))

    face, hair, dark, leather, shine, jeans, shoe = (214, 164, 128), (176, 178, 182), (118, 120, 126), (24, 24, 27), (58, 58, 64), (26, 28, 36), (14, 14, 15)
    fill(0, 0, 32, 16, face, 3)
    fill(8, 0, 8, 8, hair, 10)  # the top
    for x0 in (0, 16):  # the sides
        fill(x0, 8, 8, 4, hair, 10)
        fill(x0 + (5 if x0 == 0 else 0), 11, 3, 2, dark, 6)
    fill(24, 8, 8, 7, hair, 10)  # the back
    fill(8, 8, 8, 1, hair, 8)
    fill(8, 9, 2, 1, hair, 8)
    fill(15, 9, 1, 1, hair, 8)
    for x in (9, 10, 13, 14):  # glasses, eyes behind them
        px((x, 11), (20, 20, 22, 255))
    for x in (9, 14):
        px((x, 12), (240, 240, 240, 255))
    for x in (10, 13):
        px((x, 12), (52, 34, 26, 255))
    for x in (8, 11, 12, 15):
        px((x, 12), (20, 20, 22, 255))
    for x in (9, 10, 13, 14):
        px((x, 13), (60, 52, 50, 255))
    fill(11, 13, 2, 1, (196, 144, 110), 2)
    fill(10, 14, 4, 1, (166, 92, 82), 2)  # a smile
    px((9, 14), (190, 134, 104, 255))
    px((14, 14), (190, 134, 104, 255))
    fill(16, 16, 24, 16, leather, 4)  # the jacket, open over a black shirt
    fill(23, 20, 2, 12, (10, 10, 11), 1)
    for y in range(20, 32):
        px((22, y), shine + (255,))
        px((25, y), (178, 182, 188, 255) if y % 2 else shine + (255,))  # the zip
    for x in (20, 21, 26, 27):  # lapels
        px((x, 21), shine + (255,))
    fill(20, 31, 8, 1, (46, 40, 34), 3)
    for x0, y0 in ((40, 16), (32, 48)):  # arms: sleeves with a seam, and hands
        fill(x0, y0, 16, 16, leather, 4)
        for x in range(x0, x0 + 16):
            if x % 4 != 3:
                px((x, y0 + 7), shine + (255,))
            px((x, y0 + 12), shine + (255,))
        fill(x0, y0 + 13, 16, 3, face, 3)
        fill(x0 + 8, y0, 4, 4, face, 3)
    for x0, y0 in ((0, 16), (16, 48)):
        fill(x0, y0, 16, 16, jeans, 4)
        fill(x0, y0 + 13, 16, 3, shoe, 2)
        fill(x0 + 8, y0, 4, 4, shoe, 2)
    skin.save(A + "textures/entity/jensen.png")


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


def wheel():
    """One of the wheel's six slices, pointing up."""
    big = Image.new("RGBA", (1024, 1024), (255, 255, 255, 0))
    d = ImageDraw.Draw(big)
    d.pieslice((8, 8, 1016, 1016), -119, -61, fill="#ffffffff")
    d.ellipse((222, 222, 802, 802), fill=(255, 255, 255, 0))
    small = big.resize((256, 256), Image.LANCZOS)
    Image.merge("RGBA", [Image.new("L", small.size, 255)] * 3 + [small.getchannel("A")]).save(A + "textures/gui/weapon_slice.png")



def scope():
    big = Image.new("RGBA", (1024, 1024), (0, 0, 0, 255))
    d = ImageDraw.Draw(big)
    for r in range(480, 440, -1):  # the edge of the picture in it is dark and soft
        d.ellipse((512 - r, 512 - r, 512 + r, 512 + r), fill=(0, 0, 0, int(255 * ((r - 440) / 40) ** 1.5)))
    d.ellipse((72, 72, 952, 952), fill=(0, 0, 0, 0))
    for a, b, w in ((72, 330, 9), (330, 500, 3)):  # thick lines that end in hairlines, and marks for far shots
        for lo, hi in ((a, b), (1024 - b, 1024 - a)):
            d.rectangle((lo, 512 - w // 2, hi, 512 + w // 2), fill=(0, 0, 0, 255))
            d.rectangle((512 - w // 2, lo, 512 + w // 2, hi), fill=(0, 0, 0, 255))
    for i in range(1, 4):
        d.rectangle((512 - 26 + i * 6, 512 + i * 44 - 1, 512 + 26 - i * 6, 512 + i * 44 + 1), fill=(0, 0, 0, 255))
    d.ellipse((509, 509, 515, 515), fill=(255, 40, 30, 255))
    big.resize((512, 512), Image.LANCZOS).save(A + "textures/gui/scope.png")


guns()
wheel()
scope()
people()
jensen()
computer()
stars()
