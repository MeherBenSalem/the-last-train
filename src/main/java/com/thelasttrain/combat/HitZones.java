package com.thelasttrain.combat;

import java.util.List;
import net.minecraft.world.phys.AABB;

/**
 * Implement on an entity whose body has more than one kind of target, such as armour plates or weak points. Entities without it have a body
 * and a head (the top fifth of the bounding box). The name arrives in {@link WeaponDamage#zone}.
 */
public interface HitZones {
    /**
     * @param box relative to the feet and turned with the body: +Z is where it faces, +X its left, +Y up
     * @param damage multiplier. 0 stops the shot without harm, for example intact armour
     */
    record Zone(String name, AABB box, float damage) {}

    /** The zones as they are now. The nearest one along the shot is hit. */
    List<Zone> hitZones();
}
