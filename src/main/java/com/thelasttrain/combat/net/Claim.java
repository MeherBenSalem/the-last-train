package com.thelasttrain.combat.net;

import com.thelasttrain.combat.Target;
import com.thelasttrain.combat.TargetHistory;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.CarriagePose;
import com.thelasttrain.train.TrainView;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Where a client saw an entity at the moment it fired. The server compares it with where the entity has been
 * ({@link TargetHistory#place}) and never believes more than that.
 *
 * @param carriage whose axes {@code at} uses, or -1 for the world
 * @param yaw of the body, relative to the carriage
 */
public record Claim(int entity, int carriage, Vec3 at, float yaw) {
    public static final int MOST = 10;

    void write(FriendlyByteBuf b) {
        b.writeVarInt(entity);
        b.writeByte(carriage);
        Vectors.write(b, carriage, at);
        b.writeByte(Mth.floor(yaw * 256 / 360));
    }

    static Claim read(FriendlyByteBuf b) {
        int e = b.readVarInt();
        int c = b.readByte();
        return new Claim(e, c, Vectors.read(b, c), b.readByte() * 360F / 256);
    }

    static void writeAll(FriendlyByteBuf b, List<Claim> claims) {
        int n = Math.min(MOST, claims.size());
        b.writeByte(n);
        for (int i = 0; i < n; i++) {
            claims.get(i).write(b);
        }
    }

    static List<Claim> readAll(FriendlyByteBuf b) {
        int n = Math.min(MOST, b.readByte());
        List<Claim> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            out.add(read(b));
        }
        return out;
    }

    /** What the local player sees of an entity at the start of this tick. {@code poses} are the carriages at that moment. */
    public static Claim seen(Entity e, @Nullable TrainView train, CarriagePose[] poses) {
        int c = train == null ? -1 : TrainPhysics.ride(e).carriage;
        Vec3 at = new Vec3(e.xo, e.yo, e.zo);
        float yaw = Target.now(e).yaw();
        return c < 0 ? new Claim(e.getId(), -1, at, Mth.wrapDegrees(yaw)) : new Claim(e.getId(), c, poses[c].toLocal(at), Mth.wrapDegrees(yaw - poses[c].yaw));
    }
}
