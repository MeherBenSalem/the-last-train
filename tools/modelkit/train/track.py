"""The line itself: one panel of track, and one bay of the gorge bridge.

    line/track0 to 2    12.5 blocks of rails, sleepers and fastenings; the game bends them along the route (Line.java)
    line/truss0, 1      5.5 blocks of steel truss for the first and second half of a span, line/portal the frame at its ends

Coordinates: x = side (+ is left), y = height above the rail top, z = along the line from the start of the piece.
Limits from docs/reference/map-track-bed.md: ballast surface between y -0.38 and -0.31, sleeper tops at -0.18, undersides at or below -0.42.
"""
import os
from types import SimpleNamespace

import numpy as np

import train_layout as L
from kit import Mat
from kit.materials import hexc, mix, noise

from . import bake, paint as P
from .common import Car, but

PANEL, BAY = 12.5, 5.5
VARIANTS = 3
G = L.GAUGE


def rail_top():
    """The band the wheels polish."""
    base = P.iron("#6a5648", 0.5)

    def paint(w, h, face, rng):
        img = base(w, h, face, rng)
        x = (np.arange(w) + 0.5) / w * 2 - 1
        t = 1 - P.smooth(np.abs(x + 0.08), 0.42, 0.72)
        n = noise(w, h, 24, rng, 3)
        img[..., :3] = mix(img[..., :3], np.broadcast_to(hexc("#b9bbb8"), (h, w, 3)) * (0.82 + 0.3 * n[..., None]), np.repeat(t[None], h, 0))
        return np.clip(img, 0, 1)
    return paint


def timber(seed):
    """An old sleeper: grey, split, tarred, with rust stains under the plates."""
    base = Mat.wood(("#8a7862", "#7b6c5a", "#97866c", "#70624f")[seed % 4], planks=2)

    def paint(w, h, face, rng):
        img = base(w, h, face, rng)
        n = noise(w, h, 7, rng, 4)
        img[..., :3] = img[..., :3] * (0.7 + 0.6 * n[..., None])
        for _ in range(3):  # splits along the grain
            y = int(rng.integers(0, h))
            x, l = int(rng.integers(0, w)), int(rng.integers(w // 6, max(w // 6 + 1, w // 2)))
            img[y, x:x + l, :3] *= 0.3
        if w > 40:
            x = np.abs((np.arange(w) + 0.5) / w * 2 - 1) * 1.62
            s = (1 - P.smooth(np.abs(x - G), 0.14, 0.42)) * 0.6
            img[..., :3] = mix(img[..., :3], np.broadcast_to(hexc("#4a2a19"), (h, w, 3)), s[None] * (0.5 + 0.8 * n))
            oil = (1 - P.smooth(x, 0.1, 0.6)) * 0.3
            img[..., :3] = mix(img[..., :3], np.broadcast_to(hexc("#15120f"), (h, w, 3)), oil[None] * n * 1.5)
        return np.clip(img, 0, 1)
    return paint


def stone(i):
    return Mat.flat(("#6d675e", "#59544d", "#7a7469", "#4b4742")[i % 4], 0.14)


def weed():
    """A tuft of dead grass on two crossed planes."""
    def paint(w, h, face, rng):
        a, v = np.zeros((h, w)), np.zeros((h, w, 3))
        for _ in range(int(w * 0.9)):
            x, lean = rng.uniform(0.2, 0.8) * w, rng.normal(0, 0.45)
            l = int(rng.uniform(0.35, 1.0) * h)
            c = hexc(("#7d7146", "#6a6a3c", "#8a7a52", "#57592f")[int(rng.integers(0, 4))]) * rng.uniform(0.7, 1.1)
            for k in range(l):
                j = int(x + lean * k * (0.5 + k / h))
                if 0 <= j < w:
                    a[h - 1 - k, j], v[h - 1 - k, j] = 1, c * (0.65 + 0.5 * k / h)
        return P.rgba(np.clip(v, 0, 1), a)
    return paint


def track(v):
    car = Car(f"track{v}", density=2.0, seed=700 + v)
    top, side, foot = rail_top(), P.iron("#5a3f30", 0.75), P.iron("#54382a", 0.85)
    plate, spike = P.iron("#4d3a30", 0.7), P.iron("#6b5a4d", 0.5)
    r = car.bone("rails", static=True)
    n = 10
    for s in (-1, 1):
        for i in range(n):
            a, e = PANEL * i / n, PANEL * (i + 1) / n
            x = s * G
            end = ("front",) * (i == n - 1) + ("back",) * (i == 0)
            car.box(r, x - 0.055, -0.055, a, x + 0.055, 0.0, e, side, mats={"top": top}, faces=("top", "left", "right", *end), density=4, share="head")
            car.box(r, x - 0.02, -0.135, a, x + 0.02, -0.055, e, side, faces=("left", "right"), share="web")
            car.box(r, x - 0.095, -0.16, a, x + 0.095, -0.135, e, foot, faces=("top", "left", "right"), share="foot")
        # Joint: fishplates with four bolts, at the start of the panel
        j = car.bone("joint_" + ("l" if s > 0 else "r"), static=True)
        for d in (-1, 1):
            x = s * G + d * 0.034
            car.box(j, x - 0.012, -0.128, -0.36, x + 0.012, -0.06, 0.36, P.iron("#5b4b40", 0.5), faces=("left" if d > 0 else "right", "top", "front", "back"))
            for z in (-0.27, -0.10, 0.10, 0.27):
                car.cbox(j, x + d * 0.024, -0.095, z, 0.028, 0.034, 0.034, spike, faces=("left" if d > 0 else "right", "top", "front", "back"), share="nut")
        car.box(j, s * G - 0.056, -0.05, -0.006, s * G + 0.056, 0.0015, 0.006, P.rubber("#100e0c"), faces=("top",))
    count = 19
    rng = np.random.default_rng(710 + v)
    b = car.bone("ties", static=True)
    for i in range(count):
        z = PANEL * (i + 0.5) / count + rng.normal(0, 0.018)
        if v == 2 and i == 7:
            z += 0.12
        yaw, dx, dy = rng.normal(0, 1.1), rng.normal(0, 0.03), -abs(rng.normal(0, 0.008))
        half, w = 1.62 + rng.normal(0, 0.03), 0.125 + rng.normal(0, 0.006)
        broken = v == 1 and i in (5, 13)
        m = timber(int(rng.integers(0, 4)))
        pv = dict(rot=(0, yaw, 0), pivot=(dx, 0, z))
        for x0, x1, roll in ((-half, half, 0),) if not broken else ((-half, 0.16, 1.6), (0.26, half, -2.2)):
            rot = (0, yaw, roll)
            car.box(b, dx + x0, -0.47, z - w, dx + x1, -0.18 + dy, z + w, m, faces=but("bottom"), rot=rot, pivot=((x0 + x1) / 2 + dx, -0.3, z))
        for s in (-1, 1):
            car.box(b, s * G - 0.17, -0.19, z - 0.095, s * G + 0.17, -0.158, z + 0.095, plate, faces=but("bottom"), share="plate", **pv)
            if rng.random() < 0.94:
                for d in (-1, 1):  # spike heads, some worked loose
                    up = 0.05 if rng.random() < 0.1 else 0.0
                    car.cbox(b, s * G + d * 0.108, -0.135 + up, z + d * 0.045, 0.05, 0.05 + up, 0.04, spike, faces=but("bottom"), share=f"spike{up}")
    t = car.bone("stones", static=True)
    for i in range(46):  # loose ballast on the bed
        x, z = rng.uniform(-2.35, 2.35), rng.uniform(0.1, PANEL - 0.1)
        if abs(abs(x) - G) < 0.2:
            continue
        q = rng.uniform(0.07, 0.17)
        car.cbox(t, x, -0.315 + q * 0.15, z, q, q * 0.7, q * rng.uniform(0.7, 1.3), stone(i), rot=(rng.uniform(-25, 25), rng.uniform(0, 90), rng.uniform(-25, 25)), share=f"stone{i % 8}")
    g = car.bone("weeds")
    for i in range(9):
        x, z = rng.choice([-1, 1]) * rng.uniform(1.45, 2.5) if i % 3 else rng.uniform(-0.8, 0.8), rng.uniform(0.3, PANEL - 0.3)
        h, w, turn = rng.uniform(0.22, 0.5) * (1 if i % 3 else 0.6), rng.uniform(0.3, 0.55), rng.uniform(0, 90)
        for k in (0, 90):
            car.cbox(g, x, -0.36 + h / 2, z, w, h, 0.0, weed(), faces=("front", "back"), rot=(0, turn + k, 0), share=f"weed{i % 5}", density=2.5)
    return car


# ---------------------------------------------------------------------- the gorge bridge

SIDE, LOW, HIGH = 7.15, -4.75, 8.2  # centre of the side trusses; the deck with its railing ends at side 6.6, its underside at -4.4


def girder(rivets=5):
    return Mat.painted("#5a4335", wear=0.6, under="#6b3a20", rivets=rivets)


def ibeam(car, b, p0, p1, w, d, mat, across="x"):
    """Two flanges and a web between two points in a plane of constant x."""
    p0, p1 = np.array(p0, float), np.array(p1, float)
    v = (p1 - p0) / np.linalg.norm(p1 - p0)
    n = np.array([0, v[2], -v[1]])  # in the plane, square to the bar
    for k in (-1, 1):
        car.strut(b, p0 + n * k * d / 2, p1 + n * k * d / 2, 0.06, mat, h=w)
    car.strut(b, p0, p1, d * 0.96, mat, h=0.07)


def truss(v):
    car = Car(f"truss{v}", density=1.25, seed=720 + v)
    main, thin, rust = girder(6), girder(0), P.iron("#5b3a28", 0.85)
    c = car.bone("chords", static=True)
    for s in (-1, 1):
        x = s * SIDE
        for y, h in ((LOW, 0.55), (HIGH, 0.5)):  # box chords
            for z0 in (0, BAY / 2):
                car.box(c, x - 0.24, y - h / 2, z0, x + 0.24, y + h / 2, z0 + BAY / 2, main, faces=("left", "right", "top", "bottom"))
        car.box(c, x - 0.1, 1.55, 0, x + 0.1, 1.8, BAY, thin, faces=("left", "right", "top", "bottom"))
        # Post at the start of the bay with lacing between its flanges
        for k in (-1, 1):
            car.box(c, x - 0.2, LOW, k * 0.2 - 0.04, x + 0.2, HIGH, k * 0.2 + 0.04, main, faces=but("top", "bottom"))
        lace = P.bars("#5a4335", 1)
        for f in (-1, 1):
            car.box(c, x + f * 0.17, LOW + 0.3, -0.16, x + f * 0.17, HIGH - 0.3, 0.16, lacing(), faces=("left", "right"))
        for y, h in ((LOW, 1.5), (1.68, 1.1), (HIGH, 1.4)):  # gusset plates
            for f in (-1, 1):
                car.box(c, x + f * 0.26, y - h / 2, -0.75, x + f * 0.29, y + h / 2, 0.75, girder(4), faces=("left" if f > 0 else "right", "top", "bottom", "front", "back"))
    # Floor beam below the deck, stringers, wind bracing below and above
    car.box(c, -SIDE, LOW - 0.25, -0.18, 0, LOW + 0.25, 0.18, main, faces=but("left"))
    car.box(c, 0, LOW - 0.25, -0.18, SIDE, LOW + 0.25, 0.18, main, faces=but("right"))
    for x in (-3.0, 3.0):
        car.box(c, x - 0.1, LOW - 0.05, 0, x + 0.1, LOW + 0.3, BAY, main, faces=("left", "right", "bottom"))
    car.box(c, -SIDE, HIGH - 0.14, -0.12, 0, HIGH + 0.14, 0.12, thin, faces=but("left"))
    car.box(c, 0, HIGH - 0.14, -0.12, SIDE, HIGH + 0.14, 0.12, thin, faces=but("right"))
    for s in (-1, 1):  # knee braces keep the clearance
        car.strut(c, (s * SIDE, HIGH - 1.6, 0), (s * (SIDE - 2.0), HIGH - 0.1, 0), 0.14, thin)
    for y in (LOW - 0.1, HIGH):
        car.strut(c, (-SIDE, y, 0), (SIDE, y, BAY), 0.12, thin)
        car.strut(c, (SIDE, y + 0.13, 0), (-SIDE, y + 0.13, BAY), 0.12, thin)
    # diagonals fall towards the middle of the span: one version for each half
    b = car.bone("web", static=True)
    a, e = (0, BAY) if v == 0 else (BAY, 0)
    rng = np.random.default_rng(730 + v)
    for s in (-1, 1):
        x = s * SIDE
        ibeam(car, b, (x, HIGH - 0.2, a), (x, 1.7, e), 0.3, 0.26, main)
        ibeam(car, b, (x, 1.6, a), (x, LOW + 0.2, e), 0.3, 0.26, main)
        car.strut(b, (x - 0.12, 1.75, a), (x - 0.12, HIGH - 0.2, e), 0.09, rust)
        car.strut(b, (x + 0.12, LOW + 0.2, a), (x + 0.12, 1.6, e), 0.09, rust)
        for y in (4.9, -1.6):
            car.cbox(b, x, y, BAY / 2, 0.34, 0.7, 0.7, girder(3), rot=(45, 0, 0))
    # Cables and a hanging chain where maintenance stopped
    car.cable(b, (-SIDE + 0.3, 5.2, 0), (-SIDE + 0.3, 5.2, BAY), 0.35, 0.035, P.rubber(), n=5)
    car.cable(b, (SIDE - 0.3, 4.6, 0), (SIDE - 0.3, 4.6, BAY), 0.28, 0.03, P.rubber(), n=5)
    x, z = rng.uniform(-3, 3), rng.uniform(1, BAY - 1)
    car.strut(b, (-SIDE + 0.25, HIGH - 0.35, z), (-SIDE + 0.25, HIGH - 0.35 - rng.uniform(1.2, 2.2), z), 0.05, rust)
    return car


def portal():
    """The heavy frame at the end of a span."""
    car = Car("portal", density=1.25, seed=725)
    main, rust = girder(6), P.iron("#5b3a28", 0.85)
    p = car.bone("portal", static=True)
    for s in (-1, 1):
        x = s * SIDE
        car.box(p, x - 0.34, LOW - 0.4, -0.42, x + 0.34, HIGH + 0.5, 0.42, main, faces=but("bottom"))
        for y in (LOW + 0.9, -1.2, 3.4, 5.9):
            car.box(p, x - 0.4, y - 0.12, -0.48, x + 0.4, y + 0.12, 0.48, rust)
        car.strut(p, (s * (SIDE - 0.3), 5.6, 0), (s * (SIDE - 2.9), HIGH + 0.1, 0), 0.4, main)
    car.box(p, -SIDE, HIGH - 0.2, -0.3, 0, HIGH + 0.75, 0.3, main, faces=but("left"))
    car.box(p, 0, HIGH - 0.2, -0.3, SIDE, HIGH + 0.75, 0.3, main, faces=but("right"))
    for f, z in (("front", 0.31), ("back", -0.31)):
        car.box(p, -2.6, HIGH - 0.05, z, 2.6, HIGH + 0.62, z, P.label("GORGE BRIDGE|MAX 20 KMH", bg="#7a6a2c", fg="#17130c"), faces=(f,))
    return car


def lacing():
    """Crossed flat bars between two flanges."""
    base = P.iron("#5a4335", 0.6)

    def paint(w, h, face, rng):
        img = base(w, h, face, rng)
        yy, xx = np.mgrid[0:h, 0:w]
        t = xx / max(w - 1, 1)
        p = max(6, w * 1.6)
        a, b = np.abs((yy / p - t) % 1 - 0.5), np.abs((yy / p + t) % 1 - 0.5)
        img[np.minimum(a, b) > 0.13, 3] = 0
        return img
    return paint


def main():
    rays = int(os.environ.get("TRAIN_RAYS", 72))
    bake.UNDER = 0.85
    bake.LO, bake.HI = np.array([-3.0, -0.55, -0.6]), np.array([3.0, 0.5, PANEL + 0.6])
    for v in range(VARIANTS):
        bake.finish(track(v), f"line/track{v}", [], rays=rays)
    bake.GROUND = -99
    bake.LO, bake.HI = np.array([-8.5, -6.0, -2.0]), np.array([8.5, 10.0, BAY + 2.0])
    deck = SimpleNamespace(cubes=[("", np.array([-6.6, -4.4, -3.0]), np.array([6.6, -0.35, BAY + 3.0]), np.eye(4))])
    for car in (truss(0), truss(1), portal()):
        bake.finish(car, "line/" + car.name, [], [(deck, [True])], rays=rays)
