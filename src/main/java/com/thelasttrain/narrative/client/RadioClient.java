package com.thelasttrain.narrative.client;

import com.thelasttrain.core.LTSounds;
import com.thelasttrain.narrative.RadioLine;
import com.thelasttrain.narrative.RadioLines;
import com.thelasttrain.narrative.RadioPayload;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/** Radio transmissions on this client: subtitles listen here, and the audio engine can take over the voice. */
public final class RadioClient {
    /** Plays the voice of a line, or stops the current one when the line is null. */
    @FunctionalInterface
    public interface Voice {
        void play(@Nullable RadioLine line);
    }

    private static final List<BiConsumer<RadioLine, Integer>> LISTENERS = new CopyOnWriteArrayList<>();
    private static Voice voice = RadioClient::plainVoice;
    @Nullable
    private static SoundInstance playing;

    private RadioClient() {}

    /** Called with the line and its length in ticks. The line is null when a transmission is cut off. */
    public static void onLine(BiConsumer<RadioLine, Integer> listener) {
        LISTENERS.add(listener);
    }

    /** Replaces the simple built-in playback, for example to duck the music. */
    public static void setVoice(Voice replacement) {
        voice = replacement;
    }

    public static void accept(RadioPayload p) {
        RadioLine line = p.line().isEmpty() ? null : RadioLines.find(p.line());
        voice.play(line);
        LISTENERS.forEach(l -> l.accept(line, p.ticks()));
    }

    public static void clear() {
        accept(new RadioPayload("", 0));
    }

    private static void plainVoice(@Nullable RadioLine line) {
        var sounds = Minecraft.getInstance().getSoundManager();
        if (playing != null) {
            sounds.stop(playing);
            playing = null;
        }
        if (line != null && LTSounds.exists(line.sound())) {
            playing = new SimpleSoundInstance(LTSounds.get(line.sound()).getLocation(), SoundSource.VOICE, 1, 1, RandomSource.create(), false, 0,
                SoundInstance.Attenuation.NONE, 0, 0, 0, true);
            sounds.play(playing);
        }
    }
}
