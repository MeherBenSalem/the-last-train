package com.thelasttrain.combat;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** A gun. It is found loaded; what happens when it fires is in {@link Gunfire}. */
public final class Firearm extends Equipment {
    Firearm(Properties properties) {
        super(properties);
    }

    public Tuning.Gun stats() {
        return Tuning.gun(id());
    }

    public int loaded(ItemStack stack) {
        return stack.getOrDefault(CombatItems.ROUNDS, stats().magazine());
    }

    void setLoaded(ItemStack stack, int rounds) {
        stack.set(CombatItems.ROUNDS, rounds);
    }

    /** Rounds the player carries for this gun outside the magazine. */
    public int reserve(Player player) {
        return AmmoItem.count(player, stats().ammo());
    }

    @Override
    public boolean twoHanded() {
        return !id().equals("pistol");
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.lasttrain.firearm.loaded", loaded(stack), stats().magazine()).withStyle(ChatFormatting.GRAY));
    }
}
