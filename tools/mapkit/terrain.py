"""The ground of the corridor. A zone describes it with functions that receive a Ground: arrays with one entry per block column.

Heights are measured from the rail top at the same s (t.h = -1 is the normal ground beside the ballast). Functions of neighbouring stretches
overlap and are blended, so borders never show. Ground materials change over in patches.
"""
import numpy as np

from .noise import cells, fbm, noise2, rnd, smooth
from .states import B, T, has, mix, pick
from .track import LENGTH

ROCKS = {  # layers from below: (block, thickness); repeated to the top
    "grey": [("stone", 7), ("andesite", 2), ("stone", 4), ("tuff", 2), ("cobblestone", 1), ("stone", 5), ("andesite", 3)],
    "dark": [("deepslate", 5), ("tuff", 3), ("deepslate", 4), ("cobbled_deepslate", 2), ("basalt", 2), ("deepslate", 3), ("smooth_basalt", 2)],
    "brown": [("dripstone_block", 3), ("brown_terracotta", 1), ("packed_mud", 2), ("dripstone_block", 4), ("granite", 2), ("terracotta", 1), ("coarse_dirt", 1), ("dripstone_block", 2), ("light_gray_terracotta", 1)],
    "slag": [("blackstone", 4), ("basalt", 2), ("blackstone", 3), ("gray_terracotta", 1), ("tuff", 2), ("smooth_basalt", 2)],
    "pale": [("stone", 3), ("diorite", 1), ("andesite", 3), ("calcite", 1), ("stone", 4), ("andesite", 2)],
    "soil": [("dirt", 6), ("coarse_dirt", 2), ("rooted_dirt", 1), ("dirt", 3), ("packed_mud", 1)],
}
BED = 4.4        # ballast reaches this far from the centre
SURFACE = -0.345  # ballast surface below the rail top


def _strata():
    out = np.zeros((len(ROCKS), 256), np.uint16)
    for i, layers in enumerate(ROCKS.values()):
        col = [B(b) for b, n in layers for _ in range(n)]
        out[i] = np.resize(col, 256)
        out[i, :20] = B("deepslate")
    return out


class Ground:
    """Arrays s, side, a (distance from the centre line), x, z, rail (height of the rail top) and h (surface relative to the rail)."""

    def __init__(self, w, c):
        self.w, self.c = w, c
        self.s, self.side, self.x, self.z, self.rail = w.s[c], w.side[c], w.x[c], w.z[c], w.rail[c]
        self.a = np.abs(self.side)
        n = len(c)
        self.h = np.full(n, -1.0, np.float32)
        self._top, self._under, self._depth = np.full(n, B("grass_block"), np.uint16), np.full(n, B("dirt"), np.uint16), np.full(n, 3, np.uint8)
        self._rock = np.zeros(n, np.uint8)
        self._steep, self._steep_top = np.full(n, 1.3, np.float32), np.zeros(n, np.uint16)
        self._layer, self._amount = np.zeros(n, np.uint8), np.zeros(n, np.float32)
        self._water = np.zeros(n, np.int16)
        self._shoulder = np.full(n, 6.0, np.float32)
        self._tunnel, self._open = np.zeros(n, bool), np.zeros(n, bool)
        self._biome = np.full(n, 0, np.uint8)
        self.set_biome("plains")

    # ---- shapes ----

    def noise(self, scale, octaves=4, seed=0, ridge=False):
        """-1..1 per column."""
        return fbm(self.x, self.z, scale, octaves, seed, ridge=ridge).astype(np.float32)

    def cells(self, scale, seed=0):
        return cells(self.x, self.z, scale, seed)

    def within(self, s0=None, s1=None, side0=None, side1=None, soft=0.0, wobble=0.0):
        """1 inside a range of s and side, 0 outside, with a soft edge (blocks) that can wobble."""
        m = np.ones(len(self.s), np.float32)
        n = self.noise(18, 2, 91) * wobble if wobble else 0
        e = max(soft, 1e-3)
        if s0 is not None: m *= smooth(s0 - e, s0, self.s + n)
        if s1 is not None: m *= 1 - smooth(s1, s1 + e, self.s + n)
        if side0 is not None: m *= smooth(side0 - e, side0, self.side + n)
        if side1 is not None: m *= 1 - smooth(side1, side1 + e, self.side + n)
        return m

    def level(self, dy, s0=None, s1=None, side0=None, side1=None, soft=6.0, wobble=0.0):
        """Flat ground at dy in a rectangle: yards, roads, lanes, building plots."""
        m = self.within(s0, s1, side0, side1, soft, wobble)
        self.h += (dy - self.h) * m
        return m > 0.5

    def disc(self, s, side, r, dy, soft=8.0, wobble=3.0):
        """Flat round place, pit or mound top at dy."""
        d = np.hypot(self.s - s, self.side - side) + self.noise(15, 2, 92) * wobble
        m = 1 - smooth(r, r + soft, d)
        self.h += (dy - self.h) * m
        return m > 0.5

    def hills(self, start=30.0, height=20.0, scale=70.0, reach=90.0, seed=0, ridge=False, octaves=4, only=None):
        """Ground that rises with distance: from `start` blocks beside the track to `height` at start + reach. only="left"/"right"."""
        a = self.a if only is None else self.side if only == "left" else -self.side
        n = self.noise(scale, octaves, seed, ridge)
        g = smooth(start, start + reach, a)
        self.h += g * height * (0.55 + 0.75 * n) + smooth(start * 0.4, start + 10, a) * n * min(3.0, height * 0.15)

    def cliff(self, side, height, width=4.0, wobble=5.0, seed=0, s0=None, s1=None, soft=25.0):
        """A rock face at `side` (sign gives the hand): the ground beyond it is `height` higher (or lower)."""
        sg = np.sign(side)
        n = self.noise(26, 3, seed + 5) * wobble + self.noise(6, 2, seed + 6) * wobble * 0.2
        m = smooth(abs(side), abs(side) + width, self.side * sg + n) * self.within(s0, s1, soft=soft)
        self.h += m * height * (1 + 0.18 * self.noise(40, 3, seed + 8))

    def gorge(self, s0, s1, depth, soft=14.0, wobble=7.0, seed=0):
        """A canyon across the line, floor `depth` below the rail. The track needs a bridge over it."""
        n = self.noise(32, 3, seed + 21) * wobble + self.noise(7, 2, seed + 22) * wobble * 0.25
        m = smooth(s0, s0 + soft, self.s + n) * (1 - smooth(s1 - soft, s1, self.s + n))
        self.h += (-depth + self.noise(14, 3, seed + 23) * 2.5 - self.h) * m
        self._open |= m > 0.02
        return m > 0.6

    def ditch(self, side, depth=1.5, width=3.0, s0=None, s1=None):
        """A drain or stream bed along the line."""
        d = np.abs(self.side - side + self.noise(30, 2, 41) * 1.5)
        self.h -= depth * (1 - smooth(width * 0.4, width, d)) * self.within(s0, s1, soft=10)

    def craters(self, spacing=40.0, r=5.0, depth=2.5, share=0.6, seed=0, where=None):
        """Shell holes with raised rims."""
        d, who = self.cells(spacing, seed + 61)
        k = d / (r * (0.6 + 0.8 * who))
        dent = np.where(k < 1, -(1 - k * k), 0) * depth + np.exp(-((k - 1.15) / 0.22) ** 2) * depth * 0.28
        m = (who < share) & (self.a > 9)
        self.h += np.where(m if where is None else m & where, dent * (0.6 + 0.8 * who), 0)

    def terraces(self, step=4.0, sharp=0.75, where=None):
        """Turns slopes into steps, as in quarries and layered canyons."""
        k = self.h / step
        f = np.floor(k)
        t = f + smooth(sharp * 0.5, 1 - (1 - sharp) * 0.5 + 0.01, k - f)
        self.h = np.where(np.ones(len(k), bool) if where is None else where, t * step, self.h).astype(np.float32)

    def shoulder(self, width, where=None):
        """How far the ballast bed blends into the ground (default 6). 0: the floor starts right at the bed, for stations and yards."""
        self._shoulder = np.where(True if where is None else where, np.float32(width), self._shoulder)

    def tunnel(self, s0, s1):
        """The line runs through the ground here instead of cutting it open. Line it with b.tunnel(...)."""
        self._tunnel |= (self.s >= s0) & (self.s < s1)

    # ---- materials ----

    def _mask(self, where):
        return slice(None) if where is None else np.asarray(where) > 0.5

    def paint(self, mat, where=None, under=None, depth=None):
        """Material of the surface, optionally with what lies under it and how deep."""
        m = self._mask(where)
        self._top[m] = pick(mat, self.x[m], 0, self.z[m])
        if under is not None:
            self._under[m] = pick(under, self.x[m], 0, self.z[m])
        if depth is not None:
            self._depth[m] = depth

    def rock(self, kind, where=None, steep=None, top=None):
        """Rock layers below: grey, dark, brown, slag, pale, soil. Steeper than `steep` blocks per block it shows; `top` may cover it."""
        m = self._mask(where)
        self._rock[m] = list(ROCKS).index(kind)
        if steep is not None:
            self._steep[m] = steep
        if top is not None:
            self._steep_top[m] = pick(top, self.x[m], 0, self.z[m])

    def layer(self, block, amount=0.5, where=None):
        """Loose layer with fine height steps on top: "ash_layer", "rubble_layer", "snow", "ballast". amount in blocks, number or array."""
        i = LAYERS.index(block)
        m = np.ones(len(self.s), bool) if where is None else np.asarray(where) > 0.5
        self._layer[m] = i
        self._amount = np.where(m, amount, self._amount).astype(np.float32)

    def water(self, y, where=None):
        """Still water up to world height y (a whole number) wherever the ground is lower."""
        self._water = np.where(True if where is None else np.asarray(where) > 0.5, np.int16(y), self._water)

    def set_biome(self, name, where=None):
        from .world import biome_id
        self._biome[self._mask(where)] = biome_id(name)


LAYERS = ["", "ash_layer", "rubble_layer", "snow", "ballast"]
FIELDS = ("_top", "_under", "_depth", "_rock", "_steep", "_steep_top", "_layer", "_water", "_tunnel", "_open", "_biome")


def default(t):
    t.hills(24, 18, 80)
    snow = t.s > 6500                       # the pass and the coast behind it: a higher range under snow
    if snow.any():
        t.h += np.where(snow, 34 * smooth(34, 130, t.a) * (0.5 + t.noise(70, 4, 88)), 0).astype(np.float32)
        t.paint("snow_block", snow, under="dirt")
        t.rock("pale", snow, steep=1.3)
        t.set_biome("snowy_slopes", snow)


def build(w, functions):
    """functions: list of (function, s0, s1, blend). Fills w.h and the voxels of the ground, the ballast bed and the clearance."""
    n = len(w.s)
    total, h, amount, shoulder = (np.zeros(n, np.float32) for _ in range(4))
    best = np.full(n, -1.0, np.float32)
    f = {k: None for k in FIELDS}
    for i, (fn, s0, s1, blend) in enumerate(functions):
        c = np.flatnonzero((w.s >= s0 - blend) & (w.s < s1 + blend)) if s0 is not None else np.arange(n)
        if s0 is None:
            c = c[total[c] <= 0]
        if not len(c):
            continue
        t = Ground(w, c)
        if s0 is None:
            k = np.ones(len(c), np.float32)
        else:
            k = smooth(s0 - blend, s0 + blend, t.s) * (1 - smooth(s1 - blend, s1 + blend, t.s)) + 1e-4
            if s0 <= 0: k = np.where(t.s < s1 - blend, 1, k)
            if s1 >= LENGTH: k = np.where(t.s > s0 + blend, 1, k)
        fn(t)
        total[c] += k
        h[c] += t.h * k
        amount[c] += t._amount * k
        shoulder[c] += t._shoulder * k
        # materials change in patches; the seed is the same in both zones that share a border
        seed = 77 + (int(s0) if s0 is not None else 0)
        v = k + (noise2(t.x, t.z, 11, seed) * 0.3 + (rnd(t.x, 5, t.z, seed) - 0.5) * 0.16) * (k > 0.02) * (k < 0.98)
        wins = v > best[c]
        best[c] = np.where(wins, v, best[c])
        for name in FIELDS:
            v = getattr(t, name)
            if f[name] is None:
                f[name] = np.zeros(n, v.dtype)
            f[name][c[wins]] = v[wins]
    h /= total
    amount /= total
    shoulder /= total
    a = np.abs(w.side)
    bed = (a < BED) & (w.s > -2) & (w.s < LENGTH - 2)
    free = f["_tunnel"]
    k = smooth(BED, BED + np.maximum(shoulder, 0.05), a)
    h = np.where(free | (f["_open"] & (h < -2.5)), h, np.where(a < BED, -1.0, -1.0 + (h + 1.0) * k))
    y = w.rail + h
    w.ground_free = free
    w.open_h = y.copy()          # the ground as designed, also below bridges
    gone = f["_layer"] == 0
    y_full = np.floor(y + np.where(gone, 0.5, 0)).astype(np.int32)   # full blocks reach up to here
    y_full = np.clip(y_full, 1, 250)
    loose = np.where(gone, 0, y - y_full + np.maximum(amount, 0))
    # steepness from the four neighbours
    steep = np.zeros(n, np.float32)
    for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        j = w.col(w.x + dx, w.z + dz)
        steep = np.maximum(steep, np.where(j >= 0, y - y[j], 0))
    rocky = steep > f["_steep"] + noise2(w.x, w.z, 6, 33) * 0.4
    top = np.where(rocky, f["_steep_top"], f["_top"])
    strata = _strata()
    shift = (noise2(w.x, w.z, 46, 12) * 9 + noise2(w.x, w.z, 9, 13) * 1.6 + w.x * 0.03).astype(np.int32) & 0xFFFF
    kind = f["_rock"]
    vox = w.vox.reshape(w.n, 256, 256)
    ys = np.arange(256, dtype=np.int32)
    for i in range(0, w.n, 64):
        q = slice(i << 8, min(i + 64, w.n) << 8)
        yf = y_full[q].reshape(-1, 1, 256)
        hi = int(yf.max())
        yy = ys[:hi, None]
        vox[i:i + 64, :hi] = np.where(yy < yf, strata[kind[q].reshape(-1, 1, 256), yy + shift[q].reshape(-1, 1, 256) & 255], 0)
    c = np.arange(n)
    soil = np.where(rocky, 0, f["_depth"])
    for d in range(2, 2 + int(f["_depth"].max())):
        m = soil >= d
        w.put_col(c[m], y_full[m] - d, lambda x, y_, z, v=f["_under"][m]: v)
    m = ~(rocky & (top == 0))
    w.put_col(c[m], y_full[m] - 1, lambda x, y_, z: top[m])
    # loose layers
    for i, name in enumerate(LAYERS[1:], 1):
        m = (f["_layer"] == i) & (loose > 0.06) & ~rocky & ~(bed & ~free)
        steps = 16 if name == "ballast" and has(name) else 8
        k = np.minimum(np.round(loose[m] * steps).astype(int), steps * 3)
        full = B(name, layers=steps) if name != "snow" else B("snow_block")
        for up in range(3):
            q = k > steps * up
            part = np.clip(k[q] - steps * up, 1, steps)
            ids = np.array([0] + [B(name, layers=j) for j in range(1, steps + 1)], np.uint16)
            ids[steps] = full
            w.put_col(c[m][q], y_full[m][q] + up, lambda x, y_, z: ids[part])
    m = (f["_water"] > 0) & (y_full < f["_water"])
    if m.any():
        water = B("water")
        deep = int((f["_water"][m] - y_full[m]).max())
        for d in range(deep):
            q = y_full[m] + d < f["_water"][m]
            w.put_col(c[m][q], y_full[m][q] + d, water)
    w.h = np.where(gone, y_full, y).astype(np.float32)
    w.y_full = y_full
    w.water = f["_water"]
    b4 = f["_biome"].reshape(-1, 16, 16)[:, 2::4, 2::4]
    w.biome[:] = b4.reshape(-1, 16)
    clear(w, free)
    lay_bed(w, np.flatnonzero(bed), free)


def half_extent(w, c):
    """How far a block reaches sideways from its centre, seen across the track."""
    from .track import tangent_at
    t = np.abs(tangent_at(w.s[c]))
    return 0.5 * t.sum(-1)


def clearance(w, s0=-2, s1=LENGTH - 2, margin=0.0):
    """(columns, first y, end y) of all blocks that touch the space the train needs: 9 wide, 8 high above the rail."""
    c = w.columns(s0, s1, -6, 6)
    c = c[np.abs(w.side[c]) < 4.5 + half_extent(w, c) - 0.06 + margin]
    return c, np.floor(w.rail[c] - 0.3 + 1e-4).astype(int) + 1, np.ceil(w.rail[c] + 8 - 1e-4).astype(int)


def clear(w, free):
    """Cuts the ground out of the clearance."""
    c, y0, y1 = clearance(w)
    for y in range(int(y0.min()) - 1 if len(c) else 0, int(y1.max()) if len(c) else 0):
        m = (y >= y0 - 1) & (y < y1)
        w.put_col(c[m], y, 0)


def force_clear(b, s0, s1, keep=()):
    """Takes everything out of the way of the train and lays the ballast again, for a save that has to be driven through. keep: boxes (s0, s1, side0,
    side1) that stay filled, such as the rockslide. Returns how many blocks it cut."""
    w = b.w
    c, y0, y1 = clearance(w, max(s0, -2), min(s1, LENGTH - 7), 0.07)
    m = np.ones(len(c), bool)
    for k in keep:
        m &= ~((w.s[c] >= k[0] - 1) & (w.s[c] <= k[1] + 1) & (w.side[c] >= k[2] - 1) & (w.side[c] <= k[3] + 1))
    c, y0, y1 = c[m], y0[m], y1[m]
    core, n = B("gate_core") if has("gate_core") else 0, 0
    for y in range(int(y0.min()), int(y1.max())) if len(c) else ():
        q = c[(y >= y0) & (y < y1)]
        v = w.vox[w.at(q, y)]
        # low blocks that end below the clearance stay
        bad = (v != 0) & (v != core) & (y + T.top[v] > w.rail[q] - 0.295)
        n += int(bad.sum())
        w.put_col(q[bad], y, 0)
    bed = np.flatnonzero((np.abs(w.side) < 2.75) & (w.s >= max(s0, 0)) & (w.s < min(s1, LENGTH - 7)))
    # only where nothing lies: planks of a crossing or a bridge deck stay
    lay_bed(w, bed[w.vox[w.at(bed, np.floor(w.rail[bed] - 0.45).astype(int))] == 0])
    return n


def lay_bed(w, c, free=None, deck="dark_concrete"):
    """The ballast bed: surface 0.31 to 0.38 below the rail top, shoulders falling to -1."""
    a = np.abs(w.side[c])
    y = w.rail[c] + np.where(a <= 2.75, SURFACE, SURFACE + (a - 2.75) / (BED - 2.75) * (-1.0 - SURFACE))
    fine = has("ballast")
    steps = 16 if fine else 2
    k = np.maximum(np.round(y * steps).astype(int), 0)
    full, part = k // steps, k % steps
    if fine:
        ids = np.array([B("ballast", layers=j) for j in (16, *range(1, 16))], np.uint16)
    else:
        ids = np.array([B("gravel"), B("andesite_slab")], np.uint16)
    w.put_col(c, full, lambda x, y_, z: np.where(part > 0, ids[part], 0))
    for d in (1, 2):
        w.put_col(c, full - d, ids[0])
    low = w.at(c, np.maximum(full - 3, 0))
    m = w.vox[low] == 0
    w.put_col(c[m], full[m] - 3, B(deck))  # over a gorge: something to lie on, the bridge carries it
    w.h[c] = y
    w.y_full[c] = full
