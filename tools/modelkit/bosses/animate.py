"""Authoring of boss clips: key poses of a few controls (hips, spine, hands, feet) are smoothed, solved and baked to bones.

Hands and feet are given as places in the creature's own space, so contacts stay put. The game solves the same limbs again with
rig/Rig.java where a hand must meet the train or a foot must meet the ground.
"""
import json
import math
import os

import numpy as np

from rig import Rig, sample
from sculpt import G, basis, euler


class Actor:
    """How a creature's controls move its bones. fk: control name -> bone (rotation in degrees). Everything is in file units."""

    def __init__(self, geo, rest, fk, solve):
        self.rig, self.rest, self.fk, self.solve_limbs = Rig(geo), rest, fk, solve
        self.clips = {}

    def pose(self, c):
        r = self.rig.reset()
        for k, bone in self.fk.items():
            if k in c:
                r.rot[bone] = np.array(c[k], float)
        if "hips" in c:
            r.pos["hips"] = np.array(c["hips"], float)
        r.dirty()
        self.solve_limbs(r, c)
        r.dirty()
        return r

    def clip(self, name, length, keys, loop=False, extra=None, rate=0.1, events=()):
        """keys: {time: {control: value}}. A control left out of a key is not pinned there. extra(t, controls) adds layered motion."""
        tracks = {}
        names = set(self.rest)
        for k in keys.values():
            names |= set(k)
        for n in names:
            ks = {t: np.atleast_1d(np.array(k[n], float)) for t, k in keys.items() if n in k}
            if not ks:
                ks = {0: np.atleast_1d(np.array(self.rest[n], float))}
            tracks[n] = {str(t): {"post": {"vector": v}} for t, v in sorted(ks.items())}
        sizes = {n: len(next(iter(tr.values()))["post"]["vector"]) for n, tr in tracks.items()}
        steps = max(2, int(round(length / rate)) + 1)
        times = sorted(set(np.round(np.linspace(0, length, steps), 4)) | {round(t, 4) for t in keys})
        rows = []
        for t in times:
            c = {}
            for n, tr in tracks.items():
                size = sizes[n]
                v = sample_n(tr, t, size, loop, length)
                c[n] = v if size > 1 else float(v[0])
            if extra:
                extra(t, c)
            r = self.pose(c)
            rows.append(({b: r.rot[b].copy() for b in r.names}, {b: r.pos[b].copy() for b in r.names}, {b: r.scale[b].copy() for b in r.names}))
        bones = {}
        for b in self.rig.names:
            rot = np.array([w[0][b] for w in rows])
            for i in range(1, len(rot)):  # keep angles continuous
                rot[i] += 360 * np.round((rot[i - 1] - rot[i]) / 360)
            pos, sc = np.array([w[1][b] for w in rows]), np.array([w[2][b] for w in rows])
            e = {}
            if np.abs(rot).max() > 0.05:
                e["rotation"] = keyed(times, rot, 0.12)
            if np.abs(pos).max() > 0.02:
                e["position"] = keyed(times, pos, 0.03)
            if np.abs(sc - 1).max() > 0.002:
                e["scale"] = keyed(times, sc, 0.004)
            if e:
                bones[b] = e
        out = dict(loop=True if loop else "hold_on_last_frame", animation_length=length, bones=bones)
        if events:
            out["timeline"] = {f"{t:.4g}": f"{what};" for t, what in events}
        self.clips[name] = out
        return self

    def save(self, path):
        os.makedirs(os.path.dirname(os.path.abspath(path)), exist_ok=True)
        json.dump({"format_version": "1.8.0", "animations": self.clips, "geckolib_format_version": 2}, open(path, "w"), separators=(",", ":"))
        print(f"{os.path.basename(path)}: " + ", ".join(f"{n} {c['animation_length']}s" for n, c in self.clips.items()) + f", {os.path.getsize(path) // 1024} KB")


def sample_n(track, t, size, loop, length):
    if size == 3:
        return sample(track, t, (0, 0, 0), loop, length)
    if "_keys" not in track:
        track = {k: {"post": {"vector": np.resize(v["post"]["vector"], 3)}} for k, v in track.items()}
    return sample(track, t, (0, 0, 0), loop, length)[:max(size, 1)]


def keyed(times, v, tol):
    """Drops keys that a straight line between their neighbours already gives."""
    keep = [0]
    for i in range(1, len(times) - 1):
        a = keep[-1]
        f = (np.array(times[a + 1:i + 1]) - times[a]) / (times[i + 1] - times[a])
        line = v[a] + (v[i + 1] - v[a]) * f[:, None]
        if np.abs(line - v[a + 1:i + 1]).max() > tol:
            keep.append(i)
    keep.append(len(times) - 1)
    if len(keep) == 2 and np.abs(v - v[0]).max() < tol:
        keep = [0]
    # Linear keys: the bake is dense enough, and every reader treats them alike.
    return {("0.0" if times[i] == 0 else f"{times[i]:.4g}"): {"vector": [round(float(x), 3) for x in v[i]]} for i in keep}


# -------------------------------------------------------------------------------- limbs


def reach3(r, upper, mid, low, end, target, pole, bend=38.0):
    """Three segments: the last two keep `bend` degrees between them and act as one."""
    l1 = np.linalg.norm(r.pivot[mid] - r.pivot[upper])
    l2 = np.linalg.norm(r.pivot[low] - r.pivot[mid])
    l3 = np.linalg.norm(r.pivot[end] - r.pivot[low])
    b = math.radians(bend)
    chord = math.sqrt(l2 * l2 + l3 * l3 + 2 * l2 * l3 * math.cos(b))
    a = r.joint(upper)
    d = np.asarray(target, float) - a
    dist = np.clip(np.linalg.norm(d), abs(l1 - chord) + 0.5, (l1 + chord) * 0.999)
    d = d / (np.linalg.norm(d) + 1e-9)
    side = pole - d * (np.asarray(pole) @ d)
    side = side / (np.linalg.norm(side) + 1e-9)
    ca = np.clip((l1 * l1 + dist * dist - chord * chord) / (2 * l1 * dist), -1, 1)
    p1 = a + d * l1 * ca + side * l1 * math.sqrt(1 - ca * ca)
    tip = a + d * dist
    e = (tip - p1) / chord
    s2 = side - e * (side @ e)
    s2 = s2 / (np.linalg.norm(s2) + 1e-9)
    cb = np.clip((l2 * l2 + chord * chord - l3 * l3) / (2 * l2 * chord), -1, 1)
    p2 = p1 + e * l2 * cb + s2 * l2 * math.sqrt(1 - cb * cb)
    r.turn(upper, basis(a - p1, -side))
    r.turn(mid, basis(p1 - p2, -side))
    r.turn(low, basis(p2 - tip, -side))


def leg(r, side, toe, heel, yaw=0.0, tilt=0.0, splay=0.12):
    """toe: where the ball of the foot rests (file units); heel: degrees the heel leans back; tilt: toes down in degrees."""
    n = side
    y = math.radians(yaw)
    fwd = np.array((math.sin(y), 0, -math.cos(y))) * G
    toe = np.asarray(toe, float) * G
    l3 = np.linalg.norm(r.pivot[f"foot_{n}"] - r.pivot[f"leg_{n}3"])
    h = math.radians(heel)
    ankle = toe + np.array((0, 1.0, 0)) * l3 * math.cos(h) - fwd * l3 * math.sin(h)
    out = np.array((-1.0 if n == "l" else 1.0, 0, 0))
    r.limb(f"leg_{n}1", f"leg_{n}2", f"leg_{n}3", ankle, fwd + out * splay)
    r.turn(f"leg_{n}3", basis(r.joint(f"leg_{n}3") - toe, fwd))
    r.turn(f"foot_{n}", basis(np.array((0, 1.0, 0)) * math.cos(math.radians(tilt)) + fwd * math.sin(math.radians(tilt)), fwd - np.array((0, 1.0, 0)) * math.sin(math.radians(tilt))))
