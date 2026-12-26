package com.thelasttrain.upgrades;

import com.thelasttrain.LastTrain;
import com.thelasttrain.mechanical.TrainSystems;
import com.thelasttrain.mechanical.sim.Upgrades;
import com.thelasttrain.physics.TrainPhysics;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/** What upgrades do to people. What they do to the machine is in {@code TrainSim}; the mounts are in {@link UpgradeMounts}. */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class UpgradesModule {
    private static final double ROOF = 4.5;

    private UpgradesModule() {}

    public static void init(IEventBus modBus) {
    }

    /** Inside the roof cages of the last carriage a blow from a creature loses most of its force. */
    @SubscribeEvent
    static void hurt(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || event.getSource().getEntity() == null || event.getSource().getEntity() instanceof ServerPlayer
            || TrainPhysics.ride(p).carriage != 3) {
            return;
        }
        Vec3 at = TrainPhysics.localPosition(p);
        TrainSystems s = TrainSystems.get(p.serverLevel());
        if (at != null && at.y > ROOF && s.active() && s.sim().hasUpgrade(Upgrades.ROOF_CAGE)) {
            event.setAmount((float) (event.getAmount() * s.sim().tuning().protection.roofcage));
        }
    }
}
