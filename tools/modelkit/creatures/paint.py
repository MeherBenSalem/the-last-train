"""Painters shared by the infected family: sick flesh with glowing veins, torn cloth that really has holes, bone, faces."""
import os
import sys

import numpy as np

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
from kit import grain, hexc, mix, noise, shade_edges  # noqa: E402

GLOW = "#8dff4a"
GLOW_DEEP = "#3f9a26"
SKIN = {"pale": "#8b9078", "grey": "#74796c", "dark": "#5d5a4b", "wax": "#a29c84"}


def rgba(rgb, a=1.0):
    h, w = rgb.shape[:2]
    return np.dstack([np.clip(rgb, 0, 1), np.full((h, w), a) if np.isscalar(a) else a])


def fill(w, h, color):
    return np.broadcast_to(hexc(color), (h, w, 3)).copy()


def branch(w, h, rng, count, length, wander=0.5):
    """Thin branching lines, as veins or cracks. Returns strength 0..1."""
    m = np.zeros((h, w))
    todo = []
    for _ in range(count):
        edge = rng.integers(0, 4)
        x, y = [(rng.uniform(0, w), 0), (rng.uniform(0, w), h - 1), (0, rng.uniform(0, h)), (w - 1, rng.uniform(0, h))][edge]
        todo.append((x, y, np.arctan2(h / 2 - y, w / 2 - x) + rng.normal(0, 0.5), length, 1.0))
    while todo:
        x, y, a, left, s = todo.pop()
        while left > 0:
            if not (0 <= int(x) < w and 0 <= int(y) < h):
                break
            m[int(y), int(x)] = max(m[int(y), int(x)], s)
            a += rng.normal(0, wander)
            x, y, left = x + np.cos(a), y + np.sin(a), left - 1
            s *= 0.965
            if left > 3 and rng.random() < 0.10:
                todo.append((x, y, a + rng.choice([-1, 1]) * rng.uniform(0.6, 1.2), left * 0.6, s * 0.75))
    return m


def spread(m, amount=0.4):
    """Soft halo around bright pixels."""
    p = np.pad(m, 1)
    near = np.maximum.reduce([p[:-2, 1:-1], p[2:, 1:-1], p[1:-1, :-2], p[1:-1, 2:]])
    return np.maximum(m, near * amount)


def flesh(color=SKIN["pale"], veins=0.4, wounds=0.3, glow=GLOW, ribs=0, wet=0.0):
    """Skin gone bad. veins 0..1: how much infection shows. ribs: number of rib shadows across the face."""
    c = hexc(color)

    def paint(w, h, face, rng):
        n = noise(w, h, 7, rng, 4)
        v = c * (0.62 + 0.72 * n[..., None])
        bruise = np.clip(noise(w, h, 9, rng) * 2.2 - 1.15, 0, 1)
        v = mix(v, fill(w, h, "#4b4a56"), bruise * 0.55)
        v = mix(v, fill(w, h, "#69723f"), np.clip(noise(w, h, 6, rng) * 2 - 1.15, 0, 1) * 0.6)
        if ribs and h > 4:
            for i in range(ribs):
                y = int((i + 0.6) * h / ribs)
                bend = (np.abs(np.arange(w) - w / 2) / max(w / 2, 1) * 1.4).astype(int)
                for x in range(w):
                    yy = min(h - 1, y + bend[x])
                    v[yy, x] *= 0.55
                    v[max(0, yy - 1), x] = np.clip(v[max(0, yy - 1), x] * 1.22, 0, 1)
        sore = np.clip((noise(w, h, 5, rng) - 1 + 0.52 * wounds) / 0.07, 0, 1)
        v = mix(v, fill(w, h, "#3d100e") * (0.7 + 0.7 * noise(w, h, 2, rng, 1)[..., None]), sore * 0.95)
        rim = np.clip((noise(w, h, 5, rng) - 1 + 0.56 * wounds) / 0.07, 0, 1) * (1 - sore)
        v = mix(v, fill(w, h, "#7a3a30"), rim * 0.35)
        if wet:
            shine = np.clip(noise(w, h, 3, rng, 2) * 2 - 1.3, 0, 1)
            v = np.clip(v + shine[..., None] * wet, 0, 1)
        v = shade_edges(v + grain(w, h, rng, 0.02)[..., None], 0.05, 0.17, face)
        count = rng.binomial(max(1, int(w * h / 110) + 1), min(1, veins))
        if not count or w < 4 or h < 4:
            return rgba(v)
        m = branch(w, h, rng, count, int((w + h) * 0.55), 0.34)
        pulse = np.clip(noise(w, h, 5, rng, 2) * 2.4 - 0.75, 0, 1)  # light gathers in places, the rest of the vein is only dark green
        heat = np.where(m > 0, np.clip(m * (0.18 + 0.95 * pulse), 0, 1), 0)
        g, deep = hexc(glow), hexc(GLOW_DEEP)
        v = mix(v, fill(w, h, "#1f2d16"), spread(m, 0.6) * 0.6)
        line = (deep * 0.55)[None, None] * (1 - heat[..., None]) + g[None, None] * heat[..., None]
        v = np.where((m > 0)[..., None], line, v)
        halo = spread(heat, 0.3)
        return rgba(v), rgba(np.where((m > 0)[..., None], line, deep[None, None]), np.where(m > 0, 0.25 + 0.75 * heat, halo * 0.5))
    return paint


def growth(glow=GLOW, base="#4c5a2c", heat=0.55):
    """Swollen infection: dark hide with light breaking through the cracks."""
    def paint(w, h, face, rng):
        v = hexc(base) * (0.45 + 0.9 * noise(w, h, 5, rng, 3)[..., None])
        r = np.abs(noise(w, h, max(3, min(w, h) / 1.8), rng, 2) - 0.5)
        m = np.clip(1 - r / (0.03 + 0.10 * heat), 0, 1)
        core = m > 0.35
        g = hexc(glow)
        v = shade_edges(v, 0.08, 0.2, face)
        v = mix(v, np.broadcast_to(g, v.shape), m)
        v[m > 0.85] = mix(np.broadcast_to(g, v.shape), fill(w, h, "#e9ffc4"), np.full((h, w), 0.6))[m > 0.85]
        return rgba(v), rgba(v.copy(), np.where(core, 0.35 + 0.65 * m, 0))
    return paint


def bone(color="#b8ac8c", blood=0.4):
    c = hexc(color)

    def paint(w, h, face, rng):
        v = c * (0.7 + 0.5 * noise(w, h, 4, rng, 3)[..., None])
        v = mix(v, fill(w, h, "#4a1a14"), np.clip(noise(w, h, 5, rng) * 2 - 1.5 + blood, 0, 0.85))
        return rgba(shade_edges(v, 0.1, 0.25, face))
    return paint


def cloth(color, tears=0.35, hem=0.0, dirt=0.5, blood=0.25, seams=(), stripes=(), weave=True, top=0.0, pockets=()):
    """Clothing with real holes (alpha 0), meant for a slightly larger cube over flesh.

    hem / top: how ragged the lower / upper border is, 0..1 of the height. seams: x positions 0..1. stripes: (y0, y1, colour, glow 0..1)
    in 0..1 of the height, such as reflective bands. pockets: (x0, y0, x1, y1) in 0..1, drawn on north and south faces."""
    c = hexc(color)

    def paint(w, h, face, rng):
        fold = noise(w, h, 5, rng, 3) * 0.6 + np.repeat(noise(w, 1, 4, rng, 2), h, 0) * 0.4
        v = c * (0.58 + 0.78 * fold[..., None])
        if weave:
            yy, xx = np.mgrid[0:h, 0:w]
            v = v * (1 + 0.045 * (((xx + yy) % 2) * 2 - 1))[..., None]
        flat = face in ("up", "down")
        for y0, y1, col, _ in stripes:
            if not flat:
                a, b = int(y0 * h), max(int(y0 * h) + 1, int(round(y1 * h)))
                v[a:b] = hexc(col) * (0.72 + 0.45 * noise(w, h, 4, rng, 2)[a:b, :, None])
        if not flat:
            for sx in seams:
                x = min(w - 1, int(sx * w))
                v[:, x] *= 0.62
                if x + 1 < w:
                    v[:, x + 1] = np.clip(v[:, x + 1] * 1.14, 0, 1)
            if face in ("north", "south"):
                for x0, y0, x1, y1 in pockets:
                    a, b, l, r = int(y0 * h), int(y1 * h), int(x0 * w), int(x1 * w)
                    v[a:b, l:r] *= 1.08
                    v[a, l:r] *= 0.6
                    v[min(b, h - 1), l:r] *= 0.6
                    v[a:b, l] *= 0.7
                    v[a:b, min(r, w - 1)] *= 0.7
        low = np.linspace(0, 1, h)[:, None] if not flat else np.full((h, 1), 0.3)
        v = mix(v, fill(w, h, "#241b12"), np.clip(noise(w, h, 8, rng) * 1.8 - 1.25 + dirt * (0.55 + 0.6 * low), 0, 0.8))
        v = mix(v, fill(w, h, "#380d0b"), np.clip((noise(w, h, 7, rng) - 1 + 0.5 * blood) / 0.06, 0, 0.88))
        v = shade_edges(v, 0.05, 0.15, face)
        a = np.ones((h, w))
        if tears and w > 3 and h > 3:
            n = noise(w, h, 5.5, rng, 3)
            t = 0.80 - 0.30 * tears
            a[n > t] = 0
            v[(n > t - 0.05) & (n <= t)] *= 0.5  # frayed, shadowed rim
        if hem and not flat:
            cut = (h * hem * noise(w, 1, 2.6, rng, 2)[0] * 1.5).astype(int)
            for x in range(w):
                if cut[x]:
                    a[h - min(cut[x], h - 1):, x] = 0
        if hem and face == "down":
            a[:] = 0
        if top and not flat:
            cut = (h * top * noise(w, 1, 2.6, rng, 2)[0] * 1.5).astype(int)
            for x in range(w):
                a[:min(cut[x], h - 1), x] = 0
        out = rgba(v, a)
        glow = np.zeros((h, w))
        for y0, y1, _, g in stripes:
            if g and not flat:
                glow[int(y0 * h):max(int(y0 * h) + 1, int(round(y1 * h)))] = g
        return (out, rgba(v.copy(), glow * a)) if glow.any() else out
    return paint


def hair(color="#2a221b", length=1.0, gaps=0.3):
    """Matted strands that end raggedly."""
    c = hexc(color)

    def paint(w, h, face, rng):
        strand = np.repeat(noise(w, 1, 1.6, rng, 2), h, 0)
        v = c * (0.5 + 1.1 * strand[..., None]) * (0.85 + 0.3 * noise(w, h, 4, rng)[..., None])
        a = np.ones((h, w))
        if face not in ("up", "down"):
            end = h * (length - 0.55 * noise(w, 1, 1.8, rng, 2)[0] * gaps * 2)
            for x in range(w):
                a[min(h, max(1, int(end[x]))):, x] = 0
        else:
            a[noise(w, h, 3, rng, 2) > 1 - gaps * 0.7] = 0
        return rgba(shade_edges(v, 0.04, 0.1, face), a)
    return paint


def rubber(color="#23262a", shine=0.12):
    c = hexc(color)

    def paint(w, h, face, rng):
        v = c * (0.75 + 0.45 * noise(w, h, 6, rng, 3)[..., None])
        v = mix(v, fill(w, h, "#4a3b28"), np.clip(noise(w, h, 7, rng) * 2 - 1.25, 0, 0.6))
        return rgba(shade_edges(v, shine, 0.16, face))
    return paint


def solid_glow(color=GLOW, core="#f0ffd0", strength=1.0):
    def paint(w, h, face, rng):
        yy, xx = np.mgrid[0:h, 0:w]
        d = np.hypot((xx - (w - 1) / 2) / max(w / 2, 1), (yy - (h - 1) / 2) / max(h / 2, 1))
        v = mix(fill(w, h, core), fill(w, h, color), np.clip(d * 1.1, 0, 1))
        return rgba(v), rgba(v.copy(), strength)
    return paint


def on_face(base, face_name, draw):
    """Paints ``base`` everywhere and lets draw(rgb, glow, w, h, rng) add detail to one face. glow is (H, W, 4), edited in place."""
    def paint(w, h, face, rng):
        out = base(w, h, face, rng)
        img, g = out if isinstance(out, tuple) else (out, None)
        if face != face_name:
            return out
        g = np.zeros((h, w, 4)) if g is None else g
        draw(img, g, w, h, rng)
        return img, g
    return paint


def dot(img, g, x, y, w, h, color, glow=0.0):
    """A small rectangle in pixels, clipped to the face."""
    x0, y0, x1, y1 = max(0, x), max(0, y), min(img.shape[1], x + w), min(img.shape[0], y + h)
    if x0 >= x1 or y0 >= y1:
        return
    img[y0:y1, x0:x1, :3] = hexc(color)
    img[y0:y1, x0:x1, 3] = 1
    g[y0:y1, x0:x1, :3] = hexc(color)
    g[y0:y1, x0:x1, 3] = glow
