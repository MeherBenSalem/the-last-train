package com.thelasttrain.creatures.boss.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.thelasttrain.creatures.boss.rig.Pose;
import com.thelasttrain.creatures.boss.rig.Skeleton;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.FastColor;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The faces of a boss, ready to be placed by a {@link Pose}. Drawn in two passes: the body, then its glow on top. GeckoLib's own renderer
 * rebuilds matrices for each of thousands of cubes and cannot light veins one by one, which is why bosses do not use it; the files are in its
 * format all the same.
 */
final class BossMesh {
    /** How brightly a face glows, 0 to 1. */
    interface Glow {
        /** @param heart distance from the heart in the bind pose, model units */
        float of(int bone, float heart);
    }

    /** Faces of one bone, largest first. */
    private static final class Part {
        int count;
        /** Twelve numbers for each face. */
        float[] place;
        float[] uv;
        float[] normal;
        float[] area;
        float[] heart;
        boolean[] glows;
    }

    private record Face(float[] place, float[] uv, Vector3f normal, float area, float heart, boolean glows) {}

    final Skeleton skeleton;
    private final Part[] parts;
    /** Places of all faces after the first pass, for the second. */
    private final float[] placed;
    private final float[] facing;

    BossMesh(Skeleton skeleton, NativeImage glow, Vector3f heart) {
        this.skeleton = skeleton;
        JsonObject geometry = Skeleton.read("geo/entity/boss/" + skeleton.id + ".geo.json").getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
        JsonArray bones = geometry.getAsJsonArray("bones");
        parts = new Part[bones.size()];
        int total = 0;
        for (int i = 0; i < parts.length; i++) {
            List<Face> faces = new ArrayList<>();
            JsonArray cubes = bones.get(i).getAsJsonObject().getAsJsonArray("cubes");
            for (int c = 0; cubes != null && c < cubes.size(); c++) {
                cube(cubes.get(c).getAsJsonObject(), glow, heart, faces);
            }
            faces.sort(Comparator.comparingDouble(f -> -f.area));
            parts[i] = part(faces);
            total += faces.size();
        }
        placed = new float[total * 12];
        facing = new float[total * 3];
    }

    private static Part part(List<Face> faces) {
        Part p = new Part();
        p.count = faces.size();
        p.place = new float[p.count * 12];
        p.uv = new float[p.count * 8];
        p.normal = new float[p.count * 3];
        p.area = new float[p.count];
        p.heart = new float[p.count];
        p.glows = new boolean[p.count];
        for (int i = 0; i < p.count; i++) {
            Face f = faces.get(i);
            System.arraycopy(f.place, 0, p.place, i * 12, 12);
            System.arraycopy(f.uv, 0, p.uv, i * 8, 8);
            p.normal[i * 3] = f.normal.x;
            p.normal[i * 3 + 1] = f.normal.y;
            p.normal[i * 3 + 2] = f.normal.z;
            p.area[i] = f.area;
            p.heart[i] = f.heart;
            p.glows[i] = f.glows;
        }
        return p;
    }

    private static Vector3f vector(JsonObject o, String key) {
        JsonArray a = o.getAsJsonArray(key);
        return a == null ? new Vector3f() : new Vector3f(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat());
    }

    /** The file's X points the other way than the game's. */
    private static void cube(JsonObject cube, NativeImage glow, Vector3f heart, List<Face> out) {
        Vector3f size = vector(cube, "size");
        Vector3f a = vector(cube, "origin");
        a.x = -(a.x + size.x);
        Vector3f b = new Vector3f(a).add(size);
        Vector3f pivot = vector(cube, "pivot");
        pivot.x = -pivot.x;
        Vector3f r = vector(cube, "rotation").mul((float) (Math.PI / 180));
        Matrix4f turn = new Matrix4f().translate(pivot).rotate(new Quaternionf().rotationZYX(r.z, -r.y, -r.x)).translate(-pivot.x, -pivot.y, -pivot.z);
        JsonObject uv = cube.getAsJsonObject("uv");
        // Corners as GeckoLib orders them: upper right of the picture first, then against the clock.
        face(uv, "west", turn, glow, heart, out, -1, 0, 0, a.x, b.y, b.z, a.x, b.y, a.z, a.x, a.y, a.z, a.x, a.y, b.z);
        face(uv, "east", turn, glow, heart, out, 1, 0, 0, b.x, b.y, a.z, b.x, b.y, b.z, b.x, a.y, b.z, b.x, a.y, a.z);
        face(uv, "north", turn, glow, heart, out, 0, 0, -1, a.x, b.y, a.z, b.x, b.y, a.z, b.x, a.y, a.z, a.x, a.y, a.z);
        face(uv, "south", turn, glow, heart, out, 0, 0, 1, b.x, b.y, b.z, a.x, b.y, b.z, a.x, a.y, b.z, b.x, a.y, b.z);
        face(uv, "up", turn, glow, heart, out, 0, 1, 0, a.x, b.y, b.z, b.x, b.y, b.z, b.x, b.y, a.z, a.x, b.y, a.z);
        face(uv, "down", turn, glow, heart, out, 0, -1, 0, a.x, a.y, a.z, b.x, a.y, a.z, b.x, a.y, b.z, a.x, a.y, b.z);
    }

    private static void face(JsonObject all, String name, Matrix4f turn, NativeImage glow, Vector3f heart, List<Face> out, float nx, float ny, float nz, float... v) {
        JsonObject f = all.getAsJsonObject(name);
        if (f == null) {
            return;
        }
        int u0 = f.getAsJsonArray("uv").get(0).getAsInt();
        int v0 = f.getAsJsonArray("uv").get(1).getAsInt();
        int w = f.getAsJsonArray("uv_size").get(0).getAsInt();
        int h = f.getAsJsonArray("uv_size").get(1).getAsInt();
        boolean glows = false;
        for (int y = v0; y < v0 + h && !glows; y++) {
            for (int x = u0; x < u0 + w && !glows; x++) {
                glows = (glow.getPixelRGBA(x, y) & 0xFFFFFF) != 0;
            }
        }
        float tw = glow.getWidth();
        float th = glow.getHeight();
        float[] uv = {(u0 + w) / tw, v0 / th, u0 / tw, v0 / th, u0 / tw, (v0 + h) / th, (u0 + w) / tw, (v0 + h) / th};
        Vector3f[] p = new Vector3f[4];
        Vector3f middle = new Vector3f();
        for (int i = 0; i < 4; i++) {
            p[i] = turn.transformPosition(new Vector3f(v[i * 3], v[i * 3 + 1], v[i * 3 + 2]));
            middle.add(p[i]);
        }
        middle.div(4);
        Vector3f normal = turn.transformDirection(new Vector3f(nx, ny, nz));
        Vector3f cross = new Vector3f(p[1]).sub(p[0]).cross(new Vector3f(p[2]).sub(p[0]));
        boolean flip = cross.dot(normal) < 0;
        float[] place = new float[12];
        float[] tex = new float[8];
        for (int i = 0; i < 4; i++) {
            int from = flip ? 3 - i : i;
            place[i * 3] = p[from].x;
            place[i * 3 + 1] = p[from].y;
            place[i * 3 + 2] = p[from].z;
            tex[i * 2] = uv[from * 2];
            tex[i * 2 + 1] = uv[from * 2 + 1];
        }
        out.add(new Face(place, tex, normal, cross.length(), middle.distance(heart), glows));
    }

    /**
     * First pass.
     *
     * @param root model units to the frame of the buffer
     * @param hidden bones that are not drawn; null draws all
     * @param swell size of each bone about its joint; null leaves them
     * @param smallest faces with less area than this, in square model units, are left out
     */
    void body(Matrix4f root, Pose pose, @Nullable boolean[] hidden, @Nullable float[] swell, VertexConsumer out, int light, int overlay, float smallest) {
        Matrix4f m = new Matrix4f();
        Matrix3f n = new Matrix3f();
        int at = 0;
        for (int b = 0; b < parts.length; b++) {
            Part p = parts[b];
            int first = at;
            at += p.count;
            if (p.count == 0 || hidden != null && hidden[b]) {
                continue;
            }
            m.set(root).mul(pose.matrix(b));
            if (swell != null && swell[b] != 1) {
                Vector3f j = skeleton.pivot[b];
                m.translate(j).scale(swell[b]).translate(-j.x, -j.y, -j.z);
            }
            m.normal(n);
            for (int i = 0; i < p.count && p.area[i] >= smallest; i++) {
                int q = (first + i) * 12;
                for (int c = 0; c < 4; c++) {
                    float x = p.place[i * 12 + c * 3];
                    float y = p.place[i * 12 + c * 3 + 1];
                    float z = p.place[i * 12 + c * 3 + 2];
                    placed[q + c * 3] = m.m00() * x + m.m10() * y + m.m20() * z + m.m30();
                    placed[q + c * 3 + 1] = m.m01() * x + m.m11() * y + m.m21() * z + m.m31();
                    placed[q + c * 3 + 2] = m.m02() * x + m.m12() * y + m.m22() * z + m.m32();
                }
                float nx = p.normal[i * 3];
                float ny = p.normal[i * 3 + 1];
                float nz = p.normal[i * 3 + 2];
                float x = n.m00() * nx + n.m10() * ny + n.m20() * nz;
                float y = n.m01() * nx + n.m11() * ny + n.m21() * nz;
                float z = n.m02() * nx + n.m12() * ny + n.m22() * nz;
                float l = (float) (1 / Math.sqrt(x * x + y * y + z * z));
                int f = (first + i) * 3;
                facing[f] = x * l;
                facing[f + 1] = y * l;
                facing[f + 2] = z * l;
                emit(out, p, i, first + i, -1, light, overlay);
            }
        }
    }

    /** Second pass, over what the first has just drawn with the same bones and size limit. */
    void glow(@Nullable boolean[] hidden, VertexConsumer out, float smallest, Glow glow) {
        int at = 0;
        for (int b = 0; b < parts.length; b++) {
            Part p = parts[b];
            int first = at;
            at += p.count;
            if (hidden != null && hidden[b]) {
                continue;
            }
            for (int i = 0; i < p.count && p.area[i] >= smallest; i++) {
                if (p.glows[i]) {
                    int g = (int) (255 * Math.clamp(glow.of(b, p.heart[i]), 0F, 1F));
                    if (g > 2) {
                        emit(out, p, i, first + i, FastColor.ARGB32.color(255, g, g, g), 0xF000F0, OverlayTexture.NO_OVERLAY);
                    }
                }
            }
        }
    }

    private void emit(VertexConsumer out, Part p, int i, int face, int color, int light, int overlay) {
        for (int c = 0; c < 4; c++) {
            int v = face * 12 + c * 3;
            out.addVertex(placed[v], placed[v + 1], placed[v + 2], color, p.uv[i * 8 + c * 2], p.uv[i * 8 + c * 2 + 1], overlay, light,
                facing[face * 3], facing[face * 3 + 1], facing[face * 3 + 2]);
        }
    }

    /** Model units to world axes, standing at the origin: the frame every boss is drawn in. */
    static Matrix4f stand(Matrix4f stack, Vec3 offset, float yaw) {
        return new Matrix4f(stack).translate((float) offset.x, (float) offset.y, (float) offset.z).rotateY((float) Math.toRadians(180 - yaw)).scale(1 / 16F);
    }
}
