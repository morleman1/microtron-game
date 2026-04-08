package com.morleman.microtron.models;

import java.util.Map;

import javafx.scene.input.KeyCode;

/**
 * Immutable lobby configuration for a single player
 */
public class PlayerConfig {

    private final String              name;
    private final int                 team;
    private final String              color;           // hex
    private final int                 controllerIndex; // -1 = keyboard
    private final Map<KeyCode, Direction> keyMapping;
    private final KeyCode             itemUseKey;

    private final String              equippedTrailSkin;
    private final String              equippedPlayerSkin;
    private final String              equippedDeathSound;
    private final double              speed;
    private final BotDifficulty       botDifficulty;

    public PlayerConfig(String name, int team, String color) {
        this(name, team, color, -1, null, null, null, null, null, 450.0, BotDifficulty.REGULAR);
    }

    public PlayerConfig(String name, int team, String color, int controllerIndex) {
        this(name, team, color, controllerIndex, null, null, null, null, null, 450.0, BotDifficulty.REGULAR);
    }

    public PlayerConfig(String name, int team, String color, int controllerIndex,
                        Map<KeyCode, Direction> keyMapping) {
        this(name, team, color, controllerIndex, keyMapping, null, null, null, null, 450.0, BotDifficulty.REGULAR);
    }

    public PlayerConfig(String name, int team, String color, int controllerIndex,
                        Map<KeyCode, Direction> keyMapping, KeyCode itemUseKey, String equippedSkin) {
        this(name, team, color, controllerIndex, keyMapping, itemUseKey, equippedSkin, null, null, 450.0, BotDifficulty.REGULAR);
    }

    public PlayerConfig(String name, int team, String color, int controllerIndex,
                        Map<KeyCode, Direction> keyMapping, KeyCode itemUseKey, String equippedSkin,
                        double speed) {
        this(name, team, color, controllerIndex, keyMapping, itemUseKey, equippedSkin, null, null, speed, BotDifficulty.REGULAR);
    }

    public PlayerConfig(String name, int team, String color, int controllerIndex,
                        Map<KeyCode, Direction> keyMapping, KeyCode itemUseKey,
                        String equippedTrailSkin, String equippedPlayerSkin,
                        String equippedDeathSound,
                        double speed, BotDifficulty botDifficulty) {
        this.name            = name;
        this.team            = team;
        this.color           = color;
        this.controllerIndex = controllerIndex;
        this.keyMapping      = keyMapping;
        this.itemUseKey      = itemUseKey;
        this.equippedTrailSkin  = equippedTrailSkin;
        this.equippedPlayerSkin = equippedPlayerSkin;
        this.equippedDeathSound = equippedDeathSound;
        this.speed           = speed;
        this.botDifficulty   = botDifficulty == null ? BotDifficulty.REGULAR : botDifficulty;
    }

    public PlayerConfig(String name, int team, String color, int controllerIndex,
                        Map<KeyCode, Direction> keyMapping, KeyCode itemUseKey, String equippedSkin,
                        String equippedDeathSound,
                        double speed, BotDifficulty botDifficulty) {
        this(name, team, color, controllerIndex, keyMapping, itemUseKey, equippedSkin, null,
                equippedDeathSound, speed, botDifficulty);
    }

    public String getName()           { return name; }
    public int    getTeam()           { return team; }
    public String getColor()          { return color; }
    public int    getControllerIndex(){ return controllerIndex; }
    public boolean usesController()   { return controllerIndex >= 0; }
    public boolean isBot()            { return controllerIndex == -2; }
    public Map<KeyCode, Direction> getKeyMapping() { return keyMapping; }
    public KeyCode getItemUseKey()    { return itemUseKey; }
    public String getEquippedSkin()   { return equippedTrailSkin; }
    public String getEquippedTrailSkin() { return equippedTrailSkin; }
    public String getEquippedPlayerSkin() { return equippedPlayerSkin; }
    public String getEquippedDeathSound() { return equippedDeathSound; }
    public double getSpeed()          { return speed; }
    public BotDifficulty getBotDifficulty() { return botDifficulty; }

    @Override
    public String toString() {
        return "PlayerConfig{name='" + name + "', team=" + team + ", color='" + color + "'}";
    }
}
