package com.thelasttrain.train;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.PushReaction;

/** Stand-in for a carriage in the entity world. It has no state of its own; position comes from the train. */
public final class CarriageEntity extends Entity {
    private static final EntityDataAccessor<Integer> INDEX = SynchedEntityData.defineId(CarriageEntity.class, EntityDataSerializers.INT);

    public CarriageEntity(EntityType<? extends CarriageEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        noCulling = true;
    }

    public int index() {
        return entityData.get(INDEX);
    }

    void setIndex(int index) {
        entityData.set(INDEX, index);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(INDEX, 0);
    }

    @Override
    public void tick() {
        if (level().isClientSide) {
            TrainView t = TrainAccess.get(level());
            if (t != null) {
                CarriagePose p = t.pose(index());
                setPos(p.x, p.y, p.z);
            }
        }
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {}

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 256 * 256;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public PushReaction getPistonPushReaction() {
        return PushReaction.IGNORE;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
