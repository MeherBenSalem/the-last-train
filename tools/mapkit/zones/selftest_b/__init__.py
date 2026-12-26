"""The neighbour of zones/selftest, to test how build_world.py joins two zones. Not part of the adventure."""
from mapkit import *

zone = Zone("selftest_b", 160, 300)


@zone.ground()
def flat(t):
    t.level(0, 160, 300, -90, 90)
    t.shoulder(0)
    t.paint("cracked_concrete", under="dirt")


@zone.part(160, 300)
def across(b):
    b.track(0).fill(140, 200, 50, 51, 2, 3, "gold_block")          # reaches 20 blocks into the zone before this one
    b.frame(175, 60, 0).line((-20, 0, -4), (-20, 0, -1), "stone")
    b.frame(175, 60, 0).sign(-20, 0, 0, ["FROM B"], "+w", kind="post")
