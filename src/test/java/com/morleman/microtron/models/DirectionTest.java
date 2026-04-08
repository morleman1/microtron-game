package com.morleman.microtron.models;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Direction Enum Tests")
class DirectionTest {

    @Test
    @DisplayName("UP direction should have correct vector components")
    void testUpDirection() {
        Direction up = Direction.UP;
        
        assertEquals(0, up.dx(), "UP should have dx=0");
        assertEquals(-1, up.dy(), "UP should have dy=-1");
        assertEquals(0, up.rotationDegrees(), "UP should have 0 degrees rotation");
    }

    @Test
    @DisplayName("DOWN direction should have correct vector components")
    void testDownDirection() {
        Direction down = Direction.DOWN;
        
        assertEquals(0, down.dx());
        assertEquals(1, down.dy());
        assertEquals(180, down.rotationDegrees());
    }

    @Test
    @DisplayName("LEFT direction should have correct vector components")
    void testLeftDirection() {
        Direction left = Direction.LEFT;
        
        assertEquals(-1, left.dx());
        assertEquals(0, left.dy());
        assertEquals(270, left.rotationDegrees());
    }

    @Test
    @DisplayName("RIGHT direction should have correct vector components")
    void testRightDirection() {
        Direction right = Direction.RIGHT;
        
        assertEquals(1, right.dx());
        assertEquals(0, right.dy());
        assertEquals(90, right.rotationDegrees());
    }

    @Test
    @DisplayName("Should have all four cardinal directions")
    void testAllDirections() {
        Direction[] directions = Direction.values();
        
        assertEquals(4, directions.length, "Should have exactly 4 cardinal directions");
        assertArrayEquals(
            new Direction[]{Direction.UP, Direction.DOWN, Direction.LEFT, Direction.RIGHT},
            directions
        );
    }

    @Test
    @DisplayName("Opposite directions should have complementary components")
    void testOppositeDirections() {
        assertEquals(0, Direction.UP.dy() + Direction.DOWN.dy());
        assertEquals(0, Direction.LEFT.dx() + Direction.RIGHT.dx());
    }

    @Test
    @DisplayName("Rotation angles should be unique")
    void testUniqueRotations() {
        double[] rotations = {
            Direction.UP.rotationDegrees(),
            Direction.DOWN.rotationDegrees(),
            Direction.LEFT.rotationDegrees(),
            Direction.RIGHT.rotationDegrees()
        };
        
        // Check all rotations are different
        for (int i = 0; i < rotations.length; i++) {
            for (int j = i + 1; j < rotations.length; j++) {
                assertNotEquals(rotations[i], rotations[j], 
                    "All rotation angles should be unique");
            }
        }
    }
}
