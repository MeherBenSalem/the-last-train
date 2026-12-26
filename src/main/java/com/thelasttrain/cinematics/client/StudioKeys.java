package com.thelasttrain.cinematics.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.thelasttrain.LastTrain;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import org.lwjgl.glfw.GLFW;

/** Keys of the recording camera. They exist only while filming, so they may share keys with the game. */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
final class StudioKeys {
    private static final IKeyConflictContext FILMING = new IKeyConflictContext() {
        @Override
        public boolean isActive() {
            return Studio.active() && Minecraft.getInstance().screen == null;
        }

        @Override
        public boolean conflicts(IKeyConflictContext other) {
            return other == this;
        }
    };

    static final List<KeyMapping> ALL = new ArrayList<>();
    static final KeyMapping PANEL = key("panel", GLFW.GLFW_KEY_M);
    static final KeyMapping ADD_KEY = key("add_key", GLFW.GLFW_KEY_K);
    static final KeyMapping REMOVE_KEY = key("remove_key", GLFW.GLFW_KEY_L);
    static final KeyMapping PLAY = key("play", GLFW.GLFW_KEY_P);
    static final KeyMapping RECORD = key("record", GLFW.GLFW_KEY_N);
    static final KeyMapping FRAME = key("frame", GLFW.GLFW_KEY_F);
    static final KeyMapping AIM = key("aim", GLFW.GLFW_KEY_G);
    static final KeyMapping LEVEL = key("level", GLFW.GLFW_KEY_R);
    static final KeyMapping ROLL_LEFT = key("roll_left", GLFW.GLFW_KEY_Z);
    static final KeyMapping ROLL_RIGHT = key("roll_right", GLFW.GLFW_KEY_X);
    static final KeyMapping GUIDES = key("guides", GLFW.GLFW_KEY_V);
    static final KeyMapping SLOW = key("slow", GLFW.GLFW_KEY_U);
    static final KeyMapping PICTURE = key("picture", GLFW.GLFW_KEY_I);

    private StudioKeys() {}

    private static KeyMapping key(String name, int code) {
        KeyMapping k = new KeyMapping("key.lasttrain.studio." + name, FILMING, InputConstants.Type.KEYSYM, code, "key.categories.lasttrain.studio");
        ALL.add(k);
        return k;
    }

    @SubscribeEvent
    static void register(RegisterKeyMappingsEvent event) {
        ALL.forEach(event::register);
    }

    /** Whether another mapping sits on one of the camera's keys. */
    static boolean clashes(KeyMapping other) {
        return !ALL.contains(other) && !other.isUnbound() && ALL.stream().anyMatch(k -> k.getKey().equals(other.getKey()));
    }

    static void frame(float partial) {
        while (PANEL.consumeClick()) {
            Minecraft.getInstance().setScreen(new StudioScreen());
        }
        while (PLAY.consumeClick()) {
            if (PathPlayer.playing()) {
                PathPlayer.stop();
            } else {
                Studio.playNow();
            }
        }
        while (RECORD.consumeClick()) {
            if (PathPlayer.recording()) {
                PathPlayer.stopRecording();
                Viewfinder.notice(I18n.get("studio.lasttrain.recorded", String.format("%.1f", PathPlayer.path.length())));
            } else {
                PathPlayer.startRecording();
            }
        }
        while (ADD_KEY.consumeClick()) {
            if (PathPlayer.addKey(partial)) {
                Viewfinder.notice(I18n.get("studio.lasttrain.key_added", PathPlayer.selected + 1));
            } else {
                Viewfinder.notice(I18n.get("studio.lasttrain.needs_train"));
            }
        }
        while (REMOVE_KEY.consumeClick()) {
            PathPlayer.removeKey();
        }
        while (FRAME.consumeClick()) {
            Studio.toggleFrame(partial);
        }
        while (AIM.consumeClick()) {
            Studio.toggleAim(partial);
        }
        while (LEVEL.consumeClick()) {
            CameraRig.setRoll(0);
            CameraRig.setFov(CameraRig.NORMAL_FOV);
        }
        while (GUIDES.consumeClick()) {
            Studio.guides = !Studio.guides;
        }
        while (SLOW.consumeClick()) {
            Studio.setSlow(!Studio.slow());
        }
        while (PICTURE.consumeClick()) {
            Photo.now();
        }
    }
}
