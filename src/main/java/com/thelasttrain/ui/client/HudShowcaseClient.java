package com.thelasttrain.ui.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.thelasttrain.LastTrain;
import com.thelasttrain.cinematics.client.StudioCapture;
import com.thelasttrain.interaction.client.ClientInteractions;
import com.thelasttrain.ui.HudShowcase;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Client half of {@link HudShowcase}: takes every scene at 1920x1080 with GUI scales 2 and 3, and checks that hiding hides everything. */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
final class HudShowcaseClient {
    private static final String ROLE = System.getProperty("lasttrain.bot", "");
    private static final boolean ON = ROLE.startsWith("ui_") && Set.of("ui_hud", "ui_all", "ui_story").contains(System.getProperty("lasttrain.scenario", "ui_hud"));
    /** Ticks after the start of a scene at which its picture is most telling. The last one is far enough for everything to have faded in. */
    private static final Map<String, int[]> MOMENTS = Map.ofEntries(
        Map.entry("ground", new int[] {50}), Map.entry("prompt", new int[] {45}), Map.entry("done", new int[] {14}), Map.entry("cab", new int[] {75}),
        Map.entry("chapter", new int[] {18, 56}), Map.entry("note", new int[] {45}), Map.entry("busy", new int[] {70}), Map.entry("downed", new int[] {45}),
        Map.entry("revive", new int[] {30}), Map.entry("blackout", new int[] {26}), Map.entry("stats", new int[] {110}));
    private static String scene = "";
    private static int age;

    private HudShowcaseClient() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void signal(ClientChatReceivedEvent.System event) {
        String text = event.getMessage().getString();
        if (ON && text.startsWith(HudShowcase.SIGNAL)) {
            event.setCanceled(true);
            scene = text.substring(HudShowcase.SIGNAL.length());
            age = 0;
        }
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (!ON || mc.player == null) {
            return;
        }
        if (scene.isEmpty()) {
            if (mc.screen == null && mc.player.tickCount > 40 && mc.player.tickCount % 10 == 0) {
                mc.player.swing(InteractionHand.MAIN_HAND);
            }
            return;
        }
        age++;
        boolean main = ROLE.equals("ui_main") || ROLE.equals("ui_camera");
        boolean use = main && scene.equals("prompt") || !main && scene.equals("revive");
        mc.options.keyUse.setDown(use);
        if (use && age == 6) {
            ClientInteractions.press(main ? "1/fuse_box" : "downed/Bot1");
        }
        if (!main) {
            return;
        }
        // An empty hand, except where the hotbar is part of the picture.
        boolean choose = scene.equals("ground") && age >= 35 || scene.equals("busy") && age >= 55;
        mc.player.getInventory().selected = choose ? 1 : 8;
        if (scene.equals("hidden") && age == 12) {
            compareHidden(mc);
        }
        if (scene.equals("settings")) {
            settings(mc);
        }
        if (scene.equals("cab") && age == 70) {
            StudioCapture.take(854, 480, 2, () -> {}, () -> {}, image -> store(image, "cab_small"));
        }
        // Test clients are silent, and then the game plays nothing at all. One percent can be measured but not heard.
        if (scene.equals("note") && age == 60 || scene.equals("stats") && age == 1) {
            mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(scene.equals("note") ? 0.01 : 0.0);
        }
        if (scene.equals("morse") && Set.of(50, 160, 300, 420, 500).contains(age)) {
            save("morse" + age + "_gui2", 2);
            LastTrain.LOG.info("SHOWCASE morse at {}: {}", age, MorseLayer.state());
        }
        if (scene.equals("morse") && age == 505) {
            MorseLayer.dump(Path.of("showcase", "morse.raw"));
        }
        int[] moments = MOMENTS.getOrDefault(scene, new int[0]);
        for (int i = 0; i < moments.length; i++) {
            if (age == moments[i]) {
                String name = scene + (moments.length > 1 ? i + 1 : "");
                for (int scale = 2; scale <= 3; scale++) {
                    save(name + "_gui" + scale, scale);
                }
            }
        }
    }

    /** The four pages, each with a different line selected. */
    private static void settings(Minecraft mc) {
        int[] rows = {5, 1, 4, 0};
        if (age == 2) {
            mc.setScreen(new SettingsScreen(null));
        } else if (age >= 8 && age < 32 && age % 6 == 2 && mc.screen instanceof SettingsScreen s) {
            int page = (age - 8) / 6;
            s.show(page, rows[page]);
            save("settings" + (page + 1) + "_gui2", 2);
            save("settings" + (page + 1) + "_gui3", 3);
        } else if (age == 34) {
            mc.setScreen(null);
        }
    }

    private static void save(String name, int scale) {
        StudioCapture.take(1920, 1080, scale, () -> {}, () -> {}, image -> store(image, name));
    }

    private static void store(NativeImage image, String name) {
        StudioCapture.write(image, Path.of("showcase", name + ".png"), error -> {});
    }

    /** The same moment, once with our key and once with vanilla's F1, must give the same picture down to the last pixel. */
    private static void compareHidden(Minecraft mc) {
        int[][] pixels = new int[1][];
        StudioCapture.take(1920, 1080, 2, () -> Hud.setHidden(true), () -> Hud.setHidden(false), image -> {
            pixels[0] = image.getPixelsRGBA();
            store(image, "hidden");
        });
        StudioCapture.take(1920, 1080, 2, () -> mc.options.hideGui = true, () -> mc.options.hideGui = false, image -> {
            int[] other = image.getPixelsRGBA();
            long different = java.util.stream.IntStream.range(0, other.length).filter(i -> other[i] != pixels[0][i]).count();
            LastTrain.LOG.info("SHOWCASE hidden interface against F1: {} of {} pixels differ, equal arrays {}", different, other.length,
                Arrays.equals(other, pixels[0]));
            store(image, "hidden_f1");
        });
    }
}
