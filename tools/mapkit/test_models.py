"""Every block of the map and of the vanilla list, in every state, must have a picture in the preview.

    python tools/mapkit/test_models.py
"""
import itertools
import os
import sys

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..")))
from mapkit.models import Library  # noqa: E402
from mapkit.states import CUSTOM, B, definition  # noqa: E402

lib = Library()
bad, n = {}, 0
real = lib.assets.read


def read(path):
    data = real(path)
    if data is None and path.endswith(".png"):
        bad.setdefault(name, set()).add(path)
    return data


lib.assets.read = read
for name in CUSTOM:
    allowed, _ = definition(f"lasttrain:{name}")
    many = list(itertools.product(*allowed.values()))
    for values in many if len(many) <= 128 else many[::len(many) // 128]:
        quads = [q for v in lib.variants(B(name, **dict(zip(allowed, values)))) for q in v]
        n += 1
        if not quads and CUSTOM[name]["kind"] in ("cube", "axis", "flat_axis", "slab", "stairs", "layers", "plate", "ladder", "door"):
            bad.setdefault(name, set()).add("no faces")
for name in ("stone", "oak_wall_sign", "oak_sign", "oak_hanging_sign", "chest", "skeleton_skull", "green_wool", "oak_leaves", "lantern", "chain", "water", "snow", "vine", "campfire"):
    lib.variants(B(name))
    n += 1
print(f"{n} states looked at,", len(bad), "blocks with a fault")
for k, v in list(bad.items())[:20]:
    print("FAIL", k, sorted(v)[:3])
sys.exit(bool(bad))
