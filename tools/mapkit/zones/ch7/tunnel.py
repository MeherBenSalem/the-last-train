"""s 5846 to 6282: the escape tunnel with its portals, the ribs that fall behind the train, and the chamber of the blast door at s 6120."""
import numpy as np

from mapkit import B, mix
from . import zone
from .kit import CONCRETE as CON, noise3

CONCRETE = mix(CON, scale=6, grain=0.4)
LINING = mix("dark_concrete 6, dirty_concrete 2, cracked_concrete", scale=5, grain=0.3)
RIB = mix("dirty_concrete 4, cracked_concrete 3, broken_concrete", scale=3, grain=0.4)
STONE = mix("stone_bricks 6, cracked_stone_bricks 2, mossy_stone_bricks 2, andesite", scale=5, grain=0.5)
MOUTH, DOOR, EXIT = 5850, 6120, 6280


def mouth(w, v):
    """The opening of a portal."""
    return (v < 8) & (np.abs(w) < 7) | (v >= 8) & (np.hypot(w, (v - 8) * 1.9) < 7)


@zone.part(5840, 6290)
def tube(b):
    b.tunnel(MOUTH, EXIT, width=7, height=11, lining=LINING, ribs=RIB, rib_every=8, floor="dirty_concrete", lamps=16, portals=(False, False))
    t = b.track(0)
    for s0, s1, mat in ((MOUTH, 5890, LINING), (6216, EXIT, STONE)):          # closed all round where the mountain is thin
        f = b.frame(s0, 0, 0)
        f.fill(0, s1 - s0, -9.4, 9.4, -2, 14, mat, lambda u, w, v: ~mouth(w, v) & (v < 13.5 - 0.02 * w * w) & ((np.abs(w) > 7) | (v > 8)), only="air")
    # heavy double ribs that carry the roof: they are what comes down
    for s in np.arange(MOUTH + 14, EXIT - 14, 24):
        if abs(s - DOOR) < 14:
            continue
        f = b.frame(s, 0, 0)
        f.fill(-1.4, 1.4, -7, 7, 0, 11, RIB, lambda u, w, v: (np.abs(w) > 6.1) & (v < 8.6) | (v > 8.7) & (np.hypot(w, (v - 8) * 1.7) > 5.6), only="air|concrete|cable")
        f.lamp(-1.8, 0, 9, "emergency_lamp_red", "ceiling")
    for g in (-1, 1):                                                          # pipes along the shoulders
        t.line((MOUTH + 3, g * 6.4, 7), (DOOR - 8, g * 6.4, 7), "pipe_rusted", joined=True, only="air")
        t.line((DOOR + 8, g * 6.4, 7), (EXIT - 3, g * 6.4, 7), "pipe_steel", joined=True, only="air")


@zone.part(5870, 6270)
def niches(b):
    """Side niches: refuges, stores and a pump room, alternating left and right."""
    for i, s in enumerate((5884, 5918, 5956, 5990, 6028, 6066, 6098, 6170, 6206, 6244)):
        g = 1 if i % 2 else -1
        f = b.frame(s, 0, 0)
        a, c = (7, 12) if g > 0 else (-12, -7)
        f.fill(-4, 4, min(a, c) - (g < 0) * 1.5 - 0, max(a, c) + (g > 0) * 1.5, -1, 6, LINING, only="solid")
        f.clear(-3, 3, *((6.0, 12) if g > 0 else (-12, -6.0)), 0, 4)
        f.fill(-3, 3, min(a, c), max(a, c), -1, 0, "dirty_concrete")
        f.lamp(0, g * 9, 3, "emergency_lamp_flicker" if i % 3 else "emergency_lamp_red", "ceiling", mode="on")
        k = i % 4
        if k == 0:
            f.prop("steel_drum", -2, g * 11, 0); f.prop("steel_drum", -1, g * 11, 0); f.prop("supply_crate", 1, g * 10, 0, 20)
        elif k == 1:
            f.prop("supply_crate", -2, g * 10, 0, 90); f.prop("supply_crate", 1, g * 10, 0, 0)
        elif k == 2:
            for w in (9, 11):
                f.line((-2, g * w, 0), (-2, g * w, 4), "pipe_rusted")
            f.prop("steel_drum", 2, g * 11, 0)
            f.scenery("steam", 0, g * 10, 1, chance=0.4)
        else:
            f.fill(-3, 3, g * 11 - 0.5, g * 11 + 0.5, 0, 1, "dirty_concrete")
            f.prop("vehicle_debris", 1, g * 9, 0)


@zone.part(6104, 6146)
def door_chamber(b):
    f = b.frame(DOOR, 0, 0)
    # frame and solid roof around the opening, 5 to each side and 8 high
    f.fill(-1.5, 1.5, -9, 9, -1, 17, "dark_steel 4, steel_panel 2, rusted_panel", lambda u, w, v: (np.abs(w) > 5.05) & (v < 8.6) | (v > 8.55))
    f.fill(-2.5, 2.5, -7, 7, 9, 10, "hazard_panel", lambda u, w, v: (np.abs(u) > 1.5) & (np.abs(w) < 7))
    for u in (-2.5, 2.5):
        f.fill(u - .5, u + .5, -7, 7, 0, 9, "hazard_panel", lambda a, w, v: (np.abs(w) > 5.6) & (np.abs(w) < 6.6))
    for u, look in ((-3.2, "-u"), (3.2, "+u")):
        for w in (-4, 4):
            f.lamp(u, w, 9, "warning_beacon_spin", "wall", look)
        f.lamp(u, 6, 5, "emergency_lamp_red", "wall", look)
        f.lamp(u, -6, 5, "emergency_lamp_red", "wall", look)
    # the control niche behind the door, with the camera
    g = b.frame(6136, 0, 0)
    g.fill(-4, 4, 6, 12.5, -1, 8, LINING, only="solid")
    g.clear(-3, 3, 5.6, 11.5, 0, 7)
    g.fill(-3, 3, 5.6, 11.5, 0, 2, "dirty_concrete")
    g.lamp(2, 11, 5, "emergency_lamp_red", "wall", "-w")
    g.anchor("tunnel.cam_blast_door", -1, 6.4, 3, look=160)


@zone.part(5838, 5862)
def west_portal(b):
    f = b.frame(MOUTH, 0, 0)

    def face(u, w, v):
        a = np.abs(w)
        top = np.where(a < 14, 33, np.where(a < 24, 26, 20))
        return ~mouth(w, v) & (v < top) & (np.abs(u - 1) < 3.2)
    f.fill(-2.5, 4.5, -34, 34, -6, 34, CONCRETE, face)
    f.fill(-3.5, -2.5, -10.5, 10.5, -1, 15, "dark_concrete", lambda u, w, v: ~mouth(w, v) & (np.where(v < 8, np.abs(w), np.hypot(w, (v - 8) * 1.5)) < 9.6))
    for w in (-30, -19, 19, 30):                                               # buttresses
        f.fill(-6, -2, w - 1.4, w + 1.4, -6, 19, CONCRETE, lambda u, w_, v: u > -6 + 0.18 * np.maximum(v, 0))
    f.fill(-3.4, -2.4, -14, 14, 20, 21, "hazard_panel")
    f.fill(-4, 5, -14.5, 14.5, 32, 34, "dark_concrete")
    f.fill(-4, 5, -34.5, 34.5, 19, 20, "dark_concrete", lambda u, w, v: np.abs(w) > 23)
    f.fill(-3.4, -2.4, -9, 9, 23, 29, "dark_steel")
    f.sign(-4, 2, 25, ["SUMMIT", "TUNNEL", "430 M"], "-u")
    for w in (-12, 12):
        f.lamp(-3, w, 17, "warning_beacon_spin", "wall", "-u")
        f.lamp(-3, w, 9, "flood_light", "wall", "-u")
        f.lamp(0, w, 34, "warning_beacon_red", "floor")
    f.wear(-3, 5, -34, 34, 0, 34, 0.25)


@zone.part(6272, 6290)
def east_portal(b):
    """Old masonry on the sunny side, with moss."""
    f = b.frame(EXIT, 0, 0)
    f.fill(-6, 2, -14, 14, -4, 19, STONE, lambda u, w, v: ~mouth(w, v) & (v < 19 - 0.02 * w * w))
    f.fill(1.5, 3, -9.6, 9.6, 0, 15, "polished_andesite", lambda u, w, v: ~mouth(w, v) & (np.where(v < 8, np.abs(w), np.hypot(w, (v - 8) * 1.6)) < 8.4))
    for g in (-1, 1):
        f.fill(1, 15, g * 13 - 4, g * 13 + 4, -4, 12, STONE, lambda u, w, v, g=g: (np.abs(np.abs(w) - 9.5 - u * 0.28) < 1.1) & (v < 11 - u * 0.7))
