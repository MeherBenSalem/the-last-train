package com.thelasttrain.missions.net;

import com.thelasttrain.LastTrain;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Final statistics, sent once at the overlook and again to anyone who reconnects afterwards.
 *
 * @param seconds played, without pauses
 * @param chapterSeconds one entry per chapter played, chapter 1 first
 * @param distance metres travelled by rail
 * @param topSpeed metres per second
 * @param restores how often the crew went back to a checkpoint
 * @param hull 0 to 1 for each carriage, front to rear
 * @param upgrades installed mounts, such as "0/mount_plow"
 */
public record StatsPayload(int seconds, List<Integer> chapterSeconds, float distance, float topSpeed, int restores, List<Float> hull,
                           List<String> upgrades, List<Choice> choices, List<Crew> crew) implements CustomPacketPayload {
    /** A decision the crew made: the question and what they picked, ready to show. */
    public record Choice(int chapter, Component question, Component answer) {}

    /** @param metresOnFoot walked away from the train */
    public record Crew(UUID id, String name, int kills, int downs, int revives, int repairs, int upgrades, int metresOnFoot) {}

    public static final Type<StatsPayload> TYPE = new Type<>(LastTrain.id("stats"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StatsPayload> CODEC = StreamCodec.ofMember(StatsPayload::write, StatsPayload::read);

    private void write(RegistryFriendlyByteBuf b) {
        b.writeVarInt(seconds);
        b.writeCollection(chapterSeconds, (buf, v) -> buf.writeVarInt(v));
        b.writeFloat(distance);
        b.writeFloat(topSpeed);
        b.writeVarInt(restores);
        b.writeCollection(hull, (buf, v) -> buf.writeFloat(v));
        b.writeCollection(upgrades, (buf, v) -> buf.writeUtf(v));
        b.writeCollection(choices, (buf, c) -> {
            buf.writeVarInt(c.chapter);
            ComponentSerialization.STREAM_CODEC.encode((RegistryFriendlyByteBuf) buf, c.question);
            ComponentSerialization.STREAM_CODEC.encode((RegistryFriendlyByteBuf) buf, c.answer);
        });
        b.writeCollection(crew, (buf, c) -> {
            buf.writeUUID(c.id);
            buf.writeUtf(c.name);
            buf.writeVarInt(c.kills).writeVarInt(c.downs).writeVarInt(c.revives).writeVarInt(c.repairs).writeVarInt(c.upgrades).writeVarInt(c.metresOnFoot);
        });
    }

    private static StatsPayload read(RegistryFriendlyByteBuf b) {
        return new StatsPayload(b.readVarInt(), b.readList(buf -> buf.readVarInt()), b.readFloat(), b.readFloat(), b.readVarInt(),
            b.readList(buf -> buf.readFloat()), b.readList(buf -> buf.readUtf()),
            b.readList(buf -> new Choice(buf.readVarInt(), ComponentSerialization.STREAM_CODEC.decode((RegistryFriendlyByteBuf) buf),
                ComponentSerialization.STREAM_CODEC.decode((RegistryFriendlyByteBuf) buf))),
            b.readList(buf -> new Crew(buf.readUUID(), buf.readUtf(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                buf.readVarInt(), buf.readVarInt())));
    }

    @Override
    public Type<StatsPayload> type() {
        return TYPE;
    }
}
