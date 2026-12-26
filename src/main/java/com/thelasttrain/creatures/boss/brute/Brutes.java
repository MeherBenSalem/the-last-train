package com.thelasttrain.creatures.boss.brute;

import com.thelasttrain.LastTrain;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.core.CheckpointParticipant;
import com.thelasttrain.core.Fx;
import com.thelasttrain.core.FxTarget;
import com.thelasttrain.core.LTSounds;
import com.thelasttrain.creatures.boss.BossModule;
import com.thelasttrain.creatures.boss.Harm;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

/** Keeps the one Brute of a level: brings it, brings it back after its chunk was unloaded or a checkpoint was restored, and shows its health. */
public final class Brutes extends SavedData {
    private final ServerLevel level;
    private final ServerBossEvent bar = new ServerBossEvent(Component.translatable("entity.lasttrain.brute"), BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.NOTCHED_6);
    @Nullable
    private BruteEntity entity;
    private boolean here;
    private String tag = "brute";
    private String arena = "";
    private Vec3 home = Vec3.ZERO;
    private CompoundTag last = new CompoundTag();

    private Brutes(ServerLevel level) {
        this.level = level;
    }

    public static Brutes get(ServerLevel level) {
        ServerLevel over = level.getServer().overworld();
        return over.getDataStorage().computeIfAbsent(new Factory<>(() -> new Brutes(over), (t, lookup) -> {
            Brutes b = new Brutes(over);
            b.read(t);
            return b;
        }), "lasttrain_brute");
    }

    @Nullable
    public BruteEntity entity() {
        return entity;
    }

    /** 1 armoured, 2 angry, 3 desperate, 0 not there. */
    public int phase() {
        return entity == null || !entity.isAlive() ? 0 : entity.phase();
    }

    public void phase(int phase) {
        if (entity != null) {
            entity.forcePhase(phase);
        }
    }

    /** @param arena where it fights and what it may break; null: 40 blocks around, and it breaks nothing */
    public void spawn(Anchors.Anchor at, @Nullable Anchors.Anchor arena, String tag, boolean plates) {
        spawn(at.pos(), at.yaw(), arena, tag, plates);
    }

    /** @param plates false: it has lost them in an earlier fight */
    public void spawn(Vec3 at, float yaw, @Nullable Anchors.Anchor arena, String tag, boolean plates) {
        clear();
        this.tag = tag;
        this.arena = arena == null ? "" : arena.name();
        home = at;
        last = new CompoundTag();
        last.putFloat("yaw", yaw);
        last.putBoolean("bare", !plates);
        last.putDouble("x", at.x);
        last.putDouble("y", at.y);
        last.putDouble("z", at.z);
        here = true;
        LastTrain.LOG.info("Brute: sent to {}, arena {}, tag {}{}", text(at), this.arena.isEmpty() ? "none" : this.arena, tag,
            level.isPositionEntityTicking(BlockPos.containing(at)) ? "" : ", waits until somebody is near");
        bring();
        setDirty();
    }

    /** Puts it into the world as soon as its place is loaded: with a roar the first time, as it was after that. */
    private void bring() {
        Vec3 at = new Vec3(last.getDouble("x"), last.getDouble("y"), last.getDouble("z"));
        if (!level.isPositionEntityTicking(BlockPos.containing(at))) {
            return;
        }
        BruteEntity b = new BruteEntity(BossModule.BRUTE.get(), level);
        b.addTag("lt." + tag);
        b.settle(arena.isEmpty() ? null : Anchors.get(arena), home, Harm.crew(level));
        b.moveTo(at.x, at.y, at.z, last.getFloat("yaw"), 0);
        b.setYBodyRot(b.getYRot());
        b.setYHeadRot(b.getYRot());
        if (last.contains("health")) {
            b.restore(last);
        } else {
            if (last.getBoolean("bare")) {
                b.bare();
            }
            b.start();
        }
        entity = b;
        boolean added = level.addFreshEntity(b);
        StringBuilder people = new StringBuilder();
        for (ServerPlayer p : level.players()) {
            people.append(' ').append(p.getScoreboardName()).append(' ').append(Math.round(p.distanceTo(b))).append(" m").append(b.prey(p) ? "," : " (not in its arena),");
        }
        LastTrain.LOG.info("Brute: {} at {}, room for its body: {}, players:{}", added ? "here" : "REFUSED by the level", text(at), level.noCollision(b, b.getBoundingBox().deflate(0.3)), people);
    }

    static String text(Vec3 p) {
        return String.format(Locale.ROOT, "%.1f %.1f %.1f", p.x, p.y, p.z);
    }

    public void clear() {
        here = false;
        if (entity != null) {
            BruteEntity was = entity;
            entity = null;
            LastTrain.LOG.info("Brute: taken away at {}", was.where());
            was.discard();
        }
        bar.removeAllPlayers();
        setDirty();
    }

    void died(BruteEntity b) {
        if (b == entity) {
            here = false;
            bar.removeAllPlayers();
            setDirty();
        }
    }

    /** A mission, a command or the end of its corpse took it away. */
    void removed(BruteEntity b) {
        if (b == entity) {
            entity = null;
            LastTrain.LOG.info("Brute: gone from {}", b.where());
            here = false;
            bar.removeAllPlayers();
            setDirty();
        }
    }

    public void tick() {
        if (!here) {
            return;
        }
        if (entity == null || entity.isRemoved()) {
            bring();
            return;
        }
        if (level.getGameTime() % 10 == 0) {
            last = entity.state();
            setDirty();
            bar.setProgress(Math.clamp(entity.getHealth() / entity.getMaxHealth(), 0, 1));
            for (ServerPlayer p : level.players()) {
                if (p.distanceToSqr(entity) < 70 * 70) {
                    bar.addPlayer(p);
                } else {
                    bar.removePlayer(p);
                }
            }
        }
    }

    // ------------------------------------------------------------------ effects that only the server knows about

    static void ring(ServerLevel level, Vec3 at, double radius) {
        CompoundTag p = new CompoundTag();
        p.putFloat("radius", (float) radius);
        Fx.play(level, "fx.ground_shockwave", FxTarget.world(at.add(0, 0.1, 0)), p);
    }

    static void smashed(ServerLevel level, Vec3 at) {
        CompoundTag p = new CompoundTag();
        p.putFloat("scale", 2.2F);
        p.putFloat("count", 1.6F);
        Fx.play(level, "fx.dust_cloud", FxTarget.world(at), p);
        CompoundTag s = new CompoundTag();
        s.putFloat("strength", 0.7F);
        s.putFloat("radius", 34);
        s.putInt("duration", 18);
        Fx.play(level, "fx.camera_shake", FxTarget.world(at), s);
        LTSounds.play(level, "brute.slam", at, SoundSource.HOSTILE, 2.2F, 1.15F);
    }

    static void plateHit(ServerLevel level, BruteEntity b, Plate p) {
        CompoundTag t = new CompoundTag();
        t.putString("kind", "metal");
        Vec3 at = b.body.toWorld(b.body.pose(1).place(p.bone), 1);
        Fx.play(level, "fx.bullet_impact", FxTarget.world(at, at.subtract(b.position()).multiply(1, 0, 1).normalize()), t);
    }

    // ------------------------------------------------------------------ keeping

    private void read(CompoundTag t) {
        here = t.getBoolean("here");
        tag = t.getString("tag");
        arena = t.getString("arena");
        home = new Vec3(t.getDouble("x"), t.getDouble("y"), t.getDouble("z"));
        last = t.getCompound("last");
    }

    private CompoundTag write() {
        CompoundTag t = new CompoundTag();
        if (here) {
            t.putBoolean("here", true);
            t.putString("tag", tag);
            t.putString("arena", arena);
            t.putDouble("x", home.x);
            t.putDouble("y", home.y);
            t.putDouble("z", home.z);
            t.put("last", entity == null ? last : entity.state());
        }
        return t;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        tag.merge(write());
        tag.putInt("version", 1);
        return tag;
    }

    /** A retake finds it where it was, with the same plates and wounds. An empty checkpoint has none. */
    public static final class Checkpoint implements CheckpointParticipant {
        @Override
        public String id() {
            return "brute";
        }

        @Override
        public int version() {
            return 1;
        }

        @Override
        public CompoundTag save(ServerLevel level) {
            return get(level).write();
        }

        @Override
        public void load(ServerLevel level, CompoundTag tag, int version) {
            Brutes b = get(level);
            b.clear();
            if (tag.getBoolean("here")) {
                b.read(tag);
            }
        }
    }
}
