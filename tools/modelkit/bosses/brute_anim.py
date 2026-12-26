"""Clips of the Brute. Names are fixed by docs/ASSETS.md section 2. The stride lengths and contact times are repeated in bosses/brute.json."""
import json
import math

import numpy as np

from animate import Actor, leg
from sculpt import G

FK = dict(hips_r="hips", ab="abdomen", chest="chest", neck="neck", head="head", jaw="jaw", hand_l="hand_l", hand_r="hand_r")
GROUND = 2.5
REST = dict(hips=(0, -2.6, 1), hips_r=(10, 4, 0), ab=(8, 2, 0), chest=(12, 2, -2), neck=(-10, -3, 0), head=(-14, -4, 2), jaw=(8, 0, 0),
            hl=(29, 19, -12), hl_pole=(0.9, 0.1, 0.8), hand_l=(-12, 0, 0), curl=0.4, hr=(-28, 16.5, -9), hr_pole=(-0.9, 0.2, 0.8), hand_r=(-6, 0, 0),
            fl=(11, GROUND, -5), fl_h=26.0, fl_t=0.0, fl_y=12.0, fr=(-12, GROUND, 5), fr_h=26.0, fr_t=0.0, fr_y=-16.0)


def solve(r, c):
    r.limb("arm_l1", "arm_l2", "hand_l", np.array(c["hl"]) * G, np.array(c["hl_pole"]) * G, True)
    r.limb("arm_r1", "arm_r2", "hand_r", np.array(c["hr"]) * G, np.array(c["hr_pole"]) * G, True)
    k = c["curl"]
    for i in range(3):
        r.rot[f"claw_l{i + 1}"] = np.array((0, 0, 0)) + np.array(((i - 1) * -(9 - 9 * k), 0, 10 + 62 * k))
    r.rot["thumb_l"] = np.array((-20 * k, 0, -8 - 34 * k))
    leg(r, "l", c["fl"], c["fl_h"], c["fl_y"], c["fl_t"])
    leg(r, "r", c["fr"], c["fr_h"], c["fr_y"], c["fr_t"])


def smooth(x):
    x = min(max(x, 0.0), 1.0)
    return x * x * (3 - 2 * x)


def shake(t, a, b, size, hz=17):
    if not a < t < b:
        return 0.0
    return size * math.sin(math.pi * (t - a) / (b - a)) ** 0.5 * math.sin(2 * math.pi * hz * t)


def step(p, x, z0, lift, stance, stride):
    """Place, heel and toe angle of a foot at phase p of the stride (0 = it lands)."""
    p %= 1.0
    half = stride * stance / 2
    if p < stance:
        f = p / stance
        roll = smooth((f - 0.6) / 0.4)
        return (x, GROUND + roll * 1.4, z0 - half + 2 * half * f), 20 + 8 * f + 26 * roll, 24 * roll
    f = (p - stance) / (1 - stance)
    return (x, GROUND + lift * math.sin(math.pi * f ** 0.85), z0 + half - 2 * half * smooth(f)), 54 - 34 * smooth(f * 1.15), 24 * (1 - smooth(f * 2.4))


WALK, WALK_STRIDE = 1.3, 50.0       # seconds, units
CHARGE, CHARGE_STRIDE = 0.56, 98.0


def actor(assets):
    a = Actor(json.load(open(f"{assets}/geo/entity/boss/brute.geo.json")), REST, FK, solve)
    a.clip("idle", 3.2, {
        0.0: REST,
        1.0: dict(chest=(9, 1, -2), hips=(0.4, -2.2, 1), head=(-12, -14, 3), jaw=(14, 0, 0), hl=(29.5, 20, -11.5), curl=0.55),
        1.9: dict(chest=(11, 3, -3), hips=(0.5, -2.4, 1.1), head=(-15, 10, -2), jaw=(18, 0, 0), curl=0.3),
        2.6: dict(chest=(14, 3, -1), hips=(0, -3.0, 1), head=(-18, 8, -3), jaw=(9, 0, 0), hl=(28.5, 18.4, -12.4)),
        3.2: REST}, loop=True, rate=0.2)

    # Heavy rolling walk. The hatch is carried in front of the chest, the stone fist is dragged and planted.
    W = dict(REST, hl=(24, 27, -22), hl_pole=(1, -0.1, 0.5), hand_l=(-30, 0, 20), curl=0.7)

    def walk_extra(t, c):
        w = 2 * math.pi * t / WALK
        p = t / WALK
        c["fl"], c["fl_h"], c["fl_t"] = step(p, 11, 1, 6, 0.6, WALK_STRIDE)
        c["fr"], c["fr_h"], c["fr_t"] = step(p + 0.5, -11, 1, 6, 0.6, WALK_STRIDE)
        c["hips"] = (1.8 * math.sin(w + 0.3), -3.6 + 1.3 * math.cos(2 * w - 3.9), 1)
        c["hips_r"] = (14, 7 * math.sin(w + 0.6), 5 * math.sin(w))
        c["ab"] = (9 + 2 * math.sin(2 * w), -4 * math.sin(w + 0.4), -3 * math.sin(w))
        c["chest"] = (13 + 2.5 * math.sin(2 * w - 0.8), -8 * math.sin(w + 0.3), -5 * math.sin(w - 0.3))
        c["neck"] = (-12, 4 * math.sin(w), 0)
        c["head"] = (-17 - 2 * math.sin(2 * w - 1), 4 * math.sin(w), 3 * math.sin(w))
        c["jaw"] = (12 + 5 * math.sin(2 * w), 0, 0)
        c["hl"] = (24 + 1.5 * math.sin(w), 27 + 1.2 * math.sin(2 * w), -21 - 2 * math.cos(w))
        q = (p - 0.02) % 1.0          # the stone fist lands with the left foot
        if q < 0.55:
            c["hr"] = (-28, 15.6, -20 + WALK_STRIDE * 0.55 * (q / 0.55))
        else:
            f = (q - 0.55) / 0.45
            c["hr"] = (-28 - 3 * math.sin(math.pi * f), 15.6 + 7 * math.sin(math.pi * f), -20 + WALK_STRIDE * 0.55 * (1 - smooth(f)))
    a.clip("walk_heavy", WALK, {0: W, WALK: W}, loop=True, extra=walk_extra, rate=0.065, events=((0.0, "step"), (WALK / 2, "step")))

    def roar_extra(t, c):
        s = shake(t, 0.75, 2.3, 3.0)
        c["head"] = (c["head"][0] + s, c["head"][1] + s, c["head"][2])
        c["chest"] = (c["chest"][0], c["chest"][1] + s * 0.3, c["chest"][2])
    a.clip("roar_phase_shift", 2.8, {
        0.0: REST,
        0.5: dict(hips=(0, -7, 3), hips_r=(24, 0, 0), ab=(16, 0, 0), chest=(24, 0, 0), neck=(6, 0, 0), head=(8, 0, 0), jaw=(2, 0, 0), hl=(24, 24, -14), curl=1.0, hr=(-24, 22, -14)),
        0.8: dict(hips=(0, -1.0, 0), hips_r=(-4, 0, 0), ab=(-8, 0, 0), chest=(-16, 0, 0), neck=(-22, 0, 0), head=(-26, 0, 2), jaw=(46, 0, 0),
                  hl=(48, 36, -12), hl_pole=(0.6, -0.6, 0.6), curl=0.0, hr=(-49, 34, -10), hr_pole=(-0.6, -0.6, 0.6)),
        1.7: dict(hips=(0, -1.4, 0), hips_r=(-3, 0, 0), ab=(-7, 3, 0), chest=(-14, 7, 0), neck=(-20, 6, 0), head=(-25, 8, -3), jaw=(44, 0, 0), hl=(47, 33, -14), curl=0.1, hr=(-49, 31, -12)),
        2.2: dict(chest=(0, 0, 0), jaw=(30, 0, 0), hl=(40, 26, -14), hr=(-40, 23, -12)),
        2.8: dict(REST)}, extra=roar_extra, rate=0.08, events=((0.75, "roar"),))

    # Drops the ram shoulder, scrapes the ground twice with a foot, eyes on the target: the player's sign to get out of the way.
    LOW = dict(REST, hips=(0, -7.5, 4), hips_r=(30, 26, -6), ab=(12, 10, -4), chest=(10, 12, -8), neck=(-16, -22, 6), head=(-22, -24, 10), jaw=(22, 0, 0),
               hl=(26, 17, -26), hl_pole=(1, 0.2, 0.5), hand_l=(-30, 0, 0), curl=0.9, hr=(-22, 24, -4), hr_pole=(-0.8, 0.5, 0.8), hand_r=(20, 0, 0),
               fl=(12, GROUND, -9), fr=(-12, GROUND, 12), fr_h=34.0)

    def tele_extra(t, c):
        for a0 in (0.40, 0.80):
            if a0 < t < a0 + 0.36:
                f = (t - a0) / 0.36
                c["fr"] = (-12, GROUND + 3.4 * math.sin(math.pi * min(1, f * 1.5)) * (f < 0.67), 4 + 18 * smooth(f) - 10 * math.sin(math.pi * f) * (f < 0.4))
                c["fr_t"] = 20 * math.sin(math.pi * f)
        s = shake(t, 0.9, 1.4, 1.6, 15)
        c["head"] = (c["head"][0] + s, c["head"][1] + s, c["head"][2])
    a.clip("charge_telegraph", 1.4, {
        0.0: REST, 0.4: LOW, 1.05: dict(LOW, hips=(0, -8.4, 7)), 1.25: dict(LOW, hips=(0, -9.4, 9), hips_r=(34, 28, -6), jaw=(36, 0, 0)), 1.4: dict(LOW, hips=(0, -9.0, 8), jaw=(40, 0, 0))},
        extra=tele_extra, rate=0.07, events=((0.45, "scrape"), (0.85, "scrape")))

    RAM = dict(LOW, hips=(0, -5.5, 2), hips_r=(36, 24, -4), hl=(26, 22, -18), hr=(-18, 26, 6), hand_r=(30, 0, 0), jaw=(34, 0, 0))

    def run_extra(t, c):
        w = 2 * math.pi * t / CHARGE
        p = t / CHARGE
        c["fl"], c["fl_h"], c["fl_t"] = step(p, 11, 5, 10, 0.36, CHARGE_STRIDE)
        c["fr"], c["fr_h"], c["fr_t"] = step(p + 0.5, -11, 5, 10, 0.36, CHARGE_STRIDE)
        c["hips"] = (1.2 * math.sin(w), -5.0 + 2.0 * math.cos(2 * w - 4.4), 2)
        c["hips_r"] = (36 + 3 * math.sin(2 * w), 24 + 6 * math.sin(w), -4 + 3 * math.sin(w))
        c["chest"] = (10 + 3 * math.sin(2 * w - 1), 12 - 6 * math.sin(w), -8)
        c["hl"] = (27, 22 + 4 * math.sin(w + 1), -10 - 16 * math.cos(w))
        c["hr"] = (-20, 26 + 3 * math.sin(w), 4 + 8 * math.cos(w))
    a.clip("charge_run", CHARGE, {0: RAM, CHARGE: RAM}, loop=True, extra=run_extra, rate=0.04, events=((0.0, "step"), (CHARGE / 2, "step")))

    a.clip("charge_impact", 1.0, {
        0.0: RAM,
        0.08: dict(RAM, hips=(0, -7, -4), hips_r=(30, 34, -2), chest=(4, 24, -4), head=(-4, -30, 14), jaw=(50, 0, 0), fl=(11, GROUND, -4), fr=(-11, GROUND, 14)),
        0.35: dict(REST, hips=(0, -4, 8), hips_r=(-6, 14, 4), ab=(-6, 6, 4), chest=(-10, 10, 6), neck=(6, 0, 0), head=(10, 8, -8), jaw=(30, 0, 0), hl=(40, 30, -10), curl=0.1, hr=(-38, 28, 2),
                   fl=(12, GROUND, 6), fr=(-13, GROUND, 14)),
        0.65: dict(REST, hips=(1, -5, 5), hips_r=(16, 6, 3), chest=(18, 4, 4), head=(0, 6, 8), fl=(12, GROUND, 2), fr=(-13, GROUND, 10)),
        1.0: REST}, rate=0.06, events=((0.02, "impact"),))

    # The stone fist goes up behind the head, hangs, and comes down in front with the whole body behind it.
    a.clip("slam_ground", 1.9, {
        0.0: REST,
        0.55: dict(hips=(1, -1.4, 3), hips_r=(-4, -14, 4), ab=(-6, -8, 4), chest=(-14, -14, 8), neck=(-4, 10, 0), head=(-6, 16, 0), jaw=(16, 0, 0), hl=(34, 28, -20), curl=0.2,
                   hr=(-26, 78, 8), hr_pole=(-1, 0.0, 0.5), hand_r=(-20, 0, 0)),
        0.82: dict(hips=(1, -0.8, 4), hips_r=(-8, -16, 5), chest=(-18, -16, 9), jaw=(34, 0, 0), hr=(-24, 80, 14), hand_r=(-30, 0, 0), fr=(-12, GROUND, 5)),
        0.96: dict(hips=(0, -9.0, -4), hips_r=(36, 14, -4), ab=(20, 8, -4), chest=(26, 12, -6), neck=(-24, -8, 0), head=(-24, -10, 0), jaw=(46, 0, 0), hl=(34, 26, -2),
                   hr=(-15, 15.0, -34), hr_pole=(-0.6, 1, 0.4), hand_r=(6, 0, 0), fr=(-13, GROUND, -12)),
        1.25: dict(hips=(0, -9.6, -3.6), hips_r=(37, 14, -4), chest=(27, 12, -6), head=(-20, -8, 0), jaw=(30, 0, 0), hr=(-15, 14.6, -34), fr=(-13, GROUND, -12)),
        1.9: REST}, rate=0.07, events=((0.96, "slam"),))

    # A flat, wide blow with the hatch arm from its left to its right.
    a.clip("swipe_heavy", 1.25, {
        0.0: REST,
        0.42: dict(hips=(1, -4, 3), hips_r=(10, 26, 0), ab=(6, 14, 0), chest=(6, 26, 4), neck=(-8, -22, 0), head=(-10, -28, 0), jaw=(20, 0, 0), hl=(50, 38, 8), hl_pole=(0.4, 0.2, 1),
                   hand_l=(0, 0, 0), curl=0.1, hr=(-24, 22, -14)),
        0.58: dict(hips=(0, -5, -2), hips_r=(20, -8, 0), ab=(10, -10, 0), chest=(14, -14, -4), neck=(-12, 8, 0), head=(-14, 14, 0), jaw=(42, 0, 0), hl=(20, 30, -35), hl_pole=(1, 0.4, 0.2), curl=0.2,
                   hr=(-34, 24, 2), fl=(11, GROUND, -12)),
        0.74: dict(hips_r=(18, -26, 0), ab=(10, -16, 0), chest=(14, -28, -6), head=(-12, 24, 0), hl=(-14, 26, -31), hl_pole=(1, 0.6, -0.1), curl=0.6, hr=(-38, 26, 8), fl=(11, GROUND, -12)),
        1.25: dict(REST)}, rate=0.06, events=((0.58, "swipe"),))

    def stagger_extra(t, c):
        s = shake(t, 0.05, 0.9, 3.0, 13)
        c["head"] = (c["head"][0] + s, c["head"][1] + s * 1.4, c["head"][2] + s)
    a.clip("armor_break_stagger", 1.7, {
        0.0: REST,
        0.12: dict(hips=(-2, -4, 6), hips_r=(-10, -18, 8), ab=(-10, -10, 6), chest=(-18, -16, 10), neck=(6, -16, 6), head=(-20, -20, 14), jaw=(50, 0, 0), hl=(46, 44, -6), hl_pole=(0.8, -0.3, 0.6), curl=0.0,
                   hr=(-44, 38, 4)),
        0.5: dict(hips=(1, -8, 9), hips_r=(20, -10, 4), ab=(14, -6, 4), chest=(24, -8, 4), neck=(8, 6, 0), head=(10, 14, -8), jaw=(28, 0, 0), hl=(14, 34, -26), hl_pole=(1, 0, 0.6), curl=0.7,
                  hr=(-32, 15.4, -10), fl=(13, GROUND, 4), fr=(-14, GROUND, 16)),
        1.0: dict(hips=(0, -7, 6), hips_r=(20, 4, -2), chest=(22, 6, -4), head=(0, -12, 6), jaw=(20, 0, 0), hl=(18, 28, -26), hr=(-30, 15.4, -12), fl=(13, GROUND, 2), fr=(-13, GROUND, 13)),
        1.7: REST}, extra=stagger_extra, rate=0.07, events=((0.05, "hurt"),))

    # On one knee, leaning on the stone fist, head hanging.
    D = dict(REST, hips=(1, -12, 5), hips_r=(26, -8, 4), ab=(16, 0, 2), chest=(22, 4, -4), neck=(16, 4, 0), head=(18, 6, 8), jaw=(26, 0, 0), hl=(30, 12, -16), curl=0.2, hr=(-27, 15.6, -26),
             fl=(13, GROUND, -13), fr=(-12, GROUND + 0.6, 20), fr_h=66.0, fr_t=36.0)
    a.clip("stunned", 2.0, {0.0: D,
                            0.5: dict(hips=(1.8, -11.4, 5), chest=(20, 2, -6), neck=(14, 10, 0), head=(16, 14, 12), jaw=(30, 0, 0)),
                            1.0: dict(hips=(1, -12.4, 5), chest=(24, 5, -3), neck=(18, 0, 0), head=(20, -2, 0), jaw=(24, 0, 0)),
                            1.5: dict(hips=(0.2, -11.8, 5), chest=(21, 6, -2), neck=(14, -8, 0), head=(15, -12, -8), jaw=(30, 0, 0)),
                            2.0: D}, loop=True, rate=0.12)

    def death_extra(t, c):
        s = shake(t, 0.1, 1.2, 2.6, 13)
        c["head"] = (c["head"][0] + s, c["head"][1] + s, c["head"][2])
    a.clip("death", 3.6, {
        0.0: REST,
        0.3: dict(hips=(-1, -3, 4), hips_r=(-12, -8, 6), ab=(-12, 0, 0), chest=(-22, -6, 8), neck=(-14, 0, 0), head=(-30, 0, 8), jaw=(56, 0, 0), hl=(48, 42, -4), hl_pole=(0.8, -0.3, 0.6), curl=0.0, hr=(-46, 40, 0)),
        0.9: dict(hips=(1, -9, 5), hips_r=(18, 6, -4), ab=(12, 0, 0), chest=(18, 4, -4), neck=(-6, 0, 0), head=(-8, -8, 0), jaw=(36, 0, 0), hl=(20, 30, -22), hl_pole=(1, 0, 0.6), curl=0.6, hr=(-30, 15.6, -18),
                  fl=(13, GROUND, -6), fr=(-13, GROUND, 12)),
        1.5: dict(hips=(1, -14.5, 4), hips_r=(24, 0, 2), ab=(14, 0, 0), chest=(16, 0, 0), neck=(-10, 0, 0), head=(-14, 10, 0), jaw=(40, 0, 0), hl=(32, 11, -14), hr=(-28, 15.6, -24),
                  fl=(13, GROUND + 0.6, 16), fl_h=70.0, fl_t=40.0, fr=(-13, GROUND + 0.6, 20), fr_h=70.0, fr_t=40.0),                                     # to its knees
        2.05: dict(hips=(0, -16, 0), hips_r=(48, 0, 4), ab=(16, 0, 0), chest=(14, 0, 2), neck=(-10, 0, 0), head=(-12, 6, 0), jaw=(44, 0, 0), hl=(36, 11, -34), hl_pole=(1, 0.5, 0.2), hr=(-34, 15.6, -30)),
        2.35: dict(hips=(0, -20.5, -2), hips_r=(78, 0, 3), ab=(6, 0, 0), chest=(4, 0, 2), neck=(-20, 0, 0), head=(-26, 26, 8), jaw=(38, 0, 0), hl=(40, 6, -44), hl_pole=(1, 0.8, 0.1), hand_l=(-70, 0, 0), curl=0.1,
                   hr=(-36, 11, -34), hr_pole=(-1, 0.8, 0.1), fl=(13, GROUND, 24), fl_h=84.0, fl_t=70.0, fr=(-13, GROUND, 27), fr_h=84.0, fr_t=70.0),        # and on its face
        2.6: dict(hips=(0, -19.8, -2), hips_r=(76, 0, 3), head=(-24, 27, 9), jaw=(30, 0, 0)),
        3.6: dict(hips=(0, -20.6, -2), hips_r=(79, 0, 3), ab=(6, 0, 0), chest=(3, 0, 2), neck=(-18, 0, 0), head=(-24, 28, 10), jaw=(22, 0, 0), hl=(40, 6, -44), curl=0.0, hr=(-36, 11, -34),
                  fl=(13, GROUND, 24), fr=(-13, GROUND, 27))}, extra=death_extra, rate=0.08, events=((0.1, "hurt"), (1.45, "knee"), (2.3, "fall")))
    return a


def save(assets):
    actor(assets).save(f"{assets}/animations/entity/boss/brute.animation.json")


if __name__ == "__main__":
    import brute
    save(brute.ASSETS)
