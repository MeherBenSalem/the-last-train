"""Parts shared by the carriages: body shell, windows, doors, running gear, couplings, lamps, damage panels.

Every bone that does something in the game is described in car.rig; see rendering/train/client/Rig.java for the meaning of each entry.
"""
import numpy as np

import train_layout as L
from kit import Mat
from kit.materials import hexc

from . import paint as P
from .common import SIDES, but
from .paint import Canvas

IRON, DARK, BARE, RUBBER = P.iron(), P.iron("#262524", 0.35), P.bare(), P.rubber()
RUSTY = P.iron("#4a3328", 0.8)
HAZ = Mat.hazard(width=4)
CREAM = "#b9ab88"


class Style:
    """Colours and lettering of one carriage."""

    def __init__(self, body, band, inner_low, inner_high, floor, seed, rust=0.5, roof="#35373a"):
        self.body, self.band, self.inner_low, self.inner_high, self.floor, self.seed, self.rust, self.roof = body, band, inner_low, inner_high, floor, seed, rust, roof


def canvases(style, windows, door, decorate=None):
    """Paints the ten large surfaces of a carriage. decorate(c) adds lettering and marks before the rust goes on."""
    s, HL, HW = style.seed, L.HL, L.HW
    c = {}
    for i, (f, sx) in enumerate((("left", 1), ("right", -1))):
        o = c["out_" + f] = Canvas(f, (0, 0.95, -HL), (0, L.ROOF, HL), style.body, s + i)
        o.band((0, 1.92, -HL), (0, 2.22, HL), style.band, ragged=0.36)
        o.band((0, 0.95, -HL), (0, 1.22, HL), "#201f1d", ragged=0.1, strength=0.85)
        o.seams(us=[-7.7, -6.3, -5.2, -3.2, -1.3, 1.2, 3.2, 5.2, 6.4, 7.7], vs=[1.25, 4.2], rivets=6)
        n = c["in_" + f] = Canvas("right" if f == "left" else "left", (0, L.FLOOR, -7.7), (0, L.CEIL, 7.7), style.inner_high, s + 10 + i, mottle=0.16)
        n.band((0, L.FLOOR, -7.7), (0, 2.3, 7.7), style.inner_low)
        n.band((0, 2.27, -7.7), (0, 2.33, 7.7), "#2b2723", strength=0.8)
        n.seams(us=[-5.2, -3.2, -1.3, 1.2, 3.2, 5.2], vs=[], rivets=7, depth=0.3)
    for i, f in enumerate(("front", "back")):
        e = c["out_" + f] = Canvas(f, (-HW, 0.95, 0), (HW, L.ROOF, 0), style.body, s + 20 + i)
        e.band((-HW, 0.95, 0), (HW, 1.22, 0), "#201f1d", ragged=0.1, strength=0.85)
        e.seams(us=[-1.5, 1.5], vs=[1.25, 4.2], rivets=6)
        n = c["in_" + f] = Canvas("back" if f == "front" else "front", (-2.2, L.FLOOR, 0), (2.2, L.CEIL, 0), style.inner_high, s + 30 + i, mottle=0.16)
        n.band((-2.2, L.FLOOR, 0), (2.2, 2.3, 0), style.inner_low)
        n.band((-2.2, 2.27, 0), (2.2, 2.33, 0), "#2b2723", strength=0.8)
    r = c["roof"] = Canvas("top", (-HW, 0, -HL), (HW, 0, HL), style.roof, s + 40)
    r.seams(us=[-1.25, 1.25], vs=[-6, -4, -2, 0, 2, 4, 6], rivets=6)
    k = c["ceiling"] = Canvas("bottom", (-2.2, 0, -7.7), (2.2, 0, 7.7), "#4b4a45", s + 41)
    k.seams(us=[-1.1, 1.1], vs=[-6, -4, -2, 0, 2, 4, 6], rivets=8, depth=0.35)
    if decorate:
        decorate(c)
    for f in ("left", "right"):
        o, n = c["out_" + f], c["in_" + f]
        for a, b in windows:
            o.opening((0, L.SILL, a), (0, L.HEAD, b), 1.3)
            n.opening((0, L.SILL, a), (0, L.HEAD, b), 0.8)
        o.opening((0, L.FLOOR, door[0]), (0, 3.5, door[1]), 0.8)
        o.rust(style.rust).dirt(0.55, 0.08, mud=0.45).scratches(26, (4, 16), 0.12).finish()
        n.rust(style.rust * 0.62).dirt(0.5, 0.2).scratches(18, (4, 14), 0.08).finish()
    for f in ("front", "back"):
        c["out_" + f].rust(style.rust).dirt(0.55, 0.08, mud=0.4).scratches(8, (4, 14), 0.12).finish()
        c["in_" + f].rust(style.rust * 0.6).dirt(0.5, 0.2).scratches(6, (4, 14), 0.08).finish()
    r.rust(style.rust * 0.9).dirt(0.45).scratches(18, (4, 16), 0.1).finish()
    k.rust(style.rust * 0.55).dirt(0.5).finish()
    return c


def wall_boxes(windows, door):
    """(z0, z1, y0, y1) of the solid wall pieces of one side, as in the collision layout."""
    out = [(a, b, L.FLOOR, L.CEIL) for a, b in L.rect_minus(-7.7, 7.7, list(windows) + [door])]
    for a, b in windows:
        out += [(a, b, L.FLOOR, L.SILL), (a, b, L.HEAD, L.CEIL)]
    out.append((door[0], door[1], 3.5, L.CEIL))
    return out


def shell(car, style, c, windows, door, holes=(), front=True, hatch=True, floor_mat=None, deck=False):
    """Walls, floor, roof, ends. holes: (side, z, y, width, height) panels that tear open as the hull weakens, first ones first."""
    b = car.bone("body", static=True)
    edge = P.iron(style.inner_low, 0.5)
    for side, name in ((1, "left"), (-1, "right")):
        o, n = c["out_" + name], c["in_" + name]
        xa, xb = side * L.IN, side * L.HW
        inner = "right" if side > 0 else "left"
        cuts = [(i, h) for i, h in enumerate(holes) if h[0] == name]
        for z0, z1, y0, y1 in wall_boxes(windows, door):
            here = [(i, h) for i, h in cuts if z0 <= h[1] - h[3] / 2 and h[1] + h[3] / 2 <= z1 and y0 <= h[2] - h[4] / 2 and h[2] + h[4] / 2 <= y1]
            todo = [(z0, z1, y0, y1)]
            for i, (_, z, y, w, h) in here:
                a0, a1, d0, d1 = z - w / 2, z + w / 2, y - h / 2, y + h / 2
                nxt = []
                for q in todo:
                    if q[0] <= a0 and a1 <= q[1] and q[2] <= d0 and d1 <= q[3]:
                        nxt += [(q[0], a0, q[2], q[3]), (a1, q[1], q[2], q[3]), (a0, a1, q[2], d0), (a0, a1, d1, q[3])]
                    else:
                        nxt.append(q)
                todo = [q for q in nxt if q[1] - q[0] > 1e-6 and q[3] - q[2] > 1e-6]
                hole_panel(car, i, side, name, xa, xb, (a0, a1, d0, d1), o, n)
            for q in todo:
                for z2, z3 in split(q[0], q[1], 2.05):
                    bx = (xa, q[2], z2, xb, q[3], z3)
                    car.box(b, *bx, edge, faces=but(), mats={name: o.piece(*bx), inner: n.piece(*bx)})
        # Edge of the floor and of the roof
        for z2, z3 in split(-L.HL, L.HL, 2.7):
            q = (side * 2.2, 0.95, z2, xb, L.FLOOR, z3)
            car.box(b, *q, DARK, mats={name: o.piece(*q)}, faces=(name, "bottom", "front", "back"))
            q = (side * 1.25, L.CEIL, z2, xb, L.ROOF, z3)
            car.box(b, *q, DARK, mats={name: o.piece(*q), "top": c["roof"].piece(*q), "bottom": c["ceiling"].piece(*q)}, faces=(name, "top", "bottom", "front", "back"))
    # Middle of the roof, with the hatch opening
    hx0, hz0, hx1, hz1 = L.HATCH
    for z2, z3 in split(-L.HL, L.HL, 2.7):
        q = (-1.25, L.CEIL, z2, 1.25, L.ROOF, z3)
        car.box(b, *q, DARK, mats={"top": c["roof"].piece(*q), "bottom": c["ceiling"].piece(*q)}, faces=("top", "bottom", "front", "back"))
    if hatch:
        punch(car, b, (hx0, L.CEIL, hz0, hx1, L.ROOF, hz1), c, DARK)
    # Floor
    fm = floor_mat or P.treadplate(style.floor)
    for z2, z3 in split(-L.HL, L.HL, 2.0):
        for x2, x3 in ((-2.2, -0.75), (-0.75, 0.75), (0.75, 2.2)):
            car.box(b, x2, 0.95, z2, x3, L.FLOOR, z3, DARK, mats={"top": fm}, faces=("top", "bottom", "front", "back"))
    # Ends
    for end, name in ((1, "front"), (-1, "back")):
        if end == 1 and not front:
            continue
        o, n = c["out_" + name], c["in_" + name]
        za, zb = end * 7.7, end * 8.0
        inner = "back" if end > 0 else "front"
        for q in ((-2.5, L.FLOOR, za, -0.6, L.CEIL, zb), (0.6, L.FLOOR, za, 2.5, L.CEIL, zb), (-0.6, 3.4, za, 0.6, L.CEIL, zb)):
            m = {name: o.piece(*q), inner: n.piece(*q)}
            for side, sn in ((1, "left"), (-1, "right")):
                if max(side * q[0], side * q[3]) == 2.5:
                    m[sn] = c["out_" + sn].piece(*q)
            car.box(b, *q, edge, mats=m)
        gangway(car, b, end, deck and end < 0)
    trim(car, b, style, windows, door, deck, holes)
    return b


def split(a, b, step):
    n = max(1, int(np.ceil((b - a) / step - 1e-6)))
    e = [a + (b - a) * i / n for i in range(n + 1)]
    return list(zip(e, e[1:]))


def punch(car, bone, hole, c, mat):
    """Cuts a rectangular opening through the roof boxes."""
    x0, y0, z0, x1, y1, z1 = hole
    out = []
    for q in car.m.bones[bone].cubes:
        a = q["local"]
        if a[1] < L.CEIL - 1e-6 or a[4] > L.ROOF + 1e-6 or a[0] >= x1 or a[3] <= x0 or a[2] >= z1 or a[5] <= z0:
            out.append(q)
            continue
        parts = [(a[0], a[2], x0, a[5]), (x1, a[2], a[3], a[5]), (max(a[0], x0), a[2], min(a[3], x1), z0), (max(a[0], x0), z1, min(a[3], x1), a[5])]
        for px0, pz0, px1, pz1 in parts:
            if px1 - px0 > 1e-6 and pz1 - pz0 > 1e-6:
                p = (px0, a[1], pz0, px1, a[4], pz1)
                car.box(bone, *p, mat, mats={"top": c["roof"].piece(*p), "bottom": c["ceiling"].piece(*p),
                                             "left": c["out_left"].piece(*p) if px1 >= 2.5 else mat, "right": c["out_right"].piece(*p) if px0 <= -2.5 else mat})
                out.append(car.m.bones[bone].cubes.pop())
    car.m.bones[bone].cubes = out


def hole_panel(car, i, side, name, xa, xb, q, o, n):
    """A wall panel in two versions: whole, and torn open with bent metal around the hole."""
    a0, a1, d0, d1 = q
    inner = "right" if side > 0 else "left"
    level = [0.72, 0.55, 0.4, 0.28, 0.18, 0.1][min(i, 5)]
    bx = (xa, d0, a0, xb, d1, a1)
    ok, bad = car.bone(f"hull{i}_ok"), car.bone(f"hull{i}_torn")
    car.rig[ok], car.rig[bad] = dict(type="hull", above=level), dict(type="hull", below=level)
    car.box(ok, *bx, IRON, mats={name: o.piece(*bx), inner: n.piece(*bx)}, faces=(name, inner))
    centre, size = ((xa + xb) / 2, (d0 + d1) / 2, (a0 + a1) / 2), ((a1 - a0) * 0.62, (d1 - d0) * 0.62)
    car.box(bad, *bx, IRON, mats={name: o.hole(centre, size, i + 7).piece(*bx), inner: n.hole(centre, size, i + 7).piece(*bx)}, faces=(name, inner))
    rng = np.random.default_rng(100 + i)
    for k in range(9):  # petals bent in or out
        t = k / 9 * 2 * np.pi + rng.uniform(-0.2, 0.2)
        y, z = centre[1] + np.sin(t) * size[1] * 0.52, centre[2] + np.cos(t) * size[0] * 0.52
        l, w = rng.uniform(0.12, 0.26), rng.uniform(0.07, 0.15)
        inward = k % 3 != 0
        x = xa if inward else xb
        d = (-side if inward else side) * l * 0.7
        car.strut(bad, (x, y, z), (x + d, y - np.sin(t) * l * 0.45 - 0.02, z - np.cos(t) * l * 0.45), 0.02, RUSTY, h=w)


def gangway(car, b, end, deck):
    z0, z1 = end * 8.0, end * 8.56
    if deck:
        rear_deck(car, b)
        return
    plate = P.treadplate("#4a4945")
    car.box(b, -0.95, 1.05, z0, 0.95, L.FLOOR, z1, DARK, mats={"top": plate})
    for s in (-1, 1):
        x = s * 1.0
        for z in (z0 + end * 0.05, z1 - end * 0.05):
            car.cbox(b, x, 1.85, z, 0.07, 1.2, 0.07, RUSTY)
        for y in (2.42, 1.95, 1.5):
            car.cbox(b, x, y, (z0 + z1) / 2, 0.06, 0.06, 0.5, IRON)
        car.box(b, s * 0.96, 1.25, z0, s * 1.04, 1.42, z1, HAZ)
        car.cbox(b, s * 0.72, 3.0, end * 8.05, 0.10, 1.0, 0.1, RUBBER)  # rubber buffers beside the door
    # Door surround and a small lamp hood
    car.frame(b, "front" if end > 0 else "back", -0.6, L.FLOOR, 0.6, 3.4, z0, 0.1, 0.05, IRON)
    car.box(b, -0.8, 3.55, z0, 0.8, 3.62, end * 8.3, IRON)


def rear_deck(car, b):
    z1 = L.DECK
    plate = P.treadplate("#4a4945")
    car.box(b, -2.3, 1.05, -8.0, 0, L.FLOOR, z1, DARK, mats={"top": plate})
    car.box(b, 0, 1.05, -8.0, 2.3, L.FLOOR, z1, DARK, mats={"top": plate})
    for s in (-1, 1):
        for z in (-8.06, -8.72, z1 + 0.05):
            car.cbox(b, s * 2.25, 1.78, z, 0.08, 1.05, 0.08, RUSTY)
        car.cbox(b, s * 0.6, 1.78, z1 + 0.05, 0.08, 1.05, 0.08, RUSTY)
        for y in (2.27, 1.9, 1.55):
            car.box(b, s * 2.22, y - 0.03, -8.0, s * 2.28, y + 0.03, z1, IRON)
            car.box(b, s * 0.6, y - 0.03, z1 + 0.02, s * 2.25, y + 0.03, z1 + 0.08, IRON)
        car.box(b, s * 0.62, 1.25, z1 + 0.03, s * 2.2, 1.5, z1 + 0.07, HAZ)
        car.box(b, s * 0.5, 0.5, z1, s * 0.56, 1.1, z1 - 0.06, IRON)
        car.strut(b, (s * 1.9, 0.98, -8.0), (s * 1.9, 1.05, z1 + 0.1), 0.12, RUSTY)
    car.box(b, -0.55, 0.45, z1, 0.55, 0.52, z1 - 0.35, IRON, mats={"top": plate})
    car.box(b, -0.55, 0.52, z1 - 0.33, 0.55, 0.65, z1 - 0.35, HAZ)
    car.frame(b, "back", -0.6, L.FLOOR, 0.6, 3.4, -8.0, 0.12, 0.06, IRON)


def trim(car, b, style, windows, door, deck, holes=()):
    """Relief on the outside: ribs, frames, gutters, door rails, handles, vents, conduit."""
    body = P.iron(style.body, 0.55)
    for side, name in ((1, "left"), (-1, "right")):
        x = side * L.HW
        out = but("right" if side > 0 else "left")
        for a, z in split(-L.HL, L.HL, 2.7):
            car.box(b, x, 4.18, a, x + side * 0.07, 4.27, z, body, faces=out)       # gutter
            car.box(b, x, 1.2, a, x + side * 0.05, 1.3, z, DARK, faces=out)          # sole bar
            car.box(b, x, 0.93, a, x + side * 0.03, 0.99, z, RUSTY, faces=out)
        ribs = [z for z in (-7.86, -5.35, -3.2, -1.25, 1.2, 3.2, 5.12, 7.86) if not any(a - 0.12 < z < e + 0.12 for a, e in [*windows, door])
                and not any(h[0] == name and abs(h[1] - z) < h[3] / 2 + 0.1 for h in holes)]
        for z in ribs:
            car.box(b, x, 1.3, z - 0.06, x + side * 0.05, 4.18, z + 0.06, body, faces=out)
        for a, e in windows:
            car.frame(b, name, a, L.SILL, e, L.HEAD, x, 0.07, 0.045, IRON)
            car.box(b, x, L.SILL - 0.13, a - 0.1, x + side * 0.1, L.SILL - 0.06, e + 0.1, RUSTY, faces=out)
            car.box(b, x, L.HEAD + 0.07, a - 0.12, x + side * 0.14, L.HEAD + 0.11, e + 0.12, IRON, faces=out)
            car.frame(b, "right" if side > 0 else "left", a, L.SILL, e, L.HEAD, side * L.IN, 0.06, 0.03, IRON)
        a, e = door
        car.frame(b, name, a, L.FLOOR, e, 3.5, x, 0.08, 0.05, IRON)
        car.frame(b, "right" if side > 0 else "left", a, L.FLOOR, e, 3.5, side * L.IN, 0.07, 0.03, IRON)
        # Step below the door
        car.box(b, side * 2.5, 0.6, a, side * 2.9, 0.65, e, IRON, mats={"top": P.treadplate("#5a574f")})
        car.box(b, side * 2.86, 0.45, a, side * 2.9, 0.6, e, HAZ)
        for z in (a + 0.08, e - 0.08):
            car.strut(b, (side * 2.45, 0.98, z), (side * 2.84, 0.62, z), 0.05, RUSTY)
        for z in (a - 0.2, e + 0.2):  # grab rails
            car.cbox(b, x + side * 0.11, 2.2, z, 0.045, 1.3, 0.045, P.bare("#8a8063", 0.25))
            for y in (1.6, 2.8):
                car.cbox(b, x + side * 0.06, y, z, 0.12, 0.05, 0.05, IRON)
        # Lamp hood above the door
        car.cbox(b, x + side * 0.1, 3.98, (a + e) / 2, 0.2, 0.05, 0.36, IRON)
    # Outside ladder, right rear
    lad = P.bare("#6f675a", 0.6)
    for z in (-7.3, -6.6):
        car.cbox(b, -2.78, 2.65, z, 0.06, 4.3, 0.06, lad)
        for y in (0.8, 2.6, 4.3):
            car.box(b, -2.5, y - 0.03, z - 0.03, -2.78, y + 0.03, z + 0.03, IRON)
    for i in range(13):
        car.cbox(b, -2.78, 0.62 + i * 0.33, -6.95, 0.045, 0.045, 0.7, lad, share="rung")


def windows(car, spans, glass=None):
    for side, n, name in ((1, "l", "left"), (-1, "r", "right")):
        for i, (a, e) in enumerate(spans):
            part = f"window_{n}{i}"
            w, k = car.bone(part), car.bone(part + "_broken")
            car.rig[w], car.rig[k] = dict(type="show", part=part, when="closed"), dict(type="show", part=part, when="open")
            x = side * 2.35
            m = P.dirty_glass(cracks=1 if (i + side) % 3 == 0 else 0)
            car.box(w, x - 0.012, L.SILL, a, x + 0.012, L.HEAD, e, m, faces=("left", "right"))
            car.cbox(w, x, (L.SILL + L.HEAD) / 2, (a + e) / 2, 0.05, 1.0, 0.045, IRON, faces=but("top", "bottom"))
            car.box(k, x - 0.012, L.SILL, a, x + 0.012, L.HEAD, e, P.shards(), faces=("left", "right"))
            for z in (a + 0.12, e - 0.2):  # bits on the sill
                car.cbox(k, side * 2.3, L.SILL + 0.012, z, 0.16, 0.02, 0.1, P.shards("#a9bbba"), faces=("top",))


def door_leaf(color, seed, text=None, window=True, wide=True):
    base = P.iron(color, 0.5)

    def paint(w, h, face, rng):
        img = base(w, h, face, rng)
        if h > 20 and w > 8:
            for y in (int(h * 0.56), int(h * 0.60), int(h * 0.93)):
                img[y, 2:w - 2, :3] *= 0.55
                img[y + 1, 2:w - 2, :3] = np.clip(img[y + 1, 2:w - 2, :3] * 1.25, 0, 1)
            img[int(h * 0.94):, :, :3] *= 0.6
            if text:
                t = P.glyphs(text)
                y, x = int(h * 0.66), (w - t.shape[1]) // 2
                if x > 0:
                    m = t > 0
                    img[y:y + 7, x:x + t.shape[1], :3][m] = hexc(CREAM) * 0.85
        return img
    return paint


def wreck(car, door, part, axis, faces, edge, inward, y0, y1):
    """Claw gashes and torn metal on a door leaf, shown once the door is broken. axis: along the leaf, edge: its free edge, inward: +1 or -1 from there."""
    k = car.bone(door + "_wreck", parent=door)
    car.rig[k] = dict(type="when", key=f"fault:{('locomotive', 'engineering', 'living', 'defensive').index(car.name)}/{part}", min=0.5, preview=0)
    slit, lip = Mat.flat("#0d0b0a", 0.1, edges=False), P.bare("#a49d8e", 0.2)

    def put(at, out, y, w, h, t, mat, turn=0.0):
        c = [at, y, out] if axis == "x" else [out, y, at]
        s = [w, h, t] if axis == "x" else [t, h, w]
        car.cbox(k, *c, *s, mat, rot=(0, 0, turn) if axis == "x" else (turn, 0, 0))
    for f in faces:  # outward positions of the two skins of the leaf
        o = 1 if f > sum(faces) / 2 else -1
        for i in range(4):
            at, y = edge + inward * (0.13 + 0.105 * i), y0 + (0.42 if i % 2 else 0.5) * (y1 - y0) - 0.05 * i
            h, turn = (0.62, 0.8, 0.74, 0.5)[i], inward * 16.0
            put(at, f + o * 0.016, y, 0.035, h, 0.012, slit, turn)
            put(at + inward * 0.03, f + o * 0.026, y, 0.022, h * 0.92, 0.03, lip, turn)
        # The free edge is peeled open at the lock
        for j, (y, h, w) in enumerate(((y0 + 0.30 * (y1 - y0), 0.30, 0.16), (y0 + 0.12 * (y1 - y0), 0.22, 0.11))):
            put(edge + inward * w / 2, f + o * 0.045, y, w, h, 0.02, RUSTY, (9, -13)[j])
            put(edge + inward * 0.012, f + o * 0.062, y, 0.024, h * 0.96, 0.03, lip, (9, -13)[j])


def doors(car, door, color, single=False):
    """Side doors. They slide inside the wall, whose faces hide them when open."""
    a, e = door
    for side, name in ((1, "left"), (-1, "right")):
        x0, x1 = side * 2.27, side * 2.43
        leaves = [("", a, e, (0, 0, -(e - a) + 0.02))] if single else [("_f", (a + e) / 2, e, (0, 0, (e - a) / 2 - 0.02)), ("_b", a, (a + e) / 2, (0, 0, -(e - a) / 2 + 0.02))]
        for suffix, z0, z1, to in leaves:
            d = car.bone(f"door_{name}{suffix}", pivot=(side * 2.35, L.FLOOR, z0 if to[2] < 0 else z1))
            car.rig[d] = dict(type="slide", part=f"door_{name}", to=list(to))
            m, w = door_leaf(color, 3), z1 - z0
            # Frame of the leaf around its own small window
            car.box(d, x0, L.FLOOR, z0, x1, 2.45, z1, m)
            car.box(d, x0, 3.2, z0, x1, 3.5, z1, m)
            car.box(d, x0, 2.45, z0, x1, 3.2, z0 + 0.14, m)
            car.box(d, x0, 2.45, z1 - 0.14, x1, 3.2, z1, m)
            xm = side * 2.35
            car.box(d, xm - 0.01, 2.45, z0 + 0.14, xm + 0.01, 3.2, z1 - 0.14, P.dirty_glass(alpha=0.3), faces=("left", "right"))
            hz = z0 + 0.09 if suffix == "_f" else z1 - 0.09
            for sx in (x0 - side * 0.02, x1 + side * 0.02):
                car.cbox(d, sx, 2.1, hz, 0.05, 0.42, 0.05, BARE)
            car.box(d, x0 - side * 0.012, 1.35, z0 + 0.06, x1 + side * 0.012, 1.5, z1 - 0.06, HAZ, faces=("left", "right"))
            wreck(car, d, f"door_{name}", "z", (x0, x1), *((z1, -1) if to[2] < 0 else (z0, 1)), 1.52, 2.42)


def end_door(car, part, end, color, heavy=False, text=None):
    d = car.bone(part, pivot=(0.6, L.FLOOR, end * 7.85))
    car.rig[d] = dict(type="slide", part=part, to=[1.18, 0, 0])
    z0, z1 = end * 7.78, end * 7.92
    m = door_leaf(color, 5, text)
    if heavy:
        m = P.iron(color, 0.6)
        car.box(d, -0.6, L.FLOOR, z0, 0.6, 3.4, z1, m)
        for y in (1.6, 2.3, 3.0):
            for zz in (z0 - end * 0.03, z1 + end * 0.03):
                car.cbox(d, 0, y, zz, 1.16, 0.14, 0.06, RUSTY)
        car.box(d, -0.5, 2.55, z1 + end * 0.005, 0.5, 2.8, z1 + end * 0.012, P.label("REAR GATE", bg="#3a3a38"), faces=("back",) if end < 0 else ("front",))
    else:
        car.box(d, -0.6, L.FLOOR, z0, 0.6, 2.4, z1, m)
        car.box(d, -0.6, 3.15, z0, 0.6, 3.4, z1, m)
        car.box(d, -0.6, 2.4, z0, -0.36, 3.15, z1, m)
        car.box(d, 0.36, 2.4, z0, 0.6, 3.15, z1, m)
        car.box(d, -0.36, 2.4, end * 7.84, 0.36, 3.15, end * 7.86, P.dirty_glass(alpha=0.3, cracks=1), faces=("front", "back"))
    for zz in (z0 - end * 0.03, z1 + end * 0.03):
        car.cbox(d, -0.48, 2.1, zz, 0.05, 0.4, 0.05, BARE)
    wreck(car, d, part, "x", (z0, z1), -0.6, 1, *((1.72, 2.2) if heavy else (1.4, 2.38)))


def hatch(car, style, c):
    x0, z0, x1, z1 = L.HATCH
    b = "body"
    for q in ((x0 - 0.08, z0 - 0.08, x1 + 0.08, z0), (x0 - 0.08, z1, x1 + 0.08, z1 + 0.08), (x0 - 0.08, z0, x0, z1), (x1, z0, x1 + 0.08, z1)):
        car.box(b, q[0], L.ROOF, q[1], q[2], L.ROOF + 0.06, q[3], RUSTY)
    h = car.bone("hatch", pivot=(x0, 4.6, (z0 + z1) / 2))
    car.rig[h] = dict(type="hinge", part="hatch", axis="z", angle=112)
    car.box(h, x0, 4.5, z0, x1, 4.6, z1, P.iron(style.roof, 0.6), mats={"top": P.treadplate("#4b4a47"), "bottom": Mat.painted("#5b574c", wear=0.5)})
    car.box(h, x0 + 0.12, 4.6, z0 + 0.12, x1 - 0.12, 4.64, z1 - 0.12, HAZ)
    car.cbox(h, x1 - 0.2, 4.44, (z0 + z1) / 2, 0.1, 0.08, 0.34, P.bare("#a08a3c"))
    for z in (z0 + 0.2, z1 - 0.2):
        car.cbox(h, x0 + 0.02, 4.62, z, 0.12, 0.08, 0.14, BARE)
    # Inside ladder
    lad = P.bare("#8c7a45", 0.35)
    for z in (z0 + 0.12, z1 - 0.12):
        car.cbox(b, -2.05, 2.9, z, 0.07, 3.3, 0.07, lad)
    for i in range(10):
        car.cbox(b, -2.05, 1.5 + i * 0.32, (z0 + z1) / 2, 0.05, 0.05, z1 - z0 - 0.24, lad, share="hatchrung")


# ---------------------------------------------------------------------- running gear

def wheelset(car, parent, name, z, r, n=14):
    """An axle with two flanged wheels that roll."""
    a = car.bone(name, pivot=(0, r, z), parent=parent)
    car.rig[a] = dict(type="wheel", radius=r)
    face, back = P.wheel_face(), P.wheel_face("#35322f", 5, "#4b4742")
    for s in (-1, 1):
        car.cyl(a, "x", (s * 1.105, r, z), r, 0.15, P.tread(), face if s > 0 else back, n=n, caps=(s > 0, s < 0), density=3, share=f"wheel{s}")
        car.cyl(a, "x", (s * 1.01, r, z), r + 0.045, 0.045, P.iron("#5b5853", 0.3), back, n=n, density=3, share=f"flange{s}")
        car.cyl(a, "x", (s * 1.22, r, z), 0.12, 0.09, BARE, P.disc(P.iron("#5a564e")), n=6, caps=(s > 0, s < 0), share=f"hub{s}")
    car.cyl(a, "x", (0, r, z), 0.09, 2.0, P.iron("#4e4a45", 0.3), None, n=8, share="axle")
    return a


def bogie(car, name, z, axles, r, loco=False):
    """A two- or three-axle truck. It turns with the track; the axles roll and the springs work."""
    g = car.bone(name, pivot=(0, 0, z))
    car.rig[g] = dict(type="bogie", z=z)
    side = P.iron("#3d3b38", 0.55)
    half = max(axles) + (0.62 if loco else 0.7)
    for s in (-1, 1):
        x = s * 1.42
        if loco:
            car.cbox(g, x, 0.84, z, 0.16, 0.16, 2 * half, side)
            for a in np.arange(-half + 0.25, half, 0.675):
                pass
            for a0, a1 in zip(axles, axles[1:]):
                m = (a0 + a1) / 2
                car.cbox(g, x, 0.56, z + m, 0.13, 0.42, 0.3, side)
                car.cbox(g, x + s * 0.06, 0.60, z + m, 0.05, 0.16, 0.16, BARE)
            for e in (-1, 1):
                car.strut(g, (x, 0.80, z + e * (half - 0.1)), (x, 0.45, z + e * (half - 0.28)), 0.13, side)
        else:
            car.cbox(g, x, 0.62, z, 0.16, 0.22, 1.25, side)
            for e in (-1, 1):
                car.strut(g, (x, 0.64, z + e * 0.6), (x, 0.82, z + e * 1.0), 0.17, side)
                car.cbox(g, x, 0.80, z + e * 1.38, 0.16, 0.14, 0.85, side)
        for i, a in enumerate(axles):
            # Axle box, its spring and a brake shoe
            car.cbox(g, s * 1.44, r, z + a, 0.2, 0.26, 0.28, P.iron("#57524a", 0.5))
            car.cyl(g, "x", (s * 1.555, r, z + a), 0.095, 0.04, BARE, P.disc(P.label("+", fg="#24211f", bg="#8b8578")), n=8, caps=(s > 0, s < 0), share="cap")
            for dz in ((-0.2, 0.2) if not loco else (0,)):
                k = car.bone(f"spring_{name}_{i}_{'l' if s > 0 else 'r'}{'a' if dz < 0 else 'b'}", pivot=(s * 1.44, r + 0.12, z + a), parent=name)
                car.rig[k] = dict(type="spring", phase=round(float(z + a + s), 2))
                h = 0.76 - r - 0.10
                car.cyl(k, "y", (s * 1.44, r + 0.12 + h / 2, z + a + dz), 0.085, h, P.spring(), None, n=6, share="spring", density=3)
            for e in (-1, 1):
                car.cbox(g, s * 1.1, r + 0.02, z + a + e * (r + 0.05), 0.14, 0.3, 0.07, RUSTY, rot=(-e * 8, 0, 0))
    # Cross members and the pivot
    car.cbox(g, 0, 0.72, z, 2.9, 0.2, 0.46, side)
    car.cyl(g, "y", (0, 0.88, z), 0.34, 0.14, IRON, None, n=10)
    for e in (-1, 1):
        car.cbox(g, 0, 0.74, z + e * (half - 0.08), 2.7, 0.12, 0.12, side)
        car.cable(g, (0.7, 0.8, z + e * (half - 0.1)), (0.95, 0.62, z + e * (half - 0.4)), 0.06, 0.02, RUBBER, n=3)
    if loco:
        for a in axles:  # traction motors hang on the axles
            car.cbox(g, 0.1, 0.5, z + a + (0.36 if a <= 0 else -0.36), 1.3, 0.44, 0.4, P.iron("#2f2f2d", 0.4))
    for i, a in enumerate(axles):
        wheelset(car, name, f"axle_{name[-1]}{i}", z + a, r)
    if loco:
        rods(car, name, z, axles, r)
    return g


def rods(car, parent, z, axles, r):
    """Side rods that couple the driven wheels: the motion the eye follows."""
    c = 0.2  # crank radius
    for s, n, phase in ((1, "l", 0.0), (-1, "r", 90.0)):
        for i, a in enumerate(axles):
            k = car.bone(f"crank_{parent[-1]}{i}_{n}", pivot=(0, r, z + a), parent=parent)
            car.rig[k] = dict(type="wheel", radius=r, phase=phase)
            car.cbox(k, s * 1.225, r + c * 0.45, z + a, 0.07, 0.44, 0.17, P.bare("#6e6c67", 0.3))
            car.cbox(k, s * 1.215, r - 0.2, z + a, 0.05, 0.2, 0.42, P.iron("#54514b", 0.4))
            car.cyl(k, "x", (s * 1.29, r + c, z + a), 0.055, 0.12, BARE, P.disc(BARE), n=6, caps=(s > 0, s < 0))
        b = car.bone(f"rod_{parent[-1]}_{n}", pivot=(0, r, z), parent=parent)
        car.rig[b] = dict(type="rod", radius=r, crank=c, phase=phase)
        steel = P.bare("#8e8c86", 0.12)
        car.cbox(b, s * 1.285, r, z, 0.05, 0.12, axles[0] - axles[-1], steel)
        for a in axles:
            car.cyl(b, "x", (s * 1.285, r, z + a), 0.115, 0.06, steel, P.disc(P.bare("#a09c92", 0.1)), n=8, caps=(s > 0, s < 0), share="rodend")


def brake_disc(car, name, z, r):
    for x in (-0.5, 0.5):
        car.cyl(name, "x", (x, r, z), 0.3, 0.06, P.bare("#7c7a75", 0.15), P.wheel_face("#6c6a65", 10), n=12, share="bdisc")


# ---------------------------------------------------------------------- between and below

def coupling(car, end, front_of_train=False):
    """Knuckle coupler, brake hoses and control cable. The bone turns towards the neighbouring carriage."""
    z = end * 7.4
    k = car.bone("coupler_" + ("f" if end > 0 else "r"), pivot=(0, 0.75, z))
    car.rig[k] = dict(type="coupler", end=end)
    car.box(k, -0.13, 0.62, z, 0.13, 0.88, end * 8.25, P.iron("#4a4742", 0.5))
    car.box(k, -0.22, 0.52, end * 8.2, 0.22, 0.98, end * 8.38, RUSTY)
    car.box(k, -0.24, 0.56, end * 8.36, -0.06, 0.94, end * 8.56, P.bare("#6a645a", 0.45))
    car.box(k, 0.10, 0.60, end * 8.36, 0.25, 0.90, end * 8.5, P.bare("#6a645a", 0.45), rot=(0, end * 14, 0))
    car.cyl(k, "y", (-0.13, 0.75, end * 8.47), 0.05, 0.56, BARE, P.disc(BARE), n=6)
    car.strut(k, (0.02, 1.0, end * 8.3), (0.4, 1.02, end * 8.2), 0.035, BARE)
    b = "body"
    for x, col in ((0.52, "#3a1512"), (0.72, "#151515"), (-0.55, "#1b1a19"), (-0.78, "#2b2a18")):
        car.cbox(b, x, 0.86, end * 8.02, 0.09, 0.12, 0.12, BARE)
        if front_of_train:
            car.cable(b, (x, 0.84, end * 8.5), (x * 0.97, 0.42, end * 8.62), 0.04, 0.03, P.rubber(col), n=3)
            car.cbox(b, x * 0.97, 0.40, end * 8.62, 0.08, 0.1, 0.08, P.brass())
        else:
            car.cable(b, (x, 0.84, end * 8.04), (x * 0.93, 0.66, end * 8.5), 0.17, 0.028, P.rubber(col), n=5)
            car.cbox(b, x * 0.93, 0.66, end * 8.47, 0.08, 0.09, 0.1, P.brass())


def ground_shadow(car):
    """Darkness on the ballast below the carriage, just above it. The sleepers get theirs in the shader; shader packs cast real shadows."""
    def paint(w, h, face, rng):
        yy, xx = np.mgrid[0:h, 0:w]
        x, y = np.abs((xx + 0.5) / w * 2 - 1) * 3.3, np.abs((yy + 0.5) / h * 2 - 1) * 9.0
        a = (1 - P.smooth(x, 1.4, 3.3)) * (1 - P.smooth(y, 7.9, 9.0)) * 0.72
        return P.rgba(np.full((h, w, 3), 0.012), a)
    car.bone("shadow")
    car.box("shadow", -3.3, -0.285, -9.0, 3.3, -0.285, 9.0, paint, faces=("top",), density=0.5)


def underframe(car, kind, seed=0):
    """Sills, tanks and pipes between the bogies, and the shadow on the ballast."""
    b = "body"
    ground_shadow(car)
    beam = P.iron("#33312f", 0.6)
    lim = 2.9 if kind == "loco" else 3.2
    for s in (-1, 1):
        for a, e in split(-7.6, 7.6, 3.1):
            car.box(b, s * 0.55, 0.78, a, s * 0.75, 0.95, e, beam, faces=("left", "right", "bottom", "front", "back"))
        car.box(b, s * 1.95, 0.80, -7.6, s * 2.05, 0.95, 7.6, beam, faces=("left", "right", "bottom", "front", "back"))
    for z in np.arange(-6.9, 7.0, 1.38):
        if abs(abs(z) - 5) > 0.5:
            car.box(b, -2.3, 0.84, z - 0.05, 2.3, 0.95, z + 0.05, beam, faces=("bottom", "front", "back", "left", "right"))
    for z in (-7.55, 7.55):
        car.box(b, -2.4, 0.62, z - 0.08, 2.4, 0.95, z + 0.08, beam)
    if kind == "loco":
        tank = P.iron("#39332c", 0.7)
        car.box(b, -1.85, 0.26, -2.7, 1.85, 0.86, 2.7, tank)
        car.box(b, -1.55, 0.14, -2.6, 1.55, 0.26, 2.6, tank)
        for z in (-1.8, 0, 1.8):
            car.box(b, -1.9, 0.2, z - 0.05, 1.9, 0.92, z + 0.05, RUSTY, faces=but("top"))
        for s in (-1, 1):
            nm = "left" if s > 0 else "right"
            car.box(b, s * 1.86, 0.45, 0.35, s * 1.90, 0.75, 1.45, P.label("DIESEL|7500 L", bg="#5b2a1d", fg="#c9bfa4"), faces=(nm,))
            car.cyl(b, "z", (s * 2.12, 0.62, -0.95), 0.17, 1.6, P.iron("#4a4f4b", 0.5), P.disc(P.iron("#5a5f58", 0.5)), n=10)  # air reservoir
            for z in (-1.5, -0.4):
                car.cbox(b, s * 2.12, 0.62, z, 0.37, 0.37, 0.05, RUSTY)
            car.cyl(b, "x", (s * 1.93, 0.72, 2.2), 0.10, 0.14, P.brass(), P.disc(P.label("+", bg="#8d6b34")), n=8, caps=(s > 0, s < 0))
            car.pipe(b, [(s * 1.98, 0.36, -2.6), (s * 1.98, 0.36, 2.6)], 0.035, P.copper())
        return
    rng = np.random.default_rng(seed)
    if kind == "tank":  # water tanks
        for x in (-0.95, 0.95):
            car.cyl(b, "z", (x, 0.55, 0.3), 0.36, 3.6, P.iron("#4b5254", 0.55), P.disc(P.iron("#5a6365", 0.5)), n=12)
            for z in (-1.2, 0.3, 1.8):
                car.cbox(b, x, 0.55, z, 0.76, 0.76, 0.05, RUSTY)
    elif kind == "power":
        car.box(b, -1.9, 0.3, -1.6, -0.75, 0.9, 1.9, P.iron("#3c4038", 0.55))
        car.box(b, -1.94, 0.38, 0.3, -1.9, 0.82, 1.7, P.grille(open_=False), faces=("right",))
        car.box(b, -1.94, 0.42, -1.3, -1.9, 0.78, -0.1, P.label("DANGER|480 V", bg="#8a6a1c", fg="#17130c"), faces=("right",))
        car.box(b, 0.8, 0.35, -2.2, 1.85, 0.9, 1.4, P.iron("#45403a", 0.6))
        car.box(b, 1.85, 0.42, -1.9, 1.89, 0.84, -0.6, P.grille(open_=False, bars="v"), faces=("left",))
    else:
        car.box(b, -1.9, 0.32, -2.0, -0.8, 0.9, 1.6, P.iron("#373b3f", 0.6))
        for z in (-1.1, 0.7):
            car.box(b, -1.93, 0.42, z - 0.4, -1.9, 0.8, z + 0.4, P.label("AMMO", bg="#40443a"), faces=("right",))
        car.box(b, 0.8, 0.38, -1.4, 1.8, 0.9, 2.2, P.iron("#403a35", 0.65))
    for s in (-1, 1):
        car.cyl(b, "z", (s * 1.72, 0.60, -2.55), 0.16, 0.9, P.iron("#4a4f4b", 0.5), P.disc(P.iron("#5a5f58", 0.5)), n=10)
        car.pipe(b, [(s * 2.0, 0.76, -3.3), (s * 2.0, 0.76, 3.3)], 0.03, P.copper())
        car.strut(b, (s * 1.3, 0.90, -lim), (s * 1.3, 0.34, -1.3), 0.06, RUSTY)  # truss rod
        car.strut(b, (s * 1.3, 0.34, -1.3), (s * 1.3, 0.34, 1.3), 0.06, RUSTY)
        car.strut(b, (s * 1.3, 0.34, 1.3), (s * 1.3, 0.90, lim), 0.06, RUSTY)


# ---------------------------------------------------------------------- lamps and fittings

def lamp_bones(car):
    for g in ("mains", "emergency", "headlights", "instrument", "fire", "beacon"):
        b = car.bone("lamps_" + g)
        car.rig[b] = dict(type="glow", group=g)


def ceiling_lamp(car, x, z, y=4.25):
    """A caged bulkhead lamp."""
    car.cyl("body", "y", (x, y - 0.03, z), 0.2, 0.06, IRON, P.disc(IRON), n=10, caps=(False, True), share="lampbase")
    car.cbox("lamps_mains", x, y - 0.12, z, 0.2, 0.12, 0.2, P.lens("#ffb765", "#fff0cf", 0.45), share="bulb", density=3)
    for d in (-0.13, 0.13):
        car.cbox("body", x + d, y - 0.11, z, 0.02, 0.16, 0.02, IRON, share="cage")
        car.cbox("body", x, y - 0.11, z + d, 0.02, 0.16, 0.02, IRON, share="cage")
    for q in ((0.28, 0.02), (0.02, 0.28)):
        car.cbox("body", x, y - 0.2, z, q[0], 0.02, q[1], IRON, share="cage2")


def beacon_lamp(car, x, y, z, bone="lamps_emergency", color="#ff2a18", side="bottom"):
    car.cbox("body", x, y + 0.09, z, 0.22, 0.05, 0.22, IRON)
    car.cbox(bone, x, y, z, 0.15, 0.14, 0.15, P.lens(color, "#ffb0a0" if color == "#ff2a18" else "#ffe2b0", 0.4), density=3)


def door_lamps(car, z=0.0):
    for s in (-1, 1):
        car.cbox("lamps_mains", s * 2.6, 3.88, z, 0.14, 0.1, 0.26, P.lens("#ffb765", "#fff0cf", 0.45), density=3)


def conduit(car, pts, r=0.022, mat=None, clips=True):
    m = mat or P.iron("#55524c", 0.4)
    car.pipe("body", pts, r, m, joint=IRON)


def cable_tray(car, x, z0, z1, y=4.12, seed=0):
    """Cables slung under the ceiling."""
    rng = np.random.default_rng(seed)
    b = "body"
    cols = ("#151413", "#4a1a12", "#1d2a2c", "#5a4a17")
    for i in range(4):
        px = x + (i - 1.5) * 0.055
        z = z0
        while z < z1 - 0.1:
            n = min(z + rng.uniform(1.0, 1.7), z1)
            car.cable(b, (px, y, z), (px, y, n), rng.uniform(0.015, 0.07), 0.018, P.rubber(cols[i]), n=3)
            z = n
    for z in np.arange(z0, z1, 1.3):
        car.cbox(b, x, y + 0.06, z, 0.3, 0.03, 0.06, IRON, share="tray")


def extinguisher(car, x, y, z, side):
    b = "body"
    car.cyl(b, "y", (x, y, z), 0.09, 0.42, Mat.painted("#7a1a14", wear=0.3), P.disc(IRON), n=8)
    car.cbox(b, x, y + 0.25, z, 0.05, 0.1, 0.12, DARK)
    car.cbox(b, x + side * 0.02, y, z, 0.22, 0.04, 0.2, IRON)


def crate(car, x0, y0, z0, x1, y1, z1, color="#5d4a33", text=None, bone="body"):
    w = Mat.wood(color, planks=6)
    d = 0.04
    m = {f: P.label(text, bg=color, fg="#1c1712", base=w) for f in SIDES} if text else None
    car.box(bone, x0 + d, y0, z0 + d, x1 - d, y1 - d, z1 - d, w, mats=m)
    e = Mat.wood("#4a3a28", planks=20)
    for x in (x0, x1 - d):
        for z in (z0, z1 - d):
            car.box(bone, x, y0, z, x + d, y1, z + d, e)
    for y in (y0 + 0.02, y1 - 0.07):
        for x in (x0, x1 - d):
            car.box(bone, x, y, z0 + d, x + d, y + 0.07, z1 - d, e)
        for z in (z0, z1 - d):
            car.box(bone, x0 + d, y, z, x1 - d, y + 0.07, z + d, e)


def ammo_box(car, x, y, z, w=0.42, h=0.26, d=0.2, bone="body"):
    m = Mat.painted("#434a34", wear=0.4)
    car.cbox(bone, x, y + h / 2, z, w, h, d, m, mats={"front": P.label("7.62", bg="#434a34", fg="#b8a868"), "back": P.label("7.62", bg="#434a34", fg="#b8a868")})
    car.cbox(bone, x, y + h + 0.015, z, w + 0.02, 0.03, d + 0.02, m)
    car.cbox(bone, x, y + h + 0.05, z, w * 0.4, 0.03, 0.03, IRON)


def barrel(car, x, y, z, r=0.3, h=0.85, color="#4d3b2f", bone="body", text=None):
    m = P.iron(color, 0.55)
    car.cyl(bone, "y", (x, y + h / 2, z), r, h, m, P.disc(P.iron(color, 0.6)), n=12, caps=(True, False))
    for k in (0.03, 0.36, 0.68, 0.97):
        car.cyl(bone, "y", (x, y + h * k, z), r + 0.015, 0.035, P.iron(color, 0.7), None, n=12)
    car.cyl(bone, "y", (x + r * 0.5, y + h + 0.01, z), 0.04, 0.03, BARE, P.disc(BARE), n=6, caps=(True, False))


def sandbags(car, x0, y0, z0, x1, y1, z1, seed=0, bone="body"):
    """Rows of filled sacks, offset like bricks."""
    rng = np.random.default_rng(seed)
    rows = max(1, round((y1 - y0) / 0.19))
    h = (y1 - y0) / rows
    for r in range(rows):
        n = max(1, round((z1 - z0) / 0.52))
        w = (z1 - z0) / n
        off = (r % 2) * w / 2
        for i in range(n + r % 2):
            a, e = max(z0, z0 + i * w - off), min(z1, z0 + (i + 1) * w - off)
            if e - a > 0.08:
                j = rng.uniform(0, 0.03)
                col = ("#7d6e50", "#74664a", "#867656", "#6b6048")[int(rng.integers(0, 4))]
                car.box(bone, x0 + j * (x0 > 0), y0 + r * h, a + 0.012, x1 - j * (x0 < 0), y0 + (r + 1) * h - 0.012, e - 0.012, Mat.cloth(col, 0.45))


def scorch(car, k, facing, at, u, y, size, level, strength=0.9):
    """A burnt patch lying just off a wall; shown below a hull level."""
    b = car.bone(f"scorch{k}")
    car.rig[b] = dict(type="hull", below=level)

    def paint(w, h, face, rng):
        from kit.materials import noise
        r, _ = P.polar(w, h)
        d = r + 0.7 * (noise(w, h, 14, rng, 4) - 0.5)
        a = (1 - P.smooth(d, 0.35, 0.95)) * strength
        v = np.broadcast_to(hexc("#0b0908"), (h, w, 3)) * (0.7 + 0.8 * noise(w, h, 5, rng)[..., None])
        return P.rgba(v, a)
    s = 1 if facing in ("left", "front") else -1
    if facing in ("left", "right"):
        car.box(b, at + s * 0.06, y - size / 2, u - size / 2, at + s * 0.06, y + size / 2, u + size / 2, paint, faces=(facing,))
    else:
        car.box(b, u - size / 2, y - size / 2, at + s * 0.06, u + size / 2, y + size / 2, at + s * 0.06, paint, faces=(facing,))


def dent(car, k, side, z, y, w, h, level, style, canvas):
    """A panel beaten loose: buckled plates standing off the hull."""
    b = car.bone(f"dent{k}")
    car.rig[b] = dict(type="hull", below=level)
    x = side * 2.5
    m = P.iron(style.body, 0.75)
    name = "left" if side > 0 else "right"
    car.cbox(b, x + side * 0.035, y + h * 0.22, z, 0.03, h * 0.5, w, m, rot=(0, 0, side * 7))
    car.cbox(b, x + side * 0.045, y - h * 0.24, z + 0.02, 0.03, h * 0.5, w * 0.96, m, rot=(4, 0, -side * 9))
    car.cbox(b, x + side * 0.08, y, z - w * 0.1, 0.03, 0.10, w * 0.8, RUSTY, rot=(-5, 0, 0))


# ---------------------------------------------------------------------- instruments, controls, small props

TURN = dict(back=("z", 1), right=("x", 1), left=("x", -1), front=("z", -1))


def dial(car, name, x, y, z, r, facing, face, key, parent="body", scale=1.0, preview=0.6):
    """A gauge with a moving needle. facing: back (towards the rear), right, left or front."""
    ax, sg = TURN[facing]
    d = 0.02
    off = dict(back=(0, 0, -d), front=(0, 0, d), right=(-d, 0, 0), left=(d, 0, 0))[facing]
    size = (2 * r, 2 * r, 0) if ax == "z" else (0, 2 * r, 2 * r)
    car.cbox(parent, x + off[0], y + off[1], z + off[2], *size, face, faces=(facing,), density=9 if r < 0.15 else 7)
    n = car.bone("needle_" + name, pivot=(x, y, z), parent=parent if parent != "body" else None)
    car.rig[n] = dict(type="dial", key=key, axis=ax, scale=scale, preview=preview, **{"from": -135 * sg, "to": 135 * sg})
    q = [x + off[0] * 1.5, y + r * 0.3, z + off[2] * 1.5]
    size = (0.022, r * 0.95, 0.008) if ax == "z" else (0.008, r * 0.95, 0.022)
    red = P.lit(Mat.flat("#ff5a2c", 0.02, edges=False), "#ff5a2c", 0.7)
    car.cbox(n, *q, *size, red, density=6)
    car.cbox(n, q[0], y, q[2], *(0.04 if s > 0.01 else 0.012 for s in size), P.rubber("#2a2826"))
    return n


def lever(car, name, key, x, y, z, length, a0, a1, knob, preview=0.3, axis="x", thick=0.035, plate=True):
    """A lever that stands on a panel and swings between two angles."""
    b = car.bone("lever_" + name, pivot=(x, y, z))
    car.rig[b] = {"type": "dial", "key": key, "axis": axis, "from": a0, "to": a1, "preview": preview}
    steel = P.bare("#a19c90", 0.12)
    car.cbox(b, x, y + length / 2, z, thick, length, thick, steel, density=4)
    car.cyl(b, "x", (x, y + length, z), 0.06, 0.16, P.rubber(knob), P.disc(P.rubber(knob)), n=8, density=4)
    if plate:
        car.cbox("body", x, y - 0.005, z, 0.15, 0.05, 0.42, P.iron("#2b2a28", 0.3), density=4)
        car.cbox("body", x, y + 0.025, z, 0.05, 0.012, 0.36, P.rubber("#0c0b0b"), density=4)


def lamp(car, name, group, x, y, z, r, facing, color, parent=None, core="#ffffff"):
    """A small indicator lamp with its own switch in the rig."""
    b = car.bone("lamp_" + name, parent=parent)
    car.rig[b] = dict(type="glow", group=group)
    size = {"back": (2 * r, 2 * r, 0.04), "front": (2 * r, 2 * r, 0.04), "right": (0.04, 2 * r, 2 * r), "left": (0.04, 2 * r, 2 * r), "top": (2 * r, 0.04, 2 * r)}[facing]
    car.cbox(b, x, y, z, *size, P.lens(color, core, 0.3), density=6)
    return b


def jerrycan(car, x, y, z, color="#5d2a1c", turn=0, bone="body"):
    m = P.iron(color, 0.45)
    w, d = (0.36, 0.18) if not turn else (0.18, 0.36)
    car.cbox(bone, x, y + 0.22, z, w, 0.44, d, m)
    car.cbox(bone, x, y + 0.47, z, w * 0.6, 0.05, d * 0.35, IRON)
    car.cbox(bone, x + (0.1 if not turn else 0), y + 0.47, z + (0.1 if turn else 0), 0.07, 0.07, 0.07, P.brass())


def toolbox(car, x, y, z, w=0.55, color="#7a2a1c", bone="body", along="z"):
    a, b = (0.24, w) if along == "z" else (w, 0.24)
    m = P.iron(color, 0.4)
    car.cbox(bone, x, y + 0.1, z, a, 0.2, b, m)
    car.cbox(bone, x, y + 0.22, z, a * 0.9, 0.05, b * 0.98, m)
    car.cbox(bone, x, y + 0.29, z, *((0.03, 0.03, b * 0.5) if along == "z" else (a * 0.5, 0.03, 0.03)), BARE)


def wrench(car, bone, x, y, z, l, facing="right", color="#8d8a83"):
    """A spanner hanging on a wall that faces left or right."""
    m = P.bare(color, 0.2)
    car.cbox(bone, x, y, z, 0.03, l, 0.05, m)
    car.cbox(bone, x, y + l / 2 + 0.03, z, 0.035, 0.05, 0.13, m)
    for s in (-1, 1):
        car.cbox(bone, x, y + l / 2 + 0.08, z + s * 0.045, 0.035, 0.06, 0.035, m)


def hammer(car, bone, x, y, z, l=0.45):
    car.cbox(bone, x, y, z, 0.035, l, 0.045, Mat.wood("#6b4b2d"))
    car.cbox(bone, x, y + l / 2, z, 0.08, 0.09, 0.2, P.iron("#4a4a48", 0.3))


def pegboard(car, side, z0, y0, z1, y1, tools=True, seed=0):
    x = side * 2.2
    s = -side
    car.box("body", x, y0, z0, x + s * 0.03, y1, z1, Mat.grate("#5c5a4e", 4), faces=("right" if side > 0 else "left", "top", "bottom", "front", "back"))
    if not tools:
        return
    rng = np.random.default_rng(seed)
    z = z0 + 0.14
    i = 0
    while z < z1 - 0.1:
        l = rng.uniform(0.28, min(0.55, (y1 - y0) * 0.65))
        px, py = x + s * 0.055, y1 - 0.12 - l / 2
        if i % 4 == 3:
            hammer(car, "body", px + s * 0.02, py, z, l)
        elif i % 4 == 2:
            car.cbox("body", px, y1 - 0.25, z, 0.03, 0.2, 0.12, P.iron("#93401f", 0.2))
            car.cbox("body", px, y1 - 0.45, z, 0.02, 0.24, 0.09, P.bare("#9a978f", 0.15))
        else:
            wrench(car, "body", px, py, z, l)
        z += rng.uniform(0.17, 0.24)
        i += 1


def shelf(car, side, z0, z1, y, d=0.32, items=0, seed=0, color="#4a4238"):
    """A wall shelf with odds and ends on it."""
    x = side * 2.2
    s = -side
    car.box("body", x, y, z0, x + s * d, y + 0.04, z1, Mat.wood(color))
    for z in (z0 + 0.1, z1 - 0.1):
        car.box("body", x, y - 0.14, z - 0.02, x + s * d * 0.8, y, z + 0.02, IRON)
    rng = np.random.default_rng(seed)
    z = z0 + 0.1
    kinds = ("#7a3a22", "#54634c", "#6d6a5a", "#8a7440", "#3d4c57")
    for i in range(items):
        w = rng.uniform(0.09, 0.2)
        if z + w > z1 - 0.05:
            break
        h = rng.uniform(0.1, 0.26)
        c = kinds[int(rng.integers(0, 5))]
        px = x + s * (d * 0.5 + rng.uniform(-0.03, 0.05))
        if rng.random() < 0.55:
            car.cyl("body", "y", (px, y + 0.04 + h / 2, z + w / 2), w / 2, h, P.iron(c, 0.3), P.disc(P.bare("#8f8b80", 0.2)), n=8, caps=(True, False))
        else:
            car.cbox("body", px, y + 0.04 + h / 2, z + w / 2, d * 0.6, h, w * 0.9, Mat.flat(c, 0.08))
        z += w + rng.uniform(0.02, 0.09)


def sign(car, facing, at, u, y, w, text, bg="#2a2926", fg="#d8d2c0", h=None, bone="body", tilt=0.0, base=None):
    """A thin lettered plate on a wall; it is exactly as fine as its text needs."""
    m = P.label(text, fg, bg, base=base)
    h = h or w * m.px[1] / m.px[0]
    s = 1 if facing in ("left", "front") else -1
    rot = None if not tilt else (tilt, 0, 0) if facing in ("left", "right") else (0, 0, tilt)
    if facing in ("left", "right"):
        car.cbox(bone, at + s * 0.008, y, u, 0.012, h, w, IRON, mats={facing: m}, faces=but("right" if s > 0 else "left"), rot=rot)
    else:
        car.cbox(bone, u, y, at + s * 0.008, w, h, 0.012, IRON, mats={facing: m}, faces=but("back" if s > 0 else "front"), rot=rot)


def poster(car, facing, at, u, y, w, h, paint, bone="body", tilt=0.0):
    """Paper on a wall, a hair in front of it."""
    s = 1 if facing in ("left", "front") else -1
    if facing in ("left", "right"):
        car.cbox(bone, at + s * 0.012, y, u, 0.0, h, w, paint, faces=(facing,), rot=(tilt, 0, 0) if tilt else None, density=4)
    else:
        car.cbox(bone, u, y, at + s * 0.012, w, h, 0.0, paint, faces=(facing,), rot=(0, 0, tilt) if tilt else None, density=4)


def paper(lines=8, color="#b7a987", title=None, marks=False, seed=0):
    def paint(w, h, face, rng):
        from kit.materials import noise
        v = np.broadcast_to(hexc(color), (h, w, 3)) * (0.75 + 0.4 * noise(w, h, 9, rng, 4)[..., None])
        y = 3
        if title:
            t = P.glyphs(title)[:, :w - 4]
            v[y:y + 7, 2:2 + t.shape[1]][t > 0] = hexc("#5b1a12")
            y += 10
        for _ in range(lines):
            if y >= h - 2:
                break
            v[y, 2:int(w * rng.uniform(0.5, 0.92))] *= 0.45
            y += 3
        if marks:  # tallied days
            for i in range(24):
                x, yy = 3 + (i % 8) * 4, h // 2 + (i // 8) * 7
                if yy + 5 < h and x < w - 2:
                    v[yy:yy + 5, x] = hexc("#2a1512")
        return P.rgba(v)
    return paint


def route_map():
    def paint(w, h, face, rng):
        from kit.materials import noise
        n = noise(w, h, 18, rng, 4)
        v = np.broadcast_to(hexc("#a89a74"), (h, w, 3)) * (0.75 + 0.45 * n[..., None])
        v[n > 0.62] = hexc("#6f7c5c") * 0.9
        x, y = 3.0, h * 0.8
        a = -0.4
        for i in range(w * 3):
            if 0 <= int(y) < h and 0 <= int(x) < w:
                v[int(y), int(x)] = hexc("#7a1d14")
            a += rng.normal(0, 0.12) - a * 0.02
            x, y = x + np.cos(a) * 0.5, y + np.sin(a) * 0.35
        for i in range(5):
            cx, cy = int(rng.uniform(0.1, 0.9) * w), int(rng.uniform(0.2, 0.8) * h)
            v[max(0, cy - 1):cy + 2, max(0, cx - 1):cx + 2] = hexc("#1d1a16")
        v[[0, -1]] *= 0.6
        v[:, [0, -1]] *= 0.6
        return P.rgba(v)
    return paint


def photo(seed):
    def paint(w, h, face, rng):
        r = np.random.default_rng(seed)
        v = np.broadcast_to(hexc("#c9bfa6"), (h, w, 3)).copy()
        v[2:-3, 2:-2] = hexc("#5a6468")
        v[int(h * 0.6):-3, 2:-2] = hexc("#5c5640")
        for i in range(int(r.integers(2, 5))):
            x = int(r.uniform(0.2, 0.75) * w)
            v[int(h * 0.38):-3, x:x + 2] = hexc(("#7a3324", "#28323d", "#8a7a52", "#3c4a36")[int(r.integers(0, 4))])
            v[int(h * 0.30):int(h * 0.38), x:x + 2] = hexc("#c29a7c")
        return P.rgba(v)
    return paint


def fan(car, name, axis, c, r, key="power", rate=900, blades=6, faces=None, cage=True, parent=None):
    """A spinning fan behind a wire guard."""
    b = car.bone(name, pivot=c, parent=parent)
    car.rig[b] = dict(type="spin", key=key, axis=axis, rate=rate)
    f = faces or dict(x=("left", "right"), y=("top", "bottom"), z=("front", "back"))[axis]
    size = dict(x=(0, 2 * r, 2 * r), y=(2 * r, 0, 2 * r), z=(2 * r, 2 * r, 0))[axis]
    car.cbox(b, *c, *size, P.fan_blades(blades=blades), faces=f, density=3)
    return b


def wear_and_tear(car, style, scorches=(), dents=()):
    """Damage that shows as the hull weakens. scorches: (facing, at, u, y, size, level); dents: (side, z, y, w, h, level)."""
    for i, q in enumerate(scorches):
        scorch(car, i, *q)
    for i, q in enumerate(dents):
        dent(car, i, *q, style, None)
