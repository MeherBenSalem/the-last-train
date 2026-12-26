"""The places of docs/reference/missions-zones-anchors.md: work and finds beside the train at the smelter stop and in the evacuation facility."""
from .base import *

BRICK = mix("sooty_brick 6, bricks 2, cracked_stone_bricks", scale=4, grain=0.3)
OFFICE = mix("peeling_plaster 6, dirty_concrete 2, cracked_concrete", scale=4, grain=0.25)


def entrance(f, u, w, look, text, v=3):
    """A lit sign over a doorway and a lamp on each side, so that the way in is seen from the train."""
    f.sign(u, w, v, text, look, glow=True, color="orange")


# ---- chapter 6: the terminal ----

@zone.part(4488, 4592)
def wings(b):
    """The ground floors of the three wings: security behind the arrivals, the screening ward, the registry."""
    one, two, three = b.frame(4497, 36, 0, turn="grid"), b.frame(4529, 36, 0, turn="grid"), b.frame(4561, 37, 0, turn="grid")
    for f, n, d in ((one, 21, 12), (two, 20, 12), (three, 19, 11)):
        f.clear(1, n, 1, d, 0, 3)
        f.fill(1, n, 1, d, -1, 0, TILES)
        f.fill(1, n, 1, d, 3, 4, "dirty_concrete")
        f.fill(1, n, d, d + 1, 0, 3, OFFICE, only="air|glow|vine|litter")
        f.clear(n - 3, n - 1, d, d + 1, 0, 3)                         # the way to the stairs

    # wing 1: arrivals, and behind the counter the security office
    f = one
    f.clear(9, 13, 0, 1, 0, 3), f.clear(0, 1, 8, 10, 0, 3)
    f.box(4, 15, 5, 6, 0, 1, "steel_panel"), f.box(4, 15, 5, 6, 1, 2, "industrial_window", only="air"), f.clear(6, 8, 5, 6, 1, 2), f.clear(11, 13, 5, 6, 1, 2)
    f.wall((7, 7), (20, 7), 0, 3, OFFICE, holes=[(9, 11, 0, 3)]), f.wall((7, 7), (7, 11), 0, 3, OFFICE)
    f.fill(8, 14, 7, 8, 1, 2, "industrial_window")
    f.prop("control_console", 10, 11, 0, "-w", mode="on"), f.prop("control_console", 13, 11, 0, "-w", mode="fault")
    for u in (8, 15):
        f.prop("supply_locker_world", u, 11, 0, "-w", mode="on" if u == 8 else "off")
    f.prop("server_rack", 19, 9, 0, "-u", mode="fault"), f.prop("desk_wreck", 13, 8, 0, "+w"), f.prop("supply_locker_world", 19, 10, 0, "-u", mode="off")
    f.lamp(11, 9, 2, "tube_light", "ceiling", mode="on"), f.lamp(17, 9, 2, "tube_light", "ceiling", mode="fault"), f.lamp(9, 9, 2, "emergency_lamp_red", "ceiling", mode="on")
    place(f, "evac.security_office", 11, 9, 0, "+w")
    f.sign(12, 6, 2, ["SECURITY", "STAFF ONLY"], "-w"), f.sign(16, 6, 2, ["SECURITY", "->"], "-w", glow=True, color="orange")
    f.fill(1, 7, 7, 8, 0, 3, "iron_bars"), f.clear(3, 5, 7, 8, 0, 3)     # the holding cell, open
    f.prop("field_cot", 2, 10, 0, "+u"), f.head(5, 10, 0, "skeleton_skull", "-w"), f.lamp(4, 9, 2, "emergency_lamp_flicker", "ceiling", mode="fault")
    f.lamp(5, 3, 2, "tube_light", "ceiling", mode="on"), f.lamp(11, 3, 2, "tube_light", "ceiling", mode="fault"), f.lamp(17, 3, 2, "tube_light", "ceiling", mode="on")
    for u in (2, 16, 18):
        f.prop("waiting_bench", u, 2, 0, "+w", only_free=True)
    luggage(f, 1, 20, 1, 5, 12), f.litter(1, 20, 1, 11, 0, ("paper_litter", "paper_litter", "rubble_chunks"), density=0.05)
    entrance(f, 10, -1, "-w", ["ARRIVALS", "SECURITY"])

    # wing 2: a corridor between examination cubicles, the office of the refused at its end
    f = two
    f.clear(9, 12, 0, 1, 0, 3), f.clear(0, 1, 5, 7, 0, 3)
    for k, w in enumerate((1, 5, 9)):
        for u0, u1, near in ((1, 8, 7), (13, 20, 13)):
            if w == 9 and u0 == 13:
                continue
            if w > 1:
                f.fill(u0, u1, w - 1, w, 0, 3, "light_gray_wool" if k == 1 else "white_wool")
            f.fill(near, near + 1, w, w + 3, 0, 3, "white_wool", lambda u, x, v, w=w: (x > w + 2) | (v > 2))
            f.prop("field_cot", u0 + (1 if u0 == 1 else 4), w + 1, 0, "+u" if u0 == 1 else "-u")
            f.prop("metal_shelf" if (k + u0) % 2 else "desk_wreck", u0 + 3, w + 2 if w < 9 else w + 1, 0, "-w", only_free=True)
            f.stain(u0, u1, w, w + 3, 0, 1, "grime_stain", 0.25, "floor", seed=k)
            f.lamp(u0 + 3, w + 1, 2, "tube_light", "ceiling", mode=("on", "fault", "off")[(k + (u0 > 1)) % 3])
    f.wall((13, 8), (19, 8), 0, 3, OFFICE, holes=[(1, 3, 0, 3)]), f.wall((13, 8), (13, 11), 0, 3, OFFICE)
    f.prop("supply_crate", 16, 10, 0, "-w", mode="off"), f.prop("supply_crate", 17, 10, 0, "-w", mode="on"), f.prop("supply_locker_world", 19, 10, 0, "-u", mode="on")
    f.lamp(16, 9, 2, "tube_light", "ceiling", mode="on"), f.lamp(15, 11, 1, "emergency_lamp_red", "wall", "-w")
    place(f, "evac.screening_ward", 16, 9, 0, "+w")
    f.sign(18, 11, 1, ["REFUSED", "FEVER   41", "BITTEN   77", "TOO LATE  9"], "-w")
    for w in (2, 6, 10):
        f.lamp(10, w, 2, "emergency_lamp_flicker", "ceiling", mode="on" if w != 6 else "fault")
    f.head(4, 6, 0, "skeleton_skull", "+u"), f.litter(9, 12, 1, 11, 0, ("paper_litter", "rubble_chunks"), density=0.1)
    entrance(f, 10, -1, "-w", ["MEDICAL", "SCREENING"])

    # wing 3: the registry: waiting room, counter, files, and the board with the keys
    f = three
    f.clear(8, 11, 0, 1, 0, 3)
    f.fill(3, 14, 5, 6, 0, 1, "dark_oak_planks"), f.fill(3, 14, 5, 6, 2, 3, "iron_bars"), f.fill(1, 3, 5, 6, 0, 3, OFFICE), f.fill(17, 19, 5, 6, 0, 3, OFFICE)
    for u in (3, 6, 12):
        f.prop("waiting_bench", u, 2, 0, "+w", only_free=True)
    f.fill(4, 10, 10, 11, 0, 3, "dark_oak_planks")                      # the key board
    face = f.face("-w")
    for u in range(4, 10):
        for v in (1, 2):
            if (u, v) not in ((6, 1), (8, 2)):
                f.set(u, 9, v, B("tripwire_hook", facing=face))
    f.prop("metal_shelf", 12, 10, 0, "-w"), f.prop("metal_shelf", 1, 8, 0, "+u"), f.prop("desk_wreck", 11, 7, 0, "+w"), f.prop("supply_locker_world", 18, 8, 0, "-u", mode="on")
    f.lamp(7, 7, 2, "tube_light", "ceiling", mode="on"), f.lamp(9, 3, 2, "tube_light", "ceiling", mode="fault"), f.lamp(15, 8, 2, "tube_light", "ceiling", mode="fault")
    f.lamp(3, 9, 1, "emergency_lamp_flicker", "wall", "+u", mode="on"), f.lamp(15, 3, 2, "emergency_lamp_flicker", "ceiling", mode="on")
    place(f, "evac.registry", 7, 8, 0, "+w")
    f.sign(11, 10, 2, ["KEYS", "SIGN FOR", "EVERY KEY"], "-w")
    f.litter(1, 18, 1, 10, 0, ("paper_litter", "paper_litter", "rubble_chunks"), density=0.12), luggage(f, 1, 18, 1, 5, 9)
    entrance(f, 9, -1, "-w", ["REGISTRY", "ALL PERSONS"]), f.lamp(7, -1, 2, "emergency_lamp_flicker", "wall", "-w", mode="on"), f.lamp(12, -1, 2, "emergency_lamp_flicker", "wall", "-w", mode="on")
    t = b.track(0)
    # straight ways from the concourse through the side of the hall to the doors of the first two wings
    for s0, name in ((4505.6, "SECURITY"), (4536.0, "MEDICAL")):
        t.clear(s0, s0 + 3.6, 29, 42, 0, 3.4), t.fill(s0, s0 + 3.6, 29, 42, -1, 0, TILES)
        for a in (s0 - 0.6, s0 + 4.0):
            t.line((a, 31, 0), (a, 31, 2), "hazard_panel")
            t.lamp(a, 31, 3, "emergency_lamp_flicker", "floor", mode="on")
        t.sub(s0 - 1.6, 29.6, 0).sign(0, 0, 0, ["", name], "-w", kind="post", glow=True, color="orange")
    for s, w in ((4497, 29), (4556, 32), (4566, 36), (4546, -31), (4556, -33), (4540, -21)):
        q = b.frame(s, w, "ground")
        q.line((0, 0, 0), (0, 0, 2), "pipe_steel"), q.lamp(0, 0, 3, "emergency_lamp_flicker", "floor", mode="on")
    for s, w, text in ((4552, 26, ["REGISTRY ->", "MEDICAL <-", "SECURITY <-"]), (4524, 31, ["SECURITY <-", "MEDICAL ->", "REGISTRY ->"])):
        t.sub(s, w, 0).sign(0, 0, 0, text, "-w", kind="post", glow=True, color="orange")


@zone.part(4515, 4592)
def evac_jobs(b):
    """Work beside the train and on the apron."""
    t = b.track(0)
    # the service post on the left platform
    f = b.frame(4526, 7.8, 0)
    f.clear(-2, 3, -2, 1, 0, 3)
    f.prop("fuel_pump_vintage", 0, 0, 0, "-w", mode="off"), f.prop("cable_reel", 1.4, 0, 0, "-w"), f.prop("pipe_valve", -1.4, 0, 0, "-w")
    f.lamp(2.6, 0, 0, "emergency_lamp_flicker", "floor", mode="off"), f.set(-1.4, 0, 1, "pipe_thin")
    f.sign(0, 1, 1, ["SERVICE", "FUEL  WATER"], "-w", kind="post")
    place(f, "evac.service_post", 0, -1.7, 0, "+w")
    # the clamp on the points
    f = b.frame(4573, 5.9, 0)
    f.prop("switch_console", 0, 0, 0, "-w", mode="off"), f.box(-1.8, -0.6, -.5, .5, 0, 1, "hazard_panel"), f.box(0.7, 1.8, -.5, .5, 0, 1, "hazard_panel")
    f.lamp(-1.2, 0, 1, "emergency_lamp_flicker", "floor", mode="on"), f.sign(1.2, 0.2, 1, ["POINTS", "CLAMPED"], "-w", kind="post")
    place(f, "evac.points_clamp", 0, -1.4, 0, "+w")
    # the trailer pump at the stairs of the substation; its hoses go down the steps
    f = b.frame(4548.5, -34, 0, turn="grid")
    f.clear(-3, 5, -4, 3, 0, 3)
    f.box(-1, 3, 0, 2, -1, 0, "dark_steel"), f.prop("diesel_generator", 1, 1, 0, "-w", mode="off"), f.prop("steel_drum", -2, 1, 0, variant=1), f.prop("jerrycans", 4, 1, 0, "-w")
    f.lamp(-1, 0, 0, "emergency_lamp_flicker", "floor", mode="off"), f.lamp(4, 0, 0, "emergency_lamp_red", "floor", mode="on")
    f.sign(3, -1, 0, ["PUMP", "SUBSTATION"], "-w", kind="post")
    f.barricade((-3, -4), (4, -4), "sandbags_barricade", gap=0), f.barricade((-3, -4), (-3, -2), "sandbags_barricade", gap=0)
    place(f, "evac.drain_pump", 1, -2, 0, "+w")
    r = b.frame(4535, -30, level=67, turn="grid")
    p = r.world(17.5, -4.5, 7)
    dx, dz = p[0] - f.world(3.5, 1.5, 0)[0], p[2] - f.world(3.5, 1.5, 0)[2]
    end = (3 + int(round(dx)), 1 - int(round(dz)))
    f.path([(3, 2, 0), (3, end[1], 0), (end[0], end[1], 0)], "cable_bundle", only="air")
    for i in range(7):
        r.set(9 + i, -5, i + 1, "cable_bundle", only="air")
    # where the second attack comes from: behind the wrecks at the wall
    t.clear(4574, 4580, -45, -38, 0, 4)
    t.sub(4577, -41.5, 0).lamp(3, 0, 0, "emergency_lamp_red", "floor", mode="fault")
    place(t.sub(4577, -41.5, 0), "evac.spawn_gate_breach", 0, 0, 0, "+w")


# ---- chapter 5: the smelter stop ----

def base(f, u0, u1, w0, w1, mat="cracked_concrete"):
    f.fill(u0, u1, w0, w1, -4, 0, mat), f.clear(u0, u1, w0, w1, 0, 5)


@zone.part(3566, 3765)
def smelter_jobs(b):
    t = b.track(0)
    # route A: the transformer house, cables to the crane
    f = b.frame(3641, 37, 0, turn="grid")
    base(f, -7, 7, -5, 5), f.shell(-6, 6, -4, 4, 0, 5, BRICK), f.fill(-6.5, 6.5, -4.5, 4.5, 5, 6, "dark_concrete")
    f.clear(0, 2, -4, -3, 0, 3), f.clear(-6, -5, 0, 2, 0, 3), f.fill(-4, -1, -4, -3, 1, 4, "industrial_window"), f.fill(3, 5, -4, -3, 1, 4, "industrial_window")
    for u in (-1, 0, 1, 2):
        f.prop("breaker_console", u, 2, 0, "-w", mode="off")
    f.prop("transformer", -4, 2, 0, "-w", mode="off"), f.prop("transformer", 4, 1, 0, "-u", mode="off"), f.pipe([(-4, 2, 4), (4, 2, 4)], "pipe_thin", only="air"), f.lamp(4, -2, 4, "emergency_lamp_flicker", "ceiling", mode="on")
    f.lamp(1, 0, 4, "tube_light", "ceiling", mode="off"), f.lamp(-1, 1, 2 + 2, "tube_light", "ceiling", mode="fault"), f.lamp(-3, -1, 4, "emergency_lamp_red", "ceiling", mode="on")
    place(f, "valley.transformer_house", 1, 1, 0, "+w")
    f.sign(-1, -5, 3, ["TRANSFORMER", "CRANE 1"], "-w", glow=True, color="orange"), f.lamp(2, -5, 3, "emergency_lamp_flicker", "wall", "-w"), f.lamp(-5, -3, 6, "warning_beacon_spin", "floor")
    for w in (-2, 0, 2):
        f.line((4, w, 6), (4, w, 7), "pipe_thin"), f.cable((4, w, 8), (35, w * 0.5, 15), sag=2)
    # route B: the powder store inside its bank of earth
    f = b.frame(3629, -40, 0, turn="grid")
    f.clear(-9, 10, -9, 10, 0, 5), f.fill(-9, 10, -9, 10, -4, -1, "dirt", lambda u, w, v: np.hypot(u - .5, w - .5) < 9)
    f.fill(-9, 10, -9, 10, -1, 4, mix("coarse_dirt 4, dead_soil 3, gravel", scale=4), lambda u, w, v: (v < 3.4 - np.abs(np.hypot(u - .5, w - .5) - 7.3) * 1.7) & ~((np.abs(u - 1) < 2) & (w > 0)))
    f.fill(-4, 5, -4, 10, -1, 0, "gravel", lambda u, w, v: (w < 4) | (np.abs(u - 1) < 2))
    f.shell(-3, 4, -3, 3, 0, 4, BRICK), f.fill(-3.5, 4.5, -3.5, 3.5, 4, 5, "dark_concrete"), f.fill(-3, 4, -3, 3, -1, 0, "cracked_concrete")
    f.clear(0, 2, 2, 3, 0, 3), f.box(2, 3, 3, 5, 0, 3, "dark_steel")
    f.prop("supply_crate", 0, -2, 0, "+w", mode="on"), f.prop("supply_crate", 1, -2, 0, "+w", mode="off"), f.prop("steel_drum", -2, -2, 0, variant=2), f.prop("steel_drum", -2, -1, 0, variant=2), f.prop("metal_shelf", 3, 0, 0, "-u")
    f.lamp(0, 0, 3, "emergency_lamp_flicker", "ceiling", mode="on"), f.lamp(-1, 3, 3, "emergency_lamp_red", "wall", "+w"), f.lamp(0, -3, 5, "warning_beacon_spin", "floor")
    place(f, "valley.powder_store", 1, 0, 0, "-w")
    f.sign(-1, 3, 2, ["POWDER STORE", "NO FIRE"], "+w", glow=True, color="red")
    # the pump house, its basin, and the pipe to the water crane: right of the train, under the line, left of the train
    f = b.frame(3603, -23, 0, turn="grid")
    base(f, -6, 6, -5, 4), f.shell(-5, 5, -4, 3, 0, 4, SHEET), f.fill(-5.5, 5.5, -4.5, 3.5, 4, 5, "corrugated_rust")
    f.clear(0, 2, 2, 3, 0, 3), f.clear(-5, -4, -1, 1, 0, 3), f.fill(-4, -1, 2, 3, 1, 3, "industrial_window")
    f.prop("diesel_generator", 1, -2, 0, "+w", mode="off"), f.prop("pipe_valve", 3, -2, 1, "+w"), f.pipe([(3, -3, 0), (3, -3, 2), (-3, -3, 2)], "pipe_rusted"), f.prop("jerrycans", -3, 1, 0, "+u")
    f.lamp(1, 1, 3, "tube_light", "ceiling", mode="off"), f.lamp(-2, 0, 3, "emergency_lamp_flicker", "ceiling", mode="on"), f.lamp(-1, 3, 3, "emergency_lamp_flicker", "wall", "+w")
    place(f, "valley.pump_house", 1, 0, 0, "-w")
    f.sign(3, 3, 2, ["PUMP HOUSE", "WATER CRANE"], "+w", glow=True, color="orange")
    f.box(-4, 4, -10, -5, -3, 1, "dirty_concrete"), f.box(-3, 3, -9, -6, -2, 0, "water"), f.clear(-3, 3, -9, -6, 0, 1), f.pipe([(0, -6, 1), (0, -4, 1)], "pipe_rusted")
    t.pipe([(3609, -18, -1), (3609, -6.6, -1), (3629, -6.6, -1)], "pipe_rusted"), t.pipe([(3631, 6.6, -1), (3645, 6.6, -1)], "pipe_rusted")
    for w in (6.8, -6.8):
        t.box(3629, 3631, w - 1, w + 1, -2, 0, "hazard_panel")
    f = b.frame(3646, 6.8, 0)
    f.box(-.9, .9, -.9, .9, -2, 0, "dirty_concrete"), f.line((0, 0, 0), (0, 0, 6), "rusted_panel"), f.beam((0, 0, 6), (5, -.6, 6), "rusted_panel"), f.line((5, -.6, 4), (5, -.6, 5), "pipe_rusted")
    f.prop("pipe_valve", -1.2, -.4, 0, "-w"), f.lamp(1.5, 0, 0, "emergency_lamp_flicker", "floor", mode="off"), f.lamp(0, 0, 7, "emergency_lamp_red", "floor", mode="on")
    f.sign(-1.3, 0.8, 0, ["WATER", "CRANE"], "-w", kind="post")
    place(f, "valley.water_crane", 0, -1.6, 0, "+w")
    # the press for the bent rail
    f = b.frame(3671, 6.2, 0)
    f.fill(-5.5, 5, -.9, 3.2, -3, 0, "cracked_concrete"), f.clear(-5.5, 5, -.9, 3.2, 0, 3)
    f.line((-1, 0, 0), (-1, 0, 1), "i_beam_yellow"), f.line((1, 0, 0), (1, 0, 1), "i_beam_yellow"), f.beam((-1, 0, 2), (1, 0, 2), "i_beam_yellow"), f.set(0, 0, 1, "chain"), f.set(0, 0, 0, "iron_block")
    f.prop("workbench", 3, 1.4, 0, "-w"), f.box(-5, -2, 0.6, 2.4, 0, 1, "creosote_timber"), f.lamp(-2.6, 1.6, 1, "emergency_lamp_flicker", "floor", mode="on")
    place(f, "valley.bent_rail", 0, -1.6, 0, "+w")
    # the foreman's office on its legs: stairs on one side, a ladder on the other
    f = b.frame(3606, 27, 0, turn="grid")
    f.clear(-6, 6, -4, 5, 0, 10)
    for u in (-4, 3):
        for w in (-3, 2):
            f.post(u, w, 5)
    f.fill(-6, 5, -3, 3, 4, 5, "steel_grating"), f.shell(-4, 4, -3, 3, 5, 9, SHEET), f.fill(-4, 4, -3, 3, 4, 5, "old_planks"), f.fill(-4.5, 4.5, -3.5, 3.5, 9, 10, "corrugated_rust")
    f.clear(-4, -3, 0, 2, 5, 8), f.fill(-2, 3, -3, -2, 6, 8, "industrial_window"), f.fill(3, 4, -2, 2, 6, 8, "industrial_window"), f.clear(3, 4, 0, 1, 5, 7)
    f.fill(-12, -5, 0, 2, -3, 0, "cracked_concrete"), f.stairs(-11, 0, 0, 5, 2, "+u", "tread_plate"), f.railing(-6, 5, -3, 3, 5, gaps=[(-4, 4, -3, 3), (-6, -5, 0, 2), (4, 5, 0, 1)])
    f.ladder(5, 0, -1, 5, "+u")
    f.prop("desk_wreck", 0, -1, 5, "+w"), f.prop("supply_crate", 0, 1, 5, "-w", mode="off"), f.prop("supply_locker_world", 2, 1, 5, "-w", mode="on"), f.prop("field_cot", -2, 1, 5, "+u", only_free=True)
    f.lamp(0, 0, 8, "tube_light", "ceiling", mode="on"), f.lamp(-5, 2, 7, "emergency_lamp_flicker", "wall", "-u"), f.lamp(-2, -4, 8, "emergency_lamp_flicker", "wall", "-w")
    place(f, "valley.foreman_office", 1, 0, 5, "+w")
    f.sign(-3, -2, 6, ["WE KEEP IT", "RUNNING UNTIL", "THE LAST TRAIN", "IS THROUGH"], "+u")
    # the casting hall
    f = b.frame(3592, -46, 0, turn="grid")
    f.fill(-15, 15, -9, 10, -4, 0, "cracked_concrete"), f.clear(-15, 15, 8, 11, 0, 6)
    f.hall(-14, 14, -8, 8, 12, open_u0=6, open_u1=6)
    f.clear(3, 7, 7, 8, 0, 4), f.sign(2, 8, 3, ["CASTING HALL", "1"], "+w", glow=True, color="orange"), f.lamp(7, 8, 3, "emergency_lamp_flicker", "wall", "+w")
    f.cylinder(2, -2, 2.6, 4, 8, "dark_steel", hollow=1.0), f.cylinder(2, -2, 2.6, 3, 4, "dark_steel"), f.cylinder(2, -2, 1.7, 4, 7, "magma_block")
    for w in (-4, 0):
        f.line((2, w, 8), (2, w, 11), "chain")
    f.fill(-4, 9, -6, 3, -1, 0, mix("slag 2, blackstone 2, magma_block 2", scale=2.5), lambda u, w, v: np.hypot((u - 3) / 1.4, w + 2) + noise3(u, v, w, 3, 5) < 3.4)
    f.catwalk(-6, 13, -7, -5, 5, rail="+w", posts="ground"), f.stairs(-11, -7, 0, 5, 2, "+u", "tread_plate", solid=False)
    f.shell(-13, -6, 2, 7, 0, 4, BRICK), f.clear(-9, -7, 2, 3, 0, 3), f.fill(-12, -10, 2, 3, 1, 3, "industrial_window")
    f.prop("supply_crate", -10, 5, 0, "-w", mode="off"), f.prop("supply_crate", -11, 5, 0, "-w", mode="on"), f.prop("metal_shelf", -8, 5, 0, "-w"), f.lamp(-10, 4, 3, "tube_light", "ceiling", mode="on")
    place(f, "valley.casting_hall", -10, 4, 0, "+w")
    for u, w in ((-3, 6), (10, 5), (11, -3), (-12, 0)):
        f.lamp(u, w, 0, "emergency_lamp_flicker", "floor", mode="on")
    f.prop("work_light", 9, 3, 0, -135, mode="on"), f.prop("work_light", -4, -3, 0, 20, mode="on")
    f.prop("steel_drum", 11, 4, 0), f.prop("pallet", 9, 6, 0), f.prop("cable_reel", -4, 6, 0)
    for s, w in ((3630, 27), (3636, 14.5), (3618, 21), (3600, 14), (3614, -15), (3607, -13), (3596, -27), (3622, -29), (3634, -27), (3664, 9), (3690, 12), (3692, -13)):
        q = b.frame(s, w, "ground")
        q.line((0, 0, 0), (0, 0, 2), "pipe_steel"), q.lamp(0, 0, 3, "emergency_lamp_flicker", "floor", mode="on")
    # the slag heap that hides the second attack
    f = b.frame(3701, -34, "ground")
    f.pile(0, 0, 5.5, 4.4, mat=SLAG), f.pile(6, -1, 3.4, 2.4, mat=SLAG)
    q = t.sub(3702, -41.5, 0)
    q.clear(-3, 4, -3, 3, 0, 4), q.lamp(3, -3, 0, "emergency_lamp_red", "floor", mode="fault")
    place(q, "valley.spawn_slag_heap", 0, 0, 0, "+w")
