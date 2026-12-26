"""The Runner: starved down to sinew, bent forward over long springing legs, jaw torn away, a crest of spurs along the spine."""
from common import Animations, Model, animation, box, loop, paths, wave
from motion import Rig, gait, settle
from paint import GLOW, bone, cloth, dot, flesh, growth, hair, on_face

SKIN = "#8a7667"
RAW = "#6b3a31"


def face(img, g, w, h, rng):
    m = w // 2
    for x, y, tall in ((m - 4, 3, 3), (m + 1, 2, 4)):  # deep sockets, one higher and longer
        dot(img, g, x, y, 3, tall, "#0f0907")
        dot(img, g, x - (x < m), y + tall, 4, 1, "#4a1d17")
        dot(img, g, x + 1, y + tall // 2, 1, 1, "#c4ff8a", 1.0)
        dot(img, g, x + (0 if x > m else 2), y + tall // 2, 1, 1, "#33691c", 0.5)
    dot(img, g, m - 1, 7, 2, 2, "#1a0c0a")
    dot(img, g, m, 0, 1, 3, "#5a231c")  # split brow


def build():
    m = Model("runner", density=2, seed=11)
    skin, sinew, raw = flesh(SKIN, 0.35, 0.5), flesh(SKIN, 0.8, 0.75), flesh(RAW, 0.5, 0.9, wet=0.3)
    chest, nail = flesh(SKIN, 0.7, 0.5, ribs=5), bone("#75694f", 0.7)
    shirt = cloth("#6d2f2a", 0.55, hem=0.55, blood=0.7, seams=(0.5,))
    shorts = cloth("#2c3032", 0.4, hem=0.7, dirt=0.8, stripes=((0.0, 0.1, "#7c7a70", 0),))
    m.bone("root")
    hips = m.bone("hips", "root", (0, 16, 0), (8, 0, 0))
    hips.cube(*box(0, 14.4, 0.2, 5.6, 3.4, 3.8), sinew)
    hips.cube(*box(0, 13.6, 0.2, 5.6, 4.2, 3.8), shorts, inflate=0.5)
    # Trunk bent far forward; the ribs are wider than anything below them.
    belly = m.bone("belly", "hips", (0, 17.2, 0.6), (24, 0, 3))
    belly.cube(*box(0, 16.6, 0.6, 3.8, 5.4, 2.8), sinew)
    belly.cube(*box(0.2, 16.0, -1.0, 2.6, 5.0, 0.9), raw)
    torso = m.bone("torso", "belly", (0, 21.6, 0.6), (14, -4, -5))
    torso.cube(*box(0, 21.0, 0.2, 6.8, 6.6, 5.0), chest)
    torso.cube(*box(0, 22.4, 0.2, 6.8, 5.4, 5.0), shirt, inflate=0.5)
    torso.cube(*box(0, 26.8, 0.9, 5.2, 1.6, 3.6), sinew)
    for i, (h, lean) in enumerate(((1.6, 8), (2.8, 4), (3.8, -6), (3.0, 10), (2.0, 0))):  # spurs
        torso.cube(*box((-0.3, 0.4, -0.2, 0.3, 0)[i], 20.9 + i * 1.45, 2.4 + h / 2, 0.9, 0.9, h + 1.2), bone("#8f8464", 0.6), rot=(-34, lean, 0))
        torso.cube(*box(0, 20.6 + i * 1.45, 2.7, 1.8, 1.2, 0.9), growth(heat=0.9))
    torso.cube(*box(4.1, 25.0, 0.4, 3.0, 3.0, 3.6), growth(heat=0.6), rot=(0, 0, -20))  # the swollen left shoulder
    torso.cube(*box(5.4, 27.0, 0.6, 0.9, 3.4, 0.9), bone(), rot=(-12, 0, -34))
    torso.cube(*box(4.3, 27.4, 1.4, 0.8, 2.4, 0.8), bone(), rot=(-24, 0, -14))

    head = m.bone("head", "torso", (0, 27.2, -0.2), (-40, 6, 7))
    head.cube(*box(0, 26.2, 0.2, 2.6, 3.6, 2.6), raw)
    skull = flesh(SKIN, 0.25, 0.5)
    head.cube(*box(0, 28.6, -2.0, 4.8, 4.8, 5.0), on_face(skull, "north", face))
    head.cube(*box(0.1, 29.4, 1.0, 5.4, 4.6, 4.4), skull)
    head.cube(*box(0, 31.6, -4.6, 5.0, 1.0, 1.0), skull, rot=(-16, 0, -5))  # brow
    head.cube(*box(0, 28.0, -3.7, 4.4, 0.9, 1.4), bone("#a2966c", 0.7))  # upper teeth, no lip to cover them
    for x, l in ((-1.7, 1.3), (-0.6, 0.9), (0.5, 1.6), (1.6, 1.0)):
        head.cube(*box(x, 28.2 - l, -4.0, 0.6, l, 0.5), bone("#a2966c", 0.4))
    lock = hair("#2c211a", 1.0, 0.7)
    for x, z, l, back, side in ((-1.9, 2.6, 7.2, 20, 6), (0.2, 3.3, 9.0, 26, -3), (2.0, 2.4, 6.0, 16, -12), (-2.9, 0.6, 5.2, 8, 10)):
        head.cube(*box(x, 33.6 - l, z, 2.2, l, 0.7), lock, rot=(back, 0, side), pivot=(x, 33.6, z))
    jaw = m.bone("jaw", "head", (0, 28.6, 0.6), (38, 6, -13))  # hangs by one side
    jaw.cube(*box(0.4, 27.2, -2.0, 4.0, 1.1, 4.4), raw)
    jaw.cube(*box(0.4, 28.2, -3.7, 3.4, 0.7, 0.6), bone("#a2966c", 0.8))
    tongue = m.bone("tongue", "jaw", (0.4, 28.2, -2.6), (46, 0, 8))
    tongue.cube(*box(0.4, 27.9, -4.9, 1.5, 0.7, 5.0), flesh("#6d2c2a", 0.6, 0.4, wet=0.4))

    arm(m, "l", 1, skin, sinew, nail, 1.0, shirt)
    arm(m, "r", -1, sinew, raw, nail, 1.18, None)
    for side, s in (("l", 1), ("r", -1)):
        x = 2.0 * s
        leg = m.bone(f"leg_{side}", "hips", (x, 15.6, 0.2), (-44 if s > 0 else -40, 0, 3 * s))
        leg.cube(*box(x, 7.8, 0.2, 2.9, 8.0, 3.4), sinew)
        leg.cube(*box(x, 11.0, 0.2, 2.9, 4.8, 3.4), shorts, inflate=0.5)
        shin = m.bone(f"shin_{side}", f"leg_{side}", (x, 8.2, 0.4), (72, 0, 0))
        shin.cube(*box(x, 1.2, 0.4, 2.0, 7.2, 2.2), skin)
        shin.cube(*box(x, 3.6, 1.4, 1.7, 4.0, 1.5), raw)  # calf
        ankle = m.bone(f"ankle_{side}", f"shin_{side}", (x, 1.5, 0.5), (-56, 0, 0))
        ankle.cube(*box(x, -3.0, 0.5, 1.7, 5.0, 1.8), sinew)
        if s > 0:  # what is left of one shoe
            ankle.cube(*box(x, -3.1, 0.5, 1.7, 3.0, 1.8), cloth("#8c8a80", 0.35, dirt=0.9), inflate=0.5)
        foot = m.bone(f"foot_{side}", f"ankle_{side}", (x, -2.7, 0.4), (20, 5 * s, 0))
        foot.cube(*box(x, -3.5, -0.9, 2.5, 1.3, 3.6), skin if s < 0 else cloth("#8c8a80", 0.12, dirt=0.9))
        for i, dx in enumerate((-0.8, 0.05, 0.85)):
            foot.cube(*box(x + dx, -3.5, -3.2 - 0.3 * (i == 1), 0.6, 0.8, 1.8), nail, rot=(0, -dx * 9, 0))
    m.save(*paths("runner"))


def arm(m, side, s, upper, lower, nail, k, sleeve):
    x = 3.9 * s
    a = m.bone(f"arm_{side}", "torso", (x, 26.0, 0.2), (-22, 0, 12 * s))
    ax = x + 0.6 * s
    a.cube(*box(ax, 26.4 - 8.6 * k, 0.2, 2.0, 8.8 * k, 2.3), upper)
    if sleeve:
        a.cube(*box(ax, 22.4, 0.2, 2.0, 4.2, 2.3), sleeve, inflate=0.5)
    ey = 26.4 - 8.4 * k
    f = m.bone(f"forearm_{side}", f"arm_{side}", (ax, ey, 0.4), (-46, 0, 0))
    f.cube(*box(ax, ey - 8.0 * k, 0.4, 1.7, 8.4 * k, 1.9), lower)
    f.cube(*box(ax + 0.3 * s, ey - 0.6, 1.5, 0.9, 1.2, 2.2), bone("#8f8464", 0.6), rot=(26, 0, 0))  # elbow through the skin
    hy = ey - 7.8 * k
    h = m.bone(f"hand_{side}", f"forearm_{side}", (ax, hy, 0.4), (-18, 0, -6 * s))
    h.cube(*box(ax, hy - 2.0 * k, 0.4, 1.2, 2.3 * k, 2.2 * k), upper)
    for i, dz in enumerate((-0.95, 0, 0.95)):
        lx = 1.0 + 0.25 * (i == 1)
        h.cube(*box(ax, hy - 4.6 * k * lx, 0.4 + dz * k, 0.6, 2.9 * k * lx, 0.6), lower, rot=(dz * 9, 0, 8 * s), pivot=(ax, hy - 1.8 * k, 0.4 + dz * k))
        h.cube(*box(ax + 0.45 * s, hy - 6.8 * k * lx, 0.4 + dz * k, 0.5, 2.5 * k * lx, 0.5), nail, rot=(dz * 9, 0, -10 * s), pivot=(ax, hy - 4.4 * k, 0.4 + dz * k))


FEET = ("foot_l", "foot_r")


def stride_keys(a, clip, L, reach, push, fold, gather=0.0):
    """Two legs of a sprint. gather 0: legs alternate; towards 1 they swing together, as in a bound."""
    for side, ph in (("l", 0.0), ("r", 0.5 - 0.38 * gather)):
        t = lambda f: round(((f + ph) % 1) * L, 4)
        a.rot(clip, f"leg_{side}", loop(dict(sorted({t(0): (-reach, 0, 0), t(0.22): (6, 0, 0), t(0.42): (push, 0, 0), t(0.62): (10, 0, 0), t(0.85): (-reach - 8, 0, 0)}.items())), L))
        a.rot(clip, f"shin_{side}", loop(dict(sorted({t(0): (-36, 0, 0), t(0.22): (-10, 0, 0), t(0.42): (-36, 0, 0), t(0.62): (fold, 0, 0), t(0.85): (4, 0, 0)}.items())), L))
        a.rot(clip, f"ankle_{side}", loop(dict(sorted({t(0): (22, 0, 0), t(0.22): (-10, 0, 0), t(0.42): (34, 0, 0), t(0.62): (22, 0, 0), t(0.85): (4, 0, 0)}.items())), L))
        a.rot(clip, f"foot_{side}", loop(dict(sorted({t(0): (-10, 0, 0), t(0.22): (0, 0, 0), t(0.42): (40, 0, 0), t(0.62): (44, 0, 0), t(0.85): (4, 0, 0)}.items())), L))


def animate():
    a = Animations()
    # ---------------------------------------------------------------- never quite still
    L = 2.4
    a.clip("idle", L, True)
    a.rot("idle", "belly", wave(L, (0, 0, 0), (3, 4, 2)))
    a.rot("idle", "torso", loop({0: (0, 0, 0), 0.5: (5, 7, 2), 0.62: (-3, -9, -4), 1.3: (4, -6, -2), 1.9: (0, 5, 3)}, L))
    a.rot("idle", "head", loop({0: (0, 0, 0), 0.4: (6, 22, -10), 0.5: (-4, -26, 12), 1.1: (-2, -22, 10), 1.2: (5, 6, 16), 1.9: (3, 9, 14), 2.0: (0, -4, 0)}, L))
    a.rot("idle", "jaw", wave(L, (4, 0, 0), (8, 0, 3), 0.3, twice=True))
    a.rot("idle", "tongue", wave(L, (0, 0, 0), (12, 0, 9), 0.1, twice=True))
    a.rot("idle", "arm_l", wave(L, (4, 0, 2), (5, 0, 3), 0.2))
    a.rot("idle", "arm_r", loop({0: (0, 0, 0), 0.55: (-8, 0, -4), 0.65: (6, 0, 2), 1.5: (2, 0, -3)}, L))
    a.rot("idle", "hand_r", loop({0: (0, 0, 0), 0.6: (22, 0, 0), 0.72: (-14, 0, 0), 0.84: (16, 0, 0), 1.0: (0, 0, 0)}, L))
    a.pos("idle", "hips", wave(L, (0, 0, 0), (0.6, 0, 0.4)))
    a.rot("idle", "leg_l", wave(L, (0, 0, 0), (4, 0, 1)))
    a.rot("idle", "shin_l", wave(L, (0, 0, 0), (-6, 0, 0)))
    a.rot("idle", "leg_r", wave(L, (0, 0, 0), (-4, 0, 1)))
    a.rot("idle", "shin_r", wave(L, (0, 0, 0), (6, 0, 0)))
    # ---------------------------------------------------------------- sprint, and the harder gallop beside the train
    for clip, L, lean, gather in (("sprint", 0.46, 12, 0.0), ("chase_train", 0.46, 40, 0.55)):
        a.clip(clip, L, True)
        stride_keys(a, clip, L, 28 + 10 * gather, 62 + 10 * gather, 60, gather)
        a.rot(clip, "hips", wave(L, (lean * 0.4, 0, 0), (5 * gather, -9, 4), 0.05))
        a.rot(clip, "belly", wave(L, (lean * 0.5, 0, 0), (12 * gather, 9, 0), 0.05))
        a.rot(clip, "torso", wave(L, (lean * 0.3, 0, 0), (8 * gather, 12, -5), 0.1))
        a.rot(clip, "head", wave(L, (-lean * 1.05 - 6, 0, 0), (-9 * gather, -12, 4), 0.1))
        a.rot(clip, "jaw", wave(L, (14, 0, 0), (12, 0, 0), 0.3))
        a.rot(clip, "tongue", wave(L, (26, 0, 0), (20, 0, 16), 0.5))
        if gather:  # the arms claw the ground as well
            a.rot(clip, "arm_l", wave(L, (-34, 0, 6), (46, 0, 6), 0.42))
            a.rot(clip, "forearm_l", wave(L, (10, 0, 0), (26, 0, 0), 0.7))
            a.rot(clip, "arm_r", wave(L, (-40, 0, -6), (46, 0, 6), 0.55))
            a.rot(clip, "forearm_r", wave(L, (8, 0, 0), (26, 0, 0), 0.8))
        else:  # thrown out behind like broken wings
            a.rot(clip, "arm_l", wave(L, (52, 0, 16), (24, 0, 8), 0.45))
            a.rot(clip, "forearm_l", wave(L, (14, 0, 0), (18, 0, 0), 0.6))
            a.rot(clip, "arm_r", wave(L, (48, 0, -18), (26, 0, 8), 0.95))
            a.rot(clip, "forearm_r", wave(L, (18, 0, 0), (18, 0, 0), 0.1))
        a.event(clip, 0.03, "step").event(clip, round(L * (0.5 - 0.38 * gather) + 0.02, 3), "step")
    # ---------------------------------------------------------------- the sudden cut to one side
    a.clip("zig_zag_dodge", 0.5)
    a.rot("zig_zag_dodge", "root", {0: (0, 0, 0), 0.12: (0, 14, 26), 0.25: (0, 26, 30), 0.38: (0, 8, 10), 0.5: (0, 0, 0)})
    a.pos("zig_zag_dodge", "root", {0: (0, 0, 0), 0.12: (0, -1.5, 0), 0.25: (0, 0.4, 0), 0.5: (0, 0, 0)})
    a.rot("zig_zag_dodge", "torso", {0: (0, 0, 0), 0.12: (10, 22, -16), 0.3: (4, -20, 10), 0.5: (0, 0, 0)})
    a.rot("zig_zag_dodge", "head", {0: (0, 0, 0), 0.12: (-8, -34, -20), 0.3: (-4, 6, -8), 0.5: (0, 0, 0)})
    a.rot("zig_zag_dodge", "arm_l", {0: (0, 0, 0), 0.14: (-30, 0, 74), 0.32: (20, 0, 40), 0.5: (0, 0, 0)})
    a.rot("zig_zag_dodge", "arm_r", {0: (0, 0, 0), 0.14: (24, 0, -40), 0.32: (-10, 0, -56), 0.5: (0, 0, 0)})
    a.rot("zig_zag_dodge", "leg_l", {0: (0, 0, 0), 0.12: (-10, 0, 22), 0.28: (26, 0, 6), 0.5: (0, 0, 0)})
    a.rot("zig_zag_dodge", "shin_l", {0: (0, 0, 0), 0.12: (24, 0, 0), 0.28: (-36, 0, 0), 0.5: (0, 0, 0)})
    a.rot("zig_zag_dodge", "leg_r", {0: (0, 0, 0), 0.12: (30, 0, -26), 0.28: (-24, 0, -10), 0.5: (0, 0, 0)})
    a.rot("zig_zag_dodge", "shin_r", {0: (0, 0, 0), 0.12: (-44, 0, 0), 0.28: (20, 0, 0), 0.5: (0, 0, 0)})
    a.event("zig_zag_dodge", 0.1, "scrape")
    # ---------------------------------------------------------------- the leap: deep crouch, full stretch, all four limbs taking the fall
    a.clip("leap_attack", 1.15)
    def both(bone_, keys, spread=0):
        a.rot("leap_attack", f"{bone_}_l", keys)
        a.rot("leap_attack", f"{bone_}_r", {t: (x, -y, -z - spread) for t, (x, y, z) in keys.items()})
    both("leg", {0: (0, 0, 0), 0.22: (-30, 0, 8), 0.36: (-34, 0, 8), 0.46: (72, 0, 4), 0.62: (66, 0, 8), 0.8: (-26, 0, 10), 0.9: (-34, 0, 12), 1.15: (0, 0, 0)})
    both("shin", {0: (0, 0, 0), 0.22: (34, 0, 0), 0.36: (40, 0, 0), 0.46: (-56, 0, 0), 0.62: (-16, 0, 0), 0.8: (0, 0, 0), 0.9: (36, 0, 0), 1.15: (0, 0, 0)})
    both("ankle", {0: (0, 0, 0), 0.3: (-14, 0, 0), 0.46: (44, 0, 0), 0.62: (40, 0, 0), 0.82: (0, 0, 0), 0.9: (-14, 0, 0), 1.15: (0, 0, 0)})
    both("arm", {0: (0, 0, 0), 0.24: (62, 0, 18), 0.36: (68, 0, 20), 0.5: (-112, 0, 6), 0.7: (-104, 0, 0), 0.8: (-70, 0, 4), 0.92: (-34, 0, 14), 1.15: (0, 0, 0)}, 6)
    both("forearm", {0: (0, 0, 0), 0.3: (20, 0, 0), 0.5: (34, 0, 0), 0.7: (26, 0, 0), 0.85: (14, 0, 0), 1.15: (0, 0, 0)})
    both("hand", {0: (0, 0, 0), 0.5: (32, 0, 0), 0.72: (30, 0, 0), 0.8: (-40, 0, 0), 1.15: (0, 0, 0)})
    a.rot("leap_attack", "belly", {0: (0, 0, 0), 0.3: (22, 0, 0), 0.46: (-14, 0, 0), 0.62: (-6, 0, 0), 0.82: (18, 0, 0), 1.15: (0, 0, 0)})
    a.rot("leap_attack", "torso", {0: (0, 0, 0), 0.3: (14, 0, 0), 0.5: (-10, 0, 0), 0.82: (12, 0, 0), 1.15: (0, 0, 0)})
    a.rot("leap_attack", "head", {0: (0, 0, 0), 0.3: (-34, 0, 0), 0.5: (-14, 0, 0), 0.7: (-20, 0, 0), 0.84: (-30, 0, 0), 1.15: (0, 0, 0)})
    a.rot("leap_attack", "jaw", {0: (0, 0, 0), 0.34: (4, 0, 0), 0.5: (34, 0, 0), 0.72: (36, 0, 0), 0.8: (-14, 0, 0), 1.15: (0, 0, 0)})
    a.rot("leap_attack", "root", {0: (0, 0, 0), 0.36: (0, 0, 0), 0.48: (10, 0, 0), 0.66: (18, 0, 0), 0.82: (0, 0, 0), 1.15: (0, 0, 0)})
    a.event("leap_attack", 0.4, "leap").event("leap_attack", 0.8, "land")
    # ---------------------------------------------------------------- raking blow at close range
    a.clip("claw_attack", 0.7)
    a.rot("claw_attack", "torso", {0: (0, 0, 0), 0.2: (-14, 26, 8), 0.28: (-15, 28, 9), 0.38: (16, -30, -8), 0.5: (12, -24, -6), 0.7: (0, 0, 0)})
    a.rot("claw_attack", "arm_l", {0: (0, 0, 0), 0.2: (-88, 0, -34), 0.28: (-94, 0, -40), 0.38: (-52, -36, -24), 0.5: (-20, -34, -14), 0.7: (0, 0, 0)})
    a.rot("claw_attack", "forearm_l", {0: (0, 0, 0), 0.24: (-30, 0, 0), 0.38: (38, 0, 0), 0.7: (0, 0, 0)})
    a.rot("claw_attack", "hand_l", {0: (0, 0, 0), 0.26: (36, 0, 0), 0.38: (-30, 0, 0), 0.7: (0, 0, 0)})
    a.rot("claw_attack", "arm_r", {0: (0, 0, 0), 0.24: (-14, 0, -20), 0.38: (44, 0, -30), 0.7: (0, 0, 0)})
    a.rot("claw_attack", "head", {0: (0, 0, 0), 0.24: (4, -24, -6), 0.38: (-14, 26, 8), 0.7: (0, 0, 0)})
    a.rot("claw_attack", "jaw", {0: (0, 0, 0), 0.3: (20, 0, 0), 0.4: (-10, 0, 0), 0.7: (0, 0, 0)})
    a.rot("claw_attack", "leg_l", {0: (0, 0, 0), 0.26: (10, 0, 0), 0.38: (-14, 0, 0), 0.7: (0, 0, 0)})
    a.rot("claw_attack", "leg_r", {0: (0, 0, 0), 0.26: (-10, 0, 0), 0.38: (16, 0, 0), 0.7: (0, 0, 0)})
    a.event("claw_attack", 0.35, "hit")
    # ---------------------------------------------------------------- throwing itself at a door, shoulder first
    a.clip("batter", 0.75)
    a.rot("batter", "torso", {0: (0, 0, 0), 0.22: (-16, 30, 8), 0.32: (-18, 34, 9), 0.42: (10, -26, -20), 0.52: (4, -20, -16), 0.75: (0, 0, 0)})
    a.pos("batter", "hips", {0: (0, 0, 0), 0.3: (0, -1.2, 3.2), 0.42: (0, 0.2, -3.0), 0.5: (0, 0, -2.0), 0.75: (0, 0, 0)})
    a.rot("batter", "arm_l", {0: (0, 0, 0), 0.3: (20, 0, 10), 0.42: (-24, 0, 34), 0.75: (0, 0, 0)})
    a.rot("batter", "forearm_l", {0: (0, 0, 0), 0.42: (-60, 0, 0), 0.75: (0, 0, 0)})
    a.rot("batter", "arm_r", {0: (0, 0, 0), 0.3: (-46, 0, -10), 0.42: (34, 0, -20), 0.75: (0, 0, 0)})
    a.rot("batter", "head", {0: (0, 0, 0), 0.3: (6, -26, -8), 0.42: (10, 24, 20), 0.55: (-10, 10, 8), 0.75: (0, 0, 0)})
    a.rot("batter", "leg_l", {0: (0, 0, 0), 0.3: (-14, 0, 0), 0.42: (26, 0, 0), 0.75: (0, 0, 0)})
    a.rot("batter", "leg_r", {0: (0, 0, 0), 0.3: (16, 0, 0), 0.42: (34, 0, 0), 0.75: (0, 0, 0)})
    a.event("batter", 0.4, "bash")
    # ---------------------------------------------------------------- up the side of a carriage in bounds
    L = 0.56
    a.clip("climb_side", L, True)
    a.rot("climb_side", "hips", wave(L, (-24, 0, 0), (4, 0, 8)))
    a.rot("climb_side", "belly", wave(L, (-22, 0, 0), (5, 0, -7)))
    a.rot("climb_side", "torso", wave(L, (-10, 0, 0), (0, 9, 6)))
    a.rot("climb_side", "head", wave(L, (0, 0, 0), (4, -10, 6), 0.25))
    a.rot("climb_side", "jaw", wave(L, (12, 0, 0), (9, 0, 0), 0.4))
    a.rot("climb_side", "arm_l", loop({0: (-122, 0, -8), 0.22: (-50, 0, 6), 0.3: (-46, 0, 14), 0.44: (-96, 0, -12)}, L))
    a.rot("climb_side", "forearm_l", loop({0: (34, 0, 0), 0.22: (-10, 0, 0), 0.3: (-14, 0, 0), 0.44: (-22, 0, 0)}, L))
    a.rot("climb_side", "arm_r", loop({0: (-48, 0, -10), 0.16: (-92, 0, 12), 0.28: (-120, 0, 8), 0.5: (-52, 0, -6)}, L))
    a.rot("climb_side", "forearm_r", loop({0: (-12, 0, 0), 0.16: (-22, 0, 0), 0.28: (34, 0, 0), 0.5: (-8, 0, 0)}, L))
    a.rot("climb_side", "leg_l", wave(L, (-14, 0, 14), (34, 0, 4), 0.5))
    a.rot("climb_side", "shin_l", wave(L, (14, 0, 0), (26, 0, 0), 0.0))
    a.rot("climb_side", "leg_r", wave(L, (-14, 0, -14), (34, 0, 4), 0.0))
    a.rot("climb_side", "shin_r", wave(L, (14, 0, 0), (26, 0, 0), 0.5))
    a.event("climb_side", 0.02, "grab").event("climb_side", 0.29, "grab")
    # ---------------------------------------------------------------- hurt, dying at full speed
    a.clip("stagger", 0.6)
    a.rot("stagger", "torso", {0: (0, 0, 0), 0.08: (-34, -20, -14), 0.28: (-16, -10, -8), 0.6: (0, 0, 0)})
    a.rot("stagger", "head", {0: (0, 0, 0), 0.07: (-28, 24, 18), 0.3: (18, -8, -6), 0.6: (0, 0, 0)})
    a.rot("stagger", "arm_l", {0: (0, 0, 0), 0.1: (-50, 0, 50), 0.35: (10, 0, 20), 0.6: (0, 0, 0)})
    a.rot("stagger", "arm_r", {0: (0, 0, 0), 0.1: (-36, 0, -58), 0.35: (16, 0, -18), 0.6: (0, 0, 0)})
    a.pos("stagger", "hips", {0: (0, 0, 0), 0.1: (-0.8, 0, 3), 0.3: (-0.4, 0, 1.4), 0.6: (0, 0, 0)})
    a.rot("stagger", "leg_l", {0: (0, 0, 0), 0.12: (26, 0, 4), 0.3: (10, 0, 2), 0.6: (0, 0, 0)})
    a.rot("stagger", "leg_r", {0: (0, 0, 0), 0.12: (-22, 0, -6), 0.3: (-8, 0, -2), 0.6: (0, 0, 0)})
    a.event("stagger", 0.12, "step")

    a.clip("death", 1.25, "hold_on_last_frame")
    a.rot("death", "root", {0: (0, 0, 0), 0.14: (20, 0, 0), 0.36: (66, 4, 0), 0.52: (82, 12, 0), 0.7: (76, 24, 0), 0.8: (84, 28, 0), 0.9: (82, 30, 0), 1.25: (83, 30, 0)})
    a.rot("death", "hips", {0: (0, 0, 0), 0.3: (0, 0, 0), 0.52: (0, 50, 0), 0.7: (0, 104, 0), 0.8: (0, 116, 0), 0.92: (0, 110, 0), 1.25: (0, 110, 0)})
    a.rot("death", "belly", {0: (0, 0, 0), 0.2: (24, 0, 0), 0.6: (-18, 0, 0), 0.8: (4, 0, 0), 1.25: (6, 0, 0)})
    a.rot("death", "torso", {0: (0, 0, 0), 0.2: (10, 14, 0), 0.6: (-14, -12, 6), 0.85: (0, -8, 4), 1.25: (0, -8, 4)})
    a.rot("death", "head", {0: (0, 0, 0), 0.12: (-20, 0, 0), 0.4: (40, 0, 14), 0.7: (20, -20, 20), 0.85: (34, -12, 22), 1.25: (34, -12, 22)})
    a.rot("death", "arm_l", {0: (0, 0, 0), 0.2: (-80, 0, 20), 0.5: (20, 0, 60), 0.75: (-20, 0, 24), 0.9: (-30, 0, 4), 1.25: (-30, 0, 2)})
    a.rot("death", "arm_r", {0: (0, 0, 0), 0.2: (-60, 0, -30), 0.5: (-30, 0, -20), 0.75: (-52, 0, -4), 1.25: (-56, 0, 0)})
    a.rot("death", "leg_l", {0: (0, 0, 0), 0.2: (40, 0, 0), 0.5: (-20, 0, 10), 0.8: (24, 0, 2), 1.25: (22, 0, 0)})
    a.rot("death", "shin_l", {0: (0, 0, 0), 0.3: (30, 0, 0), 0.8: (-10, 0, 0), 1.25: (-8, 0, 0)})
    a.rot("death", "leg_r", {0: (0, 0, 0), 0.2: (-20, 0, 0), 0.5: (36, 0, -10), 0.8: (-14, 0, -2), 1.25: (-16, 0, 0)})
    a.rot("death", "shin_r", {0: (0, 0, 0), 0.3: (20, 0, 0), 0.8: (28, 0, 0), 1.25: (30, 0, 0)})
    a.event("death", 0.34, "fall").event("death", 0.7, "fall")

    rig = Rig(paths("runner")[0])
    for clip in ("idle", "claw_attack", "batter", "stagger"):
        settle(a, rig, clip, names=FEET)
    settle(a, rig, "zig_zag_dodge", {0: 0, 0.12: 0, 0.25: 1.6, 0.36: 0, 0.5: 0}, names=FEET)
    settle(a, rig, "sprint", {0: 0.4, 0.07: 0, 0.17: 0.3, 0.2: 2.0, 0.23: 0.4, 0.3: 0, 0.4: 0.3, 0.43: 2.0, 0.46: 0.4}, names=FEET)
    settle(a, rig, "chase_train", {0: 0.4, 0.08: 0, 0.2: 0.3, 0.32: 3.4, 0.4: 2.0, 0.44: 0.4}, names=FEET)
    settle(a, rig, "leap_attack", names=("foot_l", "foot_r", "hand_l", "hand_r"))
    settle(a, rig, "death", names=("hips", "belly", "torso", "head", "leg_l", "leg_r", "shin_l", "shin_r"), depth=0.5)
    print("sprint", gait(a, rig, "sprint", FEET), "chase", gait(a, rig, "chase_train", FEET), "climb", gait(a, rig, "climb_side", ("hand_l", "hand_r"), axis=1, away=1))
    a.save(animation("runner"))


if __name__ == "__main__":
    build()
    animate()
