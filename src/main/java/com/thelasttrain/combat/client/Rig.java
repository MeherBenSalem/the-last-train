package com.thelasttrain.combat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.thelasttrain.LastTrain;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;
import software.bernie.geckolib.loading.object.BakedAnimations;
import software.bernie.geckolib.util.RenderUtil;

/** Geometry, textures and clips of one held item, loaded by GeckoLib from {@code geo/item}, {@code animations/item} and {@code textures/item}. */
final class Rig {
    private static final Map<String, Rig> LOADED = new HashMap<>();
    /** Parts that only exist while a first-person clip shows them. */
    static final Set<String> IN_HAND_ONLY = Set.of("shell", "bandage");

    final ResourceLocation texture;
    @Nullable
    final ResourceLocation glow;
    private final BakedGeoModel model;
    private final Map<String, GeoBone> bones = new HashMap<>();
    private final Map<String, Clip> clips = new HashMap<>();
    private final List<Vector3f> points = new ArrayList<>();

    private Rig(String id, BakedGeoModel model) {
        this.model = model;
        texture = LastTrain.id("textures/item/" + id + ".png");
        ResourceLocation mask = LastTrain.id("textures/item/" + id + "_glowmask.png");
        glow = Minecraft.getInstance().getResourceManager().getResource(mask).isPresent() ? mask : null;
        BakedAnimations a = GeckoLibCache.getBakedAnimations().get(LastTrain.id("animations/item/" + id + ".animation.json"));
        if (a != null) {
            a.animations().forEach((name, clip) -> clips.put(name, new Clip(clip)));
        }
        model.topLevelBones().forEach(this::index);
        Pose rest = new Pose();
        bones.forEach((name, bone) -> {
            Matrix4f m = matrix(rest, name);
            for (GeoCube c : bone.getCubes()) {
                if (!IN_HAND_ONLY.contains(name)) {
                    PoseStack ps = new PoseStack();
                    ps.last().pose().set(m);
                    turn(ps, c);
                    for (GeoQuad q : c.quads()) {
                        if (q != null) {
                            for (GeoVertex v : q.vertices()) {
                                points.add(ps.last().pose().transformPosition(new Vector3f(v.position())));
                            }
                        }
                    }
                }
            }
        });
    }

    private void index(GeoBone b) {
        bones.put(b.getName(), b);
        if (b.getInitialSnapshot() == null) {
            b.saveInitialSnapshot(); // GeckoLib does this only for models it animates itself
        }
        b.getChildBones().forEach(this::index);
    }

    /** Null when an item has no model, which a missing file causes. */
    @Nullable
    static Rig of(String id) {
        BakedGeoModel now = GeckoLibCache.getBakedModels().get(LastTrain.id("geo/item/" + id + ".geo.json"));
        if (now == null) {
            return null;
        }
        Rig r = LOADED.get(id);
        if (r == null || r.model != now) { // resources were reloaded
            r = new Rig(id, now);
            LOADED.put(id, r);
        }
        return r;
    }

    @Nullable
    Clip clip(String name) {
        return clips.get(name);
    }

    boolean has(String bone) {
        return bones.containsKey(bone);
    }

    private static void apply(Matrix4f m, GeoBone b, float[] p) {
        m.translate(p[3] / 16, p[4] / 16, p[5] / 16);
        m.translate(b.getPivotX() / 16, b.getPivotY() / 16, b.getPivotZ() / 16);
        m.rotateZ(b.getInitialSnapshot().getRotZ() + p[2]).rotateY(b.getInitialSnapshot().getRotY() + p[1]).rotateX(b.getInitialSnapshot().getRotX() + p[0]);
        m.scale(p[6], p[7], p[8]);
        m.translate(-b.getPivotX() / 16, -b.getPivotY() / 16, -b.getPivotZ() / 16);
    }

    /** Transform of a bone in weapon space, in blocks. */
    Matrix4f matrix(Pose pose, String bone) {
        List<GeoBone> chain = new ArrayList<>();
        for (GeoBone b = bones.get(bone); b != null; b = b.getParent()) {
            chain.add(b);
        }
        Matrix4f m = new Matrix4f();
        for (int i = chain.size() - 1; i >= 0; i--) {
            apply(m, chain.get(i), pose.of(chain.get(i).getName()));
        }
        return m;
    }

    /** Where a named point is, in blocks, or null when the model has none of that name. */
    @Nullable
    Vector3f point(Pose pose, String bone) {
        GeoBone b = bones.get(bone);
        return b == null ? null : matrix(pose, bone).transformPosition(new Vector3f(b.getPivotX() / 16, b.getPivotY() / 16, b.getPivotZ() / 16));
    }

    /** Centre and size of the resting model after a rotation: x, y, z, width, height. */
    float[] fit(Quaternionf turn) {
        Vector3f lo = new Vector3f(Float.MAX_VALUE);
        Vector3f hi = new Vector3f(-Float.MAX_VALUE);
        Vector3f v = new Vector3f();
        for (Vector3f p : points) {
            turn.transform(p, v);
            lo.min(v);
            hi.max(v);
        }
        return new float[] {(lo.x + hi.x) / 2, (lo.y + hi.y) / 2, (lo.z + hi.z) / 2, hi.x - lo.x, hi.y - lo.y};
    }

    void draw(Pose pose, PoseStack ps, VertexConsumer out, int light, int overlay, Set<String> hidden) {
        model.topLevelBones().forEach(b -> draw(b, pose, ps, out, light, overlay, hidden));
    }

    private static void turn(PoseStack ps, GeoCube c) {
        RenderUtil.translateToPivotPoint(ps, c);
        RenderUtil.rotateMatrixAroundCube(ps, c);
        RenderUtil.translateAwayFromPivotPoint(ps, c);
    }

    private static void draw(GeoBone b, Pose pose, PoseStack ps, VertexConsumer out, int light, int overlay, Set<String> hidden) {
        float[] p = pose.of(b.getName());
        if (hidden.contains(b.getName()) || p[6] < 0.01F) {
            return;
        }
        ps.pushPose();
        Matrix4f m = new Matrix4f();
        apply(m, b, p);
        ps.mulPose(m);
        for (GeoCube c : b.getCubes()) {
            ps.pushPose();
            turn(ps, c);
            PoseStack.Pose last = ps.last();
            Matrix3f normals = last.normal();
            for (GeoQuad q : c.quads()) {
                if (q == null) {
                    continue;
                }
                Vector3f n = normals.transform(new Vector3f(q.normal())).normalize();
                for (GeoVertex v : q.vertices()) {
                    Vector3f at = last.pose().transformPosition(new Vector3f(v.position()));
                    out.addVertex(at.x, at.y, at.z, -1, v.texU(), v.texV(), overlay, light, n.x, n.y, n.z);
                }
            }
            ps.popPose();
        }
        for (GeoBone child : b.getChildBones()) {
            draw(child, pose, ps, out, light, overlay, hidden);
        }
        ps.popPose();
    }
}
