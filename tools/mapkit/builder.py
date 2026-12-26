"""Builder: what a part function receives as `b`. Frames: local coordinates in which everything is placed.

A frame has three axes: u forward, w to the left, v up. v = 0 is the first block above the floor. Ranges are half open: box(0, 5, 0, 3, 0, 2)
is 5 long, 3 wide and 2 high. In the track frame b.track() u is s and w is side, and everything follows the curve.
"""
import zlib

import numpy as np

from . import joints, track
from .noise import noise2, noise3, rnd
from .states import B, GATES, NAMES, PARSED, S, T, mix, pick, where_name
from .buildings import Buildings
from .decay import Decay
from .nature import Nature
from .shapes import Shapes

CARDINAL = {(1, 0): "east", (-1, 0): "west", (0, 1): "south", (0, -1): "north"}
STEP = {"east": (1, 0, 0), "west": (-1, 0, 0), "south": (0, 0, 1), "north": (0, 0, -1), "up": (0, 1, 0), "down": (0, -1, 0)}


def cardinal(dx, dz):
    return CARDINAL[(int(np.sign(dx)), 0) if abs(dx) >= abs(dz) else (0, int(np.sign(dz)))]


class Frame(Shapes, Buildings, Decay):
    """Straight coordinates at any angle. Made by b.frame(...)."""

    def __init__(self, b, x, z, y, angle, s=0.0):
        """angle: direction of +u in degrees, 0 = east (+x), positive turns right (towards +z)."""
        self.b, self.w = b, b.w
        a = np.radians(angle)
        self.dx, self.dz = float(np.round(np.cos(a), 12)), float(np.round(np.sin(a), 12))
        self.angle = angle
        self.square = abs(self.dx * self.dz) < 1e-9
        self.x, self.z = (float(np.floor(x)), float(np.floor(z))) if self.square else (float(x), float(z))
        self.y, self.s0 = int(y), s

    # ---- coordinates ----

    def world(self, u, w, v=0.0):
        """World position (x, y, z) of a local position; arrays allowed."""
        u, w, v = np.broadcast_arrays(*(np.asarray(q, float) for q in (u, w, v)))
        return np.stack([self.x + u * self.dx + w * self.dz, self.y + v, self.z + u * self.dz - w * self.dx], -1)

    def cols(self, u0, u1, w0, w1):
        """Block columns whose centre lies in the rectangle: (column numbers, u, w)."""
        u0, u1, w0, w1 = min(u0, u1), max(u0, u1), min(w0, w1), max(w0, w1)
        p = self.world(np.array([u0, u0, u1, u1]), np.array([w0, w1, w0, w1]))
        x0, z0 = np.floor(p[:, [0, 2]].min(0) - 0.5).astype(int)
        x1, z1 = np.ceil(p[:, [0, 2]].max(0) + 0.5).astype(int)
        if x1 - x0 > 1200 or z1 - z0 > 1200:
            raise ValueError("a straight frame should not reach further than 1200 blocks; use b.track()")
        x, z = np.meshgrid(np.arange(x0, x1), np.arange(z0, z1), indexing="ij")
        x, z = x.ravel(), z.ravel()
        qx, qz = x + 0.5 - self.x, z + 0.5 - self.z
        u, w = qx * self.dx + qz * self.dz, qx * self.dz - qz * self.dx
        e = 1e-6
        m = (u >= u0 - e) & (u < u1 - e) & (w >= w0 - e) & (w < w1 - e)
        c = self.w.col(x[m], z[m])
        k = c >= 0
        return c[k], u[m][k], w[m][k]

    def base(self, c):
        """World height of v = 0 per column."""
        return np.full(len(c), self.y)

    def turn_of(self, u=0.0):
        return self.angle

    def face(self, look, u=0.0):
        """Nearest compass word for a local direction: "+u", "-u", "+w", "-w", "up", "down" or degrees to the right of +u."""
        if look in STEP:
            return look
        a = np.radians(self.heading(look, u))
        return cardinal(np.cos(a), np.sin(a))

    def heading(self, look, u=0.0):
        """World angle (0 = east, clockwise) of a local direction."""
        if look in ("north", "east", "south", "west"):
            return {"east": 0, "south": 90, "west": 180, "north": 270}[look]
        off = {"+u": 0, "-u": 180, "+w": -90, "-w": 90}.get(look, look)
        return (self.turn_of(u) + float(off)) % 360

    def axis(self, along="u", u=0.0):
        """x, y or z for blocks with an axis."""
        return "y" if along == "v" else "x" if self.face("+" + along, u) in ("east", "west") else "z"

    def grow(self):
        """Blocks needed so that a wall across this angle has no gaps between corners."""
        return abs(self.dx) + abs(self.dz)

    def sub(self, u=0.0, w=0.0, v=0, turn=0.0):
        """Another frame at a place in this one, turned right by `turn` degrees."""
        p = self.world(u, w, v)
        x, z = p[0], p[2]
        angle = self.turn_of(u) + turn
        f = Frame(self.b, x, z, int(round(p[1])), angle, self.s0)
        if self.square and f.square:
            # keep whole blocks: the corner of the block the new axes start in
            e = 1e-3
            f.x, f.z = round(x + e * 0), round(z + e * 0)
        return f

    def rng(self, *key):
        """Random numbers that depend on the place and the key only."""
        return self.b.rng(int(self.x), int(self.z), int(self.y), *key)

    # ---- the basic brush ----

    def fill(self, u0, u1, w0, w1, v0, v1, mat, where=None, only=None):
        """Everything in a box where `where(u, w, v)` is true (positions of block centres, arrays). only: "air", "built", "ground" or a name pattern."""
        c, u, w = self.cols(u0, u1, w0, w1)
        if not len(c):
            return
        v = np.arange(int(np.floor(min(v0, v1))), int(np.ceil(max(v0, v1))))
        c, u, w = c[:, None], u[:, None], w[:, None]
        y = self.base(c[:, 0])[:, None] + v
        m = np.ones(y.shape, bool) if where is None else np.broadcast_to(where(u, w, v + 0.5), y.shape).copy()
        c = np.broadcast_to(c, y.shape)
        if only is not None:
            m &= self.b.is_kind(c, y, only)
        self.w.put_col(c[m], y[m], mat)

    def set(self, u, w, v, mat, only=None, **data):
        """Single blocks. u, w, v name the block that contains the point (add 0.5 for its centre in turned frames)."""
        half = 0.5 if self.square else 0.0
        p = np.floor(self.world(np.asarray(u, float) + half, np.asarray(w, float) + half, np.asarray(v, float) + 1e-6)).astype(int)
        if data:
            self.w.place(*p.reshape(-1, 3)[0], mat, **data)
            return
        x, y, z = p[..., 0], p[..., 1], p[..., 2]
        if only is not None:
            c = self.w.col(x, z)
            m = (c >= 0) & self.b.is_kind(np.maximum(c, 0), y, only)
            x, y, z = x[m], y[m], z[m]
        self.w.put(x, y, z, mat)

    def get(self, u, w, v):
        half = 0.5 if self.square else 0.0
        p = np.floor(self.world(np.asarray(u, float) + half, np.asarray(w, float) + half, np.asarray(v, float) + 1e-6)).astype(int)
        return self.w.get(p[..., 0], p[..., 1], p[..., 2])

    def floor_at(self, u, w, v=60):
        """Local height of the first free space above the highest solid block below v."""
        p = self.world(np.asarray(u, float) + (0.5 if self.square else 0), np.asarray(w, float) + (0.5 if self.square else 0), v)
        c = self.w.col(np.floor(p[..., 0]).astype(int), np.floor(p[..., 2]).astype(int))
        return self.b.floor(np.atleast_1d(c), np.atleast_1d(np.floor(p[..., 1]).astype(int))).reshape(np.shape(c)) - self.y

    def anchor(self, name, u, w, v=0, look=None, box=None):
        """Says where an anchor of docs/ANCHORS.md really is. look: direction it faces. box: (width, height, length) if it changed."""
        half = 0.5 if self.square else 0
        p = self.world(u + half, w + half, v)
        self.b.set_anchor(name, p, None if look is None else self.heading(look, u), box)


class TrackFrame(Frame):
    """Coordinates along the curve: u = s, w = side, v above rail top + dy, rounded to whole blocks: a floor at v = 0 lies 0.55 below to 0.45
    above that, which the doors of the train can reach."""

    def __init__(self, b, dy=0.0, level=None):
        self.b, self.w, self.dy, self.level = b, b.w, dy, level
        self.square = False
        self.s0 = 0.0
        self.x = self.z = self.y = 0

    def world(self, u, w, v=0.0):
        u, w, v = np.broadcast_arrays(*(np.asarray(q, float) for q in (u, w, v)))
        p = track.point_at(u, w, 0)
        p[..., 1] = self._floor(p[..., 1]) + v
        return p

    def _floor(self, rail):
        return np.floor(rail + self.dy + 0.45) if self.level is None else np.full(np.shape(rail), float(self.level))

    def cols(self, u0, u1, w0, w1):
        c = self.w.columns(min(u0, u1), max(u0, u1), min(w0, w1), max(w0, w1))
        return c, self.w.s[c].astype(float), self.w.side[c].astype(float)

    def base(self, c):
        return self._floor(self.w.rail[c]).astype(int)

    def turn_of(self, u=0.0):
        t = track.tangent_at(u)
        return float(np.degrees(np.arctan2(t[1], t[0])))

    def grow(self):
        return 1.25

    def sub(self, u=0.0, w=0.0, v=0, turn=0.0):
        """A straight frame at (s, side): its u axis follows the track there."""
        p = self.world(u, w, v)
        return Frame(self.b, p[0], p[2], int(round(p[1])), self.turn_of(u) + turn, u)

    def rng(self, *key):
        return self.b.rng(*key)


class Builder(Nature):
    def __init__(self, w, zone):
        self.w, self.zone = w, zone
        self.anchors = {}
        self.items = []          # living scenery for fx
        self.notes = []          # (kind, data) for the checks
        self.part = ("", 0, 0)
        self._kinds = {}

    def start(self, name, s0, s1):
        self.part = (name, s0, s1)

    def keep_ground(self):
        """Remembers the ground at the borders of the zone, to tell later what was built there."""
        w, z = self.w, self.zone
        s = w.s.reshape(w.n, 256)
        self.border = np.flatnonzero((s.min(1) < z.s0 + 80) | (s.max(1) >= z.s1 - 80))
        self.before = w.vox.reshape(w.n, -1)[self.border].copy()

    # ---- frames ----

    def track(self, dy=0.0, level=None):
        """Coordinates that follow the rails: u = s, w = side. dy = floor height above the rail top. level: fixed world height instead."""
        return TrackFrame(self, dy, level)

    def frame(self, s, side=0.0, dy=0.0, turn="track", level=None):
        """Straight coordinates at a place beside the line. dy: floor above the rail top, or "ground". turn: "track" (+u along the rails), "grid"
        (the nearest compass direction: clean walls and stairs) or degrees to the right of the track direction. level: world height of the floor."""
        p = track.point_at(s, side)
        t = track.tangent_at(s)
        angle = float(np.degrees(np.arctan2(t[1], t[0])))
        if turn == "grid":
            angle = round(angle / 90) * 90.0
        elif isinstance(turn, str) and turn.startswith("grid"):  # "grid+90"
            angle = round(angle / 90) * 90.0 + float(turn[4:])
        elif turn != "track":
            angle += float(turn)
        if level is not None:
            y = level
        elif dy == "ground":
            y = self.ground(s, side)
        else:
            y = int(np.floor(p[1] + dy + 0.45))
        return Frame(self, p[0], p[2], y, angle, s)

    def at(self, name, turn="track"):
        """A frame at the planned place of an anchor: (0, 0, 0) is the anchor."""
        from . import anchors
        a = anchors.plan()[name]
        return self.frame(a["s"], a["side"], a["dy"], turn)

    def set_anchor(self, name, p, heading=None, box=None):
        from . import anchors
        if name not in anchors.plan():
            raise KeyError(f"No anchor '{name}' in docs/ANCHORS.md, missions-zones-anchors.md or mapkit-ch8.md (docs/reference)")
        s, side, _ = track.nearest(np.array([p[0]]), np.array([p[2]]))
        o = dict(s=round(float(s[0]), 2), side=round(float(side[0]), 2), dy=round(float(p[1] - track.rail_y(s[0])), 3))
        if heading is not None:
            o["facing"] = round((heading - 90 + 180) % 360 - 180, 1)  # Minecraft yaw: 0 is south
        if box is not None:
            o["box"] = list(box)
        self.anchors[name] = o

    # ---- the ground ----

    def ground(self, s, side=0.0):
        """World height of the first free block above the ground at (s, side), as designed by the zone's ground functions."""
        p = np.floor(track.point_at(s, side)).astype(int)
        c = self.w.col(p[..., 0], p[..., 2])
        y = np.where(c >= 0, self.w.y_full[np.maximum(c, 0)], np.floor(track.rail_y(s) - 1))
        return int(y) if np.ndim(y) == 0 else y.astype(int)

    def floor(self, c, y):
        """Height of the first free block at or below y + 1 with something solid under it, per column."""
        y = np.broadcast_to(np.asarray(y), np.shape(c)).copy()
        c = np.asarray(c)
        live = c >= 0
        solid = T.solid
        for _ in range(130):
            m = live & (y > 0)
            m[m] = ~solid[self.w.vox[self.w.at(c[m], np.minimum(y[m] - 1, 255))]]
            if not m.any():
                break
            y[m] -= 1
            live = m
        return y

    def is_kind(self, c, y, only):
        """Mask of voxels: "air", "solid", "built" (not ground), "ground", or a regular expression on block names."""
        ok = (y >= 0) & (y < 256)
        v = self.w.vox[self.w.at(c, np.where(ok, y, 0))]
        if only == "air":
            return ok & (v == 0)
        if only == "solid":
            return ok & T.solid[v]
        if only == "built":
            return ok & (v != 0) & (y >= self.w.y_full[c])
        if only == "ground":
            return ok & (v != 0) & (y < self.w.y_full[c])
        k = self._kinds.get(only)
        if k is None or len(k) < len(NAMES):
            k = self._kinds[only] = where_name(only)
        return ok & k[v]

    def rng(self, *key):
        """A numpy random generator that depends on the zone, the part and the key only."""
        text = repr((self.zone.name, self.zone.seed, self.part[0], key))
        return np.random.default_rng(zlib.crc32(text.encode()))

    def biome(self, name, s0, s1, side0=-1e9, side1=1e9):
        from .world import biome_id
        c = self.w.columns(s0, s1, side0, side1)
        self.w.biome[c >> 8, (c >> 6 & 3) << 2 | c >> 2 & 3] = biome_id(name)

    def finish(self):
        """Removes crumbs of up to 5 blocks that hang in the air, sets the cores of the gates, and joins fences, panes, pipes, walls and stairs with their
        neighbours."""
        from . import anchors
        from .check import loose
        from .zone import SPANS
        cols, ys, parts, _ = loose(self, self.w.window[0], self.w.window[1])
        for p in parts:
            if len(p) <= 5:
                self.w.put_col(cols[p], ys[p], 0)
        places = anchors.resolve(self.anchors) if GATES else {}
        for name in GATES:
            if name not in places:
                continue  # a gate of release 2 that no zone has built
            a = places[name]
            if self.zone.s0 <= a["s"] < self.zone.s1 and (self.zone.name in SPANS or name in self.anchors):
                x, y, z = np.floor(track.point_at(a["s"], a["side"], a["dy"] + 1)).astype(int)
                self.w.put(np.array([x]), y, np.array([z]), "gate_core")
        joints.join(self.w)

    def edits(self):
        """What was built in the border chunks: (chunk x, chunk z) -> (voxel numbers in the chunk, states)."""
        w, out = self.w, {}
        now = w.vox.reshape(w.n, -1)
        for i, slot in enumerate(self.border):
            d = np.flatnonzero(now[slot] != self.before[i])
            if len(d):
                out[int(w.cx[slot]), int(w.cz[slot])] = (d.astype(np.uint16), now[slot][d])
        return out
