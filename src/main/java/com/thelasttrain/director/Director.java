package com.thelasttrain.director;

import com.google.gson.JsonObject;
import com.thelasttrain.LastTrain;
import com.thelasttrain.combat.Downed;
import com.thelasttrain.configuration.ServerSettings;
import com.thelasttrain.core.CheckpointParticipant;
import com.thelasttrain.director.DirectorFile.Basic;
import com.thelasttrain.director.DirectorFile.Encounter;
import com.thelasttrain.director.DirectorFile.Tuning;
import com.thelasttrain.missions.Missions;
import com.thelasttrain.missions.SupplyStations;
import com.thelasttrain.missions.engine.Chapter.Call;
import com.thelasttrain.missions.engine.MissionMachine;
import com.thelasttrain.persistence.PlayerSnapshots;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.Train;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;

/**
 * Watches the crew once a second and keeps the adventure going: it scales the waves of the chapters, fills quiet stretches with small
 * unscripted encounters, leaves room to recover, refills supplies when nothing is left, and fetches whoever was left behind. Milestones are
 * never its business; those follow the chapter files. The same seed always picks the same encounters.
 */
public final class Director {
    private static final List<String> AMMO = List.of("ammo_pistol", "ammo_shotgun", "ammo_rifle");
    private static final double NEAR = 45;
    private static Director instance;

    private final ServerLevel level;
    private Pacing pacing = new Pacing();
    private Pacing.Crew crew = new Pacing.Crew(1, 0, 1, 1, 1, 0, false, 0);
    private boolean enabled = true;
    private int restores;
    private final Set<String> done = new HashSet<>();
    private int fights;
    private int moods;
    private double sinceMood;
    private double separation;
    private final Map<UUID, Double> behind = new HashMap<>();
    private final Map<Integer, Double> lacking = new HashMap<>();
    /** Players who have just joined, with the seconds until their place is checked. */
    private final Map<UUID, Integer> arriving = new HashMap<>();

    private Director(ServerLevel level) {
        this.level = level;
    }

    public static Director get(ServerLevel level) {
        ServerLevel over = level.getServer().overworld();
        if (instance == null || instance.level != over) {
            instance = new Director(over);
        }
        return instance;
    }

    /** For code that spawns anything on its own: true while the crew has had its rest and no big sequence is running. */
    public static boolean mayStartEncounter(ServerLevel level) {
        Director d = get(level);
        return d.enabled && Missions.get(level).playing() && d.pacing.mayFight(d.crew, DirectorFile.tuning().calmSeconds());
    }

    public Pacing pacing() {
        return pacing;
    }

    /** Switches unscripted encounters off for a planned shot. Waves, supplies and stragglers are still looked after. */
    public void setEnabled(boolean on) {
        enabled = on;
    }

    public boolean enabled() {
        return enabled;
    }

    // The chapters' waves

    /** A chapter wave with its count adapted to the crew. */
    public JsonObject scaled(Missions missions, JsonObject wave) {
        crew = look(missions);
        int count = wave.has("count") ? wave.get("count").getAsInt() : 1;
        double scale = pacing.waveScale(crew) * ServerSettings.directorIntensity() * ServerSettings.difficulty().count;
        JsonObject out = wave.deepCopy();
        // Glimpses and watchers are pictures, not fights.
        String behaviour = wave.has("behaviour") ? wave.get("behaviour").getAsString() : "";
        if (!behaviour.equals("glimpse") && !behaviour.equals("watch") && count > 1) {
            out.addProperty("count", Math.max(1, (int) Math.round(count * scale)));
        }
        return out;
    }

    // Every second

    private Pacing.Crew look(Missions m) {
        List<ServerPlayer> players = m.players();
        Train t = m.train();
        double health = players.stream().mapToDouble(p -> Downed.isDown(p) ? 0 : p.getHealth() / p.getMaxHealth()).average().orElse(1);
        int down = (int) players.stream().filter(Downed::isDown).count();
        double hull = 1;
        if (t != null) {
            hull = 0;
            for (int c = 0; c < t.carriages(); c++) {
                hull += t.value(c + "/hull", 1) / t.carriages();
            }
        }
        int ammo = AMMO.stream().mapToInt(a -> m.items().carried(a) + m.supplies().count(a)).sum();
        int near = 0;
        for (Mob mob : m.census().hostiles()) {
            boolean close = mob.isAlive() && (players.stream().anyMatch(p -> p.distanceToSqr(mob) < NEAR * NEAR)
                || t != null && PlayerSnapshots.distance(t, mob) < NEAR);
            near += close ? 1 : 0;
        }
        separation = 0;
        for (ServerPlayer a : players) {
            for (ServerPlayer b : players) {
                separation = Math.max(separation, a.distanceTo(b));
            }
        }
        return new Pacing.Crew(players.size(), down, health, hull, ammo / (double) Math.max(1, players.size()), near, m.sequence() != null, restores);
    }

    public void tick(Missions m) {
        crew = look(m);
        pacing.update(1, crew, ServerSettings.recoverySeconds());
        fetchStragglers(m);
        if (ServerSettings.emergencySupplies()) {
            checkBasics(m);
        }
        sinceMood++;
        if (enabled && ServerSettings.directorIntensity() > 0) {
            surprise(m);
        }
    }

    private void fetchStragglers(Missions m) {
        Train t = m.train();
        if (t == null) {
            return;
        }
        Tuning k = DirectorFile.tuning();
        boolean moving = t.speedMetresPerSecond() > 0.5;
        for (ServerPlayer p : m.players()) {
            boolean aboard = TrainPhysics.ride(p).carriage >= 0;
            double far = PlayerSnapshots.distance(t, p);
            Integer wait = arriving.computeIfPresent(p.getUUID(), (id, n) -> n - 1);
            if (wait != null && wait <= 0) {
                arriving.remove(p.getUUID());
                if (!aboard && far > 60) {
                    m.bringBack(p);
                    continue;
                }
            }
            if (!ServerSettings.stragglerRecovery() || aboard || far < (moving ? k.stragglerDistance() : k.strandedDistance())) {
                behind.remove(p.getUUID());
            } else if (behind.merge(p.getUUID(), 1.0, Double::sum) >= k.stragglerSeconds()) {
                behind.remove(p.getUUID());
                m.bringBack(p);
            }
        }
    }

    public void joined(ServerPlayer p) {
        arriving.put(p.getUUID(), 3);
    }

    /** Ammunition and bandages: missing altogether for long enough while they are needed, they turn up in the locker. */
    private void checkBasics(Missions m) {
        List<Basic> basics = DirectorFile.basics();
        for (int i = 0; i < basics.size(); i++) {
            Basic b = basics.get(i);
            boolean needed = b.whenHurt() ? crew.health() < 0.5 : crew.hostiles() > 0 || crew.sequence();
            boolean none = b.any().stream().allMatch(item -> m.items().available(item) == 0);
            if (!needed && none) {
                continue; // the clock stands still
            }
            if (!none) {
                lacking.remove(i);
            } else if (lacking.merge(i, 1.0, Double::sum) >= ServerSettings.emergencySupplySeconds()) {
                lacking.remove(i);
                m.items().supply(SupplyStations.LOCKER, b.give());
                m.radio().play("any_resupply", true);
            }
        }
    }

    // Unscripted encounters

    /** This chapter's encounters in the order this seed gives them. */
    private List<Encounter> deck(Missions m) {
        List<Encounter> all = new ArrayList<>(DirectorFile.encounters().stream().filter(e -> e.chapter() == m.chapter()).toList());
        Random r = new Random(m.seed() * 31 + m.chapter());
        Map<String, Double> order = new HashMap<>();
        all.forEach(e -> order.put(e.id(), Math.pow(r.nextDouble(), 1 / Math.max(0.01, e.weight()))));
        all.sort(Comparator.comparingDouble((Encounter e) -> -order.get(e.id())));
        return all;
    }

    private void surprise(Missions m) {
        Train t = m.train();
        MissionMachine machine = m.machine();
        Tuning k = DirectorFile.tuning();
        if (t == null || machine == null || machine.time() < 20) {
            return;
        }
        for (Encounter e : deck(m)) {
            if (done.contains(e.id()) || t.s() < e.from() || t.s() > e.to()) {
                continue;
            }
            boolean now = e.fight() ? fights < k.fightsPerChapter() && pacing.mayFight(crew, k.calmSeconds())
                : moods < k.moodsPerChapter() && sinceMood >= k.moodGapSeconds() && pacing.mayUnsettle(crew);
            if (now) {
                play(m, machine, e);
                return;
            }
        }
    }

    private void play(Missions m, MissionMachine machine, Encounter e) {
        done.add(e.id());
        if (e.fight()) {
            fights++;
        } else {
            moods++;
        }
        sinceMood = 0;
        LastTrain.LOG.info("Director: {}", e.id());
        for (Call c : e.run()) {
            machine.perform(c);
        }
    }

    /** Plays an encounter now, whatever the pace. For filming. */
    public boolean force(Missions m, String id) {
        Encounter e = DirectorFile.encounters().stream().filter(x -> x.id().equals(id)).findFirst().orElse(null);
        if (e == null || m.machine() == null) {
            return false;
        }
        play(m, m.machine(), e);
        return true;
    }

    public static List<String> encounterIds() {
        return DirectorFile.encounters().stream().map(Encounter::id).toList();
    }

    // Chapters and checkpoints

    public void chapterBegins(int chapter) {
        done.clear();
        fights = 0;
        moods = 0;
        restores = 0;
        sinceMood = 0;
        behind.clear();
        lacking.clear();
        JsonObject strays = new JsonObject();
        strays.addProperty("tag", "stray");
        Missions.get(level).run("despawn", strays);
    }

    /** The crew failed here: the same waves come back smaller. */
    public void restored() {
        restores++;
        behind.clear();
        lacking.clear();
        arriving.clear();
    }

    /** What the director sees, for the status command. */
    public List<String> report() {
        return List.of(
            String.format(Locale.ROOT, "%s for %.0f s, intensity %.2f, waves at %.0f%%", pacing.phase().name().toLowerCase(Locale.ROOT),
                pacing.secondsInPhase(), pacing.intensity(), pacing.waveScale(crew) * ServerSettings.directorIntensity() * ServerSettings.difficulty().count * 100),
            String.format(Locale.ROOT, "%d player(s), %d down, health %.0f%%, train %.0f%%, %.1f ammunition packs each, %d creature(s) near, %.0f blocks apart",
                crew.players(), crew.down(), crew.health() * 100, crew.hull() * 100, crew.ammo(), crew.hostiles(), separation),
            (enabled ? "Unscripted encounters on" : "Unscripted encounters off") + ", played in this chapter: " + (done.isEmpty() ? "none" : String.join(", ", done)));
    }

    /** Also part of the world's own save, for a server that is restarted. */
    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("phase", pacing.phase().name());
        tag.putDouble("seconds", pacing.secondsInPhase());
        tag.putDouble("intensity", pacing.intensity());
        tag.putInt("restores", restores);
        tag.putInt("fights", fights);
        tag.putInt("moods", moods);
        tag.putDouble("sinceMood", sinceMood);
        ListTag l = new ListTag();
        done.forEach(d -> l.add(StringTag.valueOf(d)));
        tag.put("done", l);
        return tag;
    }

    public void reopen(CompoundTag tag) {
        load(tag);
        restores = tag.getInt("restores");
    }

    private void load(CompoundTag tag) {
        pacing = new Pacing();
        if (tag.contains("phase")) {
            pacing.restore(tag.getString("phase"), tag.getDouble("seconds"), tag.getDouble("intensity"));
        }
        fights = tag.getInt("fights");
        moods = tag.getInt("moods");
        sinceMood = tag.getDouble("sinceMood");
        done.clear();
        tag.getList("done", Tag.TAG_STRING).forEach(t -> done.add(t.getAsString()));
        behind.clear();
        lacking.clear();
        arriving.clear();
        if (tag.isEmpty()) {
            restores = 0;
        }
    }

    public static final class Checkpoint implements CheckpointParticipant {
        @Override
        public String id() {
            return "director";
        }

        @Override
        public int version() {
            return 1;
        }

        @Override
        public CompoundTag save(ServerLevel level) {
            return get(level).save();
        }

        @Override
        public void load(ServerLevel level, CompoundTag tag, int version) {
            get(level).load(tag);
        }
    }
}
