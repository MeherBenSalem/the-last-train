package com.thelasttrain.configuration;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * The player's own settings, stored in {@code config/lasttrain-client.toml}.
 *
 * <p>Getters are cheap enough to call every frame, safe on any thread, and return defaults until the file is loaded and on a dedicated
 * server. Systems that keep something built from settings can compare {@link #revision()} instead of registering listeners.
 *
 * <pre>
 * if (liveParticles >= ClientSettings.particleBudget()) return;
 * shake *= ClientSettings.cameraShake();
 * gain *= ClientSettings.volume(VolumeChannel.TRAIN);
 * </pre>
 */
public final class ClientSettings {
    /** Stored in place of a visual value that should follow the preset. */
    public static final int FROM_PRESET = -1;

    /** The visual values a preset decides and a player may override. Switches are stored as 0 or 1. */
    public enum Visual {
        PARTICLE_BUDGET("particle_budget", 0, 20000, "Most particles of this mod alive at once"),
        PARTICLE_DENSITY("particle_density", 0, 200, "Percent of the designed number of particles each effect emits"),
        EFFECT_DISTANCE("effect_distance", 16, 256, "Blocks at which particle effects stop being drawn"),
        VOLUMETRICS("volumetrics", 0, 2, "Layered fog and smoke volumes: 0 off, 1 light, 2 full"),
        DETAIL_DISTANCE("detail_distance", 16, 256, "Blocks at which small train, track and scenery details stop being drawn"),
        LIGHT_SHAFTS("light_shafts", 0, 1, "Visible beams from headlights, lamps and searchlights: 0 off, 1 on"),
        SCREEN_EFFECTS("screen_effects", 0, 1, "Full-screen grading, vignettes and grain: 0 off, 1 on");

        public final String key;
        public final int min;
        public final int max;
        private final String comment;

        Visual(String key, int min, int max, String comment) {
            this.key = key;
            this.min = min;
            this.max = max;
            this.comment = comment;
        }

        public boolean isSwitch() {
            return this == LIGHT_SHAFTS || this == SCREEN_EFFECTS;
        }

        public int of(VisualPreset p) {
            return switch (this) {
                case PARTICLE_BUDGET -> p.particleBudget;
                case PARTICLE_DENSITY -> p.particleDensity;
                case EFFECT_DISTANCE -> p.effectDistance;
                case VOLUMETRICS -> p.volumetrics;
                case DETAIL_DISTANCE -> p.detailDistance;
                case LIGHT_SHAFTS -> p.lightShafts ? 1 : 0;
                case SCREEN_EFFECTS -> p.screenEffects ? 1 : 0;
            };
        }
    }

    static final ModConfigSpec SPEC;
    private static final AtomicInteger REVISION = new AtomicInteger();

    private static final ModConfigSpec.EnumValue<VisualPreset> PRESET;
    private static final Map<Visual, ModConfigSpec.IntValue> VISUAL = new EnumMap<>(Visual.class);
    private static final ModConfigSpec.IntValue SHAKE;
    private static final ModConfigSpec.IntValue FLASH;
    private static final ModConfigSpec.IntValue DISTORTION;
    private static final ModConfigSpec.EnumValue<HudVisibility> HUD_VISIBILITY;
    private static final ModConfigSpec.IntValue HUD_SCALE;
    private static final ModConfigSpec.BooleanValue MARKERS;
    private static final ModConfigSpec.BooleanValue SUBTITLES;
    private static final ModConfigSpec.IntValue SUBTITLE_SCALE;
    private static final ModConfigSpec.IntValue SUBTITLE_BACKGROUND;
    private static final Map<VolumeChannel, ModConfigSpec.IntValue> VOLUME = new EnumMap<>(VolumeChannel.class);

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("visual");
        PRESET = b.comment("Quality level. It decides every value below that is -1.").defineEnum("preset", VisualPreset.CINEMATIC);
        for (Visual v : Visual.values()) {
            VISUAL.put(v, b.comment(v.comment + ". -1 follows the preset.").defineInRange(v.key, FROM_PRESET, FROM_PRESET, v.max));
        }
        b.pop().comment("Strength in percent. 0 turns the effect off.").push("comfort");
        SHAKE = b.defineInRange("camera_shake", 100, 0, 100);
        FLASH = b.comment("Lightning, explosions, alarms and flickering lights").defineInRange("flashes", 100, 0, 100);
        DISTORTION = b.comment("Heat haze, shockwaves and view warping").defineInRange("distortion", 100, 0, 100);
        b.pop().push("hud");
        HUD_VISIBILITY = b.defineEnum("visibility", HudVisibility.FULL);
        HUD_SCALE = b.comment("Percent of the normal size").defineInRange("scale", 100, 75, 150);
        MARKERS = b.define("objective_markers", true);
        SUBTITLES = b.define("subtitles", true);
        SUBTITLE_SCALE = b.defineInRange("subtitle_scale", 100, 75, 200);
        SUBTITLE_BACKGROUND = b.comment("Opacity of the panel behind subtitles, in percent").defineInRange("subtitle_background", 55, 0, 100);
        b.pop().comment("Percent. Minecraft's master volume applies on top.").push("volume");
        for (VolumeChannel c : VolumeChannel.values()) {
            VOLUME.put(c, b.defineInRange(c.key(), c.defaultPercent, 0, 100));
        }
        b.pop();
        SPEC = b.build();
    }

    private ClientSettings() {}

    private static <T> T read(ModConfigSpec.ConfigValue<T> v) {
        return SPEC.isLoaded() ? v.get() : v.getDefault();
    }

    private static <T> void write(ModConfigSpec.ConfigValue<T> v, T value) {
        if (SPEC.isLoaded() && !v.get().equals(value)) {
            v.set(value);
            changed();
        }
    }

    static void changed() {
        REVISION.incrementAndGet();
    }

    /** Rises whenever any client setting changes, from the settings screen or from an edit of the file. */
    public static int revision() {
        return REVISION.get();
    }

    /** Writes changes made through the setters to disk. */
    public static void save() {
        if (SPEC.isLoaded()) {
            SPEC.save();
        }
    }

    // ------------------------------------------------------------------ visual quality

    public static VisualPreset preset() {
        return read(PRESET);
    }

    /** Selects a preset and drops every override, so that all visual values follow it. */
    public static void setPreset(VisualPreset preset) {
        write(PRESET, preset);
        VISUAL.values().forEach(v -> write(v, FROM_PRESET));
    }

    /** The value in force, from the override or the preset. */
    public static int visual(Visual v) {
        int own = read(VISUAL.get(v));
        return own < v.min ? v.of(preset()) : own;
    }

    public static void setVisual(Visual v, int value) {
        write(VISUAL.get(v), value == v.of(preset()) ? FROM_PRESET : value);
    }

    /** True when at least one value differs from the chosen preset. */
    public static boolean customised() {
        for (Visual v : Visual.values()) {
            if (visual(v) != v.of(preset())) {
                return true;
            }
        }
        return false;
    }

    /** Most particles of this mod that may be alive at once, over all systems together. */
    public static int particleBudget() {
        return visual(Visual.PARTICLE_BUDGET);
    }

    /** Multiplier for emission rates and burst sizes, 0 to 2. */
    public static float particleDensity() {
        return visual(Visual.PARTICLE_DENSITY) / 100F;
    }

    /** Particle effects further away than this many blocks need not be drawn. */
    public static int effectDistance() {
        return visual(Visual.EFFECT_DISTANCE);
    }

    /** Layered fog and smoke volumes: 0 off (plain fog colour and distance only), 1 light, 2 full. */
    public static int volumetrics() {
        return visual(Visual.VOLUMETRICS);
    }

    /** Small details on the train, track and scenery further away than this many blocks may be left out. */
    public static int detailDistance() {
        return visual(Visual.DETAIL_DISTANCE);
    }

    /** Whether light beams are drawn as visible geometry. The light itself does not depend on this. */
    public static boolean lightShafts() {
        return visual(Visual.LIGHT_SHAFTS) == 1;
    }

    /** Whether full-screen grading, vignettes and grain are drawn. Overlays that carry information ignore this. */
    public static boolean screenEffects() {
        return visual(Visual.SCREEN_EFFECTS) == 1;
    }

    // ------------------------------------------------------------------ comfort

    /** 0 to 1. Multiply every camera movement the player did not cause. */
    public static float cameraShake() {
        return read(SHAKE) / 100F;
    }

    public static void setCameraShake(float strength) {
        write(SHAKE, percent(strength, 0, 100));
    }

    /** 0 to 1. Multiply the brightness step of lightning, explosions, alarms and flicker. At 0 light changes slowly or not at all. */
    public static float flashes() {
        return read(FLASH) / 100F;
    }

    public static void setFlashes(float strength) {
        write(FLASH, percent(strength, 0, 100));
    }

    /** 0 to 1. Multiply heat haze, shockwave refraction and field-of-view warping. */
    public static float distortion() {
        return read(DISTORTION) / 100F;
    }

    public static void setDistortion(float strength) {
        write(DISTORTION, percent(strength, 0, 100));
    }

    // ------------------------------------------------------------------ HUD

    public static HudVisibility hudVisibility() {
        return read(HUD_VISIBILITY);
    }

    public static void setHudVisibility(HudVisibility v) {
        write(HUD_VISIBILITY, v);
    }

    /** 0.75 to 1.5, on top of Minecraft's GUI scale. */
    public static float hudScale() {
        return read(HUD_SCALE) / 100F;
    }

    public static void setHudScale(float scale) {
        write(HUD_SCALE, percent(scale, 75, 150));
    }

    public static boolean objectiveMarkers() {
        return read(MARKERS);
    }

    public static void setObjectiveMarkers(boolean on) {
        write(MARKERS, on);
    }

    public static boolean subtitles() {
        return read(SUBTITLES);
    }

    public static void setSubtitles(boolean on) {
        write(SUBTITLES, on);
    }

    /** 0.75 to 2. */
    public static float subtitleScale() {
        return read(SUBTITLE_SCALE) / 100F;
    }

    public static void setSubtitleScale(float scale) {
        write(SUBTITLE_SCALE, percent(scale, 75, 200));
    }

    /** 0 to 1. */
    public static float subtitleBackground() {
        return read(SUBTITLE_BACKGROUND) / 100F;
    }

    public static void setSubtitleBackground(float opacity) {
        write(SUBTITLE_BACKGROUND, percent(opacity, 0, 100));
    }

    // ------------------------------------------------------------------ sound

    /** 0 to 1. */
    public static float volume(VolumeChannel channel) {
        return read(VOLUME.get(channel)) / 100F;
    }

    public static void setVolume(VolumeChannel channel, float volume) {
        write(VOLUME.get(channel), percent(volume, 0, 100));
    }

    private static int percent(float v, int min, int max) {
        return Math.clamp(Math.round(v * 100), min, max);
    }
}
