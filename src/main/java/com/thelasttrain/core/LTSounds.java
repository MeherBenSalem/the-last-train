package com.thelasttrain.core;

import com.google.gson.JsonParser;
import com.thelasttrain.LastTrain;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Every key of assets/lasttrain/sounds.json becomes a sound event. sounds.json is the list of valid ids. */
public final class LTSounds {
    private static final DeferredRegister<SoundEvent> REGISTER = DeferredRegister.create(Registries.SOUND_EVENT, LastTrain.MOD_ID);
    private static final Map<String, Supplier<SoundEvent>> EVENTS = new LinkedHashMap<>();
    private static final Set<String> MISSING = ConcurrentHashMap.newKeySet();

    private LTSounds() {}

    static void init(IEventBus modBus) {
        try (InputStream in = LTSounds.class.getResourceAsStream("/assets/lasttrain/sounds.json")) {
            if (in != null) {
                for (String id : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject().keySet()) {
                    EVENTS.put(id, REGISTER.register(id, () -> SoundEvent.createVariableRangeEvent(LastTrain.id(id))));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        REGISTER.register(modBus);
    }

    public static boolean exists(String id) {
        return EVENTS.containsKey(id);
    }

    public static Set<String> ids() {
        return Set.copyOf(EVENTS.keySet());
    }

    /** The sound event, or a silent stand-in (reported once) so that a missing sound never crashes a recording. */
    public static SoundEvent get(String id) {
        Supplier<SoundEvent> s = EVENTS.get(id);
        if (s == null) {
            if (MISSING.add(id)) {
                LastTrain.LOG.error("Missing sound: {}", id);
            }
            return net.minecraft.sounds.SoundEvents.EMPTY;
        }
        return s.get();
    }

    /** Plays for everyone near a world position. A volume above 1 carries further (16 blocks per unit). */
    public static void play(ServerLevel level, String id, Vec3 at, SoundSource source, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, get(id), source, volume, pitch);
    }

    /** Plays at a spot on the train and keeps moving with it. */
    public static void playOnTrain(ServerLevel level, String id, int carriage, Vec3 local, float volume, float pitch) {
        PacketDistributor.sendToPlayersInDimension(level, new TrainSoundPayload(id, carriage, (float) local.x, (float) local.y, (float) local.z, volume, pitch));
    }
}
