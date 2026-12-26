"""The ground of chapter 8: snow meadows, a steep slope over the gallery, the frozen lake, the way down, and the coast with Haven Point.

The sea lies on the right and in front; its surface is SEA. Haven stands on the point: quays on the right, houses on two terraces on the left.
"""
import numpy as np

from mapkit import mix, track
from . import zone
from ..ch7.kit import along, between, smooth, steps

SEA = 60                                                    # world height of the sea
LAKE = int(np.floor(track.rail_y(7010))) - 2                # and of the lake
LEVEL = int(np.floor(track.rail_y(7600) + 0.45))             # the ground of Haven, level with the doors of the train
WALL = 7580                                                 # the sea wall
QUAY = -19.0                                                # edge of the quay inside the wall
GRASS = mix("grass_block 14, moss_block 2", scale=9, grain=0.25)
SAND = mix("sand 6, gravel 2, sandstone", scale=8, grain=0.3)
ROAD = [(7404, 92), (7424, 66), (7446, 46), (7472, 36), (7499, 34), (7513, 31), (7527, 24), (7542, 22), (7558, 21), (7571, 18)]   # from the hills behind the customs store to the gate
YARD = mix("dirt_path 5, coarse_dirt 3, grass_block 2", scale=12, grain=0.15)
PAVING = mix("stone_bricks 4, cobblestone 3, andesite 2, mossy_cobblestone", scale=5, grain=0.5)


def off_road(s, side, wide=9.0):
    """True where nothing stands on the road to the gate."""
    ok = np.ones(np.shape(s), bool)
    for (s0, w0), (s1, w1) in zip(ROAD, ROAD[1:]):
        t = np.clip(((s - s0) * (s1 - s0) + (side - w0) * (w1 - w0)) / ((s1 - s0) ** 2 + (w1 - w0) ** 2), 0, 1)
        ok &= np.hypot(s - s0 - t * (s1 - s0), side - w0 - t * (w1 - w0)) > wide
    return ok


@zone.ground(6650, 7760)
def land(t):
    s, side, a = t.s, t.side, t.a
    n70, n30, n10 = t.noise(70, 4, 111), t.noise(30, 3, 112), t.noise(10, 2, 113)
    left = side > 0
    rough = (1.4 * n30 + 0.5 * n10) * smooth(9, 26, a)

    # ---- the pass: open snow beside the line, white mountains beyond ----
    foot = np.where(left, along(s, (6650, 40), (6790, 34), (6822, 6.5), (6890, 6.5), (6930, 13), (7110, 15), (7180, 26), (7300, 60), (7420, 62)),
                    along(s, (6650, 40), (6790, 36), (6830, 200)))
    peak = np.where(left, along(s, (6650, 58), (6800, 80), (6900, 84), (7100, 60), (7250, 34), (7420, 26)), along(s, (6650, 58), (6800, 60), (6830, 60)))
    d = a - foot
    slope = peak * smooth(0, 125, d + 12 * n70 * smooth(0, 30, d)) * (1 + 0.3 * n70) + np.clip(d, 0, 14) * along(s, (6790, 0.05), (6822, 0.95), (6890, 0.95), (6930, 0.35), (7180, 0.12))
    h = -0.6 + rough + slope
    # below the gallery and along the lake the right side falls away
    drop = between(s, 6806, 7150, 26) * (~left)
    shore = LAKE - t.rail
    pool = smooth(6884, 6904, s + 9 * n30 + 5 * n10) * (1 - smooth(7126, 7150, s + 9 * n30))
    far = shore + 1.8 - 7.3 * pool + 78 * smooth(104, 190, a + 14 * n70) * (1 + 0.3 * n70)
    fall = np.where(s < 6902, 13, 8.5) + 2.0 * n30 + n10
    basin = -0.6 + (far + 0.6) * smooth(0, along(s, (6830, 30), (6905, 7), (7120, 7), (7150, 16)), a - fall)
    h = h + (basin - h) * drop

    # ---- the coast ----
    k = smooth(7170, 7290, s)
    base = LEVEL + 0.05 - t.rail                                                       # whole blocks at Haven
    h = h + (base + 0.6) * smooth(7400, 7440, s) * (1 - smooth(60, 90, side))
    flat = -0.6 + (base + 0.6) * smooth(7400, 7440, s)
    n = 5 * n30 + 2 * n10
    beach = flat - 3.4 * smooth(34, 52, -side + 0.5 * n) - 8 * smooth(50, 92, -side + n)
    coast = np.where(left, h, beach + 0.4 * n10 * smooth(9, 20, a))
    h = h + (coast - h) * k * (~left)

    # ---- Haven Point: quays on the right, two terraces on the left, the sea in front ----
    k = 34 * smooth(76, 104, side)                                                    # beyond the end of the wall the hills run on without a step
    inside = smooth(0, 1, (s - WALL - 4 + k) / (5 + 2 * k))
    town = base + np.where(side > 25.5, 4.0, 0) + np.where(side > 47.5, 3.0, 0) + 24 * smooth(66, 120, side + 7 * n30)
    port = np.where(side > QUAY, base, -12.0)
    h = h + (np.where(left, town, port) - h) * inside
    end = smooth(7711, 7717, s + np.where(side > 30, 9 * n30 - 0.05 * (side - 30), 0))
    h = h + (-13.0 + 1.5 * n30 - h) * end
    knoll = np.exp(-(((s - 7540) / 15) ** 2 + ((side - 40) / 15) ** 2) ** 2)            # the rock of the lighthouse
    h = h + (base + 1 - h) * knoll * (np.abs(side) > 12)
    t.h = h.astype(np.float32)

    # ---- surfaces ----
    snow = s < 7225 + 26 * n30 + 14 * n10 + 1.1 * np.maximum(h, 0)
    t.paint(GRASS, under="dirt")
    t.paint("snow_block", snow, under="dirt")
    t.paint(SAND, (~left) & (s > 7255 + 9 * n30) & (h < -1.4), under="sand")
    t.paint(YARD, (s > 7440 + 14 * n30) & (s < WALL + 4) & (side > -34 + 5 * n30) & (side < 30 + 5 * n30), under="gravel")
    t.paint(PAVING, (s > WALL - 2) & (s < 7718) & (side > QUAY - 1) & (side < 25.5) & (h > -3), under="stone_bricks")
    t.paint(PAVING, (s > WALL - 2) & (s < 7718) & (side > 25.5) & (side < 62) & (np.abs(np.mod(side - 25.5, 22) - 2.5) < 2.6), under="stone_bricks")
    t.rock("grey", steep=1.3)
    t.rock("grey", snow, steep=1.7)
    t.water(LAKE, (~left) & (s > 6850) & (s < 7170) & (h < shore - 0.2) & (a < 150))
    t.water(SEA, (s > 7190) & (h < -2) & ((~left) | (s > 7690)))
    t._open |= (h < -2.5) & (s > 7712)
    t.shoulder(1.0, between(s, 6800, 6900, 6) > 0.5)
    t.set_biome("snowy_plains", snow)
    t.set_biome("meadow", ~snow)
