package com.thelasttrain.combat.client;

import com.thelasttrain.LastTrain;
import com.thelasttrain.combat.Downed;
import com.thelasttrain.interaction.client.ClientInteractions;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Pose;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Keeps downed players on the ground on this client, where each player works out their own pose. */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
final class DownedClient {
    private static final Set<Integer> LYING = new HashSet<>();

    private DownedClient() {}

    /** Nobody can help themselves up, so their own client does not offer it. Runs before the client looks for what is under the crosshair. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    static void hideOwnHelp(ClientTickEvent.Post event) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p != null && Downed.isDown(p)) {
            String own = Downed.helpId(p);
            ClientInteractions.all().removeIf(i -> i.id().equals(own));
        }
    }

    static void tick() {
        var level = Minecraft.getInstance().level;
        if (level == null) {
            LYING.clear();
            return;
        }
        for (AbstractClientPlayer p : level.players()) {
            boolean down = Downed.isDown(p);
            if (down && p.getForcedPose() != Pose.SWIMMING) {
                p.setForcedPose(Pose.SWIMMING);
                LYING.add(p.getId());
            } else if (!down && LYING.remove(p.getId())) {
                p.setForcedPose(null);
            }
        }
    }
}
