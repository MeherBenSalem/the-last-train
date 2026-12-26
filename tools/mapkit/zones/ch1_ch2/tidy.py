"""Last part of the zone: what the ruins left hanging in the air falls away."""
from . import zone
from mapkit.check import loose


@zone.part(0, 1170)
def crumbs(b):
    cols, ys, parts, _ = loose(b, b.w.window[0], b.w.window[1])
    for p in parts:
        if len(p) < 100:
            b.w.put_col(cols[p], ys[p], 0)
