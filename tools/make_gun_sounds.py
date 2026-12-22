"""Cuts the gun sounds out of The Free Firearm Sound Library (CC0, see CREDITS.md).
Usage: python3 -I tools/make_gun_sounds.py "<unpacked Prepared SFX Library folder>"; needs numpy and ffmpeg."""
import json, pathlib, subprocess, sys
import numpy as np

RATE = 44100
ROOT = pathlib.Path(__file__).resolve().parent.parent / "src/main/resources/assets/jollymod"
# gun: recording made near the shooter, seconds kept, where each shot starts
GUNS = {
    "pistol": ("Walther PPQ/X_39P.wav", 1.3, [1.40, 6.44, 10.66]),
    "smg": ("PPSh/P_30P.wav", 0.8, [0.96, 4.38, 8.24, 11.42]),
    "rifle": ("AK-47/C_28P.wav", 1.4, [0.61, 3.25, 6.02, 9.15]),
    "shotgun": ("Nova/O_21P.wav", 2.0, [0.43, 3.46]),
    "sniper": ("Mosin Nagant/M_21P.wav", 2.6, [1.03, 5.01, 9.15]),
}

sounds = json.loads((ROOT / "sounds.json").read_text())
(ROOT / "sounds/gun").mkdir(exist_ok=True)
for gun, (path, length, shots) in GUNS.items():
    # one microphone only: the game places mono sounds in the world, and mixing the two blurs the crack
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(pathlib.Path(sys.argv[1]) / path), "-af", "pan=mono|c0=c0",
                          "-ar", str(RATE), "-f", "f32le", "-"], capture_output=True, check=True).stdout
    audio = np.frombuffer(raw, np.float32)
    names = []
    for i, start in enumerate(shots, 1):
        a = audio[int((start - 0.015) * RATE):][:int(length * RATE)].copy()
        peak = np.abs(a).argmax()
        assert len(a) == int(length * RATE) and peak < 0.12 * RATE, (gun, start, "the shot is not at the start")
        a *= 0.95 / np.abs(a[peak])
        a[:200] *= np.linspace(0, 1, 200)
        a *= np.minimum(1, np.linspace(2.5, 0, len(a))) # the last 40% fades out
        name = f"gun/{gun}{i}"
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(RATE), "-ac", "1", "-i", "-", "-c:a", "libvorbis",
                        "-q:a", "5", str(ROOT / f"sounds/{name}.ogg")], input=a.astype(np.float32).tobytes(), check=True)
        names.append("jollymod:" + name)
    sounds["gun." + gun]["sounds"] = names
(ROOT / "sounds.json").write_text(json.dumps(sounds, indent=2) + "\n")
