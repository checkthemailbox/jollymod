"""Puts the game's own sounds under a film that the game test recorded without any (WinterTest.film): python3 tools/film_sound.py visit_santa ...

build/film/NAME.txt says when which sound plays, how loud and how high; the files are the mod's and, for the game's own, those in Gradle's
cache. The campfire of the room crackles all through it, as it does in the game.
"""
import glob
import json
import os
import random
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
FILM, OURS = f"{ROOT}/build/film", f"{ROOT}/src/main/resources/assets/jollymod"
ASSETS = next(p for p in glob.glob(os.path.expanduser("~/.gradle/caches/fabric-loom/assets")) + glob.glob(f"{ROOT}/.gradle/loom-cache/assets"))


def vanilla(path):
    """A file of the game's, by its name in the newest index of its assets."""
    index = max(glob.glob(f"{ASSETS}/indexes/*.json"), key=os.path.getmtime)
    digest = json.load(open(index))["objects"][path]["hash"]
    return f"{ASSETS}/objects/{digest[:2]}/{digest}"


def find(event, rnd):
    """One of the files of a sound, with its own loudness and height."""
    space, name = event.split(":")
    table = json.load(open(f"{OURS}/sounds.json" if space == "jollymod" else vanilla("minecraft/sounds.json")))
    one = rnd.choice(table[name]["sounds"])
    one = {"name": one} if isinstance(one, str) else one
    if one.get("type") == "event":
        return find(one["name"] if ":" in one["name"] else f"{space}:{one['name']}", rnd)
    owner, file = one["name"].split(":") if ":" in one["name"] else ("minecraft", one["name"])
    path = f"{OURS}/sounds/{file}.ogg" if owner == "jollymod" else vanilla(f"minecraft/sounds/{file}.ogg")
    return path, one.get("volume", 1), one.get("pitch", 1)


def main(name):
    rnd = random.Random(name)
    seconds = float(subprocess.check_output(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", f"{FILM}/{name}.mp4"]))
    cues = [(float(t), event, float(loud), float(pitch)) for t, event, loud, pitch in (line.split() for line in open(f"{FILM}/{name}.txt"))]
    t = 0.2
    while t < seconds - 1:
        cues.append((t, "minecraft:block.campfire.crackle", 0.12 + rnd.random() * 0.12, 0.6 + rnd.random() * 0.7))
        t += 0.5 + rnd.random() * 1.6
    inputs, graph = [], []
    for i, (at, event, loud, pitch) in enumerate(cues):
        path, own, high = find(event, rnd)
        inputs += ["-i", path]
        graph.append(f"[{i + 1}:a]aresample=48000,asetrate={48000 * pitch * high:.0f},aresample=48000,aformat=channel_layouts=stereo,volume={loud * own:.3f},adelay={round(at * 1000)}:all=1[s{i}]")
    graph.append("".join(f"[s{i}]" for i in range(len(cues))) + f"amix=inputs={len(cues)}:normalize=0:duration=longest,volume=1.4,alimiter=limit=0.89:level=0,apad,atrim=0:{seconds}[out]")
    out = f"{FILM}/{name}_sound.mp4"
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", f"{FILM}/{name}.mp4", *inputs, "-filter_complex", ";".join(graph), "-map", "0:v", "-map", "[out]",
                    "-c:v", "copy", "-c:a", "aac", "-b:a", "192k", "-movflags", "+faststart", out], check=True)
    print(out, seconds)


for film in sys.argv[1:]:
    main(film)
