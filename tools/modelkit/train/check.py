"""Checks the finished models. Exit code 1 when something is wrong.

    python tools/modelkit/train/check.py [locomotive engineering living defensive]

1. Flicker: faces that lie in the same plane, look the same way, overlap, and can be visible together.
2. Collision: every solid surface of the layout that a player can touch has something visible there, so nobody walks into nothing.
3. Walk line: nothing visible stands in the way from cab to rear outside the collision boxes.
"""
import json
import sys
import os

import numpy as np

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..")))
from train import bake, upgrades  # noqa: E402

UPS = dict(locomotive=("plow", "engine", "floodlights", "armor_0", "windows_0"), engineering=("cooling", "booster", "fueltank", "armor_1", "windows_1"),
           living=("storage", "armor_2", "windows_2"), defensive=("roofcage", "turret", "armor_3", "windows_3"))


def load(id):
    return bake.Mesh(json.load(open(f"{bake.GEO}/{id}.geo.json"))), json.load(open(f"{bake.GEO}/{id}.rig.json"))


def together(a, b, rig):
    """False when two bones are never visible at the same time."""
    x, y = rig.get(a, {}), rig.get(b, {})
    if x.get("type") == y.get("type") == "show" and x["part"] == y["part"] and x["when"] != y["when"]:
        return False
    if x.get("type") == y.get("type") == "hull" and ("above" in x) != ("above" in y):
        up, down = (x, y) if "above" in x else (y, x)
        return up["above"] < down["below"]
    return a == b or (x.get("type", "static"), y.get("type", "static")) == ("static", "static") or "glow" in (x.get("type"), y.get("type")) or "hull" in (x.get("type"), y.get("type"))


def overlap(p, q):
    """Area shared by two convex polygons in a plane."""
    def turn(r):
        a, b = r[1] - r[0], r[2] - r[1]
        return r if a[0] * b[1] - a[1] * b[0] >= 0 else r[::-1]
    p, q = turn(p), turn(q)
    out = list(p)
    for i in range(len(q)):
        a, d = q[i], q[(i + 1) % len(q)] - q[i]
        side = [d[0] * (v[1] - a[1]) - d[1] * (v[0] - a[0]) for v in out]
        nxt = []
        for k in range(len(out)):
            v, w, x, y = out[k], out[(k + 1) % len(out)], side[k], side[(k + 1) % len(out)]
            if x >= 0:
                nxt.append(v)
            if (x >= 0) != (y >= 0):
                nxt.append(v + (w - v) * x / (x - y))
        out = nxt
        if len(out) < 3:
            return 0.0
    r = np.array(out)
    return abs(np.sum(r[:, 0] * np.roll(r[:, 1], -1) - r[:, 1] * np.roll(r[:, 0], -1))) / 2


def pairs(m, rig, gap=0.0008):
    """(shared area, face, face) of faces that would flicker against each other."""
    out = []
    q, n = m.quads, m.normal
    axis = np.abs(n).argmax(1)
    every = np.arange(len(n))
    flat = np.abs(n[every, axis]) > 0.99999
    level = q[every, 0, axis]
    key = axis * 2 + (n[every, axis] > 0)
    lo, hi = q.min(1), q.max(1)
    for k in range(6):
        ids = np.nonzero(flat & (key == k))[0]
        ids = ids[np.argsort(level[ids])]
        u, v = [i for i in range(3) if i != k // 2]
        end = np.searchsorted(level[ids], level[ids] + gap)
        for i, a in enumerate(ids):
            near = ids[i + 1:end[i]]
            w = np.minimum(hi[a, u], hi[near, u]) - np.maximum(lo[a, u], lo[near, u])
            h = np.minimum(hi[a, v], hi[near, v]) - np.maximum(lo[a, v], lo[near, v])
            for b in near[(w > 0.004) & (h > 0.004) & (w * h > 0.0006)]:
                if together(m.face_bone[a], m.face_bone[b], rig):
                    s = overlap(q[a][:, [u, v]], q[b][:, [u, v]])
                    if s > 0.0006:
                        out.append((s, a, b))
    return sorted(out, reverse=True)


def flicker(id):
    m, rig = load(id)
    c = m.quads.mean(1).round(2)
    return [(s, m.face_bone[a], m.face_bone[b], c[a].tolist(), c[b].tolist()) for s, a, b in pairs(m, rig)]


def grids(id, skip):
    m, solid = upgrades.shadow(id)
    rig = json.load(open(f"{bake.GEO}/{id}.rig.json"))
    thin = [rig.get(c[0], {}).get("type") not in ("hull", "show", "slide", "hinge") and not c[0].startswith(skip) and not c[0].endswith("_wreck") for c in m.cubes]
    return m, bake.voxels(m, thin)


def grow(g, k):
    for _ in range(k):
        o = g.copy()
        for a in range(3):
            s = [slice(None)] * 3
            t = [slice(None)] * 3
            s[a], t[a] = slice(1, None), slice(None, -1)
            o[tuple(s)] |= g[tuple(t)]
            o[tuple(t)] |= g[tuple(s)]
        g = o
    return g


LEGIBLE = 0.67  # an open frame, a round stool or an engine block shows well enough where its box is


def collision(id):
    """Shares of each exposed box surface with nothing to see within 0.13 blocks."""
    c = json.load(open(f"src/main/resources/lasttrain/carriages/{id}.json"))
    boxes = np.array(c["boxes"])
    _, g = grids(id, ("shadow",))
    seen = grow(g, 2)
    bad = []
    for i, b in enumerate(boxes):
        for ax in range(3):
            for s in (0, 1):
                u, v = [k for k in range(3) if k != ax]
                nu, nv = max(2, int((b[u + 3] - b[u]) / 0.1)), max(2, int((b[v + 3] - b[v]) / 0.1))
                gu, gv = np.meshgrid(np.linspace(b[u] + 0.03, b[u + 3] - 0.03, nu), np.linspace(b[v] + 0.03, b[v + 3] - 0.03, nv))
                p = np.zeros((gu.size, 3))
                p[:, u], p[:, v], p[:, ax] = gu.ravel(), gv.ravel(), b[ax + 3 * s]
                o = p.copy()
                o[:, ax] += 0.31 * (1 if s else -1)
                if ax == 1 and s and b[1] < 3 < b[4] + 1.8 and b[4] > 2.45:
                    continue  # too close under the ceiling to stand on
                # A body can only stand where there is room: not inside or against other boxes, and above the floor
                free = ~np.any(np.all((o[:, None] > boxes[None, :, :3] - 0.01) & (o[:, None] < boxes[None, :, 3:] + 0.01), 2), 1) & (o[:, 1] > 1.3)
                if free.sum() < 6:
                    continue
                hit, _ = bake.look(seen, p[free])
                miss = 1 - hit.mean()
                if miss > LEGIBLE and free.sum() * 0.01 > 0.12:
                    bad.append((round(float(miss), 2), i, "xyz"[ax] + "-+"[s], b.round(2).tolist()))
    return sorted(bad, reverse=True)


def walk(id):
    """Visible things in the walking space that are not solid in the layout and are thicker than a finger."""
    c = json.load(open(f"src/main/resources/lasttrain/carriages/{id}.json"))
    boxes = np.array(c["boxes"])
    nav = {n["id"]: n["pos"] for n in c["nav"]["nodes"]}
    m, g = grids(id, ("shadow",))
    bad = []
    for l in c["nav"]["links"]:
        if l["kind"] not in ("walk", "door"):
            continue
        a, b = np.array(nav[l["a"]]), np.array(nav[l["b"]])
        if max(a[1], b[1]) > 2:
            continue
        for t in np.linspace(0, 1, max(2, int(np.linalg.norm(b - a) / 0.1))):
            p = a + (b - a) * t
            q = np.stack(np.meshgrid(np.arange(-0.22, 0.23, 0.06), np.arange(0.35, 1.75, 0.06), np.arange(-0.22, 0.23, 0.06), indexing="ij"), -1).reshape(-1, 3) + p
            hit, _ = bake.look(g, q)
            inside = np.any(np.all((q[:, None] > boxes[None, :, :3] - 0.07) & (q[:, None] < boxes[None, :, 3:] + 0.07), 2), 1)
            n = int((hit & ~inside).sum())
            if n > 25:
                bad.append((n, l["a"], l["b"], q[hit & ~inside].mean(0).round(2).tolist()))
    best = {}
    for e in bad:
        k = (e[1], e[2])
        if k not in best or e[0] > best[k][0]:
            best[k] = e
    return sorted(best.values(), reverse=True)


def paths(id):
    """Path points and links on which a standing body would be inside something solid."""
    c = json.load(open(f"src/main/resources/lasttrain/carriages/{id}.json"))
    boxes = np.array(c["boxes"])
    boxes = boxes[boxes[:, 4] - boxes[:, 1] > 0.15]  # anything lower is stepped over
    nav = {n["id"]: n for n in c["nav"]["nodes"]}
    bad = []

    def blocked(p):
        lo, hi = p + [-0.28, 0.03, -0.28], p + [0.28, 1.7, 0.28]
        return bool(np.any(np.all((lo < boxes[:, 3:]) & (hi > boxes[:, :3]), 1)))
    for l in c["nav"]["links"]:
        a, b = np.array(nav[l["a"]]["pos"], float), np.array(nav[l["b"]]["pos"], float)
        if l["kind"] in ("walk", "door") and abs(a[1] - b[1]) < 0.1:
            n = sum(blocked(a + (b - a) * t) for t in np.linspace(0, 1, max(2, int(np.linalg.norm(b - a) / 0.05))))
            if n:
                bad.append((n, l["a"], l["b"]))
    return bad


def main():
    wrong = 0
    for id in sys.argv[1:] or UPS:
        for name in (id, *("up/" + u for u in UPS[id])):
            f = flicker(name)
            wrong += len(f)
            print(f"{name}: {len(f)} flickering pairs")
            for e in f[:14]:
                print("   ", round(e[0], 4), *e[1:])
        c, w, p = collision(id), walk(id), paths(id)
        wrong += len(c) + len(w) + len(p)
        print(f"{id}: {len(c)} solid surfaces with nothing to see, {len(w)} things in the walk line, {len(p)} blocked paths")
        for e in c[:12] + w[:12] + p[:12]:
            print("   ", *e)
    sys.exit(wrong > 0)


if __name__ == "__main__":
    main()
