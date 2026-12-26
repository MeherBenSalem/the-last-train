package com.thelasttrain.rendering.train.client;

import com.thelasttrain.railway.RailRoute;
import net.minecraft.util.Mth;

/** How much snow lies on the train and the track. It settles on the way up to the pass and is gone again at the coast. */
final class Snow {
    private Snow() {}

    static float at(RailRoute route, double s) {
        if (route == null || s < 6550 || s > 7300 || !route.id().equals("main")) {
            return 0;
        }
        return (float) (Mth.smoothstep(Mth.clamp((s - 6550) / 130, 0, 1)) * (1 - Mth.smoothstep(Mth.clamp((s - 7180) / 120, 0, 1))));
    }
}
