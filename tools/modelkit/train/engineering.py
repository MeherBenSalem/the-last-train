"""Carriage 1: the workshop. Generator, switchgear, workbench, cooling manifold, fuel lines and every tool that is left."""
import numpy as np

import train_layout as L
from kit import Mat

from . import paint as P
from . import parts as T
from .common import Car, but
from .parts import BARE, DARK, HAZ, IRON, RUBBER, RUSTY

HOLES = [("right", 0.98, 2.0, 0.34, 1.1), ("left", -6.3, 3.4, 1.4, 1.0), ("right", -6.0, 2.5, 1.3, 1.2), ("left", 2.2, 1.8, 1.0, 0.8), ("right", -2.2, 1.8, 1.0, 0.8)]
F = L.FURNITURE["engineering"]
YELLOW = P.iron("#8f6f22", 0.45)


def decorate(c):
    l, r = c["out_left"], c["out_right"]
    l.text((0, 4.14, 5.9), "WORKSHOP", T.CREAM, 3, wear=0.4)
    r.text((0, 4.14, -5.9), "WORKSHOP", T.CREAM, 3, wear=0.4)
    l.hazard((0, 1.3, -7.7), (0, 1.55, -5.4))
    r.hazard((0, 1.3, 5.3), (0, 1.55, 7.7))
    l.claws((0, 2.9, -2.2), 0.8)
    r.claws((0, 3.2, 6.6), 1.1)
    r.bullets(10, ((0, 1.4, -5.3), (0, 3.6, -3.3)))
    c["in_left"].soot((2.2, 3.0, -6.3), 1.1, 0.7)
    c["ceiling"].soot((1.6, 4.25, -6.3), 1.4, 0.8)


def build():
    car = Car("engineering", seed=2)
    s = T.Style("#4b5358", "#b0822c", "#3b4449", "#87857a", "#484846", 200, rust=0.55)
    c = T.canvases(s, L.WINDOWS, L.DOOR, decorate)
    T.shell(car, s, c, L.WINDOWS, L.DOOR, HOLES)
    T.lamp_bones(car)
    T.windows(car, L.WINDOWS)
    T.doors(car, L.DOOR, "#535a5c")
    T.end_door(car, "door_front", 1, "#4a5052")
    T.end_door(car, "door_rear", -1, "#4a5052")
    T.hatch(car, s, c)
    for x, z in ((0, 5.6), (0, 1.6), (0, -2.4), (0.3, -6.2)):
        T.ceiling_lamp(car, x, z)
    T.door_lamps(car)
    T.beacon_lamp(car, 0, 3.95, 7.55)
    T.beacon_lamp(car, 0, 3.95, -7.55)
    generator(car)
    switchgear(car)
    workbench(car)
    fuse_box(car)
    fuel_pipes(car)
    manifold(car)
    tools(car)
    services(car)
    roof(car)
    T.underframe(car, "power", 2)
    T.coupling(car, 1)
    T.coupling(car, -1)
    T.bogie(car, "bogie_f", 5.0, L.AXLES, L.WHEEL)
    T.bogie(car, "bogie_r", -5.0, L.AXLES, L.WHEEL)
    T.wear_and_tear(car, s, [
        ("left", 2.5, -1.9, 2.9, 1.7, 0.85), ("right", -2.5, 2.6, 2.0, 1.6, 0.7), ("left", 2.5, 5.9, 2.4, 2.0, 0.55), ("right", -2.2, -5.2, 3.4, 1.4, 0.5),
        ("right", -2.5, -4.4, 1.9, 1.8, 0.4), ("left", 2.2, 0.98, 2.2, 0.9, 0.6)],
        [(1, 1.9, 1.8, 1.0, 0.9, 0.8), (-1, -2.3, 1.75, 0.9, 0.8, 0.6), (-1, 4.3, 1.75, 1.2, 0.9, 0.5), (1, -4.3, 1.75, 1.2, 0.9, 0.3)])
    return car


def generator(car):
    """A diesel generator set in an open frame, shaking on rubber feet, with its exhaust through the roof."""
    b = "body"
    x0, y0, z0, x1, y1, z1 = F["generator"]
    car.box(b, x0, y0, z0, x1, y0 + 0.12, z1, YELLOW)
    for x in (x0 + 0.04, x1 - 0.04):
        for z in (z0 + 0.04, z1 - 0.04):
            car.cbox(b, x, (y0 + y1) / 2, z, 0.07, y1 - y0, 0.07, YELLOW)
        car.box(b, x - 0.035, y1 - 0.07, z0, x + 0.035, y1, z1, YELLOW)
    for z in (z0 + 0.04, z1 - 0.04):
        car.box(b, x0, y1 - 0.07, z - 0.035, x1, y1, z + 0.035, YELLOW)
    g = car.bone("generator", pivot=(1.68, 1.5, -6.35))
    car.rig[g] = dict(type="shake", key="power", amount=0.35, rate=13)
    block = P.iron("#4a5347", 0.4)
    car.box(g, 1.34, 1.42, -6.15, 2.05, 2.0, -5.45, block)              # engine
    car.box(g, 1.40, 2.0, -6.10, 1.98, 2.28, -5.5, P.iron("#3c4038", 0.45))
    for i in range(3):
        car.cbox(g, 1.33, 2.12, -5.62 - i * 0.18, 0.1, 0.12, 0.09, P.iron("#2f2d2b", 0.4))
        car.cbox(g, 1.69, 2.32, -5.62 - i * 0.18, 0.1, 0.09, 0.1, BARE)
    car.cyl(g, "z", (1.69, 1.72, -6.62), 0.38, 0.86, P.iron("#5d6a72", 0.35), P.disc(P.iron("#5d6a72", 0.35)), n=12)  # alternator
    for i in range(6):
        car.cyl(g, "z", (1.69, 1.72, -6.28 - i * 0.13), 0.395, 0.03, P.iron("#4b565c", 0.4), None, n=12)
    car.box(g, 1.48, 2.05, -6.85, 1.90, 2.28, -6.4, P.iron("#55616a", 0.35))
    T.fan(car, "gen_fan", "z", (1.69, 1.72, -7.12), 0.33, "power", 1300, 7, parent=g)
    car.cyl(g, "z", (1.69, 1.72, -7.18), 0.37, 0.04, BARE, None, n=12)
    car.cbox(g, 1.69, 1.72, -7.2, 0.74, 0.74, 0.0, P.mesh("#77776f", 4, diamond=False), faces=("back",))
    # Exhaust, silencer and lagging
    hot = P.iron("#4a3026", 0.8)
    car.pipe(b, [(1.45, 2.15, -5.6), (1.45, 3.35, -5.6), (1.9, 3.35, -5.6)], 0.05, hot, IRON)
    car.cyl(b, "z", (1.93, 3.45, -6.15), 0.17, 1.1, hot, P.disc(hot), n=10)
    car.pipe(b, [(1.93, 3.45, -6.7), (1.93, 3.45, -6.95), (1.93, 4.25, -6.95)], 0.05, hot, IRON)
    for z in (-5.8, -6.5):
        car.cbox(b, 2.03, 3.45, z, 0.3, 0.38, 0.05, RUSTY)
    # Control box with dials facing the aisle
    car.box(b, 1.15, 1.9, -7.42, 1.42, 2.6, -6.95, P.iron("#3f4447", 0.35))
    T.dial(car, "gen_volt", 1.15, 2.42, -7.07, 0.08, "right", P.gauge("V", 9, glow="#cfe0a0"), "power", scale=0.8)
    T.dial(car, "gen_load", 1.15, 2.42, -7.29, 0.08, "right", P.gauge("A", 9, 0.8), "0/throttle", scale=0.7)
    for i, (grp, col) in enumerate((("power", "#4be06a"), ("warn_battery", "#ffae1c"), ("emergency", "#ff2a18"))):
        T.lamp(car, f"gen{i}", grp, 1.145, 2.2, -7.05 - i * 0.13, 0.03, "right", col)
    car.cbox(b, 1.13, 2.04, -7.18, 0.04, 0.1, 0.1, P.rubber("#7a1a14"))
    car.box(b, x0 - 0.005, y1 - 0.42, -6.1, x0 + 0.02, y1 - 0.1, -5.35, P.label("HOT|KEEP OFF", bg="#8a6a1c", fg="#17130c"))
    # Oil tray and stains
    car.box(b, 1.2, y0 + 0.12, z0 + 0.1, x1 - 0.02, y0 + 0.15, z1 - 0.1, Mat.flat("#15120f", 0.3), faces=("top",))


def switchgear(car):
    """A row of breaker cabinets: the brain of the train's electrics."""
    b = "body"
    x0, y0, z0, x1, y1, z1 = F["switchgear"]
    body = P.iron("#59605c", 0.38)
    n = 3
    w = (z1 - z0) / n
    for i in range(n):
        a, e = z0 + i * w + 0.015, z0 + (i + 1) * w - 0.015
        car.box(b, x0 + 0.04, y0 + 0.08, a, x1, y1, e, body)
        car.box(b, x0, y0 + 0.14, a + 0.04, x0 + 0.04, y1 - 0.06, e - 0.04, P.iron("#656c66", 0.35))
        car.cbox(b, x0 - 0.02, 2.1, e - 0.11, 0.04, 0.24, 0.035, BARE)
    car.box(b, x0 + 0.08, y0, z0, x1, y0 + 0.08, z1, DARK)
    zc = [z0 + (i + 0.5) * w for i in range(n)]
    # Front cabinet: big dials
    for i, (key, t, red, sc) in enumerate((("power", "V", None, 0.75), ("battery", "BATT", -0.2, 1.0), ("rpm", "RPM", 0.85, 1.0), ("temperature", "TEMP", 0.8, 1.0))):
        T.dial(car, "sw_" + t.lower(), x0, 3.0 - 0.27 * (i // 2), zc[2] + (0.14 if i % 2 == 0 else -0.14), 0.115, "right", P.gauge(t, 9, red), key, scale=sc)
    car.box(b, x0 - 0.008, 2.42, zc[2] - 0.24, x0 - 0.002, 2.54, zc[2] + 0.24, P.label("MAIN BUS", bg="#23221f"), faces=("right",))
    # Middle cabinet: breakers and a mimic diagram that glows
    car.box("lamps_instrument", x0 - 0.008, 2.62, zc[1] - 0.27, x0 - 0.003, 3.14, zc[1] + 0.27, P.screen(5, "#5fd38a", 6), faces=("right",), density=4)
    car.frame(b, "right", zc[1] - 0.27, 2.62, zc[1] + 0.27, 3.14, x0, 0.03, 0.03, DARK)
    for r in range(3):
        for k in range(5):
            z = zc[1] - 0.22 + k * 0.11
            y = 2.42 - r * 0.2
            car.cbox(b, x0 - 0.012, y, z, 0.03, 0.15, 0.085, P.rubber("#171615"))
            up = (r * 5 + k) % 7 != 3
            car.cbox(b, x0 - 0.045, y + (0.025 if up else -0.025), z, 0.05, 0.045, 0.03, Mat.flat("#c9c0a8" if up else "#b8301c", 0.06))
    # Rear cabinet: vent, warning, lamps and a large knife switch
    car.box(b, x0 - 0.012, 1.45, zc[0] - 0.26, x0, 1.95, zc[0] + 0.26, P.grille(open_=False), faces=("right", "top", "bottom", "front", "back"))
    car.box(b, x0 - 0.01, 2.9, zc[0] - 0.2, x0 - 0.002, 3.16, zc[0] + 0.2, P.label("DANGER|480V", bg="#8a6a1c", fg="#17130c"), faces=("right",))
    for i, (grp, col) in enumerate((("power", "#4be06a"), ("fault:1/fuse_box", "#ff2a18"), ("fault:1/fuel_line", "#ff2a18"), ("fault:1/cooling_manifold", "#ff2a18"))):
        T.lamp(car, f"sw{i}", grp, x0 - 0.005, 2.78, zc[0] - 0.2 + i * 0.13, 0.035, "right", col)
    k = car.bone("knife_switch", pivot=(x0 - 0.05, 2.32, zc[0]))
    car.rig[k] = {"type": "dial", "key": "power", "axis": "z", "from": 95, "to": 8, "preview": 1.0}
    for dz in (-0.07, 0, 0.07):
        car.cbox(k, x0 - 0.05, 2.45, zc[0] + dz, 0.02, 0.26, 0.03, P.copper())
    car.cbox(k, x0 - 0.05, 2.6, zc[0], 0.05, 0.06, 0.24, P.rubber("#7a1a14"))
    car.cbox(b, x0 - 0.02, 2.3, zc[0], 0.05, 0.1, 0.26, P.rubber())
    # Fat cables from the top into the ceiling
    for i in range(6):
        z = z0 + 0.2 + i * 0.37
        car.cable(b, (1.95, y1 - 0.02, z), (1.55 + 0.1 * (i % 3), 4.24, z + 0.1), -0.05, 0.032, P.rubber(("#151413", "#4a1a12", "#1d2a2c")[i % 3]), n=4)
    # Rubber mat in front
    car.box(b, 0.95, 1.25, z0 + 0.05, 1.45, 1.262, z1 - 0.05, P.treadplate("#1d1c1b", 0.1, 4), faces=("top", "right", "front", "back"))


def workbench(car):
    """A steel bench with a vice, a half-stripped motor and an anglepoise lamp."""
    b = "body"
    x0, y0, z0, x1, y1, z1 = F["workbench"]
    top = Mat.wood("#5d452c", planks=3)
    car.box(b, x0, y1 - 0.09, z0, x1, y1, z1, top)
    car.box(b, x1 - 0.03, y1 - 0.14, z0, x1, y1 - 0.09, z1, IRON)
    for z in (z0 + 0.05, (z0 + z1) / 2, z1 - 0.05):
        car.cbox(b, x1 - 0.06, (y0 + y1 - 0.1) / 2, z, 0.08, y1 - y0 - 0.1, 0.08, IRON)
        car.cbox(b, x0 + 0.06, (y0 + y1 - 0.1) / 2, z, 0.08, y1 - y0 - 0.1, 0.08, IRON)
    car.box(b, x0, 1.42, z0, x1 - 0.03, 1.46, z1, P.iron("#4a4841", 0.6))
    # Drawers at the front end, boxes below
    for i in range(3):
        y = 1.52 + i * 0.18
        car.box(b, x0 + 0.1, y, z1 - 0.62, x1 - 0.02, y + 0.16, z1 - 0.08, P.iron("#6a2f20", 0.35))
        car.cbox(b, x1 - 0.005, y + 0.08, z1 - 0.35, 0.03, 0.03, 0.2, BARE)
    T.toolbox(car, -1.75, 1.46, 5.65, 0.6, "#7a2a1c")
    car.cyl(b, "z", (-1.75, 1.60, 6.35), 0.14, 0.4, P.iron("#4b4f45", 0.5), P.disc(BARE), n=8)
    T.jerrycan(car, -1.68, 1.0 + 0.25, 7.35, "#5d2a1c")
    # Vice
    v = P.iron("#33475a", 0.35)
    car.cbox(b, -1.52, y1 + 0.05, 5.55, 0.2, 0.1, 0.24, v)
    car.cbox(b, -1.56, y1 + 0.17, 5.55, 0.1, 0.16, 0.26, v)
    car.cbox(b, -1.40, y1 + 0.17, 5.55, 0.07, 0.16, 0.26, v)
    car.cyl(b, "x", (-1.34, y1 + 0.13, 5.55), 0.025, 0.2, BARE, None, n=6)
    car.cbox(b, -1.25, y1 + 0.13, 5.55, 0.02, 0.02, 0.24, BARE)
    # Motor in pieces, a coil, rags, parts tray, soldering iron
    car.cyl(b, "z", (-1.85, y1 + 0.15, 6.15), 0.15, 0.32, P.iron("#4d5a4c", 0.4), P.disc(P.wheel_face("#7c7768", 5)), n=10)
    car.cyl(b, "z", (-1.85, y1 + 0.15, 6.42), 0.035, 0.3, BARE, None, n=6)
    car.cyl(b, "y", (-1.60, y1 + 0.05, 6.3), 0.09, 0.09, P.copper(), P.disc(P.copper()), n=10, caps=(True, False))
    car.box(b, -1.80, y1, 6.75, -1.46, y1 + 0.04, 7.15, P.bare("#6d6a62", 0.3), mats={"top": P.treadplate("#3b3a36", 0.6, 3)})
    car.cbox(b, -1.62, y1 + 0.03, 6.58, 0.22, 0.05, 0.16, Mat.cloth("#7b3a28", 0.6), rot=(0, 24, 0))
    car.strut(b, (-1.52, y1 + 0.015, 5.86), (-1.70, y1 + 0.015, 6.02), 0.03, BARE)
    # Anglepoise lamp over the bench
    car.pipe(b, [(-2.1, y1, 6.42), (-2.1, 2.9, 6.42), (-1.8, 3.42, 6.42), (-1.68, 3.62, 6.42)], 0.018, IRON, BARE)
    car.cyl(b, "y", (-1.7, 3.56, 6.4), 0.17, 0.10, P.iron("#3f5a4a", 0.35), P.disc(P.iron("#3f5a4a", 0.35)), n=10, caps=(True, False))
    car.cyl("lamps_mains", "y", (-1.7, 3.51, 6.4), 0.12, 0.03, P.lens("#ffd9a0", "#ffffff", 0.5), P.disc(P.lens("#ffd9a0", "#ffffff", 0.5)), n=8, caps=(False, True))
    # Tools on the wall above
    T.pegboard(car, -1, 5.25, 2.35, 7.45, 3.35, seed=5)
    T.poster(car, "left", -2.2, 7.1, 3.72, 0.55, 0.5, T.paper(9, "#7d92a0", "PLAN", seed=2))
    T.shelf(car, -1, 5.3, 6.7, 3.6, 0.26, 8, seed=12)


def fuse_box(car):
    """Fuse box between two windows. Its door hangs open while it is broken."""
    b = "body"
    car.box(b, 2.02, 2.2, 2.88, 2.2, 3.0, 3.52, P.iron("#54584f", 0.4))
    car.box(b, 2.012, 2.25, 2.93, 2.018, 2.95, 3.47, P.rubber("#141312"), faces=("right",))
    for r in range(4):
        for k in range(4):
            y, z = 2.84 - r * 0.165, 3.0 + k * 0.133
            car.cyl(b, "y", (1.995, y, z), 0.026, 0.11, Mat.flat("#b9ad8c", 0.06), None, n=6, density=4, share="fuse")
            for dy in (-0.05, 0.05):
                car.cbox(b, 1.995, y + dy, z, 0.06, 0.018, 0.06, P.copper(), share="fusecap", density=4)
    door = car.bone("fuse_door", pivot=(1.96, 2.6, 2.88))
    car.rig[door] = {"type": "dial", "key": "fault:1/fuse_box", "axis": "y", "from": 0, "to": 118, "preview": 0.0}
    car.box(door, 1.94, 2.2, 2.88, 1.965, 3.0, 3.52, P.iron("#5f6358", 0.4))
    T.sign(car, "right", 1.94, 3.17, 2.72, 0.42, "FUSES", bg="#8a6a1c", fg="#17130c", bone=door)
    car.cbox(door, 1.925, 2.6, 3.46, 0.03, 0.14, 0.03, BARE)
    T.lamp(car, "fuse_ok", "power", 2.06, 3.07, 3.08, 0.04, "right", "#4be06a")
    T.lamp(car, "fuse_bad", "fault:1/fuse_box", 2.06, 3.07, 3.30, 0.04, "right", "#ff2a18")
    for i in range(4):
        T.conduit(car, [(2.14, 3.0, 3.0 + i * 0.13), (2.14, 4.24, 3.0 + i * 0.13)], 0.02, P.rubber(("#151413", "#4a1a12", "#1d2a2c", "#5a4a17")[i]))
    T.conduit(car, [(2.14, 2.2, 3.2), (2.14, 1.25, 3.2)], 0.03)


def fuel_pipes(car):
    """Fuel line with a filter, a valve wheel and a pump."""
    b = "body"
    red, cu = P.iron("#7a2f20", 0.4), P.copper()
    x = -2.05
    for y, z0, z1, m in ((1.42, 2.4, 3.95, red), (1.66, 2.4, 3.95, red), (1.86, 2.55, 3.8, cu)):
        car.box(b, x - 0.05, y - 0.05, z0, x + 0.05, y + 0.05, z1, m)
    for z in (2.42, 3.93):
        car.box(b, -2.2, 1.25, z - 0.03, -1.87, 1.95, z + 0.03, IRON)
    for z in (2.72, 3.62):
        for y in (1.42, 1.66):
            car.cbox(b, x, y, z, 0.15, 0.15, 0.07, BARE)
    car.cyl(b, "y", (-1.97, 1.62, 3.42), 0.1, 0.34, P.bare("#8a867b", 0.2), P.disc(BARE), n=8)       # filter
    car.box(b, -2.14, 1.28, 2.85, -1.88, 1.52, 3.1, P.iron("#3c4a55", 0.4))                             # pump
    car.cyl(b, "x", (-1.9, 1.40, 2.97), 0.09, 0.08, BARE, P.disc(BARE), n=8, caps=(True, False))
    w = car.bone("fuel_valve", pivot=(-1.87, 1.66, 3.15))
    car.rig[w] = {"type": "dial", "key": "fault:1/fuel_line", "axis": "x", "from": 0, "to": 160, "preview": 0.0}
    car.cyl(b, "x", (-1.94, 1.66, 3.15), 0.03, 0.16, BARE, None, n=6)
    for t in (0, 60, 120):
        car.cbox(w, -1.86, 1.66, 3.15, 0.02, 0.24, 0.025, P.iron("#93301c", 0.3), rot=(t, 0, 0))
    car.cyl(w, "x", (-1.86, 1.66, 3.15), 0.125, 0.025, P.iron("#93301c", 0.3), None, n=10)
    leak = car.bone("fuel_leak")
    car.rig[leak] = dict(type="when", key="fault:1/fuel_line", min=0.5, preview=0)
    car.box(leak, -1.98, 1.258, 2.75, -1.25, 1.264, 3.75, puddle(), faces=("top",))
    T.lamp(car, "fuel_bad", "fault:1/fuel_line", -2.17, 2.12, 3.2, 0.045, "left", "#ff2a18")
    car.box(b, -2.198, 2.02, 2.98, -2.19, 2.22, 3.42, P.label("FUEL", bg="#5b2a1d"), faces=("left",))
    T.dial(car, "fuel_press", -2.15, 2.62, 3.2, 0.13, "left", P.gauge("FUEL", 9, -0.2), "fuel")
    car.cyl(b, "x", (-2.18, 2.62, 3.2), 0.15, 0.05, BARE, None, n=10)
    T.conduit(car, [(-2.12, 1.95, 3.7), (-2.12, 4.24, 3.7)], 0.025, cu)
    T.conduit(car, [(-2.12, 1.95, 2.95), (-2.12, 2.45, 3.12)], 0.012, cu)


def puddle():
    def paint(w, h, face, rng):
        from kit.materials import noise
        r, _ = P.polar(w, h)
        d = r + 0.8 * (noise(w, h, 18, rng, 3) - 0.5)
        a = (d < 0.7) * 1.0
        v = np.broadcast_to(P.hexc("#1a130c"), (h, w, 3)) * 1.0
        n = noise(w, h, 9, rng, 2)[..., None]
        v = v + np.array([0.10, 0.05, 0.12]) * P.smooth(n, 0.55, 0.7) + np.array([0.02, 0.09, 0.07]) * P.smooth(1 - n, 0.55, 0.7)
        return P.rgba(v, a * 0.88)
    return paint


def manifold(car):
    """Cooling manifold: a stack of pipes with valve wheels, a pressure dial and a sight glass."""
    b = "body"
    x0, y0, z0, x1, y1, z1 = F["manifold"]
    blue, cu = P.iron("#3c5a66", 0.4), P.copper()
    car.box(b, x0, y0, z0, x1, y0 + 0.14, z1, IRON)
    car.box(b, x0, y0, z0 + 0.03, x0 + 0.08, y1, z1 - 0.03, P.iron("#4a4f50", 0.4))
    for i, z in enumerate((-3.45, -3.2, -2.95)):
        car.cyl(b, "y", (-1.92, 2.02, z), 0.095, 1.36, (blue, cu, blue)[i], P.disc(BARE), n=8)
        for y in (1.5, 2.0, 2.5):
            car.cyl(b, "y", (-1.92, y, z), 0.12, 0.05, BARE, None, n=8, share="flange_m")
    for y in (1.62, 2.72):
        car.cyl(b, "z", (-1.86, y, -3.2), 0.115, 0.78, blue, P.disc(BARE), n=8)
    for i, (y, z) in enumerate(((2.22, -3.45), (2.22, -2.95), (1.86, -3.2))):
        w = car.bone(f"manifold_valve{i}", pivot=(-1.68, y, z))
        car.rig[w] = {"type": "dial", "key": "fault:1/cooling_manifold", "axis": "x", "from": 0, "to": (150, -110, 200)[i], "preview": 0.0}
        car.cyl(b, "x", (-1.76, y, z), 0.028, 0.2, BARE, None, n=6)
        for t in (0, 60, 120):
            car.cbox(w, -1.67, y, z, 0.02, 0.2, 0.024, P.iron("#93301c", 0.3), rot=(t, 0, 0))
        car.cyl(w, "x", (-1.67, y, z), 0.11, 0.024, P.iron("#93301c", 0.3), None, n=10)
    T.dial(car, "manifold", -1.70, 2.52, -3.2, 0.12, "left", P.gauge("BAR", 9, 0.78), "temperature")
    car.cyl(b, "x", (-1.76, 2.52, -3.2), 0.13, 0.1, BARE, None, n=10)
    car.cbox("lamps_instrument", -1.76, 2.95, -3.45, 0.05, 0.3, 0.05, P.lens("#48b8d8", "#c8f4ff", 0.4), density=4)
    T.lamp(car, "manifold_bad", "fault:1/cooling_manifold", -1.84, 3.06, -3.2, 0.05, "left", "#ff2a18")
    car.box(b, -1.9, 2.9, -3.35, -1.85, 3.12, -2.85, P.iron("#3a3d3d", 0.4))
    car.box(b, -1.848, 2.93, -3.12, -1.842, 3.10, -2.88, P.label("COOL", bg="#2d4a55"), faces=("left",))
    car.pipe(b, [(-1.92, 2.7, -3.45), (-1.92, 4.05, -3.45), (-1.7, 4.12, -3.0), (-1.7, 4.12, 1.0)], 0.06, blue, BARE)
    car.pipe(b, [(-1.92, 2.7, -2.95), (-1.92, 3.95, -2.95), (-1.5, 4.12, -2.6), (-1.5, 4.12, 1.0)], 0.06, cu, BARE)


def tools(car):
    """Tool cabinet, drums, lockers, spare parts, chain hoist."""
    b = "body"
    x0, y0, z0, x1, y1, z1 = F["tool_cabinet"]
    red = P.iron("#7d2c1e", 0.35)
    car.box(b, x0 + 0.03, y0 + 0.08, z0, x1, y1, z1, red)
    car.box(b, x0 + 0.06, y0, z0 + 0.03, x1, y0 + 0.08, z1 - 0.03, DARK)
    y = y0 + 0.12
    for i, h in enumerate((0.3, 0.24, 0.2, 0.16, 0.13, 0.11, 0.11, 0.11)):
        car.box(b, x0, y, z0 + 0.03, x0 + 0.03, y + h - 0.02, z1 - 0.03, P.iron("#8a3524", 0.3))
        car.cbox(b, x0 - 0.015, y + h - 0.06, (z0 + z1) / 2, 0.03, 0.025, 0.5, BARE)
        y += h
    T.toolbox(car, 1.95, y1, -3.2, 0.6, "#3c5a44")
    # Two drums in the rear corner
    car.box(b, -2.2, 1.25, -7.62, -1.44, 1.31, -6.84, Mat.wood("#4a3a28", planks=5))
    T.barrel(car, -1.82, 1.31, -7.23, 0.36, 0.84, "#4d5a3f")
    T.jerrycan(car, -1.98, 2.16, -7.3, "#5d2a1c")
    T.extinguisher(car, -1.0, 1.75, 7.58, 1)
    # Chain hoist on a rail along the ceiling
    car.box(b, -0.62, 4.1, -5.0, -0.5, 4.24, 4.6, P.iron("#8a6a22", 0.5))
    for z in np.arange(-4.6, 4.7, 1.84):
        car.cbox(b, -0.56, 4.23, z, 0.2, 0.04, 0.12, IRON)
    car.cbox(b, -0.56, 4.02, 3.3, 0.22, 0.16, 0.26, YELLOW)
    car.cyl(b, "x", (-0.56, 4.0, 3.3), 0.09, 0.26, BARE, P.disc(BARE), n=8)
    for i in range(3):
        car.cbox(b, -0.56, 3.9 - i * 0.07, 3.3, 0.02 if i % 2 else 0.045, 0.07, 0.045 if i % 2 else 0.02, BARE)
    car.box(b, -0.62, 3.62, 3.24, -0.50, 3.74, 3.36, RUSTY)
    # Spare fuses, belts and hoses on hooks between the aft windows (left) and by the doors
    for i, (z, r) in enumerate(((1.02, 0.17), (-1.18, 0.2))):
        car.cyl(b, "x", (2.13, 2.75, z), r, 0.09, RUBBER, None, n=12)
        car.cyl(b, "x", (2.13, 2.75, z), r * 0.8, 0.09, RUBBER, None, n=12)
        car.cbox(b, 2.12, 2.75 + r * 0.9, z, 0.16, 0.03, 0.03, BARE)
    T.poster(car, "right", 2.2, -2.2, 3.72, 0.9, 0.42, P.label("CHECK FUSES|CHECK FUEL", bg="#a2946f", fg="#2a2018"))
    T.pegboard(car, 1, -5.0, 1.5, -3.75, 2.2, seed=7)
    T.shelf(car, 1, -4.95, -3.75, 3.55, 0.26, 7, seed=3)
    T.shelf(car, -1, -5.0, -3.75, 3.55, 0.26, 7, seed=6)
    T.crate(car, -2.18, 1.25, -5.05, -1.72, 1.6, -4.4, "#56503a")
    # Small vent fan in the front wall
    car.cbox(b, 1.35, 3.55, 7.68, 0.62, 0.62, 0.05, IRON)
    T.fan(car, "vent_fan", "z", (1.35, 3.55, 7.64), 0.26, "power", 700, 5, faces=("back",))
    car.cbox(b, 1.35, 3.55, 7.61, 0.56, 0.56, 0.0, P.mesh("#6d6d66", 5, diamond=False), faces=("back",))


def services(car):
    """Pipes, trays and ducts under the ceiling, floor hatches, warning lines."""
    b = "body"
    T.cable_tray(car, 1.25, -5.0, 7.6, seed=21)
    T.cable_tray(car, 0.95, -5.0, 7.6, seed=22)
    duct = P.iron("#6b6d68", 0.3)
    for a, e in T.split(-5.3, 7.6, 1.6):
        car.box(b, -2.19, 3.88, a + 0.02, -1.83, 4.24, e - 0.02, duct)
        car.box(b, -2.195, 3.86, e - 0.03, -1.81, 4.245, e + 0.03, IRON)
    for z in (6.2, 1.1, -1.7):
        car.box(b, -1.828, 3.94, z - 0.3, -1.82, 4.16, z + 0.3, P.grille("#3a3b39", 3, open_=False), faces=("left",))
    T.conduit(car, [(2.14, 4.12, 7.6), (2.14, 4.12, -5.1)], 0.03)
    T.conduit(car, [(2.14, 4.02, 7.6), (2.14, 4.02, -5.1)], 0.022, P.copper())
    for z in (6.6, 1.05, -1.15):
        T.conduit(car, [(2.16, 4.0, z), (2.16, 1.3, z)], 0.02)
        car.cbox(b, 2.14, 1.9, z, 0.09, 0.16, 0.12, IRON)
    # Floor: yellow edge lines and an inspection hatch
    line = Mat.painted("#a8842a", wear=0.75)
    for a, e in T.split(-5.0, 7.6, 2.5):
        for x in (-0.9, 0.9):
            car.box(b, x - 0.03, 1.25, a, x + 0.03, 1.254, e, line, faces=("top",))
    car.box(b, -0.55, 1.25, -1.0, 0.55, 1.268, 0.2, P.treadplate("#5a5850"), faces=but("bottom"))
    for x in (-0.45, 0.45):
        car.cbox(b, x, 1.272, -0.4, 0.06, 0.012, 0.16, BARE)


def roof(car):
    """Vents and trunking; the middle front stays free for the cooler, the middle rear for the booster."""
    b, y = "body", L.ROOF
    car.cyl(b, "y", (1.93, y + 0.28, -6.95), 0.09, 0.56, P.iron("#4a3026", 0.8), None, n=8)
    car.cyl(b, "y", (1.93, y + 0.58, -6.95), 0.15, 0.04, RUSTY, P.disc(RUSTY), n=8)
    for x, z in ((-1.9, 6.6), (1.9, 6.6), (-1.9, -1.4)):
        car.cyl(b, "y", (x, y + 0.1, z), 0.16, 0.2, P.iron("#5c5d58", 0.5), None, n=10)
        car.cyl(b, "y", (x, y + 0.24, z), 0.26, 0.09, P.iron("#5c5d58", 0.5), P.disc(P.iron("#5c5d58", 0.5)), n=10)
    for x in (1.98, 2.15):
        car.pipe(b, [(x, y + 0.06, -4.6), (x, y + 0.06, 5.8)], 0.04, P.copper() if x < 2 else IRON)
    for z in np.arange(-4.2, 5.8, 1.6):
        car.box(b, 1.9, y, z - 0.05, 2.24, y + 0.12, z + 0.05, IRON)
    # Bolted base plates waiting for the upgrades
    for x in (-1.45, 1.45):
        for z in (1.15, 3.85):
            car.cbox(b, x, y + 0.02, z, 0.3, 0.04, 0.3, RUSTY)
    for z in (-4.4, -2.8):
        car.box(b, -0.9, y, z - 0.08, 0.9, y + 0.035, z + 0.08, RUSTY)
    car.box(b, -2.1, y, 4.6, -1.2, y + 0.16, 5.8, P.iron("#4a5052", 0.55), mats={"top": P.grille("#3f4342", 4, open_=False)})
