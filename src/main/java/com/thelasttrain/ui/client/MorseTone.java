package com.thelasttrain.ui.client;

import com.thelasttrain.configuration.ClientSettings;
import com.thelasttrain.configuration.VolumeChannel;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.valueproviders.ConstantFloat;
import org.lwjgl.BufferUtils;

/** The tone of a {@link MorseCode}, calculated while it plays, so that it is in step with the strip for any text. Follows the radio's volume. */
final class MorseTone extends AbstractSoundInstance {
    /** Not in the mod's own namespace: the mixer there replaces sounds by a wrapper that only knows files. */
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("lasttrain_generated", "morse");
    private static final int RATE = 44100;
    private static final double PITCH = 640;

    private final MorseCode code;
    private final float lead;
    private final float tail;
    /** Seconds that the sound engine has taken so far, up to four more than have been heard. For the check of the interface. */
    volatile float taken;

    MorseTone(MorseCode code, float lead, float tail) {
        super(ID, SoundSource.MASTER, SoundInstance.createUnseededRandom());
        this.code = code;
        this.lead = lead;
        this.tail = tail;
        relative = true;
        attenuation = Attenuation.NONE;
        volume = ClientSettings.volume(VolumeChannel.DIALOGUE) * 0.6F;
    }

    @Override
    public WeighedSoundEvents resolve(SoundManager manager) {
        sound = new Sound(ID, ConstantFloat.of(1), ConstantFloat.of(1), 1, Sound.Type.FILE, true, false, 16);
        return new WeighedSoundEvents(ID, null);
    }

    @Override
    public CompletableFuture<AudioStream> getStream(SoundBufferLibrary buffers, Sound sound, boolean looping) {
        return CompletableFuture.completedFuture(new Wave());
    }

    private final class Wave implements AudioStream {
        private final long samples = (long) ((lead + code.seconds + tail) * RATE);
        private final java.util.Random random = new java.util.Random(7);
        private long at;
        private int mark;
        private double level;
        private double hiss;

        @Override
        public AudioFormat getFormat() {
            return new AudioFormat(RATE, 16, 1, true, false);
        }

        @Override
        public ByteBuffer read(int size) {
            if (at >= samples) {
                return null;
            }
            int n = (int) Math.min(size / 2, samples - at);
            ByteBuffer out = BufferUtils.createByteBuffer(n * 2).order(ByteOrder.LITTLE_ENDIAN);
            List<MorseCode.Mark> marks = code.marks;
            for (int i = 0; i < n; i++, at++) {
                double t = (double) at / RATE - lead;
                while (mark < marks.size() && t > marks.get(mark).to()) {
                    mark++;
                }
                boolean on = mark < marks.size() && t >= marks.get(mark).from();
                level += ((on ? 1 : 0) - level) * 0.012; // about two milliseconds, so that nothing clicks
                hiss += (random.nextGaussian() - hiss) * 0.35;
                double fade = Math.min(1, Math.min(at / (0.25 * RATE), (samples - at) / (0.8 * RATE)));
                double wave = level * (Math.sin(2 * Math.PI * PITCH * at / RATE) + 0.12 * Math.sin(4 * Math.PI * PITCH * at / RATE)) * 0.55;
                double crackle = random.nextInt(9000) == 0 ? random.nextDouble() * 0.5 - 0.25 : 0;
                double v = (wave * (1 + hiss * 0.08) + hiss * 0.045 + crackle) * fade;
                out.putShort((short) (Math.clamp(v, -1, 1) * 32000));
            }
            taken = (float) at / RATE;
            return out.flip();
        }

        @Override
        public void close() {}
    }
}
