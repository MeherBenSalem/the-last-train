package com.thelasttrain.cinematics.mixin;

import com.thelasttrain.cinematics.client.CameraRig;
import com.thelasttrain.cinematics.client.Studio;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The recording camera sees from its own place, which moves every frame, instead of from the player, who moves every tick. */
@Mixin(value = Camera.class, priority = 2000) // after effects that shake the picture: a recording camera is steady
abstract class CameraMixin {
    @Shadow
    protected abstract void setPosition(Vec3 pos);

    @Shadow
    protected abstract void setRotation(float yRot, float xRot, float roll);

    @Inject(method = "setup", at = @At("TAIL"))
    private void lasttrain$recordingCamera(BlockGetter level, Entity entity, boolean detached, boolean reverse, float partial, CallbackInfo ci) {
        if (Studio.active()) {
            CameraRig.View v = CameraRig.view(partial);
            setRotation(v.yaw(), v.pitch(), v.roll());
            setPosition(v.pos());
        }
    }
}
