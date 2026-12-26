"""The Brute: model, texture and animations. Run: python brute.py [--draft] [--art-only]

Sculpted at twice its size (K) so that it shares brushes with the Colossus. A soldier the lab grew into a siege animal: three steel plates
are bolted on it, each its own bone (armor_left, armor_right, armor_chest); under each one lies a wound that glows once the plate is gone.
"""
import math
import os
import sys

import materials as M
from sculpt import Sculpt
from shapes import R, jit, limb, muscle, plate, rebar, reseed, sac, spire, strands, v3

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.abspath(os.path.join(HERE, "../../../src/main/resources/assets/lasttrain"))
K = 2.0

CORE, SHOULDER, FOREARM = (0, 90, -20), (-46, 104, 0), (47, 50, -8)
SRC = [(CORE, 22), ((-14, 118, 16), 22), (SHOULDER, 20)]
SRC_L = [(FOREARM, 20), ((36, 104, 2), 14), ((42, 70, 2), 13)]
SRC_R = [(SHOULDER, 24), ((-44, 66, 2), 16), ((-46, 30, 0), 16)]
VK = dict(scale=12.0, width=0.5)
FLESH = M.flesh(SRC, dark="#201c1c", base="#564842", pale="#93806a", raw="#742a20", wounds=0.5, seed=140, **VK)
FLESH_L = M.flesh(SRC_L, dark="#201c1c", base="#564842", pale="#93806a", raw="#742a20", wounds=0.5, seed=152, **VK)
FLESH_R = M.flesh(SRC_R, dark="#1f1a1a", base="#4c403c", pale="#8a7765", raw="#742a20", wounds=0.6, seed=158, **VK)
FLESH_LEG = M.flesh([((17, 54, 2), 12), ((-17, 54, 2), 12)], dark="#1d1a19", base="#4a403a", pale="#837360", seed=146, **VK)
RAW = M.flesh((), dark="#2c0f0d", base="#6b2a22", pale="#b06a52", wounds=1.0)
GROWTH, BONE, TOOTH = M.armour(), M.bone(), M.bone(dark="#4a3f2b", base="#a89a74", pale="#e2d7b0")
CLAW = M.bone(dark="#171410", base="#4a4132", pale="#c4b68f")
CYST, CAVITY, EYE, SCRAP, CONCRETE = M.cyst(), M.cavity(), M.eye(), M.scrap("#3f4230"), M.concrete(0.35, 0.5)
STEEL, HAZARD, NUMBER, IRON = M.steel(), M.steel(hazard=True, seed=3), M.steel(stencil="07-4", seed=5), M.steel("#3c4043", 0.65, seed=7)
STRAP = M.scrap("#2b2620")


def slab(b, c, normal, up, size, mat, thick=2.6, d=None):
    """A flat steel plate with a welded rim."""
    import numpy as np
    from sculpt import G, angles, basis
    n, u = np.asarray(normal, float), np.asarray(up, float)
    n = n / np.linalg.norm(n)
    r = basis(u * G, n * G)
    b.box(c, (size[0], size[1], thick), mat, angles(r), d)
    ax, ay, az = r[:, 0] * G, r[:, 1] * G, -r[:, 2] * G
    return lambda x, y, z=0.0: v3(c) + ax * x + ay * y + az * (thick / 2 + z)


def torso(m):
    m.bone("root", None, (0, 0, 0), "torso")
    h = m.bone("hips", "root", (0, 54, 4), "torso")
    h.box((0, 55, 4), (40, 17, 26), FLESH, (4, 0, 0))
    for s in (1, -1):
        h.box((s * 15, 52, 4), (18, 16, 25), FLESH, (0, s * 8, s * -10))
        h.seg((s * 19, 60, -8), (s * 9, 49, -10), 5, 4, BONE, (0, 0, -1), 3)
    # What is left of the uniform: belt, pouches, torn trousers.
    h.box((0, 61, 3.4), (44, 5, 31), STRAP, (4, 0, 0))
    h.box((-2, 61, -12.5), (9, 6.5, 2.4), IRON, (4, 0, 3), 3)
    for x, w in ((13, 8), (-15, 9)):
        h.box((x, 57, -12.5), (w, 9, 5), SCRAP, (2, x * -0.8, jit(5)), 3)
    for i, x in enumerate((-10, -3, 5, 12)):
        h.seg((x, 58, -12), (x + jit(3), 58 - (22, 15, 25, 17)[i], -13 + jit(2)), 7, 1.1, SCRAP, (0, 0, -1), 3)
    for i, x in enumerate((-11, 0, 10)):
        h.seg((x, 60, 17), (x + jit(3), 60 - (20, 27, 17)[i], 19 + jit(2)), 9, 1.1, SCRAP, (0, 0, 1), 3)

    a = m.bone("abdomen", "hips", (0, 60, 4), "torso")
    muscle(a, (0, 58, 4), (0, 80, 5), (44, 46, 52), FLESH, flat=0.72, wob=0.6)
    for i in range(3):
        for s in (1, -1):
            a.box((s * 7.5, 63 + i * 6.4, -13.5 - i * 0.9), (13, 6, 5), FLESH, (-6, s * 8, jit(4)))
    a.seg((16, 78, -14), (8, 62, -14.5), 3.4, 3, RAW, (0, 0, -1), 3)                             # a wound that never closed
    for i in range(4):
        t = i / 3
        a.box((16 - 8 * t, 77 - 14.5 * t, -16.2), (7, 1.0, 1.2), IRON, (0, 0, 28 + jit(10)), 4)    # staples

    c = m.bone("chest", "abdomen", (0, 74, 4), "torso")
    c.box((0, 90, 4), (54, 34, 30), FLESH, (6, 0, 0))
    c.box((0, 103, 8), (58, 24, 32), FLESH, (14, 0, 0))
    c.box((0, 80, 3), (46, 16, 30), FLESH, (2, 0, 0))
    for s in (1, -1):  # back: shoulder blades, the broad muscles under them, the loins
        c.box((s * 17, 104, 21), (30, 26, 11), FLESH, (14, s * 26, s * -12))
        c.box((s * 26, 97, 14), (15, 30, 22), FLESH, (8, s * 38, s * -14))
        c.box((s * 15, 87, 18), (24, 28, 10), FLESH, (4, s * 24, s * 16))
        c.box((s * 9, 76, 17), (13, 22, 9), FLESH, (-4, s * 14, s * 4))
        strands(c, (s * 5, 112, 24), (s * 28, 86, 15), (6, 5), 4.6, FLESH, 5, 1.2)
        plate(c, (s * 20, 106, 27), (s * 0.4, 0.3, 1), (s * -0.3, 1, -0.3), (17, 20), GROWTH, 3.2, 3)
    for s in (1, -1):
        c.box((s * 17, 98, -12), (30, 20, 13), FLESH, (16, s * -14, s * -7))                      # breast
        c.box((s * 28, 86, 4), (12, 26, 28), FLESH, (0, s * 10, s * 10))                          # flanks
        strands(c, (s * 9, 108, -15), (s * 32, 98, -14), (5, 5), 4.2, FLESH, 6, 1.25)
        for i in range(3):
            c.seg((s * 26, 88 - i * 6, -10), (s * 12, 84 - i * 6, -17), 3.4, 2.6, BONE, (0, 0, -1), 3)
    # The core: a burning wound between the ribs, behind the chest plate.
    c.box((0, 90, -15.5), (20, 22, 5), CAVITY, (4, 0, 0), 4)
    sac(c, (0, 90, -17), 5.6, CYST, 7, 5, 5)
    for i in range(5):
        for s in (1, -1):
            c.seg((s * 11, 100 - i * 5, -15), (s * (5 + i % 2 * 2), 98 - i * 5, -20.5), 2.6, 2.4, BONE, (0, 0, -1), 4)
    # A hump of runaway muscle over the right shoulder with growths and boils.
    c.box((-10, 116, 13), (46, 20, 30), FLESH, (18, 0, 14))
    c.box((-16, 124, 14), (30, 13, 22), FLESH, (22, 10, 20))
    c.box((16, 113, 11), (34, 14, 26), FLESH, (12, 0, -12))
    for p, r, k in (((-20, 129, 13), 4.6, 31), ((-9, 127, 20), 3.6, 32), ((-28, 120, 20), 3.8, 33), ((3, 121, 23), 3.0, 34)):
        sac(c, p, r, CYST, 5, 4, k)
    for p, v, l, w in (((-24, 127, 4), (-0.5, 1, 0.1), 22, 7), ((-13, 130, 8), (-0.1, 1, 0.3), 27, 8), ((-3, 124, 16), (0.1, 1, 0.8), 19, 6.4),
                       ((6, 118, 21), (0.2, 0.8, 1), 15, 5.6), ((-6, 110, 28), (0, 0.5, 1), 16, 6), ((0, 98, 26), (0, 0.4, 1), 13, 5.4), ((20, 119, 14), (0.5, 1, 0.4), 13, 5)):
        spire(c, p, v, (v[0] * 0.3, -0.1, 0.7), l, w, BONE, 4, 3)
    for i in range(5):  # spine
        c.box((0, 76 + i * 7, 22 + i * 1.2), (8, 5.4, 6), BONE, (8, 0, jit(5)), 3)
    # Lab equipment still in it: injection ports with hoses, a harness.
    for x, z in ((12, 24), (20, 21)):
        c.box((x, 104, z), (6, 6, 7), IRON, (20, 0, 0), 4)
        c.tube([(x, 105, z + 3), (x + 3, 108, z + 9), (x + 5, 99, z + 12), (x + 4, 86, z + 10), (x + 6, 78, z + 7)], (2.6, 2.6, 2.6, 2.4, 2.2), STRAP, (0, 0, 1), 3)
    for s in (1, -1):
        c.seg((s * 24, 113, -10), (s * 24, 78, -14.5), 6, 1.6, STRAP, (0, 0, -1), 3)
    return c


def head(m):
    n = m.bone("neck", "chest", (4, 106, -10), "head")
    muscle(n, (3, 107, -6), (4, 105, -22), (32, 26, 21), FLESH, (0, 1, 0), 0.9, 0.4)
    strands(n, (3, 107, -8), (4, 105, -22), (13, 9), 4, FLESH, 8, 1.1)
    h = m.bone("head", "neck", (4, 106, -20), "head")
    X, D = 4, 5
    h.box((X, 107, -28), (17, 15, 17), FLESH, (6, 0, 0), D)
    # A riot helmet that the skull has grown through.
    h.box((X, 114, -27), (19, 6, 19), IRON, (4, 0, 0), D).box((X, 117.4, -26), (13, 3, 14), IRON, (4, 0, 0), D)
    h.box((X + 9.4, 109, -26), (2, 9, 14), IRON, (4, 0, -5), D).box((X, 112.6, -37.4), (18, 2.4, 3.4), IRON, (16, 0, 0), D)
    h.box((X + 5.4, 108, -36.8), (8.4, 6.4, 1.2), CAVITY, (6, -10, 0), D)                          # half a visor
    h.box((X - 9.4, 110, -28), (3, 8, 12), BONE, (4, 0, 8), D)
    spire(h, (X - 8, 115, -30), (-0.8, 0.9, -0.5), (0.1, 0.9, -0.5), 19, 6.4, BONE, 4, 4)
    spire(h, (X - 9, 112, -24), (-1, 0.5, 0.1), (0, 0.8, 0.1), 12, 5, BONE, 3, 4)
    h.box((X - 4.6, 108, -36.4), (8, 7, 3), CAVITY, (8, 16, 0), D).box((X - 4.8, 107.8, -37.4), (4.6, 4.6, 2.4), EYE, (8, 12, 45), 8)
    h.box((X + 5, 108.2, -37.0), (2.4, 2.4, 1.8), EYE, (8, -12, 45), 8)
    h.box((X - 5, 112.4, -37), (8, 2.6, 4), BONE, (22, 10, 14), D)
    h.box((X, 102.8, -37.2), (6, 6, 4), BONE, (12, 0, 0), D)                                       # nose, bared
    for s in (1, -1):
        h.box((X + s * 1.4, 102.6, -39.3), (1.4, 3.4, 1), CAVITY, (12, 0, s * -10), D)
        h.seg((X + s * 8.6, 106, -31), (X + s * 6, 99.6, -38), 3.6, 4.4, BONE, (s, 0, 0), D, 0.8)
    h.box((X, 99.4, -34), (13, 3, 10), CAVITY, (6, 0, 0), D)
    for i in range(6):
        x = (i - 2.5) * 2.2
        l = (6.4, 4.2, 3.6, 3.9, 4.4, 5.4)[i]
        h.seg((X + x, 99.6, -39 + abs(i - 2.5) * 0.5), (X + x * 1.05, 99.6 - l, -39.4 + abs(i - 2.5) * 0.5), 1.7, 1.7, TOOTH, (0, 0, -1), D, 0.2)
    j = m.bone("jaw", "head", (X, 101, -26), "head")
    j.box((X, 94.6, -31), (15, 5.4, 15), FLESH, (8, 0, 0), D).box((X, 97.4, -32), (11, 1.6, 13), CAVITY, (8, 0, 0), D)
    j.box((X, 93.4, -38), (12, 6, 4.4), BONE, (14, 0, 0), D)
    for s in (1, -1):
        j.seg((X + s * 8, 100, -26), (X + s * 6.4, 94, -38), 3.8, 6, BONE, (s, 0, 0), D, 0.8)
        spire(j, (X + s * 5.4, 96, -39), (s * 0.5, 0.7, -0.7), (s * -0.3, 1.1, 0.2), 15 if s < 0 else 10, 4, CLAW, 4, D)
        for i in range(3):
            j.seg((X + s * 5.8, 96, -35 + i * 3), (X + s * 6, 100 + i % 2 * 1.4, -35 + i * 3), 1.6, 1.6, TOOTH, (0, 0, -1), D)
    for i in range(3):
        j.seg((X + (i - 1) * 2.6, 96, -40), (X + (i - 1) * 2.7, 99.6 + i % 2, -40.4), 1.7, 1.7, TOOTH, (0, 0, -1), D)
    for x in (-3, 2, 6):
        j.seg((X + x, 92, -36), (X + x + jit(1), 82 + jit(3), -36 + jit(1)), 2, 0.8, SCRAP, (0, 0, -1), 3)


def arm_left(m):
    """The shield arm: long claws, and a tank hatch bolted to the forearm."""
    a = m.bone("arm_l1", "chest", (36, 104, 2), "arm_l")
    a.box((37, 106, 3), (21, 22, 23), FLESH_L, (6, 0, -12)).box((38, 106, 3), (19, 21, 21), FLESH_L, (6, 45, -10))
    limb(a, (38, 108, 2), (42, 68, 2), (27, 30, 25, 19, 17), FLESH_L)
    strands(a, (38, 102, 2), (42, 70, 2), (13, 10), 5.4, FLESH_L, 9, 1.12)
    plate(a, (46, 112, 2), (0.8, 0.8, 0), (-0.8, 0.8, 0), (24, 17), GROWTH, 3.4, 4)
    for z, l in ((-5, 10), (3, 15), (10, 9)):
        spire(a, (49, 115, z), (0.8, 1, 0), (0.4, 0.2, 0), l, 5, BONE, 3, 3)
    f = m.bone("arm_l2", "arm_l1", (42, 68, 2), "arm_l")
    f.box((42, 68, 3), (17, 14, 18), FLESH_L)
    limb(f, (42, 70, 2), (44, 32, 0), (18, 27, 27, 21, 16), FLESH_L)
    strands(f, (42, 64, 2), (44, 36, 0), (12, 10), 4.8, FLESH_L, 8, 1.16)
    spire(f, (42, 70, 11), (0.1, 0.5, 1), (0, 0.8, 0), 14, 6.4, BONE, 3, 3)
    f.box((55.4, 51, 0), (3, 18, 13), RAW, (0, 0, 2), 3)
    sac(f, (55, 51, 0), 4.2, CYST, 5, 5, 6)                                                       # under the shield
    s = m.bone("armor_left", "arm_l2", (54, 52, 0), "armor_l")
    # A hatch from an armoured carrier: a thick round-cornered slab, wheel lock, hinges, straps and grown-over bolts.
    at = slab(s, (60, 51, 0), (1, 0.03, -0.12), (0, 1, 0), (34, 46), STEEL, 3.6)
    for x, y, w, h in ((0, 22, 26, 5), (0, -22, 26, 5), (15.5, 0, 5, 36), (-15.5, 0, 5, 36)):
        slab(s, at(x, y, 0.5), (1, 0.03, -0.12), (0, 1, 0), (w, h), IRON, 2.6)
    slab(s, at(0, 6, 0.6), (1, 0.03, -0.12), (0, 1, 0), (18, 9), HAZARD, 1.4, 3)
    for i in range(8):
        t, u = i * math.pi / 4, (i + 1) * math.pi / 4
        s.seg(at(6.4 * math.cos(t), -8 + 6.4 * math.sin(t), 3.4), at(6.4 * math.cos(u), -8 + 6.4 * math.sin(u), 3.4), 1.9, 1.9, IRON, (1, 0, 0), 4, 0.3)
    s.seg(at(-6, -8, 3.2), at(6, -8, 3.2), 1.7, 1.7, IRON, (1, 0, 0), 4).seg(at(0, -14, 3.2), at(0, -2, 3.2), 1.7, 1.7, IRON, (1, 0, 0), 4).seg(at(0, -8, 0), at(0, -8, 4), 3.4, 3.4, IRON, (0, 1, 0), 4)
    for y in (13, -14):
        s.seg(at(-17, y, 0), at(-22, y, -5), 5, 3, IRON, (1, 0, 0), 4, 1)
        s.seg(at(-14, y, -3), at(14, y, -3), 5, 2, STRAP, (1, 0, 0), 3, 1)
    for i, (x, y) in enumerate(((13, 19), (-13, 17), (12, -19))):  # the body has begun to swallow it
        spire(s, at(x, y, -1), (1, 0.5 if y > 0 else -0.5, x * -0.05), (0.2, 0.4, 0), 9 + i * 2, 4.4, BONE, 3, 3)
    h = m.bone("hand_l", "arm_l2", (44, 32, 0), "arm_l")
    h.box((44, 26, 0), (17, 13, 20), FLESH_L, (0, 0, 0), 3)
    h.box((49, 26, 0), (7, 11, 17), GROWTH, (0, 0, 6), 3)
    for i, z in enumerate((-7.4, 0, 7.4)):
        c = m.bone(f"claw_l{i + 1}", "hand_l", (44, 21, z), "arm_l")
        c.seg((44, 22, z), (43.6, 12, z), 7, 6.4, FLESH_L, (1, 0, 0), 3, 0.6).box((46, 20, z), (5, 5, 6), GROWTH, (0, 0, 10), 3)
        spire(c, (43.6, 12.6, z), (0.05, -1, 0), (-0.75, 0, 0), 17 - abs(i - 1) * 2, 5.4, CLAW, 4, 4)
    c = m.bone("thumb_l", "hand_l", (39, 27, -8), "arm_l")
    c.seg((39, 27, -8), (33, 18, -10), 6.4, 6, FLESH_L, (0, 0, -1), 3, 0.6)
    spire(c, (33.4, 18.6, -10), (-0.4, -1, -0.1), (0.6, 0, 0), 12, 4.6, CLAW, 3, 4)


def arm_right(m):
    """The ram and the hammer: a shoulder like a bumper, a fist that has set into a boulder of bone and concrete."""
    a = m.bone("arm_r1", "chest", (-38, 104, 2), "arm_r")
    a.box((-40, 107, 2), (26, 27, 27), FLESH_R, (6, 0, 12)).box((-41, 106, 2), (24, 25, 25), FLESH_R, (6, 45, 10))
    limb(a, (-41, 110, 2), (-44, 68, 2), (31, 37, 32, 24, 21), FLESH_R)
    strands(a, (-41, 102, 2), (-44, 70, 2), (16, 12), 6.2, FLESH_R, 10, 1.12)
    a.box((-55, 105, 0), (4, 20, 18), RAW, (0, 0, 8), 3)
    sac(a, (-55.4, 105, 0), 5, CYST, 6, 5, 7)                                                     # under the pauldron
    p = m.bone("armor_right", "arm_r1", (-52, 106, 0), "armor_r")
    # A piece of blast door bent round the shoulder, a welded ram bar with spikes along it.
    at = slab(p, (-61, 106, -1), (-1, 0.22, -0.1), (0.22, 1, 0), (42, 30), HAZARD, 3.8)
    slab(p, (-54, 122, -1), (-0.62, 0.8, 0), (0.8, 0.62, 0), (42, 18), STEEL, 3.4)
    slab(p, (-51, 107, -21), (-0.55, 0.1, -1), (0, 1, 0.1), (22, 28), STEEL, 3.2)
    slab(p, (-51, 107, 20), (-0.55, 0.1, 1), (0, 1, -0.1), (22, 28), STEEL, 3.2)
    slab(p, (-60, 88, -1), (-1, -0.25, -0.1), (-0.25, 1, 0), (36, 13), IRON, 2.8)
    p.seg(at(-23, -3, 2), at(23, -3, 2), 6, 5, IRON, (-1, 0, 0), 3, 1)
    p.seg(at(-21, 8, 1.6), at(21, 8, 1.6), 4, 3.4, IRON, (-1, 0, 0), 3, 1)
    for x, l in ((-18, 13), (-6, 19), (6, 21), (17, 14)):
        p.seg(at(x, -3, 3), at(x * 1.12, 0, 3 + l * 0.6), 5, 5, IRON, (0, 1, 0), 3).seg(at(x * 1.1, -0.2, 2 + l * 0.6), at(x * 1.2, 1.4, 3 + l), 2.8, 2.8, IRON, (0, 1, 0), 3)
    for z in (-13, 0, 12):
        spire(p, (-52, 126, z), (-0.6, 1, z * 0.03), (0.1, 0.3, 0), 15 - abs(z) * 0.3, 5.4, BONE, 4, 3)
    f = m.bone("arm_r2", "arm_r1", (-44, 68, 2), "arm_r")
    f.box((-44, 68, 3), (21, 16, 22), FLESH_R)
    limb(f, (-44, 70, 2), (-46, 30, 0), (22, 33, 36, 31, 25), FLESH_R)
    strands(f, (-44, 64, 2), (-46, 34, 0), (14, 14), 5.6, FLESH_R, 9, 1.14)
    plate(f, (-57, 52, 2), (-1, 0.05, 0), (0, 1, 0), (24, 26), GROWTH, 4, 4)
    spire(f, (-44, 70, 13), (-0.1, 0.5, 1), (0, 0.8, 0), 17, 7.4, BONE, 4, 3)
    h = m.bone("hand_r", "arm_r2", (-46, 32, 0), "arm_r")
    h.box((-46, 25, 0), (27, 19, 27), FLESH_R, (0, 0, 0), 3)
    h.box((-46, 15, 0), (34, 22, 33), CONCRETE, (4, 12, 3), 3).box((-47, 13, -2), (30, 20, 38), CONCRETE, (10, 30, -6), 3).box((-44, 11, 2), (38, 15, 26), CONCRETE, (-6, -18, 8), 3)
    for i in range(9):
        t = i * 0.698 + 0.2
        o = v3(math.cos(t), -0.15 + (i % 3) * 0.3, math.sin(t))
        spire(h, v3(-46, 14, 0) + o * 15, o, (0, 0.2, 0), 10 + (i * 5) % 7, 6.4, BONE, 3, 3)
    for v in ((-0.6, -0.5, -1), (0.8, -0.4, -0.7), (-1, 0.1, 0.5), (0.4, -0.2, 1), (-0.9, -0.7, -0.2)):
        rebar(h, v3(-46, 14, 0) + v3(v) * 13, v, 14 + jit(4), IRON, 1.7, 0.4)
    for i, z in enumerate((-9, 0, 9)):
        h.seg((-34, 27, z), (-28, 14, z * 1.1), 7.6, 7, GROWTH, (1, 0, 0), 3, 0.8)                 # fingers fused over the block


def armour_chest(m):
    b = m.bone("armor_chest", "chest", (0, 92, -18), "armor_c")
    at = slab(b, (0, 91, -24), (0, 0.10, -1), (0, 1, 0.10), (40, 32), NUMBER, 3.8)
    for s in (1, -1):
        slab(b, (s * 24, 92, -20.5), (s * 0.55, 0.12, -1), (0, 1, 0.12), (17, 28), STEEL, 3.2)
        slab(b, (s * 13, 109, -20.4), (s * 0.25, 0.7, -1), (0, 1, 0.7), (24, 9), IRON, 3)
        for y in (11, -11):
            b.seg(at(s * 18, y, 1.6), at(s * 23, y * 1.05, -1), 6, 2.6, IRON, (0, 0, -1), 4, 1)
        b.seg((s * 12, 76, -21), (s * 13, 70, -19), 7, 2.4, STRAP, (0, 0, -1), 3)
    slab(b, (0, 74.4, -21.6), (0, -0.35, -1), (0, 1, -0.35), (34, 9), HAZARD, 3)
    for x in (-15, -5, 5, 15):
        b.seg(at(x, 13, 1), at(x * 1.02, 15, 5), 3, 3, IRON, (0, 1, 0), 4)
    for x, y, l in ((-17, 14, 9), (16, -13, 8), (-13, -14, 7)):
        spire(b, at(x, y, -1), (x * 0.03, 0.3, -1), (0, 0.5, 0), l, 4, BONE, 3, 3)


def legs(m):
    for s, n in ((1, "l"), (-1, "r")):
        X = s * 17
        a = m.bone(f"leg_{n}1", "hips", (X, 54, 4), f"leg_{n}")
        a.box((X, 53, 4), (22, 17, 25), FLESH_LEG, (0, 0, s * -5))
        limb(a, (X, 56, 4), (X + s * 2, 29, 4), (26, 28, 23, 18), FLESH_LEG, 1.08)
        strands(a, (X, 52, 4), (X + s * 2, 31, 4), (12, 9), 5, FLESH_LEG, 8, 1.1)
        a.seg((X + s * 9, 54, -4), (X + s * 11, 34, -3), 9, 12, SCRAP, (s, 0, 0), 3)               # trouser leg
        b = m.bone(f"leg_{n}2", f"leg_{n}1", (X + s * 2, 30, 4), f"leg_{n}")
        x = X + s * 2
        b.box((x, 30, 3), (15, 12, 16), FLESH_LEG)
        if s > 0:
            slab(b, (x, 31, -9), (0, 0.15, -1), (0, 1, 0.15), (15, 14), STEEL, 2.6, 3)
        else:
            plate(b, (x, 31, -8), (0, 0.15, -1), (0, 1, 0.15), (15, 14), GROWTH, 3, 3)
        limb(b, (x, 30, 4), (x, 14, 6), (18, 22, 19, 15), FLESH_LEG, 1.05)
        b.seg((x, 28, -4), (x, 15, -1), 6, 4, BONE, (0, 0, -1), 3)
        c = m.bone(f"leg_{n}3", f"leg_{n}2", (x, 15, 6), f"leg_{n}")
        limb(c, (x, 16, 6), (x, 5, 5), (15, 16, 19), FLESH_LEG)
        c.box((x, 14, 5), (17.4, 4, 17.6), IRON if s < 0 else STRAP, (4, 0, 3), 3)                 # shackle, boot top
        f = m.bone(f"foot_{n}", f"leg_{n}3", (x, 5, 4), f"leg_{n}")
        f.box((x, 4.6, 1), (19, 9, 21), FLESH_LEG, (0, 0, 0), 3).box((x, 8.6, -1), (14, 4, 13), GROWTH, (12, 0, 0), 3)
        for dx in (-1, 0, 1):
            t = (x + dx * 6.6, 3.6, -15 + abs(dx) * 2)
            f.seg((x + dx * 5, 4.6, -5), t, 6.6, 6.6, FLESH_LEG, (0, 1, 0), 3, 0.6)
            spire(f, v3(t) + (0, 0.6, 0), (dx * 0.25, 0.05, -1), (0, -0.7, 0), 8, 4.8, CLAW, 3, 4)


def build(quality=1.0):
    reseed(11)
    m = Sculpt("brute", 2.0, 2, quality, K)
    torso(m)
    head(m)
    arm_left(m)
    arm_right(m)
    armour_chest(m)
    legs(m)
    return m


if __name__ == "__main__":
    build(0.5 if "--draft" in sys.argv else 1.0).save(f"{ASSETS}/geo/entity/boss/brute.geo.json", f"{ASSETS}/textures/entity/boss/brute.png", (6, 6))
    if "--art-only" not in sys.argv:
        import brute_anim
        brute_anim.save(ASSETS)
