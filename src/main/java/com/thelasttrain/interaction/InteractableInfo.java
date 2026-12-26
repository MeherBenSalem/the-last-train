package com.thelasttrain.interaction;

import com.thelasttrain.LastTrain;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.AABB;

/** What a client knows about an interactable. */
public record InteractableInfo(String id, int carriage, AABB box, Component prompt, int holdTicks, boolean enabled, boolean lever, boolean marker) {
    private static final StreamCodec<RegistryFriendlyByteBuf, InteractableInfo> CODEC = StreamCodec.ofMember(InteractableInfo::write, InteractableInfo::read);

    private void write(RegistryFriendlyByteBuf b) {
        b.writeUtf(id);
        b.writeByte(carriage);
        b.writeDouble(box.minX).writeDouble(box.minY).writeDouble(box.minZ).writeDouble(box.maxX).writeDouble(box.maxY).writeDouble(box.maxZ);
        ComponentSerialization.STREAM_CODEC.encode(b, prompt);
        b.writeVarInt(holdTicks);
        b.writeByte((enabled ? 1 : 0) | (lever ? 2 : 0) | (marker ? 4 : 0));
    }

    private static InteractableInfo read(RegistryFriendlyByteBuf b) {
        String id = b.readUtf();
        int carriage = b.readByte();
        AABB box = new AABB(b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble());
        Component prompt = ComponentSerialization.STREAM_CODEC.decode(b);
        int hold = b.readVarInt();
        int f = b.readByte();
        return new InteractableInfo(id, carriage, box, prompt, hold, (f & 1) != 0, (f & 2) != 0, (f & 4) != 0);
    }

    /** Server to client: new or changed interactables, and ids that are gone. {@code all} replaces the whole list. */
    public record Sync(boolean all, List<InteractableInfo> changed, List<String> removed) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = new Type<>(LastTrain.id("interactables"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Sync> CODEC = StreamCodec.ofMember(Sync::write, Sync::read);

        private void write(RegistryFriendlyByteBuf b) {
            b.writeBoolean(all);
            b.writeCollection(changed, (buf, i) -> InteractableInfo.CODEC.encode((RegistryFriendlyByteBuf) buf, i));
            b.writeCollection(removed, (buf, s) -> buf.writeUtf(s));
        }

        private static Sync read(RegistryFriendlyByteBuf b) {
            return new Sync(b.readBoolean(), b.readList(buf -> InteractableInfo.CODEC.decode((RegistryFriendlyByteBuf) buf)), b.readList(buf -> buf.readUtf()));
        }

        @Override
        public Type<Sync> type() {
            return TYPE;
        }
    }

    /** Client to server. {@code action}: 0 released, 1 pressed, 2 lever up, 3 lever down. The server checks reach, state and hold time. */
    public record Use(String id, int action) implements CustomPacketPayload {
        public static final Type<Use> TYPE = new Type<>(LastTrain.id("interact"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Use> CODEC = StreamCodec.ofMember(
            (u, b) -> b.writeUtf(u.id).writeByte(u.action), b -> new Use(b.readUtf(), b.readByte()));

        @Override
        public Type<Use> type() {
            return TYPE;
        }
    }
}
