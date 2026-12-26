package com.thelasttrain.ui.client;

import com.thelasttrain.ui.CrewPayload;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.resources.language.I18n;

/** What a player sees while lying on the ground: the edges close in, who is nearest, and how far help has got. */
final class DownedOverlay {
    private static final Fade SHOW = new Fade();
    private static float revive;

    private DownedOverlay() {}

    static void clear() {
        SHOW.set(0);
        revive = 0;
    }

    static void shade(HudFrame f, boolean down, float progress) {
        float show = SHOW.to(down, 0.35F, 0.8F, f.dt());
        if (show == 0) {
            return;
        }
        Canvas c = f.c();
        revive += (progress - revive) * Math.min(1, f.dt() * 9);
        float old = c.alpha(show);
        float beat = f.pulse(0.78F);
        c.vignette(Palette.a(0xFF120302, 0.94F * beat * (1 - 0.5F * revive)), 0.72F);
        c.vignette(Palette.a(0xFF6E1408, 0.42F * beat * (1 - revive)), 0.40F);
        c.alpha(old);
    }

    static void render(HudFrame f, float progress) {
        float show = SHOW.value();
        if (show == 0) {
            return;
        }
        Canvas c = f.c();
        float old = c.alpha(show);
        int cx = c.w / 2;
        int r = c.u(19);
        int cy = Math.min(Math.round(c.h * 0.68F), SubtitlePanel.top(f) - r - c.u(44));
        Zones.claim(cx - c.u(70), cy - r, cx + c.u(70), cy + r + c.u(40));
        boolean helped = progress > 0.001F;
        c.arc(cx, cy, r, c.u(3), 0, 360, 0x38FFFFFF);
        c.arc(cx, cy, r, c.u(3), 0, 360 * revive, Palette.AMBER);
        c.icon(Icon.MEDICAL, cx, cy, c.u(17), helped ? Palette.AMBER : Palette.a(Palette.RED, f.pulse(0.55F)));
        String title = I18n.get(helped ? "hud.lasttrain.being_revived" : "hud.lasttrain.you_are_down").toUpperCase(Locale.ROOT);
        c.centred(Type.STENCIL, title, cx, cy + r + c.u(20), c.u(18), Palette.INK, 0.08F);
        if (!helped) {
            List<CrewPayload.Member> mates = CrewPanel.crew().stream().filter(m -> !m.downed() && !m.id().equals(f.player().getUUID())).toList();
            String nearest = I18n.get("hud.lasttrain.no_help");
            double best = Double.MAX_VALUE;
            for (CrewPayload.Member m : mates) {
                double d = CrewPanel.position(f, m).distanceTo(f.player().position());
                if (d < best) {
                    best = d;
                    nearest = I18n.get("hud.lasttrain.nearest", m.name(), Math.round(d));
                }
            }
            c.centred(Type.TEXT, nearest, cx, cy + r + c.u(34), c.u(11.5F), Palette.DIM, 0);
        }
        c.alpha(old);
    }
}
