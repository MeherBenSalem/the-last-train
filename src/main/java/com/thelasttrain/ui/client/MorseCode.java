package com.thelasttrain.ui.client;

import java.util.ArrayList;
import java.util.List;

/**
 * A message as International Morse Code with a time for every mark and letter. The first and the last word are sent slowly, as by a hand; between
 * them the sender hurries, so that the whole message fits the time it has.
 */
final class MorseCode {
    /** One dot or dash: when it sounds, in seconds, and where it stands on the strip, in units (one unit is one dot). */
    record Mark(float from, float to, float x0, float x1) {}

    private static final String LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
    private static final String[] CODES = {".-", "-...", "-.-.", "-..", ".", "..-.", "--.", "....", "..", ".---", "-.-", ".-..", "--", "-.", "---", ".--.",
        "--.-", ".-.", "...", "-", "..-", "...-", ".--", "-..-", "-.--", "--..", "-----", ".----", "..---", "...--", "....-", ".....", "-....", "--...", "---..",
        "----."};
    private static final float SLOW = 2.6F;

    final String text;
    final List<Mark> marks = new ArrayList<>();
    /** For every character of the text: when it has arrived, and the middle of its marks on the strip. */
    final float[] arrives;
    final float[] middle;
    final float seconds;
    /** Where the slow last word begins. */
    final int last;
    private final List<float[]> knots = new ArrayList<>();
    private final float slowUnit;

    MorseCode(String text, float seconds) {
        this.text = text;
        this.seconds = seconds;
        arrives = new float[text.length()];
        middle = new float[text.length()];
        last = text.lastIndexOf(' ') + 1;
        int first = text.indexOf(' ') < 0 ? text.length() : text.indexOf(' ');
        float weighted = 0;
        for (int i = 0; i < text.length(); i++) {
            weighted += units(i) * (i < first || i >= last ? SLOW : 1);
        }
        float unit = seconds / Math.max(1, weighted);
        slowUnit = unit * SLOW;
        float t = 0;
        float x = 0;
        knots.add(new float[] {0, 0});
        for (int i = 0; i < text.length(); i++) {
            float rate = i < first || i >= last ? slowUnit : unit;
            String code = code(text.charAt(i));
            float begin = x;
            float at = t;
            float end = x;
            for (int k = 0; k < code.length(); k++) {
                int length = code.charAt(k) == '-' ? 3 : 1;
                marks.add(new Mark(at, at + length * rate, end, end + length));
                at += (length + 1) * rate;
                end += length + 1;
            }
            arrives[i] = code.isEmpty() ? t : at - rate;
            middle[i] = code.isEmpty() ? Float.NaN : (begin + end - 1) / 2;
            t += units(i) * rate;
            x += units(i);
            knots.add(new float[] {t, x});
        }
    }

    private static String code(char c) {
        int i = LETTERS.indexOf(c);
        return i < 0 ? "" : CODES[i];
    }

    /** Length of a character with the silence after it: three units after a letter, four more for a space or another sign. */
    private int units(int i) {
        String code = code(text.charAt(i));
        if (code.isEmpty()) {
            return text.charAt(i) == ' ' ? 4 : 2;
        }
        int n = 2;
        for (int k = 0; k < code.length(); k++) {
            n += code.charAt(k) == '-' ? 4 : 2;
        }
        return n;
    }

    /** The place on the strip that is written at this time. Before and after the message the strip runs on slowly. */
    float place(float t) {
        if (t <= 0) {
            return t / slowUnit;
        }
        for (int i = 1; i < knots.size(); i++) {
            float[] b = knots.get(i);
            if (t <= b[0]) {
                float[] a = knots.get(i - 1);
                return a[1] + (b[1] - a[1]) * (t - a[0]) / Math.max(1.0E-5F, b[0] - a[0]);
            }
        }
        float[] end = knots.getLast();
        return end[1] + (t - end[0]) / slowUnit;
    }
}
