package com.morleman.microtron.models;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("BotDifficulty Enum Tests")
class BotDifficultyTest {

    @Test
    @DisplayName("Should have EASY difficulty")
    void testEasyDifficulty() {
        BotDifficulty difficulty = BotDifficulty.EASY;
        assertNotNull(difficulty);
        assertEquals("EASY", difficulty.name());
    }

    @Test
    @DisplayName("Should have REGULAR difficulty")
    void testRegularDifficulty() {
        BotDifficulty difficulty = BotDifficulty.REGULAR;
        assertNotNull(difficulty);
        assertEquals("REGULAR", difficulty.name());
    }

    @Test
    @DisplayName("Should have HARD difficulty")
    void testHardDifficulty() {
        BotDifficulty difficulty = BotDifficulty.HARD;
        assertNotNull(difficulty);
        assertEquals("HARD", difficulty.name());
    }

    @Test
    @DisplayName("Should have exactly 3 difficulty levels")
    void testDifficultyCount() {
        BotDifficulty[] difficulties = BotDifficulty.values();
        assertEquals(3, difficulties.length);
    }

    @Test
    @DisplayName("All difficulties should be distinct")
    void testAllDistinct() {
        BotDifficulty easy = BotDifficulty.EASY;
        BotDifficulty regular = BotDifficulty.REGULAR;
        BotDifficulty hard = BotDifficulty.HARD;
        
        assertNotEquals(easy, regular);
        assertNotEquals(easy, hard);
        assertNotEquals(regular, hard);
    }

    @Test
    @DisplayName("Should be able to iterate over all difficulties")
    void testIterateAllDifficulties() {
        BotDifficulty[] difficulties = BotDifficulty.values();
        
        boolean hasEasy = false;
        boolean hasRegular = false;
        boolean hasHard = false;
        
        for (BotDifficulty d : difficulties) {
            if (d == BotDifficulty.EASY) hasEasy = true;
            if (d == BotDifficulty.REGULAR) hasRegular = true;
            if (d == BotDifficulty.HARD) hasHard = true;
        }
        
        assertTrue(hasEasy && hasRegular && hasHard);
    }

    @Test
    @DisplayName("BotDifficulty.valueOf should work for valid names")
    void testValueOf() {
        assertEquals(BotDifficulty.EASY, BotDifficulty.valueOf("EASY"));
        assertEquals(BotDifficulty.REGULAR, BotDifficulty.valueOf("REGULAR"));
        assertEquals(BotDifficulty.HARD, BotDifficulty.valueOf("HARD"));
    }

    @Test
    @DisplayName("BotDifficulty.valueOf should throw exception for invalid names")
    void testValueOfInvalid() {
        assertThrows(IllegalArgumentException.class, 
            () -> BotDifficulty.valueOf("IMPOSSIBLE"));
    }

    @Test
    @DisplayName("Difficulties should have consistent ordering")
    void testOrdering() {
        BotDifficulty[] difficulties = BotDifficulty.values();
        
        // Verify order: EASY -> REGULAR -> HARD
        assertEquals(BotDifficulty.EASY, difficulties[0]);
        assertEquals(BotDifficulty.REGULAR, difficulties[1]);
        assertEquals(BotDifficulty.HARD, difficulties[2]);
    }
}
