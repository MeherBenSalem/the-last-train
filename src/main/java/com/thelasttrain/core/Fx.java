package com.thelasttrain.core;

import com.thelasttrain.LastTrain;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.network.PacketDistributor;

/** Visual effects by name (docs/ASSETS.md section 5). The server asks; each client draws within its own quality settings. */
public final class Fx {
    /** Client-side drawing of one effect. */
    @FunctionalInterface
    public interface Handler {
        void play(FxTarget target, CompoundTag params);
    }

    private static final Map<String, Handler> HANDLERS = new ConcurrentHashMap<>();

    private Fx() {}

    public static void play(ServerLevel level, String id, FxTarget target) {
        play(level, id, target, new CompoundTag());
    }

    public static void play(ServerLevel level, String id, FxTarget target, CompoundTag params) {
        PacketDistributor.sendToPlayersInDimension(level, new Payload(id, target, params));
    }

    /** Called from client set-up only. */
    public static void registerClient(String id, Handler handler) {
        HANDLERS.put(id, handler);
    }

    /** Plays on this client without the server, for effects that follow from state the client already has. */
    public static void playLocal(String id, FxTarget target, CompoundTag params) {
        Handler h = HANDLERS.get(id);
        if (h != null) {
            h.play(target, params);
        }
    }

    public record Payload(String id, FxTarget target, CompoundTag params) implements CustomPacketPayload {
        public static final Type<Payload> TYPE = new Type<>(LastTrain.id("fx"));
        public static final StreamCodec<FriendlyByteBuf, Payload> CODEC = StreamCodec.ofMember(Payload::write, Payload::read);

        private void write(FriendlyByteBuf b) {
            b.writeUtf(id);
            target.write(b);
            b.writeNbt(params);
        }

        private static Payload read(FriendlyByteBuf b) {
            String id = b.readUtf();
            FxTarget target = FxTarget.read(b);
            CompoundTag params = b.readNbt();
            return new Payload(id, target, params == null ? new CompoundTag() : params);
        }

        @Override
        public Type<Payload> type() {
            return TYPE;
        }
    }
}
