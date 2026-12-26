"""Stages the marketing pictures: a private server on this computer with a copy of the finished map, and one client as the recording camera.

    python marketing/source/capture.py start <world folder>   # server and client, keeps running until Ctrl+C
    python marketing/source/capture.py run <file.txt>         # sends one command per line to that server

Run `gradlew classes createLaunchScripts` first. Lines of a command file: a server command, `as <command>` to run it as the camera, `wait <seconds>`,
`act <json>` for a mission action,
`cam <s> <side> <up> : <s> <side> <up>` to put the camera beside the track and aim it (metres along the line, to the left of it, above the rails),
`shot <name>` to save run/marketing/shots/<name>.png, or `# comment`. Everything lives under run/marketing/ and binds to 127.0.0.1 only.
"""
import json
import math
import os
import shutil
import socket
import struct
import subprocess
import sys
import time

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
sys.path.insert(0, os.path.join(ROOT, "tools"))
import play_test  # noqa: E402

BASE = f"{ROOT}/run/marketing"
PORT, RCON, PASSWORD = 25631, 25632, "local-only"
CAMERA = "Camera"
LINE = []
OPTIONS = play_test.OPTIONS
for old, new in (("renderDistance:8", "renderDistance:16"), ("simulationDistance:6", "simulationDistance:10"), ("graphicsMode:0", "graphicsMode:1"),
                 ("ao:false", "ao:true"), ("particles:1", "particles:0"), ("entityShadows:false", "entityShadows:true")):
    assert old in OPTIONS
    OPTIONS = OPTIONS.replace(old, new)
OPTIONS += "mipmapLevels:4\nbiomeBlendRadius:4\nentityDistanceScaling:2.0\nfov:0.0\nmenuBackgroundBlurriness:0\n"


def start(world):
    server_dir, client_dir = f"{BASE}/server", f"{BASE}/client"
    shutil.rmtree(server_dir, ignore_errors=True)
    os.makedirs(client_dir, exist_ok=True)
    shutil.copytree(world, f"{server_dir}/world")
    open(f"{server_dir}/eula.txt", "w").write("eula=true\n")
    props = play_test.PROPS.format(port=PORT).replace("view-distance=8", "view-distance=16").replace("simulation-distance=6", "simulation-distance=10")
    open(f"{server_dir}/server.properties", "w").write(props + f"enable-rcon=true\nrcon.port={RCON}\nrcon.password={PASSWORD}\nbroadcast-rcon-to-ops=false\n")
    open(f"{client_dir}/options.txt", "w").write(OPTIONS)
    with play_test.Frozen() as build:
        procs = []
        try:
            procs.append(subprocess.Popen(play_test.command("server", [], ["--nogui"], 3072, build), cwd=server_dir, stdin=subprocess.DEVNULL,
                                          stdout=open(f"{BASE}/server.out", "w"), stderr=subprocess.STDOUT))
            args = ["--username", CAMERA, "--width", "1920", "--height", "1080", "--quickPlayMultiplayer", f"127.0.0.1:{PORT}"]
            if not play_test.wait_for(f"{BASE}/server.out", ["Done ("], 180, procs[0]):
                raise SystemExit("the server did not start, see run/marketing/server.out")
            procs.append(subprocess.Popen(play_test.command("client", [], args, 3584, build), cwd=client_dir, stdin=subprocess.DEVNULL,
                                          stdout=open(f"{BASE}/client.out", "w"), stderr=subprocess.STDOUT))
            print("ready", flush=True)
            while all(p.poll() is None for p in procs) and not os.path.exists(f"{BASE}/stop"):
                time.sleep(1)
        finally:
            for p in procs:
                if p.poll() is None:
                    p.kill()
                    p.wait()
            if os.path.exists(f"{BASE}/stop"):
                os.remove(f"{BASE}/stop")


class Rcon:
    def __init__(self):
        self.s = socket.create_connection(("127.0.0.1", RCON), 30)
        self.send(3, PASSWORD)

    def send(self, kind, text):
        body = struct.pack("<ii", 1, kind) + text.encode() + b"\0\0"
        self.s.sendall(struct.pack("<i", len(body)) + body)
        n = struct.unpack("<i", self.read(4))[0]
        return self.read(n)[8:-2].decode("utf-8", "replace")

    def read(self, n):
        out = b""
        while len(out) < n:
            part = self.s.recv(n - len(out))
            if not part:
                raise SystemExit("the server closed the connection")
            out += part
        return out


def spot(s, side, up):
    """A place beside the line, in world coordinates."""
    global LINE
    if not LINE:
        LINE = json.load(open(f"{ROOT}/src/main/resources/lasttrain/route/main.json"))["samples"]
    i = int(s)
    a, b = (LINE[3 * k:3 * k + 3] for k in (i, i + 1))
    dx, dz = b[0] - a[0], b[2] - a[2]
    n = math.hypot(dx, dz)
    return a[0] + dx * (s - i) + dz / n * side, a[1] + up, a[2] + dz * (s - i) - dx / n * side


def aim(text):
    eye, at = (spot(*map(float, part.split())) for part in text.split(":"))
    dx, dy, dz = (q - p for p, q in zip(eye, at))
    yaw, pitch = math.degrees(math.atan2(-dx, dz)), -math.degrees(math.atan2(dy, math.hypot(dx, dz)))
    return f"tp {CAMERA} {eye[0]:.2f} {eye[1] - 1.62:.2f} {eye[2]:.2f} {yaw:.2f} {pitch:.2f}"


def shot(r, name):
    folder = f"{BASE}/client/screenshots"
    before = set(os.listdir(folder)) if os.path.isdir(folder) else set()
    r.send(2, f"execute as {CAMERA} run lasttrain cinematic shot")
    end = time.time() + 30
    while time.time() < end:
        new = set(os.listdir(folder)) - before if os.path.isdir(folder) else set()
        if new:
            path = f"{folder}/{new.pop()}"
            while b"IEND" not in open(path, "rb").read()[-16:]:  # until it is written
                time.sleep(0.1)
            os.makedirs(f"{BASE}/shots", exist_ok=True)
            shutil.move(path, f"{BASE}/shots/{name}.png")
            return "saved"
        time.sleep(0.1)
    return "NO PICTURE"


def run(lines):
    r = Rcon()
    for line in (l.strip() for l in lines):
        if not line or line.startswith("#"):
            continue
        if line.startswith("wait "):
            time.sleep(float(line[5:]))
            continue
        if line.startswith("shot "):
            print(">", line, "|", shot(r, line[5:]), flush=True)
            continue
        if line.startswith("cam "):
            line = aim(line[4:])
        if line.startswith("act "):
            line = "lasttrain debug action " + line[4:]
        if line.startswith("as "):
            line = f"execute as {CAMERA} at {CAMERA} run {line[3:]}"
        print(">", line, "|", r.send(2, line).strip(), flush=True)


if __name__ == "__main__":
    if sys.argv[1] == "start":
        start(sys.argv[2])
    else:
        run(open(sys.argv[2], encoding="utf-8") if os.path.exists(sys.argv[2]) else sys.argv[2].split(";"))
