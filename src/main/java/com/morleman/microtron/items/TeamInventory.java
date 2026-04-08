package com.morleman.microtron.items;

import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Thread-safe FIFO item inventory shared by all players on a team
 * not size limited
 */
public class TeamInventory {

    private final ConcurrentLinkedQueue<Item> queue = new ConcurrentLinkedQueue<>();

    /** Adds an item to the end of the queue. */
    public boolean offer(Item item) {
        if (item == null) return false;
        return queue.offer(item);
    }

    // null if empty
    public Item claim() {
        return queue.poll();
    }

    // shows the next item without removing it
    public Item peek() {
        return queue.peek();
    }
}
