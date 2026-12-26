package com.thelasttrain.rendering.train.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.thelasttrain.LastTrain;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * One model of the train in flat arrays: the Bedrock geometry, its baked light and what drives its bones, as written by
 * tools/modelkit/train. Positions are carriage-local blocks (+Z forward, +Y up, +X left) with every bone at rest.
 */
final class TrainMesh {
    static final int TRANSLUCENT = 1;
    static final int GLOWS = 2;
    static final int INSIDE = 4;

    /** Bones come parents first. Faces {@code from} to {@code to} belong to this bone. */
    record Bone(String name, int parent, Vector3f pivot, Matrix4f rest, Drive drive, int from, int to) {}

    final String id;
    final ResourceLocation texture;
    final ResourceLocation glow;
    final Bone[] bones;
    /** Per face: first quad (with one extra entry at the end), bone, flags, detail level 0 to 2, and normal. */
    final int[] faceQuad;
    final short[] faceBone;
    final byte[] flags;
    final byte[] detail;
    final float[] normal;
    /** Per vertex, four to a quad, counter-clockwise seen from outside: x, y, z, u, v. */
    final float[] vertex;
    /** Per vertex: open space, sky, mains lamps, emergency lamps, fire and instruments, 0 to 255 each. */
    final byte[] light;

    private static final Map<String, int[][]> CORNERS = new HashMap<>();

    static {
        // Top left, top right, bottom right, bottom left seen from outside, as in tools/modelkit/train/bake.py
        CORNERS.put("west", new int[][] {{1, 1, 1}, {1, 1, 0}, {1, 0, 0}, {1, 0, 1}});
        CORNERS.put("east", new int[][] {{0, 1, 0}, {0, 1, 1}, {0, 0, 1}, {0, 0, 0}});
        CORNERS.put("north", new int[][] {{0, 1, 1}, {1, 1, 1}, {1, 0, 1}, {0, 0, 1}});
        CORNERS.put("south", new int[][] {{1, 1, 0}, {0, 1, 0}, {0, 0, 0}, {1, 0, 0}});
        CORNERS.put("up", new int[][] {{0, 1, 0}, {1, 1, 0}, {1, 1, 1}, {0, 1, 1}});
        CORNERS.put("down", new int[][] {{0, 0, 1}, {1, 0, 1}, {1, 0, 0}, {0, 0, 0}});
    }

    static TrainMesh load(String id) {
        String base = "/lasttrain/traingeo/" + id;
        try (InputStream geo = open(base + ".geo.json"); InputStream rig = open(base + ".rig.json"); InputStream bake = open(base + ".bake")) {
            return new TrainMesh(id, json(geo).getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject(), json(rig),
                ByteBuffer.wrap(new DataInputStream(bake).readAllBytes()).order(ByteOrder.LITTLE_ENDIAN));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static InputStream open(String path) {
        InputStream in = TrainMesh.class.getResourceAsStream(path);
        if (in == null) {
            throw new IllegalStateException("Missing train model file " + path);
        }
        return in;
    }

    private static JsonObject json(InputStream in) {
        return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private TrainMesh(String id, JsonObject geo, JsonObject rig, ByteBuffer bake) {
        this.id = id;
        texture = ResourceLocation.fromNamespaceAndPath(LastTrain.MOD_ID, "textures/train/" + id + ".png");
        glow = ResourceLocation.fromNamespaceAndPath(LastTrain.MOD_ID, "textures/train/" + id + "_e.png");
        float tw = geo.getAsJsonObject("description").get("texture_width").getAsFloat();
        float th = geo.getAsJsonObject("description").get("texture_height").getAsFloat();
        if (bake.getInt() != 0x3142544C) {
            throw new IllegalStateException(id + ".bake is not a light file");
        }
        int faces = bake.getInt();
        // First pass over the light file: how many quads there are.
        int at = bake.position();
        int total = 0;
        for (int i = 0, p = at; i < faces; i++) {
            int nu = bake.get(p + 2) & 255;
            int nv = bake.get(p + 3) & 255;
            total += nu * nv;
            p += 4 + (nu + 1) * (nv + 1) * 5;
        }
        faceQuad = new int[faces + 1];
        faceBone = new short[faces];
        flags = new byte[faces];
        detail = new byte[faces];
        normal = new float[faces * 3];
        vertex = new float[total * 20];
        light = new byte[total * 20];

        List<Bone> list = new ArrayList<>();
        Map<String, Integer> index = new HashMap<>();
        int face = 0;
        int quad = 0;
        Vector3f[] q = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};
        for (JsonElement e : geo.getAsJsonArray("bones")) {
            JsonObject b = e.getAsJsonObject();
            String name = b.get("name").getAsString();
            int parent = b.has("parent") ? index.get(b.get("parent").getAsString()) : -1;
            Vector3f pivot = point(b.getAsJsonArray("pivot"));
            Matrix4f rest = parent < 0 ? new Matrix4f() : new Matrix4f(list.get(parent).rest);
            Matrix4f above = new Matrix4f(rest);
            if (b.has("rotation")) {
                turn(rest, pivot, b.getAsJsonArray("rotation"));
            }
            int from = face;
            if (b.has("cubes")) {
                for (JsonElement ce : b.getAsJsonArray("cubes")) {
                    JsonObject c = ce.getAsJsonObject();
                    JsonArray o = c.getAsJsonArray("origin");
                    JsonArray s = c.getAsJsonArray("size");
                    float[][] lh = new float[2][3];
                    for (int i = 0; i < 2; i++) {
                        lh[0][i] = o.get(i).getAsFloat() / 16;
                        lh[1][i] = (o.get(i).getAsFloat() + s.get(i).getAsFloat()) / 16;
                    }
                    lh[0][2] = -(o.get(2).getAsFloat() + s.get(2).getAsFloat()) / 16;
                    lh[1][2] = -o.get(2).getAsFloat() / 16;
                    Matrix4f m = rest;
                    if (c.has("rotation")) {
                        m = new Matrix4f(rest);
                        turn(m, point(c.getAsJsonArray("pivot")), c.getAsJsonArray("rotation"));
                    }
                    for (Map.Entry<String, JsonElement> f : c.getAsJsonObject("uv").entrySet()) {
                        int[][] k = CORNERS.get(f.getKey());
                        for (int i = 0; i < 4; i++) {
                            m.transformPosition(q[i].set(lh[k[i][0]][0], lh[k[i][1]][1], lh[k[i][2]][2]));
                        }
                        JsonObject uv = f.getValue().getAsJsonObject();
                        JsonArray uo = uv.getAsJsonArray("uv");
                        JsonArray us = uv.getAsJsonArray("uv_size");
                        faceQuad[face] = quad;
                        faceBone[face] = (short) list.size();
                        flags[face] = bake.get(at);
                        detail[face] = bake.get(at + 1);
                        Vector3f right = new Vector3f(q[1]).sub(q[0]);
                        Vector3f down = new Vector3f(q[3]).sub(q[0]);
                        Vector3f n = new Vector3f(down).cross(right).normalize();
                        normal[face * 3] = n.x;
                        normal[face * 3 + 1] = n.y;
                        normal[face * 3 + 2] = n.z;
                        int nu = bake.get(at + 2) & 255;
                        int nv = bake.get(at + 3) & 255;
                        at += 4;
                        float u0 = uo.get(0).getAsFloat() / tw;
                        float v0 = uo.get(1).getAsFloat() / th;
                        float du = us.get(0).getAsFloat() / tw;
                        float dv = us.get(1).getAsFloat() / th;
                        for (int j = 0; j < nv; j++) {
                            for (int i = 0; i < nu; i++) {
                                corner(quad * 4, q[0], right, down, i, j, nu, nv, u0, v0, du, dv, bake, at);
                                corner(quad * 4 + 1, q[0], right, down, i, j + 1, nu, nv, u0, v0, du, dv, bake, at);
                                corner(quad * 4 + 2, q[0], right, down, i + 1, j + 1, nu, nv, u0, v0, du, dv, bake, at);
                                corner(quad * 4 + 3, q[0], right, down, i + 1, j, nu, nv, u0, v0, du, dv, bake, at);
                                quad++;
                            }
                        }
                        at += (nu + 1) * (nv + 1) * 5;
                        face++;
                    }
                }
            }
            index.put(name, list.size());
            Drive drive = rig.has(name) ? Drive.of(rig.getAsJsonObject(name), pivot, above) : null;
            list.add(new Bone(name, parent, pivot, rest, drive, from, face));
        }
        if (face != faces) {
            throw new IllegalStateException(id + ": the light file has " + faces + " faces, the geometry " + face);
        }
        faceQuad[faces] = quad;
        bones = list.toArray(Bone[]::new);
    }

    private void corner(int v, Vector3f o, Vector3f right, Vector3f down, int i, int j, int nu, int nv, float u0, float v0, float du, float dv,
        ByteBuffer bake, int at) {
        float a = (float) i / nu;
        float b = (float) j / nv;
        vertex[v * 5] = o.x + right.x * a + down.x * b;
        vertex[v * 5 + 1] = o.y + right.y * a + down.y * b;
        vertex[v * 5 + 2] = o.z + right.z * a + down.z * b;
        vertex[v * 5 + 3] = u0 + du * a;
        vertex[v * 5 + 4] = v0 + dv * b;
        bake.get(at + (j * (nu + 1) + i) * 5, light, v * 5, 5);
    }

    /** File coordinates are sixteenths of a block with Z pointing backwards. */
    private static Vector3f point(JsonArray a) {
        return new Vector3f(a.get(0).getAsFloat() / 16, a.get(1).getAsFloat() / 16, -a.get(2).getAsFloat() / 16);
    }

    private static void turn(Matrix4f m, Vector3f pivot, JsonArray r) {
        m.translate(pivot)
            .rotateZ((float) Math.toRadians(-r.get(2).getAsFloat())).rotateY((float) Math.toRadians(-r.get(1).getAsFloat()))
            .rotateX((float) Math.toRadians(r.get(0).getAsFloat()))
            .translate(-pivot.x, -pivot.y, -pivot.z);
    }

    int quads() {
        return faceQuad[faceQuad.length - 1];
    }
}
