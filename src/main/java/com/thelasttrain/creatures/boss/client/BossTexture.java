package com.thelasttrain.creatures.boss.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import java.io.IOException;
import java.io.InputStream;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.MipmapGenerator;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

/** A large creature texture with two smaller copies, so that fine detail does not flicker from far away. */
final class BossTexture extends AbstractTexture {
    /** The gaps between the pieces of the atlas are wide enough for this many. */
    private static final int LEVELS = 2;

    private final ResourceLocation id;
    private final boolean glow;
    @Nullable
    private NativeImage[] ready;

    BossTexture(ResourceLocation id, boolean glow, ResourceManager resources) throws IOException {
        this.id = id;
        this.glow = glow;
        ready = read(resources);
    }

    /** The full image. Only valid before the first upload. */
    NativeImage image() {
        return ready[0];
    }

    private NativeImage[] read(ResourceManager resources) throws IOException {
        try (InputStream in = resources.open(id)) {
            NativeImage image = NativeImage.read(in);
            if (glow) {
                premultiply(image);
            }
            return MipmapGenerator.generateMipLevels(new NativeImage[] {image}, LEVELS);
        }
    }

    /** Glow is added to the picture, so its strength has to be in the colour. */
    private static void premultiply(NativeImage image) {
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int c = image.getPixelRGBA(x, y);
                int a = c >>> 24;
                if (c != 0) {
                    image.setPixelRGBA(x, y, 0xFF000000 | (c >> 16 & 255) * a / 255 << 16 | (c >> 8 & 255) * a / 255 << 8 | (c & 255) * a / 255);
                }
            }
        }
    }

    @Override
    public void load(ResourceManager resources) throws IOException {
        NativeImage[] levels = ready == null ? read(resources) : ready;
        ready = null;
        TextureUtil.prepareImage(getId(), LEVELS, levels[0].getWidth(), levels[0].getHeight());
        for (int i = 0; i < levels.length; i++) {
            levels[i].upload(i, 0, 0, 0, 0, levels[i].getWidth(), levels[i].getHeight(), true, true);
        }
    }

    @Override
    public void setFilter(boolean blur, boolean mipmap) {
        super.setFilter(false, true);
    }
}
