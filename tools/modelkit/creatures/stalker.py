"""The Stalker: three and a half blocks of patience. Bark-dark, far too thin, ribs grown outwards like antlers, a pale face with nothing in it but two points of light."""
import numpy as np

from common import Animations, Model, animation, box, loop, paths, wave
from motion import Rig, gait, rot, settle
from paint import bone, cloth, dot, growth, hexc, mix, noise, on_face, fill, grain, rgba, shade_edges

EYE = "#eaffdc"
FEET = ("foot_l", "foot_r")


def bark(color="#302f2b", crack=0.35, pale=0.0):
    """Skin like wet wood: long upright grain, lighter ridges, a few splits with a dull green depth."""
    c = hexc(color)

    def paint(w, h, face, rng):
        flat = face in ("up", "down")
        grainy = np.repeat(noise(w, 1, 1.5, rng, 2), h, 0) if not flat else noise(w, h, 3, rng, 2)
        n = 0.55 * grainy + 0.45 * noise(w, h, 6, rng, 3)
        v = c * (0.45 + 1.15 * n[..., None])
        v = mix(v, fill(w, h, "#6d6a5c"), np.clip(noise(w, h, 7, rng) * 2 - 1.25 + pale, 0, 0.75))
        v = mix(v, fill(w, h, "#27331f"), np.clip(noise(w, h, 5, rng) * 2 - 1.2, 0, 0.6))
        split = np.zeros((h, w))
        for _ in range(rng.binomial(3, crack)):
            x, y = int(rng.integers(0, max(1, w))), int(rng.integers(0, max(1, h // 2)))
            for k in range(int(rng.integers(3, max(4, h // 2 + 3)))):
                if y + k < h and 0 <= x < w:
                    split[y + k, x] = 1
                x += int(rng.integers(-1, 2)) if rng.random() < 0.25 else 0
        v = np.where(split[..., None] > 0, hexc("#0c0d0a")[None, None], v)
        v = shade_edges(v + grain(w, h, rng, 0.015)[..., None], 0.05, 0.2, face)
        return rgba(v)
    return paint


def face(img, g, w, h, rng):
    m = w // 2
    for x, y in ((m - 4, 6), (m + 1, 5)):
        dot(img, g, x, y - 1, 3, 5, "#0a0a09")
        dot(img, g, x + (x < m), y + 4, 2, 3, "#35332c")  # stained below, as if it had wept
        dot(img, g, x + 1, y + 1, 1, 1, EYE, 1.0)
    for y in range(h - 8, h):  # the seam where the face opens
        dot(img, g, m - (y % 3 == 0), y, 1, 1, "#14120f")


def build():
    m = Model("stalker", density=2, seed=37)
    skin, limb_, dark, mask = bark(), bark("#2a2a27", 0.5), bark("#1d1d1b", 0.2), bark("#8d8874", 0.25, 0.2)
    antler, rag = bone("#57503f", 0.25), cloth("#1f211f", 0.5, hem=0.8, dirt=0.7, blood=0.1)
    m.bone("root")
    hips = m.bone("hips", "root", (0, 26, 0), (4, 0, 0))
    hips.cube(*box(0, 24.6, 0.2, 5.4, 3.0, 3.4), skin)
    hips.cube(*box(1.9, 26.4, 0.2, 1.8, 2.2, 2.6), limb_, rot=(0, 0, -24))
    hips.cube(*box(-1.9, 26.4, 0.2, 1.8, 2.6, 2.6), limb_, rot=(0, 0, 20))
    waist = m.bone("waist", "hips", (0, 27, 0.6), (14, 0, 2))
    waist.cube(*box(0, 26.6, 0.8, 2.4, 8.2, 2.2), dark)
    for i in range(4):
        waist.cube(*box(0, 27.4 + i * 1.9, 2.0, 1.5, 0.9, 1.2), antler, rot=(-18, 0, 0))
    cage = m.bone("ribcage", "waist", (0, 34.4, 0.6), (12, -3, -3))
    cage.cube(*box(0, 34.0, 1.8, 2.2, 11.6, 2.0), dark)
    cage.cube(*box(0.4, 36.2, -0.6, 3.0, 5.2, 2.6), growth(heat=0.35, base="#25301c"))  # dull light behind the bars
    for i, (w, d) in enumerate(((5.0, 3.4), (6.4, 4.2), (7.2, 4.8), (6.8, 4.6))):  # a cage of separate ribs, open in front
        y = 35.0 + i * 2.3
        for s in (1, -1):
            if (i, s) == (1, -1):
                cage.cube(*box(-w / 2, y, 1.0, 0.9, 1.0, 2.2), antler, rot=(6, 0, 0))  # snapped
                continue
            cage.cube(*box(s * w / 2, y, -0.4, 0.9, 1.1, d + 1.0), limb_, rot=(12, 0, 0), pivot=(0, y, 2))
            cage.cube(*box(s * (w / 2 - 1.2), y, 2.0, w / 2 - 0.4, 1.1, 1.0), limb_)
            cage.cube(*box(s * (w / 2 - 1.0), y - 0.9, -0.4 - d / 2, 2.4, 0.9, 0.9), limb_, rot=(0, 0, -12 * s))
    cage.cube(*box(0, 43.8, 0.8, 9.0, 2.0, 3.4), skin)
    cage.cube(*box(3.6, 45.0, 0.8, 3.4, 1.4, 2.8), limb_, rot=(0, 0, -16))
    # Ribs that kept growing, out through the back: every one with its own length, two of them forked.
    for s, y, z, l1, l2, a1, a2, fork in ((1, 43.0, 2.2, 7.5, 8.0, 42, 70, 1), (1, 40.4, 2.4, 6.0, 5.5, 22, 48, 0), (1, 37.6, 2.4, 4.6, 3.2, 4, 26, 0),
                                          (-1, 43.4, 2.2, 6.4, 9.5, 50, 82, 1), (-1, 40.8, 2.4, 7.0, 3.0, 26, 60, 0), (-1, 38.2, 2.4, 3.4, 4.0, 2, 34, 0)):
        rib(cage, s, y, z, l1, l2, a1, a2, fork, antler)
    for x, z, w, l, r in ((3.2, 2.9, 3.4, 15.0, (5, 0, 5)), (-2.8, 3.1, 4.0, 19.0, (7, 0, -4)), (0.4, 3.3, 3.0, 12.0, (4, 0, 0))):
        cage.cube(*box(x, 45.0 - l, z, w, l, 0.5), rag, rot=r, pivot=(x, 45.0, z))

    neck = m.bone("neck", "ribcage", (0, 45.4, 0.6), (26, 0, 5))
    neck.cube(*box(0, 45.0, 0.6, 1.9, 5.4, 2.0), dark)
    head = m.bone("head", "neck", (0, 50.0, 0.4), (-50, 6, 11))
    head.cube(*box(0, 49.4, -1.4, 4.4, 8.6, 4.4), on_face(mask, "north", face))
    head.cube(*box(0, 52.0, 1.4, 4.8, 5.4, 3.4), skin)
    head.cube(*box(0, 57.6, -0.6, 3.4, 1.0, 3.8), mask)
    for x, l, a in ((1.8, 5.4, -30), (-1.6, 3.4, 26), (-2.0, 6.6, 44)):  # bare twigs, or horns
        head.cube(*box(x, 56.8, 0.6, 0.7, l, 0.7), antler, rot=(-18, 0, a), pivot=(x, 57.0, 0.6))
    for side, s in (("l", 1), ("r", -1)):  # the lower face parts sideways
        jaw = m.bone(f"jaw_{side}", "head", (1.9 * s, 49.6, -2.0), (0, 0, 0))
        jaw.cube((0.05 if s > 0 else -2.15, 47.4, -3.7), (2.1, 3.0, 2.8), mask)
        for y in (47.7, 48.7, 49.6):
            jaw.cube(*box(0.35 * s, y, -3.2, 1.1, 0.35, 0.6), antler)
        throat = growth(heat=0.5, base="#1b2415")
        if s > 0:
            head.cube(*box(0, 48.2, -1.6, 2.4, 2.4, 1.6), throat)

    arm(m, "l", 1, 1.0, limb_, skin, dark, antler)
    arm(m, "r", -1, 1.13, skin, limb_, dark, antler)
    for side, s in (("l", 1), ("r", -1)):
        x = 1.9 * s
        leg = m.bone(f"leg_{side}", "hips", (x, 25.4, 0.2), (-24 if s > 0 else -16, 0, 2.5 * s))
        leg.cube(*box(x, 12.6, 0.2, 1.9, 13.2, 2.3), limb_)
        leg.cube(*box(x, 19.6, 0.3, 2.5, 5.2, 2.9), skin)
        shin = m.bone(f"shin_{side}", f"leg_{side}", (x, 13.0, 0.4), (40 if s > 0 else 30, 0, 0))
        shin.cube(*box(x, 0.8, 0.4, 1.5, 12.6, 1.7), skin)
        shin.cube(*box(x, 12.2, -0.7, 1.8, 1.8, 1.2), antler)
        foot = m.bone(f"foot_{side}", f"shin_{side}", (x, 1.2, 0.4), (-20 if s > 0 else -18, 4 * s, 0))
        foot.cube(*box(x, 0, -1.2, 1.9, 1.2, 4.2), dark)
        for dx in (-0.8, 0.0, 0.8):
            foot.cube(*box(x + dx, 0, -4.4, 0.5, 0.7, 3.2), antler, rot=(0, -dx * 14, 0), pivot=(x + dx, 0, -3))
        foot.cube(*box(x, 0.2, 2.0, 0.5, 0.6, 2.4), antler)
    m.save(*paths("stalker"))


def rib(b, s, y, z, l1, l2, a1, a2, fork, mat):
    """Pieces that make a curve outwards, back and up. Each starts exactly where the one before it ends."""
    def piece(at, length, thick, turn, lift):
        x, y0, z0 = at
        b.cube((x if s > 0 else x - length, y0 - thick / 2, z0 - thick / 2), (length, thick, thick), mat, rot=(0, turn * s, lift * s), pivot=at)
        return tuple(np.array(at) + rot(0, turn * s, lift * s) @ np.array((s * (length - thick * 0.4), 0, 0)))
    elbow = piece((s * 0.6, y, z), l1, 1.1, -34, a1)
    tip = piece(elbow, l2 * 0.6, 0.85, -12, (a1 + a2) / 2)
    piece(tip, l2 * 0.6, 0.55, 14, a2)
    if fork:
        piece(tip, l2 * 0.4, 0.5, -30, a2 - 58)


def arm(m, side, s, k, upper, lower, hand_, nail):
    x = 5.0 * s
    a = m.bone(f"arm_{side}", "ribcage", (4.6 * s, 44.8, 0.6), (-30, 0, 9 * s))
    a.cube(*box(x, 44.8 - 12.6 * k, 0.6, 1.6, 12.8 * k, 1.8), upper)
    a.cube(*box(x, 42.0, 0.6, 2.2, 3.4, 2.4), upper)
    ey = 44.8 - 12.4 * k
    f = m.bone(f"forearm_{side}", f"arm_{side}", (x, ey, 0.8), (-22, 0, 0))
    f.cube(*box(x, ey - 13.4 * k, 0.8, 1.3, 13.8 * k, 1.5), lower)
    f.cube(*box(x, ey - 0.8, 2.2, 0.7, 0.9, 2.8), nail, rot=(24, 0, 0))
    hy = ey - 13.2 * k
    h = m.bone(f"hand_{side}", f"forearm_{side}", (x, hy, 0.8), (10, 0, -4 * s))
    h.cube(*box(x, hy - 2.4 * k, 0.8, 1.0, 2.6 * k, 2.4 * k), hand_)
    for i, dz in enumerate((-1.0, -0.3, 0.4, 1.0)):
        l = (4.2, 5.2, 4.8, 3.6)[i] * k
        h.cube(*box(x, hy - 2.0 * k - l, 0.8 + dz * k, 0.5, l, 0.5), hand_, rot=(dz * 8, 0, 5 * s), pivot=(x, hy - 2.0 * k, 0.8 + dz * k))
        h.cube(*box(x + 0.4 * s, hy - 1.6 * k - l * 1.8, 0.8 + dz * k, 0.36, l * 0.9, 0.36), nail, rot=(dz * 8, 0, -3 * s), pivot=(x, hy - 2.0 * k - l, 0.8 + dz * k))


def animate():
    a = Animations()
    # ---------------------------------------------------------------- watching: a tree, except that the head follows
    L = 7.0
    a.clip("idle_watch", L, True)
    a.rot("idle_watch", "ribcage", wave(L, (0, 0, 0), (1.2, 0, 0.8)))
    a.rot("idle_watch", "head", loop({0: (0, 0, 0), 3.0: (0, 0, 2), 4.4: (2, 0, 26), 5.8: (2, 0, 27), 6.6: (0, 0, 4)}, L))  # tilts slowly, as if puzzled
    a.rot("idle_watch", "arm_l", wave(L, (0, 0, 0), (1.5, 0, 0.6), 0.2))
    a.rot("idle_watch", "arm_r", wave(L, (0, 0, 0), (1.5, 0, 0.6), 0.7))
    a.rot("idle_watch", "hand_r", loop({0: (0, 0, 0), 2.0: (0, 0, 0), 2.5: (-14, 0, 0), 3.2: (4, 0, 0), 3.8: (0, 0, 0)}, L))
    # ---------------------------------------------------------------- slow wading steps, the head held perfectly level
    L = 1.9
    a.clip("stalk_slow", L, True)
    for side, ph in (("l", 0.0), ("r", 0.5)):
        t = lambda f: round(((f + ph) % 1) * L, 4)
        off = 0 if side == "l" else -8
        a.rot("stalk_slow", f"leg_{side}", loop(dict(sorted({t(0): (-14 + off, 0, 0), t(0.28): (14 + off, 0, 0), t(0.55): (40 + off, 0, 0), t(0.68): (12 + off, 0, 0), t(0.82): (-34 + off, 0, 0), t(0.93): (-26 + off, 0, 0)}.items())), L))
        a.rot("stalk_slow", f"shin_{side}", loop(dict(sorted({t(0): (-26, 0, 0), t(0.28): (-22, 0, 0), t(0.55): (-12, 0, 0), t(0.68): (44, 0, 0), t(0.82): (48, 0, 0), t(0.93): (-8, 0, 0)}.items())), L))
        a.rot("stalk_slow", f"foot_{side}", loop(dict(sorted({t(0): (6, 0, 0), t(0.28): (10, 0, 0), t(0.55): (28, 0, 0), t(0.68): (46, 0, 0), t(0.82): (20, 0, 0), t(0.93): (0, 0, 0)}.items())), L))
    a.rot("stalk_slow", "hips", wave(L, (4, 0, 0), (0, -6, 3)))
    a.rot("stalk_slow", "ribcage", wave(L, (6, 0, 0), (0, 9, -3), 0.03))
    a.rot("stalk_slow", "neck", wave(L, (0, 0, 0), (2, -2, 0), 0.1, twice=True))
    a.rot("stalk_slow", "head", wave(L, (-10, 0, 0), (0, -2, 0)))
    a.rot("stalk_slow", "arm_l", wave(L, (-12, 0, 4), (12, 0, 2), 0.5))
    a.rot("stalk_slow", "forearm_l", wave(L, (-16, 0, 0), (8, 0, 0), 0.4))
    a.rot("stalk_slow", "arm_r", wave(L, (-14, 0, -4), (12, 0, 2), 0.0))
    a.rot("stalk_slow", "forearm_r", wave(L, (-18, 0, 0), (8, 0, 0), 0.9))
    a.event("stalk_slow", 0.02, "step").event("stalk_slow", 0.97, "step")
    # ---------------------------------------------------------------- the rush
    L = 0.7
    a.clip("lunge_sprint", L, True)
    for side, ph in (("l", 0.0), ("r", 0.5)):
        t = lambda f: round(((f + ph) % 1) * L, 4)
        a.rot("lunge_sprint", f"leg_{side}", loop(dict(sorted({t(0): (-24, 0, 0), t(0.2): (14, 0, 0), t(0.42): (62, 0, 0), t(0.62): (20, 0, 0), t(0.84): (-44, 0, 0)}.items())), L))
        a.rot("lunge_sprint", f"shin_{side}", loop(dict(sorted({t(0): (-24, 0, 0), t(0.2): (-14, 0, 0), t(0.42): (-20, 0, 0), t(0.62): (56, 0, 0), t(0.84): (28, 0, 0)}.items())), L))
        a.rot("lunge_sprint", f"foot_{side}", loop(dict(sorted({t(0): (0, 0, 0), t(0.2): (6, 0, 0), t(0.42): (46, 0, 0), t(0.62): (40, 0, 0), t(0.84): (4, 0, 0)}.items())), L))
    a.rot("lunge_sprint", "hips", wave(L, (18, 0, 0), (0, -9, 4)))
    a.rot("lunge_sprint", "waist", wave(L, (14, 0, 0), (4, 6, 0), 0.1, twice=True))
    a.rot("lunge_sprint", "ribcage", wave(L, (12, 0, 0), (0, 12, -5), 0.05))
    a.rot("lunge_sprint", "neck", wave(L, (-14, 0, 0), (3, -4, 0), 0.2, twice=True))
    a.rot("lunge_sprint", "head", wave(L, (-28, 0, 0), (2, -4, 0), 0.2))
    a.rot("lunge_sprint", "arm_l", wave(L, (-26, 0, 22), (24, 0, 6), 0.5))
    a.rot("lunge_sprint", "forearm_l", wave(L, (-50, 0, 0), (14, 0, 0), 0.4))
    a.rot("lunge_sprint", "arm_r", wave(L, (-30, 0, -24), (24, 0, 6), 0.0))
    a.rot("lunge_sprint", "forearm_r", wave(L, (-54, 0, 0), (14, 0, 0), 0.9))
    a.rot("lunge_sprint", "jaw_l", wave(L, (0, 0, 26), (0, 0, 8), 0.3))
    a.rot("lunge_sprint", "jaw_r", wave(L, (0, 0, -26), (0, 0, 8), 0.3))
    a.event("lunge_sprint", 0.02, "step").event("lunge_sprint", 0.37, "step")
    # ---------------------------------------------------------------- folds itself away
    a.clip("retreat_vanish", 1.4)
    a.rot("retreat_vanish", "head", {0: (0, 0, 0), 0.25: (-6, 0, -20), 0.6: (20, 60, -10), 1.0: (30, 80, 0), 1.4: (34, 80, 0)})
    a.rot("retreat_vanish", "ribcage", {0: (0, 0, 0), 0.4: (4, 10, 0), 0.8: (26, 46, 8), 1.4: (40, 60, 8)})
    a.rot("retreat_vanish", "waist", {0: (0, 0, 0), 0.5: (6, 10, 0), 1.0: (22, 40, 0), 1.4: (28, 50, 0)})
    a.rot("retreat_vanish", "arm_l", {0: (0, 0, 0), 0.5: (-20, 0, 0), 1.0: (-54, 0, -20), 1.4: (-60, 0, -28)})
    a.rot("retreat_vanish", "forearm_l", {0: (0, 0, 0), 0.5: (-20, 0, 0), 1.0: (-80, 0, 0), 1.4: (-94, 0, 0)})
    a.rot("retreat_vanish", "arm_r", {0: (0, 0, 0), 0.5: (-24, 0, 0), 1.0: (-50, 0, 22), 1.4: (-56, 0, 30)})
    a.rot("retreat_vanish", "forearm_r", {0: (0, 0, 0), 0.5: (-24, 0, 0), 1.0: (-86, 0, 0), 1.4: (-98, 0, 0)})
    for side in "lr":
        a.rot("retreat_vanish", f"leg_{side}", {0: (0, 0, 0), 0.6: (-16, 0, 0), 1.1: (-40, 0, 0), 1.4: (-46, 0, 0)})
        a.rot("retreat_vanish", f"shin_{side}", {0: (0, 0, 0), 0.6: (30, 0, 0), 1.1: (76, 0, 0), 1.4: (86, 0, 0)})
        a.rot("retreat_vanish", f"foot_{side}", {0: (0, 0, 0), 0.6: (-14, 0, 0), 1.1: (-36, 0, 0), 1.4: (-40, 0, 0)})
    a.event("retreat_vanish", 0.5, "fold")
    # ---------------------------------------------------------------- borrowing a voice: the face opens, the body does not move
    a.clip("mimic_call", 2.2)
    a.rot("mimic_call", "head", {0: (0, 0, 0), 0.5: (-14, 0, 24), 0.7: (-18, 0, 30), 1.4: (-16, 0, 28), 2.2: (0, 0, 0)})
    a.rot("mimic_call", "neck", {0: (0, 0, 0), 0.5: (-14, 0, -6), 1.4: (-12, 0, -6), 2.2: (0, 0, 0)})
    a.rot("mimic_call", "jaw_l", {0: (0, 0, 0), 0.55: (0, 0, 0), 0.7: (0, 0, 40), 0.85: (0, 0, 26), 1.0: (0, 0, 44), 1.3: (0, 0, 30), 1.6: (0, 0, 0), 2.2: (0, 0, 0)})
    a.rot("mimic_call", "jaw_r", {0: (0, 0, 0), 0.55: (0, 0, 0), 0.7: (0, 0, -40), 0.85: (0, 0, -26), 1.0: (0, 0, -44), 1.3: (0, 0, -30), 1.6: (0, 0, 0), 2.2: (0, 0, 0)})
    a.rot("mimic_call", "ribcage", {0: (0, 0, 0), 0.5: (-7, 0, 0), 0.8: (-3, 0, 0), 1.0: (-7, 0, 0), 1.4: (-2, 0, 0), 2.2: (0, 0, 0)})
    a.rot("mimic_call", "hand_l", {0: (0, 0, 0), 0.7: (-24, 0, 0), 1.4: (-20, 0, 0), 2.2: (0, 0, 0)})
    a.event("mimic_call", 0.7, "call")
    # ---------------------------------------------------------------- one long blow, seen coming from far away
    a.clip("slash_attack", 1.3)
    a.rot("slash_attack", "ribcage", {0: (0, 0, 0), 0.45: (-16, -30, -8), 0.65: (-18, -34, -9), 0.78: (22, 30, 8), 0.95: (18, 26, 6), 1.3: (0, 0, 0)})
    a.rot("slash_attack", "waist", {0: (0, 0, 0), 0.45: (-8, -12, 0), 0.65: (-9, -13, 0), 0.78: (16, 12, 0), 0.95: (14, 10, 0), 1.3: (0, 0, 0)})
    a.rot("slash_attack", "arm_r", {0: (0, 0, 0), 0.45: (-128, 0, 34), 0.65: (-136, 0, 38), 0.78: (-42, 36, 14), 0.92: (-6, 34, 16), 1.3: (0, 0, 0)})
    a.rot("slash_attack", "forearm_r", {0: (0, 0, 0), 0.5: (-54, 0, 0), 0.65: (-60, 0, 0), 0.78: (16, 0, 0), 1.3: (0, 0, 0)})
    a.rot("slash_attack", "hand_r", {0: (0, 0, 0), 0.6: (34, 0, 0), 0.78: (-26, 0, 0), 1.3: (0, 0, 0)})
    a.rot("slash_attack", "arm_l", {0: (0, 0, 0), 0.6: (-26, 0, 24), 0.78: (40, 0, 30), 1.3: (0, 0, 0)})
    a.rot("slash_attack", "head", {0: (0, 0, 0), 0.5: (14, 26, 4), 0.65: (14, 28, 4), 0.78: (-24, -20, 0), 1.3: (0, 0, 0)})
    a.rot("slash_attack", "jaw_l", {0: (0, 0, 0), 0.45: (0, 0, 44), 0.9: (0, 0, 40), 1.3: (0, 0, 0)})
    a.rot("slash_attack", "jaw_r", {0: (0, 0, 0), 0.45: (0, 0, -44), 0.9: (0, 0, -40), 1.3: (0, 0, 0)})
    a.rot("slash_attack", "leg_l", {0: (0, 0, 0), 0.6: (12, 0, 0), 0.78: (-20, 0, 0), 1.3: (0, 0, 0)})
    a.rot("slash_attack", "leg_r", {0: (0, 0, 0), 0.6: (-8, 0, 0), 0.78: (30, 0, 0), 1.3: (0, 0, 0)})
    a.rot("slash_attack", "foot_r", {0: (0, 0, 0), 0.78: (-14, 0, 0), 1.3: (0, 0, 0)})
    a.event("slash_attack", 0.75, "hit")
    # ---------------------------------------------------------------- light hurts it more than bullets
    a.clip("flinch_light", 1.1)
    a.rot("flinch_light", "ribcage", {0: (0, 0, 0), 0.1: (-20, 30, 10), 0.4: (-8, 38, 12), 0.7: (-6, 34, 10), 1.1: (0, 0, 0)})
    a.rot("flinch_light", "waist", {0: (0, 0, 0), 0.12: (-20, 0, 0), 0.6: (-14, 0, 0), 1.1: (0, 0, 0)})
    a.rot("flinch_light", "head", {0: (0, 0, 0), 0.08: (-30, 30, 26), 0.35: (20, 44, 20), 0.7: (18, 40, 18), 1.1: (0, 0, 0)})
    a.rot("flinch_light", "arm_l", {0: (0, 0, 0), 0.14: (-96, 0, -16), 0.7: (-90, 0, -14), 1.1: (0, 0, 0)})
    a.rot("flinch_light", "forearm_l", {0: (0, 0, 0), 0.16: (-86, 0, 0), 0.7: (-82, 0, 0), 1.1: (0, 0, 0)})
    a.rot("flinch_light", "arm_r", {0: (0, 0, 0), 0.18: (-112, 0, 20), 0.7: (-104, 0, 18), 1.1: (0, 0, 0)})
    a.rot("flinch_light", "forearm_r", {0: (0, 0, 0), 0.2: (-78, 0, 0), 0.7: (-74, 0, 0), 1.1: (0, 0, 0)})
    a.rot("flinch_light", "leg_l", {0: (0, 0, 0), 0.15: (24, 0, 4), 0.7: (18, 0, 4), 1.1: (0, 0, 0)})
    a.rot("flinch_light", "leg_r", {0: (0, 0, 0), 0.15: (-18, 0, -4), 0.7: (-14, 0, -4), 1.1: (0, 0, 0)})
    a.event("flinch_light", 0.1, "flinch")
    # ---------------------------------------------------------------- comes down in sections, like a felled tree
    a.clip("death", 2.2, "hold_on_last_frame")
    a.rot("death", "root", {0: (0, 0, 0), 0.7: (-3, 0, 2), 1.0: (18, 0, 6), 1.35: (80, 4, 8), 1.45: (77, 4, 8), 1.55: (82, 4, 8), 2.2: (82, 4, 8)})
    a.rot("death", "head", {0: (0, 0, 0), 0.15: (-34, 0, 20), 0.6: (10, 0, 30), 1.0: (-10, 20, 0), 1.35: (30, 30, 10), 1.6: (44, 60, 10), 2.2: (44, 62, 10)})
    a.rot("death", "ribcage", {0: (0, 0, 0), 0.15: (-24, 0, 0), 0.6: (16, 0, 4), 1.0: (6, 0, 4), 1.35: (-20, 0, 4), 1.6: (-12, 0, 4), 2.2: (-12, 0, 4)})
    a.rot("death", "waist", {0: (0, 0, 0), 0.6: (14, 0, 0), 1.35: (-10, 0, 0), 2.2: (-12, 0, 0)})
    a.rot("death", "arm_l", {0: (0, 0, 0), 0.2: (-60, 0, 40), 0.7: (-10, 0, 20), 1.35: (-110, 0, -20), 1.6: (-136, 0, -34), 2.2: (-136, 0, -34)})
    a.rot("death", "forearm_l", {0: (0, 0, 0), 0.7: (0, 0, 0), 1.35: (10, 0, 0), 1.6: (22, 0, 0), 2.2: (22, 0, 0)})
    a.rot("death", "arm_r", {0: (0, 0, 0), 0.2: (-40, 0, -50), 0.7: (-10, 0, -10), 1.35: (30, 0, -30), 1.6: (40, 0, -24), 2.2: (40, 0, -24)})
    a.rot("death", "forearm_r", {0: (0, 0, 0), 1.35: (10, 0, 0), 1.6: (24, 0, 0), 2.2: (24, 0, 0)})
    for side, k in (("l", 1), ("r", 0.7)):
        a.rot("death", f"leg_{side}", {0: (0, 0, 0), 0.5: (-34 * k, 0, 0), 0.9: (-50 * k, 0, 0), 1.35: (14, 0, 0), 2.2: (20, 0, 4 if side == "l" else -8)})
        a.rot("death", f"shin_{side}", {0: (0, 0, 0), 0.5: (62 * k, 0, 0), 0.9: (96 * k, 0, 0), 1.35: (10, 0, 0), 1.55: (-34, 0, 0), 2.2: (-34 if side == "l" else -20, 0, 0)})
        a.rot("death", f"foot_{side}", {0: (0, 0, 0), 0.9: (-20, 0, 0), 1.35: (50, 0, 0), 2.2: (54, 0, 0)})
    for side, s in (("l", 1), ("r", -1)):
        a.rot("death", f"jaw_{side}", {0: (0, 0, 0), 0.2: (0, 0, 50 * s), 1.4: (0, 0, 30 * s), 2.2: (0, 0, 22 * s)})
    a.event("death", 0.85, "knees").event("death", 1.35, "fall")

    rig = Rig(paths("stalker")[0])
    for clip in ("idle_watch", "stalk_slow", "retreat_vanish", "mimic_call", "slash_attack", "flinch_light"):
        settle(a, rig, clip, names=FEET)
    settle(a, rig, "lunge_sprint", {0: 0.4, 0.1: 0, 0.25: 0.3, 0.3: 2.4, 0.35: 0.4, 0.45: 0, 0.6: 0.3, 0.65: 2.4, 0.7: 0.4}, names=FEET)
    settle(a, rig, "death", names=("hips", "waist", "ribcage", "head", "leg_l", "leg_r", "shin_l", "shin_r"), depth=0.5)
    print("stalk", gait(a, rig, "stalk_slow", FEET), "sprint", gait(a, rig, "lunge_sprint", FEET))
    a.save(animation("stalker"))


if __name__ == "__main__":
    build()
    animate()
