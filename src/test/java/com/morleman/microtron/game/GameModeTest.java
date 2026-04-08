package com.morleman.microtron.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("GameMode Enum Tests")
class GameModeTest {

    @Test
    @DisplayName("Should have SINGLEPLAYER mode")
    void testSingleplayerMode() {
        GameMode mode = GameMode.SINGLEPLAYER;
        assertNotNull(mode);
        assertEquals("SINGLEPLAYER", mode.name());
    }

    @Test
    @DisplayName("Should have MULTIPLAYER mode")
    void testMultiplayerMode() {
        GameMode mode = GameMode.MULTIPLAYER;
        assertNotNull(mode);
        assertEquals("MULTIPLAYER", mode.name());
    }

    @Test
    @DisplayName("Should have exactly 2 game modes")
    void testGameModeCount() {
        GameMode[] modes = GameMode.values();
        assertEquals(2, modes.length);
    }

    @Test
    @DisplayName("Game modes should be distinct")
    void testGameModesDistinct() {
        GameMode single = GameMode.SINGLEPLAYER;
        GameMode multi = GameMode.MULTIPLAYER;
        
        assertNotEquals(single, multi);
        assertFalse(single.equals(multi));
    }

    @Test
    @DisplayName("Should be able to iterate over all game modes")
    void testIterateGameModes() {
        GameMode[] modes = GameMode.values();
        
        boolean hasSingleplayer = false;
        boolean hasMultiplayer = false;
        
        for (GameMode mode : modes) {
            if (mode == GameMode.SINGLEPLAYER) {
                hasSingleplayer = true;
            } else if (mode == GameMode.MULTIPLAYER) {
                hasMultiplayer = true;
            }
        }
        
        assertTrue(hasSingleplayer);
        assertTrue(hasMultiplayer);
    }

    @Test
    @DisplayName("GameMode.valueOf should work for valid names")
    void testValueOf() {
        assertEquals(GameMode.SINGLEPLAYER, GameMode.valueOf("SINGLEPLAYER"));
        assertEquals(GameMode.MULTIPLAYER, GameMode.valueOf("MULTIPLAYER"));
    }

    @Test
    @DisplayName("GameMode.valueOf should throw exception for invalid names")
    void testValueOfInvalid() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
            () -> GameMode.valueOf("INVALID_MODE"));
        assertNotNull(ex);
    }
}
