package com.thelasttrain.combat;

import com.thelasttrain.combat.net.CombatNet;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Hold to heal: a hurt teammate you are looking at, otherwise yourself. A kit in the pack also makes reviving faster. */
public final class MedicalKitItem extends Equipment {
    private static final double REACH = 3;

    MedicalKitItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return Tuning.medicalKit().useTicks();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (patient(player) == null) {
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        if (player instanceof ServerPlayer sp) {
            CombatNet.action(sp, "use", true);
            CombatSounds.at(sp, "tool.bandage", 0.7F, 1);
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (entity instanceof ServerPlayer player) {
            Player patient = patient(player);
            if (patient != null) {
                patient.heal(Tuning.medicalKit().heal());
                stack.consume(1, player);
                CombatSounds.at(player, "tool.medkit", 0.8F, 1);
            }
        }
        return stack;
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int left) {
        if (entity instanceof ServerPlayer player) {
            CombatNet.action(player, "", true);
        }
    }

    /** Whom the kit would heal now, or null when nobody needs it. */
    @Nullable
    static Player patient(Player player) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Player best = null;
        double bestCos = 0.8;
        for (Player p : player.level().players()) {
            if (p == player || p.isSpectator() || Downed.isDown(p) || p.getHealth() >= p.getMaxHealth()) {
                continue;
            }
            Vec3 d = p.getBoundingBox().getCenter().subtract(eye);
            double cos = d.normalize().dot(look);
            if (d.length() <= REACH && cos > bestCos) {
                bestCos = cos;
                best = p;
            }
        }
        return best != null ? best : player.getHealth() < player.getMaxHealth() ? player : null;
    }
}
