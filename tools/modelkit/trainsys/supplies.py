"""Models of everything the train crew carries: canisters, battery, fuse, repair kit and the eleven upgrade crates.

    python tools/modelkit/trainsys/supplies.py [name ...]        writes geometry and textures into the trainsys pack

All stand on y = 0, centred on x = z = 0, with their label facing north. A crate is 14 units wide, which is what two arms can hold.
"""
import os
import sys

import numpy as np

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..")))
from kit import Animations, Mat, Model  # noqa: E402
from kit.materials import hexc, rgba, shade_edges, noise  # noqa: E402

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", ".."))
OUT = f"{ROOT}/src/main/resources/assets/lasttrain/trainsys/pack/assets/lasttrain"
D = 2  # texture pixels per unit: 32 to a block

# ---------------------------------------------------------------- painting

FONT = {  # N, M and W are wider than the rest: three pixels cannot tell them from A and H
    "A": ("111", "101", "111", "101", "101"), "B": ("110", "101", "110", "101", "110"), "C": ("111", "100", "100", "100", "111"),
    "E": ("111", "100", "110", "100", "111"), "F": ("111", "100", "110", "100", "100"), "G": ("111", "100", "101", "101", "111"),
    "H": ("101", "101", "111", "101", "101"), "I": ("1", "1", "1", "1", "1"), "K": ("101", "101", "110", "101", "101"),
    "L": ("100", "100", "100", "100", "111"), "M": ("10001", "11011", "10101", "10001", "10001"), "N": ("1001", "1101", "1011", "1001", "1001"),
    "O": ("111", "101", "101", "101", "111"), "P": ("111", "101", "111", "100", "100"), "R": ("111", "101", "110", "101", "101"),
    "S": ("111", "100", "111", "001", "111"), "T": ("111", "010", "010", "010", "010"), "U": ("101", "101", "101", "101", "111"),
    "V": ("101", "101", "101", "101", "010"), "W": ("10001", "10001", "10101", "11011", "10001"),
    "2": ("111", "001", "111", "100", "111"), "4": ("101", "101", "111", "001", "001"),
}
ICONS = {
    "drop": ("00100", "00100", "01110", "11111", "11111", "11111", "01110"),
    "flame": ("0001000", "0011000", "0011010", "0111110", "1111111", "1110111", "1100011", "0111110"),
    "snow": ("10101", "01110", "11111", "01110", "10101"),
    "wrench": ("110000000011", "111000000111", "011111111110", "111000000111", "110000000011"),
    "up": ("0001000", "0011100", "0111110", "1111111", "0011100", "0011100"),
}


def bitmap(text):
    return np.array([[int(c) for c in "0".join(FONT[ch][r] for ch in text)] for r in range(5)])


def put(x, y, what, color, wear=0.18, shadow=False):
    """Stencils an icon name or a word. x and y are the centre as shares of the face."""
    bits = np.array([[int(c) for c in row] for row in ICONS[what]]) if what in ICONS else bitmap(what)
    col = hexc(color)

    def op(p, w, h, rng):
        bh, bw = bits.shape
        x0, y0 = round(x * w - bw / 2), round(y * h - bh / 2)
        for j in range(bh):
            for i in range(bw):
                a, b = y0 + j, x0 + i
                if bits[j, i] and 0 <= a < h and 0 <= b < w:
                    if shadow and a + 1 < h and not (j + 1 < bh and bits[j + 1, i]):
                        p[a + 1, b, :3] *= 0.7
                    k = 0.7 if rng.random() < wear else 0.96
                    p[a, b, :3] = p[a, b, :3] * (1 - k) + col * k
    return op


def box(x0, y0, x1, y1, color, line=None, strength=0.92):
    """A painted panel, in shares of the face, with an optional border."""
    def op(p, w, h, rng):
        a, b, c, d = round(y0 * h), round(y1 * h), round(x0 * w), round(x1 * w)
        n = 0.9 + 0.2 * noise(d - c, b - a, 5, rng)[..., None]
        p[a:b, c:d, :3] = p[a:b, c:d, :3] * (1 - strength) + hexc(color) * n * strength
        if line:
            for s in (np.s_[a, c:d], np.s_[b - 1, c:d], np.s_[a:b, c], np.s_[a:b, d - 1]):
                p[s][..., :3] = hexc(line)
    return op


def bars(y0, y1, color, step=4, slant=True):
    """Warning chevrons across a band."""
    def op(p, w, h, rng):
        a, b = round(y0 * h), max(round(y1 * h), round(y0 * h) + 1)
        yy, xx = np.mgrid[a:b, 0:w]
        m = ((xx + (yy if slant else 0)) // step) % 2 == 0
        p[a:b][m, :3] = p[a:b][m, :3] * 0.15 + hexc(color) * 0.85
        p[a:b][~m, :3] *= 0.35
    return op


def on(base, *ops):
    """A material with decals."""
    def paint(w, h, face, rng):
        out = base(w, h, face, rng)
        p, g = out if isinstance(out, tuple) else (out, None)
        for op in ops:
            op(p, w, h, rng)
        p = np.clip(p, 0, 1)
        return (p, g) if g is not None else p
    return paint


def ribbed(color, step=3, wear=0.1, across=True):
    """Moulded plastic or cast metal with ribs."""
    base = Mat.painted(color, wear=wear, under="#3a3632")

    def paint(w, h, face, rng):
        p = base(w, h, face, rng)
        yy, xx = np.mgrid[0:h, 0:w]
        k = (xx if across else yy) % step
        p[k == 0, :3] *= 0.62
        p[k == 1, :3] = np.clip(p[k == 1, :3] * 1.18, 0, 1)
        return p
    return paint


def plastic(color, amount=0.03):
    c = hexc(color)

    def paint(w, h, face, rng):
        v = c * (0.92 + 0.16 * noise(w, h, 9, rng)[..., None])
        for _ in range(int(w * h / 90)):  # scuffs
            x, y, n = rng.integers(0, w), rng.integers(0, h), rng.integers(1, 4)
            v[y, x:x + n] = np.clip(v[y, x:x + n] * 1.25 + 0.03, 0, 1)
        v = v + (rng.random((h, w, 1)) - 0.5) * amount
        return rgba(shade_edges(np.clip(v, 0, 1), 0.10, 0.14, face))
    return paint


def foam(color="#26272a"):
    c = hexc(color)

    def paint(w, h, face, rng):
        yy, xx = np.mgrid[0:h, 0:w]
        v = np.broadcast_to(c, (h, w, 3)) * (0.75 + 0.5 * rng.random((h, w, 1)))
        v = v * np.where(((xx // 2 + yy // 2) % 2 == 0)[..., None], 1.15, 0.85)
        return rgba(v)
    return paint


STEEL = Mat.painted("#666c73", wear=0.28, under="#5c3a25")
DARK = Mat.painted("#34373b", wear=0.25, under="#5b5f64")
WORN = Mat.painted("#8b9096", wear=0.22, under="#4a4d50")
BRASS = Mat.painted("#b08a3e", wear=0.25, under="#5f4a22")
COPPER = Mat.painted("#a7623a", wear=0.25, under="#4f7a68")
RUBBER = plastic("#1d1e20")
RED = Mat.painted("#9c2f24", wear=0.34, under="#5a3626")
YELLOW = Mat.painted("#c8982a", wear=0.3, under="#5a4020")
OLIVE = Mat.painted("#565d3b", wear=0.30, under="#6e4a2c")
OLIVE_DARK = Mat.painted("#3f452c", wear=0.30, under="#6b6f70")


# ---------------------------------------------------------------- shapes

def cyl(bone, centre, axis, r, length, mat, ends=None):
    """An octagonal bar: four boxes turned by 45 degrees, each a hair shorter than the last so that their ends never flicker."""
    k = 0.4142
    x, y, z = centre
    caps = {"x": ("east", "west"), "y": ("up", "down"), "z": ("north", "south")}[axis]
    for i, (a, b) in enumerate(((1, k), (k, 1), (1, k), (k, 1))):
        n = length - i * 0.04
        u, v = 2 * r * a, 2 * r * b
        size = {"x": (n, u, v), "y": (u, n, v), "z": (u, v, n)}[axis]
        rot = None if i < 2 else {"x": (45, 0, 0), "y": (0, 45, 0), "z": (0, 0, 45)}[axis]
        bone.cube((x - size[0] / 2, y - size[1] / 2, z - size[2] / 2), size, mat, rot=rot, pivot=(x, y, z), mats={c: ends or mat for c in caps})


def mid(bone, centre, size, mat, **kw):
    bone.cube(tuple(c - s / 2 for c, s in zip(centre, size)), size, mat, **kw)


def grip(bone, x, y, z, side, mat=DARK):
    """A carrying handle on the side of a box, standing off by one unit."""
    bone.cube((x if side > 0 else x - 1.0, y - 0.4, z - 2.2), (1.0, 0.8, 0.8), mat)
    bone.cube((x if side > 0 else x - 1.0, y - 0.4, z + 1.4), (1.0, 0.8, 0.8), mat)
    bone.cube((x + (0.8 if side > 0 else -1.6), y - 0.5, z - 2.2), (0.8, 1.0, 4.4), RUBBER)


# ---------------------------------------------------------------- supplies

def fuel_canister(m):
    b = m.bone("root")
    front = on(RED, box(0.06, 0.52, 0.94, 0.88, "#c8982a", "#2a1c12"), put(0.5, 0.70, "FUEL", "#241710"))
    b.cube((-5.25, 0.6, -2.75), (10.5, 12.0, 5.5), RED, mats={"north": front, "south": front})
    b.cube((-5.6, 0.2, -0.4), (11.2, 12.8, 0.8), Mat.painted("#7f261d", wear=0.5, under="#5a3626"))  # the welded seam
    b.cube((-4.6, 0, -2.3), (9.2, 0.6, 4.6), DARK)
    for z in (-3.05, 2.45):  # pressed cross, on both sides
        for a in (28, -28):
            b.cube((-4.4, 9.2, z), (8.8, 1.0, 0.6), RED, rot=(0, 0, a), pivot=(0, 9.7, z), density=D)
    b.cube((-4.4, 12.6, -2.1), (8.8, 0.7, 4.2), RED)
    for z in (-1.75, 0, 1.75):  # three bars, so that one or two people can carry it
        b.cube((-0.6, 14.6, z - 0.4), (5.0, 0.8, 0.8), DARK)
        b.cube((-1.2, 13.2, z - 0.4), (0.8, 2.0, 0.8), DARK, rot=(0, 0, 14), pivot=(-0.8, 13.2, z))
        b.cube((3.9, 13.2, z - 0.4), (0.8, 2.0, 0.8), DARK, rot=(0, 0, -14), pivot=(4.3, 13.2, z))
    spout = m.bone("cap", "root", pivot=(-3.4, 13.0, 0))
    cyl(spout, (-3.4, 13.8, 0), "y", 1.25, 1.4, DARK)
    cyl(spout, (-3.4, 14.8, 0), "y", 1.55, 0.9, BRASS)
    spout.cube((-5.3, 14.5, -0.35), (1.2, 0.5, 0.7), WORN)
    spout.locator("pour", (-3.4, 15.4, 0))


def coolant_canister(m):
    b = m.bone("root")
    blue = plastic("#2a5fa0")
    label = on(blue, box(0.04, 0.10, 0.96, 0.845, "#d8dcd6", "#17375f"), put(0.5, 0.33, "snow", "#2a6cb8", wear=0), put(0.5, 0.66, "COOL", "#17375f", wear=0))
    b.cube((-5, 0, -3), (10, 9.4, 6), blue, mats={"north": label, "south": label})
    b.cube((-5.25, 0.8, -3.25), (10.5, 0.7, 6.5), blue)
    b.cube((-5.25, 8.2, -3.25), (10.5, 0.7, 6.5), blue)
    b.cube((-4.4, 9.4, -2.5), (8.8, 1.3, 5), blue)
    b.cube((-3.7, 10.7, -1.9), (3.6, 1.0, 3.8), blue)
    # the moulded grip at the back of the neck
    b.cube((0.9, 10.7, -0.8), (1.2, 2.6, 1.6), blue)
    b.cube((3.2, 10.7, -0.8), (1.1, 2.6, 1.6), blue)
    b.cube((0.9, 13.0, -0.8), (3.4, 1.0, 1.6), blue)
    # what is left inside shows through a clear strip
    b.cube((4.7, 1.8, -0.6), (0.45, 6.0, 1.2), Mat.glow("#5fd0ff", "#a8ecff", 0.35, border=None), faces=("east", "north", "south", "up", "down"))
    cap = m.bone("cap", "root", pivot=(-1.9, 11.7, 0))
    cyl(cap, (-1.9, 12.1, 0), "y", 1.15, 1.0, plastic("#cfd4d6"))
    cyl(cap, (-1.9, 13.1, 0), "y", 1.5, 1.2, plastic("#d3d9dc"), plastic("#e2e6e8"))
    cap.locator("pour", (-1.9, 14, 0))


def heavy_battery(m):
    b = m.bone("root")
    case = ribbed("#25272b", 4, 0.12)
    label = on(plastic("#222428"), box(0.04, 0.10, 0.96, 0.90, "#c8982a", "#141414"), put(0.5, 0.5, "24V", "#1a1714", wear=0))
    b.cube((-6.5, 0, -4), (13, 8.2, 8), case)
    b.cube((-5, 1.4, -4.3), (10, 5.2, 0.4), label)
    b.cube((-5, 1.4, 3.9), (10, 5.2, 0.4), label)
    b.cube((-6.8, 8.2, -4.3), (13.6, 1.5, 8.6), plastic("#3a3d42"))
    b.cube((-6.8, 0, -4.3), (13.6, 0.9, 8.6), plastic("#1a1b1e"))
    for x in (-3.9, -1.3, 1.3, 3.9):  # filler caps
        cyl(b, (x, 9.85, 1.9), "y", 0.85, 0.5, plastic("#a8852c"))
    for x, col in ((-4.5, "#a22a1f"), (4.5, "#17181a")):  # terminals
        b.cube((x - 1.4, 9.7, -3.2), (2.8, 0.5, 2.8), plastic(col))
        cyl(b, (x, 10.9, -1.8), "y", 0.75, 1.6, WORN)
        b.cube((x - 1.1, 10.4, -2.9), (2.2, 0.6, 2.2), BRASS)
    b.cube((-1.3, 9.7, -2.5), (2.6, 0.45, 1.3), Mat.glow("#46e06a", "#c4ffd0", 0.9))
    for s in (1, -1):
        grip(b, 6.5 * s, 5.2, 0.4, s)
    strap = m.bone("strap", "root", pivot=(0, 9.7, 3.4))
    strap.cube((-6.4, 9.7, 3.0), (0.6, 1.5, 1.1), Mat.cloth("#5b5748"))
    strap.cube((5.8, 9.7, 3.0), (0.6, 1.5, 1.1), Mat.cloth("#5b5748"))
    strap.cube((-6.4, 11.0, 3.0), (12.8, 0.45, 1.1), Mat.cloth("#5b5748"))


def repair_kit(m):
    b = m.bone("root")
    side = on(RED, put(0.5, 0.58, "wrench", "#d9d4c6", wear=0.08, shadow=True))
    b.cube((-6, 0.4, -3), (12, 4.8, 6), RED, mats={"north": side})
    b.cube((-6.2, 0, -3.2), (12.4, 0.7, 6.4), DARK)
    b.cube((-6.2, 4.7, -3.2), (12.4, 0.6, 6.4), WORN)
    lid = m.bone("lid", "root", pivot=(0, 5.3, 3))
    dark = Mat.painted("#86281e", wear=0.4, under="#5a3626")
    lid.cube((-6, 5.3, -3), (12, 0.9, 6), dark)
    lid.cube((-6, 6.2, -2.3), (12, 0.9, 4.6), dark)
    lid.cube((-6, 7.1, -1.4), (12, 0.6, 2.8), dark)
    for x in (-3.4, 2.6):
        lid.cube((x, 7.7, -0.4), (0.8, 1.5, 0.8), WORN)
    lid.cube((-3.7, 9.0, -0.55), (7.4, 1.1, 1.1), RUBBER)
    for x in (-4.6, 3.2):
        b.cube((x, 3.6, -3.5), (1.4, 2.2, 0.5), WORN)
        b.cube((x + 0.35, 4.0, -3.75), (0.7, 1.0, 0.3), BRASS)
    # a wrench in clips along the back, and a roll of tape at the end
    b.cube((-3.6, 2.2, 3.0), (6.6, 0.8, 0.6), WORN)
    b.cube((2.6, 1.5, 3.0), (1.8, 2.2, 0.6), WORN)
    b.cube((3.3, 2.1, 2.95), (1.3, 1.0, 0.75), DARK)
    b.cube((-4.8, 1.7, 3.0), (1.6, 1.8, 0.6), WORN)
    for x in (-2.4, 1.0):
        b.cube((x, 1.8, 3.0), (0.7, 1.6, 0.9), DARK)
    cyl(b, (6.55, 2.8, 0), "x", 1.7, 1.0, plastic("#a9adb0"), on(plastic("#a9adb0"), box(0.3, 0.2, 0.7, 0.8, "#2a2a2a")))


def spare_fuse(m):
    b = m.bone("root")
    ceramic = plastic("#ded8c8", 0.02)
    mark = on(ceramic, box(0.0, 0.40, 1.0, 0.60, "#a22a1f"))
    cyl(b, (0, 5, 0), "y", 1.8, 4.6, mark)
    for y in (2.1, 7.9):
        cyl(b, (0, y, 0), "y", 2.05, 1.4, BRASS)
    for y in (1.35, 8.65):
        cyl(b, (0, y, 0), "y", 1.5, 0.5, COPPER)
    b.cube((-1.1, 0, -0.35), (2.2, 1.2, 0.7), COPPER)
    b.cube((-1.1, 8.8, -0.35), (2.2, 1.2, 0.7), COPPER)
    b.cube((-0.6, 3.7, -2.0), (1.2, 2.6, 0.4), Mat.glow("#ff9a3c", "#ffe0a0", 0.55, border=None))


# ---------------------------------------------------------------- upgrade crates

def crate(m, word, olive):
    """An open transport crate with a labelled front. What is inside starts at y = 5.8."""
    b = m.bone("root")
    skin, trim, ink, plate = (OLIVE, OLIVE_DARK, "#e4dfcf", "#31361f") if olive else (STEEL, DARK, "#1b1a18", "#c8982a")
    label = on(Mat.painted(plate, wear=0.16, under="#3a3632"), put(0.5, 0.52, word, ink, wear=0.06))
    # walls
    b.cube((-6.8, 0.9, -4.8), (13.6, 6.0, 0.8), skin, faces=("north", "south", "up"))
    b.cube((-6.8, 0.9, 4.0), (13.6, 6.0, 0.8), on(skin, put(0.5, 0.45, "up", ink, wear=0.3)), faces=("north", "south", "up"))
    b.cube((-6.8, 0.9, -4.0), (0.8, 6.0, 8.0), skin, faces=("east", "west", "up"))
    b.cube((6.0, 0.9, -4.0), (0.8, 6.0, 8.0), skin, faces=("east", "west", "up"))
    b.cube((-6.8, 0.5, -4.8), (13.6, 0.5, 9.6), trim)
    b.cube((-6.0, 1.0, -4.0), (12.0, 4.8, 8.0), foam("#2b2c30" if not olive else "#5a4a2e"), faces=("up",))
    # frame
    for x in (-7.05, 5.75):
        for z in (-5.05, 3.75):
            b.cube((x, 0.3, z), (1.3, 7.0, 1.3), trim)
    for z in (-5.1, 4.3):
        b.cube((-5.75, 6.5, z), (11.5, 0.8, 0.8), trim)
    for x in (-7.1, 6.3):
        b.cube((x, 6.5, -3.75), (0.8, 0.8, 7.5), trim)
    for z in (-3.4, 1.8):
        b.cube((-6.6, 0, z), (13.2, 0.6, 1.6), Mat.wood("#5d4630", 3))
    b.cube((-6.5, 2.0, -5.15), (13.0, 4.0, 0.4), label)
    for x in (-5.0, 3.8):
        b.cube((x, 5.6, -5.35), (1.2, 1.7, 0.4), WORN)
    if olive:  # the laboratory's mark
        b.cube((-5.5, 1.0, -5.1), (11.0, 0.7, 0.3), on(OLIVE_DARK, bars(0, 1, "#d0621f", 3, slant=False)))
    for s in (1, -1):
        grip(b, 6.8 * s, 4.6, 0.4, s)
    return m.bone("part", "root", pivot=(0, 5.8, 0))


def plow(p):
    blade = Mat.hazard(width=3, wear=0.45)
    for s in (1, -1):
        p.cube((0 if s > 0 else -6.2, 5.4, -2.6), (6.2, 6.4, 0.9), blade, rot=(0, -s * 32, 0), pivot=(0, 5.4, -2.2))
        p.cube((0.3 if s > 0 else -6.0, 11.6, -2.9), (5.7, 0.8, 1.4), WORN, rot=(0, -s * 32, 0), pivot=(0, 5.4, -2.2))
        p.cube((s * 2.6 - 0.5, 6.4, -0.8), (1.0, 1.0, 4.4), DARK)
        p.cube((s * 2.6 - 0.5, 9.2, -0.8), (1.0, 1.0, 4.4), DARK)
    p.cube((-0.7, 5.4, -3.3), (1.4, 7.4, 1.4), WORN, rot=(0, 45, 0), pivot=(0, 5.4, -2.6))
    p.cube((-4.2, 5.8, 2.4), (8.4, 4.8, 1.0), DARK)


def engine(p):
    block = Mat.painted("#6f7478", wear=0.3, under="#3c2f26")
    p.cube((-4.6, 5.4, -2.6), (9.2, 3.2, 5.2), block)
    for s in (1, -1):  # two banks of cylinders in a V
        p.cube((-4.3, 8.0, -1.2 + s * 1.5), (8.6, 2.8, 2.4), ribbed("#7d8287", 3, 0.2), rot=(s * 24, 0, 0), pivot=(0, 8.0, s * 1.5))
        p.cube((-4.0, 10.6, -0.8 + s * 1.5), (8.0, 1.0, 1.7), RED, rot=(s * 24, 0, 0), pivot=(0, 8.0, s * 1.5))
        for x in (-3.2, -1.1, 1.1, 3.2):
            p.cube((x - 0.45, 7.4, s * 3.1 - 0.45), (0.9, 1.9, 0.9), COPPER, rot=(-s * 26, 0, 0))
    cyl(p, (0, 11.3, 0), "x", 0.75, 7.4, WORN)
    cyl(p, (5.1, 8.0, 0), "x", 1.9, 0.9, DARK, on(DARK, box(0.35, 0.3, 0.65, 0.7, "#9aa0a5")))
    cyl(p, (-5.0, 8.4, 0.9), "x", 1.0, 0.8, BRASS)


def turret(p):
    for s in (1, -1):
        cyl(p, (s * 1.35, 9.5, -2.2), "z", 0.62, 6.0, DARK, foam("#0c0c0d"))
        cyl(p, (s * 1.35, 9.5, -5.0), "z", 0.95, 1.2, WORN, foam("#0c0c0d"))
        for z in (-3.4, -2.2, -1.0):
            cyl(p, (s * 1.35, 9.5, z), "z", 0.85, 0.35, DARK)
    p.cube((-2.6, 8.0, 0.4), (5.2, 3.2, 3.8), Mat.painted("#4c5257", wear=0.3, rivets=4))
    p.cube((-1.0, 11.2, 0.9), (2.0, 0.9, 2.6), DARK)
    p.cube((-0.25, 11.8, -0.1), (0.5, 0.9, 0.5), Mat.glow("#ff4a2a", border=None))
    cyl(p, (4.1, 8.9, 2.0), "x", 2.2, 2.2, OLIVE, on(OLIVE_DARK, box(0.25, 0.42, 0.75, 0.58, "#c8982a")))
    p.cube((2.4, 9.0, 1.2), (1.0, 0.9, 1.6), BRASS)
    p.cube((-1.0, 5.6, 1.2), (2.0, 2.6, 2.0), WORN)
    p.cube((-4.6, 6.4, 1.0), (2.2, 2.0, 2.6), on(OLIVE, box(0.2, 0.3, 0.8, 0.6, "#c8982a")))


def booster(p):
    hot = Mat.painted("#7a6a63", wear=0.5, under="#3b4c7a")
    cyl(p, (0, 9.0, 1.4), "z", 2.5, 4.8, Mat.painted("#a84a22", wear=0.3))
    cyl(p, (0, 9.0, 4.0), "z", 1.9, 0.8, DARK)
    for i, (z, r) in enumerate(((-1.4, 1.7), (-2.2, 2.1), (-3.0, 2.5), (-3.8, 2.9))):
        cyl(p, (0, 9.0, z), "z", r, 0.9, hot, Mat.glow("#ff7a1c", "#ffe08a", 0.85, border=None) if i == 3 else hot)
    cyl(p, (0, 9.0, -4.35), "z", 1.1, 0.35, Mat.glow("#fff0b0", "#ffffff", 1.0, border=None))
    for s in (1, -1):
        cyl(p, (s * 4.2, 7.9, 0.8), "z", 1.1, 5.6, Mat.painted("#c9ccce", wear=0.15), RED)
        p.cube((s * 3.0 - 0.8, 8.6, 1.6), (1.6, 0.7, 0.7), COPPER)
        p.cube((s * 2.0 - 0.35, 11.0, -0.8), (0.7, 0.7, 4.4), COPPER, rot=(0, 0, 0))
    p.cube((-0.9, 11.3, 0.4), (1.8, 0.9, 1.8), BRASS)


def armor(p):
    plate = Mat.painted("#575e66", wear=0.3, rivets=5)
    for i, (z, top, dx) in enumerate(((-3.1, 11.8, 0.0), (-1.5, 12.8, -0.5), (0.1, 12.2, 0.4), (1.7, 13.2, -0.2), (3.0, 12.4, 0.3))):
        p.cube((-5.0 + dx, 5.4, z), (10.0, top - 5.4, 0.9), plate, rot=(3 * (-1) ** i, 0, 0), pivot=(0, 5.4, z), mats={"north": on(plate, bars(0.0, 0.18, "#c8982a", 3))} if i == 0 else None)
    p.cube((-5.7, 8.2, -3.5), (0.5, 0.9, 7.4), Mat.cloth("#8a7a4a"))
    p.cube((5.5, 8.2, -3.5), (0.5, 0.9, 7.4), Mat.cloth("#8a7a4a"))
    p.cube((-5.7, 8.2, -3.75), (11.7, 0.9, 0.4), Mat.cloth("#8a7a4a"))


def cooling(p):
    p.cube((-5.0, 5.4, -1.8), (10, 6.8, 2.2), ribbed("#8d9296", 2, 0.12))
    for x in (-5.5, 4.5):
        p.cube((x, 5.4, -2.1), (1.0, 7.4, 2.8), DARK)
    p.cube((-5.5, 12.0, -2.1), (11, 0.9, 2.8), DARK)
    ice = Mat.glow("#49c8f0", "#d2f7ff", 0.6, border=None)
    for y in (7.4, 10.2):
        p.cube((-4.4, y, -2.2), (8.8, 0.6, 0.5), ice)
    cyl(p, (0, 8.9, 1.2), "z", 2.7, 1.2, DARK, on(DARK, box(0.44, 0.0, 0.56, 1.0, "#9aa0a5"), box(0.0, 0.44, 1.0, 0.56, "#9aa0a5")))
    cyl(p, (0, 8.9, 2.0), "z", 0.8, 0.8, BRASS)
    for s in (1, -1):
        cyl(p, (s * 3.9, 7.4, 2.7), "z", 0.8, 3.6, plastic("#2a5fa0"), BRASS)


def windows(p):
    bar = Mat.painted("#6b7178", wear=0.32)
    p.cube((-5.2, 5.4, -2.6), (10.4, 0.9, 1.0), DARK)
    p.cube((-5.2, 12.4, -2.6), (10.4, 0.9, 1.0), DARK)
    for x in (-5.2, 4.3):
        p.cube((x, 5.4, -2.6), (0.9, 7.9, 1.0), DARK)
    for x in (-3.3, -1.5, 0.3, 2.1, 3.3):
        p.cube((x - 0.3, 6.2, -2.45), (0.7, 6.4, 0.7), bar)
    p.cube((-4.4, 9.1, -2.75), (8.8, 0.7, 0.5), bar)
    glass = Mat.glass("#a9c4c4", 0.42)
    p.cube((-4.4, 6.0, -0.9), (8.8, 5.8, 0.4), glass)
    p.cube((-4.7, 5.6, 1.0), (9.4, 5.2, 0.7), bar)
    p.cube((-4.1, 5.6, 2.3), (8.2, 6.0, 0.7), Mat.grate("#5a6066", 3))


def roofcage(p):
    tube = Mat.painted("#a3712a", wear=0.35, under="#4b4f52")
    for z in (-3.0, 0, 3.0):  # three hoops
        for s in (1, -1):
            cyl(p, (s * 4.6, 7.8, z), "y", 0.5, 4.8, tube)
            p.cube((s * 3.75 - 1.35, 10.75, z - 0.42), (2.7, 0.85, 0.85), tube, rot=(0, 0, s * 45), pivot=(s * 3.75, 11.17, z))
        p.cube((-3.0, 11.7, z - 0.42), (6.0, 0.85, 0.85), tube)
    for x in (-2.4, 0, 2.4):
        p.cube((x - 0.3, 12.3, -3.6), (0.6, 0.6, 7.2), WORN)
    for s in (1, -1):
        p.cube((s * 4.6 - 0.3, 8.2, -3.4), (0.6, 0.6, 6.8), WORN)
    p.cube((-3.2, 5.6, -2.4), (6.4, 1.6, 4.8), Mat.grate("#565b60", 3))


def floodlights(p):
    lamp = Mat.glow("#ffe9a8", "#ffffff", 1.0)
    for x, y, tilt in ((-2.8, 9.2, 8), (2.8, 9.2, 8)):
        p.cube((x - 2.3, y - 2.0, -1.8), (4.6, 4.0, 2.6), Mat.painted("#3b3f43", wear=0.25), rot=(tilt, 0, 0), pivot=(x, y, 0))
        p.cube((x - 1.9, y - 1.6, -2.1), (3.8, 3.2, 0.4), lamp, rot=(tilt, 0, 0), pivot=(x, y, 0))
        p.cube((x - 2.6, y - 2.3, -2.3), (5.2, 0.6, 1.0), DARK, rot=(tilt, 0, 0), pivot=(x, y, 0))
        p.cube((x - 2.6, y + 1.7, -2.3), (5.2, 0.6, 1.0), DARK, rot=(tilt, 0, 0), pivot=(x, y, 0))
        for z in (1.0, 1.9):
            p.cube((x - 1.8, y - 1.6, z), (3.6, 3.2, 0.4), DARK, rot=(tilt, 0, 0), pivot=(x, y, 0))
        p.cube((x - 0.4, 5.6, 0.4), (0.8, 2.4, 0.8), WORN)
    p.cube((-5.4, 6.0, 0.2), (10.8, 0.8, 1.2), YELLOW)
    cyl(p, (0, 6.9, 3.0), "x", 1.3, 4.0, RUBBER, COPPER)


def fueltank(p):
    cyl(p, (0, 9.2, 0), "x", 3.4, 9.6, Mat.painted("#a3362a", wear=0.3), Mat.painted("#8a2c22", wear=0.4, rivets=3))
    for x in (-3.4, 0, 3.4):
        cyl(p, (x, 9.2, 0), "x", 3.6, 0.7, WORN)
    cyl(p, (1.7, 12.9, 0), "y", 1.1, 1.0, DARK)
    cyl(p, (1.7, 13.5, 0), "y", 1.35, 0.6, BRASS)
    p.cube((-3.0, 8.2, -3.7), (2.4, 2.4, 0.5), on(YELLOW, put(0.5, 0.5, "flame", "#241710")), density=4)
    for s in (1, -1):
        p.cube((s * 3.2 - 0.7, 5.6, -2.6), (1.4, 1.4, 5.2), DARK)


def storage(p):
    p.cube((-5.4, 5.4, -1.2), (10.8, 7.6, 4.8), DARK)
    for i, y in enumerate((5.7, 8.1, 10.5)):
        for s in (-1, 1):
            p.cube((-5.0 if s < 0 else 0.2, y, -1.7), (4.8, 2.1, 0.8), on(OLIVE if (i + s) % 2 else STEEL, box(0.25, 0.25, 0.75, 0.55, "#d8d2be")))
            p.cube((s * 2.5 - 0.8, y + 0.3, -2.1), (1.6, 0.4, 0.5), WORN)
    p.cube((-4.6, 13.0, -0.6), (4.2, 1.2, 3.4), Mat.cloth("#6b6148"))
    p.cube((0.6, 13.0, -0.2), (3.8, 1.0, 2.8), Mat.wood("#6b5138", 3))
    p.cube((-5.7, 9.9, -1.95), (11.4, 0.5, 5.8), Mat.cloth("#8a7a4a"))


SUPPLIES = dict(fuel_canister=fuel_canister, coolant_canister=coolant_canister, heavy_battery=heavy_battery, repair_kit=repair_kit, spare_fuse=spare_fuse)
KITS = dict(plow=(plow, "PLOW", False), engine=(engine, "ENGINE", False), turret=(turret, "TURRET", False), booster=(booster, "BOOST", False),
            armor=(armor, "ARMOR", False), cooling=(cooling, "COOLER", True), windows=(windows, "GLASS", True), roofcage=(roofcage, "CAGE", True),
            floodlights=(floodlights, "LIGHTS", True), fueltank=(fueltank, "TANK", True), storage=(storage, "CARGO", True))


def make(name):
    m = Model(name, density=D, pad=1)
    if name in SUPPLIES:
        SUPPLIES[name](m)
    else:
        part, word, olive = KITS[name.removeprefix("upgrade_kit_")]
        part(crate(m, word, olive))
    m.save(f"{OUT}/geo/trainsys/{name}.geo.json", f"{OUT}/textures/item/trainsys/{name}.png")


def main():
    names = sys.argv[1:] or [*SUPPLIES, *(f"upgrade_kit_{k}" for k in KITS)]
    for name in names:
        make(name)
    a = Animations()
    a.clip("open_cap", 0.5, "hold_on_last_frame").rot("open_cap", "cap", {0: (0, 0, 0), 0.5: (0, 200, 0)}).pos("open_cap", "cap", {0: (0, 0, 0), 0.5: (0, 1.2, 0)})
    a.save(f"{OUT}/animations/trainsys/supplies.animation.json")


if __name__ == "__main__":
    main()
