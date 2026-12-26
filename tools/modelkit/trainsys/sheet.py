"""Contact sheet of the supplies for reviewing them: python tools/modelkit/trainsys/sheet.py out.png [names...] [--views iso,front]"""
import json
import os
import sys
from concurrent.futures import ProcessPoolExecutor

import numpy as np
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path[:0] = [os.path.join(HERE, ".."), HERE]
import preview  # noqa: E402
import supplies  # noqa: E402


def one(job):
    name, view, size = job
    base = f"{supplies.OUT}/geo/trainsys/{name}.geo.json"
    tex = f"{supplies.OUT}/textures/item/trainsys/{name}"
    glow = preview.load(tex + "_glowmask.png") if os.path.exists(tex + "_glowmask.png") else None
    img, _ = preview.render(json.load(open(base)), preview.load(tex + ".png"), glow, view, size, (58, 62, 70), False)
    return (img * 255).astype(np.uint8)


def main():
    args = sys.argv[1:]
    views = "iso,front"
    if "--views" in args:
        i = args.index("--views")
        views = args[i + 1]
        del args[i:i + 2]
    names = args[1:] or [*supplies.SUPPLIES, *(f"upgrade_kit_{k}" for k in supplies.KITS)]
    views, size = views.split(","), 420 if len(names) > 4 else 640
    jobs = [(n, v, size) for n in names for v in views]
    with ProcessPoolExecutor(6) as pool:
        cells = list(pool.map(one, jobs))
    columns = min(len(cells), 6 // len(views) * len(views))
    rows = [np.hstack(cells[i:i + columns] + [np.zeros_like(cells[0])] * (columns - len(cells[i:i + columns]))) for i in range(0, len(cells), columns)]
    sheet = Image.fromarray(np.vstack(rows))
    d = ImageDraw.Draw(sheet)
    for i, (n, v, _) in enumerate(jobs):
        d.text((i % columns * size + 8, i // columns * size + 6), f"{n} {v}", fill=(255, 255, 255))
    sheet.save(args[0])
    print(args[0], sheet.size)


if __name__ == "__main__":
    main()
