package com.thelasttrain.creatures.boss.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.thelasttrain.creatures.boss.Ground;
import com.thelasttrain.creatures.boss.brute.BruteAct;
import com.thelasttrain.creatures.boss.brute.BruteBody;
import com.thelasttrain.creatures.boss.brute.BruteEntity;
import com.thelasttrain.creatures.boss.brute.Plate;
import com.thelasttrain.creatures.boss.rig.Pose;
import com.thelasttrain.creatures.boss.rig.Skeleton;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Draws the Brute, and the plates that have broken off it where they fell. */
final class BruteRenderer extends EntityRenderer<BruteEntity> {
    private static final Skeleton S = Skeleton.BRUTE;
    private static final ResourceLocation BODY = BossAssets.texture("brute");
    private static final RenderType GLOW = RenderType.eyes(BossAssets.glow("brute"));
    private static final int LEAST_LIGHT = 3;
    /** Middle of each plate and the way it faces, in the bind pose. */
    private static final Vector3f[] MIDDLE = {new Vector3f(-29, 26, 0), new Vector3f(28, 55, 0), new Vector3f(0, 46, -13)};
    private static final Vector3f[] FACING = {new Vector3f(-1, 0, 0), new Vector3f(0.8F, 0.6F, 0), new Vector3f(0, 0, -1)};
    private static final float GRAVITY = 17;

    /** A plate in flight or on the ground. Its whole path is known from the start. */
    private static final class Shed {
        final Pose pose = new Pose(S);
        /** Model units to the world, relative to {@link #from}. */
        final Matrix4f frame;
        final Vec3 from;
        final Vec3 speed;
        final float lands;
        final Vector3f axis;
        final float angle;
        final float at;

        Shed(BruteEntity e, Pose pose, Plate p, float partial, float now) {
            this.pose.copy(pose);
            at = now;
            Vector3f middle = pose.matrix(p.bone).transformPosition(new Vector3f(MIDDLE[p.ordinal()]));
            from = e.body.toWorld(middle, partial);
            Vec3 feet = e.getPosition(partial);
            frame = BossMesh.stand(new Matrix4f(), feet.subtract(from), Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot));
            Vector3f out = frame.transformDirection(pose.matrix(p.bone).transformDirection(new Vector3f(FACING[p.ordinal()]))).normalize();
            Vec3 away = new Vec3(out.x, 0, out.z).normalize();
            speed = away.scale(3.4).add(0, 4.2, 0);
            double y = Ground.height(e.level(), from.x + speed.x, from.z + speed.z, feet.y, 1.5, 4);
            double drop = from.y - (Double.isNaN(y) ? feet.y : y) - 0.22;
            lands = (float) ((speed.y + Math.sqrt(speed.y * speed.y + 2 * GRAVITY * Math.max(0, drop))) / GRAVITY);
            // Turns over once on its way and comes to lie on its inner side.
            axis = new Vector3f(out).cross(0, 1, 0);
            angle = (float) Math.acos(Mth.clamp(out.y, -1, 1)) + (float) Math.PI * 2;
            if (axis.lengthSquared() < 1.0E-4F) {
                axis.set(1, 0, 0);
            }
            axis.normalize();
        }

        Matrix4f place(Matrix4f stack, Vec3 origin, float now) {
            float t = Math.min(now - at, lands);
            Vec3 p = from.add(speed.scale(t)).add(0, -GRAVITY * t * t / 2, 0).subtract(origin);
            return new Matrix4f(stack).translate((float) p.x, (float) p.y, (float) p.z).rotate(new Quaternionf().rotationAxis(angle * t / lands, axis)).mul(frame);
        }
    }

    private static final class Memory {
        final Shed[] shed = new Shed[3];
        boolean known;
        int plates;
    }

    private final WeakHashMap<BruteEntity, Memory> memories = new WeakHashMap<>();
    private final boolean[] hidden = new boolean[S.size()];

    BruteRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 1.6F;
    }

    @Override
    public ResourceLocation getTextureLocation(BruteEntity e) {
        return BODY;
    }

    private static int light(BruteEntity e, Vec3 at) {
        int l = LevelRenderer.getLightColor(e.level(), BlockPos.containing(at));
        return LightTexture.pack(Math.max(LEAST_LIGHT, LightTexture.block(l)), LightTexture.sky(l));
    }

    @Override
    public void render(BruteEntity e, float ignored, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        BossMesh mesh = BossAssets.mesh("brute");
        BruteBody body = e.body;
        Pose pose = body.pose(partial);
        Vec3 at = e.getPosition(partial);
        float now = (e.tickCount + partial) / 20F;
        float sink = e.sinking(partial);
        Matrix4f root = BossMesh.stand(stack.last().pose(), new Vec3(0, -2.2 * sink, 0), Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot));
        double away = entityRenderDispatcher.camera.getPosition().distanceTo(at);
        float smallest = (float) (away * away * 2.0E-4);

        Memory memory = memories.computeIfAbsent(e, b -> new Memory());
        int plates = 0;
        for (Plate p : Plate.values()) {
            boolean on = e.has(p);
            plates |= on ? 1 << p.ordinal() : 0;
            if (!on && memory.known && (memory.plates >> p.ordinal() & 1) != 0) {
                memory.shed[p.ordinal()] = new Shed(e, pose, p, partial, now);
            }
        }
        memory.known = true;
        memory.plates = plates;

        for (int i = 0; i < hidden.length; i++) {
            Plate p = plateOf(i);
            hidden[i] = p != null && !e.has(p);
        }
        int overlay = OverlayTexture.pack(OverlayTexture.NO_WHITE_U, OverlayTexture.v(e.hurtTime > 3 && !e.isDeadOrDying()));
        mesh.body(root, pose, hidden, null, buffers.getBuffer(RenderType.entityCutout(BODY)), light(e, at.add(0, 2, 0)), overlay, smallest);
        BruteAct act = body.act();
        float t = body.time(partial);
        float life = act == BruteAct.DEATH ? Mth.clamp(1 - (t - 0.8F) / 3, 0, 1) : 1;
        float rate = 0.9F + 0.35F * (e.phase() - 1);
        float flare = switch (act) {
            case TELEGRAPH -> Mth.clamp(t / 1.1F, 0, 1);
            case CHARGE -> 1;
            case SLAM -> t < act.contact ? t / act.contact : Math.max(0, 1 - (t - act.contact) * 3);
            case ROAR -> Mth.clamp(1.4F - Math.abs(t - 1.2F), 0, 1);
            case STUNNED -> Mth.sin(t * 17) * 0.5F + 0.2F;
            default -> 0;
        };
        mesh.glow(hidden, buffers.getBuffer(GLOW), smallest, (bone, heart) -> {
            float f = Mth.frac(now * rate - heart * 0.006F) - 0.2F;
            return life * (0.42F + 0.36F * (float) Math.exp(-f * f * 90) + 0.4F * flare);
        });

        for (Plate p : Plate.values()) {
            Shed s = memory.shed[p.ordinal()];
            if (s != null) {
                boolean[] others = new boolean[S.size()];
                for (int i = 0; i < others.length; i++) {
                    others[i] = plateOf(i) != p;
                }
                float far = Math.min(now - s.at, s.lands);
                mesh.body(s.place(stack.last().pose(), at, now), s.pose, others, null, buffers.getBuffer(RenderType.entityCutout(BODY)),
                    light(e, s.from.add(s.speed.scale(far)).add(0, 0.5 - GRAVITY * far * far / 2, 0)), OverlayTexture.NO_OVERLAY, smallest);
            }
        }
        super.render(e, ignored, partial, stack, buffers, light);
    }

    @Nullable
    private static Plate plateOf(int bone) {
        for (Plate p : Plate.values()) {
            if (S.under(bone, p.bone)) {
                return p;
            }
        }
        return null;
    }
}
