package com.thelasttrain.creatures;

import com.thelasttrain.combat.Downed;
import com.thelasttrain.train.TrainAccess;
import com.thelasttrain.train.TrainView;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** What creatures notice, and hooks for other modules to change it. */
public final class Senses {
    private static final List<Predicate<ServerPlayer>> IGNORED = new CopyOnWriteArrayList<>();

    private Senses() {}

    /** Players for whom any of these is true do not exist for creatures, for example recording cameras. */
    public static void addIgnored(Predicate<ServerPlayer> test) {
        IGNORED.add(test);
    }

    public static boolean isPrey(ServerPlayer p) {
        if (!p.isAlive() || p.isSpectator() || p.isCreative() || p.isInvulnerable() || Downed.isDown(p)) {
            return false;
        }
        for (Predicate<ServerPlayer> t : IGNORED) {
            if (t.test(p)) {
                return false;
            }
        }
        return true;
    }

    /** True when the place is dark enough for the Stalker: no lamp nearby and no daylight. */
    public static boolean dark(ServerLevel level, BlockPos pos) {
        return level.getBrightness(LightLayer.BLOCK, pos) <= 6 && level.getMaxLocalRawBrightness(pos) <= 8;
    }

    /** Line of sight through both the world and the train. Windows can be seen through, closed doors cannot. */
    public static boolean clear(ServerLevel level, Entity viewer, Vec3 from, Vec3 to) {
        return !hullBetween(TrainAccess.get(level), from, to, false)
            && level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, viewer)).getType() == HitResult.Type.MISS;
    }

    /** True when nothing solid of the train is in the way of a blow. Unlike sight, glass stops it. */
    public static boolean reachable(ServerLevel level, Vec3 from, Vec3 to) {
        return !hullBetween(TrainAccess.get(level), from, to, true);
    }

    private static boolean hullBetween(TrainView train, Vec3 from, Vec3 to, boolean glassBlocks) {
        if (train == null) {
            return false;
        }
        for (int c = 0; c < train.carriages(); c++) {
            var pose = train.pose(c);
            Vec3 mid = from.add(to).scale(0.5);
            double reach = from.distanceTo(to) / 2 + 9.5;
            if (mid.distanceToSqr(pose.origin()) > reach * reach) {
                continue;
            }
            Vec3 a = pose.toLocal(from);
            Vec3 b = pose.toLocal(to);
            for (AABB box : train.def(c).boxes) {
                if (box.clip(a, b).isPresent()) {
                    return true;
                }
            }
            for (var e : train.def(c).dynamic.entrySet()) {
                if (train.isOpen(c, e.getKey()) || !glassBlocks && e.getKey().startsWith("wind")) {
                    continue;
                }
                for (AABB box : e.getValue()) {
                    if (box.clip(a, b).isPresent()) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** True when the point is within {@code degrees} of the middle of the player's view. */
    public static boolean inView(Player p, Vec3 point, double degrees) {
        Vec3 d = point.subtract(p.getEyePosition());
        double l = d.length();
        return l > 1.0E-3 && p.getViewVector(1).dot(d) / l > Math.cos(Math.toRadians(degrees));
    }
}
