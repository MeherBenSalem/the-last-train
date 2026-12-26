package com.thelasttrain.physics.mixin;

import com.thelasttrain.physics.RideState;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.physics.TrainRider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class EntityMixin implements TrainRider {
    @Unique
    private RideState lasttrain$rideState;

    @Override
    public RideState lasttrain$ride() {
        if (lasttrain$rideState == null) {
            lasttrain$rideState = new RideState();
        }
        return lasttrain$rideState;
    }

    /** Carriages are rotated and have many boxes, which vanilla's axis-aligned entity collision cannot express. */
    @Inject(method = "collide", at = @At("RETURN"), cancellable = true)
    private void lasttrain$collideWithTrain(Vec3 wanted, CallbackInfoReturnable<Vec3> cir) {
        Vec3 allowed = cir.getReturnValue();
        Vec3 result = TrainPhysics.collide((Entity) (Object) this, allowed);
        if (result != allowed) {
            cir.setReturnValue(result);
        }
    }

    @Inject(method = "move", at = @At("RETURN"))
    private void lasttrain$afterMove(MoverType type, Vec3 motion, CallbackInfo ci) {
        TrainPhysics.afterMove((Entity) (Object) this);
    }
}
