"""Contact sheet of block textures: each one tiled 3 x 3. python tools/modelkit/map/sheet.py out.png [name filter] [first] [count]"""
import glob
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "../../.."))


def main(out, want="", first=0, count=80, cols=10, scale=3):
    first, count = int(first), int(count)
    files = [f for f in sorted(glob.glob(f"{ROOT}/src/main/resources/assets/lasttrain/textures/block/*.png")) if want in os.path.basename(f)]
    if not want:      # surfaces only; name a prop to see its painted sheet
        files = [f for f in files if Image.open(f).width == 32 and "_edge" not in f]
    files = files[first:first + count]
    cell, tiles = 32 * 3 * scale // 2, []
    for f in files:
        im = Image.open(f).convert("RGBA")
        if im.width == 32 and im.height >= 32:
            im = im.crop((0, 0, 32, 32))
            t = Image.new("RGBA", (96, 96), (60, 70, 90, 255))
            for i in range(9):
                t.alpha_composite(im, (i % 3 * 32, i // 3 * 32))
        else:
            t = Image.new("RGBA", im.size, (60, 70, 90, 255))
            t.alpha_composite(im)
        t.thumbnail((cell * 2, cell * 2))
        k = cell / max(t.size)
        t = t.resize((max(1, int(t.width * k)), max(1, int(t.height * k))), Image.NEAREST)
        tiles.append((os.path.basename(f)[:-4], t))
    rows = -(-len(tiles) // cols)
    sheet = Image.new("RGB", (cols * (cell + 6), max(1, rows) * (cell + 16)), (22, 22, 26))
    d = ImageDraw.Draw(sheet)
    for i, (n, t) in enumerate(tiles):
        x, y = i % cols * (cell + 6), i // cols * (cell + 16)
        sheet.paste(t.convert("RGB"), (x, y))
        d.text((x + 1, y + cell + 1), n[:26], fill=(200, 200, 200))
    sheet.save(out)
    print(out, len(tiles), "textures")


if __name__ == "__main__":
    main(*sys.argv[1:5])
