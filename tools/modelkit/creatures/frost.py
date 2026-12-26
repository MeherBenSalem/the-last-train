"""Winter versions of the finished textures: snow on what faces up, rime creeping in from the edges. Run after the painters.

    python frost.py            writes <name>_frost.png for every creature
"""
import json
import zlib

import numpy as np
from PIL import Image

from common import paths
from paint import noise

SNOW = np.array([0.86, 0.91, 0.97])
RIME = np.array([0.60, 0.70, 0.80])
#         how much snow lies on a face
FACES = {"up": 0.56, "north": 0.04, "south": 0.14, "east": 0.08, "west": 0.08, "down": -0.3}


def frost(name):
    geo, texture = paths(name)
    model = json.load(open(geo, encoding="utf-8"))["minecraft:geometry"][0]
    img = np.array(Image.open(texture).convert("RGBA")).astype(float) / 255
    glow = np.array(Image.open(texture.replace(".png", "_glowmask.png")).convert("RGBA"))[..., 3] / 255
    k = img.shape[1] / model["description"]["texture_width"]
    done = set()
    for bone in model["bones"]:
        for i, cube in enumerate(bone.get("cubes", [])):
            for face, uv in cube["uv"].items():
                (u, v), (w, h) = uv["uv"], uv["uv_size"]
                x0, x1 = sorted((round(u * k), round((u + w) * k)))
                y0, y1 = sorted((round(v * k), round((v + h) * k)))
                if (x0, y0, x1, y1) in done or x1 <= x0 or y1 <= y0:
                    continue
                done.add((x0, y0, x1, y1))
                hh, ww = y1 - y0, x1 - x0
                rng = np.random.default_rng(zlib.crc32(f"{name}{bone['name']}{i}{face}".encode()))
                a = img[y0:y1, x0:x1]
                n = 0.88 * noise(ww, hh, 5, rng, 2) + 0.12 * rng.random((hh, ww))
                yy, xx = np.mgrid[0:hh, 0:ww]
                edge = np.minimum(np.minimum(xx, ww - 1 - xx), np.minimum(yy, hh - 1 - yy))
                reach = np.clip(1 - edge / 3, 0, 1) * 0.10
                top = 0 if face in ("up", "down") else np.clip(1 - yy / max(2, hh * 0.22), 0, 1) * 0.34  # it settles along the upper edge
                amount = FACES[face] + reach + top
                snow = np.clip((n - 1 + amount) / 0.16, 0, 1) * 0.88
                rgb = a[..., :3]
                grey = rgb.mean(axis=2, keepdims=True)
                cold = (rgb * 0.62 + grey * 0.38) * 0.80 + RIME * 0.20 * (0.5 + 0.5 * grey)
                fallen = SNOW * (0.84 + 0.12 * noise(ww, hh, 3, rng, 2)[..., None])
                keep = np.clip(glow[y0:y1, x0:x1], 0, 1)[..., None]  # warm veins melt it
                t = snow[..., None] * (1 - keep)
                a[..., :3] = cold * (1 - t) + fallen * t
    out = texture.replace(".png", "_frost.png")
    Image.fromarray((np.clip(img, 0, 1) * 255).round().astype(np.uint8), "RGBA").save(out)
    return out


if __name__ == "__main__":
    for n in ("infected_depot_worker", "infected_civilian", "infected_hazmat", "runner", "crawler", "stalker"):
        print(frost(n))
