"""Makes the smooth shapes, icons and letters for the in-game menus.

One picture ("page") per Minecraft GUI scale, so everything is drawn at exactly the size it
shows on screen and stays sharp. Run it after changing an icon or font:
    python mod/tools/make_ui_assets.py        (needs Pillow, and `npm install` done first)
"""
from pathlib import Path
from math import cos, sin, pi, ceil
from PIL import Image, ImageDraw, ImageFont, ImageChops

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "mod/src/main/resources/moonvale-ui"
FONTS = {  # name: (file, size in GUI pixels)
    "b": (ROOT / "node_modules/@fontsource/barlow/files/barlow-latin-600-normal.woff", 9),
    "t": (ROOT / "node_modules/@fontsource/fredoka/files/fredoka-latin-600-normal.woff", 13),
}
CHARS = [chr(c) for c in range(32, 127)] + ["\u00b0", "\u2026"]
RADII = [1, 2, 3, 4, 5, 6, 7, 8, 10]
SS = 8  # draw this many times bigger, then shrink, for smooth edges


class Pen:
    """Draws on a 24x24 grid."""
    def __init__(self, px):
        self.k = px * SS / 24
        self.im = Image.new("L", (px * SS, px * SS), 0)
        self.d = ImageDraw.Draw(self.im)
        self.px = px

    def dot(self, x, y, r, v=255):
        k = self.k
        self.d.ellipse([(x - r) * k, (y - r) * k, (x + r) * k, (y + r) * k], fill=v)

    def line(self, pts, w=2.4, v=255):
        for (x1, y1), (x2, y2) in zip(pts, pts[1:]):
            n = max(1, int(max(abs(x2 - x1), abs(y2 - y1)) * 8))
            for i in range(n + 1):
                self.dot(x1 + (x2 - x1) * i / n, y1 + (y2 - y1) * i / n, w / 2, v)

    def arc(self, cx, cy, r, a, b, w=2.4):
        n = 90
        self.line([(cx + r * cos((a + (b - a) * i / n) * pi / 180), cy + r * sin((a + (b - a) * i / n) * pi / 180))
                   for i in range(n + 1)], w)

    def poly(self, pts, v=255):
        self.d.polygon([(x * self.k, y * self.k) for x, y in pts], fill=v)

    def done(self):
        return self.im.resize((self.px, self.px), Image.BOX)


def moon(p): p.dot(11, 13, 9); p.dot(15.5, 8.5, 7.5, 0)
def outline(p):
    p.line([(12, 2.5), (20.5, 7.2), (20.5, 16.8), (12, 21.5), (3.5, 16.8), (3.5, 7.2), (12, 2.5)])
    p.line([(3.5, 7.2), (12, 12), (20.5, 7.2)]); p.line([(12, 12), (12, 21.5)])
def cape(p):
    p.line([(8, 3), (16, 3)], 3); p.poly([(7, 3), (17, 3), (20.5, 19), (3.5, 19)])
    for x in (6, 10, 14, 18): p.dot(x, 19, 2.3)
def person(p):
    p.dot(12, 7, 4.3); p.d.pieslice([3.5 * p.k, 13 * p.k, 20.5 * p.k, 31 * p.k], 180, 360, fill=255); p.d.rectangle([0, 21 * p.k, 24 * p.k, 24 * p.k], fill=0)
def aura(p): p.dot(12, 12, 3.4); p.arc(12, 12, 9, 200, 330); p.arc(12, 12, 9, 20, 150)
def sky(p):
    p.dot(8, 15.5, 4.5); p.dot(14, 13, 5.5); p.dot(18, 16.5, 3.5); p.d.rectangle([8 * p.k, 15 * p.k, 18 * p.k, 20 * p.k], fill=255)
    p.dot(5, 6, 1.5); p.dot(19.5, 4.5, 1.7)
def gear(p):
    for i in range(8):
        a = i * pi / 4; p.line([(12 + 6 * cos(a), 12 + 6 * sin(a)), (12 + 8.7 * cos(a), 12 + 8.7 * sin(a))], 4)
    p.dot(12, 12, 7.4); p.dot(12, 12, 3.2, 0)
def search(p): p.arc(10, 10, 6.5, 0, 360); p.line([(15, 15), (20.5, 20.5)])
def grid(p):
    for x in (3, 13.5):
        for y in (3, 13.5): p.d.rounded_rectangle([x * p.k, y * p.k, (x + 7.5) * p.k, (y + 7.5) * p.k], 2 * p.k, fill=255)
def back(p): p.line([(15, 4.5), (7.5, 12), (15, 19.5)], 3)
def minus(p): p.line([(5.5, 12), (18.5, 12)], 3.4)
def plus(p): p.line([(5, 12), (19, 12)], 3.2); p.line([(12, 5), (12, 19)], 3.2)
def check(p): p.line([(4.5, 12.5), (9.8, 18), (19.5, 6.5)], 3.2)

ICONS = {f.__name__: f for f in (moon, outline, cape, person, aura, sky, gear, search, grid, back, minus, plus, check)}
ICON_SIZES = (8, 14)


def page(scale):
    items, lines = [], []
    for r in RADII:  # a full circle; the game uses its four quarters as corners
        px = r * scale
        big = Image.new("L", (px * 2 * SS,) * 2, 0)
        ImageDraw.Draw(big).ellipse([0, 0, px * 2 * SS - 1, px * 2 * SS - 1], fill=255)
        items.append((f"c {r}", big.resize((px * 2, px * 2), Image.BOX), ""))
        if r >= 2:  # the same circle as a 1 px line
            ImageDraw.Draw(big).ellipse([scale * SS, scale * SS, (px * 2 - scale) * SS - 1, (px * 2 - scale) * SS - 1], fill=0)
            items.append((f"r {r}", big.resize((px * 2, px * 2), Image.BOX), ""))
    for name, f in ICONS.items():
        for size in ICON_SIZES:
            p = Pen(size * scale); f(p); items.append((f"i {name}{size}", p.done(), ""))
    for fname, (file, size) in FONTS.items():
        font = ImageFont.truetype(str(file), size * scale)
        asc, _ = font.getmetrics()
        for ch in CHARS:
            x0, y0, x1, y1 = font.getbbox(ch, anchor="ls")
            w, h = max(1, x1 - x0), max(1, y1 - y0)
            im = Image.new("L", (w, h), 0)
            ImageDraw.Draw(im).text((-x0, -y0), ch, font=font, fill=255, anchor="ls")
            # offset from the pen position and the baseline, then how far to move on
            items.append((f"g {fname}{ord(ch)}", im, f" {x0} {y0} {font.getlength(ch):.3f}"))
    items.sort(key=lambda t: -t[1].height)
    W = 128 if scale == 1 else 256 if scale == 2 else 512
    x = y = 1; row = 0; spots = []
    for key, im, extra in items:
        if x + im.width + 1 > W: x, y, row = 1, y + row + 1, 0
        spots.append((x, y)); lines.append(f"{key} {x} {y} {im.width} {im.height}{extra}")
        x += im.width + 1; row = max(row, im.height)
    alpha = Image.new("L", (W, y + row + 1), 0)
    for (key, im, _), at in zip(items, spots): alpha.paste(im, at)
    white = Image.new("L", alpha.size, 255)
    Image.merge("RGBA", (white, white, white, alpha)).save(OUT / f"page{scale}.png", optimize=True)
    (OUT / f"page{scale}.txt").write_text("\n".join(lines) + "\n", encoding="ascii", newline="\n")
    return alpha


for s in (1, 2, 3, 4): print(s, page(s).size)
