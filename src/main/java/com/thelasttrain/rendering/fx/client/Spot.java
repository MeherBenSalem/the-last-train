package com.thelasttrain.rendering.fx.client;

import com.thelasttrain.core.FxTarget;
import com.thelasttrain.train.CarriagePose;
import com.thelasttrain.train.client.ClientTrain;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Where an effect happens, followed over time: a place, a spot on a moving carriage, or an entity. Inside a carriage particles live in
 * carriage space, so sparks fall straight in a moving train; outside they start with its velocity and are left behind.
 */
final class Spot {
    private final FxTarget target;
    private final int entity;
    final boolean indoors;

    Spot(FxTarget target, CompoundTag params) {
        this.target = target;
        this.entity = params.contains("entity") ? params.getInt("entity") : -1;
        this.indoors = target.carriage() >= 0 && FxFrame.indoors(target.pos());
    }

    @Nullable
    private Entity entity() {
        return entity < 0 || Minecraft.getInstance().level == null ? null : Minecraft.getInstance().level.getEntity(entity);
    }

    /** False once the thing it follows is gone. */
    boolean exists() {
        return entity < 0 ? target.carriage() < 0 || ClientTrain.get() != null : entity() != null;
    }

    Vec3 world() {
        Entity e = entity();
        return e != null ? e.position().add(target.pos()) : target.worldPos(ClientTrain.get());
    }

    /** Position as drawn this frame. */
    Vec3 drawn(float partial) {
        Entity e = entity();
        if (e != null) {
            return new Vec3(Mth.lerp(partial, e.xo, e.getX()), Mth.lerp(partial, e.yo, e.getY()), Mth.lerp(partial, e.zo, e.getZ())).add(target.pos());
        }
        if (target.carriage() >= 0 && FxFrame.NOW.train != null) {
            return FxFrame.NOW.pose(target.carriage()).toWorld(target.pos());
        }
        return target.pos();
    }

    Vec3 worldDir() {
        return target.worldDir(ClientTrain.get()).normalize();
    }

    /** Direction in the space particles are spawned in. */
    Vec3 dir() {
        return indoors ? target.dir().normalize() : worldDir();
    }

    double distance() {
        Vec3 w = world();
        return FxFrame.NOW.distance(w.x, w.y, w.z);
    }

    private Vec3 inherited() {
        Entity e = entity();
        if (e != null) {
            return e.position().subtract(e.xo, e.yo, e.zo);
        }
        ClientTrain t = ClientTrain.get();
        return target.carriage() < 0 || t == null ? Vec3.ZERO : t.velocity(target.carriage());
    }

    /** Spawns at an offset, both offset and velocity in the space of {@link #dir()}. Outside, the velocity of the carrier is added. */
    @Nullable
    Particles.P spawn(ParticleSpec spec, double dx, double dy, double dz, double vx, double vy, double vz) {
        if (indoors) {
            Vec3 p = target.pos();
            return Particles.spawn(spec, target.carriage(), p.x + dx, p.y + dy, p.z + dz, vx, vy, vz);
        }
        Vec3 p = world();
        Vec3 v = inherited();
        // Spread along this tick's movement, or a fast train would leave a dotted line.
        double back = v.lengthSqr() > 1.0E-4 ? Particles.RANDOM.nextDouble() : 0;
        return Particles.spawn(spec, -1, p.x + dx - v.x * back, p.y + dy - v.y * back, p.z + dz - v.z * back, vx + v.x, vy + v.y, vz + v.z);
    }

    /** Sprays in a cone around {@code dir}: {@code speed} along it, {@code spread} sideways. */
    @Nullable
    Particles.P spray(ParticleSpec spec, Vec3 dir, double jitter, double speed, double spread) {
        double s = speed * Particles.rnd(0.45F, 1.2F);
        return spawn(spec, Particles.bell() * jitter, Particles.bell() * jitter, Particles.bell() * jitter,
            dir.x * s + Particles.bell() * spread, dir.y * s + Particles.bell() * spread, dir.z * s + Particles.bell() * spread);
    }

    /** The carriage pose as drawn, for effects that need axes; null for places in the world. */
    @Nullable
    CarriagePose pose() {
        return target.carriage() >= 0 && FxFrame.NOW.train != null ? FxFrame.NOW.pose(target.carriage()) : null;
    }
}
