package com.thelasttrain.missions.client;

import com.thelasttrain.missions.net.CardPayload;
import com.thelasttrain.missions.net.HintPayload;
import com.thelasttrain.missions.net.ObjectivesPayload;
import com.thelasttrain.missions.net.StatsPayload;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;

/** What the server has told this client about the adventure. The HUD reads the state and listens for the one-off messages. */
public final class MissionClient {
    private static final List<Consumer<ObjectivesPayload>> OBJECTIVES = new CopyOnWriteArrayList<>();
    private static final List<Consumer<CardPayload>> CARDS = new CopyOnWriteArrayList<>();
    private static final List<Consumer<HintPayload>> HINTS = new CopyOnWriteArrayList<>();
    private static final List<Consumer<StatsPayload>> STATS = new CopyOnWriteArrayList<>();
    private static ObjectivesPayload objectives = ObjectivesPayload.NONE;
    @Nullable
    private static StatsPayload stats;

    private MissionClient() {}

    /** The current objectives; {@code active()} is false when no adventure runs. */
    public static ObjectivesPayload objectives() {
        return objectives;
    }

    /** The final statistics once the adventure has ended, otherwise null. */
    @Nullable
    public static StatsPayload stats() {
        return stats;
    }

    /** Called on the client thread after {@link #objectives()} has changed. */
    public static void onObjectives(Consumer<ObjectivesPayload> listener) {
        OBJECTIVES.add(listener);
    }

    public static void onCard(Consumer<CardPayload> listener) {
        CARDS.add(listener);
    }

    /** While nobody listens, hints appear above the hotbar. */
    public static void onHint(Consumer<HintPayload> listener) {
        HINTS.add(listener);
    }

    public static void onStats(Consumer<StatsPayload> listener) {
        STATS.add(listener);
    }

    public static void accept(ObjectivesPayload p) {
        objectives = p;
        if (!p.active()) {
            stats = null;
        }
        OBJECTIVES.forEach(l -> l.accept(p));
    }

    public static void accept(CardPayload p) {
        CARDS.forEach(l -> l.accept(p));
    }

    public static void accept(HintPayload p) {
        if (HINTS.isEmpty() && Minecraft.getInstance().player != null) {
            Minecraft.getInstance().player.displayClientMessage(p.text(), true);
        }
        HINTS.forEach(l -> l.accept(p));
    }

    public static void accept(StatsPayload p) {
        stats = p;
        STATS.forEach(l -> l.accept(p));
    }

    /** Forgets everything when the client leaves the server. */
    public static void clear() {
        accept(ObjectivesPayload.NONE);
    }
}
