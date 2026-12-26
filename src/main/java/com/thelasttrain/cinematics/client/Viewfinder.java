package com.thelasttrain.cinematics.client;

import com.thelasttrain.LastTrain;
import com.thelasttrain.configuration.ClientSettings;
import com.thelasttrain.train.client.ClientTrain;
import com.thelasttrain.ui.client.Canvas;
import com.thelasttrain.ui.client.Fade;
import com.thelasttrain.ui.client.Hud;
import com.thelasttrain.ui.client.Keys;
import com.thelasttrain.ui.client.PanelScreen;
import com.thelasttrain.ui.client.Palette;
import com.thelasttrain.ui.client.Projection;
import com.thelasttrain.ui.client.Type;
import java.util.List;
import java.util.Locale;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/** What the camera operator sees on top of the picture: composition lines, camera values and the path. Never part of a take. */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class Viewfinder {
    public static final ResourceLocation LAYER = LastTrain.id("viewfinder");
    private static final int LINE = 0x34FFFFFF;
    /** Points along the path between two keyframes. */
    private static final int STEPS = 14;

    private static String notice = "";
    private static long noticeAt;
    private static long touchedAt;

    private Viewfinder() {}

    @SubscribeEvent
    static void register(RegisterGuiLayersEvent event) {
        event.registerBelow(VanillaGuiLayers.CHAT, LAYER, Viewfinder::render);
    }

    /** A short message to the operator. */
    static void notice(String text) {
        notice = text;
        noticeAt = Util.getMillis();
    }

    /** Speed or lens have just changed: show them more clearly for a moment. */
    static void touch() {
        touchedAt = Util.getMillis();
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        if (!Studio.active() || Studio.clean() || Hud.hidden()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        boolean panel = mc.screen instanceof PanelScreen;
        try (Canvas c = new Canvas(g, ClientSettings.hudScale())) {
            if (Studio.guides) {
                path(c, delta.getGameTimeDeltaPartialTick(true));
            }
            if (Studio.guides && !panel) {
                lines(c);
                values(c);
                timeline(c);
            } else if (PathPlayer.recording()) {
                recording(c);
            }
            if (!panel) {
                message(c, false);
            }
        }
    }

    /** The newest notice. The camera panel draws it itself, beside its controls. */
    static void message(Canvas c, boolean aside) {
        float age = (Util.getMillis() - noticeAt) / 1000F;
        if (age < 3 && !notice.isEmpty()) {
            float old = c.alpha(Fade.envelope(age, 3, 0.15F, 0.5F));
            int size = c.u(12);
            int half = Type.TEXT.width(notice, size) / 2 + c.u(10);
            int y = Math.round(c.h * (aside ? 0.9F : 0.78F));
            int cx = aside ? Math.min(c.w - half - c.u(8), c.w * 3 / 4) : c.w / 2;
            c.rect(cx - half, y - c.u(12), cx + half, y + c.u(6), 0xD0000000);
            c.centred(Type.TEXT, notice, cx, y, size, Palette.INK, 0);
            c.alpha(old);
        }
    }

    // ------------------------------------------------------------------ composition

    private static void lines(Canvas c) {
        int t = Math.max(1, c.u(0.5F));
        for (int i = 1; i < 3; i++) {
            c.rect(c.w * i / 3, 0, c.w * i / 3 + t, c.h, LINE);
            c.rect(0, c.h * i / 3, c.w, c.h * i / 3 + t, LINE);
        }
        int arm = c.u(5);
        c.rect(c.w / 2 - arm, c.h / 2, c.w / 2 + arm, c.h / 2 + t, 0x90FFFFFF);
        c.rect(c.w / 2, c.h / 2 - arm, c.w / 2 + t, c.h / 2 + arm, 0x90FFFFFF);
        // Corners of the area that every screen shows
        int mx = Math.round(c.w * 0.05F);
        int my = Math.round(c.h * 0.05F);
        int len = c.u(16);
        int thick = Math.max(1, c.u(1));
        for (int i = 0; i < 4; i++) {
            int x = i % 2 == 0 ? mx : c.w - mx;
            int y = i < 2 ? my : c.h - my;
            int dx = i % 2 == 0 ? len : -len;
            int dy = i < 2 ? len : -len;
            c.rect(Math.min(x, x + dx), y, Math.max(x, x + dx), y + thick, 0x80FFFFFF);
            c.rect(x, Math.min(y, y + dy), x + thick, Math.max(y, y + dy), 0x80FFFFFF);
        }
    }

    private static void recording(Canvas c) {
        int x = Math.round(c.w * 0.05F) + c.u(10);
        int y = Math.round(c.h * 0.05F) + c.u(17);
        if (Util.getMillis() / 600 % 2 == 0) {
            c.disc(x, y - c.u(4.5F), c.u(4), Palette.RED);
        }
        c.text(Type.BOLD, time(PathPlayer.time()), x + c.u(9), y, c.u(13), Palette.INK, 0.04F);
    }

    private static String time(float seconds) {
        return String.format(Locale.ROOT, "%d:%04.1f", (int) seconds / 60, seconds % 60);
    }

    // ------------------------------------------------------------------ values

    private static void values(Canvas c) {
        int left = Math.round(c.w * 0.05F) + c.u(6);
        int right = c.w - left;
        int y = Math.round(c.h * 0.05F) + c.u(17);
        if (PathPlayer.recording()) {
            recording(c);
        } else {
            c.text(Type.BOLD, I18n.get("studio.lasttrain.camera").toUpperCase(Locale.ROOT), left, y, c.u(11), Palette.INK, 0.14F);
        }
        int cap = Keys.draw(c, StudioKeys.PANEL, left, y + c.u(13), Palette.DIM);
        c.text(Type.TEXT, I18n.get("studio.lasttrain.panel_hint"), left + cap + c.u(5), y + c.u(16.5F), c.u(10), Palette.INK);

        boolean fresh = Util.getMillis() - touchedAt < 1200;
        String lens = Math.round(CameraRig.fov()) + "°";
        String speed = speed(CameraRig.speed);
        c.right(Type.BOLD, lens + "    " + speed, right, y, c.u(fresh ? 15 : 13), fresh ? Palette.AMBER : Palette.INK, 0);
        int row = y;
        int small = c.u(10);
        if (CameraRig.frame() >= 0) {
            row += c.u(14);
            c.right(Type.TEXT, I18n.get("studio.lasttrain.travels", Studio.frameName(CameraRig.frame())), right, row, small, Palette.AMBER, 0);
        }
        if (CameraRig.aim() != null) {
            row += c.u(14);
            c.right(Type.TEXT, I18n.get("studio.lasttrain.locked"), right, row, small, Palette.AMBER, 0);
        }
        if (Math.abs(CameraRig.roll()) > 0.5F) {
            row += c.u(14);
            c.right(Type.TEXT, I18n.get("studio.lasttrain.tilted", Math.round(CameraRig.roll())), right, row, small, Palette.INK, 0);
        }
        if (Studio.slow()) {
            row += c.u(14);
            c.right(Type.TEXT, I18n.get("studio.lasttrain.speed", Math.round(Studio.worldSpeed() * 100)), right, row, small, Palette.AMBER, 0);
        }
        if (Photo.waiting()) {
            row += c.u(14);
            c.right(Type.TEXT, I18n.get("studio.lasttrain.picture_waiting"), right, row, small, Palette.AMBER, 0);
        }
    }

    static String speed(float v) {
        return I18n.get("studio.lasttrain.per_second", v < 10 ? String.format(Locale.ROOT, "%.1f", v) : Integer.toString(Math.round(v)));
    }

    // ------------------------------------------------------------------ the path

    private static void timeline(Canvas c) {
        CameraPath p = PathPlayer.path;
        if (p.keys.isEmpty()) {
            return;
        }
        int half = Math.min(c.u(120), c.w / 4);
        int cx = c.w / 2;
        int y = c.h - Math.round(c.h * 0.05F) - c.u(14);
        int x0 = cx - half;
        int x1 = cx + half;
        float length = Math.max(0.01F, p.length());
        c.rect(x0 - c.u(8), y - c.u(17), x1 + c.u(8), y + c.u(8), 0x90000000);
        c.text(Type.TEXT, p.name, x0, y - c.u(7), c.u(9.5F), Palette.DIM);
        c.right(Type.BOLD, time(length), x1, y - c.u(7), c.u(9.5F), Palette.INK, 0);
        c.rect(x0, y - c.u(0.75F), x1, y + c.u(0.75F), 0x60FFFFFF);
        for (int i = 0; i < p.keys.size(); i++) {
            float x = x0 + (x1 - x0) * p.keys.get(i).time() / length;
            boolean chosen = i == PathPlayer.selected;
            float r = c.u(chosen ? 4 : 3);
            int col = chosen ? Palette.AMBER : Palette.INK;
            c.quad(x, y - r, col, x - r, y, col, x, y + r, col, x + r, y, col);
        }
    }

    /** The way the camera will go, drawn into the picture. */
    private static void path(Canvas c, float partial) {
        CameraPath p = PathPlayer.path;
        ClientTrain t = ClientTrain.get();
        if (p.keys.isEmpty() || p.frame >= 0 && (t == null || p.frame >= t.carriages())) {
            return;
        }
        var pose = p.frame < 0 ? null : t.framePose(p.frame, partial);
        List<CameraPath.Key> keys = p.keys;
        int every = Math.max(1, keys.size() / 60); // a recorded movement has many keyframes
        Projection.Point before = null;
        int thick = Math.max(1, c.u(1.2F));
        for (int i = 0; i < keys.size() - 1; i += every) {
            float a = keys.get(i).time();
            float b = keys.get(Math.min(keys.size() - 1, i + every)).time();
            for (int s = 0; s <= STEPS; s++) {
                Vec3 at = p.at(Mth.lerp(s / (float) STEPS, a, b)).pos();
                Projection.Point q = Projection.of(pose == null ? at : pose.toWorld(at));
                if (before != null && before.visible(-0.5F) && q.visible(-0.5F)) {
                    c.line(before.x() * c.w, before.y() * c.h, q.x() * c.w, q.y() * c.h, thick, Palette.a(Palette.AMBER, 0.75F));
                }
                before = q;
            }
        }
        for (int i = 0; i < keys.size(); i += every) {
            Vec3 at = keys.get(i).pos();
            Vec3 world = pose == null ? at : pose.toWorld(at);
            Projection.Point q = Projection.of(world);
            // The keyframe the camera is standing in would only be a blot in the middle.
            if (!q.visible(0) || world.distanceToSqr(Projection.camera()) < 1) {
                continue;
            }
            boolean chosen = i == PathPlayer.selected;
            c.disc(q.x() * c.w, q.y() * c.h, c.u(chosen ? 4 : 3), chosen ? Palette.AMBER : Palette.INK);
            if (every == 1) {
                c.text(Type.BOLD, Integer.toString(i + 1), Math.round(q.x() * c.w) + c.u(6), Math.round(q.y() * c.h) + c.u(3), c.u(9.5F),
                    chosen ? Palette.AMBER : Palette.INK);
            }
        }
    }
}
