package com.thelasttrain.worldgen;

import com.thelasttrain.LastTrain;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.core.CheckpointParticipant;
import com.thelasttrain.core.WorldJournal;
import com.thelasttrain.worldgen.block.PropBlock;
import com.thelasttrain.worldgen.block.PropMode;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Switches consoles, levers, generators, lockers and lamps near an anchor. An area may be far larger than what is loaded (a whole tunnel),
 * so the orders are remembered and carried out on each chunk when it loads.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class WorldProps extends SavedData {
    private static final int CHUNKS_PER_TICK = 24;

    private record Order(String anchor, double radius, PropMode mode) {
        boolean touches(ChunkPos c) {
            Vec3 p = Anchors.get(anchor).pos();
            double x = Math.clamp(p.x, c.getMinBlockX(), c.getMaxBlockX() + 1);
            double z = Math.clamp(p.z, c.getMinBlockZ(), c.getMaxBlockZ() + 1);
            return (x - p.x) * (x - p.x) + (z - p.z) * (z - p.z) <= radius * radius;
        }
    }

    private final List<Order> orders = new ArrayList<>();
    private final Set<ChunkPos> waiting = new LinkedHashSet<>();

    public static WorldProps get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(WorldProps::new, WorldProps::read), "lasttrain_props");
    }

    /** Switches every block with a mode whose centre lies within {@code radius} of the anchor, including all other blocks of the same prop. */
    public static void set(ServerLevel level, String anchor, double radius, PropMode mode) {
        WorldProps w = get(level);
        Order order = new Order(Anchors.get(anchor).name(), radius, mode);
        w.orders.removeIf(o -> o.anchor.equals(order.anchor) && o.radius <= radius);
        w.orders.add(order);
        w.setDirty();
        ChunkPos.rangeClosed(new ChunkPos(BlockPos.containing(Anchors.get(anchor).pos())), (int) Math.ceil(radius / 16) + 1).filter(order::touches).forEach(c -> {
            LevelChunk chunk = level.getChunkSource().getChunkNow(c.x, c.z);
            if (chunk != null) {
                apply(level, chunk, order);
            }
        });
    }

    private static void apply(ServerLevel level, LevelChunk chunk, Order order) {
        Vec3 centre = Anchors.get(order.anchor).pos();
        LevelChunkSection[] sections = chunk.getSections();
        List<BlockPos> found = new ArrayList<>();
        for (int i = 0; i < sections.length; i++) {
            int y0 = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
            if (y0 > centre.y + order.radius || y0 + 16 < centre.y - order.radius || sections[i].hasOnlyAir() || !sections[i].maybeHas(s -> s.hasProperty(PropBlock.MODE))) {
                continue;
            }
            for (int n = 0; n < 4096; n++) {
                int x = n & 15;
                int z = n >> 4 & 15;
                int y = n >> 8;
                if (sections[i].getBlockState(x, y, z).hasProperty(PropBlock.MODE)) {
                    BlockPos p = new BlockPos(chunk.getPos().getMinBlockX() + x, y0 + y, chunk.getPos().getMinBlockZ() + z);
                    if (p.getCenter().distanceToSqr(centre) <= order.radius * order.radius) {
                        found.add(p);
                    }
                }
            }
        }
        for (BlockPos p : found) {
            BlockState s = level.getBlockState(p);
            if (s.getBlock() instanceof PropBlock prop) {
                prop.parts(p, s, (q, part) -> {
                    if (level.isLoaded(q) && level.getBlockState(q) == part) {
                        WorldJournal.set(level, q, PropBlock.withMode(part, order.mode));
                    }
                });
            } else {
                WorldJournal.set(level, p, PropBlock.withMode(s, order.mode));
            }
        }
    }

    @SubscribeEvent
    static void loaded(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD && !event.isNewChunk()) {
            // Blocks must not change while the chunk is still being put in place, nor saved data be read from another thread.
            ChunkPos c = event.getChunk().getPos();
            level.getServer().execute(() -> {
                WorldProps w = get(level);
                if (w.orders.stream().anyMatch(o -> o.touches(c))) {
                    w.waiting.add(c);
                }
            });
        }
    }

    @SubscribeEvent
    static void tick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD) {
            WorldProps w = get(level);
            var it = w.waiting.iterator();
            for (int i = 0; i < CHUNKS_PER_TICK && it.hasNext(); i++) {
                ChunkPos c = it.next();
                it.remove();
                LevelChunk chunk = level.getChunkSource().getChunkNow(c.x, c.z);
                if (chunk != null) {
                    w.orders.stream().filter(o -> o.touches(c)).forEach(o -> apply(level, chunk, o));
                }
            }
        }
    }

    private static WorldProps read(CompoundTag tag, HolderLookup.Provider lookup) {
        WorldProps w = new WorldProps();
        w.orders.addAll(orders(tag));
        return w;
    }

    private static List<Order> orders(CompoundTag tag) {
        List<Order> out = new ArrayList<>();
        for (Tag t : tag.getList("orders", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) t;
            if (Anchors.exists(c.getString("anchor"))) {
                out.add(new Order(c.getString("anchor"), c.getDouble("radius"), PropMode.byName(c.getString("mode"))));
            }
        }
        return out;
    }

    private CompoundTag write(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Order o : orders) {
            CompoundTag c = new CompoundTag();
            c.putString("anchor", o.anchor);
            c.putDouble("radius", o.radius);
            c.putString("mode", o.mode.getSerializedName());
            list.add(c);
        }
        tag.put("orders", list);
        return tag;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        return write(tag);
    }

    static final CheckpointParticipant PARTICIPANT = new CheckpointParticipant() {
        @Override
        public String id() {
            return "map_props";
        }

        @Override
        public int version() {
            return 1;
        }

        @Override
        public CompoundTag save(ServerLevel level) {
            return get(level).write(new CompoundTag());
        }

        @Override
        public void load(ServerLevel level, CompoundTag tag, int version) {
            WorldProps w = get(level);
            List<Order> now = orders(tag);
            if (!now.equals(w.orders)) {        // back to how the map was built, then everything the checkpoint knows
                // Only near earlier orders (a prop may reach a few blocks out): looking at a block loads its chunk.
                WorldJournal.restore(level, p -> w.orders.stream().anyMatch(o -> p.getCenter().distanceToSqr(Anchors.get(o.anchor).pos()) < (o.radius + 8) * (o.radius + 8))
                    && level.getBlockState(p).hasProperty(PropBlock.MODE));
            }
            w.orders.clear();
            now.forEach(o -> set(level, o.anchor, o.radius, o.mode));
            w.setDirty();
        }
    };
}
