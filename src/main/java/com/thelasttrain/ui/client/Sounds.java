package com.thelasttrain.ui.client;

import com.thelasttrain.configuration.ClientSettings;
import com.thelasttrain.configuration.VolumeChannel;
import com.thelasttrain.core.LTSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;

/** Interface sounds. The audio module applies the effects volume to them, as to every sound of the adventure. */
final class Sounds {
    private Sounds() {}

    static void play(String id, float volume, float pitch) {
        if (ClientSettings.volume(VolumeChannel.EFFECTS) > 0 && LTSounds.exists(id)) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(LTSounds.get(id), pitch, volume));
        }
    }
}
