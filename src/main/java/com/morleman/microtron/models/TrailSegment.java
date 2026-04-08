package com.morleman.microtron.models;

import javafx.geometry.Rectangle2D;

/**
 * A single axis-aligned trail segment: a straight line from a fixed start point
 * to a mutable end point.
 * volatile end for thread safety
 */
public final class TrailSegment {

    private final double startX;
    private final double startY;
    private volatile double endX;
    private volatile double endY;

    TrailSegment(double startX, double startY) {
        this.startX = startX;
        this.startY = startY;
        this.endX   = startX;
        this.endY   = startY;
    }

    public TrailSegment(double startX, double startY, double endX, double endY) {
        this.startX = startX;
        this.startY = startY;
        this.endX   = endX;
        this.endY   = endY;
    }

   // sets the end point
    void extendTo(double ex, double ey) {
        this.endX = ex;
        this.endY = ey;
    }

    public Rectangle2D toBounds(double halfThickness) {
        double minX = Math.min(startX, endX) - halfThickness;
        double minY = Math.min(startY, endY) - halfThickness;
        double maxX = Math.max(startX, endX) + halfThickness;
        double maxY = Math.max(startY, endY) + halfThickness;
        return new Rectangle2D(minX, minY, maxX - minX, maxY - minY);
    }

    // fast overlap check for two axis-aligned segments (+ their hitbox half sizes)
    // no Rectangle2D allocations here, so this is the method for per-tick collision checks
    public static boolean overlaps(TrailSegment a, double halfA,
                                   TrailSegment b, double halfB) {
        double aMinX = Math.min(a.startX, a.endX) - halfA;
        double aMaxX = Math.max(a.startX, a.endX) + halfA;
        double aMinY = Math.min(a.startY, a.endY) - halfA;
        double aMaxY = Math.max(a.startY, a.endY) + halfA;

        double bMinX = Math.min(b.startX, b.endX) - halfB;
        double bMaxX = Math.max(b.startX, b.endX) + halfB;
        double bMinY = Math.min(b.startY, b.endY) - halfB;
        double bMaxY = Math.max(b.startY, b.endY) + halfB;

        return aMinX <= bMaxX && aMaxX >= bMinX
            && aMinY <= bMaxY && aMaxY >= bMinY;
    }

    // in px
    public double length() {
        return Math.abs(endX - startX) + Math.abs(endY - startY);
    }

    public double startX() { return startX; }
    public double startY() { return startY; }
    public double endX()   { return endX; }
    public double endY()   { return endY; }
}
