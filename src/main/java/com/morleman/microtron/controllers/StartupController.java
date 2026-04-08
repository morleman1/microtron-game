package com.morleman.microtron.controllers;

import java.io.IOException;
import java.net.URL;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.morleman.microtron.data.SaveManager;
import com.morleman.microtron.rendering.SceneNavigator;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.ParallelTransition;
import javafx.animation.PauseTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.SequentialTransition;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;
import javafx.scene.media.MediaView;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Rectangle;
import javafx.stage.Stage;
import javafx.util.Duration;

public class StartupController {

    private static final Duration TITLE_REVEAL_DURATION = Duration.millis(1600);
    private static final Duration HOLD_DURATION = Duration.seconds(2);
    private static final Duration OUTRO_DURATION = Duration.millis(1500);
    private static final String INTRO_VIDEO_PATH = "/assets/mp4/intro.mp4";
    private static final double DEFAULT_INTRO_WIDTH = 1280.0;
    private static final double DEFAULT_INTRO_HEIGHT = 720.0;
    private static final double VIGNETTE_RADIUS = 0.5;
    private static final double VIGNETTE_CLEAR_CENTER_STOP = 0.62;
    private static final double VIGNETTE_DARK_START_STOP = 0.78;
    private static final double VIGNETTE_DARK_START_ALPHA = 0.80;
    private static final double VIGNETTE_EDGE_ALPHA = 1.00;
    private static final String STARTUP_SOUND_ITEM_ID = "startup-os";
    private static final String ALT_STARTUP_SOUND_PATH = "/assets/mp3/startup/startup-os.wav";

    private SequentialTransition startupSequence;
    private MediaPlayer introVideoPlayer;
    private MediaPlayer startupSoundPlayer;
    private boolean useAlternativeStartupSound;
    private boolean introVideoRetryAttempted;
    private boolean textSequenceStarted;
    private double introSourceWidth = DEFAULT_INTRO_WIDTH;
    private double introSourceHeight = DEFAULT_INTRO_HEIGHT;

    @FXML
    private StackPane rootPane;

    @FXML
    private MediaView introVideoView;

    @FXML
    private Rectangle introVignette;

    @FXML
    private Label titleLabel;

    @FXML
    private Label subtitleLabel;

    public void initialize() {
        introVideoView.setPreserveRatio(true);
        introVideoView.setSmooth(false);
        StackPane.setAlignment(introVideoView, Pos.CENTER);
        StackPane.setAlignment(introVignette, Pos.CENTER);
        introVignette.setMouseTransparent(true);
        introVignette.setFill(new RadialGradient(
            0,
            0,
            0.5,
            0.5,
            VIGNETTE_RADIUS,
            true,
            CycleMethod.NO_CYCLE,
            new Stop(0.0, Color.TRANSPARENT),
            new Stop(VIGNETTE_CLEAR_CENTER_STOP, Color.TRANSPARENT),
            new Stop(VIGNETTE_DARK_START_STOP, Color.rgb(0, 0, 0, VIGNETTE_DARK_START_ALPHA)),
            new Stop(1.0, Color.rgb(0, 0, 0, VIGNETTE_EDGE_ALPHA))
        ));

        applyNativeIntroVideoSize();

        titleLabel.setOpacity(0.0);
        titleLabel.setTranslateY(-120.0);
        titleLabel.setScaleX(0.62);
        titleLabel.setScaleY(0.62);

        String subtitleText = subtitleLabel.getText();
        subtitleLabel.setText("");
        subtitleLabel.setOpacity(0.0);
        subtitleLabel.setTranslateY(30.0);

        ParallelTransition titleReveal = new ParallelTransition(
            createFade(titleLabel, Duration.millis(950), 0.0, 1.0),
            createScale(titleLabel, TITLE_REVEAL_DURATION, 0.62, 1.0),
            createTranslateY(titleLabel, TITLE_REVEAL_DURATION, -120.0, 0.0)
        );

        ParallelTransition subtitleReveal = new ParallelTransition(
            createFade(subtitleLabel, Duration.millis(500), 0.0, 1.0),
            createTranslateY(subtitleLabel, Duration.millis(500), 30.0, 0.0),
            createTypewriterTransition(subtitleLabel, subtitleText, Duration.millis(38))
        );

        PauseTransition hold = new PauseTransition(HOLD_DURATION);

        ParallelTransition outro = new ParallelTransition(
            createFade(titleLabel, OUTRO_DURATION, 1.0, 0.0),
            createFade(subtitleLabel, OUTRO_DURATION, 1.0, 0.0),
            createScale(titleLabel, OUTRO_DURATION, 1.0, 1.18),
            createScale(subtitleLabel, OUTRO_DURATION, 1.0, 1.10)
        );

        startupSequence = new SequentialTransition(
            titleReveal,
            subtitleReveal,
            hold,
            outro
        );

        startupSequence.setOnFinished(event -> transitionToLobby());

        // Max created this animation with love, but it is too long for my taste
        // allow me to skip it
        rootPane.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene != null) {
                newScene.setOnKeyPressed(event -> handleSkipOrFastForward());
                newScene.setOnMouseClicked(event -> handleSkipOrFastForward());
            }
        });

        playAlternativeStartupSoundIfUnlocked();
        playIntroVideo();
    }

    private void playAlternativeStartupSoundIfUnlocked() {
        SaveManager saveManager = SaveManager.getInstance();
        if (!saveManager.hasItem(STARTUP_SOUND_ITEM_ID) || !saveManager.isActive(STARTUP_SOUND_ITEM_ID)) {
            useAlternativeStartupSound = false;
            return;
        }

        URL startupSoundUrl = getClass().getResource(ALT_STARTUP_SOUND_PATH);
        if (startupSoundUrl == null) {
            Logger.getLogger(getClass().getName()).log(Level.WARNING, "Startup-Sound nicht gefunden: {0}", ALT_STARTUP_SOUND_PATH);
            return;
        }

        try {
            Media startupSoundMedia = new Media(startupSoundUrl.toExternalForm());
            startupSoundPlayer = new MediaPlayer(startupSoundMedia);
            startupSoundPlayer.setVolume(0.65);
            startupSoundPlayer.play();
            useAlternativeStartupSound = true;
        } catch (Exception e) {
            useAlternativeStartupSound = false;
            Logger.getLogger(getClass().getName()).log(Level.WARNING, "Startup-Sound konnte nicht abgespielt werden", e);
        }
    }

    private void applyNativeIntroVideoSize() {
        introVideoView.setFitWidth(introSourceWidth);
        introVideoView.setFitHeight(introSourceHeight);
        introVignette.setWidth(introSourceWidth);
        introVignette.setHeight(introSourceHeight);
    }

    private void playIntroVideo() {
        URL introVideoUrl = getClass().getResource(INTRO_VIDEO_PATH);
        if (introVideoUrl == null) {
            Logger.getLogger(getClass().getName()).log(Level.WARNING, "Intro-Video nicht gefunden: {0}", INTRO_VIDEO_PATH);
            startTextSequence();
            return;
        }

        Media introMedia = new Media(introVideoUrl.toExternalForm());
        MediaPlayer player = new MediaPlayer(introMedia);
        introVideoPlayer = player;
        introVideoPlayer.setMute(useAlternativeStartupSound);
        introVideoView.setMediaPlayer(player);
        introVideoView.setVisible(true);
        introVignette.setVisible(true);

        introMedia.setOnError(() -> handleIntroVideoPlaybackError("media", introMedia.getError()));

        player.setOnReady(() -> {
            if (player != introVideoPlayer) {
                return;
            }
            if (introMedia.getWidth() > 0 && introMedia.getHeight() > 0) {
                introSourceWidth = introMedia.getWidth();
                introSourceHeight = introMedia.getHeight();
            }
            applyNativeIntroVideoSize();
            player.play();
        });

        player.setOnEndOfMedia(this::startTextSequence);
        player.setOnError(() -> handleIntroVideoPlaybackError("player", player.getError()));
    }

    private void handleIntroVideoPlaybackError(String source, Throwable error) {
        if (textSequenceStarted) {
            return;
        }

        if (!introVideoRetryAttempted) {
            introVideoRetryAttempted = true;
            Logger.getLogger(getClass().getName()).log(
                Level.INFO,
                "Intro-Video Fehler ({0}). Neuer Try incoming.",
                source
            );
            disposeIntroVideoPlayer();
            playIntroVideo();
            return;
        }

        Logger.getLogger(getClass().getName()).log(
            Level.INFO,
            "Intro-Video konnte nach erneutem Versuch nicht abgespielt werden. Textsequenz wird gestartet. Ursache: {0}",
            error == null ? "unbekannt" : error.getMessage()
        );
        disposeIntroVideoPlayer();
        startTextSequence();
    }

    private void disposeIntroVideoPlayer() {
        if (introVideoPlayer != null) {
            introVideoPlayer.dispose();
            introVideoPlayer = null;
        }
    }

    private void handleSkipOrFastForward() {
        if (!textSequenceStarted) {
            if (introVideoPlayer != null) {
                introVideoPlayer.stop();
            }
            startTextSequence();
            return;
        }
        startupSequence.setRate(6.0);
    }

    private void startTextSequence() {
        if (textSequenceStarted) {
            return;
        }
        textSequenceStarted = true;
        introVideoView.setVisible(false);
        introVignette.setVisible(false);
        startupSequence.playFromStart();
    }

    private FadeTransition createFade(Label node, Duration duration, double from, double to) {
        FadeTransition fade = new FadeTransition(duration, node);
        fade.setFromValue(from);
        fade.setToValue(to);
        fade.setInterpolator(Interpolator.EASE_BOTH);
        return fade;
    }

    private ScaleTransition createScale(Label node, Duration duration, double from, double to) {
        ScaleTransition scale = new ScaleTransition(duration, node);
        scale.setFromX(from);
        scale.setFromY(from);
        scale.setToX(to);
        scale.setToY(to);
        scale.setInterpolator(Interpolator.EASE_OUT);
        return scale;
    }

    private TranslateTransition createTranslateY(Label node, Duration duration, double from, double to) {
        TranslateTransition translate = new TranslateTransition(duration, node);
        translate.setFromY(from);
        translate.setToY(to);
        translate.setInterpolator(Interpolator.EASE_OUT);
        return translate;
    }

    private Timeline createTypewriterTransition(Label label, String text, Duration delayPerChar) {
        Timeline typewriter = new Timeline();
        for (int i = 0; i < text.length(); i++) {
            int index = i + 1;
            typewriter.getKeyFrames().add(new KeyFrame(
                delayPerChar.multiply(index),
                event -> label.setText(text.substring(0, index))
            ));
        }
        typewriter.setOnFinished(event -> label.setText(text));
        return typewriter;
    }

    private void transitionToLobby() {
        try {
            Stage stage = (Stage) rootPane.getScene().getWindow();
            // Clear event handlers so they don't leak into the lobby scene
            rootPane.getScene().setOnKeyPressed(null);
            rootPane.getScene().setOnMouseClicked(null);
            disposeIntroVideoPlayer();
            if (startupSoundPlayer != null) {
                startupSoundPlayer.dispose();
            }
            SceneNavigator.navigateTo(stage, "/com/morleman/microtron/Lobby.fxml");
        } catch (IOException e) {
            Logger.getLogger(getClass().getName()).log(Level.SEVERE, "Fehler beim Wechsel in die Lobby", e);
        }
    }
}