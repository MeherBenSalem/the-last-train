package com.thelasttrain.worldgen.block;

import net.minecraft.util.StringRepresentable;

/** What a console, lamp or locker shows. FAULT flickers or shows a warning. */
public enum PropMode implements StringRepresentable {
    OFF, ON, FAULT;

    @Override
    public String getSerializedName() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    public static PropMode byName(String name) {
        for (PropMode m : values()) {
            if (m.getSerializedName().equals(name)) {
                return m;
            }
        }
        throw new IllegalArgumentException("Unknown prop mode: " + name);
    }
}
