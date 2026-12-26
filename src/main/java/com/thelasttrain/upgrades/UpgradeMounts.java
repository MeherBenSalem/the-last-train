package com.thelasttrain.upgrades;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.thelasttrain.core.Fx;
import com.thelasttrain.core.FxTarget;
import com.thelasttrain.core.LTSounds;
import com.thelasttrain.interaction.Interactable;
import com.thelasttrain.interaction.Interactions;
import com.thelasttrain.mechanical.PartSpots;
import com.thelasttrain.mechanical.TrainItems;
import com.thelasttrain.mechanical.TrainParts;
import com.thelasttrain.mechanical.TrainSystems;
import com.thelasttrain.mechanical.WorkPose;
import com.thelasttrain.mechanical.sim.TrainSim;
import com.thelasttrain.mechanical.sim.Upgrades;
import com.thelasttrain.train.TrainView;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;

/** The eleven places where an upgrade kit is welded on: carry the kit there, hold, and the train is changed for good. */
public final class UpgradeMounts {
    private UpgradeMounts() {}

    public static void register(TrainSystems systems) {
        TrainSim sim = systems.sim();
        int ticks = sim.tuning().holdTicks.weld;
        for (String mount : Upgrades.ALL) {
            Component name = Component.translatable("upgrade.lasttrain." + Upgrades.name(mount));
            Component kit = Component.translatable("item.lasttrain.upgrade_kit_" + Upgrades.name(mount));
            List<Vec3> seams = seams(mount);
            Interactions.register(Interactable.part(mount).prompt(() -> Component.translatable("interact.lasttrain.weld", name)).hold(ticks)
                .enabledWhen(() -> systems.active() && !sim.hasUpgrade(mount))
                .refuseWhen(p -> kitHand(p, mount) == null ? Component.translatable("interact.lasttrain.need_kit", kit) : null)
                .whileHolding((p, t) -> weld(systems, p, mount, seams, t, ticks))
                .onUse(p -> finish(systems, p, mount, name)));
        }
    }

    private static InteractionHand kitHand(ServerPlayer p, String mount) {
        return TrainParts.holding(p, s -> s.is(TrainItems.UPGRADE_KITS.get(mount).get()));
    }

    /** Weld points from the carriage file, or the middle of the mount. */
    private static List<Vec3> seams(String mount) {
        List<Vec3> out = new ArrayList<>();
        JsonObject mounts = TrainView.defOf(PartSpots.carriage(mount)).raw.getAsJsonObject("mounts");
        if (mounts != null && mounts.has(mount.substring(2)) && mounts.getAsJsonObject(mount.substring(2)).has("weld")) {
            for (var e : mounts.getAsJsonObject(mount.substring(2)).getAsJsonArray("weld")) {
                JsonArray a = e.getAsJsonArray();
                out.add(new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble()));
            }
        }
        if (out.isEmpty()) {
            out.add(PartSpots.centre(mount));
        }
        return out;
    }

    private static void weld(TrainSystems systems, ServerPlayer p, String mount, List<Vec3> seams, int t, int ticks) {
        ServerLevel level = p.serverLevel();
        int c = PartSpots.carriage(mount);
        systems.weld(mount, t / (float) ticks);
        WorkPose.working(p, WorkPose.WELD);
        if (t == 1) {
            LTSounds.playOnTrain(level, "upgrade.attach", c, PartSpots.centre(mount), 1.4F, 1);
        } else if (t == ticks / 4) {
            LTSounds.playOnTrain(level, "upgrade.drill", c, PartSpots.centre(mount), 1.1F, 1);
        }
        if (t > ticks / 4 && t % 8 == 0) {
            // One seam after the other.
            Vec3 at = seams.get(Math.min(seams.size() - 1, (t - ticks / 4) * seams.size() / (ticks - ticks / 4 + 1)));
            Fx.play(level, "fx.weld_install", FxTarget.carriage(c, at, new Vec3(Math.signum(at.x) * 0.4, 1, 0).normalize()));
            if (t % 24 == 0) {
                LTSounds.playOnTrain(level, "upgrade.weld", c, at, 1.2F, 0.95F + level.random.nextFloat() * 0.1F);
            }
        }
    }

    private static void finish(TrainSystems systems, ServerPlayer p, String mount, Component name) {
        InteractionHand hand = kitHand(p, mount);
        if (hand == null || !systems.install(mount, p)) {
            return;
        }
        p.getItemInHand(hand).consume(1, p);
        ServerLevel level = p.serverLevel();
        int c = PartSpots.carriage(mount);
        LTSounds.playOnTrain(level, "upgrade.complete", c, PartSpots.centre(mount), 1.8F, 1);
        for (Vec3 at : seams(mount)) {
            Fx.play(level, "fx.weld_install", FxTarget.carriage(c, at, new Vec3(0, 1, 0)));
        }
        Component line = Component.translatable("upgrade.lasttrain.installed", name,
            Component.translatable("upgrade.lasttrain." + Upgrades.name(mount) + ".effect")).withStyle(ChatFormatting.GOLD);
        for (ServerPlayer other : level.players()) {
            if (other.distanceToSqr(p) < 80 * 80) {
                other.displayClientMessage(line, true);
            }
        }
    }
}
