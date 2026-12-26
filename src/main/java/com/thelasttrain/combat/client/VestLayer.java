package com.thelasttrain.combat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.thelasttrain.combat.VestItem;
import java.util.Set;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;

/** The tactical vest on a player's chest. Its model stands in player space, with the feet at 0. */
final class VestLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    VestLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack ps, MultiBufferSource buffers, int light, AbstractClientPlayer p, float limbSwing, float limbAmount, float partial,
        float age, float headYaw, float headPitch) {
        Rig rig = VestItem.isWorn(p) && !p.isInvisible() ? Rig.of("tactical_armor_vest") : null;
        if (rig == null) {
            return;
        }
        ps.pushPose();
        getParentModel().body.translateAndRotate(ps);
        // Vanilla models hang head down from the neck; ours stand.
        ps.mulPose(Axis.ZP.rotationDegrees(180));
        ps.translate(0, -24 / 16F, 0);
        HeldItemRenderer.draw(rig, new Pose(), ps, buffers, light, LivingEntityRenderer.getOverlayCoords(p, 0), false, Set.of());
        ps.popPose();
    }
}
