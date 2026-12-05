"""Membuat wallpaper bawaan gamedeckV (2280x1080, mode lanskap) dengan numpy + Pillow.
Jalankan: python3 tools/gen_wallpapers.py
"""
import os
import numpy as np
from PIL import Image

W, H = 2280, 1080
OUT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets", "wallpapers")
os.makedirs(OUT, exist_ok=True)
Y, X = np.mgrid[0:H, 0:W].astype(np.float32)
U, V = X / W, Y / H


def hexc(s):
    s = s.lstrip("#")
    return np.array([int(s[i:i + 2], 16) for i in (0, 2, 4)], np.float32) / 255.0


def lerp(a, b, t):
    return a + (b - a) * t[..., None]


def vgrad(stops):
    """stops: [(pos, '#hex'), ...] -> gambar gradasi vertikal."""
    img = np.zeros((H, W, 3), np.float32)
    ps = [p for p, _ in stops]
    cs = [hexc(c) for _, c in stops]
    for ch in range(3):
        img[..., ch] = np.interp(V, ps, [c[ch] for c in cs])
    return img


def noise(scale, seed):
    r = np.random.default_rng(seed)
    g = r.random((H // scale + 3, W // scale + 3)).astype(np.float32)
    im = Image.fromarray((g * 255).astype(np.uint8)).resize((W + scale, H + scale), Image.BICUBIC)
    return np.asarray(im, np.float32)[:H, :W] / 255.0


def fbm(seed, base=420, octaves=5):
    n, amp, tot = np.zeros((H, W), np.float32), 1.0, 0.0
    for o in range(octaves):
        n += noise(max(4, base // (2 ** o)), seed + o) * amp
        tot += amp
        amp *= 0.5
    return n / tot


def smooth(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def stars(img, seed, n=700, top=1.0):
    r = np.random.default_rng(seed)
    for _ in range(n):
        x, y = r.integers(0, W), int(r.random() * H * top)
        b = r.random() ** 3
        rad = 1 + int(r.random() * 2)
        img[max(0, y - rad):y + rad, max(0, x - rad):x + rad] += b * 0.9
    return img


def vignette(img, k=0.45):
    d = np.sqrt((U - 0.5) ** 2 + (V - 0.5) ** 2)
    return img * (1 - k * smooth(0.25, 0.85, d))[..., None]


def finish(img, name):
    img = vignette(img)
    r = np.random.default_rng(7)
    img = img + r.normal(0, 0.012, (H, W, 1)).astype(np.float32)
    im = Image.fromarray((np.clip(img, 0, 1) * 255).astype(np.uint8))
    im.save(os.path.join(OUT, name + ".jpg"), quality=86, optimize=True)
    print("ok", name)


def wave():
    img = vgrad([(0, "#040a2a"), (0.5, "#0a2278"), (1, "#0d49b8")])
    for k in range(9):
        base = 0.28 + k * 0.075
        ph = k * 0.9
        yc = (base + 0.035 * np.sin(U * 6.28 * 1.1 + ph) + 0.022 * np.sin(U * 6.28 * 2.3 + ph * 1.7)) * H
        m = smooth(-6, 6, Y - yc)
        tint = lerp(np.full((H, W, 3), hexc("#6fb4ff")), np.full((H, W, 3), hexc("#ffffff")), np.full((H, W), k / 9, np.float32))
        img = img + tint * (m * 0.055)[..., None]
        edge = np.exp(-((Y - yc) / 3.2) ** 2)
        img = img + hexc("#bfe0ff") * (edge * 0.35)[..., None]
    glow = np.exp(-(((U - 0.75) / 0.5) ** 2 + ((V - 0.2) / 0.25) ** 2))
    img += hexc("#4a8bff") * (glow * 0.28)[..., None]
    return stars(img, 1, 260, 0.45)


def aurora():
    img = vgrad([(0, "#02040c"), (1, "#07142a")])
    n = fbm(11, 380, 4)
    cols = [hexc("#2dffb0"), hexc("#3aa8ff"), hexc("#a56bff")]
    for i, c in enumerate(cols):
        cx = 0.25 + 0.25 * i + 0.1 * np.sin(V * 6 + i * 2) + (n - 0.5) * 0.5
        band = np.exp(-((U - cx) / (0.07 + 0.03 * i)) ** 2)
        fall = smooth(0.05, 0.35, V) * (1 - smooth(0.55, 0.95, V))
        img += c * (band * fall * (0.35 + 0.5 * n))[..., None]
    return stars(img, 2, 900, 0.8)


def nebula():
    a, b = fbm(21, 520, 6), fbm(37, 300, 5)
    img = vgrad([(0, "#05010f"), (1, "#0b0420")])
    img += hexc("#7a2cff") * (smooth(0.45, 0.8, a) * 0.8)[..., None]
    img += hexc("#ff3d9a") * (smooth(0.5, 0.85, b) * smooth(0.3, 0.7, a) * 0.7)[..., None]
    img += hexc("#2d7bff") * (smooth(0.55, 0.9, fbm(51, 380, 4)) * 0.55)[..., None]
    return stars(img, 3, 1100, 1.0)


def neon():
    img = vgrad([(0, "#0b0222"), (0.55, "#3a0a5e"), (0.62, "#ff4f8b"), (0.63, "#12031f"), (1, "#12031f")])
    cx, cy, R = 0.5 * W, 0.46 * H, 0.27 * min(W, H)
    d = np.sqrt((X - cx) ** 2 + (Y - cy) ** 2)
    sun = smooth(R, R - 4, d)
    sunc = lerp(np.full((H, W, 3), hexc("#ffd23f")), np.full((H, W, 3), hexc("#ff2e88")), np.clip((Y - (cy - R)) / (2 * R), 0, 1))
    stripe = ((Y - cy) % 46) < np.clip((Y - cy) / R, 0, 1) * 30
    stripe &= Y > cy
    sun = sun * (1 - stripe.astype(np.float32))
    img = img * (1 - sun[..., None]) + sunc * sun[..., None]
    hz = 0.63 * H
    below = Y > hz
    z = np.where(below, (Y - hz) / (H - hz) + 1e-3, 1)
    gx = (X - W / 2) / (z * W * 0.9)
    lines = np.exp(-((np.abs(gx * 12 - np.round(gx * 12))) / 0.05) ** 2) * below
    gy = 1 / z
    rows = np.exp(-((np.abs(gy * 1.4 - np.round(gy * 1.4))) / 0.07) ** 2) * below * smooth(0, 0.15, z)
    g = np.clip(lines * smooth(0, 0.12, z) + rows, 0, 1)
    img += hexc("#27e6ff") * (g * 0.9)[..., None]
    img += hexc("#ff4f8b") * (np.exp(-((Y - hz) / 10) ** 2) * 0.6)[..., None]
    return stars(img, 4, 300, 0.4)


def dusk():
    img = vgrad([(0, "#1a1550"), (0.35, "#8a3a8f"), (0.6, "#ff7a59"), (0.75, "#ffc26b"), (1, "#2a1238")])
    cx, cy = 0.5 * W, 0.62 * H
    d = np.sqrt((X - cx) ** 2 + (Y - cy) ** 2)
    img += hexc("#ffe2a8") * (np.exp(-(d / 260) ** 2) * 0.8)[..., None]
    for i, (col, base, amp, sd) in enumerate([("#4b2a70", 0.72, 0.07, 61), ("#2e1857", 0.8, 0.08, 62), ("#150a33", 0.9, 0.07, 63)]):
        ridge = (base + (fbm(sd, 360, 5) - 0.5) * amp * 2.6) * H
        m = smooth(-2, 2, Y - ridge)
        img = img * (1 - m[..., None]) + hexc(col) * m[..., None]
    return stars(img, 5, 250, 0.3)


def beam():
    img = vgrad([(0, "#03121a"), (1, "#041f26")])
    n = fbm(71, 500, 4)
    for i in range(6):
        ang = 0.25 + i * 0.13
        t = (U - 0.1) * np.cos(ang) + (V + 0.1) * np.sin(ang) * 0.45
        t = (t * 3 + i * 0.37 + n * 0.3) % 1.0
        band = np.exp(-((t - 0.5) / 0.05) ** 2)
        img += hexc("#19e3c6") * (band * (0.1 + 0.07 * i) * (1 - V * 0.5))[..., None]
    img += hexc("#00a6a6") * (np.exp(-(((U - 0.2) / 0.5) ** 2 + ((V - 0.05) / 0.2) ** 2)) * 0.35)[..., None]
    return stars(img, 6, 350, 0.6)


for name, fn in [("wave", wave), ("aurora", aurora), ("nebula", nebula), ("neon", neon), ("dusk", dusk), ("beam", beam)]:
    finish(fn(), name)
