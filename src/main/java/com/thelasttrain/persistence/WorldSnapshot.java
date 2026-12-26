package com.thelasttrain.persistence;

import com.thelasttrain.core.CheckpointParticipant;
import com.thelasttrain.core.WorldJournal;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.objects.Object2IntLinkedOpenHashMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The changed blocks of the world. The journal knows what every changed block was; this adds what it had become, so that a checkpoint can put
 * back a half destroyed bridge exactly as it stood. A copy written after every change repairs the journal after a crash, because Minecraft may
 * have saved a chunk with changed blocks and not yet the journal that explains them.
 */
public final class WorldSnapshot implements CheckpointParticipant {
    static final WorldSnapshot INSTANCE = new WorldSnapshot();
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    /** Blocks looked at each tick to learn their present state while their chunk is loaded. */
    private static final int SWEEP = 300;

    private final Long2ObjectLinkedOpenHashMap<BlockState> known = new Long2ObjectLinkedOpenHashMap<>();
    private LongArrayList places = new LongArrayList();
    private int next;
    private int size = -1;

    private WorldSnapshot() {}

    @Override
    public String id() {
        return "world";
    }

    @Override
    public int version() {
        return 1;
    }

    void forget() {
        known.clear();
        places.clear();
        next = 0;
        size = -1;
    }

    /** Remembers present states, so that saving never has to load chunks far behind the train. True when the journal has changed in size. */
    boolean tick(ServerLevel level) {
        int now = WorldJournal.get(level).size();
        boolean changed = now != size;
        if (changed && level.getGameTime() % 40 == 0) {
            size = now;
            places = new LongArrayList();
            journal(level).forEach(t -> places.add(((CompoundTag) t).getLong("p")));
        } else {
            changed = false;
        }
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int i = 0; i < Math.min(SWEEP, places.size()); i++) {
            next = (next + 1) % places.size();
            long p = places.getLong(next);
            at.set(p);
            if (level.isLoaded(at)) {
                known.put(p, level.getBlockState(at));
            }
        }
        return changed;
    }

    private static ListTag journal(ServerLevel level) {
        return WorldJournal.get(level).save(new CompoundTag(), level.registryAccess()).getList("blocks", Tag.TAG_COMPOUND);
    }

    @Override
    public CompoundTag save(ServerLevel level) {
        ListTag blocks = journal(level);
        long[] pos = new long[blocks.size()];
        int[] was = new int[pos.length];
        int[] is = new int[pos.length];
        Object2IntLinkedOpenHashMap<BlockState> palette = new Object2IntLinkedOpenHashMap<>();
        for (int i = 0; i < pos.length; i++) {
            CompoundTag c = blocks.getCompound(i);
            pos[i] = c.getLong("p");
            BlockPos p = BlockPos.of(pos[i]);
            BlockState now = level.isLoaded(p) || !known.containsKey(pos[i]) ? level.getBlockState(p) : known.get(pos[i]);
            known.put(pos[i], now);
            was[i] = palette.computeIfAbsent(NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), c.getCompound("s")), k -> palette.size());
            is[i] = palette.computeIfAbsent(now, k -> palette.size());
        }
        ListTag states = new ListTag();
        palette.keySet().forEach(s -> states.add(NbtUtils.writeBlockState(s)));
        CompoundTag out = new CompoundTag();
        out.put("states", states);
        out.putLongArray("pos", pos);
        out.putIntArray("was", was);
        out.putIntArray("is", is);
        return out;
    }

    private record Change(BlockPos pos, BlockState was, BlockState is) {}

    private static List<Change> read(CompoundTag tag) {
        List<BlockState> states = new ArrayList<>();
        tag.getList("states", Tag.TAG_COMPOUND).forEach(t -> states.add(NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), (CompoundTag) t)));
        long[] pos = tag.getLongArray("pos");
        int[] was = tag.getIntArray("was");
        int[] is = tag.getIntArray("is");
        List<Change> out = new ArrayList<>(pos.length);
        for (int i = 0; i < pos.length; i++) {
            out.add(new Change(BlockPos.of(pos[i]), states.get(was[i]), states.get(is[i])));
        }
        return out;
    }

    /** An empty tag puts back the untouched map. */
    @Override
    public void load(ServerLevel level, CompoundTag tag, int version) {
        WorldJournal.restore(level, p -> true);
        List<Change> changes = read(tag);
        // The original goes in first even where the journal no longer knew about it.
        changes.forEach(c -> level.setBlock(c.pos, c.was, FLAGS));
        changes.forEach(c -> WorldJournal.set(level, c.pos, c.is));
        forget();
        changes.forEach(c -> known.put(c.pos.asLong(), c.is));
    }

    /** Adds what a crash made the journal forget. {@code tag} is the copy written after the last change. Returns how many blocks. */
    static int repairJournal(ServerLevel level, CompoundTag tag) {
        java.util.Set<Long> there = new java.util.HashSet<>();
        journal(level).forEach(t -> there.add(((CompoundTag) t).getLong("p")));
        int n = 0;
        for (Change c : read(tag)) {
            if (!there.contains(c.pos.asLong())) {
                BlockState now = level.getBlockState(c.pos);
                if (now != c.was) {
                    level.setBlock(c.pos, c.was, FLAGS);
                    WorldJournal.set(level, c.pos, now);
                    n++;
                }
            }
        }
        return n;
    }
}
