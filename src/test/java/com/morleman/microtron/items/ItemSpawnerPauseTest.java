package com.morleman.microtron.items;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.morleman.microtron.game.GamePhase;
import com.morleman.microtron.game.GameState;
import com.morleman.microtron.game.MatchMode;

@DisplayName("ItemSpawner pause behavior tests")
class ItemSpawnerPauseTest {

    @Test
    @DisplayName("Spawner should not add items while game is paused")
    void testNoSpawnWhilePaused() {
        GameState gameState = new GameState(1000, 700, MatchMode.MULTIPLAYER_LAST_SURVIVOR);
        gameState.setPhase(GamePhase.PAUSED);

        ItemSpawner spawner = new ItemSpawner(gameState);
        try {
            invokeSpawnAndReschedule(spawner);
            assertTrue(gameState.getItems().isEmpty(),
                    "No items should be spawned while the game is paused");
        } finally {
            spawner.stop();
        }
    }

    @Test
    @DisplayName("Spawner should add an item while game is playing")
    void testSpawnWhilePlaying() {
        GameState gameState = new GameState(1000, 700, MatchMode.MULTIPLAYER_LAST_SURVIVOR);
        gameState.setPhase(GamePhase.PLAYING);

        ItemSpawner spawner = new ItemSpawner(gameState);
        try {
            invokeSpawnAndReschedule(spawner);
            assertEquals(1, gameState.getItems().size(),
                    "Exactly one item should be spawned when game is playing");
        } finally {
            spawner.stop();
        }
    }

    private static void invokeSpawnAndReschedule(ItemSpawner spawner) {
        try {
            Method spawnMethod = ItemSpawner.class.getDeclaredMethod("spawnAndReschedule");
            spawnMethod.setAccessible(true);
            spawnMethod.invoke(spawner);
        } catch (NoSuchMethodException | IllegalAccessException e) {
            fail("Could not access ItemSpawner.spawnAndReschedule(): " + e.getMessage());
        } catch (InvocationTargetException e) {
            fail("ItemSpawner.spawnAndReschedule() threw: " + e);
        }
    }
}
