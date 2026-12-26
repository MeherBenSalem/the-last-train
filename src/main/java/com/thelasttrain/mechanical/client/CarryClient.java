package com.thelasttrain.mechanical.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.thelasttrain.LastTrain;
import com.thelasttrain.mechanical.Carrying;
import com.thelasttrain.mechanical.HeavyItem;
import com.thelasttrain.mechanical.WorkPose;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

/** First-person carrying with both arms, and the small client duties around it. */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
final class CarryClient {
    private CarryClient() {}

    @SubscribeEvent
    static void layers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof PlayerRenderer r) {
                r.addLayer(new CarryLayer(r));
            }
        }
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        if (!Minecraft.getInstance().isPaused()) {
            WorkPoses.tick();
        }
    }

    @SubscribeEvent
    static void leave(ClientPlayerNetworkEvent.LoggingOut event) {
        WorkPoses.clear();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void before(RenderPlayerEvent.Pre event) {
        CarryItemRenderer.drawingPlayer = true;
    }

    @SubscribeEvent
    static void after(RenderPlayerEvent.Post event) {
        CarryItemRenderer.drawingPlayer = false;
    }

    /** Walking slowly under a load should not zoom the view in. */
    @SubscribeEvent
    static void fov(ComputeFovModifierEvent event) {
        Player p = event.getPlayer();
        AttributeModifier load = p.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(Carrying.LOAD);
        if (load != null) {
            float walk = p.getAbilities().getWalkingSpeed();
            float with = (float) p.getAttributeValue(Attributes.MOVEMENT_SPEED);
            float without = with / (float) (1 + load.amount());
            if (walk > 0) {
                event.setNewFovModifier(event.getNewFovModifier() * (without / walk + 1) / (with / walk + 1));
            }
        }
    }

    @SubscribeEvent
    static void hands(RenderHandEvent event) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || !HeavyItem.isHeavy(p.getMainHandItem()) && !HeavyItem.isHeavy(event.getHand() == InteractionHand.MAIN_HAND ? event.getItemStack() : ItemStack.EMPTY)) {
            return;
        }
        event.setCanceled(true);
        if (event.getHand() == InteractionHand.MAIN_HAND && !event.getItemStack().isEmpty() && !p.isInvisible()) {
            carry(event, p);
        }
    }

    private static void carry(RenderHandEvent event, AbstractClientPlayer p) {
        float partial = event.getPartialTick();
        float pour = ease(WorkPoses.blend(p, WorkPose.POUR, partial));
        float weld = ease(WorkPoses.blend(p, WorkPose.WELD, partial));
        float push = ease(WorkPoses.blend(p, WorkPose.PUSH, partial));
        float t = WorkPoses.time(p, partial);
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(0, -0.62F - event.getEquipProgress() * 0.7F + pour * 0.24F + Mth.sin(t * 0.35F) * 0.006F * pour, -0.86F - (weld + push) * 0.12F);
        pose.mulPose(Axis.XP.rotationDegrees(Mth.clamp(event.getInterpolatedPitch(), -30, 60) * -0.12F));
        if (weld > 0) {
            pose.translate(Mth.sin(t * 2.9F) * 0.003F * weld, Mth.cos(t * 3.7F) * 0.003F * weld, 0);
        }
        arm(event, p, HumanoidArm.RIGHT, pour);
        arm(event, p, HumanoidArm.LEFT, pour);
        pose.mulPose(Axis.XP.rotationDegrees(-pour * 62));
        pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.scale(0.92F, 0.92F, 0.92F);
        pose.translate(-0.5F, -0.78F, -0.5F);
        CarryRenderProvider.shared().renderByItem(event.getItemStack(), ItemDisplayContext.NONE, pose, event.getMultiBufferSource(), event.getPackedLight(),
            OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    /** One forearm coming up from the lower corner to the side of the load. */
    private static void arm(RenderHandEvent event, AbstractClientPlayer p, HumanoidArm side, float pour) {
        PoseStack pose = event.getPoseStack();
        float s = side == HumanoidArm.RIGHT ? 1 : -1;
        pose.pushPose();
        pose.translate(s * 0.40F, -0.02F, 0.10F);
        pose.mulPose(Axis.YP.rotationDegrees(s * 12));
        pose.mulPose(Axis.XP.rotationDegrees(-68 - pour * 14));
        pose.mulPose(Axis.ZP.rotationDegrees(s * 6));
        // The arm model hangs down from the shoulder; bring its hand to the origin.
        pose.mulPose(Axis.XP.rotationDegrees(180));
        pose.translate(s * 0.3125F, -0.62F, 0);
        PlayerRenderer r = (PlayerRenderer) Minecraft.getInstance().getEntityRenderDispatcher().<AbstractClientPlayer>getRenderer(p);
        if (side == HumanoidArm.RIGHT) {
            r.renderRightHand(pose, event.getMultiBufferSource(), event.getPackedLight(), p);
        } else {
            r.renderLeftHand(pose, event.getMultiBufferSource(), event.getPackedLight(), p);
        }
        pose.popPose();
    }

    private static float ease(float v) {
        return v * v * (3 - 2 * v);
    }
}
