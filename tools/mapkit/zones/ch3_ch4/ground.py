"""The land under chapters 3 and 4."""
from .base import *
from . import plan


@zone.ground(1170, 2120, blend=20)
def forest_land(t):
    t.hills(start=16, height=20, scale=58, reach=90, seed=3, octaves=3)
    t.h += (1.3 * t.noise(19, 3, 5) + 0.5) * smooth(7, 18, t.a)
    t.paint(FOREST_FLOOR, under="dirt")
    t.rock("dark", steep=1.5, top=mix("moss_block, deepslate 3, cobbled_deepslate 2, tuff", scale=4))
    t.set_biome("old_growth_pine_taiga")
    for a0, a1, side0, side1 in ((1298, 1342, 9, 34), (1440, 1474, 9, 40), (1536, 1552, 22, 36)):   # felled clearing, the too quiet one, the foot of the mast
        level_to(t, smooth(a0 - 10, a0, t.s) * (1 - smooth(a1, a1 + 10, t.s)) * smooth(side0 - 3, side0, t.side) * (1 - smooth(side1, side1 + 12, t.side)), 0)
    sink = smooth(1420, 1440, t.s) * (1 - smooth(1485, 1510, t.s)) * smooth(11, 24, -t.side) * (1 - smooth(48, 70, -t.side))
    level_to(t, sink, -4 + 0.8 * t.noise(9, 2, 44))
    t.paint(WET, sink > 0.6, under="mud")
    sick = infection(t.s)
    t.paint(SICK_FLOOR, t.noise(11, 3, 45) * 0.5 + 0.5 < sick * 0.62, under="dirt")
    for q, side, dy in ((1683, -72, 13), (1761, 60, 8)):                  # hollows nobody could climb out of
        level_to(t, 1 - smooth(3, 10, np.hypot(t.s - q, t.side - side)), dy)
    station_land(t)
    floor = t.gorge(1965, 2055, depth=30, soft=22)
    t.paint(WET, floor, under="mud")


def station_land(t):
    """The clearing of the fuel station, its road and its paths."""
    p = plan.STATION
    near = t.within(1610, 1840) > 0
    yard = p.inside(t.x, t.z, 3, 58, -40, -6, 7) * (t.side < 0) * near
    level_to(t, yard, 0)
    cabin = p.inside(t.x, t.z, -58, -38, -2, 20, 6) * near
    level_to(t, cabin, 0)
    clearing = (1 - smooth(12, 22, near_path(p, t.x, t.z, [(0, 14), (-4, 34)]))) * (t.side > 0) * near
    level_to(t, clearing * 0.85, 0)
    for box in ((-30, -3, -54, -36), (-28, -9, 14, 30), (11, 25, 34, 46)):    # garage, substation, camper
        level_to(t, p.inside(t.x, t.z, *box, 6) * near * smooth(5, 9, t.a), 0)
    d = near_path(p, t.x, t.z, plan.ROAD)
    level_to(t, (1 - smooth(5, 13, d)) * near * smooth(5, 9, t.a), 0)
    for path in plan.PATHS:
        k = near_path(p, t.x, t.z, path)
        level_to(t, (1 - smooth(1.5, 6, k)) * near * smooth(5, 9, t.a) * 0.8, 0)
        t.paint(PATH, (k < 1.3 + 0.5 * t.noise(5, 2, 8)) & (near > 0))
    t.paint(mix("oily_gravel 3, gravel 2, cracked_asphalt 2, dead_soil", scale=5), (yard > 0.9) & (t.noise(9, 2, 31) > -0.45), under="gravel")
    t.shoulder(0, (yard > 0.5) & (t.a < 14))


@zone.ground(2120, 2800, blend=22)
def military_land(t):
    t.hills(start=85, height=26, scale=75, reach=90, seed=11, octaves=3)
    t.h += 0.7 * t.noise(26, 2, 12) * smooth(6, 14, t.a)
    t.paint(MIL_GROUND, under="dirt")
    t.rock("grey", steep=1.4)
    t.set_biome("windswept_hills")
    t.craters(spacing=26, r=4.5, depth=2.2, share=0.55, seed=3, where=(t.s < 2250) & (t.a > 11) & (t.a < 90))
    t.craters(spacing=30, r=4.5, depth=2.0, share=0.5, seed=4, where=(t.s > 2566) & (t.s < 2626) & (t.a > 11))
    s0, s1, side0, side1 = plan.YARD_SPAN
    yard = t.level(0, s0, s1, side0, side1, soft=9)
    t.paint(MIL_YARD, yard & (t.s < 2430) & (t.a < 62) & (t.noise(14, 2, 14) > -0.62), under="gravel")
    t.paint(mix("oily_gravel 3, dead_soil 2, cracked_concrete, coarse_dirt", scale=5), yard & (t.s >= 2430) & (t.a < 30), under="gravel")
    t.shoulder(0, yard & (t.a < 12))
    ridge(t)


def ridge(t):
    """Behind the wall the line climbs a shoulder: a rocky crest on the left, on the right the ground falls away towards the valley."""
    k = smooth(2650, 2700, t.s)
    left = smooth(13, 55, t.side) * k
    t.h += left * (16 + 12 * t.noise(38, 3, 21, ridge=True)) + 2.0 * k * t.noise(12, 2, 22) * smooth(9, 20, t.side)
    fall = smooth(16, 62, -t.side + 7 * t.noise(24, 2, 23)) * smooth(2660, 2720, t.s)
    t.h -= fall * (24 + 5 * t.noise(30, 2, 24))
    t.paint(mix("dead_soil 3, coarse_dirt 2, gravel 2, stone", scale=7), k > 0.5, under="stone")
