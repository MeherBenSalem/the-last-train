package com.thelasttrain.creatures;

import com.thelasttrain.creatures.train.TrainField;
import com.thelasttrain.creatures.train.TrainNav;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Fast and restless. It never comes straight at anyone, breaks sideways when aimed at, and leaps from a few blocks away. */
public final class Runner extends Creature {
    private static final List<String> LOOPS = List.of("idle", "sprint", "chase_train", "climb_side", "death");
    private static final TrainField.Traits TRAITS = new TrainField.Traits(true, 7, 5);

    private int weave = 1;
    private int turnIn;
    private int dodgeIn;
    private int leapIn;
    private boolean flying;
    private Vec3 roamTo;

    public Runner(EntityType<? extends Runner> type, Level level) {
        super(type, level);
    }

    @Override
    public String species() {
        return "runner";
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

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        dodgeIn = Math.max(0, dodgeIn - 1);
        leapIn = Math.max(0, leapIn - 1);
        if (flying) {
            strikeInFlight();
        }
    }

    @Override
    protected void think() {
        ServerPlayer p = prey();
        if (p == null) {
            if (heard() != null && carriage() < 0) {
                walkTo(heard(), tuning().speed("run"));
                if (heard().distanceToSqr(position()) < 9) {
                    forgetNoise();
                }
            } else if (!minding()) {
                pace();
            }
            return;
        }
        double d = distanceTo(p);
        if (held() == null) {
            if (inReach(p, tuning().get("reach"))) {
                if (!strike("claw_attack", p)) {
                    backOff(p);
                }
                return;
            }
            boolean level = Math.abs(p.getY() - getY()) < 1.6;
            if (level && leapIn == 0 && onGround() && d > tuning().get("leap_min") && d < tuning().get("leap_max")
                && Senses.reachable(server(), middle(), p.getEyePosition()) && Senses.clear(server(), this, middle(), p.getEyePosition())
                && strike("leap_attack", p)) {
                leapIn = tuning().ticks("leap_pause_s");
                return;
            }
        }
        hunt(p);
    }

    private void pace() {
        if (carriage() >= 0) {
            return;
        }
        if (roamTo == null || tickCount % 70 == getId() % 70) {
            roamTo = position().add(random.nextGaussian() * 6, 0, random.nextGaussian() * 6);
        }
        if (roamTo.subtract(position()).horizontalDistance() > 1) {
            walkTo(roamTo, tuning().speed("walk"));
        }
    }

    /** Between blows it dances away instead of standing in front of the player. */
    private void backOff(ServerPlayer p) {
        Vec3 away = position().subtract(p.position()).multiply(1, 0, 1).normalize();
        steer(away.scale(0.6).add(new Vec3(-away.z, 0, away.x).scale(weave)).normalize().scale(tuning().speed("walk")));
        face(p.position().subtract(position()), 40);
    }

    @Override
    protected void approach(ServerPlayer p) {
        Vec3 to = p.position().subtract(position()).multiply(1, 0, 1);
        double d = to.horizontalDistance();
        if (--turnIn <= 0) {
            weave = -weave;
            turnIn = 9 + random.nextInt(16);
        }
        if (d < 5 || d > 26 || !getNavigation().isDone()) {
            walkTo(p.position(), tuning().speed("run"));
            return;
        }
        if (dodgeIn == 0 && d < 16 && !performing() && onGround() && Senses.inView(p, getEyePosition(), 7)) {
            dodgeIn = tuning().ticks("dodge_pause_s") + random.nextInt(30);
            weave = random.nextBoolean() ? 1 : -1;
            turnIn = 14;
            perform("zig_zag_dodge", false);
            Vec3 across = new Vec3(-to.z / d, 0, to.x / d).scale(weave * 0.52);
            setDeltaMovement(across.x + to.x / d * 0.12, 0.18, across.z + to.z / d * 0.12);
            return;
        }
        double bend = Math.toRadians(d > 12 ? 24 : 40) * weave;
        Vec3 way = to.yRot((float) bend);
        walkTo(position().add(way.scale(Math.min(1, 6 / d))), tuning().speed("run"));
    }

    @Override
    protected void onBeat(String clip, String beat) {
        if (clip.equals("leap_attack")) {
            if (beat.equals("leap") && striking() != null) {
                // Aims where the player is now, so stepping aside after the crouch always works.
                Vec3 to = striking().position().subtract(position());
                double d = to.horizontalDistance();
                double v = Math.min(0.75, d / 11 + 0.12);
                setDeltaMovement(to.x / d * v, 0.36, to.z / d * v);
                face(to, 180);
                setOnGround(false);
                flying = true;
                say("leap", 1.1F);
            } else if (beat.equals("land")) {
                flying = false;
            }
            return;
        }
        super.onBeat(clip, beat);
    }

    private void strikeInFlight() {
        if (striking() == null || !performing("leap_attack")) {
            flying = false;
        } else if (land(striking(), 0.75, damage("leap_damage"))) {
            striking().knockback(0.5, getX() - striking().getX(), getZ() - striking().getZ());
            flying = false;
            setDeltaMovement(getDeltaMovement().scale(-0.25));
        }
    }

    @Override
    protected void steer(Vec3 velocity) {
        if (!flying) {
            super.steer(velocity);
        }
    }

    @Override
    protected void onLeapAboard() {
        say("leap", 1.2F);
    }

    @Override
    protected String bashClip(String part) {
        return "batter";
    }

    @Override
    protected String chooseLoop() {
        if (pinned()) {
            return "climb_side";
        }
        double e = effort();
        return e < 0.4 ? "idle" : pursuit.entry() != null && carriage() < 0 ? "chase_train" : "sprint";
    }
}
