package com.thelasttrain.ui.client;

import com.thelasttrain.ui.StoryPayloads;

/** Hands story moments from the server to the layers that show them. */
public final class StoryClient {
    private StoryClient() {}

    public static void accept(StoryPayloads.Morse p) {
        MorseLayer.show(p);
    }

    public static void accept(StoryPayloads.Note p) {
        NoteLayer.show(p);
    }
}
