"""s 5160 to 5500: the rim of the flooded quarry. On the right, beyond the lane, a dragline stands at the water; on the left the ruined substation
behind the free lane of the Colossus."""
import numpy as np

from mapkit import B, mix
from . import zone
from .kit import CONCRETE as CON, concrete_tower, noise3, puddles

CONCRETE = mix(CON, scale=6, grain=0.4)
RUST = mix("rusted_panel 6, dark_steel", scale=5, grain=0.3)
YELLOW = mix("yellow_terracotta 1, rusted_panel 3, dark_steel", scale=5, grain=0.4)


@zone.part(5240, 5390)
def dragline(b):
    """A walking excavator, 40 high, on the edge of the pit: a black shape against the sky."""
    f = b.frame(5318, -46, 0, turn=38)
    g = min(int(np.ravel(f.floor_at(u, w, -1)).min()) for u in (-7, 0, 7) for w in (-7, 0, 7))
    f.fill(-9, 9, -9, 9, g - 2, 0, CONCRETE, lambda u, w, v: np.hypot(u, w) < 8.5 + 0.12 * -v)          # its foundation in the slope
    f.fill(-8, 8, -8, 8, 0, 2, RUST, lambda u, w, v: np.hypot(u, w) < 7.5)
    f.fill(-9, 7, -5, 5, 3, 12, YELLOW, lambda u, w, v: (np.abs(w) < 5) & (v < 11 - 0.3 * np.maximum(-u - 5, 0)))
    f.fill(-9, 7, -5, 5, 2, 3, "dark_steel")
    f.fill(5, 9, 1.5, 5, 7, 12, "dark_steel")                                                            # cab
    f.fill(8, 9, 2, 4.5, 8.5, 11, "yellow_stained_glass")
    f.lamp(9, 3, 12, "warning_beacon_spin", "floor")
    for c in (-2.5, 2.5):                                                                                 # the boom
        f.beam((6, c, 4), (44, c * 0.35, 34), "i_beam_rusted", thick=1)
        f.beam((4, c, 11), (43, c * 0.35, 36), "i_beam_rusted", thick=1)
        f.beam((-6, c, 11), (0, c * 0.5, 26), "i_beam_rusted", thick=1)
        f.beam((5, c, 11), (0, c * 0.5, 26), "i_beam_rusted", thick=1)
        f.cable((0, c * 0.5, 26), (43, c * 0.35, 36), sag=1)
    for k in np.linspace(0.06, 0.95, 12):
        z = 1 - 0.65 * k
        f.beam((6 + 38 * k, -2.5 * z, 4 + 30 * k), (5 + 38 * k, 2.5 * z, 10 + 26 * k), "truss", only="air")
    for c in (-0.6, 0.6):
        f.cable((43, c, 34), (40, c, 2), sag=0)
    f.fill(37, 43, -2.5, 2.5, -2, 3, RUST, lambda u, w, v: (np.abs(u - 40) > 2) | (np.abs(w) > 1.5) | (v < -1))
    f.lamp(44, 0, 37, "warning_beacon_red", "floor")
    f.scenery("searchlight", 8, 0, 13, look="+u", sweep=40, pitch=12, length=70, angle=7, speed=0.4, color="#cfe0ff")


@zone.part(5190, 5400)
def substation(b):
    f = b.frame(5285, 0, "ground")
    t = b.track(-1)
    c, s, side = t.cols(5225, 5345, 38, 70)
    y = b.w.y_full[c]
    b.w.put_col(c, y - 1, mix("gravel 6, oily_gravel 2, cracked_concrete", scale=7, grain=0.3))
    t.fence([(5222, 37.5), (5262, 37.5), (5300, 37.5), (5348, 37.5)], 3, torn=0.4, ground=True)
    for i, s in enumerate((5236, 5254, 5272, 5298, 5316, 5334)):
        g = b.frame(s, 46, "ground")
        g.fill(-4, 4, -3, 3, -3, 0, CONCRETE)
        for u in (-3, 0, 2):
            g.prop("transformer", u, -1, 0, 0, mode="on" if i % 3 else "off")
        for u in (-4, 4):                                                       # bus bar portals
            g.line((u, 4, 0), (u, 4, 12), "i_beam_rusted")
        g.fill(-5, 5, 4, 5, 12, 13, B("i_beam_rusted", axis=g.axis("u")))
        for u in (-2, 0, 2):
            g.line((u, 4, 9), (u, 4, 12), "gray_concrete")
            g.cable((u, 4, 9), (u, 0, 3), sag=1)
        if i in (1, 4):
            g.scenery("arc", 0, 4, 10, chance=0.7)
        if i == 2:
            g.scenery("fire", 0, 0, 2, radius=2, smoke=True)
        g.lamp(3, 2, 0, "emergency_lamp_flicker", "floor", mode="fault")
    h = b.frame(5285, 60, "ground")
    h.building(-12, 12, -5, 6, 2, "factory", interior=False, door="-w")
    h.ruin(-13, 13, -6, 7, 2, 12, 0.5, scale=5, seed=5)
    masts = []
    for s, side in ((5215, 66), (5285, 73), (5360, 68)):
        g = b.frame(s, side, "ground")
        masts.append(g.pylon(0, 0, 26, arm=7))
    for p, q in zip(masts, masts[1:]):
        b.cables(p, q, sag=5)
    concrete_tower(b, 5416, -39, 14, 5, "+w", seed=5416)
    concrete_tower(b, 5208, 40, 17, 5, "-w", seed=5208)


@zone.part(5160, 5545)
def rim(b):
    b.poles(5170, 5390, 9.4, every=22, h=9, broken=0.2, sag=1.6)
    puddles(b, 5165, 5535, -34, 34, 0.24)
    b.rocks(5170, 5540, -140, 140, spacing=10, size=(0.9, 3.0), mat="dripstone_block 3, granite, packed_mud, tuff", density=0.6,
            where=lambda s, side, x, z: (np.abs(side) > 36.5) & ~((s > 5215) & (s < 5355) & (side > 0) & (side < 76)))
    b.forest(5175, 5540, -170, 170, {"snag": 3, "dead_pine": 3, "bare": 2, "dead_bush_big": 3, "log": 1}, spacing=11, density=0.4,
             where=lambda s, side, x, z: (np.abs(side) > 38) & ~((s > 5205) & (s < 5370) & (side > 0) & (side < 80)))
    b.cover(5160, 5545, -90, 90, {"dead_bush": 2, "dry_weeds": 4}, density=0.05)
    for s, side, name, q in ((5196, -31.8, "wrecked_truck", 15), (5262, -32, "wrecked_van", 190), (5376, -31.8, "wrecked_truck", 170), (5455, -32, "wrecked_car", 40), (5440, 31, "wrecked_truck", 100)):
        b.frame(s, side, "ground").prop(name, 0, 0, 0, q)
