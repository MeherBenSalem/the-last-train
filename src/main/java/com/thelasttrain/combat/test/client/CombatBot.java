package com.thelasttrain.combat.test.client;

import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import com.thelasttrain.LastTrain;
import com.thelasttrain.combat.Downed;
import com.thelasttrain.combat.Equipment;
import com.thelasttrain.combat.Firearm;
import com.thelasttrain.combat.MeleeWeapon;
import com.thelasttrain.combat.MountedTurret;
import com.thelasttrain.combat.TurretAim;
import com.thelasttrain.combat.client.TurretView;
import com.thelasttrain.combat.client.WeaponInput;
import com.thelasttrain.combat.net.Aimed;
import com.thelasttrain.combat.net.Claim;
import com.thelasttrain.combat.net.ShotPayload;
import com.thelasttrain.combat.test.CombatScenario;
import com.thelasttrain.interaction.InteractableInfo;
import com.thelasttrain.interaction.client.ClientInteractions;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.client.ClientTrain;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Client half of the combat tests. The shooter turns to where the last frame drew its target, as a person would. */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
final class CombatBot {
    private static final boolean SHOOTER = BotHands.ROLE.equals("shooter");
    private static final boolean MATE = BotHands.ROLE.equals("mate");
    private static final String PART = System.getProperty("lasttrain.part", "curve");
    private static final List<String> PARTS = PART.equals("all") ? List.of("range", "turret", "curve", "downed") : List.of(PART);
    /** What is played now. The server says so in a train value. */
    private static String part = PARTS.get(0);

    @Nullable
    private static Entity target;
    private static int t;
    private static int downFor;
    private static int timesDown;
    private static int rejoinIn;
    private static boolean pressed;
    private static int manned;
    private static String lastKind = "";
    private static boolean downSeen;

    private CombatBot() {}

    @Nullable
    private static Entity named(LocalPlayer p, String name, double range) {
        Entity best = null;
        double d = range * range;
        for (Entity e : Minecraft.getInstance().level.entitiesForRendering()) {
            boolean is = name.equals("mate") ? e instanceof AbstractClientPlayer && e != p : e.getCustomName() != null && e.getCustomName().getString().equals(name);
            if (is && e.distanceToSqr(p) < d) {
                d = e.distanceToSqr(p);
                best = e;
            }
        }
        return best;
    }

    private static Vec3 drawn(Entity e, float partial) {
        return new Vec3(Mth.lerp(partial, e.xo, e.getX()), Mth.lerp(partial, e.yo, e.getY()) + e.getBbHeight() * 0.55, Mth.lerp(partial, e.zo, e.getZ()));
    }

    private static void look(LocalPlayer p, Vec3 d) {
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float turn = Mth.wrapDegrees(yaw - p.getYRot());
        p.setYRot(p.getYRot() + turn);
        p.yRotO += turn;
        p.setXRot((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
        p.xRotO = p.getXRot();
    }

    @SubscribeEvent
    static void aim(RenderFrameEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (SHOOTER && target != null && mc.player != null && target.isAlive()) {
            float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
            look(mc.player, drawn(target, partial).subtract(mc.player.getEyePosition(partial)));
        }
    }

    /** Before the module itself looks at the keys. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void move(MovementInputUpdateEvent event) {
        if (!(event.getEntity() instanceof LocalPlayer p) || !SHOOTER && !MATE) {
            return;
        }
        var in = event.getInput();
        if (MATE && part.equals("curve") && TrainPhysics.ride(p).carriage >= 0 && t > 40) {
            in.leftImpulse = t / 14 % 2 == 0 ? 1 : -1; // keeps stepping from side to side
        }
        if (MATE && part.equals("downed") && Downed.isDown(p) && timesDown == 1 && downFor > 5 && downFor < 60) {
            in.forwardImpulse *= 0;
            in.forwardImpulse = 0.3F; // what holding the key gives a crawling player
            in.up = true;
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!SHOOTER && !MATE) {
            return;
        }
        if (rejoinIn > 0 && --rejoinIn == 0) {
            String address = System.getProperty("lasttrain.address", "");
            ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(address), new ServerData("test", address, ServerData.Type.OTHER), false, null);
        }
        LocalPlayer p = mc.player;
        ClientTrain train = ClientTrain.get();
        if (p == null || train == null) {
            return;
        }
        t++;
        String told = PARTS.get(Math.min(PARTS.size() - 1, (int) train.value(CombatScenario.NOW)));
        if (!told.equals(part) && rejoinIn == 0) {
            if (SHOOTER && t > 1) {
                LastTrain.LOG.info("SCENARIO {} {}", part, WeaponInput.agreement());
            }
            part = told;
            pressed = false;
            target = null;
            manned = 0;
            t = 1;
            downFor = 0;
            timesDown = 0;
            lastKind = "";
            release(mc);
        }
        boolean down = Downed.isDown(p);
        if (down && downFor == 0) {
            timesDown++;
        }
        downFor = down ? downFor + 1 : 0;
        switch (part) {
            case "range" -> range(p);
            case "downed" -> downed(mc, p, down);
            case "turret" -> turret(mc, p, train);
            default -> curve(p, train);
        }
    }

    @SubscribeEvent
    static void leave(ClientPlayerNetworkEvent.LoggingOut event) {
        if (SHOOTER && t > 1) {
            LastTrain.LOG.info("SCENARIO {} {}", part, WeaponInput.agreement());
        }
    }

    private static void release(Minecraft mc) {
        BotHands.attack(false);
        BotHands.use(false);
        mc.options.keyShift.setDown(false);
        mc.options.keyUp.setDown(false);
    }

    // ------------------------------------------------------------------ damage, reloads, blows

    private static void range(LocalPlayer p) {
        if (MATE) {
            Entity shooter = named(p, "mate", 20);
            if (shooter != null) {
                look(p, shooter.getEyePosition().subtract(p.getEyePosition()));
            }
            if (t % 60 == 0) {
                BotHands.picture("mate_range_" + t / 60);
            }
            return;
        }
        p.getInventory().selected = 0;
        Entity now = null;
        for (String name : new String[] {"range", "kill", "reload", "melee"}) {
            Entity e = named(p, name, 90);
            if (e != null && e.isAlive()) {
                now = e;
                lastKind = name;
            }
        }
        if (now != target) {
            target = now;
            manned = 0;
            pressed = false;
            release(Minecraft.getInstance());
        }
        if (target == null || !(p.getMainHandItem().getItem() instanceof Equipment item)) {
            return;
        }
        manned++;
        String shot = item.id() + "_" + lastKind + "_" + Math.round(target.distanceTo(p));
        if (item instanceof MeleeWeapon) {
            if (manned >= 16 && manned % 4 == 0) {
                WeaponInput.pull();
            }
            if (manned == 22) {
                BotHands.picture(shot);
            }
            return;
        }
        if (!(item instanceof Firearm gun)) {
            return;
        }
        BotHands.use(manned > 9 && !WeaponInput.reloading());
        if (manned == 9 && lastKind.equals("range")) {
            BotHands.picture(shot + "_hip");
        }
        boolean stop = lastKind.equals("reload") && (pressed || WeaponInput.reloading());
        if (stop && !pressed) {
            pressed = true;
            downFor = manned;
        }
        if (pressed && (manned - downFor == 12 || manned - downFor == 24)) {
            BotHands.picture(shot + "_" + (manned - downFor));
        }
        if (stop || manned < 20) {
            BotHands.attack(false);
            return;
        }
        if (manned >= 1000 && manned < 1040) {
            if (manned == 1008) {
                WeaponInput.reloadNow();
            }
            return;
        }
        if (gun.stats().automatic()) {
            BotHands.attack(true);
        } else if (manned % (item.id().equals("shotgun") ? 20 : 6) == 2) {
            WeaponInput.pull();
        }
        if (manned == (gun.stats().automatic() ? 20 : 26) || item.id().equals("shotgun") && manned == 22) {
            BotHands.picture(shot + "_shot"); // the first frame after the trigger: flash, recoil and hit marker have to be in it
        }
        if (lastKind.equals("reload") && WeaponInput.rounds() == 0 && !downSeen) {
            downSeen = true;
            manned = item.id().equals("pistol") ? 1000 : manned; // this one is reloaded with the key, the others by pulling the trigger again
            BotHands.picture(shot + "_empty");
        }
        if (WeaponInput.rounds() > 0) {
            downSeen = false;
        }
    }

    // ------------------------------------------------------------------ hits on bends

    private static void curve(LocalPlayer p, ClientTrain train) {
        String kind = CombatScenario.kind(train.s());
        if (MATE) {
            if (!kind.equals(lastKind)) {
                lastKind = kind;
                BotHands.picture("mate_" + kind.replace(' ', '_'));
            }
            Entity shooter = named(p, "mate", 40);
            if (shooter != null) {
                look(p, shooter.getEyePosition().subtract(p.getEyePosition()));
            }
            return;
        }
        int slot = kind.startsWith("pistol") ? 1 : kind.startsWith("shotgun") ? 2 : kind.equals("melee") ? 3 : 0;
        p.getInventory().selected = slot;
        String name = kind.substring(kind.indexOf(' ') + 1);
        if (kind.startsWith("forged")) {
            BotHands.attack(false);
            forge(p, train, kind);
            return;
        }
        target = kind.isEmpty() ? null : named(p, name, 42);
        boolean changed = !kind.equals(lastKind);
        if (changed) {
            lastKind = kind;
            pressed = false;
            downFor = 0;
            manned = 0;
        }
        manned++;
        BotHands.use(target != null && !kind.equals("melee"));
        // Fresh targets need a moment to be aimed at, like the sight needs to come up.
        boolean fire = target != null && manned > 14 && target.tickCount > 10;
        BotHands.attack(fire && (kind.equals("melee") || slot == 0));
        if (fire && slot != 0 && slot != 3 && manned % (slot == 1 ? 6 : 20) == 0) {
            WeaponInput.pull();
        }
        if (manned == 22 || kind.equals("melee") && manned == 19) {
            BotHands.picture("shooter_" + kind.replace(' ', '_'));
        }
    }

    /** What a modified client might send: a target claimed to stand somewhere else, or far too many shots at once. */
    private static void forge(LocalPlayer p, ClientTrain train, String kind) {
        Entity e = named(p, "aboard", 60);
        if (e == null) {
            return;
        }
        int c = TrainPhysics.ride(p).carriage;
        var pose = train.prevPose(c);
        Vec3 eye = p.getEyePosition(0);
        Claim seen = Claim.seen(e, train, new com.thelasttrain.train.CarriagePose[] {train.prevPose(0), train.prevPose(1), train.prevPose(2), train.prevPose(3)});
        if (kind.equals("forged place")) {
            target = null;
            Vec3 world = train.prevPose(seen.carriage()).toWorld(seen.at().add(4, 1, 0)); // straight beside the place where it stands
            look(p, world.subtract(eye));
            Claim lie = new Claim(e.getId(), seen.carriage(), train.prevPose(seen.carriage()).toLocal(world.subtract(0, 1, 0)), 0);
            if (t % 3 == 0) {
                PacketDistributor.sendToServer(new ShotPayload(1_000_000 + t, false, 0.1F,
                    new Aimed(c, pose.toLocal(eye), pose.dirToLocal(world.subtract(eye).normalize()), train.prevS(), List.of(lie))));
            }
        } else {
            target = e;
            if (!pressed) {
                pressed = true;
                manned = 0;
            }
            if (++manned <= 3) {
                for (int i = 0; i < 20; i++) {
                    PacketDistributor.sendToServer(new ShotPayload(2_000_000 + manned * 100 + i, false, 0.1F,
                        new Aimed(c, pose.toLocal(eye), pose.dirToLocal(drawn(e, 0).subtract(eye).normalize()), train.prevS(), List.of(seen))));
                }
            }
        }
    }

    // ------------------------------------------------------------------ going down

    private static void downed(Minecraft mc, LocalPlayer p, boolean down) {
        if (MATE) {
            if (down && downFor == 30) {
                BotHands.picture("mate_down_" + timesDown);
            }
            if (down && ClientInteractions.all().stream().anyMatch(i -> i.id().equals("test/button") && i.enabled()) && downFor % 5 == 0) {
                ClientInteractions.press("test/button"); // skips the client's own checks: the server has to refuse
            }
            if (down && timesDown == 3 && downFor == 40) {
                rejoinIn = 40;
                downFor = 0;
                timesDown = 10;
                mc.level.disconnect();
                mc.disconnect();
            }
            return;
        }
        InteractableInfo button = ClientInteractions.all().stream().filter(i -> i.id().equals("test/button")).findFirst().orElse(null);
        if (button != null && button.enabled() && !pressed) {
            pressed = true;
            ClientInteractions.press("test/button");
        }
        Entity mate = named(p, "mate", 3);
        target = mate instanceof AbstractClientPlayer a && Downed.isDown(a) ? mate : null;
        InteractableInfo focus = ClientInteractions.focused();
        boolean help = !down && target != null && focus != null && focus.id().startsWith("downed/");
        if (help && !mc.options.keyUse.isDown()) {
            KeyMapping.click(mc.options.keyUse.getKey());
            BotHands.use(true);
            manned = 0;
        } else if (!help) {
            BotHands.use(false);
        }
        if (help && ++manned == 25) {
            BotHands.picture("shooter_helping_" + t);
        }
        if (down && downFor == 20) {
            BotHands.picture("shooter_down");
        }
    }

    // ------------------------------------------------------------------ the mounted gun

    /** The gun follows the view with a delay. Like a person, the bot holds its fire until the sight has caught up. */
    private static boolean onTarget(LocalPlayer p, ClientTrain train) {
        TurretAim want = TurretAim.along(train.pose(3).dirToLocal(drawn(target, 1).subtract(p.getEyePosition())));
        return Math.abs(Mth.wrapDegrees(want.yaw() - train.value(MountedTurret.YAW))) < 3 && Math.abs(want.pitch() - train.value(MountedTurret.PITCH)) < 3;
    }

    private static void turret(Minecraft mc, LocalPlayer p, ClientTrain train) {
        if (MATE) {
            Entity shooter = named(p, "mate", 20);
            if (shooter != null) {
                look(p, shooter.getEyePosition().subtract(p.getEyePosition()));
            }
            if (t % 90 == 80) {
                BotHands.picture("mate_turret_" + t / 90);
            }
            return;
        }
        mc.options.keyShift.setDown(train.s() > 325 && train.s() < 333); // the key itself, as a player presses it
        mc.options.keyUp.setDown(train.s() > 338 && train.s() < 344);
        if (!TurretView.manning()) {
            BotHands.attack(false);
            if (manned == 0) {
                look(p, train.pose(3).toWorld(0, 5.3, -1.5).subtract(p.getEyePosition()));
                InteractableInfo focus = ClientInteractions.focused();
                if (focus != null && focus.id().equals("3/turret_seat") && t % 10 == 0) {
                    KeyMapping.click(mc.options.keyUse.getKey());
                }
            }
            return;
        }
        manned++;
        if (target == null || target.distanceTo(p) > 38) {
            target = named(p, "beside", 55);
        }
        BotHands.attack(target != null && manned > 25 && onTarget(p, train));
        if (manned == 20 || manned == 60 || manned == 120 || manned == 180) {
            BotHands.picture("shooter_turret_" + manned);
        }
    }
}
