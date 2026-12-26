package com.thelasttrain.rendering.train.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.thelasttrain.LastTrain;
import com.thelasttrain.train.CarriageEntity;
import com.thelasttrain.train.TrainModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.joml.Matrix4f;

/** Hands a carriage to {@link TrainRenderer} at the moment the game, or a shader pack's shadow pass, draws its entity. */
public final class CarriageRenderer extends EntityRenderer<CarriageEntity> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(LastTrain.MOD_ID, "textures/train/locomotive.png");

    public CarriageRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public ResourceLocation getTextureLocation(CarriageEntity e) {
        return TEXTURE;
    }

    @Override
    public boolean shouldRender(CarriageEntity e, Frustum frustum, double x, double y, double z) {
        return TrainRenderer.visible(e.index(), frustum);
    }

    @Override
    public void render(CarriageEntity e, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        Matrix4f view = null;
        if (ShaderPack.shadowPass()) {
            // The stack holds the sun's view and the entity's place; models are placed relative to the camera by themselves.
            Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            view = new Matrix4f(stack.last().pose()).translate((float) (eye.x - Mth.lerp(partial, e.xOld, e.getX())),
                (float) (eye.y - Mth.lerp(partial, e.yOld, e.getY())), (float) (eye.z - Mth.lerp(partial, e.zOld, e.getZ())));
        }
        TrainRenderer.solid(e.index(), buffers, view);
    }

    @EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
    static final class Registration {
        @SubscribeEvent
        static void renderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(TrainModule.CARRIAGE.get(), CarriageRenderer::new);
        }
    }
}
