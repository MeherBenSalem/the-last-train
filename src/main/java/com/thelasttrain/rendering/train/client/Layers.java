package com.thelasttrain.rendering.train.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.function.Function;
import net.minecraft.Util;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** Render types that vanilla lacks but that use vanilla's shaders, for drawing under a shader pack. */
final class Layers extends RenderType {
    /** Window glass: blended over everything already drawn, without hiding what is drawn later. */
    static final Function<ResourceLocation, RenderType> GLASS = Util.memoize(t -> create("lasttrain_glass", DefaultVertexFormat.NEW_ENTITY,
        VertexFormat.Mode.QUADS, 1536, false, true, CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_CULL_SHADER)
            .setTextureState(new TextureStateShard(t, false, false)).setTransparencyState(TRANSLUCENT_TRANSPARENCY).setLightmapState(LIGHTMAP)
            .setOverlayState(OVERLAY).setWriteMaskState(COLOR_WRITE).createCompositeState(false)));

    private Layers(String name, VertexFormat format, VertexFormat.Mode mode, int size, boolean crumbling, boolean sort, Runnable setup, Runnable clear) {
        super(name, format, mode, size, crumbling, sort, setup, clear);
    }
}
