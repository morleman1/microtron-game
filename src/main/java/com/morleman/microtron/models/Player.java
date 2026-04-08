package com.morleman.microtron.models;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import com.morleman.microtron.input.InputController;

/**
 * Core player model — position, direction, trail segments, and collision data
 * pos, dir, alive are volatile
 * segment lists are guarded by a ReadWriteLock
 * active edited trails are volatile
 */
public class Player {

    public static record PositionSnapshot(double x, double y) {}

    private volatile PositionSnapshot position;
    private final double speed; // pixels per second
    private volatile double speedFactor = 1.0;
    private volatile Direction currentDirection = Direction.UP;
    private volatile boolean alive = true;

    private final String name;
    private int          team;
    private final String color; // hex, e.g. "#00FFFF"
    private final String equippedTrailSkin;
    private final String equippedPlayerSkin;
    private final String equippedDeathSound;

    private double width  = 30;
    private double height = 30;

    static final double TRAIL_HALF_THICKNESS = 1.5;

    // in px
    private static final double MAX_TRAIL_LENGTH = 1500.0;

    private final boolean infiniteTrail;

    private final ReadWriteLock lock        = new ReentrantReadWriteLock();
    private final List<TrailSegment> sealedSegments = new ArrayList<>();
    // only sealed segments length!
    private double totalTrailLength = 0.0;

    // how many pixels into the first sealed segment are invisible for snake effect
    private double trimOffset = 0.0;

    private double activeSegmentTrimOffset = 0.0;

    private volatile TrailSegment activeSegment = null;

    // Minimum pixels the player must travel after a turn before the next turn is allowed
    private static final double MIN_TURN_DISTANCE = 4.0;
    private double distanceSinceLastTurn = MIN_TURN_DISTANCE; // pre-filled so first turn is instant

    private final InputController inputController;

    private final AtomicBoolean shieldMode = new AtomicBoolean(false);

    // this stays enabled until the player has one tick with no trail
    // collision, so the effect covers the whole pass instead of just one tick.
    private volatile boolean shieldPassActive = false;

    private final AtomicInteger kills  = new AtomicInteger(0);
    private final AtomicInteger deaths = new AtomicInteger(0);

    private volatile double spawnProtectionRemaining = 0.0;

    public Player(double startX, double startY, InputController inputController,
                  String name, int team, String color) {
        this(startX, startY, inputController, name, team, color, false, null, null, null, 450.0);
    }

    public Player(double startX, double startY, InputController inputController,
                  String name, int team, String color, boolean infiniteTrail, String equippedSkin) {
        this(startX, startY, inputController, name, team, color, infiniteTrail, equippedSkin, null, null, 450.0);
    }

    public Player(double startX, double startY, InputController inputController,
                  String name, int team, String color, boolean infiniteTrail,
                  String equippedTrailSkin, String equippedPlayerSkin,
                  String equippedDeathSound,
                  double speed) {
        this.position = new PositionSnapshot(startX, startY);
        this.inputController = inputController;
        this.name  = name;
        this.team  = team;
        this.color = color;
        this.infiniteTrail = infiniteTrail;
        this.equippedTrailSkin = equippedTrailSkin;
        this.equippedPlayerSkin = equippedPlayerSkin;
        this.equippedDeathSound = equippedDeathSound;
        this.speed = speed;
    }

    public Player(double startX, double startY, InputController inputController,
                  String name, int team, String color, boolean infiniteTrail, String equippedSkin,
                  String equippedDeathSound,
                  double speed) {
        this(startX, startY, inputController, name, team, color, infiniteTrail,
                equippedSkin, null, equippedDeathSound, speed);
    }

    public String getEquippedSkin() {
        return equippedTrailSkin;
    }

    public String getEquippedTrailSkin() {
        return equippedTrailSkin;
    }

    public String getEquippedPlayerSkin() {
        return equippedPlayerSkin;
    }

    public String getEquippedDeathSound() {
        return equippedDeathSound;
    }

    public void update(double deltaTime) {
        if (!alive) return;

        double effectiveSpeed = speed * speedFactor;
        double stepDist = effectiveSpeed * deltaTime;
        distanceSinceLastTurn += stepDist;

        Direction newDirection = currentDirection;
        if (inputController != null && distanceSinceLastTurn >= MIN_TURN_DISTANCE) {
            newDirection = inputController.getNextDirection(currentDirection);
        }
        boolean dirChanged = newDirection != currentDirection;
        if (dirChanged) distanceSinceLastTurn = 0.0;
        currentDirection = newDirection;

        PositionSnapshot prevPos = position;
        double newX = prevPos.x() + currentDirection.dx() * effectiveSpeed * deltaTime;
        double newY = prevPos.y() + currentDirection.dy() * effectiveSpeed * deltaTime;
        position = new PositionSnapshot(newX, newY);

        double cx = newX + width  / 2.0;
        double cy = newY + height / 2.0;

        // Don't build trail while spawn protection is active
        if (spawnProtectionRemaining > 0) {
            clearTrail();
            return;
        }

        lock.writeLock().lock();
        try {
            if (dirChanged || activeSegment == null) {
                if (activeSegment != null) {
                    totalTrailLength += activeSegment.length();
                    sealedSegments.add(activeSegment);
                    // When sealedSegments is empty the active segment carries its
                    // own trim offset; promote it to the sealed-segment trimOffset
                    if (trimOffset == 0.0) {
                        trimOffset = activeSegmentTrimOffset;
                    }
                    activeSegmentTrimOffset = 0.0;
                }
                activeSegment = new TrailSegment(cx, cy);
            } else {
                activeSegment.extendTo(cx, cy);
            }
            trimTrail();
        } finally {
            lock.writeLock().unlock();
        }
    }

    private void trimTrail() {
        if (infiniteTrail) return;

        double activeLen = (activeSegment == null) ? 0.0 : activeSegment.length();

        if (sealedSegments.isEmpty()) {
            // No sealed segments to trim from; trim the active segment's visible start
            double excess = activeLen - activeSegmentTrimOffset - MAX_TRAIL_LENGTH;
            if (excess > 0) {
                activeSegmentTrimOffset += excess;
            }
            return;
        }

        double required = totalTrailLength + activeLen - MAX_TRAIL_LENGTH;
        if (required <= trimOffset) return;
        trimOffset = required;
        while (!sealedSegments.isEmpty() && trimOffset >= sealedSegments.get(0).length()) {
            TrailSegment oldest = sealedSegments.remove(0);
            trimOffset       -= oldest.length();
            totalTrailLength -= oldest.length();
        }
        if (sealedSegments.isEmpty()) trimOffset = 0.0;
        if (trimOffset < 0)           trimOffset = 0.0;
    }

    // reentrant read/write
    public void forEachSealedSegmentTrimmed(BiConsumer<TrailSegment, Double> action) {
        lock.readLock().lock();
        try {
            for (int i = 0; i < sealedSegments.size(); i++) {
                action.accept(sealedSegments.get(i), i == 0 ? trimOffset : 0.0);
            }
        } finally {
            lock.readLock().unlock();
        }
    }

    public int forEachSealedSegmentFrom(int fromIndex, Consumer<TrailSegment> action) {
        lock.readLock().lock();
        try {
            int size = sealedSegments.size();
            for (int i = fromIndex; i < size; i++) {
                action.accept(sealedSegments.get(i));
            }
            return size;
        } finally {
            lock.readLock().unlock();
        }
    }

    // volatile
    public TrailSegment getActiveSegment() {
        return activeSegment;
    }


    public double getActiveSegmentTrimOffset() {
        return activeSegmentTrimOffset;
    }

    
    private TrailSegment visiblePart(TrailSegment seg) {
        double len = seg.length();
        if (len <= 0 || trimOffset <= 0) return seg;
        if (trimOffset >= len) {
            return new TrailSegment(seg.endX(), seg.endY(), seg.endX(), seg.endY());
        }
        double t = trimOffset / len;
        double tStartX = seg.startX() + (seg.endX() - seg.startX()) * t;
        double tStartY = seg.startY() + (seg.endY() - seg.startY()) * t;
        return new TrailSegment(tStartX, tStartY, seg.endX(), seg.endY());
    }

    // active segment can be skipped for self-collision
    public boolean checkCollision(TrailSegment movementPath, double hitboxHalf, boolean isSelf) {
        lock.readLock().lock();
        try {
            int size  = sealedSegments.size();
            int limit = isSelf ? Math.max(0, size - 1) : size;

            for (int i = 0; i < limit; i++) {
                TrailSegment seg = sealedSegments.get(i);
                // The tail of the oldest segment may be visually trimmed
                // use exactly the visible portion so the hitbox matches the drawn trail
                TrailSegment testSeg = (i == 0 && trimOffset > 0) ? visiblePart(seg) : seg;
                if (TrailSegment.overlaps(movementPath, hitboxHalf,
                                          testSeg, TRAIL_HALF_THICKNESS)) {
                    return true;
                }
            }

            if (!isSelf && activeSegment != null) {
                if (TrailSegment.overlaps(movementPath, hitboxHalf,
                                          activeSegment, TRAIL_HALF_THICKNESS)) {
                    return true;
                }
            }
            return false;
        } finally {
            lock.readLock().unlock();
        }
    }

    public void clearTrail() {
        lock.writeLock().lock();
        try {
            sealedSegments.clear();
            activeSegment = null;
            totalTrailLength = 0.0;
            trimOffset = 0.0;
            activeSegmentTrimOffset = 0.0;
        } finally {
            lock.writeLock().unlock();
        }
    }


    public PositionSnapshot getPositionSnapshot() { return position; }
    public double getX()       { return position.x(); }
    public double getY()       { return position.y(); }
    public void   setX(double x) {
        PositionSnapshot p = position;
        position = new PositionSnapshot(x, p.y());
    }
    public void   setY(double y) {
        PositionSnapshot p = position;
        position = new PositionSnapshot(p.x(), y);
    }

    public double getWidth()   { return width; }
    public double getHeight()  { return height; }
    public void   setSize(double w, double h) { this.width = w; this.height = h; }

    public Direction getCurrentDirection() { return currentDirection; }
    public boolean   isAlive()             { return alive; }
    public void      setAlive(boolean a)   {
        this.alive = a;
        if (!a) clearTrail();
    }

    public String getName()  { return name; }
    public int    getTeam()  { return team; }
    public void   setTeam(int team) { this.team = team; }
    public String getColor() { return color; }
    public void   setSpeedFactor(double factor) { this.speedFactor = Math.max(0.01, factor); }

    
    public void activateShield() {
        shieldMode.set(true);
        shieldPassActive = false;
    }

    public boolean consumeShield() {
        if (shieldPassActive) {
            return true;
        }
        if (shieldMode.compareAndSet(true, false)) {
            shieldPassActive = true;
            return true;
        }
        return false;
    }

    public void clearShieldPass() {
        shieldPassActive = false;
    }

    public boolean hasShieldMode() {
        return shieldMode.get() || shieldPassActive;
    }

    public boolean consumeItemUse() {
        return inputController != null && inputController.consumeItemUse();
    }

    public boolean hasActiveInput() {
        return inputController != null && inputController.hasActiveInput();
    }

    public int  getKills()              { return kills.get(); }
    public void addKill()               { kills.incrementAndGet(); }
    public int  getDeaths()             { return deaths.get(); }
    public void addDeath()              { deaths.incrementAndGet(); }

    public boolean hasSpawnProtection()             { return spawnProtectionRemaining > 0; }
    public double  getSpawnProtectionRemaining()    { return spawnProtectionRemaining; }
    public void    setSpawnProtection(double secs)  { this.spawnProtectionRemaining = secs; }
    public void    tickSpawnProtection(double dt)   { spawnProtectionRemaining = Math.max(0, spawnProtectionRemaining - dt); }

    public void respawn(double spawnX, double spawnY, double protectionSecs) {
        clearTrail();
        this.position = new PositionSnapshot(spawnX, spawnY);
        this.currentDirection = Direction.UP;
        this.distanceSinceLastTurn = MIN_TURN_DISTANCE;
        this.alive = true;
        this.spawnProtectionRemaining = protectionSecs;
    }
}


