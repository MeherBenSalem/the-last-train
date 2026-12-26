"""Bakes light into a finished model: ambient occlusion, how much sky reaches each point, and the light of three groups of lamps.

The result is stored next to the geometry as <id>.bake, faces in the same order as in the .geo.json:

    int32 magic 'LTB1', int32 faces, then per face:
      uint8 flags   1 translucent, 2 glows, 4 inside the carriage
      uint8 detail  0 drawn always, 1 dropped beyond medium distance, 2 only close by
      uint8 nu, nv  the face is drawn as nu x nv quads
      (nu + 1) * (nv + 1) samples of 5 bytes, row by row from the top left: occlusion, sky, mains lamps, emergency lamps, fire and instruments
"""
import json
import os
import struct

import numpy as np
from PIL import Image

from .common import rot3

RES = 16
LO, HI = np.array([-4.0, -0.5, -11.0]), np.array([4.0, 7.5, 11.0])
GROUND, UNDER = -0.4, 0.2  # height of the ground, and how much light it gives back below a carriage
GEO = "src/main/resources/lasttrain/traingeo"
TEX = "src/main/resources/assets/lasttrain/textures/train"
CORNERS = dict(  # top left, top right, bottom right, bottom left seen from outside; indices into (lo, hi) per axis, carriage-local
    west=((1, 1, 1), (1, 1, 0), (1, 0, 0), (1, 0, 1)), east=((0, 1, 0), (0, 1, 1), (0, 0, 1), (0, 0, 0)),
    north=((0, 1, 1), (1, 1, 1), (1, 0, 1), (0, 0, 1)), south=((1, 1, 0), (0, 1, 0), (0, 0, 0), (1, 0, 0)),
    up=((0, 1, 0), (1, 1, 0), (1, 1, 1), (0, 1, 1)), down=((0, 0, 1), (1, 0, 1), (1, 0, 0), (0, 0, 0)))


def about(p, r):
    m = np.eye(4)
    m[:3, :3] = r
    m[:3, 3] = np.asarray(p) - r @ np.asarray(p)
    return m


class Mesh:
    """Faces of a .geo.json in carriage space, exactly as the game reads them (rendering/train/client/TrainMesh.java)."""

    def __init__(self, geo):
        g = geo["minecraft:geometry"][0]
        self.tw, self.th = g["description"]["texture_width"], g["description"]["texture_height"]
        self.bones, self.rest = {}, {}
        self.face_bone, self.quads, self.uv, self.cube_of, self.cubes = [], [], [], [], []
        for b in g["bones"]:
            n = b["name"]
            p = np.array(b["pivot"], float) * [1, 1, -1] / 16
            r = b.get("rotation", (0, 0, 0))
            local = about(p, rot3(r[0], -r[1], -r[2]))
            m = self.rest[b["parent"]] @ local if "parent" in b else local
            self.bones[n], self.rest[n] = dict(parent=b.get("parent"), pivot=p, local=local), m
            for c in b.get("cubes", ()):
                o, s = np.array(c["origin"], float), np.array(c["size"], float)
                lo, hi = np.array([o[0], o[1], -(o[2] + s[2])]) / 16, np.array([o[0] + s[0], o[1] + s[1], -o[2]]) / 16
                q = m
                if "rotation" in c:
                    r = c["rotation"]
                    q = m @ about(np.array(c["pivot"], float) * [1, 1, -1] / 16, rot3(r[0], -r[1], -r[2]))
                self.cubes.append((n, lo, hi, q))
                lh = np.stack([lo, hi])
                for f, uv in c["uv"].items():
                    v = np.array([[lh[i][a] for a, i in enumerate(k)] for k in CORNERS[f]])
                    self.quads.append(v @ q[:3, :3].T + q[:3, 3])
                    self.uv.append((*uv["uv"], *uv["uv_size"]))
                    self.face_bone.append(n)
                    self.cube_of.append(len(self.cubes) - 1)
        self.quads, self.uv = np.array(self.quads), np.array(self.uv, float)
        a, b = self.quads[:, 1] - self.quads[:, 0], self.quads[:, 3] - self.quads[:, 0]
        n = np.cross(b, a)
        self.normal = n / np.maximum(np.linalg.norm(n, axis=1, keepdims=True), 1e-9)
        self.size = np.stack([np.linalg.norm(a, axis=1), np.linalg.norm(b, axis=1)], 1)


def voxels(mesh, solid):
    n = ((HI - LO) * RES).astype(int)
    grid = np.zeros(n, bool)
    h = 0.5 / RES
    for (bone, lo, hi, m), on in zip(mesh.cubes, solid):
        if not on:
            continue
        c, half = (lo + hi) / 2, np.maximum((hi - lo) / 2, h * 1.02)
        axes = m[:3, :3]
        centre, reach = m[:3, :3] @ c + m[:3, 3], np.abs(axes) @ half + h
        a, b = np.clip(np.floor((centre - reach - LO) * RES).astype(int), 0, n), np.clip(np.ceil((centre + reach - LO) * RES).astype(int), 0, n)
        if np.any(b <= a):
            continue
        g = np.stack(np.meshgrid(*[np.arange(a[i], b[i]) for i in range(3)], indexing="ij"), -1)
        p = ((g + 0.5) / RES + LO - centre) @ axes
        grid[a[0]:b[0], a[1]:b[1], a[2]:b[2]] |= np.all(np.abs(p) <= half + 1e-6, -1)
    return grid


def look(grid, p):
    i = ((p - LO) * RES).astype(np.int32)
    n = grid.shape
    out = np.any((i < 0) | (i >= n), -1)
    i = np.clip(i, 0, np.array(n) - 1)
    return grid.ravel()[(i[..., 0] * n[1] + i[..., 1]) * n[2] + i[..., 2]] & ~out, out


def hemisphere(n):
    k = np.arange(n) + 0.5
    r, t = np.sqrt(k / n), k * 2.399963
    return np.stack([r * np.cos(t), r * np.sin(t), np.sqrt(1 - k / n)], 1).astype(np.float32)


def basis(n):
    a = np.array([0, 1, 0]) if abs(n[1]) < 0.9 else np.array([1, 0, 0])
    u = np.cross(a, n)
    u /= np.linalg.norm(u)
    return np.stack([u, np.cross(n, u), n])


STEPS = np.concatenate([np.arange(0.05, 1.7, 0.075), np.arange(1.7, 12, 0.22)]).astype(np.float32)


def occlusion(grid, pts, nrm, rays=72):
    """Per point: open space nearby (1 = none blocked) and the share of the view that ends outdoors."""
    ao, sky = np.ones(len(pts), np.float32), np.zeros(len(pts), np.float32)
    keys = np.round(nrm, 3)
    uniq, inv = np.unique(keys, axis=0, return_inverse=True)
    inv = inv.ravel()
    base = hemisphere(rays)
    for k, n in enumerate(uniq):
        d = (base @ basis(n / np.linalg.norm(n))).astype(np.float32)
        ids = np.nonzero(inv == k)[0]
        for part in np.array_split(ids, max(1, len(ids) // 6000)):
            o = np.repeat(pts[part].astype(np.float32), rays, 0)
            v = np.tile(d, (len(part), 1))
            who = np.repeat(np.arange(len(part)), rays)
            block, free = np.zeros(len(part)), np.zeros(len(part))
            for t in STEPS:
                p = o + v * t
                hit, out = look(grid, p)
                if t < 1.7 and hit.any():
                    np.add.at(block, who[hit], (1 - t / 1.7) ** 1.3)
                ground = ~hit & (p[:, 1] < GROUND)
                if ground.any():
                    under = (np.abs(p[ground, 0]) < 2.6) & (np.abs(p[ground, 2]) < 8.6)
                    np.add.at(free, who[ground], np.where(under, UNDER, 0.85))
                gone = out & ~ground
                if gone.any():
                    np.add.at(free, who[gone], 1.0)
                keep = ~(hit | ground | out)
                if not keep.any():
                    break
                o, v, who = o[keep], v[keep], who[keep]
            ao[part], sky[part] = 1 - block / rays, free / rays
    return ao, sky


def lamp_light(grid, pts, nrm, lights):
    out = np.zeros(len(pts))
    for l in lights:
        d = np.array(l["pos"]) - pts
        r = np.linalg.norm(d, axis=1)
        ids = np.nonzero(r < l["radius"])[0]
        if not len(ids):
            continue
        dist, v = r[ids], d[ids] / np.maximum(r[ids], 1e-6)[:, None]
        facing = np.clip(np.sum(v * nrm[ids], 1) * 0.8 + 0.2, 0, 1)
        lit = np.ones(len(ids))
        reach = np.maximum(dist - 0.32, 0)
        for t in np.linspace(0.03, 1, 40):
            hit, _ = look(grid, pts[ids] + v * (reach * t)[:, None])
            lit[hit & (reach * t > 0.05)] = 0
        out[ids] += lit * facing * (1 - (dist / l["radius"]) ** 2) ** 2 * l.get("power", 1.0)
    return out


def interior(p, n):
    q = p + n * 0.06
    return (np.abs(q[:, 0]) < 2.24) & (np.abs(q[:, 2]) < 7.74) & (q[:, 1] > 1.2) & (q[:, 1] < 4.28)


def bake(geo, tex, glow, lights, context=None, skip=lambda bone: False, rays=72):
    """context: extra (mesh, solid) pairs that cast shadows, for upgrades. skip: bones that cast none, such as damaged versions."""
    m = Mesh(geo)
    n = len(m.quads)
    x, y, w, h = (m.uv[:, i].astype(int) for i in range(4))
    clear, translucent, glows = np.zeros(n), np.zeros(n, bool), np.zeros(n, bool)
    for i in range(n):
        a = tex[y[i]:y[i] + h[i], x[i]:x[i] + w[i], 3]
        clear[i] = (a < 0.5).mean()
        translucent[i] = ((a > 0.11) & (a < 0.95)).mean() > 0.02
        glows[i] = glow is not None and glow[y[i]:y[i] + h[i], x[i]:x[i] + w[i], 3].max() > 0.03
    cubes = np.array(m.cube_of)
    see = np.zeros(len(m.cubes))
    np.maximum.at(see, cubes, np.maximum(clear, translucent))
    solid = [see[i] < 0.3 and not skip(c[0]) and np.sort(c[2] - c[1])[1] > 0.045 for i, c in enumerate(m.cubes)]
    grid = voxels(m, solid)
    for cm, cs in context or ():
        grid |= voxels(cm, cs)
    # Sample grids, finest first
    nu, nv = np.ones(n, int), np.ones(n, int)
    for a, g in ((0, nu), (1, nv)):
        s = m.size[:, a]
        g[s > 0.55] = 2
        g[s > 1.1] = 4
        g[s > 2.6] = 8
    pts, nrm, start = [], [], [0]
    for i in range(n):
        q = m.quads[i]
        u, v = np.linspace(0, 1, nu[i] + 1), np.linspace(0, 1, nv[i] + 1)
        iu, iv = min(0.35, 0.03 / max(m.size[i, 0], 1e-3)), min(0.35, 0.03 / max(m.size[i, 1], 1e-3))
        u, v = np.clip(u, iu, 1 - iu), np.clip(v, iv, 1 - iv)
        vv, uu = np.meshgrid(v, u, indexing="ij")
        p = q[0] + (q[1] - q[0]) * uu.ravel()[:, None] + (q[3] - q[0]) * vv.ravel()[:, None]
        pts.append(p + m.normal[i] * 0.05)
        nrm.append(np.repeat(m.normal[i][None], len(p), 0))
        start.append(start[-1] + len(p))
    pts, nrm = np.concatenate(pts), np.concatenate(nrm)
    ao, sky = occlusion(grid, pts, nrm, rays)
    inside = interior(pts, nrm)
    ch = [lamp_light(grid, pts, nrm, [l for l in lights if l["group"] in g and "mount" not in l]) for g in (("mains",), ("emergency",), ("fire", "instrument"))]
    ch[0] += inside * 0.20 * ao
    ch[1] += inside * 0.07 * ao
    val = np.stack([np.clip(ao, 0, 1), np.clip(sky, 0, 1), *(1 - np.exp(-2.1 * c) for c in ch)], 1)
    small = m.size.max(1)
    detail = np.where(small >= 0.6, 0, np.where(small >= 0.2, 1, 2))
    centre_in = interior(m.quads.mean(1), m.normal)
    out = [struct.pack("<4si", b"LTB1", n)]
    quads = 0
    for i in range(n):
        s = val[start[i]:start[i + 1]].reshape(nv[i] + 1, nu[i] + 1, 5)
        a, b = nu[i], nv[i]
        while a > 1 and flat(s, 1):
            s, a = s[:, ::2], a // 2
        while b > 1 and flat(s, 0):
            s, b = s[::2], b // 2
        quads += a * b
        flags = translucent[i] * 1 + glows[i] * 2 + centre_in[i] * 4
        out.append(struct.pack("<4B", flags, detail[i], a, b) + (s * 255).round().astype(np.uint8).tobytes())
    return b"".join(out), quads, m, solid


def flat(s, axis):
    """True when every other sample along the axis is close to the mean of its neighbours."""
    s = np.moveaxis(s, axis, 0)
    return np.abs(s[1::2] - (s[:-1:2] + s[2::2]) / 2).max() < 0.055


def settle(car, step=0.0022):
    """Pushes the smaller of two faces in one plane out by two millimetres, so that they do not flicker. Returns how many are left."""
    from .check import pairs
    cubes = [(n, c) for n in car.m.order for c in car.m.bones[n].cubes]
    left = 0
    for _ in range(5):
        for _, c in cubes:
            c["uv"] = {f: (0, 0, 1, 1) for f in c["faces"]}
        car.m.size = (16, 16)
        m = Mesh(car.m.geometry())
        names = [f for _, c in cubes for f in c["uv"]]
        found = pairs(m, car.rig)
        left = len(found)
        if not found:
            break
        moved = set()
        for _, a, b in found:
            i = a if m.size[a].prod() < m.size[b].prod() or (m.size[a].prod() == m.size[b].prod() and a > b) else b
            if a in moved or b in moved:
                continue
            moved.add(i)
            c, f = cubes[m.cube_of[i]][1], names[i]
            o, s, ax = list(c["origin"]), list(c["size"]), dict(west=0, east=0, up=1, down=1, north=2, south=2)[f]
            s[ax] += step * 16
            if f in ("east", "down", "north"):
                o[ax] -= step * 16
            c["origin"], c["size"] = tuple(o), tuple(s)
    return left


def finish(car, id, lights, context=None, rays=72):
    """Everything from the built model to the files the game reads."""
    gone = car.cull()
    settle(car)
    car.m.build()
    geo = car.m.geometry()
    os.makedirs(GEO, exist_ok=True)
    os.makedirs(os.path.dirname(f"{TEX}/{id}.png"), exist_ok=True)
    os.makedirs(os.path.dirname(f"{GEO}/{id}.geo.json"), exist_ok=True)
    glow = car.m.glow
    data, quads, mesh, solid = bake(geo, car.m.tex, glow, lights, context, lambda b: car.rig.get(b, {}).get("type") == "hull" and "below" in car.rig[b] or car.rig.get(b, {}).get("when") == "open", rays)
    json.dump(geo, open(f"{GEO}/{id}.geo.json", "w"), separators=(",", ":"))
    json.dump(car.rig, open(f"{GEO}/{id}.rig.json", "w"), separators=(",", ":"))
    open(f"{GEO}/{id}.bake", "wb").write(data)
    img = Image.fromarray((car.m.tex * 255).round().astype(np.uint8), "RGBA")
    img.save(f"{TEX}/{id}.png", optimize=False)
    g = f"{TEX}/{id}_e.png"
    if glow is not None:
        Image.fromarray((glow * 255).round().astype(np.uint8), "RGBA").save(g)
    elif os.path.exists(g):
        os.remove(g)
    cubes = sum(len(b.cubes) for b in car.m.bones.values())
    print(f"{id}: {len(car.m.order)} bones, {cubes} cubes, {len(mesh.quads)} faces ({gone} hidden removed), {quads} quads, texture {car.m.size[0]}x{car.m.size[1]}", flush=True)
    return mesh, solid


def read_bake(path):
    d = open(path, "rb").read()
    magic, n = struct.unpack_from("<4si", d)
    assert magic == b"LTB1"
    at, out = 8, []
    for _ in range(n):
        f, det, a, b = struct.unpack_from("<4B", d, at)
        k = (a + 1) * (b + 1) * 5
        out.append((f, det, a, b, np.frombuffer(d, np.uint8, k, at + 4).reshape(b + 1, a + 1, 5) / 255))
        at += 4 + k
    return out
