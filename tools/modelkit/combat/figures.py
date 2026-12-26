"""Third-person poses of several items in one picture: python figures.py item:clip:seconds ..."""
import os
import sys

import view

rows = [a.split(":") for a in sys.argv[1:]]
ims = [view.third_person(n, c, float(t), y, w=170, h=190) for n, c, t in rows for y in (150, 90)]
view.sheet(ims, [f"{n} {c}" if k == 0 else "" for n, c, t in rows for k in (0, 1)], 10).save(os.path.join(view.ROOT, "build/preview/figures.png"))
