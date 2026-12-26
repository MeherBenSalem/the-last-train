package com.thelasttrain.missions.net;

import com.thelasttrain.LastTrain;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * What the crew is doing now. Sent when anything in it changes and at login.
 *
 * @param active false when no adventure is running; everything else is then empty
 * @param entries open objectives in reading order, followed by those finished in the current step
 */
public record ObjectivesPayload(boolean active, boolean paused, int chapter, Component chapterTitle, List<Entry> entries) implements CustomPacketPayload {
    public static final ObjectivesPayload NONE = new ObjectivesPayload(false, false, 0, Component.empty(), List.of());
    public static final Type<ObjectivesPayload> TYPE = new Type<>(LastTrain.id("objectives"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ObjectivesPayload> CODEC = StreamCodec.ofMember(ObjectivesPayload::write, ObjectivesPayload::read);

    /**
     * @param progress and {@code goal}: goal is 0 when there is nothing to count
     * @param markers places to point at: a map anchor ("depot.fuel_cage") or a train part ("0/fuel_port")
     */
    public record Entry(String id, Component text, boolean done, boolean optional, int progress, int goal, List<String> markers) {
        private void write(RegistryFriendlyByteBuf b) {
            b.writeUtf(id);
            ComponentSerialization.STREAM_CODEC.encode(b, text);
            b.writeBoolean(done);
            b.writeBoolean(optional);
            b.writeVarInt(progress);
            b.writeVarInt(goal);
            b.writeCollection(markers, (buf, m) -> buf.writeUtf(m));
        }

        private static Entry read(RegistryFriendlyByteBuf b) {
            return new Entry(b.readUtf(), ComponentSerialization.STREAM_CODEC.decode(b), b.readBoolean(), b.readBoolean(), b.readVarInt(),
                b.readVarInt(), b.readList(buf -> buf.readUtf()));
        }
    }

    private void write(RegistryFriendlyByteBuf b) {
        b.writeBoolean(active);
        b.writeBoolean(paused);
        b.writeVarInt(chapter);
        ComponentSerialization.STREAM_CODEC.encode(b, chapterTitle);
        b.writeVarInt(entries.size());
        entries.forEach(e -> e.write(b));
    }

    private static ObjectivesPayload read(RegistryFriendlyByteBuf b) {
        boolean active = b.readBoolean();
        boolean paused = b.readBoolean();
        int chapter = b.readVarInt();
        Component title = ComponentSerialization.STREAM_CODEC.decode(b);
        Entry[] entries = new Entry[Math.min(b.readVarInt(), 64)];
        for (int i = 0; i < entries.length; i++) {
            entries[i] = Entry.read(b);
        }
        return new ObjectivesPayload(active, paused, chapter, title, List.of(entries));
    }

    @Override
    public Type<ObjectivesPayload> type() {
        return TYPE;
    }
}
