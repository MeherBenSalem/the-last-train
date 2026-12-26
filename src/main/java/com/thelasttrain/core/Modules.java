package com.thelasttrain.core;

import com.thelasttrain.audio.AudioModule;
import com.thelasttrain.cinematics.CinematicsModule;
import com.thelasttrain.combat.CombatModule;
import com.thelasttrain.configuration.ConfigurationModule;
import com.thelasttrain.creatures.CreaturesModule;
import com.thelasttrain.creatures.boss.BossModule;
import com.thelasttrain.environment.EnvironmentModule;
import com.thelasttrain.interaction.Interactions;
import com.thelasttrain.mechanical.MechanicalModule;
import com.thelasttrain.missions.MissionsModule;
import com.thelasttrain.networking.CoreNetworking;
import com.thelasttrain.rendering.fx.FxRenderingModule;
import com.thelasttrain.rendering.train.TrainRenderingModule;
import com.thelasttrain.testing.TestingModule;
import com.thelasttrain.train.TrainModule;
import com.thelasttrain.ui.UiModule;
import com.thelasttrain.upgrades.UpgradesModule;
import com.thelasttrain.worldgen.WorldgenModule;
import net.neoforged.bus.api.IEventBus;

/** Every subsystem's entry point, in initialisation order. */
public final class Modules {
    private Modules() {}

    public static void init(IEventBus modBus) {
        LTSounds.init(modBus);
        TrainModule.init(modBus);
        CoreNetworking.init(modBus);
        Interactions.init(modBus);
        ConfigurationModule.init(modBus);
        WorldgenModule.init(modBus);
        AudioModule.init(modBus);
        MechanicalModule.init(modBus);
        UpgradesModule.init(modBus);
        CombatModule.init(modBus);
        CreaturesModule.init(modBus);
        BossModule.init(modBus);
        EnvironmentModule.init(modBus);
        FxRenderingModule.init(modBus);
        TrainRenderingModule.init(modBus);
        UiModule.init(modBus);
        CinematicsModule.init(modBus);
        MissionsModule.init(modBus);
        TestingModule.init(modBus);
    }
}
