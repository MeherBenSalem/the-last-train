"""A stretch at the depot with faults built in on purpose, to test the checks: python tools/mapkit/test_check.py. Not part of the adventure."""
from mapkit import *

zone = Zone("selftest", 0, 160)
zone.complete = True  # judged by the anchors of docs/ANCHORS.md like a real zone


@zone.ground()
def flat(t):
    t.level(0, 0, 160, -90, 90)
    t.shoulder(0)
    t.paint("cracked_concrete", under="dirt")


@zone.part(0, 160)
def good(b):
    f = b.frame(78, 18, 4, turn="grid")                        # the mezzanine with stairs: must be found reachable
    f.floor(-6, 6, -6, 5, 0, "dirty_concrete")
    f.stairs(-10, 0, -4, 4, 2, "+u", "cracked_concrete")
    for a in (-6, 5):
        for c in (-6, 4):
            f.post(a, c, 0)
    f.anchor("depot.spawn_room", 0, 0, 0, look="-w", box=(8, 4, 10))
    f.anchor("depot.radio_console", 3, -4, 0)
    b.frame(108, 10, 1).floor(-2, 2, -2, 2, 0, "steel_panel")  # one step up


@zone.part(0, 160)
def faults(b):
    b.track(0).fill(120, 121, 3, 4, -1, 4, "dirt")              # in the way of the train
    f = b.frame(66, -10, 0, turn="grid")
    f.box(-3, 4, -3, 4, 0, 4, "stone")                         # buries depot.tool_bench
    p = b.frame(130, 30, 0, turn="grid")
    p.clear(0, 6, 0, 6, -5, 0)                                 # a pit nobody gets out of
    d = b.frame(40, 40, 0, turn="grid")
    d.shell(0, 12, 0, 40, 0, 5, "stone", ceil="stone")         # a dark hall with a doorway
    d.clear(5, 7, 0, 1, 0, 3)
    b.frame(20, -40, 12, turn="grid").box(0, 4, 0, 4, 0, 1, "stone")   # hangs in the air
    c = b.frame(104, -16, 0, turn="grid")
    c.walls([(-4, -4), (4, -4), (4, 4), (-4, 4)], 0, 4, "stone", closed=True)   # locks up depot.fuel_cage
    b.track(0).fill(30, 40, 1.8, 2.6, -1, 0, 0)                # ballast gone beside the standing train


@zone.part(0, 160)
def across(b):
    b.track(0).fill(130, 185, 40, 41, 2, 3, "bricks")          # reaches 25 blocks into the next zone
    b.track(0).fill(150, 170, 50, 51, 2, 3, "iron_block")      # meets the row of the next zone: each zone wins on its own ground
