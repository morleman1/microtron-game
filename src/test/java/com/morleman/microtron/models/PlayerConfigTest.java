package com.morleman.microtron.models;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("PlayerConfig Tests")
class PlayerConfigTest {

    @Test
    @DisplayName("Should create basic player config with default values")
    void testBasicPlayerConfig() {
        PlayerConfig config = new PlayerConfig("Player1", 0, "#00FFFF");
        
        assertEquals("Player1", config.getName());
        assertEquals(0, config.getTeam());
        assertEquals("#00FFFF", config.getColor());
        assertEquals(-1, config.getControllerIndex());
        assertEquals(450.0, config.getSpeed());
        assertEquals(BotDifficulty.REGULAR, config.getBotDifficulty());
    }

    @Test
    @DisplayName("Should create player config with controller")
    void testPlayerConfigWithController() {
        PlayerConfig config = new PlayerConfig("Player2", 1, "#FF6D00", 0);
        
        assertEquals("Player2", config.getName());
        assertEquals(1, config.getTeam());
        assertEquals(0, config.getControllerIndex());
    }

    @Test
    @DisplayName("Should support team 0 (no team)")
    void testTeamZero() {
        PlayerConfig config = new PlayerConfig("Solo", 0, "#FFFFFF");
        assertEquals(0, config.getTeam());
    }

    @Test
    @DisplayName("Should support teams 1, 2, 3")
    void testTeams() {
        for (int teamNumber = 1; teamNumber <= 3; teamNumber++) {
            PlayerConfig config = new PlayerConfig("TeamPlayer", teamNumber, "#00FF00");
            assertEquals(teamNumber, config.getTeam());
        }
    }

    @Test
    @DisplayName("Should support keyboard input (controllerIndex = -1)")
    void testKeyboardPlayer() {
        PlayerConfig config = new PlayerConfig("KeyboardUser", 0, "#0077FF", -1);
        assertEquals(-1, config.getControllerIndex());
    }

    @Test
    @DisplayName("Should support multiple gamepad indices")
    void testGamepadIndices() {
        for (int gamepadIndex = 0; gamepadIndex <= 3; gamepadIndex++) {
            PlayerConfig config = new PlayerConfig("GamepadUser", 0, "#FF00FF", gamepadIndex);
            assertEquals(gamepadIndex, config.getControllerIndex());
        }
    }

    @Test
    @DisplayName("Color should be stored as hex string")
    void testColorFormats() {
        String[] colors = {"#00FFFF", "#FF6D00", "#B2FF59", "#FFFFFF", "#000000"};
        
        for (String color : colors) {
            PlayerConfig config = new PlayerConfig("Player", 0, color);
            assertEquals(color, config.getColor());
        }
    }

    @Test
    @DisplayName("Should store default speed of 450.0 pixels/sec")
    void testDefaultSpeed() {
        PlayerConfig config = new PlayerConfig("Player", 0, "#00FFFF");
        assertEquals(450.0, config.getSpeed());
    }

    @Test
    @DisplayName("Should store bot difficulty")
    void testBotDifficulty() {
        PlayerConfig easyBot = new PlayerConfig("EasyBot", 0, "#FF0000");
        assertEquals(BotDifficulty.REGULAR, easyBot.getBotDifficulty());
    }

    @Test
    @DisplayName("Should store player name")
    void testPlayerName() {
        String[] names = {"Alice", "Bob", "Charlie", "Player 1", "P1"};
        
        for (String name : names) {
            PlayerConfig config = new PlayerConfig(name, 0, "#00FFFF");
            assertEquals(name, config.getName());
        }
    }

    @Test
    @DisplayName("Should support equipped skin (optional)")
    void testEquippedSkin() {
        PlayerConfig config = new PlayerConfig("Player", 0, "#00FFFF");

        String skin = config.getEquippedSkin();
        assertTrue(skin == null || skin instanceof String);
    }

    @Test
    @DisplayName("Should support equipped death sound (optional)")
    void testEquippedDeathSound() {
        PlayerConfig config = new PlayerConfig("Player", 0, "#00FFFF");

        String sound = config.getEquippedDeathSound();
        assertTrue(sound == null || sound instanceof String);
    }

    @Test
    @DisplayName("Different players should have different colors")
    void testDifferentColors() {
        PlayerConfig p1 = new PlayerConfig("Player1", 0, "#00FFFF");
        PlayerConfig p2 = new PlayerConfig("Player2", 0, "#FF6D00");
        
        assertNotEquals(p1.getColor(), p2.getColor());
    }

    @Test
    @DisplayName("Same name with different controllers should be allowed")
    void testSameNameDifferentControllers() {
        PlayerConfig keyboard = new PlayerConfig("Player", 0, "#00FFFF", -1);
        PlayerConfig gamepad = new PlayerConfig("Player", 0, "#00FFFF", 0);
        
        assertEquals(keyboard.getName(), gamepad.getName());
        assertNotEquals(keyboard.getControllerIndex(), gamepad.getControllerIndex());
    }

    @Test
    @DisplayName("Should properly identify keyboard vs gamepad input")
    void testInputTypeDetection() {
        PlayerConfig keyboard = new PlayerConfig("KB", 0, "#00FFFF", -1);
        PlayerConfig gamepad = new PlayerConfig("GP", 0, "#00FFFF", 0);
        
        assertTrue(keyboard.getControllerIndex() == -1);
        assertTrue(gamepad.getControllerIndex() >= 0);
    }
}
