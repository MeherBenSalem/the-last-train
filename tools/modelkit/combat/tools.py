"""Melee weapons, tools, vest and ammunition. Run from the workspace: python tools/modelkit/combat/tools.py [name]"""
import sys

from surfaces import bore, brass, checker, cloth, cross, grooves, gun, label, lens, light
from weaponkit import Item

STEEL, DARK, POLY, SILVER = gun("#474b50", wear=0.4), gun("#303337", wear=0.3), gun("#282a2d", edge="#5c5f63", wear=0.25), gun("#8b9095", edge="#d0d4d8", wear=0.5)
RED = gun("#7d231c", edge="#9a9490", wear=.55)
BLACK = gun("#1d1e20", edge="#3c3e41", wear=.15)


def hold(it, right, rot, parent="weapon"):
    it.part("arm_right", parent, right, rot)


def swing(it, name, length, hit, wind, follow, wind_pos, hit_pos, follow_pos):
    """A blow: draw back, whip through at `hit` seconds, carry on, and recover without hurry."""
    it.clip(name, length)
    it.rot("root", {0: (0, 0, 0), hit * .62: wind, hit * .78: wind, hit: ((wind[0] + follow[0]) * .5 - 6, (wind[1] + follow[1]) * .5, (wind[2] + follow[2]) * .5), hit * 1.35: follow, hit * 1.9: tuple(v * .92 for v in follow), length * .86: tuple(v * .08 for v in wind), length: (0, 0, 0)})
    it.pos("root", {0: (0, 0, 0), hit * .62: wind_pos, hit * .78: wind_pos, hit: hit_pos, hit * 1.35: follow_pos, hit * 1.9: tuple(v * .95 for v in follow_pos), length * .86: tuple(v * .08 for v in wind_pos), length: (0, 0, 0)})


def tp_melee(it, two=False, length=.65, hit=.25, wide=1.0):
    r, l = (38, 6, -4), (34, -30, 0)
    it.clip("tp_idle", 2, True).rot("right_arm", {0: r, 1: (r[0] + 1.5, r[1], r[2]), 2: r})
    if two:
        it.rot("left_arm", {0: l, 1: (l[0] + 1.5, l[1], l[2]), 2: l})
    it.clip("tp_swing", length)
    it.rot("right_arm", {0: r, hit * .7: (158, -18 * wide, 12), hit: (92, 16 * wide, 0), hit * 1.35: (34, 44 * wide, 0), hit * 1.9: (32, 42 * wide, 0), length: r})
    if two:
        it.rot("left_arm", {0: l, hit * .7: (150, -44, 0), hit: (90, -24, 0), hit * 1.35: (34, -6, 0), length: l})


def improvised_pipe():
    it = Item("improvised_pipe", density=4, seed=2)
    it.part("root")
    w = it.part("weapon", "root")
    P = gun("#5a5550", edge="#a09a90", wear=.5)
    RUST = gun("#5b4030", edge="#8f7a63", wear=.5)
    w.box(-.42, -4.2, -.42, .42, 12.6, .42, P, mats={"left": gun("#5a5550", edge="#a09a90", wear=.5, lines=(("y", .3, 1),))})
    w.box(-.3, -4.2, -.3, .3, 12.6, .3, P, rot=(0, 45, 0))
    w.box(-.58, -4.5, -.58, .58, -3.6, .58, RUST)
    # tape round the grip
    for k in range(5):
        w.box(-.5, -2.4 + k * .85, -.5, .5, -1.7 + k * .85, .5, cloth("#4d4a42", .5), rot=(0, 0, 5 if k % 2 else -4))
    # joint and valve at the end
    w.box(-.75, 8.9, -.75, .75, 10.1, .75, RUST, mats={"left": gun("#5b4030", lines=(("x", .3, 1), ("x", .7, 1))), "right": gun("#5b4030", lines=(("x", .3, 1), ("x", .7, 1)))})
    w.box(-.72, 11.6, -.72, .72, 13.4, .72, RUST)
    w.box(-.5, 12.0, -3.0, .5, 13.0, -.6, P)
    w.box(-.68, 11.85, -3.5, .68, 13.15, -2.7, RUST, mats={"front": bore()})
    it.part("tip", "weapon", (0, 11.5, 0))
    hold(it, (0, -.9, 0), (58, 24, 0))
    it.model.bones["weapon"].rot = (24, -14, 10)
    it.clip("fp_idle", 4, True).rot("root", {0: (0, 0, 0), 2: (.8, .2, .5), 4: (0, 0, 0)}).pos("root", {0: (0, 0, 0), 2: (0, .1, 0), 4: (0, 0, 0)})
    swing(it, "fp_swing_a", .65, .25, (26, -34, -34), (-52, 46, 34), (1.6, 2.6, 1.2), (-2.6, 2.2, -3.2), (-6.4, -1.4, -2.4))
    swing(it, "fp_swing_b", .65, .25, (22, 40, 42), (-50, -34, -46), (-5.2, 2.4, .6), (-1.2, 2.0, -3.4), (3.4, -2.0, -1.4))
    tp_melee(it)
    return it.save()


def heavy_wrench():
    it = Item("heavy_wrench", density=4, seed=1)
    it.part("root")
    w = it.part("weapon", "root")
    w.box(-.5, -5.0, -.75, .5, 7.6, .75, RED, mats={"left": gun("#7d231c", edge="#9a9490", wear=.5, lines=(("x", .3, 1), ("x", .6, 1))), "right": gun("#7d231c", edge="#9a9490", wear=.5, lines=(("x", .3, 1), ("x", .6, 1)))})
    w.box(-.6, -5.4, -.95, .6, -3.6, .95, STEEL)
    w.box(-.62, -5.0, -.3, .62, -4.3, .3, bore())
    w.box(-.75, 7.0, -1.3, .75, 9.0, 1.2, STEEL)                          # neck
    w.box(-.85, 8.4, -2.9, .85, 10.0, 1.4, STEEL)
    w.box(-.85, 9.8, .2, .85, 12.6, 1.6, STEEL)                           # fixed jaw
    w.box(-.6, 12.0, -.7, .6, 12.7, .4, SILVER)
    j = it.part("jaw", "weapon")
    j.box(-.7, 9.7, -2.8, .7, 11.6, -1.5, SILVER)
    j.box(-.6, 11.2, -2.2, .6, 11.9, -.9, SILVER)
    w.box(-1.0, 8.6, -2.2, 1.0, 9.6, -1.2, grooves("#8b9095", 2, "y"))     # adjusting screw
    it.part("tip", "weapon", (0, 11, -.6))
    hold(it, (0, -1.6, 0), (58, 24, 0))
    it.part("arm_left", "weapon", (-.1, -4.4, .1), (62, -34, 0))
    it.model.bones["weapon"].rot = (26, -16, 12)
    it.clip("fp_idle", 4, True).rot("root", {0: (0, 0, 0), 2: (.7, .2, .4), 4: (0, 0, 0)}).pos("root", {0: (0, 0, 0), 2: (0, .12, 0), 4: (0, 0, 0)}).scale("arm_left", {0: 0})
    swing(it, "fp_swing_a", 1.1, .40, (46, -20, -22), (-66, 26, 20), (.6, 4.2, 1.6), (-2.2, 2.6, -3.4), (-4.2, -3.6, -2.6))
    it.scale("arm_left", {0: 0, .04: 1, .95: 1, 1.05: 0}, smooth=False)
    # Working a nut: a firm pull, a slip back, held against a part in front of the player.
    it.clip("fp_repair_loop", 1.2, True).scale("arm_left", {0: 0})
    a, b = (-50, 10, 22), (-62, 34, 58)
    it.rot("root", {0: a, .42: b, .55: b, 1.0: a, 1.2: a}).pos("root", {0: (-3.0, 1.8, -3.0), .42: (-1.2, .2, -3.0), .55: (-1.2, .2, -3.0), 1.0: (-3.0, 1.8, -3.0), 1.2: (-3.0, 1.8, -3.0)})
    r, l = (44, 4, 0), (38, -34, 0)
    it.clip("tp_idle", 2, True).rot("right_arm", {0: r, 1: (r[0] + 1.5, r[1], 0), 2: r})
    it.clip("tp_swing", 1.1).rot("right_arm", {0: r, .28: (164, -8, 8), .40: (96, 8, 0), .54: (30, 26, 0), .76: (30, 26, 0), 1.1: r}).rot("left_arm", {0: l, .28: (156, -36, 0), .40: (92, -26, 0), .54: (34, -16, 0), 1.1: (0, 0, 0)})
    it.clip("tp_repair", 1.2, True).rot("right_arm", {0: (78, 14, 0), .42: (62, -8, 0), .55: (62, -8, 0), 1.0: (78, 14, 0), 1.2: (78, 14, 0)}).rot("left_arm", {0: (70, -26, 0), 1.2: (70, -26, 0)})
    return it.save()


def crowbar():
    it = Item("crowbar", density=4, seed=5)
    it.part("root")
    w = it.part("weapon", "root")
    w.box(-.38, -5.4, -.38, .38, 9.6, .38, RED)
    w.box(-.26, -5.4, -.26, .26, 9.6, .26, RED, rot=(0, 45, 0))
    w.box(-.4, -7.2, -.3, .4, -5.2, .3, STEEL, rot=(-14, 0, 0), pivot=(0, -5.2, 0))
    w.box(-.52, -8.2, -.14, .52, -7.0, .14, SILVER, rot=(-14, 0, 0), pivot=(0, -5.2, 0))
    # the hook, in four straight pieces
    w.box(-.4, 9.2, -.45, .4, 11.0, .4, RED, rot=(-20, 0, 0), pivot=(0, 9.4, 0))
    w.box(-.4, 10.6, -1.7, .4, 11.5, .75, RED, rot=(6, 0, 0))
    w.box(-.4, 9.4, -2.6, .4, 11.4, -1.7, STEEL, rot=(24, 0, 0))
    w.mirror(.1, 8.2, -3.35, .5, 9.8, -2.95, SILVER, rot=(24, 0, 0))
    it.part("tip", "weapon", (0, 9.8, -2.4))
    hold(it, (0, -1.4, 0), (58, 24, 0))
    it.model.bones["weapon"].rot = (24, -16, 10)
    it.clip("fp_idle", 4, True).rot("root", {0: (0, 0, 0), 2: (.8, .2, .5), 4: (0, 0, 0)}).pos("root", {0: (0, 0, 0), 2: (0, .1, 0), 4: (0, 0, 0)})
    swing(it, "fp_swing_a", .8, .30, (40, -16, -16), (-62, 24, 14), (.8, 3.4, 1.4), (-2.0, 2.4, -3.4), (-3.8, -2.6, -2.4))
    tp_melee(it, length=.8, hit=.3, wide=.55)
    return it.save()


def flashlight():
    it = Item("flashlight", density=6)
    it.part("root")
    w = it.part("weapon", "root")
    for a in (0, 45):
        s = .62 if a == 0 else .5
        h = .95 if a == 0 else .78
        w.box(-s, -s, -2.6, s, s, 3.2, DARK if a == 0 else BLACK, rot=(0, 0, a), pivot=(0, 0, 0), mats={k: grooves("#303337", 2, "x") for k in ("left", "right", "up", "down")})
        w.box(-h, -h, -4.4, h, h, -2.6, STEEL, rot=(0, 0, a), pivot=(0, 0, 0), mats={k: gun("#474b50", lines=(("x", .3, 1), ("x", .6, 1))) for k in ("left", "right", "up", "down")})
        w.box(-s * 1.1, -s * 1.1, 3.0, s * 1.1, s * 1.1, 3.6, DARK, rot=(0, 0, a), pivot=(0, 0, 0))
    w.box(-.7, -.7, -4.46, .7, .7, -4.3, lens())
    b = it.part("switch", "weapon")
    b.box(-.22, .6, -1.9, .22, .85, -1.0, gun("#7d231c", wear=.1))
    it.part("muzzle", "weapon", (0, 0, -4.6))
    hold(it, (.1, -.45, 2.3), (26, 18, 0))
    it.clip("fp_idle", 4, True).rot("root", {0: (0, 0, 0), 2: (.6, .3, .3), 4: (0, 0, 0)}).pos("root", {0: (0, 0, 0), 2: (0, .06, 0), 4: (0, 0, 0)})
    it.clip("fp_toggle", .35).pos("switch", {0: (0, 0, 0), .10: (0, -.16, 0), .2: (0, 0, 0)}, smooth=False)
    it.rot("root", {0: (0, 0, 0), .10: (-3, 0, 2), .22: (1, 0, 0), .35: (0, 0, 0)}).pos("root", {0: (0, 0, 0), .10: (0, -.12, .1), .35: (0, 0, 0)})
    it.clip("tp_hold", 2, True).rot("right_arm", {0: (82, 4, 0), 1: (83, 4, 0), 2: (82, 4, 0)})
    return it.save()


def handheld_radio():
    it = Item("handheld_radio", density=6)
    it.part("root")
    w = it.part("weapon", "root")
    BODY = gun("#3a3d33", edge="#77796c", wear=.35)
    speaker = grooves("#2a2c26", 2, "y")
    w.box(-1.05, -2.6, -.62, 1.05, 2.8, .62, BODY)
    w.box(-.8, .1, .6, .8, 2.3, .72, speaker)
    w.box(-.75, -1.7, .6, .75, -.35, .7, gun("#23251f"), mats={"back": label("#8fae86", "#1c2a1a", [(.3, .15, .8, 1), (.65, .15, .5, 1)], wear=0)})
    w.box(-1.12, -2.8, -.68, 1.12, -2.2, .68, BLACK)
    w.box(-1.1, 2.7, -.55, 1.1, 3.0, .55, BLACK)
    w.box(-.9, 2.9, -.3, -.3, 3.7, .3, POLY)                               # volume knob
    w.box(.35, 2.9, -.28, .9, 4.2, .28, BLACK)
    w.box(.5, 4.0, -.13, .76, 9.2, .13, BLACK)
    w.box(-.1, 3.0, .1, .12, 3.18, .32, light("#ff5a36", .25))
    b = it.part("button", "weapon")
    b.box(-1.25, .5, -.35, -1.03, 1.9, .35, gun("#7d231c", wear=.15))
    w.mirror(.7, -2.0, -.8, .9, 2.2, -.6, STEEL)
    hold(it, (0, -1.0, -.1), (52, 26, 0))
    it.model.bones["weapon"].rot = (-8, 14, -6)
    it.clip("fp_idle", 4, True).rot("root", {0: (0, 0, 0), 2: (.6, .2, .3), 4: (0, 0, 0)}).pos("root", {0: (0, 0, 0), 2: (0, .07, 0), 4: (0, 0, 0)})
    it.clip("fp_transmit", .4, "hold_on_last_frame")
    it.rot("root", {0: (0, 0, 0), .22: (12, -16, 12), .4: (10, -14, 10)}).pos("root", {0: (0, 0, 0), .22: (-1.7, 1.9, 2.2), .4: (-1.6, 1.7, 2.1)})
    it.pos("button", {0: (0, 0, 0), .24: (0, 0, 0), .3: (.14, 0, 0), .4: (.14, 0, 0)}, smooth=False)
    it.clip("tp_hold", 2, True).rot("right_arm", {0: (42, 10, 0), 1: (43, 10, 0), 2: (42, 10, 0)})
    it.clip("tp_transmit", .4, "hold_on_last_frame").rot("right_arm", {0: (42, 10, 0), .25: (122, 30, 0), .4: (120, 30, 0)})
    return it.save()


def medical_kit():
    it = Item("medical_kit", density=4)
    it.part("root")
    w = it.part("weapon", "root")
    BAG = cloth("#8c2f27", .35, stitch=True)
    w.box(-3.4, -5.6, -1.4, 3.4, -.9, 1.4, BAG, mats={"back": cross("#b9b3a2"), "front": cross("#b9b3a2")})
    w.box(-3.55, -5.75, -1.5, 3.55, -5.2, 1.5, cloth("#3c1712", .4))
    w.mirror(2.2, -5.7, -1.55, 2.7, -.8, 1.55, cloth("#2b2a28", .4))
    lid = it.part("lid", "weapon", (0, -.9, -1.4))
    lid.box(-3.5, -1.0, -1.5, 3.5, -.45, 1.5, cloth("#8c2f27", .3, stitch=True))
    lid.box(-.45, -1.6, 1.45, .45, -.5, 1.62, SILVER)
    w.box(-3.0, -1.6, -1.1, 3.0, -.95, 1.1, cloth("#d3cfc4", .15))         # bandages inside
    w.mirror(.4, -1.3, -.8, 1.6, -.7, .8, cloth("#e0dccf", .1))
    h = it.part("handle", "weapon")
    h.mirror(1.0, -.6, -.25, 1.4, .3, .25, BLACK)
    h.box(-1.4, .1, -.3, 1.4, .55, .3, BLACK)
    hold(it, (0, .5, .3), (6, 38, 0))
    it.part("arm_left", "weapon", (-4.2, -3.0, .8), (36, -30, 0))
    roll = it.part("bandage", "arm_left", (-4.2, -3.0, .8))
    roll.box(-4.9, -2.2, -.6, -3.5, -.8, .8, cloth("#e0dccf", .1), mats={"left": cloth("#c9c4b4", .2), "right": cloth("#c9c4b4", .2)})
    it.clip("fp_idle", 4, True).rot("root", {0: (0, 0, 0), 2: (.4, .2, .6), 4: (0, 0, 0)}).pos("root", {0: (0, 0, 0), 2: (0, .08, 0), 4: (0, 0, 0)}).scale("arm_left", {0: 0})
    # 2.5 s: bring it up, open it, take a bandage and wind it on.
    it.clip("fp_use", 2.5)
    it.rot("root", {0: (0, 0, 0), .35: (-14, 10, 2), .6: (-20, 12, 0), 2.1: (-18, 10, 2), 2.5: (0, 0, 0)}).pos("root", {0: (0, 0, 0), .35: (-1.6, 2.6, -.4), .6: (-2.0, 3.0, -.6), 2.1: (-2.0, 2.8, -.6), 2.5: (0, 0, 0)})
    it.rot("lid", {0: (0, 0, 0), .5: (0, 0, 0), .72: (-116, 0, 0), .8: (-108, 0, 0), 2.05: (-108, 0, 0), 2.25: (0, 0, 0)})
    it.scale("arm_left", {0: 0, .1: 1, 2.3: 1, 2.45: 0}, smooth=False)
    it.scale("bandage", {0: 0, .98: 0, 1.0: 1, 2.02: 1, 2.06: 0}, smooth=False)
    it.pos("arm_left", {0: (-5, -8, 3), .35: (-1, -1, 1), .5: (1.6, 2.0, .6), .72: (2.4, 4.0, -1.4), .98: (3.6, 2.0, .2), 1.2: (1.0, 5.0, 1.4), 1.36: (2.6, 6.2, 1.8), 1.52: (4.2, 5.0, 1.8), 1.68: (2.6, 4.0, 1.6), 1.84: (1.0, 5.0, 1.4), 2.0: (2.6, 6.0, 1.8), 2.15: (2.2, 3.4, -.6), 2.5: (-5, -8, 3)})
    it.rot("arm_left", {0: (0, 0, 0), 1.2: (-6, 0, 10), 1.36: (-10, 6, 30), 1.52: (-6, 10, 50), 1.68: (-2, 6, 30), 1.84: (-6, 0, 10), 2.0: (-10, 6, 30), 2.5: (0, 0, 0)})
    it.clip("tp_hold", 2, True).rot("right_arm", {0: (18, 0, 0), 2: (18, 0, 0)})
    it.clip("tp_use", 2.5).rot("right_arm", {0: (18, 0, 0), .4: (62, 24, 0), 2.1: (60, 24, 0), 2.5: (18, 0, 0)})
    it.rot("left_arm", {0: (0, 0, 0), .4: (60, -36, 0), 1.0: (74, -44, 0), 1.3: (84, -30, 0), 1.6: (70, -46, 0), 1.9: (84, -30, 0), 2.5: (0, 0, 0)})
    return it.save()


def emergency_flare():
    it = Item("emergency_flare", density=6)
    it.part("root")
    w = it.part("weapon", "root")
    PAPER = label("#a5281f", "#d9cfae", [(.42, .15, .85, 1), (.5, .15, .7, 1), (.58, .15, .85, 1)], accent=(.72, .8, "#d9cfae"))
    w.box(-.55, -2.8, -.55, .55, 3.6, .55, PAPER)
    w.box(-.42, -2.8, -.42, .42, 3.6, .42, gun("#a5281f", wear=.1), rot=(0, 45, 0))
    w.box(-.62, -3.2, -.62, .62, -2.6, .62, BLACK)
    w.box(-.4, 3.6, -.4, .4, 4.0, .4, gun("#4a4037", wear=.1), mats={"up": light("#fff0c8", .5)})
    w.box(-.46, 3.45, -.46, .46, 3.75, .46, light("#ff5a2a", .3))
    hold(it, (0, -.9, 0), (56, 24, 0))
    it.part("arm_left", "weapon", (-.2, 4.6, .3), (34, -40, 0))
    cap = it.part("cap", "weapon", (0, 4.1, 0))
    cap.box(-.66, 3.35, -.66, .66, 4.9, .66, BLACK, mats={"up": grooves("#1d1e20", 2)})
    it.part("tip", "weapon", (0, 4.1, 0))
    it.model.bones["weapon"].rot = (14, -12, 14)
    it.clip("fp_idle", 4, True).rot("root", {0: (0, 0, 0), 2: (.7, .2, .5), 4: (0, 0, 0)}).pos("root", {0: (0, 0, 0), 2: (0, .08, 0), 4: (0, 0, 0)}).scale("arm_left", {0: 0}).scale("cap", {0: 1})
    # The cap comes off, scrapes across the tip at 0.40 s and the hand draws back for the throw at 0.70 s.
    it.clip("fp_strike", .7)
    it.scale("arm_left", {0: 0, .03: 1, .55: 1, .65: 0}, smooth=False)
    it.pos("arm_left", {0: (-4, -6, 2), .14: (0, 0, 0), .24: (-.3, 1.8, .2), .33: (-1.8, 1.4, .8), .40: (1.4, .9, -.2), .52: (-4, -1, 2), .7: (-7, -8, 4)}, smooth=False)
    it.pos("cap", {0: (0, 0, 0), .14: (0, 0, 0), .24: (-.1, 1.8, .2), .33: (-1.6, 1.4, .8), .40: (1.6, .9, -.2), .52: (-3.8, -1, 2), .7: (-6.8, -8, 4)}, smooth=False)
    it.rot("cap", {0: (0, 0, 0), .24: (0, 0, 0), .33: (0, 0, 60), .52: (10, 0, 80), .7: (10, 0, 80)}, smooth=False)
    it.rot("root", {0: (0, 0, 0), .14: (-6, 6, -4), .33: (-8, 8, -6), .40: (-4, 4, -2), .52: (10, -8, -10), .7: (52, -22, -18)}).pos("root", {0: (0, 0, 0), .14: (-1.4, .8, -.4), .40: (-1.6, .9, -.4), .7: (1.4, 3.6, 3.4)})
    it.clip("fp_throw", .5).scale("arm_left", {0: 0}).scale("cap", {0: 0})
    it.rot("root", {0: (52, -22, -18), .08: (20, -8, -8), .18: (-66, 18, 12), .30: (-74, 22, 14), .5: (-60, 20, 10)}).pos("root", {0: (1.4, 3.6, 3.4), .08: (.4, 4.0, -.6), .18: (-1.6, .6, -4.0), .30: (-2.4, -3.4, -3.2), .5: (-2.4, -9, -2)})
    r = (46, 6, 0)
    it.clip("tp_hold", 2, True).rot("right_arm", {0: r, 2: r})
    it.clip("tp_strike", .7).rot("right_arm", {0: r, .2: (72, 22, 0), .42: (72, 22, 0), .7: (170, -10, 14)}).rot("left_arm", {0: (0, 0, 0), .2: (78, -40, 0), .33: (82, -56, 0), .40: (76, -28, 0), .7: (20, 0, 0)})
    it.clip("tp_throw", .5).rot("right_arm", {0: (170, -10, 14), .16: (90, 10, 0), .28: (28, 26, 0), .5: r})
    return it.save()


def tactical_armor_vest():
    """In the player's own space: feet at 0, neck at 24, so the worn vest needs no offset."""
    it = Item("tactical_armor_vest", density=4, seed=3)
    b = it.part("body", None, (0, 24, 0))
    OLIVE, WEB, PLATE = cloth("#4b503d", .4, True), cloth("#33362a", .45), cloth("#43483a", .35, True)
    b.box(-4.35, 13.2, -2.75, 4.35, 22.4, -2.0, OLIVE)                     # front carrier
    b.box(-3.2, 15.8, -3.2, 3.2, 22.0, -2.7, PLATE, mats={"front": label("#43483a", "#8b8f7c", [(.22, .12, .45, 2)], wear=0)})
    b.box(-4.35, 13.2, 2.0, 4.35, 23.0, 2.75, OLIVE)
    b.box(-3.3, 15.4, 2.7, 3.3, 22.4, 3.2, PLATE, mats={"back": label("#43483a", "#a3a690", [(.3, .16, .84, 2)], wear=0)})
    b.mirror(4.0, 13.4, -2.2, 4.6, 17.2, 2.2, WEB)                        # sides
    b.mirror(1.7, 22.2, -2.7, 3.6, 24.45, -1.9, WEB)                      # straps over the shoulders
    b.mirror(1.7, 23.95, -2.6, 3.6, 24.5, 2.6, WEB)
    b.mirror(1.7, 22.8, 1.9, 3.6, 24.45, 2.7, WEB)
    for x in (-3.4, -1.1, 1.2):                                            # magazine pouches
        b.box(x, 13.3, -4.1, x + 2.1, 16.6, -2.9, cloth("#3f4434", .45, True))
        b.box(x - .08, 16.0, -4.2, x + 2.18, 17.0, -2.9, cloth("#363a2c", .45))
        b.box(x + .8, 15.7, -4.28, x + 1.3, 16.1, -4.15, BLACK)
    b.box(-3.9, 18.4, -4.0, -2.3, 21.6, -3.0, cloth("#363a2c", .4))        # radio pouch
    b.box(-3.6, 21.4, -3.8, -2.6, 22.6, -3.2, BLACK)
    b.box(2.3, 19.8, -3.5, 2.9, 21.2, -3.1, gun("#8d2a20", wear=.2))       # tourniquet
    b.box(-4.6, 13.0, -2.9, 4.6, 13.7, 2.9, WEB)
    return it.save()


def ammo(name, build):
    it = Item(name, density=5)
    it.part("root")
    w = it.part("weapon", "root")
    build(w)
    hold(it, (0, 0, 1.2), (34, 20, 0), "root")
    it.clip("fp_idle", 4, True).rot("root", {0: (0, 0, 0), 2: (.5, .2, .4), 4: (0, 0, 0)}).pos("root", {0: (0, 0, 0), 2: (0, .07, 0), 4: (0, 0, 0)})
    it.clip("tp_hold", 2, True).rot("right_arm", {0: (46, 6, 0), 2: (46, 6, 0)})
    return it.save()


def ammo_pistol():
    def build(w):
        w.box(-1.6, .6, -1.5, 1.6, 2.4, .6, label("#6d5a34", "#201a10", [(.25, .1, .8, 1), (.55, .1, .55, 1)], accent=(.78, .92, "#2c2f33")))
        for x in range(4):
            for z in range(3):
                w.box(-1.35 + x * .75, 2.3, -1.3 + z * .65, -.95 + x * .75, 2.85, -.9 + z * .65, brass(), share="round")
        w.box(-1.6, 2.3, -1.75, 1.6, 4.0, -1.5, label("#6d5a34", "#201a10", [(.4, .1, .8, 1)]), rot=(12, 0, 0), pivot=(0, 2.3, -1.5))
    return ammo("ammo_pistol", build)


def ammo_shotgun():
    def build(w):
        w.box(-1.9, .6, -1.6, 1.9, 2.3, .8, label("#7a2a20", "#d9c9a0", [(.2, .1, .7, 2), (.65, .1, .85, 1)]))
        for x in range(4):
            for z in range(2):
                w.box(-1.65 + x * .85, 2.2, -1.35 + z * 1.05, -.95 + x * .85, 2.7, -.65 + z * 1.05, brass(), share="base")
                w.box(-1.6 + x * .85, 2.7, -1.3 + z * 1.05, -1.0 + x * .85, 3.7, -.7 + z * 1.05, gun("#8a221b", edge="#c2574a", wear=.2), share="hull")
    return ammo("ammo_shotgun", build)


def ammo_rifle():
    def build(w):
        L = (("x", .25, 1), ("x", .7, 1))
        side = gun("#474b50", lines=L)
        w.box(-.5, .4, -1.1, .5, 3.2, 1.0, STEEL, rot=(-8, 0, 0), pivot=(0, .4, 0), mats={"left": side, "right": side})
        w.box(-.5, -2.0, -1.12, .5, .7, .98, STEEL, rot=(4, 0, 0), pivot=(0, .4, 0), mats={"left": side, "right": side})
        w.box(-.6, -2.3, -1.3, .6, -1.9, 1.15, DARK, rot=(4, 0, 0), pivot=(0, .4, 0))
        w.box(-.22, 3.2, -.95, .22, 3.5, .8, brass(), rot=(-8, 0, 0), pivot=(0, .4, 0))
        w.box(-.12, 3.45, -1.3, .12, 3.65, .2, gun("#7a4a28", wear=.3), rot=(-8, 0, 0), pivot=(0, .4, 0))
    return ammo("ammo_rifle", build)


def ammo_turret():
    def build(w):
        w.box(-2.3, .2, -1.7, 2.3, 4.2, 1.5, label("#4a5138", "#cfc89a", [(.3, .12, .72, 2), (.6, .12, .5, 1)], accent=(.82, .9, "#c79a1e")))
        w.box(-2.4, 4.1, -1.8, 2.4, 4.7, 1.6, gun("#4a5138", wear=.4))
        w.mirror(1.5, 4.7, -.25, 1.8, 5.3, .15, DARK)
        w.box(-1.8, 5.2, -.3, 1.8, 5.5, .2, DARK)
        for k in range(6):
            w.box(2.3, 3.6 - k * .55, -1.0, 2.75, 4.0 - k * .55, .9, brass(), share="belt")
            w.box(2.35, 3.62 - k * .55, -1.6, 2.7, 3.98 - k * .55, -1.0, gun("#7a4a28", wear=.3), share="bullet")
    return ammo("ammo_turret", build)


ALL = ["improvised_pipe", "heavy_wrench", "crowbar", "flashlight", "handheld_radio", "medical_kit", "emergency_flare", "tactical_armor_vest",
       "ammo_pistol", "ammo_shotgun", "ammo_rifle", "ammo_turret"]
if __name__ == "__main__":
    for n in sys.argv[1:] or ALL:
        globals()[n]()
