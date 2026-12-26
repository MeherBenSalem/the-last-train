"""Runs a scenario with Sodium and Iris in the first client, with or without a shader pack, to see that interface and pictures survive it.

    python tools/modelkit/ui/with_shaders.py ui_hud ui_main,ui_mate --pack ComplementaryReimagined_r5.6.1.zip

Takes the mods from run/deps and the pack from run/deps/shaderpack. They are other people's work, for tests on this machine only: never part of the
project or its packages. The results lie in run/test/<scenario>_shaders or run/test/<scenario>_sodium.
"""
import argparse
import os
import shutil
import subprocess
import sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", ".."))
MODS = ("sodium-0.6.13", "iris-1.8.12")

ap = argparse.ArgumentParser()
ap.add_argument("scenario")
ap.add_argument("roles")
ap.add_argument("--pack", help="file name in run/deps/shaderpack; without it, shaders stay off")
a = ap.parse_args()

name = a.scenario + ("_shaders" if a.pack else "_sodium")
base = f"{ROOT}/run/test/{name}"
if os.path.isdir(base):
    shutil.rmtree(base)
client = f"{base}/client1"
for folder in ("mods", "config", "shaderpacks"):
    os.makedirs(f"{client}/{folder}")
for mod in MODS:
    shutil.copy(f"{ROOT}/run/deps/{mod}.jar", f"{client}/mods/")
if a.pack:
    shutil.copy(f"{ROOT}/run/deps/shaderpack/{a.pack}", f"{client}/shaderpacks/")
with open(f"{client}/config/iris.properties", "w") as f:
    f.write(f"shaderPack={a.pack or ''}\nenableShaders={'true' if a.pack else 'false'}\ndisableUpdateMessage=true\n")
sys.exit(subprocess.call([sys.executable, f"{ROOT}/tools/play_test.py", name, "--roles", a.roles, "--keep-world", "--timeout", "420",
                          f"--jvm=-Dlasttrain.scenario={a.scenario}"]))
