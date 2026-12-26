package com.thelasttrain.combat.client;

import com.mojang.math.Axis;
import com.thelasttrain.combat.net.ShotResultPayload.Outcome;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;

/** Four short strokes around the middle of the picture when the server confirms a hit. */
final class HitMarker {
    private static long at = -10_000;
    private static Outcome outcome = Outcome.MISSED;

    private HitMarker() {}

    static void show(Outcome o) {
        long now = Util.getMillis();
        if (now - at > 90 || o.compareTo(outcome) >= 0) {
            at = now;
            outcome = o;
        }
    }

    static void draw(GuiGraphics g, DeltaTracker delta) {
        float seconds = outcome == Outcome.KILLED ? 0.42F : 0.24F;
        float t = (Util.getMillis() - at) / 1000F / seconds;
        if (t >= 1) {
            return;
        }
        int rgb = outcome == Outcome.KILLED ? 0xD8452C : outcome == Outcome.HEAD ? 0xF0A848 : 0xEDE6D8;
        int alpha = (int) (235 * (1 - t * t));
        float out = 3.2F + (outcome == Outcome.KILLED ? 2.6F : 1.4F) * (1 - (1 - t) * (1 - t));
        var ps = g.pose();
        ps.pushPose();
        ps.translate(g.guiWidth() / 2F, g.guiHeight() / 2F, 0);
        for (int i = 0; i < 4; i++) {
            ps.pushPose();
            ps.mulPose(Axis.ZP.rotationDegrees(45 + 90 * i));
            ps.translate(out, 0, 0);
            ps.scale(0.5F, 0.5F, 1);
            g.fill(-1, -2, outcome == Outcome.HIT ? 9 : 11, 2, alpha / 3 << 24);
            g.fill(0, -1, outcome == Outcome.HIT ? 8 : 10, 1, alpha << 24 | rgb);
            ps.popPose();
        }
        ps.popPose();
    }
}
