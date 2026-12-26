"""Judges a platform run from the recordings of the server and every client. Exit code 0 only if every check passes."""
import csv
import re
import sys
from collections import defaultdict

import numpy as np

BASE = sys.argv[1] if len(sys.argv) > 1 else "run/test/platform"
ROLES = (sys.argv[2] if len(sys.argv) > 2 else "stand,walk,jump,roof").split(",")
results = []


def _dist(a, b):
    return float(np.linalg.norm(np.subtract(a, b)))


def check(name, ok, detail):
    results.append(ok)
    print(("PASS " if ok else "FAIL ") + name + ": " + detail)


server = defaultdict(list)
ticks = {}
for r in csv.DictReader(open(f"{BASE}/server/platform_server.csv")):
    server[r["player"]].append([float(r[k]) for k in ("tick", "carriage", "x", "y", "z", "speed")])
    ticks[int(r["tick"])] = (float(r["s"]), float(r["speed"]), float(r["mspt"]))
t = np.array(list(ticks.values()))
check("train ran", t[:, 0].max() - t[:, 0].min() > 400 and t[:, 1].max() > 15,
      f"{t[:, 0].max() - t[:, 0].min():.0f} blocks, top speed {t[:, 1].max():.1f} m/s")
check("server tick time", t[:, 2].max() < 50, f"worst rolling average {t[:, 2].max():.1f} ms of 50")

for i, role in enumerate(ROLES):
    who = f"Bot{i + 1}"
    sv = np.array(server[who])
    aboard = (sv[:, 1] >= 0).mean()
    check(f"{role} stayed aboard (server)", aboard > 0.995, f"{aboard * 100:.1f}% of {len(sv)} ticks, carriages {sorted(set(sv[:, 1].astype(int)))}")

moving_from = 0
views = {}
for i, role in enumerate(ROLES):
    frames = defaultdict(list)
    for r in csv.DictReader(open(f"{BASE}/client{i + 1}/platform_client.csv")):
        try:
            frames[r["who"]].append([float(r[k]) for k in ("ns", "s", "carriage", "x", "y", "z", "yaw")])
        except (TypeError, ValueError):
            pass  # last line cut off when the client was stopped
    views[i] = {k: np.array(v) for k, v in frames.items()}

for i, role in enumerate(ROLES):
    me = views[i].get(f"Bot{i + 1}")
    f = me[(me[:, 1] > 90) & (me[:, 2] >= 0)]
    dt = np.diff(f[:, 0]) / 1e9
    fps = 1 / np.median(dt)
    # Position along the whole train, so walking between carriages is continuous.
    along = f[:, 5] - f[:, 2] * 17
    swap = np.diff(f[:, 2]) != 0
    step = np.sqrt(np.diff(f[:, 3]) ** 2 + np.diff(f[:, 4]) ** 2 + np.diff(along) ** 2)
    if role == "stand":
        spread = np.ptp(f[:, 3:6], axis=0).max()
        check("standing player's own view is rock steady", spread < 0.01, f"moved {spread * 1000:.2f} mm in the carriage over {len(f)} frames ({fps:.0f} fps)")
        calm = f[f[:, 1] < 495][:, 6]  # from 500 on this player turns to fight
        check("view turns with the carriage", np.ptp(calm) < 0.05, f"yaw relative to carriage varied {np.ptp(calm):.4f} deg over {len(calm)} frames")
    else:
        step = np.where(dt > 0.5, 0, step)  # reconnect gap
        limit = 0.75 * np.maximum(dt, 0.016) / 0.05 + 0.08 + 0.3 * swap  # neighbouring frames differ on curves
        bad = int((step > limit).sum())
        dist = step[step <= limit].sum()
        check(f"{role} moves without jumps (own view)", bad == 0 and dist > 40, f"{dist:.0f} blocks walked, {bad} jumps, largest step {step.max():.3f}")
    for j, other in enumerate(ROLES):
        if j == i or f"Bot{j + 1}" not in views[i]:
            continue
        o = views[i][f"Bot{j + 1}"]
        o = o[(o[:, 1] > 90)]
        on = o[:, 2] >= 0
        o = o[on]
        odt = np.diff(o[:, 0]) / 1e9
        oa = o[:, 5] - o[:, 2] * 17
        ostep = np.sqrt(np.diff(o[:, 3]) ** 2 + np.diff(o[:, 4]) ** 2 + np.diff(oa) ** 2)
        if other == "stand":
            check(f"{role} sees the standing player steady", np.ptp(o[:, 3:6], axis=0).max() < 0.01, f"{np.ptp(o[:, 3:6], axis=0).max() * 1000:.2f} mm")
        else:
            ostep = np.where(odt > 0.5, 0, ostep)
            bad = int((ostep > 1.0 * np.maximum(odt, 0.016) / 0.05 + 0.1 + 0.3 * (np.diff(o[:, 2]) != 0)).sum())
            check(f"{role} sees {other} move smoothly", bad == 0 and on.mean() > 0.99, f"{bad} jumps, largest {ostep.max():.3f}, aboard {on.mean() * 100:.1f}%")

for i, role in enumerate(ROLES):
    me = views[i][f"Bot{i + 1}"]
    me = me[me[:, 2] >= 0]
    path = np.stack([me[:, 3], me[:, 4], me[:, 5] - me[:, 2] * 17], 1)
    sv = np.array(server[f"Bot{i + 1}"])
    sp = np.stack([sv[:, 2], sv[:, 3], sv[:, 4] - sv[:, 1] * 17], 1)[60:]
    worst = max(np.sqrt(((path - q) ** 2).sum(1)).min() for q in sp[::3])
    check(f"server and {role} agree on the position", worst < 0.2, f"largest gap {worst:.3f} blocks")

text = open(f"{BASE}/server.out", encoding="utf-8", errors="replace").read()
run = text.split("SCENARIO finished")[0]
rejoin = "jump" in ROLES
for phrase, allowed in (("Refused train movement", 0), ("moved wrongly", 0), ("moved too quickly", 0), ("lost connection", int(rejoin)), ("Exception", 0),
                        ("SCENARIO problem", 0)):
    n = run.count(phrase)
    check(f"'{phrase}' on the server", n == allowed, f"{n}, expected {allowed}")
m = re.search(r"SCENARIO creature health ([\d.]+) of ([\d.]+)", text)
check("melee hits landed on a creature aboard the moving train", bool(m) and float(m.group(1)) < float(m.group(2)), m.group(0) if m else "no report")
if rejoin:
    who = f"Bot{ROLES.index('jump') + 1}"
    n = run.count(f"{who} joined the game")
    sv = server[who]
    gap = [i for i in range(1, len(sv)) if sv[i][0] - sv[i - 1][0] > 5]
    back = len(gap) == 1 and sv[gap[0]][1] == sv[gap[0] - 1][1] and _dist(sv[gap[0]][2:5], sv[gap[0] - 1][2:5]) < 1.5
    check("player who dropped out came back to the same spot aboard", n == 2 and back, f"joined {n} times; before {sv[gap[0] - 1][:5] if gap else None}, after {sv[gap[0]][:5] if gap else None}")
print(f"\n{sum(results)}/{len(results)} checks passed")
sys.exit(0 if all(results) else 1)
