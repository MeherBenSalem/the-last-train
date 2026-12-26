package com.thelasttrain.environment;

import com.google.gson.JsonObject;
import com.thelasttrain.LastTrain;
import com.thelasttrain.core.CheckpointParticipant;
import com.thelasttrain.core.MissionContext;
import com.thelasttrain.environment.Look.Key;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainManager;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Server owner of weather overrides, scenery switches and collapses of one adventure world. */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class Environment extends SavedData {
    private static final String KEY = "lasttrain_environment";
    static final String MAIN_ROUTE = "main";

    private final EnvironmentState state = new EnvironmentState();
    final Collapses collapses = new Collapses(this);
    private boolean unsent = true;

    Environment() {}

    public static Environment get(ServerLevel level) {
        ServerLevel over = level.getServer().overworld();
        return over.getDataStorage().computeIfAbsent(new Factory<>(Environment::new, (tag, lookup) -> {
            Environment e = new Environment();
            e.read(tag, over.getGameTime());
            return e;
        }), KEY);
    }

    public EnvironmentState state() {
        return state;
    }

    void changed() {
        unsent = true;
        setDirty();
    }

    // ------------------------------------------------------------------ mission actions

    /**
     * {@code set_weather}: any of {@code time}, {@code weather}, {@code fog_rgb}, {@code near}, {@code far} and the other names in
     * atmosphere.json, reached after {@code seconds} (8). It applies until the train leaves the atmosphere zone it is in, or with
     * {@code hold} until replaced. {@code weather} "auto" returns to the plan.
     */
    static void setWeather(MissionContext context, JsonObject p) {
        String name = p.has("weather") ? p.get("weather").getAsString() : "";
        Look look = Look.empty();
        if (!name.isEmpty() && !name.equals("auto")) {
            Look named = Atmosphere.weather(name);
            if (named == null) {
                LastTrain.LOG.error("set_weather: unknown weather '{}', known are {}", name, Atmosphere.weathers());
            } else {
                look = named;
            }
        }
        look.read(p);
        if (p.has("fog_rgb")) {
            look.setColour(Key.FOG_R, Look.parseColour(p.get("fog_rgb").getAsString()));
        }
        Train train = context.train();
        boolean hold = p.has("hold") && p.get("hold").getAsBoolean();
        String zone = hold || train == null ? "" : Atmosphere.zoneAt(train.s());
        float seconds = p.has("seconds") ? p.get("seconds").getAsFloat() : 8;
        get(context.level()).setLook(context.level(), look, zone, Math.round(seconds * 20));
    }

    void setLook(ServerLevel level, Look look, String zone, int ticks) {
        state.active = true;
        state.change(look, zone, level.getGameTime(), ticks);
        changed();
    }

    /** {@code fx.scenery}: switches a group of lamps, searchlights, beacons, fires or machines. */
    static void setScenery(MissionContext context, JsonObject p) {
        get(context.level()).setScenery(p.get("group").getAsString(), !p.has("on") || p.get("on").getAsBoolean());
    }

    public void setScenery(String group, boolean on) {
        state.scenery.put(group, on);
        changed();
    }

    // ------------------------------------------------------------------ ticking

    private void tick(ServerLevel level) {
        Train train = TrainManager.get(level).train();
        boolean adventure = train != null && train.route().id().equals(MAIN_ROUTE);
        if (adventure && !state.active) {
            state.active = true;
            changed();
        }
        if (!state.active) {
            return;
        }
        long now = level.getGameTime();
        if (adventure && !state.zone.isEmpty() && !Atmosphere.zoneAt(train.s()).equals(state.zone)) {
            state.change(Look.empty(), "", now, 160);
            changed();
        }
        if (now % 20 == 0) {
            GameRules rules = level.getGameRules();
            if (rules.getBoolean(GameRules.RULE_DAYLIGHT) || rules.getBoolean(GameRules.RULE_WEATHER_CYCLE)) {
                rules.getRule(GameRules.RULE_DAYLIGHT).set(false, level.getServer());
                rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, level.getServer());
                level.setWeatherParameters(6000, 0, false, false);
            }
            if (adventure) {
                level.setDayTime((long) state.look(train.s(), now, 0).get(Key.TIME));
            }
        }
        collapses.tick(level, adventure ? train : null);
        if (unsent) {
            unsent = false;
            PacketDistributor.sendToPlayersInDimension(level, new EnvironmentPayload(state.save(now)));
        }
    }

    @SubscribeEvent
    static void levelTick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel sl && sl.dimension() == Level.OVERWORLD) {
            get(sl).tick(sl);
        }
    }

    @SubscribeEvent
    static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            ServerLevel over = p.server.overworld();
            PacketDistributor.sendToPlayer(p, new EnvironmentPayload(get(over).state.save(over.getGameTime())));
        }
    }

    // ------------------------------------------------------------------ saving

    private void read(CompoundTag tag, long now) {
        state.load(tag.getCompound("state"), now);
        collapses.read(tag.getCompound("collapses"));
    }

    private CompoundTag write(CompoundTag tag, long now) {
        tag.put("state", state.save(now));
        tag.put("collapses", collapses.write());
        return tag;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        // World saves only need the age of a transition; a finished one is what players see after a restart.
        return write(tag, state.changedAt + state.duration);
    }

    /** Checkpoints. Registered once as a stand-in that finds the level's own instance. */
    static final CheckpointParticipant CHECKPOINT = new CheckpointParticipant() {
        @Override
        public String id() {
            return "environment";
        }

        @Override
        public int version() {
            return 1;
        }

        @Override
        public CompoundTag save(ServerLevel level) {
            return get(level).write(new CompoundTag(), level.getGameTime());
        }

        @Override
        public void load(ServerLevel level, CompoundTag tag, int version) {
            get(level).restore(level, tag);
        }
    };

    /** Returns to the saved state; an empty tag is a new adventure. Stops running collapses and puts fallen structures back. */
    private void restore(ServerLevel level, CompoundTag tag) {
        boolean active = state.active;
        state.load(tag.getCompound("state"), level.getGameTime());
        state.active |= active;
        collapses.restore(level, tag.getCompound("collapses"));
        changed();
    }
}
