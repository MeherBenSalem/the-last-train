"""Pastes images side by side: python sheet.py out.png columns a.png b.png ..."""
import sys

from PIL import Image

out, cols, names = sys.argv[1], int(sys.argv[2]), sys.argv[3:]
ims = [Image.open(n).convert("RGB") for n in names]
w, h = max(i.width for i in ims), max(i.height for i in ims)
o = Image.new("RGB", (w * cols, h * ((len(ims) + cols - 1) // cols)))
for k, i in enumerate(ims):
    o.paste(i, (k % cols * w, k // cols * h))
o.save(out)
