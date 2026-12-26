package com.thelasttrain.core.event;

import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.Event;

/** Server-side game events, posted on {@code NeoForge.EVENT_BUS}. Modules react to these instead of calling each other. */
public abstract class LastTrainEvent extends Event {
    private final ServerLevel level;

    protected LastTrainEvent(ServerLevel level) {
        this.level = level;
    }

    public ServerLevel level() {
        return level;
    }

    public static final class ChapterStarted extends LastTrainEvent {
        public final int chapter;

        public ChapterStarted(ServerLevel level, int chapter) {
            super(level);
            this.chapter = chapter;
        }
    }

    public static final class ChapterCompleted extends LastTrainEvent {
        public final int chapter;

        public ChapterCompleted(ServerLevel level, int chapter) {
            super(level);
            this.chapter = chapter;
        }
    }

    public static final class ObjectiveStarted extends LastTrainEvent {
        public final String objective;

        public ObjectiveStarted(ServerLevel level, String objective) {
            super(level);
            this.objective = objective;
        }
    }

    public static final class ObjectiveCompleted extends LastTrainEvent {
        public final String objective;

        public ObjectiveCompleted(ServerLevel level, String objective) {
            super(level);
            this.objective = objective;
        }
    }

    /** Something hits the train. {@code part} is "carriage/name" or "carriage/hull". The mechanical module applies the damage. */
    public static final class TrainDamaged extends LastTrainEvent {
        public final String part;
        public final float amount;
        public final String cause;

        public TrainDamaged(ServerLevel level, String part, float amount, String cause) {
            super(level);
            this.part = part;
            this.amount = amount;
            this.cause = cause;
        }
    }

    public static final class UpgradeInstalled extends LastTrainEvent {
        public final String mount;
        @Nullable
        public final ServerPlayer player;

        public UpgradeInstalled(ServerLevel level, String mount, @Nullable ServerPlayer player) {
            super(level);
            this.mount = mount;
            this.player = player;
        }
    }

    public static final class PlayerDowned extends LastTrainEvent {
        public final ServerPlayer player;

        public PlayerDowned(ServerPlayer player) {
            super(player.serverLevel());
            this.player = player;
        }
    }

    public static final class PlayerRevived extends LastTrainEvent {
        public final ServerPlayer player;
        @Nullable
        public final ServerPlayer rescuer;

        public PlayerRevived(ServerPlayer player, @Nullable ServerPlayer rescuer) {
            super(player.serverLevel());
            this.player = player;
            this.rescuer = rescuer;
        }
    }

    /** Every connected player is down at once. The missions module restores the checkpoint. */
    public static final class TeamWiped extends LastTrainEvent {
        public TeamWiped(ServerLevel level) {
            super(level);
        }
    }

    /** A gunshot, horn, engine start or other noise that creatures react to. */
    public static final class Noise extends LastTrainEvent {
        public final net.minecraft.world.phys.Vec3 at;
        public final float radius;

        public Noise(ServerLevel level, net.minecraft.world.phys.Vec3 at, float radius) {
            super(level);
            this.at = at;
            this.radius = radius;
        }
    }
}
