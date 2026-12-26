package com.thelasttrain.combat.net;

import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;

/**
 * The view of a player who fires or strikes, as they saw it.
 *
 * @param carriage whose axes {@code from} and {@code dir} use, or -1 for the world
 * @param trainS where the shooter saw the train
 */
public record Aimed(int carriage, Vec3 from, Vec3 dir, double trainS, List<Claim> claims) {
    void write(FriendlyByteBuf b) {
        b.writeByte(carriage);
        Vectors.write(b, carriage, from);
        Vectors.direction(b, dir);
        b.writeDouble(trainS);
        Claim.writeAll(b, claims);
    }

    static Aimed read(FriendlyByteBuf b) {
        int c = b.readByte();
        return new Aimed(c, Vectors.read(b, c), Vectors.direction(b), b.readDouble(), Claim.readAll(b));
    }

    public boolean finite() {
        return Vectors.finite(from) && Vectors.finite(dir) && Double.isFinite(trainS) && dir.lengthSqr() > 0.5
            && claims.stream().allMatch(c -> Vectors.finite(c.at()));
    }
}
