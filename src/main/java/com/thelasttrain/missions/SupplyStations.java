package com.thelasttrain.missions;

import com.thelasttrain.LastTrain;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.core.CheckpointParticipant;
import com.thelasttrain.core.LTSounds;
import com.thelasttrain.interaction.Interactable;
import com.thelasttrain.interaction.Interactions;
import com.thelasttrain.mechanical.PartSpots;
import com.thelasttrain.mechanical.TrainSystems;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.Train;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** The supply crates of the stations and the locker on the train. What is taken from them is gone; a checkpoint puts it back. */
public final class SupplyStations {
    public static final String LOCKER = "2/supply_locker";
    private static final int SLOTS = 54;
    /** Crates this far behind the front of the train are out of reach for good. */
    private static final double BEHIND = 100;
    private static final Set<String> UNKNOWN = new HashSet<>();

    /** One crate. All of it is one container; how many rows players see depends on where it is. */
    private final class Crate extends SimpleContainer {
        final String at;

        Crate(String at) {
            super(SLOTS);
            this.at = at;
        }

        boolean onTrain() {
            return isPart(at);
        }

        int rows() {
            return onTrain() ? Math.clamp(TrainSystems.get(level).lockerRows(), 1, 6) : 3;
        }

        @Override
        public boolean stillValid(Player player) {
            if (!crates.containsValue(this)) {
                return false;
            }
            if (onTrain()) {
                return TrainPhysics.ride(player).carriage == PartSpots.carriage(at) && TrainPhysics.localPosition(player) != null
                    && TrainPhysics.localPosition(player).distanceTo(PartSpots.centre(at)) < 6;
            }
            return player.position().distanceTo(Anchors.get(at).pos()) < 7;
        }
    }

    private final ServerLevel level;
    private final Missions missions;
    private final Map<String, Crate> crates = new LinkedHashMap<>();

    SupplyStations(ServerLevel level, Missions missions) {
        this.level = level;
        this.missions = missions;
    }

    static boolean isPart(String place) {
        return place.indexOf('/') == 1;
    }

    // Contents

    /** An item of the mod by its short name, or null, reported once, while its team has not delivered it. */
    @Nullable
    static Item item(String name) {
        Item i = BuiltInRegistries.ITEM.getOptional(LastTrain.id(name)).orElse(null);
        if (i == null && UNKNOWN.add(name)) {
            LastTrain.LOG.warn("There is no item {}; it is left out of the supplies", name);
        }
        return i;
    }

    static String name(ItemStack stack) {
        var key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return key.getNamespace().equals(LastTrain.MOD_ID) ? key.getPath() : key.toString();
    }

    private static int count(Crate c, String item) {
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++) {
            ItemStack s = c.getItem(i);
            n += !s.isEmpty() && name(s).equals(item) ? s.getCount() : 0;
        }
        return n;
    }

    /** @param topUp only fill up to the given counts. Returns what did not fit. */
    public Map<String, Integer> give(String at, Map<String, Integer> items, boolean topUp) {
        if (!isPart(at) && !Anchors.exists(at)) {
            return give(LOCKER, items, topUp);
        }
        Crate c = crates.computeIfAbsent(at, Crate::new);
        Map<String, Integer> left = new LinkedHashMap<>();
        items.forEach((name, n) -> {
            Item item = item(name);
            int want = topUp ? n - count(c, name) : n;
            while (item != null && want > 0) {
                ItemStack s = new ItemStack(item);
                s.setCount(Math.min(want, s.getMaxStackSize()));
                want -= s.getCount();
                if (!place(c, s)) {
                    left.merge(name, s.getCount(), Integer::sum);
                }
            }
        });
        c.setChanged();
        register(at);
        return left;
    }

    private static boolean place(Crate c, ItemStack s) {
        int slots = c.rows() * 9;
        for (int i = 0; i < slots && !s.isEmpty(); i++) {
            ItemStack there = c.getItem(i);
            if (ItemStack.isSameItemSameComponents(there, s) && there.getCount() < there.getMaxStackSize()) {
                int move = Math.min(s.getCount(), there.getMaxStackSize() - there.getCount());
                there.grow(move);
                s.shrink(move);
            }
        }
        for (int i = 0; i < slots && !s.isEmpty(); i++) {
            if (c.getItem(i).isEmpty()) {
                c.setItem(i, s.copyAndClear());
            }
        }
        return s.isEmpty();
    }

    /** How many are in crates the crew can still get to. Locked ones count, because the chapter offers the key. */
    public int count(String item) {
        return crates.values().stream().filter(c -> reachable(c.at)).mapToInt(c -> count(c, item)).sum();
    }

    int count(String at, String item) {
        Crate c = crates.get(at);
        return c == null ? 0 : count(c, item);
    }

    public boolean reachable(String at) {
        Train t = missions.train();
        return isPart(at) || Anchors.exists(at) && (t == null || Anchors.get(at).s() > t.s() - BEHIND);
    }

    // Using them

    /** Registers every crate again, for a chapter that begins or a world that has just been opened. */
    void rebuild() {
        crates.computeIfAbsent(LOCKER, Crate::new);
        for (String at : List.copyOf(crates.keySet())) {
            if (reachable(at)) {
                register(at);
            } else {
                Interactions.remove(at);
                crates.remove(at);
            }
        }
    }

    private void register(String at) {
        Component title = Component.translatable("supplies.lasttrain." + at.replace('/', '.'));
        Interactable i = isPart(at) ? Interactable.part(at) : Interactable.anchor(at);
        Interactions.register(i.prompt(() -> Component.translatable("interact.lasttrain.supplies", title))
            .enabledWhen(() -> missions.playing() && crates.containsKey(at)).refuseWhen(p -> missions.lockedReason(at)).onUse(p -> open(p, at, title)));
    }

    private void open(ServerPlayer p, String at, Component title) {
        Crate c = crates.get(at);
        if (c == null) {
            return;
        }
        int rows = c.rows();
        MenuType<ChestMenu> type = switch (rows) {
            case 1 -> MenuType.GENERIC_9x1;
            case 2 -> MenuType.GENERIC_9x2;
            case 3 -> MenuType.GENERIC_9x3;
            case 4 -> MenuType.GENERIC_9x4;
            case 5 -> MenuType.GENERIC_9x5;
            default -> MenuType.GENERIC_9x6;
        };
        if (c.onTrain()) {
            LTSounds.playOnTrain(level, "tool.crate_open", PartSpots.carriage(at), PartSpots.centre(at), 1, 1);
        } else {
            LTSounds.play(level, "tool.crate_open", Anchors.get(at).pos(), SoundSource.BLOCKS, 1, 1);
        }
        p.openMenu(new SimpleMenuProvider((id, inv, player) -> new ChestMenu(type, id, inv, c, rows), title));
        missions.touched(at);
    }

    void clear() {
        crates.keySet().forEach(Interactions::remove);
        crates.clear();
    }

    // Saving

    CompoundTag save() {
        CompoundTag out = new CompoundTag();
        crates.forEach((at, c) -> out.put(at, ContainerHelper.saveAllItems(new CompoundTag(), c.getItems(), level.registryAccess())));
        return out;
    }

    void load(CompoundTag tag) {
        clear();
        for (String at : tag.getAllKeys()) {
            if (isPart(at) || Anchors.exists(at)) {
                Crate c = new Crate(at);
                ContainerHelper.loadAllItems(tag.getCompound(at), c.getItems(), level.registryAccess());
                crates.put(at, c);
            }
        }
    }

    static final class Checkpoint implements CheckpointParticipant {
        @Override
        public String id() {
            return "supplies";
        }

        @Override
        public int version() {
            return 1;
        }

        @Override
        public CompoundTag save(ServerLevel level) {
            return Missions.get(level).supplies().save();
        }

        @Override
        public void load(ServerLevel level, CompoundTag tag, int version) {
            Missions.get(level).supplies().load(tag);
        }
    }
}
