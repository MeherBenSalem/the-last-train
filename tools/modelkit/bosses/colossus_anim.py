"""Clips of the Colossus. Names are fixed by docs/ASSETS.md section 2."""
import json
import math

import numpy as np

from animate import Actor, leg, reach3
from sculpt import G, basis, euler

FK = dict(hips_r="hips", ab="abdomen", chest="chest", neck="neck", head="head", jaw="jaw", spires="spires",
          al1="arm_l1", al2="arm_l2", hand_l="hand_l", ar1="arm_r1", ar2="arm_r2", ar3="arm_r3", hand_r="hand_r")
# Standing: knees bent, chest thrown forward, the great arm hanging in front like a wall.
REST = dict(hips=(0, -20, 6), hips_r=(12, 6, 0), ab=(16, 2, -2), chest=(14, 3, -4), neck=(-26, -6, 4), head=(-20, -4, 0), jaw=(14, 0, 0), spires=(0, 0, 0),
            hl=(66, 44, -48), hl_pole=(0.9, 0.1, 0.8), hand_l=(-18, 0, -4), curl_l=0.35,
            hr=(-62, 62, -40), hr_pole=(-1, 0.35, 0.7), hr_bend=42.0, hand_r=(-24, 0, 6), curl_r=0.3,
            fl=(33, 5, -8), fl_h=38.0, fl_t=0.0, fl_y=14.0, fr=(-31, 5, 16), fr_h=38.0, fr_t=0.0, fr_y=-16.0)


def solve(r, c):
    if "hl" in c:
        r.limb("arm_l1", "arm_l2", "hand_l", np.array(c["hl"]) * G, np.array(c["hl_pole"]) * G, True)
    if "hr" in c:
        reach3(r, "arm_r1", "arm_r2", "arm_r3", "hand_r", np.array(c["hr"]) * G, np.array(c["hr_pole"]) * G, c["hr_bend"])
    k = c["curl_l"]
    for i in range(4):
        r.rot[f"claw_l{i + 1}"] = np.array((-14 - 44 * k + (i % 2) * 5, 0, (i - 1.5) * (5 - 5 * k)))
        r.rot[f"claw_l{i + 1}b"] = np.array((-10 - 52 * k, 0, 0))
    r.rot["thumb_l"] = np.array((-10 - 30 * k, 0, 10 + 34 * k))
    k = c["curl_r"]
    for i in range(3):
        r.rot[f"blade_r{i + 1}"] = np.array((-8 - 50 * k, 0, (i - 1) * (7 - 6 * k)))
    r.rot["thumb_r"] = np.array((-20 * k, 0, 24 * k))
    if "_ropes" in c:
        t, amount, period, lean = c["_ropes"]
        for i in range(1, 9):
            w = 2 * math.pi * t / period + i * 1.3
            r.rot[f"rope_{i}"] = np.array((lean + amount * math.sin(w), 0, amount * 0.6 * math.cos(w)))
            r.rot[f"rope_{i}b"] = np.array((lean * 0.5 + amount * 1.4 * math.sin(w - 0.9), 0, amount * 0.8 * math.cos(w - 0.9)))
    leg(r, "l", c["fl"], c["fl_h"], c["fl_y"], c["fl_t"])
    leg(r, "r", c["fr"], c["fr_h"], c["fr_y"], c["fr_t"])


CYCLE = 1.4          # seconds of one full stride at the authored speed
STRIDE = 224.0       # units covered by one stride (14 blocks); ColossusGait uses the same
STANCE = 0.42        # share of the stride a foot stays planted
HAND_FROM, HAND_TO = 0.56, 0.86   # when the great fist carries weight


def smooth(x):
    x = min(max(x, 0.0), 1.0)
    return x * x * (3 - 2 * x)


def ropes(t, c, amount=5.0, period=1.6, lean=0.0):
    c["_ropes"] = (t, amount, period, lean)


def foot_cycle(p, x, z0, lift, stance=STANCE, stride=STRIDE):
    """Place, heel and toe angles of a foot at phase p of the stride (0 = it lands)."""
    half = stride * stance / 2
    if p < stance:
        f = p / stance
        z = z0 - half + 2 * half * f
        roll = smooth((f - 0.55) / 0.45)
        return (x, 5 + roll * 3, z), 30 + 10 * f + 34 * roll, 24 * roll
    f = (p - stance) / (1 - stance)
    e = smooth(f)
    z = z0 + half - 2 * half * e
    y = 5 + lift * math.sin(math.pi * f ** 0.85)
    return (x, y, z), 74 - 44 * smooth(f * 1.15), 42 * math.sin(math.pi * min(1, f * 1.4)) * (1 - f) + 24 * (1 - smooth(f * 3))


RUN = dict(hips=(0, -27, 10), hips_r=(26, 0, 0), ab=(16, 0, 0), chest=(12, 0, 0), neck=(-24, -4, 2), head=(-30, -3, 0), jaw=(20, 0, 0), curl_l=0.85, curl_r=0.35,
           hl=(62, 60, -70), hr=(-66, 92, -40), hand_l=(8, 0, 0), hand_r=(-10, 0, 8), fl_y=6.0, fr_y=-6.0)


def run_extra(t, c):
    p = (t / CYCLE) % 1.0
    w = 2 * math.pi * p
    c["fl"], c["fl_h"], c["fl_t"] = foot_cycle(p, 25, 4, 40)
    c["fr"], c["fr_h"], c["fr_t"] = foot_cycle((p + 0.5) % 1.0, -24, 4, 44)
    # Falls onto each foot, drives up off it; heavier on the left.
    c["hips"] = (3 * math.sin(w), -27 + 7.0 * math.cos(2 * w - 4.4) - 2.5 * math.cos(w - 1.2), 10)
    c["hips_r"] = (26 + 4 * math.sin(2 * w - 1.0), 9 * math.sin(w + 0.4), 4 * math.sin(w))
    c["ab"] = (16 + 3 * math.sin(2 * w - 1.6), -7 * math.sin(w + 0.3), -3 * math.sin(w))
    c["chest"] = (12 + 5 * math.sin(2 * w - 2.0), -10 * math.sin(w + 0.1), -5 * math.sin(w - 0.4))
    c["neck"] = (-24 - 4 * math.sin(2 * w - 1.6), -4 + 5 * math.sin(w), 2)
    c["head"] = (-30 - 5 * math.sin(2 * w - 2.2), -3 + 4 * math.sin(w), 3 * math.sin(w))
    c["jaw"] = (20 + 9 * math.sin(2 * w - 0.6), 0, 0)
    c["spires"] = (3 * math.sin(2 * w - 2.8), 0, 2 * math.sin(w - 0.8))
    # The fist lands with the right foot and is dragged back under the body.
    q = (p - HAND_FROM) % 1.0
    span = HAND_TO - HAND_FROM
    if q < span:
        f = q / span
        c["hl"] = (64, 40 + 2 * f, -112 + STRIDE * span * f)
        c["hand_l"] = (20 - 30 * f, 0, 0)
    else:
        f = (q - span) / (1 - span)
        c["hl"] = (64 + 14 * math.sin(math.pi * f), 40 + 52 * math.sin(math.pi * f ** 0.9), -112 + STRIDE * span * (1 - smooth(f)))
        c["hand_l"] = (-10 + 30 * f, 0, 0)
    c["hr"] = (-66 - 10 * math.cos(w), 96 + 16 * math.sin(w * 1.0 + 0.6), -38 - 44 * math.cos(w + 0.2))
    c["curl_r"] = 0.35 + 0.15 * math.sin(w)
    ropes(t, c, 13, CYCLE, 18)


CRAWL = dict(hips=(0, -72, 34), hips_r=(74, 0, 0), ab=(6, 0, 0), chest=(2, 0, 0), neck=(-34, 0, 0), head=(-40, 0, 0), jaw=(30, 0, 0), curl_l=0.2, curl_r=0.15,
             hl=(48, 22, -118), hl_pole=(0.55, 1, 0.35), hand_l=(-70, 0, 0), hr=(-46, 24, -84), hr_pole=(-0.6, 1, 0.3), hr_bend=70.0, hand_r=(-70, 0, 0),
             fl=(44, 6, 96), fl_h=74.0, fl_t=30.0, fl_y=20.0, fr=(-42, 6, 116), fr_h=74.0, fr_t=30.0, fr_y=-20.0)


def crawl_extra(t, c):
    p = t / 1.6
    w = 2 * math.pi * p

    def pull(p, x, front, back, y, lift):
        p %= 1.0
        if p < 0.6:
            f = p / 0.6
            return (x, y, front + (back - front) * f)
        f = (p - 0.6) / 0.4
        return (x + 6 * math.sin(math.pi * f) * (1 if x > 0 else -1), y + lift * math.sin(math.pi * f), back + (front - back) * smooth(f))

    c["hl"] = pull(p, 50, -142, -66, 24, 24)
    c["hr"] = pull(p + 0.5, -46, -146, -64, 24, 26)
    c["fl"], c["fr"] = pull(p + 0.45, 42, 78, 128, 6, 14), pull(p + 0.95, -40, 78, 128, 6, 14)
    c["hips"] = (5 * math.sin(w), -72 + 3 * math.sin(2 * w), 34)
    c["hips_r"] = (74, 8 * math.sin(w), 7 * math.sin(w))
    c["chest"] = (2 + 3 * math.sin(2 * w), -10 * math.sin(w), 6 * math.sin(w + 0.6))
    c["neck"] = (-34, 8 * math.sin(w), 0)
    c["head"] = (-40 + 4 * math.sin(2 * w), 4 * math.sin(w), 5 * math.sin(w))
    c["jaw"] = (30 + 12 * math.sin(2 * w), 0, 0)
    ropes(t, c, 9, 1.6, -40)


def shake(t, a, b, size, hz=17):
    """A tremble between times a and b."""
    if not a < t < b:
        return 0.0
    f = (t - a) / (b - a)
    return size * math.sin(math.pi * f) ** 0.5 * math.sin(2 * math.pi * hz * t)


def actor(assets):
    a = Actor(json.load(open(f"{assets}/geo/entity/boss/colossus.geo.json")), REST, FK, solve)

    def idle_extra(t, c):
        ropes(t, c, 4, 2.4)
    a.clip("idle_tower", 4.8, {
        0: dict(chest=(14, 3, -4), hips=(0, -20, 6), head=(-20, -4, 0), jaw=(12, 0, 0), curl_l=0.30, spires=(0, 0, 0), hl=(66, 44, -48)),
        1.2: dict(chest=(11, 2, -4), hips=(0.6, -18.8, 6), head=(-17, -10, 2), jaw=(17, 0, 0), curl_l=0.42, spires=(2, 0, 1), hl=(67, 45.5, -47)),
        2.4: dict(chest=(12.5, 3, -5), hips=(0.8, -18.2, 6.4), head=(-21, 3, -2), jaw=(20, 0, 0), curl_l=0.34, spires=(0, 0, 0), hl=(66.5, 46, -48)),
        3.6: dict(chest=(16, 4, -3), hips=(0.2, -20.6, 6), head=(-23, 6, 0), jaw=(13, 0, 0), curl_l=0.24, spires=(-2, 0, -1), hl=(65.5, 43.5, -49)),
        4.8: dict(chest=(14, 3, -4), hips=(0, -20, 6), head=(-20, -4, 0), jaw=(12, 0, 0), curl_l=0.30, spires=(0, 0, 0), hl=(66, 44, -48))},
        loop=True, extra=idle_extra, rate=0.2)

    a.clip("stride_chase", CYCLE, {0: RUN, CYCLE: RUN}, loop=True, extra=run_extra, rate=0.07,
           events=((0.0, "step_l"), (CYCLE / 2, "step_r"), (CYCLE * HAND_FROM, "fist")))
    a.clip("roof_crawl", 1.6, {0: CRAWL, 1.6: CRAWL}, loop=True, extra=crawl_extra, rate=0.08, events=((0.0, "fist"), (0.8, "claw")))

    # Rises out of the pit: the great hand first, then the blades, the crown, the shoulders; then it stands and roars.
    def emerge_extra(t, c):
        s = shake(t, 0.9, 1.5, 1.2) + shake(t, 2.0, 2.4, 1.0) + shake(t, 6.9, 9.2, 1.4)
        h = c["head"]
        c["head"] = (h[0] + s * 1.6, h[1] + s, h[2])
        ch = c["chest"]
        c["chest"] = (ch[0], ch[1], ch[2] + s * 0.4)
        ropes(t, c, 8, 1.5, 6)
    up = dict(hl_pole=(0.8, 1.0, 0.2), hr_pole=(-0.9, 1.0, 0.2))
    a.clip("emerge_hangar", 10.0, {
        0.0: dict(hips=(0, -330, 20), hips_r=(20, 0, 0), ab=(12, 0, 0), chest=(10, 0, 0), neck=(10, 0, 0), head=(20, 0, 0), jaw=(4, 0, 0), curl_l=0.0, curl_r=0.0,
                  hl=(60, -70, -40), hl_pole=(0.8, 0.2, 0.8), hand_l=(-40, 0, 0), hr=(-60, -90, -20), hr_pole=(-0.9, 0.2, 0.8), hand_r=(-20, 0, 0),
                  fl=(30, -205, 10), fr=(-30, -205, 10), fl_h=38.0, fr_h=38.0),
        0.7: dict(hl=(64, 66, -66), hand_l=(-30, 0, 0), curl_l=0.0, **up),
        1.0: dict(hips=(0, -275, 24), hl=(66, 22, -86), hand_l=(-78, 0, 0), curl_l=0.5, hr=(-60, -40, -30)),                  # the hand comes down
        1.8: dict(hips=(2, -262, 24), chest=(14, 0, 4), hr=(-66, 78, -58), hand_r=(-20, 0, 0)),
        2.1: dict(hr=(-70, 26, -84), hand_r=(-70, 0, 0), curl_r=0.45, head=(24, 0, 0), neck=(8, 0, 0)),                        # the blades bite
        3.2: dict(hips=(0, -170, 26), hips_r=(30, 0, 0), chest=(22, 0, 0), neck=(4, 0, 0), head=(14, 0, 0), jaw=(8, 0, 0),
                  hl=(68, 22, -86), hr=(-72, 26, -84), fl=(32, -110, 30), fr=(-32, -120, 20)),
        4.3: dict(hips=(3, -96, 24), hips_r=(36, 4, 0), ab=(18, 0, 0), chest=(18, 4, -3), neck=(-14, 8, 0), head=(-14, 6, 0), jaw=(16, 0, 0),
                  hl=(68, 22, -86), hr=(-72, 26, -84), hl_pole=(0.9, 0.6, 0.6), hr_pole=(-1, 0.6, 0.6), fl=(38, -30, -6), fr=(-32, -70, 40)),
        5.0: dict(hips=(6, -74, 14), hips_r=(38, 8, 3), fl=(38, 5, -34), fl_h=40.0, fr=(-32, -40, 44), hl=(70, 22, -84), curl_l=0.5, hr=(-72, 28, -82)),   # a foot on the edge
        5.9: dict(hips=(4, -40, 2), hips_r=(26, 6, 0), chest=(16, 2, -2), neck=(-16, 0, 0), head=(-18, 0, 0), hl=(72, 40, -70), hand_l=(-30, 0, 0),
                  hr=(-72, 52, -62), hand_r=(-30, 0, 0), fl=(36, 5, -30), fr=(-34, 24, 26), fr_h=50.0),
        6.5: dict(hips=(0, -20, 4), hips_r=(8, 4, 0), ab=(6, 0, 0), chest=(4, 0, 0), neck=(-6, 0, 0), head=(-6, 0, 0), jaw=(10, 0, 0),
                  hl=(78, 62, -40), hr=(-76, 80, -36), fr=(-34, 5, 18), fr_h=38.0, curl_l=0.7, curl_r=0.6, spires=(-4, 0, 0)),
        7.0: dict(hips=(0, -26, 8), hips_r=(12, 2, 0), ab=(16, 0, 0), chest=(20, 0, 0), neck=(4, 0, 0), head=(8, 0, 0), jaw=(6, 0, 0)),                       # draws breath
        7.5: dict(hips=(0, -10, 0), hips_r=(-4, 0, 0), ab=(-8, 0, 0), chest=(-16, 0, 0), neck=(-30, 0, 4), head=(-34, 0, 3), jaw=(58, 0, 0),
                  hl=(112, 84, -30), hr=(-112, 104, -34), hl_pole=(0.9, 0.2, 0.8), hr_pole=(-1, 0.4, 0.7), curl_l=0.12, curl_r=0.05, spires=(8, 0, 0)),        # and lets go
        8.9: dict(hips=(0, -11, 0), hips_r=(-3, 4, 0), ab=(-7, 0, 0), chest=(-14, 6, 0), neck=(-28, 6, -3), head=(-32, 6, -3), jaw=(54, 0, 0),
                  hl=(110, 80, -34), hr=(-110, 100, -38), curl_l=0.2, curl_r=0.1, spires=(6, 0, 0)),
        10.0: dict(REST, jaw=(12, 0, 0))}, extra=emerge_extra, rate=0.1,
        events=((1.0, "fist"), (2.1, "claw"), (5.0, "step_l"), (6.5, "step_r"), (7.4, "roar")))

    def roar_extra(t, c):
        s = shake(t, 1.0, 2.9, 1.5)
        c["head"] = (c["head"][0] + s * 1.5, c["head"][1] + s, c["head"][2])
        c["jaw"] = (c["jaw"][0] + s * 1.5, 0, 0)
        ropes(t, c, 10, 0.7, -14 * smooth(t - 0.8) * smooth(3.4 - t))
    a.clip("roar_shockwave", 3.8, {
        0.0: REST,
        0.7: dict(hips=(0, -34, 12), hips_r=(22, 0, 0), ab=(20, 0, 0), chest=(22, 0, 0), neck=(2, 0, 0), head=(6, 0, 0), jaw=(4, 0, 0), hl=(58, 78, -28), hr=(-54, 92, -20),
                  fl=(33, 34, -10), fl_h=50.0, curl_l=0.9, curl_r=0.8),
        1.0: dict(hips=(0, -16, 2), hips_r=(4, 0, 0), ab=(0, 0, 0), chest=(-8, 0, 0), neck=(-28, 0, 0), head=(-34, 0, 0), jaw=(60, 0, 0), hl=(104, 66, -52), hr=(-104, 90, -46),
                  fl=(35, 5, -22), fl_h=36.0, curl_l=0.1, curl_r=0.05, spires=(9, 0, 0)),                                                                       # stamps as the roar breaks
        2.6: dict(hips=(0, -18, 2), hips_r=(6, 2, 0), ab=(2, 0, 0), chest=(-5, 4, 0), neck=(-26, 6, 0), head=(-30, 8, 0), jaw=(56, 0, 0), hl=(102, 62, -54), hr=(-102, 86, -48),
                  fl=(35, 5, -22), curl_l=0.2, curl_r=0.12, spires=(6, 0, 0)),
        3.8: REST}, extra=roar_extra, rate=0.08, events=((1.0, "step_l"), (1.0, "roar")))

    # The great arm goes up over the shoulder, hangs there long enough to be seen, and comes down to its left.
    def slam_extra(t, c):
        ropes(t, c, 9, 1.0, 14)
    a.clip("slam_locomotive", 3.2, {
        0.0: RUN,
        0.8: dict(hips=(-6, -22, 12), hips_r=(12, -14, 4), ab=(2, -12, 4), chest=(-4, -22, 6), neck=(-14, 16, 0), head=(-14, 22, 0), jaw=(14, 0, 0),
                  hl=(74, 226, 34), hl_pole=(1, 0.0, 0.6), hand_l=(20, 0, 0), curl_l=0.9, hr=(-78, 84, -30)),
        1.45: dict(hips=(-8, -20, 13), hips_r=(8, -16, 5), ab=(0, -14, 5), chest=(-10, -26, 8), neck=(-14, 20, 0), head=(-14, 28, 0), jaw=(30, 0, 0),
                   hl=(66, 240, 44), hl_pole=(1, 0.0, 0.6), hand_l=(30, 0, 0), curl_l=1.0, hr=(-80, 80, -26), spires=(-6, 0, 0)),
        1.7: dict(hips=(12, -34, 0), hips_r=(24, 14, -8), ab=(18, 14, -10), chest=(22, 22, -16), neck=(-24, 10, 0), head=(-20, 24, 0), jaw=(48, 0, 0),
                  hl=(142, 96, -52), hl_pole=(0.3, 1, 0.4), hand_l=(-20, 0, 0), curl_l=1.0, hr=(-70, 104, 10), spires=(10, 0, 0)),                                # the blow lands
        2.15: dict(hips=(13, -36, 0), hips_r=(25, 15, -8), ab=(18, 14, -10), chest=(23, 23, -17), neck=(-24, 10, 0), head=(-22, 28, 0), jaw=(40, 0, 0),
                   hl=(142, 93, -52), curl_l=0.6, spires=(-3, 0, 0)),
        2.7: dict(hips=(2, -28, 8), hips_r=(22, 4, 0), ab=(16, 4, 0), chest=(12, 6, 0), hl=(98, 92, -66), hl_pole=(0.9, 0.3, 0.8), curl_l=0.7, jaw=(24, 0, 0)),
        3.2: dict(RUN, hl_pole=REST["hl_pole"])}, extra=slam_extra, rate=0.08, events=((1.7, "slam"),))

    # Throws itself at a carriage on its left and holds on with both hands. 1.2 s onward repeats.
    HOLD = dict(hips=(16, -40, 0), hips_r=(30, 26, -6), ab=(16, 20, -8), chest=(14, 26, -10), neck=(-28, 16, 0), head=(-26, 22, 0), jaw=(36, 0, 0),
                hl=(150, 92, -46), hl_pole=(0.3, 1, 0.5), hand_l=(-58, 0, 0), curl_l=0.85, hr=(116, 96, -96), hr_pole=(0, 1, 0.1), hr_bend=24.0, hand_r=(-50, 0, 0), curl_r=0.7)

    def hold_extra(t, c):
        w = 2 * math.pi * (t - 1.2) / 1.4
        if t > 1.2:
            c["hips"] = (16 + 3 * math.sin(w), -40 + 4 * math.sin(2 * w), 6 * math.cos(w) - 6)
            c["chest"] = (14 + 5 * math.sin(2 * w + 1), 26 + 5 * math.sin(w), -10 + 3 * math.sin(w))
            c["head"] = (-26 + 6 * math.sin(2 * w), 22 + 7 * math.sin(w + 1), 4 * math.sin(w))
            c["jaw"] = (36 + 12 * math.sin(2 * w), 0, 0)
        ropes(t, c, 12, 1.4, 14)
    a.clip("grapple_carriage", 4.0, {
        0.0: RUN,
        0.55: dict(hips=(-8, -36, 14), hips_r=(28, -8, 0), ab=(14, -8, 0), chest=(8, -14, 0), neck=(-22, 14, 0), head=(-24, 18, 0), jaw=(20, 0, 0),
                   hl=(96, 150, 10), hl_pole=(1, 0.2, 0.6), hand_l=(10, 0, 0), curl_l=0.05, hr=(-46, 140, -60), hr_bend=42.0, curl_r=0.05),
        0.9: dict(HOLD, curl_l=0.05, curl_r=0.05, jaw=(56, 0, 0), hl=(146, 112, -46), hr=(110, 122, -96)),
        1.2: HOLD, 4.0: HOLD}, extra=hold_extra, rate=0.1, events=((1.0, "slam"),))

    def leap_extra(t, c):
        ropes(t, c, 6, 1.2, -36 * smooth((t - 0.6) * 4) * smooth((1.9 - t) * 4))
    a.clip("leap_over_track", 2.6, {
        0.0: RUN,
        0.45: dict(hips=(0, -58, 16), hips_r=(40, 0, 0), ab=(20, 0, 0), chest=(16, 0, 0), neck=(-34, 0, 0), head=(-32, 0, 0), jaw=(10, 0, 0),
                   hl=(70, 34, -40), curl_l=1.0, hr=(-72, 44, -30), curl_r=0.9, fl=(30, 5, -6), fl_h=52.0, fr=(-30, 5, 10), fr_h=52.0),                       # gathers itself
        0.7: dict(hips=(0, -6, -4), hips_r=(20, 0, 0), ab=(-4, 0, 0), chest=(-10, 0, 0), neck=(-26, 0, 0), head=(-24, 0, 0), jaw=(48, 0, 0),
                  hl=(104, 214, -58), hl_pole=(1, -0.2, 0.5), curl_l=0.1, hr=(-100, 226, -50), hr_pole=(-1, 0, 0.6), curl_r=0.05,
                  fl=(28, 4, 40), fl_h=74.0, fl_t=50.0, fr=(-28, 4, 48), fr_h=74.0, fr_t=50.0),                                                                # the ground lets go
        1.2: dict(hips=(0, -8, 0), hips_r=(46, 0, 0), ab=(8, 0, 0), chest=(0, 0, 0), neck=(-40, 0, 0), head=(-34, 0, 0), jaw=(54, 0, 0),
                  hl=(118, 186, -70), curl_l=0.0, hr=(-116, 198, -60), curl_r=0.0, fl=(36, 62, 52), fl_h=70.0, fl_t=40.0, fr=(-36, 52, 70), fr_h=70.0, fr_t=40.0),   # over the train
        1.7: dict(hips=(0, -16, 0), hips_r=(18, 0, 0), ab=(8, 0, 0), chest=(6, 0, 0), neck=(-28, 0, 0), head=(-20, 0, 0), jaw=(30, 0, 0),
                  hl=(92, 70, -80), hl_pole=REST["hl_pole"], curl_l=0.7, hr=(-88, 86, -76), hr_pole=REST["hr_pole"], curl_r=0.4,
                  fl=(32, 5, -30), fl_h=30.0, fl_t=0.0, fr=(-32, 5, -8), fr_h=32.0, fr_t=0.0),                                                                # lands
        1.95: dict(hips=(0, -66, 10), hips_r=(44, 0, 0), ab=(20, 0, 0), chest=(16, 0, 0), neck=(-36, 0, 0), head=(-30, 0, 0), jaw=(44, 0, 0),
                   hl=(78, 34, -74), curl_l=1.0, hr=(-80, 40, -70), curl_r=0.7, fl=(32, 5, -28), fl_h=54.0, fr=(-32, 5, -6), fr_h=54.0, spires=(12, 0, 0)),
        2.6: dict(RUN, fl=REST["fl"], fr=REST["fr"], fl_h=38.0, fr_h=38.0, spires=(0, 0, 0))}, extra=leap_extra, rate=0.08,
        events=((0.62, "leap"), (1.72, "land")))

    # Rips an arch or a tower down with the blades: up on the right, across and through.
    a.clip("smash_structure", 2.4, {
        0.0: RUN,
        0.75: dict(hips=(4, -20, 8), hips_r=(8, 12, -4), ab=(-2, 12, -4), chest=(-10, 24, -8), neck=(-24, -10, 0), head=(-20, -20, 0), jaw=(30, 0, 0),
                   hr=(-92, 236, 20), hr_pole=(-1, 0.1, 0.7), hr_bend=22.0, hand_r=(20, 0, 0), curl_r=0.0, hl=(82, 70, -30)),
        1.0: dict(hips=(4, -18, 8), chest=(-13, 28, -9), hr=(-88, 244, 30), hr_bend=18.0, spires=(-5, 0, 0)),
        1.2: dict(hips=(-10, -30, 0), hips_r=(22, -12, 6), ab=(14, -14, 8), chest=(16, -24, 12), neck=(-26, -6, 0), head=(-22, -18, 0), jaw=(52, 0, 0),
                  hr=(-150, 170, -66), hr_pole=(-0.4, 1, 0.5), hr_bend=16.0, hand_r=(-16, 0, 0), curl_r=0.25, hl=(70, 96, 6), spires=(8, 0, 0)),              # the blades go through
        1.45: dict(hips_r=(28, -14, 6), chest=(24, -28, 14), hr=(-112, 72, -92), hr_bend=30.0, curl_r=0.5),
        2.4: dict(RUN, hr_pole=REST["hr_pole"], hr_bend=42.0)}, extra=slam_extra, rate=0.08, events=((1.2, "smash"),))

    def flinch_extra(t, c):
        s = shake(t, 0.05, 0.8, 2.2, 13)
        c["head"] = (c["head"][0] + s, c["head"][1] + s * 1.3, c["head"][2] + s)
        ropes(t, c, 14, 0.6, -18)
    a.clip("weakpoint_flinch", 1.5, {
        0.0: RUN,
        0.16: dict(hips=(-10, -16, 18), hips_r=(-2, -16, 8), ab=(-8, -14, 8), chest=(-18, -22, 12), neck=(-4, -24, 10), head=(-38, -26, 14), jaw=(62, 0, 0),
                   hl=(70, 128, -70), hl_pole=(1, 0.3, 0.4), curl_l=0.05, hr=(-104, 150, -28), curl_r=0.0, spires=(-14, 0, 6)),
        0.5: dict(hips=(-8, -34, 20), hips_r=(20, -12, 6), ab=(14, -10, 6), chest=(18, -16, 10), neck=(4, -18, 6), head=(-6, -20, 10), jaw=(40, 0, 0),
                  hl=(28, 142, -58), curl_l=0.7, hr=(-90, 96, -30), curl_r=0.5, spires=(8, 0, -3)),                                                            # folds over the wound
        1.5: dict(RUN, hl_pole=REST["hl_pole"], spires=(0, 0, 0))}, extra=flinch_extra, rate=0.07, events=((0.05, "hurt"),))

    # In the tunnel: flat on the ground, the great arm stretched out along the track until the door comes down on it.
    REACH = dict(CRAWL, hips=(-6, -72, 30), hips_r=(72, -10, 0), chest=(-4, -14, 0), hl=(18, 62, -176), hl_pole=(0.8, 1, 0.2), hand_l=(-84, 0, 0), curl_l=0.85, head=(-42, 8, 0), jaw=(40, 0, 0))

    def sever_extra(t, c):
        s = shake(t, 0.0, 0.8, 1.2) + shake(t, 0.85, 3.2, 3.0, 11)
        c["head"] = (c["head"][0] + s * 1.4, c["head"][1] + s * 1.6, c["head"][2] + s)
        c["chest"] = (c["chest"][0], c["chest"][1] + s * 0.6, c["chest"][2])
        ropes(t, c, 12, 0.7, -40)
    a.clip("sever_retreat_tunnel", 6.0, {
        0.0: REACH,
        0.8: dict(REACH, hl=(18, 60, -180)),
        1.0: dict(REACH, hl=(26, 104, -96), hl_pole=(1, 0.6, 0.4), hips=(-4, -64, 52), chest=(-22, -10, 0), neck=(-44, 0, 0), head=(-46, 0, 0), jaw=(66, 0, 0)),     # the door falls
        1.7: dict(REACH, hl=(10, 90, -70), hl_pole=(1, 0.6, 0.4), hips=(8, -70, 60), chest=(-6, 16, 6), neck=(-20, 22, 0), head=(-20, 26, 12), jaw=(58, 0, 0), hr=(-60, 60, -120)),
        2.4: dict(REACH, hl=(30, 96, -84), hl_pole=(1, 0.6, 0.4), hips=(-8, -68, 70), chest=(-14, -16, -6), neck=(-30, -20, 0), head=(-34, -22, -10), jaw=(64, 0, 0), hr=(-50, 24, -110)),
        3.4: dict(REACH, hl=(20, 70, -60), hl_pole=(1, 0.6, 0.4), hips=(0, -76, 100), chest=(2, 0, 0), neck=(-10, 0, 0), head=(-8, 0, 0), jaw=(34, 0, 0), hr=(-50, 24, -60),
                  fl=(44, 6, 170), fr=(-42, 6, 186)),
        6.0: dict(REACH, hl=(24, 60, 40), hl_pole=(1, 0.6, 0.4), hips=(0, -84, 230), chest=(8, 0, 0), neck=(-6, 0, 0), head=(4, 0, 0), jaw=(16, 0, 0), hr=(-48, 24, 60),
                  fl=(44, 6, 300), fr=(-42, 6, 316))}, extra=sever_extra, rate=0.1, events=((0.85, "sever"),))
    return a


def save(assets):
    actor(assets).save(f"{assets}/animations/entity/boss/colossus.animation.json")


if __name__ == "__main__":
    import colossus
    save(colossus.ASSETS)
