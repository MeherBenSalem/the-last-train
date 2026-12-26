package com.thelasttrain.ui;

import com.thelasttrain.LastTrain;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Story moments that belong to the interface alone. The chapter actions in {@link StoryActions} send them. */
public final class StoryPayloads {
    private StoryPayloads() {}

    /** A Morse message that arrives letter by letter. {@code ticks} is the length of the signal itself. */
    public record Morse(Component text, int ticks) implements CustomPacketPayload {
        public static final Type<Morse> TYPE = new Type<>(LastTrain.id("morse"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Morse> CODEC = StreamCodec.composite(ComponentSerialization.STREAM_CODEC, Morse::text,
            ByteBufCodecs.VAR_INT, Morse::ticks, Morse::new);

        @Override
        public Type<Morse> type() {
            return TYPE;
        }
    }

    /** Something written that somebody left behind. */
    public record Note(Component title, Component text, int ticks) implements CustomPacketPayload {
        public static final Type<Note> TYPE = new Type<>(LastTrain.id("story_note"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Note> CODEC = StreamCodec.composite(ComponentSerialization.STREAM_CODEC, Note::title,
            ComponentSerialization.STREAM_CODEC, Note::text, ByteBufCodecs.VAR_INT, Note::ticks, Note::new);

        @Override
        public Type<Note> type() {
            return TYPE;
        }
    }
}
