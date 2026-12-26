package com.thelasttrain.mechanical;

import com.thelasttrain.core.LTSounds;
import com.thelasttrain.physics.TrainPhysics;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Repairs a broken part when used on it. Used anywhere else aboard, it patches the hull of the carriage the player stands in. */
public final class RepairKitItem extends HeavyItem {
    public RepairKitItem(Properties properties) {
        super(properties, "repair_kit", "", "item.lasttrain.repair_kit.hint");
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        int c = TrainPhysics.ride(player).carriage;
        if (c < 0) {
            return InteractionResultHolder.pass(stack);
        }
        if (player instanceof ServerPlayer p && !needsPatch(p, c)) {
            p.displayClientMessage(Component.translatable("interact.lasttrain.hull_fine").withStyle(ChatFormatting.GRAY), true);
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    private static boolean needsPatch(ServerPlayer p, int c) {
        TrainSystems s = TrainSystems.get(p.serverLevel());
        return s.active() && (s.sim().hull(c) < 0.995 || c == 0 && s.sim().brakeCondition() < 0.9);
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        int c = TrainPhysics.ride(user).carriage;
        if (!(user instanceof ServerPlayer p)) {
            return;
        }
        if (c < 0) {
            p.stopUsingItem();
            return;
        }
        WorkPose.working(p, WorkPose.REPAIR);
        if (remaining % 16 == 0) {
            Vec3 at = TrainPhysics.localPosition(p).add(0, 1, 0);
            LTSounds.playOnTrain(p.serverLevel(), "tool.wrench_hit", c, at, 0.8F, 0.92F + p.getRandom().nextFloat() * 0.16F);
        }
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
        int c = TrainPhysics.ride(user).carriage;
        if (user instanceof ServerPlayer p && c >= 0 && needsPatch(p, c)) {
            TrainSystems s = TrainSystems.get(p.serverLevel());
            s.sim().patchHull(c);
            LTSounds.playOnTrain(p.serverLevel(), "tool.repair_done", c, TrainPhysics.localPosition(p).add(0, 1, 0), 1, 1);
            p.displayClientMessage(Component.translatable("interact.lasttrain.hull_patched", Feedback.carriageName(c), Math.round(s.sim().hull(c) * 100))
                .withStyle(ChatFormatting.GREEN), true);
            stack.consume(1, p);
        }
        return stack;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return TuningLoader.get().holdTicks.hullPatch;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }
}
