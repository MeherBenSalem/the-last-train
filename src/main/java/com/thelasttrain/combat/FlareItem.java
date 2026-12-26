package com.thelasttrain.combat;

import com.thelasttrain.combat.net.CombatNet;
import com.thelasttrain.core.event.LastTrainEvent;
import com.thelasttrain.LastTrain;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.TrainAccess;
import com.thelasttrain.train.TrainView;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Struck alight, then thrown a moment later. */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class FlareItem extends Equipment {
    private static final Map<UUID, Integer> STRUCK = new HashMap<>();

    FlareItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        int ticks = Tuning.flare().throwTicks();
        player.getCooldowns().addCooldown(this, ticks + 16);
        if (player instanceof ServerPlayer sp) {
            STRUCK.put(sp.getUUID(), sp.server.getTickCount() + ticks);
            CombatNet.action(sp, "strike", true);
            CombatSounds.at(sp, "tool.flare_ignite", 1, 1);
        }
        return InteractionResultHolder.consume(stack);
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        for (Iterator<Map.Entry<UUID, Integer>> it = STRUCK.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (event.getServer().getTickCount() < e.getValue()) {
                continue;
            }
            it.remove();
            ServerPlayer p = event.getServer().getPlayerList().getPlayer(e.getKey());
            if (p != null && p.isAlive() && !Downed.isDown(p)) {
                for (InteractionHand hand : InteractionHand.values()) {
                    if (p.getItemInHand(hand).getItem() instanceof FlareItem) {
                        launch(p, p.getItemInHand(hand));
                        break;
                    }
                }
            }
        }
    }

    private static void launch(ServerPlayer p, ItemStack stack) {
        ServerLevel level = p.serverLevel();
        TrainView train = TrainAccess.get(level);
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        Rays.Hit wall = Rays.clip(level, train, Rays.poses(train), eye, eye.add(look.scale(0.8)), Rays.Kind.BULLET);
        Vec3 from = eye.add(look.scale(wall == null ? 0.6 : Math.max(0, wall.distance() - 0.3))).subtract(0, 0.15, 0);
        int c = TrainPhysics.ride(p).carriage;
        Vec3 carried = train != null && c >= 0 ? train.velocity(c) : Vec3.ZERO;
        level.addFreshEntity(FlareEntity.burningAt(level, p, from, look.scale(Tuning.flare().throwSpeed()).add(0, 0.08, 0).add(carried)));
        stack.consume(1, p);
        CombatNet.action(p, "throw", true);
        CombatSounds.at(p, "weapon.melee_swing", 0.5F, 1.3F);
        NeoForge.EVENT_BUS.post(new LastTrainEvent.Noise(level, from, 10));
    }

    @SubscribeEvent
    static void stopped(ServerStoppedEvent event) {
        STRUCK.clear();
    }
}
