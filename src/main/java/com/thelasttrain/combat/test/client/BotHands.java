package com.thelasttrain.combat.test.client;

import com.thelasttrain.LastTrain;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

/** Keys and screenshots for this module's automated clients. */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
final class BotHands {
    static final String ROLE = System.getProperty("lasttrain.bot", "");
    static final boolean MINE = List.of("armory", "poser", "shooter", "mate").contains(ROLE);
    private static final List<String> WANTED = new ArrayList<>();

    private BotHands() {}

    static void picture(String name) {
        WANTED.add(name);
    }

    static void use(boolean down) {
        Minecraft.getInstance().options.keyUse.setDown(down);
    }

    static void attack(boolean down) {
        Minecraft.getInstance().options.keyAttack.setDown(down);
    }

    @SubscribeEvent
    static void frame(RenderFrameEvent.Post event) {
        if (!MINE) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        mc.mouseHandler.releaseMouse(); // automated windows must not capture the desktop's mouse
        for (String name : WANTED) {
            Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), m -> { });
        }
        WANTED.clear();
    }
}
