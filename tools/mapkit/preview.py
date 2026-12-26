"""Pictures of a zone without the game.

    python tools/mapkit/preview.py showcase --top                          map from above of the whole zone
    python tools/mapkit/preview.py ch1_ch2 -s 60:180 --top --cam depot.cam_intro_pan --cam depot.spawn_room
    python tools/mapkit/preview.py ch1_ch2 --cam 140,12,4 --look 110,0,3   from s,side,dy towards s,side,dy (or an anchor)
    python tools/mapkit/preview.py ch1_ch2 -s 0:200 --along 25              a picture from the cab every 25 blocks

A camera (--cam) is an anchor or s,side,dy; add @yaw,pitch to turn it (yaw relative to its own facing). Several cameras share one build.
Pictures go to run/map/preview/. Without -s only the stretch around the cameras is built (110 blocks each way, or as far as the fog lets you see).
"""
import argparse
import os
import sys
import time

if __package__ in (None, ""):
    sys.path.insert(0, os.path.abspath(os.path.join(os.path.dirname(__file__), "..")))
    import mapkit.preview
    sys.exit(mapkit.preview.main())

import numpy as np

from . import anchors, render, track, zone
from .states import ROOT


def place(text, built=None):
    """(s, side, dy, facing or None) of "anchor" or "s,side,dy"."""
    if text[0].isdigit() or text[0] == "-":
        v = [float(q) for q in text.split(",")]
        return (*(v + [0, 0])[:3], None)
    a = anchors.resolve(built)
    if text not in a:
        raise SystemExit(f"No anchor '{text}' in docs/ANCHORS.md")
    a = a[text]
    return a["s"], a["side"], a["dy"], a.get("facing")


def camera(text, look, built):
    """(name, eye, yaw, pitch) of a --cam value."""
    where, _, turn = text.partition("@")
    s, side, dy, facing = place(where, built)
    is_cam = ".cam_" in where or where[0].isdigit()
    eye = track.point_at(s, side, dy + (0 if is_cam else 1.62))
    if look:
        t = place(look, built)
        yaw, pitch = render.look_at(eye, track.point_at(t[0], t[1], t[2]))
    elif facing is not None:
        yaw, pitch = facing, 5
    elif abs(side) > 2:
        yaw, pitch = render.look_at(eye, track.point_at(s + 12 * (1 if "cam_" in where else 0), 0, 2.5))
    else:
        yaw, pitch = float(track.yaw_at(s)), 3
    if turn:
        a, b = (list(map(float, turn.split(","))) + [0])[:2]
        yaw, pitch = yaw + a, pitch + b
    return where.replace(",", "_"), eye, yaw, pitch


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("zone")
    ap.add_argument("-s", "--stretch", help="from:to, in blocks along the line")
    ap.add_argument("--top", action="store_true", help="map from above")
    ap.add_argument("--cut", type=float, help="with --top: leave out everything higher than this above the rail")
    ap.add_argument("--cam", action="append", default=[])
    ap.add_argument("--look")
    ap.add_argument("--along", type=float, help="pictures from the cab every so many blocks")
    ap.add_argument("--train", type=float, help="draw the train with its front at this s")
    ap.add_argument("--headlights", action="store_true", help="light the line ahead of the train")
    ap.add_argument("--mood", help="depot, city, forest, military, valley, toxic, evac, canyon, tunnel or sunrise (default: by s)")
    ap.add_argument("--bright", type=float, default=1.0, help="multiplies the light, to see dark places")
    ap.add_argument("--clear", action="store_true", help="daylight without fog, to inspect the building")
    ap.add_argument("--vanilla", type=float, help="the look of the plain game with this view distance in chunks")
    ap.add_argument("--fov", type=float, default=70)
    ap.add_argument("--size", default="1280x720")
    ap.add_argument("--ground", action="store_true", help="only the ground, without parts")
    ap.add_argument("-o", "--out", default=f"{ROOT}/run/map/preview")
    a = ap.parse_args()
    t = time.time()

    def log(m):
        print(f"[{time.time() - t:5.1f}] {m}", flush=True)
    z = zone.load(a.zone)
    if z is None:
        raise SystemExit(f"There is no zone '{a.zone}' in tools/mapkit/zones")
    cams = list(a.cam)
    if a.stretch:
        s0, s1 = map(float, a.stretch.split(":"))
    elif cams:
        s = [place(c.partition("@")[0])[0] for c in cams]
        reach = min(150, max(render.mood_at(q)[5] for q in s) + 15)
        s0, s1 = max(z.s0, min(s) - reach), min(z.s1, max(s) + reach)
    else:
        s0, s1 = z.s0, z.s1
    whole = s0 <= z.s0 and s1 >= z.s1
    b = zone.make(a.zone, *((None, None) if whole else (s0, s1)), parts=not a.ground, log=log)
    log(f"built {a.zone} {s0:.0f} to {s1:.0f}")
    size = tuple(map(int, a.size.split("x")))
    if a.top or not (cams or a.along):
        p = f"{a.out}/{a.zone}_top{'' if whole else f'_{s0:.0f}_{s1:.0f}'}{'' if a.cut is None else '_cut'}.png"
        render.top_view(b, p, s0, s1, cut=a.cut)
        log(p)
    mood = a.mood
    if a.clear:
        mood = (0, "clear", 6000, "#a8b8c4", 200, 420)
    shots = [camera(c, a.look, b.anchors) for c in cams]
    if a.along:
        shots += [(f"cab_{q:.0f}", track.point_at(q, 0.9, 2.9), float(track.yaw_at(q + 6)), 2) for q in np.arange(s0 + 5, s1 - 5, a.along)]
    scenes = []
    for name, eye, yaw, pitch in shots:
        m = mood if isinstance(mood, tuple) else render.mood_at(track.nearest(eye[[0]], eye[[2]])[0][0])
        r = min(m[5], a.vanilla * 16 if a.vanilla else 999, 210) + 6
        sc = next((q for q, c, k in scenes if np.abs(c - eye).max() < k - r + 30), None)
        if sc is None:
            sc = render.Scene(b, *(int(v) for v in (eye[0] - r - 25, eye[0] + r + 25, eye[2] - r - 25, eye[2] + r + 25)), train=a.train)
            scenes.append((sc, eye, r + 25))
            log(f"scene of {0 if sc.solid is None else len(sc.solid)} faces")
        p = f"{a.out}/{a.zone}_{name}.png"
        sc.picture(eye, yaw, pitch, p, size, a.fov, mood, a.vanilla, a.train if a.headlights else None, a.bright)
        log(p)
    return 0
