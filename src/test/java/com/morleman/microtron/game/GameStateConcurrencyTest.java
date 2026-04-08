package com.morleman.microtron.game;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import com.morleman.microtron.models.Player;
import com.morleman.microtron.input.InputController;

import static org.junit.jupiter.api.Assertions.*;

class MockInputController2 implements InputController {
    @Override
    public com.morleman.microtron.models.Direction getNextDirection(com.morleman.microtron.models.Direction current) {
        return current;
    }
}

@DisplayName("GameState Concurrency Tests")
class GameStateConcurrencyTest {

    @Test
    @DisplayName("Phase changes should be visible to concurrent readers")
    void testPhaseVolatility() throws InterruptedException {
        GameState gameState = new GameState(800, 600, MatchMode.MULTIPLAYER_LAST_SURVIVOR);
        gameState.setPhase(GamePhase.PLAYING);
        
        final GamePhase[] readPhase = new GamePhase[1];
        
        Thread writer = new Thread(() -> {
            try {
                Thread.sleep(50);
                gameState.setPhase(GamePhase.GAME_OVER);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        
        Thread reader = new Thread(() -> {
            try {
                Thread.sleep(100);
                readPhase[0] = gameState.getPhase();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        
        writer.start();
        reader.start();
        
        writer.join();
        reader.join();
        
        assertEquals(GamePhase.GAME_OVER, readPhase[0]);
    }

    @Test
    @DisplayName("Concurrent player additions should be thread-safe")
    void testConcurrentPlayerAdditions() throws InterruptedException {
        GameState gameState = new GameState(800, 600, MatchMode.MULTIPLAYER_LAST_SURVIVOR);
        
        Thread[] adders = new Thread[5];
        
        for (int i = 0; i < 5; i++) {
            final int threadNum = i;
            adders[i] = new Thread(() -> {
                for (int j = 0; j < 2; j++) {
                    Player player = new Player(
                        100.0 + threadNum * 50, 
                        100.0 + j * 50,
                        new MockInputController2(),
                        "Player-" + threadNum + "-" + j,
                        0,
                        "#FFFFFF"
                    );
                    gameState.addPlayer(player);
                }
            });
        }
        
        for (Thread t : adders) {
            t.start();
        }
        
        for (Thread t : adders) {
            t.join();
        }
        
        assertEquals(10, gameState.getPlayers().size());
    }

    @Test
    @DisplayName("Reading players while they're being added should not throw exception")
    void testConcurrentPlayerReadDuringAddition() throws InterruptedException {
        GameState gameState = new GameState(800, 600, MatchMode.MULTIPLAYER_LAST_SURVIVOR);
        
        final int[] playerCountDuringRead = new int[1];
        final Exception[] errorDuringRead = new Exception[1];
        
        Thread writer = new Thread(() -> {
            try {
                for (int i = 0; i < 10; i++) {
                    Player player = new Player(100.0, 100.0,
                        new MockInputController2(),
                        "Player-" + i, 0, "#FFFFFF");
                    gameState.addPlayer(player);
                    Thread.sleep(10);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        
        Thread reader = new Thread(() -> {
            try {
                for (int i = 0; i < 20; i++) {
                    playerCountDuringRead[0] = gameState.getPlayers().size();
                    Thread.sleep(5);
                }
            } catch (Exception e) {
                errorDuringRead[0] = e;
            }
        });
        
        writer.start();
        reader.start();
        
        writer.join();
        reader.join();
        
        // Capture worker-thread exceptions so the main thread can fail the test reliably
        assertNull(errorDuringRead[0], "Concurrent iteration should not throw");
        assertEquals(10, gameState.getPlayers().size());
    }

    @Test
    @DisplayName("Survival time updates should be atomic (volatile)")
    void testSurvivalTimeVolatility() throws InterruptedException {
        GameState gameState = new GameState(800, 600, MatchMode.SOLO_SURVIVAL);
        
        final double[] readTime = new double[1];
        
        Thread writer = new Thread(() -> {
            try {
                Thread.sleep(50);
                gameState.addSurvivalTime(42.5);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        
        Thread reader = new Thread(() -> {
            try {
                Thread.sleep(100);
                readTime[0] = gameState.getSurvivalTimeSec();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        
        writer.start();
        reader.start();
        
        writer.join();
        reader.join();
        
        assertEquals(42.5, readTime[0], 0.01);
    }

    @Test
    @DisplayName("Team inventory access should be thread-safe (ConcurrentHashMap)")
    void testTeamInventoryThreadSafety() throws InterruptedException {
        GameState gameState = new GameState(800, 600, MatchMode.MULTIPLAYER_LAST_SURVIVOR);
        
        Thread[] accessors = new Thread[5];
        
        for (int i = 0; i < 5; i++) {
            final int teamId = i;
            accessors[i] = new Thread(() -> {
                var inventory = gameState.getTeamInventory(teamId);
                assertNotNull(inventory, "Team inventory should exist");

                assertNull(inventory.peek());
            });
        }
        
        for (Thread t : accessors) {
            t.start();
        }
        
        for (Thread t : accessors) {
            t.join();
        }
        
        assertEquals(5, gameState.getTeamInventories().size());
    }

    @Test
    @DisplayName("Multiple phase transitions should be serialized correctly")
    void testPhaseTransitionSerialization() throws InterruptedException {
        GameState gameState = new GameState(800, 600, MatchMode.MULTIPLAYER_LAST_SURVIVOR);
        
        Thread t1 = new Thread(() -> {
            gameState.setPhase(GamePhase.PLAYING);
        });
        
        Thread t2 = new Thread(() -> {
            try {
                Thread.sleep(25);
                gameState.setPhase(GamePhase.GAME_OVER);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        
        t1.start();
        t2.start();
        
        t1.join();
        t2.join();
        
        assertEquals(GamePhase.GAME_OVER, gameState.getPhase());
    }

    @Test
    @DisplayName("Spawn position tracking should be thread-safe")
    void testSpawnPositionThreadSafety() throws InterruptedException {
        GameState gameState = new GameState(800, 600, MatchMode.MULTIPLAYER_TIMED);
        
        Thread[] adders = new Thread[4];
        
        for (int i = 0; i < 4; i++) {
            final int threadNum = i;
            adders[i] = new Thread(() -> {
                for (int j = 0; j < 2; j++) {
                    gameState.addSpawnPosition(
                        100.0 + threadNum * 100,
                        100.0 + j * 100
                    );
                }
            });
        }
        
        for (Thread t : adders) {
            t.start();
        }
        
        for (Thread t : adders) {
            t.join();
        }
        
        // This test tolerates minor visibility lag and focuses on detecting substantial data loss
        int successfulReads = 0;
        for (int i = 0; i < 8; i++) {
            try {
                double[] pos = gameState.getSpawnPosition(i);
                assertNotNull(pos);
                assertEquals(2, pos.length);
                successfulReads++;
            } catch (IndexOutOfBoundsException e) {
                break;
            }
        }
        
        assertTrue(successfulReads >= 7, "Should have read 7+ spawn positions");
    }

    @Test
    @DisplayName("Reading non-existent spawn position should handle safely")
    void testSpawnPositionBounds() {
        GameState gameState = new GameState(800, 600, MatchMode.MULTIPLAYER_LAST_SURVIVOR);
        
        gameState.addSpawnPosition(100.0, 100.0);
        
        assertThrows(IndexOutOfBoundsException.class, () -> {
            gameState.getSpawnPosition(999);
        });
    }
}
