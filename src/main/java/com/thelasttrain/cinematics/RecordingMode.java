package com.thelasttrain.cinematics;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.thelasttrain.LastTrain;
import com.thelasttrain.configuration.ServerSettings;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.TrainAccess;
import com.thelasttrain.train.TrainView;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Who is a recording camera. A camera is a spectator: creatures do not see it, it holds and uses nothing, and the adventure does not count
 * it. The state is saved with the player, so a camera that drops out comes back as a camera.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class RecordingMode {
    /** Where and how the player took part before. {@code carriage} is -1 for a place in the world. */
    private record Before(boolean on, GameType mode, int carriage, Vec3 pos, float yaw, float pitch) {
        static final Before NONE = new Before(false, GameType.SURVIVAL, -1, Vec3.ZERO, 0, 0);
        static final Codec<Before> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.fieldOf("on").forGetter(Before::on),
            GameType.CODEC.fieldOf("mode").forGetter(Before::mode),
            Codec.INT.fieldOf("carriage").forGetter(Before::carriage),
            Vec3.CODEC.fieldOf("pos").forGetter(Before::pos),
            Codec.FLOAT.fieldOf("yaw").forGetter(Before::yaw),
            Codec.FLOAT.fieldOf("pitch").forGetter(Before::pitch)).apply(i, Before::new));
    }

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, LastTrain.MOD_ID);
    private static final Supplier<AttachmentType<Before>> STATE = ATTACHMENTS.register("recording", () ->
        AttachmentType.builder(() -> Before.NONE).serialize(Before.CODEC, Before::on).copyOnDeath().build());
    private static boolean switching;

    private RecordingMode() {}

    static void init(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
    }

    /** Server side. True for a player who only films. */
    public static boolean isOperator(Player p) {
        return p.hasData(STATE) && p.getData(STATE).on;
    }

    /** Whether this player may film. The level is set in the server settings. */
    public static boolean allowed(ServerPlayer p) {
        return p.hasPermissions(ServerSettings.recordingPermission());
    }

    /** Takes the player out of the adventure. Returns false when they already are a camera. */
    public static boolean enter(ServerPlayer p) {
        if (isOperator(p)) {
            return false;
        }
        TrainView train = TrainAccess.get(p.level());
        int c = train == null ? -1 : TrainPhysics.ride(p).carriage;
        Vec3 at = c < 0 ? p.position() : TrainPhysics.localPosition(p);
        float yaw = c < 0 ? p.getYRot() : p.getYRot() - train.pose(c).yaw;
        p.setData(STATE, new Before(true, p.gameMode.getGameModeForPlayer(), c, at, yaw, p.getXRot()));
        p.stopRiding();
        p.stopUsingItem();
        mode(p, GameType.SPECTATOR);
        send(p);
        LastTrain.LOG.info("{} is now a recording camera", p.getScoreboardName());
        return true;
    }

    /** Puts the player back where and how they were, on the same spot of the train if they were aboard. */
    public static boolean leave(ServerPlayer p) {
        if (!isOperator(p)) {
            return false;
        }
        Before b = p.getData(STATE);
        p.removeData(STATE);
        SlowMotion.end(p);
        p.setCamera(p);
        mode(p, b.mode);
        send(p);
        // Vanilla clears this only during the next tick; until then the train would not carry the player and they would slide back.
        p.noPhysics = false;
        TrainView train = TrainAccess.get(p.level());
        if (b.carriage >= 0 && train != null && b.carriage < train.carriages()) {
            TrainPhysics.place(p, b.carriage, b.pos, train.pose(b.carriage).yaw + b.yaw, b.pitch);
        } else if (b.carriage < 0) {
            p.teleportTo(p.serverLevel(), b.pos.x, b.pos.y, b.pos.z, b.yaw, b.pitch);
        }
        p.resetFallDistance();
        LastTrain.LOG.info("{} is no longer a recording camera", p.getScoreboardName());
        return true;
    }

    private static void mode(ServerPlayer p, GameType type) {
        switching = true;
        try {
            p.setGameMode(type);
        } finally {
            switching = false;
        }
    }

    private static void send(ServerPlayer p) {
        PacketDistributor.sendToPlayer(p, new StudioPayloads.State(isOperator(p), ServerSettings.slowMotionAllowed()));
    }

    /** Moves a camera. Any distance is fine for a spectator, as long as the place exists. */
    static void move(ServerPlayer p, StudioPayloads.Move m) {
        if (!isOperator(p) || !p.isSpectator() || p.isChangingDimension() || !Double.isFinite(m.x()) || !Double.isFinite(m.y()) || !Double.isFinite(m.z())
            || !Float.isFinite(m.yaw()) || !Float.isFinite(m.pitch())) {
            return;
        }
        var border = p.level().getWorldBorder();
        double x = Mth.clamp(m.x(), border.getMinX(), border.getMaxX());
        double z = Mth.clamp(m.z(), border.getMinZ(), border.getMaxZ());
        double y = Mth.clamp(m.y(), p.level().getMinBuildHeight() - 64, p.level().getMaxBuildHeight() + 512);
        p.absMoveTo(x, y, z, Mth.wrapDegrees(m.yaw()), Mth.clamp(m.pitch(), -90, 90));
        p.setDeltaMovement(Vec3.ZERO);
        p.serverLevel().getChunkSource().move(p);
        p.connection.resetPosition();
    }

    // ------------------------------------------------------------------ keeping it that way

    @SubscribeEvent
    static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && isOperator(p)) {
            if (!allowed(p)) { // lost the right to film while away
                leave(p);
                return;
            }
            mode(p, GameType.SPECTATOR);
            send(p);
        }
    }

    @SubscribeEvent
    static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            SlowMotion.end(p);
        }
    }

    @SubscribeEvent
    static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && isOperator(p)) {
            mode(p, GameType.SPECTATOR);
            send(p);
        }
    }

    /** Someone who changes game mode by other means wants to do something else: they stop being a camera, where they are. */
    @SubscribeEvent
    static void gameMode(PlayerEvent.PlayerChangeGameModeEvent event) {
        if (!switching && event.getEntity() instanceof ServerPlayer p && isOperator(p) && event.getNewGameMode() != GameType.SPECTATOR) {
            p.removeData(STATE);
            SlowMotion.end(p);
            send(p);
            p.displayClientMessage(Component.translatable("studio.lasttrain.ended"), false);
        }
    }

    /** Spectators may look into containers. A camera touches nothing at all. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void useBlock(PlayerInteractEvent.RightClickBlock event) {
        event.setCanceled(event.isCanceled() || isOperator(event.getEntity()));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void useEntity(PlayerInteractEvent.EntityInteract event) {
        event.setCanceled(event.isCanceled() || isOperator(event.getEntity()));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void useEntityAt(PlayerInteractEvent.EntityInteractSpecific event) {
        event.setCanceled(event.isCanceled() || isOperator(event.getEntity()));
    }
}
