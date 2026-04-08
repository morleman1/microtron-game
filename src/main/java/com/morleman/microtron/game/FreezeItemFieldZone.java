package com.morleman.microtron.game;

/**
 * Active area effect created by FreezeItemField
 */
public final class FreezeItemFieldZone {

    private final double centerX;
    private final double centerY;
    private final double radius;
    private final int ownerTeam;
    private final int ownerPlayerIndex;
    private double remainingSeconds;

    public FreezeItemFieldZone(double centerX, double centerY, double radius,
                             int ownerTeam, int ownerPlayerIndex, double remainingSeconds) {
        this.centerX = centerX;
        this.centerY = centerY;
        this.radius = radius;
        this.ownerTeam = ownerTeam;
        this.ownerPlayerIndex = ownerPlayerIndex;
        this.remainingSeconds = remainingSeconds;
    }

    public double getCenterX() { return centerX; }
    public double getCenterY() { return centerY; }
    public double getRadius() { return radius; }
    public int getOwnerTeam() { return ownerTeam; }
    public int getOwnerPlayerIndex() { return ownerPlayerIndex; }

    public void tick(double dt) {
        remainingSeconds = Math.max(0.0, remainingSeconds - dt);
    }

    public boolean isExpired() {
        return remainingSeconds <= 0.0;
    }
}

