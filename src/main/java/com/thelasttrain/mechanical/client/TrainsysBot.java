package com.thelasttrain.mechanical.client;

import com.thelasttrain.LastTrain;
import com.thelasttrain.interaction.InteractableInfo;
import com.thelasttrain.interaction.client.ClientInteractions;
import java.util.ArrayDeque;
import java.util.List;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Client half of the trainsys scenario: looks at what it is told to and presses the real use key. Idle unless started with -Dlasttrain.bot=driver|photo|crew. */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
final class TrainsysBot {
    private static final boolean ON = List.of("driver", "photo", "crew").contains(System.getProperty("lasttrain.bot", ""));
    private static final ArrayDeque<Runnable> LATER = new ArrayDeque<>();
    private static String target;
    private static int press;
    private static int scroll;
    private static int aimed;
    private static boolean report;
    private static int leaveFor;
    private static int away;

    private TrainsysBot() {}

    @SubscribeEvent
    static void order(ClientChatReceivedEvent.System event) {
        String text = event.getMessage().getString();
        if (!ON || !text.startsWith("@bot ")) {
            return;
        }
        event.setCanceled(true);
        String[] w = text.substring(5).split(" ");
        Minecraft mc = Minecraft.getInstance();
        switch (w[0]) {
            case "use" -> {
                aim(w[1]);
                press = Integer.parseInt(w[2]);
            }
            case "scroll" -> {
                aim(w[1]);
                scroll = Integer.parseInt(w[2]);
            }
            case "focus" -> {
                aim(w[1]);
                report = true;
            }
            case "item" -> { // uses what is in the hand, looking up at nothing
                release();
                mc.player.setXRot(-60);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                mc.options.keyUse.setDown(true);
            }
            case "leave" -> leaveFor = Integer.parseInt(w[1]);
            case "stop" -> release();
            case "shot" -> {
                mc.options.setCameraType(CameraType.values()[Integer.parseInt(w[2])]);
                target = w.length > 3 ? w[3] : null;
                aimed = 0;
                if (target == null) {
                    mc.player.setXRot(4);
                }
                LATER.clear();
                LATER.add(() -> {});
                LATER.add(() -> {});
                LATER.add(() -> Screenshot.grab(mc.gameDirectory, w[1] + ".png", mc.getMainRenderTarget(), m -> {}));
            }
            default -> LastTrain.LOG.error("BOT does not know {}", text);
        }
    }

    private static void aim(String id) {
        release();
        target = id;
        aimed = 0;
    }

    private static void release() {
        Minecraft.getInstance().options.keyUse.setDown(false);
        target = null;
        press = 0;
        scroll = 0;
        report = false;
    }

    /** Quits in the middle of whatever is going on and joins again later. */
    @SubscribeEvent
    static void leaveAndReturn(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (leaveFor > 0) {
            away = leaveFor;
            leaveFor = 0;
            release();
            mc.level.disconnect();
            mc.disconnect();
        } else if (away > 0 && --away == 0) {
            String address = System.getProperty("lasttrain.address", "");
            ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(address), new ServerData("test", address, ServerData.Type.OTHER), false, null);
        }
    }

    /** Before ClientInteractions looks for what is in focus. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void look(ClientTickEvent.Post event) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (!ON || p == null || target == null) {
            return;
        }
        for (InteractableInfo i : ClientInteractions.all()) {
            Vec3 at = i.id().equals(target) ? ClientInteractions.centre(i, 1) : null;
            if (at != null) {
                p.lookAt(EntityAnchorArgument.Anchor.EYES, at);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void act(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!ON || mc.player == null) {
            return;
        }
        if (!LATER.isEmpty()) {
            LATER.poll().run();
        }
        if (target == null || ++aimed < 2) {
            return;
        }
        InteractableInfo f = ClientInteractions.focused();
        boolean on = f != null && f.id().equals(target);
        if (report) {
            report = false;
            LastTrain.LOG.info("BOT focus {} {} {}", on ? "ok  " : "MISS", target, on ? "" : "got " + (f == null ? "nothing" : f.id()));
        }
        if (press > 0) {
            if (!on && aimed == 2) {
                LastTrain.LOG.warn("BOT wants {} but looks at {}", target, f == null ? "nothing" : f.id());
            }
            mc.options.keyUse.setDown(--press > 0);
        }
        if (scroll > 0 && on) {
            scroll--;
            NeoForge.EVENT_BUS.post(new InputEvent.MouseScrollingEvent(0, 1, false, false, false, 0, 0));
        }
    }
}
