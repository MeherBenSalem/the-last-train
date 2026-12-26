package com.thelasttrain.ui.client;

import com.thelasttrain.configuration.ClientSettings;
import com.thelasttrain.configuration.ClientSettings.Visual;
import com.thelasttrain.configuration.HudVisibility;
import com.thelasttrain.configuration.VisualPreset;
import com.thelasttrain.configuration.VolumeChannel;
import java.util.List;
import java.util.Locale;
import java.util.function.IntFunction;
import javax.annotation.Nullable;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;

/** Every setting of the player's own, on four pages. Written to disk when the screen closes. */
public final class SettingsScreen extends PanelScreen {
    private static int page;

    public SettingsScreen(@Nullable Screen parent) {
        super(parent, "settings.lasttrain.", "visuals", "comfort", "interface", "sound");
    }

    @Override
    protected int page() {
        return page;
    }

    @Override
    protected void setPage(int next) {
        page = next;
    }

    @Override
    protected KeyMapping key() {
        return Keys.SETTINGS;
    }

    @Override
    boolean showsHud() {
        return page == 2;
    }

    private static String percent(int v) {
        return v + "%";
    }

    private String strength(int v) {
        return v == 0 ? word("off") : percent(v);
    }

    private static String metres(int v) {
        return I18n.get("settings.lasttrain.metres", v);
    }

    private void visual(Visual v, int step, IntFunction<String> text) {
        slider(v.key, v.min, v.max, step, () -> ClientSettings.visual(v), x -> ClientSettings.setVisual(v, x), text, () -> v.of(ClientSettings.preset()));
    }

    @Override
    protected void build() {
        switch (page) {
            case 0 -> {
                options("preset", 3, () -> ClientSettings.preset().ordinal(), v -> ClientSettings.setPreset(VisualPreset.values()[v]),
                    v -> word("preset." + VisualPreset.values()[v].name().toLowerCase(Locale.ROOT)));
                visual(Visual.PARTICLE_BUDGET, 200, Integer::toString);
                visual(Visual.PARTICLE_DENSITY, 5, SettingsScreen::percent);
                visual(Visual.EFFECT_DISTANCE, 8, SettingsScreen::metres);
                visual(Visual.DETAIL_DISTANCE, 8, SettingsScreen::metres);
                options("volumetrics", 3, ClientSettings::volumetrics, v -> ClientSettings.setVisual(Visual.VOLUMETRICS, v), v -> word("volumetrics." + v));
                toggle("light_shafts", ClientSettings::lightShafts, on -> ClientSettings.setVisual(Visual.LIGHT_SHAFTS, on ? 1 : 0));
                toggle("screen_effects", ClientSettings::screenEffects, on -> ClientSettings.setVisual(Visual.SCREEN_EFFECTS, on ? 1 : 0));
                buttons("reset", ClientSettings::customised, i -> ClientSettings.setPreset(ClientSettings.preset()), "reset.action");
            }
            case 1 -> {
                slider("camera_shake", 0, 100, 5, () -> Math.round(ClientSettings.cameraShake() * 100), v -> ClientSettings.setCameraShake(v / 100F),
                    this::strength, null);
                slider("flashes", 0, 100, 5, () -> Math.round(ClientSettings.flashes() * 100), v -> ClientSettings.setFlashes(v / 100F), this::strength, null);
                slider("distortion", 0, 100, 5, () -> Math.round(ClientSettings.distortion() * 100), v -> ClientSettings.setDistortion(v / 100F),
                    this::strength, null);
            }
            case 2 -> {
                options("hud", 3, () -> ClientSettings.hudVisibility().ordinal(), v -> ClientSettings.setHudVisibility(HudVisibility.values()[v]),
                    v -> word("hud." + HudVisibility.values()[v].name().toLowerCase(Locale.ROOT)));
                slider("hud_scale", 75, 150, 5, () -> Math.round(ClientSettings.hudScale() * 100), v -> ClientSettings.setHudScale(v / 100F),
                    SettingsScreen::percent, () -> 100);
                toggle("markers", ClientSettings::objectiveMarkers, ClientSettings::setObjectiveMarkers);
                toggle("subtitles", ClientSettings::subtitles, ClientSettings::setSubtitles);
                slider("subtitle_scale", 75, 200, 5, () -> Math.round(ClientSettings.subtitleScale() * 100), v -> ClientSettings.setSubtitleScale(v / 100F),
                    SettingsScreen::percent, () -> 100);
                slider("subtitle_background", 0, 100, 5, () -> Math.round(ClientSettings.subtitleBackground() * 100),
                    v -> ClientSettings.setSubtitleBackground(v / 100F), this::strength, null);
            }
            default -> {
                for (VolumeChannel ch : VolumeChannel.values()) {
                    slider("volume." + ch.key(), 0, 100, 5, () -> Math.round(ClientSettings.volume(ch) * 100), v -> ClientSettings.setVolume(ch, v / 100F),
                        this::strength, null);
                }
            }
        }
    }

    /** Whether values differ from the preset, and a sample of the subtitles while they are being set up. */
    @Override
    protected void extra(Canvas c, String key, int x, int y, int width) {
        if (page == 0 && ClientSettings.customised()) {
            for (String line : Type.TEXT.wrap(word("customised"), px(10), width)) {
                c.text(Type.TEXT, line, x, y, px(10), Palette.AMBER);
                y += px(12);
            }
        }
        if (page == 2 && ClientSettings.subtitles() && key.startsWith(word("subtitles").substring(0, 6))) {
            int s = c.u(13 * ClientSettings.subtitleScale());
            List<String> lines = Type.TEXT.wrap(word("sample"), s, c.w - x - px(24));
            int widest = lines.stream().mapToInt(l -> Type.TEXT.width(l, s)).max().orElse(0);
            c.rect(x, y, x + widest + px(16), y + Math.round(s * 1.2F * lines.size()) + px(8), Palette.a(Palette.BLACK, ClientSettings.subtitleBackground() * 1.25F));
            for (int i = 0; i < lines.size(); i++) {
                c.text(Type.TEXT, lines.get(i), x + px(8), y + px(4) + Math.round(s * (0.86F + 1.2F * i)), s, Palette.INK);
            }
        }
    }

    @Override
    public void removed() {
        ClientSettings.save();
    }
}
