package com.morleman.microtron.game;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.morleman.microtron.items.FreezeItemField;
import com.morleman.microtron.items.Item;
import com.morleman.microtron.items.ItemSpawner;
import com.morleman.microtron.items.SlowItemField;
import com.morleman.microtron.items.TeamInventory;
import com.morleman.microtron.models.Player;
import com.morleman.microtron.models.TrailSegment;

/**
 * Handles all stuff that needs to be updated each tick: player movement, collision detection,
 * item collection and use, and win condition checks
 */
public class GameEngine implements Runnable {

    private static final int    TICKS_PER_SECOND            = 144;
    private static final double COLLISION_HITBOX_HALF       = 2.0;
    private static final double SPAWN_PROTECTION_SECS       = 1.0;
    private static final double RESPAWN_DELAY_SECS          = 2.0;
    private static final double SLOW_ITEM_FIELD_RADIUS      = 120.0;
    private static final double SLOW_ITEM_FIELD_DURATION_SECS   = 6.0;
    private static final double SLOW_ITEM_FIELD_FACTOR      = 0.25;
    private static final double FREEZE_ITEM_FIELD_RADIUS    = 120.0;
    private static final double FREEZE_ITEM_FIELD_DURATION_SECS = 2.5;
    private static final double COIN_REWARD_INTERVAL_SECS   = 6.0;
    private static final int    COIN_REWARD_PER_INTERVAL    = 1;

    private final GameState gameState;
    private volatile boolean running = false;
    private Thread gameThread;
    private final ItemSpawner itemSpawner;
    private final Object workerLock = new Object();
    private final List<ExecutorService> playerExecutors = new ArrayList<>();

    private double[] prevTickCenterX;
    private double[] prevTickCenterY;

    private double[] respawnTimers;
    private double playtimeCheckTimer = 0.0;

    public GameEngine(GameState gameState) {
        this.gameState   = gameState;
        this.itemSpawner = new ItemSpawner(gameState);
    }

    public void start() {
        if (running) return;
        running = true;
        itemSpawner.start();
        gameThread = new Thread(this, "GameLoop");
        gameThread.setDaemon(true);
        gameThread.start();
    }

    public void stop() {
        running = false;
        itemSpawner.stop();
        try {
            if (gameThread != null) gameThread.join(500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        shutdownPlayerWorkers();
    }

    @Override
    public void run() {
        initTrailTracking();

        long lastTime = System.nanoTime();
        final double nsPerTick = 1_000_000_000.0 / TICKS_PER_SECOND;
        double delta = 0;

        try {
            while (running && !gameState.isGameOver()) {
                if (!gameState.isPlaying()) {
                    sleepQuietly(100);
                    lastTime = System.nanoTime();
                    continue;
                }

                long now = System.nanoTime();
                delta += (now - lastTime) / nsPerTick;
                lastTime = now;

                boolean ticked = false;
                while (delta >= 1) {
                    tick(1.0 / TICKS_PER_SECOND);
                    delta--;
                    ticked = true;
                }

                // hybrid because we want precise timing, but at the same time we don´t want to burn CPU with busy waiting
                if (!ticked) {
                    double remaining = 1.0 - delta;
                    if (remaining > 0) {
                        long sleepNs = (long) (remaining * nsPerTick) - 1_000_000;
                        if (sleepNs > 0) {
                            java.util.concurrent.locks.LockSupport.parkNanos(sleepNs);
                        }
                        while ((System.nanoTime() - lastTime) / nsPerTick < 1.0) {
                            Thread.onSpinWait();
                        }
                    }
                }
            }
        } finally {
            running = false;
            shutdownPlayerWorkers();
        }
    }

    private void tick(double dt) {
        if (gameState.isSingleplayer()) {
            gameState.addSurvivalTime(dt);
        }

        // Reward the player if he actually plays the game, and not just let the bike run
        // against the wall (like respawning and doing nothing)
        playtimeCheckTimer += dt;
        if (playtimeCheckTimer >= COIN_REWARD_INTERVAL_SECS) {
            playtimeCheckTimer -= COIN_REWARD_INTERVAL_SECS;
            boolean hasActiveInput = gameState.getPlayers().stream()
                    .anyMatch(com.morleman.microtron.models.Player::hasActiveInput);
            if (hasActiveInput) {
                com.morleman.microtron.data.SaveManager.getInstance().addCoins(COIN_REWARD_PER_INTERVAL);
            }
        }

        if (gameState.isTimedMode()) {
            gameState.subtractTimedRemaining(dt);
            if (gameState.isTimedExpired()) {
                gameState.setPhase(GamePhase.GAME_OVER);
                return;
            }
        }

        // Snapshot once per tick for worker threads
        List<Player> players = List.copyOf(gameState.getPlayers());
        ensureTrackingCapacity(players);
        ensurePlayerWorkersCapacity(players.size());

        updateSlowItemFields(dt);
        updateFreezeItemFields(dt);
        applySlowItemFieldEffects(players);
        boolean[] frozenPlayers = computeFrozenPlayers(players);

        updatePlayers(players, frozenPlayers, dt);

        checkItemCollection(players);
        checkItemUse(players);
        checkCollisions(players);
    }

    private void updatePlayers(List<Player> players, boolean[] frozenPlayers, double dt) {
        if (players.isEmpty()) return;

        boolean respawnMode = gameState.isRespawnMode();
        List<Future<?>> futures = new ArrayList<>(players.size());

        for (int i = 0; i < players.size(); i++) {
            final int playerIndex = i;
            final Player player = players.get(i);
                final boolean frozen = frozenPlayers[i];
            futures.add(playerWorkerAt(playerIndex)
                    .submit(() -> updateSinglePlayer(player, playerIndex, frozen, dt, respawnMode)));
        }

        awaitPlayerUpdates(futures);
    }

    private void updateSinglePlayer(Player player, int playerIndex, boolean frozen,
                                    double dt, boolean respawnMode) {
        if (respawnMode) {
            if (player.isAlive()) {
                player.tickSpawnProtection(dt);
            } else {
                respawnTimers[playerIndex] += dt;
                if (respawnTimers[playerIndex] >= RESPAWN_DELAY_SECS) {
                    respawnTimers[playerIndex] = 0;
                    double[] spawn = gameState.getSpawnPosition(playerIndex);
                    player.respawn(spawn[0], spawn[1], SPAWN_PROTECTION_SECS);
                    prevTickCenterX[playerIndex] = player.getX() + player.getWidth() / 2.0;
                    prevTickCenterY[playerIndex] = player.getY() + player.getHeight() / 2.0;
                }
            }
        }

        if (!player.isAlive()) return;

        // Snapshot before player pos update
        prevTickCenterX[playerIndex] = player.getX() + player.getWidth() / 2.0;
        prevTickCenterY[playerIndex] = player.getY() + player.getHeight() / 2.0;

        if (!frozen) {
            player.update(dt);
        }
    }

    private void awaitPlayerUpdates(List<Future<?>> futures) {
        for (Future<?> future : futures) {
            try {
                future.get();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                gameState.setPhase(GamePhase.GAME_OVER);
                running = false;
                throw new IllegalStateException("Interrupted while waiting for player updates", e);
            } catch (ExecutionException e) {
                gameState.setPhase(GamePhase.GAME_OVER);
                running = false;
                throw new IllegalStateException("Player update task failed", e.getCause());
            }
        }
    }

    private void initTrailTracking() {
        List<Player> players = gameState.getPlayers();
        int n = players.size();
        prevTickCenterX = new double[n];
        prevTickCenterY = new double[n];
        respawnTimers = new double[n];
        for (int i = 0; i < n; i++) {
            Player p = players.get(i);
            prevTickCenterX[i] = p.getX() + p.getWidth()  / 2.0;
            prevTickCenterY[i] = p.getY() + p.getHeight() / 2.0;
            respawnTimers[i] = 0;
        }
    }

    private void ensureTrackingCapacity(List<Player> players) {
        if (prevTickCenterX.length >= players.size()) return;
        int oldLen = prevTickCenterX.length;
        int newLen = players.size();
        double[] newPX = new double[newLen];
        double[] newPY = new double[newLen];
        double[] newRT = new double[newLen];
        System.arraycopy(prevTickCenterX, 0, newPX, 0, oldLen);
        System.arraycopy(prevTickCenterY, 0, newPY, 0, oldLen);
        System.arraycopy(respawnTimers, 0, newRT, 0, oldLen);
        for (int i = oldLen; i < newLen; i++) {
            Player p = players.get(i);
            newPX[i] = p.getX() + p.getWidth()  / 2.0;
            newPY[i] = p.getY() + p.getHeight() / 2.0;
            newRT[i] = 0;
        }
        prevTickCenterX = newPX;
        prevTickCenterY = newPY;
        respawnTimers = newRT;
    }

    private void ensurePlayerWorkersCapacity(int playerCount) {
        synchronized (workerLock) {
            while (playerExecutors.size() < playerCount) {
                final int playerIndex = playerExecutors.size();
                ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
                    Thread thread = new Thread(r, "PlayerLoop-" + playerIndex);
                    thread.setDaemon(true);
                    return thread;
                });
                playerExecutors.add(executor);
            }
        }
    }

    private ExecutorService playerWorkerAt(int playerIndex) {
        synchronized (workerLock) {
            return playerExecutors.get(playerIndex);
        }
    }

    private void shutdownPlayerWorkers() {
        List<ExecutorService> executorsToStop;
        synchronized (workerLock) {
            if (playerExecutors.isEmpty()) return;
            executorsToStop = new ArrayList<>(playerExecutors);
            playerExecutors.clear();
        }
        executorsToStop.forEach(ExecutorService::shutdownNow);
    }

    // tryCollect uses CAS internally, so one item can only be claimed once
    private void checkItemCollection(List<Player> players) {
        List<Item> items = gameState.getItems();
        if (items.isEmpty()) return;

        for (int pi = 0; pi < players.size(); pi++) {
            Player player = players.get(pi);
            if (!player.isAlive()) continue;

            double px = player.getX() + player.getWidth()  / 2.0;
            double py = player.getY() + player.getHeight() / 2.0;
            double pr = player.getWidth() / 2.0;

            for (Item item : items) {
                if (item.isCollected()) continue;
                double dx = px - item.getX();
                double dy = py - item.getY();
                double threshold = item.getRadius() + pr;
                if (dx * dx + dy * dy <= threshold * threshold) {
                    if (item.tryCollect()) {
                        int invKey = inventoryKey(player, pi);
                        gameState.getTeamInventory(invKey).offer(item);
                    }
                }
            }
        }
    }

    // claim atomically polls the shared team queue, one claim consumes one item
    private void checkItemUse(List<Player> players) {
        for (int pi = 0; pi < players.size(); pi++) {
            Player player = players.get(pi);
            if (!player.isAlive()) continue;
            if (!player.consumeItemUse()) continue;

            int invKey = inventoryKey(player, pi);
            Item item  = gameState.getTeamInventory(invKey).claim();
            if (item != null) {
                item.apply(player);
                if (item instanceof SlowItemField) {
                    double centerX = player.getX() + player.getWidth() / 2.0;
                    double centerY = player.getY() + player.getHeight() / 2.0;
                    gameState.addSlowItemFieldZone(new SlowItemFieldZone(
                            centerX,
                            centerY,
                            SLOW_ITEM_FIELD_RADIUS,
                            player.getTeam(),
                            pi,
                            SLOW_ITEM_FIELD_DURATION_SECS));
                } else if (item instanceof FreezeItemField) {
                    double centerX = player.getX() + player.getWidth() / 2.0;
                    double centerY = player.getY() + player.getHeight() / 2.0;
                    gameState.addFreezeItemFieldZone(new FreezeItemFieldZone(
                            centerX,
                            centerY,
                            FREEZE_ITEM_FIELD_RADIUS,
                            player.getTeam(),
                            pi,
                            FREEZE_ITEM_FIELD_DURATION_SECS));
                }
            }
        }
    }

    private void updateFreezeItemFields(double dt) {
        for (FreezeItemFieldZone zone : gameState.getFreezeItemFieldZones()) {
            zone.tick(dt);
            if (zone.isExpired()) {
                gameState.removeFreezeItemFieldZone(zone);
            }
        }
    }

    private void updateSlowItemFields(double dt) {
        for (SlowItemFieldZone zone : gameState.getSlowItemFieldZones()) {
            zone.tick(dt);
            if (zone.isExpired()) {
                gameState.removeSlowItemFieldZone(zone);
            }
        }
    }

    private void applySlowItemFieldEffects(List<Player> players) {
        // REcompute speed for all players each tick, so enter/exit is smooth with multiple overlapping zones
        players.forEach(player -> player.setSpeedFactor(1.0));

        List<SlowItemFieldZone> zones = gameState.getSlowItemFieldZones();
        if (zones.isEmpty()) return;

        for (int pi = 0; pi < players.size(); pi++) {
            Player player = players.get(pi);
            if (!player.isAlive()) continue;

            double centerX = player.getX() + player.getWidth() / 2.0;
            double centerY = player.getY() + player.getHeight() / 2.0;

            for (SlowItemFieldZone zone : zones) {
                if (zone.getOwnerPlayerIndex() == pi) continue;
                if (zone.getOwnerTeam() != 0 && zone.getOwnerTeam() == player.getTeam()) continue;

                double dx = centerX - zone.getCenterX();
                double dy = centerY - zone.getCenterY();
                double rr = zone.getRadius() * zone.getRadius();
                if (dx * dx + dy * dy <= rr) {
                    player.setSpeedFactor(SLOW_ITEM_FIELD_FACTOR);
                    break;
                }
            }
        }
    }

    private boolean[] computeFrozenPlayers(List<Player> players) {
        boolean[] frozen = new boolean[players.size()];
        List<FreezeItemFieldZone> zones = gameState.getFreezeItemFieldZones();
        if (zones.isEmpty()) return frozen;

        for (int pi = 0; pi < players.size(); pi++) {
            Player player = players.get(pi);
            if (!player.isAlive()) continue;

            double centerX = player.getX() + player.getWidth() / 2.0;
            double centerY = player.getY() + player.getHeight() / 2.0;

            for (FreezeItemFieldZone zone : zones) {
                if (zone.getOwnerPlayerIndex() == pi) continue;
                if (zone.getOwnerTeam() != 0 && zone.getOwnerTeam() == player.getTeam()) continue;

                double dx = centerX - zone.getCenterX();
                double dy = centerY - zone.getCenterY();
                double rr = zone.getRadius() * zone.getRadius();
                if (dx * dx + dy * dy <= rr) {
                    frozen[pi] = true;
                    break;
                }
            }
        }
        return frozen;
    }

    private static int inventoryKey(Player player, int playerIndex) {
        return player.getTeam() != 0 ? player.getTeam() : -(playerIndex + 1);
    }

    private void checkCollisions(List<Player> players) {
        double arenaW = gameState.getWidth();
        double arenaH = gameState.getHeight();

        for (int i = 0; i < players.size(); i++) {
            Player p = players.get(i);
            if (!p.isAlive()) continue;
            // Spawn protection disables collisions, but movement still continues
            if (p.hasSpawnProtection()) continue;

            // Wall collision
            if (p.getX() < 0 || p.getX() + p.getWidth() > arenaW ||
                p.getY() < 0 || p.getY() + p.getHeight() > arenaH) {
                killPlayer(p, null);
                continue;
            }

            checkTrailCollision(p, prevTickCenterX[i], prevTickCenterY[i], players);
        }

        // Apply non timed end conditions. Timed mode already ends in tick() above
        if (gameState.isKillsMode()) {
            if (checkKillTargetReached(players)) {
                gameState.setPhase(GamePhase.GAME_OVER);
            }
        } else if (gameState.isLastSurvivorMode()) {
            if (isLastSurvivorRoundOver(players)) {
                gameState.setPhase(GamePhase.GAME_OVER);
            }
        } else if (!gameState.isTimedMode() && players.stream().noneMatch(Player::isAlive)) {
            gameState.setPhase(GamePhase.GAME_OVER);
        }
    }

    private boolean isLastSurvivorRoundOver(List<Player> players) {
        long alivePlayers = players.stream().filter(Player::isAlive).count();
        if (alivePlayers <= 1) {
            return true;
        }

        boolean hasTeams = players.stream().anyMatch(p -> p.getTeam() != 0);
        if (!hasTeams) {
            return false;
        }

        java.util.Set<Integer> aliveTeams = players.stream()
                .filter(Player::isAlive)
                .map(Player::getTeam)
                .filter(team -> team != 0)
                .collect(java.util.stream.Collectors.toSet());

        return aliveTeams.size() <= 1;
    }


    // movement is axis aligned, so the swept path is a rect and collision check is exact and cheap
    private boolean checkTrailCollision(Player player, double prevCX,
                                        double prevCY, List<Player> players) {
        double currCX = player.getX() + player.getWidth()  / 2.0;
        double currCY = player.getY() + player.getHeight() / 2.0;

        TrailSegment movementPath = new TrailSegment(prevCX, prevCY, currCX, currCY);

        for (Player other : players) {
            boolean isSelf = (other == player);
            // Friendly fire: skip teammates' trails (team 0 = no team, always collide)
            if (!isSelf && player.getTeam() != 0 && player.getTeam() == other.getTeam()) continue;
            if (!isSelf && other.hasSpawnProtection()) continue;
            if (other.checkCollision(movementPath, COLLISION_HITBOX_HALF, isSelf)) {
                if (player.consumeShield()) {
                    return false;
                }
                else {
                    player.setAlive(false);
                    killPlayer(player, isSelf ? null : other);
                    return true;
                }
            }
        }
        player.clearShieldPass();
        return false;
    }

    private void killPlayer(Player victim, Player killer) {
        victim.setAlive(false);
        if (gameState.isRespawnMode()) {
            victim.addDeath();
            if (killer != null) {
                killer.addKill();
            }
        }
    }


    private boolean checkKillTargetReached(List<Player> players) {
        int target = gameState.getKillTarget();
        if (target <= 0) return false;

        boolean hasTeams = players.stream().anyMatch(p -> p.getTeam() != 0);
        if (hasTeams) {
            // Aggregate kills by team
            java.util.Map<Integer, Integer> teamKills = new java.util.HashMap<>();
            for (Player p : players) {
                int team = p.getTeam();
                if (team == 0) continue;
                teamKills.merge(team, p.getKills(), Integer::sum);
            }
            return teamKills.values().stream().anyMatch(k -> k >= target);
        } else {
            return players.stream().anyMatch(p -> p.getKills() >= target);
        }
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}


