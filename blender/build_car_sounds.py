"""Synthesises the car engine sounds and writes them as OGG Vorbis to assets/jollymod/sounds/car/ (Blender's audio
library does the encoding; numpy does the maths).

    blender --background --python blender/build_car_sounds.py

engine_NAME.ogg: a seamless 2 second loop of one car's engine at a steady speed (Car.Kind's sound). The game plays it looping and moves its
pitch with the engine's revs (CarEngineSound), so every frequency here is the sound at pitch 1. An engine is a train
of exhaust pulses, one per cylinder firing: each pulse is a few decaying resonances (the exhaust pipe) plus a puff of
noise. Cylinders are not quite equal, which gives each engine its lope. Everything is made periodic in the loop's
length (whole numbers of firings and of every sine), and filtered in the frequency domain, so the loop has no seam.
A V8's firings are not evenly spaced in time (its two banks), which gives the burble. engine_electric.ogg is not an
engine but a motor: its whine and the inverter's, over the road's rumble.
engine_start.ogg: the starter motor cranking, then the engine catching and settling to idle.
tire_screech.ogg: a seamless loop of tyres squealing: a wavering tone and its overtones, rough with the rubber's
stick-slip, over hiss.
"""
import os

import aud
import numpy as np

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "src/main/resources/assets/jollymod/sounds/car")
SR = 44100
LOOP = 2.0


def pulse(resonances, noise, noise_decay, length=0.05):
    """One exhaust pulse: resonances are (Hz, decay seconds, level)."""
    t = np.arange(int(length * SR)) / SR
    p = sum(level * np.exp(-t / decay) * np.sin(2 * np.pi * hz * t) for hz, decay, level in resonances)
    rng = np.random.default_rng(7)
    p = p + noise * rng.standard_normal(len(t)) * np.exp(-t / noise_decay)
    return p * np.minimum(1, t * SR / 12)  # no click at the attack


def band(sig, lo, hi, slope=1.0):
    """Keeps lo..hi Hz with soft edges (in the frequency domain, so it stays a seamless loop)."""
    spec = np.fft.rfft(sig)
    f = np.fft.rfftfreq(len(sig), 1 / SR)
    gain = np.ones_like(f)
    if lo:
        gain *= 1 / (1 + (lo / np.maximum(f, 1e-3)) ** (4 * slope))
    if hi:
        gain *= 1 / (1 + (f / hi) ** (4 * slope))
    return np.fft.irfft(spec * gain, len(sig))


def engine(fire_hz, cylinders, resonances, noise, lowpass, lope, rumble, grit, seed, whine=None, offsets=None, level=0.72):
    rng = np.random.default_rng(seed)
    n = int(SR * LOOP)
    period = SR // fire_hz
    assert SR % fire_hz == 0 and (n // period) % cylinders == 0, "the loop must hold whole engine cycles"
    firings = n // period
    strength = 1 + lope * rng.uniform(-1, 1, cylinders)  # every cylinder a little different
    train = np.zeros(n)
    for k in range(firings):
        shift = int(round((offsets[k % cylinders] if offsets else 0) * period))  # uneven firing: the V8 burble
        train[(k * period + shift) % n] = strength[k % cylinders] * (1 + 0.06 * rng.standard_normal())
    shape = np.zeros(n)
    p = pulse(resonances, noise, 0.006)
    shape[:len(p)] = p
    sig = np.fft.irfft(np.fft.rfft(train) * np.fft.rfft(shape), n)  # circular: the end flows into the start
    t = np.arange(n) / SR
    crank = fire_hz / (cylinders / 2)  # the crankshaft turns once every cylinders/2 firings
    sig = sig / np.abs(sig).max() + rumble * np.sin(2 * np.pi * crank * t) + 0.5 * rumble * np.sin(2 * np.pi * fire_hz * t)
    hiss = band(rng.standard_normal(n), 300, 2500)
    sig = sig + 0.06 * hiss / np.abs(hiss).max() * (1 + np.sin(2 * np.pi * fire_hz * t))  # intake breathing with each firing
    if whine:  # a turbo / electric motor: thin tones far above the engine
        for mult, loud in whine:
            sig = sig + loud * np.sin(2 * np.pi * fire_hz * mult * t)
    sig = np.tanh(grit * sig) / np.tanh(grit)  # a little saturation, for growl
    sig = band(sig, 25, lowpass)
    return level * sig / np.abs(sig).max()


def periodic_noise(rng, n, lo, hi):
    """Noise that loops seamlessly, kept to lo..hi Hz, scaled to -1..1."""
    x = band(rng.standard_normal(n), lo, hi)
    return x / np.abs(x).max()


def electric():
    """The Cybertruck's motors: a clean whine and its harmonics, the inverter's higher tone, the road under it."""
    rng = np.random.default_rng(11)
    n = int(SR * LOOP)
    t = np.arange(n) / SR
    f = 180.0  # whole cycles in the loop (any multiple of 0.5 Hz); low, so it hums rather than whines
    sig = (np.sin(2 * np.pi * f * t) + 0.35 * np.sin(2 * np.pi * 2 * f * t) + 0.12 * np.sin(2 * np.pi * 3 * f * t)
           + 0.02 * np.sin(2 * np.pi * 7.5 * f * t))
    sig *= 1 + 0.08 * np.sin(2 * np.pi * 4 * t)  # a slight waver
    sig = sig / np.abs(sig).max() * 0.55 + 0.35 * periodic_noise(rng, n, 60, 600) + 0.015 * periodic_noise(rng, n, 1500, 3000)
    return 0.45 * sig / np.abs(sig).max()


def tire_screech():
    """Tyres sliding: a squeal that wanders around 900 Hz with a second partial, made rough by stick-slip, and hiss."""
    rng = np.random.default_rng(21)
    n = int(SR * LOOP)
    t = np.arange(n) / SR
    out = np.zeros(n)
    for base, level, seed in ((880, 1.0, 1), (1240, 0.55, 2)):
        r = np.random.default_rng(seed)
        wander = periodic_noise(r, n, 0.4, 6)  # slow pitch drift
        f = base * (1 + 0.08 * wander + 0.02 * np.sin(2 * np.pi * 3 * t))
        f *= round(f.sum() / SR) / (f.sum() / SR)  # whole cycles in the loop: no seam
        phase = 2 * np.pi * np.cumsum(f) / SR
        tone = np.sin(phase) + 0.45 * np.sin(2 * phase) + 0.2 * np.sin(3 * phase)
        out += level * tone
    grip = 0.55 + 0.45 * periodic_noise(rng, n, 8, 45)  # the tyre grabs and lets go
    out = out * grip / np.abs(out).max() + 0.25 * periodic_noise(rng, n, 1500, 7000)
    out = np.tanh(1.8 * out) / np.tanh(1.8)
    out = band(out, 300, 9000)
    return 0.7 * out / np.abs(out).max()


def start_sound():
    """About 2.3 s: three starter-motor cranks, the engine catching with a rev, then settling to idle."""
    rng = np.random.default_rng(3)
    n = int(SR * 2.3)
    t = np.arange(n) / SR
    out = np.zeros(n)
    crank_end = 0.75
    starter = (np.sin(2 * np.pi * 420 * t) * 0.5 + np.sign(np.sin(2 * np.pi * 210 * t)) * 0.2) * (0.6 + 0.4 * np.sin(2 * np.pi * 5.5 * t))
    starter = starter + 0.3 * band(rng.standard_normal(n), 800, 4000) / 4
    out += starter * (t < crank_end) * np.minimum(1, t / 0.02) * np.clip((crank_end - t) / 0.05, 0, 1) * 0.35
    # the engine: firing rate rises fast to a rev, then falls back to idle
    rate = np.interp(t, [crank_end, crank_end + 0.25, crank_end + 0.55, crank_end + 1.0, 2.3], [25, 110, 95, 52, 50])
    phase = np.cumsum(rate) / SR
    fires = np.nonzero(np.diff(np.floor(phase)) > 0)[0]
    fires = fires[t[fires] > crank_end]
    p = pulse([(170, 0.012, 1.0), (380, 0.007, 0.6), (900, 0.003, 0.25)], 0.35, 0.005)
    for k, at in enumerate(fires):
        level = (0.8 + 0.4 * rng.random()) * (1.3 if k < 3 else 1.0)  # the first few catch hard
        end = min(n, at + len(p))
        out[at:end] += level * p[:end - at] * 0.5
    out = np.tanh(2.2 * out) / np.tanh(2.2)
    out *= np.clip((2.3 - t) / 0.35, 0, 1)  # fades out into the engine loop, which starts with it
    return 0.75 * out / np.abs(out).max()


V8_BANKS = [0, 0.18, -0.06, 0.12, -0.1, 0.05, -0.14, 0.08]  # each cylinder early or late, as a crossplane V8 fires
ENGINES = {  # all tuned low and soft, so hours of driving don't grate: no thin whines, the highs rolled off
    # Honda Civic Type R: a turbo 4 cylinder, buzzy, with a hint of the turbo
    "i4_turbo": dict(fire_hz=70, cylinders=4, resonances=[(170, 0.014, 1.0), (400, 0.007, 0.45), (900, 0.003, 0.12)],
                     noise=0.22, lowpass=1700, lope=0.08, rumble=0.14, grit=1.7, seed=5, whine=[(9, 0.006)], level=0.62),
    # Ford Mustang GT: the Coyote V8, deep and burbling
    "v8": dict(fire_hz=60, cylinders=8, resonances=[(105, 0.02, 1.0), (240, 0.01, 0.5), (520, 0.004, 0.15)],
               noise=0.22, lowpass=1500, lope=0.28, rumble=0.24, grit=1.9, seed=6, offsets=V8_BANKS, level=0.66),
    # 1981 Trans Am: an old V8, lumpy and muffled, slow
    "v8_classic": dict(fire_hz=36, cylinders=8, resonances=[(85, 0.025, 1.0), (190, 0.012, 0.5), (420, 0.005, 0.12)],
                       noise=0.2, lowpass=1100, lope=0.4, rumble=0.28, grit=1.8, seed=7, offsets=[o * 1.5 for o in V8_BANKS], level=0.66),
    # Toyota GR Supra: a turbo straight six, smooth
    "i6": dict(fire_hz=75, cylinders=6, resonances=[(200, 0.013, 1.0), (480, 0.007, 0.45), (1000, 0.003, 0.12)],
               noise=0.25, lowpass=1800, lope=0.08, rumble=0.18, grit=1.7, seed=2, level=0.62),
    # Mercedes-Maybach S 680: a V12 you barely hear, smooth and hushed
    "v12_lux": dict(fire_hz=90, cylinders=12, resonances=[(260, 0.012, 1.0), (600, 0.006, 0.35), (1200, 0.003, 0.08)],
                    noise=0.08, lowpass=1000, lope=0.03, rumble=0.1, grit=1.2, seed=8, level=0.45),
    # Lamborghini Revuelto: a hybrid V12, smooth and full, still the highest of them
    "v12": dict(fire_hz=126, cylinders=12, resonances=[(300, 0.012, 1.0), (700, 0.006, 0.45), (1400, 0.003, 0.12)],
                noise=0.15, lowpass=2000, lope=0.05, rumble=0.14, grit=1.6, seed=3, level=0.6),
    # Koenigsegg Jesko: a flat-plane twin-turbo V8, even and hard
    "v8_hyper": dict(fire_hz=100, cylinders=8, resonances=[(260, 0.012, 1.0), (620, 0.006, 0.5), (1300, 0.003, 0.15)],
                     noise=0.22, lowpass=2100, lope=0.06, rumble=0.14, grit=1.8, seed=4, whine=[(7, 0.006)], level=0.62),
}


def write(name, samples):
    os.makedirs(OUT, exist_ok=True)
    path = os.path.join(OUT, name + ".ogg")
    sound = aud.Sound.buffer(samples.astype(np.float32).reshape(-1, 1), SR)
    sound.write(path, rate=SR, channels=aud.CHANNELS_MONO, format=aud.FORMAT_S16, container=aud.CONTAINER_OGG,
                codec=aud.CODEC_VORBIS, bitrate=96000)
    return path


def main():
    made = {}
    loops = {"engine_" + name: engine(**spec) for name, spec in ENGINES.items()}
    loops["engine_electric"] = electric()
    loops["tire_screech"] = tire_screech()
    for name, s in loops.items():
        made[name] = {"seconds": len(s) / SR, "peak": round(float(np.abs(s).max()), 3),
                      "rms": round(float(np.sqrt(np.mean(s ** 2))), 3),
                      "seam": round(float(abs(s[0] - s[-1])), 4), "file": write(name, s)}
    s = start_sound()
    made["engine_start"] = {"seconds": len(s) / SR, "peak": round(float(np.abs(s).max()), 3), "file": write("engine_start", s)}
    for name, info in made.items():
        print("SOUND", name, info)
    return made


if __name__ == "__main__":
    main()
