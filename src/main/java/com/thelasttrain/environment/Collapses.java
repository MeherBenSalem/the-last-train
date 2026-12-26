package com.thelasttrain.environment;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.thelasttrain.LastTrain;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.core.LTSounds;
import com.thelasttrain.core.MissionContext;
import com.thelasttrain.core.WorldJournal;
import com.thelasttrain.railway.RailRoute;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainView;
import com.thelasttrain.train.CarriageDef;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Takes structures apart. A zone is surveyed a few slices per tick, cut into rigid pieces, and the pieces let go one after another. Blocks
 * change through {@link WorldJournal} only; clients draw the falling pieces themselves.
 */
public final class Collapses {
    private static final int SLICES_PER_TICK = 28;
    /** From the locomotive's front to the end of the last carriage. */
    private static final double TRAIN_LENGTH = TrainView.CONSIST.length * (CarriageDef.LENGTH + CarriageDef.GAP);

    private record Pattern(double[] cut, double share, int spread, String order, double push, double lift, double spin, float dust, float shake,
        double minDy, double minSide, int spans, boolean track, boolean repeat, double behind, String sound) {
        static Pattern read(JsonObject o) {
            JsonArray c = o.getAsJsonArray("cut");
            return new Pattern(new double[] {c.get(0).getAsDouble(), c.get(1).getAsDouble(), c.get(2).getAsDouble()}, num(o, "share", 1),
                (int) num(o, "spread", 40), o.get("order").getAsString(), num(o, "push", 0), num(o, "lift", 0), num(o, "spin", 1),
                (float) num(o, "dust", 1), (float) num(o, "shake", 0.5), num(o, "min_dy", -99), num(o, "min_side", 0), (int) num(o, "spans", 1), o.has("track"),
                o.has("repeat"), num(o, "behind", Double.NaN), o.has("sound") ? o.get("sound").getAsString() : "ambient.collapse");
        }

        private static double num(JsonObject o, String key, double fallback) {
            return o.has(key) ? o.get(key).getAsDouble() : fallback;
        }
    }

    private static final Map<String, Pattern> PATTERNS = new HashMap<>();
    private static final int BLOCKS_PER_TICK;

    static {
        JsonObject json = EnvironmentData.load("collapse");
        json.getAsJsonObject("patterns").entrySet().forEach(e -> PATTERNS.put(e.getKey(), Pattern.read(e.getValue().getAsJsonObject())));
        BLOCKS_PER_TICK = json.get("blocks_per_tick").getAsInt();
    }

    private static final class Piece {
        final LongArrayList blocks = new LongArrayList();
        double s;
        double side;
        double dy;
        int at;
    }

    /** One collapse from its survey to its last piece. */
    private final class Job {
        final String key;
        final Anchors.Anchor zone;
        final Pattern pattern;
        final double from;
        final double to;
        /** Without visuals, to reach the state of a checkpoint. */
        final boolean silent;
        int wait;
        double slice;
        int clock;
        final LongOpenHashSet seen = new LongOpenHashSet();
        final Map<Long, Piece> cutting = new HashMap<>();
        List<Piece> pieces;
        boolean heard;

        Job(String key, int wait, boolean silent) {
            String[] k = key.split("#");
            this.key = key;
            this.zone = Anchors.get(k[0]);
            this.pattern = PATTERNS.get(k[1]);
            int index = Integer.parseInt(k[2]);
            AABB t = zone.track();
            double part = t.getXsize() / pattern.spans;
            this.from = pattern.spans > 1 ? t.minX + part * (index - 1) : t.minX;
            this.to = pattern.spans > 1 ? from + part : t.maxX;
            this.wait = wait;
            this.silent = silent;
            this.slice = from;
        }

        /** Returns true when nothing is left to do. */
        boolean tick(ServerLevel level, @Nullable Train train) {
            wait--;
            if (pieces == null) {
                for (int i = 0; i < SLICES_PER_TICK && slice < to; i++, slice += 0.5) {
                    survey(level, slice);
                }
                if (slice >= to) {
                    plan();
                }
                return false;
            }
            if (wait > 0) {
                return false;
            }
            int budget = BLOCKS_PER_TICK;
            for (Iterator<Piece> it = pieces.iterator(); it.hasNext() && budget > 0; ) {
                Piece p = it.next();
                if (!silent && (p.at > clock || !clearOf(p, train))) {
                    continue;
                }
                budget -= p.blocks.size();
                release(level, p);
                it.remove();
            }
            clock++;
            return pieces.isEmpty();
        }

        /** Pieces that would come down on the train wait until its last carriage has passed. */
        private boolean clearOf(Piece p, @Nullable Train train) {
            return Double.isNaN(pattern.behind) || train == null || train.s() - TRAIN_LENGTH > p.s + pattern.behind || train.s() + 60 < p.s;
        }

        private void survey(ServerLevel level, double s) {
            RailRoute route = RailRoute.get(Environment.MAIN_ROUTE);
            Vec3 rail = route.position(s);
            Vec3 left = route.pointAt(s, 1, 0).subtract(rail);
            AABB t = zone.track();
            BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
            for (double side = t.minY; side <= t.maxY; side += 0.5) {
                if (Math.abs(side) < pattern.minSide) {
                    continue;
                }
                for (double dy = Math.max(t.minZ, pattern.minDy); dy <= t.maxZ; dy++) {
                    at.set(Math.floor(rail.x + left.x * side), Math.floor(rail.y + dy), Math.floor(rail.z + left.z * side));
                    BlockState state = level.getBlockState(at);
                    if (state.isAir() || !zone.contains(at.getCenter()) || !seen.add(at.asLong())) {
                        continue;
                    }
                    // Ragged cuts: every block may belong to the neighbouring piece.
                    RandomSource r = RandomSource.create(at.asLong() * 31 + key.hashCode());
                    long a = (long) Math.floor((s - from + r.nextDouble() * 1.6) / pattern.cut[0]);
                    long b = (long) Math.floor((side - t.minY + r.nextDouble() * 1.2) / pattern.cut[1]);
                    long c = (long) Math.floor((dy - t.minZ + r.nextDouble()) / pattern.cut[2]);
                    Piece p = cutting.computeIfAbsent(a << 40 | b << 20 | c, k -> new Piece());
                    if (p.blocks.size() < 1200) {
                        p.blocks.add(at.asLong());
                        p.s += s;
                        p.side += side;
                        p.dy += dy;
                    }
                }
            }
        }

        private void plan() {
            RandomSource random = RandomSource.create(key.hashCode());
            pieces = new ArrayList<>();
            for (Map.Entry<Long, Piece> e : cutting.entrySet()) {
                Piece p = e.getValue();
                int n = p.blocks.size();
                p.s /= n;
                p.side /= n;
                p.dy /= n;
                // Chosen by place, not by order: surveying a zone that has already fallen must not bring down more of it.
                if (RandomSource.create(e.getKey() * 0x9E3779B97F4A7C15L + key.hashCode()).nextDouble() < pattern.share) {
                    pieces.add(p);
                }
            }
            cutting.clear();
            seen.clear();
            Comparator<Piece> order = switch (pattern.order) {
                case "top" -> Comparator.comparingDouble(p -> -p.dy);
                case "along" -> Comparator.comparingDouble(p -> p.s);
                default -> Comparator.comparingInt(p -> p.blocks.getLong(0) == 0 ? 0 : Long.hashCode(p.blocks.getLong(0) * 0x9E3779B97F4A7C15L));
            };
            pieces.sort(order);
            for (int i = 0; i < pieces.size(); i++) {
                pieces.get(i).at = pieces.size() < 2 ? 0 : (int) ((double) i / (pieces.size() - 1) * pattern.spread + random.nextInt(4));
            }
            if (pieces.isEmpty()) {
                LastTrain.LOG.warn("Collapse {} found no blocks to bring down", key);
            }
        }

        private void release(ServerLevel level, Piece p) {
            if (!silent) {
                send(level, p);
                if (!heard) {
                    heard = true;
                    sound(level, this, p);
                }
            }
            BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
            for (int i = 0; i < p.blocks.size(); i++) {
                WorldJournal.destroy(level, at.set(p.blocks.getLong(i)).immutable(), Blocks.AIR.defaultBlockState());
            }
            if (pattern.track) {
                extendGap(p.s - pattern.cut[0] / 2, p.s + pattern.cut[0] / 2, from, to);
            }
        }

        private void send(ServerLevel level, Piece p) {
            int x0 = Integer.MAX_VALUE;
            int y0 = Integer.MAX_VALUE;
            int z0 = Integer.MAX_VALUE;
            for (int i = 0; i < p.blocks.size(); i++) {
                long b = p.blocks.getLong(i);
                x0 = Math.min(x0, BlockPos.getX(b));
                y0 = Math.min(y0, BlockPos.getY(b));
                z0 = Math.min(z0, BlockPos.getZ(b));
            }
            byte[] cells = new byte[p.blocks.size() * 3];
            for (int i = 0; i < p.blocks.size(); i++) {
                long b = p.blocks.getLong(i);
                cells[i * 3] = (byte) (BlockPos.getX(b) - x0);
                cells[i * 3 + 1] = (byte) (BlockPos.getY(b) - y0);
                cells[i * 3 + 2] = (byte) (BlockPos.getZ(b) - z0);
            }
            RandomSource r = level.random;
            RailRoute route = RailRoute.get(Environment.MAIN_ROUTE);
            Vec3 left = route.pointAt(p.s, 1, 0).subtract(route.position(p.s));
            double away = (p.side < 0 ? -1 : 1) * pattern.push * (0.6 + r.nextDouble() * 0.8);
            Vec3 v = new Vec3(left.x * away + r.nextGaussian() * 0.012, pattern.lift * (0.5 + r.nextDouble()), left.z * away + r.nextGaussian() * 0.012);
            Vec3 spin = new Vec3(r.nextGaussian(), r.nextGaussian() * 0.3, r.nextGaussian()).scale(pattern.spin * 0.012);
            PacketDistributor.sendToPlayersInDimension(level, new PiecePayload(new BlockPos(x0, y0, z0), cells, v, spin, pattern.dust * pattern.shake * 2, false));
        }
    }

    private final Environment owner;
    private final List<Job> jobs = new ArrayList<>();
    /** Everything brought down so far, as "zone#pattern#index". */
    private final Set<String> fallen = new LinkedHashSet<>();
    /** When each zone was last heard to break. */
    private final Map<String, Long> heard = new HashMap<>();

    Collapses(Environment owner) {
        this.owner = owner;
    }

    static Set<String> patterns() {
        return PATTERNS.keySet();
    }

    /** {@code trigger_collapse}: {@code zone_anchor}, {@code pattern}, {@code delay_s}, and {@code index} 1 to 4 for {@code span}. */
    static void trigger(MissionContext context, JsonObject p) {
        String zone = p.get("zone_anchor").getAsString();
        String pattern = p.get("pattern").getAsString();
        int index = p.has("index") ? p.get("index").getAsInt() : 0;
        double delay = p.has("delay_s") ? p.get("delay_s").getAsDouble() : 0;
        Environment.get(context.level()).collapses.start(context.level(), zone, pattern, index, (int) (delay * 20));
    }

    /**
     * Brings a zone down. {@code index} selects one of the pattern's spans; 0 is the whole zone. Doing it twice changes nothing,
     * except for patterns marked {@code repeat}, which shake down more each time.
     */
    public void start(ServerLevel level, String zone, String pattern, int index, int delayTicks) {
        Anchors.Anchor a = Anchors.get(zone);
        if (!a.journalZone() || a.track() == null) {
            throw new IllegalArgumentException(zone + " is not a destruction zone");
        }
        Pattern p = PATTERNS.get(pattern);
        if (p == null) {
            throw new IllegalArgumentException("Unknown collapse pattern " + pattern + ", known are " + PATTERNS.keySet());
        }
        if (p.repeat) {
            index = 1;
            while (fallen.contains(zone + "#" + pattern + "#" + index)) {
                index++;
            }
        } else if (index < 0 || index > p.spans) {
            throw new IllegalArgumentException("Pattern " + pattern + " has no part " + index);
        }
        if (index == 0 && p.spans > 1) {
            for (int i = 1; i <= p.spans; i++) {
                start(level, zone, pattern, i, delayTicks);
            }
            return;
        }
        String key = zone + "#" + pattern + "#" + index;
        if (fallen.add(key)) {
            jobs.add(new Job(key, delayTicks, false));
            owner.changed();
        }
    }

    /** The crash comes with the first piece that lets go. Parts of one zone that start together share it. */
    private void sound(ServerLevel level, Job job, Piece first) {
        String group = job.zone.name() + "#" + job.pattern.sound;
        long now = level.getGameTime();
        if (now - heard.getOrDefault(group, -1000L) >= 30) {
            heard.put(group, now);
            LTSounds.play(level, job.pattern.sound, RailRoute.get(Environment.MAIN_ROUTE).pointAt(first.s, first.side, first.dy), SoundSource.BLOCKS, 5, 1);
        }
    }

    void tick(ServerLevel level, @Nullable Train train) {
        jobs.removeIf(j -> j.tick(level, train));
    }

    private void extendGap(double from, double to, double min, double max) {
        double a = Math.max(from, min);
        double b = Math.min(to, max);
        List<EnvironmentState.Gap> gaps = owner.state().gaps;
        for (Iterator<EnvironmentState.Gap> it = gaps.iterator(); it.hasNext(); ) {
            EnvironmentState.Gap g = it.next();
            if (g.from() <= b + 1 && g.to() >= a - 1) {
                a = Math.min(a, g.from());
                b = Math.max(b, g.to());
                it.remove();
            }
        }
        gaps.add(new EnvironmentState.Gap(a, b));
        owner.changed();
    }

    /** Stops everything that is falling, puts back what had not fallen in the saved state, and silently removes what had. */
    void restore(ServerLevel level, CompoundTag saved) {
        jobs.clear();
        PacketDistributor.sendToPlayersInDimension(level, PiecePayload.removeAll());
        for (String zone : fallen.stream().map(k -> k.split("#")[0]).distinct().toList()) {
            WorldJournal.restoreZone(level, zone);
        }
        fallen.clear();
        read(saved);
    }

    void read(CompoundTag tag) {
        for (Tag t : tag.getList("fallen", Tag.TAG_STRING)) {
            String key = t.getAsString();
            String[] k = key.split("#");
            if (k.length == 3 && Anchors.exists(k[0]) && PATTERNS.containsKey(k[1]) && fallen.add(key)) {
                jobs.add(new Job(key, 0, true));
            }
        }
    }

    CompoundTag write() {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        fallen.forEach(k -> list.add(StringTag.valueOf(k)));
        tag.put("fallen", list);
        return tag;
    }

    public boolean busy() {
        return !jobs.isEmpty();
    }
}
