"""Procedural surface painting. All functions work on float arrays in 0..1."""
import functools

import numpy as np


def hexc(c):
    if isinstance(c, str):
        c = c.lstrip("#")
        return np.array([int(c[i:i + 2], 16) / 255 for i in (0, 2, 4)])
    return np.asarray(c, float)


@functools.lru_cache(4096)
def _weights(n, s):
    """Smoothstep weights that spread a coarse grid of random values over n pixels."""
    k = int(np.ceil(n / s)) + 2
    t = np.arange(n) / s
    i = t.astype(int)
    f = t - i
    f = f * f * (3 - 2 * f)
    m = np.zeros((n, k))
    m[np.arange(n), i] = 1 - f
    m[np.arange(n), i + 1] = f
    return m


def noise(w, h, scale, rng, octaves=3):
    """Smooth value noise, 0..1. scale is the size of the largest features in pixels."""
    out, amp, total = 0.0, 1.0, 0.0
    for _ in range(octaves):
        s = float(max(scale, 1.0))
        wy, wx = _weights(h, s), _weights(w, s)
        out = out + (wy @ rng.random((wy.shape[1], wx.shape[1])) @ wx.T) * amp
        total += amp
        amp *= 0.5
        scale /= 2
    return out / total


def grain(w, h, rng, amount=0.05):
    return (rng.random((h, w)) - 0.5) * 2 * amount


def mix(a, b, t):
    t = np.asarray(t)
    return a * (1 - t[..., None]) + b * t[..., None]


def shade_edges(rgb, light=0.12, dark=0.18, face="north"):
    """Pixel-art bevel: lit top and left edge, dark bottom and right edge. Makes small cubes read clearly."""
    h, w = rgb.shape[:2]
    m = np.zeros((h, w))
    if h > 2:
        m[0] += light
        m[-1] -= dark
    if w > 2:
        m[:, 0] += light * 0.6
        m[:, -1] -= dark * 0.6
    if face == "down":
        m -= 0.12
    if face not in ("up", "down") and h > 6:
        m -= np.linspace(0, 0.10, h)[:, None]  # grime and shadow gather low
    return np.clip(rgb + m[..., None], 0, 1)


def rgba(rgb, a=1.0):
    return np.dstack([np.clip(rgb, 0, 1), np.full(rgb.shape[:2], a) if np.isscalar(a) else a])


class Mat:
    """Ready-made materials. Each call returns a painter. Combine them, or write your own function with the same signature."""

    @staticmethod
    def flat(color, noise_amount=0.05, edges=True):
        c = hexc(color)

        def paint(w, h, face, rng):
            v = c * (1 + (noise(w, h, 6, rng)[..., None] - 0.5) * noise_amount * 4) + grain(w, h, rng, noise_amount * 0.5)[..., None]
            return rgba(shade_edges(np.clip(v, 0, 1), face=face) if edges else v)
        return paint

    @staticmethod
    def steel(color="#6a6e73", rust=0.25, scratches=True, rivets=0):
        """Bare metal. rust 0..1; rivets: spacing in pixels along the border, 0 for none."""
        return Mat.painted(color, wear=rust * 1.6, under="#6b3d22", rivets=rivets, scratches=scratches)

    @staticmethod
    def painted(color, wear=0.35, under="#7a4526", rivets=0, scratches=True, stripe=None):
        """Painted metal with rust breaking through at edges and in patches, streaking downwards."""
        c, rust, deep = hexc(color), hexc(under), hexc(under) * 0.55

        def paint(w, h, face, rng):
            base = np.broadcast_to(c, (h, w, 3)) * (0.88 + 0.24 * noise(w, h, 10, rng)[..., None])
            if stripe:
                y0, y1, col = stripe
                base[int(y0 * h):max(int(y1 * h), int(y0 * h) + 1)] = hexc(col) * (0.9 + 0.2 * rng.random())
            n = noise(w, h, max(4, min(w, h) / 2), rng, 4)
            yy, xx = np.mgrid[0:h, 0:w]
            edge = np.minimum(np.minimum(xx, w - 1 - xx), np.minimum(yy, h - 1 - yy))
            m = n + 0.22 * np.exp(-edge / 1.6)
            if face not in ("up", "down"):  # rust runs down
                for _ in range(max(1, int(w * wear / 5))):
                    x, y = rng.integers(0, w), rng.integers(0, max(1, h // 2))
                    run = rng.integers(2, max(3, h // 2) + 1)
                    m[y:y + run, x] += np.linspace(0.28, 0, len(m[y:y + run, x]))
            t = 1 - 0.62 * wear
            r = np.clip((m - t) / 0.12, 0, 1)
            out = mix(base, rust * (0.8 + 0.4 * noise(w, h, 3, rng, 2)[..., None]), r)
            out = mix(out, np.broadcast_to(deep, out.shape), np.clip((m - t - 0.16) / 0.1, 0, 1) * 0.8)
            if scratches:
                for _ in range(int(w * h / 260)):
                    x, y, l = rng.integers(0, w), rng.integers(0, h), rng.integers(2, 6)
                    out[y, x:x + l] = np.clip(out[y, x:x + l] + 0.13, 0, 1)
            out = shade_edges(out + grain(w, h, rng, 0.018)[..., None], face=face)
            if rivets and w >= 6 and h >= 6:
                for x in range(2, w - 2, rivets):
                    for y in (2, h - 3):
                        out[y, x] = np.clip(out[y, x] + 0.2, 0, 1)
                        out[min(y + 1, h - 1), x] *= 0.55
                for y in range(2, h - 2, rivets):
                    for x in (2, w - 3):
                        out[y, x] = np.clip(out[y, x] + 0.2, 0, 1)
                        out[min(y + 1, h - 1), x] *= 0.55
            return rgba(out)
        return paint

    @staticmethod
    def hazard(a="#c79a1e", b="#1c1b1a", width=5, wear=0.4):
        base = Mat.painted("#808080", wear=wear)

        def paint(w, h, face, rng):
            p = base(w, h, face, rng)
            yy, xx = np.mgrid[0:h, 0:w]
            s = ((xx + yy) // width) % 2 == 0
            tint = np.where(s[..., None], hexc(a), hexc(b)) * 2
            gray = np.abs(p[..., 0] - p[..., 2]) < 0.05  # leave the rust alone
            p[..., :3] = np.where(gray[..., None], np.clip(p[..., :3] * tint, 0, 1), p[..., :3])
            return p
        return paint

    @staticmethod
    def grate(color="#4a4d50", step=3):
        base = Mat.painted(color, wear=0.35)

        def paint(w, h, face, rng):
            p = base(w, h, face, rng)
            yy, xx = np.mgrid[0:h, 0:w]
            p[(xx % step == 1) & (yy % step == 1), :3] *= 0.25
            return p
        return paint

    @staticmethod
    def vents(color="#54585c", step=3):
        base = Mat.painted(color, wear=0.3)

        def paint(w, h, face, rng):
            p = base(w, h, face, rng)
            if h > 4 and w > 4:
                for y in range(2, h - 2, step):
                    p[y, 2:w - 2, :3] *= 0.3
                    p[y + 1 if y + 1 < h else y, 2:w - 2, :3] *= 1.15
            return np.clip(p, 0, 1)
        return paint

    @staticmethod
    def glow(color, core=None, strength=1.0, border="#2a2a2a"):
        """A lamp, screen or vein that shines in the dark."""
        c, k = hexc(color), hexc(core or color)

        def paint(w, h, face, rng):
            yy, xx = np.mgrid[0:h, 0:w]
            d = np.hypot((xx - (w - 1) / 2) / max(w / 2, 1), (yy - (h - 1) / 2) / max(h / 2, 1))
            col = mix(np.broadcast_to(k, (h, w, 3)), np.broadcast_to(c, (h, w, 3)), np.clip(d, 0, 1))
            a = np.ones((h, w))
            if border and w > 4 and h > 4:
                a[[0, -1]] = 0
                a[:, [0, -1]] = 0
                col = np.where(a[..., None] > 0, col, hexc(border))
            return rgba(col), rgba(col, a * strength)
        return paint

    @staticmethod
    def glass(color="#8fa7a8", alpha=0.35, cracks=0):
        c = hexc(color)

        def paint(w, h, face, rng):
            yy, xx = np.mgrid[0:h, 0:w]
            v = np.broadcast_to(c, (h, w, 3)) * (0.9 + 0.2 * noise(w, h, 8, rng)[..., None])
            a = np.full((h, w), alpha) + 0.18 * (((xx + yy) % 11) < 2)
            for _ in range(cracks):
                x, y = rng.uniform(0, w), rng.uniform(0, h)
                ang = rng.uniform(0, 6.28)
                for _ in range(int(max(w, h))):
                    if 0 <= int(x) < w and 0 <= int(y) < h:
                        a[int(y), int(x)] = 0.9
                        v[int(y), int(x)] = 0.85
                    ang += rng.normal(0, 0.35)
                    x, y = x + np.cos(ang), y + np.sin(ang)
            return rgba(v, np.clip(a, 0, 1))
        return paint

    @staticmethod
    def cloth(color, dirt=0.4, weave=True):
        c = hexc(color)

        def paint(w, h, face, rng):
            v = np.broadcast_to(c, (h, w, 3)) * (0.82 + 0.36 * noise(w, h, 7, rng)[..., None])
            if weave:
                yy, xx = np.mgrid[0:h, 0:w]
                v = v * (1 + 0.05 * (((xx + yy) % 2) * 2 - 1))[..., None]
            v = mix(v, np.broadcast_to(hexc("#2c2118"), v.shape), np.clip(noise(w, h, 9, rng) * 2 - 1.35 + dirt, 0, 0.75) * dirt * 1.4)
            return rgba(shade_edges(v, 0.06, 0.14, face))
        return paint

    @staticmethod
    def flesh(color="#7f8a6b", wounds=0.3, veins=None, vein_amount=0.25):
        """Infected skin. veins: glow colour of infection lines, or None."""
        c = hexc(color)

        def paint(w, h, face, rng):
            n = noise(w, h, 6, rng, 4)
            v = np.broadcast_to(c, (h, w, 3)) * (0.7 + 0.6 * n[..., None])
            v = mix(v, np.broadcast_to(hexc("#4a1713"), v.shape), np.clip((noise(w, h, 7, rng) - 1 + 0.55 * wounds) / 0.08, 0, 0.9))
            v = shade_edges(v, 0.05, 0.16, face)
            if veins is None:
                return rgba(v)
            r = np.abs(noise(w, h, max(6, min(w, h) / 1.5), rng, 3) - 0.5)
            line = np.clip(1 - r / (0.02 + 0.05 * vein_amount), 0, 1) * (noise(w, h, 12, rng) > 0.62 - 0.45 * vein_amount)
            g = hexc(veins)
            return rgba(mix(v, np.broadcast_to(g, v.shape), line)), rgba(np.broadcast_to(g, v.shape).copy(), line)
        return paint

    @staticmethod
    def wood(color="#6b5138", planks=4, wear=0.4):
        c = hexc(color)

        def paint(w, h, face, rng):
            g = noise(w, h, 3, rng, 2)
            streak = np.repeat(noise(1, h, 2, rng, 2), w, 1)
            v = np.broadcast_to(c, (h, w, 3)) * (0.72 + 0.3 * streak + 0.26 * g)[..., None]
            for y in range(planks, h, planks):
                v[y] *= 0.5
            v = mix(v, np.broadcast_to(hexc("#8a8478"), v.shape), np.clip(noise(w, h, 8, rng) - 1 + wear, 0, 0.5))
            return rgba(shade_edges(v, 0.05, 0.12, face))
        return paint
