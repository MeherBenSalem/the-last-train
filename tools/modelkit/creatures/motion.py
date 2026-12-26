"""Works on a finished skeleton: keeps creatures on the ground and measures how fast a gait really carries them."""
import json
import os
import sys

import numpy as np

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
from preview import FLIP, about, rot, sample  # noqa: E402


class Rig:
    """Corner points of every cube, grouped by bone, posed by the same mathematics as the preview."""

    def __init__(self, geo_path):
        g = json.load(open(geo_path))["minecraft:geometry"][0]
        self.bones = {b["name"]: b for b in g["bones"]}
        self.points = {}
        for n, b in self.bones.items():
            pts = []
            for c in b.get("cubes", ()):
                lo, hi = FLIP * c["origin"], FLIP * (np.array(c["origin"], float) + c["size"])
                p = np.array([(x, y, z, 1) for x in (lo[0], hi[0]) for y in (lo[1], hi[1]) for z in (lo[2], hi[2])])
                pts.append(p @ about(FLIP * c["pivot"], rot(*c["rotation"])).T if "rotation" in c else p)
            if pts:
                self.points[n] = np.concatenate(pts)

    def pose(self, clip, t, names=None):
        mats = {}

        def matrix(n):
            if n not in mats:
                b, a = self.bones[n], clip["bones"].get(n, {})
                r = np.array(b.get("rotation", (0, 0, 0)), float) + sample(a.get("rotation"), t, (0, 0, 0))
                m = about(FLIP * b["pivot"], rot(*r), FLIP * sample(a.get("position"), t, (0, 0, 0)), sample(a.get("scale"), t, (1, 1, 1)))
                mats[n] = matrix(b["parent"]) @ m if b.get("parent") else m
            return mats[n]
        return {n: (self.points[n] @ matrix(n).T)[:, :3] for n in (names or self.points) if n in self.points}


def settle(a, rig, clip, air=None, names=None, steps=None, depth=0.0):
    """Moves the root so that the lowest point rests on the ground at every moment. air: {time: units} of real flight. depth: how far flesh gives way."""
    c = a.clips[clip]
    length = c["animation_length"]
    n = steps or max(6, int(round(length * 16)))
    ch = c["bones"].setdefault("root", {})
    old = ch.get("position")
    keys = {}
    ch.pop("position", None)
    lift = sorted((air or {0: 0}).items())
    for i in range(n + 1):
        t = length * i / n
        low = min(p[:, 1].min() for p in rig.pose(c, t, names).values())
        base = sample(old, t, (0, 0, 0))
        keys[t] = (base[0], -low - depth + float(np.interp(t, [k for k, _ in lift], [v for _, v in lift])), base[2])
    a.pos(clip, "root", keys)


def gait(a, rig, clip, feet, axis=2, away=-1, duty=None):
    """Blocks per second at which the foot on the ground stands still. The result is stored in the clip as "stride" (GeckoLib
    ignores it, the game code reads it). axis/away: travel direction, up for climbing loops. duty: with many feet, the share of the cycle each
    one spends on the ground; its travel is then measured directly."""
    c = a.clips[clip]
    length = c["animation_length"]
    n = 48
    low = 1 if axis == 2 else 2
    speeds = []
    track = [{f: rig.pose(c, length * i / n, feet)[f] for f in feet} for i in range(n)]
    if duty:
        reach = [np.ptp([track[i][f][:, axis].mean() for i in range(n)]) for f in feet]
        c["stride"] = round(float(np.median(reach)) / (duty * length) / 16, 3)
        return c["stride"]
    for i in range(n):
        now, then = track[i], track[(i + 1) % n]
        # The supporting foot: lowest on the ground, or furthest forward on a wall.
        f = min(feet, key=lambda f: now[f][:, low].min())
        speeds.append((then[f][:, axis].mean() - now[f][:, axis].mean()) * -away * n / length / 16)
    v = float(np.median([s for s in speeds if s > 0] or [0]))
    c["stride"] = round(v, 3)
    return v

