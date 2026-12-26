"""The ground of the dead industrial valley, s 2800 to 4090: a hole 30 blocks deep beside the rim, the toxic basin, the smelter ridge, the refinery flats."""
from .base import *

FLOOR = ((2800, 58), (2860, 46), (2920, 40), (2990, 43), (3050, 50), (3330, 51), (3420, 55), (3500, 61), (3570, 67))   # world height of the valley floor


@zone.ground(2800, 3570, blend=22)
def valley(t):
    floor = rows(t.s, *FLOOR) + t.noise(36, 3, 700) * 3.2 + t.noise(9, 2, 701) * 0.7
    drop = floor - t.rail
    # the line runs on a shelf; its slope falls to the floor
    edge = 8.5 + t.noise(20, 2, 702) * 1.6
    t.h = lerp(-1.0, drop, smooth(0, 1, (t.a - edge) / np.maximum(4, np.abs(drop) * 1.35))).astype(np.float32)
    # the shoulder of the mountain on the left hides the valley until the overlook
    left = (1 - smooth(2850, 2892, t.s + t.noise(18, 2, 703) * 8)) * smooth(9, 34, t.side + t.noise(14, 2, 704) * 3)
    t.h += left * (26 + 10 * t.noise(24, 3, 705) - drop * smooth(8, 20, t.side))
    right = (1 - smooth(2822, 2852, t.s + t.noise(18, 2, 706) * 6)) * smooth(9, 26, -t.side + t.noise(14, 2, 707) * 3)
    t.h += right * (13 + 7 * t.noise(20, 3, 708) - drop * smooth(8, 20, -t.side))
    # slag terraces on the climb
    slag = smooth(3340, 3390, t.s) * smooth(20, 60, t.a + t.noise(26, 2, 710) * 12)
    t.h += slag * (11 + 13 * t.noise(34, 3, 711))
    t.terraces(4, 0.75, where=slag > 0.2)
    # the far walls of the valley
    t.h += smooth(96, 150, t.a + t.noise(40, 3, 712) * 16) * (34 + 16 * t.noise(50, 3, 713))
    basin = (t.s > 2985) & (t.s < 3345) & (t.a > 15)
    t.h -= smooth(16, 26, t.a) * t.within(3000, 3325, soft=20) * np.maximum(0, t.noise(30, 3, 714) + 0.15) * 7
    t.water(49, basin)
    t.rock("slag", steep=1.25)
    t.paint(mix("dead_soil 4, coarse_dirt 2, oily_gravel 2, gravel 2", scale=8), under="dirt")
    t.paint(mix("toxic_soil 5, mud 3, dead_soil 2, gravel", scale=6), (t.s > 2975 + t.noise(20, 2, 715) * 14) & (t.s < 3360 + t.noise(20, 2, 716) * 14) & (t.a > 12), under="mud")
    t.paint(SLAG, (t.s > 3360 + t.noise(20, 2, 716) * 14) & (t.a > 9), under="blackstone")
    t.set_biome("swamp", (t.s > 2960) & (t.s < 3360))


@zone.ground(3570, 4085, blend=22)
def flats(t):
    t.h[:] = -0.6 + t.noise(24, 2, 720) * 0.35 * smooth(8, 14, t.a)
    yard = t.within(3570, 3758, soft=8) > 0.5
    # behind the lanes: tank yards, then slag heaps, then the wall of the valley
    t.h += smooth(62, 110, t.a + t.noise(30, 3, 721) * 12) * (15 + 13 * t.noise(38, 3, 722))
    t.h += smooth(100, 150, t.a + t.noise(40, 3, 723) * 14) * (18 + 14 * t.noise(50, 3, 724))
    # the cut of s 3920 to 4040: pillars of rock beside the line, with gaps so that the horde stays in sight
    for i, s in enumerate(range(3924, 4040, 14)):
        for sg in (1, -1):
            if (i + (sg > 0)) % 3 == 0:
                continue
            k = np.hypot((t.s - s - 3 * sg) / 1.25, t.side - sg * 9.6) + t.noise(6, 2, 730) * 0.9
            top = 13 + 5 * np.sin(i * 2.1 + sg)
            t.h = np.where((t.side * sg > 6.4) & (t.a < 13.4), np.maximum(t.h, top * (1 - smooth(2.4, 4.2, k)) - 0.8), t.h).astype(np.float32)
    # and the cliffs behind the lanes there
    c = t.within(3930, 4035, soft=26) * smooth(33, 42, t.a + t.noise(18, 3, 731) * 5)
    t.h += c * (17 + 8 * t.noise(22, 3, 732))
    t.rock("slag", steep=1.25)
    t.paint(mix("dead_soil 4, oily_gravel 3, gravel 3, coarse_dirt", scale=8), under="gravel")
    t.paint(mix("gravel 5, oily_gravel 2, coarse_dirt", scale=6), (t.a > 13) & (t.a < 29), under="gravel")
    t.paint(PLAZA, yard & (t.a < 46), under="gravel")
    t.paint(SLAG, t.a > 60, under="blackstone")
    t.shoulder(0, yard & (t.a < 46))
