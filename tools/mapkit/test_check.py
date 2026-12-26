"""Proves that the checks find faults: builds zones/selftest, which has one of each, and compares.

    python tools/mapkit/test_check.py
"""
import os
import sys

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..")))
import numpy as np  # noqa: E402
from mapkit import build_world, check, server, track, zone  # noqa: E402
from mapkit.states import ROOT  # noqa: E402

b = zone.make("selftest")
r = check.run(b)
check.show(r, 40)


def found(name, s, side, text, level="ERROR", near=9):
    return any(q[0] == level and q[1] == name and abs(q[2] - s) < near and abs(q[3] - side) < near and text in q[5] for q in r.lines)


def clean(text):
    return not any(text in q[5] for q in r.lines)


tests = {
    "block in the clearance": found("clearance", 120, 3.5, "dirt"),
    "missing ballast": found("bed", 35, 2.2, "too low"),
    "buried anchor": found("anchors", 66, -10, "depot.tool_bench"),
    "locked room": found("walk", 104, -16, "depot.fuel_cage"),
    "pit without a way out": found("walk", 133, 33, "trap"),
    "dark hall": found("dark", 46, 65, "without any light", "WARN", 16),
    "loose plate": found("floating", 22, -38, "16 blocks hang"),
    "reachable mezzanine is accepted": clean("depot.spawn_room") and clean("depot.radio_console"),
    "raised lever is accepted": clean("depot.gate_control"),
    "plain anchors are accepted": clean("depot.battery_shelf") and clean("depot.locker_medbay"),
}


# ---- lanes and things to destroy: a wall across the right lane at s 5600, a step at s 5620, nothing to smash ----
lane = zone.Zone("lanes", 5540, 5660)
lane.complete = True


@lane.ground()
def shelves(t):
    t.level(0, 5540, 5660, -60, 60)
    t.level(5, 5620, 5660, -60, -10, soft=0)


@lane.part(5540, 5660)
def wall(b):
    b.track(0).fill(5599, 5602, -37, -11, 0, 12, "stone")


r = check.run(zone.make("lanes"), only=("lanes", "journal"))
check.show(r)
tests["wall across the lane of the Colossus"] = found("lanes", 5600, -24, "colossus_lane_right without a free strip")
tests["step in the lane"] = found("lanes", 5620, -24, "steps higher")
tests["free lane is accepted"] = clean("colossus_lane_left without") and clean("floor of canyon.colossus_lane_left")
tests["nothing to destroy"] = any("viaduct_collapse_zone: only" in q[5] for q in r.lines)


# ---- the ground at the border of two zones comes out the same in both ----
left, right = zone.Zone("ch1_ch2", 0, 1170), zone.Zone("ch3_ch4", 1170, 2800)  # stand-ins, in this process only


@left.ground(700, 1170, blend=30)
def concrete(t):
    t.level(0, 700, 1170, -80, 80)
    t.paint("cracked_concrete")
    t.layer("ash_layer", 0.4)


@right.ground(1170, 1500, blend=30)
def woods(t):
    t.hills(12, 45, 50)
    t.paint("podzol 3, grass_block 2")
    t.water(66, t.side > 60)


x, y = zone.make("ch1_ch2", 1050, 1170).w, zone.make("ch3_ch4", 1170, 1290).w
where = {(int(p), int(q)): i for i, (p, q) in enumerate(zip(x.cx, x.cz))}
equal = other = 0
for i, k in enumerate(zip(y.cx, y.cz)):
    j = where.get((int(k[0]), int(k[1])))
    if j is not None:
        m = x.inside[j << 8:(j + 1) << 8] & y.inside[i << 8:(i + 1) << 8] & (np.abs(y.s[i << 8:(i + 1) << 8] - 1170) < 40)
        same = x.vox[j << 16:(j + 1) << 16].reshape(256, 256)[:, m] == y.vox[i << 16:(i + 1) << 16].reshape(256, 256)[:, m]
        equal, other = equal + int(same.sum()), other + int((~same).sum())
print(f"border ground: {equal} blocks equal, {other} different")
tests["both zones see the same ground at their border"] = equal > 1e6 and other == 0


# ---- two zones in one save ----
def state(chunks, s, side, dy):
    """Name of a block in the saved regions."""
    x, y, z = np.floor(track.point_at(s, side, dy)).astype(int)
    for sec in chunks[x >> 4, z >> 4]["sections"]:
        if sec["Y"] == y >> 4:
            p = sec["block_states"]
            n = len(p["palette"])
            if n == 1:
                return p["palette"][0]["Name"]
            bits = max(4, (n - 1).bit_length())
            i = (y & 15) << 8 | (z & 15) << 4 | x & 15
            return p["palette"][(int(p["data"][i // (64 // bits)]) & (1 << 64) - 1) >> i % (64 // bits) * bits & (1 << bits) - 1]["Name"]


if __name__ == "__main__":
    out = f"{ROOT}/run/map/selftest"
    build_world.main(["selftest", "selftest_b", "--no-light", "--no-check", "-o", out])
    chunks = dict(server.read_chunks(f"{out}/region"))
    row = lambda side: [state(chunks, s + 0.5, side, 2.5) for s in range(125, 210)]  # noqa: E731
    a, c = row(40.5), row(50.5)
    print("bricks", sum(q == "minecraft:bricks" for q in a), "gold", sum(q == "minecraft:gold_block" for q in c), "iron", sum(q == "minecraft:iron_block" for q in c))
    tests["wall of the first zone goes on in the second"] = all(q == "minecraft:bricks" for q in a[5:60]) and "minecraft:bricks" not in a[61:]
    tests["row of the second zone goes on in the first"] = all(q == "minecraft:gold_block" for q in [*c[15:24], *c[35:75]])
    tests["each zone wins on its own ground"] = all(q == "minecraft:iron_block" for q in c[25:35])
    signs = [e for q in chunks.values() for e in q["block_entities"] if "FROM B" in str(e)]
    tests["sign across the border is kept once"] = len(signs) == 1
print()
for k, ok in tests.items():
    print("ok  " if ok else "FAIL", k)
sys.exit(0 if all(tests.values()) else 1)
