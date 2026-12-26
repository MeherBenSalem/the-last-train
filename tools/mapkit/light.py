"""Block and sky light of a box of the world, the way Minecraft spreads it (part blocks count as open)."""
import numpy as np

from .states import NAMES, T


class Box:
    """A dense copy of part of a world: a[x, y, z] with one block of padding around it."""

    def __init__(self, w, x0, x1, z0, z1, y0=0, y1=256):
        self.x0, self.y0, self.z0 = int(x0) - 1, int(y0) - 1, int(z0) - 1
        self.shape = (int(x1 - x0) + 2, int(y1 - y0) + 2, int(z1 - z0) + 2)
        a = np.zeros(self.shape, np.uint16)
        ya, yb = max(0, self.y0), min(256, self.y0 + self.shape[1])
        for i in range(w.n):
            cx, cz = int(w.cx[i]) * 16, int(w.cz[i]) * 16
            xa, xb = max(cx, self.x0), min(cx + 16, self.x0 + self.shape[0])
            za, zb = max(cz, self.z0), min(cz + 16, self.z0 + self.shape[2])
            if xa < xb and za < zb:
                v = w.vox[i << 16:(i + 1) << 16].reshape(256, 16, 16)[ya:yb, za - cz:zb - cz, xa - cx:xb - cx]
                a[xa - self.x0:xb - self.x0, ya - self.y0:yb - self.y0, za - self.z0:zb - self.z0] = v.transpose(2, 0, 1)
        self.a = a

    def index(self, x, y, z):
        """Flat index of world blocks; -1 outside."""
        i, j, k = np.asarray(x) - self.x0, np.asarray(y) - self.y0, np.asarray(z) - self.z0
        ok = (i >= 0) & (j >= 0) & (k >= 0) & (i < self.shape[0]) & (j < self.shape[1]) & (k < self.shape[2])
        return np.where(ok, (i * self.shape[1] + j) * self.shape[2] + k, -1)

    def place(self, flat):
        """World blocks (n, 3) of flat indices."""
        i, j, k = np.unravel_index(flat, self.shape)
        return np.stack([i + self.x0, j + self.y0, k + self.z0], -1)


def spread(level, blocked, slow, offsets, start=15):
    """level: flat light values with the sources filled in. Spreads them in place."""
    lit = np.flatnonzero(level)
    waiting = {v: [lit[level[lit] == v]] for v in range(1, start + 1)}
    for v in range(start, 1, -1):
        for f in waiting.get(v, []):
            f = f[level[f] == v]
            for o in offsets:
                j = f + o
                j = j[~blocked[j]]
                j = j[level[j] < v - 1]
                if len(j):
                    s = slow[j]
                    level[j] = v - 1 - s
                    fast = j[s == 0]
                    waiting.setdefault(v - 1, []).append(fast)
                    if len(fast) < len(j) and v > 2:
                        waiting.setdefault(v - 2, []).append(j[s > 0])
    return level


def compute(box):
    """(block light, sky light) as uint8 arrays of the box."""
    a = box.a
    nx, ny, nz = box.shape
    names = np.array(["leaves" in n for n in NAMES]) | (T.fluid > 0)
    blocked3 = T.opaque[a]
    slow = names[a].astype(np.uint8)
    # sky from above
    closed = blocked3 | (slow > 0)
    open_ = ~np.logical_or.accumulate(closed[:, ::-1], axis=1)[:, ::-1]
    sky = np.where(open_, 15, 0).astype(np.uint8)
    edge = np.zeros(box.shape, bool)
    edge[[0, -1]] = edge[:, [0, -1]] = edge[:, :, [0, -1]] = True
    blocked = (blocked3 | edge).ravel()
    o3 = open_ & ~edge
    rim = np.zeros(box.shape, bool)  # open cells beside covered ones
    dark = ~open_ & ~blocked3
    rim[:-1] |= dark[1:]
    rim[1:] |= dark[:-1]
    rim[:, 1:] |= dark[:, :-1]
    rim[:, :, :-1] |= dark[:, :, 1:]
    rim[:, :, 1:] |= dark[:, :, :-1]
    offsets = (ny * nz, -ny * nz, -nz, nz, 1, -1)
    level = sky.ravel()
    slow = slow.ravel()
    first = np.flatnonzero((rim & o3).ravel())
    hold = {15: [first]}
    for v in range(15, 1, -1):
        for f in hold.get(v, []):
            f = f[level[f] == v]
            for o in offsets:
                j = f + o
                j = j[~blocked[j]]
                j = j[level[j] < v - 1]
                if len(j):
                    s = slow[j]
                    level[j] = v - 1 - s
                    hold.setdefault(v - 1, []).append(j[s == 0])
                    if v > 2 and s.any():
                        hold.setdefault(v - 2, []).append(j[s > 0])
    lamp = T.light[a].ravel()
    lamp[edge.ravel()] = 0
    spread(lamp, blocked, slow, offsets)
    return lamp.reshape(box.shape), level.reshape(box.shape)
