package com.thelasttrain.rendering.fx;

import com.thelasttrain.rendering.fx.client.Effects;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;

/** Client-side drawing of everything behind {@code core.Fx}. */
public final class FxRenderingModule {
    private FxRenderingModule() {}

    public static void init(IEventBus modBus) {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            modBus.addListener(FMLClientSetupEvent.class, e -> e.enqueueWork(Effects::register));
        }
    }
}
