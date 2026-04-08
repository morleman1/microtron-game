package com.morleman.microtron.input;

import com.morleman.microtron.models.Direction;

public interface InputController {
    Direction getNextDirection(Direction current);

    default boolean hasActiveInput() { return false; }
    default boolean consumeItemUse() { return false; }
}
