package com.thelasttrain.creatures;

import com.thelasttrain.creatures.train.TrainField;
import com.thelasttrain.creatures.train.TrainNav;
import com.thelasttrain.creatures.train.TrainNav.Area;
import com.thelasttrain.creatures.train.TrainNav.Node;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Low, patient and at home on any surface. It waits under things, hangs at windows and goes for whoever is not looking. */
public final class Crawler extends Creature {
    private static final List<String> LOOPS = List.of("idle_crouch", "crawl", "scurry_fast", "climb_vertical", "hang_window", "hide_ambush", "death");
    private static final TrainField.Traits TRAITS = new TrainField.Traits(true, 14, 4);

    private int peek;
    private int leapIn;
    private boolean flying;
    private int frozen;
    private boolean sprung;

    public Crawler(EntityType<? extends Crawler> type, Level level) {
        super(type, level);
    }

    @Override
    public String species() {
        return "crawler";
    }

    @Override
    protected List<String> loops() {
        return LOOPS;
    }

    @Override
    protected TrainNav.Body body() {
        return TrainNav.Body.LOW;
    }

    @Override
    protected TrainField.Traits traits() {
        return TRAITS;
    }

    /** On the hull the body hangs upright, so the target is as tall as it looks. */
    @Override
    public EntityDimensions getDefaultDimensions(Pose pose) {
        EntityDimensions d = super.getDefaultDimensions(pose);
        Hold h = level() == null || !isAddedToLevel() ? Hold.UPRIGHT : hold();
        return h == Hold.LEFT_HULL || h == Hold.RIGHT_HULL ? EntityDimensions.fixed(0.75F, 1.35F) : d;
    }

    @Override
    public void onSyncedDataUpdated(net.minecraft.network.syncher.EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (isAddedToLevel()) {
            refreshDimensions();
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        leapIn = Math.max(0, leapIn - 1);
        if (flying) {
            if (striking() == null || !performing("lunge_bite")) {
                flying = false;
            } else if (land(striking(), 0.8, damage("damage"))) {
                flying = false;
                setDeltaMovement(getDeltaMovement().scale(-0.3));
            }
        }
    }

    @Override
    protected void think() {
        ServerPlayer p = prey();
        if (order().is(Order.Kind.HIDE) && !sprung) {
            lieInWait(p);
            return;
        }
        if (p == null) {
            if (heard() != null && carriage() < 0) {
                walkTo(heard(), tuning().speed("walk"));
                if (heard().distanceToSqr(position()) < 5) {
                    forgetNoise();
                }
            } else {
                minding();
            }
            return;
        }
        if (held() != null && held().area == Area.WINDOW && lookIn(p)) {
            return;
        }
        double d = distanceTo(p);
        if (held() == null && onGround() && leapIn == 0 && d < tuning().get("lunge_range") && Math.abs(p.getY() - getY()) < 1.8
            && Senses.reachable(server(), middle(), p.position().add(0, 0.9, 0)) && strike("lunge_bite", p)) {
            leapIn = tuning().ticks("lunge_pause_s");
            return;
        }
        // Seen from afar it stops dead and flattens; it moves again as soon as the player looks elsewhere.
        if (carriage() < 0 && d > 5 && d < 18 && frozen < 50 && Senses.inView(p, position(), 14)) {
            frozen++;
            return;
        }
        frozen = Math.max(0, frozen - 1);
        if (d < 1.6 && held() == null) {
            slink(p);
            return;
        }
        hunt(p);
    }

    private void lieInWait(ServerPlayer p) {
        if (p != null && distanceTo(p) < tuning().get("ambush_range")) {
            // It rattles first, then comes out.
            if (++peek == 1) {
                say("hiss", 1.1F);
            } else if (peek > tuning().ticks("ambush_warning_s")) {
                sprung = true;
                say("alert", 1.2F);
            }
        } else {
            peek = 0;
        }
    }

    /** Hangs outside the window for a while before it breaks or climbs in. Returns true while it only watches. */
    private boolean lookIn(ServerPlayer p) {
        if (peek == 0) {
            say("hiss", 0.9F);
        }
        peek++;
        int patience = tuning().ticks("window_wait_s") + (getId() * 13 & 31);
        return peek < (Senses.inView(p, getEyePosition(), 25) ? patience * 2 : patience);
    }

    @Override
    protected void onHold(Node at) {
        if (at.area == Area.WINDOW) {
            peek = 0;
        }
    }

    /** Between bites it circles low instead of standing under the player's feet. */
    private void slink(ServerPlayer p) {
        Vec3 away = position().subtract(p.position()).multiply(1, 0, 1);
        away = away.horizontalDistance() < 0.1 ? new Vec3(1, 0, 0) : away.normalize();
        double turn = (getId() & 1) == 0 ? 1 : -1;
        steer(away.add(new Vec3(-away.z, 0, away.x).scale(turn)).normalize().scale(tuning().speed("walk") * 1.4));
    }

    @Override
    protected void approach(ServerPlayer p) {
        double d = distanceTo(p);
        if (d > 4 && d < 14 && Senses.inView(p, position(), 50)) {
            // Curves round to come from outside the player's view.
            Vec3 to = p.position().subtract(position());
            Vec3 view = p.getViewVector(1);
            double turn = Math.signum(view.x * to.z - view.z * to.x);
            Vec3 way = to.yRot((float) (turn == 0 ? 0.9 : 0.9 * turn));
            walkTo(position().add(way.multiply(1, 0, 1).normalize().scale(4)), tuning().speed("run"));
            return;
        }
        walkTo(p.position(), tuning().speed("run"));
    }

    @Override
    protected void onBeat(String clip, String beat) {
        if (clip.equals("lunge_bite")) {
            if (beat.equals("leap") && striking() != null) {
                Vec3 to = striking().position().subtract(position());
                double d = Math.max(0.3, to.horizontalDistance());
                double v = Math.min(0.55, d / 8 + 0.08);
                setDeltaMovement(to.x / d * v, 0.24, to.z / d * v);
                face(to, 180);
                setOnGround(false);
                flying = true;
            } else if (beat.equals("land")) {
                flying = false;
            }
            return;
        }
        super.onBeat(clip, beat);
    }

    @Override
    protected void steer(Vec3 velocity) {
        if (!flying) {
            super.steer(velocity);
        }
    }

    @Override
    protected void onLeapAboard() {
        say("skitter", 1);
    }

    @Override
    protected String bashClip(String part) {
        return "claw_window";
    }

    @Override
    protected String chooseLoop() {
        if (order().is(Order.Kind.HIDE) && !sprung) {
            return "hide_ambush";
        }
        if (pinned()) {
            return held() != null && held().area == Area.WINDOW ? "hang_window" : hold() == Hold.UPRIGHT ? "crawl" : "climb_vertical";
        }
        double e = effort();
        return e < 0.2 ? frozen > 0 && prey() != null ? "hide_ambush" : "idle_crouch" : e < 3 ? "crawl" : "scurry_fast";
    }
}
