"""Draws every particle sprite of the effect system into one 1024x1024 atlas of 64-pixel cells, plus the noise used by the sky and mist.

    python tools/modelkit/fx/particles.py            # writes the textures, the sprite index and build/fx_preview.png
"""
import json
import os

import numpy as np
from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "../../.."))
TEX = f"{ROOT}/src/main/resources/assets/lasttrain/textures/fx"
DATA = f"{ROOT}/src/main/resources/data/lasttrain/lasttrain/environment"
N, SS, COLS = 64, 3, 16
S = N * SS
yy, xx = np.mgrid[0:S, 0:S]
X, Y = (xx + 0.5) / S * 2 - 1, 1 - (yy + 0.5) / S * 2     # Y points up
R = np.hypot(X, Y)
cells, index = [], {}


def rng(*k):
    return np.random.default_rng(abs(hash(tuple(k))) % 2**32 if not isinstance(k[0], int) else list(k))


def fbm(seed, size=S, base=4, octaves=4, gain=0.5):
    """Tileable value noise, 0..1."""
    r, out, amp, total = np.random.default_rng(seed), np.zeros((size, size)), 1.0, 0.0
    t = np.arange(size) / size
    for o in range(octaves):
        n = base * 2**o
        g = r.random((n, n))
        i = (t * n).astype(int)
        f = t * n - i
        f = f * f * (3 - 2 * f)
        a, b = g[i % n][:, i % n], g[i % n][:, (i + 1) % n]
        c, d = g[(i + 1) % n][:, i % n], g[(i + 1) % n][:, (i + 1) % n]
        out += amp * ((a * (1 - f) + b * f) * (1 - f)[:, None] + (c * (1 - f) + d * f) * f[:, None])
        total += amp
        amp *= gain
    out /= total
    return (out - out.min()) / (out.max() - out.min())


def smooth(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def ramp(v, stops):
    """Colour ramp; stops are (position, r, g, b)."""
    p = [s[0] for s in stops]
    return np.stack([np.interp(v, p, [s[c] for s in stops]) for c in (1, 2, 3)], -1)


def down(rgb, a, tones=0):
    """Supersampled colour and alpha to one straight-alpha 64-pixel cell with optional posterised tones."""
    w = a.reshape(N, SS, N, SS)
    am = w.mean((1, 3))
    c = (rgb * a[..., None]).reshape(N, SS, N, SS, 3).mean((1, 3)) / np.maximum(am, 1e-4)[..., None]
    if tones:  # posterise brightness only, so hues stay clean
        m = np.maximum(c.max(-1, keepdims=True), 1e-4)
        c = c / m * np.round(m * tones) / tones
        am = np.round(am * 12) / 12
    return np.dstack([np.clip(c, 0, 1), np.clip(am, 0, 1)])


def add(name, frames):
    index[name] = [len(cells), len(frames)]
    cells.extend(frames)


def grey(v):
    return np.repeat(np.clip(v, 0, 1)[..., None], 3, -1)


def billow(seed, t, balls=20, spread=0.50, rough=0.16):
    """Height field of a cauliflower cloud at age t (0..1): lumps swell and drift apart while noise eats them away."""
    r = np.random.default_rng(seed)
    ang, rad = r.uniform(0, 2 * np.pi, balls), spread * np.sqrt(r.random(balls))
    size = r.uniform(0.26, 0.50, balls) * (1 - rad * 0.45)
    grow = 0.80 + 0.26 * t
    n = fbm(seed + 1, base=4, octaves=5) - 0.5
    wx, wy = (fbm(seed + 2, base=3, octaves=3) - .5) * .34, (fbm(seed + 3, base=3, octaves=3) - .5) * .34
    x0, y0 = X * .80, Y * .80
    h = np.zeros((S, S))
    for a, d, s, z in zip(ang, rad, size, r.uniform(0, 0.22, balls)):
        cx, cy, q = np.cos(a) * d * grow, np.sin(a) * d * grow, s * grow
        dd = (x0 + wx - cx) ** 2 + (y0 + wy - cy) ** 2
        v = np.where(dd < q * q, np.sqrt(np.maximum(q * q - dd, 0)) + z * smooth(q, 0, np.sqrt(dd)), 0)
        h = np.log(np.exp(9 * h) + np.exp(9 * v) - 1) / 9     # soft maximum keeps the lumps joined
    return h * (1 + n * rough * 4), h > 0.01, n


def cloud(seed, t, contrast=0.40, floor=0.40, light=(-0.45, 0.75, 0.5), rough=0.16, tones=14, dense=4.2):
    h, body, n = billow(seed, t, rough=rough)
    gy, gx = np.gradient(h, 2 / S)
    norm = np.sqrt(gx * gx + gy * gy + 2.6)
    l = np.array(light) / np.linalg.norm(light)
    shade = (-gx * l[0] + gy * l[1] + 1.6 * l[2]) / norm
    v = floor + contrast * np.clip(shade, -0.3, 1) + 0.20 * np.clip(h, 0, 0.7) + n * .10
    eat = fbm(seed + 7, base=3, octaves=5)
    thick = np.clip(h * 1.15 - (.10 + t * .80) * (.25 + eat * .95), 0, 1)
    a = (1 - np.exp(-dense * (1 - .55 * t) * thick)) * smooth(1.0, 0.80, R)
    return down(grey(v), a, tones)


def fireball(seed, t):
    h, body, n = billow(seed, t, balls=20, rough=0.22)
    n2 = fbm(seed + 3, base=4, octaves=5)
    heat = np.clip(1.25 - 1.15 * t + (n2 - 0.5) * 1.5 + h * 0.35 - 0.25, 0, 1)
    rgb = ramp(heat, [(0, .05, .045, .04), (.22, .15, .07, .04), (.4, .55, .13, .03), (.6, .98, .42, .07), (.8, 1, .78, .28), (1, 1, .97, .8)])
    a = smooth(0, 0.22, h) * body * smooth(t * 1.05 - 0.38, t * 1.05 + .10, n2 * 0.7 + h * 0.6) * smooth(1, .82, R)
    return down(rgb, a, 14)


def flame(seed, k, frames):
    """One frame of a looping lick of fire; the noise scrolls exactly one period."""
    n = np.roll(fbm(seed, base=4, octaves=4), int(S * k / frames), 0)
    n2 = np.roll(fbm(seed + 1, base=3, octaves=3), int(S * 2 * k / frames), 0)
    u = (Y + 1) / 2
    sway = (n2 - 0.5) * 0.55 * u
    width = 0.62 * (1 - u) ** 0.75 * (0.35 + smooth(0, 0.18, u)) + 0.02
    core = 1 - np.abs(X + sway) / width
    v = core * 0.95 + (n - 0.55) * 1.25 * (0.35 + u) + 0.12
    v = np.where(u < 0.02, 0, v)
    rgb = ramp(np.clip(v, 0, 1), [(0, .5, .06, .01), (.3, .87, .24, .03), (.55, 1, .55, .09), (.8, 1, .85, .38), (1, 1, .98, .82)])
    return down(rgb, smooth(0.02, 0.2, v) * smooth(0, .06, u), 12)


def jet(k, frames):
    """Booster exhaust along +Y from the nozzle at the bottom: blue-white core with shock diamonds, orange sheath."""
    u = (Y + 1) / 2
    n = np.roll(fbm(51, base=4, octaves=4), int(S * k / frames), 0)
    flick = 1 + 0.06 * np.sin(k / frames * 2 * np.pi * 2)
    w = (0.17 + 0.32 * u) * (1 - smooth(0.62, 1.0, u) * 0.75)
    sheath = np.clip(1 - np.abs(X) / w + (n - 0.5) * (0.4 + u * 1.3), 0, 1) * (1 - smooth(0.55, 1, u + (n - 0.5) * 0.4))
    cw = 0.14 * (1 - smooth(0.1, 0.66 * flick, u)) + 0.001
    core = np.clip(1 - np.abs(X) / cw, 0, 1)
    dia = np.clip(1 - np.abs(((u * 7.0 * flick) % 1) - 0.5) * 2 - np.abs(X) * 7, 0, 1) * (1 - smooth(0.35, 0.72, u))
    rgb = ramp(np.clip(sheath, 0, 1), [(0, .75, .16, .03), (.4, 1, .43, .08), (1, 1, .74, .3)])
    m = np.clip(core * 1.3 + dia * 1.2, 0, 1)[..., None]
    rgb = rgb * (1 - m) + np.array([.72, .88, 1.0]) * m
    return down(rgb, np.clip(smooth(0.02, .35, sheath) * .9 + m[..., 0], 0, 1) * smooth(0, .015, u), 14)


def muzzle(seed, side):
    r = np.random.default_rng(seed)
    n = fbm(seed, base=6, octaves=3)
    if side:  # along +Y from the barrel
        u = (Y + 1) / 2
        w = 0.36 * np.sin(np.clip(u, 0, 1) ** 0.55 * np.pi) * (1 - .35 * u) + .02
        v = 1.15 - np.abs(X + (n - .5) * .3 * u) / w - u * .55 + (n - .5) * .9
    else:
        th = np.arctan2(Y, X)
        reach = np.full((S, S), .34)
        for i in range(3 + seed % 3):  # a few uneven tongues of gas around a round core
            a = r.uniform(0, 6.28)
            d = np.abs((th - a + np.pi) % (2 * np.pi) - np.pi)
            reach = np.maximum(reach, .34 + r.uniform(.25, .62) * smooth(r.uniform(.35, .6), 0, d))
        v = 1.10 - R / reach + (n - .5) * .8
    rgb = ramp(np.clip(v, 0, 1), [(0, .85, .22, .03), (.35, 1, .55, .12), (.7, 1, .87, .5), (1, 1, 1, .92)])
    return down(rgb, smooth(0, .22, v), 10)


def blob(seed, tones, spikes=0.35, r0=0.55):
    """Small irregular lump: ash, spores, chips."""
    n = fbm(seed, base=3, octaves=3)
    r = np.random.default_rng(seed)
    q = R / (r0 * (1 - spikes / 2 + spikes * n * 1.6)) * (1 + .3 * np.abs(np.cos(np.arctan2(Y, X) + r.uniform(0, 6))))
    a = smooth(1, .9, q)
    v = .55 + .45 * np.clip((Y - X * .5) * .8 + (n - .5) * 1.2, -1, 1)
    return down(ramp(np.clip(v, 0, 1), tones), a, 8)


def crown(k, frames):
    """Side view of a drop bursting: a ring of droplets thrown up and falling back."""
    t, out = (k + .5) / frames, np.zeros((S, S))
    r = np.random.default_rng(9)
    for i in range(13):
        a = np.pi * (i + .5) / 13
        v = r.uniform(.8, 1.25)
        px, py = np.cos(a) * t * v * .85, -0.92 + np.sin(a) * 1.9 * v * t - 2.0 * t * t
        size = .085 * (1 - .55 * t)
        out = np.maximum(out, smooth(size, size * .55, np.hypot(X - px, (Y - py) * .75)))
    base = smooth(.10, .02, np.abs(Y + .93)) * smooth(.15 + .7 * t, .05 + .5 * t, np.abs(X)) * (1 - t)
    return down(grey(.82 + .18 * Y), np.clip(out * (1 - t * .5) + base, 0, 1), 8)


def ripple(k, frames):
    t = (k + .6) / frames
    w = .11 * (1 - .5 * t)
    a = smooth(w, w * .3, np.abs(R - .88 * t)) + .5 * smooth(w, w * .3, np.abs(R - .5 * t)) * (t > .35)
    return down(grey(np.full((S, S), .95)), np.clip(a, 0, 1) * (1 - t) ** .7, 6)


def streak(power=1.6):
    a = np.clip(1 - np.abs(X) * 1.9, 0, 1) ** power * smooth(-1, -.2, Y) * smooth(1, .72, Y)
    return down(grey(np.ones((S, S))), a)


def dust_band(seed):
    """Tile for the shockwave ring: u runs around the ring, v from its inner to its outer edge."""
    n, m = fbm(seed, base=4, octaves=5), fbm(seed + 5, base=8, octaves=3)
    v = (Y + 1) / 2
    a = smooth(0, .55, v + (n - .5) * .5) * smooth(1, .8, v + (m - .5) * .35)
    return down(grey(.45 + .5 * n + .15 * v), np.clip(a * (.55 + .6 * n), 0, 1), 9)


def ichor(seed):
    n = fbm(seed, base=5, octaves=3)
    r = np.random.default_rng(seed)
    v = np.zeros((S, S))
    for _ in range(7):
        a, d, s = r.uniform(0, 6.28), r.uniform(0, .55), r.uniform(.1, .34)
        v = np.maximum(v, 1 - np.hypot(X - np.cos(a) * d, Y - np.sin(a) * d) / (s * (.6 + n)))
    rgb = ramp(np.clip(v + (n - .5) * .4, 0, 1), [(0, .10, .13, .04), (.45, .20, .27, .06), (1, .47, .60, .14)])
    return down(rgb, smooth(0, .14, v), 8)


def arc_node(seed):
    n = fbm(seed, base=5, octaves=3)
    v = 1 - R * 1.25 + (n - .5) * .5 + .35 * np.abs(np.cos(np.arctan2(Y, X) * 3 + seed)) ** 8
    return down(ramp(np.clip(v, 0, 1), [(0, .1, .42, .9), (.5, .5, .85, 1), (1, 1, 1, 1)]), smooth(.05, .7, v), 10)


def mist(seed):
    n = fbm(seed, base=3, octaves=5)
    a = smooth(1, .15, R) * (.25 + .95 * n) * smooth(1, .7, R)
    return down(grey(.72 + .28 * n), np.clip(a, 0, 1))


def main():
    for i in range(4):
        add(f"smoke{i}", [cloud(100 + i * 13, k / 7.5, .46, .34) for k in range(8)])
    for i in range(2):
        add(f"steam{i}", [cloud(300 + i * 13, k / 7.5, .24, .66, rough=.10, dense=3.0) for k in range(8)])
    for i in range(3):
        add(f"dust{i}", [cloud(400 + i * 13, k / 7.5, .32, .48, rough=.30, dense=3.4) for k in range(8)])
    for i in range(2):
        add(f"fireball{i}", [fireball(500 + i * 13, k / 7.5) for k in range(8)])
    for i in range(2):
        add(f"flame{i}", [flame(600 + i * 13, k, 16) for k in range(16)])
    add("jet", [jet(k, 8) for k in range(8)])
    add("muzzle_front", [muzzle(700 + k, False) for k in range(4)])
    add("muzzle_side", [muzzle(720 + k, True) for k in range(4)])
    add("ash", [blob(730 + k, [(0, .30, .29, .28), (1, .72, .70, .67)], .7) for k in range(4)])
    add("spore", [blob(740 + k, [(0, .28, .38, .08), (.6, .62, .80, .20), (1, .90, 1, .55)], .3, .5) for k in range(3)])
    add("chip", [blob(750 + k, [(0, .25, .24, .23), (1, .80, .77, .72)], .5) for k in range(3)])
    add("ichor", [ichor(760 + k) for k in range(4)])
    add("crown", [crown(k, 6) for k in range(6)])
    add("ripple", [ripple(k, 6) for k in range(6)])
    add("streak", [streak()])
    add("arc", [arc_node(780 + k) for k in range(3)])
    add("band", [dust_band(790 + k) for k in range(2)])
    add("glow", [down(grey(np.ones((S, S))), np.clip(1 - R, 0, 1) ** 2.4)])
    add("beam", [down(grey(np.ones((S, S))), np.clip(1 - np.abs(X), 0, 1) ** 1.7 * ((1 - Y) / 2) ** 1.5)])
    add("mist", [mist(800 + k) for k in range(4)])
    assert len(cells) <= COLS * COLS, len(cells)
    os.makedirs(TEX, exist_ok=True)
    os.makedirs(DATA, exist_ok=True)
    atlas = np.zeros((COLS * N, COLS * N, 4))
    for i, c in enumerate(cells):
        # Transparent pixels carry the nearest colour so that filtering never shows dark fringes.
        c = c.copy()
        if (c[..., 3] > 0).any():
            c[c[..., 3] == 0, :3] = c[c[..., 3] > 0][:, :3].mean(0)
        atlas[i // COLS * N:(i // COLS + 1) * N, i % COLS * N:(i % COLS + 1) * N] = c
    Image.fromarray((atlas * 255 + .5).astype(np.uint8)).save(f"{TEX}/particles.png")
    noise = np.dstack([fbm(k, 256, 4, 6) for k in (11, 12, 13)])
    Image.fromarray((noise * 255).astype(np.uint8)).save(f"{TEX}/noise.png")
    json.dump(dict(columns=COLS, sprites=index), open(f"{DATA}/sprites.json", "w"), indent=1)
    os.makedirs(f"{ROOT}/build", exist_ok=True)
    bg = np.full((COLS * N, COLS * N, 3), .22)
    bg[:, ::N] = bg[::N] = .3
    a = atlas[..., 3:]
    Image.fromarray(((bg * (1 - a) + atlas[..., :3] * a) * 255).astype(np.uint8)).save(f"{ROOT}/build/fx_preview.png")
    print(len(cells), "cells", index)


if __name__ == "__main__":
    main()
