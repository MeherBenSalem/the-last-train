package com.thelasttrain.cinematics.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.thelasttrain.LastTrain;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Consumer;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

/**
 * Renders pictures of any size, whatever the size of the window: the main render target grows for a few frames that never reach the
 * screen, and shrinks back before the next visible one.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
public final class StudioCapture {
    /** Frames drawn at the new size before the picture is taken, so that chunk visibility and smoothed effects have settled. */
    private static final int WARM_UP = 3;

    private record Shot(int width, int height, int guiScale, Runnable before, Runnable after, Consumer<NativeImage> result) {}

    private static final Deque<Shot> QUEUE = new ArrayDeque<>();
    private static boolean capturing;

    private StudioCapture() {}

    /** True while a frame is drawn for a picture and not for the screen. */
    public static boolean capturing() {
        return capturing;
    }

    /** The largest edge this graphics card can render. */
    public static int limit() {
        return RenderSystem.maxSupportedTextureSize();
    }

    /**
     * Takes a picture before the next visible frame. Pictures ordered during the same tick show the same instant.
     *
     * @param guiScale GUI scale of the picture, 0 to keep the size of the interface in proportion to the window
     * @param before runs on the render thread before the frames are drawn, {@code after} once they are done, even after an error
     * @param result receives the picture and must close it
     */
    public static void take(int width, int height, int guiScale, Runnable before, Runnable after, Consumer<NativeImage> result) {
        int most = limit();
        QUEUE.add(new Shot(Math.clamp(width, 16, most), Math.clamp(height, 16, most), guiScale, before, after, result));
    }

    /** Writes a picture without holding up the game, then reports on the client thread. The error is null when it worked. */
    public static void write(NativeImage image, Path file, Consumer<IOException> done) {
        Util.ioPool().execute(() -> {
            IOException failed = null;
            try (image) {
                Files.createDirectories(file.toAbsolutePath().getParent());
                image.writeToFile(file);
            } catch (IOException e) {
                LastTrain.LOG.error("Could not write {}", file, e);
                failed = e;
            }
            IOException error = failed;
            Minecraft.getInstance().execute(() -> done.accept(error));
        });
    }

    @SubscribeEvent
    static void frame(RenderFrameEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        // Pictures ordered together show the same instant.
        while (!QUEUE.isEmpty() && mc.level != null && mc.getOverlay() == null) {
            render(mc, QUEUE.poll(), event.getPartialTick());
        }
    }

    private static void render(Minecraft mc, Shot s, DeltaTracker time) {
        Window w = mc.getWindow();
        int width = w.getWidth();
        int height = w.getHeight();
        double scale = w.getGuiScale();
        RenderTarget target = mc.getMainRenderTarget();
        NativeImage image = null;
        capturing = true;
        try {
            s.before.run();
            resize(mc, s.width, s.height, s.guiScale > 0 ? s.guiScale : Math.max(1, scale * s.height / height));
            for (int i = 0; i < WARM_UP; i++) {
                target.bindWrite(true);
                RenderSystem.clear(16640, Minecraft.ON_OSX);
                mc.gameRenderer.render(time, true);
            }
            image = Screenshot.takeScreenshot(target);
        } finally {
            s.after.run();
            resize(mc, width, height, scale);
            target.bindWrite(true);
            capturing = false;
        }
        s.result.accept(image);
    }

    private static void resize(Minecraft mc, int width, int height, double guiScale) {
        Window w = mc.getWindow();
        w.setWidth(width);
        w.setHeight(height);
        w.setGuiScale(guiScale);
        if (mc.screen != null) {
            mc.screen.resize(mc, w.getGuiScaledWidth(), w.getGuiScaledHeight());
        }
        mc.getMainRenderTarget().resize(width, height, Minecraft.ON_OSX);
        mc.gameRenderer.resize(width, height);
    }
}
