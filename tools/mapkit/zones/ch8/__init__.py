"""Chapter 8, The Last Station: s 6500 to 7700. River bridge, snow pass with the avalanche gallery, frozen lake, coast, Haven Point.

land.py shapes the ground; snowpass.py, seawall.py, lighthouse.py and haven.py build on it.
"""
from mapkit import *

zone = Zone("ch8", 6500, 7700)

from . import land, snowpass, seawall, lighthouse, haven  # noqa: E402,F401
