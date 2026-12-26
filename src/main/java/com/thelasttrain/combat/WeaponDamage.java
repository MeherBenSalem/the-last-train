package com.thelasttrain.combat;

import com.thelasttrain.LastTrain;
import javax.annotation.Nullable;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.phys.Vec3;

/** Damage by one of our weapons, with everything a creature may want to react to. */
public final class WeaponDamage extends DamageSource {
    public static final ResourceKey<DamageType> BULLET = ResourceKey.create(Registries.DAMAGE_TYPE, LastTrain.id("bullet"));
    public static final ResourceKey<DamageType> TURRET = ResourceKey.create(Registries.DAMAGE_TYPE, LastTrain.id("turret"));
    public static final ResourceKey<DamageType> MELEE = ResourceKey.create(Registries.DAMAGE_TYPE, LastTrain.id("melee"));

    /** Item id path of the weapon ("shotgun"), or "mounted_turret". */
    public final String weapon;
    /** Name of the {@link HitZones.Zone} that was hit, or "body" or "head". */
    public final String zone;
    public final Vec3 at;
    /** Direction the shot or blow travels. */
    public final Vec3 direction;
    /** Number of pellets of this shot that hit the same target. */
    public final int hits;

    WeaponDamage(ServerLevel level, ResourceKey<DamageType> type, @Nullable ServerPlayer by, String weapon, String zone, Vec3 at, Vec3 direction, int hits) {
        super(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(type), by, by);
        this.weapon = weapon;
        this.zone = zone;
        this.at = at;
        this.direction = direction;
        this.hits = hits;
    }

    public boolean isGunfire() {
        return is(BULLET) || is(TURRET);
    }
}
