package com.thelasttrain.combat.client;

import com.thelasttrain.LastTrain;
import com.thelasttrain.combat.CombatItems;
import com.thelasttrain.combat.Firearm;
import com.thelasttrain.rendering.fx.client.FxPipeline;
import com.thelasttrain.ui.client.EquipmentReadouts;
import com.thelasttrain.ui.client.EquipmentReadouts.Readout;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/** Client registrations of the combat module, and the order in which its parts tick. */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class CombatClient {
    private CombatClient() {}

    @SubscribeEvent
    static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            FxPipeline.onCollect((batch, frame) -> {
                Tracers.collect(batch, frame);
                Lamps.collect(batch, frame);
            });
            EquipmentReadouts.register((stack, player) -> {
                if (!(stack.getItem() instanceof Firearm gun)) {
                    return null;
                }
                int loaded = WeaponInput.rounds();
                int reserve = gun.reserve(player);
                Component note = WeaponInput.reloading() ? Component.translatable("hud.lasttrain.reloading")
                    : loaded + reserve == 0 ? Component.translatable("hud.lasttrain.no_ammo") : null;
                return new Readout(Integer.toString(loaded), Integer.toString(reserve), -1, loaded * 4 <= gun.stats().magazine(), note);
            });
        });
    }

    @SubscribeEvent
    static void keys(RegisterKeyMappingsEvent event) {
        event.register(WeaponInput.RELOAD);
        event.register(WeaponInput.FLASHLIGHT);
    }

    @SubscribeEvent
    static void items(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return HeldItemRenderer.INSTANCE;
            }
        }, CombatItems.all().stream().map(i -> i.get()).toArray(Item[]::new));
    }

    @SubscribeEvent
    static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(CombatItems.FLARE_ENTITY.get(), FlareRenderer::new);
    }

    @SubscribeEvent
    static void layers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof PlayerRenderer r) {
                r.addLayer(new VestLayer(r));
            }
        }
    }

    @SubscribeEvent
    static void overlays(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.CROSSHAIR, LastTrain.id("hit_marker"), HitMarker::draw);
        event.registerAbove(VanillaGuiLayers.CROSSHAIR, LastTrain.id("empty_magazine"), EmptySign::draw);
        event.registerAbove(VanillaGuiLayers.CROSSHAIR, LastTrain.id("turret_sight"), TurretView::draw);
        event.registerAbove(VanillaGuiLayers.CROSSHAIR, LastTrain.id("radio_pings"), PingMarkers::draw);
    }

    @EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
    static final class Running {
        private Running() {}

        @SubscribeEvent
        static void tick(ClientTickEvent.Post event) {
            if (Minecraft.getInstance().isPaused()) {
                return;
            }
            Sfx.tick();
            Tracers.tick();
            Casings.tick();
            RadioPings.tick();
            DownedClient.tick();
            TurretView.tick();
            Loops.tick();
            Hands.tick();
            ThirdPerson.tick();
            LampBlocks.tick();
        }

        @SubscribeEvent
        static void stage(RenderLevelStageEvent event) {
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
                var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
                Casings.draw(event.getPoseStack(), buffers, event.getCamera().getPosition(), event.getPartialTick().getGameTimeDeltaPartialTick(true));
            }
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        static void figure(RenderLivingEvent.Pre<?, ?> event) {
            HeldItemRenderer.holder = event.getEntity();
        }

        @SubscribeEvent
        static void figureDone(RenderLivingEvent.Post<?, ?> event) {
            HeldItemRenderer.holder = null;
        }

        @SubscribeEvent
        static void leave(ClientPlayerNetworkEvent.LoggingOut event) {
            HeldActions.clear();
            RadioPings.clear();
            Sfx.clear();
            Tracers.clear();
            Casings.clear();
            Hands.clear();
            ThirdPerson.clear();
            Lamps.clear();
            Recoil.clear();
        }
    }
}
