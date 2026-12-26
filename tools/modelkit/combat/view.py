"""Draws held items as the game does, straight from the files: first person with the player's arms, on a figure, or as an inventory icon.

    python tools/modelkit/combat/view.py fp pistol fp_reload          a sheet of the clip, seen by the player
    python tools/modelkit/combat/view.py fp pistol fp_idle --aim      aimed
    python tools/modelkit/combat/view.py tp pistol tp_aim             a figure holding it, from three sides
    python tools/modelkit/combat/view.py item pistol                  the item alone, from four sides

Writes a PNG to --out (default build/preview). Uses GeckoLib's conventions, which mirror X on load.
"""
import argparse
import json
import math
import os

import numpy as np
from PIL import Image, ImageDraw

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", ".."))
ASSETS = os.path.join(ROOT, "src/main/resources/assets/lasttrain")
VIEW = os.path.join(ROOT, "src/main/resources/data/lasttrain/lasttrain/combat/view.json")


# ---------------------------------------------------------------- matrices, column vectors
def T(x, y, z):
    m = np.eye(4)
    m[:3, 3] = x, y, z
    return m


def S(k):
    return np.diag([k, k, k, 1.0])


def R(axis, deg):
    a = math.radians(deg)
    c, s = math.cos(a), math.sin(a)
    m = np.eye(4)
    i, j = {"x": (1, 2), "y": (2, 0), "z": (0, 1)}[axis]
    m[i, i] = m[j, j] = c
    m[i, j], m[j, i] = -s, s
    return m


def euler(r):
    return R("z", r[2]) @ R("y", r[1]) @ R("x", r[0])


def about(p, m):
    return T(*p) @ m @ T(-p[0], -p[1], -p[2])


# ---------------------------------------------------------------- files
class Geo:
    def __init__(self, name):
        g = json.load(open(f"{ASSETS}/geo/item/{name}.geo.json"))["minecraft:geometry"][0]
        self.tex = np.asarray(Image.open(f"{ASSETS}/textures/item/{name}.png").convert("RGBA")).astype(float) / 255
        p = f"{ASSETS}/textures/item/{name}_glowmask.png"
        self.glow = np.asarray(Image.open(p).convert("RGBA")).astype(float) / 255 if os.path.exists(p) else None
        self.size = g["description"]["texture_width"], g["description"]["texture_height"]
        self.bones = g["bones"]
        self.by = {b["name"]: b for b in self.bones}
        a = f"{ASSETS}/animations/item/{name}.animation.json"
        self.clips = json.load(open(a))["animations"] if os.path.exists(a) else {}

    def pivot(self, name):
        p = self.by[name]["pivot"]
        return np.array([-p[0], p[1], p[2]], float)

    def sample(self, clip, bone, channel, t, default):
        keys = self.clips.get(clip, {}).get("bones", {}).get(bone, {}).get(channel)
        if not keys:
            return np.array(default, float)
        ks = sorted((float(k), np.array((v.get("post") or v)["vector"], float), v.get("lerp_mode")) for k, v in keys.items())
        if t <= ks[0][0]:
            return ks[0][1]
        for i in range(len(ks) - 1):
            if t <= ks[i + 1][0]:
                f = (t - ks[i][0]) / (ks[i + 1][0] - ks[i][0])
                a, b = ks[i][1], ks[i + 1][1]
                if ks[i + 1][2] == "catmullrom":
                    p0 = ks[max(i - 1, 0)][1]
                    p3 = ks[min(i + 2, len(ks) - 1)][1]
                    return 0.5 * (2 * a + (b - p0) * f + (2 * p0 - 5 * a + 4 * b - p3) * f * f + (3 * a - p0 - 3 * b + p3) * f ** 3)
                return a + (b - a) * f
        return ks[-1][1]

    def pose(self, clip=None, t=0.0):
        """Matrix of every bone in weapon space."""
        out = {}
        for b in self.bones:
            n = b["name"]
            base = np.array(b.get("rotation", (0, 0, 0)), float)
            r = base + self.sample(clip, n, "rotation", t, (0, 0, 0))
            p = self.sample(clip, n, "position", t, (0, 0, 0))
            s = self.sample(clip, n, "scale", t, (1, 1, 1))
            pv = self.pivot(n)
            m = T(-p[0], p[1], p[2]) @ T(*pv) @ euler((-r[0], -r[1], r[2])) @ np.diag([*s, 1.0]) @ T(*-pv)
            out[n] = (out[b["parent"]] if "parent" in b else np.eye(4)) @ m
        return out

    def quads(self, clip=None, t=0.0, hide=()):
        """(corners 4x3 in order top-left, top-right, bottom-right, bottom-left; uv rect; normal) in weapon space."""
        pose = self.pose(clip, t)
        for b in self.bones:
            if b["name"] in hide:
                continue
            for c in b.get("cubes", []):
                m = pose[b["name"]]
                if "rotation" in c:
                    r, p = c["rotation"], c["pivot"]
                    m = m @ about((-p[0], p[1], p[2]), euler((-r[0], -r[1], r[2])))
                yield from cube_quads(m, c)


def cube_quads(m, c):
    (ox, oy, oz), (w, h, d) = c["origin"], c["size"]
    g = c.get("inflate", 0)
    x0, x1 = -(ox + w) - g, -ox + g
    y0, y1, z0, z1 = oy - g, oy + h + g, oz - g, oz + d + g
    faces = {
        "north": [(x1, y1, z0), (x0, y1, z0), (x0, y0, z0), (x1, y0, z0)],
        "south": [(x0, y1, z1), (x1, y1, z1), (x1, y0, z1), (x0, y0, z1)],
        "west": [(x1, y1, z1), (x1, y1, z0), (x1, y0, z0), (x1, y0, z1)],
        "east": [(x0, y1, z0), (x0, y1, z1), (x0, y0, z1), (x0, y0, z0)],
        "up": [(x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)],
        "down": [(x0, y0, z1), (x1, y0, z1), (x1, y0, z0), (x0, y0, z0)],
    }
    for f, uv in c["uv"].items():
        k = np.array(faces[f], float)
        k = (m[:3, :3] @ k.T).T + m[:3, 3]
        yield k, (*uv["uv"], *uv["uv_size"])


# ---------------------------------------------------------------- drawing
L0 = np.array([0.2, 1.0, -0.7]) / np.linalg.norm([0.2, 1.0, -0.7])
L1 = np.array([-0.2, 1.0, 0.7]) / np.linalg.norm([-0.2, 1.0, 0.7])


class Canvas:
    def __init__(self, w, h, fov, bg=(0.16, 0.17, 0.18)):
        self.w, self.h = w, h
        self.f = h / 2 / math.tan(math.radians(fov) / 2)
        self.rgb = np.ones((h, w, 3)) * np.linspace(1.25, 0.8, h)[:, None, None] * np.array(bg)
        self.z = np.full((h, w), 1e9)

    def quad(self, k, tex, uv, bright=1.0, glow=None):
        """k: corners in eye space (-Z forward)."""
        if (k[:, 2] > -0.02).any():
            k = k.copy()
            if (k[:, 2] > -0.02).all():
                return
            k[:, 2] = np.minimum(k[:, 2], -0.02)
        e1, e2 = k[1] - k[0], k[3] - k[0]
        n = np.cross(e2, e1)
        ln = np.linalg.norm(n)
        if ln < 1e-12:
            return
        n = n / ln
        sx = self.w / 2 + k[:, 0] / -k[:, 2] * self.f
        sy = self.h / 2 - k[:, 1] / -k[:, 2] * self.f
        x0, x1 = max(int(sx.min()), 0), min(int(sx.max()) + 2, self.w)
        y0, y1 = max(int(sy.min()), 0), min(int(sy.max()) + 2, self.h)
        if x0 >= x1 or y0 >= y1:
            return
        xs, ys = np.meshgrid(np.arange(x0, x1) + 0.5, np.arange(y0, y1) + 0.5)
        d = np.stack([(xs - self.w / 2) / self.f, -(ys - self.h / 2) / self.f, -np.ones_like(xs)], -1)
        den = d @ n
        den = np.where(np.abs(den) < 1e-9, 1e-9, den)
        t = (k[0] @ n) / den
        p = d * t[..., None] - k[0]
        g11, g12, g22 = e1 @ e1, e1 @ e2, e2 @ e2
        det = g11 * g22 - g12 * g12
        if abs(det) < 1e-18:
            return
        a, b = p @ e1, p @ e2
        u, v = (a * g22 - b * g12) / det, (b * g11 - a * g12) / det
        ok = (t > 0.01) & (u >= 0) & (u < 1) & (v >= 0) & (v < 1) & (t < self.z[y0:y1, x0:x1])
        if not ok.any():
            return
        tx = np.clip((uv[0] + u * uv[2]).astype(int), 0, tex.shape[1] - 1)
        ty = np.clip((uv[1] + v * uv[3]).astype(int), 0, tex.shape[0] - 1)
        c = tex[ty, tx]
        ok &= c[..., 3] > 0.1
        nn = n if n @ k[0] < 0 else -n
        light = min(1, 0.4 + 0.6 * (max(nn @ L0, 0) + max(nn @ L1, 0))) * bright
        col = c[..., :3] * light
        if glow is not None:
            gl = glow[ty, tx]
            col = np.maximum(col, gl[..., :3] * gl[..., 3:])
        s = self.rgb[y0:y1, x0:x1]
        al = np.where(ok, c[..., 3], 0)[..., None]
        s[:] = s * (1 - al) + col * al
        self.z[y0:y1, x0:x1][ok] = t[ok]

    def image(self):
        return Image.fromarray((np.clip(self.rgb, 0, 1) ** (1 / 1.12) * 255).astype(np.uint8))


def flat(color):
    rng = np.random.default_rng(3)
    a = np.ones((16, 16, 4))
    a[..., :3] = np.array(color) * (0.92 + 0.16 * rng.random((16, 16, 1)))
    return a


ONLY_IN_HAND = ("shell", "bandage")  # parts that only exist during a first-person clip
SKIN, SLEEVE = flat((0.72, 0.52, 0.41)), flat((0.19, 0.42, 0.45))


def box_quads(m, x0, y0, z0, x1, y1, z1):
    c = dict(origin=(-x1, y0, z0), size=(x1 - x0, y1 - y0, z1 - z0), uv={f: dict(uv=(0, 0), uv_size=(16, 16)) for f in ("north", "south", "east", "west", "up", "down")})
    return cube_quads(m, c)


def draw_item(cv, geo, m, clip, t, hide=()):
    for k, uv in geo.quads(clip, t, hide):
        cv.quad((m[:3, :3] @ k.T).T + m[:3, 3], geo.tex, uv, glow=geo.glow)


def draw_arm(cv, palm, elbow, scale):
    """The player's arm, 4x4x12: palm at one point, forearm towards the elbow, drawn as long as that needs. Both in eye space, in model units.

    The wrist bends freely, so an arm never follows a swinging weapon out of the shoulder. The game does the same in FirstPerson.java.
    """
    z = elbow - palm
    length = np.linalg.norm(z)
    z = z / length
    x = np.cross([0, 1, 0], z)
    x /= np.linalg.norm(x)
    m = np.eye(4)
    m[:3, 0], m[:3, 1], m[:3, 2], m[:3, 3] = x, np.cross(z, x), z, palm
    m = S(1 / 16) @ m @ np.diag([scale, scale, max(scale, length / 10.8), 1])
    for k, uv in box_quads(m, -2, -2, -1.2, 2, 2, 1.8):
        cv.quad(k, SKIN, uv)
    for k, uv in box_quads(m, -2.02, -2.02, 1.8, 2.02, 2.02, 10.8):
        cv.quad(k, SLEEVE, uv)


# ---------------------------------------------------------------- views
def settings(name):
    v = json.load(open(VIEW))
    return {**v["default"], **v.get(name, {})}


def first_person(name, clip, t, aim=0.0, sprint=0.0, w=480, h=270):
    geo, s = Geo(name), settings(name)
    cv = Canvas(w, h, 70)
    hip = np.array(s["hip"], float)
    m = T(*hip) @ euler(s["hip_rot"])
    if aim and "sight" in geo.by:
        sight = geo.pose()["sight"][:3, :3] @ geo.pivot("sight") + geo.pose()["sight"][:3, 3]
        am = T(-sight[0], -sight[1], -s["aim_distance"] - sight[2])
        m = (m * (1 - aim) + am * aim)
    pose = geo.pose(clip, t)
    k = S(1 / 16) @ m
    draw_item(cv, geo, k, clip, t)
    for side in ("arm_right", "arm_left"):
        if side in geo.by and geo.sample(clip, side, "scale", t, (1, 1, 1))[0] > 0.01:
            palm = m @ pose[side] @ np.array([*geo.pivot(side), 1])
            draw_arm(cv, palm[:3], np.array(s["elbow_" + side[4:]], float), s["arm_scale"])
    im = cv.image()
    d = ImageDraw.Draw(im)
    if not aim:
        d.point([(w // 2 + i, h // 2) for i in range(-3, 4)] + [(w // 2, h // 2 + i) for i in range(-3, 4)], fill=(230, 230, 230))
    return im


BODY = dict(head=(-4, 24, -4, 4, 32, 4), body=(-4, 12, -2, 4, 24, 2), leg_l=(-4, 0, -2, 0, 12, 2), leg_r=(0, 0, -2, 4, 12, 2))
CLOTH = dict(head=SKIN, body=flat((0.2, 0.5, 0.5)), leg_l=flat((0.2, 0.2, 0.42)), leg_r=flat((0.2, 0.2, 0.42)))


def third_person(name, clip, t, yaw, pitch=8, w=300, h=330, look=0.0):
    """Arm angles come from the bones right_arm and left_arm of tp_* clips, in the player's own frame, as weapon-space rotations."""
    geo, s = Geo(name), settings(name)
    cv = Canvas(w, h, 40)
    eye = T(0, 0, -62) @ R("x", pitch) @ R("y", yaw) @ T(0, -17, 0)
    cam = S(1 / 16) @ eye
    for n, b in BODY.items():
        for k, uv in box_quads(cam, *b):
            cv.quad(k, CLOTH[n], uv)
    arms = {}
    for side, x in (("right", 5), ("left", -5)):
        r = geo.sample(clip, side + "_arm", "rotation", t, (0, 0, 0))
        m = cam @ T(x, 22, 0) @ euler((-r[0], -r[1], r[2]))
        arms[side] = m
        for k, uv in box_quads(m, -3 if side == "left" else -1, -10, -2, 1 if side == "left" else 3, 2, 2):
            cv.quad(k, SKIN if False else CLOTH["body"], uv)
    # The hand, as ItemInHandLayer leaves it: forward is the direction of the fingers' front, the arm hangs along -Y.
    hold = arms["right"] @ T(1, -8.5, 0) @ R("x", -90) @ T(*s["tp_offset"]) @ euler(s["tp_rot"]) @ S(s["tp_scale"])
    draw_item(cv, geo, hold, clip, t, ONLY_IN_HAND)
    return cv.image()


def item_view(name, yaw, pitch, w=360, h=240, clip=None, t=0.0, fill=0.85):
    geo = Geo(name)
    pts = np.concatenate([k for k, _ in geo.quads(clip, t, ONLY_IN_HAND)])
    c = (pts.min(0) + pts.max(0)) / 2
    r = np.linalg.norm(pts - c, axis=1).max()
    cv = Canvas(w, h, 30)
    dist = r / math.sin(math.radians(15)) / 16 / fill
    m = T(0, 0, -dist) @ S(1 / 16) @ R("x", pitch) @ R("y", yaw) @ T(*-c)
    draw_item(cv, geo, m, clip, t, ONLY_IN_HAND)
    return cv.image()


def sheet(images, labels, cols):
    w, h = images[0].size
    rows = (len(images) + cols - 1) // cols
    out = Image.new("RGB", (w * cols, h * rows))
    d = ImageDraw.Draw(out)
    for i, im in enumerate(images):
        x, y = i % cols * w, i // cols * h
        out.paste(im, (x, y))
        d.text((x + 4, y + 3), labels[i], fill=(255, 220, 120))
    return out


def main():
    a = argparse.ArgumentParser()
    a.add_argument("mode", choices=["fp", "tp", "item"])
    a.add_argument("name")
    a.add_argument("clip", nargs="?")
    a.add_argument("--aim", action="store_true")
    a.add_argument("--frames", type=int, default=9)
    a.add_argument("--cols", type=int, default=3)
    a.add_argument("--times", help="comma separated seconds")
    a.add_argument("--size", default="384x216")
    a.add_argument("--out")
    o = a.parse_args()
    out = o.out or os.path.join(ROOT, "build/preview", f"{o.name}_{o.clip or 'item'}{'_aim' if o.aim else ''}.png")
    os.makedirs(os.path.dirname(out), exist_ok=True)
    w, h = map(int, o.size.split("x"))
    if o.mode == "item":
        views = [(-90, 0), (90, 0), (-50, 25), (140, 20)]
        im = sheet([item_view(o.name, y, p) for y, p in views], ["right side", "left side", "front", "back"], 2)
    else:
        length = Geo(o.name).clips[o.clip]["animation_length"]
        times = [float(x) for x in o.times.split(",")] if o.times else [length * i / max(o.frames - 1, 1) for i in range(o.frames)]
        if o.mode == "fp":
            im = sheet([first_person(o.name, o.clip, t, aim=1.0 if o.aim else 0.0, w=w, h=h) for t in times], [f"{t:.2f}" for t in times], o.cols)
        else:
            im = sheet([third_person(o.name, o.clip, t, y) for t in times[:3] for y in (150, 90, -30)], [f"{t:.2f}" for t in times[:3] for _ in range(3)], 3)
    im.save(out)
    print(out)


if __name__ == "__main__":
    main()
