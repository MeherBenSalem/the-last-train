"""Reads a finished save back from disk and says whether it can be played: the track is clear and has ballast on the whole route, no chunk is missing
along it, every anchor that the chapter files name exists and has room for a player, and from every stop all places can be reached on foot, also across
the borders of the zones, and creatures get from where they appear to the track.

    python tools/mapkit/verify.py [run/map/world] [--anchors run/map/anchors.json]

It knows nothing about how the world was built: it only reads the region files. Exit 0 if nothing is wrong.
"""
import argparse
import json
import multiprocessing
import os
import re
import struct
import sys
import zlib

if __package__ in (None, ""):
    sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..")))
    import mapkit.verify
    sys.exit(mapkit.verify.main())

import numpy as np

from . import track
from .states import B, PARSED, ROOT, T


class Nbt:
    """A reader for the tags that a chunk holds."""

    def __init__(self, data):
        self.d, self.i = data, 0

    def take(self, f):
        v = struct.unpack_from(">" + f, self.d, self.i)
        self.i += struct.calcsize(">" + f)
        return v[0]

    def text(self):
        n = self.take("H")
        self.i += n
        return self.d[self.i - n:self.i].decode("utf-8", "replace")

    def value(self, kind):
        if kind in (1, 2, 3, 4, 5, 6):
            return self.take(" bhiqfd"[kind])
        if kind == 8:
            return self.text()
        if kind in (7, 11, 12):
            n = self.take("i")
            t = {7: ">i1", 11: ">i4", 12: ">i8"}[kind]
            a = np.frombuffer(self.d, t, n, self.i)
            self.i += a.nbytes
            return a
        if kind == 9:
            k, n = self.take("b"), self.take("i")
            return [self.value(k) for _ in range(n)]
        out = {}
        while (k := self.take("b")) != 0:
            name = self.text()
            out[name] = self.value(k)
        return out

    def root(self):
        kind = self.take("b")
        self.text()
        return self.value(kind)


class Save:
    def __init__(self, folder):
        self.folder, self.files, self.chunks = folder, {}, {}

    def chunk(self, cx, cz):
        """Blocks of a chunk as [y][z][x] with y from 0, or None."""
        if (cx, cz) in self.chunks:
            return self.chunks[cx, cz]
        r = cx >> 5, cz >> 5
        if r not in self.files:
            p = f"{self.folder}/region/r.{r[0]}.{r[1]}.mca"
            self.files[r] = open(p, "rb").read() if os.path.exists(p) else b""
        d, out = self.files[r], None
        k = 4 * ((cx & 31) + (cz & 31) * 32)
        at = struct.unpack_from(">I", d, k)[0] >> 8 if d else 0
        if at:
            n, kind = struct.unpack_from(">IB", d, at * 4096)
            raw = d[at * 4096 + 5:at * 4096 + 4 + n]
            c = Nbt(zlib.decompress(raw) if kind == 2 else raw).root()
            out = np.zeros((256, 16, 16), np.uint16)
            for q in c["sections"]:
                if not 0 <= q["Y"] < 16 or "block_states" not in q:
                    continue
                pal = np.array([self.state(p) for p in q["block_states"]["palette"]], np.uint16)
                if len(pal) == 1:
                    out[q["Y"] * 16:q["Y"] * 16 + 16] = pal[0]
                    continue
                bits = max(4, int(np.ceil(np.log2(len(pal)))))
                per = 64 // bits
                longs = q["block_states"]["data"].astype(np.uint64)
                idx = (longs[:, None] >> (np.arange(per, dtype=np.uint64) * np.uint64(bits)) & np.uint64((1 << bits) - 1)).reshape(-1)[:4096]
                out[q["Y"] * 16:q["Y"] * 16 + 16] = pal[idx.astype(int)].reshape(16, 16, 16)
        self.chunks[cx, cz] = out
        return out

    @staticmethod
    def state(p):
        q = p.get("Properties")
        return B(p["Name"] + ("[" + ",".join(f"{k}={v}" for k, v in sorted(q.items())) + "]" if q else ""))

    def at(self, x, y, z):
        c = self.chunk(x >> 4, z >> 4)
        return None if c is None else int(c[y, z & 15, x & 15])


def name(i):
    return PARSED[i][0].split(":")[1]


def line(job):
    """The track from s0 to s1."""
    folder, file, s0, s1 = job
    save, wrong = Save(folder), []
    rubble = file["valley.rockslide_blocker"]["track_box"]
    gates = {B("gate_core"), B("gate_solid")}  # the gates over the line open in the game
    # the track, every half block along and across
    seen, blocked, bare, gone = set(), {}, [], set()
    for s in np.arange(s0, s1, 0.5):
        rail = track.point_at(s, 0, 0)[1]
        for side in np.arange(-4.4, 4.41, 0.55):
            p = track.point_at(s, side, 0)
            x, z = int(np.floor(p[0])), int(np.floor(p[2]))
            if (x, z) in seen:
                continue
            seen.add((x, z))
            c = save.chunk(x >> 4, z >> 4)
            if c is None:
                gone.add((x >> 4, z >> 4))
                continue
            col = c[:, z & 15, x & 15]
            y0 = int(np.floor(rail - 0.25))
            if col[y0:y0 + 10].any() and not (rubble[0] - 1 <= s <= rubble[1] + 1 and rubble[2] - 1 <= side <= rubble[3] + 1):
                for y in range(y0, int(np.floor(rail + 7.7)) + 1):
                    v = col[y]
                    if v and v not in gates and (y > rail - 0.25 or y + T.top[v] > rail - 0.25):
                        blocked.setdefault((name(v), int(s // 20) * 20), []).append((s, side, y - rail))
            if abs(side) < 2.6 and not col[int(np.floor(rail - 0.45))]:
                bare.append(s)
    for (n, _), q in sorted(blocked.items(), key=lambda q: q[1][0]):
        wrong.append(f"track: {len(q)} x {n} in the way of the train at s,side,dy {q[0][0]:.0f},{q[0][1]:.1f},{q[0][2]:.1f}")
    if bare:
        wrong.append(f"track: no ballast below the rails in {len(bare)} places, first s {bare[0]:.0f}, last s {bare[-1]:.0f}")
    if gone:
        wrong.append(f"track: {len(gone)} chunks are missing: {sorted(gone)[:5]}")
    return len(seen), wrong


def places(folder, file):
    """The anchors of the chapter files."""
    save, wrong, facts = Save(folder), [], []
    groups = {a.split(".")[0] for a in file}
    texts = f"{ROOT}/src/main/resources/data/lasttrain/lasttrain/chapters"
    used = {}
    for f in sorted(os.listdir(texts)):
        for m in re.finditer(r'"((?:%s)\.[a-z0-9_]+)' % "|".join(sorted(groups)), open(f"{texts}/{f}", encoding="utf-8").read()):
            used.setdefault(m.group(1), f[:4])
    missing = {a: f for a, f in used.items() if a not in file}
    facts.append(f"anchors: the chapter files name {len(used)}, {len(used) - len(missing)} exist")
    for a, f in missing.items():
        wrong.append(f"anchor {a} ({f}) does not exist")
    for a, f in used.items():
        if a in missing or file[a]["journal_zone"]:  # those mark a stretch, nobody stands there
            continue
        x, y, z = file[a]["pos"]
        near = [(save.at(int(np.floor(x + i)), int(np.floor(y + 0.1)) + j, int(np.floor(z + k))), i, j, k) for i in (-1, 0, 1) for k in (-1, 0, 1) for j in (-1, 0, 1, 2)]
        if any(v[0] is None for v in near):
            wrong.append(f"anchor {a} ({f}) lies outside the saved chunks")
            continue
        q = {(i, j, k): v for v, i, j, k in near}
        room = any(all(T.top[q[i, j + d, k]] <= 0.01 or not q[i, j + d, k] for d in (0, 1)) for i in (-1, 0, 1) for k in (-1, 0, 1) for j in (0, 1))
        if not room:
            wrong.append(f"anchor {a} ({f}) is closed in: no room for a player within a block of it (s {file[a]['s']:.0f}, side {file[a]['side']:.1f}, dy {file[a]['dy']:.1f}, {name(q[0, 0, 0])})")
    return wrong, facts


class Built:
    """A stretch of the finished save in the form in which check.py looks at a zone."""

    def __init__(self, folder, s0, s1):
        from .world import World
        w = self.w = World(s0, s1)
        save = Save(folder)
        for i in range(w.n):
            c = save.chunk(int(w.cx[i]), int(w.cz[i]))
            if c is not None:
                w.vox[i << 16:(i + 1) << 16] = c.reshape(-1)
            save.chunks.clear()
        solid = T.solid[w.vox].reshape(w.n, 256, 256)
        w.y_full = (255 - solid[:, ::-1].argmax(1)).reshape(-1)

    def floor(self, c, y):
        """The next solid height below y in columns c."""
        out = []
        for k in np.ravel(c):
            v = T.solid[self.w.vox[self.w.at(k, np.arange(int(np.max(y))))]]
            out.append(int(np.flatnonzero(v)[-1]) + 1 if v.any() else 0)
        return np.array(out)


def on_foot(job):
    """Around one stop: which places can players reach from the train and come back from, and do creatures get to the track?"""
    from . import check
    folder, file, stop_name, stop = job
    a = {n: dict(q, name=n) for n, q in file.items() if abs(q["s"] - stop) < 170}
    at = [q["s"] for q in a.values()] + [stop - check.TRAIN, stop]
    s0, s1 = max(0, min(at) - 72), min(track.LENGTH, max(at) + 72)
    b, r = Built(folder, s0 - 20, s1 + 20), check.Report()
    check.STOPS = {stop_name: stop}
    check.walk(b, r, s0, s1, a, dark=False)
    check.spawns(b, r, s0, s1, a)
    return [f"{stop_name}: {what} at s {s:.0f}, side {side:.0f}, dy {dy:.0f}: {text}" for level, what, s, side, dy, text in r.lines if level == "ERROR" or what == "spawns" or "no way to the train" in text], \
        [f for f in r.facts if "places to stand" in f]


def verify(folder, anchor_file, foot=True):
    file = json.load(open(anchor_file))["anchors"]
    sys.modules["__main__"].__file__ = None  # the workers must not run the start script again
    cut = np.linspace(0, track.LENGTH - 7, 6).round()
    with multiprocessing.get_context("spawn").Pool(3) as pool:
        rest = pool.apply_async(places, (folder, file))
        parts = pool.map(line, [(folder, file, a, b) for a, b in zip(cut, cut[1:])], 1)
        from .check import STOPS
        walks = pool.map(on_foot, [(folder, file, n, s) for n, s in STOPS.items() if s <= track.LENGTH], 1) if foot else []
        wrong, facts = rest.get()
    facts.insert(0, f"track: {sum(n for n, _ in parts)} columns from s 0 to {track.LENGTH - 7} read")
    facts += [q for _, f in walks for q in f]
    return [q for _, w in parts for q in w] + wrong + [q for w, _ in walks for q in w], facts


def main(args=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("world", nargs="?", default=f"{ROOT}/run/map/world")
    ap.add_argument("--anchors", default=f"{ROOT}/run/map/anchors.json")
    a = ap.parse_args(args)
    wrong, facts = verify(a.world, a.anchors)
    print("\n".join(facts + wrong))
    print("NOT PLAYABLE AS IT IS: %d faults" % len(wrong) if wrong else "the save is in order")
    return 1 if wrong else 0
