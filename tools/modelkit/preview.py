"""Renders a .geo.json with its texture to a PNG, without the game. Look at the result before publishing a model.

    python tools/modelkit/preview.py model.geo.json texture.png out.png [--views front,right,back,iso] [--size 700]
        [--anim file.animation.json --clip walk --times 0,0.25,0.5] [--hide bone,bone] [--only bone] [--bg 40,44,52] [--dark]

Several views or times are placed side by side. --dark shows only light and glow, as at night.
"""
import argparse
import json
import math

import numpy as np
from PIL import Image

VIEWS = {"front": (0, 5), "right": (90, 5), "back": (180, 5), "left": (-90, 5), "iso": (35, 25), "isoback": (215, 25), "top": (0, 89), "low": (30, -12)}


# Bedrock files store X mirrored: the game (GeckoLib) and Blockbench both negate it on loading, so a cube at +X is on the model's left.
FLIP = np.array([-1.0, 1.0, 1.0])


def rot(rx, ry, rz):
    """Bedrock order: X, then Y, then Z, with Blockbench's signs."""
    x, y, z = (math.radians(v) for v in (-rx, -ry, rz))
    a = np.array([[1, 0, 0], [0, math.cos(x), -math.sin(x)], [0, math.sin(x), math.cos(x)]])
    b = np.array([[math.cos(y), 0, math.sin(y)], [0, 1, 0], [-math.sin(y), 0, math.cos(y)]])
    c = np.array([[math.cos(z), -math.sin(z), 0], [math.sin(z), math.cos(z), 0], [0, 0, 1]])
    return c @ b @ a


def about(p, r, t=(0, 0, 0), s=(1, 1, 1)):
    m = np.eye(4)
    m[:3, :3] = r @ np.diag(s)
    p = np.asarray(p, float)
    m[:3, 3] = p - m[:3, :3] @ p + np.asarray(t, float)
    return m


def sample(channel, t, default):
    if channel is None:
        return np.array(default, float)
    if isinstance(channel, (list, tuple)):
        return np.array(channel, float)

    def vec(v):
        if isinstance(v, dict):
            v = v.get("vector") or v.get("post", v)
            v = v.get("vector") if isinstance(v, dict) else v
        return np.array([float(x) for x in v]) if isinstance(v, (list, tuple)) else np.full(3, float(v))
    if "vector" in channel:
        return vec(channel)
    keys = sorted((float(k), vec(v)) for k, v in channel.items())
    if t <= keys[0][0]:
        return keys[0][1]
    for (a, va), (b, vb) in zip(keys, keys[1:]):
        if t <= b:
            f = (t - a) / (b - a)
            f = f * f * (3 - 2 * f)
            return va + (vb - va) * f
    return keys[-1][1]


def faces(geo, clip=None, t=0.0, hide=(), only=None):
    g = geo["minecraft:geometry"][0]
    tw, th = g["description"]["texture_width"], g["description"]["texture_height"]
    bones = {b["name"]: b for b in g["bones"]}
    mats, hidden = {}, {}

    def matrix(n):
        if n not in mats:
            b = bones[n]
            a = (clip or {}).get("bones", {}).get(n, {})
            r = np.array(b.get("rotation", (0, 0, 0)), float) + sample(a.get("rotation"), t, (0, 0, 0))
            m = about(FLIP * b["pivot"], rot(*r), FLIP * sample(a.get("position"), t, (0, 0, 0)), sample(a.get("scale"), t, (1, 1, 1)))
            up = b.get("parent")
            mats[n] = matrix(up) @ m if up else m
            hidden[n] = n in hide or (up is not None and hidden[up])
        return mats[n]

    for n, b in bones.items():
        m = matrix(n)
        if hidden[n] or only and n not in only:
            continue
        for c in b.get("cubes", ()):
            i = c.get("inflate", 0)
            a, z = FLIP * c["origin"], FLIP * (np.array(c["origin"], float) + c["size"])
            lo, hi = np.minimum(a, z) - i, np.maximum(a, z) + i
            q = m @ about(FLIP * c["pivot"], rot(*c["rotation"])) if "rotation" in c else m
            x0, y0, z0 = lo
            x1, y1, z1 = hi
            # Corner order: top-left, top-right, bottom-right, bottom-left as seen from outside.
            quads = dict(north=((x1, y1, z0), (x0, y1, z0), (x0, y0, z0), (x1, y0, z0)), south=((x0, y1, z1), (x1, y1, z1), (x1, y0, z1), (x0, y0, z1)),
                         east=((x1, y1, z1), (x1, y1, z0), (x1, y0, z0), (x1, y0, z1)), west=((x0, y1, z0), (x0, y1, z1), (x0, y0, z1), (x0, y0, z0)),
                         up=((x1, y1, z1), (x0, y1, z1), (x0, y1, z0), (x1, y1, z0)), down=((x1, y0, z0), (x0, y0, z0), (x0, y0, z1), (x1, y0, z1)))
            for f, uv in c["uv"].items():
                p = np.array([(*v, 1) for v in quads[f]]) @ q.T
                u, v = uv["uv"]
                w, h = uv["uv_size"]
                yield p[:, :3], (u, v, w, h)


def render(geo, tex, glow, view, size, bg, dark, scale=None, **kw):
    yaw, pitch = (math.radians(v) for v in (VIEWS[view] if isinstance(view, str) else view))
    # The camera looks along +Z at a model that faces -Z.
    ry = np.array([[math.cos(yaw), 0, math.sin(yaw)], [0, 1, 0], [-math.sin(yaw), 0, math.cos(yaw)]])
    rx = np.array([[1, 0, 0], [0, math.cos(pitch), math.sin(pitch)], [0, -math.sin(pitch), math.cos(pitch)]])
    cam = rx @ ry
    cam = np.diag([-1, 1, 1]) @ cam  # seen from the front, the model's right is on our left
    fs = [(p @ cam.T, p, uv) for p, uv in faces(geo, **kw)]
    pts = np.concatenate([f[0] for f in fs])
    lo, hi = pts.min(0), pts.max(0)
    k = scale or size * 0.92 / max(hi[0] - lo[0], hi[1] - lo[1])
    cx, cy = (lo[0] + hi[0]) / 2, (lo[1] + hi[1]) / 2
    img = np.tile(np.array(bg, float) / 255, (size, size, 1))
    depth = np.full((size, size), np.inf)
    sun = np.array([-0.45, 0.8, -0.55])
    sun /= np.linalg.norm(sun)
    clear = []
    th, tw = tex.shape[:2]
    for q, world, (u, v, w, h) in fs:
        s = np.stack([(q[:, 0] - cx) * k + size / 2, size / 2 - (q[:, 1] - cy) * k], 1)
        e1, e2 = s[1] - s[0], s[3] - s[0]
        det = e1[0] * e2[1] - e1[1] * e2[0]
        if abs(det) < 1e-6:
            continue
        x0, y0 = np.maximum(np.floor(s.min(0)).astype(int), 0)
        x1, y1 = np.minimum(np.ceil(s.max(0)).astype(int) + 1, size)
        if x0 >= x1 or y0 >= y1:
            continue
        yy, xx = np.mgrid[y0:y1, x0:x1]
        dx, dy = xx + 0.5 - s[0, 0], yy + 0.5 - s[0, 1]
        a = (dx * e2[1] - dy * e2[0]) / det
        b = (dy * e1[0] - dx * e1[1]) / det
        z = q[0, 2] + a * (q[1, 2] - q[0, 2]) + b * (q[3, 2] - q[0, 2])
        inside = (a >= 0) & (a < 1) & (b >= 0) & (b < 1) & (z < depth[y0:y1, x0:x1])
        if not inside.any():
            continue
        tx = np.clip((u + a * w).astype(int), 0, tw - 1)
        ty = np.clip((v + b * h).astype(int), 0, th - 1)
        c = tex[ty, tx]
        n = np.cross(world[1] - world[0], world[3] - world[0])
        n = n / (np.linalg.norm(n) + 1e-9)
        if (cam @ n)[2] > 0:
            n = -n
        lit = (0.10 if dark else 0.52) + (0.10 if dark else 0.55) * max(0.0, float(n @ sun))
        col = c[..., :3] * lit
        if glow is not None:
            g = glow[ty, tx]
            col = col * (1 - g[..., 3:]) + g[..., :3] * g[..., 3:]
        solid = inside & (c[..., 3] > 0.95)
        img[y0:y1, x0:x1][solid] = col[solid]
        depth[y0:y1, x0:x1][solid] = z[solid]
        part = inside & (c[..., 3] > 0.05) & ~solid
        if part.any():
            clear.append((z[part].mean(), (y0, y1, x0, x1), part, z, col, c[..., 3]))
    for _, (y0, y1, x0, x1), part, z, col, al in sorted(clear, key=lambda e: -e[0]):
        see = part & (z < depth[y0:y1, x0:x1])
        a = al[see][:, None]
        img[y0:y1, x0:x1][see] = img[y0:y1, x0:x1][see] * (1 - a) + col[see] * a
    return np.clip(img, 0, 1), k


def load(path):
    return np.asarray(Image.open(path).convert("RGBA"), float) / 255


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("geo")
    ap.add_argument("texture")
    ap.add_argument("out")
    ap.add_argument("--views", default="front,right,back,iso")
    ap.add_argument("--size", type=int, default=600)
    ap.add_argument("--anim")
    ap.add_argument("--clip")
    ap.add_argument("--times", default="0")
    ap.add_argument("--hide", default="")
    ap.add_argument("--only")
    ap.add_argument("--bg", default="58,62,70")
    ap.add_argument("--dark", action="store_true")
    a = ap.parse_args()
    geo, tex = json.load(open(a.geo)), load(a.texture)
    try:
        glow = load(a.texture[:-4] + "_glowmask.png")
    except FileNotFoundError:
        glow = None
    clip = json.load(open(a.anim))["animations"][a.clip] if a.anim else None
    bg = [int(v) // (3 if a.dark else 1) for v in a.bg.split(",")]
    rows, k = [], None
    for t in map(float, a.times.split(",")):
        row = []
        for v in a.views.split(","):
            im, used = render(geo, tex, glow, v, a.size, bg, a.dark, scale=k if a.anim else None, clip=clip, t=t,
                              hide=a.hide.split(","), only=a.only and a.only.split(","))
            k = k or used * (0.8 if a.anim else 1)
            row.append(im)
        rows.append(np.hstack(row))
    Image.fromarray((np.vstack(rows) * 255).astype(np.uint8)).save(a.out)
    print(a.out)


if __name__ == "__main__":
    main()
