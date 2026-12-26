package com.thelasttrain.narrative;

/**
 * One transmission from lasttrain/narrative/radio_lines.json.
 *
 * @param degradation 0 is clear speech, 1 is mostly noise
 */
public record RadioLine(String id, String speaker, String text, String mood, float degradation) {
    public String sound() {
        return "radio.vo." + id;
    }
}
