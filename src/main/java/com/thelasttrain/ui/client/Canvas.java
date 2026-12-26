package com.thelasttrain.ui.client;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

/**
 * Draws in physical screen pixels instead of GUI units. Layouts are written in units ({@link #u}) that follow Minecraft's GUI scale and
 * the player's HUD scale, and are rounded to whole pixels, so hairlines and type never blur.
 *
 * <p>Usage: {@code try (Canvas c = new Canvas(graphics, scale)) { ... }}.
 */
public final class Canvas implements AutoCloseable {
    public final GuiGraphics graphics;
    /** Screen size in pixels. */
    public final int w;
    public final int h;
    /** Pixels per unit. */
    public final float k;
    private float alpha = 1;

    public Canvas(GuiGraphics graphics, float scale) {
        this.graphics = graphics;
        Window window = Minecraft.getInstance().getWindow();
        w = window.getWidth();
        h = window.getHeight();
        // Never so large that the layout, designed for at least 400 by 225 units, no longer fits.
        k = Math.min((float) window.getGuiScale() * scale, Math.min(w / 400F, h / 225F));
        graphics.pose().pushPose();
        float s = (float) (1 / window.getGuiScale());
        graphics.pose().scale(s, s, 1);
    }

    @Override
    public void close() {
        graphics.flush();
        graphics.pose().popPose();
    }

    /** Units to whole pixels, at least one for anything above zero. */
    public int u(float units) {
        int px = Math.round(units * k);
        return px == 0 && units > 0 ? 1 : px;
    }

    /** Everything drawn from now on is multiplied by this opacity. Returns the previous value, to restore afterwards. */
    public float alpha(float value) {
        float old = alpha;
        alpha = Mth.clamp(value, 0, 1);
        return old;
    }

    public float alpha() {
        return alpha;
    }

    // ------------------------------------------------------------------ shapes

    private void vertex(VertexConsumer v, Matrix4f m, float x, float y, int color) {
        v.addVertex(m, x, y, 0).setColor(Palette.a(color, alpha));
    }

    /** A quad with a colour per corner, in either winding. */
    public void quad(float x0, float y0, int c0, float x1, float y1, int c1, float x2, float y2, int c2, float x3, float y3, int c3) {
        VertexConsumer v = graphics.bufferSource().getBuffer(RenderType.gui());
        Matrix4f m = graphics.pose().last().pose();
        float area = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0) + (x2 - x0) * (y3 - y0) - (x3 - x0) * (y2 - y0);
        if (area <= 0) {
            vertex(v, m, x0, y0, c0);
            vertex(v, m, x1, y1, c1);
            vertex(v, m, x2, y2, c2);
            vertex(v, m, x3, y3, c3);
        } else {
            vertex(v, m, x0, y0, c0);
            vertex(v, m, x3, y3, c3);
            vertex(v, m, x2, y2, c2);
            vertex(v, m, x1, y1, c1);
        }
    }

    public void rect(float x0, float y0, float x1, float y1, int color) {
        if (x1 > x0 && y1 > y0) {
            quad(x0, y0, color, x0, y1, color, x1, y1, color, x1, y0, color);
        }
    }

    public void gradientX(float x0, float y0, float x1, float y1, int left, int right) {
        quad(x0, y0, left, x0, y1, left, x1, y1, right, x1, y0, right);
    }

    public void gradientY(float x0, float y0, float x1, float y1, int top, int bottom) {
        quad(x0, y0, top, x0, y1, bottom, x1, y1, bottom, x1, y0, top);
    }

    public void frame(int x0, int y0, int x1, int y1, int t, int color) {
        rect(x0, y0, x1, y0 + t, color);
        rect(x0, y1 - t, x1, y1, color);
        rect(x0, y0 + t, x0 + t, y1 - t, color);
        rect(x1 - t, y0 + t, x1, y1 - t, color);
    }

    /** A line with soft edges. */
    public void line(float x0, float y0, float x1, float y1, float t, int color) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float l = Mth.sqrt(dx * dx + dy * dy);
        if (l < 0.01F) {
            return;
        }
        float nx = -dy / l;
        float ny = dx / l;
        strip(x0, y0, nx, ny, x1, y1, nx, ny, -t / 2, t / 2, color);
    }

    /** The area between two offsets along the normals at both ends, feathered by one pixel on each side. */
    private void strip(float x0, float y0, float nx0, float ny0, float x1, float y1, float nx1, float ny1, float in, float out, int color) {
        float f = 0.5F;
        int none = color & 0xFFFFFF;
        float[] at = {in - f, in + f, out - f, out + f};
        if (at[1] > at[2]) {
            at[1] = at[2] = (in + out) / 2;
        }
        int[] c = {none, color, color, none};
        for (int i = 0; i < 3; i++) {
            if (at[i + 1] - at[i] > 0.001F) {
                quad(x0 + nx0 * at[i], y0 + ny0 * at[i], c[i], x1 + nx1 * at[i], y1 + ny1 * at[i], c[i],
                    x1 + nx1 * at[i + 1], y1 + ny1 * at[i + 1], c[i + 1], x0 + nx0 * at[i + 1], y0 + ny0 * at[i + 1], c[i + 1]);
            }
        }
    }

    /** Part of a ring. Angles in degrees, 0 at the top, clockwise. */
    public void arc(float cx, float cy, float radius, float thickness, float from, float to, int color) {
        if (to <= from) {
            return;
        }
        int steps = Math.max(2, Mth.ceil((to - from) / 360 * Mth.clamp(radius * 1.6F, 24, 160)));
        float pa = 0;
        float pb = 0;
        for (int i = 0; i <= steps; i++) {
            double r = Math.toRadians(from + (to - from) * i / steps);
            float a = (float) Math.sin(r);
            float b = (float) -Math.cos(r);
            if (i > 0) {
                strip(cx + pa * radius, cy + pb * radius, pa, pb, cx + a * radius, cy + b * radius, a, b, -thickness / 2, thickness / 2, color);
            }
            pa = a;
            pb = b;
        }
    }

    public void disc(float cx, float cy, float radius, int color) {
        arc(cx, cy, radius / 2, radius, 0, 360, color);
    }

    /** Darkens or tints the edges of the screen. {@code reach} is the share of the half-size the tint extends inwards. */
    public void vignette(int color, float reach) {
        int none = color & 0xFFFFFF;
        int nx = 24;
        int ny = 14;
        float[][] strength = new float[nx + 1][ny + 1];
        for (int i = 0; i <= nx; i++) {
            for (int j = 0; j <= ny; j++) {
                float x = i * 2F / nx - 1;
                float y = j * 2F / ny - 1;
                float d = Mth.sqrt(x * x * 0.62F + y * y * 0.62F);
                float t = Mth.clamp((d - (1 - reach)) / reach, 0, 1);
                strength[i][j] = t * t * (3 - 2 * t);
            }
        }
        for (int i = 0; i < nx; i++) {
            for (int j = 0; j < ny; j++) {
                if (strength[i][j] + strength[i + 1][j] + strength[i][j + 1] + strength[i + 1][j + 1] == 0) {
                    continue;
                }
                float x0 = (float) w * i / nx;
                float x1 = (float) w * (i + 1) / nx;
                float y0 = (float) h * j / ny;
                float y1 = (float) h * (j + 1) / ny;
                quad(x0, y0, Palette.mix(none, color, strength[i][j]), x0, y1, Palette.mix(none, color, strength[i][j + 1]),
                    x1, y1, Palette.mix(none, color, strength[i + 1][j + 1]), x1, y0, Palette.mix(none, color, strength[i + 1][j]));
            }
        }
    }

    // ------------------------------------------------------------------ type

    /** Draws text with its baseline at {@code y} and returns its width. */
    public int text(Type type, String s, int x, int y, int px, int color) {
        return text(type, s, x, y, px, color, 0);
    }

    public int text(Type type, String s, int x, int y, int px, int color, float tracking) {
        int c = Palette.a(color, alpha);
        if (c >>> 24 < 4 || s.isEmpty()) {
            return type.width(s, px, tracking);
        }
        int drop = Math.max(1, Math.round(px / 15F));
        int shadow = Palette.a(0xB0000000, alpha * (color >>> 24) / 255F);
        if (shadow >>> 24 >= 4) {
            glyphs(type, s, x + drop / 2, y + drop, px, shadow, tracking);
        }
        return glyphs(type, s, x, y, px, c, tracking);
    }

    /** Text without the shadow, for dark letters on a light ground. */
    void ink(Type type, String s, int x, int y, int px, int color, float tracking) {
        int c = Palette.a(color, alpha);
        if (c >>> 24 >= 4 && !s.isEmpty()) {
            glyphs(type, s, x, y, px, c, tracking);
        }
    }

    /** One letter at a time only when letters are spaced; whole strings otherwise. */
    private int glyphs(Type type, String s, int x, int y, int px, int color, float tracking) {
        Font f = type.font(px);
        Matrix4f m = graphics.pose().last().pose();
        float top = y - 7; // the font renderer puts the baseline seven units below the given position
        if (tracking == 0) {
            f.drawInBatch(s, x, top, color, false, m, graphics.bufferSource(), Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT, false);
            return f.width(s);
        }
        int at = x;
        for (int i = 0; i < s.length(); i++) {
            String ch = s.substring(i, i + 1);
            f.drawInBatch(ch, at, top, color, false, m, graphics.bufferSource(), Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT, false);
            at += Math.round(f.getSplitter().stringWidth(ch) + tracking * px);
        }
        return at - x - Math.round(tracking * px);
    }

    public void centred(Type type, String s, int cx, int y, int px, int color, float tracking) {
        text(type, s, cx - type.width(s, px, tracking) / 2, y, px, color, tracking);
    }

    public void right(Type type, String s, int x, int y, int px, int color, float tracking) {
        text(type, s, x - type.width(s, px, tracking), y, px, color, tracking);
    }

    /** An icon centred on a point; {@code size} is the edge of its square in pixels. */
    void icon(Icon icon, float cx, float cy, int size, int color) {
        text(Type.ICONS, icon.text, Math.round(cx - size / 2F), Math.round(cy + size * 0.4F), size, color);
    }

    /** An item drawn {@code size} pixels wide. Items cannot be faded, so move them out of view instead. */
    void item(ItemStack stack, int x, int y, int size, boolean decorations) {
        graphics.flush();
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(size / 16F, size / 16F, 1);
        graphics.renderItem(stack, 0, 0);
        if (decorations) {
            graphics.renderItemDecorations(Minecraft.getInstance().font, stack, 0, 0);
        }
        graphics.pose().popPose();
    }
}
