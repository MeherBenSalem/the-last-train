"""Building blocks of flesh, bone and armour that both giants are made of."""
import math

import numpy as np

import materials as M
from sculpt import G, angles, basis

METAL = M.metal()
R = np.random.default_rng(7)


def reseed(n):
    """Every model starts from its own number, so a rebuild gives the same creature."""
    R.bit_generator.state = np.random.default_rng(n).bit_generator.state


def jit(a):
    return R.uniform(-a, a)


def v3(*a):
    return np.array(a[0] if len(a) == 1 else a, float)


def lerp(a, b, t):
    return np.asarray(a, float) * (1 - t) + np.asarray(b, float) * t


def muscle(b, a, c, profile, mat, front=(0, 0, -1), flat=1.0, wob=1.2, turn=9, d=None):
    """A limb or torso mass: overlapping slabs from a to c whose width follows profile."""
    n = len(profile) - 1
    for i in range(n):
        p, q = lerp(a, c, i / n), lerp(a, c, (i + 1) / n)
        w = (profile[i] + profile[i + 1]) / 2
        off = v3(jit(wob), 0, jit(wob))
        t = math.radians(jit(turn))
        f = np.asarray(front, float)
        f = v3(f[0] * math.cos(t) - f[2] * math.sin(t), f[1], f[0] * math.sin(t) + f[2] * math.cos(t))
        b.seg(p + off, q + off, w, w * flat, mat, f, d, over=1.6)


def limb(b, a, c, profile, mat, flat=1.0, wob=0.8, d=None):
    """A round limb: two masses turned an eighth against each other, so that its section has eight sides."""
    muscle(b, a, c, [w * 0.88 for w in profile], mat, (0, 0, -1), flat, wob, 5, d)
    muscle(b, a, c, [w * 0.80 for w in profile], mat, (0.72, 0, -1), 1.0, wob, 5, d)


def strands(b, a, c, ring, w, mat, n, bulge=1.0, spread=6.283, start=0.0, d=None):
    """Tendons wrapped round a limb, standing proud of it in the middle."""
    a, c = np.asarray(a, float), np.asarray(c, float)
    ax = (c - a) / np.linalg.norm(c - a)
    u = np.cross(ax, (0, 0, 1.0))
    u /= np.linalg.norm(u)
    k = np.cross(ax, u)
    for i in range(n):
        t = start + spread * i / n + jit(0.2)
        out = u * math.cos(t) + k * math.sin(t)
        lo, hi = 0.04 + R.random() * 0.14, 0.82 + R.random() * 0.16
        m = (lo + hi) / 2 + jit(0.1)
        r0, r1 = ring[0], ring[1]
        ww = w * R.uniform(0.7, 1.25)
        p0, p1, p2 = lerp(a, c, lo) + out * r0 * 0.80, lerp(a, c, m) + out * max(r0, r1) * bulge, lerp(a, c, hi) + out * r1 * 0.80
        b.seg(p0, p1, ww, ww, mat, out, d, over=0.9).seg(p1, p2, ww, ww, mat, out, d, over=0.9)


def plate(b, c, normal, up, size, mat, thick=4.0, chips=3, ridge=True, d=None):
    """An armoured growth: a domed shell of facets, thick in the middle, folded back at the rim, with a broken lower edge."""
    c, normal, up = np.asarray(c, float), np.asarray(normal, float), np.asarray(up, float)
    normal = normal / np.linalg.norm(normal)
    r = basis(up * G, normal * G)
    ax, ay = r[:, 0] * G, r[:, 1] * G
    normal = -r[:, 2] * G
    w, h = size

    def facet(x, y, z, sw, sh, st, tx, ty):
        """A slab at (x, y) on the shell, tilted tx about the up axis and ty about the side axis."""
        n = normal + ax * tx + ay * ty
        u = ay - normal * ty
        b.box(c + ax * x + ay * y + normal * z, (sw, sh, st), mat, angles(basis(u * G, n * G)), d)

    t = thick
    facet(0, h * 0.04, t * 0.55, w * 0.60, h * 0.62, t, 0, 0.0)
    for s in (1, -1):
        facet(s * w * 0.375, h * 0.03, 0, w * 0.36, h * 0.70, t, s * 0.62, 0)
    facet(0, h * 0.40, 0, w * 0.58, h * 0.30, t, 0, 0.62)
    facet(0, -h * 0.34, t * 0.1, w * 0.56, h * 0.36, t, 0, -0.40)
    for s in (1, -1):
        facet(s * w * 0.33, h * 0.35, -t * 0.45, w * 0.26, h * 0.24, t * 0.9, s * 0.6, 0.6)
    if ridge:
        facet(0, h * 0.12, t * 1.15, w * 0.20, h * 0.66, t * 0.8, 0, 0.06)
        facet(0, h * 0.02, t * 1.7, w * 0.10, h * 0.34, t * 0.7, 0, 0.10)
    for i in range(chips):
        x = (-0.5 + (i + 0.5) / chips) * w * 0.86
        l = h * R.uniform(0.20, 0.42)
        facet(x + jit(1), -h * 0.46 - l * 0.30, -t * 0.35, w / chips * R.uniform(0.45, 0.80), l, t * 0.75, x / w * 1.2 + jit(0.12), -0.45)


def spire(b, base, direction, bend, length, w, mat, segs=4, d=None, flat=0.85, knots=False):
    """A crooked horn: many short pieces, each a little thinner and turned a little further towards bend."""
    segs = max(segs + 1, int(length / 7) + 2)
    p, v, bend = np.asarray(base, float), np.asarray(direction, float), np.asarray(bend, float)
    v = v / np.linalg.norm(v)
    share = np.linspace(1.15, 0.85, segs)
    share = share / share.sum() * length
    for i in range(segs):
        q = p + v * share[i]
        ww = w * (0.10 + 0.90 * (1 - (i + 0.35) / segs) ** 0.85)
        t = math.radians(18 * i)
        b.seg(p, q, ww, ww * flat, mat, (math.sin(t) * 0.6 + 0.2, 0, -1), d, over=ww * 0.10 + 0.3)
        p = q - v * 0.2
        v = v + bend / segs
        v = v / np.linalg.norm(v)
    return p


def sac(b, c, r, mat, n=7, d=8, seed=0):
    """A cluster of swollen pustules around c."""
    q = np.random.default_rng(seed)
    b.box(c, (r * 1.5, r * 1.5, r * 1.5), mat, (45, 0, 35), d)
    b.box(c, (r * 1.62, r * 1.3, r * 1.3), mat, (0, 40, 10), d)
    b.box(c, (r * 1.25, r * 1.75, r * 1.25), mat, (20, 15, 0), d)
    for i in range(n):
        o = q.normal(size=3)
        o /= np.linalg.norm(o)
        s = r * q.uniform(0.42, 0.78)
        b.box(np.asarray(c) + o * r * q.uniform(0.72, 0.98), (s, s * q.uniform(0.8, 1.15), s), mat, tuple(q.uniform(-45, 45, 3)), d)


def rebar(b, base, direction, length, mat=METAL, w=1.4, kink=0.5):
    p, v = np.asarray(base, float), np.asarray(direction, float)
    for _ in range(3):
        v = v / np.linalg.norm(v)
        q = p + v * length / 3
        b.seg(p, q, w, w, mat, (0.3, 0, -1), 4, over=0.3)
        p, v = q, v + v3(jit(kink), jit(kink), jit(kink))


def grow(m, bones, about, k):
    """Scales whole bones about a point."""
    about = np.asarray(about, float)
    for n in bones:
        b = m.bones[n]
        b.pivot = tuple(about + (np.array(b.pivot) - about) * k)
        for c in b.cubes:
            c["c"], c["s"] = about + (c["c"] - about) * k, c["s"] * k
