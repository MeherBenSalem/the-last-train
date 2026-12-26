"""Paths and small helpers for the creature generators.

Geometry files store X mirrored and GeckoLib turns it back on loading, but not the rotations. The scripts here are written in plain
right-handed terms (+X is the creature's left, a positive Z rotation swings the lower end of its left arm outwards); Model and Animations
below turn Y and Z rotations round while writing."""
import os
import sys

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
import kit  # noqa: E402

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.normpath(os.path.join(HERE, "../../../src/main/resources/assets/lasttrain"))


def turned(r):
    return r and (r[0], -r[1], -r[2])


class Bone:
    def __init__(self, bone):
        self.bone = bone

    def cube(self, origin, size, mat, rot=None, **kw):
        self.bone.cube(origin, size, mat, rot=turned(rot), **kw)
        return self


class Model(kit.Model):
    def bone(self, name, parent=None, pivot=(0, 0, 0), rot=(0, 0, 0)):
        return Bone(super().bone(name, parent, pivot, turned(rot)))


class Animations(kit.Animations):
    def rot(self, clip, bone, keys, smooth=True):
        return super().rot(clip, bone, {t: turned(v) for t, v in keys.items()}, smooth)


def paths(name):
    return f"{ASSETS}/geo/entity/{name}.geo.json", f"{ASSETS}/textures/entity/{name}.png"


def animation(name):
    return f"{ASSETS}/animations/entity/{name}.animation.json"


def box(x, y, z, w, h, d):
    """Cube given by the centre of its underside."""
    return (x - w / 2, y, z - d / 2), (w, h, d)


def loop(keys, length):
    """Repeats the first key at the end so that a loop closes."""
    out = dict(keys)
    out[length] = out[min(out)]
    return out


def wave(length, rest, swing, phase=0.0, steps=4, twice=False):
    """Keys of a smooth cycle: rest + swing * cos. phase 0..1 shifts it; twice doubles the rate."""
    import math
    out = {}
    n = steps * (2 if twice else 1)
    for i in range(n + 1):
        a = 2 * math.pi * ((2 if twice else 1) * i / n + phase)
        out[round(length * i / n, 4)] = tuple(r + s * math.cos(a) for r, s in zip(rest, swing))
    return out
