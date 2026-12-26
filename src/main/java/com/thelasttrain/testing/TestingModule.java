package com.thelasttrain.testing;

import net.neoforged.bus.api.IEventBus;

public final class TestingModule {
    private TestingModule() {}

    public static void init(IEventBus modBus) {
        com.thelasttrain.testing.crew.TestLink.init(modBus);
    }
}
