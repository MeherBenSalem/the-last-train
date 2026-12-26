package com.thelasttrain.cinematics.client;

import com.thelasttrain.LastTrain;
import com.thelasttrain.cinematics.StudioPayloads;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.CarriageEntity;
import com.thelasttrain.train.client.ClientTrain;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The recording camera on the operator's client. It works per frame and in real time, because in slow motion the client's own ticks become
 * rare as well. The player itself is only carried along, so that chunks, sounds and other players' effects arrive where the camera is.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
public final class Studio {
    /** Real seconds between two reports of the camera's place. */
    private static final double REPORT = 0.05;

    /** Whether the viewfinder is drawn. */
    static boolean guides = true;
    /** Whether chapter cards, subtitles and the statistics appear in the picture. */
    static boolean overlays;
    /** Share of the normal speed that the slow motion key asks for. */
    static float slowRate = 0.25F;

    private static boolean on;
    private static boolean slowAllowed;
    private static long lastNanos;
    /** Where the player was put last. A different place means that the server has moved it. */
    @Nullable
    private static Vec3 placed;
    private static float placedYaw;
    private static float placedPitch;
    private static double reportedAt;
    private static Vec3 reported = Vec3.ZERO;
    private static float reportedYaw;
    private static float reportedPitch;

    private Studio() {}

    // ------------------------------------------------------------------ questions

    /** True while this client is a recording camera. */
    public static boolean active() {
        Minecraft mc = Minecraft.getInstance();
        return on && mc.player != null && mc.level != null;
    }

    /** True while nothing but the picture may be on screen: during a picture and while a path plays. */
    public static boolean clean() {
        return Photo.taking() || PathPlayer.playing();
    }

    public static boolean overlays() {
        return overlays;
    }

    /** The share of normal speed at which the world runs. */
    static float worldSpeed() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 1 : Math.min(1, mc.level.tickRateManager().tickrate() / 20);
    }

    // ------------------------------------------------------------------ from the server

    public static void accept(StudioPayloads.State p) {
        slowAllowed = p.slowMotion();
        Minecraft mc = Minecraft.getInstance();
        if (p.on() && !on && mc.player != null) {
            on = true;
            int carriage = TrainPhysics.ride(mc.player).carriage;
            CameraRig.setAim(null);
            fromPlayer(mc.player);
            if (carriage >= 0) {
                CameraRig.setFrame(carriage, 1); // someone who starts aboard stays aboard
            }
            placed = null;
            mc.getToasts().clear(); // new ones are refused from now on
            Viewfinder.notice(I18n.get("studio.lasttrain.welcome", StudioKeys.PANEL.getTranslatedKeyMessage().getString()));
        } else if (!p.on() && on) {
            end();
        }
    }

    public static void accept(StudioPayloads.Order o) {
        if (!active()) {
            return;
        }
        switch (o.verb()) {
            case "goto" -> Bookmarks.go(o.name());
            case "shot" -> {
                if (!o.name().isEmpty()) {
                    Bookmarks.go(o.name());
                }
                Photo.order(o.name(), o.a(), o.b());
            }
            case "play" -> play(o.name());
            case "stop" -> PathPlayer.stop();
            default -> LastTrain.LOG.warn("Unknown camera order {}", o.verb());
        }
    }

    private static void play(String name) {
        try {
            if (!name.equals(PathPlayer.path.name) || PathPlayer.path.keys.isEmpty()) {
                PathPlayer.open(CameraPath.load(name));
            }
            playNow();
        } catch (IOException e) {
            Viewfinder.notice(I18n.get("studio.lasttrain.no_path", name));
        }
    }

    static void playNow() {
        if (!PathPlayer.play(partial())) {
            Viewfinder.notice(I18n.get(PathPlayer.path.keys.size() < 2 ? "studio.lasttrain.needs_keys" : "studio.lasttrain.needs_train"));
        }
    }

    private static void end() {
        on = false;
        LocalPlayer p = Minecraft.getInstance().player;
        if (p != null && !p.isSpectator()) {
            p.noPhysics = false; // as on the server: the train carries nobody who passes through walls
        }
        placed = null;
        PathPlayer.stop();
        CameraRig.setAim(null);
        StudioWorld.reset();
        Photo.cancel();
    }

    @SubscribeEvent
    static void leave(ClientPlayerNetworkEvent.LoggingOut event) {
        end();
    }

    // ------------------------------------------------------------------ every frame

    static float partial() {
        return Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
    }

    private static void fromPlayer(LocalPlayer p) {
        CameraRig.jump(CameraRig.WORLD, p.getEyePosition(), p.getYRot(), p.getXRot(), 0, on && placed != null ? CameraRig.fov() : CameraRig.NORMAL_FOV);
    }

    /** Before {@link StudioCapture}, which draws its pictures at normal priority. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    static void frame(RenderFrameEvent.Pre event) {
        long nanos = Util.getNanos();
        float dt = Math.min(0.1F, (nanos - lastNanos) / 1.0E9F);
        lastNanos = nanos;
        if (!active()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        float turnYaw = 0;
        float turnPitch = 0;
        if (placed != null) {
            if (p.position().distanceToSqr(placed) > 0.25) {
                PathPlayer.stop();
                fromPlayer(p); // teleported by a command
            } else {
                turnYaw = Mth.wrapDegrees(p.getYRot() - placedYaw);
                turnPitch = p.getXRot() - placedPitch;
            }
        }
        StudioKeys.frame(partial);
        if (!PathPlayer.update(dt, partial)) {
            Options o = mc.options;
            boolean free = mc.screen == null;
            Vec3 move = free ? new Vec3(axis(o.keyLeft, o.keyRight), axis(o.keyJump, o.keyShift), axis(o.keyUp, o.keyDown)) : Vec3.ZERO;
            if (free) {
                CameraRig.setRoll(CameraRig.roll() + (float) axis(StudioKeys.ROLL_RIGHT, StudioKeys.ROLL_LEFT) * 30 * dt);
            }
            CameraRig.update(dt, partial, move, free && o.keySprint.isDown() ? 4 : 1, turnYaw, turnPitch);
        }
        PathPlayer.sample(dt);
        place(p, CameraRig.view(partial));
        report(nanos / 1.0E9);
        Photo.frame();
    }

    private static double axis(KeyMapping plus, KeyMapping minus) {
        return (plus.isDown() ? 1 : 0) - (minus.isDown() ? 1 : 0);
    }

    private static void place(LocalPlayer p, CameraRig.View v) {
        p.setPos(v.pos().x, v.pos().y - p.getEyeHeight(), v.pos().z);
        p.setOldPosAndRot();
        p.setDeltaMovement(Vec3.ZERO);
        p.setYRot(v.yaw());
        p.setXRot(Mth.clamp(v.pitch(), -90, 90));
        p.setYHeadRot(p.getYRot());
        p.yRotO = p.getYRot();
        p.xRotO = p.getXRot();
        placed = p.position();
        placedYaw = p.getYRot();
        placedPitch = p.getXRot();
    }

    /** Vanilla reports only while the player's chunk is loaded, which it is not right after a jump to a distant bookmark. */
    private static void report(double now) {
        boolean changed = reported.distanceToSqr(placed) > 1.0E-6 || Math.abs(reportedYaw - placedYaw) > 0.05F || Math.abs(reportedPitch - placedPitch) > 0.05F;
        if (now - reportedAt >= (changed ? REPORT : 1)) {
            reportedAt = now;
            reported = placed;
            reportedYaw = placedYaw;
            reportedPitch = placedPitch;
            PacketDistributor.sendToServer(new StudioPayloads.Move(placed.x, placed.y, placed.z, placedYaw, placedPitch));
        }
    }

    // ------------------------------------------------------------------ actions of the keys and the panel

    /** The nearest carriage, or the world when the camera already travels with one. */
    static void toggleFrame(float partial) {
        if (CameraRig.frame() != CameraRig.WORLD) {
            CameraRig.setFrame(CameraRig.WORLD, partial);
        } else {
            ClientTrain t = ClientTrain.get();
            if (t == null) {
                Viewfinder.notice(I18n.get("studio.lasttrain.needs_train"));
                return;
            }
            Vec3 at = CameraRig.view(partial).pos();
            int best = 0;
            for (int i = 1; i < t.carriages(); i++) {
                if (t.framePose(i, partial).origin().distanceToSqr(at) < t.framePose(best, partial).origin().distanceToSqr(at)) {
                    best = i;
                }
            }
            CameraRig.setFrame(best, partial);
        }
        Viewfinder.notice(I18n.get("studio.lasttrain.frame_now", frameName(CameraRig.frame())));
    }

    static String frameName(int frame) {
        return I18n.get("studio.lasttrain.frame." + (frame < 0 ? "world" : Integer.toString(frame)));
    }

    /** Keeps what is in the middle of the picture in the middle: a creature or player, otherwise the carriage closest to it. */
    static void toggleAim(float partial) {
        if (CameraRig.aim() != null) {
            CameraRig.setAim(null);
            Viewfinder.notice(I18n.get("studio.lasttrain.aim_off"));
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        CameraRig.View v = CameraRig.view(partial);
        Vec3 look = Vec3.directionFromRotation(v.pitch(), v.yaw());
        Entity nearest = null;
        double best = Double.MAX_VALUE;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e == mc.player || e.isSpectator() || e.isInvisible()) {
                continue;
            }
            Optional<Vec3> hit = e.getBoundingBox().inflate(0.2 + e.distanceTo(mc.player) * 0.012).clip(v.pos(), v.pos().add(look.scale(220)));
            if (hit.isPresent() && hit.get().distanceToSqr(v.pos()) < best) {
                best = hit.get().distanceToSqr(v.pos());
                nearest = e;
            }
        }
        ClientTrain t = ClientTrain.get();
        int carriage = nearest instanceof CarriageEntity c && t != null && c.index() < t.carriages() ? c.index() : -1;
        if (nearest != null && carriage < 0) {
            CameraRig.setAim(new CameraRig.Aim(-1, nearest.getId()));
            Viewfinder.notice(I18n.get("studio.lasttrain.aim_on", nearest.getDisplayName().getString()));
            return;
        }
        double closest = Math.cos(Math.toRadians(20));
        for (int i = 0; nearest == null && t != null && i < t.carriages(); i++) {
            double cos = t.framePose(i, partial).toWorld(0, 2.4, 0).subtract(v.pos()).normalize().dot(look);
            if (cos > closest) {
                closest = cos;
                carriage = i;
            }
        }
        if (carriage >= 0) {
            CameraRig.setAim(new CameraRig.Aim(carriage, -1));
            Viewfinder.notice(I18n.get("studio.lasttrain.aim_on", frameName(carriage)));
        } else {
            Viewfinder.notice(I18n.get("studio.lasttrain.aim_nothing"));
        }
    }

    static void setSlow(boolean slow) {
        if (slow && !slowAllowed) {
            Viewfinder.notice(I18n.get("studio.lasttrain.slow_motion_off"));
            return;
        }
        PacketDistributor.sendToServer(new StudioPayloads.Speed(slow ? slowRate : 1));
    }

    static boolean slow() {
        return worldSpeed() < 0.995F;
    }

    static String freshName(String start) {
        List<String> saved = CameraPath.saved();
        int n = 1;
        while (saved.contains(start + "_" + n) || PathPlayer.path.name.equals(start + "_" + n)) {
            n++;
        }
        return start + "_" + n;
    }

    // ------------------------------------------------------------------ taking over from the player

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void fov(ViewportEvent.ComputeFov event) {
        if (active()) {
            event.setFOV(CameraRig.view((float) event.getPartialTick()).fov());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void walk(MovementInputUpdateEvent event) {
        if (active()) {
            var in = event.getInput();
            in.forwardImpulse = 0;
            in.leftImpulse = 0;
            in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
        }
    }

    /** No attacks, no spectating through someone's eyes, no picking. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void use(InputEvent.InteractionKeyMappingTriggered event) {
        if (active()) {
            event.setCanceled(true);
            event.setSwingHand(false);
        }
    }

    /** The middle button would open vanilla's spectator menu. */
    @SubscribeEvent
    static void button(InputEvent.MouseButton.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getButton() == 2 && active() && mc.screen == null && mc.mouseHandler.isMouseGrabbed()) {
            event.setCanceled(true);
        }
    }

    /** The wheel sets the flying speed, with Alt the lens. */
    @SubscribeEvent
    static void wheel(InputEvent.MouseScrollingEvent event) {
        if (active() && Minecraft.getInstance().screen == null) {
            float notches = (float) event.getScrollDeltaY();
            if (Screen.hasAltDown()) {
                CameraRig.setFov(CameraRig.fov() * (float) Math.pow(0.94, notches));
            } else {
                CameraRig.speed = Mth.clamp(CameraRig.speed * (float) Math.pow(1.18, notches), 0.25F, 120);
            }
            Viewfinder.touch();
            event.setCanceled(true);
        }
    }

    /** Keys the camera uses must not also open advancements, reload a weapon or change the spectator menu. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void swallow(ClientTickEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (!active() || mc.screen != null) {
            return;
        }
        for (KeyMapping k : mc.options.keyMappings) {
            if (StudioKeys.clashes(k)) {
                while (k.consumeClick()) {
                    // taken
                }
            }
        }
        for (KeyMapping k : mc.options.keyHotbarSlots) {
            while (k.consumeClick()) {
                // the spectator menu
            }
        }
    }
}
