package com.thelasttrain.creatures.boss.brute;

import com.thelasttrain.creatures.boss.BossData;

/** The numbers of {@code bosses/brute.json}. Speeds are metres per second, times seconds, distances blocks. */
public record BruteTuning(double health, double healthPerPlayer, Plates plates, Share share, Walk walk, Charge charge, Slam slam, Swipe swipe, Smash smash,
                          double phase2Health, double phase3Health, double corpseSeconds) {
    public static final BruteTuning GET = BossData.load("brute", BruteTuning.class);

    public record Plates(double armorLeft, double armorRight, double armorChest) {
        public double of(Plate p) {
            return switch (p) {
                case LEFT -> armorLeft;
                case RIGHT -> armorRight;
                case CHEST -> armorChest;
            };
        }
    }

    /** Share of a weapon's damage that counts, by where it hits. {@code other} is for harm that is not from a weapon. */
    public record Share(float body, float head, float wound, float core, float stunned, float other) {}

    /** @param turn degrees per tick */
    public record Walk(double speed, double angrySpeed, float turn) {}

    /**
     * @param turn degrees per tick while it runs
     * @param lock seconds before the start from which it no longer aims
     * @param stunnedBare stun after hitting a wall without the shoulder plate
     * @param chain charges in a row once the chest plate is gone
     */
    public record Charge(double minRange, double maxRange, double speed, float turn, double telegraph, double lock, double length, double pauseMin,
                         double pauseMax, float damage, double push, float trainDamage, double stunned, double stunnedBare, int chain) {}

    /** @param direct distance within which the fist itself hits; further out it is the ring, which can be jumped */
    public record Slam(double range, double pause, double direct, float damage, float ringDamage, double ringRadius, double bareRadius, double ringSeconds,
                       double ringLift) {}

    /** @param barePause pause once the shield no longer weighs the arm down */
    /**
     * @param closeIn   seconds it tries to come within reach before it slams instead
     * @param afterSlam seconds of rest between the end of a slam and a swipe, so that nobody is struck twice without a chance to get away
     */
    public record Swipe(double range, double arc, double pause, double barePause, float damage, double push, double closeIn, double afterSlam) {}

    /** @param pillar most blocks in a horizontal cut of something it can run through; anything thicker is a wall */
    public record Smash(int pillar, int height, float hardest, double slow) {}
}
