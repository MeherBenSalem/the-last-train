"""Every block state the map uses is a small number. B("cracked_concrete") or B("oak_stairs", facing="east") gives it.

Short names look first in lasttrain (blocks.json, made by team map), then in minecraft. A lasttrain block that does not exist yet is replaced by
a vanilla one from FALLBACK, so zones can be written before the block arrives. A wrong name or property stops the build with a clear message.
"""
import difflib
import functools
import json
import os
import re

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "../.."))
VANILLA = json.load(open(f"{HERE}/data/vanilla_blocks.json"))
_path = os.environ.get("MAPKIT_BLOCKS") or f"{ROOT}/src/main/resources/lasttrain/blocks.json"
_data = json.load(open(_path, encoding="utf-8")) if os.path.exists(_path) else {}
CUSTOM, GATES = _data.get("blocks", {}), [k for k, v in _data.get("blockers", {}).items() if v["kind"] == "gate"]

FALLBACK = {
    "ballast": "gravel", "ash_layer": "snow", "rubble_layer": "snow", "cracked_asphalt": "gray_concrete_powder", "asphalt_line": "white_concrete_powder",
    "asphalt_edge": "light_gray_concrete_powder", "scorched_earth": "black_concrete_powder", "dead_soil": "coarse_dirt", "oily_gravel": "gravel", "toxic_soil": "green_terracotta",
    "slag": "magma_block", "cracked_concrete": "light_gray_concrete_powder", "dirty_concrete": "light_gray_concrete", "dark_concrete": "gray_concrete", "broken_concrete": "andesite",
    "sooty_brick": "bricks", "peeling_plaster": "calcite", "lab_tile": "smooth_quartz", "lab_tile_broken": "diorite", "station_floor": "polished_andesite", "rusted_panel": "waxed_weathered_cut_copper",
    "steel_panel": "iron_block", "dark_steel": "netherite_block", "hazard_panel": "yellow_terracotta", "corrugated_steel": "light_gray_terracotta", "corrugated_rust": "brown_terracotta",
    "tread_plate": "polished_deepslate", "container_red": "red_terracotta", "container_blue": "blue_terracotta", "container_green": "green_terracotta", "container_grey": "gray_terracotta",
    "old_planks": "spruce_planks", "scrap_planks": "oak_planks", "infected_flesh": "sculk", "i_beam": "polished_basalt", "i_beam_rusted": "stripped_mangrove_log", "i_beam_yellow": "stripped_bamboo_block",
    "truss": "scaffolding", "creosote_timber": "dark_oak_log", "steel_grating": "spruce_trapdoor", "railing": "iron_bars", "steel_ladder": "ladder", "bunker_door": "iron_door",
    "pipe_steel": "chain", "pipe_rusted": "chain", "pipe_yellow": "chain", "pipe_thin": "chain", "duct": "polished_basalt", "cable_bundle": "chain", "industrial_window": "gray_stained_glass_pane",
    "broken_glass": "iron_bars", "chainlink_fence": "iron_bars", "chainlink_torn": "iron_bars", "emergency_lamp_flicker": "lantern", "emergency_lamp_red": "redstone_torch",
    "warning_beacon_spin": "lantern", "warning_beacon_red": "redstone_torch", "tube_light": "end_rod", "work_light": "lantern", "flood_light": "lantern", "dry_weeds": "dead_bush", "rebar_stubs": "dead_bush",
    "infection_growth": "warped_roots", "infection_tendrils": "hanging_roots", "steel_drum": "cauldron", "supply_crate": "barrel", "gate_core": "air", "gate_solid": "air"}
DECALS = "grime_stain oil_stain scorch_mark rust_stain glass_shards paper_litter dead_ivy moss infection_veins_decal".split()

HORIZONTAL = ("north", "east", "south", "west")
BOOL = ("false", "true")
_NESW = {d: BOOL for d in HORIZONTAL}
_SIX = dict(_NESW, up=BOOL, down=BOOL)


def _custom_props(d):
    """(allowed values, defaults) of a lasttrain block, following worldgen.block.*"""
    k = d["kind"]
    if k in ("stairs", "slab", "ladder", "door"):
        return VANILLA[{"stairs": "oak_stairs", "slab": "oak_slab", "ladder": "ladder", "door": "iron_door"}[k]]
    if k == "layers":
        n = d["layers"]
        return {"layers": [str(i) for i in range(1, n + 1)]}, {"layers": str(n)}
    if k == "axis":
        return {"axis": ["x", "y", "z"]}, {"axis": "y"}
    if k == "flat_axis":
        return {"axis": ["x", "z"]}, {"axis": "x"}
    if k == "plate":
        return {"half": ["top", "bottom"]}, {"half": "top"}
    if k == "edge":
        return _NESW, {a: "false" for a in _NESW}
    if k == "pipe":
        return _SIX, {a: "false" for a in _SIX}
    if k == "multiface":
        return dict(_SIX, waterlogged=BOOL), {a: "false" for a in (*_SIX, "waterlogged")}
    if k == "pane":
        return dict(_NESW, waterlogged=BOOL), {a: "false" for a in (*_NESW, "waterlogged")}
    if k == "mounted":
        return {"facing": ("up", "down", *HORIZONTAL), "mode": d.get("modes", ("off", "on", "fault"))}, {"facing": "up", "mode": "on"}
    if k == "prop":
        p, de = {"facing": HORIZONTAL}, {"facing": "north"}
        for name, count in (("part", d.get("parts", 1)), ("turn", 4 if "turns" in d else 1), ("variant", d.get("variants", 1))):
            if count > 1:
                p[name], de[name] = [str(i) for i in range(count)], "0"
        if "modes" in d:
            p["mode"], de["mode"] = d["modes"], "off"
        return p, de
    return {}, {}


NAMES = ["minecraft:air"]       # id -> "minecraft:oak_log[axis=y]", properties sorted
PARSED = [("minecraft:air", {})]
_IDS = {"minecraft:air": 0}


def definition(full):
    """(allowed, default) properties of a full block name, or None."""
    space, name = full.split(":")
    if space == "minecraft":
        return VANILLA.get(name)
    return _custom_props(CUSTOM[name]) if name in CUSTOM else None


def _full(name):
    if ":" in name:
        if definition(name) is None and name.startswith("lasttrain:"):
            name = name[10:]
        else:
            return name
    if name in CUSTOM:
        return "lasttrain:" + name
    if name in VANILLA:
        return "minecraft:" + name
    base = re.sub("_(stairs|slab)$", "", name)
    if base != name and base in FALLBACK:
        return "minecraft:" + ("cobbled_deepslate" if "dark" in base else "andesite" if "concrete" in base else "brick" if "brick" in base else "spruce" if "plank" in base else "polished_andesite") + name[len(base):]
    if name in FALLBACK:
        return "minecraft:" + FALLBACK[name]
    if name in DECALS or name in KNOWN_PROPS:
        return "minecraft:air"
    near = difflib.get_close_matches(name, [*CUSTOM, *VANILLA, *FALLBACK], 4)
    raise KeyError(f"Unknown block '{name}'. Did you mean: {', '.join(near) or 'nothing similar found'}?")


KNOWN_PROPS = set()  # filled by props of lasttrain when blocks.json is missing


@functools.lru_cache(None)
def _parse(text):
    m = re.fullmatch(r"\s*([a-z0-9_:]+)(?:\[([^\]]*)\])?\s*", text)
    if not m:
        raise ValueError(f"Not a block: '{text}'")
    props = dict(p.split("=") for p in re.split(r"\s*,\s*", m.group(2).strip()) if p) if m.group(2) else {}
    return m.group(1), props


@functools.lru_cache(None)
def _make(name, props):
    full = _full(name)
    replaced = name.split(":")[-1] not in full
    allowed, default = definition(full) or ({}, {})
    out = dict(default)
    for k, v in props:
        v = str(v).lower()
        if k not in allowed or v not in allowed[k]:
            if replaced:  # a stand-in has other properties
                continue
            raise KeyError(f"{full} has no {k}={v}. It has: " + ("; ".join(f"{a}={'|'.join(b)}" for a, b in allowed.items()) or "no properties"))
        out[k] = v
    if full == "minecraft:snow" and replaced:
        out["layers"] = dict(props).get("layers", "4")
    if full.endswith("_leaves"):
        out["persistent"] = "true"
    key = full + ("[" + ",".join(f"{k}={out[k]}" for k in sorted(out)) + "]" if out else "")
    i = _IDS.get(key)
    if i is None:
        i = _IDS[key] = len(NAMES)
        NAMES.append(key)
        PARSED.append((full, out))
    return i


def B(block, **props):
    """Number of a block state. Accepts a number, "name", "name[prop=value]" and properties as keywords."""
    if isinstance(block, (int, np.integer)):
        if not props:
            return int(block)
        full, have = PARSED[block]
        return _make(full, tuple(sorted({**have, **props}.items())))
    name, have = _parse(block)
    return _make(name, tuple(sorted({**have, **{k: str(v).lower() for k, v in props.items()}}.items())))


def S(i):
    """Text of a block state number."""
    return NAMES[int(i)]


def has(name):
    """True when a lasttrain block exists and is not replaced by a stand-in."""
    return name in CUSTOM


def find_blocks(text="", kind=None, group=None):
    """Names of the map's own blocks, with their description: find_blocks("concrete"), find_blocks(kind="prop")."""
    return {k: v.get("about", "") for k, v in CUSTOM.items() if text in k and kind in (None, v["kind"]) and group in (None, v["group"])}


# ---- physical traits, as arrays indexed by state number ----

NOCOLL = re.compile(r"(air|cave_air|void_air|light|structure_void|.*_sapling|(wall_|soul_|soul_wall_|redstone_|redstone_wall_)?torch|.*_sign|.*_banner|.*_button|.*_pressure_plate|lever|vine|.*_vines(_plant)?"
                    r"|short_grass|tall_grass|fern|large_fern|dead_bush|cobweb|fire|soul_fire|water|lava|(.*_)?rail|redstone_wire|tripwire|tripwire_hook|sugar_cane|kelp|kelp_plant|seagrass|tall_seagrass"
                    r"|glow_lichen|sculk_vein|hanging_roots|(crimson|warped|mangrove)_roots|(crimson|warped)_fungus|(brown|red)_mushroom|nether_sprouts|spore_blossom|sweet_berry_bush|wheat|carrots|potatoes|beetroots"
                    r"|dandelion|poppy|blue_orchid|allium|azure_bluet|.*_tulip|oxeye_daisy|cornflower|lily_of_the_valley|wither_rose|torchflower|sunflower|lilac|rose_bush|peony|pitcher_plant|pink_petals|small_dripleaf"
                    r"|.*_coral(_fan|_wall_fan)?|nether_portal|frogspawn|string|bubble_column|repeater_x)")
PARTIAL = re.compile(r".*(glass|_pane|leaves|_stairs|_slab|_wall|fence|_door|trapdoor|iron_bars|chain|lantern|candle|carpet|ladder|chest|bed|_head|_skull|cauldron|anvil|hopper|brewing|campfire|end_rod|rod$|pot$|potted|scaffolding|farmland|dirt_path|snow$|cake|conduit"
                     r"|bamboo$|cactus|dripstone$|repeater|comparator|daylight|lectern|enchanting|grindstone|stonecutter|bell|composter|azalea|moss_carpet|dripleaf|egg|amethyst_(cluster|bud)|_bud|cluster|slime_block|honey_block|ice$|spawner|beacon|shulker|piston_head|sculk_sensor|sculk_shrieker|decorated_pot|lily_pad|sea_pickle|grate|vault|mangrove_roots|cocoa|end_portal_frame|barrier|heavy_core|chorus.*|turtle.*|sniffer.*|lightning_rod|crafter_x).*")
LIGHTS = {"torch": 14, "wall_torch": 14, "soul_torch": 10, "soul_wall_torch": 10, "redstone_torch": 7, "redstone_wall_torch": 7, "lantern": 15, "soul_lantern": 10, "glowstone": 15, "sea_lantern": 15, "shroomlight": 15,
          "fire": 15, "soul_fire": 10, "lava": 15, "magma_block": 3, "end_rod": 14, "jack_o_lantern": 15, "beacon": 15, "ochre_froglight": 15, "verdant_froglight": 15, "pearlescent_froglight": 15, "crying_obsidian": 10,
          "glow_lichen": 7, "sculk_catalyst": 6, "amethyst_cluster": 5, "conduit": 15, "enchanting_table": 7, "ender_chest": 7}


def _traits(full, p):
    """(solid, opaque, light, top, bottom, fluid)"""
    space, n = full.split(":")
    light = 0
    if space == "lasttrain":
        d = CUSTOM[n]
        k = d["kind"]
        light = d.get("light", 0)
        if "light_by_mode" in d:
            light = d["light_by_mode"][list(d["modes"]).index(p["mode"])]
        solid = d.get("collision", True)
        top, bottom, opaque = 1.0, 0.0, k in ("cube", "flat_axis") or n == "creosote_timber"
        if k == "layers":
            top = int(p["layers"]) / d["layers"]
            opaque = top == 1
        elif k == "slab":
            top, bottom, opaque = {"top": (1, .5, False), "bottom": (.5, 0, False), "double": (1, 0, True)}[p["type"]]
        elif k == "plate":
            top, bottom = (1, .875) if p["half"] == "top" else (.125, 0)
        elif k == "edge":
            top = 1.5
        elif k == "door":
            solid = p["open"] == "false"
        elif k == "prop" and "cells" in d:
            cells = d["cells"].get("0" if "turn" not in p else p["turn"]) or d["cells"].get(f"{p.get('turn', 0)}/{p.get('variant', 0)}")
            boxes = cells[min(int(p.get("part", 0)), len(cells) - 1)][1] if cells else []
            solid = solid and bool(boxes)
            top = max((b[4] for b in boxes), default=0) / 16
            bottom = min((b[1] for b in boxes), default=0) / 16
            if n == "corrugated_sheet":  # hangs on one side of its block
                top = 1.0
        elif k == "mounted":
            solid, top = False, .6
        elif k == "ladder":
            solid = False
        elif k in ("gate_core", "invisible"):
            solid = k == "invisible"
        return solid, opaque, light, top, bottom, 0
    if n in ("water", "lava"):
        return False, False, LIGHTS.get(n, 0), .9, 0, 1 if n == "water" else 2
    solid = not NOCOLL.fullmatch(n)
    opaque = solid and not PARTIAL.fullmatch(n)
    if n in ("snow_block", "powder_snow_x"):
        opaque = True
    top, bottom = (1.0 if solid else 0.0), 0.0
    light = LIGHTS.get(n, 0)
    if n == "light":
        light = int(p["level"])
    if n in ("campfire", "soul_campfire", "furnace", "blast_furnace", "smoker") and p.get("lit") == "true":
        light = 15 if n == "campfire" else 10 if n == "soul_campfire" else 13
    if (n == "redstone_lamp" or "copper_bulb" in n) and p.get("lit") == "true":
        light = 15 if n == "redstone_lamp" or n in ("copper_bulb", "waxed_copper_bulb") else 12 if "exposed" in n else 8 if "weathered" in n else 4
    if n in ("redstone_torch", "redstone_wall_torch") and p.get("lit") == "false":
        light = 0
    if n.endswith("candle") and p.get("lit") == "true":
        light = 3 * int(p.get("candles", 1))
    if n.endswith("_slab"):
        top, bottom, opaque = {"top": (1, .5, False), "bottom": (.5, 0, False), "double": (1, 0, True)}[p["type"]]
    elif n == "snow":
        top = (int(p["layers"]) - 1) / 8
        solid, opaque = top > 0, p["layers"] == "8"
    elif n.endswith(("_fence", "_wall", "fence_gate")) and not n.startswith("lasttrain"):
        top = 1.5
    elif n.endswith("trapdoor"):
        top, bottom = (1, 0) if p["open"] == "true" else (.1875, 0) if p["half"] == "bottom" else (1, .8125)
    elif n.endswith("_door"):
        solid = p["open"] == "false"
    elif n == "ladder":
        solid = False
    elif n.endswith("carpet"):
        top = .0625
    elif n.endswith(("chest", "farmland")):
        top = .875
    elif n == "dirt_path":
        top = .9375
    elif n.endswith("_bed"):
        top = .5625
    elif "campfire" in n:
        top = .4375
    elif n.endswith(("_head", "_skull", "flower_pot", "candle", "lantern")) or n.startswith("potted"):
        top = .5
    return solid, opaque, light, top, bottom, 0


class _Traits:
    """T.solid[ids], T.opaque[ids], T.light[ids], T.top[ids], T.bottom[ids], T.fluid[ids], T.climb[ids]. Grows with the state list."""
    n = 0

    def _grow(self):
        rows = [_traits(*PARSED[i]) for i in range(self.n, len(NAMES))]
        cols = list(zip(*rows))
        for name, col, kind in zip(("solid", "opaque", "light", "top", "bottom", "fluid"), cols, (bool, bool, np.uint8, np.float32, np.float32, np.uint8)):
            new = np.array(col, kind)
            self.__dict__["_" + name] = np.concatenate([self.__dict__["_" + name], new]) if self.n else new
        climb = np.array([bool(re.search("ladder|vine|scaffolding", NAMES[i])) for i in range(self.n, len(NAMES))], bool)
        self._climb = np.concatenate([self._climb, climb]) if self.n else climb
        self.n = len(NAMES)

    def __getattr__(self, name):
        if name.startswith("_"):
            raise AttributeError(name)
        if self.n < len(NAMES):
            self._grow()
        return self.__dict__["_" + name]


T = _Traits()


def where_name(pattern):
    """Boolean array by state number: does the block name (without its properties) match the regular expression?"""
    r = re.compile(pattern)
    return np.array([bool(r.search(n.split("[")[0])) for n in NAMES], bool)


# ---- materials ----

class Mix:
    """A material of several blocks in patches. Which block a place gets depends only on the place, so every build is the same."""

    def __init__(self, parts, scale=5.0, grain=0.45, seed=0):
        from .noise import noise3, rnd
        if isinstance(parts, str):
            parts = [(m.group(1), float(m.group(2) or 1)) for m in re.finditer(r"([a-z_:][a-z0-9_:]*(?:\[[^\]]*\])?)(?:\s+([\d.]+))?\s*(?:,|$)", parts.strip())]
        elif isinstance(parts, dict):
            parts = list(parts.items())
        else:
            parts = [(p, 1) if not isinstance(p, tuple) else p for p in parts]
        self.ids = np.array([B(p) for p, _ in parts], np.uint16)
        self.scale, self.grain, self.seed = scale, grain, seed
        r = np.random.default_rng(1)
        q = r.uniform(0, 4000, (3, 6000))
        w = np.cumsum([w for _, w in parts])
        self.edges = np.quantile(noise3(*q, scale, seed) + grain * (rnd(*q.astype(np.int64), seed + 7) * 2 - 1), w[:-1] / w[-1])

    def pick(self, x, y, z):
        from .noise import noise3, rnd
        if len(self.ids) == 1:
            return np.broadcast_to(self.ids[0], np.shape(x))
        x, y, z = np.broadcast_arrays(x, y, z)
        v = noise3(x, y, z, self.scale, self.seed) + self.grain * (rnd(x, y, z, self.seed + 7) * 2 - 1)
        return self.ids[np.searchsorted(self.edges, v)]


@functools.lru_cache(None)
def mix(parts, scale=5.0, grain=0.45, seed=0):
    """mix("cracked_concrete 5, dark_concrete 2, broken_concrete"): blocks with shares. scale = size of the patches, grain = single stray blocks."""
    return Mix(parts, scale, grain, seed)


# ready-made materials, usable by name wherever a material is asked for
RECIPES = {
    "rubble": "broken_concrete 4, cobblestone 3, sooty_brick 2, gravel 2, cracked_concrete 2, dirty_concrete",
    "brick_rubble": "sooty_brick 5, bricks 2, broken_concrete 2, gravel 2, coarse_dirt",
    "worn_concrete": "dirty_concrete 5, cracked_concrete 3, dark_concrete, broken_concrete",
    "worn_brick": "sooty_brick 7, bricks 1, cracked_concrete",
    "worn_steel": "steel_panel 4, rusted_panel 3, dark_steel",
    "worn_sheet": "corrugated_steel 3, corrugated_rust 4",
    "yard": "oily_gravel 4, gravel 2, cracked_concrete, dead_soil",
    "burnt": "scorched_earth 5, coarse_dirt, black_concrete_powder, dead_soil 2",
    "dead_ground": "dead_soil 6, coarse_dirt 2, rooted_dirt, oily_gravel",
    "toxic": "toxic_soil 4, dead_soil 2, moss_block, mud 2",
    "scrap": "rusted_panel 3, dark_steel 2, corrugated_rust 2, coarse_dirt, iron_bars",
    "salt": "smooth_sandstone 3, white_concrete_powder 2, sand 2, calcite",
}


def pick(mat, x, y, z):
    """State numbers of a material at places. A material is a number, a name, a mix, a list (single random blocks) or a function of x, y, z."""
    if isinstance(mat, Mix):
        return mat.pick(x, y, z)
    if isinstance(mat, str):
        mat = RECIPES.get(mat, mat)
        return mix(mat).pick(x, y, z) if "," in mat.split("[")[0] or "], " in mat else B(mat)
    if isinstance(mat, (list, tuple)):
        from .noise import rnd
        ids = np.array([B(m) for m in mat], np.uint16)
        return ids[(rnd(x, y, z, 11) * len(ids)).astype(int)]
    return mat(x, y, z) if callable(mat) else mat
