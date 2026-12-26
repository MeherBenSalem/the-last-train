"""The shape of the land from the valley rim (s 2800) to the evacuation facility (s 4600).

World heights: the rail falls from 74 (rim) to 62 (toxic basin, s 3330), climbs to 70 (smelter ridge, s 3570) and 74 (gorge, s 4120). The valley floor lies
at about 38, so the line runs along the edge of a hole more than 30 blocks deep until the basin comes up to meet it.
"""
from .base import *


# ---- chapter 5, the gorge ----

def canyon_edges(t):
    """Distance into the gorge (negative: outside), from either side. The edges are straight where the bridge meets them and wander further out."""
    far = smooth(14, 46, t.a)
    n0 = (t.noise(38, 3, 401) * 17 + t.noise(9, 2, 402) * 4) * far + t.noise(5, 2, 405) * 0.8 * smooth(6, 12, t.a)
    n1 = (t.noise(42, 3, 403) * 19 + t.noise(8, 2, 404) * 4) * far + t.noise(5, 2, 406) * 0.8 * smooth(6, 12, t.a)
    return t.s - 4140 - n0, 4360 - t.s - n1


@zone.ground(4075, 4420, blend=22)
def gorge(t):
    plain = -1 + t.noise(28, 3, 410) * 1.6 * smooth(12, 40, t.a) + 9 * smooth(38, 95, t.a) * (0.55 + 0.6 * t.noise(60, 3, 411))
    d0, d1 = canyon_edges(t)
    d = np.minimum(d0, d1)
    # a wall, a ledge, a second wall, scree, the river bed. Heights below the rail
    ledge = t.noise(24, 3, 420) * 3
    wall = rows(d + t.noise(4, 2, 421) * 0.7, (0, 0), (2.4, -15), (7.5, -17), (10.5, -29), (31, -37.5), (48, -39.5)) + ledge * smooth(3, 8, d) * (1 - smooth(26, 40, d))
    t.h = np.where(d > 0, wall + (plain + 1) * (1 - smooth(0, 6, d)) - 1 * (1 - smooth(0, 2, d)), plain).astype(np.float32)
    t.h += (t.noise(16, 3, 422) * 2.4 + 1.2 * t.noise(5, 2, 423)) * smooth(26, 44, d)
    # rock needles that the river left standing: they give the depth a scale
    for s, side, r, top in ((4214, 52, 7, -9), (4292, -58, 8, -4), (4176, -76, 10, 3), (4330, 66, 11, 5), (4246, -96, 9, -14), (4268, 92, 8, -2), (4318, -30, 4.5, -23), (4166, 34, 5, -20)):
        k = np.hypot(t.s - s, t.side - side) + t.noise(9, 2, 430) * 3.2
        m = 1 - smooth(r, r + 3.2 + 0.18 * (top + 40), k)
        t.h = np.maximum(t.h, -40 + (top + 40) * m + np.where(m > 0.85, t.noise(6, 2, 431) * 2, 0)).astype(np.float32)
    # the river
    bend = 4252 + 24 * np.sin(t.side / 34) + 9 * np.sin(t.side / 13 + 1)
    r = np.abs(t.s - bend) + t.noise(10, 2, 440) * 2.5
    t.h -= 5.5 * (1 - smooth(6, 14, r)) * (d > 20)
    t.water(35, d > 20)
    t._open |= (d > -1) & (t.a < 12)
    t.rock("brown", steep=1.15)
    t.rock("dark", d > 22, steep=1.3)
    t.paint(mix("dead_soil 5, coarse_dirt 3, oily_gravel 2, gravel", scale=9), under="dirt")
    t.paint(mix("gravel 4, dead_soil 2, tuff 3, cobbled_deepslate 2, coarse_dirt", scale=6), d > 8, under="tuff")
    t.paint(mix("toxic_soil 4, mud 3, gravel 2", scale=5), (r < 15) & (d > 20), under="mud")
    t.set_biome("swamp", d > 10)


# ---- the last stretch before the facility, and the facility ----

@zone.ground(4420, 4600, blend=22)
def facility(t):
    t.h[:] = -0.6 + t.noise(20, 2, 500) * 0.5
    flat = t.level(0, 4452, 4640, -66, 64, soft=9, wobble=3)
    # dark mountains close in on both sides; the canyon of chapter 7 begins behind the gate
    k = smooth(62, 120, t.a + t.noise(34, 3, 501) * 14)
    t.h += k * (30 + 26 * t.noise(55, 4, 502) + 16 * smooth(4470, 4600, t.s))
    # the hole under the hangar: something has pushed up from below
    pit = 1 - smooth(8.5, 13.5, np.hypot(t.x - PIT[0], t.z - PIT[2]) + t.noise(5, 2, 510) * 2.2)
    t.h += pit * (PIT_DEPTH - t.h) + pit * t.noise(4, 2, 511) * 0.5
    t.terraces(5, 0.7, where=k > 0.25)
    t.rock("dark", steep=1.2)
    t.paint(mix("dead_soil 4, gravel 2, coarse_dirt 2, oily_gravel", scale=8), under="dirt")
    t.paint(PLAZA, flat & (t.a < 64), under="gravel")
    t.paint(mix("scorched_earth 4, broken_concrete 2, dead_soil 3, infected_flesh", scale=4), pit > 0.25, under="dirt")
    t.layer("ash_layer", np.clip((t.noise(22, 2, 513) - 0.12) * 1.3, 0, 0.55) * smooth(9, 13, t.a), where=(t.noise(22, 2, 513) > 0.16) & (t.a > 9) & ~(pit > 0.1))
    t.shoulder(0, flat)


HANGAR = (4480, -13)                                    # its corner nearest to the platform
_c = track.point_at(*HANGAR)
PIT = (np.floor(_c[0]) - 15, 0, np.floor(_c[2]) + 14)   # world x, z: 15 back and 14 to the right of that corner
PIT_DEPTH = -3.0
