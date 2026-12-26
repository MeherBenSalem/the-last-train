package com.thelasttrain.combat.client;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.Util;

/** What each player is doing with the held item, for the animations of both views. */
public final class HeldActions {
    /** @param at {@link Util#getMillis} when it started */
    public record Action(String name, long at) {
        public float seconds() {
            return (Util.getMillis() - at) / 1000F;
        }
    }

    private static final Map<Integer, Action> NOW = new HashMap<>();
    private static final Set<Integer> AIMING = new HashSet<>();
    private static final Map<Integer, Long> FIRED = new HashMap<>();

    private HeldActions() {}

    /** Starts an action such as "reload" or "swing_a". An empty name stops the current one. */
    public static void start(int entity, String name) {
        if (name.isEmpty()) {
            NOW.remove(entity);
        } else {
            NOW.put(entity, new Action(name, Util.getMillis()));
            if (name.equals("fire")) {
                FIRED.put(entity, Util.getMillis());
            }
        }
    }

    @Nullable
    public static Action of(int entity) {
        return NOW.get(entity);
    }

    static void aim(int entity, boolean on) {
        if (on) {
            AIMING.add(entity);
        } else {
            AIMING.remove(entity);
        }
    }

    public static boolean aiming(int entity) {
        return AIMING.contains(entity);
    }

    static boolean firedWithin(int entity, float seconds) {
        return Util.getMillis() - FIRED.getOrDefault(entity, -1_000_000L) < seconds * 1000;
    }

    static void clear() {
        FIRED.clear();
        AIMING.clear();
        NOW.clear();
    }
}
