package com.thelasttrain.rendering.fx.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import java.util.Arrays;
import net.minecraft.client.renderer.LightTexture;

/** Collects the quads of one frame and writes them out from back to front, so that fire, smoke and light layer correctly. */
public final class FxBatch {
    public static final int SPRITE = 0;
    public static final int GLOW = 1;
    public static final int BEAM = 2;
    public static final int LINE = 3;
    /** Added to a shape: may be drawn inside the carriage the camera is in. */
    public static final int INDOORS = 8;

    private static final int F = 16;
    private static final int I = 5;
    private float[] f = new float[F * 2048];
    private int[] i = new int[I * 2048];
    private long[] order = new long[2048];
    private int n;
    private boolean sorted;

    public void reset() {
        n = 0;
        sorted = false;
    }

    public int size() {
        return n;
    }

    /**
     * Adds a quad with corners relative to the camera. The corners a and b form the start edge with colour {@code start}, c and d the end
     * edge with colour {@code end}; u runs from a to b, v from the end edge to the start edge.
     *
     * @param extra from {@link #extra}
     * @param dynamic light from nearby lamps, from {@link SceneLights#sample}
     */
    public void quad(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz,
        float u0, float v0, float u1, float v1, int start, int end, int light, int extra, int dynamic) {
        if (n == order.length) {
            f = Arrays.copyOf(f, f.length * 2);
            i = Arrays.copyOf(i, i.length * 2);
            order = Arrays.copyOf(order, n * 2);
        }
        int p = n * F;
        f[p] = ax;
        f[p + 1] = ay;
        f[p + 2] = az;
        f[p + 3] = bx;
        f[p + 4] = by;
        f[p + 5] = bz;
        f[p + 6] = cx;
        f[p + 7] = cy;
        f[p + 8] = cz;
        f[p + 9] = dx;
        f[p + 10] = dy;
        f[p + 11] = dz;
        f[p + 12] = u0;
        f[p + 13] = v0;
        f[p + 14] = u1;
        f[p + 15] = v1;
        int q = n * I;
        i[q] = start;
        i[q + 1] = end;
        i[q + 2] = light;
        i[q + 3] = extra;
        i[q + 4] = dynamic;
        float mx = ax + bx + cx + dx;
        float my = ay + by + cy + dy;
        float mz = az + bz + cz + dz;
        // Farthest first: the inverted distance goes into the upper half of the key, the index into the lower.
        order[n] = (long) (Integer.MAX_VALUE - Float.floatToIntBits(mx * mx + my * my + mz * mz)) << 32 | n;
        n++;
    }

    /** Packs how a quad mixes with the scene: additive share, own light, softness in blocks (up to 5), shape. */
    public static int extra(float additive, float glow, float soft, int shape) {
        int x = (int) (Math.clamp(additive, 0F, 1F) * 255) | shape << 8;
        int y = Math.min((int) (soft * 25), 127) | (int) (Math.clamp(glow, 0F, 1F) * 127) << 7;
        return x | y << 16;
    }

    /** A camera-facing strip from one point to another, both relative to the camera. */
    public void strip(double x0, double y0, double z0, double x1, double y1, double z1, float width0, float width1, int start, int end, int extra) {
        double dx = x1 - x0;
        double dy = y1 - y0;
        double dz = z1 - z0;
        double mx = (x0 + x1) / 2;
        double my = (y0 + y1) / 2;
        double mz = (z0 + z1) / 2;
        double sx = dy * mz - dz * my;
        double sy = dz * mx - dx * mz;
        double sz = dx * my - dy * mx;
        double l = Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (l < 1.0E-7) {
            return;
        }
        sx /= l;
        sy /= l;
        sz /= l;
        quad((float) (x0 - sx * width0), (float) (y0 - sy * width0), (float) (z0 - sz * width0),
            (float) (x0 + sx * width0), (float) (y0 + sy * width0), (float) (z0 + sz * width0),
            (float) (x1 + sx * width1), (float) (y1 + sy * width1), (float) (z1 + sz * width1),
            (float) (x1 - sx * width1), (float) (y1 - sy * width1), (float) (z1 - sz * width1),
            0, 1, 1, 0, start, end, LightTexture.FULL_BRIGHT, extra, 0);
    }

    /** A round glow around a point relative to the camera. */
    public void glow(double x, double y, double z, float radius, int colour, float soft, boolean indoors) {
        FxFrame c = FxFrame.NOW;
        float rx = c.right.x * radius;
        float ry = c.right.y * radius;
        float rz = c.right.z * radius;
        float ux = c.up.x * radius;
        float uy = c.up.y * radius;
        float uz = c.up.z * radius;
        float px = (float) x;
        float py = (float) y;
        float pz = (float) z;
        quad(px - rx - ux, py - ry - uy, pz - rz - uz, px + rx - ux, py + ry - uy, pz + rz - uz, px + rx + ux, py + ry + uy, pz + rz + uz,
            px - rx + ux, py - ry + uy, pz - rz + uz, 0, 0, 1, 1, colour, colour, LightTexture.FULL_BRIGHT,
            extra(1, 1, soft, GLOW | (indoors ? INDOORS : 0)), 0);
    }

    private void sort() {
        if (!sorted) {
            Arrays.sort(order, 0, n);
            sorted = true;
        }
    }

    public void write(BufferBuilder b) {
        sort();
        for (int k = 0; k < n; k++) {
            int e = (int) order[k];
            int p = e * F;
            int q = e * I;
            int dyn = i[q + 4];
            float r = (dyn >> 16 & 255) / 255F;
            float g = (dyn >> 8 & 255) / 255F;
            float l = (dyn & 255) / 255F;
            b.addVertex(f[p], f[p + 1], f[p + 2], i[q], f[p + 12], f[p + 15], i[q + 3], i[q + 2], r, g, l);
            b.addVertex(f[p + 3], f[p + 4], f[p + 5], i[q], f[p + 14], f[p + 15], i[q + 3], i[q + 2], r, g, l);
            b.addVertex(f[p + 6], f[p + 7], f[p + 8], i[q + 1], f[p + 14], f[p + 13], i[q + 3], i[q + 2], r, g, l);
            b.addVertex(f[p + 9], f[p + 10], f[p + 11], i[q + 1], f[p + 12], f[p + 13], i[q + 3], i[q + 2], r, g, l);
        }
    }

    /** For shader packs: vanilla's particle format in two passes, first ordinary, then additive quads. Returns the number written. */
    int writePlain(BufferBuilder b, boolean additive) {
        sort();
        int written = 0;
        for (int k = 0; k < n; k++) {
            int e = (int) order[k];
            int q = e * I;
            int x = i[q + 3];
            if ((x & 255) > 127 != additive) {
                continue;
            }
            int shape = x >> 8 & 7;
            int p = e * F;
            float u0 = f[p + 12];
            float v0 = f[p + 13];
            float u1 = f[p + 14];
            float v1 = f[p + 15];
            if (shape != SPRITE) {
                float[] cell = Sprites.cell(shape == GLOW ? "glow" : "beam", 0);
                u0 = cell[0] + (cell[2] - cell[0]) * u0;
                u1 = cell[0] + (cell[2] - cell[0]) * u1;
                v0 = cell[1] + (cell[3] - cell[1]) * v0;
                v1 = cell[1] + (cell[3] - cell[1]) * v1;
            }
            int light = (x >> 23 & 127) > 64 ? LightTexture.FULL_BRIGHT : i[q + 2];
            plain(b, p, u0, v1, i[q], light);
            plain(b, p + 3, u1, v1, i[q], light);
            plain(b, p + 6, u1, v0, i[q + 1], light);
            plain(b, p + 9, u0, v0, i[q + 1], light);
            written++;
        }
        return written;
    }

    private void plain(BufferBuilder b, int p, float u, float v, int colour, int light) {
        b.addVertex(f[p], f[p + 1], f[p + 2]).setUv(u, v).setColor(colour).setLight(light);
    }
}
