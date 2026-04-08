package com.morleman.microtron.input;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.morleman.microtron.models.Direction;
import com.morleman.microtron.rendering.ConsoleOverlay;

import javafx.scene.Scene;
import javafx.scene.input.KeyCode;

/**
 * Manages keyboard state and creates per-playerKeyboardInputControllers
 * Attaches a single key-listener pair to the active scene.
 */
public class InputManager {

    private final Set<KeyCode> activeKeys = ConcurrentHashMap.newKeySet();
    private final Set<KeyCode> pendingKeys = ConcurrentHashMap.newKeySet();

    public void attachToScene(Scene scene) {
        scene.setOnKeyPressed(event  -> {
            if (ConsoleOverlay.getInstance().isVisibleAndReady()) {
                return;
            }
            KeyCode key = event.getCode();
            if (activeKeys.add(key)) {
                pendingKeys.add(key);
            }
        });
        scene.setOnKeyReleased(event -> {
            if (ConsoleOverlay.getInstance().isVisibleAndReady()) {
                return;
            }
            activeKeys.remove(event.getCode());
        });
    }

    public boolean hasActiveKeys() {
        return !activeKeys.isEmpty();
    }

    public boolean isKeyPressed(KeyCode key) {
        return activeKeys.contains(key);
    }

    public boolean consumeKey(KeyCode key) {
        return pendingKeys.remove(key);
    }

    public void clear() {
        activeKeys.clear();
        pendingKeys.clear();
    }

    public KeyboardInputController createKeyboardController(Map<KeyCode, Direction> keyMapping) {
        return new KeyboardInputController(activeKeys, pendingKeys, keyMapping);
    }

    public KeyboardInputController createKeyboardController(Map<KeyCode, Direction> keyMapping,
                                                            KeyCode itemUseKey) {
        return new KeyboardInputController(activeKeys, pendingKeys, keyMapping, itemUseKey);
    }

    public static Map<KeyCode, Direction> getDefaultKeyMapping(int playerIndex) {
        return switch (playerIndex) {
            case 0 -> Map.of(
                    KeyCode.W, Direction.UP,    KeyCode.S, Direction.DOWN,
                    KeyCode.A, Direction.LEFT,  KeyCode.D, Direction.RIGHT);
            case 1 -> Map.of(
                    KeyCode.UP,   Direction.UP,    KeyCode.DOWN,  Direction.DOWN,
                    KeyCode.LEFT, Direction.LEFT,  KeyCode.RIGHT, Direction.RIGHT);
            case 2 -> Map.of(
                    KeyCode.I, Direction.UP,    KeyCode.K, Direction.DOWN,
                    KeyCode.J, Direction.LEFT,  KeyCode.L, Direction.RIGHT);
            case 3 -> Map.of(
                    KeyCode.NUMPAD8, Direction.UP,    KeyCode.NUMPAD5, Direction.DOWN,
                    KeyCode.NUMPAD4, Direction.LEFT,  KeyCode.NUMPAD6, Direction.RIGHT);
            case 4 -> Map.of(
                    KeyCode.T, Direction.UP,    KeyCode.G, Direction.DOWN,
                    KeyCode.F, Direction.LEFT,  KeyCode.H, Direction.RIGHT);
            case 5 -> Map.of(
                    KeyCode.Y, Direction.UP,    KeyCode.X, Direction.DOWN,
                    KeyCode.C, Direction.LEFT,  KeyCode.V, Direction.RIGHT);
            default -> Map.of();
        };
    }

}
