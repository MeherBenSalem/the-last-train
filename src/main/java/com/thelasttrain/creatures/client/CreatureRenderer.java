package com.thelasttrain.creatures.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.thelasttrain.creatures.Crawler;
import com.thelasttrain.creatures.Creature;
import com.thelasttrain.creatures.Stalker;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;
import software.bernie.geckolib.util.Color;

/** Draws the infected family: standing, flat against the train, diving through a window or tumbling off, and fading when dead. */
final class CreatureRenderer<T extends Creature> extends GeoEntityRenderer<T> {
    CreatureRenderer(EntityRendererProvider.Context context, float shadow, float headTurn) {
        super(context, new CreatureModel<>(headTurn));
        shadowRadius = shadow;
        addRenderLayer(new Glow<>(this));
    }

    @Override
    public void render(T c, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        if (solidity(c, partial) < 0.02F && glow(c, partial) < 0.02F) {
            return;
        }
        shadowStrength = 0.9F * solidity(c, partial) * (1 - c.cling(partial));
        super.render(c, yaw, partial, pose, buffers, light);
    }

    /** 1 solid, 0 gone. */
    private static float solidity(Creature c, float partial) {
        float s = 1 - c.decay(partial);
        return c instanceof Stalker st ? s * (1 - Mth.square(st.veil(partial))) : s;
    }

    /** The infection's light goes out with the creature. The Stalker's eyes are the last thing to disappear. */
    private static float glow(Creature c, float partial) {
        float g = c.deathTime > 0 ? Mth.clamp(1 - (c.deathTime + partial) / 34F, 0.12F, 1) * (1 - c.decay(partial)) : 1;
        return c instanceof Stalker st ? g * (1 - Mth.square(Mth.square(Mth.square(st.veil(partial))))) : g;
    }

    /** No two alike: a little taller or shorter, a little darker or paler. */
    private static float vary(Creature c, int salt) {
        return (c.seed() * 31 + salt * 7919 & 255) / 255F;
    }

    @Override
    public void preRender(PoseStack pose, T c, BakedGeoModel model, @Nullable MultiBufferSource buffers, @Nullable VertexConsumer buffer, boolean reRender,
                          float partial, int light, int overlay, int color) {
        super.preRender(pose, c, model, buffers, buffer, reRender, partial, light, overlay, color);
        if (!reRender) {
            float size = c instanceof Stalker ? 1 : 0.94F + 0.12F * vary(c, 1);
            pose.scale(size * (0.97F + 0.06F * vary(c, 2)), size, size);
        }
    }

    @Override
    protected void applyRotations(T c, PoseStack pose, float age, float yaw, float partial, float scale) {
        super.applyRotations(c, pose, age, yaw, partial, scale);
        float cling = c.cling(partial);
        float dive = c.dive(partial);
        float spin = c.spin(partial);
        float middle = c.getBbHeight() / 2;
        if (cling > 0) {
            float lean = c.lean(partial);
            if (c instanceof Crawler) {
                // Belly to the wall and head up, or in whatever direction it climbs.
                pose.translate(0, middle * cling, -(c.getBbWidth() / 2 + 0.03F) * cling);
                pose.mulPose(Axis.ZP.rotationDegrees(-lean * cling));
                pose.mulPose(Axis.XP.rotationDegrees(90 * cling));
            } else {
                pose.translate(0, middle, 0);
                pose.mulPose(Axis.ZP.rotationDegrees(-Mth.clamp(lean, -38, 38) * cling));
                pose.translate(0, -middle, 0);
            }
        }
        if (dive > 0 && !(c instanceof Crawler)) {
            pose.translate(0, middle, 0);
            pose.mulPose(Axis.XP.rotationDegrees(-72 * Mth.sin(dive * Mth.HALF_PI)));
            pose.translate(0, -middle, 0);
        }
        if (spin != 0) {
            float side = vary(c, 3) - 0.5F;
            pose.translate(0, middle, 0);
            pose.mulPose(Axis.XP.rotationDegrees(-spin));
            pose.mulPose(Axis.ZP.rotationDegrees(spin * side * (c.isAlive() ? 0 : 0.5F)));
            pose.translate(0, -middle, 0);
        }
    }

    @Override
    protected float getDeathMaxRotation(T c) {
        return 0; // the animation lays it down
    }

    /** Red only at the moment of a hit, never on a corpse. */
    @Override
    public int getPackedOverlay(T c, float u, float partial) {
        return OverlayTexture.pack(OverlayTexture.u(u), c.isAlive() && c.hurtTime > 6);
    }

    @Override
    public Color getRenderColor(T c, float partial, int light) {
        float shade = c instanceof Stalker ? 1 : 0.84F + 0.16F * vary(c, 4);
        float warm = c instanceof Stalker ? 0 : (vary(c, 5) - 0.5F) * 0.08F;
        return Color.ofRGBA(Math.min(1, shade + warm), shade, Math.min(1, shade - warm), solidity(c, partial));
    }

    @Override
    public RenderType getRenderType(T c, ResourceLocation texture, @Nullable MultiBufferSource buffers, float partial) {
        return solidity(c, partial) < 0.995F ? RenderType.entityTranslucent(texture) : RenderType.entityCutoutNoCull(texture);
    }

    /**
     * Draws the glow mask at full brightness over the finished body. GeckoLib's own glowing layer is not used: it cuts every masked pixel
     * out of the base texture, which turns the soft edge of a glow into a hole.
     */
    private static final class Glow<T extends Creature> extends GeoRenderLayer<T> {
        Glow(CreatureRenderer<T> renderer) {
            super(renderer);
        }

        @Override
        public void render(PoseStack pose, T c, BakedGeoModel model, @Nullable RenderType type, MultiBufferSource buffers, @Nullable VertexConsumer buffer,
                           float partial, int light, int overlay) {
            float g = glow(c, partial);
            if (g < 0.02F || c.isInvisible()) {
                return;
            }
            // A slow, uneven pulse, each creature at its own pace.
            float t = (c.tickCount + partial) * (0.05F + 0.03F * vary(c, 6)) + vary(c, 7) * 6;
            float pulse = 0.86F + 0.14F * Mth.sin(t) * Mth.cos(t * 0.37F);
            ResourceLocation base = getRenderer().getTextureLocation(c);
            RenderType glowing = RenderType.entityTranslucentEmissive(base.withPath(p -> p.replace("_frost.png", ".png").replace(".png", "_glowmask.png")), false);
            getRenderer().reRender(model, pose, buffers, c, glowing, buffers.getBuffer(glowing), partial, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                Color.ofRGBA(1, 1, 1, g * pulse).argbInt());
        }
    }
}
