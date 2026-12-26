"""Checks the generated files: every block state has exactly one model, every model, parent and texture exists, elements stay in range."""
import itertools
import json
import os
import zipfile

import mapblocks as mb

A = f"{mb.ROOT}/src/main/resources/assets/lasttrain"
VANILLA = set()
JAR = f"{mb.ROOT}/build/moddev/artifacts/neoforge-21.1.268-client-extra-aka-minecraft-resources.jar"
if not os.path.exists(JAR):
    JAR = f"{mb.ROOT}/../../build/moddev/artifacts/neoforge-21.1.268-client-extra-aka-minecraft-resources.jar"
VANILLA = set(zipfile.ZipFile(JAR).namelist())


def path(ref, kind, ext):
    ns, p = ref.split(":") if ":" in ref else ("minecraft", ref)
    return ns, f"assets/{ns}/{kind}/{p}.{ext}"


def exists(ref, kind, ext):
    ns, p = path(ref, kind, ext)
    return p in VANILLA if ns == "minecraft" else os.path.exists(f"{mb.ROOT}/src/main/resources/{p}")


bad, seen = [], set()


def check_model(ref):
    if ref in seen:
        return
    seen.add(ref)
    if not exists(ref, "models", "json"):
        bad.append(f"missing model {ref}")
        return
    if not ref.startswith("lasttrain:"):
        return
    m = json.load(open(f"{A}/models/{ref.split(':')[1]}.json"))
    if "parent" in m:
        check_model(m["parent"]) if not m["parent"].startswith("minecraft:builtin") else None
    for k, t in m.get("textures", {}).items():
        if not t.startswith("#") and not exists(t, "textures", "png"):
            bad.append(f"{ref}: missing texture {t}")
    for e in m.get("elements", []):
        if any(not -16 <= v <= 32 for v in e["from"] + e["to"]) or any(a > b for a, b in zip(e["from"], e["to"])):
            bad.append(f"{ref}: element out of range {e['from']} {e['to']}")
        for f in e["faces"].values():
            t = f["texture"][1:]
            if t not in m.get("textures", {}) and "parent" not in m:
                bad.append(f"{ref}: texture #{t} is not defined")


def refs(v):
    for e in v if isinstance(v, list) else [v]:
        yield e["model"]


states = 0
for name in mb.BLOCKS:
    f = f"{A}/blockstates/{name}.json"
    if not os.path.exists(f):
        bad.append(f"no blockstate {name}")
        continue
    d = json.load(open(f))
    if "multipart" in d:
        for part in d["multipart"]:
            for r in refs(part["apply"]):
                check_model(r)
        continue
    keys = [dict(kv.split("=") for kv in k.split(",") if kv) for k in d["variants"]]
    p = {k: v for k, v in mb.properties(name).items() if k not in ("waterlogged", "powered")}
    used = {k for q in keys for k in q}
    if used - set(mb.properties(name)):
        bad.append(f"{name}: unknown properties {used - set(mb.properties(name))}")
        continue
    use = sorted(used)
    table = {tuple(q.get(u) for u in use) for q in keys}
    full = all(set(q) == used for q in keys)
    for combo in itertools.product(*[mb.properties(name)[u] for u in use]):
        states += 1
        if full:
            n = combo in table
        else:
            n = sum(all(q.get(u, c) == c for u, c in zip(use, combo)) for q in keys) == 1
        if not n:
            bad.append(f"{name}: no model for {dict(zip(use, combo))}")
    for v in d["variants"].values():
        for r in refs(v):
            check_model(r)
    check_model(f"lasttrain:item/block/{name}")
for w, _, names in os.walk(f"{A}/models/block/gate"):
    for n in names:
        check_model(f"lasttrain:block/gate/{n[:-5]}")
print(states, "states,", len(seen), "models checked,", len(bad), "problems")
print("\n".join(bad[:25]))
