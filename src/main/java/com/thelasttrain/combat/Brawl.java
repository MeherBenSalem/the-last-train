package com.thelasttrain.combat;

import com.thelasttrain.combat.net.CombatNet;
import com.thelasttrain.combat.net.ShotResultPayload;
import com.thelasttrain.combat.net.ShotResultPayload.Outcome;
import com.thelasttrain.combat.net.StrikePayload;
import com.thelasttrain.core.event.LastTrainEvent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/** Blows with pipe, wrench and crowbar: a swing is announced first and lands once, after the wind-up. */
final class Brawl {
    private record Reached(Target target, Vec3 at, double cos) {}

    private Brawl() {}

    static void swing(ServerPlayer p, int number) {
        Fighter f = Fighter.of(p);
        int now = Fighter.now(p);
        if (!(p.getMainHandItem().getItem() instanceof MeleeWeapon weapon) || !Fighter.able(p) || now + 3 < f.ready) {
            return;
        }
        f.ready = Math.max(f.ready, now) + weapon.stats().recovery();
        f.swing = number;
        f.swingAt = now;
        CombatNet.action(p, number % 2 == 0 ? "swing_a" : "swing_b", false);
    }

    static void strike(ServerPlayer p, StrikePayload s) {
        Fighter f = Fighter.of(p);
        if (!s.aimed().finite() || !(p.getMainHandItem().getItem() instanceof MeleeWeapon weapon) || !Fighter.able(p) || f.swing != s.swing()) {
            return;
        }
        Tuning.Melee m = weapon.stats();
        int age = Fighter.now(p) - f.swingAt;
        if (age < m.windup() - 3 || age > m.windup() + 15) {
            return;
        }
        f.swing = -1;
        ServerLevel level = p.serverLevel();
        Gunfire.View v = Gunfire.view(p, s.aimed(), true);
        double edge = Math.cos(Math.toRadians(m.arc()));
        List<Reached> reached = new ArrayList<>();
        for (Target t : v.targets()) {
            Target.Struck direct = t.clip(v.from(), v.dir(), m.reach(), m.headshot());
            Vec3 at = direct != null ? direct.at() : t.nearest(v.from().add(v.dir().scale(m.reach() * 0.6)));
            Vec3 d = at.subtract(v.from());
            double cos = d.lengthSqr() < 0.01 ? 1 : d.normalize().dot(v.dir());
            if (d.length() <= m.reach() && cos >= edge && Rays.clip(level, v.train(), v.poses(), v.from(), at, Rays.Kind.BULLET) == null) {
                reached.add(new Reached(t, at, cos));
            }
        }
        reached.sort(Comparator.comparingDouble(r -> -r.cos));
        Outcome out = Outcome.MISSED;
        for (Reached r : reached.subList(0, Math.min(m.targets(), reached.size()))) {
            Target.Struck z = r.target.clip(v.from(), r.at.subtract(v.from()).normalize(), m.reach() + 0.5, m.headshot());
            float share = z == null ? 1 : z.damage();
            if (share <= 0) {
                out = out.compareTo(Outcome.STOPPED) < 0 ? Outcome.STOPPED : out;
                CombatSounds.place(p, r.at, "weapon.melee_hit_metal", 0.9F, 1);
                continue;
            }
            var e = r.target.entity();
            boolean was = e.isAlive();
            WeaponDamage source = new WeaponDamage(level, WeaponDamage.MELEE, p, weapon.id(), z == null ? "body" : z.zone(), r.at, v.dir(), 1);
            if (e.hurt(source, m.damage() * share)) {
                Gunfire.push(e, v.dir(), m.knockback());
                Outcome o = was && !e.isAlive() ? Outcome.KILLED : share > 1 ? Outcome.HEAD : Outcome.HIT;
                out = o.compareTo(out) > 0 ? o : out;
                CombatSounds.place(p, r.at, "weapon.melee_hit_flesh", 1, weapon.id().equals("heavy_wrench") ? 0.82F : 1);
            }
        }
        if (reached.isEmpty()) {
            Rays.Hit wall = Rays.clip(level, v.train(), v.poses(), v.from(), v.from().add(v.dir().scale(m.reach())), Rays.Kind.BULLET);
            if (wall != null) {
                out = Outcome.STOPPED;
                CombatSounds.place(p, wall.pos(), "weapon.melee_hit_metal", 0.7F, wall.carriage() >= 0 ? 1 : 0.7F);
                if (wall.part() != null && m.trainDamage() > 0) {
                    NeoForge.EVENT_BUS.post(new LastTrainEvent.TrainDamaged(level, wall.carriage() + "/" + wall.part(), m.trainDamage(), "melee"));
                }
            }
        }
        if (out != Outcome.MISSED) {
            NeoForge.EVENT_BUS.post(new LastTrainEvent.Noise(level, p.getEyePosition(), m.noise()));
        }
        PacketDistributor.sendToPlayer(p, new ShotResultPayload(s.swing(), out, -1));
    }
}
