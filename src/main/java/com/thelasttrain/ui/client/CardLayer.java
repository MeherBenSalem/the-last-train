package com.thelasttrain.ui.client;

import com.thelasttrain.missions.net.CardPayload;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.client.resources.language.I18n;

/** Chapter titles, and the cut to black while a checkpoint is restored. */
final class CardLayer {
    private static final String[] NUMERALS = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
    @Nullable
    private static CardPayload chapter;
    private static double chapterAt;
    @Nullable
    private static CardPayload blackout;
    private static double blackoutAt;

    private CardLayer() {}

    static void show(CardPayload p) {
        double now = net.minecraft.Util.getMillis() / 1000.0;
        if (p.kind() == CardPayload.Kind.BLACKOUT) {
            blackout = p;
            blackoutAt = now;
            Sounds.play("ui.checkpoint", 0.8F, 1);
        } else {
            chapter = p;
            chapterAt = now;
            Sounds.play("ui.chapter_card", 0.9F, 1);
        }
    }

    static String numeral(int chapter) {
        return NUMERALS[Math.clamp(chapter, 0, NUMERALS.length - 1)];
    }

    static void clear() {
        chapter = null;
        blackout = null;
    }

    private static float length(CardPayload p) {
        return Math.max(p.kind() == CardPayload.Kind.BLACKOUT ? 1.5F : 4, p.ticks() / 20F);
    }

    /** Opacity left for the regular HUD. */
    static float story(double now) {
        if (chapter == null) {
            return 1;
        }
        return 1 - Fade.envelope((float) (now - chapterAt), length(chapter), 0.5F, 0.7F);
    }

    static void chapter(HudFrame f) {
        if (chapter == null) {
            return;
        }
        float t = (float) (f.now() - chapterAt);
        float length = length(chapter);
        if (t > length) {
            chapter = null;
            return;
        }
        Canvas c = f.c();
        float out = Fade.smooth((length - t) / 0.9F);
        float in = Fade.smooth(t / 0.7F);
        // Letterbox bars and a shade that leaves the scene visible on the right.
        int bar = Math.round(c.h * 0.115F * Fade.out(t / 0.9F) * Fade.out((length - t) / 0.7F));
        c.rect(0, 0, c.w, bar, Palette.BLACK);
        c.rect(0, c.h - bar, c.w, c.h, Palette.BLACK);
        float old = c.alpha(in * out);
        c.rect(0, 0, c.w, c.h, 0x38000000);
        c.gradientX(0, 0, c.w * 0.72F, c.h, 0xB8000000, 0x00000000);

        int left = Math.round(c.w * 0.075F);
        String title = chapter.title().getString().toUpperCase(Locale.ROOT);
        int dash = title.indexOf('—');
        if (title.startsWith("CHAPTER") && dash > 0) {
            title = title.substring(dash + 1).trim();
        }
        // The title is as large as the picture allows: up to an eighth of its height, and at most 80 percent of its width.
        float spacing = 0.045F;
        int size = Math.round(c.h * 0.135F);
        int width = Type.STENCIL.width(title, size, spacing);
        int most = Math.round(c.w * 0.8F);
        if (width > most) {
            size = size * most / width;
            width = Type.STENCIL.width(title, size, spacing);
        }
        int base = Math.round(c.h * 0.53F);
        int small = Math.round(c.h * 0.032F);
        String number = I18n.get("hud.lasttrain.chapter").toUpperCase(Locale.ROOT) + " " + numeral(chapter.chapter());
        c.alpha(Fade.smooth((t - 0.35F) / 0.6F) * out);
        c.text(Type.BOLD, number, left, base - Math.round(size * 0.98F), small, Palette.AMBER, 0.34F);

        // Letters are switched on one after the other, like lamps along a platform.
        int x = left;
        for (int i = 0; i < title.length(); i++) {
            String ch = title.substring(i, i + 1);
            float on = Fade.smooth((t - 0.6F - i * 0.035F) / 0.35F);
            c.alpha(on * out);
            x += c.text(Type.STENCIL, ch, x, base, size, Palette.mix(Palette.AMBER, Palette.INK, (t - 0.75F - i * 0.035F) / 0.6F)) + Math.round(spacing * size);
        }

        // A length of track runs out below the title.
        float laid = Fade.out((t - 0.7F) / 1.7F);
        int ty = base + Math.round(size * 0.24F);
        int gauge = Math.max(4, Math.round(c.h * 0.011F));
        int rail = Math.max(1, Math.round(c.h / 540F));
        int end = left + Math.round(width * laid);
        c.alpha(out);
        int step = Math.max(6, Math.round(c.h * 0.0165F));
        for (int sx = left; sx < end - rail * 2; sx += step) {
            c.rect(sx, ty - rail * 2, sx + rail * 3, ty + gauge + rail * 3, Palette.a(Palette.AMBER, 0.42F));
        }
        c.rect(left, ty, end, ty + rail, Palette.AMBER);
        c.rect(left, ty + gauge, end, ty + gauge + rail, Palette.AMBER);

        c.alpha(Fade.smooth((t - 1.5F) / 0.7F) * out);
        c.text(Type.TEXT, chapter.subtitle().getString(), left, ty + gauge + Math.round(small * 1.75F), Math.round(small * 1.06F), Palette.INK, 0.05F);
        c.alpha(old);
    }

    static boolean blackoutActive() {
        return blackout != null;
    }

    static void blackout(HudFrame f) {
        if (blackout == null) {
            return;
        }
        float t = (float) (f.now() - blackoutAt);
        float length = length(blackout);
        if (t > length) {
            blackout = null;
            return;
        }
        Canvas c = f.c();
        c.alpha(Math.min(Fade.smooth(t / 0.12F), Fade.smooth((length - t) / 0.9F)));
        c.rect(0, 0, c.w, c.h, Palette.BLACK);
        float text = Math.min(Fade.smooth((t - 0.35F) / 0.5F), Fade.smooth((length - 0.8F - t) / 0.4F));
        c.alpha(text);
        String title = blackout.title().getString().toUpperCase(Locale.ROOT);
        int size = Math.round(c.h * 0.062F);
        size = Math.min(size, size * Math.round(c.w * 0.85F) / Math.max(1, Type.STENCIL.width(title, size, 0.08F)));
        int base = Math.round(c.h * 0.49F);
        c.centred(Type.STENCIL, title, c.w / 2, base, size, Palette.INK, 0.08F);
        int line = Math.round(c.w * 0.16F);
        int y = base + Math.round(size * 0.55F);
        int thick = Math.max(1, Math.round(c.h / 540F));
        c.rect(c.w / 2F - line, y, c.w / 2F + line, y + thick, 0x30FFFFFF);
        float progress = Math.clamp((t - 0.4F) / (length - 1.3F), 0, 1);
        c.rect(c.w / 2F - line, y, c.w / 2F - line + 2 * line * progress, y + thick, Palette.AMBER);
        int small = Math.round(c.h * 0.03F);
        List<String> detail = Type.TEXT.wrap(blackout.subtitle().getString(), small, Math.round(c.w * 0.7F));
        for (int i = 0; i < detail.size(); i++) {
            c.centred(Type.TEXT, detail.get(i), c.w / 2, y + Math.round(small * (1.75F + i * 1.3F)), small, Palette.DIM, 0.03F);
        }
        c.alpha(1);
    }
}
