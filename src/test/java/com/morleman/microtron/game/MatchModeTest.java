package com.morleman.microtron.game;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("MatchMode Enum Tests")
class MatchModeTest {

    @Test
    @DisplayName("SOLO_SURVIVAL should be singleplayer with no respawn, no timer, no kill target")
    void testSoloSurvival() {
        MatchMode mode = MatchMode.SOLO_SURVIVAL;
        
        assertEquals(GameMode.SINGLEPLAYER, mode.getCategory());
        assertFalse(mode.usesRespawn());
        assertFalse(mode.usesTimer());
        assertFalse(mode.usesKillTarget());
    }

    @Test
    @DisplayName("MULTIPLAYER_LAST_SURVIVOR should be FFA with no respawn, no timer, no kill target")
    void testMultiplayerLastSurvivor() {
        MatchMode mode = MatchMode.MULTIPLAYER_LAST_SURVIVOR;
        
        assertEquals(GameMode.MULTIPLAYER, mode.getCategory());
        assertFalse(mode.usesRespawn());
        assertFalse(mode.usesTimer());
        assertFalse(mode.usesKillTarget());
    }

    @Test
    @DisplayName("MULTIPLAYER_TIMED should have respawn and timer")
    void testMultiplayerTimed() {
        MatchMode mode = MatchMode.MULTIPLAYER_TIMED;
        
        assertEquals(GameMode.MULTIPLAYER, mode.getCategory());
        assertTrue(mode.usesRespawn());
        assertTrue(mode.usesTimer());
        assertFalse(mode.usesKillTarget());
    }

    @Test
    @DisplayName("MULTIPLAYER_KILLS should have respawn and kill target")
    void testMultiplayerKills() {
        MatchMode mode = MatchMode.MULTIPLAYER_KILLS;
        
        assertEquals(GameMode.MULTIPLAYER, mode.getCategory());
        assertTrue(mode.usesRespawn());
        assertFalse(mode.usesTimer());
        assertTrue(mode.usesKillTarget());
    }

    @Test
    @DisplayName("Should have exactly 4 match modes")
    void testMatchModeCount() {
        MatchMode[] modes = MatchMode.values();
        assertEquals(4, modes.length);
    }

    @Test
    @DisplayName("All multiplayer modes should use MULTIPLAYER category except SOLO_SURVIVAL")
    void testMultiplayerModes() {
        for (MatchMode mode : MatchMode.values()) {
            if (mode == MatchMode.SOLO_SURVIVAL) {
                assertEquals(GameMode.SINGLEPLAYER, mode.getCategory());
            } else {
                assertEquals(GameMode.MULTIPLAYER, mode.getCategory());
            }
        }
    }

    @Test
    @DisplayName("Modes using respawn should be multiplayer only")
    void testRespawnModes() {
        MatchMode[] respawnModes = {
            MatchMode.MULTIPLAYER_TIMED,
            MatchMode.MULTIPLAYER_KILLS
        };
        
        for (MatchMode mode : respawnModes) {
            assertTrue(mode.usesRespawn());
            assertEquals(GameMode.MULTIPLAYER, mode.getCategory());
        }
    }

    @Test
    @DisplayName("Survival modes should not use respawn")
    void testSurvivalModes() {
        MatchMode[] survivalModes = {
            MatchMode.SOLO_SURVIVAL,
            MatchMode.MULTIPLAYER_LAST_SURVIVOR
        };
        
        for (MatchMode mode : survivalModes) {
            assertFalse(mode.usesRespawn());
        }
    }

    @Test
    @DisplayName("Only one mode should use timer")
    void testTimerMode() {
        int timerModeCount = 0;
        for (MatchMode mode : MatchMode.values()) {
            if (mode.usesTimer()) {
                timerModeCount++;
                assertEquals(MatchMode.MULTIPLAYER_TIMED, mode);
            }
        }
        assertEquals(1, timerModeCount);
    }

    @Test
    @DisplayName("Only one mode should use kill target")
    void testKillTargetMode() {
        int killTargetCount = 0;
        for (MatchMode mode : MatchMode.values()) {
            if (mode.usesKillTarget()) {
                killTargetCount++;
                assertEquals(MatchMode.MULTIPLAYER_KILLS, mode);
            }
        }
        assertEquals(1, killTargetCount);
    }

    @Test
    @DisplayName("MatchMode.valueOf should work for valid names")
    void testValueOf() {
        assertEquals(MatchMode.SOLO_SURVIVAL, MatchMode.valueOf("SOLO_SURVIVAL"));
        assertEquals(MatchMode.MULTIPLAYER_LAST_SURVIVOR, MatchMode.valueOf("MULTIPLAYER_LAST_SURVIVOR"));
        assertEquals(MatchMode.MULTIPLAYER_TIMED, MatchMode.valueOf("MULTIPLAYER_TIMED"));
        assertEquals(MatchMode.MULTIPLAYER_KILLS, MatchMode.valueOf("MULTIPLAYER_KILLS"));
    }
}
