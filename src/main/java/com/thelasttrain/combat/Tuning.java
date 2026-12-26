package com.thelasttrain.combat;

import com.google.gson.FieldNamingPolicy;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thelasttrain.LastTrain;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * Every balance number of the combat module, from {@code data/lasttrain/lasttrain/combat/*.json}. The server sends its version to clients,
 * because clients predict their own shots. Times are ticks, distances blocks, spread and recoil degrees.
 */
public final class Tuning {
    /**
     * @param interval ticks between shots
     * @param damage per pellet, before falloff
     * @param headshot damage multiplier
     * @param farDamage share of the damage left at {@code falloffEnd}
     * @param bloom spread added by each shot; {@code bloomRecovery} is lost per tick
     * @param zoom share of the field of view removed when aiming
     * @param recoilReturn share of the climb that settles back by itself
     * @param insertTick tick of the reload at which the rounds count as loaded
     * @param shellTicks above 0 for weapons loaded one round at a time; {@code reloadTicks} is then the start and end movement
     * @param noise radius within which creatures hear it
     * @param trainDamage damage to windows and doors of the train
     */
    public record Gun(String ammo, int magazine, float interval, boolean automatic, int pellets, float damage, float headshot, float falloffStart,
                      float falloffEnd, float farDamage, float range, float hipSpread, float aimSpread, float moveSpread, float bloom, float bloomMax,
                      float bloomRecovery, int aimTicks, float zoom, float aimSpeed, float carrySpeed, float recoilPitch, float recoilYaw,
                      float recoilReturn, float shake, int reloadTicks, int emptyReloadTicks, int insertTick, int shellTicks, int pumpTicks,
                      float noise, float knockback, float trainDamage) {
        /** Damage of one pellet at a distance. */
        public float damageAt(double distance) {
            return damage * falloff(distance, falloffStart, falloffEnd, farDamage);
        }

        /** Degrees of random deviation. {@code aim} is 0 from the hip to 1 fully aimed; {@code moving} 0 standing to 1 running. */
        public float spread(float aim, float moving, float bloomNow) {
            return hipSpread + (aimSpread - hipSpread) * aim + moveSpread * moving * (1 - 0.7F * aim) + bloomNow * (1 - 0.45F * aim);
        }
    }

    /**
     * @param windup ticks from the start of the swing to the blow
     * @param recovery ticks from the start of the swing until the next one may start
     * @param arc half-angle in which targets are hit
     */
    public record Melee(float damage, float headshot, int windup, int recovery, float reach, float arc, int targets, float knockback, float noise,
                        float trainDamage) {}

    public record Flashlight(float range, float halfAngle, float nearRange, int lightLevel) {}

    public record Flare(int burnTicks, float radius, int lightLevel, float throwSpeed, int throwTicks, int smokeEvery) {}

    public record MedicalKit(int useTicks, float heal) {}

    public record Radio(float pingRange, int pingTicks, int cooldown) {}

    public record Vest(float armor, float toughness, float knockbackResistance, float speed, float biteReduction) {}

    private record Equipment(Map<String, Integer> ammoPacks, Flashlight flashlight, Flare flare, MedicalKit medicalKit, Radio radio, Vest vest) {}

    /** Turret angles are in the carriage's frame; {@code pivot} and {@code seatHeight} are carriage-local. */
    public record Turret(float turnSpeed, float pitchSpeed, float pitchUp, float pitchDown, float interval, float damage, float headshot,
                         float falloffStart, float falloffEnd, float farDamage, float range, float spread, float heatPerShot, float cooling,
                         float resumeHeat, int capacity, int reloadTicks, int insertTick, float noise, float knockback, float trainDamage,
                         float recoilPitch, float shake, int spinUp, List<Double> pivot, float seatRadius, float seatHeight, float eyeHeight,
                         float muzzleLength, float muzzleSide) {
        public float damageAt(double distance) {
            return damage * falloff(distance, falloffStart, falloffEnd, farDamage);
        }
    }

    /**
     * @param crawlSpeed share of walking speed
     * @param wipeDelay ticks between the last player going down and the TeamWiped event
     * @param wipeFallback ticks after which a wiped crew gets up by itself, should nothing have restored a checkpoint
     */
    public record Downed(float crawlSpeed, int reviveTicks, int medicalKitTicks, float revivedHealth, float medicalKitHealth, int vulnerableTicks,
                         float vulnerableDamage, float vulnerableSpeed, int wipeDelay, int wipeFallback) {}

    private static final String FOLDER = "lasttrain/combat";
    private static final List<String> FILES = List.of("firearms", "melee", "equipment", "turret", "downed");
    private static final Gson GSON = new GsonBuilder().setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).create();

    private static volatile Tuning current = builtIn();

    private final Map<String, String> source;
    private final Map<String, Gun> guns = new HashMap<>();
    private final Map<String, Melee> melee = new HashMap<>();
    private final Equipment equipment;
    private final Turret turret;
    private final Downed downed;

    private Tuning(Map<String, String> source) {
        this.source = source;
        object("firearms").entrySet().forEach(e -> guns.put(e.getKey(), GSON.fromJson(e.getValue(), Gun.class)));
        object("melee").entrySet().forEach(e -> melee.put(e.getKey(), GSON.fromJson(e.getValue(), Melee.class)));
        equipment = GSON.fromJson(object("equipment"), Equipment.class);
        turret = GSON.fromJson(object("turret"), Turret.class);
        downed = GSON.fromJson(object("downed"), Downed.class);
    }

    private JsonObject object(String file) {
        return JsonParser.parseString(source.get(file)).getAsJsonObject();
    }

    private static Tuning builtIn() {
        Map<String, String> files = new LinkedHashMap<>();
        for (String f : FILES) {
            try (InputStream in = Tuning.class.getResourceAsStream("/data/" + LastTrain.MOD_ID + "/" + FOLDER + "/" + f + ".json")) {
                files.put(f, JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).toString());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return new Tuning(files);
    }

    private static float falloff(double distance, float start, float end, float far) {
        double t = Math.clamp((distance - start) / Math.max(end - start, 0.01), 0, 1);
        return (float) (1 + (far - 1) * t);
    }

    public static Gun gun(String id) {
        return current.guns.get(id);
    }

    public static Melee melee(String id) {
        return current.melee.get(id);
    }

    public static int roundsPerPack(String ammo) {
        return current.equipment.ammoPacks.getOrDefault(ammo, 1);
    }

    public static Flashlight flashlight() {
        return current.equipment.flashlight;
    }

    public static Flare flare() {
        return current.equipment.flare;
    }

    public static MedicalKit medicalKit() {
        return current.equipment.medicalKit;
    }

    public static Radio radio() {
        return current.equipment.radio;
    }

    public static Vest vest() {
        return current.equipment.vest;
    }

    public static Turret turret() {
        return current.turret;
    }

    public static Downed downed() {
        return current.downed;
    }

    /** The files as text, for sending to clients. */
    public static Map<String, String> files() {
        return current.source;
    }

    /** Replaces the numbers. A broken file keeps the previous ones, so a typing error never stops a session. */
    public static void accept(Map<String, String> files) {
        try {
            Map<String, String> all = new LinkedHashMap<>(current.source);
            all.putAll(files);
            current = new Tuning(all);
        } catch (RuntimeException e) {
            LastTrain.LOG.error("Combat numbers were not changed, because a file could not be read", e);
        }
    }

    static final class Loader extends SimpleJsonResourceReloadListener {
        Loader() {
            super(new Gson(), FOLDER);
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
            Map<String, String> mine = new HashMap<>();
            files.forEach((id, json) -> {
                if (id.getNamespace().equals(LastTrain.MOD_ID) && FILES.contains(id.getPath())) {
                    mine.put(id.getPath(), json.toString());
                }
            });
            Tuning.accept(mine);
        }
    }
}
