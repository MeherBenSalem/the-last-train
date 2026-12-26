package com.thelasttrain.mechanical;

import com.thelasttrain.core.Fx;
import com.thelasttrain.core.FxTarget;
import com.thelasttrain.core.LTSounds;
import com.thelasttrain.core.event.LastTrainEvent;
import com.thelasttrain.mechanical.sim.TrainSim;
import com.thelasttrain.mechanical.sim.Upgrades;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.Train;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

/** What players hear, see and read when the machine changes. One-shot sounds only; loops follow from the synced values on each client. */
final class Feedback {
    private static final Vec3 STACK = new Vec3(-0.9, 4.7, -1.8);

    private final TrainSystems systems;
    private long lastHit;

    Feedback(TrainSystems systems) {
        this.systems = systems;
    }

    static void sound(ServerLevel level, String id, String part, float volume, float pitch) {
        LTSounds.playOnTrain(level, id, PartSpots.carriage(part), PartSpots.centre(part), volume, pitch);
    }

    private void sound(String id, String part, float volume) {
        sound(systems.level(), id, part, volume, 0.96F + systems.level().random.nextFloat() * 0.08F);
    }

    private void fx(String id, String part) {
        Fx.play(systems.level(), id, PartSpots.target(part));
    }

    /** A line above the hotbar for everybody aboard or close to the train. */
    void tell(Train t, ChatFormatting colour, String key, Object... args) {
        MutableComponent text = Component.translatable(key, args).withStyle(colour);
        Vec3 middle = t.pose(1).origin();
        for (ServerPlayer p : systems.level().players()) {
            if (TrainPhysics.ride(p).carriage >= 0 || p.position().distanceToSqr(middle) < 60 * 60) {
                p.displayClientMessage(text, true);
            }
        }
    }

    static Component partName(String part) {
        String name = part.substring(2);
        if (TrainSim.isWindow(part)) {
            return Component.translatable("part.lasttrain.window");
        }
        if (name.startsWith("door_") && !name.equals("door_left") && !name.equals("door_right")) {
            return Component.translatable("part.lasttrain.inner_door");
        }
        return Component.translatable("part.lasttrain." + name);
    }

    static Component carriageName(int carriage) {
        return Component.translatable("carriage.lasttrain." + carriage);
    }

    void on(Train t, TrainSim.Happening h) {
        ServerLevel level = systems.level();
        switch (h.kind()) {
            case ENGINE_STARTED -> {
                sound("train.engine_start", "0/engine_panel", 1.6F);
                Fx.play(level, "fx.exhaust_smoke", FxTarget.carriage(0, STACK, new Vec3(0, 1, 0)));
                fx("fx.engine_sparks", "0/engine_panel");
                Fx.play(level, "fx.camera_shake", FxTarget.carriage(0, STACK, new Vec3(0, 1, 0)));
                NeoForge.EVENT_BUS.post(new LastTrainEvent.Noise(level, t.pose(0).origin(), 72));
            }
            case ENGINE_START_FAILED -> {
                boolean dead = h.part().equals("0/battery_slot");
                if (dead) {
                    sound("train.switch", "0/ignition", 0.9F);
                } else {
                    sound("train.engine_start_fail", "0/engine_panel", 1.3F);
                    Fx.play(level, "fx.exhaust_smoke", FxTarget.carriage(0, STACK, new Vec3(0, 1, 0)));
                }
                tell(t, ChatFormatting.GOLD, dead ? "train.lasttrain.no_battery" : "train.lasttrain.low_fuel_start");
            }
            case ENGINE_STOPPED -> sound("train.engine_stop", "0/engine_panel", 1.2F);
            case ENGINE_STALLED -> {
                sound("train.engine_stop", "0/engine_panel", 1.4F);
                fx("fx.engine_sparks", "0/engine_panel");
                tell(t, ChatFormatting.RED, "train.lasttrain.stalled");
            }
            case HEAT_WARNING -> {
                sound("train.warning_beep", "0/ignition", 1);
                tell(t, ChatFormatting.GOLD, "train.lasttrain.heat_warning");
            }
            case OVERHEATED -> {
                sound("train.steam_vent", "0/coolant_port", 1.4F);
                fx("fx.steam_vent", "0/coolant_port");
                tell(t, ChatFormatting.RED, "train.lasttrain.overheated");
            }
            case ENGINE_STRAINED -> {
                sound("train.warning_beep", "0/ignition", 1.3F);
                fx("fx.engine_sparks", "0/engine_panel");
                tell(t, ChatFormatting.RED, "train.lasttrain.strained");
            }
            case COOLED -> tell(t, ChatFormatting.GREEN, "train.lasttrain.cooled");
            case BOOST_STARTED -> {
                sound("train.boost_ignite", Upgrades.BOOSTER, 1.8F);
                Fx.play(level, "fx.camera_shake", PartSpots.target(Upgrades.BOOSTER));
                NeoForge.EVENT_BUS.post(new LastTrainEvent.Noise(level, t.pose(1).origin(), 60));
            }
            case BOOST_ENDED -> sound("train.boost_end", Upgrades.BOOSTER, 1.5F);
            case BOOST_READY -> sound("train.gauge_tick", "0/boost", 0.8F);
            case PART_BROKE -> broke(t, h.part());
            case PART_REPAIRED -> {
                if (TrainSim.isDoor(h.part()) || TrainSim.isWindow(h.part())) {
                    t.setOpen(PartSpots.carriage(h.part()), h.part().substring(2), false);
                }
                t.setValue(h.part() + "/fault", 0);
                sound("tool.repair_done", h.part(), 1);
                tell(t, ChatFormatting.GREEN, "train.lasttrain.repaired", partName(h.part()));
            }
            case SPARE_FUSE_USED -> {
                sound("train.fuse_blow", h.part(), 1);
                fx("fx.electrical_arc", h.part());
                tell(t, ChatFormatting.GOLD, "train.lasttrain.spare_fuse_used");
            }
            case FUEL_LOW -> {
                sound("train.warning_beep", "0/ignition", 1);
                tell(t, ChatFormatting.GOLD, "train.lasttrain.fuel_low");
            }
            case FUEL_EMPTY -> tell(t, ChatFormatting.RED, "train.lasttrain.fuel_empty");
            case RESERVE_OPENED -> tell(t, ChatFormatting.GREEN, "train.lasttrain.reserve");
            case POWER_LOST -> sound("train.switch", "0/ignition", 0.6F);
            case POWER_RESTORED -> sound("train.switch", "0/ignition", 0.8F);
            case HULL_CRITICAL -> tell(t, ChatFormatting.RED, "train.lasttrain.hull_critical", carriageName(PartSpots.carriage(h.part())));
        }
    }

    private void broke(Train t, String part) {
        t.setValue(part + "/fault", 1);
        switch (part) {
            case TrainSim.FUSE -> {
                sound("train.fuse_blow", part, 1.4F);
                fx("fx.electrical_arc", part);
            }
            case TrainSim.FUEL_LINE -> {
                sound("train.steam_vent", part, 1);
                fx("fx.steam_vent", part);
            }
            case TrainSim.MANIFOLD -> {
                sound("train.steam_vent", part, 1.5F);
                fx("fx.steam_vent", part);
            }
            case TrainSim.ENGINE -> {
                sound("train.hull_hit_heavy", part, 1.2F);
                fx("fx.engine_sparks", part);
            }
            default -> {
                int c = PartSpots.carriage(part);
                String name = part.substring(2);
                boolean window = TrainSim.isWindow(part);
                if (t.def(c).dynamic.containsKey(name)) {
                    t.setOpen(c, name, true);
                }
                sound(window ? "train.window_break" : "train.door_break", part, 1.2F);
                if (window) {
                    return; // glass breaks often in a fight, and everybody hears it
                }
            }
        }
        tell(t, ChatFormatting.RED, switch (part) {
            case TrainSim.FUSE -> "train.lasttrain.broke.fuse";
            case TrainSim.FUEL_LINE -> "train.lasttrain.broke.fuel_line";
            case TrainSim.MANIFOLD -> "train.lasttrain.broke.manifold";
            case TrainSim.ENGINE -> "train.lasttrain.broke.engine";
            default -> "train.lasttrain.broke.door";
        }, partName(part), carriageName(PartSpots.carriage(part)));
    }

    /** A blow that landed, after protection. */
    void hit(Train t, String part, double dealt) {
        long now = systems.level().getGameTime();
        if (now - lastHit < 3) {
            return;
        }
        lastHit = now;
        if (TrainSim.isDoor(part)) {
            sound("train.door_bang", part, 1);
        } else {
            sound(dealt >= 0.08 ? "train.hull_hit_heavy" : "train.hull_hit_light", part, dealt >= 0.08 ? 1.6F : 1);
        }
    }

    /** A crackle now and then while the fuse is out. Lasting effects are drawn by each client from the synced faults and the emitters. */
    void tick(Train t) {
        ServerLevel level = systems.level();
        if (level.getGameTime() % 40 == 0 && systems.sim().isBroken(TrainSim.FUSE) && level.random.nextInt(3) > 0) {
            sound("env.electric_spark", TrainSim.FUSE, 0.7F);
        }
    }
}
