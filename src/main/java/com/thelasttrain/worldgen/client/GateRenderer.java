package com.thelasttrain.worldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.thelasttrain.LastTrain;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.worldgen.BlockerDef;
import com.thelasttrain.worldgen.GateBlockEntity;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

/** Draws a gate from its models along the track's own direction. The movement runs on the client from the time the server gave. */
public final class GateRenderer implements BlockEntityRenderer<GateBlockEntity> {
    /** Models are stored at 1/8 of their size with the track centre at x = z = 8/16; see tools/modelkit/map/gates.py. */
    private static final float SCALE = 8;
    private static final Map<String, ModelResourceLocation> MODELS = new HashMap<>();

    private final ModelBlockRenderer renderer;

    GateRenderer(BlockEntityRendererProvider.Context context) {
        renderer = context.getBlockRenderDispatcher().getModelRenderer();
    }

    @Override
    public void render(GateBlockEntity gate, float partial, PoseStack stack, MultiBufferSource buffers, int ignoredLight, int overlay) {
        BlockerDef d = BlockerDef.all().get(gate.anchor());
        if (d == null || gate.getLevel() == null) {
            return;
        }
        Anchors.Anchor a = Anchors.get(d.anchor());
        BlockPos at = gate.getBlockPos();
        float u = d.openness(gate.closed(), gate.since(), gate.getLevel().getGameTime() + (double) partial);
        // Light at the opening, from the brighter side, so that a closed gate is not lit from inside the wall.
        Vec3 forward = Vec3.directionFromRotation(0, a.yaw());
        int light = brighter(LevelRenderer.getLightColor(gate.getLevel(), BlockPos.containing(a.pos().add(forward.scale(2.5)).add(0, 2, 0))),
            LevelRenderer.getLightColor(gate.getLevel(), BlockPos.containing(a.pos().add(forward.scale(-2.5)).add(0, 2, 0))));
        stack.pushPose();
        stack.translate(a.pos().x - at.getX(), a.pos().y - at.getY(), a.pos().z - at.getZ());
        stack.mulPose(Axis.YP.rotationDegrees(-a.yaw()));
        for (BlockerDef.Part p : d.parts()) {
            if (p.when() != null && p.when().equals("open") != (u >= d.passableAt() && !gate.closed())) {
                continue;
            }
            float w = d.eased(gate.closed(), Mth.clamp((u - p.from()) / (p.to() - p.from()), 0, 1));
            Vec3 move = p.closed().lerp(p.open(), w);
            Vec3 turn = p.closedTurn().lerp(p.openTurn(), w);
            BakedModel model = Minecraft.getInstance().getModelManager().getModel(MODELS.get(p.model()));
            for (int i = 0; i < p.repeat(); i++) {
                Vec3 v = move.add(p.step().scale(i));
                if (v.y > p.hideAbove()) {
                    break;
                }
                stack.pushPose();
                stack.translate(v.x, v.y, v.z);
                stack.mulPose(Axis.YP.rotationDegrees((float) turn.y));
                stack.mulPose(Axis.ZP.rotationDegrees((float) turn.z));
                stack.mulPose(Axis.XP.rotationDegrees((float) turn.x));
                stack.scale(SCALE, SCALE, SCALE);
                stack.translate(-0.5, 0, -0.5);
                renderer.renderModel(stack.last(), buffers.getBuffer(Sheets.cutoutBlockSheet()), null, model, 1, 1, 1, light, OverlayTexture.NO_OVERLAY,
                    ModelData.EMPTY, RenderType.cutout());
                stack.popPose();
            }
        }
        stack.popPose();
    }

    private static int brighter(int a, int b) {
        return LightTexture.pack(Math.max(LightTexture.block(a), LightTexture.block(b)), Math.max(LightTexture.sky(a), LightTexture.sky(b)));
    }

    @Override
    public AABB getRenderBoundingBox(GateBlockEntity gate) {
        return new AABB(gate.getBlockPos()).inflate(13, 18, 13);
    }

    @Override
    public boolean shouldRenderOffScreen(GateBlockEntity gate) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 256;
    }

    @EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
    static final class Registration {
        @SubscribeEvent
        static void models(ModelEvent.RegisterAdditional event) {
            for (BlockerDef d : BlockerDef.all().values()) {
                for (BlockerDef.Part p : d.parts()) {
                    event.register(MODELS.computeIfAbsent(p.model(), m -> ModelResourceLocation.standalone(LastTrain.id("block/gate/" + m))));
                }
            }
        }

        @SubscribeEvent
        static void renderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerBlockEntityRenderer(GateBlockEntity.TYPE.get(), GateRenderer::new);
        }
    }
}
