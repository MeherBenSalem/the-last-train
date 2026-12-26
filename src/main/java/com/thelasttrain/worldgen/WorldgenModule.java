package com.thelasttrain.worldgen;

import com.google.gson.JsonObject;
import com.thelasttrain.core.ActionRegistry;
import com.thelasttrain.core.CheckpointParticipant;
import com.thelasttrain.worldgen.block.PropMode;
import net.neoforged.bus.api.IEventBus;

public final class WorldgenModule {
    private WorldgenModule() {}

    public static void init(IEventBus modBus) {
        MapBlocks.init(modBus);
        GateBlockEntity.TYPES.register(modBus);
        ActionRegistry.register("set_blocker", (context, p) -> Blockers.set(context.level(), p.get("anchor").getAsString(), instant(p)));
        ActionRegistry.register("clear_blocker", (context, p) -> Blockers.clear(context.level(), p.get("anchor").getAsString(), instant(p)));
        ActionRegistry.register("set_prop", (context, p) -> WorldProps.set(context.level(), p.get("anchor").getAsString(),
            p.has("radius") ? p.get("radius").getAsDouble() : 2.5, PropMode.byName(p.get("mode").getAsString())));
        CheckpointParticipant.register(Blockers.PARTICIPANT);
        CheckpointParticipant.register(WorldProps.PARTICIPANT);
    }

    private static boolean instant(JsonObject p) {
        return p.has("instant") && p.get("instant").getAsBoolean();
    }
}
