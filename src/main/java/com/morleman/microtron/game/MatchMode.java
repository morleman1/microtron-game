package com.morleman.microtron.game;

/**
 * Unified match mode descriptor for gameplay rules
 */
public enum MatchMode {
    SOLO_SURVIVAL(GameMode.SINGLEPLAYER, false, false, false),
    MULTIPLAYER_LAST_SURVIVOR(GameMode.MULTIPLAYER, false, false, false),
    MULTIPLAYER_TIMED(GameMode.MULTIPLAYER, true, true, false),
    MULTIPLAYER_KILLS(GameMode.MULTIPLAYER, true, false, true);

    private final GameMode category;
    private final boolean usesRespawn;
    private final boolean usesTimer;
    private final boolean usesKillTarget;

    MatchMode(GameMode category, boolean usesRespawn, boolean usesTimer, boolean usesKillTarget) {
        this.category = category;
        this.usesRespawn = usesRespawn;
        this.usesTimer = usesTimer;
        this.usesKillTarget = usesKillTarget;
    }

    public GameMode getCategory() {
        return category;
    }

    public boolean isSingleplayer() {
        return category == GameMode.SINGLEPLAYER;
    }

    public boolean usesRespawn() {
        return usesRespawn;
    }

    public boolean usesTimer() {
        return usesTimer;
    }

    public boolean usesKillTarget() {
        return usesKillTarget;
    }

    public boolean isLastSurvivorMode() {
        return this == MULTIPLAYER_LAST_SURVIVOR;
    }
}
