package com.thelasttrain.ui;

import com.google.gson.JsonObject;
import com.thelasttrain.core.ActionRegistry;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.core.MissionContext;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** What chapter files can show: {@code morse} and {@code story_note}, described in docs/reference/missions-ui-morse.md. */
final class StoryActions {
    /** Blocks around its anchor within which a note is seen. */
    private static final double NEAR = 24;

    private StoryActions() {}

    static void register() {
        ActionRegistry.register("morse", StoryActions::morse);
        ActionRegistry.register("story_note", StoryActions::note);
    }

    private static void morse(MissionContext x, JsonObject p) {
        int ticks = Math.round(Mth.clamp(GsonHelper.getAsFloat(p, "seconds", 20), 3, 60) * 20);
        send(x.level().players(), new StoryPayloads.Morse(text(p, "text"), ticks));
    }

    private static void note(MissionContext x, JsonObject p) {
        List<ServerPlayer> readers = x.level().players();
        String anchor = GsonHelper.getAsString(p, "anchor", "");
        if (Anchors.exists(anchor)) {
            Vec3 at = Anchors.get(anchor).pos();
            readers = readers.stream().filter(r -> r.position().distanceTo(at) < NEAR).toList();
        }
        // About 24 letters a second on top of the time it takes to notice the note.
        float seconds = GsonHelper.getAsFloat(p, "seconds", 0);
        send(readers, new StoryPayloads.Note(text(p, "title"), text(p, "text"), Math.round(seconds * 20)));
    }

    /** A language key, or the text itself: without a translation the key is what appears. */
    private static Component text(JsonObject p, String name) {
        String s = GsonHelper.getAsString(p, name, "");
        return s.isEmpty() ? Component.empty() : Component.translatable(s);
    }

    private static void send(List<ServerPlayer> players, net.minecraft.network.protocol.common.custom.CustomPacketPayload p) {
        players.forEach(r -> PacketDistributor.sendToPlayer(r, p));
    }
}
