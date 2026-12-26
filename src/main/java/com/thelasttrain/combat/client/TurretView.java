package com.thelasttrain.combat.client;

import com.mojang.math.Axis;
import com.thelasttrain.LastTrain;
import com.thelasttrain.combat.AmmoItem;
import com.thelasttrain.combat.MountedTurret;
import com.thelasttrain.combat.Tuning;
import com.thelasttrain.combat.TurretAim;
import com.thelasttrain.combat.net.InputPayload;
import com.thelasttrain.combat.net.ShotPayload;
import com.thelasttrain.combat.net.TurretAimPayload;
import com.thelasttrain.combat.net.TurretStatePayload;
import com.thelasttrain.networking.TrainValuesPayload;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.client.ClientTrain;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The mounted gun on this client: for its gunner the view, trigger and sight, for everybody else a gun that turns smoothly. The gunner's
 * own gun is turned here first and by the server a moment later, by the same rules.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
public final class TurretView {
    private static final TurretStatePayload NOBODY = new TurretStatePayload(-1, 0, 0, 0, 0, false, 0);

    private static TurretStatePayload state = NOBODY;
    /** The gun one tick ago and now. */
    private static TurretAim before = new TurretAim(0, 0);
    private static TurretAim now = new TurretAim(0, 0);
    private static long stateAt;
    private static float ready;
    private static int tick;
    private static int spin;
    private static boolean wasSneaking;
    private static boolean manned;

    private TurretView() {}

    // ------------------------------------------------------------------ questions

    /** True while the local player mans the gun. */
    public static boolean manning() {
        LocalPlayer p = Minecraft.getInstance().player;
        return p != null && state.gunner() == p.getId();
    }

    public static boolean isGunner(int entity) {
        return entity >= 0 && state.gunner() == entity;
    }

    /** Where the gun points now. */
    static TurretAim gun() {
        return now;
    }

    static TurretStatePayload state() {
        return state;
    }

    /** Seconds since the server last reported the gun. */
    static float sinceState() {
        return (Util.getMillis() - stateAt) / 1000F;
    }

    /** 0 to 1: how fast the barrels turn. */
    static boolean spinning() {
        return spin > 0 || HeldActions.firedWithin(state.gunner(), 0.4F);
    }

    // ------------------------------------------------------------------ state

    static void accept(TurretStatePayload p) {
        state = p;
        stateAt = Util.getMillis();
        if (!manning()) {
            before = now;
            now = new TurretAim(p.yaw(), p.pitch());
        }
    }

    @SubscribeEvent
    static void leave(ClientPlayerNetworkEvent.LoggingOut event) {
        state = NOBODY;
        manned = false;
    }

    /** Smooth angles for the renderer of the train, which reads them from the train's values. */
    @SubscribeEvent
    static void frame(RenderFrameEvent.Pre event) {
        ClientTrain t = ClientTrain.get();
        if (t == null || !manning() && Util.getMillis() - stateAt > 400) {
            return;
        }
        float f = manning() ? event.getPartialTick().getGameTimeDeltaPartialTick(true) : Mth.clamp((Util.getMillis() - stateAt) / 55F, 0, 1);
        ClientTrain.accept(new TrainValuesPayload(Map.of(
            MountedTurret.YAW, Mth.rotLerp(f, before.yaw(), now.yaw()), MountedTurret.PITCH, Mth.lerp(f, before.pitch(), now.pitch()))));
    }

    // ------------------------------------------------------------------ the gunner

    static void stand(Input in) {
        boolean sneak = in.shiftKeyDown;
        if (sneak && !wasSneaking) {
            PacketDistributor.sendToServer(new InputPayload(InputPayload.Input.LEAVE_TURRET, 1));
        }
        wasSneaking = sneak;
        in.forwardImpulse = 0;
        in.leftImpulse = 0;
        in.up = in.down = in.left = in.right = false;
        in.jumping = false;
        in.shiftKeyDown = false;
    }

    /** Keeps the gunner behind the gun. Runs between the train carrying the player and the player reporting where they are. */
    @SubscribeEvent(priority = EventPriority.LOW)
    static void hold(EntityTickEvent.Pre event) {
        seat(event.getEntity());
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void settle(EntityTickEvent.Post event) {
        seat(event.getEntity());
    }

    private static void seat(net.minecraft.world.entity.Entity e) {
        ClientTrain t = ClientTrain.get();
        if (e instanceof LocalPlayer p && t != null && manning() && TrainPhysics.ride(p).carriage == TurretAim.CARRIAGE) {
            p.setPos(t.pose(TurretAim.CARRIAGE).toWorld(now.seat()));
            p.setDeltaMovement(Vec3.ZERO);
            p.setOnGround(true);
            p.setSprinting(false);
        }
    }

    /** Once per tick while manning. */
    static void control(LocalPlayer p, boolean trigger, boolean reload) {
        ClientTrain t = ClientTrain.get();
        if (t == null) {
            return;
        }
        tick++;
        if (!manned) {
            now = new TurretAim(state.yaw(), state.pitch());
            manned = true;
            ready = tick + 6;
        }
        TurretAim wanted = TurretAim.along(t.pose(TurretAim.CARRIAGE).dirToLocal(p.getViewVector(1)));
        before = now;
        now = now.towards(wanted);
        PacketDistributor.sendToServer(new TurretAimPayload(wanted.yaw(), wanted.pitch()));
        if (reload) {
            PacketDistributor.sendToServer(new InputPayload(InputPayload.Input.RELOAD, 1));
        }
        Tuning.Turret g = Tuning.turret();
        boolean can = !state.locked() && state.reload() == 0;
        spin = trigger && can ? Math.min(g.spinUp(), spin + 1) : Math.max(0, spin - 1);
        if (!trigger || !can || spin < g.spinUp() || tick < ready) {
            return;
        }
        ready = Math.max(ready, tick) + g.interval();
        if (state.ammo() <= 0) {
            Sfx.hands(p, "weapon.dry_fire", 0.7F, 0.8F);
            ready = tick + 10;
            if (AmmoItem.count(p, "ammo_turret") > 0) {
                PacketDistributor.sendToServer(new InputPayload(InputPayload.Input.RELOAD, 1));
            }
            return;
        }
        Seen seen = Seen.of(p, t.prevPose(TurretAim.CARRIAGE).dirToWorld(now.direction()), g.range(), g.spread());
        int shot = WeaponInput.nextShot();
        PacketDistributor.sendToServer(new ShotPayload(shot, true, g.spread(), seen.aimed()));
        HeldActions.start(p.getId(), "fire");
        var ends = WeaponInput.trace(p, seen, 1, g.spread(), g.range(), g.headshot());
        ShotEffects.own(p, "mounted_turret", seen, ends);
        WeaponInput.foresee(shot, ends);
        Recoil.kick(g.recoilPitch(), g.recoilPitch() * 0.6F, 0.8F, 0);
    }

    static void tick() {
        if (!manning()) {
            manned = false;
            spin = 0;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientTrain t = ClientTrain.get();
        if (mc.level != null && t != null && mc.level.getEntity(state.gunner()) instanceof LivingEntity e) {
            Vec3 d = t.pose(TurretAim.CARRIAGE).dirToWorld(now.direction()); // the gunner stands square behind the gun
            e.yBodyRot = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        }
    }

    // ------------------------------------------------------------------ sight

    /** A ring where the gun points, with heat to its left and rounds to its right. It trails the view while the gun catches up. */
    static void draw(GuiGraphics g, DeltaTracker delta) {
        ClientTrain t = ClientTrain.get();
        Minecraft mc = Minecraft.getInstance();
        if (!manning() || t == null || !mc.options.getCameraType().isFirstPerson()) {
            return;
        }
        float f = delta.getGameTimeDeltaPartialTick(true);
        TurretAim a = new TurretAim(Mth.rotLerp(f, before.yaw(), now.yaw()), Mth.lerp(f, before.pitch(), now.pitch()));
        Vec3 far = t.framePose(TurretAim.CARRIAGE, f).dirToWorld(a.direction()).scale(100).add(mc.gameRenderer.getMainCamera().getPosition());
        var at = com.thelasttrain.ui.client.Projection.of(far);
        if (!at.front()) {
            return;
        }
        var ps = g.pose();
        ps.pushPose();
        ps.translate(at.x() * g.guiWidth(), at.y() * g.guiHeight(), 0);
        int ink = 0xD0EDE6D8;
        for (int i = 0; i < 4; i++) {
            ps.pushPose();
            ps.mulPose(Axis.ZP.rotationDegrees(90 * i));
            ps.scale(0.5F, 0.5F, 1);
            g.fill(15, -1, 27, 1, 0x60000000);
            g.fill(16, 0, 26, 1, ink);
            ps.popPose();
        }
        g.fill(-1, -1, 1, 1, 0x80000000);
        ps.scale(0.5F, 0.5F, 1);
        g.fill(0, 0, 1, 1, ink);
        float heat = Mth.clamp(state.heat(), 0, 1);
        boolean hot = state.locked();
        bar(g, -48, heat, hot && Util.getMillis() / 160 % 2 == 0 ? 0xFFD8452C : heat > 0.7F ? 0xFFE0762E : 0xD0EDE6D8);
        float rounds = state.reload() > 0 ? 1 - state.reload() / (float) Tuning.turret().reloadTicks() : state.ammo() / (float) Tuning.turret().capacity();
        bar(g, 45, rounds, state.reload() > 0 ? 0x90EDE6D8 : rounds < 0.2F ? 0xFFD8452C : 0xD0EDE6D8);
        String text = Integer.toString(state.ammo());
        g.drawString(mc.font, text, 54, 16, ink, true);
        ps.popPose();
    }

    private static void bar(GuiGraphics g, int x, float level, int color) {
        g.fill(x - 1, -26, x + 4, 26, 0x70000000);
        g.fill(x, 25 - Math.round(50 * Mth.clamp(level, 0, 1)), x + 3, 25, color);
    }
}
