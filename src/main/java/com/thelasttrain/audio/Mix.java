package com.thelasttrain.audio;

import java.util.Set;

/** Pure mixer math, also used by the standalone regression test. */
public final class Mix {
    private Mix() {}
    public static final int BAR=75; // 64 BPM, four quarter notes at 20 ticks/sec
    public static final Set<String> STATES=Set.of("depot","explore","suspense","forest","combat",
            "chase","boss_1","boss_2","ending","credits","off");

    public static String state(String raw) {
        String name=raw.startsWith("music.") ? raw.substring(6) : raw;
        return switch (name) {
            case "exploration" -> "explore";
            case "boss" -> "boss_1";
            case "none", "silence" -> "off";
            default -> name;
        };
    }

    public static String score(String state,double s) {
        if (state.equals("boss_1") && s>=5150 && s<6280) return "boss_2";
        if (state.equals("suspense") && s<180) return "depot";
        if ((state.equals("explore") || state.equals("suspense")) && s>=1170 && s<2120) return "forest";
        return state;
    }

    public static String zone(double s, boolean underground) {
        if (s<320) return "depot";
        if (s<1170) return s<540 || s>=730 ? "city" : "city_fire";
        if (s<2120) return s<1310 || s>=1820 ? "forest_night" : "forest_dread";
        if (s<2800) return underground ? "lab" : "military";
        if (s<4450) return s>=3000 && s<3330 ? "toxic" : "valley";
        if (s<4600) return "evac";
        if (s<5850) return "valley";
        return s<6280 ? "tunnel" : "sunrise";
    }

    public static boolean footfall(String id) {
        return switch(id) {
            case "infected.step","runner.step","crawler.step","stalker.step" -> true;
            default -> false;
        };
    }

    public static boolean crowd(String id) {
        return id.startsWith("infected.") || id.startsWith("runner.") || id.startsWith("crawler.") || id.startsWith("stalker.");
    }

    public static boolean admit(String id,int footsteps,int creatures) {
        // Keep six slots for weapons and feedback even if fourteen mobs animate together.
        return !crowd(id) || (creatures<12 && (!footfall(id) || footsteps<4));
    }

    public static float clip(double v) { return (float)Math.max(0,Math.min(1,v)); }

    public static float weight(float position,int index) {
        double delta=Math.abs(position-index);
        return delta>=1 ? 0 : (float)Math.cos(Math.PI*.5*delta);
    }

    public static float approach(float value,float target,float step) {
        return value+Math.max(-step,Math.min(step,target-value));
    }
}
