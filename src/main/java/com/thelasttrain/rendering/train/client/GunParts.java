package com.thelasttrain.rendering.train.client;

import com.mojang.logging.LogUtils;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import org.joml.Matrix4f;

/** Recoil, belt, cover and reload of the mounted gun. They belong to combat and are looked up by name; without them only yaw and pitch move. */
final class GunParts {
    private static MethodHandle move = find();

    private GunParts() {}

    private static MethodHandle find() {
        try {
            return MethodHandles.lookup().findStatic(Class.forName("com.thelasttrain.combat.client.TurretRig"), "move",
                MethodType.methodType(void.class, String.class, Matrix4f.class));
        } catch (ReflectiveOperationException e) {
            LogUtils.getLogger().info("The mounted gun has no moving parts: {}", e.toString());
            return null;
        }
    }

    static void move(String part, Matrix4f m) {
        if (move != null) {
            try {
                move.invokeExact(part, m);
            } catch (Throwable e) {
                LogUtils.getLogger().error("The mounted gun's parts stop moving", e);
                move = null;
            }
        }
    }
}
