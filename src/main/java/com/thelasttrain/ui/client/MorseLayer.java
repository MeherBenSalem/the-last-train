package com.thelasttrain.ui.client;

import com.thelasttrain.LastTrain;
import com.thelasttrain.ui.StoryPayloads;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.util.Mth;

/** A Morse message: the strip with its dots and dashes runs from the right to the left, and below it the text appears letter by letter. */
final class MorseLayer {
    private static final float LEAD = 1.2F;
    private static final float HOLD = 5;

    /** A line of the text, and where it begins in the message. */
    private record Line(int from, String text) {}

    @Nullable
    private static MorseCode code;
    @Nullable
    private static MorseTone tone;
    private static double startedAt;

    private MorseLayer() {}

    static void show(StoryPayloads.Morse p) {
        clear();
        String text = p.text().getString().toUpperCase(Locale.ROOT).trim();
        if (text.isEmpty()) {
            return;
        }
        code = new MorseCode(text, p.ticks() / 20F);
        startedAt = net.minecraft.Util.getMillis() / 1000.0;
        tone = new MorseTone(code, LEAD, 1.5F);
        Minecraft.getInstance().getSoundManager().play(tone);
    }

    static void clear() {
        if (tone != null) {
            Minecraft.getInstance().getSoundManager().stop(tone);
        }
        tone = null;
        code = null;
    }

    /** For the check of the interface: whether the tone plays, and how far tone and picture are. */
    static String state() {
        return tone == null ? "none" : "tone playing %s, taken to %.1f s, picture at %.1f s".formatted(Minecraft.getInstance().getSoundManager().isActive(tone),
            tone.taken, net.minecraft.Util.getMillis() / 1000.0 - startedAt);
    }

    /** The tone as 16-bit samples, for the check of the interface. */
    static void dump(Path file) {
        try (OutputStream out = Files.newOutputStream(file)) {
            AudioStream s = new MorseTone(code, LEAD, 1.5F).getStream(null, null, false).join();
            for (ByteBuffer b; (b = s.read(1 << 16)) != null; ) {
                byte[] bytes = new byte[b.remaining()];
                b.get(bytes);
                out.write(bytes);
            }
        } catch (IOException e) {
            LastTrain.LOG.error("morse.raw", e);
        }
    }

    private static float show(double now) {
        return code == null ? 0 : Fade.envelope((float) (now - startedAt), LEAD + code.seconds + HOLD, 0.7F, 0.9F);
    }

    /** Opacity left for the regular HUD. */
    static float story(double now) {
        return 1 - show(now);
    }

    /** Whole sentences side by side as long as they fit. */
    private static List<Line> lines(String text, int size, float spacing, int width) {
        List<Line> out = new ArrayList<>();
        int from = 0; // of the line
        int end = 0; // of the last sentence on it
        for (int a = 0; a < text.length(); ) {
            int stop = text.indexOf(". ", a);
            int b = stop < 0 ? text.length() : stop + 1;
            if (a > from && Type.BOLD.width(text.substring(from, b), size, spacing) > width) {
                out.add(new Line(from, text.substring(from, end)));
                from = a;
            }
            end = b;
            a = b + 1;
        }
        out.add(new Line(from, text.substring(from, end)));
        return out;
    }

    static void render(HudFrame f) {
        if (code == null) {
            return;
        }
        float t = (float) (f.now() - startedAt) - LEAD;
        if (t > code.seconds + HOLD) {
            code = null;
            tone = null;
            return;
        }
        Canvas c = f.c();
        float show = show(f.now());
        float old = c.alpha(show);
        int top = Math.round(c.h * 0.53F);
        int solid = Math.round(c.h * 0.62F);
        c.gradientY(0, top, c.w, solid, 0x00000000, 0xD8000000);
        c.rect(0, solid, c.w, c.h, 0xD8000000);
        f.bottom().used = Math.max(f.bottom().used, Math.round((c.h - top) * show));

        int small = Math.round(c.h * 0.024F);
        int thin = Math.max(1, Math.round(c.h / 720F));
        int left = Math.round(c.w * 0.1F);
        int head = Math.round(c.w * 0.8F);
        strip(c, t, left, head, Math.round(c.h * 0.672F), small, thin);

        boolean over = t > code.seconds;
        int label = Math.round(c.h * 0.6F);
        c.icon(Icon.RADIO, left + small * 0.5F, label - small * 0.35F, Math.round(small * 1.2F), Palette.a(Palette.AMBER, over ? 1 : f.pulse(0.4F)));
        c.text(Type.BOLD, I18n.get("hud.lasttrain.morse").toUpperCase(Locale.ROOT), left + Math.round(small * 1.4F), label, small, Palette.AMBER, 0.16F);

        // The text keeps its place while it grows, so nothing moves under the reader's eyes.
        float spacing = 0.07F;
        int size = Math.round(c.h * 0.05F);
        int width = Math.round(c.w * 0.8F);
        List<Line> lines = lines(code.text, size, spacing, width);
        int widest = 1;
        for (Line l : lines) {
            widest = Math.max(widest, Type.BOLD.width(l.text, size, spacing));
        }
        size = Math.min(size, Math.min(size * width / widest, Math.round(c.h * 0.2F / lines.size())));
        int base = Math.round(c.h * 0.79F);
        for (Line l : lines) {
            int x = left;
            for (int i = 0; i < l.text.length(); i++) {
                int at = l.from + i;
                float age = t - code.arrives[at];
                String ch = l.text.substring(i, i + 1);
                int color = at >= code.last ? Palette.AMBER : Palette.mix(Palette.AMBER, Palette.INK, (age - 0.25F) / 0.9F);
                int w = Type.BOLD.width(ch, size);
                if (age >= 0) {
                    c.alpha(show * Fade.smooth(age / 0.08F));
                    c.text(Type.BOLD, ch, x, base, size, color);
                } else if (at == 0 || t >= code.arrives[at - 1]) {
                    c.alpha(show * (t < 0 ? f.pulse(0.2F) : 0.8F)); // where the next letter will stand
                    c.rect(x, base + size * 0.12F, x + size * 0.42F, base + size * 0.12F + thin * 2, Palette.AMBER);
                }
                x += w + Math.round(spacing * size);
            }
            c.alpha(show);
            base += Math.round(size * 1.34F);
        }
        c.alpha(old);
        Zones.claim(0, top, c.w, c.h);
    }

    /** One dot is one unit wide. What has just been received stands at {@code head}; older marks travel to the left and fade there. */
    private static void strip(Canvas c, float t, int left, int head, int y, int small, int thin) {
        float unit = c.w * 0.0052F;
        float now = code.place(t);
        float tall = c.h * 0.0105F;
        c.gradientX(left, y - thin / 2F, left + (head - left) * 0.25F, y + thin, 0x00F0EBE0, 0x50F0EBE0);
        c.rect(left + (head - left) * 0.25F, y - thin / 2F, head, y + thin, 0x50F0EBE0);
        // Static: small spikes that belong to the strip and travel with it.
        int cells = (int) ((head - left) / unit);
        for (int i = 0; i <= cells; i++) {
            int cell = Mth.floor(now) - i;
            float x = head - (now - cell) * unit;
            float n = Math.abs(Mth.sin(cell * 12.9898F) * 43758.547F % 1);
            float size = n * n * tall * 0.75F;
            if (x > left) {
                c.rect(x, y - size, x + thin, y + size, Palette.a(Palette.DIM, 0.4F * near(x, left, head)));
            }
        }
        for (MorseCode.Mark m : code.marks) {
            if (m.from() > t) {
                break;
            }
            float x0 = Math.max(left, head - (now - m.x0()) * unit);
            float x1 = head - (now - Math.min(now, m.x1())) * unit;
            if (x1 > left) {
                c.rect(x0, y - tall, x1, y + tall, Palette.a(t < m.to() ? Palette.AMBER : Palette.mix(Palette.AMBER, Palette.INK, (t - m.to()) / 1.2F),
                    near(x1, left, head)));
            }
        }
        for (int i = 0; i < code.arrives.length && code.arrives[i] <= t; i++) {
            float x = head - (now - code.middle[i]) * unit;
            if (x > left) { // false for signs without a code
                c.centred(Type.BOLD, code.text.substring(i, i + 1), Math.round(x), y + Math.round(tall + small * 1.25F), small, Palette.a(Palette.DIM, near(x, left, head)), 0);
            }
        }
        boolean on = code.marks.stream().anyMatch(m -> t >= m.from() && t < m.to());
        c.rect(head, y - tall * 1.9F, head + thin * 2, y + tall * 1.9F, on ? Palette.AMBER : Palette.a(Palette.AMBER, 0.45F));
        if (on) {
            c.gradientX(head - tall * 5, y - tall * 1.9F, head, y + tall * 1.9F, 0x00F5A63C, 0x48F5A63C);
            c.gradientX(head, y - tall * 1.9F, head + tall * 5, y + tall * 1.9F, 0x48F5A63C, 0x00F5A63C);
        }
    }

    private static float near(float x, int left, int head) {
        return Mth.clamp((x - left) / ((head - left) * 0.25F), 0, 1);
    }
}
