package com.thelasttrain.ui.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.thelasttrain.combat.client.Aim;
import com.thelasttrain.interaction.InteractableInfo;
import com.thelasttrain.interaction.client.ClientInteractions;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

/** Around the crosshair: what can be used here, how to use it and how far along it is. Also short hints. */
final class PromptPanel {
    private static final Fade SHOW = new Fade();
    @Nullable
    private static InteractableInfo last;
    private static float progress;
    private static double finishedAt = -9;
    @Nullable
    private static String hint;
    private static double hintAt;
    private static float hintSeconds;

    private PromptPanel() {}

    static void clear() {
        last = null;
        hint = null;
        SHOW.set(0);
    }

    static void hint(Component text, float seconds) {
        hint = text.getString();
        hintAt = net.minecraft.Util.getMillis() / 1000.0;
        hintSeconds = Math.max(1.5F, seconds);
    }

    /** Draws a key as a cap, or a mouse button as a mouse. Returns the width. */
    static int key(Canvas c, KeyMapping key, int x, int cy, int color) {
        InputConstants.Key k = key.getKey();
        if (k.getType() == InputConstants.Type.MOUSE && k.getValue() <= 2) {
            int size = c.u(14);
            c.icon(k.getValue() == 0 ? Icon.MOUSE_LEFT : k.getValue() == 1 ? Icon.MOUSE_RIGHT : Icon.MOUSE_WHEEL, x + size * 0.42F, cy, size, color);
            return Math.round(size * 0.84F);
        }
        return cap(c, key.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT), x, cy, color);
    }

    static int cap(Canvas c, String name, int x, int cy, int color) {
        int size = c.u(9.5F);
        int w = Math.max(c.u(12), Type.BOLD.width(name, size) + c.u(7));
        int h = c.u(12);
        c.rect(x, cy - h / 2, x + w, cy - h / 2 + h, 0xA0000000);
        c.frame(x, cy - h / 2, x + w, cy - h / 2 + h, Math.max(1, c.u(0.6F)), color);
        c.centred(Type.BOLD, name, x + w / 2, cy + Math.round(size * 0.35F), size, color, 0);
        return w;
    }

    static void render(HudFrame f, boolean down) {
        Canvas c = f.c();
        InteractableInfo focus = f.mc().screen == null ? ClientInteractions.focused() : null;
        float p = ClientInteractions.progress();
        if (progress > 0.9F && p == 0) {
            finishedAt = f.now();
        }
        boolean holding = p > 0;
        // Between ticks the ring keeps moving at the pace of the hold.
        progress = holding && last != null && last.holdTicks() > 0 ? Math.max(p, Math.min(1, progress + f.dt() * 20 / last.holdTicks())) : p;
        if (holding && progress > p + 0.12F) {
            progress = p;
        }
        if (focus != null) {
            last = focus;
        }
        float show = SHOW.to(focus != null, 0.12F, 0.18F, f.dt()) * f.story();
        int cx = c.w / 2;
        int cy = c.h / 2;
        if (!down) {
            crosshair(f, cx, cy, show, Math.min(Aim.spreadOnScreen(), 0.3F), Aim.hideCrosshair() ? 1 : Math.min(Aim.aiming() * 2, 1));
        }
        float done = (float) (f.now() - finishedAt) / 0.4F;
        if (done < 1) {
            c.arc(cx, cy, c.u(12) + c.u(7) * Fade.out(done), c.u(1.6F), 0, 360, Palette.a(Palette.INK, (1 - done) * f.story()));
        }
        int y = cy + c.u(25);
        if (last != null && show > 0) {
            float old = c.alpha(show);
            if (last.holdTicks() > 0) {
                c.arc(cx, cy, c.u(12), c.u(2.4F), 0, 360, Palette.a(Palette.INK, holding ? 0.24F : 0.14F));
                c.arc(cx, cy, c.u(12), c.u(2.4F), 0, 360 * progress, Palette.AMBER);
            }
            String text = last.prompt().getString();
            String verb = last.lever() ? "" : last.holdTicks() > 0 ? I18n.get("hud.lasttrain.hold") : "";
            int size = c.u(12);
            int verbSize = c.u(10);
            KeyMapping use = f.mc().options.keyUse;
            int keyWidth = last.lever() ? c.u(12) : measureKey(c, use);
            int verbWidth = verb.isEmpty() ? 0 : Type.TEXT.width(verb, verbSize) + c.u(4);
            int textWidth = Type.TEXT.width(text, size);
            boolean gauge = last.lever() && f.train() != null;
            int total = verbWidth + keyWidth + c.u(6) + textWidth + (gauge ? c.u(48) : 0);
            int x = cx - total / 2;
            c.gradientX(x - c.u(26), y - c.u(9), x + total / 2F, y + c.u(9), 0x00000000, 0xA0000000);
            c.gradientX(x + total / 2F, y - c.u(9), x + total + c.u(26), y + c.u(9), 0xA0000000, 0x00000000);
            Zones.claim(x, y - c.u(9), x + total, y + c.u(9));
            if (!verb.isEmpty()) {
                c.text(Type.TEXT, verb, x, y + Math.round(verbSize * 0.35F), verbSize, Palette.DIM);
                x += verbWidth;
            }
            if (last.lever()) {
                c.icon(Icon.MOUSE_WHEEL, x + c.u(6), y, c.u(14), Palette.AMBER);
                x += keyWidth;
            } else {
                x += key(c, use, x, y, Palette.AMBER);
            }
            x += c.u(6);
            c.text(Type.TEXT, text, x, y + Math.round(size * 0.35F), size, Palette.INK);
            if (gauge) {
                x += textWidth + c.u(8);
                float v = f.train().value(last.id());
                c.rect(x, y - c.u(1.5F), x + c.u(40), y + c.u(1.5F), 0x60FFFFFF);
                c.rect(x, y - c.u(1.5F), x + Math.round(c.u(40) * v), y + c.u(1.5F), Palette.AMBER);
            }
            c.alpha(old);
        }
        if (hint != null) {
            float age = (float) (f.now() - hintAt);
            if (age > hintSeconds) {
                hint = null;
                return;
            }
            float old = c.alpha(Fade.envelope(age, hintSeconds, 0.2F, 0.6F) * f.story());
            int size = c.u(11.5F);
            int base = y + c.u(focus != null || show > 0 ? 24 : 6);
            for (String line : Type.TEXT.wrap(hint, size, Math.min(c.u(260), c.w * 2 / 3))) {
                int w = Type.TEXT.width(line, size);
                c.gradientX(cx - w / 2F - c.u(24), base - size, cx, base + c.u(4), 0x00000000, 0x90000000);
                c.gradientX(cx, base - size, cx + w / 2F + c.u(24), base + c.u(4), 0x90000000, 0x00000000);
                Zones.claim(cx - w / 2F, base - size, cx + w / 2F, base + c.u(4));
                c.centred(Type.TEXT, line, cx, base, size, Palette.INK, 0);
                base += Math.round(size * 1.25F);
            }
            c.alpha(old);
        }
    }

    private static int measureKey(Canvas c, KeyMapping key) {
        InputConstants.Key k = key.getKey();
        return k.getType() == InputConstants.Type.MOUSE && k.getValue() <= 2 ? Math.round(c.u(14) * 0.84F)
            : Math.max(c.u(12), Type.BOLD.width(key.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT), c.u(9.5F)) + c.u(7));
    }

    /**
     * A dot with a dark rim: visible on snow, fire and night alike. It grows slightly over something usable. With a gun in hand, four short
     * marks stand where the shots may land.
     *
     * @param spread radius of the spread as a share of the picture's height, 0 without a gun
     * @param sight 0 from the hip to 1 when the weapon's own sight marks the point of impact
     */
    private static void crosshair(HudFrame f, int cx, int cy, float over, float spread, float sight) {
        if (!f.mc().options.getCameraType().isFirstPerson() || f.mc().screen != null) {
            return;
        }
        Canvas c = f.c();
        float r = c.k * (1.1F + 0.5F * over);
        float rim = Math.max(1, c.k * 0.55F);
        int ink = over > 0.5F ? Palette.AMBER : Palette.INK;
        float old = c.alpha(0.92F * f.story() * Math.max(1 - sight, over));
        c.disc(cx, cy, r + rim, 0x70000000);
        c.disc(cx, cy, r, ink);
        if (spread > 0 && sight < 1) {
            c.alpha(0.85F * f.story() * (1 - sight));
            float from = Math.max(c.k * 5, spread * c.h);
            float to = from + c.k * 4.5F;
            float half = Math.max(0.5F, c.k * 0.5F);
            for (int pass = 0; pass < 2; pass++) {
                float g = pass == 0 ? rim : 0;
                int color = pass == 0 ? 0x70000000 : Palette.INK;
                c.rect(cx - to - g, cy - half - g, cx - from + g, cy + half + g, color);
                c.rect(cx + from - g, cy - half - g, cx + to + g, cy + half + g, color);
                c.rect(cx - half - g, cy - to - g, cx + half + g, cy - from + g, color);
                c.rect(cx - half - g, cy + from - g, cx + half + g, cy + to + g, color);
            }
        }
        c.alpha(old);
    }
}
