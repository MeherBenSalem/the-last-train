package com.thelasttrain.mechanical;

import com.thelasttrain.LastTrain;
import com.thelasttrain.mechanical.sim.Tuning;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Heavy things slow whoever carries them: most in the hands, less in the pack, never below a walk that can still escape. */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class Carrying {
    public static final ResourceLocation LOAD = LastTrain.id("carried_load");

    private Carrying() {}

    @SubscribeEvent
    static void tick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p && p.tickCount % 4 == 0) {
            apply(p);
        }
    }

    private static void apply(ServerPlayer p) {
        AttributeInstance speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        double slow = p.isCreative() || p.isSpectator() ? 0 : slowdown(p);
        AttributeModifier now = speed.getModifier(LOAD);
        if (slow == 0) {
            if (now != null) {
                speed.removeModifier(LOAD);
            }
        } else if (now == null || Math.abs(now.amount() + slow) > 1.0E-4) {
            speed.addOrUpdateTransientModifier(new AttributeModifier(LOAD, -slow, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    private static double slowdown(ServerPlayer p) {
        Tuning t = TuningLoader.get();
        Inventory inventory = p.getInventory();
        double sum = 0;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack s = inventory.getItem(i);
            if (s.getItem() instanceof HeavyItem h && h.heavy()) {
                boolean held = i == inventory.selected || i == Inventory.SLOT_OFFHAND;
                sum += h.weight(t) * (held ? t.carry.held : t.carry.stowed) * s.getCount();
            }
        }
        return Math.min(t.carry.most, sum);
    }
}
