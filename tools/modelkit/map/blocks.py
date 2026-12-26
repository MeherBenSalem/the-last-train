"""Generates the map's blocks: lasttrain/blocks.json (read by the game and by tools/mapkit), block states, models, textures, tags, names.

    python tools/modelkit/map/blocks.py            # everything
    python tools/modelkit/map/blocks.py wrecked    # only blocks whose name contains "wrecked"; blocks.json is always complete
"""
import concurrent.futures
import io
import json
import math
import os
import sys
import zlib

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path[:0] = [HERE, os.path.join(HERE, "..")]
import gates
import props
import tiles as T
from kit.materials import hexc

ROOT = os.path.abspath(f"{HERE}/../../..")
RES = f"{ROOT}/src/main/resources"
ASSETS = f"{RES}/assets/lasttrain"
WANT = sys.argv[1] if len(sys.argv) > 1 else ""
FULL = not WANT
BLOCKS, NAMES, TAGS = {}, {}, {"mineable/pickaxe": [], "climbable": [], "mineable/shovel": []}
CURRENT = ""
WRITTEN = {}      # path: content. Some files are defined twice (a default, then a better one); the last counts.
OLD = json.load(open(f"{RES}/lasttrain/blocks.json"))["blocks"] if WANT and os.path.exists(f"{RES}/lasttrain/blocks.json") else {}


def active():
    return WANT in CURRENT


def rng_of(name):
    return np.random.default_rng(zlib.crc32(name.encode()))


# ---- files ----

def store(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    if os.path.exists(path):
        with open(path, "rb") as f:
            if f.read() == data:
                return
    with open(path, "wb") as f:
        f.write(data)


def write(path, data):
    path = os.path.normpath(path)
    assert not path.endswith(".png") or WRITTEN.get(path, data) == data, f"two different pictures want the name {path}"
    WRITTEN[path] = data


def write_json(path, data):
    if active():
        write(path, json.dumps(data, separators=(",", ":")).encode())


def texture(name, img, frames=None, frametime=2, interpolate=False):
    """img: (h, w, 3 or 4) floats. frames: list of images for an animation. Returns the texture id."""
    if active():
        path = f"{ASSETS}/textures/block/{name}.png"
        stack = np.concatenate(frames) if frames else img
        if stack.shape[2] == 3:
            stack = np.dstack([stack, np.ones(stack.shape[:2])])
        Image.fromarray((np.clip(stack, 0, 1) * 255).round().astype(np.uint8), "RGBA").save(buf := io.BytesIO(), "PNG")
        write(path, buf.getvalue())
        if frames:
            write_json(path + ".mcmeta", {"animation": {"frametime": frametime, "interpolate": interpolate}})
    return f"lasttrain:block/{name}"


def model(name, data):
    write_json(f"{ASSETS}/models/block/{name}.json", data)
    return f"lasttrain:block/{name}"


def states(name, data):
    write_json(f"{ASSETS}/blockstates/{name}.json", data)


def item(name, data):
    write_json(f"{ASSETS}/models/item/block/{name}.json", data)


def add(name, kind, title, group, about, sound="metal", strength=4.0, **extra):
    global CURRENT
    CURRENT = name
    assert name not in BLOCKS, name
    BLOCKS[name] = dict(kind=kind, group=group, sound=sound, strength=strength, about=about, **extra)
    NAMES[f"block.lasttrain.{name}"] = title
    if sound in ("metal", "stone", "glass"):
        TAGS["mineable/pickaxe"].append(f"lasttrain:{name}")
    elif sound in ("gravel", "soil"):
        TAGS["mineable/shovel"].append(f"lasttrain:{name}")


GLOW = {"block_light": 15, "sky_light": 15, "ambient_occlusion": False}
SIDES = ("down", "up", "north", "south", "west", "east")


def cube_faces(tex, cull=True, glow=False, uv=None):
    f = {}
    for s in SIDES:
        t = tex if isinstance(tex, str) else tex.get(s, tex["side"])
        f[s] = dict(texture=t, **({"cullface": s} if cull else {}), **({"neoforge_data": GLOW} if glow else {}), **({"uv": uv} if uv else {}))
    return f


# ---- full blocks and their families ----

def cube(name, title, group, about, paint, variants=1, sides=None, spin=False, sound="metal", light=0, family=False, overlay=None, strength=4.0, axis=False):
    """paint(rng) -> image, or (image, glow mask) with overlay=(glow colour, core colour). sides: {"up": painter, ...}."""
    add(name, "axis" if axis else "cube", title, group, about, sound, strength, **({"light": light} if light else {}))
    models, first = [], None
    for v in range(variants):
        key = name if v == 0 else f"{name}_{v}"
        out = paint(rng_of(key))
        glow = None
        if isinstance(out, tuple):
            out, glow = out
        tex = {"side": texture(key, out)}
        for s, p in (sides or {}).items():
            if v == 0:
                t = texture(f"{name}_{s}", p(rng_of(f"{name}_{s}")))
                (tex.update(up=t, down=t) if s == "end" else tex.update({s: t}))
            else:
                tex.update({k: t for k, t in first.items() if k != "side"})
        first = first or tex
        if glow is not None:
            a, b = hexc(overlay[0]), hexc(overlay[1])
            g = texture(key + "_glow", np.dstack([a * (1 - glow[..., None]) + b * glow[..., None], (glow > 0.32).astype(float)]))
            m = dict(parent="minecraft:block/block", render_type="minecraft:cutout_mipped", textures=dict(particle=tex["side"], base=tex["side"], glow=g), elements=[
                {"from": [0, 0, 0], "to": [16, 16, 16], "faces": cube_faces("#base")}, {"from": [0, 0, 0], "to": [16, 16, 16], "faces": cube_faces("#glow", glow=True)}])
        elif len(tex) == 1:
            m = dict(parent="minecraft:block/cube_all", textures=dict(all=tex["side"]))
        else:
            m = dict(parent="minecraft:block/cube", textures={"particle": tex["side"], **{s: tex.get(s, tex["side"]) for s in SIDES}})
        models.append(model(key, m))
    if axis:
        states(name, {"variants": {"axis=y": [{"model": m} for m in models], "axis=z": [{"model": m, "x": 90} for m in models],
                                   "axis=x": [{"model": m, "x": 90, "y": 90} for m in models]}})
    else:
        states(name, {"variants": {"": [dict(model=m, **({"y": r} if r else {})) for m in models for r in ((0, 90, 180, 270) if spin else (0,))]}})
    item(name, dict(parent=models[0]))
    if family:
        tex = dict(side=first["side"], top=first.get("up", first["side"]), bottom=first.get("down", first["side"]))
        stairs(f"{name}_stairs", title + " Stairs", group, "Stairs of " + name, tex, sound, name)
        slab(f"{name}_slab", title + " Slab", group, "Slab of " + name, tex, sound, models[0])


def stairs(name, title, group, about, tex, sound, base, custom=None):
    add(name, "stairs", title, group, about, sound, 4.0, base=base)
    m = custom or {}
    for k in ("stairs", "inner_stairs", "outer_stairs"):
        if not custom:
            m[k] = model(name + {"stairs": "", "inner_stairs": "_inner", "outer_stairs": "_outer"}[k], dict(parent=f"minecraft:block/{k}", textures=tex))
    out = {}
    yaw = dict(east=0, south=90, west=180, north=270)
    for f, y0 in yaw.items():
        for half in ("bottom", "top"):
            for shape, kind, dy in (("straight", "stairs", 0), ("inner_left", "inner_stairs", -90), ("inner_right", "inner_stairs", 0),
                                    ("outer_left", "outer_stairs", -90), ("outer_right", "outer_stairs", 0)):
                y = (y0 + dy + (90 if half == "top" and shape != "straight" else 0)) % 360
                e = dict(model=m[kind], uvlock=not custom)
                if half == "top":
                    e["x"] = 180
                if y:
                    e["y"] = y
                out[f"facing={f},half={half},shape={shape}"] = e
    states(name, {"variants": out})
    item(name, dict(parent=m["stairs"]))


def slab(name, title, group, about, tex, sound, full):
    add(name, "slab", title, group, about, sound, 4.0)
    a, b = model(name, dict(parent="minecraft:block/slab", textures=tex)), model(name + "_top", dict(parent="minecraft:block/slab_top", textures=tex))
    states(name, {"variants": {"type=bottom": {"model": a}, "type=top": {"model": b}, "type=double": {"model": full}}})
    item(name, dict(parent=a))


def layers(name, title, about, paint, n, sound, variants=2, group="ground"):
    add(name, "layers", title, group, about, sound, 1.0, layers=n)
    tex = [texture(name if v == 0 else f"{name}_{v}", paint(rng_of(f"{name}{v}"))) for v in range(variants)]
    out = {}
    for i in range(1, n + 1):
        h = 16 * i / n
        apply = []
        for v, t in enumerate(tex):
            faces = {s: dict(texture="#t", cullface=s) for s in SIDES}
            if i < n:
                del faces["up"]["cullface"]
            for s in ("north", "south", "west", "east"):
                faces[s]["uv"] = [0, 16 - h, 16, 16]
            m = model(f"{name}/{i}_{v}", dict(parent="minecraft:block/thin_block", textures=dict(t=t, particle=t), elements=[{"from": [0, 0, 0], "to": [16, h, 16], "faces": faces}]))
            apply += [dict(model=m, **({"y": r} if r else {})) for r in (0, 90, 180, 270)]
        out[f"layers={i}"] = apply
    states(name, {"variants": out})
    item(name, dict(parent=f"lasttrain:block/{name}/{n // 4}_0"))


# ---- thin and connecting blocks ----

def pane(name, title, group, about, images, edge, sound="metal", translucent=False, height=16):
    add(name, "pane", title, group, about, sound, 2.0)
    rt = "minecraft:translucent" if translucent else "minecraft:cutout_mipped"
    e = texture(name + "_edge", edge)
    parts = {k: [] for k in ("post", "side", "side_alt", "noside", "noside_alt")}
    for v, im in enumerate(images):
        t = texture(name if v == 0 else f"{name}_{v}", im)
        for k in parts:
            parts[k].append(model(f"{name}/{k}_{v}", dict(parent=f"minecraft:block/template_glass_pane_{k}", render_type=rt, textures=dict(pane=t, edge=e))))

    def ap(k, y=0):
        l = [dict(model=m, **({"y": y} if y else {})) for m in parts[k]]
        return l if len(l) > 1 else l[0]
    states(name, {"multipart": [{"apply": ap("post")}, {"when": {"north": "true"}, "apply": ap("side")}, {"when": {"east": "true"}, "apply": ap("side", 90)},
                                {"when": {"south": "true"}, "apply": ap("side_alt")}, {"when": {"west": "true"}, "apply": ap("side_alt", 90)},
                                {"when": {"north": "false"}, "apply": ap("noside")}, {"when": {"east": "false"}, "apply": ap("noside_alt")},
                                {"when": {"south": "false"}, "apply": ap("noside_alt", 90)}, {"when": {"west": "false"}, "apply": ap("noside", 270)}]})
    item(name, dict(parent="minecraft:item/generated", textures=dict(layer0=f"lasttrain:block/{name}")))


def box(a, b, tex, faces=SIDES, cull=(), uv=None, **kw):
    f = {}
    for s in faces:
        f[s] = dict(texture=tex if isinstance(tex, str) else tex.get(s, tex["side"]), **({"cullface": s} if s in cull else {}))
        if uv:
            f[s]["uv"] = uv
    return dict({"from": list(a), "to": list(b), "faces": f}, **kw)


def pipe(name, title, about, paint, r, group="pipes", flange=True, sound="metal"):
    add(name, "pipe", title, group, about, sound, 3.0, radius=r)
    t, e = texture(name, paint(rng_of(name))), texture(name + "_end", paint(rng_of(name + "e")) * 0.8)
    lo, hi = 8 - r, 8 + r
    tx = dict(p=t, e=e, particle=t)
    core = model(name + "/core", dict(parent="minecraft:block/block", textures=tx, elements=[box((lo, lo, lo), (hi, hi, hi), "#p")]))
    el = [box((lo, lo, 0), (hi, hi, lo), dict(side="#p", north="#e"), faces=("north", "up", "down", "east", "west"), cull=("north",))]
    if flange:
        q = min(1.2, 8 - r)
        el.append(box((lo - q, lo - q, 0), (hi + q, hi + q, 1.2), "#e", cull=("north",)))
    arm = model(name + "/arm", dict(parent="minecraft:block/block", textures=tx, elements=el))
    rot = dict(north={}, east={"y": 90}, south={"y": 180}, west={"y": 270}, up={"x": 270}, down={"x": 90})
    states(name, {"multipart": [{"apply": {"model": core}}] + [{"when": {d: "true"}, "apply": dict(model=arm, **q)} for d, q in rot.items()]})
    item(name, dict(parent="minecraft:block/block", textures=tx, elements=[box((lo, 0, lo), (hi, 16, hi), "#p")]))


def multiface(name, title, group, about, images, sound="gravel", glow=None, light=0):
    """Flat decals for any side of a block. glow: list of emissive images shown over them."""
    add(name, "multiface", title, group, about, sound, 0.2, collision=False, **({"light": light} if light else {}))
    apply = []
    for v, im in enumerate(images):
        key = name if v == 0 else f"{name}_{v}"
        tex = dict(t=texture(key, im), particle=f"lasttrain:block/{key}")
        el = [box((0, 0, 0.1), (16, 16, 0.1), "#t", faces=("north", "south"), shade=False)]
        if glow:
            tex["g"] = texture(key + "_glow", glow[v])
            g = box((0, 0, 0.12), (16, 16, 0.12), "#g", faces=("north", "south"), shade=False)
            for f in g["faces"].values():
                f["neoforge_data"] = GLOW
            el.append(g)
        apply.append(model(key, dict(ambientocclusion=False, render_type="minecraft:cutout_mipped", textures=tex, elements=el)))
    rot = dict(north={}, east={"y": 90}, south={"y": 180}, west={"y": 270}, up={"x": 270}, down={"x": 90})
    states(name, {"multipart": [{"when": {d: "true"}, "apply": [dict(model=m, **q) for m in apply]} for d, q in rot.items()]})
    item(name, dict(parent="minecraft:item/generated", textures=dict(layer0=f"lasttrain:block/{name}")))


def cross(name, title, group, about, images, sound="grass", glow=None, light=0, hang=False):
    add(name, "cross", title, group, about, sound, 0.1, collision=False, **({"light": light} if light else {}))
    apply = []
    for v, im in enumerate(images):
        key = name if v == 0 else f"{name}_{v}"
        tex = dict(t=texture(key, im), particle=f"lasttrain:block/{key}")
        el = []
        for y in (45, -45):
            q = dict(shade=False, rotation=dict(origin=[8, 8, 8], axis="y", angle=y, rescale=True))
            el.append(box((0.8, 0, 8), (15.2, 16, 8), "#t", faces=("north", "south"), uv=[0, 0, 16, 16], **q))
            if glow:
                tex["g"] = texture(key + "_glow", glow[v])
                g = box((0.8, 0, 8), (15.2, 16, 8), "#g", faces=("north", "south"), uv=[0, 0, 16, 16], **q)
                for f in g["faces"].values():
                    f["neoforge_data"] = GLOW
                el.append(g)
        apply.append(model(key, dict(ambientocclusion=False, render_type="minecraft:cutout_mipped", textures=tex, elements=el)))
    states(name, {"variants": {"": [dict(model=m) for m in apply]}})
    item(name, dict(parent="minecraft:item/generated", textures=dict(layer0=f"lasttrain:block/{name}")))


# ---- props ----

def dither(rgba):
    """Final touch for painted props: calmer rust, and glass on a cut-out surface as an ordered pattern."""
    c = rgba[..., :3]
    hi, lo = c.max(2), c.min(2)
    orange = (c[..., 0] == hi) & (c[..., 1] > c[..., 2]) & (c[..., 1] < c[..., 0] * 0.68) & (hi < 0.75)
    calm = np.where(orange, 0.34 * np.clip((hi - lo) / (hi + 1e-6) - 0.35, 0, 0.4) / 0.4, 0)[..., None]
    rgba = np.dstack([c + ((c @ [0.35, 0.5, 0.15])[..., None] - c) * calm, rgba[..., 3]])
    h, w = rgba.shape[:2]
    b = np.array([[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]) / 16 + 1 / 32
    t = np.tile(b, (h // 4 + 1, w // 4 + 1))[:h, :w]
    out = rgba.copy()
    out[..., 3] = (rgba[..., 3] > t).astype(float)
    return out


def rot_y(a):
    """Clockwise seen from above, like the y of a block state."""
    a = math.radians(a)
    return np.array([[math.cos(a), 0, -math.sin(a)], [0, 1, 0], [math.sin(a), 0, math.cos(a)]])


def axis_rot(rot):
    """Element rotation as (axis, angle, matrix), right-handed as in block models."""
    if not rot or not any(rot):
        return None
    k = [i for i in range(3) if rot[i]]
    assert len(k) == 1 and abs(rot[k[0]]) in (22.5, 45), f"props turn about one axis by 22.5 or 45 degrees, not {rot}"
    a, c, s = k[0], math.cos(math.radians(rot[k[0]])), math.sin(math.radians(rot[k[0]]))
    m = np.array([[[1, 0, 0], [0, c, -s], [0, s, c]], [[c, 0, s], [0, 1, 0], [-s, 0, c]], [[c, -s, 0], [s, c, 0], [0, 0, 1]]][a])
    return "xyz"[a], float(rot[k[0]]), m


def merge(grid, r):
    """Greedy boxes covering a boolean cell grid; r is the size of one step in 1/16 block."""
    g, out = grid.copy(), []
    n = g.shape[0]
    for y in range(n):
        for z in range(n):
            for x in range(n):
                if not g[x, y, z]:
                    continue
                x1 = x
                while x1 < n and g[x1, y, z]:
                    x1 += 1
                z1 = z
                while z1 < n and g[x:x1, y, z1].all():
                    z1 += 1
                y1 = y
                while y1 < n and g[x:x1, y1, z:z1].all():
                    y1 += 1
                g[x:x1, y:y1, z:z1] = False
                out.append([x * r, y * r, z * r, x1 * r, y1 * r, z1 * r])
    return out


def paint(s):
    """Packs and paints a sketch. Cubes made of "lamp" show the animated lamp texture instead of a painted area."""
    for c in s.root.cubes:
        c["lamp"] = c["mat"] == "lamp"
        if c["lamp"]:
            c["mat"] = props.Mat.flat("#777777")
    s.m.build()
    return s


def cut(s, size):
    """Splits a sketch into axis pieces no longer than a block, keeping which part of the painted area each one shows."""
    w, h, l = size
    ax, az = (w * 8 if w % 2 else w * 8 - 8), (l * 8 if l % 2 else l * 8 - 8)
    out = []
    glow = s.m.glow
    for c, soft in zip(s.root.cubes, s.soft):
        o, z = np.array(c["origin"]), np.array(c["size"])
        r = axis_rot(c["rot"])
        piv = np.array(c["pivot"] if c["pivot"] is not None else o + z / 2, float)
        cuts = []
        for i, off in enumerate((ax - 8, 0, az - 8)):
            a, b = o[i], o[i] + z[i]
            if r is None:
                g = off + 16 * np.arange(math.ceil((a - off) / 16 + 1e-6), math.floor((b - off) / 16 - 1e-6) + 1)
            else:
                k = max(1, math.ceil(z[i] / 16 - 1e-6))
                g = a + z[i] * np.arange(1, k) / k
            p = np.concatenate([[a], g, [b]])
            if len(p) > 2 and p[1] - p[0] < 0.35:       # do not leave slivers
                p = np.delete(p, 1)
            if len(p) > 2 and p[-1] - p[-2] < 0.35:
                p = np.delete(p, -2)
            cuts.append(p)
        for i in range(len(cuts[0]) - 1):
            for j in range(len(cuts[1]) - 1):
                for k in range(len(cuts[2]) - 1):
                    lo = np.array([cuts[0][i], cuts[1][j], cuts[2][k]])
                    hi = np.array([cuts[0][i + 1], cuts[1][j + 1], cuts[2][k + 1]])
                    faces = {}
                    for f, (x, y, fw, fh) in c["uv"].items():
                        n, at = dict(west=(0, 0), east=(0, 1), down=(1, 0), up=(1, 1), north=(2, 0), south=(2, 1))[f]
                        if abs((lo if at == 0 else hi)[n] - (o[n] + at * z[n])) > 1e-6:
                            continue
                        a, b = (lo - o) / np.maximum(z, 1e-9), (hi - o) / np.maximum(z, 1e-9)
                        u0, u1 = dict(north=(1 - b[0], 1 - a[0]), south=(a[0], b[0]), west=(a[2], b[2]), east=(1 - b[2], 1 - a[2]), up=(a[0], b[0]), down=(a[0], b[0]))[f]
                        v0, v1 = (a[2], b[2]) if f == "up" else (1 - b[2], 1 - a[2]) if f == "down" else (1 - b[1], 1 - a[1])
                        lit = glow is not None and glow[y:y + fh, x:x + fw, 3].mean() > 0.5
                        faces[f] = ((x + u0 * fw, y + v0 * fh, x + u1 * fw, y + v1 * fh), lit, c["lamp"])
                    out.append(dict(lo=lo, hi=hi, rot=r, piv=piv, faces=faces, soft=soft))
    return out, np.array([ax, 0, az], float)


def cells_of(pieces, anchor, angle, res, column=0):
    """Assigns pieces to blocks for one heading. Returns {cell: ([(piece)], boxes)}. Props one block wide keep to their own column
    of that many blocks, so neighbours can stand side by side; what sticks out is still drawn. Slivers of a large prop go to the next block."""
    R = rot_y(angle)
    out = {(0, 0, 0): ([], [])}
    for p in pieces:
        c = (p["lo"] + p["hi"]) / 2
        if p["rot"]:
            c = p["rot"][2] @ (c - p["piv"]) + p["piv"]
        q = R @ (c - anchor) + [8, 0, 8]
        cell = tuple(int(v) for v in np.floor(q / 16 + 1e-7))
        if column:
            cell = (0, min(max(cell[1], 0), column - 1), 0)
        out.setdefault(cell, ([], []))[0].append(p)
    solid = [p for p in pieces if not p["soft"]]
    if solid:
        pts = np.concatenate([np.array([[(p["lo"], p["hi"])[a][0], (p["lo"], p["hi"])[b][1], (p["lo"], p["hi"])[c][2]] for a in (0, 1) for b in (0, 1) for c in (0, 1)])
                              if not p["rot"] else ((np.array([[(p["lo"], p["hi"])[a][0], (p["lo"], p["hi"])[b][1], (p["lo"], p["hi"])[c][2]] for a in (0, 1) for b in (0, 1) for c in (0, 1)]) - p["piv"]) @ p["rot"][2].T + p["piv"]) for p in solid])
        w = (pts - anchor) @ R.T + [8, 0, 8]
        lo, hi = np.floor(w.min(0) / 16 + 0.01).astype(int), np.ceil(w.max(0) / 16 - 0.01).astype(int)
        lo[1] = max(lo[1], 0)
        n = 16 // res
        ax = [np.arange(lo[i] * n, max(hi[i], lo[i] + 1) * n) * res + res / 2 for i in range(3)]
        g = np.stack(np.meshgrid(*ax, indexing="ij"), -1)
        m = (g - [8, 0, 8]) @ R + anchor
        occ = np.zeros(g.shape[:3], bool)
        for p in solid:
            q = (m - p["piv"]) @ p["rot"][2] + p["piv"] if p["rot"] else m
            mid, half = (p["lo"] + p["hi"]) / 2, np.maximum((p["hi"] - p["lo"]) / 2, res * 0.51)
            occ |= (np.abs(q - mid) <= half).all(-1)
        for i in range(occ.shape[0] // n):
            for j in range(occ.shape[1] // n):
                for k in range(occ.shape[2] // n):
                    o = occ[i * n:i * n + n, j * n:j * n + n, k * n:k * n + n]
                    c = (int(lo[0]) + i, int(lo[1]) + j, int(lo[2]) + k)
                    if o.any() and (c[0] == c[2] == 0 if column else o.mean() > 0.05 or not any(c)):
                        out.setdefault(c, ([], []))[1].extend(merge(o, res))
    if not column:
        firm = [c for c in out if out[c][1]] or [(0, 0, 0)]
        for c in [c for c in out if not out[c][1] and any(c)]:
            near = min(firm, key=lambda f: sum(abs(a - b) for a, b in zip(f, c)))
            if max(abs(a - b) for a, b in zip(near, c)) <= 1:
                out[near][0].extend(out.pop(c)[0])
    return out


def elements(pieces, anchor, cell, angle, tex_size, lamp):
    R, c = rot_y(angle), np.array(cell, float)
    d = -anchor + R.T @ (-16 * c + [0, -8, 0]) + 8
    out = []
    r4 = lambda v: [round(float(x), 4) for x in v]
    for p in pieces:
        faces = {}
        for f, (uv, lit, is_lamp) in p["faces"].items():
            if is_lamp:
                faces[f] = dict(texture="#lamp", uv=[0, 0, 16, 16], **({"neoforge_data": GLOW} if lamp else {}))
            else:
                faces[f] = dict(texture="#t", uv=r4((uv[0] * 16 / tex_size[0], uv[1] * 16 / tex_size[1], uv[2] * 16 / tex_size[0], uv[3] * 16 / tex_size[1])),
                                **({"neoforge_data": GLOW} if lit else {}))
        if not faces:
            continue
        e = {"from": r4(np.clip(p["lo"] + d, -16, 32)), "to": r4(np.clip(p["hi"] + d, -16, 32)), "faces": faces}
        if p["rot"]:
            e["rotation"] = dict(origin=r4(p["piv"] + d), axis=p["rot"][0], angle=p["rot"][1])
        out.append(e)
    return out


LIGHT = dict(emergency_lamp_flicker=(0, 12, 9), emergency_lamp_red=(0, 9, 7), warning_beacon_spin=(0, 10), warning_beacon_red=(0, 9), tube_light=(0, 13, 8), work_light=(0, 15),
             flood_light=(0, 15), signal_head=(0, 6, 6), exit_sign=(0, 5), switch_console=(2, 3, 0), gate_lever=(1, 2, 0), breaker_console=(0, 4, 2), control_console=(0, 7, 3),
             radio_desk=(0, 6, 3), diesel_generator=(0, 5, 2), fuel_pump_vintage=(0, 9), bio_containment_pod=(0, 9, 4), server_rack=(0, 4, 2), transformer=(0, 2),
             window_lamp=(0, 12), lighthouse_lamp=(0, 15), alarm_siren=(0, 5), hand_winch=(0, 3, 2), water_pump=(1, 3), derailer_shoe=(3, 3))
TRANSLUCENT = {"bio_containment_pod"}
SOUND = dict(sandbags_barricade="cloth", jersey_barrier="stone", tire_stack="cloth", traffic_cone="cloth", pallet="wood", workbench="wood", waiting_bench="wood", desk_wreck="wood",
             radio_desk="wood", cable_reel="wood", field_cot="cloth", rubble_chunks="gravel", window_lamp="glass", lighthouse_lamp="glass", wheel_chock="wood")
GROUP = dict(consoles=("switch_console", "gate_lever", "breaker_console", "control_console", "radio_desk", "diesel_generator", "server_rack", "transformer", "bio_containment_pod",
                       "fuel_pump_vintage", "hand_winch", "water_pump", "derailer_shoe", "alarm_siren"),
             lamps=("tube_light", "work_light", "flood_light", "signal_head", "exit_sign", "window_lamp", "lighthouse_lamp"),
             storage=("supply_locker_world", "supply_crate", "metal_shelf", "workbench", "jerrycans", "steel_drum", "pallet", "cable_reel"),
             barricades=("sandbags_barricade", "jersey_barrier", "razor_wire", "traffic_cone", "buffer_stop", "wheel_chock"),
             wrecks=("wrecked_car", "wrecked_hatchback", "wrecked_van", "wrecked_truck", "wrecked_tank", "wrecked_helicopter", "car_wheel", "car_door", "engine_block", "rotor_blade",
                     "vehicle_debris", "tire_stack"))


def levels(name):
    """Light for off, on and fault. Without a fault level the block is dark, like its look."""
    l = LIGHT.get(name, (0, 0))
    return list(l) if len(l) == 3 else [*l, l[0]]


def title_of(name):
    return name.replace("_world", "").replace("_spin", "").replace("_vintage", "").replace("_", " ").title()


def prop(name):
    fn, size, density, modes, variants, turns, about = props.PROPS[name]
    if name in OLD and WANT not in name:
        BLOCKS[name], NAMES[f"block.lasttrain.{name}"] = OLD[name], title_of(name)
        TAGS["mineable/pickaxe"] += [f"lasttrain:{name}"] if OLD[name]["sound"] in ("metal", "stone", "glass") else []
        return
    group = next((g for g, l in GROUP.items() if name in l), "furniture")
    add(name, "prop", title_of(name), group, about, SOUND.get(name, "metal"), 5.0, size=list(size))
    b = BLOCKS[name]
    if modes:
        b["modes"] = list(modes)
        b["light_by_mode"] = levels(name)
    if variants:
        b["variants"] = variants
    if turns:
        b["turns"] = 4
    looks = [(m, v) for m in (modes or (None,)) for v in range(variants or 1)]
    big = size[0] * size[1] * size[2] > 2
    small_res, res = 2, 4 if big else 2
    entries, shapes, n_parts = {}, {}, 1
    empty = model("empty", dict(textures=dict(particle="lasttrain:block/steel_panel"), elements=[]))
    tilt = 1.0
    if name == "razor_wire":
        b.update(collision=False, hurts=True)
    grids = {}
    for m, v in looks:
        s = props.sketch(name, m or "off", v)
        paint(s)
        key = name + (f"_{m}" if m else "") + (f"_{v}" if variants else "")
        tex = s.m.tex if name in TRANSLUCENT else dither(s.m.tex)
        t = texture(key, tex)
        lamp = None
        if any(c["lamp"] for c in s.root.cubes):
            lamp = lamp_texture("tube_light", props.COLD, m)
        pieces, anchor = cut(s, size)
        for turn in range(4 if turns else 1):
            cells = cells_of(pieces, anchor, 22.5 * turn, res, size[1] if size[0] == size[2] == 1 else 0)
            order = [(0, 0, 0)] + sorted(c for c in cells if c != (0, 0, 0))
            grids.setdefault((turn, v if variants else 0), {})[m] = (cells, order)
            lay = [[list(c), cells[c][1]] for c in order]
            sk = f"{turn}" + (f"/{v}" if variants else "")
            if sk not in shapes or m == modes[0]:
                shapes[sk] = lay
            n_parts = max(n_parts, len(shapes[sk]))
            index = {tuple(c): i for i, (c, _) in enumerate(shapes[sk])}
            for c in order:
                if c not in index:          # a moving detail reaches into a new block in this mode: give it to the nearest known one
                    index[c] = min(range(len(shapes[sk])), key=lambda i: sum(abs(a - b) for a, b in zip(shapes[sk][i][0], c)))
            by_part = {}
            for c in order:
                by_part.setdefault(index[c], []).extend(elements(cells[c][0], anchor, shapes[sk][index[c]][0], 22.5 * turn, s.m.size, m != "off"))
            for i in range(len(shapes[sk])):
                el = by_part.get(i)
                ref = empty
                if el:
                    data = dict(parent="minecraft:block/block", render_type="minecraft:translucent" if name in TRANSLUCENT else "minecraft:cutout_mipped", loader="neoforge:elements",
                                textures=dict(t=t, particle=t, **({"lamp": lamp} if lamp else {})), elements=el)
                    if turn:
                        data["transform"] = {"rotation": {"y": -22.5 * turn}, "origin": "center"}
                    ref = model(f"{name}/{(m + '_') if m else ''}{v}_{turn}_{i}", data)
                for shown in ((m, "fault") if m == "off" and "fault" not in modes else (m,)):      # no fault look of its own: dark
                    for f, y in dict(north=0, east=90, south=180, west=270).items():
                        k = [("facing", f)] + ([("mode", shown)] if m else []) + [("part", i)] + ([("turn", turn)] if turns else []) + ([("variant", v)] if variants else [])
                        entries[tuple(k)] = dict(model=ref, **({"y": y} if y else {}))
    b["parts"] = n_parts
    b["cells"] = shapes
    out = {}
    for k, e in entries.items():
        d = dict(k)
        if n_parts == 1:
            d.pop("part")
        out[",".join(f"{a}={c}" for a, c in d.items())] = e
    for (turn, v), _ in list(grids.items()):       # unused part numbers of shorter layouts
        sk = f"{turn}" + (f"/{v}" if variants else "")
        for i in range(len(shapes[sk]), n_parts):
            for m in (("off", "on", "fault") if modes else (None,)):
                for f in ("north", "east", "south", "west"):
                    out[",".join([f"facing={f}"] + ([f"mode={m}"] if m else []) + [f"part={i}"] + ([f"turn={turn}"] if turns else []) + ([f"variant={v}"] if variants else []))] = dict(model=empty)
    states(name, {"variants": out})
    item(name, dict(parent=f"lasttrain:block/{name}/{(modes[0] + '_') if modes else ''}0_0_0"))


def lamp_texture(name, color, mode):
    """Lamp glass. off: dark; on: bright; fault: an irregular flicker with short outages."""
    r = rng_of(name)
    c, base = hexc(color), T.fbm(r, 9, 2, 16)[..., None]
    yy, xx = np.mgrid[0:16, 0:16]
    core = np.exp(-((xx - 7.5) ** 2 + (yy - 7.5) ** 2) / 30)[..., None]
    on = np.clip(c * (0.80 + 0.2 * base) * (1 - core * 0.6) + np.array([1, 0.96, 0.86]) * core * 0.62 + c * core * 0.2, 0, 1)
    off = c * 0.16 + 0.06 + 0.04 * base
    if mode == "off":
        return texture(f"{name}_glass_off", off)
    if mode == "on":
        return texture(f"{name}_glass_on", on)
    level = np.ones(48)
    for at, l, k in ((5, 1, 0.35), (7, 2, 0.1), (17, 1, 0.5), (25, 6, 0.06), (32, 1, 0.3), (34, 2, 0.12), (41, 1, 0.6)):
        level[at:at + l] = k
    return texture(f"{name}_glass_fault", None, frames=[off * (1 - a) + on * a for a in level], frametime=2)


def beacon_texture(name, color):
    """Four faces share one strip: the beam sweeps past each face a quarter turn later."""
    c = hexc(color)
    out = []
    for face in range(4):
        frames = []
        for f in range(16):
            x = (np.arange(16) + 0.5) / 16 - 0.5
            a = ((f / 16 - face / 4 + 0.5) % 1 - 0.5) * 4
            beam = np.exp(-((x - a) / 0.30) ** 2)[None, :, None]
            frames.append(np.clip(np.zeros((16, 16, 3)) + c * (0.30 + 0.7 * beam) + beam * 0.5 * np.array([1, 0.95, 0.8]), 0, 1))
        out.append(texture(f"{name}_{'nesw'[face]}", None, frames=frames, frametime=1, interpolate=True))
    return out


def mounted(name):
    fn, modes, color, about = props.MOUNTED[name]
    add(name, "mounted", title_of(name), "lamps", about, "metal", 3.0, modes=list(modes), light_by_mode=levels(name))
    apply = {}
    boxes = None
    for m in modes:
        s = props.sketch(name, m)
        paint(s)
        t = texture(f"{name}_body", dither(s.m.tex))
        pieces, anchor = cut(s, (1, 1, 1))
        cells = cells_of(pieces, anchor, 0, 2, 1)
        boxes = boxes or cells[(0, 0, 0)][1]
        el = elements(pieces, anchor, (0, 0, 0), 0, s.m.size, m != "off")
        tex = dict(t=t, particle=t)
        if "beacon" in name and m == "on":
            sides = beacon_texture(name, color)
            for k, f in enumerate(("north", "east", "south", "west")):
                tex[f] = sides[k]
            tex["lamp"] = sides[0]
            for e in el:
                for f, q in e["faces"].items():
                    if q["texture"] == "#lamp" and f in tex:
                        q["texture"] = "#" + f
        else:
            tex["lamp"] = lamp_texture(name, color, m)
        apply[m] = model(f"{name}/{m}", dict(parent="minecraft:block/block", render_type="minecraft:cutout", textures=tex, elements=el))
    BLOCKS[name]["shape"] = boxes
    rot = dict(up={}, down={"x": 180}, north={"x": 90}, south={"x": 90, "y": 180}, west={"x": 90, "y": 270}, east={"x": 90, "y": 90})
    apply.setdefault("fault", apply["off"])
    states(name, {"variants": {f"facing={d},mode={m}": dict(model=apply[m], **q) for d, q in rot.items() for m in ("off", "on", "fault")}})
    item(name, dict(parent=apply[modes[-1] if "fault" not in modes else "on"]))


def flat(name, title, group, about, images, sound="metal", depth=0.0, z=15.9, variants=True, cutout=True, collision=False, glow=()):
    """A picture on the wall behind the block: posters, graffiti, signs. The wall is on the south side when facing north."""
    add(name, "prop", title, group, about, sound, 0.5, size=[1, 1, 1], parts=1, collision=collision, **({"variants": len(images)} if len(images) > 1 else {}))
    out, cells = {}, {}
    for v, im in enumerate(images):
        key = f"{name}_{v}" if len(images) > 1 else name
        t = texture(key, im)
        a, b = (0, 0, z - depth), (16, 16, z)
        m = model(key, dict(ambientocclusion=False, render_type="minecraft:cutout_mipped", textures=dict(t=t, particle=t),
                            elements=[box(a, b, "#t", faces=("north", "south") if depth < 0.3 else SIDES)]))
        cells[f"0/{v}" if len(images) > 1 else "0"] = [[[0, 0, 0], [[0, 0, int(z - depth), 16, 16, 16]]]]
        for f, y in dict(north=0, east=90, south=180, west=270).items():
            out[f"facing={f}" + (f",variant={v}" if len(images) > 1 else "")] = dict(model=m, **({"y": y} if y else {}))
    BLOCKS[name]["cells"] = cells
    states(name, {"variants": out})
    item(name, dict(parent="minecraft:item/generated", textures=dict(layer0=f"lasttrain:block/{name}_0" if len(images) > 1 else f"lasttrain:block/{name}")))


import catalogue  # noqa: E402  (the list itself; it uses the functions above)


def main():
    catalogue.build(sys.modules[__name__])
    global CURRENT, WANT
    WANT = ""
    order = ("ground", "masonry", "metal", "structure", "pipes", "windows", "fences", "consoles", "lamps", "storage", "furniture", "barricades", "wrecks", "signs", "decals", "infection", "gates")
    assert {b["group"] for b in BLOCKS.values()} <= set(order), {b["group"] for b in BLOCKS.values()} - set(order)
    blocks = dict(sorted(BLOCKS.items(), key=lambda e: order.index(e[1]["group"])))
    json.dump(dict(version=1, blocks=blocks, blockers=gates.BLOCKERS), open(f"{RES}/lasttrain/blocks.json", "w"), separators=(",", ":"))
    lang = f"{ROOT}/src/main/lang/map.json"
    old = json.load(open(lang)) if os.path.exists(lang) else {}
    keep = {k: v for k, v in old.items() if not k.startswith("block.lasttrain.")}
    json.dump(dict(sorted({**keep, **NAMES}.items())), open(lang, "w"), indent=1)
    for tag, l in TAGS.items():
        if l:
            write_json(f"{RES}/data/minecraft/tags/block/{tag}.json", dict(values=sorted(l)))
    with concurrent.futures.ThreadPoolExecutor(6) as pool:
        list(pool.map(store, WRITTEN, WRITTEN.values()))
    if FULL:      # files of blocks that no longer exist
        for d in ("blockstates", "models/block", "models/item/block", "textures/block"):
            for where, _, names in os.walk(f"{ASSETS}/{d}"):
                for n in names:
                    if os.path.normpath(f"{where}/{n}") not in WRITTEN:
                        os.remove(f"{where}/{n}")
    import doc
    doc.main()
    print(len(blocks), "blocks,", len(WRITTEN), "files,", os.path.getsize(f"{RES}/lasttrain/blocks.json") // 1024, "KB blocks.json")


if __name__ == "__main__":
    main()
