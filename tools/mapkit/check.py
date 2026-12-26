"""Finds what is wrong with a zone, without the game.

    python tools/mapkit/check.py ch1_ch2                 everything in the zone
    python tools/mapkit/check.py ch1_ch2 -s 0:200        only a stretch, in seconds
    python tools/mapkit/check.py ch1_ch2 --only walk     only some checks: clearance bed anchors walk spawns dark floating lanes journal
    python tools/mapkit/check.py all                     all zones that exist, at most 4 at a time

ERROR lines must go; WARN lines are worth a look. Every line names s, side and dy, so `preview.py <zone> --cam s,side,dy` shows the place.
Exit code 1 when there is an ERROR.
"""
import argparse
import os
import subprocess
import sys
import time

if __package__ in (None, ""):
    sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..")))
    import mapkit.check
    sys.exit(mapkit.check.main())

import numpy as np
from scipy import sparse
from scipy.sparse import csgraph

from . import anchors, light, terrain, track, zone
from .states import NAMES, T, where_name

STOPS = {"depot.train_start": 90, "city.yard_stop": 820, "forest.fuel_station_stop": 1720, "military.checkpoint_stop": 2400,
         "valley.smelter_stop": 3660, "evac.terminal_stop": 4550, "sunrise.final_stop": 6470,
         "haven.stop": 7560, "haven.final_stop": 7670}
TRAIN = 67
ALL = ("clearance", "bed", "anchors", "walk", "spawns", "dark", "floating", "lanes", "journal")
BODY, JUMP = 1.8, 1.25
SAFE_DROP, DEADLY_DROP = 3.6, 16
# anchors nobody has to reach on foot
FAR = ("glimpse", "explosion_building", "gantry_spawn", "colossus", "_chase", "watchers")
# boxes that are only volumes in the air or around the train
VOLUMES = ("trigger", "portal", "gate", "blocker", "fog_zone", "gantry", "bridge_zone", "collapse_zone", "rockfall", "debris", "lane", "arena", "watchers", "prowl")


class Report:
    def __init__(self):
        self.lines, self.facts = [], []

    def add(self, level, check, s, side, dy, text):
        self.lines.append((level, check, float(s), float(side), float(dy), text))

    def fact(self, text):
        self.facts.append(text)

    def groups(self, level, check, s, side, dy, texts, reach=8.0):
        """One line per kind of text and place instead of one per block."""
        s, side, dy = (np.asarray(q, float) for q in (s, side, dy))
        texts = np.asarray(texts)
        for t in np.unique(texts):
            m = np.flatnonzero(texts == t)
            m = m[np.argsort(s[m])]
            for g in np.split(m, np.flatnonzero(np.diff(s[m]) > reach) + 1):
                k = g[len(g) // 2]
                where = f" from s {s[g[0]]:.0f} to {s[g[-1]]:.0f}" if s[g[-1]] - s[g[0]] > 2 else ""
                self.add(level, check, s[k], side[k], dy[k], f"{len(g)} x {t}{where}")


def short(i):
    return NAMES[int(i)].split("[")[0].replace("minecraft:", "").replace("lasttrain:", "")


def box_mask(a, s, side, dy):
    b = a["track_box"]
    return (s >= b[0]) & (s <= b[1]) & (side >= b[2]) & (side <= b[3]) & (dy >= b[4]) & (dy <= b[5])


# ---- the line ----

def clearance(b, r, s0, s1, a):
    """Nothing may stand in the 9 x 8 blocks the train needs."""
    w = b.w
    c, y0, y1 = terrain.clearance(w, max(s0, -2), min(s1, track.LENGTH - 7))
    if not len(c):
        return
    ys = np.arange(int(y0.min()) - 1, int(y1.max()) + 1)
    v = w.vox[w.at(c[:, None], ys)]
    m = (v != 0) & (ys + T.top[v] > w.rail[c][:, None] - 0.295) & (ys + T.bottom[v] < w.rail[c][:, None] + 8)
    m &= ~where_name(r"gate_core|cave_air")[v]
    i, k = np.nonzero(m)
    s, side, dy = w.s[c[i]], w.side[c[i]], ys[k] - w.rail[c[i]]
    out = np.ones(len(i), bool)
    for q in a.values():
        if q.get("track_box") and "rockslide_blocker" in q["name"]:
            out &= ~box_mask(q, s, side, dy + 0.5)
    i, k = i[out], k[out]
    names = [short(n) for n in v[i, k]]
    r.groups("ERROR", "clearance", s[out], side[out], dy[out], [f"{n} in the way of the train" for n in names])


def bed(b, r, s0, s1, a):
    """The ballast surface lies 0.31 to 0.38 below the rail top; beside a standing train nothing is lower than 0.55."""
    w = b.w
    s0, s1 = max(s0, 0), min(s1, track.LENGTH - 7)
    if s1 <= s0:
        return
    c = w.columns(s0, s1, -2.6, 2.6)
    ys = np.arange(int(w.rail[c].min()) - 4, int(w.rail[c].max()) + 1)
    v = w.vox[w.at(c[:, None], ys)]
    top = np.where(T.solid[v] & (ys + T.top[v] < w.rail[c][:, None] + 0.3), ys + T.top[v], -99).max(1) - w.rail[c]
    stop = np.zeros(len(c), bool)
    for q in STOPS.values():
        stop |= (w.s[c] >= q - TRAIN) & (w.s[c] <= q)
    m = top < -0.55
    r.groups("ERROR", "bed", w.s[c][m], w.side[c][m], top[m], np.where(stop[m], "columns too low: the doors of the standing train cannot be reached", "columns without ballast under the rails"))
    m = (top >= -0.55) & ((top < -0.39) | (top > -0.30))
    r.groups("WARN", "bed", w.s[c][m], w.side[c][m], top[m], ["columns whose top is not the ballast height (0.31 to 0.38 below the rail top)"] * int(m.sum()))


# ---- walking ----

class Walk:
    """Everywhere a player can stand in a stretch, and which of these places lead to which others."""

    def __init__(self, w, s0, s1, side=130):
        c = self.cols = np.sort(w.columns(s0, s1, -side, side))
        self.w = w
        lo = max(1, int(min(w.y_full[c].min(), w.rail[c].min())) - 14)
        hi = min(255, int(w.rail[c].max()) + 46)
        self.y0 = lo
        v = w.vox[w.at(c[:, None], np.arange(lo, hi))]
        n, H = v.shape
        climb = T.climb[v]
        solid = T.solid[v] & ~where_name(r"_door")[v] & ~climb
        fluid = (T.fluid[v] > 0) & ~solid
        ks = np.arange(H)
        self.last = np.maximum.accumulate(np.where(solid, ks, -1), axis=1).astype(np.int16)
        nxt = np.minimum.accumulate(np.where(solid, ks, H + 9)[:, ::-1], axis=1)[:, ::-1]
        above = np.concatenate([nxt[:, 1:], np.full((n, 1), H + 9)], 1)  # next solid block above each cell
        pad = np.concatenate([np.where(solid, ks + T.bottom[v], 0), np.zeros((n, 1))], 1)
        roof = np.where(above < H, np.take_along_axis(pad, np.minimum(above, H), 1), H + 99)
        h = np.where(solid, ks + T.top[v], 0.0)
        surface = fluid & ~np.concatenate([fluid[:, 1:], np.zeros((n, 1), bool)], 1)
        under = np.concatenate([fluid[:, 1:], np.zeros((n, 1), bool)], 1)
        stand = solid & (roof >= h + BODY - 0.01) & ~under
        stand |= surface
        h = np.where(surface, ks + 0.85, h)
        climb_only = climb & ~stand
        node = stand | climb_only
        ids = np.where(node, np.cumsum(node.ravel()).reshape(n, H) - 1, -1).astype(np.int32)
        # from a floor cell under water to the surface above it
        top_water = np.where(surface, ks, H + 9)
        top_water = np.minimum.accumulate(top_water[:, ::-1], axis=1)[:, ::-1]
        land = np.where(solid & under, np.minimum(top_water, H - 1), ks)
        i, k = np.nonzero(node)
        self.i, self.k = i, k
        self.h = np.where(climb_only[i, k], k + 0.0, h[i, k])
        self.water = surface[i, k]
        self.n = len(i)
        src, dst, drop = [], [], []
        x, z = w.x[c], w.z[c]
        where = np.full(int(c.max()) + 2, -1, np.int32)
        where[c] = np.arange(n)
        is_climb = climb[i, k]
        reach = np.where(climb_only[i, k], self.h + 0.95, self.h)
        head = roof[i, k]
        self.head = np.where(climb_only[i, k], 0, head - self.h)
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            j = w.col(x + dx, z + dz)
            j = np.where((j >= 0) & (j <= c.max()), where[np.clip(j, 0, c.max())], -1)[i]
            f = np.flatnonzero(j >= 0)
            jj, h1 = j[f], reach[f]
            q = self.last[jj, np.minimum((h1 + JUMP - 1e-3).astype(int), H - 1)]
            ok = q >= 0
            f, jj, h1, q = f[ok], jj[ok], h1[ok], q[ok]
            t = land[jj, q]
            h2 = h[jj, t]
            to = ids[jj, t]
            ok = (to >= 0) & (h2 <= h1 + JUMP) & (roof[jj, q] >= np.maximum(h1 - np.where(climb_only[i[f], k[f]], 0.95, 0), h2) + BODY - 0.01)
            ok &= (h2 <= h1 + 0.6) | (head[f] >= h2 + BODY - 0.01) | climb_only[i[f], k[f]]
            src.append(f[ok]), dst.append(to[ok]), drop.append((h1 - h2)[ok])
            # onto and off ladders
            f = np.flatnonzero((j >= 0) & ~climb_only[i, k])
            for d in (-1, 0, 1):
                kk = np.floor(self.h[f] + 0.01).astype(int) + d
                ok = (kk >= 0) & (kk < H)
                g = f[ok]
                hit = climb[j[g], kk[ok]] & (ids[j[g], kk[ok]] >= 0)
                src.append(g[hit]), dst.append(ids[j[g[hit]], kk[ok][hit]]), drop.append(np.zeros(int(hit.sum())))
        for a, d in ((np.flatnonzero(is_climb & (k + 1 < H)), 1), (np.flatnonzero(is_climb & (k > 0)), -1)):
            m = ids[i[a], k[a] + d]
            ok = m >= 0
            src += [a[ok], m[ok]]
            dst += [m[ok], a[ok]]
            drop += [np.zeros(int(ok.sum()))] * 2
        self.src, self.dst, self.drop = (np.concatenate(q) for q in (src, dst, drop))
        self.drop = np.where(self.water[self.dst], 0, self.drop)
        cc = c[i]
        self.s, self.side, self.dy = w.s[cc].astype(float), w.side[cc].astype(float), self.h + lo - w.rail[cc]
        self.x, self.z, self.y = x[i], z[i], self.h + lo

    def spread(self, start, max_drop=99.0, back=False):
        """Mask of the places reached from the start places (back: from which a start place is reached)."""
        m = self.drop <= max_drop
        s, d = (self.dst[m], self.src[m]) if back else (self.src[m], self.dst[m])
        start = np.flatnonzero(start)
        s, d = np.r_[s, np.full(len(start), self.n)], np.r_[d, start]
        g = sparse.csr_matrix((np.ones(len(s), np.int8), (s, d)), shape=(self.n + 1, self.n + 1))
        out = np.zeros(self.n + 1, bool)
        out[csgraph.breadth_first_order(g, self.n, return_predecessors=False)] = True
        return out[:-1]

    def roomy(self, height, spread=1.3):
        """Mask of the places where something 3 blocks wide and `height` high can stand: the eight places around have a floor about level, and room above."""
        y = np.where(self.head >= height, self.y, -50.0)
        key = lambda x, z: ((x - self.x.min() + 2) * 4096.0 + (z - self.z.min() + 2)) * 1024
        k = np.sort((key(self.x, self.z) + y)[y > 0])
        ok = y > 0
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                m = key(self.x + dx, self.z + dz) + y
                ok &= np.searchsorted(k, m + spread, "right") > np.searchsorted(k, m - spread, "left")
        return ok

    def pieces(self, mask):
        """Connected groups among marked places, largest first."""
        k = np.flatnonzero(mask)
        if not len(k):
            return []
        num = np.full(self.n, -1)
        num[k] = np.arange(len(k))
        m = mask[self.src] & mask[self.dst]
        g = sparse.csr_matrix((np.ones(int(m.sum()), np.int8), (num[self.src[m]], num[self.dst[m]])), shape=(len(k), len(k)))
        n, lab = csgraph.connected_components(g, directed=False)
        order = np.argsort(lab, kind="stable")
        parts = np.split(k[order], np.flatnonzero(np.diff(lab[order])) + 1)
        return sorted(parts, key=len, reverse=True)

    def near(self, p, flat=2.3, high=1.35):
        """Places around a world point, nearest first."""
        d = np.hypot(self.x + 0.5 - p[0], self.z + 0.5 - p[2])
        m = np.flatnonzero((d < flat) & (np.abs(self.y - p[1]) < high))
        return m[np.argsort(d[m])]


def kind_of(name, a):
    n = name.split(".")[1]
    if n.startswith("cam_"):
        return "camera"
    if a.get("track_box"):
        return "box"
    if n.endswith(("_cp", "_stop", "train_start")):
        return "train"
    if any(q in name for q in FAR):
        return "far"
    return "spawn" if "spawn" in n or "containment" in n else "player"


def look_at_anchors(b, r, s0, s1, a):
    """Cameras hang in free air; boxes are open inside."""
    w = b.w
    for name, q in a.items():
        k = kind_of(name, q)
        p = track.point_at(q["s"], q["side"], q["dy"])
        if k == "camera":
            v = w.get(*(np.floor(p[i] + np.array(d)).astype(int) for i, d in enumerate(np.array(np.meshgrid(*[(-0.4, 0.4)] * 3)).reshape(3, -1))))
            if T.solid[v].any():
                r.add("ERROR", "anchors", q["s"], q["side"], q["dy"], f"{name}: the camera sits inside {short(v[T.solid[v]][0])}")
        elif k == "far":
            v = w.get(np.floor(p[0]).astype(int), np.floor(p[1]).astype(int) + np.arange(0, 3), np.floor(p[2]).astype(int))
            if T.solid[v].all():
                r.add("ERROR", "anchors", q["s"], q["side"], q["dy"], f"{name}: buried in {short(v[0])}")
        elif k == "box" and not any(t in name for t in VOLUMES):
            x = q["track_box"]
            c = w.columns(x[0], x[1], x[2], x[3])
            if len(c):
                f = [T.solid[w.vox[w.at(c, np.floor(w.rail[c] + d + 0.45).astype(int))]].mean() for d in np.arange(x[4], x[5] - 0.5)]
                if np.mean(f) > 0.45:
                    r.add("ERROR", "anchors", q["s"], q["side"], q["dy"], f"{name}: {np.mean(f):.0%} of its box is solid; it needs room")
    r.fact(f"{len(a)} anchors looked at")


def walk(b, r, s0, s1, a, dark=True, ways=True):
    """From every stop: can players reach the anchors and come back, and what do they fall into on the way?"""
    w = b.w
    todo = {n: q for n, q in a.items() if kind_of(n, q) in ("player", "spawn") or "spawn_room" in n}
    for stop_name, stop in STOPS.items():
        if not s0 - 1 <= stop <= s1 + 1:
            continue
        chapter = {n: q for n, q in todo.items() if abs(q["s"] - stop) < 170}
        at = [q["s"] for q in chapter.values()] + [stop - TRAIN, stop]
        lo, hi = max(min(at) - 30, s0 - 30), min(max(at) + 30, s1 + 30)
        t = time.time()
        g = Walk(w, lo, hi)
        start = (g.s >= stop - TRAIN) & (g.s <= stop) & (np.abs(g.side) > 1.7) & (np.abs(g.side) < 4.3) & (np.abs(g.dy) < 1)
        if not start.any():
            r.add("ERROR", "walk", stop, 3, 0, f"{stop_name}: no place to stand beside the train")
            continue
        out, safe = g.spread(start), g.spread(start, SAFE_DROP)
        home = g.spread(start, SAFE_DROP, back=True)
        if ways:
            for n, q in chapter.items():
                p = track.point_at(q["s"], q["side"], q["dy"])
                spot = g.near(p)
                kind = kind_of(n, q)
                if not len(spot):
                    c = w.col(*np.floor(p[[0, 2]]).astype(int))
                    inside = T.solid[w.get(*np.floor(p + (0, .6, 0)).astype(int))]
                    f = int(b.floor(np.array([c]), int(p[1]) + 1)[0]) - w.rail[c]
                    why = "it is inside a wall or under the ground" if inside else f"the next floor below lies at dy {f:.1f}"
                    r.add("ERROR", "anchors", q["s"], q["side"], q["dy"], f"{n}: nobody can stand here, {why}. Build a floor, or say where it is with f.anchor(...)")
                elif kind == "spawn":
                    if not home[spot].any():
                        r.add("WARN", "walk", q["s"], q["side"], q["dy"], f"{n}: whoever appears here has no way to the train")
                elif not safe[spot].any():
                    r.add("ERROR", "walk", q["s"], q["side"], q["dy"], f"{n}: cannot be reached on foot from the train" + (" without a deadly fall" if out[spot].any() else ""))
                elif not home[spot].any():
                    r.add("ERROR", "walk", q["s"], q["side"], q["dy"], f"{n}: there is no way back to the train")
            # places without return
            core = (g.s > lo + 4) & (g.s < hi - 4) & (np.abs(g.side) < 126)
            for p in g.pieces(out & ~home & core)[:12]:
                m = p[len(p) // 2]
                level = "ERROR" if np.abs(g.side[p]).min() < 60 and len(p) > 2 else "WARN"
                r.add(level, "walk", g.s[m], g.side[m], g.dy[m], f"trap: {len(p)} blocks that can be entered but not left")
            e = np.flatnonzero((g.drop > DEADLY_DROP) & safe[g.src] & (np.abs(g.side[g.src]) < 60))
            if len(e):
                f = g.src[e]
                r.groups("WARN", "walk", g.s[f], g.side[f], g.dy[f], ["edge above a deadly drop without a rail"] * len(f))
            near = np.abs(g.side) < 60
            r.fact(f"{stop_name}: {int((safe & home).sum())} places to stand can be reached ({int((safe & home & near).sum())} within 60 blocks), {len(chapter)} anchors tested, {time.time() - t:.1f} s")
        if dark:
            t = time.time()
            m = safe & (np.abs(g.side) < 80)
            q = np.flatnonzero(m)
            if len(q):
                box = light.Box(w, g.x[q].min() - 2, g.x[q].max() + 3, g.z[q].min() - 2, g.z[q].max() + 3, max(0, int(g.y[q].min()) - 2), min(256, int(g.y[q].max()) + 20))
                lamp, sky = light.compute(box)
                i = box.index(g.x[q], np.floor(g.y[q] + 1.01).astype(int), g.z[q])
                black = np.zeros(g.n, bool)
                black[q] = (lamp.ravel()[i] == 0) & (sky.ravel()[i] == 0)
                for p in g.pieces(black):
                    if len(p) < 9:
                        break
                    k = p[len(p) // 2]
                    r.add("WARN", "dark", g.s[k], g.side[k], g.dy[k], f"{len(p)} blocks of floor without any light")
                r.fact(f"{stop_name}: light looked at in {time.time() - t:.1f} s")


def spawns(b, r, s0, s1, a):
    """Creatures: room where they appear, and a way from there to the track that they fit through."""
    for n, q in a.items():
        big = "brute" in n and not n.split(".")[1].startswith("cam_")
        if not big and kind_of(n, q) != "spawn" or "spawn_room" in n or "gantry" in n or "arena" in n or "breach_brace" in n:
            continue
        say = lambda level, text: r.add(level, "spawns", q["s"], q["side"], q["dy"], f"{n}: {text}")
        g = Walk(b.w, q["s"] - 70, q["s"] + 70, side=max(50, abs(q["side"]) + 25))
        p = track.point_at(q["s"], q["side"], q["dy"])
        fits = g.roomy(3.6) if big else np.ones(g.n, bool)
        spot = g.near(p, 3.5 if big else 2.3)
        if not len(spot):
            say("ERROR", "no floor to appear on")
            continue
        spot = spot[fits[spot]]
        if not len(spot):
            say("ERROR", "no room for a Brute (3 wide, 3.6 high) at this place")
            continue
        start = np.zeros(g.n, bool)
        start[spot[:1]] = True
        keep = fits[g.src] & fits[g.dst]
        src, dst, drop = g.src, g.dst, g.drop
        g.src, g.dst, g.drop = src[keep], dst[keep], drop[keep]
        out = g.spread(start)
        g.src, g.dst, g.drop = src, dst, drop
        d = np.hypot(g.x + 0.5 - p[0], g.z + 0.5 - p[2])
        room = len({(x, z) for x, z in zip(g.x[out & (d < 2.9)], g.z[out & (d < 2.9)])})
        near = float(np.abs(g.side[out]).min()) if out.any() else 99
        if near > (6.5 if big else 4.5):
            say("ERROR", f"{'a Brute (3 wide, 3.6 high)' if big else 'whoever appears here'} cannot walk to the track; the nearest place it reaches is {near:.0f} blocks from it")
        elif room < (9 if big else 12):
            say("WARN", f"only {room} free places around it, a group gets stuck in each other")
        r.fact(f"{n}: {room} free places around it, comes as near as {near:.1f} blocks to the track")


# ---- loose pieces ----

def loose(b, s0, s1):
    """(columns, heights, groups, number of built blocks): built blocks that do not touch, over any chain of neighbours, the ground. Largest group first."""
    w = b.w
    c = np.flatnonzero(w.inside & (w.s >= s0) & (w.s < s1) & (np.abs(w.side) < 195))
    hidden = where_name(r":(cave_)?air$|:water$|gate_core") | (np.arange(len(NAMES)) == 0)
    minor = where_name(r"leaves|vine|ivy|_mark|_stain$|litter|shards|veins|carpet|dry_weeds")
    lowest = max(0, int(w.y_full[c].min()) - 1)
    y = np.arange(lowest, 256)
    cols, ys = [], []
    for q in np.array_split(c, max(1, len(c) // 60000)):
        i, k = np.nonzero(~hidden[w.vox[w.at(q[:, None], y)]] & (y >= w.y_full[q][:, None]))
        cols.append(q[i])
        ys.append(y[k])
    cols, ys = np.concatenate(cols), np.concatenate(ys)
    n = len(cols)
    if not n:
        return cols, ys, [], 0
    x0, z0 = int(w.x[c].min()) - 1, int(w.z[c].min()) - 1
    nz = int(w.z[c].max()) - z0 + 2
    key = ((w.x[cols].astype(np.int64) - x0) * nz + w.z[cols] - z0) << 8 | ys
    o = np.argsort(key, kind="stable")
    key, cols, ys = key[o], cols[o], ys[o]
    held = np.zeros(n, bool)  # what stands on or leans against the ground
    for dx in (-1, 0, 1):
        for dz in (-1, 0, 1):
            j = w.col(w.x[cols] + dx, w.z[cols] + dz)
            held |= (j < 0) | (ys <= w.y_full[np.maximum(j, 0)])
    src, dst = [], []
    for dx, dz, dy in [(0, 0, 1), *[(1, p, d) for p in (-1, 0, 1) for d in (-1, 0, 1)], *[(0, 1, d) for d in (-1, 0, 1)]]:
        t = key + ((dx * nz + dz) << 8) + dy
        j = np.searchsorted(key, t)
        m = np.flatnonzero((j < n) & (key[np.minimum(j, n - 1)] == t))
        src.append(m), dst.append(j[m])
    src, dst = np.concatenate(src), np.concatenate(dst)
    _, lab = csgraph.connected_components(sparse.csr_matrix((np.ones(len(src), np.int8), (src, dst)), shape=(n, n)), directed=False)
    fixed = np.zeros(lab.max() + 1, bool)
    fixed[lab[held]] = True
    solid = np.zeros(len(fixed), bool)
    solid[lab[~minor[w.vox[w.at(cols, ys)]]]] = True
    f = np.flatnonzero(~fixed[lab] & solid[lab])
    f = f[np.argsort(lab[f], kind="stable")]
    parts = np.split(f, np.flatnonzero(np.diff(lab[f])) + 1) if len(f) else []
    return cols, ys, sorted(parts, key=len, reverse=True), n


def floating(b, r, s0, s1, a):
    w = b.w
    cols, ys, parts, n = loose(b, s0, s1)
    r.fact(f"{n} built blocks, {sum(map(len, parts))} of them loose")
    for p in parts[:25]:
        k = p[len(p) // 2]
        i = int(w.vox[w.at(cols[k], ys[k])])
        r.add("ERROR", "floating", w.s[cols[k]], w.side[cols[k]], ys[k] - w.rail[cols[k]], f"{len(p)} blocks hang in the air, for example {short(i)}")
    if len(parts) > 25:
        r.add("ERROR", "floating", s0, 0, 0, f"and {len(parts) - 25} smaller loose pieces")


# ---- lanes and things to destroy ----

LANES = {"canyon.colossus_lane_right": (12, 16, -4.6, 8, 2.1), "canyon.colossus_lane_left": (12, 16, -4.6, 8, 2.1),
         "valley.horde_lane_left": (5, 3, -2.1, 2.1, 1.1), "valley.horde_lane_right": (5, 3, -2.1, 2.1, 1.1)}


def lanes(b, r, s0, s1, a):
    """A lane is a strip of ground, as wide as its runner, with nothing above it."""
    w = b.w
    for name, (wide, high, low, top, step) in LANES.items():
        q = a.get(name)
        if q is None:
            continue
        x = q["track_box"]
        s = np.arange(max(x[0], s0) + 1, min(x[1], s1) - 1, 2.0)
        side = np.arange(x[2] + 0.5, x[3])
        if len(s) < 2:
            continue
        S, D = np.meshgrid(s, side, indexing="ij")
        p = np.floor(track.point_at(S, D)).astype(int)
        c = w.col(p[..., 0], p[..., 2])
        rail = track.rail_y(S)
        y = np.floor(rail[..., None]).astype(int) + np.arange(-6, high + int(top) + 2)
        solid = T.solid[w.vox[w.at(c[..., None], np.clip(y, 0, 255))]] & (c >= 0)[..., None]
        # the floor: the highest solid block that has `high` free blocks above it
        run = np.zeros(solid.shape[:2])
        floor = np.full(solid.shape[:2], np.nan)
        for k in range(solid.shape[2] - 1, -1, -1):
            hit = solid[..., k] & np.isnan(floor) & (run >= high)
            floor[hit] = (y[..., k] + 1 - rail)[hit]
            run = np.where(solid[..., k], 0, run + 1)
        good = (floor >= low) & (floor <= top)
        best, level = np.zeros(len(s)), np.full(len(s), np.nan)
        for i in range(len(s)):
            m = good[i] & (np.abs(floor[i] - np.nanmedian(np.where(good[i], floor[i], np.nan))) <= 1.6) if good[i].any() else good[i]
            k = np.flatnonzero(np.diff(np.r_[0, m.astype(int), 0]))
            if len(k):
                j = np.argmax(k[1::2] - k[::2])
                best[i] = k[1::2][j] - k[::2][j]
                level[i] = np.median(floor[i, k[::2][j]:k[1::2][j]])
        m = best < wide
        mid = (x[2] + x[3]) / 2
        r.groups("ERROR", "lanes", s[m], np.full(m.sum(), mid), np.full(m.sum(), 0), [f"places in {name} without a free strip {wide} wide and {high} high at dy {low:.0f} to {top}"] * int(m.sum()))
        d = np.flatnonzero(np.abs(np.diff(level)) > step)
        r.groups("ERROR", "lanes", s[d], np.full(len(d), mid), np.nan_to_num(level[d]), [f"steps higher than {step:.0f} in the floor of {name}"] * len(d))
        r.fact(f"{name}: free strip at least {best.min():.0f} wide, {np.median(best):.0f} on average")


def journal(b, r, s0, s1, a):
    """Destruction needs something to destroy inside its box."""
    w = b.w
    for name, q in a.items():
        if not q["journal_zone"] or not q.get("track_box"):
            continue
        x = q["track_box"]
        c = w.columns(max(x[0], s0), min(x[1], s1), x[2], x[3])
        if not len(c):
            continue
        n = 0
        for d in np.arange(x[4], x[5]):
            y = np.floor(w.rail[c] + d + 0.45).astype(int)
            v = w.vox[w.at(c, np.clip(y, 0, 255))]
            n += int((T.solid[v] & ((y >= w.y_full[c]) | (w.ground_free[c]) | ("rockfall" in name) | ("lane" in name))).sum())
        need = max(40, int(0.012 * (x[1] - x[0]) * (x[3] - x[2]) * (x[5] - x[4])) if "lane" not in name else 200)
        if n < need:
            r.add("ERROR", "journal", (x[0] + x[1]) / 2, (x[2] + x[3]) / 2, x[4], f"{name}: only {n} solid blocks in its box, it needs about {need} to break")
        r.fact(f"{name}: {n} blocks to destroy")


def run(b, s0=None, s1=None, only=ALL, log=None):
    """Runs the checks on a built zone. Returns a Report."""
    z = b.zone
    s0, s1 = max(z.s0, s0 if s0 is not None else z.s0), min(z.s1, s1 if s1 is not None else z.s1)
    r = Report()
    a = {n: dict(q, name=n) for n, q in anchors.resolve(b.anchors).items()}
    boxes = {n: q for n, q in a.items() if q.get("track_box") and q["track_box"][0] < s1 and q["track_box"][1] > s0}
    a = {n: q for n, q in a.items() if s0 <= q["s"] < s1}
    if z.name not in zone.SPANS and not getattr(z, "complete", False):  # a test piece: only what it has built itself
        a = {n: q for n, q in a.items() if n in b.anchors}
        boxes = {n: q for n, q in boxes.items() if n in b.anchors}
    for name in only:
        t = time.time()
        if name == "clearance": clearance(b, r, s0, s1, boxes)
        if name == "bed": bed(b, r, s0, s1, a)
        if name == "anchors": look_at_anchors(b, r, s0, s1, a)
        if name == "walk": walk(b, r, s0, s1, a, dark="dark" in only)
        if name == "spawns": spawns(b, r, s0, s1, a)
        if name == "dark" and "walk" not in only: walk(b, r, s0, s1, a, ways=False)
        if name == "floating": floating(b, r, s0, s1, a)
        if name == "lanes": lanes(b, r, s0, s1, boxes)
        if name == "journal": journal(b, r, s0, s1, boxes)
        if log:
            log(f"check {name} {time.time() - t:.1f} s")
    r.lines.sort(key=lambda q: (q[0], ALL.index(q[1]) if q[1] in ALL else 9, q[2]))
    return r


def show(r, most=60):
    bad = sum(q[0] == "ERROR" for q in r.lines)
    for level, check, s, side, dy, text in r.lines[:most]:
        print(f"{level:5} {check:9} {s:.0f},{side:.0f},{dy:.0f}  {text}")
    if len(r.lines) > most:
        print(f"... {len(r.lines) - most} more")
    for f in r.facts:
        print("  -", f)
    print(f"{bad} errors, {len(r.lines) - bad} warnings", flush=True)
    return bad


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("zone")
    ap.add_argument("-s", "--stretch")
    ap.add_argument("--only", nargs="+", default=list(ALL), choices=ALL)
    ap.add_argument("--most", type=int, default=60)
    ap.add_argument("-v", "--verbose", action="store_true")
    q = ap.parse_args()
    if q.zone == "all":
        names = [n for n in zone.SPANS if os.path.isdir(os.path.join(os.path.dirname(__file__), "zones", n))]
        jobs = [(n, subprocess.Popen([sys.executable, __file__, n, "--only", *q.only, "--most", str(q.most)], stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, encoding="utf-8")) for n in names]
        code = 0
        for n, j in jobs:
            text = j.communicate()[0]
            print(f"==== {n}\n{text}")
            code |= j.returncode != 0
        return int(code)
    t = time.time()

    def log(m):
        if q.verbose:
            print(f"[{time.time() - t:5.1f}] {m}", flush=True)
    s0, s1 = map(float, q.stretch.split(":")) if q.stretch else (None, None)
    b = zone.make(q.zone, s0, s1, log=log)
    print(f"built in {time.time() - t:.1f} s")
    bad = show(run(b, s0, s1, [n for n in ALL if n in q.only], log), q.most)
    print(f"{time.time() - t:.1f} s")
    return int(bad > 0)
