package com.thelasttrain.combat.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.thelasttrain.LastTrain;
import com.thelasttrain.configuration.ClientSettings;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.CarriagePose;
import com.thelasttrain.train.client.ClientTrain;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Spent cases that hop out of the weapon, bounce on the carriage floor or the ground and lie there for a moment. */
final class Casings {
    private static final class Case {
        int carriage;
        Vec3 at;
        Vec3 was;
        Vec3 v;
        float turn;
        float turnWas;
        float spin;
        Vector3f axis;
        boolean shell;
        boolean big;
        boolean rang;
        int age;
    }

    private static final ResourceLocation TEXTURE = LastTrain.id("textures/item/casings.png");
    private static final int LIFE = 90;
    private static final List<Case> ALL = new ArrayList<>();

    private Casings() {}

    static void eject(LivingEntity e, String weapon) {
        if (ClientSettings.particleBudget() <= 0) {
            return;
        }
        boolean turret = weapon.equals("mounted_turret");
        ClientTrain t = ClientTrain.get();
        int c = t == null ? -1 : TrainPhysics.ride(e).carriage;
        CarriagePose pose = c < 0 ? null : t.pose(c);
        Vec3 look = e.getViewVector(1);
        Vec3 right = look.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 from = turret ? e.getEyePosition().add(look.scale(0.55)).add(right.scale(0.25)).subtract(0, 0.6, 0) : Hands.point(e, "eject", 1);
        var r = Sfx.RANDOM;
        Vec3 v = right.scale(0.13 + r.nextDouble() * 0.05).add(0, 0.13 + r.nextDouble() * 0.05, 0).add(look.scale(-0.03 + r.nextDouble() * 0.03));
        Case k = new Case();
        k.carriage = c;
        k.at = pose == null ? from : pose.toLocal(from);
        k.was = k.at;
        k.v = pose == null ? v.add(e.getX() - e.xo, 0, e.getZ() - e.zo) : pose.dirToLocal(v);
        k.turn = r.nextFloat() * 6;
        k.turnWas = k.turn;
        k.spin = 0.7F + r.nextFloat() * 0.6F;
        k.axis = new Vector3f(r.nextFloat() - 0.5F, r.nextFloat() + 0.3F, r.nextFloat() - 0.5F).normalize();
        k.shell = weapon.equals("shotgun");
        k.big = turret;
        if (ALL.size() >= 48) {
            ALL.removeFirst();
        }
        ALL.add(k);
    }

    static void tick() {
        ClientTrain t = ClientTrain.get();
        ClientLevel level = Minecraft.getInstance().level;
        ALL.removeIf(k -> ++k.age > LIFE || level == null || k.carriage >= 0 && t == null);
        for (Case k : ALL) {
            k.was = k.at;
            k.turnWas = k.turn;
            k.turn += k.spin;
            k.v = k.v.scale(0.98).subtract(0, 0.045, 0);
            Vec3 next = k.at.add(k.v);
            if (solid(k, t, level, new Vec3(next.x, k.at.y, next.z))) {
                k.v = new Vec3(-k.v.x * 0.3, k.v.y, -k.v.z * 0.3);
                next = k.at.add(0, k.v.y, 0);
            }
            if (solid(k, t, level, next)) {
                if (!k.rang) {
                    k.rang = true;
                    Sfx.at(k.carriage, k.at, "weapon.casing", 0.32F, k.shell ? 0.6F : k.big ? 0.75F : 1);
                }
                boolean rest = k.v.y > -0.09;
                k.v = rest ? Vec3.ZERO : new Vec3(k.v.x * 0.55, -k.v.y * 0.38, k.v.z * 0.55);
                k.spin *= rest ? 0 : 0.6F;
                next = k.at.add(k.v.x, 0, k.v.z);
            }
            k.at = next;
        }
    }

    private static boolean solid(Case k, ClientTrain t, ClientLevel level, Vec3 p) {
        if (k.carriage >= 0) {
            for (AABB b : t.solid(k.carriage)) {
                if (b.contains(p)) {
                    return true;
                }
            }
            return false;
        }
        BlockPos at = BlockPos.containing(p);
        var shape = level.getBlockState(at).getCollisionShape(level, at);
        return !shape.isEmpty() && shape.max(Direction.Axis.Y) > p.y - at.getY();
    }

    static void clear() {
        ALL.clear();
    }

    static void draw(PoseStack ps, MultiBufferSource buffers, Vec3 camera, float partial) {
        ClientTrain t = ClientTrain.get();
        ClientLevel level = Minecraft.getInstance().level;
        if (ALL.isEmpty() || level == null) {
            return;
        }
        VertexConsumer out = buffers.getBuffer(RenderType.entitySolid(TEXTURE));
        for (Case k : ALL) {
            if (k.carriage >= 0 && t == null) {
                continue;
            }
            Vec3 at = k.was.lerp(k.at, partial);
            Vec3 w = k.carriage < 0 ? at : t.framePose(k.carriage, partial).toWorld(at);
            if (w.distanceToSqr(camera) > 400) {
                continue;
            }
            ps.pushPose();
            ps.translate(w.x - camera.x, w.y - camera.y + 0.012, w.z - camera.z);
            ps.mulPose(new Quaternionf().rotationAxis(Mth.lerp(partial, k.turnWas, k.turn), k.axis));
            float s = k.big ? 1.9F : 1;
            box(out, ps.last(), (k.shell ? 0.011F : 0.0065F) * s, (k.shell ? 0.03F : 0.022F) * s, k.shell ? 0.5F : 0, LevelRenderer.getLightColor(level, BlockPos.containing(w)));
            ps.popPose();
        }
    }

    private static void box(VertexConsumer out, PoseStack.Pose p, float r, float h, float u, int light) {
        for (int i = 0; i < 4; i++) {
            float a = i * Mth.HALF_PI;
            float c = Mth.cos(a);
            float s = Mth.sin(a);
            face(out, p, light, u, c * r - s * -r, -h, s * r + c * -r, c * r - s * r, -h, s * r + c * r, h, c, s);
        }
        cap(out, p, light, u, r, h, 1);
        cap(out, p, light, u, r, -h, -1);
    }

    private static void face(VertexConsumer out, PoseStack.Pose p, int light, float u, float ax, float y0, float az, float bx, float y1, float bz, float h, float nx, float nz) {
        vertex(out, p, light, ax, y0, az, u, 1, nx, 0, nz);
        vertex(out, p, light, ax, h, az, u, 0, nx, 0, nz);
        vertex(out, p, light, bx, h, bz, u + 0.5F, 0, nx, 0, nz);
        vertex(out, p, light, bx, y1, bz, u + 0.5F, 1, nx, 0, nz);
    }

    private static void cap(VertexConsumer out, PoseStack.Pose p, int light, float u, float r, float y, int n) {
        vertex(out, p, light, -r, y, -r * n, u, 0.9F, 0, n, 0);
        vertex(out, p, light, -r, y, r * n, u, 1, 0, n, 0);
        vertex(out, p, light, r, y, r * n, u + 0.5F, 1, 0, n, 0);
        vertex(out, p, light, r, y, -r * n, u + 0.5F, 0.9F, 0, n, 0);
    }

    private static void vertex(VertexConsumer out, PoseStack.Pose p, int light, float x, float y, float z, float u, float v, float nx, float ny, float nz) {
        out.addVertex(p, x, y, z).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
    }
}
