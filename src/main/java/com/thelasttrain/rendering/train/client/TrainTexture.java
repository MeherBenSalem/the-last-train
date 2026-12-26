package com.thelasttrain.rendering.train.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import java.io.IOException;
import java.io.InputStream;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.MipmapGenerator;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.FastColor;
import org.lwjgl.opengl.GL11;

/** A model texture with a few mip levels, so that rivets and grilles do not shimmer while the train moves. */
final class TrainTexture extends AbstractTexture {
    /** The atlases keep two pixels of margin around every face, which is safe for this many halvings. */
    private static final int LEVELS = 3;
    private static final int LOD_BIAS = 0x8501;

    private final ResourceLocation path;
    private final boolean glow;

    TrainTexture(ResourceLocation path, boolean glow) {
        this.path = path;
        this.glow = glow;
    }

    @Override
    public void load(ResourceManager resources) throws IOException {
        NativeImage image;
        var found = resources.getResource(path);
        if (found.isEmpty() && glow) {
            image = new NativeImage(16, 16, true); // a model without lamps
        } else {
            try (InputStream in = resources.getResourceOrThrow(path).open()) {
                image = NativeImage.read(in);
            }
        }
        if (glow) { // drawn additively, so the strength goes into the colour
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    int c = image.getPixelRGBA(x, y);
                    int a = FastColor.ABGR32.alpha(c);
                    image.setPixelRGBA(x, y, a == 0 ? 0xFF000000 : FastColor.ABGR32.color(255, FastColor.ABGR32.blue(c) * a / 255,
                        FastColor.ABGR32.green(c) * a / 255, FastColor.ABGR32.red(c) * a / 255));
                }
            }
        }
        NativeImage first = image;
        if (RenderSystem.isOnRenderThreadOrInit()) {
            upload(first);
        } else {
            RenderSystem.recordRenderCall(() -> upload(first));
        }
    }

    private void upload(NativeImage image) {
        NativeImage[] levels = MipmapGenerator.generateMipLevels(new NativeImage[] {image}, LEVELS);
        TextureUtil.prepareImage(getId(), LEVELS, image.getWidth(), image.getHeight());
        for (int i = 0; i < levels.length; i++) {
            levels[i].upload(i, 0, 0, 0, 0, levels[i].getWidth(), levels[i].getHeight(), true, true);
        }
        setFilter(false, false);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, LOD_BIAS, -0.4F);
    }

    /** Render types ask for plain nearest filtering; this texture always uses its mip levels. */
    @Override
    public void setFilter(boolean blur, boolean mipmap) {
        super.setFilter(false, true);
    }
}
