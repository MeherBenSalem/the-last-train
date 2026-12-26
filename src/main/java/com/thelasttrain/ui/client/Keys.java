package com.thelasttrain.ui.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.thelasttrain.LastTrain;
import net.minecraft.client.KeyMapping;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class Keys {
    public static final String CATEGORY = "key.categories.lasttrain";
    public static final KeyMapping HIDE = key("hide_hud", GLFW.GLFW_KEY_H);
    public static final KeyMapping SETTINGS = key("settings", GLFW.GLFW_KEY_O);
    public static final KeyMapping STATISTICS = key("statistics", GLFW.GLFW_KEY_J);

    private Keys() {}

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key.lasttrain." + name, KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, code, CATEGORY);
    }

    /** Draws a key as a cap, or a mouse button as a mouse, with its middle at {@code cy}. Returns the width. */
    public static int draw(Canvas c, KeyMapping key, int x, int cy, int color) {
        return PromptPanel.key(c, key, x, cy, color);
    }

    @SubscribeEvent
    static void register(RegisterKeyMappingsEvent event) {
        event.register(HIDE);
        event.register(SETTINGS);
        event.register(STATISTICS);
    }
}
