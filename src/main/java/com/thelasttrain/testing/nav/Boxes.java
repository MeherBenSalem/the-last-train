package com.thelasttrain.testing.nav;

import net.minecraft.world.phys.AABB;

/** Plain box arithmetic shared by the spaces. */
final class Boxes {
    static final double TOUCH = 1.0E-3;

    private Boxes() {}

    static boolean overlap(AABB a, AABB b) {
        return a.maxX > b.minX + TOUCH && a.minX < b.maxX - TOUCH && a.maxY > b.minY + TOUCH && a.minY < b.maxY - TOUCH
            && a.maxZ > b.minZ + TOUCH && a.minZ < b.maxZ - TOUCH;
    }

    /** Free fall of {@code a} until it rests on {@code b}, or {@code none} when it passes by or starts inside. */
    static double fall(AABB a, AABB b, double none) {
        boolean above = a.maxX > b.minX + TOUCH && a.minX < b.maxX - TOUCH && a.maxZ > b.minZ + TOUCH && a.minZ < b.maxZ - TOUCH;
        double d = a.minY - b.maxY;
        return above && d >= -TOUCH && d < none ? Math.max(d, 0) : none;
    }
}
