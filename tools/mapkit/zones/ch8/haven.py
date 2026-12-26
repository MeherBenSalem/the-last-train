"""s 7584 to 7716: Haven Point. The last station, the quay with the ship, and the houses on two terraces, small and cared for.

Every window has a lamp behind it that starts dark. They lie further and further from haven.final_stop: set_prop there with a growing radius
(20, 30, 42, 54, 66, 80, 98) lights the town from the station outwards.
"""
import numpy as np

from mapkit import B, mix
from . import zone
from .land import LEVEL, QUAY, SEA, off_road
from .seawall import rowing_boat
from ..ch7.kit import noise2, rnd

WOOD = "spruce_planks"
ROOFS = ("deepslate_tiles", "dark_oak_planks", "bricks", "deepslate_tiles")
WALLS = ("white_terracotta", "yellow_terracotta", "light_blue_terracotta", "red_terracotta", "white_concrete", "bricks", "orange_terracotta", "white_terracotta")


def lamp(f, u, w, v, on="ceiling", look="+u"):
    f.lamp(u, w, v, "emergency_lamp_flicker", on, look, mode="off")


def house(b, s, side, up, w, d, floors, k):
    """A small house with its front to the street: door, windows with boxes of flowers, a lamp in every window, a stove pipe, a bench or a barrel."""
    f = b.frame(s, side, level=LEVEL + up, turn="grid")
    wall, roof = WALLS[k % len(WALLS)], ROOFS[k % len(ROOFS)]
    a, c, h = -(w // 2), w - w // 2, 4 * floors
    f.fill(a - 1, c + 1, 0, d + 1, -5, 0, "cobblestone")
    f.clear(a - 1, c + 1, -1, d + 1, 0, h + 7)
    f.shell(a, c, 0, d, -1, h, wall, floor=WOOD)
    f.fill(a, c, 0, d, 0, 1, "stone_bricks", lambda u, w_, v: (u < a + 1) | (u > c - 1) | (w_ < 1) | (w_ > d - 1))
    for u in (a, c - 1):
        for q in (0, d - 1):
            f.line((u, q, 0), (u, q, h - 1), "stripped_spruce_log")
    if floors > 1:
        f.fill(a + 1, c - 1, 1, d - 1, 3, 4, WOOD)
        f.fill(a, c, 0, 1, 3, 4, "stripped_spruce_wood")
    f.roof(a, c, 0, d, h, max(3, d // 2), roof, ridge="u", overhang=1, gable=WOOD)
    door = a + 2 if k % 2 else c - 3
    for n in range(floors):
        v = 4 * n + 1
        for u in range(a + 1, c - 1):
            if (u - a) % 3 == 1 and not (n == 0 and abs(u - door) < 1):
                f.fill(u, u + 1, 0, 1, v, v + 2, "glass_pane")
                f.fill(u, u + 1, d - 1, d, v, v + 2, "glass_pane")
                lamp(f, u, 1, v + 1, "wall", "+w")
                if (u - door) != 0:
                    f.set(u, -1, v - 1 if n else 0, B("spruce_trapdoor", half="top", open="false", facing=f.face("-w", 0)) if n else "potted_red_tulip" if u % 2 else "potted_oxeye_daisy")
        f.line((a + 1, d // 2, 4 * n + 3), (c - 2, d // 2, 4 * n + 3), "stripped_spruce_log", only="air")      # tie beam, holds the lamp
        lamp(f, 0, d // 2, 4 * n + 2, "ceiling")
        for q in (a, c - 1):
            f.fill(q, q + 1, d // 2, d // 2 + 1, v, v + 2, "glass_pane")
    f.fill(door, door + 1, 0, 1, 0, 2, 0)
    f.door(door, 0, 0, "-w", kind="spruce_door")
    f.lamp(door + 1, -1, 2, "emergency_lamp_flicker", "wall", "-w", mode="off")
    f.line((c - 2, d - 2, h), (c - 2, d - 2, h + d // 2 + 2), "bricks")
    f.scenery("smokestack", c - 2, d - 2, h + d // 2 + 3)
    f.set(a, -1, 0, "barrel" if k % 3 else "composter")
    if k % 3 == 1:
        f.set(a + 1, -1, 0, "crafting_table")
    f.prop("field_cot", a + 1, d - 2, 0, "+u", only_free=True)
    f.set(c - 2, d - 2, 0, B("furnace", facing=f.face("-w", 0))); f.set(c - 3, d - 2, 0, "bookshelf" if k % 2 else "barrel")      # stove, shelf, table, rug
    f.set(c - 2, d - 4, 0, "spruce_fence"); f.set(c - 2, d - 4, 1, "spruce_pressure_plate")
    f.fill(-1, 1, 2, 4, 0, 1, ("red_carpet", "cyan_carpet", "yellow_carpet")[k % 3], only="air")
    return f


@zone.part(7584, 7716)
def station(b):
    """Platforms on both sides, a small station house, the buffers."""
    b.platform(7598, 7676, 4.6, 9.4, mat=mix("polished_andesite 3, stone_bricks 2", scale=4), edge="smooth_stone")
    b.platform(7598, 7676, -4.6, -9.4, mat=mix("polished_andesite 3, stone_bricks 2", scale=4), edge="smooth_stone")
    b.end_of_line(7695)
    b.track(0).sub(7670, 0, 0).anchor("haven.final_stop", 0, 0, 0)
    f = b.frame(7650, 11, 0, turn="grid")
    f.fill(-11, 11, -2, 10, -4, 0, "stone_bricks")
    f.clear(-11, 11, -2, 10, 0, 12)
    f.shell(-9, 9, 1, 9, -1, 5, "bricks", floor=WOOD)
    f.fill(-9, 9, 1, 9, 0, 1, "stone_bricks", lambda u, w, v: (np.abs(u) > 8) | (w < 2) | (w > 8))
    f.roof(-9, 9, 1, 9, 5, 5, "deepslate_tiles", ridge="u", overhang=1, gable=WOOD)
    for u in (-7, -4, 3, 6):
        f.fill(u, u + 2, 1, 2, 1, 4, "glass_pane")
        lamp(f, u, 2, 3, "wall", "+w")
        f.fill(u, u + 2, 8, 9, 1, 4, "glass_pane")
    f.fill(-1, 1, 1, 2, 0, 3, 0); f.fill(-1, 1, 8, 9, 0, 3, 0)
    f.fill(-9, 9, -2, 1, 4, 5, B("spruce_slab", type="top"))                             # roof over the platform
    for u in (-9, -4, 3, 8):
        f.line((u, -2, 0), (u, -2, 3), "spruce_fence")
        lamp(f, u, -1, 3, "ceiling")
    f.fill(-5, 5, 0.6, 1, 5, 6, WOOD)
    f.sign(-2, 0, 3, ["HAVEN POINT", "end of the line"], "-w", color="black")
    f.sign(1, 0, 3, ["Welcome", "home"], "-w")
    f.prop("waiting_bench", -6, 0, 0, "-w"); f.prop("waiting_bench", 5, 0, 0, "-w")
    f.set(-3, 5, 0, "smoker"); f.set(3, 5, 0, "bookshelf"); f.set(4, 5, 0, "bookshelf")
    lamp(f, 0, 5, 4)
    f.fill(-9, 9, 5, 6, 5, 6, "stripped_spruce_log[axis=x]", only="air")                  # tie beam for the lamp
    f.prop("waiting_bench", -6, 6, 0, "-w", only_free=True); f.prop("waiting_bench", 6, 6, 0, "-w", only_free=True)
    f.fill(-1, 1, 3, 7, 0, 1, "red_carpet", only="air")
    for u, plant in ((-8, "potted_red_tulip"), (7, "potted_oxeye_daisy")):
        f.set(u, 2, 0, "barrel"); f.set(u, 2, 1, plant)
    # a turret with a bell over the door
    f.fill(-2, 2, 2, 6, 8, 14, "white_concrete"); f.cone(0, 4, 3.2, 0.3, 14, 19, "deepslate_tiles")
    f.fill(-1, 1, 2, 3, 10, 13, "glass_pane"); f.fill(-1, 1, 5, 6, 10, 13, "glass_pane")           # a lantern room with a bell, windows to both sides
    f.fill(-1, 1, 3, 5, 9, 13, 0); f.set(0, 4, 12, B("bell", attachment="ceiling")); f.set(0, 4, 13, "spruce_planks")
    e = b.frame(7699, -27, 0, turn="grid")                                                 # over the bow: ship, train, town, gate and light in one picture
    e.anchor("haven.cam_ending", 0, 0, 20, look=180 + 24)


@zone.part(7584, 7716)
def town(b):
    k = 0
    for side, up, row in ((28, 4, ((7597, 9, 7, 1), (7611, 9, 7, 2), (7626, 11, 7, 2), (7642, 9, 7, 1), (7657, 9, 7, 2), (7672, 11, 7, 2), (7688, 9, 7, 1))),
                          (50, 7, ((7599, 11, 8, 2), (7616, 9, 7, 1), (7632, 9, 7, 2), (7648, 11, 8, 1), (7665, 9, 7, 2), (7681, 9, 7, 2)))):
        for s, w, d, n in row:
            house(b, s, side + 5, up, w, d, n, k)
            k += 1
    for side, lo, hi in ((25.5, 0, 4), (47.5, 4, 7)):                           # terrace walls and the stairs between the streets
        f = b.frame(7650, 0, level=LEVEL, turn="grid")
        f.fill(-60, 57, side - 1, side + .6, lo - 2, hi, "stone_bricks 3, cobblestone 2, mossy_stone_bricks")
        for s in (7604, 7634, 7664, 7692):
            n = hi - lo
            g = b.frame(s, side - 1, level=LEVEL + lo, turn="grid")
            g.stairs(1, -n + 1, 0, n, 3, "+w", "stone_bricks")
    t = b.track(0)
    for s in range(7590, 7700, 13):                                                      # lamps along both streets and the quay
        for side, dy, look in ((22, 0, "+w"), (-17, 0, "+w"), (45, 4, "+w")):
            if side < 0 and 7670 < s < 7692:                                             # keep the view from the bench free
                continue
            f = b.frame(s, side, level=LEVEL + dy, turn="grid")
            f.line((0, 0, 0), (0, 0, 3), "spruce_fence")
            f.lamp(0, 0, 4, "emergency_lamp_flicker", "floor", mode="off")
    # gardens between station and terrace: beds of vegetables and flowers, trees with room for a bench
    for s, w0 in ((7604, 13), (7616, 13), (7678, 13), (7688, 13)):
        f = b.frame(s, w0, 0, turn="grid")
        f.box(-4, 4, 0, 7, -1, 1, "spruce_planks")
        f.box(-3, 3, 1, 6, 0, 1, "farmland")
        for u in range(-3, 3):
            for w in range(1, 6):
                f.set(u, w, 1, (B("carrots", age=7), B("wheat", age=6), B("potatoes", age=7), "poppy", "cornflower", B("beetroots", age=3))[(u + 3 + s) % 6])
        f.box(-1, 0, 1, 6, 0, 1, "water") if s % 3 == 0 else None
    for s, side in ((7629, 18), (7667, 18), (7625, -14.5), (7683, 23)):
        f = b.frame(s, side, 0, turn="grid")
        f.fill(-1, 2, -1, 2, -1, 0, "grass_block")
        f.line((0, 0, 0), (0, 0, 4), "cherry_log")
        f.fill(-4, 5, -4, 5, 4, 8, B("cherry_leaves", persistent="true"), lambda u, w, v: np.hypot(np.hypot(u - .5, w - .5), (v - 5) * 1.5) < 3.9, only="air")
        lamp(f, 1, 0, 3, "wall", "+u")


@zone.part(7584, 7760)
def harbour(b):
    f = b.frame(7650, 0, 0, turn="grid")
    q = int(QUAY)
    f.fill(-66, 64, q - 1, q + 2, -14, 0, "stone_bricks 4, andesite 2, mossy_stone_bricks, cobblestone", only=None)       # quay wall
    f.fill(-66, 64, q - 1, q, -1, 0, "polished_andesite")
    f.fill(61, 64, q, 66, -14, 0, "stone_bricks 4, andesite 2, mossy_stone_bricks, cobblestone")                        # and the end of the land
    for u in range(-60, 62, 8):
        if u != 28:                                                                      # not in front of the bench
            f.set(u, q - .5, 0, "dark_steel")
    # jetties for the fishing boats
    for u in (-52, -34):
        f.fill(u - 1.5, u + 1.5, q - 19, q, -1, 0, WOOD)
        for w in range(q - 18, q, 5):
            for a in (-1.5, 1):
                f.line((u + a, w, -16), (u + a, w, 1), "spruce_log")
        f.lamp(u + 1, q - 18, 2, "emergency_lamp_flicker", "floor", mode="off")
        f.line((u + 1, q - 18, 0), (u + 1, q - 18, 1), "spruce_fence")
    for u, w, col, turn in ((-46, q - 9, "light_blue_terracotta", 90), (-40, q - 12, "red_terracotta", 88), (-27, q - 8, "white_terracotta", 92)):
        g = b.frame(7650 + u, w, level=SEA, turn=turn)
        fishing_boat(g, col)
    ship(b.frame(7664, -33, level=SEA, turn="grid"))
    # on the quay: crates, nets, a crane
    for s, w in ((7601, -13), (7612, -16), (7634, -14), (7643, -16)):
        g = b.frame(s, w, 0, turn="grid")
        g.box(0, 2, 0, 2, 0, 1, "barrel"); g.set(0, 0, 1, "barrel"); g.set(2, 1, 0, "composter"); g.set(3, 0, 0, "hay_block")
    g = b.frame(7638, -17, 0, turn="grid")
    g.fill(-1, 1, -1, 1, 0, 3, "dark_steel")
    g.line((0, 0, 3), (0, 0, 12), "dark_steel")
    g.line((0, 3, 12), (0, -13, 12), "stripped_spruce_log"); g.fill(-1, 1, 2, 4, 10, 12, "dark_steel")                    # jib over the water, counterweight
    g.cable((0, 0, 15), (0, -12, 13), sag=0); g.line((0, 0, 13), (0, 0, 15), "dark_steel"); g.cable((0, -12, 11), (0, -12, 6), sag=0)
    # the last place: a bench at the end of the quay, looking at the ship and the light
    g = b.frame(7682, -15, 0, turn="grid")
    g.prop("waiting_bench", 2, 0, 0, "-w")
    g.anchor("haven.quay_view", 0, -1, 0, look=172)                                       # the ship on the left, the light over the wall on the right
    g.lamp(4, 0, 0, "lantern", "floor")


def fishing_boat(f, col):
    f.line((0, 0, -11), (0, 0, -1), "spruce_log")                                          # its mooring
    f.fill(-5, 7, -2.5, 2.5, -1, 2, col, lambda u, w, v: (np.abs(w) < 2.4 * np.sqrt(np.clip(1 - np.maximum((u - .5) / 6.2, 0) ** 2, 0, 1)) + .2) & (u > -4.6) & ((v < 1) | (np.abs(w) > 1.4 * np.sqrt(np.clip(1 - np.maximum((u + .5) / 6.2, 0) ** 2, 0, 1))) | (u < -3.7)))
    f.fill(-4, 6, -2, 2, 0, 1, "spruce_planks", only=col)
    f.shell(-3, 0, -1.5, 1.5, 1, 4, "white_concrete", ceil="dark_oak_planks")
    f.fill(-1, 0, -1, 1, 2, 3, "glass_pane")
    f.lamp(-2, 0, 4, "emergency_lamp_flicker", "floor", mode="off")
    f.line((2, 0, 1), (2, 0, 8), "stripped_spruce_log")
    f.line((2, 0, 7), (-3, 0, 5), "spruce_fence")


def ship(f):
    """A coaster of 44 blocks at the quay: black and red hull, white house at the stern, one funnel. Its lamps are dark until the town lights up."""
    n = 22

    def half(u, v):
        bow = np.clip((u - 9) / (13.5 + 0.35 * v), 0, 1)
        stern = np.clip((-u - 17) / 5, 0, 1)
        return 5.6 * np.sqrt(1 - bow ** 2.2) * np.sqrt(1 - 0.6 * stern ** 2) - np.clip(-v - 1, 0, 9) * 0.5
    f.fill(-n, n + 4, -6, 6, -4, 5, "black_concrete", lambda u, w, v: (np.abs(w) < half(u, v)) & (u < 22.5 + 0.35 * v))
    f.fill(-n, n + 4, -6, 6, -4, 1, "red_terracotta", only="black_concrete")
    f.fill(-n, n + 4, -6, 6, 4, 5, "spruce_planks", lambda u, w, v: (np.abs(w) < half(u, v) - 1.05) & (np.abs(w) < half(u + 1, v) - .05) & (np.abs(w) < half(u - 1, v) - .05) & (u < 21) & (u > -21), only="black_concrete")
    f.fill(-n, n + 4, -6, 6, 5, 6, "white_concrete", lambda u, w, v: (np.abs(w) < half(u, v)) & (np.abs(w) > half(u, v) - 1.1))
    f.fill(-n, n + 4, -6, 6, 5, 6, "white_concrete", lambda u, w, v: (np.abs(w) < half(u, v)) & ((u > 21.5) | (u < -21)))
    f.fill(-20, -9, -4, 4, 5, 9, "white_concrete"); f.fill(-19, -11, -3.5, 3.5, 9, 12, "white_concrete"); f.fill(-17, -11, -5, 5, 12, 15, "white_concrete")
    f.fill(-18, -10, -5.4, 5.4, 15, 16, "dark_oak_planks")
    for u in range(-19, -10, 2):
        for w, look in ((-4, "-w"), (3, "+w")):
            f.set(u, w, 7, "light_blue_stained_glass")
            f.lamp(u, w + (-1 if w < 0 else 1), 8, "emergency_lamp_flicker", "wall", look, mode="off") if u % 4 == 1 else None
    f.fill(-12, -11, -4, 4, 13, 14, "light_blue_stained_glass")
    for w in (-3, 0, 2):
        f.lamp(-11, w, 14, "emergency_lamp_flicker", "wall", "+u", mode="off")
    f.cylinder(-15, 0, 2.2, 16, 22, "red_concrete"); f.cylinder(-15, 0, 2.2, 20, 22, "black_concrete")
    f.scenery("funnel", -15.5, -0.5, 22.5, scale=1.0, group="haven_ship")
    for u in (-3, 6, 14):                                                                # hatches and derricks
        f.fill(u - 2, u + 3, -2.5, 2.5, 5, 6, "container_green")
    for u in (2, 11):
        f.line((u, 0, 5), (u, 0, 17), "white_concrete")
        f.line((u + 1, 0, 9), (u + 7, 0, 9), "stripped_spruce_log")                              # boom, laid down
        if u < 5:
            f.cable((u, 0, 17), (-11, 0, 16), sag=1)
        f.lamp(u, 0, 18, "emergency_lamp_flicker", "floor", mode="off")
    f.fill(-6, -4, 5, 14, 4, 5, "spruce_planks")                                          # gangway to the quay


@zone.part(7420, 7730)
def hills(b):
    """Orchards and a small wood on the slope above the town and the road."""
    off = lambda s, side, x, z: ~((s > 7560) & (s < 7600) & (side < 84)) & ~((s > 7560) & (side < 68)) & (side > 40) & off_road(s, side)
    b.forest(7430, 7712, 40, 190, {"oak": 4, "birch": 3, "pine": 3, "bush": 3}, spacing=9, density=lambda s, side, x, z: np.clip(0.25 + 0.8 * noise2(x, z, 38, 9) + np.maximum(side - 100, 0) / 150, 0.0, 0.8), where=off)
    b.cover(7430, 7715, 26, 150, {"short_grass": 6, "oxeye_daisy": 1.2, "poppy": 0.6, "cornflower": 0.8, "dandelion": 0.8, "allium": 0.4}, density=0.3, only="grass_block|moss")
