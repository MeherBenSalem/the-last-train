package com.thelasttrain.rendering.train.client;

import com.thelasttrain.LastTrain;
import com.thelasttrain.configuration.ClientSettings;
import com.thelasttrain.train.CarriagePose;
import com.thelasttrain.train.TrainView;
import com.thelasttrain.train.client.ClientTrain;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/** Draws the four carriages with everything mounted on them. Work common to a frame is done once, on first use. */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
public final class TrainRenderer {
    /** Upgrade models by carriage, with the value that says how far each is installed. Armour and window bars go on the whole train. */
    private static final List<Map<String, String>> MOUNTS = List.of(
        Map.of("0/mount_plow", "plow", "0/mount_engine", "engine", "0/mount_floodlights", "floodlights", "2/mount_armor", "armor_0", "2/mount_windows", "windows_0"),
        Map.of("1/mount_cooling", "cooling", "1/mount_booster", "booster", "1/mount_fueltank", "fueltank", "2/mount_armor", "armor_1", "2/mount_windows", "windows_1"),
        Map.of("2/mount_storage", "storage", "2/mount_armor", "armor_2", "2/mount_windows", "windows_2"),
        Map.of("3/mount_roofcage", "roofcage", "3/mount_turret", "turret", "2/mount_armor", "armor_3", "2/mount_windows", "windows_3"));

    private static final class Car {
        final TrainModel body;
        final List<Mounted> mounted = new ArrayList<>();
        final WorldLight light = new WorldLight();
        final Matrix4f rails = new Matrix4f();
        final Matrix4f sway = new Matrix4f();
        float distance;
        float snow;
        boolean drawn;

        Car(int c) {
            body = new TrainModel(TrainView.CONSIST[c]);
            MOUNTS.get(c).forEach((key, id) -> mounted.add(new Mounted(key, new TrainModel("up/" + id))));
        }
    }

    private record Mounted(String key, TrainModel model) {}

    private static Car[] cars;
    private static ClientLevel lightLevel;
    private static long frame;
    private static long prepared = -1;
    private static double lastTime;
    private static float day;
    private static final Matrix4f SCRATCH = new Matrix4f();

    private TrainRenderer() {}

    @SubscribeEvent
    static void frame(RenderFrameEvent.Pre event) {
        frame++;
    }

    /** Seconds on the world's clock, small enough for smooth arithmetic. */
    static double clock(ClientLevel level, float partial) {
        return (level.getGameTime() % 1_728_000L + partial) / 20.0;
    }

    /** Works out poses, lamps and light for this frame. Returns false when there is no train. */
    private static boolean prepare() {
        Minecraft mc = Minecraft.getInstance();
        ClientTrain t = ClientTrain.get();
        if (t == null || mc.level == null) {
            return false;
        }
        if (prepared == frame) {
            return true;
        }
        long start = Profile.start();
        prepared = frame;
        if (cars == null) {
            cars = new Car[t.carriages()];
            for (int i = 0; i < cars.length; i++) {
                cars[i] = new Car(i);
            }
        }
        if (lightLevel != mc.level) {
            lightLevel = mc.level;
            lastTime = 0;
        }
        float partial = mc.getTimer().getGameTimeDeltaPartialTick(true);
        double time = clock(mc.level, partial);
        float dt = (float) Mth.clamp(time - lastTime, 0, 0.25);
        lastTime = time;
        TrainLamps lamps = TrainLamps.get();
        lamps.update(t, time, dt);
        day = Mth.clamp(mc.level.getSkyDarken(partial), 0, 1);
        CarriagePose[] poses = new CarriagePose[cars.length];
        for (int i = 0; i < poses.length; i++) {
            poses[i] = t.framePose(i, partial);
        }
        double run = Mth.lerp(partial, t.prevS(), t.s());
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        boolean rain = mc.level.isRaining();
        for (int i = 0; i < cars.length; i++) {
            Car car = cars[i];
            car.drawn = false;
            CarriagePose p = poses[i];
            Vec3 e = p.toLocal(eye);
            double dx = Math.max(0, Math.abs(e.x) - 2.5);
            double dy = Math.max(0, Math.max(-e.y, e.y - 5));
            double dz = Math.max(0, Math.abs(e.z) - 8);
            car.distance = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            car.snow = Snow.at(t.route(), run - TrainView.centreOffset(i));
            car.light.sample(mc.level, p, mc.level.getGameTime(), i);
            car.light.follow(dt);
            car.rails.translation((float) (p.x - eye.x), (float) (p.y - eye.y), (float) (p.z - eye.z))
                .rotateY(-p.yaw * Mth.DEG_TO_RAD).rotateX(-p.climb * Mth.DEG_TO_RAD);
            sway(car.sway.set(car.rails), i, time, (float) (t.speed() * 20), Frame.value(t, "rpm"));
            Frame f = new Frame(t, i, poses, run, time, dt, rain, lamps);
            car.body.pose(f, car.rails, car.sway);
            for (Mounted m : car.mounted) {
                if (f.value(m.key) > 0) {
                    m.model.pose(f, car.rails, car.sway);
                }
            }
        }
        Profile.stop(Profile.PREPARE, start);
        return true;
    }

    /**
     * Body roll and bounce on the springs. The floor moves less than a centimetre anywhere, so feet stay on it: 0.1 degrees of roll is
     * 4 mm at the wall, and the bounce is 3 mm.
     */
    private static void sway(Matrix4f m, int c, double time, float speed, float rpm) {
        float k = Math.min(1, speed / 14) * ClientSettings.cameraShake();
        float idle = c == 0 ? 0.0008F * rpm * ClientSettings.cameraShake() : 0;
        float roll = (TrainLamps.noise(time * 1.1 + c * 50) + TrainLamps.noise(time * 2.7 + c * 50 + 900) - 1) * 0.1F * k;
        float up = (TrainLamps.noise(time * 3.1 + c * 70) - 0.5F) * 0.006F * k + (float) Math.sin(time * 71 % (Math.PI * 2)) * idle;
        m.translate(0, up, 0).rotateZ(roll * Mth.DEG_TO_RAD);
    }

    static boolean visible(int carriage, Frustum frustum) {
        ClientTrain t = ClientTrain.get();
        if (t == null || carriage >= t.carriages()) {
            return false;
        }
        CarriagePose p = t.pose(carriage);
        return frustum.isVisible(new AABB(p.x - 10.5, p.y - 1, p.z - 10.5, p.x + 10.5, p.y + 8, p.z + 10.5));
    }

    /** Solid parts of one carriage. {@code view} is an extra transform of a shader pack's shadow pass, else null. */
    static void solid(int c, MultiBufferSource buffers, Matrix4f view) {
        if (!prepare() || c >= cars.length) {
            return;
        }
        long start = Profile.start();
        cars[c].drawn |= !ShaderPack.shadowPass();
        draw(c, buffers, view, false);
        Profile.stop(Profile.SOLID, start);
    }

    private static void draw(int c, MultiBufferSource buffers, Matrix4f view, boolean glass) {
        Car car = cars[c];
        TrainModel.Detail d = TrainModel.Detail.at(car.distance, ClientSettings.detailDistance());
        boolean pack = ShaderPack.active() || TrainShader.get() == null;
        each(car, m -> {
            if (pack) {
                m.stream(buffers, car.light, TrainLamps.get(), c, day, lastTime, d, glass, ShaderPack.shadowPass(), view);
            } else {
                m.draw(car.light, TrainLamps.get(), car.snow, c, d, glass, SCRATCH);
            }
        });
    }

    private static void each(Car car, java.util.function.Consumer<TrainModel> action) {
        action.accept(car.body);
        ClientTrain t = ClientTrain.get();
        for (Mounted m : car.mounted) {
            if (t.value(m.key) > 0) {
                action.accept(m.model);
            }
        }
    }

    @SubscribeEvent
    static void stage(RenderLevelStageEvent event) {
        boolean solids = event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES;
        if (!solids && event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || !prepare()) {
            return;
        }
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        long start = Profile.start();
        if (solids) {
            // The game skips an entity whose chunk section is not built yet; the train must not blink out with it.
            for (int c = 0; c < cars.length; c++) {
                if (!cars[c].drawn && visible(c, event.getFrustum())) {
                    draw(c, buffers, null, false);
                }
            }
        } else {
            // Far to near, over everything else, so that players and smoke show through the windows.
            Integer[] order = new Integer[cars.length];
            for (int i = 0; i < order.length; i++) {
                order[i] = i;
            }
            java.util.Arrays.sort(order, (a, b) -> Float.compare(cars[b].distance, cars[a].distance));
            for (int c : order) {
                if (cars[c].distance < ClientSettings.detailDistance() * 1.5F && visible(c, event.getFrustum())) {
                    draw(c, buffers, null, true);
                }
            }
        }
        buffers.endLastBatch();
        Profile.stop(solids ? Profile.SOLID : Profile.GLASS, start);
        if (!solids) {
            Profile.frame();
        }
    }
}
