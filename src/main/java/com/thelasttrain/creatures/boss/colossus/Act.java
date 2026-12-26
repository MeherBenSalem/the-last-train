package com.thelasttrain.creatures.boss.colossus;

import com.thelasttrain.creatures.boss.rig.Clip;
import com.thelasttrain.creatures.boss.rig.Skeleton;

/** What the Colossus is doing on top of standing, running or crawling. Each act plays one clip from its beginning. */
public enum Act {
    NONE(null, 0),
    EMERGE("emerge_hangar", 0),
    ROAR("roar_shockwave", 1.0F),
    /** The siege arm comes down on a carriage to its left. */
    SLAM("slam_locomotive", 1.70F),
    /** The blades sweep across to its right: over a roof, or through a stone arch. */
    SWIPE("smash_structure", 1.20F),
    /** Holds on to a carriage; the clip repeats until the act changes. */
    GRAPPLE("grapple_carriage", 1.0F),
    LEAP("leap_over_track", 1.72F),
    FLINCH("weakpoint_flinch", 0),
    /** In the tunnel: the great arm lies on the last carriage. Has no clip, the arm is only guided. */
    GRIP(null, 0.7F),
    SEVER("sever_retreat_tunnel", 0.85F);

    public final Clip clip;
    /** Seconds after the start at which the blow lands, the hand closes or the feet touch down. */
    public final float contact;

    Act(String clip, float contact) {
        this.clip = clip == null ? null : Skeleton.COLOSSUS.clip(clip);
        this.contact = contact;
    }

    public int contactTick() {
        return Math.round(contact * 20);
    }

    /** Ticks until the act ends by itself; acts that hold return a very large number. */
    public int ticks() {
        return this == GRAPPLE || this == GRIP || this == NONE ? Integer.MAX_VALUE : Math.round(clip.length * 20);
    }
}
