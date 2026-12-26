package com.thelasttrain.creatures.boss.colossus;

import com.thelasttrain.creatures.boss.BossData;
import java.util.List;

/**
 * The numbers of {@code bosses/colossus.json}. Speeds are metres per second, times seconds, distances blocks.
 *
 * @param healthPerPlayer share of health added for each player after the first
 * @param closedShare share of damage a weak point takes while it is not laid open
 * @param hullFloor the Colossus never brings a hull below this
 */
public record ColossusTuning(Motion motion, Gait gait, double healthPerPlayer, Health health, Health weakRadius, float closedShare, Slam slam, Swipe swipe, Grapple grapple,
                             Stagger stagger, Tunnel tunnel, float hullFloor, float roarEvery, Crush crush, Marks marks, float clawSeconds) {
    public static final ColossusTuning GET = BossData.load("colossus", ColossusTuning.class);

    /**
     * @param cruiseSide distance from the track while it runs along
     * @param catchUpSpeed how much faster than the train it can be
     * @param enterBehind blocks behind the last carriage where it comes into sight
     * @param stepUp how far above the rails it looks for ground
     */
    public record Motion(double cruiseSide, double attackSide, double grappleSide, double swipeSide, double catchUpSpeed, double catchUpAcceleration,
                         double sideSpeed, double sideAcceleration, double topSpeed, double enterBehind, double dropBack, double stepUp, double stepDown) {}

    /** @param stridePerSpeed blocks added to a stride for each metre per second */
    public record Gait(double strideMin, double stridePerSpeed, double strideMax, double stance, double footSide, double footLift, double handFrom,
                       double handTo, double handAhead, double handSide, double handHeight) {
        public double stride(double metresPerSecond) {
            return Math.clamp(strideMin + stridePerSpeed * metresPerSecond, strideMin, strideMax);
        }
    }

    /** One number for each weak point. */
    public record Health(double wpShoulderL, double wpShoulderR, double wpChest, double wpForearm) {
        public double of(WeakPoint w) {
            return switch (w) {
                case SHOULDER_L -> wpShoulderL;
                case SHOULDER_R -> wpShoulderR;
                case CHEST -> wpChest;
                case FOREARM -> wpForearm;
            };
        }
    }

    public record Slam(double pauseMin, double pauseMax, double woundedPause, double radius, float playerDamage, float hullDamage, float windowDamage,
                       float panelDamage, double slowTo, double slowSeconds, double roofWarning) {}

    /** @param length blocks of roof that the blades sweep */
    public record Swipe(double pauseMin, double pauseMax, double length, float playerDamage, float hullDamage) {}

    public record Grapple(int carriage, double speedCap, double capSeconds, double seconds, float panelDamage, float hullDamage, int crawlers,
                          int crawlerCap, double crawlerInterval, float boostNeeded) {}

    public record Stagger(double seconds, double volleySeconds, double volleyDropBack) {}

    /**
     * @param gap distance it keeps behind the last carriage while crawling
     * @param arm distance from its middle to its outstretched hand
     * @param grabAfter how far the locomotive is past the mouth when it first reaches for the train
     * @param lastLunge distance before the blast door closes at which it grabs the train a last time
     */
    public record Tunnel(double gap, double arm, double grabAfter, double seconds, double speedCap, float playerDamage, float hullDamage,
                         double lastLunge, double crawlBefore) {}

    public record Crush(int blocksPerTick, float hardest) {}

    /** Anchors that start each phase, and places on the line where it tears down an arch. */
    public record Marks(String phase2, String phase3, String tunnel, String door, List<Double> arches) {}
}
