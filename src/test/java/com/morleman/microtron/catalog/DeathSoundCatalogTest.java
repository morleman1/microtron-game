package com.morleman.microtron.catalog;

import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("DeathSoundCatalog Tests")
class DeathSoundCatalogTest {

    @Test
    @DisplayName("All catalog entries should be supported and unique")
    void testCatalogEntriesAreSupportedAndUnique() {
        var entries = Catalogs.deathSounds();
        assertEquals(7, entries.size());

        Set<String> uniqueIds = entries.stream().map(Catalogs.DeathSound::id).collect(Collectors.toSet());
        assertEquals(entries.size(), uniqueIds.size(), "Death sound IDs should be unique");

        for (Catalogs.DeathSound entry : entries) {
            assertTrue(Catalogs.isSupportedDeathSound(entry.id()));
            assertEquals(entry.displayName(), Catalogs.deathSoundDisplayName(entry.id()));
            assertEquals(entry.resourcePath(), Catalogs.deathSoundResourcePath(entry.id()));
            assertNotNull(entry.resourcePath());
        }
    }

    @Test
    @DisplayName("Unknown IDs should resolve to safe fallback values")
    void testUnknownIdFallback() {
        assertEquals(Catalogs.NONE_LABEL, Catalogs.deathSoundDisplayName(null));
        assertEquals(Catalogs.NONE_LABEL, Catalogs.deathSoundDisplayName("sound_unknown"));
        assertFalse(Catalogs.isSupportedDeathSound("sound_unknown"));
        assertNull(Catalogs.deathSoundResourcePath("sound_unknown"));
    }
}
