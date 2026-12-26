"""The railway line for builders: world place of (s, side, dy) and, for every block column, its nearest s and side."""
import json
import os

import numpy as np

from .states import ROOT

LINE = np.array(json.load(open(f"{ROOT}/src/main/resources/lasttrain/route/main.json"))["samples"]).reshape(-1, 3)
LENGTH = len(LINE) - 1
WIDTH = 200  # the corridor reaches this far to each side
_d = np.gradient(LINE[:, [0, 2]], axis=0)
TANGENT = _d / np.hypot(*_d.T)[:, None]
# The line runs straight on beyond both ends.
_i = np.arange(-WIDTH - 40, LENGTH + WIDTH + 41)
EXT_S = _i
EXT = np.stack([np.interp(_i, np.arange(LENGTH + 1), LINE[:, k]) + np.where(_i < 0, _i, np.where(_i > LENGTH, _i - LENGTH, 0)) * TANGENT[np.clip(_i, 0, LENGTH), j]
                for j, k in enumerate((0, 2))], 1)
EXT_T = TANGENT[np.clip(_i, 0, LENGTH)]


def rail_y(s):
    return np.interp(s, np.arange(LENGTH + 1), LINE[:, 1])


def tangent_at(s):
    """(x, z) direction of travel."""
    t = np.stack([np.interp(s, EXT_S, EXT_T[:, 0]), np.interp(s, EXT_S, EXT_T[:, 1])], -1)
    return t / np.linalg.norm(t, axis=-1, keepdims=True)


def point_at(s, side=0.0, dy=0.0):
    """World position (x, y, z); side is positive to the left of travel. Accepts arrays."""
    s = np.asarray(s, float)
    t = tangent_at(s)
    return np.stack([np.interp(s, EXT_S, EXT[:, 0]) + t[..., 1] * side, rail_y(s) + dy, np.interp(s, EXT_S, EXT[:, 1]) - t[..., 0] * side], -1)


def release1_point_at(s, side=0.0):
    """Like point_at, but as it was when the line ended at s 6500 and was thought to run straight on from there. For shapes of chapter 7 that must not
    move although the line now turns."""
    s = np.asarray(s, float)
    p, d = point_at(np.minimum(s, 6500), side), np.append(LINE[6500] - LINE[6499], 0)[[0, 3, 2]]
    return p + np.maximum(s - 6500, 0)[..., None] * d


def yaw_at(s):
    """Minecraft yaw of the direction of travel."""
    t = tangent_at(s)
    return np.degrees(np.arctan2(-t[..., 0], t[..., 1]))


_tree = None


def nearest(x, z):
    """(s, side, distance) of places. Beyond the ends s continues below 0 and above LENGTH."""
    global _tree
    if _tree is None:
        from scipy.spatial import cKDTree
        _tree = cKDTree(EXT)
    d, i = _tree.query(np.stack([x, z], -1))
    v = np.stack([x, z], -1) - EXT[i]
    t = EXT_T[i]
    return EXT_S[i] + (v * t).sum(-1), v[..., 0] * t[..., 1] - v[..., 1] * t[..., 0], d
