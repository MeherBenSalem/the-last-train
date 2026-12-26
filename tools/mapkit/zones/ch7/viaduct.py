"""s 5500 to 5850: the stone viaduct with its neighbours. The line crosses the gorge between an old highway bridge on the left, where the Colossus runs,
and a dead twin of the viaduct on the right. Arches over the track fall when it passes (canyon.viaduct_collapse_zone)."""
import numpy as np

from mapkit import B, mix
from . import zone
from .kit import noise3, rnd
from .land import GORGE

G0, G1 = GORGE[0] - 6, GORGE[1] + 2
STONE = mix("stone_bricks 6, cracked_stone_bricks 3, mossy_stone_bricks, andesite 2, cobblestone", scale=5, grain=0.5)
DARK = mix("deepslate_bricks 4, cracked_deepslate_bricks 2, polished_deepslate, cobbled_deepslate", scale=5, grain=0.4)
CONCRETE = mix("dirty_concrete 5, cracked_concrete 3, dark_concrete 2, broken_concrete", scale=6, grain=0.4)
ROAD = mix("cracked_asphalt 9, dead_soil, oily_gravel", scale=5, grain=0.3)


def arcade(b, s0, s1, w0, w1, top, span, pier, mat, trim=None, batter=0.03, phase=0.0, depth=60):
    """A row of round arches on piers under a deck whose underside lies at `top` (blocks above the rail, negative), standing on the ground."""
    t, W = b.track(0), b.w
    mid, half = (w0 + w1) / 2, abs(w1 - w0) / 2
    c, s, side = t.cols(s0, s1, mid - half - 3, mid + half + 3)
    y = np.floor(W.rail[c] + top + 0.45).astype(int)
    p = np.abs(np.mod(s - s0 - phase, span) - span / 2)          # 0 in the middle of an arch, span / 2 in the middle of a pier
    r = (span - pier) / 2
    crown = r - np.sqrt(np.clip(r * r - np.minimum(p, r) ** 2, 0, None))
    o = np.abs(side - mid)
    for k in range(1, depth):
        wide = batter * k
        solid = np.where(p >= r - wide, True, k < 2 + crown) & (o < half + wide)
        m = solid & (y - k >= W.open_h[c] - 2)
        W.put_col(c[m], y[m] - k, mat)
        if trim is not None:                                     # a ring of dressed stone around the opening
            m = (p < r) & (np.abs(k - 2 - crown) < 1.0) & (o < half) & (o > half - 1.3) & (y - k >= W.open_h[c] - 2)
            W.put_col(c[m], y[m] - k, trim)


def deck(b, s0, s1, w0, w1, dy, top, under, thick=2, ragged=0.0, seed=0):
    """A flat deck that follows the curve; people and giants walk at about dy. ragged: how far its edges are bitten off."""
    t, W = b.track(dy), b.w
    c, s, side = t.cols(s0, s1, w0, w1)
    y = t.base(c)
    edge = np.minimum(side - w0, w1 - side)
    if ragged:
        n = noise3(W.x[c], 0 * s, W.z[c], 9, seed) * 0.7 + noise3(W.x[c], 0 * s, W.z[c], 3.5, seed + 1) * 0.5
        keep = edge > ragged * np.clip(n * 1.8, 0, 1)
        c, y, edge = c[keep], y[keep], edge[keep]
    for k in range(1, thick + 1):
        m = edge >= (k - 1) * 0.6
        W.put_col(c[m], y[m] - k, top if k == 1 else under)
    return t


@zone.part(5536, 5772)
def crossing(b):
    # the main viaduct: narrow, tall, stone
    b.bridge(G0, G1, kind="deck", piers=False, deck=STONE, width=7, rail=False)
    arcade(b, G0 + 2, G1 - 2, -7, 7, -3.4, 30, 6, STONE, "polished_andesite")
    parapet(b, G0 - 1, G1 + 1)
    # left: the highway bridge, the lane of the Colossus
    deck(b, G0 - 2, G1 + 2, 9.4, 33, -1, ROAD, CONCRETE, 3, 3.0, 11)
    # right: the dead twin of the viaduct. Between it and the train the gorge lies open; it only comes close where the Colossus may still be on this side
    top = mix("gravel 6, dead_soil 2, coarse_dirt, mossy_cobblestone", scale=9, grain=0.3)
    deck(b, G0 - 2, G1 + 2, -34, -20, -1, top, STONE, 3, 0.7, 12)
    arcade(b, G0, G1, -33.5, -20.5, -4, 24, 5, STONE, "polished_andesite", phase=6)
    t = b.track(-1)
    c, s, side = t.cols(G0 - 2, G0 + 40, -21, -8.5)
    y = t.base(c)
    m = side < -8.5 - 12 * np.clip((s - G0 - 14 + 3 * noise3(b.w.x[c], 0 * s, b.w.z[c], 5, 13)) / 22, 0, 1) ** 0.8
    for k in range(1, 30):
        n = m & (y - k >= b.w.open_h[c] - 1) & (s < G0 + 40 - 1.5 * k)
        b.w.put_col(c[n], y[n] - k, top if k == 1 else STONE)


def parapet(b, s0, s1, side=6.55):
    """Low stone walls on the edges of the line, with missing pieces."""
    t, W = b.track(0), b.w
    c, s, d = t.cols(s0, s1, -side - 0.75, side + 0.75)
    a = np.abs(d)
    n = noise3(W.x[c], 0 * s, W.z[c], 7, 21)
    y = t.base(c)
    m = (a > side - 0.75) & (n < 0.42)
    W.put_col(c[m], y[m], "stone_bricks")
    m &= n < 0.2
    W.put_col(c[m], y[m] + 1, B("stone_brick_slab"))
    m = (a > side - 0.75) & (np.mod(s, 12) < 1.3)
    for k in (0, 1):
        W.put_col(c[m], y[m] + k, "polished_andesite")


@zone.part(5536, 5772)
def highway_piers(b):
    t = b.track(-1)
    for s in np.arange(G0 + 20, G1 - 8, 34):
        f = b.track(0).sub(s, 21, 0)
        g = min(b.ground(s, 16), b.ground(s, 27)) - f.y - 2
        f.box(-2, 2, -3.5, 3.5, g, -7, CONCRETE)                    # column
        f.fill(-2.4, 2.4, -11, 11, -8, -3, CONCRETE, lambda u, w, v: np.abs(w) < 4 + (v + 8) * 1.6)     # hammer head
        f.box(-3.5, 3.5, -5, 5, g, g + 5, CONCRETE)
    for w in (12, 21, 30):                                          # girders
        t.box(G0 - 2, G1 + 2, w - 0.7, w + 0.7, -5, -3, "rusted_panel", only="air")


# ---- what stands over the line and falls ----

ARCHES = (5577, 5652, 5722)


@zone.part(5560, 5740)
def arches(b):
    """Three heavy stone arches on the edges of the viaduct. They fall behind the train (canyon.viaduct_collapse_zone)."""
    for i, s in enumerate(ARCHES):
        f = b.frame(s, 0, 0)

        def body(u, w, v, i=i):
            a = np.abs(w)
            n = noise3(u + s, v, w, 3.5, 30 + i) * 0.7
            hole = np.where(v < 9, a < 6.4, np.hypot(w, (v - 9) * 1.25) < 6.6)
            out = np.where(v < 12, a < 9.6, np.hypot(w, (v - 12) * 1.25) < 9.8 + n)
            return out & ~hole & (np.abs(u) < 3.0 - 0.05 * np.maximum(v, 0))
        f.fill(-3, 3, -11, 11, 0, 21, STONE, body)
        f.fill(-3, 3, -11, 11, -12, 0, STONE, lambda u, w, v: (np.abs(w) > 5.6) & (np.abs(w) < 9.6 + (v + 1) * 0.42))       # corbels on the sides of the viaduct
        f.fill(-3.6, 3.6, -11, 11, 11, 12, "polished_andesite", lambda u, w, v: (np.abs(w) > 7.4) & (np.abs(w) < 10.4))
        for u, look in ((-3.4, "-u"), (3.4, "+u")):
            f.lamp(u, 8, 6, "emergency_lamp_red", "wall", look)
            f.lamp(u, -8, 6, "emergency_lamp_red", "wall", look)


@zone.part(5540, 5560)
def signal_arch(b):
    """Steel signal bridge at the start of the viaduct, where the Colossus has leaped across the line."""
    f = b.frame(5552, 0, 0)
    f.fill(-1.5, 1.5, -9.5, 9.5, -2, 13, "rusted_panel 4, dark_steel 2, i_beam_rusted", lambda u, w, v: (np.abs(w) > 6.8) & ((np.mod(v, 3) < 1) | (np.abs(w) > 8.6) | (np.abs(w) < 7.8)) | (v > 10) & ((v > 12) | (v < 11) | (np.mod(w, 3) < 1)))
    f.fill(-1.5, 1.5, -9.5, 9.5, -8, -2, STONE, lambda u, w, v: (np.abs(w) > 5.6) & (np.abs(w) < 9.6 + (v + 2) * 0.5))
    for w in (-4, 4):
        f.lamp(-2, w, 10, "emergency_lamp_red", "wall", "-u")
        f.lamp(-2, w, 12, "warning_beacon_spin", "wall", "-u")
