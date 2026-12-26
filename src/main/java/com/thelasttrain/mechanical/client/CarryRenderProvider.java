package com.thelasttrain.mechanical.client;

import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;

/** Gives every train supply the shared renderer, created when the first one is drawn. */
public final class CarryRenderProvider implements GeoRenderProvider {
    private static CarryItemRenderer renderer;

    @Override
    public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
        return shared();
    }

    static CarryItemRenderer shared() {
        if (renderer == null) {
            renderer = new CarryItemRenderer();
        }
        return renderer;
    }
}
