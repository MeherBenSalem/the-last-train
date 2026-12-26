"""Runs every example of docs/MAP.md and looks for public functions the guide does not name.

    python tools/mapkit/test_docs.py
"""
import inspect
import os
import re
import sys
import traceback

sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..")))
import mapkit  # noqa: E402
from mapkit import builder, check, terrain, zone  # noqa: E402
from mapkit.states import ROOT  # noqa: E402

text = open(f"{ROOT}/docs/MAP.md", encoding="utf-8").read()
blocks = [(m.group(1), text[:m.start()].count("\n") + 2, m.group(2)) for m in re.finditer(r"```python (ground|part)\n(.*?)```", text, re.S)]
names = {k: getattr(mapkit, k) for k in mapkit.__all__}
bad = 0


def run(line, code, **have):
    global bad
    try:
        exec(compile("\n" * (line - 1) + code, "docs/MAP.md", "exec"), {**names, **have})
        return True
    except Exception as e:
        bad += 1
        at = [f.lineno for f in traceback.extract_tb(e.__traceback__) if f.filename == "docs/MAP.md"]
        print(f"FAIL docs/MAP.md:{at[-1] if at else line}: {type(e).__name__}: {e}")
        return False


ground = [q for q in blocks if q[0] == "ground"]
for n, (_, line, code) in enumerate(q for q in blocks if q[0] == "part"):
    z = zone.Zone(f"docs{n}", 960, 1090)
    z.ground()(lambda t: [run(at, c, t=t) for _, at, c in ground])
    z.part(960, 1090)(lambda b, line=line, code=code: run(line, code, b=b))
    b = zone.make(z.name)
    r = check.run(b, only=("clearance", "floating"))
    errors = [q for q in r.lines if q[0] == "ERROR"]
    print(f"example at line {line}: {next(f for f in r.facts if 'built blocks' in f) if any('built' in f for f in r.facts) else ''}" + "".join(f"\n    {q[1]} {q[2]:.0f},{q[3]:.0f},{q[4]:.0f} {q[5]}" for q in errors))
    bad += any(q[1] == "clearance" for q in errors)
missing = []
for owner in (terrain.Ground, builder.Frame, builder.Builder):
    for k, v in inspect.getmembers(owner, callable):
        if not k.startswith("_") and v.__doc__ and not re.search(rf"\b{k}\b", text):
            missing.append(f"{owner.__name__}.{k}")
print("not in the guide:", ", ".join(sorted(set(missing))) or "nothing")
print(f"{len(blocks)} examples, {bad} faults")
sys.exit(bool(bad))
