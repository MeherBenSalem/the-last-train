"""Skeleton maths shared by the boss animation authoring and preview. creatures/boss/rig/Rig.java does the same sums in the game.

Works in game space (GeckoLib's: X negated from the file) and in model units.
"""
import json
import math

import numpy as np

from sculpt import G, angles, basis, euler


def tangent(keys, i, loop, length):
    """Slope at key i: flat at turning points and at the ends of clips that do not loop, so nothing overshoots."""
    n = len(keys)
    t, v = keys[i]
    if 0 < i < n - 1:
        (ta, a), (tb, b) = keys[i - 1], keys[i + 1]
    elif loop and n > 2:
        (ta, a), (tb, b) = ((keys[-2][0] - length, keys[-2][1]), keys[1]) if i == 0 else (keys[-2], (keys[1][0] + length, keys[1][1]))
    else:
        return np.zeros(3)
    m = (b - a) / max(tb - ta, 1e-6)
    return np.where((b - v) * (v - a) <= 0, 0, m)


def sample(channel, t, default, loop, length):
    if not channel:
        return np.array(default, float)
    if "_keys" not in channel:
        ks = []
        for k, v in channel.items():
            if k == "_keys":
                continue
            smooth = isinstance(v, dict) and "post" in v
            vec = v["post"]["vector"] if smooth else v["vector"] if isinstance(v, dict) else v
            ks.append((float(k), np.array(vec, float), smooth))
        ks.sort(key=lambda k: k[0])
        channel["_keys"] = ks
    ks = channel["_keys"]
    if t <= ks[0][0]:
        return ks[0][1]
    if t >= ks[-1][0]:
        return ks[-1][1]
    plain = [(k[0], k[1]) for k in ks]
    for i in range(len(ks) - 1):
        (a, va, _), (b, vb, smooth) = ks[i], ks[i + 1]
        if t <= b:
            d = b - a
            f = (t - a) / d
            if not smooth:
                return va + (vb - va) * f
            ma, mb = tangent(plain, i, loop, length) * d, tangent(plain, i + 1, loop, length) * d
            f2, f3 = f * f, f * f * f
            return (2 * f3 - 3 * f2 + 1) * va + (f3 - 2 * f2 + f) * ma + (-2 * f3 + 3 * f2) * vb + (f3 - f2) * mb
    return ks[-1][1]


class Rig:
    def __init__(self, geo):
        g = geo["minecraft:geometry"][0] if "minecraft:geometry" in geo else geo
        self.names = [b["name"] for b in g["bones"]]
        self.parent = {b["name"]: b.get("parent") for b in g["bones"]}
        self.pivot = {b["name"]: np.array(b["pivot"], float) * G for b in g["bones"]}
        self.below = {n: [n] for n in self.names}  # the bone and everything hanging from it
        for n in self.names:
            up = self.parent[n]
            while up:
                self.below[up].append(n)
                up = self.parent[up]
        self.reset()

    def reset(self):
        self.rot = {n: np.zeros(3) for n in self.names}   # file degrees
        self.pos = {n: np.zeros(3) for n in self.names}   # file units
        self.scale = {n: np.ones(3) for n in self.names}
        self._m = {}
        return self

    def apply(self, clip, t):
        self.reset()
        loop, length = clip.get("loop") is True, clip.get("animation_length", 1)
        if loop:
            t = t % length
        for n, ch in clip.get("bones", {}).items():
            if n in self.rot:
                self.rot[n] = sample(ch.get("rotation"), t, (0, 0, 0), loop, length)
                self.pos[n] = sample(ch.get("position"), t, (0, 0, 0), loop, length)
                self.scale[n] = sample(ch.get("scale"), t, (1, 1, 1), loop, length)
        return self

    def dirty(self):
        self._m = {}

    def matrix(self, n):
        """Bone space (bind pose coordinates) to model space."""
        if n in self._m:
            return self._m[n]
        r = euler(*self.rot[n]) @ np.diag(self.scale[n])
        p = self.pivot[n]
        m = np.eye(4)
        m[:3, :3] = r
        m[:3, 3] = p + self.pos[n] * G - r @ p
        up = self.parent[n]
        if up:
            m = self.matrix(up) @ m
        self._m[n] = m
        return m

    def joint(self, n):
        return (self.matrix(n) @ np.append(self.pivot[n], 1))[:3]

    def point(self, n, file_pos):
        return (self.matrix(n) @ np.append(np.asarray(file_pos, float) * G, 1))[:3]

    def turn(self, n, world):
        """Gives bone n this model-space orientation (3x3)."""
        up = self.parent[n]
        pr = self.matrix(up)[:3, :3] if up else np.eye(3)
        pr = pr / np.linalg.norm(pr, axis=0)
        self.rot[n] = np.array(angles(pr.T @ world))
        for b in self.below[n]:
            self._m.pop(b, None)

    def limb(self, upper, lower, end, target, pole, elbow=False):
        """Two-bone reach. Bones hang along -Y in the bind pose. pole: the direction the middle joint bends towards.
        A knee points the way the limb faces; an elbow points the other way."""
        a = self.joint(upper)
        l1 = np.linalg.norm(self.pivot[lower] - self.pivot[upper])
        l2 = np.linalg.norm(self.pivot[end] - self.pivot[lower])
        d = np.asarray(target, float) - a
        dist = np.clip(np.linalg.norm(d), abs(l1 - l2) + 0.5, (l1 + l2) * 0.999)
        d = d / (np.linalg.norm(d) + 1e-9)
        side = pole - d * (np.asarray(pole) @ d)
        side = side / (np.linalg.norm(side) + 1e-9)
        ca = np.clip((l1 * l1 + dist * dist - l2 * l2) / (2 * l1 * dist), -1, 1)
        knee = a + d * l1 * ca + side * l1 * math.sqrt(1 - ca * ca)
        tip = a + d * dist
        face = -side if elbow else side
        self.turn(upper, basis(a - knee, face))
        self.turn(lower, basis(knee - tip, face))
        return knee, tip


def load(path):
    return json.load(open(path))
