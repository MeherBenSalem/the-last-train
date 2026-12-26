"""The abandoned fuel station at s 1720. The train stops just short of a level crossing; the forest road leads to all fuel cans.

Local frame plan.STATION: (0, 0) the crossing, +u east, +w north; the line runs along w = 0.8 u, the station lies south-east of it.
"""
from .base import *
from . import plan

P = plan.STATION
SHOP_WALL = mix("peeling_plaster 4, dirty_concrete 3, sooty_brick", scale=5, grain=0.4)
CANOPY = mix("steel_panel 5, rusted_panel 2", scale=4)
RED = mix("container_red 5, rusted_panel 2", scale=3)


@zone.part(1640, 1830)
def road(b):
    f = P.frame(b)
    pts = [P.track_place(0, w) for w in (-84, -56, -28, -9)]
    b.road(pts, width=7, line="dash", holes=0.14, level=0, shoulder="oily_gravel")
    pts = [P.track_place(0, w) for w in (9, 28, 56, 84)]
    b.road(pts, width=7, line="dash", holes=0.18, level=0, shoulder="oily_gravel")
    # the level crossing: warning crosses, dead lamps, one boom down and one torn off
    for u, w, look in ((-5, -13, "-w"), (5, 13, "+w")):
        f.line((u, w, 0), (u, w, 4), "i_beam_rusted")
        f.set([u - 1, u + 1, u - 1, u + 1, u], [w] * 5, [5, 5, 3, 3, 4], mix("light_gray_concrete 2, container_red"))
        f.set(u, w, 5, "i_beam_rusted")
        k = -1 if look == "-w" else 1
        f.prop("signal_head", u, w + k, 2, look, mode="fault" if u < 0 else "off")
    f.beam((-4, -13, 1), (3, -13, 2), "hazard_panel_slab")
    f.beam((4, 14, 0), (-1, 17, 0), "hazard_panel_slab")
    f.prop("wrecked_car", -1, -47, 0, "+w", spread=25)
    f.prop("car_door", 2, -44, 0, 70)
    f.prop("wrecked_van", 2, 58, 0, 200)
    f.litter(-3, 4, -60, -8, density=0.02, items=("rubble_chunks", "vehicle_debris", "paper_litter", "traffic_cone"))
    f.stain(-4, 4, -40, -8, 0, 1, "oil_stain", 0.06, "floor")
    f.barricade((-3, 47), (3, 47), "jersey_barrier")
    b.poles(1640, 1830, 9.5, every=26, h=8, broken=0.3)


@zone.part(1715, 1735)
def derailer(b):
    """The derailer that guards the crossing: shoe, lever and a dwarf signal beside the left rail."""
    f = b.frame(1725, 5, 0)
    f.floor(-3, 5, 1, 5, 0, mix("oily_gravel 3, gravel", scale=4))
    f.box(2, 5, 1, 2, 0, 1, "container_red")
    f.set(2, 1, 0, "hazard_panel")
    f.prop("gate_lever", 0, 2, 0, "-w", mode="off")
    f.set(-1, 1, 0, "i_beam_yellow")
    f.prop("signal_head", -1, 1, 1, "-u", mode="off")
    f.line((-2, 4, 0), (-2, 4, 3), "i_beam_yellow")
    f.lamp(-2, 4, 4, "warning_beacon_spin", "floor", mode="on")
    f.sign(-2, 3, 2, ["DERAILER", "POWER NEEDED", "TO UNLOCK", ""], "-w", color="red", glow=True)
    f.anchor("forest.derailer", 0, 0, 0, look="+w")


@zone.part(1690, 1770)
def canopy(b):
    f = P.frame(b)
    u0, u1, w0, w1, h = 6, 18, -32, -12, 6
    f.floor(4, 19, -34, -10, 0, mix("cracked_concrete 5, oily_gravel 2, dark_concrete", scale=5))
    f.box(u0, u1, w0, w1, h, h + 1, CANOPY)
    f.fill(u0, u1, w0, w1, h, h + 2, RED, lambda u, w, v: (u - u0 < 1) | (u1 - u <= 1) | (w - w0 < 1) | (w1 - w <= 1))
    f.clear(12, u1 + 1, w0 - 1, -25, h, h + 2)                       # the south-east corner has come down
    f.fill(12, u1, w0, -25, 0, h + 1, CANOPY, lambda u, w, v: np.abs(v - (h + 0.6 - (-25 - w) * 0.95)) < 0.62)
    f.fill(u1 - 1, u1, w0, -25, 0, h + 2, RED, lambda u, w, v: np.abs(v - (h + 1.5 - (-25 - w) * 0.95)) < 0.62)
    for u in (9, 14):
        for w in (-29, -22, -15):
            if (u, w) != (14, -29):
                f.line((u, w, 0), (u, w, h - 1), "i_beam")
        for w in (-27, -19):
            if (u, w) == (14, -27):
                continue
            f.floor(u, u + 1, w - 2, w + 3, 0, "hazard_panel")
            f.prop("fuel_pump_vintage", u, w, 0, "-u" if u == 9 else "+u", mode="off")
    f.lamp(8, -21, 0, "work_light", look="-u", mode="off")
    f.anchor("forest.station_pump", 7, -19, 0, look="+u")
    f.line((14, -29, 0), (14, -29, 2), "i_beam_rusted")
    f.lamp(11, -17, h - 1, "tube_light", "ceiling", mode="fault")
    f.lamp(15, -20, h - 1, "tube_light", "ceiling", mode="on")
    f.lamp(8, -25, h - 1, "tube_light", "ceiling", mode="fault")
    f.lamp(11, -13, h - 1, "tube_light", "ceiling", mode="on")
    for u, w in ((7, -13), (16, -13), (7, -31)):                     # the red beacon that shows through the fog
        f.lamp(u, w, h + 2, "warning_beacon_red", "floor")
    f.scenery("beacon", 11, -13, h + 2.6, color="#ff2a1c", scale=1.6)
    # can 1: behind the hatchback, in front of the fallen corner
    f.prop("wrecked_hatchback", 12, -22, 0, "+w", spread=20)
    f.prop("jerrycans", 16, -23, 0, "-u", variant=0)
    f.prop("supply_crate", 16, -24, 0, "-u")
    f.anchor("forest.fuel_can_forecourt", 15, -23, 0, look="+u")
    f.decal(12, -23, 0, "oil_stain")
    f.prop("tire_stack", 17, -14, 0, variant=2)
    f.prop("steel_drum", 18, -15, 0, variant=3)
    f.prop("car_wheel", 8, -23, 0, variant=0)
    f.stain(5, 18, -33, -11, 0, 1, "oil_stain", 0.1, "floor")
    f.litter(5, 19, -34, -10, density=0.03, items=("rubble_chunks", "paper_litter", "glass_shards", "vehicle_debris"), up=3)
    f.overgrow(4, 19, -34, -10, 0, 7, "dead", 0.18)
    # price tower at the road, seen from the cab from far away
    f.line((5, -9, 0), (5, -9, 11), "i_beam_rusted")
    f.line((7, -9, 0), (7, -9, 11), "i_beam_rusted")
    f.box(4, 9, -9, -8, 7, 12, mix("container_red 3, rusted_panel, peeling_plaster 2", scale=2))
    f.sign(6, -10, 10, ["", "FUEL", "", ""], "-w", color="white", glow=True)
    f.sign(6, -10, 9, ["DIESEL", "SOLD OUT", "", ""], "-w", color="white")
    f.sign(6, -8, 10, ["", "FUEL", "", ""], "+w", color="white", glow=True)
    f.lamp(6, -9, 12, "warning_beacon_red", "floor")
    f.lamp(4, -10, 7, "emergency_lamp_red", "wall", "-w", mode="fault")
    f.scenery("beacon", 6, -9, 12.6, color="#ff2a1c", scale=1.2)


@zone.part(1700, 1790)
def shop(b):
    f = P.frame(b)
    u0, u1, w0, w1, h = 22, 34, -32, -14, 5
    f.floor(19, 38, -35, -11, 0, "cracked_concrete")
    f.shell(u0, u1, w0, w1, 0, h, SHOP_WALL)
    f.floor(u0 + 1, u1 - 1, w0 + 1, w1 - 1, 0, "station_floor")
    f.box(u0, u1, w0, w1, h - 1, h, "dirty_concrete", only="solid")
    f.box(u0, u1, w0, w1, h, h + 1, "dark_concrete")
    f.fill(u0, u1, w0, w1, h + 1, h + 2, mix("container_red 3, rusted_panel, dirty_concrete"), lambda u, w, v: (u - u0 < 1) | (u1 - u <= 1) | (w - w0 < 1) | (w1 - w <= 1))
    # shop front to the west: large panes, half of them gone, and a doorway
    f.window(u0, u0 + 1, -30, -25, 1, 4)
    f.window(u0, u0 + 1, -18, -15, 1, 4, "broken_glass")
    f.window(u0, u0 + 1, -28, -26, 1, 3, 0)
    f.clear(u0, u0 + 1, -23, -21, 0, 3)
    f.set(u0, -20, 1, "scrap_planks")
    f.set(u0, -20, 2, "scrap_planks")
    f.box(20, 22, -32, -14, h, h + 1, RED)                          # awning
    f.sign(21, -22, 4, ["", "OPEN 24 H", "", ""], "-u", kind="hanging", glow=True, color="red")
    # shelves, two aisles, the counter in the north corner
    for w in (-29, -26):
        for u in (25, 27):
            f.prop("metal_shelf", u, w, 0, "+w", only_free=True)
    f.prop("metal_shelf", 24, -18, 0, 60, only_free=True)
    f.box(24, 29, -17, -16, 0, 1, "steel_panel")
    f.set(28, -17, 1, "steel_panel_slab")
    f.prop("waiting_bench", 24, -31, 0, "+w", only_free=True)
    f.container(26, -17, 1, "barrel", [("minecraft:bread", 2)], "up")
    f.decal(23, -16, 1, "poster", "+w", variant=3)
    f.decal(26, -15, 2, "graffiti", "+w", variant=2)
    # back room behind a partition, its rear door leads to the shed yard
    f.wall((30, -31), (30, -15), 0, h - 1, "peeling_plaster", holes=[(8, 10, 0, 3)])
    f.prop("field_cot", 32, -30, 0, "+u", only_free=True)
    f.prop("supply_locker_world", 32, -16, 0, "-w", mode="on")
    f.prop("desk_wreck", 31, -27, 0, "+u", only_free=True)
    f.head(32, -28, 0, look="-u")
    f.box(31, 32, -19, -18, 0, 1, "scrap_planks")                   # somebody barricaded himself in, in vain
    f.clear(u1 - 1, u1, -26, -24, 0, 3)
    f.door(u1 - 1, -26, 0, "+u", open=True)
    f.stain(30, 36, -30, -20, 0, 2, "grime_stain", 0.45, "floor")
    f.stain(30, 33, -31, -15, 1, 4, "grime_stain", 0.16, "walls")
    f.lamp(26, -23, h - 2, "tube_light", "ceiling", mode="fault")
    f.lamp(32, -24, h - 2, "emergency_lamp_red", "ceiling", mode="fault")
    f.hole(28, w0 + 0.5, 2.0, 1.7)                                   # a third way in through the south wall
    # way up: crates and a ladder at the back, a lookout on the roof
    f.ladder(u1, -30, 0, h + 2, "+u")
    f.clear(u1 - 1, u1, -30, -29, h + 1, h + 2)
    f.barricade((23, -30), (23, -27), "sandbags_barricade", v=h + 1)
    f.prop("field_cot", 27, -29, h + 1, "+u")
    f.prop("supply_crate", 29, -27, h + 1, "-w", mode="on")
    f.anchor("forest.shop_roof", 28, -26, h + 1, look="+u")
    f.head(25, -28, h + 1, look="+w")
    f.box(29, 32, -20, -18, h + 1, h + 3, "steel_panel")
    f.pipe([(31, -23, h + 1), (31, -23, h + 3), (27, -23, h + 3)], "duct")
    f.lamp(24, -16, h + 1, "work_light", look=120, mode="off")
    f.wear(u0, u1, w0, w1, 0, h + 2, 0.25)
    f.overgrow(19, 38, -35, -11, 0, h + 2, "dead", 0.22)
    f.overgrow(26, 36, -36, -28, 0, h + 2, "infected", 0.16)
    f.litter(u0 + 1, u1 - 1, w0 + 1, w1 - 1, density=0.07, items=("paper_litter", "glass_shards", "rubble_chunks", "paper_litter"), up=3)
    f.anchor("forest.cam_station_fog", 22, -10, 10, look=205)


@zone.part(1720, 1800)
def shed(b):
    f = P.frame(b)
    u0, u1, w0, w1, h = 41, 54, -19, -7, 5
    f.floor(36, 56, -22, -5, 0, mix("oily_gravel 3, dead_soil 2, cracked_concrete"))
    f.shell(u0, u1, w0, w1, 0, h, mix("old_planks 4, scrap_planks 2", scale=3))
    f.floor(u0, u1, w0, w1, 0, mix("cracked_concrete 3, oily_gravel"))
    for u in (u0, 45, 49, u1 - 1):
        for w in (w0, w1 - 1):
            f.line((u, w, 0), (u, w, h), "creosote_timber")
    f.roof(u0, u1, w0, w1, h, 3, "corrugated_rust", ridge="u", overhang=1, gable="old_planks")
    for u in (45, 49):
        f.beam((u, w0 + 1, h - 1), (u, w1 - 2, h - 1), "creosote_timber")
    f.clear(u0, u0 + 1, -15, -11, 0, 4)                              # gate towards the shop, one leaf hangs open
    f.box(39, 41, -11, -10, 0, 4, "scrap_planks")
    f.clear(50, 52, w0, w0 + 1, 0, 3)                                # back door into the wood
    f.window(44, 48, w1 - 1, w1, 1, 3, "broken_glass")
    f.prop("wrecked_van", 46, -14, 0, "-u")
    f.prop("workbench", 50, -8, 0, "-w")
    f.prop("metal_shelf", 46, -8, 0, "-w", only_free=True)
    f.prop("supply_crate", 52, -13, 0, "-u")
    f.prop("jerrycans", 52, -12, 0, "-u", variant=0)
    f.anchor("forest.fuel_can_shed", 51, -12, 0, look="+u")
    f.prop("tire_stack", 43, -17, 0, variant=2)
    f.prop("tire_stack", 44, -18, 0, variant=1)
    f.prop("engine_block", 49, -17, 0, 30)
    f.prop("steel_drum", 42, -9, 0, variant=0)
    f.prop("steel_drum", 43, -8, 0, variant=2)
    f.line((49, -16, h - 1), (49, -16, 2), "chain")
    f.lamp(50, -10, h - 1, "lantern", "ceiling")
    f.lamp(u0 - 1, -13, 4, "emergency_lamp_flicker", "wall", "-u", mode="fault")
    f.stain(u0, u1, w0, w1, 0, 1, "oil_stain", 0.12, "floor")
    f.decal(53 - 1, -16, 2, "graffiti", "+u", variant=1)
    f.wear(u0, u1, w0, w1, 0, h, 0.3)
    f.ruin(u0, u1, w0, w1, h - 1, h + 4, 0.14)
    f.overgrow(36, 57, -23, -4, 0, h + 4, "dead", 0.2)
    # the yard between shop and shed
    f.fence([(36, -36), (57, -36), (57, -23)], 3, torn=0.4, ground=True)
    f.prop("wrecked_car", 39, -31, 0, 40)
    f.prop("wrecked_truck", 50, -29, 0, "+u", spread=15)
    f.tank(42, -31, 2.6, 4, stairs=False)
    f.prop("tire_stack", 37, -20, 0, variant=1)
    f.prop("pallet", 38, -9, 0, variant=1)
    f.prop("cable_reel", 38, -17, 0)
    lantern_post(f, 38, -22, look="+w")


@zone.part(1690, 1730)
def reserve(b):
    """The locked emergency fuel cage across the road from the pumps."""
    f = P.frame(b)
    f.floor(-11, -4, -26, -18, 0, "cracked_concrete")
    f.fence([(-10, -25), (-10, -19), (-5, -19)], 3, torn=0)
    f.fence([(-10, -25), (-5, -25)], 3, torn=0)
    f.box(-11, -4, -26, -18, 3, 4, B("corrugated_rust_slab", type="bottom"))
    for u, w in ((-10, -25), (-10, -19), (-5, -19), (-5, -25)):
        f.line((u, w, 0), (u, w, 2), "i_beam_rusted")
    f.prop("steel_drum", -9, -24, 0, variant=2)
    f.prop("steel_drum", -9, -22, 0, variant=2)
    f.prop("steel_drum", -8, -24, 0, variant=0)
    f.prop("supply_crate", -8, -20, 0, "+u", mode="off")
    f.prop("jerrycans", -8, -21, 0, "+u", variant=0)
    f.lamp(-7, -22, 2, "emergency_lamp_red", "ceiling", mode="off")
    f.anchor("forest.reserve_fuel_box", -6, -21, 0, look="-u")


@zone.part(1720, 1790)
def tanker(b):
    """A diesel tanker lies across the road north of the line. Its pump is loud."""
    f = P.frame(b)
    t = f.sub(-8, 24, 0, turn=-32)                                   # +u from the cab to the tail
    # the trailer: a lying tank on a chassis
    t.box(4, 20, -1.1, 1.1, 1, 2, "dark_steel")
    t.cylinder(4, 0, 2.1, 0, 0, mix("container_grey 5, steel_panel 2, rusted_panel", scale=4), axis="u", v=3.9, length=16)
    t.fill(4, 20, -2.3, 2.3, 3, 4, mix("container_red 4, rusted_panel", scale=2), lambda u, w, v: np.abs(w) > 1.3, only="built")
    t.box(5, 19, -0.6, 0.6, 6, 7, B("steel_grating", half="bottom"))
    for u in (8, 12, 16):
        t.set(u, 0, 6, "dark_steel")
    for u in (13.5, 16.5, 19):
        for w in (-1.7, 1.7):
            t.cylinder(u, w - 0.5, 1.15, 0, 0, "black_concrete", axis="w", v=1, length=1.0)
    t.line((4.5, -1, 0), (4.5, -1, 1), "i_beam"), t.line((4.5, 1, 0), (4.5, 1, 1), "i_beam")
    t.ladder(20.4, 0, 0, 6, "+u", back=None)
    # the tractor, knocked askew against a pine
    c = f.sub(-12, 24, 0, turn=22.5)
    c.box(-2, 5, -1.1, 1.1, 1, 2, "dark_steel")
    c.box(-2.2, 1.2, -1.8, 1.8, 1, 4, RED)
    c.clear(-1.2, 0.6, -1, 1, 2, 4)
    c.box(-2.2, 1.2, -1.8, 1.8, 4, 5, "rusted_panel_slab")
    c.window(-2.6, -1.3, -1.2, 1.2, 3, 4, "broken_glass")
    c.window(-1.2, 0.4, -2.4, 2.4, 3, 4, 0)
    c.box(-3.2, -2.2, -1.4, 1.4, 0, 1, "rusted_panel")
    for u in (-1.2, 3.6):
        for w in (-1.7, 1.7):
            c.cylinder(u, w - 0.5, 1.1, 0, 0, "black_concrete", axis="w", v=0.8, length=1.0)
    c.line((1.6, 1.6, 2), (1.6, 1.6, 6), "pipe_steel")
    f.scorch(-10, 23, 5)
    f.stain(-6, 8, 26, 38, 0, 1, "oil_stain", 0.12, "floor")
    # the pump skid on the tank's far (north-east) side, hoses to the outlet
    f.prop("diesel_generator", 3, 38, 0, "-u", mode="off")
    f.prop("work_light", 1, 40, 0, 200, mode="off")
    f.pipe([(2, 36, 0), (0, 36, 0), (0, 34, 0)], "pipe_thin")
    f.prop("steel_drum", 5, 36, 0, variant=2)
    f.prop("jerrycans", 5, 37, 0, "+w", variant=0)
    f.anchor("forest.tanker_pump", 1, 38, 0, look="+u")
    # cover for the 25 loud seconds
    f.barricade((-6, 42), (0, 44), "jersey_barrier")
    f.barricade((7, 41), (9, 36), "sandbags_barricade", rows=2)
    f.prop("wrecked_car", 9, 30, 0, 35)
    f.prop("traffic_cone", -4, 38, 0)
    f.prop("traffic_cone", 4, 20, 0, variant=1)
    f.prop("vehicle_debris", -5, 20, 0)
    c.lamp(-0.5, 0, 5, "warning_beacon_spin", "floor")
    f.anchor("forest.stalker_spawn_north", 5, 58, 0, look="-w")
    f.anchor("forest.spawn_woods_ambush", -18, 48, f.floor_at(-18, 48), look=60)


@zone.part(1660, 1730)
def cabin(b):
    f = P.frame(b)
    f.cabin(-53, -42, 4, 12, h=4, porch="-w")
    f.lamp(-50, 2, 3, "lantern", "ceiling")
    f.lamp(-47, 8, 3, "lantern", "ceiling")
    f.prop("jerrycans", -44, 3, 0, "-w", variant=0)
    f.prop("supply_crate", -43, 3, 0, "-w")
    f.anchor("forest.fuel_can_cabin", -44, 2, 0, look="+w")
    f.prop("radio_desk", -51, 9, 0, "+u", mode="fault", only_free=True)
    f.anchor("forest.ranger_radio", -49, 9, 0, look="-u")
    f.clear(-43, -42, 7, 9, 0, 2)                                    # the side door stands open
    f.prop("waiting_bench", -51, 3, 0, "-w")
    f.sign(-49, 3, 2, ["RANGER STATION", "SECTOR 4", "", ""], "-w")
    f.stain(-53, -42, 1, 12, 0, 1, "grime_stain", 0.3, "floor")
    f.decal(-46, 10, 1, "graffiti", "+w", variant=0)
    for i, (u, w) in enumerate([(-40, 9), (-40, 10), (-40, 11)]):
        f.line((u, w, 0), (u, w, 2 - i % 2), "spruce_log[axis=x]")
    f.set(-38, 5, 0, "spruce_log")
    # fire lookout: height, a view over the fog, and a way to be seen
    g = f.sub(-58, 13, 0)
    for a in (0, 4):
        for c in (0, 4):
            g.line((a, c, -1), (a, c, 12), "creosote_timber")
    for k in (3, 7):
        for p, q in (((0, 0), (4, 0)), ((0, 4), (4, 4)), ((0, 0), (0, 4)), ((4, 0), (4, 4))):
            g.beam((*p, k), (*q, k), "creosote_timber", only="air")
    g.floor(-1, 6, -1, 6, 13, "old_planks")
    g.railing(-1, 6, -1, 6, 13, mat="spruce_fence", gaps=[(5, 6, 2, 3)])
    g.shell(0, 5, 0, 5, 13, 16, "old_planks")
    g.window(-0.1, 5.1, 1, 4, 14, 15, "broken_glass")
    g.window(1, 4, -0.1, 5.1, 14, 15, 0)
    g.clear(4, 5, 2, 3, 13, 15)
    g.roof(0, 5, 0, 5, 16, 2, "scrap_planks", overhang=1)
    g.ladder(5, 2, 0, 13, "+u", back=None)
    g.fill(4, 5, 2, 3, 0, 13, "creosote_timber")
    g.lamp(2, 2, 15, "lantern", "ceiling")
    g.lamp(3, 1, 15, "flood_light", "ceiling", look="-w", mode="off")
    g.prop("work_light", 2, 1, 13, "-w", mode="off")
    g.anchor("forest.lookout_lamp", 3, 2, 13, look="-w")
    g.prop("field_cot", 1, 3, 13, "+w", only_free=True)
    # lanterns that lead from the train to the porch, every second one dead
    for i, (u, w) in enumerate([(-27, -10), (-33, -3), (-40, 0)]):
        lantern_post(f, u, w, look="+u", lit=i != 1)
    for i, (u, w) in enumerate([(-9, 14), (-20, 10), (-31, 5)]):
        lantern_post(f, u, w, look="+u", lit=i != 2)
    for i, (u, w) in enumerate([(-44, 20), (-33, 30), (-20, 35)]):
        lantern_post(f, u, w, look="-w", lit=i == 1)
    f.anchor("forest.stalker_spawn_south", -9, -64, f.floor_at(-9, -64), look="+w")


@zone.part(1660, 1730)
def garage(b):
    """A two-bay repair garage south of the reserve cage, with an office, a pit and a loft."""
    f = P.frame(b)
    u0, u1, w0, w1, h = -28, -13, -52, -38, 6
    f.floor(-13, -4, w0, w1, 0, mix("cracked_concrete 3, oily_gravel 2, dead_soil"))
    f.shell(u0, u1, w0, w1, 0, h, mix("sooty_brick 5, cracked_concrete", scale=6))
    f.floor(u0 + 1, u1 - 1, w0 + 1, w1 - 1, 0, "cracked_concrete")
    f.roof(u0, u1, w0, w1, h, 2, "corrugated_rust", ridge="u", overhang=1, gable="corrugated_steel")
    f.box(u1 - 1, u1, w0, w1, 4, 6, mix("container_blue 4, rusted_panel", scale=3))
    f.sign(u1, -45, 4, ["", "TYRES  OIL", "REPAIRS", ""], "+u", color="white")
    f.clear(u1 - 1, u1, -50, -46, 0, 4)                              # bay one is open, in bay two the shutter jams half-way
    f.clear(u1 - 1, u1, -44, -40, 0, 2)
    f.box(u1 - 1, u1, -44, -40, 2, 4, "corrugated_steel")
    f.wall((-23, w0 + 1), (-23, w1 - 2), 0, h, "peeling_plaster", holes=[(9, 11, 0, 3), (2, 6, 1, 3)])
    f.clear(u0 + 2, u0 + 4, w1 - 1, w1, 0, 3)                       # back way out, towards the train
    f.door(u0 + 2, w1 - 1, 0, "+w", open=True)
    f.box(-20, -15, -49, -47, -2, 0, 0)                              # the pit, steps at its west end
    f.floor(-20, -15, -49, -47, -2, "dark_concrete")
    f.stairs(-19, -48, -2, 2, 2, "-u", "cracked_concrete")
    f.prop("wrecked_hatchback", -17, -42, 0, "+u")
    f.prop("workbench", -21, w1 - 2, 0, "-w")
    f.prop("metal_shelf", -17, w1 - 2, 0, "-w", only_free=True)
    f.prop("tire_stack", -15, w0 + 1, 0, variant=2)
    f.prop("tire_stack", -16, w0 + 1, 0, variant=1)
    f.prop("engine_block", -20, -45, 0, 20)
    f.line((-20, -45, h - 1), (-20, -45, 2), "chain")
    f.prop("supply_locker_world", -22, -51, 0, "+w", mode="off")
    f.anchor("forest.garage_locker", -22, -49, 0, look="-w")
    f.prop("desk_wreck", -26, -48, 0, "+u", only_free=True)
    f.prop("radio_desk", -26, -44, 0, "+u", mode="off", only_free=True)
    f.prop("metal_shelf", -25, w0 + 1, 0, "+w", only_free=True)
    f.window(u0, u0 + 1, -48, -45, 1, 3, "broken_glass")
    f.floor(-23, -14, w0 + 1, -49, 4, "old_planks")                  # loft over the south wall
    f.railing(-22, -14, w0 + 1, -49, 4, "+w", mat="spruce_fence")
    f.ladder(-14 - 1, -49, 0, 5, "+w", back=None)
    f.clear(-15, -14, -49, -48, 3, 4)
    f.prop("supply_crate", -21, -51, 4, "+w", mode="on")
    f.lamp(-22, -50, 2, "tube_light", "ceiling", mode="on")
    f.prop("steel_drum", -19, -51, 4, variant=1)
    f.lamp(-18, -45, h - 1, "tube_light", "ceiling", mode="fault")
    f.lamp(-26, -45, 3, "emergency_lamp_flicker", "wall", "+u", mode="fault")
    f.lamp(u1, -39, 3, "emergency_lamp_flicker", "wall", "+u", mode="on")
    f.stain(u0, u1, w0, w1, 0, 1, "oil_stain", 0.12, "floor")
    f.litter(u0 + 1, u1 - 1, w0 + 1, w1 - 1, density=0.04, items=("paper_litter", "rubble_chunks", "vehicle_debris"), up=3)
    f.wear(u0, u1, w0, w1, 0, h + 2, 0.25)
    f.overgrow(u0 - 2, u1 + 6, w0 - 2, w1 + 2, 0, h, "dead", 0.2)


@zone.part(1700, 1760)
def substation(b):
    """Transformers behind a fence, with a switch hut. Feeds the station."""
    f = P.frame(b)
    f.floor(-26, -11, 16, 28, 0, mix("oily_gravel 3, dead_soil"))
    f.fence([(-26, 16), (-26, 27), (-12, 27), (-12, 16), (-17, 16)], 3, torn=0.3, wire=True)
    f.fence([(-20, 16), (-26, 16)], 3, torn=0.2, wire=True)
    f.prop("transformer", -23, 24, 0, "-w", mode="off")
    f.prop("transformer", -19, 24, 0, "-w", mode="off")
    f.shell(-17, -12, 21, 27, 0, 4, "dirty_concrete", ceil="dark_concrete")
    f.clear(-17, -16, 23, 25, 0, 3)
    f.prop("breaker_console", -13, 25, 0, "-u", mode="off")
    f.prop("server_rack", -15, 26, 0, "-w", mode="off")
    f.lamp(-15, 22, 2, "emergency_lamp_red", "ceiling", mode="on")
    f.lamp(-14, 24, 2, "tube_light", "ceiling", mode="off")
    f.lamp(-16, 26, 4, "warning_beacon_red", "floor")
    f.sign(-18, 22, 2, ["", "SUBSTATION", "", ""], "-u", color="white", glow=True)
    f.anchor("forest.substation_breaker", -15, 24, 0, look="+u")
    f.decal(-18, 25, 1, "metal_sign", "+u", variant=2)
    for u in (-24, -20):
        f.line((u, 26, 0), (u, 26, 7), "i_beam")
    f.beam((-24, 26, 7), (-20, 26, 7), "i_beam")
    f.cable((-24, 26, 6), (-24, 24, 2), 0)
    f.cable((-20, 26, 6), (-20, 24, 2), 0)
    f.scenery("arc", -20, 25, 2.5, chance=0.03)
    f.wear(-26, -11, 16, 28, 0, 5, 0.3)
    f.overgrow(-27, -10, 15, 29, 0, 5, "dead", 0.2)


@zone.part(1740, 1790)
def camper(b):
    """Somebody camped here after the station closed."""
    f = P.frame(b)
    f.box(15, 23, 40, 44, 0, 1, "dark_steel")
    f.shell(15, 23, 40, 44, 1, 4, mix("light_gray_concrete 3, dirty_concrete 2, peeling_plaster 3", scale=3), ceil="dirty_concrete")
    f.box(15, 23, 40, 41, 2, 3, mix("container_blue 3, rusted_panel"), only="solid")
    f.clear(18, 20, 40, 41, 1, 3)
    f.set([18, 19], [39, 39], [0, 0], "old_planks_slab")
    f.prop("supply_crate", 17, 42, 1, "+u", mode="on")
    f.anchor("forest.camper", 19, 42, 1, look="-u")
    f.window(20, 22, 40, 41, 2, 3, "glass_pane")
    f.window(15, 16, 41.5, 42.5, 2, 3, "broken_glass")
    f.prop("field_cot", 21, 42, 1, "+u", only_free=True)
    f.container(16, 42, 1, "barrel", [("minecraft:bread", 3)], "up")
    f.lamp(19, 42, 3 - 1, "lantern", "ceiling")
    f.slab(16, 21, 38, 40, 3, "old_planks", "top")
    f.line((16, 38, 0), (16, 38, 2), "spruce_fence")
    f.line((20, 38, 0), (20, 38, 2), "spruce_fence")
    f.set(14, 36, 0, B("campfire", lit=False))
    f.set([12, 14], [36, 38], [0, 0], "spruce_log[axis=x]")
    f.head(12, 38, 0, look="+u")
    f.stain(17, 21, 37, 43, 0, 2, "grime_stain", 0.14, "floor")
    f.overgrow(14, 24, 39, 45, 0, 5, "dead", 0.2)
