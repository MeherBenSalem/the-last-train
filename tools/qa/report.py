"""Turns a crew session's logs into run/test/crew_<name>/summary.md.   python tools/qa/report.py run/test/crew_yard"""
import collections
import glob
import json
import os
import re
import sys
import time

# Lines every start of the unmodified game prints, which say nothing about the adventure.
HARMLESS = re.compile(r"OSHI|authlib|yggdrasil|realms|narrator|Failed to (fetch|retrieve) (user|profile)|usercache|Couldn't look up profile"
                      r"|Failed to verify authentication|InvalidCredentials|SSLHandshake|telemetry|Disconnected"
                      r"|No key layers in MapLike"  # the flat practice world is described by its defaults
                      r"|mixin/\]: Error loading class: (?!com/thelasttrain|net/minecraft)", re.I)  # other mods' support for mods that are not here


PLAN = {1: 2.4, 2: 3.9, 3: 4.7, 4: 5.1, 5: 4.0, 6: 1.4, 7: 4.0, 8: 6.0}  # minutes of a normal crew in missions' simulator, 25 December


def events(base):
    path = f"{base}/server/crew.jsonl"
    out = []
    if os.path.exists(path):
        for line in open(path, encoding="utf-8", errors="replace"):
            try:
                out.append(json.loads(line))
            except ValueError:
                pass  # a killed server may leave half a line
    return out


def errors(path, since=None, until=None):
    """Error lines and how often they appear; with times (seconds of the day), only those of that stretch."""
    found = collections.Counter()
    now = None
    for line in open(path, encoding="utf-8", errors="replace"):
        stamp = re.match(r"\[(\d\d):(\d\d):(\d\d)\]", line)
        if stamp:
            now = int(stamp[1]) * 3600 + int(stamp[2]) * 60 + int(stamp[3])
        if since is not None and (now is None or not since <= now < until):
            continue
        if re.search(r"/(ERROR|FATAL)\]|Exception\b|Refused train movement|moved wrongly|moved too quickly", line) and not HARMLESS.search(line) \
                and not re.match(r"\s+at ", line):
            found[re.sub(r"^\[[^\]]*\] (\[[^\]/]*/)?", "", line.strip())[:220]] += 1
    return found


def day(ms):
    t = time.localtime(ms / 1000)
    return t.tm_hour * 3600 + t.tm_min * 60 + t.tm_sec


def by_chapter(base, ev, rate):
    """One section for each start of a chapter: when, how long, how it ended, and the errors in every log during that time."""
    lines = ["## Chapter by chapter", ""]
    for i, e in enumerate(ev):
        if e["ev"] != "chapter_started":
            continue
        after = next((x for x in ev[i + 1:] if x["ev"] in ("chapter_started", "chapter_completed", "stuck", "crashed", "end")), ev[-1])
        how = {"chapter_completed": "completed", "stuck": f"**STUCK**: {after.get('why')}, open {after.get('open')}, train at {after.get('s')}",
               "crashed": f"**CRASH** of {after.get('who')}, code {after.get('code')}", "end": "session ended"}.get(after["ev"], "started again")
        clock = [time.strftime("%H:%M:%S", time.localtime(x["ms"] / 1000)) for x in (e, after)]
        lines.append(f"- **Chapter {e['chapter']}**: {clock[0]} to {clock[1]}, {(after['ms'] - e['ms']) / 60000 * rate / 20:.1f} minutes of the game, {how}")
        during = [x for x in ev if e["ms"] <= x["ms"] < after["ms"]]
        placed = [f"Bot{x['n']}: {x['why']}" for x in during if x["ev"] == "placed"]
        if placed:
            lines.append(f"  - placed by the server {len(placed)} times: " + "; ".join(sorted(set(placed))[:12]))
        for c in (x for x in ev[i:] if x["ev"] == "creatures_of_chapter" and x["chapter"] == e["chapter"]):
            lines.append("  - creatures: " + (", ".join(f"{k} {v}" for k, v in c["counts"].items()) or "none")
                         + f"; nearest {c.get('nearest')} blocks, {c.get('seconds_close')} s with one within 12 blocks of a player")
            break
        found = collections.Counter()
        for path in sorted(glob.glob(f"{base}/*.out")):
            for text, n in errors(path, day(e["ms"]), day(after["ms"]) + 1).items():
                found[f"{os.path.basename(path)[:-4].rstrip('1234_')}: {text}"] += n
        lines += [f"  - {n}x `{t}`" for t, n in found.most_common(12)]
    return lines + [""]


def lengths(ev, rate):
    """How long each chapter lasted, in minutes of the game: (chapter, minutes, whether it was played to its end)."""
    out = []
    for i, e in enumerate(ev):
        if e["ev"] == "chapter_started":
            after = next((x for x in ev[i + 1:] if x["ev"] in ("chapter_started", "chapter_completed", "stuck", "crashed", "end")), ev[-1])
            out.append((e["chapter"], (after["ms"] - e["ms"]) / 60000 * rate / 20, after["ev"] == "chapter_completed"))
    return out


def write(base, session, verdict, seconds, command):
    ev = events(base)
    start = ev[0]["ms"] if ev else 0
    at = lambda e: (e["ms"] - start) / 1000  # noqa: E731
    started = {}
    faults = [e for e in ev if e["ev"] in ("stuck", "crashed")]
    lines = [f"# Crew session `{session['name']}`: {'passed' if verdict is None and not faults else 'FAILED'}", ""]
    if faults:
        lines += [f"**{len(faults)} chapter(s) stuck or crashed**, see below.", ""]
    if verdict:
        lines += [f"**Reason:** {verdict}", ""]
    lines += [f"- Command: `{command}`", f"- Finished: {time.strftime('%Y-%m-%d %H:%M')}, {seconds:.0f} s including start-up", f"- Logs: `{base}`",
              f"- Tick rate: {session.get('rate', 20)} per second", ""]
    placed = [e for e in ev if e["ev"] == "placed"]
    if placed:
        lines += [f"**The test server had to place bots {len(placed)} times. These places were NOT reached on foot:**", ""]
        lines += [f"- {at(e):.0f} s, Bot{e['n']}: {e['why']}" + ("" if e["allowed"] else " (refused by the session)") for e in placed] + [""]
    else:
        lines += ["No bot had to be placed: everything was reached on foot.", ""]
    checks = [e for e in ev if e["ev"] == "check"]
    if checks:
        lines += ["| Check | Result | Detail |", "|---|---|---|"]
        lines += [f"| {e['name']} | {'pass' if e['ok'] else '**FAIL**'} | {e.get('detail') or str(e.get('seconds', '')) + ' s'} |" for e in checks] + [""]
    played = lengths(ev, session.get("rate", 20))
    if played:
        lines += ["| Chapter | Lasted | Simulator, normal crew | |", "|---|---|---|---|"]
        lines += [f"| {c} | {m:.1f} min | {PLAN.get(c, 0)} min | {'to its end' if whole else '**not to its end**'} |" for c, m, whole in played]
        if all(w for _, _, w in played):
            lines.append(f"| **All** | {sum(m for _, m, _ in played):.1f} min | {sum(PLAN.get(c, 0) for c, _, _ in played):.1f} min | |")
        lines += ["", "Automated players neither talk nor look around, so real crews take longer. A chapter that starts twice was repeated on purpose or restored.", ""]
        lines += by_chapter(base, ev, session.get("rate", 20))
    lines += ["| Objective | Started | Took |", "|---|---|---|"]
    for e in ev:
        if e["ev"] == "chapter_started":
            lines.append(f"| **Chapter {e['chapter']}** | {at(e):.0f} s | |")
        elif e["ev"] == "objective_started":
            started.setdefault(e["id"], at(e))
        elif e["ev"] == "objective_completed":
            s = started.pop(e["id"], None)
            lines.append(f"| {e['id']} | {'' if s is None else f'{s:.0f} s'} | {'' if s is None else f'{at(e) - s:.0f} s'} |")
    lines += [f"| {k} | {s:.0f} s | **not completed** |" for k, s in started.items()] + [""]
    count = collections.Counter(e["ev"] for e in ev)
    lines.append("Downed {downed}, revived {revived}, wiped {wiped}, joined {joined}, left {left}.".format_map(collections.defaultdict(int, count)))
    said = [e for e in ev if e["ev"] == "bot" and e["say"].get("what") not in ("job", None)]
    if said:
        lines += ["", "What the bots reported:", ""]
        lines += [f"- {at(e):.0f} s, Bot{e['n']} {e['say']['what']}: {e['say'].get('detail', '')}" for e in said[:120]]
    lines += ["", "## Errors in the logs", ""]
    where, times = collections.defaultdict(list), collections.Counter()
    for path in sorted(glob.glob(f"{base}/*.out")):
        for text, n in errors(path).items():
            where[text].append(os.path.basename(path)[:-4])
            times[text] += n
    lines += [f"- {times[t]}x in {', '.join(where[t])}: `{t}`" for t in sorted(where, key=lambda t: -times[t])[:40]] or ["None."]
    if len(where) > 40:
        lines.append(f"- and {len(where) - 40} other kinds")
    text = "\n".join(lines) + "\n"
    open(f"{base}/summary.md", "w", encoding="utf-8").write(text)
    return text, verdict is None and all(e["ok"] for e in checks) and not any(e["ev"] in ("stuck", "crashed") for e in ev)


if __name__ == "__main__":
    folder = sys.argv[1].rstrip("/\\")
    print(write(folder, json.load(open(f"{folder}/session.json", encoding="utf-8")), None, 0, "report only")[0])
