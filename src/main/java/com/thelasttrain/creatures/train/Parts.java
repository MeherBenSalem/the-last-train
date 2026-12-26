package com.thelasttrain.creatures.train;

import com.thelasttrain.train.TrainView;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Names of the form "carriage/part", as events and mission files use them. */
public final class Parts {
    private Parts() {}

    public static int carriage(String part) {
        return part.charAt(0) - '0';
    }

    public static String name(String part) {
        return part.substring(2);
    }

    public static boolean valid(String part) {
        return part.length() > 2 && part.charAt(1) == '/' && carriage(part) >= 0 && carriage(part) < TrainView.CONSIST.length
            && TrainView.defOf(carriage(part)).dynamic.containsKey(name(part));
    }

    public static boolean open(TrainView train, String part) {
        return train.isOpen(carriage(part), name(part));
    }

    public static boolean window(String part) {
        return name(part).startsWith("window");
    }

    /** Doors, gates, hatches and windows give way to blows. Installed upgrades and other solids do not. */
    public static boolean breakable(String part) {
        String n = name(part);
        return n.startsWith("door_") || n.startsWith("window") || n.equals("rear_gate") || n.equals("hatch");
    }

    /** Middle of the closed part, in its carriage's space. */
    public static Vec3 centre(String part) {
        AABB[] boxes = TrainView.defOf(carriage(part)).dynamic.get(name(part));
        return boxes[0].getCenter();
    }
}
