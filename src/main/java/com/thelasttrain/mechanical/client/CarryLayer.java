package com.thelasttrain.mechanical.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.thelasttrain.mechanical.HeavyItem;
import com.thelasttrain.mechanical.WorkPose;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** The heavy thing a player carries, held before the chest between both hands, and tipped over while pouring. */
final class CarryLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    CarryLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer p, float limbSwing, float limbAmount, float partial,
        float age, float headYaw, float headPitch) {
        ItemStack stack = p.getMainHandItem();
        if (!HeavyItem.isHeavy(stack) || p.isInvisible()) {
            return;
        }
        float pour = WorkPoses.blend(p, WorkPose.POUR, partial);
        pose.pushPose();
        getParentModel().body.translateAndRotate(pose);
        // Model space points down and backwards; from here on up is up and -Z is ahead.
        pose.translate(0, 0.50F - pour * 0.16F + Mth.sin(age * 0.09F) * 0.008F, -0.50F - pour * 0.08F);
        pose.mulPose(Axis.ZP.rotationDegrees(180));
        pose.mulPose(Axis.XP.rotationDegrees(-pour * 68));
        pose.scale(0.86F, 0.86F, 0.86F);
        pose.translate(-0.5F, -0.75F, -0.5F);
        CarryRenderProvider.shared().renderByItem(stack, ItemDisplayContext.NONE, pose, buffers, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }
}
