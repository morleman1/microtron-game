package com.morleman.microtron.items;

import java.util.concurrent.atomic.AtomicBoolean;

import com.morleman.microtron.models.Player;

import javafx.scene.paint.Color;

/**
 * Base class for all pickable items that spawn on the arena
 */
public abstract class Item {

    private final double x;
    private final double y;
    private final double radius;

    private final AtomicBoolean collected = new AtomicBoolean(false);

    protected Item(double x, double y, double radius) {
        this.x      = x;
        this.y      = y;
        this.radius = radius;
    }

    // as always: we love CAS
    public boolean tryCollect() {
        return collected.compareAndSet(false, true);
    }

    public boolean isCollected() {
        return collected.get();
    }

    public abstract void apply(Player player);

    public abstract Color  getColor();
    public abstract String getLabel();

    public double getX()      { return x; }
    public double getY()      { return y; }
    public double getRadius() { return radius; }
}
