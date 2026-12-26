"""A small stretch that uses every function of the builder once: examples to copy from, and the test piece of the engine. Not part of the adventure.

    python tools/mapkit/preview.py showcase --top
"""
from mapkit import *

zone = Zone("showcase", 975, 1090)

CONCRETE = mix("dirty_concrete 5, cracked_concrete 3, dark_concrete, broken_concrete")
YARD = mix("oily_gravel 4, gravel 2, cracked_concrete, dead_soil")


# ---- ground ----

@zone.ground()
def valley(t):
    t.hills(start=60, height=34, scale=70, reach=80)
    t.paint(mix("dead_soil 3, coarse_dirt 2, grass_block 2", scale=9), under="dirt")
    t.rock("grey", steep=1.3)
    yard = t.level(0, 975, 1020, 5, 42, soft=5, wobble=2)          # a works yard on the left, flush with the rails
    t.paint(YARD, yard, under="gravel")
    t.shoulder(0, yard)
    t.gorge(1024, 1052, depth=26, soft=8)                          # the bridge crosses it
    t.water(48, t.within(1020, 1056))
    t.cliff(-46, 16, width=5, s0=975, s1=1022)                      # a rock face on the right
    t.craters(spacing=26, r=4, depth=2, where=(t.side < -8) & (t.side > -44))
    t.disc(1000, 75, 8, -5, soft=5)                                # a pit
    t.ditch(-9, depth=1, width=2, s1=1020)
    t.layer("ash_layer", 0.35 + 0.35 * t.noise(9, 2, 4), where=t.noise(24, 2, 3) > 0.15)
    t.level(0, 982, 1018, 66, 92, soft=4)                          # a flat place behind the siding
    t.h += 16 * t.within(1064, 1100, soft=4) * (t.a < 40) + 3 * t.noise(20) * (t.s > 1064)   # any formula on h works too
    t.tunnel(1066, 1090)                                           # the line goes through this hill
    t.terraces(4, where=t.side < -60)                              # rock steps
    t.set_biome("swamp", t.side > 0)


# ---- the yard on the left ----

@zone.part(975, 1022)
def works(b):
    f = b.frame(976, 14, 0, turn="grid")                           # square to the compass: clean walls and stairs
    f.hall(0, 26, 0, 17, 9, bay=6, rise=4, open_u0=7, open_u1=7)
    f.catwalk(2, 24, 13, 15, 6, rail="-w-u+u", hang=9)
    end = f.stairs(8, 3, 0, 5, 2, "+u", "cracked_concrete")
    f.floor(13, 19, 2, 6, 5, "steel_grating")
    f.railing(13, 19, 2, 6, 5, "+u+w")
    f.ladder(23, 15, 0, 6, "-u", back="i_beam_rusted")
    f.gantry(3, 7, 1, 16, 6, mat="i_beam_yellow", girder=1, hook=3)
    f.prop("workbench", 10, 15, 0, "-w")
    f.prop("metal_shelf", 14, 15, 0, "-w")
    f.prop("diesel_generator", 19, 9, 0, "-u", mode="on")
    f.prop("breaker_console", 25, 5, 0, "-u", mode="fault")
    f.lamp(12, 8, 8, "tube_light", "ceiling")
    f.lamp(20, 1, 3, "emergency_lamp_flicker", "wall", "+w")
    f.pipe([(1, 1, 0), (1, 1, 6), (12, 1, 6), (12, 1, 2)], "pipe_yellow", valves=6)
    f.cable((2, 8, 8), (24, 8, 8), sag=2)
    f.truss((1, 4, 7), (24, 4, 7), 1)
    f.decal(9, 1, 2, "metal_sign", "-w", variant=2)
    f.sign(5, 1, 2, ["BAY 2", "KEEP CLEAR"], "+w")
    f.container(22, 1, 0, "barrel", [("minecraft:bread", 2)], "up")
    f.hole(25, 12, 3, 2.6)
    f.wear(0, 26, 0, 17, 0, 9, 0.3)
    f.ruin(0, 26, 0, 17, 4, 14, 0.18, lean="+u")
    f.overgrow(0, 26, 0, 17, 0, 9, "dead", 0.25)
    f.stain(0, 26, 0, 17, 0, 3, "oil_stain", 0.12, "floor")
    f.litter(1, 25, 1, 16, density=0.03)
    f.anchor("depot.tool_bench", 11, 13, 0, look="+w")


@zone.part(975, 1022)
def trackside(b):
    t = b.track(0)                                                 # follows the curve: u = s, w = side
    b.platform(984, 1010, 4.6, 9)                                # level with the doors of the train
    t.fence([(976, 11), (1020, 11)], 3, torn=0.4, wire=True)
    t.sub(990, 7, 0).prop("waiting_bench", 0, 0, 0, "-w")
    t.sub(998, 8, 0).streetlight(0, 0, 0, 6, "-w")
    f = b.frame(1012, 24, 0)                                       # turned with the track
    f.tank(0, 14, 4.5, 8)
    f.tank(4, 4, 3, 6, burst=True, mat="steel_panel")
    f.barricade((-4, -6), (6, -6), "sandbags_barricade", rows=2)
    f.barricade((-4, -9), (6, -9), "jersey_barrier")
    f.watchtower(2, -4 + 16 + 12, 8)
    f.stairs(-6, 6, 0, 3, 3, "+w", "cracked_concrete")             # in a turned frame: a slab ramp of steps
    f.box(-6.5, -2, 12, 16, 2, 3, "cracked_concrete")
    f.freight_container(-10, 0, 0, 8, "red")
    b.track(0).siding([(976, 58), (1018, 58)])
    b.frame(980, 56.5, 0).wagon(0, 0, 0, "box")
    b.frame(996, 56.5, 0).wagon(0, 0, 0, "tank", color="container_grey")


@zone.part(975, 1022)
def right_side(b):
    f = b.frame(984, -30, "ground", turn="grid")
    f.building(0, 14, 0, 11, 5, "brick", roof="flat", door="+w")
    f.ruin(0, 14, 0, 11, 6, 24, 0.55)
    f.scorch(18, 5, 5)
    f.pile(18, 4, 4, 2.5)
    f.overgrow(0, 14, 0, 11, 0, 12, "infected", 0.25)
    c = b.frame(1008, -24, "ground", turn=20)
    c.cabin(-5, 5, -4, 3, porch="+w")
    b.road([(970, -16), (990, -15), (1005, -14), (1022, -17)], width=6, kerb=None)
    g = b.track(-1).sub(996, -15, 0)
    g.prop("wrecked_car", 0, 0, 0, "+u", spread=50)
    g.prop("wrecked_van", 9, 1, 0, 200)
    b.frame(980, -20, "ground").billboard(0, 0, 0, 9, 4, 4, "+w", ["EVACUATE", "ZONE 7"])
    p = b.frame(978, -62, "ground")
    q = b.frame(1018, -60, "ground")
    b.cables(p.pylon(0, 0, 20), q.pylon(0, 0, 18), sag=4)
    b.frame(1016, -36, "ground").chimney(0, 0, 26, broken=4)
    b.poles(975, 1022, -8, every=15, h=7)


@zone.part(980, 1020)
def shapes(b):
    f = b.frame(984, 70, 0, turn="grid")                           # the plain shapes
    f.floor(0, 32, 0, 20, 0, CONCRETE)                             # v is the walking height: the floor lies below it
    f.box(1, 5, 1, 4, 0, 3, "container_blue")
    f.shell(7, 13, 1, 7, 0, 4, "dirty_concrete")                   # walls, floor and ceiling
    f.door(9, 6, 0, "+w", open=True)
    f.window(7, 8, 3, 5, 1, 3)
    f.wall((15, 1), (24, 4), 0, 3, "sooty_brick")                 # at any angle
    f.walls([(15, 6), (20, 6), (20, 10)], 0, 2, "broken_concrete")
    f.windows((15, 1), (24, 4), 1, 2, width=1, gap=2)
    f.cylinder(27, 4, 2.5, 0, 5, "steel_panel", hollow=1)
    f.cylinder(2, 9, 1.5, 0, 0, "container_grey", axis="u", v=1, length=8)
    f.ball(4, 15, 0, 3.5, "cracked_concrete", hollow=1)            # a dome
    f.cone(12, 14, 3.5, 0.5, 0, 5, "rubble")
    f.ramp(16, 24, 13, 16, 0, 4, "cracked_concrete")               # 1 in 2: walked without jumping
    f.slab(24, 28, 13, 16, 4, "cracked_concrete", "top")
    f.beam((24, 18, 0), (30, 12, 6), "i_beam_rusted")
    f.beam_round((26, 9, 1), (31, 14, 5), 1, "steel_panel")
    f.path([(15, 18, 0), (18, 18, 3), (22, 18, 1)], "cable_bundle", sag=1)
    f.post(29, 1, 5)
    f.roof(25, 32, 0, 3, 5, 2, "corrugated_rust", kind="shed")
    f.head(6, 6, 0, look="+w")
    f.scenery("fire", 12, 9, 0, radius=1, smoke=True)              # living scenery, drawn by the effects
    f.scenery("lamp", 29, 2, 4, color="#ffd9a0", flicker=0.5)
    g = b.frame(1000, 95, "ground")
    g.shed(-4, 5, -2, 4)
    e = b.track(0).sub(1018, 58, 0)
    e.prop("buffer_stop", 0, 0, 0, "-u")


@zone.part(1060, 1090)
def hill(b):
    b.tunnel(1066, 1090, lamps=8, portals=(True, False))


# ---- the gorge ----

@zone.part(1020, 1060)
def crossing(b):
    b.bridge(1022, 1056, kind="steel", pier_every=17)
    b.pier(1030, kind="concrete")
    f = b.frame(1056, 20, "ground", turn=-30)
    f.tent(0, 0)
    b.tree(1058, 30, "oak")
    b.rocks(1020, 1085, -80, 80, spacing=12, size=(1, 2.6))


@zone.part(975, 1090)
def green(b):
    b.forest(975, 1090, -150, -48, {"pine": 5, "tall_pine": 2, "dead_pine": 3, "snag": 1, "log": 1, "stump": 1}, spacing=6, density=0.9)
    b.forest(975, 1090, 62, 150, {"dead_oak": 2, "bare": 2, "birch": 2, "bush": 3, "infected_tree": 1, "young_pine": 2}, spacing=7, density=lambda s, side, x, z: 0.5 + 0.4 * noise2(x, z, 30))
    b.cover(975, 1090, -150, -10, {"short_grass": 4, "fern": 2, "dry_weeds": 2, "dead_bush": 1}, density=0.3)
    b.cover(975, 1090, 44, 150, {"tall_grass": 2, "short_grass": 4, "dry_weeds": 3}, density=0.3, only="grass|dirt|soil")
