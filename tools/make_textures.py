"""Erzeugt die Menü-Bilder: runde Ecken und Symbole, je Pixelgröße passend (scharf)."""
import math, os
from PIL import Image, ImageDraw

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src/main/resources/assets/hugosmp_moneylog/textures/gui")
S = 12          # Zeichenfläche: 24 Einheiten, 12-fach vergrößert
N = 24 * S


def white(mask):
    img = Image.new("RGBA", mask.size, (255, 255, 255, 0))
    img.putalpha(mask)
    return img


class Pen:
    def __init__(self):
        self.mask = Image.new("L", (N, N), 0)
        self.d = ImageDraw.Draw(self.mask)

    def line(self, *pts, w=2.2, fill=255):
        p = [(x * S, y * S) for x, y in pts]
        self.d.line(p, fill=fill, width=int(w * S), joint="curve")
        for x, y in (p[0], p[-1]):
            r = w * S / 2
            self.d.ellipse((x - r, y - r, x + r, y + r), fill=fill)

    def box(self, x0, y0, x1, y1, r=2.5, w=2.2, fill=False):
        self.d.rounded_rectangle((x0 * S, y0 * S, x1 * S, y1 * S), radius=r * S,
                                 fill=255 if fill else None, outline=255, width=int(w * S))

    def circle(self, cx, cy, r, w=2.2, fill=False, value=255):
        self.d.ellipse(((cx - r) * S, (cy - r) * S, (cx + r) * S, (cy + r) * S),
                       fill=value if fill else None, outline=value, width=int(w * S))

    def arc(self, cx, cy, r, a0, a1, w=2.2):
        self.d.arc(((cx - r) * S, (cy - r) * S, (cx + r) * S, (cy + r) * S), a0, a1, fill=255, width=int(w * S))

    def poly(self, *pts):
        self.d.polygon([(x * S, y * S) for x, y in pts], fill=255)


ICONS = {}


def icon(fn):
    ICONS[fn.__name__.strip("_")] = fn
    return fn


@icon
def _list(p):
    for y in (6, 12, 18):
        p.circle(4.5, y, 1.5, fill=True); p.line((9, y), (20, y))

@icon
def coin(p):
    p.circle(12, 12, 10); p.line((12, 7), (12, 17)); p.arc(12, 9.7, 2.6, 90, 340, 2); p.arc(12, 14.3, 2.6, 270, 160, 2)

@icon
def pin(p):
    p.arc(12, 9.5, 7, 150, 390); p.line((6, 13), (12, 22), (18, 13)); p.circle(12, 9.5, 2.5, fill=True)

@icon
def clock(p):
    p.circle(12, 12, 10); p.line((12, 7), (12, 12), (16, 14))

@icon
def size(p):
    p.line((14, 4), (20, 4), (20, 10)); p.line((20, 4), (14, 10)); p.line((10, 20), (4, 20), (4, 14)); p.line((4, 20), (10, 14))

@icon
def back(p):
    p.box(3, 3, 21, 21, 4); p.line((8, 16), (16, 8), w=1.8); p.line((8, 11), (11, 8), w=1.8); p.line((13, 16), (16, 13), w=1.8)

@icon
def bar(p):
    p.box(2, 8, 22, 16, 4); p.box(5, 10.5, 14, 13.5, 1.5, fill=True, w=1)

@icon
def chat(p):
    p.box(3, 4, 21, 17, 4); p.poly((7, 16), (7, 22), (13, 16))

@icon
def hash_(p):
    p.line((10, 4), (8, 20)); p.line((16, 4), (14, 20)); p.line((5, 9), (20, 9)); p.line((4, 15), (19, 15))

@icon
def copy(p):
    p.box(8, 8, 20, 21, 3); p.line((5, 16), (4, 16), (4, 4), (15, 4), (15, 5))

@icon
def drop(p):
    p.poly((12, 2), (18.2, 11), (5.8, 11)); p.circle(12, 14.5, 7.2, fill=True)

@icon
def tag(p):
    p.line((3, 3), (12, 3), (21, 12), (12, 21), (3, 12), (3, 3)); p.circle(8, 8, 1.6, fill=True)

@icon
def down(p):
    p.line((12, 3), (12, 15)); p.line((7, 10), (12, 15), (17, 10)); p.line((4, 20), (20, 20))

@icon
def up(p):
    p.line((12, 16), (12, 4)); p.line((7, 9), (12, 4), (17, 9)); p.line((4, 20), (20, 20))

@icon
def plus(p):
    p.line((12, 5), (12, 19), w=2.6); p.line((5, 12), (19, 12), w=2.6)

@icon
def count(p):
    p.line((5, 20), (5, 14), w=3); p.line((12, 20), (12, 9), w=3); p.line((19, 20), (19, 4), w=3)

@icon
def spark(p):
    def star(cx, cy, r):
        pts = []
        for i in range(8):
            a = math.pi * i / 4 - math.pi / 2
            q = r if i % 2 == 0 else r * 0.3
            pts.append((cx + q * math.cos(a), cy + q * math.sin(a)))
        p.poly(*pts)
    star(10, 13, 10); star(19, 5, 4.5)

@icon
def power(p):
    p.arc(12, 13, 8.5, 310, 230); p.line((12, 3), (12, 11))

@icon
def fly(p):
    p.line((21, 3), (10, 14)); p.line((21, 3), (14, 21), (10, 14), (3, 10), (21, 3))

@icon
def text(p):
    p.line((4, 7), (4, 4), (20, 4), (20, 7)); p.line((12, 4), (12, 20)); p.line((9, 20), (15, 20))

def speaker(p):
    p.poly((3, 9), (7, 9), (13, 4), (13, 20), (7, 15), (3, 15))

@icon
def sound(p):
    speaker(p); p.arc(13, 12, 4.5, 305, 55); p.arc(13, 12, 8.5, 310, 50)

@icon
def volume(p):
    for i, h in enumerate((5, 9, 13, 17)):
        p.line((4.5 + i * 5, 20), (4.5 + i * 5, 20 - h), w=2.8)

@icon
def server(p):
    p.box(3, 3, 21, 11, 2.5); p.box(3, 13, 21, 21, 2.5); p.circle(7.5, 7, 1.2, fill=True); p.circle(7.5, 17, 1.2, fill=True)

@icon
def pages(p):
    p.box(5, 2, 19, 22, 3); p.line((9, 8), (15, 8), w=1.8); p.line((9, 12), (15, 12), w=1.8); p.line((9, 16), (13, 16), w=1.8)

@icon
def pause(p):
    p.line((8, 5), (8, 19), w=3.6); p.line((16, 5), (16, 19), w=3.6)

@icon
def replay(p):
    p.arc(12, 12, 8.5, 270, 200); p.poly((13.5, 0), (8, 3.6), (13.5, 7.4))

@icon
def stop(p):
    p.line((6, 6), (18, 18), w=2.6); p.line((18, 6), (6, 18), w=2.6)

@icon
def gear(p):
    for i in range(8):
        a = math.pi * i / 4
        p.line((12 + 7 * math.cos(a), 12 + 7 * math.sin(a)), (12 + 9.5 * math.cos(a), 12 + 9.5 * math.sin(a)), w=3.2)
    p.circle(12, 12, 7.5, w=4)

@icon
def search(p):
    p.circle(10, 10, 7); p.line((15, 15), (21, 21))

@icon
def soon(p):
    for x in (5, 12, 19):
        p.circle(x, 12, 2.3, fill=True)

def heart_shape(p, grow=0, value=255):
    pts = []
    for i in range(120):
        t = 2 * math.pi * i / 120
        x = 16 * math.sin(t) ** 3
        y = 13 * math.cos(t) - 5 * math.cos(2 * t) - 2 * math.cos(3 * t) - math.cos(4 * t)
        k = (0.6 + grow) if True else 0
        pts.append(((12 + x * k) * S, (10.8 - y * k) * S))
    p.d.polygon(pts, fill=value)

@icon
def heart(p):
    heart_shape(p)

@icon
def heartline(p):
    heart_shape(p); heart_shape(p, -0.14, 0)

@icon
def logo(p):
    p.circle(9, 9, 8, fill=True); p.circle(15, 15, 9.5, fill=True, value=0); p.circle(15, 15, 8, fill=True)
    p.circle(15, 15, 4.6, w=1.8, value=0)


os.makedirs(ROOT + "/icon", exist_ok=True)
os.makedirs(ROOT + "/circle", exist_ok=True)
for name, fn in ICONS.items():
    pen = Pen()
    fn(pen)
    for px in range(12, 145 if name == "logo" else 73, 6):
        white(pen.mask.resize((px, px), Image.LANCZOS)).save(f"{ROOT}/icon/{name}_{px}.png", optimize=True)
for r in range(1, 73):
    big = Image.new("L", (2 * r * 8, 2 * r * 8), 0)
    ImageDraw.Draw(big).ellipse((0, 0, 2 * r * 8 - 1, 2 * r * 8 - 1), fill=255)
    white(big.resize((2 * r, 2 * r), Image.BOX)).save(f"{ROOT}/circle/{r}.png", optimize=True)
    for t in (1, 2):  # dünner Rand, 1 oder 2 Pixel dick
        ring = big.copy()
        if r > t:
            ImageDraw.Draw(ring).ellipse((t * 8, t * 8, (2 * r - t) * 8 - 1, (2 * r - t) * 8 - 1), fill=0)
        white(ring.resize((2 * r, 2 * r), Image.BOX)).save(f"{ROOT}/circle/ring{t}_{r}.png", optimize=True)

if __name__ == "__main__" and os.environ.get("SHEET"):
    names = list(ICONS)
    sheet = Image.new("RGB", (8 * 70, ((len(names) + 7) // 8) * 80), (40, 28, 33))
    d = ImageDraw.Draw(sheet)
    for i, n in enumerate(names):
        im = Image.open(f"{ROOT}/icon/{n}_48.png")
        x, y = i % 8 * 70 + 11, i // 8 * 80 + 8
        sheet.paste(im, (x, y), im)
        d.text((x, y + 54), n, fill=(180, 170, 175))
    sheet.save(os.environ["SHEET"])
