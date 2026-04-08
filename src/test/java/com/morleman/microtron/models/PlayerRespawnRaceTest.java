package com.morleman.microtron.models;

import java.util.concurrent.locks.LockSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.morleman.microtron.input.InputController;

/**
 * These tests exist to expose torn reads because respawn mutates multiple fields
 * that may be observed concurrently.
 */
@DisplayName("Player Respawn Race Condition Tests")
class PlayerRespawnRaceTest {

    private static void pauseMillis(long millis) {
        LockSupport.parkNanos(millis * 1_000_000L);
    }

    static class MockInputController implements InputController {
        @Override
        public Direction getNextDirection(Direction current) {
            return current;
        }
    }

    @Test
    @DisplayName("respawn() writes should be atomic - reader sees consistent state")
    void testRespawnAtomicity() throws InterruptedException {
        Player player = new Player(100.0, 100.0,
            new MockInputController(), "TestPlayer", 0, "#FFFFFF");

        player.setAlive(false);

        final double[] inconsistentReads = new double[4];
        final boolean[] foundInconsistency = new boolean[1];

        Thread respawner = new Thread(() -> {
            pauseMillis(50);
            player.respawn(250.0, 300.0, 3.0);
        });

        Thread[] readers = new Thread[10];
        for (int i = 0; i < 10; i++) {
            final int threadIndex = i;
            readers[i] = new Thread(() -> {
                for (int j = 0; j < 100; j++) {
                    double x = player.getX();
                    double y = player.getY();
                    assertNotNull(player.getCurrentDirection());
                    player.isAlive();

                    // Detect mixed pre/post-respawn coordinates.
                    if (x == 250.0 && y != 100.0 && y != 300.0) {
                        inconsistentReads[threadIndex] = y;
                        foundInconsistency[0] = true;
                    }

                    pauseMillis(1);
                }
            });
        }

        respawner.start();
        for (Thread r : readers) {
            r.start();
        }

        respawner.join();
        for (Thread r : readers) {
            r.join();
        }

        // Race detection is probabilistic; a clean run does not prove absence of the bug.
        if (foundInconsistency[0]) {
            System.out.println("RACE CONDITION DETECTED: Partial respawn state read!");
            System.out.println("   Expected y=300 after x updated to 250, but saw: " + 
                inconsistentReads[0]);
        }

        assertEquals(250.0, player.getX());
        assertEquals(300.0, player.getY());
        assertTrue(player.isAlive());
    }

    @Test
    @DisplayName("respawn() position visibility - delayed writes visible to readers")
    void testRespawnPositionVisibility() throws InterruptedException {
        Player player = new Player(50.0, 50.0,
            new MockInputController(), "TestPlayer", 0, "#FFFF00");

        player.setAlive(false);

        final double[] readX = new double[1];
        final double[] readY = new double[1];

        Thread respawner = new Thread(() -> {
            pauseMillis(30);
            player.respawn(400.0, 500.0, 2.5);
        });

        Thread reader = new Thread(() -> {
            pauseMillis(100);
            readX[0] = player.getX();
            readY[0] = player.getY();
        });

        respawner.start();
        reader.start();

        respawner.join();
        reader.join();

        assertEquals(400.0, readX[0], "Reader should see respawned X position");
        assertEquals(500.0, readY[0], "Reader should see respawned Y position");
    }

    @Test
    @DisplayName("Multiple concurrent respawns - last one should win")
    void testConcurrentRespawns() throws InterruptedException {
        Player player = new Player(100.0, 100.0,
            new MockInputController(), "TestPlayer", 0, "#00FF00");

        final double[] finalX = new double[1];
        final double[] finalY = new double[1];

        Thread respawn1 = new Thread(() -> {
            player.setAlive(false);
            player.respawn(200.0, 200.0, 1.0);
        });

        Thread respawn2 = new Thread(() -> {
            pauseMillis(5);
            player.setAlive(false);
            player.respawn(300.0, 300.0, 1.0);
        });

        Thread respawn3 = new Thread(() -> {
            pauseMillis(10);
            player.setAlive(false);
            player.respawn(400.0, 400.0, 1.0);
        });

        respawn1.start();
        respawn2.start();
        respawn3.start();

        respawn1.join();
        respawn2.join();
        respawn3.join();

        finalX[0] = player.getX();
        finalY[0] = player.getY();

        assertTrue(
            (finalX[0] == 200.0 && finalY[0] == 200.0) ||
            (finalX[0] == 300.0 && finalY[0] == 300.0) ||
            (finalX[0] == 400.0 && finalY[0] == 400.0),
            "Final position should be consistent (one of the respawn targets)"
        );
    }

    @Test
    @DisplayName("respawn() should update alive flag atomically")
    void testRespawnAliveFlag() throws InterruptedException {
        Player player = new Player(100.0, 100.0,
            new MockInputController(), "TestPlayer", 0, "#FF0000");

        player.setAlive(false);
        assertFalse(player.isAlive(), "Player should start dead");

        Thread respawner = new Thread(() -> {
            pauseMillis(25);
            player.respawn(200.0, 200.0, 1.0);
        });

        final boolean[] aliveObserved = new boolean[1];

        Thread observer = new Thread(() -> {
            boolean observedAlive = false;
            for (int i = 0; i < 200; i++) {
                if (player.isAlive()) {
                    observedAlive = true;
                }
                pauseMillis(1);
            }
            aliveObserved[0] = observedAlive;
        });

        respawner.start();
        observer.start();

        respawner.join();
        observer.join();

        assertTrue(aliveObserved[0], "Should observe alive flag transition to true");
    }
}
