package com.thelasttrain.ui;

import com.thelasttrain.LastTrain;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/** Where the crew is and how they are, for the HUD. Needed because clients only know players who are near them. */
public record CrewPayload(List<Member> crew) implements CustomPacketPayload {
    /**
     * @param health 0 to 1
     * @param carriage the carriage {@code pos} is relative to, or -1 for a world position
     */
    public record Member(UUID id, String name, float health, boolean downed, int carriage, Vec3 pos) {}

    public static final Type<CrewPayload> TYPE = new Type<>(LastTrain.id("crew"));
    public static final StreamCodec<FriendlyByteBuf, CrewPayload> CODEC = StreamCodec.ofMember(CrewPayload::write, CrewPayload::read);

    private void write(FriendlyByteBuf b) {
        b.writeCollection(crew, (buf, m) -> {
            buf.writeUUID(m.id);
            buf.writeUtf(m.name);
            buf.writeByte(Math.round(m.health * 100));
            buf.writeBoolean(m.downed);
            buf.writeByte(m.carriage);
            buf.writeFloat((float) m.pos.x).writeFloat((float) m.pos.y).writeFloat((float) m.pos.z);
        });
    }

    private static CrewPayload read(FriendlyByteBuf b) {
        return new CrewPayload(b.readList(buf -> new Member(buf.readUUID(), buf.readUtf(), buf.readByte() / 100F, buf.readBoolean(), buf.readByte(),
            new Vec3(buf.readFloat(), buf.readFloat(), buf.readFloat()))));
    }

    @Override
    public Type<CrewPayload> type() {
        return TYPE;
    }
}
