#!/usr/bin/env python3
"""يولّد مؤثرات Mecha 0 برمجيًا (لا ملفات من طرف ثالث): المقدمة، نقرة الأزرار، وبدء الاستماع.

يُشغَّل: python3 tools/make_sounds.py (يحتاج numpy وffmpeg)
"""
import subprocess
from pathlib import Path

import numpy as np

SR = 44100
OUT = Path(__file__).resolve().parent.parent / "app/src/main/res/raw"
rng = np.random.default_rng(25)


def t(sec): return np.arange(int(SR * sec)) / SR


def low(x, hz):
    """مرشح تمرير منخفض بسيط."""
    f = np.fft.rfft(x)
    freq = np.fft.rfftfreq(len(x), 1 / SR)
    return np.fft.irfft(f / (1 + (freq / hz) ** 4), len(x))


def clank(sec=0.5, base=190.0):
    """ضربة معدن: ترددات غير متناسقة تخفت بسرعات مختلفة."""
    x = t(sec)
    ring = sum(a * np.sin(2 * np.pi * base * r * x) * np.exp(-x * d) for r, a, d in [(1, 1, 9), (2.76, .6, 13), (5.4, .35, 18), (8.9, .2, 26)])
    return ring + low(rng.normal(size=len(x)), 3000) * np.exp(-x * 60) * 2


def put(buf, x, at, gain):
    i = int(at * SR)
    n = min(len(x), len(buf) - i)
    buf[i:i + n] += x[:n] * gain


def intro():
    """تشقق الجدار، سقوط الشظايا، محرك يستيقظ، ثم قفل معدني مع ظهور الشعار."""
    buf = np.zeros(int(SR * 3.4))
    for at in (0.05, 0.22, 0.34, 0.5, 0.6, 0.66):
        n = t(0.09)
        put(buf, low(rng.normal(size=len(n)), 5000) * np.exp(-n * 55), at, 0.35)
    x = t(1.1)
    put(buf, low(rng.normal(size=len(x)), 260) * np.exp(-x * 3) * 6, 0.7, 0.5)
    for at, b in ((0.85, 150), (1.1, 210), (1.32, 170)):
        put(buf, clank(0.4, b), at, 0.12)
    x = t(1.5)
    f = 55 + 85 * np.clip(x / 0.9, 0, 1) ** 1.6
    ph = 2 * np.pi * np.cumsum(f) / SR
    servo = (np.sin(ph) + .5 * np.sin(2 * ph) + .3 * np.sin(3.01 * ph)) * np.clip(x / .3, 0, 1) * np.clip((1.5 - x) / .5, 0, 1)
    put(buf, low(servo, 900), 1.6, 0.28)
    put(buf, clank(0.9, 98), 2.2, 0.35)
    return buf


def click():
    x = t(0.05)
    return low(rng.normal(size=len(x)), 4500) * np.exp(-x * 190) * 1.6 + .5 * np.sin(2 * np.pi * 1350 * x) * np.exp(-x * 130)


def listen():
    x = t(0.26)
    a = np.sin(2 * np.pi * 620 * x) * np.exp(-x * 16)
    b = np.sin(2 * np.pi * 930 * x) * np.exp(-x * 14)
    b[: int(.09 * SR)] = 0
    return a * .6 + np.roll(b, 0) * .8


def save(name, x, peak):
    x = x / np.abs(x).max() * peak
    fade = np.minimum(1, np.minimum(np.arange(len(x)), np.arange(len(x))[::-1]) / 60)
    OUT.mkdir(parents=True, exist_ok=True)
    pcm = (x * fade * 32767).astype("<i2").tobytes()
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-f", "s16le", "-ar", str(SR), "-ac", "1", "-i", "-", "-c:a", "libvorbis", "-q:a", "3", str(OUT / f"{name}.ogg")], input=pcm, check=True)


if __name__ == "__main__":
    save("sfx_intro", intro(), 0.8)
    save("sfx_click", click(), 0.45)
    save("sfx_listen", listen(), 0.4)
