"""Military Checkpoint 07 above ground, s 2262 to 2430. Straight, cold, lit from masts.

Local frame plan.YARD: (0, 0) on the line at s 2390, +u east, +w north. Things that belong to the train (gantry, gatehouse) follow the track instead.
"""
from .base import *
from . import plan

Y = plan.YARD
CLAD = mix("steel_panel 5, dirty_concrete 2, rusted_panel", scale=5)


@zone.part(2325, 2412)
def gantry(b):
    """The upgrade gantry: seven yellow portals over the whole train, working platforms at roof height on both sides, stairs at the ends."""
    t = b.track(0)
    for s in range(2333, 2406, 12):
        for g in (1, -1):
            for v in range(0, 11):
                t.box(s - 0.7, s + 0.7, *sorted((g * 9.0, g * 10.4)), v, v + 1, "i_beam_yellow")
            t.box(s - 1.6, s + 1.6, *sorted((g * 8.6, g * 11)), 0, 1, "hazard_panel")
        t.box(s - 0.7, s + 0.7, -10.4, 10.4, 11, 12, B("i_beam_yellow", axis="z"))
        t.box(s - 0.6, s + 0.6, -9, 9, 12, 13, "truss")
        t.box(s - 0.7, s + 0.7, -9, 9, 13, 14, B("i_beam_yellow", axis="z"))
        for g in (1, -1):                                             # braces
            t.line((s, g * 9, 9), (s, g * 7, 10), "i_beam_yellow")
            t.lamp(s, g * 4, 10, "flood_light", look="-w" if g > 0 else "+w")
    for g in (1, -1):
        t.box(2333, 2406, *sorted((g * 9.0, g * 10.2)), 10, 11, B("i_beam_yellow", axis="x"), only="air")
        t.box(2333, 2406, *sorted((g * 2.6, g * 3.7)), 14, 15, B("i_beam_rusted", axis="x"))      # crane rails
        a, c = sorted((g * 5.7, g * 8.4))
        t.catwalk(2333, 2406, a, c, 5, rail="+w-w-u+u", gaps=[(2331, 2335, a, c)] if g > 0 else [(2404, 2408, a, c)])
        for s in range(2339, 2404, 12):
            t.post(s, g * 7.9, 4, 0, "i_beam_yellow")
            t.lamp(s, g * 7.6, 3, "tube_light", "ceiling", mode="on" if s % 24 == 3 else "fault")
        t.path([(2334, g * 8.8, 9), (2405, g * 8.8, 9)], "cable_bundle", only="air")
    t.stairs(2323, 6.1, 0, 5, 2, "+u", "steel_panel")
    t.stairs(2416, -6.1, 0, 5, 2, "-u", "steel_panel")
    # the trolley with its hook, parked over the engineering car
    t.box(2370, 2375, -3.6, 3.6, 15, 16, "steel_panel")
    t.box(2371, 2374, -1.5, 1.5, 16, 18, "rusted_panel")
    t.line((2372, 0, 10), (2372, 0, 14), "chain")
    t.set(2372, 0, 9, "i_beam_yellow")
    for s in (2333, 2405):
        t.lamp(s, 8, 14, "warning_beacon_spin", "floor")
        t.lamp(s, -8, 14, "warning_beacon_spin", "floor")
    for s, g in ((2346, 1), (2370, -1), (2394, 1), (2352, -1)):       # tools and gas at the foot of the portals
        e = t.sub(s, g * 12.2, 0)
        e.prop("workbench" if s % 4 == 2 else "metal_shelf", 0, 0, 0, "-w" if g > 0 else "+w")
        e.prop("steel_drum", 3, 0, 0, variant=1)
        e.prop("work_light", -3, 0, 0, "-w" if g > 0 else "+w", mode="on")
    t.sub(2358, 12, 0).prop("diesel_generator", 0, 0, 0, "-w", mode="fault")
    e = t.sub(2372, 10.2, 0)                                          # control post of the hoist, left leg
    e.prop("control_console", 0, 0, 0, "-w", mode="off")
    e.lamp(2, -1, 0, "work_light", look="-w", mode="off")
    e.lamp(-2, 0, 0, "warning_beacon_spin", "floor", mode="on")
    e.anchor("military.gantry_hoist", 0, -2, 0, look="+w")
    e = t.sub(2361, -10.2, 0)                                         # loading place on the right, hook chains above
    e.box(-2, 3, -2, 1, -1, 0, "hazard_panel")
    e.prop("supply_crate", 0, 0, 0, "+w", mode="off")
    e.prop("supply_crate", 1, 0, 0, "+w", mode="off")
    e.prop("pallet", -2, 0, 0, variant=0)
    e.lamp(-1, 1, 0, "work_light", look="+w", mode="on")
    t.line((2361, -9.6, 3), (2361, -9.6, 9), "chain")
    t.line((2362, -9.6, 4), (2362, -9.6, 9), "chain")
    e.anchor("military.gantry_crate", 0, 2, 0, look="-w")
    b.set_anchor("military.cam_upgrade_montage", track.point_at(2343, 17.5, 7.5), None)


@zone.part(2404, 2436)
def gatehouse(b):
    """Two towers and a bridge over the line. The game draws the gate itself into the pockets between them."""
    t = b.track(0)
    for g in (1, -1):
        a, c = sorted((g * 11.4, g * 19))
        t.box(2415, 2426, a, c, -2, 16, WALL)
        t.clear(2417, 2424, *sorted((g * 12.8, g * 17.6)), 0, 4)
        t.clear(2417, 2424, *sorted((g * 12.8, g * 17.6)), 11, 15)
        t.box(2414, 2427, *sorted((g * 10.8, g * 19.6)), 15, 16, "dark_concrete")
        t.box(2414.4, 2426.6, *sorted((g * 11.0, g * 19.4)), 10, 11, "hazard_panel", only="air")
        # door on the yard side, windows of the guard room above, a ladder shaft
        t.clear(2413.5, 2418, *sorted((g * 14.2, g * 16)), 0, 3)
        t.window(2414, 2416.4, *sorted((g * 12.6, g * 17.6)), 12, 14, "industrial_window")
        t.window(2425, 2427, *sorted((g * 12.6, g * 17.6)), 12, 14, "broken_glass")
        e = t.sub(2421, g * 13.6, 0)
        e.clear(-0.5, 0.6, -0.6, 0.6, 0, 11)
        e.ladder(0, 0, 0, 12, "-u", mat="steel_ladder")
        t.lamp(2420, g * 16.5, 3, "emergency_lamp_red", "ceiling")
        t.lamp(2420, g * 15.5, 14, "tube_light", "ceiling", mode="fault")
        t.lamp(2416, g * 11.2, 16, "warning_beacon_red", "floor")
        t.lamp(2414, g * 15, 9, "flood_light", look="-u")
        e = t.sub(2422, g * 16, 11)
        e.prop("radio_desk", 0, 0, 0, "-u", mode="fault", only_free=True)
        e.prop("supply_locker_world", -3, 0, 0, "-w" if g > 0 else "+w", mode="on", only_free=True)
        t.scenery("searchlight", 2416, g * 17, 17, look="-u", sweep=70, pitch=14, length=70, angle=7, speed=0.35, color="#cfe0ff")
    # the bridge between the towers, above the gate frame
    t.box(2417, 2424, -11.6, 11.6, 11, 12, "dark_concrete")
    t.box(2417, 2424, -11.6, 11.6, 12, 15, WALL)
    t.clear(2418.2, 2422.8, -13, 13, 12, 15)
    t.floor(2417, 2424, -12, 12, 12, "tread_plate")
    t.box(2416, 2425, -11.6, 11.6, 15, 16, "dark_concrete")
    t.window(2416, 2418.2, -9, 9, 13, 14, "industrial_window")
    t.window(2422.8, 2425, -9, 9, 13, 14, "broken_glass")
    t.box(2416.6, 2417.4, -10, 10, 11, 12, "hazard_panel")
    for w in (-6, 0, 6):
        t.lamp(2420, w, 14, "tube_light", "ceiling", mode="fault")
    t.sub(2420, 0, 16).line((0, 0, 0), (0, 0, 7), "pipe_thin")
    t.lamp(2420, 0, 24, "warning_beacon_red", "floor")
    # hand pump of the gate hydraulics at the foot of the right tower
    e = t.sub(2412, -12.8, 0)
    e.prop("diesel_generator", 0, 0, 0, "-u", mode="off")
    e.lamp(-1, 2, 0, "work_light", look="-u", mode="off")
    t.line((2413.4, -12.2, 0), (2413.4, -12.2, 9), "pipe_yellow")
    t.lamp(2413, -13.6, 5, "warning_beacon_red", "wall", "-u")
    e.barricade((-3, -3), (1, -3), "sandbags_barricade", rows=2, gap=0)
    e.sign(1, 2, 2, ["GATE", "HYDRAULICS", "", ""], "-u", color="white", glow=True)
    e.anchor("military.gate_hydraulics", -2, 1, 0, look="+u")
    # the board over the gate: a lit 07 that can be read from the train from far away
    glyphs = {0: ("111", "101", "101", "101", "111"), 1: ("111", "001", "001", "010", "010")}

    def lit(s, w, v):
        q, r = np.floor((7.7 - w) / 2.2).astype(int), np.floor((25.5 - v) / 1.6).astype(int)
        m = np.zeros(np.broadcast_shapes(np.shape(q), np.shape(r)), bool)
        for g, rows in glyphs.items():
            for j, row in enumerate(rows):
                for i, c in enumerate(row):
                    m = m | (c == "1") & (q == g * 4 + i) & (r == j)
        return m
    t.box(2417, 2419, -10, 10, 16, 27, "dark_steel")
    t.fill(2417, 2419, -10, 10, 16, 27, "sea_lantern", lit)
    t.box(2417, 2419, -10, 10, 27, 28, "hazard_panel")
    for w in (6, 0, -6):
        t.sign(2415.6, w, 11, ["", "CHECKPOINT 07", "", ""], "-u", color="white", glow=True)
    # the wall beside the gatehouse: straight along the compass, two men high walkway behind the parapet
    f = Y.frame(b)
    for w0, w1 in ((7, 66), (-108, -31)):
        f.box(29, 32, w0, w1, -2, 9, WALL, only="air")
        f.box(28, 33, w0, w1, 8, 9, "dark_concrete", only="air")
        f.box(32, 33, w0, w1, 9, 10, WALL, only="air")
        for w in range(w0 + 5, w1, 12):
            f.box(28, 34, w, w + 2, -2, 8, "dark_concrete", only="air")
            f.lamp(27, w, 7, "flood_light", look="-u", mode="on" if (w // 12) % 2 else "off")
    f.barricade((32, 10), (32, 64), "razor_wire", v=10, gap=0.2)
    f.barricade((32, -106), (32, -33), "razor_wire", v=10, gap=0.2)
    # CHECKPOINT 07 in letters of light on the wall right of the gate, seven high: readable from the train and from the whole yard
    font = {"C": "111 100 100 100 111", "H": "101 101 111 101 101", "E": "111 100 110 100 111", "K": "101 101 110 101 101", "P": "111 101 111 100 100",
            "O": "111 101 101 101 111", "I": "1 1 1 1 1", "N": "1001 1101 1011 1001 1001", "T": "111 010 010 010 010", "0": "111 101 101 101 111", "7": "111 001 001 010 010",
            " ": "0 0 0 0 0"}
    x, dots = -35, []
    for c in "CHECKPOINT 07":
        rows = font[c].split()
        dots += [(x - i, 7 - j) for j, row in enumerate(rows) for i, k in enumerate(row) if k == "1"]
        x -= len(rows[0]) + 1
    f.box(27, 28, x, -33, 1, 9, "dark_steel")
    f.box(27, 28, x, -33, 0, 1, "hazard_panel")
    f.set([27] * len(dots), [w for w, _ in dots], [v for _, v in dots], "sea_lantern")


@zone.part(2395, 2418)
def booth(b):
    """The guard booth with the gate override: two above the yard, windows towards the train, a stair at each end."""
    f = Y.frame(b)
    u0, u1, w0, w1, v = 18, 26, 2, 8, 2
    f.box(u0 - 1, u1 + 1, w0 - 1, w1 + 1, 0, v, "dark_concrete")
    f.shell(u0, u1, w0, w1, v, v + 4, CLAD, ceil="dark_steel")
    f.floor(u0, u1, w0, w1, v, "tread_plate")
    f.window(u0 + 1, u1 - 1, w0, w0 + 1, v + 1, v + 3, "industrial_window")
    f.window(u0, u0 + 1, w0 + 1, w0 + 3, v + 1, v + 3, "industrial_window")
    f.clear(u0, u0 + 1, w1 - 3, w1 - 1, v, v + 3)
    f.clear(u1 - 1, u1, w1 - 3, w1 - 1, v, v + 3)
    f.box(u0 - 3, u0 - 1, w1 - 3, w1 - 1, 0, v, 0)
    f.stairs(u0 - 3, w1 - 3, 0, 2, 2, "+u", "dirty_concrete")
    f.stairs(u1 + 2, w1 - 2, 0, 2, 2, "-u", "dirty_concrete")
    f.prop("control_console", 23, w0 + 1, v, "+w", mode="off")
    f.prop("gate_lever", 21, w0 + 1, v, "+w", mode="off")
    f.anchor("military.gate_override", 22, w0 + 2, v, look="-w")
    f.prop("supply_locker_world", 20, w1 - 2, v, "-w", mode="off")
    f.lamp(22, 5, v + 3, "tube_light", "ceiling", mode="on")
    f.lamp(u0 - 1, w0, v + 3, "warning_beacon_spin", "wall", "-u")
    f.box(u0 - 1, u1 + 1, w0 - 1, w1 + 1, v + 4, v + 5, B("dark_steel_slab", type="bottom"))
    f.decal(u0 - 1, w0 + 4, v + 2, "metal_sign", "+u", variant=5)
    f.barricade((14, 1), (14, 6), "sandbags_barricade", rows=2)
    f.stain(u0, u1, w0, w1, v, v + 1, "grime_stain", 0.25, "floor")


@zone.part(2380, 2420)
def siren_house(b):
    """Guard house on the left with the siren: closed ground floor, stairs outside, a room six above the yard that looks over the train."""
    f = Y.frame(b)
    u0, u1, w0, w1 = 17, 25, 20, 29
    f.floor(14, 27, 18, 30, 0, "cracked_concrete")
    f.shell(u0, u1, w0, w1, 0, 6, WALL)
    f.box(u0, u1, w0, w1, 5, 6, "dark_concrete")
    f.clear(u1 - 1, u1, 23, 25, 0, 3)
    f.clear(20, 22, w0, w0 + 1, 0, 3)
    f.prop("metal_shelf", 18, 27, 0, "-w", only_free=True)
    f.prop("field_cot", 21, 27, 0, "+u", only_free=True)
    f.prop("supply_crate", 18, 22, 0, "+u", mode="on")
    f.lamp(21, 24, 4, "tube_light", "ceiling", mode="fault")
    f.box(15, 17, 26, 29, 0, 6, WALL)                                 # landing
    f.stairs(16, 20, 0, 6, 2, "+w", "dirty_concrete")
    f.railing(15, 17, 26, 29, 6, "-u+w")
    f.shell(u0, u1, w0, w1, 6, 10, CLAD, ceil="dark_steel")
    f.clear(u0, u0 + 1, 26, 28, 6, 9)
    f.window(18, 24, w0, w0 + 1, 7, 9, "industrial_window")
    f.window(u0, u0 + 1, 21, 25, 7, 9, "industrial_window")
    f.window(u1 - 1, u1, 22, 27, 7, 9, "broken_glass")
    f.prop("switch_console", 20, 21, 6, "+w", mode="fault")
    f.prop("control_console", 22, 21, 6, "+w", mode="off")
    f.prop("waiting_bench", 22, 27, 6, "-w", only_free=True)
    f.lamp(21, 23, 8, "warning_beacon_spin", "ceiling", mode="off")
    f.lamp(20, 26, 8, "tube_light", "ceiling", mode="on")
    f.anchor("military.siren_box", 20, 23, 6, look="-w")
    f.line((21, 24, 10), (21, 24, 15), "i_beam")                      # the horns
    for d in (-1, 1):
        f.set([21 + d, 21], [24, 24 + d], [14, 13], "container_red")
        f.set([21 + 2 * d, 21], [24, 24 + 2 * d], [14, 13], "duct")
    f.lamp(21, 24, 16, "warning_beacon_red", "floor")
    f.sign(21, 19, 4, ["", "SIREN", "", ""], "-w", color="red", glow=True)
    f.lamp(16, 19, 0, "work_light", look="+w", mode="on")
    f.wear(u0, u1, w0, w1, 0, 10, 0.18)


@zone.part(2315, 2355)
def signals_truck(b):
    """The radio truck behind the last carriage: rear open, antenna up, a red light on it."""
    f = Y.frame(b)
    f.shell(-50, -42, 33, 38, 0, 4, "container_green")
    f.floor(-50, -42, 33, 38, 0, "tread_plate")
    f.clear(-50, -49, 34, 37, 0, 3)
    f.box(-42, -39, 33.5, 37.5, 0, 3, "container_green")
    f.window(-40, -39, 34, 37, 1, 3, "broken_glass")
    for u in (-49, -46, -42):
        for w in (32, 38):
            f.box(u, u + 2, w, w + 1, 0, 1, "black_concrete")
    f.prop("radio_desk", -43, 35, 0, "-u", mode="fault", only_free=True)
    f.prop("supply_crate", -45, 34, 0, "+w", mode="on")
    f.lamp(-46, 35, 2, "tube_light", "ceiling", mode="on")
    f.lamp(-51, 33, 0, "work_light", look="-u", mode="on")
    f.line((-44, 35, 4), (-44, 35, 13), "pipe_steel")
    for v in (8, 10, 12):
        f.set([-45, -43], [35, 35], [v, v], "pipe_thin")
    f.lamp(-44, 35, 14, "warning_beacon_red", "floor")
    f.head(-47, 34, 0, look="+w")
    f.anchor("military.signals_truck", -46, 35, 0, look="+u")


@zone.part(2355, 2410)
def armoury(b):
    """North of the train. Issue counter in front, the rack room behind it, a back door to the vehicle yard, the roof can be reached."""
    f = Y.frame(b)
    u0, u1, w0, w1, h = -15, 7, 25, 41, 5
    f.floor(u0 - 2, u1 + 2, w0 - 4, w1 + 2, 0, "cracked_concrete")
    f.shell(u0, u1, w0, w1, 0, h, WALL)
    f.floor(u0 + 1, u1 - 1, w0 + 1, w1 - 1, 0, "dirty_concrete")
    f.box(u0 - 1, u1 + 1, w0 - 1, w1 + 1, h, h + 1, "dark_concrete")
    f.fill(u0, u1, w0, w1, h + 1, h + 2, WALL, lambda u, w, v: (u - u0 < 1) | (u1 - u <= 1) | (w - w0 < 1) | (w1 - w <= 1))
    f.box(u0, u1, w0, w0 + 1, h - 1, h, "container_green")
    f.clear(-6, -3, w0, w0 + 1, 0, 3)
    f.box(-7, -2, w0 - 2, w0, 4, 5, "dark_steel")
    f.sign(-5, w0 - 1, 3, ["", "ARMOURY", "", ""], "-w", color="white", glow=True)
    f.window(-13, -9, w0, w0 + 1, 2, 3, "iron_bars")
    f.window(0, 4, w0, w0 + 1, 2, 3, "iron_bars")
    # partition with the issue hatch, its steel door forced
    f.wall((u0 + 1, 32), (u1 - 2, 32), 0, h, "steel_panel", holes=[(3, 6, 1, 3), (13, 15, 0, 3)])
    f.box(u0 + 3, u0 + 7, 31, 32, 0, 1, "dark_steel")
    f.prop("waiting_bench", 3, 27, 0, "+w", only_free=True)
    f.prop("desk_wreck", -12, 28, 0, "+u", only_free=True)
    f.prop("supply_crate", 4, 30, 0, "-u", mode="on")
    # rack room
    f.prop("supply_locker_world", -8, 39, 0, "-w", mode="off")
    for u in (-12, -4, -1):
        f.prop("metal_shelf", u, 39, 0, "-w", only_free=True)
    for u in (-9, -7, -6):
        f.prop("supply_locker_world", u, 39, 0, "-w", mode="on", only_free=True)
    f.prop("supply_crate", -9, 36, 0, "-w", mode="on")
    f.prop("supply_crate", -6, 36, 0, "-w", mode="off")
    f.anchor("military.armory_rack", -8, 37, 0, look="+w")
    f.prop("workbench", 3, 34, 0, "-u", only_free=True)
    f.clear(u1 - 1, u1, 36, 38, 0, 3)                                 # back door
    f.door(u1 - 1, 36, 0, "+u", open=True)
    f.hole(u0 + 0.5, 28, 1.5, 1.8)                                    # and a breach in the west wall
    f.ladder(u1, 40, 0, h + 2, "+u")
    f.clear(u1 - 1, u1, 40, 41, h + 1, h + 2)
    f.barricade((-12, 26), (-6, 26), "sandbags_barricade", v=h + 1)
    f.prop("supply_crate", 2, 30, h + 1, "-w", mode="on")
    f.roof_clutter(u0 + 2, u1 - 2, 32, w1 - 2, h + 1)
    f.lamp(-5, 28, h - 1, "tube_light", "ceiling", mode="fault")
    f.lamp(-7, 35, h - 1, "tube_light", "ceiling", mode="on")
    f.lamp(2, 36, h - 1, "tube_light", "ceiling", mode="fault")
    f.lamp(-8, w0 - 1, 3, "emergency_lamp_red", "wall", "-w")
    f.lamp(u1, 35, 4, "flood_light", look="+u")
    f.stain(u0, u1, w0, w1, 0, 1, "grime_stain", 0.16, "floor")
    f.litter(u0 + 1, u1 - 1, w0 + 1, w1 - 1, density=0.04, items=("paper_litter", "glass_shards", "rubble_chunks"), up=2)
    f.wear(u0, u1, w0, w1, 0, h + 2, 0.2)


@zone.part(2325, 2390)
def supply_bunker(b):
    """South of the train: earth-covered store with an armoured door. Its crates open when the generator runs."""
    f = Y.frame(b)
    u0, u1, w0, w1, h = -47, -29, -27, -13, 5
    f.floor(u0 - 1, u1 + 1, w1, w1 + 5, 0, "cracked_concrete")
    f.box(u0, u1, w0, w1, 0, h + 1, "dark_concrete")
    f.clear(u0 + 2, u1 - 2, w0 + 2, w1 - 1, 0, h - 1)
    f.floor(u0 + 2, u1 - 2, w0 + 2, w1 - 1, 0, "tread_plate")
    # buttresses and an armoured porch
    for u in (u0, -41, -34, u1 - 1):
        f.box(u, u + 1, w1, w1 + 2, 0, h, "dirty_concrete")
    f.box(-41, -33, w1, w1 + 2, h - 1, h + 1, "hazard_panel")
    f.clear(-39, -35, w1 - 1, w1, 0, 4)
    face = f.face("+w")
    for k in range(4):                                                # the leaf of the door, slid aside
        f.set(-41 - k % 2, w1, k // 2, B("blast_gate_heavy", facing=face, variant=k))
        f.set(-43 - k % 2, w1, k // 2, B("blast_gate_heavy", facing=face, variant=k))
    f.clear(u1 - 2, u1, -22, -20, 0, 3)                              # emergency exit to the stairwell
    f.door(u1 - 1, -22, 0, "+u", open=True)
    f.fill(u0 - 3, u1 + 3, w0 - 4, w1 - 1, h + 1, h + 3, mix("dead_soil 3, coarse_dirt 2, grass_block"), lambda u, w, v: v < h + 2.6 - np.abs(u + 38) * 0.12 - np.abs(w + 21) * 0.1)
    # the five kits in the middle, lit
    for i, u in enumerate((-40, -39, -38, -37, -36)):
        f.prop("supply_crate", u, -22, 0, "+w", mode="off")
    f.set([-40, -38, -36], [-23, -23, -23], [0, 0, 0], B("supply_crate", facing=face))
    f.prop("supply_locker_world", -40, -23, 1, "+w", mode="off", only_free=True)
    f.anchor("military.supply_bunker", -38, -20, 0, look="-w")
    for u in (-44, -41, -35, -32):
        f.prop("metal_shelf", u, w0 + 2, 0, "+w", only_free=True)
    f.prop("engine_block", -33, -20, 0, 30)
    f.prop("pallet", -33, -17, 0, variant=0)
    f.prop("steel_drum", -32, -23, 0, variant=1)
    f.prop("jerrycans", -32, -24, 0, "-u", variant=0)
    f.lamp(-38, -18, h - 2, "tube_light", "ceiling", mode="on")
    f.lamp(-42, -22, h - 2, "tube_light", "ceiling", mode="fault")
    f.lamp(-33, -22, h - 2, "tube_light", "ceiling", mode="fault")
    f.lamp(-42, w1 + 2, h - 1, "flood_light", look="+w")
    f.lamp(-32, w1 + 2, h - 1, "flood_light", look="+w", mode="off")
    f.lamp(-37, w1 + 1, h + 1, "warning_beacon_spin", "floor")
    f.sign(-37, w1 + 2, h - 1, ["", "SUPPLY 07", "RESTRICTED", ""], "+w", color="black")
    f.barricade((-47, -6), (-42, -7), "sandbags_barricade", rows=2)
    f.barricade((-32, -8), (-28, -9), "jersey_barrier")
    f.wear(u0, u1, w0, w1 + 2, 0, h + 1, 0.2)


@zone.part(2290, 2375)
def barracks(b):
    """A long sleeping hut north-west of the train with two doors, washroom and dayroom."""
    f = Y.frame(b)
    u0, u1, w0, w1, h = -58, -26, 42, 54, 4
    f.floor(u0 - 2, u1 + 2, w0 - 3, w1 + 1, 0, "cracked_concrete")
    f.shell(u0, u1, w0, w1, 0, h, mix("container_green 5, rusted_panel", scale=4))
    f.floor(u0 + 1, u1 - 1, w0 + 1, w1 - 1, 0, "old_planks")
    f.roof(u0, u1, w0, w1, h, 3, "corrugated_steel", ridge="u", overhang=1, gable="container_green")
    f.box(u0 + 1, u1 - 1, w0 + 1, w1 - 1, h, h + 1, "old_planks", only="air")
    f.windows((u0, w0), (u1 - 1, w0), 1, 3, 2, 3, "industrial_window", 3, 0.4)
    f.windows((u0, w1 - 1), (u1 - 1, w1 - 1), 1, 3, 2, 3, "industrial_window", 3, 0.4)
    f.clear(-34, -32, w0, w0 + 1, 0, 3)
    f.clear(u0, u0 + 1, 47, 49, 0, 3)
    f.clear(-46, -45, w1 - 1, w1, 0, 2)
    f.wall((-37, w0 + 1), (-37, w1 - 2), 0, h, "peeling_plaster", holes=[(4, 6, 0, 3)])
    f.wall((-50, w0 + 1), (-50, w1 - 2), 0, h, "peeling_plaster", holes=[(4, 6, 0, 3)])
    for u in range(-49, -38, 3):                                      # bunks in two rows
        for w, look in ((w0 + 2, "+w"), (w1 - 3, "-w")):
            f.prop("field_cot", u, w, 0, look, only_free=True)
            f.prop("supply_locker_world", u + 1, w0 + 1 if look == "+w" else w1 - 2, 0, look, mode="on" if (u + w) % 2 else "off", only_free=True)
    f.prop("desk_wreck", -28, 51, 0, "-u", only_free=True)            # the duty officer's room
    f.lamp(-28, 49, 0, "work_light", look="-u", mode="on")
    f.sign(-33, 41, 3, ["", "DUTY OFFICER", "", ""], "-w", color="white", glow=True)
    f.lamp(-29, 52, h - 1, "tube_light", "ceiling", mode="on")
    f.anchor("military.barracks_desk", -30, 51, 0, look="+u")
    f.anchor("military.spawn_motor_pool", -35, 59, 0, look="-u")
    f.prop("waiting_bench", -35, 51, 0, "+u", only_free=True)
    f.prop("radio_desk", -28, 46, 0, "-u", mode="fault", only_free=True)
    f.prop("workbench", -28, 44, 0, "-u", only_free=True)
    f.box(-58 + 1, -51, w1 - 2, w1 - 1, 0, 1, "lab_tile")             # washroom
    f.floor(-57, -50, w0 + 1, w1 - 1, 0, "lab_tile_broken")
    f.pipe([(-56, w1 - 2, 1), (-52, w1 - 2, 1)], "pipe_thin")
    f.lamp(-32, 47, h - 1, "tube_light", "ceiling", mode="fault")
    f.lamp(-43, 48, h - 1, "tube_light", "ceiling", mode="fault")
    f.lamp(-54, 47, h - 1, "tube_light", "ceiling", mode="on")
    f.lamp(-33, w0 - 1, 3, "emergency_lamp_flicker", "wall", "-w")
    f.hole(-48, w0 + 0.5, 1.6, 1.8)
    f.stain(u0, u1, w0, w1, 0, 2, "grime_stain", 0.2, "floor")
    f.decal(-38, 50, 1, "graffiti", "+u", variant=1)
    f.litter(u0 + 1, u1 - 1, w0 + 1, w1 - 1, density=0.04, items=("paper_litter", "glass_shards", "paper_litter"), up=2)
    f.wear(u0, u1, w0, w1, 0, h + 3, 0.25)


@zone.part(2350, 2440)
def radar(b):
    """The landmark of the checkpoint: a white dome on a two-storey signals building, split open, a dead dish inside."""
    f = Y.frame(b)
    u0, u1, w0, w1 = 8, 27, 42, 61
    f.floor(u0 - 2, u1 + 2, w0 - 3, w1 + 1, 0, "cracked_concrete")
    f.shell(u0, u1, w0, w1, 0, 9, WALL)
    f.floor(u0 + 1, u1 - 1, w0 + 1, w1 - 1, 0, "station_floor")
    f.floor(u0 + 1, u1 - 1, w0 + 1, w1 - 1, 5, "dirty_concrete")
    f.box(u0 - 1, u1 + 1, w0 - 1, w1 + 1, 9, 10, "dark_concrete")
    f.fill(u0 - 1, u1 + 1, w0 - 1, w1 + 1, 10, 11, WALL, lambda u, w, v: (u - u0 < 0) | (u1 - u <= 0) | (w - w0 < 0) | (w1 - w <= 0))
    f.windows((u0, w0), (u1 - 1, w0), 6, 8, 3, 1, "industrial_window", 2, 0.35)
    f.windows((u0, w0), (u0, w1 - 1), 6, 8, 3, 1, "industrial_window", 2, 0.35)
    f.windows((u0, w0), (u0, w1 - 1), 1, 3, 2, 3, "iron_bars", 3, 0)
    f.clear(15, 18, w0, w0 + 1, 0, 3)
    f.clear(u1 - 1, u1, 56, 58, 0, 3)
    f.box(13, 20, w0 - 2, w0, 4, 5, "dark_steel")
    f.sign(16, w0 - 1, 3, ["", "SIGNALS", "", ""], "-w", color="white", glow=True)
    # ground floor: guard desk, power room; stairs against the east wall
    f.wall((9, 51), (22, 51), 0, 4, "peeling_plaster", holes=[(6, 8, 0, 3)])
    f.box(23, 26, 45, 51, 4, 5, 0)
    f.stairs(25, 45, 0, 5, 2, "+w", "dirty_concrete", solid=False)
    f.prop("control_console", 11, 45, 0, "+u", mode="off", only_free=True)
    f.prop("waiting_bench", 20, 44, 0, "+w", only_free=True)
    for u in (10, 12, 14):
        f.prop("server_rack", u, 59, 0, "-w", mode="off")
    f.prop("breaker_console", 18, 59, 0, "-w", mode="off")
    f.prop("diesel_generator", 21, 56, 0, "-u", mode="off")
    f.prop("field_cot", 11, 54, 0, "+w", only_free=True)
    # upper floor: the operations room
    for u in (11, 15, 19):
        f.prop("control_console", u, 46, 5, "+w", mode=("fault", "off", "on")[(u // 4) % 3], only_free=True)
    f.prop("radio_desk", 11, 52, 5, "+u", mode="fault", only_free=True)
    for u in (10, 12, 14, 16):
        f.prop("server_rack", u, 59, 5, "-w", mode="fault" if u % 4 else "off")
    f.prop("desk_wreck", 20, 55, 5, "-u", only_free=True)
    f.head(18, 52, 5, look="+u")
    f.ladder(24, 59, 5, 10, "-w")                                    # hatch to the dome
    f.clear(24, 25, 59, 60, 9, 10)
    f.set(24, 59, 9, B("steel_ladder", facing=f.face("-w")))
    # the dome
    c, d = (u0 + u1) / 2, (w0 + w1) / 2
    f.cylinder(c, d, 8.6, 10, 11, "dark_steel", hollow=1.4)
    f.ball(c, d, 13, 9, mix("lab_tile 6, steel_panel 2", scale=4), hollow=1.1, only="air")
    f.fill(u0, u1, w0, w1, 10, 11, 0, lambda u, w, v: np.hypot(u - c, w - d) < 7.2)
    f.fill(c - 10, c + 10, d - 10, d + 10, 11, 24, 0, lambda u, w, v: noise3(u, v, w, 5, 9) * 3 + np.hypot(u - c + 4, w - d + 7) + (18 - v) * 0.35 < 6.4, only="lab_tile|steel_panel")
    f.clear(c - 1.5, c + 1.5, w0 - 1, d - 6, 10, 13)
    f.clear(u1 - 5, u1 - 2, w1 - 5, w1 - 1, 10, 13)
    f.line((int(c), int(d), 10), (int(c), int(d), 14), "i_beam")
    f.cylinder(c, d, 1.6, 10, 12, "steel_panel")
    f.fill(c - 5, c + 5, d - 5, d + 5, 12, 21, "steel_grating", lambda u, w, v: (np.abs((v - 16) * 0.8 + (w - d) * 0.6) < 0.7) & (np.hypot(u - c, (w - d) * 1.2) < 4.6))
    f.scenery("beacon", int(c), int(d), 22.5, color="#ff2a1c", scale=2.0)
    f.lamp(int(c), int(d), 22, "warning_beacon_red", "floor")
    f.lamp(int(c) - 3, int(d) + 2, 10, "work_light", look="-w", mode="on")
    f.lamp(16, 47, 3, "tube_light", "ceiling", mode="fault")
    f.lamp(14, 55, 3, "emergency_lamp_red", "ceiling")
    f.lamp(14, 48, 8, "tube_light", "ceiling", mode="fault")
    f.lamp(18, 55, 8, "tube_light", "ceiling", mode="on")
    f.lamp(12, w0 - 1, 3, "emergency_lamp_flicker", "wall", "-w")
    f.wear(u0 - 1, u1 + 1, w0 - 1, w1 + 1, 0, 11, 0.22)
    f.stain(u0, u1, w0, w1, 0, 8, "grime_stain", 0.14, "floor")
    f.litter(u0 + 1, u1 - 1, w0 + 1, w1 - 1, density=0.03, items=("paper_litter", "glass_shards"), up=2)


@zone.part(2262, 2330)
def motor_pool(b):
    """Behind the entrance: a helipad with the machine that never left, a vehicle shed, the guard hut at the inner fence."""
    pad = b.frame(2292, 34, 0)
    pad.cylinder(0, 0, 11, -1, 0, "cracked_asphalt")
    pad.cylinder(0, 0, 10, -1, 0, "light_gray_concrete", hollow=1)
    pad.box(-4, 4, -0.7, 0.7, -1, 0, "light_gray_concrete"), pad.box(-4, -2.7, -4, 4, -1, 0, "light_gray_concrete"), pad.box(2.7, 4, -4, 4, -1, 0, "light_gray_concrete")
    pad.prop("wrecked_helicopter", 1, 0, 0, 35)
    pad.prop("rotor_blade", -6, 5, 0, 70)
    pad.scorch(3, -2, 5)
    for a in range(0, 360, 60):
        q = np.radians(a)
        pad.lamp(11.5 * np.cos(q), 11.5 * np.sin(q), 0, "emergency_lamp_red", "floor", mode="on" if a % 120 else "off")
    # vehicle shed south of the line
    g = b.frame(2290, -34, 0, turn="grid")
    g.hall(-12, 12, -8, 8, 6, bay=6, rise=3, low="dirty_concrete", open_u0=9, open_u1=9)
    g.prop("wrecked_truck", -4, -3, 0, "+u")
    g.prop("wrecked_tank", 5, 3, 0, "+u", spread=10)
    g.prop("workbench", 0, 6, 0, "-w", only_free=True)
    g.prop("metal_shelf", 4, 6, 0, "-w", only_free=True)
    g.prop("tire_stack", -8, 5, 0, variant=2)
    g.prop("supply_crate", -9, -6, 0, "+w", mode="on")
    g.prop("jerrycans", -8, -6, 0, "+w", variant=0)
    g.line((5, -4, 5), (5, -4, 2), "chain")
    g.lamp(0, 0, 5, "tube_light", "ceiling", mode="fault")
    g.lamp(-13, 3, 4, "emergency_lamp_flicker", "wall", "-u")
    g.stain(-12, 12, -8, 8, 0, 1, "oil_stain", 0.15, "floor")
    g.wear(-12, 12, -8, 8, 0, 9, 0.25)


@zone.part(2255, 2420)
def fences(b):
    """The outer line: double fence with wire along the yard, masts with flood lights, sandbag nests, stores."""
    t = b.track(0)
    for side in (61, -89):
        t.fence([(2262, side), (2418, side)], 4, torn=0.18, wire=True, posts=8)
        t.fence([(2262, side + (5 if side > 0 else -5)), (2418, side + (5 if side > 0 else -5))], 3, torn=0.3, posts=8)
    for a, c in ((7.5, 61), (-89, -7.5)):
        t.fence([(2262, a), (2262, c)], 4, torn=0.12, wire=True, posts=8)
    for i, (s, side) in enumerate([(2275, 13), (2318, -14), (2314, 13), (2356, 24), (2404, -15), (2378, -12.6), (2336, -46), (2412, -52), (2300, 54), (2400, 32)]):
        e = b.frame(s, side, 0)
        look = "-w" if side > 0 else "+w"
        e.streetlight(0, 0, 0, 10, look, lit=i not in (3, 8))
    for s, side in ((2310, 58), (2310, -84), (2400, -84)):
        b.frame(s, side, 0).watchtower(-2, -2, 11, look="-w" if side > 0 else "+w", lit=True)
        b.frame(s, side, 0).scenery("searchlight", 0, 0, 16, look="-w" if side > 0 else "+w", sweep=80, pitch=16, length=80, angle=6, speed=0.3, color="#ff5a48" if s == 2310 else "#cfe0ff")
    # entrance: two pillboxes, a boom, the sign
    for g in (1, -1):
        e = b.frame(2268, g * 13, 0)
        e.shell(-4, 4, -3.5, 3.5, 0, 4, WALL, ceil="dark_concrete")
        e.window(-4.6, -2.5, -2, 2, 2, 3, 0)
        e.clear(2, 4.6, -1, 1, 0, 3)
        e.lamp(0, 0, 2, "emergency_lamp_red", "ceiling")
        e.barricade((-7, -3), (-7, 3), "sandbags_barricade", rows=2)
        e.lamp(-3, -g * 2, 4, "flood_light", look="-u")
    # stores, cover and wrecks in the open yard
    f = Y.frame(b)
    for u, w, color, turn in ((-24, 26, "green", 0), (-24, 30, "grey", 0), (-68, -34, "green", 0), (-70, -40, "grey", 0)):
        f.sub(u, w, 0, turn).freight_container(0, 0, 0, 8, color)
    f.freight_container(-24, 28, 3, 8, "red")
    for u, w in ((-64, 34), (-36, 30), (11, 31), (16, -30), (12, -38), (-66, -12)):
        k = f.sub(u, w, 0)
        k.prop("supply_crate", 0, 0, 0, 10, mode="off"), k.prop("supply_crate", 1, 1, 0, 70, mode="on"), k.prop("steel_drum", 2, 0, 0, variant=1), k.prop("pallet", 0, 2, 0, variant=0)
    f.prop("wrecked_truck", 14, 14, 0, 60, spread=10)
    f.prop("wrecked_tank", 16, -40, 0, 200)
    f.prop("wrecked_car", -70, -20, 0, 70)
    for p, q in (((-24, 18), (-17, 18)), ((-2, 16), (4, 15)), ((6, -14), (12, -16)), ((-24, -10), (-19, -11)), ((-60, -6), (-54, -8))):
        f.barricade(p, q, "sandbags_barricade", rows=2)
    for p, q in (((-66, 44), (-60, 45)), ((9, 18), (15, 19)), ((-70, -8), (-62, -12))):
        f.barricade(p, q, "jersey_barrier")
    f.scenery("fire", 14, 14, 1, radius=1.2, smoke=1)
    f.scorch(14, 14, 5)
    f.litter(-90, 26, -90, 66, density=0.004, items=("rubble_chunks", "paper_litter", "traffic_cone", "steel_drum", "vehicle_debris", "tire_stack"), up=1)
    f.stain(-90, 26, -30, 40, 0, 1, "oil_stain", 0.04, "floor")
    b.cover(2262, 2420, -92, 66, {"dry_weeds": 3, "dead_bush": 1}, density=0.06, only="concrete|gravel|soil|dirt")


@zone.part(2333, 2447)
def arena(b):
    """The box in which the Brute fights and breaks things: bunker and yard, from fence to armoury."""
    b.set_anchor("military.brute_arena", track.point_at(2390, -22, -9), None, box=(118, 22, 110))
