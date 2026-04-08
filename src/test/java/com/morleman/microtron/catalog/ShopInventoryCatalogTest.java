package com.morleman.microtron.catalog;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.morleman.microtron.models.ShopItem;

@DisplayName("Shop inventory catalog tests")
class ShopInventoryCatalogTest {

    @Test
    @DisplayName("Static catalog inventory should include all hardcoded entries")
    void testStaticShopInventoryContainsHardcodedEntries() {
        List<ShopItem> items = Catalogs.staticShopInventory();
        assertFalse(items.isEmpty(), "Static shop inventory should not be empty");
        assertEquals(17, items.size(), "Shop should expose exactly the hardcoded entries");

        ShopItem blueTrail = requireById(items, "skin_blue");
        assertEquals("Blue Trail", blueTrail.getName());
        assertEquals(ShopItem.Rarity.UNCOMMON, blueTrail.getRarity());
        assertEquals(48, blueTrail.getPrice());

        ShopItem bikeSkin = requireById(items, "player_skin_bike");
        assertEquals("Player Skin: Bike", bikeSkin.getName());
        assertEquals(ShopItem.Rarity.UNCOMMON, bikeSkin.getRarity());
        assertEquals(96, bikeSkin.getPrice());

        ShopItem fartDeathSound = requireById(items, "sound_fart");
        assertEquals("Death Sound: Fart", fartDeathSound.getName());
        assertEquals(ShopItem.Type.SOUND, fartDeathSound.getType());
        assertEquals(24, fartDeathSound.getPrice());

        ShopItem noBatidaoMusic = requireById(items, "music_no_batidao");
        assertEquals("Music: No Batidao", noBatidaoMusic.getName());
        assertEquals(ShopItem.Rarity.RARE, noBatidaoMusic.getRarity());
        assertEquals(160, noBatidaoMusic.getPrice());

        ShopItem startupSound = requireById(items, Catalogs.STARTUP_SOUND_ITEM_ID);
        assertEquals("Startup Sound: startup-os", startupSound.getName());
        assertEquals(160, startupSound.getPrice());
    }

    @Test
    @DisplayName("Price matrix should follow sound < trail < skin < music ordering")
    void testPriceOrderingByCategory() {
        List<ShopItem> items = Catalogs.staticShopInventory();

        ShopItem uncommonDeath = requireById(items, "sound_fart");
        ShopItem uncommonTrail = requireById(items, "skin_blue");
        ShopItem uncommonSkin = requireById(items, "player_skin_bike");

        assertTrue(uncommonDeath.getPrice() < uncommonTrail.getPrice(),
                "Death sounds should be cheaper than trails");
        assertTrue(uncommonTrail.getPrice() < uncommonSkin.getPrice(),
                "Trails should be cheaper than player skins");

        ShopItem rareDeath = requireById(items, "sound_pipe");
        ShopItem rareSkin = requireById(items, "player_skin_pipe");
        ShopItem rareMusic = requireById(items, "music_no_batidao");

        assertTrue(rareDeath.getPrice() < rareSkin.getPrice(),
                "Death sounds should be cheaper than player skins at rare tier");
        assertTrue(rareSkin.getPrice() < rareMusic.getPrice(),
                "Music should be more expensive than player skins at rare tier");
    }

    private static ShopItem requireById(List<ShopItem> items, String id) {
        return items.stream()
                .filter(item -> id.equals(item.getId()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing item id: " + id));
    }
}
