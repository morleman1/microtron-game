package com.morleman.microtron.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("CosmeticIdNormalizer Tests")
class CosmeticIdNormalizerTest {

    @Test
    @DisplayName("Prefix detection should classify cosmetic IDs correctly")
    void testPrefixDetection() {
        assertTrue(Catalogs.isTrailSkinId("skin_blue"));
        assertFalse(Catalogs.isTrailSkinId("player_skin_bike"));

        assertTrue(Catalogs.isPlayerSkinId("player_skin_bike"));
        assertTrue(Catalogs.isPlayerSkinId("playerskin_bike"));
        assertFalse(Catalogs.isPlayerSkinId("skin_blue"));
    }

    @Test
    @DisplayName("Player skin normalization should support canonical and legacy IDs")
    void testPlayerSkinNormalization() {
        assertEquals("bike", Catalogs.normalizePlayerSkinBaseName("player_skin_bike"));
        assertEquals("bike", Catalogs.normalizePlayerSkinBaseName("playerskin_bike"));
        assertEquals("bike", Catalogs.normalizePlayerSkinBaseName("bike"));
        assertEquals("", Catalogs.normalizePlayerSkinBaseName(null));

        assertEquals("player_skin_bike", Catalogs.toCanonicalPlayerSkinId("bike"));
        assertNull(Catalogs.toCanonicalPlayerSkinId(""));
    }

    @Test
    @DisplayName("Humanization and trail labels should produce stable display names")
    void testDisplayNameHelpers() {
        assertEquals("Blue Trail", Catalogs.trailDisplayName("skin_blue", "Standard"));
        assertEquals("customTrail", Catalogs.trailDisplayName("skin_customTrail", "Standard"));
        assertEquals("Standard", Catalogs.trailDisplayName(null, "Standard"));

        assertEquals("Final Boss Theme", Catalogs.humanizeToken("final-boss_theme"));
        assertEquals("", Catalogs.humanizeToken(""));
    }
}
