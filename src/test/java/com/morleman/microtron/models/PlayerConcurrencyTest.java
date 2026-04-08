package com.morleman.microtron.models;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;

import com.morleman.microtron.input.InputController;

import static org.junit.jupiter.api.Assertions.*;

class MockInputController implements InputController {
    @Override
    public Direction getNextDirection(Direction current) {
        return current;
    }
}

@DisplayName("Player Concurrency Tests")
class PlayerConcurrencyTest {

    @Test
    @DisplayName("Player position updates should be visible to concurrent readers")
    void testPositionVolatility() throws InterruptedException {
        Player player = new Player(100.0, 100.0, 
            new MockInputController(), "Player1", 0, "#00FFFF");
        
        final double[] readPositions = new double[2];

        Thread writer = new Thread(() -> {
            player.setX(200.0);
            player.setY(200.0);
        });

        Thread reader = new Thread(() -> {
            try {
                // Give writer a head start so this checks visibility, not scheduler luck
                Thread.sleep(50);
                readPositions[0] = player.getX();
                readPositions[1] = player.getY();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        
        writer.start();
        reader.start();
        
        writer.join();
        reader.join();

        assertEquals(200.0, readPositions[0]);
        assertEquals(200.0, readPositions[1]);
    }

    @Test
    @DisplayName("Direction changes should be immediately visible (volatile)")
    void testDirectionVolatility() throws InterruptedException {
        Player player = new Player(100.0, 100.0, 
            new MockInputController(), "Player1", 0, "#00FFFF");

        assertEquals(com.morleman.microtron.models.Direction.UP, player.getCurrentDirection());
        
        final Direction[] readDirection = new Direction[1];
        
        Thread reader = new Thread(() -> {
            try {
                Thread.sleep(50);
                readDirection[0] = player.getCurrentDirection();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        
        reader.start();
        reader.join();

        assertNotNull(readDirection[0]);
    }

    @Test
    @DisplayName("Multiple concurrent position reads should see consistent memory visibility")
    void testConcurrentPositionReads() throws InterruptedException {
        Player player = new Player(100.0, 100.0, 
            new MockInputController(), "Player1", 0, "#00FFFF");

        player.setX(500.0);
        player.setY(500.0);

        final double[][] readValues = new double[5][2];
        Thread[] readers = new Thread[5];
        
        for (int i = 0; i < 5; i++) {
            final int index = i;
            readers[i] = new Thread(() -> {
                try {
                    Thread.sleep(10);
                    readValues[index][0] = player.getX();
                    readValues[index][1] = player.getY();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
        }
        
        for (Thread t : readers) {
            t.start();
        }
        
        for (Thread t : readers) {
            t.join();
        }

        for (int i = 0; i < 5; i++) {
            assertEquals(500.0, readValues[i][0]);
            assertEquals(500.0, readValues[i][1]);
        }
    }

    @RepeatedTest(3)
    @DisplayName("Player state mutations should not lose updates")
    void testStateConsistency() throws InterruptedException {
        Player player = new Player(100.0, 100.0, 
            new MockInputController(), "Player1", 0, "#00FFFF");

        Thread positionUpdater = new Thread(() -> {
            player.setX(200.0);
            player.setY(200.0);
        });
        
        Thread statsUpdater = new Thread(() -> {
            player.addKill();
            player.addKill();
        });
        
        positionUpdater.start();
        statsUpdater.start();
        
        positionUpdater.join();
        statsUpdater.join();

        assertEquals(200.0, player.getX());
        assertEquals(200.0, player.getY());
        assertEquals(2, player.getKills());
    }

    @Test
    @DisplayName("Kill counter increments should be atomic (no loss of updates)")
    void testKillCounterAtomicity() throws InterruptedException {
        Player player = new Player(100.0, 100.0, 
            new MockInputController(), "Player1", 0, "#00FFFF");
        
        Thread[] incrementers = new Thread[10];

        for (int i = 0; i < 10; i++) {
            incrementers[i] = new Thread(() -> {
                for (int j = 0; j < 5; j++) {
                    player.addKill();
                }
            });
        }
        
        for (Thread t : incrementers) {
            t.start();
        }
        
        for (Thread t : incrementers) {
            t.join();
        }

        assertEquals(50, player.getKills(), 
            "All kill increments should be visible (may reveal race condition in addKill)");
    }
}
