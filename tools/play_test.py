"""Starts a dedicated server and several real clients from the current build, waits for the scenario to end, and stops them.

    python tools/play_test.py platform --roles stand,walk,jump,roof [--latency 80]

    python tools/play_test.py crew yard
    python tools/play_test.py reach --world <save folder>

The first form runs one of the scripted scenarios. The second plays with four automated players, see tools/qa/session.py. The third needs no
clients: it reports every place of the missions that nobody can walk to, see testing/crew/ReachScan.java.
Run `gradlew classes createLaunchScripts` first. Everything lives under run/test/<scenario>/ and binds to 127.0.0.1 only.
"""
import argparse
import ctypes
import os
import shutil
import subprocess
import sys
import threading
import time

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
JAVA = os.path.join(os.environ.get("JAVA_HOME", "C:/Program Files/Java/jdk-21"), "bin", "java.exe")
OPTIONS = """version:3955
renderDistance:8
simulationDistance:6
maxFps:60
enableVsync:false
graphicsMode:0
ao:false
particles:1
entityShadows:false
pauseOnLostFocus:false
onboardAccessibility:false
skipMultiplayerWarning:true
joinedFirstServer:true
tutorialStep:none
narrator:0
soundCategory_master:0.0
guiScale:2
"""
PROPS = """online-mode=false
server-ip=127.0.0.1
server-port={port}
level-type=minecraft\\:flat
generate-structures=false
spawn-monsters=false
spawn-animals=false
spawn-npcs=false
spawn-protection=0
allow-flight=true
view-distance=8
simulation-distance=6
difficulty=normal
max-tick-time=-1
sync-chunk-writes=false
enable-command-block=false
"""


BUILD = ("classes/java/main", "resources/main")


class Frozen:
    """The compiled mod as it is now, copied into run/builds/<process>. A test makes it before it joins the queue. So it plays what you queued,
    and you can compile again at once, while it waits and while it runs. Use as `with Frozen() as build:` around GameSlot."""
    folder = os.path.join(ROOT, "run", "builds")

    def __enter__(self):
        os.makedirs(self.folder, exist_ok=True)
        for old in os.listdir(self.folder):
            if not alive(int(old)):  # left behind by a killed test
                shutil.rmtree(os.path.join(self.folder, old), ignore_errors=True)
        self.path = os.path.join(self.folder, str(os.getpid())).replace(os.sep, "/")
        shutil.rmtree(self.path, ignore_errors=True)
        for d in BUILD:
            shutil.copytree(f"{ROOT}/build/{d}", f"{self.path}/{d}", copy_function=shutil.copyfile)
        for side in ("client", "server"):  # the classpath names the two folders as well, and the mod must not be found twice
            text = open(f"{ROOT}/build/moddev/{side}RunClasspath.txt", encoding="utf-8").read()
            for d in BUILD:
                old, new = (os.path.normpath(f"{r}/{d}").replace("\\", "\\\\") for r in (f"{ROOT}/build", self.path))
                assert old in text, f"{d} is not in the classpath"
                text = text.replace(old, new)
            open(f"{self.path}/{side}RunClasspath.txt", "w", encoding="utf-8").write(text)
        return self.path

    def __exit__(self, *a):
        shutil.rmtree(self.path, ignore_errors=True)


def command(side, extra_jvm, args, mem, build=None):
    b = f"{ROOT}/build/moddev"
    mods = os.pathsep.join(f"lasttrain%%{build or f'{ROOT}/build'}/{d}" for d in BUILD)
    return [JAVA, f"@{build or b}/{side}RunClasspath.txt", f"@{b}/{side}RunVmArgs.txt", f"-Xmx{mem}m", "-XX:+UseG1GC", *extra_jvm,
            f"-Dfml.modFolders={mods}", "net.neoforged.devlaunch.Main", f"@{b}/{side}RunProgramArgs.txt", *args]


def wait_for(path, needles, timeout, proc):
    end = time.time() + timeout
    while time.time() < end:
        if os.path.exists(path):
            text = open(path, encoding="utf-8", errors="replace").read()
            for n in needles:
                if n in text:
                    return n
        if proc.poll() is not None:
            return None
        time.sleep(0.5)
    return None


def alive(pid):
    if os.name != "nt":
        return os.path.exists(f"/proc/{pid}")
    k = ctypes.windll.kernel32
    h = k.OpenProcess(0x1000, False, pid)
    if not h:
        return False
    code = ctypes.c_ulong()
    k.GetExitCodeProcess(h, ctypes.byref(code))
    k.CloseHandle(h)
    return code.value == 259  # still active


def free_gb():
    if os.name != "nt":
        return 99.0

    class Status(ctypes.Structure):
        _fields_ = [("length", ctypes.c_ulong), ("load", ctypes.c_ulong)] + [(n, ctypes.c_ulonglong) for n in "tp ap tf af tv av xv".split()]
    m = Status()
    m.length = ctypes.sizeof(m)
    ctypes.windll.kernel32.GlobalMemoryStatusEx(ctypes.byref(m))
    return m.ap / 2 ** 30


class GameSlot:
    """Shares this machine between game tests of all workspaces. First come, first served.

    A test with more than two clients, or with alone=True (use it to measure speed), runs by itself. Next to a small test one more small test
    may run when enough memory is free, but never the same test of the same workspace, because both would use the same folder.
    `index` is 0 or 1; use it to choose a port.
    """
    main = os.path.dirname(os.path.dirname(ROOT)) if os.path.basename(os.path.dirname(ROOT)) == "ws" else ROOT
    paths = [os.path.join(main, ".game-lock"), os.path.join(main, ".game-lock-2")]
    queue = os.path.join(main, ".game-queue")
    SMALL = 2
    SETTLE = 45  # seconds until a started test shows its real memory use

    def __init__(self, clients=4, alone=False, name=""):
        self.clients = clients
        self.name = name
        self.big = alone or clients > self.SMALL
        self.index = 0

    def __enter__(self):
        os.makedirs(self.queue, exist_ok=True)
        self.ticket = f"{time.time() / (1000 if os.environ.get('LASTTRAIN_FIRST') else 1):.3f}-{os.getpid()}"  # LASTTRAIN_FIRST: for the release run only
        mine = os.path.join(self.queue, self.ticket)
        open(mine, "w").write(f"{ROOT}\n{'big' if self.big else 'small'}\n{self.name}")
        told = None
        try:
            while True:
                if self.try_enter():
                    self.done = threading.Event()
                    threading.Thread(target=self.keep, daemon=True).start()
                    return self
                holder = self.holder()
                if holder != told:
                    print(f"waiting for the game slot, {holder}", flush=True)
                    told = holder
                time.sleep(1)
        finally:
            os.remove(mine)

    def try_enter(self):
        waiting = self.line()
        first = waiting[0][0] if waiting else None
        slots = [self.read(i) for i in (0, 1)]
        if first in (self.ticket, None) and slots[0] is None and (slots[1] is None or not self.big and self.room(slots[1])):
            return self.take(0)
        # The second place: only small tests, never past a big one that waits at the front, or it would wait forever.
        if self.big or slots[0] is None or slots[1] is not None or waiting and waiting[0][1] == "big":
            return False
        mine_first = next((t for t, kind, root, name in waiting if kind == "small" and not self.clash(slots[0], root, name)), None) == self.ticket
        return mine_first and self.room(slots[0]) and self.take(1)

    @staticmethod
    def clash(other, root, name):
        """Would a test use the folder of the one that runs already?"""
        return other[2] == root and other[3] in ("", name)

    def room(self, other):
        """Is there room beside the test that runs already?"""
        kind, age = other[:2]
        return kind != "big" and not self.clash(other, ROOT, self.name) and age > self.SETTLE and free_gb() > 4.5 + 2.2 * (self.clients + 1)

    def line(self):
        """Everybody who waits, as (ticket, kind, workspace, name). The kind is "" for a copy of this file from before there were two places."""
        out = []
        for name in sorted(os.listdir(self.queue), key=lambda n: float(n.split("-")[0])):
            path = os.path.join(self.queue, name)
            try:
                if alive(int(name.split("-")[1])):
                    root, kind, what = (open(path).read().split("\n") + ["", ""])[:3]
                    out.append((name, kind, root, what))
                else:
                    os.remove(path)  # its process ended while waiting
            except OSError:
                pass
        return out

    def read(self, i):
        """(kind, seconds since it began, workspace, name) of the test in place i, or None. Clears what a killed test left behind."""
        try:
            text = open(self.paths[i]).read().split("\n")
            touched = time.time() - os.path.getmtime(self.paths[i])
            pid, _, root = text[0].partition(" ")
            if pid and not alive(int(pid)) or touched > 900:
                os.remove(self.paths[i])
                return None
            if len(text) > 3:
                return text[1], time.time() - float(text[2]), root, text[3]
            return "", time.time() - os.path.getctime(self.paths[i]), root, ""  # from a copy of this file from before there were two places
        except (OSError, ValueError):
            return ("big", 0, "", "") if os.path.exists(self.paths[i]) else None

    def holder(self):
        for path in self.paths:
            try:
                return "held by " + open(path).read().split("\n")[0]
            except OSError:
                pass
        return "next in line comes first"

    def take(self, i):
        try:
            fd = os.open(self.paths[i], os.O_CREAT | os.O_EXCL | os.O_WRONLY)
        except OSError:
            return False
        os.write(fd, f"{os.getpid()} {ROOT}\n{'big' if self.big else 'small'}\n{time.time():.0f}\n{self.name}".encode())
        os.close(fd)
        self.index = i
        return True

    def keep(self):
        while not self.done.wait(60):
            os.utime(self.paths[self.index])

    def __exit__(self, *a):
        self.done.set()
        os.remove(self.paths[self.index])


def main():
    if sys.argv[1:2] == ["crew"]:
        sys.path.insert(0, os.path.join(ROOT, "tools", "qa"))
        import session
        return session.main(sys.argv[2:])
    a = arguments()
    with Frozen() as build, GameSlot(len(a.roles), a.alone, a.scenario) as slot:
        a.port = a.port or 25599 + 10 * slot.index
        return run(a, build)


def arguments():
    ap = argparse.ArgumentParser()
    ap.add_argument("scenario")
    ap.add_argument("--roles", help="one client for each; default stand,walk,jump,roof, and none for reach")
    ap.add_argument("--port", type=int, help="default 25599, or 25609 beside another test")
    ap.add_argument("--alone", action="store_true", help="no other test at the same time; use it to measure speed")
    ap.add_argument("--latency", type=int, default=0, help="extra round-trip milliseconds, with jitter")
    ap.add_argument("--timeout", type=int, default=240)
    ap.add_argument("--world", help="world folder to copy in")
    ap.add_argument("--keep-world", action="store_true")
    ap.add_argument("--jvm", action="append", default=[])
    a = ap.parse_args()
    a.roles = [r for r in (a.roles if a.roles is not None else "" if a.scenario == "reach" else "stand,walk,jump,roof").split(",") if r]
    return a


def run(a, build):
    base = f"{ROOT}/run/test/{a.scenario}"
    server_dir = f"{base}/server"
    if os.path.isdir(base) and not a.keep_world:
        shutil.rmtree(base)
    os.makedirs(server_dir, exist_ok=True)
    if a.world:
        shutil.copytree(a.world, f"{server_dir}/world", dirs_exist_ok=True)
    open(f"{server_dir}/eula.txt", "w").write("eula=true\n")
    open(f"{server_dir}/server.properties", "w").write(PROPS.format(port=a.port))
    roles = a.roles
    procs = []
    started = time.time()
    ok = False
    try:
        out = open(f"{base}/server.out", "w")
        flags = [f"-Dlasttrain.scenario={a.scenario}", f"-Dlasttrain.players={len(roles)}", *a.jvm]
        server = subprocess.Popen(command("server", flags, ["--nogui"], 2048, build), cwd=server_dir, stdout=out, stderr=subprocess.STDOUT,
                                  stdin=subprocess.DEVNULL)
        procs.append(server)
        port = a.port
        if a.latency:
            port += 1
            procs.append(subprocess.Popen([sys.executable, f"{ROOT}/tools/lag_proxy.py", str(port), str(a.port), str(a.latency)]))
        for i, role in enumerate(roles):
            d = f"{base}/client{i + 1}"
            os.makedirs(d, exist_ok=True)
            open(f"{d}/options.txt", "w").write(OPTIONS)
        # Start them together with the server. A client that is ready first keeps trying to connect.
        for i, role in enumerate(roles):
            d = f"{base}/client{i + 1}"
            args = ["--username", f"Bot{i + 1}", "--width", "854", "--height", "480", "--quickPlayMultiplayer", f"127.0.0.1:{port}"]
            procs.append(subprocess.Popen(command("client", [f"-Dlasttrain.bot={role}", f"-Dlasttrain.address=127.0.0.1:{port}", *a.jvm], args, 1800, build), cwd=d,
                                          stdout=open(f"{base}/client{i + 1}.out", "w"), stderr=subprocess.STDOUT, stdin=subprocess.DEVNULL))
        if not wait_for(f"{base}/server.out", ["Done ("], 120, server):
            print("server did not start; see", f"{base}/server.out")
            return 1
        print(f"server up after {time.time() - started:.0f}s", flush=True)
        ok = wait_for(f"{base}/server.out", ["SCENARIO finished", "SCENARIO failed"], a.timeout, server) == "SCENARIO finished"
        print(f"scenario {'finished' if ok else 'DID NOT FINISH'} after {time.time() - started:.0f}s", flush=True)
        time.sleep(3)
    finally:
        for p in procs:
            if p.poll() is None:
                p.kill()
                p.wait()
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
