package com.thelasttrain.missions;

import com.thelasttrain.LastTrain;
import com.thelasttrain.configuration.ServerSettings;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.director.DirectorFile;
import com.thelasttrain.missions.engine.Chapter.Need;
import com.thelasttrain.missions.engine.Chapter.Usable;
import com.thelasttrain.missions.engine.MissionMachine;
import com.thelasttrain.missions.engine.NeedTracker;
import com.thelasttrain.persistence.PlayerSnapshots;
import com.thelasttrain.train.Train;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Keeps mission items from getting lost: they cannot burn or despawn, and one that is out of reach is replaced at its source. */
public final class MissionItems implements NeedTracker.World {
    /** How far from the train, or from a player, something may lie and still be fetched. */
    private static final double REACH_TRAIN = 90;
    private static final double REACH_PLAYER = 45;

    private final ServerLevel level;
    private final Missions missions;
    private NeedTracker tracker = new NeedTracker(10, 20, 75);
    private String limits = "";
    private int sinceLeft = 9999;

    MissionItems(ServerLevel level, Missions missions) {
        this.level = level;
        this.missions = missions;
    }

    void update(MissionMachine machine) {
        sinceLeft++;
        DirectorFile.Tuning t = DirectorFile.tuning();
        double supplies = ServerSettings.emergencySupplies() ? ServerSettings.emergencySupplySeconds() : Double.MAX_VALUE;
        String now = t.itemSeconds() + " " + t.leaverSeconds() + " " + supplies;
        if (!now.equals(limits)) {
            limits = now;
            tracker = new NeedTracker(t.itemSeconds(), t.leaverSeconds(), supplies);
        }
        if (machine != null) {
            tracker.update(1, machine, this);
        }
    }

    void someoneLeft() {
        sinceLeft = 0;
    }

    /** Items that some chapter cannot be finished without. */
    static boolean isKey(ItemStack s) {
        String name = SupplyStations.name(s);
        return name.startsWith("upgrade_kit_") || keys().contains(name);
    }

    private static Set<String> keys() {
        return ChapterFiles.all().values().stream().flatMap(c -> c.objectives().values().stream()).flatMap(o -> o.needs().stream()).filter(Need::key)
            .map(Need::item).collect(Collectors.toSet());
    }

    /** Called for every dropped item of the mod. */
    static void protect(ItemEntity e) {
        e.setUnlimitedLifetime();
        if (isKey(e.getItem())) {
            e.setInvulnerable(true);
        }
    }

    private boolean inReach(Vec3 at) {
        Train t = missions.train();
        return t == null || PlayerSnapshots.distance(t, at) < REACH_TRAIN
            || missions.players().stream().anyMatch(p -> p.position().distanceTo(at) < REACH_PLAYER && Math.abs(p.getY() - at.y) < 20);
    }

    /** How many exist where players can get them: carried, in crates, or lying within reach. */
    public int available(String item) {
        return carried(item) + missions.supplies().count(item);
    }

    @Override
    public int at(String crate, String item) {
        return missions.supplies().count(missions.supplies().reachable(crate) ? crate : SupplyStations.LOCKER, item);
    }

    /** How many the players have with them, or could pick up from the ground. */
    @Override
    public int carried(String item) {
        int n = inPockets(item);
        for (ItemEntity e : missions.census().items()) {
            if (e.isAlive() && SupplyStations.name(e.getItem()).equals(item) && inReach(e.position())) {
                n += e.getItem().getCount();
            }
        }
        return n;
    }

    private int inPockets(String item) {
        int n = 0;
        for (ServerPlayer p : missions.players()) {
            Inventory inv = p.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                n += matches(inv.getItem(i), item);
            }
            n += matches(p.containerMenu.getCarried(), item);
        }
        return n;
    }

    /** Why this player cannot use something for want of an item, or null when nothing is missing. */
    @Nullable
    static Component lacks(ServerPlayer p, Usable u) {
        if (p.isCreative()) {
            return null;
        }
        if (!u.tool().isEmpty() && has(p, u.tool()) == 0) {
            return Component.translatable("refuse.lasttrain.needs_tool", Component.translatable("item.lasttrain." + u.tool()));
        }
        for (Map.Entry<String, Integer> e : u.takes().entrySet()) {
            if (has(p, e.getKey()) < e.getValue()) {
                return Component.translatable("refuse.lasttrain.needs_item", Component.translatable("item.lasttrain." + e.getKey()));
            }
        }
        return null;
    }

    /** Uses items up. A player in creative mode keeps them. */
    static void take(ServerPlayer p, Map<String, Integer> items) {
        if (p.isCreative()) {
            return;
        }
        items.forEach((name, count) -> {
            Inventory inv = p.getInventory();
            int left = count;
            for (int i = 0; i < inv.getContainerSize() && left > 0; i++) {
                ItemStack s = inv.getItem(i);
                int n = Math.min(left, matches(s, name));
                s.shrink(n);
                left -= n;
            }
            inv.setChanged();
        });
    }

    private static int has(ServerPlayer p, String item) {
        Inventory inv = p.getInventory();
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            n += matches(inv.getItem(i), item);
        }
        return n;
    }

    private static int matches(ItemStack s, String item) {
        return !s.isEmpty() && SupplyStations.name(s).equals(item) ? s.getCount() : 0;
    }

    @Override
    public boolean someoneJustLeft() {
        return sinceLeft < 25;
    }

    @Override
    public void restock(Need need, int count, boolean first) {
        String at = missions.supplies().reachable(need.source()) ? need.source() : SupplyStations.LOCKER;
        if (first) {
            missions.supplies().give(at, Map.of(need.item(), count), false).forEach((name, n) -> deliver(at, name, n));
            return;
        }
        supply(at, Map.of(need.item(), count));
        if (!need.key()) {
            missions.radio().play("any_resupply", true);
        }
    }

    /** Puts something the crew cannot go on without into a crate, and says so. A crate without room hands it to somebody. */
    public void supply(String at, Map<String, Integer> items) {
        Map<String, Integer> left = missions.supplies().give(at, items, false);
        left.forEach((name, n) -> deliver(at, name, n));
        items.forEach((name, n) -> {
            Component what = Component.translatable("item.lasttrain." + name);
            missions.hint(Component.translatable("hint.lasttrain.restocked", what, Component.translatable("supplies.lasttrain." + at.replace('/', '.'))), 120);
            LastTrain.LOG.info("Restocked {} {} at {}", n, name, at);
        });
    }

    private void deliver(String at, String name, int n) {
        Item item = SupplyStations.item(name);
        ServerPlayer p = nearest(SupplyStations.isPart(at) ? null : Anchors.get(at).pos());
        if (item != null && p != null) {
            for (int i = 0; i < n; i++) {
                ItemStack s = new ItemStack(item);
                if (!p.getInventory().add(s)) {
                    p.drop(s, false);
                }
            }
        }
    }

    @Nullable
    private ServerPlayer nearest(@Nullable Vec3 at) {
        return missions.players().stream().min(java.util.Comparator.comparingDouble(p -> at == null ? 0 : p.position().distanceToSqr(at))).orElse(null);
    }

    ServerLevel level() {
        return level;
    }
}
