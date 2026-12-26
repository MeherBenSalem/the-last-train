package com.thelasttrain.combat.client;

import com.thelasttrain.combat.net.ActionPayload;
import com.thelasttrain.combat.net.PingPayload;
import com.thelasttrain.combat.net.ShotFxPayload;
import com.thelasttrain.combat.net.ShotResultPayload;
import com.thelasttrain.combat.net.StancePayload;
import com.thelasttrain.combat.net.TurretStatePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;

/** Client side of the combat packets. */
public final class CombatClientNet {
    private CombatClientNet() {}

    public static void action(ActionPayload p) {
        HeldActions.start(p.entity(), p.action());
        if (Minecraft.getInstance().level != null && Minecraft.getInstance().level.getEntity(p.entity()) instanceof LivingEntity e) {
            Sfx.action(e, p.action());
        }
    }

    public static void ping(PingPayload p) {
        RadioPings.add(p);
    }

    public static void stance(StancePayload p) {
        HeldActions.aim(p.entity(), p.aiming());
    }

    public static void result(ShotResultPayload p) {
        WeaponInput.result(p);
    }

    public static void shot(ShotFxPayload p) {
        ShotEffects.others(p);
    }

    public static void turret(TurretStatePayload p) {
        TurretView.accept(p);
    }
}
