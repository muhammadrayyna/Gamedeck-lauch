"""Membuat lapisan animasi HTML+CSS (assets/fx/fx.html) untuk gamedeckV.
Ditampilkan di WebView transparan di belakang UI Java. Bintang dan orb
diacak dengan seed tetap supaya hasilnya konsisten.
Jalankan: python3 tools/gen_fx.py
"""
import os
import random

OUT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets", "fx")
os.makedirs(OUT, exist_ok=True)
rnd = random.Random(21)

stars = []
for _ in range(46):
    x, y = rnd.uniform(0, 100), rnd.uniform(0, 100)
    s = rnd.choice([2, 2, 3, 4])
    d, dl = rnd.uniform(2.5, 6.5), rnd.uniform(0, 6)
    stars.append(f'<i style="left:{x:.1f}%;top:{y:.1f}%;width:{s}px;height:{s}px;--d:{d:.1f}s;--dl:{dl:.1f}s"></i>')

html = f"""<!DOCTYPE html>
<html><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<style>
:root{{--a:#4cc3ff;--b:#7be05a}}
*{{box-sizing:border-box}}
html,body{{margin:0;height:100%;overflow:hidden;background:transparent}}
.o{{position:absolute;border-radius:50%;opacity:.5;
  -webkit-mask-image:radial-gradient(circle,#000 0%,transparent 68%);mask-image:radial-gradient(circle,#000 0%,transparent 68%);
  transition:background-color 1.2s ease}}
.o1{{width:70vmax;height:70vmax;left:-18vmax;top:-28vmax;background:var(--a);animation:f1 19s ease-in-out infinite alternate}}
.o2{{width:62vmax;height:62vmax;right:-20vmax;bottom:-30vmax;background:var(--b);animation:f2 23s ease-in-out infinite alternate}}
.o3{{width:50vmax;height:50vmax;left:38%;top:12%;background:var(--a);opacity:.38;animation:f3 15s ease-in-out infinite alternate}}
.sw{{position:absolute;top:-50%;bottom:-50%;width:34%;left:-40%;
  background:linear-gradient(100deg,transparent,rgba(255,255,255,.07),transparent);
  transform:skewX(-18deg);animation:sw 9s linear infinite}}
.sw2{{animation-delay:-4.5s;width:18%;opacity:.7}}
.st i{{position:absolute;background:#fff;border-radius:50%;opacity:0;animation:tw var(--d) ease-in-out var(--dl) infinite}}
.hz{{position:absolute;left:0;right:0;bottom:0;height:3px;
  background:linear-gradient(90deg,transparent,var(--a),var(--b),transparent);
  box-shadow:0 0 22px 4px var(--a);animation:hz 4s ease-in-out infinite alternate;opacity:.55}}
.sc{{position:absolute;inset:0;background:repeating-linear-gradient(0deg,rgba(255,255,255,.022) 0 1px,transparent 1px 3px)}}
@keyframes f1{{to{{transform:translate(12vmax,10vmax) scale(1.15)}}}}
@keyframes f2{{to{{transform:translate(-14vmax,-8vmax) scale(1.2)}}}}
@keyframes f3{{to{{transform:translate(-10vmax,14vmax) scale(.85)}}}}
@keyframes sw{{to{{left:140%}}}}
@keyframes tw{{0%,100%{{opacity:0;transform:scale(.6)}}50%{{opacity:.9;transform:scale(1.2)}}}}
@keyframes hz{{to{{opacity:.15}}}}
</style></head>
<body>
<div class="o o1"></div><div class="o o2"></div><div class="o o3" id="t"></div>
<div class="sw"></div><div class="sw sw2"></div>
<div class="st">{''.join(stars)}</div>
<div class="sc"></div><div class="hz"></div>
<script>
function setColors(a,b){{var r=document.documentElement.style;r.setProperty('--a',a);r.setProperty('--b',b)}}
function setTint(c){{document.getElementById('t').style.backgroundColor=c}}
</script>
</body></html>
"""
open(os.path.join(OUT, "fx.html"), "w").write(html)
print("ok fx.html", len(html), "bytes")
