package com.thelasttrain.configuration;

import com.thelasttrain.LastTrain;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Check that every client setting survives a restart, one client for each preset. The first launch changes everything and quits, the second
 * one compares what it finds.
 *
 * <pre>
 * python tools/play_test.py ui_settings --roles settings_performance,settings_cinematic,settings_ultra --jvm=-Dlasttrain.settings=write
 * python tools/play_test.py ui_settings --roles settings_performance,settings_cinematic,settings_ultra --jvm=-Dlasttrain.settings=read --keep-world
 * </pre>
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
final class SettingsRoundTrip {
    private static final String STEP = System.getProperty("lasttrain.settings", "");
    private static final String ROLE = System.getProperty("lasttrain.bot", "");
    private static int ticks;

    private SettingsRoundTrip() {}

    /** Every value, by name, as the rest of the game sees it. */
    private static Map<String, Object> now() {
        Map<String, Object> m = new TreeMap<>();
        m.put("preset", ClientSettings.preset());
        for (ClientSettings.Visual v : ClientSettings.Visual.values()) {
            m.put(v.key, ClientSettings.visual(v));
        }
        m.put("camera_shake", ClientSettings.cameraShake());
        m.put("flashes", ClientSettings.flashes());
        m.put("distortion", ClientSettings.distortion());
        m.put("hud", ClientSettings.hudVisibility());
        m.put("hud_scale", ClientSettings.hudScale());
        m.put("markers", ClientSettings.objectiveMarkers());
        m.put("subtitles", ClientSettings.subtitles());
        m.put("subtitle_scale", ClientSettings.subtitleScale());
        m.put("subtitle_background", ClientSettings.subtitleBackground());
        for (VolumeChannel c : VolumeChannel.values()) {
            m.put("volume_" + c.key(), ClientSettings.volume(c));
        }
        return m;
    }

    /** What "write" leaves behind: nothing at its default, one visual value overridden and the others following the preset. */
    private static void change() {
        ClientSettings.setPreset(VisualPreset.valueOf(ROLE.substring("settings_".length()).toUpperCase(Locale.ROOT)));
        ClientSettings.setVisual(ClientSettings.Visual.PARTICLE_DENSITY, 85);
        ClientSettings.setCameraShake(0);
        ClientSettings.setFlashes(0.35F);
        ClientSettings.setDistortion(0.6F);
        ClientSettings.setHudVisibility(HudVisibility.MINIMAL);
        ClientSettings.setHudScale(1.15F);
        ClientSettings.setObjectiveMarkers(false);
        ClientSettings.setSubtitles(false);
        ClientSettings.setSubtitleScale(1.4F);
        ClientSettings.setSubtitleBackground(0.8F);
        float volume = 0.15F;
        for (VolumeChannel c : VolumeChannel.values()) {
            ClientSettings.setVolume(c, volume);
            volume += 0.1F;
        }
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (STEP.isEmpty() || !ROLE.startsWith("settings_") || mc.level == null || ++ticks != 20) {
            return;
        }
        Map<String, Object> before = now();
        change();
        Map<String, Object> wanted = now();
        if (STEP.equals("write")) {
            LastTrain.LOG.info("SETTINGS before {}", before);
            LastTrain.LOG.info("SETTINGS written {}", wanted);
            ClientSettings.save();
            List<String> same = new ArrayList<>();
            wanted.forEach((k, v) -> {
                if (v.equals(before.get(k))) {
                    same.add(k);
                }
            });
            LastTrain.LOG.info("SETTINGS unchanged by the check: {}", same);
        } else {
            LastTrain.LOG.info("SETTINGS found {}", before);
            LastTrain.LOG.info("SETTINGS {}: {} of {} values survived the restart", before.equals(wanted) ? "PASS" : "FAIL",
                wanted.entrySet().stream().filter(e -> e.getValue().equals(before.get(e.getKey()))).count(), wanted.size());
        }
        mc.stop();
    }
}
