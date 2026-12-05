"""Membuat efek suara UI gamedeckV (WAV 44.1 kHz mono) dengan numpy.
Jalankan: python3 tools/gen_sounds.py
"""
import os
import wave
import numpy as np

SR = 44100
OUT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets", "sfx")
os.makedirs(OUT, exist_ok=True)


def tone(freq, dur, decay=18.0, harm=(1.0, 0.3, 0.1)):
    t = np.arange(int(SR * dur)) / SR
    y = sum(a * np.sin(2 * np.pi * freq * (i + 1) * t) for i, a in enumerate(harm))
    return y * np.exp(-decay * t) * np.minimum(1, t * 600)


def save(name, y, gain=0.6):
    y = y / (np.max(np.abs(y)) + 1e-9) * gain
    with wave.open(os.path.join(OUT, name + ".wav"), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes((y * 32767).astype(np.int16).tobytes())
    print("ok", name)


# tick: klik lembut saat berpindah pilihan
t1 = tone(1760, 0.07, 55, (1, 0.25, 0))
t2 = 0.4 * tone(2640, 0.05, 70, (1, 0, 0))
t1[:len(t2)] += t2
save("tick", t1, 0.45)

# ok: dua nada naik saat game dibuka
a = tone(660, 0.25, 9)
b = tone(990, 0.35, 7)
y = np.zeros(int(SR * 0.6))
y[:len(a)] += a
y[int(SR * 0.09):int(SR * 0.09) + len(b)] += b
save("ok", y, 0.6)
