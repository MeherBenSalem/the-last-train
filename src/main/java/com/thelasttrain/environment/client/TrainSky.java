package com.thelasttrain.environment.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.thelasttrain.LastTrain;
import com.thelasttrain.environment.Look.Key;
import com.thelasttrain.rendering.fx.client.FxPipeline;
import com.thelasttrain.rendering.fx.client.Shaders;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The overworld's sky, clouds, weather and light while an adventure runs; plain vanilla otherwise. */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
public final class TrainSky extends DimensionSpecialEffects.OverworldEffects {
    @SubscribeEvent
    static void register(RegisterDimensionSpecialEffectsEvent event) {
        event.register(BuiltinDimensionTypes.OVERWORLD_EFFECTS, new TrainSky());
    }

    @Override
    public boolean renderSky(ClientLevel level, int ticks, float partial, Matrix4f view, Camera camera, Matrix4f projection, boolean foggy, Runnable setupFog) {
        if (!ClientEnvironment.active() || !Shaders.own()) {
            return false;
        }
        setupFog.run();
        ShaderInstance s = Shaders.get("fx_sky");
        s.safeGetUniform("InvMat").set(new Matrix4f(projection).mul(view).invert());
        ClientEnvironment.skyUniforms(s);
        RenderSystem.setShaderTexture(3, LastTrain.id("textures/fx/noise.png"));
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableBlend();
        FxPipeline.fullScreen(s);
        Lightning.drawSky(camera);
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        return true;
    }

    @Override
    public boolean renderClouds(ClientLevel level, int ticks, float partial, com.mojang.blaze3d.vertex.PoseStack pose, double x, double y, double z,
        Matrix4f view, Matrix4f projection) {
        return ClientEnvironment.active() && Shaders.own();
    }

    @Override
    public boolean renderSnowAndRain(ClientLevel level, int ticks, float partial, LightTexture light, double x, double y, double z) {
        return ClientEnvironment.active();
    }

    @Override
    public boolean tickRain(ClientLevel level, int ticks, Camera camera) {
        return ClientEnvironment.active();
    }

    @Override
    public void adjustLightmapColors(ClientLevel level, float partial, float skyDarken, float flicker, float skyLight, int block, int sky, Vector3f colours) {
        if (ClientEnvironment.active()) {
            ClientEnvironment.light(LightTexture.getBrightness(level.dimensionType(), block) * flicker, LightTexture.getBrightness(level.dimensionType(), sky), colours);
        }
    }

    @Override
    public float[] getSunriseColor(float time, float partial) {
        return ClientEnvironment.active() && ClientEnvironment.get(Key.SUN) < 0.2F ? null : super.getSunriseColor(time, partial);
    }
}
