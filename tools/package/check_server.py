"""Proves the server package on a clean folder: unpacks it, runs its own start script twice, and stops it through the console.

    python tools/package/check_server.py            uses dist/the-last-train-*-server.zip

The first start downloads Voice Chat and installs NeoForge, as it does for a new owner. The second must start without any download.
Only for the test, the copy accepts the EULA and listens on 127.0.0.1 alone. The folder is run/package/server; it is made new each time.
"""
import glob
import os
import re
import shutil
import subprocess
import sys
import time
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.dirname(HERE))
import play_test  # noqa: E402

ROOT = play_test.ROOT
DIST = os.environ.get("LASTTRAIN_DIST") or os.path.join(ROOT, "dist")  # another folder of packages, for a build made elsewhere
FOLDER = os.path.join(ROOT, "run", "package", "server")
PORT = 25590
FAILS = re.compile(r"/(ERROR|FATAL)\]|Exception")


def replace(path, pairs):
    s = open(path, encoding="utf-8").read()
    for k, v in pairs.items():
        s = re.sub(rf"(?m)^{re.escape(k)}=.*$", "", s) + f"\n{k}={v}\n"
    open(path, "w", encoding="utf-8").write(s)


def start(log):
    env = dict(os.environ, LASTTRAIN_NO_PAUSE="1", JAVA_HOME=os.path.dirname(os.path.dirname(play_test.JAVA)))
    script = [os.path.join(FOLDER, "start.bat")] if os.name == "nt" else ["sh", os.path.join(FOLDER, "start.sh")]
    # Another folder as the working directory: the script has to find its own.
    return subprocess.Popen(script, cwd=ROOT, env=env, stdin=subprocess.PIPE, stdout=open(log, "w"), stderr=subprocess.STDOUT, text=True)


def session(name):
    log = os.path.join(ROOT, "run", "package", f"{name}.log")
    began = time.time()
    p = start(log)
    checks = []
    try:
        up = play_test.wait_for(log, ["Done (", "SETUP FAILED", "The server was not started"], 420, p) == "Done ("
        checks.append((up, f"{name}: the server came up after {time.time() - began:.0f} s"))
        if up:
            time.sleep(8)
            p.stdin.write("stop\n")
            p.stdin.flush()
            try:
                code = p.wait(60)
            except subprocess.TimeoutExpired:
                code = "none, it did not stop within 60 s"
            checks.append((code == 0, f"{name}: 'stop' ended it, exit code {code}"))
    finally:
        if p.poll() is None:  # ends the script and the server it started, nothing else
            if os.name == "nt":
                subprocess.run(["taskkill", "/T", "/F", "/PID", str(p.pid)], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
            else:
                p.kill()
    text = open(log, encoding="utf-8", errors="replace").read()
    bad = [line for line in text.splitlines() if FAILS.search(line)]
    checks.append((not bad, f"{name}: no errors in the log" if not bad else f"{name}: {len(bad)} error lines, first: {bad[0][:260]}"))
    return checks, text


def unpack(changes=None):
    """The package in a new folder, with its own first-start setup done. Needs no game slot; only running servers count."""
    zips = glob.glob(os.path.join(DIST, "the-last-train-*-server.zip"))
    if len(zips) != 1:
        sys.exit("run tools/package/build.py first")
    shutil.rmtree(FOLDER, ignore_errors=True)
    os.makedirs(FOLDER)
    with zipfile.ZipFile(zips[0]) as z:
        z.extractall(FOLDER)
    open(os.path.join(FOLDER, "eula.txt"), "w").write("eula=true\n")
    replace(os.path.join(FOLDER, "server.properties"), {"server-ip": "127.0.0.1", "server-port": PORT, **(changes or {})})
    os.makedirs(os.path.join(FOLDER, "config", "voicechat"))
    open(os.path.join(FOLDER, "config", "voicechat", "voicechat-server.properties"), "w").write(f"port={PORT + 1}\nbind_address=127.0.0.1\n")
    return subprocess.run([play_test.JAVA, "-jar", os.path.join("setup", "setup.jar"), "21.1.268"], cwd=FOLDER, capture_output=True, text=True, timeout=600)


def tell(checks):
    for ok, what in checks:
        print("PASS" if ok else "FAIL", what)
    good = all(ok for ok, _ in checks)
    print(f"{sum(ok for ok, _ in checks)}/{len(checks)} checks passed")
    return 0 if good else 1


def main():
    began = time.time()
    setup = unpack()
    print(setup.stdout + setup.stderr, end="")
    checks = [(setup.returncode == 0, f"setup from nothing took {time.time() - began:.0f} s, exit code {setup.returncode}")]
    if setup.returncode == 0:
        with play_test.GameSlot(clients=0, name="package"):
            first, text = session("first")
            second, again = session("second")
        checks += first + second
        checks.append(("lasttrain" in text and "voicechat" in text.lower(), "The Last Train and Simple Voice Chat were loaded"))
        checks.append(("Downloading" not in again, "the second start downloaded nothing"))
    return tell(checks)


if __name__ == "__main__":
    sys.exit(main())
