package com.thelasttrain.rendering.train.client;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

/** Registers the models' textures with vanilla's texture manager, which reloads them with the resource packs. */
final class TrainTextures {
    private static final Map<ResourceLocation, TrainTexture> KNOWN = new HashMap<>();

    private TrainTextures() {}

    private static int id(ResourceLocation path, boolean glow) {
        return KNOWN.computeIfAbsent(path, p -> {
            TrainTexture t = new TrainTexture(p, glow);
            Minecraft.getInstance().getTextureManager().register(p, t);
            return t;
        }).getId();
    }

    static int base(TrainMesh m) {
        return id(m.texture, false);
    }

    static int glow(TrainMesh m) {
        return id(m.glow, true);
    }

    /** Makes sure both textures exist before a vanilla render type asks for them by name. */
    static void ready(TrainMesh m) {
        base(m);
        glow(m);
    }
}
