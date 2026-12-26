"""The refinery flats, s 3762 to 3925, and the way to the gorge, s 4036 to 4138: light behind the horde, columns, pipe bridges, burning tanks, the bridge keeper's house.

The lanes of the horde (side 14 to 28 on both sides) stay free of everything."""
from .base import *


def column(b, s, side, h, r=2.0):
    """A distillation column with platforms and rows of lamps, as on every refinery at night."""
    f = b.frame(s, side, "ground")
    f.box(-r - 1.4, r + 1.4, -r - 1.4, r + 1.4, -4, 1, "dark_concrete")
    f.cylinder(0, 0, r, 1, h, mix("steel_panel 4, rusted_panel 3, dark_steel", scale=5), hollow=1.2), f.cylinder(0, 0, r - .4, h, h + 1, "dark_steel")
    g = -1 if side > 0 else 1                                         # towards the train
    for i, k in enumerate(range(6, h - 1, 6)):
        f.cylinder(0, 0, r + 1.7, k, k + 1, "steel_grating", hollow=2.0)
        f.lamp(0, g * (r + 1.4), k + 1, "emergency_lamp_flicker", "floor", mode="on" if (i + int(s)) % 3 else "fault")
        f.lamp(r + 1.4, 0, k + 1, "emergency_lamp_red", "floor", mode="on"), f.lamp(-r - 1.4, 0, k + 1, "emergency_lamp_flicker", "floor", mode="on" if i % 2 else "off")
    f.pipe([(r + 1, 1, 0), (r + 1, 1, h - 2), (0, 1, h - 2)], "pipe_yellow" if int(s) % 2 else "pipe_rusted", only="air")
    f.lamp(0, 0, h + 1, "warning_beacon_red", "floor", mode="on")
    f.scenery("steam", 0, 0, h + 1, chance=0.1)


def pipe_bridge(b, s, h=10, arc=False):
    """Pipes on a truss across the line and both lanes, lit from below."""
    f = b.frame(s, 0, 0)
    for w in (-31, -12, 12, 31):
        for u in (-2, 2):
            f.post(u, w, h)
        f.beam((-2, w, h - 1), (2, w, h - 1), "i_beam_rusted")
    f.truss((-2, -33, h), (-2, 33, h), 3), f.truss((2, -33, h), (2, 33, h), 3)
    f.beam_round((0, -40, h + 2), (0, 40, h + 2), 1.1, "rusted_panel", flange=8)
    for w in (-24, -8, 8, 24):
        f.lamp(-2, w, h - 1, "emergency_lamp_red" if abs(w) < 10 else "emergency_lamp_flicker", "ceiling", mode="on")
    if arc:
        f.scenery("arc", 0, 9, h + 1, chance=0.03)


def ember(b, s, side, r):
    """Ground that burns: bright from within, with the fire of the effects above it."""
    f = b.frame(s, side, "ground")
    f.scorch(0, 0, r + 4)
    f.fill(-r - 1, r + 1, -r - 1, r + 1, -1, 0, mix("magma_block 3, shroomlight 3, blackstone 1", scale=1.6, grain=0.7), lambda u, w, v: np.hypot(u, w) + noise3(u, v, w, 3, 7) * 1.2 < r)
    f.scenery("fire", 0, 0, 0, radius=r, smoke=2)


@zone.part(3762, 3925, order=1)
def refinery_works(b):
    t = b.track(0)
    for i, s in enumerate((3770, 3790, 3813, 3837, 3861, 3885, 3909)):
        column(b, s, 35.5, 20 + (i * 7) % 15, 2.0 + 0.4 * (i % 2)), column(b, s + 5, -36.5, 22 + (i * 5) % 14, 2.0 + 0.4 * ((i + 1) % 2))
    pipe_bridge(b, 3792), pipe_bridge(b, 3846, 11, True), pipe_bridge(b, 3902)
    # floodlights behind the lanes: whoever runs there stands black against them
    for i, s in enumerate(range(3772, 3922, 25)):
        flood_mast(b.frame(s, 30.5, "ground"), 0, 0, 7, "-w", on=i % 3 != 2, heads=3), flood_mast(b.frame(s + 12, -30.5, "ground"), 0, 0, 7, "+w", on=i % 3 != 1, heads=3)
    for s, side, r in ((3782, 33, 2.6), (3806, -33, 3), (3830, 32.5, 3), (3854, -33, 2.6), (3878, 33, 3), (3898, -33, 3)):
        ember(b, s, side, r)
    # tank wagons on the loading track, close enough to flash past the window
    for s, w, kind, tilt in ((3776, 7.6, "tank", 0), (3822, 7.8, "tank", 3), (3866, -11.8, "tank", -4), (3893, 7.6, "hopper", 0)):
        f = b.frame(s, w, "ground", turn=tilt)
        f.wagon(0, 0, 0, kind, color="rusted_panel")
    for s in range(3768, 3922, 16):
        q = b.frame(s, 12.8 if (s // 16) % 2 else -12.8, "ground")
        q.line((0, 0, 0), (0, 0, 2), "pipe_yellow"), q.lamp(0, 0, 3, "emergency_lamp_flicker" if (s // 16) % 3 else "emergency_lamp_red", "floor", mode="on")


@zone.part(3918, 4070, order=1)
def cut_lights(b):
    """Embers and lamps in the cut, so that the rock and the horde behind its gaps stand out."""
    for s, side, r in ((3938, 31, 2.6), (3956, -31, 2.6), (3984, 31, 3), (4000, -31.5, 2.6), (4024, 31, 2.6)):
        ember(b, s, side, r)
    for s in (3930, 3962, 3990, 4022):
        f = b.frame(s, 0, 0)
        for w, k in ((6.4, "emergency_lamp_red"), (-6.4, "emergency_lamp_flicker")):
            f.line((-4.6, w, 0), (-4.6, w, 3), "pipe_thin"), f.lamp(-4.6, w, 4, k, "floor", mode="on")
    for i, s in enumerate((3946, 3976, 4006, 4040)):
        flood_mast(b.frame(s, 30.5 if i % 2 else -30.5, "ground"), 0, 0, 7, "-w" if i % 2 else "+w")


@zone.part(4036, 4138, order=1)
def way_to_gorge(b):
    """The last ground before the bridge: a power line that ends in the gorge, a convoy that turned back too late, the house of the bridge keeper."""
    t = b.track(0)
    ends = []
    for s, w, broken in ((4042, 40, False), (4084, 40, False), (4126, 41, True)):
        f = b.frame(s, w, "ground")
        ends.append(f.pylon(0, 0, 26, broken=broken)), f.lamp(0, 0, 27 if not broken else 0, "warning_beacon_red", "floor", mode="on") if not broken else None
    b.cables(ends[0], ends[1], sag=4)
    # the convoy beside the right lane
    r = b.rng("convoy")
    for i, (s, w) in enumerate(((4056, -33), (4066, -35), (4078, -32), (4089, -34.5), (4100, -32), (4111, -35))):
        f = b.frame(s, w, "ground")
        f.prop(("wrecked_truck", "wrecked_car", "wrecked_van", "wrecked_truck", "wrecked_hatchback", "wrecked_car")[i], 0, 0, 0, 180 + r.uniform(-25, 25))
        if i % 2:
            ember(b, s + 4, w - 4, 2)
    for s, w in ((4050, 31), (4082, 31), (4112, 31), (4070, -30.5), (4104, -30)):
        f = b.frame(s, w, "ground")
        f.line((0, 0, 0), (0, 0, 3), "pipe_steel"), f.lamp(0, 0, 4, "flood_light", look="-w" if w > 0 else "+w")
    # the keeper's house, lit: the last window before the bridge
    f = b.frame(4124, 14, 0, turn="grid")
    f.fill(-5, 6, -4, 5, -5, 0, "cracked_concrete"), f.clear(-5, 6, -4, 5, 0, 6)
    f.shell(-4, 5, -3, 4, 0, 4, mix("sooty_brick 5, bricks 2, cracked_stone_bricks", scale=4)), f.roof(-5, 6, -4, 5, 4, 3, "corrugated_rust", kind="gable")
    f.clear(-4, -3, 0, 2, 0, 3), f.fill(-2, 3, -3, -2, 1, 3, "industrial_window"), f.fill(-1, 3, 3, 4, 1, 3, "industrial_window"), f.fill(4, 5, 0, 2, 1, 3, "industrial_window")
    f.lamp(0, 0, 3, "tube_light", "ceiling", mode="on"), f.lamp(3, 2, 2, "emergency_lamp_flicker", "wall", "-w"), f.prop("control_console", 2, 2, 0, "-w", mode="fault"), f.prop("field_cot", -2, 2, 0, "+u")
    f.lamp(-5, 3, 2, "emergency_lamp_flicker", "wall", "-u"), f.sign(-5, -1, 2, ["GORGE BRIDGE", "KEEPER"], "-u")
    for s, w in ((4072, 6.6), (4100, 6.6), (4128, -6.6)):
        f = b.frame(s, w, "ground")
        f.line((0, 0, 0), (0, 0, 4), "pipe_steel"), f.lamp(0, 0, 5, "signal_head", look="-u", mode="fault")
        f.lamp(0, 0, 6, "warning_beacon_red", "floor", mode="on")
