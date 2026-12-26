"""Chapter 1: the maintenance depot. One square frame for the whole building: u = s, w = side, v = height above the rail top.

Nave w -12..12 with the train, crane and clerestory; workshop aisle w -23..-12 on the right; rooms and mezzanine w 12..24 on the left; freight
bay behind the south wall (the wall that is breached), wagon shop behind the north wall, boiler house towards the yard.
"""
from . import zone
from .kit import *

COLUMNS = range(6, 111, 8)
S0, S1 = -6, 111          # rear wall and the end of the front wall
NAVE, AISLE = 12, 23      # inner faces


def hall(b):
    return b.frame(0, 0, 0)


@zone.part(0, 112)
def shell(b):
    f = hall(b)
    # ---- floor: concrete level with the rail top, the track in a trough of ballast ----
    f.fill(S0, S1, -23, 24, -3, -1, "dark_concrete", lambda u, w, v: np.abs(w) > 5)
    f.fill(S0, S1, -23, 24, -1, 0, FLOOR, lambda u, w, v: np.abs(w) > 5)
    f.fill(S0, S1 + 3, -5, 5, -1, 0, B("ballast", layers=10), lambda u, w, v: np.abs(w) > 2.75)
    f.fill(S0, S1 + 3, -5, 5, -3, -1, "ballast", lambda u, w, v: np.abs(w) > 2.75)
    for w in (5, -6):
        f.fill(S0, S1, w, w + 1, -1, 0, STRIPE)
    f.fill(S0, S1, -23, 24, 0, 24, 0, lambda u, w, v: (np.abs(w) > 5) | (v > 0))
    # ---- outer walls ----
    for w in (-23, 23):
        f.fill(S0, S1, w, w + 1, 0, 9, BRICK)
        f.fill(S0, S1, w, w + 1, 0, 1, "dark_concrete")
        f.fill(S0, S1, w, w + 1, 8, 9, "dirty_concrete")
        f.windows((S0, w), (S1 - 1, w), 4, 8, 5, 3, "industrial_window", 5, 0.4, seed=3)
        o = -1 if w < 0 else 1
        for u in COLUMNS:
            f.fill(u, u + 1, w + o, w + o + 1, 0, 9, BRICK)
            f.fill(u, u + 1, w + o, w + o + 1, -1, 1, "dark_concrete")
    for u in (S0, S1 - 1):
        f.fill(u, u + 1, -23, 24, 0, 22, BRICK, lambda a, w, v: v < np.where(np.abs(w - .5) < 12.2, 15.6 + 5 * (1 - np.abs(w - .5) / 12.2), 12 - (np.abs(w - .5) - 12.2) * 0.27))
        f.fill(u, u + 1, -23, 24, 0, 1, "dark_concrete")
        f.fill(u, u + 1, -23, 24, 8, 9, "dirty_concrete")
        for w in (-21, -16, 13, 18):
            f.fill(u, u + 1, w, w + 3, 4, 8, "industrial_window", only="solid")
        for w in (-9, -4, 1, 6):
            f.fill(u, u + 1, w, w + 3, 12, 15 if abs(w + 1.5) > 5 else 17, "industrial_window", only="solid")
    # the gate: 10 wide and 8 high stays open, the game draws posts and roller
    f.fill(S1 - 1, S1, -5, 5, -1, 8, 0, lambda u, w, v: v > 0)
    f.fill(S1 - 1, S1, -7, 7, 8, 11, "dark_steel")
    for w in (-7, -6, 5, 6):
        f.fill(S1 - 1, S1, w, w + 1, 0, 11, "dirty_concrete" if w in (-7, 6) else "hazard_panel")
    # the rear gate, bricked up
    f.fill(S0, S0 + 1, -5, 5, 0, 9, mix("cracked_concrete 3, dirty_concrete 3, broken_concrete", scale=3))
    # ---- nave: columns, crane rails, clerestory, trusses, roof ----
    for w in (NAVE - 1, -NAVE):
        f.fill(S0 + 1, S1 - 1, w, w + 1, 12, 16, BRICK)
        f.fill(S0 + 1, S1 - 1, w, w + 1, 12, 13, "dirty_concrete")
        f.windows((S0 + 1, w), (S1 - 2, w), 13, 15, 5, 3, "industrial_window", 4, 0.5, seed=8)
        inner = -1 if w > 0 else 1
        for u in COLUMNS[:-1]:
            f.fill(u, u + 1, w, w + 1, 0, 2, "dirty_concrete")
            f.line((u, w, 2), (u, w, 11), "i_beam_rusted")
            f.set(u, w + inner, 9, B("dark_steel_stairs", facing=f.face("+w" if w > 0 else "-w"), half="top"))
            for d in (-1, 1):
                f.set(u + d, w, 11, B("dark_steel_stairs", facing=f.face("-u" if d > 0 else "+u"), half="top"))
        f.fill(S0 + 1, S1 - 1, w + inner, w + inner + 1, 10, 11, mix("i_beam_yellow[axis=x] 5, i_beam_rusted[axis=x] 2", scale=9))
    plane(f, S0, S1, -12, 0.5, 16, 21, "corrugated_rust")
    plane(f, S0, S1, 0.5, 13, 21, 16, "corrugated_rust")
    for u in COLUMNS[:-1]:
        f.fill(u, u + 1, -11, 11, 15, 16, B("i_beam_rusted", axis=f.axis("w")))
        f.fill(u, u + 1, -11, 11, 16, 21, "truss", lambda a, w, v: (v < 20.4 - np.abs(w - .5) * 0.4) & (np.mod(np.floor(np.abs(w)), 3) == 0), only="air")
        f.fill(u, u + 1, -11, 11, 16, 21, B("i_beam_rusted", axis=f.axis("w")), lambda a, w, v: (np.abs(v - (19.6 - np.abs(w - .5) * 0.4)) < .5) & (v < 20.4 - np.abs(w - .5) * 0.4), only="air")
    r = f.rng("skylights")
    for u in range(8, 106, 8):  # skylights between the trusses
        for w in (-8, 4):
            f.fill(u, u + 5, w, w + 5, 17, 21, "gray_stained_glass" if r.random() > 0.45 else 0, only="corrugated")
    # ---- aisles ----
    plane(f, S0, S1, -23, -12, 9, 12, "corrugated_rust")
    plane(f, S0, S1, 12, 24, 12, 9, "corrugated_rust")
    for u in COLUMNS[:-1]:
        for w0, w1, z0, z1 in ((-22, -13, 8, 10), (12, 22, 10, 8)):
            f.beam((u, w0, z0), (u, w1, z1), "i_beam_rusted", only="air")
    for u, w in ((26, -19), (44, -17), (74, -20), (90, -18), (52, 16), (56, 18)):   # holes the rain comes through
        f.fill(u, u + 4, w, w + 4, 8, 13, 0, lambda a, c, v: np.hypot(a - u - 2, c - w - 2) + noise2(a * 3, c * 3, 4, 2) < 1.9, only="corrugated")
    # ---- the rear has come down: open sky, a heap of roof and wall ----
    f.fill(S0, 17, -23, 24, 8, 24, 0, lambda u, w, v: u - v * 0.25 + noise3(u, v, w, 5, 4) * 4 < 8, only="built")
    f.fill(S0 + 1, 12, -23, 24, 3, 9, 0, lambda u, w, v: (np.abs(np.abs(w) - 11.5) < 1.2) & (u - v * .4 + noise3(u, v, w, 4, 5) * 3 < 7), only="built")


@zone.part(0, 112)
def rear(b):
    """Behind the train: collapsed roof, rubble slopes and the end of the line."""
    f = hall(b)
    for u, w, r, h in ((-1, 9, 6, 4), (2, 17, 8, 5), (-2, -10, 6, 4.5), (4, -17, 8, 5), (10, 20, 5, 2.5), (11, -21, 5, 2.5), (9, 11, 3.5, 1.5)):
        f.pile(u, w, r, h, seed=u, v=2)
    r = f.rng("fallen")
    for p, q in (((-2, 8, 5), (12, 15, 1)), ((1, 20, 6), (9, 12, 0)), ((-1, -9, 6), (13, -14, 0)), ((3, -20, 6), (12, -16, 1)), ((-3, 14, 5), (6, 21, 3)), ((6, -12, 6), (8, -21, 2))):
        f.beam(p, q, "i_beam_rusted", only="air")
    for _ in range(26):
        u, w = r.integers(-4, 14), int(r.choice([-1, 1])) * int(r.integers(7, 21))
        v = int(f.floor_at(u, w, 9))
        f.fill(u, u + int(r.integers(1, 4)), w, w + int(r.integers(1, 3)), v, v + 1, B(str(r.choice(["corrugated_rust_slab", "rusted_panel_slab", "corrugated_steel_slab"]))), only="air")
    f.prop("buffer_stop", -4, 0, 0, "+u")
    f.overgrow(S0 + 1, 15, -22, 23, 0, 7, "dead", 0.25)
    f.cable((2, 6, 13), (16, 9, 14), sag=5)
    f.cable((14, -8, 14), (30, -8, 14), sag=4)
    f.lamp(15, 13, 5, "emergency_lamp_red", "wall", "-w")
    f.sign(-5, 7, 5, ["", "END OF LINE", "", ""], "+u")
    puddle(f, 13, 8, 2, seed=2)
    puddle(f, 12, -9, 2, seed=3)


# ---- the crane ----

@zone.part(0, 112)
def crane(b):
    f = hall(b)
    for u in (56, 60):   # the bridge
        f.truss((u, -11, 11), (u, 10, 11), 1, "i_beam_yellow")
        f.fill(u, u + 1, -11, 11, 12, 13, B("i_beam_yellow", axis=f.axis("w")))
    for w in (-11, 10):
        f.fill(55, 62, w, w + 1, 11, 12, "dark_steel")
    f.fill(57, 60, -11, 11, 12, 13, B("steel_grating", half="top"))
    f.fill(57, 60, -10, -6, 13, 14, "rusted_panel")          # trolley with its drum
    f.cylinder(57, -7.5, 1.1, 0, 0, "dark_steel", axis="u", v=14.6, length=3)
    f.line((58, -8, 7), (58, -8, 12), "chain")
    f.set(58, -8, 6, "i_beam_yellow")
    # the new engine never got into the locomotive
    f.fill(56, 61, -9, -7, 4, 6, mix("dark_steel 3, rusted_panel 2, steel_panel", scale=2))
    f.fill(57, 60, -10, -6, 4, 5, "dark_steel")
    f.set([56, 58, 60], [-9, -9, -9], [6, 6, 6], "pipe_steel")
    f.set([56, 60], [-7, -7], [6, 6], "pipe_steel")
    f.line((57, -8, 6), (57, -8, 7), "chain")
    f.line((59, -8, 6), (59, -8, 7), "chain")
    f.fill(54, 63, -11, -6, 0, 1, B("oil_stain", down=True), lambda u, w, v: noise2(u * 3, w * 3, 5, 3) > 0.3, only="air")
    # the driver's cab below the bridge, reached from the loft of the parts store
    f.fill(56, 60, -11, -8, 7, 8, "tread_plate", lambda u, w, v: w < -9)
    # crossing above the gate
    f.catwalk(104, 106, -11, 11, 11, rail="+u-u", gaps=[(104, 105, -11, -10), (104, 105, 10, 11)])
    for w in (11, -12):
        f.ladder(103, w, 0, 11, "+u")
        f.fill(104, 106, min(w, w), w + 1, 10, 11, B("steel_grating", half="top"))
        f.railing(104, 106, w, w + 1, 11, "+w+u" if w > 0 else "-w+u")
    # wheel chocks, their high side towards the wheel ("on" = knocked out), and the lock bar of the gate
    for u, w, n in ((86, -6, "depot.chock_front"), (28, 5, "depot.chock_rear")):
        o = 1 if w < 0 else -1
        f.prop("wheel_chock", u, w, 0, "-w" if o > 0 else "+w", mode="off")
        f.set(u + 2, w, 0, "hazard_panel"), f.lamp(u + 2, w, 1, "lantern", "floor")
        f.sign(u - 1, w, 0, ["CHOCKS IN", "knock out", "BEFORE", "moving"], "+w" if o > 0 else "-w", kind="post")
        place(f, n, u, w + o, 0, look="-w" if o > 0 else "+w")
    f.fill(109, 110, -12, -7, 1, 2, "i_beam_yellow[axis=z]"), f.fill(109, 110, -12, -11, 0, 3, "dark_steel"), f.fill(109, 110, -8, -7, 2, 4, "hazard_panel")
    f.prop("gate_lever", 108, -10, 0, "-u", mode="off"), f.lamp(109, -10, 4, "emergency_lamp_flicker", "wall", "-u")
    f.sign(109, -9, 2, ["LOCK BAR", "pull FIRST", "then the motor", "other side >"], "-u")
    place(f, "depot.gate_lockbar", 107, -9, 0, look="+u")
    f.lamp(105, 3, 9, "emergency_lamp_red", "ceiling")
    f.lamp(105, -4, 9, "emergency_lamp_red", "ceiling")
    f.sign(105, -10, 12, ["CRANE 2", "MAX 20 T", "", ""], "+w", kind="post")


# ---- the workshops on the right ----

@zone.part(0, 112)
def workshops(b):
    f = hall(b)
    dirty = mix("sooty_brick 4, peeling_plaster 4, cracked_concrete 2", scale=4)
    # cross walls with doorways; the fuel cage stands behind wire
    for u, door in ((28, 5), (40, 2), (52, 6), (72, 4), (88, 6)):
        f.wall((u, -22), (u, -13), 0, 5 if u != 52 else 4, dirty, holes=[(door, door + 2, 0, 2.6)], ragged=0.8 if u in (52, 72) else 0, seed=u)
        f.set([u] * 2, [-22 + door, -21 + door], [3, 3], B("i_beam_rusted", axis=f.axis("w")))
    # A: wheel shop
    for u, w in ((17, -20), (20, -20), (23, -19)):
        wheelset(f, u, w)
    f.fill(15, 26, -20, -16, -1, 0, mix("rusted_panel 3, dark_steel"), lambda u, w, v: (np.abs(np.abs(w + 18) - 1.5) < .5))
    f.cylinder(25.5, -14.5, 1.6, 0, 1, "dark_steel")
    f.set(25, -15, 0, "rusted_panel")
    lathe(f, 20, -22)
    f.prop("tire_stack", 16, -14, 0, variant=0)
    f.sign(21, -22, 3, ["WHEEL SHOP", "", "GAUGE EVERY", "FLANGE"], "+w")
    f.lamp(27, -18, 4, "emergency_lamp_flicker", "wall", "-u", mode="fault")
    # B: parts store behind a counter, sleeping loft above
    f.fill(29, 40, -13, -12, 0, 1, "old_planks")
    f.fill(29, 40, -13, -12, 1, 2, B("old_planks_slab", type="bottom"))
    f.fill(29, 40, -13, -12, 2, 4, "chainlink_fence", lambda u, w, v: noise3(u, v, w, 3, 4) > -0.55)
    f.fill(33, 35, -13, -12, 0, 3, 0)
    for u in (29, 31, 33, 36):
        f.prop("metal_shelf", u, -22, 0, "+w")
    for u in (30, 33):
        f.prop("metal_shelf", u, -18, 0, "+w")
        f.prop("metal_shelf", u + 1, -19, 0, "-w")
    f.floor(28, 41, -22, -12, 5, "old_planks")
    for u in (30, 38):
        f.line((u, -22, 4), (u, -13, 4), B("i_beam_rusted", axis=f.axis("w")))
    f.floor(28, 41, -22, -12, 5, "old_planks")
    f.railing(28, 41, -22, -12, 5, "+w", gaps=[(34, 36, -13, -12)])
    f.ladder(39, -21, 0, 5, "-u")
    f.stairs(41, -10, 0, 5, 2, "-u", "old_planks")
    f.fill(33, 37, -12, -8, 4, 5, "old_planks"), f.railing(33, 37, -12, -8, 5, "+w-u"), f.line((33, -9, 0), (33, -9, 4), "creosote_timber")
    place(f, "depot.parts_store", 30, -16, 5, look="+w")
    f.lamp(31, -14, 8, "lantern", "ceiling"), f.set(31, -14, 9, "i_beam_rusted")
    f.set(39, -21, 4, B("steel_ladder", facing=f.face("-u")))
    f.sign(32, -12, 3, ["PARTS STORE", "sign for", "EVERYTHING", ""], "+w")
    f.sign(36, -14, 1, ["OUT:", "2 batteries", "1 injector", "never came back"], "-w", kind="post")
    f.prop("field_cot", 30, -21, 5, "+w")
    f.set(33, -21, 5, "barrel")
    candle(f, 33, -21, 6, 3)
    f.prop("supply_crate", 29, -15, 5, 20)
    f.decal(32, -21, 5, "grime_stain"), f.decal(31, -19, 5, "paper_litter")
    f.head(30, -18, 5, "skeleton_skull", "+w")
    f.sign(36, -22, 7, ["day 9", "still knocking", "at the south wall", ""], "+w")
    f.lamp(34, -18, 3, "tube_light", "ceiling", "+w", mode="fault")
    # C: battery alcove
    f.fill(41, 52, -22, -12, -1, 0, mix("dark_concrete 3, cracked_concrete 2", scale=3))
    for u in range(41, 52):
        f.set(u, -13, -1, "hazard_panel")
    for u in (42, 44, 48, 50):
        f.fill(u, u + 1, -22, -21, 0, 3, "dark_steel")
        f.set(u, -22, 1, B("waxed_exposed_copper_bulb", lit=False))
    f.fill(41, 52, -22, -21, 3, 4, "dark_steel")
    for u in (43, 45, 47, 49):
        f.prop("server_rack", u, -22, 0, "+w", mode="fault" if u == 47 else "off")
    f.prop("metal_shelf", 45, -20, 0, "+w")
    f.prop("steel_drum", 43, -20, 0, variant=1)
    f.prop("transformer", 49, -19, 0, "+w", mode="off"), f.prop("breaker_console", 51, -18, 0, "-u", mode="off")
    f.lamp(50, -20, 3, "tube_light", "ceiling", "+w", mode="off"), f.sign(48, -18, 1, ["CHARGER", "fed from the", "BOILER HOUSE", "generator"], "+w", kind="post")
    place(f, "depot.battery_charger", 49, -17, 0, look="-w")
    f.path([(42, -21, 4), (46, -20, 3), (51, -20, 4)], "cable_bundle", sag=1, only="air")
    f.path([(46, -20, 2), (46, -20, 4)], "cable_bundle", only="air")
    f.lamp(46, -21, 4, "emergency_lamp_flicker", "wall", "+w")
    f.prop("work_light", 48, -15, 0, 150, mode="on")
    f.sign(44, -21, 3, ["BATTERY ROOM", "NO FLAMES", "ACID", ""], "+w")
    f.decal(51, -15, 2, "metal_sign", "+u", variant=2)
    f.anchor("depot.battery_shelf", 45, -18, 0, look="-w")
    # E: engine shop with the tool bench
    f.prop("workbench", 65, -13, 0, "+w")
    f.prop("workbench", 68, -13, 0, "+w")
    f.prop("metal_shelf", 63, -13, 0, "+w")
    f.anchor("depot.tool_bench", 66, -11, 0, look="-w")
    f.prop("work_light", 69, -10, 0, 145, mode="on")
    f.lamp(66, -12, 9, "tube_light", "ceiling", "+w", mode="on")
    f.line((66, -12, 10), (66, -12, 10), "chain")
    f.prop("engine_block", 65, -17, 0, 30)
    f.prop("pallet", 65, -20, 0, 10, variant=0), f.prop("engine_block", 66, -20, 1, 70)
    f.fill(63, 64, -21, -17, 0, 1, "dark_steel"), f.fill(63, 64, -21, -17, 1, 2, "old_planks_slab")
    f.set(63, -18, 1, "anvil")
    f.prop("steel_drum", 70, -21, 0, variant=0), f.prop("steel_drum", 71, -20, 0, variant=3), f.prop("steel_drum", 70, -19, 0, variant=2)
    f.sign(67, -14, 2, ["TOOLS BACK", "ON THE WALL", "", ""], "-w", kind="post")
    f.fill(62, 72, -22, -13, 0, 1, B("oil_stain", down=True), lambda u, w, v: noise2(u * 3, w * 3, 6, 13) > 0.5, only="air")
    # F: machine gallery
    lathe(f, 74, -22, n=5), lathe(f, 81, -22, n=4)
    for u in (75, 79, 83):
        drill(f, u, -18)
    f.prop("workbench", 77, -13, 0, "+w"), f.prop("workbench", 82, -13, 0, "+w")
    f.path([(74, -21, 7), (87, -21, 7)], "polished_basalt[axis=x]", joined=False)       # line shaft with belts
    for u in (75, 79, 83):
        f.line((u, -21, 6), (u, -19, 4), "cable_bundle", joined=True, only="air")
        f.cylinder(u, -20.5, 1.2, 0, 0, "dark_steel", axis="u", v=7.5, length=1)
    f.scenery("machine", 85, -21, 6, look="+w", type="fan", speed=0.25)
    f.lamp(78, -18, 8, "tube_light", "ceiling", "+w", mode="fault")
    f.line((78, -18, 9), (78, -18, 9), "chain")
    f.pile(85, -15, 3, 1.6, "rusted_panel 2, dark_steel, gravel", seed=5)
    f.sign(80, -22, 3, ["MACHINE SHOP", "GOGGLES ON", "SLEEVES UP", ""], "+w")
    body(f, 78, -16, 0, "+w")
    # G: tool crib, dark; a door leads to the boiler house
    for u in (89, 91, 95):
        f.prop("metal_shelf", u, -17, 0, "-w")
    lockers(f, 93, 4, -22, look="+w")
    f.prop("cable_reel", 96, -14, 0), f.prop("cable_reel", 94, -13, 0, 60)
    f.fill(90, 92, -24, -22, 0, 3, 0)
    f.door(90, -23, 0, "+w", open=True), f.door(91, -23, 0, "+w", open=True, hinge="right")
    f.lamp(97, -21, 3, "emergency_lamp_red", "wall", "+w")
    f.decal(89, -22, 2, "graffiti", "-w", variant=1)
    # H: fuel cage
    f.fill(98, 110, -22, -12, -1, 0, mix("dark_concrete 3, cracked_concrete, oily_gravel", scale=3))
    f.fence([(98, -13), (109, -13)], 4, torn=0.05, posts=4)
    f.fence([(98, -14), (98, -22)], 4, torn=0.05, posts=4)
    f.fill(98, 110, -22, -12, 4, 5, "chainlink_fence")
    f.fill(103, 105, -13, -12, 0, 3, 0)
    f.fill(98, 99, -21, -19, 0, 2, 0)                                       # cut open from the tool crib
    f.fill(105, 106, -14, -13, 0, 3, "chainlink_fence")                     # the door stands open
    for u, w, v in ((108, -21, 2), (107, -21, 0), (108, -20, 2), (106, -21, 1), (108, -18, 3), (100, -21, 2), (101, -20, 0)):
        f.prop("steel_drum", u, w, 0, variant=v)
    f.prop("jerrycans", 104, -18, 0, "+w", variant=0), f.prop("jerrycans", 103, -18, 0, 80, variant=1)
    f.prop("metal_shelf", 104, -19, 0, "+w")
    f.cylinder(99.5, -15.5, 1.4, 0, 0, "container_red", axis="u", v=2.2, length=3)
    f.fill(100, 102, -17, -14, 0, 1, "i_beam_rusted[axis=z]")
    f.pipe([(103, -21, 0), (103, -21, 3), (99, -21, 3)], "pipe_yellow", valves=3)
    f.decal(100, -12, 2, "metal_sign", "-w", variant=0), f.decal(107, -12, 2, "metal_sign", "-w", variant=0)
    f.lamp(104, -15, 3, "emergency_lamp_flicker", "ceiling")
    f.sign(102, -12, 2, ["FUEL CAGE", "2 CANS FILL", "ONE ENGINE", ""], "+w")
    f.sign(106, -14, 1, ["lock was cut", "from the INSIDE", "", ""], "-w", kind="post")
    f.fill(99, 109, -21, -13, 0, 1, B("oil_stain", down=True), lambda u, w, v: noise2(u * 3, w * 3, 5, 23) > 0.5, only="air")
    f.anchor("depot.fuel_cage", 104, -16, 0, look="-w")
    # pipes, ducts and cables along the whole aisle
    f.pipe([(15, -22, 8), (87, -22, 8)], "pipe_rusted", valves=11, only="air")
    f.pipe([(29, -14, 7), (87, -14, 7)], "duct", only="air")
    f.path([(17, -13, 8), (54, -13, 8), (78, -13, 8), (108, -13, 8)], "cable_bundle", sag=1, only="air")
    f.fill(85, 86, -14, -13, 3, 7, "duct")
    f.scenery("steam", 74, -22, 7, chance=0.3)
    for u in (22, 62, 94):
        f.lamp(u, -11, 6, "emergency_lamp_flicker", "wall", "+w", mode="on" if u != 94 else "fault")


# ---- the wall that is breached, and the freight bay behind it ----

@zone.part(0, 112)
def freight_bay(b):
    f = hall(b)
    U0, U1, W0, W1 = 36, 74, -44, -23
    f.fill(U0, U1, W0, W1, 0, 12, 0)
    f.fill(U0, U1, W0, W1, -1, 0, FLOOR)
    f.fill(U0, U1, W0, W1, -4, -1, "dark_concrete")
    e = lambda u, w, v: (u - U0 < 1) | (U1 - u < 1) | (w - W0 < 1)
    f.fill(U0, U1, W0, W1, 0, 7, BRICK, e)
    f.fill(U0, U1, W0, W1, 0, 1, "dark_concrete", e)
    f.fill(U0, U1, W0, W1, 6, 7, "dirty_concrete", e)
    f.fill(U0, U1, W0, W1, 7, 9, SHEET, lambda u, w, v: e(u, w, v) & (v < 7 + (w - W0) * 0.12))
    plane(f, U0 - 1, U1 + 1, W0 - 1, W1, 7, 9, "corrugated_rust")
    for u in range(40, 74, 8):
        f.beam((u, W0 + 1, 6), (u, W1 - 1, 8), "i_beam_rusted", only="air")
        for w in (-36, -29):
            f.line((u, w, 0), (u, w, 7), "i_beam_rusted")
    for u, w in ((41, -40), (57, -33), (66, -38)):
        f.fill(u - 2, u + 4, w - 2, w + 4, 6, 10, 0, lambda a, c, v: np.hypot(a - u, c - w) + noise2(a * 3, c * 3, 4, 2) < 2.2, only="corrugated")
    f.windows((U0, W0), (U0, W1), 3, 5, 3, 3, "industrial_window", 3, 0.4)
    # loading doors to the road: one with a truck backed in, one rolled down
    f.fill(45, 51, W0, W0 + 1, 0, 5, 0)
    f.fill(45, 51, W0, W0 + 1, 5, 6, "dark_steel")
    f.fill(59, 65, W0, W0 + 1, 0, 5, "corrugated_steel")
    f.fill(62, 65, W0, W0 + 1, 0, 1, 0)
    f.prop("wrecked_truck", 48, -45, 0, "-w")
    f.decal(61, W0 + 1, 2, "graffiti", "-w", variant=3)
    f.fill(U1 - 1, U1, -33, -31, 0, 3, 0)
    f.door(U1 - 1, -33, 0, "+u", open=True), f.door(U1 - 1, -32, 0, "+u", open=True, hinge="right")
    # goods
    for u, w, c, n in ((38, -42, "blue", 6), (38, -38, "grey", 7), (66, -43, "red", 7)):
        f.freight_container(u, w, 0, n, c)
    f.freight_container(66, -43, 3, 6, "green")
    r = f.rng("goods")
    for u, w in ((54, -41), (56, -41), (55, -38), (58, -39), (52, -34), (62, -36), (64, -33), (39, -31), (41, -30), (43, -33), (70, -36), (71, -29), (69, -27), (38, -26), (40, -27)):
        n = int(r.integers(1, 4))
        f.fill(u, u + 2, w, w + 2, 0, n, B(str(r.choice(["barrel", "old_planks", "container_grey", "scrap_planks"]))))
        if r.random() < .6:
            f.prop("supply_crate", u, w, n, float(r.integers(360)))
    f.prop("pallet", 60, -31, 0, 20), f.prop("pallet", 46, -31, 0, 70, variant=1), f.prop("steel_drum", 45, -28, 0, variant=3)
    f.prop("work_light", 44, -36, 0, 60, mode="on")
    f.lamp(63, -30, 5, "emergency_lamp_red", "wall", "+w")
    f.set(63, -29, 5, "i_beam_rusted")
    body(f, 52, -36, 0, "+w"), body(f, 65, -30, 0, "-u"), body(f, 47, -40, 0, "+w", "zombie_head")
    trail(f, [(48, -41), (51, -34), (55, -29), (57, -25)])
    f.sign(50, W0 + 1, 3, ["RELIEF GOODS", "FOR 200 PEOPLE", "ARRIVED DAY 3", ""], "+w")
    f.wear(U0, U1, W0, W1, 0, 9, 0.25)
    f.stain(U0 + 1, U1 - 1, W0 + 1, W1 - 5, 0, 3, "grime_stain", 0.14, "floor")
    f.litter(U0 + 1, U1 - 1, W0 + 1, -30, density=0.02)
    # the wall itself, u 49 to 61: patched, shored up, cracked through
    weak = mix("sooty_brick 5, broken_concrete 4, cracked_concrete 2, bricks 1, scrap_planks 1", scale=2.6, grain=0.6)
    f.fill(49, 62, -23, -22, 0, 8, weak)
    f.fill(48, 63, -23, -22, 8, 9, "dirty_concrete")
    f.fill(52, 58, -22, -21, 1, 6, weak, lambda u, w, v: np.hypot(u - 55, (v - 3) * 1.3) + noise3(u, v, w, 2, 3) < 2.3)      # it bulges inwards
    f.fill(53, 56, -23, -21, 5, 8, 0, lambda u, w, v: np.hypot(u - 54.5, v - 6.4) + noise3(u, v, w, 2, 6) * .6 < 1.5)         # hands came through here
    f.fill(59, 61, -23, -22, 0, 2, 0)                                                                                        # a gap at the floor
    f.set([59, 60], [-22, -22], [2, 2], B("scrap_planks"))
    f.set(61, -22, 0, "rebar_stubs"), f.set(58, -21, 0, "rebar_stubs")
    for u in (50, 54, 57):                                                   # shoring
        f.beam((u, -19, 0), (u, -22, 5), "i_beam_rusted", only="air")
        f.set(u, -18, 0, "old_planks")
    f.line((50, -22, 4), (58, -22, 4), B("creosote_timber", axis=f.axis("u")), only="air")
    f.decal(51, -22, 2, "graffiti", "-w", variant=2)
    f.decal(53, -21, 5, "grime_stain", "-w"), f.decal(55, -20, 2, "grime_stain", "-w"), f.decal(54, -20, 3, "grime_stain", "-w")
    f.stain(49, 62, -22, -20, 0, 7, "grime_stain", 0.3, "walls")
    f.set([52, 53, 55, 56], [-22, -21, -21, -22], [0] * 4, B("rubble_layer", layers=4), only="air")
    f.anchor("depot.spawn_breach_west", 55, -27, 0, look="+w", box=(8, 8, 13))
    # they kept watch here
    f.barricade((53, -16), (58, -16), "sandbags_barricade")
    f.barricade((53, -16), (55, -16), "sandbags_barricade", v=1)
    chair(f, 54, -14, 0, "-w"), chair(f, 57, -14, 0, "-w")
    f.set(56, -14, 0, "barrel"), f.lamp(56, -14, 1, "lantern", "floor")
    f.prop("supply_crate", 59, -14, 0, 200, mode="on")
    f.sign(55, -17, 1, ["KEEP QUIET", "THEY HEAR", "ENGINES", ""], "+w", kind="post")
    body(f, 60, -17, 0, "-w")
    f.fill(50, 53, -17, -16, 0, 1, "creosote_timber[axis=x]"), f.fill(50, 52, -17, -16, 1, 2, "creosote_timber[axis=x]"), f.fill(50, 53, -15, -14, 0, 1, "creosote_timber[axis=x]")
    f.prop("work_light", 58, -18, 0, 200, mode="off")
    f.sign(52, -14, 1, ["BRACE IT", "before you", "start ANYTHING", ""], "+w", kind="post")
    place(f, "depot.breach_brace", 56, -18, 0, look="-w")


# ---- the boiler house ----

@zone.part(0, 112)
def boiler_house(b):
    f = hall(b)
    U0, U1, W0, W1 = 77, 99, -39, -23
    f.fill(U0, U1, W0, W1, 0, 12, 0)
    f.fill(U0, U1, W0, W1, -4, -1, "dark_concrete")
    f.fill(U0, U1, W0, W1, -1, 0, mix("dark_concrete 3, cracked_concrete 2, slag 0.15", scale=4))
    e = lambda u, w, v: (u - U0 < 1) | (U1 - u < 1) | (w - W0 < 1)
    f.fill(U0, U1, W0, W1, 0, 9, BRICK, e)
    f.fill(U0, U1, W0, W1, 8, 9, "dirty_concrete")
    f.fill(U0, U1, W0, W1, 9, 10, BRICK, e)
    f.fill(U0, U1, W0, W1, 8, 9, 0, lambda u, w, v: np.hypot(u - 92, w + 31) + noise2(u * 3, w * 3, 5, 3) * 1.6 < 3.2)
    f.windows((U0, W0), (U1 - 1, W0), 3, 7, 3, 2, "industrial_window", 3, 0.4)
    f.windows((U1 - 1, W0), (U1 - 1, W1), 4, 7, 2, 2, "industrial_window", 8, 0.4)
    f.fill(U1 - 1, U1, -36, -33, 0, 4, 0)                                   # to the yard
    f.fill(U1 - 1, U1, -37, -32, 4, 5, "dark_steel")
    for w in (-36, -31):                                                     # two boilers
        f.cylinder(79, w, 2.3, 0, 0, mix("rusted_panel 4, dark_steel 2", scale=3), axis="u", v=2.6, length=9)
        f.cylinder(82, w, 2.45, 0, 0, "dark_steel", axis="u", v=2.6, length=1)
        f.cylinder(85, w, 2.45, 0, 0, "dark_steel", axis="u", v=2.6, length=1)
        f.fill(79, 88, w - 2, w + 2, 0, 1, "sooty_brick")
        f.set([88, 88], [w - 1, w], [1, 1], B("blast_furnace", facing=f.face("+u"), lit=w == -31))
        f.fill(87, 88, w - 1, w + 1, 3, 4, "steel_panel")
        f.pipe([(81, w, 5), (81, w, 7), (81, -25, 7), (81, -23, 7)], "pipe_rusted", valves=4)
    glow(f, 89, -31, 2, 8)
    f.pipe([(85, -37, 5), (85, -38, 7), (85, -38, 10)], "pipe_steel")
    f.pile(93, -36, 3.4, 2.2, "coal_block 5, gravel, blackstone 2", layers=None)
    f.prop("diesel_generator", 95, -26, 0, "-u", mode="fault")
    f.prop("breaker_console", 88, -24, 0, "-w", mode="off"), f.prop("breaker_console", 87, -24, 0, "-w", mode="off")
    f.prop("jerrycans", 93, -25, 0, variant=1)
    for u in (92, 95):
        f.lamp(u, -24, 5, "tube_light", "wall", "-w", mode="off")
    f.path([(96, -26, 1), (96, -24, 6), (89, -24, 6), (88, -24, 3)], "cable_bundle", joined=True, only="air")
    f.lamp(97, -27, 3, "emergency_lamp_flicker", "wall", "-u"), f.sign(92, -21, 2, ["GENERATOR", "through here", "", ""], "+w", kind="post")
    place(f, "depot.generator", 94, -26, 0, look="+u")
    f.sign(89, -24, 2, ["STARTED IT TWICE", "THEY CAME TWICE", "leave it off", ""], "-w")
    f.lamp(U1 - 2, -30, 5, "emergency_lamp_red", "wall", "-u")
    f.lamp(78, -26, 4, "emergency_lamp_flicker", "wall", "+u", mode="fault")
    chair(f, 90, -29, 0, "-u")
    f.prop("field_cot", 91, -28, 0, "-w")
    f.set(90, -27, 0, "barrel"), candle(f, 90, -27, 1, 1)
    body(f, 94, -29, 0, "+u")
    f.pipe([(78, -24, 7), (98, -24, 7)], "pipe_rusted", valves=7, only="air")
    f.scenery("steam", 81, -28, 6, chance=0.4)
    f.wear(U0, U1, W0, W1, 0, 10, 0.25), f.stain(U0, U1, W0, W1, 0, 8, "rust_stain", 0.12, "walls")
    f.litter(U0 + 1, U1 - 1, W0 + 1, W1 - 1, items=("rubble_chunks", "paper_litter", "steel_drum"), density=0.015)
    # chimney
    f.fill(84, 93, -48, -40, 0, 3, "sooty_brick", lambda u, w, v: np.abs(u - 88.5) < 3.5)
    f.chimney(88.5, -44.5, 39, 3.4, 2.3, v=3, broken=5)
    f.fill(86, 91, -41, -39, 1, 3, "dark_steel")


# ---- the rooms on the left: medbay, canteen, and above them the dispatch office where everybody wakes ----

@zone.part(0, 112)
def rooms_left(b):
    f = hall(b)
    wall = PLASTER
    deck = mix("dirty_concrete 4, cracked_concrete 2", scale=4)
    # ---- the upper floor: v = 4 ----
    f.fill(61, 90, 11, 23, 3, 4, deck)
    f.fill(21, 45, 11, 23, 3, 4, deck)
    for u0, u1 in ((61, 90), (21, 45)):
        f.fill(u0, u1, 11, 12, 3, 4, "dark_steel")
        f.fill(u0, u1, 10, 11, 3, 4, B("i_beam_rusted", axis=f.axis("u")), lambda u, w, v: noise2(u * 3, 0, 7, 3) > -0.8)
    # ---- dispatch office, u 73..86 ----
    f.fill(72, 87, 12, 13, 4, 8, wall)
    f.fill(73, 86, 12, 13, 5, 7, "industrial_window")
    f.fill(76, 78, 12, 13, 4, 7, 0)                                                    # a window torn out: the short way down
    f.fill(80, 81, 12, 13, 5, 7, "broken_glass"), f.fill(84, 85, 12, 13, 6, 7, 0)
    for u in (72, 86):
        f.fill(u, u + 1, 12, 23, 4, 8, wall)
    f.fill(61, 87, 12, 23, 8, 9, "old_planks", lambda u, w, v: noise2(u * 3, w * 3, 7, 5) > -0.62)
    f.fill(73, 86, 13, 23, 3, 4, mix("station_floor 5, dirty_concrete 1", scale=4))
    f.fill(86, 87, 15, 17, 4, 7, 0)                                                    # door to the landing
    f.fill(72, 73, 19, 20, 4, 6, 0), f.door(72, 19, 4, "+u", kind="spruce_door", open=True)
    f.prop("radio_desk", 82, 13, 4, "+w", mode="fault")
    f.anchor("depot.radio_console", 82, 14, 4, look="-w")
    f.anchor("depot.spawn_room", 78, 18, 4, look="-w", box=(8, 4, 10))
    f.lamp(82, 14, 7, "tube_light", "ceiling", "+w", mode="fault")
    f.lamp(77, 18, 7, "tube_light", "ceiling", "+u", mode="fault")
    f.lamp(74, 13, 7, "emergency_lamp_flicker", "wall", "+w")
    f.lamp(85, 21, 6, "emergency_lamp_red", "wall", "-u")
    # where they slept
    f.prop("field_cot", 74, 22, 4, "-w"), f.prop("field_cot", 78, 22, 4, "-w"), f.prop("field_cot", 82, 22, 4, "-w"), f.prop("field_cot", 73, 16, 4, "+u")
    for u, w, c in ((76, 21, "gray"), (80, 21, "brown"), (74, 20, "green")):
        f.set(u, w, 4, f"{c}_carpet")
    f.set(76, 22, 4, "barrel"), candle(f, 76, 22, 5, 3)
    f.set(80, 22, 4, "barrel"), f.set(80, 22, 5, "lantern")
    f.prop("desk_wreck", 85, 19, 4, "-u"), f.prop("metal_shelf", 85, 21, 4, "-u")
    f.prop("control_console", 79, 13, 4, "+w", mode="off")
    chair(f, 82, 15, 4, "-w"), chair(f, 80, 15, 4, "-w")
    f.set(75, 13, 4, "barrel"), f.set(75, 13, 5, "potted_dead_bush")
    f.container(84, 22, 4, "barrel", [("minecraft:bread", 4), ("minecraft:baked_potato", 3), ("minecraft:apple", 2)], "up")
    f.fill(86, 87, 18, 22, 5, 7, "white_concrete")
    f.sign(85, 18, 6, ["CONVOY", "leaves 06:00", "MILITARY", "EXTRACTION"], "-u")
    f.sign(85, 20, 6, ["TO DO", "battery - alcove", "fuel - cage", "gate - lever"], "-u")
    f.sign(85, 19, 5, ["we have", "ONE TRAIN", "and no hands", ""], "-u")
    f.decal(85, 21, 5, "poster", "+u", variant=0)
    f.decal(79, 13, 5, "paper_litter", "down")
    for u, w in ((77, 15), (81, 18), (84, 16), (75, 18), (79, 20)):
        f.decal(u, w, 4, "paper_litter")
    f.decal(77, 13, 4, "glass_shards"), f.decal(76, 13, 4, "glass_shards")
    # below the torn window: crates and pallets make steps
    f.set([76, 77, 76, 77, 78], [10, 10, 9, 9, 10], [0, 0, 0, 0, 0], "barrel")
    f.set([76, 77], [10, 10], [1, 1], "old_planks"), f.set(76, 11, 0, "old_planks"), f.set(77, 11, 0, "old_planks")
    f.set([76, 77], [11, 11], [1, 1], "old_planks"), f.set([76, 77], [11, 11], [2, 2], B("old_planks_slab", type="bottom"))
    f.set([76, 77], [11, 11], [3, 3], 0), f.set([76, 77], [10, 10], [3, 3], 0)
    f.prop("pallet", 78, 9, 0, 15, variant=0)
    # ---- the landing and the main stairs ----
    f.fill(86, 90, 12, 18, 3, 4, deck)
    f.fill(87, 90, 18, 23, 3, 4, "old_planks", lambda u, w, v: noise2(u * 4, w * 4, 4, 9) > -0.3)
    f.fill(89, 90, 18, 23, 4, 5, 0)
    end = f.stairs(93, 16, 0, 4, 3, "-u", "dirty_concrete")
    f.railing(87, 90, 11, 18, 4, "-w+u", gaps=[(89, 90, 14, 17)])
    f.railing(87, 90, 18, 23, 4, "+u")
    f.lamp(88, 12, 7, "emergency_lamp_flicker", "wall", "-w"), f.set(88, 13, 7, "i_beam_rusted"), f.line((88, 13, 8), (88, 13, 10), "i_beam_rusted")
    f.sign(87, 18, 6, ["DISPATCH", "", "BAY 2", ""], "+u")
    f.lamp(94, 22, 5, "emergency_lamp_flicker", "wall", "-w")
    # ---- bunk room behind the dispatch office, u 61..72 ----
    f.fill(61, 73, 12, 13, 4, 8, wall), f.fill(61, 62, 12, 23, 4, 8, wall)
    f.fill(63, 71, 12, 13, 5, 7, "industrial_window"), f.fill(66, 68, 12, 13, 5, 7, "broken_glass")
    f.fill(61, 62, 13, 15, 4, 7, 0)
    for u in (63, 66, 69):
        bunk(f, u, 22, 4, "-w")
    lockers(f, 63, 5, 13, 4, "+w")
    f.set(68, 21, 4, "barrel"), candle(f, 68, 21, 5, 2)
    f.stain(62, 72, 13, 23, 4, 5, "grime_stain", 0.3, "floor")
    trail(f, [(70, 20), (64, 14), (58, 13)], 4)
    f.decal(62, 18, 5, "graffiti", "-u", variant=0)
    f.sign(71, 21, 6, ["mia", "tomas", "old reza", "(gone, day 30)"], "-u")
    f.lamp(66, 17, 7, "tube_light", "ceiling", "+w", mode="fault")
    # the catwalk to the loft above the medbay
    f.catwalk(45, 61, 12, 14, 4, rail="+w-w", hang=11)
    f.fill(53, 54, 13, 14, 3, 4, 0), f.set(53, 13, 3, "steel_grating[half=bottom]")
    # ---- canteen below the office ----
    f.fill(61, 87, 12, 13, 0, 3, wall)
    f.fill(64, 67, 12, 13, 1, 3, "industrial_window"), f.fill(70, 74, 12, 13, 1, 3, "broken_glass"), f.fill(81, 84, 12, 13, 1, 3, "industrial_window")
    for u in (61, 78, 86):
        f.fill(u, u + 1, 12, 23, 0, 3, wall)
    f.fill(68, 70, 12, 13, 0, 3, 0), f.fill(61, 62, 16, 18, 0, 3, 0), f.fill(78, 79, 19, 21, 0, 3, 0), f.fill(86, 87, 19, 20, 0, 2, 0)
    f.fill(62, 78, 13, 23, -1, 0, mix("station_floor 5, cracked_concrete 1", scale=4)), f.fill(79, 86, 13, 23, -1, 0, TILES)
    for u in (64, 71):
        table(f, u, u + 4, 16, 18)
        for k in range(4):
            if (u + k) % 3:
                chair(f, u + k, 15, 0, "+w")
            if (u + k) % 4:
                chair(f, u + k, 18, 0, "-w")
    f.set([64, 66, 72, 73], [16, 17, 16, 17], [1] * 4, ["flower_pot", "candle[candles=2,lit=true]", "candle[candles=1,lit=true]", "flower_pot"][0]), candle(f, 66, 17, 1, 2), candle(f, 72, 16, 1, 3)
    chair(f, 69, 20, 0, "+u"), body(f, 76, 21, 0, "-u")
    f.prop("metal_shelf", 62, 22, 0, "-w"), f.prop("metal_shelf", 65, 22, 0, "-w"), f.prop("waiting_bench", 72, 22, 0, "-w")
    f.decal(77, 15, 1, "poster", "+u", variant=5), f.decal(77, 17, 1, "poster", "+u", variant=1), f.decal(62, 20, 1, "poster", "-u", variant=2)
    f.sign(68, 22, 2, ["RATIONS", "1 TIN A DAY", "children first", ""], "-w")
    f.lamp(70, 17, 2, "tube_light", "ceiling", "+w", mode="fault"), f.lamp(82, 17, 2, "tube_light", "ceiling", "+u", mode="fault")
    # kitchen
    for u, m in ((80, "smoker"), (81, "furnace"), (82, "cauldron"), (83, "smooth_stone"), (84, "smooth_stone"), (85, "barrel")):
        f.set(u, 22, 0, B(m, facing=f.face("-w")) if m in ("smoker", "furnace") else m)
    f.fill(79, 80, 13, 17, 0, 1, "smooth_stone"), f.set(79, 15, 1, "flower_pot")
    f.prop("metal_shelf", 85, 14, 0, "-u")
    f.container(84, 13, 0, "barrel", [("minecraft:dried_kelp", 6), ("minecraft:cooked_cod", 2)], "up")
    f.stain(79, 86, 13, 22, 0, 3, "grime_stain", 0.2, "all")
    # ---- medbay, u 22..35, and the security lockers behind it ----
    f.fill(21, 45, 12, 13, 0, 3, wall)
    for u in (21, 35, 44):
        f.fill(u, u + 1, 12, 23, 0, 3, wall)
    f.fill(22, 45, 13, 23, -1, 0, TILES), f.fill(36, 44, 13, 23, -1, 0, mix("station_floor 4, cracked_concrete 1", scale=4))
    f.fill(24, 27, 12, 13, 1, 3, "industrial_window"), f.fill(33, 35, 12, 13, 1, 3, "broken_glass"), f.fill(38, 42, 12, 13, 1, 3, "iron_bars")
    f.fill(29, 31, 12, 13, 0, 3, 0), f.fill(35, 36, 19, 21, 0, 3, 0), f.fill(44, 45, 16, 18, 0, 3, 0)
    f.door(29, 12, 0, "-w", kind="iron_door", open=True)
    for u in (23, 26, 29):
        f.prop("field_cot", u, 22, 0, "-w")
        drape(f, 19, 23, u + 2, 0, 3, "white_wool", 0.5, along="w")
        f.decal(u, 21, 0, "grime_stain")
    f.prop("field_cot", 22, 16, 0, "+u")
    f.line((22, 17, 0), (22, 17, 2), "chain"), f.line((22, 14, 0), (22, 14, 2), "chain")
    f.fill(26, 28, 15, 17, 0, 1, "smooth_quartz_slab[type=top]"), f.decal(26, 15, 1, "grime_stain"), f.decal(27, 16, 1, "grime_stain")
    f.lamp(27, 16, 2, "tube_light", "ceiling", "+w", mode="on")
    f.lamp(33, 20, 2, "emergency_lamp_red", "ceiling")
    for w in (14, 16):
        f.prop("supply_locker_world", 34, w, 0, "-u", mode="off")
    f.prop("supply_locker_world", 34, 15, 0, "-u", mode="on"), f.prop("supply_crate", 34, 13, 0, "-u", mode="on")
    f.anchor("depot.locker_medbay", 32, 15, 0, look="+u")
    f.set(33, 22, 0, "water_cauldron[level=1]")
    f.sign(24, 13, 2, ["BED 4", "bitten 02:10", "turned 05:40", "do NOT untie"], "+w")
    f.sign(32, 13, 2, ["MEDICAL", "wash first", "ask later", ""], "+w")
    f.sign(31, 11, 2, ["FIRST AID", "+ SECURITY", "", ""], "-w")
    f.decal(28, 11, 2, "graffiti", "+w", variant=3)
    f.decal(34, 18, 1, "poster", "+u", variant=5)
    f.stain(22, 35, 13, 23, 0, 3, "grime_stain", 0.24, "all"), f.litter(23, 34, 13, 21, items=("paper_litter", "paper_litter", "rubble_chunks"), density=0.05)
    trail(f, [(30, 11), (30, 17), (24, 17)])
    lockers(f, 36, 8, 13, 0, "+w", 0.6)
    f.prop("desk_wreck", 40, 21, 0, "-w"), f.prop("supply_crate", 37, 21, 0, 30, mode="on"), f.prop("metal_shelf", 42, 22, 0, "-w")
    f.set(43, 13, 0, 0)
    f.sign(39, 22, 2, ["ARMOURY", "sign out each", "ROUND", ""], "-w"), f.sign(36, 17, 1, ["1 pistol left", "3 clips", "for the end", ""], "+u")
    f.lamp(40, 18, 2, "emergency_lamp_flicker", "ceiling", mode="fault")
    # ---- the loft above the medbay: where the families lived ----
    f.railing(21, 45, 11, 23, 4, "-w-u", gaps=[(21, 22, 16, 18)])
    f.ladder(20, 17, 0, 4, "-u", back="i_beam_rusted")
    f.set(21, 17, 3, "dark_steel")
    for u, w, look in ((24, 21, "-w"), (30, 21, "-w"), (36, 21, "-w"), (24, 14, "+w"), (35, 14, "+w")):
        f.prop("field_cot", u, w, 4, look)
    for u in (28, 34, 41):
        drape(f, 15, 23, u, 5, 8, ("white_wool", "light_gray_wool", "brown_wool")[u % 3], 0.4, along="w")
        f.line((u, 14, 8), (u, 22, 8), "chain[axis=z]")
    f.set([26, 32, 38], [22, 22, 22], [4] * 3, "barrel"), candle(f, 26, 22, 5, 2), candle(f, 38, 22, 5, 3)
    f.set([31, 32, 33], [16, 17, 16], [4] * 3, ["red_carpet"][0]), f.set(33, 17, 4, "white_carpet")
    f.sign(33, 22, 6, ["1 2 3 4 5", "6 7 8 9 10", "ready or not", ""], "-w")
    f.sign(37, 22, 6, ["mama went", "to look for", "water", ""], "-w")
    f.set(39, 16, 4, "note_block"), f.set(40, 21, 4, "crafting_table"), f.prop("supply_crate", 43, 21, 4, 200)
    f.litter(22, 44, 13, 21, v=4, items=("paper_litter", "paper_litter", "rubble_chunks"), density=0.03, up=2)
    f.line((32, 17, 8), (32, 17, 10), "chain"), f.lamp(32, 17, 7, "lantern", "ceiling")
    # ---- the open bay between them, u 45..61: way to the wagon shop ----
    f.fill(47, 57, 23, 25, 0, 6, 0), f.fill(46, 58, 23, 24, 6, 7, "dark_steel")
    f.fill(46, 60, 14, 22, -1, 0, mix("rusted_panel 3, dark_steel"), lambda u, w, v: np.abs(np.abs(u - 52) - 1.5) < .5)
    f.fill(51, 54, 15, 21, 0, 1, "dark_steel"), f.fill(51, 54, 15, 21, 1, 2, "old_planks_slab")     # a hand car
    f.line((52, 18, 1), (52, 18, 2), "i_beam_yellow"), f.line((52, 16, 3), (52, 20, 3), "i_beam_yellow[axis=z]")
    wheelset(f, 57, 17, axis="u", gauge=2), f.prop("cable_reel", 47, 20, 0), f.prop("steel_drum", 46, 21, 0, variant=1), f.prop("steel_drum", 46, 19, 0, variant=0)
    f.lamp(59, 22, 5, "emergency_lamp_flicker", "wall", "-w"), f.lamp(46, 22, 5, "emergency_lamp_red", "wall", "-w")
    f.decal(60, 15, 1, "poster", "+u", variant=4), f.decal(60, 19, 2, "metal_sign", "+u", variant=3)
    f.sign(58, 22, 3, ["WAGON SHOP", "BAY 1", "", "keep shut"], "-w")
    # ---- breach on this side: a roller door that gave way, u 88..97 ----
    f.fill(88, 97, 23, 25, 0, 6, 0), f.fill(87, 98, 23, 24, 6, 7, "dark_steel")
    f.fill(88, 97, 23, 24, 3, 6, "corrugated_steel", lambda u, w, v: v > 3.6 + noise2(u * 4, 1, 4, 2) * 2.2 + (u - 92.5) * .35)
    f.fill(95, 97, 23, 24, 0, 4, "corrugated_steel")
    for u, w, v in ((89, 22, 0), (91, 21, 0), (93, 22, 0), (90, 24, 0)):
        f.set(u, w, v, B("corrugated_steel_slab", type="bottom"))
    f.beam((88, 24, 5), (93, 21, 1), "i_beam_rusted", only="air")
    f.barricade((87, 21), (91, 20), "sandbags_barricade", gap=.4)
    f.decal(97, 22, 3, "graffiti", "-u", variant=5)
    f.stain(86, 98, 18, 26, 0, 4, "grime_stain", 0.3, "all")
    f.prop("waiting_bench", 98, 22, 0, "-w")
    # ---- gate booth: lever, windows to both sides ----
    f.fill(104, 110, 8, 13, 0, 1, "tread_plate")
    f.fill(103, 104, 9, 12, 0, 1, B("tread_plate_stairs", facing=f.face("+u")))
    f.fill(104, 110, 12, 13, 1, 5, "steel_panel"), f.fill(105, 109, 12, 13, 2, 4, "industrial_window")
    f.fill(104, 105, 8, 9, 1, 5, "steel_panel"), f.fill(104, 110, 8, 13, 5, 6, "corrugated_rust")
    f.railing(105, 110, 8, 12, 1, "-w")
    f.fill(110, 111, 10, 12, 2, 4, "industrial_window")
    f.prop("gate_lever", 109, 9, 2, "-u", mode="off")
    f.anchor("depot.gate_control", 108, 9, 1, look="+u")
    f.prop("control_console", 109, 11, 1, "-u", mode="off")
    f.lamp(108, 11, 4, "emergency_lamp_red", "ceiling"), f.lamp(105, 9, 6, "warning_beacon_spin", "floor")
    f.sign(104, 7, 3, ["GATE", "hold lever", "10 SECONDS", "it is LOUD"], "-w"), f.set(104, 8, 3, "steel_panel")
    f.decal(109, 7, 3, "metal_sign", "+u", variant=4)
    # side door to the yard
    f.fill(110, 111, 17, 19, 0, 3, 0), f.door(110, 17, 0, "+u", open=True, hinge="left"), f.set(110, 18, [0, 1], "chainlink_torn")
    f.prop("exit_sign", 109, 17, 3, "-u", mode="on")
    f.prop("wrecked_hatchback", 100, 19, 0, 75)
    f.prop("tire_stack", 105, 20, 0, variant=2), f.prop("tire_stack", 107, 21, 0, variant=1)
    # ---- wall pipes and cables ----
    f.pipe([(46, 22, 7), (60, 22, 7)], "pipe_rusted", valves=6, only="air"), f.pipe([(87, 22, 7), (109, 22, 7)], "pipe_rusted", valves=9, only="air")
    f.path([(16, 12, 7), (44, 12, 9), (61, 12, 9), (100, 12, 8)], "cable_bundle", sag=1, only="air")
    for u in (30, 46, 102):
        f.lamp(u, 10, 6, "emergency_lamp_flicker", "wall", "-w", mode="on")
    f.anchor("depot.spawn_breach_east", 92, 27, 0, look="-w")
    f.anchor("depot.cam_intro_pan", 96, 8, 6, look=194)
    f.anchor("depot.train_start", 90, 0, 0, look="+u")


# ---- the wagon shop behind the left wall ----

@zone.part(0, 112)
def wagon_shop(b):
    f = hall(b)
    U0, U1, W0, W1 = 18, 68, 24, 47
    f.fill(U0, U1, W0, W1, 0, 16, 0)
    f.fill(U0, U1, W0, W1, -4, -1, "dark_concrete")
    f.fill(U0, U1, W0, W1, -1, 0, FLOOR)
    e = lambda u, w, v: (u - U0 < 1) | (U1 - u < 1) | (W1 - w < 1)
    f.fill(U0, U1, W0, W1, 0, 5, BRICK, e)
    f.fill(U0, U1, W0, W1, 0, 1, "dark_concrete", e)
    f.fill(U0, U1, W0, W1, 5, 9, SHEET, e)
    f.windows((U0, W1 - 1), (U1 - 1, W1 - 1), 3, 7, 4, 3, "industrial_window", 4, 0.4)
    f.windows((U0, W0), (U0, W1 - 1), 5, 8, 3, 3, "industrial_window", 3, 0.4)
    for u in range(U0 + 4, U1 - 2, 8):
        for w in (25, 45):
            f.line((u, w, 0), (u, w, 8), "i_beam_rusted")
        f.beam((u, 25, 8), (u, 45, 8), "i_beam_rusted", only="air")
    # saw-tooth roof: glass towards the rear of each tooth
    for k in range(5):
        a = U0 + k * 10
        plane(f, a, a + 10, W0, W1, 13, 9, "corrugated_rust", along="u")
        f.fill(a, a + 1, W0, W1, 9, 13, "industrial_window", lambda u, w, v: noise3(u, v, w, 3, 3) > -0.6)
        f.fill(a, a + 10, W1 - 1, W1, 9, 13, SHEET, lambda u, w, v, a=a: v < 13 - (u - a) * .4)
    f.fill(30, 44, 30, 44, 8, 14, 0, lambda u, w, v: np.hypot(u - 36, w - 38) + noise2(u * 3, w * 3, 5, 4) * 2 < 4, only="corrugated|window")
    # track with a coach over the pit
    f.fill(U0 + 1, U1, 32, 37, -1, 0, mix("rusted_panel 3, dark_steel"), lambda u, w, v: np.abs(np.abs(w - 34.5) - 1.5) < .5)
    f.fill(34, 58, 34, 35, -3, 0, 0), f.fill(33, 59, 33, 36, -4, -3, "dark_concrete"), f.fill(33, 59, 33, 36, -3, -1, "dark_concrete", lambda u, w, v: np.abs(w - 34.5) > .6)
    f.stairs(55, 34, -3, 3, 1, "+u", "dirty_concrete"), f.stairs(36, 34, -3, 3, 1, "-u", "dirty_concrete")
    f.lamp(41, 34, -3, "emergency_lamp_red", "floor"), f.lamp(50, 34, -3, "emergency_lamp_red", "floor", mode="fault")
    f.box(36, 55, 33, 37, 1, 2, "dark_steel"), f.clear(37, 54, 34, 36, 1, 2), f.fill(37, 54, 34, 36, 1, 2, B("old_planks_slab", type="top"))
    for u in (37, 39, 51, 53):
        f.set([u, u], [33, 36], [0, 0], "polished_basalt[axis=z]")
    f.shell(36, 55, 33, 37, 2, 6, mix("red_terracotta 4, scrap_planks 2, old_planks 2", scale=3))
    f.fill(36, 55, 33, 37, 5, 6, mix("scrap_planks 2, old_planks 2, corrugated_rust 1", scale=3), lambda u, w, v: noise2(u * 3, w * 3, 4, 7) > -0.4)
    for u in (39, 42, 46, 49, 52):
        f.fill(u, u + 2, 33, 37, 3, 5, "glass_pane" if u % 2 else 0, only="solid")
        f.clear(u, u + 2, 34, 36, 3, 5)
    f.fill(44, 45, 33, 34, 2, 4, 0)
    f.set(44, 32, 0, "old_planks"), f.set(44, 32, 1, "old_planks_slab[type=bottom]"), f.set(43, 32, 0, "old_planks_slab[type=bottom]")
    for u in (38, 41, 48, 51):
        chair(f, u, 35, 2, "+u")
    f.set(53, 35, 2, "barrel"), candle(f, 53, 35, 3, 3), f.head(47, 34, 2, "skeleton_skull", "-u"), f.decal(46, 34, 2, "grime_stain")
    # the last camp, u 20..32
    f.tent(21, 39, length=6, width=5, mat="green_wool"), f.tent(28, 40, length=5, width=5, mat="gray_wool")
    f.set(27, 35, 0, B("campfire", lit=False)), f.set([25, 27, 29], [35, 37, 35], [0] * 3, B("stripped_spruce_log", axis="x"))
    for u, w in ((22, 26), (25, 26), (28, 26)):
        f.prop("field_cot", u, w, 0, "+w")
    drape(f, 20, 32, 30, 2, 4, "white_wool", 0.6), f.line((20, 30, 4), (32, 30, 4), "chain[axis=x]"), f.line((20, 30, 0), (20, 30, 5), "spruce_fence"), f.line((32, 30, 0), (32, 30, 5), "spruce_fence")
    f.sign(19, 33, 2, ["33 PEOPLE", "", "then 20", "then 6"], "+u"), f.sign(19, 36, 2, ["we shut the", "door on the", "others", "forgive us"], "+u")
    f.barricade((20, 32), (20, 37), "sandbags_barricade"), f.barricade((34, 28), (34, 31), "sandbags_barricade", rows=2)
    body(f, 30, 33, 0, "-w"), body(f, 24, 32, 0, "+u"), body(f, 36, 29, 0, "+w")
    trail(f, [(28, 33), (36, 28), (46, 27), (52, 20)])
    f.stain(19, 40, 25, 46, 0, 3, "grime_stain", 0.18, "floor")
    f.litter(20, 34, 25, 46, items=("paper_litter", "paper_litter", "rubble_chunks", "steel_drum"), density=0.03)
    f.set(31, 38, 0, "cauldron"), f.set(23, 36, 0, "barrel"), f.set(23, 36, 1, "lantern")
    # tools along the outer wall
    f.prop("workbench", 48, 45, 0, "-w"), f.prop("workbench", 52, 45, 0, "-w"), f.prop("metal_shelf", 56, 45, 0, "-w"), f.prop("metal_shelf", 59, 45, 0, "-w")
    lathe(f, 40, 45, n=4), drill(f, 45, 44)
    wheelset(f, 61, 38), wheelset(f, 64, 38), f.prop("cable_reel", 60, 28, 0), f.prop("cable_reel", 61, 27, 0, 50)
    f.prop("diesel_generator", 63, 27, 0, "+w", mode="off"), f.prop("work_light", 46, 40, 0, "-w", mode="on")
    f.fill(56, 60, 24, 26, 0, 2, "barrel", lambda u, w, v: noise3(u, v, w, 2, 9) > -0.2)
    f.prop("supply_crate", 60, 31, 0, "+u", mode="on"), f.prop("workbench", 61, 30, 0, "+w"), f.prop("work_light", 58, 31, 0, 30, mode="on")
    f.sign(63, 30, 1, ["12 of us", "took the first", "train. This is", "for the second."], "+w", kind="post")
    f.fill(56, 58, 30, 31, 0, 2, "old_planks"), f.set(57, 30, 2, "potted_dead_bush")
    place(f, "depot.wagon_shop", 61, 33, 0, look="-w")
    # doors: to the yard road, and a person's door
    f.fill(U1 - 1, U1, 31, 38, 0, 6, 0), f.fill(U1 - 1, U1, 30, 39, 6, 7, "dark_steel")
    f.fill(U1 - 1, U1, 31, 34, 0, 6, "corrugated_steel"), f.fill(U1 - 1, U1, 36, 38, 4, 6, "corrugated_steel")
    f.fill(U0, U0 + 1, 31, 38, 0, 6, "corrugated_steel"), f.fill(U0 + 1, U0 + 2, 31, 38, 2, 3, "i_beam_rusted[axis=z]")
    f.decal(19, 35, 4, "graffiti", "-u", variant=0)
    f.lamp(47, 25, 5, "emergency_lamp_flicker", "wall", "+w", mode="fault"), f.lamp(62, 45, 4, "emergency_lamp_flicker", "wall", "-w"), f.lamp(20, 40, 4, "emergency_lamp_red", "wall", "+u")
    f.wear(U0, U1, W0 + 1, W1, 0, 14, 0.25), f.overgrow(28, 46, 28, 46, 0, 9, "dead", 0.18)


@zone.part(0, 112)
def side_yards(b):
    """Open ground left and right of the hall, seen through the breaches: the ways round the building."""
    f = hall(b)
    pave = mix("cracked_concrete 3, cracked_asphalt 4, oily_gravel 2, dead_soil 1", scale=5)
    f.fill(68, 114, 24, 46, -1, 0, pave), f.fill(-6, 114, -58, -45, -1, 0, mix("cracked_asphalt 6, oily_gravel 1.5, dead_soil 1", scale=5))
    f.fill(74, 77, -45, -23, -1, 0, pave), f.fill(99, 114, -45, -23, -1, 0, pave)
    # left: the yard the crowd came through
    f.fence([(114, 46), (68, 46)], 3, torn=0.35, wire=True, posts=5)
    f.fill(76, 81, 45, 48, 0, 5, 0)
    f.prop("wrecked_van", 80, 43, 0, 150), f.prop("wrecked_car", 98, 38, 0, 20), f.prop("wrecked_hatchback", 88, 40, 0, 250)
    f.freight_container(102, 41, 0, 9, "blue"), f.freight_container(103, 41, 3, 7, "red")
    f.freight_container(70, 41, 0, 5, "green")
    for u, w, v in ((72, 27, 0), (73, 28, 2), (86, 31, 3), (109, 30, 1), (110, 31, 0)):
        f.prop("steel_drum", u, w, 0, variant=v)
    f.barricade((84, 34), (92, 33), "jersey_barrier", gap=.3), f.prop("traffic_cone", 90, 35, 0, variant=1)
    f.prop("work_light", 100, 27, 0, 200, mode="on")
    for u, w, d in ((87, 29, "+u"), (94, 31, "-u"), (96, 28, "+w"), (90, 35, "-w")):
        body(f, u, w, 0, d)
    f.stain(84, 100, 24, 38, 0, 2, "grime_stain", 0.28, "floor"), f.litter(69, 112, 25, 45, items=("paper_litter", "rubble_chunks", "vehicle_debris", "traffic_cone"), density=0.02)
    fire(f, 109, 34, 0, 0.6, level=14, smoke=1)
    f.set(109, 34, 0, "steel_drum")
    puddle(f, 77, 35, 3, seed=5), puddle(f, 97, 32, 2.4, seed=8)
    f.lamp(83, 24, 6, "emergency_lamp_flicker", "wall", "+w"), f.lamp(104, 24, 6, "emergency_lamp_flicker", "wall", "+w", mode="fault")
    # graves by the fence
    for k, n in enumerate((["ANNA", "", "", ""], ["J. PARK", "driver", "", ""], None, ["the twins", "", "", ""], None)):
        grave(f, 88 + k * 3, 43, 0, n)
    # right: the road behind the freight bay
    f.streetlight(68, -48, 0, 7, "-w"), f.streetlight(20, -48, 0, 7, "-w", lit=False), f.streetlight(100, -48, 0, 7, "-w", lit=False)
    f.prop("wrecked_car", 26, -52, 0, 10), f.prop("wrecked_van", 72, -53, 0, 190), f.prop("wrecked_car", 86, -51, 0, 60), f.prop("wrecked_truck", 106, -52, 0, 20)
    f.fence([(-6, -59), (114, -59)], 3, torn=0.25, wire=True, posts=5)
    f.barricade((97, -47), (97, -56), "jersey_barrier", gap=.2), f.barricade((111, -46), (111, -40), "sandbags_barricade", rows=2)
    puddle(f, 58, -51, 3.4, seed=11), puddle(f, 91, -54, 2.6, seed=12)
    f.litter(-4, 112, -58, -46, items=("paper_litter", "rubble_chunks", "vehicle_debris", "tire_stack"), density=0.015)
    f.lamp(99, -31, 5, "emergency_lamp_flicker", "wall", "+u"), f.lamp(74, -28, 5, "emergency_lamp_red", "wall", "+u")
    f.freight_container(104, -34, 0, 8, "grey"), f.prop("cable_reel", 101, -27, 0), f.prop("pallet", 103, -28, 0, 20), f.prop("steel_drum", 102, -41, 0, variant=2)
    f.pile(76, -41, 2.6, 1.4, seed=4)


@zone.part(0, 112)
def lights(b):
    """The lamps of the big hall: pools of light on the train, darkness between them."""
    f = hall(b)
    r = f.rng("lamps")
    for u in range(18, 104, 12):
        for w in (-9, 8):
            if (u, w) in ((54, -9), (66, -9), (18, -9)):
                continue
            m = ("on", "fault", "off", "fault", "on")[int(r.integers(5))]
            f.line((u, w, 10), (u, w, 15), "chain")
            f.lamp(u, w, 9, "tube_light", "ceiling", "+w", mode=m)
    f.prop("work_light", 97, -8, 0, 150, mode="on")          # on the nose of the locomotive
    f.prop("work_light", 71, 8, 0, 200, mode="on")
    f.prop("work_light", 37, -9, 0, 40, mode="on")
    for u in (12, 34, 58, 82, 100):
        f.lamp(u, -22, 6, "emergency_lamp_flicker", "wall", "+w", mode="on" if u % 3 else "fault")
    f.lamp(106, -7, 4, "emergency_lamp_red", "wall", "-u"), f.lamp(106, 7, 7, "emergency_lamp_red", "wall", "-u")
    for w in (-8, 7):
        f.set(110, w, 5, "dirty_concrete"), f.lamp(109, w, 5, "emergency_lamp_red", "wall", "-u")
    f.scenery("arc", 63, -11, 9, chance=0.25), f.scenery("arc", 90, 11, 9, chance=0.2), f.scenery("steam", 87, -14, 7, chance=0.3)
    # grey daylight from the skylights and holes
    ambient(f, 8, 108, -10, 10, 7, 11, 10), ambient(f, 16, 108, -22, -13, 5, 9, 9), ambient(f, 46, 60, 13, 22, 5, 7, 7)
    ambient(f, 88, 104, 13, 22, 5, 8, 8), ambient(f, 62, 86, 13, 22, 2, 7, 6), ambient(f, 22, 44, 13, 22, 6, 7, 7), ambient(f, 62, 86, 13, 22, 6, 8, 7)
    glow(f, 77, 21, 2, 8), glow(f, 80, 21, 2, 8)
    ambient(f, 20, 67, 25, 45, 6, 9, 9), ambient(f, 38, 73, -43, -25, 4, 8, 8), ambient(f, 78, 98, -38, -25, 5, 10, 7)
