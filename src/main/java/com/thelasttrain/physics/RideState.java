package com.thelasttrain.physics;

import net.minecraft.world.phys.Vec3;

/** Per-entity record of riding the train. */
public final class RideState {
    /** Carriage index, or -1 when not aboard. */
    public int carriage = -1;
    /** Client only: position is dictated by the server in carriage space (other players, creatures, items). */
    public boolean remote;
    /** Remote riders: smoothed position and the newest position from the server, both carriage-local. */
    Vec3 local = Vec3.ZERO;
    Vec3 target = Vec3.ZERO;
    int steps;
    /** World position at the end of the previous tick, kept aside while vanilla code sees train-relative movement. */
    Vec3 trueOld;
    /** Set while a wall slide needs its velocity corrected after the move. */
    Vec3 slide;
    /** Server only: acknowledgement the client still owes after being placed. 0 when none. */
    int awaiting;
    /** Server only: where the newest placement put the player. */
    int placeCarriage;
    Vec3 placeLocal = Vec3.ZERO;
    int lastMoveTick;
    /** Client only: newest placement received from the server, echoed back in every move. */
    int acknowledged;

    public Vec3 remoteLocal() {
        return local;
    }
}
