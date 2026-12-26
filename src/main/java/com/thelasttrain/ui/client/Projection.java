package com.thelasttrain.ui.client;

import com.thelasttrain.LastTrain;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** Turns world positions into screen positions, using the matrices of the frame being drawn. */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
public final class Projection {
    /**
     * @param x and {@code y}: 0 to 1 from the top left; outside that range the point is off screen
     * @param front false when the point is behind the camera; x and y then point towards the side to turn to
     */
    public record Point(float x, float y, boolean front) {
        public boolean visible(float margin) {
            return front && x > margin && x < 1 - margin && y > margin && y < 1 - margin;
        }
    }

    private static final Matrix4f MATRIX = new Matrix4f();
    private static Vec3 camera = Vec3.ZERO;

    private Projection() {}

    @SubscribeEvent
    static void capture(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            MATRIX.set(event.getProjectionMatrix()).mul(event.getModelViewMatrix());
            camera = event.getCamera().getPosition();
        }
    }

    public static Vec3 camera() {
        return camera;
    }

    public static Point of(Vec3 world) {
        Vector4f v = MATRIX.transform(new Vector4f((float) (world.x - camera.x), (float) (world.y - camera.y), (float) (world.z - camera.z), 1));
        float w = Math.max(Math.abs(v.w), 1.0E-3F);
        return new Point(v.x / w * 0.5F + 0.5F, 0.5F - v.y / w * 0.5F, v.w > 0.02F);
    }
}
