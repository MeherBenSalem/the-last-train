package com.thelasttrain.worldgen;

import com.thelasttrain.LastTrain;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.registries.DeferredRegister;

/** What clients need to draw one gate: which one, whether it is closing or opening, and since when. The server decides. */
public final class GateBlockEntity extends BlockEntity {
    static final DeferredRegister<BlockEntityType<?>> TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, LastTrain.MOD_ID);
    public static final Supplier<BlockEntityType<GateBlockEntity>> TYPE =
        TYPES.register("gate_core", () -> BlockEntityType.Builder.of(GateBlockEntity::new, MapBlocks.get("gate_core")).build(null));

    private String anchor = "";
    private boolean closed;
    /** Game time of the last change. */
    private long since;

    public GateBlockEntity(BlockPos pos, BlockState state) {
        super(TYPE.get(), pos, state);
    }

    public String anchor() {
        return anchor;
    }

    public boolean closed() {
        return closed;
    }

    public long since() {
        return since;
    }

    void show(String anchor, boolean closed, long since) {
        if (level == null || this.anchor.equals(anchor) && this.closed == closed && this.since == since) {
            return;
        }
        this.anchor = anchor;
        this.closed = closed;
        this.since = since;
        setChanged();
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putString("anchor", anchor);
        tag.putBoolean("closed", closed);
        tag.putLong("since", since);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        anchor = tag.getString("anchor");
        closed = tag.getBoolean("closed");
        since = tag.getLong("since");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
