package com.thelasttrain.creatures.boss.client;

import com.thelasttrain.LastTrain;
import com.thelasttrain.creatures.boss.brute.BruteEntity;
import com.thelasttrain.creatures.boss.colossus.ColossusEntity;
import com.thelasttrain.creatures.boss.rig.Skeleton;
import com.thelasttrain.railway.RailRoute;
import com.thelasttrain.train.CarriagePose;
import com.thelasttrain.train.client.ClientTrain;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

/**
 * Client half of the boss tests (-Dlasttrain.bot=bossgallery): places the camera and takes pictures when the scenario says so, and measures in
 * every frame whether planted feet slide and whether the Colossus moves evenly beside the train.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
final class BossGallery {
    private static final boolean ON = "bossgallery".equals(System.getProperty("lasttrain.bot"));
    private static final int[] FEET = {Skeleton.COLOSSUS.bone("foot_l"), Skeleton.COLOSSUS.bone("foot_r")};

    private static String frame = "";
    private static Vec3 from = Vec3.ZERO;
    private static Vec3 to = Vec3.ZERO;
    private static String shot;
    private static boolean prepared;
    private static long last;
    private static final List<Double> TIMES = new ArrayList<>();
    private static final List<Double> SLIDES = new ArrayList<>();
    private static final List<Double> LEAPS = new ArrayList<>();
    private static final Vec3[] FOOT = new Vec3[2];
    private static final Vec3[] PRINT = new Vec3[2];
    private static double rel = Double.NaN;

    private BossGallery() {}

    @SubscribeEvent
    static void chat(ClientChatReceivedEvent.System event) {
        String line = event.getMessage().getString();
        if (!ON || !line.startsWith("bossg ")) {
            return;
        }
        event.setCanceled(true);
        String[] a = line.split(" ");
        switch (a[1]) {
            case "cam" -> {
                frame = a[2];
                from = new Vec3(Double.parseDouble(a[3]), Double.parseDouble(a[4]), Double.parseDouble(a[5]));
                to = new Vec3(Double.parseDouble(a[6]), Double.parseDouble(a[7]), Double.parseDouble(a[8]));
            }
            case "shot" -> shot = a[2];
            case "report" -> report(a[2]);
            default -> LastTrain.LOG.error("BossGallery: unknown command {}", line);
        }
    }

    private static Entity boss() {
        for (Entity e : Minecraft.getInstance().level.entitiesForRendering()) {
            if (e instanceof ColossusEntity || e instanceof BruteEntity) {
                return e;
            }
        }
        return null;
    }

    /** t0 to t3: a carriage's frame. b: the boss, along the line. w: the world. */
    private static Vec3 place(Vec3 v, float partial) {
        ClientTrain t = ClientTrain.get();
        if (frame.startsWith("t") && t != null) {
            return t.framePose(frame.charAt(1) - '0', partial).toWorld(v);
        }
        Entity e = frame.equals("b") ? boss() : null;
        if (e == null) {
            return frame.equals("b") ? null : v;
        }
        Vec3 at = e instanceof ColossusEntity c ? c.body.position(partial) : e.getPosition(partial);
        float yaw = e.getViewYRot(partial);
        if (e instanceof ColossusEntity && t != null) {
            Vec3 d = t.route().tangent(t.route().nearest(at));
            yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        }
        return new CarriagePose(at.x, at.y, at.z, Math.toRadians(yaw), 0).toWorld(v);
    }

    @SubscribeEvent
    static void before(RenderFrameEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (!ON || p == null || mc.level == null) {
            return;
        }
        if (!prepared) {
            prepared = true;
            mc.options.hideGui = true;
            mc.getWindow().setWindowed(1280, 720);
        }
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        Vec3 a = frame.isEmpty() ? null : place(from, partial);
        Vec3 b = frame.isEmpty() ? null : place(to, partial);
        if (a == null || b == null) {
            return;
        }
        Vec3 d = b.subtract(a);
        p.setPos(a.x, a.y - p.getEyeHeight(), a.z);
        p.xo = p.xOld = p.getX();
        p.yo = p.yOld = p.getY();
        p.zo = p.zOld = p.getZ();
        p.setDeltaMovement(Vec3.ZERO);
        p.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
        p.setXRot((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
        p.yRotO = p.getYRot();
        p.xRotO = p.getXRot();
    }

    @SubscribeEvent
    static void after(RenderFrameEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!ON || mc.level == null) {
            return;
        }
        mc.mouseHandler.releaseMouse();
        long now = System.nanoTime();
        double ms = (now - last) / 1.0E6;
        last = now;
        if (ms < 1000) {
            TIMES.add(ms);
        }
        measure(event.getPartialTick().getGameTimeDeltaPartialTick(true), ms / 1000);
        if (shot != null) {
            Screenshot.grab(mc.gameDirectory, shot + ".png", mc.getMainRenderTarget(), m -> {});
            shot = null;
        }
    }

    private static void measure(float partial, double seconds) {
        ClientTrain t = ClientTrain.get();
        if (!(boss() instanceof ColossusEntity c) || t == null) {
            rel = Double.NaN;
            return;
        }
        for (int i = 0; i < 2; i++) {
            Vec3 print = c.body.planted(i);
            Vec3 foot = c.body.toWorld(c.body.pose(partial, c::carriage).place(FEET[i]), partial);
            if (print != null && print.equals(PRINT[i]) && FOOT[i] != null) {
                SLIDES.add(foot.subtract(FOOT[i]).horizontalDistance());
            }
            FOOT[i] = foot;
            PRINT[i] = print;
        }
        RailRoute r = t.route();
        double s = r.nearest(c.body.position(partial));
        double train = t.prevS() + (t.s() - t.prevS()) * partial;
        double at = s - train;
        if (!Double.isNaN(rel) && seconds < 0.1 && seconds > 0.002) {
            LEAPS.add(Math.abs(at - rel) / seconds);
        }
        rel = at;
    }

    private static String summary(List<Double> l) {
        if (l.isEmpty()) {
            return "none";
        }
        Collections.sort(l);
        return String.format(Locale.ROOT, "n %d, median %.4f, 99%% %.4f, most %.4f", l.size(), l.get(l.size() / 2), l.get((int) (l.size() * 0.99)), l.getLast());
    }

    private static void report(String name) {
        LastTrain.LOG.info("BOSSCLIENT {}: frame ms {} | planted feet slide, blocks per frame: {} | speed relative to the train, m/s: {}", name, summary(TIMES),
            summary(SLIDES), summary(LEAPS));
        TIMES.clear();
        SLIDES.clear();
        LEAPS.clear();
    }
}
