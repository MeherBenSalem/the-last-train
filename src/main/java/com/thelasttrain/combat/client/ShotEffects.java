package com.thelasttrain.combat.client;

import com.thelasttrain.combat.Ballistics;
import com.thelasttrain.combat.Tuning;
import com.thelasttrain.combat.TurretAim;
import com.thelasttrain.combat.net.ShotFxPayload;
import com.thelasttrain.combat.net.ShotFxPayload.Impact;
import com.thelasttrain.core.Fx;
import com.thelasttrain.core.FxTarget;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.rendering.fx.client.CameraShake;
import com.thelasttrain.train.CarriagePose;
import com.thelasttrain.train.client.ClientTrain;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Flash, tracer, casing, impacts and sound of a shot: at once for the player's own, on the server's word for everybody else's. */
final class ShotEffects {
    private static boolean leftBarrel;

    private ShotEffects() {}

    /** The player's own shot, from the same calculation the server is about to make. */
    static void own(LocalPlayer p, String weapon, Seen seen, List<Ballistics.End> ends) {
        List<Impact> impacts = new ArrayList<>();
        for (Ballistics.End e : ends) {
            int c = e.struck() != null && seen.train() != null ? TrainPhysics.ride(e.struck().target().entity()).carriage : e.carriage();
            impacts.add(c < 0 || c >= seen.poses().length ? new Impact(-1, e.at(), e.normal(), e.surface())
                : new Impact(c, seen.poses()[c].toLocal(e.at()), seen.poses()[c].dirToLocal(e.normal()), e.surface()));
        }
        Vec3 muzzle = weapon.equals("mounted_turret") ? null : Hands.point(p, "muzzle", 0);
        int c = seen.carriage();
        show(p, weapon, c, muzzle == null ? null : c < 0 ? muzzle : seen.poses()[c].toLocal(muzzle), c < 0 ? seen.dir() : seen.poses()[c].dirToLocal(seen.dir()),
            impacts, true);
        float shake = weapon.equals("mounted_turret") ? Tuning.turret().shake() : Tuning.gun(weapon).shake();
        CameraShake.add(shake * 0.5F, 5);
    }

    static void others(ShotFxPayload s) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !(mc.level.getEntity(s.shooter()) instanceof LivingEntity e) || e == mc.player) {
            return;
        }
        HeldActions.start(e.getId(), "fire");
        ClientTrain t = ClientTrain.get();
        boolean turret = s.weapon().equals("mounted_turret");
        int c = t == null ? -1 : turret ? TurretAim.CARRIAGE : TrainPhysics.ride(e).carriage;
        Vec3 muzzle = Hands.point(e, "muzzle", 1);
        Vec3 look = e.getViewVector(1);
        CarriagePose pose = c < 0 ? null : t.pose(c);
        show(e, s.weapon(), c, turret ? null : pose == null ? muzzle : pose.toLocal(muzzle), pose == null ? look : pose.dirToLocal(look), s.impacts(), false);
        Vec3 from = turret && pose != null ? pose.toWorld(TurretView.gun().muzzle(true)) : muzzle;
        whiz(mc.player, from, s.impacts(), t);
    }

    /** @param muzzle in the frame of the carriage, or null for the mounted gun */
    private static void show(LivingEntity e, String weapon, int c, @javax.annotation.Nullable Vec3 muzzle, Vec3 dir, List<Impact> impacts, boolean mine) {
        ClientTrain t = ClientTrain.get();
        Vec3 from = muzzle;
        Vec3 along = dir;
        if (muzzle == null) {
            leftBarrel = !leftBarrel;
            TurretRig.fired(leftBarrel);
            from = TurretView.gun().muzzle(leftBarrel);
            along = TurretView.gun().direction();
        }
        String kind = weapon.equals("assault_rifle") ? "rifle" : weapon.equals("mounted_turret") ? "turret" : weapon;
        CompoundTag flash = new CompoundTag();
        flash.putString("kind", kind);
        if (mine && muzzle != null) {
            flash.putFloat("scale", 0.75F - 0.25F * FirstPerson.aim()); // close to the eye it would cover the target
        }
        Fx.playLocal("fx.muzzle_flash", c < 0 ? FxTarget.world(from, along) : FxTarget.carriage(c, from, along), flash);
        switch (weapon) {
            case "pistol" -> Sfx.at(c, from, "weapon.pistol_fire", mine ? 1 : 3.5F, 1);
            case "shotgun" -> Sfx.at(c, from, "weapon.shotgun_fire", mine ? 1 : 4.5F, 1);
            case "assault_rifle" -> Sfx.at(c, from, "weapon.rifle_fire", mine ? 1 : 4, 1);
            default -> Sfx.at(c, from, "weapon.mounted_fire", mine ? 1 : 5, 1);
        }
        if (weapon.equals("shotgun")) {
            Tuning.Gun g = Tuning.gun("shotgun");
            Sfx.later(Math.round(g.interval()) - g.pumpTicks(), () -> {
                if (e.isAlive() && HeldActions.of(e.getId()) instanceof HeldActions.Action a && a.name().equals("fire")) {
                    Sfx.hands(e, "weapon.shotgun_pump", 0.85F, 1);
                }
            });
            Sfx.later(Math.round(g.interval()) - g.pumpTicks() + 3, () -> Casings.eject(e, weapon));
        } else {
            Casings.eject(e, weapon);
        }

        int sounds = 0;
        for (Impact i : impacts) {
            Vec3 world = i.carriage() >= 0 && t != null ? t.pose(i.carriage()).toWorld(i.at()) : i.at();
            Vec3 start = c >= 0 && t != null ? t.pose(c).toWorld(from) : from;
            Tracers.add(c, from, c >= 0 && t != null ? t.pose(c).toLocal(world) : world, weapon, mine);
            if (i.surface() == Ballistics.Surface.NONE) {
                continue;
            }
            CompoundTag params = new CompoundTag();
            String fx = switch (i.surface()) {
                case METAL, ARMOUR -> "metal";
                case STONE -> "stone";
                case WOOD -> "wood";
                case GLASS -> "glass";
                case FLESH -> "flesh";
                default -> "";
            };
            if (!fx.isEmpty()) {
                params.putString("kind", fx); // without it the block at the place decides, which suits earth and snow
            }
            if (weapon.equals("shotgun")) {
                params.putFloat("scale", 0.75F);
            } else if (muzzle == null) {
                params.putFloat("scale", 1.5F);
            }
            Fx.playLocal("fx.bullet_impact", i.carriage() >= 0 ? FxTarget.carriage(i.carriage(), i.at(), i.normal()) : FxTarget.world(i.at(), i.normal()), params);
            if (sounds < 2 && start.distanceToSqr(world) > 4) {
                sounds++;
                String id = switch (i.surface()) {
                    case METAL, ARMOUR, GLASS -> "weapon.bullet_metal";
                    case WOOD -> "weapon.bullet_wood";
                    case FLESH -> "weapon.bullet_flesh";
                    default -> "weapon.bullet_concrete";
                };
                Sfx.at(i.carriage(), i.at(), id, 0.7F, i.surface() == Ballistics.Surface.GLASS ? 1.5F : i.surface() == Ballistics.Surface.DIRT ? 0.75F : 1);
            }
        }
    }

    /** A bullet passing close to the listener's head. */
    private static void whiz(LocalPlayer p, Vec3 from, List<Impact> impacts, @javax.annotation.Nullable ClientTrain t) {
        Vec3 ear = p.getEyePosition();
        for (Impact i : impacts) {
            Vec3 to = i.carriage() >= 0 && t != null ? t.pose(i.carriage()).toWorld(i.at()) : i.at();
            Vec3 d = to.subtract(from);
            double length = d.length();
            double along = Mth.clamp(ear.subtract(from).dot(d) / Math.max(length * length, 1.0E-4), 0, 1);
            Vec3 closest = from.add(d.scale(along));
            if (along * length > 4 && (1 - along) * length > 1 && closest.distanceTo(ear) < 2.4) {
                Sfx.near(p, closest, "weapon.bullet_whiz", 0.8F, 1);
                return;
            }
        }
    }
}
