"""Things the builder places along the line: trees and forests, ground cover, rocks, and railway structures (bridge, tunnel, platform, road)."""
import functools

import numpy as np

from .track import LENGTH
from .noise import noise2, noise3, rnd, smooth
from .states import B, CUSTOM, T, has, mix, pick
from .shapes import variant
from .terrain import half_extent

BLACK, LEAF = "dark_oak_log", "spruce_leaves"
TREES = ("pine", "tall_pine", "young_pine", "dead_pine", "snag", "bare", "oak", "dead_oak", "birch", "stump", "log", "bush", "dead_bush_big", "infected_tree")


@functools.lru_cache(None)
def tree(kind, variant):
    """Blocks of one tree: (dx, dy, dz, states). (0, 0, 0) is the foot. Every kind has any number of variants."""
    r = np.random.default_rng((TREES.index(kind) + 1) * 1000 + variant)
    out = {}

    def put(x, y, z, m, soft=False):
        k = (int(round(x)), int(round(y)), int(round(z)))
        if not (soft and k in out):
            out[k] = B(m)

    def trunk(h, log, lean=0.0, thick=0, start=0):
        a = r.uniform(0, 6.28)
        for y in range(start, h):
            x, z = np.cos(a) * lean * y, np.sin(a) * lean * y
            put(x, y, z, f"{log}[axis=y]")
            if thick and y < h * thick:
                put(x + 1, y, z, f"{log}[axis=y]"), put(x, y, z + 1, f"{log}[axis=y]"), put(x + 1, y, z + 1, f"{log}[axis=y]")
        return np.cos(a) * lean, np.sin(a) * lean

    def limb(x, y, z, a, n, rise, log, leaf=None, size=0):
        px, pz = x, z
        for i in range(1, n + 1):
            qx, qz, qy = x + np.cos(a) * i, z + np.sin(a) * i, y + rise * i
            ax = "x" if abs(np.cos(a)) > abs(np.sin(a)) else "z"
            put(qx, qy, qz, f"{log}[axis={ax}]" if "log" in log or "wood" in log else log)
            px, pz = qx, qz
        if leaf:
            blob(px, y + rise * n, pz, size, leaf, 0.8)

    def blob(x, y, z, s, leaf, squash=0.8):
        k = int(np.ceil(s)) + 1
        for a in range(-k, k + 1):
            for b in range(-k, k + 1):
                for c in range(-k, k + 1):
                    if np.sqrt(a * a + (b / squash) ** 2 + c * c) < s + r.uniform(-0.55, 0.35):
                        put(x + a, y + b, z + c, leaf, True)

    if kind in ("pine", "tall_pine", "young_pine"):
        h = int({"pine": r.integers(13, 21), "tall_pine": r.integers(22, 31), "young_pine": r.integers(5, 10)}[kind])
        lx, lz = trunk(h - 1, "spruce_log", r.uniform(0, 0.03), 0.45 if kind == "tall_pine" else 0)
        base = int(h * (r.uniform(0.12, 0.3) if kind != "tall_pine" else r.uniform(0.35, 0.5)))
        wide = {"pine": 3.6, "tall_pine": 4.2, "young_pine": 2.4}[kind] * r.uniform(0.85, 1.15)
        step = 0
        for y in range(h + 1, base, -1):
            t = (h + 1 - y) / (h + 1 - base)
            step = (step + 1) % 3
            rad = wide * t ** 0.8 * (1.0, 0.72, 0.42)[step] + 0.35
            cx, cz = lx * y, lz * y
            k = int(np.ceil(rad))
            for a in range(-k, k + 1):
                for b in range(-k, k + 1):
                    d = np.hypot(a, b)
                    if d < rad + r.uniform(-0.6, 0.25) and not (d > 1.2 and r.random() < 0.1):
                        put(cx + a, y - (1 if d > rad * 0.75 and rad > 1.8 else 0), cz + b, "spruce_leaves", True)
    elif kind == "dead_pine":
        h = int(r.integers(11, 24))
        lx, lz = trunk(h, "spruce_log", r.uniform(0, 0.05), 0.25 if h > 17 else 0)
        for y in range(int(h * 0.3), h - 1):
            if r.random() < 0.55:
                n = max(1, int((h - y) * 0.22 + r.uniform(0, 1.5)))
                limb(lx * y, y, lz * y, r.uniform(0, 6.28), min(n, 4), r.uniform(-0.35, 0.1), "spruce_fence" if r.random() < 0.7 else "spruce_log")
        for _ in range(int(r.integers(0, 5))):
            y = r.integers(h // 2, h)
            blob(lx * y + r.uniform(-1, 1), y, lz * y + r.uniform(-1, 1), 0.9, "spruce_leaves")
    elif kind == "snag":
        h = int(r.integers(4, 11))
        trunk(h, "spruce_log", r.uniform(0, 0.1), 0.6)
        put(0, h, 0, "spruce_fence")
        for _ in range(3):
            limb(0, r.integers(2, h), 0, r.uniform(0, 6.28), 1, 0, "spruce_fence")
    elif kind in ("bare", "dead_oak", "oak", "infected_tree"):
        log = {"bare": "dark_oak_log", "dead_oak": "oak_wood", "oak": "oak_log", "infected_tree": "dark_oak_wood"}[kind]
        h = int(r.integers(5, 9)) if kind != "bare" else int(r.integers(7, 13))
        lx, lz = trunk(h, log, r.uniform(0, 0.12), 0.7 if kind != "bare" and r.random() < 0.6 else 0)
        a = r.uniform(0, 6.28)
        for i in range(int(r.integers(4, 8))):
            y = r.integers(max(2, h // 2), h)
            a += r.uniform(1.2, 2.6)
            n = int(r.integers(3, 6 if kind != "bare" else 5))
            leaf = {"oak": "oak_leaves"}.get(kind)
            limb(lx * y, y, lz * y, a, n, r.uniform(0.3, 0.9), log, leaf, r.uniform(1.8, 2.8))
            if not leaf:
                e = (lx * y + np.cos(a) * n, y + 0.6 * n, lz * y + np.sin(a) * n)
                for _ in range(2):
                    limb(*e, a + r.uniform(-1, 1), int(r.integers(1, 4)), r.uniform(0.2, 1.0), "dark_oak_fence")
        if kind == "oak":
            blob(lx * h, h + 1, lz * h, r.uniform(2.6, 3.6), "oak_leaves")
        if kind == "infected_tree":
            for (x, y, z) in [k for k in out if r.random() < 0.12]:
                out[x, y, z] = B("infected_flesh")
            for (x, y, z) in [k for k in out if r.random() < 0.18]:
                put(x, y - 1, z, "infection_tendrils", True)
    elif kind == "birch":
        h = int(r.integers(9, 15))
        lx, lz = trunk(h, "birch_log", r.uniform(0, 0.06))
        for y in range(h // 2, h + 2):
            rad = 2.3 * np.sin((y - h // 2 + 1) / (h + 3 - h // 2) * 3.1) + 0.4
            for a in range(-3, 4):
                for b in range(-3, 4):
                    if np.hypot(a, b) < rad + r.uniform(-0.7, 0.3):
                        put(lx * y + a, y, lz * y + b, "birch_leaves", True)
    elif kind == "stump":
        for a, b in ((0, 0), (1, 0), (0, 1), (1, 1))[: int(r.choice([1, 4]))]:
            for y in range(int(r.integers(1, 3))):
                put(a, y, b, "spruce_log[axis=y]")
    elif kind == "log":
        n, ax = int(r.integers(5, 12)), "xz"[int(r.integers(2))]
        for i in range(n):
            put(i if ax == "x" else 0, 0, i if ax == "z" else 0, f"spruce_log[axis={ax}]")
        for i in range(n):
            if r.random() < 0.35:
                put(i if ax == "x" else 0, 1, i if ax == "z" else 0, "moss_carpet")
    elif kind == "bush":
        blob(0, 0.4, 0, r.uniform(1.0, 1.9), str(r.choice(["spruce_leaves", "oak_leaves"])), 0.7)
        put(0, 0, 0, "oak_log[axis=y]")
    elif kind == "dead_bush_big":
        for _ in range(5):
            limb(0, 0, 0, r.uniform(0, 6.28), int(r.integers(1, 3)), 0.6, "dark_oak_fence")
        put(0, 0, 0, "dark_oak_fence")
    # fences, limbs and leaves are kept below the foot only as roots
    k = np.array(list(out), int)
    v = np.array(list(out.values()), np.uint16)
    m = k[:, 1] >= 0
    k, v = k[m], v[m]
    foot = k[:, 1] == 0
    roots = k[foot & np.isin(v, [B(f"{l}[axis=y]") for l in ("spruce_log", "oak_log", "dark_oak_log", "birch_log", "oak_wood", "dark_oak_wood")])]
    if len(roots) and kind not in ("log", "bush"):
        extra = np.concatenate([roots - [0, d, 0] for d in (1, 2)])
        k, v = np.concatenate([k, extra]), np.concatenate([v, np.full(len(extra), v[foot][0])])
    return k[:, 0], k[:, 1], k[:, 2], v


class Nature:
    # ---- plants ----

    def tree(self, s, side, kind="pine", variant=None, y=None):
        """One tree on the ground (or at world height y)."""
        from . import track
        p = np.floor(track.point_at(s, side)).astype(int)
        y = self.ground(s, side) if y is None else y
        variant = int(self.rng("tree", round(s, 1), round(side, 1)).integers(40)) if variant is None else variant
        self._stamp(kind, variant, np.array([p[0]]), np.array([y]), np.array([p[2]]), np.array([variant]))

    def _stamp(self, kind, variant, x, y, z, turn):
        dx, dy, dz, v = tree(kind, variant)
        t = turn % 4
        cx, cz = np.array([1, 0, -1, 0])[t][:, None], np.array([0, 1, 0, -1])[t][:, None]
        if kind == "log":
            t = turn * 0
            cx, cz = np.ones((len(x), 1), int), np.zeros((len(x), 1), int)
        X, Z = x[:, None] + dx * cx - dz * cz, z[:, None] + dx * cz + dz * cx
        Y = y[:, None] + dy
        c = self.w.col(X, Z)
        ok = (c >= 0) & (Y > 0) & (Y < 256)
        now = np.where(ok, self.w.vox[self.w.at(np.where(ok, c, 0), np.where(ok, Y, 1))], 1)
        leaves = np.array(["leaves" in _name(i) or "carpet" in _name(i) for i in v])
        soft = ~T.solid[now] | np.isin(now, self._leaf_ids()) | (dy < 0)
        ok &= np.where(leaves, now == 0, soft) & ~self._clearance_xy(c, Y)
        V = np.broadcast_to(v, X.shape)[ok]
        c, Y = c[ok], Y[ok]
        if kind in ("snag", "dead_pine", "pine", "young_pine", "tall_pine", "birch", "oak", "bare", "dead_oak", "infected_tree", "stump", "log", "bush", "dead_bush_big"):
            self.w.vox[self.w.at(c, Y)] = V

    def _leaf_ids(self):
        return [B(n) for n in ("spruce_leaves", "oak_leaves", "birch_leaves")]

    def _clearance_xy(self, c, y):
        k = np.maximum(c, 0)
        return (c >= 0) & (np.abs(self.w.side[k]) < 5.4) & (y > self.w.rail[k] - 1) & (y < self.w.rail[k] + 9)

    def spots(self, s0, s1, side0, side1, spacing, seed=0, density=1.0, where=None):
        """Scattered block columns, about `spacing` apart: (columns, random 0..1). The same places come out for any size of the build.
        density: 0..1 or a function of (s, side, x, z). where: a function of the same that returns a mask."""
        W = self.w
        c = W.columns(s0, s1, side0, side1)
        gx, gz = W.x[c] // spacing, W.z[c] // spacing
        px = gx * spacing + (rnd(gx, 1, gz, seed + 200) * spacing).astype(int)
        pz = gz * spacing + (rnd(gx, 2, gz, seed + 200) * spacing).astype(int)
        c = c[(px == W.x[c]) & (pz == W.z[c])]
        q = rnd(W.x[c], 3, W.z[c], seed + 200)
        d = density(W.s[c], W.side[c], W.x[c], W.z[c]) if callable(density) else density
        m = q < d
        if where is not None:
            m &= where(W.s[c], W.side[c], W.x[c], W.z[c])
        c = c[m]
        return c, rnd(W.x[c], 4, W.z[c], seed + 201)

    def _natural(self, c, room=1):
        """Columns where the ground is untouched: something solid at the surface, nothing built on it, dry, not in the clearance."""
        W = self.w
        y = W.y_full[c]
        ok = (y > 1) & T.solid[W.vox[W.at(c, np.maximum(y - 1, 0))]] & ~self._clearance_xy(c, y + 1)
        for k in range(room):
            v = W.vox[W.at(c, np.minimum(y + k, 255))]
            ok &= ~T.solid[v] & (T.fluid[v] == 0) | (np.isin(v, self._layer_ids()) & (k == 0))
        return ok

    def _layer_ids(self):
        if not hasattr(self, "_lids"):
            self._lids = [B(n, layers=i) for n in ("ash_layer", "rubble_layer") for i in range(1, 9)]
        return self._lids

    def forest(self, s0, s1, side0, side1, kinds, spacing=6, density=1.0, seed=0, max_slope=2.2, where=None):
        """Trees over a stretch. kinds: {"pine": 5, "dead_pine": 2, "log": 1}. Stands of the same kind form patches. density: 0..1 or a function of
        (s, side, x, z). Trees stay off buildings, water, steep rock and the clearance."""
        W = self.w
        c, q = self.spots(s0, s1, side0, side1, spacing, seed, density, where)
        c_ok = self._natural(c, 3)
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            j = W.col(W.x[c] + dx, W.z[c] + dz)
            c_ok &= (j >= 0) & (np.abs(W.y_full[np.maximum(j, 0)] - W.y_full[c]) <= max_slope)
        c, q = c[c_ok], q[c_ok]
        names = list(kinds)
        w = np.cumsum([kinds[n] for n in names], dtype=float)
        n = np.clip(noise2(W.x[c], W.z[c], 28, seed + 9) * 0.32 + 0.5 + (q - 0.5) * 0.75, 0, 0.999)
        k = np.searchsorted(w / w[-1], n, side="right")
        var = (rnd(W.x[c], 5, W.z[c], seed + 3) * 14).astype(int)
        turn = (rnd(W.x[c], 6, W.z[c], seed + 3) * 4).astype(int)
        order = np.argsort(W.z[c] * 100003 + W.x[c])
        for i, name in enumerate(names):
            for one in range(14):
                m = order[(k[order] == i) & (var[order] == one)]
                if len(m):
                    self._stamp(name, one, W.x[c[m]], W.y_full[c[m]], W.z[c[m]], turn[m])
        return len(c)

    def cover(self, s0, s1, side0, side1, plants, density=0.25, scale=8, seed=0, only=None):
        """Small plants and litter on natural ground, in patches: {"short_grass": 4, "fern": 2, "dry_weeds": 1}. only: pattern for the block below."""
        W = self.w
        c = W.columns(s0, s1, side0, side1)
        n = noise2(W.x[c], W.z[c], scale, seed + 60) * 0.5 + 0.5
        c = c[rnd(W.x[c], 7, W.z[c], seed + 61) < density * np.clip(n * 2.0, 0, 2.5)]
        y = W.y_full[c]
        c = c[self._natural(c) & (W.vox[W.at(c, np.minimum(y, 255))] == 0)]
        if only:
            c = c[self.is_kind(c, W.y_full[c] - 1, only)]
        y = W.y_full[c]
        m = mix(", ".join(f"{k} {v}" for k, v in plants.items()), scale=6, grain=0.9, seed=seed) if isinstance(plants, dict) else plants
        ids = np.array(np.broadcast_to(pick(m, W.x[c], y, W.z[c]), len(c)))
        for name in ("tall_grass", "large_fern"):
            t = ids == B(name)
            if t.any():
                W.put_col(c[t], y[t] + 1, B(name, half="upper"))
                ids[t] = B(name, half="lower")
        for i in np.unique(ids):  # flat decals lie on the floor
            n = CUSTOM.get(_name(i).split("[")[0].split(":")[1], {})
            if n.get("kind") == "multiface":
                ids[ids == i] = B(int(i), down="true")
        W.put_col(c, y, lambda x, y_, z: ids)

    def rocks(self, s0, s1, side0, side1, spacing=18, size=(1.0, 3.0), mat="stone 4, andesite 2, cobblestone, mossy_cobblestone", density=0.7, seed=0, where=None):
        """Boulders, half sunk into the ground."""
        W = self.w
        c, q = self.spots(s0, s1, side0, side1, spacing, seed + 300, density, where)
        c = c[self._natural(c)]
        for i in c:
            r = size[0] + (size[1] - size[0]) * float(rnd(W.x[i], 8, W.z[i], seed)) ** 1.6
            self._boulder(int(W.x[i]), int(W.y_full[i]), int(W.z[i]), r, mat, seed)

    def _boulder(self, x, y, z, r, mat, seed=0):
        k = int(np.ceil(r * 1.4)) + 1
        g = np.mgrid[-k:k + 1, -k:k + 1, -k:k + 1].reshape(3, -1)
        n = noise3(g[0] + x, g[1] + y, g[2] + z, max(1.6, r * 0.8), seed + 5)
        m = np.sqrt(g[0] ** 2 + (g[1] / 0.75) ** 2 + g[2] ** 2) < r * (1 + n * 0.35)
        X, Y, Z = g[0][m] + x, g[1][m] + y + int(r * 0.2), g[2][m] + z
        c = self.w.col(X, Z)
        ok = (c >= 0) & ~self._clearance_xy(c, Y)
        ok[ok] &= ~T.solid[self.w.vox[self.w.at(c[ok], np.clip(Y[ok], 0, 255))]]
        self.w.put(X, Y, Z, mix(mat, scale=3), where=ok)

    # ---- roads ----

    def road(self, points, width=7, mat="cracked_asphalt", line="dash", kerb=None, shoulder="gravel", smooth_over=14, level=None, holes=0.06):
        """A road over the ground along track places [(s, side), ...], curved through the points. It cuts and fills the ground to an even grade. line: "dash",
        "solid" or None. kerb: material of raised edges (pavement) 2 wide. level: fixed height above the rail instead of following the ground.
        holes: share of broken surface. Returns the centre line as world points."""
        from . import track
        W = self.w
        P = np.array(points, float)
        t = np.arange(len(P))
        k = min(3, len(P) - 1)
        if k > 1:
            from scipy.interpolate import make_interp_spline
            f = make_interp_spline(t, P, k=min(k, 3 if len(P) > 3 else 2) if len(P) > 2 else 1)
        else:
            f = lambda q: P[0] + (P[1] - P[0]) * np.asarray(q)[:, None]
        q = f(np.linspace(0, len(P) - 1, int(np.hypot(*np.diff(P, axis=0).T).sum()) + 2))
        xyz = track.point_at(q[:, 0], q[:, 1])
        n = int(np.hypot(*np.diff(xyz[:, [0, 2]], axis=0).T).sum())
        at = np.r_[0, np.cumsum(np.hypot(*np.diff(xyz[:, [0, 2]], axis=0).T))]
        u = np.arange(0, n + 1, 1.0)
        X, Z = np.interp(u, at, xyz[:, 0]), np.interp(u, at, xyz[:, 2])
        c = W.col(np.floor(X).astype(int), np.floor(Z).astype(int))
        if (c >= 0).sum() < 2:
            return
        rail = track.rail_y(np.interp(u, at, q[:, 0]))
        y = np.interp(u, u[c >= 0], (W.open_h[c[c >= 0]] if level is None else rail[c >= 0] + level))
        for _ in range(3):
            e = np.pad(y, smooth_over // 2, mode="edge")
            y = np.convolve(e, np.ones(smooth_over + 1 - smooth_over % 2) / (smooth_over + 1 - smooth_over % 2), "same")[smooth_over // 2:smooth_over // 2 + len(y)]
        from scipy.spatial import cKDTree
        half = width / 2 + (2 if kerb else 0)
        reach = half + 5
        x0, x1, z0, z1 = X.min() - reach, X.max() + reach, Z.min() - reach, Z.max() + reach
        cand = np.flatnonzero((W.x >= x0) & (W.x <= x1) & (W.z >= z0) & (W.z <= z1) & W.inside & (np.abs(W.side) > 5.2))
        d, i = cKDTree(np.stack([X, Z], 1)).query(np.stack([W.x[cand] + .5, W.z[cand] + .5], 1), distance_upper_bound=reach)
        m = np.isfinite(d)
        c, d, i = cand[m], d[m], i[m]
        tx, tz = np.gradient(X)[i], np.gradient(Z)[i]
        off = (W.x[c] + .5 - X[i]) * tz - (W.z[c] + .5 - Z[i]) * tx
        top = np.floor(y[i] + 0.5).astype(int)
        old = W.y_full[c]
        bank = np.clip(np.where(d > half, np.maximum(d - half, 0), 0), 0, 99)
        want = np.where(d <= half, top, np.where(old > top, np.minimum(old, top + np.floor(bank * 1.2).astype(int)), np.maximum(old, top - np.ceil(bank * 0.9).astype(int))))
        keep = d <= half + 4.5
        c, d, i, off, top, old, want, tx, tz = (v[keep] for v in (c, d, i, off, top, old, want, tx, tz))
        surface = W.vox[W.at(c, np.maximum(old - 1, 0))].copy()
        self.reground(c, want, surface)
        on = d <= width / 2
        broken = noise2(W.x[c], W.z[c], 6, 41) * 0.5 + 0.5 > 1 - holes * 2.2
        W.put_col(c[on & ~broken], want[on & ~broken] - 1, mat)
        W.put_col(c[on & broken], want[on & broken] - 1, mix("dead_soil 2, oily_gravel 2, coarse_dirt"))
        if line and has("asphalt_line"):
            ax = np.where(np.abs(tx) > np.abs(tz), 0, 1)
            mid = on & ~broken & (np.abs(off) < 0.5) & ((i % 9 < 5) if line == "dash" else True)
            edge = on & ~broken & (np.abs(np.abs(off) - (width / 2 - 0.9)) < 0.5)
            edge &= np.minimum(np.abs(tx), np.abs(tz)) < 0.42 * np.hypot(tx, tz)  # worn off where the road runs diagonally to the blocks
            for a, name in enumerate("xz"):
                W.put_col(c[mid & (ax == a)], want[mid & (ax == a)] - 1, B("asphalt_line", axis=name))
                W.put_col(c[edge & (ax == a)], want[edge & (ax == a)] - 1, B("asphalt_edge", axis=name))
        walk = (d > width / 2) & (d <= half)
        if kerb:
            W.put_col(c[walk], want[walk] - 1, kerb)
            W.put_col(c[walk], want[walk], B(kerb + "_slab") if isinstance(kerb, str) and "," not in kerb and has(kerb + "_slab") else kerb)
        elif shoulder:
            m = (d > width / 2) & (d <= width / 2 + 1.5) & (rnd(W.x[c], 1, W.z[c], 8) < 0.7)
            W.put_col(c[m], want[m] - 1, shoulder)
        return np.stack([X, y, Z], 1)

    def reground(self, c, y, top=None):
        """Raises or lowers the natural ground of columns to height y (first free block)."""
        W = self.w
        old = W.y_full[c]
        y = np.clip(np.asarray(y), 1, 250)
        top = W.vox[W.at(c, np.maximum(old - 1, 0))].copy() if top is None else top
        lo, hi = int(min(y.min(), old.min())), int(max(y.max(), old.max())) + 1
        for k in range(lo - 1, hi):
            m = (k < y) & (k >= old - 1)
            W.put_col(c[m], k, "dirt")
            m = (k >= y) & (k < old + 1)
            W.put_col(c[m], k, 0)
        W.put_col(c, y - 1, lambda x, y_, z: top)
        W.y_full[c] = y
        W.h[c] = y
        W.open_h[c] = y

    # ---- railway structures ----

    def platform(self, s0, s1, side0, side1, dy=0, mat="cracked_concrete", edge="hazard_panel", ramps=True, steps=16):
        """A platform beside the track that follows the curve; its top lies between dy and dy + 0.45 above the rail top, in half-block steps. dy=0 is level
        with the doors of the train. Give side0=4.6: it begins as close to the track as the clearance allows. ramps: slabs down
        to the ground at both ends. steps: every so many blocks a notch leads down to the ballast (0: none). Returns the track frame at that floor."""
        t, W = self.track(dy), self.w
        lo = min(side0, side1, key=abs)

        def cols(a, b):
            c, s, side = t.cols(a, b, side0, side1)
            m = np.abs(side) > 4.5 + half_extent(W, c) - 0.05  # never in the way of the train
            return c[m], s[m], side[m]
        c, s, side = cols(s0, s1)

        def lay(c, half, top, under="dark_concrete"):
            """Fills columns up to half/2 above world 0."""
            full, odd = half // 2, half % 2 == 1
            for k in range(-6, 0):
                m = full + k >= W.y_full[c] - 1
                W.put_col(c[m], full[m] + k, under)
            slab = variant(top, "slab") if isinstance(top, str) else None
            for k in range(4):
                W.put_col(c, full + k, 0)
            W.put_col(c[~odd], full[~odd] - 1, top)
            W.put_col(c[odd], full[odd] - 1, under)
            W.put_col(c[odd], full[odd], B(slab, type="bottom") if slab else B("cracked_concrete_slab", type="bottom"))
            W.y_full[c] = np.maximum(W.y_full[c], full + odd)
        half = np.floor((W.rail[c] + dy + 0.45) * 2).astype(int)
        rim = np.abs(side) < abs(lo) + 1.0
        lay(c[~rim], half[~rim], mat)
        lay(c[rim], half[rim], edge)
        if steps and dy <= 1:
            for q in np.arange(s0 + steps / 2, s1 - 1, steps):
                m = rim & (np.abs(s - q) < 1)
                lay(c[m], half[m] - 1, mat)
        if ramps:
            for e, d in ((s0, -1), (s1, 1)):
                for q in range(int(2 * dy) + 2):
                    a, b = sorted((e + d * q, e + d * (q + 1)))
                    c2, _, _ = cols(a, b)
                    h = np.floor((W.rail[c2] + dy + 0.45) * 2).astype(int) - q - 1
                    m = h > 2 * W.y_full[c2]
                    lay(c2[m], h[m], mat)
        return t

    def bridge(self, s0, s1, width=6, kind="steel", pier_every=36, deck="dark_concrete", girder="rusted_panel", rail=True, piers=True, abutments=True):
        """Carries the track over a gorge: deck under the ballast, walkways, piers down to the ground and abutments. width: half width (at least 6, or the railing is in the way of the train). kind:
        "steel", "concrete" (arches below the deck), "timber" (trestle) or "deck" (no girders: the gorge bridge at s 4140 to 4360, whose trusses are
        drawn by the train's team)."""
        t, W = self.track(0), self.w
        c, s, side = t.cols(s0, s1, -width, width)
        y = np.floor(W.rail[c] - 0.31).astype(int)
        a = np.abs(side)
        low = W.open_h[c] < y - 2
        timber = kind == "timber"
        deck_m = "creosote_timber" if timber else deck
        W.put_col(c, y - 2, "ballast")
        W.put_col(c, y - 3, deck_m)
        m = a >= 4.4
        W.put_col(c[m], y[m] - 1, deck_m)
        W.put_col(c[m], y[m] - 2, deck_m)
        m &= a > 4.5 + half_extent(W, c) - 0.05  # the walkways: level with v = 0 of the track frame, like the railing
        walk = t.base(c)
        W.put_col(c[m], walk[m] - 1, "old_planks" if timber else B("steel_grating", half="top") if has("steel_grating") else deck)
        if rail:
            t.railing(s0, s1, -width, width, 0, "+w-w", mat="railing" if not timber else "spruce_fence")
        # girders
        d = {"concrete": 2, "deck": 0}.get(kind, 3)
        for k in range(4, 4 + d):
            m = (np.abs(a - (width - 1)) < 0.75) if kind == "steel" else (np.abs(a - (width - 1.5)) < 1.1) if not timber else (np.abs(np.mod(a, 2) - 1) < 0.5)
            W.put_col(c[m & low], y[m & low] - k, "creosote_timber" if timber else girder if kind == "steel" else deck)
        if kind == "concrete":
            p = np.abs(np.mod(s - s0, pier_every) - pier_every / 2) / (pier_every / 2)
            drop = (p ** 2.4 * 14).astype(int)
            for k in range(6, 21):
                m = low & (k - 6 < drop) & (a < width - 0.6)
                W.put_col(c[m], y[m] - k, deck)
        if piers:
            n = max(1, int(round((s1 - s0) / pier_every)))
            for i in range(0 if not abutments else 1, n + (0 if abutments else 1)):
                self.pier(s0 + (s1 - s0) * i / n, width, kind, deck)
        if abutments:
            for e, d in ((s0, 1), (s1, -1)):
                c, s, side = t.cols(e - 3, e + 3, -width - 2, width + 2)
                y = np.floor(W.rail[c] - 0.31).astype(int) - 3
                lo = W.y_full[c]
                for k in range(0, 60):
                    m = (y - k >= np.minimum(lo, W.open_h[c].astype(int)) - 2)
                    W.put_col(c[m], y[m] - k, deck if not timber else "cobblestone")

    def pier(self, s, width=5, kind="steel", mat="dark_concrete"):
        """One bridge pier from the ground up to the deck."""
        g = self.ground(s, 0)
        W = self.w
        c = W.columns(s - 6, s + 6, -width - 3, width + 3)
        top = int(np.floor(W.rail[c].mean() - 0.31)) - 5
        lo = int(min(W.open_h[c].min(), g)) - 2
        if top - lo < 3:
            return
        f = self.frame(s, 0, level=lo)
        h = top - lo + 1
        if kind == "timber":
            for a in (-1, 1):
                for b in (-width + 1, 0, width - 1):
                    f.beam((a * (1 + h * .06), b * (1 + h * .02), 0), (a, b, h), "creosote_timber")
            for k in range(4, h, 5):
                f.box(-1.6, 1.6, -width, width, k, k + 1, "creosote_timber", only="air")
        elif kind == "steel":
            f.fill(-2.6, 2.6, -width, width, 0, max(4, h // 3), mat)
            for a in (-1.5, 1.5):
                for b in (-width + 1.5, width - 1.5):
                    f.line((a, b, 0), (a, b, h), "i_beam_rusted")
                    f.line((a + .8, b, 0), (a + .8, b, h), "i_beam_rusted", only="air")
            for k in range(h // 3 + 2, h, 4):
                f.line((-1.5, -width + 1, k), (-1.5, width - 1, k), "truss", only="air")
                f.line((1.5, -width + 1, k), (1.5, width - 1, k), "truss", only="air")
                f.line((-1.5, -width + 1, k), (-1.5, width - 1, min(h, k + 4)), "i_beam_rusted", only="air")
            f.fill(-2.2, 2.2, -width, width, h, h + 1, "rusted_panel")
        else:
            f.fill(-2.4, 2.4, -width + 0.4, width - 0.4, 0, h + 1, mat)
            f.fill(-3.4, 3.4, -width - 0.6, width + 0.6, 0, 3, mat)

    def tunnel(self, s0, s1, width=7, height=9, lining="dark_concrete", ribs="dirty_concrete", rib_every=8, floor="dirty_concrete", lamps=16, lamp="emergency_lamp_red", arch=True, portals=(True, True), walk=True):
        """A tunnel through ground marked with t.tunnel(s0, s1). width: half width inside. Rib rings, walkways, cables, lamps every `lamps` blocks and portals.
        The clearance stays free."""
        t, W = self.track(0), self.w
        c, s, side = t.cols(s0, s1, -width - 3, width + 3)
        a = np.abs(side)
        rail = W.rail[c]
        base = np.floor(rail + 0.45).astype(int)
        spring = height - (width * 0.45 if arch else 0)
        roof = np.where(a < width, spring + (np.sqrt(np.clip(1 - (a / width) ** 2, 0, 1)) * width * 0.45 if arch else 0), -9)
        roof = np.maximum(roof, np.where(a < 5.3, 8.6, -9))
        over = W.open_h[c] > base + 2
        tight = a < 4.5 + half_extent(W, c) - 0.05
        for k in range(-3, int(np.ceil(roof.max())) + 4):
            y = base + k
            inside = (a < width) & (k + 0.5 < roof) & (k >= -1)
            shell = ~inside & (a < width + 1.8) & (k + 0.5 < np.maximum(roof, np.where(a < width + 1.8, spring, 0)) + 1.8)
            m = inside & (a >= BED_EDGE)
            W.put_col(c[m & ~tight], y[m & ~tight], 0 if k >= 0 else floor)
            W.put_col(c[m & tight], y[m & tight], 0)
            if k == -1:
                W.put_col(c[m & tight], y[m & tight] - 1, floor)
            m = inside & (a < BED_EDGE) & (k >= 0)
            W.put_col(c[m], y[m], 0)
            m = shell & (over | (k < 0)) & (a >= BED_EDGE if k < 0 else True)
            W.put_col(c[m], y[m], lining)
        # ribs
        n = np.mod(s - s0, rib_every) < 1.1
        for k in range(0, int(np.ceil(roof.max())) + 1):
            m = n & over & (a < width) & ((a > width - 1.0) | (k + 0.5 > np.maximum(roof - 1, 8.4))) & (k + 0.5 < roof) & ~self._clearance_xy(c, base + k)
            W.put_col(c[m], base[m] + k, ribs)
        for g in (1, -1):
            t.line((s0 + 1, g * (width - 0.6), 3), (s1 - 1, g * (width - 0.6), 3), "cable_bundle", joined=True, only="air")
            if lamps:
                for q in np.arange(s0 + lamps / 2 + (lamps / 2 if g < 0 else 0), s1 - 1, lamps):
                    t.lamp(q, g * (width - 0.6), 5, lamp, "wall", "-w" if g > 0 else "+w")
        for e, d, want in ((s0, -1, portals[0]), (s1, 1, portals[1])):
            if want:
                f = self.frame(e, 0, 0)
                f.fill(-1.5, 1.5, -width - 5, width + 5, -3, height + 6, lining, lambda u, w, v: ~((np.abs(w) < width) & (v < np.maximum(np.where(np.abs(w) < 5.3, 8.6, 0), spring + np.sqrt(np.clip(1 - (w / width) ** 2, 0, 1)) * width * 0.45)) & (v > -1)))
                f.fill(-2.2, 2.2, -width - 5.5, width + 5.5, height + 5, height + 6, ribs)
                f.fill(-2.2, 2.2, -5.4, 5.4, height + 1, height + 2, "hazard_panel", only="solid")
        W.y_full[c] = np.where(a < width, base, W.y_full[c])
        lay = np.flatnonzero((np.abs(W.side) < 4.4) & (W.s >= s0 - 2) & (W.s < s1 + 2) & (W.s < LENGTH - 2))
        from .terrain import lay_bed
        lay_bed(W, lay)

    def end_of_line(self, s):
        """Buffer stop across the track."""
        self.track(0).sub(s, 0, 0).prop("buffer_stop", 0, 0, 0, "-u")

    # ---- masts beside the line ----

    def poles(self, s0, s1, side, every=32, h=8, mat="creosote_timber", sag=2.5, broken=0.2, ground=True):
        """Telegraph poles along the line with hanging cables; some have fallen."""
        r = self.rng("poles", s0, side)
        last = None
        t = self.track(0)
        for k in range(int(np.ceil(s0 / every)), int(s1 // every) + 1):
            s = k * every
            f = self.frame(s, side, "ground" if ground else 0)
            q = r.random()
            if q < broken * 0.6:
                f.line((0, 0, 0), (0, 0, 2), mat)
                f.beam((1, 0, 0), (h - 2, 2, 0), mat)
                last = None
                continue
            f.line((0, 0, -1), (0, 0, h), mat)
            f.beam((0, -1, h - 1), (0, 1, h - 1), "spruce_fence", only="air")
            here = f.world(0, 0, h - 1)
            if last is not None and r.random() > broken * 0.5:
                self._cable_world(last, here, sag)
            last = here

    def _cable_world(self, a, b, sag=2.0, mat="cable_bundle"):
        """A hanging cable between two world points."""
        n = int(np.abs(b - a).max() * 4) + 2
        q = np.linspace(0, 1, n)
        p = a + (b - a) * q[:, None]
        p[:, 1] -= sag * 4 * q * (1 - q)
        g = np.floor(p).astype(int)
        g = g[np.r_[True, (np.diff(g, axis=0) != 0).any(1)]]
        i, j = g[:-1], g[1:]
        g = np.concatenate([np.stack([i, np.stack([j[:, 0], i[:, 1], i[:, 2]], 1), np.stack([j[:, 0], i[:, 1], j[:, 2]], 1)], 1).reshape(-1, 3), g[-1:]])
        c = self.w.col(g[:, 0], g[:, 2])
        ok = (c >= 0) & ~self._clearance_xy(c, g[:, 1])
        ok[ok] &= self.w.vox[self.w.at(c[ok], np.clip(g[ok, 1], 0, 255))] == 0
        self.w.put(g[:, 0], g[:, 1], g[:, 2], mat, where=ok)

    def cables(self, a, b, sag=3.0, mat="cable_bundle"):
        """Cables between two lists of world points, for example of two pylons: b.cables(f.pylon(0, 0), g.pylon(0, 0))."""
        for p, q in zip(np.atleast_2d(a), np.atleast_2d(b)):
            self._cable_world(np.asarray(p, float), np.asarray(q, float), sag, mat)


BED_EDGE = 4.4


def _name(i):
    from .states import NAMES
    return NAMES[int(i)]
