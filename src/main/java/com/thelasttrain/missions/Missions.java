package com.thelasttrain.missions;

import com.google.gson.JsonObject;
import com.thelasttrain.LastTrain;
import com.thelasttrain.combat.Downed;
import com.thelasttrain.core.ActionRegistry;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.core.CheckpointParticipant;
import com.thelasttrain.core.ConditionRegistry;
import com.thelasttrain.core.CrewSize;
import com.thelasttrain.core.MissionContext;
import com.thelasttrain.core.event.LastTrainEvent;
import com.thelasttrain.director.Director;
import com.thelasttrain.missions.engine.Chapter;
import com.thelasttrain.missions.engine.Chapter.Call;
import com.thelasttrain.missions.engine.Chapter.Objective;
import com.thelasttrain.missions.engine.Chapter.Supply;
import com.thelasttrain.missions.engine.MissionHost;
import com.thelasttrain.missions.engine.MissionMachine;
import com.thelasttrain.missions.engine.NeedTracker;
import com.thelasttrain.missions.net.CardPayload;
import com.thelasttrain.missions.net.HintPayload;
import com.thelasttrain.missions.net.ObjectivesPayload;
import com.thelasttrain.narrative.RadioQueue;
import com.thelasttrain.persistence.Checkpoints;
import com.thelasttrain.persistence.PlayerSnapshots;
import com.thelasttrain.persistence.SafeSpots;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainManager;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The adventure on the server: which chapter runs, its {@link MissionMachine}, and everything around it that has to start, stop, save and
 * return together. Other teams read {@link #running}, {@link #chapter} and {@link #step}; commands and events drive the rest.
 */
public final class Missions extends SavedData implements MissionHost {
    public enum Status { IDLE, RUNNING, ENDED }

    private static final String KEY = "lasttrain_missions";
    static final int POLL = 4;
    /** Ticks of darkness around a restore, and when within them the world changes. */
    private static final int BLACKOUT = 90;
    private static final int RESTORE_AT = 24;
    private static final String HOLD = "missions_hold";

    private final ServerLevel level;
    private final SupplyStations supplies;
    private final MissionItems items;
    private final Census census;
    private final RadioQueue radio;

    // Saved
    private Status status = Status.IDLE;
    private boolean paused;
    private int chapter;
    private String savedMachine = "";
    private long seed;
    /** Changes whenever the world jumps to another state. Players and creatures of an older one are recognised by it. */
    private int epoch = 1;
    private final Map<UUID, Integer> settled = new HashMap<>();
    /** What players who were away during a restore still have to get. */
    private final Map<UUID, CompoundTag> pending = new HashMap<>();
    /** What players had with them when they left. */
    private final Map<UUID, CompoundTag> away = new HashMap<>();
    private Stats stats = new Stats();

    // Rebuilt when needed
    @Nullable
    private MissionMachine machine;
    private boolean worldReady;
    private boolean wasPaused;
    private boolean advance;
    private boolean ending;
    @Nullable
    private String checkpointDue;
    private int restoring = -1;
    private long ticks;
    @Nullable
    private ObjectivesPayload shown;
    private final Set<String> complaints = new HashSet<>();
    private Set<String> actions = Set.of();

    private Missions(ServerLevel level) {
        this.level = level;
        supplies = new SupplyStations(level, this);
        items = new MissionItems(level, this);
        census = new Census(level);
        radio = new RadioQueue(p -> PacketDistributor.sendToAllPlayers(p));
    }

    public static Missions get(ServerLevel level) {
        ServerLevel over = level.getServer().overworld();
        return over.getDataStorage().computeIfAbsent(new Factory<>(() -> new Missions(over), (tag, lookup) -> {
            Missions m = new Missions(over);
            m.read(tag);
            return m;
        }), KEY);
    }

    // Questions

    public Status status() {
        return status;
    }

    public boolean running() {
        return status == Status.RUNNING;
    }

    public boolean paused() {
        return paused;
    }

    /** Running, not paused and not going back to a checkpoint. */
    public boolean playing() {
        return status == Status.RUNNING && !paused && restoring < 0;
    }

    /** 1 to 8, or 0 when there is no adventure. */
    public int chapter() {
        return chapter;
    }

    /** Id of the current step, or "". */
    public String step() {
        return machine == null ? "" : machine.step();
    }

    /** Name of the big sequence in progress, or null. */
    @Nullable
    public String sequence() {
        return machine == null ? null : machine.sequence();
    }

    @Nullable
    public MissionMachine machine() {
        return machine;
    }

    @Nullable
    public Train train() {
        return TrainManager.get(level).train();
    }

    public ServerLevel level() {
        return level;
    }

    public SupplyStations supplies() {
        return supplies;
    }

    public MissionItems items() {
        return items;
    }

    public Census census() {
        return census;
    }

    public RadioQueue radio() {
        return radio;
    }

    public Stats stats() {
        return stats;
    }

    /** The same seed gives the same choice of unscripted encounters. */
    public long seed() {
        return seed;
    }

    public void setSeed(long seed) {
        this.seed = seed;
        setDirty();
    }

    int epoch() {
        return epoch;
    }

    public MissionContext context() {
        return new MissionContext(level, chapter, step());
    }

    /** Players taking part. Recording cameras are spectators and are left out. */
    public List<ServerPlayer> players() {
        return context().players();
    }

    public double secondsInChapter() {
        return machine == null ? 0 : machine.time();
    }

    // Beginning and ending

    /** Begins the whole adventure from chapter 1 with new statistics. Returns problems that forbid it; empty when it has begun. */
    public List<String> start() {
        List<String> no = obstacles(1);
        if (no.isEmpty()) {
            seed = level.random.nextLong();
            stats = new Stats();
            Checkpoints.deleteAll(level);
            CrewSize.count(level);
            retake(1);
        }
        return no;
    }

    /** Sets up everything a team would have at the start of a chapter and begins it. */
    public List<String> begin(int number) {
        List<String> no = obstacles(number);
        if (no.isEmpty()) {
            if (status != Status.RUNNING) {
                seed = level.random.nextLong();
                stats = new Stats();
                CrewSize.count(level);
            }
            retake(number);
        }
        return no;
    }

    private List<String> obstacles(int number) {
        List<String> out = new ArrayList<>();
        if (ChapterFiles.get(number) == null || !ChapterFiles.complete()) {
            out.add("The chapter files cannot be used:");
            out.addAll(ChapterFiles.errors());
        }
        return out;
    }

    private void retake(int number) {
        Chapter c = ChapterFiles.get(number);
        stopEverything();
        jump();
        census.clearCreaturesAndItems();
        Checkpoints.clear(level);
        status = Status.RUNNING;
        chapter = number;
        CompoundTag tag = new CompoundTag();
        tag.putString("route", "main");
        tag.putDouble("s", c.retake().s());
        tag.putDouble("speed", c.retake().speed() / 20);
        Train train = TrainManager.get(level).restore(tag);
        // Tells the mechanical module that this train has been set up already; otherwise it would reset it on the first tick.
        train.setValue("fuel", 0.05F);
        c.retake().train().forEach(this::action);
        if (c.retake().speed() > 0) {
            JsonObject lever = new JsonObject();
            lever.addProperty("type", "set_controls");
            lever.addProperty("throttle", 0.9);
            run("train_event", lever);
        }
        supplies.give(SupplyStations.LOCKER, forCrew(c.retake().locker()), false);
        List<ServerPlayer> crew = players();
        for (int i = 0; i < crew.size(); i++) {
            settled.put(crew.get(i).getUUID(), epoch);
            welcome(crew.get(i), i, true);
        }
        int next = 0;
        for (Map.Entry<String, Integer> e : forCrew(c.retake().once()).entrySet()) {
            for (int n = 0; n < e.getValue() && !crew.isEmpty(); n++) {
                hand(crew.get(next++ % crew.size()), e.getKey());
            }
        }
        enter(c);
        LastTrain.LOG.info("Chapter {} set up at s {} for {} player(s)", number, c.retake().s(), crew.size());
    }

    /** Amounts from a chapter file, which are meant for four players, for the crew that plays. */
    Map<String, Integer> forCrew(Map<String, Integer> items) {
        Map<String, Integer> out = new LinkedHashMap<>();
        items.forEach((item, n) -> out.put(item, CrewSize.scale(level, n)));
        return out;
    }

    /** Loads a chapter's crates, consoles and rules, whether the crew rode into it or was put there. */
    private void enter(Chapter c) {
        chapter = c.number();
        machine = new MissionMachine(c, this);
        for (Supply s : c.supplies()) {
            supplies.give(s.at(), forCrew(s.items()), false);
        }
        MissionWorld.rebuild(this);
        worldReady = true;
        Director.get(level).chapterBegins(c.number());
        NeoForge.EVENT_BUS.post(new LastTrainEvent.ChapterStarted(level, c.number()));
        LastTrain.LOG.info("Chapter {} begins", c.number());
        setDirty();
        sync(true);
    }

    /** Back to an untouched world without an adventure. */
    public void reset() {
        stopEverything();
        jump();
        census.clearCreaturesAndItems();
        Checkpoints.clear(level);
        Checkpoints.deleteAll(level);
        CrewSize.clear(level);
        stats = new Stats();
        BlockPos spawn = level.getSharedSpawnPos();
        for (ServerPlayer p : players()) {
            settled.put(p.getUUID(), epoch);
            PlayerSnapshots.clear(p);
            p.teleportTo(level, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, level.getSharedSpawnAngle(), 0);
        }
        setDirty();
        sync(true);
        LastTrain.LOG.info("Adventure reset");
    }

    private void stopEverything() {
        setPaused(false);
        level.getServer().tickRateManager().setFrozen(false);
        wasPaused = false;
        restoring = -1;
        advance = false;
        ending = false;
        checkpointDue = null;
        radio.reset(Set.of());
        census.forgetDespawns();
        MissionWorld.clear();
    }

    /** From now on, creatures, items and players that belong to the state before are out of date. */
    private void jump() {
        int old = epoch;
        while (epoch == old || epoch == 0) {
            epoch = level.random.nextInt();
        }
        pending.clear();
        away.clear();
    }

    /** The last scene is over: statistics, and a checkpoint of the finished adventure. */
    void finish() {
        if (status != Status.RUNNING) {
            return;
        }
        status = Status.ENDED;
        NeoForge.EVENT_BUS.post(new LastTrainEvent.ChapterCompleted(level, chapter));
        MissionWorld.clear();
        supplies.rebuild();
        sync(true);
        Checkpoints.save(level, "cp_finished", chapter);
        setDirty();
        LastTrain.LOG.info("Adventure finished after {} s of play", (int) stats.seconds);
    }

    public void setPaused(boolean on) {
        if (paused != on) {
            paused = on;
            setDirty();
            sync(true);
        }
    }

    // Every tick

    void tick() {
        ticks++;
        if (status == Status.IDLE) {
            return;
        }
        if (!worldReady) {
            reopen();
        }
        if (restoring >= 0) {
            restoreTick();
            return;
        }
        if (status == Status.RUNNING) {
            hold();
        }
        if (!paused && !level.players().isEmpty()) {
            radio.tick();
        }
        if (ticks % 20 == 0) {
            players().forEach(this::settle);
            players().forEach(Missions::feed);
        }
        if (status == Status.RUNNING && !paused && !players().isEmpty()) {
            if (ticks % 20 == 0) {
                census.update();
                everySecond();
            }
            if (ticks % POLL == 0) {
                poll();
            }
        }
        if (ticks % 5 == 0) {
            sync(false);
        }
    }

    /** The world was opened with an adventure in progress. */
    private void reopen() {
        worldReady = true;
        census.update();
        if (status == Status.RUNNING) {
            Chapter c = ChapterFiles.get(chapter);
            if (c == null) {
                LastTrain.LOG.error("Chapter {} cannot be continued, because its file is unusable", chapter);
                status = Status.IDLE;
                return;
            }
            if (machine == null) {
                machine = load(c, savedMachine);
            }
            MissionWorld.rebuild(this);
            LastTrain.LOG.info("Continuing chapter {}, step {}", chapter, step());
        } else {
            supplies.rebuild();
        }
        sync(true);
    }

    private MissionMachine load(Chapter c, String saved) {
        try {
            return MissionMachine.load(c, this, saved);
        } catch (RuntimeException e) {
            LastTrain.LOG.error("The state of chapter {} cannot be read; the chapter begins again where the train is", c.number(), e);
            return new MissionMachine(c, this);
        }
    }

    /** The train waits while the adventure is paused or nobody is there. */
    private void hold() {
        Train t = train();
        if (t != null) {
            if (paused || players().isEmpty()) {
                t.setSpeedCap(HOLD, 0);
            } else {
                t.clearSpeedCap(HOLD);
            }
        }
        if (paused != wasPaused) {
            level.getServer().tickRateManager().setFrozen(paused);
            wasPaused = paused;
        }
    }

    private void poll() {
        Chapter file = ChapterFiles.get(chapter);
        if (machine == null || file == null) {
            return;
        }
        if (file != machine.chapter()) {
            // The file was edited and read again while the chapter runs.
            machine = load(file, machine.save());
            MissionWorld.rebuild(this);
        }
        String before = machine.step();
        machine.poll(POLL / 20.0);
        if (!machine.step().equals(before)) {
            LastTrain.LOG.info("Chapter {}: step {}", chapter, machine.step());
        }
        setDirty();
        if (ending) {
            ending = false;
            finish();
            return;
        }
        if (advance) {
            advance = false;
            NeoForge.EVENT_BUS.post(new LastTrainEvent.ChapterCompleted(level, chapter));
            Chapter next = ChapterFiles.get(chapter + 1);
            if (next == null || !reachable(next)) {
                finish();
            } else {
                enter(next);
            }
        }
        if (checkpointDue != null) {
            String id = checkpointDue;
            checkpointDue = null;
            Checkpoints.save(level, id, chapter);
        }
    }

    /** False when the map ends before the places where the train has to stop in this chapter. Then the adventure ends one chapter earlier. */
    private static boolean reachable(Chapter c) {
        return c.onLoad().stream().filter(x -> x.id().equals("hold_train")).allMatch(x -> Anchors.exists(x.params().get("anchor").getAsString()));
    }

    private void everySecond() {
        stats.seconds++;
        stats.chapterSeconds.merge(chapter, 1.0, Double::sum);
        items.update(machine);
        census.runDespawns();
        Director.get(level).tick(this);
        if (ticks % 200 == 0) {
            supplies.rebuild();
        }
    }

    /** Hunger plays no part in this story. */
    private static void feed(ServerPlayer p) {
        p.getFoodData().setFoodLevel(20);
        p.getFoodData().setSaturation(5);
        p.getFoodData().setExhaustion(0);
    }

    // Players

    /** Gives a player who has just arrived, or was away during a restore, what belongs to them now. */
    private void settle(ServerPlayer p) {
        if (settled.getOrDefault(p.getUUID(), 0) == epoch || !p.isAlive() || status == Status.IDLE) {
            return;
        }
        settled.put(p.getUUID(), epoch);
        CompoundTag record = pending.remove(p.getUUID());
        if (record != null) {
            PlayerSnapshots.apply(p, record);
        } else {
            welcome(p, players().indexOf(p), false);
        }
        setDirty();
    }

    /** @param retake whether everybody is placed now; otherwise a single player joins a crew that is already on its way */
    private void welcome(ServerPlayer p, int index, boolean retake) {
        PlayerSnapshots.clear(p);
        if (p.gameMode.getGameModeForPlayer() == GameType.SURVIVAL) {
            p.setGameMode(GameType.ADVENTURE);
        }
        Chapter c = ChapterFiles.get(chapter);
        if (c == null) {
            return;
        }
        c.retake().each().forEach((item, n) -> {
            for (int i = 0; i < n; i++) {
                hand(p, item);
            }
        });
        Train t = train();
        boolean atStart = c.retake().spawn() != null && (retake || t == null || t.s() < c.retake().s() + 1);
        if (atStart && built(c.retake().spawn())) {
            Anchors.Anchor a = Anchors.get(c.retake().spawn());
            Vec3 at = standingRoom(a, index);
            p.teleportTo(level, at.x, at.y, at.z, a.yaw(), 0);
        } else if (t != null) {
            SafeSpots.board(p, t);
        }
        stats.of(p);
    }

    /** A free place around an anchor, a different one for each player. */
    private Vec3 standingRoom(Anchors.Anchor a, int index) {
        double[][] around = {{0, 0}, {1.5, 0}, {-1.5, 0}, {0, 1.5}, {0, -1.5}, {1.5, 1.5}, {-1.5, -1.5}, {2.5, 0}, {0, 2.5}, {-2.5, 0}, {0, -2.5}};
        List<Vec3> free = new ArrayList<>();
        for (double[] d : around) {
            for (double dy : new double[] {0, 1, -1}) {
                Vec3 at = a.pos().add(d[0], dy, d[1]);
                AABB body = new AABB(at.x - 0.3, at.y + 0.01, at.z - 0.3, at.x + 0.3, at.y + 1.8, at.z + 0.3);
                if (level.noCollision(body) && !level.noCollision(body.move(0, -0.6, 0))) {
                    free.add(at);
                    break;
                }
            }
        }
        return free.isEmpty() ? a.pos() : free.get(index % free.size());
    }

    private static void hand(ServerPlayer p, String name) {
        var item = SupplyStations.item(name);
        if (item == null) {
            return;
        }
        ItemStack s = new ItemStack(item);
        EquipmentSlot slot = p.getEquipmentSlotForItem(s);
        if (slot.isArmor() && p.getItemBySlot(slot).isEmpty()) {
            p.setItemSlot(slot, s);
        } else if (!p.getInventory().add(s)) {
            p.drop(s, false);
        }
    }

    void joined(ServerPlayer p) {
        away.remove(p.getUUID());
        PacketDistributor.sendToPlayer(p, payload());
        if (status == Status.ENDED) {
            PacketDistributor.sendToPlayer(p, stats.payload(level, train()));
        }
    }

    void left(ServerPlayer p) {
        if (status != Status.IDLE && !p.isSpectator() && settled.getOrDefault(p.getUUID(), 0) == epoch) {
            away.put(p.getUUID(), PlayerSnapshots.capture(p));
            items.someoneLeft();
            setDirty();
        }
    }

    /** For checkpoints: what everybody who is not here has, or is about to get. */
    public CompoundTag awayPlayers() {
        CompoundTag out = new CompoundTag();
        away.forEach((id, tag) -> out.put(id.toString(), tag.copy()));
        pending.forEach((id, tag) -> out.put(id.toString(), tag.copy()));
        return out;
    }

    /** From a checkpoint: everybody who is here gets theirs at once, the others when they return. */
    public void handOut(Map<UUID, CompoundTag> records) {
        pending.putAll(records);
        players().forEach(this::settle);
    }

    /** Puts a player who was left behind back on the train. */
    public void bringBack(ServerPlayer p) {
        Train t = train();
        if (t != null) {
            PacketDistributor.sendToPlayer(p, new CardPayload(CardPayload.Kind.BLACKOUT, chapter, Component.empty(), Component.empty(), 30));
            SafeSpots.board(p, t);
            PacketDistributor.sendToPlayer(p, new HintPayload(Component.translatable("hint.lasttrain.brought_back"), 80));
            radio.play("any_straggler", true);
            LastTrain.LOG.info("{} was left behind and is back on the train", p.getScoreboardName());
        }
    }

    // Checkpoints

    /** Saved when the current poll is over, so that no half finished step is written. */
    void requestCheckpoint(String id) {
        checkpointDue = id;
    }

    /** Everybody is down: darkness, then back to the latest checkpoint. */
    public void wipe() {
        if (status == Status.RUNNING && restoring < 0) {
            restoring = 0;
            PacketDistributor.sendToAllPlayers(new CardPayload(CardPayload.Kind.BLACKOUT, chapter, Component.translatable("card.lasttrain.wipe.title"),
                Component.translatable("card.lasttrain.wipe.subtitle"), BLACKOUT));
        }
    }

    private void restoreTick() {
        restoring++;
        if (restoring == RESTORE_AT) {
            if (!restore(Checkpoints.LATEST).restored()) {
                LastTrain.LOG.warn("There is no usable checkpoint; chapter {} begins again", chapter);
                stats.restores++;
                retake(chapter);
            }
            radio.play("any_restore", true);
        } else if (restoring >= BLACKOUT) {
            restoring = -1;
        }
    }

    /** Goes back to a checkpoint at once. */
    public Checkpoints.Result restore(String id) {
        int dark = restoring;
        CompoundTag saved = Checkpoints.read(level, id);
        if (saved == null) {
            return new Checkpoints.Result(false, id, 0, List.of());
        }
        Stats kept = stats;
        stopEverything();
        jump();
        census.clearCreaturesAndItems();
        Checkpoints.Result r = Checkpoints.restore(level, saved);
        restoring = dark;
        stats = kept;
        stats.restores++;
        Director.get(level).restored();
        census.update();
        worldReady = true;
        if (status == Status.RUNNING) {
            MissionWorld.rebuild(this);
        } else {
            supplies.rebuild();
        }
        setDirty();
        sync(true);
        return r;
    }

    /** After a crash the pieces of the world may be of different age. The newest checkpoint brings them back together. */
    public void recoverFromCrash() {
        if (Checkpoints.exists(level)) {
            Checkpoints.Result r = restore(Checkpoints.LATEST);
            LastTrain.LOG.warn(r.restored() ? "Went back to checkpoint {}" : "Checkpoint {} could not be restored", r.id());
        } else if (status == Status.RUNNING) {
            LastTrain.LOG.warn("No checkpoint had been taken; chapter {} begins again", chapter);
            retake(chapter);
        }
    }

    // What the mission machine asks for

    @Override
    public void action(Call call) {
        JsonObject p = call.params();
        if (call.id().equals("spawn_wave")) {
            p = Director.get(level).scaled(this, p);
            census.sent(p);
        }
        run(call.id(), p);
    }

    /** Carries out an action by name. Whatever goes wrong in it is logged once and stops nothing. */
    public boolean run(String id, JsonObject params) {
        if (!actions.contains(id)) {
            actions = ActionRegistry.ids();
            if (!actions.contains(id)) {
                return false; // listed at start-up by ChapterFiles
            }
        }
        try {
            ActionRegistry.run(id, context(), params);
            return true;
        } catch (RuntimeException e) {
            complain("action " + id, params, e);
            return false;
        }
    }

    @Override
    public boolean condition(String id, JsonObject params) {
        try {
            return ConditionRegistry.test(id, context(), params);
        } catch (RuntimeException e) {
            complain("condition " + id, params, e);
            return false;
        }
    }

    /** Actions and conditions that have failed since the server started. */
    public Set<String> failures() {
        return Set.copyOf(complaints);
    }

    private void complain(String what, JsonObject params, RuntimeException e) {
        if (complaints.add(what + params)) {
            LastTrain.LOG.error("Chapter {}, step {}: {} failed with {}", chapter, step(), what, params, e);
        }
    }

    @Override
    public float trainValue(String key) {
        Train t = train();
        return t == null ? 0 : t.value(key);
    }

    @Override
    public int playersNear(String anchor, double radius) {
        if (!Anchors.exists(anchor)) {
            return 0;
        }
        Anchors.Anchor a = Anchors.get(anchor);
        return (int) players().stream().filter(p -> !Downed.isDown(p)).filter(p -> a.pos().distanceTo(p.position()) <= radius).count();
    }

    /** For tests in worlds without the map: every place counts as built. */
    static boolean assumeBuilt;

    @Override
    public boolean placed(String anchor) {
        return assumeBuilt || SupplyStations.isPart(anchor) || Anchors.exists(anchor);
    }

    @Override
    public boolean built(String anchor) {
        if (assumeBuilt || SupplyStations.isPart(anchor)) {
            return true;
        }
        if (!Anchors.exists(anchor)) {
            return false;
        }
        BlockPos at = BlockPos.containing(Anchors.get(anchor).pos());
        if (!level.isLoaded(at)) {
            return true; // not known yet
        }
        for (BlockPos feet : BlockPos.betweenClosed(at.offset(-1, -2, -1), at.offset(1, 1, 1))) {
            if (free(feet) && free(feet.above()) && !free(feet.below())) {
                return true;
            }
        }
        return false;
    }

    private boolean free(BlockPos at) {
        var shape = level.getBlockState(at).getCollisionShape(level, at);
        return shape.isEmpty() || shape.max(net.minecraft.core.Direction.Axis.Y) <= 0.5;
    }

    @Override
    public boolean provide(Chapter.Need need, int count) {
        int missing = count - items.carried(need.item()) - supplies.count(SupplyStations.LOCKER, need.item());
        if (missing > 0) {
            LastTrain.LOG.warn("Chapter {}, step {}: the crew cannot get {} {}, it is put into the train", chapter, step(), missing, need.item());
            items.supply(SupplyStations.LOCKER, Map.of(need.item(), missing));
        }
        return missing > 0;
    }

    @Override
    public void solved(String anchor) {
        LastTrain.LOG.warn("Chapter {}, step {}: {} is out of reach or the crew is stuck, its work is done without them", chapter, step(), anchor);
        hint(Component.translatable("hint.lasttrain.solved"), 120);
    }

    @Override
    public void objectiveStarted(String objective) {
        NeoForge.EVENT_BUS.post(new LastTrainEvent.ObjectiveStarted(level, objective));
    }

    @Override
    public void objectiveCompleted(String objective) {
        LastTrain.LOG.info("Chapter {}: objective {} done", chapter, objective);
        NeoForge.EVENT_BUS.post(new LastTrainEvent.ObjectiveCompleted(level, objective));
    }

    @Override
    public void choiceMade(String choice, String option) {
        LastTrain.LOG.info("Chapter {}: choice {} = {}", chapter, choice, option);
        stats.decided(chapter, choice, option);
    }

    @Override
    public void sequenceChanged(@Nullable String from, @Nullable String to) {
        LastTrain.LOG.info("Chapter {}: sequence {} -> {}", chapter, from, to);
    }

    @Override
    public void chapterFinished() {
        advance = true;
    }

    void finishSoon() {
        ending = true;
    }

    /** Why a crate of this chapter stays shut, or null when it opens. */
    @Nullable
    Component lockedReason(String at) {
        if (machine == null) {
            return null;
        }
        return machine.chapter().supplies().stream().filter(s -> s.at().equals(at) && s.open() != null && !machine.test(s.open())).findFirst()
            .map(s -> (Component) Component.translatable(s.refusal())).orElse(null);
    }

    void touched(String at) {
        if (machine != null) {
            machine.touch(at);
        }
    }

    // The HUD

    private void sync(boolean always) {
        ObjectivesPayload now = payload();
        if (always || !now.equals(shown)) {
            shown = now;
            PacketDistributor.sendToAllPlayers(now);
            if (status == Status.ENDED) {
                // After the objectives, because clients put the statistics away when no adventure is running.
                PacketDistributor.sendToAllPlayers(stats.payload(level, train()));
            }
        }
    }

    private ObjectivesPayload payload() {
        if (status != Status.RUNNING || machine == null) {
            return ObjectivesPayload.NONE;
        }
        List<ObjectivesPayload.Entry> entries = new ArrayList<>();
        for (Objective o : machine.shown()) {
            boolean done = machine.isDone(o.id());
            int goal = o.progress() == null ? 0 : o.progress().goal();
            entries.add(new ObjectivesPayload.Entry(o.id(), Component.translatable(o.text()), done, o.optional(), machine.progress(o), goal,
                done ? List.of() : markers(o)));
        }
        return new ObjectivesPayload(true, paused, chapter, Component.translatable(machine.chapter().title()), entries);
    }

    /** Where the objective takes the crew, and the crate with what it needs while nobody carries that. */
    private List<String> markers(Objective o) {
        Set<String> out = new LinkedHashSet<>();
        for (Chapter.Need n : o.needs()) {
            if (NeedTracker.active(machine, o, n) && items.carried(n.item()) < NeedTracker.wanted(machine, o, n)) {
                out.add(supplies.reachable(n.source()) ? n.source() : SupplyStations.LOCKER);
            }
        }
        out.addAll(o.markers());
        return out.stream().filter(m -> SupplyStations.isPart(m) || Anchors.exists(m)).toList();
    }

    /** Hints and cards go to everybody, cameras included. */
    public void hint(Component text, int ticks) {
        PacketDistributor.sendToAllPlayers(new HintPayload(text, ticks));
    }

    // Saving

    /** The part that goes back with a checkpoint. Statistics, and who has been settled, stay as they are. */
    private CompoundTag story() {
        CompoundTag tag = new CompoundTag();
        tag.putString("status", status.name());
        tag.putInt("chapter", chapter);
        tag.putLong("seed", seed);
        tag.putString("machine", machine == null ? savedMachine : machine.save());
        ListTag heard = new ListTag();
        radio.heard().forEach(h -> heard.add(StringTag.valueOf(h)));
        tag.put("heard", heard);
        tag.put("creatures", census.save());
        return tag;
    }

    private void readStory(CompoundTag tag) {
        status = tag.contains("status") ? Status.valueOf(tag.getString("status")) : Status.IDLE;
        chapter = tag.getInt("chapter");
        seed = tag.contains("seed") ? tag.getLong("seed") : seed;
        savedMachine = tag.getString("machine");
        machine = null;
        Chapter c = ChapterFiles.get(chapter);
        if (status == Status.RUNNING && c != null) {
            machine = load(c, savedMachine);
        }
        Set<String> heard = new HashSet<>();
        tag.getList("heard", Tag.TAG_STRING).forEach(t -> heard.add(t.getAsString()));
        radio.reset(heard);
        census.load(tag.getCompound("creatures"));
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        tag.putInt("version", 1);
        tag.put("story", story());
        tag.put("supplies", supplies.save());
        tag.put("director", Director.get(level).save());
        tag.putBoolean("paused", paused);
        tag.putInt("epoch", epoch);
        CompoundTag who = new CompoundTag();
        settled.forEach((id, e) -> who.putInt(id.toString(), e));
        tag.put("settled", who);
        CompoundTag waiting = new CompoundTag();
        pending.forEach((id, t) -> waiting.put(id.toString(), t));
        tag.put("pending", waiting);
        CompoundTag gone = new CompoundTag();
        away.forEach((id, t) -> gone.put(id.toString(), t));
        tag.put("away", gone);
        tag.putString("stats", stats.save());
        return tag;
    }

    private void read(CompoundTag tag) {
        readStory(tag.getCompound("story"));
        supplies.load(tag.getCompound("supplies"));
        Director.get(level).reopen(tag.getCompound("director"));
        paused = tag.getBoolean("paused");
        epoch = tag.contains("epoch") ? tag.getInt("epoch") : 1;
        CompoundTag who = tag.getCompound("settled");
        who.getAllKeys().forEach(k -> settled.put(UUID.fromString(k), who.getInt(k)));
        CompoundTag waiting = tag.getCompound("pending");
        waiting.getAllKeys().forEach(k -> pending.put(UUID.fromString(k), waiting.getCompound(k)));
        CompoundTag gone = tag.getCompound("away");
        gone.getAllKeys().forEach(k -> away.put(UUID.fromString(k), gone.getCompound(k)));
        stats = Stats.load(tag.getString("stats"));
    }

    @Override
    public boolean isDirty() {
        return status != Status.IDLE || super.isDirty();
    }

    static final class Checkpoint implements CheckpointParticipant {
        @Override
        public String id() {
            return "missions";
        }

        @Override
        public int version() {
            return 1;
        }

        @Override
        public CompoundTag save(ServerLevel level) {
            return Missions.get(level).story();
        }

        @Override
        public void load(ServerLevel level, CompoundTag tag, int version) {
            Missions m = Missions.get(level);
            m.readStory(tag);
            m.setDirty();
        }
    }
}
