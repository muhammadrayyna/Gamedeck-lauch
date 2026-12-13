"""Membuat efek suara UI gamedeckV (WAV 44.1 kHz mono) dengan numpy.
Jalankan: python3 tools/gen_sounds.py
"""
import os
import wave
import numpy as np

SR = 44100
OUT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets", "sfx")
os.makedirs(OUT, exist_ok=True)


def tone(freq, dur, decay=18.0, harm=(1.0,), glide=0.0, atk=0.008):
    """nada sinus lembut: serangan halus 8 ms, peluruhan eksponensial, opsional meluncur turun"""
    t = np.arange(int(SR * dur)) / SR
    f = freq * (1 + glide * np.exp(-t * 40))
    ph = 2 * np.pi * np.cumsum(f) / SR
    y = sum(a * np.sin(ph * (i + 1)) for i, a in enumerate(harm))
    return y * np.exp(-decay * t) * np.minimum(1, t / atk) * np.minimum(1, (dur - t) / 0.02)


def smooth(y, n=24):
    k = np.ones(n) / n  # pelembut sederhana (low-pass) supaya tidak tajam
    return np.convolve(y, k, mode="same")


def save(name, y, gain=0.6):
    y = y / (np.max(np.abs(y)) + 1e-9) * gain
    with wave.open(os.path.join(OUT, name + ".wav"), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes((y * 32767).astype(np.int16).tobytes())
    print("ok", name)


# tick: gelembung kecil yang lembut
save("tick", smooth(tone(880, 0.09, 38, (1, 0.12), glide=0.25)), 0.35)

# ok: dua nada turun-naik pelan, seperti lonceng halus
a = tone(523.25, 0.4, 9, (1, 0.15))
b = tone(784.0, 0.5, 7, (1, 0.15))
y = np.zeros(int(SR * 0.7))
y[:len(a)] += a
y[int(SR * 0.10):int(SR * 0.10) + len(b)] += b
save("ok", smooth(y, 12), 0.42)

# boot: arpeggio lembut dengan pad rendah
seq = [392.0, 523.25, 659.25, 784.0]
y = np.zeros(int(SR * 1.8))
for i, f in enumerate(seq):
    n = tone(f, 1.2, 3.0, (1, 0.18), atk=0.03)
    o = int(SR * 0.14 * i)
    y[o:o + len(n)] += n * (0.6 + 0.12 * i)
pad = tone(196.0, 1.7, 1.8, (1, 0.3), atk=0.12) * 0.3
y[:len(pad)] += pad
save("boot", smooth(y, 10), 0.4)
