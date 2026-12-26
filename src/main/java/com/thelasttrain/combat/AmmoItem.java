package com.thelasttrain.combat;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** A pack of ammunition. Reloading opens packs; an opened one remembers how many rounds are left, so nothing is wasted. */
public final class AmmoItem extends Equipment {
    AmmoItem(Properties properties) {
        super(properties);
    }

    public int packSize() {
        return Tuning.roundsPerPack(id());
    }

    /** Rounds in one item of this stack. */
    public int rounds(ItemStack stack) {
        return Math.min(packSize(), stack.getOrDefault(CombatItems.ROUNDS, packSize()));
    }

    /** All rounds of a kind ("ammo_rifle") that a player carries. */
    public static int count(Player player, String ammo) {
        Inventory inv = player.getInventory();
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.getItem() instanceof AmmoItem a && a.id().equals(ammo)) {
                n += a.rounds(s) * s.getCount();
            }
        }
        return n;
    }

    /** Takes up to {@code wanted} rounds from a player's packs, opened ones first. Returns how many there were. */
    public static int take(Player player, String ammo, int wanted) {
        if (player.hasInfiniteMaterials()) {
            return wanted;
        }
        Inventory inv = player.getInventory();
        int got = 0;
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < inv.getContainerSize() && got < wanted; i++) {
                ItemStack s = inv.getItem(i);
                if (!(s.getItem() instanceof AmmoItem a) || !a.id().equals(ammo) || pass == 0 && a.rounds(s) == a.packSize()) {
                    continue;
                }
                while (got < wanted && !s.isEmpty()) {
                    int have = a.rounds(s);
                    int use = Math.min(have, wanted - got);
                    got += use;
                    if (use == have) {
                        s.shrink(1);
                        continue;
                    }
                    ItemStack opened = s.getCount() == 1 ? s : s.split(1);
                    opened.set(CombatItems.ROUNDS, have - use);
                    if (opened != s && !inv.add(opened)) {
                        player.drop(opened, false);
                    }
                }
            }
        }
        inv.setChanged();
        return got;
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return rounds(stack) < packSize();
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.max(1, Math.round(13F * rounds(stack) / packSize()));
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0xD9A441;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.lasttrain.ammo.rounds", rounds(stack)).withStyle(ChatFormatting.GRAY));
    }
}
