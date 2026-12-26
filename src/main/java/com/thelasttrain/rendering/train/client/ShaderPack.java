package com.thelasttrain.rendering.train.client;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.neoforged.fml.ModList;

/** Asks Iris, when it is installed, whether a shader pack is drawing the world. */
final class ShaderPack {
    private static final boolean FORCED = Boolean.getBoolean("lasttrain.trainart.vanilla_types");
    private static MethodHandle inUse;
    private static MethodHandle shadowPass;
    private static boolean looked;

    private ShaderPack() {}

    private static void look() {
        looked = true;
        if (!ModList.get().isLoaded("iris")) {
            return;
        }
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            MethodHandles.Lookup l = MethodHandles.publicLookup();
            Object it = l.findStatic(api, "getInstance", MethodType.methodType(api)).invoke();
            inUse = l.findVirtual(api, "isShaderPackInUse", MethodType.methodType(boolean.class)).bindTo(it);
            shadowPass = l.findVirtual(api, "isRenderingShadowPass", MethodType.methodType(boolean.class)).bindTo(it);
        } catch (Throwable e) {
            com.thelasttrain.LastTrain.LOG.warn("Iris is present but its API could not be used", e);
        }
    }

    private static boolean ask(MethodHandle h) {
        try {
            return h != null && (boolean) h.invokeExact();
        } catch (Throwable e) {
            return false;
        }
    }

    /** True when geometry must go through vanilla's entity render types, which the pack replaces. */
    static boolean active() {
        if (!looked) {
            look();
        }
        return FORCED || ask(inUse);
    }

    static boolean shadowPass() {
        return ask(shadowPass);
    }
}
