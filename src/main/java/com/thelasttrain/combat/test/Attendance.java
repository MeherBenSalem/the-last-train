package com.thelasttrain.combat.test;

import com.thelasttrain.LastTrain;
import net.minecraft.server.MinecraftServer;

/** Ends a test whose clients crashed, so that it does not keep the machine's only game slot until it times out. */
final class Attendance {
    private static boolean complete;
    private static int missing;

    private Attendance() {}

    /** Call every tick. A client may be away for ten seconds, which is enough to reconnect. */
    static void check(MinecraftServer server, int expected) {
        int here = server.getPlayerList().getPlayerCount();
        complete |= here >= expected;
        missing = here < expected && (complete || here == 0 && missing > 0) ? missing + 1 : 0;
        if (missing == 200) {
            LastTrain.LOG.error("SCENARIO failed: {} of {} clients are connected", here, expected);
            server.halt(false);
        }
    }
}
