"""Small helpers shared by the files of this zone."""
import numpy as np

from mapkit.noise import fbm, noise2, noise3, rnd, smooth  # noqa: F401


def along(s, *points):
    """A value that changes along the line: points (s, value), eased between them, constant outside."""
    s = np.asarray(s, float)
    p = np.array(points, float)
    out = np.full(s.shape, p[0, 1])
    for (a, va), (b, vb) in zip(p, p[1:]):
        out = np.where(s >= a, va + (vb - va) * smooth(a, b, s), out)
    return out


def between(s, a, b, soft=12.0):
    """1 from a to b, falling to 0 over `soft` blocks outside."""
    return smooth(a - soft, a, s) * (1 - smooth(b, b + soft, s))


def steps(d, height, first=0.0, tread=7.0, riser=4.0, count=3, bow=0.85):
    """A stepped cliff seen from its foot at d = first: `count` faces with ledges between them, together `height` high."""
    out = 0.0
    for i in range(count):
        a = first + i * (tread + riser)
        share = np.power(bow, i)
        out = out + share * smooth(a, a + riser, d)
    return out * height / sum(np.power(bow, i) for i in range(count))


# ---- materials ----

def rock(kind="brown"):
    """The rock layers of the ground as a material, so that things built onto a cliff continue its bands."""
    from mapkit.terrain import ROCKS, _strata
    row = _strata()[list(ROCKS).index(kind)]

    def mat(x, y, z):
        shift = (noise2(x, z, 46, 12) * 9 + noise2(x, z, 9, 13) * 1.6 + np.asarray(x) * 0.03).astype(np.int32) & 0xFFFF
        return row[np.asarray(y) + shift & 255]
    return mat


# ---- pieces used in several places ----

def puddles(b, s0, s1, side0, side1, share=0.2, scale=9, seed=3):
    """Rain water in flat hollows of the ground: one block deep, with a rim all round."""
    W = b.w
    c = W.columns(s0, s1, side0, side1)
    y = W.y_full[c]
    m = noise2(W.x[c], W.z[c], scale, seed) * 0.5 + 0.5 > 1 - share
    m &= W.vox[W.at(c, y)] == 0
    for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        j = W.col(W.x[c] + dx, W.z[c] + dz)
        m &= (j >= 0) & (W.y_full[np.maximum(j, 0)] >= y)
    m &= np.abs(W.side[c]) > 5.5
    W.put_col(c[m], y[m] - 1, "water")


def concrete_tower(b, s, side, h, size=5, look="-w", lit=True, seed=0, ruin=0.0, base="ground"):
    """A guard tower of concrete: slender shaft, wider cabin with a slit all round, a rail and a mast. Returns its frame; the cabin floor is at v = h."""
    f = b.frame(s, side, base)
    r = size / 2
    f.fill(-r - 1, r + 1, -r - 1, r + 1, -4, 2, CONCRETE)
    f.fill(-r, r, -r, r, -4, h, CONCRETE)
    for k in range(4, h - 2, 5):                                       # bands and slits
        f.fill(-r - 0.3, r + 0.3, -r - 0.3, r + 0.3, k, k + 1, "dark_concrete", only="air|concrete")
    f.fill(-r - 1, r + 1, -r - 1, r + 1, h - 1, h, "dark_concrete")
    q = r + 1
    f.fill(-q, q, -q, q, h, h + 4, CONCRETE, lambda u, w, v: (np.maximum(np.abs(u), np.abs(w)) > q - 1.3) & ((v < h + 1) | (v > h + 3) | (np.minimum(np.abs(u), np.abs(w)) > q - 1.5)))
    f.fill(-q - 1, q + 1, -q - 1, q + 1, h + 4, h + 5, "dark_concrete")
    f.line((0, 0, h + 5), (0, 0, h + 11), "pipe_thin")
    f.lamp(0, 0, h + 12, "warning_beacon_red", "floor", mode="on" if lit else "off")
    if lit:
        f.lamp(0, 0, h + 3, "emergency_lamp_flicker", "ceiling", mode="fault")
        f.scenery("searchlight", 0, 0, h + 6, look=look, sweep=50, pitch=18, length=70, angle=7, speed=0.5, color="#cfe0ff")
    if ruin:
        f.ruin(-q - 1, q + 1, -q - 1, q + 1, int(h * (1 - ruin)), h + 13, 0.55, scale=5, seed=seed, rubble=0.2, lean="+u")
    return f


CONCRETE = "dirty_concrete 5, cracked_concrete 3, dark_concrete 2, broken_concrete"
