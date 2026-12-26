package com.thelasttrain.rendering.train.client;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** One model on the graphics card, and the second way of drawing it, vertex by vertex, for shader packs. */
final class TrainModel {
    private static final int GLASS = 6;

    final TrainMesh mesh;
    /** Outside at detail 0 to 2, inside at detail 0 to 2, then everything translucent. */
    private final VertexBuffer[] buffers = new VertexBuffer[7];
    private boolean uploaded;
    /** From rest to camera-relative world axes; null hides the bone. */
    private final Matrix4f[] now;
    private final Matrix4f[] storage;
    /** For shader packs only: colour and packed light of each vertex. */
    private int[] colour;
    private int[] packed;
    private double shaded = Double.NEGATIVE_INFINITY;

    TrainModel(String id) {
        mesh = TrainMesh.load(id);
        if (mesh.bones.length > TrainShader.BONES) {
            throw new IllegalStateException(id + " has " + mesh.bones.length + " bones; the shader takes " + TrainShader.BONES);
        }
        now = new Matrix4f[mesh.bones.length];
        storage = new Matrix4f[mesh.bones.length];
        for (int i = 0; i < storage.length; i++) {
            storage[i] = new Matrix4f();
        }
    }

    /** How much of the model to draw. Distances are to the nearest point of the carriage. */
    record Detail(int outside, int inside) {
        static Detail at(float distance, int detailDistance) {
            float d = distance / detailDistance;
            return new Detail(d < 0.5F ? 2 : d < 1 ? 1 : 0, d < 0.2F ? 2 : d < 0.45F ? 1 : d < 0.9F ? 0 : -1);
        }
    }

    /** Works out where every bone is. Bogies stay on the rails; the rest rides on {@code body}, which sways. */
    void pose(Frame f, Matrix4f rails, Matrix4f body) {
        for (int i = 0; i < now.length; i++) {
            TrainMesh.Bone b = mesh.bones[i];
            Matrix4f up = b.parent() >= 0 ? now[b.parent()] : b.name().startsWith("bogie_") ? rails : body;
            if (up == null) {
                now[i] = null;
                continue;
            }
            Matrix4f m = storage[i].set(up);
            now[i] = b.drive() == null || b.drive().apply(f, m) ? m : null;
        }
    }

    Matrix4f bone(int i) {
        return now[i];
    }

    int find(String name) {
        for (int i = 0; i < mesh.bones.length; i++) {
            if (mesh.bones[i].name().equals(name)) {
                return i;
            }
        }
        return -1;
    }

    // ------------------------------------------------------------------ fast path

    private void upload() {
        uploaded = true;
        for (int g = 0; g < buffers.length; g++) {
            try (ByteBufferBuilder bytes = new ByteBufferBuilder(1 << 18)) {
                BufferBuilder out = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, TrainShader.FORMAT);
                for (int f = 0; f < mesh.faceBone.length; f++) {
                    if (group(f) == g) {
                        write(out, f);
                    }
                }
                MeshData data = out.build();
                if (data != null) {
                    buffers[g] = new VertexBuffer(VertexBuffer.Usage.STATIC);
                    buffers[g].bind();
                    buffers[g].upload(data);
                }
            }
        }
        VertexBuffer.unbind();
    }

    private int group(int f) {
        int flags = mesh.flags[f];
        return (flags & TrainMesh.TRANSLUCENT) != 0 ? GLASS : ((flags & TrainMesh.INSIDE) != 0 ? 3 : 0) + mesh.detail[f];
    }

    private void write(BufferBuilder out, int f) {
        int inside = (mesh.flags[f] & TrainMesh.INSIDE) != 0 ? 1 : 0;
        for (int v = mesh.faceQuad[f] * 4; v < mesh.faceQuad[f + 1] * 4; v++) {
            byte[] l = mesh.light;
            out.addVertex(mesh.vertex[v * 5], mesh.vertex[v * 5 + 1], mesh.vertex[v * 5 + 2])
                .setColor(l[v * 5] & 255, l[v * 5 + 1] & 255, l[v * 5 + 2] & 255, l[v * 5 + 3] & 255)
                .setUv(mesh.vertex[v * 5 + 3], mesh.vertex[v * 5 + 4]).setUv1(mesh.faceBone[f], l[v * 5 + 4] & 255).setUv2(inside, 0)
                .setNormal(mesh.normal[f * 3], mesh.normal[f * 3 + 1], mesh.normal[f * 3 + 2]);
        }
    }

    private boolean anyGlass() {
        return !uploaded || buffers[GLASS] != null;
    }

    /** Draws from the graphics card with the train's own shader. */
    void draw(WorldLight light, TrainLamps lamps, float snow, int carriage, Detail detail, boolean glass, Matrix4f scratch) {
        if (!uploaded) {
            upload();
        }
        if (glass && !anyGlass()) {
            return;
        }
        for (int i = 0; i < now.length; i++) {
            Drive d = mesh.bones[i].drive();
            TrainShader.bone(i, now[i], d == null ? 1 : d.shine);
        }
        ShaderInstance s = TrainShader.get();
        s.safeGetUniform("SideLight").set(light.sides(scratch));
        s.safeGetUniform("RoofLight").set(light.now[16], light.now[17], light.now[18], light.now[19]);
        s.safeGetUniform("Lamps").set(lamps.mains(carriage), lamps.emergency(carriage), lamps.fire(), snow);
        TrainShader.begin(mesh, now.length, glass);
        for (int g = 0; g < buffers.length; g++) {
            boolean on = g == GLASS ? glass : !glass && (g < 3 ? g <= detail.outside : g - 3 <= detail.inside);
            if (on && buffers[g] != null) {
                buffers[g].bind();
                buffers[g].draw();
            }
        }
        TrainShader.end(glass);
    }

    // ------------------------------------------------------------------ shader packs

    /** The shader's light formula on the processor. Light levels are whole numbers here, so the colour carries what is left over. */
    private void shade(WorldLight light, TrainLamps lamps, int carriage, float day) {
        int n = mesh.light.length / 5;
        if (colour == null) {
            colour = new int[n];
            packed = new int[n];
        }
        float mains = lamps.mains(carriage) / 255;
        float emergency = lamps.emergency(carriage) / 255;
        float fire = lamps.fire() / 255;
        for (int f = 0; f < mesh.faceBone.length; f++) {
            boolean inside = (mesh.flags[f] & TrainMesh.INSIDE) != 0;
            float form = inside ? 0.86F + 0.14F * mesh.normal[f * 3 + 1] : 1;
            for (int v = mesh.faceQuad[f] * 4; v < mesh.faceQuad[f + 1] * 4; v++) {
                byte[] l = mesh.light;
                float a = (l[v * 5 + 2] & 255) * mains;
                float r = (l[v * 5 + 3] & 255) * emergency;
                float c = (l[v * 5 + 4] & 255) * fire;
                float lamp = Mth.clamp(a + r * 0.8F + c, 0, 1);
                float x = mesh.vertex[v * 5];
                float y = mesh.vertex[v * 5 + 1];
                float z = mesh.vertex[v * 5 + 2];
                float open = level(Mth.clamp((l[v * 5 + 1] & 255) / 255F * (inside ? 2.2F : 1.25F), 0, 1));
                float sky = Math.min(open, light.at(x, y, z, inside, 1));
                float block = Math.max(level(lamp), Math.min(light.at(x, y, z, inside, 0), inside ? open : 15));
                int bl = Mth.clamp(Mth.ceil(block - 0.02F), 0, 15);
                int sl = Mth.clamp(Mth.ceil(sky - 0.02F), 0, 15);
                float k = (bright(block) + day * bright(sky) + 0.02F) / (bright(bl) + day * bright(sl) + 0.02F);
                float shade = (0.25F + 0.75F * (l[v * 5] & 255) / 255F) * form * Math.min(1, k) * 255;
                float part = r / Math.max(a + r + c, 1e-3F) * Mth.clamp(lamp * 3, 0, 1);
                colour[v] = FastColor.ARGB32.color(255, (int) shade, (int) (shade * (1 - 0.68F * part)), (int) (shade * (1 - 0.78F * part)));
                packed[v] = bl << 4 | sl << 20;
            }
        }
    }

    private static float level(float i) {
        return 60 * i / (1 + 3 * i);
    }

    private static float bright(float level) {
        float f = level / 15;
        return f / (4 - 3 * f);
    }

    /** Hands the visible faces to vanilla's entity render types, which every shader pack knows. */
    void stream(MultiBufferSource buffers, WorldLight light, TrainLamps lamps, int carriage, float day, double time, Detail detail, boolean glass,
        boolean shadow, Matrix4f view) {
        TrainTextures.ready(mesh);
        if (Math.abs(time - shaded) > 0.15) {
            shaded = time;
            shade(light, lamps, carriage, day);
        }
        VertexConsumer out = buffers.getBuffer(glass ? Layers.GLASS.apply(mesh.texture) : RenderType.entityCutout(mesh.texture));
        emit(out, detail, glass, false, shadow, view);
        if (!glass && !shadow) {
            emit(buffers.getBuffer(RenderType.eyes(mesh.glow)), detail, false, true, false, view);
        }
    }

    private void emit(VertexConsumer out, Detail detail, boolean glass, boolean glow, boolean shadow, Matrix4f view) {
        Vector3f eye = new Vector3f();
        Matrix4f inverse = new Matrix4f();
        Matrix4f placed = new Matrix4f();
        for (int b = 0; b < now.length; b++) {
            TrainMesh.Bone bone = mesh.bones[b];
            if (now[b] == null || bone.from() == bone.to() || bone.name().equals("shadow")) {
                continue;
            }
            float shine = bone.drive() == null ? 1 : bone.drive().shine;
            if (glow && shine < 0.01F) {
                continue;
            }
            int lit = glow ? FastColor.ARGB32.colorFromFloat(1, Math.min(1, shine), Math.min(1, shine), Math.min(1, shine)) : 0;
            now[b].invertAffine(inverse).transformPosition(eye.zero());
            Matrix4f m = view == null ? now[b] : view.mul(now[b], placed);
            for (int f = bone.from(); f < bone.to(); f++) {
                int flags = mesh.flags[f];
                if (glass != ((flags & TrainMesh.TRANSLUCENT) != 0) || glow && (flags & TrainMesh.GLOWS) == 0
                    || !glass && mesh.detail[f] > ((flags & TrainMesh.INSIDE) != 0 ? detail.inside : detail.outside)) {
                    continue;
                }
                float nx = mesh.normal[f * 3];
                float ny = mesh.normal[f * 3 + 1];
                float nz = mesh.normal[f * 3 + 2];
                int v0 = mesh.faceQuad[f] * 4;
                float[] p = mesh.vertex;
                if (!shadow && (eye.x - p[v0 * 5]) * nx + (eye.y - p[v0 * 5 + 1]) * ny + (eye.z - p[v0 * 5 + 2]) * nz <= 0) {
                    continue; // seen from behind
                }
                float wx = m.m00() * nx + m.m10() * ny + m.m20() * nz;
                float wy = m.m01() * nx + m.m11() * ny + m.m21() * nz;
                float wz = m.m02() * nx + m.m12() * ny + m.m22() * nz;
                for (int v = v0; v < mesh.faceQuad[f + 1] * 4; v++) {
                    float x = p[v * 5];
                    float y = p[v * 5 + 1];
                    float z = p[v * 5 + 2];
                    out.addVertex(m.m00() * x + m.m10() * y + m.m20() * z + m.m30(), m.m01() * x + m.m11() * y + m.m21() * z + m.m31(),
                        m.m02() * x + m.m12() * y + m.m22() * z + m.m32(), glow ? lit : colour[v], p[v * 5 + 3], p[v * 5 + 4],
                        OverlayTexture.NO_OVERLAY, glow ? 0xF000F0 : packed[v], wx, wy, wz);
                }
            }
        }
    }
}
