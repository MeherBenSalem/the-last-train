"""Draws props and gates from the generated block states and models, without the game, on one contact sheet.

    python tools/modelkit/map/look.py out.png "car,van" [--yaw 180] [--mode on] [--view 35,25] [--cell 420] [--columns 4]
    python tools/modelkit/map/look.py out.png gates [--open 0.5]
"""
import argparse
import json
import math
import os

import numpy as np
from PIL import Image, ImageDraw

import mapblocks as mb

A = f"{mb.ROOT}/src/main/resources/assets/lasttrain"
TEX, STATES, MODELS = {}, {}, {}
CORNER = {      # face: top left corner, direction of u, direction of v, normal; coordinates 0 = from, 1 = to
    "up": ((0, 1, 0), (1, 0, 0), (0, 0, 1), (0, 1, 0)), "down": ((0, 0, 1), (1, 0, 0), (0, 0, -1), (0, -1, 0)), "north": ((1, 1, 0), (-1, 0, 0), (0, -1, 0), (0, 0, -1)),
    "south": ((0, 1, 1), (1, 0, 0), (0, -1, 0), (0, 0, 1)), "west": ((0, 1, 0), (0, 0, 1), (0, -1, 0), (-1, 0, 0)), "east": ((1, 1, 1), (0, 0, -1), (0, -1, 0), (1, 0, 0))}


def turn(axis, deg):
    a = math.radians(deg)
    c, s = math.cos(a), math.sin(a)
    return np.array({"x": [[1, 0, 0], [0, c, -s], [0, s, c]], "y": [[c, 0, s], [0, 1, 0], [-s, 0, c]], "z": [[c, -s, 0], [s, c, 0], [0, 0, 1]]}[axis])


def texture(ref):
    if ref not in TEX:
        im = np.asarray(Image.open(f"{A}/textures/{ref.split(':')[1]}.png").convert("RGBA")).astype(float) / 255
        if im.shape[0] > im.shape[1] and im.shape[0] % im.shape[1] == 0 and os.path.exists(f"{A}/textures/{ref.split(':')[1]}.png.mcmeta"):
            im = im[:im.shape[1]]
        TEX[ref] = im
    return TEX[ref]


def model(ref):
    if ref not in MODELS:
        MODELS[ref] = json.load(open(f"{A}/models/{ref.split(':')[1]}.json"))
    return MODELS[ref]


def quads(ref, post=np.eye(3), at=(0, 0, 0)):
    """Faces of a model as (corner, u edge, v edge, normal, texture, uv, glow), in blocks."""
    m = model(ref)
    root = turn("y", m["transform"]["rotation"]["y"]) if "transform" in m else np.eye(3)
    for e in m.get("elements", []):
        lo, hi = np.array(e["from"]) / 16, np.array(e["to"]) / 16
        r = e.get("rotation")
        er = turn(r["axis"], r["angle"]) if r else np.eye(3)
        o = np.array(r["origin"]) / 16 if r else np.zeros(3)
        for f, q in e["faces"].items():
            c, u, v, n = (np.array(k, float) for k in CORNER[f])
            p = er @ (lo + c * (hi - lo) - o) + o
            full = post @ root
            yield (full @ (p - 0.5) + 0.5 + at, full @ er @ (u * (hi - lo)), full @ er @ (v * (hi - lo)), full @ er @ n, texture(m["textures"][q["texture"][1:]]),
                   q.get("uv", [0, 0, 16, 16]), bool(q.get("neoforge_data")))


def prop_quads(name, yaw, mode, variant):
    if name not in STATES:
        STATES[name] = json.load(open(f"{A}/blockstates/{name}.json"))["variants"]
    for at, s in mb.prop(name, yaw, mode, variant):
        v = STATES[name][",".join(f"{k}={s[k]}" for k in ("facing", "mode", "part", "turn", "variant") if k in s)]
        yield from quads(v["model"], turn("y", -v.get("y", 0)), np.array(at, float))


def gate_quads(anchor, u):
    d = mb.BLOCKERS[anchor]
    for p in d["parts"]:
        if "when" in p and (p["when"] == "open") != (u >= d["passable_at"]):
            continue
        a, b = p.get("window", [0, 1])
        w = min(1, max(0, (u - a) / (b - a)))
        lerp = lambda k: (lambda c, o: c + (o - c) * w)(np.array(p.get("closed" + k, [0, 0, 0]), float), np.array(p.get("open" + k, p.get("closed" + k, [0, 0, 0])), float))
        move, rot = lerp(""), lerp("_turn")
        r = turn("y", rot[1]) @ turn("z", rot[2]) @ turn("x", rot[0])
        for i in range(p.get("repeat", 1)):
            t = move + np.array(p.get("step", [0, 0, 0])) * i
            if t[1] > p.get("hide_above", 1e9):
                break
            for c, uu, vv, n, *rest in quads("lasttrain:block/gate/" + p["model"]):
                yield (r @ ((c - [0.5, 0, 0.5]) * 8) + t, r @ uu * 8, r @ vv * 8, r @ n, *rest)


def draw(faces, view, size, boxes=()):
    """Orthographic picture. view: degrees around the prop from its front, and down."""
    faces = list(faces)
    cam = turn("x", view[1]) @ turn("y", -view[0])
    pts = np.array([cam @ (c + a * u + b * v) for c, u, v, *_ in faces for a in (0, 1) for b in (0, 1)])
    lo, hi = pts.min(0), pts.max(0)
    k = (size - 30) / max(hi[0] - lo[0], hi[1] - lo[1], 1.0)
    mid = (lo + hi) / 2
    img, depth = np.zeros((size, size, 3)) + [0.20, 0.215, 0.24], np.full((size, size), -1e9)
    sun = np.array([0.35, 0.85, 0.4]) / np.linalg.norm([0.35, 0.85, 0.4])
    for c, u, v, n, tex, uv, glow in faces:
        cn = cam @ n
        if cn[2] <= 1e-4:
            continue
        p, a, b = cam @ c - mid, cam @ u * k, cam @ v * k
        x0, y0 = size / 2 + p[0] * k, size / 2 - p[1] * k
        ax, ay, bx, by = a[0], -a[1], b[0], -b[1]
        det = ax * by - ay * bx
        if abs(det) < 1e-6:
            continue
        xs, ys = [x0, x0 + ax, x0 + bx, x0 + ax + bx], [y0, y0 + ay, y0 + by, y0 + ay + by]
        i0, i1, j0, j1 = max(0, int(min(xs))), min(size, int(max(xs)) + 2), max(0, int(min(ys))), min(size, int(max(ys)) + 2)
        if i0 >= i1 or j0 >= j1:
            continue
        yy, xx = np.mgrid[j0:j1, i0:i1]
        dx, dy = xx + 0.5 - x0, yy + 0.5 - y0
        s, t = (dx * by - dy * bx) / det, (dy * ax - dx * ay) / det
        z = p[2] + s * (cam @ u)[2] + t * (cam @ v)[2]
        ok = (s >= 0) & (s < 1) & (t >= 0) & (t < 1) & (z > depth[j0:j1, i0:i1])
        if not ok.any():
            continue
        h, w = tex.shape[:2]
        tx = np.clip(((uv[0] + (uv[2] - uv[0]) * s) / 16 * w).astype(int), 0, w - 1)
        ty = np.clip(((uv[1] + (uv[3] - uv[1]) * t) / 16 * h).astype(int), 0, h - 1)
        px = tex[ty, tx]
        ok &= px[..., 3] > 0.1
        shade = 1.0 if glow else 0.5 + 0.55 * max(0, float(n @ sun))
        img[j0:j1, i0:i1][ok] = np.clip(px[..., :3][ok] * shade, 0, 1)
        depth[j0:j1, i0:i1][ok] = z[ok]
    return Image.fromarray((img * 255).astype(np.uint8))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("out")
    ap.add_argument("names")
    ap.add_argument("--yaw", type=float, default=0)
    ap.add_argument("--mode", default="on")
    ap.add_argument("--view", default="35,25")
    ap.add_argument("--cell", type=int, default=400)
    ap.add_argument("--columns", type=int, default=4)
    ap.add_argument("--open", type=float, default=0)
    a = ap.parse_args()
    view = [float(v) for v in a.view.split(",")]
    jobs = []
    if a.names == "gates":
        jobs = [(k, gate_quads(k, a.open)) for k, d in mb.BLOCKERS.items() if d["parts"]]
    else:
        for n, b in mb.BLOCKS.items():
            if b["kind"] == "prop" and any(w == n or w.endswith("*") and w[:-1] in n for w in a.names.split(",")):
                modes = b.get("modes")
                jobs += [(n + (f" {v}" if b.get("variants") else ""), prop_quads(n, a.yaw, a.mode if modes else None, v)) for v in range(b.get("variants") or 1)]
    cols = min(a.columns, len(jobs))
    sheet = Image.new("RGB", (cols * a.cell, -(-len(jobs) // cols) * a.cell))
    for i, (label, q) in enumerate(jobs):
        im = draw(q, view, a.cell)
        ImageDraw.Draw(im).text((8, 6), label, fill=(255, 255, 255))
        sheet.paste(im, (i % cols * a.cell, i // cols * a.cell))
    sheet.save(a.out)
    print(len(jobs), "drawn")


if __name__ == "__main__":
    main()
