"""Where the server thread spends its time, from a recording made with --profile.   python tools/qa/hotspots.py run/test/crew_yard [from_s to_s]

Seconds count from the first line of crew.jsonl, as in summary.md. Writes hotspots.md.
"""
import collections
import datetime
import json
import os
import re
import subprocess
import sys

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
import play_test  # noqa: E402

JFR = os.path.join(os.path.dirname(play_test.JAVA), "jfr")


def samples(path):
    out = subprocess.run([JFR, "print", "--events", "jdk.ExecutionSample,jdk.NativeMethodSample", "--stack-depth", "40", path], capture_output=True, text=True,
                         encoding="utf-8", errors="replace").stdout
    for block in out.split("\n\n"):
        if "Server thread" not in block:
            continue
        t = re.search(r"startTime = (\d+):(\d+):([\d.]+)", block)
        frames = re.findall(r"^\s+([\w.$]+\([^)]*\))\s+line: (\d+)", block, re.M)
        if t and frames:
            yield int(t[1]) * 3600 + int(t[2]) * 60 + float(t[3]), [f"{f.split('(')[0]}:{n}" for f, n in frames]


def write(base, lo=0.0, hi=1e9):
    first = json.loads(open(f"{base}/server/crew.jsonl", encoding="utf-8").readline())["ms"] / 1000
    d = datetime.datetime.fromtimestamp(first)
    zero = d.hour * 3600 + d.minute * 60 + d.second + d.microsecond / 1e6
    top, ours, chains, n = collections.Counter(), collections.Counter(), collections.Counter(), 0
    for t, frames in samples(f"{base}/server1.jfr"):
        if not lo <= t - zero <= hi:
            continue
        n += 1
        top[frames[0]] += 1
        mine = [f for f in frames if f.startswith("com.thelasttrain")]
        for f in {m.rsplit(":", 1)[0] for m in mine}:
            ours[f] += 1
        chains[" < ".join(f.split(".", 2)[-1] for f in frames[:7])] += 1
    lines = [f"# Server thread, {n} samples" + ("" if hi > 1e8 else f" from {lo:.0f} to {hi:.0f} s"), "", "## Our methods (including what they call)", ""]
    lines += [f"- {100 * c / max(n, 1):.0f}% {f}" for f, c in ours.most_common(15)]
    lines += ["", "## Where it was", ""] + [f"- {100 * c / max(n, 1):.0f}% {f}" for f, c in top.most_common(12)]
    lines += ["", "## Most frequent stacks", ""] + [f"- {100 * c / max(n, 1):.0f}% {f}" for f, c in chains.most_common(6)]
    text = "\n".join(lines) + "\n"
    open(f"{base}/hotspots.md", "w", encoding="utf-8").write(text)
    return text


if __name__ == "__main__":
    print(write(sys.argv[1].rstrip("/\\"), *map(float, sys.argv[2:4])))
