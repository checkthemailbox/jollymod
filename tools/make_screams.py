"""Cuts the screams out of two sound packs from opengameart.org (CC0, see CREDITS.md).
Usage: python3 -I tools/make_screams.py screams_0.ogg "<unpacked yelling sounds folder>"; needs numpy and ffmpeg."""
import json, pathlib, subprocess, sys
import numpy as np

RATE = 44100
ROOT = pathlib.Path(__file__).resolve().parent.parent / "src/main/resources/assets/jollymod"
female, male = sys.argv[1], pathlib.Path(sys.argv[2])
# file, first and last second
CUTS = {
    "female": [(female, 0, 1.42), (female, 1.80, 3.22), (female, 3.42, 4.76), (female, 5.0, 6.45)],
    "male": [(male / f"{name}.wav", start, start + length) for name, start, length in [
        ("2yell11", 0.31, 0.75), ("2yell8", 0.17, 1.15), ("3yell1", 0.37, 1.55), ("3yell9", 0.35, 1.65),
        ("3yell2", 0.24, 1.25), ("yell1", 1.47, 1.2), ("yell4", 0.47, 1.1), ("yell10", 0.28, 1.6)]],
}

sounds = json.loads((ROOT / "sounds.json").read_text())
(ROOT / "sounds/scream").mkdir(exist_ok=True)
for voice, cuts in CUTS.items():
    names = []
    for i, (path, start, end) in enumerate(cuts, 1):
        raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(path), "-ac", "1", "-ar", str(RATE), "-f", "f32le", "-"], capture_output=True, check=True).stdout
        a = np.frombuffer(raw, np.float32)[int(start * RATE):int(end * RATE)].copy()
        assert len(a) > 0.6 * RATE and np.abs(a).max() > 0.1, (path, "nothing to hear there")
        a *= 0.9 / np.abs(a).max()
        a[:400] *= np.linspace(0, 1, 400)
        a[-4000:] *= np.linspace(1, 0, 4000)
        name = f"scream/{voice}{i}"
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(RATE), "-ac", "1", "-i", "-", "-c:a", "libvorbis",
                        "-q:a", "5", str(ROOT / f"sounds/{name}.ogg")], input=a.astype(np.float32).tobytes(), check=True)
        names.append("jollymod:" + name)
    sounds["scream." + voice]["sounds"] = names
(ROOT / "sounds.json").write_text(json.dumps(sounds, indent=2) + "\n")
