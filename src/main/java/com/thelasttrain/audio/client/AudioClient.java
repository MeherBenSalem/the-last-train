package com.thelasttrain.audio.client;

import com.thelasttrain.LastTrain;
import com.thelasttrain.audio.Cue;
import com.thelasttrain.audio.Mix;
import com.thelasttrain.audio.TransmissionQueue;
import com.thelasttrain.audio.RadioReception;
import net.minecraft.core.registries.BuiltInRegistries;
import com.thelasttrain.configuration.ClientSettings;
import com.thelasttrain.configuration.VolumeChannel;
import com.thelasttrain.missions.client.MissionClient;
import com.thelasttrain.narrative.RadioLine;
import com.thelasttrain.narrative.RadioLines;
import com.thelasttrain.narrative.client.RadioClient;
import com.thelasttrain.train.client.ClientTrain;
import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import static com.thelasttrain.configuration.VolumeChannel.*;

@EventBusSubscriber(modid=LastTrain.MOD_ID,value=Dist.CLIENT)
public final class AudioClient {
    private AudioClient() {}
    private static final int LAYER_LIMIT=18, EFFECT_LIMIT=18;
    private static final Map<String,Layer> loops=new LinkedHashMap<>();
    private static final List<SoundInstance> effects=new ArrayList<>();
    private static final TrainMix train=new TrainMix();
    private static String requested="depot", score="off";
    private static int clock, transition, voiceAge, voiceLimit;
    private static float duck;
    private static Layer speech;
    private static RadioLine line;
    private static final TransmissionQueue<RadioLine> pending=new TransmissionQueue<>();
    private static boolean active, installed;

    public record Caption(RadioLine line, int elapsedTicks, int durationTicks) {}
    @Nullable public static Caption caption() {
        return line==null ? null : new Caption(line,voiceAge,voiceLimit);
    }

    private static void install() {
        if (installed) return;
        // The voice callback omits remaining time. Use the timed callback instead.
        RadioClient.setVoice(ignored -> {});
        RadioClient.onLine((next,remaining) -> {
            if (next!=null && !TransmissionQueue.fresh(remaining,RadioLines.ticks(next))) return;
            if (next==null) {
                pending.clear();
                speak(null);
            } else if (line==null) {
                speak(next);
            } else if (!line.equals(next)) {
                pending.offer(next,next.mood().matches(".*(urgent|panic|desperate).*"));
            }
        });
        installed=true;
    }

    @SubscribeEvent static void joined(ClientPlayerNetworkEvent.LoggingIn e) { install(); }
    @SubscribeEvent static void quit(ClientPlayerNetworkEvent.LoggingOut e) {
        reset();
        requested="depot";
        duck=0;
        pending.clear();
        speak(null);
        for (SoundInstance s : effects) manager().stop(s);
        effects.clear();
    }

    private static SoundManager manager() { return Minecraft.getInstance().getSoundManager(); }

    private static void speak(@Nullable RadioLine next) {
        if (speech!=null) speech.end();
        speech=null;
        line=next;
        voiceAge=0;
        voiceLimit=next==null ? 0 : RadioLines.ticks(next);
        if (next==null) return;
        speech=new Layer(next.sound(),DIALOGUE,-1,Vec3.ZERO,1,false);
        speech.start(.97f);
    }

    public static void receive(Cue cue) {
        if (cue.sting()) oneShot("music."+cue.id(),MUSIC,-1,Vec3.ZERO,.73f);
        else requested=cue.id();
    }

    static float headroom() {
        return (float)Math.sqrt(5.0/Math.max(5,effects.size()));
    }

    static float gain(VolumeChannel bus) {
        // Keep one-shots at their authored level for small groups. Reserve headroom
        // for multiple close attacks and weapon reports on the same tick.
        float crowd=bus==EFFECTS ? headroom() : 1;
        return crowd*ClientSettings.volume(bus)*(1-duck*switch(bus) {
            case MUSIC -> .71f;
            case AMBIENCE -> .62f;
            case TRAIN -> .31f;
            case EFFECTS -> .19f;
            case DIALOGUE -> 0f;
        });
    }

    @SubscribeEvent static void route(PlaySoundEvent event) {
        SoundInstance sound=event.getSound();
        if (sound==null || sound instanceof Layer || sound instanceof ExternalSound) return;
        String domain=sound.getLocation().getNamespace();
        if (active && domain.equals("minecraft") && sound.getSource()==SoundSource.MUSIC) {
            event.setSound(null);
            return;
        }
        if (!domain.equals(LastTrain.MOD_ID) || sound.isLooping()) return;
        String id=sound.getLocation().getPath();
        // TrainParts sends a full horn blast as well as the held control. The three-part
        // synth follows that control, so suppress only its duplicate moving one-shot.
        if (id.equals("train.horn_blast") && sound instanceof com.thelasttrain.core.client.TrainSound
                && ClientTrain.get()!=null && sound.resolve(manager())!=null && sound.getVolume()>=6f) {
            // Chapter six also sends a volume-3 horn from this part without pressing
            // the control. Keep that warning. Only TrainParts sends the volume-6 copy.
            event.setSound(null);
            return;
        }
        VolumeChannel bus=switch(id.substring(0,Math.max(0,id.indexOf('.')))) {
            case "train" -> TRAIN;
            case "ambient","amb","env" -> AMBIENCE;
            case "radio" -> DIALOGUE;
            case "music" -> MUSIC;
            default -> EFFECTS;
        };
        int footsteps=0,creatures=0;
        if (Mix.crowd(id)) {
            for (SoundInstance shot : effects) {
                String path=shot.getLocation().getPath();
                if (Mix.footfall(path)) footsteps++;
                if (Mix.crowd(path)) creatures++;
            }
        }
        if (effects.size()>=EFFECT_LIMIT || !Mix.admit(id,footsteps,creatures)) {
            event.setSound(null);
            return;
        }
        ExternalSound mixed=new ExternalSound(sound,bus);
        effects.add(mixed);
        event.setSound(mixed);
    }

    static void oneShot(String id,VolumeChannel bus,int car,Vec3 at,float gain) {
        if (effects.size()>=EFFECT_LIMIT) return;
        Layer sound=new Layer(id,bus,car,at,96,false);
        effects.add(sound);
        sound.start(gain);
    }

    static void layer(String id,VolumeChannel bus,int car,Vec3 at,float range,float gain,float pitch,float step) {
        if (gain<=.002f || gain(bus)<=0 || Minecraft.getInstance().options.getSoundSourceVolume(SoundSource.MASTER)<=0) return;
        if (car>=0 && ClientTrain.get().pose(car).origin().distanceToSqr(
                Minecraft.getInstance().gameRenderer.getMainCamera().getPosition())>(range+10)*(range+10)) return;
        String key=id+"@"+car;
        Layer sound=loops.get(key);
        if (sound==null) {
            if (loops.size()>=LAYER_LIMIT) return;
            sound=new Layer(id,bus,car,at,range,!id.equals("music.ending"));
            sound.rate=pitch;
            sound.start(Math.min(gain,step));
            if (!manager().isActive(sound)) return;
            loops.put(key,sound);
        }
        sound.goal=gain;
        sound.rate=pitch;
        sound.fade=step;
    }

    private static void reset() {
        for (Layer sound : loops.values()) sound.end();
        loops.clear();
        train.reset();
        RadioReception.enabled=false;
        active=false;
        score="off";
        clock=0;
    }

    @SubscribeEvent static void update(ClientTickEvent.Post event) {
        install();
        var mc=Minecraft.getInstance();
        if (mc.isPaused()) return;
        effects.removeIf(s -> !manager().isActive(s));
        if (line!=null && ++voiceAge>=voiceLimit) {
            // Allow for decoder startup, but bound a stalled stream.
            if (speech==null || !manager().isActive(speech) || voiceAge>=voiceLimit+6) speak(pending.poll());
        }
        float duckGoal=line!=null && ClientSettings.volume(DIALOGUE)>0 ? 1 : 0;
        duck=Mix.approach(duck,duckGoal,duckGoal>duck ? .25f : .052f);
        ClientTrain t=ClientTrain.get();
        if (mc.level==null || mc.player==null || (t==null && !MissionClient.objectives().active() && MissionClient.stats()==null)) {
            if (active) reset();
            return;
        }
        if (!active) {
            active=true;
            mc.getMusicManager().stopPlaying();
        }
        RadioReception.enabled=isRadio(mc.player.getMainHandItem()) || isRadio(mc.player.getOffhandItem());
        loops.values().removeIf(s -> s.isStopped() || !manager().isActive(s));
        for (Layer sound : loops.values()) sound.goal=0;
        double s=t==null ? 90 : t.s();
        String desired=MissionClient.stats()!=null ? "credits" : Mix.score(requested,s);
        if (clock%Mix.BAR==0 && !desired.equals(score)) {
            score=desired;
            transition=clock;
        }
        if (!score.equals("off") && (!score.equals("ending") || clock-transition<2400)) {
            layer("music."+score,MUSIC,-1,Vec3.ZERO,1,.66f,1,.018f);
        }
        clock++;
        if (t!=null) train.update(t,mc);
        for (var it=loops.values().iterator();it.hasNext();) {
            Layer sound=it.next();
            sound.advance();
            if (sound.faded()) {
                sound.end();
                it.remove();
            }
        }
    }

    private static boolean isRadio(net.minecraft.world.item.ItemStack stack) {
        var key=BuiltInRegistries.ITEM.getKey(stack.getItem());
        return key.getNamespace().equals(LastTrain.MOD_ID) && key.getPath().endsWith("radio");
    }

    public static int layerCount() { return loops.size(); }
    public static int effectCount() { return effects.size(); }
    public static String musicState() { return score; }
}
