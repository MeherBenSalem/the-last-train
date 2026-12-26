"""Carriage 3: the fighting carriage. Sandbagged windows, ammunition, a turret ring in the roof and an open platform at the rear."""
import numpy as np

import train_layout as L
from kit import Mat

from . import paint as P
from . import parts as T
from .common import Car, but
from .parts import BARE, DARK, HAZ, IRON, RUBBER, RUSTY

HOLES = [("left", 6.35, 3.45, 1.5, 0.9), ("right", 2.2, 3.8, 0.9, 0.7), ("left", -6.35, 3.0, 1.4, 1.3), ("right", -2.2, 3.8, 0.9, 0.7), ("right", 6.4, 2.6, 1.3, 1.1)]
F = L.FURNITURE["defensive"]
OLIVE = Mat.painted("#474d38", wear=0.4)
GUN, STOCK = P.bare("#3a3a3a", 0.08), Mat.wood("#5b3b20", planks=2)


def decorate(c):
    l, r = c["out_left"], c["out_right"]
    for i, t in enumerate(("HOLD", "THE", "LINE")):
        l.text((0, 3.95 - i * 0.56, 7.3), t, "#d8cdaa", 2, wear=0.05, spray=0.4)
        r.text((0, 3.95 - i * 0.56, 5.4), t, "#d8cdaa", 2, wear=0.05, spray=0.4)
    l.hazard((0, 1.3, -7.7), (0, 1.6, -5.4))
    r.hazard((0, 1.3, -7.7), (0, 1.6, -5.4))
    for w, z, y, s in ((l, 2.2, 2.4, 1.2), (l, -2.2, 3.4, 1.0), (r, 3.2, 3.6, 1.2), (r, -5.9, 2.4, 1.3), (r, 1.4, 1.9, 0.8)):
        w.claws((0, y, z), s)
    l.bullets(22, ((0, 1.4, 1.0), (0, 3.9, 6.0)))
    r.bullets(18, ((0, 1.4, -5.8), (0, 3.9, -1.0)))
    l.blood((0, 2.0, -1.4), 0.6)
    r.blood((0, 2.3, 5.4), 0.7)
    c["out_back"].text((1.55, 3.72, 0), "LT-07", T.CREAM, 1)
    n = c["in_right"]
    for i in range(5):  # kills chalked on the wall
        n.text((0, 3.86 - i * 0.12, -5.9), "IIII IIII II"[: 12 - i * 2], "#c9bf9d", 1, spray=0.1)
    c["in_left"].text((0, 3.9, 0.0), "CHECK YOUR FIRE", "#c9bf9d", 1, spray=0.2)


def build():
    car = Car("defensive", seed=4)
    s = T.Style("#48493c", "#7d3a28", "#3c4036", "#7d7a66", "#46453f", 400, rust=0.6)
    c = T.canvases(s, L.WINDOWS, L.DOOR, decorate)
    T.shell(car, s, c, L.WINDOWS, L.DOOR, HOLES, deck=True)
    T.lamp_bones(car)
    T.windows(car, L.WINDOWS)
    T.doors(car, L.DOOR, "#4b4d3e")
    T.end_door(car, "door_front", 1, "#4a4c40")
    T.end_door(car, "rear_gate", -1, "#544c42", heavy=True)
    T.hatch(car, s, c)
    for x, z in ((0, 5.6), (0, 1.6), (0, -3.8), (0.3, -6.6)):
        T.ceiling_lamp(car, x, z)
    T.door_lamps(car)
    T.beacon_lamp(car, 0, 3.95, 7.55)
    T.beacon_lamp(car, 0, 3.95, -7.55)
    for i, (k, q) in enumerate(F.items()):
        if k.startswith("bags"):
            T.sandbags(car, *q, seed=i)
    locker(car)
    bench(car)
    crates(car)
    ring(car)
    walls(car)
    embrasures(car)
    rear(car)
    roof(car)
    T.underframe(car, "other", 4)
    T.coupling(car, 1)
    T.bogie(car, "bogie_f", 5.0, L.AXLES, L.WHEEL)
    T.bogie(car, "bogie_r", -5.0, L.AXLES, L.WHEEL)
    T.wear_and_tear(car, s, [
        ("left", 2.5, 1.5, 2.6, 1.8, 0.9), ("right", -2.5, -2.4, 2.4, 2.0, 0.8), ("back", -8.0, -1.5, 3.1, 1.5, 0.7), ("right", -2.5, 5.8, 2.0, 1.9, 0.55),
        ("left", 2.2, -6.2, 3.2, 1.4, 0.6), ("left", 2.5, -5.7, 2.2, 2.0, 0.4), ("back", -8.0, 1.5, 2.3, 1.6, 0.35)],
        [(1, 4.3, 1.75, 1.2, 0.9, 0.85), (-1, 2.2, 1.8, 1.0, 0.9, 0.7), (1, -2.2, 1.8, 1.0, 0.9, 0.5), (-1, -4.4, 1.75, 1.2, 0.9, 0.35)])
    return car


def rifle(car, bone, x, y, z, l=1.0, along="y", lean=0.0):
    """A bolt rifle standing on its butt; x is towards the aisle."""
    rot = (lean, 0, 0)
    pv = (x, y, z)
    kw = dict(rot=rot, pivot=pv)
    car.cbox(bone, x, y + l * 0.13, z, 0.045, l * 0.26, 0.12, STOCK, **kw)
    car.cbox(bone, x, y + l * 0.42, z, 0.045, l * 0.34, 0.06, STOCK, **kw)
    car.cbox(bone, x, y + l * 0.36, z - 0.035, 0.05, l * 0.18, 0.05, GUN, **kw)
    car.cbox(bone, x, y + l * 0.72, z - 0.01, 0.028, l * 0.56, 0.028, GUN, **kw)
    car.cbox(bone, x, y + l * 0.30, z + 0.07, 0.03, l * 0.10, 0.05, GUN, **kw)
    car.cbox(bone, x, y + l * 0.98, z - 0.03, 0.012, 0.03, 0.03, GUN, **kw)


def locker(car):
    """Ammunition and weapon locker: rack of rifles in the open middle, steel doors either side."""
    b = "body"
    x0, y0, z0, x1, y1, z1 = F["ammo_locker"]
    m = P.iron("#4d5240", 0.42)
    a, e = z0 + 0.68, z1 - 0.68
    for q0, q1, t in ((z0, a, "SHELLS"), (e, z1, "7.62")):
        car.box(b, x0 + 0.04, y0 + 0.07, q0, x1, y1, q1, m)
        car.box(b, x0, y0 + 0.12, q0 + 0.03, x0 + 0.04, y1 - 0.04, q1 - 0.03,  P.iron("#565b47", 0.4))
        T.sign(car, "right", x0, (q0 + q1) / 2, 2.45, 0.48, t, bg="#3a3e30", fg="#c9b878")
        car.cbox(b, x0 - 0.02, 2.15, q1 - 0.1, 0.04, 0.22, 0.035, BARE)
        for y in (2.8, 2.86, 2.92):
            car.box(b, x0 - 0.01, y, q0 + 0.16, x0, y + 0.025, q1 - 0.16, DARK)
    car.box(b, x0 + 0.08, y0, z0 + 0.02, x1, y0 + 0.07, z1 - 0.02, DARK)
    # Open rack
    car.box(b, x0, y0 + 0.07, a, x1, y0 + 0.16, e, STOCK)
    car.box(b, x1 - 0.1, y0 + 0.16, a, x1, y1, e, P.iron("#33362c", 0.4))
    car.box(b, x0, y1 - 0.05, a, x1, y1, e, m)
    car.box(b, x0 + 0.12, 2.2, a, x0 + 0.18, 2.28, e, STOCK)
    for i in range(5):
        rifle(car, b, x0 + 0.24, y0 + 0.17, a + 0.12 + i * 0.175, 1.36, lean=0)
    # On top: helmets and boxes
    for z in (5.45, 5.85):
        car.cyl(b, "y", (1.85, y1 + 0.06, z), 0.14, 0.12, OLIVE, P.disc(OLIVE), n=10, caps=(True, False))
        car.cyl(b, "y", (1.85, y1 + 0.02, z), 0.17, 0.03, OLIVE, P.disc(OLIVE), n=10, caps=(True, False))
    T.ammo_box(car, 1.85, y1, 6.5, 0.24, 0.24, 0.42)
    T.ammo_box(car, 1.85, y1, 7.0, 0.24, 0.24, 0.42)
    T.lamp(car, "locker", "power", x0 - 0.005, 2.99, z1 - 0.34, 0.03, "right", "#4be06a")


def bench(car):
    """The crew's bench with webbing and a first-aid kit above it."""
    b = "body"
    x0, y0, z0, x1, y1, z1 = F["bench"]
    car.box(b, x0, y1 - 0.12, z0, x1, y1, z1, Mat.cloth("#4f4a36", 0.6))
    car.box(b, x0, y1 - 0.17, z0, x1 - 0.02, y1 - 0.12, z1, IRON)
    for z in (z0 + 0.08, (z0 + z1) / 2, z1 - 0.08):
        car.box(b, x0 + 0.1, y0, z - 0.03, x1 - 0.05, y1 - 0.17, z + 0.03, IRON)
    for i in range(3):
        z = 5.7 + i * 0.7
        car.box(b, x0, y1 + 0.12, z - 0.29, x0 + 0.08, y1 + 0.62, z + 0.29, Mat.cloth("#4f4a36", 0.6))
        for s in (-1, 1):  # harness straps
            car.box(b, x0 + 0.08, y1 + 0.02, z + s * 0.13 - 0.025, x0 + 0.10, y1 + 1.0, z + s * 0.13 + 0.025, Mat.cloth("#6d6240", 0.4))
        car.cbox(b, x0 + 0.105, y1 + 0.42, z, 0.03, 0.06, 0.28, BARE)
        if i != 1:
            T.ammo_box(car, -1.85, y0, z, 0.2, 0.24, 0.40)
    car.cbox(b, x0 + 0.09, 3.0, 7.2, 0.16, 0.34, 0.42, Mat.painted("#b9b3a0", wear=0.35))
    red = Mat.painted("#9c2417", wear=0.25)
    car.cbox(b, x0 + 0.175, 3.0, 7.2, 0.01, 0.08, 0.24, red, faces=("left",))
    car.cbox(b, x0 + 0.178, 3.0, 7.2, 0.01, 0.24, 0.08, red, faces=("left",))


def crates(car):
    """Ammunition stacked in the rear corner, one box open with a belt spilling out."""
    b = "body"
    T.crate(car, 1.32, 1.25, -7.38, 2.2, 1.68, -6.45, "#4f5138", text="7.62 MM")
    T.crate(car, 1.32, 1.25, -6.4, 2.2, 1.68, -5.42, "#4f5138", text="7.62 MM")
    T.crate(car, 1.42, 1.68, -7.3, 2.2, 2.05, -6.5, "#5a4f36", text="FLARES")
    x0, z0, x1, z1 = 1.45, -6.3, 2.12, -5.55
    m = OLIVE
    car.box(b, x0, 1.68, z0, x1, 1.72, z1, m)
    for q in ((x0, z0, x0 + 0.03, z1), (x1 - 0.03, z0, x1, z1), (x0, z0, x1, z0 + 0.03), (x0, z1 - 0.03, x1, z1)):
        car.box(b, q[0], 1.72, q[1], q[2], 2.0, q[3], m)
    brass = P.brass("#a67c34")
    for i in range(8):
        car.cyl(b, "x", (x0 + 0.33, 1.92 + 0.02 * (i % 2), z0 + 0.1 + i * 0.075), 0.026, 0.46, brass, P.disc(P.copper()), n=6, density=4, share="round")
    for i in range(7):  # the belt hangs over the edge
        car.cbox(b, x0 - 0.02 - 0.005 * i, 1.97 - i * 0.055, -5.95 + 0.01 * i, 0.05, 0.035, 0.24, brass, density=4, share="belt")
    rng = np.random.default_rng(3)
    for _ in range(22):  # spent cases on the floor along the walls
        x, z = rng.choice((-1, 1)) * rng.uniform(1.2, 1.75), rng.uniform(-5.0, 5.0)
        if abs(z) > 0.9:
            car.cbox(b, x, 1.263, z, 0.02, 0.02, 0.065, brass, rot=(0, rng.uniform(0, 180), 0), share="case", density=4)


def ring(car):
    """The turret ring: a geared rim on the roof, a hatch below it, and the ammunition chute."""
    b, y, z = "body", L.ROOF, -1.5
    steel = P.bare("#6b6860", 0.35)
    car.cyl(b, "y", (0, y + 0.03, z), 0.8, 0.06, steel, P.disc(P.iron("#3b3c38", 0.5)), n=16, caps=(True, False))
    car.cyl(b, "y", (0, y + 0.09, z), 0.66, 0.06, P.tread("#7b786f"), None, n=16)
    for i in range(12):
        t = i / 12 * 2 * np.pi
        car.cbox(b, np.cos(t) * 0.735, y + 0.075, z + np.sin(t) * 0.735, 0.05, 0.03, 0.05, BARE, share="bolt")
    # Seen from inside
    car.cyl(b, "y", (0, 4.21, z), 0.72, 0.08, steel, P.disc(P.iron("#33352f", 0.45)), n=16, caps=(False, True))
    car.cbox(b, 0, 4.16, z, 0.9, 0.03, 0.12, HAZ)
    car.cbox(b, 0.0, 4.14, z, 0.12, 0.04, 0.9, HAZ)
    for s in (-1, 1):
        car.strut(b, (s * 0.8, 4.2, z), (s * 2.18, 3.7, z), 0.08, RUSTY)
        car.cbox(b, s * 2.17, 3.7, z, 0.06, 0.3, 0.2, IRON)
    # Ammunition chute from the crates up to the ring
    car.pipe(b, [(1.75, 2.05, -5.3), (1.75, 3.7, -5.0), (1.2, 4.1, -4.2), (0.62, 4.16, -2.1)], 0.055, Mat.vents("#4d4b43", 2), BARE)


def walls(car):
    """Racks, belts, a chalk board with the watch list, first-aid, helmets, cables."""
    b = "body"
    T.cable_tray(car, 1.3, 0.0, 7.6, seed=31)
    T.cable_tray(car, -1.3, -5.2, 7.6, seed=32)
    # Chalk board on the front wall
    car.cbox(b, 1.4, 2.7, 7.68, 1.2, 0.85, 0.03, Mat.wood("#4a3420"))
    car.cbox(b, 1.4, 2.7, 7.66, 1.1, 0.75, 0.0, chalkboard(), faces=("back",), density=4)
    T.poster(car, "back", 7.7, -1.35, 2.75, 0.7, 0.8, targets(), tilt=-2)
    T.extinguisher(car, -0.95, 1.75, 7.58, 1)
    # Shotguns and tools either side of the doors
    for side, z in ((-1, 1.05), (1, -1.12)):
        x = side * 2.12
        car.cbox(b, side * 2.17, 2.3, z, 0.06, 0.07, 0.3, STOCK)
        car.cbox(b, side * 2.17, 1.55, z, 0.06, 0.07, 0.3, STOCK)
        for dz in (-0.08, 0.08):
            rifle(car, b, x, 1.42, z + dz, 1.2)
    for z, col in ((-1.15, "#7a2a1c"), ):
        T.pegboard(car, -1, -1.48, 1.6, -0.95, 2.6, seed=8)
    # Belts of ammunition hang between the windows
    brass = P.brass("#a67c34")
    for side, z in ((1, 3.2), (-1, 3.2), (1, -3.2), (-1, -3.2)):
        x = side * 2.12
        car.cbox(b, side * 2.16, 3.55, z, 0.08, 0.05, 0.5, STOCK)
        for j in (-0.13, 0.0, 0.13):
            for i in range(9 + int(j * 20)):
                car.cbox(b, x, 3.45 - i * 0.085, z + j, 0.035, 0.05, 0.1, brass, share="belt2", density=4)
    # Flare pistols and grenades on a shelf over the bench
    T.shelf(car, -1, 5.3, 7.0, 3.35, 0.26, 0)
    for i in range(6):
        car.cyl(b, "y", (-2.05, 3.46, 5.5 + i * 0.16), 0.045, 0.13, OLIVE, P.disc(BARE), n=6, caps=(True, False), density=4)
        car.cbox(b, -2.05, 3.55, 5.5 + i * 0.16, 0.05, 0.05, 0.03, BARE)
    for i in range(3):
        car.cyl(b, "y", (-2.05, 3.49, 6.55 + i * 0.13), 0.04, 0.2, Mat.painted("#a8301c", wear=0.2), P.disc(BARE), n=6, caps=(True, False), density=4)
    # Floor: grip strips and drag marks
    for z in np.arange(-4.8, 7.2, 0.8):
        car.box(b, -0.7, 1.25, z, 0.7, 1.256, z + 0.06, P.treadplate("#2a2926", 0.2, 3), faces=("top",))


def chalkboard():
    def paint(w, h, face, rng):
        from kit.materials import noise
        v = np.broadcast_to(P.hexc("#20261f"), (h, w, 3)) * (0.8 + 0.6 * noise(w, h, 12, rng, 3)[..., None])
        for i, line in enumerate(("NIGHT WATCH", "1 GUNNER", "2 DOORS", "3 ENGINE", "4 SLEEP")):
            t = P.glyphs(line)[:, :w - 6]
            y = 2 + i * 8
            if y + 7 < h:
                on = (t > 0) & (rng.random(t.shape) > 0.1)
                v[y:y + 7, 3:3 + t.shape[1]][on] = P.hexc("#c8c6b4") * rng.uniform(0.75, 1)
        return P.rgba(v)
    return paint


def targets():
    """A drawing of the things outside and where to hit them."""
    def paint(w, h, face, rng):
        from kit.materials import noise
        v = np.broadcast_to(P.hexc("#b0a27e"), (h, w, 3)) * (0.75 + 0.45 * noise(w, h, 9, rng, 4)[..., None])
        ink = P.hexc("#241a14")
        cx = w // 2
        for y in range(int(h * 0.3), int(h * 0.62)):
            r = int(w * 0.13)
            v[y, cx - r:cx + r] = ink
        yy, xx = np.mgrid[0:h, 0:w]
        v[(xx - cx) ** 2 + (yy - h * 0.22) ** 2 < (w * 0.10) ** 2] = ink
        for s in (-1, 1):
            for k in range(int(h * 0.36)):
                x, y = int(cx + s * (w * 0.13 + k * 0.35)), int(h * 0.33 + k * 0.55)
                if 0 <= x < w - 1 and y < h:
                    v[y, x:x + 2] = ink
                x, y = int(cx + s * w * 0.08), int(h * 0.62 + k * 0.8)
                if y < h:
                    v[y, x - 1:x + 2] = ink
        ring = np.abs(np.hypot(xx - cx, yy - h * 0.22) - w * 0.2) < 1
        v[ring] = P.hexc("#a3261a")
        t = P.glyphs("HEAD")
        v[2:9, 2:2 + t.shape[1]][t > 0] = P.hexc("#a3261a")
        return P.rgba(v)
    return paint


def embrasures(car):
    """Hinged steel shutters above each window, propped open, and welded bars across the aft right one."""
    b = "body"
    for side, name in ((1, "left"), (-1, "right")):
        for i, (a, e) in enumerate(L.WINDOWS):
            x = side * 2.52
            car.box(b, x, 3.40, a - 0.05, x + side * 0.04, 3.90, e + 0.05, P.iron("#5a5a4a", 0.6), rot=(0, 0, side * 42), pivot=(x, 3.44, (a + e) / 2))
            for z in (a + 0.1, e - 0.1):
                car.cbox(b, side * 2.53, 3.42, z, 0.09, 0.09, 0.12, IRON)
                car.strut(b, (side * 2.52, 2.95, z), (side * 2.80, 3.62, z), 0.02, BARE)
    a, e = L.WINDOWS[3]
    for y in (2.55, 2.85, 3.15):
        car.cbox(b, -2.53, y, (a + e) / 2, 0.05, 0.06, e - a + 0.3, RUSTY)


def rear(car):
    """Rear platform: tail lamps, floodlights, a warning board, tow chains."""
    b = "body"
    for s in (-1, 1):
        car.box(b, s * 1.9, 1.42, -8.0, s * 2.2, 1.78, -8.08, IRON)
        car.cyl("lamps_headlights", "z", (s * 2.05, 1.6, -8.1), 0.11, 0.05, P.lens("#ff2a18", "#ffd0c0", 0.4), P.disc(P.lens("#ff2a18", "#ffd0c0", 0.4)), n=10, caps=(False, True), density=3)
        car.cbox(b, s * 2.05, 1.76, -8.13, 0.28, 0.04, 0.14, IRON)
        # Floodlights on the roof edge
        car.cbox(b, s * 1.9, 4.66, -7.8, 0.12, 0.12, 0.12, IRON)
        car.box(b, s * 1.9 - 0.2, 4.62, -7.86, s * 1.9 + 0.2, 4.9, -7.62, P.iron("#33352f", 0.4))
        car.cbox("lamps_headlights", s * 1.9, 4.76, -7.87, 0.34, 0.22, 0.03, P.lens("#cfe4ff", "#ffffff", 0.4), density=3)
        for q in (-0.1, 0.0, 0.1):
            car.cbox(b, s * 1.9 + q, 4.76, -7.895, 0.015, 0.26, 0.015, IRON)
        T.conduit(car, [(s * 1.9, 4.66, -7.7), (s * 1.9, 4.61, -7.2), (s * 1.0, 4.61, -7.2)], 0.018, RUBBER)
        car.cable(b, (s * 0.7, 1.02, L.DECK - 0.02), (s * 1.9, 1.02, L.DECK - 0.02), 0.28, 0.03, BARE, n=7)
        T.sandbags(car, *((1.45, 1.25, -9.28, 2.15, 1.62, -8.75) if s > 0 else (-2.15, 1.25, -9.28, -1.45, 1.62, -8.75)), seed=40 + s)
    car.cbox("lamps_mains", 0, 3.8, -8.1, 0.3, 0.12, 0.12, P.lens("#ffb765", "#fff0cf", 0.45), density=3)
    car.cbox(b, 0, 3.89, -8.12, 0.38, 0.05, 0.22, IRON)
    car.cbox(b, 1.45, 2.95, -8.03, 0.95, 0.55, 0.04, P.iron("#6a6458", 0.5), mats={"back": P.label("STAY BACK|50 M", bg="#8a6a1c", fg="#17130c")})
    # Machine-gun post on the left rail: an empty pintle, and a spare wheel on the wall
    car.cyl(b, "z", (-1.45, 2.75, -8.06), 0.34, 0.08, P.tread(), P.wheel_face(), n=14, caps=(False, True))


def roof(car):
    """Walkway, ammunition boxes and tie points; the front half stays free for the cage, the ring for the turret."""
    b, y = "body", L.ROOF
    for a, e in T.split(0.2, 7.6, 2.5):
        car.box(b, -0.5, y, a + 0.03, 0.5, y + 0.04, e - 0.03, P.treadplate("#4b4a45"))
    car.box(b, -0.5, y, -7.6, 0.5, y + 0.04, -2.6, P.treadplate("#4b4a45"))
    T.sandbags(car, 0.95, y, -4.6, 1.5, y + 0.36, -2.9, seed=50)
    T.sandbags(car, 1.75, y, -2.6, 2.3, y + 0.36, -0.6, seed=51)
    T.sandbags(car, -2.3, y, -2.6, -1.75, y + 0.36, -0.6, seed=52)
    for x, z in ((-1.7, -4.4), (-1.7, -4.0)):
        T.ammo_box(car, x, y, z, 0.42, 0.26, 0.22)
    for x in (-2.3, 2.3):
        for z in (0.6, 2.1, 3.6, 5.1, 7.4):
            car.cbox(b, x, y + 0.03, z, 0.16, 0.06, 0.2, RUSTY)
