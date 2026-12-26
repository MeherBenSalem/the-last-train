package com.thelasttrain.environment.client;

import com.thelasttrain.environment.EnvironmentState;
import java.util.List;

/** Which stretches of the line have fallen, so that track and bridge models are not drawn there. */
public final class FallenTrack {
    private static volatile List<EnvironmentState.Gap> gaps = List.of();

    private FallenTrack() {}

    static void set(List<EnvironmentState.Gap> now) {
        gaps = List.copyOf(now);
    }

    /** True when the track at arc length {@code s} of the main route has fallen. */
    public static boolean gone(double s) {
        for (EnvironmentState.Gap g : gaps) {
            if (s >= g.from() && s <= g.to()) {
                return true;
            }
        }
        return false;
    }
}
