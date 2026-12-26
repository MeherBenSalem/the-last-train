package com.thelasttrain.combat;

import com.thelasttrain.LastTrain;
import com.thelasttrain.train.TrainAccess;
import com.thelasttrain.train.TrainView;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * Which creatures stand in the light of a flashlight or a flare. Server side; cheap enough to ask every tick.
 *
 * <pre>
 * if (LightSources.isLit(stalker)) { flinch(); }
 * LightSources.Lit by = LightSources.litBy(stalker);   // who, how far, how strongly
 * </pre>
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class LightSources {
    public enum Kind { FLASHLIGHT, FLARE }

    /**
     * @param source the player holding the flashlight, or the flare
     * @param player who holds or threw it, when known
     * @param strength 1 close to the source and in the middle of the beam, falling to 0 at the edge
     */
    public record Lit(Kind kind, Entity source, @Nullable ServerPlayer player, double distance, float strength) {}

    private static final Set<FlareEntity> FLARES = ConcurrentHashMap.newKeySet();

    private LightSources() {}

    /** True when a flashlight beam or a burning flare reaches the entity without a wall between. */
    public static boolean isLit(Entity e) {
        return litBy(e) != null;
    }

    /** The strongest light on the entity, or null when it stands in the dark. */
    @Nullable
    public static Lit litBy(Entity e) {
        if (!(e.level() instanceof ServerLevel level)) {
            return null;
        }
        Vec3 feet = e.position();
        double h = e.getBbHeight();
        return strongest(level, e, feet.add(0, h * 0.85, 0), feet.add(0, h * 0.5, 0), feet.add(0, h * 0.15, 0));
    }

    /** The same test for a place. */
    @Nullable
    public static Lit litBy(ServerLevel level, Vec3 point) {
        return strongest(level, null, point);
    }

    @Nullable
    private static Lit strongest(ServerLevel level, @Nullable Entity except, Vec3... points) {
        TrainView train = TrainAccess.get(level);
        Lit best = null;
        for (ServerPlayer p : level.players()) {
            if (p != except && isOn(p)) {
                best = stronger(best, beam(level, train, p, points));
            }
        }
        for (FlareEntity f : FLARES) {
            if (f.level() == level && f.burning()) {
                best = stronger(best, flare(level, train, f, points));
            }
        }
        return best;
    }

    @Nullable
    private static Lit stronger(@Nullable Lit a, @Nullable Lit b) {
        return a == null || b != null && b.strength > a.strength ? b : a;
    }

    @Nullable
    private static Lit beam(ServerLevel level, @Nullable TrainView train, ServerPlayer p, Vec3[] points) {
        Tuning.Flashlight f = Tuning.flashlight();
        Vec3 eye = p.getEyePosition();
        Vec3 look = p.getLookAngle();
        double edge = Math.cos(Math.toRadians(f.halfAngle()));
        for (Vec3 at : points) {
            Vec3 d = at.subtract(eye);
            double distance = d.length();
            if (distance > f.range()) {
                continue;
            }
            double cos = distance < 0.01 ? 1 : d.dot(look) / distance;
            // Very close, something may fill the view and still miss the narrow cone.
            double limit = distance < f.nearRange() ? edge - 0.25 * (1 - distance / f.nearRange()) : edge;
            if (cos >= limit && Rays.clear(level, train, eye, at, Rays.Kind.LIGHT)) {
                float centre = (float) Math.clamp((cos - limit) / (1 - limit), 0, 1);
                return new Lit(Kind.FLASHLIGHT, p, p, distance, (0.35F + 0.65F * centre) * (float) (1 - 0.7 * distance / f.range()));
            }
        }
        return null;
    }

    @Nullable
    private static Lit flare(ServerLevel level, @Nullable TrainView train, FlareEntity flare, Vec3[] points) {
        double radius = Tuning.flare().radius();
        Vec3 from = flare.position().add(0, 0.25, 0);
        for (Vec3 at : points) {
            double distance = at.distanceTo(from);
            if (distance <= radius && Rays.clear(level, train, from, at, Rays.Kind.LIGHT)) {
                return new Lit(Kind.FLARE, flare, flare.thrower(), distance, (float) (1 - 0.6 * distance / radius));
            }
        }
        return null;
    }

    /** True while the player's flashlight shines. It works in either hand, so it can be used beside a weapon. */
    public static boolean isOn(Player p) {
        return !p.isSpectator() && p.isAlive() && (isOn(p.getMainHandItem()) || isOn(p.getOffhandItem()));
    }

    public static boolean isOn(ItemStack stack) {
        return stack.getItem() instanceof FlashlightItem && stack.getOrDefault(CombatItems.LIT, false);
    }

    /** Burning flares, for creatures that avoid the place rather than the light. */
    public static Collection<FlareEntity> flares(ServerLevel level) {
        List<FlareEntity> out = new ArrayList<>();
        for (FlareEntity f : FLARES) {
            if (f.level() == level && f.burning()) {
                out.add(f);
            }
        }
        return out;
    }

    static void add(FlareEntity f) {
        FLARES.add(f);
    }

    static void remove(FlareEntity f) {
        FLARES.remove(f);
    }

    @SubscribeEvent
    static void stopped(ServerStoppedEvent event) {
        FLARES.clear();
    }
}
