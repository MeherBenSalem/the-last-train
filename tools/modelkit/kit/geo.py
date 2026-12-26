"""Builds Blockbench-compatible Bedrock geometry with an automatically packed and painted texture.

    from kit import Model, Mat
    m = Model("crate", density=2)                      # density: texture pixels per model unit (16 units = 1 block)
    root = m.bone("root", pivot=(0, 0, 0))
    root.cube((-8, 0, -8), (16, 16, 16), Mat.painted("#5b6b4a", wear=0.5))
    lid = m.bone("lid", parent="root", pivot=(0, 16, 8))
    lid.cube((-8, 16, -8), (16, 2, 16), Mat.steel(), rot=(5, 0, 0), pivot=(0, 16, 8))
    m.save("geo.json path", "texture.png path")        # also writes texture_glowmask.png when a material glows

Units: 16 per block, +Y up, the model faces north (-Z) and +X is the model's own LEFT, as in every Bedrock geometry file. Every face gets its own texture area, so nothing is stretched.
A material is a function (w, h, face, rng) -> (H, W, 4) float RGBA in 0..1, or (rgba, glow) where glow is (H, W, 4).
"""
import json
import os
import zlib

import numpy as np
from PIL import Image

FACES = ("north", "south", "east", "west", "up", "down")


class Bone:
    def __init__(self, model, name, parent=None, pivot=(0, 0, 0), rot=(0, 0, 0)):
        self.model, self.name, self.parent, self.pivot, self.rot, self.cubes, self.locators = model, name, parent, tuple(pivot), tuple(rot), [], {}

    def cube(self, origin, size, mat, rot=None, pivot=None, inflate=0.0, faces=FACES, mats=None, share=None, density=None):
        """origin is the minimum corner. mats overrides the material of single faces: {"up": ...}.
        share: cubes with the same share key and size reuse one painted area, to save texture space.
        density: texture pixels per unit for this cube, instead of the model's."""
        self.cubes.append(dict(origin=tuple(map(float, origin)), size=tuple(map(float, size)), mat=mat, mats=mats or {}, rot=rot,
                               pivot=pivot, inflate=inflate, faces=tuple(faces), share=share, density=density))
        return self

    def locator(self, name, pos):
        """A named point the game can read, such as a muzzle or an exhaust."""
        self.locators[name] = tuple(pos)
        return self


class Model:
    def __init__(self, name, density=1.0, seed=0, pad=1):
        """pad: pixels of repeated edge around every painted area. Use 2 or more for textures that get mipmaps."""
        self.name, self.density, self.seed, self.bones, self.order, self.pad = name, density, seed, {}, [], pad

    def bone(self, name, parent=None, pivot=(0, 0, 0), rot=(0, 0, 0)):
        assert name not in self.bones, name
        b = self.bones[name] = Bone(self, name, parent, pivot, rot)
        self.order.append(name)
        return b

    @staticmethod
    def face_size(size, face):
        x, y, z = size
        return {"north": (x, y), "south": (x, y), "east": (z, y), "west": (z, y), "up": (x, z), "down": (x, z)}[face]

    def _pack(self):
        jobs, seen, gap = [], {}, 2 * self.pad
        for bn in self.order:
            for ci, c in enumerate(self.bones[bn].cubes):
                c["uv"] = {}
                for f in c["faces"]:
                    fw, fh = self.face_size(c["size"], f)
                    d = c["density"] or self.density
                    w, h = max(1, round(fw * d)), max(1, round(fh * d))
                    mat = c["mats"].get(f, c["mat"])
                    key = (c["share"], f, w, h) if c["share"] else None
                    if key and key in seen:
                        seen[key]["users"].append((c, f))
                        continue
                    job = dict(w=w, h=h, mat=mat, face=f, users=[(c, f)], seed=zlib.crc32(f"{self.name}/{bn}/{ci}/{f}/{self.seed}".encode()))
                    jobs.append(job)
                    if key:
                        seen[key] = job
        jobs.sort(key=lambda j: (-j["h"], -j["w"]))
        area = sum((j["w"] + gap) * (j["h"] + gap) for j in jobs)
        side = 16
        while side * side < area or side < max((j["w"] + gap for j in jobs), default=1):
            side *= 2
        while True:
            for height in (side // 2, side):
                x = y = row = 0
                ok = True
                for j in jobs:
                    if x + j["w"] + gap > side:
                        x, y, row = 0, y + row, 0
                    j["x"], j["y"] = x + self.pad, y + self.pad
                    x += j["w"] + gap
                    row = max(row, j["h"] + gap)
                    if y + row > height:
                        ok = False
                        break
                if ok:
                    return jobs, side, height
            side *= 2

    def build(self):
        jobs, tw, th = self._pack()
        p = self.pad
        tex, glow, any_glow = np.zeros((th, tw, 4)), np.zeros((th, tw, 4)), False
        for j in jobs:
            out = j["mat"](j["w"], j["h"], j["face"], np.random.default_rng(j["seed"]))
            img, g = out if isinstance(out, tuple) else (out, None)
            y, x, h, w = j["y"], j["x"], j["h"], j["w"]
            # The padding repeats the edge, so mipmaps never bleed the neighbour in.
            tex[y - p:y + h + p, x - p:x + w + p] = np.pad(img, ((p, p), (p, p), (0, 0)), mode="edge")
            if g is not None and g[..., 3].any():
                glow[y - p:y + h + p, x - p:x + w + p] = np.pad(g, ((p, p), (p, p), (0, 0)), mode="edge")
                any_glow = True
            for c, f in j["users"]:
                c["uv"][f] = (x, y, w, h)
        self.tex, self.glow, self.size = np.clip(tex, 0, 1), (np.clip(glow, 0, 1) if any_glow else None), (tw, th)
        return self

    def geometry(self):
        bones = []
        for n in self.order:
            b = self.bones[n]
            e = dict(name=n, pivot=list(b.pivot))
            if b.parent:
                e["parent"] = b.parent
            if any(b.rot):
                e["rotation"] = list(b.rot)
            if b.locators:
                e["locators"] = {k: list(v) for k, v in b.locators.items()}
            if b.cubes:
                e["cubes"] = []
                for c in b.cubes:
                    q = dict(origin=[round(v, 4) for v in c["origin"]], size=[round(v, 4) for v in c["size"]],
                             uv={f: dict(uv=[x, y], uv_size=[w, h]) for f, (x, y, w, h) in c["uv"].items()})
                    if c["inflate"]:
                        q["inflate"] = c["inflate"]
                    if c["rot"]:
                        q["rotation"] = list(c["rot"])
                        q["pivot"] = list(c["pivot"] or [c["origin"][i] + c["size"][i] / 2 for i in range(3)])
                    e["cubes"].append(q)
            bones.append(e)
        return {"format_version": "1.12.0", "minecraft:geometry": [{"description": dict(
            identifier=f"geometry.{self.name}", texture_width=self.size[0], texture_height=self.size[1],
            visible_bounds_width=8, visible_bounds_height=8, visible_bounds_offset=[0, 2, 0]), "bones": bones}]}

    def save(self, geo_path, texture_path):
        self.build()
        for p in (geo_path, texture_path):
            os.makedirs(os.path.dirname(os.path.abspath(p)), exist_ok=True)
        json.dump(self.geometry(), open(geo_path, "w"), indent=1)
        Image.fromarray((self.tex * 255).round().astype(np.uint8), "RGBA").save(texture_path)
        g = texture_path[:-4] + "_glowmask.png"
        if self.glow is not None:
            Image.fromarray((self.glow * 255).round().astype(np.uint8), "RGBA").save(g)
        elif os.path.exists(g):
            os.remove(g)
        n = sum(len(b.cubes) for b in self.bones.values())
        print(f"{self.name}: {len(self.bones)} bones, {n} cubes, texture {self.size[0]}x{self.size[1]}{' + glow' if self.glow is not None else ''}")
        return self
