"""s 4600 to 5150: out through the quarantine wall into the canyon. The Colossus runs on the right, on an old road.

Beside the track: on the left things close to the train that show its speed, on the right nothing taller than a block before side -12, and only
slender posts to -14.5, which the Colossus breaks when it comes near.
"""
import numpy as np

from mapkit import B, mix
from . import zone
from .kit import CONCRETE as CON, concrete_tower, noise2, noise3, puddles, rock, smooth

CONCRETE = mix(CON, scale=6, grain=0.4)
STEEL = mix("rusted_panel 5, dark_steel 2, steel_panel", scale=5, grain=0.3)
PIPE = mix("rusted_panel 6, container_green 2, dark_steel", scale=7, grain=0.2)


# ---- the quarantine wall ----

@zone.part(4600, 4690)
def launch_wall(b):
    t = b.track(0)
    H = 25

    def wall(u, w, v):
        n = noise3(u, v, w, 7, 31) * 3.2 + noise3(u, v, w, 2.6, 32) * 1.6
        breach = (w < -8.4 + 0.08 * v + 0.35 * n) & (w > -35.5 - 0.35 * np.maximum(v - 6, 0) + n)      # torn open by the Colossus
        gate = (np.abs(w) < 7.2) & (v < 12.5)
        return ~breach & ~gate
    f = b.frame(4632, 0, 0)
    f.fill(-1.8, 1.8, -62, 62, -4, H, CONCRETE, wall)
    f.fill(-2.6, 2.6, -62, 62, H - 2, H, "dark_concrete", wall)                                          # walkway on top
    f.fill(-2.8, -1.8, -62, 62, H, H + 1, "dirty_concrete", lambda u, w, v: wall(u, w, v) & (np.mod(w, 4) < 2.6))
    f.fill(1.8, 2.8, -62, 62, H, H + 1, "dirty_concrete", lambda u, w, v: wall(u, w, v) & (np.mod(w, 4) < 2.6))
    for w in (-58, -46, 12, 22, 32, 44, 56):                                                             # buttresses
        f.fill(-5, 5, w - 1.2, w + 1.2, -4, H - 3, CONCRETE, lambda u, w_, v: (np.abs(u) < 5 - v * 0.14) & wall(u, w_, v))
    # the gate for the line: a steel portal
    f.fill(-2.6, 2.6, -9.2, 9.2, -2, 16, STEEL, lambda u, w, v: ((np.abs(w) > 6.4) & (np.abs(w) < 8.6) | (v > 10.8) & (v < 13.6)) & (v < 15))
    f.fill(-2.8, 2.8, -8.8, 8.8, 11, 12, "hazard_panel", lambda u, w, v: np.abs(u) > 1.7)
    for w in (-5, 5):
        for u, look in ((-3.2, "-u"), (3.2, "+u")):
            f.lamp(u, w, 10, "warning_beacon_spin", "wall", look)
    f.scenery("beacon", 3, 0, 14, rotate=1, color="#ff5030", scale=1.4)
    f.sign(-3.2, 7.6, 2, ["QUARANTINE", "ENDS HERE", "NO RETURN"], "-u")
    # bent reinforcement in the edges of the breach
    r = f.rng("bars")
    for _ in range(34):
        v = r.uniform(2, H - 2)
        w = -8.8 if r.random() < 0.35 else -36 - 0.35 * max(v - 6, 0)
        s = -1 if w > -20 else 1
        f.beam((r.uniform(-1, 1), w, v), (r.uniform(-2, 4), w + s * r.uniform(1.5, 4), v - r.uniform(0, 2)), "pipe_rusted" if r.random() < .3 else "i_beam_rusted", only="air")
    # pieces of the wall thrown towards the train's side of the canyon, outside the way of the giant
    for u, w, q, k in ((12, -33, 25, 6), (21, -32.5, -20, 4), (31, -34, 60, 5), (9, -12.8, 15, 2)):
        g = b.frame(4632 + u, w, "ground", turn=q)
        g.fill(-k / 2, k / 2, -1.4, 1.4, -2, k * 0.6, CONCRETE, lambda a, c, v, k=k: v < k * 0.55 + a * 0.45 + noise3(a, v, c, 2.5, 5) * 0.8)
    for u, w, q, z in ((6, -31, 5, 2.4), (15, -29.5, 4, 1.6), (26, -31.5, 5, 2.2), (4, -11, 2.2, 1)):
        b.frame(4632 + u, w, "ground").pile(0, 0, r=q, h=z)
    f.wear(-5, 5, -62, 62, 0, H, 0.35)
    f.stain(-5, 5, -62, 62, 0, 10, "grime_stain", 0.1, on="walls")
    for s, w, h in ((4634, 15.5, 31), (4634, -49, 33)):
        concrete_tower(b, s, w, h, 6, "+u", seed=int(w), base=0)


@zone.part(4600, 4690)
def apron(b):
    """What the last convoy left behind the wall."""
    t = b.track(0)
    c, s, side = t.cols(4590, 4668, -36, 36)
    n = noise2(b.w.x[c], b.w.z[c], 12, 8) + 0.35 * noise2(b.w.x[c], b.w.z[c], 4, 9)
    m = (np.abs(side) > 5.4) & (n < 0.35 - 1.6 * smooth(4640, 4668, s)) & (b.w.y_full[c] == np.floor(b.w.rail[c] - 0.5).astype(int))
    b.w.put_col(c[m], b.w.y_full[c[m]] - 1, mix("cracked_concrete 5, dirty_concrete 2, broken_concrete, oily_gravel", scale=8, grain=0.3))
    g = b.track(-1)
    for s, w, name, look in ((4641, 13, "wrecked_truck", 170), (4652, 14, "wrecked_truck", 184), (4665, 17, "wrecked_van", 150), (4612, 16, "wrecked_truck", 175), (4622, 24, "wrecked_car", 60),
                             (4648, 25, "wrecked_hatchback", 100), (4657, -33, "wrecked_truck", 20), (4675, -32.5, "wrecked_car", 80)):
        g.sub(s, w, 0).prop(name, 0, 0, 0, look)
    g.barricade((4604, 8.5), (4627, 8.5), "jersey_barrier")
    g.barricade((4638, 8.5), (4676, 8.0), "jersey_barrier")
    for s in (4606, 4644, 4660):
        g.sub(s, 10.5, 0).streetlight(0, 0, 0, 8, "-w", lit=s != 4644)
    for s, w in ((4640, 20), (4650, 19), (4662, 24)):
        f = g.sub(s, w, 0)
        f.prop("supply_crate", 0, 0, 0, 20)
        f.prop("steel_drum", 1, 1, 0)
        f.prop("vehicle_debris", -1, 2, 0)
    b.frame(4616, 30, "ground", turn=12).tent(-4, -2)
    b.frame(4606, 29, "ground", turn=-8).tent(-4, -2)
    b.frame(4648, 31, "ground", turn=80).freight_container(-4, -1.5, 0, 9, "blue")


# ---- the road of the Colossus ----

@zone.part(4640, 5545)
def old_road(b):
    b.road([(s, -21 + 1.2 * np.sin(s / 37)) for s in range(4636, 5560, 28)], width=10, smooth_over=20, holes=0.22, shoulder="gravel")
    t = b.track(-1)
    r = b.rng("posts")
    for s in np.arange(4668, 5535, 34):                                   # lamp posts between road and train: it breaks them
        if r.random() < 0.72:
            f = b.frame(s, -13.2, "ground")
            f.line((0, 0, 0), (0, 0, 9), "i_beam_rusted" if r.random() < 0.5 else "pipe_steel")
            f.beam((0, 0, 9), (0, -3, 9), "i_beam_rusted")
            f.lamp(0, -3, 8, "flood_light", look="-w", mode="on" if r.random() < 0.45 else "off")
    for s in np.arange(4676, 5535, 5.0):                                  # crash barriers on the edge to the deep
        k = noise2(s, 0, 24, 5)
        if k > -0.1 and r.random() < 0.85:
            f = b.frame(s, -29.6, "ground")
            f.prop("jersey_barrier", 0, 0, 0, "+w", variant=int(r.choice([0, 1, 1, 2])))
    for s, name, q in ((4712, "wrecked_car", 30), (4770, "wrecked_van", 170), (4862, "wrecked_hatchback", 200), (4935, "wrecked_truck", 12), (5044, "wrecked_car", 140), (5120, "wrecked_van", 60)):
        b.frame(s, -31.8, "ground").prop(name, 0, 0, 0, q)


# ---- close to the train on the left ----

@zone.part(4672, 4850)
def cutting(b):
    """The rock stands close to the left windows; pipes, brackets and lamps run past."""
    t = b.track(0)
    r = b.rng("cut")
    for k, mat in ((3, "pipe_rusted"), (5, "pipe_steel"), (6, "cable_bundle")):
        t.line((4684, 7.6, k), (4838, 7.6, k), mat, joined=True, only="air")
    for s in np.arange(4688, 4838, 8.0):
        f = t.sub(s, 7.6, 0)
        f.line((0, 0, -1), (0, 0, 8), "i_beam_rusted")
        f.beam((0, 0, 8), (0, 5, 8), "i_beam_rusted", only="air")
        if int(s / 8) % 3 == 0:
            f.lamp(0, -1, 7, "emergency_lamp_flicker", "wall", "-w", mode="fault" if r.random() < 0.4 else "on")


@zone.part(4840, 5160)
def left_side(b):
    t = b.track(-1)
    b.poles(4850, 5150, 9.4, every=22, h=9, broken=0.25, sag=1.6)
    r = b.rng("left")
    t.fence([(s, 7.2) for s in range(4990, 5100, 10)], 2, torn=0.55, ground=True)
    for s in (4858, 4893, 4962, 5010, 5071, 5133):                       # kilometre stones, boxes and heaps of sleepers
        f = b.frame(s, 7.4, "ground")
        f.box(-0.5, 0.5, -0.5, 0.5, 0, 2, "white_concrete")
        g = b.frame(s + 9, 8, "ground")
        g.box(-2.5, 2.5, -1, 1, 0, 1, B("creosote_timber", axis=g.axis("u")))
        g.box(-2, 2, 0, 1, 1, 2, B("creosote_timber", axis=g.axis("u")))
    puddles(b, 4640, 5160, -34, 34, 0.24)


# ---- pipelines from wall to wall ----

def pipeline(b, s, w0, w1, v, broken=(), tower=(), slant=0.0):
    """Two big pipes on a lattice bridge across the canyon, `v` above the rail. broken: [(from, to)] pieces that are missing."""
    f = b.frame(s, 0, 0, turn=slant)

    def there(w):
        gone = np.zeros(np.shape(w), bool)
        for a, c in broken:
            gone |= (w > a) & (w < c)
        return ~gone
    for u in (-2.2, 2.2):
        def body(a, w, y, u=u):
            d = np.hypot(a - u, y - v - 3)
            return ((d < 1.75) | (d < 2.4) & (np.mod(w, 9) < 1)) & there(w + 1.3 * noise3(a, y, 0 * w, 2, 3))
        f.fill(-5, 5, w0, w1, v, v + 6, PIPE, body)
    for u in (-4, 4):
        for k, mat in ((0, "i_beam_rusted"), (-4, "i_beam_rusted")):
            f.fill(u - .7, u + .7, w0, w1, v + k, v + k + 1, B(mat, axis=f.axis("w")), lambda a, w, y: there(w + 0.6 * a))
        f.fill(u - .7, u + .7, w0, w1, v - 3, v, B("i_beam_rusted"), lambda a, w, y: there(w) & (np.abs(np.abs(np.mod(w, 6) - 3) - (y - v + 3)) < 0.75))
    f.fill(-4, 4, w0, w1, v, v + 1, B("i_beam_rusted", axis=f.axis("u")), lambda a, w, y: there(w) & (np.mod(w, 6) < 1))
    f.fill(4.5, 6.5, w0, w1, v, v + 1, "steel_grating", lambda a, w, y: there(w + 2))
    for w in tower:                                                     # lattice legs
        g = min(int(np.ravel(f.floor_at(a, w + c, v - 5)).min()) for a in (-4, 4) for c in (-3, 3)) - 2
        for a in (-1, 1):
            for c in (-1, 1):
                f.beam((a * 5.5, w + c * 4, g), (a * 3.6, w + c * 1.5, v - 4), "i_beam_rusted", thick=1)
        for i, y in enumerate(range(g + 5, v - 5, 6)):
            z = 1 - (y - g) / (v - g)
            p, q = 3.6 + 1.9 * z, 1.5 + 2.5 * z
            for a in (-1, 1):
                f.line((a * p, w - q, y), (a * p, w + q, y), "truss", only="air")
                f.line((-p, w + a * q, y), (p, w + a * q, y), "truss", only="air")
                f.line((-p, w + a * q, y), (p * .85, w + a * q, min(v - 5, y + 6)), "i_beam_rusted", only="air")
        f.fill(-5, 5, w - 3, w + 3, v - 5, v - 4, "dark_steel")
    return f


@zone.part(4730, 4770)
def pipeline_1(b):
    f = pipeline(b, 4750, -58, 30, 23, tower=(-34.5,))
    f.scenery("steam", 0, -8, 25, chance=0.5)
    f.lamp(5, -12, 24, "warning_beacon_red", "floor")
    f.cable((-5, -40, 22), (-5, 14, 22), sag=5)


@zone.part(4862, 4912)
def pipeline_2(b):
    """Torn apart: the right half has fallen into the deep, the left half ends in the air above the track."""
    f = pipeline(b, 4884, -36, 52, 25, broken=((-70, -4),), tower=(35.5, 9.8), slant=-8)
    for u in (-2.2, 2.2):                                                # the end hangs down behind the lane of the Colossus
        f.beam_round((u, -36, 6), (u + 2, -58, -30), 1.8, PIPE, flange=9)
    f.beam_round((-6, -44, -10), (9, -70, -36), 1.8, PIPE, flange=9)
    f.scenery("arc", 0, -4, 25, chance=0.6)
    f.scenery("steam", -2, -4, 27, chance=0.7)
    f.lamp(5, 9, 26, "warning_beacon_red", "floor")


@zone.part(5005, 5045)
def pipeline_3(b):
    f = pipeline(b, 5024, -62, 62, 21, tower=(34.5, -34.5), slant=6)
    f.lamp(5, 8, 22, "warning_beacon_red", "floor")
    f.lamp(5, -12, 22, "warning_beacon_red", "floor")
    f.scenery("steam", 2, 14, 23, chance=0.4)


# ---- towers, arch, things in the distance ----

@zone.part(4690, 4990)
def watchtowers(b):
    for s, side, h, look, ruin in ((4706, -39.5, 17, "+u", 0), (4806, -37.5, 21, "+w", 0.35), (4990, -38, 19, "-u", 0)):
        concrete_tower(b, s, side, h, 5, look, seed=s, ruin=ruin, lit=not ruin)
    concrete_tower(b, 4852, 19, 15, 5, "+u", seed=4852)


@zone.part(5020, 5200)
def watchtowers_2(b):
    concrete_tower(b, 5064, 38, 18, 5, "-w", seed=5064, ruin=0.4, lit=False)
    concrete_tower(b, 5142, -38.5, 22, 5, "+w", seed=5142)


@zone.part(4680, 5140)
def small_towers(b):
    """Slender concrete posts with a lamp between the road and the train. The Colossus breaks them."""
    for i, s in enumerate((4722, 4796, 4871, 4949, 5003, 5078, 5126)):
        f = b.frame(s, -13.3, "ground")
        f.fill(-1.5, 1.5, -1.2, 1.2, -2, 11, CONCRETE)
        f.fill(-2, 2, -1.7, 1.7, 10, 12, "dark_concrete")
        f.lamp(0, 0, 12, "warning_beacon_spin", "floor", mode="on" if i % 3 != 1 else "off")


@zone.part(5060, 5130)
def natural_arch(b):
    """A bridge of rock high above the line: the end of the canyon and the landmark before the quarry."""
    f = b.frame(5098, 0, 0)
    mat = rock("brown")

    def body(u, w, v):
        n = noise3(u, v, w, 11, 41) * 5 + noise3(u, v, w, 4, 42) * 1.8
        low = 37 - 17 * (np.abs(w + 4) / 46) ** 2.2
        high = 47 + 3.5 * noise2(w, 0 * w, 17, 43) + 0.09 * np.abs(w)
        thick = 6.5 + 0.0045 * w * w
        return (v > low + n * 0.6) & (v < high + n * 0.3) & (np.abs(u + 5 * noise2(w, 0 * w, 26, 44)) < thick + n)
    f.fill(-22, 22, -58, 58, 14, 58, mat, body, only="air")
    f.scenery("beacon", 0, 4, 50, color="#ff4020")


@zone.part(4800, 4990)
def far_things(b):
    """Silhouettes above the deep on both sides."""
    W = b.w
    masts = []
    for s, side in ((4778, -66), (4838, -62), (4896, -66), (4950, -64), (5010, -58)):
        f = b.frame(s, side, "ground")
        masts.append(f.pylon(0, 0, 26 + max(0, int(W.rail[W.col(*np.floor(f.world(0, 0)[[0, 2]]).astype(int))] - f.y - 8)), arm=7))
    for p, q in zip(masts, masts[1:]):
        b.cables(p, q, sag=5)
    for s, side, h in ((4925, 74, 0), (4880, -86, 0)):
        f = b.frame(s, side, "ground")
        f.chimney(0, 0, 26, 3, 2)
        f.building(6, 18, -5, 6, 3, "factory", interior=False, door=None)
        f.scenery("fire", 10, 0, 13, radius=4, smoke=True)
        f.lamp(12, 0, 13, "emergency_lamp_flicker", "floor", mode="fault")


@zone.part(4900, 4940)
def camera_rock(b):
    """A pinnacle at the edge of the left lane with a survey platform: the camera of the chase stands on it."""
    f = b.frame(4920, 31, "ground")
    mat = rock("brown")
    f.fill(-8, 8, -5, 8, -8, 12, mat, lambda u, w, v: np.hypot(u * 0.85, w - 1) < 5.6 - 0.24 * np.maximum(v, 0) + noise3(u, v, w, 5, 51) * 1.5)
    top = 10
    f.fill(-3, 3, -2.6, 3, top - 1, top, "old_planks")
    f.clear(-3, 3, -2.6, 3, top, top + 5)
    f.railing(-3, 3, -2.6, 3, top, "+w+u-u")
    f.lamp(2.4, 2.4, top, "lantern", "floor")
    g = b.track(0).sub(4920, 29.4, 0)
    v = float(f.world(0, 0, top)[1] - g.y)
    g.anchor("canyon.cam_colossus_chase", 0, 0, v + 1.7, look=104)


# ---- what grows and lies about ----

@zone.part(4600, 5160)
def scatter(b):
    def off_lane(s, side, x, z):
        a = np.abs(side)
        return (a > 31) | (side > 6.5) & (side < 11) & (s > 4850)
    b.rocks(4640, 5165, -140, 140, spacing=10, size=(0.9, 3.0), mat="dripstone_block 3, granite, packed_mud, tuff", density=0.6, where=off_lane)
    b.forest(4612, 5165, -170, 170, {"snag": 3, "dead_pine": 3, "bare": 2, "dead_bush_big": 3, "log": 1}, spacing=11, density=0.45, where=lambda s, side, x, z: np.abs(side) > 36)
    b.cover(4600, 5165, -90, 90, {"dead_bush": 2, "dry_weeds": 4}, density=0.05)
