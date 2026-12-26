package com.thelasttrain.combat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.thelasttrain.combat.FlareEntity;
import java.util.Set;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

/** The thrown flare: tumbles in the air and lies on its side when it lands. */
final class FlareRenderer extends EntityRenderer<FlareEntity> {
    FlareRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0;
    }

    @Override
    public void render(FlareEntity e, float yaw, float partial, PoseStack ps, MultiBufferSource buffers, int light) {
        Rig rig = Rig.of("emergency_flare");
        if (rig == null) {
            return;
        }
        float[] f = rig.fit(new Quaternionf());
        ps.pushPose();
        ps.translate(0, 0.07, 0);
        ps.mulPose(Axis.YP.rotationDegrees(e.getId() * 67 % 360));
        ps.mulPose(Axis.XP.rotationDegrees(90 + Mth.lerp(partial, e.spinO, e.spin)));
        ps.translate(-f[0], -f[1], -f[2]);
        HeldItemRenderer.draw(rig, new Pose(), ps, buffers, light, OverlayTexture.NO_OVERLAY, e.burning(), Set.of("cap"));
        ps.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(FlareEntity e) {
        return Rig.of("emergency_flare").texture;
    }
}
