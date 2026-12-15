package com.morleman.microtron.data;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * Singleplayer survival time with the player name and the day it was achieved
 */
public record BestTime(String playerName, double seconds, LocalDate date) {

    public static final int MAX_ENTRIES = 3;
    private static final String FALLBACK_NAME = "Spieler";

    public BestTime {
        playerName = playerName == null || playerName.isBlank() ? FALLBACK_NAME : playerName.strip();
    }

    // On equal times the older entry keeps its place
    private static final Comparator<BestTime> RANKING =
            Comparator.comparingDouble(BestTime::seconds).reversed()
                    .thenComparing(BestTime::date);

    public static List<BestTime> ranked(Collection<BestTime> times) {
        return times.stream().sorted(RANKING).limit(MAX_ENTRIES).toList();
    }
}
