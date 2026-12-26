"""The list of the map's blocks. blocks.py turns it into files."""
import numpy as np

import gates
import props
import tiles as T
from kit.materials import hexc
from props import text_mask, text_width

N = 32


def clear(img, a):
    return np.dstack([np.clip(img, 0, 1), a])


# ---- cut-out pictures ----

def chainlink(rng, torn=0):
    yy, xx = np.mgrid[0:N, 0:N]
    a = (((xx + yy) % 8 == 0) | ((xx - yy) % 8 == 0)).astype(float)
    img = T.shade(T.solid("#6a6e6e"), (T.fbm(rng, 6, 2) - 0.5) * 0.7)
    img = T.lay(img, "#6b4530", T.ramp(T.fbm(rng, 7, 3), 0.6, 0.7))
    a[:2] = 1
    a[-1:] = 1
    if torn:
        h = np.hypot(xx - rng.uniform(9, 22), (yy - rng.uniform(16, 24)) * 0.8) + (T.fbm(rng, 6, 2) - 0.5) * 7
        a[(h < 9) & (yy > 2)] = 0
    return clear(img, a)


def window(rng, broken=0, tint="#6d7d7c"):
    img = T.grimy(T.shade(T.solid(tint), (T.fbm(rng, 12, 3) - 0.5) * 0.35), rng, 0.5, "#2c2a22")
    a = 0.42 + 0.34 * T.ramp(T.fbm(rng, 9, 3), 0.45, 1)
    for y in range(0, N, 16):
        for x in range(0, N, 16):
            if rng.random() < broken:
                cx, cy = rng.uniform(4, 12), rng.uniform(4, 12)
                yy, xx = np.mgrid[0:16, 0:16]
                ang = np.arctan2(yy - cy, xx - cx)
                r = 5.5 + 2.6 * np.sin(ang * 3 + rng.uniform(0, 6)) + 2.0 * np.sin(ang * 7 + rng.uniform(0, 6))
                hole = np.hypot(xx - cx, yy - cy) < r
                a[y:y + 16, x:x + 16][hole] = 0
    bar = np.zeros((N, N), bool)
    bar[:, [0, 1, 15, 16, 31]] = True
    bar[[0, 1, 15, 16, 31]] = True
    frame = T.rusted(T.solid("#3a4042"), rng, 0.5)
    img[bar], a[bar] = frame[bar], 1
    return clear(img, a)


def shards(rng, only_edges=False):
    """What is left of a pane: jagged pieces that grow in from the frame."""
    yy, xx = np.mgrid[0:N, 0:N]
    edge = np.minimum(np.minimum(xx, N - 1 - xx), np.minimum(yy, N - 1 - yy))
    ang = np.arctan2(yy - 16, xx - 16)
    reach = 5 + 5 * np.abs(((ang * 11 / 6.28 + rng.random()) % 1) - 0.5) * 2 * rng.uniform(0.8, 1.3) + 3 * np.sin(ang * 3 + rng.uniform(0, 6))
    m = edge < reach
    img = T.shade(T.solid("#8fa3a0"), (T.fbm(rng, 8, 2) - 0.5) * 0.4)
    rim = m & ~((edge + 1.2) < reach)
    img[rim] = hexc("#c6d3cf")
    return clear(img, np.where(m, np.where(rim, 0.85, 0.42), 0))


def blob(rng, color, dark, cover=0.5, soft=0.12, n=N, streak=(1, 1)):
    """An irregular stain that fades to nothing at the edge of the picture."""
    yy, xx = np.mgrid[0:n, 0:n]
    c = rng.uniform(n * 0.42, n * 0.58, 2)
    d = np.hypot((xx - c[0]) / streak[0], (yy - c[1]) / streak[1]) / (n * 0.5)
    f = T.fbm(rng, 9, 4, n)
    m = T.ramp(f * 0.75 + (1 - d) * 0.75, 0.86 - cover * 0.5, 0.86 - cover * 0.5 + soft)
    img = T.grain(T.lay(T.solid(color, n), dark, T.fbm(rng, 7, 3, n)), rng, 0.08)
    # Decals are cut out, not blended, so thin parts break up into specks.
    return clear(img, (m > rng.random((n, n)) * 0.8 + 0.12).astype(float))


def drops(rng, img, count, color, reach=15):
    for _ in range(count):
        a, r = rng.uniform(0, 6.28), rng.uniform(7, reach)
        x, y, s = int(16 + np.cos(a) * r), int(16 + np.sin(a) * r), int(rng.integers(1, 3))
        img[max(0, y):y + s, max(0, x):x + s] = (*hexc(color) * rng.uniform(0.8, 1.1), 1)
    return img


def vein_pair(rng, cover=0.8):
    """Dark roots over the surface and the thin glowing line inside them."""
    v = T.vein_lines(rng, 13, 0.16, cover=cover)
    root = v > 0.18
    img = T.lay(T.solid("#262a1a"), "#4b5230", T.fbm(rng, 5, 2))
    core = T.vein_lines(np.random.default_rng(rng.integers(1 << 30)), 13, 0.05, cover=cover)
    core = np.where(v > 0.72, 1.0, 0) + 0 * core
    glow = np.zeros((N, N, 4))
    glow[..., :3] = hexc("#74e05a") * (0.55 + 0.45 * T.fbm(rng, 6, 2)[..., None])
    glow[..., 3] = core * (T.fbm(rng, 10, 2) > 0.35)
    return clear(img, root.astype(float)), glow


def ivy(rng, colors=("#3b3f27", "#4d4a2e", "#2f3320", "#5a4a30")):
    img, a = np.zeros((N, N, 3)), np.zeros((N, N))
    for _ in range(5):
        x, y = rng.uniform(0, N), 0.0
        while y < N:
            img[int(y) % N, int(x) % N] = hexc("#3a2e22")
            a[int(y) % N, int(x) % N] = 1
            if rng.random() < 0.55:
                lx, ly, c = int(x + rng.integers(-3, 3)), int(y + rng.integers(-1, 2)), hexc(colors[int(rng.integers(len(colors)))]) * rng.uniform(0.75, 1.25)
                for dx, dy in ((0, 0), (1, 0), (0, 1), (1, 1), (2, 1)):
                    if rng.random() < 0.85:
                        img[(ly + dy) % N, (lx + dx) % N] = c * (1.15 if dy == 0 else 0.8)
                        a[(ly + dy) % N, (lx + dx) % N] = 1
            x, y = x + rng.normal(0, 0.8), y + 1
    return clear(img, a)


def stalks(rng, count, colors, height=(12, 30), lean=0.25, heads=None, hang=False, width=1):
    img, a = np.zeros((N, N, 3)), np.zeros((N, N))
    for _ in range(count):
        x, k, h, c = rng.uniform(3, 29), rng.normal(0, lean), int(rng.integers(*height)), hexc(colors[int(rng.integers(len(colors)))])
        for i in range(h):
            y = i if hang else N - 1 - i
            for w in range(width if i < h * 0.7 else 1):
                px = int(x + k * i * (0.4 + i / h) + w)
                if 0 <= px < N:
                    img[y, px], a[y, px] = c * (0.62 + 0.5 * i / h) * rng.uniform(0.85, 1.12), 1
        if heads:
            hx, hy = int(x + k * h * 1.4), (h if hang else N - 1 - h)
            for dx in (-1, 0, 1):
                for dy in (-1, 0, 1):
                    if 0 <= hx + dx < N and 0 <= hy + dy < N and rng.random() < 0.8:
                        img[hy + dy, hx + dx], a[hy + dy, hx + dx] = hexc(heads) * rng.uniform(0.8, 1.2), 1
    return clear(img, a)


def growth(rng, hang=False):
    """Fungal fronds with glowing tips."""
    base = stalks(rng, 9, ("#3c4227", "#4a5130", "#2b2f1e"), (10, 28), 0.3, hang=hang, width=2)
    glow = np.zeros((N, N, 4))
    a = base[..., 3] > 0
    for x in range(N):
        ys = np.flatnonzero(a[:, x])
        if len(ys) and rng.random() < 0.6:
            y = ys[-1] if hang else ys[0]
            glow[y, x] = (*hexc("#8bf06a"), 1)
            if y + 1 < N and a[min(y + 1, N - 1), x] and not hang:
                glow[y + 1, x] = (*hexc("#4fa03c"), 1)
    return base, glow


def litter(rng):
    img, a = np.zeros((N, N, 3)), np.zeros((N, N))
    for _ in range(int(rng.integers(5, 9))):
        w, h, x, y = rng.integers(3, 8), rng.integers(3, 7), rng.integers(0, 25), rng.integers(0, 25)
        c = hexc(("#8d8874", "#77735f", "#a09a84", "#5e4a36", "#6a2e22")[int(rng.integers(5))])
        img[y:y + h, x:x + w] = c * (0.8 + 0.3 * rng.random((min(h, N - y), min(w, N - x), 1)))
        a[y:y + h, x:x + w] = 1
        if h > 3 and w > 4:
            img[y + 1:y + h - 1:2, x + 1:x + w - 1] *= 0.66
    return clear(img, a)


def glass_bits(rng):
    img, a = np.zeros((N, N, 3)), np.zeros((N, N))
    for _ in range(34):
        x, y, l = rng.integers(1, 30), rng.integers(1, 30), rng.integers(1, 4)
        d = rng.integers(0, 2)
        for i in range(l):
            px, py = (x + i) % N, (y + (i if d else 0)) % N
            img[py, px], a[py, px] = hexc("#a9bcb8") * rng.uniform(0.55, 1.2), 1
    return clear(img, a)


def paper(rng, lines, bg="#a39c84", fg="#22201c", band=None, scale=1, torn=True, picture=None):
    """A poster 20 to 26 pixels wide with a title, body lines and torn corners."""
    img, a = np.zeros((N, N, 3)), np.zeros((N, N))
    x0, x1, y0, y1 = 3, 29, 1, 31
    img[y0:y1, x0:x1] = hexc(bg) * (0.82 + 0.3 * T.fbm(rng, 10, 3)[y0:y1, x0:x1, None])
    a[y0:y1, x0:x1] = 1
    if band:
        img[y0 + 1:y0 + 9, x0 + 1:x1 - 1] = hexc(band)
    y = y0 + 2
    for i, t in enumerate(lines):
        m = text_mask(t, N, N, (N - text_width(t)) // 2, y)
        img = np.where(m[..., None] > 0, hexc("#d9d2ba") if band and i == 0 else hexc(fg), img)
        y += 7 if i == 0 else 6
    if picture is not None:
        picture(img, rng)
    else:
        for r in range(y + 1, y1 - 2, 2):
            e = x1 - 3 - int(rng.integers(0, 9))
            img[r, x0 + 2:e] = hexc(fg) * 1.2 + 0.12
    if torn:
        yy, xx = np.mgrid[0:N, 0:N]
        for cx, cy in ((x0, y1), (x1, y0), (x1, y1)):
            if rng.random() < 0.7:
                a[(np.abs(xx - cx) + np.abs(yy - cy)) < rng.integers(3, 6 if cy == y0 else 11)] = 0
    return clear(T.grimy(img, rng, 0.45, "#2a2014"), a)


def face_picture(img, rng):
    img[13:25, 10:22] = hexc("#6b6656")
    img[15:23, 13:19] = hexc("#33302a")
    img[22:25, 11:21] = hexc("#33302a")


def arrow_picture(img, rng):
    for i in range(5):
        img[20 - i:22 + i, 12 + 9 - i * 1:12 + 10 - i] = hexc("#7b1f16")
    img[20:22, 9:18] = hexc("#7b1f16")


def spray(rng, rows, color, scale=3, n=64):
    """Sprayed words, centred: [(text, y), ...] in pixels of a 64 pixel picture."""
    m = np.zeros((n, n))
    for t, y in rows:
        m = np.maximum(m, text_mask(t, n, n, (n - text_width(t, scale)) // 2 + int(rng.integers(-1, 2)), y, scale))
    f = np.maximum.reduce([m] + [np.roll(m, s, ax) * 0.5 for s in (1,) for ax in (0, 1)])
    ys, xs = np.nonzero(m)
    low = [(y, x) for y, x in zip(ys, xs) if y + 1 < n and not m[y + 1, x]]
    for k in rng.choice(len(low), 7, replace=False):
        y, x = low[k]
        f[y:y + int(rng.integers(4, 15)), x:x + 1 + int(rng.random() < 0.4)] = 0.9
    a = (f > 0.44 + 0.3 * T.fbm(rng, 3, 2, n) * rng.random((n, n))).astype(float)
    return clear(T.shade(T.solid(color, n), (T.fbm(rng, 12, 3, n) - 0.5) * 0.5), a)


def biohazard(n, cx, cy, r):
    """The three open rings around a small one, r pixels in radius."""
    yy, xx = np.mgrid[0:n, 0:n] + 0.5
    d0 = np.hypot(xx - cx, yy - cy)
    m, gaps = np.zeros((n, n), bool), np.zeros((n, n), bool)
    for k in range(3):
        a = np.radians(-90 + 120 * k)
        ux, uy = np.cos(a), np.sin(a)
        d = np.hypot(xx - cx - ux * r * 0.52, yy - cy - uy * r * 0.52)
        m |= (d < r * 0.50) & (np.hypot(xx - cx - ux * r * 0.64, yy - cy - uy * r * 0.64) > r * 0.36)
        along, across = (xx - cx) * ux + (yy - cy) * uy, np.abs((xx - cx) * uy - (yy - cy) * ux)
        gaps |= (along > r * 0.75) & (across < r * 0.16) | (along > 0) & (along < r * 0.3) & (across < r * 0.045)
    m = m & ~gaps & (d0 > r * 0.13)
    ring = (np.abs(d0 - r * 0.50) < r * 0.07) & ~m
    away = np.zeros((n, n), bool)
    for k in range(3):
        a = np.radians(90 + 120 * k)
        away |= ((xx - cx) * np.cos(a) + (yy - cy) * np.sin(a)) > d0 * 0.80
    return m | ring & away


def symbol(rng, kind, color):
    yy, xx = np.mgrid[0:N, 0:N]
    d, ang = np.hypot(xx - 15.5, yy - 15.5), np.arctan2(yy - 15.5, xx - 15.5)
    if kind == "cross":
        m = (np.abs(xx - yy) < 3) | (np.abs(xx + yy - 31) < 3)
    elif kind == "circle":
        m = (np.abs(d - 12) < 1.8) | ((np.abs(xx - yy) < 2) & (d < 12))
    else:
        m = (np.abs(d - 11) < 1.6) | ((((ang + 1.57) * 3 / 6.283) % 1 < 0.42) & (d < 9) & (d > 3)) | (d < 2)
    m = m & (d < 15.5)
    f = np.maximum.reduce([m, np.roll(m, 1, 0) * 0.5, np.roll(m, 1, 1) * 0.5]).astype(float)
    return clear(T.shade(T.solid(color), (T.fbm(rng, 6, 2) - 0.5) * 0.5), (f > 0.2 + 0.55 * rng.random((N, N))).astype(float))


def plate_sign(rng, rows, bg, fg, shape="rect", icon=None, k=1, rust=0.32):
    """k: pixels per 1/32 block."""
    n = N * k
    yy, xx = np.mgrid[0:n, 0:n] // k
    img = np.zeros((n, n, 3)) + hexc(bg)
    if shape == "diamond":
        d = np.abs(xx - 15.5) + np.abs(yy - 15.5)
        a = (d < 15.5).astype(float)
        img[(d > 12.5) & (d < 14.5)] = hexc(fg)
    else:
        a = ((yy >= 4) & (yy < 28) & (xx >= 1) & (xx < 31)).astype(float)
        img[(a > 0) & ((yy == 5) | (yy == 26) | (xx == 2) | (xx == 29))] = hexc(fg)
    for t, y in rows:
        img = np.where(text_mask(t, n, n, (n - text_width(t, k)) // 2, y * k, k)[..., None] > 0, hexc(fg), img)
    if icon == "bio":
        img[biohazard(n, n / 2, n * 0.52, n * 0.27)] = hexc(fg)
    if icon == "bolt":
        for i, x in enumerate((17, 16, 15, 14, 13, 16, 17, 16, 15, 14, 13, 12)):
            img[8 + i, x:x + 3] = hexc(fg)
    if icon == "arrow":
        img[14:18, 6:20] = hexc(fg)
        for i in range(7):
            img[9 + i:23 - i, 19 + i] = hexc(fg)
    img = T.rusted(img, rng, rust)
    return clear(T.grimy(img, rng, 0.4), a)


def door_tex(rng, top):
    img = T.plate(rng, "#4a5350", 0.5, seams=False)
    img = T.groove(img, rows=((0, 15) if top else (15, 30)), cols=(1, 30))
    if top:
        img[5:12, 9:23] = hexc("#1b2224")
        img[5, 9:23] = img[11, 9:23] = hexc("#73797a")
        img[6:11:2, 10:22] = hexc("#31393b")
    else:
        img[2:9, 25:28] = hexc("#8a8f90")
        img[3:9, 26] = hexc("#3a3d3e")
        img[20:29, 4:28] = np.where((((np.mgrid[0:9, 0:24][0] + np.mgrid[0:9, 0:24][1]) // 4) % 2 == 0)[..., None], hexc("#93731f"), hexc("#1d1c1b"))
    return img


def build(b):
    cube, families = b.cube, True
    B = lambda s: s.replace("_", " ").title()

    # ---- ground ----
    b.layers("ballast", "Track Ballast", "Stones of the track bed in 16 heights (layers=1..16)", lambda r: T.gravel(r), 16, "gravel", 3)
    b.layers("ash_layer", "Ash", "Ash drifts, 8 heights", lambda r: T.ash(r), 8, "gravel", 2)
    b.layers("rubble_layer", "Rubble", "Crushed masonry, 8 heights", lambda r: T.gravel(r, ("#6f6b64", "#5d5953", "#5a4038", "#7a766d", "#474440"), 30), 8, "gravel", 3)
    cube("cracked_asphalt", "Cracked Asphalt", "ground", "Road surface, five looks", lambda r: T.asphalt(r, int(r.integers(0, 4)), r.random() < 0.4), 5, sound="stone", spin=True, family=True)
    _axis_top(b, "asphalt_line", [lambda r: T.road_line(r), lambda r: T.road_line(r, dash=True)], "Worn centre line. axis = direction of the road (x or z)")
    _axis_top(b, "asphalt_edge", [lambda r: T.road_line(r, x0=4, x1=9), lambda r: T.road_line(r, x0=3, x1=8)], "Worn edge line of a road. axis = x or z")
    cube("scorched_earth", "Scorched Earth", "ground", "Burnt ground", lambda r: T.soil(r, "#2c2826", "#191716", "#4d4844", 0.05), 3, sound="gravel", spin=True, strength=1.0)
    cube("dead_soil", "Dead Soil", "ground", "Dry, dead earth", lambda r: T.soil(r, "#4c4337", "#37302a", "#6c655a", 0.05), 4, sound="gravel", spin=True, strength=1.0)
    cube("oily_gravel", "Oily Gravel", "ground", "Yard gravel dark with oil", lambda r: T.gravel(r, ("#57534d", "#46423e", "#625d55", "#35322f"), 85), 3, sound="gravel", spin=True, strength=1.0)
    cube("toxic_soil", "Toxic Soil", "ground", "Ground soaked with chemicals, faint glow", lambda r: (T.soil(r, "#45461f", "#2b2d18", "#6e6f3a", 0.03), T.ramp(T.fbm(r, 6, 3), 0.86, 1.0) * 0.8), 3,
         sound="gravel", spin=True, light=2, overlay=("#4a5c1c", "#87a23a"), strength=1.0)
    cube("slag", "Molten Slag", "ground", "Cooling slag with glowing cracks", T.slag, 3, sound="stone", spin=True, light=7, overlay=("#a3310c", "#ffb347"))

    # ---- masonry ----
    cube("cracked_concrete", "Cracked Concrete", "masonry", "Weathered concrete, five looks", lambda r: T.concrete(r, cracks=int(r.choice((0, 1, 1, 2)))), 5, sound="stone", spin=True, family=True)
    cube("dirty_concrete", "Dirty Concrete", "masonry", "Plain stained concrete with panel joints", lambda r: T.concrete(r, "#73726b", 0, 0.5, seam=True), 4, sound="stone", family=True)
    cube("dark_concrete", "Dark Concrete", "masonry", "Wet, dark structural concrete", lambda r: T.concrete(r, "#4a4b49", int(r.integers(0, 2)), 0.45), 4, sound="stone", spin=True, family=True)
    cube("broken_concrete", "Broken Concrete", "masonry", "Spalled concrete with bare reinforcement", T.rebar, 4, sound="stone", spin=True)
    cube("sooty_brick", "Sooty Brick", "masonry", "Old city brick", lambda r: T.brick(r), 4, sound="stone", family=True)
    cube("peeling_plaster", "Peeling Plaster", "masonry", "Interior wall, plaster falling off the brick", lambda r: T.plaster(r), 4, sound="stone")
    cube("lab_tile", "Laboratory Tile", "masonry", "Pale wall and floor tiles", lambda r: T.slabs(r, "#878b85", size=16), 3, sound="stone", family=True)
    cube("lab_tile_broken", "Broken Laboratory Tile", "masonry", "Cracked and missing tiles", lambda r: T.slabs(r, "#858982", size=16, broken=0.3, stains=0.6), 4, sound="stone")
    cube("station_floor", "Station Floor", "masonry", "Worn checkered floor", lambda r: _checker(r), 3, sound="stone")

    # ---- metal ----
    cube("rusted_panel", "Rusted Panel", "metal", "Riveted plate, badly rusted", lambda r: T.plate(r, "#4e5355", 0.62), 5, family=True)
    cube("steel_panel", "Steel Panel", "metal", "Painted industrial plate, some wear", lambda r: T.plate(r, "#4b5451", 0.3), 4, family=True)
    cube("dark_steel", "Dark Steel", "metal", "Blackened structural steel", lambda r: T.plate(r, "#303437", 0.28, bolt=8), 4, family=True)
    cube("hazard_panel", "Hazard Panel", "metal", "Yellow and black stripes, worn", lambda r: T.hazard(r), 3, family=True)
    cube("corrugated_steel", "Corrugated Steel", "metal", "Vertical ribs, light rust", lambda r: T.corrugated(r), 4, dict(end=lambda r: T.plate(r, "#4b5254", 0.4, seams=False)), family=True)
    cube("corrugated_rust", "Rusted Corrugated Steel", "metal", "Vertical ribs, heavy rust", lambda r: T.corrugated(r, "#5a4c42", 0.72), 4, dict(end=lambda r: T.plate(r, "#5a4c42", 0.7, seams=False)), family=True)
    cube("tread_plate", "Tread Plate", "metal", "Floor plate with raised pattern", lambda r: T.tread(r), 3, family=True)
    for c, h in (("red", "#66291f"), ("blue", "#2c4152"), ("green", "#39492f"), ("grey", "#5a5d5a")):
        cube(f"container_{c}", f"{c.title()} Container Wall", "metal", "Wall of a shipping container", lambda r, h=h: T.container(r, h, 0.36), 3, dict(end=lambda r, h=h: T.plate(r, h, 0.45, seams=False)))
    b.add("corrugated_sheet", "prop", "Corrugated Sheet", "metal", "Loose cladding on the south side of the block. variant 0 and 1 whole, 2 and 3 torn", "metal", 2.0, size=[1, 1, 1], parts=1, variants=4)
    _sheet(b)

    # ---- structure ----
    _beams(b)
    _grating(b)
    _railing(b)
    _ladder(b)
    _door(b)

    # ---- pipes ----
    b.pipe("pipe_steel", "Steel Pipe", "Connects to other pipes. 8/16 thick", lambda r: T.rusted(T.shade(T.solid("#5b6164"), (T.fbm(r, 10, 3) - 0.5) * 0.3), r, 0.25), 4)
    b.pipe("pipe_rusted", "Rusted Pipe", "8/16 thick", lambda r: T.rusted(T.solid("#5a4c42"), r, 0.8), 4)
    b.pipe("pipe_yellow", "Gas Pipe", "Yellow gas line, 8/16 thick", lambda r: T.rusted(T.shade(T.solid("#8c7022"), (T.fbm(r, 10, 3) - 0.5) * 0.3), r, 0.4), 4)
    b.pipe("pipe_thin", "Thin Pipe", "Conduit or water pipe, 4/16 thick", lambda r: T.rusted(T.solid("#4f5557"), r, 0.35), 2)
    b.pipe("duct", "Air Duct", "Ventilation duct, 12/16 thick", lambda r: T.grimy(T.groove(T.shade(T.solid("#6b7072"), (T.fbm(r, 12, 3) - 0.5) * 0.25), rows=(7, 23), cols=(7, 23)), r, 0.4), 6)
    b.pipe("cable_bundle", "Cable Bundle", "Black cables, 3/16 thick", lambda r: T.grain(T.shade(T.solid("#1c1d1f"), np.broadcast_to(np.where(np.arange(N) % 4 == 0, 0.9, 0)[None], (N, N))), r, 0.2), 1.5, flange=False, sound="cloth")

    # ---- windows and fences ----
    b.pane("industrial_window", "Industrial Window", "windows", "Dirty panes in a steel grid, a few broken", [window(b.rng_of(f"w{i}"), (0, 0.15, 0.3, 0.5)[i]) for i in range(4)], T.plate(b.rng_of("we"), "#3a4042", 0.4, seams=False), "glass", True)
    b.pane("broken_glass", "Broken Glass", "windows", "A smashed pane, shards left in the frame", [shards(b.rng_of(f"s{i}")) for i in range(4)], T.solid("#7f918e"), "glass", True)
    b.pane("chainlink_fence", "Chain-link Fence", "fences", "Wire fence", [chainlink(b.rng_of("c0"))], T.plate(b.rng_of("ce"), "#555a5a", 0.4, seams=False))
    b.pane("chainlink_torn", "Torn Chain-link Fence", "fences", "Wire fence with holes", [chainlink(b.rng_of(f"t{i}"), 1) for i in range(3)], T.plate(b.rng_of("te"), "#555a5a", 0.4, seams=False))

    # ---- props ----
    for n in props.PROPS:
        b.CURRENT = n
        b.prop(n)
    for n in props.MOUNTED:
        b.CURRENT = n
        b.mounted(n)

    # ---- signs ----
    r = b.rng_of
    b.flat("poster", "Poster", "signs", "Torn paper: 0 evacuation, 1 quarantine, 2 curfew, 3 missing, 4 assembly point, 5 wash hands", [
        paper(r("p0"), ["EVAC", "TRAIN", "0600"], band="#7b1f16"), paper(r("p1"), ["ZONE 7", "KEEP", "OUT"], "#a8963e", band="#1d1c1a"), paper(r("p2"), ["CURFEW", "20-05"]),
        paper(r("p3"), ["LOST"], picture=face_picture), paper(r("p4"), ["MEET", "HERE"], picture=arrow_picture, band="#2c4a34"), paper(r("p5"), ["CLEAN", "HANDS"], "#8fa0a0", band="#2c4152")])
    b.flat("graffiti", "Graffiti", "signs", "Spray paint: 0 NO WAY OUT, 1 HELP, 2 THEY HEAR, 3 cross, 4 infection mark, 5 crossed circle", [
        spray(r("g0"), [("NO", 4), ("WAY", 23), ("OUT", 42)], "#8c2a1c"), spray(r("g1"), [("HELP", 20)], "#b0aa98", 4), spray(r("g2"), [("THEY", 8), ("HEAR", 32)], "#1a1a1a", 4),
        symbol(r("g3"), "cross", "#9a2a1a"), symbol(r("g4"), "bio", "#6e8f2c"), symbol(r("g5"), "circle", "#9a2a1a")])
    b.flat("metal_sign", "Metal Sign", "signs", "0 DANGER, 1 biohazard, 2 high voltage, 3 arrow, 4 KEEP CLEAR, 5 CHECKPOINT 07, 6 EXIT", [
        plate_sign(r("m0"), [("DANGER", 9), ("RAILS", 17)], "#8d8a7c", "#7b1f16"), plate_sign(r("m1"), [], "#9a7a22", "#151412", "diamond", "bio", 2, 0.22), plate_sign(r("m2"), [], "#9a7a22", "#151412", "diamond", "bolt"),
        plate_sign(r("m3"), [], "#2c4a5c", "#b5b3a6", icon="arrow"), plate_sign(r("m4"), [("KEEP", 9), ("CLEAR", 17)], "#9a7a22", "#151412"), plate_sign(r("m5"), [("CHECK", 7), ("POINT", 13), ("07", 20)], "#3c4a35", "#b5b3a6", rust=0.18),
        plate_sign(r("m6"), [("EXIT", 13)], "#25523a", "#c6cdbf")], depth=0.6)

    # ---- decals ----
    rs = lambda n, k: [b.rng_of(f"{n}{i}") for i in range(k)]
    b.multiface("grime_stain", "Grime Stain", "decals", "Dark, blood-like stains for any side of a block", [drops(q, blob(q, "#2a1512", "#160c0b", 0.45), 9, "#241210") for q in rs("gs", 5)])
    b.multiface("oil_stain", "Oil Stain", "decals", "Oil and fuel", [blob(q, "#161718", "#0c0d0e", 0.5) for q in rs("os", 3)])
    b.multiface("scorch_mark", "Scorch Mark", "decals", "Soot from fire and explosions", [blob(q, "#191614", "#0e0c0b", 0.75, 0.35) for q in rs("sm", 4)])
    b.multiface("rust_stain", "Rust Stain", "decals", "Rust that has run down a wall", [blob(q, "#5a3322", "#44261a", 0.45, 0.3, streak=(0.55, 1.2)) for q in rs("rs", 4)])
    b.multiface("glass_shards", "Glass Shards", "decals", "Glass on the ground", [glass_bits(q) for q in rs("gb", 3)], "glass")
    b.multiface("paper_litter", "Litter", "decals", "Papers and rubbish", [litter(q) for q in rs("li", 5)], "grass")
    b.multiface("dead_ivy", "Dead Ivy", "decals", "Withered climbing plants", [ivy(q) for q in rs("iv", 4)], "grass")
    b.multiface("moss", "Moss", "decals", "Damp moss", [blob(q, "#3c4426", "#2a3019", 0.6, 0.3) for q in rs("mo", 4)], "grass")

    # ---- infection ----
    cube("infected_flesh", "Infected Growth", "infection", "Solid infection with glowing veins", lambda r: _flesh(r), 4, sound="slime", spin=True, light=3, overlay=("#4f9a34", "#a6f27a"))
    pairs = [vein_pair(q) for q in rs("iv_", 5)]
    b.multiface("infection_veins_decal", "Infection Veins", "infection", "Glowing green veins that creep over any surface", [p[0] for p in pairs], "slime", [p[1] for p in pairs], 2)
    pairs = [growth(q) for q in rs("ig", 4)]
    b.cross("infection_growth", "Infection Fronds", "infection", "Fungal fronds with glowing tips", [p[0] for p in pairs], "slime", [p[1] for p in pairs], 3)
    pairs = [growth(q, True) for q in rs("it", 3)]
    b.cross("infection_tendrils", "Infection Tendrils", "infection", "Hang from a ceiling", [p[0] for p in pairs], "slime", [p[1] for p in pairs], 2)
    b.cross("dry_weeds", "Dry Weeds", "decals", "Dead grass and thistles", [stalks(q, 12, ("#6a5f3e", "#57502f", "#7a6c48"), (6, 26), 0.25, "#5a4a30" if i % 2 else None) for i, q in enumerate(rs("dw", 5))])
    b.cross("rebar_stubs", "Bare Rebar", "decals", "Bent reinforcement that sticks out of broken concrete", [stalks(q, 5, ("#5e3826", "#4a2c1e"), (10, 30), 0.35) for q in rs("rb", 3)], "metal")

    # ---- gates ----
    _gate_blocks(b)
    gates.write(b)


def _flesh(r):
    img, v = T.flesh(r)
    return img, v * 0.9


def _checker(r):
    img = T.slabs(r, "#77756a", size=16, stains=0.5)
    yy, xx = np.mgrid[0:N, 0:N]
    d = ((xx // 16 + yy // 16) % 2 == 0)[..., None]
    return T.cracked(np.where(d, img * 0.52, img), T.crack_mask(r, 1, 24), 0.5)


def _axis_top(b, name, paints, about):
    """A road block with a line on top that follows axis x or z."""
    b.BLOCKS.pop(name, None)
    if f"lasttrain:{name}" in b.TAGS["mineable/pickaxe"]:
        b.TAGS["mineable/pickaxe"].remove(f"lasttrain:{name}")
    b.add(name, "flat_axis", "Road Marking" if name == "asphalt_line" else "Road Edge Line", "ground", about, "stone")
    ms = []
    for v, p in enumerate(paints):
        t = b.texture(f"{name}_top_{v}", p(b.rng_of(f"{name}{v}")))
        ms.append(b.model(f"{name}_{v}" if v else name, dict(parent="minecraft:block/cube_bottom_top", textures=dict(top=t, side="lasttrain:block/cracked_asphalt", bottom="lasttrain:block/cracked_asphalt"))))
    # The painted line runs along z.
    b.states(name, {"variants": {"axis=z": [dict(model=m, **({"y": 180} if y else {})) for m in ms for y in (0, 1)] if name == "asphalt_line" else [dict(model=m) for m in ms],
                                 "axis=x": [dict(model=m, y=y) for m in ms for y in ((90, 270) if name == "asphalt_line" else (90,))]}})
    b.item(name, dict(parent=ms[0]))


def _sheet(b):
    out, cells = {}, {}
    for v in range(4):
        r = b.rng_of(f"sheet{v}")
        img = T.corrugated(r, ("#565d60", "#5a4c42", "#565d60", "#5a4c42")[v], (0.4, 0.7, 0.5, 0.75)[v])
        a = np.ones((N, N))
        if v >= 2:
            f = T.fbm(r, 11, 3)
            yy = np.arange(N)[:, None]
            a = ((f + (0.35 if v == 2 else -0.1) - yy / N * (0.75 if v == 2 else 0.1)) > (0.22 if v == 2 else 0.25)).astype(float)
        t = b.texture(f"corrugated_sheet_{v}", np.dstack([img, a]))
        m = b.model(f"corrugated_sheet_{v}", dict(render_type="minecraft:cutout_mipped", parent="minecraft:block/block", textures=dict(t=t, particle=t), elements=[b.box((0, 0, 14.5), (16, 16, 15.5), "#t")]))
        cells[f"0/{v}"] = [[[0, 0, 0], [[0, 0, 14, 16, 16, 16]]]]
        for f, y in dict(north=0, east=90, south=180, west=270).items():
            out[f"facing={f},variant={v}"] = dict(model=m, **({"y": y} if y else {}))
    b.BLOCKS["corrugated_sheet"]["cells"] = cells
    b.states("corrugated_sheet", {"variants": out})
    b.item("corrugated_sheet", dict(parent="lasttrain:block/corrugated_sheet_0"))


def _axis_states(b, name, m):
    b.states(name, {"variants": {"axis=y": {"model": m}, "axis=z": {"model": m, "x": 90}, "axis=x": {"model": m, "x": 90, "y": 90}}})
    b.item(name, dict(parent=m))


def _beams(b):
    for name, title, color, rust in (("i_beam", "Steel Beam", "#4a4f51", 0.4), ("i_beam_rusted", "Rusted Steel Beam", "#5a4c42", 0.8), ("i_beam_yellow", "Yellow Steel Beam", "#8c7022", 0.35)):
        b.add(name, "axis", title, "structure", "H-section column or beam along its axis", "metal", 5.0, shape=[[2, 0, 1, 14, 16, 15]])
        r = b.rng_of(name)
        t = b.texture(name, T.rivets(T.plate(r, color, rust, seams=False), [(x, y) for x in (3, 28) for y in range(3, 32, 8)]))
        e = b.texture(name + "_dark", T.plate(r, color, rust, seams=False) * 0.72)
        m = b.model(name, dict(parent="minecraft:block/block", textures=dict(t=t, e=e, particle=t), elements=[
            b.box((2, 0, 1), (14, 16, 3.5), dict(side="#t", up="#e", down="#e"), cull=("up", "down")), b.box((2, 0, 12.5), (14, 16, 15), dict(side="#t", up="#e", down="#e"), cull=("up", "down")),
            b.box((6.8, 0, 3.5), (9.2, 16, 12.5), "#e", cull=("up", "down"))]))
        _axis_states(b, name, m)
    b.add("truss", "axis", "Lattice Truss", "structure", "Lattice girder or tower along its axis", "metal", 4.0, see_through=True, shape=[[0, 0, 0, 16, 16, 16]])
    r = b.rng_of("truss")
    yy, xx = np.mgrid[0:N, 0:N]
    steel = T.rusted(T.shade(T.solid("#4d5254"), (T.fbm(r, 8, 2) - 0.5) * 0.3), r, 0.45)
    a = (xx < 4) | (xx > 27) | (np.abs((xx - 3.5) * 32 / 24 - yy) < 2.4) | (yy < 2)
    t = b.texture("truss", np.dstack([steel, a.astype(float)]))
    el = [b.box((0, 0, 0), (16, 16, 0), "#t", faces=("north", "south")), b.box((0, 0, 16), (16, 16, 16), "#t", faces=("north", "south")),
          b.box((0, 0, 0), (0, 16, 16), "#t", faces=("west", "east")), b.box((16, 0, 0), (16, 16, 16), "#t", faces=("west", "east"))]
    for x in (0.02, 13.98):
        for z in (0.02, 13.98):
            el.append(b.box((x, 0, z), (x + 2, 16, z + 2), "#s", cull=("up", "down")))
    s = b.texture("truss_post", T.plate(r, "#4d5254", 0.45, seams=False))
    _axis_states(b, "truss", b.model("truss", dict(parent="minecraft:block/block", render_type="minecraft:cutout_mipped", textures=dict(t=t, s=s, particle=s), elements=el)))
    cube = b.cube
    cube("creosote_timber", "Creosoted Timber", "structure", "Tarred timber of trestles and buffer stops", lambda r: T.planks(r, "#33291f", 16, 0.2, 0.4).transpose(1, 0, 2), 3,
         dict(end=lambda r: T.planks(r, "#463a2c", 32, 0.2, 0.4)), sound="wood", axis=True)
    cube("old_planks", "Weathered Planks", "structure", "Grey boards", lambda r: T.planks(r, "#5a4c3b", 8, 0.6, 0.35), 4, sound="wood", family=True)
    cube("scrap_planks", "Boarded Planks", "structure", "Mixed boards nailed over a gap", lambda r: T.planks(r, ("#5a4632", "#4a3b2c")[int(r.integers(2))], 8, 0.3, 0.5), 3, sound="wood")


def _grating(b):
    yy, xx = np.mgrid[0:N, 0:N]
    r = b.rng_of("grating")
    steel = T.rusted(T.shade(T.solid("#51575a"), (T.fbm(r, 8, 2) - 0.5) * 0.3), r, 0.42)
    a = (xx % 4 < 1) | (yy % 8 < 1) | (xx > 30) | (yy > 30) | (xx < 1) | (yy < 1)
    img = T.shade(steel, np.where(yy % 8 < 1, 0.2, 0.0))
    t = b.texture("steel_grating", np.dstack([img, a.astype(float)]))
    e = b.texture("steel_grating_edge", T.plate(r, "#4a5053", 0.45, seams=False))
    b.add("steel_grating", "plate", "Steel Grating", "structure", "See-through floor. half=top (level with a full block) or bottom", "metal", 3.0, see_through=True, thickness=2)
    ms = {}
    for half, y in (("top", 14), ("bottom", 0)):
        ms[half] = b.model(f"steel_grating_{half}", dict(parent="minecraft:block/thin_block", render_type="minecraft:cutout_mipped", textures=dict(t=t, e=e, particle=e), elements=[
            b.box((0, y + 0.4, 0), (16, y + 2, 16), dict(side="#e", up="#t", down="#t"), cull=("north", "south", "east", "west") + (("up",) if half == "top" else ("down",)) if False else ())]))
    b.states("steel_grating", {"variants": {f"half={h}": dict(model=m) for h, m in ms.items()}})
    b.item("steel_grating", dict(parent=ms["bottom"]))
    tx = dict(t=t, e=e, particle=e)
    el = [b.box((0, 6.6, 0), (8, 8, 16), dict(side="#e", up="#t", down="#t")), b.box((8, 14.6, 0), (16, 16, 16), dict(side="#e", up="#t", down="#t"))]
    for z in (0, 15):
        el += [dict(b.box((-1.3, 5.6, z), (20, 9.4, z + 1), "#e"), rotation=dict(origin=[8, 8, 8], axis="z", angle=45))]
    m = b.model("grating_stairs", dict(parent="minecraft:block/block", render_type="minecraft:cutout_mipped", textures=tx, elements=el))
    b.stairs("grating_stairs", "Grated Stairs", "structure", "Open steel stairs", None, "metal", "steel_grating", custom=dict(stairs=m, inner_stairs=m, outer_stairs=m))
    b.BLOCKS["grating_stairs"]["see_through"] = True


def _railing(b):
    b.add("railing", "edge", "Steel Railing", "structure", "Handrail on the edges of a block (north, east, south, west). Put it in the block above the floor", "metal", 3.0, height=17)
    r = b.rng_of("railing")
    t = b.texture("railing", T.plate(r, "#7d671f", 0.45, seams=False))
    e = b.texture("railing_kick", T.plate(r, "#3d4245", 0.4, seams=False))
    el = [b.box((0, 15, 0), (16, 16.6, 1.6), "#t"), b.box((0, 8, 0.3), (16, 9.2, 1.3), "#t"), b.box((0, 0, 0.3), (16, 2.4, 0.9), "#e")]
    el += [b.box((x, 0, 0.1), (x + 1.4, 15, 1.5), "#t") for x in (0, 14.6)]
    m = b.model("railing", dict(parent="minecraft:block/block", textures=dict(t=t, e=e, particle=t), elements=el))
    b.states("railing", {"multipart": [{"when": {d: "true"}, "apply": dict(model=m, **({"y": y} if y else {}))} for d, y in dict(north=0, east=90, south=180, west=270).items()]})
    b.item("railing", dict(parent=m))


def _ladder(b):
    b.add("steel_ladder", "ladder", "Steel Ladder", "structure", "Ladder on the south side of the block when facing north", "metal", 2.0)
    r = b.rng_of("ladder")
    t = b.texture("steel_ladder", T.plate(r, "#5b6164", 0.45, seams=False))
    el = [b.box((x, 0, 13.4), (x + 1.4, 16, 15), "#t") for x in (2, 12.6)] + [b.box((3.4, y, 13.8), (12.6, y + 1.1, 14.9), "#t") for y in (1.5, 5.5, 9.5, 13.5)]
    m = b.model("steel_ladder", dict(parent="minecraft:block/block", textures=dict(t=t, particle=t), elements=el))
    b.states("steel_ladder", {"variants": {f"facing={d}": dict(model=m, **({"y": y} if y else {})) for d, y in dict(north=0, east=90, south=180, west=270).items()}})
    b.item("steel_ladder", dict(parent=m))
    b.TAGS["climbable"].append("lasttrain:steel_ladder")


def _door(b):
    b.add("bunker_door", "door", "Steel Door", "structure", "Heavy door that opens by hand", "metal", 5.0)
    t = {h: b.texture(f"bunker_door_{h}", door_tex(b.rng_of("door" + h), h == "top")) for h in ("top", "bottom")}
    m = {}
    for h in ("top", "bottom"):
        for k in ("left", "left_open", "right", "right_open"):
            m[h, k] = b.model(f"bunker_door_{h}_{k}", dict(parent=f"minecraft:block/door_{h}_{k}", textures=dict(top=t["top"], bottom=t["bottom"])))
    out = {}
    for f, y0 in dict(east=0, south=90, west=180, north=270).items():
        for h, half in (("bottom", "lower"), ("top", "upper")):
            for hinge in ("left", "right"):
                for o in (False, True):
                    y = (y0 + (0 if not o else 90 if hinge == "left" else 270)) % 360
                    out[f"facing={f},half={half},hinge={hinge},open={str(o).lower()}"] = dict(model=m[h, hinge + ("_open" if o else "")], **({"y": y} if y else {}))
    b.states("bunker_door", {"variants": out})
    b.item("bunker_door", dict(parent="minecraft:item/generated", textures=dict(layer0=t["bottom"])))


def _gate_blocks(b):
    """Static pieces with the look of the moving gates, for gates that never open."""
    big = np.random.default_rng(11)
    img = gates.chevrons()(64, 64, "north", big)[..., :3]
    quads = [img[y:y + 32, x:x + 32] for y in (32, 0) for x in (0, 32)]
    b.cube("blast_gate_heavy", "Blast Gate", "gates", "Reinforced door plate, 2 x 2 pattern: variant 0 bottom left, 1 bottom right, 2 top left, 3 top right", lambda r: quads[0], 1)
    b.BLOCKS.pop("blast_gate_heavy")
    b.TAGS["mineable/pickaxe"].remove("lasttrain:blast_gate_heavy")
    b.flat("blast_gate_heavy", "Blast Gate", "gates", "Reinforced door plate, 2 x 2 pattern: variant 0 bottom left, 1 bottom right, 2 top left, 3 top right", quads, depth=16, z=16, collision=True)
    r = b.rng_of("railgate")
    sl = np.concatenate([gates.slat(32, 8, "north", r)[..., :3] for _ in range(4)])
    foot = sl.copy()
    foot[24:] = gates.Mat.hazard(width=5)(32, 8, "north", r)[..., :3]
    b.flat("rail_gate_panel", "Roller Gate", "gates", "Slatted steel gate, thin. variant 1 is the bottom edge", [sl, foot], depth=4, z=10, collision=True)
    for n in ("rail_gate_panel", "blast_gate_heavy"):
        b.BLOCKS[n]["strength"] = 50.0
    b.add("gate_core", "gate_core", "Gate", "gates", "Invisible. Draws and moves the gate of the blocker anchor it stands at. Placed by the builder", "metal", -1.0, collision=False)
    b.states("gate_core", {"variants": {"": dict(model=b.model("empty", dict(textures=dict(particle="lasttrain:block/steel_panel"), elements=[])))}})
    b.item("gate_core", dict(parent="lasttrain:block/blast_gate_heavy_0"))
    b.add("gate_solid", "invisible", "Gate Collision", "gates", "Invisible wall that a closed gate puts up and takes down", "metal", -1.0)
    b.states("gate_solid", {"variants": {"": dict(model="lasttrain:block/empty")}})
    b.item("gate_solid", dict(parent="lasttrain:block/blast_gate_heavy_0"))
