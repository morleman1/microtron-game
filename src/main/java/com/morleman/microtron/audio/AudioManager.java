package com.morleman.microtron.audio;

import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.morleman.microtron.catalog.Catalogs;
import com.morleman.microtron.data.SaveManager;

import javafx.application.Platform;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;

/**
 * Manages the secret Witcher-themed audio easter egg.
 * Plays random Secret MP3 files sequentially when specific character names are entered.
 * This is one of the most important classes in the entire codebase : )
 */
public class AudioManager {
    private static final Logger LOG = Logger.getLogger(AudioManager.class.getName());

    private static final String[] WITCHER_NAMES = {
        "Geralt", "Ciri", "Yennefer", "Yen", "Triss",
        "Vesemir", "Eskel", "Lambert", "Plötze"
    };

    private static final String[] SECRET_FILES = {
        "/assets/mp3/secret/Secret_0.mp3",
        "/assets/mp3/secret/Secret_1.mp3",
        "/assets/mp3/secret/Secret_2.mp3",
        "/assets/mp3/secret/Secret_3.mp3"
    };

    // Singleton ensures only one audio manager exists across the entire application
    private static final AudioManager INSTANCE = new AudioManager();

    private volatile MediaPlayer currentPlayer;
    private volatile MediaPlayer menuMusicPlayer;
    private volatile boolean isActive = false;
    private volatile boolean menuMusicPausedBySecret = false;
    private volatile String activeMenuMusicItemId;
    private final Queue<Integer> playlistQueue;

    private AudioManager() {
        this.playlistQueue = new ConcurrentLinkedQueue<>();
        loadPlaylist();
    }

    public static AudioManager getInstance() {
        return INSTANCE;
    }

    private synchronized void loadPlaylist() {
        playlistQueue.clear();
        List<Integer> indices = new ArrayList<>();
        for (int i = 0; i < SECRET_FILES.length; i++) {
            indices.add(i);
        }
        Collections.shuffle(indices);
        playlistQueue.addAll(indices);
    }

    public boolean isWitcherName(String name) {
        if (name == null || name.trim().isEmpty()) {
            return false;
        }
        String trimmed = name.trim();
        for (String witcherName : WITCHER_NAMES) {
            if (trimmed.equalsIgnoreCase(witcherName)) {
                return true;
            }
        }
        return false;
    }

    public void syncMenuMusicWithSave() {
        SaveManager saveManager = SaveManager.getInstance();
        Set<String> activeItems = saveManager.getActiveItems();
        String selectedMusicId = null;
        for (String id : activeItems) {
            if (Catalogs.isMusicItemId(id)) {
                selectedMusicId = id;
                break;
            }
        }
        setActiveMenuMusic(selectedMusicId);
    }

    public synchronized void setActiveMenuMusic(String musicItemId) {
        if (musicItemId == null || musicItemId.isBlank() || !Catalogs.isMusicItemId(musicItemId)) {
            stopMenuMusic();
            activeMenuMusicItemId = null;
            return;
        }

        if (musicItemId.equals(activeMenuMusicItemId)
                && menuMusicPlayer != null) {
            if (isActive) {
                pauseMenuMusicForSecret();
            } else if (menuMusicPlayer.getStatus() != MediaPlayer.Status.PLAYING) {
                menuMusicPlayer.play();
                menuMusicPausedBySecret = false;
            }
            return;
        }

        String resourcePath = null;
        for (String candidatePath : Catalogs.musicResourceCandidates(musicItemId)) {
            if (getClass().getResource(candidatePath) != null) {
                resourcePath = candidatePath;
                break;
            }
        }
        if (resourcePath == null) {
            stopMenuMusic();
            activeMenuMusicItemId = null;
            return;
        }

        try {
            stopMenuMusic();
            String resourceUrl = getClass().getResource(resourcePath).toString();
            Media media = new Media(resourceUrl);
            menuMusicPlayer = new MediaPlayer(media);
            menuMusicPlayer.setCycleCount(MediaPlayer.INDEFINITE);
            menuMusicPlayer.setVolume(0.35);
            if (isActive) {
                menuMusicPausedBySecret = true;
            } else {
                menuMusicPlayer.play();
                menuMusicPausedBySecret = false;
            }
            activeMenuMusicItemId = musicItemId;
        } catch (Exception e) {
            LOG.log(Level.WARNING, "Failed to load menu music item " + musicItemId, e);
            stopMenuMusic();
            activeMenuMusicItemId = null;
        }
    }

    public synchronized void stopMenuMusic() {
        if (menuMusicPlayer != null) {
            menuMusicPlayer.stop();
            menuMusicPlayer.dispose();
            menuMusicPlayer = null;
        }
        menuMusicPausedBySecret = false;
    }

    private void pauseMenuMusicForSecret() {
        if (menuMusicPlayer == null) {
            menuMusicPausedBySecret = false;
            return;
        }
        if (menuMusicPlayer.getStatus() == MediaPlayer.Status.PLAYING) {
            menuMusicPlayer.pause();
        }
        menuMusicPausedBySecret = true;
    }

    private void resumeMenuMusicAfterSecret() {
        if (!menuMusicPausedBySecret) {
            return;
        }
        menuMusicPausedBySecret = false;
        if (menuMusicPlayer != null) {
            menuMusicPlayer.play();
        }
    }

    public synchronized void startIfNeeded() {
        if (!isActive) {
            isActive = true;
            pauseMenuMusicForSecret();
            loadPlaylist();
            playNextTrack();
        }
    }

    public synchronized void stopIfNeeded() {
        if (isActive) {
            isActive = false;
            if (currentPlayer != null) {
                currentPlayer.stop();
                currentPlayer.dispose();
                currentPlayer = null;
            }
            playlistQueue.clear();
            resumeMenuMusicAfterSecret();
        }
    }

    private synchronized void playNextTrack() {
        if (!isActive) {
            return;
        }

        if (playlistQueue.isEmpty()) {
            loadPlaylist();
        }

        Integer nextIndex = playlistQueue.poll();
        if (nextIndex == null) {
            return;
        }

        String filePath = SECRET_FILES[nextIndex];

        try {
            if (currentPlayer != null) {
                currentPlayer.dispose();
            }

            URL resource = getClass().getResource(filePath);
            if (resource == null) {
                LOG.log(Level.WARNING, "Secret audio not found: {0}", filePath);
                Platform.runLater(this::playNextTrack);
                return;
            }
            String resourceUrl = resource.toString();
            Media media = new Media(resourceUrl);
            currentPlayer = new MediaPlayer(media);

            currentPlayer.setOnEndOfMedia(() -> {
                if (isActive) {
                    Platform.runLater(this::playNextTrack);
                }
            });

            currentPlayer.setVolume(0.5);
            currentPlayer.play();
        } catch (Exception e) {
            LOG.log(Level.WARNING, "Failed to load secret audio: " + filePath + ". Skipping track.", e);
            // Continue to next track on error
            Platform.runLater(this::playNextTrack);
        }
    }

    public synchronized void shutdown() {
        stopIfNeeded();
        stopMenuMusic();
    }
}
