package com.morleman.microtron.game;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.DoubleAdder;

import com.morleman.microtron.items.Item;
import com.morleman.microtron.items.TeamInventory;
import com.morleman.microtron.models.Player;

/**
 * Single source of truth for the game world
 * Game-logic writes stuff, FX render reads
 */
public class GameState {

    private final List<Player> players = new CopyOnWriteArrayList<>();
    private final List<Player> playersView = Collections.unmodifiableList(players);
    private volatile GamePhase phase = GamePhase.PLAYING;
    private final double width;
    private final double height;
    private final MatchMode matchMode;

    // automatically creates snapshot without locking
    // item spawner can add an item while game loop iterates
    private final List<Item> items = new CopyOnWriteArrayList<>();
    private final List<Item> itemsView = Collections.unmodifiableList(items);

    // concurrent is concurrent friendly :)
    private final ConcurrentHashMap<Integer, TeamInventory> teamInventories =
            new ConcurrentHashMap<>();
    private final Map<Integer, TeamInventory> teamInventoriesView = Collections.unmodifiableMap(teamInventories);
    private final List<SlowItemFieldZone> slowItemFieldZones = new CopyOnWriteArrayList<>();
    private final List<SlowItemFieldZone> slowItemFieldZonesView = Collections.unmodifiableList(slowItemFieldZones);
    private final List<FreezeItemFieldZone> freezeItemFieldZones = new CopyOnWriteArrayList<>();
    private final List<FreezeItemFieldZone> freezeItemFieldZonesView = Collections.unmodifiableList(freezeItemFieldZones);

    private final DoubleAdder survivalTimeSec = new DoubleAdder();

    private volatile double timedDurationSec = 0.0;
    private volatile double timedRemainingSec = 0.0;

    private volatile int killTarget = 0;

    private final List<double[]> spawnPositions = new CopyOnWriteArrayList<>();

    public GameState(double width, double height, MatchMode matchMode) {
        this.width           = width;
        this.height          = height;
        this.matchMode       = matchMode;
    }

    public void addPlayer(Player p) { players.add(p); }
    public List<Player> getPlayers() { return playersView; }

    public void addItem(Item item)    { items.add(item); }
    public void removeItem(Item item) { items.remove(item); }
    public List<Item> getItems()      { return itemsView; }

    // concurrentHashmap.computeIfAbsent
    public TeamInventory getTeamInventory(int key) {
        return teamInventories.computeIfAbsent(key, k -> new TeamInventory());
    }

    public Map<Integer, TeamInventory> getTeamInventories() {
        return teamInventoriesView;
    }

    public void addSlowItemFieldZone(SlowItemFieldZone zone) { slowItemFieldZones.add(zone); }
    public boolean removeSlowItemFieldZone(SlowItemFieldZone zone) { return slowItemFieldZones.remove(zone); }
    public List<SlowItemFieldZone> getSlowItemFieldZones()   { return slowItemFieldZonesView; }
    public void addFreezeItemFieldZone(FreezeItemFieldZone zone) { freezeItemFieldZones.add(zone); }
    public boolean removeFreezeItemFieldZone(FreezeItemFieldZone zone) { return freezeItemFieldZones.remove(zone); }
    public List<FreezeItemFieldZone> getFreezeItemFieldZones()   { return freezeItemFieldZonesView; }

    public double getWidth()  { return width; }
    public double getHeight() { return height; }

    public GamePhase getPhase()              { return phase; }
    public void      setPhase(GamePhase p)   { this.phase = p; }

    public boolean isPlaying()  { return phase == GamePhase.PLAYING; }
    public boolean isGameOver() { return phase == GamePhase.GAME_OVER; }

    public MatchMode getMatchMode()      { return matchMode; }
    public GameMode  getGameMode()       { return matchMode.getCategory(); }
    public boolean   isSingleplayer()    { return matchMode.isSingleplayer(); }

    public boolean isMultiplayer()       { return !isSingleplayer(); }

    public double getSurvivalTimeSec()       { return survivalTimeSec.sum(); }
    public void   addSurvivalTime(double dt) { survivalTimeSec.add(dt); }

    public boolean isTimedMode()          { return matchMode.usesTimer(); }
    public boolean isKillsMode()          { return matchMode.usesKillTarget(); }
    public boolean isRespawnMode()        { return matchMode.usesRespawn(); }
    public boolean isLastSurvivorMode()   { return matchMode.isLastSurvivorMode(); }

    public double getTimedDurationSec()            { return timedDurationSec; }
    public void   setTimedDurationSec(double secs) { this.timedDurationSec = secs; this.timedRemainingSec = secs; }

    public double getTimedRemainingSec()            { return timedRemainingSec; }
    public void   subtractTimedRemaining(double dt) { this.timedRemainingSec = Math.max(0, timedRemainingSec - dt); }
    public boolean isTimedExpired()                 { return timedRemainingSec <= 0 && timedDurationSec > 0; }

    public int  getKillTarget()              { return killTarget; }
    public void setKillTarget(int target)    { this.killTarget = target; }

    public void addSpawnPosition(double x, double y) { spawnPositions.add(new double[]{x, y}); }
    public double[] getSpawnPosition(int index)       { return Arrays.copyOf(spawnPositions.get(index), 2); }
}


