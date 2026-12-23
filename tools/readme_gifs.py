"""Makes the README's GIFs (docs/gifs) out of the pictures the game test "gifs" takes.

  JOLLY_TEST_NEW_ONLY=gifs ./gradlew runClientGameTest      (JOLLY_CLIPS=phone,parry records only some)
  python3 tools/readme_gifs.py build/run/clientGameTest/clips [clip ...]

Needs ffmpeg."""
import pathlib
import subprocess
import sys
import tempfile

# clip: first and last picture (None: all), every how many pictures one is kept
CLIPS = {
    "phone": (0, None, 1), "pockets": (5, 45, 2), "elytra": (4, None, 2), "glide": (0, None, 2),
    "arrive": (0, None, 2), "wheel": (0, None, 1), "guns": (0, 85, 1), "steal": (0, None, 2),
    "swing": (3, None, 1), "parry": (22, 72, 1), "arrow": (4, 34, 1), "bash": (4, 48, 1), "throw": (4, 48, 1),
    "santa": (0, None, 2), "tv": (0, None, 2), "ducks": (14, 66, 2), "animals": (2, None, 2),
    "monsters": (8, None, 2), "farm": (0, None, 3), "drift": (0, None, 2), "crash": (0, 45, 1), "blood": (0, None, 2),
    "gas": (0, None, 2), "mechanic": (6, 66, 2),
}


def pictures(folder, clip):
    """(tick, milliseconds, file) of the last recording of a clip."""
    found = sorted((int(ms), int(tick), f) for f in folder.glob(clip + "_[0-9]*.png") for tick, ms in [f.stem.split("_")[-2:]])
    start = max((i for i in range(1, len(found)) if found[i][0] - found[i - 1][0] > 10000), default=0)
    return [(tick, ms, f) for ms, tick, f in found[start:]]


def make(folder, clip, out):
    first, last, step = CLIPS[clip]
    shots = pictures(folder, clip)[first:last]
    if clip == "arrive":
        shots += pictures(folder, "arrive2")[2:]
    shots = shots[::step]
    lines = []
    for (tick, ms, f), after in zip(shots, shots[1:] + [None]):
        ticks = min(max(after[0] - tick, 1), 2 * step) if after and after[0] >= tick else step
        frozen = clip in ("parry", "arrow") and after and after[1] - ms > 200  # the freeze frame: no ticks pass, but time does
        lines.append(f"file '{f.resolve()}'\noption framerate 100\nduration {1.2 if after is None else 0.25 if frozen else ticks * 0.05:.2f}\n")
    lines.append(f"file '{shots[-1][2].resolve()}'\n")
    with tempfile.NamedTemporaryFile("w", suffix=".txt") as listing:
        listing.write("".join(lines))
        listing.flush()
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "concat", "-safe", "0", "-i", listing.name, "-fps_mode", "passthrough", "-filter_complex",
                        "scale=480:-2:flags=area,split[a][b];[a]palettegen=max_colors=96:stats_mode=full[p];[b][p]paletteuse=dither=none:diff_mode=rectangle",
                        "-loop", "0", "-final_delay", "120", str(out / (clip + ".gif"))], check=True)


if __name__ == "__main__":
    source, target = pathlib.Path(sys.argv[1]), pathlib.Path(__file__).parent.parent / "docs/gifs"
    target.mkdir(parents=True, exist_ok=True)
    for name in sys.argv[2:] or CLIPS:
        make(source, name, target)
        print(name, (target / (name + ".gif")).stat().st_size // 1024, "KB")
