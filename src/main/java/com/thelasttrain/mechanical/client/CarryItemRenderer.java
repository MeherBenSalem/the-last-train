package com.thelasttrain.mechanical.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.thelasttrain.LastTrain;
import com.thelasttrain.mechanical.HeavyItem;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/**
 * Draws the canisters, battery, fuse, repair kit and upgrade crates. A heavy one held by a player is left to {@link CarryLayer}, which puts it
 * between both hands instead of into one.
 */
public final class CarryItemRenderer extends GeoItemRenderer<HeavyItem> {
    private static final Map<String, Boolean> GLOWS = new ConcurrentHashMap<>();
    /** A player's body is being drawn: their hands stay empty when both are needed. */
    static boolean drawingPlayer;

    private static final class Model extends GeoModel<HeavyItem> {
        @Override
        public ResourceLocation getModelResource(HeavyItem item) {
            return LastTrain.id("geo/trainsys/" + item.model() + ".geo.json");
        }

        @Override
        public ResourceLocation getTextureResource(HeavyItem item) {
            return LastTrain.id("textures/item/trainsys/" + item.model() + ".png");
        }

        @Override
        public ResourceLocation getAnimationResource(HeavyItem item) {
            return LastTrain.id("animations/trainsys/supplies.animation.json");
        }

        @Override
        public RenderType getRenderType(HeavyItem item, ResourceLocation texture) {
            return RenderType.entityCutoutNoCull(texture);
        }
    }

    CarryItemRenderer() {
        super(new Model());
        addRenderLayer(new AutoGlowingGeoLayer<>(this) {
            @Override
            protected RenderType getRenderType(HeavyItem item, MultiBufferSource buffers) {
                return glows(item) ? super.getRenderType(item, buffers) : null;
            }
        });
    }

    private static boolean glows(HeavyItem item) {
        return GLOWS.computeIfAbsent(item.model(),
            m -> Minecraft.getInstance().getResourceManager().getResource(LastTrain.id("textures/item/trainsys/" + m + "_glowmask.png")).isPresent());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        boolean inHand = context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        if (inHand && drawingPlayer && HeavyItem.isHeavy(stack)) {
            return;
        }
        if (stack.getItem() instanceof HeavyItem item && GeckoLibCache.getBakedModels().containsKey(model.getModelResource(item))) {
            super.renderByItem(stack, context, pose, buffers, light, overlay);
        }
    }
}
