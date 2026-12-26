package com.thelasttrain.mechanical.sim;

import java.util.List;

/** The eleven upgrade mounts, named as in the carriage files. */
public final class Upgrades {
    public static final String PLOW = "0/mount_plow";
    public static final String ENGINE = "0/mount_engine";
    public static final String FLOODLIGHTS = "0/mount_floodlights";
    public static final String COOLING = "1/mount_cooling";
    public static final String BOOSTER = "1/mount_booster";
    public static final String FUEL_TANK = "1/mount_fueltank";
    public static final String ARMOR = "2/mount_armor";
    public static final String WINDOWS = "2/mount_windows";
    public static final String STORAGE = "2/mount_storage";
    public static final String ROOF_CAGE = "3/mount_roofcage";
    public static final String TURRET = "3/mount_turret";

    /** What chapter 4 needs before the gate opens. */
    public static final List<String> CORE = List.of(ENGINE, TURRET, BOOSTER, PLOW, ARMOR);
    public static final List<String> ALL = List.of(ENGINE, TURRET, BOOSTER, PLOW, ARMOR, COOLING, WINDOWS, ROOF_CAGE, FLOODLIGHTS, FUEL_TANK, STORAGE);

    private Upgrades() {}

    /** "engine" for "0/mount_engine". */
    public static String name(String mount) {
        return mount.substring("0/mount_".length());
    }

    /** Accepts "engine" or "0/mount_engine". */
    public static String mount(String nameOrMount) {
        for (String m : ALL) {
            if (m.equals(nameOrMount) || name(m).equals(nameOrMount)) {
                return m;
            }
        }
        throw new IllegalArgumentException("Unknown upgrade: " + nameOrMount);
    }
}
