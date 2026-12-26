package com.thelasttrain.creatures.boss.brute;

import com.thelasttrain.creatures.boss.rig.Skeleton;

/** Pieces of armour. Each breaks off by itself and changes how the Brute fights. */
public enum Plate {
    /** A hatch it holds up as a shield. Without it the claw is free and swipes come faster. */
    LEFT("armor_left"),
    /** Half a blast door on the ramming shoulder. Without it, running into a wall stuns it for longer. */
    RIGHT("armor_right"),
    /** Covers the core. Without it the core lies open, and it charges and slams in anger. */
    CHEST("armor_chest");

    public final String id;
    public final int bone;

    Plate(String id) {
        this.id = id;
        bone = Skeleton.BRUTE.bone(id);
    }

    public static Plate of(String id) {
        for (Plate p : values()) {
            if (p.id.equals(id)) {
                return p;
            }
        }
        return null;
    }
}
