package com.thelasttrain.audio;

/** Shared with the optional voice worker. Never access client or world state on that worker. */
public final class RadioReception {
    private RadioReception() {}
    public static volatile boolean enabled;
}
