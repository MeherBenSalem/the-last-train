package com.thelasttrain.creatures;

import com.thelasttrain.creatures.train.TrainField;
import com.thelasttrain.creatures.train.TrainNav;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** The common infected: slow to notice, drawn by noise, dangerous in numbers. */
public final class Infected extends Creature {
    private static final List<String> LOOPS = List.of("idle", "walk", "run", "climb", "watch_rooftop", "death");
    static final List<String> LOOKS = List.of("depot_worker", "civilian", "hazmat");
    private static final TrainField.Traits TRAITS = new TrainField.Traits(false, 5, 8);

    private int roamIn;
    private Vec3 roamTo;

    public Infected(EntityType<? extends Infected> type, Level level) {
        super(type, level);
    }

    @Override
    public String species() {
        return "infected";
    }

    @Override
    protected List<String> loops() {
        return LOOPS;
    }

    @Override
    protected List<String> looks() {
        return LOOKS;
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
    protected void think() {
        if (order().is(Order.Kind.WATCH)) {
            ServerPlayer p = server().getNearestPlayer(this, 90) instanceof ServerPlayer s ? s : null;
            if (p != null) {
                face(p.position().subtract(position()), 3);
            }
            return;
        }
        ServerPlayer p = prey();
        if (p != null) {
            if (held() == null && inReach(p, tuning().get("reach"))) {
                if (!strike("attack_swipe", p)) {
                    face(p.position().subtract(position()), 15);
                }
            } else {
                hunt(p);
            }
        } else if (heard() != null) {
            investigate();
        } else if (!minding()) {
            roam();
        }
    }

    private void investigate() {
        if (carriage() >= 0 || heard().distanceToSqr(position()) < 6) {
            forgetNoise();
            return;
        }
        walkTo(heard(), tuning().speed("walk") * 1.4);
    }

    /** Shuffles towards others of its kind, so that loners become groups. */
    private void roam() {
        if (carriage() >= 0) {
            return;
        }
        if (--roamIn <= 0) {
            roamIn = 80 + random.nextInt(140);
            Vec3 to = position().add(random.nextGaussian() * 5, 0, random.nextGaussian() * 5);
            double best = 18 * 18;
            for (Creature c : population().creatures()) {
                double d = c.distanceToSqr(this);
                if (c instanceof Infected && c != this && d < best && d > 9) {
                    best = d;
                    to = c.position().add(position().subtract(c.position()).normalize().scale(1.8));
                }
            }
            roamTo = random.nextInt(3) == 0 ? null : to;
        }
        if (roamTo != null && roamTo.subtract(position()).horizontalDistance() > 0.8) {
            walkTo(roamTo, tuning().speed("walk"));
        }
    }

    /** A player who keeps moving is chased; one who stands still is surrounded. */
    @Override
    protected void approach(ServerPlayer p) {
        double d = distanceTo(p);
        int[] ring = population().placeInRing(this, p);
        if (population().standingFor(p) > 30 && ring[1] >= 3 && d < 11) {
            double angle = Math.PI * 2 * ring[0] / ring[1] + (p.getId() % 7);
            double radius = strikeIn > 0 && d < 4 ? 2.7 : 1.3;
            Vec3 place = p.position().add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
            // Go round the player, not through them.
            Vec3 way = place.subtract(position());
            Vec3 in = p.position().subtract(position());
            if (d < 5 && way.horizontalDistance() > 2 && way.normalize().dot(in.normalize()) > 0.8) {
                Vec3 round = new Vec3(-in.z, 0, in.x).normalize().scale((getId() & 1) == 0 ? 2.5 : -2.5);
                place = position().add(round).add(way.normalize());
            }
            walkTo(place, d > 5 ? tuning().speed("run") : tuning().speed("walk") * 1.5);
            if (d < 5) {
                face(in, 30);
            }
            return;
        }
        walkTo(p.position(), tuning().speed("run"));
    }

    @Override
    protected void onNotice(ServerPlayer p) {
        if (!order().is(Order.Kind.WATCH) && held() == null && !performing() && population().mayScream()) {
            perform("alert_scream", true);
        }
    }

    @Override
    protected void onNoise(Vec3 at, float loudness) {
        if (prey() == null && loudness > 40 && held() == null && !performing() && population().mayScream()) {
            perform("alert_scream", true);
        }
    }

    @Override
    protected void onBeat(String clip, String beat) {
        if (beat.equals("scream")) {
            say("alert", 1.6F);
            for (Creature c : population().creatures()) {
                if (c instanceof Infected && c.prey() == null && prey() != null && c.distanceToSqr(this) < 26 * 26 && !c.order().is(Order.Kind.WATCH)) {
                    c.setPrey(prey());
                }
            }
        } else {
            super.onBeat(clip, beat);
        }
    }

    @Override
    protected String bashClip(String part) {
        return "attack_door_bash";
    }

    @Override
    protected String chooseLoop() {
        if (order().is(Order.Kind.WATCH)) {
            return "watch_rooftop";
        }
        if (pinned()) {
            return "climb";
        }
        double e = effort();
        return e < 0.25 ? "idle" : e < 2.7 ? "walk" : "run";
    }
}
