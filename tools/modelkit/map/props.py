"""Props of the map: furniture, consoles, lamps, wrecks. Built with the shared kit in units of 1/16 block; the front faces north (-Z).

A prop may span several blocks. blocks.py cuts it into one model per block, so lighting, culling and collision stay correct.
"""
import os
import sys
import zlib

import numpy as np

sys.path.insert(0, os.path.join(os.path.dirname(__file__), ".."))
from kit import Mat, Model
from kit.materials import grain, hexc, noise, rgba

STEEL, DARK, OLIVE, YELLOW = "#565c60", "#2b2e31", "#474c38", "#9a7a22"
GREEN, RED, AMBER, COLD = "#4fd06a", "#e23a24", "#ffab3d", "#bcd6ea"


class Sketch:
    """One prop being modelled. c() adds a cube; soft=True leaves it out of the collision shape."""

    def __init__(self, name, density, mode):
        self.m, self.mode, self.soft = Model(name, density=density, seed=0), mode, []
        self.root = self.m.bone("root")

    def c(self, origin, size, mat, soft=False, **kw):
        self.root.cube(origin, size, mat, **kw)
        self.soft.append(soft)
        return self

    def rod(self, x, y, z, r, length, mat, axis="y", soft=False, mats=None):
        """Eight-sided cylinder: two crossed boxes, one turned by 45 degrees. (x, y, z) is the centre of its low end."""
        w = r * 2 * 0.924
        k = r * 2 * 0.383
        for turned in (False, True):
            for a, b in ((w, k), (k, w)):
                size = {"y": (a, length, b), "x": (length, a, b), "z": (a, b, length)}[axis]
                o = {"y": (x - a / 2, y, z - b / 2), "x": (x, y - a / 2, z - b / 2), "z": (x - a / 2, y - b / 2, z)}[axis]
                rot = None
                if turned:
                    rot = {"y": (0, 45, 0), "x": (45, 0, 0), "z": (0, 0, 45)}[axis]
                piv = {"y": (x, y, z), "x": (x, y, z), "z": (x, y, z)}[axis]
                self.c(o, size, mat, soft or (turned and a < b), rot=rot, pivot=piv if turned else None, mats=mats)
        return self


def lit(on, color, strength=1.0):
    """A lamp or screen: glows when on, dull glass when off."""
    if on:
        return Mat.glow(color, core="#fff4d8" if color in (AMBER, COLD) else None, strength=strength, border=None)
    return Mat.flat(tuple(np.array(hexc(color)) * 0.22 + 0.05), 0.08)


def screen(color, seed=0, on=True):
    """A display with rows of text and a graph. Dark when off."""
    c = np.array(hexc(color))

    def paint(w, h, face, rng):
        img = np.zeros((h, w, 3)) + c * 0.10
        for y in range(1, h - 1, 2):
            x = 1
            while x < w - 2:
                l = int(rng.integers(1, 5))
                if rng.random() < 0.72:
                    img[y, x:min(x + l, w - 1)] = c * rng.uniform(0.45, 1.0)
                x += l + 1
        if not on:
            return rgba(np.zeros((h, w, 3)) + 0.055 + 0.02 * rng.random((h, w, 1)))
        return rgba(img), rgba(img, 1.0)
    return paint


def buttons(base="#33373a", colors=(GREEN, AMBER, RED), step=3, chance=0.6):
    def paint(w, h, face, rng):
        img = np.zeros((h, w, 3)) + hexc(base) * (0.9 + 0.2 * noise(w, h, 5, rng)[..., None])
        for y in range(1, h - 1, step):
            for x in range(1, w - 1, step):
                if rng.random() < chance:
                    img[y, x] = np.array(hexc(colors[int(rng.integers(len(colors)))])) * rng.uniform(0.35, 0.95)
                    if y + 1 < h:
                        img[y + 1, x] *= 0.5
        return rgba(img)
    return paint


def gauge(w, h, face, rng):
    yy, xx = np.mgrid[0:h, 0:w]
    d = np.hypot(xx - (w - 1) / 2, yy - (h - 1) / 2) / (min(w, h) / 2)
    img = np.where((d < 0.92)[..., None], np.array([0.72, 0.70, 0.60]), np.array([0.10, 0.10, 0.11])).astype(float)
    n = min(w, h) // 2
    for i in range(n):
        img[int((h - 1) / 2 - i * 0.6) % h, int((w - 1) / 2 + i * 0.7) % w] = (0.55, 0.08, 0.05)
    return rgba(img)


def wood(color="#5b4530", planks=6):
    return Mat.wood(color, planks=planks, wear=0.45)


def rubber(w, h, face, rng):
    img = np.zeros((h, w, 3)) + 0.085 + 0.05 * noise(w, h, 4, rng)[..., None]
    img[:, ::3] *= 0.7
    return rgba(img + grain(w, h, rng, 0.02)[..., None])


def burnt(color, amount=0.6):
    """Car body: paint, burnt and rusted through."""
    c = np.array(hexc(color))

    def paint(w, h, face, rng):
        n, r = noise(w, h, max(w, h) / 2 + 4, rng, 4), noise(w, h, 5, rng, 3)
        img = np.zeros((h, w, 3)) + c * (0.72 + 0.5 * n[..., None])
        rust = np.array(hexc("#5d3524")) * (0.6 + 0.8 * r[..., None])
        soot = np.array(hexc("#1c1a19")) * (0.7 + 0.7 * r[..., None])
        t = np.clip((n + 0.25 * r - (0.95 - amount * 0.55)) / 0.10, 0, 1)[..., None]
        img = img * (1 - t) + rust * t
        t = np.clip((noise(w, h, max(w, h) / 2 + 3, rng, 3) - (1.0 - amount * 0.55)) / 0.12, 0, 1)[..., None]
        img = img * (1 - t) + soot * t
        if h > 3:
            img[0] *= 1.22
            img[-1] *= 0.62
        if w > 3:
            img[:, 0] *= 1.08
            img[:, -1] *= 0.8
        return rgba(img + grain(w, h, rng, 0.02)[..., None])
    return paint


def smashed(w, h, face, rng):
    """A window with little glass left: jagged shards along the frame."""
    a = np.zeros((h, w))
    top, bot = rng.integers(0, max(2, h // 2), w), rng.integers(0, max(2, h // 2), w)
    yy = np.arange(h)[:, None]
    a[(yy < top[None]) | (yy >= h - bot[None])] = 1
    img = np.zeros((h, w, 3)) + np.array([0.36, 0.42, 0.42]) * (0.8 + 0.5 * rng.random((h, w, 1)))
    return rgba(img, a)


# ---- consoles and machines ----

def switch_console(s):
    on, bad = s.mode == "on", s.mode == "fault"
    s.c((2, 0, 3), (12, 1, 10), Mat.steel(DARK, 0.4))
    s.c((4, 1, 5), (8, 9, 6), Mat.painted("#50584a", 0.5, rivets=5))
    s.c((2, 10, 3), (12, 3, 10), Mat.painted("#50584a", 0.45, rivets=5), mats={"up": Mat.hazard(width=4)})
    s.c((6.5, 13, 5), (3, 1, 6), Mat.flat("#151515"))
    s.c((7.25, 12.5, 7.25), (1.5, 12, 1.5), Mat.steel("#7b8084", 0.2), soft=True, rot=(45 if on else -45, 0, 0), pivot=(8, 12.5, 8))
    s.c((6.75, 23, 6.75), (2.5, 3, 2.5), Mat.painted("#8c2a1c", 0.3), soft=True, rot=(45 if on else -45, 0, 0), pivot=(8, 12.5, 8))
    s.c((3, 13, 4), (2, 2, 2), lit(True, GREEN if on else RED) if not bad else lit(False, RED), soft=True)
    s.c((11, 13, 4), (2, 1.5, 2), lit(on, AMBER), soft=True)
    s.c((3.5, 10.5, 2.6), (3, 2, 0.4), gauge, soft=True)
    s.c((9.5, 10.5, 2.6), (3, 2, 0.4), gauge, soft=True)
    s.rod(8, 1, 12, 1, 9, Mat.steel("#3a3d40", 0.3), soft=True)


def gate_lever(s):
    on, bad = s.mode == "on", s.mode == "fault"
    s.c((3, 2, 12), (10, 13, 4), Mat.painted("#8c7022", 0.55, rivets=6))
    s.c((4, 3, 11.4), (8, 8, 0.8), Mat.steel(DARK, 0.3))
    s.c((7, 4, 11), (2, 6, 0.6), Mat.flat("#0d0d0d"), soft=True)
    s.c((7.25, 7, 3.5), (1.5, 1.5, 8), Mat.steel("#80858a", 0.2), soft=True, rot=(-45 if on else 45, 0, 0), pivot=(8, 7, 11.5))
    s.c((6.5, 6.5, 2), (3, 2.5, 2.5), Mat.painted("#8c2a1c", 0.3), soft=True, rot=(-45 if on else 45, 0, 0), pivot=(8, 7, 11.5))
    s.c((4, 12, 11), (2, 2, 1), lit(not bad and not on, RED), soft=True)
    s.c((10, 12, 11), (2, 2, 1), lit(on, GREEN), soft=True)
    s.rod(8, 15, 14, 1, 1, Mat.steel("#3a3d40", 0.3), soft=True)


def breaker_console(s):
    on, bad = s.mode == "on", s.mode == "fault"
    body = Mat.painted("#59625c", 0.5, rivets=8)
    s.c((0, 0, 6), (16, 31, 10), body)
    s.c((1, 2, 5), (14, 7, 1), Mat.vents("#4a524d", 3), soft=True)
    s.c((1, 10, 5.4), (14, 14, 0.6), Mat.steel("#26292b", 0.15), soft=True)
    for r in range(4):
        for k in range(5):
            up = on or (k + r * 3) % 4 == 0 and not bad
            s.c((1.9 + k * 2.6, 11 + r * 3.2, 4.4), (1.6, 2.2, 1.1), Mat.flat("#111213"), soft=True)
            s.c((2.2 + k * 2.6, 12 + r * 3.2 if up else 11.1 + r * 3.2, 3.8), (1, 1, 0.8), lit(on or (bad and k == 2), GREEN if on else RED), soft=True)
    s.c((2, 25, 5), (5, 4, 1), gauge, soft=True)
    s.c((9, 25, 5), (5, 4, 1), screen(GREEN if on else AMBER, on=on), soft=True)
    s.rod(4, 31, 11, 1.4, 1, Mat.steel("#3b3e41", 0.4), soft=True)
    s.rod(11, 31, 11, 1.4, 1, Mat.steel("#3b3e41", 0.4), soft=True)


def control_console(s):
    on, bad = s.mode == "on", s.mode == "fault"
    body = Mat.painted("#434b4d", 0.4, rivets=8)
    s.c((0, 0, 4), (32, 11, 12), body)
    s.c((0, 0, 3), (32, 2, 1), Mat.steel(DARK, 0.4))
    s.c((1, 11, 3), (30, 1.5, 9), Mat.steel("#30363a", 0.15), mats={"up": buttons()})
    s.c((0, 11, 12), (32, 13, 4), body)
    for i, col in enumerate((GREEN, AMBER, GREEN)):
        s.c((1.5 + i * 10, 13.5, 11.2), (9, 8.5, 0.8), Mat.flat("#131516"), soft=True)
        s.c((2.2 + i * 10, 14.2, 10.9), (7.6, 7, 0.4), screen(RED if bad and i == 1 else col, i, on or bad and i == 1), soft=True)
    s.c((5, 12.5, 5), (2, 1, 2), lit(on, RED), soft=True)
    s.c((22, 12.5, 5), (1, 3, 1), Mat.painted("#8c2a1c", 0.2), soft=True)
    s.c((25, 12.5, 5), (1, 2, 1), Mat.steel(), soft=True)


def radio_desk(s):
    on, bad = s.mode == "on", s.mode == "fault"
    s.c((0, 11, 1), (32, 1.5, 15), wood("#53402d", 5))
    for x in (1, 29):
        s.c((x, 0, 2), (2, 11, 13), Mat.painted("#474d4c", 0.5))
    s.c((3, 6, 14), (26, 5, 1), Mat.painted("#474d4c", 0.5))
    s.c((8, 12.5, 7), (17, 10, 8), Mat.painted("#424a3c", 0.4, rivets=6))
    s.c((9, 17, 6.6), (8, 4, 0.5), screen(AMBER, 1, on), soft=True)
    s.c((9, 13.5, 6.4), (15, 2.6, 0.7), buttons(chance=0.75), soft=True)
    s.c((18.5, 17, 6), (4.5, 4.5, 1), gauge, soft=True)
    s.c((22, 20.5, 6.2), (1, 1, 1), lit(on or bad, RED if bad else GREEN), soft=True)
    s.c((23, 22.5, 12), (0.6, 9, 0.6), Mat.steel("#24272a", 0), soft=True)
    s.c((3, 12.5, 5), (3, 0.8, 3), Mat.flat("#17181a"), soft=True)
    s.c((4.1, 13, 6.1), (0.8, 5, 0.8), Mat.steel("#35393c", 0.1), soft=True, rot=(-22.5, 0, 0), pivot=(4.5, 13, 6.5))
    s.c((3.7, 17.2, 3.6), (1.6, 1.6, 2.4), Mat.vents("#1f2123", 2), soft=True)
    s.c((26, 12.5, 4), (5, 0.3, 7), Mat.flat("#9a9581", 0.06), soft=True, rot=(0, 22.5, 0), pivot=(28, 12.5, 7))
    s.c((12, 12.5, 2), (6, 0.25, 4), Mat.flat("#8d8874", 0.06), soft=True)


def diesel_generator(s):
    on, bad = s.mode == "on", s.mode == "fault"
    body = Mat.painted(YELLOW, 0.55, rivets=8)
    s.c((0, 0, 2), (48, 3, 28), Mat.steel("#33373a", 0.6))
    s.c((1, 3, 4), (13, 22, 24), body, mats={"west": Mat.vents("#3a3f42", 3), "north": Mat.vents("#8a6d20", 4)})
    s.c((14, 3, 8), (20, 14, 16), Mat.painted("#3f4b46", 0.5, rivets=6))
    for i in range(4):
        s.c((15.5 + i * 4.6, 17, 10), (3.4, 3, 5), Mat.steel("#5b6063", 0.45))
        s.c((16 + i * 4.6, 6, 6.8), (2, 9, 1.4), Mat.steel("#6b5a49", 0.7), soft=True)
    s.rod(15, 20, 19, 2, 18, Mat.steel("#5e4231", 0.9), axis="x")
    s.rod(18, 20, 19, 1.8, 12, Mat.steel("#4b3a30", 0.9))
    s.c((34, 3, 4), (13, 17, 24), body)
    s.c((36, 8, 3), (9, 10, 1), Mat.steel("#23272a", 0.1), soft=True)
    s.c((37, 13, 2.6), (4, 4, 0.6), screen(GREEN, 2, on), soft=True)
    s.c((42, 14, 2.4), (2, 2, 1), lit(on or bad, GREEN if on else RED), soft=True)
    s.c((37, 9, 2.4), (7, 3, 0.7), buttons(), soft=True)
    s.c((34, 20, 6), (13, 1, 20), Mat.hazard(width=5))
    s.rod(3, 25, 24, 1.2, 4, Mat.steel("#5e4231", 0.9), soft=True)


def supply_locker_world(s):
    is_open = s.mode == "on"
    body = Mat.painted("#4b5546", 0.5, rivets=9)
    s.c((1, 0, 3), (14, 1, 12), body)
    s.c((1, 30, 3), (14, 1, 12), body)
    s.c((1, 1, 14), (14, 29, 1), body)
    s.c((1, 1, 3), (1, 29, 11), body)
    s.c((14, 1, 3), (1, 29, 11), body)
    for y in (10, 19):
        s.c((2, y, 4), (12, 0.8, 10), Mat.steel("#50565a", 0.3), soft=True)
    s.c((3, 10.8, 6), (4, 3, 5), Mat.painted("#8f8b7e", 0.2, stripe=(0.3, 0.7, "#a03224")), soft=True)
    s.c((8.5, 10.8, 6), (4, 4, 4), Mat.painted("#5a5136", 0.3), soft=True)
    s.c((3, 19.8, 7), (3, 5, 3), Mat.painted("#7b2f22", 0.3), soft=True)
    s.c((8, 19.8, 6), (5, 2.5, 6), Mat.painted("#39402f", 0.3), soft=True)
    s.c((3, 1, 5), (9, 6, 7), Mat.painted("#39402f", 0.4), soft=True)
    door = Mat.painted("#4b5546", 0.55, rivets=9, stripe=(0.12, 0.18, "#8f7a2c"))
    if is_open:
        s.c((14, 1, -10), (1, 29, 13), door, soft=True)
        s.c((13.4, 13, -8), (0.6, 4, 1), Mat.steel(), soft=True)
    else:
        s.c((2, 1, 2.4), (12, 29, 1), door)
        s.c((3, 13, 1.8), (1, 4, 0.8), Mat.steel("#83888c", 0.1), soft=True)
        s.c((4, 24, 2.1), (8, 3, 0.4), Mat.vents("#3a4136", 2), soft=True)


def supply_crate(s):
    is_open = s.mode == "on"
    body = Mat.painted(OLIVE, 0.45, rivets=7, stripe=(0.42, 0.52, "#87876f"))
    s.c((0, 0, 2), (16, 9, 12), body, mats={"up": Mat.flat("#17170f")})
    for x in (1, 13):
        s.c((x, 0, 1.4), (2, 9, 13.2), Mat.steel("#35392f", 0.4), soft=True)
    s.c((7, 5, 1.2), (2, 3, 0.8), Mat.steel("#85898c", 0.1), soft=True)
    if is_open:
        s.c((0, 9, 13), (16, 12, 3), body, rot=(22.5, 0, 0), pivot=(8, 9, 14), soft=True)
        for i in range(4):
            s.c((2 + i * 3.2, 8.5, 4), (2.4, 1.6, 8), Mat.painted("#6d6236" if i % 2 else "#7c7f77", 0.2), soft=True)
    else:
        s.c((0, 9, 2), (16, 3, 12), body, mats={"up": Mat.painted(OLIVE, 0.5, stripe=(0.42, 0.58, "#87876f"))})


def fuel_pump_vintage(s):
    on = s.mode == "on"
    body = Mat.painted("#7c2f25", 0.75, rivets=0)
    s.c((2, 0, 3), (12, 2, 10), Mat.steel(DARK, 0.6))
    s.c((3, 2, 4), (10, 18, 8), body)
    s.c((3.5, 20, 4.5), (9, 6, 7), Mat.painted("#8d8875", 0.7))
    s.c((4.5, 21, 4), (7, 4, 0.6), Mat.flat("#b7b19b", 0.08) if on else Mat.flat("#6a6657", 0.1), soft=True)
    s.c((5, 13, 3.6), (6, 5, 0.5), gauge, soft=True)
    s.rod(8, 26, 8, 3.2, 5, lit(on, AMBER, 0.9), soft=True)
    s.c((13, 8, 6), (2, 6, 2), Mat.steel("#6f7478", 0.4), soft=True)
    s.c((13.5, 14, 6.5), (1, 3, 1), rubber, soft=True)
    s.c((14, 2, 6.5), (1, 14, 1), rubber, soft=True, rot=(0, 0, -22.5), pivot=(14.5, 15, 7))
    s.c((9, 1, 6.5), (10, 1, 1), rubber, soft=True)
    s.c((4, 6, 3.5), (8, 5, 0.6), Mat.painted("#8d8875", 0.8, stripe=(0.3, 0.6, "#7c2f25")), soft=True)


def bio_containment_pod(s):
    on, bad = s.mode == "on", s.mode == "fault"
    ring = Mat.painted("#5d666a", 0.35, rivets=6)
    s.c((0, 0, 0), (32, 4, 32), ring)
    s.c((2, 4, 2), (28, 3, 28), Mat.steel("#3a4043", 0.3))
    s.c((0, 42, 0), (32, 6, 32), ring)
    s.c((2, 40, 2), (28, 2, 28), lit(on, "#6fe07c", 0.8) if not bad else Mat.steel(DARK))
    for x in (1, 28):
        for z in (1, 28):
            s.c((x, 7, z), (3, 33, 3), Mat.steel("#444b4f", 0.35))
    glass = Mat.glass("#8fc9a0" if not bad else "#93a7a2", 0.32, cracks=1 if on else 3)
    if bad:
        s.c((4, 7, 2), (24, 9, 0.5), smashed)
        s.c((4, 27, 2), (24, 13, 0.5), smashed)
        s.c((2, 7, 4), (0.5, 33, 24), glass)
        s.c((29.5, 7, 4), (0.5, 14, 24), smashed)
        s.c((4, 7, 29.5), (24, 33, 0.5), glass)
        s.c((4, 7, 4), (24, 0.6, 24), Mat.glow("#5fae4a", strength=0.7, border=None), soft=True)
    else:
        for o, z in (((4, 7, 2), (24, 33, 0.5)), ((4, 7, 29.5), (24, 33, 0.5)), ((2, 7, 4), (0.5, 33, 24)), ((29.5, 7, 4), (0.5, 33, 24))):
            s.c(o, z, glass)
        s.c((11, 8, 13), (10, 22, 7), Mat.flesh("#59614b", 0.5, veins="#7be36a", vein_amount=0.3))
        s.c((12.5, 30, 13.5), (7, 7, 6), Mat.flesh("#59614b", 0.4))
    s.c((11, 0.5, -0.6), (10, 3, 0.8), buttons(), soft=True)
    s.rod(8, 48, 16, 2, 0.1, Mat.steel(), soft=True)
    s.c((13, 43.5, -0.4), (6, 3, 0.5), lit(on or bad, GREEN if on else RED), soft=True)


def server_rack(s):
    on, bad = s.mode == "on", s.mode == "fault"
    s.c((0, 0, 2), (16, 31, 14), Mat.painted("#2c3134", 0.3, rivets=8))
    for i in range(7):
        s.c((1, 2 + i * 4.1, 1.4), (14, 3.2, 0.8), Mat.vents("#383e42", 2), soft=True)
        for k in range(3):
            if (i * 7 + k * 5) % 3:
                s.c((9.5 + k * 1.7, 4 + i * 4.1, 1.1), (0.8, 0.6, 0.4), lit(on or bad and i == 3, RED if bad else (GREEN, AMBER, GREEN)[k]), soft=True)


def transformer(s):
    on = s.mode == "on"
    s.c((1, 0, 3), (30, 3, 26), Mat.steel(DARK, 0.6))
    s.c((5, 3, 7), (22, 19, 18), Mat.painted("#5a625f", 0.6, rivets=7))
    for i in range(6):
        for z in (3, 25):
            s.c((6.2 + i * 3.4, 5, z), (1.6, 15, 4), Mat.painted("#4d5552", 0.5), soft=True)
    for i in range(3):
        s.rod(9 + i * 7, 22, 16, 1.2, 8, Mat.flat("#6b4a37"))
        for k in range(3):
            s.c((7 + i * 7, 23 + k * 2.4, 14), (4, 1, 4), Mat.flat("#7a5540"), soft=True)
        s.c((8.4 + i * 7, 30, 15.4), (1.2, 2, 1.2), Mat.steel("#9b7c4a", 0.2), soft=True)
    s.c((11, 10, 6), (10, 7, 1), Mat.hazard(width=4), soft=True)
    s.c((22, 18, 6), (2, 2, 1), lit(on, GREEN), soft=True)


# ---- lamps. Mounted lamps are modelled standing on the floor; the block turns them to a wall or the ceiling ----

def emergency_lamp_flicker(s, color=AMBER):
    s.c((4, 0, 4), (8, 2, 8), Mat.painted("#4a4f52", 0.6, rivets=0))
    s.c((5.5, 2, 5.5), (5, 6, 5), "lamp")
    cage = Mat.steel("#2d3032", 0.5)
    for x in (4.4, 10.8):
        for z in (4.4, 10.8):
            s.c((x, 2, z), (0.8, 7, 0.8), cage, soft=True)
    s.c((4.4, 5, 4.4), (7.2, 0.7, 7.2), cage, soft=True, faces=("north", "south", "east", "west"))
    s.c((4.4, 8.6, 4.4), (7.2, 0.8, 7.2), cage)


def warning_beacon_spin(s):
    s.c((4, 0, 4), (8, 3, 8), Mat.painted("#3b3f41", 0.5))
    s.c((4.8, 3, 4.8), (6.4, 7, 6.4), "lamp")
    s.c((5.6, 10, 5.6), (4.8, 1, 4.8), Mat.painted("#3b3f41", 0.4))


def tube_light(s):
    s.c((1, 14, 5), (14, 2, 6), Mat.painted("#84877f", 0.5))
    for z in (5.8, 8.8):
        s.c((1.6, 12.4, z), (12.8, 1.4, 1.4), "lamp", soft=True)
    for x in (0.8, 14.2):
        s.c((x, 12, 5.4), (1, 2.4, 5.2), Mat.flat("#3b3e3e"), soft=True)


def work_light(s):
    on = s.mode == "on"
    leg = Mat.steel("#3a3d3f", 0.4)
    s.rod(8, 6, 8, 0.8, 16, leg)
    for rot in ((22.5, 0, 0), (-22.5, 0, 0), (0, 0, 22.5), (0, 0, -22.5)):
        s.c((7.4, -0.8, 7.4), (1.2, 9.8, 1.2), leg, rot=rot, pivot=(8, 9, 8), soft=True)
    s.c((1, 21, 7), (14, 1, 2), leg)
    for x in (1, 9):
        s.c((x, 22, 5), (6, 6, 5), Mat.painted(YELLOW, 0.5))
        s.c((x + 0.5, 22.5, 4.4), (5, 5, 0.7), lit(on, COLD), soft=True)


def flood_light(s):
    on = s.mode == "on"
    s.c((7, 0, 7), (2, 6, 2), Mat.steel("#3a3d3f", 0.5))
    s.c((1, 4, 5), (14, 11, 7), Mat.painted("#4e5457", 0.5, rivets=5), rot=(-22.5, 0, 0), pivot=(8, 8, 8))
    s.c((2, 5, 4.2), (12, 9, 0.9), lit(on, COLD), rot=(-22.5, 0, 0), pivot=(8, 8, 8), soft=True)
    s.c((2, 14.5, 2.5), (12, 0.7, 3), Mat.painted("#4e5457", 0.4), rot=(-22.5, 0, 0), pivot=(8, 8, 8), soft=True)


def signal_head(s):
    s.c((4, 0, 6), (8, 16, 5), Mat.painted("#1e2122", 0.4))
    s.c((2.5, -1, 5.2), (11, 18, 1), Mat.painted("#191b1c", 0.3), soft=True)
    for y, m, col in ((10, "fault", RED), (2, "on", GREEN)):
        s.c((5.5, y, 4.4), (5, 4.6, 1), lit(s.mode == m, col), soft=True)
        s.c((5, y + 4.6, 2), (6, 0.8, 3.4), Mat.flat("#141516"), soft=True)


def exit_sign(s):
    on = s.mode != "off"
    s.c((0, 5, 14), (16, 7, 2), Mat.painted("#2b3230", 0.3), mats={"north": _exit_face(on)})
    s.c((7, 12, 14.5), (2, 4, 1), Mat.steel(DARK), soft=True)


FONT = {k: v for k, v in zip("ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-!/.", (
    "757:55", "656:56", "744:47", "655:56", "746:47", "746:44", "745:57", "557:55", "722:27", "311:57", "556:55", "444:47", "577:55", "775:55", "755:57", "757:44",
    "755:71", "756:55", "747:17", "722:22", "555:57", "555:52", "557:75", "552:55", "552:22", "712:47", "755:57", "262:27", "717:47", "717:17", "557:11", "747:17",
    "747:57", "711:11", "757:57", "757:17", "007:00", "222:02", "112:44", "000:02"))}


WIDE = {"M": ("10001", "11011", "10101", "10001", "10001"), "N": ("1001", "1101", "1011", "1001", "1001"), "W": ("10001", "10001", "10101", "11011", "10001"),
        "K": ("1001", "1010", "1100", "1010", "1001"), " ": ("00",) * 5}


def glyph(ch):
    return WIDE.get(ch) or [format(int(bits), "03b") for bits in FONT[ch].replace(":", "")]


def text_width(text, scale=1):
    return (sum(len(glyph(ch)[0]) + 1 for ch in text) - 1) * scale


def text_mask(text, w, h, x, y, scale=1):
    """Pixel letters five high as a mask."""
    m = np.zeros((h, w))
    for ch in text:
        rows = glyph(ch)
        for r, bits in enumerate(rows):
            for c, bit in enumerate(bits):
                if bit == "1":
                    m[max(0, y + r * scale):max(0, y + (r + 1) * scale), max(0, x + c * scale):max(0, x + (c + 1) * scale)] = 1
        x += (len(rows[0]) + 1) * scale
    return m


def _exit_face(on):
    def paint(w, h, face, rng):
        t = text_mask("EXIT", w, h, 2, max(1, h // 2 - 5), 2 if w >= 32 else 1)
        img = np.zeros((h, w, 3)) + np.array([0.05, 0.30, 0.14]) * (1 if on else 0.4)
        img = np.where(t[..., None] > 0, np.array([0.75, 1.0, 0.82]) * (1 if on else 0.35), img)
        return (rgba(img), rgba(img)) if on else rgba(img)
    return paint


# ---- barricades and clutter. variant picks one of several looks ----

def sandbags_barricade(s, v=0):
    bag = Mat.cloth("#6b6047", 0.5)
    rng = np.random.default_rng(3 + v)
    rows = (4, 2, 3)[v]
    for r in range(rows):
        x = -4 if r % 2 else 0
        while x < 16:
            lo, hi = max(0, x), min(16, x + 8)
            if hi - lo > 1 and not (v == 2 and r == 2 and x > 4):
                d = rng.uniform(-0.6, 0.6)
                s.c((lo, r * 4, 3 + d + r * 0.4), (hi - lo, 4.1, 10 - r * 0.8), bag)
            x += 8
    if v == 2:
        s.c((9, 0, -3), (8, 4, 6), bag, rot=(0, 22.5, 0), pivot=(12, 0, 0))


def jersey_barrier(s, v=0):
    m = Mat.hazard(width=6, wear=0.7) if v == 1 else _conc()
    if v < 2:
        s.c((0, 0, 2), (16, 4, 12), _conc())
        s.c((0, 4, 4), (16, 5, 8), m)
        s.c((0, 9, 5.5), (16, 6, 5), m)
    else:
        s.c((0, 0, 2), (16, 4, 12), _conc())
        s.c((0, 4, 4), (10, 5, 8), _conc())
        s.c((0, 9, 5.5), (6, 6, 5), _conc())
        s.c((6, 9, 7.5), (6, 0.8, 0.8), Mat.steel("#5e3826", 0.9), soft=True, rot=(0, 0, -22.5), pivot=(6, 9, 8))
        s.c((10, 0, -4), (5, 4, 5), _conc(), rot=(0, 45, 0), pivot=(12, 0, -2))


def _conc(color="#6a6963"):
    base = Mat.flat(color, 0.09)

    def paint(w, h, face, rng):
        p = base(w, h, face, rng)
        p[..., :3] *= (0.72 + 0.45 * noise(w, h, 9, rng, 4))[..., None]
        return p
    return paint


def _coil(w, h, face, rng):
    yy, xx = np.mgrid[0:h, 0:w]
    a = np.zeros((h, w))
    r = h / 2 - 1.5
    for k in range(-1, 4):
        d = np.abs(np.hypot((xx - (k * w / 3 + 3)) * 1.35, yy - h / 2 + 0.5) - r)
        a = np.maximum(a, d < 0.75)
    barb = ((xx * 5 + yy * 3) % 7 == 0) & (np.roll(a, 1, 1) > 0)
    img = np.zeros((h, w, 3)) + np.array([0.43, 0.42, 0.41]) * (0.7 + 0.6 * rng.random((h, w, 1)))
    return rgba(img, np.maximum(a, barb).astype(float))


def razor_wire(s, v=0):
    for i, rot in enumerate(((22.5, 0, 0), (-22.5, 0, 0), (45, 0, 0), None)):
        s.c((0, 0, 7.9), (16, 15, 0.2), _coil, rot=rot, pivot=(8, 7.5, 8), faces=("north", "south"))


def drum(color, v, band="#2c2f31"):
    def build(s, v=v):
        body = Mat.painted(color, 0.75)
        tops = dict(up=Mat.steel("#3f4447", 0.6), down=Mat.steel("#3f4447", 0.6))
        if v == "tipped":
            s.rod(1, 6, 8, 6, 14, body, axis="x")
            for x in (1, 5.5, 10, 14):
                s.rod(x, 6, 8, 6.3, 0.8, Mat.steel(band, 0.6), axis="x", soft=True)
        else:
            s.rod(8, 0, 8, 6, 14.5, body, mats=tops)
            for y in (0, 4.7, 9.4, 14):
                s.rod(8, y, 8, 6.3, 0.8, Mat.steel(band, 0.6), soft=True)
    return build


def steel_drum(s, v=0):
    drum(("#5a3324", "#2f4353", "#8c7022", "#5a3324")[v], "tipped" if v == 3 else "up")(s)
    if v == 2:
        s.c((5.5, 5.8, 1.7), (5, 3.4, 0.4), Mat.hazard(width=3, wear=0.2), soft=True)


def tire_stack(s, v=0):
    n = (1, 3, 4)[v]
    for i in range(n):
        dx = (i % 2) * 0.9 - 0.4
        for a, b in ((14, 6), (6, 14)):
            s.c((8 - a / 2 + dx, i * 4, 8 - b / 2), (a, 3.8, b), rubber, mats=dict(up=_tire_top, down=_tire_top))
        s.c((8 - 5.4 + dx, i * 4, 8 - 5.4), (10.8, 3.8, 10.8), rubber, soft=True, mats=dict(up=_tire_top, down=_tire_top))
        s.c((5 + dx, i * 4 + 0.1, 5), (6, 3.8, 6), Mat.flat("#050505", 0.02), soft=True)


def _tire_top(w, h, face, rng):
    return rubber(w, h, face, rng)


def traffic_cone(s, v=0):
    o, w = Mat.painted("#a5491f", 0.45), Mat.painted("#9a988e", 0.4)
    if v == 0:
        s.c((3, 0, 3), (10, 1, 10), Mat.flat("#1a1a1a"))
        for i, (r, m) in enumerate(((3, o), (2.4, w), (1.8, o), (1.1, o))):
            s.c((8 - r, 1 + i * 3, 8 - r), (2 * r, 3, 2 * r), m)
    else:
        s.c((2, 0, 3), (1, 10, 10), Mat.flat("#1a1a1a"))
        for i, (r, m) in enumerate(((3, o), (2.4, w), (1.8, o), (1.1, o))):
            s.c((3 + i * 3, 0, 8 - r), (3, 2 * r, 2 * r), m)


def pallet(s, v=0):
    p = wood("#6a5539", 4)
    for z in (0, 7, 14):
        s.c((0, 0, z), (16, 3, 2), p)
    for i in range(5):
        if not (v == 1 and i in (1, 3)):
            s.c((i * 3.4, 3, 0), (2.4, 1, 16), p)
    if v == 1:
        s.c((3, 4, 2), (2.4, 1, 14), p, rot=(0, 22.5, 0), pivot=(4, 4, 9), soft=True)


def workbench(s):
    s.c((0, 12, 1), (32, 2, 15), wood("#5a452f", 5))
    for x in (1, 28):
        for z in (2, 12):
            s.c((x, 0, z), (3, 12, 3), Mat.steel("#474d50", 0.5))
    s.c((1, 3, 2), (30, 1, 13), Mat.steel("#474d50", 0.5))
    s.c((4, 4, 4), (9, 6, 8), Mat.painted("#7c2f25", 0.6, rivets=5))
    s.c((3, 14, 3), (5, 5, 6), Mat.steel("#3a4a55", 0.4))
    s.c((4, 16, 0), (3, 2, 3), Mat.steel("#6c7174", 0.3), soft=True)
    s.c((12, 14, 5), (9, 0.8, 1.2), Mat.steel("#7d8286", 0.2), soft=True, rot=(0, 22.5, 0), pivot=(16, 14, 6))
    s.c((22, 14, 6), (6, 4, 5), Mat.painted("#6b5a22", 0.5), soft=True)
    s.c((0, 14, 15), (32, 14, 1), Mat.painted("#434a4c", 0.5, rivets=6))
    for i, h in enumerate((8, 6, 9, 5, 7)):
        s.c((3 + i * 5.6, 26 - h, 14.2), (1.2, h, 0.8), Mat.steel("#7d8286", 0.3), soft=True)


def metal_shelf(s):
    post = Mat.steel("#4b5255", 0.55)
    for x in (0, 30.5):
        for z in (1, 13.5):
            s.c((x, 0, z), (1.5, 31, 1.5), post)
    for y in (2, 12, 22, 30):
        s.c((0, y, 1), (32, 1, 14), post)
    rng = np.random.default_rng(5)
    for y in (3, 13, 23):
        x = 2.5
        while x < 27:
            w, h = rng.uniform(3, 7), rng.uniform(3, 6.4)
            if rng.random() < 0.72:
                col = ("#5b4a34", "#3b4438", "#4a4f52", "#6a2e22", "#7a6a3a")[int(rng.integers(5))]
                s.c((x, y, 3 + rng.uniform(0, 3)), (w, h, rng.uniform(5, 8)), Mat.painted(col, 0.4), soft=True)
            x += w + rng.uniform(0.4, 2)


def field_cot(s):
    for x in (1, 29):
        for z in (1, 13):
            s.c((x, 0, z), (1.5, 7, 1.5), Mat.steel("#4d5356", 0.4))
    s.c((0, 7, 1), (32, 1, 14), Mat.cloth("#4a4f3a", 0.6))
    s.c((1, 8, 2), (7, 2.4, 12), Mat.cloth("#77736a", 0.7))
    s.c((12, 8, 1), (19, 1, 14), Mat.cloth("#5a5044", 0.8), soft=True)
    s.c((14, 1, 0.4), (14, 7, 0.6), Mat.cloth("#5a5044", 0.8), soft=True)


def waiting_bench(s):
    for x in (2, 28):
        s.c((x, 0, 3), (2, 7, 11), Mat.steel("#3b4042", 0.5))
    for i in range(4):
        s.c((0, 7, 2 + i * 2.8), (32, 1, 2.2), wood("#5d4830", 9), soft=False)
    for i in range(3):
        s.c((0, 10 + i * 3, 13), (32, 2.2, 1), wood("#5d4830", 9))


def desk_wreck(s):
    s.c((0, 11, 0), (32, 1.2, 15), wood("#4c3d2e", 5))
    s.c((1, 0, 1), (9, 11, 13), Mat.painted("#50554f", 0.5, rivets=0))
    for y in (1, 4.5, 8):
        s.c((1.6, y, 0.4), (7.8, 3, 0.7), Mat.painted("#50554f", 0.4), soft=True)
        s.c((4.5, y + 1.2, 0), (2, 0.6, 0.5), Mat.steel(), soft=True)
    s.c((29, 0, 1), (2, 11, 13), Mat.painted("#50554f", 0.5))
    s.c((13, 12.2, 5), (9, 8, 8), Mat.painted("#7a776a", 0.3), mats={"north": Mat.glass("#1b2324", 1.0, cracks=3)}, rot=(0, 22.5, 0), pivot=(17, 12, 9))
    s.c((24, 12.2, 3), (5, 0.3, 7), Mat.flat("#8d8874", 0.06), soft=True, rot=(0, -22.5, 0), pivot=(26, 12, 6))


def jerrycans(s, v=0):
    for x, z, r, col in ((1, 2, 0, "#7c2f25"), (6, 3, 0, "#4a4f38"), (11, 1.5, 0, "#7c2f25")) if v == 0 else ((5, 4, 22.5, "#4a4f38"),):
        k = dict(rot=(0, r, 0), pivot=(x + 2, 0, z + 5)) if r else {}
        s.c((x, 0, z), (4, 11, 10), Mat.painted(col, 0.6), **k)
        s.c((x + 1.4, 11, z + 2), (1.2, 1.6, 5), Mat.painted(col, 0.5), soft=True, **k)
        s.c((x + 1, 11, z + 8), (2, 2, 1.6), Mat.steel("#333333", 0.2), soft=True, **k)


def cable_reel(s):
    p = wood("#6a5539", 4)
    for x in (1, 13):
        s.rod(x, 8, 8, 8, 2, p, axis="x")
    s.rod(3, 8, 8, 5, 10, Mat.flat("#1b1b1d", 0.12), axis="x")


def buffer_stop(s):
    st, red = Mat.steel("#4a3a30", 0.9), Mat.hazard("#8c2a1c", "#a8a498", 6, 0.6)
    for x in (7, 36):
        s.c((x, 0, 4), (5, 28, 5), st)
        s.c((x + 0.5, 0, 8), (4, 30, 4), st, rot=(45, 0, 0), pivot=(x + 2.5, 22, 9))
        s.c((x - 1, 15, 0), (7, 7, 4), Mat.steel("#33373a", 0.5))
    s.c((0, 13, 3.5), (48, 11, 4), red)
    s.c((0, 0, 3), (48, 3, 26), st)


def pipe_valve(s):
    p = Mat.painted("#5b4a3c", 0.8)
    s.rod(0, 8, 8, 4, 16, p, axis="x")
    for x in (2, 12):
        s.rod(x, 8, 8, 5.4, 2, p, axis="x")
    s.rod(8, 11, 8, 1.2, 4, Mat.steel())
    w = Mat.painted("#8c2a1c", 0.5)
    for o, z in (((2, 15, 7.2), (12, 1.2, 1.6)), ((7.2, 15, 2), (1.6, 1.2, 12))):
        s.c(o, z, w, soft=True)
    for o, z in (((3, 15, 2), (10, 1.2, 1.4)), ((3, 15, 12.6), (10, 1.2, 1.4)), ((2, 15, 3), (1.4, 1.2, 10)), ((12.6, 15, 3), (1.4, 1.2, 10))):
        s.c(o, z, w, soft=True)


def rubble_chunks(s, v=0):
    rng = np.random.default_rng(20 + v)
    for _ in range((6, 9, 5)[v]):
        w, h, l = rng.uniform(2, 7), rng.uniform(1.5, 5), rng.uniform(2, 7)
        x, z = rng.uniform(0, 16 - w), rng.uniform(0, 16 - l)
        a = float(rng.choice((-45, -22.5, 22.5, 45)))
        s.c((x, 0, z), (w, h, l), _conc(("#6a6963", "#57544e", "#5a4038")[int(rng.integers(3))]), rot=(0, a, 0), pivot=(x + w / 2, 0, z + l / 2), soft=h < 3)
    if v == 1:
        s.c((4, 2, 7), (11, 0.8, 0.8), Mat.steel("#5e3826", 0.9), soft=True, rot=(0, 0, 22.5), pivot=(4, 2, 7))


# ---- wrecks ----

def _wheel(s, x, z, flat=False, r=5.2, w=4, y=None):
    y = (r - 1.6 if flat else r) if y is None else y
    s.rod(x, y, z, r, w, rubber, axis="x", mats=dict(east=_hub, west=_hub))


def _hub(w, h, face, rng):
    yy, xx = np.mgrid[0:h, 0:w]
    d = np.hypot((xx - (w - 1) / 2), (yy - (h - 1) / 2)) / (max(w, h) / 2)
    img = np.where((d < 0.5)[..., None], np.array([0.24, 0.20, 0.17]), np.array([0.09, 0.09, 0.09])) * (0.8 + 0.5 * rng.random((h, w, 1)))
    return rgba(img)


def car(color, hatch, amount):
    def build(s):
        b, dark = burnt(color, amount), Mat.flat("#111112", 0.05)
        L = 66 if hatch else 74
        s.c((3, 5, 4), (28, 8, L - 8), b, mats={"down": dark})                       # body
        s.c((4, 4, 2), (26, 5, 3), Mat.painted("#3a3b3c", 0.6))                      # front bumper
        s.c((4, 5, L - 5), (26, 5, 3), Mat.painted("#3a3b3c", 0.6))
        s.c((4.2, 13, 5), (25.6, 1.4, 19), b, rot=(22.5, 0, 0) if not hatch else None, pivot=(17, 13, 24))   # bonnet, sprung open
        s.c((6, 9, 6), (22, 4, 14), Mat.steel("#3a332e", 0.9))                       # engine
        cab0, cab1 = 26, L - (6 if hatch else 20)
        for z in (cab0, (cab0 + cab1) / 2 - 1, cab1 - 2):
            for x in (4, 28):
                s.c((x, 13, z), (2, 10, 2), b)
        s.c((4, 22.5, cab0 + 1), (26, 1.8, cab1 - cab0 - 2), b)                       # roof
        s.c((5.5, 13, cab0 + 0.4), (23, 9.5, 0.4), smashed, soft=True)
        s.c((5.5, 13, cab1 - 1), (23, 9.5, 0.4), smashed, soft=True)
        for x in (4.6, 29):
            s.c((x, 13, cab0 + 2), (0.4, 9.5, (cab1 - cab0) / 2 - 3), smashed, soft=True)
            s.c((x, 13, (cab0 + cab1) / 2 + 1), (0.4, 9.5, (cab1 - cab0) / 2 - 3), Mat.glass("#5a6566", 0.45, 3), soft=True)
        s.c((6, 9, cab0 + 6), (9, 10, 3), Mat.cloth("#2b2624", 0.9))
        s.c((19, 9, cab0 + 6), (9, 10, 3), Mat.cloth("#2b2624", 0.9))
        s.c((6, 9, cab1 - 12), (22, 9, 3), Mat.cloth("#2b2624", 0.9))
        s.c((5.4, 13, 24), (23, 2.6, 4), dark)
        for x, z, f in ((1.2, 14, False), (28.8, 14, True), (1.2, L - 15, True), (28.8, L - 15, False)):
            _wheel(s, x, z, f)
        for x in (5, 25):
            s.c((x, 8.5, 3), (4, 2.6, 1.2), Mat.glass("#8b9090", 0.95, 2), soft=True)
            s.c((x, 9, L - 4.4), (4, 2.4, 0.8), Mat.painted("#5c1d16", 0.3), soft=True)
        if not hatch:                                                                 # a door hangs open
            s.c((31, 5, cab0 + 2), (1.4, 8, 14), b, rot=(0, 45, 0), pivot=(31, 5, cab0 + 2), soft=True)
    return build


def wrecked_van(s):
    b, dark = burnt("#6d706a", 0.55), Mat.flat("#111112", 0.05)
    s.c((2, 6, 18), (32, 30, 62), b, mats={"down": dark})
    s.c((2.5, 6, 4), (31, 13, 14), b)
    s.c((3, 4, 1), (30, 5, 4), Mat.painted("#37393a", 0.7))
    s.c((3, 19, 9), (30, 1.4, 10), b)
    s.c((4, 20, 12.5), (28, 13, 0.6), smashed, soft=True, rot=(22.5, 0, 0), pivot=(18, 20, 12.8))
    s.c((3, 33, 16), (30, 3, 3), b)
    for x in (1.6, 33.8):
        s.c((x, 19, 21), (0.6, 11, 12), Mat.glass("#262e30", 1.0, 3), soft=True)
        s.c((x, 15, 40), (0.6, 6, 38), Mat.painted("#7a2a20", 0.8), soft=True)
    s.c((4, 8, 79.6), (13, 26, 0.8), b, soft=True)
    s.c((33, 8, 80), (0.9, 26, 13), b, soft=True)
    s.c((19, 8, 79.7), (13, 26, 0.5), dark, soft=True)
    for x, z, f in ((0.4, 15, True), (31.6, 15, False), (0.4, 66, False), (31.6, 66, True)):
        _wheel(s, x, z, f, 6)
    for x in (4, 27):
        s.c((x, 11, 3.2), (5, 4, 1), Mat.glass("#8b9090", 0.95, 2), soft=True)


def wrecked_truck(s):
    b, can = burnt(OLIVE, 0.4), Mat.cloth("#474a36", 0.7)
    s.c((8, 10, 6), (24, 5, 104), Mat.steel("#2b2d2e", 0.8))
    s.c((8, 15, 4), (24, 13, 22), b)
    s.c((6, 13, 2), (28, 6, 4), Mat.steel("#33373a", 0.7))
    s.c((5, 13, 26), (30, 14, 20), b)
    s.c((5, 27, 43), (30, 14, 3), b)
    for x in (5, 33):
        s.c((x, 27, 26), (2, 14, 2), b)
        s.c((x, 27, 28), (0.6 if x < 10 else 2, 13, 15), smashed, soft=True)
    s.c((5, 41, 25), (30, 2, 22), b)
    s.c((7, 28, 26.4), (26, 12, 0.5), smashed, soft=True)
    s.c((3, 15, 49), (34, 3, 60), wood("#4b3d2b", 6))
    for x in (3, 35):
        s.c((x, 18, 49), (2, 9, 60), b)
    s.c((5, 18, 107), (30, 9, 2), b)
    s.c((5, 18, 49), (30, 9, 2), b)
    for i, z in enumerate((50, 68, 86, 105)):
        for x in (3, 35):
            s.c((x, 27, z), (2, 18 - (6 if i == 3 else 0), 2), Mat.steel("#3a3d3f", 0.7), soft=True)
        if i < 3:
            s.c((3, 45, z), (34, 2, 2), Mat.steel("#3a3d3f", 0.7), soft=True)
    s.c((2.4, 28, 49), (0.8, 18, 38), can, soft=True)
    s.c((3, 46.6, 49), (34, 0.8, 24), can, soft=True)
    for z in (16, 72, 90):
        for x in (2, 32):
            _wheel(s, x, z, z == 72 and x == 32, 8, 6)


def wrecked_tank(s):
    b, tr = burnt(OLIVE, 0.45), Mat.steel("#2e2c2a", 0.9)
    s.c((10, 8, 6), (36, 12, 100), b)
    s.c((10, 13, 0), (36, 5, 8), b, rot=(-22.5, 0, 0), pivot=(28, 15, 6))
    for x in (0, 46):
        s.c((x, 3, 10), (10, 13, 92), tr, mats=dict(up=_tread, down=_tread, north=_tread, south=_tread))
        s.c((x, 5, 3), (10, 9, 8), tr)
        s.c((x, 5, 101), (10, 9, 8), tr)
        s.c((x - 0.6 if x == 0 else x - 1, 16, 8), (11.6, 1.6, 90), b)
        side = x - 0.8 if x == 0 else x + 9.4
        for i in range(6):
            s.rod(side, 7, 18 + i * 15.2, 5.6, 1.4, Mat.steel("#3b3f33", 0.8), axis="x", soft=True)
    s.c((14, 20, 38), (28, 13, 40), b, rot=(0, 22.5, 0), pivot=(28, 20, 58))       # turret, knocked round
    s.c((18, 22, 30), (20, 8, 9), b, rot=(0, 22.5, 0), pivot=(28, 20, 58))
    s.c((25.6, 23.6, -18), (4.8, 4.8, 50), Mat.steel("#373c30", 0.6), rot=(0, 22.5, 0), pivot=(28, 20, 58))
    s.c((24.6, 22.6, -22), (6.8, 6.8, 6), Mat.steel("#2e3229", 0.7), rot=(0, 22.5, 0), pivot=(28, 20, 58))
    s.c((30, 33, 58), (9, 2, 9), b, rot=(0, 22.5, 0), pivot=(28, 20, 58))
    s.c((18, 33, 60), (8, 8, 1.4), b, soft=True, rot=(0, 22.5, 0), pivot=(28, 20, 58))
    s.c((14, 20, 84), (28, 1.6, 20), Mat.vents("#33372a", 4))


def _tread(w, h, face, rng):
    img = np.zeros((h, w, 3)) + np.array([0.15, 0.135, 0.12]) * (0.7 + 0.7 * noise(w, h, 5, rng)[..., None])
    img[::4] *= 0.4
    img[1::4] *= 1.35
    return rgba(img)


def wrecked_helicopter(s):
    b, dark = burnt("#4b5042", 0.35), Mat.flat("#111112", 0.05)
    s.c((8, 4, 30), (32, 6, 54), b)                                                   # floor
    s.c((8, 38, 30), (32, 6, 50), b)                                                  # roof
    s.c((8, 10, 66), (32, 28, 18), b)                                                 # rear bulkhead
    for x in (8, 38):
        for z in (30, 46):
            s.c((x, 10, z), (2, 28, 3), b)
    s.c((9.4, 10, 33), (0.6, 12, 13), b)
    s.c((10, 4, 10), (28, 12, 20), b)                                                 # nose
    s.c((13, 6, 4), (22, 8, 7), b)
    s.c((11, 16, 12), (26, 22, 0.7), smashed, rot=(22.5, 0, 0), pivot=(24, 16, 12), soft=True)
    s.c((9.6, 16, 14), (0.7, 21, 16), Mat.glass("#6f8280", 0.4, 5), soft=True)
    s.c((37.6, 16, 14), (0.7, 21, 16), smashed, soft=True)
    s.c((10, 36, 14), (28, 3, 17), b)
    s.c((12, 16, 13), (24, 6, 5), Mat.painted("#1d2021", 0.2), mats={"south": buttons()})
    for x in (13, 27):
        s.c((x, 10, 22), (8, 3, 8), Mat.cloth("#2a2a26", 0.8))
        s.c((x, 13, 28), (8, 15, 3), Mat.cloth("#2a2a26", 0.8))
    s.c((14, 44, 40), (20, 9, 36), Mat.painted("#40453a", 0.6, rivets=8))             # engine housing
    s.rod(18, 53, 52, 3, 7, Mat.steel("#3a3d3f", 0.6))
    s.c((13, 50, 74), (7, 6, 7), Mat.steel("#4b3a30", 0.9))
    s.c((28, 50, 74), (7, 6, 7), Mat.steel("#4b3a30", 0.9))
    s.c((17, 22, 84), (14, 16, 30), b)                                                # tail boom
    s.c((19, 26, 114), (10, 11, 34), b)
    s.c((20.5, 28, 148), (7, 8, 26), b, rot=(0, 22.5, 0), pivot=(24, 30, 148))         # broken tail
    s.c((23, 34, 166), (2.4, 24, 9), b, rot=(0, 22.5, 0), pivot=(24, 30, 148))
    s.c((16, 58, 46), (12, 3, 12), Mat.steel("#33373a", 0.5))
    s.c((20.5, 58.6, -14), (7, 1.2, 62), Mat.painted("#2f3231", 0.4), soft=True)       # rotor blades, one snapped
    s.c((26, 58.6, 50), (46, 1.2, 7), Mat.painted("#2f3231", 0.4), soft=True, rot=(0, 0, -22.5), pivot=(26, 59, 53))
    s.c((-24, 58.6, 48), (42, 1.2, 7), Mat.painted("#2f3231", 0.4), soft=True)
    s.c((5, 0, 18), (3, 3, 62), Mat.steel("#33373a", 0.6))
    s.c((40, 0, 26), (3, 3, 54), Mat.steel("#33373a", 0.6))


def car_wheel(s, v=0):
    if v == 0:
        s.rod(8, 0, 8, 6, 4, rubber, mats=dict(up=_hub, down=_hub))
    else:
        s.rod(6, 6, 8, 6, 4, rubber, axis="x", mats=dict(east=_hub, west=_hub))


def car_door(s, v=0):
    col = burnt(("#5a2c24", "#46525a")[v], 0.55)
    s.c((0, 0, 7), (16, 10, 1.5), col, rot=(-22.5, 0, 0), pivot=(8, 0, 8))
    s.c((1, 10, 7), (1.2, 8, 1.2), col, rot=(-22.5, 0, 0), pivot=(8, 0, 8), soft=True)
    s.c((1, 17, 7), (12, 1.2, 1.2), col, rot=(-22.5, 0, 0), pivot=(8, 0, 8), soft=True)
    s.c((11, 7, 6.4), (3, 1, 0.8), Mat.steel(), rot=(-22.5, 0, 0), pivot=(8, 0, 8), soft=True)


def engine_block(s):
    m = Mat.steel("#3f3d3a", 0.9)
    s.c((3, 0, 1), (10, 8, 14), m)
    s.c((4, 8, 2), (3, 4, 12), m)
    s.c((9, 8, 2), (3, 4, 12), m)
    for i in range(3):
        s.c((1.6, 5, 2.5 + i * 4), (2, 3, 2), Mat.steel("#5e4231", 0.9), soft=True)
        s.c((12.4, 5, 2.5 + i * 4), (2, 3, 2), Mat.steel("#5e4231", 0.9), soft=True)
    s.rod(8, 4, -0.6, 3.4, 1.6, Mat.steel("#4d5154", 0.6), axis="z", soft=True)


def rotor_blade(s):
    s.c((5, 1, 0), (6, 1.4, 62), Mat.painted("#2f3231", 0.5, stripe=(0, 0.08, "#8c7022")))
    s.c((3.5, 0, 56), (9, 4, 8), Mat.steel("#4a4f52", 0.5))


def vehicle_debris(s, v=0):
    b = burnt(("#5a2c24", "#46525a", "#4a4f38")[v], 0.7)
    s.c((1, 0, 5), (14, 1, 7), b, rot=(0, 22.5, 0), pivot=(8, 0, 8), soft=True)
    s.c((3, 0, 1), (9, 3, 2), Mat.painted("#37393a", 0.7), rot=(0, -22.5, 0), pivot=(8, 0, 2), soft=True)
    s.c((10, 0, 11), (4, 2, 3), Mat.steel("#4b3a30", 0.9), soft=True)
    s.c((2, 0, 12), (1, 1, 1), Mat.steel(), soft=True)


def window_lamp(s):
    """A house window in the middle of its block. Lit from inside when on."""
    on, frame = s.mode == "on", Mat.painted("#59605f", 0.5)
    s.c((1, 1, 7.4), (14, 14, 1.2), lit(on, AMBER, 0.85))
    for x in (0, 14.6):
        s.c((x, 0, 6), (1.4, 16, 4), frame)
    for y in (0, 14.6):
        s.c((1.4, y, 6), (13.2, 1.4, 4), frame)
    s.c((7.4, 1.4, 6.6), (1.2, 13.2, 2.8), frame, soft=True)
    s.c((1.4, 9.4, 6.6), (13.2, 1, 2.8), frame, soft=True)
    cloth = Mat.flat("#7a5a35" if on else "#2c2a28", 0.2)
    for x, w, h in ((1.4, 2.6, 13.2), (12.6, 2, 13.2)):
        s.c((x, 14.6 - h, 7), (w, h, 2), cloth, soft=True)


def lighthouse_lamp(s):
    """Lens of a harbour light on an iron stand."""
    on, brass, iron = s.mode == "on", Mat.steel("#7d6232", 0.35), Mat.painted("#3a4548", 0.5)
    s.rod(8, 0, 8, 7, 2, iron)
    s.rod(8, 2, 8, 4, 5, iron)
    s.rod(8, 7, 8, 7.4, 1.6, brass)
    s.rod(8, 8.6, 8, 5.6, 16, lit(on, AMBER))
    for y in (11, 13.6, 18.4, 21):
        s.rod(8, y, 8, 6.4, 0.8, brass, soft=True)
    s.rod(8, 15.4, 8, 7, 2, lit(on, COLD), soft=True)
    s.rod(8, 24.6, 8, 7.4, 1.6, brass)
    s.rod(8, 26.2, 8, 4, 3, iron)
    s.rod(8, 29.2, 8, 1.4, 2.6, brass)


def alarm_siren(s):
    """Two horns on a post with a red lamp."""
    on, red = s.mode != "off", Mat.painted("#7c2a1f", 0.55)
    s.rod(8, 0, 8, 1.2, 9, Mat.steel("#3a3d3f", 0.5))
    s.c((4, 0, 4), (8, 1.4, 8), Mat.steel("#33373a", 0.5))
    s.c((5.5, 8, 5), (5, 5, 6), red)
    for z, k in ((1.6, 0), (11, 1)):
        s.rod(8, 10.5, z, 2.4, 3.4, red, axis="z", soft=True)
    s.rod(8, 10.5, 0.2, 4, 1.6, red, axis="z")
    s.rod(8, 10.5, 14.2, 4, 1.6, red, axis="z")
    s.c((6.4, 13, 6.4), (3.2, 2.6, 3.2), lit(on, RED), soft=True)


def wheel_chock(s):
    """Timber wedge with a steel shoe and a rope. on = knocked out, lying on its side."""
    t, shoe = wood("#8a6a35", 2), Mat.hazard("#a07c1f", "#1b1a18", 4, 0.4)
    if s.mode == "on":
        s.c((1, 0, 10), (5, 4, 6), t, rot=(0, 22.5, 0), pivot=(3, 0, 13))
        s.c((6, 0, 11), (5, 2, 4), shoe, rot=(0, 22.5, 0), pivot=(3, 0, 13), soft=True)
        s.c((9, 0, 5), (6, 0.8, 0.8), Mat.flat("#9a8c6a", 0.2), soft=True)
        return
    s.c((3, 0, 3), (10, 3, 10), t)
    s.c((3, 3, 6), (10, 3, 7), t)
    s.c((3, 6, 9.4), (10, 3, 3.6), t)
    s.c((2.4, 0, 12.8), (11.2, 9.6, 1.4), shoe)
    s.c((2.4, 0, 2), (11.2, 1, 11), Mat.steel("#4a4d4f", 0.6), soft=True)
    s.c((7.4, 1, 14), (1.2, 1.2, 2), Mat.flat("#9a8c6a", 0.2), soft=True)


def hand_winch(s):
    """Cable winch with two cranks, a gear and a lamp. The operator stands north of it."""
    st, y = Mat.painted("#46565c", 0.55, rivets=6), Mat.painted(YELLOW, 0.5)
    s.c((1, 0, 2), (30, 2, 13), Mat.steel("#33373a", 0.5))
    for x in (3, 25):
        s.c((x, 2, 4), (4, 14, 9), st)
    s.rod(7, 10, 8.5, 3.4, 18, Mat.steel("#5c5a55", 0.6), axis="x")
    s.rod(9, 10, 8.5, 4.8, 14, Mat.flat("#2a2826", 0.25), axis="x")
    s.rod(23.4, 10, 8.5, 6.2, 1.6, y, axis="x")
    for x, d in ((1.6, 1), (29, -1)):
        s.rod(x, 10, 8.5, 1, 1.6, Mat.steel(), axis="x", soft=True)
        s.c((x, 9.2, 2.5), (1.2, 1.6, 6.5), y, soft=True)
        s.c((x - (1.8 if d > 0 else -0.8), 9.2, 1.4), (2.4, 1.6, 1.6), Mat.flat("#1c1b1a"), soft=True)
    s.c((4, 16, 6), (2.4, 2.4, 2.4), lit(s.mode != "off", GREEN if s.mode == "on" else RED), soft=True)


def water_pump(s):
    """Trailer pump: engine, pump housing, pressure gauge and two hose stubs."""
    on, red = s.mode == "on", Mat.painted("#7c2a1f", 0.55, rivets=6)
    s.c((1, 2, 3), (30, 2, 11), Mat.steel("#33373a", 0.5))
    for x in (3, 25):
        for z in (3, 12):
            s.c((x, 0, z), (3, 2, 2), Mat.flat("#1c1b1a"), soft=True)
    s.c((3, 4, 4), (14, 11, 9), red)
    for x in range(5, 16, 3):
        s.c((x, 6, 3.6), (1.4, 7, 0.6), Mat.flat("#17181a"), soft=True)
    s.rod(6, 15, 9, 1.1, 6, Mat.steel("#3b3633", 0.8), soft=True)
    s.rod(18, 9.5, 8.5, 5.4, 6, Mat.painted("#46565c", 0.5), axis="x")
    s.rod(24, 9.5, 8.5, 2.6, 7, Mat.steel("#5c5a55", 0.6), axis="x")
    s.rod(21, 14, 8.5, 1.8, 2, Mat.steel("#5c5a55", 0.6))
    s.c((18.6, 16, 7), (5, 5, 2.4), Mat.painted("#2b2f31", 0.3), mats={"north": gauge}, soft=True)
    s.c((13, 15, 5), (2, 2, 2), lit(on, GREEN), soft=True)
    s.c((9.4, 15, 5), (2, 2, 2), lit(not on, RED, 0.5), soft=True)


def derailer_shoe(s):
    """Derailing shoe on two sleepers with a lever. The rail is on its south side. on = folded away from the rail."""
    red, yel = Mat.painted("#8c2a1c", 0.45), Mat.painted(YELLOW, 0.45)
    for x in (2, 11):
        s.c((x, 0, 1), (3, 2, 15), wood("#4a3a2a", 1))
    s.c((1, 2, 5), (14, 1.4, 4), Mat.steel("#4a4d4f", 0.6))
    if s.mode == "on":
        s.c((2, 3.4, 5), (12, 9, 2.4), red)
        s.c((2.6, 12.4, 5.4), (10.8, 1.6, 1.6), yel, soft=True)
    else:
        s.c((2, 3.4, 5), (12, 2.4, 9), red)
        s.c((2.6, 5.8, 12), (10.8, 1.6, 2), yel, soft=True)
    s.rod(14.4, 3.4, 3, 0.8, 11, Mat.steel("#5c5a55", 0.5), soft=True)
    s.c((13.2, 13, 1.8), (2.4, 2.4, 2.4), lit(True, GREEN if s.mode == "on" else RED), soft=True)


# name: (function, size in blocks (w, h, l), pixels per unit, modes, variants, turns, about)
OFF_ON, THREE = ("off", "on"), ("off", "on", "fault")
PROPS = {
    "switch_console": (switch_console, (1, 1, 1), 2, THREE, 0, True, "Floor lever stand with indicator bulbs. on = thrown"),
    "gate_lever": (gate_lever, (1, 1, 1), 2, THREE, 0, False, "Pull-lever box; its back is against the south face"),
    "breaker_console": (breaker_console, (1, 2, 1), 2, THREE, 0, True, "Electrical cabinet with rows of breakers"),
    "control_console": (control_console, (2, 2, 1), 2, THREE, 0, True, "Operator desk with three screens"),
    "radio_desk": (radio_desk, (2, 2, 1), 2, THREE, 0, True, "Desk with a field transceiver and microphone"),
    "diesel_generator": (diesel_generator, (3, 2, 2), 1.5, THREE, 0, True, "Yellow skid generator"),
    "supply_locker_world": (supply_locker_world, (1, 2, 1), 2, OFF_ON, 0, True, "Metal locker. on = open, contents visible"),
    "supply_crate": (supply_crate, (1, 1, 1), 2, OFF_ON, 0, True, "Military crate. on = open"),
    "fuel_pump_vintage": (fuel_pump_vintage, (1, 2, 1), 2, OFF_ON, 0, True, "Rusted roadside pump with hose. on = globe lit"),
    "bio_containment_pod": (bio_containment_pod, (2, 3, 2), 1.5, THREE, 0, True, "Specimen tube. fault = shattered and empty"),
    "server_rack": (server_rack, (1, 2, 1), 2, THREE, 0, True, "Rack of blinking equipment"),
    "transformer": (transformer, (2, 2, 2), 1.5, OFF_ON, 0, True, "Substation transformer"),
    "tube_light": (tube_light, (1, 1, 1), 2, THREE, 0, False, "Ceiling strip light along its width. fault = flickers"),
    "work_light": (work_light, (1, 2, 1), 2, OFF_ON, 0, True, "Twin floodlight on a tripod"),
    "flood_light": (flood_light, (1, 1, 1), 2, OFF_ON, 0, True, "Floodlight head that points down and forward"),
    "signal_head": (signal_head, (1, 1, 1), 2, THREE, 0, True, "Railway signal. on = green, fault = red"),
    "exit_sign": (exit_sign, (1, 1, 1), 2, OFF_ON, 0, False, "Green EXIT sign; its back is against the south face"),
    "sandbags_barricade": (sandbags_barricade, (1, 1, 1), 2, (), 3, True, "0 full, 1 low, 2 collapsed. Runs east to west"),
    "jersey_barrier": (jersey_barrier, (1, 1, 1), 2, (), 3, True, "Concrete barrier. 0 plain, 1 striped, 2 broken. Runs east to west"),
    "razor_wire": (razor_wire, (1, 1, 1), 2, (), 0, True, "Coil of razor wire. Slows and hurts. Runs east to west"),
    "steel_drum": (steel_drum, (1, 1, 1), 2, (), 4, True, "0 rusty, 1 blue, 2 yellow hazard, 3 tipped over"),
    "tire_stack": (tire_stack, (1, 1, 1), 2, (), 3, True, "0 one, 1 three, 2 four tyres"),
    "traffic_cone": (traffic_cone, (1, 1, 1), 2, (), 2, True, "0 standing, 1 lying"),
    "pallet": (pallet, (1, 1, 1), 2, (), 2, True, "0 whole, 1 broken"),
    "workbench": (workbench, (2, 2, 1), 2, (), 0, True, "Bench with vice, tool box and tool wall"),
    "metal_shelf": (metal_shelf, (2, 2, 1), 2, (), 0, True, "Rack with boxes and parts"),
    "field_cot": (field_cot, (2, 1, 1), 2, (), 0, True, "Army cot with a stained blanket"),
    "waiting_bench": (waiting_bench, (2, 1, 1), 2, (), 0, True, "Station bench"),
    "desk_wreck": (desk_wreck, (2, 2, 1), 2, (), 0, True, "Office desk with a smashed monitor"),
    "jerrycans": (jerrycans, (1, 1, 1), 2, (), 2, True, "0 three cans, 1 one can"),
    "cable_reel": (cable_reel, (1, 1, 1), 2, (), 0, True, "Wooden cable drum"),
    "buffer_stop": (buffer_stop, (3, 2, 2), 1.5, (), 0, True, "End of track. The buffers face north"),
    "pipe_valve": (pipe_valve, (1, 1, 1), 2, (), 0, False, "Pipe with a hand wheel, runs east to west"),
    "rubble_chunks": (rubble_chunks, (1, 1, 1), 2, (), 3, True, "Loose concrete and brick"),
    "wrecked_car": (car("#5a2c24", False, 0.55), (2, 2, 5), 1, (), 0, True, "Burnt-out saloon, bonnet up, door open"),
    "wrecked_hatchback": (car("#46525a", True, 0.35), (2, 2, 4), 1, (), 0, True, "Abandoned hatchback"),
    "wrecked_van": (wrecked_van, (2, 3, 6), 1, (), 0, True, "Delivery van with its back open"),
    "wrecked_truck": (wrecked_truck, (3, 3, 7), 1, (), 0, True, "Army truck, torn canvas"),
    "wrecked_tank": (wrecked_tank, (4, 3, 7), 1, (), 0, True, "Knocked-out tank, turret turned"),
    "wrecked_helicopter": (wrecked_helicopter, (3, 4, 11), 1, (), 0, True, "Crashed evacuation helicopter; the side is open"),
    "car_wheel": (car_wheel, (1, 1, 1), 2, (), 2, True, "0 flat, 1 standing"),
    "car_door": (car_door, (1, 2, 1), 2, (), 2, True, "Torn-off door"),
    "engine_block": (engine_block, (1, 1, 1), 2, (), 0, True, "Engine lying on the ground"),
    "rotor_blade": (rotor_blade, (1, 1, 4), 1.5, (), 0, True, "Helicopter blade, 4 long"),
    "vehicle_debris": (vehicle_debris, (1, 1, 1), 2, (), 3, True, "Panels and bumper parts"),
    "window_lamp": (window_lamp, (1, 1, 1), 2, OFF_ON, 0, False, "House window in the middle of its block, lit from inside when on"),
    "lighthouse_lamp": (lighthouse_lamp, (1, 2, 1), 2, OFF_ON, 0, False, "Lens of the harbour light"),
    "alarm_siren": (alarm_siren, (1, 1, 1), 2, OFF_ON, 0, True, "Twin horn siren on a short post. on = red lamp lit"),
    "wheel_chock": (wheel_chock, (1, 1, 1), 2, OFF_ON, 0, True, "Wedge for a wheel, its high side faces south. on = knocked out, lying aside"),
    "hand_winch": (hand_winch, (2, 2, 1), 2, THREE, 0, True, "Cable winch with cranks. on = green lamp, fault = red lamp"),
    "water_pump": (water_pump, (2, 2, 1), 2, OFF_ON, 0, True, "Motor pump with gauge. on = green lamp"),
    "derailer_shoe": (derailer_shoe, (1, 1, 1), 2, OFF_ON, 0, True, "Derailer, the rail lies on its south side. on = folded away"),
}
MOUNTED = {
    "emergency_lamp_flicker": (emergency_lamp_flicker, THREE, AMBER, "Caged emergency lamp for floor, wall or ceiling. fault = flickers"),
    "emergency_lamp_red": (emergency_lamp_flicker, THREE, RED, "The same lamp in red"),
    "warning_beacon_spin": (warning_beacon_spin, OFF_ON, AMBER, "Rotating amber beacon"),
    "warning_beacon_red": (warning_beacon_spin, OFF_ON, RED, "Rotating red beacon"),
}


def sketch(name, mode="off", variant=0, density=None):
    fn = (PROPS.get(name) or MOUNTED[name])[0]
    s = Sketch(name, density or (PROPS[name][2] if name in PROPS else 2), mode)
    s.m.seed = zlib.crc32(name.encode()) % 1000
    if name in PROPS and PROPS[name][4]:
        fn(s, variant)
    else:
        fn(s)
    return s
