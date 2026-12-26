"""The freight yard outside the depot (s 112 to 320)."""
from . import zone
from .kit import *


@zone.ground(0, 320)
def yard_ground(t):
    t.hills(start=70, height=16, scale=80, reach=90, seed=4)
    t.paint(mix("dead_soil 4, coarse_dirt 2, oily_gravel 1, grass_block 1.5", scale=9), under="dirt")
    t.h += 0.8 * t.noise(22, 3, 5) * (t.a > 14)
    plot = t.level(0, -60, 114, -48, 50, soft=8, wobble=2)                 # the depot and its side yards
    yard = t.level(0, 100, 300, -34, 40, soft=9, wobble=3)
    t.h -= 0.45 * np.clip(t.noise(13, 2, 9), 0, 1) * (t.s > 116) * (t.a > 8)  # hollows where water would stand
    t.paint(mix("oily_gravel 6, gravel 1.5, dead_soil 2, cracked_asphalt 1.5", scale=9, grain=0.25), (yard | plot) & (t.noise(17, 2, 6) > -0.65), under="gravel")
    t.shoulder(0, (t.s < 114) & (t.a < 40))
    t.shoulder(3, (t.s >= 114) & (t.s < 300))
    t.set_biome("swamp")


@zone.part(100, 320)
def yard(b):
    t = b.track(0)
    f = b.frame(0, 0, 0)
    # the front of the depot
    for k, row in enumerate(("0110", "1001", "0001", "0010", "0100", "1111")):       # the big number of the bay
        for i, c in enumerate(row):
            if c == "1":
                f.set(110, 1 - i, 17 - k, "white_concrete", only="solid")
    f.sign(111, 8, 5, ["BAY 2", "", "SOUND HORN", ""], "+u"), f.lamp(111, 7, 7, "emergency_lamp_flicker", "wall", "+u"), f.lamp(111, -8, 7, "emergency_lamp_red", "wall", "+u")
    f.prop("wrecked_van", 119, 14, 0, 40), f.prop("wrecked_car", 122, -13, 0, 200), fire(f, 126, 15, 0, 1.0)
    # loading platform on the right
    f.box(126, 158, -20, -9, 0, 1, "cracked_concrete"), f.fill(126, 158, -10, -9, 0, 1, "hazard_panel")
    f.ramp(122, 126, -19, -14, 0, 1, "cracked_concrete"), f.ramp(162, 158, -19, -14, 0, 1, "cracked_concrete")
    for u in range(128, 158, 8):
        f.line((u, -18, 1), (u, -18, 6), "i_beam_rusted"), f.line((u, -12, 1), (u, -12, 6), "i_beam_rusted")
    plane(f, 126, 158, -21, -8, 6, 8, "corrugated_rust", where=lambda u, w, v: noise2(u * 2, w * 2, 6, 3) > -0.45)
    for u in (133, 149):
        f.lamp(u, -12, 4, "emergency_lamp_flicker", "wall", "+w")
    f.freight_container(130, -19, 1, 6, "blue"), f.prop("pallet", 143, -17, 1, 20), f.prop("supply_crate", 146, -18, 1, 60), f.prop("cable_reel", 152, -17, 1)
    f.anchor("depot.spawn_yard_chase", 140, -14, 1, look="+w")
    f.anchor("depot.cam_departure", 138, 12, 4, look=157)
    for u, w in ((118, -9), (124, 9), (146, 10), (176, 8.5), (206, -11), (238, 11)):
        fire(t, u, w, 0, 1.0, level=15)
        t.sub(u, w, 0).prop("steel_drum", 1.5, 0.5, 0)
    # sidings with dead wagons
    t.siding([(150, 17), (300, 17)]), t.siding([(140, 25), (290, 25)]), t.siding([(170, -16), (290, -16)])
    for s, w, kind in ((158, 17, "box"), (182, 17, "box"), (212, 17, "hopper"), (240, 17, "flat"), (266, 17, "tank"), (150, 25, "tank"), (170, 25, "flat"), (196, 25, "box"), (228, 25, "tank"), (268, 25, "box"),
                       (176, -16, "flat"), (192, -16, "box"), (226, -16, "box"), (244, -16, "hopper"), (266, -16, "tank")):
        g = b.frame(s, w - 1.5, 0)
        g.wagon(0, 0, 0, kind)
        if (s, w) in ((182, 17), (226, -16), (228, 25)):
            for k in (2, 6, 10):
                fire(g, k, 2, 4 if kind != "tank" else 5, 1.4, smoke=2)
            g.scorch(6, 6, 5)
            smoke_column(g, 6, 2, 5, 1.2)
    g = b.frame(150, 40, "ground")
    g.tank(0, 0, 5, 7, v=9), [g.line((a, c, 0), (a, c, 9), "i_beam_rusted") for a in (-3, 3) for c in (-3, 3)]
    # signal gantry, high above the line
    for s in (200,):
        for w in (-10, 10):
            t.fill(s - .5, s + .6, w - .5, w + .6, -1, 12, "i_beam_rusted")
        t.fill(s - .5, s + .6, -10, 10.5, 10, 12, "truss"), t.fill(s - 1, s + 1, -10, 10.5, 12, 13, B("steel_grating", half="bottom"))
        for w in (-3, 2, 7):
            t.sub(s - 1, w, 0).lamp(0, 0, 10, "emergency_lamp_red" if w < 5 else "emergency_lamp_flicker", "wall", "-u")
    g = b.frame(215, -26, 0)          # signal box on legs, still lit
    for u in (-4, 3):
        for w in (-3, 2):
            g.line((u, w, 0), (u, w, 4), "i_beam_rusted")
    g.shell(-5, 5, -4, 4, 4, 8, "old_planks", ceil="corrugated_rust"), g.fill(-5, 5, -4, 4, 4, 5, "old_planks")
    g.fill(-4, 4, 3, 4, 6, 8, "industrial_window", only="solid"), g.fill(-5, 5, -3, 3, 6, 8, "industrial_window", only="solid")
    g.lamp(0, 0, 7, "tube_light", "ceiling", "+w", mode="fault"), glow(g, 0, 0, 6, 13), g.lamp(0, 4, 5, "emergency_lamp_flicker", "wall", "+w")
    # containers, wrecks, lights
    r = b.rng("yard boxes")
    for s, w in ((165, 34), (182, 36), (205, 35), (226, 36), (248, 35), (272, 33), (180, -28), (200, -30), (236, -28), (246, -29), (280, -27)):
        g = b.frame(s, w, "ground", turn=float(r.integers(-20, 20)))
        c = ["red", "blue", "green", "grey"]
        g.freight_container(-4, 0, 0, 8, c[int(r.integers(4))])
        if r.random() < .6:
            g.freight_container(-3, 0, 3, 7, c[int(r.integers(4))])
    for s, w in ((120, 21), (164, -9), (190, 11), (222, -9), (250, 11), (280, -9)):
        t.sub(s, w, 0).streetlight(0, 0, 0, 7, "-w" if w > 0 else "+w", lit=s != 222)
    for s, w in ((172, 9), (234, 8), (268, -10), (290, 9)):
        t.sub(s, w, 0).prop("wrecked_car", 0, 0, 0, float(r.integers(360)))
    t.fence([(116, 44), (296, 44)], 3, torn=0.3, wire=True, ground=True), t.fence([(116, -38), (296, -38)], 3, torn=0.3, wire=True, ground=True)
    g = b.frame(252, -54, "ground")
    g.tank(0, 0, 7, 10, burst=True), g.tank(18, -4, 6, 9), smoke_column(g, 0, 0, 6, 2.0), fire(g, 0, 0, 1, 3)
    b.frame(180, 62, "ground").chimney(0, 0, 34, broken=4), b.frame(240, 60, "ground").building(-10, 10, -7, 7, 4, "factory", interior=False)
    b.frame(150, -58, "ground").building(-12, 12, -7, 7, 3, "factory", interior=False)
    # road bridge: the way out into the suburbs
    t.fill(290, 300, -60, 60, 9, 10, "cracked_asphalt"), t.fill(290, 300, -60, 60, 8, 9, "dirty_concrete")
    for a in (290, 299):
        t.fill(a, a + 1, -60, 60, 10, 11, "dirty_concrete", lambda u, w, v: noise2(w * 2, u, 5, 3) > -0.5)
    for w in (-40, -24, -9, 8, 23, 39):
        t.fill(291, 299, w, w + 2, -3, 8, CONCRETE)
    g = t.sub(295, 12, 0)
    g.prop("wrecked_truck", 0, 0, 10, 80), g.prop("wrecked_car", 0, -20, 10, 95)


@zone.part(112, 330)
def yard_green(b):
    b.forest(116, 330, 48, 130, {"dead_pine": 4, "young_pine": 1, "pine": 3, "snag": 1}, spacing=7, density=0.6)
    b.forest(116, 330, -130, -48, {"dead_pine": 4, "young_pine": 1, "pine": 3, "snag": 1}, spacing=7, density=0.6)
    b.cover(116, 330, -48, 48, {"short_grass": 3, "dry_weeds": 3}, density=0.12)
    b.poles(130, 320, -12, every=32, h=9)


def shunter(f, burnt=False):
    """A small diesel locomotive, 10 long and 4 wide, on a siding."""
    m = "rusted_panel" if burnt else "container_red"
    f.box(0, 10, 0, 4, 1, 2, "dark_steel")
    for u in (1, 3, 6, 8):
        f.set([u, u], [0, 3], [0, 0], "polished_basalt")
    f.box(0, 6.5, .6, 3.4, 2, 4, m), f.box(6, 10, 0, 4, 2, 5, m), f.clear(7, 9, 1, 3, 2, 5), f.fill(6, 10, 0, 4, 3, 5, "industrial_window", lambda u, w, v: (v > 3.9) | (noise3(u, v, w, 2, 4) > .2), only="solid")
    f.fill(5.6, 10.4, -.4, 4.4, 5, 6, "dark_steel"), f.set(2, 2, 4, "dark_steel"), f.fill(0, .9, 0, 4, 1, 2, "hazard_panel")


@zone.part(100, 320)
def yard_life(b):
    """The freight yard at night: lamps, fires, the level crossing with its queue, camps between the wagons."""
    t = b.track(0)
    f = b.frame(0, 0, 0)
    # light over the ways, the platform and the depot front
    for s in range(118, 292, 10):
        for w in (-24, -8, 8, 21, 33):
            glow(t, s, w, 4, 10)
    for u, w, a in ((116, 9, 200), (117, -8, 160)):
        f.prop("work_light", u, w, 0, a, mode="on")
    f.prop("work_light", 129, -11, 1, 120, mode="on"), f.prop("work_light", 155, -12, 1, 250, mode="on")
    for u in (130, 138, 146, 154):
        f.lamp(u, -15, 5, "tube_light", "ceiling", "+u", mode="fault" if u % 3 else "on"), f.line((u, -15, 6), (u, -15, 7), "chain")
    f.prop("waiting_bench", 136, -18, 1, "+w"), f.prop("waiting_bench", 148, -18, 1, "+w"), f.prop("steel_drum", 128, -17, 1, variant=1)
    f.sign(132, -11, 1, ["PLATFORM 3", "goods only", "", "NO PASSENGERS"], "+w", kind="post"), body(f, 143, -12, 1, "+u"), trail(f, [(138, -16), (150, -11)], 1)
    # burning wagons light their surroundings
    for s, w in ((188, 13), (188, 21), (232, -12), (232, -20), (234, 21), (234, 29)):
        glow(t, s, w, 3, 15), glow(t, s, w, 6, 15)
        t.sub(s, w, 0).pile(0, 0, 1.6, .8, "scorched_earth 2, slag 1, gravel 2", seed=int(s + w), layers=None)
    fire(t, 186, 11.5, 0, 1.4, smoke=2, level=15), fire(t, 230, -10.5, 0, 1.4, smoke=2, level=15), fire(t, 236, 22, 0, 1.6, smoke=2, level=15)
    # locomotives that stayed
    shunter(b.frame(207, -17.5, 0)), shunter(b.frame(226, 15.5, 0), True)
    # level crossing with the cars of those who waited
    for a, c in ((5.3, 46), (-46, -5.3)):
        t.fill(256, 265, a, c, -1, 0, "cracked_asphalt"), t.fill(260, 261, a, c, -1, 0, "asphalt_line")
        t.fill(256, 265, a, c, 0, 5, 0, lambda u, w, v: np.abs(np.abs(w) - 44) < 2)
    for q in (-1, 1):
        for s in (255.5, 265.5):
            g = t.sub(s, q * 7, 0)
            g.line((0, 0, 0), (0, 0, 4), "i_beam"), g.prop("signal_head", 0, 0, 5, "+w" if q > 0 else "-w", mode="fault")
        t.line((257, q * 7, 1), (262, q * 7, 3), B("i_beam_yellow"))
        t.sub(254, q * 8.5, 0).lamp(0, 0, 0, "warning_beacon_red", "floor")
    for w, s, n, a in ((10, 258.5, "wrecked_car", 90), (15.5, 262, "wrecked_van", 85), (21, 258, "wrecked_hatchback", 96), (28, 262, "wrecked_truck", 88), (36, 259, "wrecked_car", 100),
                       (-10, 262.5, "wrecked_hatchback", 270), (-21, 258, "wrecked_van", 265), (-28, 262, "wrecked_car", 280), (-35, 259, "wrecked_truck", 272)):
        t.sub(s, w, 0).prop(n, 0, 0, 0, a)
    t.sub(267, 9, 0).sign(0, 0, 0, ["STOP", "look both ways", "TRAIN = NOISE", "NOISE = THEM"], "-u", kind="post"), body(t.sub(259, -14, 0), 0, 0, 0, "+w")
    # a camp between the wagons
    g = b.frame(217, 31, 0)
    fire(g, 0, 0, 0, 0.8, level=15), g.tent(3, 1, length=6, width=5, mat="green_wool"), g.tent(-9, 2, length=6, width=5, mat="gray_wool")
    g.set([-1, 1, 2], [-2, -2, 0], [0, 0, 0], "stripped_spruce_log[axis=x]"), body(g, 0, -2, 0, "+w"), g.sign(-2, 2, 0, ["we wait for", "TRACK 2", "since tuesday", ""], "-w", kind="post")
    # lamps on the gantry and more drums that burn
    for s, w in ((132, 14), (156, 10.5), (170, -10), (196, 9), (216, -9.5), (246, 9.5), (274, -9.5), (284, 12)):
        fire(t, s, w, 0, 0.8, level=15), t.sub(s, w, 0).prop("steel_drum", 1.4, .5, 0)
    t.litter(114, 290, 6, 42, items=("paper_litter", "rubble_chunks", "vehicle_debris", "tire_stack"), density=0.008), t.litter(114, 290, -36, -6, items=("rubble_chunks", "vehicle_debris", "pallet"), density=0.006)
