package com.thelasttrain.cinematics.client;

import com.thelasttrain.LastTrain;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;

/** Pictures in high resolution without any interface, saved to the screenshots folder. */
final class Photo {
    enum Size {
        HD(1920, 1080), QHD(2560, 1440), UHD(3840, 2160), FULL_8K(7680, 4320);

        final int width;
        final int height;

        Size(int width, int height) {
            this.width = width;
            this.height = height;
        }

        String label() {
            return switch (this) {
                case HD -> "1080p";
                case QHD -> "1440p";
                case UHD -> "4K";
                case FULL_8K -> "8K";
            };
        }
    }

    /** A picture of a place that may still have to load. */
    private record Order(String name, int width, int height, long since) {}

    /** Longest wait for the world to appear, in seconds. */
    private static final int PATIENCE = 20;
    /** Frames in a row without anything left to build before the place counts as complete. */
    private static final int CALM = 15;

    static Size size = Size.UHD;
    private static boolean taking;
    @Nullable
    private static Order order;
    private static int calm;
    @Nullable
    private static Screen covered;

    private Photo() {}

    static boolean taking() {
        return taking;
    }

    static boolean waiting() {
        return order != null;
    }

    static void cancel() {
        order = null;
    }

    /** Takes a picture once the place is there. A size of 0 means the chosen one. */
    static void order(String name, int width, int height) {
        order = new Order(name, width > 0 ? width : size.width, height > 0 ? height : size.height, Util.getMillis());
        calm = 0;
    }

    static void now() {
        take("", size.width, size.height);
    }

    static void frame() {
        if (order == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        BlockPos at = BlockPos.containing(CameraRig.view(1).pos());
        calm = mc.level.hasChunkAt(at) && mc.levelRenderer.hasRenderedAllSections() ? calm + 1 : 0;
        long waited = Util.getMillis() - order.since;
        if (waited > 1500 && calm >= CALM || waited > PATIENCE * 1000L) {
            Order o = order;
            order = null;
            take(o.name, o.width, o.height);
        }
    }

    private static void take(String name, int width, int height) {
        String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH.mm.ss.SSS"));
        String file = "lasttrain_" + time + (name.isEmpty() ? "" : "_" + name.replace('.', '_')) + ".png";
        Minecraft mc = Minecraft.getInstance();
        Path path = mc.gameDirectory.toPath().resolve("screenshots").resolve(file);
        StudioCapture.take(width, height, 0, () -> {
            taking = true;
            covered = mc.screen; // the panel stays open but is not in the picture
            mc.screen = null;
        }, () -> {
            taking = false;
            mc.screen = covered;
            covered = null;
        }, image -> {
            String measured = image.getWidth() + " x " + image.getHeight();
            StudioCapture.write(image, path, error -> {
                LastTrain.LOG.info("Picture {} {}: {}", measured, path, error == null ? "saved" : error.toString());
                Viewfinder.notice(error == null ? I18n.get("studio.lasttrain.picture_saved", measured) : I18n.get("studio.lasttrain.picture_failed"));
            });
        });
    }
}
