package com.thelasttrain.combat.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;

/** Places in a carriage fit in floats; places in the world, thousands of blocks from the origin, do not. */
final class Vectors {
    private Vectors() {}

    static void write(FriendlyByteBuf b, int carriage, Vec3 v) {
        if (carriage < 0) {
            b.writeVec3(v);
        } else {
            direction(b, v);
        }
    }

    static Vec3 read(FriendlyByteBuf b, int carriage) {
        return carriage < 0 ? b.readVec3() : direction(b);
    }

    static void direction(FriendlyByteBuf b, Vec3 v) {
        b.writeFloat((float) v.x);
        b.writeFloat((float) v.y);
        b.writeFloat((float) v.z);
    }

    static Vec3 direction(FriendlyByteBuf b) {
        return new Vec3(b.readFloat(), b.readFloat(), b.readFloat());
    }

    static boolean finite(Vec3 v) {
        return Double.isFinite(v.x) && Double.isFinite(v.y) && Double.isFinite(v.z);
    }
}
