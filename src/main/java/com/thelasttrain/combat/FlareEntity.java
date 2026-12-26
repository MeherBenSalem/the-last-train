package com.thelasttrain.combat;

import com.thelasttrain.core.Fx;
import com.thelasttrain.core.FxTarget;
import com.thelasttrain.core.LTSounds;
import com.thelasttrain.physics.TrainPhysics;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A burning flare. It is an item entity so that it rides, slides and collides aboard the train like any dropped item. */
public final class FlareEntity extends ItemEntity {
    private int age;
    @Nullable
    private UUID thrower;
    /** Client: turns while flying. */
    public float spin;
    public float spinO;
    private float spinSpeed = 38;

    public FlareEntity(EntityType<? extends FlareEntity> type, Level level) {
        super(type, level);
        setNeverPickUp();
        setUnlimitedLifetime();
    }

    static FlareEntity burningAt(ServerLevel level, @Nullable ServerPlayer by, Vec3 at, Vec3 velocity) {
        FlareEntity f = new FlareEntity(CombatItems.FLARE_ENTITY.get(), level);
        f.setItem(new ItemStack(CombatItems.EMERGENCY_FLARE.get()));
        f.setNeverPickUp();
        f.setUnlimitedLifetime();
        f.setPos(at);
        f.setDeltaMovement(velocity);
        f.thrower = by == null ? null : by.getUUID();
        return f;
    }

    public boolean burning() {
        return isAlive() && age < Tuning.flare().burnTicks();
    }

    /** 0 when lit, 1 when it goes out. */
    public float burnt() {
        return Math.min(1, age / (float) Tuning.flare().burnTicks());
    }

    @Nullable
    public ServerPlayer thrower() {
        return thrower != null && level() instanceof ServerLevel sl && sl.getPlayerByUUID(thrower) instanceof ServerPlayer p ? p : null;
    }

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        if (!level().isClientSide) {
            LightSources.add(this);
        }
    }

    @Override
    public void onRemovedFromLevel() {
        super.onRemovedFromLevel();
        LightSources.remove(this);
    }

    @Override
    public void tick() {
        Vec3 before = getDeltaMovement();
        boolean wasDown = onGround();
        super.tick();
        age++;
        if (level().isClientSide) {
            spinO = spin;
            spin += spinSpeed;
            if (onGround() || TrainPhysics.ride(this).remote && getDeltaMovement().lengthSqr() < 0.01) {
                spinSpeed *= 0.6F;
                spin = Mth.rotLerp(0.35F, spin, Math.round(spin / 180F) * 180F);
            }
            return;
        }
        if (!wasDown && onGround() && before.y < -0.18) {
            setDeltaMovement(getDeltaMovement().x * 0.7, -before.y * 0.32, getDeltaMovement().z * 0.7);
            sound("weapon.casing", 0.5F, 0.6F);
        } else if (horizontalCollision && before.horizontalDistanceSqr() > 0.02) {
            Vec3 now = getDeltaMovement();
            setDeltaMovement(Math.abs(now.x) < Math.abs(before.x) * 0.5 ? -before.x * 0.3 : now.x, now.y,
                Math.abs(now.z) < Math.abs(before.z) * 0.5 ? -before.z * 0.3 : now.z);
        }
        int every = Math.max(1, Tuning.flare().smokeEvery());
        if (age % every == 1) {
            CompoundTag params = new CompoundTag();
            params.putInt("entity", getId());
            params.putInt("duration", every);
            Fx.play((ServerLevel) level(), "fx.flare_smoke", FxTarget.world(new Vec3(0, 0.15, 0)), params);
        }
        if (age >= Tuning.flare().burnTicks() || getY() < level().getMinBuildHeight() - 16) {
            discard();
        }
    }

    private void sound(String id, float volume, float pitch) {
        ServerLevel level = (ServerLevel) level();
        int c = TrainPhysics.ride(this).carriage;
        if (c >= 0) {
            LTSounds.playOnTrain(level, id, c, TrainPhysics.localPosition(this), volume, pitch);
        } else {
            LTSounds.play(level, id, position(), SoundSource.PLAYERS, volume, pitch);
        }
    }

    @Override
    public void playerTouch(Player player) {}

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("burnt", age);
        if (thrower != null) {
            tag.putUUID("thrower", thrower);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        age = tag.getInt("burnt");
        thrower = tag.hasUUID("thrower") ? tag.getUUID("thrower") : null;
        setNeverPickUp();
        setUnlimitedLifetime();
    }

    @Override
    @Nullable
    public Entity getOwner() {
        return thrower();
    }
}
