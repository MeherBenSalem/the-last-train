"""Builds the save of the adventure.

    python tools/mapkit/build_world.py                     the whole line; zones without a folder get plain hills
    python tools/mapkit/build_world.py ch3_ch4             only some zones (or showcase), for a quick look in the game
    python tools/mapkit/build_world.py --no-light          skips the server that checks the save and calculates light (the game then does it while loading)
    python tools/mapkit/build_world.py --export            also writes lasttrain/anchors.json and lasttrain/route/scenery.json

Writes run/map/world, run/map/anchors.json and run/map/scenery.json. Every zone is built in its own process, at most 4 at a time; at the borders
what one zone built on the ground of the other is merged in. Also runs the checks of check.py and prints their errors.
"""
import argparse
import collections
import json
import multiprocessing
import os
import sys
import time

if __package__ in (None, ""):
    sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..")))
    import mapkit.build_world
    sys.exit(mapkit.build_world.main())

import numpy as np

from . import anchors, terrain, track, world, zone
from .states import B, NAMES, PARSED, ROOT

NEAR = zone.MARGIN + 24  # chunks this close to a border are put together by the parent


def build(job):
    """One zone, in its own process. Chunks inside come back packed, those near a neighbour as raw blocks."""
    name, built, checks = job
    t0 = time.time()
    faults = []
    b = zone.make(name, missing=True, faults=faults)
    t1 = time.time()
    w, z = b.w, b.zone
    before = any(zone.load(n) and zone.load(n).s1 == z.s0 or zone.SPANS.get(n, (0, -1))[1] == z.s0 for n in built if n != name)
    after = any(zone.load(n) and zone.load(n).s0 == z.s1 or zone.SPANS.get(n, (-1, 0))[0] == z.s1 for n in built if n != name)
    s = w.s.reshape(w.n, 256)
    own = np.ones(s.shape, bool)
    if before: own &= s >= z.s0
    if after: own &= s < z.s1
    lo, hi = s.min(1), s.max(1)
    raw = np.zeros(w.n, bool)
    if before: raw |= lo < z.s0 + NEAR
    if after: raw |= hi >= z.s1 - NEAR
    lines, facts = [], []
    if checks:
        from . import check
        r = check.run(b)
        lines, facts = r.lines, r.facts
    lines = [("ERROR", "code", s, 0, 0, text) for _, s, text in faults] + lines
    rubble = anchors.resolve(b.anchors)["valley.rockslide_blocker"]["track_box"]
    cut = terrain.force_clear(b, z.s0, z.s1, [rubble[:4]])
    t3 = time.time()
    entities = w.entities_by_chunk()
    packed, loose = {}, {}
    for i in np.flatnonzero(own.any(1)):
        key = int(w.cx[i]), int(w.cz[i])
        if raw[i]:
            loose[key] = (own[i], w.vox[i << 16:(i + 1) << 16].copy(), w.biome[i].copy())
        else:
            packed[key] = w.chunk_bytes(i, entities.get(key))
    edits = {k: v for k, v in b.edits().items()} if before or after else {}
    near = {k: v for k, v in entities.items() if k in loose or k in edits}
    t2 = time.time()
    return dict(name=name, packed=packed, loose=loose, edits=edits, entities=near, names=list(NAMES), biomes=list(world.BIOMES), anchors=b.anchors, items=b.items, lines=lines, facts=facts, cut=cut,
                parts=len(z.parts), times=(t1 - t0, t2 - t3, t3 - t1))


def merge(results):
    """Packs the chunks near the borders: each column comes from its own zone, plus what a neighbour built over the border."""
    keys = sorted({k for r in results for k in r["loose"]})
    for r in results:
        r["map"] = np.array([B(n) for n in r["names"]], np.uint16)
        r["bio"] = np.array([world.biome_id(n) for n in r["biomes"]], np.uint8)
    out = {}
    for k in keys:
        have = [r for r in results if k in r["loose"]]
        vox, bio = have[0]["map"][have[0]["loose"][k][1]], have[0]["bio"][have[0]["loose"][k][2]]
        claimed = np.zeros(65536, bool)
        for r in have:
            own, v, _ = r["loose"][k]
            vox = np.where(np.tile(own, 256), r["map"][v], vox)
        for r in have:
            own = np.tile(r["loose"][k][0], 256)
            if k in r["edits"]:
                p = r["edits"][k][0]
                claimed[p[own[p]]] = True
        for r in results:
            if k in r["edits"]:
                p, v = r["edits"][k]
                mine = r["loose"][k][0][p & 255] if k in r["loose"] else np.zeros(len(p), bool)
                m = ~mine & ~claimed[p]
                vox[p[m]] = r["map"][v[m]]
        ents = {}
        for r in results:
            for e in r["entities"].get(k, []):
                name = PARSED[vox[e["y"] << 8 | (e["z"] & 15) << 4 | e["x"] & 15]][0].split(":")[1]
                kind = e["id"].split(":")[-1]
                if kind in name or kind == "skull" and name.endswith(("head", "skull")) or kind == "hanging_sign" and "sign" in name:
                    ents[e["x"], e["y"], e["z"]] = e
        out[k] = world.zlib.compress(world.chunk_nbt(*k, vox.reshape(16, 4096), bio, list(ents.values())), 4)
    return out


def main(args=None):
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("zones", nargs="*")
    ap.add_argument("-o", "--out", default=f"{ROOT}/run/map/world")
    ap.add_argument("--no-light", action="store_true")
    ap.add_argument("--no-check", action="store_true")
    ap.add_argument("--export", action="store_true")
    ap.add_argument("--workers", type=int, default=4)
    ap.add_argument("--spawn", help="s,side,dy of the spawn point (default: depot.spawn_room, or beside the track at the start of the first zone)")
    a = ap.parse_args(args)
    names = a.zones or list(zone.SPANS)
    t = time.time()
    for n in names:
        if n not in zone.SPANS and zone.load(n) is None:
            raise SystemExit(f"There is no zone '{n}'. Known: {', '.join(zone.SPANS)}")
    world.new_save(a.out)
    sys.modules["__main__"].__file__ = None  # the workers must not run the start script again
    with multiprocessing.get_context("spawn").Pool(min(4, a.workers, len(names))) as pool:
        results = []
        for r in pool.imap_unordered(build, [(n, names, not a.no_check) for n in names]):
            print(f"[{time.time() - t:5.1f}] {r['name']}: {'%d parts' % r['parts'] if r['parts'] else 'NO ZONE FOLDER OR NO PARTS, plain ground'}, {len(r['packed']) + len(r['loose'])} chunks, "
                  f"built {r['times'][0]:.1f} s, packed {r['times'][1]:.1f} s, checked {r['times'][2]:.1f} s" + (f", {r['cut']} blocks cut out of the way of the train" if r['cut'] else ""), flush=True)
            results.append(r)
    results.sort(key=lambda r: names.index(r["name"]))
    chunks = merge(results)
    for r in results:
        chunks.update(r["packed"])
    print(f"[{time.time() - t:5.1f}] borders merged", flush=True)
    world.write_regions(chunks, f"{a.out}/region")
    built = {k: v for r in results for k, v in r["anchors"].items()}
    full = anchors.resolve(built)
    if a.spawn:
        spawn = tuple(map(float, a.spawn.split(",")))
        yaw = float(track.yaw_at(spawn[0]))
    elif "ch1_ch2" in names:
        q = full["depot.spawn_room"]
        spawn, yaw = (q["s"], q["side"], q["dy"]), q.get("facing", 0.0)
    else:
        z = zone.load(names[0])
        s0 = z.s0 if z else zone.SPANS[names[0]][0]
        spawn, yaw = (s0 + 25, 3.0, 0.5), float(track.yaw_at(s0 + 25))
    world.write_level(a.out, track.point_at(*spawn), yaw)
    items = [i for r in results for i in r["items"]]
    os.makedirs(f"{ROOT}/run/map", exist_ok=True)
    places = [(f"{ROOT}/run/map/anchors.json", f"{ROOT}/run/map/scenery.json")]
    if a.export:
        places.append((f"{ROOT}/src/main/resources/lasttrain/anchors.json", f"{ROOT}/src/main/resources/lasttrain/route/scenery.json"))
    for x, y in places:
        anchors.export(full, x)
        json.dump(dict(items=items), open(y, "w"), indent=1)
    size = sum(os.path.getsize(f"{a.out}/region/{f}") for f in os.listdir(f"{a.out}/region")) / 1e6
    print(f"[{time.time() - t:5.1f}] saved {len(chunks)} chunks, {size:.0f} MB, {len(built)} anchors set by zones, {len(items)} living scenery items: {a.out}", flush=True)
    errors = 0
    for r in results:
        for level, what, s, side, dy, text in r["lines"]:
            if level == "ERROR":
                errors += 1
                if errors <= 40:
                    print(f"ERROR {what:9} {s:.0f},{side:.0f},{dy:.0f}  {text}")
    if not a.no_check:
        with open(f"{ROOT}/run/map/check.txt", "w", encoding="utf-8") as f:
            for r in results:
                f.write(f"== {r['name']}\n" + "".join(f"{level:5} {what:9} s {s:.0f}, side {side:.0f}, dy {dy:.0f}: {text}\n" for level, what, s, side, dy, text in sorted(r["lines"], key=lambda q: (q[0] != "ERROR", q[1], q[2]))))
        count = collections.Counter(q[0] for r in results for q in r["lines"])
        print(f"{count['ERROR']} errors, {count['WARN']} warnings; all of them: run/map/check.txt")
    if not a.no_light:
        from .server import bake
        problems = bake(a.out)
        print(f"[{time.time() - t:5.1f}] " + ("\n".join(problems[:40]) or "loaded in a dedicated server without problems, light stored"))
        errors += len(problems)
    return int(errors > 0)
