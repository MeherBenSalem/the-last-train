"""Builds held items in weapon space: +X right, +Y up, -Z forward, the right hand's palm at the origin, 16 units per block.

Rotations are right-handed about those axes: +X tips the muzzle up, +Y turns it left, +Z rolls it anticlockwise for the holder.
GeckoLib mirrors X when it loads a file; this module is the only place that knows about it.

Bones without cubes serve as named points: muzzle, eject, sight (what lines up with the eye when aiming), lens, tip. The bones arm_right and arm_left
are where the player's own arms are drawn: the palm sits on the pivot and the forearm runs along the bone's +Z.
"""
import json
import os
import sys

sys.path.insert(0, os.path.join(os.path.dirname(__file__), ".."))
from kit import Animations, Mat, Model  # noqa: E402

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", ".."))
ASSETS = os.path.join(ROOT, "src/main/resources/assets/lasttrain")
FLIP = {"east": "west", "west": "east"}


def flip_rot(r):
    return None if r is None else (-r[0], -r[1], r[2])


def flip_pos(p):
    return None if p is None else (-p[0], p[1], p[2])


class Part:
    def __init__(self, bone):
        self.bone = bone

    def box(self, x0, y0, z0, x1, y1, z1, mat, rot=None, pivot=None, mats=None, share=None, faces=None, density=None):
        """Corners in weapon space. mats: single faces, "left" and "right" are the holder's."""
        names = {"front": "north", "back": "south", "left": "east", "right": "west", "up": "up", "down": "down"}
        kw = {}
        if faces:
            kw["faces"] = tuple(names[f] for f in faces)
        if pivot is None and rot is not None:
            pivot = ((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2)
        self.bone.cube((-x1, y0, z0), (x1 - x0, y1 - y0, z1 - z0), mat, rot=flip_rot(rot), pivot=flip_pos(pivot),
                       mats={names[k]: v for k, v in (mats or {}).items()}, share=share, density=density, **kw)
        return self

    def mirror(self, x0, y0, z0, x1, y1, z1, mat, rot=None, pivot=None, **kw):
        """The box and its reflection on the other side of the weapon."""
        self.box(x0, y0, z0, x1, y1, z1, mat, rot, pivot, **kw)
        r = None if rot is None else (rot[0], -rot[1], -rot[2])
        p = None if pivot is None else (-pivot[0], pivot[1], pivot[2])
        return self.box(-x1, y0, z0, -x0, y1, z1, mat, r, p, **kw)


class Item:
    def __init__(self, name, density=4, seed=0):
        self.name, self.model, self.anims = name, Model(name, density=density, seed=seed), Animations()

    def part(self, name, parent=None, pivot=(0, 0, 0), rot=(0, 0, 0)):
        return Part(self.model.bone(name, parent, flip_pos(pivot), flip_rot(rot)))

    def clip(self, name, length, loop=False):
        self.anims.clip(name, length, loop)
        self._clip = name
        return self

    def rot(self, bone, keys, smooth=True):
        self.anims.rot(self._clip, bone, {t: flip_rot(v) for t, v in keys.items()}, smooth)
        return self

    def pos(self, bone, keys, smooth=True):
        self.anims.pos(self._clip, bone, {t: flip_pos(v) for t, v in keys.items()}, smooth)
        return self

    def scale(self, bone, keys, smooth=True):
        self.anims.scale(self._clip, bone, {t: (v, v, v) if not hasattr(v, "__len__") else v for t, v in keys.items()}, smooth)
        return self

    def save(self):
        self.model.save(f"{ASSETS}/geo/item/{self.name}.geo.json", f"{ASSETS}/textures/item/{self.name}.png")
        if self.anims.clips:
            self.anims.save(f"{ASSETS}/animations/item/{self.name}.animation.json")
        os.makedirs(f"{ASSETS}/models/item", exist_ok=True)
        with open(f"{ASSETS}/models/item/{self.name}.json", "w") as f:
            json.dump({"parent": "builtin/entity", "gui_light": "front"}, f)
        return self
