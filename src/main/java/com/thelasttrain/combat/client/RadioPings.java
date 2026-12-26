package com.thelasttrain.combat.client;

import com.thelasttrain.combat.net.PingPayload;
import java.util.ArrayList;
import java.util.List;

/** Places marked over the radio, until they expire. One per speaker. */
public final class RadioPings {
    static final class Ping {
        final PingPayload info;
        int age;

        Ping(PingPayload info) {
            this.info = info;
        }
    }

    private static final List<Ping> ALL = new ArrayList<>();

    private RadioPings() {}

    static void add(PingPayload p) {
        ALL.removeIf(o -> o.info.player().equals(p.player()));
        ALL.add(new Ping(p));
    }

    static void tick() {
        ALL.removeIf(p -> ++p.age > p.info.ticks());
    }

    static List<Ping> all() {
        return ALL;
    }

    static void clear() {
        ALL.clear();
    }
}
