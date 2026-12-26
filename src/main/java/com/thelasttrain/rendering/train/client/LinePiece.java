package com.thelasttrain.rendering.train.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.thelasttrain.railway.RailRoute;
import java.util.function.DoublePredicate;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** A model bent along the line from arc length {@code s0} on: a panel of track or a bay of the bridge. Built once and then only drawn. */
final class LinePiece {
    /** Distance between two stations of the line that the vertices are placed between, and the first station before s0. */
    private static final double STEP = 0.25;
    private static final double LEAD = 1;

    final TrainMesh mesh;
    final double s0;
    final Vec3 origin;
    final AABB box;
    /** Vertices by detail level: x, y, z, u, v, normal x, y, z. */
    private final float[][] vertex = new float[3][];
    /** Open space, sky light and block light in eighths, and where the vertex lies: along + 1, times 16, and beside the line, times 32. */
    private final short[][] light = new short[3][];
    private final VertexBuffer[] buffers = new VertexBuffer[3];
    private boolean uploaded;

    /** {@code world}: block and sky light at stations {@code spacing} apart from s0 on. {@code keep}: which faces, by arc length of their middle. */
    LinePiece(TrainMesh mesh, RailRoute route, double s0, double length, float[] world, double spacing, DoublePredicate keep, boolean plants) {
        this.mesh = mesh;
        this.s0 = s0;
        this.origin = route.position(s0 + length / 2);
        int n = (int) Math.ceil((length + 2 * LEAD) / STEP) + 1;
        double[] at = new double[n * 5];
        for (int i = 0; i < n; i++) {
            double s = s0 - LEAD + i * STEP;
            Vec3 p = route.position(s);
            Vec3 t = route.tangent(s);
            double h = Math.sqrt(t.x * t.x + t.z * t.z);
            at[i * 5] = p.x - origin.x;
            at[i * 5 + 1] = p.y - origin.y;
            at[i * 5 + 2] = p.z - origin.z;
            at[i * 5 + 3] = t.z / h;
            at[i * 5 + 4] = -t.x / h;
        }
        boolean[] on = new boolean[mesh.faceBone.length];
        int[] count = new int[3];
        for (int f = 0; f < on.length; f++) {
            int a = mesh.faceQuad[f] * 4;
            int b = mesh.faceQuad[f + 1] * 4;
            float mid = 0;
            for (int v = a; v < b; v++) {
                mid += mesh.vertex[v * 5 + 2] / (b - a);
            }
            on[f] = mid <= length + 0.25 && keep.test(s0 + mid) && (plants || !mesh.bones[mesh.faceBone[f]].name().equals("weeds"));
            if (on[f]) {
                count[mesh.detail[f]] += b - a;
            }
        }
        double[] min = {1e9, 1e9, 1e9};
        double[] max = {-1e9, -1e9, -1e9};
        for (int g = 0; g < 3; g++) {
            vertex[g] = new float[count[g] * 8];
            light[g] = new short[count[g] * 5];
        }
        int[] put = new int[3];
        double[] q = new double[5];
        for (int f = 0; f < on.length; f++) {
            if (!on[f]) {
                continue;
            }
            int g = mesh.detail[f];
            for (int v = mesh.faceQuad[f] * 4; v < mesh.faceQuad[f + 1] * 4; v++) {
                float x = mesh.vertex[v * 5];
                float z = mesh.vertex[v * 5 + 2];
                double t = Mth.clamp((z + LEAD) / STEP, 0, n - 1.0001);
                int i = (int) t;
                for (int k = 0; k < 5; k++) {
                    q[k] = at[i * 5 + k] + (at[i * 5 + 5 + k] - at[i * 5 + k]) * (t - i);
                }
                float nx = mesh.normal[f * 3];
                float nz = mesh.normal[f * 3 + 2];
                float[] o = vertex[g];
                int w = put[g] * 8;
                o[w] = (float) (q[0] + q[3] * x);
                o[w + 1] = (float) (q[1] + mesh.vertex[v * 5 + 1]);
                o[w + 2] = (float) (q[2] + q[4] * x);
                o[w + 3] = mesh.vertex[v * 5 + 3];
                o[w + 4] = mesh.vertex[v * 5 + 4];
                // left is (q3, 0, q4), forward (-q4, 0, q3)
                o[w + 5] = (float) (q[3] * nx - q[4] * nz);
                o[w + 6] = mesh.normal[f * 3 + 1];
                o[w + 7] = (float) (q[4] * nx + q[3] * nz);
                for (int k = 0; k < 3; k++) {
                    min[k] = Math.min(min[k], o[w + k]);
                    max[k] = Math.max(max[k], o[w + k]);
                }
                float u = (float) Mth.clamp(z / spacing, 0, world.length / 2 - 1.001);
                int c = (int) u;
                float block = Mth.lerp(u - c, world[c * 2], world[c * 2 + 2]);
                float sky = Mth.lerp(u - c, world[c * 2 + 1], world[c * 2 + 3]);
                float open = Math.min(1, (mesh.light[v * 5 + 1] & 255) / 255F * 1.25F);
                short[] l = light[g];
                int e = put[g] * 5;
                l[e] = (short) (mesh.light[v * 5] & 255);
                l[e + 1] = (short) (Math.min(sky, 60 * open / (1 + 3 * open)) * 8);
                l[e + 2] = (short) (block * 8);
                l[e + 3] = (short) Mth.clamp((z + 1) * 16, 0, 255);
                l[e + 4] = (short) Mth.clamp(Math.abs(x) * 32, 0, 255);
                put[g]++;
            }
        }
        box = new AABB(min[0], min[1], min[2], max[0], max[1], max[2]).move(origin);
    }

    boolean empty() {
        return vertex[0].length + vertex[1].length + vertex[2].length == 0;
    }

    /** Draws with the train's shader, which {@link TrainShader#begin} has made current for this mesh. */
    void draw(Matrix4f place, int detail, float shadeFrom, float shadeTo, float snow) {
        if (!uploaded) {
            upload();
        }
        TrainShader.place(place, shadeFrom, shadeTo, snow);
        for (int g = 0; g <= detail; g++) {
            if (buffers[g] != null) {
                buffers[g].bind();
                buffers[g].draw();
            }
        }
    }

    private void upload() {
        uploaded = true;
        for (int g = 0; g < 3; g++) {
            float[] p = vertex[g];
            if (p.length == 0) {
                continue;
            }
            try (ByteBufferBuilder bytes = new ByteBufferBuilder(p.length / 8 * TrainShader.FORMAT.getVertexSize())) {
                BufferBuilder out = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, TrainShader.FORMAT);
                short[] l = light[g];
                for (int v = 0; v < p.length / 8; v++) {
                    out.addVertex(p[v * 8], p[v * 8 + 1], p[v * 8 + 2]).setColor(l[v * 5], 0, l[v * 5 + 3], l[v * 5 + 4]).setUv(p[v * 8 + 3], p[v * 8 + 4])
                        .setUv1(0, 0).setUv2(2, l[v * 5 + 2] | l[v * 5 + 1] << 7).setNormal(p[v * 8 + 5], p[v * 8 + 6], p[v * 8 + 7]);
                }
                MeshData data = out.buildOrThrow();
                buffers[g] = new VertexBuffer(VertexBuffer.Usage.STATIC);
                buffers[g].bind();
                buffers[g].upload(data);
            }
        }
    }

    /** For shader packs: hands the vertices to one of the game's own render types. */
    void stream(VertexConsumer out, Matrix4f m, int detail) {
        for (int g = 0; g <= detail; g++) {
            float[] p = vertex[g];
            short[] l = light[g];
            for (int v = 0; v < p.length / 8; v++) {
                float x = p[v * 8];
                float y = p[v * 8 + 1];
                float z = p[v * 8 + 2];
                float a = p[v * 8 + 5];
                float b = p[v * 8 + 6];
                float c = p[v * 8 + 7];
                int shade = 64 + l[v * 5] * 191 / 255;
                out.addVertex(m.m00() * x + m.m10() * y + m.m20() * z + m.m30(), m.m01() * x + m.m11() * y + m.m21() * z + m.m31(),
                    m.m02() * x + m.m12() * y + m.m22() * z + m.m32(), FastColor.ARGB32.color(255, shade, shade, shade), p[v * 8 + 3], p[v * 8 + 4],
                    OverlayTexture.NO_OVERLAY, (l[v * 5 + 2] + 4) / 8 << 4 | (l[v * 5 + 1] + 4) / 8 << 20,
                    m.m00() * a + m.m10() * b + m.m20() * c, m.m01() * a + m.m11() * b + m.m21() * c, m.m02() * a + m.m12() * b + m.m22() * c);
            }
        }
    }

    void close() {
        for (int g = 0; g < 3; g++) {
            if (buffers[g] != null) {
                buffers[g].close();
                buffers[g] = null;
            }
        }
    }
}
