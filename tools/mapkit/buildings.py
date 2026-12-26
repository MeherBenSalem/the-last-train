"""Larger pieces made of the shapes: city blocks, halls, cabins, towers, tanks, wagons. All accept materials, and vary with their place."""
import numpy as np

from .noise import noise3
from .states import B, CUSTOM, has, mix

STYLES = {
    # wall, pier between windows, floor band, floor, window
    "office": ("dirty_concrete", "dark_concrete", "dirty_concrete", "station_floor", "industrial_window"),
    "glass": ("dark_steel", "dark_steel", "steel_panel", "dirty_concrete", "gray_stained_glass_pane"),
    "brick": ("sooty_brick", "sooty_brick", "dirty_concrete", "old_planks", "industrial_window"),
    "plaster": ("peeling_plaster", "sooty_brick", "dirty_concrete", "old_planks", "industrial_window"),
    "bunker": ("dark_concrete", "dark_concrete", "hazard_panel", "dirty_concrete", "iron_bars"),
    "factory": ("sooty_brick", "dark_concrete", "rusted_panel", "cracked_concrete", "industrial_window"),
}


class Buildings:
    def building(self, u0, u1, w0, w1, floors, style="brick", v=0, storey=4, window=(2, 2), broken=0.45, interior=True, roof="flat", door="-w", shop=False, base=4, rooms=9):
        """A block of flats, office or factory. floors: number of storeys of `storey` blocks. style: a name in STYLES or your own tuple (wall, pier, band,
        floor, window). window: (width, gap). interior: floors, a staircase, partition walls and furniture on the lower `base` storeys; the rest is an empty
        shell with floors. door: side of the entrance ("-u", "+u", "-w", "+w" or None). roof: "flat", "gable", "broken" or None."""
        wall, pier, band, floor, pane = STYLES[style] if isinstance(style, str) else style
        r = self.rng("building", u0, w0, floors)
        L, W, top = u1 - u0, w1 - w0, v + floors * storey
        self.shell(u0, u1, w0, w1, v, top, wall, floor=None)
        self.fill(u0, u1, w0, w1, v - 1, v, floor)
        e = self.grow() if not self.square else 1.0
        self.fill(u0, u1, w0, w1, v - 5, v - 1, "dark_concrete")  # foundation
        sides = [((u0, w0), (u1 - 1, w0)), ((u0, w1 - 1), (u1 - 1, w1 - 1)), ((u0, w0), (u0, w1 - 1)), ((u1 - 1, w0), (u1 - 1, w1 - 1))]
        for f in range(floors):
            y = v + f * storey
            if f:
                self.fill(u0, u1, w0, w1, y - 1, y, band, lambda u, w, z: (u - u0 < e) | (u1 - u <= e) | (w - w0 < e) | (w1 - w <= e))
                self.fill(u0 + 1, u1 - 1, w0 + 1, w1 - 1, y - 1, y, floor)
            low, high = (y + 1, y + storey - 1) if not (shop and f == 0) else (y, y + storey - 1)
            for i, (p, q) in enumerate(sides):
                n = max(abs(q[0] - p[0]), abs(q[1] - p[1]))
                if n >= 6:
                    ww, gap = (4, 1) if shop and f == 0 else window
                    start = 2 + int(((n + 1 - 4) % (ww + gap)) // 2)
                    self.windows(p, q, low, high, ww, gap, pane, start, broken, seed=f * 10 + i)
        if pier != wall:
            for p, q in sides:
                n = max(abs(q[0] - p[0]), abs(q[1] - p[1]))
                for k in range(0, n + 1, max(6, (window[0] + window[1]) * 2)):
                    a = (p[0] + (q[0] - p[0]) * k / n, p[1] + (q[1] - p[1]) * k / n)
                    self.fill(a[0] - .1, a[0] + 1.1, a[1] - .1, a[1] + 1.1, v, top, pier, only="solid")
        if door:
            c = {"-w": ((u0 + u1) // 2, w0), "+w": ((u0 + u1) // 2, w1 - 1), "-u": (u0, (w0 + w1) // 2), "+u": (u1 - 1, (w0 + w1) // 2)}[door]
            along = door in ("-w", "+w")
            self.fill(c[0] - (1 if along else .7), c[0] + (1 if along else 1.7), c[1] - (.7 if along else 1), c[1] + (1.7 if along else 1), v, v + 3, 0)
        # a staircase in one corner, open wells above each other
        if interior and L >= 9 and W >= 7:
            n = min(floors, base)
            sw, run = 2, storey * (1 if self.square else 2)
            for f in range(n):
                y = v + f * storey
                flip = f % 2
                a = u0 + 2 + (0 if not flip else run + 0)
                if f < floors - 1 or roof == "flat":
                    if u0 + 3 + run < u1 - 1:
                        self.fill(u0 + 2, u0 + 3 + run, w1 - 2 - sw - (0 if not flip else sw), w1 - 2 - (0 if not flip else sw), y + storey - 1, y + storey, 0)
                        self.stairs(u0 + 2 if not flip else u0 + 2 + run - (1 if self.square else 0), w1 - 2 - sw + (0 if not flip else -1), y, storey, sw, "+u" if not flip else "-u",
                                    "old_planks" if "plank" in str(floor) else "dirty_concrete", solid=False)
                self.rooms(u0 + 1, u1 - 1, w0 + 1, w1 - 2 - 2 * sw, y, storey - 1, rooms, seed=f)
        if roof == "flat":
            self.fill(u0, u1, w0, w1, top, top + 1, band)
            self.fill(u0, u1, w0, w1, top + 1, top + 2, wall, lambda u, w, z: (u - u0 < e) | (u1 - u <= e) | (w - w0 < e) | (w1 - w <= e))
            self.roof_clutter(u0 + 2, u1 - 2, w0 + 2, w1 - 2, top + 1)
        elif roof == "gable":
            self.roof(u0, u1, w0, w1, top, max(3, W // 3), "corrugated_rust", ridge="u" if L >= W else "w", overhang=1, gable=wall)
        return top + 1

    def rooms(self, u0, u1, w0, w1, v, h, size=9, wall="peeling_plaster", seed=0):
        """Partition walls with doorways and some abandoned furniture between them."""
        r = self.rng("rooms", u0, w0, v, seed)
        cuts = [u0]
        while cuts[-1] + size * 1.6 < u1:
            cuts.append(cuts[-1] + int(r.integers(max(4, size - 3), size + 3)))
        cuts.append(u1)
        for a in cuts[1:-1]:
            door = int(r.integers(1, max(2, int(w1 - w0) - 2)))
            self.wall((a, w0), (a, w1 - 1), v, v + h, wall, holes=[(door, door + 2, v, v + 2.9)], ragged=0)
        for a, b in zip(cuts, cuts[1:]):
            for _ in range(int(r.integers(1, 4))):
                k = r.choice(["desk_wreck", "metal_shelf", "supply_locker_world", "field_cot", "rubble_chunks", "vehicle_debris", "steel_drum", "waiting_bench"])
                against = r.random() < 0.6
                p = (int(r.integers(int(a) + 1, max(int(a) + 2, int(b) - 2))), int(w0) if against else int(r.integers(int(w0) + 1, max(int(w0) + 2, int(w1) - 1))))
                self.prop(str(k), *p, v, look="+w", only_free=True, spread=12)
            if r.random() < 0.5:
                self.lamp(int((a + b) // 2), int((w0 + w1) // 2), v + h - 1, "tube_light", "ceiling", mode="fault" if r.random() < 0.7 else "off")

    def roof_clutter(self, u0, u1, w0, w1, v):
        """Air conditioning, ducts, a tank and an aerial."""
        r = self.rng("roof", u0, w0, v)
        area = max(0, u1 - u0) * max(0, w1 - w0)
        for _ in range(int(np.clip(area / 60, 1, 8))):
            u, w = int(r.uniform(u0, max(u0 + 1, u1 - 4))), int(r.uniform(w0, max(w0 + 1, w1 - 3)))
            k = r.integers(4)
            if k == 0:
                self.box(u, u + 3, w, w + 2, v, v + 2, "steel_panel")
                self.box(u + 1, u + 2, w, w + 1, v + 2, v + 3, "steel_grating")
            elif k == 1:
                self.pipe([(u, w, v), (u, w, v + 1), (min(u + 5, u1 - 1), w, v + 1), (min(u + 5, u1 - 1), w, v)], "duct")
            elif k == 2 and area > 80:
                self.cylinder(u + 1.5, w + 1.5, 1.8, v + 1, v + 4, "rusted_panel")
                self.box(u + 1, u + 2, w + 1, w + 2, v, v + 1, "i_beam_rusted")
            else:
                self.line((u, w, v), (u, w, v + int(r.integers(3, 7))), "pipe_thin")

    def hall(self, u0, u1, w0, w1, h, v=0, bay=8, wall="corrugated_steel", low="sooty_brick", roof="gable", rise=5, roof_mat="corrugated_rust", floor="cracked_concrete", column="i_beam_rusted",
             truss=True, windows=True, open_u0=0, open_u1=0, skylight=True, broken=0.4):
        """A large steel hall: brick base, sheet walls, columns every `bay`, roof trusses, skylights. open_u0 / open_u1: width of a gate opening in the middle of
        the end walls, 0 for none. Returns the height of the ridge."""
        e = 1.0 if self.square else self.grow()
        mid = (w0 + w1) / 2

        def shell(u, w):
            return (u - u0 < e) | (u1 - u <= e) | (w - w0 < e) | (w1 - w <= e)

        def gate(u, w, y):
            g = np.zeros(np.broadcast(u, w, y).shape, bool)
            for o, m in ((open_u0, u - u0 < e + 0.5), (open_u1, u1 - u <= e + 0.5)):
                if o:
                    g = g | (m & (np.abs(w - mid) < o / 2) & (y < v + min(h - 1, 10)))
            return g
        self.fill(u0, u1, w0, w1, v - 1, v, floor)
        self.fill(u0, u1, w0, w1, v, v + h + rise + 1, 0)
        self.fill(u0, u1, w0, w1, v, v + 3, low, lambda u, w, y: shell(u, w) & ~gate(u, w, y))
        self.fill(u0, u1, w0, w1, v + 3, v + h, wall, lambda u, w, y: shell(u, w) & ~gate(u, w, y))
        if roof:
            self.roof(u0, u1, w0, w1, v + h, rise, roof_mat, roof, "u", gable=wall, overhang=0)
        if windows:
            for w in (w0, w1 - 1):
                self.windows((u0, w), (u1 - 1, w), v + 4, v + min(h - 1, 8), 3, 3, "industrial_window", 2, broken)
                if h >= 13:
                    self.windows((u0, w), (u1 - 1, w), v + h - 4, v + h - 1, 3, 3, "industrial_window", 2, broken, seed=5)
        half = (w1 - w0) / 2
        for u in np.arange(u0 + bay / 2, u1 - 1, bay):
            u = int(u)
            for w in (w0 + 1, w1 - 2):
                self.line((u, w, v), (u, w, v + h - 1), column)
            if truss:
                self.beam((u, w0 + 1, v + h - 1), (u, w1 - 2, v + h - 1), column)
                if roof in ("gable", "arch"):
                    def web(a, b, y, u=u):
                        return (np.abs(a - (u + 0.5 if self.square else u)) < e / 2 + 0.01) & (y > v + h) & (y < v + h + rise * (1 - np.abs(b - mid) / half) - 0.6)
                    self.fill(u - 1, u + 2, w0 + 1, w1 - 1, v + h, v + h + rise, "truss", web, only="air")
        if skylight and roof == "gable":
            r = self.rng("sky", u0, w0)
            for u in np.arange(u0 + bay, u1 - 4, bay):
                for s in (-1, 1):
                    if r.random() < 0.8:
                        c = mid + s * half * 0.5
                        self.fill(u, u + 3, c - 2, c + 2, v + h + 1, v + h + rise + 1, 0 if r.random() < broken else "gray_stained_glass", only="corrugated")
        return v + h + rise

    def cabin(self, u0, u1, w0, w1, h=3, v=0, wood="old_planks", log="creosote_timber", roof="scrap_planks", porch="-w", chimney=True):
        """A timber hut with corner posts, a gable roof, windows, an open door, a porch and a stove pipe."""
        self.fill(u0, u1, w0, w1, v - 3, v - 1, "cobblestone")
        self.shell(u0, u1, w0, w1, v, v + h, wood)
        self.fill(u0, u1, w0, w1, v - 1, v, wood)
        for a in (u0, u1 - 1):
            for b in (w0, w1 - 1):
                self.line((a, b, v), (a, b, v + h - 1), log)
        self.roof(u0, u1, w0, w1, v + h, max(2, (w1 - w0) // 3), roof, ridge="u", overhang=1, gable=wood)
        for p, q in (((u0, w0), (u1 - 1, w0)), ((u0, w1 - 1), (u1 - 1, w1 - 1))):
            self.windows(p, q, v + 1, v + 2, 1, 2, "glass_pane", 2, 0.5)
        c = (u0 + u1) // 2
        w = w0 if porch == "-w" else w1 - 1
        s = -1 if porch == "-w" else 1
        self.fill(c - .3, c + 1.3, w - .4, w + 1.4, v, v + 2, 0)
        a, b = (w - 3, w) if s < 0 else (w + 1, w + 4)
        self.fill(u0, u1, a, b, v - 1, v, wood)
        self.fill(u0, u1, a, b, v - 2, v - 1, "cobblestone")
        for k in (u0, u1 - 1):
            self.line((k, a if s < 0 else b - 1, v), (k, a if s < 0 else b - 1, v + h - 1), "spruce_fence")
        self.slab(u0 - 1, u1 + 1, a - (1 if s < 0 else 0), b + (1 if s > 0 else 0), v + h, roof)
        if chimney:
            self.line((u1 - 2, w1 - 2, v), (u1 - 2, w1 - 2, v + h + max(3, (w1 - w0) // 2)), "pipe_rusted")
        self.prop("field_cot", u0 + 1, (w1 - 2) if s < 0 else w0 + 1, v, "+u", only_free=True)
        self.prop("metal_shelf", u1 - 4, (w1 - 2) if s < 0 else w0 + 1, v, "-w" if s < 0 else "+w", only_free=True)

    def shed(self, u0, u1, w0, w1, h=4, v=0, mat="corrugated_rust", open_side="-w"):
        """A lean-to of sheets on posts, open to one side."""
        self.floor(u0, u1, w0, w1, v, "cracked_concrete")
        for i, (p, q) in enumerate((((u0, w0), (u1 - 1, w0)), ((u0, w1 - 1), (u1 - 1, w1 - 1)), ((u0, w0), (u0, w1 - 1)), ((u1 - 1, w0), (u1 - 1, w1 - 1)))):
            if ("-w", "+w", "-u", "+u")[i] != open_side:
                self.wall(p, q, v, v + h, mat, ragged=1.0, seed=i)
        for a in (u0, u1 - 1):
            for b in (w0, w1 - 1):
                self.post(a, b, v + h)
        self.roof(u0, u1, w0, w1, v + h, 1, mat, "shed", overhang=1)

    def watchtower(self, u, w, h=9, v=0, size=5, look="-w", lit=True):
        """A guard tower on four legs with a cabin, a ladder and a floodlight. (u, w) is one corner."""
        for a in (u, u + size - 1):
            for b in (w, w + size - 1):
                self.line((a, b, v - 1), (a, b, v + h - 1), "i_beam")
        for k in range(v + 3, v + h - 1, 4):
            for p, q in (((u, w), (u + size - 1, w)), ((u, w + size - 1), (u + size - 1, w + size - 1)), ((u, w), (u, w + size - 1)), ((u + size - 1, w), (u + size - 1, w + size - 1))):
                self.line((*p, k), (*q, k), "truss", only="air")
        y = v + h
        self.floor(u - 1, u + size + 1, w - 1, w + size + 1, y, "tread_plate")
        self.railing(u - 1, u + size + 1, w - 1, w + size + 1, y)
        self.shell(u, u + size, w, w + size, y, y + 4, "steel_panel", ceil="dark_steel")
        self.window(u + .5, u + size - .5, w - .5, w + size + .5, y + 1, y + 3, "industrial_window")
        c = u + size // 2
        self.clear(c, c + 1, w + size - 1.3, w + size + .4, y, y + 2)
        self.roof(u, u + size, w, w + size, y + 4, 1, "corrugated_rust", overhang=1)
        self.ladder(u - 1, w + size // 2, v, y, "-u", back="i_beam")
        self.fill(u - 1, u, w + size // 2, w + size // 2 + 1, y - 1, y, B("steel_ladder", facing=self.face("-u")))
        if lit:
            side = {"-w": (c, w - 1), "+w": (c, w + size), "-u": (u - 1, w + 1), "+u": (u + size, w + 1)}[look]
            self.lamp(*side, y + 3, "flood_light", look=look)

    def tank(self, u, w, r=5, h=9, v=0, mat="rusted_panel", band="dark_steel", roof=True, stairs=True, burst=False):
        """A standing storage tank with bands, a shallow roof, a ladder and a rail. burst: torn open towards +u."""
        self.cylinder(u, w, r, v, v + h, mat, hollow=1.3 if not self.square else 1.0)
        for k in range(v + 2, v + h, 3):
            self.cylinder(u, w, r + 0.05, k, k + 1, band, hollow=1.0)
        self.cylinder(u, w, r, v - 1, v, "dark_concrete")
        if roof:
            self.cylinder(u, w, r, v + h, v + h + 1, mat)
            self.cylinder(u, w, r * 0.6, v + h + 1, v + h + 2, B((mat if isinstance(mat, str) else "rusted_panel") + "_slab") if isinstance(mat, str) and has(mat + "_slab") else mat)
        if stairs:
            self.ladder(u - r - 1, w, v, v + h + 1, "-u")
        if burst:
            self.fill(u, u + r + 2, w - r, w + r, v, v + h + 2, 0, lambda a, b, y: noise3(a, y, b, 4, 5) * 2.4 + np.hypot(b - w, y - v - h * 0.4) < h * 0.42, only="built")

    def chimney(self, u, w, h=40, r0=3.5, r1=2.2, v=0, mat="sooty_brick", bands="dirty_concrete", beacon=True, broken=0):
        """A tall smokestack. broken: how many blocks are missing at the top, unevenly."""
        self.cone(u, w, r0, r1, v, v + h, mat, hollow=1.3)
        for k in range(v + 6, v + h, 9):
            rr = r0 + (r1 - r0) * (k - v) / h
            self.cylinder(u, w, rr + 0.6, k, k + 1, bands, hollow=1.6)
        if broken:
            self.fill(u - r0 - 1, u + r0 + 1, w - r0 - 1, w + r0 + 1, v + h - 2 * broken, v + h + 1, 0, lambda a, b, y: y > v + h - broken + noise3(a, y, b, 3, 7) * broken)
        elif beacon:
            self.lamp(u + (0 if self.square else 0), w - r1, v + h, "warning_beacon_red")
        self.ladder(u - r0 - 1, w, v, v + h - 1, "-u") if r0 == r1 else None

    def gantry(self, u0, u1, w0, w1, h, v=0, mat="i_beam_yellow", girder=2, hook=None):
        """A portal crane across the frame: legs at the corners, two girders along w and a trolley with a hook. hook: height of the hook."""
        for a in (u0, u1 - 1):
            for b in (w0, w1 - 1):
                self.line((a, b, v), (a, b, v + h - 1), mat)
            self.truss((a, w0, v + h), (a, w1 - 1, v + h), girder, mat)
        for b in (w0, w1 - 1):
            self.beam((u0, b, v + h - 1), (u1 - 1, b, v + h - 1), mat)
        m, n = (u0 + u1) // 2, (w0 + w1) // 2 + (w1 - w0) // 5
        self.box(u0, u1, n, n + 3, v + h + girder + 1, v + h + girder + 2, "steel_panel")
        self.box(m - 1, m + 1, n, n + 2, v + h + girder + 2, v + h + girder + 3, "rusted_panel")
        if hook is not None:
            self.line((m, n + 1, hook + 1), (m, n + 1, v + h + girder), "chain")
            self.set(m, n + 1, hook, "i_beam_yellow")

    def pylon(self, u, w, h=22, v=0, arm=6, broken=False):
        """A lattice mast for power lines, arms along w. Returns the world points where cables hang, for b.cables."""
        for k in range(h):
            s = 2 if k < h * 0.45 else 1 if k < h * 0.8 else 0
            for a in {-s, s}:
                for b in {-s, s}:
                    self.set(u + a, w + b, v + k, "i_beam")
            if s and k % 4 == 3:
                for a in range(-s, s + 1):
                    self.set([u + a, u + a, u - s, u + s], [w - s, w + s, w + a, w + a], [v + k] * 4, "truss", only="air")
        out = []
        for lvl in (h - 2, h - 7):
            if broken and lvl == h - 2:
                continue
            self.beam((u, w - arm, v + lvl), (u, w + arm, v + lvl), "i_beam")
            for b in (-arm, arm):
                self.set(u, w + b, v + lvl - 1, "chain")
                out.append(self.world(u + self._h(), w + b + self._h(), v + lvl - 2 + 0.5))
        return np.array(out)

    def freight_container(self, u, w, v=0, length=8, color="red", look="u", open_end=True, tilt=False):
        """A shipping container, 3 wide and 3 high, along +u."""
        self.shell(u, u + length, w, w + 3, v, v + 3, f"container_{color}", floor="old_planks", ceil=f"container_{color}")
        if open_end:
            self.clear(u - .5, u + (1 if self.square else 1.5), w + (1 if self.square else .8), w + 2.2, v + 1, v + 2)
            self.clear(u - .5, u + (1 if self.square else 1.5), w + (1 if self.square else .8), w + 2.2, v, v + 1)
            self.fill(u, u + 1, w + 1, w + 2, v - 1, v, "dark_steel")

    def wagon(self, u, w, v=0, kind="box", length=12, color="rusted_panel"):
        """A freight car on a siding, 4 wide, u = rear end. kind: "box", "flat", "tank" or "hopper"."""
        self.box(u, u + length, w, w + 4, v + 1, v + 2, "dark_steel")
        for a in (u + 1, u + 3, u + length - 4, u + length - 2):
            for b in (w, w + 3):
                self.set(a, b, v, B("polished_basalt", axis=self.axis("w")))
        self.set([u - 1, u + length], [w + 1, w + 1], [v + 1, v + 1], "i_beam_rusted")
        if kind == "box":
            self.shell(u, u + length, w, w + 4, v + 2, v + 6, color)
            self.fill(u + length // 2 - 1, u + length // 2 + 2, w - .6, w + 4.6, v + 2, v + 5, 0)
            self.slab(u, u + length, w, w + 4, v + 6, "dark_steel")
        elif kind == "tank":
            self.cylinder(u + 0.5, w + 2, 2.2, 0, 0, color, axis="u", v=v + 4, length=length - 1)
            self.box(u + length // 2, u + length // 2 + 1, w + 1.5, w + 2.5, v + 6, v + 7, "dark_steel")
        elif kind == "hopper":
            self.fill(u, u + length, w, w + 4, v + 2, v + 5, color, lambda a, b, y: (np.abs(b - w - 2) > 1) | (a - u < 1) | (u + length - a <= 1) | (y < v + 3))
            self.fill(u + 1, u + length - 1, w + 1, w + 3, v + 3, v + 5, mix("gravel 3, coal_block, cobblestone"), lambda a, b, y: y < v + 4.2 + noise3(a, 0, b, 4, 3))

    def siding(self, points, gauge=3, bed=True):
        """A dead side track along (u, w) points: ballast, sleepers and two rusty rails, flush with the look of the main line. Floor height v = 0."""
        for (a, b), (c, d) in zip(points, points[1:]):
            n = np.hypot(c - a, d - b)
            e = ((c - a) / n, (d - b) / n)
            h = self._h()

            def pos(u, w):
                return (u - a - h) * e[0] + (w - b - h) * e[1], (w - b - h) * e[0] - (u - a - h) * e[1]
            box = (min(a, c) - 4, max(a, c) + 5, min(b, d) - 4, max(b, d) + 5)
            if bed:
                self.fill(*box, -1, 0, B("ballast", layers=10), lambda u, w, v: (np.abs(pos(u, w)[1]) < 3) & (pos(u, w)[0] > -.5) & (pos(u, w)[0] < n + .5))
                self.fill(*box, -2, -1, "ballast", lambda u, w, v: (np.abs(pos(u, w)[1]) < 3) & (pos(u, w)[0] > -.5) & (pos(u, w)[0] < n + .5))
                self.fill(*box, -1, 0, B("old_planks_slab", type="bottom"), lambda u, w, v: (np.abs(pos(u, w)[1]) < 2.4) & (np.mod(pos(u, w)[0], 3) < 1) & (pos(u, w)[0] > -.5) & (pos(u, w)[0] < n + .5))
            self.fill(*box, -1, 0, mix("rusted_panel 3, dark_steel"), lambda u, w, v: (np.abs(np.abs(pos(u, w)[1]) - gauge / 2 + .5) < .55) & (pos(u, w)[0] > -.5) & (pos(u, w)[0] < n + .5))

    def tent(self, u, w, v=0, length=7, width=5, mat="green_wool"):
        """An army tent along +u, open at the near end."""
        half = width / 2
        self.fill(u, u + length, w, w + width, v, v + int(half + 1.5), mat, lambda a, b, y: (np.abs(y - (v + half + 0.6 - np.abs(b - w - half) * 1.05)) < 0.62) | ((u + length - a <= 1) & (y < v + half + 0.6 - np.abs(b - w - half) * 1.05)))
        for a in (u, u + length - 1):
            self.post(a, w + width // 2, v + int(half) + 1, mat="spruce_fence")

    def streetlight(self, u, w, v=0, h=7, look="+w", lit=True, bent=False):
        """A lamp post whose arm reaches out over the road."""
        d = {"+u": (1, 0), "-u": (-1, 0), "+w": (0, 1), "-w": (0, -1)}[look]
        if bent:
            self.line((u, w, v), (u, w, v + h // 2), "pipe_steel")
            self.line((u, w, v + h // 2), (u + d[0] * h // 2, w + d[1] * h // 2, v + 1), "pipe_steel", joined=True)
            return
        arm = 3
        while arm > 1:  # never into the way of the train
            p = self.world(u + d[0] * arm + 0.5 * (not self.square), w + d[1] * arm + 0.5 * (not self.square), v + h - 1)
            c = self.w.col(int(np.floor(p[0])), int(np.floor(p[2])))
            if c < 0 or abs(self.w.side[c]) > 5.6 or p[1] > self.w.rail[c] + 8:
                break
            arm -= 1
        self.line((u, w, v), (u, w, v + h), "pipe_steel")
        self.line((u, w, v + h), (u + d[0] * arm, w + d[1] * arm, v + h), "pipe_steel", joined=True)
        self.lamp(u + d[0] * arm, w + d[1] * arm, v + h - 1, "flood_light", look=look, mode="on" if lit else "off")

    def billboard(self, u, w, v=0, width=9, height=5, up=5, look="-w", text=(), mat="white_concrete"):
        """A large panel on posts, with signs on it."""
        along = look in ("-w", "+w")
        d = (1, 0) if along else (0, 1)
        for k in (1, width - 2):
            self.line((u + d[0] * k, w + d[1] * k, v), (u + d[0] * k, w + d[1] * k, v + up + height - 1), "i_beam_rusted")
        self.wall((u, w), (u + d[0] * (width - 1), w + d[1] * (width - 1)), v + up, v + up + height, mix(f"{mat} 5, light_gray_concrete 4, peeling_plaster 2, rusted_panel 2"), ragged=1.2)
        o = {"-w": (0, -1), "+w": (0, 1), "-u": (-1, 0), "+u": (1, 0)}[look]
        for i, t in enumerate(text):
            self.sign(u + d[0] * (width // 2) + o[0], w + d[1] * (width // 2) + o[1], v + up + height - 2 - i, t, look)

    def barricade(self, p, q, kind="sandbags_barricade", v=0, gap=0.12, rows=1, wire=False):
        """A row of sandbags, concrete barriers or razor wire from block p to q, with gaps."""
        n = max(1, int(np.hypot(q[0] - p[0], q[1] - p[1])))
        turn = np.degrees(np.arctan2(-(q[1] - p[1]), q[0] - p[0])) + 90
        r = self.rng("barricade", p, q)
        for k in range(rows):
            for i in range(n + 1):
                if r.random() > gap * (1 + k):
                    u, w = p[0] + (q[0] - p[0]) * i / n, p[1] + (q[1] - p[1]) * i / n
                    if self.square:
                        u, w = round(u), round(w)
                    self.prop(kind if not (wire and k == rows - 1) else "razor_wire", u, w, v + k, look=turn, variant=None if kind not in CUSTOM or "variants" not in CUSTOM[kind] else int(r.choice([0, 0, 0, 1, 2])) if not (wire and k == rows - 1) else None)
