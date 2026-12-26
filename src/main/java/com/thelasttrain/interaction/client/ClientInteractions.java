package com.thelasttrain.interaction.client;

import com.thelasttrain.LastTrain;
import com.thelasttrain.interaction.InteractableInfo;
import com.thelasttrain.interaction.Interactions;
import com.thelasttrain.train.client.ClientTrain;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Finds what the player is looking at and forwards the use key and scroll wheel. The HUD reads {@link #focused()} and {@link #progress()}. */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
public final class ClientInteractions {
    private static final Map<String, InteractableInfo> ALL = new LinkedHashMap<>();
    @Nullable
    private static InteractableInfo focused;
    @Nullable
    private static String holding;
    private static int held;

    private ClientInteractions() {}

    public static void accept(InteractableInfo.Sync p) {
        if (p.all()) {
            ALL.clear();
        }
        p.removed().forEach(ALL::remove);
        p.changed().forEach(i -> ALL.put(i.id(), i));
    }

    public static Collection<InteractableInfo> all() {
        return ALL.values();
    }

    @Nullable
    public static InteractableInfo focused() {
        return focused;
    }

    /** 0 to 1 while holding, otherwise 0. */
    public static float progress() {
        return holding == null || focused == null || focused.holdTicks() == 0 ? 0 : Math.min(1, held / (float) focused.holdTicks());
    }

    /** World-space centre, following the train. */
    @Nullable
    public static Vec3 centre(InteractableInfo i, float partialTick) {
        if (i.carriage() < 0) {
            return i.box().getCenter();
        }
        ClientTrain t = ClientTrain.get();
        return t == null ? null : t.framePose(i.carriage(), partialTick).toWorld(i.box().getCenter());
    }

    @Nullable
    private static InteractableInfo find(LocalPlayer p) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getViewVector(1);
        double limit = Interactions.REACH;
        HitResult hit = mc.hitResult;
        if (hit != null && hit.getType() == HitResult.Type.BLOCK) {
            limit = Math.min(limit, Math.sqrt(hit.getLocation().distanceToSqr(eye)) + 0.9);
        }
        ClientTrain t = ClientTrain.get();
        InteractableInfo best = null;
        double bestD = Double.MAX_VALUE;
        for (InteractableInfo i : ALL.values()) {
            if (!i.enabled() || i.carriage() >= 0 && t == null) {
                continue;
            }
            Vec3 from = i.carriage() < 0 ? eye : t.pose(i.carriage()).toLocal(eye);
            if (i.box().distanceToSqr(from) > limit * limit) {
                continue;
            }
            Vec3 dir = i.carriage() < 0 ? look : t.pose(i.carriage()).dirToLocal(look);
            Optional<Vec3> at = i.box().contains(from) ? Optional.of(from) : i.box().clip(from, from.add(dir.scale(limit)));
            if (at.isPresent()) {
                // Prefer what is nearest the crosshair, so small controls inside big volumes can be picked.
                double d = from.distanceTo(at.get()) + i.box().getSize() * 0.5;
                if (d < bestD) {
                    bestD = d;
                    best = i;
                }
            }
        }
        return best;
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        focused = mc.player.isSpectator() ? null : find(mc.player);
        if (holding != null) {
            boolean same = focused != null && focused.id().equals(holding);
            if (!same || !mc.options.keyUse.isDown() || mc.screen != null) {
                PacketDistributor.sendToServer(new InteractableInfo.Use(holding, 0));
                holding = null;
                held = 0;
            } else if (held < focused.holdTicks()) {
                held++;
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void useKey(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isUseItem() || focused == null) {
            return;
        }
        event.setCanceled(true);
        event.setSwingHand(false);
        if (holding == null) {
            press(focused.id());
            Minecraft.getInstance().player.swing(event.getHand());
        }
    }

    /** Starts using something by id. Also used by automated clients; the server applies the same checks either way. */
    public static void press(String id) {
        InteractableInfo i = ALL.get(id);
        if (i == null) {
            return;
        }
        PacketDistributor.sendToServer(new InteractableInfo.Use(id, 1));
        if (i.holdTicks() > 0) {
            holding = id;
            held = 0;
        }
    }

    @SubscribeEvent
    static void scroll(InputEvent.MouseScrollingEvent event) {
        if (focused != null && focused.lever() && Minecraft.getInstance().screen == null && event.getScrollDeltaY() != 0) {
            PacketDistributor.sendToServer(new InteractableInfo.Use(focused.id(), event.getScrollDeltaY() > 0 ? 2 : 3));
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void leave(ClientPlayerNetworkEvent.LoggingOut event) {
        ALL.clear();
        focused = null;
        holding = null;
    }
}
