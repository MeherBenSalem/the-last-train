package com.thelasttrain.worldgen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.thelasttrain.LastTrain;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.railway.RailRoute;
import java.util.Locale;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Shows the map's anchors in the world: /ltanchors [part of a name] switches it. Points are a cross with an arrow along the anchor's
 * direction, volumes follow the track's curve. Orange volumes allow scripted destruction.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
public final class AnchorOverlay {
    private static final double RANGE = 160;
    private static boolean on;
    private static String filter = "";

    private AnchorOverlay() {}

    /** For test runs and tools. An empty filter shows everything. */
    public static void show(boolean visible, String part) {
        on = visible;
        filter = part.toLowerCase(Locale.ROOT);
    }

    @SubscribeEvent
    static void commands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("ltanchors").requires(s -> s.hasPermission(2)).executes(c -> {
            show(!on, "");
            return report(c.getSource()::sendSystemMessage);
        }).then(Commands.argument("filter", StringArgumentType.greedyString()).executes(c -> {
            show(true, StringArgumentType.getString(c, "filter"));
            return report(c.getSource()::sendSystemMessage);
        })));
    }

    private static int report(java.util.function.Consumer<Component> out) {
        int n = (int) Anchors.all().stream().filter(a -> a.name().contains(filter)).count();
        out.accept(on ? Component.translatable("command.lasttrain.map.anchors_on", n, (int) RANGE) : Component.translatable("command.lasttrain.map.anchors_off"));
        return 1;
    }

    @SubscribeEvent
    static void render(RenderLevelStageEvent event) {
        if (!on || event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) {
            return;
        }
        Camera camera = event.getCamera();
        Vec3 eye = camera.getPosition();
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        PoseStack stack = event.getPoseStack();
        stack.pushPose();
        stack.translate(-eye.x, -eye.y, -eye.z);
        for (Anchors.Anchor a : Anchors.all()) {
            if (a.name().contains(filter) && a.pos().distanceToSqr(eye) < RANGE * RANGE) {
                draw(a, stack, buffers);
            }
        }
        stack.popPose();
        for (Anchors.Anchor a : Anchors.all()) {
            double d = a.pos().distanceTo(eye);
            if (a.name().contains(filter) && d < RANGE) {
                label(a, d, camera, stack, buffers);
            }
        }
        buffers.endBatch();
    }

    private static void draw(Anchors.Anchor a, PoseStack stack, MultiBufferSource buffers) {
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        Vec3 p = a.pos();
        LevelRenderer.renderLineBox(stack, lines, new AABB(p, p).inflate(0.15), 1, 1, 1, 1);
        Vec3 f = Vec3.directionFromRotation(0, a.yaw());
        Vec3 up = new Vec3(0, 0.05, 0);
        Vec3 tip = p.add(f.scale(1.5)).add(up);
        line(stack, lines, p.add(up), tip, 1, 1, 1);
        line(stack, lines, tip, p.add(f.scale(1.1)).add(-f.z * 0.25, 0.05, f.x * 0.25), 1, 1, 1);
        line(stack, lines, tip, p.add(f.scale(1.1)).add(f.z * 0.25, 0.05, -f.x * 0.25), 1, 1, 1);
        if (a.track() == null) {
            return;
        }
        float r = a.journalZone() ? 1 : 0.35F;
        float g = a.journalZone() ? 0.55F : 0.85F;
        float b = a.journalZone() ? 0.2F : 1;
        AABB t = a.track();
        RailRoute route = RailRoute.get("main");
        int steps = Mth.clamp((int) Math.ceil(t.getXsize() / 4), 1, 200);
        Vec3[] before = null;
        for (int i = 0; i <= steps; i++) {
            double s = t.minX + t.getXsize() * i / steps;
            Vec3[] ring = {route.pointAt(s, t.minY, t.minZ), route.pointAt(s, t.maxY, t.minZ), route.pointAt(s, t.maxY, t.maxZ), route.pointAt(s, t.minY, t.maxZ)};
            for (int k = 0; k < 4; k++) {
                if (i == 0 || i == steps || steps > 8 && i % 8 == 0) {
                    line(stack, lines, ring[k], ring[(k + 1) % 4], r, g, b);
                }
                if (before != null) {
                    line(stack, lines, before[k], ring[k], r, g, b);
                }
            }
            before = ring;
        }
    }

    private static void line(PoseStack stack, VertexConsumer out, Vec3 a, Vec3 b, float r, float g, float bl) {
        Vec3 n = b.subtract(a).normalize();
        PoseStack.Pose p = stack.last();
        out.addVertex(p, (float) a.x, (float) a.y, (float) a.z).setColor(r, g, bl, 1).setNormal(p, (float) n.x, (float) n.y, (float) n.z);
        out.addVertex(p, (float) b.x, (float) b.y, (float) b.z).setColor(r, g, bl, 1).setNormal(p, (float) n.x, (float) n.y, (float) n.z);
    }

    private static void label(Anchors.Anchor a, double distance, Camera camera, PoseStack stack, MultiBufferSource buffers) {
        Font font = Minecraft.getInstance().font;
        Vec3 v = a.pos().add(0, 0.6, 0).subtract(camera.getPosition());
        String text = a.name() + String.format(Locale.ROOT, "  s%.0f  %+.1f  %+.1f", a.s(), a.side(), a.dy());
        float size = 0.02F * (float) Math.max(1, distance / 14);
        stack.pushPose();
        stack.translate(v.x, v.y, v.z);
        stack.mulPose(camera.rotation());
        stack.scale(size, -size, size);
        font.drawInBatch(text, -font.width(text) / 2F, 0, a.journalZone() ? 0xFFFFB060 : 0xFFFFFFFF, false, stack.last().pose(), buffers, Font.DisplayMode.SEE_THROUGH,
            0x70000000, LightTexture.FULL_BRIGHT);
        stack.popPose();
    }
}
