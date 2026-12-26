"""s 6280 to 6500: the valley at sunrise, the last halt with the overlook, and Summit Relay with its one lit window."""
import numpy as np

from mapkit import B, mix
from . import zone
from .kit import noise2, rnd

PLANKS = "old_planks"
STOP = (6396, 6479)             # beside the standing train


@zone.part(6380, 6500)
def halt(b):
    """Level ground on both sides of the standing train: boards on the left, trodden gravel on the right; the overlook joins on at the front."""
    b.platform(STOP[0], STOP[1], 4.6, 9.4, mat=PLANKS, edge="spruce_planks")
    b.platform(STOP[0], STOP[1], -4.6, -8.4, mat=mix("gravel 4, coarse_dirt 2, grass_block 3", scale=5, grain=0.4), edge="gravel")
    # the overlook: a broad wooden deck at the edge, level with the boards
    f = b.frame(6486, 0, 0)
    f.fill(-8, 25, 5.6, 21, -1, 0, PLANKS)
    f.fill(-8, 25, 5.6, 21, -2, -1, "creosote_timber", lambda u, w, v: np.mod(w, 4) < 1)
    f.clear(-8, 25, 5.6, 21, 0, 9)
    for u in (-7, 0, 8, 16, 24):
        for w in (6, 13, 20):
            g = int(np.ravel(f.floor_at(u, w, -2))[0])
            f.line((u, w, min(g, -2) - 2), (u, w, -2), "creosote_timber")
    f.railing(-8, 25, 5.6, 21, 0, "+u+w", mat="spruce_fence")
    f.railing(12, 25, 5.6, 21, 0, "-w", mat="spruce_fence")
    f.prop("waiting_bench", 14, 18, 0, 180)
    f.prop("waiting_bench", 6, 18, 0, 180)
    for u, w in ((24, 6), (24, 20), (-7, 20), (12, 20)):
        f.set(u, w, 0, "spruce_fence")
        f.lamp(u, w, 1, "lantern", "floor")
    f.anchor("sunrise.overlook_view", 12, 12, 0, look="+u")
    f.anchor("sunrise.cam_ending", -30, 22, 8, look=8)
    # a small shelter for those who waited here
    h = b.frame(6424, 14, 0)
    h.fill(-6, 6, -5, 4, -3, 0, PLANKS)
    h.clear(-6, 6, -5, 4, 0, 7)
    h.cabin(-5, 4, -1, 4, h=3, porch="-w")


RELAY = (6470, 80)              # Summit Relay on the ridge above the halt


@zone.part(6440, 6500)
def summit_relay(b):
    """The house of the dispatcher, with the lit window, the radio console and the antenna. A path leads up from the overlook."""
    b.road([(6482, 17), (6488, 34), (6492, 52), (6486, 68), (6474, 72.5)], width=3, mat=mix("dirt_path 5, coarse_dirt, gravel", scale=4), line=None, shoulder=None, holes=0, smooth_over=9)
    f = b.frame(RELAY[0], RELAY[1], level=int(round(float(b.ground(6474, 71)))), turn="grid")      # cut into the slope, level with the end of the path
    f.fill(-13, 16, -9, 9, -9, 0, "cobblestone 3, stone_bricks 2, mossy_cobblestone")
    f.clear(-13, 16, -9, 9, 0, 16)
    f.fill(-13, 16, -9, 9, -1, 0, mix("grass_block 4, dirt_path, moss_block", scale=5))
    f.railing(-13, 16, -9, 9, 0, "-w-u", gaps=[(1, 6, -9, -7)], mat="spruce_fence")
    # the house: 11 x 8, stone below, timber above
    f.shell(-7, 4, -3, 5, -1, 4, "spruce_planks", floor="old_planks")
    f.fill(-7, 4, -3, 5, 0, 1, "stone_bricks", lambda u, w, v: (u < -6) | (u > 3) | (w < -2) | (w > 4))
    for u in (-7, 3):
        for w in (-3, 4):
            f.line((u, w, 0), (u, w, 3), "stripped_spruce_log")
    f.roof(-7, 4, -3, 5, 4, 4, "deepslate_tiles", ridge="u", overhang=1, gable="spruce_planks")
    f.fill(1, 2, -3, -2, 0, 2, 0)                                                    # open door towards the valley
    f.fill(-5, -2, -3, -2, 1, 3, "yellow_stained_glass_pane")                         # the lit window
    f.fill(-7, -6, 0, 2, 1, 3, "glass_pane")
    f.fill(3, 4, 0, 2, 1, 3, "glass_pane")
    f.lamp(-4, 0, 3, "lantern", "ceiling")
    f.lamp(-5, -2, 1, "lantern", "floor")
    f.lamp(1, 2, 3, "lantern", "ceiling")
    f.prop("radio_desk", -3, 3, 0, "-w", mode="on")
    f.anchor("sunrise.relay_console", -3, 1, 0, look="+w")
    f.prop("field_cot", -6, 3, 0, "+u", only_free=True)
    f.prop("metal_shelf", 1, 3, 0, "-w", only_free=True)
    f.set(2, 0, 0, "smoker"); f.set(2, 1, 0, "barrel")
    f.line((2, 0, 1), (2, 0, 9), "pipe_rusted")
    f.scenery("smokestack", 2, 0, 9)
    # the antenna
    for a, c in ((-1, -1), (-1, 1), (1, -1), (1, 1)):
        f.beam((11 + 2.4 * a, 2.4 * c, -2), (11 + 0.6 * a, 0.6 * c, 32), "i_beam_rusted")
    for v in range(4, 32, 5):
        z = 2.4 - 1.8 * v / 34
        for k in (-1, 1):
            f.line((11 - z, k * z, v), (11 + z, k * z, v), "truss", only="air")
            f.line((11 + k * z, -z, v), (11 + k * z, z, v), "truss", only="air")
    f.line((11, 0, 32), (11, 0, 41), "pipe_thin")
    f.fill(12, 13, -3, 3, 25, 31, "white_concrete", lambda u, w, v: np.hypot(w, v - 28) < 2.8)
    f.lamp(11, 0, 41, "warning_beacon_red", "floor", mode="on")


@zone.part(6284, 6500)
def growth(b):
    clear = lambda s, side, x, z: (np.abs(side) > 13 + 3 * noise2(x, z, 14, 4)) & ~((s > 6380) & (np.abs(side) < 40) & (side < 26)) & ~((s > 6446) & (s < 6500) & (side > 0) & (side < 96))
    b.forest(6284, 6500, 14, 190, {"pine": 6, "tall_pine": 4, "young_pine": 2, "birch": 1}, spacing=7, density=lambda s, side, x, z: np.clip((side - 26) / 60, 0.04, 0.95), where=clear)
    b.forest(6284, 6500, -190, -30, {"pine": 4, "birch": 3, "young_pine": 2, "tall_pine": 2, "oak": 1}, spacing=8, density=lambda s, side, x, z: np.clip(0.18 + 0.5 * noise2(x, z, 40, 6), 0.03, 0.8), where=clear)
    b.cover(6284, 6500, -120, 120, {"short_grass": 6, "poppy": 0.8, "cornflower": 1, "dandelion": 1, "oxeye_daisy": 1.2, "allium": 0.7, "azure_bluet": 0.6}, density=0.36, only="grass_block|moss")
    b.rocks(6300, 6500, -120, 150, spacing=22, size=(0.8, 2.6), mat="stone 3, andesite 3, mossy_cobblestone 2", density=0.5, where=lambda s, side, x, z: np.abs(side) > 24)
