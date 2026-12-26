"""Writes the adventure's railway line from the segment table in docs/ROUTE_PLAN.md."""
import os
import re
import sys

sys.path.insert(0, os.path.dirname(__file__))
import numpy as np

import route

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "../.."))


FIRST = 27   # rows of release 1, s 0 to 6500
LEAD = 24    # blocks; more than half of the longest easing in route.build


def segments():
    out = []
    for line in open(f"{ROOT}/docs/ROUTE_PLAN.md", encoding="utf-8"):
        c = [x.strip() for x in line.split("|")]
        if len(c) < 9 or not re.fullmatch(r"S\d\d", c[1]):
            continue
        length = float(c[3])
        curve = re.match(r"(Left|Right), R=(\d+)", c[6])
        turn = 0.0
        if curve:
            turn = 57.29577951 * length / float(curve.group(2)) * (-1 if curve.group(1) == "Left" else 1)
        out.append(dict(len=length, turn=turn, grade=float(c[7].rstrip("%")) / 100, name=c[1]))
    return out


if __name__ == "__main__":
    seg = segments()
    assert len(seg) == 32 and sum(s["len"] for s in seg) == 7700, (len(seg), sum(s["len"] for s in seg))
    assert sum(s["len"] for s in seg[:FIRST]) == 6500
    line = route.build((0.0, 64.0, 0.0), -90, seg[:FIRST])
    # The rest is eased by itself and starts with LEAD straight and level blocks: nothing before s 6500 can move.
    d = line[-1] - line[-2]
    head = dict(seg[FIRST])
    head.update(len=head["len"] - LEAD, turn=head["turn"] * (1 - LEAD / head["len"]))
    line = np.vstack([line, route.build(line[-1], np.degrees(np.arctan2(-d[0], d[2])), [dict(len=LEAD), head, *seg[FIRST + 1:]])[1:]])
    route.check(line)
    d = line[-1] - line[-3]
    print(f"final direction {d / 2}, end {line[-1].round(1)}")
    route.save(line, f"{ROOT}/src/main/resources/lasttrain/route/main.json")
