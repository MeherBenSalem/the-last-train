"""Renders finished train models in perspective with their baked light, close to what the game shows. For looking at the work.

    python tools/modelkit/train/shot.py out.png --models locomotive --cam 1.2,2.9,3.4 --look 0.6,2.2,8 [--fov 80] [--time night|day|dusk]
        [--power 1] [--open door_left,hatch] [--hull 0.3] [--mount all] [--size 960x540] [--row]

--models a,b,c places carriages one behind another at their real spacing, or gives upgrade ids such as locomotive+up/plow.
"""
import argparse
import json
import math
import os
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..")))
from train.bake import GEO, TEX, Mesh, about, read_bake  # noqa: E402
from train.common import rot3  # noqa: E402

LIGHTS = dict(night=(0.16, 4), dusk=(0.42, 9), day=(1.0, 15))


def curve(l):
    f = np.clip(l, 0, 15) / 15
    return f / (4 - 3 * f)


def lightmap(block, sky, daylight):
    """Vanilla's lightmap without gamma, darkness or flicker."""
    b = curve(block) * 1.5
    s = curve(sky) * (daylight * 0.95 + 0.05)
    c = np.stack([b, b * ((b * 0.6 + 0.4) * 0.6 + 0.4), b * (b * b * 0.6 + 0.4)], -1)
    c = c + s[..., None] * np.array([daylight * 0.65 + 0.35, daylight * 0.65 + 0.35, 1.0])
    c = np.clip(c * 0.96 + 0.03, 0, 1)
    return np.clip(c * 0.5 + (1 - (1 - c) ** 4) * 0.5, 0, 1) * 0.96 + 0.03


def level(i):
    return 15 * 4 * i / (1 + 3 * i)


class State:
    def __init__(self, open_=(), hull=1.0, mount=(), power=1.0, values=None):
        self.open, self.hull, self.mount, self.power, self.values = set(open_), hull, mount, power, values or {}

    def bone(self, name, e, pivot):
        """(visible, extra transform, glow strength)"""
        t = e.get("type")
        if t == "show":
            return (e["part"] in self.open) == (e["when"] == "open"), None, 1
        if t == "hull":
            return (self.hull >= e["above"]) if "above" in e else self.hull < e["below"], None, 1
        if t == "slide" and e["part"] in self.open:
            m, to = np.eye(4), np.array(e["to"], float)
            if "broken" in self.open:  # as in Drive.java
                stuck = 0.34 if to[0] else 0.42 if to[2] > 0 else 0.18
                lean = 4 + stuck * 7
                m = about(pivot, rot3(-np.sign(to[2]) * lean, 0, np.sign(to[0]) * lean))
                to = to * (1 - stuck)
            m[:3, 3] += to
            return True, m, 1
        if t == "when":
            return self.values.get(e["key"], float("broken" in self.open) if e["key"].startswith("fault:") else e.get("preview", 1)) >= e["min"], None, 1
        if t == "hinge" and e["part"] in self.open:
            a = [0, 0, 0]
            a["xyz".index(e["axis"])] = e["angle"]
            return True, about(pivot, rot3(*a)), 1
        if t == "dial":
            v = self.values.get(e["key"], e.get("preview", 0.6))
            a = [0, 0, 0]
            m = np.eye(4)
            if "axis" in e:
                a["xyz".index(e["axis"])] = e["from"] + (e["to"] - e["from"]) * v
                m = about(pivot, rot3(*a))
            return True, m, 1
        if t == "glow":
            g = e["group"]
            on = dict(mains=self.power, emergency=1 - self.power, instrument=1, fire=1, headlights=1, beacon=1).get(g, self.values.get(g, 0))
            return True, None, on
        if t == "unless" and e["mount"] in self.mount:
            return False, None, 1
        return True, None, 1


def gather(id, state, offset, daylight, sky):
    geo = json.load(open(f"{GEO}/{id}.geo.json"))
    rig = json.load(open(f"{GEO}/{id}.rig.json"))
    m, baked = Mesh(geo), read_bake(f"{GEO}/{id}.bake")
    tex = np.asarray(Image.open(f"{TEX}/{id}.png").convert("RGBA"), np.float32) / 255
    e = f"{TEX}/{id}_e.png"
    glow = np.asarray(Image.open(e).convert("RGBA"), np.float32) / 255 if os.path.exists(e) else None
    now, vis, shine = {}, {}, {}
    for n, b in m.bones.items():
        v, t, g = state.bone(n, rig.get(n, {}), b["pivot"])
        up = b["parent"]
        # Same order as the game: parent, then the animation about the pivot, then the resting pose
        local = (t if t is not None else np.eye(4)) @ b["local"]
        now[n] = now[up] @ local if up else local
        vis[n], shine[n] = v and (vis[up] if up else True), g
    tris = []
    l0, l1 = np.array([0.2, 1.0, -0.7]), np.array([-0.2, 1.0, 0.7])
    l0, l1 = l0 / np.linalg.norm(l0), l1 / np.linalg.norm(l1)
    for i, (f, det, a, b, s) in enumerate(baked):
        bone = m.face_bone[i]
        if not vis[bone]:
            continue
        d = now[bone] @ np.linalg.inv(m.rest[bone])
        q = m.quads[i] @ d[:3, :3].T + d[:3, 3] + offset
        n = d[:3, :3] @ m.normal[i]
        dif = min(1.0, 0.62 + 0.38 * (max(0, n @ l0) + max(0, n @ l1)) + 0.10 * abs(n[2]) + 0.04 * n[1])
        ao = 0.25 + 0.75 * s[..., 0]
        A, B, C = s[..., 2] * state.power, s[..., 3] * (1 - state.power), s[..., 4]
        lamp = np.clip(A + B * 0.8 + C, 0, 1)
        inside = np.clip(s[..., 1] * (2.2 if f & 4 else 1.25), 0, 1)
        col = lightmap(level(lamp), np.minimum(level(inside), sky), daylight) * ao[..., None] * dif
        red = (B / np.maximum(A + B + C, 1e-3))[..., None] * np.clip(lamp * 3, 0, 1)[..., None]
        col = col * (1 - red + red * np.array([1.0, 0.32, 0.22]))
        u, v, w, h = m.uv[i]
        tris.append((q, col, (u, v, w, h), a, b, f, shine[bone] if f & 2 else 0, n))
    return tris, tex, glow


def render(models, state, cam, target, fov, size, time="day", bg=None):
    W, H = size
    daylight, sky = LIGHTS[time]
    cam, target = np.array(cam, float), np.array(target, float)
    fwd = (target - cam) / np.linalg.norm(target - cam)
    right = np.cross(fwd, [0, 1, 0])
    right /= np.linalg.norm(right)
    up = np.cross(right, fwd)
    R = np.stack([right, up, fwd])
    k = H / 2 / math.tan(math.radians(fov) / 2)
    bg = bg or dict(night=(9, 13, 20), dusk=(52, 58, 66), day=(120, 130, 140))[time]
    img = np.empty((H, W, 3), np.float32)
    img[:] = np.array(bg) / 255
    hz = int(H / 2 + k * (fwd[1] / max(1e-3, math.hypot(fwd[0], fwd[2]))))
    if 0 < hz < H:
        img[hz:] *= 0.55
    depth = np.full((H, W), np.inf, np.float32)
    late = []
    for id, off in models:
        faces, tex, glow = gather(id, state, np.array(off, float), daylight, sky)
        for q, col, uv, a, b, f, shine, n in faces:
            if (cam - q[0]) @ n <= 0:
                continue
            c = (q - cam) @ R.T
            if c[:, 2].max() < 0.05:
                continue
            item = (c, col, uv, a, b, shine, tex, glow)
            if f & 1:
                late.append((-c[:, 2].mean(), item))
            else:
                draw(img, depth, item, W, H, k, False)
    for _, item in sorted(late, key=lambda e: e[0]):
        draw(img, depth, item, W, H, k, True)
    return np.clip(img, 0, 1)


def draw(img, depth, item, W, H, k, blend):
    c, col, (u, v, w, h), a, b, shine, tex, glow = item
    for j in range(b):
        for i in range(a):
            g = np.array([(i / a, j / b), ((i + 1) / a, j / b), ((i + 1) / a, (j + 1) / b), (i / a, (j + 1) / b)])
            p = c[0] + (c[1] - c[0]) * g[:, :1] + (c[3] - c[0]) * g[:, 1:]
            at = np.concatenate([p, u + g[:, :1] * w, v + g[:, 1:] * h, np.stack([col[j, i], col[j, i + 1], col[j + 1, i + 1], col[j + 1, i]])], 1)
            for t in ((0, 1, 2), (0, 2, 3)):
                poly = clip(at[list(t)])
                for z in range(1, len(poly) - 1):
                    raster(img, depth, np.stack([poly[0], poly[z], poly[z + 1]]), W, H, k, tex, glow, shine, blend, (u, v, w, h))


def clip(p, near=0.05):
    if p[:, 2].min() >= near:
        return p
    out = []
    for i in range(3):
        a, b = p[i], p[(i + 1) % 3]
        if a[2] >= near:
            out.append(a)
        if (a[2] >= near) != (b[2] >= near):
            out.append(a + (b - a) * (near - a[2]) / (b[2] - a[2]))
    return out


def raster(img, depth, t, W, H, k, tex, glow, shine, blend, uv):
    iz = 1 / t[:, 2]
    x, y = W / 2 + t[:, 0] * iz * k, H / 2 - t[:, 1] * iz * k
    x0, x1, y0, y1 = max(0, int(x.min())), min(W, int(x.max()) + 2), max(0, int(y.min())), min(H, int(y.max()) + 2)
    if x0 >= x1 or y0 >= y1:
        return
    det = (y[1] - y[2]) * (x[0] - x[2]) + (x[2] - x[1]) * (y[0] - y[2])
    if abs(det) < 1e-9:
        return
    yy, xx = np.mgrid[y0:y1, x0:x1]
    px, py = xx + 0.5 - x[2], yy + 0.5 - y[2]
    l0 = ((y[1] - y[2]) * px + (x[2] - x[1]) * py) / det
    l1 = ((y[2] - y[0]) * px + (x[0] - x[2]) * py) / det
    l2 = 1 - l0 - l1
    on = (l0 >= -1e-6) & (l1 >= -1e-6) & (l2 >= -1e-6)
    if not on.any():
        return
    l0, l1, l2, yy, xx = l0[on], l1[on], l2[on], yy[on], xx[on]
    z = 1 / (l0 * iz[0] + l1 * iz[1] + l2 * iz[2])
    ok = z < depth[yy, xx] - 1e-5
    if not ok.any():
        return
    l0, l1, l2, yy, xx, z = l0[ok], l1[ok], l2[ok], yy[ok], xx[ok], z[ok]
    at = (l0[:, None] * t[0, 3:] * iz[0] + l1[:, None] * t[1, 3:] * iz[1] + l2[:, None] * t[2, 3:] * iz[2]) * z[:, None]
    tx = np.clip(at[:, 0].astype(int), int(uv[0]), int(uv[0] + uv[2]) - 1)
    ty = np.clip(at[:, 1].astype(int), int(uv[1]), int(uv[1] + uv[3]) - 1)
    c = tex[ty, tx]
    keep = c[:, 3] > 0.1
    col = c[:, :3] * at[:, 2:5]
    if glow is not None and shine > 0:
        g = glow[ty, tx]
        col = col + g[:, :3] * g[:, 3:] * shine
    if blend:
        al = c[:, 3:]
        img[yy[keep], xx[keep]] = (img[yy, xx] * (1 - al) + col * al)[keep]
    else:
        img[yy[keep], xx[keep]] = col[keep]
        depth[yy[keep], xx[keep]] = z[keep]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("out")
    ap.add_argument("--models", default="locomotive")
    ap.add_argument("--cam", default="9,3.5,14")
    ap.add_argument("--look", default="0,2,2")
    ap.add_argument("--fov", type=float, default=60)
    ap.add_argument("--time", default="day")
    ap.add_argument("--power", type=float, default=1)
    ap.add_argument("--open", default="")
    ap.add_argument("--hull", type=float, default=1)
    ap.add_argument("--mount", default="")
    ap.add_argument("--size", default="960x540")
    a = ap.parse_args()
    models, z = [], 0.0
    for m in a.models.split(","):
        for part in m.split("+"):
            models.append((part, (0, 0, z)))
        z -= 17
    st = State(a.open.split(","), a.hull, a.mount.split(","), a.power)
    im = render(models, st, [float(v) for v in a.cam.split(",")], [float(v) for v in a.look.split(",")], a.fov, tuple(int(v) for v in a.size.split("x")), a.time)
    Image.fromarray((im * 255).astype(np.uint8)).save(a.out)
    print(a.out)


if __name__ == "__main__":
    main()
