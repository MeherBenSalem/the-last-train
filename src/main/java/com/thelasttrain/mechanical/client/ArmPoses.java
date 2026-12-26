package com.thelasttrain.mechanical.client;

import com.thelasttrain.mechanical.HeavyItem;
import com.thelasttrain.mechanical.WorkPose;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** Third-person arms while carrying something heavy or working on the train. Called at the end of the vanilla pose. */
public final class ArmPoses {
    private ArmPoses() {}

    public static void apply(LivingEntity e, ModelPart right, ModelPart left, float age) {
        if (!(e instanceof Player p)) {
            return;
        }
        float partial = age - (float) Math.floor(age);
        if (HeavyItem.isHeavy(p.getMainHandItem())) {
            float pour = WorkPoses.blend(p, WorkPose.POUR, partial);
            float sway = Mth.sin(age * 0.09F) * 0.02F;
            pose(right, -0.95F - pour * 0.45F + sway, -0.30F, 0.06F, 1);
            pose(left, -0.95F - pour * 0.45F + sway, 0.30F, -0.06F, 1);
        }
        float work = WorkPoses.blend(p, partial);
        if (work <= 0) {
            return;
        }
        float t = WorkPoses.time(p, partial);
        switch (WorkPoses.kind(p)) {
            case WorkPose.REPAIR -> {
                // Long pulls on a wrench, the other hand braced against the part.
                float pull = Mth.sin(t * 0.45F);
                pose(right, -1.25F + pull * 0.38F, -0.25F + pull * 0.12F, 0, work);
                pose(left, -1.15F, 0.35F, 0, work);
            }
            case WorkPose.WELD -> {
                float shake = Mth.sin(t * 2.7F) * 0.025F;
                float along = Mth.sin(t * 0.11F) * 0.22F;
                pose(right, -1.42F + shake, -0.18F + along, 0, work);
                pose(left, -1.30F, 0.42F + along * 0.5F, 0, work);
            }
            case WorkPose.PUSH -> {
                float press = Mth.sin(Math.min(1, t / 10) * Mth.HALF_PI) * 0.12F;
                pose(right, -1.35F - press, -0.12F, 0, work);
            }
            default -> {
            }
        }
    }

    private static void pose(ModelPart arm, float x, float y, float z, float amount) {
        arm.xRot = Mth.lerp(amount, arm.xRot, x);
        arm.yRot = Mth.lerp(amount, arm.yRot, y);
        arm.zRot = Mth.lerp(amount, arm.zRot, z);
    }
}
