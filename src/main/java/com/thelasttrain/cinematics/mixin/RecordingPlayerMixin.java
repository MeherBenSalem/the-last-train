package com.thelasttrain.cinematics.mixin;

import com.thelasttrain.cinematics.client.Studio;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The recording camera reports its place itself. */
@Mixin(LocalPlayer.class)
abstract class RecordingPlayerMixin {
    @Inject(method = "sendPosition", at = @At("HEAD"), cancellable = true)
    private void lasttrain$cameraMove(CallbackInfo ci) {
        if (Studio.active()) {
            ci.cancel();
        }
    }
}
