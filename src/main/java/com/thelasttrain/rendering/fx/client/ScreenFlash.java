package com.thelasttrain.rendering.fx.client;

import com.thelasttrain.LastTrain;
import com.thelasttrain.configuration.ClientSettings;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/** Brief light over the whole picture. Limited to three new flashes a second whatever happens, and scaled by the flash setting. */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
public final class ScreenFlash {
    private static float level;
    private static float previous;
    private static float decay;
    private static int colour;
    private static int sinceLast = 100;

    private ScreenFlash() {}

    public static void add(float strength, int rgb, int duration) {
        float s = Math.min(strength, 0.8F) * ClientSettings.flashes();
        if (s < 0.02F || s <= level || sinceLast < 7) {
            return;
        }
        sinceLast = 0;
        level = previous = s;
        colour = rgb;
        decay = (float) Math.pow(0.04, 1.0 / Math.max(duration, 3));
    }

    static float level() {
        return level;
    }

    static void clear() {
        level = previous = 0;
    }

    static void tick() {
        sinceLast++;
        previous = level;
        level = level < 0.01F ? 0 : level * decay;
    }

    @SubscribeEvent
    static void draw(RenderGuiEvent.Pre event) {
        float a = net.minecraft.util.Mth.lerp(event.getPartialTick().getGameTimeDeltaPartialTick(true), previous, level);
        if (a > 0.005F) {
            event.getGuiGraphics().fill(0, 0, event.getGuiGraphics().guiWidth(), event.getGuiGraphics().guiHeight(), (int) (a * 255) << 24 | colour);
        }
    }
}
