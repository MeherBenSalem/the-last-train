"""Shared by all files of this zone: the zone itself, materials and the larger pieces that are used in more than one place."""
import numpy as np

from mapkit import *
from mapkit import track
from mapkit.noise import cells, fbm, noise3, smooth
from mapkit.states import T

zone = Zone("ch5_ch6", 2800, 4600)

CONCRETE = mix("dirty_concrete 5, cracked_concrete 3, dark_concrete, broken_concrete", scale=5, grain=0.4)
PLAZA = mix("cracked_concrete 6, dirty_concrete 4, broken_concrete, oily_gravel, dark_concrete", scale=7, grain=0.45)
TILES = mix("station_floor 9, cracked_concrete 2, dirty_concrete 2, broken_concrete, oily_gravel", scale=5, grain=0.35)
STEEL = mix("rusted_panel 4, dark_steel 3, steel_panel", scale=4, grain=0.3)
SOOT = mix("dark_steel 4, rusted_panel 3, black_concrete_powder", scale=4, grain=0.3)
SLAG = mix("slag 2, blackstone 4, basalt 2, gravel 2, scorched_earth 2", scale=5, grain=0.4)
SHEET = mix("corrugated_rust 5, corrugated_steel 2", scale=6, grain=0.2)


def lerp(a, b, t):
    return a + (b - a) * t


def rows(x, *points):
    """A height that runs through (s, value) points, eased between them."""
    out = np.full(np.shape(x), float(points[0][1]), np.float32)
    for (a, p), (b, q) in zip(points, points[1:]):
        out = np.where(x >= a, p + (q - p) * smooth(a, b, x), out)
    return out


def stack(b, s, side, top, r0=4.0, r1=2.6, mat="sooty_brick", bands="dirty_concrete", fire=False, broken=0, lamps=True, base="ground", scale=1.0):
    """A smokestack up to world height `top`, with rings, red lamps that show how tall it is, and living smoke at the mouth."""
    f = b.frame(s, side, base)
    h = int(top - f.y)
    f.box(-r0 - 1.5, r0 + 1.5, -r0 - 1.5, r0 + 1.5, -6, 3, "dark_concrete")
    f.chimney(0, 0, h, r0, r1, mat=mat, bands=bands, beacon=False, broken=broken)
    f.scenery("smokestack", 0, 0, h - broken, scale=scale, fire=1 if fire else 0)
    if lamps:
        for k in range(h - 3 - 2 * broken, 14, -22):
            r = r0 + (r1 - r0) * k / h
            for d, (u, w) in {"+w": (0, r + .8), "-w": (0, -r - .8), "+u": (r + .8, 0), "-u": (-r - .8, 0)}.items():
                f.fill(u - .5, u + .5, w - .5, w + .5, k, k + 1, B("emergency_lamp_red", facing=f.face(d), mode="on"), only="air")
    if fire:
        f.cylinder(0, 0, r1 - 0.9, h - 3, h - 1, "magma_block")
    return f, h


def flood_mast(f, u, w, h=12, look="-w", v=0, on=True, heads=3):
    """A lattice mast with floodlights; `on`: it still burns."""
    f.box(u - 1, u + 1.9, w - 1, w + 1.9, v - 2, v + 1, "cracked_concrete")
    f.line((u, w, v + 1), (u, w, v + h - 1), "truss")
    along = look in ("+w", "-w")
    for k in range(heads):
        d = k - heads // 2
        p = (u + d, w) if along else (u, w + d)
        f.set(*p, v + h, "i_beam_rusted")
        o = {"+w": (0, 1), "-w": (0, -1), "+u": (1, 0), "-u": (-1, 0)}[look]
        f.lamp(p[0] + o[0], p[1] + o[1], v + h, "flood_light", look=look, mode="on" if on and k != heads - 1 else "off")


TRUNKS = ["spruce_trapdoor", "dark_oak_trapdoor", "iron_trapdoor", "mangrove_trapdoor", "warped_trapdoor", "oak_trapdoor"]


def luggage(f, u0, u1, w0, w1, n, v=0, seed=0):
    """Suitcases that were left standing: upright and lying cases, a few chests and bundles."""
    r = f.rng("luggage", u0, w0, seed)
    for _ in range(n):
        u, w = r.uniform(u0, u1), r.uniform(w0, w1)
        k = r.random()
        if int(np.ravel(f.get(u, w, v))[0]) or not T.solid[int(np.ravel(f.get(u, w, v - 1))[0])]:
            continue
        name = str(r.choice(TRUNKS))
        d = str(r.choice(["north", "east", "south", "west"]))
        if k < 0.5:
            f.set(u, w, v, B(name, facing=d, open=True))
        elif k < 0.85:
            f.set(u, w, v, B(name, facing=d, open=False, half="bottom"))
        else:
            f.set(u, w, v, B(str(r.choice(["brown_wool", "gray_wool", "barrel"]))))


def queue(f, u0, u1, w0, w1, lane=2, v=0, seed=0, broken=0.18):
    """Queue barriers folded back and forth between w0 and w1, rows along w, as at a check-in; some have been run over."""
    r = f.rng("queue", u0, w0, seed)
    for i, u in enumerate(np.arange(u0, u1 + .1, lane + 1)):
        a, b = (w0, w1 - 2) if i % 2 else (w0 + 2, w1)
        for w in np.arange(a, b + .1, 1):
            if r.random() > broken:
                f.set(u, w, v, "iron_bars", only="air")


def bus(f, u, w, v=0, length=11, color="yellow_terracotta", dead=True):
    """A coach along +u, 3 wide: windows, open door, no wheels left on one side."""
    f.box(u, u + length, w, w + 3, v, v + 1, "dark_steel")
    f.shell(u, u + length, w, w + 3, v + 1, v + 4, color, floor=None)
    f.box(u, u + length, w, w + 3, v + 3, v + 4, mix(f"{color} 4, rusted_panel", scale=4))
    f.fill(u + 1, u + length - 1, w - .4, w + 3.4, v + 2, v + 3, "industrial_window", lambda a, b, c: (np.mod(np.floor(a - u), 3) != 0), only="solid")
    f.fill(u + length - 3, u + length - 1.6, w - .6, w + 1, v + 1, v + 3, 0, only="solid")
    f.box(u + length - 1, u + length, w + .6, w + 2.4, v + 2, v + 3, "broken_glass")


def lattice(f, u, w, v0, v1, size=3, mat="i_beam_rusted", web="truss", every=4):
    """A square lattice tower."""
    n = size - 1
    for a in (0, n):
        for c in (0, n):
            f.line((u + a, w + c, v0), (u + a, w + c, v1 - 1), mat)
    for k in range(v0 + every - 1, v1, every):
        for p, q in (((0, 0), (n, 0)), ((n, 0), (n, n)), ((n, n), (0, n)), ((0, n), (0, 0))):
            f.line((u + p[0], w + p[1], k), (u + q[0], w + q[1], k), web, only="air")


def pipe_rack(b, s0, s1, side, h=6, pipes=("pipe_rusted", "pipe_yellow", "pipe_steel"), big=0, every=10, gaps=(), order=1):
    """Pipes on trestles along the line, following the curve. h: height of the pipes above the ground there."""
    t = b.track(0)
    n = max(1, int((s1 - s0) / every))
    at = np.linspace(s0, s1, n + 1)
    width = len(pipes) + (3 if big else 0)

    def ok(s):
        return not any(a <= s <= z for a, z in gaps)
    top = [b.ground(s, side) - int(np.floor(track.rail_y(s) + 0.45)) + h for s in at]
    for i, s in enumerate(at):
        if ok(s):
            f = b.frame(s, side, level=int(np.floor(track.rail_y(s) + 0.45)) + top[i])
            for w in (-1, width):
                f.post(0, w, -1)
            f.beam((0, -1, -1), (0, width, -1), "i_beam_rusted")
    for i in range(n):
        a, z = at[i], at[i + 1]
        if ok(a) and ok(z):
            la, lz = int(np.floor(track.rail_y(a) + .45)) + top[i], int(np.floor(track.rail_y(z) + .45)) + top[i + 1]
            for k, p in enumerate(pipes):
                g = b.frame(a, side, level=0)
                q = b.frame(z, side, level=0)
                pa, pz = g.world(0, k, la + .5), q.world(0, k, lz + .5)
                e = b.frame(a, side, level=0)
                d = np.array([pz[0] - e.x, pz[2] - e.z])
                u, w = d[0] * e.dx + d[1] * e.dz, d[0] * e.dz - d[1] * e.dx
                e.pipe([(0, k, la), (u - .5, w - .5, lz)], p)
            if big:
                e = b.frame(a, side, level=0)
                pz = b.frame(z, side, level=0).world(0, len(pipes) + 1, 0)
                d = np.array([pz[0] - e.x, pz[2] - e.z])
                u, w = d[0] * e.dx + d[1] * e.dz, d[0] * e.dz - d[1] * e.dx
                e.beam_round((0, len(pipes) + 1, la + big), (u, w, lz + big), big, "rusted_panel", flange=6)


def place(f, name, u, w, v=0, look=None, box=None):
    """f.anchor for the names of docs/reference/missions-zones-anchors.md: builds without the anchor as long as the plan does not know the name."""
    from mapkit import anchors
    if name in anchors.plan():
        f.anchor(name, u, w, v, look=look, box=box)
