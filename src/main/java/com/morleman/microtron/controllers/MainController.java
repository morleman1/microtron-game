package com.morleman.microtron.controllers;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.morleman.microtron.data.SaveManager;
import com.morleman.microtron.game.GameEngine;
import com.morleman.microtron.game.GamePhase;
import com.morleman.microtron.game.GameState;
import com.morleman.microtron.game.MatchMode;
import com.morleman.microtron.input.BotInputController;
import com.morleman.microtron.input.GamepadInputController;
import com.morleman.microtron.input.InputController;
import com.morleman.microtron.input.InputManager;
import com.morleman.microtron.models.Direction;
import com.morleman.microtron.models.Player;
import com.morleman.microtron.models.PlayerConfig;
import com.morleman.microtron.rendering.ConsoleOverlay;
import com.morleman.microtron.rendering.GameRenderer;
import com.morleman.microtron.rendering.SceneNavigator;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.event.EventHandler;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.AnchorPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.Duration;

/**
 * Coordinator controller for the game scene.
 * Delegates input to {@link InputManager}, rendering to {@link GameRenderer},
 * and game logic to {@link GameEngine}.
 */
public class MainController {

    private static final Logger LOG = Logger.getLogger(MainController.class.getName());

    @FXML private AnchorPane gamePane;
    @FXML private StackPane  gameOverPane;

    private Stage              stage;
    private List<PlayerConfig> playerConfigs;
    private MatchMode          matchMode;
    private int                timedDurationSec;
    private int                killTarget;
    private GameState          gameState;
    private GameEngine         gameEngine;
    private GameRenderer       renderer;
    private InputManager       inputManager;
    private boolean            resizeHandlersRegistered = false;
    private boolean            bestTimeRecorded = false;

    private VBox                        pauseOverlay;
    private EventHandler<KeyEvent>      escHandler;
    private Label                        countdownLabel;
    private Timeline                     countdownTimeline;

    @FXML
    public void initialize() {}

    public void startGame(Stage stage, List<PlayerConfig> configs, MatchMode matchMode, int timedDurationSec, int killTarget) {
        this.stage              = stage;
        this.playerConfigs      = configs;
        this.matchMode          = matchMode;
        this.timedDurationSec   = timedDurationSec;
        this.killTarget         = killTarget;

        cleanup();

        Scene scene = stage.getScene();
        double w = scene.getWidth();
        double h = scene.getHeight();

        inputManager = new InputManager();
        inputManager.attachToScene(scene);

        gameState = new GameState(w, h, matchMode);
        gameState.setPhase(GamePhase.COUNTDOWN);
        if (gameState.isTimedMode()) {
            gameState.setTimedDurationSec(timedDurationSec);
        }
        if (gameState.isKillsMode()) {
            gameState.setKillTarget(killTarget);
        }

        createPlayers(configs, w, h);

        renderer = new GameRenderer(gamePane, gameOverPane, gameState);
        for (Player p : gameState.getPlayers()) {
            renderer.addPlayer(p);
        }
        bestTimeRecorded = false;
        renderer.showBestTimes(SaveManager.getInstance().getBestTimes(), -1);

        gameEngine = new GameEngine(gameState);
        gameEngine.start();

        renderer.start(this::onFrame);

        buildPauseOverlay();

        registerEscHandler(scene);

        if (!resizeHandlersRegistered) {
            scene.widthProperty().addListener((obs, o, n) -> handleResize());
            scene.heightProperty().addListener((obs, o, n) -> handleResize());
            resizeHandlersRegistered = true;
        }

        startCountdown(() -> gameState.setPhase(GamePhase.PLAYING));
    }

    private void buildPauseOverlay() {
        pauseOverlay = new VBox(24);
        pauseOverlay.setAlignment(Pos.CENTER);
        pauseOverlay.setStyle("-fx-background-color: rgba(0,0,0,0.75);");
        pauseOverlay.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        pauseOverlay.setVisible(false);

        Label title = new Label("PAUSE");
        title.setStyle("-fx-text-fill: white; -fx-font-size: 52px; -fx-font-family: 'Courier New'; -fx-font-weight: bold;");

        Label hint = new Label("ESC  —  Spiel fortsetzen");
        hint.setStyle("-fx-text-fill: #aaaaaa; -fx-font-size: 18px; -fx-font-family: 'Courier New';");

        Button mainMenuBtn = new Button("Zum Hauptmenü");
        mainMenuBtn.setStyle(
                "-fx-background-color: transparent; " +
                "-fx-border-color: white; " +
                "-fx-border-width: 2px; " +
                "-fx-text-fill: white; " +
                "-fx-font-size: 20px; " +
                "-fx-font-family: 'Courier New'; " +
                "-fx-padding: 10 30 10 30;");
        mainMenuBtn.setOnMouseEntered(e -> mainMenuBtn.setStyle(
                "-fx-background-color: white; " +
                "-fx-border-color: white; " +
                "-fx-border-width: 2px; " +
                "-fx-text-fill: black; " +
                "-fx-font-size: 20px; " +
                "-fx-font-family: 'Courier New'; " +
                "-fx-padding: 10 30 10 30;"));
        mainMenuBtn.setOnMouseExited(e -> mainMenuBtn.setStyle(
                "-fx-background-color: transparent; " +
                "-fx-border-color: white; " +
                "-fx-border-width: 2px; " +
                "-fx-text-fill: white; " +
                "-fx-font-size: 20px; " +
                "-fx-font-family: 'Courier New'; " +
                "-fx-padding: 10 30 10 30;"));
        mainMenuBtn.setOnAction(e -> goToMainMenu());

        pauseOverlay.getChildren().addAll(title, hint, mainMenuBtn);
        gameOverPane.getChildren().add(pauseOverlay);
    }

    private void registerEscHandler(Scene scene) {
        if (escHandler != null) {
            scene.removeEventHandler(KeyEvent.KEY_PRESSED, escHandler);
        }
        escHandler = event -> {
            if (event.getCode() != KeyCode.ESCAPE) return;
            if (ConsoleOverlay.getInstance().isVisibleAndReady()) return;
            if (gameState == null) return;
            if (gameState.isGameOver()) {
                goToMainMenu();
                return;
            }
            if (gameState.isPlaying()) {
                pauseGame();
            } else if (gameState.getPhase() == GamePhase.PAUSED) {
                resumeGame();
            }
        };
        scene.addEventHandler(KeyEvent.KEY_PRESSED, escHandler);
    }

    private void pauseGame() {
        gameState.setPhase(GamePhase.PAUSED);
        if (pauseOverlay != null) {
            pauseOverlay.setVisible(true);
            pauseOverlay.toFront();
        }
    }

    private void resumeGame() {
        if (pauseOverlay != null) {
            pauseOverlay.setVisible(false);
        }
        startCountdown(() -> gameState.setPhase(GamePhase.PLAYING));
    }

    private void goToMainMenu() {
        cleanup();
        try {
            SceneNavigator.navigateTo(stage, "/com/morleman/microtron/Lobby.fxml");
        } catch (IOException ex) {
            LOG.log(Level.SEVERE, "Failed to navigate to main menu", ex);
        }
    }

    private void createPlayers(List<PlayerConfig> configs, double arenaW, double arenaH) {
        // sort so team players are in the same rows but keep original indices for input mapping
        List<PlayerConfig> sorted = new ArrayList<>(configs);
        sorted.sort(Comparator.comparingInt(c -> c.getTeam() == 0 ? Integer.MAX_VALUE : c.getTeam()));

        int n = sorted.size();
        int cols = gridCols(sorted);
        int rows = (int) Math.ceil((double) n / cols);

        double cellW = arenaW / cols;
        double cellH = arenaH / rows;

        // Players are placed left-to-right, top-to-bottom (like reading order)
        for (int i = 0; i < n; i++) {
            PlayerConfig cfg = sorted.get(i);
            int col = i % cols;
            int row = i / cols;

            double spawnX = cellW * col + cellW / 2.0 - 15;
            double spawnY = cellH * row + cellH / 2.0 - 15;

            // original index ensures that player key mappings stay despite team-based sorting
            int originalIndex = configs.indexOf(cfg);
            InputController input;
            BotInputController botController = null;
            if (cfg.isBot()) {
                botController = new BotInputController(gameState, cfg.getBotDifficulty());
                input = botController;
            } else if (cfg.getControllerIndex() >= 0) {
                input = new GamepadInputController(cfg.getControllerIndex());
            } else {
                Map<KeyCode, Direction> keys = cfg.getKeyMapping() != null
                        ? cfg.getKeyMapping()
                        : InputManager.getDefaultKeyMapping(originalIndex);
                input = inputManager.createKeyboardController(keys, cfg.getItemUseKey());
            }

            Player newPlayer = new Player(spawnX, spawnY, input,
                    cfg.getName(), cfg.getTeam(), cfg.getColor(), gameState.isSingleplayer(),
                    cfg.getEquippedTrailSkin(), cfg.getEquippedPlayerSkin(), cfg.getEquippedDeathSound(), cfg.getSpeed());
            if (botController != null) {
                botController.setPlayer(newPlayer);
            }
            gameState.addPlayer(newPlayer);
            gameState.addSpawnPosition(spawnX, spawnY);
        }
    }

    // Picks the number of grid columns that keeps teammates in the same row.
    private static int gridCols(List<PlayerConfig> sorted) {
        int n = sorted.size();
        if (n <= 1) return 1;

        boolean anyTeam = sorted.stream().anyMatch(c -> c.getTeam() != 0);
        if (!anyTeam) {
            return (int) Math.ceil(Math.sqrt(n));
        }

        int bestCols = (int) Math.ceil(Math.sqrt(n));
        int bestSplits = Integer.MAX_VALUE;
        for (int c = 2; c <= n; c++) {
            int splits = countTeamRowSplits(sorted, c);
            if (splits < bestSplits) {
                bestSplits = splits;
                bestCols = c;
            }
            if (bestSplits == 0) break;
        }
        return bestCols;
    }

    private static int countTeamRowSplits(List<PlayerConfig> sorted, int cols) {
        int splits = 0;
        for (int i = 1; i < sorted.size(); i++) {
            int prev = sorted.get(i - 1).getTeam();
            int curr = sorted.get(i).getTeam();
            // team 0 equals being in no team. Poor lonely guys :(
            if (prev != 0 && prev == curr && i % cols == 0) splits++;
        }
        return splits;
    }

    private void onFrame() {
        if (gameState.isGameOver() && gameState.isSingleplayer() && !bestTimeRecorded) {
            bestTimeRecorded = true;
            SaveManager saveManager = SaveManager.getInstance();
            String playerName = gameState.getPlayers().getFirst().getName();
            int rank = saveManager.recordBestTime(playerName, gameState.getSurvivalTimeSec());
            renderer.showBestTimes(saveManager.getBestTimes(), rank);
        }
        if (gameState.isGameOver() && inputManager.consumeKey(KeyCode.R)) {
            startGame(stage, playerConfigs, matchMode, timedDurationSec, killTarget);
        }
    }

    private void cleanup() {
        if (countdownTimeline != null) {
            countdownTimeline.stop();
            countdownTimeline = null;
        }
        if (countdownLabel != null) {
            gameOverPane.getChildren().remove(countdownLabel);
            countdownLabel = null;
        }
        if (renderer != null)     renderer.stop();
        if (gameEngine != null)   gameEngine.stop();
        if (inputManager != null) inputManager.clear();
        if (escHandler != null && stage != null && stage.getScene() != null) {
            stage.getScene().removeEventHandler(KeyEvent.KEY_PRESSED, escHandler);
            escHandler = null;
        }
        if (pauseOverlay != null) {
            gameOverPane.getChildren().remove(pauseOverlay);
            pauseOverlay = null;
        }
    }

    private void startCountdown(Runnable onComplete) {
        gameState.setPhase(GamePhase.COUNTDOWN);
        if (countdownLabel == null) {
            countdownLabel = new Label();
            countdownLabel.setStyle(
                    "-fx-text-fill: white; -fx-font-size: 120px; " +
                    "-fx-font-family: 'Courier New'; -fx-font-weight: bold;");
            StackPane.setAlignment(countdownLabel, Pos.CENTER);
            gameOverPane.getChildren().add(countdownLabel);
        }
        countdownLabel.setText("3");
        countdownLabel.setVisible(true);
        countdownLabel.toFront();

        if (countdownTimeline != null) countdownTimeline.stop();
        countdownTimeline = new Timeline(
                new KeyFrame(Duration.seconds(0.5), e -> countdownLabel.setText("2")),
                new KeyFrame(Duration.seconds(1), e -> countdownLabel.setText("1")),
                new KeyFrame(Duration.seconds(1.5), e -> {
                    countdownLabel.setVisible(false);
                    if (inputManager != null) inputManager.clear();
                    onComplete.run();
                })
        );
        countdownTimeline.setCycleCount(1);
        countdownTimeline.play();
    }

    private void handleResize() {
        if (stage == null || stage.getScene() == null) return;
        double w = stage.getScene().getWidth();
        double h = stage.getScene().getHeight();
        if (renderer != null) renderer.handleResize(w, h);
    }
}
