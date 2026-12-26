package com.thelasttrain.persistence;

import com.thelasttrain.LastTrain;
import com.thelasttrain.core.CheckpointParticipant;
import com.thelasttrain.missions.Missions;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Complete states of the adventure on disk, in {@code <world>/lasttrain/checkpoints}. Every {@link CheckpointParticipant} contributes its part.
 * The newest is always {@code latest}; each is also kept under its own name, so that a chapter can be filmed again from the same moment.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class Checkpoints {
    public static final String LATEST = "latest";
    private static final int VERSION = 1;
    private static final String JOURNAL = "journal";
    /** Restored in this order, everything else in between: blocks and train first, players when all is in place. */
    private static final List<String> FIRST = List.of("world", "train");
    private static final List<String> LAST = List.of("supplies", "director", "missions", "players");

    /** @param problems parts that could not be restored; empty when all is well */
    public record Result(boolean restored, String id, int chapter, List<String> problems) {}

    @Nullable
    private static CheckpointFiles files;
    @Nullable
    private static CheckpointFiles recovery;

    private Checkpoints() {}

    public static void init() {
        CheckpointParticipant.register(WorldSnapshot.INSTANCE);
        CheckpointParticipant.register(new TrainSnapshot());
        CheckpointParticipant.register(PlayerSnapshots.INSTANCE);
    }

    private static Path folder(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("lasttrain");
    }

    private static Path marker(MinecraftServer server) {
        return folder(server).resolve("running");
    }

    private static CheckpointFiles files(ServerLevel level) {
        if (files == null) {
            files = new CheckpointFiles(folder(level.getServer()).resolve("checkpoints"), Util.ioPool());
        }
        return files;
    }

    private static CheckpointFiles recovery(ServerLevel level) {
        if (recovery == null) {
            recovery = new CheckpointFiles(folder(level.getServer()).resolve("recovery"), Util.ioPool());
        }
        return recovery;
    }

    static List<CheckpointParticipant> ordered() {
        List<CheckpointParticipant> out = new ArrayList<>(CheckpointParticipant.ALL);
        out.sort(Comparator.comparingInt(p -> FIRST.contains(p.id()) ? FIRST.indexOf(p.id()) - 100 : LAST.indexOf(p.id()) + 1));
        return out;
    }

    // Saving

    /** Takes a checkpoint now. Everything is read at once; only writing the file happens later. */
    public static void save(ServerLevel level, String id, int chapter) {
        long start = Util.getMillis();
        CompoundTag parts = new CompoundTag();
        for (CheckpointParticipant p : ordered()) {
            try {
                CompoundTag part = new CompoundTag();
                part.putInt("version", p.version());
                part.put("data", p.save(level));
                parts.put(p.id(), part);
            } catch (RuntimeException e) {
                LastTrain.LOG.error("{} could not be added to checkpoint {}", p.id(), id, e);
            }
        }
        CompoundTag tag = new CompoundTag();
        tag.putInt("version", VERSION);
        tag.putString("id", id);
        tag.putInt("chapter", chapter);
        tag.putLong("time", System.currentTimeMillis());
        tag.put("parts", parts);
        files(level).write(tag, id, LATEST);
        LastTrain.LOG.info("Checkpoint {} taken in {} ms", id, Util.getMillis() - start);
    }

    // Restoring

    /** Reads a checkpoint, or the copy before it when the newest cannot be used. Null when neither can. */
    @Nullable
    public static CompoundTag read(ServerLevel level, String id) {
        if (!CheckpointFiles.isName(id)) {
            return null;
        }
        CompoundTag tag = files(level).read(id);
        if (tag == null || !usable(tag)) {
            tag = files(level).readPrevious(id);
        }
        return tag != null && usable(tag) ? tag : null;
    }

    /** Puts the world into the state that {@link #read} returned. */
    public static Result restore(ServerLevel level, CompoundTag tag) {
        List<String> problems = new ArrayList<>();
        CompoundTag parts = tag.getCompound("parts");
        for (CheckpointParticipant p : ordered()) {
            CompoundTag part = parts.getCompound(p.id());
            // A module added after the checkpoint was taken begins from nothing.
            load(level, p, part.getCompound("data"), part.contains("version") ? part.getInt("version") : p.version(), problems);
        }
        LastTrain.LOG.info("Restored checkpoint {}{}", tag.getString("id"), problems.isEmpty() ? "" : ", with problems in " + problems);
        return new Result(true, tag.getString("id"), tag.getInt("chapter"), problems);
    }

    /** Puts everything back to the state of a new adventure. */
    public static List<String> clear(ServerLevel level) {
        List<String> problems = new ArrayList<>();
        for (CheckpointParticipant p : ordered()) {
            load(level, p, new CompoundTag(), p.version(), problems);
        }
        return problems;
    }

    private static void load(ServerLevel level, CheckpointParticipant p, CompoundTag data, int version, List<String> problems) {
        try {
            if (version > p.version()) {
                throw new IllegalStateException("saved by a newer version of the mod (" + version + ")");
            }
            p.load(level, data, version);
        } catch (RuntimeException e) {
            LastTrain.LOG.error("{} could not be restored", p.id(), e);
            problems.add(p.id());
        }
    }

    private static boolean usable(CompoundTag tag) {
        return tag.getInt("version") >= 1 && tag.getInt("version") <= VERSION && tag.getCompound("parts").contains("missions");
    }

    /** Names that {@link #restore} accepts. */
    public static List<String> names(ServerLevel level) {
        return files(level).names();
    }

    public static boolean exists(ServerLevel level) {
        return names(level).contains(LATEST);
    }

    /** A new adventure begins: the checkpoints of the last one must not bring it back. */
    public static void deleteAll(ServerLevel level) {
        files(level).delete(names(level));
    }

    private static void flush() {
        if (files != null) {
            files.flush();
        }
        if (recovery != null) {
            recovery.flush();
        }
    }

    // Crashes

    /** A server that stopped properly leaves no marker behind. */
    @SubscribeEvent(priority = EventPriority.LOW)
    static void started(ServerStartedEvent event) {
        ServerLevel level = event.getServer().overworld();
        Path marker = marker(event.getServer());
        boolean crashed = Files.exists(marker);
        try {
            Files.createDirectories(marker.getParent());
            Files.writeString(marker, "The server is running, or it has crashed.");
        } catch (IOException e) {
            LastTrain.LOG.error("Could not write {}; a crash would go unnoticed", marker, e);
        }
        if (crashed) {
            CompoundTag journal = recovery(level).read(JOURNAL);
            int n = journal == null ? 0 : WorldSnapshot.repairJournal(level, journal);
            LastTrain.LOG.warn("The server did not stop properly last time. {} forgotten block changes found.", n);
            Missions.get(level).recoverFromCrash();
        }
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        ServerLevel level = event.getServer().overworld();
        if (WorldSnapshot.INSTANCE.tick(level)) {
            recovery(level).write(WorldSnapshot.INSTANCE.save(level), JOURNAL);
        }
    }

    @SubscribeEvent
    static void stopping(ServerStoppingEvent event) {
        flush();
    }

    @SubscribeEvent
    static void stopped(ServerStoppedEvent event) {
        flush();
        try {
            Files.deleteIfExists(marker(event.getServer()));
        } catch (IOException e) {
            LastTrain.LOG.error("Could not remove the crash marker", e);
        }
        files = null;
        recovery = null;
        WorldSnapshot.INSTANCE.forget();
    }
}
