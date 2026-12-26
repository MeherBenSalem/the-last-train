package com.thelasttrain.audio;

import de.maxhenkel.voicechat.api.ForgeVoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.ClientReceiveSoundEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import java.util.LinkedHashMap;
import java.util.UUID;

/** Loaded only by Simple Voice Chat discovery. No outgoing audio or proximity channels are modified. */
@ForgeVoicechatPlugin
public final class VoiceChatBridge implements VoicechatPlugin {
    private final LinkedHashMap<UUID,RadioFilter> channels=new LinkedHashMap<>(8,.75f,true);
    @Override public String getPluginId() { return "lasttrain"; }
    @Override public void registerEvents(EventRegistration events) {
        events.registerEvent(ClientReceiveSoundEvent.StaticSound.class,this::receive);
        com.thelasttrain.LastTrain.LOG.info("Last Train registered Simple Voice Chat group radio filter");
    }

    private synchronized void receive(ClientReceiveSoundEvent.StaticSound event) {
        if (!RadioReception.enabled || event.getRawAudio()==null) {
            channels.clear();
            return;
        }
        RadioFilter filter=channels.computeIfAbsent(event.getId(),id -> new RadioFilter());
        if (channels.size()>8) channels.pollFirstEntry();
        event.setRawAudio(filter.apply(event.getRawAudio()));
    }
}
