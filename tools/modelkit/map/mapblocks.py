"""The map's blocks for Python tools: states, collision and how large props are laid out. Reads lasttrain/blocks.json, needs nothing else.

    import mapblocks as mb
    mb.properties("sandbags_barricade")          {"facing": [...], "turn": ["0".."3"], "variant": ["0", "1", "2"]}
    mb.default("steel_grating")                  {"half": "top"}
    mb.prop("wrecked_car", yaw=-66)              [((dx, dy, dz), {"facing": "east", "part": "0", "turn": "1"}), ...]
    mb.boxes("ballast", {"layers": "11"})        collision boxes in 1/16 block, [] when nothing blocks the way
    mb.light("tube_light", {"mode": "on"})       13

yaw is Minecraft's: 0 south, 90 west, 180 north, -90 east. It is the way the prop's front looks.
"""
import json
import os

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "../../.."))
DATA = json.load(open(f"{ROOT}/src/main/resources/lasttrain/blocks.json"))
BLOCKS, BLOCKERS = DATA["blocks"], DATA["blockers"]
HORIZONTAL, ALL6, BOOL = ["north", "east", "south", "west"], ["down", "up", "north", "south", "west", "east"], ["true", "false"]
FULL = [[0, 0, 0, 16, 16, 16]]


def properties(name):
    """Every block state property with its allowed values, in the spelling of a world save."""
    b = BLOCKS[name]
    k = b["kind"]
    if k in ("axis", "flat_axis"):
        return {"axis": ["x", "y", "z"] if k == "axis" else ["x", "z"]}
    if k == "stairs":
        return {"facing": HORIZONTAL, "half": ["top", "bottom"], "shape": ["straight", "inner_left", "inner_right", "outer_left", "outer_right"], "waterlogged": BOOL}
    if k == "slab":
        return {"type": ["top", "bottom", "double"], "waterlogged": BOOL}
    if k == "layers":
        return {"layers": [str(i + 1) for i in range(b["layers"])]}
    if k == "pane":
        return {**{d: BOOL for d in HORIZONTAL}, "waterlogged": BOOL}
    if k == "edge":
        return {d: BOOL for d in HORIZONTAL}
    if k in ("pipe", "multiface"):
        return {d: BOOL for d in ALL6}
    if k == "plate":
        return {"half": ["top", "bottom"]}
    if k == "ladder":
        return {"facing": HORIZONTAL, "waterlogged": BOOL}
    if k == "door":
        return {"facing": HORIZONTAL, "half": ["upper", "lower"], "hinge": ["left", "right"], "open": BOOL, "powered": BOOL}
    if k == "mounted":
        return {"facing": ALL6, "mode": ["off", "on", "fault"]}
    if k == "prop":
        p = {"facing": HORIZONTAL}
        if b.get("modes"):
            p["mode"] = ["off", "on", "fault"]
        if b.get("parts", 1) > 1:
            p["part"] = [str(i) for i in range(b["parts"])]
        if b.get("turns"):
            p["turn"] = [str(i) for i in range(4)]
        if b.get("variants"):
            p["variant"] = [str(i) for i in range(b["variants"])]
        return p
    return {}


def default(name):
    d = {k: v[0] for k, v in properties(name).items()}
    d.update({k: "false" for k, v in properties(name).items() if v == BOOL})
    k = BLOCKS[name]["kind"]
    d.update({"axis": {"axis": "y"}, "stairs": {"half": "bottom"}, "slab": {"type": "bottom"}, "door": {"half": "lower"}, "mounted": {"facing": "up", "mode": "on"},
              "layers": {"layers": str(BLOCKS[name].get("layers"))}}.get(k, {}))
    return d


def heading(yaw):
    """(facing, turn) nearest to a yaw."""
    k = round((yaw - 180) / 22.5) % 16
    return HORIZONTAL[k // 4], k % 4


def _spin(x, z, facing):
    return {"north": (x, z), "east": (-z, x), "south": (-x, -z), "west": (z, -x)}[facing]


def _spin_box(b, facing):
    for _ in range(HORIZONTAL.index(facing)):
        b = [16 - b[5], b[1], b[0], 16 - b[2], b[4], b[3]]
    return b


def _cells(name, turn, variant):
    c = BLOCKS[name]["cells"]
    return c[f"{turn}/{variant}" if BLOCKS[name].get("variants") else f"{turn}"]


def prop(name, yaw=180, mode=None, variant=0):
    """All blocks of a prop as [((dx, dy, dz), state), ...], the first one at (0, 0, 0)."""
    b = BLOCKS[name]
    facing, turn = heading(yaw)
    if not b.get("turns"):
        facing, turn = heading(round(yaw / 90) * 90)[0], 0
    out = []
    for i, ((x, y, z), _) in enumerate(_cells(name, turn, variant)):
        s = {"facing": facing}
        if b.get("modes"):
            s["mode"] = mode or "off"
        if b.get("parts", 1) > 1:
            s["part"] = str(i)
        if b.get("turns"):
            s["turn"] = str(turn)
        if b.get("variants"):
            s["variant"] = str(variant)
        dx, dz = _spin(x, z, facing)
        out.append(((dx, y, dz), s))
    return out


def light(name, state):
    b = BLOCKS[name]
    if "light" in b:
        return b["light"]
    if "light_by_mode" in b and int(state.get("part", 0)) <= 1:
        l = b["light_by_mode"]
        return l[min(["off", "on", "fault"].index(state["mode"]), len(l) - 1)]
    return 0


def _stair_boxes(s):
    f, sh = s["facing"], s["shape"]
    step = [[8, 8, 0, 16, 16, 16]] if sh == "straight" else [[8, 8, 0, 16, 16, 8]] if sh == "outer_left" else [[8, 8, 8, 16, 16, 16]] if sh == "outer_right" else \
        [[8, 8, 0, 16, 16, 16], [0, 8, 0, 8, 16, 8]] if sh == "inner_left" else [[8, 8, 0, 16, 16, 16], [0, 8, 8, 8, 16, 16]]
    out = [[0, 0, 0, 16, 8, 16]] + [_spin_box(b, HORIZONTAL[(HORIZONTAL.index(f) + 3) % 4]) for b in step]
    return out if s["half"] == "bottom" else [[b[0], 16 - b[4], b[2], b[3], 16 - b[1], b[5]] for b in out]


def boxes(name, state):
    """Collision boxes of one block."""
    b = BLOCKS[name]
    k = b["kind"]
    if b.get("collision") is False:
        return []
    if k in ("cube", "flat_axis", "invisible"):
        return FULL
    if k == "axis":
        if "shape" not in b:
            return FULL
        return [q if state["axis"] == "y" else [q[0], q[2], 16 - q[4], q[3], q[5], 16 - q[1]] if state["axis"] == "z" else [q[1], q[2], q[0], q[4], q[5], q[3]] for q in b["shape"]]
    if k == "stairs":
        return _stair_boxes(state)
    if k == "slab":
        return {"bottom": [[0, 0, 0, 16, 8, 16]], "top": [[0, 8, 0, 16, 16, 16]], "double": FULL}[state["type"]]
    if k == "layers":
        return [[0, 0, 0, 16, 16 * int(state["layers"]) / b["layers"], 16]]
    side = {"north": [0, 0, 0, 16, 16, 2], "south": [0, 0, 14, 16, 16, 16], "west": [0, 0, 0, 2, 16, 16], "east": [14, 0, 0, 16, 16, 16]}
    if k == "edge":
        return [[*side[d][:4], 24, side[d][5]] for d in HORIZONTAL if state[d] == "true"]
    if k == "pane":
        arm = {"north": [7, 0, 0, 9, 16, 9], "south": [7, 0, 7, 9, 16, 16], "west": [0, 0, 7, 9, 16, 9], "east": [7, 0, 7, 16, 16, 9]}
        return [[7, 0, 7, 9, 16, 9]] + [arm[d] for d in HORIZONTAL if state[d] == "true"]
    if k == "pipe":
        lo, hi = 8 - b["radius"], 8 + b["radius"]
        arm = {"north": [lo, lo, 0, hi, hi, lo], "south": [lo, lo, hi, hi, hi, 16], "west": [0, lo, lo, lo, hi, hi], "east": [hi, lo, lo, 16, hi, hi], "down": [lo, 0, lo, hi, lo, hi], "up": [lo, hi, lo, hi, 16, hi]}
        return [[lo, lo, lo, hi, hi, hi]] + [arm[d] for d in ALL6 if state[d] == "true"]
    if k == "plate":
        t = b["thickness"]
        return [[0, 16 - t, 0, 16, 16, 16] if state["half"] == "top" else [0, 0, 0, 16, t, 16]]
    if k == "ladder":
        return [side[HORIZONTAL[(HORIZONTAL.index(state["facing"]) + 2) % 4]]]
    if k == "door":
        i = HORIZONTAL.index(state["facing"])
        back = HORIZONTAL[(i + 2) % 4] if state["open"] == "false" else HORIZONTAL[(i + (3 if state["hinge"] == "left" else 1)) % 4]
        return [side[back]]
    if k == "mounted":
        q = {"up": lambda b: b, "down": lambda b: [b[0], 16 - b[4], 16 - b[5], b[3], 16 - b[1], 16 - b[2]], "north": lambda b: [b[0], b[2], 16 - b[4], b[3], b[5], 16 - b[1]],
             "south": lambda b: [b[0], b[2], b[1], b[3], b[5], b[4]], "west": lambda b: [16 - b[4], b[2], b[0], 16 - b[1], b[5], b[3]], "east": lambda b: [b[1], b[2], b[0], b[4], b[5], b[3]]}[state["facing"]]
        return [q(b) for b in b["shape"]]
    if k == "prop":
        c = _cells(name, state.get("turn", 0), state.get("variant", 0))
        i = int(state.get("part", 0))
        return [_spin_box(q, state["facing"]) for q in c[i][1]] if i < len(c) else []
    return []


def occludes(name):
    """True when the block hides what is behind it and stops light."""
    b = BLOCKS[name]
    return b["kind"] in ("cube", "flat_axis") or b["kind"] == "axis" and "shape" not in b


if __name__ == "__main__":      # self-check
    n = 0
    for name in BLOCKS:
        d, p = default(name), properties(name)
        assert d.keys() == p.keys() and all(d[k] in p[k] for k in p), name
        boxes(name, d)
        if BLOCKS[name]["kind"] == "prop":
            for y in range(0, 360, 45):
                for at, s in prop(name, y, variant=(BLOCKS[name].get("variants") or 1) - 1):
                    assert all(s[k] in p[k] for k in p), (name, s)
                    assert all(0 <= v <= 16 for q in boxes(name, s) for v in q), name
                    n += 1
    print(len(BLOCKS), "blocks,", n, "prop parts checked")
