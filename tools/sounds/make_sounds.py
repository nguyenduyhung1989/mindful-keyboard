#!/usr/bin/env python3
"""Synthesizes the MindfulKey key-press sounds (K1).

Standard library only. Every sound is generated from sine waves and seeded noise, so the files are reproducible and
carry no third-party licence. Output: 16-bit mono WAV, 22.05 kHz, 50-160 ms each, into the app's res/raw folder.

Usage: python tools/sounds/make_sounds.py [output_dir]
"""
import math
import os
import random
import struct
import sys
import wave

RATE = 22050
PEAK = 0.5  # about -6 dB, soft on purpose


def n_samples(ms):
    return int(RATE * ms / 1000)


def sine(freq, ms, phase=0.0):
    return [math.sin(2 * math.pi * freq * i / RATE + phase) for i in range(n_samples(ms))]


def chirp(f0, f1, ms):
    """A sine that glides from f0 to f1 (exponentially)."""
    n = n_samples(ms)
    out, phase = [], 0.0
    for i in range(n):
        f = f0 * (f1 / f0) ** (i / n)
        phase += 2 * math.pi * f / RATE
        out.append(math.sin(phase))
    return out


def noise(ms, rng):
    return [rng.uniform(-1, 1) for _ in range(n_samples(ms))]


def lowpass(x, cutoff):
    a = 1 - math.exp(-2 * math.pi * cutoff / RATE)
    y, s = [], 0.0
    for v in x:
        s += a * (v - s)
        y.append(s)
    return y


def highpass(x, cutoff):
    low = lowpass(x, cutoff)
    return [v - l for v, l in zip(x, low)]


def decay(x, tau_ms):
    """Exponential decay envelope with time constant tau."""
    tau = RATE * tau_ms / 1000
    return [v * math.exp(-i / tau) for i, v in enumerate(x)]


def mix(*parts):
    n = max(len(p) for p in parts)
    return [sum(p[i] for p in parts if i < len(p)) for i in range(n)]


def gain(x, g):
    return [v * g for v in x]


def finish(x, fade_in_ms=2, fade_out_ms=6):
    """Fades the ends (no clicks) and scales the peak to PEAK."""
    n = len(x)
    fi, fo = n_samples(fade_in_ms), n_samples(fade_out_ms)
    y = list(x)
    for i in range(min(fi, n)):
        y[i] *= i / fi
    for i in range(min(fo, n)):
        y[n - 1 - i] *= i / fo
    top = max(abs(v) for v in y) or 1.0
    return [v * PEAK / top for v in y]


def soft_click(rng):
    thud = decay(sine(180, 70), 12)
    tick = decay(highpass(lowpass(noise(40, rng), 4500), 900), 3)
    return mix(gain(thud, 0.8), gain(tick, 0.5))


def wood(rng):
    body = decay(mix(sine(620, 120), gain(sine(1480, 120), 0.45), gain(sine(2350, 120), 0.2)), 16)
    knock = decay(lowpass(noise(20, rng), 2500), 2)
    return mix(body, gain(knock, 0.3))


def water_drop(rng):
    return decay(chirp(500, 1500, 130), 38)


def bubble(rng):
    pop = decay(chirp(350, 1000, 100), 30)
    pop2 = [0.0] * n_samples(35) + gain(decay(chirp(600, 1500, 70), 20), 0.45)
    return mix(pop, pop2)


def bell(rng):
    f = 1568.0
    partials = [(1.0, 1.0, 45), (2.76, 0.4, 25), (5.4, 0.18, 12)]
    return mix(*[gain(decay(sine(f * r, 160), tau), a) for r, a, tau in partials])


def paper(rng):
    x = highpass(lowpass(noise(110, rng), 6000), 1500)
    env = [math.sin(math.pi * (i / len(x))) ** 2 * math.exp(-i / (RATE * 0.04)) for i in range(len(x))]
    return [v * e for v, e in zip(x, env)]


def pebble(rng):
    thud = decay(chirp(260, 130, 90), 20)
    grit = decay(lowpass(noise(25, rng), 1800), 4)
    return mix(thud, gain(grit, 0.45))


def typewriter(rng):
    clack = decay(highpass(lowpass(noise(50, rng), 6000), 1200), 4)
    ring = decay(sine(2700, 60), 7)
    thunk = decay(sine(140, 60), 15)
    return mix(gain(clack, 0.8), gain(ring, 0.25), gain(thunk, 0.6))


def glass(rng):
    partials = [(2400.0, 1.0, 14), (3620.0, 0.5, 9), (5150.0, 0.25, 6)]
    return mix(*[gain(decay(sine(f, 90), tau), a) for f, a, tau in partials])


def wooden_fish(rng):
    """A small hollow wooden fish (mo): a low, round knock."""
    body = decay(mix(chirp(540, 420, 150), gain(chirp(1090, 850, 150), 0.35)), 30)
    knock = decay(lowpass(noise(15, rng), 2000), 2)
    return mix(body, gain(knock, 0.25))


SOUNDS = {
    "key_soft_click": soft_click,
    "key_wood": wood,
    "key_water_drop": water_drop,
    "key_bubble": bubble,
    "key_bell": bell,
    "key_paper": paper,
    "key_pebble": pebble,
    "key_typewriter": typewriter,
    "key_glass": glass,
    "key_wooden_fish": wooden_fish,
}


def write_wav(path, samples):
    with wave.open(path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(b"".join(struct.pack("<h", int(max(-1, min(1, v)) * 32767)) for v in samples))


def main():
    default_out = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..",
                               "android", "app", "src", "main", "res", "raw")
    out_dir = os.path.normpath(sys.argv[1] if len(sys.argv) > 1 else default_out)
    os.makedirs(out_dir, exist_ok=True)
    total = 0
    for name, make in SOUNDS.items():
        rng = random.Random(name)  # fixed seed per sound: the output is reproducible
        path = os.path.join(out_dir, name + ".wav")
        write_wav(path, finish(make(rng)))
        size = os.path.getsize(path)
        total += size
        print("%-16s %6d bytes" % (name, size))
    print("total %d bytes" % total)


if __name__ == "__main__":
    main()
