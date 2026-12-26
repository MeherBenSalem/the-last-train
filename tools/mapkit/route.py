"""Railway line geometry. Builds an arc-length sampled centreline from straight and curved segments.

A line is a list of segments: dict(len=blocks, turn=degrees (positive turns right, clockwise from above), grade=fraction).
Curvature and grade are smoothed so the train never jerks. The output table is what both the game and the map builder use.
"""
import json
import numpy as np

STEP = 0.05


def _smooth(v, blocks):
    n = max(1, int(blocks / STEP)) | 1
    k = np.hanning(n + 2)[1:-1]
    return np.convolve(np.pad(v, n // 2, mode="edge"), k / k.sum(), mode="valid")


def build(start, yaw_deg, segments, ease=30.0):
    """Returns (N, 3) samples 1 block apart. yaw is Minecraft yaw: 0 is +Z, -90 is +X."""
    curv, grade = [], []
    for seg in segments:
        n = int(round(seg["len"] / STEP))
        curv.append(np.full(n, np.radians(seg.get("turn", 0.0)) / seg["len"]))
        grade.append(np.full(n, seg.get("grade", 0.0)))
    curv = _smooth(np.concatenate(curv), ease)
    climb = np.arctan(_smooth(np.concatenate(grade), ease * 1.5))
    yaw = np.radians(yaw_deg) + np.cumsum(curv) * STEP
    d = np.stack([-np.sin(yaw) * np.cos(climb), np.sin(climb), np.cos(yaw) * np.cos(climb)], 1) * STEP
    p = np.vstack([np.zeros(3), np.cumsum(d, 0)]) + np.asarray(start, float)
    return p[:: int(round(1 / STEP))]


def check(p, min_radius=120.0, max_grade=0.04):
    d = np.diff(p, axis=0)
    yaw = np.unwrap(np.arctan2(-d[:, 0], d[:, 2]))
    k = np.abs(np.convolve(np.diff(yaw), np.ones(4) / 4, "valid"))
    r = 1 / max(k.max(), 1e-9)
    g = np.abs(d[:, 1] / np.hypot(d[:, 0], d[:, 2])).max()
    print(f"length {len(p) - 1} m, tightest radius {r:.0f}, steepest grade {g * 100:.1f}%, "
          f"x {p[:, 0].min():.0f}..{p[:, 0].max():.0f}, y {p[:, 1].min():.1f}..{p[:, 1].max():.1f}, z {p[:, 2].min():.0f}..{p[:, 2].max():.0f}")
    assert r >= min_radius * 0.97 and g <= max_grade * 1.03, "outside the railway limits"


def save(p, path):
    with open(path, "w") as f:
        json.dump({"spacing": 1.0, "samples": [round(float(v), 4) for v in p.ravel()]}, f, separators=(",", ":"))


if __name__ == "__main__":
    # Test line for the platform prototype: tightest allowed curves both ways, a climb and a descent.
    line = build((0.0, -59.4, 0.0), -90, [
        dict(len=110), dict(len=170, turn=70), dict(len=40), dict(len=200, turn=-85), dict(len=80, grade=0.035),
        dict(len=140, turn=55, grade=0.03), dict(len=60), dict(len=160, turn=-60, grade=-0.03), dict(len=80, grade=-0.02), dict(len=260)])
    check(line)
    save(line, "src/main/resources/lasttrain/route/proto.json")
