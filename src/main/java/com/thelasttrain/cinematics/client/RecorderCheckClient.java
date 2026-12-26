package com.thelasttrain.cinematics.client;

import com.thelasttrain.LastTrain;
import com.thelasttrain.cinematics.RecorderCheck;
import com.thelasttrain.cinematics.StudioPayloads;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Plays the camera operator for {@link RecorderCheck}, with the same commands, keys and messages a person would use. */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
final class RecorderCheckClient {
    private static final boolean ON = System.getProperty("lasttrain.bot", "").equals("ui_camera");
    private static String step = "";
    private static int age;
    private static int rejoin;
    private static long playedAt;
    private static boolean measuring;
    private static Vec3 lastPos;
    private static Vec3 lastStep;
    private static double roughest;
    private static double longest;
    private static int frames;

    private RecorderCheckClient() {}

    private static void check(String name, boolean ok, String detail) {
        LastTrain.LOG.info("RECORDER {} {}: {}", ok ? "PASS" : "FAIL", name, detail);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void signal(ClientChatReceivedEvent.System event) {
        String text = event.getMessage().getString();
        if (!ON) {
            return;
        }
        if (text.startsWith(RecorderCheck.SIGNAL)) {
            event.setCanceled(true);
            step = text.substring(RecorderCheck.SIGNAL.length());
            age = 0;
        } else {
            LastTrain.LOG.info("recorder: the server says \"{}\"", text);
        }
    }

    private static void command(String s) {
        Minecraft.getInstance().player.connection.sendCommand("lasttrain cinematic " + s);
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!ON) {
            return;
        }
        if (rejoin > 0 && --rejoin == 0) {
            String address = System.getProperty("lasttrain.address", "");
            ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(address), new ServerData("test", address, ServerData.Type.OTHER), false, null);
        }
        if (mc.player == null) {
            return;
        }
        if (step.isEmpty()) {
            if (mc.screen == null && mc.player.tickCount > 40 && mc.player.tickCount % 10 == 0) {
                mc.player.swing(InteractionHand.MAIN_HAND);
            }
            return;
        }
        age++;
        String[] s = step.split(" ");
        switch (s[0]) {
            case "denied" -> {
                if (age == 2) {
                    command("on");
                    PacketDistributor.sendToServer(new StudioPayloads.Speed(0.1F));
                    PacketDistributor.sendToServer(new StudioPayloads.Move(0, 200, 0, 0, 0));
                }
            }
            case "on" -> {
                if (age == 2) {
                    command("on");
                }
            }
            case "mobs" -> {
                if (age == 3) {
                    circle(new Vec3(Double.parseDouble(s[1]), Double.parseDouble(s[2]) + 1.4, Double.parseDouble(s[3])));
                } else if (age == 60) {
                    save("mobs");
                }
            }
            case "slow" -> {
                if (age == 1) {
                    Studio.setSlow(true);
                }
            }
            case "normal" -> {
                if (age == 1) {
                    Studio.setSlow(false);
                }
            }
            case "relog" -> {
                if (age == 1) {
                    Studio.setSlow(true);
                } else if (age == 6) {
                    step = "";
                    rejoin = 60;
                    mc.level.disconnect();
                    mc.disconnect();
                }
            }
            case "train" -> train();
            case "path" -> path();
            case "views" -> views(mc);
            case "shot" -> {
                if (age == 1) {
                    command("shot tunnel.cam_blast_door");
                }
            }
            case "off", "aboard_off" -> {
                if (age == 2) {
                    command("off");
                } else if (age == 20) {
                    check("control returned (" + s[0] + ")", !Studio.active() && StudioWorld.time() < 0, "camera " + Studio.active());
                }
            }
            case "aboard_on" -> {
                if (age == 2) {
                    command("on");
                } else if (age == 25) {
                    check("starts aboard", CameraRig.frame() == 2, "frame of reference " + CameraRig.frame());
                }
            }
            default -> {
            }
        }
    }

    /** Round and round through the middle of the pack, at the height of their heads. */
    private static void circle(Vec3 middle) {
        CameraPath p = new CameraPath("circle");
        for (int i = 0; i <= 12; i++) {
            double a = i * Math.PI / 3;
            p.add(new CameraPath.Key(i, middle.add(Math.cos(a) * 1.5, 0, Math.sin(a) * 1.5), (float) Math.toDegrees(a) + 180, 5, 0, 70, CameraPath.Ease.SMOOTH));
        }
        PathPlayer.open(p);
        Studio.playNow();
    }

    private static void train() {
        if (age == 20) {
            CameraRig.jump(2, new Vec3(10, 3.6, 7), 118, 6, 0, 60);
        } else if (age == 60 || age == 100) {
            Photo.order("train_" + age, 1920, 1080);
        }
    }

    /** The curve itself: through every keyframe, the short way round, no overshoot of the lens, holds before a cut, shifts later keyframes. */
    private static void maths() {
        CameraPath p = new CameraPath("maths");
        p.add(new CameraPath.Key(0, new Vec3(0, 0, 0), 170, 0, 0, 70, CameraPath.Ease.SMOOTH));
        p.add(new CameraPath.Key(4, new Vec3(9, 1, 3), 10, 5, 0, 30, CameraPath.Ease.CUT));
        p.add(new CameraPath.Key(2, new Vec3(5, 2, 0), -170, 20, 10, 40, CameraPath.Ease.SMOOTH));
        p.add(new CameraPath.Key(6, new Vec3(20, 0, 0), 0, 0, 0, 90, CameraPath.Ease.LINEAR));
        p.add(new CameraPath.Key(8, new Vec3(30, 0, 0), 0, 0, 0, 90, CameraPath.Ease.SMOOTH));
        double worst = 0;
        for (CameraPath.Key k : p.keys) {
            worst = Math.max(worst, p.at(k.time()).pos().distanceTo(k.pos()));
        }
        float yaw = p.at(1).yaw();
        float narrowest = 200;
        for (float t = 0; t <= 4; t += 0.02F) {
            narrowest = Math.min(narrowest, p.at(t).fov());
        }
        boolean held = p.at(5.99F).pos().equals(new Vec3(9, 1, 3));
        double even = p.at(6.5F).pos().x;
        p.retime(2, 5);
        boolean moved = p.keys.get(3).time() == 7 && p.keys.get(4).time() == 9 && p.keys.get(1).time() == 2;
        check("path curve", worst < 1.0E-6 && yaw > 170 && yaw < 190 && narrowest >= 30 && held && Math.abs(even - 22.5) < 1.0E-4 && moved, String.format(Locale.ROOT,
            "%.6f blocks beside the keyframes, yaw %.1f between 170 and 190, narrowest lens %.2f of 30, holds before a cut %s, even speed %.2f of 22.50, later keyframes move %s",
            worst, yaw, narrowest, held, even, moved));
    }

    /** Every pair of easings meets without a jolt, except an even movement beside a rest, which is asked for. */
    private static void joints() {
        double worst = 0;
        String where = "";
        for (CameraPath.Ease first : CameraPath.Ease.values()) {
            for (CameraPath.Ease second : CameraPath.Ease.values()) {
                boolean corner = first == CameraPath.Ease.CUT || second == CameraPath.Ease.CUT || first == CameraPath.Ease.LINEAR
                    && second != CameraPath.Ease.SMOOTH && second != CameraPath.Ease.OUT || second == CameraPath.Ease.LINEAR && first != CameraPath.Ease.SMOOTH
                    && first != CameraPath.Ease.IN;
                if (corner) {
                    continue;
                }
                CameraPath p = new CameraPath("joint");
                p.add(new CameraPath.Key(0, new Vec3(0, 0, 0), 0, 0, 0, 70, CameraPath.Ease.SMOOTH));
                p.add(new CameraPath.Key(1, new Vec3(3, 1, 0), 20, 5, 0, 60, first));
                p.add(new CameraPath.Key(2.5F, new Vec3(9, 0, 4), 80, 15, 0, 50, second));
                p.add(new CameraPath.Key(4, new Vec3(12, 2, 9), 100, 25, 0, 40, CameraPath.Ease.SMOOTH));
                p.add(new CameraPath.Key(5, new Vec3(13, 2, 12), 110, 30, 0, 35, CameraPath.Ease.SMOOTH));
                float d = 0.01F;
                Vec3 before = p.at(2.5F).pos().subtract(p.at(2.5F - d).pos()).scale(1 / d);
                Vec3 after = p.at(2.5F + d).pos().subtract(p.at(2.5F).pos()).scale(1 / d);
                if (before.distanceTo(after) > worst) {
                    worst = before.distanceTo(after);
                    where = first + " to " + second;
                }
            }
        }
        check("path joints", worst < 0.4, String.format(Locale.ROOT, "largest change of speed at a keyframe %.2f m/s (%s), over every pair of easings", worst, where));
    }

    private static void path() {
        if (age == 1) {
            maths();
            joints();
            CameraPath p = new CameraPath("Flight Check!");
            p.frame = 1;
            p.add(new CameraPath.Key(0, new Vec3(12, 2, 14), 140, 4, 0, 70, CameraPath.Ease.SMOOTH));
            p.add(new CameraPath.Key(1.2F, new Vec3(9, 5, 2), 95, 15, -6, 55, CameraPath.Ease.SMOOTH));
            p.add(new CameraPath.Key(2.5F, new Vec3(3, 7.5, -12), 20, 25, 0, 80, CameraPath.Ease.IN_OUT));
            p.add(new CameraPath.Key(3.5F, new Vec3(-9, 3, -16), -40, 6, 0, 40, CameraPath.Ease.SMOOTH));
            try {
                p.save();
                CameraPath q = CameraPath.load("Flight Check!");
                check("path file", q.keys.equals(p.keys) && q.frame == 1 && q.name.equals("flight_check_"), q.name + ".json, " + q.keys.size() + " keyframes, equal "
                    + q.keys.equals(p.keys));
            } catch (IOException e) {
                check("path file", false, e.toString());
            }
            command("play flight_check_");
        } else if (age == 95) {
            CameraPath.Key end = PathPlayer.path.keys.get(PathPlayer.path.keys.size() - 1);
            CameraPath.Key now = CameraRig.key(0);
            double seconds = playedAt / 1.0E9;
            check("path playback", !PathPlayer.playing() && now.pos().distanceTo(end.pos()) < 0.01 && Math.abs(now.fov() - end.fov()) < 0.1
                && Math.abs(seconds - 3.5) < 0.15, String.format(Locale.ROOT, "%.2f of 3.5 seconds, %.4f blocks from the last keyframe", seconds, now.pos().distanceTo(end.pos())));
            check("path is smooth", frames > 60 && roughest < 2, String.format(Locale.ROOT,
                "%d frames, largest change of speed between two frames %.2f m/s, longest frame %.0f ms", frames, roughest, longest * 1000));
        }
    }

    private static long before;

    /** Watches the played path frame by frame: how long it takes, and whether the camera ever jolts. */
    @SubscribeEvent(priority = EventPriority.LOW)
    static void frame(RenderFrameEvent.Pre event) {
        long now = System.nanoTime();
        if (ON && step.equals("path") && PathPlayer.playing()) {
            if (!measuring) {
                measuring = true;
                playedAt = now;
            }
            Vec3 at = CameraRig.key(0).pos();
            double dt = (now - before) / 1.0E9;
            if (lastPos != null && dt < 0.1) {
                Vec3 speed = at.subtract(lastPos).scale(1 / dt);
                if (lastStep != null) {
                    roughest = Math.max(roughest, speed.subtract(lastStep).length());
                }
                lastStep = speed;
                longest = Math.max(longest, dt);
                frames++;
            }
            lastPos = at;
        } else if (measuring) {
            measuring = false;
            playedAt = now - playedAt;
        }
        before = now;
    }

    /** The viewfinder and every page of the panel. */
    private static void views(Minecraft mc) {
        if (age == 2) {
            CameraRig.jump(1, new Vec3(16, 4, 18), 135, 8, -4, 60);
            PathPlayer.selected = 1;
            StudioWorld.setTime(23300);
            Studio.toggleAim(1);
        } else if (age == 12) {
            save("viewfinder");
        } else if (age == 14) {
            CameraRig.setAim(null);
            Bookmarks.addHere();
            mc.setScreen(new StudioScreen());
        } else if (age >= 20 && age < 50 && age % 6 == 2 && mc.screen instanceof StudioScreen screen) {
            int page = (age - 20) / 6;
            screen.show(page, new int[] {4, 0, 0, 1, 0}[page]);
            save("panel" + (page + 1));
        } else if (age == 54) {
            mc.setScreen(null);
        } else if (age == 56) {
            StudioWorld.setWeather(StudioWorld.Weather.RAIN);
            StudioWorld.setTime(6000);
            StudioWorld.setFog(0.4F);
        } else if (age == 62) {
            save("environment");
        } else if (age == 66) {
            check("time of day for this camera only", mc.level.getLevelData().getDayTime() == 6000, "shown time " + mc.level.getLevelData().getDayTime());
            StudioWorld.reset();
        }
    }

    private static void save(String name) {
        for (int scale = 2; scale <= 3; scale++) {
            Path file = Path.of("recorder", name + "_gui" + scale + ".png");
            StudioCapture.take(1920, 1080, scale, () -> {}, () -> {}, image -> StudioCapture.write(image, file, error -> {}));
        }
    }
}
