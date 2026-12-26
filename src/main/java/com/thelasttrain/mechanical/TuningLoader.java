package com.thelasttrain.mechanical;

import com.thelasttrain.LastTrain;
import com.thelasttrain.mechanical.sim.Tuning;
import java.io.BufferedReader;
import java.io.IOException;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/** Reads train.json from the data packs, so that a world can change the balance. A broken file keeps the previous values. */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class TuningLoader {
    private static final ResourceLocation FILE = LastTrain.id("lasttrain/mechanical/train.json");
    private static volatile Tuning current = Tuning.builtIn();

    private TuningLoader() {}

    /** The values in use. A running simulation keeps the ones it was made with until the server restarts. */
    public static Tuning get() {
        return current;
    }

    @SubscribeEvent
    static void reload(AddReloadListenerEvent event) {
        event.addListener(new SimplePreparableReloadListener<Tuning>() {
            @Override
            protected Tuning prepare(ResourceManager manager, ProfilerFiller profiler) {
                try (BufferedReader in = manager.openAsReader(FILE)) {
                    return Tuning.parse(in);
                } catch (IOException | RuntimeException e) {
                    LastTrain.LOG.error("Cannot read {}, keeping the previous values", FILE, e);
                    return current;
                }
            }

            @Override
            protected void apply(Tuning loaded, ResourceManager manager, ProfilerFiller profiler) {
                current = loaded;
            }
        });
    }
}
