package com.morleman.microtron.catalog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.morleman.microtron.models.ShopItem;

/**
 * Shared catalog and ID helpers for sounds, skins and music.
 * Aim: keeping all the info and same functions in one place.
 */
public final class Catalogs {

    public static final String NONE_LABEL = "Kein Sound";
    public static final String STARTUP_SOUND_ITEM_ID = "startup-os";

    public static final String TRAIL_PREFIX = "skin_";
    public static final String PLAYER_SKIN_PREFIX = "player_skin_";
    public static final String LEGACY_PLAYER_SKIN_PREFIX = "playerskin_";
    public static final String MUSIC_PREFIX = "music_";

    private static final String PLAYER_SKIN_RESOURCE_DIR = "/assets/img/player/";
    private static final String DEATH_SOUND_RESOURCE_DIR = "/assets/mp3/death/";
    private static final String MUSIC_RESOURCE_DIR = "/assets/mp3/music/";
    private static final String PLAYER_SKIN_NAME_PREFIX = "Player Skin: ";
    private static final String MUSIC_NAME_PREFIX = "Music: ";
    private static final String DEATH_SOUND_NAME_PREFIX = "Death Sound: ";

    private enum ShopPriceCategory {
        DEATH_SOUND,
        TRAIL,
        SKIN,
        MUSIC
    }

    public record PlayerSkin(String id, String displayName, String resourcePath, ShopItem.Rarity rarity) {
    }

    public record DeathSound(String id, String displayName, String resourcePath, ShopItem.Rarity rarity) {
    }

    private record MusicTrack(String id, String displayName, String resourcePath, ShopItem.Rarity rarity) {
    }

    private record DeclaredShopItem(
            String id,
            String displayName,
            ShopItem.Type type,
            ShopItem.Rarity rarity,
            ShopPriceCategory priceCategory) {
    }

    private static final List<PlayerSkin> PLAYER_SKINS = List.of(
            new PlayerSkin("player_skin_bike", "Bike", PLAYER_SKIN_RESOURCE_DIR + "bike.png", ShopItem.Rarity.UNCOMMON),
            new PlayerSkin("player_skin_pipe", "Pipe", PLAYER_SKIN_RESOURCE_DIR + "pipe.png", ShopItem.Rarity.RARE),
            new PlayerSkin("player_skin_tractor", "Tractor", PLAYER_SKIN_RESOURCE_DIR + "tractor.png", ShopItem.Rarity.SUPER_RARE));

    private static final List<MusicTrack> MUSIC_TRACKS = List.of(
            new MusicTrack("music_no_batidao", "No Batidao", MUSIC_RESOURCE_DIR + "music-no-batidao.mp3", ShopItem.Rarity.RARE),
            new MusicTrack("music_rip_granny", "Rip Granny", MUSIC_RESOURCE_DIR + "music-rip-granny.mp3", ShopItem.Rarity.SUPER_RARE),
            new MusicTrack("music_was_geht", "Was Geht", MUSIC_RESOURCE_DIR + "music-was-geht.mp3", ShopItem.Rarity.UNREAL));

    // Shop declarations grouped by category (rarity only; prices come from category+rarity matrix).
    private static final List<DeclaredShopItem> TRAIL_SHOP_ITEMS = List.of(
            new DeclaredShopItem("skin_blue", "Blue Trail", ShopItem.Type.SKIN, ShopItem.Rarity.UNCOMMON, ShopPriceCategory.TRAIL),
            new DeclaredShopItem("skin_gold", "Gold Trail", ShopItem.Type.SKIN, ShopItem.Rarity.SUPER_RARE, ShopPriceCategory.TRAIL),
            new DeclaredShopItem("skin_rainbow", "Rainbow Trail", ShopItem.Type.SKIN, ShopItem.Rarity.UNREAL, ShopPriceCategory.TRAIL));

    private static final List<DeathSound> DEATH_SOUNDS = List.of(
            new DeathSound("sound_roblox", "Roblox Oof", DEATH_SOUND_RESOURCE_DIR + "death-roblox.mp3", ShopItem.Rarity.COMMON),
            new DeathSound("sound_pipe", "Metal Pipe", DEATH_SOUND_RESOURCE_DIR + "death-pipe.mp3", ShopItem.Rarity.RARE),
            new DeathSound("sound_fart", "Fart", DEATH_SOUND_RESOURCE_DIR + "death-fart.mp3", ShopItem.Rarity.UNCOMMON),
            new DeathSound("sound_plankton", "Plankton", DEATH_SOUND_RESOURCE_DIR + "death-plankton.mp3", ShopItem.Rarity.RARE),
            new DeathSound("sound_yoda", "Yoda", DEATH_SOUND_RESOURCE_DIR + "death-yoda.mp3", ShopItem.Rarity.RARE),
            new DeathSound("sound_faah", "Faah", DEATH_SOUND_RESOURCE_DIR + "death-faah.mp3", ShopItem.Rarity.UNCOMMON),
            new DeathSound("sound_mi_bombo", "Mi Bombo", DEATH_SOUND_RESOURCE_DIR + "death-mi-bombo.mp3", ShopItem.Rarity.RARE));

    private static final List<DeclaredShopItem> SPECIAL_SOUND_SHOP_ITEMS = List.of(
            new DeclaredShopItem(STARTUP_SOUND_ITEM_ID, "Startup Sound: startup-os", ShopItem.Type.SOUND, ShopItem.Rarity.RARE, ShopPriceCategory.MUSIC));

    private static final Map<String, DeathSound> DEATH_SOUNDS_BY_ID = buildDeathSoundMap();
    private static final Map<String, PlayerSkin> PLAYER_SKINS_BY_ID = buildPlayerSkinMap();
    private static final Map<String, MusicTrack> MUSIC_TRACKS_BY_ID = buildMusicTrackMap();

    private static final Map<String, String> TRAIL_NAMES = Map.of(
            "skin_blue", "Blue Trail",
            "skin_gold", "Gold Trail",
            "skin_rainbow", "Rainbow Trail");

    private static final List<ShopItem> STATIC_SHOP_INVENTORY = buildStaticShopInventory();

    private Catalogs() {
    }

    private static Map<String, DeathSound> buildDeathSoundMap() {
        LinkedHashMap<String, DeathSound> map = new LinkedHashMap<>();
        for (DeathSound deathSound : DEATH_SOUNDS) {
            map.put(deathSound.id(), deathSound);
        }
        return Collections.unmodifiableMap(map);
    }

    private static Map<String, MusicTrack> buildMusicTrackMap() {
        LinkedHashMap<String, MusicTrack> map = new LinkedHashMap<>();
        for (MusicTrack track : MUSIC_TRACKS) {
            map.put(track.id(), track);
        }
        return Collections.unmodifiableMap(map);
    }

    private static Map<String, PlayerSkin> buildPlayerSkinMap() {
        LinkedHashMap<String, PlayerSkin> map = new LinkedHashMap<>();
        for (PlayerSkin skin : PLAYER_SKINS) {
            map.put(skin.id(), skin);
        }
        return Collections.unmodifiableMap(map);
    }

    public static List<DeathSound> deathSounds() {
        return DEATH_SOUNDS;
    }

    public static boolean isSupportedDeathSound(String soundId) {
        return soundId != null && DEATH_SOUNDS_BY_ID.containsKey(soundId);
    }

    public static String deathSoundDisplayName(String soundId) {
        if (soundId == null) {
            return NONE_LABEL;
        }
        DeathSound entry = DEATH_SOUNDS_BY_ID.get(soundId);
        return entry == null ? NONE_LABEL : entry.displayName();
    }

    public static String deathSoundResourcePath(String soundId) {
        DeathSound entry = DEATH_SOUNDS_BY_ID.get(soundId);
        return entry == null ? null : entry.resourcePath();
    }

    public static boolean isTrailSkinId(String id) {
        return id != null && id.startsWith(TRAIL_PREFIX);
    }

    public static boolean isPlayerSkinId(String id) {
        return playerSkinPrefix(id) != null;
    }

    public static String normalizePlayerSkinBaseName(String skinId) {
        if (skinId == null) {
            return "";
        }
        String prefix = playerSkinPrefix(skinId);
        if (prefix != null) {
            return skinId.substring(prefix.length());
        }
        return skinId;
    }

    private static String playerSkinPrefix(String id) {
        if (id == null) {
            return null;
        }
        return id.startsWith(LEGACY_PLAYER_SKIN_PREFIX)
                ? LEGACY_PLAYER_SKIN_PREFIX
                : id.startsWith(PLAYER_SKIN_PREFIX) ? PLAYER_SKIN_PREFIX : null;
    }

    public static String toCanonicalPlayerSkinId(String baseName) {
        if (baseName == null || baseName.isBlank()) {
            return null;
        }
        return PLAYER_SKIN_PREFIX + baseName;
    }

    public static String playerSkinResourcePath(String playerSkinId) {
        if (playerSkinId == null || playerSkinId.isBlank()) {
            return null;
        }
        PlayerSkin skin = PLAYER_SKINS_BY_ID.get(playerSkinId);
        if (skin != null) {
            return skin.resourcePath();
        }

        String normalizedBaseName = normalizePlayerSkinBaseName(playerSkinId);
        String canonicalId = toCanonicalPlayerSkinId(normalizedBaseName);
        skin = canonicalId == null ? null : PLAYER_SKINS_BY_ID.get(canonicalId);
        return skin == null ? null : skin.resourcePath();
    }

    public static String trailDisplayName(String trailId, String defaultLabel) {
        if (trailId == null) {
            return defaultLabel;
        }
        String mapped = TRAIL_NAMES.get(trailId);
        if (mapped != null) {
            return mapped;
        }
        if (trailId.startsWith(TRAIL_PREFIX)) {
            return trailId.substring(TRAIL_PREFIX.length());
        }
        return trailId;
    }

    public static List<ShopItem> staticShopInventory() {
        return STATIC_SHOP_INVENTORY;
    }

    private static int priceFor(ShopPriceCategory category, ShopItem.Rarity rarity) {
        int basePrice = switch (category) {
            case DEATH_SOUND -> 20;
            case TRAIL -> 40;
            case SKIN -> 80;
            case MUSIC -> 100;
        };

        double rarityModifier = switch (rarity) {
            case COMMON -> 1.0;
            case UNCOMMON -> 1.2;
            case RARE -> 1.6;
            case SUPER_RARE -> 2.0;
            case UNREAL -> 2.5;
        };

        return (int) Math.round(basePrice * rarityModifier);
    }

    private static ShopItem createShopItem(
            String id,
            String name,
            ShopItem.Type type,
            ShopItem.Rarity rarity,
            ShopPriceCategory category) {
        return new ShopItem(id, name, type, rarity, priceFor(category, rarity));
    }

    private static ShopItem toShopItem(DeclaredShopItem declaration) {
        return createShopItem(
                declaration.id(),
                declaration.displayName(),
                declaration.type(),
                declaration.rarity(),
                declaration.priceCategory());
    }

    private static List<ShopItem> buildStaticShopInventory() {
        List<ShopItem> items = new ArrayList<>();

        for (DeclaredShopItem trailItem : TRAIL_SHOP_ITEMS) {
            items.add(toShopItem(trailItem));
        }

        for (PlayerSkin skin : PLAYER_SKINS) {
            items.add(createShopItem(
                    skin.id(),
                    PLAYER_SKIN_NAME_PREFIX + skin.displayName(),
                    ShopItem.Type.SKIN,
                    skin.rarity(),
                    ShopPriceCategory.SKIN));
        }

        for (DeathSound entry : DEATH_SOUNDS) {
            items.add(createShopItem(
                    entry.id(),
                    DEATH_SOUND_NAME_PREFIX + entry.displayName(),
                    ShopItem.Type.SOUND,
                    entry.rarity(),
                    ShopPriceCategory.DEATH_SOUND));
        }

        for (MusicTrack track : MUSIC_TRACKS) {
            items.add(createShopItem(
                    track.id(),
                    MUSIC_NAME_PREFIX + track.displayName(),
                    ShopItem.Type.SOUND,
                    track.rarity(),
                    ShopPriceCategory.MUSIC));
        }

        for (DeclaredShopItem specialSoundItem : SPECIAL_SOUND_SHOP_ITEMS) {
            items.add(toShopItem(specialSoundItem));
        }
        return List.copyOf(items);
    }

    public static String humanizeToken(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String[] parts = raw.replace('-', '_').split("_");
        StringBuilder out = new StringBuilder();
        for (String part : parts) {
            if (part.isBlank()) {
                continue;
            }
            if (!out.isEmpty()) {
                out.append(' ');
            }
            out.append(Character.toUpperCase(part.charAt(0)));
            if (part.length() > 1) {
                out.append(part.substring(1));
            }
        }
        return out.isEmpty() ? raw : out.toString();
    }

    public static boolean isMusicItemId(String itemId) {
        return itemId != null && itemId.startsWith(MUSIC_PREFIX);
    }

    public static String extractMusicBaseName(String musicItemId) {
        if (!isMusicItemId(musicItemId)) {
            return null;
        }
        String baseName = musicItemId.substring(MUSIC_PREFIX.length());
        if (baseName.isBlank()) {
            return null;
        }
        return baseName.replace('_', '-');
    }

    public static List<String> musicResourceCandidates(String musicItemId) {
        MusicTrack track = MUSIC_TRACKS_BY_ID.get(musicItemId);
        if (track == null) {
            return List.of();
        }
        return List.of(track.resourcePath());
    }
}