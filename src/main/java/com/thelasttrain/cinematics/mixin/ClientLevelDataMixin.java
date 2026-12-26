package com.thelasttrain.cinematics.mixin;

import com.thelasttrain.cinematics.client.StudioWorld;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Time of day chosen for a take, on this client only. */
@Mixin(ClientLevel.ClientLevelData.class)
abstract class ClientLevelDataMixin {
    @Inject(method = "getDayTime", at = @At("HEAD"), cancellable = true)
    private void lasttrain$time(CallbackInfoReturnable<Long> cir) {
        if (StudioWorld.time() >= 0) {
            cir.setReturnValue((long) StudioWorld.time());
        }
    }
}
