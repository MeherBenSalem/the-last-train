package com.thelasttrain.worldgen;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.thelasttrain.LastTrain;
import com.thelasttrain.core.ActionRegistry;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.core.MissionContext;
import com.thelasttrain.mechanical.TrainSystems;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainManager;
import com.thelasttrain.worldgen.block.PropBlock;
import com.thelasttrain.worldgen.block.PropMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Game test of the map's blocks, enabled with -Dlasttrain.scenario=mapblocks: tries the gates with a real train, set_prop and checkpoints, and
 * photographs every block, prop and gate. python tools/play_test.py mapblocks --roles camera. Needs an empty flat world.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class MapScenario {
    private static final String RUN = System.getProperty("lasttrain.scenario", "");
    private static final boolean ON = RUN.startsWith("mapblocks");
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /** Runs, then waits {@code ticks}, or less if {@code until} comes true before. */
    private record Step(int ticks, Runnable run, BooleanSupplier until) {}

    private static final List<Step> STEPS = new ArrayList<>();
    private static int next = -1;
    private static int wait;
    private static int problems;
    private static ServerLevel level;
    private static ServerPlayer camera;
    private static Husk visitor;

    private MapScenario() {}

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        if (!ON) {
            return;
        }
        if (next < 0) {
            List<ServerPlayer> players = event.getServer().getPlayerList().getPlayers();
            if (players.isEmpty() || players.getFirst().tickCount < 40) {
                return;
            }
            level = event.getServer().overworld();
            camera = players.getFirst();
            camera.setGameMode(GameType.SPECTATOR);
            level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, event.getServer());
            level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, event.getServer());
            level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, event.getServer());
            if (RUN.endsWith("_haven")) {
                gates("haven.sea_gate");
                remembered("haven.sea_gate");
                switches();
                train("haven.sea_gate");
            } else {
                if (!RUN.endsWith("_gates")) {
                    looks();
                }
                if (!RUN.endsWith("_looks")) {
                    gates("");
                }
                props();
                commands();
                if (!RUN.endsWith("_looks")) {
                    train("depot.rail_gate");
                }
                light();
            }
            next = 0;
        }
        if (--wait > 0 && !(next > 0 && STEPS.get(next - 1).until.getAsBoolean())) {
            return;
        }
        if (next == STEPS.size()) {
            LastTrain.LOG.info(problems == 0 ? "SCENARIO finished" : "SCENARIO failed with {} problems", problems);
            event.getServer().halt(false);
            wait = Integer.MAX_VALUE;
            return;
        }
        Step s = STEPS.get(next++);
        try {
            s.run.run();
        } catch (RuntimeException e) {
            LastTrain.LOG.error("SCENARIO problem: step {} threw", next - 1, e);
            problems++;
        }
        wait = s.ticks;
    }

    private static void then(int ticks, Runnable run) {
        STEPS.add(new Step(ticks, run, () -> false));
    }

    private static void waitFor(int atMost, BooleanSupplier until) {
        STEPS.add(new Step(atMost, () -> { }, until));
    }

    private static void check(boolean good, String what) {
        if (good) {
            LastTrain.LOG.info("SCENARIO ok: {}", what);
        } else {
            LastTrain.LOG.error("SCENARIO problem: {}", what);
            problems++;
        }
    }

    private static void light() {
        BlockState on = PropBlock.withMode(of("control_console"), PropMode.ON);
        check(on.getLightEmission() == 7 && with(on, "part", "3").getLightEmission() == 0, "a large console shines from its first blocks only");
        BlockState flood = of("flood_light");
        check(PropBlock.withMode(flood, PropMode.ON).getLightEmission() == 15 && PropBlock.withMode(flood, PropMode.FAULT).getLightEmission() == 0,
            "a lamp without a fault look is dark in fault");
    }

    /** Moves the camera, gives chunks {@code settle} ticks to arrive and takes a picture. */
    private static void shot(String name, int settle, Vec3 eye, Vec3 at) {
        then(settle, () -> {
            Vec3 d = at.subtract(eye);
            float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
            float pitch = (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()));
            camera.teleportTo(level, eye.x, eye.y - camera.getEyeHeight(), eye.z, Set.of(), yaw, pitch);
        });
        then(4, () -> camera.displayClientMessage(Component.literal("SHOT " + name), true));
    }

    private static void put(BlockPos p, BlockState s) {
        level.setBlock(p, s, FLAGS);
    }

    private static BlockState of(String name) {
        return MapBlocks.get(name).defaultBlockState();
    }

    @SuppressWarnings("unchecked")
    private static <T extends Comparable<T>> BlockState with(BlockState s, String property, String value) {
        for (Property<?> p : s.getProperties()) {
            if (p.getName().equals(property)) {
                return p.getValue(value).map(v -> s.setValue((Property<T>) p, (T) v)).orElseThrow();
            }
        }
        throw new IllegalArgumentException(s + " has no " + property);
    }

    // ---- looks ----

    private static final int X = 1000;
    private static final int Y = -60;

    private static JsonObject def(String name) {
        return MapBlocks.DATA.getAsJsonObject("blocks").getAsJsonObject(name);
    }

    private static void looks() {
        then(30, () -> {
            level.setDayTime(5000);
            camera.teleportTo(level, X + 14, Y + 6, 1020, Set.of(), 180, 0);
        });
        List<String> full = new ArrayList<>();
        List<String> shaped = new ArrayList<>();
        List<String> small = new ArrayList<>();
        List<String> large = new ArrayList<>();
        for (String n : MapBlocks.names()) {
            JsonObject d = def(n);
            switch (d.get("kind").getAsString()) {
                case "cube", "axis", "flat_axis" -> full.add(n);
                case "gate_core", "invisible" -> { }
                case "prop" -> {
                    JsonArray s = d.getAsJsonArray("size");
                    (Math.max(s.get(0).getAsInt(), s.get(2).getAsInt()) > 4 ? large : small).add(n);
                }
                default -> shaped.add(n);
            }
        }
        // Full blocks: a wall of 3 x 3 patches, ten to a row, two rows to a picture.
        for (int i = 0; i < full.size(); i += 20) {
            List<String> part = full.subList(i, Math.min(i + 20, full.size()));
            int z = 1000 + i * 3;
            then(2, () -> {
                for (int k = 0; k < part.size(); k++) {
                    for (int c = 0; c < 9; c++) {
                        put(new BlockPos(X + k % 10 * 3 + c % 3, Y + k / 10 * 3 + c / 3, z), of(part.get(k)));
                    }
                }
                LastTrain.LOG.info("SCENARIO full blocks, from below left: {}", part);
            });
            shot("full_" + i / 20, 45, new Vec3(X + 15, Y + 4, z + 12), new Vec3(X + 15, Y + 2.8, z));
        }
        for (int i = 0; i < shaped.size(); i += 24) {
            List<String> part = shaped.subList(i, Math.min(i + 24, shaped.size()));
            int z = 1200 + i * 3;
            then(2, () -> {
                terraces(z, 3, 26);
                for (int k = 0; k < part.size(); k++) {
                    display(part.get(k), new BlockPos(X + 1 + k % 8 * 3, Y + k / 8 * 3 + 1, z - k / 8 * 3));
                }
                LastTrain.LOG.info("SCENARIO shaped blocks, 8 to a row, from the front left: {}", part);
            });
            shot("shaped_" + i / 24, 45, new Vec3(X + 12, Y + 9, z + 6.5), new Vec3(X + 12, Y + 4, z - 3));
        }
        rows("small", small, 1500, 20, 3);
        rows("large", large, 2000, 30, 1);
    }

    private static void terraces(int z, int rows, int width) {
        for (int r = 0; r < rows; r++) {
            for (int x = -1; x <= width; x++) {
                for (int d = 0; d < 3; d++) {
                    for (int y = 0; y <= r * 3; y++) {
                        put(new BlockPos(X + x, Y + y, z - r * 3 - d + 1), of("cracked_concrete"));
                    }
                }
                for (int y = 1; y < 4; y++) {
                    put(new BlockPos(X + x, Y + r * 3 + y, z - r * 3 - 2), of("cracked_concrete"));
                }
            }
        }
    }

    /** One shaped block in the state it is mostly used in, two blocks wide. */
    private static void display(String name, BlockPos p) {
        BlockState s = of(name);
        String kind = def(name).get("kind").getAsString();
        for (int i = 0; i < 2; i++) {
            BlockPos q = p.offset(i, 0, 0);
            switch (kind) {
                case "stairs" -> put(q, s.setValue(BlockStateProperties.HORIZONTAL_FACING, i == 0 ? Direction.NORTH : Direction.EAST));
                case "slab" -> put(q, i == 0 ? s : with(s, "type", "top"));
                case "layers" -> put(q, with(s, "layers", i == 0 ? "3" : "7"));
                case "pane" -> {
                    put(q, with(s, i == 0 ? "east" : "west", "true"));
                    put(q.above(), with(s, i == 0 ? "east" : "west", "true"));
                }
                case "edge" -> put(q, with(s, "south", "true"));
                case "pipe" -> put(q, i == 0 ? with(with(s, "east", "true"), "down", "true") : with(with(s, "west", "true"), "up", "true"));
                case "multiface" -> {
                    put(q.north(0), with(s, "down", "true"));
                    put(q.above(), with(s, "north", "true"));
                    put(q.above().north(), of("cracked_concrete"));
                }
                case "plate" -> put(q, i == 0 ? s : with(s, "half", "bottom"));
                case "ladder" -> put(q, s.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
                case "door" -> {
                    if (i == 0) {
                        BlockState door = s.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH).setValue(BlockStateProperties.DOOR_HINGE, DoorHingeSide.LEFT);
                        put(q, door.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
                        put(q.above(), door.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
                    }
                }
                case "mounted" -> put(i == 0 ? q : q.above(), s.setValue(BlockStateProperties.FACING, i == 0 ? Direction.UP : Direction.SOUTH).setValue(PropBlock.MODE, PropMode.ON));
                default -> put(q, s);
            }
        }
    }

    /** Props in rows, every variant once, facing the camera; terraces of {@code tiers} rows make one picture. */
    private static void rows(String title, List<String> names, int z0, int width, int tiers) {
        List<List<BlockState>> rows = new ArrayList<>();
        List<List<int[]>> places = new ArrayList<>();
        int x = width + 1;
        for (String n : names) {
            JsonArray size = def(n).getAsJsonArray("size");
            boolean turned = size.get(2).getAsInt() > 4;            // vehicles show their side
            int w = turned ? size.get(2).getAsInt() : size.get(0).getAsInt();
            int variants = def(n).has("variants") ? def(n).get("variants").getAsInt() : 1;
            for (int v = 0; v < variants; v++) {
                if (x + w > width) {
                    rows.add(new ArrayList<>());
                    places.add(new ArrayList<>());
                    x = 0;
                }
                BlockState s = of(n).setValue(BlockStateProperties.HORIZONTAL_FACING, turned ? Direction.EAST : Direction.SOUTH);
                s = variants > 1 ? with(s, "variant", "" + v) : s;
                rows.getLast().add(PropBlock.withMode(s, PropMode.ON));
                places.getLast().add(new int[] {x + w / 2});
                x += w + 1;
            }
        }
        for (int i = 0; i < rows.size(); i += tiers) {
            int from = i;
            int count = Math.min(tiers, rows.size() - i);
            int z = z0 + i * 14;
            int depth = tiers == 1 ? 9 : 4;
            then(2, () -> {
                for (int r = 0; r < count; r++) {
                    int zr = z - r * depth;
                    for (int px = -2; px <= width + 1; px++) {
                        for (int d = 0; d < depth; d++) {
                            for (int y = 0; y <= r * 2; y++) {
                                put(new BlockPos(X + px, Y + y, zr - d + depth / 2), of("cracked_concrete"));
                            }
                        }
                    }
                    for (int k = 0; k < rows.get(from + r).size(); k++) {
                        BlockState s = rows.get(from + r).get(k);
                        ((PropBlock) s.getBlock()).parts(new BlockPos(X + places.get(from + r).get(k)[0], Y + r * 2 + 1, zr), s, MapScenario::put);
                    }
                    LastTrain.LOG.info("SCENARIO {} row {}: {}", title, from + r, rows.get(from + r).stream().map(s -> s.getBlock().getDescriptionId().substring(16)).toList());
                }
            });
            Vec3 at = new Vec3(X + width / 2.0, Y + (tiers == 1 ? 2.2 : 3), z - (tiers == 1 ? 0 : 4));
            shot(title + "_" + i / tiers, 45, at.add(0, tiers == 1 ? 4.5 : 5, tiers == 1 ? 15 : 11), at);
            if (title.equals("small") && i == 0) {
                then(30, () -> level.setDayTime(18000));
                shot(title + "_night", 4, at.add(0, 5, 11), at);
                then(2, () -> level.setDayTime(5000));
            }
        }
    }

    // ---- gates ----

    private static void act(String id, String anchor, boolean instant) {
        JsonObject p = new JsonObject();
        p.addProperty("anchor", anchor);
        if (instant) {
            p.addProperty("instant", true);
        }
        ActionRegistry.run(id, new MissionContext(level, 1, "test"), p);
    }

    /** Whether something of a player's size meets a block on its way through the opening at {@code left} of the centre. */
    private static boolean blocked(Anchors.Anchor a, double left) {
        Vec3 f = Vec3.directionFromRotation(0, a.yaw());
        for (double d = -5; d <= 5; d += 0.2) {
            Vec3 p = a.pos().add(f.scale(d)).add(f.z * left, 0.55, -f.x * left);
            if (!level.noCollision(AABB.ofSize(p.add(0, 0.9, 0), 0.6, 1.8, 0.6))) {
                return true;
            }
        }
        return false;
    }

    /** The closed gate leaves no way through. The derailed flatcar only fills the track; people may walk around it. */
    private static boolean holds(Anchors.Anchor a) {
        double reach = BlockerDef.get(a.name()).clears().equals("all") && !BlockerDef.get(a.name()).rubble() ? 2 : 4.4;
        for (double left = -reach; left <= reach; left += 0.4) {
            if (!blocked(a, left)) {
                return false;
            }
        }
        return true;
    }

    private static boolean open(Anchors.Anchor a) {
        for (double left = -3.4; left <= 3.4; left += 0.4) {
            if (blocked(a, left)) {
                return false;
            }
        }
        return true;
    }

    private static Vec3 beside(Anchors.Anchor a, double forward, double left, double up) {
        Vec3 f = Vec3.directionFromRotation(0, a.yaw());
        return a.pos().add(f.scale(forward)).add(f.z * left, up, -f.x * left);
    }

    private static void gates(String only) {
        for (BlockerDef d : BlockerDef.all().values()) {
            if (!d.anchor().contains(only) || !Anchors.exists(d.anchor())) {
                continue;
            }
            Anchors.Anchor a = Anchors.get(d.anchor());
            String name = d.anchor().replace('.', '_');
            Vec3 eye = beside(a, -17, d.anchor().startsWith("city") ? -7 : 6, d.rubble() ? 6 : 5);
            Vec3 at = beside(a, 0, d.anchor().startsWith("city") ? -2 : 0, d.rubble() ? 1.5 : 4);
            then(50, () -> {
                level.setDayTime(3000);
                camera.teleportTo(level, eye.x, eye.y, eye.z, Set.of(), 0, 0);
            });
            then(10, () -> {
                site(a, d);
                act("set_blocker", d.anchor(), true);
            });
            then(3, () -> check(Blockers.isClosed(level, d.anchor()) && holds(a), d.anchor() + " is solid across its width when closed"));
            shot(name + "_closed", 8, eye, at);
            then(d.openTicks() / 2, () -> act("clear_blocker", d.anchor(), false));
            then(2, () -> check(!Blockers.isPassable(level, d.anchor()), d.anchor() + " is not passable half way"));
            shot(name + "_half", 1, eye, at);
            then(d.openTicks() / 2 + 6, () -> { });
            then(2, () -> check(Blockers.isPassable(level, d.anchor()) && open(a), d.anchor() + " lets players through when open"));
            shot(name + "_open", 2, eye, at);
            if (d.solid() != null && d.anchor().equals("tunnel.blast_door")) {
                then(2, () -> {
                    visitor = EntityType.HUSK.create(level);
                    visitor.setNoAi(true);
                    visitor.setPersistenceRequired();
                    Vec3 v = beside(a, 0.2, 1, 0.6);
                    visitor.moveTo(v.x, v.y, v.z, 0, 0);
                    level.addFreshEntity(visitor);
                });
                then(d.closeTicks() + 12, () -> act("set_blocker", d.anchor(), false));
                then(2, () -> check(holds(a) && level.noCollision(visitor), "the falling door pushed a creature out of the way"));
                then(2, () -> visitor.discard());
            }
            then(2, () -> {
                act("clear_blocker", d.anchor(), true);
                Blockers.PARTICIPANT.load(level, new CompoundTag(), 1);
            });
            then(2, () -> check(Blockers.isClosed(level, d.anchor()) == d.startsClosed(), d.anchor() + " is back to a new adventure after an empty checkpoint"));
        }
    }

    private static void run(String command) {
        level.getServer().getCommands().performPrefixedCommand(camera.createCommandSourceStack().withPermission(2).withSuppressedOutput(), command);
    }

    private static void commands() {
        Anchors.Anchor a = Anchors.get("depot.rail_gate");
        then(40, () -> run("ltmap goto depot.rail_gate"));
        then(2, () -> {
            check(camera.position().distanceTo(a.pos()) < 0.1, "/ltmap goto brings the player to the anchor");
            run("ltmap open depot.rail_gate");
        });
        then(2, () -> {
            check(!Blockers.isClosed(level, "depot.rail_gate"), "/ltmap open opens a gate");
            run("ltmap close depot.rail_gate");
            check(Blockers.isClosed(level, "depot.rail_gate"), "/ltmap close closes it");
            run("ltmap prop depot.gate_control fault 2.5");
            check(level.getBlockState(BlockPos.containing(Anchors.get("depot.gate_control").pos().add(0, 0.5, 0))).getValue(PropBlock.MODE) == PropMode.FAULT,
                "/ltmap prop switches a console");
        });
        then(10, () -> {
            level.setDayTime(3000);
            site(a, BlockerDef.get(a.name()));
            camera.displayClientMessage(Component.literal("ANCHORS depot"), true);
        });
        shot("anchors", 45, beside(a, -26, 9, 9), beside(a, 0, 0, 2));
        then(5, () -> camera.displayClientMessage(Component.literal("ANCHORS"), true));
    }

    /** A piece of ground with track bed under the gate, and rubble where that is the blocker. */
    private static void site(Anchors.Anchor a, BlockerDef d) {
        BlockPos o = BlockPos.containing(a.pos());
        Vec3 f = Vec3.directionFromRotation(0, a.yaw());
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-24, 0, -24), o.offset(24, 0, 24))) {
            Vec3 v = p.getCenter().subtract(a.pos());
            double left = v.x * f.z - v.z * f.x;
            int top = (int) Math.floor(a.pos().y - 0.36 + 1e-3);
            double part = a.pos().y - 0.36 - top;
            BlockPos ground = new BlockPos(p.getX(), top, p.getZ());
            put(ground.below(), of("oily_gravel"));
            put(ground, Math.abs(left) < 3 ? with(of("ballast"), "layers", "" + Math.max(1, Math.round(part * 16))) : part > 0.4 ? of("cracked_concrete")
                : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        }
        if (d.rubble()) {
            int n = 0;
            for (BlockPos p : BlockPos.betweenClosed(o.offset(-7, 0, -7), o.offset(7, 5, 7))) {
                double h = p.getY() - o.getY();
                if (a.contains(p.getCenter()) && p.getCenter().y > a.pos().y && level.getBlockState(p).isAir() && h < 2 + Math.floorMod(p.hashCode() * 31, 3)) {
                    put(p.immutable(), of(n++ % 5 == 0 ? "cracked_concrete" : "broken_concrete"));
                }
            }
        }
    }

    private static void props() {
        Anchors.Anchor a = Anchors.get("depot.gate_control");
        BlockPos p = BlockPos.containing(a.pos().add(0, 0.5, 0));
        then(60, () -> camera.teleportTo(level, a.pos().x, a.pos().y + 4, a.pos().z + 6, Set.of(), 180, 20));
        then(4, () -> {
            for (BlockPos q : BlockPos.betweenClosed(p.offset(-4, -1, -4), p.offset(4, -1, 4))) {
                put(q.immutable(), of("cracked_concrete"));
            }
            BlockState console = of("control_console");
            ((PropBlock) console.getBlock()).parts(p, console, MapScenario::put);
            put(p.offset(6, 0, 0), of("work_light"));
        });
        then(4, () -> {
            JsonObject o = new JsonObject();
            o.addProperty("anchor", a.name());
            o.addProperty("mode", "on");
            ActionRegistry.run("set_prop", new MissionContext(level, 1, "test"), o);
        });
        then(2, () -> {
            boolean[] all = {true};
            BlockState console = level.getBlockState(p);
            ((PropBlock) MapBlocks.get("control_console")).parts(p, console, (q, s) -> all[0] &= level.getBlockState(q).getValue(PropBlock.MODE) == PropMode.ON);
            check(all[0], "set_prop switches every block of a console");
            check(level.getBlockState(p.offset(6, 0, 0)).getValue(PropBlock.MODE) == PropMode.OFF, "set_prop leaves blocks outside its radius alone");
        });
        then(3, () -> {
            CompoundTag saved = WorldProps.PARTICIPANT.save(level);
            WorldProps.PARTICIPANT.load(level, new CompoundTag(), 1);
            check(level.getBlockState(p).getValue(PropBlock.MODE) == PropMode.OFF, "an empty checkpoint switches the console off again");
            WorldProps.PARTICIPANT.load(level, saved, 1);
            check(level.getBlockState(p).getValue(PropBlock.MODE) == PropMode.ON, "a checkpoint switches the console on again");
        });
    }

    /** An opened gate must still be open after a checkpoint, also when something else happened in between. */
    private static void remembered(String gate) {
        Anchors.Anchor a = Anchors.get(gate);
        CompoundTag[] saved = {null};
        then(3, () -> act("clear_blocker", gate, true));
        then(2, () -> {
            saved[0] = Blockers.PARTICIPANT.save(level);
            Blockers.PARTICIPANT.load(level, new CompoundTag(), 1);
        });
        then(2, () -> {
            check(Blockers.isClosed(level, gate) && holds(a), gate + " is shut in a new adventure");
            Blockers.PARTICIPANT.load(level, saved[0], 1);
        });
        then(2, () -> check(Blockers.isPassable(level, gate) && open(a), gate + " is open again after its checkpoint"));
    }

    /** One of every block with a mode around an anchor: all off, then all on by one set_prop. */
    private static void switches() {
        Anchors.Anchor a = Anchors.get("haven.final_stop");
        BlockPos o = BlockPos.containing(a.pos()).above(12);
        List<BlockPos> at = new ArrayList<>();
        Vec3 eye = o.getCenter().add(0, 5, 13);
        then(40, () -> camera.teleportTo(level, eye.x, eye.y, eye.z, Set.of(), 180, 20));
        then(4, () -> {
            level.setDayTime(18000);
            int n = 0;
            for (String name : MapBlocks.names()) {
                BlockState s = of(name);
                if (!s.hasProperty(PropBlock.MODE)) {
                    continue;
                }
                s = PropBlock.withMode(s, PropMode.OFF);
                if (s.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING)) {
                    s = s.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, net.minecraft.core.Direction.SOUTH);
                }
                BlockPos p = o.offset(n % 7 * 4 - 12, n / 7 * 2, -n / 7 * 4);
                for (BlockPos q : BlockPos.betweenClosed(p.offset(-2, -1, -3), p.offset(2, -1, 0))) {
                    put(q.immutable(), of("dark_concrete"));
                }
                if (s.getBlock() instanceof PropBlock prop) {
                    prop.parts(p, s, MapScenario::put);
                } else {
                    put(p, s);
                }
                at.add(p);
                n++;
            }
        });
        shot("switches_off", 10, eye, o.getCenter().add(0, 2, -6));
        then(3, () -> {
            JsonObject p = new JsonObject();
            p.addProperty("anchor", a.name());
            p.addProperty("mode", "on");
            p.addProperty("radius", 40);
            ActionRegistry.run("set_prop", new MissionContext(level, 1, "test"), p);
        });
        then(2, () -> {
            for (BlockPos p : at) {
                BlockState s = level.getBlockState(p);
                check(s.hasProperty(PropBlock.MODE) && s.getValue(PropBlock.MODE) == PropMode.ON, "set_prop on switches " + s.getBlock().getDescriptionId() + ", light " + s.getLightEmission());
            }
        });
        shot("switches_on", 10, eye, o.getCenter().add(0, 2, -6));
        shot("switches_near", 6, o.getCenter().add(2, 5, 4), o.getCenter().add(2, 4, -8));
        then(2, () -> WorldProps.PARTICIPANT.load(level, new CompoundTag(), 1));
    }

    private static double front() {
        return TrainManager.get(level).train().s();
    }

    private static void train(String gate) {
        Anchors.Anchor a = Anchors.get(gate);
        then(4, () -> {
            TrainManager.get(level).create("main", a.s() - 20);
            act("set_blocker", gate, true);
        });
        then(4, () -> camera.teleportTo(level, a.pos().x - 14, a.pos().y + 6, a.pos().z + 14, Set.of(), -130, 15));
        then(4, () -> TrainSystems.get(level).sim().startAtOnce());
        then(20, () -> TrainManager.get(level).train().setThrottle(1));
        waitFor(500, () -> front() > a.s() - 2.2 && TrainManager.get(level).train().speed() < 0.001);
        then(1, () -> {
            check(front() > a.s() - 2.3 && front() <= a.s() - 1.9, "the train drives up to the closed gate and stops, at s " + front());
            act("clear_blocker", gate, false);
        });
        then(80, () -> { });
        then(1, () -> check(front() <= a.s() - 1.9, "the train waits until the gate is high enough"));
        waitFor(400, () -> front() > a.s() + 5);
        then(1, () -> {
            check(front() > a.s() + 5, "the train drives on through the open gate, now at s " + front());
            act("set_blocker", gate, false);
            check(Blockers.isClosed(level, gate), "a gate told to close under a train counts as closed");
        });
        then(30, () -> { });
        then(1, () -> check(open(a) && front() < a.s() + 60, "the gate waits while the train is in the opening, at s " + front()));
        waitFor(900, () -> front() > a.s() + 70);
        then(1, () -> TrainManager.get(level).train().setThrottle(0));
        then(90, () -> { });
        then(1, () -> {
            check(front() > a.s() + 70 && holds(a), "the gate closed behind the train, now at s " + front());
            TrainManager.get(level).remove();
        });
    }
}
