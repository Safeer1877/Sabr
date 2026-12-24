#!/usr/bin/env python3
"""Makes Sabr's own soft sound: a drop that falls into still water, and two quiet notes that ring after it.

It is made from numbers alone, so nobody else holds any right in it.

    python3 scripts/sound/chime.py <ffmpeg>
"""
import pathlib
import subprocess
import sys
import tempfile

import numpy as np
from scipy.io import wavfile
from scipy.signal import fftconvolve

RATE = 48_000
ROOT = pathlib.Path(__file__).resolve().parents[2]


def note(pitch, length, soft=0.014):
    """A bowl that is touched, not struck: few overtones, and the higher ones die first."""
    t = np.arange(int(RATE * length)) / RATE
    sound = np.zeros_like(t)
    for ratio, loud, fall in ((1, 1.0, 1.9), (1.003, 0.45, 2.1), (2.0, 0.22, 3.6), (2.97, 0.09, 6.5), (4.1, 0.03, 11.0)):
        sound += loud * np.sin(2 * np.pi * pitch * ratio * t) * np.exp(-fall * t)
    return sound * (1 - np.exp(-t / soft))


def drop():
    """The bubble under a drop: a short tone that rises as it closes."""
    t = np.arange(int(RATE * 0.16)) / RATE
    pitch = 620 + 900 * (t / 0.16) ** 1.6
    return np.sin(2 * np.pi * np.cumsum(pitch) / RATE) * np.exp(-t * 34) * (1 - np.exp(-t / 0.002))


def add(whole, part, at, loud):
    start = int(RATE * at)
    end = min(len(whole), start + len(part))
    whole[start:end] += loud * part[: end - start]


def chime():
    whole = np.zeros(int(RATE * 2.8))
    add(whole, drop(), 0.0, 0.42)
    add(whole, note(587.33, 2.7), 0.07, 0.62)
    add(whole, note(880.0, 2.4), 0.36, 0.46)
    # The room: a short, dark echo.
    noise = np.random.default_rng(7).normal(size=int(RATE * 0.9))
    room = noise * np.exp(-np.arange(len(noise)) / RATE * 6.5)
    room = fftconvolve(room, np.hanning(41) / np.hanning(41).sum(), mode="same")
    echo = fftconvolve(whole, room)[: len(whole)]
    whole = whole + 0.16 * echo / np.abs(echo).max()
    fade = int(RATE * 0.5)
    whole[-fade:] *= np.cos(np.linspace(0, np.pi / 2, fade)) ** 2
    return 0.42 * whole / np.abs(whole).max()


def main():
    ffmpeg = sys.argv[1]
    with tempfile.TemporaryDirectory() as folder:
        source = f"{folder}/chime.wav"
        wavfile.write(source, RATE, (chime() * 32767).astype(np.int16))
        run = [ffmpeg, "-y", "-loglevel", "error", "-i", source]
        subprocess.run([*run, "-c:a", "libvorbis", "-q:a", "4", ROOT / "app/src/main/res/raw/chime.ogg"], check=True)
        target = ROOT / "ios/Sabr/Resources/chime.caf"
        subprocess.run([*run, "-c:a", "pcm_s16le", "-ar", "32000", target], check=True)


if __name__ == "__main__":
    main()
