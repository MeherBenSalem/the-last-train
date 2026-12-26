package com.thelasttrain.combat;

import com.thelasttrain.combat.net.CombatNet;
import com.thelasttrain.combat.net.TuningPayload;
import com.thelasttrain.core.CheckpointParticipant;
import com.thelasttrain.interaction.Interactions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class CombatModule {
    private CombatModule() {}

    public static void init(IEventBus modBus) {
        CombatItems.init(modBus);
        Downed.init(modBus);
        CombatNet.init(modBus);
        Interactions.addRule(p -> !Downed.isDown(p));
        CheckpointParticipant.register(new Checkpoint());
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(new Tuning.Loader()));
        NeoForge.EVENT_BUS.addListener((OnDatapackSyncEvent e) -> e.getRelevantPlayers().forEach(
            p -> PacketDistributor.sendToPlayer(p, new TuningPayload(Tuning.files()))));
    }

    /** Health, items and ammunition are saved with the players. A restored checkpoint only needs everyone on their feet and no old flares. */
    private static final class Checkpoint implements CheckpointParticipant {
        @Override
        public String id() {
            return "combat";
        }

        @Override
        public int version() {
            return 1;
        }

        @Override
        public CompoundTag save(ServerLevel level) {
            return new CompoundTag();
        }

        @Override
        public void load(ServerLevel level, CompoundTag tag, int version) {
            Downed.standUpAll(level.getServer());
            MountedTurret.dismount();
            LightSources.flares(level).forEach(FlareEntity::discard);
        }
    }
}
