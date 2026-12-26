"""What all files of this zone share: the zone, local coordinates that ground functions and parts agree on, materials and small helpers."""
import numpy as np

from mapkit import *
from mapkit import track
from mapkit.noise import smooth

zone = Zone("ch3_ch4", 1170, 2800)

# ---- materials ----
FOREST_FLOOR = mix("podzol 5, coarse_dirt 3, dead_soil 2, moss_block, rooted_dirt", scale=7)
SICK_FLOOR = mix("dead_soil 4, podzol 2, coarse_dirt 2, infected_flesh", scale=6)
PATH = mix("coarse_dirt 3, packed_mud 3, dead_soil 2, oily_gravel", scale=5)
WET = mix("mud 3, podzol, dead_soil 2, packed_mud", scale=5)
MIL_GROUND = mix("dead_soil 4, coarse_dirt 3, gravel, grass_block", scale=9)
MIL_YARD = mix("cracked_concrete 5, dirty_concrete 4, dark_concrete 2, oily_gravel", scale=7, grain=0.35)
WALL = mix("dirty_concrete 6, cracked_concrete 4, dark_concrete, broken_concrete", scale=6, grain=0.3)
DARK_WALL = mix("dark_concrete 5, dirty_concrete, cracked_concrete", scale=6, grain=0.3)


class Plot:
    """The straight grid frame at (s, side), also usable in ground functions. +u and +w are compass directions, so walls are clean."""

    def __init__(self, s, side=0.0, dy=0.0):
        self.s, self.side, self.dy = s, side, dy
        p, t = track.point_at(s, side), track.tangent_at(s)
        a = np.radians(round(np.degrees(np.arctan2(t[1], t[0])) / 90) * 90.0)
        self.dx, self.dz = round(float(np.cos(a))), round(float(np.sin(a)))
        self.x, self.z = np.floor(p[0]), np.floor(p[2])

    def frame(self, b):
        return b.frame(self.s, self.side, self.dy, turn="grid")

    def uw(self, x, z):
        """Local (u, w) of world block columns (centres)."""
        qx, qz = np.asarray(x) + 0.5 - self.x, np.asarray(z) + 0.5 - self.z
        return qx * self.dx + qz * self.dz, qx * self.dz - qz * self.dx

    def inside(self, x, z, u0, u1, w0, w1, soft=0.0):
        """1 inside the rectangle, 0 outside, `soft` blocks of transition."""
        u, w = self.uw(x, z)
        d = np.maximum(np.maximum(u0 - u, u - u1), np.maximum(w0 - w, w - w1))
        return 1 - smooth(0, max(soft, 1e-3), d)

    def track_place(self, u, w):
        """(s, side) of a local place."""
        x = self.x + u * self.dx + w * self.dz
        z = self.z + u * self.dz - w * self.dx
        s, side, _ = track.nearest(np.atleast_1d(x), np.atleast_1d(z))
        return float(s[0]), float(side[0])


def near_path(plot, x, z, points):
    """Distance of columns to a list of local (u, w) points joined by straight lines."""
    u, w = plot.uw(x, z)
    best = np.full(np.shape(u), 1e9)
    for (a, b), (c, d) in zip(points, points[1:]):
        n = max((c - a) ** 2 + (d - b) ** 2, 1e-6)
        k = np.clip(((u - a) * (c - a) + (w - b) * (d - b)) / n, 0, 1)
        best = np.minimum(best, np.hypot(u - a - k * (c - a), w - b - k * (d - b)))
    return best


def level_to(t, m, dy):
    """Moves the ground towards dy where the mask m (0..1) says so."""
    t.h += (dy - t.h) * m


def lantern_post(f, u, w, v=0, h=3, look="+u", lit=True, kind="lantern"):
    """A timber post with an arm and a hanging lantern."""
    d = {"+u": (1, 0), "-u": (-1, 0), "+w": (0, 1), "-w": (0, -1)}[look]
    f.line((u, w, v), (u, w, v + h), "spruce_fence")
    f.set(u + d[0], w + d[1], v + h, "spruce_fence")
    if lit:
        f.lamp(u + d[0], w + d[1], v + h - 1, kind, "ceiling")
    else:
        f.set(u + d[0], w + d[1], v + h - 1, "chain")


def infection(s):
    """How far the infection has spread at s: nothing before 1500, the heart at 1880 to 1950, thinning out at the ravine."""
    return np.interp(s, [1480, 1560, 1700, 1800, 1870, 1950, 2010, 2100, 2160], [0, 0.10, 0.16, 0.4, 1.0, 0.95, 0.5, 0.18, 0.0])
