package com.thelasttrain.rendering.fx;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Every effect id with its budget class. Play one with {@code core.Fx.play(level, id, target, params)}.
 *
 * <p>Parameters that all effects accept: {@code scale} (1), {@code count} (1, multiplies the number of particles), {@code duration} (ticks,
 * for effects that last; or {@code seconds}), {@code color} (0xRRGGBB, tints smoke, light or sparks) and {@code entity} (id of an entity to follow; the target
 * position is then an offset from its feet). The target's direction is where jets, sparks and muzzle flashes point, and the surface normal of
 * impacts.
 *
 * <pre>
 * fx.exhaust_smoke        burst of diesel smoke; duration 40
 * fx.steam_vent           steam jet; duration 40
 * fx.engine_sparks        shower of sparks
 * fx.electrical_arc       jumping bolts; duration 14; to_x, to_y, to_z: end point as an offset
 * fx.dust_cloud           rolling dust
 * fx.falling_debris       tumbling lumps; block: a block id for their texture; radius 2
 * fx.toxic_fog            local cloud of gas; radius 4, duration 200
 * fx.rain_impact          splash
 * fx.bullet_impact        kind: metal, stone, wood, glass or flesh; without it, what is at the target decides
 * fx.infection_spores     drifting motes; radius 1.5, duration 60
 * fx.fire_embers          embers; fire: 1 adds flames and smoke; duration 100
 * fx.booster_flames       jet flame; duration 20
 * fx.ground_shockwave     ring of dust; radius 10; shakes cameras
 * fx.weld_install         welding arc; duration 50
 * fx.flare_smoke          burning flare; duration 600
 * fx.explosion_distant    fireball, smoke column, light; shakes cameras after the sound delay
 * fx.muzzle_flash         flash, light and smoke at the muzzle; kind: pistol, shotgun, rifle or turret
 * fx.colossus_vein_pulse  glow in the veins around the target; strength 1, duration 30
 * fx.camera_shake         strength 0.45 (0.2 a heavy footstep, 1 an explosion next to you), radius 260 (full within a quarter
 *                         of it, none beyond), duration 20
 * fx.lightning            a strike at the target
 * fx.fire                 a fire that keeps burning; duration 400, radius 0.8
 * fx.screen_flash         strength 0.6, color, duration 8
 * </pre>
 */
public final class FxCatalog {
    /** How much of the particle budget an effect may use, and from how far away it is drawn. */
    public enum Budget { LOW, MED, HIGH, CRITICAL }

    private static final Map<String, Budget> ALL = new LinkedHashMap<>();

    static {
        put(Budget.LOW, "rain_impact", "bullet_impact", "muzzle_flash", "camera_shake");
        put(Budget.MED, "exhaust_smoke", "steam_vent", "engine_sparks", "dust_cloud", "infection_spores", "fire_embers", "weld_install", "flare_smoke", "fire");
        put(Budget.HIGH, "electrical_arc", "falling_debris", "toxic_fog", "colossus_vein_pulse", "screen_flash");
        put(Budget.CRITICAL, "booster_flames", "ground_shockwave", "explosion_distant", "lightning");
    }

    private FxCatalog() {}

    private static void put(Budget b, String... names) {
        for (String n : names) {
            ALL.put("fx." + n, b);
        }
    }

    public static Set<String> ids() {
        return ALL.keySet();
    }

    public static Budget budget(String id) {
        return ALL.getOrDefault(id, Budget.MED);
    }
}
