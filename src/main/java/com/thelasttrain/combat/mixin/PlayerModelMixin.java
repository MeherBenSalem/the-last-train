package com.thelasttrain.combat.mixin;

import com.thelasttrain.combat.client.ThirdPerson;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** There is no event between the vanilla pose of a player and drawing it, and arms have to be on their weapon by then. */
@Mixin(PlayerModel.class)
abstract class PlayerModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void lasttrain$hold(LivingEntity e, float limbSwing, float limbAmount, float age, float headYaw, float headPitch, CallbackInfo ci) {
        if (age != 0) { // 0 when vanilla draws a bare first-person arm
            ThirdPerson.apply((PlayerModel<?>) (Object) this, e, limbSwing, limbAmount, headYaw, headPitch);
        }
    }
}
