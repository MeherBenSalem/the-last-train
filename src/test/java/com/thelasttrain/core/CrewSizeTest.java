package com.thelasttrain.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class CrewSizeTest {
    @Test
    void upToFourPlayersPlayTheNormalAdventure() {
        for (int players = 1; players <= 4; players++) {
            assertEquals(1, CrewSize.factor(players));
            assertEquals(5, CrewSize.scale(players, 5));
        }
    }

    @Test
    void fiveMeetMoreCreaturesButSingleOnesStaySingle() {
        assertEquals(1.25, CrewSize.factor(5));
        assertEquals(0, CrewSize.scale(5, 0));
        assertEquals(1, CrewSize.scale(5, 1));
        assertEquals(3, CrewSize.scale(5, 2));
        assertEquals(5, CrewSize.scale(5, 4));
        assertEquals(6, CrewSize.scale(5, 5));
        assertEquals(8, CrewSize.scale(5, 6));
    }

    @Test
    void neverMoreThanForFive() {
        assertEquals(CrewSize.factor(5), CrewSize.factor(9));
    }
}
