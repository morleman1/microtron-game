package com.morleman.microtron.items;

import java.util.Random;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import com.morleman.microtron.game.GameState;

/**
 * Spawns items at random positions on the arena at randomised intervals
 */
public class ItemSpawner {

    private static final long   SPAWN_INTERVAL_MIN_MS = 5_000;
    private static final long   SPAWN_INTERVAL_MAX_MS = 12_000;
    private static final double MARGIN                = 40.0;

    private final GameState gameState;
    private final Random    rng       = new Random();
    private final ScheduledExecutorService scheduler =
            Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "ItemSpawner");
                t.setDaemon(true);
                return t;
            });

    public ItemSpawner(GameState gameState) {
        this.gameState = gameState;
    }

    public void start() {
        scheduleNext();
    }

    public void stop() {
        scheduler.shutdownNow();
    }

    private void scheduleNext() {
        if (scheduler.isShutdown()) return;
        long delay = SPAWN_INTERVAL_MIN_MS
                + (long) (rng.nextDouble() * (SPAWN_INTERVAL_MAX_MS - SPAWN_INTERVAL_MIN_MS));
        scheduler.schedule(this::spawnAndReschedule, delay, TimeUnit.MILLISECONDS);
    }

    private void spawnAndReschedule() {
        if (gameState.isGameOver()) return;

        if (!gameState.isPlaying()) {
            scheduleNext();
            return;
        }

        double x = MARGIN + rng.nextDouble() * (gameState.getWidth()  - 2 * MARGIN);
        double y = MARGIN + rng.nextDouble() * (gameState.getHeight() - 2 * MARGIN);

        // In SP only shield, in MP all
        if (gameState.isSingleplayer()) {
            gameState.addItem(new ShieldItem(x, y));
        } else {
            switch (rng.nextInt(3)) {
                case 0 -> gameState.addItem(new ShieldItem(x, y));
                case 1 -> gameState.addItem(new SlowItemField(x, y));
                default -> gameState.addItem(new FreezeItemField(x, y));
            }
        }

        scheduleNext();
    }
}


