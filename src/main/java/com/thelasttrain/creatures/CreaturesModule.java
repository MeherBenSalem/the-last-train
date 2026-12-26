package com.thelasttrain.creatures;

import com.thelasttrain.LastTrain;
import com.thelasttrain.core.ActionRegistry;
import com.thelasttrain.core.CheckpointParticipant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Infected, Runner, Crawler and Stalker: entity types, tuning files and mission vocabulary. */
public final class CreaturesModule {
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, LastTrain.MOD_ID);
    static final Map<String, Supplier<? extends EntityType<? extends Creature>>> TYPES = new LinkedHashMap<>();

    public static final Supplier<EntityType<Infected>> INFECTED = register("infected", Infected::new, 0.62F, 1.9F, 1.68F);
    public static final Supplier<EntityType<Runner>> RUNNER = register("runner", Runner::new, 0.62F, 1.7F, 1.45F);
    public static final Supplier<EntityType<Crawler>> CRAWLER = register("crawler", Crawler::new, 0.8F, 0.72F, 0.5F);
    public static final Supplier<EntityType<Stalker>> STALKER = register("stalker", Stalker::new, 0.75F, 3.3F, 3.0F);

    private CreaturesModule() {}

    private static <T extends Creature> Supplier<EntityType<T>> register(String id, EntityType.EntityFactory<T> factory, float width, float height, float eyes) {
        // updateInterval 2: on the train the riding sync moves them anyway; on foot they are fast and change direction.
        Supplier<EntityType<T>> type = ENTITIES.register(id, () -> EntityType.Builder.of(factory, MobCategory.MONSTER)
            .sized(width, height).eyeHeight(eyes).clientTrackingRange(10).updateInterval(2).noSave().build(LastTrain.MOD_ID + ":" + id));
        TYPES.put(id, type);
        return type;
    }

    public static void init(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener((EntityAttributeCreationEvent e) -> TYPES.values().forEach(t -> e.put(t.get(), Creature.attributes().build())));
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> e.addListener(new Tuning()));
        ActionRegistry.register("spawn_wave", Spawning::spawnWave);
        ActionRegistry.register("clear_wave", (context, p) -> Population.get(context.level()).clear(GsonHelper.getAsString(p, "tag", "")));
        CheckpointParticipant.register(new Population.Checkpoint());
    }
}
