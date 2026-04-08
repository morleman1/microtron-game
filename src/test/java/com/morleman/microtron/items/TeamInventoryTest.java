package com.morleman.microtron.items;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("TeamInventory Concurrency Tests")
class TeamInventoryTest {

    static class MockItem extends Item {
        private final String id;
        
        public MockItem(String id) {
            super(0, 0, 5.0);
            this.id = id;
        }

        @Override
        public void apply(com.morleman.microtron.models.Player player) {
            // Item effects are irrelevant for inventory queue semantics
        }

        @Override
        public String getLabel() {
            return "Mock-" + id;
        }

        @Override
        public javafx.scene.paint.Color getColor() {
            return javafx.scene.paint.Color.BLUE;
        }
        
        public String getId() {
            return id;
        }
    }

    @Test
    @DisplayName("offer() should store item and return true on first call")
    void testOfferSuccess() {
        TeamInventory inventory = new TeamInventory();
        Item item = new MockItem("A");
        
        assertTrue(inventory.offer(item));
        assertEquals(item, inventory.peek());
    }

    @Test
    @DisplayName("offer() should queue multiple items")
    void testOfferWhenOccupied() {
        TeamInventory inventory = new TeamInventory();
        Item item1 = new MockItem("A");
        Item item2 = new MockItem("B");
        
        assertTrue(inventory.offer(item1));
        assertTrue(inventory.offer(item2), "Second offer should be queued");

        assertEquals(item1, inventory.peek());
        assertEquals(item1, inventory.claim());
        assertEquals(item2, inventory.claim());
    }

    @Test
    @DisplayName("claim() should return items in FIFO order")
    void testClaimSuccess() {
        TeamInventory inventory = new TeamInventory();
        Item itemA = new MockItem("A");
        Item itemB = new MockItem("B");
        
        inventory.offer(itemA);
        inventory.offer(itemB);
        
        assertEquals(itemA, inventory.claim());
        assertEquals(itemB, inventory.claim());
        assertNull(inventory.peek(), "Queue should be empty after both claims");
    }

    @Test
    @DisplayName("claim() should return null when slot empty")
    void testClaimWhenEmpty() {
        TeamInventory inventory = new TeamInventory();
        
        assertNull(inventory.claim());
    }

    @Test
    @DisplayName("Concurrent offers should enqueue all offered items")
    void testConcurrentOffers() throws InterruptedException {
        TeamInventory inventory = new TeamInventory();
        Item[] items = {
            new MockItem("A"),
            new MockItem("B"),
            new MockItem("C"),
            new MockItem("D"),
            new MockItem("E"),
        };
        
        Thread[] threads = new Thread[items.length];
        boolean[] results = new boolean[items.length];

        for (int i = 0; i < items.length; i++) {
            final int index = i;
            threads[i] = new Thread(() -> {
                results[index] = inventory.offer(items[index]);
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
        
        assertEquals(items.length, successCount, "All offers should succeed");

        int drained = 0;
        while (inventory.claim() != null) {
            drained++;
        }
        assertEquals(items.length, drained, "Queue should contain all offered items");
    }

    @Test
    @DisplayName("Concurrent claim() calls should have exactly one winner")
    void testConcurrentClaims() throws InterruptedException {
        TeamInventory inventory = new TeamInventory();
        Item item = new MockItem("A");
        inventory.offer(item);
        
        Thread[] threads = new Thread[10];
        Item[] claimedItems = new Item[10];

        for (int i = 0; i < 10; i++) {
            final int index = i;
            threads[i] = new Thread(() -> {
                claimedItems[index] = inventory.claim();
            });
        }

        for (Thread t : threads) {
            t.start();
        }

        for (Thread t : threads) {
            t.join();
        }

        int claimCount = 0;
        for (Item claimed : claimedItems) {
            if (claimed != null) claimCount++;
        }
        
        assertEquals(1, claimCount, "Exactly one claim should succeed");
        assertNull(inventory.peek(), "Slot should be empty after successful claim");
    }

    @Test
    @DisplayName("offer() followed by claim() from different threads")
    void testOfferThenClaimRace() throws InterruptedException {
        TeamInventory inventory = new TeamInventory();
        Item item = new MockItem("A");

        // Small start offsets make both outcomes likely: claim before offer and claim after offer
        Thread offerer = new Thread(() -> {
            try {
                Thread.sleep(10);
                inventory.offer(item);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        
        Thread claimer = new Thread(() -> {
            try {
                Thread.sleep(5);
                Item claimed = inventory.claim();
                assertTrue(claimed == null || claimed == item);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        
        offerer.start();
        claimer.start();
        
        offerer.join();
        claimer.join();
    }

    @RepeatedTest(5)
    @DisplayName("Multiple offers and claims stress test")
    void testStressOffersAndClaims() throws InterruptedException {
        TeamInventory inventory = new TeamInventory();

        Thread[] offerers = new Thread[20];
        Item[] items = new Item[20];
        boolean[] offerResults = new boolean[20];
        
        for (int i = 0; i < 20; i++) {
            items[i] = new MockItem(String.valueOf(i));
            final int index = i;
            offerers[i] = new Thread(() -> {
                offerResults[index] = inventory.offer(items[index]);
            });
            offerers[i].start();
        }
        
        for (Thread t : offerers) {
            t.join();
        }

        long successCount = java.util.stream.IntStream.range(0, 20)
            .filter(i -> offerResults[i])
            .count();
        
        assertEquals(20, successCount, "All offers should succeed");

        int drained = 0;
        while (inventory.claim() != null) {
            drained++;
        }
        assertEquals(20, drained, "Inventory should contain all queued items");
    }

    @Test
    @DisplayName("peek() should not modify state (non-destructive read)")
    void testPeekNonDestructive() {
        TeamInventory inventory = new TeamInventory();
        Item item = new MockItem("A");
        
        inventory.offer(item);

        assertEquals(item, inventory.peek());
        assertEquals(item, inventory.peek());
        assertEquals(item, inventory.peek());

        assertNotNull(inventory.claim());
    }
}
