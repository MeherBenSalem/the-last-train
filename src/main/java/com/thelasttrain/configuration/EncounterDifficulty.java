package com.thelasttrain.configuration;

/** Multipliers the director, creatures and combat apply to their own base numbers. */
public enum EncounterDifficulty {
    STORY(0.7F, 0.75F, 0.7F),
    NORMAL(1, 1, 1),
    HARD(1.3F, 1.2F, 1.3F);

    /** Creatures per encounter. */
    public final float count;
    public final float health;
    /** Damage creatures deal to players and the train. */
    public final float damage;

    EncounterDifficulty(float count, float health, float damage) {
        this.count = count;
        this.health = health;
        this.damage = damage;
    }
}
