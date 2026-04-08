package com.morleman.microtron.models;

/**
 * movement directions with associated vector components and rotation angles
 */
public enum Direction {
    UP(0, -1, 0),
    DOWN(0, 1, 180),
    LEFT(-1, 0, 270),
    RIGHT(1, 0, 90);

    private final int dx;
    private final int dy;
    private final double rotationDegrees;

    Direction(int dx, int dy, double rotationDegrees) {
        this.dx = dx;
        this.dy = dy;
        this.rotationDegrees = rotationDegrees;
    }

    // Horizontal component: -1 (left), 0 (vertical), +1 (right)
    public int dx() { return dx; }

    // Vertical component: -1 (up), 0 (horizontal), +1 (down)
    public int dy() { return dy; }

    // Clockwise rotation in degrees for sprite rendering
    public double rotationDegrees() { return rotationDegrees; }

    public Direction opposite() {
        return switch (this) {
            case UP    -> DOWN;
            case DOWN  -> UP;
            case LEFT  -> RIGHT;
            case RIGHT -> LEFT;
        };
    }
}
