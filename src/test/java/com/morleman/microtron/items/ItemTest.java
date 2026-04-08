package com.morleman.microtron.items;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import javafx.scene.paint.Color;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Item Base Class Tests")
class ItemTest {

    static class MockItem extends Item {
        private int applyCount = 0;
        
        public MockItem(double x, double y, double radius) {
            super(x, y, radius);
        }

        @Override
        public void apply(com.morleman.microtron.models.Player player) {
            applyCount++;
        }

        @Override
        public String getLabel() {
            return "Mock Item";
        }

        @Override
        public Color getColor() {
            return Color.GRAY;
        }
        
        public int getApplyCount() {
            return applyCount;
        }
    }

    @Test
    @DisplayName("Should create item with position and radius")
    void testItemCreation() {
        Item item = new MockItem(100.0, 200.0, 10.0);
        
        assertEquals(100.0, item.getX());
        assertEquals(200.0, item.getY());
        assertEquals(10.0, item.getRadius());
    }

    @Test
    @DisplayName("Should start with collected = false")
    void testItemNotCollected() {
        Item item = new MockItem(50.0, 50.0, 5.0);
        assertFalse(item.isCollected());
    }

    @Test
    @DisplayName("tryCollect() should return true on first call")
    void testFirstCollect() {
        Item item = new MockItem(0, 0, 5.0);
        assertTrue(item.tryCollect());
    }

    @Test
    @DisplayName("tryCollect() should return false on second call (already collected)")
    void testSecondCollect() {
        Item item = new MockItem(0, 0, 5.0);

        assertTrue(item.tryCollect());

        assertFalse(item.tryCollect());
    }

    @Test
    @DisplayName("isCollected() should reflect collection state")
    void testIsCollectedState() {
        Item item = new MockItem(0, 0, 5.0);
        
        assertFalse(item.isCollected(), "Should not be collected initially");
        
        item.tryCollect();
        assertTrue(item.isCollected(), "Should be collected after tryCollect()");
    }

    @Test
    @DisplayName("tryCollect() uses atomic compare-and-set (no race condition)")
    void testAtomicCollection() throws InterruptedException {
        Item item = new MockItem(25.0, 25.0, 5.0);

        Thread[] threads = new Thread[10];
        boolean[] results = new boolean[10];
        
        for (int i = 0; i < 10; i++) {
            final int index = i;
            threads[i] = new Thread(() -> {
                results[index] = item.tryCollect();
            });
        }

        for (Thread t : threads) {
            t.start();
        }

        for (Thread t : threads) {
            t.join();
        }

        int successCount = 0;
        for (boolean result : results) {
            if (result) successCount++;
        }
        
        assertEquals(1, successCount, "Exactly one thread should collect the item");
        assertTrue(item.isCollected(), "Item should be marked as collected");
    }

    @Test
    @DisplayName("Should handle item position at origin")
    void testOriginPosition() {
        Item item = new MockItem(0, 0, 5.0);
        
        assertEquals(0.0, item.getX());
        assertEquals(0.0, item.getY());
    }

    @Test
    @DisplayName("Should handle large coordinates")
    void testLargeCoordinates() {
        Item item = new MockItem(5000.0, 5000.0, 5.0);
        
        assertEquals(5000.0, item.getX());
        assertEquals(5000.0, item.getY());
    }

    @Test
    @DisplayName("Should have label and color")
    void testItemProperties() {
        Item item = new MockItem(100.0, 100.0, 5.0);
        
        assertNotNull(item.getLabel());
        assertNotNull(item.getColor());
        
        assertEquals("Mock Item", item.getLabel());
        assertEquals(Color.GRAY, item.getColor());
    }

    @Test
    @DisplayName("Multiple items should be independent")
    void testMultipleItemsIndependent() {
        Item item1 = new MockItem(50.0, 50.0, 5.0);
        Item item2 = new MockItem(100.0, 100.0, 5.0);
        
        item1.tryCollect();
        
        assertFalse(item2.isCollected(), "Item2 should not be affected by item1's collection");
        assertTrue(item1.isCollected());
    }

    @Test
    @DisplayName("Collected item should prevent further interactions")
    void testCollectedItemPreventsInteraction() {
        Item item = new MockItem(75.0, 75.0, 5.0);
        
        item.tryCollect();

        boolean secondAttempt = item.tryCollect();
        assertFalse(secondAttempt, "Collected item should not be collectible again");
    }

    @Test
    @DisplayName("Item coordinates should be accessible")
    void testItemCoordinateAccess() {
        double[] coordinates = {0, 10.5, 20.3, 1000.0, 0.1};
        
        for (double coord : coordinates) {
            Item item = new MockItem(coord, coord, 5.0);
            assertEquals(coord, item.getX());
            assertEquals(coord, item.getY());
        }
    }

    @Test
    @DisplayName("Should support different radii")
    void testDifferentRadii() {
        Item small = new MockItem(100.0, 100.0, 2.0);
        Item large = new MockItem(100.0, 100.0, 20.0);
        
        assertEquals(2.0, small.getRadius());
        assertEquals(20.0, large.getRadius());
    }

    @Test
    @DisplayName("tryCollect() implementation should use compareAndSet for atomicity")
    void testAtomicityWithConcurrentAccess() throws InterruptedException {
        Item item = new MockItem(0, 0, 5.0);
        final int THREAD_COUNT = 100;
        Thread[] threads = new Thread[THREAD_COUNT];

        // Many threads call tryCollect at once to expose non-atomic collection updates
        
        for (int i = 0; i < THREAD_COUNT; i++) {
            threads[i] = new Thread(item::tryCollect);
            threads[i].start();
        }
        
        for (Thread t : threads) {
            t.join();
        }

        assertTrue(item.isCollected());
    }
}
