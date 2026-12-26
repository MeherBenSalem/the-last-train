package com.thelasttrain.testing.client;

import com.thelasttrain.interaction.InteractableInfo;
import com.thelasttrain.interaction.client.ClientInteractions;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.testing.nav.PathFinder;
import com.thelasttrain.testing.nav.PathFinder.Move;
import com.thelasttrain.testing.nav.PathFinder.Step;
import com.thelasttrain.testing.nav.Space;
import com.thelasttrain.testing.nav.TrainSpace;
import com.thelasttrain.testing.nav.WorldSpace;
import com.thelasttrain.train.client.ClientTrain;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Hands, feet and eyes of an automated player. Everything goes through the inputs a person has: movement keys, mouse, use, attack, hotbar. */
final class Body {
    enum Nav { IDLE, PLANNING, MOVING, THERE, WAITING, NO_PATH, STUCK }

    private static final int PER_TICK = 1500;

    private final Minecraft mc = Minecraft.getInstance();
    private Nav nav = Nav.IDLE;
    @Nullable
    private Target target;
    private boolean inTrain;
    private PathFinder finder;
    private Space space;
    private List<Step> path = List.of();
    private int index;
    private int replans;
    private int sinceProgress;
    private int shortest;
    private double closest;
    /** Ticks until the way is looked for again, after a search that began in the air or half inside something. */
    private int again;
    private int dizzy;
    private int doorWait;
    private int doorsTried;
    private int nudge;
    private String trouble = "";
    /** Blocks walked by the bot's own feet, for the report. */
    private double walked;
    @Nullable
    private Vec3 before;
    @Nullable
    private Vec3 arrived;

    Nav nav() {
        return nav;
    }

    String trouble() {
        return trouble;
    }

    double walked() {
        return walked;
    }

    static boolean aboard(Player p) {
        return TrainPhysics.ride(p).carriage >= 0;
    }

    static boolean trainMoves() {
        ClientTrain t = ClientTrain.get();
        return t != null && t.speed() > 0.004;
    }

    // ------------------------------------------------------------------ travelling

    void stop() {
        nav = Nav.IDLE;
        target = null;
    }

    void travel(Target to) {
        if (nav != Nav.IDLE && sameAs(to)) {
            if (nav != Nav.THERE || arrived == null || here(mc.player).distanceTo(arrived) < 0.9) {
                return;
            }
        }
        target = to;
        replans = 0;
        again = 0;
        dizzy = 0;
        shortest = Integer.MAX_VALUE;
        plan();
    }

    /** Something that crawls or walks is followed in strides, not planned for anew on every tick. */
    private boolean sameAs(Target to) {
        return target != null && to.name().equals(target.name()) && to.carriage() == target.carriage() && to.stand() == target.stand()
            && to.reach() == target.reach() && to.box().getCenter().distanceTo(target.box().getCenter()) < 0.8;
    }

    static String where(LocalPlayer p) {
        Vec3 l = aboard(p) ? TrainPhysics.localPosition(p) : p.position();
        return String.format(java.util.Locale.ROOT, "%d: %.1f %.1f %.1f", TrainPhysics.ride(p).carriage, l.x, l.y, l.z);
    }

    /** Closed doors that a player can open do not end a path. */
    private boolean passable(int carriage, String part) {
        ClientTrain t = ClientTrain.get();
        if (t == null || t.isOpen(carriage, part) || doorSwitch(carriage, part) != null) {
            return t != null;
        }
        // The server names switches only to players close by. From afar a person walks up to the closed door and tries it.
        return part.startsWith("door_") && mc.player != null && t.pose(carriage).origin().distanceTo(mc.player.position()) > 14;
    }

    @Nullable
    static InteractableInfo doorSwitch(int carriage, String part) {
        if (part.startsWith("door_") || part.equals("hatch") || part.equals("rear_gate")) {
            String id = carriage + "/" + part;
            for (InteractableInfo i : ClientInteractions.all()) {
                if (i.id().equals(id) && i.enabled()) {
                    return i;
                }
            }
        }
        return null;
    }

    private void plan() {
        LocalPlayer p = mc.player;
        ClientTrain t = ClientTrain.get();
        path = List.of();
        index = 0;
        sinceProgress = 0;
        closest = Double.MAX_VALUE;
        boolean aboard = aboard(p);
        if (trainMoves() && target.carriage() >= 0 != aboard) {
            nav = Nav.WAITING; // nobody jumps on or off a moving train without being told to
            trouble = "the train is moving";
            return;
        }
        inTrain = aboard && target.carriage() >= 0;
        TrainSpace train = t == null ? null : new TrainSpace(this::passable);
        if (inTrain) {
            space = train;
            finder = new PathFinder(space, here(p), target.inTrain(train), 40000);
        } else {
            space = new WorldSpace(p.level(), t, this::passable);
            finder = new PathFinder(space, here(p), target.inWorld(p, t, train), 250000);
        }
        nav = Nav.PLANNING;
    }

    /** Feet, in the axes of the current path. */
    private Vec3 here(LocalPlayer p) {
        int c = TrainPhysics.ride(p).carriage;
        return inTrain && c >= 0 ? TrainSpace.toTrain(c, TrainPhysics.localPosition(p)) : p.position();
    }

    private Vec3 world(Vec3 pathPoint) {
        ClientTrain t = ClientTrain.get();
        return inTrain && t != null ? t.pose(TrainSpace.carriageAt(pathPoint.z)).toWorld(TrainSpace.toLocal(pathPoint)) : pathPoint;
    }

    void tick(LocalPlayer p, Input in) {
        Vec3 l = here(p);
        if (before != null && l.distanceTo(before) < 1.5) {
            walked += l.distanceTo(before);
        }
        before = l;
        switch (nav) {
            case WAITING -> {
                if (again > 0) {
                    in.forwardImpulse = 1; // a step to the side, as anybody does who is caught on an edge
                    in.jumping = again > 6 && dizzy % 2 == 0;
                    if (--again == 0) {
                        plan();
                    }
                } else if (!trainMoves() || target.carriage() >= 0 == aboard(p)) {
                    plan();
                }
            }
            case PLANNING -> {
                if (finder.advance(PER_TICK)) {
                    List<Step> found = finder.path();
                    if (found == null && finder.expanded() == 0 && dizzy++ < 8) {
                        again = 10; // knocked into the air by a blow, or standing on an edge
                        nav = Nav.WAITING;
                        trouble = "no footing at " + where(p);
                    } else if (found == null) {
                        List<Step> c = finder.closest();
                        Vec3 end = world(c.getLast().pos());
                        trouble = String.format(java.util.Locale.ROOT, "no way to %s; closest point %.1f %.1f %.1f, %.1f blocks short, %d places tried",
                            target.name(), end.x, end.y, end.z, shortBy(c.getLast().pos()), finder.expanded());
                        nav = Nav.NO_PATH;
                    } else {
                        path = found;
                        index = 0;
                        if (found.size() < shortest - 3) { // new ways are fine as long as they lead closer
                            shortest = found.size();
                            replans = 0;
                        }
                        nav = Nav.MOVING;
                    }
                    finder = null;
                }
            }
            case MOVING -> follow(p, in);
            default -> {}
        }
    }

    private double shortBy(Vec3 at) {
        ClientTrain t = ClientTrain.get();
        Vec3 want = target.box().getCenter();
        Vec3 w = target.carriage() < 0 || t == null ? want : t.pose(target.carriage()).toWorld(want);
        return world(at).add(0, target.stand() ? 0 : PathFinder.EYE, 0).distanceTo(w);
    }

    private void follow(LocalPlayer p, Input in) {
        boolean aboard = aboard(p);
        if (inTrain ? !aboard : trainMoves() && (aboard || target.carriage() >= 0)) {
            plan(); // fell off, or the train set off
            return;
        }
        Vec3 at = here(p);
        while (index < path.size() && passed(at, path.get(index), p)) {
            index++;
            sinceProgress = 0;
            closest = Double.MAX_VALUE;
            doorsTried = 0;
        }
        if (index >= path.size()) {
            nav = Nav.THERE;
            arrived = at;
            return;
        }
        if (openDoor(p, at)) {
            return;
        }
        Step next = path.get(index);
        if (next.move() == Move.WALK && index % 2 == 0) {
            int far = index;
            while (far + 1 < path.size() && far - index < 12 && path.get(far + 1).move() == Move.WALK && straight(at, path.get(far + 1).pos())) {
                far++;
            }
            index = far;
            next = path.get(index);
        }
        Vec3 d = world(next.pos()).subtract(p.position());
        double flat = d.horizontalDistance();
        double left = flat + Math.abs(d.y);
        if (left < closest - 0.04) {
            closest = left;
            sinceProgress = 0;
        } else if (++sinceProgress > 30) {
            sinceProgress = 0;
            closest = Double.MAX_VALUE;
            if (++replans > 6) {
                trouble = String.format(java.util.Locale.ROOT, "stuck on the way to %s at %.1f %.1f %.1f, next step %s %.1f %.1f %.1f", target.name(),
                    p.getX(), p.getY(), p.getZ(), next.move(), world(next.pos()).x, world(next.pos()).y, world(next.pos()).z);
                nav = Nav.STUCK;
            } else {
                nudge = 8;
                plan();
            }
            return;
        }
        if (flat > 0.06) {
            p.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
        }
        p.setXRot(0);
        boolean climbing = next.move() == Move.CLIMB;
        double above = next.pos().y - at.y;
        if (flat > (climbing ? 0.18 : 0.06)) {
            in.forwardImpulse = 1;
            in.up = true;
        }
        if (climbing) {
            in.jumping = above > 0.1;
        } else if (next.move() == Move.JUMP) {
            in.jumping = p.onGround() && above > 0.6 && flat < 1.1 || p.onClimbable();
        } else if (next.move() == Move.LEAP) {
            p.setSprinting(true);
            in.jumping = p.onGround();
        } else if (p.onClimbable() && above > -0.3) {
            in.jumping = true; // stepping off the top of a ladder
        } else if (nudge > 0) {
            nudge--;
            in.jumping = true;
        }
        boolean longWay = path.size() - index > 8;
        if (next.move() == Move.WALK && longWay && !inTrain) {
            p.setSprinting(true);
        }
    }

    private boolean passed(Vec3 at, Step s, LocalPlayer p) {
        double flat = at.subtract(s.pos()).horizontalDistance();
        double dy = Math.abs(at.y - s.pos().y);
        return switch (s.move()) {
            case CLIMB -> flat < 0.35 && dy < 0.3;
            case JUMP, LEAP, DROP -> flat < 0.45 && dy < 0.3 && (p.onGround() || p.onClimbable() || sinceProgress > 8); // on a ladder nobody ever stands on the ground
            case WALK -> flat < 0.3 && dy < 0.75;
        };
    }

    /** The body can walk the line from {@code a} to {@code b} on level floor. */
    private boolean straight(Vec3 a, Vec3 b) {
        if (Math.abs(a.y - b.y) > 0.06) {
            return false;
        }
        double n = Math.ceil(a.subtract(b).horizontalDistance() / 0.25);
        for (int i = 1; i <= n; i++) {
            Vec3 q = a.lerp(b, i / n);
            AABB body = new AABB(q.x - 0.32, b.y + 0.01, q.z - 0.32, q.x + 0.32, b.y + 1.8, q.z + 0.32);
            double fall = space.drop(body, 0.3);
            if (!space.free(body) || fall < 0 || fall > 0.1) {
                return false;
            }
        }
        return true;
    }

    /** Opens a closed door in the way. Returns true while busy with it. */
    private boolean openDoor(LocalPlayer p, Vec3 at) {
        if (doorWait > 0) {
            doorWait--;
            if (doorWait > 12) {
                return true;
            }
            release();
        }
        ClientTrain t = ClientTrain.get();
        Vec3 next = path.get(Math.min(index + 1, path.size() - 1)).pos();
        for (int c = 0; t != null && c < t.carriages(); c++) {
            Vec3 a = inTrain ? at.add(0, 0, TrainSpace.PITCH * c) : t.pose(c).toLocal(p.position());
            Vec3 b = inTrain ? next.add(0, 0, TrainSpace.PITCH * c) : t.pose(c).toLocal(next);
            for (var e : t.def(c).dynamic.entrySet()) {
                InteractableInfo handle = t.isOpen(c, e.getKey()) ? null : doorSwitch(c, e.getKey());
                if (handle == null) {
                    continue;
                }
                for (AABB door : e.getValue()) {
                    AABB grown = door.inflate(0.45, 0, 0.45);
                    boolean ahead = grown.contains(a.add(0, 1, 0)) || grown.clip(a.add(0, 1, 0), b.add(0, 1, 0)).isPresent();
                    if (ahead && doorsTried < 4) {
                        doorsTried++;
                        look(p, ClientInteractions.centre(handle, 1));
                        tapUse(handle.holdTicks() > 0);
                        doorWait = 30;
                        return true;
                    }
                }
            }
        }
        if (!inTrain) {
            for (int up = 0; up < 2; up++) {
                BlockPos pos = BlockPos.containing(next.x, next.y + up + 0.1, next.z);
                BlockState s = p.level().getBlockState(pos);
                if (WorldSpace.handDoor(s) && !s.getValue(DoorBlock.OPEN) && p.getEyePosition().distanceTo(pos.getCenter()) < 3 && doorsTried < 4) {
                    doorsTried++;
                    look(p, pos.getCenter());
                    mc.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, new BlockHitResult(pos.getCenter(), Direction.UP, pos, false));
                    p.swing(InteractionHand.MAIN_HAND);
                    doorWait = 16;
                    return true;
                }
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ eyes and hands

    static void look(LocalPlayer p, @Nullable Vec3 at) {
        if (at != null) {
            p.lookAt(EntityAnchorArgument.Anchor.EYES, at);
        }
    }

    /** Presses the use key once, or keeps it down until {@link #release}. */
    void tapUse(boolean keep) {
        KeyMapping.click(mc.options.keyUse.getKey());
        mc.options.keyUse.setDown(keep);
    }

    void release() {
        mc.options.keyUse.setDown(false);
        mc.options.keyAttack.setDown(false);
    }

    void tapAttack() {
        KeyMapping.click(mc.options.keyAttack.getKey());
    }

    static String id(ItemStack s) {
        return s.isEmpty() ? "" : net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
    }

    static int count(LocalPlayer p, String item) {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            n += id(p.getInventory().getItem(i)).equals(item) ? p.getInventory().getItem(i).getCount() : 0;
        }
        return n;
    }

    /** Takes an item into the hand, moving it to the hotbar when needed. Returns true once it is held. */
    boolean hold(LocalPlayer p, String item) {
        for (int i = 0; i < 9; i++) {
            if (id(p.getInventory().getItem(i)).equals(item)) {
                p.getInventory().selected = i;
                return true;
            }
        }
        for (int i = 9; i < 36; i++) {
            if (id(p.getInventory().getItem(i)).equals(item)) {
                mc.gameMode.handleInventoryMouseClick(p.inventoryMenu.containerId, i, Mth.clamp(p.getInventory().selected, 0, 8), ClickType.SWAP, p);
                return false;
            }
        }
        return false;
    }
}
