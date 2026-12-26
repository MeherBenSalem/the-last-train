package com.thelasttrain.rendering.fx.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.thelasttrain.LastTrain;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.ShaderInstance;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

/** Our own core shaders. While a shader pack runs they step aside, because packs replace the pipeline they draw into. */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
public final class Shaders {
    private static final Map<String, ShaderInstance> LOADED = new HashMap<>();
    @Nullable
    private static Object iris;
    @Nullable
    private static Method packInUse;

    private Shaders() {}

    @SubscribeEvent
    static void register(RegisterShadersEvent event) throws IOException {
        add(event, "fx_particle", DefaultVertexFormat.NEW_ENTITY);
        add(event, "fx_light", DefaultVertexFormat.NEW_ENTITY);
        add(event, "fx_warp", DefaultVertexFormat.NEW_ENTITY);
        add(event, "fx_air", DefaultVertexFormat.POSITION);
        add(event, "fx_sky", DefaultVertexFormat.POSITION);
        add(event, "fx_grade", DefaultVertexFormat.POSITION);
        if (ModList.get().isLoaded("iris") && packInUse == null) {
            try {
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                iris = api.getMethod("getInstance").invoke(null);
                packInUse = api.getMethod("isShaderPackInUse");
            } catch (ReflectiveOperationException e) {
                LastTrain.LOG.warn("Iris is installed but its API was not found; effects assume that no shader pack is active", e);
            }
        }
    }

    private static void add(RegisterShadersEvent event, String name, VertexFormat format) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(), LastTrain.id(name), format), s -> LOADED.put(name, s));
    }

    public static ShaderInstance get(String name) {
        return LOADED.get(name);
    }

    /** True when our shaders may draw: they are loaded and no shader pack is active. */
    public static boolean own() {
        if (LOADED.size() < 6) {
            return false;
        }
        if (packInUse == null) {
            return true;
        }
        try {
            return !(boolean) packInUse.invoke(iris);
        } catch (ReflectiveOperationException e) {
            return true;
        }
    }
}
