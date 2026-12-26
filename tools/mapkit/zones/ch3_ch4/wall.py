"""Behind the gate, s 2430 to 2800: quarantine tents, the wall with its breach for the line, graves, the ridge."""
from .base import *
from . import plan


@zone.part(2436, 2560)
def quarantine(b):
    t = b.track(0)
    for i, s in enumerate(range(2446, 2552, 15)):
        for g in (1, -1):
            e = b.frame(s, g * (17 + (i % 2) * 2), 0, turn="grid")
            e.tent(-3, -2, 0, 7, 5, mat="white_wool" if (i + g) % 3 else "green_wool")
            if i % 2 == 0:
                e.lamp(5, 0, 0, "work_light", look="-w" if g > 0 else "+w")
            e.prop("field_cot", 6, 3, 0, "+u", only_free=True)
            e.prop("supply_crate", 6, -3, 0, "+w", mode="off", only_free=True)
    for g in (1, -1):
        t.fence([(2440, g * 9.5), (2550, g * 9.5)], 3, torn=0.35, posts=8)
    for s, side in ((2470, 11.5), (2500, -11.5), (2530, 11.5)):
        b.frame(s, side, 0).streetlight(0, 0, 0, 9, "-w" if side > 0 else "+w", lit=s != 2500)
    t.litter(2440, 2556, -30, 30, density=0.008, items=("paper_litter", "rubble_chunks", "steel_drum"), up=1)


@zone.part(2600, 2680, order=5)
def quarantine_wall(b):
    """Twenty high and straight across the valley; the line goes through where the section was blown out."""
    f = plan.WALL.frame(b)
    for g in (1, -1):
        for w in range(9, 150, 10):
            a, c = sorted((g * w, g * (w + 10)))
            v = min(f.floor_at(0, a), f.floor_at(0, c), f.floor_at(0, (a + c) / 2)) - 4
            top = 20 if w > 20 else 15
            f.box(-2, 2, a, c, v, top, WALL)
            f.box(-3, 3, *sorted((g * w, g * (w + 2))), v, top + 1, "dark_concrete")
            f.box(-3, 3, a, c, top, top + 1, "dark_concrete")
            if w % 30 == 9:
                f.lamp(-3, g * (w + 5), top - 3, "flood_light", look="-u", mode="on" if w % 60 == 9 else "off")
        f.ruin(-3, 3, *sorted((g * 9, g * 30)), 5, 22, amount=0.45, rubble=0.2)
        f.box(-4, 4, *sorted((g * 40, g * 48)), 18, 25, WALL)
        f.lamp(0, g * 44, 25, "warning_beacon_red", "floor")
        f.scenery("searchlight", 0, g * 44, 26, look="-u", sweep=70, pitch=18, length=90, angle=6, speed=0.3, color="#cfe0ff")
        f.scenery("fire", 6 * g, g * 16, f.floor_at(6 * g, g * 16) + 1, radius=1.4, smoke=1)


@zone.part(2680, 2800)
def graves(b):
    for i in range(6):
        for j in range(5):
            e = b.frame(2682 + i * 5, 11 + j * 3, 0)
            v = e.floor_at(0, 0)
            e.line((0, 0, v), (0, 0, v + 1), "spruce_fence")
    for s, side in ((2715, -11), (2760, 12)):
        e = b.frame(s, side, 0)
        lantern_post(e, 0, 0, e.floor_at(0, 0), 3, "+w" if side < 0 else "-w")
    b.forest(2560, 2800, -170, 170, {"dead_pine": 3, "snag": 2, "stump": 1}, spacing=13, density=lambda s, side, x, z: (np.abs(side) > 13) * (np.abs(s - 2637) > 16) * 0.7)
    b.rocks(2660, 2800, -90, 90, spacing=16, size=(1.0, 3.0), density=0.6, where=lambda s, side, x, z: np.abs(side) > 12)


@zone.part(2120, 2620, order=20)
def dead_trees(b):
    b.forest(2140, 2560, -190, 190, {"dead_pine": 3, "snag": 2, "stump": 1}, spacing=12, density=lambda s, side, x, z: ((side > 74) | (side < -100)) * 0.7 + ((s < 2250) & (np.abs(side) > 44)) * 0.4)
