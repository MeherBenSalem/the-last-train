package com.thelasttrain.testing.client;

import com.google.gson.JsonObject;
import com.thelasttrain.LastTrain;
import com.thelasttrain.testing.crew.TestLink;
import com.thelasttrain.testing.crew.TestMode;
import it.unimi.dsi.fastutil.floats.FloatUnaryOperator;
import java.lang.reflect.Field;
import javax.annotation.Nullable;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** An automated client, switched on with -Dlasttrain.crewbot=1..4. It joins, plays through {@link Brain}, and joins again when it is dropped. */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
public final class CrewBot {
    private static final boolean ON = TestMode.BOT > 0;
    private static final String ADDRESS = System.getProperty("lasttrain.address", "");

    private static Brain brain;
    private static int rejoinIn;
    private static double dropFor = -1;
    private static boolean ended;
    private static int screenAge;
    private static int shots;
    private static boolean paced;

    private CrewBot() {}

    /** From the test server; called on the client's main thread. */
    public static void order(JsonObject o) {
        if (o.has("end")) {
            ended = true;
        } else if (o.has("disconnect")) {
            dropFor = o.get("disconnect").getAsDouble();
        } else if (brain != null) {
            brain.order(o);
        }
    }

    /** Tells the test server something for its log. */
    static void say(JsonObject o) {
        if (Minecraft.getInstance().getConnection() != null && Minecraft.getInstance().getConnection().hasChannel(TestLink.Report.TYPE)) {
            PacketDistributor.sendToServer(new TestLink.Report(o.toString()));
        }
    }

    static void say(String what, String detail) {
        JsonObject o = new JsonObject();
        o.addProperty("what", what);
        o.addProperty("detail", detail);
        say(o);
    }

    static void picture(String name) {
        Minecraft mc = Minecraft.getInstance();
        if (shots++ < 80) {
            Screenshot.grab(mc.gameDirectory, String.format("%02d_%s.png", shots, name.replaceAll("[^a-zA-Z0-9_]+", "_")), mc.getMainRenderTarget(), m -> {});
        }
    }

    /** Before the handlers of the game, which would otherwise see the keys of the tick before. */
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.HIGH)
    static void input(MovementInputUpdateEvent event) {
        if (ON && !ended && event.getEntity() instanceof LocalPlayer p) {
            if (brain == null || brain.player() != p) {
                brain = new Brain(p, brain);
            }
            brain.tick(event.getInput());
        }
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        if (!ON) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (dropFor >= 0 && mc.level != null) {
            rejoinIn = Math.max(1, (int) (dropFor * 20));
            dropFor = -1;
            mc.level.disconnect();
            mc.disconnect(new TitleScreen());
            return;
        }
        if (mc.level == null) {
            if (!ended && rejoinIn == 0 && mc.screen instanceof DisconnectedScreen) {
                rejoinIn = 20; // the server is not up yet, or went away
            }
            if (rejoinIn > 0 && --rejoinIn == 0 && !ADDRESS.isEmpty()) {
                ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(ADDRESS),
                    new ServerData("test", ADDRESS, ServerData.Type.OTHER), false, null);
            }
            return;
        }
        keepPace(mc);
        closeScreens(mc, mc.screen);
        statistics();
        outside(mc);
    }

    /** What the last screen of the adventure says, once it has been there for four seconds. */
    private static void statistics() {
        var s = com.thelasttrain.missions.client.MissionClient.stats();
        statsAge = s == null ? 0 : statsAge + 1;
        if (statsAge == 80) {
            StringBuilder b = new StringBuilder(s.crew().size() + " rows:");
            s.crew().forEach(c -> b.append(String.format(" %s kills %d downs %d revives %d repairs %d upgrades %d walked %d;", c.name(), c.kills(), c.downs(), c.revives(), c.repairs(),
                c.upgrades(), c.metresOnFoot())));
            say("statistics", b + " " + s.seconds() + " s, chapters " + s.chapterSeconds() + ", choices " + s.choices().size());
            picture("statistics");
        }
    }

    private static int statsAge;

    /** The unmodified client follows a slower server, but never runs faster than 20 ticks. In a session with a higher rate it has to, or people would
     * walk at half the speed of everything else. */
    private static void keepPace(Minecraft mc) {
        int rate = TestMode.number("rate", 20);
        if (paced || rate <= 20) {
            return;
        }
        paced = true;
        try {
            Field f = DeltaTracker.Timer.class.getDeclaredField("targetMsptProvider");
            f.setAccessible(true);
            f.set(mc.getTimer(), (FloatUnaryOperator) normal -> mc.level == null ? normal : 1000F / rate);
            say("pace", rate + " ticks per second");
        } catch (ReflectiveOperationException e) {
            LastTrain.LOG.error("This client stays at 20 ticks per second", e);
        }
    }

    /** A person would close a screen that opened over the game. It is noted, because it interrupts what they were doing. */
    private static void closeScreens(Minecraft mc, @Nullable Screen screen) {
        if (screen == null || mc.player == null) {
            screenAge = 0;
            return;
        }
        if (++screenAge == 20) {
            if (screen instanceof DeathScreen) {
                say("died", "the vanilla death screen appeared");
                mc.player.respawn();
            } else if (screen.shouldCloseOnEsc()) {
                say("screen", "closed " + screen.getClass().getSimpleName());
                screen.onClose();
            }
        }
    }

    // Pictures from outside: "pictures_at": [{"name", "s", "side", "up"}], taken by one client when the front of the train passes.

    private static final int FRAMES = 14;
    private static final java.util.Set<String> TAKEN = new java.util.HashSet<>();
    @Nullable
    private static net.minecraft.world.entity.Entity camera;
    private static String cameraName = "";
    private static int frames;
    private static boolean hudWasHidden;

    private static void outside(Minecraft mc) {
        var t = com.thelasttrain.train.client.ClientTrain.get();
        if (t == null || camera != null || mc.player == null || TestMode.BOT != TestMode.number("camera_bot", 2) || !TestMode.config().has("pictures_at")) {
            return;
        }
        for (var e : TestMode.config().getAsJsonArray("pictures_at")) {
            JsonObject o = e.getAsJsonObject();
            String name = o.get("name").getAsString();
            double s = o.get("s").getAsDouble();
            if (TAKEN.contains(name) || t.s() < s || t.s() > s + 25) {
                continue;
            }
            TAKEN.add(name);
            var middle = t.pose(1);
            net.minecraft.world.phys.Vec3 to = middle.toWorld(0, 1.5, 0);
            double side = o.get("side").getAsDouble();
            double up = o.get("up").getAsDouble();
            for (double k : new double[] {side, -side, side * 0.7, -side * 0.7, side * 0.4, -side * 0.4}) {
                net.minecraft.world.phys.Vec3 at = middle.toWorld(k, up, 10);
                var hit = mc.level.clip(new net.minecraft.world.level.ClipContext(at, to, net.minecraft.world.level.ClipContext.Block.VISUAL,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
                if (hit.getType() != net.minecraft.world.phys.HitResult.Type.MISS || !mc.level.getBlockState(net.minecraft.core.BlockPos.containing(at)).isAir()) {
                    continue;
                }
                camera = new net.minecraft.world.entity.decoration.ArmorStand(mc.level, at.x, at.y - 1.7, at.z);
                net.minecraft.world.phys.Vec3 d = to.subtract(at);
                camera.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
                camera.setXRot((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
                camera.setYHeadRot(camera.getYRot());
                camera.setOldPosAndRot();
                cameraName = "outside_" + name;
                frames = 0;
                hudWasHidden = mc.options.hideGui;
                return;
            }
            say("picture", "no free place for the camera at " + name);
        }
    }

    /** The view leaves the player only while a frame is drawn, so that the controls never notice. */
    @SubscribeEvent
    static void look(RenderFrameEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (camera != null && mc.level != null) {
            mc.setCameraEntity(camera);
            mc.options.hideGui = true;
        }
    }

    private static void lookBack() {
        Minecraft mc = Minecraft.getInstance();
        if (camera == null || mc.player == null) {
            camera = null;
            return;
        }
        if (++frames >= FRAMES) {
            picture(cameraName);
            camera = null;
        }
        mc.setCameraEntity(mc.player);
        mc.options.hideGui = hudWasHidden;
    }

    @SubscribeEvent
    static void frame(RenderFrameEvent.Post event) {
        if (ON) {
            lookBack();
            Minecraft.getInstance().mouseHandler.releaseMouse(); // automated windows must not capture the desktop's mouse
        }
    }
}
