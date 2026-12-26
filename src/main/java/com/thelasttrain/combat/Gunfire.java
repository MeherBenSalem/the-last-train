package com.thelasttrain.combat;

import com.thelasttrain.combat.net.Aimed;
import com.thelasttrain.combat.net.Claim;
import com.thelasttrain.combat.net.ShotFxPayload;
import com.thelasttrain.combat.net.ShotPayload;
import com.thelasttrain.combat.net.ShotResultPayload;
import com.thelasttrain.combat.net.ShotResultPayload.Outcome;
import com.thelasttrain.core.event.LastTrainEvent;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.CarriagePose;
import com.thelasttrain.train.TrainAccess;
import com.thelasttrain.train.TrainView;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleUnaryOperator;
import javax.annotation.Nullable;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The server's side of every shot. A client sends what it saw; here the weapon, its rounds, its rate, the shooter's position and view, the
 * targets' positions and everything between them are checked before anybody is hurt.
 */
final class Gunfire {
    /** The eye may be this far from where the server knows it, plus what the shooter moves in a tick and a half. */
    private static final double EYE_TOLERANCE = 0.8;
    private static final double LOOK_TOLERANCE = Math.cos(Math.toRadians(16));
    private static final double SEEN_FROM = 220;

    /** What the shooter saw, corrected to what the server believes, in world coordinates. */
    record View(@Nullable TrainView train, CarriagePose[] poses, Vec3 from, Vec3 dir, List<Target> targets) {}

    /** Everything a weapon contributes to a shot. */
    record Load(String weapon, ResourceKey<DamageType> type, int pellets, float spread, float range, float headshot, DoubleUnaryOperator damage,
                float knockback, float noise, float trainDamage) {}

    private Gunfire() {}

    static void fire(ServerPlayer p, ShotPayload s) {
        if (!s.aimed().finite() || !Float.isFinite(s.spread())) {
            return;
        }
        if (s.turret()) {
            MountedTurret.fire(p, s);
            return;
        }
        ItemStack stack = p.getMainHandItem();
        if (!(stack.getItem() instanceof Firearm gun)) {
            reply(p, s.shot(), Outcome.REFUSED, -1);
            return;
        }
        Tuning.Gun g = gun.stats();
        Fighter f = Fighter.of(p);
        int loaded = gun.loaded(stack);
        int now = Fighter.now(p);
        if (f.reload != null && loaded > 0 && (f.reload.oneByOne() || f.reload.remaining() <= Fighter.EARLY)) {
            f.reload = null;
        }
        if (!Fighter.able(p) || f.reload != null || loaded <= 0 || now + Fighter.EARLY < f.ready) {
            reply(p, s.shot(), Outcome.REFUSED, loaded);
            return;
        }
        f.ready = Math.max(f.ready, now) + g.interval();
        gun.setLoaded(stack, loaded - 1);
        float spread = Math.max(s.spread(), f.spreadFloor(p, g));
        f.addBloom(p, g);
        View view = view(p, s.aimed(), true);
        Outcome out = shoot(p, s.shot(), view, new Load(gun.id(), WeaponDamage.BULLET, g.pellets(), Math.min(spread, 20), g.range(), g.headshot(),
            g::damageAt, g.knockback(), g.noise(), g.trainDamage()));
        reply(p, s.shot(), out, loaded - 1);
    }

    private static void reply(ServerPlayer p, int shot, Outcome outcome, int rounds) {
        PacketDistributor.sendToPlayer(p, new ShotResultPayload(shot, outcome, rounds));
    }

    /** Checks a player's claim about their own eye and look, and about where the targets are. */
    static View view(ServerPlayer p, Aimed a, boolean ownLook) {
        ServerLevel level = p.serverLevel();
        TrainView train = TrainAccess.get(level);
        CarriagePose[] poses = train == null ? new CarriagePose[0] : Rays.posesAt(train, TargetHistory.trainS(train, a.trainS()));
        int c = a.carriage() < poses.length ? a.carriage() : -1;
        Vec3 from = c < 0 ? a.from() : poses[c].toWorld(a.from());
        Vec3 dir = (c < 0 ? a.dir() : poses[c].dirToWorld(a.dir())).normalize();

        int riding = train == null ? -1 : TrainPhysics.ride(p).carriage;
        Vec3 eye = p.getEyePosition();
        Vec3 known = riding < 0 ? eye : poses[riding].toWorld(train.pose(riding).toLocal(eye));
        double tolerance = EYE_TOLERANCE + Math.min(3, p.getKnownMovement().length() * 1.5);
        if (from.distanceToSqr(known) > tolerance * tolerance || Rays.clip(level, train, poses, known, from, Rays.Kind.BULLET) != null) {
            from = known;
        }
        if (ownLook && dir.dot(p.getLookAngle()) < LOOK_TOLERANCE) {
            dir = p.getLookAngle();
        }
        List<Target> targets = new ArrayList<>();
        for (Claim claim : a.claims()) {
            Target t = TargetHistory.place(p, claim, train, poses);
            if (t != null && targets.stream().noneMatch(o -> o.entity() == t.entity())) {
                targets.add(t);
            }
        }
        return new View(train, poses, from, dir, targets);
    }

    /** What one shot does to one target. */
    private static final class Wound {
        float damage;
        int hits;
        boolean head;
        Target.Struck first;
    }

    /** Fires all pellets of a shot, hurts what they hit and shows it to the others. */
    static Outcome shoot(ServerPlayer p, int shot, View v, Load load) {
        ServerLevel level = p.serverLevel();
        RandomSource random = Ballistics.random(p.getUUID(), shot);
        Map<Entity, Wound> wounds = new LinkedHashMap<>();
        Map<String, Float> parts = new HashMap<>();
        List<ShotFxPayload.Impact> impacts = new ArrayList<>();
        boolean stopped = false;
        for (int i = 0; i < load.pellets; i++) {
            Vec3 dir = Ballistics.deviate(v.dir, load.spread, random);
            Ballistics.End end = Ballistics.trace(level, v.train, v.poses, v.from, dir, load.range, v.targets, load.headshot);
            impacts.add(impact(v, end));
            if (end.part() != null) {
                parts.merge(end.carriage() + "/" + end.part(), load.trainDamage, Float::sum);
            }
            Target.Struck s = end.struck();
            if (s != null && s.damage() <= 0) {
                stopped = true;
            } else if (s != null) {
                Wound w = wounds.computeIfAbsent(s.target().entity(), k -> new Wound());
                w.damage += (float) load.damage.applyAsDouble(end.distance()) * s.damage();
                w.hits++;
                w.head |= s.damage() > 1;
                if (w.first == null || s.damage() > w.first.damage()) {
                    w.first = s;
                }
            }
        }
        Outcome out = stopped ? Outcome.STOPPED : Outcome.MISSED;
        for (Map.Entry<Entity, Wound> e : wounds.entrySet()) {
            Outcome o = wound(p, e.getKey(), e.getValue(), v.dir, load);
            out = o.compareTo(out) > 0 ? o : out;
        }
        parts.forEach((part, amount) -> NeoForge.EVENT_BUS.post(new LastTrainEvent.TrainDamaged(level, part, amount, "bullet")));
        NeoForge.EVENT_BUS.post(new LastTrainEvent.Noise(level, p.getEyePosition(), load.noise));
        PacketDistributor.sendToPlayersNear(level, p, p.getX(), p.getY(), p.getZ(), SEEN_FROM, new ShotFxPayload(p.getId(), load.weapon, impacts));
        return out;
    }

    private static Outcome wound(ServerPlayer p, Entity e, Wound w, Vec3 dir, Load load) {
        WeaponDamage source = new WeaponDamage(p.serverLevel(), load.type, p, load.weapon, w.first.zone(), w.first.at(), dir, w.hits);
        boolean was = e.isAlive();
        if (!e.hurt(source, w.damage)) {
            return Outcome.STOPPED;
        }
        push(e, dir, load.knockback * w.hits);
        return was && !e.isAlive() ? Outcome.KILLED : w.head ? Outcome.HEAD : Outcome.HIT;
    }

    static void push(Entity e, Vec3 dir, float strength) {
        double hold = e instanceof LivingEntity l ? l.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) : 0;
        double k = strength * (1 - hold);
        if (k > 0 && !(e instanceof ServerPlayer)) {
            e.push(dir.x * k, Math.max(0, dir.y) * k * 0.4, dir.z * k);
        }
    }

    private static ShotFxPayload.Impact impact(View v, Ballistics.End end) {
        int c = end.carriage();
        if (end.struck() != null && v.train != null) {
            c = TrainPhysics.ride(end.struck().target().entity()).carriage;
        }
        return c < 0 || c >= v.poses.length ? new ShotFxPayload.Impact(-1, end.at(), end.normal(), end.surface())
            : new ShotFxPayload.Impact(c, v.poses[c].toLocal(end.at()), v.poses[c].dirToLocal(end.normal()), end.surface());
    }
}
