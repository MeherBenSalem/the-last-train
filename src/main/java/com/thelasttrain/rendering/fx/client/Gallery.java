package com.thelasttrain.rendering.fx.client;

import com.google.gson.JsonParser;
import com.thelasttrain.LastTrain;
import com.thelasttrain.configuration.ClientSettings;
import com.thelasttrain.configuration.VisualPreset;
import com.thelasttrain.environment.client.Lightning;
import com.thelasttrain.train.CarriagePose;
import com.thelasttrain.train.client.ClientTrain;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

/** Client half of the effect tests (-Dlasttrain.bot=gallery): camera, pictures and frame times on command of the scenario. */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
final class Gallery {
    private static final boolean ON = "gallery".equals(System.getProperty("lasttrain.bot"));
    private static int carriage = -1;
    private static Vec3 from;
    private static Vec3 to;
    private static String shot;
    private static String strike;
    private static int struck;
    private static boolean prepared;
    /** Skips the whole effect system, to measure the scene without it. */
    static boolean off;
    private static final List<Long> FRAMES = new ArrayList<>();
    private static final List<Long> OWN = new ArrayList<>();
    private static boolean measuring;
    private static long last;
    private static final StringBuilder REPORT = new StringBuilder("label,frames,mean_ms,p50_ms,p95_ms,p99_ms,max_ms,effects_cpu_ms,particles,quads,lights,chunks,lumps\n");
    static long ownTime;
    static int quads;

    private Gallery() {}

    @SubscribeEvent
    static void chat(ClientChatReceivedEvent.System event) throws Exception {
        String line = event.getMessage().getString();
        if (!ON || !line.startsWith("fxg ")) {
            return;
        }
        event.setCanceled(true);
        String[] a = line.split(" ");
        switch (a[1]) {
            case "cam" -> {
                carriage = Integer.parseInt(a[2]);
                from = new Vec3(Double.parseDouble(a[3]), Double.parseDouble(a[4]), Double.parseDouble(a[5]));
                to = new Vec3(Double.parseDouble(a[6]), Double.parseDouble(a[7]), Double.parseDouble(a[8]));
            }
            case "shot" -> shot = a[2];
            case "strike" -> strike = a[2].equals("-") ? null : a[2];
            case "clear" -> FxPipeline.reset();
            case "preset" -> {
                off = a[2].equals("OFF");
                if (!off) {
                    ClientSettings.setPreset(VisualPreset.valueOf(a[2]));
                }
            }
            case "scenery" -> scenery(Double.parseDouble(a[2]));
            case "haven" -> {
                double s = Double.parseDouble(a[2]);
                Scenery.add(JsonParser.parseString(String.format(Locale.ROOT, "{\"items\":[{\"kind\":\"lighthouse\",\"group\":\"haven_lighthouse\",\"on\":false,\"s\":%f,\"side\":38,\"dy\":15},"
                    + "{\"kind\":\"funnel\",\"group\":\"haven_ship\",\"s\":%f,\"side\":-30,\"dy\":7}]}", s - 20, s + 6)).getAsJsonObject(), "test");
            }
            case "free" -> from = null;
            case "settings" -> {
                ClientSettings.setCameraShake(Float.parseFloat(a[2]));
                ClientSettings.setFlashes(Float.parseFloat(a[2]));
                ClientSettings.setDistortion(Float.parseFloat(a[2]));
            }
            case "watch" -> Watch.command(a);
            case "warmup" -> Minecraft.getInstance().options.framerateLimit().set(260);
            case "perf" -> perf(a);
            default -> LastTrain.LOG.error("Gallery: unknown command {}", line);
        }
    }

    private static void scenery(double s) {
        StringBuilder b = new StringBuilder("{\"items\":[");
        String[] items = {
            "\"kind\":\"machine\",\"type\":\"fan\",\"s\":%f,\"side\":12,\"dy\":1.2,\"yaw\":90", "\"kind\":\"machine\",\"type\":\"gear\",\"s\":%f,\"side\":12,\"dy\":1.0,\"yaw\":70",
            "\"kind\":\"machine\",\"type\":\"pump\",\"s\":%f,\"side\":13,\"dy\":-4,\"yaw\":60", "\"kind\":\"machine\",\"type\":\"crane\",\"s\":%f,\"side\":9,\"dy\":9",
            "\"kind\":\"machine\",\"type\":\"radar\",\"s\":%f,\"side\":10,\"dy\":2", "\"kind\":\"searchlight\",\"s\":%f,\"side\":18,\"dy\":9,\"color\":\"#FF5A48\",\"yaw\":120",
            "\"kind\":\"beacon\",\"rotate\":1,\"s\":%f,\"side\":8,\"dy\":3,\"color\":\"#FF3A22\"", "\"kind\":\"beacon\",\"s\":%f,\"side\":11,\"dy\":7,\"color\":\"#FF2A1A\"",
            "\"kind\":\"fire\",\"s\":%f,\"side\":10,\"dy\":-3,\"radius\":1.1", "\"kind\":\"lamp\",\"down\":1,\"s\":%f,\"side\":7,\"dy\":6,\"radius\":10",
            "\"kind\":\"arc\",\"s\":%f,\"side\":8,\"dy\":2,\"chance\":0.25", "\"kind\":\"steam\",\"s\":%f,\"side\":7,\"dy\":-1,\"yaw\":90"};
        for (int i = 0; i < items.length; i++) {
            b.append(i == 0 ? "{" : ",{").append(String.format(Locale.ROOT, items[i], s - 22 + i * 2.6)).append('}');
        }
        Scenery.add(JsonParser.parseString(b.append("]}").toString()).getAsJsonObject(), "test");
    }

    @SubscribeEvent
    static void before(RenderFrameEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (!ON || p == null) {
            return;
        }
        if (!prepared) {
            prepared = true;
            mc.options.hideGui = true;
            mc.getWindow().setWindowed(1280, 720);
        }
        if (from == null) {
            return;
        }
        Vec3 a = from;
        Vec3 b = to;
        ClientTrain t = ClientTrain.get();
        if (carriage >= 0 && t != null) {
            CarriagePose pose = t.framePose(carriage, event.getPartialTick().getGameTimeDeltaPartialTick(true));
            a = pose.toWorld(a);
            b = pose.toWorld(b);
        }
        Vec3 d = b.subtract(a);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()));
        p.setPos(a.x, a.y - p.getEyeHeight(), a.z);
        p.xo = p.xOld = p.getX();
        p.yo = p.yOld = p.getY();
        p.zo = p.zOld = p.getZ();
        p.setDeltaMovement(Vec3.ZERO);
        p.setYRot(yaw);
        p.setXRot(pitch);
        p.yRotO = yaw;
        p.xRotO = pitch;
    }

    @SubscribeEvent
    static void after(RenderFrameEvent.Post event) {
        if (!ON) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        mc.mouseHandler.releaseMouse();
        if (measuring) {
            long now = System.nanoTime();
            if (last != 0) {
                FRAMES.add(now - last);
                OWN.add(ownTime);
            }
            last = now;
        }
        ownTime = 0;
        Watch.frame(mc);
        if (shot != null) {
            Screenshot.grab(mc.gameDirectory, shot + ".png", mc.getMainRenderTarget(), m -> {});
            shot = null;
        }
        if (strike != null && from != null && Lightning.visibleNow() != null) { // turn towards the bolt; the next frame has it
            Vec3 at = Lightning.visibleNow();
            carriage = -1;
            from = mc.gameRenderer.getMainCamera().getPosition();
            to = from.add(at.subtract(from).with(net.minecraft.core.Direction.Axis.Y, 0).normalize().scale(100)).add(0, 28, 0);
            if (struck++ > 0) {
                shot = strike;
                strike = null;
                struck = 0;
            }
        }
    }

    /** Checks that shaking never moves the aim and that the comfort settings really switch things off. */
    private static final class Watch {
        private static boolean on;
        private static float yaw;
        private static float pitch;
        private static double shift;
        private static double roll;
        private static double aim;
        private static double turned;
        private static double flash;
        private static double light;
        private static int warps;

        static void command(String[] a) {
            LocalPlayer p = Minecraft.getInstance().player;
            if (a[2].equals("start")) {
                on = true;
                yaw = p.getYRot();
                pitch = p.getXRot();
                shift = roll = aim = turned = flash = light = warps = 0;
                return;
            }
            on = false;
            boolean strong = a[3].equals("on");
            String seen = String.format(Locale.ROOT, "%s: camera moved %.3f blocks, rolled %.2f degrees, crosshair off by %.4f degrees, player turned %.4f degrees, screen flash %.2f, lightning %.2f, %d distortions",
                a[2], shift, roll, aim, turned, flash, light, warps);
            check(aim < 0.05 && turned < 0.001, "the aim stays, " + seen);
            check(strong ? shift > 0.03 && roll > 0.3 && flash > 0.2 && light > 0.1 && warps > 0 : shift < 1.0E-4 && roll < 1.0E-4 && flash == 0 && light == 0 && warps == 0,
                (strong ? "everything is there, " : "everything is off, ") + seen);
        }

        private static void check(boolean good, String what) {
            LastTrain.LOG.info("FXCHECK {}: {}", good ? "ok" : "problem", what);
        }

        static void frame(Minecraft mc) {
            if (!on) {
                return;
            }
            float partial = mc.getTimer().getGameTimeDeltaPartialTick(true);
            net.minecraft.client.Camera c = mc.gameRenderer.getMainCamera();
            shift = Math.max(shift, c.getPosition().distanceTo(mc.player.getEyePosition(partial)));
            roll = Math.max(roll, Math.abs(c.getRoll()));
            Vec3 look = mc.player.getViewVector(partial);
            double dot = look.x * c.getLookVector().x() + look.y * c.getLookVector().y() + look.z * c.getLookVector().z();
            aim = Math.max(aim, Math.toDegrees(Math.acos(Math.min(1, dot))));
            turned = Math.max(turned, Math.max(Math.abs(mc.player.getYRot() - yaw), Math.abs(mc.player.getXRot() - pitch)));
            flash = Math.max(flash, ScreenFlash.level());
            light = Math.max(light, Lightning.brightness());
            warps = Math.max(warps, FxPipeline.warps());
        }
    }

    private static void perf(String[] a) throws Exception {
        switch (a[2]) {
            case "start" -> {
                FRAMES.clear();
                OWN.clear();
                last = 0;
                measuring = true;
            }
            case "stop" -> {
                measuring = false;
                long[] f = FRAMES.stream().mapToLong(Long::longValue).sorted().toArray();
                double mean = Arrays.stream(f).average().orElse(0) / 1.0E6;
                double own = OWN.stream().mapToLong(Long::longValue).average().orElse(0) / 1.0E6;
                REPORT.append(String.format(Locale.ROOT, "%s,%d,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%d,%d,%d,%d,%d%n", a[3], f.length, mean, f[f.length / 2] / 1.0E6,
                    f[f.length * 95 / 100] / 1.0E6, f[f.length * 99 / 100] / 1.0E6, f[f.length - 1] / 1.0E6, own, Particles.count(), quads, SceneLights.count(),
                    Pieces.count(), Pieces.lumps()));
            }
            default -> {
                Files.writeString(Path.of("fx_perf.csv"), REPORT.toString());
                LastTrain.LOG.info("FX PERF\n{}", REPORT);
            }
        }
    }
}
