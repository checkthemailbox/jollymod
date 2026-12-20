"""Builds the Christmas mobs, their drops and the green apple plant in jolly_models.blend, animates the mobs, and exports it all.

    blender --background blender/jolly_models.blend --python blender/build_mobs.py

Each mob is a scene of boxes (1 unit = 1 pixel) hanging from empties (the bones), with "walk", "idle" and (for the
hostile ones) "attack" actions, baked per frame into assets/jollymod/jollymodels/NAME.json for JollyModel.
Everything below is written in the exported space: x = the mob's left, y up, front = -z, angles in degrees about
those axes. There a positive x turn swings a hanging limb forwards and tips a head up.
Blender space: (x, -z, y), euler order XZY = (x, -z, y), which is exactly a ModelPart's rotation.
"""
import json
import math
import os
import random

import bpy

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "src/main/resources/assets/jollymod")
FPS = 20


def to_blender(v):
    return (v[0], -v[2], v[1])


def from_blender(v):
    return (v[0], v[2], -v[1])


class Build:
    def __init__(self, name):
        self.name = name
        scene_name = "Jolly" + "".join(w.capitalize() for w in name.split("_"))
        old = bpy.data.scenes.get(scene_name)
        if old:
            for ob in list(old.objects):
                bpy.data.objects.remove(ob, do_unlink=True)
            bpy.data.scenes.remove(old)
        self.scene = bpy.data.scenes.new(scene_name)
        self.scene.render.fps = FPS
        self.at, self.parts, self.objects, self.anims = {}, [], {}, {}
        self.count = 0
        self.bone("root", None, (0, 0, 0))

    def _add(self, name, parent, at, data, rot):
        ob = bpy.data.objects.new(f"{self.name}.{name}", data)
        self.scene.collection.objects.link(ob)
        origin = self.at[parent] if parent else (0, 0, 0)
        ob.location = to_blender([a - b for a, b in zip(at, origin)])
        ob.rotation_mode = 'XZY'
        ob.rotation_euler = to_blender([math.radians(r) for r in rot])
        if parent:
            ob.parent = self.objects[parent]
        self.objects[name], self.at[name] = ob, at
        return ob

    def bone(self, name, parent, at):
        self._add(name, parent, at, None, (0, 0, 0)).empty_display_size = 2
        self.parts.append({"name": name, "parent": parent})

    def box(self, parent, at, size, color, rot=(0, 0, 0), glow=False):
        """A box centred on `at` (model coordinates, like every position here)."""
        name = f"{parent}_{self.count}"
        self.count += 1
        x, y, z = size[0] / 2, size[2] / 2, size[1] / 2
        me = bpy.data.meshes.new(f"{self.name}.{name}")
        me.from_pydata([(sx * x, sy * y, sz * z) for sx in (-1, 1) for sy in (-1, 1) for sz in (-1, 1)], [],
                       [(0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3)])
        me.materials.append(material(color, glow))
        self._add(name, parent, at, me, rot)
        self.parts.append({"name": name, "parent": parent, "size": size, "color": color, "glow": glow})

    def pair(self, parent, at, size, color, rot=(0, 0, 0), glow=False):
        """The same box on both sides."""
        self.box(parent, at, size, color, rot, glow)
        self.box(parent, (-at[0], at[1], at[2]), size, color, (rot[0], -rot[1], -rot[2]), glow)

    def action(self, name, frames, tracks):
        """tracks: {bone: {"rx"|"ry"|"rz"|"x"|"y"|"z": [(frame, offset from rest), ...]}}"""
        self.anims[name] = {"fps": FPS, "frames": frames, "tracks": {}}
        axis = {"x": (0, 1), "y": (2, 1), "z": (1, -1)}  # our axis -> blender index, sign
        for bone, channels in tracks.items():
            ob = self.objects[bone]
            rest = (ob.location.copy(), ob.rotation_euler.copy())
            ob.animation_data_clear()
            ad = ob.animation_data_create()
            ad.action = bpy.data.actions.new(f"{self.name}.{bone}.{name}")
            ad.action.use_fake_user = True
            for channel, keys in channels.items():
                i, sign = axis[channel[-1]]
                path = "rotation_euler" if channel[0] == "r" else "location"
                base = rest[1][i] if channel[0] == "r" else rest[0][i]
                for frame, value in keys:
                    getattr(ob, path)[i] = base + sign * (math.radians(value) if channel[0] == "r" else value)
                    ob.keyframe_insert(path, index=i, frame=frame)
            samples = []
            view = self.scene.view_layers[0]
            for f in range(frames):
                self.scene.frame_set(f)
                view.update()
                samples.append([round(v, 4) for v in (*from_blender(ob.location), *from_blender(ob.rotation_euler))])
            self.anims[name]["tracks"][bone] = samples
            # back to the rest pose, so the next action is measured from it; "walk" is put back on at the end
            kept = ad.action
            ob.animation_data_clear()
            ob.location, ob.rotation_euler = rest
            if name == "walk":
                self.walk = getattr(self, "walk", []) + [(ob, kept)]

    def export(self):
        out = []
        for p in self.parts:
            ob = self.objects[p["name"]]
            e = {"name": p["name"], "parent": p["parent"], "pivot": [round(v, 4) for v in from_blender(ob.location)],
                 "rot": [round(v, 4) for v in from_blender(ob.rotation_euler)]}
            if "size" in p:
                e |= {"size": list(p["size"]), "color": p["color"], "glow": p["glow"]}
            out.append(e)
        path = os.path.join(ASSETS, "jollymodels", self.name + ".json")
        with open(path, "w") as fh:
            json.dump({"source": f"Blender scene '{self.scene.name}' (blender/build_mobs.py)", "parts": out, "animations": self.anims},
                      fh, separators=(",", ":"))
        for ob, action in getattr(self, "walk", []):
            ad = ob.animation_data_create()
            ad.action = action
            if hasattr(ad, "action_slot") and action.slots:
                ad.action_slot = action.slots[0]
        self.scene.frame_start, self.scene.frame_end = 0, self.anims["walk"]["frames"] - 1 if self.anims else 1
        print(self.name, len(out), "parts", {k: v["frames"] for k, v in self.anims.items()})


def material(color, glow):
    name = f"Jolly {color}{' glow' if glow else ''}"
    m = bpy.data.materials.get(name)
    if not m:
        m = bpy.data.materials.new(name)
        rgb = [((int(color[i:i + 2], 16) / 255) ** 2.2) for i in (1, 3, 5)] + [1]
        m.diffuse_color = rgb
        m.use_nodes = True
        bsdf = next(n for n in m.node_tree.nodes if n.type == 'BSDF_PRINCIPLED')
        bsdf.inputs["Base Color"].default_value = rgb
        bsdf.inputs["Roughness"].default_value = 0.9
        if glow:
            bsdf.inputs["Emission Color"].default_value = rgb
            bsdf.inputs["Emission Strength"].default_value = 2
    return m


def wave(frames, amount, phase=0.0, cycles=1, bias=0.0):
    """Keys of a smooth loop: a sine sampled at 8 points per cycle."""
    n = 8 * cycles
    return [(frames * i / n, bias + amount * math.sin(2 * math.pi * (i / 8 + phase))) for i in range(n + 1)]


RED, WHITE, GREEN, GOLD, BLACK = "#c62828", "#f4f4f0", "#2e7d32", "#f2c230", "#1d1d22"
BULBS = ["#ff3b30", "#ffd60a", "#34c759", "#3aa0ff", "#ff6ad5"]


def santa_hat(b, bone, top, width, tilt=1):
    """A floppy hat sitting on y = top, centred on the bone's x/z as given."""
    x, y, z = top
    b.box(bone, (x, y + 0.7, z), (width + 1, 1.6, width + 1), WHITE)
    b.box(bone, (x, y + 2.4, z), (width - 0.6, 2, width - 0.6), RED)
    b.box(bone, (x + 0.6 * tilt, y + 4.1, z + 0.3), (width - 2.4, 1.6, width - 2.4), "#b71f1f")
    b.box(bone, (x + 1.8 * tilt, y + 5.1, z + 0.6), (2.2, 1.4, 1.8), RED, (0, 0, -25 * tilt))
    b.box(bone, (x + 3.4 * tilt, y + 4.5, z + 0.6), (1.9, 1.9, 1.9), WHITE)


# ---------------------------------------------------------------- animals

def penguin():
    b = Build("penguin")
    dark, belly, orange = "#23262f", "#f1f3f5", "#f39a1f"
    b.bone("body", "root", (0, 1.5, 0))
    b.box("body", (0, 6, 0), (8, 9, 7), dark)
    b.box("body", (0, 5.6, -3.4), (6, 7.6, 1), belly)
    b.box("body", (0, 1.7, 0.2), (7, 1.2, 6), "#1b1d24")
    b.box("body", (0, 2.6, 4), (3, 1.2, 2.4), dark, (-20, 0, 0))
    # striped scarf, its end hanging down the chest
    for i, z in enumerate((-4.1, 3.7)):
        b.box("body", (0, 10.6, z), (8.2, 1.7, 0.9), RED)
    b.pair("body", (4.1, 10.6, -0.2), (0.9, 1.7, 8.4), RED)
    for i in range(4):
        b.box("body", (2.2, 9.3 - i * 1.3, -4.4), (1.9, 1.3, 0.7), WHITE if i % 2 == 0 else RED)
    b.bone("head", "body", (0, 11, 0))
    b.box("head", (0, 13.6, 0), (6.4, 5.4, 6), dark)
    b.box("head", (0, 12.9, -2.9), (5, 3.4, 0.7), belly)
    b.pair("head", (1.5, 14.6, -2.95), (2, 1.8, 0.6), belly)
    b.pair("head", (1.6, 14.3, -3.3), (0.9, 1.1, 0.3), "#0c0c10")
    b.pair("head", (1.85, 14.65, -3.48), (0.35, 0.35, 0.1), "#ffffff")
    b.box("head", (0, 13, -3.9), (2.2, 0.8, 1.9), orange)
    b.box("head", (0, 12.35, -3.6), (1.6, 0.5, 1.3), "#d67f10")
    b.pair("head", (2.6, 12.9, -3.2), (0.9, 0.7, 0.3), "#f7a8b0")
    santa_hat(b, "head", (0, 16.2, 0), 5.6)
    for s, n in ((1, "l"), (-1, "r")):
        b.bone("arm_" + n, "body", (4.1 * s, 9.6, 0))
        b.box("arm_" + n, (4.6 * s, 6.6, 0.2), (1, 6.4, 4), dark)
        b.box("arm_" + n, (4.7 * s, 3.3, 0.5), (0.8, 1.2, 2.6), "#1b1d24")
        b.bone("leg_" + n, "root", (2 * s, 2, 0))
        b.box("leg_" + n, (2 * s, 0.5, -1), (3, 1, 4.4), orange)
        for t in (-1, 0, 1):
            b.box("leg_" + n, ((2 + t * s) * s, 0.4, -3.5), (0.7, 0.8, 1), "#d67f10")
        b.box("leg_" + n, (2 * s, 1.4, 0), (1.4, 1.2, 1.4), orange)
    b.action("walk", 20, {  # a waddle: the whole body rolls over the foot it stands on
        "body": {"rz": wave(20, 11), "ry": wave(20, 7, 0.25), "y": wave(20, 0.4, 0.125, 2)},
        "head": {"rz": wave(20, -7)},
        "leg_l": {"rx": wave(20, 32), "y": wave(20, 0.7, 0.25, 1, 0.3)},
        "leg_r": {"rx": wave(20, -32), "y": wave(20, -0.7, 0.25, 1, 0.3)},
        "arm_l": {"rz": wave(20, 12, 0.1, 2, 24)}, "arm_r": {"rz": wave(20, -12, 0.1, 2, -24)}})
    b.action("idle", 60, {
        "body": {"y": wave(60, 0.12, 0, 2)},
        "head": {"rz": wave(60, 3)},
        "arm_l": {"rz": [(0, 4), (28, 5), (33, 38), (38, 8), (43, 38), (48, 5), (60, 4)]},
        "arm_r": {"rz": [(0, -4), (28, -5), (33, -38), (38, -8), (43, -38), (48, -5), (60, -4)]}})
    b.export()


def reindeer():
    b = Build("reindeer")
    fur, light, dark, horn = "#8a5a34", "#d9bd97", "#5a3820", "#c9a876"
    b.bone("body", "root", (0, 13, 0))
    b.box("body", (0, 16, 0.5), (8.4, 8, 16), fur)
    b.box("body", (0, 11.9, 0.5), (7, 1, 14), light)
    b.box("body", (0, 16.2, -7.6), (7.4, 7.4, 2), light)
    # saddle blanket with a white trim and gold buttons
    b.box("body", (0, 20.3, 1.5), (9, 0.8, 8.4), RED)
    b.pair("body", (4.5, 17.4, 1.5), (0.6, 6, 8.4), RED)
    b.pair("body", (4.6, 14.6, 1.5), (0.7, 1, 8.8), WHITE)
    b.pair("body", (4.85, 17.6, 1.5), (0.4, 1.6, 1.6), GOLD)
    b.bone("tail", "body", (0, 19, 8.4))
    b.box("tail", (0, 18.4, 9.5), (2.6, 3, 2.4), light, (25, 0, 0))
    b.bone("head", "body", (0, 18.5, -7.5))
    b.box("head", (0, 21, -9.2), (4.6, 8.4, 4.4), light, (-18, 0, 0))
    b.box("head", (0, 18.9, -9), (5.6, 1.4, 5.6), GREEN, (-18, 0, 0))  # collar with a bell
    b.box("head", (0, 17.6, -11.9), (1.9, 1.9, 1.7), GOLD)
    b.box("head", (0, 16.6, -11.9), (0.9, 0.5, 0.8), "#9c7612")
    b.box("head", (0, 26.6, -11.4), (5.4, 5.2, 6), fur)
    b.box("head", (0, 25.4, -15.6), (3.8, 3.4, 3.6), light)
    b.box("head", (0, 26.6, -17.4), (1.9, 1.6, 1.2), "#ff2d20", glow=True)
    b.pair("head", (2.75, 27.3, -13), (0.3, 1.4, 1.2), "#17110c")
    b.pair("head", (2.95, 27.7, -13.3), (0.1, 0.45, 0.4), "#ffffff")
    b.pair("head", (4.2, 28.4, -9.8), (3.2, 1.8, 0.9), fur, (0, -15, 20))
    b.pair("head", (4.3, 28.3, -10.3), (2.2, 1, 0.3), light, (0, -15, 20))
    # antlers wound with fairy lights
    for s in (1, -1):
        b.box("head", (2.3 * s, 31.3, -10.2), (1.1, 5, 1.1), horn, (0, 0, -18 * s))
        b.box("head", (4.8 * s, 34.6, -9.6), (1, 5.4, 1), horn, (0, 0, -42 * s))
        b.box("head", (7, 37.8, -9.2) if s > 0 else (-7, 37.8, -9.2), (0.9, 4, 0.9), horn, (0, 0, -8 * s))
        b.box("head", (2.6 * s, 32, -12), (0.9, 0.9, 3.6), horn, (20, 0, 0))
        b.box("head", (4.2 * s, 36.4, -9.8), (0.9, 3.6, 0.9), horn, (0, 0, 12 * s))
        b.box("head", (6.8 * s, 34.8, -9.6), (3, 0.9, 0.9), horn, (0, 0, 25 * s))
        for i, at in enumerate(((2.6, 29.8, -11.1), (3.5, 33, -10.9), (2.6, 33.2, -13.6), (4, 38.6, -9.8), (6.9, 40.2, -9.2), (8.6, 35.8, -9.6))):
            b.box("head", (at[0] * s, at[1], at[2]), (1.1, 1.3, 1.1), BULBS[(i + (s > 0)) % 5], glow=True)
    for n, x, z in (("leg_fl", 2.7, -5.6), ("leg_fr", -2.7, -5.6), ("leg_bl", 2.7, 6.4), ("leg_br", -2.7, 6.4)):
        b.bone(n, "root", (x, 12.5, z))
        b.box(n, (x, 9.4, z), (2.9, 6.6, 3.2), fur)
        b.box(n, (x, 4.2, z), (2, 5, 2.2), light)
        b.box(n, (x, 1, z - 0.2), (2.5, 2, 2.9), "#2c1d13")
    b.action("walk", 20, {
        "leg_fl": {"rx": wave(20, 34)}, "leg_br": {"rx": wave(20, 34, 0.05)},
        "leg_fr": {"rx": wave(20, -34)}, "leg_bl": {"rx": wave(20, -34, 0.05)},
        "body": {"y": wave(20, 0.5, 0.125, 2), "rz": wave(20, 1.6)},
        "head": {"rx": wave(20, 5, 0, 2)}, "tail": {"rx": wave(20, 14, 0, 2)}})
    b.action("idle", 80, {
        "body": {"y": wave(80, 0.15, 0, 2)},
        "head": {"rx": [(0, 0), (20, 3), (34, -3), (60, 2), (80, 0)], "rz": wave(80, 2.5)},
        "tail": {"ry": [(0, 0), (40, 0), (44, 28), (48, -28), (52, 28), (56, -28), (60, 0), (80, 0)]}})
    b.export()


def hedgehog():
    b = Build("christmas_hedgehog")
    skin, dark = "#d8b48a", "#6b4a2f"
    greens = ["#1f5d2a", "#2a7636", "#379146"]
    b.bone("body", "root", (0, 2, 0))
    b.box("body", (0, 4, 0.5), (7.4, 5, 9.6), skin)
    b.box("body", (0, 5.6, 1), (8.8, 5.2, 9.2), greens[0])
    b.box("body", (0, 8.4, 1.2), (6.8, 1.4, 7.4), greens[1])
    # the spines are fir twigs, in rows that lean backwards
    for row in range(5):
        z = -3.2 + row * 2.1
        for col in range(-2, 3):
            h = 3.4 - abs(col) * 0.3
            b.box("body", (col * 1.75, 8.6 - abs(col) * 0.75, z), (0.9, h, 0.9), greens[(row + col) % 3], (28, 0, -col * 22))
        b.pair("body", (4.7, 5 + (row % 2) * 1.2, z), (2, 0.9, 0.9), greens[(row + 1) % 3], (0, -25, 18))
    for i, (x, y, z) in enumerate(((-2.6, 9.6, -2), (2.2, 10, -0.6), (-0.6, 10.7, 1), (3.4, 8.9, 2.4), (-3.2, 9.1, 3), (1.2, 10.4, 4), (4.9, 6.6, -0.6), (-4.9, 6.8, 1.2))):
        b.box("body", (x, y, z), (1.4, 1.4, 1.4), BULBS[i % 5], glow=True)
        b.box("body", (x, y + 0.9, z), (0.6, 0.5, 0.6), GOLD)
    # a star on top, like on a tree
    b.box("body", (0, 10.9, -1.4), (1.1, 3.4, 0.7), "#ffd84a", glow=True)
    b.box("body", (0, 11.1, -1.4), (3.4, 1.1, 0.7), "#ffd84a", glow=True)
    b.box("body", (0, 11, -1.4), (2, 2, 0.9), "#ffe98a", (0, 0, 45), glow=True)
    b.bone("head", "body", (0, 4.4, -4.2))
    b.box("head", (0, 4.4, -5.6), (5.4, 4.4, 3.2), skin)
    b.box("head", (0, 3.8, -7.8), (3, 2.6, 2), skin)
    b.box("head", (0, 3.6, -9.2), (1.8, 1.6, 1.2), "#c79e73")
    b.box("head", (0, 4.2, -9.9), (1.2, 1, 0.8), "#1a1412")
    b.pair("head", (1.7, 5, -7.3), (0.9, 1.1, 0.3), "#120d0b")
    b.pair("head", (1.95, 5.3, -7.48), (0.3, 0.3, 0.1), "#ffffff")
    b.pair("head", (2.5, 6.8, -5.4), (1.5, 1.5, 0.8), dark)
    b.pair("head", (2.2, 3.6, -7.3), (0.9, 0.6, 0.2), "#f0a09a")
    for n, x, z in (("leg_fl", 2.3, -2.6), ("leg_fr", -2.3, -2.6), ("leg_bl", 2.3, 3.8), ("leg_br", -2.3, 3.8)):
        b.bone(n, "root", (x, 2.2, z))
        b.box(n, (x, 1.1, z - 0.2), (1.6, 2.2, 1.9), dark)
    b.action("walk", 20, {  # quick little steps
        "leg_fl": {"rx": wave(20, 38, 0, 2)}, "leg_br": {"rx": wave(20, 38, 0, 2)},
        "leg_fr": {"rx": wave(20, -38, 0, 2)}, "leg_bl": {"rx": wave(20, -38, 0, 2)},
        "body": {"y": wave(20, 0.25, 0.1, 2), "rz": wave(20, 4, 0, 2)}, "head": {"rx": wave(20, 5, 0.25, 2)}})
    b.action("idle", 60, {  # sniffing
        "body": {"y": wave(60, 0.1, 0, 2)},
        "head": {"rx": [(0, 0), (12, 10), (16, 5), (20, 11), (24, 5), (28, 10), (40, 0), (60, 0)], "ry": wave(60, 7)}})
    b.export()


def walrus():
    b = Build("candy_cane_walrus")
    hide, light, dark = "#8c6152", "#a87c6a", "#6d4739"
    b.bone("body", "root", (0, 1, 2))
    b.box("body", (0, 7, 1), (14, 12, 13), hide)
    b.box("body", (0, 8, -5.6), (12.4, 12.4, 5), hide)
    b.box("body", (0, 1.4, 0), (12, 1.4, 14), light)
    b.box("body", (0, 5.5, 9.6), (10.6, 8.6, 6), hide)
    for i, (x, y, z) in enumerate(((7.05, 9, 3), (7.05, 5, -1), (-7.05, 8, 0), (-7.05, 4.6, 4))):
        b.box("body", (x, y, z), (0.3, 2, 2.6), dark)
    # a holly wreath round the neck
    for k in range(12):
        a = 2 * math.pi * k / 12
        b.box("body", (7 * math.cos(a), 9 + 6.8 * math.sin(a), -8), (3.6, 2.4, 2.2), [GREEN, "#24692b"][k % 2], (0, 0, math.degrees(a) + 90))
        if k % 3 == 0:
            b.box("body", (7.2 * math.cos(a + 0.26), 9 + 7 * math.sin(a + 0.26), -9.3), (1.3, 1.3, 0.9), "#e02020")
    b.bone("head", "body", (0, 10.5, -8.4))
    b.box("head", (0, 11.4, -11.4), (9, 8.4, 6.4), hide)
    b.box("head", (0, 15.2, -11), (7, 1.4, 5), light)
    b.pair("head", (2.3, 9.6, -15.4), (4.4, 4.4, 2.6), light)
    b.box("head", (0, 12.2, -15), (3.2, 1.8, 1.6), "#2b1a16")
    b.pair("head", (3.1, 13.3, -14.7), (1.2, 1.4, 0.4), "#0f0a09")
    b.pair("head", (3.4, 13.7, -14.92), (0.4, 0.4, 0.1), "#ffffff")
    for x in (1.2, 2.6, 4):
        for y in (8.6, 10.2):
            b.pair("head", (x, y, -17.2), (0.3, 0.3, 1.3), "#f3e7d8", (10, 0, 0))
    # candy cane tusks
    for i in range(6):
        b.pair("head", (2.5, 7.2 - i * 1.15, -15.6 - i * 0.12), (1.7 - i * 0.12, 1.2, 1.7 - i * 0.12), RED if i % 2 else WHITE)
    for s, n in ((1, "l"), (-1, "r")):
        b.bone("arm_" + n, "root", (6 * s, 4, -4))
        b.box("arm_" + n, (8.2 * s, 2.4, -4.4), (6, 1.6, 5), dark, (0, 0, -22 * s))
        b.box("arm_" + n, (11.2 * s, 0.8, -5), (3, 1.2, 6), dark)
    b.bone("tail", "body", (0, 3.4, 12))
    b.box("tail", (0, 2.8, 13.6), (7, 4, 4), hide)
    b.pair("tail", (3, 1.6, 17.4), (4.4, 1.3, 5.4), dark, (0, 22, 0))
    b.action("walk", 24, {  # hauls itself along on its flippers
        "body": {"rx": wave(24, 5), "y": wave(24, 0.9, 0.2, 1, 0.9)},
        "head": {"rx": wave(24, -7, 0.1)},
        "arm_l": {"ry": wave(24, 26, 0.25), "rz": wave(24, 12)}, "arm_r": {"ry": wave(24, -26, 0.25), "rz": wave(24, -12)},
        "tail": {"rx": wave(24, 12, 0.5), "ry": wave(24, 8, 0.25)}})
    b.action("idle", 80, {
        "body": {"y": wave(80, 0.25, 0, 2, 0.25)},
        "head": {"rx": [(0, 0), (30, 2), (40, 14), (52, 14), (60, 0), (80, 0)], "rz": wave(80, 3)},
        "tail": {"rx": [(0, 0), (50, 0), (56, 18), (62, 0), (68, 18), (74, 0), (80, 0)]}})
    b.export()


# ---------------------------------------------------------------- hostile

def gingerbread():
    b = Build("gingerbread_man")
    dough, edge, icing = "#b5702f", "#8f5321", "#fbf6ec"
    b.bone("body", "root", (0, 8, 0))
    b.box("body", (0, 12, 0), (8, 8.4, 3.2), dough)
    b.box("body", (0, 8.2, 0), (6.8, 1, 3), edge)
    for i, c in enumerate(("#e0312b", "#3fae49", "#8e44ad")):
        b.box("body", (0, 14.6 - i * 2.3, -1.9), (1.5, 1.3, 0.9), c)
        b.box("body", (-0.3, 15 - i * 2.3, -2.4), (0.4, 0.3, 0.1), "#ffffff")
    b.box("body", (0, 16.1, -0.1), (5, 1.3, 3.8), RED)  # bow tie
    b.pair("body", (1.9, 16.1, -2.1), (2.2, 2.2, 0.6), RED, (0, 0, 12))
    b.box("body", (0, 16.1, -2.3), (1, 1.2, 0.7), GOLD)
    b.bone("head", "body", (0, 16.4, 0))
    # a round head with a bite taken out of its upper left
    b.box("head", (0, 20.4, 0), (9.6, 4.6, 3.2), dough)
    b.box("head", (0, 17.6, 0), (7, 1.4, 3), dough)
    b.box("head", (-1.6, 23.4, 0), (5.6, 1.6, 3.1), dough)
    b.box("head", (-1.8, 24.6, 0), (3.6, 1, 2.9), dough)
    b.box("head", (1.9, 22.9, 0), (1.4, 0.8, 2.8), edge)
    b.box("head", (3.2, 22.6, 0), (1, 0.6, 2.6), "#d89a5b")
    for x, y, w, h in ((-2, 25, 3, 0.5), (-4.2, 23.7, 1.6, 0.5), (-4.7, 20.6, 0.5, 4), (4.7, 20.2, 0.5, 3.6), (-3.9, 17.7, 1.6, 0.5), (3.9, 17.7, 1.6, 0.5), (0, 17.1, 5, 0.5)):
        b.box("head", (x, y, -1.7), (w, h, 0.5), icing)
    b.pair("head", (2, 21.2, -1.75), (1.9, 1.7, 0.5), "#1a0f0a")
    b.pair("head", (1.9, 21.1, -2.05), (0.9, 0.9, 0.2), "#ff3b1f", glow=True)
    b.pair("head", (2.1, 22.5, -1.9), (2.6, 0.6, 0.5), icing, (0, 0, 22))
    b.box("head", (0, 18.9, -1.75), (4.6, 1.3, 0.4), "#2a120a")
    for x in (-1.7, -0.6, 0.6, 1.7):
        b.box("head", (x, 19.2 if x in (-1.7, 0.6) else 18.6, -1.95), (0.8, 0.7, 0.3), icing)
    for s, n in ((1, "l"), (-1, "r")):
        b.bone("arm_" + n, "body", (4 * s, 14.8, 0))
        b.box("arm_" + n, (5.2 * s, 11.6, 0), (3, 7, 3), dough, (0, 0, 8 * s))
        b.box("arm_" + n, (5.7 * s, 7.7, 0), (3.2, 1.6, 2.8), dough)
        b.box("arm_" + n, (5.6 * s, 9.2, 0), (3.5, 0.6, 3.5), icing)
        b.box("arm_" + n, (5.5 * s, 10.2, 0), (3.4, 0.5, 3.4), icing, (0, 0, 12))
        b.bone("leg_" + n, "root", (2.1 * s, 8.2, 0))
        b.box("leg_" + n, (2.2 * s, 5, 0), (3.6, 6.8, 3), dough)
        b.box("leg_" + n, (2.4 * s, 1, -0.2), (4, 2, 3.4), dough)
        b.box("leg_" + n, (2.3 * s, 2.5, 0), (4, 0.6, 3.5), icing)
        b.box("leg_" + n, (2.3 * s, 3.6, 0), (3.9, 0.5, 3.4), icing, (0, 0, 10))
    b.action("walk", 16, {  # a stiff, manic sprint
        "leg_l": {"rx": wave(16, 48)}, "leg_r": {"rx": wave(16, -48)},
        "arm_l": {"rx": wave(16, -50), "rz": wave(16, 6, 0, 1, 12)}, "arm_r": {"rx": wave(16, 50), "rz": wave(16, 6, 0, 1, -12)},
        "body": {"y": wave(16, 0.7, 0.125, 2, 0.5), "rz": wave(16, 5), "rx": [(0, -8), (16, -8)]},
        "head": {"rz": wave(16, -9), "rx": [(0, 6), (16, 6)]}})
    b.action("idle", 40, {
        "body": {"rz": wave(40, 2.5), "y": wave(40, 0.15, 0, 2)}, "head": {"rz": [(0, 0), (10, 8), (14, 8), (17, -8), (32, -8), (36, 0), (40, 0)]},
        "arm_l": {"rz": wave(40, 4, 0, 1, 8)}, "arm_r": {"rz": wave(40, 4, 0, 1, -8)}})
    b.action("attack", 10, {  # both fists down
        "arm_l": {"rx": [(0, 0), (3, 165), (6, 35), (9, 0)]}, "arm_r": {"rx": [(0, 0), (3, 165), (6, 35), (9, 0)]},
        "body": {"rx": [(0, 0), (3, 12), (6, -22), (9, 0)]}, "head": {"rx": [(0, 0), (3, 14), (6, -10), (9, 0)]}})
    b.export()


def snowman():
    b = Build("frostbite_snowman")
    snow, shade, ice, coal, wood = "#eef6fb", "#cfe2ee", "#9fd8f5", "#17181d", "#5b3d26"
    b.bone("base", "root", (0, 0, 0))
    b.box("base", (0, 5, 0), (13, 8, 13), snow)
    b.box("base", (0, 5, 0), (14, 5.4, 11), snow)
    b.box("base", (0, 5, 0), (11, 5.4, 14), snow)
    b.box("base", (0, 0.6, 0), (11, 1.2, 11), shade)
    for k in range(8):  # icicles frozen round the hem
        a = 2 * math.pi * k / 8 + 0.3
        b.box("base", (6.6 * math.cos(a), 8.6, 6.6 * math.sin(a)), (1, 2.4 + k % 3 * 0.8, 1), ice, (0, 0, 0))
    b.bone("body", "base", (0, 9.4, 0))
    b.box("body", (0, 13, 0), (10, 7.6, 10), snow)
    b.box("body", (0, 13, 0), (10.8, 5, 8.6), snow)
    b.box("body", (0, 13, 0), (8.6, 5, 10.8), snow)
    for y in (11, 13.2, 15.4):
        b.box("body", (0, y, -5.5), (1.3, 1.3, 0.8), coal)
    # ragged blue scarf
    b.box("body", (0, 17.2, 0), (9.6, 1.8, 9.6), "#274b8f")
    for i in range(4):
        b.box("body", (-2.8, 15.6 - i * 1.5, -5.6), (2.2, 1.5, 0.8), "#274b8f" if i % 2 else "#dfe8f5")
    b.bone("head", "body", (0, 17.6, 0))
    b.box("head", (0, 21.3, 0), (8, 7, 8), snow)
    b.box("head", (0, 21.3, 0), (8.7, 4.8, 6.8), snow)
    b.pair("head", (2, 22.6, -4.05), (2.2, 2, 0.5), coal)
    b.pair("head", (1.9, 22.5, -4.35), (1.1, 1.1, 0.2), "#35d6ff", glow=True)
    b.pair("head", (2.1, 24.1, -4.2), (2.8, 0.7, 0.6), coal, (0, 0, 24))
    for i in range(4):  # a tapering carrot, frozen at the tip
        b.box("head", (0, 21 - i * 0.12, -4.7 - i * 1.1), (1.7 - i * 0.38, 1.7 - i * 0.38, 1.2), "#f07d1a" if i < 3 else "#bfe9fb")
    for x, y in ((-2.6, 19.8), (-1.6, 19.1), (-0.5, 18.9), (0.6, 18.9), (1.7, 19.1), (2.7, 19.8)):
        b.box("head", (x, y, -4.15), (0.9, 0.9, 0.6), coal)
    b.pair("head", (1.1, 18.2, -4.2), (0.6, 1, 0.5), ice)
    # battered top hat with holly
    b.box("head", (0, 25.2, 0), (10.4, 0.9, 10.4), "#25262d")
    b.box("head", (0.3, 28.4, 0), (6.8, 5.8, 6.8), "#25262d", (0, 0, -5))
    b.box("head", (0.1, 26.5, 0), (7.1, 1.4, 7.1), RED, (0, 0, -5))
    b.pair("head", (1.5, 26.9, -3.8), (2.2, 1, 0.5), GREEN, (0, 0, 25))
    b.box("head", (0, 26.7, -4), (1, 1, 0.6), "#ff2a2a")
    for s, n in ((1, "l"), (-1, "r")):
        b.bone("arm_" + n, "body", (5 * s, 15, 0))
        b.box("arm_" + n, (8.6 * s, 15.6, 0), (8, 0.9, 0.9), wood, (0, 0, 10 * s))
        b.box("arm_" + n, (12.6 * s, 17.2, 0), (2.4, 0.7, 0.7), wood, (0, 0, 50 * s))
        b.box("arm_" + n, (13.2 * s, 16.2, 0), (2.6, 0.7, 0.7), wood, (0, 0, -5 * s))
        b.box("arm_" + n, (12.5 * s, 16.1, -1.1), (0.7, 0.7, 2.2), wood, (15, 0, 0))
    b.action("walk", 20, {  # no legs: it hops
        "root": {"y": [(0, 0), (3, 0), (9, 4.2), (15, 0), (20, 0)]},
        "base": {"rx": [(0, 0), (4, -5), (9, 4), (15, -2), (20, 0)]},
        "body": {"y": [(0, 0), (3, -1.5), (9, 0.6), (15, -1.3), (18, 0), (20, 0)], "rz": wave(20, 3)},
        "head": {"y": [(0, 0), (4, -1), (10, 0.7), (16, -1), (20, 0)], "rz": wave(20, -5)},
        "arm_l": {"rz": [(0, 0), (4, -10), (10, 32), (16, -10), (20, 0)]}, "arm_r": {"rz": [(0, 0), (4, 10), (10, -32), (16, 10), (20, 0)]}})
    b.action("idle", 60, {
        "body": {"rz": wave(60, 2)}, "head": {"rz": wave(60, 5, 0.2)},
        "arm_l": {"rz": wave(60, 6)}, "arm_r": {"rz": wave(60, 6, 0.4)}})
    b.action("attack", 12, {  # overarm throw
        "arm_r": {"ry": [(0, 0), (4, 55), (7, -85), (11, 0)], "rz": [(0, 0), (4, -50), (7, -10), (11, 0)]},
        "body": {"ry": [(0, 0), (4, 22), (7, -28), (11, 0)]}, "head": {"ry": [(0, 0), (4, -18), (7, 22), (11, 0)]}})
    b.export()


def nutcracker():
    b = Build("nutcracker")
    coat, trousers, skin, hair, boot = "#b3191f", "#f0ead8", "#e7b48c", "#f7f5ef", "#16161b"
    b.bone("body", "root", (0, 12, 0))
    b.box("body", (0, 18, 0), (9, 11, 5), coat)
    b.box("body", (0, 12.4, 0), (9.6, 1.6, 5.6), BLACK)
    b.box("body", (0, 12.4, -2.9), (2.2, 2, 0.5), GOLD)
    b.box("body", (0, 18, -2.6), (4, 9, 0.5), trousers)
    for y in (15, 17.4, 19.8, 22):
        b.pair("body", (2.3, y, -2.8), (1, 1, 0.6), GOLD)
        b.box("body", (0, y, -2.85), (3.6, 0.5, 0.3), GOLD)
    b.pair("body", (5.2, 23.6, 0), (3.4, 1, 5.6), GOLD)
    for x in (4, 5.2, 6.4):
        b.pair("body", (x, 22.6, 0), (0.7, 1.2, 5.4), "#d9a51c")
    b.pair("body", (2.4, 11, 2.2), (4, 3.4, 1), coat, (-8, 0, 0))
    b.bone("head", "body", (0, 23.6, 0))
    b.box("head", (0, 29, 0.2), (8, 6, 7.4), skin)
    b.box("head", (0, 25.4, 1.2), (7.4, 2, 5.4), skin)
    b.box("head", (0, 28, 3.6), (8.8, 7.4, 1.6), hair)
    b.pair("head", (4.2, 28, 1.4), (1, 6.6, 4.6), hair)
    b.pair("head", (2, 30, -3.7), (1.9, 1.7, 0.4), "#ffffff")
    b.pair("head", (1.9, 29.9, -3.95), (0.9, 1, 0.2), "#ff1f1f", glow=True)
    b.pair("head", (2, 31.5, -3.8), (2.6, 0.8, 0.6), "#3a2a20", (0, 0, 18))
    b.box("head", (0, 28.8, -4.3), (1.6, 2, 1.6), "#d99a70")
    b.pair("head", (3, 28.2, -3.65), (1.3, 1.1, 0.3), "#e2654f")
    b.pair("head", (1.5, 27.5, -4), (3, 0.9, 0.8), "#3a2a20", (0, 0, -14))
    for x in (-2.1, -0.7, 0.7, 2.1):
        b.box("head", (x, 26.4, -3.5), (1.2, 1.3, 0.5), "#ffffff")
    b.bone("jaw", "head", (0, 25.6, 0.5))  # the lever-worked jaw
    b.box("jaw", (0, 24.6, -1.7), (5.8, 1.8, 4.2), skin)
    for x in (-2.1, -0.7, 0.7, 2.1):
        b.box("jaw", (x, 25.6, -3.5), (1.2, 0.8, 0.5), "#ffffff")
    b.box("jaw", (0, 22.6, -3.4), (5, 3.4, 1.4), hair)
    b.box("jaw", (0, 20.6, -3.3), (3, 1.4, 1.2), hair)
    # tall shako
    b.box("head", (0, 32.6, -0.6), (9.4, 1, 10), BLACK)
    b.box("head", (0, 36.6, 0.2), (8.2, 7.4, 7.8), BLACK)
    b.box("head", (0, 33.6, 0.2), (8.6, 1, 8.2), GOLD)
    b.box("head", (0, 40.2, 0.2), (8.8, 0.9, 8.4), GOLD)
    b.box("head", (0, 36.8, -3.9), (2.8, 2.8, 0.5), GOLD, (0, 0, 45))
    b.box("head", (0, 42.6, -2.6), (1.8, 4.2, 1.8), RED)
    b.box("head", (0, 45, -2.6), (1.2, 1, 1.2), WHITE)
    for s, n in ((1, "l"), (-1, "r")):
        b.bone("arm_" + n, "body", (5.8 * s, 22, 0))
        b.box("arm_" + n, (6.3 * s, 18, 0), (3, 8.6, 3.6), coat)
        b.box("arm_" + n, (6.3 * s, 13.4, 0), (3.5, 1.4, 4), GOLD)
        b.box("arm_" + n, (6.3 * s, 11.9, 0), (2.8, 2, 3), trousers)
        b.bone("leg_" + n, "root", (2.3 * s, 12, 0))
        b.box("leg_" + n, (2.3 * s, 9, 0), (3.8, 6, 4), trousers)
        b.box("leg_" + n, (4.3 * s, 9, 0), (0.3, 6, 1), RED)
        b.box("leg_" + n, (2.3 * s, 3.6, 0), (4, 5, 4.2), boot)
        b.box("leg_" + n, (2.3 * s, 0.9, -0.8), (4, 1.8, 5.8), boot)
        b.box("leg_" + n, (2.3 * s, 6.2, 0), (4.3, 0.6, 4.5), GOLD)
    # sabre in the right hand, pointing ahead
    b.box("arm_r", (-6.3, 11.6, -2), (1, 1, 3.2), "#6b3f1d")
    b.box("arm_r", (-6.3, 11.6, -3.7), (1.2, 3.4, 0.7), GOLD)
    b.box("arm_r", (-6.3, 11.8, -8.6), (0.6, 1.5, 9.4), "#d5dbe2")
    b.box("arm_r", (-6.3, 12.2, -14), (0.6, 0.9, 1.8), "#f2f6fa")
    b.action("walk", 24, {  # a wooden, straight-legged march
        "leg_l": {"rx": [(0, 0), (5, 48), (8, 48), (12, 0), (18, -24), (24, 0)]}, "leg_r": {"rx": [(0, 0), (6, -24), (12, 0), (17, 48), (20, 48), (24, 0)]},
        "arm_l": {"rx": wave(24, -32)}, "arm_r": {"rx": wave(24, 14, 0, 1, 12)},
        "body": {"y": wave(24, 0.4, 0.125, 2, 0.2), "ry": wave(24, 5)},
        "head": {"ry": wave(24, -5)}, "jaw": {"rx": [(0, 0), (4, -16), (8, 0), (12, 0), (16, -16), (20, 0), (24, 0)]}})
    b.action("idle", 60, {
        "jaw": {"rx": [(0, 0), (20, 0), (23, -24), (26, 0), (29, -24), (32, 0), (60, 0)]},
        "head": {"ry": [(0, 0), (36, 0), (40, 16), (52, 16), (56, 0), (60, 0)]},
        "arm_r": {"rx": wave(60, 3, 0, 1, 8)}, "body": {"y": wave(60, 0.08, 0, 2)}})
    b.action("attack", 12, {
        "arm_r": {"rx": [(0, 8), (4, 150), (7, 40), (11, 8)], "rz": [(0, 0), (4, -18), (7, 14), (11, 0)]},
        "body": {"ry": [(0, 0), (4, -18), (7, 20), (11, 0)], "rx": [(0, 0), (4, 5), (7, -14), (11, 0)]},
        "jaw": {"rx": [(0, 0), (4, -34), (7, 0), (11, 0)]}})
    b.export()


def tree():
    b = Build("evergrim")
    bark, bark2 = "#5a3b22", "#452b17"
    greens = ["#1d5a2b", "#24692f", "#2d7b38", "#378c42"]
    b.bone("body", "root", (0, 6, 0))
    b.box("body", (0, 8, 0), (6.4, 6, 6.4), bark)
    b.box("body", (0, 8, -3.3), (2, 5, 0.4), bark2)
    tiers = [(13, 20), (18.6, 17), (24, 13.6), (29, 10)]
    for i, (y, w) in enumerate(tiers):
        bone = "body" if i < 2 else "head"
        if i == 2:
            b.bone("head", "body", (0, 21.4, 0))
        b.box(bone, (0, y, 0), (w, 3.2, w), greens[i])
        b.box(bone, (0, y + 2.6, 0), (w - 4.4, 2.4, w - 4.4), greens[i])
        for k in range(8):  # drooping branch tips with snow on them
            a = math.pi * k / 4
            r = w / 2 + (0.3 if k % 2 == 0 else 1.2)
            x, z = r * math.cos(a), r * math.sin(a)
            b.box(bone, (x, y - 1.6, z), (3, 2.6, 3), greens[(i + 1) % 4])
            if (k + i) % 2 == 0:
                b.box(bone, (x, y + 0.1, z), (3.1, 0.7, 3.1), "#f2f8fc")
    b.box("head", (0, 33.2, 0), (6, 4, 6), greens[2])
    b.box("head", (0, 36, 0), (3, 2.4, 3), greens[3])
    for i in range(20):  # fairy lights wound round it
        a = i * 2.4
        y, w = tiers[i % 4]
        r = w / 2 + 0.6
        sx, sz = math.cos(a), math.sin(a)
        m = max(abs(sx), abs(sz))
        b.box("body" if i % 4 < 2 else "head", (r * sx / m, y + 0.4, r * sz / m), (1.5, 1.9, 1.5), BULBS[i % 5], glow=True)
    # crooked star
    b.box("head", (0.5, 39.6, 0), (1.6, 5.2, 1), "#ffd84a", (0, 0, -14), glow=True)
    b.box("head", (0.5, 39.8, 0), (5.2, 1.6, 1), "#ffd84a", (0, 0, -14), glow=True)
    b.box("head", (0.5, 39.7, 0), (2.8, 2.8, 1.3), "#ffe98a", (0, 0, 31), glow=True)
    # the face: sunken eyes and a torn mouth between the lower tiers
    b.pair("head", (3.2, 25, -7), (4, 3, 0.8), "#0a140c", (0, 0, 14))
    b.pair("head", (3, 24.9, -7.5), (2, 1.5, 0.3), "#ff5a1f", (0, 0, 14), glow=True)
    b.box("body", (0, 18.6, -8.7), (11, 3.6, 0.8), "#0a0d08")
    for i in range(5):
        b.box("body", (-4.2 + i * 2.1, 19.9, -9.2), (1.3, 1.6, 0.5), "#e9dcc0")
    b.bone("jaw", "body", (0, 15.8, -2))
    b.box("jaw", (0, 15.6, -7.6), (12, 2, 4.6), greens[0])
    for i in range(4):
        b.box("jaw", (-3.2 + i * 2.1, 17.2, -9.2), (1.3, 1.6, 0.5), "#e9dcc0")
    for s, n in ((1, "l"), (-1, "r")):
        b.bone("arm_" + n, "body", (8 * s, 18.4, 0))
        b.box("arm_" + n, (12.6 * s, 16.6, 0), (10, 2, 2), bark, (0, 0, -22 * s))
        b.box("arm_" + n, (12.4 * s, 17.6, 0), (6.6, 2.2, 4), greens[2], (0, 0, -22 * s))
        for j, dz in enumerate((-2, 0, 2)):
            b.box("arm_" + n, (18 * s, 13.6 - (j == 1) * 0.6, dz), (4, 0.9, 0.9), bark2, (0, -dz * 10 * s, -38 * s))
        b.box("arm_" + n, (13.4 * s, 14.6, -0.6), (1.9, 1.9, 1.9), BULBS[0 if s > 0 else 3], glow=True)
        b.bone("leg_" + n, "root", (2.4 * s, 6.4, 0))
        b.box("leg_" + n, (2.6 * s, 4, 0), (3.2, 5.6, 3.6), bark)
        b.box("leg_" + n, (3.2 * s, 0.9, -1), (3.6, 1.8, 6), bark2)
        b.box("leg_" + n, (5.6 * s, 0.7, 1), (3.4, 1.2, 1.6), bark2, (0, 25 * s, 0))
    b.action("walk", 28, {  # uproots itself one leg at a time
        "leg_l": {"rx": wave(28, 34), "y": wave(28, 0.9, 0.25, 1, 0.7)}, "leg_r": {"rx": wave(28, -34), "y": wave(28, -0.9, 0.25, 1, 0.7)},
        "body": {"rz": wave(28, 6), "y": wave(28, 0.7, 0.125, 2, 0.4)}, "head": {"rz": wave(28, -7, 0.06)},
        "arm_l": {"ry": wave(28, 18), "rz": wave(28, 8, 0.2)}, "arm_r": {"ry": wave(28, 18), "rz": wave(28, 8, 0.2)},
        "jaw": {"rx": wave(28, 7, 0, 2, -8)}})
    b.action("idle", 80, {  # rustling
        "body": {"rz": wave(80, 1.4)}, "head": {"rz": wave(80, 2.4, 0.15), "ry": wave(80, 3)},
        "arm_l": {"rz": wave(80, 4, 0.1)}, "arm_r": {"rz": wave(80, 4, 0.3)}, "jaw": {"rx": wave(80, 3, 0, 2, -3)}})
    b.action("attack", 14, {  # claps you between its branches
        "arm_l": {"ry": [(0, 0), (4, -20), (8, 78), (13, 0)], "rz": [(0, 0), (4, 35), (8, 5), (13, 0)]},
        "arm_r": {"ry": [(0, 0), (4, 20), (8, -78), (13, 0)], "rz": [(0, 0), (4, -35), (8, -5), (13, 0)]},
        "body": {"rx": [(0, 0), (4, 9), (8, -20), (13, 0)]}, "jaw": {"rx": [(0, 0), (4, -30), (8, 0), (13, 0)]}})
    b.export()


# ---------------------------------------------------------------- items and the green apple plant

PALETTE = []  # every colour used by a block or item model gets an 8 x 8 cell of textures/block/jolly_palette.png


def block_model(b, folder, parent=None):
    """Exports a box model as a Minecraft block/item model. The model stands on y = 0, centred on x = z = 0."""
    b.scene.frame_end = 1
    elements = []
    for p in b.parts:
        if "size" not in p:
            continue
        if p["color"] not in PALETTE:
            PALETTE.append(p["color"])
        cell = PALETTE.index(p["color"])
        u, v = cell % 8 * 2, cell // 8 * 2
        ob = b.objects[p["name"]]
        (cx, cy, cz), (sx, sy, sz) = from_blender(ob.location), p["size"]

        def uv(w, h):  # one texel per pixel, as far as the cell goes
            return [u, v, u + min(2, max(0.25, w / 4)), v + min(2, max(0.25, h / 4))]

        e = {"from": [round(c, 3) for c in (8 + cx - sx / 2, cy - sy / 2, 8 + cz - sz / 2)],
             "to": [round(c, 3) for c in (8 + cx + sx / 2, cy + sy / 2, 8 + cz + sz / 2)],
             "faces": {f: {"texture": "#all", "uv": uv(*s)} for f, s in {
                 "north": (sx, sy), "south": (sx, sy), "east": (sz, sy), "west": (sz, sy), "up": (sx, sz), "down": (sx, sz)}.items()}}
        assert all(-16 <= c <= 32 for c in e["from"] + e["to"]), b.name
        turn = round(math.degrees(from_blender(ob.rotation_euler)[2]), 1)
        if turn:
            e["rotation"] = {"origin": [round(c, 3) for c in (8 + cx, cy, 8 + cz)], "axis": "z", "angle": turn}
        if p["glow"]:
            e["light_emission"] = 15
        elements.append(e)
    tex = "jollymod:block/jolly_palette"
    model = {"parent": parent} if parent else {}
    with open(os.path.join(ASSETS, "models", folder, b.name + ".json"), "w") as fh:
        json.dump(model | {"textures": {"all": tex, "particle": tex}, "elements": elements}, fh, separators=(",", ":"))
    print(folder, b.name, len(elements), "elements")


def save_palette():
    assert len(PALETTE) <= 64, "the palette texture is full"
    rnd = random.Random(1225)
    img = bpy.data.images.new("jolly_palette", 64, 64)
    px = [0.0, 0.0, 0.0, 1.0] * (64 * 64)
    for cell, color in enumerate(PALETTE):
        rgb = [int(color[i:i + 2], 16) / 255 for i in (1, 3, 5)]
        for dy in range(8):
            for dx in range(8):
                at = 4 * ((63 - (cell // 8 * 8 + dy)) * 64 + cell % 8 * 8 + dx)  # image rows run bottom to top
                shade = 0.9 + rnd.random() * 0.14
                px[at:at + 3] = [min(1, c * shade) for c in rgb]
    img.pixels = px
    img.filepath_raw = os.path.join(ASSETS, "textures/block/jolly_palette.png")
    img.file_format = 'PNG'
    img.save()
    bpy.data.images.remove(img)
    print(len(PALETTE), "palette colours")


def apple_plant():
    """Three growth stages."""
    leaf, dark, stem, apple = "#4f9a3a", "#3b7a2c", "#6b4a2b", "#8fd43a"

    def sprout(b):
        b.box("root", (0, 2, 0), (1, 4, 1), stem)
        b.box("root", (1.7, 4.2, 0), (3, 0.8, 2), leaf, (0, 0, 22.5))
        b.box("root", (-1.7, 4, 0), (3, 0.8, 2), dark, (0, 0, -22.5))

    def bush(b):
        b.box("root", (0, 3.5, 0), (1.6, 7, 1.6), stem)
        b.box("root", (0, 8, 0), (7, 4, 7), leaf)
        b.box("root", (0, 10.4, 0), (4.6, 1.6, 4.6), dark)
        b.box("root", (3.6, 6, 1), (2.6, 2, 3), dark)
        b.box("root", (-3.4, 6.2, -1), (2.6, 2, 3), dark)

    def grown(b):
        b.box("root", (0, 4, 0), (2, 8, 2), stem)
        b.box("root", (0, 11, 0), (12, 5, 12), leaf)
        b.box("root", (0, 14.4, 0), (8.6, 2.4, 8.6), dark)
        b.box("root", (0, 8, 0), (8, 1.4, 8), dark)
        # five apples, one for each you pick
        for x, y, z in ((-6.6, 9.6, -2), (6.6, 10.4, 2.4), (2.4, 9.8, -6.6), (-2.6, 10.2, 6.6), (3.4, 6.2, 2.2)):
            b.box("root", (x, y, z), (3, 3, 3), apple)
            b.box("root", (x, y + 1.9, z), (0.6, 0.9, 0.6), stem)

    for stage, shape in enumerate((sprout, bush, grown)):
        b = Build(f"green_apple_stage{stage}")
        shape(b)
        block_model(b, "block")


ICING = "#fbf6ec"


def faces(b, depth, *marks):
    """Thin boxes on both the front and the back of something `depth` thick: (x, y, w, h, colour)."""
    for x, y, w, h, color in marks:
        for side in (-1, 1):
            b.box("root", (x, y, side * (depth / 2 + 0.2)), (w, h, 0.4), color)


def ball(b, y, r, color):
    """A pixel sphere around (0, y, 0)."""
    long, short = r * 2, r * 1.45
    for size in ((long, short, short), (short, long, short), (short, short, long), (long * .88, long * .88, short * .8),
                 (short * .8, long * .88, long * .88), (long * .88, short * .8, long * .88)):
        b.box("root", (0, y, 0), tuple(round(s, 2) for s in size), color)


def gingerbread_cookie(b):
    dough = "#b5702f"
    b.box("root", (0, 12.4, 0), (5.4, 4.6, 2), dough)
    b.box("root", (0, 12.4, 0), (4, 5.8, 2), dough)
    b.box("root", (0, 7, 0), (5, 6.4, 2), dough)
    b.box("root", (0, 8.2, 0), (11.6, 2.8, 2), dough)
    b.pair("root", (1.9, 2.8, 0), (2.8, 4.4, 2), dough)
    faces(b, 2, (-1.2, 13, 0.9, 0.9, "#2a120a"), (1.2, 13, 0.9, 0.9, "#2a120a"), (0, 11.2, 2.4, 0.6, ICING), (0, 9, 1.1, 1.1, "#e0312b"),
          (0, 6.8, 1.1, 1.1, "#3fae49"), (-4.6, 8.2, 0.7, 2.8, ICING), (4.6, 8.2, 0.7, 2.8, ICING), (-1.9, 2, 2.8, 0.7, ICING), (1.9, 2, 2.8, 0.7, ICING))


def candy_cane(b):
    for i, (x, y) in enumerate(((2.2, 1.2), (2.2, 3.2), (2.2, 5.2), (2.2, 7.2), (2.2, 9.2), (2.2, 11.2), (1.2, 13.2), (-0.8, 14), (-2.8, 13.2), (-3.6, 11.2))):
        b.box("root", (x, y, 0), (2.2, 2.1, 2.2), WHITE if i % 2 else RED)


def hot_cocoa(b):
    b.box("root", (0, 5, 0), (8, 9, 8), RED)
    b.box("root", (0, 0.4, 0), (6.8, 0.8, 6.8), "#8e1b1b")
    for x, z, w, d in ((0, 3.9, 8.6, 0.8), (0, -3.9, 8.6, 0.8), (3.9, 0, 0.8, 8.6), (-3.9, 0, 0.8, 8.6)):
        b.box("root", (x, 9.8, z), (w, 1.4, d), WHITE)
    b.box("root", (0, 9.7, 0), (7, 0.8, 7), "#5a3218")
    for x, z in ((-1.6, -1.2), (1.4, 0.4), (-0.4, 2)):
        b.box("root", (x, 10.4, z), (1.8, 1.4, 1.8), "#fffaf2")
    b.box("root", (5.2, 7.6, 0), (2.6, 1.3, 1.6), RED)
    b.box("root", (5.2, 3, 0), (2.6, 1.3, 1.6), RED)
    b.box("root", (6.4, 5.3, 0), (1.3, 5.8, 1.6), RED)
    faces(b, 8, (0, 5, 0.8, 5, WHITE), (0, 5, 5, 0.8, WHITE), (-1.5, 6.5, 0.9, 0.9, WHITE), (1.5, 6.5, 0.9, 0.9, WHITE), (-1.5, 3.5, 0.9, 0.9, WHITE), (1.5, 3.5, 0.9, 0.9, WHITE))


def peppermint(b):
    b.box("root", (0, 8, 0), (6, 8.4, 3), WHITE)
    b.box("root", (0, 8, 0), (8.4, 6, 3), WHITE)
    faces(b, 3, (0, 8, 1.6, 1.6, RED), (1.7, 10.6, 1.8, 2.8, RED), (-1.7, 5.4, 1.8, 2.8, RED), (2.7, 6.2, 2.8, 1.8, RED), (-2.7, 9.8, 2.8, 1.8, RED))
    b.pair("root", (5, 8, 0), (1.8, 2, 1.2), "#f2b8bd")
    b.pair("root", (6.6, 8, 0), (1.8, 4.4, 1), "#f7d5d8")
    b.pair("root", (7.8, 8, 0), (0.8, 6, 0.8), RED)


def gumdrop(b):
    jelly, sugar = "#9b3fc4", "#f0dcfa"
    for y, h, w in ((1.8, 3.6, 9), (4.6, 2.4, 8), (6.8, 2.2, 6.4), (8.5, 1.4, 4.2)):
        b.box("root", (0, y, 0), (w, h, w), jelly)
    for x, y, z in ((4.5, 2, 1), (-4.5, 3, -2), (2, 2.4, 4.5), (-1.5, 1.6, -4.5), (2.4, 3.2, -4.5), (-2.8, 2.8, 4.5), (4, 5, -1.6), (-4, 4.8, 1.6),
                    (1, 5, 4), (-0.6, 5, -4), (3.2, 7, 1), (-3.2, 7, -0.8), (0.8, 7, -3.2), (-1, 7, 3.2), (1, 9.2, 0.6), (-1, 9.2, -0.8)):
        b.box("root", (x, y, z), (0.9, 0.9, 0.9), sugar)


def frostball(b):
    ball(b, 7, 4.6, "#d8f1fd")
    for x, y, z in ((4.6, 8.6, 1.4), (-4.6, 6, -1.4), (1.4, 11.4, -1), (-1.6, 2.6, 1.2), (1.8, 6, -4.6), (-1.6, 8.4, 4.6), (-3.4, 10, 0.6), (3.4, 4, 0.4)):
        b.box("root", (x, y, z), (1.8, 1.8, 1.8), "#7fd0f7")


def golden_walnut(b):
    ball(b, 7, 4.4, "#e8b62c")
    b.box("root", (0, 7, 0), (9.4, 9.4, 1.2), "#b07d12")
    for y in (4.6, 7, 9.4):
        b.pair("root", (1.9, y, 0), (1, 1, 9.2), "#f8dd74")
    b.box("root", (0, 11.9, 0), (1.4, 1.2, 1.4), "#8a5f0d")


def star_cookie(b):
    cookie, sugar = "#d99a4e", "#ffd84a"
    b.box("root", (0, 8.4, 0), (6.4, 5.6, 2), cookie)
    b.box("root", (0, 12.6, 0), (2.6, 5, 2), cookie)
    b.box("root", (0, 9.6, 0), (14, 2.6, 2), cookie)
    b.pair("root", (3, 4.4, 0), (2.8, 5.4, 2), cookie, (0, 0, 22.5))
    faces(b, 2, (0, 8.6, 4.4, 4, sugar), (0, 12, 1.2, 4, sugar), (0, 9.6, 11, 1.2, sugar), (-1, 9.6, 0.8, 0.8, "#ffffff"), (1.2, 8, 0.8, 0.8, "#e0312b"), (0, 11.6, 0.6, 0.6, "#3fae49"))


def green_apple(b):
    skin = "#8fd43a"
    b.box("root", (0, 6, 0), (8, 7.4, 8), skin)
    b.box("root", (0, 6.4, 0), (9.4, 5, 6.6), skin)
    b.box("root", (0, 6.4, 0), (6.6, 5, 9.4), skin)
    b.box("root", (0, 2, 0), (5.4, 1.4, 5.4), "#76b82c")
    for x, y, z in ((-2.4, 8.4, -4.75), (2.4, 8.4, 4.75)):
        b.box("root", (x, y, z), (1.4, 1.4, 0.4), "#dff7b4")
    b.box("root", (0, 10.8, 0), (1.1, 3, 1.1), "#6b4a2b")
    b.box("root", (2, 11.6, 0), (3.2, 0.8, 2), "#4f9a3a", (0, 0, 22.5))


def green_apple_seeds(b):
    for x, y, z in ((-3.4, 3, -1), (3, 3.6, 0.6), (-0.4, 7.6, 0), (-4, 10.6, 1), (3.8, 10.8, -0.8)):
        b.box("root", (x, y, z), (2.4, 3.6, 1.8), "#5b3a1e")
        b.box("root", (x, y + 2.2, z), (1.2, 1, 1.2), "#3f2713")
        b.box("root", (x - 0.4, y - 0.2, z), (0.8, 1.6, 2.1), "#8a5f35")


def jabba_egg(b):
    """A big leathery egg sitting in its own slime."""
    skin, dark, belly, slime = "#4f7a2c", "#2f5a1c", "#b98a3e", "#a9cf6a"
    for y, h, w in ((1.6, 2, 7.6), (5.6, 6.4, 10.4), (10, 3.2, 8.4), (12.4, 2, 5.6), (13.8, 1, 3)):
        b.box("root", (0, y, 0), (w, h, w), skin)
    b.box("root", (0, 0.4, 0), (11.6, 0.8, 11.6), slime)
    faces(b, 10.4, (-1, 5, 4.4, 4.6, belly), (3.4, 7.4, 1.8, 1.6, dark), (-3.8, 3.2, 1.6, 1.4, dark), (3.2, 3.4, 1, 3.4, slime))
    for side in (-1, 1):
        b.box("root", (side * 5.3, 6.6, 1.6), (0.4, 2, 2.4), dark)
        b.box("root", (side * 5.3, 4, -2), (0.4, 3.6, 1.2), slime)
    b.box("root", (1, 14.4, 0), (2.4, 0.6, 2.4), slime)


def spawn_egg(main, spots):
    def shape(b):
        for y, h, w in ((1, 2, 6), (4.6, 5.6, 9), (8.8, 3.2, 7.6), (11.4, 2.2, 5.4), (13, 1.2, 3)):
            b.box("root", (0, y, 0), (w, h, w), main)
        for i, (x, y, z) in enumerate(((2, 4, 4.5), (-2.6, 6, 4.5), (-2, 3.6, -4.5), (2.4, 5.8, -4.5), (4.5, 5, -1.6), (-4.5, 4.4, 1.4), (0.6, 9, -3.8), (-1, 9, 3.8),
                                       (3.8, 8.8, 1), (-3.8, 8.8, -1), (0.8, 11.6, -2.7), (-0.8, 11.6, 2.7))):
            b.box("root", (x, y, z), (2, 2, 2) if i < 6 else (1.6, 1.6, 1.6), spots[i % len(spots)])
    return shape


def items():
    for shape in (gingerbread_cookie, candy_cane, hot_cocoa, peppermint, gumdrop, frostball, golden_walnut, star_cookie, green_apple, green_apple_seeds, jabba_egg):
        b = Build(shape.__name__)
        shape(b)
        block_model(b, "item", "jollymod:item/christmas_item")
    for mob, main, spots in (("penguin", "#23262f", ["#f1f3f5", "#f39a1f"]), ("reindeer", "#8a5a34", ["#d9bd97", "#ff2d20"]),
                             ("christmas_hedgehog", "#2a7636", ["#d8b48a", "#ffd60a", "#ff3b30"]), ("candy_cane_walrus", "#8c6152", [RED, WHITE]),
                             ("gingerbread_man", "#b5702f", [ICING, "#e0312b"]), ("frostbite_snowman", "#eef6fb", ["#35d6ff", "#17181d"]),
                             ("nutcracker", "#b3191f", [GOLD, "#16161b"]), ("evergrim", "#24692f", BULBS), ("jabba", "#4f7a2c", ["#b98a3e", "#e8951c"])):
        b = Build(mob + "_spawn_egg")
        spawn_egg(main, spots)(b)
        block_model(b, "item", "jollymod:item/christmas_item")


if __name__ == "__main__":  # blender/build_cars.py imports Build from here without rebuilding the mobs
    for make in (penguin, reindeer, hedgehog, walrus, gingerbread, snowman, nutcracker, tree, apple_plant, items, save_palette):
        make()
    bpy.ops.wm.save_mainfile()
