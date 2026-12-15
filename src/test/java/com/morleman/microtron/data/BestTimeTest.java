package com.morleman.microtron.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("BestTime ranking")
class BestTimeTest {

    private static final LocalDate DAY_1 = LocalDate.of(2026, 12, 1);
    private static final LocalDate DAY_2 = LocalDate.of(2026, 12, 2);

    @Test
    @DisplayName("keeps only the three longest times, longest first")
    void keepsTopThreeDescending() {
        List<BestTime> ranked = BestTime.ranked(List.of(
                new BestTime("Anna", 10.0, DAY_1),
                new BestTime("Anna", 42.5, DAY_1),
                new BestTime("Anna", 5.0, DAY_2),
                new BestTime("Anna", 30.0, DAY_2)));

        assertEquals(List.of(42.5, 30.0, 10.0),
                ranked.stream().map(BestTime::seconds).toList());
    }

    @Test
    @DisplayName("older entry wins a tie")
    void olderEntryWinsTie() {
        BestTime older = new BestTime("Anna", 20.0, DAY_1);
        BestTime newer = new BestTime("Anna", 20.0, DAY_2);

        List<BestTime> ranked = BestTime.ranked(List.of(newer, older));

        assertSame(older, ranked.get(0));
        assertSame(newer, ranked.get(1));
    }

    @Test
    @DisplayName("blank name falls back to default, others are stripped")
    void normalizesName() {
        assertEquals("Spieler", new BestTime("  ", 1.0, DAY_1).playerName());
        assertEquals("Spieler", new BestTime(null, 1.0, DAY_1).playerName());
        assertEquals("Max", new BestTime(" Max ", 1.0, DAY_1).playerName());
    }

    @Test
    @DisplayName("empty input gives empty list")
    void emptyInput() {
        assertTrue(BestTime.ranked(List.of()).isEmpty());
    }
}
