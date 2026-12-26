"""Photographs a zone in the real game and puts each picture beside the preview from the same place.

    python tools/mapkit/photo.py showcase --cam 982,2,6 --cam 1052,0,3@0,5      cameras as in preview.py
    python tools/mapkit/photo.py ch1_ch2 --cam depot.cam_intro_pan --keep       uses the save in run/map/world as it is

Builds the save of the zone, runs it through tools/play_test.py (dedicated server and one client; waits for the machine's game slot) and writes
run/map/photo/<camera>.png: left the game, right the preview. Needs `gradlew classes createLaunchScripts` once.
"""
import argparse
import glob
import json
import os
import shutil
import subprocess
import sys
import time

if __package__ in (None, ""):
    sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..")))
    import mapkit.photo
    sys.exit(mapkit.photo.main())

from PIL import Image

from .preview import camera
from .states import ROOT

FIRST, EACH = 160, 140  # ticks before the first picture and for each one


def datapack(world, shots):
    """A function that flies the only player from camera to camera and asks for the pictures (worldgen/client/MapCamera takes them)."""
    d = f"{world}/datapacks/photo"
    for sub in ("data/photo/function", "data/minecraft/tags/function"):
        os.makedirs(f"{d}/{sub}", exist_ok=True)
    json.dump({"pack": {"pack_format": 48, "description": "camera"}}, open(f"{d}/pack.mcmeta", "w"))
    json.dump({"values": ["photo:load"]}, open(f"{d}/data/minecraft/tags/function/load.json", "w"))
    json.dump({"values": ["photo:tick"]}, open(f"{d}/data/minecraft/tags/function/tick.json", "w"))
    open(f"{d}/data/photo/function/load.mcfunction", "w").write("scoreboard objectives add photo dummy\nscoreboard players set t photo 0\n")
    lines = ["execute if entity @a run scoreboard players add t photo 1"]
    at = lambda n, c: lines.append(f"execute if score t photo matches {n} run {c}")  # noqa: E731
    for i, (name, eye, yaw, pitch) in enumerate(shots):
        n = 20 if i == 0 else FIRST + (i - 1) * EACH + 20
        at(n, "gamemode spectator @a")
        where = f"tp @a {eye[0]:.3f} {eye[1] - 1.62:.3f} {eye[2]:.3f} {(yaw + 180) % 360 - 180:.2f} {pitch:.2f}"
        at(n + 2, where)
        at(FIRST + i * EACH - 20, where)
        at(FIRST + i * EACH, f'tellraw @a "SHOT {name}"')
    at(FIRST + (len(shots) - 1) * EACH + 30, "say SCENARIO finished")
    open(f"{d}/data/photo/function/tick.mcfunction", "w").write("\n".join(lines) + "\n")


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("zone")
    ap.add_argument("--cam", action="append", required=True)
    ap.add_argument("--look")
    ap.add_argument("--keep", action="store_true", help="do not build the save again")
    ap.add_argument("--world", default=f"{ROOT}/run/map/world")
    a = ap.parse_args()
    t = time.time()
    here = os.path.dirname(os.path.abspath(__file__))
    if not a.keep and subprocess.call([sys.executable, f"{here}/build_world.py", a.zone, "--no-light", "--no-check", "-o", a.world]):
        return 1
    built = {k: {q: v[q] for q in ("s", "side", "dy", "facing")} for k, v in json.load(open(f"{ROOT}/run/map/anchors.json"))["anchors"].items()}
    shots = [camera(c, a.look, built) for c in a.cam]
    out = f"{ROOT}/run/map/photo"
    os.makedirs(out, exist_ok=True)
    view = [sys.executable, f"{here}/preview.py", a.zone, "--vanilla", "8", "--size", "1600x900", "-o", f"{out}/preview"]
    if a.look:
        view += ["--look", a.look]
    subprocess.check_call(view + [q for c in a.cam for q in ("--cam", c)], stdout=subprocess.DEVNULL)
    shutil.rmtree(f"{out}/world", ignore_errors=True)
    shutil.copytree(a.world, f"{out}/world")
    datapack(f"{out}/world", shots)
    code = subprocess.call([sys.executable, f"{ROOT}/tools/play_test.py", "photo", "--roles", "camera", "--world", f"{out}/world", "--timeout", str(120 + 10 * len(shots))])
    found = 0
    for name, *_ in shots:
        game = glob.glob(f"{ROOT}/run/test/photo/client1/screenshots/{name}.png")
        if not game:
            print(f"no picture of {name}; see {ROOT}/run/test/photo/client1.out")
            continue
        left, right = Image.open(game[0]).convert("RGB"), Image.open(f"{out}/preview/{a.zone}_{name}.png").convert("RGB")
        left = left.resize((int(left.width * right.height / left.height), right.height))
        both = Image.new("RGB", (left.width + right.width + 8, right.height), "white")
        both.paste(left, (0, 0))
        both.paste(right, (left.width + 8, 0))
        both.save(f"{out}/{name}.png")
        print(f"{out}/{name}.png")
        found += 1
    print(f"{found} of {len(shots)} pictures after {time.time() - t:.0f} s")
    return int(code != 0 or found < len(shots))
