package com.thelasttrain.missions;

import com.google.gson.JsonObject;
import com.thelasttrain.LastTrain;
import com.thelasttrain.creatures.Population;
import com.thelasttrain.physics.TrainPhysics;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

/** Creatures and dropped items, counted once a second. Creatures sent by a chapter carry the scoreboard tag {@code lt.<tag>}. */
public final class Census {
    public static final String PREFIX = "lt.";
    /** Creatures in view are given this many seconds to get out of it before they vanish. */
    private static final int GRACE = 25;

    private static final class Despawn {
        final String tag;
        final boolean offTrain;
        final Set<UUID> who = new HashSet<>();
        /** Those of a wave that were still on their way are taken back as they arrive, until the same tag is sent again. */
        boolean recall = true;
        int seconds;

        Despawn(String tag, boolean offTrain) {
            this.tag = tag;
            this.offTrain = offTrain;
        }
    }

    private final ServerLevel level;
    private final List<Mob> hostiles = new ArrayList<>();
    private final List<ItemEntity> items = new ArrayList<>();
    private final Set<String> alive = new HashSet<>();
    private final Set<String> died = new HashSet<>();
    /** Tags of ordinary creatures. Theirs arrive one by one, so only {@link Population} knows whether more are to come. */
    private final Set<String> waves = new HashSet<>();
    private final List<Despawn> despawns = new ArrayList<>();
    private boolean stale = true;

    Census(ServerLevel level) {
        this.level = level;
    }

    /** Creatures of the story, and any other monster. */
    static boolean isHostile(Entity e) {
        return e instanceof Mob && (e instanceof Enemy || ours(e));
    }

    private static boolean ours(Entity e) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace().equals(LastTrain.MOD_ID);
    }

    /** Things that belong to one state of the adventure and must not survive a jump to another. */
    static boolean isTemporary(Entity e) {
        return isHostile(e) || e instanceof ItemEntity || e instanceof Projectile;
    }

    void update() {
        stale = false;
        hostiles.clear();
        items.clear();
        alive.clear();
        for (Entity e : level.getAllEntities()) {
            if (!e.isAlive()) {
                continue;
            }
            for (String t : e.getTags()) {
                if (t.startsWith(PREFIX)) {
                    alive.add(t.substring(PREFIX.length()));
                }
            }
            if (isHostile(e)) {
                hostiles.add((Mob) e);
            } else if (e instanceof ItemEntity i) {
                items.add(i);
            }
        }
    }

    public List<Mob> hostiles() {
        return hostiles;
    }

    public List<ItemEntity> items() {
        return items;
    }

    void death(LivingEntity e) {
        for (String t : e.getTags()) {
            if (t.startsWith(PREFIX)) {
                died.add(t.substring(PREFIX.length()));
                stale = true;
            }
        }
    }

    /** True once one with this tag has died, or a wave has come, and none is left. */
    boolean dead(String tag) {
        if (waves.contains(tag)) {
            return Population.get(level).gone(tag);
        }
        if (!died.contains(tag)) {
            return false;
        }
        if (stale) {
            update();
        }
        return !alive.contains(tag);
    }

    /** Takes creatures out of the story, unseen where possible. */
    void despawn(String tag, boolean offTrain) {
        despawns.add(new Despawn(tag, offTrain));
        runDespawns();
    }

    /** A new wave: an earlier despawn of the same tag does not concern it. */
    void sent(JsonObject wave) {
        String tag = wave.has("tag") ? wave.get("tag").getAsString() : "";
        waves.add(tag);
        for (Despawn d : despawns) {
            d.recall &= !d.tag.equals(tag);
        }
    }

    void runDespawns() {
        despawns.removeIf(d -> {
            if (d.recall) {
                for (Entity e : level.getAllEntities()) {
                    if (e.getTags().contains(PREFIX + d.tag) && !(d.offTrain && TrainPhysics.ride(e).carriage >= 0)) {
                        d.who.add(e.getUUID());
                    }
                }
            }
            d.seconds++;
            d.who.removeIf(id -> {
                Entity e = level.getEntity(id);
                if (e != null && (d.seconds > GRACE || !seen(e))) {
                    e.discard();
                    stale = true;
                    return true;
                }
                return e == null;
            });
            if (d.recall && !d.offTrain && d.who.isEmpty()) {
                Population.get(level).clear(d.tag);
            }
            return d.who.isEmpty() && (!d.recall || !d.offTrain || d.seconds > GRACE);
        });
    }

    void forgetDespawns() {
        despawns.clear();
    }

    /** Cameras count as well: nothing may vanish in a shot. */
    private boolean seen(Entity e) {
        for (ServerPlayer p : level.players()) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(p.getEyePosition());
            double far = to.length();
            if (far < 4 || far < 110 && to.normalize().dot(p.getLookAngle()) > 0.35 && p.hasLineOfSight(e)) {
                return true;
            }
        }
        return false;
    }

    void clearCreaturesAndItems() {
        List<Entity> all = new ArrayList<>();
        level.getAllEntities().forEach(all::add);
        all.stream().filter(Census::isTemporary).forEach(Entity::discard);
        hostiles.clear();
        items.clear();
        alive.clear();
        stale = true;
    }

    CompoundTag save() {
        CompoundTag out = new CompoundTag();
        ListTag l = new ListTag();
        died.forEach(t -> l.add(StringTag.valueOf(t)));
        out.put("died", l);
        ListTag w = new ListTag();
        waves.forEach(t -> w.add(StringTag.valueOf(t)));
        out.put("waves", w);
        return out;
    }

    void load(CompoundTag tag) {
        died.clear();
        tag.getList("died", Tag.TAG_STRING).forEach(t -> died.add(t.getAsString()));
        waves.clear();
        tag.getList("waves", Tag.TAG_STRING).forEach(t -> waves.add(t.getAsString()));
        stale = true;
    }
}
