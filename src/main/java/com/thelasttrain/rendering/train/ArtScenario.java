package com.thelasttrain.rendering.train;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thelasttrain.LastTrain;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainManager;
import com.thelasttrain.train.TrainView;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Server half of the picture session for the train models, enabled with -Dlasttrain.scenario=trainart. Reads a list of shots from the file
 * in -Dlasttrain.trainart.shots, puts the train into each state in turn and tells the client which shot is on through a train value.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class ArtScenario {
    public static final boolean ON = "trainart".equals(System.getProperty("lasttrain.scenario"));
    public static final String SHOT = "shot";
    private static final int FIRST_WAIT = 160;
    private static JsonObject script;
    private static int shot = -1;
    private static int left = FIRST_WAIT;
    private static double speed;

    private ArtScenario() {}

    public static JsonObject script() {
        if (script == null) {
            try {
                script = JsonParser.parseString(Files.readString(Path.of(System.getProperty("lasttrain.trainart.shots")))).getAsJsonObject();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return script;
    }

    /** After the train's own systems, before the values go out. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    static void tick(LevelTickEvent.Post event) {
        if (!ON || !(event.getLevel() instanceof ServerLevel level) || level != level.getServer().overworld() || level.players().isEmpty()) {
            return;
        }
        MinecraftServer server = level.getServer();
        JsonArray shots = script().getAsJsonArray("shots");
        TrainManager manager = TrainManager.get(level);
        if (manager.train() == null) {
            JsonObject first = shots.get(0).getAsJsonObject();
            manager.create(script().has("route") ? script().get("route").getAsString() : "proto", first.has("s") ? first.get("s").getAsDouble() : 200);
            level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, server);
            level.getGameRules().getRule(GameRules.RULE_WEATHER_CYCLE).set(false, server);
            level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
        }
        Train t = manager.train();
        Train.Engine engine = new Train.Engine() {
            @Override
            public double acceleration(Train train) {
                return 0.03;
            }

            @Override
            public double topSpeed(Train train) {
                return speed / 20;
            }
        };
        t.setEngine(engine);
        for (ServerPlayer p : level.players()) {
            if (!p.isSpectator()) {
                p.setGameMode(GameType.SPECTATOR);
                Vec3 at = t.pose(0).toWorld(8, 4, 12);
                p.teleportTo(at.x, at.y, at.z);
            }
        }
        if (--left <= 0 || shot < 0) {
            shot++;
            if (shot == shots.size()) {
                LastTrain.LOG.info("SCENARIO finished");
                server.halt(false);
                left = 1000;
                return;
            }
            JsonObject next = shots.get(shot).getAsJsonObject();
            if (next.has("route")) { // on another line, with a new train
                manager.create(next.get("route").getAsString(), next.get("s").getAsDouble());
                t = manager.train();
                t.setEngine(engine);
            }
            begin(level, t, next);
            LastTrain.LOG.info("SHOT {}", shots.get(shot).getAsJsonObject().get("name").getAsString());
        }
        t.setThrottle(speed > 0 ? 1 : 0);
        t.setBrake(speed > 0 ? 0 : 1);
        JsonObject now = shots.get(Math.min(shot, shots.size() - 1)).getAsJsonObject();
        t.setValue(SHOT, shot + 1);
        if (now.has("values")) {
            for (Map.Entry<String, JsonElement> e : now.getAsJsonObject("values").entrySet()) {
                t.setValue(e.getKey(), e.getValue().getAsFloat());
            }
        }
    }

    private static void begin(ServerLevel level, Train t, JsonObject o) {
        left = (o.has("wait") ? o.get("wait").getAsInt() : 40) + (shot == 0 || o.has("route") ? FIRST_WAIT : 0);
        if (o.has("s") && Math.abs(o.get("s").getAsDouble() - t.s()) > 1 && shot > 0) {
            t.relocate(o.get("s").getAsDouble());
            left += 60;
        }
        speed = o.has("speed") ? o.get("speed").getAsDouble() : 0;
        if (o.has("time")) {
            level.setDayTime(o.get("time").getAsLong());
        }
        boolean rain = o.has("rain") && o.get("rain").getAsBoolean();
        level.setWeatherParameters(rain ? 0 : 99999, rain ? 99999 : 0, rain, false);
        for (int c = 0; c < t.carriages(); c++) {
            for (String part : TrainView.defOf(c).dynamic.keySet()) {
                t.setOpen(c, part, false);
            }
        }
        if (o.has("deck")) { // a block deck under the line, for pictures of the bridge without the map
            JsonArray d = o.getAsJsonArray("deck");
            for (double s = d.get(0).getAsDouble(); s < d.get(1).getAsDouble(); s += 0.5) {
                for (double side = -4; side <= 4; side += 0.5) {
                    level.setBlock(BlockPos.containing(t.route().pointAt(s, side, -1)), Blocks.STONE_BRICKS.defaultBlockState(), 2);
                    if (Math.abs(side) < 2.6) {
                        level.setBlock(BlockPos.containing(t.route().pointAt(s, side, -0.4)), Blocks.GRAVEL.defaultBlockState(), 2);
                    }
                }
            }
        }
        if (o.has("run")) {
            for (JsonElement e : o.getAsJsonArray("run")) {
                level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack(), e.getAsString());
            }
        }
        if (o.has("open")) {
            for (JsonElement e : o.getAsJsonArray("open")) {
                String[] p = e.getAsString().split("/");
                t.setOpen(Integer.parseInt(p[0]), p[1], true);
            }
        }
    }
}
