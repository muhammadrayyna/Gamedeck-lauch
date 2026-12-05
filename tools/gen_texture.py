"""Membuat tekstur titik halus (tile 24x24) untuk latar gamedeckV.
Jalankan: python3 tools/gen_texture.py
"""
import os
from PIL import Image, ImageDraw

OUT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets", "tex")
os.makedirs(OUT, exist_ok=True)
S = 24
im = Image.new("RGBA", (S, S), (0, 0, 0, 0))
d = ImageDraw.Draw(im)
d.rectangle((0, 0, S - 1, S - 1), outline=(255, 255, 255, 10))
d.rectangle((10, 10, 13, 13), fill=(255, 255, 255, 46))
im.save(os.path.join(OUT, "dots.png"))
print("ok dots")
