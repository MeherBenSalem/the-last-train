package com.thelasttrain.combat;

import com.thelasttrain.train.CarriagePose;
import com.thelasttrain.train.TrainView;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.phys.Vec3;

/** The path of bullets. Both sides use it, so what the shooter sees at once is what the server decides a moment later. */
public final class Ballistics {
    public enum Surface { NONE, METAL, STONE, WOOD, DIRT, GLASS, FLESH, ARMOUR }

    /** End of one pellet's path. {@code struck} is set when it ended in a body. */
    public record End(Vec3 at, Vec3 normal, double distance, Surface surface, int carriage, @Nullable String part, @Nullable Target.Struck struck) {}

    private Ballistics() {}

    /** The random numbers of one shot. The same shooter and shot number give the same pattern everywhere. */
    public static RandomSource random(UUID shooter, int shot) {
        return RandomSource.create(shooter.getLeastSignificantBits() ^ shooter.getMostSignificantBits() ^ shot * 0x9E3779B97F4A7C15L);
    }

    /** Turns {@code dir} by a random angle of at most {@code degrees}, more often near the middle. */
    public static Vec3 deviate(Vec3 dir, float degrees, RandomSource random) {
        double r = Math.toRadians(degrees) * Math.sqrt(random.nextDouble()) * (0.35 + 0.65 * random.nextDouble());
        double a = random.nextDouble() * Mth.TWO_PI;
        Vec3 side = Math.abs(dir.y) > 0.99 ? new Vec3(1, 0, 0) : dir.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 up = side.cross(dir);
        double t = Math.tan(r);
        return dir.add(side.scale(Math.cos(a) * t)).add(up.scale(Math.sin(a) * t)).normalize();
    }

    /** Follows one pellet until it hits something or {@code range} ends. {@code dir} is a unit vector. */
    public static End trace(Level level, @Nullable TrainView train, CarriagePose[] poses, Vec3 from, Vec3 dir, double range, List<Target> targets, float headshot) {
        Rays.Hit wall = Rays.clip(level, train, poses, from, from.add(dir.scale(range)), Rays.Kind.BULLET);
        double limit = wall == null ? range : wall.distance();
        Target.Struck best = null;
        for (Target t : targets) {
            Target.Struck s = t.clip(from, dir, limit, headshot);
            if (s != null) {
                best = s;
                limit = s.distance();
            }
        }
        if (best != null) {
            return new End(best.at(), dir.scale(-1), limit, best.damage() > 0 ? Surface.FLESH : Surface.ARMOUR, -1, null, best);
        }
        if (wall == null) {
            return new End(from.add(dir.scale(range)), dir.scale(-1), range, Surface.NONE, -1, null, null);
        }
        return new End(wall.pos(), wall.normal(), wall.distance(), surface(wall), wall.carriage(), wall.part(), null);
    }

    private static Surface surface(Rays.Hit hit) {
        if (hit.carriage() >= 0) {
            return hit.part() != null && Rays.isGlass(hit.part()) ? Surface.GLASS : Surface.METAL;
        }
        if (hit.block() == null) {
            return Surface.NONE;
        }
        SoundType s = hit.block().getSoundType();
        if (s == SoundType.METAL || s == SoundType.NETHERITE_BLOCK || s == SoundType.ANVIL || s == SoundType.CHAIN || s == SoundType.LANTERN
            || s == SoundType.COPPER || s == SoundType.COPPER_GRATE || s == SoundType.COPPER_BULB || s == SoundType.HEAVY_CORE || s == SoundType.VAULT) {
            return Surface.METAL;
        }
        if (s == SoundType.WOOD || s == SoundType.NETHER_WOOD || s == SoundType.CHERRY_WOOD || s == SoundType.BAMBOO_WOOD || s == SoundType.LADDER) {
            return Surface.WOOD;
        }
        if (s == SoundType.GLASS) {
            return Surface.GLASS;
        }
        if (s == SoundType.GRASS || s == SoundType.GRAVEL || s == SoundType.SAND || s == SoundType.SNOW || s == SoundType.ROOTED_DIRT || s == SoundType.MUD
            || s == SoundType.SOUL_SAND || s == SoundType.SOUL_SOIL || s == SoundType.WOOL) {
            return Surface.DIRT;
        }
        return Surface.STONE;
    }
}
