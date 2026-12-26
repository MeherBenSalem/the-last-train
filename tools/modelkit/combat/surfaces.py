"""Surfaces for weapons and tools: smaller and cleaner than the train's, with bright wear on the edges instead of rust."""
import os
import sys

import numpy as np

sys.path.insert(0, os.path.join(os.path.dirname(__file__), ".."))
from kit import grain, hexc, mix, noise  # noqa: E402


def _out(v, a=1.0):
    return np.dstack([np.clip(v, 0, 1), np.full(v.shape[:2], a)])


def gun(color="#2a2c2f", edge="#8d9297", wear=0.35, lines=(), band=0.10):
    """Blued or parkerised steel and polymer. lines: grooves as (axis, position 0..1, width px); axis "x" is a vertical groove."""
    c, e = hexc(color), hexc(edge)

    def paint(w, h, face, rng):
        v = np.broadcast_to(c, (h, w, 3)) * (0.9 + 0.2 * noise(w, h, 7, rng)[..., None])
        yy, xx = np.mgrid[0:h, 0:w]
        if face not in ("up", "down"):
            v = v * (1 + band - 2 * band * yy / max(h - 1, 1))[..., None]
        d = np.minimum(np.minimum(xx, w - 1 - xx), np.minimum(yy, h - 1 - yy))
        rub = noise(w, h, 5, rng, 3)
        t = np.clip((rub - (1 - wear)) * 4, 0, 1) * (d == 0) * 0.75
        v = mix(v, np.broadcast_to(e, v.shape), t)
        if h > 2 and face != "down":
            v[0] = v[0] * 1.22 + 0.015
        if h > 3:
            v[-1] *= 0.72
        for axis, at, width in lines:
            k = int(at * ((w if axis == "x" else h) - 1))
            if axis == "x":
                v[:, k:k + width] *= 0.45
                v[:, k + width:k + width + 1] *= 1.25
            else:
                v[k:k + width] *= 0.45
                v[k + width:k + width + 1] *= 1.25
        return _out(v + grain(w, h, rng, 0.012)[..., None])
    return paint


def grooves(color="#2a2c2f", step=2, axis="x", depth=0.5):
    """Serrations and grip ribs."""
    base = gun(color, wear=0.2)

    def paint(w, h, face, rng):
        p = base(w, h, face, rng)
        yy, xx = np.mgrid[0:h, 0:w]
        k = xx if axis == "x" else yy
        p[..., :3] *= np.where(k % step == 0, depth, 1.12)[..., None]
        return np.clip(p, 0, 1)
    return paint


def vents(color="#3b3a33", step=4):
    """Handguard slots."""
    base = gun(color, wear=0.3)

    def paint(w, h, face, rng):
        p = base(w, h, face, rng)
        for x in range(2, w - 3, step + 2):
            p[2:h - 2, x:x + step - 1, :3] *= 0.3
            p[h - 2, x:x + step - 1, :3] *= 1.4
        return np.clip(p, 0, 1)
    return paint


def checker(color="#1d1e20", light=1.5):
    """Checkered grip panels."""
    base = gun(color, wear=0.1)

    def paint(w, h, face, rng):
        p = base(w, h, face, rng)
        yy, xx = np.mgrid[0:h, 0:w]
        p[..., :3] *= np.where((xx + yy) % 2 == 0, light, 0.8)[..., None]
        return np.clip(p, 0, 1)
    return paint


def walnut(color="#5d3a21", dark="#2f1b0f", along="x"):
    """Oiled wood with long grain and pale scratches."""
    c, k = hexc(color), hexc(dark)

    def paint(w, h, face, rng):
        n = noise(w, max(h, 1), 9, rng, 2)
        yy, xx = np.mgrid[0:h, 0:w]
        phase = (yy if along == "x" else xx) * 1.35 + n * 5
        g = 0.5 + 0.5 * np.sin(phase)
        v = mix(np.broadcast_to(c, (h, w, 3)) * (0.85 + 0.3 * noise(w, h, 5, rng)[..., None]), np.broadcast_to(k, (h, w, 3)), g * 0.45)
        for _ in range(max(1, w * h // 160)):
            x, y = rng.integers(0, w), rng.integers(0, h)
            v[y, x:x + rng.integers(1, 5)] *= 1.35
        if h > 2 and face != "down":
            v[0] = v[0] * 1.2 + 0.02
            v[-1] *= 0.7
        return _out(v)
    return paint


def brass(color="#b98a3c"):
    return gun(color, edge="#f0d28a", wear=0.5, band=0.2)


def bore():
    return lambda w, h, f, r: _out(np.zeros((h, w, 3)) + 0.02)


def lens(color="#e9f4ff", rim="#8fb4d8"):
    """A lamp's glass; it only shines while the item is on."""
    c, k = hexc(color), hexc(rim)

    def paint(w, h, face, rng):
        yy, xx = np.mgrid[0:h, 0:w]
        d = np.hypot(xx - (w - 1) / 2, yy - (h - 1) / 2) / max(w / 2, 1)
        off = mix(np.broadcast_to(k * 0.55, (h, w, 3)), np.broadcast_to(k * 0.25, (h, w, 3)), np.clip(d, 0, 1))
        on = mix(np.broadcast_to(c, (h, w, 3)), np.broadcast_to(k, (h, w, 3)), np.clip(d * 1.1 - 0.2, 0, 1))
        return _out(off), _out(on)
    return paint


def light(color, off=0.35):
    """A small lamp or dot that glows."""
    c = hexc(color)
    return lambda w, h, f, r: (_out(np.broadcast_to(c * off, (h, w, 3)).copy()), _out(np.broadcast_to(c, (h, w, 3)).copy()))


def cloth(color="#4a4f3c", dirt=0.35, stitch=False):
    c = hexc(color)

    def paint(w, h, face, rng):
        yy, xx = np.mgrid[0:h, 0:w]
        v = np.broadcast_to(c, (h, w, 3)) * (0.84 + 0.32 * noise(w, h, 6, rng)[..., None])
        v = v * (1 + 0.06 * (((xx + yy) % 2) * 2 - 1))[..., None]
        v = mix(v, np.broadcast_to(hexc("#231b13"), v.shape), np.clip(noise(w, h, 8, rng) * 2 - 1.3 + dirt, 0, 0.6) * dirt)
        if h > 2:
            v[0] *= 1.12
            v[-1] *= 0.72
        if w > 4:
            v[:, 0] *= 0.86
            v[:, -1] *= 0.86
        if stitch and w > 6 and h > 6:
            v[1, 1:-1:2] *= 1.5
            v[-2, 1:-1:2] *= 1.5
        return _out(v)
    return paint


def label(ground, ink, rows, wear=0.25, accent=None):
    """Stencilled blocks standing for print: rows of (y 0..1, x0, x1, height px)."""
    base = gun(ground, edge="#b9b4a5", wear=wear)
    i = hexc(ink)

    def paint(w, h, face, rng):
        p = base(w, h, face, rng)
        if face in ("up", "down"):
            return p
        for y, x0, x1, t in rows:
            yy = int(y * h)
            for x in range(int(x0 * w), int(x1 * w)):
                if rng.random() < 0.8:
                    p[yy:yy + t, x, :3] = p[yy:yy + t, x, :3] * 0.2 + i * 0.8
        if accent:
            y0, y1, col = accent
            a, b = int(y0 * h), max(int(y1 * h), int(y0 * h) + 1)
            p[a:b, :, :3] = p[a:b, :, :3] * 0.35 + hexc(col) * 0.65
        return np.clip(p, 0, 1)
    return paint


def cross(ground="#c9c4b4", ink="#a02a22"):
    """The red cross of a medical kit."""
    base = gun(ground, edge="#8a8474", wear=0.3)

    def paint(w, h, face, rng):
        p = base(w, h, face, rng)
        s = min(w, h) * 0.36
        yy, xx = np.mgrid[0:h, 0:w]
        dx, dy = np.abs(xx - (w - 1) / 2), np.abs(yy - (h - 1) / 2)
        k = ((dx <= s) & (dy <= s / 3)) | ((dy <= s) & (dx <= s / 3))
        p[k, :3] = hexc(ink) * (0.85 + 0.3 * rng.random((int(k.sum()), 1)))
        return p
    return paint
