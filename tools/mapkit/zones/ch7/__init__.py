"""Chapter 7, The Final Ride: s 4600 to 6500. Canyon, quarry shelf, viaduct, escape tunnel, sunrise.

land.py shapes the ground of the whole zone; the other files build on it, one per place.
"""
from mapkit import *

zone = Zone("ch7", 4600, 6500)

from . import land, viaduct, canyon, quarry, tunnel, sunrise  # noqa: E402,F401
