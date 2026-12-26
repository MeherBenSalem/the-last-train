package com.thelasttrain.creatures.boss.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.thelasttrain.creatures.boss.colossus.Act;
import com.thelasttrain.creatures.boss.colossus.ColossusBody;
import com.thelasttrain.creatures.boss.colossus.ColossusEntity;
import com.thelasttrain.creatures.boss.colossus.ColossusState;
import com.thelasttrain.creatures.boss.colossus.ColossusTuning;
import com.thelasttrain.creatures.boss.colossus.WeakPoint;
import com.thelasttrain.creatures.boss.rig.Pose;
import com.thelasttrain.creatures.boss.rig.Skeleton;
import com.thelasttrain.rendering.fx.client.VeinPulse;
import com.thelasttrain.train.CarriagePose;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Draws the Colossus: body, veins that beat outward from the heart, weak points that show whether they are open, and the claw it loses. */
final class ColossusRenderer extends EntityRenderer<ColossusEntity> {
    private static final Skeleton S = Skeleton.COLOSSUS;
    private static final ResourceLocation BODY = BossAssets.texture("colossus");
    private static final RenderType GLOW = RenderType.eyes(BossAssets.glow("colossus"));
    private static final RenderType SHADOW = RenderType.entityTranslucent(ResourceLocation.withDefaultNamespace("textures/misc/shadow.png"));
    /** Light it never falls below, so that it can be made out at night. */
    private static final int LEAST_LIGHT = 4;

    private static final int CLAW = S.bone("arm_l2");
    private static final boolean[] ARM_L = under("arm_l1");
    private static final boolean[] ARM_R = under("arm_r1");
    private static final boolean[] LOST = under("arm_l2");
    private static final boolean[] NOT_CLAW = new boolean[S.size()];
    private static final int[] WEAK = new int[S.size()];

    static {
        for (int i = 0; i < S.size(); i++) {
            NOT_CLAW[i] = !LOST[i];
            WEAK[i] = -1;
            for (WeakPoint w : WeakPoint.values()) {
                if (S.under(i, w.bone)) {
                    WEAK[i] = w.ordinal();
                }
            }
        }
    }

    private final boolean[] hidden = new boolean[S.size()];
    private final float[] swell = new float[S.size()];
    /** The arm on the last carriage, in that carriage's frame, as it was before the door fell. */
    private Matrix4f clawFrame;
    private int clawOf = -1;
    private Pose claw;
    private float severedAt;

    ColossusRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 3.6F;
        shadowStrength = 0.8F;
    }

    private static boolean[] under(String top) {
        boolean[] out = new boolean[S.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = S.under(i, S.bone(top));
        }
        return out;
    }

    @Override
    public ResourceLocation getTextureLocation(ColossusEntity e) {
        return BODY;
    }

    @Override
    public boolean shouldRender(ColossusEntity e, Frustum frustum, double x, double y, double z) {
        return e.state().mode != ColossusState.Mode.GONE;
    }

    @Override
    public Vec3 getRenderOffset(ColossusEntity e, float partial) {
        return e.body.position(partial).subtract(e.getPosition(partial));
    }

    private static int light(ColossusEntity e, Vec3 at) {
        int a = LevelRenderer.getLightColor(e.level(), BlockPos.containing(at.add(0, 6, 0)));
        int b = LevelRenderer.getLightColor(e.level(), BlockPos.containing(at.add(0, 13, 0)));
        int block = Math.max(LEAST_LIGHT, Math.max(LightTexture.block(a), LightTexture.block(b)));
        return LightTexture.pack(block, Math.max(LightTexture.sky(a), LightTexture.sky(b)));
    }

    @Override
    public void render(ColossusEntity e, float ignored, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        BossMesh mesh = BossAssets.mesh("colossus");
        ColossusState s = e.state();
        ColossusBody body = e.body;
        float t = (s.actTicks + partial - 1) / 20F;
        float time = (e.tickCount + partial) / 20F;
        boolean severed = s.mode == ColossusState.Mode.SEVERED;
        Pose pose = body.pose(partial, e::carriage);
        Vec3 at = body.position(partial);
        float yaw = body.yaw(partial);
        // The stack stands at `at`: getRenderOffset has moved it there.
        Matrix4f root = BossMesh.stand(stack.last().pose(), Vec3.ZERO, yaw);
        double away = entityRenderDispatcher.camera.getPosition().distanceTo(at.add(0, 7, 0));
        float smallest = (float) (away * away * 2.0E-4);

        for (int i = 0; i < hidden.length; i++) {
            hidden[i] = severed && LOST[i];
            swell[i] = 1;
        }
        for (WeakPoint w : WeakPoint.values()) {
            boolean gone = s.burst(w);
            for (int i = 0; i < hidden.length; i++) {
                hidden[i] |= S.under(i, gone ? w.bone : w.husk);
            }
            if (!gone && s.open(w)) {
                swell[w.bone] = 1.03F + 0.05F * beat(time * 2.3F + w.ordinal() * 0.31F);
            }
        }
        mesh.body(root, pose, hidden, swell, buffers.getBuffer(RenderType.entityCutout(BODY)), light(e, at), OverlayTexture.NO_OVERLAY, smallest);
        float extra = VeinPulse.of(e.getId(), partial);
        mesh.glow(hidden, buffers.getBuffer(GLOW), smallest, (bone, heart) -> brightness(s, bone, heart, time, t) + extra * 0.5F);

        if (s.act == Act.SLAM && t < Act.SLAM.contact) {
            shadow(e, s, t, partial, at, stack, buffers);
        }
        claw(e, s, body, at, yaw, time, partial, pose, mesh, stack, buffers);
        super.render(e, yaw, partial, stack, buffers, light);
    }

    /** Two beats and a rest, once per unit of time. */
    private static float beat(float t) {
        float f = Mth.frac(t);
        float a = (f - 0.12F) / 0.07F;
        float b = (f - 0.34F) / 0.09F;
        return (float) (Math.exp(-a * a) + 0.65 * Math.exp(-b * b));
    }

    private static float brightness(ColossusState s, int bone, float heart, float time, float t) {
        int w = WEAK[bone];
        if (w >= 0) {
            WeakPoint p = WeakPoint.values()[w];
            if (!s.open(p)) {
                return 0.26F + 0.10F * beat(time * 0.8F);
            }
            // The weaker it gets, the faster it flutters.
            return 0.72F + 0.28F * beat(time * (2.3F + 2.5F * (1 - s.health[w])) + w * 0.31F);
        }
        float rate = s.mode == ColossusState.Mode.REVEAL ? 0.7F : 0.85F + 0.12F * s.phase;
        float b = 0.40F + 0.38F * beat(time * rate - heart * 0.0042F);
        float flare = switch (s.act) {
            case SLAM -> ARM_L[bone] ? charge(t, Act.SLAM.contact) : 0;
            case SWIPE -> ARM_R[bone] ? charge(t, Act.SWIPE.contact) : 0;
            case ROAR -> charge(t, Act.ROAR.contact) * Math.max(0, 1 - heart / 90);
            case GRAPPLE, GRIP -> ARM_L[bone] ? 0.35F : 0;
            case EMERGE -> 0.45F * Mth.clamp(1 - Math.abs(t - 7.6F) / 1.6F, 0, 1);
            default -> 0;
        };
        return b + 0.6F * flare;
    }

    /** Rises until the blow and is gone soon after it. */
    private static float charge(float t, float contact) {
        return t < contact ? (float) Mth.smoothstep(Mth.clamp(t / (contact * 0.8F), 0, 1)) : Mth.clamp(1 - (t - contact) / 0.5F, 0, 1);
    }

    /** The shadow of the falling arm on the roof: where not to stand. */
    private void shadow(ColossusEntity e, ColossusState s, float t, float partial, Vec3 at, PoseStack stack, MultiBufferSource buffers) {
        CarriagePose car = s.carriage < 0 ? null : e.carriage(s.carriage, partial);
        if (car == null) {
            return;
        }
        float f = Mth.clamp((t - 0.25F) / (Act.SLAM.contact - 0.25F), 0, 1);
        float r = (float) ColossusTuning.GET.slam().radius() * (1.5F - 0.5F * f);
        int alpha = (int) (235 * f);
        VertexConsumer out = buffers.getBuffer(SHADOW);
        double x = s.grip.x * 0.4;
        for (int i = 0; i < 4; i++) {
            // Against the clock, seen from above. The roof is a little over 3 blocks wide.
            double dx = i == 0 || i == 3 ? r : -r;
            double dz = i < 2 ? r : -r;
            double lx = Mth.clamp(x + dx, -1.95, 1.95);
            Vec3 v = car.toWorld(lx, 4.62, s.grip.z + dz).subtract(at);
            out.addVertex(stack.last(), (float) v.x, (float) v.y, (float) v.z).setColor(0, 0, 0, alpha)
                .setUv((float) (0.5 + (lx - x) / r / 2), (float) (0.5 + dz / r / 2)).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(stack.last(), 0, 1, 0);
        }
    }

    /** The severed arm rides on for a few seconds, then loses its hold. */
    private void claw(ColossusEntity e, ColossusState s, ColossusBody body, Vec3 at, float yaw, float time, float partial, Pose pose, BossMesh mesh,
                      PoseStack stack, MultiBufferSource buffers) {
        if (s.act == Act.GRIP && s.actTicks > Act.GRIP.contactTick()) {
            CarriagePose car = e.carriage(s.carriage, partial);
            if (car != null) {
                clawOf = e.getId();
                severedAt = -1;
                clawFrame = carriage(car).invert().mul(BossMesh.stand(new Matrix4f(), at, yaw));
                if (claw == null) {
                    claw = new Pose(S);
                }
                claw.copy(pose);
            }
            return;
        }
        if (s.mode != ColossusState.Mode.SEVERED || clawOf != e.getId()) {
            return;
        }
        if (severedAt < 0) {
            severedAt = time;
        }
        float since = time - severedAt;
        float fall = since - ColossusTuning.GET.clawSeconds();
        CarriagePose car = e.carriage(s.carriage, partial);
        if (car == null || fall > 1.6F) {
            return;
        }
        fall = Math.max(0, fall);
        float twitch = (float) (Math.sin(time * 34) * Math.exp(-since * 1.1) * 0.8);
        Matrix4f frame = new Matrix4f(stack.last().pose()).translate((float) -at.x, (float) -at.y, (float) -at.z).mul(carriage(car))
            .translate(0, -4.9F * fall * fall, -2.2F * fall - 1.5F * fall * fall).rotateX(-0.9F * fall).rotateZ((float) Math.toRadians(twitch)).mul(clawFrame);
        Vec3 there = car.toWorld(s.grip.add(0, 1, 0));
        int light = LevelRenderer.getLightColor(e.level(), BlockPos.containing(there));
        light = LightTexture.pack(Math.max(LEAST_LIGHT, LightTexture.block(light)), LightTexture.sky(light));
        boolean[] hide = NOT_CLAW.clone();
        hide[(s.burst(WeakPoint.FOREARM) ? WeakPoint.FOREARM.bone : WeakPoint.FOREARM.husk)] = true;
        mesh.body(frame, claw, hide, null, buffers.getBuffer(RenderType.entityCutout(BODY)), light, OverlayTexture.NO_OVERLAY, 0);
        float dying = Math.max(0, 1 - since / 4.5F);
        mesh.glow(hide, buffers.getBuffer(GLOW), 0, (bone, heart) -> dying * (0.45F + 0.55F * beat(time * 2.6F)));
    }

    private static Matrix4f carriage(CarriagePose p) {
        return new Matrix4f().translate((float) p.x, (float) p.y, (float) p.z).rotateY((float) Math.toRadians(-p.yaw)).rotateX((float) Math.toRadians(-p.climb));
    }
}
