package com.thelasttrain.testing.client;

import com.thelasttrain.combat.Firearm;
import com.thelasttrain.combat.MeleeWeapon;
import com.thelasttrain.combat.client.WeaponInput;
import com.thelasttrain.combat.Rays;
import com.thelasttrain.train.client.ClientTrain;
import java.util.Comparator;
import javax.annotation.Nullable;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Goes for hostile creatures around the player, nearest first, until none is left within the radius. Shoots when it has a gun with rounds
 * and sees the target, and otherwise walks up to it with the best thing in its pockets.
 */
final class Fight extends Job {
    private static final double REACH = 2.6;
    private static final double GUN_RANGE = 28;
    private static final int GIVE_UP = 900;
    private static final int NO_USE = 160;

    private final double radius;
    private int quiet;
    private int lostIn;
    private int withoutHit;
    private float lastHealth;
    /** Creatures that could not be reached, and until when they are left alone. A person does not stand at a wall for ever either. */
    private static final java.util.Map<Integer, Long> GIVEN_UP = new java.util.HashMap<>();
    @Nullable
    private LivingEntity enemy;

    Fight(double radius) {
        this.radius = radius;
    }

    @Nullable
    static LivingEntity nearest(LocalPlayer p, double radius) {
        boolean moving = Body.trainMoves();
        long now = p.level().getGameTime();
        GIVEN_UP.values().removeIf(until -> until < now || until > now + GIVE_UP);
        return p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(radius),
                e -> foe(e) && e.isAlive() && !e.isInvisible() && !GIVEN_UP.containsKey(e.getId()) && e.distanceTo(p) <= radius
                    && (!moving || Body.aboard(p) == carriage(e) >= 0 || gun(p) != null && sees(p, e.getBoundingBox().getCenter())))
            .stream().min(Comparator.comparingDouble(p::distanceToSqr)).orElse(null);
    }

    /** Monsters, and every living thing of this mod: bosses need not be marked as monsters. */
    public static boolean foe(net.minecraft.world.entity.Entity e) {
        return e instanceof Enemy || e instanceof LivingEntity && !(e instanceof net.minecraft.world.entity.player.Player)
            && net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getNamespace().equals("lasttrain");
    }

    static boolean sees(LocalPlayer p, Vec3 at) {
        return Rays.clear(p.level(), ClientTrain.get(), p.getEyePosition(), at, Rays.Kind.BULLET);
    }

    private static int carriage(LivingEntity e) {
        ClientTrain t = ClientTrain.get();
        return t == null ? -1 : t.carriageAt(e.position(), -1, 0);
    }

    @Override
    State tick(LocalPlayer p, Body body, Input in) {
        if (enemy == null || !enemy.isAlive() || enemy.isRemoved() || GIVEN_UP.containsKey(enemy.getId()) || enemy.distanceTo(p) > radius + 4 || lostIn++ > 40) {
            LivingEntity before = enemy;
            enemy = nearest(p, radius);
            lostIn = 0;
            if (enemy != before) {
                withoutHit = 0;
            }
        }
        if (enemy == null) {
            body.stop();
            return ++quiet > 20 ? State.DONE : State.BUSY;
        }
        quiet = 0;
        if (enemy.getHealth() < lastHealth || p.hurtTime > 0) {
            withoutHit = 0;
        }
        lastHealth = enemy.getHealth();
        if (++withoutHit > NO_USE) {
            giveUp(p, body, "no hit on " + enemy.getType().toShortString() + " at " + enemy.blockPosition().toShortString());
            return State.BUSY;
        }
        Vec3 eye = p.getEyePosition();
        AABB box = enemy.getBoundingBox();
        boolean seen = Rays.clear(p.level(), ClientTrain.get(), eye, box.getCenter(), Rays.Kind.BULLET);
        String gun = gun(p);
        if (gun != null && seen && box.distanceToSqr(eye) < GUN_RANGE * GUN_RANGE) {
            body.stop();
            lostIn = 0;
            Body.look(p, new Vec3(enemy.getX(), box.minY + box.getYsize() * 0.7, enemy.getZ()));
            if (Body.id(p.getMainHandItem()).equals(gun)) {
                WeaponInput.pull(); // reloading starts by itself on an empty magazine
            } else {
                body.hold(p, gun);
            }
            return State.BUSY;
        }
        if (Body.trainMoves() && Body.aboard(p) != carriage(enemy) >= 0) {
            enemy = null; // out of sight beside the moving train: nobody jumps after it
            return State.BUSY;
        }
        weapon(p, body);
        boolean near = box.distanceToSqr(eye) < REACH * REACH && seen;
        if (near) {
            body.stop();
            Vec3 aim = new Vec3(enemy.getX(), Math.clamp(eye.y - 0.2, box.minY + 0.1, box.maxY - 0.15), enemy.getZ());
            Body.look(p, aim);
            if (p.getMainHandItem().getItem() instanceof MeleeWeapon) {
                WeaponInput.pull();
            } else if (p.getAttackStrengthScale(0.5F) >= 0.95F) {
                body.tapAttack();
            }
            return State.BUSY;
        }
        int c = carriage(enemy);
        ClientTrain t = ClientTrain.get();
        AABB at = c < 0 || t == null ? box : AABB.ofSize(t.pose(c).toLocal(box.getCenter()), 0.6, box.getYsize(), 0.6);
        body.travel(new Target("creature " + enemy.getId(), c, at, REACH - 0.6, false));
        if (body.nav() == Body.Nav.NO_PATH || body.nav() == Body.Nav.STUCK) {
            giveUp(p, body, body.trouble());
        }
        return State.BUSY;
    }

    private void giveUp(LocalPlayer p, Body body, String why) {
        note = why;
        CrewBot.say("leaves alone", why);
        GIVEN_UP.put(enemy.getId(), p.level().getGameTime() + GIVE_UP);
        enemy = null;
        withoutHit = 0;
        body.stop();
    }

    /** The first gun that still has something to fire. */
    @Nullable
    static String gun(LocalPlayer p) {
        for (int i = 0; i < 36; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.getItem() instanceof Firearm f && (f.loaded(s) > 0 || f.reserve(p) > 0)) {
                return Body.id(s);
            }
        }
        return null;
    }

    private static void weapon(LocalPlayer p, Body body) {
        String best = null;
        for (int i = 0; i < 36; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.getItem() instanceof MeleeWeapon || s.getItem() instanceof SwordItem) {
                best = Body.id(s);
                break;
            }
        }
        if (best != null && !Body.id(p.getMainHandItem()).equals(best)) {
            body.hold(p, best);
        }
    }

    @Override
    public String toString() {
        return "fight within " + Math.round(radius);
    }
}
