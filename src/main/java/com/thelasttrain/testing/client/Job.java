package com.thelasttrain.testing.client;

import com.google.gson.JsonObject;
import com.thelasttrain.combat.client.WeaponInput;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.interaction.InteractableInfo;
import com.thelasttrain.interaction.client.ClientInteractions;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.client.ClientTrain;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.ClientHooks;

/** Something a bot is busy with. Runs once a tick until it is no longer {@link State#BUSY}. */
abstract class Job {
    enum State { BUSY, DONE, FAILED }

    /** Why it failed, or what it waits for. */
    String note = "";

    abstract State tick(LocalPlayer p, Body body, Input in);

    /** Something more urgent came up. The job may be continued or thrown away afterwards. */
    void interrupted() {}

    /** Where the server should put the bot when it cannot get there itself. */
    @Nullable
    Target wanted() {
        return null;
    }

    @Nullable
    static InteractableInfo find(String id) {
        InteractableInfo choice = null;
        for (InteractableInfo i : ClientInteractions.all()) {
            if (i.id().equals(id)) {
                return i;
            }
            if (choice == null && i.id().startsWith(id + "#") && i.enabled()) {
                choice = i; // the first of several uses at one place
            }
        }
        return choice;
    }

    /** Holds a medical kit until the wound is dressed. */
    static final class Heal extends Job {
        static final String KIT = "medical_kit";
        private int held;

        /** Below half and with a kit in the pack. */
        static boolean needed(LocalPlayer p) {
            return p.getHealth() < p.getMaxHealth() / 2 && Body.count(p, KIT) > 0;
        }

        @Override
        State tick(LocalPlayer p, Body body, Input in) {
            body.stop();
            if (held == 0 && !body.hold(p, KIT)) {
                return State.BUSY;
            }
            p.setXRot(80); // at oneself, not at a hurt teammate
            if (held++ == 2) {
                body.tapUse(true);
            }
            if (p.getHealth() > p.getMaxHealth() / 2 || held > 100) {
                body.release();
                note = "the kit did not help";
                return held > 100 ? State.FAILED : State.DONE;
            }
            return State.BUSY;
        }

        @Override
        public String toString() {
            return "use a medical kit";
        }
    }

    /** Walks up to something and uses it like a person: look at it, wait for the prompt, press or hold. */
    static final class Use extends Job {
        final String id;
        @Nullable
        private final String item;
        private int absent;
        private int aiming;
        private int pressed = -1;
        private int attempts;
        private double reach = 2.6;
        /** Not a failure when it cannot be used any more. */
        boolean optional;

        Use(String id, @Nullable String item) {
            this.id = id;
            this.item = item;
        }

        /** The same from close by, for a hold that ended without an effect. */
        Use(String id, double reach) {
            this(id, (String) null);
            this.reach = reach;
        }

        @Override
        State tick(LocalPlayer p, Body body, Input in) {
            InteractableInfo i = find(id);
            if (i == null || !i.enabled()) {
                body.release();
                if (pressed >= 0) {
                    return State.DONE; // it went away because it was used
                }
                note = i == null ? "not offered" : "not enabled";
                if (optional && ++absent > 60) {
                    return State.DONE; // somebody has done it already
                }
                if (++absent > 600) {
                    note += " for 30 s";
                    return State.FAILED;
                }
                return State.BUSY;
            }
            absent = 0;
            if (item != null && !body.hold(p, item) && pressed < 0) {
                if (Body.count(p, item) == 0) {
                    note = "lost the " + item;
                    return State.FAILED;
                }
                return State.BUSY;
            }
            if (pressed >= 0) {
                Body.look(p, ClientInteractions.centre(i, 1));
                pressed++;
                boolean finished = pressed > i.holdTicks() + (i.holdTicks() == 0 ? 3 : 8);
                boolean broken = i.holdTicks() > 0 && pressed > 12 && ClientInteractions.progress() == 0;
                if (finished) {
                    body.release();
                    return State.DONE;
                }
                if (broken) {
                    body.release();
                    pressed = -1;
                    note = "the hold was refused or interrupted";
                    return ++attempts > 4 ? State.FAILED : State.BUSY;
                }
                return State.BUSY;
            }
            body.travel(Target.use(i, reach));
            switch (body.nav()) {
                case NO_PATH, STUCK -> {
                    note = body.trouble();
                    return State.FAILED;
                }
                case THERE -> {
                    aiming++;
                    Body.look(p, aim(i, aiming));
                    InteractableInfo f = ClientInteractions.focused();
                    if (aiming > 4 && f != null && f.id().equals(i.id())) {
                        body.tapUse(i.holdTicks() > 0);
                        pressed = 0;
                        aiming = 0;
                    } else if (aiming > 70) {
                        aiming = 0;
                        reach -= 0.6;
                        note = "cannot get it under the crosshair" + (f == null ? "" : "; " + f.id() + " is in the way");
                        if (reach < 1.2) {
                            return State.FAILED;
                        }
                    }
                }
                default -> aiming = 0;
            }
            return State.BUSY;
        }

        /** The centre first, then points towards the corners, for things partly covered by something else. */
        private static Vec3 aim(InteractableInfo i, int t) {
            Vec3 c = i.box().getCenter();
            if (t > 20) {
                int k = t / 7 % 8;
                c = c.add(((k & 1) * 2 - 1) * i.box().getXsize() * 0.35, ((k >> 1 & 1) * 2 - 1) * i.box().getYsize() * 0.35,
                    ((k >> 2 & 1) * 2 - 1) * i.box().getZsize() * 0.35);
            }
            ClientTrain train = ClientTrain.get();
            return i.carriage() < 0 || train == null ? c : train.pose(i.carriage()).toWorld(c);
        }

        @Override
        void interrupted() {
            pressed = -1;
            aiming = 0;
        }

        @Override
        Target wanted() {
            InteractableInfo i = find(id);
            return i == null ? null : Target.use(i, 2.6);
        }

        @Override
        public String toString() {
            return "use " + id + (item == null ? "" : " with " + item);
        }
    }

    /** In an open container: moves one stack of the item over with a shift-click and closes it. False when none is open. */
    static boolean takeFromMenu(LocalPlayer p, String item) {
        if (p.containerMenu == p.inventoryMenu) {
            return false;
        }
        for (Slot s : p.containerMenu.slots) {
            if (!(s.container instanceof Inventory) && Body.id(s.getItem()).equals(item)) {
                Minecraft.getInstance().gameMode.handleInventoryMouseClick(p.containerMenu.containerId, s.index, 0, ClickType.QUICK_MOVE, p);
                break;
            }
        }
        p.closeContainer();
        return true;
    }

    /** Gets a number of an item from a station, whether it hands things out or opens a container. */
    static final class Take extends Job {
        private final String item;
        private final String[] sources;
        private String from;
        private int source;
        private final int count;
        private Use use;
        private int goes;
        private int look;
        /** Go there and look into it even with such an item in the pocket already. */
        boolean visit;

        Take(String item, String from, int count) {
            this.item = item;
            this.sources = from.split("\\|");
            this.from = sources[0];
            this.count = count;
        }

        @Override
        State tick(LocalPlayer p, Body body, Input in) {
            if (takeFromMenu(p, item)) {
                look = Math.max(look, 20); // somebody else may have been faster, and only the server knows
            }
            if (look > 0) {
                look--; // the server's answer takes a moment
                return State.BUSY;
            }
            if (visit ? goes > 0 && use == null : Body.count(p, item) >= count) {
                return State.DONE;
            }
            if (use == null) {
                if (++goes > count + 3) {
                    note = "used " + from + " " + (goes - 1) + " times and still has " + Body.count(p, item) + " of " + count + " " + item;
                    if (++source < sources.length) { // a person would look elsewhere, but the report must say that the first place was empty
                        CrewBot.say("source empty", from + " gave no " + item + ", trying " + sources[source]);
                        from = sources[source];
                        goes = 0;
                        return State.BUSY;
                    }
                    return State.FAILED;
                }
                use = new Use(from, null);
            }
            State s = use.tick(p, body, in);
            note = use.note;
            if (s == State.DONE) {
                use = null;
                look = 30;
                return State.BUSY;
            }
            return s;
        }

        @Override
        void interrupted() {
            if (use != null) {
                use.interrupted();
            }
        }

        @Override
        Target wanted() {
            return use == null ? null : use.wanted();
        }

        @Override
        public String toString() {
            return "take " + count + " " + item + " from " + from;
        }
    }

    /** Fetches an item from a station and uses it somewhere. */
    static final class Carry extends Job {
        private final String item;
        private final String from;
        private final String to;
        private Job now;
        private int trips;

        Carry(String item, String from, String to) {
            this.item = item;
            this.from = from;
            this.to = to;
        }

        @Override
        State tick(LocalPlayer p, Body body, Input in) {
            if (now == null) {
                now = Body.count(p, item) > 0 ? new Use(to, item) : new Take(item, from, 1);
            }
            State s = now.tick(p, body, in);
            note = now.note;
            if (s == State.DONE && now instanceof Take || s == State.FAILED && now instanceof Use && Body.count(p, item) == 0) {
                now = null; // on to the second half, or back for another one after losing it on the way
                return ++trips > 8 ? State.FAILED : State.BUSY;
            }
            return s;
        }

        @Override
        void interrupted() {
            if (now != null) {
                now.interrupted();
            }
        }

        @Override
        Target wanted() {
            return now == null ? null : now.wanted();
        }

        @Override
        public String toString() {
            return "carry " + item + " from " + from + " to " + to + (now == null ? "" : " (" + now + ")");
        }
    }

    /** Goes to a place and stays. */
    static final class Go extends Job {
        private final Target to;

        Go(Target to) {
            this.to = to;
        }

        static Go anchor(String name, double radius) {
            Anchors.Anchor a = Anchors.get(name);
            Vec3 p = a.box() == null ? a.pos() : a.box().getBottomCenter();
            return new Go(Target.spot(name, -1, p, radius));
        }

        @Override
        State tick(LocalPlayer p, Body body, Input in) {
            body.travel(to);
            note = body.trouble();
            return switch (body.nav()) {
                case THERE -> State.DONE;
                case NO_PATH, STUCK -> State.FAILED;
                default -> State.BUSY;
            };
        }

        @Override
        Target wanted() {
            return to;
        }

        @Override
        public String toString() {
            return "go to " + to.name();
        }
    }

    /** Stays beside a machine that runs only while somebody is there, and keeps whatever comes away from it. */
    static final class Guard extends Job {
        private final Target place;
        private final double radius;
        private int left;
        @Nullable
        private Fight fight;

        Guard(String anchor, double radius, int ticks) {
            Anchors.Anchor a = Anchors.get(anchor);
            place = Target.spot(anchor, -1, a.box() == null ? a.pos() : a.box().getBottomCenter(), radius);
            this.radius = radius;
            left = ticks;
        }

        @Override
        State tick(LocalPlayer p, Body body, Input in) {
            if (--left <= 0) {
                return State.DONE;
            }
            if (fight == null && Fight.nearest(p, 5) != null) {
                fight = new Fight(6);
            }
            if (fight != null) {
                if (fight.tick(p, body, in) != State.BUSY) {
                    fight = null;
                }
                return State.BUSY;
            }
            body.travel(place);
            note = body.trouble();
            return body.nav() == Body.Nav.NO_PATH || body.nav() == Body.Nav.STUCK ? State.FAILED : State.BUSY;
        }

        @Override
        Target wanted() {
            return place;
        }

        @Override
        public String toString() {
            return "guard " + place.name() + " within " + Math.round(radius);
        }
    }

    /** What is worth a bullet from the train: an open weak point first, then the nearest creature in sight. */
    @Nullable
    static Vec3 mark(LocalPlayer p, double range) {
        Vec3 best = null;
        for (net.minecraft.world.entity.Entity e : p.clientLevel.entitiesForRendering()) {
            if (!(e instanceof com.thelasttrain.combat.HitZones z) || e.distanceTo(p) > range + 40) {
                continue;
            }
            double yaw = Math.toRadians(e instanceof net.minecraft.world.entity.LivingEntity l ? l.yBodyRot : e.getYRot());
            for (com.thelasttrain.combat.HitZones.Zone zone : z.hitZones()) {
                if (!zone.name().startsWith("wp_") || zone.damage() < 1) {
                    continue;
                }
                Vec3 c = zone.box().getCenter();
                Vec3 at = e.position().add(c.x * Math.cos(yaw) - c.z * Math.sin(yaw), c.y, c.x * Math.sin(yaw) + c.z * Math.cos(yaw));
                if (at.distanceTo(p.getEyePosition()) < range && Fight.sees(p, at)
                    && (best == null || p.getEyePosition().distanceToSqr(at) < p.getEyePosition().distanceToSqr(best))) {
                    best = at;
                    weak = zone.name();
                }
            }
        }
        if (best == null) {
            weak = "";
            net.minecraft.world.entity.LivingEntity foe = p.level().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                    p.getBoundingBox().inflate(range), e -> Fight.foe(e) && e.isAlive() && !(e instanceof com.thelasttrain.combat.HitZones)
                        && Fight.sees(p, e.getBoundingBox().getCenter())).stream()
                .min(java.util.Comparator.comparingDouble(p::distanceToSqr)).orElse(null);
            best = foe == null ? null : foe.getBoundingBox().getCenter();
        }
        return best;
    }

    /** Weak point that {@link #mark} chose last, or empty. */
    private static String weak = "";

    /** Shoots from a fixed place aboard: with the rifle, or with the mounted gun, which is left at the end by sneaking. */
    static final class Shoot extends Job {
        private final Target place;
        private final boolean turret;
        private int left;
        private int shots;
        private int weakShots;
        private int tries;
        private int pause;
        private int leaving;
        private boolean wasAtTheGun;
        @Nullable
        private Use mount;
        /** Beside the mounted gun, on the roof of the last carriage. */
        private static final Target ROOF = Target.spot("the roof beside the mounted gun", 3, new Vec3(0, 4.6, 0.6), 1.3);

        Shoot(Target place, boolean turret, int ticks) {
            this.place = place;
            this.turret = turret;
            left = ticks;
        }

        @Override
        State tick(LocalPlayer p, Body body, Input in) {
            boolean manning = com.thelasttrain.combat.client.TurretView.manning();
            if (--left <= 0) {
                if (turret && manning) {
                    in.shiftKeyDown = left % 10 > -5;
                    note = "sneaking does not leave the gun";
                    return ++leaving > 100 ? State.FAILED : State.BUSY;
                }
                if (leaving > 0) {
                    CrewBot.say("left the gun", "by sneaking, after " + leaving + " ticks, now at " + Body.where(p));
                }
                CrewBot.say("shots", shots + " at targets, " + weakShots + " of them at open weak points, " + (turret ? "with the mounted gun" : "by hand"));
                return State.DONE;
            }
            if (turret && !manning) {
                if (--pause > 0) {
                    return State.BUSY;
                }
                if (wasAtTheGun) {
                    wasAtTheGun = false;
                    CrewBot.say("put off the gun", "without sneaking, now at " + Body.where(p));
                }
                if (mount == null) {
                    body.travel(ROOF); // the seat is refused from below
                    if (body.nav() == Body.Nav.NO_PATH || body.nav() == Body.Nav.STUCK) {
                        note = body.trouble();
                        return State.FAILED;
                    }
                    if (body.nav() != Body.Nav.THERE) {
                        return State.BUSY;
                    }
                    if (++tries > 4) {
                        note = "used the mounted gun " + (tries - 1) + " times and does not stand at it";
                        return State.FAILED;
                    }
                    mount = new Use("3/turret_seat", null);
                }
                State s = mount.tick(p, body, in);
                note = mount.note;
                if (s == State.DONE) {
                    mount = null;
                    pause = 20;
                }
                return s == State.FAILED ? s : State.BUSY;
            }
            if (turret && !wasAtTheGun) {
                wasAtTheGun = true;
                tries = 0;
                CrewBot.say("at the gun", "now at " + Body.where(p) + ", rounds " + ClientTrain.get().value("3/turret_ammo"));
                CrewBot.picture("at_the_gun");
            }
            if (!turret) {
                String gun = Fight.gun(p);
                if (gun == null) {
                    note = "nothing to shoot with";
                    return State.FAILED;
                }
                body.travel(place);
                if (body.nav() == Body.Nav.NO_PATH || body.nav() == Body.Nav.STUCK) {
                    note = body.trouble();
                    return State.FAILED;
                }
                if (body.nav() != Body.Nav.THERE || !body.hold(p, gun)) {
                    return State.BUSY;
                }
            }
            Vec3 at = mark(p, turret ? 90 : 60);
            if (at != null) {
                Body.look(p, at);
                if (left % 3 == 0) {
                    WeaponInput.pull();
                    shots++;
                    weakShots += weak.isEmpty() ? 0 : 1;
                }
            }
            return State.BUSY;
        }

        @Override
        Target wanted() {
            return turret ? mount == null ? null : mount.wanted() : place;
        }

        @Override
        public String toString() {
            return turret ? "man the turret" : "shoot from " + place.name();
        }
    }

    /** Stays where it is for a while. */
    static final class Wait extends Job {
        private int left;

        Wait(int ticks) {
            left = ticks;
        }

        @Override
        State tick(LocalPlayer p, Body body, Input in) {
            return --left > 0 ? State.BUSY : State.DONE;
        }

        @Override
        public String toString() {
            return "wait";
        }
    }

    /** Drives with the two levers. Waits for the crew, and for a stop brakes along a gentle curve. */
    static final class Drive extends Job {
        private final double to;
        private final boolean stop;
        private final double speed;
        private final boolean together;
        private int pause;
        private int off;

        Drive(double to, boolean stop, double speed, boolean together) {
            this.to = to;
            this.stop = stop;
            this.speed = speed;
            this.together = together;
        }

        static Drive of(JsonObject o) {
            double to = o.get("to").getAsJsonPrimitive().isNumber() ? o.get("to").getAsDouble() : Anchors.get(o.get("to").getAsString()).s();
            return new Drive(to, o.has("stop") && o.get("stop").getAsBoolean(), o.has("speed") ? o.get("speed").getAsDouble() : 30,
                !o.has("together") || o.get("together").getAsBoolean());
        }

        @Override
        State tick(LocalPlayer p, Body body, Input in) {
            ClientTrain t = ClientTrain.get();
            InteractableInfo throttle = find("0/throttle");
            InteractableInfo brake = find("0/brake");
            if (t == null || throttle == null || brake == null) {
                note = "no controls";
                return State.BUSY;
            }
            double left = to - t.s();
            double v = t.speed() * 20;
            if (!stop && left <= 0 || stop && Math.abs(left) < 6 && v < 0.05) {
                if (!stop || t.value("0/brake") > 0.5) {
                    return State.DONE;
                }
            }
            body.travel(Target.use(throttle, 1.9));
            if (body.nav() == Body.Nav.NO_PATH || body.nav() == Body.Nav.STUCK) {
                note = body.trouble();
                return State.FAILED;
            }
            if (body.nav() != Body.Nav.THERE || --pause > 0) {
                return State.BUSY;
            }
            double wish = stop ? Math.min(speed, Math.sqrt(Math.max(0, 2 * 0.9 * (left - 1)))) : speed;
            if (together && v < 0.05 && !everybodyAboard(p)) {
                note = "waiting for the crew";
                wish = 0;
            } else {
                note = String.format(Locale.ROOT, "%.0f blocks to go at %.1f", left, v);
            }
            float th = t.value("0/throttle");
            float br = t.value("0/brake");
            double wantTh = wish < 0.3 || v > wish + 0.4 ? 0 : v < wish - 0.4 ? 1 : th;
            double wantBr = wish < 0.3 ? 1 : v > wish + 0.8 ? 1 : v > wish + 0.3 ? 0.5 : 0;
            if (Math.abs(br - wantBr) > 0.13) {
                turn(p, brake, wantBr > br);
            } else if (Math.abs(th - wantTh) > 0.13) {
                turn(p, throttle, wantTh > th);
            } else {
                off = 0;
            }
            return State.BUSY;
        }

        private void turn(LocalPlayer p, InteractableInfo lever, boolean up) {
            Body.look(p, ClientInteractions.centre(lever, 1));
            InteractableInfo f = ClientInteractions.focused();
            if (f != null && f.id().equals(lever.id())) {
                ClientHooks.onMouseScroll(Minecraft.getInstance().mouseHandler, 0, up ? 1 : -1);
                pause = 6;
                off = 0;
            } else if (++off > 60) {
                note = "cannot aim at " + lever.id() + (f == null ? "" : ", " + f.id() + " is in the way");
            }
        }

        static boolean everybodyAboard(LocalPlayer p) {
            List<AbstractClientPlayer> all = p.clientLevel.players();
            return all.stream().filter(o -> !o.isSpectator()).allMatch(o -> TrainPhysics.ride(o).carriage >= 0)
                && p.connection.getOnlinePlayers().size() <= all.size();
        }

        @Override
        Target wanted() {
            InteractableInfo i = find("0/throttle");
            return i == null ? null : Target.use(i, 1.9);
        }

        @Override
        public String toString() {
            return (stop ? "stop at " : "drive to ") + Math.round(to);
        }
    }
}
