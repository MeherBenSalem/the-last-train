"""The block storage of a stretch of the corridor and the writer of a Minecraft 1.21.1 save.

A world holds whole chunk columns, y 0 to 255, in one array. A place is one number: slot << 16 | y << 8 | z & 15 << 4 | x & 15. The columns of
all chunks form flat arrays with the same order, slot << 8 | z & 15 << 4 | x & 15: s, side, dist, rail (rail top), h (terrain surface).
"""
import os
import shutil
import struct
import zlib

import numpy as np

from . import nbt, track
from .states import B, NAMES, PARSED, T, pick

DATA_VERSION = 3955
H = 256
BIOMES = []


def biome_id(name):
    name = name if ":" in name else "minecraft:" + name
    if name not in BIOMES:
        BIOMES.append(name)
    return BIOMES.index(name)


class World:
    def __init__(self, s0, s1, width=track.WIDTH):
        """Allocates every chunk of the corridor between s0 and s1."""
        lo, hi = max(s0, -width), min(s1, track.LENGTH + width)
        line = track.point_at(np.arange(lo, hi + 1, 2.0))[:, [0, 2]]
        c0 = np.floor((line.min(0) - width) / 16).astype(int)
        c1 = np.floor((line.max(0) + width) / 16).astype(int) + 1
        gx, gz = np.meshgrid(np.arange(c0[0], c1[0]), np.arange(c0[1], c1[1]), indexing="ij")
        gx, gz = gx.ravel(), gz.ravel()
        s, _, d = track.nearest(gx * 16 + 8.0, gz * 16 + 8.0)
        near = (d < width + 12) & (s > lo - 12) & (s < hi + 12)
        x = (gx[near][:, None] * 16 + np.arange(256) % 16).ravel()
        z = (gz[near][:, None] * 16 + np.arange(256) // 16).ravel()
        s, side, d = track.nearest(x + 0.5, z + 0.5)
        ok = (d <= width) & (s >= lo - 0.5) & (s <= hi + 0.5)
        keep = ok.reshape(-1, 256).any(1)
        cols = np.repeat(keep, 256)
        self.cx, self.cz = gx[near][keep], gz[near][keep]
        self.n = len(self.cx)
        self.c0 = (int(c0[0]), int(c0[1]))
        self.slot = np.full((c1[0] - c0[0], c1[1] - c0[1]), -1, np.int64)
        self.slot[self.cx - c0[0], self.cz - c0[1]] = np.arange(self.n)
        self.x, self.z = x[cols].astype(np.int32), z[cols].astype(np.int32)
        self.s, self.side, self.dist = (v[cols].astype(np.float32) for v in (s, side, d))
        self.inside = ok[cols]
        self.rail = track.rail_y(self.s).astype(np.float32)
        self.h = np.zeros(self.n * 256, np.float32)
        self.order = np.argsort(self.s, kind="stable")
        self.sorted_s = self.s[self.order]
        self.vox = np.zeros(self.n << 16, np.uint16)
        self.biome = np.zeros((self.n, 16), np.uint8)
        self.nbt = {}  # (x, y, z) -> block entity
        self.window = (s0, s1)

    # ---- places ----

    def col(self, x, z):
        """Column number of block columns; -1 outside."""
        x, z = np.asarray(x), np.asarray(z)
        i, k = (x >> 4) - self.c0[0], (z >> 4) - self.c0[1]
        ok = (i >= 0) & (k >= 0) & (i < self.slot.shape[0]) & (k < self.slot.shape[1])
        s = np.where(ok, self.slot[np.where(ok, i, 0), np.where(ok, k, 0)], -1)
        return np.where(s >= 0, s << 8 | (z & 15) << 4 | (x & 15), -1)

    @staticmethod
    def at(col, y):
        """Voxel number of a column number and a height."""
        return (col >> 8) << 16 | y << 8 | (col & 255)

    def columns(self, s0, s1, side0=-1e9, side1=1e9):
        """Column numbers with their centre in a range of s and side."""
        a, b = np.searchsorted(self.sorted_s, (s0, s1))
        c = self.order[a:b]
        d = self.side[c]
        return c[(d >= side0) & (d < side1) & self.inside[c]]

    def get(self, x, y, z):
        """State numbers; air outside."""
        c, y = np.broadcast_arrays(self.col(x, z), y)
        ok = (c >= 0) & (y >= 0) & (y < H)
        return np.where(ok, self.vox[self.at(np.where(ok, c, 0), np.where(ok, y, 0))], 0)

    def put(self, x, y, z, mat, where=None):
        """Writes a material at places. Places outside the world are skipped."""
        c = self.col(x, z)
        c, x, y, z = np.broadcast_arrays(c, x, y, z)
        ok = (c >= 0) & (y >= 0) & (y < H)
        if where is not None:
            ok = ok & where
        if isinstance(mat, np.ndarray) and mat.ndim:
            mat = np.broadcast_to(mat, ok.shape)[ok].astype(np.uint16)
        if ok.all():
            c, x, y, z = c.ravel(), x.ravel(), y.ravel(), z.ravel()
        else:
            c, x, y, z = c[ok], x[ok], y[ok], z[ok]
        self.vox[self.at(c, y)] = pick(mat, x, y, z)
        return len(c)

    def put_col(self, c, y, mat):
        """The same by column number: c and y broadcast."""
        c, y = np.broadcast_arrays(c, y)
        ok = (y >= 0) & (y < H) & (c >= 0)
        if isinstance(mat, np.ndarray) and mat.ndim:
            mat = np.broadcast_to(mat, ok.shape)[ok].astype(np.uint16)
        c, y = c[ok], y[ok]
        self.vox[self.at(c, y)] = pick(mat, self.x[c], y, self.z[c])

    def place(self, x, y, z, state, **data):
        """One block, with block entity data if given: place(x, y, z, "chest", id="chest", Items=[...])."""
        x, y, z = int(x), int(y), int(z)
        if self.put(np.array([x]), np.array([y]), np.array([z]), B(state)) and data:
            self.nbt[x, y, z] = data

    # ---- saving ----

    def chunk_bytes(self, i, extra=None):
        """Compressed NBT of chunk slot i."""
        vox = self.vox[i << 16:(i + 1) << 16].reshape(16, 4096)
        return zlib.compress(chunk_nbt(int(self.cx[i]), int(self.cz[i]), vox, self.biome[i], extra or []), 4)

    def entities_by_chunk(self):
        out = {}
        for (x, y, z), d in self.nbt.items():
            state = int(self.get(np.array([x]), y, np.array([z]))[0])
            name = PARSED[state][0].split(":")[1]
            kind = d.get("id", name).split(":")[-1]
            if kind not in name and not (kind == "skull" and name.endswith(("head", "skull"))) and not (kind == "hanging_sign" and "sign" in name):
                continue  # something was built over it
            out.setdefault((x >> 4, z >> 4), []).append({**d, "id": "minecraft:" + kind if ":" not in d.get("id", "") else d["id"], "x": x, "y": y, "z": z, "keepPacked": False})
        return out


_STATE_NBT = {}


def _state_nbt(i):
    if i not in _STATE_NBT:
        name, props = PARSED[i]
        _STATE_NBT[i] = nbt.compound({"Name": name, "Properties": props} if props else {"Name": name})
    return _STATE_NBT[i]


def pack(idx, bits):
    """Palette numbers into 64-bit words, no number crosses a word."""
    per = 64 // bits
    n = -(-len(idx) // per)
    v = np.zeros(n * per, np.uint64)
    v[:len(idx)] = idx
    return (v.reshape(n, per) << (np.arange(per, dtype=np.uint64) * np.uint64(bits))).sum(1, dtype=np.uint64).view(np.int64)


def _heights(vox, mask_of):
    """Height above -64 of the first free block, per column."""
    m = mask_of[vox].reshape(256, 256)
    top = 256 - m[::-1].argmax(0)
    return pack(np.where(m.any(0), top + 64, 0).astype(np.uint64), 9)


def chunk_nbt(cx, cz, vox, biome, entities):
    if biome.min() == biome.max():
        bio = nbt.compound({"palette": [BIOMES[biome[0]]]})
    else:
        ids, inv = np.unique(np.tile(biome, 4), return_inverse=True)
        bio = nbt.compound({"palette": [BIOMES[b] for b in ids], "data": pack(inv.astype(np.uint64), max(1, int(len(ids) - 1).bit_length()))})
    sections = [{"Y": nbt.b(y), "block_states": nbt.compound({"palette": [{"Name": "minecraft:air"}]}), "biomes": bio} for y in range(-4, 0)]
    for y in range(16):
        v = vox[y]
        if (v == v[0]).all():
            st = nbt.compound({"palette": [_state_nbt(int(v[0]))]})
        else:
            ids = np.flatnonzero(np.bincount(v))
            inv = np.searchsorted(ids, v).astype(np.uint64)
            st = nbt.compound({"palette": [_state_nbt(int(i)) for i in ids], "data": pack(inv, max(4, int(len(ids) - 1).bit_length()))})
        sections.append({"Y": nbt.b(y), "block_states": st, "biomes": bio})
    sections += [{"Y": nbt.b(y), "block_states": nbt.compound({"palette": [{"Name": "minecraft:air"}]}), "biomes": bio} for y in range(16, 20)]
    flat = vox.ravel()
    fluid = T.fluid > 0
    motion = T.solid | fluid
    leaves = np.array(["_leaves" in n for n in NAMES], bool)
    air = np.arange(len(NAMES)) != 0
    maps = {"MOTION_BLOCKING": motion, "MOTION_BLOCKING_NO_LEAVES": motion & ~leaves, "OCEAN_FLOOR": T.solid, "WORLD_SURFACE": air}
    return nbt.root({"DataVersion": DATA_VERSION, "xPos": cx, "yPos": -4, "zPos": cz, "LastUpdate": nbt.l(0), "InhabitedTime": nbt.l(0), "Status": "minecraft:full",
                     "sections": sections, "block_entities": entities, "Heightmaps": {k: _heights(flat, m) for k, m in maps.items()},
                     "block_ticks": [], "fluid_ticks": [], "PostProcessing": [], "structures": {"starts": {}, "References": {}}})


def write_regions(chunks, folder):
    """chunks: {(cx, cz): compressed bytes}. Writes r.X.Z.mca files."""
    os.makedirs(folder, exist_ok=True)
    regions = {}
    for (cx, cz), data in chunks.items():
        regions.setdefault((cx >> 5, cz >> 5), {})[(cz & 31) << 5 | cx & 31] = data
    for (rx, rz), items in regions.items():
        table, body, at = bytearray(4096), [], 2
        for i in sorted(items):
            d = struct.pack(">IB", len(items[i]) + 1, 2) + items[i]
            n = -(-len(d) // 4096)
            assert n < 256, "chunk larger than 1 MB"
            table[i * 4:i * 4 + 4] = struct.pack(">I", at << 8 | n)
            body.append(d + bytes(n * 4096 - len(d)))
            at += n
        with open(f"{folder}/r.{rx}.{rz}.mca", "wb") as f:
            f.write(bytes(table) + bytes(4096) + b"".join(body))


RULES = {"doDaylightCycle": "false", "doWeatherCycle": "false", "doMobSpawning": "false", "doFireTick": "false", "randomTickSpeed": "0", "mobGriefing": "false", "doTileDrops": "false",
         "doInsomnia": "false", "doPatrolSpawning": "false", "doTraderSpawning": "false", "doWardenSpawning": "false", "disableRaids": "true", "doVinesSpread": "false", "snowAccumulationHeight": "0",
         "spawnRadius": "0", "announceAdvancements": "false", "keepInventory": "true", "waterSourceConversion": "false", "tntExplosionDropDecay": "false", "spawnChunkRadius": "2"}


def write_level(folder, spawn, yaw=0.0, time=13000, name="The Last Train", raining=False):
    """level.dat: empty world around the corridor, no natural spawning, time stands still."""
    void = {"type": "minecraft:flat", "settings": {"biome": "minecraft:the_void", "features": False, "lakes": False, "layers": [{"block": "minecraft:air", "height": 1}], "structure_overrides": []}}
    data = {"DataVersion": DATA_VERSION, "version": 19133, "Version": {"Id": DATA_VERSION, "Name": "1.21.1", "Series": "main", "Snapshot": False},
            "LevelName": name, "GameType": 2, "Difficulty": nbt.b(2), "DifficultyLocked": False, "hardcore": False, "allowCommands": True, "initialized": True, "WasModded": True,
            "SpawnX": int(np.floor(spawn[0])), "SpawnY": int(np.floor(spawn[1] + 0.01)), "SpawnZ": int(np.floor(spawn[2])), "SpawnAngle": nbt.f(yaw), "Time": nbt.l(0), "DayTime": nbt.l(time), "LastPlayed": nbt.l(0),
            "raining": raining, "rainTime": 1000000, "thundering": False, "thunderTime": 1000000, "clearWeatherTime": 0, "GameRules": RULES,
            "WorldGenSettings": {"seed": nbt.l(7), "generate_features": False, "bonus_chest": False, "dimensions": {"minecraft:overworld": {"type": "minecraft:overworld", "generator": void}}}}
    os.makedirs(folder, exist_ok=True)
    nbt.save({"Data": data}, f"{folder}/level.dat")


def new_save(folder):
    """An empty save folder. Refuses to delete anything that is not a save."""
    if os.path.isdir(folder):
        if os.listdir(folder) and not os.path.exists(f"{folder}/level.dat"):
            raise SystemExit(f"{folder} exists and is not a world; not touching it")
        shutil.rmtree(folder)
    os.makedirs(folder)
