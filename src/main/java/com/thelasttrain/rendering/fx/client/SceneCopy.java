package com.thelasttrain.rendering.fx.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** A copy of the picture drawn so far, because a shader cannot read the image it writes to. */
final class SceneCopy {
    private static TextureTarget copy;

    private SceneCopy() {}

    static void take(boolean colour, boolean depth) {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        if (copy == null || copy.width != main.width || copy.height != main.height || copy.isStencilEnabled() != main.isStencilEnabled()) {
            if (copy != null) {
                copy.destroyBuffers();
            }
            copy = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
            if (main.isStencilEnabled()) {
                copy.enableStencil();
            }
        }
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
        int mask = (colour ? GL11.GL_COLOR_BUFFER_BIT : 0) | (depth ? GL11.GL_DEPTH_BUFFER_BIT : 0);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, copy.width, copy.height, mask, GL11.GL_NEAREST);
        main.bindWrite(false);
    }

    static int colour() {
        return copy.getColorTextureId();
    }

    static int depth() {
        return copy.getDepthTextureId();
    }
}
