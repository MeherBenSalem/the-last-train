"""Plays the adventure with four automated clients and reports what happened.

    python tools/play_test.py crew yard                 the bots' own test course, about two minutes
    python tools/play_test.py crew chapter1             one of tools/qa/crew/*.json
    python tools/play_test.py crew full --latency 80

Everything is kept under run/test/crew_<name>/: the session file as it was used, the logs, pictures, measurements and summary.md.
The server is the only process that is ever killed on purpose, when the session file asks for a crash, and it is started again at once.
"""
import argparse
import json
import os
import shutil
import subprocess
import sys
import time

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.dirname(HERE))
sys.path.insert(0, HERE)
import play_test  # noqa: E402
import perf  # noqa: E402
import report  # noqa: E402


def load(name):
    path = name if name.endswith(".json") else os.path.join(HERE, "crew", name + ".json")
    session = json.load(open(path, encoding="utf-8"))
    session.setdefault("name", os.path.splitext(os.path.basename(path))[0])
    plan = {}
    for part in session.pop("plans", []):
        plan.update(json.load(open(os.path.join(HERE, "crew", part), encoding="utf-8")))
    plan.update(session.get("plan", {}))
    session["plan"] = plan
    return session


def text(path):
    return open(path, encoding="utf-8", errors="replace").read() if os.path.exists(path) else ""


def main(argv):
    ap = argparse.ArgumentParser(prog="play_test.py crew")
    ap.add_argument("session")
    ap.add_argument("--port", type=int, default=25598)
    ap.add_argument("--latency", type=int, default=0, help="extra round-trip milliseconds, with jitter")
    ap.add_argument("--rate", type=int, help="ticks per second; above 20 shortens waiting, but such a run is no performance measurement")
    ap.add_argument("--world", help="world folder to copy in")
    ap.add_argument("--jvm", action="append", default=[])
    ap.add_argument("--profile", action="store_true", help="record where the server spends its time, see tools/qa/hotspots.py")
    a = ap.parse_args(argv)
    session = load(a.session)
    if a.rate:
        session["rate"] = a.rate
    world = a.world or session.get("world")
    if world and not os.path.exists(os.path.join(play_test.ROOT, world, "level.dat")):
        sys.exit(f"There is no world in {os.path.join(play_test.ROOT, world)}. Build it with python tools/mapkit/build_world.py, or name one with --world")
    with play_test.Frozen() as build:
        if world:
            same_places(os.path.join(play_test.ROOT, world), build)
        with play_test.GameSlot():
            return run(a, session, build)


def same_places(world, build):
    """The mod and the world must agree on where everything is. mapkit writes the places of a world beside it."""
    for name, inside in (("anchors.json", "lasttrain/anchors.json"), ("scenery.json", "lasttrain/route/scenery.json")):
        made = os.path.join(os.path.dirname(os.path.abspath(world)), name)
        if os.path.exists(made):
            used = f"{build}/resources/main/{inside}"
            if text(made) != text(used):
                print(f"{name} of the world differs from the one in the mod; this session uses the world's", flush=True)
                os.makedirs(os.path.dirname(used), exist_ok=True)
                shutil.copyfile(made, used)


def run(a, session, build):
    base = f"{play_test.ROOT}/run/test/crew_{session['name']}"
    server_dir = f"{base}/server"
    if os.path.isdir(base):
        shutil.rmtree(base)
    os.makedirs(server_dir)
    world = a.world or session.get("world")
    if world:
        shutil.copytree(os.path.join(play_test.ROOT, world), f"{server_dir}/world")
    open(f"{server_dir}/eula.txt", "w").write("eula=true\n")
    # On the real map as in the server package; the yard is played with vanilla tools.
    open(f"{server_dir}/server.properties", "w").write(play_test.PROPS.format(port=a.port) + ("gamemode=adventure\n" if world else ""))
    used = f"{base}/session.json"
    json.dump(session, open(used, "w", encoding="utf-8"), indent=1)
    crew = f"-Dlasttrain.crew={used}"
    players = session.get("players", 4)
    port = a.port + 1 if a.latency else a.port
    clients = []
    helpers = []
    server = None
    starts = 0
    began = time.time()

    def start_server(next_chapter=0):
        flags = ["-Dlasttrain.scenario=crew", f"-Dlasttrain.players={players}", crew, *a.jvm]
        if starts:
            flags.append("-Dlasttrain.resumed=true")
        if next_chapter:
            flags.append(f"-Dlasttrain.next={next_chapter}")
        if a.profile:
            flags.append(f"-XX:StartFlightRecording=filename={base}/server{starts + 1}.jfr,settings=profile,dumponexit=true")
        return subprocess.Popen(play_test.command("server", flags, ["--nogui"], 2560, build), cwd=server_dir, stdin=subprocess.DEVNULL,
                                stdout=open(f"{base}/server{starts + 1}.out", "w"), stderr=subprocess.STDOUT)

    def add_mods(folder, names):
        """Other people's mods for this session, from run/deps. They are not part of the project, see docs/guides/installation.md."""
        os.makedirs(f"{folder}/mods", exist_ok=True)
        for n in names:
            shutil.copy(f"{play_test.ROOT}/run/deps/{n}.jar", f"{folder}/mods/")

    verdict = "the harness stopped early"
    add_mods(server_dir, session.get("server_mods", []))
    try:
        server = start_server()
        if a.latency:
            helpers.append(subprocess.Popen([sys.executable, f"{play_test.ROOT}/tools/lag_proxy.py", str(port), str(a.port), str(a.latency)]))

        def start_client(i, again=0):
            flags = [f"-Dlasttrain.crewbot={i}", f"-Dlasttrain.address=127.0.0.1:{port}", crew, *a.jvm]
            args = ["--username", f"Bot{i}", "--width", "854", "--height", "480", "--quickPlayMultiplayer", f"127.0.0.1:{port}"]
            return subprocess.Popen(play_test.command("client", flags, args, 1800, build), cwd=f"{base}/client{i}", stdin=subprocess.DEVNULL,
                                    stdout=open(f"{base}/client{i}{f'_{again}' if again else ''}.out", "w"), stderr=subprocess.STDOUT)

        def note(ev, **more):
            with open(f"{server_dir}/crew.jsonl", "a", encoding="utf-8") as f:
                f.write(json.dumps({"ms": int(time.time() * 1000), "ev": ev, **more}) + "\n")

        def chapter():
            begun = [e["chapter"] for e in report.events(base) if e["ev"] == "chapter_started"]
            return begun[-1] if begun else 0

        for i in range(1, players + 1):
            d = f"{base}/client{i}"
            os.makedirs(d)
            open(f"{d}/options.txt", "w").write(play_test.OPTIONS)
            add_mods(d, session.get("client_mods", {}).get(str(i), []))
            clients.append(start_client(i))
        limit = began + session.get("limit_s", 5400) + 240
        kills = 0
        crashes = 0
        gone = {}
        while True:
            time.sleep(0.5)
            out = text(f"{base}/server{starts + 1}.out")
            if "SCENARIO finished" in out:
                verdict = None
                break
            if "SCENARIO failed" in out:
                verdict = out.split("SCENARIO failed", 1)[1].splitlines()[0].strip(": ")
                break
            if text(f"{server_dir}/crew.jsonl").count('"ev":"kill_me"') > kills:
                kills += 1
                server.kill()
                server.wait()
                print(f"killed the server on purpose after {time.time() - began:.0f}s and started it again", flush=True)
                starts += 1
                server = start_server()
                continue
            again = session.get("restart_crashed") and crashes < 8
            if server.poll() is not None and again and 0 < chapter() < session["chapters"][-1]:
                crashes += 1
                c = chapter()
                note("crashed", who="server", chapter=c, code=server.returncode)
                print(f"the server crashed in chapter {c} after {time.time() - began:.0f}s; going on with chapter {c + 1}", flush=True)
                starts += 1
                server = start_server(c + 1)
                continue
            if server.poll() is not None:
                verdict = f"the server ended by itself with code {server.returncode}"
                break
            for i, c in enumerate(clients, 1):
                if c.poll() is not None and again and chapter() > 0:
                    crashes += 1
                    note("crashed", who=f"Bot{i}", chapter=chapter(), code=c.returncode)
                    print(f"the client of Bot{i} crashed in chapter {chapter()} after {time.time() - began:.0f}s; started again", flush=True)
                    clients[i - 1] = start_client(i, crashes)
                elif c.poll() is not None and i not in gone:
                    gone[i] = c.returncode
            if gone:
                verdict = "clients ended by themselves: " + ", ".join(f"Bot{i} with code {c}" for i, c in gone.items())
                break
            if time.time() > limit:
                verdict = "the harness ran out of time"
                break
        if server.poll() is None and "SCENARIO f" in text(f"{base}/server{starts + 1}.out"):
            try:
                server.wait(45)  # it saves the world and stops by itself; that has to work too
            except subprocess.TimeoutExpired:
                verdict = (verdict + "; " if verdict else "") + "the server did not shut down within 45 s"
    finally:
        for p in [*clients, *helpers, server]:
            if p is not None and p.poll() is None:
                p.kill()
                p.wait()
    summary, ok = report.write(base, session, verdict, time.time() - began, " ".join(sys.argv))
    print(summary)
    print(perf.write(base))
    if a.profile and os.path.exists(f"{base}/server1.jfr"):
        import hotspots
        print(hotspots.write(base))
    return 0 if ok else 1
