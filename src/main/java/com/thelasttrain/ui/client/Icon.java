package com.thelasttrain.ui.client;

/** Glyphs of last_icons.ttf, drawn by tools/modelkit/ui/typeface.py. */
enum Icon {
    WARNING, FUEL, TEMPERATURE, BATTERY, BRAKE, POWER, WRENCH, MEDICAL, DOWNED, RADIO, CAMERA, LOCK, KEY, CHECK, MARKER, DOOR, ENGINE, SPEED,
    LOCOMOTIVE, CAR_ENGINEERING, CAR_LIVING, CAR_DEFENSIVE, AMMO, EYE, SKULL, COOLANT, UP, HORN, LIGHT, MOUSE_LEFT, MOUSE_RIGHT, MOUSE_WHEEL,
    RECORD, SHIELD, CLOCK, PERSON, PLAY, PAUSE;

    static final Icon[] CARRIAGES = {LOCOMOTIVE, CAR_ENGINEERING, CAR_LIVING, CAR_DEFENSIVE};

    final String text = String.valueOf((char) (0xE000 + ordinal()));
}
