"""Sculpting layer for the bosses: like kit.Model, but every texel is painted from its 3D place on the body.

Differences from kit.Model:
- muscle, cracks and veins are functions of the 3D position, so they run on from one cube to the next;
- ambient occlusion and edge wear are baked from the solid shape;
- texture density is chosen per cube (pixels per model unit; 8 = 128 px per block);
- faces buried inside the same bone are dropped.

Coordinates are those of the .geo.json: 16 units per block, +Y up, the creature faces -Z and its LEFT is +X.
GeckoLib negates X on loading; see `G` (geometry space, what the game draws).
"""
import json
import math
import os
import zlib
from concurrent.futures import ThreadPoolExecutor
from functools import lru_cache

import numpy as np
from PIL import Image
from scipy.ndimage import gaussian_filter, map_coordinates

FACES = ("north", "south", "east", "west", "up", "down")
NORMAL = {"north": (0, 0, -1), "south": (0, 0, 1), "east": (1, 0, 0), "west": (-1, 0, 0), "up": (0, 1, 0), "down": (0, -1, 0)}
G = np.array([-1.0, 1.0, 1.0])


@lru_cache(maxsize=50000)
def euler(rx, ry, rz):
    """Rotation matrix in game space for file angles in degrees (GeckoLib: Rz * Ry * Rx with X and Y negated)."""
    x, y, z = math.radians(-rx), math.radians(-ry), math.radians(rz)
    cx, sx, cy, sy, cz, sz = math.cos(x), math.sin(x), math.cos(y), math.sin(y), math.cos(z), math.sin(z)
    return np.array([[cz * cy, cz * sy * sx - sz * cx, cz * sy * cx + sz * sx],
                     [sz * cy, sz * sy * sx + cz * cx, sz * sy * cx - cz * sx],
                     [-sy, cy * sx, cy * cx]])


def angles(r):
    """File angles in degrees that produce the game-space rotation matrix r."""
    b = math.asin(max(-1.0, min(1.0, -r[2, 0])))
    if abs(r[2, 0]) < 0.99999:
        c, a = math.atan2(r[2, 1], r[2, 2]), math.atan2(r[1, 0], r[0, 0])
    else:
        c, a = math.atan2(-r[1, 2], r[1, 1]), 0.0
    return -math.degrees(c), -math.degrees(b), math.degrees(a)


def basis(y, hint):
    """Rotation whose Y axis is y and whose -Z axis leans towards hint."""
    y = y / np.linalg.norm(y)
    z = -np.asarray(hint, float)
    z = z - y * (z @ y)
    n = np.linalg.norm(z)
    if n < 1e-6:
        z = np.array([1.0, 0, 0]) - y * y[0]
        n = np.linalg.norm(z)
    z /= n
    return np.stack([np.cross(y, z), y, z], 1)


# ---------------------------------------------------------------- noise in 3D

_LATTICE = {}


def noise3(p, scale, seed=0, octaves=3, stretch=(1, 1, 1)):
    """Smooth value noise 0..1 at points p (N, 3)."""
    lat = _LATTICE.get(seed)
    if lat is None:
        lat = _LATTICE[seed] = np.random.default_rng(seed + 991).random((64, 64, 64), dtype=np.float32)
    q = np.asarray(p, np.float32) / (np.asarray(stretch, np.float32) * scale)
    out, amp, tot = np.zeros(len(q), np.float32), 1.0, 0.0
    for o in range(octaves):
        c = q * (2 ** o) + 17.3 * o
        i = np.floor(c).astype(np.int32)
        f = c - i
        f = f * f * (3 - 2 * f)
        i &= 63
        j = (i + 1) & 63
        x0, x1 = i[:, 0] << 12, j[:, 0] << 12
        y0z0, y1z0 = (i[:, 1] << 6) | i[:, 2], (j[:, 1] << 6) | i[:, 2]
        y0z1, y1z1 = (i[:, 1] << 6) | j[:, 2], (j[:, 1] << 6) | j[:, 2]
        fx, fy, fz = f[:, 0], f[:, 1], f[:, 2]
        flat = lat.ravel()
        a = flat.take(x0 | y0z0) * (1 - fx) + flat.take(x1 | y0z0) * fx
        b = flat.take(x0 | y1z0) * (1 - fx) + flat.take(x1 | y1z0) * fx
        d = flat.take(x0 | y0z1) * (1 - fx) + flat.take(x1 | y0z1) * fx
        e = flat.take(x0 | y1z1) * (1 - fx) + flat.take(x1 | y1z1) * fx
        out += amp * ((a * (1 - fy) + b * fy) * (1 - fz) + (d * (1 - fy) + e * fy) * fz)
        tot += amp
        amp *= 0.5
    return out / tot


def hexc(c):
    c = c.lstrip("#")
    return np.array([int(c[i:i + 2], 16) / 255 for i in (0, 2, 4)], np.float32)


def mix(a, b, t):
    t = np.clip(t, 0, 1)[:, None]
    return a * (1 - t) + b * t


def step(x, lo, hi):
    t = np.clip((x - lo) / (hi - lo), 0, 1)
    return t * t * (3 - 2 * t)


class Surface:
    """Everything a material may look at, one row per texel."""
    def __init__(self, n):
        self.P = np.zeros((n, 3), np.float32)      # place on the body, file axes
        self.N = np.zeros((n, 3), np.float32)      # outward normal, file axes
        self.L = np.zeros((n, 3), np.float32)      # place inside the cube's own axes, from its centre
        self.H = np.zeros((n, 3), np.float32)      # half size of the cube
        self.edge = np.zeros(n, np.float32)        # units to the nearest edge of the face
        self.rnd = np.zeros(n, np.float32)         # one random number per cube
        self.ao = np.ones(n, np.float32)           # 1 open, 0 buried
        self.convex = np.zeros(n, np.float32)      # 1 on ridges and corners that stick out
        self.px = np.ones(n, np.float32)           # size of a texel in units

    def take(self, idx):
        s = Surface(0)
        for k, v in self.__dict__.items():
            setattr(s, k, v[idx])
        return s


class Bone:
    def __init__(self, model, name, parent, pivot, group):
        self.model, self.name, self.parent, self.pivot, self.group = model, name, parent, tuple(map(float, pivot)), group
        self.cubes, self.locators = [], {}

    def box(self, centre, size, mat, rot=(0, 0, 0), d=None, faces=FACES, mats=None):
        """A cube given by its centre, turned about it (file angles)."""
        c, s = np.asarray(centre, float), np.asarray(size, float)
        self.cubes.append(dict(c=c, s=s, rot=tuple(rot), mat=mat, mats=mats or {}, d=d or self.model.density, faces=tuple(faces)))
        return self

    def seg(self, a, b, w, t, mat, front=(0, 0, -1), d=None, over=0.0, mats=None):
        """A bar from a to b; w is its width across, t its thickness towards `front`. over lengthens both ends."""
        a, b = np.asarray(a, float), np.asarray(b, float)
        v = (b - a) * G
        n = np.linalg.norm(v)
        r = basis(v, np.asarray(front, float) * G)
        return self.box((a + b) / 2, (w, n + 2 * over, t), mat, angles(r), d, mats=mats)

    def tube(self, pts, radii, mat, front=(0, 0, -1), d=None, over=0.6, flat=1.0):
        """Bars along a line of points; radii are full widths at the points."""
        for i in range(len(pts) - 1):
            w = (radii[i] + radii[i + 1]) / 2
            self.seg(pts[i], pts[i + 1], w, w * flat, mat, front, d, over)
        return self

    def locator(self, name, pos):
        self.locators[name] = tuple(map(float, pos))
        return self


class Sculpt:
    def __init__(self, name, density=2.0, seed=0, quality=1.0, scale=1.0):
        """scale: sculpted units per unit of the finished model."""
        self.scale = scale
        self.name, self.density, self.seed, self.quality, self.bones, self.order = name, density, seed, quality, {}, []

    def bone(self, name, parent=None, pivot=(0, 0, 0), group=None):
        assert name not in self.bones, name
        g = group or (self.bones[parent].group if parent else name)
        b = self.bones[name] = Bone(self, name, parent, pivot, g)
        self.order.append(name)
        return b

    # ------------------------------------------------------------ geometry helpers

    @staticmethod
    def _face(c, f):
        """Corner (texture u=0, v=0), u axis, v axis in file units inside the cube's own axes, as GeckoLib maps them."""
        x, y, z = c["s"] / 2
        return {"north": ((-x, y, -z), (2 * x, 0, 0), (0, -2 * y, 0)), "south": ((x, y, z), (-2 * x, 0, 0), (0, -2 * y, 0)),
                "east": ((-x, y, z), (0, 0, -2 * z), (0, -2 * y, 0)), "west": ((x, y, -z), (0, 0, 2 * z), (0, -2 * y, 0)),
                "up": ((-x, y, z), (2 * x, 0, 0), (0, 0, -2 * z)), "down": ((-x, -y, -z), (2 * x, 0, 0), (0, 0, 2 * z))}[f]

    @staticmethod
    def _to_body(c, p):
        """Cube axes to body axes, both in file coordinates."""
        r = euler(*c["rot"])
        return ((np.asarray(p) * G) @ r.T) * G + c["c"]

    @staticmethod
    def _inside(c, p, grow=0.0):
        r = euler(*c["rot"])
        q = np.abs((((p - c["c"]) * G) @ r))
        return np.all(q < c["s"] / 2 + grow, axis=-1)

    def _cull(self):
        """Drops faces that lie wholly inside other cubes of the same bone."""
        dropped = 0
        uv = np.array([(a, b) for a in (0.02, 0.27, 0.5, 0.73, 0.98) for b in (0.02, 0.27, 0.5, 0.73, 0.98)])
        for n in self.order:
            cubes = self.bones[n].cubes
            if not cubes:
                continue
            pts = []
            for c in cubes:
                for f in FACES:
                    o, u, v = map(np.array, self._face(c, f))
                    pts.append(self._to_body(c, o + uv[:, :1] * u + uv[:, 1:] * v + np.array(NORMAL[f]) * G * 0.12))
            pts = np.stack(pts)                                   # faces, 25, 3
            own = np.repeat(np.arange(len(cubes)), 6)
            hid = np.zeros(pts.shape[:2], bool)
            for k, c in enumerate(cubes):
                near = np.flatnonzero((own != k) & (np.linalg.norm(pts[:, 12] - c["c"], axis=1) < np.linalg.norm(c["s"]) / 2 + 45))
                if len(near):
                    hid[near] |= self._inside(c, pts[near])
            gone = hid.all(1).reshape(-1, 6)
            for c, g in zip(cubes, gone):
                keep = tuple(f for f, x in zip(FACES, g) if not x and f in c["faces"])
                dropped += len(c["faces"]) - len(keep)
                c["faces"] = keep
            self.bones[n].cubes = [c for c in cubes if c["faces"]]
        return dropped

    def _solid(self):
        """Smoothed occupancy per group, for occlusion and wear."""
        res = 1.5
        out = {}
        groups = {}
        for n in self.order:
            groups.setdefault(self.bones[n].group, []).extend(self.bones[n].cubes)
        for g, cubes in groups.items():
            pts = np.concatenate([self._to_body(c, np.array([(x, y, z) for x in (-1, 1) for y in (-1, 1) for z in (-1, 1)]) * c["s"] / 2) for c in cubes])
            lo = pts.min(0) - 16
            dim = np.ceil((pts.max(0) + 16 - lo) / res).astype(int)
            occ = np.zeros(dim, np.float32)
            for c in cubes:
                r = np.linalg.norm(c["s"]) / 2
                a = np.maximum(((c["c"] - r - lo) / res).astype(int), 0)
                b = np.minimum(((c["c"] + r - lo) / res).astype(int) + 2, dim)
                gx = np.stack(np.meshgrid(*[np.arange(a[i], b[i]) for i in range(3)], indexing="ij"), -1)
                w = gx.reshape(-1, 3) * res + res / 2 + lo
                hit = self._inside(c, w).reshape(gx.shape[:3])
                occ[a[0]:b[0], a[1]:b[1], a[2]:b[2]][hit] = 1
            out[g] = (lo, res, gaussian_filter(occ, 1.3 / res), gaussian_filter(occ, 5.5 / res))
        return out

    # ------------------------------------------------------------ texture

    def _pack(self):
        jobs = []
        for n in self.order:
            for ci, c in enumerate(self.bones[n].cubes):
                c["uv"], c["seed"] = {}, zlib.crc32(f"{self.name}/{n}/{ci}/{self.seed}".encode())
                for f in c["faces"]:
                    x, y, z = c["s"]
                    fw, fh = (z, y) if f in ("east", "west") else (x, z) if f in ("up", "down") else (x, y)
                    d = c["d"] * self.quality
                    jobs.append(dict(c=c, f=f, g=self.bones[n].group, w=max(1, round(fw * d)), h=max(1, round(fh * d)), mat=c["mats"].get(f, c["mat"])))
        jobs.sort(key=lambda j: (-j["h"], -j["w"]))
        area = sum((j["w"] + 2) * (j["h"] + 2) for j in jobs)
        for tw, th in ((512, 512), (1024, 512), (1024, 1024), (2048, 1024), (2048, 2048), (4096, 2048), (4096, 4096), (8192, 4096)):
            if tw * th < area:
                continue
            x = y = row = 0
            for j in jobs:
                if x + j["w"] + 2 > tw:
                    x, y, row = 0, y + row, 0
                j["x"], j["y"] = x + 1, y + 1
                x += j["w"] + 2
                row = max(row, j["h"] + 2)
            if y + row <= th:
                return jobs, tw, th
        raise ValueError("texture too large")

    def build(self):
        culled = self._cull()
        solid = self._solid()
        jobs, tw, th = self._pack()
        total = sum(j["w"] * j["h"] for j in jobs)
        s, at = Surface(total), 0
        by_mat, by_group = {}, {}
        for j in jobs:
            c, f, w, h = j["c"], j["f"], j["w"], j["h"]
            o, u, v = map(np.array, self._face(c, f))
            a = (np.arange(w) + 0.5) / w
            b = (np.arange(h) + 0.5) / h
            uu, vv = np.meshgrid(a, b)
            uu, vv = uu.ravel()[:, None], vv.ravel()[:, None]
            local = o + uu * u + vv * v
            n = w * h
            sl = slice(at, at + n)
            s.L[sl] = local
            s.P[sl] = self._to_body(c, local)
            s.N[sl] = ((np.array(NORMAL[f], float)) @ euler(*c["rot"]).T) * G
            s.H[sl] = c["s"] / 2
            lu, lv = np.linalg.norm(u), np.linalg.norm(v)
            s.edge[sl] = np.minimum(np.minimum(uu, 1 - uu) * lu, np.minimum(vv, 1 - vv) * lv).ravel()
            s.rnd[sl] = (c["seed"] % 9973) / 9973
            s.px[sl] = 1 / (c["d"] * self.quality)
            by_group.setdefault(j["g"], []).append(np.arange(at, at + n))
            j["at"] = at
            by_mat.setdefault(id(j["mat"]), (j["mat"], []))[1].append(np.arange(at, at + n))
            at += n
        rgb, glow = np.zeros((total, 3), np.float32), np.zeros((total, 4), np.float32)
        def shade(job):
            g, idx = job
            lo, res, fine, wide = solid[g]
            p, nn = s.P[idx], s.N[idx]
            near = map_coordinates(fine, ((p + nn * 0.9 - lo) / res - 0.5).T, order=1, mode="nearest")
            far = map_coordinates(wide, ((p + nn * 4.0 - lo) / res - 0.5).T, order=1, mode="nearest")
            s.ao[idx] = np.clip(1.12 - 0.95 * np.clip(near - 0.22, 0, 1) - 1.35 * np.clip(far - 0.20, 0, 1), 0.12, 1)
            s.convex[idx] = np.clip((0.22 - near) / 0.16, 0, 1)

        def paint(job):
            mat, idx = job
            out = mat(s.take(idx))
            col, g = out if isinstance(out, tuple) else (out, None)
            rgb[idx] = col
            if g is not None:
                glow[idx] = g

        def pieces(groups):
            for key, idx in groups:
                idx = np.concatenate(idx)
                for i in range(0, len(idx), 60000):
                    yield key, idx[i:i + 60000]

        with ThreadPoolExecutor(5) as pool:
            list(pool.map(shade, pieces(by_group.items())))
            list(pool.map(paint, pieces(by_mat.values())))
        tex, gtex = np.zeros((th, tw, 4), np.float32), np.zeros((th, tw, 4), np.float32)
        for j in jobs:
            x, y, w, h = j["x"], j["y"], j["w"], j["h"]
            sl = slice(j["at"], j["at"] + w * h)
            pad = ((1, 1), (1, 1), (0, 0))
            tex[y - 1:y + h + 1, x - 1:x + w + 1, :3] = np.pad(rgb[sl].reshape(h, w, 3), pad, mode="edge")
            tex[y - 1:y + h + 1, x - 1:x + w + 1, 3] = 1
            g = glow[sl].reshape(h, w, 4)
            if g[..., 3].max() > 0.02:
                gtex[y - 1:y + h + 1, x - 1:x + w + 1] = np.pad(g, pad, mode="edge")
            j["c"]["uv"][j["f"]] = (x, y, w, h)
        self.tex, self.glow, self.size = np.clip(tex, 0, 1), np.clip(gtex, 0, 1), (tw, th)
        n = sum(len(b.cubes) for b in self.bones.values())
        q = sum(len(c["faces"]) for b in self.bones.values() for c in b.cubes)
        print(f"{self.name}: {len(self.bones)} bones, {n} cubes, {q} faces ({culled} hidden dropped), texture {tw}x{th}, {100 * total / tw / th:.0f}% used")
        return self

    def geometry(self, bounds=(16, 16)):
        bones, k = [], self.scale
        for n in self.order:
            b = self.bones[n]
            e = dict(name=n, pivot=[round(v / k, 3) for v in b.pivot])
            if b.parent:
                e["parent"] = b.parent
            if b.locators:
                e["locators"] = {n: [round(x / k, 3) for x in v] for n, v in b.locators.items()}
            if b.cubes:
                e["cubes"] = []
                for c in b.cubes:
                    q = dict(origin=[round(float(v / k), 3) for v in c["c"] - c["s"] / 2], size=[round(float(v / k), 3) for v in c["s"]])
                    if any(abs(v) > 0.01 for v in c["rot"]):
                        q["pivot"] = [round(float(v / k), 3) for v in c["c"]]
                        q["rotation"] = [round(float(v), 3) for v in c["rot"]]
                    q["uv"] = {f: dict(uv=[x, y], uv_size=[w, h]) for f, (x, y, w, h) in c["uv"].items()}
                    e["cubes"].append(q)
            bones.append(e)
        return {"format_version": "1.12.0", "minecraft:geometry": [{"description": dict(
            identifier=f"geometry.{self.name}", texture_width=self.size[0], texture_height=self.size[1],
            visible_bounds_width=bounds[0], visible_bounds_height=bounds[1], visible_bounds_offset=[0, bounds[1] / 2, 0]), "bones": bones}]}

    def save(self, geo_path, texture_path, bounds=(16, 16)):
        self.build()
        for p in (geo_path, texture_path):
            os.makedirs(os.path.dirname(os.path.abspath(p)), exist_ok=True)
        json.dump(self.geometry(bounds), open(geo_path, "w"), separators=(",", ":"))
        Image.fromarray((self.tex * 255).round().astype(np.uint8), "RGBA").save(texture_path, optimize=False, compress_level=6)
        Image.fromarray((self.glow * 255).round().astype(np.uint8), "RGBA").save(texture_path[:-4] + "_glowmask.png", compress_level=6)
        return self
