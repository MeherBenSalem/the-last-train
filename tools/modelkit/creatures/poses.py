"""Pose strips for judging motion: python poses.py <geo> <species> <view> clip:t,t,t clip:t,t ...  Runs the renders side by side."""
import os
import subprocess
import sys

from PIL import Image

from common import animation, paths

geo, species, view, *clips = sys.argv[1:]
g, t = paths(geo)
here = os.path.dirname(os.path.abspath(__file__))
jobs = []
for c in clips:
    clip, times = c.split(":")
    out = f"out/_{geo}_{clip}_{view}.png"
    jobs.append((out, subprocess.Popen([sys.executable, os.path.join(here, "../preview.py"), g, t, out, "--views", view, "--size", os.environ.get("SIZE", "300"),
                                        "--anim", animation(species), "--clip", clip, "--times", times], stdout=subprocess.DEVNULL)))
images = []
for out, p in jobs:
    if p.wait():
        sys.exit(f"{out} failed")
    tall = Image.open(out).convert("RGB")
    n = tall.height // tall.width  # one view: a column of square frames, laid out as a row here
    row = Image.new("RGB", (n * tall.width, tall.width))
    for k in range(n):
        row.paste(tall.crop((0, k * tall.width, tall.width, (k + 1) * tall.width)), (k * tall.width, 0))
    images.append(row)
    os.remove(out)
sheet = Image.new("RGB", (max(i.width for i in images), sum(i.height for i in images)))
y = 0
for i in images:
    sheet.paste(i, (0, y))
    y += i.height
sheet.save(f"out/{geo}_poses_{view}.png")
print(sheet.size)
