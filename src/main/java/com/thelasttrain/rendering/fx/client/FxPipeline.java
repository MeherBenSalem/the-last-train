package com.thelasttrain.rendering.fx.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.thelasttrain.LastTrain;
import com.thelasttrain.environment.client.ClientEnvironment;
import com.thelasttrain.environment.client.Lightning;
import com.thelasttrain.environment.client.Precipitation;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Runs all client effects in order: collect, opaque debris, light and mist over the solid scene, then everything translucent. */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
public final class FxPipeline {
    private static final FxBatch BATCH = new FxBatch();
    private static final FxBatch RAIN = new FxBatch();
    private static final FxBatch WARP = new FxBatch();
    private static final List<Effect> EFFECTS = new ArrayList<>();
    private static final List<Effect> STARTED = new ArrayList<>();
    private static final List<BiConsumer<FxBatch, FxFrame>> COLLECTORS = new ArrayList<>();
    private static ClientLevel level;
    private static net.minecraft.world.phys.Vec3 lastCamera = net.minecraft.world.phys.Vec3.ZERO;

    private FxPipeline() {}

    /** Other modules may add lights and geometry every frame, for example lamps that belong to a model. */
    public static void onCollect(BiConsumer<FxBatch, FxFrame> collector) {
        COLLECTORS.add(collector);
    }

    public static void start(Effect e) {
        STARTED.add(e);
    }

    static int warps() {
        return WARP.size();
    }

    static int effects() {
        return EFFECTS.size();
    }

    /** Ends every running effect at once, for chapter restarts and retakes. */
    public static void reset() {
        EFFECTS.clear();
        STARTED.clear();
        Particles.clear();
        Pieces.clear();
        CameraShake.clear();
        ScreenFlash.clear();
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != level) {
            level = mc.level;
            reset();
        }
        if (level == null || mc.isPaused()) {
            return;
        }
        ClientEnvironment.tick(level);
        TrainFx.tick(level);
        Scenery.tick(level);
        EFFECTS.addAll(STARTED);
        STARTED.clear();
        EFFECTS.removeIf(e -> !e.tick());
        Precipitation.tick(level);
        Pieces.tick(level);
        Particles.tick(level);
        CameraShake.tick();
        ScreenFlash.tick();
        net.minecraft.world.phys.Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        net.minecraft.world.phys.Vec3 moved = camera.subtract(lastCamera);
        FxFrame.NOW.velocity = moved.lengthSqr() > 9 ? net.minecraft.world.phys.Vec3.ZERO : moved;
        lastCamera = camera;
    }

    @SubscribeEvent
    static void leave(ClientPlayerNetworkEvent.LoggingOut event) {
        reset();
        ClientEnvironment.reset();
    }

    @SubscribeEvent
    static void stage(RenderLevelStageEvent event) {
        RenderLevelStageEvent.Stage stage = event.getStage();
        // A new level can be drawn before its first tick, when everything here still belongs to the old one or to none.
        if (Gallery.off || level == null || level != Minecraft.getInstance().level) {
            return;
        }
        long start = System.nanoTime();
        if (stage == RenderLevelStageEvent.Stage.AFTER_SKY) {
            collect(event);
        } else if (stage == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            Pieces.draw(event.getProjectionMatrix());
        } else if (stage == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            overSolid();
        } else if (stage == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            translucent();
            Gallery.quads = BATCH.size() + RAIN.size();
        } else if (stage == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            grade();
        }
        Gallery.ownTime += System.nanoTime() - start;
    }

    private static void collect(RenderLevelStageEvent event) {
        FxFrame f = FxFrame.NOW;
        f.begin(event.getCamera(), event.getPartialTick().getGameTimeDeltaPartialTick(true), event.getModelViewMatrix(), event.getProjectionMatrix());
        BATCH.reset();
        RAIN.reset();
        WARP.reset();
        SceneLights.begin();
        for (Effect e : EFFECTS) {
            e.collect(BATCH, f);
        }
        TrainFx.collect(BATCH, f);
        Scenery.collect(BATCH, f);
        Lightning.collect(BATCH, f);
        for (BiConsumer<FxBatch, FxFrame> c : COLLECTORS) {
            c.accept(BATCH, f);
        }
        Particles.collect(BATCH);
        Precipitation.collect(RAIN, f);
        SceneLights.choose();
    }

    /** Refraction of what is behind: heat above fires, or a ring for shockwaves. Position in world space. */
    static void warp(double x, double y, double z, float radius, float strength, boolean ring) {
        float s = strength * Quality.warp();
        if (s <= 0.01F || !Shaders.own()) {
            return;
        }
        FxFrame f = FxFrame.NOW;
        float px = (float) (x - f.x);
        float py = (float) (y - f.y);
        float pz = (float) (z - f.z);
        if (px * px + py * py + pz * pz > 110 * 110) {
            return;
        }
        float rx = f.right.x * radius;
        float ry = f.right.y * radius;
        float rz = f.right.z * radius;
        float ux = f.up.x * radius;
        float uy = f.up.y * radius;
        float uz = f.up.z * radius;
        int c = (int) (Math.min(s, 1) * 255) << 24 | 0xFFFFFF;
        WARP.quad(px - rx - ux, py - ry - uy, pz - rz - uz, px + rx - ux, py + ry - uy, pz + rz - uz, px + rx + ux, py + ry + uy, pz + rz + uz,
            px - rx + ux, py - ry + uy, pz - rz + uz, 0, 0, 1, 1, c, c, 0, ring ? 1 : 0, 0);
    }

    // ------------------------------------------------------------------ passes

    private static void overSolid() {
        boolean lights = SceneLights.any();
        float mist = Quality.volumes() ? ClientEnvironment.mistDensity() : 0;
        if (!Shaders.own()) {
            return;
        }
        // Entities are still waiting in the shared buffer; they must be in the picture before it is copied.
        Minecraft.getInstance().renderBuffers().bufferSource().endBatch();
        SceneCopy.take(true, true);
        FxFrame f = FxFrame.NOW;
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        if (lights) {
            ShaderInstance s = Shaders.get("fx_light");
            s.safeGetUniform("InvMat").set(f.inverse);
            s.safeGetUniform("Wet").set(ClientEnvironment.wetness());
            RenderSystem.setShaderTexture(0, SceneCopy.colour());
            RenderSystem.setShaderTexture(1, SceneCopy.depth());
            RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);
            BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
            SceneLights.write(b);
            draw(b, s);
        }
        if (mist > 0.004F) {
            ShaderInstance s = Shaders.get("fx_air");
            s.safeGetUniform("InvMat").set(f.inverse);
            car(s, f);
            ClientEnvironment.mistUniforms(s, f, mist);
            RenderSystem.setShaderTexture(1, SceneCopy.depth());
            RenderSystem.setShaderTexture(3, Sprites.NOISE);
            RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            fullScreen(s);
        }
        restore();
    }

    private static void car(ShaderInstance s, FxFrame f) {
        s.safeGetUniform("InCar").set(f.inside >= 0 ? 1F : 0F);
        s.safeGetUniform("CarMat").set(f.toCarriage);
    }

    private static void translucent() {
        FxFrame f = FxFrame.NOW;
        Minecraft mc = Minecraft.getInstance();
        boolean own = Shaders.own();
        mc.gameRenderer.lightTexture().turnOnLightLayer();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.setShaderTexture(0, Sprites.ATLAS);
        if (own) {
            ShaderInstance s = Shaders.get("fx_particle");
            RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            for (FxBatch batch : new FxBatch[] {RAIN, BATCH}) {
                if (batch.size() > 0) {
                    s.safeGetUniform("InvMat").set(f.inverse);
                    s.safeGetUniform("Soft").set(Quality.volumes() ? 1F : 0F);
                    car(s, f);
                    RenderSystem.setShaderTexture(1, SceneCopy.depth());
                    BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
                    batch.write(b);
                    draw(b, s);
                }
            }
            if (WARP.size() > 0 && !mc.options.graphicsMode().get().equals(net.minecraft.client.GraphicsStatus.FABULOUS)) {
                warpPass(f);
            }
        } else {
            for (FxBatch batch : new FxBatch[] {RAIN, BATCH}) {
                for (int pass = 0; pass < 2; pass++) {
                    RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA,
                        pass == 0 ? GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA : GlStateManager.DestFactor.ONE);
                    BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
                    batch.writePlain(b, pass == 1);
                    MeshData mesh = b.build();
                    if (mesh != null) {
                        RenderSystem.setShader(GameRenderer::getParticleShader);
                        BufferUploader.drawWithShader(mesh);
                    }
                }
            }
        }
        mc.gameRenderer.lightTexture().turnOffLightLayer();
        restore();
    }

    /** Colour grading of the zone, before hand and interface are drawn. */
    private static void grade() {
        if (!Shaders.own() || !ClientEnvironment.active() || !com.thelasttrain.configuration.ClientSettings.screenEffects()) {
            return;
        }
        SceneCopy.take(true, false);
        ShaderInstance s = Shaders.get("fx_grade");
        ClientEnvironment.gradeUniforms(s);
        s.safeGetUniform("Time").set((float) (level.getGameTime() % 97));
        RenderSystem.setShaderTexture(0, SceneCopy.colour());
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableBlend();
        fullScreen(s);
        restore();
    }

    private static void warpPass(FxFrame f) {
        SceneCopy.take(true, false);
        ShaderInstance s = Shaders.get("fx_warp");
        s.safeGetUniform("InvMat").set(f.inverse);
        s.safeGetUniform("Time").set((level.getGameTime() % 24000 + f.partial) * 0.02F);
        RenderSystem.setShaderTexture(0, SceneCopy.colour());
        RenderSystem.setShaderTexture(1, SceneCopy.depth());
        RenderSystem.setShaderTexture(3, Sprites.NOISE);
        RenderSystem.disableDepthTest();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
        WARP.write(b);
        draw(b, s);
    }

    public static void draw(BufferBuilder b, ShaderInstance s) {
        MeshData mesh = b.build();
        if (mesh != null) {
            RenderSystem.setShader(() -> s);
            BufferUploader.drawWithShader(mesh);
        }
    }

    /** Covers the screen; the shader works out what to draw from the pixel position. */
    public static void fullScreen(ShaderInstance s) {
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        b.addVertex(-1, -1, 0);
        b.addVertex(1, -1, 0);
        b.addVertex(1, 1, 0);
        b.addVertex(-1, 1, 0);
        draw(b, s);
    }

    private static void restore() {
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }
}
