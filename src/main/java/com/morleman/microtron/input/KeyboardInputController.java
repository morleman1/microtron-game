package com.morleman.microtron.input;

import java.util.Map;
import java.util.Set;

import com.morleman.microtron.models.Direction;

import javafx.scene.input.KeyCode;

/**
 * Polls a shared set of active keys each tick and maps them to a direction
 * Prevents 180° reversals using .opposite()
 */
public class KeyboardInputController implements InputController {

    private final Set<KeyCode> activeKeys;
    private final Set<KeyCode> pendingKeys;
    private final Map<KeyCode, Direction> keyMapping;
    private final KeyCode itemUseKey;

    public KeyboardInputController(Set<KeyCode> activeKeys, Set<KeyCode> pendingKeys,
                                   Map<KeyCode, Direction> keyMapping) {
        this(activeKeys, pendingKeys, keyMapping, null);
    }

    public KeyboardInputController(Set<KeyCode> activeKeys, Set<KeyCode> pendingKeys,
                                   Map<KeyCode, Direction> keyMapping, KeyCode itemUseKey) {
        this.activeKeys  = activeKeys;
        this.pendingKeys = pendingKeys;
        this.keyMapping  = keyMapping;
        this.itemUseKey  = itemUseKey;
    }

    @Override
    public boolean hasActiveInput() {
        for (KeyCode key : keyMapping.keySet()) {
            if (activeKeys.contains(key)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean consumeItemUse() {
        return itemUseKey != null && pendingKeys.remove(itemUseKey);
    }

    @Override
    public Direction getNextDirection(Direction current) {
        for (Map.Entry<KeyCode, Direction> entry : keyMapping.entrySet()) {
            if (activeKeys.contains(entry.getKey())) {
                Direction candidate = entry.getValue();
                if (candidate != current.opposite()) {
                    return candidate;
                }
            }
        }
        return current;
    }
}
