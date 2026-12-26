"""Chapter 6: the evacuation facility, s 4450 to 4600.

    left of the train   platform, concourse under the broken station hall: check-in queues, triage tent, underpass, fallen helicopter, stairs to the
                        signal cabin (switch console); behind it the three wings of the terminal
    right of the train  narrow platform, the apron with buses and floodlights, the sunken substation, the blast-door booth; behind the train the hangar
                        in whose floor something has dug itself up
    the station hall    arches over the track from s 4500 to 4564. Its right half has come down, so that the train and the platform look at the hangar
"""
from .base import *
from .ground import HANGAR, PIT_DEPTH

HALL = (4500, 4564)
RADIUS, RISE = 31.0, 17.0
# each arch: s, and the parts that still stand, in degrees from the left foot (0) over the crown (90) to the right foot (180)
ARCHES = [(4500, [(0, 180)]), (4508, [(0, 128), (163, 180)]), (4516, [(0, 101), (146, 180)]), (4524, [(0, 112), (158, 180)]), (4532, [(0, 86)]),
          (4540, [(0, 27), (170, 180)]), (4548, [(0, 33)]), (4556, [(0, 97), (150, 180)]), (4564, [(0, 180)])]
FONT = {"E": ("#####", "#....", "#....", "####.", "#....", "#....", "#####"), "V": ("#...#", "#...#", "#...#", "#...#", ".#.#.", ".#.#.", "..#.."),
        "A": (".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"), "C": (".####", "#....", "#....", "#....", "#....", "#....", ".####")}


def on_arch(angle, shrink=0.0):
    a = np.radians(angle)
    return np.cos(a) * (RADIUS - shrink), 1 + np.sin(a) * (RISE - shrink)


def standing(arch, angle):
    return any(a <= angle <= z for a, z in arch[1])


@zone.part(4494, 4570)
def hall(b):
    """The station hall: lattice arches, purlins, the last panes, and the name of the place over the entrance."""
    t = b.track(0)
    # glazing first, the steel cuts through it
    c, s, side = t.cols(HALL[0], HALL[1], -RADIUS - 1, RADIUS + 1)
    for v in range(1, int(RISE) + 2):
        k = np.hypot(side / RADIUS, (v + 0.5 - 1) / RISE)
        skin = np.abs(k - 1) * (RISE * np.abs(np.sin(np.arctan2(v - 0.5, side))) + RADIUS * np.abs(np.cos(np.arctan2(v - 0.5, side)))) < 0.72
        angle = np.degrees(np.arctan2((v - 0.5) / RISE, side / RADIUS))
        n = noise3(s, v, side, 6.5, 61) * 0.6 + noise3(s, v, side, 2.4, 62) * 0.35
        share = np.interp(angle, [0, 12, 30, 52, 80, 100, 130, 150, 168, 180], [.95, .9, .62, .4, .12, .06, .06, .1, .5, .7])
        whole = ((s < 4508) | (s > 4556)) & (angle > 90)
        share = np.where(whole, np.maximum(share, 0.45), np.where(angle > 128, share * 0.6, share))
        share = np.where((s > 4533) & (s < 4555) & (angle > 21) & (angle < 100), 0, share)
        m = skin & (n < share * 1.5 - 0.75)
        low = angle < 26
        low |= angle > 154
        y = t.base(c) + v
        b.w.put_col(c[m & low], y[m & low], SHEET)
        b.w.put_col(c[m & ~low & (angle > 90 - 64) & (angle < 90 + 64)], y[m & ~low & (angle > 90 - 64) & (angle < 90 + 64)], "industrial_window")
    for arch in ARCHES:
        s = arch[0]
        for a, z in arch[1]:
            at = np.linspace(a, z, max(2, int((z - a) / 7) + 1))
            for p, q in zip(at, at[1:]):
                t.beam((s, *on_arch(p)), (s, *on_arch(q)), "dark_steel", thick=2)
                t.beam((s, *on_arch(p, 2.6)), (s, *on_arch(q, 2.6)), "i_beam_rusted")
                t.line((s, *on_arch(p)), (s, *on_arch(q, 2.6)), "truss", only="air")
        for sg in (1, -1):
            t.box(s - 1.6, s + 1.6, sg * 29 - 2.6, sg * 29 + 3.4, -1, 2, "cracked_concrete")
    for one, two in zip(ARCHES, ARCHES[1:]):
        for angle in (18, 36, 54, 72, 90, 108, 126, 144, 162):
            if standing(one, angle) and standing(two, angle):
                w, v = on_arch(angle, 0.3)
                t.beam((one[0], w, v), (two[0], w, v), "i_beam_rusted", only="air")
    # what came down with the helicopter
    t.beam((4541, 27, 9), (4544, 20, 1), "i_beam_rusted", thick=2)
    t.beam((4548, 26, 11), (4553, 13, 1), "dark_steel", thick=2)
    t.beam((4534, 9, 1), (4540, 22, 1), "i_beam_rusted")
    t.pile(4549, 24, 5, 2.6)
    t.pile(4538, 25, 4, 2.0)
    t.pile(4532, -27, 5, 2.4)
    t.pile(4549, -28, 5, 3.0)
    # the name, square to the compass so that its letters stay straight, hung from the crown. One letter is dead
    for angle in (74, 90, 106):
        w, v = on_arch(angle, 0.3)
        t.beam((4491, w, v), (4500, w, v), "i_beam_rusted", only="air")
    t.beam((4491, 9, on_arch(74)[1]), (4491, -9, on_arch(106)[1]), "i_beam_rusted", only="air")
    g = b.frame(4500, 0, 0, turn="grid")
    g.box(0, 1, -14, 14, 8, 9, "dark_steel"), g.box(0, 1, -14, 14, 16, 17, "dark_steel")
    for w in (-14, 13):
        g.box(0, 1, w, w + 1, 9, 16, "i_beam_rusted")
    for i, letter in enumerate("EVAC"):
        bits = np.array([[q == "#" for q in row] for row in FONT[letter]])
        for row in range(7):
            for col in range(5):
                if bits[row, col]:
                    g.set(0, 12 - i * 7 - col, 15 - row, "sea_lantern" if letter != "V" else "white_concrete")
    for w in (-12, -5, 4, 12):
        g.line((0, w, 17), (0, w, 18), "i_beam_rusted", only="air")
    # floodlights on the arches, still burning
    for s, angle, look in ((4508, 48, "-w"), (4508, 100, "-w"), (4516, 66, "+w"), (4524, 100, "+w"), (4524, 44, "-w"), (4556, 62, "-w"), (4556, 90, "-u"), (4564, 40, "-u"), (4564, 118, "+w"), (4500, 58, "+u"), (4500, 132, "-u")):
        w, v = on_arch(angle, 4.0)
        f = t.sub(s, w, 0)
        f.set(0, 0, int(v) + 1, "i_beam_rusted", only="air")
        f.prop("flood_light", 0, 0, int(v), look, mode="on")


@zone.part(4470, 4572)
def platforms(b):
    t = b.track(0)
    c, s, side = t.cols(4494, 4576, 9, 34)
    b.w.put_col(c, t.base(c) - 1, TILES)
    b.platform(4476, 4562, 4.6, 9.4, edge="hazard_panel")
    b.platform(4480, 4560, -9, -4.6, edge="hazard_panel")
    for s in (4486, 4496, 4506, 4516, 4526, 4537, 4550, 4559):
        f = t.sub(s, 8.4, 0)
        if s in (4506, 4537):
            f.streetlight(0, 0, 0, 5, "+u", bent=True)
        elif s in (4486, 4516, 4550):                                # these still burn
            f.line((0, 0, 0), (0, 0, 5), "pipe_steel"), f.prop("flood_light", 0, 0, 6, "+u", mode="on"), f.prop("flood_light", 0, 1, 5, "+w", mode="on")
        else:
            f.line((0, 0, 0), (0, 0, 4), "pipe_steel")
            f.lamp(0, 0, 5, "emergency_lamp_red" if s in (4526, 4559) else "emergency_lamp_flicker", "floor", mode="on")
    for s, w, look in ((4494, -8.4, "-w"), (4524, -8.4, "+u"), (4548, -8.4, "-w")):
        f = t.sub(s, w, 0)
        f.line((0, 0, 0), (0, 0, 5), "pipe_steel"), f.prop("flood_light", 0, 0, 6, look, mode="on")
    for s, w, look in ((4490, 7.8, "-w"), (4502, 7.8, "-w"), (4512, 7.8, "-w"), (4534, 7.8, "-w"), (4506, -8, "+w"), (4540, -8, "+w")):
        t.sub(s, w, 0).prop("waiting_bench", 0, 0, 0, look, spread=14)
    f = t.sub(4500, 0, 0)
    luggage(f, -16, 58, 5.5, 9, 26)
    luggage(f, -14, 50, -8.6, -5.5, 10, seed=1)
    t.litter(4478, 4562, 5.4, 9.4, 0, ("paper_litter", "rubble_chunks", "vehicle_debris"), density=0.05)
    t.litter(4480, 4560, -9, -5.4, 0, ("paper_litter", "rubble_chunks"), density=0.05)
    t.stain(4478, 4562, 5, 33, 0, 2, "grime_stain", 0.12, "floor")
    t.stain(4478, 4562, 5, 33, 0, 2, "glass_shards", 0.14, "floor", seed=3)
    # the rail that kept the crowd back, trampled in three places
    for a, z in ((4478, 4492), (4497, 4509), (4515, 4522), (4553, 4561)):
        for s in np.arange(a, z, 0.8):
            t.set(s, 10.6, 0, "iron_bars", only="air")


@zone.part(4494, 4572)
def concourse(b):
    """Left of the platform: from the check-in to the stairs of the signal cabin."""
    t = b.track(0)
    # check-in: queues that lead nowhere
    f = b.frame(4498, 13, 0)
    queue(f, 0, 15, 0, 14, lane=2)
    luggage(f, 0, 16, 0, 14, 44)
    f.head(7, 9, 0, "skeleton_skull", "-w")
    f.head(13, 3, 0, "skeleton_skull", "+u")
    for w in (2, 6, 10):
        f.prop("desk_wreck", 18, w, 0, "-u")
    f.litter(0, 18, 0, 14, 0, ("paper_litter", "paper_litter", "rubble_chunks"), density=0.07)
    # the board everybody was looking at
    g = b.frame(4497, 22, 0, turn="grid")
    for w in (0, 11):
        g.line((0, w, 0), (0, w, 9), "i_beam")
    g.box(0, 1, 1, 11, 4, 10, "black_concrete")
    g.box(0, 1, 0, 12, 9, 10, "dark_steel")
    for k, (n, state) in enumerate((("EVAC TRAIN 1", "DEPARTED"), ("EVAC TRAIN 2", "DEPARTED"), ("EVAC TRAIN 3", "CANCELLED"), ("EVAC TRAIN 4", "CANCELLED"), ("ALL FLIGHTS", "SUSPENDED"))):
        g.sign(-1, 8, 8 - k, ["", n], "-u", glow=True, color="orange")
        g.sign(-1, 6, 8 - k, ["", state], "-u", glow=True, color="green" if k < 2 else "red")
        g.sign(-1, 4, 8 - k, ["", "--:--" if k > 1 else f"0{4 + k}:{15 + 25 * k}"], "-u", glow=True, color="orange")
    # triage
    e = b.frame(4511, 17, 0, turn="grid")
    for u0, w0, mat in ((0, 0, mix("white_wool 6, light_gray_wool", scale=3)), (8, 0, "white_wool")):
        for u in range(u0, u0 + 8):
            for w in range(8):
                top = 2 + min(w, 7 - w)
                e.set(u, w0 + w, top, mat)
                if w in (0, 7):
                    e.box(u, u + 1, w0 + w, w0 + w + 1, 0, 2, mat)
                    if (u - u0) in (0, 7):
                        e.box(u, u + 1, w0 + w, w0 + w + 1, 0, 3, "spruce_fence")
    e.clear(11, 13, 0, 1, 0, 2), e.clear(4, 6, 7, 8, 0, 2)           # two more ways out
    e.fill(4, 9, 3, 9, 3, 7, 0, lambda u, w, v: noise3(u, v, w, 2.5, 9) > -0.1, only="wool")
    for u, w in ((1, 2), (4, 2), (1, 5), (4, 5), (10, 5)):
        e.prop("field_cot", u, w, 0, "-w")
    e.stain(0, 16, 0, 8, 0, 1, "grime_stain", 0.5, "floor", seed=8)
    for u, w, k in ((13, 6, "supply_crate"), (14, 6, "supply_crate"), (15, 5, "supply_locker_world"), (14, 5, "supply_crate"), (12, 6, "jerrycans")):
        e.prop(k, u, w, 0, "-w" if k != "supply_locker_world" else "-u", mode="on" if u == 13 else "off")
    e.set(14, 6, 1, "lantern")
    e.anchor("evac.emergency_cache", 13, 4, 0, look="+w")
    e.lamp(3, 3, 5, "emergency_lamp_flicker", "ceiling"), e.lamp(12, 4, 4, "emergency_lamp_flicker", "ceiling", mode="fault")
    e.lamp(-1, 0, 1, "emergency_lamp_red", "wall", "-u")
    # the helicopter that was meant to take the last of them
    h = b.frame(4545, 18, 0)
    h.scorch(0, 0, 8)
    h.prop("wrecked_helicopter", 0, 0, 0, 68)
    h.prop("rotor_blade", -5, -3, 0, 20), h.prop("rotor_blade", 6, 4, 0, 130), h.prop("rotor_blade", -7, 5, 0, 75)
    h.prop("vehicle_debris", 4, -3, 0, 10), h.prop("vehicle_debris", -4, 3, 0, 90), h.prop("vehicle_debris", 5, 1, 0, 45), h.prop("engine_block", 3, 6, 0)
    h.set(4, 6, -1, "magma_block"), h.set(3, 7, -1, "magma_block"), h.set(-3, 6, -1, "magma_block"), h.set(2, 8, -1, "magma_block")
    h.scenery("fire", 3, 7, 0, radius=1.2, smoke=1)
    h.scenery("fire", -3, 6, 0, radius=0.7, smoke=0)
    h.scenery("arc", 1, -2, 2.4, chance=0.01)
    h.lamp(-2.5, -4, 0, "emergency_lamp_red", "floor", mode="fault")
    h.litter(-8, 8, -5, 8, 0, ("vehicle_debris", "paper_litter", "rubble_chunks"), density=0.05)
    h.anchor("evac.wrecked_heli_radio", -1.4, -6.2, 0, look="+w")
    # the last stand below the stairs
    g = b.frame(4560, 0, 0)
    g.barricade((-3, 27), (-3, 32), "sandbags_barricade", rows=2)
    g.barricade((0, 12), (0, 17), "sandbags_barricade", rows=2)
    g.prop("steel_drum", 2, 13, 0, variant=0), g.prop("steel_drum", 3, 12, 0, variant=2), g.prop("supply_crate", 2, 15, 0, "-u", mode="on")
    g.head(1, 14, 0, "skeleton_skull", "-u")
    t.litter(4498, 4570, 11, 33, 0, ("rubble_chunks", "paper_litter", "paper_litter"), density=0.03)


@zone.part(4488, 4592)
def terminal(b):
    """Three wings, square to the compass, stand like saw teeth along the concourse."""
    style = (mix("dirty_concrete 6, cracked_concrete 3, dark_concrete", scale=6), "dark_concrete", "steel_panel", "station_floor", "industrial_window")
    one = b.frame(4497, 36, 0, turn="grid")
    one.building(0, 22, 0, 18, 4, style, window=(3, 1), shop=True, door="-u", base=2, broken=0.6, rooms=10)
    one.ruin(0, 22, 0, 18, 7, 22, 0.55, lean="-w")
    one.stain(0, 22, 0, 18, 0, 14, "grime_stain", 0.12, "walls")
    two = b.frame(4529, 36, 0, turn="grid")
    two.building(0, 21, 0, 18, 5, style, window=(3, 1), shop=True, door="-w", base=2, broken=0.55, rooms=8)
    two.ruin(0, 21, 0, 18, 9, 26, 0.62, lean="+u")
    two.hole(4, 0, 6, 3.4)
    two.wear(0, 21, 0, 18, 0, 20, 0.3)
    three = b.frame(4561, 37, 0, turn="grid")
    three.building(0, 20, 0, 17, 4, style, window=(2, 1), shop=False, door="-u", base=2, broken=0.5, rooms=9)
    three.ruin(0, 20, 0, 17, 10, 22, 0.45, lean="+w")
    for f, n in ((one, 22), (two, 21), (three, 20)):
        f.overgrow(0, n, 0, 18, 0, 10, "infected", 0.10)
        f.litter(1, n - 1, 1, 17, 0, density=0.035)
    one.sign(-1, 6, 3, ["ARRIVALS", "HAVE YOUR", "PAPERS READY"], "-u"), two.sign(8, -1, 3, ["MEDICAL", "SCREENING"], "-w")
    for f, u, w, look, v in ((one, -1, 14, "-u", 1), (one, 5, -1, "-w", 0), (two, 15, -1, "-w", 1), (three, -1, 13, "-u", 0)):
        f.decal(u, w, 1, "poster", {"-u": "+u", "-w": "+w"}[look], variant=v)
    two.decal(18, -1, 1, "graffiti", "+w", variant=0)
    for f, u, w in ((one, 10, 8), (two, 12, 6), (three, 6, 6)):
        f.lamp(u, w, 2, "tube_light", "ceiling", mode="fault")
        f.lamp(u + 4, w + 3, 6, "tube_light", "ceiling", mode="fault")
    # the archway between the second and the third wing
    f = b.frame(4556, 44, 0)
    f.pile(3, 6, 5, 3.4)
    f.lamp(-2.6, -2, 3, "emergency_lamp_red", "wall", "-w", mode="fault")
    f.anchor("evac.spawn_concourse_left", 0, 1, 0, look="-w")


@zone.part(4504, 4554)
def underground(b):
    """The underpass below the track and the flooded substation. Three ways in: from the concourse, from the apron, and through the water."""
    wall = mix("lab_tile 6, lab_tile_broken 4, dirty_concrete 2", scale=4)
    r = b.frame(4535, -30, level=67, turn="grid")
    r.box(-10, 10, -8, 8, -3, 6, "dark_concrete")
    r.clear(-8, 8, -6, 6, -1, 5)
    r.box(-8, 8, -6, 6, -2, -1, mix("dark_concrete 3, mud, cracked_concrete 2"))
    r.box(-8, 8, -6, 6, -1, 0, "water")
    r.box(-6, 5, -6, -2, -1, 0, "tread_plate")                      # the island of the breakers
    r.box(5, 10, -5, -2, -1, 0, "cracked_concrete")
    r.fill(-2, 1, -2, 6, -1, 0, "steel_grating", lambda u, w, v: noise3(u, v, w, 2.5, 3) > -0.25)      # what is left of the way across
    for u in range(-4, 4, 2):
        r.prop("breaker_console", u, -6, 0, "+w", mode="fault" if u == 2 else "off")
    r.prop("breaker_console", -3, -6, 0, "+w", mode="off"), r.prop("breaker_console", -1, -6, 0, "+w", mode="off"), r.prop("breaker_console", 1, -6, 0, "+w", mode="off")
    r.anchor("evac.power_substation", -1, -4, 0, look="-w")
    r.prop("transformer", -6, 3, -1, "+u"), r.prop("transformer", 6, 3, -1, "-u"), r.prop("server_rack", -8, -4, 0, "+u", mode="fault"), r.prop("server_rack", -8, -3, 0, "+u", mode="off")
    for u in (-7, -2, 3, 7):
        r.pipe([(u, -6, 4), (u, 5, 4)], "pipe_thin")
    r.pipe([(-8, 5, 3), (7, 5, 3)], "duct")
    r.path([(-3, -6, 2), (-3, -6, 4)], "cable_bundle"), r.path([(2, -6, 2), (2, -6, 4)], "cable_bundle")
    r.lamp(-4, -4, 4, "tube_light", "ceiling", mode="fault"), r.lamp(2, -4, 4, "tube_light", "ceiling", mode="on"), r.lamp(-1, 2, 4, "tube_light", "ceiling", mode="fault")
    r.prop("work_light", 4, -3, 0, "-u", mode="on"), r.lamp(-6, -5, 2, "emergency_lamp_flicker", "wall", "+w")
    r.lamp(-8, 1, 3, "emergency_lamp_red", "wall", "+u"), r.lamp(7, 1, 3, "emergency_lamp_red", "wall", "-u"), r.lamp(3, 5, 2, "emergency_lamp_red", "wall", "-w")
    r.decal(-5, -6, 1, "metal_sign", "-w", variant=2), r.decal(4, -6, 1, "metal_sign", "-w", variant=0)
    r.stain(-8, 8, -6, 6, 0, 4, "moss", 0.2, "walls"), r.stain(-8, 8, -6, 6, 0, 4, "rust_stain", 0.12, "walls", seed=2)
    r.overgrow(-8, 0, 0, 6, 0, 5, "infected", 0.3)
    # stairs to the apron, under a concrete hood
    r.box(8, 17, -6, -1, 0, 7, "dirty_concrete")
    r.stairs(9, -5, 0, 7, 3, "+u", "cracked_concrete")
    r.clear(8, 9, -5, -2, 0, 3)
    r.box(9, 17, -6, -5, 7, 10, CONCRETE), r.box(9, 17, -2, -1, 7, 10, CONCRETE), r.box(8, 9, -6, -1, 7, 10, CONCRETE), r.box(8, 15, -6, -1, 10, 11, "dark_concrete")
    r.clear(9, 17, -5, -2, 7, 10)
    r.lamp(13, -4, 9, "emergency_lamp_red", "ceiling"), r.lamp(10, -3, 3, "emergency_lamp_red", "wall", "-w")
    r.lamp(16, -7, 9, "warning_beacon_spin", "wall", "-w")
    r.sign(16, -7, 8, ["SUBSTATION", "HIGH VOLTAGE", "KEEP DRY"], "-w"), r.sign(16, 0 - 1, 8, ["SUBSTATION", "HIGH VOLTAGE", "KEEP DRY"], "+w")
    r.box(9, 17, -6, -1, 11, 12, "rubble_layer[layers=3]", only="air")
    # the underpass
    q = b.frame(4531, 0, level=67)
    q.box(-3.4, 3.4, -21, 13, -2, 3.9, "dark_concrete", only="solid")
    q.box(-3.2, 3.2, -21, 28.6, -1, 3, wall)
    q.box(-3.2, 3.2, 13, 28.6, 3, 7, mix("dirty_concrete 3, lab_tile 2, cracked_concrete 2", scale=4))
    q.box(-2, 2, -29, 13.4, -1, 0, "station_floor", only="solid")
    q.clear(-2, 2, -29, 13.4, 0, 3)
    q.box(-2, 2, -25, -9, -1, 0, "water", only="station_floor")
    q.box(-2.6, 2.6, -25.5, -8.5, -2, -1, "dark_concrete")
    q.stairs(1.5, 13.5, 0, 7, 4, "+w", "cracked_concrete")
    for w, m in ((11, "on"), (4, "fault"), (-4, "on"), (-12, "fault"), (-20, "on")):
        q.lamp(0, w, 2, "emergency_lamp_red" if m == "on" else "emergency_lamp_flicker", "ceiling", mode=m)
    q.stain(-2, 2, -20, 13, 0, 3, "grime_stain", 0.25, "all"), q.litter(-2, 2, -8, 13, 0, ("paper_litter", "rubble_chunks"), density=0.08)
    luggage(q, -1.8, 1.8, -7, 12, 9)
    q.prop("rubble_chunks", 1, -7, 0), q.head(-1, 2, 0, "skeleton_skull", "+w")
    t = b.track(0)
    for a in np.arange(4528.4, 4534, 0.7):
        t.set(a, 19.6, 0, "iron_bars", only="air")
    for w in np.arange(19.6, 28, 0.7):
        for a in (4527.9, 4534.1):
            t.set(a, w, 0, "iron_bars", only="air")
    for a in (4527.9, 4534.1):
        t.line((a, 28, 0), (a, 28, 3), "i_beam")
        t.lamp(a, 28, 4, "emergency_lamp_flicker", "floor")
    t.beam((4527.9, 28, 3), (4534.1, 28, 3), "i_beam")
    g = b.frame(4531, 29, 0, turn="grid")
    g.sign(1, 0, 1, ["UNDERPASS", "PLATFORM 2", "APRON  POWER"], "+w", kind="post", back=["UNDERPASS"])
    # the luggage tunnel: a ramp into the ground that has caved in. This is where they come from
    g = b.frame(4518, -44, 0, turn="grid")
    g.box(-12, 9, -1, 5, -7, 0, CONCRETE)
    g.clear(-11, 8, 0, 4, -5, 4)
    g.ramp(-11, 0, 0, 4, 0, -5, "cracked_concrete")
    g.box(-1, 9, -1, 5, -1, 1, "dark_concrete"), g.box(-1, 0, -1, 5, 1, 3, "hazard_panel")
    g.clear(-1, 8, 0, 4, -5, -1)
    g.pile(6, 2, 3, 3.6, v=-2)
    g.lamp(2, 3, -3, "emergency_lamp_red", "wall", "-w", mode="fault")
    g.sign(-2, 2, 1, ["BAGGAGE", "STAFF ONLY"], "-u")
    g.overgrow(-6, 7, 0, 4, -5, -1, "infected", 0.4)
    luggage(g, -4, 3, 0, 3.9, 8, v=-5)
    g.anchor("evac.spawn_concourse_right", 1, 1, -5, look="-u")


@zone.part(4446, 4504)
def hangar(b):
    """A hangar whose front and roof have been burst open from below. The pit lies in the axis of the opening, which looks straight at the platform."""
    f = b.frame(*HANGAR, 0, turn="grid")
    e = 1.0
    f.fill(-42, 0, -31, 1, -1, 0, mix("cracked_concrete 5, dirty_concrete 3, broken_concrete 2, oily_gravel", scale=5), lambda u, w, v: np.hypot(u + 14.5, w + 13.5) > 13.4 + noise3(u, 0 * u, w, 4, 3) * 1.6)

    def eaten(u, w, v):
        """What is gone: a funnel over the pit that opens towards the platform."""
        n = noise3(u, v, w, 5, 21) * 3.4 + noise3(u, v, w, 2, 22) * 1.1
        d = np.hypot(np.where(u > -14.5, (u + 14.5) * 0.12, u + 14.5), w + 13.5)
        return d + n < 11.6 + np.clip(v, 0, 24) * 0.16

    def shell(u, w, v):
        roof = 13 + 9 * np.sqrt(np.clip(1 - ((w + 15) / 16.5) ** 2, 0, 1))
        wall = ((w < -30) | (w > 0) | (u < -41)) & (v < roof)
        skin = np.abs(v - roof) < 0.9
        return (wall | skin) & ~eaten(u, w, v)
    f.fill(-42, 0, -31, 1, 0, 23, SHEET, shell)
    f.fill(-42, 0, -31, 1, 0, 3, CONCRETE, lambda u, w, v: shell(u, w, v) & (v < 3))
    for u in range(-41, 1, 8):                                       # frames: columns and bent arches
        for a in np.arange(0, 180, 9):
            p, q = [(-15 + 15.4 * np.cos(np.radians(k)), 13 + 8.2 * np.sin(np.radians(k))) for k in (a, a + 9)]
            mid = (u + .5, (p[0] + q[0]) / 2, (p[1] + q[1]) / 2)
            if u == -1 or not eaten(*(np.array([k]) for k in mid))[0]:
                f.beam((u, *p), (u, *q), "dark_steel", thick=2 if u == -1 else 1)
        for w in (0, -30):
            f.line((u, w, 0), (u, w, 13), "dark_steel")
            f.line((u, w - np.sign(w + 15), 0), (u, w - np.sign(w + 15), 12), "i_beam_rusted")
    f._drop_loose(-43, 1, -32, 2, 0, 25)
    # the front frame still stands, with one corner torn off
    f.fill(-2, 1, -31, -20, 15, 24, 0, lambda u, w, v: noise3(u, v, w, 3, 8) * 2 + v - 0.6 * (w + 31) > 13)
    f.beam((-1, -30, 13), (3, -26, 17), "dark_steel")
    f.windows((-41, 0), (-2, 0), 5, 9, 4, 4, broken=0.6), f.windows((-41, -30), (-2, -30), 5, 9, 4, 4, broken=0.6, seed=2)
    # floor slabs heaved up around the pit
    r = f.rng("slabs")
    for k in range(15):
        a = k / 15 * 2 * np.pi + r.uniform(-.15, .15)
        d = r.uniform(12.2, 14.2)
        u, w = -14.5 + np.cos(a) * d, -13.5 + np.sin(a) * d
        if u > -5 and abs(w + 13.5) < 9:
            d += 2.5
        tilt = r.uniform(0.7, 1.4)
        su, sw = np.cos(a), np.sin(a)

        def plate(x, y, v, u=u, w=w, su=su, sw=sw, tilt=tilt):
            along, across = (x - u) * su + (y - w) * sw, -(x - u) * sw + (y - w) * su
            return (np.abs(along) < 2.2) & (np.abs(across) < 2.0) & (np.abs(v - (1.4 - along * tilt)) < 0.9) & (v > -3)
        f.fill(u - 4, u + 4, w - 4, w + 4, -3, 5, mix("cracked_concrete 3, broken_concrete 3, dark_concrete"), plate)
    f.overgrow(-34, -2, -29, -1, -4, 9, "infected", 0.5)
    for u, w in ((-23, -14), (-21, -19), (-18, -6), (-9, -22), (-8, -8), (-15, -13), (-12, -16)):
        z = int(f.floor_at(u, w, 3))
        f.ball(u, w, z, 1.7, "infected_flesh", squash=0.7, rough=0.3, only="air")
    f.scenery("steam", -15, -14, -2, chance=0.12), f.scenery("lamp", -15, -14, 0, color="#6dff5a", radius=16, flicker=0.35), f.scenery("steam", -10, -9, -2, chance=0.08)
    # floodlights somebody pointed at the hole
    for u, w, look in ((-3, -3, -135), (-2, -27, 140), (-33, -4, -40), (-34, -25, 40)):
        f.prop("work_light", u, w, 0, look, mode="on")
    f.lamp(-40, -16, 5, "emergency_lamp_flicker", "wall", "+u", mode="fault"), f.lamp(-40, -26, 3, "emergency_lamp_red", "wall", "+u"), f.lamp(-38, -29, 1, "emergency_lamp_flicker", "wall", "+w"), f.lamp(-32, -29, 1, "emergency_lamp_flicker", "wall", "+w", mode="fault")
    f.prop("diesel_generator", -37, -6, 0, "+u", mode="fault"), f.prop("cable_reel", -34, -7, 0), f.prop("steel_drum", -38, -10, 0), f.prop("steel_drum", -37, -11, 0)
    f.path([(-35, -6, 0), (-30, -5, 0), (-6, -3, 0), (-3, -3, 0)], "cable_bundle", only="air")
    f.prop("wrecked_truck", 5, -20, 0, 35), f.prop("wrecked_truck", -36, -24, 0, 200)
    f.barricade((3, -6), (3, -14), "jersey_barrier"), f.barricade((5, -2), (9, -9), "razor_wire", gap=0.3)
    f.sign(1, -1, 3, ["HANGAR 3", "CONTAINMENT", "AREA"], "+u"), f.decal(0, -30, 1, "metal_sign", "-u", variant=1)
    f.litter(-40, 8, -29, 0, 0, ("rubble_chunks", "vehicle_debris", "steel_drum", "rubble_chunks"), density=0.03)
    g = b.frame(HANGAR[0], HANGAR[1], 0, turn="grid")
    g.anchor("evac.colossus_reveal", -15, -14, int(PIT_DEPTH), look="+u")
    q = b.frame(4509, -10.2, 0)
    q.anchor("evac.cam_colossus_rise", 0, 0, 1.6)
    p = b.anchors["evac.cam_colossus_rise"]
    eye, goal = track.point_at(p["s"], p["side"]), f.world(-14, -13, 0)
    p["facing"] = round(float(np.degrees(np.arctan2(-(goal[0] - eye[0]), goal[2] - eye[2]))), 1)


@zone.part(4486, 4600)
def apron(b):
    """Right of the track: tarmac where buses unloaded people. The strip from side -16 to -27 stays open: the Colossus comes through here."""
    t = b.track(0)
    f = b.frame(4562, -42, 0)                                        # the landing pad
    f.fill(-9, 9, -9, 9, -1, 0, "dark_concrete", lambda u, w, v: np.hypot(u, w) < 8.6)
    f.fill(-9, 9, -9, 9, -1, 0, "white_concrete", lambda u, w, v: np.abs(np.hypot(u, w) - 7.4) < 0.6)
    f.fill(-9, 9, -9, 9, -1, 0, "white_concrete", lambda u, w, v: (np.abs(np.abs(w) - 2.4) < 0.55) & (np.abs(u) < 3.6) | (np.abs(u) < 0.55) & (np.abs(w) < 2.4))
    f.scorch(2, -1, 4), f.wear(-9, 9, -9, 9, -1, 0, 0.4)
    bus(b.frame(4503, -31, 0, turn=14), 0, 0, 0)
    bus(b.frame(4518, -36.5, 0, turn=-8), 0, 0, 0, color="white_terracotta")
    g = b.frame(4570, -30, 0, turn=62)
    bus(g, 0, 0, 0, color="light_gray_terracotta")
    for s, w, look, on in ((4508, -16, "-w", True), (4554, -38, "+w", True), (4496, -27.5, "+w", True), (4544, -36, "+w", True), (4576, -31, "-u", True), (4520, -27.5, "-w", False)):
        flood_mast(b.frame(s, w, 0), 0, 0, 11, look, on=on)
    g = b.frame(4527, -14, 0)                                        # one that has come down
    g.beam((0, -12, 0), (3, 0, 0), "truss"), g.prop("flood_light", 3, 1, 0, 20, mode="on"), g.prop("flood_light", 4, 0, 0, 60, mode="off")
    # they were sorted here; rows of cots with sheets over them
    g = b.frame(4556, -26, 0)
    for i in range(4):
        for k in range(2):
            g.prop("field_cot", i * 3, -k * 3, 0, "+w", spread=6)
    g.stain(-1, 12, -5, 2, 0, 1, "grime_stain", 0.4, "floor")
    b.track(0).barricade((4500, -12.4), (4524, -12.4), "jersey_barrier", gap=0.4)
    b.track(0).barricade((4554, -11.6), (4566, -11.6), "jersey_barrier", gap=0.35)
    t.fence([(4494, -57), (4520, -60), (4548, -60), (4580, -56)], 4, torn=0.5, wire=True)
    for s, w, a in ((4535, -52, 20), (4541, -50, 14), (4590, -36, 80)):
        b.frame(s, w, 0, turn=a).freight_container(0, 0, 0, 9, ("green", "grey", "red")[s % 3])
    b.frame(4536, -51, 0, turn=17).freight_container(1, 0, 3, 8, "blue")
    g = b.frame(4549, -14, 0)
    g.prop("wrecked_car", 0, 0, 0, 25), g.prop("wrecked_hatchback", -28, -9, 0, 120), g.prop("wrecked_van", 20, -15, 0, 200)
    luggage(b.frame(4500, 0, 0), 0, 76, -30, -11, 46, seed=5)
    luggage(b.frame(4500, 0, 0), 0, 60, -56, -30, 24, seed=6)
    t.litter(4490, 4580, -56, -10, 0, ("rubble_chunks", "vehicle_debris", "traffic_cone", "tire_stack", "paper_litter"), density=0.012)
    t.stain(4490, 4582, -56, -10, 0, 1, "oil_stain", 0.06, "floor"), t.stain(4490, 4582, -56, -10, 0, 1, "grime_stain", 0.05, "floor", seed=4)
    t.fill(4540, 4544.5, -32, -28, 0, 1, "broken_concrete", only="air")      # rubble between the wrecks: nobody gets stuck there
    a = b.track(0).sub(4506, -12, 0)
    a.anchor("evac.tremor_debris_zone", 0, 0, 0, box=(92, 26, 120))


@zone.part(4552, 4600)
def gate(b):
    """The departure gate in its wall, the signal cabin on its bridge, the armoured booth."""
    t = b.track(0)
    wall = mix("dark_concrete 5, dirty_concrete 3, cracked_concrete 2, broken_concrete", scale=6, grain=0.3)

    def standing(u, w, v):
        top = 13 + noise3(w, 0 * w, u, 7, 31) * 1.2
        hole = (w < -11.5) & (w > -33)                               # the breach: whatever broke out has a way on
        edge = np.minimum(np.abs(w + 11.5), np.abs(w + 33))
        top = np.where(hole, 1.6 + noise3(w, 0 * w, u, 4, 32) * 1.6 + np.clip(7.5 - edge * 3.2, 0, 9), top)
        return v < top
    t.fill(4583.7, 4586.4, 7.0, 60, -1, 15, wall, standing), t.fill(4583.7, 4586.4, -62, -7.0, -1, 15, wall, standing)
    t.fill(4582.6, 4587.5, 7.0, 60, 0, 3, "dark_concrete", lambda u, w, v: v < 3 - (np.abs(u - 4585) - 1.4) * 1.5)
    for w in (12, 20, 28, 36, 44, -37, -45, -53):
        t.box(4582.4, 4584, w - .8, w + .8, 0, 11, "dirty_concrete")
    for a, z in ((7, 11.4), (-11.4, -7)):
        t.box(4583.6, 4586.5, a, z, 13, 15, "dark_steel"), t.box(4583.6, 4584.4, a, z, 0, 2, "hazard_panel", only="solid")
    t.pile(4587, -17, 5, 3), t.pile(4583, -27, 5, 3.4), t.pile(4586, -22, 4, 2.2)
    for w in np.arange(13, 58, 1.2):
        t.set(4585, w, 14, "razor_wire", only="air")
    for w in (9.2, -9.2):
        t.lamp(4585, w, 15, "warning_beacon_red", "floor"), t.sub(4583, w, 0).lamp(0, 0, 11, "flood_light", look="-u")
        t.sub(4583, w * 0.93, 0).lamp(0, 0, 4, "emergency_lamp_red", "wall", "-u")
    t.sub(4582, 9.6, 0).sign(0, 0, 2, ["DEPARTURE GATE", "MOUNTAIN LINE", "NO ENTRY"], "-u", kind="post")
    t.barricade((4581, -30), (4581, -14), "razor_wire", gap=0.3)
    t.scenery("beacon", 4585, 9.2, 16, rotate=1, color="#ff3020"), t.scenery("beacon", 4585, -9.2, 16, rotate=1, color="#ff3020")

    # the signal cabin: a bridge 6 above the concourse. Stairs at one end, a ladder at the other
    f = b.frame(4574, 24, 0)
    f.catwalk(-3, 3, -11, 8, 6, gaps=[(-3.2, -2, -4, -1.6), (-3, -1, -11.2, -10)])
    for w in (-11, -2, 7):
        for u in (-3, 2):
            f.line((u, w, 0), (u, w, 4), "i_beam_rusted")
        f.beam((-3, w, 4), (2, w, 4), "i_beam_rusted")
    f.beam((-3, -11, 4), (-3, 7, 4), "i_beam_rusted"), f.beam((2, -11, 4), (2, 7, 4), "i_beam_rusted")
    f.shell(-2.8, 3, 0.4, 7.6, 6, 10, mix("steel_panel 4, rusted_panel 2, corrugated_steel", scale=3), ceil="dark_steel")
    f.box(-2.8, 3, 0.4, 7.6, 5, 6, "tread_plate")
    f.fill(-3, 3.2, 1.8, 6.4, 7, 9, "industrial_window", lambda u, w, v: (u < -1.4) | (u > 1.6), only="solid")
    f.clear(-0.8, 1.2, -0.6, 1.8, 6, 8.5)                           # the door
    f.clear(-1.4, 1.6, 1.8, 6.2, 6, 9)
    f.prop("control_console", 0, 5, 6, "-w", mode="off"), f.prop("switch_console", 1.4, 4.4, 6, "-w", mode="off")
    f.lamp(0, 3, 8, "tube_light", "ceiling", mode="fault")
    f.lamp(-2.6, 0.2, 10, "warning_beacon_spin", "floor"), f.lamp(-3.4, -8, 7, "flood_light", look="-u")
    f.anchor("evac.switch_console", 0, 3, 6, look="+w")
    f.sign(-0.2, -0.9, 9, ["SIGNAL CABIN", "GATE 3"], "-w")
    f.stairs(-15, -1.9, 0, 6, 2.2, "+u", "tread_plate", solid=False)
    f.line((-15, -4.6, 0), (-15, -4.6, 2), "pipe_yellow"), f.line((-15, -1.4, 0), (-15, -1.4, 2), "pipe_yellow")
    f.lamp(-15, -4.6, 3, "emergency_lamp_flicker", "floor"), f.lamp(-15, -1.4, 3, "emergency_lamp_flicker", "floor")
    f.ladder(-1.6, -12, 0, 6, "-w", back="i_beam_rusted")
    f.lamp(0.5, -12, 2, "emergency_lamp_flicker", "wall", "-w")
    f.prop("steel_drum", 2, -4, 0), f.prop("pallet", 0, 4, 0), f.prop("cable_reel", 1, 6, 0), f.prop("supply_locker_world", 2, 1, 0, "-u")
    f.cable((-3, 6, 9), (-12, 14, 11), sag=1)

    # the armoured booth on its plinth; steps from the platform side and from the apron
    g = b.frame(4577, -13.6, 0)
    g.box(-3.6, 3.6, -3.4, 3.4, -1, 2, "dark_concrete"), g.box(-3.7, 3.7, -3.5, 3.5, 1, 2, "hazard_panel", only="dark_concrete")
    g.shell(-2.8, 2.8, -2.8, 2.8, 2, 6, mix("dark_steel 4, steel_panel 2, rusted_panel 2", scale=3), ceil="dark_steel")
    g.box(-3.4, 3.4, -3.4, 3.4, 6, 7, "dark_steel")
    g.fill(-3, 3, -2, 1.6, 3, 5, "iron_bars", lambda u, w, v: (np.abs(u) > 1.6) & (np.abs(w) < 1.5), only="solid")
    g.fill(-1.4, 1.4, 1.2, 3.2, 3, 5, "industrial_window", only="solid")
    g.clear(-4.2, -1.2, -1.8, -0.2, 2, 4.4), g.clear(0, 1.5, -4.2, -1.2, 2, 4.4)
    g.stairs(-7, -1.7, 0, 2, 2, "+u", "cracked_concrete"), g.stairs(1.2, -7, 0, 2, 2, "+w", "cracked_concrete")
    g.prop("control_console", -0.2, 1.2, 2, "-w", mode="off"), g.prop("breaker_console", 1.4, 0.6, 2, "-u", mode="off")
    g.lamp(0, 0, 5, "emergency_lamp_flicker", "ceiling"), g.lamp(-3.4, 1.6, 4, "emergency_lamp_red", "wall", "-u"), g.lamp(3, -3, 7, "warning_beacon_spin", "floor")
    g.anchor("evac.blastdoor_booth", -0.2, -0.6, 2, look="+w")
    g.sign(-3.7, 0.8, 4, ["BLAST DOORS", "AUTHORISED", "CREW ONLY"], "-u")
    p = b.frame(4567, 15, 0)
    p.anchor("evac.cam_devastation", 0, 0, 9.6)
    a = b.anchors["evac.cam_devastation"]
    eye, goal = track.point_at(a["s"], a["side"]), track.point_at(4520, 4)
    a["facing"] = round(float(np.degrees(np.arctan2(-(goal[0] - eye[0]), goal[2] - eye[2]))), 1)


@zone.part(4364, 4470)
def approach(b):
    """The last hundred metres. Everybody came here: two lines of cars, camps, and signs that promise safety."""
    b.road([(4366, 48), (4390, 38), (4420, 22), (4450, 17), (4478, 17)], width=8, kerb=None)
    b.road([(4372, -60), (4395, -40), (4425, -20), (4446, -10.5)], width=7, line=None, mat=mix("dead_soil 3, oily_gravel 3, gravel 2", scale=5))
    r = b.rng("cars")
    kinds = ["wrecked_car", "wrecked_hatchback", "wrecked_van", "wrecked_car", "wrecked_hatchback"]
    for i, (s, w) in enumerate(((4374, 44), (4381, 42.5), (4389, 37), (4396, 35), (4403, 30.5), (4410, 28), (4417, 22), (4424, 21.5), (4431, 18), (4438, 19.5), (4446, 15.5), (4455, 18), (4463, 15))):
        b.frame(s, w, "ground").prop(kinds[int(r.integers(5))], 0, 0, 0, 180 + r.uniform(-28, 20) if r.random() < .3 else 14 + r.uniform(-25, 25))
    for s, w, look in ((4392, 9.5, "-u"), (4428, -10.5, "-u")):
        f = b.frame(s, w, "ground", turn="grid")
        f.billboard(0, -4, 0, 9, 5, 3, "-u", ["EVACUATION POINT", "600 M", "YOU ARE SAFE", "WELCOME"][:3] if w > 0 else ["STAY CALM", "TRAINS LEAVE", "EVERY HOUR"])
        for k in (-3, 3):
            f.lamp(-2, k, 2, "flood_light", look="+u"), f.post(-2, k, 2)
    for k, s in enumerate(range(4372, 4466, 14)):                     # lights along the line: come this way
        for w in (7.6, -7.6):
            f = b.frame(s, w, "ground")
            f.line((0, 0, 0), (0, 0, 2), "pipe_thin")
            f.lamp(0, 0, 3, "emergency_lamp_flicker", "floor", mode="on" if (k + (w > 0)) % 3 else "off")
    # camps on both sides
    for s, w, turn in ((4408, 48, 20), (4420, 44, 5), (4433, 41, -15), (4404, -34, 30), (4416, -38, 12), (4432, -30, -10)):
        f = b.frame(s, w, "ground", turn=turn)
        f.tent(0, 0, mat=mix("green_wool 4, gray_wool", scale=4) if s % 3 else "light_gray_wool")
        f.prop("field_cot", 2, 2, 0, "+u", only_free=True), f.prop("steel_drum", -2, 1, 0), f.prop("supply_crate", -1, 4, 0, "-u", mode="on")
        luggage(f, -5, 0, -2, 6, 6)
    f = b.frame(4412, 41, "ground")
    f.set(0, 0, 0, "campfire[lit=false]"), f.litter(-8, 10, -8, 8, 0, ("paper_litter", "rubble_chunks", "tire_stack"), density=0.05)
    t = b.track(0)
    t.fence([(4440, -14), (4440, -44)], 4, torn=0.5, wire=True, ground=True), t.fence([(4440, 12), (4440, 13)], 4, torn=0, ground=True), t.fence([(4440, 25), (4440, 60)], 4, torn=0.4, wire=True, ground=True)
    b.track(0).sub(4443, 27, 0).watchtower(0, 0, 9, look="-u", lit=True), b.track(0).sub(4443, -24, 0).watchtower(0, 0, 9, look="-u", lit=False)
    f = b.frame(4440, 22.5, 0)                                       # barrier across the road, broken through
    f.box(-1, 1.2, 0, 1.6, 0, 2, "hazard_panel"), f.box(-1, 1.2, -9.4, -8, 0, 2, "hazard_panel"), f.beam((0, 0, 1), (6, -3, 0), "i_beam_yellow")
    f.prop("wrecked_truck", 6, -5, 0, 30)
    b.poles(4364, 4450, -11.5, every=28, h=8)
    b.forest(4366, 4470, -140, -36, {"dead_pine": 3, "snag": 3, "stump": 1, "log": 1, "bare": 2}, spacing=9, density=0.7)
    b.forest(4366, 4470, 50, 150, {"dead_pine": 3, "snag": 3, "stump": 1, "log": 1, "bare": 2}, spacing=9, density=0.7)
    b.rocks(4366, 4600, -160, 160, spacing=20, size=(1, 3), mat="cobbled_deepslate 3, tuff 2, deepslate", where=lambda s, w, x, z: (np.abs(w) > 40) & ((s < 4445) | (np.abs(w) > 66)))
    b.cover(4364, 4470, -150, 150, {"dry_weeds": 4, "dead_bush": 1, "rubble_chunks": 0.3}, density=0.12)
