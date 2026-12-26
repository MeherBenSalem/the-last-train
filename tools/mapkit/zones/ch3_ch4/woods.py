"""Chapter 3 beside the fuel station: gate, clearing, hollow, mast, infection, ravine, and all trees."""
from .base import *
from . import plan


def forest_room(s, side, x, z):
    """0..1: how much forest there may be. Keeps paths, clearings and buildings open."""
    p = plan.STATION
    m = np.ones(np.shape(s))
    near = (s > 1600) & (s < 1850)
    if near.any():
        u, w = p.uw(x, z)
        k = near_path(p, x, z, plan.ROAD)
        q = np.minimum.reduce([near_path(p, x, z, r) for r in plan.PATHS])
        open_ = (k < 6) | (q < 2.6)
        open_ |= (u > 2) & (u < 58) & (w > -38) & (w < -4) & (side < 0)
        open_ |= (u > -55) & (u < -40) & (w > -2) & (w < 14)
        open_ |= np.hypot(u + 2, (w - 32)) < 14
        open_ |= np.hypot(u + 56, w - 15) < 9                          # no branches in the lookout
        open_ |= np.hypot(u + 18, w - 48) < 3                          # a gap where the ambush steps out
        open_ |= np.hypot(u + 9, w + 64) < 3
        open_ |= (u > -30) & (u < -3) & (w > -54) & (w < -36)          # garage
        open_ |= (u > -28) & (u < -9) & (w > 13) & (w < 30)            # substation
        open_ |= (u > 11) & (u < 25) & (w > 34) & (w < 46)             # camper
        m = np.where(near & open_, 0, m)
    for a, side0, r in ((1380, 14, 4), (1540, -14, 4), (1410, 6, 6)):     # gaps where the Stalker stands, and the headlight camera
        m = np.where(np.hypot(s - a, side - side0) < r, 0, m)
    m = np.where((s > 1296) & (s < 1344) & (side > 0) & (side < 36), 0, m)  # felled
    m = np.where((s > 1438) & (s < 1476) & (side > 0) & (side < 40), 0, m)  # too quiet
    m = np.where((s > 1534) & (s < 1554) & (np.abs(side) < 38), 0, m)       # the mast came down here
    m = np.where((s > 1255) & (s < 1270) & (np.abs(side) < 16), 0, m)       # timber gate
    m = np.where((s > 1874) & (s < 1892) & (np.abs(side) < 18), 0, m)       # the heart
    m = np.where((s > 1985) & (s < 2035), 0, m)                             # the bottom of the ravine
    return m


@zone.part(1250, 1345)
def timber_gate(b):
    t = b.track(0)
    for g in (1, -1):
        for w in (6.5, 10.5):
            t.box(1262, 1264, *sorted((g * w, g * (w + 1.5))), -3, 12, "creosote_timber")
        t.line((1262, g * 7, 5), (1262, g * 11, 9), "creosote_timber")
    t.box(1262, 1264, -13, 13, 10, 11, "creosote_timber")
    t.box(1262, 1264, -13, 13, 12, 13, "creosote_timber")
    t.box(1262.5, 1263.5, -5, 5, 11, 12, "old_planks")
    t.sign(1261, 0, 11, ["TIMBER", "SECTOR 4", "", ""], "-u", color="white", glow=True)
    t.lamp(1262, 7, 9, "lantern", "ceiling")
    t.lamp(1262, -7, 9, "lantern", "ceiling")
    t.overgrow(1260, 1266, -14, 14, 0, 14, "dead", 0.3)
    for i, s in enumerate((1306, 1318, 1330)):                            # log piles in the felled clearing
        f = b.frame(s, 17 + (i % 2) * 5, 0, turn="grid")
        for row in range(3):
            f.box(-4, 4, -3 + row, 3 - row, row, row + 1, B("spruce_log", axis="x"))
    f = b.frame(1322, 11, 0)
    f.prop("wrecked_truck", 0, 0, 0, 20)
    f.lamp(5, 2, 0, "work_light", look="-w", mode="fault")


@zone.part(1500, 1580)
def fallen_mast(b):
    """A radio mast that fell across the line and hangs in the slope on the other side, its beacon still alive."""
    t = b.track(0)
    t.box(1541, 1547, 26, 32, -2, 2, "cracked_concrete")
    t.truss((1544, 29, 2), (1544, -26, 21), height=2)
    t.post(1544, -25, 20, "ground", "i_beam_rusted")
    t.post(1544, -17, 17, "ground", "i_beam_rusted")
    t.scenery("beacon", 1544, -25, 24, color="#ff2a1c", scale=1.6)
    f = b.frame(1538, 24, 0, turn="grid")
    f.shed(-2, 3, 4, 9, h=4, open_side="-w")
    f.lamp(0, 6, 3, "emergency_lamp_flicker", "ceiling")


@zone.part(1840, 1940)
def heart(b):
    """Where the infection is thickest: ribs of flesh over the whole line, tendrils hanging down at the edge of the light."""
    t = b.track(0)
    for s, h, w in ((1868, 14, 11), (1882, 17, 13), (1896, 14, 11)):
        pts = [(s, w * np.cos(q), h * np.sin(q) - 2 * (np.sin(q) < 0.2)) for q in np.linspace(0, np.pi, 13)]
        for p, q in zip(pts, pts[1:]):
            t.beam_round(p, q, 1.3, "infected_flesh")
    for g in (1, -1):
        t.ball(1882, g * 15, 2, 5, "infected_flesh", rough=0.5)
        t.lamp(1882, g * 9.6, 0, "emergency_lamp_red", "floor", mode="fault")
    t.overgrow(1850, 1915, -24, 24, -3, 20, "infected", 0.5)


@zone.part(1950, 2075)
def ravine(b):
    b.bridge(1958, 2062, kind="timber", pier_every=12)


@zone.part(1170, 2120, order=20)
def forest(b):
    def density(s, side, x, z):
        a = np.abs(side)
        thin = np.where(a < 9, 0, np.interp(a, [9, 11, 16, 60, 110, 200], [0.6, 0.8, 1, 1, 0.6, 0.35]))
        return forest_room(s, side, x, z) * thin * (0.72 + 0.4 * noise2(x, z, 24, 4))
    b.forest(1170, 2140, -190, 190, {"tall_pine": 5, "pine": 4, "dead_pine": 4, "snag": 1, "young_pine": 1, "stump": 0.6}, spacing=4, density=density)
    b.forest(1170, 2140, -90, 90, {"log": 1}, spacing=17, seed=5, density=lambda s, side, x, z: forest_room(s, side, x, z) * (np.abs(side) > 20))
    b.cover(1170, 2140, -110, 110, {"fern": 4, "short_grass": 2, "large_fern": 2, "dead_bush": 1, "brown_mushroom": 0.3, "dry_weeds": 1}, density=0.24, only="podzol|dirt|soil|moss|mud")
