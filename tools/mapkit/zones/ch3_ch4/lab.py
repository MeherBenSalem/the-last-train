"""The laboratory below Checkpoint 07. All coordinates are those of plan.YARD; the floor lies 8 below the yard.

    corridor (u -50..8, w -36..-32) - north of it the vent room, the examination room and the stairwell up to the yard
    containment hall (u -44..-6, w -64..-38, 9 high) - the arena of the Brute: 8 pillars, cells on the south wall, a gallery on the north wall
    east: generator room and, behind the hall, the vault; west: loading bay with a wide ramp back up to the yard
"""
from .base import *
from . import plan

F = plan.LAB
TILE = mix("lab_tile 5, lab_tile_broken 2", scale=5, grain=0.4)
FLOOR = mix("lab_tile 4, lab_tile_broken 2, dirty_concrete", scale=5, grain=0.4)
HALL_FLOOR = mix("dirty_concrete 5, cracked_concrete 3, lab_tile_broken", scale=6)
#        u0   u1   w0   w1   height lining  floor
ROOMS = {
    "corridor": (-50, 8, -36, -32, 4, TILE, FLOOR),
    "vent": (-50, -39, -30, -25, 4, DARK_WALL, "dark_concrete"),
    "exam": (-35, -18, -30, -24, 4, TILE, FLOOR),
    "stair": (-9, -6, -32, -23, 4, WALL, "dirty_concrete"),
    "generator": (-3, 11, -50, -38, 6, WALL, "tread_plate"),
    "hall": (-44, -6, -64, -38, 9, WALL, HALL_FLOOR),
    "vault": (0, 13, -63, -53, 4, "steel_panel", "tread_plate"),
    "loading": (-60, -46, -46, -36, 6, WALL, "cracked_concrete"),
}


@zone.part(2330, 2445)
def laboratory(b):
    f = plan.YARD.frame(b)
    for u0, u1, w0, w1, h, wall, _ in ROOMS.values():
        f.box(u0 - 2, u1 + 2, w0 - 2, w1 + 2, F - 2, F + h + (1 if h == 9 else 2), "dark_concrete")
    for u0, u1, w0, w1, h, wall, _ in ROOMS.values():
        f.box(u0 - 1, u1 + 1, w0 - 1, w1 + 1, F, F + h, wall)
    for u0, u1, w0, w1, h, _, floor in ROOMS.values():
        f.clear(u0, u1, w0, w1, F, F + h)
        f.floor(u0, u1, w0, w1, F, floor)
    openings(f)
    entrance(f)
    corridor(f)
    f.clear(-10, -6, -36, -31, F + 3, F + 7)                           # the Brute follows people up these stairs: room for its head
    f.box(-11, -4, -37, -31, F + 7, F + 8, "dark_concrete")
    hall(f)
    generator(f)
    vault(f)
    loading(f)
    breach(f)


def breach(f):
    """The floor of the supply bunker has broken into the vent room: steps of rubble, the short way up for whatever comes out of the shaft."""
    f.box(-46, -40, -25, -16, F, -1, "broken_concrete")
    f.box(-45, -41, -22, -17, -1, 0, "tread_plate")
    f.stairs(-42, -25, F, 8, 3, "+w", "cracked_concrete", clear=4)
    f.barricade((-41, -22), (-41, -19), "sandbags_barricade", gap=0)
    f.lamp(-45, -24, F + 5, "emergency_lamp_flicker", "wall", "+u")


def openings(f):
    for u0, u1, w0, w1, h in ((-46, -43, -32, -30, 3), (-25, -23, -32, -30, 3),        # corridor to vent and examination room
                              (-41, -35, -38, -36, 4), (-14, -7, -38, -36, 4),          # corridor to hall, both ends of the gallery
                              (3, 6, -38, -36, 3), (-6, -3, -46, -42, 3),               # corridor and hall to generator: too low for the Brute, it got lost in there
                              (-6, 0, -60, -56, 4), (-46, -44, -45, -39, 5)):           # hall to vault and to the loading bay
        f.clear(u0, u1, w0, w1, F, F + h)
        f.floor(u0, u1, w0, w1, F, "dark_concrete")
    # frames of hazard stripes around the wide ones
    for u, w0, w1, h in ((-46, -46, -38, 5), (-5, -61, -55, 4)):
        f.fill(u, u + 1, w0, w1, F, F + h + 1, "hazard_panel", lambda a, b, v: (b - w0 < 1) | (w1 - b <= 1) | (v > F + h))


def entrance(f):
    """The floodlit stairwell: a concrete head in the yard, open towards the train."""
    f.shell(-11, -4, -33, -20, 0, 5, WALL, inside=0)
    f.box(-12, -3, -34, -19, 5, 6, "dark_concrete")
    f.box(-12, -3, -20, -19, 4, 5, "hazard_panel")
    f.clear(-10, -5, -21, -19, 0, 4)
    f.floor(-10, -5, -23, -18, 0, "tread_plate")
    f.stairs(-7, -31, F, 8, 3, "+w", "dirty_concrete")
    for i in range(8):                                                # headroom along the flight
        f.clear(-9, -6, -31 + i, -30 + i, F + i + 1, min(F + i + 8, 4))
    f.box(-10, -9, -32, -23, 0, 1, "steel_panel")
    f.box(-6, -5, -32, -23, 0, 1, "steel_panel")
    f.floor(-10, -5, -32, -31, 0, "dark_concrete")
    f.sign(-8, -19, 4, ["", "SUBLEVEL 1", "LABORATORY", ""], "+w", glow=True, color="white")
    f.decal(-12, -20, 2, "metal_sign", "+u", variant=1)
    f.lamp(-11, -19, 4, "flood_light", look="+w")
    f.lamp(-4, -19, 4, "flood_light", look="+w")
    f.lamp(-8, -24, 4, "tube_light", "ceiling", mode="on")
    f.lamp(-9, -28, F + 6, "emergency_lamp_red", "wall", "+u")
    f.lamp(-12, -19, 6, "warning_beacon_red", "floor")
    f.lamp(-4, -19, 6, "warning_beacon_red", "floor")
    f.barricade((-14, -17), (-11, -15), "sandbags_barricade", rows=2)
    f.barricade((-3, -15), (0, -17), "sandbags_barricade", rows=2)
    f.prop("work_light", -13, -18, 0, 140, mode="on")
    f.stain(-11, -4, -32, -16, -8, 1, "grime_stain", 0.25, "floor")
    f.anchor("military.lab_entrance", -8, -19, 0, look="-w")


def corridor(f):
    for i, u in enumerate(range(-48, 8, 7)):
        f.lamp(u, -34, F + 3, "tube_light", "ceiling", mode=("on", "fault", "on", "off", "fault")[i % 5])
    f.path([(-49, -33, F + 3), (7, -33, F + 3)], "pipe_thin")
    f.path([(-49, -36, F + 3), (-42, -36, F + 3)], "pipe_steel")
    f.path([(-34, -36, F + 3), (-15, -36, F + 3)], "pipe_steel")
    # looking into the hall from the corridor
    f.window(-31, -20, -37, -36, F + 1, F + 3, "industrial_window")
    f.window(-31, -20, -38, -37, F + 1, F + 3, 0)
    f.window(-28, -26, -37, -36, F + 1, F + 3, "broken_glass")
    f.decal(-15, -33, F + 1, "graffiti", "+w", variant=4)
    f.decal(-37, -33, F + 1, "graffiti", "+w", variant=2)
    f.decal(1, -33, F + 1, "metal_sign", "+w", variant=2)
    f.sign(2, -33, F + 2, ["", "GENERATOR", ">>>", ""], "-w", color="white")
    f.sign(-12, -33, F + 2, ["CONTAINMENT", "AUTHORIZED", "PERSONNEL ONLY", ""], "-w", color="red")
    f.prop("waiting_bench", -17, -33, F, "-w", only_free=True)
    f.prop("supply_locker_world", 7, -34, F, "-u", mode="on")
    f.prop("steel_drum", 7, -36, F, variant=2)
    f.prop("field_cot", -29, -33, F, "+u", only_free=True)
    f.head(-31, -33, F, look="+u")
    f.stain(-50, 8, -36, -32, F, F + 1, "grime_stain", 0.22, "floor")
    f.litter(-49, 7, -35, -33, v=F, density=0.05, items=("paper_litter", "glass_shards", "paper_litter", "rubble_chunks"), up=2)
    # vent room: what comes out of the shaft
    f.box(-51, -50, -29, -26, F, F + 3, 0)
    f.box(-54, -51, -29, -26, F, F + 3, 0)
    f.box(-54, -50, -29, -26, F - 1, F, "infected_flesh")
    f.overgrow(-54, -38, -31, -24, F, F + 4, "infected", 0.55)
    f.pipe([(-48, -26, F + 3), (-40, -26, F + 3), (-40, -26, F)], "duct")
    f.prop("steel_drum", -40, -29, F, variant=2)
    f.lamp(-44, -28, F + 3, "emergency_lamp_red", "ceiling", mode="fault")
    f.anchor("military.spawn_lab_infected", -47, -28, F, look="+u")
    # examination room
    for u in (-33, -28, -21):
        f.prop("desk_wreck", u, -25, F, "-w", only_free=True)
    f.prop("control_console", -31, -29, F, "+w", mode="fault", only_free=True)
    f.prop("server_rack", -19, -25, F, "-w", mode="fault")
    f.prop("server_rack", -20, -25, F, "-w", mode="off")
    f.prop("field_cot", -26, -27, F, "+u", only_free=True)
    f.prop("field_cot", -22, -27, F, "+u", only_free=True)
    f.prop("metal_shelf", -34, -29, F, "+w", only_free=True)
    f.lamp(-30, -27, F + 3, "tube_light", "ceiling", mode="on")
    f.lamp(-22, -27, F + 3, "tube_light", "ceiling", mode="fault")
    f.decal(-27, -25, F + 1, "poster", "+w", variant=1)
    # the office end: desk, crate, and a window through the corridor into the hall
    f.clear(-32, -27, -32, -30, F + 1, F + 3)
    f.window(-32, -27, -31, -30, F + 1, F + 3, "industrial_window")
    f.prop("supply_crate", -31, -25, F, "-w", mode="on")
    f.sign(-22, -33, F + 2, ["", "OFFICE", "SPECIMENS", ""], "-w", color="white", glow=True)
    f.anchor("military.lab_office", -31, -27, F, look="+w")
    f.stain(-35, -18, -30, -24, F, F + 2, "grime_stain", 0.3, "floor")


def hall(f):
    u0, u1, w0, w1, h = -44, -6, -64, -38, 9
    top = F + h                                                       # underside of the roof, one above the yard
    # pillars the Brute can run down: free-standing, 2 x 2
    for u in (-38, -29, -20, -11):
        for w in (-47, -54):
            f.box(u, u + 2, w, w + 2, F, top, mix("cracked_concrete 4, dirty_concrete 2", scale=3))
            f.box(u, u + 2, w, w + 2, F, F + 1, "hazard_panel")
    # roof: ribs and long skylights that glow in the yard
    f.box(u0 - 2, u1 + 2, w0 - 2, w1 + 2, top, top + 1, "dark_concrete")
    f.fill(u0 - 2, u1 + 2, w0 - 2, w1 + 2, 0, top + 1, WALL, lambda u, w, v: (u < u0) | (u > u1) | (w < w0) | (w > w1))
    for u in (-42, -33, -24, -15):
        f.box(u, u + 5, -53, -48, top, top + 1, "gray_stained_glass")
        f.fill(u - 1, u + 6, -54, -47, top + 1, top + 2, B("dark_steel_slab", type="bottom"), lambda a, b, v, u=u: (a < u) | (a > u + 5) | (b < -53) | (b > -48))
        f.fill(u, u + 5, -53, -48, top, top + 1, "dark_steel", lambda a, b, v: np.abs(b + 50.5) < 0.6)
    f.clear(-31, -28, -50, -48, top, top + 1)                         # one is smashed: a rope of cables and a ladder lead down to the gallery
    f.set([-31, -28], [-50, -48], [top, top], "broken_glass")
    # cells along the south wall, glass fronts; the middle one is burst
    for u in (-38, -30, -20, -12):
        f.box(u, u + 1, w0, w0 + 5, F, F + 5, "steel_panel")
    f.box(u0, u1, w0, w0 + 5, F + 5, F + 6, "steel_panel")
    f.box(u0, u1, w0 + 4, w0 + 5, F + 4, F + 6, "hazard_panel")
    for a, c in ((-44, -38), (-37, -30), (-19, -12), (-11, -6)):
        f.box(a, c, w0 + 4, w0 + 5, F, F + 1, "steel_panel")
        f.box(a, c, w0 + 4, w0 + 5, F + 1, F + 4, "light_blue_stained_glass_pane")
        f.lamp((a + c) // 2, w0 + 2, F + 4, "tube_light", "ceiling", mode="fault")
    f.clear(-9, -7, w0 + 4, w0 + 5, F, F + 3)
    f.clear(-42, -40, w0 + 4, w0 + 5, F, F + 3)
    f.prop("bio_containment_pod", -34, w0 + 1, F, "+w", mode="on")
    f.prop("bio_containment_pod", -16, w0 + 1, F, "+w", mode="on")
    f.prop("bio_containment_pod", -41, w0 + 1, F, "+w", mode="fault")
    f.prop("bio_containment_pod", -9, w0 + 1, F, "+w", mode="fault")
    # the burst cell
    f.box(-29, -20, w0 + 4, w0 + 5, F, F + 1, "steel_panel")
    f.clear(-28, -21, w0 + 4, w0 + 5, F, F + 5)
    f.set([-29, -21, -29], [w0 + 4] * 3, [F + 1, F + 1, F + 2], "broken_glass")
    f.box(-29, -20, w0, w0 + 4, F - 1, F, mix("infected_flesh 2, lab_tile_broken 3, dark_concrete"))
    f.stain(-32, -17, w0, w0 + 12, F, F + 1, "glass_shards", 0.4, "floor")
    f.stain(-30, -19, w0, w0 + 14, F, F + 2, "grime_stain", 0.35, "floor")
    f.overgrow(-30, -19, w0, w0 + 6, F, F + 5, "infected", 0.5)
    f.beam((-28, w0 + 5, F), (-26, w0 + 7, F + 1), "i_beam_rusted")
    f.lamp(-27, w0 + 5, F + 6, "warning_beacon_red", "floor")
    f.lamp(-22, w0 + 5, F + 6, "warning_beacon_red", "floor")
    f.line((-21, w0, F + 4), (-21, w0, F + 2), "chain")
    f.anchor("military.brute_containment", -25, w0 + 2, F, look="+w")
    # the gallery over the windows of the corridor: a view, cover from below, two ways up
    g = F + 4
    f.floor(-34, -16, -41, -38, g, B("steel_grating", half="top"))
    f.railing(-34, -16, -41, -38, g, "-w", gaps=[(-26, -24, -41, -40)])
    for u in (-34, -25, -17):
        f.line((u, -41, F), (u, -41, g - 2), "i_beam_rusted")
    f.stairs(-12, -40, F, 4, 2, "-u", "steel_panel", solid=False)
    f.ladder(-35, -39, F, g, "-u", back=None)
    f.set(-35, -39, [F, F + 1, F + 2, F + 3], B("steel_ladder", facing=f.face("-u")))
    f.box(-34, -33, -39, -38, F, g, "i_beam_rusted")
    f.prop("control_console", -29, -39, g, "-w", mode="fault", only_free=True)
    f.prop("supply_crate", -21, -39, g, "-w", mode="on")
    f.prop("server_rack", -32, -39, g, "-w", mode="fault")
    # from the gallery up through the smashed skylight
    f.line((-30, -49, top + 1), (-30, -49, F + 5), "chain")
    # cover on the floor, never closed
    f.barricade((-34, -51), (-31, -51), "jersey_barrier")
    f.barricade((-16, -50), (-14, -50), "jersey_barrier")
    f.prop("supply_crate", -24, -49, F, 30)
    f.prop("steel_drum", -23, -49, F, variant=2)
    f.prop("desk_wreck", -9, -51, F, "+w", only_free=True)
    f.prop("metal_shelf", -43, -52, F, "+u", only_free=True)
    f.prop("control_console", -8, -40, F, "-u", mode="fault", only_free=True)
    f.prop("cable_reel", -42, -57, F)
    # light: cold tubes between the pillars, one row dying
    for u in (-41, -33, -24, -15, -8):
        f.lamp(u, -45, top - 1, "tube_light", "ceiling", mode="on" if u in (-33, -8) else "fault")
        f.lamp(u, -56, top - 1, "tube_light", "ceiling", mode="on" if u in (-41, -15) else "fault")
    f.lamp(-44, -40, F + 4, "emergency_lamp_red", "wall", "+u")
    f.lamp(-7, -53, F + 4, "emergency_lamp_red", "wall", "-u")
    f.path([(-43, -42, top - 1), (-7, -42, top - 1)], "pipe_steel")
    f.path([(-43, -58, top - 1), (-7, -58, top - 1)], "duct")
    f.wear(u0 - 1, u1 + 1, w0 - 1, w1 + 1, F - 1, top, 0.2)
    f.stain(u0, u1, w0 + 5, w1, F, F + 1, "grime_stain", 0.12, "floor")
    f.litter(u0 + 1, u1 - 1, w0 + 6, w1 - 3, v=F, density=0.02, items=("paper_litter", "glass_shards", "rubble_chunks"), up=2)
    f.anchor("military.cam_brute_breach", -25, -44, F + 1.4, look="-w")


def generator(f):
    f.prop("diesel_generator", 3, -46, F, "+w", mode="off")
    f.prop("diesel_generator", 8, -46, F, "+w", mode="off")
    f.prop("breaker_console", 0, -49, F, "+w", mode="off")
    f.prop("breaker_console", 2, -49, F, "+w", mode="off")
    f.prop("control_console", 5, -49, F, "+w", mode="off", only_free=True)
    f.anchor("military.generator_switch", 1, -47, F, look="-w")
    f.pipe([(3, -45, F + 3), (3, -39, F + 3), (10, -39, F + 3), (10, -39, F)], "pipe_yellow", valves=5)
    f.pipe([(8, -47, F + 2), (8, -47, F + 5), (-2, -47, F + 5)], "pipe_rusted")
    f.scenery("machine", 10, -44, F + 4, look="-u", type="fan", speed=0.4)
    for u, w, v in ((10, -49, 2), (10, -48, 0), (9, -39, 0), (-2, -40, 2)):
        f.prop("steel_drum", u, w, F, variant=v)
    f.prop("workbench", 0, -39, F, "-w", only_free=True)
    f.lamp(4, -43, F + 5, "tube_light", "ceiling", mode="on")
    f.lamp(-1, -43, F + 5, "emergency_lamp_red", "ceiling", mode="on")
    f.lamp(9, -43, F + 5, "tube_light", "ceiling", mode="fault")
    f.lamp(-1, -48, F + 5, "emergency_lamp_red", "ceiling", mode="on")
    f.lamp(9, -48, F + 5, "tube_light", "ceiling", mode="fault")
    f.stain(-3, 11, -50, -38, F, F + 1, "oil_stain", 0.15, "floor")
    f.decal(1, -39, F + 2, "metal_sign", "+w", variant=2)
    f.wear(-4, 12, -51, -37, F, F + 6, 0.2)


def vault(f):
    """Behind the hall, through a door as thick as a man is tall."""
    f.box(-5, 0, -61, -60, F, F + 5, "dark_steel")
    f.box(-5, 0, -56, -55, F, F + 5, "dark_steel")
    f.box(-5, 0, -60, -56, F + 4, F + 5, "dark_steel")
    face = f.face("-u")
    for k in range(4):                                                # the leaf stands open against the wall of the hall
        f.set(-7, -56 + k % 2, F + k // 2, B("blast_gate_heavy", facing=face, variant=k))
        f.set(-7, -54 + k % 2, F + k // 2, B("blast_gate_heavy", facing=face, variant=k))
    f.lamp(-2, -58, F + 3, "warning_beacon_spin", "ceiling", mode="on")
    f.prop("supply_crate", 6, -59, F, "-u", mode="off")
    f.prop("supply_crate", 6, -58, F, "-u", mode="off")
    f.prop("supply_crate", 6, -57, F, "-u", mode="off")
    f.set([6, 6], [-59, -58], [F + 1, F + 1], B("supply_crate", facing=f.face("-u")))
    f.anchor("military.lab_vault", 5, -58, F, look="+u")
    for w, look in ((-63, "+w"), (-54, "-w")):
        for u in (2, 5, 8):
            f.prop("metal_shelf", u, w, F, look, only_free=True)
    for u in (10, 12):
        f.prop("supply_locker_world", u, -54, F, "-w", mode="off")
    f.prop("bio_containment_pod", 11, -58, F, "-u", mode="on")
    f.prop("server_rack", 12, -62, F, "-u", mode="on")
    f.prop("server_rack", 12, -61, F, "-u", mode="on")
    f.lamp(3, -58, F + 3, "tube_light", "ceiling", mode="on")
    f.lamp(9, -58, F + 3, "tube_light", "ceiling", mode="on")


def loading(f):
    """The way out for vehicles, for the crew, and for what follows it: a ramp 6 wide from the bay up to the yard."""
    r = f.sub(-54, -37, F, turn=-90)                                  # its +u is north, +w is west
    r.box(0, 19, -1, 7, -1, 9, WALL)
    r.clear(0, 17, 0, 6, 0, 9)
    r.ramp(0, 16, 0, 6, 0, 8, "cracked_concrete")
    r.clear(16, 19, 0, 6, 8, 13)
    r.floor(16, 19, 0, 6, 8, "tread_plate")
    r.box(0, 8, -1, 7, 6, 8, "dark_concrete", only="solid")
    r.clear(8, 19, 0, 6, 8, 12)
    r.box(5, 9, -1, 7, 8, 9, "hazard_panel", only="solid")
    r.railing(8, 19, 6, 7, 9, "-w", mat="railing")
    r.railing(8, 19, -1, 0, 9, "+w", mat="railing")
    r.lamp(3, 0, 4, "emergency_lamp_red", "wall", "+w")
    r.lamp(10, 5, 5, "emergency_lamp_flicker", "wall", "-w", mode="fault")
    r.scorch(12, 3, 3)
    f.prop("wrecked_truck", -56, -43, F, "+u", spread=10)
    f.prop("pallet", -48, -45, F, variant=0)
    f.prop("supply_crate", -48, -44, F, "-u", mode="on")
    f.prop("steel_drum", -50, -46, F, variant=0)
    f.prop("jerrycans", -51, -46, F, "+w", variant=0)
    f.lamp(-53, -41, F + 5, "tube_light", "ceiling", mode="on")
    f.lamp(-49, -41, F + 5, "tube_light", "ceiling", mode="fault")
    f.stain(-60, -46, -46, -36, F, F + 1, "oil_stain", 0.12, "floor")
    f.litter(-59, -47, -45, -37, v=F, density=0.04, up=2)
