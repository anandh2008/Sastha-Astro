"""Builds all Android icons + plain splash from ONE image.
Usage: python3 make_icons.py logo.jpg android/app/src/main/res
"""
import io, os, sys
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

SRC, RES = sys.argv[1], sys.argv[2]
DENS = {'mdpi': 1, 'hdpi': 1.5, 'xhdpi': 2, 'xxhdpi': 3, 'xxxhdpi': 4}

im = Image.open(SRC).convert('RGB')
if im.size != (1024, 1024):
    im = im.resize((1024, 1024), Image.LANCZOS)
arr = np.array(im)
# ---- measure the yantra (bright gold pixels) so it can be centred exactly
lum = arr.astype(float).mean(axis=2)
ys, xs = np.where(lum > 130)
x0, x1, y0, y1 = int(np.percentile(xs, 0.3)), int(np.percentile(xs, 99.7)), int(np.percentile(ys, 0.3)), int(np.percentile(ys, 99.7))
cx, cy = (x0 + x1) / 2, (y0 + y1) / 2
half = max(x1 - x0, y1 - y0) / 2
print('yantra bbox', (x0, y0, x1, y1), 'centre', (cx, cy), 'half-size', half)

# edge colour (for the adaptive-icon background colour value)
ring = np.concatenate([arr[:12].reshape(-1, 3), arr[-12:].reshape(-1, 3), arr[:, :12].reshape(-1, 3), arr[:, -12:].reshape(-1, 3)])
bg = tuple(int(v) for v in ring.mean(axis=0))
print('edge colour', bg)


def rounded_mask(size, frac, ss=4):
    big = size * ss
    m = Image.new('L', (big, big), 0)
    ImageDraw.Draw(m).rounded_rectangle([0, 0, big - 1, big - 1], radius=int(big * frac), fill=255)
    return m.resize((size, size), Image.LANCZOS)


def circle_mask(size, ss=4):
    big = size * ss
    m = Image.new('L', (big, big), 0)
    ImageDraw.Draw(m).ellipse([0, 0, big - 1, big - 1], fill=255)
    return m.resize((size, size), Image.LANCZOS)


def save(img, rel):
    p = os.path.join(RES, rel)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    img.save(p, optimize=True)


# ---- legacy launcher icons (Android 5-7) : rounded square + round
for d, f in DENS.items():
    px = int(round(48 * f))
    base = im.resize((px, px), Image.LANCZOS).convert('RGBA')
    sq = base.copy(); sq.putalpha(rounded_mask(px, 0.16))
    rd = base.copy(); rd.putalpha(circle_mask(px))
    save(sq, f'mipmap-{d}/ic_launcher.png')
    save(rd, f'mipmap-{d}/ic_launcher_round.png')

# ---- adaptive foreground (108dp canvas, yantra centred, scaled to sit inside the visible circle)
PAD = 460
ext = Image.fromarray(np.pad(arr, ((PAD, PAD), (PAD, PAD), (0, 0)), mode='reflect'))
blur = ext.filter(ImageFilter.GaussianBlur(30))
mask = Image.new('L', ext.size, 0)
ImageDraw.Draw(mask).rectangle([PAD + 6, PAD + 6, PAD + 1024 - 7, PAD + 1024 - 7], fill=255)
mask = mask.filter(ImageFilter.GaussianBlur(10))
comp = Image.composite(ext, blur, mask)
DP_HALF = 30.0                       # yantra half-size in dp (safe visible radius is 33dp)
s = DP_HALF / half                   # dp per source pixel
win = 108 / s
box = tuple(int(round(v)) for v in (cx + PAD - win / 2, cy + PAD - win / 2, cx + PAD + win / 2, cy + PAD + win / 2))
assert box[0] >= 0 and box[1] >= 0 and box[2] <= ext.size[0] and box[3] <= ext.size[1], box
master = comp.crop(box)
fg = {}
for d, f in DENS.items():
    px = int(round(108 * f))
    fg[d] = master.resize((px, px), Image.LANCZOS)
    save(fg[d], f'mipmap-{d}/sastha_foreground.png')

# ---- xml resources (unique names, so they cannot clash with the Capacitor template)
adaptive = '''<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/sastha_icon_bg"/>
    <foreground android:drawable="@mipmap/sastha_foreground"/>
</adaptive-icon>
'''
os.makedirs(os.path.join(RES,'mipmap-anydpi-v26'), exist_ok=True)
os.makedirs(os.path.join(RES,'values'), exist_ok=True)
for n in ('ic_launcher.xml', 'ic_launcher_round.xml'):
    open(os.path.join(RES,'mipmap-anydpi-v26',n), 'w').write(adaptive)
open(os.path.join(RES,'values','sastha_icon.xml'), 'w').write(
    '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n    <color name="sastha_icon_bg">#%02X%02X%02X</color>\n</resources>\n' % bg)

# ---- splash: replace every Capacitor splash.png with a plain colour (= app background)
n = 0
for dp, _, fs in os.walk(RES):
    for f in fs:
        if f == 'splash.png':
            Image.new('RGB', (16, 16), (246, 247, 249)).save(os.path.join(dp, f)); n += 1
print('splash replaced:', n)
print('icons done')
