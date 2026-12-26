package com.thelasttrain.ui.client;

import com.thelasttrain.configuration.ClientSettings;
import com.thelasttrain.narrative.RadioLine;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;

/** Radio subtitles with the speaker's name, two lines at a time. */
final class SubtitlePanel {
    @Nullable
    private static RadioLine line;
    private static double startedAt;
    private static float seconds;
    private static final Fade SHOW = new Fade();
    /** Share of the screen height from the top of the box down. */
    private static float covered;
    /** Left edge of the widest page, as a share of the screen width. */
    private static float left = 1;

    private SubtitlePanel() {}

    static void play(@Nullable RadioLine next, int ticks) {
        if (next == null) {
            seconds = Math.min(seconds, (float) (net.minecraft.Util.getMillis() / 1000.0 - startedAt) + 0.15F);
            return;
        }
        line = next;
        startedAt = net.minecraft.Util.getMillis() / 1000.0;
        // Long enough to read even when the recording is short: about 17 letters a second.
        seconds = Math.max(ticks / 20F + 0.3F, 1.2F + next.text().length() / 17F);
    }

    static void clear() {
        line = null;
        covered = 0;
        left = 1;
        SHOW.set(0);
    }

    /** Where the subtitle box starts, or the bottom of the screen while there is none. */
    static int top(HudFrame f) {
        return Math.round(f.c().h * (1 - covered));
    }

    /**
     * How much of the screen, from the bottom up, something standing at the left edge has to leave free for the radio. It grows and shrinks with
     * the fade, so what steps aside slides instead of jumping.
     *
     * @param right how far that something reaches, as a share of the screen width
     */
    static float reserved(float right) {
        return line != null && right > left ? covered : 0;
    }

    private static int letters(List<String> page) {
        return page.stream().mapToInt(l -> l.length() + 4).sum();
    }

    /** At most two lines at a time, breaking between sentences wherever they are short enough. */
    private static List<List<String>> pages(String text, int size, int width) {
        List<List<String>> out = new ArrayList<>();
        String open = "";
        for (String sentence : text.split("(?<=[.!?…])\\s+")) {
            String joined = open.isEmpty() ? sentence : open + " " + sentence;
            if (Type.TEXT.wrap(joined, size, width).size() <= 2) {
                open = joined;
                continue;
            }
            if (!open.isEmpty()) {
                out.add(Type.TEXT.wrap(open, size, width));
            }
            open = sentence;
            List<String> lines = Type.TEXT.wrap(sentence, size, width);
            if (lines.size() > 2) {
                for (int i = 0; i < lines.size(); i += 2) {
                    out.add(lines.subList(i, Math.min(i + 2, lines.size())));
                }
                open = "";
            }
        }
        if (!open.isEmpty()) {
            out.add(Type.TEXT.wrap(open, size, width));
        }
        return out;
    }

    static void render(HudFrame f) {
        if (line == null || !ClientSettings.subtitles()) {
            return;
        }
        float age = (float) (f.now() - startedAt);
        float show = SHOW.to(age < seconds, 0.18F, 0.3F, f.dt());
        if (show == 0 && age >= seconds) {
            clear();
            return;
        }
        Canvas c = f.c();
        float scale = ClientSettings.subtitleScale();
        int size = c.u(13 * scale);
        int width = Math.min(c.u(330 * scale), Math.round(c.w * 0.72F));
        List<List<String>> pages = pages(line.text(), size, width);
        // Each page stays on screen in proportion to its length.
        int total = pages.stream().mapToInt(SubtitlePanel::letters).sum();
        int page = 0;
        float at = 0;
        for (int i = 0; i < pages.size(); i++) {
            float next = at + (seconds - 0.4F) * letters(pages.get(i)) / total;
            if (age < next || i == pages.size() - 1) {
                page = i;
                break;
            }
            at = next;
        }
        float turn = page == 0 ? 1 : Mth.clamp((age - at) / 0.12F, 0, 1);
        List<String> shown = pages.get(page);
        int lead = Math.round(size * 1.2F);
        int label = c.u(10 * scale);
        int gap = c.u(4);
        int widest = shown.stream().mapToInt(l -> Type.TEXT.width(l, size)).max().orElse(0);
        int height = label + gap + lead * shown.size() + c.u(9);
        int bottom = c.h - Math.max(f.bottom().used + c.u(8), Math.round(c.h * 0.075F));
        int top = bottom - height;
        int cx = c.w / 2;
        covered = (c.h - top) / (float) c.h * show;
        int longest = pages.stream().flatMap(List::stream).mapToInt(l -> Type.TEXT.width(l, size)).max().orElse(0);
        left = (cx - longest / 2F - c.u(24)) / c.w;
        Zones.claim(cx - widest / 2F - c.u(12), top, cx + widest / 2F + c.u(12), bottom);
        float old = c.alpha(show);
        int panel = Palette.a(Palette.BLACK, ClientSettings.subtitleBackground() * 1.25F);
        float half = widest / 2F + c.u(12);
        int feather = c.u(34);
        c.rect(cx - half, top, cx + half, bottom, panel);
        c.gradientX(cx - half - feather, top, cx - half, bottom, 0x00000000, panel);
        c.gradientX(cx + half, top, cx + half + feather, bottom, panel, 0x00000000);
        String speaker = line.speaker().toUpperCase(Locale.ROOT);
        int nameWidth = Type.BOLD.width(speaker, label, 0.1F);
        int nx = cx - (nameWidth + label + c.u(4)) / 2;
        int nameBase = top + c.u(4) + Math.round(label * 0.8F);
        // The set's lamp flickers more the worse the reception is. The words themselves always stay readable.
        float noise = line.degradation() * ClientSettings.flashes() * (0.5F + 0.5F * Mth.sin((float) f.now() * 31) * Mth.sin((float) f.now() * 13));
        c.icon(Icon.RADIO, nx + label / 2F, nameBase - label * 0.35F, Math.round(label * 1.15F), Palette.a(Palette.AMBER, 1 - 0.7F * noise));
        c.text(Type.BOLD, speaker, nx + label + c.u(4), nameBase, label, Palette.AMBER, 0.1F);
        c.alpha(show * turn);
        int base = top + c.u(4) + label + gap + Math.round(size * 0.82F);
        for (String l : shown) {
            c.centred(Type.TEXT, l, cx, base, size, Palette.INK, 0);
            base += lead;
        }
        c.alpha(old);
    }
}
