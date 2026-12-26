"""The ground of chapter 7, in one function so that nothing is blurred by a seam: canyon, quarry, gorge, mountain and sunrise valley.

Along the canyon the ground between the lanes of the Colossus (side -36 to 36) is one broad shelf about level with the track. Beyond it each side
is either a stepped rock wall or an abyss with buttes and a far wall. The two change places along the way, so that the Colossus is seen against rock,
then against open sky.
"""
import numpy as np

from mapkit import mix, track
from . import zone
from .kit import along, between, noise2, smooth, steps

SHELF = 37.0                    # the shelf reaches this far to each side
GORGE = (5546.0, 5764.0)        # rims of the gorge under the viaduct
MOUTH, EXIT = 5850.0, 6280.0    # the tunnel
QUARRY = track.point_at(5325, -104)[[0, 2]]
QUARRY_WATER = 40               # world heights of the water
GORGE_WATER = 21
RIVER_WATER = 48
RIVER = np.array([(6720, -240), (6692, -176), (6656, -118), (6622, -66), (6602, -26), (6586, 4), (6568, 17), (6549, 6), (6533, -22), (6520, -56), (6498, -86), (6462, -106), (6420, -116), (6376, -128), (6340, -148), (6322, -176), (6318, -215)], float)

GRIT = mix("oily_gravel 4, dead_soil 3, gravel 2, coarse_dirt 2, tuff", scale=15, grain=0.22)
DUST = mix("dead_soil 4, coarse_dirt 3, gravel 2", scale=17, grain=0.25)
SCREE = mix("gravel 3, cobblestone 2, andesite, tuff 2", scale=6, grain=0.5)


@zone.ground(4600, 6650)            # on over the river bend, up to the snow of chapter 8
def land(t):
    lo, hi = t.s.min(), t.s.max()
    if lo < 5900:
        canyon(t)
    if hi > 5780:
        mountain(t, lo < 5900)
    if hi > 6240:
        sunrise(t)
    t.tunnel(MOUTH, EXIT)


# ---- canyon, quarry, gorge ----

def canyon(t):
    s, side, a = t.s, t.side, t.a
    n60, n26, n9 = t.noise(60, 3, 71), t.noise(26, 3, 72), t.noise(9, 2, 73)
    q = s + 16 * n60 + 5 * n26 + n9                                  # the line along which walls and abysses change over: never straight
    rough = 5.0 * n26 + 1.2 * n9                               # wobble of the edges

    floor = -1.0 + 0.5 * n26 * smooth(8, 16, a)

    def abyss(d, depth, far, far_height, seed, share):
        """Drop from the edge, buttes in the deep, and a far wall."""
        bite = d + 3.0 + np.clip(rough * 1.2, -7, 3.5)                     # the edge of the shelf is eaten away, down to side 30
        out = floor - (depth + floor) * steps(bite, 1, tread=3, riser=3, count=3) + 2.5 * n26 * smooth(0, 6, bite)
        near, who = t.cells(44, seed)
        r = 7 + 8 * who
        top = -12 + 52 * ((who * 7.13) % 1)
        shape = near + 6 * n26 + 2.2 * n9
        body = 0.7 * (1 - smooth(r, r + 4, shape)) + 0.3 * (1 - smooth(r + 5, r + 11, shape + 3 * n9))
        stand = (who < share) & (d > 14)
        out = np.where(stand, np.maximum(out, -depth + (depth + top) * body), out)
        wall = steps(a + rough * 1.6, depth + far_height, first=far, tread=9, riser=6, count=4)
        return np.maximum(out, -depth + wall * (1 + 0.12 * n60))

    def wall(d, height, tread=8.0):
        d = d + rough
        ledge = 1.2 * noise2(t.x, t.z, 14, 77)
        return floor + steps(d + ledge, height, first=2.5, tread=tread, riser=3.2, count=4, bow=0.9) * (1 + 0.18 * n60) + 2.0 * n26 * smooth(8, 30, d)

    # ---- right: the side of the Colossus ----
    d = -side - SHELF
    hr = along(s, (4600, 26), (4700, 40), (4790, 46), (4990, 34), (5080, 62), (5140, 54), (5180, 30), (5490, 14), (5545, 12), (5764, 30), (5830, 62))
    open_r = opening(q, d, 4812, 4966)
    right = wall(d, hr) * (1 - open_r) + abyss(d, 40, 104, 44, 5, 0.55) * open_r
    pit = between(q, 5170, 5486, 16) * (side < 0)
    if pit.any():
        right = right * (1 - pit) + quarry(t, floor, rough, n26) * pit

    # ---- left ----
    e = side - along(s, (4640, 34), (4680, 9.5), (4822, 10), (4856, SHELF), (5170, SHELF), (5205, 80), (5385, 82), (5430, SHELF))
    hl = along(s, (4600, 22), (4660, 24), (4720, 38), (4830, 30), (4990, 34), (5080, 64), (5150, 50), (5260, 40), (5500, 46), (5545, 38), (5764, 30), (5830, 62))
    open_l = opening(q, side - SHELF, 4866, 4988)
    left = wall(e, hl) * (1 - open_l) + abyss(side - SHELF, 44, 100, 40, 6, 0.6) * open_l

    t.h = np.where(side < 0, right, left).astype(np.float32)

    # ---- the gorge under the viaduct ----
    w = s + (7 * n60 + 5 * n26 + 2 * n9) * (0.35 + 0.65 * smooth(30, 60, a))
    a0, a1 = GORGE
    g = steps(w - a0, 1, tread=4, riser=4, count=3, bow=0.8) * (1 - steps(w - a1 + 22, 1, tread=4, riser=4, count=3, bow=1.25))
    deep = GORGE_WATER + 1.5 + 5 * n26 - t.rail
    bed = np.abs(s - 5650 + 16 * n60)
    deep = np.where(bed < 15, deep - 5 * (1 - smooth(8, 15, bed)), deep)
    t.h = np.where(g > 0, t.h + (deep - t.h) * g, t.h).astype(np.float32)
    t._open |= g > 0.02

    t.paint(GRIT, under="gravel")
    t.paint(DUST, t.h > 6)
    t.paint(SCREE, t.h < -12, under="gravel")
    t.rock("brown", steep=1.1)
    t.water(GORGE_WATER, (s > a0) & (s < a1) & (t.h < -20))
    t.water(QUARRY_WATER, (pit > 0.5) & (side < -40))
    t.set_biome("badlands")


def opening(q, d, a, b):
    """Where the ground beyond the shelf is an abyss: from a to b at the shelf, wider further out, so that no wall runs straight across."""
    d = np.maximum(d, 0)
    return between(q, a - 0.45 * d, b + 0.45 * d, 13)


def quarry(t, floor, rough, n26):
    """A pit with benches, flooded, that the line passes on its rim. Its far side climbs high above the track."""
    x, z = t.x - QUARRY[0], t.z - QUARRY[1]
    r = np.hypot(x / 84, z / 66) + 0.045 * n26 + 0.02 * t.noise(9, 2, 74)
    h = -40 + 74 * np.clip((r - 0.42) / 1.25, 0, 1)
    step = 6.5
    k = np.floor(h / step)
    h = (k + smooth(0.62, 0.98, h / step - k)) * step
    h = h + 0.6 * n26
    d = -t.side - SHELF                       # on this side the pit is cut straight down from the shelf, in three benches
    rim = floor - 43 * steps(d + rough * 0.7, 1, tread=5, riser=2, count=4, bow=1.0)
    return np.where(d < 60, np.where(d < 0, floor, np.maximum(rim, np.minimum(h, floor + 1))), h)


# ---- the mountain over the tunnel ----

def mountain(t, west_side):
    s, side, a = t.s, t.side, t.a
    n60, n26, n9 = t.noise(60, 4, 81), t.noise(24, 3, 82), t.noise(8, 2, 83)
    calm = smooth(9, 26, a)                                     # straight behind the portals
    p = s + (7 * n60 + 4 * n26 + 1.2 * n9) * calm
    face_w = steps(p - MOUTH + 1.5, 1, tread=9, riser=5, count=4, bow=0.8)
    face_e = 1 - steps(p - EXIT + 44 - 0.3 * np.maximum(a - 14, 0), 1, tread=9, riser=5, count=3, bow=1.3)
    top = 60 + 26 * n60 + 6 * n26
    west = np.where(s < MOUTH + 30, t.h, -1.0) if west_side else np.full(len(s), -1.0)
    t.h = np.where(s < 6060, west + (top - west) * face_w, -60 + (top + 60) * face_e).astype(np.float32)
    m = s > MOUTH - 14
    t.paint(DUST, m, under="gravel")
    t.rock("dark", m, steep=1.1)
    t.set_biome("stony_peaks", m)


# ---- the valley of the sunrise ----

def river_distance(x, z):
    from scipy.interpolate import make_interp_spline
    from scipy.spatial import cKDTree
    f = make_interp_spline(np.arange(len(RIVER)), RIVER, k=3)
    q = f(np.linspace(0, len(RIVER) - 1, 900))
    p = track.release1_point_at(q[:, 0], q[:, 1])[:, [0, 2]]
    d, i = cKDTree(p).query(np.stack([x + 0.5, z + 0.5], 1))
    return d, i / 900


MEADOW = mix("grass_block 9, moss_block", scale=9, grain=0.2)


def sunrise(t):
    s, side, a = t.s, t.side, t.a
    n70, n30, n11 = t.noise(70, 4, 91), t.noise(30, 3, 92), t.noise(11, 2, 93)
    d, at = river_distance(t.x, t.z)
    # the plateau with the line: flat along the track, rising to a ridge on the left, falling to the river on the right
    left = np.maximum(side - 13, 0)
    plat = -0.4 + 0.055 * left + 54 * smooth(46, 168, side + 14 * n70) * (1 + 0.3 * n70) + (1.6 * n30 + 0.5 * n11) * smooth(12, 34, a)
    # the valley: water, banks, low meadows, then mountains on both sides, open towards the rising sun
    wide = 12 + 3 * n30
    vale = -23.4 + 0.11 * np.maximum(d - wide, 0) + 78 * smooth(44, 150, d + 14 * n70) * (1 + 0.35 * n70) + 1.2 * n30 * smooth(wide, wide + 12, d)
    vale = np.where(d < wide, -24.5 - 4.5 * (1 - (d / wide) ** 2), vale)
    edge = 6509 + 6 * n30 + 2 * n11 - 0.0016 * np.minimum(side - 6, 0) ** 2
    keep = (1 - smooth(edge, edge + 20, s)) * (1 - smooth(17, 74, -side + 6 * n30))
    h = vale + (plat - vale) * keep
    # the far side of the river bend, where the line goes on towards the pass
    far = -0.6 + 58 * smooth(40, 170, a + 13 * n70) * (1 + 0.3 * n70) + (1.4 * n30 + 0.5 * n11) * smooth(9, 26, a)
    h = h + (far - h) * smooth(6600, 6626, s + 5 * n30 + 2 * n11 - 0.05 * np.maximum(side, 0)) * smooth(15, 42, d + 4 * n30)
    # the mountain ends in cliffs around the portal
    h = np.where(s > EXIT - 44, np.maximum(h, t.h), t.h)
    m = s > EXIT - 44
    t.h = np.where(m, h, t.h).astype(np.float32)
    t.paint(MEADOW, m, under="dirt")
    t.paint(mix("gravel 3, sand, coarse_dirt", scale=6), m & (d < wide + 2.5) & (t.h < -20), under="gravel")
    t.paint(mix("grass_block 5, stone, podzol 2, coarse_dirt", scale=9), m & (t.h > 30))
    t.paint("snow_block", m & (t.h + 9 * n30 > 80), under="snow_block")
    t.rock("pale", m, steep=1.35)
    t.water(RIVER_WATER, m & (d < 24))
    t._open |= (s > 6503) & (s < 6618)                          # the bridge over the river bend
    t.paint(mix("snow_block 5, grass_block", scale=7), m & (s > 6612 + 9 * n11), under="dirt")
    t.set_biome("meadow", m)
