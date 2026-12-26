"""Before Checkpoint 07, s 2060 to 2262: dragon's teeth, the column that never got through, a pillbox and a tower with the first searchlight."""
from .base import *


@zone.part(2075, 2262)
def approach(b):
    t = b.track(0)
    for s in range(2140, 2250, 4):                                    # three staggered rows of dragon's teeth on both sides
        if 2185 < s < 2205:
            continue
        for g in (1, -1):
            for k, side in enumerate((10, 14, 18) if g < 0 else (30, 34, 38)):
                e = b.frame(s + 2 * (k % 2), g * side, 0)
                v = e.floor_at(0, 0)
                e.box(-1, 1, -1, 1, v - 2, v + 1, "dirty_concrete")
                e.box(-0.5, 0.5, -0.5, 0.5, v + 1, v + 2, "cracked_concrete")
    for i, s in enumerate((2132, 2152, 2174, 2198, 2222, 2244)):      # the column, left of the line
        e = b.frame(s, 17 + (i % 3) * 2.5, 0)
        e.prop(("wrecked_tank", "wrecked_truck", "wrecked_tank")[i % 3], 0, 0, e.floor_at(0, 0), 90 * (i % 2) * 0.3 + 10, spread=20)
        e.scorch(0, 0, 5)
        if i in (1, 4):
            e.scenery("fire", 0, 0, e.floor_at(0, 0) + 1, radius=1.6, smoke=1)
    for s, g in ((2235, -1), (2170, -1)):
        e = b.frame(s, g * 27, 0, turn="grid")
        e.watchtower(-2, -2, 11, v=e.floor_at(0, 0), look="+w", lit=True)
        e.scenery("searchlight", 0, 0, e.floor_at(0, 0) + 16, look="+w", sweep=80, pitch=16, length=80, angle=6, speed=0.35, color="#cfe0ff")
    for s, words in ((2085, ["MILITARY ZONE", "", "NO ENTRY", ""]), (2205, ["CHECKPOINT", "07", "PREPARE TO STOP", ""])):
        e = b.frame(s, -9.5, 0)
        v = e.floor_at(0, 0)
        for w in (-2, 2):
            e.line((0, w, v - 1), (0, w, v + 4), "i_beam")
        e.box(0, 1, -2.5, 2.5, v + 3, v + 6, "hazard_panel")
        e.sign(-1, 0, v + 4, words, "-u", color="black", glow=True)
        e.lamp(0, 0, v + 6, "warning_beacon_red", "floor")


@zone.part(2115, 2262, order=2)
def outer_gate(b):
    """What fills the empty miles before the fence: a control portal over the line, dead pylons on the skyline, bunkers, lamps that lead towards the yard."""
    t = b.track(0)
    for g in (1, -1):
        t.box(2150, 2152, *sorted((g * 6.6, g * 8.6)), -3, 13, "dark_concrete")
        t.box(2149.6, 2152.4, *sorted((g * 6.2, g * 9.0)), 0, 2, "hazard_panel")
    t.box(2150, 2152, -8.6, 8.6, 11, 13, "hazard_panel")
    t.box(2150, 2152, -8.6, 8.6, 13, 14, "dark_steel")
    for w in (5, -5):
        t.lamp(2151, w, 10, "flood_light", "ceiling", look="-u", mode="on")
        t.lamp(2151, w, 14, "warning_beacon_spin", "floor", mode="on")
    t.sign(2148.6, 0, 11, ["CHECKPOINT 07", "250 M", "ALL TRAINS STOP", ""], "-u", color="black", glow=True)
    last = None
    for i, s in enumerate((2128, 2172, 2216)):                         # power line on the left, one mast broken
        e = b.frame(s, 62, 0)
        v = min(e.floor_at(a, c) for a in (-2, 2) for c in (-2, 2)) - 1
        tops = e.pylon(0, 0, h=30, v=v, broken=i == 1)
        e.lamp(0, 0, v + 30, "warning_beacon_red", "floor", mode="on" if i != 1 else "fault")
        if last is not None and len(last) == len(tops):
            b.cables(last, tops, 4)
        last = tops
    for s, side in ((2182, -26), (2214, 42)):                         # bunkers with a slit towards the line
        e = b.frame(s, side, 0, turn="grid")
        v = e.floor_at(0, 0)
        g = -1 if side > 0 else 1
        e.box(-5, 5, -4, 4, v - 3, v, "dark_concrete")
        e.shell(-5, 5, -4, 4, v, v + 4, WALL, ceil="dark_concrete")
        e.box(-6, 6, -5, 5, v + 4, v + 5, "dark_concrete")
        e.clear(-3, 3, *((3, 4) if g > 0 else (-4, -3)), v + 2, v + 3)
        e.clear(-1, 1, *((-4, -3) if g > 0 else (3, 4)), v, v + 3)
        e.lamp(0, 0, v + 2, "emergency_lamp_red", "ceiling", mode="on")
        e.lamp(4, 0, v + 5, "warning_beacon_red", "floor")
        e.scenery("searchlight", 0, 0, v + 6, look="+w" if g > 0 else "-w", sweep=60, pitch=12, length=70, angle=6, speed=0.4, color="#cfe0ff")
    for i, s in enumerate(range(2124, 2260, 22)):                     # lamps beside the line, brighter towards the yard
        if s != 2146:
            e = b.frame(s, 10, 0)
            e.streetlight(0, 0, e.floor_at(0, 0), 9, "-w", lit=i % 3 != 1)
    for s in range(2156, 2248, 2):                                    # wire behind the dragon's teeth
        e = b.frame(s, -22, 0)
        if abs(s - 2182) > 8 and (s // 2) % 7:
            e.prop("razor_wire", 0, 0, e.floor_at(0, 0), "+w")
