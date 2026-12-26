"""Shapes every frame can draw. Box-like functions take ranges (half open); point-like functions name single blocks."""
import numpy as np

from .noise import noise3, rnd
from .states import B, CUSTOM, FALLBACK, KNOWN_PROPS, PARSED, T, VANILLA, _full, has, mix, pick


def _axis_state(mat, axis):
    """Turns a single block with an axis property along `axis` unless the material says otherwise."""
    if isinstance(mat, str) and "[" not in mat and "," not in mat:
        i = B(mat)
        return B(i, axis=axis) if "axis" in PARSED[i][1] and (axis != "y" or "y" in str(PARSED[i][1])) else i
    return mat


NEAREST = {"scrap_planks": "old_planks", "creosote_timber": "old_planks", "broken_concrete": "cracked_concrete", "peeling_plaster": "dirty_concrete", "station_floor": "dirty_concrete",
           "container_red": "rusted_panel", "container_blue": "rusted_panel", "container_green": "rusted_panel", "container_grey": "steel_panel"}


def variant(mat, kind):
    """ "cracked_concrete" -> "cracked_concrete_slab" (or _stairs) when that exists, else None."""
    if not isinstance(mat, str) or "," in mat or "[" in mat:
        return None
    name = mat.split(":")[-1]
    base = {"stone_bricks": "stone_brick", "bricks": "brick", "smooth_quartz": "smooth_quartz"}.get(name, name.replace("_planks", ""))
    for n in (f"{name}_{kind}", f"{base}_{kind}"):
        if n in CUSTOM or n in VANILLA:
            return n
    if name in NEAREST:
        return variant(NEAREST[name], kind)
    return f"{name}_{kind}" if name in FALLBACK and not CUSTOM else None


class Shapes:
    def _h(self):
        return 0.5 if self.square else 0.0

    # ---- solids ----

    def box(self, u0, u1, w0, w1, v0, v1, mat, only=None):
        """A solid box."""
        self.fill(u0, u1, w0, w1, v0, v1, mat, only=only)

    def clear(self, u0, u1, w0, w1, v0, v1):
        """Empties a box."""
        self.fill(u0, u1, w0, w1, v0, v1, 0)

    def shell(self, u0, u1, w0, w1, v0, v1, mat, thick=1.0, floor=None, ceil=None, inside=0):
        """A hollow box: walls of `mat`, optional floor and ceiling. The inside is emptied (inside=None leaves it)."""
        t = max(thick, self.grow() if not self.square else thick)
        if inside is not None:
            self.fill(u0, u1, w0, w1, v0, v1, inside)
        self.fill(u0, u1, w0, w1, v0, v1, mat, lambda u, w, v: (u - u0 < t) | (u1 - u <= t) | (w - w0 < t) | (w1 - w <= t))
        if floor is not None:
            self.fill(u0, u1, w0, w1, v0, v0 + 1, floor)
        if ceil is not None:
            self.fill(u0, u1, w0, w1, v1 - 1, v1, ceil)

    def floor(self, u0, u1, w0, w1, v, mat, thick=1):
        """A floor whose top is at v (people stand at v)."""
        self.fill(u0, u1, w0, w1, v - thick, v, mat)

    def slab(self, u0, u1, w0, w1, v, mat, half="bottom"):
        """Half-height plates in the blocks at v."""
        self.fill(u0, u1, w0, w1, v, v + 1, B(variant(mat, "slab") or mat, type=half))

    def wall(self, p, q, v0, v1, mat, thick=1.0, holes=(), ragged=0.0, seed=0):
        """A straight wall from block p=(u, w) to block q. holes: [(from, to, v0, v1)] openings measured in blocks from p. ragged: how many
        blocks the top edge is broken away."""
        h = self._h()
        a, b = np.array(p, float) + h, np.array(q, float) + h
        d = b - a
        n = max(np.hypot(*d), 1e-6)
        d /= n
        t = max(thick, abs(d[0] * self.dx + d[1] * self.dz) + abs(d[0] * self.dz - d[1] * self.dx)) if hasattr(self, "dx") else max(thick, 1.25)
        r = t / 2 + 0.02
        lo, hi = np.minimum(a, b) - r - 0.5, np.maximum(a, b) + r + 0.5

        def inside(u, w, v):
            along = (u - a[0]) * d[0] + (w - a[1]) * d[1]
            off = np.abs((u - a[0]) * -d[1] + (w - a[1]) * d[0])
            m = (off < r) & (along > -0.51) & (along < n + 0.51)
            for h0, h1, y0, y1 in holes:
                m = m & ~((along >= h0 - 0.5) & (along < h1 - 0.5) & (v > y0) & (v < y1))
            if ragged:
                m = m & (v < v1 - ragged * np.clip(0.9 * (1 + noise3(along, 0 * along, seed + 0.0 * along, 7, seed)) + 0.5 * noise3(along, v, 0 * along, 2.5, seed + 3), 0, 2))
            return m
        self.fill(lo[0], hi[0], lo[1], hi[1], v0, v1, mat, inside)

    def walls(self, points, v0, v1, mat, closed=False, **k):
        """Walls along a list of (u, w) points."""
        pts = list(points) + ([points[0]] if closed else [])
        for i, (p, q) in enumerate(zip(pts, pts[1:])):
            self.wall(p, q, v0, v1, mat, **{**k, "seed": k.get("seed", 0) + i})

    def window(self, u0, u1, w0, w1, v0, v1, mat="industrial_window"):
        """Replaces the solid blocks of a range with panes (or any material; 0 makes a hole)."""
        self.fill(u0, u1, w0, w1, v0, v1, mat, only="solid")

    def windows(self, p, q, v0, v1, width=2, gap=2, mat="industrial_window", start=1, broken=0.3, seed=0):
        """A row of windows in the wall from p to q. A share of them is smashed or empty."""
        h = self._h()
        a, b = np.array(p, float) + h, np.array(q, float) + h
        n = np.hypot(*(b - a))
        d = (b - a) / n
        r = self.rng("windows", p, q, v0, seed)
        t = start
        while t + width <= n + 1 - start + 0.01:
            m = mat if r.random() > broken else ("broken_glass" if r.random() < 0.6 else 0)

            def inside(u, w, v, t=t):
                along = (u - a[0]) * d[0] + (w - a[1]) * d[1]
                return (np.abs((u - a[0]) * -d[1] + (w - a[1]) * d[0]) < 0.95) & (along > t - 0.5) & (along < t + width - 0.5)
            lo, hi = np.minimum(a, b) - 1.5, np.maximum(a, b) + 1.5
            self.fill(lo[0], hi[0], lo[1], hi[1], v0, v1, m, inside, only="solid")
            t += width + gap

    def cylinder(self, u, w, r, v0, v1, mat, hollow=None, axis="v", v=0, length=0):
        """Upright: centre (u, w), radius r, from v0 to v1. hollow: thickness of the shell. axis="u" or "w": lying pipe or tank, its centre line at
        height v, `length` long from u (or w)."""
        if axis == "v":
            def f(a, b, c):
                d = np.hypot(a - u, b - w)
                return (d < r) & (True if hollow is None else d >= r - hollow)
            self.fill(u - r, u + r, w - r, w + r, v0, v1, mat, f)
        else:
            def f(a, b, c):
                d = np.hypot((b - w) if axis == "u" else (a - u), c - v)
                return (d < r) & (True if hollow is None else d >= r - hollow)
            box = (u, u + length, w - r, w + r) if axis == "u" else (u - r, u + r, w, w + length)
            self.fill(*box, np.floor(v - r), np.ceil(v + r), mat, f)

    def ball(self, u, w, v, r, mat, hollow=None, squash=1.0, rough=0.0, only=None, seed=0):
        """Sphere, dome or boulder. squash < 1 makes it flat, rough makes it uneven."""
        def f(a, b, c):
            d = np.sqrt((a - u) ** 2 + (b - w) ** 2 + ((c - v) / squash) ** 2)
            if rough:
                d = d + noise3(a, c, b, max(r * 0.7, 2), seed) * rough * r
            return (d < r) & (True if hollow is None else d >= r - hollow)
        e = r * (1 + rough)
        self.fill(u - e, u + e, w - e, w + e, np.floor(v - e * squash), np.ceil(v + e * squash), mat, f, only=only)

    def cone(self, u, w, r0, r1, v0, v1, mat, hollow=None):
        """Upright, radius r0 at v0 and r1 at v1: chimneys, cooling towers, spoil heaps."""
        def f(a, b, c):
            r = r0 + (r1 - r0) * np.clip((c - v0) / (v1 - v0), 0, 1)
            d = np.hypot(a - u, b - w)
            return (d < r) & (True if hollow is None else d >= r - hollow)
        e = max(r0, r1)
        self.fill(u - e, u + e, w - e, w + e, v0, v1, mat, f)

    def ramp(self, u0, u1, w0, w1, v0, v1, mat, smooth=True):
        """Solid slope along u from height v0 at u0 to v1 at u1, finished with slabs, so it can be walked without jumping up to a slope of 1 in 2."""
        sl = variant(mat, "slab") if smooth else None
        lo = min(v0, v1)

        def height(u):
            return v0 + (v1 - v0) * np.clip((u - u0) / (u1 - u0), 0, 1)
        self.fill(u0, u1, w0, w1, lo - 1, max(v0, v1) + 1, mat, lambda u, w, v: v < (np.floor(height(u) * 2 + 0.5) / 2 if sl else np.round(height(u))))
        if sl:
            self.fill(u0, u1, w0, w1, lo - 1, max(v0, v1) + 1, B(sl, type="bottom"), lambda u, w, v: (np.floor(height(u) * 2 + 0.5) % 2 == 1) & (np.abs(v - np.floor(height(u) * 2 + 0.5) / 2) < 0.1))

    # ---- lines ----

    def points(self, p, q, sag=0.0, joined=True):
        """World blocks along a line between two local blocks, as an array (n, 3)."""
        h = self._h()
        p, q = np.array(p, float) + (h, h, 0.5), np.array(q, float) + (h, h, 0.5)
        n = max(2, int(np.abs(q - p).max() * 4) + 2)
        t = np.linspace(0, 1, n)
        l = p + (q - p) * t[:, None]
        l[:, 2] -= sag * 4 * t * (1 - t)
        g = np.floor(self.world(l[:, 0], l[:, 1], l[:, 2])).astype(int)
        g = g[np.r_[True, (np.diff(g, axis=0) != 0).any(1)]]
        if joined and len(g) > 1:
            a, b = g[:-1], g[1:]
            c1 = np.stack([b[:, 0], a[:, 1], a[:, 2]], 1)
            c2 = np.stack([b[:, 0], a[:, 1], b[:, 2]], 1)
            g = np.concatenate([np.stack([a, c1, c2], 1).reshape(-1, 3), b[-1:]])
            g = g[np.r_[True, (np.diff(g, axis=0) != 0).any(1)]]
        return g

    def line(self, p, q, mat, sag=0.0, joined=False, only=None):
        """Single blocks from block p=(u, w, v) to block q. joined: every block touches the next with a full face (pipes, fences, cables)."""
        g = self.points(p, q, sag, joined)
        x, y, z = g.T
        if only is not None:
            c = self.w.col(x, z)
            m = (c >= 0) & self.b.is_kind(np.maximum(c, 0), y, only)
            x, y, z = x[m], y[m], z[m]
        self.w.put(x, y, z, mat)
        return g

    def beam(self, p, q, mat="i_beam_rusted", thick=1, only=None):
        """A straight member at any angle; blocks with an axis follow it."""
        d = np.abs(self.world(*q) - self.world(*p))
        ax = "xyz"[int(np.argmax(d))]
        m = _axis_state(mat, ax)
        if thick <= 1:
            return self.line(p, q, m, only=only)
        h = self._h()
        a, b = np.array(p, float) + (h, h, .5), np.array(q, float) + (h, h, .5)
        e, n = b - a, np.linalg.norm(b - a)
        e /= n
        r = thick / 2
        lo, hi = np.minimum(a, b) - r - 1, np.maximum(a, b) + r + 1

        def f(u, w, v):
            du, dw, dv = u - a[0], w - a[1], v - a[2]
            t = np.clip(du * e[0] + dw * e[1] + dv * e[2], 0, n)
            return np.maximum(np.maximum(np.abs(du - t * e[0]), np.abs(dw - t * e[1])), np.abs(dv - t * e[2])) < r + 0.01
        self.fill(lo[0], hi[0], lo[1], hi[1], lo[2], hi[2], m, f, only)

    def path(self, points, mat, sag=0.0, joined=True, only=None):
        for p, q in zip(points, points[1:]):
            self.line(p, q, mat, sag, joined, only)

    def pipe(self, points, mat="pipe_rusted", radius=0, valves=0, only=None):
        """A pipe along (u, w, v) points. radius 0: connected pipe blocks; radius >= 1: a big pipe of solid blocks with flanges. valves: every n blocks."""
        if radius >= 1:
            for i, (p, q) in enumerate(zip(points, points[1:])):
                self.beam_round(p, q, radius, mat, flange=8)
            return
        for p, q in zip(points, points[1:]):
            g = self.line(p, q, mat, joined=True, only=only)
            if valves and has("pipe_valve"):
                for k in range(valves // 2, len(g) - 1, valves):
                    d = g[k + 1] - g[k - 1]
                    if d[1] == 0 and (d[0] == 0 or d[2] == 0):
                        self.w.put(*[np.array([t]) for t in g[k]], B("pipe_valve", facing="north" if d[2] == 0 else "east"))

    def beam_round(self, p, q, r, mat, flange=0, hollow=None):
        """A round member of radius r between two points."""
        h = self._h()
        a, b = np.array(p, float) + (h, h, .5), np.array(q, float) + (h, h, .5)
        e, n = b - a, max(np.linalg.norm(b - a), 1e-6)
        e /= n
        rr = r + (0.75 if flange else 0)
        lo, hi = np.minimum(a, b) - rr - 1, np.maximum(a, b) + rr + 1

        def f(u, w, v):
            du, dw, dv = u - a[0], w - a[1], v - a[2]
            t = du * e[0] + dw * e[1] + dv * e[2]
            k = np.clip(t, 0, n)
            d = np.sqrt((du - k * e[0]) ** 2 + (dw - k * e[1]) ** 2 + (dv - k * e[2]) ** 2)
            m = d < r + 0.05
            if flange:
                m = m | ((d < rr) & (np.mod(t, flange) < 1.0) & (t > 0) & (t < n))
            return m & (True if hollow is None else d >= r - hollow)
        self.fill(lo[0], hi[0], lo[1], hi[1], lo[2], hi[2], mat, f)

    def cable(self, p, q, sag=2.0, mat="cable_bundle"):
        """A hanging cable. It never replaces solid blocks."""
        self.line(p, q, mat, sag, joined=True, only="air")

    def truss(self, p, q, height=2, chord="i_beam_rusted", web="truss"):
        """A lattice girder between two blocks: its lower chord starts at p, the upper chord lies `height` above."""
        (u0, w0, v0), (u1, w1, v1) = p, q
        for k in range(1, height):
            self.line((u0, w0, v0 + k), (u1, w1, v1 + k), web)
        self.beam((u0, w0, v0), (u1, w1, v1), chord)
        self.beam((u0, w0, v0 + height), (u1, w1, v1 + height), chord)

    def fence(self, points, height=3, mat="chainlink_fence", v=0, posts=6, post="i_beam", torn=0.25, wire=False, ground=False):
        """A fence along (u, w) points. torn: share of damaged pieces. wire: razor wire on top. ground: follow the terrain."""
        r = self.rng("fence", points[0], points[-1])
        for i, ((u0, w0), (u1, w1)) in enumerate(zip(points, points[1:])):
            g = self.points((u0, w0, v), (u1, w1, v), joined=True)
            x, y, z = g.T
            if ground:
                c = self.w.col(x, z)
                y = np.where(c >= 0, self.w.y_full[np.maximum(c, 0)], y)
            n = np.arange(len(x))
            hurt = noise3(x, 0 * x, z, 5, 17) > 1 - 2 * torn
            for k in range(height):
                m = pick(mat, x, y + k, z)
                gone = hurt & (noise3(x, y + k, z, 2.2, 18) > 0.35)
                m = np.where(hurt, B("chainlink_torn") if "chainlink" in str(mat) else m, m)
                self.w.put(x, y + k, z, m, where=~gone)
                if posts:
                    p = n % posts == 0
                    self.w.put(x[p], y[p] + k, z[p], B(post))
            if wire and has("razor_wire"):
                face, turn = self.heading8(np.degrees(np.arctan2(z[-1] - z[0], x[-1] - x[0])) + 90 if len(x) > 1 else 0)
                self.w.put(x, y + height, z, B("razor_wire", facing=face, turn=turn), where=~hurt)

    # ---- steps, ladders, walkways ----

    def stairs(self, u, w, v, rise, width=2, look="+u", mat="cracked_concrete", solid=True, clear=3):
        """Steps that climb `rise` blocks from the floor at v. u, w: the first block at the foot (the right-hand one, seen going up). In square frames
        one block per step with real stairs; in turned frames slabs, two blocks per step. Returns the local (u, w, v) of the first block on top."""
        d = {"+u": (1, 0), "-u": (-1, 0), "+w": (0, 1), "-w": (0, -1)}[look]
        l = (-d[1], d[0])  # left of the climbing direction, in (u, w) with w to the left: turn +90
        st, sl = variant(mat, "stairs"), variant(mat, "slab")
        h = self._h()
        if self.square and st:
            face = self.face(look, u)
            for i in range(rise):
                a = (u + d[0] * i, w + d[1] * i)
                cells = np.array([(a[0] + l[0] * k, a[1] + l[1] * k) for k in range(width)])
                self.set(cells[:, 0], cells[:, 1], np.full(width, v + i), B(st, facing=face))
                if clear:
                    for c in range(1, clear + 1):
                        self.set(cells[:, 0], cells[:, 1], np.full(width, v + i + c), 0)
                for j in range(i) if solid else ([i - 1] if i else []):
                    self.set(cells[:, 0], cells[:, 1], np.full(width, v + j), mat if solid else B(st, facing=self.face({"+u": "-u", "-u": "+u", "+w": "-w", "-w": "+w"}[look], u), half="top"))
            end = (u + d[0] * rise, w + d[1] * rise, v + rise)
        else:
            n = rise * 2
            c0 = np.array([u + h, w + h], float)

            def loc(a, b_):
                return (a - c0[0]) * d[0] + (b_ - c0[1]) * d[1] + 0.5, (a - c0[0]) * l[0] + (b_ - c0[1]) * l[1] + 0.5
            far = c0 + np.array(d) * n + np.array(l) * width
            lo, hi = np.minimum(c0, far) - 1.5, np.maximum(c0, far) + 1.5

            def zone(a, b_):
                t, q = loc(a, b_)
                return (t >= 0) & (t < n) & (q >= -0.2) & (q < width + 0.2), np.clip(np.floor(t) + 1, 1, n)
            self.fill(lo[0], hi[0], lo[1], hi[1], v, v + rise + (clear or 0) + 1, 0, lambda a, b_, y: zone(a, b_)[0] & (y > v + zone(a, b_)[1] / 2) & (y < v + zone(a, b_)[1] / 2 + (clear or 0) + 0.6))
            self.fill(lo[0], hi[0], lo[1], hi[1], v, v + rise, mat, lambda a, b_, y: zone(a, b_)[0] & (y < v + np.floor(zone(a, b_)[1] / 2)) & (True if solid else y > v + zone(a, b_)[1] / 2 - 2))
            self.fill(lo[0], hi[0], lo[1], hi[1], v, v + rise, B(sl, type="bottom") if sl else mat, lambda a, b_, y: zone(a, b_)[0] & (zone(a, b_)[1] % 2 == 1) & (np.abs(y - 0.5 - v - np.floor(zone(a, b_)[1] / 2)) < 0.1))
            end = (u + d[0] * n, w + d[1] * n, v + rise)
        return end

    def ladder(self, u, w, v0, v1, look="-u", mat="steel_ladder", back=None):
        """Rungs from v0 to v1. look: the side people climb on; the wall is behind it. back: material for a post behind the ladder."""
        face = self.face(look, u)
        from .builder import STEP
        h = self._h()
        p = np.floor(self.world(u + h, w + h, v0)).astype(int)
        y = np.arange(int(p[1]), int(p[1]) + int(v1 - v0))
        self.w.put(np.full(len(y), p[0]), y, np.full(len(y), p[2]), B(mat, facing=face))
        if back:
            dx, _, dz = STEP[face]
            self.w.put(np.full(len(y), p[0] - dx), y, np.full(len(y), p[2] - dz), back)

    def _mask_cells(self, cells):
        """World blocks (x, z) of several rectangles (u0, u1, w0, w1) as column numbers."""
        cs = [self.cols(*r)[0] for r in cells]
        return np.unique(np.concatenate(cs)) if cs else np.zeros(0, int)

    def railing(self, u0, u1, w0, w1, v, sides="+u-u+w-w", gaps=(), mat="railing", also=()):
        """Handrails on the outer edges of a rectangle, standing at v. sides: which edges. gaps: rectangles left open. also: rectangles that belong
        to the same floor, so no rail between them."""
        c, u, w = self.cols(u0, u1, w0, w1)
        floor = set(self._mask_cells([(u0, u1, w0, w1), *also]).tolist())
        for g in gaps:
            gc, gu, gw = self.cols(*g)
            k = ~np.isin(c, gc)
            c, u, w = c[k], u[k], w[k]
        W = self.w
        bits = np.zeros(len(c), int)
        from .builder import STEP
        for q, name in enumerate(("north", "east", "south", "west")):
            dx, _, dz = STEP[name]
            x, z = W.x[c] + dx, W.z[c] + dz
            out = ~np.isin(W.col(x, z), list(floor))
            # which local side does the neighbour lie on?
            if hasattr(self, "dx") and not hasattr(self, "dy"):
                du, dw = dx * self.dx + dz * self.dz, dx * self.dz - dz * self.dx
                nu, nw = u + du, w + dw
            else:
                from .track import nearest
                nu, nw, _ = nearest(x + 0.5, z + 0.5)
            hit = np.zeros(len(c), bool)
            if "+u" in sides: hit |= nu >= u1
            if "-u" in sides: hit |= nu < u0
            if "+w" in sides: hit |= nw >= w1
            if "-w" in sides: hit |= nw < w0
            bits |= (out & hit).astype(int) << q
        y = self.base(c) + v
        if has(mat) and CUSTOM[mat]["kind"] == "edge":
            for b in np.unique(bits[bits > 0]):
                m = bits == b
                W.put_col(c[m], y[m], B(mat, north=bool(b & 1), east=bool(b & 2), south=bool(b & 4), west=bool(b & 8)))
        else:
            m = bits > 0
            W.put_col(c[m], y[m], mat)

    def catwalk(self, u0, u1, w0, w1, v, rail="+u-u+w-w", gaps=(), mat="steel_grating", hang=None, posts=None, every=6, also=()):
        """A walkway of grating; people stand at v. hang: height of the ceiling it hangs from. posts: height of the ground its posts stand on (use
        "ground" for the terrain)."""
        self.fill(u0, u1, w0, w1, v - 1, v, B(mat, half="top"))
        self.fill(u0, u1, w0, w1, v, v + 3, 0, only="air")
        if rail:
            self.railing(u0, u1, w0, w1, v, rail, gaps, also=also)
        long_u = u1 - u0 >= w1 - w0
        n = np.arange(0, max(u1 - u0, w1 - w0), every)
        for t in n:
            for e in (0, 1):
                p = (u0 + t, (w0, w1 - 1)[e]) if long_u else ((u0, u1 - 1)[e], w0 + t)
                if hang is not None:
                    self.line((*p, v - 1), (*p, hang - 1), "chain" if hang - v > 1 else "i_beam")
                if posts is not None:
                    self.post(*p, v - 1, posts)

    def post(self, u, w, top, bottom="ground", mat="i_beam_rusted"):
        """A column from the floor below up to height `top`."""
        lo = int(self.floor_at(u, w, top - 1)) if bottom == "ground" else bottom
        if lo < top:
            self.line((u, w, lo), (u, w, top - 1), mat)

    # ---- roofs ----

    def roof(self, u0, u1, w0, w1, v, rise, mat="corrugated_rust", kind="gable", ridge="u", thick=1, overhang=0, gable=None, open_ends=False):
        """kind: "gable", "shed" (one slope, high at +w), "arch" or "saw" (factory teeth 6 blocks wide). v: height of the eaves. gable: material that
        closes the ends. Finished with slabs."""
        o = overhang
        half = (w1 - w0) / 2 if ridge == "u" else (u1 - u0) / 2
        mid = (w0 + w1) / 2 if ridge == "u" else (u0 + u1) / 2

        def height(u, w):
            q = (w if ridge == "u" else u) - mid
            if kind == "gable": h = rise * (1 - np.abs(q) / half)
            elif kind == "shed": h = rise * (q / half + 1) / 2
            elif kind == "arch": h = rise * np.sqrt(np.clip(1 - (q / (half + 0.3)) ** 2, 0, 1))
            else: h = rise * (np.mod(u if ridge == "u" else w, 6) / 6)
            return np.floor((v + 0.5 + h) * 2) / 2
        sl = variant(mat, "slab")
        a = (u0 - (o if ridge == "w" else 0), u1 + (o if ridge == "w" else 0), w0 - (o if ridge == "u" else 0), w1 + (o if ridge == "u" else 0)) if kind != "saw" else (u0, u1, w0, w1)
        lo, hi = int(np.floor(v - max(2, 2 * o * rise / half))) - 1, int(np.ceil(v + rise)) + 2
        steep = max(1, int(np.ceil(rise / half))) if kind in ("gable", "shed") else 3 if kind == "arch" else 2
        if gable:
            self.fill(u0, u1, w0, w1, v, hi, gable, lambda u, w, y: (y < height(u, w)) & ((u - u0 < 1.0 * self.grow()) | (u1 - u <= 1.0 * self.grow()) if ridge == "u" else (w - w0 < self.grow()) | (w1 - w <= self.grow())))

        def body(u, w, y):
            h = height(u, w)
            top = np.floor(h)
            t = thick
            if steep > 1:  # close the risers
                n = np.minimum(np.floor(height(u + .7, w + .7)), np.floor(height(u - .7, w - .7)))
                n = np.minimum(n, np.minimum(np.floor(height(u + .7, w - .7)), np.floor(height(u - .7, w + .7))))
                t = np.maximum(thick, np.minimum(top - n, 4))
            return (y < top) & (y > top - t)
        self.fill(*a, lo, hi, mat, body)
        if sl:
            self.fill(*a, lo, hi, B(sl, type="bottom"), lambda u, w, y: (height(u, w) % 1 == 0.5) & (np.abs(y - 0.5 - np.floor(height(u, w))) < 0.1))
        else:
            self.fill(*a, lo, hi, mat, lambda u, w, y: (height(u, w) % 1 == 0.5) & (np.abs(y - 0.5 - np.floor(height(u, w))) < 0.1))

    # ---- fittings ----

    def scenery(self, kind, u, w, v=0, look=None, **extra):
        """Living scenery drawn by fx (docs/reference/fx-contracts.md): lamp, searchlight, beacon, fire, smokestack, machine, arc, steam, explosion.
        extra: scale, color="#ff8040", radius, group, on, and the keys of the kind. Goes to route/scenery.json; no block is placed."""
        h = self._h()
        p = self.world(u + h, w + h, v)
        extra = {k: int(q) if isinstance(q, bool) and k != "on" else q for k, q in extra.items()}  # the game reads numbers here
        item = dict(kind=kind, pos=[round(float(q), 2) for q in p], **extra)
        if look is not None:
            item["yaw"] = round((self.heading(look, u) - 90 + 180) % 360 - 180, 1)
        self.b.items.append(item)

    def heading8(self, angle):
        """(facing, turn) of a world angle for props that turn in steps of 22.5 degrees."""
        i = int(round(((angle + 90) % 360) / 22.5)) % 16  # north = 0, clockwise
        return ("north", "east", "south", "west")[i // 4], i % 4

    def prop(self, name, u, w, v=0, look="+u", mode=None, variant=None, spread=0.0, only_free=False):
        """One of the map's props, also those of many blocks. look: where its front points; most turn in steps of 22.5 degrees. mode: "on", "off", "fault".
        variant: number, or None for a random one. spread: random extra turn in degrees. Returns True when it was placed."""
        if name not in CUSTOM:
            if name in VANILLA:
                self.set(u, w, v, name)
                return True
            if CUSTOM:
                _full(name)  # raises with suggestions
            return False
        d = CUSTOM[name]
        r = self.rng("prop", name, round(float(u), 1), round(float(w), 1), int(v))
        angle = self.heading(look, u) + (r.uniform(-spread, spread) if spread else 0)
        face, turn = self.heading8(angle)
        if "turns" not in d:
            face, turn = ("north", "east", "south", "west")[int(round(((angle + 90) % 360) / 90)) % 4], 0
        props = {"facing": face}
        if "turns" in d: props["turn"] = turn
        var = 0
        if "variants" in d:
            var = int(r.integers(d["variants"])) if variant is None else variant
            props["variant"] = var
        if "modes" in d and mode is not None:
            props["mode"] = mode
        h = self._h()
        x, y, z = np.floor(self.world(u + h, w + h, v + 1e-6)).astype(int)
        cells = d["cells"][f"{turn}/{var}" if "variants" in d else str(turn)]
        o = np.array([c[0] for c in cells])
        ox, oz = {"north": (o[:, 0], o[:, 2]), "east": (-o[:, 2], o[:, 0]), "south": (-o[:, 0], -o[:, 2]), "west": (o[:, 2], -o[:, 0])}[face]
        X, Y, Z = x + ox, y + o[:, 1], z + oz
        now = self.w.get(X, Y, Z)
        boxed = np.array([bool(c[1]) for c in cells]) | (np.abs(o).sum(1) == 0)
        if only_free and (T.solid[now] & boxed).any():
            return False
        many = d.get("parts", 1) > 1
        ids = np.array([B(name, **props, **({"part": i} if many else {})) for i in range(len(cells))], np.uint16)
        put = boxed | ~T.solid[now]  # empty corners of a wreck do not eat walls
        put &= (Y >= y) | ~T.solid[now]
        if self.w.col(X, Z).min() >= 0:  # a prop is placed whole or not at all
            self.w.put(X[put], Y[put], Z[put], lambda *_: ids[put])
        return True

    def lamp(self, u, w, v=0, kind="emergency_lamp_flicker", on="floor", look="+u", mode="on"):
        """A light. on: "floor", "ceiling" or "wall" (look: away from the wall). Kinds: emergency_lamp_flicker, emergency_lamp_red, warning_beacon_spin,
        warning_beacon_red, tube_light, work_light, flood_light, or a vanilla block such as "lantern"."""
        d = CUSTOM.get(name := kind)
        if d and d["kind"] == "mounted":
            f = {"floor": "up", "ceiling": "down"}.get(on) or self.face(look, u)
            if mode not in d["modes"]:
                mode = "on"
            self.set(u, w, v, B(name, facing=f, mode=mode))
        elif d:
            self.prop(name, u, w, v, look, mode if mode in d.get("modes", ()) else None)
        else:
            i = B(name)
            p = PARSED[i][1]
            if "hanging" in p:
                i = B(i, hanging=on == "ceiling")
            elif "facing" in p:
                i = B(i, facing={"floor": "up", "ceiling": "down"}.get(on) or self.face(look, u))
            self.set(u, w, v, i)

    def sign(self, u, w, v, text, look="+u", kind="wall", wood="dark_oak", color="black", glow=False, back=None):
        """A sign that can be read. text: up to 4 lines. kind: "wall" (look away from the wall), "post" or "hanging"."""
        import json
        lines = [text] if isinstance(text, str) else list(text)
        msg = [json.dumps({"text": t}) for t in (lines + [""] * 4)[:4]]
        side = {"messages": msg, "color": color, "has_glowing_text": bool(glow)}
        blank = {"messages": ['""'] * 4, "color": "black", "has_glowing_text": False}
        other = blank if back is None else dict(side, messages=[json.dumps({"text": t}) for t in (list(back) + [""] * 4)[:4]])
        if kind == "wall":
            st = B(f"{wood}_wall_sign", facing=self.face(look, u))
        else:
            rot = int(round(((self.heading(look, u) - 90) % 360) / 22.5)) % 16
            st = B(f"{wood}_sign", rotation=rot) if kind == "post" else B(f"{wood}_hanging_sign", rotation=rot, attached=True)
        self.set(u, w, v, st, id="hanging_sign" if kind == "hanging" else "sign", front_text=side, back_text=other, is_waxed=True)

    def container(self, u, w, v, block="barrel", items=(), look="+u", name=None):
        """A vanilla container with things in it: items = [("minecraft:bread", 3), ...]."""
        from . import nbt
        i = B(block)
        p = PARSED[i][1]
        if "facing" in p:
            f = self.face(look, u)
            i = B(i, facing=f)
        r = self.rng("items", round(float(u), 1), round(float(w), 1), int(v))
        slots = r.permutation(27)
        data = {"id": PARSED[i][0], "Items": [{"Slot": nbt.b(int(s)), "id": n, "count": c} for s, (n, c) in zip(slots, items)]}
        if name:
            data["CustomName"] = f'{{"text":"{name}"}}'
        self.set(u, w, v, i, **data)

    def head(self, u, w, v, kind="skeleton_skull", look="+u"):
        """A skull on the floor."""
        self.set(u, w, v, B(kind, rotation=int(round(((self.heading(look, u) - 90) % 360) / 22.5)) % 16), id="skull")

    def door(self, u, w, v=0, look="+u", kind="bunker_door", open=False, hinge="left"):
        """A door of two blocks. look: the side it opens towards."""
        f = self.face(look, u)
        for k, half in enumerate(("lower", "upper")):
            self.set(u, w, v + k, B(kind, facing=f, half=half, open=open, hinge=hinge))

    def decal(self, u, w, v, name, on="down", variant=None):
        """A flat stain, poster or sign in the block (u, w, v). on: the side of the surface it sticks to ("down" = floor, "up", or a local direction)."""
        d = CUSTOM.get(name)
        side = on if on in ("up", "down") else self.face(on, u)
        if d and d["kind"] == "prop":  # posters, graffiti and signs: their back is against the surface
            back = {"north": "south", "south": "north", "east": "west", "west": "east"}[side]
            r = self.rng("decal", name, round(float(u), 1), round(float(w), 1), int(v))
            var = int(r.integers(d["variants"])) if variant is None else variant
            self.set(u, w, v, B(name, facing=back, variant=var))
            return
        now = int(np.ravel(self.get(u, w, v))[0])
        have = PARSED[now] if now and PARSED[now][0].endswith(":" + name) else None
        i = B(now, **{side: "true"}) if have else B(name, **{side: "true"})
        self.set(u, w, v, i, only="air" if not have else None)
