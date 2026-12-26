"""The eleven upgrades. Each is its own model on top of a carriage, in stages that arrive one after another while the crew welds.

Armour plating and window bars go on every carriage; they are split into one model per carriage. Written to traingeo/up/<id>.
A stage is a bone with a "mount" entry: hidden below "from", then it slides in from "way" until "to". See rendering/train/client/Drive.java.
"""
import json
import os

import numpy as np
from PIL import Image

import train_layout as L
from kit import Mat
from kit.materials import hexc, mix, noise

from . import bake, paint as P
from . import parts as T
from .common import Car, but
from .parts import BARE, DARK, HAZ, IRON, RUBBER, RUSTY

GUN = P.iron("#3c3f3a", 0.3)
WELD = Mat.painted("#6a6964", wear=0.45, under="#4a2a1a", rivets=6)
PLATE = Mat.painted("#565952", wear=0.55, under="#5b301b", rivets=7)
CABLE = P.rubber("#1a1918")


class Up(Car):
    def __init__(self, id, key, seed, density=2.0):
        super().__init__(id.replace("/", "_"), density=density, seed=seed)
        self.id, self.key, self.n = id, key, 0

    def stage(self, a, b, way, pivot=(0, 0, 0)):
        """The next piece of the installation, there between two shares of the work."""
        name = f"stage{self.n}"
        self.n += 1
        self.bone(name, pivot=pivot)
        self.rig[name] = {"type": "mount", "mount": self.key, "from": a, "to": b, "way": list(way)}
        return name

    def drive(self, name, parent, pivot=(0, 0, 0), **rig):
        self.bone(name, pivot=pivot, parent=parent)
        self.rig[name] = rig
        return name


def bolts(car, b, pts, size=0.05, rot=None, pivot=None):
    for p in pts:
        car.cbox(b, *p, size, size, size, BARE, share="bolt", rot=rot, pivot=pivot)


# ---------------------------------------------------------------------- painters

def spray(text, fg="#d9d2bd", base=None, scale=2, wear=0.10, drips=True):
    """Big hand-painted letters over a plate."""
    base = base or PLATE

    def paint(w, h, face, rng):
        img = base(w, h, face, rng)
        lines = text.split("|")
        y = max(0, (h - len(lines) * 8 * scale + scale) // 2)
        n = noise(w, h, 4, rng, 2)
        for line in lines:
            t = np.kron(P.glyphs(line), np.ones((scale, scale)))
            x = (w - t.shape[1]) // 2
            for i, j in zip(*np.nonzero(t)):
                if 0 <= y + i < h and 0 <= x + j < w and n[y + i, x + j] > wear:
                    img[y + i, x + j, :3] = hexc(fg) * (0.8 + 0.25 * n[y + i, x + j])
            if drips:
                for j in rng.choice(np.arange(t.shape[1]), max(1, t.shape[1] // 14), replace=False):
                    if t[-1, j] and 0 <= x + j < w:
                        l = int(rng.integers(2, 9))
                        s = img[y + t.shape[0]:y + t.shape[0] + l, x + j, :3]
                        s[:] = mix(s, np.broadcast_to(hexc(fg), s.shape), np.linspace(0.75, 0.1, len(s)))
            y += 8 * scale
        return img
    paint.px = (max(len(l) for l in text.split("|")) * 6 * scale + 6, len(text.split("|")) * 8 * scale + 4)
    return paint


def roadsign(text, bg, fg, shape="rect", border=2):
    """A salvaged sign: bleached, bent, shot through."""
    def paint(w, h, face, rng):
        n = noise(w, h, 14, rng, 4)
        img = np.broadcast_to(hexc(bg), (h, w, 3)) * (0.72 + 0.4 * n[..., None])
        yy, xx = np.mgrid[0:h, 0:w]
        x, y = np.abs((xx + 0.5) / w * 2 - 1), np.abs((yy + 0.5) / h * 2 - 1)
        d = np.maximum(np.maximum(x, y), (x + y) / 1.42) if shape == "octagon" else np.maximum(x, y)
        e = border * 2 / min(w, h)
        img[(d > 1 - 2 * e) & (d < 1 - e * 0.8)] = hexc(fg) * 0.9
        lines = text.split("|")
        s = max(1, min(int(w * 0.8 // max(len(l) * 6 - 1 for l in lines)), int(h * 0.8 // (len(lines) * 8))))
        v = (h - len(lines) * 8 * s + s) // 2
        for line in lines:
            t = np.kron(P.glyphs(line), np.ones((s, s)))
            u = (w - t.shape[1]) // 2
            for i, j in zip(*np.nonzero(t)):
                if 0 <= v + i < h and 0 <= u + j < w:
                    img[v + i, u + j] = hexc(fg) * 0.9
            v += 8 * s
        rust = P.smooth(0.6 * noise(w, h, 9, rng, 4) + 0.4 * n + 0.16 * (d > 0.86), 0.60, 0.66)
        img = mix(img, np.broadcast_to(hexc("#5b301b"), img.shape) * (0.7 + 0.5 * n[..., None]), rust)
        for _ in range(int(rng.integers(2, 6))):
            i, j = int(rng.integers(3, max(4, h - 3))), int(rng.integers(3, max(4, w - 3)))
            img[i - 1:i + 2, j - 1:j + 2] = 0.42
            img[i, j] = 0.04
        return P.rgba(np.clip(img, 0, 1), (d <= 1).astype(float))
    lines = text.split("|")
    paint.px = (max(len(l) for l in lines) * 6 + 8, len(lines) * 8 + 8)
    return paint


def razor(color="#8f8d86", turns=0.42):
    """A coil of razor wire, seen from the side."""
    c = hexc(color)

    def paint(w, h, face, rng):
        a, v = np.zeros((h, w)), np.zeros((h, w, 3))
        r = h * 0.46
        for k in range(-1, int(w / (h * turns)) + 2):
            cx = k * h * turns + rng.uniform(-1, 1)
            for t in np.linspace(0, 2 * np.pi, int(16 * r / 2)):
                i, j = int(h / 2 + np.sin(t) * r), int(cx + np.cos(t) * r * 0.62)
                if 0 <= i < h and 0 <= j < w:
                    a[i, j], v[i, j] = 1, c * (0.55 + 0.5 * (np.cos(t) > 0))
            for t in rng.uniform(0, 2 * np.pi, 7):
                i, j = int(h / 2 + np.sin(t) * r), int(cx + np.cos(t) * r * 0.62)
                for di, dj in ((-1, 1), (1, -1), (0, 1), (1, 1)):
                    if 0 <= i + di < h and 0 <= j + dj < w:
                        a[i + di, j + dj], v[i + di, j + dj] = 1, c * 1.15
        return P.rgba(np.clip(v, 0, 1), a)
    return paint


def scarred(color="#7d7b74"):
    """Bright steel, scoured sideways."""
    base = P.bare(color, 0.32)

    def paint(w, h, face, rng):
        img = base(w, h, face, rng)
        for _ in range(int(h * 1.6)):
            y, x, l = int(rng.integers(0, h)), int(rng.integers(0, w)), int(rng.integers(4, max(5, w // 2)))
            img[y, x:x + l, :3] = np.clip(img[y, x:x + l, :3] * rng.choice([0.6, 1.35]), 0, 1)
        n = noise(w, h, 10, rng, 4)
        t = P.smooth(n, 0.62, 0.68)
        img[..., :3] = mix(img[..., :3], np.broadcast_to(hexc("#2b0d08"), (h, w, 3)), t * 0.55)  # what it has met
        return img
    return paint


# ---------------------------------------------------------------------- locomotive

def plow():
    """A V of riveted plate, taller than a man's chest, with the train's name across it."""
    car = Up("up/plow", "0/mount_plow", 501)
    b = car.stage(0.02, 0.14, (0, -0.5, 0.5))
    frame = P.iron("#3b3a36", 0.6)
    car.box(b, -1.95, 1.1, 8.5, 1.95, 1.34, 8.66, frame)
    car.box(b, -1.95, 0.34, 8.5, 1.95, 0.5, 8.62, frame)
    for s in (-1, 1):
        car.box(b, s * 1.72, 0.34, 8.5, s * 1.95, 1.34, 8.64, frame)
        bolts(car, b, [(s * x, y, 8.67) for x in (0.5, 1.0, 1.83) for y in (1.16, 1.28)])
    b = car.stage(0.12, 0.26, (0, 0, 0.8))
    turn = 25.6
    for s in (-1, 1):
        for x, y in ((0.55, 1.22), (1.35, 1.22), (0.55, 0.42), (1.35, 0.42)):
            z = 9.55 - x * 0.48
            car.strut(b, (s * x, y, 8.6), (s * x, y + (0.05 if y > 1 else -0.02), z - 0.02), 0.11, RUSTY)
        car.strut(b, (s * 1.6, 1.22, 8.66), (s * 0.4, 0.45, 9.3), 0.07, RUSTY)
    # Three plates a side make a hollow curve that throws what it hits up and out
    n = np.array([np.sin(np.radians(turn)), 0, np.cos(np.radians(turn))])
    bands = ((0.42, 0.50, -28, 0.157, "low"), (0.88, 0.48, -8, 0.0, "mid"), (1.35, 0.50, 12, 0.017, "top"))
    for k, s in enumerate((1, -1)):
        base = np.array([s * 1.16, 0, 9.12])
        nn = n * [s, 1, 1]
        for i, (y, h, tilt, out, kind) in enumerate(bands):
            b = car.stage(0.26 + 0.1 * i + 0.05 * k, 0.40 + 0.1 * i + 0.05 * k, (s * 0.5, -0.1, 1.0))
            c = base + nn * out + [0, y, 0]
            m = {"low": scarred(), "mid": spray("TRAIN" if s > 0 else "LAST", base=Mat.painted("#4d4f49", wear=0.5, rivets=8), scale=2), "top": Mat.hazard(width=10, wear=0.5)}[kind]
            rot = (tilt, s * turn, 0)
            car.cbox(b, *c, 2.56, h, 0.075, frame, mats={"front": m}, rot=rot, density=2.0 if kind != "mid" else 2.4)
            if kind == "low":  # cutting edge
                e = c + nn * 0.10 + [0, -h * 0.44, 0]
                car.cbox(b, *e, 2.6, 0.12, 0.09, P.bare("#a3a096", 0.12), rot=rot)
            # Ribs behind and bolts in front, all in the frame of the plate
            for u in (-1.0, -0.35, 0.3, 0.95):
                car.cbox(b, c[0] + u, c[1], c[2] - 0.08, 0.06, h * 0.96, 0.12, RUSTY, rot=rot, pivot=tuple(c))
            for u in (-1.18, -0.6, 0.0, 0.6, 1.18):
                for v in (-0.4, 0.4):
                    car.cbox(b, c[0] + u, c[1] + v * h, c[2] + 0.05, 0.055, 0.055, 0.05, BARE, rot=rot, pivot=tuple(c), share="bolt")
    # Prow: a wedge of rail steel, and spikes along the crest
    b = car.stage(0.74, 0.86, (0, 0, 1.0))
    for y, h, z, tilt in ((0.42, 0.56, 9.75, -28), (0.88, 0.52, 9.61, -8), (1.36, 0.54, 9.62, 12)):
        car.cbox(b, 0, y, z, 0.17, h, 0.17, P.bare("#8b887e", 0.3), rot=(tilt, 0, 0))
        car.cbox(b, 0, y, z + 0.07, 0.09, h * 0.98, 0.09, P.bare("#a3a096", 0.2), rot=(tilt, 0, 0))
    b = car.stage(0.84, 0.97, (0, 0.6, 0.2))
    for s in (-1, 1):
        for i in range(6):
            x = 0.32 + i * 0.36
            z = 9.66 - x * 0.48
            car.strut(b, (s * x, 1.52, z), (s * (x + 0.10), 1.86 + 0.07 * (i % 2), z + 0.24), 0.05, P.bare("#8a8578", 0.35))
        car.strut(b, (s * 0.05, 1.57, 9.66), (s * 2.3, 1.57, 8.58), 0.07, BARE)
    return car


def engine():
    """Blower, twin turbos and a pair of tall stacks through the roof."""
    car = Up("up/engine", "0/mount_engine", 502)
    y0 = 3.42
    b = car.stage(0.02, 0.14, (0, 0.5, 0))
    car.box(b, -1.72, 3.32, -3.18, 0.24, 3.42, -0.82, P.iron("#45484a", 0.4), mats={"top": P.treadplate("#45484a")})
    bolts(car, b, [(x, 3.44, z) for x in (-1.6, -0.6, 0.12) for z in (-3.06, -2.0, -0.94)])
    # Supercharger: ribbed case, rotor housing, belt drive
    b = car.stage(0.14, 0.30, (0, 0.6, 0))
    case = P.bare("#8b8e8d", 0.14)
    car.box(b, -0.86, y0, -2.95, -0.06, 3.82, -1.15, case)
    car.box(b, -0.78, 3.82, -2.85, -0.14, 3.94, -1.25, P.iron("#7c2f1c", 0.3))
    for i in range(9):
        z = -2.85 + i * 0.2
        car.box(b, -0.9, 3.46, z - 0.03, -0.02, 3.86, z + 0.03, case, faces=but("bottom"))
    car.cbox(b, -0.46, 3.955, -2.05, 0.34, 0.03, 0.9, P.label("NORTHERN|DIESEL", bg="#7c2f1c", fg="#d8c9a0"), faces=("top",))
    p = car.drive("blower", b, (-0.46, 3.64, -1.02), type="spin", key="rpm", axis="z", rate=2600)
    car.cyl(p, "z", (-0.46, 3.64, -1.02), 0.19, 0.18, BARE, P.wheel_face("#77746c", 5), n=12)
    q = car.drive("idler", b, (0.08, 3.5, -1.02), type="spin", key="rpm", axis="z", rate=3600)
    car.cyl(q, "z", (0.08, 3.5, -1.02), 0.10, 0.16, BARE, P.wheel_face("#66625a", 4), n=8)
    for a, e in (((-0.46, 3.83, -1.02), (0.08, 3.60, -1.02)), ((-0.46, 3.45, -1.02), (0.08, 3.40, -1.02))):
        car.strut(b, a, e, 0.025, RUBBER, h=0.11)
    # Turbochargers: snail housings that glow under load
    b = car.stage(0.30, 0.46, (-0.6, 0.3, 0))
    for z in (-1.4, -2.6):
        car.cyl(b, "x", (-1.26, 3.72, z), 0.29, 0.26, P.iron("#4a3a32", 0.7), P.disc(P.iron("#52443b", 0.7)), n=14)
        car.cyl(b, "x", (-1.02, 3.72, z), 0.21, 0.24, P.bare("#a3a7a6", 0.08), P.disc(P.fan_blades("#5a5f60", 9)), n=12, caps=(True, False))
        car.cyl(b, "x", (-1.44, 3.72, z), 0.15, 0.14, P.iron("#4a3a32", 0.7), None, n=8)
        h = car.drive(f"turbo{'a' if z > -2 else 'b'}", b, type="glow", group="rpm")
        car.cyl(h, "x", (-1.26, 3.72, z), 0.295, 0.08, P.heat(0.8), None, n=14)
    car.pipe(b, [(-0.95, 3.52, -1.4), (-0.72, 3.5, -1.4)], 0.07, BARE)
    car.pipe(b, [(-0.95, 3.52, -2.6), (-0.72, 3.5, -2.6)], 0.07, BARE)
    # Charge-air pipe along the walkway side, with blue hoses
    hose = P.rubber("#1f3f58")
    car.pipe(b, [(-0.02, 3.62, -2.85), (0.16, 3.62, -2.85), (0.16, 3.62, -3.1)], 0.07, BARE, joint=hose)
    car.pipe(b, [(-0.3, 3.9, -2.9), (-0.3, 4.05, -3.08), (-1.2, 4.05, -3.08)], 0.06, BARE, joint=hose)
    # Stacks
    pipe, shield = P.bare("#6f6a62", 0.35), P.iron("#2d2c2a", 0.3)
    for i, z in enumerate((-1.4, -2.6)):
        b = car.stage(0.46 + 0.14 * i, 0.62 + 0.14 * i, (0, 1.5, 0))
        x = -1.15
        car.cyl(b, "y", (x, 4.16, z), 0.15, 0.62, P.iron("#4a3a32", 0.7), None, n=10)
        car.cyl(b, "y", (x, L.ROOF + 0.04, z), 0.36, 0.08, IRON, P.disc(P.iron("#3a3a38", 0.4)), n=14, caps=(True, True))
        bolts(car, b, [(x + np.cos(t) * 0.29, L.ROOF + 0.1, z + np.sin(t) * 0.29) for t in np.arange(6) * np.pi / 3])
        car.cyl(b, "y", (x, 5.3, z), 0.155, 1.3, pipe, None, n=12)
        car.cyl(b, "y", (x, 5.32, z), 0.225, 0.78, _perforated(), None, n=12)
        for y in (4.92, 5.72):
            car.cyl(b, "y", (x, y, z), 0.235, 0.06, shield, None, n=12)
        car.strut(b, (x, 5.86, z), (x, 6.18, z - 0.10), 0.30, pipe)
        car.cyl(b, "y", (x, 5.93, z), 0.18, 0.05, BARE, None, n=12)
        car.cbox(b, x, 6.2, z - 0.11, 0.36, 0.05, 0.36, BARE, mats={"top": P.rubber("#040404")}, rot=(18, 0, 0))
        h = car.drive(f"stack{i}", b, type="glow", group="0/boost")
        car.cyl(h, "y", (x, 5.62, z), 0.165, 0.34, P.heat(), None, n=12)
    # Air scoop on the roof, right of the walkway
    b = car.stage(0.76, 0.92, (0, 0.8, 0))
    hood = P.iron("#7c2f1c", 0.35)
    y = L.ROOF
    car.box(b, -2.2, y, -2.75, -1.62, y + 0.42, -1.25, hood)
    car.box(b, -2.24, y + 0.42, -2.8, -1.58, y + 0.47, -1.1, hood)
    car.box(b, -2.12, y + 0.06, -1.25, -1.70, y + 0.40, -1.2, IRON, mats={"front": P.grille("#26282a", 3, open_=False, frame=1)})
    for z in (-2.5, -1.95, -1.4):
        car.cbox(b, -1.91, y + 0.49, z, 0.6, 0.03, 0.05, BARE)
    b = car.stage(0.90, 0.98, (0, 0.3, 0))
    T_lamp = car.drive("ready", b, type="glow", group="power")
    car.cbox(T_lamp, 0.27, 3.60, -1.9, 0.03, 0.06, 0.06, P.lens("#4be06a", "#d8ffe0", 0.3), density=6)
    car.box(b, 0.0, 3.46, -2.1, 0.25, 3.78, -1.5, P.iron("#2a2d2a", 0.3), mats={"left": P.label("CHARGE", bg="#2a2d2a")})
    return car


def _perforated():
    base = P.iron("#3a3937", 0.25)

    def paint(w, h, face, rng):
        img = base(w, h, face, rng)
        yy, xx = np.mgrid[0:h, 0:w]
        img[((yy + 3 * ((xx // 3) % 2)) % 6 < 3) & (xx % 3 != 0), 3] = 0
        return img
    return paint


def floodlights():
    """A tube frame over the cab with four caged floodlights."""
    car = Up("up/floodlights", "0/mount_floodlights", 503)
    y = L.ROOF
    tube = P.iron("#33342f", 0.45)
    b = car.stage(0.02, 0.2, (0, 0.6, 0))
    for s in (-1, 1):
        car.cbox(b, s * 1.82, y + 0.03, 6.8, 0.26, 0.06, 0.44, RUSTY)
        bolts(car, b, [(s * 1.82 + dx, y + 0.08, 6.8 + dz) for dx in (-0.08, 0.08) for dz in (-0.16, 0.16)])
        car.box(b, s * 1.79, y, 6.76, s * 1.86, y + 0.74, 6.84, tube)
        car.strut(b, (s * 1.82, y + 0.62, 6.76), (s * 1.82, y + 0.05, 6.2), 0.05, tube)
        car.box(b, s * 0.03, y, 6.77, s * -0.03, y + 0.7, 6.83, tube)
    b = car.stage(0.18, 0.36, (0, 0.6, 0))
    for h in (0.10, 0.72):
        car.box(b, -1.9, y + h - 0.035, 6.765, 1.9, y + h + 0.035, 6.835, tube)
    lens = P.disc(P.lens("#bcd6ff", "#ffffff", 0.45))
    for i, x in enumerate((1.5, 0.5, -0.5, -1.5)):
        b = car.stage(0.36 + 0.12 * i, 0.50 + 0.12 * i, (0, 0.5, 0.7))
        dx = (0.22, 0.05, -0.05, -0.22)[i]
        yaw = np.degrees(np.arctan2(dx, 1))
        c = (x, 5.0, 6.86)
        kw = dict(rot=(5.5, yaw, 0), pivot=c)
        car.cbox(b, x, 5.0, 6.90, 0.46, 0.46, 0.16, P.iron("#2b2d2b", 0.3), **kw)
        car.cbox(b, x, 5.0, 6.74, 0.34, 0.34, 0.18, P.iron("#2b2d2b", 0.3), mats={"back": P.grille("#2b2d2b", 3, open_=False)}, **kw)
        car.cbox(b, x, 5.0, 6.62, 0.2, 0.2, 0.08, DARK, **kw)
        car.cbox(b, x, 5.25, 6.94, 0.5, 0.03, 0.26, tube, **kw)
        g = car.drive(f"flood{i}", b, type="glow", group="headlights")
        car.cbox(g, x, 5.0, 6.985, 0.42, 0.42, 0, lens, faces=("front",), density=5, **kw)
        for d in (-0.12, 0.0, 0.12):
            car.cbox(b, x + d, 5.0, 7.03, 0.02, 0.46, 0.02, BARE, share="guard", **kw)
        for d in (-0.12, 0.12):
            car.cbox(b, x, 5.0 + d, 7.03, 0.46, 0.02, 0.02, BARE, share="guard2", **kw)
        car.cbox(b, x, 4.74, 6.84, 0.08, 0.1, 0.08, BARE)
    b = car.stage(0.86, 0.97, (0, 0.3, 0))
    for a, e in ((1.5, 0.5), (0.5, -0.5), (-0.5, -1.5)):
        car.cable(b, (a, 5.28, 6.72), (e, 5.28, 6.72), 0.09, 0.016, CABLE, n=4)
    car.cable(b, (-1.5, 5.26, 6.72), (-1.95, y + 0.02, 6.3), 0.05, 0.02, CABLE, n=4)
    car.box(b, -2.12, y, 5.95, -1.8, y + 0.2, 6.35, P.iron("#4b4f46", 0.4), mats={"top": P.label("24 V", bg="#4b4f46")})
    return car


# ---------------------------------------------------------------------- workshop

def cooling():
    """A radiator pack from a power plant, laid flat over the roof, with two large fans."""
    car = Up("up/cooling", "1/mount_cooling", 504)
    y = L.ROOF
    blue = P.iron("#3f5b66", 0.4)
    b = car.stage(0.02, 0.16, (0, 0.6, 0))
    for x in (-1.45, 1.45):
        car.box(b, x - 0.08, y, 1.0, x + 0.08, y + 0.1, 4.0, RUSTY)
    for z in (1.15, 2.5, 3.85):
        car.box(b, -1.55, y + 0.04, z - 0.06, 1.55, y + 0.1, z + 0.06, RUSTY)
        bolts(car, b, [(s * 1.45, y + 0.12, z) for s in (-1, 1)])
    b = car.stage(0.16, 0.36, (0, 0.8, 0))
    fins = P.grille("#59615f", 2, bars="v", open_=False, frame=0)
    car.box(b, -1.5, y + 0.1, 1.06, 1.5, y + 0.42, 3.94, fins, mats={"top": P.rubber("#0a0b0b")}, faces=but("bottom"))
    for z in (1.06, 3.94):
        car.box(b, -1.58, y + 0.08, z - 0.04, 1.58, y + 0.46, z + 0.04, blue)
    for x in (-1.54, 0, 1.54):
        car.box(b, x - 0.05, y + 0.08, 1.02, x + 0.05, y + 0.47, 3.98, blue)
    for i, x in enumerate((0.77, -0.77)):
        b = car.stage(0.36 + 0.14 * i, 0.52 + 0.14 * i, (0, 0.8, 0))
        car.cyl(b, "y", (x, y + 0.45, 2.5), 0.71, 0.18, blue, None, n=18)
        car.cbox(b, x, y + 0.425, 2.5, 1.38, 0.0, 1.38, P.disc(P.rubber("#070808")), faces=("top",))
        T.fan(car, f"cooler{i}", "y", (x, y + 0.47, 2.5), 0.64, key="rpm", rate=(1050, -1050)[i], blades=7, faces=("top",), parent=b)
        car.cyl(b, "y", (x, y + 0.49, 2.5), 0.13, 0.08, BARE, P.disc(P.bare("#8f8b80", 0.2)), n=8, caps=(True, False))
        car.cbox(b, x, y + 0.535, 2.5, 1.42, 0.0, 1.42, P.disc(_rings()), faces=("top",), density=3)
        for k in range(3):
            car.cbox(b, x, y + 0.53, 2.5, 1.4, 0.02, 0.03, IRON, rot=(0, 60 * k, 0))
        for z in (1.45, 3.55):
            car.box(b, x - 0.62, y + 0.42, z - 0.28, x + 0.62, y + 0.44, z + 0.28, P.grille("#4b5a5c", 3, open_=False), faces=("top",))
    b = car.stage(0.66, 0.82, (0.6, 0.3, 0))
    pipe = P.copper()
    for z in (1.35, 1.65):
        car.pipe(b, [(1.5, y + 0.25, z), (2.28, y + 0.25, z), (2.28, y + 0.06, z), (2.62, y + 0.06, z), (2.62, 3.62, z)], 0.055, pipe, joint=P.brass())
        car.cbox(b, 2.55, 3.95, z, 0.14, 0.05, 0.16, IRON)
    car.box(b, 2.5, 3.5, 1.25, 2.7, 3.68, 1.75, P.brass())
    car.pipe(b, [(-1.5, y + 0.2, 3.5), (-1.95, y + 0.2, 3.5), (-1.95, y + 0.2, 2.2)], 0.05, pipe, joint=P.brass())
    b = car.stage(0.82, 0.96, (-0.5, 0.4, 0))
    car.cyl(b, "z", (-1.95, y + 0.22, 1.55), 0.2, 1.1, P.iron("#2d6f94", 0.35), P.disc(P.iron("#2d6f94", 0.3)), n=12)
    for z in (1.2, 1.9):
        car.cbox(b, -1.95, y + 0.2, z, 0.44, 0.44, 0.05, RUSTY)
    g = car.drive("coolant", b, type="glow", group="power")
    car.cbox(g, -1.75, y + 0.24, 1.55, 0.02, 0.10, 0.4, P.lens("#49c4d8", "#d8fbff", 0.35), faces=("left", "top"), density=4)
    return car


def _rings():
    base = P.iron("#77766f", 0.25)

    def paint(w, h, face, rng):
        img = base(w, h, face, rng)
        r, _ = P.polar(w, h)
        img[((r * w / 2) % 4.5 >= 1.1) & (r < 0.96), 3] = 0
        return img
    return paint


def booster():
    """Two rocket bottles on a sled: loud, short and a bad idea."""
    car = Up("up/booster", "1/mount_booster", 505)
    y = L.ROOF
    b = car.stage(0.02, 0.18, (0, 0.6, 0))
    for x in (-0.78, 0.78):
        car.box(b, x - 0.07, y, -4.7, x + 0.07, y + 0.12, -2.5, RUSTY)
    for z in (-4.4, -3.6, -2.8):
        car.box(b, -0.9, y + 0.05, z - 0.07, 0.9, y + 0.14, z + 0.07, IRON)
    car.box(b, -0.9, y + 0.02, -4.75, 0.9, y + 0.1, -4.6, HAZ)
    skin = Mat.painted("#8c2e1b", wear=0.4, under="#4a2a1a")
    for i, x in enumerate((0.45, -0.45)):
        b = car.stage(0.18 + 0.16 * i, 0.36 + 0.16 * i, (0, 1.0, 0.3))
        c = y + 0.36
        car.cyl(b, "z", (x, c, -3.45), 0.29, 1.5, skin, None, n=14)
        car.cyl(b, "z", (x, c, -2.66), 0.25, 0.1, skin, None, n=14)
        car.cyl(b, "z", (x, c, -2.58), 0.18, 0.1, skin, P.disc(skin), n=12, caps=(True, False))
        car.cyl(b, "z", (x, c, -4.24), 0.24, 0.1, P.iron("#4b4742", 0.4), None, n=14)
        for z in (-2.95, -3.95):
            car.cyl(b, "z", (x, c, z), 0.305, 0.09, P.bare("#7f7b72", 0.3), None, n=14)
        sg = 1 if x > 0 else -1
        T.sign(car, "left" if sg > 0 else "right", x + sg * 0.285, -3.45, c, 0.78, "DANGER|OXIDIZER", bg="#c9b98a", fg="#5b1a12", bone=b)
        # Nozzle: bell in rings that widen, glowing throat
        for k, (r, z) in enumerate(((0.13, -4.33), (0.16, -4.42), (0.20, -4.52), (0.24, -4.62))):
            car.cyl(b, "z", (x, c, z), r, 0.11, P.iron("#4a3c33", 0.6) if k % 2 else P.bare("#6b625a", 0.4), P.disc(P.rubber("#050505")) if k == 3 else None, n=14, caps=(False, True))
        h = car.drive(f"nozzle{i}", b, type="glow", group="0/boost")
        car.cyl(h, "z", (x, c, -4.63), 0.205, 0.13, P.heat(), P.disc(P.lens("#ff7a1c", "#fff2c4", 0.12)), n=14, caps=(False, True))
    b = car.stage(0.52, 0.70, (0, 0.6, 0))
    for x in (-0.45, 0.45):
        car.pipe(b, [(x, y + 0.6, -2.7), (x, y + 0.70, -2.9), (0, y + 0.70, -2.9)], 0.04, P.copper(), joint=P.brass())
        car.pipe(b, [(x, y + 0.6, -4.2), (0, y + 0.55, -4.0)], 0.035, P.copper())
    car.cyl(b, "y", (0, y + 0.42, -2.9), 0.09, 0.5, P.brass(), None, n=8)
    v = car.drive("valve", b, (0, y + 0.76, -2.9), type="aim", key="0/boost", axis="y", sign=140)
    car.cbox(v, 0, y + 0.76, -2.9, 0.34, 0.0, 0.34, P.disc(P.wheel_face("#a5281a", 4)), faces=("top", "bottom"), density=3)
    car.cyl(b, "y", (0, y + 0.72, -2.9), 0.02, 0.1, BARE, None, n=6)
    b = car.stage(0.70, 0.86, (0, 0.6, 0))
    car.box(b, -0.16, y + 0.1, -4.35, 0.16, y + 0.5, -3.35, P.iron("#3b3f3c", 0.4), mats={"top": P.label("PUMP", bg="#3b3f3c")})
    T.dial(car, "booster", 0, y + 0.53, -3.6, 0.10, "front", P.gauge("BAR"), "boost_ready", parent=b)
    car.box(b, -0.13, y + 0.42, -3.63, 0.13, y + 0.66, -3.59, IRON)
    b = car.stage(0.86, 0.97, (0, 0.4, 0))
    for s in (-1, 1):
        car.strut(b, (s * 0.84, y + 0.06, -4.55), (s * 0.84, y + 0.62, -4.2), 0.05, IRON)
        car.strut(b, (s * 0.84, y + 0.06, -2.65), (s * 0.84, y + 0.62, -3.0), 0.05, IRON)
        car.box(b, s * 0.81, y + 0.58, -4.25, s * 0.87, y + 0.64, -2.95, IRON)
        car.cable(b, (s * 0.84, y + 0.6, -2.95), (s * 1.3, y + 0.03, -2.2), 0.05, 0.022, CABLE, n=4)
    g = car.drive("armed", b, type="glow", group="boost_ready")
    car.cbox(g, 0, y + 0.55, -4.25, 0.1, 0.1, 0.1, P.lens("#4be06a", "#d8ffe0", 0.3), density=5)
    return car


def fueltank():
    """A drum from a road tanker slung beside the frame."""
    car = Up("up/fueltank", "1/mount_fueltank", 506)
    x, y, z0, z1 = 2.52, 0.70, 2.42, 5.18
    zc = (z0 + z1) / 2
    b = car.stage(0.02, 0.2, (0.6, 0, 0))
    for z in (2.85, 3.8, 4.75):
        car.box(b, 1.98, 0.86, z - 0.06, 2.62, 1.2, z + 0.06, RUSTY)
        car.box(b, 2.02, 0.2, z - 0.06, 2.92, 0.28, z + 0.06, RUSTY)
        car.box(b, 2.02, 0.2, z - 0.06, 2.12, 1.2, z + 0.06, RUSTY)
    b = car.stage(0.2, 0.44, (0.9, 0, 0))
    skin = Mat.painted("#6f6a5a", wear=0.45, under="#5b301b")
    car.cyl(b, "z", (x, y, zc), 0.42, z1 - z0 - 0.24, skin, None, n=18)
    for z, s in ((z0 + 0.08, -1), (z1 - 0.08, 1)):
        car.cyl(b, "z", (x, y, z), 0.37, 0.12, skin, P.disc(skin), n=18, caps=(s > 0, s < 0))
    T.sign(car, "left", x + 0.415, zc, y, 1.25, "DIESEL|2000 L", bg="#8a6a1c", fg="#17130c", bone=b)
    b = car.stage(0.44, 0.6, (0.6, 0.3, 0))
    for z in (2.85, 3.8 - 0.62, 3.8 + 0.62, 4.75):
        car.cyl(b, "z", (x, y, z), 0.435, 0.07, P.bare("#76736a", 0.4), None, n=18)
        car.cbox(b, x + 0.06, y + 0.46, z, 0.16, 0.06, 0.11, BARE)
    b = car.stage(0.6, 0.76, (0, 0.5, 0))
    car.cyl(b, "y", (x, y + 0.46, 4.45), 0.10, 0.14, P.iron("#a5281a", 0.25), P.disc(P.label("+", bg="#a5281a", fg="#e8dcc0")), n=10, caps=(True, False))
    hose = Mat.vents("#5c5c56", 2)
    for z, e in ((2.62, 2.05), (2.98, 2.05)):
        car.pipe(b, [(x, y + 0.40, z), (x, y + 0.62, z), (2.58, y + 0.62, z - 0.02), (2.58, 1.72, z - 0.02)], 0.045, hose, joint=P.brass())
        car.cbox(b, 2.55, 1.76, z - 0.02, 0.14, 0.1, 0.16, P.brass())
    b = car.stage(0.76, 0.88, (0.5, 0, 0))  # sight glass with the real fuel level
    car.box(b, x + 0.30, y - 0.34, 2.60, x + 0.46, y + 0.34, 2.72, IRON)
    car.box(b, x + 0.46, y - 0.30, 2.63, x + 0.47, y + 0.30, 2.69, P.rubber("#0c0c0a"), faces=("left",))
    g = car.drive("level", b, (x + 0.47, y - 0.30, 2.66), type="scale", key="fuel", axis="y")
    car.box(g, x + 0.47, y - 0.30, 2.635, x + 0.476, y + 0.30, 2.685, P.lens("#e0a43a", "#ffe9b8", 0.8), faces=("left",), density=4)
    b = car.stage(0.88, 0.97, (0.5, 0, 0))
    for z in (2.38, 5.22):
        car.box(b, 2.08, 0.24, z - 0.02, 2.94, 1.14, z + 0.02, P.bars("#4a4845", 5), faces=("front", "back"))
    car.box(b, 2.06, 0.13, 2.36, 2.96, 0.2, 5.24, P.iron("#4a4845", 0.5))
    car.box(b, 2.93, 0.2, 2.36, 2.97, 0.42, 5.24, HAZ)
    return car


# ---------------------------------------------------------------------- the whole train

def _side_plate(car, b, side, z0, z1, y0, y1, x, lean, mat, edge=None, t=0.05, pins=True):
    """A plate along the hull. lean: degrees the lower edge stands out (in when negative)."""
    name = "left" if side > 0 else "right"
    c = (side * x, (y0 + y1) / 2, (z0 + z1) / 2)
    rot = (0, 0, side * lean)
    car.cbox(b, *c, t, y1 - y0, z1 - z0, edge or P.iron("#4a4a45", 0.6), mats={name: mat}, rot=rot, pivot=c)
    if pins:
        n = max(2, round((z1 - z0) / 0.55))
        for i in range(n):
            z = z0 + 0.09 + (z1 - z0 - 0.18) * i / (n - 1)
            for y in (y0 + 0.07, y1 - 0.07):
                car.cbox(b, c[0] + side * (t / 2 + 0.012), y, z, 0.03, 0.05, 0.05, BARE, rot=rot, pivot=c, share="pin")
    return c, rot


SKINS = (
    lambda i: Mat.painted(("#565952", "#5e564a", "#4c5355", "#635f53")[i % 4], wear=0.5, under="#5b301b", rivets=8),
    lambda i: P.treadplate(("#62605a", "#57564f")[i % 2], 0.5),
    lambda i: P.grille("#6a5a4c", 5, bars="v", open_=False, frame=0),
    lambda i: P.iron(("#6b4a2f", "#51564a")[i % 2], 0.85),
)
WORDS = {0: ("NO BRAKES", "MOVE"), 1: ("KEEP|ROLLING", "NOT|TODAY"), 2: ("STILL|ALIVE", "4 SOULS"), 3: ("COME|CLOSER", "GO HOME")}


def armor(c):
    """Shoulder plates below the windows, skirts under them, slabs between the windows, and signs from the roadside."""
    car = Up(f"up/armor_{c}", "2/mount_armor", 510 + c)
    rng = np.random.default_rng(60 + c)
    door = L.LOCO_DOOR if c == 0 else L.DOOR
    jobs = []
    for side in (1, -1):
        lim = [(-7.9, door[0] - 0.3), (door[1] + 0.3, 7.9)]
        if side < 0:
            lim[0] = (-6.25, lim[0][1])  # the ladder stays free
        for a, e in lim:
            for z0, z1 in T.split(a, e, 2.35):
                jobs.append((side, z0 + 0.03, z1 - 0.03))
    rng.shuffle(jobs)
    n = len(jobs)
    sign_at = {1: ("STOP", "#8a1f18", "#d9d2bd", "octagon"), 3: ("DEAD|END", "#b98a1e", "#17130c", "rect"), 5: ("SPEED|LIMIT|55", "#b8b4a4", "#17130c", "rect")}
    for i, (side, z0, z1) in enumerate(jobs):
        z0, z1 = float(z0), float(z1)
        name = "left" if side > 0 else "right"
        a = 0.03 + 0.62 * i / n
        b = car.stage(round(a, 3), round(a + 0.12, 3), (side * 0.8, 0, 0))
        skin = SKINS[(i + c) % 4 if rng.random() < 0.75 else 0](i)
        _side_plate(car, b, side, z0, z1, 1.36, 2.26, 2.665, 9, skin)
        for z in (z0 + 0.2, z1 - 0.2):  # stand-offs
            car.box(b, side * 2.5, 2.10, z - 0.05, side * 2.6, 2.2, z + 0.05, RUSTY)
            car.box(b, side * 2.5, 1.36, z - 0.05, side * 2.71, 1.44, z + 0.05, RUSTY)
        if i in sign_at:  # a road sign welded over the joint
            t, bg, fg, shape = sign_at[i]
            z, w = (z0 + z1) / 2 + rng.uniform(-0.3, 0.3), 0.8 if shape == "octagon" or t.startswith("DEAD") else 0.66
            turn = 45 if t.startswith("DEAD") else float(rng.uniform(-9, 9))
            h = w if w == 0.8 else 0.84
            car.cbox(b, side * 2.745, 1.82, z, 0.02, h * 0.92 if turn == 45 else h, w * 0.92 if turn == 45 else w, BARE, mats={name: roadsign(t, bg, fg, shape)}, faces=(name,), rot=(turn, 0, 0))
        if c == 1 and side > 0 and z1 > 2.2 and z0 < 5.4:
            continue  # the saddle tank hangs here
        a = 0.45 + 0.4 * i / n
        b = car.stage(round(a, 3), round(a + 0.12, 3), (side * 0.6, -0.4, 0))
        skirt = Mat.hazard(width=8, wear=0.62) if i % 5 == 2 else SKINS[(i + 1) % 2 * 3](i + 1)
        _side_plate(car, b, side, z0 + 0.02, z1 - 0.02, 0.74, 1.33, 2.66, -15, skirt)
        for z in (z0 + 0.3, z1 - 0.3):
            car.strut(b, (side * 2.4, 0.98, z), (side * 2.6, 0.86, z), 0.05, RUSTY)
    # Slabs between the windows, held by straps
    spans = [(2.85, 3.55), (-3.55, -2.85)] if c else [(-3.35, -1.65), (0.1, 3.0)]
    for side in (1, -1):
        name = "left" if side > 0 else "right"
        for i, (z0, z1) in enumerate(spans):
            if c == 0 and i == 1 and side > 0:
                continue  # the engine room's number stays readable
            b = car.stage(0.70 + 0.05 * i, 0.82 + 0.05 * i, (side * 0.7, 0.2, 0))
            _side_plate(car, b, side, z0, z1, 2.38, 3.36, 2.60, float(rng.uniform(-2, 2)), SKINS[(i + side + c) % 4](i))
            for z in (z0 + 0.12, z1 - 0.12):
                car.box(b, side * 2.5, 2.3, z - 0.03, side * 2.645, 3.44, z + 0.03, RUSTY)
        # One big plate at an end with the crew's own words
        z0, z1 = ((5.2, 7.7), (-7.7, -5.2))[side < 0] if c else ((6.55, 7.85), (4.85, 5.15))[side < 0]
        if side < 0 and c:
            z0, z1 = 5.2, 7.7
        if z1 - z0 < 1:
            continue
        b = car.stage(0.84, 0.95, (side * 0.8, 0, 0))
        words = WORDS[c][side < 0]
        m = spray(words, fg=("#d9d2bd", "#b8482c")[(c + (side < 0)) % 2], scale=2 if max(map(len, words.split("|"))) > 6 or z1 - z0 < 2 else 3) if c else SKINS[0](2)
        _side_plate(car, b, side, z0, z1, 2.42, 3.92, 2.60, 1.5, m)
        for z in (z0 + 0.25, z1 - 0.25):
            car.box(b, side * 2.5, 2.5, z - 0.05, side * 2.58, 3.85, z + 0.05, RUSTY)
    # Spikes along the roof edge against climbers: the outline that tells the fortress from the wreck
    steel, tip = P.iron("#54524b", 0.5), P.bare("#a19c90", 0.25)
    for side in (1, -1):
        runs = [(-7.7, -5.3), (-5.1, -2.7), (-2.5, -0.2), (0.0, 2.4), (2.6, 5.0), (5.2, 7.6)][side < 0:]  # the ladder's head stays free
        for i, (z0, z1) in enumerate(runs):
            a = 0.66 + 0.045 * i
            b = car.stage(round(a, 3), round(a + 0.09, 3), (side * 0.5, 0.5, 0))
            car.box(b, side * 2.50, 4.36, z0, side * 2.60, 4.46, z1, steel)
            n = 6
            for k in range(n):
                z = z0 + 0.2 + (z1 - z0 - 0.4) * k / (n - 1)
                size = (0.46, 0.33, 0.4)[(k + i) % 3] * float(rng.uniform(0.9, 1.1))
                out, up = side * 0.72 * size, 0.70 * size
                skew = float(rng.uniform(-0.04, 0.04))
                p, q, r = (side * 2.56, 4.42, z), (side * 2.56 + out * 0.62, 4.42 + up * 0.62, z + skew * 0.6), (side * 2.56 + out, 4.42 + up, z + skew)
                car.strut(b, p, q, 0.075, steel)
                car.strut(b, q, r, 0.042, tip)
    return car


def bars_(c):
    """Welded cages over the side windows."""
    car = Up(f"up/windows_{c}", "2/mount_windows", 520 + c)
    frame, bar = P.iron("#3f403c", 0.55), P.bare("#77736a", 0.45)
    spans = L.LOCO_WINDOWS if c == 0 else L.WINDOWS
    n = len(spans) * 2
    for i, (side, (a, e)) in enumerate([(s, w) for w in spans for s in (1, -1)]):
        name = "left" if side > 0 else "right"
        f0 = 0.03 + 0.72 * i / n
        b = car.stage(round(f0, 3), round(f0 + 0.12, 3), (side * 0.7, 0, 0))
        x = side * 2.70
        y0, y1, z0, z1 = L.SILL - 0.05, L.HEAD + 0.02, a - 0.08, e + 0.08
        for q in ((y0 - 0.05, y0 + 0.02, z0 - 0.05, z1 + 0.05), (y1 - 0.02, y1 + 0.05, z0 - 0.05, z1 + 0.05), (y0, y1, z0 - 0.05, z0 + 0.02), (y0, y1, z1 - 0.02, z1 + 0.05)):
            car.box(b, x - 0.03, q[0], q[2], x + 0.03, q[1], q[3], frame)
        k = max(4, round((e - a) / 0.24))
        for j in range(1, k):
            z = z0 + (z1 - z0) * j / k
            car.box(b, x - 0.018, y0, z - 0.018, x + 0.018, y1, z + 0.018, bar, faces=("left", "right", "front", "back"))
        f1 = 0.18 + 0.72 * i / n
        b = car.stage(round(f1, 3), round(f1 + 0.1, 3), (side * 0.5, 0, 0))
        for y in ((y0 * 2 + y1) / 3, (y0 + y1 * 2) / 3):
            car.box(b, x + side * 0.02, y - 0.03, z0 - 0.02, x + side * 0.05, y + 0.03, z1 + 0.02, frame)
        for y in (y0 + 0.06, y1 - 0.02):
            for z in (z0 - 0.02, z1 + 0.02):
                car.box(b, side * 2.5, y - 0.04, z - 0.04, x, y + 0.04, z + 0.04, RUSTY)
        if (i + c) % 3 == 0:  # a sheet over the lower half
            car.box(b, x + side * 0.055, y0 - 0.02, z0 + 0.02, x + side * 0.075, y0 + 0.40, z1 - 0.02, IRON, mats={name: SKINS[(i + c) % 4](i)})
    return car


def storage():
    """Shelving that fills the bare wall of the crew carriage."""
    car = Up("up/storage", "2/mount_storage", 508)
    x0, x1, z0, z1 = -2.18, -1.47, 4.62, 6.58
    post, wood = P.iron("#4a4f45", 0.4), Mat.wood("#6b5138", planks=4)
    b = car.stage(0.02, 0.2, (0.5, 0, 0))
    for x in (x0 + 0.03, x1 - 0.03):
        for z in (z0 + 0.03, (z0 + z1) / 2, z1 - 0.03):
            car.cbox(b, x, 2.12, z, 0.06, 1.74, 0.06, post)
    for z in (z0 + 0.03, z1 - 0.03):
        car.strut(b, (x0 + 0.05, 1.35, z), (x1 - 0.05, 2.9, z), 0.03, post)
    ys = (1.30, 1.86, 2.42, 2.96)
    for i, y in enumerate(ys):
        b = car.stage(0.2 + 0.07 * i, 0.32 + 0.07 * i, (0.7, 0, 0))
        car.box(b, x0, y, z0, x1, y + 0.04, z1, wood)
        car.box(b, x1 - 0.02, y - 0.03, z0, x1, y + 0.05, z1, post)
    b = car.stage(0.50, 0.62, (0.8, 0, 0))
    T.crate(car, -2.12, 1.34, 4.72, -1.55, 1.80, 5.50, "#5d4a33", "FOOD", bone=b)
    T.crate(car, -2.10, 1.34, 5.66, -1.55, 1.78, 6.46, "#4f5442", "MEDICAL", bone=b)
    b = car.stage(0.60, 0.72, (0.8, 0, 0))
    for i, z in enumerate((4.85, 5.12)):
        T.jerrycan(car, -1.86, 1.90, z, ("#5d2a1c", "#4b5038")[i], bone=b)
    T.ammo_box(car, -1.8, 1.90, 5.86, 0.2, 0.26, 0.42, bone=b)
    T.ammo_box(car, -1.8, 2.20, 5.86, 0.2, 0.18, 0.38, bone=b)
    T.toolbox(car, -1.8, 1.90, 6.3, 0.42, bone=b)
    b = car.stage(0.70, 0.82, (0.8, 0, 0))
    cols = ("#8a3322", "#4d6a4e", "#a88a3a", "#54606a")
    for i in range(10):
        z = 4.76 + 0.115 * (i % 5) * 1.35
        x = -1.68 - 0.2 * (i // 5)
        car.cyl(b, "y", (x, 2.46 + 0.10, z), 0.065, 0.2, Mat.flat(cols[(i * 3) % 4], 0.1), P.disc(P.bare("#9a968c", 0.1)), n=8, caps=(True, False), share=f"tin{(i * 3) % 4}")
    car.cbox(b, -1.83, 2.46 + 0.17, 5.95, 0.5, 0.34, 0.5, P.cardboard(), mats={"left": P.label("WATER", bg="#7b5d3d", fg="#1c1712", base=P.cardboard())})
    for z in (6.29, 6.42):
        car.cyl(b, "y", (-1.64, 2.61, z), 0.045, 0.3, Mat.flat("#38555a", 0.1), P.disc(P.brass()), n=6, caps=(True, False))
    b = car.stage(0.80, 0.90, (0.4, 0.4, 0))
    for i, (z, l, col) in enumerate(((5.0, 0.62, "#5c5a3a"), (5.72, 0.62, "#6b3a2c"), (6.3, 0.4, "#4a5560"))):
        car.cyl(b, "z", (-1.83, 3.14, z), 0.14, l, Mat.cloth(col, 0.4), P.disc(Mat.cloth(col, 0.6)), n=10)
        car.cbox(b, -1.83, 3.14, z, 0.29, 0.29, 0.03, RUBBER)
    b = car.stage(0.88, 0.97, (0.3, 0, 0))
    net = Mat.grate("#7b6f4c", 5)
    car.box(b, x1 + 0.012, 1.36, z0 + 0.04, x1 + 0.012, 1.84, z1 - 0.04, net, faces=("left",))
    for z in (z0 + 0.03, (z0 + z1) / 2, z1 - 0.03):
        car.cbox(b, x1 + 0.02, 1.84, z, 0.05, 0.05, 0.07, BARE)
    T.sign(car, "left", x1 - 0.005, (z0 + z1) / 2, 2.935, 0.9, "TAKE ONE LOG IT", bg="#8f856a", fg="#2a2018", bone=b)
    return car


# ---------------------------------------------------------------------- rear carriage

def roofcage():
    """Roll cage over the front half of the roof: rails, arches, mesh, razor wire, a walkway."""
    car = Up("up/roofcage", "3/mount_roofcage", 511)
    y = L.ROOF
    tube = P.iron("#4b4a42", 0.55)
    zs = (0.6, 2.1, 3.6, 5.1, 7.4)
    for i, s in enumerate((1, -1)):
        b = car.stage(0.03 + 0.10 * i, 0.16 + 0.10 * i, (s * 0.4, 0.8, 0))
        for z in zs:
            car.cbox(b, s * 2.3, y + 0.5, z, 0.08, 1.0, 0.08, tube)
            car.cbox(b, s * 2.3, y + 0.04, z, 0.2, 0.05, 0.24, RUSTY)
        b = car.stage(0.23 + 0.08 * i, 0.36 + 0.08 * i, (s * 0.5, 0.3, 0))
        for h in (0.52, 0.98):
            for a, e in T.split(0.6, 7.4, 3.5):
                car.box(b, s * 2.27, y + h - 0.03, a, s * 2.33, y + h + 0.03, e, tube)
    for i, (z, top) in enumerate(((0.6, 6.85), (3.6, 6.85), (7.4, 6.85))):  # arches: head-high
        b = car.stage(0.40 + 0.07 * i, 0.53 + 0.07 * i, (0, 1.0, 0))
        for s in (-1, 1):
            car.strut(b, (s * 2.3, y + 1.0, z), (s * 2.1, 6.45, z), 0.075, tube)
            car.strut(b, (s * 2.1, 6.45, z), (s * 1.55, top, z), 0.075, tube)
        car.box(b, -1.56, top - 0.037, z - 0.037, 1.56, top + 0.037, z + 0.037, tube)
    b = car.stage(0.60, 0.72, (0, 1.0, 0))
    for x in (-1.55, 1.55):
        for a, e in T.split(0.6, 7.4, 3.5):
            car.box(b, x - 0.03, 6.82, a, x + 0.03, 6.88, e, tube)
    b = car.stage(0.68, 0.80, (0.4, 0.4, 0))
    wire = P.mesh("#7a786e", 6)
    for s in (-1, 1):
        for a, e in zip(zs, zs[1:]):
            car.box(b, s * 2.3, y + 0.06, a + 0.04, s * 2.3, y + 0.96, e - 0.04, wire, faces=("left", "right"))
        for z0, z1, m in ((2.2, 3.5, SKINS[0](1)), (5.2, 6.6, SKINS[1](1))) if s > 0 else ((0.7, 2.0, SKINS[3](1)), (3.7, 5.0, SKINS[0](2))):
            car.box(b, s * 2.34, y + 0.1, z0, s * 2.37, y + 0.78, z1, IRON, mats={"left" if s > 0 else "right": m})
    # Half the roof is closed with grating against what drops from above
    b = car.stage(0.78, 0.88, (0, 0.8, 0))
    for z0, z1 in ((3.64, 5.5), (5.54, 7.36)):
        car.box(b, -1.52, 6.86, z0, 1.52, 6.86, z1, P.mesh("#6a685e", 8), faces=("top", "bottom"))
    b = car.stage(0.86, 0.97, (0, 0.5, 0))
    for s in (-1, 1):
        for a, e in T.split(0.62, 7.38, 1.7):
            for turn in (0, 90):
                c = (s * 2.36, y + 1.17, (a + e) / 2)
                car.cbox(b, *c, 0.0, 0.32, e - a, razor(), faces=("left", "right"), rot=(0, 0, 45 + turn), share="razor", density=3)
        car.cyl(b, "y", (s * 2.3, y + 1.16, 0.6), 0.03, 0.36, BARE, None, n=6)
        car.cyl(b, "y", (s * 2.3, y + 1.16, 7.4), 0.03, 0.36, BARE, None, n=6)
    for a, e in T.split(0.7, 7.3, 2.2):
        for s in (-1, 1):
            car.box(b, s * 0.56, y + 0.03, a + 0.03, s * 1.5, y + 0.05, e - 0.03, Mat.grate("#5a594f", 4), faces=("top", "left", "right"))
    return car


def turret():
    """The mounted gun: twin barrels on a geared pedestal, shield, belt feed, a step for the gunner."""
    car = Up("up/turret", "3/mount_turret", 512, density=2.5)
    y, zc, py = L.ROOF + 0.12, -1.5, 5.55
    b = car.stage(0.02, 0.16, (0, 0.6, 0))
    car.cyl(b, "y", (0, y + 0.03, zc), 0.6, 0.06, P.iron("#3e403a", 0.4), P.disc(P.treadplate("#3e403a")), n=18, caps=(True, False))
    for i in range(24):  # teeth of the ring
        t = i / 24 * 2 * np.pi
        car.cbox(b, np.sin(t) * 0.62, y + 0.02, zc + np.cos(t) * 0.62, 0.07, 0.05, 0.05, BARE, rot=(0, np.degrees(t), 0), share="tooth")
    turn = car.bone("turn", pivot=(0, 0, zc))
    car.rig[turn] = dict(type="aim", key="3/turret_yaw", axis="y", sign=1)

    def stage(a, e, way, pivot=(0, 0, zc)):
        n = car.stage(a, e, way, pivot)
        car.m.bones[n].parent = turn
        return n
    b = stage(0.16, 0.32, (0, 0.8, 0))
    car.cyl(b, "y", (0, y + 0.11, zc), 0.46, 0.1, GUN, P.disc(P.iron("#3c3f3a", 0.4)), n=16, caps=(True, False))
    car.cyl(b, "y", (0, 5.0, zc), 0.17, 0.42, GUN, None, n=12)
    car.cyl(b, "y", (0, 4.9, zc), 0.22, 0.08, BARE, None, n=12)
    for s in (-1, 1):  # yoke
        car.box(b, s * 0.36, 5.16, zc - 0.14, s * 0.43, 5.68, zc + 0.16, GUN)
        car.cyl(b, "x", (s * 0.41, py, zc), 0.11, 0.1, BARE, P.disc(P.label("+", bg="#8b8578", fg="#24211f")), n=10, caps=(s > 0, s < 0))
        car.strut(b, (s * 0.15, 4.98, zc), (s * 0.39, 5.2, zc), 0.09, GUN)
    car.box(b, -0.43, 5.12, zc - 0.12, 0.43, 5.2, zc + 0.12, GUN)
    # The gunner's step turns with the gun
    car.strut(b, (0.2, y + 0.11, zc - 0.35), (0.2, 4.70, zc - 0.9), 0.05, IRON)
    car.strut(b, (-0.2, y + 0.11, zc - 0.35), (-0.2, 4.70, zc - 0.9), 0.05, IRON)
    car.box(b, -0.42, 4.67, zc - 1.55, 0.42, 4.72, zc - 0.82, IRON, mats={"top": P.treadplate("#4e4d47")})
    car.box(b, -0.42, 4.64, zc - 1.57, 0.42, 4.70, zc - 1.55, HAZ)
    pitch = car.bone("pitch", pivot=(0, py, zc), parent=turn)
    car.rig[pitch] = dict(type="aim", key="3/turret_pitch", axis="x", sign=-1)
    gun = car.bone("gun", pivot=(0, py, zc), parent=pitch)
    car.rig[gun] = dict(type="turret", part="gun")

    def piece(a, e, way, pivot=(0, py, zc)):
        n = car.stage(a, e, way, pivot)
        car.m.bones[n].parent = gun
        return n

    def part(name, parent, pivot):
        car.bone(name, pivot=pivot, parent=parent)
        car.rig[name] = dict(type="turret", part=name)
        return name
    # Receiver
    b = piece(0.32, 0.48, (0, 0.5, -0.5))
    car.box(b, -0.27, 5.42, zc - 0.55, 0.27, 5.66, zc + 0.42, GUN)
    car.box(b, -0.30, 5.38, zc - 0.10, 0.30, 5.46, zc + 0.30, BARE)
    car.box(b, -0.24, 5.44, zc - 0.62, 0.24, 5.62, zc - 0.55, DARK)
    for s in (-1, 1):
        car.box(b, s * 0.275, 5.48, zc - 0.45, s * 0.285, 5.60, zc + 0.3, P.grille("#33352f", 3, open_=False, frame=1), faces=("left" if s > 0 else "right",))
        # Spade grips with triggers
        car.box(b, s * 0.12, 5.50, zc - 0.86, s * 0.17, 5.55, zc - 0.62, BARE)
        car.cbox(b, s * 0.145, 5.52, zc - 0.86, 0.06, 0.26, 0.06, P.rubber("#241f1b"))
    car.cbox(b, 0, 5.53, zc - 0.74, 0.1, 0.05, 0.05, P.iron("#a5281a", 0.2))
    v = part("cover", b, (0, 5.66, zc + 0.34))
    car.box(v, -0.24, 5.66, zc - 0.42, 0.24, 5.73, zc + 0.34, P.iron("#474a43", 0.35))
    car.cbox(v, 0, 5.745, zc - 0.05, 0.12, 0.03, 0.5, BARE)
    car.cbox(v, 0, 5.75, zc - 0.38, 0.2, 0.04, 0.05, BARE)
    k = part("handle", b, (0.31, 5.58, zc + 0.05))
    car.cbox(k, 0.33, 5.58, zc + 0.05, 0.12, 0.04, 0.04, BARE)
    car.cbox(k, 0.38, 5.58, zc + 0.05, 0.05, 0.12, 0.06, P.rubber("#241f1b"))
    # Barrels in cooling jackets, with flash hiders
    for i, (s, nm) in enumerate(((1, "barrel_l"), (-1, "barrel_r"))):
        b = piece(0.48 + 0.10 * i, 0.60 + 0.10 * i, (0, 0, 0.9))
        x = s * 0.17
        car.box(b, x - 0.09, py - 0.09, zc + 0.42, x + 0.09, py + 0.09, zc + 0.56, BARE)
        k = part(nm, b, (x, py, zc + 0.9))
        car.cyl(k, "z", (x, py, zc + 1.14), 0.038, 1.4, P.bare("#55554f", 0.1), None, n=8)
        car.cyl(k, "z", (x, py, zc + 0.98), 0.082, 0.86, _perforated(), None, n=10, density=4)
        for z in (0.56, 1.42):
            car.cyl(k, "z", (x, py, zc + z), 0.09, 0.05, BARE, None, n=10)
        car.cyl(k, "z", (x, py, zc + 1.78), 0.06, 0.14, DARK, P.disc(P.rubber("#040404")), n=8, caps=(True, False), density=4)
        h = car.drive(f"heat{i}", k, type="glow", group="3/turret_heat")
        car.cyl(h, "z", (x, py, zc + 1.12), 0.048, 1.1, P.heat(), None, n=8, density=3)
    # Shield with a slot to aim through
    b = piece(0.68, 0.82, (0, 0.3, 0.8))
    z = zc + 0.52
    skin = Mat.painted("#4a4d42", wear=0.5, under="#5b301b", rivets=5)
    for q in ((-0.72, 5.20, -0.30, 6.02), (0.30, 5.20, 0.72, 6.02), (-0.30, 5.20, 0.30, 5.40), (-0.30, 5.68, -0.16, 6.02), (0.16, 5.68, 0.30, 6.02), (-0.16, 5.68, 0.16, 5.76)):
        car.box(b, q[0], q[1], z, q[2], q[3], z + 0.045, IRON, mats={"front": skin, "back": Mat.painted("#43463c", wear=0.4)})
    for s in (-1, 1):  # folded wings
        c = (s * 0.72, 5.61, z)
        car.box(b, s * 0.72, 5.24, z, s * 1.02, 5.98, z + 0.04, IRON, mats={"front": skin, "back": Mat.painted("#43463c", wear=0.4)}, rot=(0, s * 32, 0), pivot=c)
        car.strut(b, (s * 0.28, 5.52, zc + 0.3), (s * 0.55, 5.5, z), 0.05, BARE)
    T.sign(car, "front", z + 0.047, 0.51, 5.86, 0.34, "07", bg="#4a4d42", fg="#d9d2bd", bone=b)
    # Sight: ring and post
    car.cbox(b, 0, 5.86, zc + 0.30, 0.014, 0.18, 0.014, BARE)
    car.cbox(b, 0, 5.84, zc - 0.3, 0.2, 0.2, 0.0, _sight(), faces=("front", "back"), density=5)
    car.cbox(b, 0, 5.74, zc - 0.3, 0.03, 0.06, 0.03, BARE)
    # Drum and belt
    b = piece(0.80, 0.92, (-0.8, 0.2, 0))
    d = part("drum", b, (-0.58, 5.42, zc + 0.02))
    can = Mat.painted("#4a5136", wear=0.4)
    car.cyl(d, "x", (-0.58, 5.42, zc + 0.02), 0.24, 0.26, can, P.disc(P.wheel_face("#4a5136", 5, "#5d6444")), n=14)
    car.cbox(d, -0.58, 5.67, zc + 0.02, 0.12, 0.05, 0.2, BARE)
    q = part("belt", b, (-0.28, 5.58, zc + 0.02))
    brass = P.brass("#b08a3c")
    for i in range(7):
        t = i / 6
        px, qy = -0.30 - 0.26 * t, 5.60 + 0.10 * np.sin(t * np.pi) + 0.06 * t
        car.cbox(q, px, qy, zc + 0.02, 0.032, 0.032, 0.17, brass, share="round")
        car.cbox(q, px, qy, zc + 0.12, 0.02, 0.02, 0.05, P.bare("#8a5a3a", 0.1), share="tip")
    b = piece(0.92, 0.98, (0, 0.3, 0))
    g = car.drive("sightlamp", b, type="glow", group="power")
    car.cbox(g, 0.2, 5.70, zc - 0.5, 0.05, 0.05, 0.03, P.lens("#4be06a", "#d8ffe0", 0.3), density=6)
    return car


def _sight():
    def paint(w, h, face, rng):
        r, a = P.polar(w, h)
        yy, xx = np.mgrid[0:h, 0:w]
        on = (np.abs(r - 0.9) < 0.12) | (np.abs(r - 0.42) < 0.10) | ((np.abs(xx - w / 2 + 0.5) < 0.6) & (r > 0.42) & (r < 0.9)) | ((np.abs(yy - h / 2 + 0.5) < 0.6) & (r > 0.42) & (r < 0.9))
        return P.rgba(np.full((h, w, 3), 0.12), on.astype(float))
    return paint


# ---------------------------------------------------------------------- output

MODELS = {
    "locomotive": [plow, engine, floodlights, lambda: armor(0), lambda: bars_(0)],
    "engineering": [cooling, booster, fueltank, lambda: armor(1), lambda: bars_(1)],
    "living": [storage, lambda: armor(2), lambda: bars_(2)],
    "defensive": [roofcage, turret, lambda: armor(3), lambda: bars_(3)],
}


def shadow(id):
    """The carriage as something that casts shadows on what is mounted on it."""
    m = bake.Mesh(json.load(open(f"{bake.GEO}/{id}.geo.json")))
    rig = json.load(open(f"{bake.GEO}/{id}.rig.json"))
    tex = np.asarray(Image.open(f"{bake.TEX}/{id}.png").convert("RGBA"))[..., 3]
    clear = np.zeros(len(m.cubes))
    for i, (x, y, w, h) in enumerate(m.uv.astype(int)):
        clear[m.cube_of[i]] = max(clear[m.cube_of[i]], (tex[y:y + h, x:x + w] < 240).mean())
    return m, [clear[i] < 0.3 and np.sort(c[2] - c[1])[1] > 0.045 and rig.get(c[0], {}).get("type", "static") not in ("hull", "unless") and rig.get(c[0], {}).get("when") != "open" for i, c in enumerate(m.cubes)]


def main(carriages=None, only=None):
    rays = int(os.environ.get("TRAIN_RAYS", 72))
    for id in carriages or MODELS:
        ctx = [shadow(id)]
        for make in MODELS[id]:
            car = make()
            if only and not any(o in car.id for o in only):
                continue
            bake.finish(car, car.id, L.LIGHTS[id], ctx, rays)
