"""Chapter 2: the dead city (s 320 to 1170): flooded interchange, canyon of towers with a viaduct, switch yard, boulevard."""
from . import zone
from .kit import *
from mapkit import anchors

STREET = mix("cracked_asphalt 9, oily_gravel 1.6, dirty_concrete 0.7, dead_soil 0.8", scale=11, grain=0.25)


def block(b, s, near, L, W, floors, style="office", ruin=0.35, fires=0, base=0, v=0, roof="flat", **k):
    """A building square to the compass whose nearest corner stays `near` blocks beside the line (negative: on the right)."""
    yaw = np.radians(((anchors.yaw_at(s) + 45) % 90) - 45)
    q = 1 if near > 0 else -1
    f = b.frame(s, near + q * (abs(np.sin(yaw)) * L / 2 + np.cos(yaw) * W / 2 + 0.5), 0, turn="grid")
    f.building(-(L // 2), L - L // 2, -(W // 2), W - W // 2, floors, style, v=v, interior=base > 0, base=base, roof=roof, door="-w" if q > 0 else "+w", **k)
    top = v + floors * 4
    if s < 490:
        f.fill(-(L // 2), L - L // 2, -(W // 2), W - W // 2, v - 14, v - 4, "dark_concrete")
    if ruin:
        f.ruin(-(L // 2), L - L // 2, -(W // 2), W - W // 2, max(6, top * 0.35), top + 1, ruin)
    r = f.rng("fires")
    for _ in range(fires):
        fire(f, float(r.integers(-L // 3, L // 3)), float(r.integers(-W // 3, W // 3)), int(r.integers(1, max(2, floors - 1))) * 4, 1.6, smoke=2)
    return f


@zone.ground(320, 1170)
def city_ground(t):
    t.hills(start=110, height=14, scale=90, reach=80, seed=6)
    street = t.level(0, 320, 1170, -100, 100, soft=16, wobble=3)
    for a, c in ((17, 90), (-90, -17)):
        t.level(-6, 350, 476, a, c, soft=7, wobble=3)
    t.h += 0.5 * t.noise(18, 2, 5) * (t.a > 12) * ((t.s < 500) | (t.s > 940))
    t.paint(STREET, street, under="gravel")
    t.paint(mix("dead_soil 3, coarse_dirt 2, grass_block 2", scale=8), (t.s > 1040) & (t.a > 9) & (t.noise(20, 2, 8) > -0.2), under="dirt")
    t.water(62, t.within(340, 486) > 0)
    t.shoulder(0, t.s > 490)
    t.set_biome("swamp")


# ---- the flooded interchange ----

@zone.part(320, 500)
def interchange(b):
    t = b.track(0)
    for s0, s1 in ((378, 390), (438, 447)):
        t.fill(s0, s1, -88, 88, 9, 10, "cracked_asphalt", lambda u, w, v: ~((w > 34) & (w < 48) & (noise2(u * 3, w * 3, 5, 2) > -0.6)))
        t.fill(s0, s1, -88, 88, 8, 9, "dirty_concrete", lambda u, w, v: ~((w > 35) & (w < 47)))
        for a in (s0, s1 - 1):
            t.fill(a, a + 1, -88, 88, 10, 11, "dirty_concrete", lambda u, w, v: noise2(w * 2, u, 6, 3) > -0.4)
        for w in (-70, -50, -30, -11, 9, 28, 54, 74):
            t.fill(s0 + 2, s1 - 2, w, w + 3, -8, 8, CONCRETE)
    r = b.rng("cars")
    for s, w in ((384, -20), (383, 14), (385, -44), (442, 20), (443, -16), (442, -60)):
        t.sub(s, w, 0).prop(str(r.choice(["wrecked_car", "wrecked_van", "wrecked_hatchback", "wrecked_truck"])), 0, 0, 10, float(r.integers(360)))
    fire(t, 384, 6, 10, 1.5, smoke=2), fire(t, 443, -8, 10, 1.5, smoke=2)
    # a ramp that broke off into the water, cars and lamps in the flood
    for w0, w1, s in ((14, 60, 408), (-62, -14, 416)):
        g = b.frame(s, (w0 + w1) / 2, 0)
        g.fill(-5, 5, -23, 23, -8, 9, "cracked_asphalt", lambda u, w, v: np.abs(v - (w * .3 * (1 if w0 > 0 else -1) + 1)) < .8)
    for k in range(16):
        s, w = float(r.integers(352, 474)), float(r.choice([-1, 1])) * float(r.integers(13, 48))
        g = b.frame(s, w * 1.25, "ground")
        g.prop(str(r.choice(["wrecked_car", "wrecked_van", "wrecked_hatchback"])), 0, 0, 0, float(r.integers(360)))
    for s in range(330, 500, 22):
        w = 8.6 if (s // 22) % 2 else -8.6
        t.sub(s, w, 0).streetlight(0, 0, 0, 7, "-w" if w > 0 else "+w", lit=s % 4 == 0)
    b.frame(350, 26, 0).billboard(0, 0, -6, 11, 5, 12, "-u", ["CITY CENTRE", "EXIT 7", "KEEP MOVING"])
    b.frame(466, -26, 0).billboard(0, 0, -6, 11, 5, 12, "-u", ["EVACUATION", "BY RAIL", "TRACK 1"])
    for s, near, L, W, n, st, fi in ((335, 40, 18, 14, 5, "plaster", 0), (338, -44, 16, 16, 6, "brick", 1), (372, 60, 18, 16, 9, "office", 1), (410, 72, 20, 18, 13, "glass", 1), (404, -70, 20, 16, 12, "office", 1),
                                      (452, 58, 18, 18, 10, "brick", 0), (458, -62, 20, 18, 14, "glass", 1), (366, -64, 18, 16, 8, "plaster", 0)):
        block(b, s, near, L, W, n, st, 0.4, fi, v=0)


# ---- the canyon ----

def leaning(b, s, side, floors, style):
    """A tower that has tipped over the line: from the sixth storey on every storey stands a little further out."""
    q = 1 if side < 0 else -1                        # towards the track
    f = b.frame(s, side, 0)
    w0, w1 = (-12, 9) if q > 0 else (-9, 12)
    for k in range(floors - 1, 4, -1):               # from the top down: each storey lays a foundation below itself
        f.sub(0, q * min((k - 4) * 0.45, 3.5), 0).building(-10, 10, w0, w1, 1, style, v=k * 4, interior=False, roof=None, door=None)
    f.building(-10, 10, w0, w1, 5, style, interior=False, roof=None, door="+w" if q > 0 else "-w")
    f.ruin(-10, 10, w0 - 3, w1 + 3, 40, floors * 4 + 1, 0.55)
    f.fill(-10, 10, -14, 14, 24, 37, 0, lambda u, w, v: np.hypot(u - 9, v - 30) + noise3(u, v, w, 4, 3) * 2 < 4, only="solid")
    for u, v in ((2, 28), (-4, 44), (5, 12)):
        fire(f, u, q * 5, v, 1.8, smoke=2)


@zone.part(490, 620)
def canyon_a(b):
    for s, near, L, W, n, st, fi in ((498, 9, 22, 18, 9, "brick", 1), (500, -9, 20, 18, 11, "office", 1), (528, -10, 22, 18, 8, "plaster", 1), (552, 11, 18, 18, 11, "plaster", 0),
                                      (554, -9, 20, 18, 15, "glass", 1), (582, -10, 22, 18, 10, "brick", 1), (606, -11, 16, 16, 13, "office", 0),
                                      (510, 48, 22, 20, 19, "glass", 1), (545, 46, 20, 20, 22, "office", 1), (520, -48, 22, 20, 20, "office", 0), (565, -46, 22, 22, 24, "glass", 1), (585, 46, 20, 20, 18, "brick", 1)):
        block(b, s, near, L, W, n, st, 0.38, fi)
    leaning(b, 526, 20, 13, "office")
    f = b.frame(580, 18, 0)
    f.building(-17, 17, -7, 7, 4, "brick", interior=False, door="-w", shop=True)
    f.ruin(-17, 17, -7, 7, 2, 12, 0.2)
    f.anchor("city.rooftop_watchers_a", 0, 0, 16, look="-w", box=(12, 4, 30))


@zone.part(590, 735)
def canyon_b(b):
    leaning(b, 635, -19, 14, "office")
    f = b.frame(660, -21, 0)
    f.building(-15, 15, -9, 7, 4, "brick", interior=False, door="+w", shop=True)
    f.anchor("city.rooftop_watchers_b", 0, 1, 16, look="+w", box=(12, 4, 30))
    fire(f, 8, -4, 16, 1.4, smoke=2)
    # burning viaduct on the left
    t = b.track(0)
    solid = lambda u, w, v: ~((u > 654) & (u < 664) & (noise2(u * 3, w * 3, 5, 4) > -0.7))
    t.fill(602, 684, 18, 28, 8, 9, "cracked_asphalt", solid), t.fill(602, 684, 18, 28, 7, 8, "dirty_concrete", solid)
    for w in (18, 27):
        t.fill(602, 684, w, w + 1, 9, 10, "dirty_concrete", lambda u, w, v: (noise2(u * 2, 1, 5, 6) > -0.35) & ((np.abs(u - 640) > 9) | (w > 25)))
    for s in range(606, 684, 14):
        t.fill(s, s + 3, 20, 26, -3, 7, CONCRETE)
    for s, w, n in ((612, 23, "wrecked_truck"), (626, 21, "wrecked_car"), (634, 25, "wrecked_van"), (670, 22, "wrecked_car"), (678, 25, "wrecked_hatchback")):
        t.sub(s, w, 0).prop(n, 0, 0, 9, s * 37 % 360)
    for s, w in ((618, 24), (650, 23), (668, 25), (680, 20)):
        fire(t, s, w, 9, 1.8, smoke=2)
    t.sub(640, 22, 0).anchor("city.cam_viaduct", 0, 0, 11, look=70)
    for s, near, L, W, n, st, fi in ((690, -9, 20, 18, 12, "plaster", 1), (716, -11, 20, 18, 9, "brick", 0), (625, 48, 22, 18, 20, "glass", 1), (655, 50, 20, 18, 16, "office", 2), (640, -46, 24, 20, 21, "glass", 0), (676, -46, 22, 20, 25, "office", 1),
                                      (724, 20, 18, 18, 8, "plaster", 0)):
        block(b, s, near, L, W, n, st, 0.38, fi)
    block(b, 700, 30, 18, 18, 17, "glass", 0.3, 1)


@zone.part(490, 740)
def street(b):
    t = b.track(0)
    r = b.rng("street")
    for s in range(492, 738, 11):
        q = 1 if r.random() < .5 else -1
        t.sub(s, q * 8.2, 0).prop(str(r.choice(["wrecked_car", "wrecked_hatchback", "wrecked_van", "jersey_barrier", "tire_stack"])), 0, 0, 0, float(r.integers(-25, 25)))
        g = t.sub(s + 5, -q * 8.6, 0)
        if s % 3 == 0:
            g.streetlight(0, 0, 0, 6, "-w" if q < 0 else "+w", lit=s % 2 == 0)
        elif s % 3 == 1:
            g.pile(0, -q * 1.5, 2, 1.3, "rubble", seed=s), fire(g, 3, 0, 0, 1.0, level=15)
        else:
            fire(g, 0, 0, 0, 0.8)


# ---- the switch yard ----

@zone.part(735, 935)
def switchyard(b):
    t = b.track(0)
    t.siding([(738, 9), (828, 9)])
    # maintenance building with its basement
    f = b.frame(840, -27, 0, turn="grid")
    f.fill(-6, 14, -10, 6, -7, 0, "dark_concrete")
    f.building(-11, 12, -8, 8, 2, "brick", storey=5, interior=False, door=None)
    f.clear(-4, 12, -8, 4, -5, -1), f.fill(-4, 12, -8, 4, -6, -5, FLOOR)
    f.fill(-11, -10, 3, 6, 0, 3, 0), f.fill(2, 5, 7, 8, 0, 3, 0)                # glass door to the yard, second way
    f.stairs(1, 1, -5, 5, 2, "-u", "dirty_concrete"), f.stairs(11, 0, -5, 5, 2, "+u", "dirty_concrete")
    f.railing(-4, 2, 0, 3, 0, "-w+w+u"), f.set(-11, 6, 1, "broken_glass"), f.decal(-12, 4, 0, "glass_shards")
    f.anchor("city.maint_entrance", -12, 4, 0, look="+u")
    f.prop("breaker_console", 6, -8, -5, "+w", mode="off"), f.anchor("city.breaker_panel", 6, -6, -5, look="-w")
    f.prop("control_console", 1, -8, -5, "+w", mode="off"), f.anchor("city.power_choice_console", 1.5, -6, -5, look="-w")
    for u in (4, 8, 10):
        f.prop("transformer" if u == 8 else "server_rack", u, -8, -5, "+w", mode="off")
    f.sign(6, -8, -2, ["MAIN BREAKER", "", "", ""], "+w"), f.sign(1, -8, -2, ["FLOODLIGHTS", "< or >", "OVERRIDE", "+ CRANE BAY"], "+w")
    f.lamp(9, 3, -3, "emergency_lamp_red", "wall", "-w"), f.lamp(-3, -5, -3, "emergency_lamp_red", "wall", "+u"), ambient(f, -4, 12, -8, 4, -2, 7, 5)
    f.pipe([(-4, -7, -2), (11, -7, -2)], "pipe_rusted", valves=5, only="air"), puddle(f, 8, -1, 1.5, -5)
    f.lamp(-10, 2, 3, "emergency_lamp_flicker", "wall", "+u"), f.lamp(4, 6, 4, "emergency_lamp_flicker", "wall", "-w"), f.lamp(-12, 7, 3, "emergency_lamp_flicker", "wall", "-u")
    for u, w, n, l in ((-9, -7, "metal_shelf", "+w"), (-6, -7, "metal_shelf", "+w"), (-3, -7, "workbench", "+w"), (8, -7, "metal_shelf", "+w"), (6, 6, "waiting_bench", "-w"), (-7, 6, "desk_wreck", "-w")):
        f.prop(n, u, w, 0, l)
    ambient(f, -10, 11, -7, 7, 3, 7, 6), f.litter(-10, 11, -7, 0, items=("paper_litter", "rubble_chunks"), density=0.04)
    f.sign(-12, 2, 2, ["RAIL", "MAINTENANCE", "", ""], "-u")
    # crane bay
    f = b.frame(866, -28, 0, turn="grid")
    f.hall(-9, 9, -7, 7, 8, open_u0=6, open_u1=6)
    f.anchor("city.crane_salvage_cache", 0, 1, 0, look="-w")
    f.prop("supply_locker_world", 0, -1, 0, "+w", mode="off"), f.prop("supply_crate", 2, -1, 0, "+w"), f.prop("engine_block", -4, -3, 0, 40), f.prop("workbench", 4, -5, 0, "+w")
    f.lamp(0, -5, 4, "tube_light", "wall", "+w", mode="off"), f.lamp(-7, 5, 4, "emergency_lamp_red", "wall", "+u"), ambient(f, -8, 8, -6, 6, 5, 7, 6)
    f.sign(-1, -1, 1, ["CRANE BAY", "power: OVERRIDE", "", ""], "+w", kind="post")
    # signal tower
    f = b.frame(848, 23, 0, turn="grid")
    f.shell(-4, 4, -4, 4, 0, 8, BRICK, ceil=None), f.fill(-4, 4, -4, 4, 7, 8, "dirty_concrete"), f.fill(-4, 4, -4, 4, -1, 0, FLOOR)
    f.fill(-1, 1, -4, -3, 0, 3, 0)
    f.shell(-4, 4, -4, 4, 8, 12, "old_planks"), f.fill(-3, 3, -4, 4, 9, 11, "industrial_window", only="solid"), f.fill(-4, 4, -3, 3, 9, 11, "industrial_window", only="solid")
    f.fill(-5, 5, -5, 5, 12, 13, "corrugated_rust")
    f.stairs(-6, 4, 0, 8, 2, "+u", "dirty_concrete"), f.fill(1, 6, 6, 7, 7, 8, "dirty_concrete"), f.fill(2, 6, 4, 7, 7, 8, "dirty_concrete"), f.railing(1, 6, 4, 7, 8, "+w+u"), f.line((5, 6, 0), (5, 6, 6), "i_beam_rusted")
    f.fill(1, 3, 3, 4, 8, 11, 0)
    f.prop("gate_lever", 0, -3, 8, "+w", mode="off"), f.prop("control_console", -2, -3, 8, "+w", mode="fault")
    f.anchor("city.signal_tower_lever", 0, -1, 8, look="-w")
    f.lamp(0, 0, 11, "emergency_lamp_flicker", "ceiling"), f.lamp(-3, 0, 3, "emergency_lamp_red", "wall", "+u"), f.lamp(0, -5, 5, "emergency_lamp_flicker", "wall", "-w")
    f.sign(1, -5, 3, ["SIGNAL TOWER", "stairs behind", "", ""], "-w"), ambient(f, -3, 3, -3, 3, 2, 7, 6)
    # platform with the crates on the left
    g = b.frame(815, 0, 0)
    for u, w, k in ((2, 17, 20), (3, 18.5, 70), (-3, 18, 130)):
        g.prop("supply_crate", u, w, 0, k)
    g.prop("supply_locker_world", 0, 18, 0, "-w"), g.prop("pallet", 5, 17, 0, 10), g.anchor("city.yard_supplies", 0, 16, 0, look="+w")
    g.freight_container(-20, 13, 0, 8, "blue"), g.freight_container(9, 15, 0, 7, "red"), g.barricade((-8, 13), (6, 13), "sandbags_barricade", gap=.35)
    fire(g, -6, 19, 0, 0.7)
    # plaza on the left, alley on the right
    g = b.frame(800, 32, 0)
    g.anchor("city.spawn_plaza_left", 0, 0, 0, look="-w")
    g.cylinder(-14, 0, 5, 0, 1, "dirty_concrete", hollow=1), g.cylinder(-14, 0, 1, 0, 4, "cracked_concrete")
    for u, w, n in ((-12, -7, "wrecked_car"), (9, 4, "wrecked_van"), (14, -4, "wrecked_hatchback"), (-6, 9, "waiting_bench")):
        g.prop(n, u, w, 0, u * 31 % 360)
    b.frame(810, -36, 0).anchor("city.spawn_alley_right", 0, 0, 0, look="+w")
    for s, w, l in ((764, 9, False), (790, 12, False), (828, 13, False), (790, -8, False), (808, -12, False), (826, -11, False), (866, 11, True), (890, -9, True), (912, 10, False)):
        t.sub(s, w, 0).streetlight(0, 0, 0, 8, "-w" if w > 0 else "+w", lit=l)
    for s, w in ((772, -13), (798, 22), (816, -22), (858, 14), (884, -20), (900, 16), (828, -14.5), (836, 13), (850, 12), (790, 26), (812, -30), (760, -9)):
        fire(t, s, w, 0, 1.2, smoke=1, level=15)
    for s, w, n in ((784, -12, "wrecked_car"), (804, -18, "wrecked_van"), (860, 9, "wrecked_car"), (880, 12, "wrecked_truck"), (878, -12, "wrecked_hatchback"), (905, -12, "wrecked_car")):
        t.sub(s, w, 0).prop(n, 0, 0, 0, s * 53 % 360)
    for s in (745, 762):
        b.frame(s, 13.5, 0).wagon(0, 0, 0, "box" if s == 745 else "flat")
    for s, near, L, W, n, st, fi in ((752, -14, 22, 18, 6, "brick", 1), (756, 24, 18, 18, 10, "office", 1), (780, 50, 22, 18, 7, "plaster", 1), (842, 42, 20, 18, 12, "office", 1),
                                      (800, -48, 20, 16, 12, "office", 1), (832, -52, 20, 16, 9, "brick", 0), (872, -46, 20, 18, 14, "glass", 1), (872, 32, 22, 18, 6, "brick", 0), (902, 24, 18, 16, 8, "plaster", 1), (900, -26, 20, 18, 7, "brick", 1)):
        block(b, s, near, L, W, n, st, 0.35, fi, base=1)


def bus(f, u, w, v=0, mat="container_red", n=11):
    """A city bus, 3 wide, n long, windows out, both doors open."""
    f.box(u, u + n, w, w + 3, v, v + 1, "dark_steel"), f.shell(u, u + n, w, w + 3, v + 1, v + 4, mat, ceil=mat)
    f.fill(u + 1, u + n - 1, w, w + 3, v + 2, v + 3, "glass_pane", lambda a, c, y: noise3(a * 2, y, c * 2, 3, 4) > -0.2, only="solid")
    f.clear(u + 1, u + n - 1, w + 1, w + 2, v + 1, v + 3)
    for a in (u + 2, u + n - 3):
        f.fill(a, a + 1, w - .4, w + 1, v + 1, v + 3, 0)


@zone.part(735, 935)
def yard_places(b):
    """The places where the crew works in the city yard: relay house, points, crane, pharmacy, flat, police post."""
    t = b.track(0)
    # ---- the points in front of the locomotive ----
    g = t.sub(836, 0, 0)
    g.prop("switch_console", 0, 5.7, 0, "-w", mode="off")
    g.set(1.2, 5.8, 0, "i_beam"), g.prop("signal_head", 1.2, 5.8, 1, "-u", mode="fault")
    g.set([-1.2, -1.2], [5.8, 6.8], [0, 0], "hazard_panel"), g.lamp(-1.2, 5.8, 1, "emergency_lamp_flicker", "floor")
    g.sign(-1.2, 7.6, 1, ["POINTS 4", "frozen: free", "them by HAND", ""], "+w", kind="post")
    place(g, "city.points_crank", 0, 4.4, 0, look="+w")
    # ---- relay house ----
    f = b.frame(776, 21, 0, turn="grid")
    f.fill(-5, 6, -5, 6, 0, 6, 0), f.fill(-4, 5, -3, 4, -2, 0, "dark_concrete"), f.fill(-4, 5, -3, 4, -1, 0, "station_floor")
    f.shell(-4, 5, -3, 4, 0, 4, BRICK), f.fill(-5, 6, -4, 5, 4, 5, "dirty_concrete"), f.fill(-3, 4, -2, 3, 5, 6, "corrugated_rust")
    f.fill(0, 2, -3, -2, 0, 3, 0), f.fill(-4, -3, 0, 2, 1, 3, "industrial_window"), f.fill(4, 5, 0, 1, 0, 3, 0)
    f.prop("breaker_console", 1, 2, 0, "-w", mode="off"), f.prop("breaker_console", 0, 2, 0, "-w", mode="fault")
    for u in (-3, -2, -1, 3):
        f.prop("server_rack", u, 2, 0, "-w", mode="off")
    f.prop("server_rack", -3, -2, 0, "+w", mode="off"), f.prop("server_rack", -2, -2, 0, "+w", mode="off")
    f.path([(-3, 1, 3), (3, 1, 3)], "cable_bundle", only="air")
    f.lamp(1, 0, 3, "tube_light", "ceiling", "+w", mode="off"), f.lamp(-1, 0, 3, "tube_light", "ceiling", "+w", mode="off")
    f.lamp(-1, -4, 3, "emergency_lamp_flicker", "wall", "-w"), f.lamp(3, -4, 3, "emergency_lamp_red", "wall", "-w"), ambient(f, -3, 4, -2, 3, 2, 9, 4), f.lamp(3, -1, 2, "emergency_lamp_red", "wall", "-u")
    f.sign(2, -4, 2, ["RELAY HOUSE", "signal tower", "fuse 3", ""], "-w"), f.sign(2, 2, 2, ["FUSE 3", "SIGNAL TOWER", "blown", ""], "-w")
    f.set(4, 2, 5, "i_beam"), f.lamp(4, 2, 6, "warning_beacon_spin", "floor")
    f.lamp(3, 1, 1, "emergency_lamp_flicker", "wall", "-u", mode="off"), f.decal(-1, 0, 0, "paper_litter"), f.decal(2, -4, 0, "glass_shards")
    place(f, "city.relay_fusebox", 1, 0, 0, look="+w")
    # ---- the controls of the yard crane, and the crane itself ----
    f = b.frame(856, -16, 0, turn="grid")
    f.fill(-3, 4, -3, 4, 0, 5, 0), f.fill(-2, 3, -2, 3, -1, 0, "tread_plate")
    for u, w in ((-2, -2), (2, -2), (-2, 2), (2, 2)):
        f.line((u, w, 0), (u, w, 3), "i_beam_yellow")
    f.fill(-3, 4, -3, 4, 3, 4, "corrugated_rust")
    f.prop("control_console", 1, 2, 0, "-w", mode="off"), f.lamp(0, 0, 2, "tube_light", "ceiling", "+w", mode="off")
    f.set(3, 3, 4, "i_beam"), f.lamp(3, 3, 5, "warning_beacon_spin", "floor"), f.lamp(-1, 2, 2, "emergency_lamp_flicker", "wall", "-w")
    f.sign(2, -1, 2, ["YARD CRANE", "keep hand on", "lever", "MAX 40 T"], "-u")
    f.barricade((-4, -2), (-4, 3), "sandbags_barricade", gap=0), f.barricade((-4, 0), (-4, 3), "sandbags_barricade", v=1), f.barricade((-3, 5), (2, 5), "jersey_barrier", gap=.1)
    place(f, "city.crane_controls", 0, 0, 0, look="+w")
    g = b.frame(851, -12.5, 0)
    g.fill(-2, 2, -2, 2, 0, 1, "dirty_concrete"), g.fill(-1, 1, -1, 1, 1, 13, "truss"), g.lamp(1.6, 0, 6, "emergency_lamp_flicker", "wall", "+u")
    g.fill(-2, 2, -2, 2, 13, 14, "dark_steel"), g.fill(0, 5, -1.5, 1.5, 14, 16, "rusted_panel"), g.fill(4, 7, -1.5, 1.5, 13, 16, "dirty_concrete")
    g.truss((-1, 0, 14), (-10, 3.5, 14), 1, "i_beam_yellow"), g.line((-8, 3, 7), (-8, 3, 14), "chain"), g.set(-8, 3, 6, "i_beam_yellow")
    g.set(-10, 3.5, 16, "i_beam_yellow"), g.lamp(-10, 3.5, 17, "warning_beacon_red", "floor")
    b.frame(862, -9.8, 0).wagon(0, 0, 0, "hopper")
    # ---- the pharmacy ----
    f = b.frame(782, -31.7, 0, turn="grid")
    f.building(-9, 9, -8, 8, 4, "plaster", interior=False, door="+w", shop=True), f.ruin(-9, 9, -8, 8, 8, 17, 0.35)
    f.clear(-8, 8, -7, 7, 0, 3), f.fill(-8, 8, -7, 7, -1, 0, TILES), f.fill(-1, 2, 7, 9, 0, 3, 0)
    f.fill(-8, 8, -3, -2, 0, 3, PLASTER), f.fill(-6, -4, -3, -2, 0, 3, 0), f.fill(4, 6, -3, -2, 0, 3, 0), f.fill(1, 3, -8, -7, 0, 3, 0)
    f.fill(-3, 4, 0, 1, 0, 1, "white_concrete"), f.set(2, 0, 1, "lantern"), f.set(-2, 0, 1, "brewing_stand")
    for u, w, l in ((-8, 4, "+u"), (-8, 1, "+u"), (-5, 4, "-u"), (6, 5, "-u"), (6, 2, "-u"), (-3, -2, "+w"), (0, -2, "+w"), (-1, -7, "+w"), (5, -7, "+w")):
        f.prop("metal_shelf", u, w, 0, l)
    f.prop("field_cot", -7, -7, 0, "+w"), f.prop("supply_crate", -3, -4, 0, "-w", mode="on"), f.prop("supply_locker_world", -8, -4, 0, "+u", mode="on")
    place(f, "city.pharmacy", -4, -5, 0, look="+u")
    for k in (-1, 0, 1):                                  # the green cross over the door
        f.set([k + 0, 0], [8, 8], [6, 6 + k], "lime_concrete")
    f.lamp(-2, 8, 4, "emergency_lamp_flicker", "wall", "+w"), f.lamp(3, 8, 4, "tube_light", "wall", "+w", mode="fault"), glow(f, 0, 9, 6, 11)
    f.sign(2, 8, 3, ["PHARMACY", "", "", ""], "+w"), f.sign(-3, 1, 0, ["NO INSULIN", "NO ANTIBIOTICS", "please stop", "asking"], "+w")
    f.sign(-2, -4, 2, ["bed for 1", "we are 5", "", ""], "-w"), f.lamp(-5, -4, 2, "emergency_lamp_red", "ceiling"), ambient(f, -8, 8, -7, 7, 2, 9, 5)
    f.litter(-8, 8, -7, 7, items=("paper_litter", "paper_litter", "rubble_chunks"), density=0.05), f.decal(0, 4, 0, "glass_shards"), body(f, 6, -5, 0, "-u"), trail(f, [(0, 8), (-5, -2), (-6, -5)])
    # ---- the flat above the plaza ----
    f = b.frame(812, 51, 0, turn="grid")
    f.building(-10, 10, -9, 9, 6, "brick", interior=False, door="-w"), f.ruin(-10, 10, -9, 9, 10, 25, 0.35)
    f.clear(-9, 9, -8, 8, 4, 7), f.fill(-9, 9, -8, 8, 3, 4, "old_planks"), f.clear(-6, 3, -12, -9, 0, 8)
    f.stairs(2, -11, 0, 4, 2, "-u", "dirty_concrete"), f.fill(-5, -1, -12, -9, 3, 4, "dirty_concrete"), f.fill(-1, 0, -10, -9, 3, 4, "dirty_concrete"), f.line((-5, -12, 0), (-5, -12, 3), "i_beam_rusted")
    f.railing(-5, -1, -12, -9, 4, "-w-u"), f.fill(-5, -3, -9, -8, 4, 7, 0)
    f.fill(-9, 9, 0, 1, 4, 7, PLASTER), f.fill(1, 2, -8, 0, 4, 7, PLASTER), f.fill(1, 2, -4, -2, 4, 7, 0), f.fill(-6, -4, 0, 1, 4, 7, 0)
    f.fill(-9, -7, -9, -8, 5, 7, "glass_pane"), f.fill(-2, 1, -9, -8, 5, 7, "broken_glass"), f.fill(4, 7, -9, -8, 5, 7, "industrial_window")
    table(f, -8, -5, -4, -2, 4), chair(f, -8, -5, 4, "+w"), chair(f, -6, -5, 4, "+w"), chair(f, -7, -2, 4, "-w"), f.set(-7, -3, 5, "lantern"), candle(f, -6, -4, 5, 2)
    f.prop("radio_desk", -8, -1, 4, "-w", mode="off"), f.fill(-9, -4, -5, 0, 4, 5, "brown_carpet", only="air")
    for u, w in ((3, -1), (6, -1)):
        f.prop("field_cot", u, w, 4, "-w")
    f.prop("field_cot", 8, -6, 4, "-u"), f.set(4, -7, 4, "barrel"), candle(f, 4, -7, 5, 3), f.set([3, 5], [-4, -5], [4, 4], ["red_wool"][0])
    f.set([4, -5], [-12, -10], [0, 4], "dirty_concrete"), f.set([4, -5], [-12, -10], [1, 5], "lantern"), glow(f, -3, -13, 6, 12)
    f.prop("supply_crate", -1, -2, 4, "-u"), place(f, "city.flat", -3, -3, 4, look="+u")
    f.sign(0, -5, 5, ["we listen for", "trains at 7", "and at 19", ""], "-u"), f.sign(0, -7, 5, ["day 12: a horn!", "day 19: nothing", "day 26: lena", "still listens"], "-u")
    f.sign(-6, -10, 6, ["UP HERE", "", "", ""], "-w"), f.lamp(-2, -10, 6, "emergency_lamp_flicker", "wall", "-w"), f.lamp(-3, -4, 6, "lantern", "ceiling")
    f.decal(-9, -3, 5, "poster", "+u", variant=1), f.decal(2, -5, 5, "poster", "+u", variant=4), ambient(f, -9, 9, -8, 8, 6, 9, 5)
    f.litter(-9, 9, 1, 8, v=4, items=("paper_litter", "rubble_chunks"), density=0.05)
    # ---- the police post across the street ----
    g = b.frame(866, 14, 0)
    g.prop("wrecked_van", 3, 1.5, 0, 0, variant=0), g.barricade((-3, -3.5), (7, -3.5), "jersey_barrier", gap=.1), g.barricade((-3, 5), (6, 5), "razor_wire", gap=.2)
    g.prop("supply_crate", -1.5, 1.8, 0, "-w", mode="off"), g.prop("supply_locker_world", -1.5, 3, 0, "-w", mode="off")
    g.set(0, 3.2, 0, "steel_panel"), g.lamp(0, 3.2, 1, "warning_beacon_spin", "floor"), g.lamp(6.5, -2, 0, "warning_beacon_red", "floor")
    g.sign(-3, -1.5, 0, ["POLICE", "ROAD CLOSED", "use the TRAIN", ""], "-u", kind="post"), body(g, 1, -2, 0, "-u"), g.prop("traffic_cone", -4, 0, 0, variant=0), g.prop("traffic_cone", -4, 2, 0, variant=1)
    place(g, "city.police_van", -1.5, 0, 0, look="+w")
    # ---- where the second attack comes from ----
    place(b.frame(884, -34, 0), "city.spawn_crane_street", 0, 0, 0, look="+w")


@zone.part(735, 935)
def yard_life(b):
    """What the last weeks left in the yard: the queue for the trains, tents, buses, stalls, notices, and light."""
    t = b.track(0)
    # the queue for the evacuation trains, left of the siding
    g = b.frame(796, 18, 0)
    for w in (-1, 2, 5):
        g.barricade((-8, w), (4 if w != 2 else 6, w), "jersey_barrier", gap=.18)
    g.sign(-9, 0, 1, ["EVACUATION", "BY RAIL", "one bag each", "keep moving"], "-u", kind="post"), g.sign(7, 3, 1, ["TRAIN FULL", "next: tomorrow", "next: tomorrow", "next: -"], "-u", kind="post")
    r = b.rng("bags")
    for _ in range(26):
        u, w = float(r.uniform(-9, 8)), float(r.uniform(-.2, 7))
        g.set(u, w, 0, str(r.choice(["brown_wool", "chest", "barrel", "red_wool", "gray_wool", "blue_wool", "brown_carpet", "white_carpet", "hay_block"])), only="air")
    body(g, 0, 1, 0, "+u"), body(g, -5, 3, 0, "-w"), g.prop("waiting_bench", 5, 7, 0, "-w"), g.prop("waiting_bench", -3, 7, 0, "-w")
    b.frame(788, 27, 0).billboard(0, 0, 0, 9, 4, 5, "-w", ["TRACK 1", "WOMEN + CHILDREN", "FIRST"])
    # tents and a field kitchen
    for s, w, m in ((822, 22, "green_wool"), (829, 23, "gray_wool"), (822, 31, "green_wool")):
        e = b.frame(s, w, 0)
        e.tent(-3, 0, length=6, width=5, mat=m), glow(e, 0, 0, 1, 11)
    e = b.frame(834, 31, 0)
    table(e, -2, 2, 0, 1), e.set(-2, 0, 1, "lantern"), e.set(3, 0, 0, "cauldron"), fire(e, 5, 0, 0, 0.8, level=15), e.set([-1, 1], [2, 2], [0, 0], "barrel")
    e.sign(0, -1, 1, ["SOUP", "bring a cup", "", ""], "-w", kind="post")
    # buses that never left, wrecks, a kiosk
    bus(b.frame(806, -23, 0, turn=65), -5, -1), bus(b.frame(896, 19, 0, turn=8), -5, 0, mat="container_blue"), bus(b.frame(758, -11, 0, turn=-4), -5, -1, mat="container_grey")
    for s, w, n in ((790, -13, "wrecked_hatchback"), (798, -17, "wrecked_car"), (822, -24, "wrecked_van"), (818, -12, "wrecked_car"), (846, 13, "wrecked_hatchback"), (888, -14, "wrecked_van"), (872, 21, "wrecked_car"), (880, 24, "wrecked_hatchback"),
                    (780, 13.5, "wrecked_car"), (910, 14, "wrecked_truck"), (918, -11, "wrecked_car"), (893, -21, "wrecked_car"), (790, 40, "wrecked_car"), (834, 38, "wrecked_van")):
        t.sub(s, w, 0).prop(n, 0, 0, 0, s * 71 % 360)
    k = b.frame(812, 27, 0, turn="grid")
    k.shell(-2, 2, -1, 2, 0, 3, "old_planks", ceil="corrugated_rust"), k.fill(-1, 1, -1, 0, 1, 3, 0), k.lamp(0, 0, 2, "lantern", "ceiling"), k.fill(-2, 2, -2, -1, 2, 3, "red_wool")
    k.sign(-2, -2, 1, ["NEWS", "sold out", "since march", ""], "-w")
    # the wall of the missing
    m = b.frame(826, 17, 0, turn="grid")
    m.fill(-4, 4, 0, 1, 0, 3, CONCRETE)
    for u in range(-4, 4):
        m.decal(u, -1, 1, "poster", "-w", variant=u % 6)
    for u, n in ((-4, "MISSING: IDA"), (-2, "SEEN MARCO?"), (0, "DAD WE WENT N."), (2, "COME HOME")):
        m.sign(u, -1, 2, [n, "", "", ""], "-w"), candle(m, u + 1, -1, 0, 1 + abs(u) % 3)
    # street lamps that still burn, traffic signals, cables from house to house
    for s, w in ((784, 24), (819, 27), (858, 20), (797, -20), (830, -12), (896, 11), (876, -16), (756, -12), (924, -9), (770, 27)):
        t.sub(s, w, 0).streetlight(0, 0, 0, 7, "-w" if w > 0 else "+w", lit=True)
    for s, w in ((814, 11.5), (822, -13), (886, 10)):
        e = t.sub(s, w, 0)
        e.line((0, 0, 0), (0, 0, 4), "i_beam"), e.prop("signal_head", 0, 0, 5, "-u", mode="fault")
    for s, w in ((776, 12), (803, 13), (823, 14), (842, 15), (872, 9), (806, -13), (820, -17), (790, -17), (868, -15), (890, -28), (908, -14)):
        fire(t, s, w, 0, 1.0, smoke=1, level=15), t.sub(s, w, 0).prop("steel_drum", 1.4, 0.6, 0)
    for s in (760, 795, 830, 870, 905):
        for w in (-24, -9, 9, 24, 38):
            glow(t, s, w, 4, 9)
    t.litter(752, 925, 7, 40, items=("paper_litter", "rubble_chunks", "vehicle_debris", "tire_stack"), density=0.006), t.litter(752, 925, -34, -7, items=("paper_litter", "rubble_chunks", "vehicle_debris"), density=0.006)


# ---- the boulevard ----

@zone.part(925, 1172)
def boulevard(b):
    t = b.track(0)
    t.anchor("city.spawn_boulevard_chase", 960, -16, 0, look="+w")
    for s, near, L, W, n, st, fi in ((930, 16, 18, 16, 8, "office", 1), (932, -26, 18, 16, 9, "plaster", 0), (956, 15, 20, 16, 6, "brick", 0), (960, -28, 20, 16, 7, "brick", 1), (984, 16, 20, 16, 5, "plaster", 1), (988, -16, 20, 16, 6, "office", 0),
                                      (1014, 18, 18, 14, 4, "brick", 0), (1016, -17, 20, 14, 5, "plaster", 1), (1042, 26, 16, 14, 3, "brick", 0), (1074, -20, 16, 12, 3, "plaster", 0), (1080, 20, 16, 12, 3, "brick", 1),
                                      (1106, -22, 14, 12, 2, "brick", 0), (1112, 24, 14, 12, 2, "plaster", 0), (1138, -26, 12, 10, 2, "brick", 0), (944, 60, 20, 18, 15, "glass", 1), (975, -62, 20, 18, 13, "office", 0), (1010, 58, 20, 18, 11, "office", 1)):
        block(b, s, near, L, W, n, st, 0.4, fi)
    # a fallen overpass
    t.fill(1044, 1054, -60, 60, 10, 11, "cracked_asphalt"), t.fill(1044, 1054, -60, 60, 9, 10, "dirty_concrete")
    for w in (-44, -26, -10, 8, 40):
        t.fill(1046, 1052, w, w + 2, -3, 9, CONCRETE)
    fire(t, 1049, 7, 11, 1.6, smoke=2), t.sub(1049, -14, 0).prop("wrecked_truck", 0, 0, 11, 80)
    r = b.rng("boulevard")
    for s in range(934, 1164, 13):
        q = 1 if r.random() < .5 else -1
        t.sub(s, q * 8, 0).prop(str(r.choice(["wrecked_car", "wrecked_hatchback", "wrecked_van"])), 0, 0, 0, float(r.integers(360)))
        g = t.sub(s + 6, -q * 9, 0)
        if s < 1060:
            g.streetlight(0, 0, 0, 7, "-w" if q < 0 else "+w", lit=s % 2 == 0)
        if s % 3 == 0:
            fire(g, 2, 0, 0, 0.8)
    b.frame(1132, 13, 0).billboard(0, 0, 0, 9, 4, 5, "-u", ["YOU ARE", "LEAVING", "THE CITY"])


@zone.part(925, 1190)
def outskirts(b):
    b.forest(960, 1185, -140, -14, {"oak": 2, "dead_pine": 3, "pine": 3, "young_pine": 2, "snag": 1}, spacing=8, density=lambda s, side, x, z: np.clip((s - 940) / 200, 0.08, 1))
    b.forest(960, 1185, 14, 140, {"oak": 2, "dead_pine": 3, "pine": 3, "young_pine": 2, "snag": 1}, spacing=8, density=lambda s, side, x, z: np.clip((s - 940) / 200, 0.08, 1))
    b.cover(1000, 1185, -90, 90, {"short_grass": 3, "dry_weeds": 3, "fern": 1}, density=0.15)
