"""Draws the project's own condensed industrial typeface and HUD icons, and writes them as TrueType fonts.

    python tools/modelkit/ui/typeface.py            # writes src/main/resources/assets/lasttrain/font/*.ttf and out/type_*.png

Every glyph is a set of strokes and filled shapes on a 1000-unit em. They are rasterised at two pixels per unit, merged, traced and
simplified, so overlapping strokes become clean outlines. No existing font is used as a source.
"""
import math
import os
import struct
import sys

import cv2
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
FONT_DIR = os.path.abspath(f"{HERE}/../../../src/main/resources/assets/lasttrain/font")
CAP, XH, ASC, DESC = 700, 516, 740, -190
RES = 2  # raster pixels per unit
OX, OY = 300, 400  # raster margin in units
SQUASH = 0.90  # horizontal strokes are this much thinner than vertical ones


class Pen:
    """Collects one glyph. y is up, 0 is the baseline."""

    def __init__(self, w):
        self.w = w
        self.add, self.cut = [], []
        self.clip = None

    # -- geometry helpers
    @staticmethod
    def rounded(pts, r, closed=False, steps=14):
        """A polyline whose corners are replaced by arcs of radius r (one number or one per point)."""
        n = len(pts)
        rs = r if isinstance(r, (list, tuple)) else [r] * n
        out = []
        for i, p in enumerate(pts):
            if not closed and i in (0, n - 1) or rs[i] <= 0:
                out.append(p)
                continue
            a, b = np.array(pts[i - 1], float), np.array(pts[(i + 1) % n], float)
            c = np.array(p, float)
            u, v = a - c, b - c
            lu, lv = np.linalg.norm(u), np.linalg.norm(v)
            u, v = u / lu, v / lv
            ang = math.acos(np.clip(u @ v, -1, 1))
            if ang > math.pi - 0.02:
                out.append(p)
                continue
            rad = min(rs[i], 0.499 * min(lu, lv) * math.tan(ang / 2) if closed or 0 < i < n - 1 else 1e9)
            if not closed:
                room = min(lu * (0.999 if i == 1 else 0.499), lv * (0.999 if i == n - 2 else 0.499))
                rad = min(rs[i], room * math.tan(ang / 2))
            d = rad / math.tan(ang / 2)
            p0, p1 = c + u * d, c + v * d
            centre = c + (u + v) / np.linalg.norm(u + v) * (rad / math.sin(ang / 2))
            a0 = math.atan2(*(p0 - centre)[::-1])
            a1 = math.atan2(*(p1 - centre)[::-1])
            da = (a1 - a0 + math.pi) % (2 * math.pi) - math.pi
            out += [tuple(centre + rad * np.array([math.cos(a0 + da * k / steps), math.sin(a0 + da * k / steps)])) for k in range(steps + 1)]
        return out

    @staticmethod
    def arc(cx, cy, rx, ry, a0, a1, steps=40):
        return [(cx + rx * math.cos(math.radians(a0 + (a1 - a0) * k / steps)), cy + ry * math.sin(math.radians(a0 + (a1 - a0) * k / steps)))
                for k in range(steps + 1)]

    # -- drawing
    def stroke(self, pts, w=None, closed=False, cut=False, squash=SQUASH):
        """Square ends, mitred corners. Horizontal parts come out thinner by squash."""
        h = (w or self.w) / 2
        q = [np.array((x, y / squash), float) for x, y in pts]
        if closed and np.allclose(q[0], q[-1]):
            q.pop()
        polys = []
        n = len(q)
        segs = [(q[i], q[(i + 1) % n]) for i in range(n if closed else n - 1)]
        segs = [(a, b) for a, b in segs if np.linalg.norm(b - a) > 1e-6]

        def normal(a, b):
            d = (b - a) / np.linalg.norm(b - a)
            return np.array((-d[1], d[0])), d

        for a, b in segs:
            m, _ = normal(a, b)
            polys.append([a + m * h, b + m * h, b - m * h, a - m * h])
        joins = list(zip(segs, segs[1:])) + ([(segs[-1], segs[0])] if closed else [])
        for (a, b), (_, c) in joins:
            m0, d0 = normal(a, b)
            m1, d1 = normal(b, c)
            cross = d0[0] * d1[1] - d0[1] * d1[0]
            side = -1 if cross > 0 else 1
            p0, p1 = b + m0 * h * side, b + m1 * h * side
            cosine = float(m0 @ m1)
            tip = b + (m0 + m1) * side * h / (1 + cosine) if cosine > -0.6 else (p0 + p1) / 2
            polys.append([b, p0, tip, p1])
        target = self.cut if cut else self.add
        target += [[(x, y * squash) for x, y in p] for p in polys]
        return self

    def fill(self, pts, cut=False):
        (self.cut if cut else self.add).append([tuple(p) for p in pts])
        return self

    def rect(self, x0, y0, x1, y1, cut=False):
        return self.fill([(x0, y0), (x1, y0), (x1, y1), (x0, y1)], cut)

    def disc(self, cx, cy, r, cut=False):
        return self.fill(self.arc(cx, cy, r, r, 0, 360, 60), cut)

    # -- outline
    def contours(self, width, extra_cuts=()):
        size = (int((1000 + 2 * OY) * RES), int((width + 2 * OX) * RES))
        sh = 6

        def layer(polys):
            img = np.zeros(size, np.uint8)
            for p in polys:
                q = np.array([((x + OX) * RES, (1000 + OY - 200 - y) * RES) for x, y in p])
                cv2.fillPoly(img, [np.round(q * (1 << sh)).astype(np.int32)], 255, cv2.LINE_8, sh)
            return img

        img = layer(self.add)
        for c in (self.cut, extra_cuts):
            if c:
                img[layer(c) > 0] = 0
        if self.clip:
            lo, hi = self.clip
            img[: int((800 + OY - hi) * RES)] = 0
            img[int((800 + OY - lo) * RES):] = 0
        found, tree = cv2.findContours(img, cv2.RETR_CCOMP, cv2.CHAIN_APPROX_NONE)
        out = []
        for i, c in enumerate(found):
            if cv2.contourArea(c) < 60 * RES * RES:
                continue
            c = cv2.approxPolyDP(c, 0.9, True)[:, 0, :].astype(float)
            if len(c) < 3:
                continue
            hole = tree[0][i][3] >= 0
            # findContours walks the border pixels' centres; move the outline half a pixel outwards.
            area = 0.5 * np.sum(c[:, 0] * np.roll(c[:, 1], -1) - np.roll(c[:, 0], -1) * c[:, 1])
            pts = [(x / RES - OX, 800 + OY - y / RES) for x, y in c]
            clockwise = area > 0  # in image space (y down) positive is clockwise on screen
            if clockwise == hole:
                pts.reverse()
            out.append([(round(x), round(y)) for x, y in pts])
        return out


# ---------------------------------------------------------------- letters

GLYPHS = {}


def glyph(chars, width):
    def deco(fn):
        for ch in chars:
            GLYPHS[ch] = (width, fn)
        return fn
    return deco


def box(p, W, H, bottom=0):
    """Centre lines of a box of outer width W between bottom and H."""
    v, h = p.w / 2, p.w * SQUASH / 2
    return v, W - v, bottom + h, H - h


R = 150  # corner radius of round letters' centre line


@glyph("A", 452)
def _(p, W):
    w = p.w
    p.clip = (0, CAP)
    for s in (-1, 1):
        p.stroke([(W / 2 + s * (W / 2 - w * 0.53), 0), (W / 2 + s * w * 0.20, CAP)])
        p.stroke([(W / 2 + s * (W / 2 - w * 0.53) * 1.03, -20), (W / 2 + s * w * 0.20 * 0.9, CAP + 20)])
    p.stroke([(W * 0.22, 185), (W * 0.78, 185)])


@glyph("B", 432)
def _(p, W):
    x0, x1, yb, yt = box(p, W, CAP)
    m = 366
    p.stroke([(x0, 0), (x0, CAP)])
    p.stroke(p.rounded([(x0, yt), (x1 - 16, yt), (x1 - 16, m), (x0, m)], 118))
    p.stroke(p.rounded([(x0, m), (x1, m), (x1, yb), (x0, yb)], 130))


@glyph("C", 420)
def _(p, W):
    x0, x1, yb, yt = box(p, W, CAP)
    p.stroke(p.rounded([(x1, 478), (x1, yt), (x0, yt), (x0, yb), (x1, yb), (x1, 222)], R))


@glyph("D", 440)
def _(p, W):
    x0, x1, yb, yt = box(p, W, CAP)
    p.stroke([(x0, 0), (x0, CAP)])
    p.stroke(p.rounded([(x0, yt), (x1, yt), (x1, yb), (x0, yb)], R + 10))


@glyph("EÉ", 388)
def _(p, W):
    x0, x1, yb, yt = box(p, W, CAP)
    p.stroke([(x0, 0), (x0, CAP)])
    for y, r in ((yb, W), (364, W - 34), (yt, W)):
        p.stroke([(x0, y), (r, y)])


@glyph("F", 378)
def _(p, W):
    x0, x1, yb, yt = box(p, W, CAP)
    p.stroke([(x0, 0), (x0, CAP)])
    for y, r in ((350, W - 34), (yt, W)):
        p.stroke([(x0, y), (r, y)])


@glyph("G", 432)
def _(p, W):
    x0, x1, yb, yt = box(p, W, CAP)
    p.stroke(p.rounded([(x1, 490), (x1, yt), (x0, yt), (x0, yb), (x1, yb), (x1, 350), (W * 0.52, 350)], [0, R, R, R, R, 0, 0]))


@glyph("H", 444)
def _(p, W):
    x0, x1, yb, yt = box(p, W, CAP)
    for x in (x0, x1):
        p.stroke([(x, 0), (x, CAP)])
    p.stroke([(x0, 358), (x1, 358)])


@glyph("I", 0)
def _(p, W):
    p.stroke([(p.w / 2, 0), (p.w / 2, CAP)])


@glyph("J", 372)
def _(p, W):
    x0, x1, yb, yt = box(p, W, CAP)
    p.stroke(p.rounded([(x1, CAP), (x1, yb), (x0, yb), (x0, 210)], 140))


@glyph("K", 446)
def _(p, W):
    w = p.w
    p.clip = (0, CAP)
    p.stroke([(w / 2, 0), (w / 2, CAP)])
    p.stroke([(w * 0.7, 230), (W - w * 0.42, CAP + 40)])
    p.stroke([(W * 0.40, 405), (W - w * 0.45, -40)])


@glyph("L", 372)
def _(p, W):
    x0, x1, yb, yt = box(p, W, CAP)
    p.stroke([(x0, CAP), (x0, yb), (W, yb)])


@glyph("M", 560)
def _(p, W):
    x0, x1, yb, yt = box(p, W, CAP)
    p.clip = (0, CAP)
    for x, s in ((x0, 1), (x1, -1)):
        p.stroke([(x, 0), (x, CAP)])
        p.stroke([(x - s * p.w * 0.12, CAP + 30), (W / 2 + s * 4, 180)])
    p.rect(W / 2 - p.w * 0.45, 150, W / 2 + p.w * 0.45, 230)


@glyph("N", 456)
def _(p, W):
    x0, x1, yb, yt = box(p, W, CAP)
    p.clip = (0, CAP)
    for x in (x0, x1):
        p.stroke([(x, 0), (x, CAP)])
    p.stroke([(x0 - p.w * 0.12, CAP + 20), (x1 + p.w * 0.12, -20)])


@glyph("O", 444)
def _(p, W):
    x0, x1, yb, yt = box(p, W, CAP)
    p.stroke(p.rounded([(x0, yb), (x1, yb), (x1, yt), (x0, yt)], R + 8, True), closed=True)


@glyph("P", 424)
def _(p, W):
    x0, x1, yb, yt = box(p, W, CAP)
    p.stroke([(x0, 0), (x0, CAP)])
    p.stroke(p.rounded([(x0, yt), (x1, yt), (x1, 300), (x0, 300)], 140))


@glyph("Q", 444)
def _(p, W):
    GLYPHS["O"][1](p, W)
    p.stroke([(W * 0.56, 165), (W + 6, -52)])


@glyph("R", 438)
def _(p, W):
    x0, x1, yb, yt = box(p, W, CAP)
    p.clip = (0, CAP)
    p.stroke([(x0, 0), (x0, CAP)])
    p.stroke(p.rounded([(x0, yt), (x1 - 6, yt), (x1 - 6, 318), (x0, 318)], 136))
    p.stroke([(W * 0.50, 330), (W - p.w * 0.46, -30)])


@glyph("S", 416)
def _(p, W):
    x0, x1, yb, yt = box(p, W, CAP)
    p.stroke(p.rounded([(x1, 508), (x1, yt), (x0, yt), (x0, 360), (x1, 360), (x1, yb), (x0, yb), (x0, 192)], 138))


@glyph("T", 412)
def _(p, W):
    x0, x1, yb, yt = box(p, W, CAP)
    p.stroke([(0, yt), (W, yt)])
    p.stroke([(W / 2, 0), (W / 2, CAP)])


@glyph("U", 440)
def _(p, W):
    x0, x1, yb, yt = box(p, W, CAP)
    p.stroke(p.rounded([(x0, CAP), (x0, yb), (x1, yb), (x1, CAP)], R + 6))


@glyph("V", 446)
def _(p, W):
    p.clip = (0, CAP)
    for s in (-1, 1):
        p.stroke([(W / 2 + s * (W / 2 - p.w * 0.51), CAP + 10), (W / 2 + s * p.w * 0.17, -10)])


@glyph("W", 660)
def _(p, W):
    p.clip = (0, CAP)
    for s in (-1, 1):
        p.stroke([(W / 2 + s * (W / 2 - p.w * 0.51), CAP + 10), (W / 2 + s * (W * 0.245 + p.w * 0.10), -10)])
        p.stroke([(W / 2 + s * p.w * 0.13, CAP - 90), (W / 2 + s * (W * 0.245 - p.w * 0.10), -10)])
    p.rect(W / 2 - p.w * 0.5, CAP - 160, W / 2 + p.w * 0.5, CAP - 96)


@glyph("X", 446)
def _(p, W):
    p.clip = (0, CAP)
    k = p.w * 0.55
    p.stroke([(k - 14, -20), (W - k + 14 - 12, CAP + 20)])
    p.stroke([(k - 14 + 12, CAP + 20), (W - k + 14, -20)])


@glyph("Y", 440)
def _(p, W):
    p.clip = (0, CAP)
    for s in (-1, 1):
        p.stroke([(W / 2 + s * (W / 2 - p.w * 0.51), CAP + 10), (W / 2 + s * 4, 262)])
    p.stroke([(W / 2, 0), (W / 2, 300)])


@glyph("Z", 400)
def _(p, W):
    x0, x1, yb, yt = box(p, W, CAP)
    p.clip = (0, CAP)
    p.stroke([(0, yt), (W, yt)])
    p.stroke([(0, yb), (W, yb)])
    p.stroke([(p.w * 0.55, yb - 10), (W - p.w * 0.55, yt + 10)])


# ---------------------------------------------------------------- figures, all one width

FIG = 420


@glyph("0", FIG)
def _(p, W):
    x0, x1, yb, yt = box(p, W, CAP)
    p.stroke(p.rounded([(x0, yb), (x1, yb), (x1, yt), (x0, yt)], R + 8, True), closed=True)


@glyph("1", FIG)
def _(p, W):
    c = W * 0.56
    p.clip = (0, CAP)
    p.stroke([(c, 0), (c, CAP)])
    p.stroke([(c + p.w * 0.2, CAP - 10), (c - 190, 520)])


@glyph("2", FIG)
def _(p, W):
    x0, x1, yb, yt = box(p, W, CAP)
    p.stroke(p.rounded([(x0, 500), (x0, yt), (x1, yt), (x1, 372), (x0 + 12, yb)], [0, 142, 142, 120, 0]))
    p.stroke([(0, yb), (W, yb)])
    p.clip = (0, CAP)


@glyph("3", FIG)
def _(p, W):
    x0, x1, yb, yt = box(p, W, CAP)
    p.stroke(p.rounded([(x0, 520), (x0, yt), (x1 - 8, yt), (x1 - 8, 366), (W * 0.36, 366)], [0, 138, 126, 120, 0]))
    p.stroke(p.rounded([(W * 0.36, 366), (x1, 366), (x1, yb), (x0, yb), (x0, 184)], [0, 126, 138, 138, 0]))


@glyph("4", FIG)
def _(p, W):
    p.clip = (0, CAP)
    c = W * 0.70
    p.stroke([(c, 0), (c, 420)])
    p.stroke([(0, 170), (W, 170)])
    p.stroke([(c - 34, CAP + 20), (p.w * 0.42, 140)])
    p.rect(0, 170 - p.w * SQUASH / 2, 40, 170 + p.w * 0.4)


@glyph("5", FIG)
def _(p, W):
    x0, x1, yb, yt = box(p, W, CAP)
    p.stroke([(W - 18, yt), (x0 + 6, yt), (x0 + 6, 400)])
    p.stroke(p.rounded([(x0 + 6, 418), (x1, 418), (x1, yb), (x0, yb), (x0, 180)], [0, 138, 138, 138, 0]))


@glyph("6", FIG)
def _(p, W):
    x0, x1, yb, yt = box(p, W, CAP)
    p.stroke(p.rounded([(x0, yb), (x1, yb), (x1, 410), (x0, 410)], 132, True), closed=True)
    p.stroke(p.rounded([(x1 - 6, 536), (x1 - 6, yt), (x0, yt), (x0, 200)], [0, 138, 146, 0]))


@glyph("7", FIG)
def _(p, W):
    x0, x1, yb, yt = box(p, W, CAP)
    p.clip = (0, CAP)
    p.stroke([(0, yt), (W, yt)])
    p.stroke([(W - p.w * 0.55, yt + 8), (W * 0.36, -20)])


@glyph("8", FIG)
def _(p, W):
    x0, x1, yb, yt = box(p, W, CAP)
    p.stroke(p.rounded([(x0 + 10, 366), (x1 - 10, 366), (x1 - 10, yt), (x0 + 10, yt)], 126, True), closed=True)
    p.stroke(p.rounded([(x0, yb), (x1, yb), (x1, 366), (x0, 366)], 134, True), closed=True)


@glyph("9", FIG)
def _(p, W):
    x0, x1, yb, yt = box(p, W, CAP)
    p.stroke(p.rounded([(x0, 290), (x1, 290), (x1, yt), (x0, yt)], 132, True), closed=True)
    p.stroke(p.rounded([(x0 + 6, 164), (x0 + 6, yb), (x1, yb), (x1, 500)], [0, 138, 146, 0]))


# ---------------------------------------------------------------- lower case

r_ = 118


def bowl(p, W, H=XH, bottom=0, r=r_):
    x0, x1, yb, yt = box(p, W, H, bottom)
    p.stroke(p.rounded([(x0, yb), (x1, yb), (x1, yt), (x0, yt)], r, True), closed=True)


@glyph("a", 372)
def _(p, W):
    x0, x1, yb, yt = box(p, W, XH)
    p.stroke(p.rounded([(x0 + 14, 384), (x0 + 14, yt), (x1, yt), (x1, 0)], [0, 106, 118, 0]))
    p.stroke(p.rounded([(x1, 304), (x0, 304), (x0, yb), (x1, yb)], [0, 96, 100, 0]))


@glyph("b", 392)
def _(p, W):
    bowl(p, W)
    p.stroke([(p.w / 2, 0), (p.w / 2, ASC)])


@glyph("c", 352)
def _(p, W):
    x0, x1, yb, yt = box(p, W, XH)
    p.stroke(p.rounded([(x1, 350), (x1, yt), (x0, yt), (x0, yb), (x1, yb), (x1, 166)], r_))


@glyph("d", 392)
def _(p, W):
    bowl(p, W)
    p.stroke([(W - p.w / 2, 0), (W - p.w / 2, ASC)])


@glyph("eé", 384)
def _(p, W):
    x0, x1, yb, yt = box(p, W, XH)
    p.stroke(p.rounded([(x0, 252), (x1, 252), (x1, yt), (x0, yt), (x0, yb), (x1 - 4, yb), (x1 - 4, 140)], [0, 0, r_, r_, r_, 104, 0]))


@glyph("f", 268)
def _(p, W):
    c = 60 + p.w / 2
    yt = ASC - p.w * SQUASH / 2
    p.stroke(p.rounded([(W, yt), (c, yt), (c, 0)], 118))
    p.stroke([(0, XH - p.w * SQUASH / 2), (W - 14, XH - p.w * SQUASH / 2)])


@glyph("g", 392)
def _(p, W):
    bowl(p, W)
    x0, x1, yb, yt = box(p, W, XH, DESC)
    p.stroke(p.rounded([(x1, XH), (x1, yb), (x0 + 12, yb), (x0 + 12, -58)], [0, 124, 90, 0]))


@glyph("h", 386)
def _(p, W):
    x0, x1, yb, yt = box(p, W, XH)
    p.stroke([(x0, 0), (x0, ASC)])
    p.stroke(p.rounded([(x0, yt), (x1, yt), (x1, 0)], [0, 124, 0]))


@glyph("i", 0)
def _(p, W):
    p.stroke([(p.w / 2, 0), (p.w / 2, XH)])
    p.rect(0, 624, p.w, 624 + p.w)


@glyph("j", 150)
def _(p, W):
    x = W - p.w / 2
    p.stroke(p.rounded([(x, XH), (x, DESC + p.w * SQUASH / 2), (-20, DESC + p.w * SQUASH / 2)], 110))
    p.rect(W - p.w, 624, W, 624 + p.w)


@glyph("k", 386)
def _(p, W):
    p.clip = (0, ASC)
    p.stroke([(p.w / 2, 0), (p.w / 2, ASC)])
    poly = Pen(p.w)
    poly.stroke([(p.w * 0.6, 160), (W - p.w * 0.35, XH + 50)])
    poly.stroke([(W * 0.40, 310), (W - p.w * 0.40, -40)])
    p.add += clip_top(poly.add, XH)


def clip_top(polys, top):
    """Cuts convex polygons at a height."""
    out = []
    for poly in polys:
        q = []
        for i, b in enumerate(poly):
            a = poly[i - 1]
            if (a[1] > top) != (b[1] > top):
                t = (top - a[1]) / (b[1] - a[1])
                q.append((a[0] + (b[0] - a[0]) * t, top))
            if b[1] <= top:
                q.append(b)
        if len(q) > 2:
            out.append(q)
    return out


@glyph("l", 196)
def _(p, W):
    p.stroke(p.rounded([(p.w / 2, ASC), (p.w / 2, p.w * SQUASH / 2), (W, p.w * SQUASH / 2)], 92))


@glyph("m", 590)
def _(p, W):
    x0, x1, yb, yt = box(p, W, XH)
    m = W / 2
    p.stroke([(x0, 0), (x0, XH)])
    p.stroke(p.rounded([(x0, yt), (m, yt), (m, 0)], [0, 112, 0]))
    p.stroke(p.rounded([(m, yt), (x1, yt), (x1, 0)], [0, 112, 0]))
    p.stroke(p.rounded([(m, 300), (m, yt), (m + 140, yt)], [0, 60, 0]))


@glyph("n", 386)
def _(p, W):
    x0, x1, yb, yt = box(p, W, XH)
    p.stroke([(x0, 0), (x0, XH)])
    p.stroke(p.rounded([(x0, yt), (x1, yt), (x1, 0)], [0, 124, 0]))


@glyph("o", 392)
def _(p, W):
    bowl(p, W, r=r_ + 6)


@glyph("p", 392)
def _(p, W):
    bowl(p, W)
    p.stroke([(p.w / 2, DESC), (p.w / 2, XH)])


@glyph("q", 392)
def _(p, W):
    bowl(p, W)
    p.stroke([(W - p.w / 2, DESC), (W - p.w / 2, XH)])


@glyph("r", 274)
def _(p, W):
    x0, x1, yb, yt = box(p, W, XH)
    p.stroke([(x0, 0), (x0, XH)])
    p.stroke(p.rounded([(x0, 320), (x0, yt), (W, yt)], [0, 110, 0]))


@glyph("s", 348)
def _(p, W):
    x0, x1, yb, yt = box(p, W, XH)
    p.stroke(p.rounded([(x1, 378), (x1, yt), (x0, yt), (x0, 266), (x1, 266), (x1, yb), (x0, yb), (x0, 140)], 98))


@glyph("t", 268)
def _(p, W):
    c = 58 + p.w / 2
    p.stroke(p.rounded([(c, 670), (c, p.w * SQUASH / 2), (W, p.w * SQUASH / 2)], 112))
    p.stroke([(0, XH - p.w * SQUASH / 2), (W - 8, XH - p.w * SQUASH / 2)])


@glyph("u", 386)
def _(p, W):
    x0, x1, yb, yt = box(p, W, XH)
    p.stroke([(x1, 0), (x1, XH)])
    p.stroke(p.rounded([(x0, XH), (x0, yb), (x1, yb)], [0, 124, 0]))


@glyph("v", 380)
def _(p, W):
    p.clip = (0, XH)
    for s in (-1, 1):
        p.stroke([(W / 2 + s * (W / 2 - p.w * 0.53), XH + 10), (W / 2 + s * p.w * 0.17, -10)])


@glyph("w", 570)
def _(p, W):
    p.clip = (0, XH)
    for s in (-1, 1):
        p.stroke([(W / 2 + s * (W / 2 - p.w * 0.53), XH + 10), (W / 2 + s * (W * 0.245 + p.w * 0.10), -10)])
        p.stroke([(W / 2 + s * p.w * 0.12, XH + 10), (W / 2 + s * (W * 0.245 - p.w * 0.10), -10)])


@glyph("x", 380)
def _(p, W):
    p.clip = (0, XH)
    k = p.w * 0.55
    p.stroke([(k - 16, -20), (W - k + 10, XH + 20)])
    p.stroke([(k - 10, XH + 20), (W - k + 16, -20)])


@glyph("y", 380)
def _(p, W):
    p.clip = (DESC, XH)
    top = W / 2 - p.w * 0.53
    p.stroke([(W / 2 - top, XH + 10), (W / 2 - p.w * 0.04, 10)])
    p.stroke([(W / 2 + top, XH + 10), (W / 2 - 78, DESC - 10)])


@glyph("z", 342)
def _(p, W):
    x0, x1, yb, yt = box(p, W, XH)
    p.clip = (0, XH)
    p.stroke([(0, yt), (W, yt)])
    p.stroke([(0, yb), (W, yb)])
    p.stroke([(p.w * 0.58, yb - 10), (W - p.w * 0.58, yt + 10)])


# ---------------------------------------------------------------- punctuation


def dot(p, x, y):
    p.rect(x, y, x + p.w * 1.08, y + p.w * 1.08)


@glyph(".", 0)
def _(p, W):
    dot(p, 0, 0)


@glyph(",", 0)
def _(p, W):
    dot(p, 0, 0)
    p.fill([(p.w * 0.35, 4), (p.w * 1.08, 4), (p.w * 0.62, -112), (p.w * 0.05, -112)])


@glyph(":", 0)
def _(p, W):
    dot(p, 0, 40)
    dot(p, 0, 360)


@glyph(";", 0)
def _(p, W):
    GLYPHS[","][1](p, W)
    dot(p, 0, 360)


@glyph("!", 0)
def _(p, W):
    dot(p, 0, 0)
    p.fill([(p.w * 0.16, 200), (p.w * 0.92, 200), (p.w * 1.08, CAP), (0, CAP)])


@glyph("?", 388)
def _(p, W):
    x0, x1, yb, yt = box(p, W, CAP)
    p.stroke(p.rounded([(x0, 508), (x0, yt), (x1, yt), (x1, 368), (W * 0.47, 330), (W * 0.47, 200)], [0, 136, 136, 110, 60, 0]))
    dot(p, W * 0.47 - p.w * 0.54, 0)


@glyph("'’‘", 0)
def _(p, W):
    p.fill([(0, CAP), (p.w, CAP), (p.w * 0.78, 478), (p.w * 0.22, 478)])


@glyph('"“”', 250)
def _(p, W):
    for x in (0, W - p.w):
        p.fill([(x, CAP), (x + p.w, CAP), (x + p.w * 0.78, 478), (x + p.w * 0.22, 478)])


@glyph("-", 246)
def _(p, W):
    p.stroke([(0, 290), (W, 290)])


@glyph("–", 420)
def _(p, W):
    p.stroke([(0, 290), (W, 290)])


@glyph("—", 700)
def _(p, W):
    p.stroke([(0, 290), (W, 290)])


@glyph("_", 420)
def _(p, W):
    p.stroke([(0, -80), (W, -80)])


@glyph("/", 330)
def _(p, W):
    p.clip = (-60, CAP + 40)
    p.stroke([(p.w * 0.45, -80), (W - p.w * 0.45, CAP + 60)])


@glyph("\\", 330)
def _(p, W):
    p.clip = (-60, CAP + 40)
    p.stroke([(p.w * 0.45, CAP + 60), (W - p.w * 0.45, -80)])


@glyph("|", 0)
def _(p, W):
    p.stroke([(p.w * 0.36, -140), (p.w * 0.36, 780)], p.w * 0.72)


@glyph("(", 214)
def _(p, W):
    p.stroke(p.rounded([(W, 780), (p.w / 2, 640), (p.w / 2, 0), (W, -140)], 260))


@glyph(")", 214)
def _(p, W):
    p.stroke(p.rounded([(0, 780), (W - p.w / 2, 640), (W - p.w / 2, 0), (0, -140)], 260))


@glyph("[", 214)
def _(p, W):
    p.stroke([(W, 740), (p.w / 2, 740), (p.w / 2, -100), (W, -100)])


@glyph("]", 214)
def _(p, W):
    p.stroke([(0, 740), (W - p.w / 2, 740), (W - p.w / 2, -100), (0, -100)])


@glyph("<", 360)
def _(p, W):
    p.stroke([(W, 540), (p.w * 0.5, 305), (W, 70)])


@glyph(">", 360)
def _(p, W):
    p.stroke([(0, 540), (W - p.w * 0.5, 305), (0, 70)])


@glyph("+", 400)
def _(p, W):
    p.stroke([(0, 305), (W, 305)])
    p.stroke([(W / 2, 105), (W / 2, 505)])


@glyph("=", 400)
def _(p, W):
    p.stroke([(0, 205), (W, 205)])
    p.stroke([(0, 405), (W, 405)])


@glyph("*", 320)
def _(p, W):
    for a in (90, 210, 330):
        c, s = math.cos(math.radians(a)), math.sin(math.radians(a))
        p.stroke([(W / 2, 560), (W / 2 + c * 150, 560 + s * 150)], p.w * 0.8)


@glyph("#", 500)
def _(p, W):
    for x in (0.30, 0.66):
        p.stroke([(W * x - 28, 0), (W * x + 28, CAP)], p.w * 0.85)
    for y in (225, 475):
        p.stroke([(0, y), (W, y)], p.w * 0.85)


@glyph("%", 640)
def _(p, W):
    t = p.w * 0.84
    for cx, lo in ((0, 372), (W - 262, 0)):
        x0, x1, y0, y1 = cx + t / 2, cx + 262 - t / 2, lo + t * .45, lo + 328 - t * .45
        p.stroke(p.rounded([(x0, y0), (x1, y0), (x1, y1), (x0, y1)], 88, True), t, closed=True)
    p.stroke([(W * 0.25, 0), (W * 0.75, CAP)], t)


@glyph("&", 500)
def _(p, W):
    p.clip = (0, CAP)
    x0, x1, yb, yt = box(p, W - 90, CAP)
    p.stroke(p.rounded([(W - p.w * 0.4, -30), (x0 + 50, 500), (x0 + 50, yt), (x1 - 50, yt), (x1 - 50, 470), (x0, 330), (x0, yb), (x1, yb), (W - p.w * 0.45, 330)],
                       [0, 60, 110, 110, 90, 90, 130, 130, 0]))


@glyph("@", 700)
def _(p, W):
    t = p.w * 0.8
    x0, x1, yb, yt = t / 2, W - t / 2, -100, 690
    p.stroke(p.rounded([(x1 - 60, yb), (x0, yb), (x0, yt), (x1, yt), (x1, 130), (x1 - 170, 130), (x1 - 170, 470)], [0, 190, 190, 190, 80, 60, 0]), t)
    p.stroke(p.rounded([(x0 + 150, 145), (x1 - 170, 145), (x1 - 170, 455), (x0 + 150, 455)], 110, True), t, closed=True)


@glyph("·•", 0)
def _(p, W):
    p.disc(p.w * 0.72, 300, p.w * 0.72)


@glyph("°", 240)
def _(p, W):
    t = p.w * 0.7
    p.stroke(p.arc(W / 2, 580, 120 - t / 2, 120 - t / 2, 0, 360), t, closed=True, squash=1)


@glyph("…", 0)
def _(p, W):
    for i in range(3):
        dot(p, i * (p.w * 1.08 + 90), 0)


@glyph("×", 340)
def _(p, W):
    p.stroke([(20, 145), (W - 20, 455)], p.w * 0.9)
    p.stroke([(20, 455), (W - 20, 145)], p.w * 0.9)


@glyph("→", 520)
def _(p, W):
    p.stroke([(0, 305), (W - 30, 305)])
    p.stroke([(W - 190, 505), (W - p.w * .35, 305), (W - 190, 105)])


@glyph("←", 520)
def _(p, W):
    p.stroke([(30, 305), (W, 305)])
    p.stroke([(190, 505), (p.w * .35, 305), (190, 105)])


# Icons: a separate font, drawn in a 1000 by 1000 cell from y = -100 to 900.
ICONS = {}


def icon(name, code):
    def deco(fn):
        ICONS[name] = (code, fn)
        return fn
    return deco


S = 84  # icon line weight


@icon("warning", 0xE000)
def _(p):
    p.stroke(p.rounded([(500, 800), (930, 30), (70, 30)], 60, True), S, closed=True, squash=1)
    p.fill([(452, 560), (548, 560), (532, 270), (468, 270)])
    p.rect(456, 130, 544, 214)


@icon("fuel", 0xE001)
def _(p):
    p.fill(p.rounded([(500, 880), (800, 330), (800, 20), (200, 20), (200, 330)], [6, 120, 300, 300, 120], True))
    p.stroke(p.arc(500, 300, 190, 190, 190, 265), 62, cut=True, squash=1)


@icon("temperature", 0xE002)
def _(p):
    p.disc(500, 110, 190)
    p.stroke(p.rounded([(400, 110), (400, 860), (600, 860), (600, 110)], 100), S, squash=1)
    p.disc(500, 110, 150)
    p.rect(456, 110, 544, 560)
    for y in (480, 620, 760):
        p.rect(690, y - 30, 830, y + 30)


@icon("battery", 0xE003)
def _(p):
    p.stroke([(110, 130), (890, 130), (890, 650), (110, 650)], S, closed=True, squash=1)
    p.rect(210, 690, 350, 770)
    p.rect(650, 690, 790, 770)
    p.rect(210, 360, 370, 420)
    p.rect(630, 360, 790, 420)
    p.rect(680, 310, 740, 470)


@icon("brake", 0xE004)
def _(p):
    p.stroke(p.arc(500, 400, 260, 260, 0, 360, 80), S, closed=True, squash=1)
    p.rect(456, 330, 544, 560)
    p.rect(456, 220, 544, 296)
    p.stroke(p.arc(500, 400, 430, 430, 125, 235), S, squash=1)
    p.stroke(p.arc(500, 400, 430, 430, -55, 55), S, squash=1)


@icon("power", 0xE005)
def _(p):
    p.fill([(590, 880), (210, 370), (465, 370), (395, -80), (790, 470), (530, 470)])


@icon("wrench", 0xE006)
def _(p):
    p.stroke([(180, 90), (640, 550)], 170, squash=1)
    p.disc(690, 610, 225)
    p.fill([(690, 610), (1010, 720), (800, 930)], cut=True)
    p.stroke([(690, 610), (930, 850)], 150, cut=True, squash=1)
    p.disc(180, 90, 85)
    p.disc(190, 100, 38, cut=True)


@icon("medical", 0xE007)
def _(p):
    p.rect(375, 20, 625, 780)
    p.rect(120, 275, 880, 525)


@icon("downed", 0xE008)
def _(p):
    # A figure on the ground, arm raised.
    p.disc(190, 270, 105)
    p.stroke(p.rounded([(330, 190), (640, 190), (780, 330), (900, 150)], 50), 130, squash=1)
    p.stroke([(380, 200), (450, 520)], 100, squash=1)
    p.rect(60, 20, 940, 80)


@icon("radio", 0xE009)
def _(p):
    p.fill(p.rounded([(270, -20), (730, -20), (730, 560), (270, 560)], 50, True))
    p.rect(330, 560, 430, 860)
    p.rect(350, 330, 650, 470, cut=True)
    for y in (80, 160, 240):
        p.rect(350, y, 650, y + 34, cut=True)


@icon("camera", 0xE00A)
def _(p):
    p.fill(p.rounded([(60, 120), (660, 120), (660, 680), (60, 680)], 60, True))
    p.fill([(720, 330), (940, 180), (940, 620), (720, 470)])


@icon("lock", 0xE00B)
def _(p):
    p.fill(p.rounded([(180, 0), (820, 0), (820, 470), (180, 470)], 50, True))
    p.stroke(p.rounded([(310, 440), (310, 800), (690, 800), (690, 440)], 180), 90, squash=1)
    p.disc(500, 270, 62, cut=True)
    p.rect(470, 110, 530, 260, cut=True)


@icon("key", 0xE00C)
def _(p):
    p.fill([(500, 800), (900, 400), (500, 0), (100, 400)])


@icon("check", 0xE00D)
def _(p):
    p.stroke([(110, 400), (400, 110), (900, 690)], 130, squash=1)


@icon("marker", 0xE00E)
def _(p):
    p.stroke([(500, 800), (860, 440), (500, 80), (140, 440)], 100, closed=True, squash=1)
    p.fill([(500, 580), (640, 440), (500, 300), (360, 440)])


@icon("door", 0xE00F)
def _(p):
    p.stroke([(230, 0), (230, 820), (770, 820), (770, 0)], S, squash=1)
    p.rect(330, 0, 670, 720)
    p.rect(400, 430, 600, 630, cut=True)
    p.rect(590, 290, 630, 350, cut=True)
    p.rect(100, -40, 900, 20)


@icon("engine", 0xE010)
def _(p):
    p.fill([(230, 80), (700, 80), (780, 200), (780, 520), (660, 600), (380, 600), (300, 520), (230, 520)])
    p.rect(400, 640, 640, 720)
    p.rect(480, 580, 560, 660)
    p.rect(60, 220, 150, 480)
    p.rect(130, 310, 240, 390)
    p.rect(840, 160, 930, 560)
    p.rect(770, 310, 850, 390)


@icon("speed", 0xE011)
def _(p):
    p.stroke(p.arc(500, 300, 390, 390, -25, 205, 80), S, squash=1)
    p.stroke([(500, 300), (720, 560)], 80, squash=1)
    p.disc(500, 300, 85)


@icon("loco", 0xE012)
def _(p):
    # Side view, nose to the right.
    p.fill([(20, 150), (20, 560), (560, 560), (560, 700), (860, 700), (930, 560), (980, 430), (980, 150)])
    p.fill([(630, 480), (630, 620), (820, 620), (872, 480)], cut=True)
    p.rect(120, 560, 200, 660)
    p.rect(300, 560, 440, 610)
    for x in (100, 180, 260, 340, 420):
        p.rect(x, 330, x + 34, 480, cut=True)
    for x in (170, 330, 690, 850):
        p.disc(x, 90, 78)


def car(p, windows):
    p.rect(20, 150, 980, 640)
    for a, b, lo, hi in windows:
        p.rect(a, lo, b, hi, cut=True)
    for x in (170, 330, 670, 830):
        p.disc(x, 90, 78)


@icon("car_engineering", 0xE013)
def _(p):
    car(p, [(100, 220, 400, 540), (430, 570, 190, 560), (780, 900, 400, 540)])
    p.rect(280, 640, 380, 720)
    p.rect(620, 640, 720, 720)


@icon("car_living", 0xE014)
def _(p):
    car(p, [(100, 230, 400, 540), (310, 440, 400, 540), (560, 690, 400, 540), (770, 900, 400, 540)])


@icon("car_defensive", 0xE015)
def _(p):
    car(p, [(90, 910, 440, 500)])
    p.rect(420, 640, 620, 740)
    p.stroke([(300, 800), (560, 720)], 60, squash=1)


@icon("ammo", 0xE016)
def _(p):
    for x in (180, 430, 680):
        p.rect(x, 0, x + 150, 90)
        p.rect(x + 10, 120, x + 140, 480)
        p.fill([(x + 10, 510), (x + 140, 510), (x + 140, 610), (x + 75, 800), (x + 10, 610)])


@icon("eye", 0xE017)
def _(p):
    p.stroke(p.arc(500, 60, 520, 520, 40, 140, 50), S, squash=1)
    p.stroke(p.arc(500, 740, 520, 520, 220, 320, 50), S, squash=1)
    p.disc(500, 400, 130)


@icon("skull", 0xE018)
def _(p):
    p.fill(p.rounded([(140, 260), (860, 260), (860, 860), (140, 860)], 290, True))
    p.rect(300, 30, 700, 340)
    p.disc(350, 480, 105, cut=True)
    p.disc(650, 480, 105, cut=True)
    p.fill([(500, 380), (560, 260), (440, 260)], cut=True)
    for x in (390, 485, 580):
        p.rect(x, 20, x + 30, 160, cut=True)


@icon("snowflake_coolant", 0xE019)
def _(p):
    for a in (0, 60, 120):
        c, s = math.cos(math.radians(a + 90)), math.sin(math.radians(a + 90))
        p.stroke([(500 - 420 * c, 400 - 420 * s), (500 + 420 * c, 400 + 420 * s)], 76, squash=1)
        for k in (-1, 1):
            bx, by = 500 + k * 250 * c, 400 + k * 250 * s
            for t in (-1, 1):
                q = math.radians(a + 90 + (0 if k > 0 else 180) + t * 45)
                p.stroke([(bx, by), (bx + 150 * math.cos(q), by + 150 * math.sin(q))], 64, squash=1)


@icon("up", 0xE01A)
def _(p):
    p.fill([(500, 720), (900, 160), (100, 160)])


@icon("horn", 0xE01B)
def _(p):
    p.fill([(100, 290), (300, 290), (620, 60), (620, 740), (300, 510), (100, 510)])
    p.stroke(p.arc(600, 400, 230, 230, -42, 42), 76, squash=1)
    p.stroke(p.arc(600, 400, 380, 380, -42, 42), 76, squash=1)


@icon("light", 0xE01C)
def _(p):
    p.fill(p.arc(420, 400, 300, 330, 90, 270, 50) + [(500, 70), (500, 730)])
    for y, d in ((640, 40), (480, 10), (320, -10), (160, -40)):
        p.stroke([(590, y), (900, y + d)], 72, squash=1)


def mouse(p, side):
    body = p.rounded([(230, -60), (770, -60), (770, 860), (230, 860)], 250, True)
    p.stroke(body, 70, closed=True, squash=1)
    p.rect(230, 440, 770, 500)
    p.rect(470, 470, 530, 860)
    if side:
        q = Pen.rounded([(230, 440), (770, 440), (770, 860), (230, 860)], [0, 0, 250, 250], True)
        p.fill(clip_x(q, 500, side))


def clip_x(poly, x, side):
    """Keeps the part of a polygon left (-1) or right (1) of x."""
    out = []
    for i, b in enumerate(poly):
        a = poly[i - 1]
        ina, inb = (a[0] - x) * side >= 0, (b[0] - x) * side >= 0
        if ina != inb:
            t = (x - a[0]) / (b[0] - a[0])
            out.append((x, a[1] + (b[1] - a[1]) * t))
        if inb:
            out.append(b)
    return out


@icon("mouse_left", 0xE01D)
def _(p):
    mouse(p, -1)


@icon("mouse_right", 0xE01E)
def _(p):
    mouse(p, 1)


@icon("mouse_wheel", 0xE01F)
def _(p):
    p.stroke(p.rounded([(230, -60), (770, -60), (770, 860), (230, 860)], 250, True), 70, closed=True, squash=1)
    p.rect(450, 450, 550, 700)
    p.fill([(500, 1040), (590, 930), (410, 930)])
    p.fill([(500, -240), (590, -130), (410, -130)])


@icon("record", 0xE020)
def _(p):
    p.disc(500, 400, 330)


@icon("shield", 0xE021)
def _(p):
    p.fill(p.rounded([(500, 860), (860, 720), (860, 330), (500, -60), (140, 330), (140, 720)], [0, 30, 120, 60, 120, 30], True))
    p.stroke(p.rounded([(500, 740), (740, 640), (740, 350), (500, 90), (260, 350), (260, 640)], [0, 20, 90, 40, 90, 20], True), 50, closed=True, cut=True, squash=1)


@icon("clock", 0xE022)
def _(p):
    p.stroke(p.arc(500, 400, 370, 370, 0, 360, 80), S, closed=True, squash=1)
    p.stroke([(500, 640), (500, 380), (670, 280)], 76, squash=1)


@icon("person", 0xE023)
def _(p):
    p.disc(500, 660, 180)
    p.fill(p.rounded([(150, 0), (850, 0), (850, 420), (150, 420)], [0, 0, 200, 200], True))


@icon("play", 0xE024)
def _(p):
    p.fill([(220, 0), (220, 800), (860, 400)])


@icon("pause", 0xE025)
def _(p):
    p.rect(200, 20, 410, 780)
    p.rect(590, 20, 800, 780)


# ---------------------------------------------------------------- TrueType writer


def simple_glyph(contours):
    if not contours:
        return b""
    pts = [q for c in contours for q in c]
    xs, ys = [q[0] for q in pts], [q[1] for q in pts]
    out = struct.pack(">hhhhh", len(contours), min(xs), min(ys), max(xs), max(ys))
    end, total = [], 0
    for c in contours:
        total += len(c)
        end.append(total - 1)
    out += struct.pack(f">{len(end)}H", *end) + struct.pack(">H", 0)
    out += bytes([1] * total)  # on-curve points with 16-bit deltas
    for k in (0, 1):
        prev = 0
        for q in pts:
            out += struct.pack(">h", q[k] - prev)
            prev = q[k]
    return out + b"\0" * (-len(out) % 4)


def write_ttf(path, family, style, glyphs, ascent, descent):
    """glyphs: list of (codepoint or None, advance, contours). The first must be .notdef."""
    glyf, loca, hmtx = b"", [0], b""
    xmin = ymin = 32767
    xmax = ymax = -32768
    maxpts = maxcont = 0
    for _, adv, cs in glyphs:
        data = simple_glyph(cs)
        glyf += data
        loca.append(len(glyf))
        lsb = min((q[0] for c in cs for q in c), default=0)
        hmtx += struct.pack(">Hh", adv, lsb)
        if cs:
            n = sum(map(len, cs))
            maxpts, maxcont = max(maxpts, n), max(maxcont, len(cs))
            for c in cs:
                for x, y in c:
                    xmin, xmax, ymin, ymax = min(xmin, x), max(xmax, x), min(ymin, y), max(ymax, y)
    codes = sorted((cp, i) for i, (cp, _, _) in enumerate(glyphs) if cp is not None)
    segs = []
    for cp, gid in codes:
        if segs and segs[-1][1] == cp - 1 and segs[-1][2] + (cp - segs[-1][0]) == gid:
            segs[-1][1] = cp
        else:
            segs.append([cp, cp, gid])
    segs.append([0xFFFF, 0xFFFF, 0])
    n = len(segs)
    sel = int(math.log2(n))
    sub = struct.pack(">HHHHHHH", 4, 16 + 8 * n, 0, n * 2, 2 * 2 ** sel, sel, 2 * n - 2 * 2 ** sel)
    sub += struct.pack(f">{n}H", *[s[1] for s in segs]) + struct.pack(">H", 0)
    sub += struct.pack(f">{n}H", *[s[0] for s in segs])
    sub += struct.pack(f">{n}H", *[(s[2] - s[0]) & 0xFFFF if s[0] != 0xFFFF else 1 for s in segs])
    sub += struct.pack(f">{n}H", *[0] * n)
    cmap = struct.pack(">HHHHLHHL", 0, 2, 0, 3, 20, 3, 1, 20) + sub
    names = {1: family, 2: style, 3: f"{family} {style} 1.0", 4: f"{family} {style}", 5: "Version 1.0", 6: f"{family}-{style}".replace(" ", "")}
    recs, store = b"", b""
    for k, v in names.items():
        e = v.encode("utf-16-be")
        recs += struct.pack(">HHHHHH", 3, 1, 0x409, k, len(e), len(store))
        store += e
    name = struct.pack(">HHH", 0, len(names), 6 + len(recs)) + recs + store
    adv = [g[1] for g in glyphs]
    os2 = struct.pack(">HhHHHhhhhhhhhhhh", 4, sum(adv) // len(adv), 700 if style == "Bold" else 500, 3, 0, 600, 600, 0, 75, 600, 600, 0, 350, 50, 300, 0)
    os2 += bytes(10) + struct.pack(">LLLL", 3, 0, 0, 0) + b"LAST" + struct.pack(">HHH", 0x40, codes[0][0], min(codes[-1][0], 0xFFFF))
    os2 += struct.pack(">hhhHH", ascent, descent, 0, ascent, -descent) + struct.pack(">LL", 1, 0) + struct.pack(">hhHHH", XH, CAP, 0, 32, 1)
    tables = {
        b"OS/2": os2,
        b"cmap": cmap,
        b"glyf": glyf or b"\0" * 4,
        b"head": struct.pack(">LLLLHHQQhhhhHHhhh", 0x10000, 0x10000, 0, 0x5F0F3CF5, 0x0003, 1000, 3870000000, 3870000000, xmin, ymin, xmax, ymax, 0, 8, 2, 1, 0),
        b"hhea": struct.pack(">LhhhHhhhhhhhhhhhH", 0x10000, ascent, descent, 0, max(adv), 0, 0, xmax, 1, 0, 0, 0, 0, 0, 0, 0, len(glyphs)),
        b"hmtx": hmtx,
        b"loca": struct.pack(f">{len(loca)}L", *loca),
        b"maxp": struct.pack(">LHHHHHHHHHHHHHH", 0x10000, len(glyphs), maxpts, maxcont, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 0),
        b"name": name,
        b"post": struct.pack(">LLhhLLLLL", 0x30000, 0, -100, 50, 0, 0, 0, 0, 0),
    }

    def checksum(b):
        b += b"\0" * (-len(b) % 4)
        return sum(struct.unpack(f">{len(b) // 4}L", b)) & 0xFFFFFFFF

    k = len(tables)
    es = int(math.log2(k))
    head = struct.pack(">LHHHH", 0x10000, k, 16 * 2 ** es, es, 16 * k - 16 * 2 ** es)
    off, body, dirs, head_at = 12 + 16 * k, b"", b"", 0
    for tag in sorted(tables):
        d = tables[tag]
        if tag == b"head":
            head_at = off + len(body)
        dirs += tag + struct.pack(">LLL", checksum(d), off + len(body), len(d))
        body += d + b"\0" * (-len(d) % 4)
    font = bytearray(head + dirs + body)
    struct.pack_into(">L", font, head_at + 8, (0xB1B0AFBA - checksum(bytes(font))) & 0xFFFFFFFF)
    with open(path, "wb") as f:
        f.write(font)


ACUTE = "Éé"
WIDE_ROUND = set("OCGQDSoceqdbpg0689")


def stencil_cuts(ch, w, W):
    """Bridges that turn the bold capitals into stencil letters: a gap where a real cut plate would need to hold together."""
    g = 34
    mid = [(W / 2 - g / 2, -50), (W / 2 + g / 2, -50), (W / 2 + g / 2, 800), (W / 2 - g / 2, 800)]
    if ch in "OCGQ0368S9&":
        return [mid]
    if ch in "BDPR":
        x = w + 26
        return [[(x, -50), (x + g, -50), (x + g, 800), (x, 800)]] if ch != "R" else [[(x, 250), (x + g, 250), (x + g, 800), (x, 800)]]
    if ch == "A":
        return [[(W / 2 - g / 2, 100), (W / 2 + g / 2, 100), (W / 2 + g / 2, 270), (W / 2 - g / 2, 270)]]
    if ch in "EFH":
        x = w + 22
        return [[(x, 280), (x + g, 280), (x + g, 440), (x, 440)]]
    if ch == "4":
        return [[(W * 0.70 - w / 2 - g, 60), (W * 0.70 - w / 2, 60), (W * 0.70 - w / 2, 300), (W * 0.70 - w / 2 - g, 300)]]
    if ch in "NMWVXYKZTULJ1257I":
        return []
    return []


def build(weight, bearing, stencil=False):
    out = [(None, 500, [[(50, 0), (50, 700), (450, 700), (450, 0)], [(100, 50), (400, 50), (400, 650), (100, 650)]]), (32, 220, []), (0xA0, 220, [])]
    straight = set("BDEFHIKLMNPRUbhiklmnpru[|")
    slanted = set("AVWXYTvwxyz/\\4 7LJjft")
    for ch, (width, fn) in GLYPHS.items():
        if stencil and ch.islower():
            continue
        p = Pen(weight)
        W = width + (weight - 88) * 0.42 if width else 0
        fn(p, W)
        cs = p.contours(max(W, 300), stencil_cuts(ch, weight, W) if stencil else ())
        if ch in ACUTE:
            top = CAP if ch.isupper() else XH
            q = Pen(weight)
            q.fill([(W * 0.42, top + 50), (W * 0.42 + weight * 0.8, top + 50), (W * 0.42 + weight * 1.5, top + 190), (W * 0.42 + weight * 0.6, top + 190)])
            cs += q.contours(max(W, 300))
        left = bearing if ch in straight else round(bearing * (0.32 if ch in slanted else 0.80))
        xs = [x for c in cs for x, _ in c]
        ink = max(xs) if xs else W
        right = round(bearing * (0.32 if ch in slanted else 0.80))
        if ch in "HIMNUdhmnuil]|aq":
            right = bearing
        if ch.isdigit():
            left = right = round((470 + (weight - 88) * 0.42 - W) / 2)
            adv = round(W + left + right)
        else:
            adv = round(ink + left + right)
        out.append((ord(ch), adv, [[(x + left, y) for x, y in c] for c in cs]))
        if stencil and ch.isupper() and ch.isascii():
            out.append((ord(ch.lower()), adv, [[(x + left, y) for x, y in c] for c in cs]))
    return [out[0]] + sorted(out[1:], key=lambda g: g[0])


def build_icons():
    out = [(None, 1000, [])]
    for name, (code, fn) in sorted(ICONS.items(), key=lambda i: i[1][0]):
        p = Pen(S)
        fn(p)
        out.append((code, 1000, p.contours(1000)))
    return out


def preview():
    from PIL import Image, ImageDraw, ImageFont
    os.makedirs(f"{HERE}/out", exist_ok=True)
    im = Image.new("RGB", (1500, 1130), (20, 23, 25))
    d = ImageDraw.Draw(im)
    f = lambda n, s: ImageFont.truetype(f"{FONT_DIR}/{n}.ttf", s)
    ink = (233, 228, 216)
    y = 16
    for text, name, size in (
        ("ABCDEFGHIJKLMNOPQRSTUVWXYZ", "last_text", 66), ("abcdefghijklmnopqrstuvwxyz", "last_text", 66), ("0123456789 .,:;!?'\"-–—/()[]<>+=*#%&@·°…×→←_", "last_text", 48),
        ("ABCDEFGHIJKLMNOPQRSTUVWXYZ", "last_bold", 66), ("abcdefghijklmnopqrstuvwxyz 0123456789", "last_bold", 60),
        ("ABCDEFGHIJKLMNOPQRSTUVWXYZ 0123456789", "last_stencil", 60), ("INTO THE DEAD CITY", "last_stencil", 120),
        ("Install the battery in the locomotive", "last_text", 34), ("Restore power in the maintenance building  1/2", "last_text", 26),
        ("Final evacuation convoy departs Military Extraction in sixty minutes. Repeat, sixty minutes.", "last_text", 24),
        ("ENGINE OVERHEATING   FUEL LINE RUPTURED   142 m", "last_bold", 22), ("Hold to install the spare fuse   Teammate down 23 m   Meher_01 Bot3", "last_text", 20)):
        d.text((20, y), text, font=f(name, size), fill=ink)
        y += int(size * 1.16) + 6
    codes = [c for c, _ in sorted(ICONS.values(), key=lambda i: i[0])]
    x = 20
    for c in codes:
        d.text((x, y), chr(c), font=f("last_icons", 46), fill=(242, 163, 58))
        d.text((x, y + 56), chr(c), font=f("last_icons", 24), fill=ink)
        x += 50
    im.save(f"{HERE}/out/type_preview.png")


def main():
    os.makedirs(FONT_DIR, exist_ok=True)
    asc, desc = 900, -240
    write_ttf(f"{FONT_DIR}/last_text.ttf", "Last Train", "Medium", build(90, 52), asc, desc)
    write_ttf(f"{FONT_DIR}/last_bold.ttf", "Last Train", "Bold", build(126, 44), asc, desc)
    write_ttf(f"{FONT_DIR}/last_stencil.ttf", "Last Train Stencil", "Bold", build(132, 44, stencil=True), asc, desc)
    write_ttf(f"{FONT_DIR}/last_icons.ttf", "Last Train Icons", "Regular", build_icons(), asc, desc)
    preview()
    for n in sorted(os.listdir(FONT_DIR)):
        print(n, os.path.getsize(f"{FONT_DIR}/{n}"))


if __name__ == "__main__":
    sys.exit(main())
