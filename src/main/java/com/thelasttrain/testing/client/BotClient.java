package com.thelasttrain.testing.client;

import com.thelasttrain.LastTrain;
import com.thelasttrain.physics.RideState;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.CarriagePose;
import com.thelasttrain.train.client.ClientTrain;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

/**
 * Drives a real client through its normal movement input, enabled with -Dlasttrain.bot=stand|walk|jump|roof. Records, for every rendered
 * frame, where the camera and the other players appear relative to the carriage.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
public final class BotClient {
    private static final String ROLE = System.getProperty("lasttrain.bot", "");
    /** Carriage, x, z, and 1 to climb a ladder here. */
    private static final double[][] WALK = {
        {0, 1.2, 5, 0}, {0, 1.25, 2, 0}, {0, 1.25, -6.6, 0}, {0, 0, -7.2, 0}, {1, 0, 7, 0}, {1, 0, -7, 0}, {2, 0, 7, 0}, {2, 0, -7, 0}, {3, 0, 7, 0}, {3, 0, -5, 0},
        {3, 0, 7, 0}, {2, 0, -7, 0}, {2, 0, 7, 0}, {1, 0, -7, 0}, {1, 0, 7, 0}, {0, 0, -7.2, 0}, {0, 1.25, -6.6, 0}, {0, 1.25, 2, 0}};
    private static final double[][] JUMP = {{2, 1.4, 5, 0}, {2, -1.4, 1, 0}, {2, 1.4, -3, 0}, {2, -1.0, 4, 0}};
    private static final double[][] ROOF = {
        {3, -1.6, -6.1, 1}, {3, 0, -4, 0}, {3, 0, 7.4, 0}, {2, 0, -7, 0}, {2, 0, 7.4, 0}, {1, 0, -7, 0}, {1, 0, 7.4, 0}, {0, 0, -7, 0}, {0, 0, 6, 0},
        {0, 0, -7.4, 0}, {1, 0, 7, 0}, {1, 0, -4, 0}, {1, 0, 7, 0}, {0, 0, -7, 0}};
    private static int target = ROLE.equals("walk") ? 5 : 0;
    private static int ticks;
    private static int shots;
    private static PrintWriter log;
    private static boolean reconnected;
    private static int rejoinIn;
    private static String address = System.getProperty("lasttrain.address", "");
    private static boolean everJoined;

    private BotClient() {}

    @SubscribeEvent
    static void input(MovementInputUpdateEvent event) {
        ClientTrain t = ClientTrain.get();
        if (ROLE.isEmpty() || t == null || !(event.getEntity() instanceof LocalPlayer p)) {
            return;
        }
        RideState r = TrainPhysics.ride(p);
        Input in = event.getInput();
        ticks++;
        Minecraft mc = Minecraft.getInstance();
        if (ROLE.equals("jump") && ticks == 260 && !reconnected) {
            reconnected = true;
            rejoinIn = 30;
            mc.level.disconnect();
            mc.disconnect();
            return;
        }
        if (ROLE.equals("stand") && t.s() > 500 && ticks % 14 == 0) { // turns to aim, so the steady-view check uses the ride before this
            for (Entity e : mc.level.getEntities(p, p.getBoundingBox().inflate(2.5), e -> e instanceof Husk h && h.isAlive())) {
                p.lookAt(EntityAnchorArgument.Anchor.EYES, e.getEyePosition());
                mc.gameMode.attack(p, e);
                p.swing(InteractionHand.MAIN_HAND);
            }
        }
        if (r.carriage < 0 || ticks < 60) {
            return;
        }
        Vec3 l = TrainPhysics.localPosition(p);
        double[][] path = switch (ROLE) {
            case "walk" -> WALK;
            case "jump" -> JUMP;
            case "roof" -> ROOF;
            default -> null;
        };
        if (path == null) {
            return;
        }
        double[] w = path[target % path.length];
        boolean climb = w[3] == 1;
        Vec3 goal = t.pose((int) w[0]).toWorld(w[1], l.y, w[2]);
        Vec3 d = goal.subtract(p.position());
        double dist = d.horizontalDistance();
        if (climb && l.y > 4.55 || !climb && dist < 0.35) {
            target++;
            return;
        }
        if (dist > 0.12) {
            p.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
            in.forwardImpulse = 1;
            in.up = true;
        }
        if (climb) {
            in.jumping = dist < 0.4;
        } else if (ROLE.equals("jump")) {
            in.jumping = ticks % 50 < 20;
            in.shiftKeyDown = ticks % 160 > 120;
            if (in.shiftKeyDown) {
                in.forwardImpulse *= 0.3F;
            }
        } else if (ROLE.equals("roof")) {
            in.jumping = Math.abs(l.z) > 7.3; // leap the coupling gaps
            p.setSprinting(true);
        }
    }

    /** Joins again a moment after the deliberate disconnect, and keeps trying while the server is still starting. */
    @SubscribeEvent
    static void rejoin(ClientTickEvent.Post event) {
        if (ROLE.isEmpty() || address.isEmpty()) {
            return;
        }
        everJoined |= Minecraft.getInstance().level != null;
        if (!everJoined && rejoinIn == 0 && Minecraft.getInstance().screen instanceof DisconnectedScreen) {
            rejoinIn = 20;
        }
        if (rejoinIn > 0 && --rejoinIn == 0) {
            Minecraft mc = Minecraft.getInstance();
            ServerData server = new ServerData("test", address, ServerData.Type.OTHER);
            ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(address), server, false, null);
        }
    }

    @SubscribeEvent
    static void frame(RenderFrameEvent.Post event) throws IOException {
        Minecraft mc = Minecraft.getInstance();
        ClientTrain t = ClientTrain.get();
        if (ROLE.isEmpty() || t == null || mc.player == null || mc.level == null) {
            return;
        }
        mc.mouseHandler.releaseMouse(); // automated windows must not capture the desktop's mouse
        if (log == null) {
            log = new PrintWriter(Files.newBufferedWriter(Path.of("platform_client.csv")), true);
            log.println("ns,tick,s,who,carriage,x,y,z,yaw");
        }
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        long now = System.nanoTime();
        for (AbstractClientPlayer p : mc.level.players()) {
            int c = TrainPhysics.ride(p).carriage;
            if (c < 0) {
                log.printf(Locale.ROOT, "%d,%d,%.3f,%s,-1,0,0,0,0%n", now, mc.level.getGameTime(), t.s(), p.getScoreboardName());
                continue;
            }
            CarriagePose pose = t.framePose(c, partial);
            Vec3 drawn = new Vec3(Mth.lerp(partial, p.xo, p.getX()), Mth.lerp(partial, p.yo, p.getY()), Mth.lerp(partial, p.zo, p.getZ()));
            Vec3 l = pose.toLocal(drawn);
            log.printf(Locale.ROOT, "%d,%d,%.3f,%s,%d,%.5f,%.5f,%.5f,%.3f%n", now, mc.level.getGameTime(), t.s(), p.getScoreboardName(), c, l.x, l.y, l.z,
                Mth.wrapDegrees(p.getViewYRot(partial) - pose.yaw));
        }
        if (ticks == 300 + shots * 150 && shots < 5) {
            shots++;
            Screenshot.grab(mc.gameDirectory, "bot_" + ROLE + "_" + shots + ".png", mc.getMainRenderTarget(), m -> {});
        }
    }
}
