package com.thelasttrain.mechanical;

import com.thelasttrain.LastTrain;
import com.thelasttrain.core.CheckpointParticipant;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.AddPackFindersEvent;

/** The train as a machine: fuel, heat, electricity, damage, repairs and everything in the cab that can be touched. */
public final class MechanicalModule {
    private MechanicalModule() {}

    public static void init(IEventBus modBus) {
        TrainItems.init(modBus);
        WorkPose.init(modBus);
        MissionHooks.register();
        CheckpointParticipant.register(new TrainSystems.Checkpoint());
        // The item models live together in a pack inside the mod, because GeckoLib and the item renderer look for them in folders shared by all teams.
        modBus.addListener((AddPackFindersEvent event) -> event.addPackFinders(LastTrain.id("assets/lasttrain/trainsys/pack"), PackType.CLIENT_RESOURCES,
            Component.translatable("pack.lasttrain.train_equipment"), PackSource.BUILT_IN, true, Pack.Position.BOTTOM));
    }
}
