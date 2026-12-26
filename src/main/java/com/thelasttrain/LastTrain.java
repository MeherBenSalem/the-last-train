package com.thelasttrain;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(LastTrain.MOD_ID)
public final class LastTrain {
    public static final String MOD_ID = "lasttrain";
    public static final Logger LOG = LoggerFactory.getLogger("LastTrain");

    public LastTrain(IEventBus modBus) {
        com.thelasttrain.core.Modules.init(modBus);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
