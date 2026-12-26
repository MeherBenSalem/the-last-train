package com.thelasttrain.combat;

/** Pipe, wrench or crowbar. Blows are resolved in {@link Brawl}. */
public final class MeleeWeapon extends Equipment {
    MeleeWeapon(Properties properties) {
        super(properties);
    }

    public Tuning.Melee stats() {
        return Tuning.melee(id());
    }
}
