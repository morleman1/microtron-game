package com.morleman.microtron.game;

import java.util.concurrent.locks.LockSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.morleman.microtron.input.InputController;
import com.morleman.microtron.models.Player;

/**
 * These tests protect the concurrency guarantees that callers rely on when
 * state is accessed and mutated from different threads
 */
@DisplayName("GameEngine Respawn Race Condition Tests")
class GameEngineRespawnRaceTest {

    private static void pauseMillis(long millis) {
        LockSupport.parkNanos(millis * 1_000_000L);
    }

    static class MockInputController implements InputController {
        @Override
        public com.morleman.microtron.models.Direction getNextDirection(com.morleman.microtron.models.Direction current) {
            return current;
        }
    }

    @Test
    @DisplayName("Rapid player additions to GameState should maintain thread-safety")
    void testConcurrentPlayerAdditionsToGameState() throws InterruptedException {
        GameState gameState = new GameState(800, 600, MatchMode.MULTIPLAYER_TIMED);

        for (int i = 0; i < 20; i++) {
            gameState.addSpawnPosition(100.0 + (i % 8) * 100, 100.0 + (i / 8) * 100);
        }

        // Multiple writers increase contention and make race-related regressions visible
        Thread adder1 = new Thread(() -> {
            for (int i = 0; i < 5; i++) {
                gameState.addPlayer(new Player(100.0, 100.0,
                    new MockInputController(), "A" + i, 0, "#FF0000"));
            }
        });

        Thread adder2 = new Thread(() -> {
            for (int i = 0; i < 5; i++) {
                gameState.addPlayer(new Player(200.0, 100.0,
                    new MockInputController(), "B" + i, 0, "#00FF00"));
            }
        });

        Thread adder3 = new Thread(() -> {
            for (int i = 0; i < 5; i++) {
                gameState.addPlayer(new Player(300.0, 100.0,
                    new MockInputController(), "C" + i, 0, "#0000FF"));
            }
        });

        Thread reader = new Thread(() -> {
            for (int i = 0; i < 50; i++) {
                int count = gameState.getPlayers().size();
                assertTrue(count >= 0, "Player count should never be negative");
                pauseMillis(1);
            }
        });

        adder1.start();
        adder2.start();
        adder3.start();
        reader.start();

        adder1.join();
        adder2.join();
        adder3.join();
        reader.join();

        assertEquals(15, gameState.getPlayers().size());
    }

    @Test
    @DisplayName("Spawn position additions should be thread-safe")
    void testConcurrentSpawnPositionAdditions() throws InterruptedException {
        GameState gameState = new GameState(800, 600, MatchMode.MULTIPLAYER_LAST_SURVIVOR);

        final Exception[] error = new Exception[1];

        Thread adder1 = new Thread(() -> {
            try {
                for (int i = 0; i < 10; i++) {
                    gameState.addSpawnPosition(100.0 + i * 50, 100.0);
                }
            } catch (RuntimeException e) {
                error[0] = e;
            }
        });

        Thread adder2 = new Thread(() -> {
            try {
                for (int i = 0; i < 10; i++) {
                    gameState.addSpawnPosition(100.0, 100.0 + i * 50);
                }
            } catch (RuntimeException e) {
                error[0] = e;
            }
        });

        // During concurrent fill-up, missing indices are transient and not a failure condition
        Thread reader = new Thread(() -> {
            try {
                for (int i = 0; i < 100; i++) {
                    try {
                        for (int idx = 0; idx < 20; idx++) {
                            double[] pos = gameState.getSpawnPosition(idx);
                            assertNotNull(pos);
                        }
                    } catch (IndexOutOfBoundsException e) {
                        // Reader can outrun writers before all positions exist
                        // Work slower, not harder :=)
                    }
                    pauseMillis(1);
                }
            } catch (RuntimeException e) {
                error[0] = e;
            }
        });

        adder1.start();
        adder2.start();
        reader.start();

        adder1.join();
        adder2.join();
        reader.join();

        assertNull(error[0], "Concurrent spawn position operations should be safe");
        for (int idx = 0; idx < 20; idx++) {
            assertNotNull(gameState.getSpawnPosition(idx), "Spawn position should exist at index " + idx);
        }
    }

    @Test
    @DisplayName("Player state changes under concurrent modifications")
    void testConcurrentPlayerStateChanges() throws InterruptedException {
        GameState gameState = new GameState(800, 600, MatchMode.MULTIPLAYER_TIMED);

        Player[] players = new Player[8];
        for (int i = 0; i < 8; i++) {
            players[i] = new Player(100.0 + i * 50, 100.0,
                new MockInputController(), "P" + i, 0, "#FFFFFF");
            gameState.addPlayer(players[i]);
            gameState.addSpawnPosition(100.0 + i * 50, 100.0);
        }

        final Exception[] error = new Exception[1];

        // Alternating alive state amplifies visibility issues under concurrent reads
        Thread stateMod = new Thread(() -> {
            try {
                for (int i = 0; i < 100; i++) {
                    for (Player p : players) {
                        p.setAlive(i % 2 == 0);
                    }
                    pauseMillis(2);
                }
            } catch (RuntimeException e) {
                error[0] = e;
            }
        });

        Thread stateReader = new Thread(() -> {
            try {
                for (int i = 0; i < 200; i++) {
                    for (Player p : players) {
                        assertFalse(Double.isNaN(p.getX()), "Player x must be a number");
                        p.isAlive();
                    }
                    pauseMillis(1);
                }
            } catch (RuntimeException e) {
                error[0] = e;
            }
        });

        stateMod.start();
        stateReader.start();

        stateMod.join();
        stateReader.join();

        assertNull(error[0], "Concurrent player state modifications should be safe");
    }

    @Test
    @DisplayName("Survival time accumulation under concurrent updates")
    void testSurvivalTimeUnderConcurrency() throws InterruptedException {
        GameState gameState = new GameState(800, 600, MatchMode.SOLO_SURVIVAL);

        final Exception[] error = new Exception[1];

        Thread incrementer1 = new Thread(() -> {
            try {
                for (int i = 0; i < 100; i++) {
                    gameState.addSurvivalTime(0.016);
                    pauseMillis(1);
                }
            } catch (RuntimeException e) {
                error[0] = e;
            }
        });

        Thread incrementer2 = new Thread(() -> {
            try {
                for (int i = 0; i < 100; i++) {
                    gameState.addSurvivalTime(0.016);
                    pauseMillis(1);
                }
            } catch (RuntimeException e) {
                error[0] = e;
            }
        });

        // Delay gives writers time so this read checks cross-thread visibility, not timing precision
        final double[] finalTime = new double[1];
        Thread reader = new Thread(() -> {
            try {
                pauseMillis(2000);
                finalTime[0] = gameState.getSurvivalTimeSec();
            } catch (RuntimeException e) {
                error[0] = e;
            }
        });

        incrementer1.start();
        incrementer2.start();
        reader.start();

        incrementer1.join();
        incrementer2.join();
        reader.join();

        assertNull(error[0], "Concurrent time increments should be visible");
        assertTrue(finalTime[0] > 1.0, "Survival time should have accumulated");
    }
}
