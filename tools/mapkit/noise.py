"""Noise that depends only on the place and a seed, never on the order or the size of the build."""
import numpy as np

_r = np.random.default_rng(20261225)
_G = np.stack([np.cos(a := _r.uniform(0, 2 * np.pi, (256, 256))), np.sin(a)], -1).astype(np.float32)
_V = _r.uniform(-1, 1, (64, 64, 64)).astype(np.float32).ravel()


def _u32(v):
    return np.asarray(v).astype(np.int64).astype(np.uint32)


def rnd(x, y, z, seed=0):
    """White noise 0..1 per block."""
    with np.errstate(over="ignore"):
        h = _u32(x) * np.uint32(0x9E3779B1) ^ _u32(y) * np.uint32(0x85EBCA77) ^ _u32(z) * np.uint32(0xC2B2AE3D) ^ np.uint32((seed * 0x27D4EB2F + 0x165667B1) & 0xFFFFFFFF)
        h = (h ^ (h >> np.uint32(15))) * np.uint32(0x2C1B3C6D)
        h = (h ^ (h >> np.uint32(12))) * np.uint32(0x297A2D39)
        return (h ^ (h >> np.uint32(15))).astype(np.float64) * (1 / 4294967296.0)


def noise2(x, z, scale, seed=0):
    """Smooth gradient noise, about -1..1, with hills about `scale` blocks apart."""
    a = seed * 2.399963
    c, s = np.cos(a) / scale, np.sin(a) / scale
    x, z = np.asarray(x, np.float64), np.asarray(z, np.float64)
    u, v = x * c - z * s + seed * 17.13, x * s + z * c - seed * 9.71
    iu, iv = np.floor(u), np.floor(v)
    fu, fv = (u - iu).astype(np.float32), (v - iv).astype(np.float32)
    iu, iv = iu.astype(np.int64) & 255, iv.astype(np.int64) & 255
    ju, jv = iu + 1 & 255, iv + 1 & 255
    wu, wv = fu * fu * fu * (fu * (fu * 6 - 15) + 10), fv * fv * fv * (fv * (fv * 6 - 15) + 10)

    def g(i, j, du, dv):
        k = _G[i, j]
        return k[..., 0] * du + k[..., 1] * dv
    a0 = g(iu, iv, fu, fv)
    a0 = a0 + (g(ju, iv, fu - 1, fv) - a0) * wu
    a1 = g(iu, jv, fu, fv - 1)
    a1 = a1 + (g(ju, jv, fu - 1, fv - 1) - a1) * wu
    return (a0 + (a1 - a0) * wv) * 1.6


def fbm(x, z, scale, octaves=4, seed=0, gain=0.5, ridge=False):
    """Layered noise, about -1..1. ridge=True gives sharp crests."""
    total, amp, out = 0.0, 1.0, 0.0
    for o in range(octaves):
        n = noise2(x, z, scale / 2 ** o, seed + o * 31)
        if ridge:
            n = 1 - 2 * np.abs(n)
        out = out + n * amp
        total += amp
        amp *= gain
    return out / total


def noise3(x, y, z, scale, seed=0):
    """Smooth value noise in space, -1..1."""
    x, y, z = np.broadcast_arrays(np.asarray(x, np.float32), np.asarray(y, np.float32), np.asarray(z, np.float32))
    u, v, w = x / scale + seed * 7.31, y / scale + seed * 3.77, z / scale - seed * 5.19
    iu, iv, iw = np.floor(u), np.floor(v), np.floor(w)
    fu, fv, fw = u - iu, v - iv, w - iw
    fu, fv, fw = fu * fu * (3 - 2 * fu), fv * fv * (3 - 2 * fv), fw * fw * (3 - 2 * fw)
    iu, iv, iw = (iu.astype(np.int64) & 63) << 12, (iv.astype(np.int64) & 63) << 6, iw.astype(np.int64) & 63
    ju, jv, jw = iu + 4096 & 0x3FFFF, iv + 64 & 4095, iw + 1 & 63

    def lerp(a, b, t):
        return a + (b - a) * t
    return lerp(lerp(lerp(_V[iu | iv | iw], _V[ju | iv | iw], fu), lerp(_V[iu | jv | iw], _V[ju | jv | iw], fu), fv),
                lerp(lerp(_V[iu | iv | jw], _V[ju | iv | jw], fu), lerp(_V[iu | jv | jw], _V[ju | jv | jw], fu), fv), fw)


def cells(x, z, scale, seed=0):
    """Scattered points, one per cell: (distance to the nearest point in blocks, random number 0..1 of that point)."""
    x, z = np.asarray(x, np.float64) / scale, np.asarray(z, np.float64) / scale
    ix, iz = np.floor(x), np.floor(z)
    best, who = np.full(np.shape(x), 9.0), np.zeros(np.shape(x))
    for dx in (-1, 0, 1):
        for dz in (-1, 0, 1):
            cx, cz = ix + dx, iz + dz
            d = np.hypot(cx + rnd(cx, 1, cz, seed) - x, cz + rnd(cx, 2, cz, seed) - z)
            m = d < best
            best, who = np.where(m, d, best), np.where(m, rnd(cx, 3, cz, seed), who)
    return best * scale, who


def smooth(a, b, v):
    """0 below a, 1 above b, eased between."""
    t = np.clip((v - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)
