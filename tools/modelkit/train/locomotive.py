"""Carriage 0: the diesel. Cab in front, engine room behind."""
import numpy as np

import train_layout as L
from kit import Mat
from kit.materials import hexc

from . import paint as P
from . import parts as T
from .common import Car, but
from .parts import BARE, DARK, HAZ, IRON, RUBBER, RUSTY

HOLES = [("left", 1.3, 2.75, 1.5, 1.2), ("right", 7.05, 2.75, 1.05, 1.0), ("left", -6.2, 2.4, 1.3, 1.1)]
GREEN = "#4d6154"


def decorate(c):
    l, r = c["out_left"], c["out_right"]
    l.text((0, 3.72, 2.75), "LT-07", T.CREAM, 5, wear=0.4)
    r.text((0, 3.72, -0.2), "LT-07", T.CREAM, 5, wear=0.4)
    l.text((0, 1.82, 2.6), "NORTHERN FREIGHT", "#a79a7c", 1, wear=0.3)
    r.text((0, 1.82, 0.4), "NORTHERN FREIGHT", "#a79a7c", 1, wear=0.3)
    l.claws((0, 3.1, -2.6), 0.9)
    r.claws((0, 3.3, 2.4), 1.0)
    l.bullets(9, ((0, 1.4, -3.2), (0, 3.6, -1.8)))
    r.bullets(12, ((0, 1.4, 1.2), (0, 3.9, 3.2)))
    r.blood((0, 2.0, 5.0), 0.45)
    c["roof"].soot((-1.5, 4.6, -1.7), 2.4, 0.9)
    c["out_front"].text((-0.36, 4.10, 0), "07", T.CREAM, 1)
    c["in_right"].text((0, 3.9, 4.6), "KEEP IT ROLLING", "#c9bf9d", 1, spray=0.2)


def build():
    car = Car("locomotive", seed=1)
    s = T.Style("#46534a", "#b07a24", "#3a4a42", "#8a8871", "#4c4b47", 100, rust=0.5, roof="#33363a")
    c = T.canvases(s, L.LOCO_WINDOWS, L.LOCO_DOOR, decorate)
    T.shell(car, s, c, L.LOCO_WINDOWS, L.LOCO_DOOR, HOLES, front=False, hatch=False)
    T.lamp_bones(car)
    T.windows(car, L.LOCO_WINDOWS)
    T.doors(car, L.LOCO_DOOR, "#4d5a4f", single=True)
    T.end_door(car, "door_rear", -1, "#4a4d47")
    nose(car, c, s)
    outside(car, s)
    roof(car, s)
    engine(car)
    engine_room(car)
    cab(car, c)
    T.underframe(car, "loco")
    T.coupling(car, -1)
    T.coupling(car, 1, front_of_train=True)
    T.bogie(car, "bogie_f", 5.0, L.LOCO_AXLES, L.LOCO_WHEEL, loco=True)
    T.bogie(car, "bogie_r", -5.0, L.LOCO_AXLES, L.LOCO_WHEEL, loco=True)
    T.wear_and_tear(car, s, [
        ("left", 2.5, -2.4, 2.9, 1.6, 0.85), ("right", -2.5, 1.6, 3.0, 1.9, 0.75), ("front", 8.0, -1.1, 1.9, 1.5, 0.66), ("left", 2.5, 5.7, 1.9, 1.3, 0.5),
        ("right", -2.5, -5.9, 2.4, 1.8, 0.45), ("left", 2.5, 1.2, 2.6, 2.4, 0.35), ("right", -2.2, 5.0, 3.4, 1.4, 0.5), ("front", 8.0, 1.3, 2.1, 1.3, 0.3)],
        [(-1, 2.0, 2.0, 0.9, 1.0, 0.8), (1, -2.5, 1.85, 0.8, 0.9, 0.6), (-1, -6.2, 2.0, 1.1, 1.1, 0.5), (1, 5.8, 1.8, 0.9, 0.8, 0.3)])
    return car


def nose(car, c, s):
    b = "body"
    o, n = c["out_front"], c["in_front"]
    edge = P.iron(s.body, 0.5)
    for q in ((-2.5, L.FLOOR, 7.7, 0, 2.45, 8), (0, L.FLOOR, 7.7, 2.5, 2.45, 8), (-2.5, 3.75, 7.7, 0, L.CEIL, 8), (0, 3.75, 7.7, 2.5, L.CEIL, 8),
              (-2.5, 2.45, 7.7, -2.2, 3.75, 8), (2.2, 2.45, 7.7, 2.5, 3.75, 8)):
        m = {"front": o.piece(*q), "back": n.piece(*q)}
        if q[3] == 2.5:
            m["left"] = c["out_left"].piece(*q)
        if q[0] == -2.5:
            m["right"] = c["out_right"].piece(*q)
        car.box(b, *q, edge, mats=m)
    # Windscreen: two panes, a pillar, a frame with a visor, wipers
    w, k = car.bone("windscreen"), car.bone("windscreen_broken")
    car.rig[w], car.rig[k] = dict(type="show", part="windscreen", when="closed"), dict(type="show", part="windscreen", when="open")
    for x0, x1, crack in ((-2.2, -0.05, None), (0.05, 2.2, (0.7, 0.35))):
        car.box(w, x0, 2.45, 7.84, x1, 3.75, 7.86, P.dirty_glass(alpha=0.16, dirt=0.42, cracks=1 if crack else 0, crack_from=crack), faces=("front", "back"))
        car.box(k, x0, 2.45, 7.84, x1, 3.75, 7.86, P.shards(), faces=("front", "back"))
    car.box(b, -0.05, 2.45, 7.78, 0.05, 3.75, 7.94, IRON)
    car.frame(b, "front", -2.2, 2.45, 2.2, 3.75, 8.0, 0.09, 0.06, IRON)
    car.frame(b, "back", -2.2, 2.45, 2.2, 3.75, 7.7, 0.06, 0.04, IRON)
    car.box(b, -2.35, 3.86, 8.0, 2.35, 3.91, 8.34, P.iron(s.body, 0.6), rot=(12, 0, 0), pivot=(0, 3.9, 8.0))
    for x, d in ((1.15, 1), (-1.15, -1)):
        v = car.bone("wiper_" + ("l" if d > 0 else "r"), pivot=(x, 2.52, 8.03))
        car.rig[v] = dict(type="wiper", axis="z", **{"from": -52 * d, "to": 48 * d})
        car.cbox(v, x, 2.86, 8.05, 0.03, 0.72, 0.025, DARK)
        car.cbox(v, x, 3.10, 8.03, 0.045, 0.9, 0.02, RUBBER)
        car.cyl(b, "z", (x, 2.52, 8.03), 0.05, 0.07, IRON, P.disc(BARE), n=6, caps=(True, False))
    # Lamps
    for x in (-1.55, 1.55):
        car.cyl(b, "z", (x, 1.95, 8.04), 0.27, 0.12, IRON, None, n=12)
        car.cyl(b, "z", (x, 1.95, 8.10), 0.24, 0.06, BARE, None, n=12)
        car.cbox("lamps_headlights", x, 1.95, 8.125, 0.44, 0.44, 0, P.disc(P.lens("#ffdf9e", "#fffdf2", 0.5)), faces=("front",), density=4)
        car.cbox(b, x, 1.55, 8.05, 0.2, 0.16, 0.1, IRON)
        car.cbox("lamps_emergency", x, 1.55, 8.11, 0.14, 0.1, 0.03, P.lens("#ff2a18", "#ffb0a0", 0.4), density=4)
    car.box(b, -0.5, 4.12, 8.0, 0.5, 4.62, 8.1, P.iron(s.body, 0.55))
    car.cyl(b, "z", (0, 4.36, 8.12), 0.25, 0.08, IRON, None, n=12)
    car.cbox("lamps_headlights", 0, 4.36, 8.165, 0.44, 0.44, 0, P.disc(P.lens("#ffdf9e", "#fffdf2", 0.5)), faces=("front",), density=4)
    for x in (-1.25, 1.25):  # number boards
        car.cbox(b, x, 4.36, 8.05, 0.62, 0.26, 0.1, IRON)
        car.cbox("lamps_headlights", x, 4.36, 8.105, 0.54, 0.2, 0.01, P.lit(P.label("LT-07", fg="#fff2cf", bg="#17130f"), "#ffd890", 0.8), faces=("front",), density=4)
    # Grille, chevrons, handrails, steps
    car.box(b, -1.05, 1.42, 8.0, 1.05, 2.3, 8.07, P.iron(s.body, 0.6), mats={"front": P.grille("#2f3130", 5, open_=False, frame=3)})
    car.box(b, -0.28, 1.72, 8.07, 0.28, 2.02, 8.1, P.label("07", fg="#e0d3a8", bg="#3b2019", scale=1), density=2)
    for x in (-2.38, 2.38):
        car.cbox(b, x, 3.1, 8.09, 0.045, 1.5, 0.045, P.bare("#8a8063", 0.25))
        for y in (2.4, 3.8):
            car.cbox(b, x, y, 8.05, 0.05, 0.05, 0.1, IRON)
    car.box(b, -1.9, 0.35, 8.0, 1.9, 1.4, 8.42, P.iron("#2c2b29", 0.5))
    car.box(b, -1.9, 0.35, 8.42, 1.9, 1.4, 8.5, Mat.hazard(width=9, wear=0.55))
    for x in (-1.32, 1.32):  # buffers
        car.cyl(b, "z", (x, 1.02, 8.62), 0.13, 0.26, BARE, None, n=8)
        car.cyl(b, "z", (x, 1.02, 8.78), 0.27, 0.08, IRON, P.disc(P.bare("#6d6860", 0.5)), n=12, caps=(True, True))
    for x in (-1.75, 1.75):
        for y in (0.45, 0.75):
            car.cbox(b, x, y, 8.56, 0.42, 0.04, 0.2, P.treadplate("#5a574f"))
    old = car.bone("cowcatcher")  # what is left of it; the plow replaces it
    car.rig[old] = dict(type="unless", mount="0/mount_plow")
    for x in (-1.0, 0, 1.0):
        car.strut(old, (x, 0.42, 8.5), (x * 0.8 + 0.1, 0.14, 8.86), 0.09, RUSTY)
    car.box(old, -1.1, 0.12, 8.84, 0.95, 0.22, 8.92, RUSTY)


def outside(car, s):
    b = "body"
    body = P.iron(s.body, 0.6)
    for side, name in ((1, "left"), (-1, "right")):
        x = side * 2.5
        # Radiator louvres at the back (right side only: the left has the wall that can tear)
        if side < 0:
            car.box(b, x, 1.55, -7.3, x + side * 0.08, 3.95, -5.05, body, mats={name: P.grille("#3a3f3b", 5, open_=False, frame=3)})
            car.box(b, x, 2.75, -0.25, x + side * 0.06, 3.95, 0.0, body, mats={name: P.grille("#3a3f3b", 4, open_=False)})
        # Pipes and a cable run along the sole bar
        car.pipe(b, [(x + side * 0.08, 1.42, -7.6), (x + side * 0.08, 1.42, 3.0)], 0.035, P.copper())
        for z in np.arange(-7.2, 3.0, 1.45):
            car.cbox(b, x + side * 0.06, 1.42, z, 0.12, 0.12, 0.05, IRON)
        car.cbox(b, x + side * 0.05, 3.2, 6.95, 0.1, 0.42, 0.42, P.label("1", bg="#7a5a1c", fg="#1a1510"))
        # Sand box fillers and a mirror
        car.cbox(b, x + side * 0.1, 1.62, 7.2, 0.2, 0.3, 0.42, body)
        car.strut(b, (x, 3.6, 7.6), (x + side * 0.42, 3.6, 7.75), 0.035, IRON)
        car.cbox(b, x + side * 0.45, 3.42, 7.76, 0.24, 0.42, 0.04, IRON, mats={"back": Mat.flat("#8fa0a6", 0.05)})
        # Lamp above the door
        car.cbox("lamps_mains", x + side * 0.1, 3.88, 4.05, 0.14, 0.1, 0.26, P.lens("#ffb765", "#fff0cf", 0.45), density=3)


def roof(car, s):
    b = "body"
    y = L.ROOF
    body = P.iron(s.roof, 0.6)
    # Walkway along the middle
    for a, e in T.split(-7.9, 7.6, 2.6):
        car.box(b, -0.42, y, a, 0.42, y + 0.025, e, P.treadplate("#4f4d48"), faces=but("bottom"))
    # Radiator fans under wire guards
    for side, nm in ((1, "fan_l"), (-1, "fan_r")):
        x0, x1 = sorted((side * 0.75, side * 2.15))
        for q in ((x0, -6.3, x1, -6.2), (x0, -4.6, x1, -4.5), (x0, -6.2, x0 + 0.1, -4.6), (x1 - 0.1, -6.2, x1, -4.6)):
            car.box(b, q[0], y, q[1], q[2], y + 0.25, q[3], body)
        car.box(b, x0 + 0.1, y + 0.005, -6.2, x1 - 0.1, y + 0.01, -4.6, P.rubber("#0b0b0b"), faces=("top",))
        car.box(b, x0 + 0.1, y + 0.235, -6.2, x1 - 0.1, y + 0.235, -4.6, P.mesh("#6a6862", 7), faces=("top",))
        T.fan(car, nm, "y", (side * 1.45, y + 0.12, -5.4), 0.58, key="rpm", rate=1300, blades=7, faces=("top",))
    # The original exhaust stacks; the engine upgrade replaces them
    st = car.bone("stacks")
    car.rig[st] = dict(type="unless", mount="0/mount_engine")
    for z in (-1.1, -2.3):
        car.cyl(b, "y", (-1.5, y + 0.05, z), 0.27, 0.1, RUSTY, P.disc(RUSTY), n=10, caps=(True, False))
        car.cyl(st, "y", (-1.5, y + 0.4, z), 0.17, 0.7, P.iron("#3a2c25", 0.9), None, n=10)
        car.cyl(st, "y", (-1.5, y + 0.72, z), 0.2, 0.07, RUSTY, P.disc(P.rubber("#050505")), n=10, caps=(True, False))
    # Horns, aerial, beacon, vents
    for i, (x, l) in enumerate(((0.95, 0.55), (1.2, 0.42), (1.42, 0.34))):
        car.cyl(b, "z", (x, y + 0.16, 6.3 + l / 2), 0.045, l, P.brass(), None, n=6)
        car.cyl(b, "z", (x, y + 0.16, 6.3 + l), 0.10, 0.08, P.brass("#a07c40"), P.disc(P.rubber("#0a0807")), n=8, caps=(True, False))
    car.box(b, 0.8, y, 6.2, 1.55, y + 0.1, 6.36, IRON)
    car.cbox(b, -1.9, y + 0.65, 4.6, 0.03, 1.3, 0.03, BARE)
    car.cbox(b, -1.9, y + 0.06, 4.6, 0.14, 0.12, 0.14, IRON)
    car.strut(b, (-1.9, y + 1.28, 4.6), (-1.9, y + 0.15, 2.2), 0.012, RUBBER)
    car.cyl(b, "y", (-1.6, y + 0.05, 5.6), 0.16, 0.1, IRON, None, n=8)
    car.cyl("lamps_beacon", "y", (-1.6, y + 0.2, 5.6), 0.12, 0.2, P.lens("#ff8c1a", "#ffe2a8", 0.4), P.disc(P.lens("#ff8c1a", "#ffe2a8", 0.4)), n=8, caps=(True, False), density=3)
    for z in (0.7, 2.4):
        car.box(b, 0.8, y, z, 1.9, y + 0.16, z + 0.9, body, mats={"left": P.grille(open_=False), "right": P.grille(open_=False), "top": P.iron(s.roof, 0.7)})
    car.box(b, -1.9, y, 0.7, -0.9, y + 0.14, 2.9, body, mats={"top": P.grille("#3a3c3c", 5, open_=False)})


def engine(car):
    """A big twelve-cylinder with its works on show."""
    b = "body"
    block, paint = P.iron("#4f5a4c", 0.4), P.iron("#5d6b58", 0.35)
    car.box(b, -2.2, 1.25, -5.9, 0.35, 1.45, 1.6, DARK)
    car.box(b, -1.85, 1.45, -3.95, 0.05, 2.3, 0.95, block)
    for i in range(6):  # crankcase doors on the walkway side
        z = -3.5 + i * 0.8
        car.box(b, 0.05, 1.58, z - 0.3, 0.09, 2.14, z + 0.3, paint, mats={"left": P.label("", bg="#55614f", base=Mat.painted("#55614f", wear=0.4, rivets=5))})
        car.cbox(b, 0.11, 1.86, z, 0.05, 0.08, 0.22, BARE)
    for i in range(6):  # heads and rocker covers, both banks
        z = -3.5 + i * 0.8
        for x, lean in ((-0.22, -16), (-1.58, 16)):
            car.cbox(b, x, 2.62, z, 0.62, 0.62, 0.66, block, rot=(0, 0, lean))
            car.cbox(b, x + (0.09 if x > -1 else -0.09), 2.98, z, 0.5, 0.16, 0.56, P.iron("#7c3b22", 0.35), rot=(0, 0, lean))
        car.cbox(b, -0.9, 2.52, z, 0.5, 0.16, 0.2, P.iron("#6a6d6a", 0.3))  # intake runners
        car.pipe(b, [(-0.5, 3.0, z), (-0.72, 3.12, z)], 0.055, P.iron("#4a2f22", 0.8))
        # Valve gear that works while the engine runs
        k = car.bone(f"piston_{i}", pivot=(0.14, 2.8, z))
        car.rig[k] = dict(type="piston", key="rpm", phase=(i * 240) % 720, travel=0.10)
        car.cyl(k, "y", (0.16, 2.72, z - 0.12), 0.04, 0.5, P.bare("#b3aea2", 0.05), P.disc(BARE), n=6, caps=(True, False))
        car.cyl(k, "y", (0.16, 2.72, z + 0.12), 0.04, 0.5, P.bare("#b3aea2", 0.05), P.disc(BARE), n=6, caps=(True, False))
        car.cbox(k, 0.16, 2.98, z, 0.11, 0.07, 0.42, P.iron("#7b776e", 0.2))
        car.cbox(b, 0.16, 2.45, z, 0.15, 0.12, 0.44, block)
    # Exhaust manifold: glows as the engine overheats
    h = car.bone("manifold_heat")
    car.rig[h] = dict(type="glow", group="heat")
    for a, e in T.split(-3.7, 0.7, 1.2):
        car.box(h, -1.0, 3.06, a, -0.76, 3.26, e, P.heat())
    for z in (-1.1, -2.3):
        car.box(b, -1.62, 3.2, z - 0.12, -0.76, 3.44, z + 0.12, P.iron("#4a2f22", 0.85))
        car.cyl(b, "y", (-1.5, 3.8, z), 0.15, 0.95, P.iron("#4a2f22", 0.85), None, n=8)
        car.cyl(b, "y", (-1.5, 4.2, z), 0.22, 0.08, RUSTY, P.disc(RUSTY), n=8, caps=(False, True))
    # Alternator at the back, its fan cowl
    car.cyl(b, "z", (-0.9, 2.12, -4.9), 0.72, 1.5, P.iron("#4a5052", 0.4), P.disc(P.grille("#3a3d3e", 5, open_=False)), n=14)
    for z in (-5.5, -4.3):
        car.cyl(b, "z", (-0.9, 2.12, z), 0.77, 0.12, IRON, P.disc(IRON), n=14)
    car.box(b, -1.5, 1.45, -5.6, -0.3, 1.6, -4.2, DARK)
    car.cbox(b, -0.9, 2.9, -4.9, 0.6, 0.18, 0.8, P.label("ALTERNATOR|600 V", bg="#3f4446", fg="#c9b36a"))
    # Flywheel and belt drive at the cab end, behind a guard
    f = car.bone("flywheel", pivot=(-0.9, 1.95, 1.2))
    car.rig[f] = dict(type="spin", key="rpm", axis="z", rate=1100)
    car.cyl(f, "z", (-0.9, 1.95, 1.2), 0.62, 0.16, P.bare("#77736a", 0.25), P.wheel_face("#5a5750", 5), n=14)
    p = car.bone("pulley", pivot=(-0.9, 2.95, 1.2))
    car.rig[p] = dict(type="spin", key="rpm", axis="z", rate=2400)
    car.cyl(p, "z", (-0.9, 2.95, 1.2), 0.24, 0.16, BARE, P.wheel_face("#66625a", 4), n=10)
    for s in (-1, 1):
        car.strut(b, (-0.9 + s * 0.56, 2.05, 1.2), (-0.9 + s * 0.22, 3.0, 1.2), 0.03, RUBBER, h=0.1)
    car.box(b, 0.29, 1.45, 0.98, 0.33, 2.7, 1.55, P.mesh("#7a7466", 6), faces=("left", "right"))
    # Guard rail round the open end
    rail = P.iron("#a5821f", 0.4)
    for x in (-2.12, -0.9, 0.3):
        car.cyl(b, "y", (x, 1.95, -5.84), 0.035, 1.0, rail, P.disc(rail), n=6, caps=(False, True))
    for y in (1.8, 2.42):
        car.pipe(b, [(-2.18, y, -5.84), (0.3, y, -5.84), (0.3, y, -4.12)], 0.032, rail, joint=rail)
    car.cyl(b, "y", (0.3, 1.95, -4.12), 0.035, 1.0, rail, P.disc(rail), n=6, caps=(False, True))
    for y in (1.8, 2.42):  # and the corner beside the flywheel
        car.pipe(b, [(-0.45, y, 1.54), (0.3, y, 1.54)], 0.032, rail, joint=rail)
    # Panel, fillers: the parts players work on
    car.box(b, 0.12, 1.72, -0.28, 0.32, 2.88, 1.08 - 0.12, P.iron("#3b423d", 0.35), mats={"left": Mat.painted("#46504a", wear=0.3, rivets=6)})
    T.dial(car, "oil", 0.32, 2.58, 0.62, 0.15, "left", P.gauge("OIL", red=-0.2), "rpm", preview=0.5)
    T.dial(car, "block", 0.32, 2.58, 0.22, 0.15, "left", P.gauge("TEMP", red=0.8), "temperature", preview=0.5)
    for i, (g, col) in enumerate((("0/ignition", "#4be06a"), ("fault:0/engine_panel", "#ff2a18"), ("warn_temp", "#ffae1c"))):
        T.lamp(car, f"engine{i}", g, 0.33, 2.26, 0.72 - i * 0.2, 0.035, "left", col)
    car.cbox(b, 0.33, 2.0, 0.4, 0.02, 0.24, 0.9, P.label("ENGINE CONTROL", bg="#2a2d2a"), faces=("left",), density=3)
    for i in range(4):
        car.cbox(b, 0.34, 1.8, 0.1 + i * 0.2, 0.05, 0.07, 0.05, RUBBER)
    # Coolant: header tank with sight glass
    car.box(b, 0.02, 1.95, -3.02, 0.31, 2.68, -2.18, P.iron("#3f5864", 0.35), mats={"left": P.label("COOLANT", bg="#3f5864", base=P.iron("#3f5864", 0.35))})
    car.cyl(b, "y", (0.17, 2.74, -2.6), 0.085, 0.12, P.iron("#2d6f94", 0.2), P.disc(P.iron("#2d6f94", 0.2)), n=8, caps=(True, False))
    car.box(b, 0.31, 2.05, -2.32, 0.335, 2.6, -2.25, Mat.flat("#5fb0b8", 0.05))
    car.pipe(b, [(0.17, 1.95, -2.9), (0.17, 1.55, -2.9), (0.17, 1.55, -4.0)], 0.05, P.copper(), joint=P.brass())
    # Fuel filler
    car.box(b, 0.02, 1.5, -5.3, 0.3, 2.05, -4.5, P.iron("#5b2a1c", 0.45), mats={"left": P.label("FUEL", bg="#5b2a1c", base=P.iron("#5b2a1c", 0.45), fg="#e4d9b4")})
    car.cyl(b, "x", (0.32, 2.2, -4.9), 0.13, 0.07, P.iron("#a5281a", 0.25), P.disc(P.label("+", bg="#a5281a", fg="#e8dcc0")), n=10, caps=(True, False))
    car.cyl(b, "x", (0.16, 2.2, -4.9), 0.09, 0.28, BARE, None, n=8)
    car.pipe(b, [(0.12, 2.2, -4.9), (0.12, 2.75, -4.9), (0.12, 2.75, -5.7)], 0.05, P.copper(), joint=P.brass())
    # Handrail along the walkway
    rail = P.iron("#a37d22", 0.45)
    for z in (-5.8, -4.2, -2.05, -0.5, 1.5):
        car.cbox(b, 0.32, 1.85, z, 0.05, 1.0, 0.05, rail)
    # Pipes over the top
    car.pipe(b, [(-2.0, 2.0, -3.8), (-2.0, 3.45, -3.8), (-2.0, 3.45, 0.9), (-2.0, 2.2, 0.9)], 0.06, P.iron("#52646b", 0.4), joint=P.brass())
    car.pipe(b, [(-0.35, 3.2, -3.9), (-0.35, 3.42, -3.9), (-0.35, 3.42, 1.4)], 0.045, P.copper(), joint=P.brass())


def engine_room(car):
    b = "body"
    # Electrical cabinet between the engine and the cab
    q = L.FURNITURE["locomotive"]["cabinet"]
    car.box(b, *q, P.iron("#50564c", 0.4), mats={"left": Mat.painted("#50564c", wear=0.35, rivets=7), "top": IRON})
    car.cbox(b, -0.485, 2.9, 2.17, 0.03, 0.4, 0.62, P.label("DANGER|HIGH|VOLTAGE", bg="#b08a1c", fg="#17120b"), faces=("left",))
    for i in range(3):
        T.lamp(car, f"cabinet{i}", ("power", "power", "fault:1/fuse_box")[i], -0.49, 2.55, 1.98 + i * 0.18, 0.035, "left", ("#4be06a", "#ffc04a", "#ff2a18")[i])
    for i in range(4):
        car.cbox(b, -0.475, 2.2, 1.92 + i * 0.16, 0.05, 0.16, 0.06, RUBBER)
    car.cbox(b, -0.48, 1.7, 2.17, 0.04, 0.5, 0.6, P.grille(open_=False), faces=("left",))
    # Day tank in the rear corner
    q = L.FURNITURE["locomotive"]["day_tank"]
    car.box(b, q[0], q[1] + 0.12, q[2], q[3], q[4], q[5], P.iron("#5a3a2a", 0.55), mats={"left": P.label("DIESEL|NO FLAME", bg="#5a3a2a", base=P.iron("#5a3a2a", 0.5), scale=1)})
    car.box(b, q[0], q[1], q[2] + 0.05, q[3] - 0.08, q[1] + 0.12, q[5] - 0.05, DARK)
    for z in (-7.3, -6.3):
        car.box(b, q[0], q[1], z - 0.05, q[3] + 0.02, q[4] + 0.02, z + 0.05, RUSTY, faces=("left", "top", "front", "back"))
    g = car.bone("fuel_sight", pivot=(-0.93, 1.6, -6.8))
    car.rig[g] = dict(type="scale", key="fuel", axis="y", preview=0.6)
    car.box(g, -0.945, 1.6, -6.84, -0.915, 2.9, -6.76, P.lit(Mat.flat("#d08a2a", 0.04, edges=False), "#ffb040", 0.35))
    car.box(b, -0.95, 1.55, -6.88, -0.93, 2.95, -6.72, RUBBER)
    car.pipe(b, [(-1.5, 3.2, -6.8), (-1.5, 3.8, -6.8), (-1.5, 3.8, -5.6), (-0.35, 3.8, -5.6), (-0.35, 3.42, -5.6), (-0.35, 3.42, -3.9)], 0.045, P.copper(), joint=P.brass())
    # Left wall: pipes, conduit, extinguisher, a hand wheel
    w = 2.2
    T.conduit(car, [(w - 0.05, 3.75, -7.5), (w - 0.05, 3.75, 2.5)], 0.03)
    T.conduit(car, [(w - 0.06, 3.88, -7.5), (w - 0.06, 3.88, 2.5)], 0.035, P.iron("#7a2f1c", 0.4))
    T.conduit(car, [(w - 0.05, 3.62, 0.3), (w - 0.05, 2.7, 0.3)], 0.02)
    for z in np.arange(-7.0, 2.5, 1.35):
        car.cbox(b, w - 0.05, 3.76, z, 0.1, 0.36, 0.06, IRON)
    car.cbox(b, w - 0.07, 2.62, 0.3, 0.12, 0.26, 0.2, P.iron("#4b5048", 0.35))
    car.cyl(b, "x", (w - 0.09, 2.2, -5.6), 0.2, 0.04, P.iron("#9a2a1a", 0.3), P.disc(P.wheel_face("#9a2a1a", 4, "#6d2015")), n=10, caps=(False, True))
    car.pipe(b, [(w - 0.06, 1.3, -5.6), (w - 0.06, 3.6, -5.6)], 0.04, P.iron("#7a2f1c", 0.4))
    T.extinguisher(car, 2.06, 1.95, 2.25, 1)
    T.pegboard(car, 1, -3.2, 2.45, -1.75, 3.3, seed=4)
    T.poster(car, "right", 2.2, -7.2, 2.7, 0.5, 0.7, T.paper(12, title="SERVICE"))
    # Ceiling: cable trays, ducts, lamps
    T.cable_tray(car, 0.75, -7.5, 2.5, seed=2)
    T.cable_tray(car, 1.95, -7.5, 2.5, seed=5)
    duct = P.iron("#5b5d59", 0.35)
    for a, e in T.split(-7.6, 2.5, 1.7):
        car.box(b, -2.18, 3.82, a + 0.02, -1.78, 4.22, e - 0.02, duct)
        car.box(b, -2.2, 3.78, e - 0.03, -1.74, 4.25, e + 0.03, IRON)
    for x, z in ((1.3, 0.6), (1.3, -3.4), (0.4, -6.8), (0.0, 5.2)):
        T.ceiling_lamp(car, x, z)
    T.beacon_lamp(car, 2.05, 3.98, -2.4)
    T.beacon_lamp(car, -1.9, 3.98, 3.05)
    # Bulkhead
    bulk = P.iron("#4a5a4f", 0.45)
    for q in ((-2.2, L.FLOOR, 2.6, 0.55, L.CEIL, 2.9), (1.95, L.FLOOR, 2.6, 2.2, L.CEIL, 2.9), (0.55, 3.4, 2.6, 1.95, L.CEIL, 2.9)):
        car.box(b, *q, bulk, mats={"front": Mat.painted("#66705f", wear=0.35, rivets=8), "back": Mat.painted("#55604f", wear=0.4, rivets=8)})
    car.frame(b, "back", 0.55, L.FLOOR, 1.95, 3.4, 2.6, 0.08, 0.03, HAZ)
    car.frame(b, "front", 0.55, L.FLOOR, 1.95, 3.4, 2.9, 0.07, 0.03, IRON)
    d = car.bone("door_cab", pivot=(0.55, L.FLOOR, 2.75))
    car.rig[d] = dict(type="slide", part="door_cab", to=[-1.38, 0, 0])
    m = T.door_leaf("#5a5f52", 9, "CAB")
    car.box(d, 0.55, L.FLOOR, 2.7, 1.95, 2.45, 2.8, m)
    car.box(d, 0.55, 3.1, 2.7, 1.95, 3.4, 2.8, m)
    car.box(d, 0.55, 2.45, 2.7, 0.9, 3.1, 2.8, m)
    car.box(d, 1.6, 2.45, 2.7, 1.95, 3.1, 2.8, m)
    car.box(d, 0.9, 2.45, 2.745, 1.6, 3.1, 2.755, P.dirty_glass(alpha=0.28, cracks=1), faces=("front", "back"))
    for z in (2.67, 2.83):
        car.cbox(d, 0.68, 2.2, z, 0.05, 0.36, 0.05, BARE)
    T.wreck(car, d, "door_cab", "x", (2.7, 2.8), 1.95, -1, 1.5, 2.42)


def cab(car, c):
    b = "body"
    desk = Mat.painted("#3f4843", wear=0.35, rivets=8)
    top = P.iron("#2f3330", 0.3)
    for x0, x1 in ((-2.2, -0.65), (-0.65, 0.8), (0.8, 2.2)):
        car.box(b, x0, L.FLOOR, 6.72, x1, 2.24, 7.7, P.iron("#3f4843", 0.4), mats={"back": desk}, faces=("back", "left", "right"))
        car.box(b, x0, 2.24, 6.7, x1, 2.3, 7.7, top, mats={"back": HAZ if x0 > 0 else IRON})
    for x in (-1.75, -1.15, 1.6):  # cupboard doors and a heater grille
        car.cbox(b, x, 1.75, 6.71, 0.5, 0.72, 0.03, P.iron("#4a544e", 0.35), faces=("back",))
        car.cbox(b, x + 0.18, 1.8, 6.69, 0.03, 0.14, 0.03, BARE)
    car.cbox(b, 0.05, 1.62, 6.705, 1.0, 0.5, 0.02, P.grille("#33302c", 4, open_=False), faces=("back",))
    # Instrument binnacle, leaning back
    n = car.bone("binnacle", pivot=(0.8, 2.3, 7.24), rot=(16, 0, 0))
    n = "binnacle"
    car.rig[n] = dict(type="static")
    face = P.iron("#2a2d2b", 0.25)
    car.box(n, -0.5, 2.27, 7.24, 1.98, 2.68, 7.42, face, faces=but("bottom"))
    car.box(n, -0.54, 2.68, 7.14, 2.02, 2.71, 7.44, RUBBER)
    y = 2.475
    zf = 7.24
    T.dial(car, "speed", 1.2, y, zf, 0.18, "back", P.gauge("M/S", 11, red=0.85), "speed", n, preview=0.55)
    T.dial(car, "brake", 1.72, y, zf, 0.135, "back", P.gauge("BRAKE", red=-0.3), "brake_condition", n, preview=0.8)
    T.dial(car, "temp", 0.72, y, zf, 0.135, "back", P.gauge("TEMP", red=0.8), "temperature", n, preview=0.45)
    T.dial(car, "fuel", 0.40, y, zf, 0.135, "back", P.gauge("FUEL", red=-0.2), "fuel", n, preview=0.6)
    T.dial(car, "battery", 0.08, y, zf, 0.135, "back", P.gauge("BATT", red=-0.25), "battery", n, preview=0.7)
    T.dial(car, "rpm", -0.24, y, zf, 0.135, "back", P.gauge("RPM", red=0.9), "rpm", n, preview=0.5)
    # Warning lamps with legends, a route screen
    k = car.bone("warnings", pivot=(-1.2, 2.3, 7.24), rot=(16, 0, 0))
    car.rig[k] = dict(type="static")
    car.box(k, -2.05, 2.27, 7.24, -0.62, 2.7, 7.42, face, faces=but("bottom"))
    names = (("TEMP", "warn_temp", "#ff3a1c"), ("FUEL", "warn_fuel", "#ffae1c"), ("BATT", "warn_battery", "#ffae1c"), ("BRK", "warn_brake", "#ff3a1c"), ("ENG", "fault:0/engine_panel", "#ff3a1c"), ("HULL", "warn_hull", "#ff3a1c"))
    for i, (t, g, col) in enumerate(names):
        x, yy = -0.78 - (i % 3) * 0.2, 2.58 - (i // 3) * 0.19
        T.lamp(car, "warn_" + t.lower(), g, x, yy, 7.23, 0.045, "back", col, parent=k)
        car.cbox(k, x, yy - 0.085, 7.235, 0.17, 0.05, 0.004, P.label(t, bg="#1d1c1a", fg="#cfc6aa"), faces=("back",), density=9)
    car.cbox(k, -1.68, 2.49, 7.235, 0.62, 0.36, 0.01, IRON, faces=("back",))
    r = car.bone("screen_route", parent=k)
    car.rig[r] = dict(type="glow", group="power")
    car.cbox(r, -1.68, 2.49, 7.225, 0.54, 0.29, 0.004, P.screen(text=("LINE 7", "> EVAC", "SIG LOST"), color="#e0a040"), faces=("back",), density=5)
    # Controls. Positions follow the part boxes.
    T.lever(car, "throttle", "0/throttle", 0.9, 2.31, 6.88, 0.42, -34, 36, "#1c1b1a", 0.5)
    T.lever(car, "brake", "0/brake", 1.5, 2.31, 6.88, 0.42, -34, 36, "#7a2116", 0.2)
    car.cbox(b, 0.9, 2.305, 7.13, 0.3, 0.012, 0.07, P.label("PWR", bg="#1d1c1a", turn=True), faces=("top",), density=8)
    car.cbox(b, 1.5, 2.305, 7.13, 0.3, 0.012, 0.07, P.label("BRAKE", bg="#5a1a12", turn=True), faces=("top",), density=8)
    # Emergency brake on the side wall: a red handle that is pulled down
    car.cbox(b, 2.15, 2.72, 6.3, 0.1, 0.5, 0.3, Mat.hazard(width=6, wear=0.3), density=3)
    e = car.bone("lever_ebrake", pivot=(2.08, 2.9, 6.36))
    car.rig[e] = {"type": "dial", "key": "0/ebrake", "axis": "x", "from": 0, "to": 74, "preview": 0}
    car.strut(e, (2.05, 2.9, 6.36), (2.05, 2.9, 6.0), 0.05, P.iron("#b3271a", 0.2))
    car.cbox(e, 2.03, 2.9, 5.98, 0.09, 0.09, 0.2, P.iron("#b3271a", 0.2))
    car.cbox(b, 2.09, 2.52, 6.3, 0.02, 0.09, 0.28, P.label("EMERG", bg="#1a1512", fg="#e4d9b4"), faces=("right",), density=6)
    # Ignition key switch
    car.cbox(b, 0.35, 2.33, 6.86, 0.24, 0.06, 0.24, IRON, density=4)
    i = car.bone("switch_ignition", pivot=(0.35, 2.4, 6.86))
    car.rig[i] = {"type": "dial", "key": "0/ignition", "axis": "y", "from": 0, "to": -80, "preview": 0}
    car.cyl(i, "y", (0.35, 2.39, 6.86), 0.06, 0.07, P.brass(), P.disc(P.brass()), n=8, caps=(True, False), density=4)
    car.cbox(i, 0.35, 2.46, 6.86, 0.03, 0.1, 0.14, P.brass("#b08c48"), density=4)
    car.cbox(b, 0.35, 2.305, 7.05, 0.26, 0.012, 0.07, P.label("START", bg="#1d1c1a", turn=True), faces=("top",), density=8)
    T.lamp(car, "ignition", "0/ignition", 0.35, 2.36, 6.70, 0.03, "back", "#4be06a")
    # Boost: a guarded red button whose ring lights when it is ready
    car.cyl(b, "y", (-0.1, 2.33, 6.86), 0.15, 0.06, Mat.hazard(width=4), P.disc(IRON), n=10, caps=(True, False), density=4)
    o = car.bone("button_boost", pivot=(-0.1, 2.36, 6.86))
    car.rig[o] = dict(type="move", key="0/boost", to=[0, -0.045, 0], sharp=True, glow="boost_ready")
    car.cyl(o, "y", (-0.1, 2.40, 6.86), 0.1, 0.09, P.iron("#b3271a", 0.1), P.disc(P.lens("#ff3a1c", "#ffc0a0", 0.55)), n=10, caps=(True, False), density=5)
    car.cbox(b, -0.1, 2.305, 7.07, 0.26, 0.012, 0.07, P.label("BOOST", bg="#5a1a12", turn=True), faces=("top",), density=8)
    # Headlight switch
    car.cbox(b, -0.55, 2.33, 6.86, 0.2, 0.06, 0.2, IRON, density=4)
    q = car.bone("switch_headlights", pivot=(-0.55, 2.36, 6.86))
    car.rig[q] = {"type": "dial", "key": "0/headlights", "axis": "x", "from": -28, "to": 28, "preview": 1}
    car.cbox(q, -0.55, 2.43, 6.86, 0.035, 0.15, 0.035, BARE, density=4)
    car.cbox(b, -0.55, 2.305, 7.05, 0.26, 0.012, 0.07, P.label("LIGHTS", bg="#1d1c1a", turn=True), faces=("top",), density=8)
    T.lamp(car, "headlights", "0/headlights", -0.55, 2.36, 6.72, 0.03, "back", "#ffd070")
    # Horn cord
    h = car.bone("cord_horn")
    car.rig[h] = dict(type="move", key="0/horn", to=[0, -0.12, 0])
    car.cbox(h, 1.2, 3.92, 6.6, 0.02, 0.62, 0.02, Mat.cloth("#8a7a55"))
    car.cyl(h, "y", (1.2, 3.56, 6.6), 0.045, 0.14, Mat.wood("#7a3a1c"), P.disc(Mat.wood("#7a3a1c")), n=6)
    car.pipe(b, [(1.2, 4.2, 6.6), (1.2, 4.2, 7.6)], 0.025, P.brass())
    # Seats
    for x, tear in ((0.95, 1), (-1.2, 0)):
        car.cbox(b, x, 1.42, 5.75, 0.12, 0.34, 0.12, BARE)
        car.cbox(b, x, 1.28, 5.75, 0.42, 0.05, 0.42, IRON)
        car.cbox(b, x, 1.70, 5.75, 0.5, 0.16, 0.5, Mat.cloth("#4a2d22" if tear else "#3b3a30", 0.5))
        car.cbox(b, x, 2.12, 5.48, 0.46, 0.62, 0.1, Mat.cloth("#4a2d22" if tear else "#3b3a30", 0.5), rot=(-7, 0, 0))
        car.cbox(b, x, 1.95, 5.42, 0.3, 0.7, 0.04, IRON, rot=(-7, 0, 0))
    # Battery rack under the bulkhead map; the battery appears once it is fitted
    q = L.FURNITURE["locomotive"]["batteries"]
    car.box(b, q[0], q[1], q[2], q[3], q[1] + 0.32, q[5], P.iron("#3b3f3a", 0.45), mats={"front": P.label("24 V", bg="#3b3f3a", base=P.iron("#3b3f3a", 0.4))})
    for x in (q[0] + 0.03, q[3] - 0.03):
        car.cbox(b, x, 1.82, 3.35, 0.06, 0.5, 0.06, IRON)
        car.cbox(b, x, 1.82, 2.95, 0.06, 0.5, 0.06, IRON)
    car.box(b, q[0], 2.0, 3.32, q[3], 2.05, 3.38, IRON)
    v = car.bone("battery")
    car.rig[v] = dict(type="when", key="0/battery_slot", min=0.5, preview=1)
    car.box(v, -1.85, 1.58, 2.95, -1.15, 1.93, 3.3, Mat.painted("#23262a", wear=0.15), mats={"front": P.label("HEAVY DUTY", bg="#7a5a1c", fg="#17120b")})
    for x, col in ((-1.7, "#a5281a"), (-1.3, "#1a1a1a")):
        car.cbox(v, x, 1.96, 3.12, 0.09, 0.07, 0.09, P.brass())
        car.cable(v, (x, 2.0, 3.12), (x + (0.1 if x > -1.5 else -0.1), 2.5, 2.94), 0.05, 0.02, P.rubber(col), n=3)
    # On the bulkhead: map, photos, notes, coat
    T.poster(car, "front", 2.9, -1.5, 3.0, 1.1, 0.72, T.route_map())
    T.poster(car, "front", 2.9, -0.55, 3.15, 0.26, 0.32, T.photo(4), tilt=5)
    T.poster(car, "front", 2.9, -0.2, 3.05, 0.26, 0.32, T.photo(9), tilt=-4)
    T.poster(car, "front", 2.9, -0.4, 2.55, 0.42, 0.52, T.paper(3, title="DAYS", marks=True))
    car.cbox(b, 0.3, 2.98, 2.95, 0.05, 0.05, 0.1, BARE)
    car.cbox(b, 0.3, 2.45, 2.98, 0.42, 1.0, 0.12, Mat.cloth("#3c4636", 0.5))
    car.cbox(b, 0.3, 2.98, 2.97, 0.24, 0.1, 0.1, Mat.cloth("#343d2f", 0.5))
    # Radio over the windscreen, sun visors, thermos
    car.box(b, -1.55, 3.86, 7.25, -0.75, 4.14, 7.68, P.iron("#33372f", 0.35), mats={"back": P.label("RADIO", bg="#33372f")})
    z = car.bone("screen_radio")
    car.rig[z] = dict(type="glow", group="power")
    car.cbox(z, -1.38, 4.0, 7.24, 0.26, 0.12, 0.01, P.screen(text=("144.8",), color="#e8913a"), faces=("back",), density=4)
    for i in range(3):
        car.cyl(b, "z", (-1.14 + i * 0.14, 3.94, 7.23), 0.035, 0.05, RUBBER, P.disc(RUBBER), n=6, caps=(False, True))
    car.cbox(b, -0.62, 3.98, 7.45, 0.1, 0.24, 0.1, RUBBER)
    car.cable(b, (-0.72, 3.9, 7.35), (-0.62, 3.88, 7.45), 0.22, 0.014, RUBBER, n=5)
    for x in (-1.2, 1.2):
        car.cbox(b, x, 3.74, 7.56, 1.0, 0.3, 0.03, Mat.painted("#3b3f3a", wear=0.3), rot=(-38, 0, 0), pivot=(x, 3.86, 7.62))
    car.cyl(b, "y", (-1.95, 2.42, 6.95), 0.06, 0.24, P.iron("#5a2a1c", 0.3), P.disc(BARE), n=8, caps=(True, False))
    car.cyl(b, "y", (1.98, 2.36, 6.95), 0.05, 0.11, P.iron("#b5ad96", 0.1), P.disc(P.rubber("#1d120a")), n=8, caps=(True, False))
    # A lucky charm on a string, first-aid box, extinguisher
    car.cbox(b, 0.0, 3.6, 7.6, 0.012, 0.28, 0.012, RUBBER)
    car.cbox(b, 0.0, 3.42, 7.6, 0.1, 0.12, 0.05, Mat.cloth("#8a3a2a", 0.3), rot=(0, 20, 6))
    car.cbox(b, -2.1, 3.0, 5.0 - 0.3, 0.18, 0.4, 0.4, P.label("+", bg="#b9b3a2", fg="#a5281a", scale=2), density=2)
    T.extinguisher(car, -2.06, 1.9, 5.0, -1)
    T.cable_tray(car, -1.2, 3.0, 7.5, seed=8)
    car.pipe(b, [(-2.12, 2.4, 6.9), (-2.12, 3.95, 6.9), (-2.12, 3.95, 3.1)], 0.03, P.iron("#55524c", 0.4), joint=IRON)
