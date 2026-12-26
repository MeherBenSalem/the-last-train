package com.thelasttrain.rendering.fx.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/** Textured boxes for rubble and machinery. */
final class Boxes {
    private Boxes() {}

    static void box(VertexConsumer out, PoseStack.Pose p, float x0, float y0, float z0, float x1, float y1, float z1, float u0, float v0, float u1, float v1,
        int colour, int light, int overlay) {
        face(out, p, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, u0, v0, u1, v1, colour, light, overlay, 0, 1, 0);
        face(out, p, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, u0, v0, u1, v1, colour, light, overlay, 0, -1, 0);
        face(out, p, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, u0, v0, u1, v1, colour, light, overlay, 0, 0, 1);
        face(out, p, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, u0, v0, u1, v1, colour, light, overlay, 0, 0, -1);
        face(out, p, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, u0, v0, u1, v1, colour, light, overlay, 1, 0, 0);
        face(out, p, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, u0, v0, u1, v1, colour, light, overlay, -1, 0, 0);
    }

    private static void face(VertexConsumer out, PoseStack.Pose p, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz,
        float dx, float dy, float dz, float u0, float v0, float u1, float v1, int colour, int light, int overlay, float nx, float ny, float nz) {
        out.addVertex(p, ax, ay, az).setColor(colour).setUv(u0, v1).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
        out.addVertex(p, bx, by, bz).setColor(colour).setUv(u1, v1).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
        out.addVertex(p, cx, cy, cz).setColor(colour).setUv(u1, v0).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
        out.addVertex(p, dx, dy, dz).setColor(colour).setUv(u0, v0).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
    }
}
