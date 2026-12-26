"""Where things lie in chapters 3 and 4, shared by the ground and the parts."""
from .base import Plot

# The fuel station: (0, 0) is the level crossing just ahead of the stopped train; +u is east, +w is north. The line runs along w = 0.8 u.
STATION = Plot(1727, 0, 0)
ROAD = [(0, -84), (0, 0), (0, 84)]
PATHS = [
    [(-4, 13), (-14, 12), (-24, 5), (-36, 1), (-45, 0)],          # road to cabin
    [(-24, -12), (-30, -7), (-38, -2), (-45, 0)],                   # train to cabin
    [(-47, 14), (-40, 24), (-28, 31), (-16, 33), (-7, 33)],       # cabin to tanker, through the wood
    [(35, -28), (40, -22), (42, -12)],                              # behind the shop to the shed
    [(4, 14), (10, 23), (14, 32), (10, 40), (3, 42)],             # east of the road, round to the far side of the tanker
    [(14, 32), (18, 38)],                                          # to the camper
    [(-6, -42), (-14, -34), (-22, -30)],                            # garage to the train
]

# Checkpoint 07: (0, 0) lies on the line at s 2390; +u is east, +w north. The line runs along w = -0.44 u: north is left of the train.
YARD = Plot(2390, 0, 0)
YARD_SPAN = (2262, 2560, -92, 66)            # level ground: s0, s1, side0, side1
GATE = 2420                                  # blast gate
LAB = -8                                     # floor of the bunker below the yard
WALL = Plot(2637, 0, 0)                      # the quarantine wall: here the line runs exactly east, so the wall is straight
