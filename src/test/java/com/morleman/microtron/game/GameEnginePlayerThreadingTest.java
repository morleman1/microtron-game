package com.morleman.microtron.game;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.morleman.microtron.input.InputController;
import com.morleman.microtron.items.Item;
import com.morleman.microtron.models.Direction;
import com.morleman.microtron.models.Player;

import javafx.scene.paint.Color;

@DisplayName("GameEngine Player Worker Thread Tests")
class GameEnginePlayerThreadingTest {

    private static final long WAIT_NANOS = 300_000_000L;

    private static final class ThreadCapturingInputController implements InputController {
        private final Set<String> workerThreadNames;

        private ThreadCapturingInputController(Set<String> workerThreadNames) {
            this.workerThreadNames = workerThreadNames;
        }

        @Override
        public Direction getNextDirection(Direction current) {
            String threadName = Thread.currentThread().getName();
            if (threadName.startsWith("PlayerLoop-")) {
                workerThreadNames.add(threadName);
            }
            return current;
        }
    }

    private static final class FirstTickBarrierInputController implements InputController {
        private final CyclicBarrier firstTickBarrier;
        private final AtomicBoolean firstDirectionPoll = new AtomicBoolean(true);

        private FirstTickBarrierInputController(CyclicBarrier firstTickBarrier) {
            this.firstTickBarrier = firstTickBarrier;
        }

        @Override
        public Direction getNextDirection(Direction current) {
            if (firstDirectionPoll.compareAndSet(true, false)) {
                try {
                    firstTickBarrier.await(250, TimeUnit.MILLISECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (Exception ignored) {
                    // If timing differs under load, continue without hard-failing the test setup.
                }
            }
            return current;
        }
    }

    private static final class CollectProbeItem extends Item {
        private CollectProbeItem(double x, double y, double radius) {
            super(x, y, radius);
        }

        @Override
        public void apply(Player player) {
            // no-op, collection semantics are tested here
        }

        @Override
        public Color getColor() {
            return Color.GOLD;
        }

        @Override
        public String getLabel() {
            return "Probe";
        }
    }

    @Test
    @DisplayName("Each player should update on a dedicated worker thread")
    void testPerPlayerWorkerThreadCreation() {
        GameState gameState = new GameState(1200, 800, MatchMode.MULTIPLAYER_LAST_SURVIVOR);
        Set<String> seenWorkerThreads = ConcurrentHashMap.newKeySet();

        int playerCount = 4;
        for (int i = 0; i < playerCount; i++) {
            double spawnX = 150.0 + i * 180.0;
            double spawnY = 400.0;
            gameState.addPlayer(new Player(
                    spawnX,
                    spawnY,
                    new ThreadCapturingInputController(seenWorkerThreads),
                    "P" + i,
                    0,
                    "#FFFFFF"));
            gameState.addSpawnPosition(spawnX, spawnY);
        }

        GameEngine engine = new GameEngine(gameState);
        engine.start();
        try {
            LockSupport.parkNanos(WAIT_NANOS);
        } finally {
            engine.stop();
        }

        assertEquals(playerCount, seenWorkerThreads.size(),
                "Expected one dedicated player worker thread per player");
        for (int i = 0; i < playerCount; i++) {
            assertTrue(seenWorkerThreads.contains("PlayerLoop-" + i),
                    "Missing worker thread PlayerLoop-" + i);
        }
    }

    @Test
    @DisplayName("Two players overlapping the same item in one tick should yield exactly one winner")
    void testSingleWinnerWhenTwoPlayersCollectSameItemInSameTick() {
        GameState gameState = new GameState(1200, 800, MatchMode.MULTIPLAYER_LAST_SURVIVOR);

        CyclicBarrier firstTickBarrier = new CyclicBarrier(2);
        double spawnX = 420.0;
        double spawnY = 320.0;

        Player p1 = new Player(
                spawnX,
                spawnY,
                new FirstTickBarrierInputController(firstTickBarrier),
                "P1",
                0,
                "#FFFFFF",
                false,
                null,
                null,
                null,
                0.0);
        Player p2 = new Player(
                spawnX,
                spawnY,
                new FirstTickBarrierInputController(firstTickBarrier),
                "P2",
                0,
                "#00FFFF",
                false,
                null,
                null,
                null,
                0.0);

        gameState.addPlayer(p1);
        gameState.addPlayer(p2);

        CollectProbeItem item = new CollectProbeItem(
                spawnX + p1.getWidth() / 2.0,
                spawnY + p1.getHeight() / 2.0,
                40.0);
        gameState.addItem(item);

        GameEngine engine = new GameEngine(gameState);
        engine.start();
        try {
            LockSupport.parkNanos(WAIT_NANOS);
        } finally {
            engine.stop();
        }

        assertTrue(item.isCollected(), "Item should be collected when both players overlap it");
        assertEquals(1, gameState.getTeamInventories().size(),
                "Exactly one inventory should receive the item");

        int claimedItems = 0;
        for (var inventory : gameState.getTeamInventories().values()) {
            while (inventory.claim() != null) {
                claimedItems++;
            }
        }

        assertEquals(1, claimedItems,
                "Exactly one player must win the same-tick collection race");
    }
}
