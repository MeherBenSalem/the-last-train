"""s 7400 to 7600: the ground in front of Haven where the last fight takes place, and the sea wall with its gate at s 7580."""
import numpy as np

from mapkit import B, mix
from . import zone
from .land import ROAD, SEA, WALL
from ..ch7.kit import noise2, noise3

MASONRY = mix("stone_bricks 6, andesite 2, cracked_stone_bricks 2, mossy_stone_bricks, cobblestone", scale=5, grain=0.5)
DRESSED = "polished_andesite"
TIMBER = "spruce_planks"


@zone.part(7560, 7600)
def sea_wall(b):
    f = b.frame(WALL, 0, 0, turn="grid")
    H = 13
    # opening for the train through all of the wall, and a pocket inside for the leaves of the gate, 10.6 to each side and 9.8 high
    way = lambda u, w, v: (np.abs(w) < 5.9) & (v < 9.8) & (v > -1)
    pocket = lambda u, w, v: (np.abs(w) < 11) & (v < 9.9) & (np.abs(u) < 1.8) & (v > -1)
    f.fill(-4, 4, -62, 78, -14, H, MASONRY, lambda u, w, v: ~way(u, w, v) & ~pocket(u, w, v) & (np.abs(u) < 4 - 0.06 * np.maximum(v, 0)))
    f.clear(-4, 4, -5.9, 5.9, 0, 9.8)
    f.clear(-1.8, 1.8, -11, 11, 0, 9.8)
    f.fill(-4.4, 4.4, -62, 78, H - 1, H, DRESSED)
    for u in (-4, 3):                                                               # parapet with gaps
        f.fill(u, u + 1, -62, 78, H, H + 2, MASONRY, lambda a, w, v: (v < H + 1) | (np.mod(w, 5) < 3))
    for w in list(range(-56, -12, 11)) + list(range(17, 76, 11)):                   # buttresses against the sea wind
        f.fill(-7, -4, w - 1, w + 1, -10, H - 3, MASONRY, lambda u, w_, v: u > -7 + 0.28 * np.maximum(v, 0))
    # the gate house: two square towers with pyramid roofs, a beam between them
    for g in (-1, 1):
        a, c = sorted((g * 11, g * 18))
        f.fill(-5, 5, a, c, -8, 19, MASONRY, lambda u, w, v, g=g: (np.abs(u) > 4) | (np.abs(w - g * 14.5) > 2.5) | (v < 0) | (np.mod(v, 7) < 1))
        f.fill(-5.6, 5.6, a - 1, c + 1, 18, 19, DRESSED)
        f.roof(-5, 5, a, c, 19, 5, "deepslate_tiles", ridge="u", overhang=1, gable=TIMBER)
        for u, look in ((-5.5, "-u"), (5, "+u")):
            f.fill(-5 if u < 0 else 4, -4 if u < 0 else 5, g * 14.5 - 1, g * 14.5 + 1, 14, 17, "glass_pane")
            f.lamp(-6 if u < 0 else 5, g * 14, 12, "emergency_lamp_flicker", "wall", look, mode="off")
            f.lamp(-6 if u < 0 else 5, int(g * 8), 7, "emergency_lamp_red" if u < 0 else "emergency_lamp_flicker", "wall", look, mode="on" if u < 0 else "off")
    f.fill(-5, 5, -11, 11, 10, 13, MASONRY)
    f.fill(-5.5, 5.5, -6, 6, 9.9, 11, "dark_steel", only="air")
    f.fill(-6, -5, -7, 7, 13, 17, TIMBER)                                            # the name of the place over the gate
    f.fill(-6, -5, -7.6, 7.6, 17, 18, DRESSED)
    f.sign(-7, 2, 14, ["HAVEN", "POINT"], "-u", glow=True, color="white")
    f.sign(-7, 0, 14, ["212 SOULS", "ALL WELCOME"], "-u", glow=True, color="white")
    f.sign(-7, -2, 14, ["KNOCK", "LOUDLY"], "-u", glow=True, color="white")
    f.lamp(-7, 5, 15, "flood_light", "wall", "-u", mode="off")
    f.lamp(-7, -5, 15, "flood_light", "wall", "-u", mode="off")
    # the winch: drum, chain and lever, in front of the left leaf
    g = b.frame(7572, 8, 0, turn="grid")
    g.fill(-2, 4, -2, 5, -2, 0, "stone_bricks")
    g.clear(-2, 4, -2, 5, 0, 4)
    g.fill(1, 3, 1, 4, 0, 1, "dark_steel")
    g.prop("cable_reel", 1, 2, 1, 0)
    g.set(1, 0, 0, B("gate_lever", facing=g.face("-u", 0), mode="off"))
    g.cable((2, 2, 2), (3, 2, 9), sag=0)
    g.lamp(1, 1, 2, "warning_beacon_spin", "floor", mode="off")
    g.sign(0, 4, 1, ["GATE WINCH", "HOLD!"], "-u", kind="post")
    g.anchor("haven.gate_winch", 0, 0, 0, look="+u")


@zone.part(7480, 7575)
def forecourt(b):
    """Level ground beside the waiting train, the customs store, and the barricades of the people of Haven."""
    b.platform(7489, 7564, 4.6, 9, mat="cobblestone", edge=DRESSED)
    b.platform(7489, 7564, -4.6, -9, mat="cobblestone", edge=DRESSED)
    # customs store
    f = b.frame(7505, 17, 0, turn="grid")
    f.fill(-7, 7, -4, 9, -4, 0, "cobblestone")
    f.clear(-7, 7, -4, 9, 0, 9)
    f.shell(-6, 6, -2, 7, -1, 4, "bricks", floor=TIMBER)
    f.fill(-1, 1, -2, -1, 0, 3, 0)
    f.windows((-6, -2), (5, -2), 1, 3, width=2, gap=2, broken=0)
    f.fill(-1, 1, -2, -1, 0, 3, 0)
    f.roof(-6, 6, -2, 7, 4, 4, "deepslate_tiles", ridge="u", overhang=1, gable="bricks")
    f.sign(2, -3, 2, ["CUSTOMS", "STORE"], "-w")
    f.line((-5, 1, 4), (4, 1, 4), "stripped_spruce_log", only="air")                   # tie beam with the lamp
    f.lamp(0, 1, 3, "emergency_lamp_flicker", "ceiling", mode="on")
    f.prop("supply_crate", 0, 2, 0, "-w")
    f.anchor("haven.customs_store", 0, 0, 0, look="+w")
    f.prop("metal_shelf", -4, 5, 0, "-w", only_free=True); f.prop("steel_drum", 4, 5, 0); f.prop("jerrycans", 3, 5, 0); f.set(-5, 1, 0, "barrel"); f.set(-5, 2, 0, "barrel"); f.set(-5, 1, 1, "barrel")
    # stakes, sandbags and nets against the horde
    t = b.track(0)
    for p, q in (((7486, 12), (7486, 22)), ((7484, -12), (7484, -22)), ((7534, 14), (7546, 14)), ((7534, -13), (7550, -13))):
        t.barricade(p, q, "sandbags_barricade")
    for s, w in ((7478, 14), (7476, 26), (7472, -16), (7479, -28)):
        g = b.frame(s, w, "ground", turn=s * 7 % 40 - 20)
        for u in (-3, -1, 1, 3):
            g.beam((-1, u, 0), (1, u, 2), "spruce_log")
        g.line((0, -4, 1), (0, 4, 1), "spruce_log")
    for s, w in ((7494, 12), (7556, 12), (7494, -12), (7556, -12)):
        b.frame(s, w, "ground", turn="grid").streetlight(0, 0, 0, 6, "-w" if w > 0 else "+w", lit=False)


@zone.part(7400, 7500)
def arena(b):
    """In front of the wall on the left: an old boat yard, where the last Brute comes through. All of it may break."""
    for s, w, q in ((7462, 12, 20), (7478, 24, -30)):
        rowing_boat(b.frame(s, w, "ground", turn=q))
    for s, w in ((7460, 24), (7472, 13), (7482, 16)):
        f = b.frame(s, w, "ground", turn=s % 30)
        f.box(-1, 1, -1, 1, 0, 1, "barrel"); f.set(0, 0, 1, "barrel")
    for s, w, q in ((7458, 18, 8), (7470, 21, 95), (7480, 27, 20), (7463, 27, -12)):      # low walls of field stones round the boat yard
        b.frame(s, w, "ground", turn=q).fill(-4, 4, -.6, .6, -1, 2, "cobblestone 3, stone, mossy_cobblestone", lambda u, w_, v: v < 1.6 - 0.12 * np.abs(u))
    b.road(ROAD, width=5, mat=mix("dirt_path 5, gravel 2, coarse_dirt", scale=5), line=None, holes=0, smooth_over=17)


def rowing_boat(f, v=0, mat="spruce_planks", rim="stripped_spruce_wood"):
    f.fill(-4, 5, -2, 2, v, v + 2, mat, lambda u, w, y: (np.abs(w) < 1.9 * np.sqrt(np.clip(1 - ((u - .5) / 4.6) ** 2, 0, 1)) + .15) & ((y < v + 1) | (np.abs(w) > 1.0 * np.sqrt(np.clip(1 - ((u - .5) / 3.8) ** 2, 0, 1)) + .05)))


@zone.part(7470, 7560)
def beach(b):
    """The chapel with the names, the boat shed with the generator, nets and boats."""
    # chapel, white, on a base of stone
    f = b.frame(7480, -38, 0, turn="grid")
    f.fill(-8, 7, -8, 8, -9, 0, "cobblestone 3, stone_bricks 2, mossy_cobblestone")
    f.clear(-8, 7, -8, 8, 0, 16)
    f.shell(-5, 6, -5, 4, -1, 6, "white_concrete", floor=TIMBER)
    f.roof(-5, 6, -5, 4, 6, 5, "deepslate_tiles", ridge="u", overhang=1, gable="white_concrete")
    f.shell(-7, -4, -2, 2, -1, 13, "white_concrete", floor=TIMBER)                    # bell tower over the door
    f.cone(-5.5, 0, 2.8, 0.3, 13, 19, "deepslate_tiles")
    f.fill(-8, -3, -1, 1, 9, 12, 0); f.fill(-6, -5, -3, 3, 9, 12, 0)
    f.set(-6, 0, 11, B("bell", attachment="ceiling"))
    f.fill(-7, -3, -1, 1, 0, 3, 0)
    for w in (-5, 3):
        for u in (-1, 2):
            f.fill(u, u + 1, w, w + 1, 1, 5, "light_blue_stained_glass_pane")
    f.fill(5, 6, -1, 1, 2, 6, "yellow_stained_glass_pane")
    for u in (-2, 0, 2):
        for w in (-3, 1):
            f.fill(u, u + 1, w - .4, w + 1.4, 0, 1, B("spruce_stairs", facing=f.face("-u", 0)))
    f.prop("supply_crate", 4, 0, 0, "-u")
    f.anchor("haven.chapel", 2, -1, 0, look="+u")
    f.line((-3, 0, 6), (4, 0, 6), "stripped_spruce_log", only="air")
    f.lamp(1, 0, 5, "lantern", "ceiling"); f.lamp(4, -3, 0, "lantern", "floor"); f.lamp(4, 2, 0, "lantern", "floor")
    names = NAMES.split()
    k = 0                                                                              # 212 names on the walls
    for w, look in ((2, "-w"), (-4, "+w")):
        for v in (3, 2, 1):
            for u in (-3, -2, 0, 1, 3):
                if k < 212:
                    f.sign(u, w, v, [", ".join(names[j:j + 2]) for j in range(k, min(k + 8, 212), 2)], look, wood="spruce")
                    k += 8
    # boat shed with the generator
    f = b.frame(7520, -25, 0, turn="grid")
    f.fill(-8, 8, -9, 7, -9, 0, "cobblestone 3, stone_bricks, mossy_cobblestone")
    f.clear(-8, 8, -9, 7, 0, 10)
    f.shell(-7, 7, -8, 6, -1, 5, "spruce_planks", floor="old_planks")
    for u in (-7, 6):
        for w in (-8, -1, 5):
            f.line((u, w, 0), (u, w, 4), "stripped_spruce_log")
    f.roof(-7, 7, -8, 6, 5, 5, "corrugated_rust", ridge="w", overhang=1, gable="spruce_planks")
    f.fill(-2, 2, 5, 6, 0, 4, 0)                                                      # gate towards the train
    f.fill(-3, 3, -8, -7, 0, 4, 0)                                                    # and towards the water
    f.prop("diesel_generator", -4, -1, 0, "+u", mode="off")
    f.anchor("haven.harbour_generator", -2, 1, 0, look="-u")
    f.prop("jerrycans", -5, 3, 0); f.prop("workbench", 4, -2, 0, "-u", only_free=True); f.prop("steel_drum", 5, 3, 0)
    f.line((-6, 1, 4), (5, 1, 4), "stripped_spruce_log")                              # tie beam with the light
    f.lamp(-2, 1, 3, "tube_light", "ceiling", mode="off"); f.lamp(-6, 1, 3, "emergency_lamp_red", "wall", "+u", mode="on"); f.lamp(4, -4, 0, "lantern", "floor")
    f.sign(3, 6, 2, ["HARBOUR", "GENERATOR"], "+w")
    rowing_boat(b.frame(7520, -39, "ground", turn=80))
    for s, w, q in ((7503, -44, 60), (7540, -40, 110), (7452, -40, 75)):
        rowing_boat(b.frame(s, w, "ground", turn=q))


NAMES = """Ada Ben Clara David Elif Finn Greta Hugo Ines Jonas Karin Liam Mira Noah Olga Pavel Quinn Rosa Sven Tilda Uwe Vera Walid Xenia Yusuf Zoe Amir Berta Carl Dina
Emil Frida Georg Hana Ivan Judith Kofi Lena Mats Nadia Otto Paula Rafi Selma Theo Ulla Viktor Wanda Yara Zeno Anton Bodil Cem Dora Erik Fatima Gustav Helga Idris Jana
Kai Lotte Malik Nora Oskar Petra Rolf Sofia Tomas Uma Vito Wilma Yann Zara Aksel Britta Cosmo Delia Edgar Flora Gero Heidi Ilias Jette Knut Luisa Marek Nele
Omar Pia Reza Signe Timo Ursel Vasil Wera Yngve Zita Arne Birgit Chidi Doris Enzo Fenna Goran Hilde Iris Jakob Kaya Lars Mona Nils Odile Piotr Rana Samir
Thea Ugo Veit Willa Yole Zora Albin Bea Casper Dana Esra Falk Gitta Hassan Ilse Jules Klara Leif Maja Nuri Olaf Peer Ronja Silas Tarek Undine Valentin Wim
Ylva Zelda Aino Bruno Celine Dario Eva Felix Gina Holger Ida Joel Kirsten Levi Marta Niko Orla Paul Rike Simon Toni Urs Viola Wolf Yunus Zdenka Alma Boris
Carla Dimitri Ella Franz Gerda Hakon Imke Jamal Kasia Linus Merle Nora Ove Pina Ruben Sina Tove Ulrik Vigo Wiebke Yasmin Zack Anouk Bilal Cora Deniz Edda Fritz""" + " Wren Marigold Hopper"


@zone.part(7380, 7600)
def places(b):
    for name, s, side in (("haven.spawn_line", 7400, 0), ("haven.stop", 7560, 0), ("haven.sea_gate", 7580, 0)):
        b.track(0).sub(s, side, 0).anchor(name, 0, 0, 0)
    for name, s, side, look in (("haven.spawn_beach", 7490, -48, "+w"), ("haven.spawn_road", 7450, 46, "-w"), ("haven.brute_spawn", 7440, 30, "+u")):
        b.frame(s, side, "ground").anchor(name, 0, 0, 0, look=look)
    b.track(0).sub(7464, 18, 0).anchor("haven.brute_arena", 0, 0, 0, box=(24, 12, 46))
