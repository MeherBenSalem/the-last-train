package com.thelasttrain.combat.client;

import com.mojang.math.Axis;
import com.thelasttrain.configuration.ClientSettings;
import com.thelasttrain.train.client.ClientTrain;
import com.thelasttrain.ui.client.Projection;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Places the crew marked over the radio. */
final class PingMarkers {
    private PingMarkers() {}

    static void draw(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        ClientTrain t = ClientTrain.get();
        if (mc.player == null || !ClientSettings.objectiveMarkers()) {
            return;
        }
        float partial = delta.getGameTimeDeltaPartialTick(true);
        for (RadioPings.Ping p : RadioPings.all()) {
            int c = p.info.carriage();
            if (c >= 0 && t == null) {
                continue;
            }
            Vec3 at = c < 0 ? p.info.pos() : t.framePose(c, partial).toWorld(p.info.pos());
            Projection.Point s = Projection.of(at);
            if (!s.front() || s.x() < 0 || s.x() > 1 || s.y() < 0 || s.y() > 1) {
                continue;
            }
            float age = p.age + partial;
            float show = Mth.clamp(Math.min(age / 4, (p.info.ticks() - age) / 15), 0, 1);
            float pop = 1 + 0.9F * Mth.clamp(1 - age / 6, 0, 1);
            int alpha = (int) (show * 230);
            if (alpha < 8) {
                continue;
            }
            var ps = g.pose();
            ps.pushPose();
            ps.translate(s.x() * g.guiWidth(), s.y() * g.guiHeight(), 0);
            ps.pushPose();
            ps.scale(pop, pop, 1);
            ps.mulPose(Axis.ZP.rotationDegrees(45));
            g.fill(-4, -4, 4, 4, alpha / 2 << 24);
            g.fill(-3, -3, 3, 3, alpha << 24 | 0xE2A44C);
            g.fill(-2, -2, 2, 2, alpha << 24 | 0x1C1A17);
            g.fill(-1, -1, 1, 1, alpha << 24 | 0xE2A44C);
            ps.popPose();
            ps.scale(0.75F, 0.75F, 1);
            String text = p.info.player() + "  " + Math.round(at.distanceTo(mc.player.getEyePosition(partial))) + " m";
            g.drawString(mc.font, text, -mc.font.width(text) / 2, 9, alpha << 24 | 0xEDE6D8, true);
            ps.popPose();
        }
    }
}
