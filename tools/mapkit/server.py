"""Loads a save in a real dedicated server (without players): proves that it loads, and has the light calculated and stored once.

    python tools/mapkit/server.py run/map/world          # check and bake light in place
Needs `gradlew classes createLaunchScripts` once. Uses the machine-wide game lock of tools/play_test.py.
"""
import glob
import json
import os
import re
import shutil
import struct
import subprocess
import sys
import time
import zlib

if __package__ in (None, ""):
    sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..")))
    import mapkit.server
    sys.exit(mapkit.server.main())

from . import nbt
from .states import ROOT

BAD = re.compile(r"/ERROR\]|/FATAL\]|Unknown (block|registry)|Failed to|Skipping|Couldn't|Exception|corrupt|missing", re.I)
FINE = re.compile(r"dynamic registries|Ambiguity between|server.properties|Failed to (verify|retrieve)|usercache|ops.json|banned|whitelist|Mixin apply|@Mixin target|mixin|refmap|authlib|advancement", re.I)


class Server:
    """A dedicated server with an open console."""

    def __init__(self, folder, port=25598, memory=3000):
        sys.path.insert(0, f"{ROOT}/tools")
        import play_test
        self.pt, self.folder = play_test, folder
        os.makedirs(folder, exist_ok=True)
        open(f"{folder}/eula.txt", "w").write("eula=true\n")
        open(f"{folder}/server.properties", "w").write(play_test.PROPS.format(port=port))
        self.log = f"{folder}/server.out"
        self.p = subprocess.Popen(play_test.command("server", [], ["--nogui"], memory), cwd=folder, stdout=open(self.log, "w"), stderr=subprocess.STDOUT, stdin=subprocess.PIPE, text=True)
        self.seen = 0

    def text(self):
        return open(self.log, encoding="utf-8", errors="replace").read()

    def wait(self, needle, timeout=120):
        end = time.time() + timeout
        while time.time() < end:
            t = self.text()
            at = t.find(needle, self.seen)
            if at >= 0:
                self.seen = at + len(needle)
                return True
            if self.p.poll() is not None:
                return False
            time.sleep(0.1)
        return False

    def send(self, *lines):
        self.p.stdin.write("".join(x + "\n" for x in lines))
        self.p.stdin.flush()

    def problems(self):
        return [x for x in self.text().splitlines() if BAD.search(x) and not FINE.search(x)]

    def stop(self):
        if self.p.poll() is None:
            try:
                self.send("stop")
                self.p.wait(90)
            except (subprocess.TimeoutExpired, OSError):
                self.p.kill()
                self.p.wait()


def read_chunks(region_folder, wanted=None):
    """Yields ((cx, cz), chunk NBT) of a region folder."""
    for f in glob.glob(f"{region_folder}/r.*.mca"):
        data = open(f, "rb").read()
        rx, rz = map(int, os.path.basename(f).split(".")[1:3])
        for i in range(1024 if len(data) >= 8192 else 0):
            at = struct.unpack_from(">I", data, i * 4)[0] >> 8
            pos = (rx * 32 + i % 32, rz * 32 + i // 32)
            if at and (wanted is None or pos in wanted):
                n, kind = struct.unpack_from(">IB", data, at * 4096)
                raw = data[at * 4096 + 5:at * 4096 + 4 + n]
                yield pos, nbt.load(zlib.decompress(raw) if kind == 2 else raw)


def rectangles(chunks, limit=200):
    """Covers chunks with rectangles of at most `limit` chunks: rows of runs, merged downwards."""
    rows = {}
    for x, z in sorted(chunks):
        rows.setdefault(x, []).append(z)
    out = []
    for x, zs in rows.items():
        a = zs[0]
        for p, q in zip(zs, zs[1:] + [None]):
            if q != p + 1:
                last = out[-1] if out else None
                if last and last[2] == x - 1 and last[1] <= a and last[3] >= p and (last[3] - last[1] + 1) * (x - last[0] + 1) <= limit:
                    last[2] = x
                else:
                    out.append([x, a, x, p])
                a = q
    return out


def bake(world, memory=3000):
    """Returns a list of problems. The regions of the save are replaced by the ones with light."""
    folder = f"{ROOT}/run/map/bake"
    if os.path.isdir(folder):
        shutil.rmtree(folder)
    os.makedirs(folder)
    shutil.copytree(world, f"{folder}/world")
    chunks = set(_present(world))
    rects = rectangles(chunks)
    sys.path.insert(0, f"{ROOT}/tools")
    import play_test
    t = time.time()
    with play_test.GameSlot(clients=0, name="bake") as slot:
        s = Server(folder, port=25597 - 10 * slot.index, memory=memory)
        try:
            if not s.wait("Done ("):
                return ["the server did not start; see " + s.log] + s.problems()[:20]
            print(f"server up after {time.time() - t:.0f} s, {len(chunks)} chunks in {len(rects)} steps", flush=True)
            t = time.time()
            for i, (x0, z0, x1, z1) in enumerate(rects):
                area = f"{x0 * 16} {z0 * 16} {x1 * 16} {z1 * 16}"
                s.send(f"forceload add {area}", f"forceload remove {area}", f"say step-{i}-done")
                if not s.wait(f"step-{i}-done", 240):
                    return [f"the server stopped at chunks {(x0, z0)} to {(x1, z1)}; see {s.log}"] + s.problems()[:20]
                if i % 10 == 9:
                    print(f"  {i + 1}/{len(rects)} after {time.time() - t:.0f} s", flush=True)
            s.send("save-all flush")
            s.wait("Saved the game", 300)
            took = time.time() - t
        finally:
            s.stop()
    problems = s.problems()
    lit = dict.fromkeys(chunks, False)
    for pos, c in read_chunks(f"{folder}/world/region", chunks):
        lit[pos] = bool(c.get("isLightOn"))
    dark = [p for p, v in lit.items() if not v]
    if dark:
        problems.append(f"{len(dark)} chunks came back without light, for example {dark[:4]}")
    else:
        shutil.rmtree(f"{world}/region")
        shutil.copytree(f"{folder}/world/region", f"{world}/region")
    print(f"light stored for {len(chunks) - len(dark)} of {len(chunks)} chunks in {took:.0f} s")
    return problems


def _present(world):
    for f in glob.glob(f"{world}/region/r.*.mca"):
        rx, rz = map(int, os.path.basename(f).split(".")[1:3])
        with open(f, "rb") as h:
            table = h.read(4096)
        for i in range(1024):
            if table[i * 4:i * 4 + 4] != bytes(4):
                yield rx * 32 + i % 32, rz * 32 + i // 32


def main():
    problems = bake(os.path.abspath(sys.argv[1]))
    print("\n".join(problems) or "no problems in the server log")
    return 1 if problems else 0
