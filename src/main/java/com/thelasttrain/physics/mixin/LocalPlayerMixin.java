package com.thelasttrain.physics.mixin;

import com.thelasttrain.train.client.ClientRide;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
abstract class LocalPlayerMixin {
    /** Aboard the train, report carriage-relative movement instead of world movement. */
    @Inject(method = "sendPosition", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/player/LocalPlayer;isControlledCamera()Z"), cancellable = true)
    private void lasttrain$sendRideMove(CallbackInfo ci) {
        if (ClientRide.sendMove((LocalPlayer) (Object) this)) {
            ci.cancel();
        }
    }
}
