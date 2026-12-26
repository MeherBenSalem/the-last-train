package com.thelasttrain.train.client;

import com.thelasttrain.LastTrain;
import com.thelasttrain.networking.RideMovePayload;
import com.thelasttrain.networking.RidePlacePayload;
import com.thelasttrain.networking.RideSyncPayload;
import com.thelasttrain.physics.RemoteRides;
import com.thelasttrain.physics.RideState;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.TrainAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** The local player's side of riding: advancing the train, turning the view with it and reporting movement. */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
public final class ClientRide {
    private static boolean wasAboard;
    private static int turnCarriage = -1;
    private static float turnYaw;

    private ClientRide() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void tick(ClientTickEvent.Pre event) {
        ClientTrain t = ClientTrain.get();
        if (t != null && Minecraft.getInstance().level != null && !Minecraft.getInstance().isPaused()) {
            t.tick();
        }
    }

    @SubscribeEvent
    static void leave(ClientPlayerNetworkEvent.LoggingOut event) {
        TrainAccess.client = null;
        wasAboard = false;
        turnCarriage = -1;
    }

    /** Turns the view with the carriage every frame. Per-tick turning would be visible as stutter on curves. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void frame(RenderFrameEvent.Pre event) {
        LocalPlayer p = Minecraft.getInstance().player;
        ClientTrain t = ClientTrain.get();
        if (p == null || t == null || TrainPhysics.ride(p).carriage < 0) {
            turnCarriage = -1;
            return;
        }
        int c = TrainPhysics.ride(p).carriage;
        float yaw = t.framePose(c, event.getPartialTick().getGameTimeDeltaPartialTick(true)).yaw;
        if (turnCarriage == c) {
            float d = Mth.wrapDegrees(yaw - turnYaw);
            if (d != 0) {
                p.setYRot(p.getYRot() + d);
                p.yRotO += d;
                p.yHeadRot += d;
                p.yHeadRotO += d;
                p.yBodyRot += d;
                p.yBodyRotO += d;
                p.yBob += d;
                p.yBobO += d;
            }
        }
        turnCarriage = c;
        turnYaw = yaw;
    }

    /** Returns true when the player is aboard and vanilla should not send a world position. */
    public static boolean sendMove(LocalPlayer p) {
        RideState r = TrainPhysics.ride(p);
        Vec3 l = p.isPassenger() ? null : TrainPhysics.localPosition(p);
        if (l == null) {
            if (wasAboard) {
                wasAboard = false;
                PacketDistributor.sendToServer(new RideMovePayload(RemoteRides.acknowledged(r), -1, 0, 0, 0, 0, 0, false));
            }
            return false;
        }
        wasAboard = true;
        PacketDistributor.sendToServer(new RideMovePayload(RemoteRides.acknowledged(r), r.carriage, (float) l.x, (float) l.y, (float) l.z,
            p.getYRot(), p.getXRot(), p.onGround()));
        return true;
    }

    public static void accept(RideSyncPayload p, Player self) {
        for (RideSyncPayload.Entry e : p.riders()) {
            Entity entity = self.level().getEntity(e.entity());
            if (entity != null && entity != self) {
                RemoteRides.accept(entity, e);
            }
        }
    }

    public static void accept(RidePlacePayload p, Player self) {
        RemoteRides.place(self, p);
        turnCarriage = -1;
    }
}
