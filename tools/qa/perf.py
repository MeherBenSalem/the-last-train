"""Summarises the measurements of a session into perf.md.   python tools/qa/perf.py run/test/crew_yard

Server: tick time from perf_server.csv. Clients: frame time from perf_client.csv. Network: bytes on the socket after compression.
The first 20 seconds are left out, because they measure loading. Four clients, a server and the harness share one machine here,
so frame times are worse than on a player's own computer; compare runs with each other, not with a target.
"""
import csv
import glob
import os
import sys

WARM_UP_MS = 20000


def rows(path):
    if not os.path.exists(path):
        return []
    out = []
    for r in csv.DictReader(open(path, encoding="utf-8")):
        try:
            out.append({k: (v if k == "player" else float(v)) for k, v in r.items()})
        except (TypeError, ValueError):
            pass  # the last line of a killed process
    first = out[0]["ms"] if out else 0
    return [r for r in out if r["ms"] - first > WARM_UP_MS]


def share(values, q):
    v = sorted(values)
    return v[min(len(v) - 1, int(len(v) * q))] if v else 0


def mean(values):
    values = list(values)
    return sum(values) / len(values) if values else 0


def held(r):
    """Memory still in use after collections, early and late. A steady rise means something is never let go."""
    v = [x["held_mb"] for x in r if x["held_mb"] > 0]
    if len(v) < 60:
        return "too short to judge"
    n = len(v) // 5
    return f"{mean(v[:n]):.0f} MB early, {mean(v[-n:]):.0f} MB late"


def write(base):
    lines = ["# Measurements", ""]
    s = rows(f"{base}/server/perf_server.csv")
    if s:
        lines += [f"**Server**, {len(s)} s measured at {s[-1]['rate']:.0f} ticks per second", "",
                  "| | |", "|---|---|",
                  f"| Tick time, mean | {mean(r['mspt_mean'] for r in s):.1f} ms |",
                  f"| Tick time, 95th percentile of the seconds' p95 | {share([r['mspt_p95'] for r in s], 0.95):.1f} ms |",
                  f"| Longest tick | {max(r['mspt_max'] for r in s):.0f} ms |",
                  f"| Ticks per second, lowest 5% | {share([r['tps'] for r in s], 0.05):.1f} |",
                  f"| Entities, most | {max(r['entities'] for r in s):.0f} |",
                  f"| Heap, highest | {max(r['heap_mb'] for r in s):.0f} MB |",
                  f"| Heap held after collections | {held(s)} |"]
        if "machine" in s[0]:
            busy = mean(r["machine"] for r in s)
            lines.append(f"| Whole computer busy, mean | {busy:.0f} %" + (", so slow ticks and frames may not be the game's fault |" if busy > 85 else " |"))
        lines.append("")
    clients = [(os.path.basename(os.path.dirname(p)), rows(p)) for p in sorted(glob.glob(f"{base}/client*/perf_client.csv"))]
    if any(r for _, r in clients):
        lines += ["| Client | Frames per second, mean | lowest 5% | Work per frame, mean | p95 | Longest frame | Heap, highest | Held |", "|---|---|---|---|---|---|---|---|"]
        for name, r in clients:
            if r:
                lines.append(f"| {name} | {mean(x['fps'] for x in r):.0f} | {share([x['fps'] for x in r], 0.05):.0f} | {mean(x['work_mean'] for x in r):.1f} ms "
                             f"| {share([x['work_p95'] for x in r], 0.95):.1f} ms | {max(x['frame_max'] for x in r):.0f} ms | {max(x['heap_mb'] for x in r):.0f} MB | {held(r)} |")
        lines.append("")
    n = rows(f"{base}/server/perf_net.csv")
    if n:
        lines += ["| Player | To the client, mean | busiest second | To the server, mean |", "|---|---|---|---|"]
        for who in sorted({r["player"] for r in n}):
            r = [x for x in n if x["player"] == who]
            down = [x["to_client_bytes"] / 1024 for x in r]
            lines.append(f"| {who} | {mean(down):.1f} KiB/s | {max(down):.0f} KiB/s | {mean(x['to_server_bytes'] for x in r) / 1024:.1f} KiB/s |")
        lines.append("")
    if len(lines) == 2:
        lines.append("Nothing was measured, or the session was shorter than the warm-up.")
    text = "\n".join(lines) + "\n"
    open(f"{base}/perf.md", "w", encoding="utf-8").write(text)
    return text


if __name__ == "__main__":
    print(write(sys.argv[1].rstrip("/\\")))
