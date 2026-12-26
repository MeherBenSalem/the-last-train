package com.thelasttrain.core;

import com.google.gson.JsonObject;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Named questions a chapter file can wait on. Conditions are polled, so they must be cheap and free of side effects. */
public final class ConditionRegistry {
    @FunctionalInterface
    public interface Condition {
        boolean test(MissionContext context, JsonObject params);
    }

    private static final Map<String, Condition> CONDITIONS = new ConcurrentHashMap<>();

    private ConditionRegistry() {}

    public static void register(String id, Condition condition) {
        if (CONDITIONS.putIfAbsent(id, condition) != null) {
            throw new IllegalStateException("Mission condition registered twice: " + id);
        }
    }

    public static boolean test(String id, MissionContext context, JsonObject params) {
        Condition condition = CONDITIONS.get(id);
        if (condition == null) {
            throw new IllegalArgumentException("Unknown mission condition: " + id);
        }
        return condition.test(context, params);
    }

    public static Set<String> ids() {
        return Set.copyOf(CONDITIONS.keySet());
    }
}
