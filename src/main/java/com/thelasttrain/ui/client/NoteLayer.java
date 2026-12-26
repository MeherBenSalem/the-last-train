package com.thelasttrain.ui.client;

import com.thelasttrain.configuration.ClientSettings;
import com.thelasttrain.configuration.VolumeChannel;
import com.thelasttrain.ui.StoryPayloads;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/** Something written that was found: a sheet of paper at the right edge, away from the middle where the fighting is. */
final class NoteLayer {
    private static final int INK = 0xFF2C241B;
    private static final int RED = 0xFF7E2A18;
    @Nullable
    private static StoryPayloads.Note note;
    private static double shownAt;
    private static float seconds;

    private NoteLayer() {}

    static void show(StoryPayloads.Note p) {
        note = p;
        shownAt = net.minecraft.Util.getMillis() / 1000.0;
        int letters = p.title().getString().length() + p.text().getString().length();
        seconds = p.ticks() > 0 ? p.ticks() / 20F : Mth.clamp(1.6F + letters / 26F, 4, 6);
        float volume = ClientSettings.volume(VolumeChannel.EFFECTS);
        if (volume > 0) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 0.9F, volume * 0.8F));
        }
    }

    static void clear() {
        note = null;
    }

    private static float noise(int i) {
        return Math.abs(Mth.sin(i * 12.9898F + 4.1F) * 43758.547F % 1);
    }

    static void render(HudFrame f) {
        if (note == null) {
            return;
        }
        float t = (float) (f.now() - shownAt);
        if (t > seconds) {
            note = null;
            return;
        }
        Canvas c = f.c();
        float show = Fade.envelope(t, seconds, 0.3F, 0.45F);
        int width = c.u(158);
        int pad = c.u(11);
        int size = c.u(11.5F);
        int lead = Math.round(size * 1.28F);
        String title = note.title().getString().toUpperCase(Locale.ROOT);
        int head = c.u(10);
        List<String> titles = title.isEmpty() ? List.of() : Type.BOLD.wrap(title, head, width - 2 * pad);
        List<String> lines = Type.TEXT.wrap(note.text().getString(), size, width - 2 * pad);
        int height = pad + c.u(3) + titles.size() * Math.round(head * 1.3F) + lines.size() * lead + pad;
        int x = c.w - f.margin() - width + Math.round((1 - Fade.out(t / 0.35F)) * c.u(40));
        int y = Math.max(Math.round(c.h * 0.4F), Math.min(Math.round(c.h * 0.45F), Math.round(c.h * 0.86F) - height));
        float old = c.alpha(show * f.story());

        // Shadow, sheet, and a lower edge torn off by hand.
        int drop = c.u(3);
        c.rect(x + drop, y + drop, x + width + drop, y + height + drop, 0x60000000);
        c.gradientY(x, y, x + width, y + height, 0xFFEADFC4, 0xFFD6C6A1);
        int teeth = 22;
        float step = (float) width / teeth;
        for (int i = 0; i < teeth; i++) {
            float a = c.u(1) + noise(i) * c.u(4);
            float b = c.u(1) + noise(i + 1) * c.u(4);
            c.quad(x + i * step, y + height, 0xFFD6C6A1, x + i * step, y + height + a, 0xFFC9B78F, x + (i + 1) * step, y + height + b, 0xFFC9B78F,
                x + (i + 1) * step, y + height, 0xFFD6C6A1);
        }
        // Darker towards the edges, stains, the fold, and a strip of tape.
        c.gradientX(x, y, x + c.u(9), y + height, 0x38604020, 0x00604020);
        c.gradientX(x + width - c.u(12), y, x + width, y + height, 0x00604020, 0x30604020);
        for (int i = 0; i < 26; i++) {
            float sx = x + noise(i + 40) * (width - c.u(2));
            float sy = y + noise(i + 90) * (height - c.u(2));
            c.rect(sx, sy, sx + c.u(1), sy + c.u(1), 0x24503418);
        }
        int fold = y + Math.round(height * 0.52F);
        c.rect(x, fold, x + width, fold + Math.max(1, c.u(0.5F)), 0x26402810);
        c.rect(x, fold + Math.max(1, c.u(0.5F)), x + width, fold + Math.max(2, c.u(1)), 0x30FFFFFF);
        int tx = x + width / 2 - c.u(17);
        c.quad(tx, y - c.u(4), 0xB8C9B477, tx + c.u(1), y + c.u(5), 0xB8C9B477, tx + c.u(35), y + c.u(4), 0xB8BDA768, tx + c.u(34), y - c.u(5), 0xB8BDA768);

        int at = y + pad + c.u(3);
        for (String l : titles) {
            c.ink(Type.BOLD, l, x + pad, at + Math.round(head * 0.8F), head, RED, 0.06F);
            at += Math.round(head * 1.3F);
        }
        for (String l : lines) {
            c.ink(Type.TEXT, l, x + pad, at + Math.round(size * 0.85F), size, INK, 0);
            at += lead;
        }
        c.alpha(old);
        Zones.claim(x, y, x + width, y + height);
    }
}
