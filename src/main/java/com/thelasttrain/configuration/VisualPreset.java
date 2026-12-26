package com.thelasttrain.configuration;

/** A named quality level. Each value applies unless the player overrides that one setting. */
public enum VisualPreset {
    PERFORMANCE(1200, 50, 64, 0, 40, false, false),
    CINEMATIC(4000, 100, 112, 1, 80, true, true),
    ULTRA(9000, 150, 176, 2, 144, true, true);

    final int particleBudget;
    final int particleDensity;
    final int effectDistance;
    final int volumetrics;
    final int detailDistance;
    final boolean lightShafts;
    final boolean screenEffects;

    VisualPreset(int particleBudget, int particleDensity, int effectDistance, int volumetrics, int detailDistance, boolean lightShafts,
        boolean screenEffects) {
        this.particleBudget = particleBudget;
        this.particleDensity = particleDensity;
        this.effectDistance = effectDistance;
        this.volumetrics = volumetrics;
        this.detailDistance = detailDistance;
        this.lightShafts = lightShafts;
        this.screenEffects = screenEffects;
    }
}
