package com.thelasttrain.ui.client;

import com.mojang.blaze3d.font.GlyphProvider;
import com.thelasttrain.LastTrain;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.font.providers.TrueTypeGlyphProviderDefinition;
import net.minecraft.util.Mth;

/**
 * The project's typefaces. Each size is rasterised separately, the first time it is needed, so that text drawn one texel per screen pixel
 * stays sharp whatever the GUI scale.
 */
public enum Type {
    TEXT, BOLD, STENCIL, ICONS;

    private static final int MIN = 7;
    private static final int MAX = 330;

    private record Face(FontSet set, GlyphProvider provider, Font font) {}

    private record Wrap(String text, int px, int width) {}

    private final Map<Integer, Face> faces = new HashMap<>();
    private final Map<Wrap, List<String>> wrapped = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Wrap, List<String>> eldest) {
            return size() > 160;
        }
    };

    Font font(int px) {
        return faces.computeIfAbsent(Mth.clamp(px, MIN, MAX), this::load).font;
    }

    private Face load(int px) {
        Minecraft mc = Minecraft.getInstance();
        String name = "last_" + name().toLowerCase(Locale.ROOT);
        try {
            GlyphProvider glyphs = new TrueTypeGlyphProviderDefinition(LastTrain.id(name + ".ttf"), px, 1, TrueTypeGlyphProviderDefinition.Shift.NONE, "")
                .unpack().left().orElseThrow().load(mc.getResourceManager());
            FontSet set = new FontSet(mc.getTextureManager(), LastTrain.id("type/" + name + "_" + px));
            set.reload(List.of(new GlyphProvider.Conditional(glyphs, FontOption.Filter.ALWAYS_PASS)), Set.of());
            return new Face(set, glyphs, new Font(id -> set, false));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Frees every size; they are built again on demand. Called when resources reload. */
    static void clear() {
        for (Type t : values()) {
            t.faces.values().forEach(f -> {
                f.set.close();
                f.provider.close();
            });
            t.faces.clear();
            t.wrapped.clear();
        }
    }

    /** Width in pixels. {@code tracking} is extra space between letters as a share of the size. */
    public int width(String text, int px, float tracking) {
        Font f = font(px);
        if (tracking == 0) {
            return f.width(text);
        }
        float w = 0;
        for (int i = 0; i < text.length(); i++) {
            w += Math.round(f.getSplitter().stringWidth(text.substring(i, i + 1)) + tracking * px);
        }
        return Math.max(0, Math.round(w - tracking * px));
    }

    public int width(String text, int px) {
        return width(text, px, 0);
    }

    /** Breaks a text into as few lines as fit, of about the same length, so that no single word is left over at the end. */
    public List<String> wrap(String text, int px, int maxWidth) {
        return wrapped.computeIfAbsent(new Wrap(text, px, maxWidth), w -> {
            List<String> lines = greedy(text, px, maxWidth);
            int low = maxWidth / 3;
            int high = maxWidth;
            while (lines.size() > 1 && high - low > Math.max(2, px / 3)) {
                int mid = (low + high) / 2;
                List<String> narrower = greedy(text, px, mid);
                boolean fits = narrower.size() == lines.size() && narrower.stream().allMatch(l -> width(l, px) <= mid);
                low = fits ? low : mid;
                high = fits ? mid : high;
            }
            return List.copyOf(greedy(text, px, high));
        });
    }

    /** A word wider than the line is left to stand out rather than broken. */
    private List<String> greedy(String text, int px, int maxWidth) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (!line.isEmpty() && width(line + " " + word, px) > maxWidth) {
                lines.add(line.toString());
                line.setLength(0);
            }
            line.append(line.isEmpty() ? "" : " ").append(word);
        }
        lines.add(line.toString());
        return lines;
    }
}
