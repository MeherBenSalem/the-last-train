package com.thelasttrain.rendering.fx.mixin;

import com.thelasttrain.rendering.fx.client.CameraShift;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** NeoForge offers events for the camera's angles but none for its position, which shaking without touching the aim needs. */
@Mixin(Camera.class)
abstract class CameraMixin {
    @Shadow
    protected abstract void move(float zoom, float dy, float dx);

    @Inject(method = "setup", at = @At("TAIL"))
    private void lasttrain$shake(BlockGetter level, Entity entity, boolean detached, boolean reverse, float partialTick, CallbackInfo ci) {
        float[] s = CameraShift.at(partialTick);
        if (s != null) {
            move(s[2], s[1], s[0]);
        }
    }
}
