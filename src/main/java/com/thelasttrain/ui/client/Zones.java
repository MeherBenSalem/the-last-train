package com.thelasttrain.ui.client;

import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;

/** Where text was drawn in the last frame, so that markers for places in the world, which lie underneath, can step out of its way. */
final class Zones {
    record Zone(float x0, float y0, float x1, float y1) {
        boolean covers(float x, float y, float pad) {
            return x > x0 - pad && x < x1 + pad && y > y0 - pad && y < y1 + pad;
        }
    }

    private static List<Zone> last = List.of();
    private static List<Zone> now = new ArrayList<>();

    private Zones() {}

    static void next() {
        last = now;
        now = new ArrayList<>();
    }

    static void claim(float x0, float y0, float x1, float y1) {
        now.add(new Zone(x0, y0, x1, y1));
    }

    @Nullable
    static Zone at(float x, float y, float pad) {
        for (Zone z : last) {
            if (z.covers(x, y, pad)) {
                return z;
            }
        }
        return null;
    }
}
