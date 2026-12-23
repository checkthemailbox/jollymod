"""Turns the ElevenLabs recordings in build/elevenlabs/CREATURE_KIND/ into the game's sounds: silence cut off, mono, evenly loud.

python3 tools/wild_sounds.py
"""
import array, json, math, pathlib, subprocess

ROOT = pathlib.Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src/main/resources/assets/jollymod"
RATE = 44100
# rms each kind ends up at, in dB; the peak never goes over -1 dB
LOUD = {"ambient": -20, "hurt": -16, "death": -17, "attack": -16, "fly": -24}
sounds = json.loads((ASSETS / "sounds.json").read_text())

for folder in sorted((ROOT / "build/elevenlabs").iterdir()):
    creature, kind = folder.name.rsplit("_", 1)
    source = max(folder.glob("*.mp3"), key=lambda f: f.stat().st_mtime)
    raw = subprocess.run(["ffmpeg", "-v", "error", "-i", source, "-ac", "1", "-ar", str(RATE), "-af", "highpass=f=40", "-f", "f32le", "-"], check=True, capture_output=True).stdout
    a = array.array("f", raw)
    was = len(a) / RATE
    peak = max(map(abs, a))
    assert peak > 0.003, f"{folder.name} is silent"
    if kind != "fly":  # the loops stay whole
        loud = [i for i, v in enumerate(a) if abs(v) > peak * 0.03]
        a = a[max(0, loud[0] - RATE // 200):loud[-1] + RATE // 50]
        for i in range(min(RATE // 33, len(a))):
            a[-1 - i] *= i / (RATE // 33)
    # the loudness of the parts one hears, not of the pauses
    blocks = sorted((sum(v * v for v in a[i:i + 2205]) / 2205 for i in range(0, max(1, len(a) - 2204), 2205)), reverse=True)
    rms = math.sqrt(sum(blocks[:max(1, len(blocks) // 2)]) / max(1, len(blocks) // 2))
    gain = min(10 ** (LOUD[kind] / 20) / rms, 0.89 / peak)
    name = "ambient" if kind == "fly" else kind
    out = ASSETS / "sounds" / creature / f"{name}.ogg"
    out.parent.mkdir(exist_ok=True)
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(RATE), "-ac", "1", "-i", "-", "-c:a", "libvorbis", "-q:a", "4", "-map_metadata", "-1", out],
                   input=array.array("f", (v * gain for v in a)).tobytes(), check=True)
    sounds[f"{creature}.{name}"] = {"subtitle": f"subtitles.jollymod.{creature}.{name}", "sounds": [{"name": f"jollymod:{creature}/{name}"}]}
    print(f"{creature}/{name}: {was:.2f} s -> {len(a) / RATE:.2f} s, peak was {20 * math.log10(peak):.0f} dB, rms now {20 * math.log10(rms * gain):.0f} dB")

(ASSETS / "sounds.json").write_text(json.dumps(sounds, indent=2, ensure_ascii=False) + "\n")
