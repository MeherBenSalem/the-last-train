"""Works out the connections that Minecraft only updates when a player builds: fences, panes, walls, pipes and the corners of stairs."""
import numpy as np

from .states import B, CUSTOM, NAMES, PARSED, T

SIDES = (("north", 0, 0, -1), ("east", 1, 0, 0), ("south", 0, 0, 1), ("west", -1, 0, 0), ("up", 0, 1, 0), ("down", 0, -1, 0))


def _family(name, props):
    space, n = name.split(":")
    if space == "lasttrain":
        return {"pane": 1, "pipe": 4}.get(CUSTOM.get(n, {}).get("kind"), 5 if n.endswith("_stairs") else 0)
    if n.endswith("glass_pane") or n == "iron_bars": return 1
    if n.endswith("_fence"): return 2
    if n.endswith("_wall") and "up" in props: return 3
    if n.endswith("_stairs"): return 5
    if n.endswith("fence_gate"): return 6
    return 0


def neighbour(w, i, dx, dy, dz):
    """Voxel numbers one step away; -1 outside."""
    slot, y, z, x = i >> 16, i >> 8 & 255, i >> 4 & 15, i & 15
    if dy:
        return np.where((y + dy >= 0) & (y + dy < 256), i + dy * 256, -1)
    x, z = x + dx, z + dz
    out = i + dx + dz * 16
    m = (x < 0) | (x > 15) | (z < 0) | (z > 15)
    if m.any():
        s = slot[m]
        c = w.col(w.cx[s] * 16 + x[m], w.cz[s] * 16 + z[m])
        out = out.copy()
        out[m] = np.where(c >= 0, w.at(np.maximum(c, 0), y[m]), -1)
    return out


def join(w):
    fam = np.array([_family(*p) for p in PARSED], np.uint8)
    if not fam.any():
        return
    all_ = np.flatnonzero(fam[w.vox])
    if not len(all_):
        return
    v = w.vox
    kind = fam[v[all_]]
    full = T.opaque.copy()
    leaves = np.array(["leaves" in n for n in NAMES])

    def look(i, d):
        j = neighbour(w, i, *d[1:])
        return np.where(j >= 0, v[np.maximum(j, 0)], 0)

    new = v[all_].copy()
    for k, ok, dirs in ((1, (1, 3), SIDES[:4]), (2, (2, 6), SIDES[:4]), (4, (4,), SIDES), (3, (1, 3, 6), SIDES[:4])):
        m = kind == k
        if not m.any():
            continue
        i = all_[m]
        bits = np.zeros(len(i), int)
        solid = np.zeros(len(i), int)
        for q, d in enumerate(dirs):
            n = look(i, d)
            hit = np.isin(fam[n], ok)
            wall = full[n] & ~leaves[n]
            bits |= (hit | (wall if k != 4 else False)).astype(int) << q
            solid |= wall.astype(int) << q
        if k == 4:  # an open pipe end runs on into the block behind it
            for q, back in enumerate((2, 3, 0, 1, 5, 4)):
                end = bits == 1 << back
                bits = np.where(end & (solid >> q & 1 == 1), bits | 1 << q, bits)
        ids = v[i].astype(int)
        above = np.zeros(len(i), int)
        if k == 3:
            up = look(i, SIDES[4])
            above = (up != 0).astype(int)
        key = ids << 7 | above << 6 | bits
        for one in np.unique(key):
            ident, up, bb = int(one >> 7), int(one >> 6 & 1), int(one & 63)
            if k == 3:
                props = {d[0]: ("tall" if up else "low") if bb >> q & 1 else "none" for q, d in enumerate(dirs)}
                props["up"] = str(bb not in (5, 10) or bool(up)).lower()
            else:
                props = {d[0]: "true" if bb >> q & 1 else "false" for q, d in enumerate(dirs)}
            new[np.flatnonzero(m)[key == one]] = B(ident, **props)
    m = kind == 5
    if m.any():
        new[m] = _stairs(w, all_[m], look, fam)
    v[all_] = new


def _stairs(w, i, look, fam):
    order = ["north", "east", "south", "west"]
    face = np.array([order.index(p[1]["facing"]) if f == 5 else 0 for p, f in zip(PARSED, fam)])
    half = np.array([p[1]["half"] == "top" if f == 5 else False for p, f in zip(PARSED, fam)])
    v = w.vox[i]
    f, h = face[v], half[v]
    around = np.stack([look(i, d) for d in SIDES[:4]])
    row = np.arange(len(i))

    def side(k):
        return around[k % 4, row]

    def free(k):  # nothing there that would continue this stair in a straight line
        n = side(k)
        return ~((fam[n] == 5) & (face[n] == f) & (half[n] == h))
    shape = np.zeros(len(i), int)
    back = side(f + 2)
    d = face[back]
    m = (fam[back] == 5) & (half[back] == h) & ((d - f) % 2 == 1) & free(d)
    shape = np.where(m, np.where((f - 1) % 4 == d, 1, 2), shape)
    front = side(f)
    d = face[front]
    m = (fam[front] == 5) & (half[front] == h) & ((d - f) % 2 == 1) & free(d + 2)
    shape = np.where(m, np.where((f - 1) % 4 == d, 3, 4), shape)
    names = ("straight", "inner_left", "inner_right", "outer_left", "outer_right")
    out = v.copy()
    key = v.astype(int) << 3 | shape
    for one in np.unique(key):
        out[key == one] = B(int(one >> 3), shape=names[one & 7])
    return out
