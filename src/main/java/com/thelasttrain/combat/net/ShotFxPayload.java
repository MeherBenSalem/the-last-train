package com.thelasttrain.combat.net;

import com.thelasttrain.LastTrain;
import com.thelasttrain.combat.Ballistics;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** Server to everyone near a shot: who fired what, and where the pellets ended. {@code weapon} is an item id path or "mounted_turret". */
public record ShotFxPayload(int shooter, String weapon, List<Impact> impacts) implements CustomPacketPayload {
    /** @param carriage whose axes {@code at} and {@code normal} use, or -1 */
    public record Impact(int carriage, Vec3 at, Vec3 normal, Ballistics.Surface surface) {
        private void write(FriendlyByteBuf b) {
            b.writeByte(carriage);
            Vectors.write(b, carriage, at);
            b.writeByte((int) (normal.x * 127));
            b.writeByte((int) (normal.y * 127));
            b.writeByte((int) (normal.z * 127));
            b.writeEnum(surface);
        }

        private static Impact read(FriendlyByteBuf b) {
            int c = b.readByte();
            return new Impact(c, Vectors.read(b, c), new Vec3(b.readByte() / 127D, b.readByte() / 127D, b.readByte() / 127D), b.readEnum(Ballistics.Surface.class));
        }
    }

    public static final Type<ShotFxPayload> TYPE = new Type<>(LastTrain.id("combat_shot_fx"));
    public static final StreamCodec<FriendlyByteBuf, ShotFxPayload> CODEC = StreamCodec.ofMember((p, b) -> {
        b.writeVarInt(p.shooter);
        b.writeUtf(p.weapon);
        b.writeByte(p.impacts.size());
        p.impacts.forEach(i -> i.write(b));
    }, b -> {
        int shooter = b.readVarInt();
        String weapon = b.readUtf();
        List<Impact> impacts = new ArrayList<>();
        for (int n = b.readByte(); n > 0; n--) {
            impacts.add(Impact.read(b));
        }
        return new ShotFxPayload(shooter, weapon, impacts);
    });

    @Override
    public Type<ShotFxPayload> type() {
        return TYPE;
    }
}
