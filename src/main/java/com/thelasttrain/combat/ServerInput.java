package com.thelasttrain.combat;

import com.thelasttrain.combat.net.InputPayload;
import com.thelasttrain.combat.net.ShotPayload;
import com.thelasttrain.combat.net.StrikePayload;
import com.thelasttrain.combat.net.TurretAimPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** Entry points for the packets clients send. */
public final class ServerInput {
    private ServerInput() {}

    public static void shot(Player p, ShotPayload s) {
        Gunfire.fire((ServerPlayer) p, s);
    }

    public static void strike(Player p, StrikePayload s) {
        Brawl.strike((ServerPlayer) p, s);
    }

    public static void input(Player p, InputPayload i) {
        Fighter.input((ServerPlayer) p, i);
    }

    public static void turretAim(Player p, TurretAimPayload a) {
        MountedTurret.aim((ServerPlayer) p, a.yaw(), a.pitch());
    }
}
