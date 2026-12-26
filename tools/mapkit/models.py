"""Reads block models and textures of Minecraft and of the mod, and turns block states into lists of textured quads."""
import functools
import glob
import io
import json
import os
import zipfile

import numpy as np
from PIL import Image

from .states import PARSED, ROOT, S

MAIN = os.path.dirname(os.path.dirname(ROOT)) if os.path.basename(os.path.dirname(ROOT)) == "ws" else ROOT
SIZE = 64
DIRS = {"down": 0, "up": 1, "north": 2, "south": 3, "west": 4, "east": 5}
NORMAL = np.array([[0, -1, 0], [0, 1, 0], [0, 0, -1], [0, 0, 1], [-1, 0, 0], [1, 0, 0]], float)


def _jar():
    for base in (ROOT, MAIN, *glob.glob(f"{MAIN}/ws/*")):
        f = glob.glob(f"{base}/build/moddev/artifacts/*client-extra*.jar")
        if f:
            return f[0]
    for home in (os.path.expanduser("~/.gradle"), "D:/Libraries/Gradle/home", os.environ.get("GRADLE_USER_HOME", "")):
        f = f"{home}/caches/neoformruntime/artifacts/minecraft_1.21.1_client.jar"
        if os.path.exists(f):
            return f
    raise SystemExit("The Minecraft textures were not found. Run `gradlew classes` once in this workspace.")


class Assets:
    def __init__(self):
        self.dirs = [d for d in os.environ.get("MAPKIT_ASSETS", "").split(os.pathsep) if d] + [f"{ROOT}/src/main/resources/assets", f"{MAIN}/src/main/resources/assets"]
        self.zip = zipfile.ZipFile(_jar())

    @functools.lru_cache(None)
    def read(self, path):
        for d in self.dirs:
            if os.path.exists(f"{d}/{path}"):
                return open(f"{d}/{path}", "rb").read()
        try:
            return self.zip.read("assets/" + path)
        except KeyError:
            return None

    @functools.lru_cache(None)
    def json(self, path):
        b = self.read(path)
        return json.loads(b) if b else None

    @functools.lru_cache(None)
    def model(self, name):
        """A model with its parents merged in."""
        space, path = name.split(":") if ":" in name else ("minecraft", name)
        m = self.json(f"{space}/models/{path}.json")
        if m is None:
            return {"textures": {}, "elements": []}
        if "parent" in m and not m["parent"].startswith("builtin"):
            p = self.model(m["parent"] if ":" in m["parent"] else "minecraft:" + m["parent"])
            m = {**p, **m, "textures": {**p.get("textures", {}), **m.get("textures", {})}}
        if "children" in m:  # neoforge:composite
            m = dict(m, elements=[e for c in m["children"].values() for e in _own(c)])
        return m


def _own(c):
    return c.get("elements", [])


def _rot(points, axis, angle, origin):
    a = np.radians(angle)
    c, s = np.cos(a), np.sin(a)
    m = {"x": [[1, 0, 0], [0, c, -s], [0, s, c]], "y": [[c, 0, s], [0, 1, 0], [-s, 0, c]], "z": [[c, -s, 0], [s, c, 0], [0, 0, 1]]}[axis]
    return (points - origin) @ np.array(m).T + origin


class Library:
    """Quads of every used state in one table, textures in one array."""

    def __init__(self):
        self.assets = Assets()
        self.layers, self.images, self.see_through = {}, [], []
        self.quads = []          # rows: 4 corners, uv, layer, normal direction, flags
        self.states = {}

    def layer(self, name):
        name = name if ":" in name else "minecraft:" + name
        if name not in self.layers:
            space, path = name.split(":")
            b = self.assets.read(f"{space}/textures/{path}.png")
            img = Image.open(io.BytesIO(b)).convert("RGBA") if b else Image.new("RGBA", (16, 16), (255, 0, 255, 255))
            w = img.width
            if img.height > w:
                img = img.crop((0, 0, w, w))
            if img.size != (SIZE, SIZE):
                img = img.resize((SIZE, SIZE), Image.NEAREST if w < SIZE else Image.BOX)
            a = np.array(img)
            self.layers[name] = len(self.images)
            self.images.append(a)
            alpha = a[..., 3]
            self.see_through.append("blend" if ((alpha > 20) & (alpha < 235)).mean() > 0.2 and "stained" in path or path.endswith("water_still") else "cut" if (alpha < 128).any() else "solid")
        return self.layers[name]

    def _tint(self, name, index):
        n = name.split(":")[1]
        if n.startswith("spruce"): return 3
        if n.startswith("birch"): return 4
        if "leaves" in n or n in ("vine",): return 2
        if n == "redstone_wire": return 5
        if n == "lily_pad": return 6
        return 1

    def bake(self, model, x=0, y=0, uvlock=False, name="", light=0):
        """Adds the quads of a model; returns their numbers."""
        key = (model, x, y, uvlock, name.split(":")[-1] if "leaves" in name else "")
        if key in self.states:
            return self.states[key]
        m = self.assets.model(model)
        tex = m.get("textures", {})

        def find(t):
            for _ in range(9):
                if isinstance(t, dict): t = t.get("sprite", "")
                if not t.startswith("#"): return t
                t = tex.get(t[1:], "minecraft:block/missing")
            return "minecraft:block/missing"
        out = []
        for e in m.get("elements", []):
            a, b = np.array(e["from"], float), np.array(e["to"], float)
            r = e.get("rotation")
            glow = max(e.get("neoforge_data", {}).get("block_light", 0), e.get("light_emission", 0))
            for face, f in e["faces"].items():
                d = DIRS[face]
                x0, y0, z0 = a
                x1, y1, z1 = b
                # corners in the order of Minecraft: top left, bottom left, bottom right, top right, seen from outside
                p = {"down": [(x0, y0, z1), (x0, y0, z0), (x1, y0, z0), (x1, y0, z1)], "up": [(x0, y1, z0), (x0, y1, z1), (x1, y1, z1), (x1, y1, z0)],
                     "north": [(x1, y1, z0), (x1, y0, z0), (x0, y0, z0), (x0, y1, z0)], "south": [(x0, y1, z1), (x0, y0, z1), (x1, y0, z1), (x1, y1, z1)],
                     "west": [(x0, y1, z0), (x0, y0, z0), (x0, y0, z1), (x0, y1, z1)], "east": [(x1, y1, z1), (x1, y0, z1), (x1, y0, z0), (x1, y1, z0)]}[face]
                p = np.array(p, float)
                uv = f.get("uv") or {"down": (x0, 16 - z1, x1, 16 - z0), "up": (x0, z0, x1, z1), "north": (16 - x1, 16 - y1, 16 - x0, 16 - y0), "south": (x0, 16 - y1, x1, 16 - y0),
                                     "west": (z0, 16 - y1, z1, 16 - y0), "east": (16 - z1, 16 - y1, 16 - z0, 16 - y0)}[face]
                q = np.array([(uv[0], uv[1]), (uv[0], uv[3]), (uv[2], uv[3]), (uv[2], uv[1])], float)
                q = np.roll(q, -(f.get("rotation", 0) // 90), 0)
                n = NORMAL[d].copy()
                if r:
                    o = np.array(r["origin"], float)
                    if "axis" in r:
                        p = _rot(p, r["axis"], r["angle"], o)
                        n = _rot(n[None], r["axis"], r["angle"], np.zeros(3))[0]
                        if r.get("rescale"):
                            k = 1 / np.cos(np.radians(abs(r["angle"])))
                            s = np.array([1 if ax == r["axis"] else k for ax in "xyz"])
                            p = (p - o) * s + o
                    else:
                        for ax in "xyz":
                            if r.get(ax):
                                p, n = _rot(p, ax, r[ax], o), _rot(n[None], ax, r[ax], np.zeros(3))[0]
                cull = DIRS.get(f.get("cullface"), -1)
                for ax, ang in (("x", -x), ("y", -y)):
                    if ang:
                        p = _rot(p, ax, ang, np.full(3, 8.0))
                        n = _rot(n[None], ax, ang, np.zeros(3))[0]
                        if cull >= 0:
                            cull = int(np.argmax(NORMAL @ _rot(NORMAL[cull][None], ax, ang, np.zeros(3))[0]))
                side = int(np.argmax(NORMAL @ n))
                if uvlock and (x or y):
                    c = p[:, {0: (0, 2), 1: (0, 2), 2: (0, 1), 3: (0, 1), 4: (2, 1), 5: (2, 1)}[side]]
                    q = np.stack([c[:, 0] if side in (0, 1, 3, 4) else 16 - c[:, 0], c[:, 1] if side == 1 else 16 - c[:, 1]], 1)
                layer = self.layer(find(f["texture"]))
                tint = self._tint(name, f["tintindex"]) if f.get("tintindex", -1) >= 0 and "lasttrain" not in name else 0
                g = max(glow, f.get("neoforge_data", {}).get("block_light", 0))
                out.append(len(self.quads))
                self.quads.append((p / 16, q / 16, layer, side, cull, tint, g))
        self.states[key] = out
        return out

    def variants(self, state):
        """Alternatives of a state: [list of quad numbers, ...]; the place picks one."""
        full, props = PARSED[state]
        space, name = full.split(":")
        if name in ("water", "lava"):
            return [self._fluid(name, 1 - (int(props.get("level", 0)) % 8) / 9 - 0.11)]
        d = self.assets.json(f"{space}/blockstates/{name}.json")
        if space == "minecraft" and name.endswith("chest"):
            return [self._box(1 / 16, 14 / 16, "minecraft:block/oak_planks")]
        if space == "minecraft" and name.endswith("_sign"):
            return [self._sign(name, props)]
        if space == "minecraft" and name.endswith(("_head", "_skull")):
            return [self._box(.25, .5, "minecraft:block/bone_block_side")]
        if d is None:
            return [[]]

        def apply(a):
            a = a if isinstance(a, list) else [a]
            return [self.bake(v["model"], v.get("x", 0), v.get("y", 0), v.get("uvlock", False), full) for v in a[:16]]

        def fits(when):
            if "OR" in when: return any(fits(w) for w in when["OR"])
            if "AND" in when: return all(fits(w) for w in when["AND"])
            return all(props.get(k) in str(v).lower().split("|") for k, v in when.items())
        if "variants" in d:
            for key, a in d["variants"].items():
                if all(props.get(p.split("=")[0]) == p.split("=")[1] for p in key.split(",") if p):
                    return apply(a)
            return [[]]
        parts = [apply(p["apply"]) for p in d["multipart"] if "when" not in p or fits(p["when"])]
        n = max((len(p) for p in parts), default=1)
        return [sum((p[i % len(p)] for p in parts), []) for i in range(n)]

    def _box(self, inset, height, texture):
        key = ("box", inset, height, texture)
        if key not in self.states:
            a, b = inset, 1 - inset
            layer, out = self.layer(texture), []
            for side, c in enumerate(([(a, 0, b), (a, 0, a), (b, 0, a), (b, 0, b)], [(a, height, a), (a, height, b), (b, height, b), (b, height, a)], [(b, height, a), (b, 0, a), (a, 0, a), (a, height, a)],
                                      [(a, height, b), (a, 0, b), (b, 0, b), (b, height, b)], [(a, height, a), (a, 0, a), (a, 0, b), (a, height, b)], [(b, height, b), (b, 0, b), (b, 0, a), (b, height, a)])):
                out.append(len(self.quads))
                self.quads.append((np.array(c, float), np.array([(0, 0), (0, 1), (1, 1), (1, 0)], float), layer, side, -1, 0, 0))
            self.states[key] = out
        return self.states[key]

    def _fluid(self, name, h):
        key = ("fluid", name, round(h, 2))
        if key not in self.states:
            layer = self.layer(f"minecraft:block/{name}_still")
            self.quads.append((np.array([(0, h, 0), (0, h, 1), (1, h, 1), (1, h, 0)], float), np.array([(0, 0), (0, 1), (1, 1), (1, 0)], float), layer, 1, 1, 7 if name == "water" else 0, 15 if name == "lava" else 0))
            self.states[key] = [len(self.quads) - 1]
        return self.states[key]

    def _sign(self, name, props):
        key = ("sign", name, props.get("facing"), props.get("rotation"))
        if key not in self.states:
            wood = name.split("_wall")[0].split("_hanging")[0].replace("_sign", "")
            layer, out = self.layer(f"minecraft:block/{wood}_planks"), []
            wall = "facing" in props
            ang = {"south": 0, "west": 90, "north": 180, "east": 270}[props["facing"]] if wall else int(props.get("rotation", 0)) * 22.5
            y0, y1, z = (4.5, 12.5, 1) if wall else (9, 17, 8)
            for zz, side in ((z + .8, 3), (z - .8, 2)):
                c = np.array([(0, y1, zz), (0, y0, zz), (16, y0, zz), (16, y1, zz)] if side == 3 else [(16, y1, zz), (16, y0, zz), (0, y0, zz), (0, y1, zz)], float)
                c = _rot(c, "y", -ang, np.full(3, 8.0)) / 16
                n = _rot(NORMAL[side][None], "y", -ang, np.zeros(3))[0]
                out.append(len(self.quads))
                self.quads.append((c, np.array([(0, 0), (0, .5), (1, .5), (1, 0)], float), layer, int(np.argmax(NORMAL @ n)), -1, 0, 0))
            self.states[key] = out
        return self.states[key]

    @functools.lru_cache(None)
    def biome_tints(self, name):
        """(grass, foliage, water) colours 0..1 of a biome."""
        try:
            d = json.loads(self.assets.zip.read(f"data/{name.split(':')[0]}/worldgen/biome/{name.split(':')[1]}.json"))
        except KeyError:
            d = {"temperature": 0.8, "downfall": 0.4, "effects": {}}
        t = min(max(d["temperature"], 0), 1)
        h = min(max(d["downfall"], 0), 1) * t
        e = d["effects"]

        def look(kind, override):
            if override in e:
                v = e[override]
                return np.array([v >> 16 & 255, v >> 8 & 255, v & 255]) / 255
            m = np.array(Image.open(io.BytesIO(self.assets.read(f"minecraft/textures/colormap/{kind}.png"))).convert("RGB")) / 255
            return m[int((1 - h) * 255), int((1 - t) * 255)]
        g = look("grass", "grass_color")
        if e.get("grass_color_modifier") == "swamp": g = np.array([0x6A, 0x70, 0x39]) / 255
        if e.get("grass_color_modifier") == "dark_forest": g = (g + np.array([0x28, 0x34, 0x0A]) / 255) / 2
        v = e.get("water_color", 4159204)
        return g, look("foliage", "foliage_color"), np.array([v >> 16 & 255, v >> 8 & 255, v & 255]) / 255

    def average(self, state):
        """Mean colour of a state seen from above, for the map view (0..1, tint not applied) and its tint number."""
        q = self.variants(state)[0]
        up = [i for i in q if self.quads[i][3] == 1] or q
        if not up:
            return np.array([.5, 0, .5]), 0
        layer, tint = self.quads[up[-1]][2], max(self.quads[i][5] for i in up)
        a = self.images[layer].reshape(-1, 4) / 255
        k = a[:, 3:]
        return (a[:, :3] * k).sum(0) / max(k.sum(), 1e-6), tint
