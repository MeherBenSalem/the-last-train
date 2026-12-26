package com.thelasttrain.combat;

import com.thelasttrain.combat.net.CombatNet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Switched on with the use key in the main hand, or with the flashlight key in either hand. */
public final class FlashlightItem extends Equipment {
    FlashlightItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp) {
            toggle(sp, stack);
        }
        return InteractionResultHolder.consume(stack);
    }

    /** Switches the flashlight in either hand. */
    public static boolean toggleHeld(ServerPlayer player) {
        for (InteractionHand hand : InteractionHand.values()) {
            if (player.getItemInHand(hand).getItem() instanceof FlashlightItem) {
                toggle(player, player.getItemInHand(hand));
                return true;
            }
        }
        return false;
    }

    private static void toggle(ServerPlayer player, ItemStack stack) {
        boolean on = !stack.getOrDefault(CombatItems.LIT, false);
        stack.set(CombatItems.LIT, on);
        CombatNet.action(player, "toggle", true);
        CombatSounds.at(player, on ? "tool.flashlight_on" : "tool.flashlight_off", 0.6F, 1);
    }
}
