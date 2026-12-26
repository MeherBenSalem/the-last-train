package com.thelasttrain.configuration;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Rules of one world, stored in its {@code serverconfig/lasttrain-server.toml} and sent to clients when they join. A default for new
 * worlds can be placed in {@code defaultconfigs}. Getters return defaults while no world is open.
 */
public final class ServerSettings {
    static final ModConfigSpec SPEC;

    private static final ModConfigSpec.BooleanValue FRIENDLY_FIRE;
    private static final ModConfigSpec.IntValue FRIENDLY_FIRE_DAMAGE;
    private static final ModConfigSpec.EnumValue<EncounterDifficulty> DIFFICULTY;
    private static final ModConfigSpec.IntValue MAX_CREATURES;
    private static final ModConfigSpec.IntValue MAX_ABOARD;
    private static final ModConfigSpec.IntValue INTENSITY;
    private static final ModConfigSpec.IntValue RECOVERY_SECONDS;
    private static final ModConfigSpec.BooleanValue EMERGENCY_SUPPLIES;
    private static final ModConfigSpec.IntValue EMERGENCY_SUPPLY_SECONDS;
    private static final ModConfigSpec.BooleanValue STRAGGLER_RECOVERY;
    private static final ModConfigSpec.IntValue RECORDING_PERMISSION;
    private static final ModConfigSpec.BooleanValue SLOW_MOTION;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("players");
        FRIENDLY_FIRE = b.comment("Whether players can hurt each other").define("friendly_fire", false);
        FRIENDLY_FIRE_DAMAGE = b.comment("Percent of normal damage dealt to teammates when friendly fire is on")
            .defineInRange("friendly_fire_damage", 50, 0, 100);
        b.pop().push("encounters");
        DIFFICULTY = b.comment("Changes how many creatures come, how much they endure and how hard they hit")
            .defineEnum("difficulty", EncounterDifficulty.NORMAL);
        b.pop().comment("Limits within which the game director paces the adventure").push("director");
        MAX_CREATURES = b.comment("Most hostile creatures alive at once").defineInRange("max_creatures", 28, 4, 60);
        MAX_ABOARD = b.comment("Most hostile creatures inside or on the train at once").defineInRange("max_aboard", 8, 0, 24);
        INTENSITY = b.comment("Percent. How hard the director pushes between scripted moments").defineInRange("intensity", 100, 0, 200);
        RECOVERY_SECONDS = b.comment("Shortest quiet time after a fight before the director may start another")
            .defineInRange("recovery_seconds", 25, 0, 180);
        EMERGENCY_SUPPLIES = b.comment("Refill the supply locker when the crew cannot continue without it").define("emergency_supplies", true);
        EMERGENCY_SUPPLY_SECONDS = b.defineInRange("emergency_supply_seconds", 75, 10, 600);
        STRAGGLER_RECOVERY = b.comment("Bring players who fall far behind back to the train").define("straggler_recovery", true);
        b.pop().push("recording");
        RECORDING_PERMISSION = b.comment("Operator level needed for the recording camera and its commands")
            .defineInRange("permission_level", 2, 0, 4);
        SLOW_MOTION = b.comment("Whether recording operators may change the server's tick rate").define("slow_motion", true);
        b.pop();
        SPEC = b.build();
    }

    private ServerSettings() {}

    private static <T> T read(ModConfigSpec.ConfigValue<T> v) {
        return SPEC.isLoaded() ? v.get() : v.getDefault();
    }

    private static <T> void write(ModConfigSpec.ConfigValue<T> v, T value) {
        if (SPEC.isLoaded()) {
            v.set(value);
            SPEC.save();
        }
    }

    public static boolean friendlyFire() {
        return read(FRIENDLY_FIRE);
    }

    public static void setFriendlyFire(boolean on) {
        write(FRIENDLY_FIRE, on);
    }

    /** Multiplier for damage between players: 0 when friendly fire is off. */
    public static float friendlyFireDamage() {
        return friendlyFire() ? read(FRIENDLY_FIRE_DAMAGE) / 100F : 0;
    }

    public static EncounterDifficulty difficulty() {
        return read(DIFFICULTY);
    }

    public static void setDifficulty(EncounterDifficulty d) {
        write(DIFFICULTY, d);
    }

    /** Most hostile creatures alive at once, whoever spawned them. */
    public static int maxCreatures() {
        return read(MAX_CREATURES);
    }

    /** Most hostile creatures inside or on the train at once. */
    public static int maxAboard() {
        return read(MAX_ABOARD);
    }

    /** 0 to 2, normally 1. */
    public static float directorIntensity() {
        return read(INTENSITY) / 100F;
    }

    public static void setDirectorIntensity(float intensity) {
        write(INTENSITY, Math.clamp(Math.round(intensity * 100), 0, 200));
    }

    public static int recoverySeconds() {
        return read(RECOVERY_SECONDS);
    }

    public static boolean emergencySupplies() {
        return read(EMERGENCY_SUPPLIES);
    }

    /** How long the crew must lack something essential before the locker is refilled. */
    public static int emergencySupplySeconds() {
        return read(EMERGENCY_SUPPLY_SECONDS);
    }

    public static boolean stragglerRecovery() {
        return read(STRAGGLER_RECOVERY);
    }

    public static int recordingPermission() {
        return read(RECORDING_PERMISSION);
    }

    public static boolean slowMotionAllowed() {
        return read(SLOW_MOTION);
    }
}
