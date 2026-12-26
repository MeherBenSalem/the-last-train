"""Proves the client pack and the server package together, without a development environment.

    python tools/package/check_client.py            uses dist/*.mrpack and dist/*-server.zip

Installs the .mrpack into an empty folder as a launcher does (its files, their checksums, NeoForge by its own installer), starts the
packaged server, lets that client join, starts the adventure from the server console, and stops both. Everything is under run/package/.
Only for the test: the server listens on 127.0.0.1 alone and does not ask Mojang about accounts, because a test client has none.
NeoForge and Minecraft's libraries are kept in run/package/launcher between runs; the pack itself is installed anew each time.
"""
import contextlib
import ctypes
import glob
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import time
import urllib.parse
import urllib.request
import zipfile
from concurrent.futures import ThreadPoolExecutor

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import check_server as srv  # noqa: E402

play_test = srv.play_test
ROOT = srv.ROOT
LAUNCHER = os.path.join(ROOT, "run", "package", "launcher")
GAME = os.path.join(ROOT, "run", "package", "client")
GRADLE = os.environ.get("GRADLE_USER_HOME", os.path.join(os.path.expanduser("~"), ".gradle"))
ASSETS = os.path.join(GRADLE, "caches", "neoformruntime", "assets")
NAME = "Player1"


def digest(data, kind):
    return hashlib.new(kind, data).hexdigest()


def download(url):
    if urllib.parse.urlsplit(url).scheme != "https":
        sys.exit(f"not a secure address: {url}")
    with urllib.request.urlopen(url, timeout=60) as r:
        return r.read()


def local_copy(sha1):
    """Gradle keeps each file in a folder named after its SHA-1, without leading zeros."""
    for path in glob.glob(os.path.join(GRADLE, "caches", "modules-2", "files-2.1", "*", "*", "*", sha1.lstrip("0"), "*")):
        return open(path, "rb").read()
    return None


def install_pack(mrpack):
    """What Prism Launcher does with an .mrpack: the overrides, then every listed file, checked."""
    shutil.rmtree(GAME, ignore_errors=True)
    os.makedirs(GAME)
    ours = {digest(open(p, "rb").read(), "sha512"): p for p in glob.glob(os.path.join(ROOT, "run", "deps", "*.jar"))}
    with zipfile.ZipFile(mrpack) as z:
        index = json.loads(z.read("modrinth.index.json"))
        for prefix in ("overrides/", "client-overrides/"):
            for n in z.namelist():
                if n.startswith(prefix) and not n.endswith("/"):
                    write(GAME, n[len(prefix):], z.read(n))
    for f in index["files"]:
        if f["env"]["client"] == "unsupported":
            continue
        have = ours.get(f["hashes"]["sha512"])
        data = open(have, "rb").read() if have else download(f["downloads"][0])
        if digest(data, "sha512") != f["hashes"]["sha512"] or len(data) != f["fileSize"]:
            sys.exit(f"{f['path']} does not match the checksum in the pack")
        write(GAME, f["path"], data)
    return index["dependencies"]


def write(root, name, data):
    path = os.path.abspath(os.path.join(root, name))
    if not path.startswith(os.path.abspath(root) + os.sep):
        sys.exit(f"{name} points out of the folder")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    open(path, "wb").write(data)


def allowed(rules):
    ok = not rules
    for r in rules or []:
        if r.get("features"):
            continue
        system = r.get("os", {})
        if system.get("name", "windows" if os.name == "nt" else "linux") == ("windows" if os.name == "nt" else "linux") and system.get("arch", "x64") != "x86":
            ok = r["action"] == "allow"
    return ok


def install_loader(neoforge):
    """NeoForge's own installer, then the libraries a launcher would add. Returns the merged description of the version."""
    os.makedirs(LAUNCHER, exist_ok=True)
    described = os.path.join(LAUNCHER, "versions", f"neoforge-{neoforge}", f"neoforge-{neoforge}.json")
    if not os.path.exists(described):
        line = next(x for x in open(os.path.join(srv.FOLDER, "setup", "setup.txt")) if "-installer.jar" in x)
        sha512, _, url = line.split()
        data = download(url)
        if digest(data, "sha512") != sha512:
            sys.exit("the NeoForge installer does not match its recorded checksum")
        write(LAUNCHER, "installer.jar", data)
        write(LAUNCHER, "launcher_profiles.json", b'{"profiles":{}}')
        with open(os.path.join(LAUNCHER, "install.log"), "w") as log:
            code = subprocess.run([play_test.JAVA, "-jar", "installer.jar", "--installClient", LAUNCHER], cwd=LAUNCHER, stdout=log, stderr=log, timeout=600).returncode
        if code or not os.path.exists(described):
            sys.exit(f"NeoForge's installer failed, see {LAUNCHER}/install.log")
    loader = json.load(open(described, encoding="utf-8"))
    base = json.load(open(os.path.join(LAUNCHER, "versions", loader["inheritsFrom"], loader["inheritsFrom"] + ".json"), encoding="utf-8"))
    libraries, seen = [], set()
    for lib in loader["libraries"] + base["libraries"]:
        artifact = lib.get("downloads", {}).get("artifact")
        parts = lib["name"].split(":")
        key = (parts[0], parts[1], parts[3] if len(parts) > 3 else "")  # the loader's version of a library wins
        if artifact and allowed(lib.get("rules")) and key not in seen:
            seen.add(key)
            libraries.append(artifact)

    def get(artifact):
        path = os.path.join(LAUNCHER, "libraries", artifact["path"])
        if os.path.exists(path):
            return 0
        data = local_copy(artifact["sha1"])
        fresh = data is None
        data = download(artifact["url"]) if fresh else data
        if digest(data, "sha1") != artifact["sha1"]:
            sys.exit(f"{artifact['path']} does not match its checksum")
        write(os.path.join(LAUNCHER, "libraries"), artifact["path"], data)
        return fresh

    with ThreadPoolExecutor(8) as pool:
        print(f"{len(libraries)} libraries, {sum(pool.map(get, libraries))} downloaded")
    return loader, base, libraries


def command(loader, base, libraries, address):
    lib = os.path.join(LAUNCHER, "libraries")
    jars = [os.path.join(lib, a["path"].replace("/", os.sep)) for a in libraries]
    # As the launcher does it: the game's jar under the name of the loader's version, which NeoForge leaves out of its modules.
    own = os.path.join(LAUNCHER, "versions", loader["id"], loader["id"] + ".jar")
    if not os.path.exists(own):
        shutil.copyfile(os.path.join(LAUNCHER, "versions", base["id"], base["id"] + ".jar"), own)
    jars.append(own)
    values = {
        "library_directory": lib, "classpath_separator": os.pathsep, "classpath": os.pathsep.join(jars), "version_name": loader["id"],
        "natives_directory": os.path.join(GAME, "natives"), "launcher_name": "check_client", "launcher_version": "1",
        "auth_player_name": NAME, "game_directory": GAME, "assets_root": ASSETS, "assets_index_name": base["assetIndex"]["id"],
        "auth_uuid": "00000000000000000000000000000001", "auth_access_token": "0", "clientid": "0", "auth_xuid": "0", "user_type": "legacy", "version_type": "release",
    }

    def fill(kind):
        for a in base["arguments"][kind] + loader["arguments"].get(kind, []):
            if isinstance(a, dict):
                if not allowed(a["rules"]) or any("features" in r for r in a["rules"]):
                    continue
                a = a["value"]
            for x in [a] if isinstance(a, str) else a:
                yield re.sub(r"\$\{(\w+)}", lambda m: values[m[1]], x)

    return [play_test.JAVA, "-Xmx3000m", *fill("jvm"), loader["mainClass"], *fill("game"),
            "--width", "1280", "--height", "720", "--quickPlayMultiplayer", address]


def picture(pid, path):
    """The client's own window, and nothing else of the screen."""
    if os.name != "nt":
        return False
    try:
        from PIL import Image
    except ImportError:
        return False
    u, g = ctypes.windll.user32, ctypes.windll.gdi32
    for f in (u.GetDC, u.GetWindowDC, g.CreateCompatibleDC, g.CreateCompatibleBitmap, g.SelectObject):
        f.restype = ctypes.c_void_p
    found = []

    @ctypes.WINFUNCTYPE(ctypes.c_bool, ctypes.c_void_p, ctypes.c_void_p)
    def each(h, _):
        owner = ctypes.c_ulong()
        u.GetWindowThreadProcessId(ctypes.c_void_p(h), ctypes.byref(owner))
        if owner.value == pid and u.IsWindowVisible(ctypes.c_void_p(h)):
            found.append(h)
        return True

    u.EnumWindows(each, None)
    for h in found:
        r = (ctypes.c_long * 4)()
        u.GetClientRect(ctypes.c_void_p(h), ctypes.byref(r))
        w, t = r[2], r[3]
        if w < 300 or t < 200:
            continue
        dc = ctypes.c_void_p(u.GetDC(ctypes.c_void_p(h)))
        mem = ctypes.c_void_p(g.CreateCompatibleDC(dc))
        bmp = ctypes.c_void_p(g.CreateCompatibleBitmap(dc, w, t))
        g.SelectObject(mem, bmp)
        done = u.PrintWindow(ctypes.c_void_p(h), mem, 3)  # client area, including what the graphics card drew
        head = (ctypes.c_char * 40).from_buffer_copy(b"".join(x.to_bytes(n, "little", signed=True) for x, n in
                                                     ((40, 4), (w, 4), (-t, 4), (1, 2), (32, 2), (0, 4), (0, 4), (0, 4), (0, 4), (0, 4), (0, 4))))
        data = ctypes.create_string_buffer(w * t * 4)
        g.GetDIBits(mem, bmp, 0, t, data, ctypes.byref(head), 0)
        g.DeleteObject(bmp)
        g.DeleteDC(mem)
        u.ReleaseDC(ctypes.c_void_p(h), dc)
        if done:
            Image.frombuffer("RGB", (w, t), data, "raw", "BGRX", 0, 1).save(path)
            return True
    return False


def text(path):
    return open(path, encoding="utf-8", errors="replace").read() if os.path.exists(path) else ""


def say(server, log, line, wait=3):
    """Types into the server console and returns what the log gained."""
    before = len(text(log))
    server.stdin.write(line + "\n")
    server.stdin.flush()
    time.sleep(wait)
    return text(log)[before:]


def play(launch):
    slog, clog = os.path.join(ROOT, "run", "package", "joined.log"), os.path.join(ROOT, "run", "package", "client.log")
    for old in (slog, clog):
        if os.path.exists(old):
            os.remove(old)
    checks = []
    server = srv.start(slog)
    client = None
    try:
        up = play_test.wait_for(slog, ["Done (", "The server was not started"], 180, server) == "Done ("
        checks.append((up, "the packaged server came up"))
        if not up:
            return checks
        began = time.time()
        client = subprocess.Popen(launch, cwd=GAME, stdin=subprocess.DEVNULL, stdout=open(clog, "w"), stderr=subprocess.STDOUT)
        joined = play_test.wait_for(slog, [f"{NAME} joined the game"], 240, client) is not None
        checks.append((joined, f"the installed client joined {time.time() - began:.0f} s after its start" if joined
                       else "the installed client did not join" + (f", it ended with code {client.poll()}" if client.poll() is not None else "")))
        if joined:
            voice = play_test.wait_for(slog, [f"Player {NAME} ("], 30, client) and "successfully connected to voice chat" in text(slog)
            checks.append((bool(voice), "it connected to voice chat"))
            print(say(server, slog, "lasttrain start", 15), end="")
            status = say(server, slog, "lasttrain status")
            problems = say(server, slog, "lasttrain debug problems")
            print(status + problems, end="")
            running = "command.lasttrain" not in status and status.strip() != "" and "Unknown or incomplete" not in status
            checks.append((running, "the console started the adventure and reports its state"))
            time.sleep(10)
            shot = os.path.join(ROOT, "run", "package", "joined.png")
            print("picture:", shot if picture(client.pid, shot) else "none could be taken")
            checks.append((client.poll() is None and f"{NAME} left the game" not in text(slog), "the client was still in the game 30 s later"))
        server.stdin.write("stop\n")
        server.stdin.flush()
        try:
            code = server.wait(60)
        except subprocess.TimeoutExpired:
            code = "none, it did not stop within 60 s"
        checks.append((code == 0, f"the server stopped, exit code {code}"))
    finally:
        if client is not None and client.poll() is None:
            client.kill()
        if server.poll() is None:
            if os.name == "nt":
                subprocess.run(["taskkill", "/T", "/F", "/PID", str(server.pid)], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
            else:
                server.kill()
    for name, log in (("server", slog), ("client", clog)):
        bad = [x for x in text(log).splitlines() if srv.FAILS.search(x)]
        checks.append((not bad, f"no errors in the {name}'s log" if not bad else f"{name}: {len(bad)} error lines, first: {bad[0][:260]}"))
    return checks


def main():
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")  # the server's lines hold characters a Windows console does not know
    packs = glob.glob(os.path.join(srv.DIST, "*.mrpack"))
    if len(packs) != 1:
        sys.exit("run tools/package/build.py first")
    ready = srv.unpack({"online-mode": "false"})
    if ready.returncode:
        sys.exit("the server package could not be set up:\n" + ready.stdout + ready.stderr)
    needs = install_pack(packs[0])
    loader, base, libraries = install_loader(needs["neoforge"])
    print("client pack installed:", ", ".join(sorted(os.listdir(os.path.join(GAME, "mods")))), flush=True)
    open(os.path.join(GAME, "options.txt"), "w").write(play_test.OPTIONS)
    launch = command(loader, base, libraries, f"127.0.0.1:{srv.PORT}")
    if "--install-only" in sys.argv:
        return 0
    # LASTTRAIN_BESIDE: beside a big test, when the lead allows it and memory is enough. It has its own folder and port, but both get slower.
    beside = os.environ.get("LASTTRAIN_BESIDE")
    if beside and play_test.free_gb() < 7:
        sys.exit(f"only {play_test.free_gb():.1f} GB of memory are free, too little for a server and a client beside another test")
    with contextlib.nullcontext() if beside else play_test.GameSlot(clients=1, name="package"):  # the same name as check_server, which uses the same folder
        return srv.tell(play(launch))


if __name__ == "__main__":
    sys.exit(main())
