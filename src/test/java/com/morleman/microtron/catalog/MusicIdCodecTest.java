package com.morleman.microtron.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("MusicIdCodec Tests")
class MusicIdCodecTest {

    @Test
    @DisplayName("Music item IDs should decode and classify consistently")
    void testDecodeAndClassify() {
        assertTrue(Catalogs.isMusicItemId("music_final_boss"));
        assertFalse(Catalogs.isMusicItemId("sound_pipe"));

        assertEquals("final-boss", Catalogs.extractMusicBaseName("music_final_boss"));
    }

    @Test
    @DisplayName("Invalid IDs should resolve to null-safe values")
    void testInvalidInputs() {
        assertNull(Catalogs.extractMusicBaseName(null));
        assertNull(Catalogs.extractMusicBaseName("music_"));
        assertNull(Catalogs.extractMusicBaseName("sound_pipe"));

        assertTrue(Catalogs.musicResourceCandidates("sound_pipe").isEmpty());
    }

    @Test
    @DisplayName("Resource candidates should come only from hardcoded music declarations")
    void testResourceCandidates() {
        var candidates = Catalogs.musicResourceCandidates("music_no_batidao");
        assertEquals(1, candidates.size());
        assertEquals("/assets/mp3/music/music-no-batidao.mp3", candidates.get(0));

        assertTrue(Catalogs.musicResourceCandidates("music_final_boss").isEmpty(),
                "Unknown music IDs should not resolve to generated paths");
    }
}
