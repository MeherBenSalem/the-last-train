"""Pistol, shotgun, assault rifle. Run from the workspace: python tools/modelkit/combat/firearms.py [name]"""
import sys

from surfaces import bore, brass, checker, grooves, gun, light, vents, walnut
from weaponkit import Item

STEEL, DARK, POLY, SILVER = gun("#474b50", wear=0.4), gun("#303337", wear=0.3), gun("#282a2d", edge="#5c5f63", wear=0.25), gun("#8b9095", edge="#d0d4d8", wear=0.5)


def hands(it, right, right_rot, left, left_rot, left_parent="weapon"):
    it.part("arm_right", "weapon", right, right_rot)
    it.part("arm_left", left_parent, left, left_rot)


def pistol():
    it = Item("pistol", density=5)
    it.part("root")
    w = it.part("weapon", "root")
    # frame
    w.box(-.5, .5, -4.5, .5, 1.25, 1.55, POLY)
    w.box(-.42, .35, -4.3, .42, .5, -2.2, grooves("#282a2d", 3))          # rail under the barrel
    w.box(-.13, .25, 1.45, .13, 1.2, 2.05, POLY, rot=(-30, 0, 0), pivot=(0, 1.1, 1.5))  # beavertail
    g = (-13, 0, 0)
    w.box(-.58, -2.75, -.45, .58, .75, 1.25, POLY, rot=g, pivot=(0, 0, 0), mats={"left": checker("#2b2c2f"), "right": checker("#2b2c2f"), "front": grooves("#282a2d", 2, "y"), "back": grooves("#282a2d", 2, "y")})
    w.box(-.13, -.5, -2.35, .13, -.28, -.5, POLY)                          # trigger guard
    w.box(-.13, -.5, -2.35, .13, .55, -2.12, POLY)
    w.mirror(.5, .72, -1.9, .58, .98, -1.1, DARK)                          # slide catch
    # slide
    s = it.part("slide", "weapon")
    s.box(-.56, 1.25, -4.9, .56, 2.15, 1.75, STEEL, mats={"back": gun("#474b50", lines=(("y", .55, 1),)), "left": gun("#474b50", wear=.4, lines=(("x", .16, 1), ("x", .20, 1), ("x", .24, 1), ("x", .28, 1))),
                                                         "right": gun("#474b50", wear=.4, lines=(("x", .72, 1), ("x", .76, 1), ("x", .80, 1), ("x", .84, 1)))})
    s.box(-.42, 2.15, -4.8, .42, 2.28, 1.65, STEEL)
    s.box(.5, 1.55, -1.75, .585, 2.1, .05, SILVER)                         # barrel hood in the ejection port
    s.box(-.1, 2.28, -4.55, .1, 2.56, -4.2, DARK, mats={"back": light("#7dffb0", .8)})
    s.mirror(.14, 2.28, 1.05, .38, 2.58, 1.5, DARK, mats={"back": gun("#3a3d41")})
    b = it.part("barrel", "weapon")
    b.box(-.28, 1.42, -5.15, .28, 1.98, -4.6, SILVER, mats={"front": bore()})
    it.part("trigger", "weapon", (0, .55, -1.05)).box(-.1, -.2, -1.2, .1, .6, -.95, DARK, rot=(-8, 0, 0))
    it.part("hammer", "weapon", (0, 1.25, 1.75)).box(-.13, 1.25, 1.7, .13, 1.95, 1.98, STEEL, rot=(-25, 0, 0), pivot=(0, 1.25, 1.75))
    m = it.part("mag", "weapon")
    m.box(-.42, -2.6, -.3, .42, .6, 1.05, SILVER, rot=g, pivot=(0, 0, 0))
    m.box(-.6, -3.0, -.5, .6, -2.72, 1.3, POLY, rot=g, pivot=(0, 0, 0))
    m.box(-.2, .6, -.25, .2, .8, .75, brass(), rot=g, pivot=(0, 0, 0))
    it.part("muzzle", "weapon", (0, 1.7, -5.3))
    it.part("eject", "slide", (.6, 1.85, -.8))
    it.part("sight", "weapon", (0, 2.5, 1.5))
    hands(it, (.2, -.95, .95), (34, 17, 0), (-.85, -1.25, .15), (36, -34, -8))

    it.clip("fp_idle", 4, True)
    it.rot("root", {0: (0, 0, 0), 2: (.5, .15, .2), 4: (0, 0, 0)}).pos("root", {0: (0, 0, 0), 2: (0, .05, 0), 4: (0, 0, 0)})
    # The recoil of the whole weapon comes from code, so that it follows the shot; here only the parts move.
    it.clip("fp_fire", .3)
    it.pos("slide", {0: (0, 0, 0), .035: (0, 0, 1.9), .07: (0, 0, 1.75), .13: (0, 0, 0)}, smooth=False)
    it.rot("hammer", {0: (0, 0, 0), .035: (-38, 0, 0), .13: (0, 0, 0)}, smooth=False)
    it.rot("trigger", {0: (18, 0, 0), .1: (18, 0, 0), .2: (0, 0, 0)}, smooth=False)
    it.rot("barrel", {0: (0, 0, 0), .04: (2.5, 0, 0), .13: (0, 0, 0)}, smooth=False)
    it.rot("arm_left", {0: (0, 0, 0), .06: (1.5, 0, 2), .3: (0, 0, 0)})

    # 2.0 s. Rounds count at 1.10 s. A reload with a round in the chamber ends at 1.70 s, before the slide is released.
    it.clip("fp_reload", 2.0)
    up, seat = (21, 20, -30), (27, 20, -33)
    it.rot("root", {0: (0, 0, 0), .20: (12, 11, -14), .42: up, .95: (20, 19, -28), 1.10: seat, 1.22: (19, 17, -25), 1.36: (10, 8, -12), 1.50: (8, 5, -8), 1.56: (7, 5, -8), 1.61: (2, 4, -6), 1.75: (2.5, 1, -2), 2.0: (0, 0, 0)})
    it.pos("root", {0: (0, 0, 0), .20: (-.4, 1.2, 0), .42: (-.6, 2.9, -.6), .95: (-.6, 2.8, -.6), 1.10: (-.6, 3.35, -.6), 1.22: (-.6, 2.5, -.4), 1.36: (-.5, 1.0, .1), 1.50: (-.3, .5, .2), 1.56: (-.3, .5, .3), 1.61: (-.3, .35, -.35), 1.75: (-.1, .1, .3), 2.0: (0, 0, 0)})
    it.pos("mag", {0: (0, 0, 0), .24: (0, 0, 0), .34: (0, -1.6, .4), .50: (0, -10, 2.4), .52: (-6, -16, 5), .70: (-3.2, -8.5, 3.0), .90: (-.3, -3.8, .95), 1.03: (0, -1.3, .3), 1.10: (0, 0, 0)}, smooth=False)
    it.rot("mag", {0: (0, 0, 0), .34: (0, 0, 0), .50: (-25, 0, 14), .52: (0, 0, 0), .70: (-16, 8, 16), .90: (-4, 0, 3), 1.03: (0, 0, 0)}, smooth=False)
    it.pos("arm_left", {0: (0, 0, 0), .16: (-.9, -2.2, .8), .36: (-4.5, -9, 4), .54: (-5.2, -14, 5.5), .70: (-2.65, -11.0, 4.1), .90: (.25, -6.35, 2.1), 1.03: (.55, -3.95, 1.45), 1.10: (.55, -2.65, 1.15), 1.18: (.3, -3.1, 1.2),
                        1.32: (-.9, -1.6, .8), 1.46: (-.1, .25, .1), 1.54: (0, 0, 0)}, smooth=False)
    it.rot("arm_left", {0: (0, 0, 0), .36: (8, 6, 8), .70: (10, 10, 18), 1.10: (12, 14, 20), 1.32: (6, 4, 8), 1.50: (0, 0, 0)})
    # Added by the game while the magazine is empty: the slide stays back until 1.56 s of the reload.
    it.clip("fp_empty", .1, "hold_on_last_frame")
    it.pos("slide", {0: (0, 0, 1.7)}, smooth=False)

    it.clip("fp_sprint", .7, True)
    it.rot("root", {0: (-1.5, 0, 0), .175: (1.5, 0, 2), .35: (-1.5, 0, 0), .525: (1.5, 0, -2), .7: (-1.5, 0, 0)})
    tp_gun(it, right=(88, 5, 0), left=(84, -36, 0), reload_left=[(0, (84, -36, 0)), (.35, (30, -10, 0)), (.75, (35, -12, 0)), (1.1, (66, -34, 0)), (1.45, (82, -36, 0)), (2.0, (84, -36, 0))], length=2.0, kick=9)
    return it.save()


def tp_gun(it, right, left, reload_left, length, kick, reload_right=None):
    """Clips for the player's own arms: angles of a hanging arm; +X lifts it forward, +Y turns it left."""
    it.clip("tp_aim", 1, True).rot("right_arm", {0: right}).rot("left_arm", {0: left})
    k = (right[0] + kick, right[1], right[2])
    it.clip("tp_fire", .3).rot("right_arm", {0: right, .05: k, .3: right}).rot("left_arm", {0: left, .05: (left[0] + kick, left[1], left[2]), .3: left})
    it.clip("tp_reload", length).rot("right_arm", reload_right or {0: right, .3: (right[0] - 22, right[1] + 6, 0), length - .4: (right[0] - 22, right[1] + 6, 0), length: right})
    it.rot("left_arm", dict(reload_left))


def assault_rifle():
    it = Item("assault_rifle", density=4)
    it.part("root")
    w = it.part("weapon", "root")
    TAN = gun("#3b3a33", edge="#6f6c60", wear=.3)
    # lower and upper receiver
    w.box(-.62, .55, -5.2, .62, 1.55, 2.3, DARK, mats={"left": gun("#303337", lines=(("y", .85, 1),)), "right": gun("#303337", lines=(("y", .85, 1),))})
    w.box(-.68, 1.55, -5.6, .68, 2.65, 2.1, STEEL)
    w.box(-.5, 2.65, -5.5, .5, 2.74, 1.9, STEEL)
    w.box(-.5, 1.7, 2.1, .5, 2.5, 2.4, DARK)
    w.box(-.72, .0, -4.95, .72, .85, -2.35, DARK)                          # magazine well
    w.box(-.3, 2.65, -12.6, .3, 2.88, 2.0, grooves("#3a3d41", 2, "x"), mats={"left": DARK, "right": DARK})   # rail
    w.box(-.5, -2.9, -.2, .5, .75, 1.3, POLY, rot=(-17, 0, 0), pivot=(0, .3, .4), mats={"left": checker("#2b2c2f"), "right": checker("#2b2c2f"), "front": grooves("#282a2d", 2, "y")})
    w.box(-.13, -.35, -2.5, .13, -.15, -.35, DARK)
    w.box(-.13, -.35, -2.5, .13, .6, -2.3, DARK)
    w.mirror(.6, .75, -.35, .72, 1.05, .25, SILVER)                        # selector
    w.mirror(.6, .9, -2.0, .74, 1.2, -1.5, STEEL)
    # handguard, barrel, front sight
    w.box(-.78, 1.0, -12.4, .78, 2.62, -5.6, TAN, mats={"left": vents("#3b3a33"), "right": vents("#3b3a33"), "down": grooves("#3b3a33", 3)})
    w.box(-.6, .75, -12.0, .6, 1.0, -6.0, TAN)
    w.box(-.3, 1.55, -16.2, .3, 2.15, -12.4, STEEL)
    w.box(-.42, 1.43, -17.6, .42, 2.27, -16.2, DARK, mats={"left": gun("#303337", lines=(("x", .25, 1), ("x", .6, 1))), "right": gun("#303337", lines=(("x", .25, 1), ("x", .6, 1))), "front": bore()})
    w.box(-.4, 1.3, -13.2, .4, 2.75, -12.5, DARK)
    w.box(-.09, 2.75, -13.0, .09, 3.35, -12.75, DARK)
    # stock
    w.box(-.38, 1.35, 2.1, .38, 2.2, 6.4, DARK)
    w.box(-.55, .1, 5.0, .55, 2.35, 9.0, TAN)
    w.box(-.5, -.75, 6.6, .5, .1, 9.0, TAN)
    w.box(-.6, -.85, 9.0, .6, 2.45, 9.45, gun("#151617", wear=.1))
    # red dot sight: an open frame with a floating dot
    w.box(-.55, 2.88, -3.6, .55, 3.25, -1.0, DARK)
    w.mirror(.62, 3.2, -2.9, .82, 4.75, -1.3, DARK)
    w.box(-.82, 4.75, -2.9, .82, 4.95, -1.3, DARK)
    w.box(-.82, 3.05, -2.9, .82, 3.25, -1.3, DARK)
    w.box(-.045, 3.955, -2.85, .045, 4.045, -2.8, light("#ff3524", 1))
    w.box(.82, 3.6, -2.4, 1.05, 4.2, -1.8, STEEL)
    c = it.part("charger", "weapon")
    c.box(-.28, 2.3, -.5, .28, 2.62, 2.75, STEEL)
    c.box(-.6, 2.33, 2.4, .6, 2.62, 2.8, STEEL)
    b = it.part("bolt", "weapon")
    b.box(.62, 1.75, -2.6, .71, 2.35, -.3, SILVER)
    b.box(.6, 1.9, -.75, 1.25, 2.2, -.45, DARK)
    it.part("trigger", "weapon", (0, .55, -1.2)).box(-.1, -.1, -1.35, .1, .65, -1.1, DARK, rot=(-8, 0, 0))
    m = it.part("mag", "weapon")
    m.box(-.45, -2.1, -4.65, .45, .7, -2.6, STEEL, rot=(4, 0, 0), pivot=(0, .5, -3.6), mats={"left": gun("#474b50", lines=(("x", .25, 1), ("x", .7, 1))), "right": gun("#474b50", lines=(("x", .25, 1), ("x", .7, 1)))})
    m.box(-.45, -4.1, -4.95, .45, -1.8, -2.95, STEEL, rot=(15, 0, 0), pivot=(0, -1.9, -3.8), mats={"left": gun("#474b50", lines=(("x", .25, 1), ("x", .7, 1))), "right": gun("#474b50", lines=(("x", .25, 1), ("x", .7, 1)))})
    m.box(-.55, -4.35, -5.05, .55, -4.05, -2.85, DARK, rot=(15, 0, 0), pivot=(0, -1.9, -3.8))
    m.box(-.2, .7, -4.4, .2, .92, -2.8, brass())
    it.part("muzzle", "weapon", (0, 1.85, -17.8))
    it.part("eject", "weapon", (.75, 2.1, -1.4))
    it.part("sight", "weapon", (0, 4.0, -1.3))
    hands(it, (.2, -1.2, .75), (40, 14, 0), (-.3, .25, -8.6), (40, -25, 0))

    it.clip("fp_idle", 4, True)
    it.rot("root", {0: (0, 0, 0), 2: (.35, .1, .15), 4: (0, 0, 0)}).pos("root", {0: (0, 0, 0), 2: (0, .06, 0), 4: (0, 0, 0)})
    it.clip("fp_fire", .2)
    it.pos("bolt", {0: (0, 0, 0), .03: (0, 0, 1.7), .08: (0, 0, 0)}, smooth=False)
    it.rot("trigger", {0: (16, 0, 0), .08: (16, 0, 0), .16: (0, 0, 0)}, smooth=False)
    it.pos("arm_left", {0: (0, 0, 0), .04: (0, .05, .25), .2: (0, 0, 0)})

    # 2.8 s. Rounds count at 1.50 s. With a round in the chamber it ends at 2.30 s, before the bolt is worked.
    it.clip("fp_reload", 2.8)
    up = (15, 13, -24)
    it.rot("root", {0: (0, 0, 0), .22: (8, 8, -13), .48: up, 1.0: (13.5, 12, -22), 1.34: up, 1.50: (19, 14, -27), 1.62: (13, 11, -20), 1.92: (3, 7, -9), 2.12: (4, 8, -11), 2.24: (7, 9, -13), 2.32: (1, 6, -8), 2.55: (1, 2, -3), 2.8: (0, 0, 0)})
    it.pos("root", {0: (0, 0, 0), .22: (-.3, 1.2, -.2), .48: (-.6, 3.4, -1.2), 1.0: (-.6, 3.2, -1.2), 1.34: (-.6, 3.3, -1.2), 1.50: (-.6, 4.0, -1.2), 1.62: (-.6, 3.1, -1.0), 1.92: (-.9, 1.1, -1.4), 2.12: (-.9, 1.0, -1.4), 2.24: (-.9, .9, -.7), 2.32: (-.9, .9, -1.5), 2.55: (-.2, .2, -.3), 2.8: (0, 0, 0)})
    # The hand takes the magazine at 0.36, swaps it below the edge of the view and drives the full one home at 1.50.
    on = (-.2, -3.55, 4.5)
    def with_mag(x, y, z):
        return on[0] + x, on[1] + y, on[2] + z
    mag = {.44: (0, -1.3, .1), .64: (-3.5, -9.5, 3.4), .92: (-3.2, -10, 3.2), 1.12: (-1.6, -5.6, 1.1), 1.32: (0, -1.8, .1), 1.42: (0, -1.2, 0), 1.50: (0, 0, 0)}
    it.pos("mag", {0: (0, 0, 0), .37: (0, 0, 0), **mag}, smooth=False)
    it.rot("mag", {0: (0, 0, 0), .44: (0, 0, 0), .64: (-12, 6, 18), .92: (-12, 6, 18), 1.12: (-14, 4, 10), 1.32: (-6, 0, 0), 1.42: (-2, 0, 0), 1.50: (0, 0, 0)}, smooth=False)
    it.pos("arm_left", {0: (0, 0, 0), .20: (-1.0, -2.6, 2.4), .36: on, **{t: with_mag(*v) for t, v in mag.items()}, 1.58: with_mag(-.3, -.4, .1), 1.74: (-1.4, -1.0, 6.5),
                        1.94: (-.5, 2.6, 10.6), 2.08: (.2, 2.7, 11.3), 2.22: (.2, 2.7, 13.3), 2.28: (-.1, 2.8, 12.6), 2.50: (-1.0, -.6, 4.6), 2.74: (0, 0, 0)}, smooth=False)
    it.rot("arm_left", {0: (0, 0, 0), .36: (4, 2, 12), .64: (4, -4, 20), 1.12: (4, 2, 16), 1.50: (4, 2, 12), 1.94: (12, -10, 0), 2.24: (12, -10, 0), 2.74: (0, 0, 0)})
    it.pos("bolt", {0: (0, 0, 0), 2.08: (0, 0, 0), 2.22: (0, 0, 2.0), 2.27: (0, 0, 2.0), 2.31: (0, 0, 0)}, smooth=False)
    it.pos("charger", {0: (0, 0, 0), 2.08: (0, 0, 0), 2.22: (0, 0, 2.0), 2.27: (0, 0, 2.0), 2.31: (0, 0, 0)}, smooth=False)

    it.clip("fp_empty", .1, "hold_on_last_frame")
    it.pos("bolt", {0: (0, 0, 1.7)}, smooth=False)
    it.clip("fp_sprint", .7, True)
    it.rot("root", {0: (-1.5, 0, -1), .175: (1.2, 0, 1.5), .35: (-1.5, 0, 1), .525: (1.2, 0, -1.5), .7: (-1.5, 0, -1)})
    it.pos("root", {0: (.25, 0, 0), .175: (0, -.3, 0), .35: (-.25, 0, 0), .525: (0, -.3, 0), .7: (.25, 0, 0)})
    tp_gun(it, right=(78, 14, 0), left=(82, -42, 0), reload_left=[(0, (82, -42, 0)), (.45, (48, -34, 0)), (.8, (24, -10, 0)), (1.2, (42, -30, 0)), (1.5, (52, -36, 0)), (2.0, (74, -58, 0)), (2.3, (70, -60, 0)), (2.8, (82, -42, 0))], length=2.8, kick=5)
    return it.save()


def shotgun():
    it = Item("shotgun", density=4)
    it.part("root")
    w = it.part("weapon", "root")
    WOOD = walnut()
    w.box(-.68, .5, -7.2, .68, 2.35, -.6, STEEL, mats={"left": gun("#474b50", lines=(("y", .8, 1),))})
    w.box(-.5, 2.35, -7.1, .5, 2.52, -.7, STEEL)
    w.box(-.3, 2.52, -7.1, .3, 2.62, -.9, grooves("#303337", 2, "x"))
    w.box(-.5, .7, -.6, .5, 2.2, -.25, STEEL)
    w.box(-.3, 1.0, -.25, .3, 1.9, .1, DARK)
    w.mirror(.66, 1.7, -1.9, .74, 2.0, -1.6, SILVER)
    w.box(.6, 1.15, -4.6, .72, 1.95, -2.2, bore())                         # ejection port
    w.box(-.45, .42, -6.4, .45, .52, -3.0, bore())                         # loading gate underneath
    w.box(-.14, -.55, -2.7, .14, -.35, -.4, DARK)
    w.box(-.14, -.55, -2.7, .14, .55, -2.48, DARK)
    # barrel and magazine tube
    w.box(-.36, 1.5, -20.4, .36, 2.22, -7.2, STEEL, mats={"front": bore()})
    w.box(-.42, 1.44, -20.5, .42, 2.28, -19.8, DARK, mats={"front": bore()})
    w.box(-.34, .62, -17.6, .34, 1.3, -7.2, STEEL)
    w.box(-.42, .54, -18.1, .42, 1.38, -17.2, DARK)
    w.box(-.42, .54, -17.0, .42, 2.24, -16.6, DARK)
    w.box(-.09, 2.28, -20.2, .09, 2.74, -19.9, DARK, mats={"back": light("#ffb347", .9)})
    w.mirror(.13, 2.6, -1.6, .32, 2.86, -1.1, DARK)
    # stock
    w.box(-.55, -.95, -.9, .55, 1.05, 3.4, WOOD, rot=(20, 0, 0), pivot=(0, .7, -.8))
    w.box(-.62, -2.2, 2.0, .62, .1, 9.6, WOOD, rot=(7, 0, 0), pivot=(0, -.2, 2.0))
    w.box(-.66, -2.6, 9.4, .66, .15, 9.95, gun("#151617", wear=.1), rot=(7, 0, 0), pivot=(0, -.2, 2.0))
    p = it.part("pump", "weapon")
    p.box(-.78, .3, -14.8, .78, 1.55, -9.6, WOOD, mats={"left": grooved_wood(), "right": grooved_wood(), "down": grooved_wood()})
    p.box(-.5, 1.3, -9.8, .5, 1.45, -7.0, DARK)
    c = it.part("carrier", "weapon")
    c.box(.62, 1.2, -4.5, .7, 1.9, -2.3, SILVER)
    it.part("trigger", "weapon", (0, .5, -1.4)).box(-.1, -.3, -1.55, .1, .6, -1.3, DARK, rot=(-8, 0, 0))
    it.part("muzzle", "weapon", (0, 1.86, -20.7))
    it.part("eject", "weapon", (.75, 1.6, -3.4))
    it.part("sight", "weapon", (0, 2.76, -1.2))
    hands(it, (.15, -.85, .9), (40, 14, 0), (-.25, .15, -12.2), (38, -23, 0))
    sh = it.part("shell", "arm_left", (-.25, .15, -12.2))
    sh.box(-.05, .55, -14.4, .55, 1.15, -12.9, gun("#8a221b", edge="#c2574a", wear=.3))
    sh.box(-.08, .52, -12.9, .58, 1.18, -12.4, brass())

    it.clip("fp_idle", 4, True)
    it.rot("root", {0: (0, 0, 0), 2: (.35, .1, .2), 4: (0, 0, 0)}).pos("root", {0: (0, 0, 0), 2: (0, .06, 0), 4: (0, 0, 0)}).scale("shell", {0: 0})
    it.clip("fp_fire", .3)
    it.rot("trigger", {0: (16, 0, 0), .15: (16, 0, 0), .25: (0, 0, 0)}, smooth=False).scale("shell", {0: 0})
    it.pos("arm_left", {0: (0, 0, 0), .05: (0, .1, .5), .3: (0, 0, 0)})
    # The hand and the fore-end go back together, stop hard, and return.
    it.clip("fp_pump", .55)
    it.scale("shell", {0: 0})
    slide = {0: (0, 0, 0), .06: (0, 0, .2), .19: (0, 0, 3.6), .25: (0, 0, 3.6), .38: (0, 0, 0), .55: (0, 0, 0)}
    it.pos("pump", slide, smooth=False).pos("arm_left", slide, smooth=False)
    it.pos("carrier", {0: (0, 0, 0), .08: (0, 0, 0), .19: (0, 0, 2.0), .27: (0, 0, 2.0), .38: (0, 0, 0)}, smooth=False)
    it.rot("root", {0: (0, 0, 0), .10: (3, -1, 3), .20: (6.5, -2, 6), .27: (6, -2, 6), .38: (-1.5, 0, 1), .46: (.6, 0, 0), .55: (0, 0, 0)})
    it.pos("root", {0: (0, 0, 0), .19: (-.2, -.3, .9), .27: (-.2, -.25, .7), .38: (0, .1, -.4), .55: (0, 0, 0)})
    # 0.00-0.45 raise and turn; 0.45-1.05 one shell, repeated for each; 1.05-1.50 back.
    it.clip("fp_reload", 1.5)
    turned, seated = (15, 14, -44), (17, 14, -45)
    it.rot("root", {0: (0, 0, 0), .2: (9, 8, -24), .45: turned, .66: turned, .80: seated, .90: turned, 1.05: turned, 1.28: (6, 4, -12), 1.5: (0, 0, 0)})
    held = (.4, 3.3, -1.6)
    it.pos("root", {0: (0, 0, 0), .2: (.1, 1.7, -.8), .45: held, .66: held, .80: (.4, 3.55, -1.95), .90: held, 1.05: held, 1.28: (.1, 1.0, -.5), 1.5: (0, 0, 0)})
    fetch, low, gate, home = (-4.5, -8.2, 11.4), (-1.1, -3.2, 10.0), (-.05, -1.75, 9.4), (-.05, -.95, 8.0)
    it.pos("arm_left", {0: (0, 0, 0), .2: (-2.0, -3.6, 5.6), .45: fetch, .62: low, .72: gate, .80: home, .88: (-.9, -2.4, 9.4), 1.05: fetch, 1.28: (-1.4, -2.2, 4.4), 1.5: (0, 0, 0)}, smooth=False)
    it.rot("arm_left", {0: (0, 0, 0), .45: (0, 0, 8), .72: (-6, 6, 14), .90: (-6, 6, 14), 1.05: (0, 0, 8), 1.5: (0, 0, 0)})
    it.scale("shell", {0: 0, .44: 0, .46: 1, .79: 1, .81: 0, 1.5: 0}, smooth=False)
    tp_gun(it, right=(76, 14, 0), left=(80, -42, 0), reload_left=[(0, (80, -42, 0)), (.45, (30, -16, 0)), (.75, (50, -34, 0)), (1.05, (30, -16, 0)), (1.5, (80, -42, 0))], length=1.5, kick=12,
           reload_right={0: (76, 14, 0), .4: (58, 20, 0), 1.1: (58, 20, 0), 1.5: (76, 14, 0)})
    it.clip("tp_pump", .55).rot("right_arm", {0: (76, 14, 0), .2: (80, 14, 0), .55: (76, 14, 0)}).rot("left_arm", {0: (80, -42, 0), .2: (64, -40, 0), .38: (80, -42, 0)})
    return it.save()


def grooved_wood():
    base = walnut()

    def paint(w, h, face, rng):
        p = base(w, h, face, rng)
        for x in range(2, w - 2, 3):
            p[:, x, :3] *= .5
        return p
    return paint


if __name__ == "__main__":
    for n in sys.argv[1:] or ["pistol", "shotgun", "assault_rifle"]:
        globals()[n]()
