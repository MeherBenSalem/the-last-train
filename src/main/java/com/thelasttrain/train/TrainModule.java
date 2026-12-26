package com.thelasttrain.train;

import com.thelasttrain.LastTrain;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class TrainModule {
    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, LastTrain.MOD_ID);

    public static final Supplier<EntityType<CarriageEntity>> CARRIAGE = TYPES.register("carriage", () ->
        EntityType.Builder.<CarriageEntity>of(CarriageEntity::new, MobCategory.MISC)
            .sized(5F, 5F).noSave().noSummon().fireImmune().clientTrackingRange(20).updateInterval(20).setShouldReceiveVelocityUpdates(false)
            .build("carriage"));

    private TrainModule() {}

    public static void init(IEventBus modBus) {
        TYPES.register(modBus);
    }
}
