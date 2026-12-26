"""The gorge bridge, s 4140 to 4360, and the canyon under it.

What falls and what stays (agreement of docs/MAP.md section 10; world heights, the rail top is at y 74 all along):

    span 1   s 4140 to 4195      A span is every block with abs(side) < 6.6 and dy -4.4 to +1.6 in its stretch:
    span 2   s 4195 to 4250          y 74      railing on both edges
    span 3   s 4250 to 4305          y 73      ballast (abs(side) < 4.4) and steel_grating (the walkways)
    span 4   s 4305 to 4360          y 71, 72  ballast, dark_concrete outside of it
                                     y 70      dark_concrete, the underside of the deck
    stays    piers at s 4195, 4250 and 4305 with their bearings (y 69 and lower), abutments at both ends (y 69 and lower, and outside of s 4140 to 4360)
    free     abs(side) 6.6 to 8.6 from y 69 up to y 83: the trusses, which the train's team draws

The anchor valley.bridge_zone is set to exactly that box, because the collapse takes everything inside the box: with the planned box (20 wide, 24 high)
the heads of the piers and the rock beside the abutments would fall too.
"""
from .base import *

SPANS = [(4140, 4195), (4195, 4250), (4250, 4305), (4305, 4360)]


def pier(b, s):
    """A tall concrete pier: two battered shafts, cross walls, a cap that carries both trusses, scars and marks of the flood."""
    lo = int(min(b.ground(s, w) for w in (-9, 0, 9))) - 4
    f = b.frame(s, 0, level=lo)
    h = 69 - lo                                                       # the top of the cap lies at y 69: 5 below the rail
    conc = mix("dark_concrete 5, dirty_concrete 3, cracked_concrete 2", scale=6, grain=0.25)
    f.fill(-6, 6, -13, 13, 0, 8, conc, lambda u, w, v: (np.abs(u) < 5.4 - v * 0.2) & (np.abs(w) < 12.4 - v * 0.2))
    f.fill(-6, 6, -13, 13, 6, h - 3, conc, lambda u, w, v: (np.abs(np.abs(w) - (6.6 + (h - v) * 0.055)) < 2.2 + (h - v) * 0.02) & (np.abs(u) < 2.2 + (h - v) * 0.045))
    for k in range(10, h - 6, 10):
        f.fill(-1.6, 1.6, -7, 7, k, k + 2, conc)
    f.fill(-1.2, 1.2, -6, 6, 6, h - 3, conc, lambda u, w, v: np.mod(v, 10) > 7.6 - 0)
    f.fill(-3.4, 3.4, -9.4, 9.4, h - 3, h, "dirty_concrete")
    f.fill(-3.8, 3.8, -9.8, 9.8, h - 4, h - 3, "dark_concrete")
    for w in (-3.5, 0, 3.5):                                          # bearings below the deck
        f.fill(-1.4, 1.4, w - 1, w + 1, h, h + 1, "dark_steel")
    f.wear(-6, 6, -13, 13, 0, h - 4, 0.35, scale=7)
    f.stain(-6, 6, -13, 13, 4, h - 4, "rust_stain", 0.10, "walls"), f.stain(-6, 6, -13, 13, 0, 9, "moss", 0.3, "walls", seed=2)


@zone.part(4128, 4372)
def bridge(b):
    b.bridge(4140, 4360, kind="deck", pier_every=55, piers=False, abutments=False)
    for s, _ in SPANS[1:]:
        pier(b, s)
    # abutments: a wall into the rock, wing walls, a bearing shelf for the ends of the trusses
    conc = mix("dark_concrete 4, dirty_concrete 4, cracked_concrete 2", scale=6, grain=0.25)
    for s, d in ((4140, 1), (4360, -1)):
        f = b.frame(s, 0, 0, turn=0 if d > 0 else 180)
        f.fill(-9, 0, -11, 11, -4, -1, conc, lambda u, w, v: np.abs(w) > 4.6)
        f.fill(-9, 0.2, -11, 11, -14, -4, conc)
        f.fill(0, 4.4, -11, 11, -30, -5, conc, lambda u, w, v: v < -5 - np.maximum(0, np.abs(w) - 9.4) * 1.5)
        f.fill(0, 5.6, -11, 11, -34, -12, conc)
        f.fill(-9, 0, -11, 11, -1, 0, "cracked_concrete", lambda u, w, v: np.abs(w) > 5.4)
        for w in (-10.5, 10.5):
            f.box(-8, 0, w - .7, w + .7, 0, 1, "dirty_concrete")
        for w in (-9, 9):                                             # towers with the warning lights
            f.box(-2.6, 0, w - 1.3, w + 1.3, 0, 7, "dark_concrete"), f.box(-3, .4, w - 1.7, w + 1.7, 7, 8, "dirty_concrete")
            f.box(-2.7, 0.1, w - 1.4, w + 1.4, 1, 2, "hazard_panel")
            f.lamp(-1.4, w, 8, "warning_beacon_red", "floor"), f.lamp(-3.6, w, 5, "flood_light", look="-u")
            f.scenery("beacon", -1.4, w, 9, color="#ff3020")
        f.sign(-3.4, 9.0, 3, ["GORGE BRIDGE", "MAX 20 KM/H", "ONE TRAIN", "AT A TIME"], "-u")
        f.wear(-9, 6, -12, 12, -34, 8, 0.3), f.stain(-9, 6, -12, 12, -30, 6, "rust_stain", 0.08, "walls")
    # nothing may reach into the trusses
    t = b.track(0)
    for a, z in ((6.6, 8.6), (-8.6, -6.6)):
        t.fill(4140, 4360, a, z, -5, 9, 0)
    t.fill(4140, 4360, -6.6, 6.6, 2, 9, 0)
    f = b.track(0).sub(4250, 0, 0)
    f.anchor("valley.bridge_zone", 0, 0, 0, box=(13.2, 6, 220))
    b.anchors["valley.bridge_zone"].update(s=4250, side=0, dy=-4.4)


@zone.part(4130, 4372)
def canyon(b):
    """What lies in the gorge: the older viaduct, a train that did not make it, pipelines, wrecks in the river."""
    t = b.track(0)
    # the old stone viaduct, 46 to the left: half of its arches are gone
    stone = mix("stone_bricks 4, cracked_stone_bricks 3, mossy_stone_bricks 2, cobblestone", scale=5, grain=0.4)
    for i, (s, top) in enumerate(((4152, 0), (4176, 0), (4200, -3), (4224, -17), (4248, -26), (4272, -21), (4296, -6), (4320, 0), (4344, 0))):
        lo = min(b.ground(s, 42), b.ground(s, 50)) - 74 - 3
        t.fill(s - 3.2, s + 3.2, 41, 51, lo, -8 + min(top, 0), stone, lambda u, w, v, s=s: (np.abs(u - s) < 2.0 + (-v) * 0.03) & (np.abs(w - 46) < 3.6 + (-v) * 0.03) & (v < -8 + top + noise3(u, v, w, 3, 5) * 2.4 * (top < 0)))
        if i < 8 and s not in (4200, 4224, 4248, 4272):
            t.fill(s, s + 24, 42.4, 49.6, -20, -5, stone, lambda u, w, v, s=s: (np.hypot(u - s - 12, (v + 19) * 0.95) > 10) & (np.abs(w - 46) < 3.6))
            t.fill(s - 2, s + 26, 42, 50, -5, -3, stone), t.fill(s - 2, s + 26, 42, 43, -3, -2, stone), t.fill(s - 2, s + 26, 49, 50, -3, -2, stone)
    for s0, s1 in ((4176, 4207), (4289, 4300)):                       # the broken ends
        t.fill(s0, s1, 42, 50, -18, -2, stone, lambda u, w, v: (v > -9 + noise3(u, v, w, 4, 6) * 2) & (u < 4204 + noise3(v, w, u, 3, 7) * 3 if s0 < 4200 else u > 4291 + noise3(v, w, u, 3, 7) * 3))
    t.beam((4202, 44.4, -3), (4214, 44.8, -8), "rusted_panel"), t.beam((4202, 47.4, -3), (4212, 47.8, -11), "rusted_panel")
    # wagons that went down with it
    for s, w, turn, kind, color in ((4214, 38, 65, "tank", "rusted_panel"), (4232, 41, 25, "box", "container_red"), (4247, 35, -40, "hopper", "rusted_panel"), (4262, 47, 100, "box", "container_green")):
        f = b.frame(s, w, "ground", turn=turn)
        f.wagon(-6, -2, 0, kind, color=color), f.ruin(-6, 6, -2, 2, 2, 7, 0.3), f.pile(3, 1, 3, 1.6)
    # a pipeline below the right-hand rim that crosses over to a torn end
    f = b.frame(4142, -34, 0)
    f.beam_round((-6, 0, -7), (46, -6, -7), 1.6, "rusted_panel", flange=7)
    for u in (4, 20, 36):
        f.post(u, -1, -8, mat="i_beam_rusted"), f.post(u, -5, -8, mat="i_beam_rusted"), f.beam((u, -6, -9), (u, 1, -9), "i_beam_rusted")
    f.beam_round((46, -6, -7), (54, -6, -16), 1.6, "rusted_panel", flange=7), f.beam((36, -6, -9), (52, -7, -15), "i_beam_rusted")
    g = b.frame(4198, -40, "ground")
    g.pile(4, 0, 6, 3, mat="scrap"), g.scenery("steam", 0, 0, 6, chance=0.1)
    g = b.frame(4330, -36, "ground", turn=160)
    g.tank(0, 0, 4.5, 8, burst=True), g.pile(6, 0, 5, 2, mat="toxic")
    # fires on the canyon floor give its depth away at night
    for s, w in ((4222, 26), (4240, -24), (4276, 20), (4300, -44), (4186, -30)):
        g = b.frame(s, w, "ground")
        g.scorch(0, 0, 4), g.scenery("fire", 0, 0, 0, radius=1.6, smoke=1)
        g.set([0, 1, 0, -1], [0, 0, 1, 0], [-1, -1, -1, -1], "magma_block"), g.prop("vehicle_debris", 2, 1, 0), g.prop("tire_stack", -2, 1, 0)
    b.rocks(4144, 4356, -130, 130, spacing=13, size=(1.2, 3.8), mat="cobbled_deepslate 3, tuff 3, deepslate 2, gravel")
    b.forest(4060, 4138, -120, -34, {"dead_pine": 2, "snag": 3, "stump": 1, "bare": 1}, spacing=11, density=0.5)
    b.forest(4060, 4138, 34, 120, {"dead_pine": 2, "snag": 3, "stump": 1, "bare": 1}, spacing=11, density=0.5)
    b.cover(4060, 4370, -140, 140, {"dry_weeds": 4, "dead_bush": 1}, density=0.08)
    f = b.frame(4283, -27, 0)
    f.anchor("valley.cam_bridge_collapse", 0, 0, 4)
    a = b.anchors["valley.cam_bridge_collapse"]
    eye, goal = track.point_at(a["s"], a["side"]), track.point_at(4226, 0)
    a["facing"] = round(float(np.degrees(np.arctan2(-(goal[0] - eye[0]), goal[2] - eye[2]))), 1)
