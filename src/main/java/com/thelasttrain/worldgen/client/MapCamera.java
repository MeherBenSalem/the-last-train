package com.thelasttrain.worldgen.client;

import com.thelasttrain.LastTrain;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

/** Client half of {@link com.thelasttrain.worldgen.MapScenario}, enabled with -Dlasttrain.bot=camera: takes a picture whenever the server asks for one. */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
public final class MapCamera {
    private static final boolean ON = "camera".equals(System.getProperty("lasttrain.bot"));
    private static String wanted;
    private static boolean ready;

    private MapCamera() {}

    @SubscribeEvent
    static void asked(ClientChatReceivedEvent event) {
        if (ON && event.getMessage().getString().startsWith("ANCHORS")) {
            String part = event.getMessage().getString().substring(7).trim();
            AnchorOverlay.show(!part.isEmpty(), part);
            event.setCanceled(true);
        }
        if (ON && event.getMessage().getString().startsWith("SHOT ")) {
            wanted = event.getMessage().getString().substring(5);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void frame(RenderFrameEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!ON || mc.level == null) {
            return;
        }
        mc.mouseHandler.releaseMouse(); // automated windows must not capture the desktop's mouse
        if (!ready) {
            ready = true;
            mc.options.hideGui = true;
            mc.options.gamma().set(0.6);
            mc.options.ambientOcclusion().set(true);
            mc.getWindow().setWindowed(1600, 900);
        }
        if (wanted != null) {
            Screenshot.grab(mc.gameDirectory, wanted + ".png", mc.getMainRenderTarget(), m -> { });
            wanted = null;
        }
    }
}
