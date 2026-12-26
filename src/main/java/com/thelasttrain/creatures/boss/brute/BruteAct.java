package com.thelasttrain.creatures.boss.brute;

import com.thelasttrain.creatures.boss.rig.Clip;
import com.thelasttrain.creatures.boss.rig.Skeleton;

/** What the Brute is doing. NONE is standing and walking. */
public enum BruteAct {
    NONE(null, 0), ROAR("roar_phase_shift", 0.75F), TELEGRAPH("charge_telegraph", 0), CHARGE("charge_run", 0), IMPACT("charge_impact", 0.02F),
    STUNNED("stunned", 0), SLAM("slam_ground", 0.96F), SWIPE("swipe_heavy", 0.58F), STAGGER("armor_break_stagger", 0), DEATH("death", 2.3F);

    public final Clip clip;
    /** Seconds until the blow lands. */
    public final float contact;

    BruteAct(String clip, float contact) {
        this.clip = clip == null ? null : Skeleton.BRUTE.clip(clip);
        this.contact = contact;
    }

    public int contactTick() {
        return Math.round(contact * 20);
    }

    public int ticks() {
        return clip == null || clip.loop ? Integer.MAX_VALUE : Math.round(clip.length * 20);
    }
}
