"""Builds the train models. See the other files here for the models themselves.

    python tools/modelkit/train/build.py [locomotive engineering living defensive up:locomotive up:engineering up:living up:defensive track]

Without names it builds everything, in parallel; the upgrades wait for their carriage, whose shadow falls on them. up:<carriage>:<id,id> builds single ones.
"""
import os
import subprocess
import sys
import time

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..")))
CARRIAGES = ("locomotive", "engineering", "living", "defensive")
TARGETS = (*CARRIAGES, *("up:" + c for c in CARRIAGES), "track")


def one(target):
    if target == "track":
        from train import track
        return track.main()
    if target.startswith("up:"):
        from train import upgrades
        _, carriage, *only = target.split(":")
        return upgrades.main([carriage], only[0].split(",") if only else None)
    import train_layout as L
    from train import bake
    car = __import__(f"train.{target}", fromlist=["x"]).build()
    bake.finish(car, target, L.LIGHTS[target], rays=int(os.environ.get("TRAIN_RAYS", 72)))  # TRAIN_RAYS=20 for a quick look


def main():
    want = sys.argv[1:] or list(TARGETS)
    if len(want) == 1:
        return one(want[0])
    t = time.time()
    env = dict(os.environ, OMP_NUM_THREADS="1", OPENBLAS_NUM_THREADS="1")
    bad = []
    for batch in ([w for w in want if not w.startswith("up:")], [w for w in want if w.startswith("up:")]):
        ps = [(w, subprocess.Popen([sys.executable, os.path.abspath(__file__), w], env=env)) for w in batch]
        bad += [w for w, p in ps if p.wait()]
    print(f"{time.time() - t:.0f}s")
    if bad:
        sys.exit("failed: " + ", ".join(bad))


if __name__ == "__main__":
    main()
