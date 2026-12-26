"""python stack.py out-name a b c: puts sheets from out/ below each other."""
import sys
from PIL import Image
i = [Image.open(f"out/{n}.png").convert("RGB") for n in sys.argv[2:]]
s = Image.new("RGB", (max(x.width for x in i), sum(x.height for x in i)))
y = 0
for x in i:
    s.paste(x, (0, y))
    y += x.height
s.save(f"out/{sys.argv[1]}.png")
