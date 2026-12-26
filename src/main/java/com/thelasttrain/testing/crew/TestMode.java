package com.thelasttrain.testing.crew;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Switches of an automated session, given as system properties by tools/qa/session.py. Without them nothing in this package runs. */
public final class TestMode {
    /** "crew" or "reach" on the server; empty in a normal game. */
    public static final String SCENARIO = System.getProperty("lasttrain.scenario", "");
    /** 1 to 4 on an automated client, otherwise 0. */
    public static final int BOT = Integer.getInteger("lasttrain.crewbot", 0);
    private static final String FILE = System.getProperty("lasttrain.crew", "");
    public static final boolean CREW = SCENARIO.equals("crew") || BOT > 0;
    /** Metering can also be switched on in a normal game, for example while people play. */
    public static final boolean METER = CREW || SCENARIO.equals("reach") || Boolean.getBoolean("lasttrain.meter");

    private static JsonObject config;

    private TestMode() {}

    /** The session file: chapters, limits, chaos and the bots' plan. */
    public static JsonObject config() {
        if (config == null) {
            try {
                config = FILE.isEmpty() ? new JsonObject() : JsonParser.parseString(Files.readString(Path.of(FILE))).getAsJsonObject();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return config;
    }

    public static boolean flag(String key) {
        return config().has(key) && config().get(key).getAsBoolean();
    }

    public static int number(String key, int fallback) {
        return config().has(key) ? config().get(key).getAsInt() : fallback;
    }

    public static String text(String key, String fallback) {
        return config().has(key) ? config().get(key).getAsString() : fallback;
    }
}
