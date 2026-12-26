package com.thelasttrain.combat;

import com.thelasttrain.combat.net.CombatNet;
import com.thelasttrain.combat.net.PingPayload;
import com.thelasttrain.core.LTSounds;
import com.thelasttrain.train.TrainAccess;
import com.thelasttrain.train.TrainView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Hold the use key to transmit. The place the speaker looks at is marked for the whole crew. {@link #isTransmitting} is what a voice-chat
 * filter needs.
 */
public final class RadioItem extends Equipment {
    RadioItem(Properties properties) {
        super(properties);
    }

    public static boolean isTransmitting(Player player) {
        return player.isUsingItem() && player.getUseItem().getItem() instanceof RadioItem;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        player.startUsingItem(hand);
        if (player instanceof ServerPlayer sp) {
            CombatNet.action(sp, "transmit", true);
            everyone(sp, "radio.open");
            mark(sp);
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int left) {
        if (entity instanceof ServerPlayer sp) {
            CombatNet.action(sp, "", true);
            everyone(sp, "radio.close");
            sp.getCooldowns().addCooldown(this, Tuning.radio().cooldown());
        }
    }

    private static void everyone(ServerPlayer by, String sound) {
        for (ServerPlayer p : by.serverLevel().players()) {
            p.playNotifySound(LTSounds.get(sound), SoundSource.VOICE, p == by ? 0.45F : 0.6F, 1);
        }
    }

    private static void mark(ServerPlayer sp) {
        ServerLevel level = sp.serverLevel();
        TrainView train = TrainAccess.get(level);
        Vec3 eye = sp.getEyePosition();
        Vec3 to = eye.add(sp.getLookAngle().scale(Tuning.radio().pingRange()));
        Rays.Hit hit = Rays.clip(level, train, Rays.poses(train), eye, to, Rays.Kind.LIGHT);
        if (hit == null || hit.distance() >= Tuning.radio().pingRange() - 0.1) {
            return;
        }
        int c = hit.carriage();
        Vec3 at = c < 0 || train == null ? hit.pos() : train.pose(c).toLocal(hit.pos());
        PacketDistributor.sendToPlayersInDimension(level, new PingPayload(sp.getScoreboardName(), c, at, Tuning.radio().pingTicks()));
    }
}
