package com.thelasttrain.rendering.train.client;

import com.thelasttrain.LastTrain;
import com.thelasttrain.configuration.ClientSettings;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.environment.client.FallenTrack;
import com.thelasttrain.railway.RailRoute;
import com.thelasttrain.train.CarriageDef;
import com.thelasttrain.train.TrainView;
import com.thelasttrain.train.client.ClientTrain;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * Rails, sleepers and fastenings along the route, and the steel of the gorge bridge. The map builds only the ballast bed and the bridge deck.
 * Where a stretch of the line falls, its track and trusses come down with it.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
public final class LineRenderer {
    private static final double PANEL = 12.5;
    private static final double BAY = 5.5;
    private static final int BAYS_IN_SPAN = 10;
    private static final double FARTHEST = 280;
    /** Seconds until a fallen piece is out of sight. */
    private static final double FALL = 6;

    /** One place on the line: the piece that stands there now, or null after it fell. */
    private static final class Place {
        LinePiece piece;
        float[] light;
        /** Which twelfths of it have fallen. */
        int gone;
        long check;
    }

    private record Falling(LinePiece piece, double since, float turnX, float turnZ, float drift) {}

    private static TrainMesh[] track;
    private static TrainMesh[] steel;
    private static final Int2ObjectOpenHashMap<Place> PANELS = new Int2ObjectOpenHashMap<>();
    /** Bays by number, portals from 1000 on. */
    private static final Int2ObjectOpenHashMap<Place> BRIDGE = new Int2ObjectOpenHashMap<>();
    private static final List<Falling> FALLING = new ArrayList<>();
    private static ClientLevel level;
    private static RailRoute route;
    private static double bridgeFrom;
    private static double bridgeTo;
    private static double eyeS;
    private static long eyeTick = Long.MIN_VALUE;
    private static final BlockPos.MutableBlockPos POS = new BlockPos.MutableBlockPos();
    private static final Matrix4f PLACE = new Matrix4f();

    private LineRenderer() {}

    private static void reset(ClientLevel to, RailRoute line) {
        for (Int2ObjectOpenHashMap<Place> m : List.of(PANELS, BRIDGE)) {
            m.values().forEach(p -> {
                if (p.piece != null) {
                    p.piece.close();
                }
            });
            m.clear();
        }
        FALLING.forEach(f -> f.piece.close());
        FALLING.clear();
        level = to;
        route = line;
        eyeTick = Long.MIN_VALUE;
        bridgeFrom = bridgeTo = 0;
        String test = System.getProperty("lasttrain.trainart.bridge"); // "from,to" puts a bridge on any line
        if (test != null) {
            bridgeFrom = Double.parseDouble(test.split(",")[0]);
            bridgeTo = Double.parseDouble(test.split(",")[1]);
        } else if (line != null && line.id().equals("main") && Anchors.exists("valley.bridge_zone")) {
            AABB t = Anchors.get("valley.bridge_zone").track();
            if (t != null) {
                bridgeFrom = t.minX;
                bridgeTo = t.maxX;
            }
        }
    }

    @SubscribeEvent
    static void draw(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientTrain train = ClientTrain.get();
        RailRoute line = train == null ? null : train.route();
        if (mc.level != level || line != route) {
            reset(mc.level, line);
        }
        if (line == null || mc.level == null) {
            return;
        }
        long start = Profile.start();
        if (track == null) {
            track = new TrainMesh[] {TrainMesh.load("line/track0"), TrainMesh.load("line/track1"), TrainMesh.load("line/track2")};
            steel = new TrainMesh[] {TrainMesh.load("line/truss0"), TrainMesh.load("line/truss1"), TrainMesh.load("line/portal")};
        }
        Vec3 eye = event.getCamera().getPosition();
        long tick = level.getGameTime();
        if (tick != eyeTick) {
            eyeTick = tick;
            eyeS = route.nearest(eye);
        }
        double reach = Math.min(FARTHEST, mc.options.getEffectiveRenderDistance() * 16 + 8);
        double beside = eye.distanceTo(route.position(eyeS));
        if (beside < reach) {
            double along = Math.sqrt(reach * reach - beside * beside);
            update(tick, eyeS - along, eyeS + along);
            show(event.getFrustum(), eye, train, event.getPartialTick().getGameTimeDeltaPartialTick(true), mc.renderBuffers().bufferSource());
        }
        Profile.stop(Profile.TRACK, start);
    }

    // ------------------------------------------------------------------ building

    private static void update(long tick, double from, double to) {
        int budget = PANELS.isEmpty() ? 12 : 2;
        int first = Math.max(0, Mth.floor(from / PANEL));
        int last = Math.min(Mth.ceil(route.length() / PANEL) - 1, Mth.floor(to / PANEL));
        int near = Mth.clamp((int) (eyeS / PANEL), first, Math.max(first, last));
        PANELS.int2ObjectEntrySet().removeIf(e -> drop(e.getValue(), e.getIntKey() < first - 3 || e.getIntKey() > last + 3));
        for (int d = 0; d <= last - first; d++) { // nearest first
            for (int i : d == 0 ? new int[] {near} : new int[] {near - d, near + d}) {
                if (i >= first && i <= last && budget > 0) {
                    double s0 = i * PANEL;
                    double length = Math.min(PANEL, route.length() - s0);
                    budget -= check(PANELS, i, track[Math.floorMod(i * 7 + i / 5, 3)], s0, length, 0.7, tick);
                }
            }
        }
        if (bridgeTo <= bridgeFrom || to < bridgeFrom || from > bridgeTo) {
            BRIDGE.int2ObjectEntrySet().removeIf(e -> drop(e.getValue(), true));
            return;
        }
        int bays = (int) Math.round((bridgeTo - bridgeFrom) / BAY);
        BRIDGE.int2ObjectEntrySet().removeIf(e -> {
            double s = bridgeFrom + e.getIntKey() % 1000 * BAY;
            return drop(e.getValue(), s < from - 30 || s > to + 30);
        });
        for (int i = 0; i <= bays && budget > 0; i++) {
            double s0 = bridgeFrom + i * BAY;
            if (s0 + BAY < from || s0 > to) {
                continue;
            }
            if (i < bays) {
                budget -= check(BRIDGE, i, steel[i % BAYS_IN_SPAN < BAYS_IN_SPAN / 2 ? 0 : 1], s0, BAY, 9.5, tick);
            }
            if (i % BAYS_IN_SPAN == 0) {
                budget -= check(BRIDGE, 1000 + i, steel[2], s0, 0.5, 9.5, tick);
            }
        }
    }

    private static boolean drop(Place p, boolean yes) {
        if (yes && p.piece != null) {
            p.piece.close();
        }
        return yes;
    }

    /** Builds or refreshes a place when its light or the state of the line has changed. Returns 1 when it did some work. */
    private static int check(Int2ObjectOpenHashMap<Place> all, int key, TrainMesh mesh, double s0, double length, double dy, long tick) {
        Place p = all.get(key);
        boolean fresh = p == null;
        if (fresh) {
            p = new Place();
            all.put(key, p);
        }
        int gone = 0;
        for (int i = 0; i < 12; i++) {
            gone |= FallenTrack.gone(s0 + length * (i + 0.5) / 12) ? 1 << i : 0;
        }
        boolean bridge = all == BRIDGE;
        if (bridge) {
            gone = Integer.bitCount(gone) >= 6 ? 0xFFF : 0; // steel falls bay by bay, track where the ground goes
        }
        int before = p.gone;
        if (!fresh && gone == before && tick < p.check) {
            return 0;
        }
        p.check = tick + 40 + Math.floorMod(key, 17);
        double spacing = 2.5;
        int n = (int) Math.ceil(length / spacing) + 1;
        float[] light = new float[n * 2];
        for (int i = 0; i < n; i++) {
            Vec3 at = route.pointAt(s0 + i * spacing, 0, dy);
            POS.set(at.x, at.y, at.z);
            light[i * 2] = level.getBrightness(LightLayer.BLOCK, POS);
            light[i * 2 + 1] = level.getBrightness(LightLayer.SKY, POS);
        }
        if (!fresh && gone == before && Arrays.equals(light, p.light)) {
            return 0;
        }
        p.light = light;
        p.gone = gone;
        int now = gone;
        boolean plants = light[n / 2 * 2 + 1] >= 10 && (s0 + length < bridgeFrom || s0 > bridgeTo);
        if (!fresh && (gone & ~before) != 0) {
            LinePiece loose = new LinePiece(mesh, route, s0, length, light, spacing, s -> bit(now & ~before, s, s0, length), plants);
            if (loose.empty()) {
                loose.close();
            } else {
                double r = TrainLamps.noise(key * 7.3 + 0.5);
                double q = TrainLamps.noise(key * 3.1 + 40);
                FALLING.add(new Falling(loose, seconds(tick, 0), (float) (r - 0.5), (float) (q - 0.5), (float) (r * 0.35)));
            }
        }
        if (p.piece != null) {
            p.piece.close();
            p.piece = null;
        }
        if (gone != 0xFFF) {
            p.piece = new LinePiece(mesh, route, s0, length, light, spacing, s -> !bit(now, s, s0, length), plants);
        }
        return 1;
    }

    private static boolean bit(int mask, double s, double s0, double length) {
        return (mask >> Mth.clamp((int) ((s - s0) / length * 12), 0, 11) & 1) != 0;
    }

    private static double seconds(long tick, float partial) {
        return (tick % 1_728_000L + partial) / 20.0;
    }

    // ------------------------------------------------------------------ drawing

    private static void show(Frustum frustum, Vec3 eye, ClientTrain train, float partial, MultiBufferSource.BufferSource buffers) {
        double front = Mth.lerp(partial, train.prevS(), train.s()); // the front of the locomotive
        double rear = front - TrainView.CONSIST.length * (CarriageDef.LENGTH + CarriageDef.GAP) + CarriageDef.GAP;
        double now = seconds(level.getGameTime(), partial);
        FALLING.removeIf(f -> {
            boolean over = now - f.since > FALL || now < f.since;
            if (over) {
                f.piece.close();
            }
            return over;
        });
        for (TrainMesh[] set : new TrainMesh[][] {track, steel}) {
            for (TrainMesh mesh : set) {
                List<LinePiece> pieces = new ArrayList<>();
                for (Place p : (set == track ? PANELS : BRIDGE).values()) {
                    if (p.piece != null && p.piece.mesh == mesh && frustum.isVisible(p.piece.box)) {
                        pieces.add(p.piece);
                    }
                }
                boolean loose = false;
                for (Falling f : FALLING) {
                    loose |= f.piece.mesh == mesh;
                }
                if (!pieces.isEmpty() || loose) {
                    batch(mesh, pieces, loose, eye, front, rear, now, buffers, set == track);
                }
            }
        }
    }

    private static void batch(TrainMesh mesh, List<LinePiece> pieces, boolean loose, Vec3 eye, double front, double rear, double now,
        MultiBufferSource.BufferSource buffers, boolean shade) {
        boolean pack = ShaderPack.active() || TrainShader.get() == null;
        RenderType type = null;
        if (pack) {
            TrainTextures.ready(mesh);
            type = RenderType.entityCutout(mesh.texture);
        } else {
            ShaderInstance s = TrainShader.get();
            s.safeGetUniform("Lamps").set(0F, 0F, 0F, 0F);
            TrainShader.bone(0, PLACE.identity(), 0);
            TrainShader.begin(mesh, 1, false);
        }
        for (LinePiece p : pieces) {
            PLACE.translation((float) (p.origin.x - eye.x), (float) (p.origin.y - eye.y), (float) (p.origin.z - eye.z));
            one(p, eye, pack ? buffers : null, type, shade ? (float) (rear - p.s0) : 99, shade ? (float) (front - p.s0) : 99);
        }
        if (loose) {
            for (Falling f : FALLING) {
                if (f.piece.mesh != mesh) {
                    continue;
                }
                double t = now - f.since;
                double down = t < 3 ? 6.5 * t * t : 58.5 + 39 * (t - 3);
                float spin = (float) (t * t * 0.55 / (1 + 0.25 * t));
                Vec3 o = f.piece.origin;
                PLACE.translation((float) (o.x - eye.x), (float) (o.y - eye.y - down), (float) (o.z - eye.z)).translate(0, -(float) t * f.drift, 0)
                    .rotateX(f.turnX * spin).rotateZ(f.turnZ * spin);
                one(f.piece, eye, pack ? buffers : null, type, 99, 99);
            }
        }
        if (pack) {
            buffers.endBatch(type);
        } else {
            TrainShader.end(false);
        }
    }

    private static void one(LinePiece p, Vec3 eye, MultiBufferSource buffers, RenderType type, float rear, float front) {
        double d = Math.sqrt(p.box.distanceToSqr(eye)) / ClientSettings.detailDistance();
        int detail = d < 0.35 ? 2 : d < 1.1 ? 1 : 0;
        if (buffers == null) {
            p.draw(PLACE, detail, rear, front, Snow.at(route, p.s0));
        } else {
            p.stream(buffers.getBuffer(type), PLACE, detail);
        }
    }
}
