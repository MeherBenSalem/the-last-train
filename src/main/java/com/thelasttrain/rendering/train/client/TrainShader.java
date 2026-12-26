package com.thelasttrain.rendering.train.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.mojang.logging.LogUtils;
import com.thelasttrain.LastTrain;
import java.io.IOException;
import java.nio.FloatBuffer;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL20;
import org.lwjgl.system.MemoryUtil;

/** The train's own shader: moves up to 160 bones on the graphics card and lights each vertex from the baked samples. */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
final class TrainShader {
    static final int BONES = 160;
    /** Same contents as vanilla's entity format, but a separate object, so that shader mods do not extend it. */
    static final VertexFormat FORMAT = VertexFormat.builder().add("Position", VertexFormatElement.POSITION).add("Color", VertexFormatElement.COLOR)
        .add("UV0", VertexFormatElement.UV0).add("UV1", VertexFormatElement.UV1).add("UV2", VertexFormatElement.UV2)
        .add("Normal", VertexFormatElement.NORMAL).padding(1).build();
    static final FloatBuffer ROWS = MemoryUtil.memAllocFloat(BONES * 12);
    static final FloatBuffer SHINE = MemoryUtil.memAllocFloat(BONES);

    private static ShaderInstance shader;
    private static int bonesAt;
    private static int shineAt;
    private static int roofAt;

    private TrainShader() {}

    /** Without this shader the train is drawn with the game's own entity shaders, as under a shader pack. */
    @SubscribeEvent
    static void register(RegisterShadersEvent event) {
        ResourceProvider game = event.getResourceProvider();
        // The sources lie with the train's models.
        ResourceProvider ours = id -> id.getNamespace().equals(LastTrain.MOD_ID) && id.getPath().startsWith("shaders/core/train.") ? own(id) : game.getResource(id);
        try {
            event.registerShader(new ShaderInstance(ours, ResourceLocation.fromNamespaceAndPath(LastTrain.MOD_ID, "train"), FORMAT), s -> {
                shader = s;
                bonesAt = GL20.glGetUniformLocation(s.getId(), "Bones");
                shineAt = GL20.glGetUniformLocation(s.getId(), "Shine");
                roofAt = GL20.glGetUniformLocation(s.getId(), "RoofLight");
            });
        } catch (IOException | RuntimeException e) {
            shader = null;
            LogUtils.getLogger().error("The train's shader does not load; using the game's own shaders", e);
        }
    }

    private static Optional<Resource> own(ResourceLocation id) {
        String path = "/lasttrain/traingeo/shader/" + id.getPath().substring("shaders/core/".length());
        return TrainShader.class.getResource(path) == null ? Optional.empty()
            : Optional.of(new Resource(Minecraft.getInstance().getVanillaPackResources(), () -> TrainShader.class.getResourceAsStream(path)));
    }

    static ShaderInstance get() {
        return shader;
    }

    /** Writes a rest-to-camera matrix, or nothing visible when {@code m} is null. */
    static void bone(int i, Matrix4f m, float shine) {
        int at = i * 12;
        if (m == null) {
            for (int k = 0; k < 12; k++) {
                ROWS.put(at + k, 0);
            }
        } else {
            ROWS.put(at, m.m00()).put(at + 1, m.m10()).put(at + 2, m.m20()).put(at + 3, m.m30());
            ROWS.put(at + 4, m.m01()).put(at + 5, m.m11()).put(at + 6, m.m21()).put(at + 7, m.m31());
            ROWS.put(at + 8, m.m02()).put(at + 9, m.m12()).put(at + 10, m.m22()).put(at + 11, m.m32());
        }
        SHINE.put(i, shine);
    }

    /** Makes the shader current with the first {@code bones} bones. Set the other uniforms before; draw buffers after; then {@link #end}. */
    static void begin(TrainMesh mesh, int bones, boolean translucent) {
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        if (translucent) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.depthMask(false);
        } else {
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
        }
        Minecraft mc = Minecraft.getInstance();
        mc.gameRenderer.lightTexture().turnOnLightLayer();
        RenderSystem.setShaderTexture(0, TrainTextures.base(mesh));
        RenderSystem.setShaderTexture(1, TrainTextures.glow(mesh));
        shader.safeGetUniform("Cutoff").set(translucent ? 0.01F : 0.1F);
        shader.setDefaultUniforms(VertexFormat.Mode.QUADS, RenderSystem.getModelViewMatrix(), RenderSystem.getProjectionMatrix(), mc.getWindow());
        shader.apply();
        GL20.glUniform4fv(bonesAt, ROWS.position(0).limit(bones * 12));
        GL20.glUniform1fv(shineAt, SHINE.position(0).limit(bones));
        ROWS.clear();
        SHINE.clear();
    }

    /** Between begin and end: moves everything on the first bone, says which stretch of it lies in the train's shadow, and how much snow lies on it. */
    static void place(Matrix4f m, float shadeFrom, float shadeTo, float snow) {
        bone(0, m, 0);
        GL20.glUniform4fv(bonesAt, ROWS.position(0).limit(12));
        ROWS.clear();
        GL20.glUniform4f(roofAt, shadeFrom, shadeTo, snow, 0);
    }

    static void end(boolean translucent) {
        com.mojang.blaze3d.vertex.VertexBuffer.unbind();
        shader.clear();
        if (translucent) {
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
        }
        Minecraft.getInstance().gameRenderer.lightTexture().turnOffLightLayer();
    }
}
