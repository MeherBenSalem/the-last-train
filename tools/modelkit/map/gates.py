"""Gates and doors that block the track. Drawn as moving models along the track's own direction, not from blocks.

Models are built in 1/16 block with the track centre at x = 0 and the rail top at y = 0; +x is left of travel, +z is forward. They are stored
at 1/SCALE of their size, because a block model may only be 48 units wide; worldgen.client.GateRenderer scales them back.
"""
import os
import sys

import numpy as np

sys.path.insert(0, os.path.join(os.path.dirname(__file__), ".."))
from kit import Mat
from kit.materials import grain, hexc, noise, rgba
from props import AMBER, GREEN, RED, Sketch, lit, text_mask, text_width

SCALE = 8


def chevrons(base="#4f565a", band="#a07c1f", rows=((0.10, 0.22), (0.78, 0.90))):
    """A door leaf: plated steel with hazard bands, big seams and rivets."""
    def paint(w, h, face, rng):
        img = np.zeros((h, w, 3)) + hexc(base) * (0.78 + 0.42 * noise(w, h, 34, rng, 4)[..., None])
        yy, xx = np.mgrid[0:h, 0:w]
        for a, b in rows:
            m = (yy >= a * h) & (yy < b * h)
            s = ((xx + yy) // 9) % 2 == 0
            img[m] = np.where(s[m][:, None], hexc(band), hexc("#191817")) * (0.8 + 0.3 * noise(w, h, 9, rng)[m][:, None])
        for x in range(0, w, 24):
            img[:, x] *= 0.5
            img[:, min(x + 1, w - 1)] *= 1.18
        for y in range(0, h, 32):
            img[y] *= 0.5
            img[min(y + 1, h - 1)] *= 1.18
            img[min(y + 4, h - 1), 4::8] *= 1.45
            img[min(y + 5, h - 1), 4::8] *= 0.55
        r = noise(w, h, 26, rng, 5)
        for _ in range(w // 3):
            x, y, l = rng.integers(0, w), rng.integers(0, h), rng.integers(8, 40)
            r[y:y + l, x] += np.linspace(0.3, 0, l)[: len(r[y:y + l, x])]
        rust = np.clip((r - 0.62) / 0.08, 0, 1)[..., None]
        img = img * (1 - rust) + hexc("#623a26") * (0.6 + 0.8 * noise(w, h, 4, rng)[..., None]) * rust
        img *= (1 - np.clip(yy / h - 0.75, 0, 1) * 1.1)[..., None]
        return rgba(np.clip(img + grain(w, h, rng, 0.02)[..., None], 0, 1))
    return paint


def stencil(text, base="#24282a", color="#b9b4a2"):
    """A bolted plate with a word as large as fits, on its two long sides."""
    def paint(w, h, face, rng):
        img = np.zeros((h, w, 3)) + hexc(base) * (0.8 + 0.4 * noise(w, h, 20, rng, 3)[..., None])
        k = min((w - 6) // text_width(text), (h - 3) // 5)
        if k >= 1 and face in ("north", "south"):
            t = text_mask(text, w, h, (w - text_width(text, k)) // 2, (h - 5 * k) // 2, k) * (noise(w, h, 5, rng) > 0.2)
            img = np.where(t[..., None] > 0, hexc(color) * (0.8 + 0.25 * noise(w, h, 6, rng)[..., None]), img)
            for x, y in ((2, 2), (w - 3, 2), (2, h - 3), (w - 3, h - 3)):
                img[y, x] = hexc("#8a8f90")
        m = np.clip((noise(w, h, 12, rng, 4) - 0.66) / 0.06, 0, 1)[..., None]
        return rgba(np.clip(img * (1 - m) + hexc("#5a3b2a") * m + grain(w, h, rng, 0.02)[..., None], 0, 1))
    return paint


def slat(w, h, face, rng):
    img = np.zeros((h, w, 3)) + hexc("#59605f") * (0.85 + 0.3 * noise(w, h, 40, rng, 4)[..., None])
    prof = np.interp(np.arange(h), [0, 1, 3, 5, h - 1], [1.22, 1.15, 0.95, 0.72, 0.45])
    img *= prof[:, None, None]
    r = noise(w, h, 14, rng, 4)
    m = np.clip((r - 0.64) / 0.06, 0, 1)[..., None]
    img = img * (1 - m) + hexc("#66402b") * (0.6 + 0.7 * noise(w, h, 3, rng)[..., None]) * m
    return rgba(img + grain(w, h, rng, 0.02)[..., None])


DARK, POST = Mat.steel("#33393c", 0.5), Mat.painted("#454c4f", 0.55, rivets=9)


def lamps(s, y, x=84, z=-18, color=RED, on=True):
    for k in (-1, 1):
        s.c((k * x - 3, y, z), (6, 6, 4), lit(on, color))


def rail_gate_frame(s):
    for k in (-1, 1):
        x = 74 if k > 0 else -92
        s.c((x, -10, -12), (18, 150, 24), POST)
        s.c((x - 1, -10, -13), (20, 26, 26), Mat.hazard(width=8))
        s.c((x + (0 if k > 0 else 15), 0, -5), (3, 134, 10), DARK)
    s.c((-94, 134, -16), (188, 6, 32), POST)
    s.c((-88, 140, -14), (176, 26, 28), Mat.painted("#4f5754", 0.6, rivets=12))
    s.c((-104, 140, -11), (16, 22, 22), Mat.painted("#8c7022", 0.5, rivets=6))
    s.c((-100, 162, -4), (8, 5, 8), DARK)
    for x in range(-72, 73, 36):
        s.c((x - 2, 140, -16), (4, 27, 32), DARK)
    s.c((-30, 146, -17.5), (60, 14, 3), stencil("BAY 2"))


def rail_gate_slat(s):
    s.c((-75, 0, -3), (150, 8, 6), slat)


def rail_gate_foot(s):
    s.c((-75, 0, -4), (150, 6, 8), Mat.hazard(width=8))


def blast_leaf(mirror, text, paint=None, rib="#3f4649"):
    def build(s):
        x = -74 if mirror else 0
        s.c((x, 0, -9), (74, 146, 18), paint or chevrons())
        s.c((x + (8 if mirror else 20), 73, -11), (46, 23, 22), stencil(text))
        for y in (14, 58, 102):
            s.c((x + 4, y, -12), (66, 9, 24), Mat.painted(rib, 0.5, rivets=8))
        for i in range(3):
            s.c(((x + 60) if mirror else x + 4, 30 + i * 34, -13), (10, 16, 26), Mat.painted("#8c7022", 0.5))
    return build


def blast_frame(s, text="CHECKPOINT 07", wall="#50584f"):
    for k in (-1, 1):
        x = 72 if k > 0 else -166
        for z in (-22, 13):
            s.c((x, -10, z), (94, 148, 9), Mat.painted(wall, 0.5, rivets=12))
        s.c((158 if k > 0 else -170, -10, -24), (12, 156, 48), POST)
        s.c((72 if k > 0 else -84, -10, -26), (12, 148, 13), Mat.hazard(width=10))
        s.c((72 if k > 0 else -84, -10, 13), (12, 148, 13), Mat.hazard(width=10))
        for y in (24, 70, 116):
            s.c((x + 6, y, -25), (82, 6, 3), DARK)
    s.c((-170, 138, -26), (340, 18, 52), POST)
    s.c((-60, 156, -14), (120, 14, 28), DARK)
    s.c((-64, 141, -28), (128, 14, 2), stencil(text))


def jaw(top):
    def build(s):
        s.c((-76, 0, -13), (152, 66, 26), chevrons("#54514b", "#8e2f20", rows=((0.06, 0.2),) if not top else ((0.8, 0.94),)))
        for x in range(-68, 69, 34):
            s.c((x - 5, 0, -17), (10, 66, 34), Mat.painted("#3b3e3f", 0.5, rivets=8))
        if top:
            s.c((-50, 28, -19), (100, 24, 38), stencil("EVAC 3"))
        for x in range(-76, 76, 19):                       # teeth that interlock
            if (x // 19 + top) % 2:
                s.c((x, -6 if top else 60, -9), (19, 12, 18), Mat.steel("#5a5f62", 0.4))
    return build


def jaw_frame(s):
    for k in (-1, 1):
        x = 74 if k > 0 else -104
        s.c((x, -10, -24), (30, 224, 48), Mat.painted("#4d4b46", 0.55, rivets=12))
        s.c((x - 1, -10, -26), (32, 30, 52), Mat.hazard("#8c2a1c", "#a8a498", 10))
        s.c((x + 8, 40, -27), (14, 120, 3), DARK)
    s.c((-104, 134, -20), (208, 80, 5), Mat.painted("#4d4b46", 0.5, rivets=12))
    s.c((-104, 134, 15), (208, 80, 5), Mat.painted("#4d4b46", 0.5, rivets=12))
    s.c((-108, 214, -26), (216, 12, 52), DARK)
    s.c((-84, 150, -23), (168, 24, 3), stencil("DEPARTURE GATE"))


def drop_door(s):
    s.c((-78, 0, -16), (156, 132, 32), chevrons("#4c5154", rows=((0.0, 0.07), (0.86, 1.0))))
    for x in (-60, -20, 20, 60):
        s.c((x - 6, 0, -20), (12, 132, 40), Mat.painted("#3a4043", 0.5, rivets=8))
    s.c((-78, 60, -21), (156, 12, 42), Mat.painted("#3a4043", 0.5, rivets=8))
    s.c((-58, 84, -22), (116, 24, 44), stencil("CONTAINMENT"))


def drop_frame(s):
    for k in (-1, 1):
        x = 74 if k > 0 else -88
        s.c((x, -8, -26), (14, 144, 8), Mat.hazard(width=10))
        s.c((x, -8, 18), (14, 144, 8), Mat.hazard(width=10))
    s.c((-88, 128, -26), (176, 10, 8), Mat.hazard(width=10))
    s.c((-88, 128, 18), (176, 10, 8), Mat.hazard(width=10))


def flatcar(s):
    st = Mat.steel("#3b3733", 0.8)
    s.c((-26, 17, -80), (52, 5, 160), Mat.wood("#4a3b2c", 6, 0.5))
    for x in (-26, 21):
        s.c((x, 10, -80), (5, 7, 160), st)
    s.c((-6, 8, -80), (12, 9, 160), st)
    for z in (-54, 54):
        s.c((-18, 6, z - 16), (36, 5, 32), st)
        for dz in (-10, 10):
            for x in (-15, 11):
                s.rod(x, 7, z + dz, 7.5, 4, Mat.steel("#5a4335", 0.9), axis="x")
            s.rod(-11, 7, z + dz, 1.4, 22, st, axis="x")
    for z in (-86, 78):
        s.c((-26, 11, z), (52, 10, 8), Mat.hazard(width=8, wear=0.8))
        for x in (-19, 13):
            s.rod(x + 3, 15, z - 6 if z < 0 else z + 8, 4, 6, st, axis="z")
    crate = Mat.painted("#5b4634", 0.8, rivets=10)
    s.c((-20, 22, -60), (40, 34, 56), crate)
    s.c((-20, 22, 6), (40, 22, 40), Mat.painted("#3f4b52", 0.7, rivets=10))
    s.c((-22, 22, -36), (44, 36, 3), st)
    for x in (-26, 24):
        for z in range(-72, 73, 36):
            s.c((x, 22, z), (2, 14, 3), st)
    s.c((-14, 22, 54), (30, 8, 14), Mat.cloth("#5a5246", 0.8), rot=(0, 22.5, 0), pivot=(0, 22, 60))


def derail(s):
    s.c((-20, -4, -10), (12, 9, 20), Mat.hazard("#8c2a1c", "#a8a498", 5, 0.4))
    s.c((8, -4, -10), (12, 9, 20), Mat.hazard("#8c2a1c", "#a8a498", 5, 0.4))
    s.c((-8, -3, -3), (16, 4, 6), DARK)
    s.c((20, -3, -3), (30, 3, 6), DARK)


def lamp_pair(color, y, x, z):
    return lambda s: lamps(s, y, x, z, color)


MODELS = {
    "rail_gate_frame": rail_gate_frame, "rail_gate_slat": rail_gate_slat, "rail_gate_foot": rail_gate_foot,
    "rail_gate_red": lamp_pair(RED, 122, 83, -16), "rail_gate_green": lamp_pair(GREEN, 112, 83, -16),
    "blast_frame": blast_frame, "blast_left": blast_leaf(False, "07"), "blast_right": blast_leaf(True, "07"),
    "blast_red": lamp_pair(RED, 144, 120, -30), "blast_green": lamp_pair(GREEN, 144, 104, -30),
    "sea_frame": lambda s: blast_frame(s, "HAVEN POINT", "#40525a"),
    "sea_left": blast_leaf(False, "HAVEN", chevrons("#3d525c", "#a8a697"), "#34454d"), "sea_right": blast_leaf(True, "POINT", chevrons("#3d525c", "#a8a697"), "#34454d"),
    "jaw_frame": jaw_frame, "jaw_top": jaw(True), "jaw_bottom": jaw(False), "jaw_red": lamp_pair(RED, 176, 89, -28), "jaw_green": lamp_pair(GREEN, 164, 89, -28),
    "drop_frame": drop_frame, "drop_door": drop_door, "drop_red": lamp_pair(RED, 116, 81, -29), "drop_green": lamp_pair(AMBER, 104, 81, -29),
    "flatcar": flatcar, "derail": derail,
}


def _lamps(base, closed="red", opened="green"):
    return [dict(model=f"{base}_{closed}", when="not_open"), dict(model=f"{base}_{opened}", when="open")]


# Positions in blocks from the anchor along the track's axes: [left, up, forward]. turn: degrees about [x, y, z]. window: share of the motion.
# solid: [left from, left to, up from, up to, forward from, forward to] while closed; rest: the same once open.
# solid: volume the closed gate fills, [left0, left1, up0, up1, forward0, forward1] in blocks. clears: how it gives way (up, sides, jaws, all at once).
# frame: always solid, given for the left side and mirrored. rest: solid while open.
BLOCKERS = {
    "depot.rail_gate": dict(kind="gate", initial="closed", open_s=5.0, close_s=4.0, passable_at=0.92, ease="motor", clears="up", solid=[-5, 5, 0, 8, -0.5, 0.5], frame=[[5, 5.75, 0, 10, -0.8, 0.8]],
                            sound="env.gate_roll", end_sound="train.lever_clunk", parts=[
        dict(model="rail_gate_frame"), dict(model="rail_gate_slat", repeat=17, step=[0, 0.5, 0], open=[0, 8.4, 0], hide_above=8.45),
        dict(model="rail_gate_foot", closed=[0, -0.35, 0], open=[0, 8.05, 0]), *_lamps("rail_gate")]),
    "city.switch_blocker": dict(kind="gate", initial="closed", open_s=6.0, close_s=0.0, passable_at=0.9, ease="motor", clears="all", solid=[-2.4, 2.4, 0, 3, -4.6, 4.6],
                                rest=[-9.6, -6.0, 0, 3, -3, 6], sound="ambient.switch_motor", end_sound="ambient.rail_switch", end_fx="fx.dust_cloud", parts=[
        dict(model="flatcar", closed=[0.5, -0.2, 0], closed_turn=[0, 14, 5], open=[-7.8, -0.5, 1.6], open_turn=[0, 0, 2]),
        dict(model="derail", closed=[0, 0, -5.4], open=[3.8, -0.1, -5.4], open_turn=[0, 0, -20], window=[0.7, 1.0])]),
    "military.blast_gate": dict(kind="gate", initial="closed", open_s=6.0, close_s=5.0, passable_at=0.96, ease="heavy", clears="sides", solid=[-5, 5, 0, 8, -0.6, 0.6], frame=[[5, 10.5, 0, 9.5, -1.4, 1.4]],
                                sound="ambient.blast_door", end_sound="env.blast_door_slam", end_fx="fx.dust_cloud", parts=[
        dict(model="blast_frame"), dict(model="blast_left", closed=[0, -0.3, 0], open=[4.85, -0.3, 0]), dict(model="blast_right", closed=[0, -0.3, 0], open=[-4.85, -0.3, 0]),
        *_lamps("blast")]),
    "valley.rockslide_blocker": dict(kind="rubble", initial="closed", open_s=2.5, close_s=0.0, passable_at=1.0, sound="env.rockslide_blast", end_fx="fx.dust_cloud", parts=[]),
    "evac.departure_gate": dict(kind="gate", initial="closed", open_s=6.0, close_s=5.0, passable_at=0.96, ease="heavy", clears="jaws", solid=[-5, 5, 0, 8, -0.8, 0.8], frame=[[5, 6.5, 0, 14, -1.5, 1.5]],
                                sound="ambient.blast_door", end_sound="env.blast_door_slam", end_fx="fx.dust_cloud", parts=[
        dict(model="jaw_frame"), dict(model="jaw_top", closed=[0, 4.1, 0], open=[0, 8.45, 0]), dict(model="jaw_bottom", closed=[0, -0.02, 0], open=[0, -4.7, 0]), *_lamps("jaw")]),
    "tunnel.blast_door": dict(kind="gate", initial="open", open_s=6.0, close_s=1.3, passable_at=0.98, ease="drop", clears="up", solid=[-5, 5, 0, 8, -1, 1], frame=[[5, 5.5, 0, 8.6, -1.5, 1.5]],
                              sound="ambient.blast_door", end_sound="env.blast_door_slam", end_fx="fx.dust_cloud", shake=True, parts=[
        dict(model="drop_frame"), dict(model="drop_door", closed=[0, -0.3, 0], open=[0, 8.05, 0]), *_lamps("drop")]),
    "haven.sea_gate": dict(kind="gate", initial="closed", open_s=8.0, close_s=5.0, passable_at=0.96, ease="heavy", clears="sides", solid=[-5, 5, 0, 8, -0.6, 0.6], frame=[[5, 10.5, 0, 9.5, -1.4, 1.4]],
                           sound="ambient.blast_door", end_sound="env.blast_door_slam", end_fx="fx.dust_cloud", parts=[
        dict(model="sea_frame"), dict(model="sea_left", closed=[0, -0.3, 0], open=[4.85, -0.3, 0]), dict(model="sea_right", closed=[0, -0.3, 0], open=[-4.85, -0.3, 0]),
        *_lamps("blast")]),
}


def sketch(name):
    s = Sketch(name, 0.5 if name in ("flatcar",) else 0.75, "on")
    MODELS[name](s)
    return s


def write(b):
    """Called by the catalogue: textures/block/gate_*.png and models/block/gate/*.json."""
    for name in MODELS:
        b.CURRENT = "gate_" + name
        s = sketch(name)
        s.m.build()
        t = b.texture("gate_" + name, b.dither(s.m.tex))

        el = []
        for c in s.root.cubes:
            r = b.axis_rot(c["rot"])
            lo, hi = np.array(c["origin"]) / SCALE + [8, 0, 8], (np.array(c["origin"]) + c["size"]) / SCALE + [8, 0, 8]
            assert lo.min() >= -16 and hi.max() <= 32, (name, lo, hi)
            faces = {}
            for f, (x, y, w, h) in c["uv"].items():
                lamp = s.m.glow is not None and s.m.glow[y:y + h, x:x + w, 3].mean() > 0.5
                uv = [x * 16 / s.m.size[0], y * 16 / s.m.size[1], (x + w) * 16 / s.m.size[0], (y + h) * 16 / s.m.size[1]]
                faces[f] = dict(texture="#t", uv=[round(v, 5) for v in uv], **({"neoforge_data": b.GLOW} if lamp else {}))
            e = {"from": [round(float(v), 5) for v in lo], "to": [round(float(v), 5) for v in hi], "faces": faces}
            if r:
                piv = np.array(c["pivot"]) / SCALE + [8, 0, 8]
                e["rotation"] = dict(origin=[round(float(v), 5) for v in piv], axis=r[0], angle=r[1])
            el.append(e)
        b.model("gate/" + name, dict(render_type="minecraft:cutout", textures=dict(t=t, particle=t), elements=el))
