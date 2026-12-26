package com.thelasttrain.core;

import com.thelasttrain.train.TrainView;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;

/** Where an effect or sound happens: a fixed place, or a spot on a carriage that moves with it (carriage 0 to 3; -1 is the world). */
public record FxTarget(int carriage, Vec3 pos, Vec3 dir) {
    public static FxTarget world(Vec3 pos) {
        return new FxTarget(-1, pos, new Vec3(0, 1, 0));
    }

    public static FxTarget world(Vec3 pos, Vec3 dir) {
        return new FxTarget(-1, pos, dir);
    }

    public static FxTarget anchor(String name) {
        Anchors.Anchor a = Anchors.get(name);
        return world(a.pos(), Vec3.directionFromRotation(0, a.yaw()));
    }

    /** Position and direction in carriage-local axes. */
    public static FxTarget carriage(int carriage, Vec3 local, Vec3 localDir) {
        return new FxTarget(carriage, local, localDir);
    }

    public Vec3 worldPos(@Nullable TrainView train) {
        return carriage < 0 || train == null ? pos : train.pose(carriage).toWorld(pos);
    }

    public Vec3 worldDir(@Nullable TrainView train) {
        return carriage < 0 || train == null ? dir : train.pose(carriage).dirToWorld(dir);
    }

    void write(FriendlyByteBuf b) {
        b.writeByte(carriage);
        b.writeVec3(pos);
        b.writeVec3(dir);
    }

    static FxTarget read(FriendlyByteBuf b) {
        return new FxTarget(b.readByte(), b.readVec3(), b.readVec3());
    }
}
