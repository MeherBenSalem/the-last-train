"""Carriage 2: where the crew lives. Bunks, a stove, a table with a radio, and what people carry with them."""
import numpy as np

import train_layout as L
from kit import Mat

from . import paint as P
from . import parts as T
from .common import Car, but
from .parts import BARE, DARK, HAZ, IRON, RUBBER, RUSTY

HOLES = [("left", 6.35, 2.32, 1.5, 0.95), ("right", -2.2, 1.8, 1.1, 0.8), ("left", 2.2, 1.8, 1.0, 0.8), ("right", 6.9, 2.5, 1.2, 1.2)]
F = L.FURNITURE["living"]
OAK, PINE = Mat.wood("#5f4630", planks=4), Mat.wood("#7a5e3d", planks=5)


def decorate(c):
    l, r = c["out_left"], c["out_right"]
    l.text((0, 4.14, 5.3), "CREW", T.CREAM, 3, wear=0.4)
    r.text((0, 4.14, -5.3), "CREW", T.CREAM, 3, wear=0.4)
    r.text((0, 1.80, -1.6), "STILL ALIVE", "#b8482c", 2, wear=0.15, spray=0.5)
    l.claws((0, 3.0, 1.45), 0.9)
    r.claws((0, 2.6, -5.4), 1.1)
    l.bullets(7, ((0, 1.4, -3.4), (0, 3.6, -1.4)))
    l.blood((0, 2.2, 0.98), 0.5)
    c["in_right"].text((0, 3.95, -1.35), "HOME", "#c98a52", 2, spray=0.2)


def build():
    car = Car("living", seed=3)
    s = T.Style("#5a4036", "#9c8450", "#445043", "#938b6d", "#4b4a46", 300, rust=0.52)
    c = T.canvases(s, L.WINDOWS, L.DOOR, decorate)
    T.shell(car, s, c, L.WINDOWS, L.DOOR, HOLES)
    T.lamp_bones(car)
    T.windows(car, L.WINDOWS)
    T.doors(car, L.DOOR, "#5f4c3e")
    T.end_door(car, "door_front", 1, "#544b3e")
    T.end_door(car, "door_rear", -1, "#544b3e")
    T.hatch(car, s, c)
    for x, z in ((0, 5.6), (0, 1.4), (0, -2.6), (0.3, -6.4)):
        T.ceiling_lamp(car, x, z)
    T.door_lamps(car)
    T.beacon_lamp(car, 0, 3.95, 7.55)
    T.beacon_lamp(car, 0, 3.95, -7.55)
    for z, blanket, seed in ((5.4, "#6b3a2c", 1), (-7.5, "#3d4c57", 2)):
        bunk(car, z, blanket, seed)
    stove(car)
    table(car)
    locker(car)
    corner(car)
    storage_wall(car)
    ceiling(car)
    walls(car)
    outside(car, s)
    T.underframe(car, "tank", 3)
    T.coupling(car, 1)
    T.coupling(car, -1)
    T.bogie(car, "bogie_f", 5.0, L.AXLES, L.WHEEL)
    T.bogie(car, "bogie_r", -5.0, L.AXLES, L.WHEEL)
    T.wear_and_tear(car, s, [
        ("right", -2.5, 1.3, 2.9, 1.7, 0.85), ("left", 2.5, -1.4, 2.0, 1.5, 0.75), ("left", 2.5, 6.4, 3.3, 1.9, 0.6), ("right", -2.5, -5.6, 1.9, 1.8, 0.5),
        ("right", -2.2, -2.2, 2.6, 1.3, 0.55), ("left", 2.2, 2.2, 2.6, 1.3, 0.4), ("left", 2.5, -6.6, 2.9, 2.0, 0.3)],
        [(1, -2.2, 1.8, 0.9, 0.9, 0.8), (-1, 5.5, 1.75, 1.1, 0.9, 0.6), (-1, -4.2, 1.7, 1.2, 0.9, 0.45), (1, 4.2, 1.75, 1.1, 0.9, 0.3)])
    return car


def bunk(car, z0, blanket, seed):
    """Two bunks one above the other on the left wall, slept in."""
    b, z1 = "body", z0 + (2.1 if z0 > 0 else 2.2)
    rng = np.random.default_rng(seed)
    post = P.iron("#4c4a43", 0.4)
    for z in (z0 + 0.03, z1 - 0.03):
        car.cbox(b, 1.34, 2.55, z, 0.06, 2.6, 0.06, post)
        car.cbox(b, 2.16, 2.55, z, 0.06, 2.6, 0.06, post)
        car.box(b, 1.34, 3.80, z - 0.02, 2.2, 3.85, z + 0.02, post)
    for low, frame_y, top in ((True, 1.48, 1.75), (False, 2.9, 3.1)):
        mat = Mat.cloth("#8b8168", 0.7)
        car.box(b, 1.3, frame_y - 0.08, z0, 1.36, frame_y + 0.08, z1, post)
        car.box(b, 1.36, frame_y - 0.02, z0 + 0.05, 2.19, frame_y + 0.02, z1 - 0.05, Mat.grate("#514f48", 3), faces=("top", "bottom"))
        car.box(b, 1.37, frame_y + 0.02, z0 + 0.06, 2.18, top - 0.03, z1 - 0.06, mat)
        # The blanket covers two thirds, hangs over the edge and is pushed back on the lower bunk
        cut = z0 + 0.62
        col = blanket if low else ("#5c5a3a" if seed == 1 else "#7b4a34")
        cloth = Mat.cloth(col, 0.5)
        car.box(b, 1.31, top - 0.03, cut, 2.18, top, z1 - 0.07, cloth)
        car.box(b, 1.285, top - (0.30 if low else 0.17), cut + 0.05, 1.315, top, z1 - 0.12, cloth)
        car.box(b, 1.32, top, cut - 0.06, 2.17, top + 0.05, cut + 0.12, Mat.cloth("#a39a80", 0.5))
        # Pillow
        car.box(b, 1.5, top - 0.03, z0 + 0.1, 2.1, top + 0.10, z0 + 0.46, Mat.cloth("#a89f86", 0.55), rot=(6, rng.uniform(-9, 9), 0))
    car.cbox(b, 1.85, 1.83, z1 - 0.32, 0.5, 0.14, 0.3, Mat.cloth("#4d5140", 0.5), rot=(0, 14, 0))  # folded coat
    # Under the lower bunk: a drawer, boots, a duffel bag
    car.box(b, 1.34, 1.27, z0 + 0.95, 1.37, 1.44, z1 - 0.12, OAK)
    car.cbox(b, 1.32, 1.36, (z0 + 0.95 + z1 - 0.12) / 2, 0.03, 0.03, 0.2, BARE)
    for dz in (0.28, 0.46):
        car.cbox(b, 1.34, 1.31, z0 + dz, 0.28, 0.1, 0.12, RUBBER)
        car.cbox(b, 1.42, 1.41, z0 + dz, 0.12, 0.16, 0.115, Mat.cloth("#3a2c20", 0.5))
    # Short ladder to the upper bunk
    for z in (z0 + 0.72, z0 + 1.04):
        car.cbox(b, 1.265, 2.3, z, 0.035, 1.5, 0.035, post)
    for i in range(4):
        car.cbox(b, 1.265, 1.72 + i * 0.36, z0 + 0.88, 0.03, 0.03, 0.32, post)
    # A curtain drawn half way along the upper bunk
    car.cbox(b, 1.33, 3.86, (z0 + z1) / 2, 0.025, 0.025, z1 - z0, BARE)
    zz = z0 + 0.1
    for i in range(5):
        car.box(b, 1.30 + 0.03 * (i % 2), 3.14, zz, 1.33 + 0.03 * (i % 2), 3.86, zz + 0.13, Mat.cloth("#66503a" if seed == 1 else "#4a5a55", 0.6))
        zz += 0.13
    # Photos and drawings by the pillow
    for i in range(5):
        T.poster(car, "right", 2.2, z0 + 0.35 + i * 0.27, 2.42 + (0.12 if i % 2 else 0) + rng.uniform(-0.03, 0.03), 0.17, 0.2, T.photo(seed * 10 + i), tilt=rng.uniform(-9, 9))
    T.poster(car, "right", 2.2, z0 + 1.2, 3.45, 0.5, 0.36, T.paper(5, "#b9ab88", None, True, seed), tilt=-3)


def stove(car):
    """A pot-bellied stove on a stone tray, with a kettle, a pipe through the roof and drying socks."""
    b, x, z = "body", -1.87, 3.2
    cast = P.iron("#23211f", 0.3)
    car.box(b, -2.19, 1.25, 2.83, -1.42, 1.31, 3.57, Mat.flat("#5c574f", 0.12))
    for dx in (-0.2, 0.2):
        for dz in (-0.2, 0.2):
            car.cbox(b, x + dx, 1.36, z + dz, 0.07, 0.12, 0.07, cast)
    car.cyl(b, "y", (x, 1.56, z), 0.29, 0.30, cast, None, n=12)
    car.cyl(b, "y", (x, 1.84, z), 0.32, 0.28, cast, P.disc(cast), n=12)
    car.cyl(b, "y", (x, 2.06, z), 0.28, 0.18, cast, P.disc(cast), n=12)
    car.cyl(b, "y", (x, 2.19, z), 0.33, 0.07, P.iron("#2e2b28", 0.4), P.disc(P.iron("#2e2b28", 0.4)), n=12)
    for y in (1.42, 1.71, 1.98):
        car.cyl(b, "y", (x, y, z), 0.335, 0.025, P.iron("#3a3632", 0.5), None, n=12)
    # The door faces the aisle; the coals show through its slots
    car.box(b, -1.56, 1.58, 3.03, -1.52, 1.90, 3.37, cast)
    car.box("lamps_fire", -1.518, 1.62, 3.07, -1.514, 1.86, 3.33, P.flame(), faces=("left",), density=3)
    for i in range(5):
        car.box(b, -1.512, 1.61, 3.075 + i * 0.058, -1.50, 1.87, 3.095 + i * 0.058, cast)
    car.box(b, -1.54, 1.36, 3.08, -1.50, 1.50, 3.32, cast)  # ash drawer
    car.box("lamps_fire", -1.498, 1.47, 3.1, -1.496, 1.49, 3.3, P.flame(), faces=("left",), density=4)
    car.cbox(b, -1.48, 1.74, 3.42, 0.05, 0.04, 0.1, P.brass())
    # Pipe with a damper, and a collar at the ceiling
    pipe = P.iron("#37332f", 0.55)
    car.cyl(b, "y", (-1.9, 3.22, 3.2), 0.10, 2.0, pipe, None, n=8)
    for y in (2.5, 3.1, 3.7):
        car.cyl(b, "y", (-1.9, y, 3.2), 0.115, 0.05, RUSTY, None, n=8)
    car.cyl(b, "y", (-1.9, 4.23, 3.2), 0.21, 0.04, IRON, P.disc(IRON), n=8, caps=(False, True))
    car.cbox(b, -1.77, 2.75, 3.2, 0.12, 0.03, 0.03, BARE)
    # Heat shield on the wall
    car.box(b, -2.195, 1.4, 2.84, -2.17, 3.3, 3.56, P.bare("#6d6a63", 0.45))
    # Kettle and pan
    k = P.iron("#5d6466", 0.25)
    car.cyl(b, "y", (-1.98, 2.31, 3.08), 0.12, 0.17, k, P.disc(k), n=8, caps=(True, False))
    car.strut(b, (-1.88, 2.30, 3.08), (-1.77, 2.40, 3.08), 0.035, k)
    car.cbox(b, -1.98, 2.47, 3.08, 0.02, 0.02, 0.22, DARK)
    for dz in (-0.1, 0.1):
        car.cbox(b, -1.98, 2.43, 3.08 + dz, 0.02, 0.09, 0.02, DARK)
    car.cyl(b, "y", (-1.78, 2.25, 3.36), 0.11, 0.05, cast, P.disc(P.iron("#191716", 0.2)), n=8, caps=(True, False))
    car.strut(b, (-1.68, 2.26, 3.36), (-1.45, 2.27, 3.42), 0.03, cast)
    # Poker and a coal bucket
    car.strut(b, (-1.55, 1.3, 2.86), (-1.62, 2.15, 2.86), 0.025, BARE)
    car.cyl(b, "y", (-1.60, 1.40, 3.72), 0.14, 0.28, P.iron("#55514a", 0.5), None, n=8)
    car.cbox(b, -1.60, 1.49, 3.72, 0.2, 0.06, 0.2, Mat.flat("#151312", 0.25))
    # Roof end of the chimney with its cowl
    car.cyl(b, "y", (-1.9, 4.86, 3.2), 0.13, 0.55, pipe, None, n=8)
    car.cyl(b, "y", (-1.9, 4.63, 3.2), 0.24, 0.07, RUSTY, P.disc(RUSTY), n=8, caps=(True, False))
    for dx, dz in ((-0.1, -0.1), (0.1, 0.1), (-0.1, 0.1), (0.1, -0.1)):
        car.cbox(b, -1.9 + dx, 5.13, 3.2 + dz, 0.02, 0.12, 0.02, IRON)
    car.cyl(b, "y", (-1.9, 5.19, 3.2), 0.2, 0.03, RUSTY, P.disc(RUSTY), n=8)


def table(car):
    """A folding table with the radio, a lantern and an unfinished meal."""
    b = "body"
    car.box(b, 1.6, 1.99, 2.85, 2.2, 2.05, 3.55, OAK)
    car.box(b, 1.6, 1.95, 2.85, 1.64, 1.99, 3.55, PINE)
    for z in (2.93, 3.47):
        car.strut(b, (1.68, 1.96, z), (2.18, 1.5, z), 0.035, BARE)
    # Radio: speaker, dial, aerial
    car.box(b, 1.98, 2.05, 3.16, 2.19, 2.36, 3.53, P.iron("#4b4f3b", 0.3), mats={"right": P.iron("#565a45", 0.25)})
    car.box(b, 1.972, 2.09, 3.18, 1.976, 2.25, 3.34, Mat.grate("#2c2d26", 3), faces=("right",), density=5)
    lampface = P.lit(P.screen(1, "#e8b05a", 1, ["88 FM"]), "#e8b05a", 0.3)
    car.box("lamps_instrument", 1.972, 2.27, 3.19, 1.974, 2.33, 3.50, lampface, faces=("right",), density=6)
    for z in (3.39, 3.47):
        car.cyl(b, "x", (1.965, 2.16, z), 0.03, 0.03, P.brass(), P.disc(P.brass()), n=6, caps=(False, True), density=5)
    car.strut(b, (2.12, 2.36, 3.5), (2.15, 2.86, 3.58), 0.012, BARE)
    # Lantern
    car.cyl(b, "y", (1.75, 2.08, 3.0), 0.075, 0.05, P.brass(), P.disc(P.brass()), n=8, caps=(True, False))
    car.cbox("lamps_fire", 1.75, 2.19, 3.0, 0.09, 0.15, 0.09, P.lens("#ffb04a", "#fff2c8", 0.5), density=4)
    car.cyl(b, "y", (1.75, 2.29, 3.0), 0.07, 0.05, P.brass(), P.disc(P.brass()), n=8)
    for dx, dz in ((-0.06, 0), (0.06, 0), (0, -0.06), (0, 0.06)):
        car.cbox(b, 1.75 + dx, 2.19, 3.0 + dz, 0.012, 0.18, 0.012, P.brass())
    # Mugs, a tin with a spoon, playing cards
    for x, z, col in ((1.72, 3.34, "#7a2a1c"), (1.88, 3.02, "#4a5a63")):
        car.cyl(b, "y", (x, 2.09, z), 0.04, 0.09, Mat.painted(col, wear=0.3), P.disc(Mat.flat("#1d120b", 0.1)), n=8, caps=(True, False), density=4)
        car.cbox(b, x, 2.09, z + 0.05, 0.015, 0.05, 0.03, Mat.painted(col, wear=0.3))
    car.cyl(b, "y", (1.70, 2.085, 3.17), 0.045, 0.08, P.bare("#8d897d", 0.3), P.disc(Mat.flat("#6b3a1d", 0.2)), n=8, caps=(True, False), density=4)
    car.strut(b, (1.70, 2.10, 3.17), (1.66, 2.22, 3.20), 0.012, BARE)
    for i in range(4):
        car.cbox(b, 1.84 + 0.035 * i, 2.054, 3.42 + 0.012 * (i % 2), 0.055, 0.002, 0.085, Mat.flat("#c9c0a8", 0.04), rot=(0, 20 * i - 30, 0), faces=("top",), density=5)
    # Tins above, map and tally on the wall
    T.shelf(car, 1, 2.86, 3.54, 3.05, 0.26, 5, seed=4)
    T.poster(car, "right", 2.2, 3.2, 2.66, 0.62, 0.52, T.route_map())
    # Two crates to sit on would block the aisle, so there is one folding stool under the table
    car.box(b, 1.72, 1.62, 3.05, 2.08, 1.66, 3.38, Mat.cloth("#5a5138", 0.5))
    for z in (3.07, 3.36):
        car.strut(b, (1.74, 1.62, z), (2.06, 1.26, z), 0.03, BARE)
        car.strut(b, (2.06, 1.62, z), (1.74, 1.26, z), 0.03, BARE)


def locker(car):
    """The supply locker: a steel cabinet with a medical cross and a loose door."""
    b = "body"
    x0, y0, z0, x1, y1, z1 = F["locker"]
    m = P.iron("#65594a", 0.5)
    car.box(b, x0 + 0.04, y0 + 0.06, z0, x1, y1, z1, m)
    car.box(b, x0 + 0.08, y0, z0 + 0.04, x1, y0 + 0.06, z1 - 0.04, DARK)
    zm = (z0 + z1) / 2
    for a, e, t in ((z0 + 0.03, zm - 0.015, "SUPPLY"), (zm + 0.015, z1 - 0.03, "MEDICAL")):
        car.box(b, x0, y0 + 0.1, a, x0 + 0.04, y1 - 0.04, e, P.iron("#75684f", 0.4))
        T.sign(car, "right", x0, (a + e) / 2, 2.36, 0.46, t, bg="#8a7c60", fg="#2a2018")
        for y in (y1 - 0.18, y1 - 0.24, y1 - 0.30, y1 - 0.36):
            car.box(b, x0 - 0.012, y, a + 0.14, x0, y + 0.025, e - 0.14, DARK)
    white = Mat.painted("#c9c2ae", wear=0.3)
    car.box(b, x0 - 0.008, 2.55, zm + 0.17, x0 - 0.002, 2.87, zm + 0.49, white, faces=("right",))
    red = Mat.painted("#9c2417", wear=0.25)
    car.box(b, x0 - 0.014, 2.67, zm + 0.20, x0 - 0.010, 2.75, zm + 0.46, red, faces=("right",))
    car.box(b, x0 - 0.016, 2.58, zm + 0.29, x0 - 0.012, 2.84, zm + 0.37, red, faces=("right",))
    for z in (zm - 0.07, zm + 0.07):
        car.cbox(b, x0 - 0.03, 2.1, z, 0.04, 0.26, 0.035, BARE)
    car.cbox(b, x0 - 0.04, 2.02, zm, 0.05, 0.10, 0.08, P.brass())
    T.lamp(car, "locker", "mains", x0 - 0.01, 3.0, zm - 0.45, 0.03, "right", "#4be06a")
    # On top: a suitcase, blankets, a helmet
    car.box(b, 1.62, y1, z0 + 0.08, 2.12, y1 + 0.22, z0 + 0.66, Mat.cloth("#5b3a25", 0.4))
    car.cbox(b, 1.62, y1 + 0.11, z0 + 0.37, 0.03, 0.04, 0.14, P.brass())
    car.box(b, 1.66, y1, z0 + 0.74, 2.15, y1 + 0.12, z1 - 0.08, Mat.cloth("#6a6b50", 0.4))
    car.box(b, 1.68, y1 + 0.12, z0 + 0.76, 2.13, y1 + 0.23, z1 - 0.1, Mat.cloth("#7b4a34", 0.4))
    # Barricade: planks nailed over the window behind it
    for y, t in ((2.98, 4), (3.24, -5)):
        car.cbox(b, 2.17, y, -4.3, 0.03, 0.14, 1.6, PINE, rot=(t, 0, 0))


def corner(car):
    """Crates by the window and the pantry in the rear corner."""
    b = "body"
    T.crate(car, -2.2, 1.25, -3.58, -1.5, 1.72, -2.82, text="TINS")
    T.crate(car, -2.18, 1.72, -3.42, -1.62, 2.05, -2.9, "#6b5a3c", text="FLOUR")
    car.cbox(b, -1.95, 2.13, -3.15, 0.2, 0.16, 0.28, Mat.cloth("#8a7a5a", 0.4), rot=(0, 12, 0))
    # Pantry: open shelves, a water barrel with a tap
    x0, y0, z0, x1, y1, z1 = F["pantry"]
    car.box(b, x0, y0, z0, x1, y0 + 0.08, z1, OAK)
    car.box(b, x0, y1 - 0.05, z0, x1, y1, z1, OAK)
    car.box(b, x0, y0, z0, x1, y1, z0 + 0.04, OAK)
    car.box(b, x0, y0 + 0.5, z0, x1, y0 + 0.54, z1, PINE)
    for x in (x0 + 0.02, x1 - 0.02):
        car.cbox(b, x, (y0 + y1) / 2, z1 - 0.02, 0.05, y1 - y0, 0.05, OAK)
    rng = np.random.default_rng(8)
    for y in (y0 + 0.08, y0 + 0.54):
        x = x0 + 0.1
        while x < x1 - 0.14:
            w, h = rng.uniform(0.1, 0.17), rng.uniform(0.14, 0.32)
            col = ("#8a4a2a", "#6e7c5a", "#a08a4e", "#5a6a74", "#8c8676")[int(rng.integers(0, 5))]
            for z in (z1 - 0.13, z1 - 0.42):
                car.cyl(b, "y", (x + w / 2, y + h / 2, z), w / 2, h, P.iron(col, 0.2), P.disc(P.bare("#8f8b80", 0.2)), n=8, caps=(True, False))
            x += w + 0.03
    T.barrel(car, -1.95, y1, -7.32, 0.2, 0.5, "#4a5a5c")
    car.cbox(b, -1.72, y1 + 0.12, -7.32, 0.1, 0.04, 0.04, P.brass())
    car.cyl(b, "y", (-1.56, y1 + 0.08, -7.1), 0.12, 0.16, P.iron("#6f6b60", 0.3), P.disc(P.iron("#3a3733", 0.3)), n=8, caps=(True, False))
    for i, l in enumerate((0.26, 0.32, 0.22)):  # pans on hooks
        z = -7.69
        x = 1.0 + i * 0.0
        car.cyl(b, "z", (-0.98 - i * 0.24, 2.92, z), 0.09 + 0.015 * i, 0.03, P.iron("#2b2927", 0.3), P.disc(P.iron("#3a3835", 0.3)), n=8, caps=(True, False))
        car.cbox(b, -0.98 - i * 0.24, 3.12, z, 0.03, l, 0.02, P.iron("#2b2927", 0.3))
    car.cbox(b, -1.22, 3.27, -7.68, 0.8, 0.04, 0.03, OAK)


def storage_wall(car):
    """Bare wall where the storage upgrade goes: chalk outline, brackets, an old mattress strapped flat."""
    b = "body"
    for z in (4.75, 5.6, 6.45):
        for y in (1.9, 2.75):
            car.cbox(b, -2.17, y, z, 0.05, 0.08, 0.14, RUSTY)
    chalk = Mat.flat("#a9a48f", 0.2, edges=False)
    for q in ((1.45, 1.47, 5.12, 6.62), (3.42, 3.44, 5.12, 6.62), (1.45, 3.44, 5.12, 5.14), (1.45, 3.44, 6.60, 6.62)):
        car.box(b, -2.194, q[0], q[2], -2.192, q[1], q[3], chalk, faces=("left",))
    T.poster(car, "left", -2.2, 5.85, 2.45, 0.7, 0.3, P.label("STORAGE|GOES HERE", bg="#8f856a", fg="#2a2018"), tilt=4)
    # Dart board and a coat rack further back on the same side
    x = -2.18
    car.cyl(b, "x", (x + 0.02, 2.95, -1.18), 0.2, 0.05, DARK, P.disc(board()), n=12, caps=(True, False))
    for y, z in ((3.02, -1.22), (2.90, -1.10)):
        car.cbox(b, x + 0.09, y, z, 0.1, 0.012, 0.012, Mat.flat("#a32a1c", 0.05))
    car.box(b, x, 3.2, -6.72, x + 0.03, 3.28, -5.05, OAK)
    for i, (col, l, w) in enumerate((("#4a4a35", 1.05, 0.34), ("#5b3324", 0.85, 0.3), ("#33404a", 1.0, 0.32))):
        z = -5.3 - i * 0.08 - i * 0.0
        z = (1.15, 1.42, -1.42)[i]
        car.cbox(b, x + 0.06, 3.3, z, 0.1, 0.03, 0.03, P.brass())
        cloth = Mat.cloth(col, 0.55)
        car.cbox(b, x + 0.10, 3.26 - l / 2, z, 0.13, l, w, cloth, rot=(0, 0, 2))
        car.cbox(b, x + 0.10, 3.20, z, 0.16, 0.12, w + 0.12, cloth)
        for s in (-1, 1):
            car.cbox(b, x + 0.11, 3.2 - l * 0.38, z + s * (w / 2 + 0.05), 0.1, l * 0.72, 0.1, cloth, rot=(s * 4, 0, 0))
    # Gas masks between door and window
    for z in (1.02,):
        car.cbox(b, 2.12, 2.9, z, 0.12, 0.2, 0.17, RUBBER)
        for s in (-1, 1):
            car.cyl(b, "x", (2.05, 2.94, z + s * 0.045), 0.035, 0.03, P.brass(), P.disc(P.lens("#4a5a50", "#8a9a90", 0.6)), n=6, caps=(False, True), density=5)
        car.cyl(b, "x", (2.02, 2.83, z), 0.045, 0.09, P.bare(), P.disc(IRON), n=6, caps=(False, True))


def board():
    def paint(w, h, face, rng):
        r, a = P.polar(w, h)
        k = (np.floor((a + np.pi) / (2 * np.pi) * 20).astype(int) % 2)[..., None]
        v = np.where(k > 0, P.hexc("#b8aa84"), P.hexc("#1d1b19")) * 1.0
        ring = ((r > 0.5) & (r < 0.58)) | ((r > 0.84) & (r < 0.92))
        v[ring] = np.where(k > 0, P.hexc("#8a2418"), P.hexc("#3e5a38"))[ring]
        v[r < 0.12] = P.hexc("#8a2418")
        v[r > 0.95] = P.hexc("#1d1b19")
        return P.rgba(v)
    return paint


def ceiling(car):
    """String lights, washing on a line, cables, a slow fan and nets with gear."""
    b = "body"
    T.cable_tray(car, 1.05, -7.4, 7.5, seed=3)
    T.conduit(car, [(-1.35, 4.2, 7.5), (-1.35, 4.2, -5.2)], 0.025)
    for z in (-4.0, -1.1, 1.9, 4.8):
        car.cbox(b, -1.35, 4.22, z, 0.1, 0.06, 0.05, IRON)
    warm = P.lens("#ffb765", "#fff3d6", 0.5)
    for x, z0, z1 in ((0.72, 0.6, 7.3), (-0.95, -7.2, 2.6)):  # string lights, swagged between hooks
        n = int((z1 - z0) / 1.1)
        for i in range(n):
            a, e = z0 + (z1 - z0) * i / n, z0 + (z1 - z0) * (i + 1) / n
            car.cable(b, (x, 4.21, a), (x, 4.21, e), 0.13, 0.008, RUBBER, n=4)
            for t in (0.12, 0.37, 0.63, 0.88):
                y = 4.21 - 4 * 0.13 * t * (1 - t)
                car.cbox("lamps_mains", x, y - 0.05, a + (e - a) * t, 0.05, 0.07, 0.05, warm, density=4, share="fairy")
    # Washing line across the aisle, high enough to walk under
    for z in (-4.05,):
        car.cable(b, (2.15, 4.0, z), (-2.15, 4.0, z), 0.10, 0.008, Mat.cloth("#8b8168"), n=5)
        for x, w, h, col in ((1.35, 0.42, 0.42, "#7d7a63"), (-0.95, 0.36, 0.48, "#5d3428"), (-1.55, 0.2, 0.34, "#a39a80"), (-1.82, 0.18, 0.34, "#a39a80")):
            y = 3.95 - 0.09 * (1 - (x / 2.15) ** 2)
            car.cbox(b, x, y - h / 2, z, w, h, 0.02, Mat.cloth(col, 0.5), rot=(3, 0, 0))
    # Slow ceiling fan by the stove
    car.cyl(b, "y", (0, 4.18, 3.5), 0.09, 0.14, IRON, P.disc(IRON), n=8, caps=(False, True))
    f = car.bone("fan_ceiling", pivot=(0, 4.12, 3.5))
    car.rig[f] = dict(type="spin", key="power", axis="y", rate=95)
    for turn in (0, 90):
        car.cbox(f, 0, 4.12, 3.5, 0.13, 0.02, 1.3, OAK, rot=(0, turn, 0))
    # Cargo net against the ceiling with bedrolls
    for i, col in enumerate(("#5c5a3a", "#6b3a2c", "#4a5560")):
        z = 6.25 + 0.3 * i
        car.cyl(b, "x", (-1.05, 4.1, z), 0.125, 1.0, Mat.cloth(col, 0.4), P.disc(Mat.cloth(col, 0.7)), n=8)
        for x in (-1.4, -0.7):
            car.cbox(b, x, 4.1, z, 0.04, 0.265, 0.265, RUBBER, faces=("left", "right", "bottom", "front", "back"))
    car.cbox(b, -1.05, 3.955, 6.55, 1.25, 0.0, 1.05, Mat.grate("#4f4a3a", 4), faces=("top", "bottom"))


def walls(car):
    b = "body"
    # Blankets as curtains at the windows, pushed aside
    for side in (1, -1):
        for i, (a, e) in enumerate(L.WINDOWS):
            if (side > 0 and i == 3) or (side < 0 and i in (0, 3)):
                continue
            x = side * 2.17
            car.cbox(b, side * 2.13, 3.47, (a + e) / 2, 0.02, 0.02, e - a + 0.3, BARE)
            col = ("#6d5538", "#5b3328", "#4b5746")[(i + (side > 0)) % 3]
            for j in range(3):
                car.box(b, x - 0.02 * (j % 2) * side, 2.2, a - 0.12 + j * 0.09, x - side * 0.05 - 0.02 * (j % 2) * side, 3.47, a - 0.03 + j * 0.09, Mat.cloth(col, 0.6))
    # Guitar on the wall between door and window, left side
    x, z = 2.14, -1.18
    wood = Mat.wood("#8a5426", planks=2)
    car.cbox(b, x, 1.95, z, 0.09, 0.34, 0.36, wood)
    car.cbox(b, x, 2.22, z, 0.09, 0.26, 0.28, wood)
    car.cbox(b, x - 0.05, 2.12, z, 0.005, 0.11, 0.11, Mat.flat("#120d0a", 0.1), faces=("right",))
    car.cbox(b, x - 0.045, 2.66, z, 0.04, 0.66, 0.06, Mat.wood("#3a2416"))
    car.cbox(b, x - 0.04, 3.04, z, 0.04, 0.14, 0.1, Mat.wood("#5f3a1c"))
    # Shelf with books between the aft windows on the left
    T.shelf(car, 1, -3.45, -2.95, 2.75, 0.2, 3, seed=9)
    # Rug, posters, extinguisher
    rug = Mat.cloth("#43261f", 0.7)
    car.box(b, -0.68, 1.25, 1.2, 0.72, 1.262, 4.6, rug, faces=("top", "front", "back", "left", "right"))
    for zz, w, col in ((1.28, 0.05, "#7d6a42"), (1.40, 0.12, "#2c3436"), (1.58, 0.04, "#7d6a42"), (4.18, 0.04, "#7d6a42"), (4.28, 0.12, "#2c3436"), (4.46, 0.05, "#7d6a42")):
        car.box(b, -0.66, 1.262, zz, 0.70, 1.266, zz + w, Mat.cloth(col, 0.6), faces=("top",))
    for k in range(5):
        car.cbox(b, 0.02, 1.264, 1.98 + k * 0.46, 0.34, 0.004, 0.34, Mat.cloth("#6b5838" if k % 2 else "#2c3436", 0.6), rot=(0, 45, 0), faces=("top",))
    T.poster(car, "left", -2.2, -2.2, 3.7, 0.95, 0.42, P.label("NO ONE|LEFT BEHIND", bg="#a2946f", fg="#4a1c14"))
    T.poster(car, "back", 7.7, 1.15, 2.7, 0.55, 0.75, T.paper(14, title="ORDERS", seed=3), tilt=3)
    T.poster(car, "back", 7.7, -1.25, 2.6, 0.6, 0.8, T.paper(4, marks=True, title="DAYS", seed=5), tilt=-2)
    T.poster(car, "front", -7.7, 1.0, 2.7, 0.8, 0.6, T.route_map(), tilt=-2)
    T.extinguisher(car, -0.95, 1.75, 7.58, 1)
    T.pegboard(car, -1, 1.02, 2.2, 1.03, 2.3, tools=False)
    # Drinking water can and firewood by the stove
    T.jerrycan(car, -2.02, 1.25, 4.1, "#3f5a66", turn=1)
    for i, (y, z) in enumerate(((1.31, 2.42), (1.31, 2.56), (1.31, 2.70), (1.43, 2.49), (1.43, 2.63), (1.55, 2.56))):
        car.cyl(b, "x", (-1.95, y, z), 0.065, 0.42, Mat.wood("#4a3420", planks=2), P.disc(Mat.wood("#9a7a4e", planks=2)), n=6)


def outside(car, s):
    """What the crew bolted on: roof luggage, a water tank, a rack with spare rails, painted patches."""
    b, y = "body", L.ROOF
    # Walk boards along the roof
    for x in (-0.42, 0.42):
        for a, e in T.split(-7.6, 7.6, 2.6):
            car.box(b, x - 0.2, y + 0.03, a + 0.03, x + 0.2, y + 0.07, e - 0.03, Mat.wood("#5a4630", planks=3))
    for z in np.arange(-7.2, 7.6, 1.8):
        car.box(b, -0.7, y, z - 0.04, 0.7, y + 0.03, z + 0.04, RUSTY)
    # Low roof rack at the front left with roped luggage, clear of the walk line
    for z in (4.0, 6.8):
        car.box(b, 1.2, y, z - 0.03, 2.35, y + 0.05, z + 0.03, IRON)
    car.box(b, 2.28, y, 3.95, 2.34, y + 0.22, 6.85, IRON)
    for x0, z0, x1, z1, h, col in ((1.35, 4.1, 2.2, 4.9, 0.24, "#5b4a32"), (1.4, 5.0, 2.2, 5.5, 0.18, "#4b3a2a"), (1.3, 5.6, 2.2, 6.7, 0.26, "#4f5442")):
        car.box(b, x0, y + 0.05, z0, x1, y + 0.05 + h, z1, Mat.cloth(col, 0.6))
        car.box(b, x0 - 0.01, y + 0.05, (z0 + z1) / 2 - 0.02, x1 + 0.01, y + 0.065 + h, (z0 + z1) / 2 + 0.02, Mat.cloth("#8b7a52", 0.4))
    # Rooftop water tank, right rear
    car.box(b, -2.3, y, -4.4, -1.35, y + 0.34, -2.2, P.iron("#4d585b", 0.6))
    for z in (-4.0, -3.3, -2.6):
        car.box(b, -2.33, y, z - 0.03, -1.32, y + 0.37, z + 0.03, RUSTY)
    car.cyl(b, "y", (-1.8, y + 0.38, -3.0), 0.12, 0.08, BARE, P.disc(BARE), n=8, caps=(True, False))
    # Laundry of patches: riveted plates over old holes
    for side, z, yy, w, h in ((1, 5.4, 1.75, 0.8, 0.6), (-1, 2.2, 1.75, 0.9, 0.5), (1, -5.9, 3.75, 0.7, 0.4), (-1, -3.2, 3.6, 0.5, 0.7)):
        car.cbox(b, side * 2.52, yy, z, 0.04, h, w, P.iron("#6a6458", 0.6), rot=(3, 0, 0))
    # Bicycle-style spare parts would snag; a spare coupler and chain hang below the rear end instead
    car.cable(b, (1.4, 1.02, -8.03), (2.1, 1.02, -8.03), 0.22, 0.025, BARE, n=5)
