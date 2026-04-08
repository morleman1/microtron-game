package com.morleman.microtron.input;

import java.util.List;
import java.util.Random;

import com.morleman.microtron.game.FreezeItemFieldZone;
import com.morleman.microtron.game.GameState;
import com.morleman.microtron.game.SlowItemFieldZone;
import com.morleman.microtron.items.FreezeItemField;
import com.morleman.microtron.items.Item;
import com.morleman.microtron.items.ShieldItem;
import com.morleman.microtron.items.SlowItemField;
import com.morleman.microtron.models.BotDifficulty;
import com.morleman.microtron.models.Direction;
import com.morleman.microtron.models.Player;
import com.morleman.microtron.models.TrailSegment;

public class BotInputController implements InputController {

    private static final double FIELD_ITEM_TRIGGER_RADIUS = 120.0;

    private final GameState gameState;
    private final BotDifficulty difficulty;
    private final Random rng;
    private Player botPlayer;
    private long lastDecisionTime = 0;
    private Item lastInventoryItem = null;
    private long itemAcquiredTimeMs = 0;
    private final long decisionCooldownMs;          // Time between AI decisions in ms (higher = slower reactions)
    private final double rayLength;                 // Forward lookahead distance for obstacle/space probing
    private final double collisionHitboxHalf;       // Bot drives like trails and walls are extra thick
    private final double panicTurnDistance;         // Emergency turn threshold when forward space is getting low (like Toms skill)
    private final double safeTurnDistance;          // Minimum clear space needed before committing to a turn
    private final double targetSeekMinForward;      // Minimum forward clearance before switching to enemy-chase behavior
    private final double sideAdvantageTurnDistance; // Distance where side-route checks become preferred over straight driving
    private final double targetTurnBias;            // Target-alignment weight in steering score (higher = more aggressive chosen track towards the target, even if space is tighter)
    private final double randomTurnChance;
    private final double mistakeChance;             // Chance of intentional "human-like" suboptimal turn choices
    private final double itemSeekChance;            // Base probability to commit to item pursuit when in seek radius
    private final double itemSeekRadius;            // Maximum distance where pickups are considered worth chasing
    private final double itemSeekImproveThreshold;  // Required steering-score gain to turn toward an item target
    private final double shieldItemUseChance;        // Base willingness to trigger shield behavior
    private final double itemUseRadius;             // Enemy proximity needed for item-use checks

    public BotInputController(GameState gameState) {
        this(gameState, BotDifficulty.REGULAR);
    }

    public BotInputController(GameState gameState, BotDifficulty difficulty) {
        this(gameState, difficulty, new Random());
    }

    public BotInputController(GameState gameState, BotDifficulty difficulty, Random rng) {
        this.gameState = gameState;
        this.difficulty = difficulty == null ? BotDifficulty.REGULAR : difficulty;
        this.rng = rng == null ? new Random() : rng;

        long cooldownMs;
        double configuredRayLength;
        double configuredCollisionHitboxHalf;
        double configuredPanicTurnDistance;
        double configuredSafeTurnDistance;
        double configuredTargetSeekMinForward;
        double configuredSideAdvantageTurnDistance;
        double configuredTargetTurnBias;
        double configuredRandomTurnChance;
        double configuredMistakeChance;
        double configuredItemSeekChance;
        double configuredItemSeekRadius;
        double configuredItemSeekImproveThreshold;
        double configuredShieldItemUseChance;
        double configuredItemUseRadius;

        switch (this.difficulty) {
            case EASY -> {
                cooldownMs = 500;
                configuredRayLength = 250.0;
                configuredCollisionHitboxHalf = 2.0;
                configuredPanicTurnDistance = 25.0;
                configuredSafeTurnDistance = 45.0;
                configuredTargetSeekMinForward = 60.0;
                configuredSideAdvantageTurnDistance = 60.0;
                configuredTargetTurnBias = 1.05;
                configuredRandomTurnChance = 0.06;
                configuredMistakeChance = 0.2;
                configuredItemSeekChance = 0.7;
                configuredItemSeekRadius = 500.0;
                configuredItemSeekImproveThreshold = 30.0;
                configuredShieldItemUseChance = 0.50;
                configuredItemUseRadius = 70.0;
            }
            default -> {
                cooldownMs = 200;
                configuredRayLength = 300.0;
                configuredCollisionHitboxHalf = 2.0;
                configuredPanicTurnDistance = 27.0;
                configuredSafeTurnDistance = 45.0;
                configuredTargetSeekMinForward = 55.0;
                configuredSideAdvantageTurnDistance = 82.0;
                configuredTargetTurnBias = 1.05;
                configuredRandomTurnChance = 0.03;
                configuredMistakeChance = 0.01;
                configuredItemSeekChance = 0.8;
                configuredItemSeekRadius = 800.0;
                configuredItemSeekImproveThreshold = 22.0;
                configuredShieldItemUseChance = 0.50;
                configuredItemUseRadius = 60.0;
            }

            case HARD -> {
                cooldownMs = 80;
                configuredRayLength = 450.0;
                configuredCollisionHitboxHalf = 2.0;
                configuredPanicTurnDistance = 42.0;
                configuredSafeTurnDistance = 55.0;
                configuredTargetSeekMinForward = 30.0;
                configuredSideAdvantageTurnDistance = 95.0;
                configuredTargetTurnBias = 1.25;
                configuredRandomTurnChance = 0.0;
                configuredMistakeChance = 0.0;
                configuredItemSeekChance = 1.0;
                configuredItemSeekRadius = 1500.0;
                configuredItemSeekImproveThreshold = 16.0;
                configuredShieldItemUseChance = 0.75;
                configuredItemUseRadius = 60.0;
            }
        }

        this.decisionCooldownMs = cooldownMs;
        this.rayLength = configuredRayLength;
        this.collisionHitboxHalf = configuredCollisionHitboxHalf;
        this.panicTurnDistance = configuredPanicTurnDistance;
        this.safeTurnDistance = configuredSafeTurnDistance;
        this.targetSeekMinForward = configuredTargetSeekMinForward;
        this.sideAdvantageTurnDistance = configuredSideAdvantageTurnDistance;
        this.targetTurnBias = configuredTargetTurnBias;
        this.randomTurnChance = configuredRandomTurnChance;
        this.mistakeChance = configuredMistakeChance;
        this.itemSeekChance = configuredItemSeekChance;
        this.itemSeekRadius = configuredItemSeekRadius;
        this.itemSeekImproveThreshold = configuredItemSeekImproveThreshold;
        this.shieldItemUseChance = configuredShieldItemUseChance;
        this.itemUseRadius = configuredItemUseRadius;
    }

    public void setPlayer(Player botPlayer) {
        this.botPlayer = botPlayer;
    }

    @Override
    public Direction getNextDirection(Direction current) {
        if (botPlayer == null) return current;

        long now = System.currentTimeMillis();
        if (now - lastDecisionTime < decisionCooldownMs) {
            return current;
        }
        lastDecisionTime = now;

        Direction left = getLeft(current);
        Direction right = getRight(current);

        double distForward = castRay(current);
        double distLeft = castRay(left);
        double distRight = castRay(right);

        if (distForward < panicTurnDistance) {
            return chooseSaferTurn(left, right, distLeft, distRight);
        }

        Direction fieldTrapDirection = maybeInterceptEnemyInOwnedField(
                current, left, right, distForward, distLeft, distRight);
        if (fieldTrapDirection != null) {
            return fieldTrapDirection;
        }

        // Greedy bot doesn´t want to ignore nearby pickups
        Direction itemDirection = maybeSeekItem(current, left, right, distForward, distLeft, distRight);
        if (itemDirection != null) {
            return itemDirection;
        }

        if (distForward < sideAdvantageTurnDistance) {
            double sideAdvantageThreshold = difficulty == BotDifficulty.HARD ? 62.0 : 40.0;
            boolean sideTurnAllowed = difficulty != BotDifficulty.HARD
                    || distForward < safeTurnDistance * 1.35;
            if (sideTurnAllowed) {
                if (distLeft - distForward > sideAdvantageThreshold && distLeft > safeTurnDistance) {
                    return left;
                }
                if (distRight - distForward > sideAdvantageThreshold && distRight > safeTurnDistance) {
                    return right;
                }
            }
        }

        Player target = getClosestEnemy();
        if (target != null && distForward > targetSeekMinForward) {
            double dx = target.getX() - botPlayer.getX();
            double dy = target.getY() - botPlayer.getY();
            double improveThreshold = switch (difficulty) {
                case EASY -> 35.0;
                case REGULAR -> 18.0;
                case HARD -> 8.0;
            };
            Direction targetDirection = chooseTargetDirection(current, left, right, dx, dy,
                    distForward, distLeft, distRight, improveThreshold);
            if (targetDirection != current) {
                return targetDirection;
            }
        }

        if ((difficulty != BotDifficulty.HARD || target != null)
                && distForward > safeTurnDistance * 2.2
                && rng.nextDouble() < randomTurnChance) {
            Direction exploratory = rng.nextBoolean() ? left : right;
            double exploratoryDist = exploratory == left ? distLeft : distRight;
            if (exploratoryDist > safeTurnDistance) {
                return exploratory;
            }
        }

        if ((difficulty != BotDifficulty.HARD || target != null)
                && rng.nextDouble() < mistakeChance
                && distForward > safeTurnDistance * 1.8) {
            boolean leftSafe = distLeft > safeTurnDistance;
            boolean rightSafe = distRight > safeTurnDistance;
            if (leftSafe && rightSafe) {
                return rng.nextBoolean() ? left : right;
            }
            if (leftSafe) return left;
            if (rightSafe) return right;
        }

        return current;
    }

    @Override
    public boolean consumeItemUse() {
        if (botPlayer == null) return false;

        Item item = getCurrentInventoryItem();
        if (item == null) return false;

        long now = System.currentTimeMillis();
        if (item != lastInventoryItem) {
            lastInventoryItem = item;
            itemAcquiredTimeMs = now;
            return false;
        }

        long heldForMs = now - itemAcquiredTimeMs;
        long minHoldMs = minimumItemHoldMs();

        if (item instanceof ShieldItem) {
            if (botPlayer.hasShieldMode()) {
                return false;
            }

            double distForward = castRay(botPlayer.getCurrentDirection());
            boolean imminentCollision = distForward < panicTurnDistance * 1.6;
            boolean nearbyThreat = hasNearbyOpponent(itemUseRadius * shieldThreatRadiusMultiplier());
            if (heldForMs < minHoldMs && !imminentCollision) {
                return false;
            }
            if (imminentCollision || nearbyThreat) {
                return true;
            }
            if (difficulty == BotDifficulty.HARD) {
                return false;
            }
            return rng.nextDouble() < shieldItemUseChance * shieldFallbackUseFactor();
        }

        if (item instanceof SlowItemField || item instanceof FreezeItemField) {
            if (heldForMs < minHoldMs) {
                return false;
            }
            return hasNearbyOpponent(FIELD_ITEM_TRIGGER_RADIUS);
        }

        return false;
    }

    private Direction maybeSeekItem(Direction current, Direction left, Direction right,
                                    double distForward, double distLeft, double distRight) {
        Item targetItem = getClosestItem();
        if (targetItem == null) {
            return null;
        }

        double dx = targetItem.getX() - botPlayer.getX();
        double dy = targetItem.getY() - botPlayer.getY();
        double distSq = dx * dx + dy * dy;
        if (distSq > itemSeekRadius * itemSeekRadius) {
            return null;
        }

        double veryCloseRatio = closeItemSeekRatio();
        boolean veryCloseItem = distSq <= (itemSeekRadius * veryCloseRatio) * (itemSeekRadius * veryCloseRatio);
        if (!veryCloseItem && rng.nextDouble() >= itemSeekChance * normalItemSeekChanceMultiplier()) {
            return null;
        }

        double seekThreshold = veryCloseItem
                ? Math.max(2.0, itemSeekImproveThreshold * closeItemImproveThresholdFactor())
                : itemSeekImproveThreshold;

        return chooseTargetDirection(current, left, right, dx, dy, distForward, distLeft, distRight, seekThreshold);
    }

    private Direction maybeInterceptEnemyInOwnedField(Direction current, Direction left, Direction right,
                                                       double distForward, double distLeft, double distRight) {
        Player trappedEnemy = getEnemyInsideOwnedField();
        if (trappedEnemy == null) {
            return null;
        }

        if (rng.nextDouble() > interceptCommitChance()) {
            return null;
        }

        double enemyCx = trappedEnemy.getX() + trappedEnemy.getWidth() / 2.0;
        double enemyCy = trappedEnemy.getY() + trappedEnemy.getHeight() / 2.0;
        Direction enemyDir = trappedEnemy.getCurrentDirection();

        double leadDistance = switch (difficulty) {
            case EASY -> 18.0;
            case REGULAR -> 26.0;
            case HARD -> 36.0;
        };

        // Predict a point ahead and offset perpendicular to cut off escape paths.
        double aheadX = enemyCx + enemyDir.dx() * leadDistance;
        double aheadY = enemyCy + enemyDir.dy() * leadDistance;
        double perpendicularOffset = switch (difficulty) {
            case EASY -> 18.0;
            case REGULAR -> 26.0;
            case HARD -> 34.0;
        };

        double leftPerpX = -enemyDir.dy();
        double leftPerpY = enemyDir.dx();
        double rightPerpX = enemyDir.dy();
        double rightPerpY = -enemyDir.dx();

        double botCx = botPlayer.getX() + botPlayer.getWidth() / 2.0;
        double botCy = botPlayer.getY() + botPlayer.getHeight() / 2.0;

        double leftTargetX = aheadX + leftPerpX * perpendicularOffset;
        double leftTargetY = aheadY + leftPerpY * perpendicularOffset;
        double rightTargetX = aheadX + rightPerpX * perpendicularOffset;
        double rightTargetY = aheadY + rightPerpY * perpendicularOffset;

        double leftDistSq = sq(leftTargetX - botCx) + sq(leftTargetY - botCy);
        double rightDistSq = sq(rightTargetX - botCx) + sq(rightTargetY - botCy);

        double targetX;
        double targetY;
        if (leftDistSq <= rightDistSq) {
            targetX = leftTargetX;
            targetY = leftTargetY;
        } else {
            targetX = rightTargetX;
            targetY = rightTargetY;
        }

        return chooseTargetDirection(
                current,
                left,
                right,
                targetX - botCx,
                targetY - botCy,
                distForward,
                distLeft,
                distRight,
                Math.max(3.0, itemSeekImproveThreshold * interceptImproveThresholdFactor()));
    }

    private double closeItemSeekRatio() {
        return switch (difficulty) {
            case EASY -> 0.30;
            case REGULAR -> 0.45;
            case HARD -> 0.60;
        };
    }

    private double normalItemSeekChanceMultiplier() {
        return switch (difficulty) {
            case EASY -> 0.85;
            case REGULAR -> 1.0;
            case HARD -> 1.20;
        };
    }

    private double closeItemImproveThresholdFactor() {
        return switch (difficulty) {
            case EASY -> 0.28;
            case REGULAR -> 0.20;
            case HARD -> 0.10;
        };
    }

    private double interceptCommitChance() {
        return switch (difficulty) {
            case EASY -> 0.35;
            case REGULAR -> 0.70;
            case HARD -> 1.00;
        };
    }

    private double interceptImproveThresholdFactor() {
        return switch (difficulty) {
            case EASY -> 0.55;
            case REGULAR -> 0.35;
            case HARD -> 0.20;
        };
    }

    private double shieldThreatRadiusMultiplier() {
        return switch (difficulty) {
            case EASY -> 1.10;
            case REGULAR -> 1.35;
            case HARD -> 1.65;
        };
    }

    private double shieldFallbackUseFactor() {
        return switch (difficulty) {
            case EASY -> 0.10;
            case REGULAR -> 0.22;
            case HARD -> 0.35;
        };
    }

    private long minimumItemHoldMs() {
        return switch (difficulty) {
            case EASY -> 380L;
            case REGULAR -> 300L;
            case HARD -> 240L;
        };
    }

    private Direction chooseTargetDirection(Direction current, Direction left, Direction right,
                                            double dx, double dy,
                                            double distForward, double distLeft, double distRight,
                                            double improveThreshold) {
        double currentScore = directionScore(current, dx, dy, distForward);
        double leftScore = directionScore(left, dx, dy, distLeft);
        double rightScore = directionScore(right, dx, dy, distRight);

        double minTurnClearance = difficulty == BotDifficulty.HARD
            ? Math.max(8.0, panicTurnDistance * 0.95)
            : safeTurnDistance;

        boolean leftValid = distLeft > minTurnClearance && leftScore > currentScore + improveThreshold;
        boolean rightValid = distRight > minTurnClearance && rightScore > currentScore + improveThreshold;

        if (leftValid || rightValid) {
            if (leftValid && rightValid) {
                return leftScore >= rightScore ? left : right;
            }
            return leftValid ? left : right;
        }

        return current;
    }

    private Item getCurrentInventoryItem() {
        return gameState.getTeamInventory(inventoryKey()).peek();
    }

    private Player getEnemyInsideOwnedField() {
        Player enemy = getEnemyInsideOwnedFreezeField();
        if (enemy != null) {
            return enemy;
        }
        return getEnemyInsideOwnedSlowField();
    }

    private Player getEnemyInsideOwnedFreezeField() {
        List<FreezeItemFieldZone> zones = gameState.getFreezeItemFieldZones();
        for (FreezeItemFieldZone zone : zones) {
            if (!isZoneOwnedByBotOrTeam(zone.getOwnerTeam(), zone.getOwnerPlayerIndex())) {
                continue;
            }
            Player enemy = findClosestEnemyInZone(zone.getCenterX(), zone.getCenterY(), zone.getRadius());
            if (enemy != null) {
                return enemy;
            }
        }
        return null;
    }

    private Player getEnemyInsideOwnedSlowField() {
        List<SlowItemFieldZone> zones = gameState.getSlowItemFieldZones();
        for (SlowItemFieldZone zone : zones) {
            if (!isZoneOwnedByBotOrTeam(zone.getOwnerTeam(), zone.getOwnerPlayerIndex())) {
                continue;
            }
            Player enemy = findClosestEnemyInZone(zone.getCenterX(), zone.getCenterY(), zone.getRadius());
            if (enemy != null) {
                return enemy;
            }
        }
        return null;
    }

    private boolean isZoneOwnedByBotOrTeam(int ownerTeam, int ownerPlayerIndex) {
        if (botPlayer.getTeam() != 0) {
            return ownerTeam != 0 && ownerTeam == botPlayer.getTeam();
        }

        int botIndex = gameState.getPlayers().indexOf(botPlayer);
        return botIndex >= 0 && ownerPlayerIndex == botIndex;
    }

    private Player findClosestEnemyInZone(double centerX, double centerY, double radius) {
        double radiusSq = radius * radius;
        Player closest = null;
        double minDistSq = Double.MAX_VALUE;

        for (Player player : gameState.getPlayers()) {
            if (!isEnemy(player)) {
                continue;
            }

            double playerCx = player.getX() + player.getWidth() / 2.0;
            double playerCy = player.getY() + player.getHeight() / 2.0;
            double dx = playerCx - centerX;
            double dy = playerCy - centerY;
            double distSq = dx * dx + dy * dy;

            if (distSq <= radiusSq && distSq < minDistSq) {
                minDistSq = distSq;
                closest = player;
            }
        }

        return closest;
    }

    private Item getClosestItem() {
        List<Item> items = gameState.getItems();
        Item closest = null;
        double minDistSq = Double.MAX_VALUE;
        double botCenterX = botPlayer.getX() + botPlayer.getWidth() / 2.0;
        double botCenterY = botPlayer.getY() + botPlayer.getHeight() / 2.0;

        for (Item item : items) {
            if (item.isCollected()) continue;

            double dx = item.getX() - botCenterX;
            double dy = item.getY() - botCenterY;
            double distSq = dx * dx + dy * dy;

            if (distSq < minDistSq) {
                minDistSq = distSq;
                closest = item;
            }
        }

        return closest;
    }

    private boolean hasNearbyOpponent(double radius) {
        double radiusSq = radius * radius;
        double botCenterX = botPlayer.getX() + botPlayer.getWidth() / 2.0;
        double botCenterY = botPlayer.getY() + botPlayer.getHeight() / 2.0;
        for (Player player : gameState.getPlayers()) {
            if (!isEnemy(player)) continue;

            double playerCenterX = player.getX() + player.getWidth() / 2.0;
            double playerCenterY = player.getY() + player.getHeight() / 2.0;
            double dx = playerCenterX - botCenterX;
            double dy = playerCenterY - botCenterY;
            if (dx * dx + dy * dy <= radiusSq) {
                return true;
            }
        }
        return false;
    }

    private int inventoryKey() {
        if (botPlayer.getTeam() != 0) {
            return botPlayer.getTeam();
        }

        int playerIndex = gameState.getPlayers().indexOf(botPlayer);
        return playerIndex >= 0 ? -(playerIndex + 1) : -1;
    }

    private double directionScore(Direction dir, double dx, double dy, double clearanceDist) {
        double alignment = dir.dx() * dx + dir.dy() * dy;
        return alignment * targetTurnBias + clearanceDist * 0.9;
    }

    private boolean isEnemy(Player player) {
        if (player == botPlayer || !player.isAlive()) {
            return false;
        }
        return botPlayer.getTeam() <= 0 || player.getTeam() != botPlayer.getTeam();
    }

    private static double sq(double v) {
        return v * v;
    }

    private double castRay(Direction dir) {
        double startX = botPlayer.getX() + botPlayer.getWidth() / 2.0;
        double startY = botPlayer.getY() + botPlayer.getHeight() / 2.0;
        double endX = startX + dir.dx() * rayLength;
        double endY = startY + dir.dy() * rayLength;

        TrailSegment ray = new TrailSegment(startX, startY, endX, endY);
        double closestDist = rayLength;

        double halfW = botPlayer.getWidth() / 2.0;
        double halfH = botPlayer.getHeight() / 2.0;
        double wallDist = switch (dir) {
            case LEFT -> startX - halfW;
            case RIGHT -> gameState.getWidth() - (startX + halfW);
            case UP -> startY - halfH;
            case DOWN -> gameState.getHeight() - (startY + halfH);
        };
        wallDist = Math.max(0.0, wallDist - collisionHitboxHalf);
        closestDist = Math.min(closestDist, wallDist);

        for (Player p : gameState.getPlayers()) {
            if (!p.isAlive()) continue;
            boolean isSelf = (p == botPlayer);
            if (p.checkCollision(ray, collisionHitboxHalf, isSelf)) {
                double trailPenalty = switch (difficulty) {
                    case EASY -> 18.0;
                    case REGULAR -> 20.0;
                    case HARD -> 28.0;
                };
                closestDist = Math.min(closestDist, trailPenalty);
            }
        }
        return closestDist;
    }

    private Player getClosestEnemy() {
        Player closest = null;
        double minDistSq = Double.MAX_VALUE;

        for (Player p : gameState.getPlayers()) {
            if (p == botPlayer || !p.isAlive()) continue;
            if (botPlayer.getTeam() > 0 && p.getTeam() == botPlayer.getTeam()) continue;

            double dx = p.getX() - botPlayer.getX();
            double dy = p.getY() - botPlayer.getY();
            double distSq = dx * dx + dy * dy;

            if (distSq < minDistSq) {
                minDistSq = distSq;
                closest = p;
            }
        }
        return closest;
    }

    private Direction chooseSaferTurn(Direction left, Direction right, double distLeft, double distRight) {
        if (Math.abs(distLeft - distRight) < 6.0) {
            return rng.nextBoolean() ? left : right;
        }
        Direction safer = distLeft > distRight ? left : right;
        Direction riskier = safer == left ? right : left;
        if (difficulty == BotDifficulty.EASY
                && distLeft > panicTurnDistance * 1.4
                && distRight > panicTurnDistance * 1.4
                && rng.nextDouble() < 0.02) {
            return riskier;
        }
        return safer;
    }

    private Direction getLeft(Direction dir) {
        return switch (dir) {
            case UP -> Direction.LEFT;
            case DOWN -> Direction.RIGHT;
            case LEFT -> Direction.DOWN;
            case RIGHT -> Direction.UP;
        };
    }

    private Direction getRight(Direction dir) {
        return switch (dir) {
            case UP -> Direction.RIGHT;
            case DOWN -> Direction.LEFT;
            case LEFT -> Direction.UP;
            case RIGHT -> Direction.DOWN;
        };
    }
}

