package com.thelasttrain.creatures;

import com.thelasttrain.LastTrain;
import com.thelasttrain.combat.Downed;
import com.thelasttrain.core.CheckpointParticipant;
import com.thelasttrain.core.CrewSize;
import com.thelasttrain.core.event.LastTrainEvent;
import com.thelasttrain.creatures.train.PartStrength;
import com.thelasttrain.creatures.train.TrainField;
import com.thelasttrain.creatures.train.TrainNav;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainManager;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Everything alive in a level: limits, waves still arriving, tags for mission conditions, removal of stragglers, and the state that
 * creatures share, such as routes through the train and turns to attack.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class Population extends SavedData {
    private record FieldKey(Object goal, TrainNav.Body body, TrainField.Traits traits) {}

    private static final class SharedField {
        TrainField field;
        long built = -1000;
    }

    private final ServerLevel level;
    private final Set<Creature> creatures = new HashSet<>();
    private final List<Spawning.Arrival> arrivals = new ArrayList<>();
    /** Living members of each tag. A tag with no members left stays in {@link #seen}. */
    private final Map<String, Set<Entity>> tagged = new HashMap<>();
    private final Set<String> seen = new HashSet<>();
    private final Map<FieldKey, SharedField> fields = new HashMap<>();
    private final Map<Integer, Creature> claims = new HashMap<>();
    private final Map<ServerPlayer, Vec3> settled = new HashMap<>();
    private final Map<ServerPlayer, Integer> stillFor = new HashMap<>();
    /** Until when players who were down a moment ago are left alone. */
    private final Map<ServerPlayer, Long> spared = new HashMap<>();
    private int fieldsThisTick;
    private long lastScream = -100000;
    private int chapter = 1;

    private Population(ServerLevel level) {
        this.level = level;
    }

    public static Population get(ServerLevel any) {
        ServerLevel over = any.getServer().overworld();
        return over.getDataStorage().computeIfAbsent(new Factory<>(() -> new Population(over), (tag, lookup) -> {
            Population p = new Population(over);
            p.read(tag);
            return p;
        }), "lasttrain_creatures");
    }

    private void read(CompoundTag tag) {
        seen.clear();
        chapter = Math.max(1, tag.getInt("chapter"));
        tag.getList("seen", Tag.TAG_STRING).forEach(t -> seen.add(t.getAsString()));
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        ListTag list = new ListTag();
        seen.forEach(s -> list.add(StringTag.valueOf(s)));
        tag.putInt("version", 1);
        tag.putInt("chapter", chapter);
        tag.put("seen", list);
        return tag;
    }

    // ------------------------------------------------------------------ counting

    static Tuning.Values limits() {
        return Tuning.of("population");
    }

    /** How hard creatures are now. */
    Grade grade() {
        return Grade.of(chapter);
    }

    /** Sets how hard creatures are from now on. Happens by itself when a chapter starts. */
    public void setChapter(int chapter) {
        this.chapter = chapter;
        setDirty();
    }

    @SubscribeEvent
    static void onChapter(LastTrainEvent.ChapterStarted event) {
        get(event.level()).setChapter(event.chapter);
    }

    void add(Creature c) {
        creatures.add(c);
    }

    void remove(Creature c) {
        creatures.remove(c);
        claims.values().removeIf(o -> o == c);
    }

    public Collection<Creature> creatures() {
        return List.copyOf(creatures);
    }

    /** Living creatures, bosses not included. */
    public int alive() {
        int n = 0;
        for (Creature c : creatures) {
            n += c.isAlive() ? 1 : 0;
        }
        return n;
    }

    /** How many more may exist before the hard limit. */
    public int room() {
        return Math.max(0, CrewSize.scale(level, limits().count("hard_limit")) - alive());
    }

    /**
     * Creatures that take part in what is happening now: near a player, or of this wave and not far off. Those that only watch, and those
     * left behind somewhere, do not hold up a new wave.
     */
    int engaged(String tag) {
        Set<Entity> own = tagged.getOrDefault(tag, Set.of());
        int n = 0;
        for (Creature c : creatures) {
            if (c.isAlive() && !c.order().is(Order.Kind.WATCH) && !c.order().is(Order.Kind.GLIMPSE) && !c.order().is(Order.Kind.HUNT)) {
                double near = own.contains(c) ? 64 : 40;
                n += nearestPlayer(c.position()) < near ? 1 : 0;
            }
        }
        return n;
    }

    private double nearestPlayer(Vec3 at) {
        double d = Double.MAX_VALUE;
        for (ServerPlayer p : level.players()) {
            d = p.isSpectator() ? d : Math.min(d, p.distanceToSqr(at));
        }
        return Math.sqrt(d);
    }

    /** At the hard limit: gives up the creature that is farthest from everybody, if that is far enough. */
    boolean makeRoom() {
        Creature far = null;
        double most = limits().get("give_up_distance");
        for (Creature c : creatures) {
            double d = nearestPlayer(c.position());
            if (c.isAlive() && d > most) {
                most = d;
                far = c;
            }
        }
        if (far == null) {
            return false;
        }
        far.discard();
        return true;
    }

    /** Living creatures that are after somebody within the radius. The director uses this as the pressure on a player. */
    public int threatNear(Player player, double radius) {
        int n = 0;
        for (Creature c : creatures) {
            n += c.isAlive() && c.prey() != null && c.distanceToSqr(player) < radius * radius ? 1 : 0;
        }
        return n;
    }

    // ------------------------------------------------------------------ tags

    /** Puts any entity under a name that {@link #gone} can be asked about. */
    public void track(Entity entity, String tag) {
        tagged.computeIfAbsent(tag, t -> new HashSet<>()).add(entity);
        see(tag);
    }

    private void see(String tag) {
        if (seen.add(tag)) {
            setDirty();
        }
    }

    void arrive(Spawning.Arrival a) {
        arrivals.add(a);
        see(a.wave.tag());
    }

    /** True once something with this tag has existed and nothing of it is alive or on its way. */
    public boolean gone(String tag) {
        if (!seen.contains(tag) || arrivals.stream().anyMatch(a -> a.wave.tag().equals(tag))) {
            return false;
        }
        Set<Entity> members = tagged.get(tag);
        if (members != null) {
            members.removeIf(e -> e.isRemoved() || e instanceof LivingEntity l && l.isDeadOrDying());
            return members.isEmpty();
        }
        return true;
    }

    /** Gives a Stalker that is already there new orders. False when there is none. */
    boolean provoke(Order order) {
        for (Creature c : creatures) {
            if (c instanceof Stalker && c.isAlive() && !c.order().is(Order.Kind.GLIMPSE)) {
                c.setOrder(order);
                return true;
            }
        }
        return false;
    }

    /** Takes back a wave and its creatures. An empty tag means everything. */
    public void clear(String tag) {
        arrivals.removeIf(a -> tag.isEmpty() || a.wave.tag().equals(tag));
        for (Creature c : creatures()) {
            if (tag.isEmpty() || tagged.getOrDefault(tag, Set.of()).contains(c)) {
                c.discard();
            }
        }
    }

    // ------------------------------------------------------------------ shared state

    /** The way to {@code goal} for one kind of creature, shared and refreshed a few times a second. Null when it must wait its turn. */
    TrainField field(Train train, Object key, TrainNav.Node goal, TrainNav.Body body, TrainField.Traits traits) {
        SharedField s = fields.computeIfAbsent(new FieldKey(key, body, traits), k -> new SharedField());
        long now = level.getGameTime();
        boolean moved = s.field == null || s.field.goal() != goal;
        if (now - s.built >= (moved ? 5 : 20)) {
            if (fieldsThisTick >= limits().count("routes_per_tick")) {
                return s.field;
            }
            fieldsThisTick++;
            if (s.field == null) {
                s.field = new TrainField(TrainNav.get(body), traits, part -> com.thelasttrain.creatures.train.Parts.open(train, part));
            }
            s.field.toward(goal);
            s.built = now;
        }
        return s.field;
    }

    private static int claimKey(TrainNav.Node n) {
        return n.carriage << 20 | (int) Math.round(n.local.y + 1) << 14 | (n.side() + 1) << 12 | (int) Math.round(n.local.z * 2 + 40);
    }

    /** One creature at a time hangs in any one place outside the train. */
    boolean claim(TrainNav.Node n, Creature c) {
        Creature o = claims.get(claimKey(n));
        if (o != null && o != c && o.isAlive() && !o.isRemoved()) {
            return false;
        }
        claims.values().removeIf(x -> x == c);
        claims.put(claimKey(n), c);
        return true;
    }

    boolean claimed(TrainNav.Node n, Creature by) {
        Creature o = claims.get(claimKey(n));
        return o != null && o != by && o.isAlive() && !o.isRemoved();
    }

    void release(Creature c) {
        claims.values().removeIf(x -> x == c);
    }

    /** At most a few creatures strike the same player at once; the others crowd round and wait. */
    boolean mayStrike(ServerPlayer prey, Creature by) {
        if (level.getGameTime() < spared.getOrDefault(prey, 0L)) {
            return false; // just helped up: a chance to get away
        }
        int n = 0;
        for (Creature c : creatures) {
            n += c != by && c.isAlive() && c.striking() == prey ? 1 : 0;
        }
        return n < by.grade().attackers();
    }

    /** Only one infected at a time gives the alarm, and not constantly. */
    boolean mayScream() {
        long now = level.getGameTime();
        if (now - lastScream < limits().ticks("scream_pause_s")) {
            return false;
        }
        lastScream = now;
        return true;
    }

    /** Ticks since the player last moved away from where they stand, measured relative to the train when aboard. */
    int standingFor(ServerPlayer p) {
        return stillFor.getOrDefault(p, 0);
    }

    /** This creature's position among all that hunt the same player on foot: {place, how many}. */
    int[] placeInRing(Creature by, Player prey) {
        int n = 0;
        int place = 0;
        for (Creature c : creatures) {
            if (c.isAlive() && c.prey() == prey && c.distanceToSqr(prey) < 100) {
                n++;
                place += c.getId() < by.getId() ? 1 : 0;
            }
        }
        return new int[] {place, Math.max(1, n)};
    }

    // ------------------------------------------------------------------ ticking

    private void tick() {
        fieldsThisTick = 0;
        for (Creature c : creatures) {
            c.keepHold();
        }
        long now = level.getGameTime();
        if (now % 5 == 0) {
            for (Iterator<Spawning.Arrival> it = arrivals.iterator(); it.hasNext(); ) {
                if (!it.next().tick(level, this)) {
                    it.remove();
                }
            }
            watchPlayers();
        }
        if (now % 20 == 0) {
            cull();
            helpStranded();
            tagged.values().forEach(m -> m.removeIf(Entity::isRemoved));
            fields.values().removeIf(f -> now - f.built > 200);
        }
    }

    private void watchPlayers() {
        settled.keySet().removeIf(p -> p.isRemoved());
        stillFor.keySet().removeIf(p -> p.isRemoved());
        spared.keySet().removeIf(p -> p.isRemoved());
        for (ServerPlayer p : level.players()) {
            if (Downed.isDown(p)) {
                spared.put(p, level.getGameTime() + limits().ticks("spare_after_down_s"));
            }
            Vec3 local = com.thelasttrain.physics.TrainPhysics.localPosition(p);
            Vec3 at = local == null ? p.position() : local;
            Vec3 was = settled.get(p);
            if (was == null || was.distanceToSqr(at) > 2.25) {
                settled.put(p, at);
                stillFor.put(p, 0);
            } else {
                stillFor.merge(p, 5, Integer::sum);
            }
        }
    }

    /** Brings one creature at a time that cannot reach its prey to a place near by from which it can, while nobody is looking. */
    private void helpStranded() {
        Creature lost = null;
        for (Creature c : creatures) {
            if (c.stranded() && lost == null && !seen(c, c.position())) {
                lost = c;
            }
        }
        if (lost == null) {
            return;
        }
        ServerPlayer p = lost.prey();
        Vec3 was = lost.position();
        int ways = 0;
        for (int i = 0; i < 24 && ways < 4; i++) {
            double angle = level.random.nextDouble() * Math.PI * 2;
            double r = 14 + level.random.nextDouble() * 12;
            Vec3 at = Spawning.stand(level, p.position().add(Math.cos(angle) * r, 0.5, Math.sin(angle) * r));
            if (at == null || Math.abs(at.y - p.getY()) > 5 || nearestPlayer(at) < 11 || onTrack(at) || seen(lost, at)) {
                continue;
            }
            ways++;
            lost.setPos(at);
            if (lost.canWalkTo(p)) {
                lost.setPos(was);
                lost.teleportTo(at.x, at.y, at.z);
                lost.restart();
                LastTrain.LOG.info("{} could not get to {} from {}, goes on from {}", lost, p.getScoreboardName(), was, at);
                return;
            }
            lost.setPos(was);
        }
        lost.restart(); // tries again later
    }

    private boolean onTrack(Vec3 at) {
        Train t = TrainManager.get(level).train();
        if (t != null) {
            for (int c = 0; c < t.carriages(); c++) {
                Vec3 l = t.pose(c).toLocal(at);
                if (Math.abs(l.x) < 3 && Math.abs(l.z) < 10) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Whether any player has this place in view. */
    private boolean seen(Creature c, Vec3 at) {
        Vec3 chest = at.add(0, 1.2, 0);
        for (ServerPlayer p : level.players()) {
            if (!p.isSpectator() && p.distanceToSqr(at) < 60 * 60 && Senses.inView(p, chest, 60) && Senses.clear(level, c, p.getEyePosition(), chest)) {
                return true;
            }
        }
        return false;
    }

    /** Removes creatures that no player will meet again: far from everyone, or well behind a moving train. */
    private void cull() {
        Tuning.Values l = limits();
        Train train = TrainManager.get(level).train();
        double far = l.get("forget_distance");
        double behind = l.get("behind_train");
        double watched = l.get("behind_train_watched");
        for (Creature c : creatures()) {
            double d = Double.MAX_VALUE;
            for (ServerPlayer p : level.players()) {
                d = Math.min(d, p.distanceToSqr(c));
            }
            boolean lost = d > far * far;
            if (!lost && train != null && c.trainSpace() == null && train.speed() > 0.05 && d > watched * watched) {
                double rear = train.s() - train.carriages() * 17;
                lost = train.route().nearest(c.position(), rear, 160) < rear - behind;
            }
            if (lost) {
                c.discard();
            }
        }
    }

    @SubscribeEvent
    static void afterLevel(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel sl && sl.dimension() == Level.OVERWORLD) {
            get(sl).tick();
        }
    }

    @SubscribeEvent
    static void onNoise(LastTrainEvent.Noise event) {
        for (Creature c : get(event.level()).creatures()) {
            double r = event.radius * c.tuning().get("hearing");
            if (c.isAlive() && c.position().distanceToSqr(event.at) < r * r) {
                c.hear(event.at, event.radius);
            }
        }
    }

    /** Creatures are not part of a checkpoint: chapters send their waves again. Which tags have been dealt with is. */
    static final class Checkpoint implements CheckpointParticipant {
        @Override
        public String id() {
            return "creatures";
        }

        @Override
        public int version() {
            return 1;
        }

        @Override
        public CompoundTag save(ServerLevel level) {
            return get(level).save(new CompoundTag(), level.registryAccess());
        }

        @Override
        public void load(ServerLevel level, CompoundTag tag, int version) {
            Population p = get(level);
            p.clear("");
            p.tagged.clear();
            p.read(tag);
            p.setDirty();
            PartStrength.reset();
        }
    }
}
