package com.thelasttrain.configuration;

/** The five mixes a player can set separately. They multiply with Minecraft's own master volume. */
public enum VolumeChannel {
    DIALOGUE(100),
    AMBIENCE(80),
    MUSIC(75),
    EFFECTS(100),
    TRAIN(85);

    final int defaultPercent;

    VolumeChannel(int defaultPercent) {
        this.defaultPercent = defaultPercent;
    }

    public String key() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
