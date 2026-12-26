"""The lighthouse at s 7540: a round tower with stairs two wide along its inner walls. The lamp room looks over the siege and, from the quay, stands
above the sea wall; its lamps start dark."""
import numpy as np

from mapkit import B, mix
from . import zone
from .land import LEVEL

WHITE = mix("white_concrete 8, quartz_bricks, smooth_quartz", scale=5, grain=0.3)
FLOOR = 24


@zone.part(7515, 7565)
def lighthouse(b):
    f = b.frame(7540, 40, level=LEVEL + 1, turn="grid")
    f.fill(-11, 11, -11, 11, -9, 0, "stone 3, cobblestone 2, andesite 2, mossy_cobblestone", lambda u, w, v: np.hypot(u, w) < 10.4 - 0.2 * v)
    f.clear(-11, 11, -11, 11, 0, FLOOR + 16)
    r = lambda v: 8.8 - 0.115 * v
    f.fill(-10, 10, -10, 10, 0, FLOOR, WHITE, lambda u, w, v: (np.hypot(u, w) < r(v)) & ~((np.abs(u) < 4) & (np.abs(w) < 4)))
    for v0, v1 in ((4, 9), (14, 19)):                                                       # red bands
        f.fill(-9, 9, -9, 9, v0, v1, "red_concrete", lambda u, w, v: (np.hypot(u, w) < r(v)) & (np.hypot(u, w) > r(v) - 1.5), only="concrete|quartz")
    f.fill(-10, 10, -10, 10, 0, 1, "stone_bricks", lambda u, w, v: (np.hypot(u, w) < 9.4) & ~((np.abs(u) < 4) & (np.abs(w) < 4)))
    f.fill(-4, 4, -4, 4, -1, 0, "stone_bricks")
    f.fill(-2, 2, -2, 2, 0, FLOOR - 1, WHITE)                                               # the core: nobody falls down the shaft
    # stairs: six flights of four steps with a landing in every corner
    M = "stone_bricks"
    f.stairs(-2, -4, 0, 4, 2, "+u", M)
    f.fill(2, 4, -4, -2, 0, 4, M)
    f.stairs(3, -2, 4, 4, 2, "+w", M)
    f.fill(2, 4, -2, 2, 0, 4, M); f.fill(2, 4, 2, 4, 0, 8, M)
    f.stairs(1, 3, 8, 4, 2, "-u", M)
    f.fill(-2, 2, 2, 4, 6, 8, M); f.fill(-4, -2, 2, 4, 10, 12, M)
    f.stairs(-4, 1, 12, 4, 2, "-w", M)
    f.fill(-4, -2, -2, 2, 10, 12, M)
    f.fill(-4, -2, -4, -2, 14, 16, M); f.fill(-2, 2, -4, -2, 14, 16, M)
    f.stairs(-2, -4, 16, 4, 2, "+u", M)
    f.fill(2, 4, -4, -2, 18, 20, M); f.fill(2, 4, -2, 2, 18, 20, M)
    f.stairs(3, -2, 20, 4, 2, "+w", M)
    # floor of the lamp room, open over the last flight
    R = 8.4
    f.fill(-9, 9, -9, 9, FLOOR - 1, FLOOR, "polished_andesite", lambda u, w, v: (np.hypot(u, w) < R) & ~((u > 2) & (u < 4) & (w > -3) & (w < 2)))
    f.clear(-9, 9, -9, 9, FLOOR, FLOOR + 5)
    f.fill(-8, 8, -8, 8, FLOOR, FLOOR + 4, "glass", lambda u, w, v: (np.hypot(u, w) < 5.9) & (np.hypot(u, w) > 4.9))
    for k in range(8):                                                                      # frame of the lantern
        a = np.pi * (k + 0.5) / 4
        f.line((5.0 * np.cos(a), 5.0 * np.sin(a), FLOOR), (5.0 * np.cos(a), 5.0 * np.sin(a), FLOOR + 3), "dark_steel")
    f.fill(-1, 1, -6, -4, FLOOR, FLOOR + 3, 0)                                               # out to the gallery, towards the train
    f.fill(-9, 9, -9, 9, FLOOR, FLOOR + 1, "nether_brick_fence", lambda u, w, v: (np.hypot(u, w) < R) & (np.hypot(np.abs(u) + 1, np.abs(w) + 1) >= R))
    for u, w in ((1, -3), (1, -2), (1, -1), (1, -4), (2, -4), (3, -4)):                     # rail round the opening of the stairs
        f.set(u, w, FLOOR, "spruce_fence")
    f.fill(-8, 8, -8, 8, FLOOR + 4, FLOOR + 5, "dark_steel", lambda u, w, v: np.hypot(u, w) < 6.6)
    f.cone(0, 0, 6.2, 0.6, FLOOR + 5, FLOOR + 11, "red_concrete")
    f.line((0, 0, FLOOR + 11), (0, 0, FLOOR + 15), "pipe_thin")
    # the lamp: a drum of floodlights, all dark
    f.fill(-1, 1, 0, 2, FLOOR, FLOOR + 1, "dark_steel")
    for u, w, look in ((-2, 0, "-u"), (1, 1, "+u"), (0, -1, "-w"), (-1, 2, "+w")):
        f.lamp(u, w, FLOOR + 1, "flood_light", "wall", look, mode="off")
    f.fill(-1, 1, 0, 2, FLOOR + 1, FLOOR + 3, "yellow_stained_glass")
    f.lamp(-1, 0, FLOOR + 3, "warning_beacon_spin", "floor", mode="off")
    f.anchor("haven.lighthouse_lamp", 0, -2, FLOOR, look="+w")
    for v, u, w, look in ((3, -4, -4, "+u"), (7, 3, -4, "-u"), (11, 3, 3, "-u"), (15, -4, 3, "+u"), (19, -4, -4, "+u"), (22, 3, -4, "+w")):
        f.lamp(u, w, v, "emergency_lamp_flicker", "wall", look, mode="on")
    # door towards the train and the path down
    f.fill(-4, -2, -10, -4, 0, 3, 0)
    f.fill(-4, -2, -11, -4, -1, 0, "stone_bricks")
    for k in range(2):
        f.fill(-5, -1, -12 - k, -11 - k, -4, -1, "stone_bricks")
    f.lamp(-5, -9, 3, "emergency_lamp_flicker", "wall", "-w", mode="off")
    f.sign(-1, -8, 2, ["HAVEN LIGHT", "SINCE 1887"], "-w")
    b.frame(7499, 63, "ground").anchor("haven.cam_lighthouse", 0, 0, 17, look=32)
