package com.thelasttrain.combat.client;

import com.thelasttrain.combat.Downed;
import com.thelasttrain.combat.Firearm;
import com.thelasttrain.interaction.client.ClientInteractions;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

/** A line under the crosshair while the magazine is empty: what is wrong, and the key that helps. Prompts for things in reach use the same place and come first. */
final class EmptySign {
    private static long since = -1;

    private EmptySign() {}

    static void draw(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || p.isSpectator() || Downed.isDown(p) || TurretView.manning() || ClientInteractions.focused() != null
            || !WeaponInput.empty() || !(p.getMainHandItem().getItem() instanceof Firearm gun)) {
            since = -1;
            return;
        }
        long now = Util.getMillis();
        since = since < 0 ? now : since;
        boolean spare = gun.reserve(p) > 0 || p.hasInfiniteMaterials();
        Component text = spare ? Component.translatable("hud.lasttrain.empty", WeaponInput.RELOAD.getTranslatedKeyMessage()) : Component.translatable("hud.lasttrain.no_ammo");
        // Bright at first, then quieter, so that it does not cover the view of somebody who has no rounds left.
        float t = Math.min(1, (now - since) / 2500F);
        int alpha = (int) (245 - 110 * t);
        g.drawCenteredString(mc.font, text, g.guiWidth() / 2, g.guiHeight() / 2 + 16, alpha << 24 | (spare ? 0xE8B04A : 0xD8452C));
    }
}
