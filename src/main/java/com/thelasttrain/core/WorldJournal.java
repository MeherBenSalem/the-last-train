package com.thelasttrain.core;

import com.thelasttrain.LastTrain;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

/** Remembers the original block at every place the adventure changes, so chapters can be replayed on an intact map. */
public final class WorldJournal extends SavedData {
    private final Map<BlockPos, BlockState> original = new LinkedHashMap<>();

    public static WorldJournal get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(WorldJournal::new, WorldJournal::read), "lasttrain_journal");
    }

    /** Destroys or changes a block inside a declared destruction zone. Returns false, and changes nothing, outside every zone. */
    public static boolean destroy(ServerLevel level, BlockPos pos, BlockState state) {
        boolean allowed = Anchors.all().stream().anyMatch(a -> a.journalZone() && a.contains(pos.getCenter()));
        if (!allowed) {
            LastTrain.LOG.warn("Refused block change outside every destruction zone at {}", pos);
            return false;
        }
        set(level, pos, state);
        return true;
    }

    /** Scripted, always reversible change such as a gate opening or a lamp switching on. */
    public static void set(ServerLevel level, BlockPos pos, BlockState state) {
        BlockState now = level.getBlockState(pos);
        if (now != state) {
            WorldJournal j = get(level);
            j.original.putIfAbsent(pos.immutable(), now);
            j.setDirty();
            level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
        }
    }

    /** Puts back every changed block whose position matches. */
    public static int restore(ServerLevel level, Predicate<BlockPos> where) {
        WorldJournal j = get(level);
        int[] n = {0};
        j.original.entrySet().removeIf(e -> {
            if (!where.test(e.getKey())) {
                return false;
            }
            level.setBlock(e.getKey(), e.getValue(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
            n[0]++;
            return true;
        });
        j.setDirty();
        return n[0];
    }

    public static int restoreZone(ServerLevel level, String anchor) {
        Anchors.Anchor zone = Anchors.get(anchor);
        return restore(level, p -> zone.contains(p.getCenter()));
    }

    public int size() {
        return original.size();
    }

    private static WorldJournal read(CompoundTag tag, HolderLookup.Provider lookup) {
        WorldJournal j = new WorldJournal();
        for (Tag t : tag.getList("blocks", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            j.original.put(BlockPos.of(c.getLong("p")), NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), c.getCompound("s")));
        }
        return j;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        ListTag list = new ListTag();
        original.forEach((p, s) -> {
            CompoundTag c = new CompoundTag();
            c.putLong("p", p.asLong());
            c.put("s", NbtUtils.writeBlockState(s));
            list.add(c);
        });
        tag.putInt("version", 1);
        tag.put("blocks", list);
        return tag;
    }
}
