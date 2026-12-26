package com.thelasttrain.mechanical;

import com.thelasttrain.core.FxTarget;
import com.thelasttrain.train.CarriageDef;
import com.thelasttrain.train.TrainView;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Where the named parts are, in carriage coordinates. */
public final class PartSpots {
    private PartSpots() {}

    public static int carriage(String part) {
        return part.charAt(0) - '0';
    }

    /** The interaction box, or the solid box for doors and windows without one. Null when the carriage has no such part. */
    public static AABB box(String part) {
        CarriageDef def = TrainView.defOf(carriage(part));
        String name = part.substring(2);
        var parts = def.raw.getAsJsonObject("parts");
        if (parts != null && parts.has(name)) {
            return CarriageDef.readBox(parts.getAsJsonArray(name));
        }
        AABB[] solid = def.dynamic.get(name);
        if (solid == null || solid.length == 0) {
            return null;
        }
        AABB b = solid[0];
        for (AABB s : solid) {
            b = b.minmax(s);
        }
        return b;
    }

    public static Vec3 centre(String part) {
        AABB b = box(part);
        return b == null ? new Vec3(0, 2.5, 0) : b.getCenter();
    }

    /** An effect at the part, aimed at the middle of the aisle, or upwards from the roof. */
    public static FxTarget target(String part) {
        Vec3 c = centre(part);
        Vec3 dir = c.y > 4.4 || Math.abs(c.x) < 0.3 ? new Vec3(0, 1, 0) : new Vec3(-Math.signum(c.x), 0.35, 0).normalize();
        return FxTarget.carriage(carriage(part), c, dir);
    }
}
