"""Turns docs/ANCHORS.md into lasttrain/anchors.json. The map builder may override positions with what it really built.

    python tools/mapkit/anchors.py             # planned positions
Overrides live in tools/mapkit/anchor_overrides/*.json: {name: {"s":, "side":, "dy":, "facing":, "box": [W, H, L]}}.
"""
import glob
import json
import math
import os
import re

import numpy as np

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "../.."))
LINE = None


def line():
    global LINE
    if LINE is None:
        d = json.load(open(f"{ROOT}/src/main/resources/lasttrain/route/main.json"))
        LINE = np.array(d["samples"]).reshape(-1, 3)
    return LINE


def point_at(s, side=0.0, dy=0.0):
    """World position; side is positive to the left of travel. Matches RailRoute.pointAt."""
    p = line()
    i = min(max(int(math.floor(s)), 0), len(p) - 2)
    a = p[i] + (p[i + 1] - p[i]) * (s - i)
    t = p[min(i + 1, len(p) - 1)] - p[max(i - 1, 0)]
    h = math.hypot(t[0], t[2])
    return np.array([a[0] + t[2] / h * side, a[1] + dy, a[2] - t[0] / h * side])


def yaw_at(s):
    p = line()
    i = min(max(int(s), 1), len(p) - 2)
    t = p[i + 1] - p[i - 1]
    return math.degrees(math.atan2(-t[0], t[2]))


def span(text):
    m = re.search(r"\(([-+\d.]+)\.\.([-+\d.]+)\)", text)
    return (float(m.group(1)), float(m.group(2))) if m else None


def parse(file="docs/ANCHORS.md"):
    out = {}
    for row in open(f"{ROOT}/{file}", encoding="utf-8"):
        c = [x.strip() for x in row.split("|")]
        if len(c) < 9 or not re.fullmatch(r"`[a-z]+\.[a-z0-9_]+`", c[1]) or not re.match(r"\d(\D|$)", c[2]):
            continue
        s, side, dy = (float(re.match(r"[-+\d.]+", c[i]).group()) for i in (3, 4, 5))
        a = dict(chapter=int(re.match(r"\d", c[2]).group()), s=s, side=side, dy=dy, journal_zone="[WorldJournal]" in c[7], what=c[7])
        m = re.search(r"box \(([\d.]+)×([\d.]+)×([\d.]+)\)", c[6])
        if m:
            w, h, length = map(float, m.groups())
            a["track_box"] = [*(span(c[3]) or (s - length / 2, s + length / 2)), *(span(c[4]) or (side - w / 2, side + w / 2)),
                              *(span(c[5]) or (dy, dy + h))]
        out[c[1].strip("`")] = a
    return out


_table = _extra = None
LATER = ("docs/reference/missions-zones-anchors.md", "docs/reference/mapkit-ch8.md")


def table():
    """The 114 places of docs/ANCHORS.md. They are always in anchors.json."""
    global _table
    if _table is None:
        _table = parse()
    return _table


def extra():
    """The places of release 2. They only go into anchors.json when a zone has really built them (f.anchor), so that the game can tell what is there."""
    global _extra
    if _extra is None:
        _extra = {k: v for f in LATER if os.path.exists(f"{ROOT}/{f}") for k, v in parse(f).items() if k not in table()}
    return _extra


def plan():
    """Every name that a zone may use, with its planned position."""
    return {**table(), **extra()}


def resolve(built=None):
    """All anchors with real positions: the table, then anchor_overrides/*.json, then what the zones built ({name: {s, side, dy, facing, box}})."""
    anchors = {k: dict(v) for k, v in table().items()}
    layers = [json.load(open(f)) for f in sorted(glob.glob(f"{ROOT}/tools/mapkit/anchor_overrides/*.json"))]
    for layer in [*layers, built or {}]:
        for name, o in layer.items():
            if name not in anchors:
                anchors[name] = dict(extra()[name])  # built, so it exists
            a, o = anchors[name], dict(o)
            if "box" in o:
                w, h, length = o.pop("box")
                s, side, dy = (o.get(k, a[k]) for k in ("s", "side", "dy"))
                a["track_box"] = [s - length / 2, s + length / 2, side - w / 2, side + w / 2, dy, dy + h]
            a.update(o)
    return anchors


def export(anchors, path):
    out = {}
    for name, a in anchors.items():
        p = point_at(a["s"], a["side"], a["dy"])
        yaw = a.get("facing")
        if yaw is None:
            yaw = yaw_at(a["s"])
            if abs(a["side"]) > 2:  # beside the line: face it
                c = point_at(a["s"])
                yaw = math.degrees(math.atan2(-(c[0] - p[0]), c[2] - p[2]))
        e = dict(pos=[round(float(v), 3) for v in p], facing=round(yaw, 2), s=a["s"], side=a["side"], dy=a["dy"], journal_zone=a["journal_zone"])
        if "track_box" in a:
            b = a["track_box"]
            e["track_box"] = b
            pts = np.array([point_at(s, side, dy) for s in np.linspace(b[0], b[1], max(2, int((b[1] - b[0]) / 8))) for side in b[2:4] for dy in b[4:6]])
            e["box"] = dict(min=pts.min(0).round(2).tolist(), max=pts.max(0).round(2).tolist())
        out[name] = e
    json.dump(dict(version=1, route="main", anchors=out), open(path, "w"), indent=1)
    print(len(out), "anchors,", sum("track_box" in a for a in out.values()), "boxes,", sum(a["journal_zone"] for a in out.values()), "destruction zones")
    assert set(table()) <= set(out)


def main():
    export(resolve(), f"{ROOT}/src/main/resources/lasttrain/anchors.json")


if __name__ == "__main__":
    main()
