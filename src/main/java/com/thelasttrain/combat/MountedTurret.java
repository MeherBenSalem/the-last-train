package com.thelasttrain.combat;

import com.thelasttrain.LastTrain;
import com.thelasttrain.combat.net.ShotPayload;
import com.thelasttrain.combat.net.ShotResultPayload;
import com.thelasttrain.combat.net.TurretStatePayload;
import com.thelasttrain.interaction.Interactable;
import com.thelasttrain.interaction.Interactions;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.Train;
import com.thelasttrain.train.TrainManager;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The gun on carriage 3. Angles, heat and rounds are train values ({@code 3/turret_yaw}, {@code _pitch}, {@code _heat}, {@code _ammo}), so
 * they are saved, restored with checkpoints and visible to everyone.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID)
public final class MountedTurret {
    public static final String INSTALLED = "3/mount_turret";
    public static final String YAW = "3/turret_yaw";
    public static final String PITCH = "3/turret_pitch";
    public static final String HEAT = "3/turret_heat";
    public static final String AMMO = "3/turret_ammo";
    private static final String SEAT = "3/turret_seat";

    @Nullable
    private static UUID gunner;
    private static TurretAim wanted = new TurretAim(0, 0);
    private static boolean locked;
    private static int reload;
    private static float ready;
    private static int away;
    private static TurretStatePayload sent;

    private MountedTurret() {}

    /** True for the player at the gun. Server side; clients ask {@code combat.client.TurretView}. */
    public static boolean isGunner(Player p) {
        return p.getUUID().equals(gunner);
    }

    @Nullable
    private static Train train(MinecraftServer server) {
        return TrainManager.get(server.overworld()).train();
    }

    private static TurretAim aim(Train t) {
        return new TurretAim(t.value(YAW), t.value(PITCH));
    }

    private static void man(ServerPlayer p) {
        Train t = train(p.server);
        if (t == null || gunner != null) {
            return;
        }
        gunner = p.getUUID();
        away = 0;
        wanted = aim(t);
        TurretAim a = aim(t);
        Vec3 look = t.pose(TurretAim.CARRIAGE).dirToWorld(a.direction());
        float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
        TrainPhysics.place(p, TurretAim.CARRIAGE, a.seat(), yaw, -a.pitch());
        Fighter.of(p).cancelReload(p);
        CombatSounds.at(p, "tool.wrench_hit", 0.35F, 0.7F);
        p.displayClientMessage(Component.translatable("message.lasttrain.turret_leave"), true);
    }

    static void leave(ServerPlayer p) {
        if (isGunner(p)) {
            gunner = null;
            reload = 0;
        }
    }

    /** Takes whoever mans the gun off it. */
    public static void dismount() {
        gunner = null;
        reload = 0;
    }

    static void aim(ServerPlayer p, float yaw, float pitch) {
        if (isGunner(p) && Float.isFinite(yaw) && Float.isFinite(pitch)) {
            wanted = new TurretAim(Mth.wrapDegrees(yaw), Mth.clamp(pitch, -90, 90));
        }
    }

    static void reload(ServerPlayer p) {
        Train t = train(p.server);
        if (t == null || reload > 0 || t.value(AMMO) >= Tuning.turret().capacity() || !p.hasInfiniteMaterials() && AmmoItem.count(p, "ammo_turret") == 0) {
            return;
        }
        reload = Tuning.turret().reloadTicks();
        CombatSounds.at(p, "weapon.rifle_reload", 1, 0.75F);
    }

    static void fire(ServerPlayer p, ShotPayload s) {
        Train t = train(p.server);
        if (t == null || !isGunner(p) || s.aimed().carriage() != TurretAim.CARRIAGE) {
            return;
        }
        Tuning.Turret g = Tuning.turret();
        int ammo = (int) t.value(AMMO);
        int now = Fighter.now(p);
        if (locked || reload > 0 || ammo <= 0 || now + Fighter.EARLY < ready) {
            PacketDistributor.sendToPlayer(p, new ShotResultPayload(s.shot(), ShotResultPayload.Outcome.REFUSED, ammo));
            return;
        }
        ready = Math.max(ready, now) + g.interval();
        t.setValue(AMMO, ammo - 1);
        float heat = t.value(HEAT) + g.heatPerShot();
        t.setValue(HEAT, Math.min(1, heat));
        if (heat >= 1) {
            locked = true;
            CombatSounds.at(p, "weapon.mounted_overheat", 1, 1);
        }
        // The shot follows the gun, which may lag behind the gunner's view, and starts at the gunner's eye so that it meets the sight.
        TurretAim gun = aim(t);
        TurretAim asked = TurretAim.along(s.aimed().dir());
        float slack = 6 + g.turnSpeed();
        TurretAim used = new TurretAim(gun.yaw() + Mth.clamp(Mth.wrapDegrees(asked.yaw() - gun.yaw()), -slack, slack),
            Mth.clamp(asked.pitch(), Math.max(gun.pitch() - slack, -g.pitchDown()), Math.min(gun.pitch() + slack, g.pitchUp())));
        Gunfire.View v = Gunfire.view(p, s.aimed(), false);
        v = new Gunfire.View(v.train(), v.poses(), v.from(), v.poses()[TurretAim.CARRIAGE].dirToWorld(used.direction()), v.targets());
        ShotResultPayload.Outcome out = Gunfire.shoot(p, s.shot(), v, new Gunfire.Load("mounted_turret", WeaponDamage.TURRET, 1, g.spread(), g.range(),
            g.headshot(), g::damageAt, g.knockback(), g.noise(), g.trainDamage()));
        PacketDistributor.sendToPlayer(p, new ShotResultPayload(s.shot(), out, ammo - 1));
    }

    @SubscribeEvent
    static void started(ServerStartedEvent event) {
        gunner = null;
        sent = null;
        reload = 0;
        ready = 0;
        locked = false;
        MinecraftServer server = event.getServer();
        AABB box = new AABB(-0.75, 4.7, -2.25, 0.75, 6.1, -0.75);
        Interactions.register(Interactable.custom(SEAT, TurretAim.CARRIAGE, box)
            .prompt("interact.lasttrain.turret")
            .enabledWhen(() -> gunner == null && train(server) != null && train(server).value(INSTALLED) >= 1)
            .refuseWhen(p -> {
                Vec3 l = TrainPhysics.localPosition(p);
                return l == null || TrainPhysics.ride(p).carriage != TurretAim.CARRIAGE || l.y < 4.2 ? Component.translatable("message.lasttrain.turret_from_roof") : null;
            })
            .onUse(MountedTurret::man));
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Pre event) {
        MinecraftServer server = event.getServer();
        Train t = train(server);
        ServerPlayer p = gunner == null ? null : server.getPlayerList().getPlayer(gunner);
        if (gunner != null && (t == null || p == null || Downed.isDown(p) || p.isSpectator() || strayed(p, t))) {
            dismount();
            p = null;
        }
        if (t == null || t.value(INSTALLED) < 1) {
            if (sent != null && sent.gunner() >= 0) { // the train changed under the gunner: their client has to let them go
                sent = new TurretStatePayload(-1, sent.yaw(), sent.pitch(), 0, sent.ammo(), false, 0);
                PacketDistributor.sendToAllPlayers(sent);
            }
            return;
        }
        Tuning.Turret g = Tuning.turret();
        if (t.value(AMMO, -1) < 0) {
            t.setValue(AMMO, g.capacity()); // it is welded on with its first belts
        }
        if (p != null) {
            TurretAim a = aim(t).towards(wanted);
            t.setValue(YAW, a.yaw());
            t.setValue(PITCH, a.pitch());
        }
        float heat = Math.max(0, t.value(HEAT) - g.cooling());
        t.setValue(HEAT, heat);
        if (locked && heat <= g.resumeHeat()) {
            locked = false;
        }
        if (reload > 0) {
            reload--;
            if (reload == g.reloadTicks() - g.insertTick() && p != null) {
                int ammo = (int) t.value(AMMO);
                t.setValue(AMMO, ammo + AmmoItem.take(p, "ammo_turret", g.capacity() - ammo));
            }
        }
        TurretStatePayload state = new TurretStatePayload(p == null ? -1 : p.getId(), t.value(YAW), t.value(PITCH), heat, (int) t.value(AMMO), locked, reload);
        if (!state.equals(sent) && (p != null || server.getTickCount() % 4 == 0)) {
            sent = state;
            PacketDistributor.sendToAllPlayers(state);
        }
    }

    /** The gunner's client keeps them at the seat. Whoever is somewhere else for a second has left. */
    private static boolean strayed(ServerPlayer p, Train t) {
        Vec3 l = TrainPhysics.localPosition(p);
        boolean near = l != null && TrainPhysics.ride(p).carriage == TurretAim.CARRIAGE && l.distanceTo(aim(t).seat()) < 2.6;
        away = near ? 0 : away + 1;
        return away > 20;
    }

    @SubscribeEvent
    static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && sent != null) {
            PacketDistributor.sendToPlayer(p, sent);
        }
    }

    @SubscribeEvent
    static void stopped(ServerStoppedEvent event) {
        gunner = null;
        sent = null;
    }
}
