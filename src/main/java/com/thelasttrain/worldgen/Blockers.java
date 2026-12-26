package com.thelasttrain.worldgen;

import com.thelasttrain.LastTrain;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.core.CheckpointParticipant;
import com.thelasttrain.core.Fx;
import com.thelasttrain.core.FxTarget;
import com.thelasttrain.core.LTSounds;
import com.thelasttrain.core.WorldJournal;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.CarriageDef;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainManager;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * The gates, doors and rubble that block the track. The server decides here; clients only draw what {@link GateBlockEntity} tells them.
 * A gate takes part when its core block stands in the world, or once a mission has used it.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class Blockers extends SavedData {
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    private static final double TRAIN_LENGTH = 4 * CarriageDef.LENGTH + 3 * CarriageDef.GAP;

    private static final class State {
        /** Rubble only: the blocks being cleared, top first. */
        List<BlockPos> heap;
        boolean closed;
        long since;
        /** A mission closed or opened it. Only then does it hold the train. */
        boolean used;
        /** This class set the train's barrier and has to release it. */
        boolean barrier;
        /** Closing was asked for while the train stood in the opening. */
        boolean waiting;
        /** Sound and dust at the end of the movement are still to come. */
        boolean finishing;
        /** What the world shows: a key for the solid cells of a gate, or the number of cleared blocks of rubble. -1 is unknown. */
        int shown = -1;
    }

    /** A block position in track coordinates. */
    private record Cell(BlockPos pos, double left, double up, double forward) {}

    /** Blocks a gate can fill, worked out once. */
    private record Site(BlockPos core, List<Cell> door, List<Cell> frame, List<Cell> rest, List<BlockPos> corners) {}

    private static final Map<String, Site> SITES = new HashMap<>();
    private final Map<String, State> states = new LinkedHashMap<>();

    public static Blockers get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(Blockers::new, Blockers::read), "lasttrain_blockers");
    }

    /** Closes the gate. It becomes solid and stops the train. Does nothing when it is closed already. */
    public static void set(ServerLevel level, String anchor, boolean instant) {
        get(level).change(level, BlockerDef.get(anchor), true, instant);
    }

    /** Opens the gate, or clears the rubble. The train may pass as soon as the opening is wide enough. */
    public static void clear(ServerLevel level, String anchor, boolean instant) {
        get(level).change(level, BlockerDef.get(anchor), false, instant);
    }

    /** True from the moment it is told to close. */
    public static boolean isClosed(ServerLevel level, String anchor) {
        State s = get(level).states.get(anchor);
        return s == null ? BlockerDef.get(anchor).startsClosed() : s.closed || s.waiting;
    }

    /** True when the train fits through. */
    public static boolean isPassable(ServerLevel level, String anchor) {
        BlockerDef d = BlockerDef.get(anchor);
        State s = get(level).states.get(anchor);
        return !isClosed(level, anchor) && (s == null || d.openness(false, s.since, level.getGameTime()) >= d.passableAt());
    }

    private State state(BlockerDef d) {
        return states.computeIfAbsent(d.anchor(), k -> {
            State s = new State();
            s.closed = d.startsClosed();
            s.since = Long.MIN_VALUE / 4;
            return s;
        });
    }

    private void change(ServerLevel level, BlockerDef d, boolean close, boolean instant) {
        State s = state(d);
        setDirty();
        s.used = true;
        long now = level.getGameTime();
        if (s.closed == close && !s.waiting) {
            if (instant) {
                s.since = Math.min(s.since, d.startFrom(close, close ? 0 : 1, now));
                s.finishing = false;
            }
        } else if (close && !instant && trainInside(level, d)) {
            s.waiting = true;
            return;
        } else {
            boolean moves = s.closed != close;
            s.waiting = false;
            if (moves) {
                s.since = d.startFrom(close, instant ? close ? 0 : 1 : d.openness(s.closed, s.since, now), now);
                s.closed = close;
                s.shown = -1;
                s.heap = null;
                s.finishing = !instant;
                if (!instant && !(d.rubble() && close)) {
                    LTSounds.play(level, d.sound(), Anchors.get(d.anchor()).pos().add(0, 3, 0), SoundSource.BLOCKS, 4, 1);
                }
                if (d.rubble() && close) {
                    refill(level, d);
                }
            }
        }
        holdTrain(level, d, s, now);
    }

    private static boolean trainInside(ServerLevel level, BlockerDef d) {
        Train t = TrainManager.get(level).train();
        double at = Anchors.get(d.anchor()).s();
        return t != null && t.route().id().equals("main") && t.s() > at - 2 && t.s() - TRAIN_LENGTH < at + 2;
    }

    private void holdTrain(ServerLevel level, BlockerDef d, State s, long now) {
        Train t = TrainManager.get(level).train();
        if (t == null || !s.used) {
            return;
        }
        if (s.closed && !t.barrierNames().contains(d.anchor())) {
            t.setBarrier(d.anchor());
            s.barrier = true;
            setDirty();
        } else if (!s.closed && s.barrier && d.openness(false, s.since, now) >= d.passableAt()) {
            t.clearBarrier(d.anchor());
            s.barrier = false;
            setDirty();
        }
    }

    @SubscribeEvent
    static void tick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD) {
            Blockers b = get(level);
            for (BlockerDef d : BlockerDef.all().values()) {
                if (Anchors.exists(d.anchor())) {       // a map without this place has no gate there
                    b.tick(level, d);
                }
            }
        }
    }

    private void tick(ServerLevel level, BlockerDef d) {
        State s = states.get(d.anchor());
        long now = level.getGameTime();
        if (s != null) {
            if (s.waiting && !trainInside(level, d)) {
                change(level, d, true, false);
            }
            holdTrain(level, d, s, now);
        }
        Site site = SITES.computeIfAbsent(d.anchor(), k -> survey(d));
        if (!site.corners.stream().allMatch(level::isLoaded)) {
            return;
        }
        BlockState at = level.getBlockState(site.core);
        boolean core = at.is(MapBlocks.get("gate_core"));
        if (s == null) {
            if (!core) {
                return;
            }
            s = state(d);
        }
        float u = d.openness(s.closed, s.since, now);
        if (d.rubble()) {
            clearRubble(level, site, s, u);
        } else {
            if (!core && (at.canBeReplaced() || at.is(MapBlocks.get("gate_solid")))) {
                level.setBlock(site.core, MapBlocks.get("gate_core").defaultBlockState(), FLAGS);
            }
            if (level.getBlockEntity(site.core) instanceof GateBlockEntity e) {
                e.show(d.anchor(), s.closed, s.since);
            }
            fill(level, d, site, s, u);
        }
        if (s.finishing && u == (s.closed ? 0 : 1)) {
            s.finishing = false;
            finish(level, d);
        }
    }

    private static void finish(ServerLevel level, BlockerDef d) {
        Vec3 pos = Anchors.get(d.anchor()).pos();
        if (d.endSound() != null) {
            LTSounds.play(level, d.endSound(), pos.add(0, 2, 0), SoundSource.BLOCKS, 5, 1);
        }
        if (d.endFx() != null) {
            Fx.play(level, d.endFx(), FxTarget.anchor(d.anchor()));
        }
        if (d.shake()) {
            Fx.play(level, "fx.camera_shake", FxTarget.anchor(d.anchor()));
        }
    }

    /** Makes the collision follow the moving parts and pushes out whoever stands in the way. Only fills air; the map's own blocks stay. */
    private static void fill(ServerLevel level, BlockerDef d, Site site, State s, float u) {
        float eased = d.eased(s.closed, u);
        Set<BlockPos> want = new HashSet<>();
        site.frame.forEach(c -> want.add(c.pos));
        for (Cell c : site.door) {
            if (!d.isFree(c.left, c.up, eased)) {
                want.add(c.pos);
            }
        }
        if (u == 1) {
            site.rest.forEach(c -> want.add(c.pos));
        }
        int key = want.hashCode() & Integer.MAX_VALUE;
        if (s.shown == key) {
            return;
        }
        s.shown = key;
        BlockState solid = MapBlocks.get("gate_solid").defaultBlockState();
        List<Cell> filled = new ArrayList<>();
        for (List<Cell> group : List.of(site.frame, site.door, site.rest)) {
            for (Cell c : group) {
                BlockState now = level.getBlockState(c.pos);
                if (want.contains(c.pos)) {
                    if (now.isAir()) {
                        level.setBlock(c.pos, solid, FLAGS);
                        filled.add(c);
                    }
                } else if (now == solid) {
                    level.setBlock(c.pos, Blocks.AIR.defaultBlockState(), FLAGS);
                }
            }
        }
        if (!filled.isEmpty()) {
            pushOut(level, d, u == 1 ? d.rest() : d.solid(), filled);
        }
    }

    private static void pushOut(ServerLevel level, BlockerDef d, AABB volume, List<Cell> filled) {
        Anchors.Anchor a = Anchors.get(d.anchor());
        Vec3 forward = Vec3.directionFromRotation(0, a.yaw());
        AABB all = new AABB(filled.getFirst().pos);
        for (Cell c : filled) {
            all = all.minmax(new AABB(c.pos));
        }
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, all, e -> TrainPhysics.localPosition(e) == null && !e.isSpectator())) {
            if (filled.stream().noneMatch(c -> new AABB(c.pos).intersects(e.getBoundingBox()))) {
                continue;
            }
            double f = e.position().subtract(a.pos()).dot(forward);
            boolean ahead = f > (volume.minZ + volume.maxZ) / 2;
            double to = ahead ? volume.maxZ + 0.75 + e.getBbWidth() / 2 : volume.minZ - 0.75 - e.getBbWidth() / 2;
            Vec3 p = e.position().add(forward.scale(to - f));
            e.teleportTo(p.x, p.y, p.z);
        }
    }

    /** Takes rubble away from the top down while it opens. Leaves nothing in the box. */
    private static void clearRubble(ServerLevel level, Site site, State s, float u) {
        if (s.closed) {
            s.heap = null;
            return;
        }
        if (s.heap == null) {
            s.heap = site.door.stream().map(Cell::pos).filter(p -> !level.getBlockState(p).isAir()).toList();
            s.shown = 0;
        }
        int n = Math.round(s.heap.size() * u);
        for (int i = s.shown; i < n; i++) {
            WorldJournal.set(level, s.heap.get(i), Blocks.AIR.defaultBlockState());
        }
        s.shown = Math.max(s.shown, n);
    }

    private static void refill(ServerLevel level, BlockerDef d) {
        Set<BlockPos> cells = new HashSet<>();
        SITES.computeIfAbsent(d.anchor(), k -> survey(d)).door.forEach(c -> cells.add(c.pos));
        WorldJournal.restore(level, cells::contains);
    }

    private static Site survey(BlockerDef d) {
        Anchors.Anchor a = Anchors.get(d.anchor());
        Vec3 forward = Vec3.directionFromRotation(0, a.yaw());
        Vec3 left = new Vec3(forward.z, 0, -forward.x);
        // Rubble keeps the floor below the rail top. A wall thinner than a block along its normal would have holes on slanted track.
        AABB door = d.rubble() ? new AABB(a.track().minY, 0, a.track().minX - a.s(), a.track().maxY, a.track().maxZ, a.track().maxX - a.s()) : d.solid();
        BlockPos origin = BlockPos.containing(a.pos());
        Site site = new Site(BlockPos.containing(a.pos().add(0, 1, 0)), new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        for (BlockPos p : BlockPos.betweenClosed(origin.offset(-15, -1, -15), origin.offset(15, 16, 15))) {
            Vec3 v = p.getCenter().subtract(a.pos());
            Cell c = new Cell(p.immutable(), v.dot(left), v.y, v.dot(forward));
            Vec3 t = new Vec3(c.left, c.up, c.forward);
            if (c.pos.equals(site.core) && !d.rubble()) {
                continue;
            }
            if (d.frame().stream().anyMatch(b -> b.contains(new Vec3(Math.abs(t.x), t.y, t.z)))) {
                site.frame.add(c);
            } else if (door.contains(t)) {
                site.door.add(c);
            } else if (d.rest() != null && d.rest().contains(t)) {
                site.rest.add(c);
            }
        }
        // Top first, in a scattered order within each layer.
        site.door.sort(Comparator.<Cell>comparingInt(c -> -c.pos.getY()).thenComparingInt(c -> c.pos.hashCode() * 0x9E3779B9));
        for (int x = -15; x <= 15; x += 15) {
            for (int z = -15; z <= 15; z += 15) {
                site.corners.add(origin.offset(x, 0, z));
            }
        }
        return site;
    }

    private static Blockers read(CompoundTag tag, HolderLookup.Provider lookup) {
        Blockers b = new Blockers();
        for (String anchor : tag.getAllKeys()) {
            BlockerDef d = BlockerDef.all().get(anchor);
            if (d != null) {
                CompoundTag c = tag.getCompound(anchor);
                State s = b.state(d);
                s.closed = c.getBoolean("closed");
                s.since = c.getLong("since");
                s.used = c.getBoolean("used");
                s.barrier = c.getBoolean("barrier");
                s.waiting = c.getBoolean("waiting");
            }
        }
        return b;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        states.forEach((anchor, s) -> {
            CompoundTag c = new CompoundTag();
            c.putBoolean("closed", s.closed);
            c.putLong("since", s.since);
            c.putBoolean("used", s.used);
            c.putBoolean("barrier", s.barrier);
            c.putBoolean("waiting", s.waiting);
            tag.put(anchor, c);
        });
        return tag;
    }

    static final CheckpointParticipant PARTICIPANT = new CheckpointParticipant() {
        @Override
        public String id() {
            return "map_blockers";
        }

        @Override
        public int version() {
            return 1;
        }

        @Override
        public CompoundTag save(ServerLevel level) {
            CompoundTag tag = new CompoundTag();
            get(level).states.forEach((anchor, s) -> {
                if (s.used) {
                    tag.putBoolean(anchor, s.closed || s.waiting);
                }
            });
            return tag;
        }

        @Override
        public void load(ServerLevel level, CompoundTag tag, int version) {
            Blockers b = get(level);
            for (BlockerDef d : BlockerDef.all().values()) {
                boolean used = tag.contains(d.anchor());
                if (b.states.containsKey(d.anchor()) || used) {
                    b.change(level, d, used ? tag.getBoolean(d.anchor()) : d.startsClosed(), true);
                    State s = b.state(d);
                    s.used = used;
                    s.shown = -1;
                    s.heap = null;
                    Train t = TrainManager.get(level).train();
                    if (!used && s.barrier && t != null) {
                        t.clearBarrier(d.anchor());
                    }
                    s.barrier &= used;
                }
            }
        }
    };
}
