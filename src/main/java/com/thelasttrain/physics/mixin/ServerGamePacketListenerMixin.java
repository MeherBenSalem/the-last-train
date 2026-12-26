package com.thelasttrain.physics.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.thelasttrain.physics.TrainPhysics;
import java.util.Set;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.RelativeMovement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class ServerGamePacketListenerMixin {
    @Shadow
    public ServerPlayer player;

    @Inject(method = "handleMovePlayer", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;updateAwaitingTeleport()Z"), cancellable = true)
    private void lasttrain$staleWorldMove(ServerboundMovePlayerPacket packet, CallbackInfo ci) {
        if (TrainPhysics.ignoreWorldMove(player)) {
            ci.cancel();
        }
    }

    @Inject(method = "teleport(DDDFFLjava/util/Set;)V", at = @At("HEAD"))
    private void lasttrain$worldTeleport(double x, double y, double z, float yaw, float pitch, Set<RelativeMovement> relative, CallbackInfo ci) {
        TrainPhysics.worldTeleport(player);
    }

    @Inject(method = "handleAcceptTeleportPacket", at = @At("RETURN"))
    private void lasttrain$confirmed(ServerboundAcceptTeleportationPacket packet, CallbackInfo ci) {
        TrainPhysics.worldTeleportConfirmed(player);
    }

    @WrapOperation(method = "updateAwaitingTeleport", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;teleport(DDDFF)V"))
    private void lasttrain$repeat(ServerGamePacketListenerImpl self, double x, double y, double z, float yaw, float pitch, Operation<Void> teleport) {
        boolean placing = TrainPhysics.ignoreWorldMove(player);
        teleport.call(self, x, y, z, yaw, pitch);
        if (placing) {
            TrainPhysics.placeAgain(player);
        }
    }
}
