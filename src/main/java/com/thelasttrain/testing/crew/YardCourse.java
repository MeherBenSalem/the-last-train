package com.thelasttrain.testing.crew;

import com.google.gson.JsonObject;
import com.thelasttrain.core.event.LastTrainEvent;
import com.thelasttrain.interaction.Interactable;
import com.thelasttrain.interaction.Interactions;
import com.thelasttrain.missions.net.ObjectivesPayload;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainManager;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Proves that the automated crew works, without the adventure: walking and climbing in the world, carrying a part to the train, boarding,
 * driving, fighting aboard, stopping at a mark on a curve, getting off and working beside the train. It uses the same objective messages,
 * controls and interactables as the chapters.
 */
final class YardCourse {
    private static final double START = 80;
    private static final double STOP = 310;

    private record Goal(String id, String text, List<String> markers, BooleanSupplier done) {}

    private static boolean running;
    private static int step = -1;
    private static List<List<Goal>> steps;
    private static final Set<String> USED = new HashSet<>();
    private static final Map<String, Integer> COUNT = new LinkedHashMap<>();
    private static final Set<String> COMPLETE = new HashSet<>();
    private static final List<Husk> HUSKS = new ArrayList<>();

    private YardCourse() {}

    static boolean running() {
        return running;
    }

    private static Vec3 beside(Train t, double s, double side, double up) {
        Vec3 p = t.route().pointAt(s, side, 0);
        return new Vec3(p.x, -60 + up, p.z);
    }

    private static void block(ServerLevel level, Vec3 p, BlockState b) {
        level.setBlock(BlockPos.containing(p), b, Block.UPDATE_CLIENTS);
    }

    private static AABB around(Vec3 p) {
        return new AABB(p.x - 0.5, p.y, p.z - 0.5, p.x + 0.5, p.y + 1, p.z + 0.5);
    }

    private static void used(String id) {
        USED.add(id);
        COUNT.merge(id, 1, Integer::sum);
    }

    static void begin(ServerLevel level) {
        running = true;
        level.setDayTime(6000);
        Train t = TrainManager.get(level).create("proto", START);
        for (int c = 0; c < t.carriages(); c++) {
            for (String part : t.def(c).dynamic.keySet()) {
                t.setOpen(c, part, part.startsWith("door_") || part.equals("hatch") || part.equals("rear_gate"));
            }
        }
        t.setEngine(new Train.Engine() {
            @Override
            public double acceleration(Train train) {
                return USED.contains("0/ignition") ? 0.006 : 0;
            }

            @Override
            public double topSpeed(Train train) {
                return USED.contains("0/ignition") ? 0.65 : 0;
            }
        });
        t.setBarrier("yard", STOP + 6);

        // The track bed as docs/reference/map-track-bed.md promises it, 0.35 under the rail top, along both places where the train stands.
        BlockState bed = Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 3); // one can stand on it a quarter block up
        for (double s = 5; s <= STOP + 10; s += s < 90 || s > STOP - 80 ? 0.5 : 5) {
            for (double side = -4; side <= 4; side += 0.5) {
                block(level, beside(t, s, side, 0.2), bed);
            }
        }
        // A walled hut with a door gap on the far side, stairs inside and the lever on a loft.
        for (int s = 50; s <= 60; s++) {
            for (int side = 10; side <= 18; side++) {
                boolean wall = s == 50 || s == 60 || side == 10 || side == 18;
                for (int up = 0; up < 6; up++) {
                    if (wall && !(side == 18 && s == 55 && up < 2)) {
                        block(level, beside(t, s + 0.5, side + 0.5, up + 0.5), Blocks.OAK_PLANKS.defaultBlockState());
                    }
                }
                if (!wall && s >= 57) {
                    block(level, beside(t, s + 0.5, side + 0.5, 2.5), Blocks.OAK_PLANKS.defaultBlockState());
                }
            }
        }
        for (int i = 0; i < 2; i++) { // steps up to the loft
            for (int up = 0; up <= i; up++) {
                block(level, beside(t, 55.5 + i, 12.5, up + 0.5), Blocks.COBBLESTONE.defaultBlockState());
            }
        }
        Vec3 lever = beside(t, 58.5, 16.5, 3);
        Vec3 crate = beside(t, 30, -14, 0);
        Vec3 far = beside(t, 272, 16, 0);
        for (Vec3 p : List.of(crate, far)) {
            block(level, p.add(0, 0.5, 0), Blocks.BARREL.defaultBlockState());
        }

        Interactions.register(Interactable.custom("yard.lever", -1, around(lever)).prompt(() -> Component.literal("Lever")).hold(20).onUse(p -> used("yard.lever")));
        Interactions.register(Interactable.custom("yard.crate", -1, around(crate)).prompt(() -> Component.literal("Crate")).onUse(p -> {
            used("yard.crate");
            if (!p.getInventory().contains(new ItemStack(Items.IRON_INGOT))) {
                p.getInventory().add(new ItemStack(Items.IRON_INGOT));
            }
        }));
        Interactions.register(Interactable.custom("yard.far", -1, around(far)).prompt(() -> Component.literal("Radio")).hold(30).onUse(p -> used("yard.far")));
        Interactions.register(Interactable.part("1/fuse_box").prompt(() -> Component.literal("Fuse box")).hold(30)
            .refuseWhen(p -> p.getInventory().contains(new ItemStack(Items.IRON_INGOT)) ? null : Component.literal("You need a fuse"))
            .onUse(p -> {
                p.getInventory().clearOrCountMatchingItems(i -> i.is(Items.IRON_INGOT), 1, p.inventoryMenu.getCraftSlots());
                used("1/fuse_box");
            }));
        // All four press this at once. It must act exactly once.
        Interactions.register(Interactable.part("2/supply_locker").prompt(() -> Component.literal("Locker")).hold(20)
            .enabledWhen(() -> !USED.contains("2/supply_locker")).onUse(p -> used("2/supply_locker")));
        Interactions.register(Interactable.part("0/ignition").prompt(() -> Component.literal("Ignition")).onUse(p -> {
            used("0/ignition");
            t.setValue("0/ignition", 1);
        }));
        Interactions.register(Interactable.part("0/throttle").prompt(() -> Component.literal("Throttle"))
            .onAdjust((p, d) -> {
                t.setThrottle(t.throttle() + d * 0.25);
                t.setValue("0/throttle", (float) t.throttle());
            }));
        Interactions.register(Interactable.part("0/brake").prompt(() -> Component.literal("Brake"))
            .onAdjust((p, d) -> {
                t.setBrake(t.brake() + d * 0.25);
                t.setValue("0/brake", (float) t.brake());
            }));

        for (ServerPlayer p : level.players()) {
            p.setGameMode(GameType.SURVIVAL);
            int n = CrewServer.number(p);
            Vec3 at = beside(t, 40 + n * 5, 7, 0);
            p.teleportTo(at.x, at.y, at.z);
            p.getInventory().add(new ItemStack(Items.IRON_SWORD));
        }
        steps = List.of(
            List.of(new Goal("yard_lever", "Pull the lever in the hut", List.of("yard.lever"), () -> USED.contains("yard.lever")),
                new Goal("yard_fuse", "Carry a fuse to the fuse box", List.of("1/fuse_box"), () -> USED.contains("1/fuse_box"))),
            List.of(new Goal("yard_locker", "Open the locker together", List.of("2/supply_locker"), () -> USED.contains("2/supply_locker"))),
            List.of(new Goal("yard_depart", "Drive on", List.of("0/throttle"), () -> t.s() > 150)),
            List.of(new Goal("yard_fight", "Clear the train", List.of(), () -> !HUSKS.isEmpty() && HUSKS.stream().noneMatch(Husk::isAlive))),
            List.of(new Goal("yard_stop", "Stop at the mark", List.of(), () -> t.speed() == 0 && Math.abs(t.s() - STOP) < 8)),
            List.of(new Goal("yard_far", "Use the radio beside the line", List.of("yard.far"), () -> USED.contains("yard.far"))),
            List.of(new Goal("yard_aboard", "Everybody back aboard", List.of(),
                () -> level.players().size() == 4 && level.players().stream().allMatch(p -> TrainPhysics.ride(p).carriage >= 0))));
    }

    static void tick(ServerLevel level) {
        if (step < 0) {
            if (CrewServer.clock() > 20) {
                next(level);
            }
            return;
        }
        boolean changed = false;
        for (Goal g : steps.get(step)) {
            if (!COMPLETE.contains(g.id) && g.done.getAsBoolean()) {
                COMPLETE.add(g.id);
                NeoForge.EVENT_BUS.post(new LastTrainEvent.ObjectiveCompleted(level, g.id));
                changed = true;
            }
        }
        if (steps.get(step).stream().allMatch(g -> COMPLETE.contains(g.id))) {
            next(level);
        } else if (changed || CrewServer.clock() % 100 == 0) { // repeated for players who join again
            send(level);
        }
    }

    private static void next(ServerLevel level) {
        step++;
        if (step == steps.size()) {
            running = false;
            JsonObject counts = new JsonObject();
            COUNT.forEach(counts::addProperty);
            TestLog.event("counts", "uses", counts);
            boolean once = COUNT.get("2/supply_locker") == 1;
            TestLog.event("check", "name", "four players using one thing at once", "ok", once, "detail", "acted " + COUNT.get("2/supply_locker") + " times");
            CrewServer.finish(level.getServer(), once ? null : "the shared locker acted more than once");
            return;
        }
        Train t = TrainManager.get(level).train();
        for (Goal g : steps.get(step)) {
            NeoForge.EVENT_BUS.post(new LastTrainEvent.ObjectiveStarted(level, g.id));
            if (g.id.equals("yard_fight")) {
                for (int i = 0; i < 3; i++) {
                    Husk h = EntityType.HUSK.create(level);
                    Vec3 w = t.pose(2).toWorld(0, 1.3, 4 - 3 * i);
                    h.moveTo(w.x, w.y, w.z, 0, 0);
                    h.setPersistenceRequired();
                    level.addFreshEntity(h);
                    HUSKS.add(h);
                }
            }
        }
        send(level);
    }

    private static void send(ServerLevel level) {
        List<ObjectivesPayload.Entry> entries = new ArrayList<>();
        for (Goal g : steps.get(step)) {
            entries.add(new ObjectivesPayload.Entry(g.id, Component.literal(g.text), COMPLETE.contains(g.id), false, 0, 0, g.markers));
        }
        PacketDistributor.sendToAllPlayers(new ObjectivesPayload(true, false, 1, Component.literal("Yard course"), entries));
    }
}
