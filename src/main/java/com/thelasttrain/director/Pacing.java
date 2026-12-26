package com.thelasttrain.director;

/**
 * Decides how hard the adventure may push right now. It knows nothing about the game: it is told once a second how the crew is doing and
 * about every hit in between, and moves through calm, rising, peak and recovery. A fight is always followed by recovery.
 */
public final class Pacing {
    public enum Phase { CALM, RISING, PEAK, RECOVERY }

    /**
     * The crew at one moment.
     *
     * @param health average share of health, 0 to 1
     * @param hull average state of the train, 0 to 1
     * @param ammo packs of ammunition per player
     * @param hostiles creatures close to a player or the train
     * @param sequence a scripted big moment is running
     * @param restores times this chapter has been restored
     */
    public record Crew(int players, int down, double health, double hull, double ammo, int hostiles, boolean sequence, int restores) {}

    private double heat;
    private Phase phase = Phase.CALM;
    private double inPhase;
    private double fought;
    private double sinceDown = 9999;

    /** A player lost {@code share} of their health. */
    public void hurt(double share) {
        heat = Math.min(1, heat + share * 0.5);
    }

    public void down() {
        heat = Math.min(1, heat + 0.35);
        sinceDown = 0;
    }

    public void kill() {
        heat = Math.min(1, heat + 0.03);
    }

    public void trainHit(double amount) {
        heat = Math.min(1, heat + Math.min(0.15, amount * 0.4));
    }

    /** @param recovery shortest quiet time after a fight, in seconds */
    public void update(double seconds, Crew crew, double recovery) {
        inPhase += seconds;
        sinceDown += seconds;
        double pull = Math.min(0.85, crew.hostiles() * 0.07 + crew.down() * 0.2);
        heat += pull > heat ? (pull - heat) * Math.min(1, 0.25 * seconds) : -Math.min(heat - pull, 0.03 * seconds);
        boolean fighting = crew.sequence() || heat > 0.25 || crew.hostiles() >= 3;
        fought = fighting ? fought + seconds : fought;
        switch (phase) {
            case CALM -> {
                if (fighting) {
                    to(Phase.RISING);
                }
            }
            case RISING, PEAK -> {
                if (!fighting) {
                    to(fought >= 12 || phase == Phase.PEAK ? Phase.RECOVERY : Phase.CALM);
                    fought = 0;
                } else if (phase == Phase.RISING && heat > 0.65) {
                    to(Phase.PEAK);
                } else if (phase == Phase.PEAK && heat < 0.4 && inPhase > 8) {
                    to(Phase.RISING);
                }
            }
            case RECOVERY -> {
                boolean fit = crew.health() > 0.5 && crew.down() == 0 && crew.hostiles() < 2;
                if (crew.sequence() || heat > 0.5) {
                    to(Phase.RISING);
                } else if (inPhase >= recovery && fit || inPhase >= recovery * 2 + 10) {
                    to(Phase.CALM);
                }
            }
        }
    }

    private void to(Phase next) {
        phase = next;
        inPhase = 0;
    }

    /** How many creatures of a scripted wave to send, as a share of its count: fewer for small, hurt or failing crews. */
    public double waveScale(Crew crew) {
        double base = switch (crew.players()) {
            case 0, 1 -> 0.6;
            case 2 -> 0.75;
            case 3 -> 0.9;
            default -> 1;
        };
        double mood = 1;
        if (crew.health() < 0.45) {
            mood -= 0.15;
        }
        if (crew.down() > 0 || sinceDown < 60) {
            mood -= 0.12;
        }
        if (crew.ammo() < 0.5) {
            mood -= 0.1;
        }
        if (crew.hull() < 0.35) {
            mood -= 0.08;
        }
        mood -= Math.min(0.3, crew.restores() * 0.12);
        if (mood == 1 && crew.health() > 0.85 && crew.ammo() > 1.5 && sinceDown > 180) {
            mood = 1.15;
        }
        return Math.clamp(base * mood, 0.5, 1.2);
    }

    /** True when an unscripted fight may begin: calm for {@code calm} seconds and nobody in trouble. */
    public boolean mayFight(Crew crew, double calm) {
        return phase == Phase.CALM && inPhase >= calm && !crew.sequence() && crew.down() == 0 && crew.health() > 0.55;
    }

    /** Creaks, distant screams and lightning may happen whenever nothing big is going on. */
    public boolean mayUnsettle(Crew crew) {
        return !crew.sequence() && (phase == Phase.CALM || phase == Phase.RECOVERY) && inPhase >= 6;
    }

    public Phase phase() {
        return phase;
    }

    public double secondsInPhase() {
        return inPhase;
    }

    /** 0 to 1. */
    public double intensity() {
        return heat;
    }

    void restore(String name, double seconds, double intensity) {
        phase = Phase.valueOf(name);
        inPhase = seconds;
        heat = intensity;
        fought = 0;
        sinceDown = 9999;
    }
}
