package com.thelasttrain.ui.client;

import com.thelasttrain.train.client.ClientTrain;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * What every HUD element needs to draw one frame.
 *
 * @param dt real seconds since the last frame; slow motion does not slow the HUD
 * @param now real seconds, for pulses
 * @param partial partial tick, for things that follow the world
 * @param minimal only what needs a reaction
 * @param peek the player asks to see everything (player list key held)
 * @param story opacity of the regular HUD: below 1 while a chapter card or another full-screen moment has the stage
 * @param margin distance from the screen edges, in pixels
 */
record HudFrame(Canvas c, Minecraft mc, LocalPlayer player, @Nullable ClientTrain train, float dt, double now, float partial, boolean minimal,
                boolean peek, float story, int margin, Bottom bottom) {
    /** Height already taken at the bottom centre, so that subtitles never cover instruments or the hotbar. */
    static final class Bottom {
        int used;
    }

    /** Slow, shallow pulse for warnings: 1 at rest, dipping to {@code low}. */
    float pulse(float low) {
        float s = (float) (0.5 + 0.5 * Math.cos(now * 2 * Math.PI * 0.75));
        return low + (1 - low) * s;
    }
}
