"""What stands in the valley: smokestacks at the rim, acid silos in the basin, the smelter on the ridge, the rockslide stop, the refinery flats."""
from .base import *

RUBBLE = mix("broken_concrete 4, slag 1, cobbled_deepslate 3, blackstone 3, gravel 2, rusted_panel", scale=2, grain=0.7)


def fire(b, s, side, r=1.6, v=0, scorch=4):
    f = b.frame(s, side, "ground")
    f.scorch(0, 0, scorch)
    f.set([0, 1, 0, -1], [0, 0, 1, 0], [-1, -1, -1, -1], "magma_block"), f.scenery("fire", 0, 0, v, radius=r, smoke=1)


@zone.part(2805, 3010)
def rim(b):
    """The overlook: the ground falls away and the burning smokestacks stand in rows."""
    for i, (s, w, top) in enumerate(((2902, -44, 118), (2926, -58, 126), (2950, -42, 112), (2972, -64, 122), (2916, 46, 116), (2944, 60, 124), (2978, 44, 108), (2996, -50, 110))):
        stack(b, s, w, top, 4.6, 3.0, fire=i % 2 == 0, broken=5 if i in (3, 6) else 0, scale=1.4)
    for s, w, turn in ((2912, -74, 10), (2956, -78, -20), (2938, 78, 25), (2984, 70, 0)):
        f = b.frame(s, w, "ground", turn=turn)
        f.hall(-14, 14, -8, 8, 11, broken=0.5), f.ruin(-14, 14, -8, 8, 6, 18, 0.35)
    for s, w in ((2900, -30), (2935, -36), (2962, -28), (2990, 30), (2925, 32)):
        fire(b, s, w, 2)
    b.poles(2860, 3005, 9, every=24, h=8)
    t = b.track(0)
    f = b.frame(2874, -13, "ground")
    f.billboard(0, -3, 0, 9, 5, 2, "-u", ["VALLEY WORKS", "NO STOPPING", "MASKS ON"])
    b.forest(2805, 2890, -140, -12, {"dead_pine": 3, "snag": 3, "stump": 1, "log": 1}, spacing=8, density=0.7)
    b.forest(2805, 2900, 12, 140, {"dead_pine": 3, "snag": 3, "stump": 1, "log": 1}, spacing=8, density=0.7)
    b.rocks(2805, 3010, -120, 120, spacing=16, size=(1, 3), mat="blackstone 3, basalt 2, tuff", where=lambda s, w, x, z: np.abs(w) > 11)


@zone.part(3000, 3345)
def basin(b):
    """Acid lakes with cracked silos, and a pipe gantry over the line from which crawlers drop."""
    for i, (s, w, r, h) in enumerate(((3030, -36, 11, 26), (3062, 38, 12, 24), (3092, -44, 13, 30), (3128, 34, 9, 28), (3150, -34, 10, 22), (3186, 46, 13, 27), (3252, -38, 12, 29), (3264, 36, 10, 24), (3300, -44, 11, 25), (3318, 42, 12, 30))):
        f = b.frame(s, w, "ground", turn=180 if w > 0 else 0)
        f.box(-r, r, -r, r, -6, 0, "dark_concrete", None)
        f.tank(0, 0, r, h, burst=i % 3 == 0, mat="rusted_panel" if i % 2 else "dirty_concrete")
        f.fill(-r, r, -r, r, -1, 0, "verdant_froglight", lambda u, w_, v, r=r: (np.hypot(u, w_) < r - 1.5) & (noise3(u, v, w_, 4, 8) > 0.1))
        f.lamp(0, 0, h + 2, "warning_beacon_red" if i % 2 else "emergency_lamp_red", "floor", mode="on")
    for s, w in ((3015, -24), (3050, 22), (3078, -26), (3110, 24), (3140, -22), (3172, 26), (3200, -26), (3240, 24), (3280, -24), (3310, 24)):
        f = b.frame(s, w, "ground")                                  # what still glows in the mud
        f.set([0, 1, 0], [0, 0, 1], [-1, -1, -1], "verdant_froglight"), f.scenery("steam", 0, 0, 0, chance=0.08)
    f = b.frame(3220, 0, 0)                                           # the gantry
    for w in (-11, 11):
        for u in (-2, 2):
            f.post(u, w, 13)
        f.box(-3, 3, w - 1, w + 1, 9, 10, "rusted_panel")
    f.truss((-2, -12, 10), (-2, 12, 10), 3), f.truss((2, -12, 10), (2, 12, 10), 3)
    f.fill(-2, 2, -14, 16, 9, 10, "steel_grating"), f.beam_round((0, -34, 12), (0, 34, 12), 1.2, "rusted_panel", flange=7)
    f.lamp(-3, 6, 9, "emergency_lamp_red", "ceiling", mode="on"), f.lamp(-3, -6, 9, "emergency_lamp_flicker", "ceiling", mode="on")
    f.anchor("valley.gantry_spawn_a", 0, 10, 10)
    b.poles(3010, 3330, -10, every=30, h=8)
    b.forest(3000, 3340, -95, -16, {"snag": 3, "stump": 2, "bare": 1}, spacing=13, density=0.5)
    b.forest(3000, 3340, 16, 95, {"snag": 3, "stump": 2, "bare": 1}, spacing=13, density=0.5)


@zone.part(3340, 3575)
def smelter(b):
    """The climb between slag terraces: blast furnaces with fire at the mouth, lava channels, a conveyor over the line."""
    for i, (s, w, h) in enumerate(((3372, -40, 30), (3410, 42, 34), (3438, -46, 32), (3488, 44, 36), (3526, -42, 34))):
        f = b.frame(s, w, "ground", turn=0 if w < 0 else 180)
        f.box(-9, 9, -9, 9, -7, 2, "dark_concrete")
        f.cone(0, 0, 7.5, 5, 2, h - 8, SOOT, hollow=1.6), f.cone(0, 0, 5, 2.6, h - 8, h, SOOT, hollow=1.4)
        for k in range(6, h - 6, 6):
            f.cylinder(0, 0, 7.9 - k * 0.08, k, k + 1, "dark_steel", hollow=1.6)
        f.fill(-2, 2, 5, 10, 2, 6, 0), f.fill(-2, 2, 4, 7, 2, 5, "magma_block")
        f.scenery("fire", 0, 8, 2, radius=2, smoke=1), f.scenery("smokestack", 0, 0, h, scale=1.3, fire=1)
        f.beam_round((6, 0, h - 6), (16, -4, 0), 1.2, "rusted_panel", flange=5)
        f.lamp(0, -3, h, "warning_beacon_red", "floor", mode="on")
    for s, w, top in ((3394, -70, 118), (3456, 74, 122), (3504, -72, 126), (3548, 66, 116)):
        stack(b, s, w, top, 4.4, 2.8, fire=True, scale=1.4)
    # rivers of slag that still glow
    for s0, w0, s1, w1 in ((3384, -34, 3402, -18), (3424, 36, 3440, 18), (3500, 38, 3516, 18), (3538, -36, 3550, -18)):
        for k in np.linspace(0, 1, 60):
            f = b.frame(lerp(s0, s1, k), lerp(w0, w1, k) + 2 * np.sin(k * 7), "ground")
            f.set([0, 1, 0], [0, 0, 1], [-1, -1, -1], "magma_block")
    f = b.frame(3460, 0, 0)                                           # the conveyor bridge
    for w in (-22, -11, 11, 22):
        for u in (-3, 3):
            f.post(u, w, 12)
    for u in (-3, 3):
        f.truss((u, -34, 12), (u, 34, 12), 3)
    f.fill(-3, 4, -34, 34, 11, 12, "steel_grating"), f.fill(-2, 3, -34, 34, 12, 13, mix("slag 3, blackstone 3, magma_block", scale=3), lambda u, w, v: noise3(u, v, w, 5, 3) > -0.15)
    f.fill(-1, 2, 13, 14, 13, 15, "rusted_panel"), f.lamp(-4, 7, 11, "emergency_lamp_red", "ceiling", mode="on"), f.lamp(4, -7, 11, "emergency_lamp_red", "ceiling", mode="on")
    f.anchor("valley.gantry_spawn_b", 0, -10, 13)
    for s, w in ((3360, 20), (3400, -14), (3448, 26), (3480, -26), (3520, 24), (3556, -20)):
        fire(b, s, w, 1.5)
    b.poles(3345, 3570, 9, every=30, h=8)
    b.rocks(3345, 3570, -110, 110, spacing=15, size=(1, 3.4), mat="slag, blackstone 4, basalt 2", where=lambda s, w, x, z: np.abs(w) > 12)


@zone.part(3570, 3765)
def stop(b):
    """The rockslide stop: the collapsed ore crane, the shed with supplies, two halls that can be walked through, floodlights on the way."""
    t = b.track(0)
    # the heap on the line: ore, concrete and the head of the boom, all of it inside the box of the blocker
    t.fill(3676, 3684, -4.4, 4.4, 0, 8, RUBBLE, lambda s, w, v: v < 6.4 - np.abs(s - 3680) * 0.75 - np.abs(w) * 0.35 + noise3(s, v, w, 3, 5) * 1.8)
    t.fill(3677, 3683, -4, 4, 2, 7, "i_beam_yellow", lambda s, w, v: (np.abs(s - 3680 - w * 0.4) < 0.7) & (np.abs(v - 4.5 - w * 0.4) < 0.7))
    # ore that ran down beside the line, left and right of the clearance
    for s, w, r, h in ((3681, 9.5, 3.4, 3), (3683, -9, 3.0, 2.4)):
        b.frame(s, w, "ground").pile(0, 0, r, h, mat=RUBBLE)
    # the crane: a machine house on legs, its tower, and the boom that broke over the line
    f = b.frame(3672, 18, 0, turn="grid")
    for u in (-4, 4):
        for w in (-3, 4):
            f.post(u, w, 5, mat="i_beam_yellow")
    f.fill(-5, 6, -4, 6, 4, 5, "steel_grating")
    f.shell(-3, 6, 1, 6, 5, 9, "rusted_panel", floor=None), f.fill(-3, 6, 1, 6, 9, 10, "corrugated_rust")
    f.fill(-1, 1, 0.5, 1.9, 5, 8, 0), f.fill(2, 5, 0.5, 1.9, 6, 8, "industrial_window"), f.fill(-3.4, -2, 2, 4, 6, 8, "industrial_window")
    f.railing(-5, 6, -4, 6, 5, gaps=[(-3, 6, 1, 6), (-5, -4, -1, 1), (5, 6, -2, -1)])
    f.fill(-12, -5, -1, 1, -3, 0, "cracked_concrete"), f.stairs(-10, -1, 0, 5, 2, "+u", "tread_plate")
    f.ladder(6, -2, -1, 5, "+u")
    f.anchor("valley.crane_winch_panel", 0, 0, 5, look="+u"), f.prop("control_console", 2, 0, 5, "-u", mode="off"), f.sign(2, 0, 7, ["CRANE 1", "WINCH"], "-w")
    f.lamp(4, -2, 5, "emergency_lamp_flicker", "floor", mode="on"), f.lamp(-4, 3, 5, "emergency_lamp_red", "floor", mode="on"), f.lamp(2, 3, 8, "tube_light", "ceiling", mode="on")
    f.prop("supply_crate", 4, 4, 5, "-u", mode="on"), f.prop("steel_drum", -2, 4, 5)
    lattice(f, 1, 7, -3, 24, 4, "i_beam_yellow")
    f.box(0, 6, 6, 12, 24, 26, "rusted_panel"), f.lamp(3, 9, 26, "warning_beacon_red", "floor", mode="on")
    t.truss((3673, 26, 24), (3679, 6.4, 11), 2, "i_beam_yellow"), t.truss((3675, 26, 24), (3681, 6.4, 11), 2, "i_beam_yellow")
    t.line((3679, 7, 10), (3679, 7, 5), "chain")
    # the charge: a clear place at the foot of the heap, lit
    t.sub(3676, -5.4, 0).anchor("valley.rockslide_charge", -1, 0, 0, look="+w")
    # the maintenance shed with the supplies: two doors, light in both
    g = b.frame(3642, -12.5, 0, turn="grid")
    g.clear(-5, 6, -3, 4, 0, 4)
    g.fill(-5, 6, -3, 4, -3, 0, "cracked_concrete"), g.shell(-5, 6, -3, 4, 0, 4, SHEET), g.fill(-6, 7, -4, 5, 4, 5, "corrugated_rust")
    for u in (-5, 5):
        g.fill(u, u + 1, 0, 2, 0, 3, 0)
    g.fill(-2, 1, 3, 4, 1, 3, "industrial_window")
    g.prop("supply_crate", -2, -2, 0, "+w", mode="on"), g.prop("supply_crate", 1, -2, 0, "+w", mode="on"), g.prop("workbench", 3, 2, 0, "-w"), g.prop("steel_drum", -3, 2, 0)
    g.lamp(0, 0, 3, "tube_light", "ceiling", mode="on"), g.lamp(-6, 3, 2, "emergency_lamp_flicker", "wall", "-u"), g.lamp(6, -1, 2, "emergency_lamp_flicker", "wall", "+u")
    g.anchor("valley.smelter_supplies", 0, 0, 0, look="-w")
    # halls outside of the lanes
    h = b.frame(3612, 47, 0, turn="grid")
    h.hall(-16, 16, -8, 8, 11, open_u0=6, open_u1=6)
    for u, w in ((-10, -5), (-2, 5), (6, -5), (12, 4)):
        h.prop("steel_drum", u, w, 0), h.prop("supply_crate", u + 2, w, 0, "+w", mode="on"), h.lamp(u, 0, 10, "tube_light", "ceiling", mode="on")
        h.lamp(u, w + (1 if w < 0 else -1), 0, "emergency_lamp_flicker", "floor", mode="on")
    k = b.frame(3627, -64, 0, turn="grid")
    k.building(-12, 12, -7, 7, 3, "brick", door="+w", broken=0.5)
    # cooling tower, stacks and tanks behind
    c = b.frame(3700, -66, "ground")
    c.fill(-15, 15, -15, 15, -5, 44, CONCRETE, lambda u, w, v: np.abs(np.hypot(u, w) - (13.5 - 4.5 * np.sin(np.clip(v / 44, 0, 1) * 2.2))) < 1.0)
    c.scenery("smokestack", 0, 0, 44, scale=2.2, fire=0), c.ruin(-15, 15, -15, 15, 34, 46, 0.35)
    for s, w, top in ((3590, -72, 124), (3655, 70, 130), (3724, 66, 118)):
        stack(b, s, w, top, 4.6, 3.0, fire=True, scale=1.4)
    # light on the way
    for s, w, look in ((3590, 9, "-w"), (3618, -11, "+w"), (3633, 11, "-w"), (3668, -9.5, "+w"), (3696, 10, "-w"), (3730, -10, "+w")):
        flood_mast(b.frame(s, w, 0), 0, 0, 8, look)
    for s, w in ((3700, 32), (3738, -34), (3742, 34)):
        fire(b, s, w, 1.6)
    t.litter(3575, 3760, -11, -6, 0, ("rubble_chunks", "paper_litter"), density=0.03)


@zone.part(3760, 3925)
def refinery(b):
    """The flats: the horde runs beside the train, tanks burn behind it."""
    for i, s in enumerate(range(3776, 3920, 24)):
        for w in (42, -44):
            j = i + (w < 0)
            f = b.frame(s + (6 if w < 0 else 0), w, "ground", turn=0 if w < 0 else 180)
            f.tank(0, 0, 7.5, 13 + j % 3 * 4, burst=j % 3 == 0, stairs=False)
            if j % 3 == 0:
                f.scenery("fire", 0, 0, 0, radius=4, smoke=2), f.fill(-5, 5, -5, 5, -1, 0, "magma_block", lambda u, w_, v: np.hypot(u, w_) < 5)
            else:
                f.lamp(0, 0, 15 + j % 3 * 4, "emergency_lamp_red", "floor", mode="on")
    for i, (s, w, top) in enumerate(((3780, 62, 120), (3806, -64, 126), (3836, 60, 114), (3862, -62, 122), (3892, 62, 128), (3914, -66, 116))):
        stack(b, s, w, top, 3.6, 2.2, mat="rusted_panel", fire=True, scale=1.6)
    for s in range(3772, 3920, 22):
        fire(b, s, 32, 1.4), fire(b, s + 11, -32, 1.4)
    b.poles(3766, 3915, -11.5, every=30, h=8)


@zone.part(3915, 4080)
def cut(b):
    """The cut with the loose rock, and the way to the gorge."""
    t = b.track(0)
    rock = mix("blackstone 4, basalt 2, cobbled_deepslate 3, tuff 2", scale=4, grain=0.3)
    for s in (3930, 3962, 3990, 4022):                                # arches of rock above the roof
        t.fill(s - 4, s + 5, -13, 13, 9, 19, rock, lambda u, w, v, s=s: (np.abs(np.hypot(w * 0.72, v - 5) - 7.6 - noise3(u, v, w, 5, 9) * 1.1) < 2.0) & (np.abs(u - s) < 3.2 + noise3(v, w, u, 4, 3) * 1.2) & (v > 9.4))
        for sg in (1, -1):
            t.fill(s - 4, s + 5, sg * 11 - 2.4, sg * 11 + 2.4, -2, 12, rock, lambda u, w, v, s=s: np.abs(u - s) < 3 + noise3(u, v, w, 4, 4))
    for s, w in ((3946, 22), (3976, -22), (4006, 30), (4034, -30), (4056, 32), (4070, -32)):
        fire(b, s, w + (10 if w > 0 else -10) * (abs(w) < 30), 1.6)
    for s, w, top in ((4052, -60, 122), (4060, 62, 118)):
        stack(b, s, w, top, 4.2, 2.6, fire=True, scale=1.4)
    f = b.frame(4066, 8.5, "ground")
    f.billboard(0, -1, 0, 9, 5, 2, "-u", ["GORGE BRIDGE", "60 M", "SLOW"])
    f = b.frame(3960, 18, 0)
    f.anchor("valley.cam_horde_chase", 0, 0, 6)
