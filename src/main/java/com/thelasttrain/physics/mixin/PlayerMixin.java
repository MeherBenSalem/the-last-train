package com.thelasttrain.physics.mixin;

import com.thelasttrain.physics.TrainPhysics;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
abstract class PlayerMixin {
    /** Without this, sneaking players freeze on the train because vanilla sees no blocks under them. */
    @Inject(method = "canFallAtLeast", at = @At("RETURN"), cancellable = true)
    private void lasttrain$carriageFloor(double x, double z, float distance, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && TrainPhysics.floorBelow((Player) (Object) this, x, z, distance)) {
            cir.setReturnValue(false);
        }
    }
}
