package com.thelasttrain.creatures.boss;

import com.thelasttrain.LastTrain;
import com.thelasttrain.combat.Downed;
import com.thelasttrain.configuration.ServerSettings;
import com.thelasttrain.core.CrewSize;
import com.thelasttrain.core.event.LastTrainEvent;
import com.thelasttrain.train.Train;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

/** What bosses do to players and to the train. */
public final class Harm {
    private Harm() {}

    /** Players a boss may notice or hurt: not spectators, not recording cameras, not people who lie on the ground. */
    public static List<ServerPlayer> targets(ServerLevel level) {
        return level.getPlayers(p -> !p.isSpectator() && !p.isCreative() && p.isAlive() && !Downed.isDown(p));
    }

    /** How many people a fight is set for: those counted when the story started, 1 to 5. */
    public static int crew(ServerLevel level) {
        return CrewSize.of(level);
    }

    public static boolean hurt(ServerPlayer p, Entity by, float amount, Vec3 push) {
        DamageSource source = new DamageSource(p.serverLevel().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DamageTypes.MOB_ATTACK), by);
        boolean hit = p.hurt(source, amount * ServerSettings.difficulty().damage);
        if (hit) {
            // On the train this is relative to the carriage, so nobody is left behind by it.
            p.setDeltaMovement(p.getDeltaMovement().add(push));
            p.hurtMarked = true;
        }
        return hit;
    }

    /**
     * Damages a part ("0/engine_panel", "2/hull"). A boss alone never brings a hull below {@code floor}, so it cannot end the journey.
     *
     * @return whether anything was left to damage
     */
    public static boolean train(ServerLevel level, Train train, String part, float amount, float floor, String cause) {
        float dealt = amount * ServerSettings.difficulty().damage;
        if (part.endsWith("/hull")) {
            dealt = Math.min(dealt, train.value(part, 1) - floor);
        }
        if (dealt <= 0) {
            return false;
        }
        NeoForge.EVENT_BUS.post(new LastTrainEvent.TrainDamaged(level, part, Math.min(1, dealt), cause));
        return true;
    }

    static void complain(String what, Exception e) {
        LastTrain.LOG.warn("{}: {}", what, e.getMessage());
    }
}
