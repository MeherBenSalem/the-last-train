package com.thelasttrain.creatures.boss.client;

import com.thelasttrain.LastTrain;
import com.thelasttrain.creatures.boss.BossModule;
import com.thelasttrain.creatures.boss.rig.Skeleton;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import org.joml.Vector3f;

/** Meshes and textures of the bosses, made ready while the game loads so that nothing stutters when one appears. */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
final class BossAssets extends SimplePreparableReloadListener<Map<String, BossAssets.Loaded>> {
    record Loaded(BossMesh mesh, BossTexture body, BossTexture glow) {}

    private static final Map<String, BossMesh> MESHES = new HashMap<>();

    private BossAssets() {}

    static BossMesh mesh(String id) {
        return MESHES.get(id);
    }

    static ResourceLocation texture(String id) {
        return LastTrain.id("textures/entity/boss/" + id + ".png");
    }

    static ResourceLocation glow(String id) {
        return LastTrain.id("textures/entity/boss/" + id + "_glowmask.png");
    }

    @Override
    protected Map<String, Loaded> prepare(ResourceManager resources, ProfilerFiller profiler) {
        Map<String, Loaded> out = new HashMap<>();
        for (Skeleton s : new Skeleton[] {Skeleton.COLOSSUS, Skeleton.BRUTE}) {
            try {
                BossTexture glow = new BossTexture(glow(s.id), true, resources);
                Vector3f heart = new Vector3f(s.pivot[s.bone("chest")]);
                out.put(s.id, new Loaded(new BossMesh(s, glow.image(), heart), new BossTexture(texture(s.id), false, resources), glow));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return out;
    }

    @Override
    protected void apply(Map<String, Loaded> loaded, ResourceManager resources, ProfilerFiller profiler) {
        loaded.forEach((id, l) -> {
            Minecraft.getInstance().getTextureManager().register(texture(id), l.body);
            Minecraft.getInstance().getTextureManager().register(glow(id), l.glow);
            MESHES.put(id, l.mesh);
        });
    }

    @SubscribeEvent
    static void listeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(new BossAssets());
    }

    @SubscribeEvent
    static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(BossModule.COLOSSUS.get(), ColossusRenderer::new);
        event.registerEntityRenderer(BossModule.BRUTE.get(), BruteRenderer::new);
    }
}
