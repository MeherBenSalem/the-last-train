package com.thelasttrain.environment;

import com.thelasttrain.LastTrain;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.Vec3;

/**
 * One rigid piece breaking loose. It arrives before the block changes of the same tick, so clients copy the look of the blocks from their
 * own world and no block data has to be sent. An empty piece list with {@code clear} removes all debris.
 */
public record PiecePayload(BlockPos origin, byte[] cells, Vec3 velocity, Vec3 spin, float dust, boolean clear) implements CustomPacketPayload {
    public static final Type<PiecePayload> TYPE = new Type<>(LastTrain.id("piece"));
    public static final StreamCodec<FriendlyByteBuf, PiecePayload> CODEC = StreamCodec.ofMember(PiecePayload::write, PiecePayload::read);

    static PiecePayload removeAll() {
        return new PiecePayload(BlockPos.ZERO, new byte[0], Vec3.ZERO, Vec3.ZERO, 0, true);
    }

    private void write(FriendlyByteBuf b) {
        b.writeBlockPos(origin);
        b.writeByteArray(cells);
        b.writeVector3f(velocity.toVector3f());
        b.writeVector3f(spin.toVector3f());
        b.writeFloat(dust);
        b.writeBoolean(clear);
    }

    private static PiecePayload read(FriendlyByteBuf b) {
        return new PiecePayload(b.readBlockPos(), b.readByteArray(), new Vec3(b.readVector3f()), new Vec3(b.readVector3f()), b.readFloat(), b.readBoolean());
    }

    @Override
    public Type<PiecePayload> type() {
        return TYPE;
    }
}
