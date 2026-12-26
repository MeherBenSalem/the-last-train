"""Builds every release file from the current tree into dist/.

    python tools/package/build.py [--world FOLDER] [--skip-gradle]

dist/ then holds the mod, the client packs (CurseForge zip and Modrinth .mrpack, which Prism Launcher imports), the server package, the
world and SHA256SUMS.txt. The same input always gives the same bytes: entries are sorted and carry a fixed date.

A file that cannot be made correctly is not made. The reason is printed and the exit code is 1.
"""
import argparse
import glob
import hashlib
import io
import json
import os
import shutil
import subprocess
import sys
import urllib.request
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
DIST = os.path.join(ROOT, "dist")
CACHE = os.path.join(ROOT, "build", "package-cache")
JAVA_HOME = os.environ.get("JAVA_HOME", "C:/Program Files/Java/jdk-21" if os.name == "nt" else "")
DATE = (2026, 1, 1, 0, 0, 0)
TEXT = (".txt", ".json", ".properties", ".sh", ".md", ".html", ".toml", ".cfg")
# World files that belong to the machine that made it, or to the players who tested it.
WORLD_SKIP = ("session.lock", "playerdata", "stats", "advancements", "level.dat_old", "logs", "crash-reports")


def props():
    out = {}
    for line in open(os.path.join(ROOT, "gradle.properties"), encoding="utf-8"):
        if "=" in line and not line.startswith("#"):
            k, v = line.strip().split("=", 1)
            out[k] = v
    return out


class Pack:
    """A zip whose bytes depend on nothing but its content."""

    def __init__(self):
        self.files = {}

    def add(self, name, data, executable=False):
        if isinstance(data, str):
            data = data.encode("utf-8")
        self.files[name] = (data, executable)

    def tree(self, folder, prefix="", skip=()):
        for base, dirs, names in os.walk(folder):
            dirs[:] = sorted(d for d in dirs if d not in skip)
            for n in sorted(names):
                if n not in skip:
                    path = os.path.join(base, n)
                    self.add(prefix + os.path.relpath(path, folder).replace(os.sep, "/"), open(path, "rb").read())

    def write(self, path):
        with zipfile.ZipFile(path, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as z:
            for name in sorted(self.files):
                data, executable = self.files[name]
                info = zipfile.ZipInfo(name, DATE)
                info.compress_type = zipfile.ZIP_DEFLATED
                info.create_system = 3
                info.external_attr = (0o755 if executable else 0o644) << 16
                z.writestr(info, data)
        print(f"  {os.path.relpath(path, ROOT)}  {os.path.getsize(path) / 1e6:.1f} MB")


def fetch(mod):
    """A dependency we are allowed to ship, checked against the recorded checksum."""
    os.makedirs(CACHE, exist_ok=True)
    path = os.path.join(CACHE, mod["file"])
    if not os.path.exists(path):
        with urllib.request.urlopen(mod["url"], timeout=60) as r:
            open(path, "wb").write(r.read())
    data = open(path, "rb").read()
    if hashlib.sha512(data).hexdigest() != mod["sha512"]:
        os.remove(path)
        sys.exit(f"{mod['file']} does not match its recorded checksum")
    return data


def text(name, **values):
    s = open(os.path.join(HERE, name), encoding="utf-8").read()
    for k, v in values.items():
        s = s.replace(f"@{k}@", v)
    return s


def licences(mods, shipped):
    lines = ["The Last Train uses these mods by other authors.", ""]
    for m in mods:
        how = "included in this package under its licence" if m["name"] in shipped else "not included; downloaded from its official page"
        lines.append(f"- {m['name']} {m['version']}, {m['licence']}: {how}.")
    return "\n".join(lines) + "\n"


def mod_jar(p, skip):
    if not skip:
        gradle = os.path.join(ROOT, "gradlew.bat" if os.name == "nt" else "gradlew")
        env = dict(os.environ, JAVA_HOME=JAVA_HOME)
        if subprocess.run([gradle, "--offline", "jar", "--console=plain", "-q"], cwd=ROOT, env=env).returncode:
            sys.exit("the mod does not build")
    path = os.path.join(ROOT, "build", "libs", f"{p['mod_id']}-{p['mod_version']}.jar")
    if not os.path.exists(path):
        sys.exit(f"{path} is missing")
    # Gradle stamps entries with the time of the build; packing them again makes the jar repeatable.
    jar = Pack()
    with zipfile.ZipFile(path) as z:
        for n in z.namelist():
            if not n.endswith("/"):
                jar.add(n, z.read(n))
    return jar


def setup_jar():
    out = os.path.join(CACHE, "setup")
    shutil.rmtree(out, ignore_errors=True)
    os.makedirs(out)
    javac = os.path.join(JAVA_HOME, "bin", "javac")
    if subprocess.run([javac, "--release", "17", "-d", out, os.path.join(HERE, "server", "Setup.java")]).returncode:
        sys.exit("Setup.java does not compile")
    jar = Pack()
    jar.add("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\r\nMain-Class: Setup\r\n\r\n")
    jar.tree(out)
    data = io.BytesIO()
    with zipfile.ZipFile(data, "w", zipfile.ZIP_DEFLATED) as z:
        for n in sorted(jar.files, key=lambda n: (not n.startswith("META-INF"), n)):
            info = zipfile.ZipInfo(n, DATE)
            info.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(info, jar.files[n][0])
    return data.getvalue()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--world", help="the finished world save")
    ap.add_argument("--skip-gradle", action="store_true", help="use the jar that is already in build/libs")
    a = ap.parse_args()
    p = props()
    deps = json.load(open(os.path.join(HERE, "dependencies.json"), encoding="utf-8"))
    mods = deps["mods"]
    neo = deps["neoforge"]
    if neo["version"] != p["neo_version"]:
        sys.exit("dependencies.json and gradle.properties name different NeoForge versions")
    version, mc = p["mod_version"], p["minecraft_version"]
    missing = []
    shutil.rmtree(DIST, ignore_errors=True)
    os.makedirs(DIST)
    print("dist:")
    jar_name = f"{p['mod_id']}-{version}.jar"
    jar_path = os.path.join(DIST, jar_name)
    mod_jar(p, a.skip_gradle).write(jar_path)
    jar = open(jar_path, "rb").read()
    shipped = {m["name"] for m in mods if m["bundle"]}
    gecko = {f"mods/{m['file']}": fetch(m) for m in mods if m["bundle"]}

    # CurseForge: other mods are named by project and file, as its rules ask. Our own jar travels in overrides until it has a project.
    unknown = [m for m in mods if not m["curseforge"]["file"]]
    if unknown:
        missing.append("CurseForge pack: the file ids of " + " and ".join(f"{m['name']} {m['version']}" for m in unknown)
                       + " are not in dependencies.json. " + " ".join(m["curseforge"]["page"] for m in unknown))
    else:
        cf = Pack()
        cf.add("manifest.json", json.dumps({
            "minecraft": {"version": mc, "modLoaders": [{"id": f"neoforge-{neo['version']}", "primary": True}], "recommendedRam": 6144},
            "manifestType": "minecraftModpack", "manifestVersion": 1, "name": p["mod_name"], "version": version, "author": "", "overrides": "overrides",
            "files": [{"projectID": m["curseforge"]["project"], "fileID": m["curseforge"]["file"], "required": m["client"] == "required"} for m in mods]}, indent=2))
        cf.add("modlist.html", "<ul>\n" + "".join(f"<li>{m['name']} {m['version']} ({m['licence']})</li>\n" for m in mods) + "</ul>\n")
        cf.add(f"overrides/mods/{jar_name}", jar)
        cf.add("overrides/THIRD_PARTY.txt", licences(mods, set()))
        cf.tree(os.path.join(HERE, "client"), "overrides/")
        cf.write(os.path.join(DIST, f"the-last-train-{version}-curseforge.zip"))

    # Modrinth format, also for Prism Launcher. Only cdn.modrinth.com and a few code hosts may appear as downloads in it.
    mr = Pack()
    listed = [m for m in mods if not m["bundle"]]
    mr.add("modrinth.index.json", json.dumps({
        "formatVersion": 1, "game": "minecraft", "versionId": version, "name": p["mod_name"],
        "summary": "A cinematic train journey for four players",
        "files": [{"path": f"mods/{m['file']}", "hashes": {"sha1": m["sha1"], "sha512": m["sha512"]},
                   "env": {"client": m["client"], "server": "required" if m["server"] else "unsupported"},
                   "downloads": [m["url"]], "fileSize": m["size"]} for m in listed],
        "dependencies": {"minecraft": mc, "neoforge": neo["version"]}}, indent=2))
    mr.add(f"overrides/mods/{jar_name}", jar)
    for name, data in gecko.items():
        mr.add(f"overrides/{name}", data)
    mr.add("overrides/THIRD_PARTY.txt", licences(mods, shipped))
    mr.tree(os.path.join(HERE, "client"), "client-overrides/")
    mr.write(os.path.join(DIST, f"the-last-train-{version}.mrpack"))

    # Server
    sv = Pack()
    sv.add(f"mods/{jar_name}", jar)
    for name, data in gecko.items():
        sv.add(name, data)
    fetched = [m for m in mods if m["server"] and not m["bundle"]]
    lines = ["# sha512, path, address. Read by setup.jar on the first start."]
    lines += [f"{m['sha512']} mods/{m['file']} {m['url']}" for m in fetched]
    lines += [f"{neo['sha512']} setup/neoforge-{neo['version']}-installer.jar {neo['installer']}"]
    sv.add("setup/setup.txt", "\n".join(lines) + "\n")
    sv.add("setup/setup.jar", setup_jar())
    sv.add("start.bat", text("server/start.bat", NEOFORGE=neo["version"]).replace("\r\n", "\n").replace("\n", "\r\n"))
    sv.add("start.sh", text("server/start.sh", NEOFORGE=neo["version"]).replace("\r\n", "\n"), executable=True)
    sv.add("user_jvm_args.txt", text("server/user_jvm_args.txt"))
    sv.add("server.properties", text("server/server.properties"))
    sv.add("THIRD_PARTY.txt", licences([m for m in mods if m["server"]], shipped))
    for guide in sorted(glob.glob(os.path.join(ROOT, "docs", "guides", "*.md"))):
        sv.add("guides/" + os.path.basename(guide), open(guide, "rb").read())
    if a.world:
        if not os.path.exists(os.path.join(a.world, "level.dat")):
            sys.exit(f"{a.world} is not a world: it has no level.dat")
        made = os.path.join(os.path.dirname(os.path.abspath(a.world)), "anchors.json")
        with zipfile.ZipFile(jar_path) as z:
            if os.path.exists(made) and json.load(open(made, encoding="utf-8")) != json.loads(z.read("lasttrain/anchors.json")):
                missing.append("Mod and world: they name different places (lasttrain/anchors.json). Build the world with --export, then the mod")
        sv.tree(a.world, "world/", WORLD_SKIP)
        world = Pack()
        world.tree(a.world, "The Last Train/", WORLD_SKIP)
        world.write(os.path.join(DIST, f"the-last-train-{version}-world.zip"))
    else:
        missing.append("World: none was given with --world, so the server package would create an ordinary Minecraft world without the adventure")
    sv.write(os.path.join(DIST, f"the-last-train-{version}-server.zip"))

    names = sorted(os.listdir(DIST))
    with open(os.path.join(DIST, "SHA256SUMS.txt"), "w", encoding="utf-8", newline="\n") as f:
        for n in names:
            f.write(f"{hashlib.sha256(open(os.path.join(DIST, n), 'rb').read()).hexdigest()}  {n}\n")
    for m in missing:
        print("NOT COMPLETE:", m)
    return 1 if missing else 0


if __name__ == "__main__":
    sys.exit(main())
