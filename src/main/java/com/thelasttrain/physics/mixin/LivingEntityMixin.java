package com.thelasttrain.physics.mixin;

import com.thelasttrain.physics.TrainPhysics;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
    @Inject(method = "onClimbable", at = @At("RETURN"), cancellable = true)
    private void lasttrain$carriageLadder(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && TrainPhysics.onLadder((LivingEntity) (Object) this)) {
            cir.setReturnValue(true);
        }
    }
}
