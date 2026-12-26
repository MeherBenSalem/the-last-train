package com.thelasttrain.combat.client;

import com.thelasttrain.LastTrain;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

/** Muzzle climb of the player's view. Part of it settles by itself, unless the player has already pulled the view down. */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
final class Recoil {
    private static final RandomSource RANDOM = RandomSource.create();
    private static float up;
    private static float side;
    private static float settle;
    private static float share;
    private static float quiet;
    private static float seenPitch;
    private static long last;

    private Recoil() {}

    static void kick(float pitch, float yaw, float back, float aim) {
        float steady = 1 - 0.22F * aim;
        up += pitch * steady * (0.85F + RANDOM.nextFloat() * 0.3F);
        side += yaw * steady * (RANDOM.nextFloat() * 2 - 1);
        share = back;
        quiet = 0;
    }

    static void clear() {
        up = 0;
        side = 0;
        settle = 0;
    }

    @SubscribeEvent
    static void frame(RenderFrameEvent.Pre event) {
        LocalPlayer p = Minecraft.getInstance().player;
        long now = System.nanoTime();
        float dt = Math.min(0.1F, (now - last) / 1.0E9F);
        last = now;
        if (p == null || Minecraft.getInstance().isPaused()) {
            clear();
            return;
        }
        float pulled = p.getXRot() - seenPitch;
        if (pulled > 0) {
            settle = Math.max(0, settle - pulled);
        }
        quiet += dt;
        float f = 1 - (float) Math.exp(-dt * 26);
        float du = up * f;
        float ds = side * f;
        up -= du;
        side -= ds;
        settle += du * share;
        float back = quiet > 0.1F ? settle * (1 - (float) Math.exp(-dt * 6)) : 0;
        settle -= back;
        if (du > 1.0E-4F || back > 1.0E-4F || Math.abs(ds) > 1.0E-4F) {
            float pitch = Mth.clamp(p.getXRot() - du + back, -90, 90);
            float d = pitch - p.getXRot();
            p.setXRot(pitch);
            p.xRotO += d;
            p.setYRot(p.getYRot() + ds);
            p.yRotO += ds;
        }
        seenPitch = p.getXRot();
    }
}
