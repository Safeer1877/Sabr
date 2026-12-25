#!/usr/bin/env python3
"""Makes the quiet sounds that can lie under the hadiths: rain, the sea, a night, and a hum.

Everything is calculated here. No recording, no instrument and nobody's voice is used. Each sound rises at its
beginning and falls at its end, so that a player can lay the next round over the last seconds of this one and
no seam is heard.

    python3 scripts/sounds/beds.py        (needs numpy and ffmpeg)
"""
import pathlib
import subprocess

import numpy as np

RATE = 32000
SECONDS = 48
RISE = 4  # The same number stands in BedPlayer.kt and BedPlayer.swift.
N = RATE * SECONDS
OUT = pathlib.Path(__file__).resolve().parents[2] / "app/src/main/res/raw"
t = np.arange(N) / RATE
chance = np.random.default_rng(1447)


def noise(shape, n=N):
    """Noise with the loudness [shape] gives to each frequency."""
    spectrum = np.fft.rfft(chance.standard_normal(n))
    out = np.fft.irfft(spectrum * shape(np.fft.rfftfreq(n, 1 / RATE)), n)
    return out / np.abs(out).max()


def band(low, high, slope=2.0):
    return lambda f: 1 / np.sqrt(1 + (low / np.maximum(f, 1e-3)) ** (2 * slope)) / np.sqrt(1 + (f / high) ** (2 * slope))


def slow(period, low, high, phase=0.0):
    """Goes up and down between [low] and [high]."""
    return low + (high - low) * (0.5 - 0.5 * np.cos(2 * np.pi * t / period + phase))


def room(sound, seconds, wet, bright=3000):
    """The sound in a large room, a little different for each ear."""
    n = int(RATE * seconds)
    tail = noise(band(120, bright, 1.2), n) * np.exp(-6.0 * np.arange(n) / n)
    tail /= np.sqrt((tail ** 2).sum())
    size = N + n
    out = np.fft.irfft(np.fft.rfft(sound, size) * np.fft.rfft(tail, size), size)[:N]
    return sound * (1 - wet) + out * wet


def add(track, at, sound):
    start = int(at * RATE)
    if start < 0 or start >= N:
        return
    part = sound[: N - start]
    track[start:start + len(part)] += part


def rain():
    ears = []
    drops = [(chance.uniform(0, SECONDS), chance.uniform(700, 2600), chance.uniform(0.2, 1) ** 3, chance.uniform(0, 1))
             for _ in range(1500)]
    for ear in (0, 1):
        soft = noise(band(500, 6000, 0.8)) * slow(19, 0.5, 0.75, ear) + 0.5 * noise(band(90, 420, 1.2)) * slow(27, 0.5, 0.9)
        track = 0.42 * soft
        for at, pitch, loud, side in drops:
            m = int(RATE * 0.05)
            x = np.arange(m) / RATE
            drop = np.sin(2 * np.pi * (pitch * x + pitch * 3 * x ** 2)) * np.exp(-x * 110) * (1 - np.exp(-x * 1500))
            add(track, at + 0.0004 * ear, 0.16 * loud * (side if ear else 1 - side) * drop)
        ears.append(room(track, 1.2, 0.25, 5000))
    return ears


def sea():
    ears = [0.12 * noise(band(60, 300, 1.0)) for _ in (0, 1)]
    at = -5.0
    while at < SECONDS:
        long = chance.uniform(8, 11)
        n = int(RATE * long)
        x = np.arange(n) / n
        # It comes, breaks and runs back over the sand.
        swell = np.where(x < 0.38, (x / 0.38) ** 2.4, np.exp(-(x - 0.38) * 5.2)) * np.minimum(1, (1 - x) * 8)
        loud, side = chance.uniform(0.6, 1), chance.uniform(0.35, 0.65)
        low, high = noise(band(70, 700, 1.1), n), noise(band(900, 5200, 0.9), n)
        wave = loud * (0.8 * low * swell + 0.42 * high * np.roll(swell, int(n * 0.05)) ** 1.5)
        for ear in (0, 1):
            whole = wave * (side if ear else 1 - side) * 1.4
            if at < 0:
                add(ears[ear], 0, whole[int(-at * RATE):])
            else:
                add(ears[ear], at + 0.0006 * ear, whole)
        at += long * chance.uniform(0.62, 0.8)
    return [room(ear, 1.6, 0.2, 2500) for ear in ears]


def night():
    """Wind far away in the trees and a few crickets."""
    ears = [0.5 * noise(band(90, 520, 1.3)) * slow(23, 0.25, 0.8, 1 + ear * 0.6) +
            0.12 * noise(band(700, 2600, 1.0)) * slow(17, 0.05, 0.6, ear) for ear in (0, 1)]
    for pitch, every, side, loud, start in ((4150, 1.15, 0.2, 0.05, 0.3), (3820, 1.6, 0.8, 0.045, 0.9), (4420, 2.3, 0.55, 0.025, 1.7)):
        at = start
        while at < SECONDS:
            n = int(RATE * 0.46)
            x = np.arange(n) / RATE
            chirp = np.sin(2 * np.pi * pitch * x) * np.clip(np.sin(2 * np.pi * 15.2 * x), 0, 1) ** 2 * np.sin(np.pi * x / 0.46)
            for ear in (0, 1):
                add(ears[ear], at, loud * (side if ear else 1 - side) * 2 * chirp)
            at += every * chance.uniform(0.92, 1.12) + (3.5 if chance.random() < 0.12 else 0)
    return [room(ear, 1.4, 0.3, 5000) for ear in ears]


def throat(pitch, loud, mouth):
    """One low voice with a closed mouth: a row of overtones, made louder where a mouth lets them out."""
    phase = 2 * np.pi * np.cumsum(pitch) / RATE
    out = np.zeros(len(pitch))
    for k in range(1, 26):
        f = pitch * k
        open_ = sum(g / (1 + ((f - c) / w) ** 2) for c, w, g in mouth)
        out += np.sin(k * phase + k * k * 0.7) * open_ / k ** 0.9
    return out * loud


def hum():
    """A slow tune over one lasting note, in the scale of Bayati, hummed by six voices."""
    root = 110.0
    steps = {1: 0, 2: 1.5, 3: 3, 4: 5, 5: 7, 0: -2, -1: -4}
    tune = [(1, 3.4), (3, 2.0), (4, 3.6), (3, 1.6), (2, 1.6), (1, 4.2), None, (4, 2.8), (5, 3.6), (4, 1.6), (3, 1.8), (2, 1.8), (1, 4.4),
            None, (0, 1.8), (1, 1.6), (3, 2.2), (2, 1.8), (1, 5.0)]
    ears = [np.zeros(N), np.zeros(N)]
    mouth = [(260, 130, 1.0), (900, 220, 0.16), (2200, 420, 0.035)]
    for voice in range(6):
        pitch, loud = np.zeros(N), np.zeros(N)
        at = 0.5 + chance.uniform(0, 0.12)
        for note in tune:
            if note is None:
                at += 1.1
                continue
            step, long = note
            a, b = int(at * RATE), min(N, int((at + long) * RATE))
            pitch[a:b] = steps[step]
            loud[a:b] = 1
            at += long
        last = 0.0
        held = np.where(loud > 0, pitch, np.nan)
        for i in np.flatnonzero(np.diff(np.concatenate([[0], loud])) != 0):
            if loud[i] == 0:
                end = np.flatnonzero(loud[i:] > 0)
                stop = i + (end[0] if len(end) else N - i)
                held[i:stop] = held[i - 1] if i else 0
        held = np.nan_to_num(held, nan=last)
        soft = lambda x, s: np.convolve(np.pad(x, (int(RATE * s), 0), "edge")[: N + int(RATE * s) - 1], np.hanning(int(RATE * s)) / np.hanning(int(RATE * s)).sum(), "valid")[:N]
        glide, breath = soft(held, 0.34), soft(loud, 0.7)
        size = min(len(glide), len(breath))
        glide, breath = np.pad(glide, (0, N - size), "edge"), np.pad(breath, (0, N - size))
        sway = 0.13 * np.sin(2 * np.pi * (4.6 + 0.15 * voice) * t + voice) * slow(3.1 + 0.3 * voice, 0.2, 1, voice)
        drift = soft(chance.standard_normal(N), 0.6) * 6
        octave = 0.5 if voice in (0, 3) else 1.0
        sound = throat(root * octave * 2 ** ((glide + sway + drift * 0.1 + chance.uniform(-0.07, 0.07)) / 12), breath * slow(5.3 + voice, 0.72, 1, voice), mouth)
        side = [0.3, 0.7, 0.42, 0.58, 0.2, 0.8][voice]
        for ear in (0, 1):
            ears[ear] += sound * (side if ear else 1 - side) * (0.75 if octave < 1 else 1)
    for part, side in ((root / 2, 0.4), (root / 2 * 2 ** (7 / 12), 0.62)):
        still = throat(np.full(N, part) * 2 ** (0.05 * np.sin(2 * np.pi * t / 7.3) / 12), slow(13, 0.5, 0.85, side * 9), mouth)
        for ear in (0, 1):
            ears[ear] += 0.5 * still * (side if ear else 1 - side)
    return [room(ear + 0.012 * noise(band(300, 2400)) * np.abs(ear).max(), 2.8, 0.42, 2200) for ear in ears]


def write(name, ears, loud):
    sound = np.stack(ears, 1)
    sound -= sound.mean(0)
    sound *= loud / np.sqrt((sound ** 2).mean())
    rise = np.sin(np.pi / 2 * np.minimum(1, np.minimum(t, t[::-1]) / RISE))
    sound = np.tanh(sound * rise[:, None])
    raw = (sound * 32000).astype("<i2").tobytes()
    subprocess.run(
        ["ffmpeg", "-loglevel", "error", "-y", "-f", "s16le", "-ar", str(RATE), "-ac", "2", "-i", "-", "-c:a", "libvorbis",
         "-q:a", "2", "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", str(OUT / f"bed_{name}.ogg")],
        input=raw, check=True)


write("rain", rain(), 0.09)
write("sea", sea(), 0.1)
write("night", night(), 0.075)
write("hum", hum(), 0.11)
