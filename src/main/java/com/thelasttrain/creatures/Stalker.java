package com.thelasttrain.creatures;

import com.thelasttrain.combat.LightSources;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.core.LTSounds;
import com.thelasttrain.creatures.train.TrainField;
import com.thelasttrain.creatures.train.TrainNav;
import com.thelasttrain.physics.TrainPhysics;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The thing between the trees. Most of the time it only watches, and it leaves when somebody looks straight at it.
 *
 * <p>The rules that keep it fair: it goes only for a player who is alone, in the dark and off the train; it always gives itself away
 * for {@code warning_s} before it runs; light, company or a hard hit breaks the attack off at any moment; it strikes once, with a wind-up,
 * then withdraws; and its blow never kills a player who was not already nearly dead.
 */
public final class Stalker extends Creature {
    private static final List<String> LOOPS = List.of("idle_watch", "stalk_slow", "lunge_sprint", "death");
    private static final TrainField.Traits TRAITS = new TrainField.Traits(false, 1000, 1000);
    /** 0 solid to 1 dissolved in the dark. */
    private static final EntityDataAccessor<Float> VEIL = SynchedEntityData.defineId(Stalker.class, EntityDataSerializers.FLOAT);

    public enum Mind { HIDDEN, WATCH, CREEP, WARN, CHARGE, WITHDRAW }

    private Mind mind = Mind.HIDDEN;
    private int since;
    private int quiet = 40;
    private int seenFor;
    private int mimicIn = 200;
    private int patience;
    private int lit;
    @Nullable
    private ServerPlayer victim;
    private float veil = 1;
    private float shownVeil;
    private float oldVeil;

    public Stalker(EntityType<? extends Stalker> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(VEIL, 1F);
    }

    @Override
    public String species() {
        return "stalker";
    }

    @Override
    protected List<String> loops() {
        return LOOPS;
    }

    @Override
    protected TrainNav.Body body() {
        return TrainNav.Body.TALL;
    }

    @Override
    protected TrainField.Traits traits() {
        return TRAITS;
    }

    public Mind mind() {
        return mind;
    }

    private void become(Mind m) {
        mind = m;
        since = 0;
        seenFor = 0;
        if (m == Mind.WATCH) {
            patience = loose() ? 30 : tuning().ticks("watch_s") + random.nextInt(80);
        }
    }

    private void showVeil(float to, float step) {
        veil = Mth.approach(veil, to, step);
        entityData.set(VEIL, veil);
    }

    /** Client: smooth 0 to 1. */
    public float veil(float partial) {
        return Mth.lerp(partial, oldVeil, shownVeil);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            oldVeil = shownVeil;
            shownVeil += (entityData.get(VEIL) - shownVeil) * 0.35F;
        }
    }

    // ------------------------------------------------------------------ mind

    @Override
    protected void think() {
        since++;
        if (order().is(Order.Kind.GLIMPSE)) {
            glimpse();
            return;
        }
        if (mind != Mind.HIDDEN && mind != Mind.WITHDRAW && underLight()) {
            flinch();
            return;
        }
        falseSounds();
        switch (mind) {
            case HIDDEN -> hidden();
            case WATCH -> watch();
            case CREEP -> creep();
            case WARN -> warn();
            case CHARGE -> charge();
            case WITHDRAW -> withdraw();
        }
    }

    /** A beam has to stay on it for a moment; right in front of the lamp, or at a flare, it recoils at once. */
    private boolean underLight() {
        LightSources.Lit light = veil > 0.7F ? null : LightSources.litBy(this);
        if (light == null) {
            lit = Math.max(0, lit - 1);
            return false;
        }
        lit += light.kind() == LightSources.Kind.FLARE || light.distance() < 7 ? 4 : 1;
        return lit >= tuning().ticks("light_held_s");
    }

    /** Set loose: it no longer waits for somebody to be alone. */
    private boolean loose() {
        return order().is(Order.Kind.LUNGE);
    }

    /** Scripted: stands by the line until somebody has looked at it for a moment or the train has gone by. */
    private void glimpse() {
        if (mind != Mind.WITHDRAW) {
            showVeil(0, 0.05F);
            ServerPlayer p = nearestPlayer(80);
            if (p != null) {
                face(p.position().subtract(position()), 4);
            }
            seenFor = watcher(11) != null ? seenFor + 1 : Math.max(0, seenFor - 1);
            boolean passed = train() != null && train().route().nearest(position(), train().s(), 160) < train().s() - 40;
            if (seenFor >= tuning().ticks("glimpse_s") || passed || since > 20 * 180) {
                slipAway();
            }
        } else {
            withdraw();
            if (veil >= 1) {
                discard();
            }
        }
    }

    private void hidden() {
        showVeil(1, 0.1F);
        if (since < (loose() ? Math.min(quiet, 80) : quiet)) {
            return;
        }
        since = Math.max(since, quiet) - 15; // try again shortly when no good place is found
        ServerPlayer p = pickVictim();
        if (p == null) {
            return;
        }
        Vec3 spot = findPost(p, tuning().get("watch_min"), tuning().get("watch_max"));
        if (spot != null) {
            victim = p;
            moveTo(spot.x, spot.y, spot.z, yawOf(p.position().subtract(spot)), 0);
            setYBodyRot(getYRot());
            become(Mind.WATCH);
        }
    }

    private void watch() {
        showVeil(0, 0.03F);
        ServerPlayer p = victim;
        if (p == null || !Senses.isPrey(p) || distanceTo(p) > 60) {
            slipAway();
            return;
        }
        face(p.position().subtract(position()), 3);
        seenFor = watcher(7) != null ? seenFor + 1 : Math.max(0, seenFor - 1);
        if (seenFor > tuning().ticks("stare_s")) {
            slipAway();
        } else if (since > patience) {
            if (vulnerable(p)) {
                become(Mind.CREEP);
            } else {
                slipAway();
            }
        }
    }

    /** Closes in slowly while nobody looks; stands like a trunk while somebody does. */
    private void creep() {
        ServerPlayer p = victim;
        if (p == null || !vulnerable(p) || since > 20 * 30) {
            slipAway();
            return;
        }
        double d = distanceTo(p);
        if (watcher(20) != null) {
            if (++seenFor > tuning().ticks("stare_s") * 2) {
                slipAway();
            }
            return;
        }
        if (d < tuning().get("charge_from")) {
            become(Mind.WARN);
            say("breath", 1.5F);
            perform("mimic_call", true);
            return;
        }
        walkTo(p.position(), tuning().speed("walk"));
    }

    /** The fair warning: breath and a cry close by, long enough to turn round, raise a light or run to the others. */
    private void warn() {
        ServerPlayer p = victim;
        if (p == null || !vulnerable(p)) {
            slipAway();
            return;
        }
        face(p.position().subtract(position()), 8);
        if (since == tuning().ticks("warning_s") / 2) {
            say("reveal", 1.8F);
        }
        if (since >= tuning().ticks("warning_s")) {
            say("alert", 1.6F);
            become(Mind.CHARGE);
        }
    }

    private void charge() {
        ServerPlayer p = victim;
        if (p == null || !Senses.isPrey(p) || TrainPhysics.ride(p).carriage >= 0 || !loose() && company(p, 6) || since > tuning().ticks("charge_s")) {
            slipAway(); // out of reach, out of breath, or no longer alone
            return;
        }
        if (inReach(p, tuning().get("reach"))) {
            strikeIn = 0;
            strike("slash_attack", p);
            return;
        }
        walkTo(p.position(), tuning().speed("chase"));
    }

    private void withdraw() {
        if (performing("retreat_vanish")) {
            return;
        }
        ServerPlayer p = nearestPlayer(60);
        Vec3 refuge = refuge(p);
        if (refuge != null) {
            walkTo(refuge, tuning().speed("run"));
        } else {
            Vec3 away = p == null ? getLookAngle() : position().subtract(p.position());
            steer(away.multiply(1, 0, 1).normalize().scale(tuning().speed("run")));
        }
        showVeil(1, 0.08F);
        if (veil >= 1) {
            become(Mind.HIDDEN);
        }
    }

    /** The ordered hiding place nearest to it that does not lead past the player. */
    @Nullable
    private Vec3 refuge(@Nullable ServerPlayer from) {
        Vec3 best = null;
        for (String name : order().retreat()) {
            Vec3 at = Anchors.get(name).pos();
            boolean past = from != null && at.distanceToSqr(from.position()) < at.distanceToSqr(position());
            if (!past && (best == null || at.distanceToSqr(position()) < best.distanceToSqr(position()))) {
                best = at;
            }
        }
        return best;
    }

    private boolean inZone(Vec3 at) {
        return order().zone().isEmpty() || Anchors.get(order().zone()).contains(at);
    }

    private void slipAway() {
        if (mind == Mind.WITHDRAW) {
            return;
        }
        quiet = tuning().ticks("quiet_s") + random.nextInt(tuning().ticks("quiet_s"));
        become(Mind.WITHDRAW);
        perform("retreat_vanish", true);
    }

    private void flinch() {
        stopAct();
        become(Mind.WITHDRAW);
        quiet = tuning().ticks("light_fear_s");
        perform("flinch_light", true);
        say("hurt", 1.5F);
    }

    // ------------------------------------------------------------------ judgement

    @Nullable
    private ServerPlayer nearestPlayer(double range) {
        return server().getNearestPlayer(getX(), getY(), getZ(), range, e -> e instanceof ServerPlayer s && Senses.isPrey(s)) instanceof ServerPlayer s ? s : null;
    }

    /** A player whose view rests on it with nothing in between. */
    @Nullable
    private ServerPlayer watcher(double degrees) {
        if (veil > 0.7F) {
            return null;
        }
        Vec3 chest = position().add(0, getBbHeight() * 0.7, 0);
        for (ServerPlayer p : server().players()) {
            if (Senses.isPrey(p) && p.distanceToSqr(this) < 64 * 64 && Senses.inView(p, chest, degrees) && Senses.clear(server(), p, p.getEyePosition(), chest)) {
                return p;
            }
        }
        return null;
    }

    private boolean company(ServerPlayer p, double within) {
        for (ServerPlayer o : server().players()) {
            if (o != p && o.isAlive() && !o.isSpectator() && o.distanceToSqr(p) < within * within) {
                return true;
            }
        }
        return false;
    }

    /** Alone, outside and in the dark; or merely outside, once it has been set loose. */
    boolean vulnerable(ServerPlayer p) {
        return Senses.isPrey(p) && TrainPhysics.ride(p).carriage < 0
            && (loose() || !company(p, tuning().get("isolation")) && Senses.dark(server(), p.blockPosition()));
    }

    @Nullable
    private ServerPlayer pickVictim() {
        ServerPlayer best = null;
        double bestScore = Double.MAX_VALUE;
        for (ServerPlayer p : server().players()) {
            double score = distanceTo(p) + (vulnerable(p) ? 0 : 60) + random.nextInt(20);
            if (Senses.isPrey(p) && distanceTo(p) < 120 && score < bestScore && inZone(p.position())) {
                bestScore = score;
                best = p;
            }
        }
        return best;
    }

    /** A dark place with a view of the player, beside a tree if there is one, and never where anyone is looking. */
    @Nullable
    private Vec3 findPost(ServerPlayer p, double min, double max) {
        Vec3 best = null;
        double bestScore = 0;
        for (int i = 0; i < 14; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double d = Mth.lerp(random.nextDouble(), min, max);
            Vec3 at = Spawning.stand(server(), p.position().add(Math.cos(angle) * d, 1, Math.sin(angle) * d));
            if (at == null || Math.abs(at.y - p.getY()) > 7 || !inZone(at)) {
                continue;
            }
            Vec3 chest = at.add(0, 2.3, 0);
            boolean exposed = false;
            for (ServerPlayer o : server().players()) {
                exposed |= Senses.isPrey(o) && (o.distanceToSqr(at) < min * min * 0.6 || Senses.inView(o, chest, 48));
            }
            if (exposed || !Senses.dark(server(), BlockPos.containing(at.add(0, 0.5, 0))) || !Senses.clear(server(), this, chest, p.getEyePosition())) {
                continue;
            }
            double score = 1 + random.nextDouble() + (besideTree(at) ? 3 : 0);
            if (score > bestScore) {
                bestScore = score;
                best = at;
            }
        }
        return best;
    }

    private boolean besideTree(Vec3 at) {
        BlockPos b = BlockPos.containing(at.add(0, 1.5, 0));
        for (BlockPos q : BlockPos.betweenClosed(b.offset(-2, 0, -2), b.offset(2, 0, 2))) {
            if (level().getBlockState(q).is(BlockTags.LOGS)) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ false sounds

    /** Sounds from where it is not, heard only by the player it has chosen. */
    private void falseSounds() {
        if (--mimicIn > 0 || mind == Mind.WARN || mind == Mind.CHARGE) {
            return;
        }
        mimicIn = tuning().ticks("mimic_s") + random.nextInt(tuning().ticks("mimic_s"));
        ServerPlayer p = victim != null && Senses.isPrey(victim) ? victim : pickVictim();
        if (p == null || TrainPhysics.ride(p).carriage >= 0 && mind == Mind.HIDDEN) {
            return;
        }
        double angle = Math.toRadians(yawOf(position().subtract(p.position())) + 100 + random.nextInt(160));
        double d = 9 + random.nextInt(9);
        Vec3 at = p.getEyePosition().add(-Math.sin(angle) * d, 0, Math.cos(angle) * d);
        String id = random.nextInt(3) == 0 ? "stalker.step" : random.nextBoolean() ? "stalker.mimic" : "mob.stalker_mimic";
        p.connection.send(new ClientboundSoundPacket(Holder.direct(LTSounds.get(id)), SoundSource.HOSTILE, at.x, at.y, at.z, 1.1F,
            0.92F + random.nextFloat() * 0.14F, random.nextLong()));
        if (mind == Mind.WATCH && !performing() && watcher(30) == null) {
            perform("mimic_call", true);
        }
    }

    // ------------------------------------------------------------------ blows

    @Override
    protected boolean land(Player target, double reach, float damage) {
        float most = Math.max(0, target.getHealth() - tuning().f("leaves_health"));
        return super.land(target, reach, Math.min(damage, Math.max(1, most)));
    }

    @Override
    protected void onBeat(String clip, String beat) {
        if (clip.equals("mimic_call") && beat.equals("call") && mind != Mind.WARN) {
            return; // the sound is somewhere else
        }
        super.onBeat(clip, beat);
    }

    @Override
    protected void onActDone(String clip) {
        if (clip.equals("slash_attack")) {
            slipAway();
        }
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!level().isClientSide && veil > 0.8F) {
            return false; // there is nothing there to hit
        }
        boolean hit = super.hurt(source, amount);
        if (hit && isAlive() && amount >= tuning().get("breaks_off_at") && mind != Mind.WITHDRAW) {
            flinch();
        }
        return hit;
    }

    @Override
    protected void onNoise(Vec3 at, float loudness) {
        if (mind == Mind.HIDDEN && loudness > 20) {
            quiet = Math.min(quiet, since + 60); // a loud place is an interesting place
        }
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel) {
            entityData.set(VEIL, 0F);
        }
    }

    @Override
    public boolean isPickable() {
        return super.isPickable() && entityData.get(VEIL) < 0.8F;
    }

    @Override
    public boolean isPushable() {
        return super.isPushable() && entityData.get(VEIL) < 0.8F;
    }

    @Override
    public void playAmbientSound() {} // it is heard only when it means to be

    @Override
    protected String bashClip(String part) {
        return "slash_attack";
    }

    @Override
    protected String chooseLoop() {
        double e = effort();
        return e < 0.2 ? "idle_watch" : e < 3 ? "stalk_slow" : "lunge_sprint";
    }
}
