package com.thelasttrain.audio.client;

import com.thelasttrain.LastTrain;
import com.thelasttrain.core.LTSounds;
import com.thelasttrain.train.client.ClientTrain;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Observe real OpenAL channel counts, with inaudible gain restricted to the disposable bot. */
@EventBusSubscriber(modid=LastTrain.MOD_ID,value=Dist.CLIENT)
final class AudioProbe {
    private static final boolean ON="audio".equals(System.getProperty("lasttrain.bot"));
    private static int ticks;
    private static long before;

    @SubscribeEvent(priority=EventPriority.HIGHEST)
    static void before(ClientTickEvent.Pre e) {
        if (ON) before=System.nanoTime();
    }
    private static final java.util.Set<net.minecraft.client.resources.sounds.SoundInstance> started=
            java.util.concurrent.ConcurrentHashMap.newKeySet();

    @SubscribeEvent static void buffered(net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent e) {
        started(e);
    }

    @SubscribeEvent static void streamed(net.neoforged.neoforge.client.event.sound.PlayStreamingSourceEvent e) {
        started(e);
    }

    private static void started(net.neoforged.neoforge.client.event.sound.SoundEvent.SoundSourceEvent e) {
        if (!ON || !e.getSound().getLocation().getNamespace().equals(LastTrain.MOD_ID)) return;
        started.add(e.getSound());
        var id=e.getSound().getLocation().getPath();
        if (id.startsWith("radio.vo.")) LastTrain.LOG.info("AUDIO playing {} ms={}",id,System.currentTimeMillis());
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    static void tick(ClientTickEvent.Post e) {
        if (!ON) return;
        var mc=Minecraft.getInstance();
        if (mc.player==null) return;
        if (ClientTrain.get()!=null)
            LastTrain.LOG.info("AUDIO tickUs={} ms={}",(System.nanoTime()-before)/1000,System.currentTimeMillis());
        var sm=mc.getSoundManager();
        if (ticks++==0) {
            mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(.00001);
            int missing=0;
            for (String id : LTSounds.ids()) {
                var event=sm.getSoundEvent(LastTrain.id(id));
                if (event==null || event.getWeight()==0) {
                    missing++;
                    LastTrain.LOG.error("Missing sound: {}",id);
                }
            }
            LastTrain.LOG.info("AUDIO registry={} missing={}",LTSounds.ids().size(),missing);
        }
        if (ticks%10==0) {
            started.removeIf(s -> !sm.isActive(s));
            var c=AudioClient.caption();
            LastTrain.LOG.info("AUDIO train={} layers={} shots={} score={} line={} {} activeMod={}",
                    ClientTrain.get()!=null,AudioClient.layerCount(),AudioClient.effectCount(),AudioClient.musicState(),
                    c==null ? "-" : c.line().id(),sm.getDebugString(),started.size());
        }
    }
}
