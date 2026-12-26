"""The Colossus: model, texture and animations. Run: python colossus.py [--draft] [--art-only]"""
import math
import os
import sys

import numpy as np

import materials as M
from sculpt import Sculpt
from shapes import R, grow, jit, lerp, muscle, plate, rebar, reseed, sac, spire, strands, v3

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.abspath(os.path.join(HERE, "../../../src/main/resources/assets/lasttrain"))

# Weak points (file coordinates): the infection spreads from these.
WP_CHEST, WP_L, WP_R, WP_ARM = (3, 178, -20), (34, 214, 12), (-37, 199, 9), (50, 112, -14)
SRC_BODY = [(WP_CHEST, 40), (WP_L, 30), (WP_R, 26), ((0, 150, 10), 20), ((-4, 200, -36), 20)]
SRC_ARM_L = [(WP_L, 34), (WP_ARM, 34), ((50, 146, 2), 22), ((50, 84, 0), 18)]
SRC_ARM_R = [(WP_R, 34), ((-42, 150, 0), 20), ((-42, 106, 0), 16), ((-42, 70, 0), 15)]
SRC_LEG = [((20, 122, 4), 26), ((20, 72, 0), 16), ((-20, 122, 4), 26), ((-20, 72, 0), 16), ((20, 24, 4), 10), ((-20, 24, 4), 10)]

FLESH = M.flesh(SRC_BODY)
FLESH_L = M.flesh(SRC_ARM_L, seed=43)
FLESH_R = M.flesh(SRC_ARM_R, seed=45, base="#403a37", pale="#86796a", wounds=0.55)
FLESH_LEG = M.flesh(SRC_LEG, seed=47, dark="#1b1918", base="#3f3a35")
PLATE = M.armour()
PLATE_V = M.armour(SRC_BODY + SRC_ARM_L[:2], reach=0.75, seed=49, width=0.5)
BONE = M.bone()
SPIRE = M.bone(dark="#2a251d", base="#6f654f", pale="#b9ac8b")
CLAW = M.bone(dark="#171410", base="#4a4132", pale="#c4b68f")
SKULL = M.bone(dark="#2f281d", base="#93866a", pale="#d8cba6")
TOOTH = M.bone(dark="#4a3f2b", base="#a89a74", pale="#e2d7b0")
CYST, CAVITY, HUSK, METAL, CONCRETE, EYE, SCRAP = M.cyst(), M.cavity(), M.husk(), M.metal(), M.concrete(), M.eye(), M.scrap()
MAW = M.cavity(0.75)

def torso(m):
    root = m.bone("root", None, (0, 0, 0), "torso")
    hips = m.bone("hips", "root", (0, 124, 8), "torso")
    muscle(hips, (0, 134, 9), (0, 112, 6), (34, 42, 38, 24), FLESH, flat=0.72)
    hips.box((0, 121, 6), (30, 14, 26), FLESH, (0, 0, 0))
    for s in (1, -1):
        hips.box((s * 17, 124, 6), (18, 20, 22), FLESH, (0, s * 12, s * -14))
        plate(hips, (s * 25, 128, 3), (s * 0.9, 0.35, -0.3), (s * 0.35, 1, 0.1), (20 if s > 0 else 15, 24 if s > 0 else 17), PLATE, 3.4)
        hips.seg((s * 12, 135, -7), (s * 21, 117, -8), 5, 4, BONE, (0, 0, -1))  # hip bones showing through
    hips.box((0, 114, -5), (14, 12, 8), FLESH, (18, 0, 0))
    for i, x in enumerate((-11, -5, 2, 8, 13)):  # rags of skin
        l = (22, 34, 27, 38, 20)[i]
        hips.seg((x, 114, -8 + abs(x) * 0.15), (x + jit(3), 114 - l, -9 + jit(3)), 5 + jit(1), 1.2, SCRAP, (0, 0, -1))
    for i, x in enumerate((-9, 3, 11)):
        hips.seg((x, 112, 18), (x + jit(3), 112 - (26, 36, 22)[i], 20 + jit(3)), 6, 1.2, SCRAP, (0, 0, 1))

    ab = m.bone("abdomen", "hips", (0, 134, 10), "torso")
    muscle(ab, (0, 132, 9), (0, 164, 8), (30, 26, 27, 34), FLESH, flat=0.80, wob=0.8)
    for s in (1, -1):  # starved flanks
        strands(ab, (s * 9, 162, 0), (s * 12, 132, 1), (8, 8), 4.2, FLESH, 5, 1.05, 3.4, -1.7 if s > 0 else 1.4)
        ab.seg((s * 13, 162, 2), (s * 17, 134, 5), 8, 14, FLESH, (s, 0, -0.4), over=1)
    for i in range(4):
        y = 138 + i * 7
        ab.box((-5, y, -5.5), (8.6, 6.2, 5), FLESH, (0, 6, jit(5)))
        ab.box((5, y + 0.8, -5.5), (8.6, 6.2, 5), FLESH, (0, -6, jit(5)))

    chest = m.bone("chest", "abdomen", (0, 160, 9), "torso")
    # Barrel of the ribcage, built round an open cavity in front.
    chest.box((0, 184, 14), (52, 46, 24), FLESH, (8, 0, 0))
    chest.box((0, 170, 12), (42, 22, 26), FLESH, (4, 0, 0))
    chest.box((0, 200, 11), (62, 26, 30), FLESH, (16, 0, 0))
    chest.box((20, 184, 2), (16, 40, 26), FLESH, (6, -14, 4))
    chest.box((-19, 184, 2), (15, 38, 25), FLESH, (6, 14, -4))
    chest.box((2, 199, -10), (44, 15, 16), FLESH, (22, 0, 3))
    chest.box((1, 180, 1.5), (26, 32, 4), CAVITY, (6, 0, 0), 4)
    for s in (1, -1):
        chest.box((s * 14 + 2, 180, -6), (3, 32, 14), CAVITY, (6, s * -8, 0), 4)
        chest.box((s * 16, 203, -17), (26, 14, 9), FLESH, (30, s * -14, s * -8))   # torn breast muscles
        strands(chest, (s * 8, 206, -17), (s * 27, 188, -15), (4, 4), 3.4, FLESH, 6, 1.3)
    # Ribs: bars that curve from the flank to a broken end in front of the core.
    for i in range(6):
        y = 197 - i * 7.2
        w = 25.5 - i * 1.3
        for s in (1, -1):
            cut = (0.55, 0.9, 0.5, 1.0, 0.72, 0.95)[i] if s > 0 else (1.0, 0.62, 0.92, 0.7, 1.0, 0.55)[i]
            a, b, c = v3(s * w, y + 1, -2), v3(s * (w - 3.5), y - 3, -14), v3(s * 13, y - 6.5, -22)
            e = lerp(c, (s * 2.5, y - 9, -25), cut)
            chest.seg(v3(s * (w - 1), y + 3, 10), a, 5.2, 4.2, BONE, (s, 0, 0), 3, 0.8)
            chest.seg(a, b, 5.0, 4.0, BONE, (s, 0, 0), 3, 0.8).seg(b, c, 4.6, 3.8, BONE, (s * 0.4, 0, -1), 3, 0.8)
            chest.seg(c, e, 3.8, 3.2, BONE, (0, 0, -1), 3, 0.4)
    chest.seg((2, 203, -21), (2, 188, -25), 6, 3.4, BONE, (0, 0, -1), 3)     # what is left of the breastbone
    chest.seg((2, 160, -17), (3, 152, -13), 5, 3, BONE, (0, 0, -1), 3)
    # The hump and the ropes of muscle that carry the great arm.
    chest.box((10, 217, 13), (46, 20, 30), FLESH, (20, 0, 10))
    chest.box((-14, 211, 13), (32, 16, 26), FLESH, (18, 0, -14))
    strands(chest, (-6, 219, -4), (40, 214, 0), (9, 11), 6.2, FLESH, 8, 1.15)
    strands(chest, (4, 214, 18), (-36, 203, 8), (8, 7), 5.0, FLESH, 7, 1.15)
    for i in range(8):  # lats
        for s in (1, -1):
            chest.seg((s * (12 + i * 2.1), 208 - i * 1.5, 26 - i * 0.7), (s * (8 + i * 1.0), 166 - i, 21), 4.6, 4.0, FLESH, (0, 0, 1), over=1)
    # Armour over the back, heavier on the left.
    plate(chest, (22, 212, 28), (0.35, 0.45, 1), (0.1, 1, -0.45), (32, 36), PLATE_V, 5, 5)
    plate(chest, (-20, 203, 27), (-0.4, 0.3, 1), (-0.1, 1, -0.3), (22, 28), PLATE, 4, 4)
    plate(chest, (19, 181, 27), (0.4, 0.05, 1), (0.05, 1, 0), (24, 26), PLATE, 4, 4)
    plate(chest, (-17, 177, 25), (-0.45, 0, 1), (0, 1, 0), (18, 20), PLATE, 3.4, 3)
    # Spine: vertebrae standing out of the back all the way down.
    spine = [(3, 224, 17), (4, 214, 26), (3, 203, 31), (2, 192, 33), (1, 181, 32), (0, 170, 29), (0, 160, 25)]
    for i, p in enumerate(spine):
        w = 12 - i * 0.7
        chest.box(p, (w, 7.4, 9), BONE, (-22 + i * 9, 0, jit(4)), 3)
        for s in (1, -1):
            chest.seg(p, v3(p) + (s * (w * 0.95), 2.5, 2), 3.4, 3, BONE, (0, 0, 1), 3)
    for i, p in enumerate([(0, 156, 22), (0, 148, 20), (0, 140, 20), (0, 132, 21)]):
        b = ab if i < 3 else hips
        b.box(p, (8.6, 6.4, 7.5), BONE, (4, 0, jit(4)), 3)
        spire(b, v3(p) + (0, 0, 3), (jit(0.15), 0.35, 1), (0, -0.4, 0), 11 - i * 1.6, 4.2, SPIRE, 3, 3, knots=False)
        for s in (1, -1):
            b.seg(p, v3(p) + (s * 8, 1.5, 1), 2.8, 2.6, BONE, (0, 0, 1), 3)

    # The crown of spires that makes the outline. Two bones, so it can shiver.
    crown = m.bone("spires", "chest", (6, 212, 24), "spires")
    for base, v, bend, l, w in [((6, 222, 20), (0.10, 1, 0.42), (0.05, -0.25, 0.85), 62, 11.5), ((15, 219, 20), (0.42, 1, 0.42), (0.35, -0.2, 0.7), 47, 9.5),
                                ((-4, 218, 21), (-0.30, 1, 0.45), (-0.2, -0.2, 0.8), 38, 8.5), ((4, 209, 31), (0.06, 0.75, 0.9), (0, -0.45, 0.7), 40, 9),
                                ((25, 217, 16), (0.75, 1, 0.25), (0.5, -0.1, 0.5), 33, 8), ((3, 196, 36), (0, 0.5, 1), (0, -0.6, 0.4), 29, 7.5),
                                ((-14, 211, 25), (-0.65, 1, 0.55), (-0.4, -0.1, 0.6), 24, 6.5), ((1, 183, 36), (0, 0.35, 1), (0, -0.6, 0.2), 22, 6.5),
                                ((33, 212, 19), (1, 0.8, 0.3), (0.4, 0.2, 0.3), 20, 6)]:
        spire(crown, base, v, bend, l, w, SPIRE, 5 if l > 30 else 4, 3)
    # What it tore out of the hangar: a girder through the right shoulder, a slab of floor with its bars, cables.
    chest.seg((-24, 190, 24), (-41, 236, 13), 7.5, 1.6, METAL, (0.3, 0, -1), 4).seg((-24, 190, 24), (-41, 236, 13), 1.6, 8, METAL, (0.3, 0, -1), 4)
    off = v3(1.1, 0.3, 3.4)
    chest.seg(v3(-24, 190, 24) + off, v3(-41, 236, 13) + off, 7.5, 1.5, METAL, (0.3, 0, -1), 4).seg(v3(-24, 190, 24) - off, v3(-41, 236, 13) - off, 7.5, 1.5, METAL, (0.3, 0, -1), 4)
    chest.box((-30, 213, 25), (17, 13, 7), CONCRETE, (20, 25, -30), 4)
    chest.box((-37, 219, 22), (9, 8, 6), CONCRETE, (35, 10, 20), 4)
    for v in ((-0.7, 0.9, 0.2), (-0.2, 1, 0.5), (-1, 0.35, 0.4), (-0.6, 0.6, 0.8)):
        rebar(chest, (-34, 218, 24), v, 17 + jit(5))
    return hips, ab, chest


def weak_points(m):
    """Each has a live sac and a burst husk; code shows one of the two."""
    w = m.bone("wp_chest", "chest", WP_CHEST, "wp_chest")
    sac(w, WP_CHEST, 8.6, CYST, 9, 6, 1)
    for i in range(6):
        t = i * 1.047 + 0.3
        w.seg(v3(WP_CHEST) + (math.cos(t) * 6, math.sin(t) * 6, 1), v3(3, 180, -1) + (math.cos(t) * 13, math.sin(t) * 15, 0), 2.4, 2.4, CYST, (0, 0, -1), 4)
    w = m.bone("wp_shoulder_l", "chest", WP_L, "wp_l")
    sac(w, WP_L, 9.0, CYST, 9, 6, 2)
    w = m.bone("wp_shoulder_r", "chest", WP_R, "wp_r")
    sac(w, WP_R, 7.2, CYST, 8, 6, 3)
    for n, p, r, k in (("chest", WP_CHEST, 7, 11), ("shoulder_l", WP_L, 7.4, 12), ("shoulder_r", WP_R, 6, 13)):
        h = m.bone(f"husk_{n}", "chest", p, f"husk_{n}")
        sac(h, p, r, HUSK, 5, 3, k)
        for i in range(5):
            h.seg(v3(p) + (jit(r * 0.7), 0, jit(r * 0.7)), v3(p) + (jit(r * 1.2), -r * R.uniform(1.4, 2.6), jit(r * 1.2)), 1.6, 1, SCRAP, (0, 0, -1), 3)


def head(m):
    neck = m.bone("neck", "chest", (-3, 203, -10), "head")
    muscle(neck, (-2, 204, -6), (-4, 200, -32), (27, 24, 21), FLESH, (0, 1, 0), 0.95, 0.6)
    strands(neck, (-2, 205, -8), (-4, 201, -32), (12, 9), 4.4, FLESH, 9, 1.12)
    for i in range(3):
        neck.box((-3 - i * 0.3, 215 - i * 1.4, -10 - i * 8), (7, 6, 6), BONE, (62, 0, jit(5)), 3)
        spire(neck, (-3 - i * 0.3, 217 - i * 1.4, -10 - i * 8), (jit(0.2), 1, 0.45), (0, -0.2, 0.8), 13 - i * 2.5, 4, SPIRE, 3, 3, knots=False)
    for i, x in enumerate((-9, -3, 4, 8)):  # wattles
        neck.seg((x, 193, -16 - i * 2), (x + jit(2), 176 + i * 2, -17 - i), 4, 1.2, SCRAP, (0, 0, -1))
    h = m.bone("head", "neck", (-4, 201, -32), "head")
    D = 5
    C = -4
    h.box((C, 203, -42), (22, 17, 20), FLESH, (8, 0, 0), D)
    h.box((C, 200.5, -54), (15, 11, 12), FLESH, (14, 0, 0), D).box((C, 199.2, -61.5), (10.5, 8, 9), FLESH, (16, 0, 0), D)   # muzzle narrows
    h.box((C, 193.8, -55), (12, 4, 18), MAW, (12, 0, 0), D)                                                              # roof of the mouth
    plate(h, (C, 212, -44), (0, 1, -0.32), (0, 0.32, 1), (24, 27), SKULL, 3.2, 0, d=D)                                    # skull
    h.box((C, 208.6, -57), (7.5, 3.4, 15), SKULL, (28, 0, 0), D).box((C, 204.6, -65), (6, 3, 7), SKULL, (42, 0, 0), D)     # bridge of the nose
    for s in (1, -1):
        h.box((C + s * 4.6, 205.8, -59), (4.4, 3, 14), SKULL, (30, s * -8, s * 24), D)
        h.box((C + s * 2.1, 200.8, -66.6), (1.9, 4.6, 1.6), CAVITY, (20, 0, s * -14), D)                                  # nostrils
        h.seg((C + s * 6.0, 199.5, -57), (C + s * 3.4, 198.0, -66.4), 3.4, 3.4, SKULL, (s, 0, 0), D, 0.8)                 # upper jaw bone
        h.seg((C + s * 11.5, 204, -39), (C + s * 8.0, 194, -56), 4.6, 6, SKULL, (s, 0, 0), D, 1)                          # cheekbones
        h.seg((C + s * 11.5, 204, -39), (C + s * 9.4, 200, -50), 5.2, 4, SKULL, (s, 0, 0), D, 1)
        strands(h, (C + s * 11, 206, -37), (C + s * 10, 191, -44), (2.4, 2.4), 2.4, FLESH, 4, 1.2, d=D)
        h.box((C + s * 7.8, 209.6, -51.6), (10, 4.2, 6.4), SKULL, (24, s * -26, s * -20), D)                              # brows, set in a scowl
        h.box((C + s * 7.4, 204.0, -52.6), (6.4, 7.4, 4), CAVITY, (10, s * -34, s * -8), D)                               # sockets
    # Eyes: one great one on the right, a cluster of three on the left, all looking forward.
    h.box((C - 7.8, 203.8, -54.0), (4.4, 4.4, 2.6), EYE, (8, 34, 45), 8)
    for (x, y, z), k in (((6.4, 205.0, -55.6), 3.0), ((9.8, 204.0, -53.4), 2.4), ((7.8, 201.4, -55.0), 2.1)):
        h.box((C + x, y, z), (k, k, 2.2), EYE, (8, -34, 45), 8)
    # One horn sweeps back and up; the other broke off long ago.
    spire(h, (-12, 211, -38), (-0.75, 0.55, 0.55), (-0.15, 1.5, 0.15), 46, 9, SPIRE, 6, 4)
    spire(h, (-13, 206, -34), (-0.9, 0.05, 0.6), (-0.2, 1.0, 0.2), 20, 5.5, SPIRE, 4, 4)
    h.seg((5, 211, -38), (12, 216, -33), 8.5, 7.5, SPIRE, (0, 0, -1), 4).box((13, 217, -32), (6, 4, 5), BONE, (20, 30, 40), 4)

    def tooth(b, x, y, z, l, w, lean=0.0):
        b.seg((x, y, z), (x + lean * 0.5, y - l * 0.55, z - l * 0.10), w, w, TOOTH, (0, 0, -1), D, 0.2)
        b.seg((x + lean * 0.5, y - l * 0.5, z - l * 0.09), (x + lean, y - l, z - l * 0.02), w * 0.55, w * 0.55, TOOTH, (0, 0, -1), D, 0.1)

    for i in range(6):  # upper fangs round the muzzle
        x = (i - 2.5) * 1.9
        tooth(h, C + x, 196.8, -66.6 + abs(i - 2.5) ** 1.6 * 0.5, (6.5, 9.5, 5.0, 5.8, 11, 7)[i], 2.0, jit(0.5))
    for s in (1, -1):
        for i in range(5):
            f = i / 4
            tooth(h, C + s * (5.2 + 2.6 * f), 196.0 - f * 0.6, -62.6 + i * 3.2, (8.5, 4.6, 6.4, 4.0, 5.2)[i], 1.8, s * 0.5)
    j = m.bone("jaw", "head", (C, 196, -42), "head")
    j.box((C, 188.6, -51), (12, 5, 18), FLESH, (12, 0, 0), D)
    j.box((C, 191.4, -53), (9.5, 2.2, 18), MAW, (12, 0, 0), D)
    j.seg((C, 192, -47), (C + 0.6, 190, -61), 4.6, 1.8, CYST, (0, 1, 0), D).seg((C + 0.6, 190, -61), (C + 1.6, 187.6, -66), 3.2, 1.4, CYST, (0, 1, 0), D)  # tongue
    j.box((C, 186.4, -63), (9.4, 5.6, 6.4), SKULL, (24, 0, 0), D).box((C, 183.6, -61), (6.4, 4.4, 6), SKULL, (34, 0, 0), D)  # chin
    for s in (1, -1):
        j.seg((C + s * 8.8, 197, -41), (C + s * 7.8, 189, -53), 4.6, 5.8, SKULL, (s, 0, 0), D, 1)
        j.seg((C + s * 7.8, 189, -53), (C + s * 3.8, 186.6, -63.5), 4.2, 5.2, SKULL, (s, 0, 0), D, 1)
        spire(j, (C + s * 5, 187.6, -62.5), (s * 0.75, 0.25, -1), (s * -0.5, 1.4, 0.2), 19 if s < 0 else 13, 4.2, CLAW, 4, D)   # tusks
        for i in range(5):
            tooth(j, C + s * (6.6 - 0.6 * i), 190.0 - i * 0.35, -49 - i * 3.0, -(4.6, 6.4, 4.4, 7.2, 5.0)[i], 1.7, s * 0.4)
    for i in range(4):
        tooth(j, C + (i - 1.5) * 2.0, 188.6, -65.4, -(7.0, 5.0, 8.0, 5.6)[i], 1.8, jit(0.4))
    for i, x in enumerate((-9, -4, 1)):
        j.seg((x, 186, -54), (x + jit(1.5), 175 - i % 2 * 5, -54 + jit(2)), 2.2, 0.9, SCRAP, (0, 0, -1), 4)


def arm_left(m):
    """The siege arm: a wall of armour ending in a claw that can close round a carriage."""
    X = 50
    a = m.bone("arm_l1", "chest", (X, 200, 2), "arm_l")
    a.box((X - 4, 203, 3), (30, 27, 32), FLESH_L, (8, 0, -12))
    muscle(a, (X - 1, 205, 2), (X, 144, 2), (33, 31, 27, 24, 23), FLESH_L, flat=0.98)
    strands(a, (X, 200, 2), (X, 148, 2), (16.5, 12), 6.2, FLESH_L, 11, 1.12)
    # Pauldron: three overlapping shells and a row of spikes.
    plate(a, (X + 13, 214, 1), (0.85, 0.75, -0.05), (-0.75, 0.85, 0), (40, 32), PLATE_V, 5.5, 5)
    plate(a, (X + 18, 197, 0), (1, 0.18, -0.05), (-0.18, 1, 0), (37, 28), PLATE, 5, 5)
    plate(a, (X + 16, 180, 0), (1, -0.05, 0), (0.05, 1, 0), (30, 24), PLATE, 4.4, 4)
    plate(a, (X + 4, 206, -17), (0.35, 0.45, -1), (-0.1, 1, 0.45), (27, 26), PLATE, 4.2, 4)
    plate(a, (X + 5, 204, 21), (0.35, 0.35, 1), (-0.1, 1, -0.35), (28, 28), PLATE, 4.2, 4)
    for z, l, w in ((-13, 17, 7), (-2, 31, 9), (9, 22, 8), (17, 13, 6)):
        spire(a, (X + 16, 219, z), (0.7, 1, z * 0.02), (0.55, -0.1, 0), l, w, SPIRE, 4, 3)
    for z, l in ((-10, 12), (4, 17), (13, 10)):
        spire(a, (X + 23, 199, z), (1, 0.45, 0), (0, 0.7, 0), l, 5.5, SPIRE, 3, 3, knots=False)
    f = m.bone("arm_l2", "arm_l1", (X, 146, 2), "arm_l")
    f.box((X, 146, 3), (23, 18, 24), FLESH_L, (0, 0, 0))
    muscle(f, (X, 148, 2), (X, 84, 1), (22, 27, 33, 32, 25, 20), FLESH_L, flat=0.95)
    strands(f, (X, 140, 2), (X, 88, 1), (14.5, 14), 6, FLESH_L, 10, 1.22)
    spire(f, (X + 2, 150, 13), (0.15, 0.55, 1), (0, 0.8, 0), 25, 9, SPIRE, 4, 3)                    # elbow
    plate(f, (X + 16, 122, 3), (1, 0.12, 0.1), (-0.12, 1, 0), (33, 33), PLATE, 5.4, 5)
    plate(f, (X + 16, 99, 2), (1, -0.18, 0.05), (0.18, 1, 0), (28, 26), PLATE, 4.8, 4)
    plate(f, (X + 4, 110, 19), (0.25, 0, 1), (0, 1, 0), (27, 40), PLATE, 4.4, 4)
    for y, l in ((138, 15), (127, 24), (115, 29), (103, 23), (93, 15)):  # saw along the outer edge
        spire(f, (X + 20, y, 7), (1, 0.25, 0.35), (0, 0.9, 0), l, 7.2, SPIRE, 4, 3)
    w = m.bone("wp_forearm", "arm_l2", WP_ARM, "wp_f")
    sac(w, WP_ARM, 8.2, CYST, 9, 6, 4)
    h = m.bone("husk_forearm", "arm_l2", WP_ARM, "husk_f")
    sac(h, WP_ARM, 6.6, HUSK, 5, 3, 14)
    for s in (1, -1):  # it bulges out between two lips of armour
        plate(f, (X + s * 12, 113, -14), (s * 0.55, 0, -1), (0, 1, 0), (9, 30), PLATE, 3.4, 2, False)
    h = m.bone("hand_l", "arm_l2", (X, 86, 1), "arm_l")
    h.box((X, 78, 0), (28, 19, 20), FLESH_L, (0, 0, 0), 3).box((X, 70, -1), (31, 9, 18), FLESH_L, (0, 0, 0), 3)
    plate(h, (X + 2, 78, 11), (0, 0.1, 1), (0, 1, 0), (28, 22), PLATE, 3.8, 4, d=3)
    for i, (x, l1, l2) in enumerate(((X - 12, 15, 21), (X - 3, 17, 25), (X + 6, 17, 24), (X + 14, 14, 20))):
        c = m.bone(f"claw_l{i + 1}", "hand_l", (x, 68, -1), "arm_l")
        muscle(c, (x, 70, -1), (x, 68 - l1, -1), (8.8, 9.4, 8.0), FLESH_L, wob=0.3, d=3)
        c.box((x, 68, 3.6), (8.4, 7, 5), PLATE, (12, 0, 0), 3)
        t = m.bone(f"claw_l{i + 1}b", f"claw_l{i + 1}", (x, 68 - l1, -1), "arm_l")
        t.box((x, 68 - l1, -0.5), (8.4, 7, 8.4), PLATE, (8, 0, 0), 3)
        spire(t, (x, 68 - l1 - 1, -1), (0, -1, -0.02), (0, 0, -0.85), l2, 7.4, CLAW, 4, 4, knots=False)
    c = m.bone("thumb_l", "hand_l", (X - 14, 80, -4), "arm_l")
    muscle(c, (X - 13, 82, -4), (X - 21, 68, -8), (9.5, 9.5, 8), FLESH_L, wob=0.3, d=3)
    spire(c, (X - 21, 69, -8), (-0.35, -1, -0.35), (0.6, 0, -0.6), 22, 7.4, CLAW, 4, 4, knots=False)
    f.locator("grip", (X, 62, -8))


def arm_right(m):
    """The long arm: three thin segments, more bone than meat, ending in blades."""
    X = -42
    a = m.bone("arm_r1", "chest", (X, 196, 0), "arm_r")
    a.box((X + 5, 197, 1), (22, 20, 23), FLESH_R, (0, 0, 14))
    a.box((X - 2, 201, 0), (13, 12, 14), BONE, (20, 30, 20), 3)                                  # the joint, laid bare
    muscle(a, (X, 197, 0), (X, 148, 0), (18, 17, 14, 12), FLESH_R, wob=0.8)
    strands(a, (X, 194, 0), (X, 152, 0), (9, 6), 3.4, FLESH_R, 8, 1.25)
    plate(a, (X - 9, 190, 0), (-1, 0.35, 0), (0.35, 1, 0), (20, 23), PLATE, 3.4, 4)
    for z, l in ((-6, 13), (3, 19), (9, 11)):
        spire(a, (X - 11, 199, z), (-1, 0.9, 0), (0, 0.8, 0), l, 5, SPIRE, 3, 3, knots=False)
    b = m.bone("arm_r2", "arm_r1", (X, 150, 0), "arm_r")
    b.box((X, 150, 1), (14, 12, 15), BONE, (10, 0, 6), 3)
    muscle(b, (X, 150, 0), (X, 104, 0), (12, 14, 12, 10), FLESH_R, wob=0.7)
    b.seg((X - 4, 148, 4), (X - 3, 108, 3), 4, 4, BONE, (0, 0, 1), 3)
    strands(b, (X, 146, 0), (X, 108, 0), (6.5, 5), 2.8, FLESH_R, 7, 1.3)
    spire(b, (X, 152, 7), (0, 0.7, 1), (0, 0.7, 0), 20, 6, SPIRE, 4, 3, knots=False)
    c = m.bone("arm_r3", "arm_r2", (X, 106, 0), "arm_r")
    c.box((X, 106, 0.5), (12, 11, 13), BONE, (10, 0, -6), 3)
    muscle(c, (X, 106, 0), (X, 66, 0), (10, 13, 11, 8), FLESH_R, wob=0.6)
    strands(c, (X, 102, 0), (X, 70, 0), (6, 4.5), 2.4, FLESH_R, 6, 1.3)
    plate(c, (X - 6, 88, 1), (-1, 0, 0.15), (0, 1, 0), (15, 26), PLATE, 2.8, 3)
    for y, l in ((99, 10), (90, 15), (80, 11)):
        spire(c, (X - 8, y, 3), (-1, 0.3, 0.5), (0, 0.8, 0), l, 4.2, SPIRE, 3, 3, knots=False)
    spire(c, (X, 108, 6), (0, 0.6, 1), (0, 0.7, 0), 15, 5, SPIRE, 3, 3, knots=False)
    h = m.bone("hand_r", "arm_r3", (X, 66, 0), "arm_r")
    h.box((X, 61, 0), (13, 12, 12), FLESH_R, (0, 0, 0), 3).box((X, 56, -1), (16, 6, 11), BONE, (0, 0, 0), 3)
    for i, (x, dx, l) in enumerate(((X - 6, -0.20, 40), (X, 0.0, 49), (X + 6, 0.20, 42))):
        k = m.bone(f"blade_r{i + 1}", "hand_r", (x, 56, -1), "arm_r")
        k.box((x, 56, -1), (6, 6.5, 7), BONE, (0, 0, 0), 3)
        spire(k, (x, 56, -1), (dx, -1, 0.06), (-dx * 0.7, 0, -0.55), l, 7.0, CLAW, 5, 4, 0.55, knots=False)
    k = m.bone("thumb_r", "hand_r", (X + 6, 62, -4), "arm_r")
    spire(k, (X + 6, 62, -4), (0.7, -0.6, -0.5), (-0.5, -0.7, 0), 20, 5, CLAW, 4, 4, 0.6, knots=False)


def legs(m):
    for s, n in ((1, "l"), (-1, "r")):
        X = s * 20
        big = s > 0
        k = 1.0 if big else 0.86
        a = m.bone(f"leg_{n}1", "hips", (X, 122, 8), f"leg_{n}")
        a.box((X, 121, 7), (24 * k, 22, 27 * k), FLESH_LEG, (0, 0, s * -4))
        muscle(a, (X, 124, 7), (X, 70, 8), (26 * k, 27 * k, 23 * k, 17 * k, 16 * k), FLESH_LEG, flat=1.12)
        strands(a, (X, 118, 7), (X, 76, 7), (13.5 * k, 8.6 * k), 5.4 * k, FLESH_LEG, 9, 1.12)
        plate(a, (X + s * 12, 106, 5), (s, 0.15, -0.25), (-0.15 * s, 1, 0), (26 * k, 34 * k), PLATE, 4, 4)
        if big:
            plate(a, (X + 4, 99, -11), (0.25, 0.1, -1), (0, 1, 0), (20, 28), PLATE, 3.6, 4)
            spire(a, (X + 15, 114, 5), (1, 0.6, 0.2), (0, 0.8, 0.1), 15, 6, SPIRE, 3, 3, knots=False)
        b = m.bone(f"leg_{n}2", f"leg_{n}1", (X, 72, 8), f"leg_{n}")
        b.box((X, 72, 5), (16 * k, 15, 17 * k), BONE, (12, 0, 0), 3)
        plate(b, (X, 73, -5), (0, 0.15, -1), (0, 1, 0.15), (15 * k, 18), PLATE, 3.2, 3)          # kneecap
        spire(b, (X, 77, -8), (0, 0.5, -1), (0, 0.9, 0), 13 * k, 5.5, SPIRE, 3, 3, knots=False)
        muscle(b, (X, 70, 9), (X, 24, 8), (15 * k, 19 * k, 17 * k, 12 * k, 10 * k), FLESH_LEG, flat=1.05)
        strands(b, (X, 68, 9), (X, 30, 9), (8.5 * k, 5 * k), 3.8 * k, FLESH_LEG, 8, 1.22)
        b.seg((X, 66, 0.5), (X, 28, 3), 6 * k, 4.5, BONE, (0, 0, -1), 3)                            # shin bone
        if big:
            plate(b, (X + 9, 52, 6), (1, 0, 0), (0, 1, 0), (19, 28), PLATE, 3.4, 4)
        c = m.bone(f"leg_{n}3", f"leg_{n}2", (X, 26, 8), f"leg_{n}")
        c.box((X, 26, 9), (12 * k, 12, 14 * k), BONE, (0, 0, 0), 3)
        muscle(c, (X, 26, 8), (X, 5, 8), (11.5 * k, 12 * k, 14 * k), FLESH_LEG, flat=0.95, wob=0.4)
        strands(c, (X, 25, 8), (X, 6, 8), (5.5 * k, 6 * k), 2.8, FLESH_LEG, 6, 1.15)
        spire(c, (X, 24, 14), (0, 0.45, 1), (0, 0.8, 0), 15 * k, 5.5, SPIRE, 3, 3, knots=False)    # heel spur
        f = m.bone(f"foot_{n}", f"leg_{n}3", (X, 5, 8), f"leg_{n}")
        f.box((X, 4.6, 3), (18 * k, 8.4, 17), FLESH_LEG, (0, 0, 0), 3)
        f.box((X, 8, 1), (13 * k, 5, 13), PLATE, (14, 0, 0), 3)
        for i, dx in enumerate((-0.42, 0.0, 0.42)):
            x = X + dx * 17 * k
            l = 15 if i == 1 else 12
            tip = v3(x + dx * 13, 3.4, -4 - l)
            f.seg((x, 5, -2), tip, 6.8 * k, 6.4, FLESH_LEG, (0, 1, 0), 3, 0.8)
            f.box(tip + (0, 1.6, 2.5), (6.2 * k, 4.4, 5.6), PLATE, (10, dx * -30, 0), 3)
            spire(f, tip + (0, 0.6, 0), (dx * 0.8, 0.05, -1), (0, -0.7, 0), 13, 5.4, CLAW, 3, 4, knots=False)
        spire(f, (X, 4, 11), (0, 0, 1), (0, -0.4, 0), 11, 5, CLAW, 3, 4, knots=False)


def ropes(m):
    """Cables and torn sinew on bones of their own, so that they swing."""
    for i, (up, p, l, mat, w) in enumerate((
            ("chest", (30, 172, -8), 34, SCRAP, 4.4), ("chest", (-24, 176, -9), 40, METAL, 1.8), ("chest", (-33, 196, 14), 46, METAL, 1.8),
            ("arm_l2", (62, 96, -4), 30, SCRAP, 4.6), ("arm_r1", (-46, 166, 5), 32, SCRAP, 3.8), ("arm_r2", (-46, 122, 4), 28, SCRAP, 3.2),
            ("chest", (26, 160, 22), 36, METAL, 1.8), ("arm_l1", (60, 172, 8), 28, SCRAP, 5.0))):
        p = v3(*p)
        a = m.bone(f"rope_{i + 1}", up, p, f"rope_{i + 1}")
        q = p + (jit(2), -l * 0.5, jit(2))
        a.seg(p, q, w, 1.2 if mat is SCRAP else w, mat, (0, 0, -1), 3, 0.5)
        b = m.bone(f"rope_{i + 1}b", f"rope_{i + 1}", q, f"rope_{i + 1}")
        e = q + (jit(3), -l * 0.5, jit(3))
        b.seg(q, e, w * 0.75, 1.0 if mat is SCRAP else w, mat, (0, 0, -1), 3, 0.4)
        if mat is SCRAP:
            b.seg(e + (1, 5, 0), e + (2.5, -5, 1), w * 0.4, 0.9, mat, (0, 0, -1), 3)
        else:
            b.box(e, (3, 4, 3), METAL, (10, 20, 30), 4)


def build(quality=1.0):
    reseed(7)
    m = Sculpt("colossus", 2.0, 1, quality)
    torso(m)
    weak_points(m)
    head(m)
    grow(m, ("head", "jaw"), (-4, 201, -32), 1.38)
    arm_left(m)
    arm_right(m)
    legs(m)
    ropes(m)
    return m


if __name__ == "__main__":
    draft = "--draft" in sys.argv
    build(0.5 if draft else 1.0).save(f"{ASSETS}/geo/entity/boss/colossus.geo.json", f"{ASSETS}/textures/entity/boss/colossus.png", (24, 20))
    if "--art-only" not in sys.argv:
        import colossus_anim
        colossus_anim.save(ASSETS)
