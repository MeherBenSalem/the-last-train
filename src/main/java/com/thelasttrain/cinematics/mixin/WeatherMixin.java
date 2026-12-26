package com.thelasttrain.cinematics.mixin;

import com.thelasttrain.cinematics.client.StudioWorld;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Weather chosen for a take, on this client only. */
@Mixin(Level.class)
abstract class WeatherMixin {
    @Inject(method = "getRainLevel", at = @At("HEAD"), cancellable = true)
    private void lasttrain$rain(float partial, CallbackInfoReturnable<Float> cir) {
        if (((Level) (Object) this).isClientSide && StudioWorld.weather() != StudioWorld.Weather.SERVER) {
            cir.setReturnValue(StudioWorld.weather() == StudioWorld.Weather.CLEAR ? 0F : 1F);
        }
    }

    @Inject(method = "getThunderLevel", at = @At("HEAD"), cancellable = true)
    private void lasttrain$thunder(float partial, CallbackInfoReturnable<Float> cir) {
        if (((Level) (Object) this).isClientSide && StudioWorld.weather() != StudioWorld.Weather.SERVER) {
            cir.setReturnValue(StudioWorld.weather() == StudioWorld.Weather.THUNDER ? 1F : 0F);
        }
    }
}
