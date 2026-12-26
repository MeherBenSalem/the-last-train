"""s 6500 to 7300: the bridge over the river bend, the snow meadows, the avalanche gallery, the frozen lake and the way down."""
import numpy as np

from mapkit import B, mix
from . import zone
from .land import LAKE, off_road
from ..ch7.kit import noise2, noise3, rnd

STONE = mix("stone_bricks 6, cracked_stone_bricks 2, mossy_stone_bricks, andesite 2", scale=5, grain=0.5)
CONCRETE = mix("dirty_concrete 6, cracked_concrete 2, dark_concrete", scale=6, grain=0.4)
GALLERY = (6816, 6892)


@zone.part(6500, 6620)
def river_bridge(b):
    b.bridge(6506, 6614, width=7, kind="steel", pier_every=36, deck=STONE)
    b.track(0).sub(6530, 0, 0).anchor("pass.start_cp", 0, 0, 0)


@zone.part(6806, 6902)
def gallery(b):
    """The avalanche gallery: a concrete roof against the slope, open on the right towards the valley. A hole in the roof at s 6860."""
    s0, s1 = GALLERY
    f = b.frame((s0 + s1) / 2, 0, 0)
    n = (s1 - s0) / 2
    hole = lambda u, w, more=0.0: (np.abs(u - 6) < 4 + more + 0.9 * noise2(u, w, 3, 21)) & (np.abs(w) < 3.2 + more + 0.7 * noise2(u, w, 3, 22))
    f.fill(-n, n, 6.6, 9.5, -3, 12, CONCRETE)                                        # wall against the mountain
    f.clear(-n, n, -8, 6.6, 0, 9)
    f.fill(-n, n, -9.5, 9.5, 9, 11, CONCRETE, lambda u, w, v: ~hole(u, w))
    f.fill(-n - .5, n + .5, -10, -8.5, 9, 12, "dark_concrete")
    for u in np.arange(-n + 1.5, n, 7.3):                                             # columns on the open side
        f.fill(u - 1.1, u + 1.1, -8.8, -6.8, -9, 9, CONCRETE)
        f.fill(u - 1.1, u + 1.1, -6.8, -5.2, 8, 9, CONCRETE)
        f.fill(u - .8, u + .8, 5.6, 6.7, 0, 9, "dark_concrete")
    f.fill(-n, n, -9.5, 13, 11, 12.2, "snow_block", lambda u, w, v: ~hole(u, w, 0.8) & (np.hypot(u - 6, w - 4.5) > 2.2) & (noise2(u, w, 6, 3) + 0.05 * w > -0.35), only="air")
    for u in np.arange(-n + 6, n, 14.6):
        f.lamp(u, 5.4, 6, "emergency_lamp_flicker", "wall", "-w", mode="on")
    for e, look in ((-n, "-u"), (n, "+u")):                                           # head walls
        f.fill(e - 1, e + 1, -11, 13, -2, 14, STONE, lambda u, w, v: ~((np.abs(w) < 6.6) & (v < 9)) & (v < 13.5) & ~((w < -8.8) & (v < 7)))
    f.sign(-n - 2, 8, 3, ["AVALANCHE", "GALLERY", "NO STOPPING"], "-u")
    f.anchor("pass.gallery_drop", 6, 4.5, 11)


@zone.part(6620, 6806)
def meadow(b):
    """Open snow for the chase, with a line of poles, snow fences and a small stone refuge."""
    for name, side in (("pass.spawn_ridge_left", 22), ("pass.spawn_ridge_right", -22)):
        b.frame(6640 if side > 0 else 6760, side, "ground").anchor(name, 0, 0, 0, look="-w" if side > 0 else "+w")
    b.poles(6622, 6804, 9.5, every=24, h=8, broken=0.1, sag=1.5)
    for s in (6655, 6690, 6732, 6771):
        f = b.frame(s, -34 + 3 * np.sin(s), "ground", turn=6 * np.sin(s * 3))
        for u in range(-7, 8, 2):
            f.line((u, 0, -1), (u, 0, 2), "spruce_fence")
        f.fill(-7, 8, 0, 1, 1, 2, "old_planks")
    f = b.frame(6716, 39, "ground", turn=-12)
    f.fill(-6, 6, -5, 6, -4, 0, "cobblestone")
    f.clear(-6, 6, -5, 6, 0, 8)
    f.cabin(-4, 4, -1, 5, h=3, porch="-w", wood="spruce_planks", roof="old_planks")


@zone.part(6890, 7170)
def lake(b):
    """Ice with drifts of snow; a boat frozen in, a jetty and a fisher's hut on the shore."""
    W = b.w
    c = W.columns(6885, 7170, -150, -5)
    from mapkit.states import PARSED
    water = np.array([p[0].endswith(":water") for p in PARSED])
    ice = mix("ice 3, packed_ice 4, blue_ice", scale=13, grain=0.15)
    for y in range(LAKE - 3, LAKE + 2):
        q = np.full(len(c), y)
        m = water[W.vox[W.at(c, q)]] & (W.vox[W.at(c, q + 1)] == 0)
        W.put_col(c[m], q[m], ice)
        drift = m & (noise2(W.x[c], W.z[c], 15, 5) + 0.4 * noise2(W.x[c], W.z[c], 5, 6) > 0.18)
        W.put_col(c[drift], q[drift], "snow_block")
        thin = m & ~drift & (rnd(W.x[c], 1, W.z[c], 9) < 0.12)
        W.put_col(c[thin], q[thin] + 1, B("snow", layers=1))
    f = b.frame(6978, -24, level=LAKE + 1, turn=35)                                   # the boat
    f.fill(-5, 6, -2, 2, 0, 2, "old_planks", lambda u, w, v: (np.abs(w) < 2 * np.sqrt(np.clip(1 - ((u - .5) / 5.6) ** 2, 0, 1)) + .1) & ((v < 1) | (np.abs(w) > 1.1 - .12 * np.abs(u)) ))
    f.line((1, 0, 1), (1, 0, 8), "stripped_spruce_log")
    f.line((-3, 0, 3), (4, 0, 3), "spruce_fence")
    f = b.frame(7044, -9, level=LAKE + 1)                                             # jetty and hut
    f.fill(-1.5, 1.5, -14, 1, 1, 2, "old_planks")
    for w in (-13, -9, -5, -1):
        for u in (-1.4, 1):
            f.line((u, w, -4), (u, w, 2), "spruce_log")
    f.lamp(1, -13, 3, "lantern", "floor")
    f.line((1, -13, 2), (1, -13, 2), "spruce_fence")
    g = b.frame(7010, -30, level=LAKE + 1)
    g.anchor("pass.lake_stalker", 0, 0, 0, look="+w")
    g = b.frame(6950, 17, "ground")
    g.anchor("pass.cam_snow", 0, 0, 6, look=118)


@zone.part(6500, 7440)
def growth(b):
    off = lambda s, side, x, z: (np.abs(side) > 15) & ~((s > 6925) & (s < 6975) & (side > 0) & (side < 30)) & ~((s > 6620) & (s < 6810) & (np.abs(side) < 46)) & ~((s > 6800) & (s < 6905) & (side < 40) & (side > -14)) & off_road(s, side)
    b.forest(6500, 6640, 20, 190, {"pine": 6, "tall_pine": 4, "young_pine": 2, "birch": 1}, spacing=8, density=lambda s, side, x, z: np.clip((side - 26) / 60, 0.04, 0.8), where=off)
    b.forest(6500, 6640, -190, -24, {"pine": 4, "birch": 3, "young_pine": 2, "tall_pine": 2}, spacing=9, density=lambda s, side, x, z: np.clip(0.2 + 0.5 * noise2(x, z, 40, 6), 0.03, 0.7), where=off)
    b.forest(6640, 7240, 15, 190, {"pine": 5, "tall_pine": 5, "young_pine": 3, "dead_pine": 1}, spacing=8, density=lambda s, side, x, z: np.clip(0.5 + 0.7 * noise2(x, z, 45, 7) - np.maximum(side - 110, 0) / 60, 0.0, 0.85), where=off)
    b.forest(6640, 7200, -190, -15, {"pine": 5, "tall_pine": 4, "young_pine": 3}, spacing=9, density=lambda s, side, x, z: np.clip(0.4 + 0.7 * noise2(x, z, 45, 8), 0.0, 0.7), where=off)
    b.forest(7220, 7440, 22, 190, {"pine": 3, "oak": 2, "birch": 3, "bush": 2}, spacing=10, density=lambda s, side, x, z: np.clip(0.25 + 0.6 * noise2(x, z, 40, 9), 0.0, 0.6), where=off)
    b.cover(6500, 6620, -110, 110, {"short_grass": 6, "poppy": 0.6, "cornflower": 1, "dandelion": 1, "oxeye_daisy": 1.2, "allium": 0.6}, density=0.34, only="grass_block|moss")
    b.cover(7220, 7470, -44, 120, {"short_grass": 7, "tall_grass": 0.6, "dandelion": 0.6, "oxeye_daisy": 0.8, "pink_tulip": 0.3}, density=0.34, only="grass_block|moss")
    b.rocks(6625, 7440, -110, 130, spacing=22, size=(0.9, 3.2), mat="stone 3, andesite 3, tuff", density=0.5, where=lambda s, side, x, z: off(s, side, x, z) & ~((s > 6880) & (s < 7160) & (side < 0)))
    # snow on the trees and rocks of the pass
    W = b.w
    c = W.columns(6625, 7215, -190, 190)
    if not len(c):
        return
    top = np.full(len(c), -1)
    for y in range(int(W.y_full[c].min()), 200):
        q = np.full(len(c), y)
        m = (W.vox[W.at(c, q)] != 0)
        top[m] = y
    m = (top > W.y_full[c] + 1) & (np.abs(W.side[c]) > 12) & (rnd(W.x[c], 2, W.z[c], 4) < 0.85) & ~((W.s[c] > 6800) & (W.s[c] < 6905) & (np.abs(W.side[c]) < 16))
    from mapkit.states import PARSED
    leaf = np.array([("leaves" in p[0]) for p in PARSED])
    m &= leaf[W.vox[W.at(c, np.maximum(top, 1))]]
    W.put_col(c[m], top[m] + 1, B("snow", layers=2))
