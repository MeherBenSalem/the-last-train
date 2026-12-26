package com.thelasttrain.combat;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** Base of everything the crew holds: no block breaking, no vanilla arm swing and no re-equip flicker when the item's data changes. */
public abstract class Equipment extends Item {
    protected Equipment(Properties properties) {
        super(properties);
    }

    /** "pistol", "heavy_wrench" and so on. */
    public final String id() {
        return BuiltInRegistries.ITEM.getKey(this).getPath();
    }

    /** True when both hands are needed, so that the other hand's item is not shown. */
    public boolean twoHanded() {
        return false;
    }

    @Override
    public boolean canAttackBlock(BlockState state, Level level, BlockPos pos, Player player) {
        return false;
    }

    @Override
    public boolean onEntitySwing(ItemStack stack, LivingEntity entity, InteractionHand hand) {
        return true;
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack before, ItemStack after, boolean slotChanged) {
        return slotChanged || before.getItem() != after.getItem();
    }
}
