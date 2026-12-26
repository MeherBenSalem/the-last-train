"""Contact sheets of a creature for judging by eye: python look.py infected_hazmat infected walk 0,0.3,0.65 [views] [out]"""
import os
import subprocess
import sys

from common import animation, paths

name, anim, clip, times = sys.argv[1:5]
views = sys.argv[5] if len(sys.argv) > 5 else "right,front"
out = sys.argv[6] if len(sys.argv) > 6 else f"out/{name}_{clip}.png"
os.makedirs(os.path.dirname(out), exist_ok=True)
geo, tex = paths(name)
size = os.environ.get("SIZE", "420")
subprocess.run([sys.executable, os.path.join(os.path.dirname(os.path.abspath(__file__)), "../preview.py"), geo, tex, out, "--views", views, "--size", size,
                *(["--anim", animation(anim), "--clip", clip, "--times", times] if clip != "-" else []), *sys.argv[7:]], check=True)
