package com.thelasttrain.core;

import com.google.gson.JsonObject;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Named things a chapter file can make happen. The vocabulary is listed in docs/MISSIONS.md section 3. */
public final class ActionRegistry {
    @FunctionalInterface
    public interface Action {
        void run(MissionContext context, JsonObject params);
    }

    private static final Map<String, Action> ACTIONS = new ConcurrentHashMap<>();

    private ActionRegistry() {}

    public static void register(String id, Action action) {
        if (ACTIONS.putIfAbsent(id, action) != null) {
            throw new IllegalStateException("Mission action registered twice: " + id);
        }
    }

    public static void run(String id, MissionContext context, JsonObject params) {
        Action action = ACTIONS.get(id);
        if (action == null) {
            throw new IllegalArgumentException("Unknown mission action: " + id);
        }
        action.run(context, params);
    }

    public static Set<String> ids() {
        return Set.copyOf(ACTIONS.keySet());
    }
}
