package com.thelasttrain.configuration;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;

/** Registers {@link ClientSettings} and {@link ServerSettings}. */
public final class ConfigurationModule {
    private ConfigurationModule() {}

    public static void init(IEventBus modBus) {
        ModContainer mod = ModLoadingContext.get().getActiveContainer();
        mod.registerConfig(ModConfig.Type.CLIENT, ClientSettings.SPEC);
        mod.registerConfig(ModConfig.Type.SERVER, ServerSettings.SPEC);
        modBus.addListener((ModConfigEvent.Loading event) -> changed(event));
        modBus.addListener((ModConfigEvent.Reloading event) -> changed(event));
    }

    private static void changed(ModConfigEvent event) {
        if (event.getConfig().getSpec() == ClientSettings.SPEC) {
            ClientSettings.changed();
        }
    }
}
