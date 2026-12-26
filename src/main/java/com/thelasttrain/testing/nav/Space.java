package com.thelasttrain.testing.nav;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** What a path planner needs to know about its surroundings: the inside of the train, or the world around it. */
public interface Space {
    /** True when nothing solid overlaps the body. Touching is allowed. */
    boolean free(AABB body);

    /** How far the body falls before it lands, or a negative number when there is no floor within {@code max}. */
    double drop(AABB body, double max);

    /** True when feet at this point hold on to a ladder. */
    boolean ladder(Vec3 feet);
}
