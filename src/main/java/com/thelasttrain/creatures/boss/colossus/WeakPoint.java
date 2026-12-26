package com.thelasttrain.creatures.boss.colossus;

import com.thelasttrain.creatures.boss.rig.Skeleton;

/** The four glowing growths. The bone name is also the zone name in {@code WeaponDamage}. */
public enum WeakPoint {
    SHOULDER_L("wp_shoulder_l"), SHOULDER_R("wp_shoulder_r"), CHEST("wp_chest"), FOREARM("wp_forearm");

    public final String id;
    public final int bone;
    /** Shown in place of the growth once it has burst. */
    public final int husk;

    WeakPoint(String id) {
        this.id = id;
        bone = Skeleton.COLOSSUS.bone(id);
        husk = Skeleton.COLOSSUS.bone(id.replace("wp_", "husk_"));
    }

    public static WeakPoint of(String id) {
        for (WeakPoint w : values()) {
            if (w.id.equals(id)) {
                return w;
            }
        }
        return null;
    }
}
