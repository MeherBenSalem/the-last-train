package com.thelasttrain.persistence;

import com.thelasttrain.combat.Downed;
import com.thelasttrain.core.CheckpointParticipant;
import com.thelasttrain.missions.Missions;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainManager;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** What each player carried, how they were, and where they stood, on the train or beside it. Players who are away get it when they return. */
public final class PlayerSnapshots implements CheckpointParticipant {
    static final PlayerSnapshots INSTANCE = new PlayerSnapshots();
    /** Nobody is left farther than this from the train by a checkpoint. */
    private static final double NEAR = 90;

    private PlayerSnapshots() {}

    @Override
    public String id() {
        return "players";
    }

    @Override
    public int version() {
        return 1;
    }

    /** Must run after the train has been put in place, because it needs to know where the player stands on it. */
    public static CompoundTag capture(ServerPlayer p) {
        CompoundTag c = new CompoundTag();
        c.putString("name", p.getScoreboardName());
        c.put("items", p.getInventory().save(new ListTag()));
        c.putInt("selected", p.getInventory().selected);
        ItemStack held = p.containerMenu.getCarried();
        if (!held.isEmpty()) {
            c.put("cursor", held.save(p.registryAccess()));
        }
        c.putFloat("health", p.getHealth());
        c.putFloat("yaw", p.getYRot());
        c.putFloat("pitch", p.getXRot());
        Vec3 at = p.position();
        Vec3 local = TrainPhysics.localPosition(p);
        if (local != null && TrainPhysics.ride(p).carriage >= 0) {
            c.putInt("carriage", TrainPhysics.ride(p).carriage);
            at = local;
        }
        c.putDouble("x", at.x);
        c.putDouble("y", at.y);
        c.putDouble("z", at.z);
        return c;
    }

    public static void clear(ServerPlayer p) {
        p.closeContainer();
        p.containerMenu.setCarried(ItemStack.EMPTY);
        p.stopRiding();
        p.getInventory().clearContent();
        p.removeAllEffects();
        p.clearFire();
        p.setAirSupply(p.getMaxAirSupply());
        p.setDeltaMovement(Vec3.ZERO);
        p.resetFallDistance();
        Downed.standUp(p);
    }

    public static void apply(ServerPlayer p, CompoundTag c) {
        clear(p);
        Inventory inv = p.getInventory();
        inv.load(c.getList("items", Tag.TAG_COMPOUND));
        inv.selected = Math.clamp(c.getInt("selected"), 0, 8);
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(inv.selected));
        if (c.contains("cursor")) {
            ItemStack.parse(p.registryAccess(), c.get("cursor")).ifPresent(inv::placeItemBackInInventory);
        }
        // Nobody starts again at death's door.
        p.setHealth(Math.max(c.getFloat("health"), p.getMaxHealth() * 0.6F));
        p.inventoryMenu.broadcastFullState();
        Vec3 at = new Vec3(c.getDouble("x"), c.getDouble("y"), c.getDouble("z"));
        Train t = TrainManager.get(p.serverLevel()).train();
        if (c.contains("carriage") && t != null) {
            TrainPhysics.place(p, c.getInt("carriage"), at, c.getFloat("yaw"), c.getFloat("pitch"));
        } else if (t == null || distance(t, at) < NEAR) {
            p.teleportTo(p.getServer().overworld(), at.x, at.y, at.z, c.getFloat("yaw"), c.getFloat("pitch"));
        } else {
            SafeSpots.board(p, t);
        }
    }

    /** Blocks from the nearest carriage. */
    public static double distance(Train t, Vec3 at) {
        double best = Double.MAX_VALUE;
        for (int i = 0; i < t.carriages(); i++) {
            best = Math.min(best, t.pose(i).origin().distanceTo(at));
        }
        return best;
    }

    public static double distance(Train t, Entity e) {
        return distance(t, e.position());
    }

    @Override
    public CompoundTag save(ServerLevel level) {
        CompoundTag out = Missions.get(level).awayPlayers();
        for (ServerPlayer p : level.getServer().getPlayerList().getPlayers()) {
            if (!p.isSpectator()) {
                out.put(p.getStringUUID(), capture(p));
            }
        }
        return out;
    }

    /** With an empty tag nothing happens here: whoever clears the adventure decides where players go. */
    @Override
    public void load(ServerLevel level, CompoundTag tag, int version) {
        if (tag.isEmpty()) {
            return;
        }
        Map<UUID, CompoundTag> records = new HashMap<>();
        tag.getAllKeys().forEach(k -> records.put(UUID.fromString(k), tag.getCompound(k)));
        Missions.get(level).handOut(records);
    }
}
