package com.thelasttrain.mechanical;

import com.thelasttrain.LastTrain;
import com.thelasttrain.core.Fx;
import com.thelasttrain.core.event.LastTrainEvent;
import com.thelasttrain.interaction.Interactable;
import com.thelasttrain.interaction.Interactions;
import com.thelasttrain.mechanical.sim.TrainSim;
import com.thelasttrain.mechanical.sim.Tuning;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainView;
import com.thelasttrain.upgrades.UpgradeMounts;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Every lever, switch, port, panel, door and window a player can use. The interaction id is the part id, "carriage/part". */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class TrainParts {
    private static final ResourceLocation WRENCH = LastTrain.id("heavy_wrench");
    /** How a door or window was last offered to players: intact and shut, intact and open, or broken. */
    private static final Map<String, Integer> SHOWN = new HashMap<>();

    /** Players starting (true) or stopping the engine, by what it did when they reached for the key. */
    private static final Map<UUID, Boolean> TURNING = new HashMap<>();
    private static final Map<String, Switched> SWITCHED = new HashMap<>();
    /** Within this many ticks a second player's hand on the same switch means the same thing as the first one's. */
    private static final int TOGETHER = 12;

    private record Switched(UUID by, int tick) {}

    private final TrainSystems systems;
    private final TrainSim sim;
    private final Tuning.HoldTicks hold;

    private TrainParts(TrainSystems systems) {
        this.systems = systems;
        sim = systems.sim();
        hold = sim.tuning().holdTicks;
    }

    @SubscribeEvent
    static void starting(ServerStartingEvent event) {
        TrainSystems systems = TrainSystems.get(event.getServer().overworld());
        SHOWN.clear();
        TURNING.clear();
        SWITCHED.clear();
        TrainParts parts = new TrainParts(systems);
        parts.controls();
        parts.ports();
        parts.panels();
        parts.openings();
        UpgradeMounts.register(systems);
    }

    /** Doors change between a quick push and a long repair, and their handle moves with the leaf. */
    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % 2 == 0) {
            TrainSystems systems = TrainSystems.get(event.getServer().overworld());
            if (systems.active()) {
                new TrainParts(systems).openings();
            }
        }
    }

    // ------------------------------------------------------------------ helpers

    private Interactable part(String id) {
        return Interactable.part(id).enabledWhen(systems::active);
    }

    private static ServerLevel level(ServerPlayer p) {
        return p.serverLevel();
    }

    private static void sound(ServerPlayer p, String id, String part, float volume, float pitch) {
        Feedback.sound(level(p), id, part, volume, pitch);
    }

    private static String percent(double v) {
        return Math.round(v * 100) + " %";
    }

    private static Component say(String key, Object... args) {
        return Component.translatable("interact.lasttrain." + key, args);
    }

    public static boolean isTool(ItemStack s) {
        return s.is(TrainItems.REPAIR_KIT.get()) || BuiltInRegistries.ITEM.getKey(s.getItem()).equals(WRENCH);
    }

    /** The hand holding something that passes, main hand first; null when neither does. */
    @Nullable
    public static InteractionHand holding(ServerPlayer p, Predicate<ItemStack> test) {
        return test.test(p.getMainHandItem()) ? InteractionHand.MAIN_HAND : test.test(p.getOffhandItem()) ? InteractionHand.OFF_HAND : null;
    }

    private static Function<ServerPlayer, Component> needs(Item item, String key) {
        return p -> holding(p, s -> s.is(item)) == null ? say(key) : null;
    }

    /** True when somebody else switched this a moment ago, so that two players reaching for it together do not undo each other. */
    private static boolean undoesTeammate(ServerPlayer p, String part) {
        int now = p.getServer().getTickCount();
        Switched last = SWITCHED.get(part);
        if (last != null && !last.by.equals(p.getUUID()) && now - last.tick < TOGETHER) {
            return true;
        }
        SWITCHED.put(part, new Switched(p.getUUID(), now));
        return false;
    }

    private static void consume(ServerPlayer p, InteractionHand hand) {
        p.getItemInHand(hand).consume(1, p);
    }

    // ------------------------------------------------------------------ the cab

    private void controls() {
        Tuning.Controls c = sim.tuning().controls;
        Interactions.register(part("0/throttle").prompt(() -> say("throttle", percent(sim.throttle())))
            .onAdjust((p, d) -> throttle(p, d * c.throttleStep))
            .onUse(p -> throttle(p, p.isShiftKeyDown() ? -c.throttleClick : c.throttleClick)));
        Interactions.register(part("0/brake").prompt(() -> say("brake", percent(sim.brake())))
            .onAdjust((p, d) -> brake(p, sim.brake() + d * c.brakeStep))
            .onUse(p -> {
                if (!undoesTeammate(p, "0/brake")) {
                    brake(p, sim.brake() > 0 ? 0 : 1);
                }
            }));
        Interactions.register(part("0/ebrake").prompt(() -> say(sim.emergencyBrake() ? "ebrake_release" : "ebrake")).onUse(this::emergencyBrake));
        Interactions.register(part("0/ignition").prompt(() -> say(sim.running() ? "ignition_off" : "ignition")).hold(hold.ignition)
            .whileHolding((p, t) -> {
                WorkPose.working(p, WorkPose.PUSH);
                if (t == 1) {
                    TURNING.put(p.getUUID(), !sim.running());
                    sound(p, "train.switch", "0/ignition", 0.8F, 1);
                }
                if (!sim.running() && sim.hasBattery()) {
                    systems.crank();
                }
            })
            .onUse(p -> {
                boolean start = Boolean.TRUE.equals(TURNING.remove(p.getUUID()));
                if (start == sim.running()) {
                    return; // a teammate was a moment faster
                }
                if (start) {
                    sim.start();
                } else {
                    sound(p, "train.switch", "0/ignition", 0.8F, 0.9F);
                    sim.stop();
                }
            }));
        Interactions.register(part("0/boost").prompt(() -> {
            TrainSim.BoostProblem no = sim.boostProblem();
            return no == TrainSim.BoostProblem.RECHARGING ? say("boost_wait", percent(sim.boostReady())) : say("boost");
        }).refuseWhen(p -> {
            TrainSim.BoostProblem no = sim.boostProblem();
            return no == null ? null : say("boost_no." + no.name().toLowerCase(Locale.ROOT));
        }).onUse(p -> {
            sound(p, "train.switch", "0/boost", 1, 0.8F);
            sim.boost();
        }));
        Interactions.register(part("0/horn").prompt("interact.lasttrain.horn").onUse(p -> {
            Train t = systems.train();
            if (t != null && t.value("0/horn") == 0) {
                systems.horn(); // the synced value sounds it, see audio.client.TrainMix
                NeoForge.EVENT_BUS.post(new LastTrainEvent.Noise(level(p), t.pose(0).origin(), 96));
            }
        }));
        Interactions.register(part("0/headlights").prompt(() -> say(sim.headlightSwitch() ? "headlights_off" : "headlights")).onUse(p -> {
            if (undoesTeammate(p, "0/headlights")) {
                return;
            }
            sim.setHeadlights(!sim.headlightSwitch());
            sound(p, "train.switch", "0/headlights", 0.7F, sim.headlightSwitch() ? 1.1F : 0.95F);
            if (sim.headlightSwitch() && !sim.headlightsLit()) {
                p.displayClientMessage(say(sim.hasBattery() ? "headlights_flat" : "no_power"), true);
            }
        }));
    }

    private void throttle(ServerPlayer p, double by) {
        double before = sim.throttle();
        sim.setThrottle(before + by);
        if (sim.throttle() != before) {
            sound(p, "train.lever", "0/throttle", 0.6F, 0.9F + (float) sim.throttle() * 0.25F);
            if (by > 0 && !sim.running()) {
                p.displayClientMessage(say("engine_off"), true);
            } else if (by > 0 && (sim.brake() > 0 || sim.emergencyBrake())) {
                p.displayClientMessage(say("brake_on"), true);
            }
        }
    }

    private void brake(ServerPlayer p, double to) {
        double before = sim.brake();
        sim.setBrake(to);
        if (sim.brake() != before) {
            sound(p, "train.lever", "0/brake", 0.6F, 0.85F);
            if (sim.brake() == 0) {
                sound(p, "train.brake_release", "0/brake", 0.9F, 1);
            }
        }
    }

    private void emergencyBrake(ServerPlayer p) {
        if (undoesTeammate(p, "0/ebrake")) {
            return;
        }
        sim.setEmergencyBrake(!sim.emergencyBrake());
        sound(p, "train.lever", "0/ebrake", 1, 0.8F);
        if (sim.emergencyBrake()) {
            // Released again, the train must not leap forward.
            sim.setThrottle(0);
            Train t = systems.train();
            if (t != null && t.speedMetresPerSecond() > 1.5) {
                sound(p, "train.emergency_brake", "0/ebrake", 2.2F, 1);
                for (int c = 0; c < t.carriages(); c++) {
                    Fx.play(level(p), "fx.engine_sparks", com.thelasttrain.core.FxTarget.carriage(c, new net.minecraft.world.phys.Vec3(1.1, 0.05, -5), new net.minecraft.world.phys.Vec3(0, 0.35, -1)));
                    Fx.play(level(p), "fx.engine_sparks", com.thelasttrain.core.FxTarget.carriage(c, new net.minecraft.world.phys.Vec3(-1.1, 0.05, -5), new net.minecraft.world.phys.Vec3(0, 0.35, -1)));
                }
            }
        } else {
            sound(p, "train.brake_release", "0/ebrake", 1, 1);
        }
    }

    // ------------------------------------------------------------------ battery, fuel, coolant

    private void ports() {
        Interactions.register(part("0/battery_slot").prompt("interact.lasttrain.battery").hold(hold.battery)
            .enabledWhen(() -> systems.active() && !sim.hasBattery())
            .refuseWhen(needs(TrainItems.HEAVY_BATTERY.get(), "need_battery"))
            .whileHolding((p, t) -> {
                WorkPose.working(p, WorkPose.PUSH);
                if (t == 6 || t == hold.battery / 2) {
                    sound(p, "tool.wrench_hit", "0/battery_slot", 0.7F, 0.8F);
                }
            })
            .onUse(p -> {
                InteractionHand hand = holding(p, s -> s.is(TrainItems.HEAVY_BATTERY.get()));
                if (hand != null && !sim.hasBattery()) {
                    consume(p, hand);
                    sim.installBattery();
                    sound(p, "tool.fuse_insert", "0/battery_slot", 1.2F, 0.7F);
                    Fx.play(level(p), "fx.electrical_arc", PartSpots.target("0/battery_slot"));
                    p.displayClientMessage(say("battery_done"), true);
                }
            }));
        Interactions.register(part("0/fuel_port").prompt(() -> say("fuel", percent(sim.fuel()))).hold(hold.fuel)
            .refuseWhen(p -> sim.fuel() > 0.97 ? say("fuel_full") : needs(TrainItems.FUEL_CANISTER.get(), "need_fuel").apply(p))
            .whileHolding((p, t) -> pour(p, t, "tool.fuel_pour", "0/fuel_port"))
            .onUse(p -> {
                InteractionHand hand = holding(p, s -> s.is(TrainItems.FUEL_CANISTER.get()));
                if (hand != null) {
                    consume(p, hand);
                    sim.pourCanister();
                    p.displayClientMessage(say("fuel_done", percent(sim.fuel())), true);
                }
            }));
        Interactions.register(part("0/coolant_port").prompt(() -> say("coolant", percent(sim.temperature()))).hold(hold.coolant)
            .refuseWhen(p -> sim.temperature() < sim.tuning().heat.coolantUsefulAbove ? say("coolant_cold")
                : needs(TrainItems.COOLANT_CANISTER.get(), "need_coolant").apply(p))
            .whileHolding((p, t) -> {
                pour(p, t, "tool.coolant_pour", "0/coolant_port");
                if (t % 12 == 0) {
                    Fx.play(level(p), "fx.steam_vent", PartSpots.target("0/coolant_port"));
                }
            })
            .onUse(p -> {
                InteractionHand hand = holding(p, s -> s.is(TrainItems.COOLANT_CANISTER.get()));
                if (hand != null) {
                    consume(p, hand);
                    sim.pourCoolant();
                    sound(p, "train.steam_vent", "0/coolant_port", 1, 1.1F);
                    p.displayClientMessage(say("coolant_done", percent(sim.temperature())), true);
                }
            }));
    }

    private static void pour(ServerPlayer p, int t, String id, String part) {
        WorkPose.working(p, WorkPose.POUR);
        if (t == 1) {
            sound(p, id, part, 1, 1);
        }
    }

    // ------------------------------------------------------------------ repairs

    private void panels() {
        for (String id : new String[] {TrainSim.ENGINE, TrainSim.FUEL_LINE, TrainSim.MANIFOLD}) {
            Interactions.register(part(id).prompt(() -> say("repair." + id.substring(2))).hold(hold.repair)
                .enabledWhen(() -> systems.active() && sim.isBroken(id))
                .refuseWhen(TrainParts::needsTool)
                .whileHolding((p, t) -> work(p, t, id))
                .onUse(p -> finishRepair(p, id)));
        }
        // A fuse for a dead box, or a spare for the holder beside a live one.
        Interactions.register(part(TrainSim.FUSE).prompt(() -> say(sim.isBroken(TrainSim.FUSE) ? "repair.fuse_box" : "fuse_spare")).hold(hold.fuse)
            .enabledWhen(() -> systems.active() && (sim.isBroken(TrainSim.FUSE) || !sim.hasSpareFuse()))
            .refuseWhen(p -> {
                boolean fuse = holding(p, s -> s.is(TrainItems.SPARE_FUSE.get())) != null;
                boolean bridge = sim.isBroken(TrainSim.FUSE) && holding(p, s -> s.is(TrainItems.REPAIR_KIT.get())) != null;
                return fuse || bridge ? null : say(sim.isBroken(TrainSim.FUSE) ? "need_fuse" : "need_fuse_spare");
            })
            .whileHolding((p, t) -> {
                WorkPose.working(p, WorkPose.PUSH);
                if (sim.isBroken(TrainSim.FUSE) && t % 14 == 3) {
                    Fx.play(level(p), "fx.electrical_arc", PartSpots.target(TrainSim.FUSE));
                    sound(p, "env.electric_spark", TrainSim.FUSE, 0.6F, 1.1F);
                }
            })
            .onUse(p -> {
                InteractionHand fuse = holding(p, s -> s.is(TrainItems.SPARE_FUSE.get()));
                boolean broken = sim.isBroken(TrainSim.FUSE);
                InteractionHand used = fuse != null || !broken ? fuse : holding(p, s -> s.is(TrainItems.REPAIR_KIT.get()));
                if (used == null) {
                    return;
                }
                if (broken ? sim.repair(TrainSim.FUSE, fuse == null) : sim.fitSpareFuse()) {
                    consume(p, used);
                    sound(p, "tool.fuse_insert", TrainSim.FUSE, 1.2F, 1);
                    if (!broken) {
                        p.displayClientMessage(say("fuse_spare_done"), true);
                    }
                }
            }));
    }

    @Nullable
    private static Component needsTool(ServerPlayer p) {
        return holding(p, TrainParts::isTool) == null ? say("need_tool") : null;
    }

    private static void work(ServerPlayer p, int t, String part) {
        WorkPose.working(p, WorkPose.REPAIR);
        if (t % 14 == 4) {
            sound(p, "tool.wrench_hit", part, 0.9F, 0.92F + p.getRandom().nextFloat() * 0.16F);
        }
        if (t % 28 == 18) {
            Fx.play(level(p), "fx.weld_install", PartSpots.target(part));
        }
    }

    /** A wrench makes it work again; a repair kit is used up and also mends some of the hull around it. */
    private void finishRepair(ServerPlayer p, String part) {
        InteractionHand tool = holding(p, TrainParts::isTool);
        if (tool == null) {
            return;
        }
        boolean kit = p.getItemInHand(tool).is(TrainItems.REPAIR_KIT.get());
        if (sim.repair(part, kit) && kit) {
            consume(p, tool);
        }
    }

    // ------------------------------------------------------------------ doors and windows

    private void openings() {
        Train t = systems.train();
        for (int c = 0; c < TrainView.CONSIST.length; c++) {
            for (String name : TrainView.defOf(c).dynamic.keySet()) {
                String id = c + "/" + name;
                boolean window = TrainSim.isWindow(id);
                if (!window && !TrainSim.isDoor(id)) {
                    continue;
                }
                int state = sim.isBroken(id) ? 2 : t != null && t.isOpen(c, name) ? 1 : 0;
                if (!Integer.valueOf(state).equals(SHOWN.put(id, state))) {
                    if (window) {
                        window(c, id);
                    } else {
                        door(c, name, id, state);
                    }
                }
            }
        }
    }

    private void door(int c, String name, String id, int state) {
        AABB box = PartSpots.box(id);
        if (!TrainView.defOf(c).raw.getAsJsonObject("parts").has(name)) {
            box = box.inflate(0.12);
        }
        if (state != 0) {
            box = handle(box, name);
        }
        Interactable i = Interactable.custom(id, c, box).enabledWhen(systems::active);
        if (state == 2) {
            i.prompt(() -> say("repair.door", Feedback.partName(id))).hold(hold.doorRepair)
                .refuseWhen(TrainParts::needsTool)
                .whileHolding((p, t) -> work(p, t, id))
                .onUse(p -> finishRepair(p, id));
        } else {
            i.prompt(() -> say(state == 1 ? "door_close" : "door_open", Feedback.partName(id))).onUse(p -> {
                Train t = systems.train();
                if (t != null && !sim.isBroken(id) && !undoesTeammate(p, id)) {
                    t.setOpen(c, name, state == 0);
                    sound(p, "train.door_slide", id, 0.9F, state == 0 ? 1.05F : 0.95F);
                }
            });
        }
        Interactions.register(i);
    }

    /** With the leaf out of the way, only its edge can be used, so that aiming through an open door does not shut it. */
    private static AABB handle(AABB b, String name) {
        if (name.equals("hatch")) {
            return new AABB(b.minX, b.minY - 0.1, b.minZ - 0.3, b.maxX, b.maxY + 0.2, b.minZ + 0.12);
        }
        return b.getZsize() > b.getXsize() ? new AABB(b.minX - 0.05, b.minY, b.minZ - 0.35, b.maxX + 0.05, b.maxY, b.minZ + 0.12)
            : new AABB(b.minX - 0.35, b.minY, b.minZ - 0.05, b.minX + 0.12, b.maxY, b.maxZ + 0.05);
    }

    /** A broken window is boarded up from the sill below it, for the same reason. */
    private void window(int c, String id) {
        AABB b = PartSpots.box(id);
        AABB sill = new AABB(b.minX - 0.25, b.minY - 0.35, b.minZ, b.maxX + 0.25, b.minY + 0.08, b.maxZ);
        Interactions.register(Interactable.custom(id, c, sill).prompt(() -> say("repair.window")).hold(hold.windowRepair)
            .enabledWhen(() -> systems.active() && sim.isBroken(id))
            .refuseWhen(TrainParts::needsTool)
            .whileHolding((p, t) -> work(p, t, id))
            .onUse(p -> finishRepair(p, id)));
    }
}
