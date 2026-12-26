"""Pieces shared by the stretches of this zone."""
import numpy as np

from mapkit import *
from mapkit.shapes import variant

CONCRETE = mix("dirty_concrete 5, cracked_concrete 4, dark_concrete 1, broken_concrete 1", scale=5, grain=0.4)
FLOOR = mix("cracked_concrete 5, dirty_concrete 4, dark_concrete 2, oily_gravel 0.4", scale=6, grain=0.5)
BRICK = mix("sooty_brick 10, bricks 0.7, cracked_concrete 0.8", scale=6, grain=0.35)
PLASTER = mix("peeling_plaster 6, dirty_concrete 2, sooty_brick 1", scale=4, grain=0.4)
SHEET = mix("corrugated_rust 5, corrugated_steel 3", scale=7, grain=0.3)
TILES = mix("lab_tile 5, lab_tile_broken 3, dirty_concrete 1", scale=4, grain=0.5)
STRIPE = mix("hazard_panel 4, cracked_concrete 2, dark_concrete 1", scale=5, grain=0.3)


def plane(f, u0, u1, w0, w1, h0, h1, mat, along="w", thick=1, where=None):
    """A sloping plate, its top at h0 on the side of w0 and at h1 on the side of w1 (along="u": from u0 to u1), smoothed with slabs."""
    sl = variant(mat, "slab") if isinstance(mat, str) else "corrugated_rust_slab"

    def height(u, w):
        q = (w - w0) / (w1 - w0) if along == "w" else (u - u0) / (u1 - u0)
        return np.floor((h0 + (h1 - h0) * q) * 2) / 2
    lo, hi = int(np.floor(min(h0, h1))) - thick - 1, int(np.ceil(max(h0, h1))) + 1
    ok = (lambda u, w, v: True) if where is None else where
    f.fill(u0, u1, w0, w1, lo, hi, mat, lambda u, w, v: (v < np.floor(height(u, w))) & (v > np.floor(height(u, w)) - thick) & ok(u, w, v))
    if sl:
        f.fill(u0, u1, w0, w1, lo, hi, B(sl, type="bottom"), lambda u, w, v: (height(u, w) % 1 == 0.5) & (np.abs(v - 0.5 - np.floor(height(u, w))) < 0.1) & ok(u, w, v))


def glow(f, u, w, v, level=12):
    """Light without a visible source: for fires and lamps that the effects draw."""
    f.set(u, w, v, B("light", level=level), only="air")


def fire(f, u, w, v=0, r=1.0, smoke=1, level=13, embers=3, flame=True, color=None):
    """A burning place: living flames, light, embers on the floor below and a camp fire's flame that is seen without the effects as well."""
    k = f.rng("fire", round(float(u), 1), round(float(w), 1), int(v))
    extra = {} if color is None else dict(color=color)
    f.scenery("fire", u, w, v, radius=r, smoke=smoke, group="fires", **extra)
    for _ in range(embers):
        a, b = u + k.uniform(-r, r), w + k.uniform(-r, r)
        f.set(int(np.floor(a)) if f.square else a, int(np.floor(b)) if f.square else b, v - 1, "magma_block", only="solid")
    if flame:
        f.set(u, w, v, B("campfire", lit=True, facing="north"), only="air")
    glow(f, u, w, v + 2, level)


def smoke_column(f, u, w, v, scale=1.0, burning=1):
    f.scenery("smokestack", u, w, v, scale=scale, fire=burning, group="smoke")


def candle(f, u, w, v, n=2):
    f.set(u, w, v, B("candle", candles=n, lit=True), only="air")


def table(f, u0, u1, w0, w1, v=0, mat="old_planks"):
    f.fill(u0, u1, w0, w1, v, v + 1, B(mat + "_slab", type="top"))


def chair(f, u, w, v=0, look="+u", mat="old_planks"):
    back = {"+u": "-u", "-u": "+u", "+w": "-w", "-w": "+w"}[look]
    f.set(u, w, v, B(mat + "_stairs", facing=f.face(back)))


def bunk(f, u, w, v=0, look="+w"):
    """Two cots above each other, 2 long. look as for the cot."""
    f.prop("field_cot", u, w, v, look)
    d = {"+w": (1, 0), "-w": (-1, 0), "+u": (0, -1), "-u": (0, 1)}[look]
    for k in (0, 1):
        f.set(u + d[0] * k, w + d[1] * k, v + 1, B("old_planks_slab", type="top"))
    f.prop("field_cot", u, w, v + 2, look)


def wheelset(f, u, w, v=0, gauge=3, r=1.6, axis="w"):
    """Two wheels on an axle, 3 blocks high; w is the near wheel."""
    if axis == "w":
        for b in (w, w + gauge):
            f.cylinder(u + .5, b, r, 0, 0, "dark_steel", axis="w", v=v + 1.5, length=1)
            f.set(u, b, v + 1, "rusted_panel")
        f.fill(u, u + 1, w + 1, w + gauge, v + 1, v + 2, B("polished_basalt", axis=f.axis("w")))
    else:
        for a in (u, u + gauge):
            f.cylinder(a, w + .5, r, 0, 0, "dark_steel", axis="u", v=v + 1.5, length=1)
            f.set(a, w, v + 1, "rusted_panel")
        f.fill(u + 1, u + gauge, w, w + 1, v + 1, v + 2, B("polished_basalt", axis=f.axis("u")))


def lathe(f, u, w, v=0, look="+w", n=4):
    """A long machine tool against a wall, along u."""
    f.fill(u, u + n, w, w + 1, v, v + 1, "steel_panel")
    f.set(u, w, v + 1, B("grindstone", face="floor", facing=f.face("+u")))
    f.set(u + n - 1, w, v + 1, B("piston", facing=f.face("-u")))
    f.set(u + 1, w, v + 1, B("chain", axis=f.axis("u")))
    f.set(u + 2, w, v + 1, B("dark_steel_slab", type="bottom"))


def drill(f, u, w, v=0, look="+w"):
    """An upright drilling machine."""
    f.set(u, w, v, "dark_steel")
    f.set(u, w, v + 1, B("anvil", facing=f.face("+u")))
    f.set(u, w, v + 2, B("piston", facing="down"))
    f.set(u, w, v + 3, "steel_panel")


def lockers(f, u0, n, w, v=0, look="-w", open_share=0.3):
    r = f.rng("lockers", u0, w, v)
    for k in range(n):
        f.prop("supply_locker_world", u0 + k, w, v, look, mode="on" if r.random() < open_share else "off")


def board(f, u, w, v, width, look, lines, mat="white_concrete"):
    """A notice board: a white plate in the wall with signs on it. lines: one list of four rows per sign, from the left as you read them."""
    d = {"-w": (1, 0), "+w": (-1, 0), "+u": (0, 1), "-u": (0, -1)}[look]  # reading direction
    o = {"-w": (0, 1), "+w": (0, -1), "+u": (-1, 0), "-u": (1, 0)}[look]  # into the wall
    for k in range(width):
        f.set(u + d[0] * k + o[0], w + d[1] * k + o[1], v, mat)
    for k, text in enumerate(lines):
        f.sign(u + d[0] * k, w + d[1] * k, v, text, look, wood="oak", color="black")


def puddle(f, u, w, r, v=0, seed=0):
    """Water that stands level with the floor."""
    f.fill(u - r - 1, u + r + 1, w - r - 1, w + r + 1, v - 1, v, "water", lambda a, b, y: np.hypot((a - u) / 1.3, b - w) + noise2(a * 3, b * 3, 5, seed) * 1.2 < r * 0.8, only=r"concrete|gravel|asphalt|soil|planks|floor")
    f.fill(u - r - 2, u + r + 2, w - r - 2, w + r + 2, v - 2, v - 1, "dark_concrete")


def drape(f, u0, u1, w, v0, v1, mat="white_wool", torn=0.35, along="u"):
    """A hanging cloth, torn at the lower edge."""
    r = f.rng("drape", u0, w, v0)
    for k in np.arange(u0, u1):
        low = v0 + (int(r.integers(1, 3)) if r.random() < torn else 0)
        if r.random() < torn * 0.4:
            continue
        if along == "u":
            f.fill(k, k + 1, w, w + 1, low, v1, mat)
        else:
            f.fill(w, w + 1, k, k + 1, low, v1, mat)


def body(f, u, w, v=0, look="+u", kind="skeleton_skull"):
    """What is left of somebody: a skull and a dark stain."""
    f.head(u, w, v, kind, look)
    d = {"+u": (1, 0), "-u": (-1, 0), "+w": (0, 1), "-w": (0, -1)}.get(look, (1, 0))
    for k in (1, 2):
        f.decal(u + d[0] * k, w + d[1] * k, v, "grime_stain")


def trail(f, points, v=0, density=0.8):
    """A blood trail over the floor."""
    r = f.rng("trail", points[0], points[-1])
    for p, q in zip(points, points[1:]):
        n = int(np.hypot(q[0] - p[0], q[1] - p[1])) + 1
        for t in np.linspace(0, 1, n):
            if r.random() < density:
                f.decal(int(round(p[0] + (q[0] - p[0]) * t)), int(round(p[1] + (q[1] - p[1]) * t)), v, "grime_stain")


def grave(f, u, w, v=0, name=None, look="-w"):
    f.fill(u, u + 1, w, w + 2, v, v + 1, B("rubble_layer", layers=3), only="air")
    f.set(u, w + 2, v, "spruce_fence")
    f.set(u, w + 2, v + 1, "spruce_fence")
    f.set([u - 1, u + 1], [w + 2, w + 2], [v + 1, v + 1], "spruce_fence")
    if name:
        f.sign(u, w + 1, v + 1, name, look, kind="wall")


def place(f, name, u, w, v=0, look=None, box=None):
    """f.anchor, for names that docs/ANCHORS.md knows."""
    from mapkit import anchors
    if name in anchors.plan():
        f.anchor(name, u, w, v, look, box)


def ambient(f, u0, u1, w0, w1, v, level=8, step=8):
    """The grey light that windows and holes let into a room, as unseen lights in a grid."""
    for u in np.arange(u0 + step / 2, u1, step):
        for w in np.arange(w0 + step / 2, w1, step):
            f.set(int(u) if f.square else u, int(w) if f.square else w, v, B("light", level=level), only="air")
