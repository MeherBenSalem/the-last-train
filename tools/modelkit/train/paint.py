"""Painting for the train: whole-wall canvases that every wall piece is cut from, so rust, seams and lettering run on across windows and
doors, plus materials for machinery. Colours are floats in 0..1."""
import numpy as np

from kit.materials import Mat, grain, hexc, mix, noise, rgba, shade_edges

PPB = 32  # canvas pixels per block

FONT = {  # 5x7 stencil letters, one row per five bits
    "A": "01110 10001 10001 11111 10001 10001 10001", "B": "11110 10001 11110 10001 10001 10001 11110", "C": "01111 10000 10000 10000 10000 10000 01111",
    "D": "11110 10001 10001 10001 10001 10001 11110", "E": "11111 10000 11110 10000 10000 10000 11111", "F": "11111 10000 11110 10000 10000 10000 10000",
    "G": "01111 10000 10000 10011 10001 10001 01111", "H": "10001 10001 11111 10001 10001 10001 10001", "I": "11111 00100 00100 00100 00100 00100 11111",
    "J": "00111 00001 00001 00001 00001 10001 01110", "K": "10001 10010 11100 10010 10001 10001 10001", "L": "10000 10000 10000 10000 10000 10000 11111",
    "M": "10001 11011 10101 10101 10001 10001 10001", "N": "10001 11001 10101 10011 10001 10001 10001", "O": "01110 10001 10001 10001 10001 10001 01110",
    "P": "11110 10001 10001 11110 10000 10000 10000", "Q": "01110 10001 10001 10001 10101 10010 01101", "R": "11110 10001 10001 11110 10010 10001 10001",
    "S": "01111 10000 01110 00001 00001 00001 11110", "T": "11111 00100 00100 00100 00100 00100 00100", "U": "10001 10001 10001 10001 10001 10001 01110",
    "V": "10001 10001 10001 10001 10001 01010 00100", "W": "10001 10001 10001 10101 10101 11011 10001", "X": "10001 01010 00100 00100 01010 10001 10001",
    "Y": "10001 10001 01010 00100 00100 00100 00100", "Z": "11111 00010 00100 01000 10000 10000 11111", "0": "01110 10011 10101 10101 10101 11001 01110",
    "1": "00100 01100 00100 00100 00100 00100 01110", "2": "01110 10001 00001 00110 01000 10000 11111", "3": "11110 00001 01110 00001 00001 00001 11110",
    "4": "10010 10010 10010 11111 00010 00010 00010", "5": "11111 10000 11110 00001 00001 00001 11110", "6": "01110 10000 11110 10001 10001 10001 01110",
    "7": "11111 00001 00010 00100 00100 01000 01000", "8": "01110 10001 01110 10001 10001 10001 01110", "9": "01110 10001 10001 01111 00001 00001 01110",
    "-": "00000 00000 00000 11111 00000 00000 00000", ".": "00000 00000 00000 00000 00000 01100 01100", "!": "00100 00100 00100 00100 00100 00000 00100",
    "/": "00001 00010 00010 00100 01000 01000 10000", ":": "00000 01100 01100 00000 01100 01100 00000", " ": "00000 00000 00000 00000 00000 00000 00000",
    ">": "10000 01000 00100 00010 00100 01000 10000", "+": "00000 00100 00100 11111 00100 00100 00000", "%": "11001 11010 00010 00100 01000 01011 10011"}


def glyphs(text):
    """Bitmap of a line of text."""
    rows = [[] for _ in range(7)]
    for ch in text.upper():
        for r, bits in enumerate(FONT.get(ch, FONT[" "]).split()):
            rows[r] += [int(b) for b in bits] + [0]
    return np.array(rows)[:, :-1]


def smooth(x, a, b):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


class Canvas:
    """One flat side of a carriage. facing fixes how (x, y, z) map to the picture, seen from in front of that side."""

    def __init__(self, facing, lo, hi, color, seed, ppb=PPB, mottle=0.22):
        self.facing, self.ppb, self.rng = facing, ppb, np.random.default_rng(seed)
        a, b = self.map(lo), self.map(hi)
        self.u0, self.v0 = min(a[0], b[0]), min(a[1], b[1])
        self.w, self.h = round(abs(a[0] - b[0]) * ppb), round(abs(a[1] - b[1]) * ppb)
        n = noise(self.w, self.h, 60, self.rng, 5)[..., None]
        self.rgb = np.clip(np.broadcast_to(hexc(color), (self.h, self.w, 3)) * (1 - mottle / 2 + mottle * n), 0, 1).copy()
        self.alpha = np.ones((self.h, self.w))
        self.wear = np.zeros((self.h, self.w))  # where paint fails first: seams, edges, below openings
        self.vertical = facing not in ("top", "bottom")

    def map(self, p):
        x, y, z = p
        return dict(left=(-z, -y), right=(z, -y), front=(x, -y), back=(-x, -y), top=(x, z), bottom=(x, -z))[self.facing]

    def px(self, p):
        u, v = self.map(p)
        return (u - self.u0) * self.ppb, (v - self.v0) * self.ppb

    def rect(self, a, b):
        """Pixel rectangle covering two corner points."""
        (x0, y0), (x1, y1) = self.px(a), self.px(b)
        x0, x1, y0, y1 = min(x0, x1), max(x0, x1), min(y0, y1), max(y0, y1)
        return (slice(int(np.clip(round(y0), 0, self.h)), int(np.clip(round(y1), 0, self.h))), slice(int(np.clip(round(x0), 0, self.w)), int(np.clip(round(x1), 0, self.w))))

    def mat(self):
        """Material for any box: the painted face shows the part of the canvas it lies on. Needs the box, so call through piece()."""
        raise NotImplementedError

    def piece(self, x0, y0, z0, x1, y1, z1, edge=0.0):
        r = self.rect((x0, y0, z0), (x1, y1, z1))

        def paint(w, h, face, rng):
            c, a = self.rgb[r], self.alpha[r]
            if c.shape[0] == 0 or c.shape[1] == 0:
                return rgba(np.full((h, w, 3), 0.2))
            yi = np.clip(((np.arange(h) + 0.5) * c.shape[0] / h).astype(int), 0, c.shape[0] - 1)
            xi = np.clip(((np.arange(w) + 0.5) * c.shape[1] / w).astype(int), 0, c.shape[1] - 1)
            out = c[yi][:, xi]
            if edge:
                out = shade_edges(out, edge * 0.7, edge, face)
            return rgba(out, a[yi][:, xi])
        return paint

    # ------------------------------------------------------------------ layers

    def band(self, a, b, color, ragged=0.0, strength=1.0):
        r = self.rect(a, b)
        h, w = self.rgb[r].shape[:2]
        n = noise(w, h, 14, self.rng, 4)
        t = np.full((h, w), strength) * (n > ragged * 0.75) if ragged else np.full((h, w), strength)
        self.rgb[r] = mix(self.rgb[r], np.broadcast_to(hexc(color), (h, w, 3)) * (0.86 + 0.28 * n[..., None]), t)
        return self

    def seams(self, us=(), vs=(), rivets=6, depth=0.45):
        """Panel joints at the given world positions along u (z or x) and v (y, or z on roofs), with a row of rivets on either side."""
        xs = [int(round(self.px(self._at(u, None))[0])) for u in us]
        ys = [int(round(self.px(self._at(None, v))[1])) for v in vs]
        for x in xs:
            if 1 < x < self.w - 2:
                self.rgb[:, x] *= 1 - depth
                self.rgb[:, x + 1] = np.clip(self.rgb[:, x + 1] * 1.18, 0, 1)
                self.wear[:, max(0, x - 3):x + 5] += 0.12
                if rivets:
                    self._rivets(range(3, self.h - 2, rivets), (x - 4, x + 5), False)
        for y in ys:
            if 1 < y < self.h - 2:
                self.rgb[y] *= 1 - depth
                self.rgb[y + 1] = np.clip(self.rgb[y + 1] * 1.18, 0, 1)
                self.wear[max(0, y - 3):y + 5] += 0.12
                if rivets:
                    self._rivets(range(3, self.w - 2, rivets), (y - 4, y + 5), True)
        return self

    def _at(self, u, v):
        """A world point with the given canvas axes; the unused axis is irrelevant."""
        if self.facing in ("left", "right"):
            return (0, v or 0, u or 0)
        if self.facing in ("front", "back"):
            return (u or 0, v or 0, 0)
        return (u or 0, 0, v or 0)

    def _rivets(self, along, lines, horizontal):
        for l in lines:
            for t in along:
                y, x = (l, t) if horizontal else (t, l)
                if 0 <= y < self.h - 1 and 0 <= x < self.w - 1:
                    self.rgb[y, x] = np.clip(self.rgb[y, x] * 1.35 + 0.06, 0, 1)
                    self.rgb[y + 1, x] *= 0.6
                    self.rgb[y, x + 1] *= 0.82

    def text(self, p, text, color, scale=1, wear=0.35, spray=0.0):
        """Stencilled lettering; p is the top left corner as seen."""
        g = np.kron(glyphs(text), np.ones((scale, scale)))
        x, y = (int(round(v)) for v in self.px(p))
        h, w = min(g.shape[0], self.h - y), min(g.shape[1], self.w - x)
        if h <= 0 or w <= 0 or x < 0 or y < 0:
            raise ValueError(f"text {text!r} is off the canvas at {x},{y}")
        n = noise(w, h, 5, self.rng, 3)
        t = g[:h, :w] * (n > wear * 0.62)
        if spray:
            k = noise(w, h, 3, self.rng, 2)
            t = np.clip(t * (0.75 + 0.5 * k), 0, 1)
            for i in range(0, w, 7):  # drips
                if g[-1, min(i, g.shape[1] - 1)] and self.rng.random() < spray:
                    l = int(self.rng.integers(3, 12))
                    self.rgb[y + h:y + h + l, x + i] = mix(self.rgb[y + h:y + h + l, x + i], np.broadcast_to(hexc(color), self.rgb[y + h:y + h + l, x + i].shape), np.linspace(0.8, 0.1, len(self.rgb[y + h:y + h + l, x + i])))
        self.rgb[y:y + h, x:x + w] = mix(self.rgb[y:y + h, x:x + w], np.broadcast_to(hexc(color), (h, w, 3)), t * 0.88)
        return self

    def hazard(self, a, b, width=9, c0="#b98a1e", c1="#191817", wear=0.4):
        r = self.rect(a, b)
        h, w = self.rgb[r].shape[:2]
        yy, xx = np.mgrid[0:h, 0:w]
        s = ((xx + yy) // width) % 2 == 0
        n = noise(w, h, 10, self.rng, 4)
        col = np.where(s[..., None], hexc(c0), hexc(c1)) * (0.8 + 0.35 * n[..., None])
        self.rgb[r] = mix(self.rgb[r], col, (n > wear * 0.7) * 0.95)
        return self

    def opening(self, a, b, streaks=1.0):
        """Marks a window or door: paint fails around it and rust runs down from its lower corners."""
        r = self.rect(a, b)
        y0, y1, x0, x1 = r[0].start, r[0].stop, r[1].start, r[1].stop
        m = 6
        self.wear[max(0, y0 - m):y1 + m, max(0, x0 - m):x1 + m] += 0.16
        for _ in range(int(9 * streaks)):
            x = int(np.clip(self.rng.choice([x0 - 2, x1 + 1]) + self.rng.normal(0, 4), 0, self.w - 1)) if self.rng.random() < 0.6 else int(np.clip(self.rng.integers(x0 - 2, x1 + 2), 0, self.w - 1))
            self._run(x, y1 + int(self.rng.integers(0, 4)), int(self.rng.integers(10, 46)), 0.34)
        return self

    def _run(self, x, y, length, s, width=1):
        l = self.wear[y:y + length, max(0, x):x + width]
        l += np.linspace(s, 0, len(l))[:, None] if len(l) else 0

    def rust(self, amount, color="#6e3a1f", scale=48):
        """Lets rust through where wear is highest; amount 0..1."""
        w, h, rng = self.w, self.h, self.rng
        n = 0.62 * noise(w, h, scale, rng, 5) + 0.38 * noise(w, h, 9, rng, 3)
        if self.vertical:
            for _ in range(int(w * amount / 5)):
                self._run(int(rng.integers(0, w)), int(rng.integers(0, h)), int(rng.integers(6, 40)), 0.2)
            low = np.linspace(0, 1, h)[:, None]
            n = n + 0.10 * low ** 3
        m = n + self.wear
        t = 0.80 - 0.34 * amount
        c, deep, bright = hexc(color), hexc(color) * 0.45, hexc("#9a5426")
        chip = smooth(m, t - 0.045, t - 0.03) * (1 - smooth(m, t - 0.01, t + 0.02))  # pale primer at the edge of the rust
        self.rgb = mix(self.rgb, np.clip(self.rgb * 0.55 + 0.30, 0, 1), chip * 0.45)
        body = np.broadcast_to(c, self.rgb.shape) * (0.72 + 0.56 * noise(w, h, 5, rng, 3)[..., None])
        body = mix(body, np.broadcast_to(bright, body.shape), smooth(noise(w, h, 11, rng, 3), 0.56, 0.74) * 0.6)
        r = smooth(m, t, t + 0.03)
        self.rgb = mix(self.rgb, body, r * 0.95)
        self.rgb = mix(self.rgb, np.broadcast_to(deep, self.rgb.shape), smooth(m, t + 0.10, t + 0.2) * 0.85)
        # A faint stain around it, as water carries it down.
        self.rgb = mix(self.rgb, self.rgb * np.array([0.92, 0.74, 0.58]), smooth(m, t - 0.16, t) * (1 - r) * 0.55)
        return self

    def dirt(self, bottom=0.55, top=0.12, color="#1d1813", mud=0.0):
        n = noise(self.w, self.h, 34, self.rng, 4)
        v = np.linspace(0, 1, self.h)[:, None]
        if self.vertical:
            t = np.clip(bottom * smooth(v + 0.35 * (n - 0.5), 0.45, 1.05) + top * smooth(1 - v + 0.3 * (n - 0.5), 0.7, 1.05), 0, 0.92)
        else:
            t = np.clip(bottom * smooth(n, 0.42, 0.78), 0, 0.9)
        self.rgb = mix(self.rgb, np.broadcast_to(hexc(color), self.rgb.shape) * (0.8 + 0.5 * n[..., None]), t)
        if mud:
            d = noise(self.w, self.h, 7, self.rng, 3)
            s = smooth(d + 0.55 * v - (1 - mud) * 0.7, 0.42, 0.52) * self.vertical
            self.rgb = mix(self.rgb, np.broadcast_to(hexc("#3a3024"), self.rgb.shape) * (0.75 + 0.5 * n[..., None]), s * 0.8)
        return self

    def soot(self, p, r, strength=0.8):
        x, y = self.px(p)
        yy, xx = np.mgrid[0:self.h, 0:self.w]
        d = np.hypot(xx - x, yy - y) / (r * self.ppb) + 0.35 * (noise(self.w, self.h, 20, self.rng, 4) - 0.5)
        self.rgb = mix(self.rgb, np.broadcast_to(hexc("#0e0c0b"), self.rgb.shape), (1 - smooth(d, 0.25, 1)) * strength)
        return self

    def scratches(self, n, length=(6, 40), light=0.16):
        for _ in range(n):
            x, y = self.rng.uniform(0, self.w), self.rng.uniform(0, self.h)
            a = self.rng.normal(0, 0.25) if self.rng.random() < 0.7 else self.rng.uniform(0, 3.1)
            for k in range(int(self.rng.integers(*length))):
                i, j = int(y + np.sin(a) * k), int(x + np.cos(a) * k)
                if 0 <= i < self.h - 1 and 0 <= j < self.w:
                    self.rgb[i, j] = np.clip(self.rgb[i, j] + light, 0, 1)
                    self.rgb[i + 1, j] *= 0.8
        return self

    def claws(self, p, size=0.7, n=4, lean=0.35):
        """Four parallel gouges down to bare metal."""
        x, y = self.px(p)
        L = int(size * self.ppb)
        for k in range(n):
            for t in range(L):
                f = t / L
                j, i = int(x + k * self.ppb * 0.13 + lean * t + np.sin(f * 3) * 1.5), int(y + t + abs(k - n / 2) * 2)
                wd = 2 if 0.12 < f < 0.8 else 1
                if 0 <= i < self.h and 0 <= j < self.w - 3:
                    self.rgb[i, j:j + wd] = hexc("#8b8d8c") * 0.95
                    self.rgb[i, j + wd] *= 0.35
        return self

    def bullets(self, n, area=None):
        r = self.rect(*area) if area else (slice(4, self.h - 4), slice(4, self.w - 4))
        for _ in range(n):
            y, x = int(self.rng.integers(r[0].start, max(r[0].start + 1, r[0].stop))), int(self.rng.integers(r[1].start, max(r[1].start + 1, r[1].stop)))
            if 3 < x < self.w - 4 and 3 < y < self.h - 4:
                self.rgb[y - 2:y + 3, x - 2:x + 3] = np.clip(self.rgb[y - 2:y + 3, x - 2:x + 3] * 0.6 + 0.22, 0, 1)
                self.rgb[y - 1:y + 2, x - 1:x + 2] = 0.05
                self._run(x, y + 2, 14, 0.3)
        return self

    def blood(self, p, size=0.5, color="#2b0906"):
        """An old, dried smear."""
        x, y = self.px(p)
        s = size * self.ppb
        yy, xx = np.mgrid[0:self.h, 0:self.w]
        d = np.hypot((xx - x) / s, (yy - y) / (s * 0.8)) + 0.9 * (noise(self.w, self.h, 9, self.rng, 4) - 0.5)
        t = 1 - smooth(d, 0.55, 0.75)
        for _ in range(int(5 * size / 0.5)):
            j = int(np.clip(x + self.rng.normal(0, s * 0.45), 1, self.w - 2))
            l = int(self.rng.integers(6, int(8 + s * 1.6)))
            i = int(np.clip(y, 0, self.h - 1))
            t[i:i + l, j:j + 1] = np.maximum(t[i:i + l, j:j + 1], np.linspace(1, 0.3, len(t[i:i + l]))[:, None])
        self.rgb = mix(self.rgb, np.broadcast_to(hexc(color), self.rgb.shape), t * 0.85)
        return self

    def hole(self, p, size, seed=0):
        """Returns a copy with a ragged, burnt hole torn through it, for damage states."""
        out = object.__new__(Canvas)
        out.__dict__.update(self.__dict__)
        out.rgb, out.alpha = self.rgb.copy(), self.alpha.copy()
        rng = np.random.default_rng(seed)
        x, y = self.px(p)
        yy, xx = np.mgrid[0:self.h, 0:self.w]
        ang = np.arctan2(yy - y, xx - x)
        k = np.interp(ang, np.linspace(-np.pi, np.pi, 15), np.append(j := rng.uniform(0.62, 1.12, 14), j[0]))
        d = np.hypot((xx - x) / (size[0] * self.ppb / 2), (yy - y) / (size[1] * self.ppb / 2)) / k
        out.rgb = mix(out.rgb, np.broadcast_to(hexc("#0d0b0a"), out.rgb.shape), 1 - smooth(d + 0.4 * (noise(self.w, self.h, 9, rng, 3) - 0.5), 1.0, 1.9))
        rim = (d > 1) & (d < 1.13)
        out.rgb[rim] = hexc("#8a8780") * 0.8
        out.alpha[d <= 1] = 0
        return out

    def finish(self, amount=0.018):
        self.rgb = np.clip(self.rgb + grain(self.w, self.h, self.rng, amount)[..., None], 0, 1)
        return self


# ---------------------------------------------------------------------- machinery

def disc(paint):
    """Cuts any material to a circle, for the ends of cylinders."""
    def out(w, h, face, rng):
        r = paint(w, h, face, rng)
        img, glow = r if isinstance(r, tuple) else (r, None)
        yy, xx = np.mgrid[0:h, 0:w]
        d = np.hypot((xx + 0.5) / w - 0.5, (yy + 0.5) / h - 0.5)
        img = img.copy()
        img[..., 3] = np.where(d <= 0.5, img[..., 3], 0)
        if glow is None:
            return img
        glow = glow.copy()
        glow[..., 3] = np.where(d <= 0.5, glow[..., 3], 0)
        return img, glow
    return out


def polar(w, h):
    yy, xx = np.mgrid[0:h, 0:w]
    x, y = (xx + 0.5) / w * 2 - 1, (yy + 0.5) / h * 2 - 1
    return np.hypot(x, y), np.arctan2(y, x)


def iron(color="#3b3a39", rust=0.45):
    return Mat.painted(color, wear=rust, under="#5b301b", scratches=True)


def bare(color="#77797a", rust=0.2):
    return Mat.steel(color, rust=rust)


def rubber(color="#1b1a19"):
    return Mat.flat(color, 0.08)


def brass(color="#8d6b34"):
    return Mat.painted(color, wear=0.18, under="#3f3118")


def copper(color="#80492a"):
    return Mat.painted(color, wear=0.22, under="#2f5a4c")


def wheel_face(color="#4a4845", holes=6, hub="#6d6a64"):
    base = iron(color, 0.4)

    def paint(w, h, face, rng):
        img = base(w, h, face, rng)
        r, a = polar(w, h)
        img[(r > 0.86) & (r <= 1), :3] = hexc("#83817b") * (0.85 + 0.2 * rng.random())   # polished tyre
        img[(r > 0.80) & (r <= 0.86), :3] *= 0.45
        spoke = np.cos(a * holes) < -0.25
        img[(r > 0.42) & (r < 0.72) & spoke, :3] *= 0.28
        img[(r > 0.72) & (r < 0.80), :3] *= 1.25
        img[r < 0.34, :3] = hexc(hub) * (0.7 + 0.5 * noise(w, h, 5, rng)[r < 0.34][:, None])
        img[(r > 0.30) & (r < 0.36), :3] *= 0.5
        bolts = (np.abs(r - 0.22) < 0.06) & (np.cos(a * 6) > 0.6)
        img[bolts, :3] *= 1.45
        img[r < 0.09, :3] *= 0.4
        return np.clip(img, 0, 1)
    return disc(paint)


def tread(color="#8b8984"):
    """Rolling surface: bright and smooth where it meets the rail."""
    base = bare(color, 0.08)

    def paint(w, h, face, rng):
        img = base(w, h, face, rng)
        img[..., :3] *= 0.9 + 0.2 * rng.random()
        return np.clip(img, 0, 1)
    return paint


def spring(color="#6b3b2c"):
    """A coil spring, see-through between the turns."""
    c = hexc(color)

    def paint(w, h, face, rng):
        yy, xx = np.mgrid[0:h, 0:w]
        p = max(3, round(h / 6))
        t = (yy * 1.0 + xx * p / max(w, 1) * 0.5) % p / p
        on = t < 0.62
        shade = 0.6 + 0.75 * np.sin(np.clip(xx + 0.5, 0, w) / w * np.pi) * (1 - np.abs(t - 0.31) * 1.4)
        return rgba(np.clip(c * shade[..., None], 0, 1), on.astype(float))
    return paint


def grille(color="#3c3e3d", step=4, bars="h", open_=True, frame=2):
    """Louvres. With open_, one can see between them."""
    base = iron(color, 0.35)

    def paint(w, h, face, rng):
        img = base(w, h, face, rng)
        yy, xx = np.mgrid[0:h, 0:w]
        t = (yy if bars == "h" else xx) % step
        inner = (yy >= frame) & (yy < h - frame) & (xx >= frame) & (xx < w - frame)
        gap = inner & (t >= step - max(1, step // 2))
        img[inner & (t == 0), :3] = np.clip(img[inner & (t == 0), :3] * 1.4 + 0.03, 0, 1)
        if open_:
            img[gap, 3] = 0
        else:
            img[gap, :3] *= 0.16
        return img
    return paint


def mesh(color="#5a5a55", step=5, wire=1, diamond=True):
    """Wire mesh with real gaps."""
    base = iron(color, 0.4)

    def paint(w, h, face, rng):
        img = base(w, h, face, rng)
        yy, xx = np.mgrid[0:h, 0:w]
        a, b = ((xx + yy) % step, (xx - yy) % step) if diamond else (xx % step, yy % step)
        img[~((a < wire) | (b < wire)), 3] = 0
        return img
    return paint


def treadplate(color="#54534f", wear=0.35, step=6):
    """Floor plate with raised lozenges, shiny where people walk."""
    base = Mat.painted(color, wear=wear, scratches=True)

    def paint(w, h, face, rng):
        img = base(w, h, face, rng)
        yy, xx = np.mgrid[0:h, 0:w]
        a, b = xx % step, yy % step
        odd = ((xx // step) + (yy // step)) % 2 == 0
        up = np.where(odd, (np.abs(a - b) < 1) & (a > 0) & (a < step - 1), (np.abs(a + b - step + 1) < 1) & (a > 0) & (a < step - 1))
        img[up, :3] = np.clip(img[up, :3] * 1.22 + 0.025, 0, 1)
        img[np.roll(up, 1, 0) & ~up, :3] *= 0.78
        return img
    return paint


def fan_blades(color="#2f2f2e", blades=6):
    def paint(w, h, face, rng):
        r, a = polar(w, h)
        t = (a / (2 * np.pi) * blades + 0.9 * r) % 1
        on = ((t < 0.6) & (r < 0.96)) | (r < 0.24)
        v = hexc(color) * (0.75 + 0.75 * t)[..., None] * (0.9 + 0.2 * noise(w, h, 4, rng)[..., None])
        v[r < 0.24] = hexc("#5b5650")
        v[r < 0.1] = hexc("#24211f")
        return rgba(np.clip(v, 0, 1), on.astype(float))
    return paint


GAUGE_ARC = (225.0, -45.0)  # degrees counter-clockwise from the right: zero and full scale


def gauge(kind, ticks=9, red=None, glow="#e7b36a", numbers=()):
    """A round instrument with a backlit scale; the needle is a separate bone. red: start of the danger zone, 0..1, negative = below."""
    def paint(w, h, face, rng):
        r, a = polar(w, h)
        img = np.broadcast_to(hexc("#0f0e0d"), (h, w, 3)).copy()
        img[r > 0.98] = hexc("#0b0a0a")
        ring = (r > 0.84) & (r <= 1)
        img[ring] = hexc("#6f695f") * (1.05 - 0.5 * ((np.sin(a[ring]) + 1) / 2))[:, None]
        g = np.zeros((h, w, 4))
        deg = np.degrees(-a)  # counter-clockwise, 0 at the right
        frac = ((GAUGE_ARC[0] - deg) % 360) / (GAUGE_ARC[0] - GAUGE_ARC[1])
        on = frac <= 1.0
        for i in range(ticks):
            f = i / (ticks - 1)
            big = i % 2 == 0
            m = on & (np.abs(frac - f) * 270 / 57.3 * r < (0.045 if big else 0.025)) & (r > (0.56 if big else 0.64)) & (r < 0.78)
            col = hexc("#d8432b") if red is not None and (f >= red if red > 0 else f <= -red) else hexc(glow)
            img[m] = col
            g[m] = [*col, 0.8]
        if red is not None:
            z = on & (r > 0.76) & (r < 0.83) & ((frac >= red) if red > 0 else (frac <= -red))
            img[z] = hexc("#a32a1c")
            g[z] = [*hexc("#c4301d"), 0.65]
        t = glyphs(kind)
        s = max(1, int(w * 0.40 // max(t.shape[1], 1)))
        t = np.kron(t, np.ones((s, s)))
        y0, x0 = int(h * 0.70 - t.shape[0] / 2), int(w / 2 - t.shape[1] / 2)
        if t.shape[1] < w * 0.8:
            m = np.zeros((h, w), bool)
            m[y0:y0 + t.shape[0], x0:x0 + t.shape[1]] = t > 0
            img[m] = hexc(glow) * 0.8
            g[m] = [*(hexc(glow) * 0.8), 0.6]
        out = rgba(img)
        out[r > 1, 3] = 0
        g[r > 1] = 0
        return out, g
    return paint


def lens(color, core="#ffffff", dim=0.35):
    """Lamp glass with a bright middle: lit through the glow mask, grey-tinted when off."""
    c, k = hexc(color), hexc(core)

    def paint(w, h, face, rng):
        r, _ = polar(w, h)
        r = np.clip(r, 0, 1)
        lit = mix(np.broadcast_to(k, (h, w, 3)), np.broadcast_to(c, (h, w, 3)), smooth(r, 0.0, 0.75))
        off = lit * dim * (1.1 - 0.4 * r)[..., None] + 0.03
        ribs = 1 - 0.12 * ((np.arange(w) // 2) % 2)[None, :, None]
        return rgba(off * ribs), rgba(lit * ribs, np.ones((h, w)))
    return paint


def screen(rows=5, color="#5fd38a", seed=1, text=None):
    """An old monochrome display."""
    c = hexc(color)

    def paint(w, h, face, rng):
        img = np.broadcast_to(hexc("#0a120d"), (h, w, 3)).copy()
        m = np.zeros((h, w))
        if text:
            y = 2
            for line in text:
                t = glyphs(line)[:, :w - 4]
                if y + 7 > h - 1:
                    break
                m[y:y + 7, 2:2 + t.shape[1]] = t
                y += 9
        else:
            for y in range(2, h - 2, 3):
                x = 2
                while x < w - 3:
                    l = int(rng.integers(1, 6))
                    if rng.random() < 0.7:
                        m[y, x:min(x + l, w - 2)] = rng.uniform(0.5, 1)
                    x += l + 1
        glow = np.clip(m + 0.10, 0, 1)
        img = np.clip(img + c * m[..., None] * 0.8, 0, 1)
        return rgba(img), rgba(np.broadcast_to(c, (h, w, 3)).copy(), glow * 0.9)
    return paint


def label(text, fg="#d8d2c0", bg="#2a2926", scale=1, base=None, turn=False):
    """A small sign. Text is centred and clipped to the face. turn: half round, to be read on a top face by somebody who looks forward."""
    def paint(w, h, face, rng):
        img = (base or Mat.painted(bg, wear=0.25))(w, h, face, rng)
        lines = text.split("|")
        total = len(lines) * 8 * scale - scale
        y = (h - total) // 2
        for line in lines:
            t = np.kron(glyphs(line), np.ones((scale, scale)))
            x = (w - t.shape[1]) // 2
            for i in range(t.shape[0]):
                for j in range(t.shape[1]):
                    if t[i, j] and 0 <= y + i < h and 0 <= x + j < w and rng.random() > 0.07:
                        img[y + i, x + j, :3] = hexc(fg) * rng.uniform(0.85, 1.0)
            y += 8 * scale
        return img[::-1, ::-1] if turn else img
    paint.px = (max(len(l) for l in text.split("|")) * 6 * scale + 5, len(text.split("|")) * 8 * scale + 3)
    return paint


def bars(color="#4a4845", n=5, horizontal=False, frac=0.3):
    base = iron(color, 0.45)

    def paint(w, h, face, rng):
        img = base(w, h, face, rng)
        t = (np.arange(h if horizontal else w) * n / (h if horizontal else w)) % 1
        m = np.abs(t - 0.5) < frac / 2
        a = np.repeat(m[:, None], w, 1) if horizontal else np.repeat(m[None], h, 0)
        img[~a, 3] = 0
        return img
    return paint


def dirty_glass(tint="#6d7f80", alpha=0.22, dirt=0.5, cracks=0, crack_from=None):
    """Window glass: clear in the middle, grimy in the corners, streaked by rain."""
    c = hexc(tint)

    def paint(w, h, face, rng):
        n = noise(w, h, 12, rng, 4)
        yy, xx = np.mgrid[0:h, 0:w]
        edge = np.minimum(np.minimum(xx, w - 1 - xx) / w, np.minimum(yy, h - 1 - yy) / h)
        a = alpha + dirt * smooth(0.22 - edge + 0.22 * (n - 0.5), 0, 0.2) * 0.75
        v = np.broadcast_to(c, (h, w, 3)) * (0.8 + 0.4 * n[..., None])
        v = mix(v, np.broadcast_to(hexc("#3b352b"), v.shape), smooth(a, alpha, 0.6))
        for _ in range(int(w / 5)):  # rain streaks
            x, y = rng.integers(0, w), rng.integers(0, max(1, h // 2))
            l = rng.integers(4, max(5, h // 2))
            a[y:y + l, x] += 0.10
        a += 0.10 * (((xx * 1.0 + yy * 0.9) % (w * 0.8)) < w * 0.09)  # a reflection
        for _ in range(cracks):
            x, y = (rng.uniform(0.2, 0.8) * w, rng.uniform(0.2, 0.8) * h) if crack_from is None else (crack_from[0] * w, crack_from[1] * h)
            for _ in range(6):
                ang, px, py = rng.uniform(0, 6.28), x, y
                for _ in range(int(max(w, h) * rng.uniform(0.2, 0.7))):
                    if 0 <= int(px) < w and 0 <= int(py) < h:
                        a[int(py), int(px)] = 0.85
                        v[int(py), int(px)] = 0.82
                    ang += rng.normal(0, 0.22)
                    px, py = px + np.cos(ang), py + np.sin(ang)
        return rgba(v, np.clip(a, 0.12, 0.9))
    return paint


def shards(tint="#93a5a4"):
    """What stays in the frame after a window breaks: opaque splinters around a jagged hole."""
    c = hexc(tint)

    def paint(w, h, face, rng):
        yy, xx = np.mgrid[0:h, 0:w]
        x, y = (xx + 0.5) / w * 2 - 1, (yy + 0.5) / h * 2 - 1
        a = np.arctan2(y, x)
        r = np.maximum(np.abs(x), np.abs(y))
        k = 26
        teeth = rng.uniform(0.62, 0.98, k)
        i = ((a + np.pi) / (2 * np.pi) * k)
        f = i % 1
        lim = teeth[i.astype(int) % k] * (1 - f) + teeth[(i.astype(int) + 1) % k] * f
        lim = np.where(f < 0.5, lim, lim + 0.07)
        on = r > lim
        edge = on & (r < lim + 0.07)
        v = np.broadcast_to(c, (h, w, 3)) * (0.45 + 0.3 * noise(w, h, 6, rng)[..., None])
        v[edge] = 0.86
        return rgba(v, on.astype(float))
    return paint


def flame(core="#ffe9a0", mid="#ff8a1e", low="#5a1505"):
    """Glowing coals behind a grate."""
    def paint(w, h, face, rng):
        n = noise(w, h, 4, rng, 3)
        t = smooth(n, 0.35, 0.75)
        c = mix(np.broadcast_to(hexc(low), (h, w, 3)), np.broadcast_to(hexc(mid), (h, w, 3)), t)
        c = mix(c, np.broadcast_to(hexc(core), (h, w, 3)), smooth(n, 0.66, 0.85))
        return rgba(c * 0.7), rgba(c, 0.35 + 0.65 * t)
    return paint


def heat(strength=1.0):
    """Metal that starts to glow: dark by itself, red through the glow mask."""
    base = iron("#3a2f2a", 0.5)

    def paint(w, h, face, rng):
        img = base(w, h, face, rng)
        n = noise(w, h, 6, rng, 3)
        g = mix(np.broadcast_to(hexc("#7a1206"), (h, w, 3)), np.broadcast_to(hexc("#ff6a1c"), (h, w, 3)), smooth(n, 0.4, 0.8))
        return img, rgba(g, (0.35 + 0.65 * n) * strength)
    return paint


def cardboard():
    return Mat.flat("#7b5d3d", 0.09)


def canvas_cloth(color, dirt=0.5):
    return Mat.cloth(color, dirt)


def lit(mat, color, amount=0.25):
    """Adds a faint constant glow, for switch legends and dial faces."""
    c = hexc(color)

    def paint(w, h, face, rng):
        img = mat(w, h, face, rng)
        img = img[0] if isinstance(img, tuple) else img
        bright = img[..., :3].max(2) > 0.55
        return img, rgba(np.broadcast_to(c, (h, w, 3)).copy(), bright * amount)
    return paint
