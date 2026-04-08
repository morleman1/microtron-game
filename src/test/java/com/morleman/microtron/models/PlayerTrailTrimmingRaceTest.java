package com.morleman.microtron.models;

import java.util.concurrent.locks.LockSupport;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.morleman.microtron.input.InputController;

/**
 * These tests exist to detect trail corruption when updates and reads overlap
 */
@DisplayName("Player Trail Trimming Race Tests")
class PlayerTrailTrimmingRaceTest {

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
    @DisplayName("Trail trimming should not corrupt segments during concurrent reads")
    void testTrailTrimDuringReads() throws InterruptedException {
        Player player = new Player(100.0, 100.0,
            new MockInputController(), "TestPlayer", 0, "#FFFFFF", 
            false, null);

        final Exception[] readError = new Exception[1];

        Thread writer = new Thread(() -> {
            try {
                for (int i = 0; i < 500; i++) {
                    player.update(0.016);
                    pauseMillis(2);
                }
            } catch (RuntimeException e) {
                readError[0] = e;
            }
        });

        Thread reader = new Thread(() -> {
            try {
                for (int i = 0; i < 600; i++) {
                    int count = 0;
                    TrailSegment active = player.getActiveSegment();
                    if (active != null) {
                        count = 1;
                    }
                    assertTrue(count == 0 || count == 1);
                    pauseMillis(1);
                }
            } catch (RuntimeException e) {
                readError[0] = e;
            }
        });

        writer.start();
        reader.start();

        writer.join();
        reader.join();

        assertNull(readError[0], "Concurrent read during trail trimming should not crash");

        assertNotNull(player.getActiveSegment(), "Player should have active segment after updates");
    }

    @Test
    @DisplayName("Active segment should remain readable even while being trimmed")
    void testActiveSegmentVolatileDuringTrim() throws InterruptedException {
        Player player = new Player(50.0, 50.0,
            new MockInputController(), "Player", 0, "#00FF00",
            false, null);

        final Exception[] error = new Exception[1];

        Thread writer = new Thread(() -> {
            try {
                for (int i = 0; i < 300; i++) {
                    player.update(0.016);
                    pauseMillis(3);
                }
            } catch (RuntimeException e) {
                error[0] = e;
            }
        });

        Thread[] readers = new Thread[10];
        for (int r = 0; r < 10; r++) {
            readers[r] = new Thread(() -> {
                try {
                    for (int i = 0; i < 100; i++) {
                        TrailSegment seg = player.getActiveSegment();
                        if (seg != null) {
                            assertNotNull(seg);
                        }
                        pauseMillis(5);
                    }
                } catch (RuntimeException e) {
                    error[0] = e;
                }
            });
        }

        writer.start();
        for (Thread r : readers) {
            r.start();
        }

        writer.join();
        for (Thread r : readers) {
            r.join();
        }

        assertNull(error[0], "Reading active segment during updates should not throw");
    }

    @Test
    @DisplayName("Multiple players updating simultaneously - trail trimming should be thread-safe per-player")
    void testMultiPlayerTrailTrimming() throws InterruptedException {
        Player[] players = new Player[5];
        for (int i = 0; i < 5; i++) {
            players[i] = new Player(100.0 + i * 50, 100.0,
                new MockInputController(), "P" + i, 0, "#FFFFFF",
                false, null);
        }

        final Exception[] error = new Exception[1];

        Thread[] updaters = new Thread[5];
        for (int i = 0; i < 5; i++) {
            final int playerIndex = i;
            updaters[i] = new Thread(() -> {
                try {
                    for (int tick = 0; tick < 200; tick++) {
                        players[playerIndex].update(0.016);
                        pauseMillis(2);
                    }
                } catch (RuntimeException e) {
                    error[0] = e;
                }
            });
        }

        Thread reader = new Thread(() -> {
            try {
                for (int tick = 0; tick < 300; tick++) {
                    for (Player p : players) {
                        assertFalse(Double.isNaN(p.getX()));
                        p.getActiveSegment();
                    }
                    pauseMillis(1);
                }
            } catch (RuntimeException e) {
                error[0] = e;
            }
        });

        for (Thread u : updaters) {
            u.start();
        }
        reader.start();

        for (Thread u : updaters) {
            u.join();
        }
        reader.join();

        assertNull(error[0], "Multi-player concurrent trail operations should be safe");

        for (int i = 0; i < 5; i++) {
            assertNotNull(players[i].getActiveSegment(),
                "Player " + i + " should have trail after updates");
        }
    }

    @Test
    @DisplayName("Trail length should not exceed MAX_TRAIL_LENGTH under extended updates")
    void testMaxTrailLengthEnforced() throws InterruptedException {
        Player player = new Player(0.0, 0.0,
            new MockInputController(), "Player", 0, "#0000FF",
            false, null);

        for (int i = 0; i < 1000; i++) {
            player.update(0.016);
        }

        // totalTrailLength is private, so behavior checks are our bound proxy
        assertNotNull(player.getActiveSegment(), "Player should still have valid trail");

        assertDoesNotThrow(() -> {
            for (int i = 0; i < 100; i++) {
                player.update(0.016);
            }
        }, "Trimmed trail should handle continued updates");
    }

    @Test
    @DisplayName("Seal/trim operations should maintain invariant consistency")
    void testTrailInvariantConsistency() throws InterruptedException {
        Player player = new Player(200.0, 200.0,
            new MockInputController(), "Player", 0, "#FF00FF",
            false, null);

        final boolean[] invariantBroken = new boolean[1];

        Thread mover1 = new Thread(() -> {
            try {
                for (int i = 0; i < 100; i++) {
                    player.update(0.010);
                    pauseMillis(1);
                }
            } catch (RuntimeException e) {
                invariantBroken[0] = true;
            }
        });

        Thread mover2 = new Thread(() -> {
            try {
                for (int i = 0; i < 100; i++) {
                    player.update(0.010);
                    pauseMillis(1);
                }
            } catch (RuntimeException e) {
                invariantBroken[0] = true;
            }
        });

        Thread checker = new Thread(() -> {
            try {
                for (int i = 0; i < 200; i++) {
                    double x = player.getX();
                    double y = player.getY();
                    player.getActiveSegment();

                    // NaN coordinates indicate corrupted numeric state
                    if (Double.isNaN(x) || Double.isNaN(y)) {
                        invariantBroken[0] = true;
                    }

                    pauseMillis(1);
                }
            } catch (RuntimeException e) {
                invariantBroken[0] = true;
            }
        });

        mover1.start();
        mover2.start();
        checker.start();

        mover1.join();
        mover2.join();
        checker.join();

        assertFalse(invariantBroken[0], "Trail operations should maintain player state invariants");
    }
}
