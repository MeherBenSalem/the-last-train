package com.thelasttrain.mechanical.client;

import com.thelasttrain.mechanical.WorkPose;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/** What each visible player is doing to the train right now, as told by the server. Kinds are the constants in {@link WorkPose}. */
public final class WorkPoses {
    /** {@code blend} eases in and out so that arms never jump. */
    private static final class Work {
        int kind;
        float blend;
        float before;
        int since;
        int seen;
    }

    private static final Int2ObjectOpenHashMap<Work> WORKING = new Int2ObjectOpenHashMap<>();

    private WorkPoses() {}

    public static void accept(int entity, int kind) {
        if (kind == WorkPose.NONE) {
            Work w = WORKING.get(entity);
            if (w != null) {
                w.seen = -1; // fades out in tick()
            }
            return;
        }
        Work w = WORKING.computeIfAbsent(entity, k -> new Work());
        if (w.kind != kind || w.seen < 0) {
            w.since = 0;
        }
        w.kind = kind;
        w.seen = 0;
    }

    static void tick() {
        WORKING.values().removeIf(w -> {
            w.before = w.blend;
            w.since++;
            w.blend = Mth.clamp(w.blend + (w.seen < 0 ? -0.2F : 0.2F), 0, 1);
            return w.seen < 0 && w.blend == 0 && w.before == 0;
        });
    }

    static void clear() {
        WORKING.clear();
    }

    /** {@link WorkPose#NONE} when the entity is not working. */
    public static int kind(Entity e) {
        Work w = WORKING.get(e.getId());
        return w == null ? WorkPose.NONE : w.kind;
    }

    /** 0 to 1: how far the working pose has been taken up. */
    public static float blend(Entity e, float partialTick) {
        Work w = WORKING.get(e.getId());
        return w == null ? 0 : Mth.lerp(partialTick, w.before, w.blend);
    }

    /** Ticks since this kind of work began. */
    public static float time(Entity e, float partialTick) {
        Work w = WORKING.get(e.getId());
        return w == null ? 0 : w.since + partialTick;
    }

    /** {@link #blend} for one kind of work only. */
    public static float blend(Entity e, int kind, float partialTick) {
        return kind(e) == kind ? blend(e, partialTick) : 0;
    }
}
