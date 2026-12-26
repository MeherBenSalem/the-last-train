"""Zones: named stretches with their own ground functions and parts. See docs/MAP.md."""
import importlib
import sys
import traceback

import numpy as np

from .track import LENGTH

SPANS = {"ch1_ch2": (0, 1170), "ch3_ch4": (1170, 2800), "ch5_ch6": (2800, 4600), "ch7": (4600, 6500), "ch8": (6500, 7700)}
ZONES = {}
MARGIN = 48


class Zone:
    def __init__(self, name, s0, s1, seed=1):
        self.name, self.s0, self.s1, self.seed = name, s0, s1, seed
        self.grounds, self.parts = [], []
        ZONES[name] = self

    def ground(self, s0=None, s1=None, blend=25):
        """Decorator for a function (t) that shapes the ground from s0 to s1. Functions overlap by `blend` blocks on each side and are mixed there."""
        def add(fn):
            self.grounds.append((fn, self.s0 if s0 is None else s0, self.s1 if s1 is None else s1, blend))
            return fn
        return add

    def part(self, s0, s1, order=0):
        """Decorator for a function (b) that builds something between s0 and s1. Parts run in the order they are written (or by `order`). A preview
        only runs the parts it needs, so a part must not count on another part that lies elsewhere."""
        def add(fn):
            self.parts.append((order, len(self.parts), fn, s0, s1))
            return fn
        return add


def load(name):
    """The zone, or None when its folder does not exist yet."""
    if name not in ZONES:
        try:
            importlib.import_module(f"mapkit.zones.{name}")
        except ModuleNotFoundError as e:
            if e.name not in (f"mapkit.zones.{name}", "mapkit.zones"):
                raise
            return None
    return ZONES.get(name)


def neighbours(name):
    """The zones whose ground meets this one."""
    if name not in SPANS:
        return []
    names = list(SPANS)
    i = names.index(name)
    return [n for n in names[max(0, i - 1):i + 2] if n != name]


def grounds(name, s0, s1):
    """All ground functions between s0 and s1, also those of the neighbouring zones, and the default for gaps."""
    out = []
    for n in [name, *neighbours(name)]:
        try:
            z = load(n)
        except Exception:
            if n == name:
                raise
            traceback.print_exc()
            print(f"NOTE: zone {n} does not load; its ground at the border is replaced by hills", file=sys.stderr)
            continue
        if z:
            out += [g for g in z.grounds if g[1] - g[3] < s1 and g[2] + g[3] > s0]
    from .terrain import default
    return sorted(out, key=lambda g: g[1]) + [(default, None, None, 0)]


def _where(e):
    """Kind of an exception and the last place in a zone's file that led to it."""
    at = [f"{f.filename.replace(chr(92), '/').split('zones/')[-1]}:{f.lineno}" for f in traceback.extract_tb(e.__traceback__) if "zones" in f.filename]
    return f"{type(e).__name__}: {e} at {at[-1] if at else 'an unknown place'}"


def make(name, s0=None, s1=None, parts=True, log=None, missing=False, faults=None):
    """Builds zone `name` (all of it, or from s0 to s1) and returns the Builder. missing: a zone without a folder becomes plain ground.
    faults: a list; parts that fail are noted there and skipped instead of stopping the build."""
    import time
    from . import terrain
    from .builder import Builder
    from .world import World
    try:
        zone = load(name)
    except Exception as e:
        if faults is None:
            raise
        faults.append((name, 0, f"the zone does not load: {_where(e)}"))
        ZONES.pop(name, None)
        zone = None
    if zone is None and missing and name in SPANS:
        zone = Zone(name, *SPANS[name])  # not started yet: plain ground
    if zone is None:
        raise SystemExit(f"There is no zone '{name}' in tools/mapkit/zones")
    whole = s0 is None and s1 is None
    s0, s1 = zone.s0 if s0 is None else s0, zone.s1 if s1 is None else s1
    run = [p for p in sorted(zone.parts, key=lambda p: p[:2]) if parts and p[3] < s1 and p[4] > s0]
    a, b = s0, s1
    for _, _, _, p0, p1 in run:
        if not whole and p1 - p0 <= 400:  # long parts work place by place and need no complete stretch
            a, b = min(a, p0), max(b, p1)
    t = time.time()
    first, last = whole and s0 <= 0, whole and s1 >= LENGTH
    w = World(a - (200 if first or a <= 0 else MARGIN), b + (200 if last or b >= LENGTH else MARGIN))
    terrain.build(w, grounds(name, a - MARGIN, b + MARGIN))
    if log:
        log(f"ground {time.time() - t:.1f} s, {w.n} chunks")
    build = Builder(w, zone)
    build.keep_ground()
    for _, _, fn, p0, p1 in run:
        t = time.time()
        build.start(fn.__name__, p0, p1)
        try:
            fn(build)
        except Exception as e:
            if faults is None:
                raise
            faults.append((fn.__name__, p0, f"part {fn.__name__} (s {p0} to {p1}) stopped half way: {_where(e)}"))
        if log:
            log(f"{fn.__name__} {time.time() - t:.1f} s")
    if last and not zone.parts:
        build.end_of_line(LENGTH - 5)
    t = time.time()
    build.finish()
    if log:
        log(f"joins {time.time() - t:.1f} s")
    return build
