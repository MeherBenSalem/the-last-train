"""Damage and age: passes over a box of a frame that change what is already built."""
import numpy as np
from scipy import ndimage

from .joints import SIDES, neighbour
from .noise import noise2, noise3, rnd
from .states import B, CUSTOM, NAMES, T, VANILLA, has, mix, pick

WEAR = {  # what each material turns into
    "dirty_concrete": "cracked_concrete 3, broken_concrete, dark_concrete", "cracked_concrete": "broken_concrete 2, dirty_concrete, rubble_x", "dark_concrete": "cracked_concrete, broken_concrete 2",
    "sooty_brick": "broken_concrete, peeling_plaster, cracked_concrete", "peeling_plaster": "sooty_brick 2, broken_concrete", "steel_panel": "rusted_panel", "dark_steel": "rusted_panel",
    "corrugated_steel": "corrugated_rust", "container_red": "rusted_panel", "container_blue": "rusted_panel", "container_green": "rusted_panel", "container_grey": "rusted_panel",
    "old_planks": "scrap_planks", "lab_tile": "lab_tile_broken", "station_floor": "cracked_concrete, dirty_concrete", "industrial_window": "broken_glass", "tread_plate": "rusted_panel",
    "cracked_asphalt": "dead_soil, oily_gravel, coarse_dirt", "chainlink_fence": "chainlink_torn", "i_beam": "i_beam_rusted", "pipe_steel": "pipe_rusted"}
RUBBLE = "broken_concrete 3, cracked_concrete 2, rubble_layer 2, sooty_brick, gravel 2"


class Decay:
    def _area(self, u0, u1, w0, w1, v0, v1):
        """Voxel numbers, heights and local coordinates of a box, as arrays (columns, heights)."""
        c, u, w = self.cols(u0, u1, w0, w1)
        v = np.arange(int(np.floor(v0)), int(np.ceil(v1)))
        y = np.clip(self.base(c)[:, None] + v, 0, 255)
        return c, u, w, v, y, self.w.at(c[:, None], y)

    def wear(self, u0, u1, w0, w1, v0, v1, amount=0.35, scale=5, table=WEAR, seed=0):
        """Swaps materials for their cracked, broken and rusty versions in patches."""
        c, u, w, v, y, i = self._area(u0, u1, w0, w1, v0, v1)
        now = self.w.vox[i]
        n = noise3(self.w.x[c][:, None], y, self.w.z[c][:, None], scale, seed + 50) * 0.5 + 0.5
        n = n + (rnd(self.w.x[c][:, None], y, self.w.z[c][:, None], seed) - 0.5) * 0.35
        hit = n > 1 - amount
        for a, b in table.items():
            if not (a in CUSTOM or not CUSTOM):
                continue
            ids = [B(a)] if a not in ("industrial_window", "chainlink_fence", "pipe_steel", "i_beam") else [k for k, nme in enumerate(NAMES) if nme.split("[")[0].endswith(":" + a)]
            m = hit & np.isin(now, ids)
            if m.any():
                b = ", ".join(p for p in b.split(", ") if "rubble_x" not in p)
                q = np.nonzero(m)
                self.w.vox[i[m]] = pick(b, self.w.x[c][q[0]], y[m], self.w.z[c][q[0]])

    def ruin(self, u0, u1, w0, w1, v0, v1, amount=0.4, scale=6, seed=0, rubble=0.35, lean="v"):
        """Breaks a building down: bites out of the walls, more towards the top, loose pieces fall, rubble lies below. lean: "v" the top goes first, "+u",
        "-u", "+w" or "-w" that side goes first, None: evenly."""
        c, u, w, v, y, i = self._area(u0, u1, w0, w1, v0, v1)
        if not len(c):
            return
        now = self.w.vox[i]
        built = (now != 0) & (y >= self.w.y_full[c][:, None])
        x, z = self.w.x[c][:, None], self.w.z[c][:, None]
        n = noise3(x, y, z, scale, seed + 71) * 0.6 + noise3(x, y, z, scale * 2.7, seed + 72) * 0.6 + (rnd(x, y, z, seed) - 0.5) * 0.18
        t = {"v": (v[None, :] - v0) / max(1, v1 - v0), "+u": (u[:, None] - u0) / (u1 - u0), "-u": (u1 - u[:, None]) / (u1 - u0), "+w": (w[:, None] - w0) / (w1 - w0), "-w": (w1 - w[:, None]) / (w1 - w0)}.get(lean, 0.5)
        if lean and lean != "v":
            t = t * 0.7 + 0.3 * (v[None, :] - v0) / max(1, v1 - v0)
        gone = built & (n * 0.55 + t * 1.25 > 1.45 - amount * 1.35)
        self.w.vox[i[gone]] = 0
        self._drop_loose(u0, u1, w0, w1, v0, v1)
        if rubble:
            lost = built & (self.w.vox[i] == 0) & T.solid[now]
            self._pile(c, self.base(c) + int(np.ceil(v1)), lost.sum(1) * rubble, seed)
        # broken edges
        now = self.w.vox[i]
        for a in ("dirty_concrete", "dark_concrete", "cracked_concrete", "sooty_brick"):
            near = np.zeros(now.shape, bool)
            near[:, :-1] |= gone[:, 1:]
            m = near & (now == B(a)) & (rnd(x, y, z, 5) < 0.6)
            self.w.vox[i[m]] = B("broken_concrete")

    def _drop_loose(self, u0, u1, w0, w1, v0, v1):
        """Removes pieces that no longer touch the ground or the rest of the world."""
        c, u, w, v, y, i = self._area(u0 - 1, u1 + 1, w0 - 1, w1 + 1, v0 - 1, v1 + 1)
        x, z = self.w.x[c], self.w.z[c]
        x0, z0, y0 = x.min(), z.min(), y.min()
        g = np.zeros((x.max() - x0 + 1, y.max() - y0 + 1, z.max() - z0 + 1), bool)
        now = self.w.vox[i]
        g[(x - x0)[:, None], y - y0, (z - z0)[:, None]] = now != 0
        lab, n = ndimage.label(g, np.ones((3, 3, 3), int))
        if n < 2:
            return
        rim = (u < u0) | (u >= u1) | (w < w0) | (w >= w1)
        mine = lab[(x - x0)[:, None], y - y0, (z - z0)[:, None]]
        keep = np.zeros(n + 1, bool)
        keep[np.unique(mine[rim])] = True
        keep[np.unique(mine[:, 0])] = True
        keep[np.unique(mine[(y < self.w.y_full[c][:, None])])] = True
        m = ~keep[mine] & (now != 0)
        self.w.vox[i[m]] = 0

    def _pile(self, c, y_from, amount, seed=0, mat=RUBBLE):
        """Puts loose material on the floor below y_from. amount: blocks per column."""
        W = self.w
        if not len(c):
            return
        # spread sideways a little
        a = amount.astype(np.float32)
        for _ in range(3):
            s, k = a.copy(), np.ones(len(c))
            order = np.argsort(c)
            for _, dx, _, dz in SIDES[:4]:
                j = W.col(W.x[c] + dx, W.z[c] + dz)
                p = np.clip(np.searchsorted(c, j, sorter=order), 0, len(c) - 1)
                p = order[p]
                ok = c[p] == j
                s += np.where(ok, a[p], 0)
                k += ok
            a = s / k
        a = a * (0.7 + 0.8 * rnd(W.x[c], 3, W.z[c], seed)) + noise2(W.x[c], W.z[c], 4, seed) * 0.35 * (a > 0.1)
        y = self.b.floor(c, y_from)
        steps = np.round(np.clip(a, 0, 6) * 8).astype(int)
        full, part = steps // 8, steps % 8
        for k in range(int(full.max()) if len(full) else 0):
            m = (full > k)
            m &= self._free(c, y + k)
            W.put_col(c[m], y[m] + k, mix(mat.replace("rubble_layer 2, ", "")))
        ids = np.array([0] + [B("rubble_layer", layers=j) for j in range(1, 9)], np.uint16)
        m = (part > 0) & self._free(c, y + full)
        W.put_col(c[m], y[m] + full[m], lambda x, y_, z: ids[part[m]])

    def _free(self, c, y):
        y = np.clip(y, 0, 255)
        return (self.w.vox[self.w.at(c, y)] == 0) & ~self._clearance(c, y)

    def _clearance(self, c, y):
        from .terrain import half_extent
        near = np.abs(self.w.side[c]) < 5.3
        return near & (y > self.w.rail[c] - 2) & (y < self.w.rail[c] + 8.1)

    def hole(self, u, w, v, r=2.5, rubble=0.5, scorch=True, seed=0):
        """A blast hole with ragged edges, broken material around it, rubble below and soot."""
        e = r * 1.7
        c, a, b, k, y, i = self._area(u - e, u + e, w - e, w + e, v - e, v + e)
        x, z = self.w.x[c][:, None], self.w.z[c][:, None]
        d = np.sqrt((a[:, None] - u) ** 2 + (b[:, None] - w) ** 2 + (k[None] + 0.5 - v) ** 2) + noise3(x, y, z, 2.6, seed + 13) * r * 0.45
        now = self.w.vox[i]
        built = (now != 0) & (y >= self.w.y_full[c][:, None])
        gone = built & (d < r)
        self.w.vox[i[gone]] = 0
        rim = built & (d >= r) & (d < r + 1.3) & T.opaque[now]
        for m, to in ((rim & np.isin(now, [B(n) for n in ("dirty_concrete", "dark_concrete", "cracked_concrete", "sooty_brick", "peeling_plaster")]), "broken_concrete"),
                      (rim & np.isin(now, [B(n) for n in ("steel_panel", "corrugated_steel", "dark_steel")]), "rusted_panel")):
            self.w.vox[i[m]] = B(to)
        self._drop_loose(u - e, u + e, w - e, w + e, v - e, v + e)
        if rubble:
            self._pile(c, self.base(c) + int(v + r) + 1, gone.sum(1) * rubble, seed)
        if scorch:
            self.stain(u - e - 1, u + e + 1, w - e - 1, w + e + 1, v - e - 1, v + e + 1, "scorch_mark", 0.6)

    def pile(self, u, w, r, h, mat=RUBBLE, seed=0, v=60, layers="rubble_layer"):
        """A heap on whatever lies there: rubble, slag, ore, snow. Its slope is finished with fine layers."""
        c, a, b = self.cols(u - r * 1.3, u + r * 1.3, w - r * 1.3, w + r * 1.3)
        W = self.w
        d = np.hypot(a - u, b - w) + noise2(W.x[c], W.z[c], max(3, r * 0.6), seed + 3) * r * 0.3
        t = np.clip(1 - d / r, 0, 1) * h * (0.85 + 0.3 * noise2(W.x[c], W.z[c], 3, seed + 4))
        y = self.b.floor(c, self.base(c) + min(v, 60))
        steps = np.round(np.maximum(t, 0) * 8).astype(int)
        full, part = steps // 8, steps % 8
        for k in range(int(full.max()) if len(full) else 0):
            m = (full > k) & self._free(c, y + k)
            W.put_col(c[m], y[m] + k, mat)
        if layers:
            ids = np.array([0] + [B(layers, layers=j) for j in range(1, 9)], np.uint16)
            m = (part > 0) & self._free(c, y + full)
            W.put_col(c[m], y[m] + full[m], lambda x, y_, z: ids[part[m]])

    def stain(self, u0, u1, w0, w1, v0, v1, name="grime_stain", density=0.15, on="all", scale=4, seed=0):
        """Flat decals on the surfaces inside a box, in patches: grime_stain, oil_stain, scorch_mark, rust_stain, glass_shards, paper_litter, dead_ivy, moss,
        infection_veins_decal, or vanilla vine and glow_lichen. on: "all", "floor", "walls", "ceiling"."""
        d = CUSTOM.get(name)
        if not d and name not in ("vine", "glow_lichen", "sculk_vein"):
            return
        c, u, w, v, y, i = self._area(u0, u1, w0, w1, v0, v1)
        W = self.w
        x, z = W.x[c][:, None], W.z[c][:, None]
        now = W.vox[i]
        n = noise3(x, y, z, scale, seed + 90 + len(name)) * 0.5 + 0.5
        n = n + (rnd(x, y, z, seed + len(name)) - 0.5) * 0.4
        m = (now == 0) & (n > 1 - density) & ~self._clearance(np.broadcast_to(c[:, None], y.shape), y)
        q = i[m]
        if not len(q):
            return
        bits = np.zeros(len(q), int)
        want = {"all": range(6), "floor": (5,), "walls": range(4), "ceiling": (4,)}[on]
        for k in want:
            j = neighbour(W, q, *SIDES[k][1:])
            bits |= ((j >= 0) & T.opaque[W.vox[np.maximum(j, 0)]]).astype(int) << k
        if name == "vine":
            bits &= 15
        for one in np.unique(bits[bits > 0]):
            W.vox[q[bits == one]] = B(name, **{SIDES[k][0]: "true" for k in range(6) if one >> k & 1})

    def scorch(self, u, w, r=4, v=60, seed=0, ash=True):
        """A burnt patch on the ground: black earth, soot and a thin layer of ash."""
        c, a, b = self.cols(u - r * 1.4, u + r * 1.4, w - r * 1.4, w + r * 1.4)
        W = self.w
        d = np.hypot(a - u, b - w) + noise2(W.x[c], W.z[c], max(3, r * .5), seed + 8) * r * 0.35
        y = self.b.floor(c, self.base(c) + min(v, 60))
        ground = np.isin(W.vox[W.at(c, np.maximum(y - 1, 0))], [B(n) for n in ("grass_block", "dirt", "coarse_dirt", "podzol", "dead_soil", "gravel", "oily_gravel", "moss_block", "rooted_dirt", "packed_mud")])
        m = (d < r) & ground
        W.put_col(c[m], y[m] - 1, "scorched_earth")
        m = (d < r * 0.75) & self._free(c, y)
        k = rnd(W.x[c], 9, W.z[c], seed)
        W.put_col(c[m & (k < .35)], y[m & (k < .35)], B("scorch_mark", down="true") if has("scorch_mark") else 0)
        if ash:
            q = m & (k > .6)
            W.put_col(c[q], y[q], lambda x, y_, z: np.where(rnd(x, 1, z, 4) < .6, B("ash_layer", layers=1), B("ash_layer", layers=2)))

    def overgrow(self, u0, u1, w0, w1, v0, v1, kind="dead", amount=0.3, seed=0):
        """Plants take over. kind: "dead" (ivy, weeds, moss), "green" (vines, moss, ferns, grass) or "infected" (glowing veins, growths, fronds)."""
        walls, floors, plants, hang = {"dead": ("dead_ivy", "moss", ["dry_weeds", "dry_weeds", "dead_bush"], None), "green": ("vine", "moss", ["fern", "short_grass", "short_grass", "dry_weeds"], None),
                                       "infected": ("infection_veins_decal", "infection_veins_decal", ["infection_growth"], "infection_tendrils")}[kind]
        self.stain(u0, u1, w0, w1, v0, v1, walls, amount, "walls", 5, seed)
        self.stain(u0, u1, w0, w1, v0, v1, floors, amount * 0.7, "floor", 5, seed + 1)
        c, u, w, v, y, i = self._area(u0, u1, w0, w1, v0, v1)
        W = self.w
        x, z = W.x[c][:, None], W.z[c][:, None]
        n = noise3(x, y, z, 5, seed + 33) * 0.5 + 0.5 + (rnd(x, y, z, seed + 3) - 0.5) * 0.7
        free = ~self._clearance(np.broadcast_to(c[:, None], y.shape), y)
        now = W.vox[i]
        soft = np.array([any(k in nme for k in ("moss_block", "dirt", "grass_block", "soil", "podzol", "gravel", "rubble", "cracked", "broken", "mud", "infected", "scorched")) for nme in NAMES]) | (kind == "infected")
        below = W.vox[np.maximum(i - 256, 0)]
        m = (now == 0) & (n > 1 - amount * 0.6) & T.opaque[below] & soft[below] & free
        q = np.nonzero(m)
        W.vox[i[m]] = pick([p for p in plants], W.x[c][q[0]], y[m], W.z[c][q[0]])
        if hang:
            above = W.vox[np.minimum(i + 256, len(W.vox) - 1)]
            m = (W.vox[i] == 0) & (n > 1 - amount * 0.5) & T.opaque[above] & free
            W.vox[i[m]] = B(hang)
        if kind == "infected":
            m = T.opaque[now] & (y >= W.y_full[c][:, None]) & (n > 1.12 - amount * 0.5)
            W.vox[i[m]] = B("infected_flesh")

    def litter(self, u0, u1, w0, w1, v=0, items=("rubble_chunks", "paper_litter", "traffic_cone", "steel_drum", "tire_stack", "vehicle_debris"), density=0.02, seed=0, up=6):
        """Scatters small things on the floors of a rectangle, never in the way of the train."""
        c, u, w = self.cols(u0, u1, w0, w1)
        W = self.w
        y = self.b.floor(c, self.base(c) + v + up)
        m = (rnd(W.x[c], 21, W.z[c], seed) < density) & self._free(c, y) & (y <= self.base(c) + v + up - 1)
        r = self.rng("litter", u0, w0, seed)
        for k in np.flatnonzero(m):
            name = items[int(r.integers(len(items)))]
            d = CUSTOM.get(name)
            if d and d["kind"] == "multiface":
                W.put_col(c[k:k + 1], y[k:k + 1], B(name, down="true"))
            elif d and d["kind"] == "prop":
                face, turn = ("north", "east", "south", "west")[int(r.integers(4))], int(r.integers(4))
                if d.get("parts", 1) == 1 or name == "traffic_cone":
                    W.put_col(c[k:k + 1], y[k:k + 1], B(name, facing=face, **({"turn": turn} if "turns" in d else {}), **({"variant": int(r.integers(d["variants"]))} if "variants" in d else {})))
            elif not d and name in VANILLA:
                W.put_col(c[k:k + 1], y[k:k + 1], B(name))
