"""Building blocks for the train models. Everything is written in carriage-local blocks (+Z forward, +Y up, +X left) and stored as Bedrock
geometry, so the models open in Blockbench."""
import math

import numpy as np

from kit import Model

FACE = dict(left="west", right="east", front="north", back="south", top="up", bottom="down")  # +X is stored as Bedrock +X, which loads as west
LOCAL = {v: k for k, v in FACE.items()}
ALL = tuple(FACE)
SIDES = ("left", "right", "front", "back")
NORMAL = dict(left=(1, 0, 0), right=(-1, 0, 0), top=(0, 1, 0), bottom=(0, -1, 0), front=(0, 0, 1), back=(0, 0, -1))


def but(*names):
    return tuple(f for f in ALL if f not in names)


def rot3(rx, ry, rz):
    """Right-handed rotation about the local axes, X first."""
    a, b, c = (math.radians(v) for v in (rx, ry, rz))
    x = np.array([[1, 0, 0], [0, math.cos(a), -math.sin(a)], [0, math.sin(a), math.cos(a)]])
    y = np.array([[math.cos(b), 0, math.sin(b)], [0, 1, 0], [-math.sin(b), 0, math.cos(b)]])
    z = np.array([[math.cos(c), -math.sin(c), 0], [math.sin(c), math.cos(c), 0], [0, 0, 1]])
    return z @ y @ x


class Car:
    def __init__(self, name, density=2.0, seed=0):
        self.m = Model(name, density=density, seed=seed, pad=2)
        self.name = name
        self.rig = {}  # bone name to what drives it in the game

    def bone(self, name, pivot=(0, 0, 0), parent=None, rot=(0, 0, 0), static=False):
        """static: never moves and is always drawn, so it may hide faces of its neighbours."""
        b = self.m.bone(name, parent=parent, pivot=(pivot[0] * 16, pivot[1] * 16, -pivot[2] * 16), rot=(rot[0], -rot[1], -rot[2]))
        b.static = static
        return name

    def box(self, bone, x0, y0, z0, x1, y1, z1, mat, faces=ALL, mats=None, rot=None, pivot=None, density=None, share=None):
        x0, x1, y0, y1, z0, z1 = min(x0, x1), max(x0, x1), min(y0, y1), max(y0, y1), min(z0, z1), max(z0, z1)
        if rot is not None and pivot is None:
            pivot = ((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2)
        size = dict(left=(z1 - z0, y1 - y0), right=(z1 - z0, y1 - y0), front=(x1 - x0, y1 - y0), back=(x1 - x0, y1 - y0), top=(x1 - x0, z1 - z0), bottom=(x1 - x0, z1 - z0))
        for f in faces:  # signs ask for as many pixels as their text needs
            px = getattr((mats or {}).get(f, mat), "px", None)
            if px and min(size[f]) > 0:
                need = max(px[0] / size[f][0], px[1] / size[f][1]) / 16
                density = max(density or self.m.density, min(6.0, need))
        self.m.bones[bone].cube((x0 * 16, y0 * 16, -z1 * 16), ((x1 - x0) * 16, (y1 - y0) * 16, (z1 - z0) * 16), mat,
                                rot=None if rot is None else (rot[0], -rot[1], -rot[2]), pivot=None if pivot is None else (pivot[0] * 16, pivot[1] * 16, -pivot[2] * 16),
                                faces=[FACE[f] for f in faces], mats={FACE[k]: v for k, v in (mats or {}).items()}, density=density, share=share)
        cube = self.m.bones[bone].cubes[-1]
        cube["local"] = (x0, y0, z0, x1, y1, z1)
        return cube

    def cbox(self, bone, cx, cy, cz, w, h, d, mat, **kw):
        """A box by centre and size (X, Y, Z)."""
        return self.box(bone, cx - w / 2, cy - h / 2, cz - d / 2, cx + w / 2, cy + h / 2, cz + d / 2, mat, **kw)

    def cyl(self, bone, axis, c, r, length, side, cap=None, n=12, caps=(True, True), density=None, share=None, turn=0.0):
        """A cylinder with n flat sides. The caps are single painted discs."""
        k = n // 2
        a = r * math.cos(math.pi / n)
        s = 2 * a * math.tan(math.pi / n)
        for i in range(k):
            t = i * 180 / k + turn
            if axis == "x":
                self.cbox(bone, *c, length, 2 * a, s, side, faces=("top", "bottom"), rot=(t, 0, 0), density=density, share=share)
            elif axis == "y":
                self.cbox(bone, *c, s, length, 2 * a, side, faces=("front", "back"), rot=(0, t, 0), density=density, share=share)
            else:
                self.cbox(bone, *c, s, 2 * a, length, side, faces=("top", "bottom"), rot=(0, 0, t), density=density, share=share)
        if cap is None:
            return
        for i, on in enumerate(caps):
            if not on:
                continue
            e = (length / 2) * (1 if i == 0 else -1)
            f = dict(x=("left", "right"), y=("top", "bottom"), z=("front", "back"))[axis][i]
            size = dict(x=(0, 2 * r, 2 * r), y=(2 * r, 0, 2 * r), z=(2 * r, 2 * r, 0))[axis]
            p = [c[0], c[1], c[2]]
            p["xyz".index(axis)] += e
            self.cbox(bone, *p, *size, cap, faces=(f,), density=density, share=share and share + "cap")

    def strut(self, bone, p0, p1, w, mat, h=None, density=None, share=None, faces=ALL, roll=0.0):
        """A straight bar between two points."""
        p0, p1 = np.array(p0, float), np.array(p1, float)
        d = p1 - p0
        n = np.linalg.norm(d)
        d = d / n
        rx, ry = -math.degrees(math.asin(np.clip(d[1], -1, 1))), math.degrees(math.atan2(d[0], d[2]))
        c = (p0 + p1) / 2
        if roll:  # roll about the bar's own axis comes first, which the X-Y-Z order cannot express with a pitch; only level bars use it
            assert abs(d[1]) < 1e-6
            return self.cbox(bone, *c, h or w, w, n, mat, rot=(0, ry, roll), density=density, share=share, faces=faces)
        axis = [i for i in range(3) if abs(d[i]) > 0.99999]
        if axis:
            size = [h or w, w, h or w]
            size[axis[0]] = n
            if axis[0] == 2:
                size = [h or w, w, n]
            return self.cbox(bone, *c, *size, mat, density=density, share=share, faces=faces)
        return self.cbox(bone, *c, h or w, w, n, mat, rot=(rx, ry, 0), density=density, share=share, faces=faces)

    def pipe(self, bone, pts, r, mat, joint=None, density=None, share=None):
        """Square-section pipe through axis-aligned or slanted points, with a collar at every bend."""
        for a, b in zip(pts, pts[1:]):
            self.strut(bone, a, b, 2 * r, mat, density=density, share=share)
        if joint is not None:
            for p in pts[1:-1]:
                self.cbox(bone, *p, 2.7 * r, 2.7 * r, 2.7 * r, joint, density=density, share=share and share + "j")

    def cable(self, bone, p0, p1, sag, r, mat, n=5, share="cable"):
        """A hanging cable or hose."""
        p0, p1 = np.array(p0, float), np.array(p1, float)
        pts = [p0 + (p1 - p0) * t - np.array([0, 4 * sag * t * (1 - t), 0]) for t in np.linspace(0, 1, n + 1)]
        for a, b in zip(pts, pts[1:]):
            self.strut(bone, a, b, 2 * r, mat, share=None)

    def frame(self, bone, facing, u0, v0, u1, v1, at, w, d, mat, share=None):
        """A rectangular border lying on a wall. facing: left, right, front or back; u is z (or x), v is y; d is how far it stands out."""
        s = 1 if facing in ("left", "front") else -1
        for a0, b0, a1, b1 in ((u0 - w, v1, u1 + w, v1 + w), (u0 - w, v0 - w, u1 + w, v0), (u0 - w, v0, u0, v1), (u1, v0, u1 + w, v1)):
            if facing in ("left", "right"):
                self.box(bone, at, b0, a0, at + s * d, b1, a1, mat, faces=but("right" if s > 0 else "left"), share=share)
            else:
                self.box(bone, a0, b0, at, a1, b1, at + s * d, mat, faces=but("back" if s > 0 else "front"), share=share)

    # ------------------------------------------------------------------ clean-up

    def cull(self):
        """Drops faces that lie entirely against or inside solid neighbours. Returns how many."""
        solid = np.array([c["local"] for n in self.m.order if self.m.bones[n].static for c in self.m.bones[n].cubes if not c["rot"] and not c.get("clear")])
        if not len(solid):
            return 0
        lo, hi = solid[:, :3] - 1e-4, solid[:, 3:] + 1e-4
        gone = 0
        for n in self.m.order:
            b = self.m.bones[n]
            if not b.static:
                continue
            for c in b.cubes:
                if c["rot"]:
                    continue
                q = np.array(c["local"])
                keep = []
                for f in c["faces"]:
                    nrm = np.array(NORMAL[LOCAL[f]], float)
                    ax = int(np.argmax(np.abs(nrm)))
                    u, v = [i for i in range(3) if i != ax]
                    su, sv = q[u + 3] - q[u], q[v + 3] - q[v]
                    nu, nv = max(2, min(24, int(su / 0.12) + 2)), max(2, min(24, int(sv / 0.12) + 2))
                    gu, gv = np.meshgrid(np.linspace(q[u] + 1e-3, q[u + 3] - 1e-3, nu), np.linspace(q[v] + 1e-3, q[v + 3] - 1e-3, nv))
                    p = np.zeros((gu.size, 3))
                    p[:, u], p[:, v] = gu.ravel(), gv.ravel()
                    p[:, ax] = (q[ax + 3] if nrm[ax] > 0 else q[ax]) + nrm[ax] * 2e-3
                    a, z = p.min(0), p.max(0)
                    near = np.all((lo < z) & (hi > a), 1)
                    if near.any():
                        inside = np.all((p[:, None] > lo[near]) & (p[:, None] < hi[near]), 2).any(1)
                        if inside.all():
                            gone += 1
                            continue
                    keep.append(f)
                c["faces"] = tuple(keep)
            b.cubes = [c for c in b.cubes if c["faces"]]
        return gone
