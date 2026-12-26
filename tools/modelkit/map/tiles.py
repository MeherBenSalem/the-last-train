"""Seamless block surfaces. Every painter returns an (N, N, 3 or 4) float image that repeats without a visible seam."""
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.join(os.path.dirname(__file__), ".."))
from kit.materials import hexc

N = 32


def fbm(rng, scale=8, octaves=3, n=N, stretch=(1, 1)):
    """Periodic value noise in 0..1. stretch=(1, 4) makes features four times as long downwards."""
    out, amp, total = np.zeros((n, n)), 1.0, 0.0
    for o in range(octaves):
        cx, cy = (max(1, round(n / max(scale * st / 2 ** o, 1))) for st in stretch)
        g = rng.random((cy, cx))
        y, x = np.arange(n) * cy / n, np.arange(n) * cx / n
        yi, xi = y.astype(int), x.astype(int)
        fy, fx = (y - yi)[:, None], (x - xi)[None]
        fy, fx = fy * fy * (3 - 2 * fy), fx * fx * (3 - 2 * fx)
        a = g[yi][:, xi] * (1 - fx) + g[yi][:, (xi + 1) % cx] * fx
        b = g[(yi + 1) % cy][:, xi] * (1 - fx) + g[(yi + 1) % cy][:, (xi + 1) % cx] * fx
        out += (a * (1 - fy) + b * fy) * amp
        total += amp
        amp *= 0.55
    out /= total
    lo, hi = np.percentile(out, (1, 99))
    return np.clip((out - lo) / (hi - lo + 1e-9), 0, 1)


def solid(color, n=N):
    return np.broadcast_to(hexc(color), (n, n, 3)).copy()


def lay(img, color, mask):
    """Paints color (hex or image) over img with a 0..1 mask."""
    c = hexc(color) if isinstance(color, str) else color
    m = np.clip(mask, 0, 1)[..., None]
    return img * (1 - m) + c * m


def shade(img, amount):
    return np.clip(img * (1 + amount[..., None]), 0, 1)


def grain(img, rng, amount=0.05):
    return np.clip(img * (1 + (rng.random(img.shape[:2]) - 0.5)[..., None] * 2 * amount), 0, 1)


def ramp(m, lo, hi):
    return np.clip((m - lo) / (hi - lo), 0, 1)


def relief(img, height, strength=0.5):
    """Lights a height map from the top left."""
    d = (height - np.roll(height, (1, 1), (0, 1))) * strength
    return shade(img, np.clip(d, -0.5, 0.5))


def crack_mask(rng, count=2, length=40, branch=0.08, n=N, wander=0.5):
    m = np.zeros((n, n))
    walks = [(rng.uniform(0, n), rng.uniform(0, n), rng.uniform(0, 2 * math.pi), length) for _ in range(count)]
    while walks:
        x, y, a, left = walks.pop()
        while left > 0:
            m[int(y) % n, int(x) % n] = max(m[int(y) % n, int(x) % n], min(1, 0.55 + left / length))
            a += rng.normal(0, wander)
            x, y, left = x + math.cos(a), y + math.sin(a), left - 1
            if rng.random() < branch and left > 6:
                walks.append((x, y, a + rng.choice((-1, 1)) * rng.uniform(0.6, 1.3), left * 0.5))
    return m


def cracked(img, m, depth=0.62):
    img = shade(img, -m * depth)
    return shade(img, np.roll(m, (1, 1), (0, 1)) * (1 - m) * 0.16)


def streaks(rng, count=10, n=N, length=(6, 22), start=None):
    """Vertical runs, brightest at the top. Wraps around."""
    m = np.zeros((n, n))
    for _ in range(count):
        x, y, l = rng.integers(0, n), (rng.integers(0, n) if start is None else start), rng.integers(*length)
        for i in range(l):
            m[(y + i) % n, x] = max(m[(y + i) % n, x], 1 - i / l)
    return m


def rusted(img, rng, amount=0.4, base="#644231", deep="#38241b", light="#7c5641"):
    """Rust in patches with a dark core and a pale rim, and thin runs below."""
    n = img.shape[0]
    m = fbm(rng, 13, 4, n) + 0.28 * streaks(rng, int(6 + 14 * amount), n)
    t = 1.12 - amount
    r = lay(solid(base, n), light, fbm(rng, 5, 2, n) ** 2 * 0.7)
    r = lay(r, deep, ramp(m, t + 0.10, t + 0.32) * 0.9)
    img = shade(img, -ramp(m, t - 0.12, t) * 0.18)
    return lay(img, grain(r, rng, 0.10), ramp(m, t, t + 0.05))


def grimy(img, rng, amount=0.35, color="#1d1a17", scale=11):
    n = img.shape[0]
    return lay(img, color, ramp(fbm(rng, scale, 3, n, (1, 1.6)), 0.45, 1.0) * amount)


def groove(img, rows=(), cols=(), depth=0.45, hi=0.14):
    n = img.shape[0]
    d = np.zeros((n, n))
    for r in rows:
        d[r % n] -= depth
        d[(r + 1) % n] += hi
    for c in cols:
        d[:, c % n] -= depth
        d[:, (c + 1) % n] += hi
    return shade(img, d)


def rivets(img, points):
    n = img.shape[0]
    for x, y in points:
        img[y % n, x % n] = np.clip(img[y % n, x % n] * 1.5 + 0.04, 0, 1)
        img[(y + 1) % n, x % n] *= 0.5
        img[y % n, (x + 1) % n] *= 0.72
    return img


def rgba(img, alpha=None):
    n = img.shape[0]
    a = np.ones(img.shape[:2]) if alpha is None else alpha
    return np.dstack([np.clip(img[..., :3], 0, 1), a])


# ---- metal ----

def plate(rng, color="#4c5256", rust=0.35, seams=True, bolt=5):
    img = shade(solid(color), (fbm(rng, 16, 3) - 0.5) * 0.28)
    img = shade(img, (fbm(rng, 2, 1, stretch=(1, 9)) - 0.5) * 0.09)
    img = rusted(img, rng, rust)
    if seams:
        img = groove(img, rows=(31,), cols=(31,))
        img = rivets(img, [(x, 2) for x in range(3, 31, bolt)] + [(x, 27) for x in range(3, 31, bolt)])
    return grain(grimy(img, rng, 0.35), rng, 0.045)


def corrugated(rng, color="#565d60", rust=0.35, period=8, vertical=True, joint=True):
    x = np.arange(N)
    wave = np.cos((x + 0.5) * 2 * math.pi / period)
    img = shade(solid(color), (fbm(rng, 14, 3) - 0.5) * 0.24)
    img = rusted(img, rng, rust)
    img = grimy(img, rng, 0.3)
    prof = 0.30 * wave + 0.16 * np.sin((x + 0.5) * 2 * math.pi / period)
    img = shade(img, np.broadcast_to(prof[None], (N, N)))
    if joint:
        img = groove(img, rows=(31,), depth=0.35, hi=0.10)
        img = rivets(img, [(int(p), 1) for p in range(period // 2, N, period)])
    img = grain(img, rng, 0.04)
    return img if vertical else img.transpose(1, 0, 2)


def container(rng, color, rust=0.3):
    """Trapezoid profile of a shipping container."""
    prof = np.array([0.10, 0.02, 0.0, -0.02, -0.34, -0.26, -0.24, 0.20] * 4)
    img = shade(solid(color), (fbm(rng, 16, 3) - 0.5) * 0.22)
    img = rusted(img, rng, rust)
    return grain(shade(grimy(img, rng, 0.35), np.broadcast_to(prof[None], (N, N))), rng, 0.04)


def hazard(rng, a="#a98219", b="#1a1918", wear=0.42, width=8):
    yy, xx = np.mgrid[0:N, 0:N]
    s = ((xx + yy) % (2 * width)) < width
    img = np.where(s[..., None], hexc(a), hexc(b)).copy()
    img = shade(img, (fbm(rng, 10, 3) - 0.5) * 0.35)
    img = lay(img, shade(solid("#565a5c"), (fbm(rng, 6, 2) - 0.5) * 0.3), ramp(fbm(rng, 6, 4), 1 - wear * 0.55, 1.05 - wear * 0.5))
    return grain(grimy(rusted(img, rng, wear * 0.7), rng, 0.45), rng, 0.05)


def tread(rng, color="#454a4d", rust=0.3):
    img = plate(rng, color, rust, seams=False)
    for y in range(0, N, 8):
        for x in range(0, N, 8):
            flip = (x // 8 + y // 8) % 2
            for i in range(5):
                px, py = x + 1 + i, y + (1 + i if flip else 5 - i) + 1
                img[py % N, px % N] = np.clip(img[py % N, px % N] * 1.42, 0, 1)
                img[(py + 1) % N, px % N] *= 0.66
    return img


# ---- masonry and ground ----

def concrete(rng, color="#6d6c66", cracks=0, stains=0.4, pits=14, seam=False):
    img = shade(solid(color), (fbm(rng, 18, 4) - 0.5) * 0.24)
    img = grain(img, rng, 0.05)
    for _ in range(pits):
        x, y = rng.integers(0, N, 2)
        img[y, x] *= 0.62
        img[(y + 1) % N, (x + 1) % N] = np.clip(img[(y + 1) % N, (x + 1) % N] * 1.12, 0, 1)
    img = grimy(img, rng, stains, "#26231f")
    if seam:
        img = groove(img, rows=(31,), cols=(31,), depth=0.38, hi=0.10)
    if cracks:
        img = cracked(img, crack_mask(rng, cracks, 28, 0.05, wander=0.38), 0.46)
    return img


def rebar(rng):
    img = concrete(rng, "#625f59", 1, 0.4)
    h = fbm(rng, 9, 3)
    hole = ramp(h, 0.52, 0.60)
    inner = shade(solid("#3a3733"), (fbm(rng, 4, 3) - 0.5) * 0.8)
    for c in (5, 16, 27):
        for r, axis in ((c, 0), (c, 1)):
            bar = np.zeros((N, N))
            (bar.__setitem__((slice(None), slice(r, r + 2)), 1) if axis == 0 else bar.__setitem__((slice(r, r + 2), slice(None)), 1))
            inner = lay(inner, grain(solid("#6b3e27"), rng, 0.25), bar)
            inner = shade(inner, -np.roll(bar, 2, 1 if axis == 0 else 0) * (1 - bar) * 0.4)
    img = lay(img, inner, hole)
    edge = np.clip(hole - np.roll(hole, (-1, -1), (0, 1)), 0, 1)
    return shade(img, edge * 0.35 - np.clip(np.roll(hole, (-1, -1), (0, 1)) - hole, 0, 1) * 0.3)


def asphalt(rng, cracks=2, patch=False, color="#37383a"):
    img = grain(shade(solid(color), (fbm(rng, 16, 3) - 0.5) * 0.24), rng, 0.13)
    stones = rng.random((N, N)) > 0.955
    img = lay(img, "#6a6964", stones * 0.7)
    if patch:
        img = lay(img, grain(solid("#2d2e30"), rng, 0.10), ramp(fbm(rng, 16, 3), 0.50, 0.72) * 0.7)
    if cracks:
        img = cracked(img, crack_mask(rng, cracks, 40, 0.12), 0.68)
    return img


def road_line(rng, color="#a59f8b", x0=12, x1=20, dash=False):
    img = asphalt(rng, 1)
    m = np.zeros((N, N))
    m[:, x0:x1] = 1
    if dash:
        m[24:] = 0
    m *= ramp(fbm(rng, 5, 4), 0.22, 0.42)
    return lay(img, shade(solid(color), (fbm(rng, 6, 2) - 0.5) * 0.35), m * 0.92)


def brick(rng, color="#573a30", mortar="#4d4a45", soot=0.45):
    img = grain(solid(mortar), rng, 0.12)
    hgt = 8
    for r in range(4):
        off = 0 if r % 2 else 8
        for c in range(2):
            t = shade(np.broadcast_to(hexc(color), (hgt - 2, 14, 3)).copy(), np.full((hgt - 2, 14), rng.uniform(-0.28, 0.22)))
            t = t * (1 + (rng.random((hgt - 2, 14)) - 0.5) * 0.22)[..., None]
            t[0] *= 1.18
            t[-1] *= 0.76
            t[:, -1] *= 0.82
            xs = (np.arange(14) + off + c * 16) % N
            if rng.random() < 0.12:
                t *= 0.5
            img[np.ix_(np.arange(r * hgt, r * hgt + hgt - 2), xs)] = t
    return grimy(img, rng, soot, "#15120f", 14)


def slabs(rng, color="#8b8d85", grout="#3b3a36", size=16, broken=0.0, stains=0.35):
    img = np.zeros((N, N, 3))
    for y in range(0, N, size):
        for x in range(0, N, size):
            t = np.broadcast_to(hexc(color), (size, size, 3)) * (1 + rng.uniform(-0.08, 0.06))
            t = t * (1 + (rng.random((size, size)) - 0.5) * 0.06)[..., None]
            t[0] *= 1.1
            t[:, 0] *= 1.06
            if rng.random() < broken:
                t = shade(np.broadcast_to(hexc("#57534b"), (size, size, 3)).copy(), (rng.random((size, size)) - 0.5) * 0.4)
            t[-1] = t[:, -1] = hexc(grout)
            img[y:y + size, x:x + size] = t
    if broken:
        img = cracked(img, crack_mask(rng, 2, 26), 0.6)
    return grimy(img, rng, stains, "#2b241a")


def planks(rng, color="#4a3b2c", width=8, wear=0.35, dark=0.3):
    img = np.zeros((N, N, 3))
    for i in range(0, N, width):
        g = fbm(rng, 3, 3, stretch=(6, 1))[:width]
        t = shade(np.broadcast_to(hexc(color), (width, N, 3)).copy(), (g - 0.5) * 0.45 + rng.uniform(-0.16, 0.14))
        t[0] *= 1.13
        t[-1] *= 0.42
        j = rng.integers(0, N)
        t[:, j] *= 0.5
        for o in (-2, 2):
            t[width // 2, (j + o) % N] = hexc("#2b2320")
        img[i:i + width] = t
    img = lay(img, "#77736a", ramp(fbm(rng, 9, 3), 1 - wear, 1.3 - wear) * 0.5)
    return grain(grimy(img, rng, dark), rng, 0.05)


def soil(rng, a="#4b4238", b="#302a24", stones="#6c675d", amount=0.05, scale=8):
    img = lay(solid(a), b, fbm(rng, scale, 4))
    img = grain(img, rng, 0.12)
    for _ in range(int(N * N * amount / 4)):
        x, y = rng.integers(0, N, 2)
        c = hexc(stones) * rng.uniform(0.65, 1.1)
        img[y, x] = c * 1.1
        img[y, (x + 1) % N] = c * 0.92
        img[(y + 1) % N, x] = c * 0.8
        img[(y + 1) % N, (x + 1) % N] *= 0.55
    return img


def gravel(rng, colors=("#6b6761", "#57524c", "#7a746b", "#4a4540"), cells=60, dark="#24211e"):
    """Packed stones: a periodic Voronoi with a lit side on each stone."""
    p = rng.random((cells, 2)) * N
    yy, xx = np.mgrid[0:N, 0:N]
    d = np.stack([np.hypot((xx - x + N / 2) % N - N / 2, (yy - y + N / 2) % N - N / 2) for x, y in p])
    o = np.argsort(d, 0)
    near, second = np.take_along_axis(d, o[:1], 0)[0], np.take_along_axis(d, o[1:2], 0)[0]
    pal = np.array([hexc(colors[rng.integers(len(colors))]) * rng.uniform(0.78, 1.16) for _ in range(cells)])
    img = pal[o[0]]
    dx = (xx - p[o[0], 0] + N / 2) % N - N / 2
    dy = (yy - p[o[0], 1] + N / 2) % N - N / 2
    img = shade(img, np.clip(-(dx + dy) * 0.075, -0.3, 0.3))
    return grain(lay(img, dark, 1 - ramp(second - near, 0.2, 1.1)), rng, 0.07)


def ash(rng, color="#4a4744"):
    img = shade(solid(color), (fbm(rng, 12, 4) - 0.5) * 0.3)
    img = lay(img, "#6d6a66", (rng.random((N, N)) > 0.93) * 0.55)
    return lay(img, "#211f1e", (rng.random((N, N)) > 0.95) * 0.7)


def plaster(rng, color="#74746a", under="#4b3a31"):
    img = shade(solid(color), (fbm(rng, 16, 3) - 0.5) * 0.16)
    img = grimy(img, rng, 0.45, "#3b3423")
    m = ramp(fbm(rng, 12, 4), 0.70, 0.73)
    img = lay(img, brick(rng, under, "#46423d", 0.2), m)
    e = np.clip(m - np.roll(m, (1, 1), (0, 1)), 0, 1)
    return grain(shade(img, -e * 0.5 + np.clip(np.roll(m, (1, 1), (0, 1)) - m, 0, 1) * 0.3), rng, 0.035)


# ---- infection and heat ----

def vein_lines(rng, scale=12, width=0.05, n=N, cover=0.6):
    """Branching lines along the middle of a noise field, with thickness that varies."""
    f, w = fbm(rng, scale, 3, n), fbm(rng, 10, 2, n)
    line = np.clip(1 - np.abs(f - 0.5) / (width * (0.4 + 1.2 * w)), 0, 1)
    return line * ramp(fbm(rng, 14, 2, n), 0.62 - cover * 0.6, 0.8 - cover * 0.6)


def flesh(rng, color="#3b3f2c"):
    h = fbm(rng, 7, 4)
    img = lay(solid(color), "#5b5a3a", h ** 2)
    img = lay(img, "#33191a", ramp(fbm(rng, 10, 3), 0.55, 0.9) * 0.8)
    img = relief(img, h, 2.4)
    v = vein_lines(rng, 12, 0.07, cover=0.75)
    return grain(lay(img, "#1c1d12", np.roll(v, (1, 1), (0, 1)) * 0.6), rng, 0.05), v


def slag(rng):
    img = gravel(rng, ("#2c2826", "#231f1e", "#38322f"), 26, "#120f0e")
    m = crack_mask(rng, 3, 34, 0.12)
    m = np.maximum(m, 0.45 * np.maximum(np.roll(m, 1, 0), np.roll(m, 1, 1)))
    return img, m
