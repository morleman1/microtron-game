package com.morleman.microtron.rendering;

import java.net.URL;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.morleman.microtron.catalog.Catalogs;
import com.morleman.microtron.data.BestTime;
import com.morleman.microtron.game.FreezeItemFieldZone;
import com.morleman.microtron.game.GameState;
import com.morleman.microtron.game.SlowItemFieldZone;
import com.morleman.microtron.items.FreezeItemField;
import com.morleman.microtron.items.Item;
import com.morleman.microtron.items.ShieldItem;
import com.morleman.microtron.items.SlowItemField;
import com.morleman.microtron.items.TeamInventory;
import com.morleman.microtron.models.Direction;
import com.morleman.microtron.models.Player;
import com.morleman.microtron.models.TrailSegment;

import javafx.animation.AnimationTimer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Label;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelReader;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.media.AudioClip;
import javafx.scene.paint.Color;

/**
 * Handles all visual rendering: player sprites, trail drawing, and the game-over overlay
 */
public class GameRenderer {

    private static final Logger LOG = Logger.getLogger(GameRenderer.class.getName());

    private static final String BIKE_SPRITE = "/assets/img/player/bike.png";
    private static final String ITEM_ICON_DIR = "/assets/img/items/";
    private static final DateTimeFormatter BEST_TIME_DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final int BEST_TIME_NAME_WIDTH = 10;
    private static final Map<Class<? extends Item>, String> ITEM_ICON_FILES = Map.of(
            ShieldItem.class, "shield.png",
            SlowItemField.class, "time.png",
            FreezeItemField.class, "freeze.png");

    private final Pane       gamePane;
    private final StackPane  overlayPane;
    private final GameState  gameState;

    private Canvas           trailCanvas;
    private GraphicsContext  gc;
    private AnimationTimer   renderLoop;
    private VBox             gameOverOverlay;
    private Label            survivalTimeLabel;
    private Label            liveTimerLabel;
    private VBox             liveLeaderboard;
    private VBox             bestTimesBox;
    private final List<Label> leaderboardLabels = new ArrayList<>();

    private final Map<Player, ImageView> playerSprites = new HashMap<>();
    private final Map<Player, Color>     playerColors  = new HashMap<>();
    private final Map<Player, Boolean>   prevAlive     = new HashMap<>();
    private final Map<Player, Boolean>   prevShieldMode = new HashMap<>();
    private final Map<String, AudioClip> deathSoundCache = new HashMap<>();
    private final Map<Class<? extends Item>, Image> itemIconCache = new HashMap<>();
    private final List<Explosion>        explosions    = new ArrayList<>();
    private final List<ActivationWave>   activationWaves = new ArrayList<>();
    private final Set<SlowItemFieldZone> knownSlowZones = new HashSet<>();
    private final Set<FreezeItemFieldZone> knownFreezeZones = new HashSet<>();
    private long renderNow;

    private static final class Explosion {
        static final long   DURATION_NS    = 650_000_000L;
        static final int    PARTICLE_COUNT = 14;
        static final double MAX_RADIUS     = 65.0;

        final double   cx, cy;
        final Color    color;
        final long     spawnNanos;
        final double[] angles;

        Explosion(double cx, double cy, Color color, long spawnNanos) {
            this.cx = cx; this.cy = cy;
            this.color = color;
            this.spawnNanos = spawnNanos;
            this.angles = new double[PARTICLE_COUNT];
            for (int i = 0; i < PARTICLE_COUNT; i++) {
                angles[i] = 2 * Math.PI * i / PARTICLE_COUNT;
            }
        }
    }

    private static final class ActivationWave {
        static final long DURATION_NS = 320_000_000L;
        static final double MAX_RADIUS = 78.0;

        final double cx;
        final double cy;
        final Color color;
        final long spawnNanos;

        ActivationWave(double cx, double cy, Color color, long spawnNanos) {
            this.cx = cx;
            this.cy = cy;
            this.color = color;
            this.spawnNanos = spawnNanos;
        }
    }

    public GameRenderer(Pane gamePane, StackPane overlayPane, GameState gameState) {
        this.gamePane    = gamePane;
        this.overlayPane = overlayPane;
        this.gameState   = gameState;

        initCanvas();
        initGameOverOverlay();
        initLiveTimer();
    }

    private void initCanvas() {
        trailCanvas = new Canvas(gameState.getWidth(), gameState.getHeight());
        gc = trailCanvas.getGraphicsContext2D();
        gamePane.getChildren().add(0, trailCanvas);
    }

    private void initGameOverOverlay() {
        gameOverOverlay = new VBox(10);
        gameOverOverlay.setAlignment(Pos.CENTER);
        gameOverOverlay.setStyle("-fx-background-color: rgba(0, 0, 0, 0.7);");
        gameOverOverlay.setVisible(false);

        Label title = new Label("GAME OVER");
        title.setStyle("-fx-text-fill: white; -fx-font-size: 40px; -fx-font-family: 'Courier New';");

        survivalTimeLabel = new Label();
        survivalTimeLabel.setStyle("-fx-text-fill: #00FFFF; -fx-font-size: 28px; -fx-font-family: 'Courier New'; -fx-font-weight: bold;");
        survivalTimeLabel.setVisible(false);
        survivalTimeLabel.setManaged(false);

        Label hint = new Label("Press 'R' to Restart");
        hint.setStyle("-fx-text-fill: lightgray; -fx-font-size: 20px; -fx-font-family: 'Courier New';");
        Label escHint = new Label("Press 'ESC' for Main Menu");
        escHint.setStyle("-fx-text-fill: lightgray; -fx-font-size: 20px; -fx-font-family: 'Courier New';");

        gameOverOverlay.getChildren().addAll(title, survivalTimeLabel, hint, escHint);
        overlayPane.getChildren().add(gameOverOverlay);
    }

    private void initLiveTimer() {
        if (!gameState.isSingleplayer() && !gameState.isTimedMode() && !gameState.isKillsMode() && !gameState.isLastSurvivorMode()) return;
        if (gameState.isKillsMode()) {
            liveTimerLabel = new Label("Ziel: " + gameState.getKillTarget() + " Kills");
        } else if (gameState.isLastSurvivorMode()) {
            long alive = gameState.getPlayers().stream().filter(Player::isAlive).count();
            liveTimerLabel = new Label("Verbleibend: " + alive);
        } else {
            liveTimerLabel = new Label(gameState.isTimedMode() ? formatTime(gameState.getTimedRemainingSec()) : "0.00 s");
        }
        liveTimerLabel.setStyle(
                "-fx-text-fill: #00FFFF; -fx-font-size: 22px; " +
                "-fx-font-family: 'Courier New'; -fx-font-weight: bold; " +
                "-fx-effect: dropshadow(gaussian, #000000, 4, 0.8, 0, 0);");

        // leaderboard
        VBox topRightBox = new VBox(4);
        topRightBox.setAlignment(Pos.TOP_RIGHT);
        topRightBox.setPickOnBounds(false);
        topRightBox.getChildren().add(liveTimerLabel);

        if (gameState.isRespawnMode()) {
            liveLeaderboard = new VBox(2);
            liveLeaderboard.setAlignment(Pos.TOP_RIGHT);
            liveLeaderboard.setPadding(new Insets(4, 0, 0, 0));
            // labels
            List<Player> players = gameState.getPlayers();
            players.forEach(player -> {
                Label entry = new Label();
                entry.setUserData(player);
                entry.setStyle(
                        "-fx-text-fill: #AAAAAA; -fx-font-size: 14px; " +
                        "-fx-font-family: 'Courier New'; -fx-font-weight: bold; " +
                        "-fx-effect: dropshadow(gaussian, #000000, 3, 0.8, 0, 0);");
                entry.setVisible(false);
                entry.setManaged(false);
                leaderboardLabels.add(entry);
                liveLeaderboard.getChildren().add(entry);
            });
            topRightBox.getChildren().add(liveLeaderboard);
        }

        if (gameState.isSingleplayer()) {
            bestTimesBox = new VBox(2);
            bestTimesBox.setAlignment(Pos.TOP_RIGHT);
            bestTimesBox.setPadding(new Insets(8, 0, 0, 0));
            topRightBox.getChildren().add(bestTimesBox);
        }

        StackPane.setAlignment(topRightBox, Pos.TOP_RIGHT);
        StackPane.setMargin(topRightBox, new Insets(14, 20, 0, 0));
        overlayPane.getChildren().add(topRightBox);
    }

    /**
     * @param highlightRank rank to emphasize as the new entry, or -1 for none
     */
    public void showBestTimes(List<BestTime> times, int highlightRank) {
        if (bestTimesBox == null) return;
        bestTimesBox.getChildren().clear();

        Label header = new Label("BESTZEITEN");
        header.setStyle(
                "-fx-text-fill: #888888; -fx-font-size: 13px; " +
                "-fx-font-family: 'Courier New'; -fx-font-weight: bold; " +
                "-fx-effect: dropshadow(gaussian, #000000, 3, 0.8, 0, 0);");
        bestTimesBox.getChildren().add(header);

        for (int rank = 0; rank < BestTime.MAX_ENTRIES; rank++) {
            String text = rank < times.size()
                    ? formatBestTime(rank, times.get(rank))
                    : String.format("%d. %-" + BEST_TIME_NAME_WIDTH + "s %7s  %10s", rank + 1, "--", "--", "--");
            String color = rank == highlightRank ? "#FFD700" : "#AAAAAA";

            Label entry = new Label(text);
            entry.setStyle(
                    "-fx-text-fill: " + color + "; -fx-font-size: 14px; " +
                    "-fx-font-family: 'Courier New'; -fx-font-weight: bold; " +
                    "-fx-effect: dropshadow(gaussian, #000000, 3, 0.8, 0, 0);");
            bestTimesBox.getChildren().add(entry);
        }
    }

    private static String formatBestTime(int rank, BestTime time) {
        String name = time.playerName();
        if (name.length() > BEST_TIME_NAME_WIDTH) {
            name = name.substring(0, BEST_TIME_NAME_WIDTH - 1) + "\u2026";
        }
        return String.format("%d. %-" + BEST_TIME_NAME_WIDTH + "s %7.2f s  %s",
                rank + 1, name, time.seconds(), time.date().format(BEST_TIME_DATE));
    }

    public void addPlayer(Player player) {
        Color color = Color.web(player.getColor());
        playerColors.put(player, color);

        BikeSprite bikeSprite = loadBikeSpriteForPlayer(player);
        Image spriteImage;
        if (bikeSprite.isCustomSkin()) {
            spriteImage = bikeSprite.image();
        } else {
            Color spriteTintColor = resolveSpriteTintColor(player, color);
            spriteImage = tintNonBlackPixels(bikeSprite.image(), spriteTintColor);
        }
        ImageView sprite = new ImageView(spriteImage);
        sprite.setPreserveRatio(true);
        sprite.setFitWidth(86);
        sprite.setFitHeight(67);

        // Sync player hitbox with sprite dimensions
        player.setSize(sprite.getBoundsInLocal().getWidth(),
                       sprite.getBoundsInLocal().getHeight());

        playerSprites.put(player, sprite);
        prevAlive.put(player, true);
        prevShieldMode.put(player, player.hasShieldMode());
        gamePane.getChildren().add(sprite);
        overlayPane.toFront();
    }

    private Image loadBikeSprite() {
        return new Image(Objects.requireNonNull(
                getClass().getResourceAsStream(BIKE_SPRITE),
                "Bike sprite not found: " + BIKE_SPRITE));
    }

    private record BikeSprite(Image image, boolean isCustomSkin) {}

    private BikeSprite loadBikeSpriteForPlayer(Player player) {
        String equippedPlayerSkin = player.getEquippedPlayerSkin();
        if (equippedPlayerSkin == null || equippedPlayerSkin.isBlank()) {
            return new BikeSprite(loadBikeSprite(), false);
        }

        String playerSkinPath = Catalogs.playerSkinResourcePath(equippedPlayerSkin);
        URL resource = playerSkinPath == null ? null : getClass().getResource(playerSkinPath);
        if (resource == null) {
            return new BikeSprite(loadBikeSprite(), false);
        }
        return new BikeSprite(new Image(resource.toExternalForm()), true);
    }

    private Color resolveSpriteTintColor(Player player, Color defaultColor) {
        String skin = player.getEquippedTrailSkin();
        if (skin == null) return defaultColor;

        return switch (skin) {
            case "skin_blue" -> Color.BLUE;
            case "skin_gold" -> Color.GOLD;
            default -> defaultColor;
        };
    }

    // alpha is preserved
    private Image tintNonBlackPixels(Image source, Color tint) {
        int width = (int) Math.round(source.getWidth());
        int height = (int) Math.round(source.getHeight());
        WritableImage tinted = new WritableImage(width, height);

        PixelReader reader = source.getPixelReader();
        PixelWriter writer = tinted.getPixelWriter();
        final double blackThreshold = 0.03;

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                Color px = reader.getColor(x, y);

                if (px.getOpacity() <= 0.0) {
                    writer.setColor(x, y, px);
                    continue;
                }

                boolean isBlack = px.getRed() <= blackThreshold
                        && px.getGreen() <= blackThreshold
                        && px.getBlue() <= blackThreshold;
                if (isBlack) {
                    writer.setColor(x, y, px);
                    continue;
                }

                double shade = Math.max(px.getRed(), Math.max(px.getGreen(), px.getBlue()));
                Color recolored = new Color(
                        clamp01(tint.getRed() * shade),
                        clamp01(tint.getGreen() * shade),
                        clamp01(tint.getBlue() * shade),
                        px.getOpacity());
                writer.setColor(x, y, recolored);
            }
        }

        return tinted;
    }

    private static double clamp01(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }

    private Image loadItemIcon(Item item) {
        Class<? extends Item> type = item.getClass();
        if (itemIconCache.containsKey(type)) {
            return itemIconCache.get(type);
        }

        String fileName = ITEM_ICON_FILES.get(type);
        if (fileName == null) {
            throw new IllegalStateException("No icon filename mapping configured for item type: " + type.getName());
        }

        String path = ITEM_ICON_DIR + fileName;
        Image icon = new Image(Objects.requireNonNull(
                getClass().getResourceAsStream(path),
                "Item icon not found: " + path));
        itemIconCache.put(type, icon);
        return icon;
    }

    public void start(Runnable onFrame) {
        renderLoop = new AnimationTimer() {
            @Override
            public void handle(long now) {
                renderNow = now;
                render();
                if (onFrame != null) onFrame.run();
            }
        };
        renderLoop.start();
    }

    public void stop() {
        if (renderLoop != null) renderLoop.stop();
        playerSprites.values().forEach(s -> gamePane.getChildren().remove(s));
        if (trailCanvas != null) gamePane.getChildren().remove(trailCanvas);
        if (gameOverOverlay != null) {
            gameOverOverlay.setVisible(false);
            overlayPane.getChildren().remove(gameOverOverlay);
        }
        if (liveTimerLabel != null) {
            if (liveTimerLabel.getParent() != null) {
                overlayPane.getChildren().remove(liveTimerLabel.getParent());
            }
        }
        leaderboardLabels.clear();
        bestTimesBox = null;
        playerSprites.clear();
        playerColors.clear();
        prevAlive.clear();
        prevShieldMode.clear();
        explosions.clear();
        activationWaves.clear();
        knownSlowZones.clear();
        knownFreezeZones.clear();
    }

    public void handleResize(double width, double height) {
        if (trailCanvas == null) return;
        trailCanvas.setWidth(width);
        trailCanvas.setHeight(height);
        gc.clearRect(0, 0, width, height);
    }

    private boolean gameOverShown = false;

    private void render() {
        // Update sprite positions & rotations; detect deaths
        for (Player player : gameState.getPlayers()) {
            Player.PositionSnapshot pos = player.getPositionSnapshot();
            double px = pos.x();
            double py = pos.y();
            boolean alive = player.isAlive();
            Boolean was   = prevAlive.getOrDefault(player, true);
            if (was && !alive) {
                // Player just died — queue explosion at their centre
                double cx = px + player.getWidth()  / 2.0;
                double cy = py + player.getHeight() / 2.0;
                Color color = playerColors.getOrDefault(player, Color.CYAN);
                explosions.add(new Explosion(cx, cy, color, renderNow));
                playDeathSound(player);
            }
            prevAlive.put(player, alive);

            ImageView sprite = playerSprites.get(player);
            if (sprite == null) continue;

            sprite.setLayoutX(px);
            sprite.setLayoutY(py);

            Direction dir = player.getCurrentDirection();
            if (dir != null) {
                sprite.setRotate(dir.rotationDegrees());
            }

            // Spawn protection: toggle se sprite
            if (alive && player.hasSpawnProtection()) {
                boolean blink = (System.currentTimeMillis() / 150) % 2 == 0;
                sprite.setOpacity(blink ? 0.35 : 0.85);
                sprite.setVisible(true);
            } else {
                sprite.setOpacity(1.0);
                sprite.setVisible(alive);
            }

            if (alive && player.hasShieldMode()) {
                sprite.setEffect(new DropShadow(10, Color.web("#1A2F8A")));
            } else {
                sprite.setEffect(null);
            }
        }

        captureItemTriggerWaves();

        drawTrails();
        drawSlowItemFields();
        drawFreezeItemFields();
        drawItemLayer();
        drawActivationWaves();
        drawInventoryHUD();
        drawExplosions();

        if (liveTimerLabel != null) {
            if (gameState.isTimedMode()) {
                double remaining = gameState.getTimedRemainingSec();
                liveTimerLabel.setText(formatTime(remaining));
                if (remaining <= 10) {
                    liveTimerLabel.setStyle(
                            "-fx-text-fill: #FF4444; -fx-font-size: 26px; " +
                            "-fx-font-family: 'Courier New'; -fx-font-weight: bold; " +
                            "-fx-effect: dropshadow(gaussian, #000000, 4, 0.8, 0, 0);");
                }
            } else if (gameState.isKillsMode()) {
                int target = gameState.getKillTarget();
                liveTimerLabel.setText("Ziel: " + target + " Kills");
            } else if (gameState.isLastSurvivorMode()) {
                long alive = gameState.getPlayers().stream().filter(Player::isAlive).count();
                liveTimerLabel.setText("Verbleibend: " + alive);
            } else {
                double secs = gameState.getSurvivalTimeSec();
                liveTimerLabel.setText(String.format("%.2f s", secs));
            }
        }

        if (!leaderboardLabels.isEmpty() && gameState.isRespawnMode()) {
            List<Player> sorted = new ArrayList<>(gameState.getPlayers());
            sorted.sort((a, b) -> Integer.compare(b.getKills(), a.getKills()));
            for (int i = 0; i < leaderboardLabels.size(); i++) {
                Label entry = leaderboardLabels.get(i);
                if (i < sorted.size()) {
                    Player p = sorted.get(i);
                    entry.setText(p.getName() + " - " + p.getKills());
                    int fontSize = (i == 0) ? 16 : 13;
                    entry.setStyle(
                            "-fx-text-fill: " + p.getColor() + "; -fx-font-size: " + fontSize + "px; " +
                            "-fx-font-family: 'Courier New'; -fx-font-weight: bold; " +
                            "-fx-effect: dropshadow(gaussian, #000000, 3, 0.8, 0, 0);");
                    entry.setVisible(true);
                    entry.setManaged(true);
                } else {
                    entry.setVisible(false);
                    entry.setManaged(false);
                }
            }
        }

        if (gameState.isGameOver() && gameOverOverlay != null && !gameOverShown) {
            gameOverShown = true;
            if (gameState.isSingleplayer() && survivalTimeLabel != null) {
                double secs = gameState.getSurvivalTimeSec();
                survivalTimeLabel.setText(String.format("\u00dcberlebenszeit: %.2f s", secs));
                survivalTimeLabel.setVisible(true);
                survivalTimeLabel.setManaged(true);
            }
            if (gameState.isTimedMode()) {
                buildTimedScoreboard();
            }
            if (gameState.isKillsMode()) {
                buildTimedScoreboard();
            }
            if (gameState.isLastSurvivorMode()) {
                buildLastSurvivorSummary();
            }
            gameOverOverlay.setVisible(true);
        }
    }

    private void drawTrails() {
        if (gc == null) return;

        // Clear and redraw every frame so trimmed trail segments disappear
        gc.clearRect(0, 0, trailCanvas.getWidth(), trailCanvas.getHeight());

        for (Player player : gameState.getPlayers()) {
            Color color = playerColors.getOrDefault(player, Color.CYAN);
            String skin = player.getEquippedTrailSkin();
            
            if (skin != null) {
                switch (skin) {
                    case "skin_blue" -> color = Color.BLUE;
                    case "skin_gold" -> color = Color.GOLD;
                    case "skin_rainbow" -> {
                        // Hue shift based on time for rainbow effect
                        double hue = (renderNow / 10_000_000.0) % 360.0;
                        color = Color.hsb(hue, 1.0, 1.0);
                        gc.setEffect(new javafx.scene.effect.DropShadow(10, color));
                    }
                    default -> gc.setEffect(null); // Clear effect for standard/other skins
                }
            } else {
                gc.setEffect(null);
            }

            gc.setStroke(color);
            gc.setLineWidth("skin_gold".equals(skin) ? 5.0 : 3.0); // Make gold trail thicker. Idk why, but looks like you are heavy and powerful :)

            // Draw all currently retained sealed segments.
            // The oldest segment is drawn from its trim position so the tail
            // retreats smoothly rather than vanishing all at once
            player.forEachSealedSegmentTrimmed((seg, offset) -> {
                double len = seg.length();
                double t   = (len > 0 && offset > 0) ? Math.min(offset / len, 1.0) : 0.0;
                double fromX = seg.startX() + (seg.endX() - seg.startX()) * t;
                double fromY = seg.startY() + (seg.endY() - seg.startY()) * t;
                gc.strokeLine(fromX, fromY, seg.endX(), seg.endY());
            });

            // Draw the active (growing) segment, applying any trim offset so the
            // tail retreats smoothly even when there are no sealed segments left.
            TrailSegment active = player.getActiveSegment();
            if (active != null) {
                double activeOffset = player.getActiveSegmentTrimOffset();
                double activeLen    = active.length();
                double t = (activeLen > 0 && activeOffset > 0)
                        ? Math.min(activeOffset / activeLen, 1.0) : 0.0;
                double fromX = active.startX() + (active.endX() - active.startX()) * t;
                double fromY = active.startY() + (active.endY() - active.startY()) * t;
                gc.strokeLine(fromX, fromY, active.endX(), active.endY());
            }
            gc.setEffect(null);
        }
    }

    private void drawItemLayer() {
        if (gc == null) return;

        for (Item item : gameState.getItems()) {
            if (item.isCollected()) continue;

            double r  = item.getRadius();
            double cx = item.getX();
            double cy = item.getY();

            Image icon = loadItemIcon(item);

            double iconSize = r * 4.0;
            gc.drawImage(icon, cx - iconSize / 2.0, cy - iconSize / 2.0, iconSize, iconSize);
        }
    }

    private void drawSlowItemFields() {
        if (gc == null) return;

        double pulse = 0.65 + 0.35 * Math.sin(renderNow / 250_000_000.0);
        for (SlowItemFieldZone zone : gameState.getSlowItemFieldZones()) {
            double cx = zone.getCenterX();
            double cy = zone.getCenterY();
            double r = zone.getRadius();

            Color base = Color.web("#9B5CFF");
            gc.setFill(base.deriveColor(0, 1, 0.8, 0.14 * pulse));
            gc.fillOval(cx - r, cy - r, r * 2, r * 2);

            gc.setStroke(base.deriveColor(0, 1, 1.1, 0.5 + 0.3 * pulse));
            gc.setLineWidth(3.0);
            gc.strokeOval(cx - r, cy - r, r * 2, r * 2);

            double innerR = r * (0.55 + 0.06 * Math.sin(renderNow / 160_000_000.0));
            gc.setStroke(base.deriveColor(0, 1, 1.3, 0.65));
            gc.setLineWidth(1.6);
            gc.strokeOval(cx - innerR, cy - innerR, innerR * 2, innerR * 2);

            Image icon = loadItemIcon(new SlowItemField(cx, cy));
            double iconSize = r * 0.9;
            gc.drawImage(icon, cx - iconSize / 2.0, cy - iconSize / 2.0, iconSize, iconSize);
        }
    }

    private void drawFreezeItemFields() {
        if (gc == null) return;

        double pulse = 0.65 + 0.35 * Math.sin(renderNow / 210_000_000.0);
        for (FreezeItemFieldZone zone : gameState.getFreezeItemFieldZones()) {
            double cx = zone.getCenterX();
            double cy = zone.getCenterY();
            double r = zone.getRadius();

            Color base = Color.web("#7EDBFF");
            gc.setFill(base.deriveColor(0, 1, 0.9, 0.16 * pulse));
            gc.fillOval(cx - r, cy - r, r * 2, r * 2);

            gc.setStroke(base.deriveColor(0, 1, 1.2, 0.6 + 0.25 * pulse));
            gc.setLineWidth(3.2);
            gc.strokeOval(cx - r, cy - r, r * 2, r * 2);

            double innerR = r * (0.42 + 0.08 * Math.sin(renderNow / 140_000_000.0));
            gc.setStroke(base.deriveColor(0, 1, 1.35, 0.8));
            gc.setLineWidth(2.0);
            gc.strokeOval(cx - innerR, cy - innerR, innerR * 2, innerR * 2);

            Image icon = loadItemIcon(new FreezeItemField(cx, cy));
            double iconSize = r * 0.9;
            gc.drawImage(icon, cx - iconSize / 2.0, cy - iconSize / 2.0, iconSize, iconSize);
        }
    }
    
    private void drawInventoryHUD() {
        if (gc == null) return;
        
        List<Player> players = gameState.getPlayers();
        if (players.isEmpty()) return;

        // Group players by team/inventory key to share displays
        java.util.Map<Integer, java.util.List<Player>> teamGroups = new java.util.LinkedHashMap<>();
        for (int i = 0; i < players.size(); i++) {
            Player p = players.get(i);
            int invKey = p.getTeam() != 0 ? p.getTeam() : -(i + 1);
            teamGroups.computeIfAbsent(invKey, k -> new java.util.ArrayList<>()).add(p);
        }

        double panelSize = 90;
        double panelGap  = 12;
        double totalW    = teamGroups.size() * (panelSize + panelGap) - panelGap;
        double startX    = (trailCanvas.getWidth() - totalW) / 2.0;
        double hudY      = trailCanvas.getHeight() - panelSize - 12;

        int groupIdx = 0;
        for (java.util.Map.Entry<Integer, java.util.List<Player>> entry : teamGroups.entrySet()) {
            int invKey = entry.getKey();
            java.util.List<Player> groupPlayers = entry.getValue();
            
            double panelX = startX + groupIdx * (panelSize + panelGap);
            
            java.util.List<Color> groupColors = new java.util.ArrayList<>();
            boolean anyShieldActive = false;
            for (Player p : groupPlayers) {
                groupColors.add(playerColors.getOrDefault(p, Color.CYAN));
                if (p.hasShieldMode()) anyShieldActive = true;
            }
            
            Color primaryColor = groupColors.get(0);
            
            Item held = gameState.getTeamInventory(invKey).peek();
            double slotSize = 56;
            double slotX = panelX + (panelSize - slotSize) / 2.0;
            double slotY = hudY + (panelSize - slotSize) / 2.0;

            gc.setStroke(primaryColor.deriveColor(0, 1, 1, 0.75));
            gc.setLineWidth(1.8);
            gc.strokeRect(slotX, slotY, slotSize, slotSize);
            
            if (held != null) {
                Image icon = loadItemIcon(held);
                double iconInset = 4;
                gc.drawImage(icon, slotX + iconInset, slotY + iconInset,
                        slotSize - iconInset * 2, slotSize - iconInset * 2);
            } else {
                double emptyPulse = 0.3 + 0.15 * Math.sin(renderNow / 400_000_000.0);
                gc.setStroke(primaryColor.deriveColor(0, 1, 1, emptyPulse * 0.6));
                gc.setLineWidth(1.0);
                gc.strokeRect(slotX + 2, slotY + 2, slotSize - 4, slotSize - 4);
                
                // Diagonal lines pattern
                gc.setStroke(primaryColor.deriveColor(0, 1, 1, emptyPulse * 0.4));
                gc.setLineWidth(1.0);
                gc.save();
                gc.beginPath();
                gc.rect(slotX + 2, slotY + 2, slotSize - 4, slotSize - 4);
                gc.closePath();
                gc.clip();
                for (int d = 0; d < 8; d++) {
                    double offset = d * 10;
                    gc.strokeLine(slotX + offset, slotY, slotX, slotY + offset);
                    gc.strokeLine(slotX + slotSize, slotY + offset, slotX + offset, slotY + slotSize);
                }
                gc.restore();
            }
            
            // animated scan lines
            if (anyShieldActive) {
                double scanPos = (renderNow / 600_000_000.0 + groupIdx * 0.3) % 1.0;
                gc.setStroke(primaryColor.deriveColor(0, 1, 1.5, 0.7));
                gc.setLineWidth(2.0);
                double scanY1 = slotY + 3 + scanPos * (slotSize - 6);
                gc.strokeLine(slotX + 2, scanY1, slotX + slotSize - 2, scanY1);
                
                double scanY2 = slotY + 3 + ((scanPos + 0.5) % 1.0) * (slotSize - 6);
                gc.setStroke(primaryColor.deriveColor(0, 1, 1.5, 0.4));
                gc.setLineWidth(1.0);
                gc.strokeLine(slotX + 2, scanY2, slotX + slotSize - 2, scanY2);
            }
            
            groupIdx++;
        }
    }

    private void drawExplosions() {
        if (explosions.isEmpty()) return;
        explosions.removeIf(exp -> {
            double t = (renderNow - exp.spawnNanos) / (double) Explosion.DURATION_NS;
            if (t >= 1.0) return true;

            double alpha = 1.0 - t;

            // Central flash
            double flashR = (1.0 - t) * (1.0 - t) * 28;
            gc.setFill(exp.color.deriveColor(0, 1, 1.4, alpha * 0.9));
            gc.fillOval(exp.cx - flashR, exp.cy - flashR, flashR * 2, flashR * 2);

            // Expanding ring
            double ringR  = t * Explosion.MAX_RADIUS;
            double ringW  = 4 * (1.0 - t);
            gc.setStroke(exp.color.deriveColor(0, 1, 1.2, alpha * 0.6));
            gc.setLineWidth(ringW);
            gc.strokeOval(exp.cx - ringR, exp.cy - ringR, ringR * 2, ringR * 2);

            // Particles flying outward
            double dotR = 4.5 * alpha;
            gc.setFill(exp.color.deriveColor(0, 1, 1.3, alpha));
            for (double angle : exp.angles) {
                double pr = ringR * 0.85;
                double px = exp.cx + Math.cos(angle) * pr;
                double py = exp.cy + Math.sin(angle) * pr;
                gc.fillOval(px - dotR, py - dotR, dotR * 2, dotR * 2);
            }
            return false;
        });
    }

    private void captureItemTriggerWaves() {
        for (Player player : gameState.getPlayers()) {
            boolean current = player.hasShieldMode();
            boolean previous = prevShieldMode.getOrDefault(player, false);
            if (!previous && current && player.isAlive()) {
                double cx = player.getX() + player.getWidth() / 2.0;
                double cy = player.getY() + player.getHeight() / 2.0;
                Color waveColor = playerColors.getOrDefault(player, Color.CYAN);
                activationWaves.add(new ActivationWave(cx, cy, waveColor, renderNow));
            }
            prevShieldMode.put(player, current);
        }

        for (SlowItemFieldZone zone : gameState.getSlowItemFieldZones()) {
            if (knownSlowZones.add(zone)) {
                Color waveColor = Color.web("#9B5CFF");
                activationWaves.add(new ActivationWave(
                        zone.getCenterX(),
                        zone.getCenterY(),
                        waveColor,
                        renderNow));
            }
        }
        knownSlowZones.retainAll(gameState.getSlowItemFieldZones());

        for (FreezeItemFieldZone zone : gameState.getFreezeItemFieldZones()) {
            if (knownFreezeZones.add(zone)) {
                Color waveColor = Color.web("#7EDBFF");
                activationWaves.add(new ActivationWave(
                        zone.getCenterX(),
                        zone.getCenterY(),
                        waveColor,
                        renderNow));
            }
        }
        knownFreezeZones.retainAll(gameState.getFreezeItemFieldZones());
    }

    private void drawActivationWaves() {
        if (activationWaves.isEmpty()) return;

        activationWaves.removeIf(wave -> {
            double t = (renderNow - wave.spawnNanos) / (double) ActivationWave.DURATION_NS;
            if (t >= 1.0) return true;

            double alpha = 1.0 - t;
            double radius = 10.0 + t * ActivationWave.MAX_RADIUS;

            gc.setStroke(wave.color.deriveColor(0, 1, 1.2, alpha * 0.85));
            gc.setLineWidth(3.0 - 1.4 * t);
            gc.strokeOval(wave.cx - radius, wave.cy - radius, radius * 2, radius * 2);

            double inner = radius * 0.72;
            gc.setStroke(wave.color.deriveColor(0, 1, 1.05, alpha * 0.45));
            gc.setLineWidth(1.4 - 0.8 * t);
            gc.strokeOval(wave.cx - inner, wave.cy - inner, inner * 2, inner * 2);
            return false;
        });
    }

    private void buildTimedScoreboard() {
        List<Player> players = gameState.getPlayers();
        boolean hasTeams = players.stream().anyMatch(p -> p.getTeam() != 0);

        int insertIndex = 1; // after the "GAME OVER" title

        if (hasTeams) {
            Map<Integer, Integer> teamKills = new java.util.LinkedHashMap<>();
            for (Player p : players) {
                int team = p.getTeam();
                if (team == 0) continue;
                teamKills.merge(team, p.getKills(), Integer::sum);
            }

            // Find max kills and check for ties
            int maxKills = teamKills.values().stream().mapToInt(Integer::intValue).max().orElse(0);
            java.util.List<Integer> winners = teamKills.entrySet().stream()
                    .filter(e -> e.getValue() == maxKills)
                    .map(Map.Entry::getKey)
                    .toList();

            Label resultLabel;
            if (winners.size() > 1) {
                resultLabel = new Label("UNENTSCHIEDEN");
                resultLabel.setStyle("-fx-text-fill: #FFD700; -fx-font-size: 30px; -fx-font-family: 'Courier New'; -fx-font-weight: bold;");
            } else {
                int winnerTeam = winners.get(0);
                resultLabel = new Label("GEWINNER: Team " + winnerTeam);
                resultLabel.setStyle("-fx-text-fill: #FFD700; -fx-font-size: 30px; -fx-font-family: 'Courier New'; -fx-font-weight: bold;");
            }
            gameOverOverlay.getChildren().add(insertIndex++, resultLabel);

            for (Map.Entry<Integer, Integer> entry : teamKills.entrySet()) {
                String teamLabel = "Team " + entry.getKey() + ":  " + entry.getValue() + " Kills";
                Label tl = new Label(teamLabel);
                String teamColor = winners.contains(entry.getKey()) ? "#FFD700" : "#AAAAAA";
                tl.setStyle("-fx-text-fill: " + teamColor + "; -fx-font-size: 18px; -fx-font-family: 'Courier New'; -fx-font-weight: bold;");
                gameOverOverlay.getChildren().add(insertIndex++, tl);
            }

            Label spacer = new Label("");
            spacer.setMinHeight(8);
            gameOverOverlay.getChildren().add(insertIndex++, spacer);
        } else {
            int maxKills = players.stream().mapToInt(Player::getKills).max().orElse(0);
            java.util.List<Player> winners = players.stream()
                    .filter(p -> p.getKills() == maxKills)
                    .toList();

            Label resultLabel;
            if (winners.size() > 1) {
                resultLabel = new Label("UNENTSCHIEDEN");
                resultLabel.setStyle("-fx-text-fill: #FFD700; -fx-font-size: 30px; -fx-font-family: 'Courier New'; -fx-font-weight: bold;");
            } else {
                Player winner = winners.get(0);
                resultLabel = new Label("GEWINNER: " + winner.getName());
                resultLabel.setStyle("-fx-text-fill: " + winner.getColor() + "; -fx-font-size: 30px; -fx-font-family: 'Courier New'; -fx-font-weight: bold;");
            }
            gameOverOverlay.getChildren().add(insertIndex++, resultLabel);
        }

        HBox header = new HBox(20);
        header.setAlignment(Pos.CENTER);
        header.setPadding(new Insets(6, 20, 2, 20));
        Label hName = new Label("SPIELER");
        hName.setMinWidth(160);
        hName.setStyle("-fx-text-fill: #888888; -fx-font-size: 14px; -fx-font-family: 'Courier New'; -fx-font-weight: bold;");
        Label hKills = new Label("KILLS");
        hKills.setMinWidth(70);
        hKills.setAlignment(Pos.CENTER);
        hKills.setStyle("-fx-text-fill: #888888; -fx-font-size: 14px; -fx-font-family: 'Courier New'; -fx-font-weight: bold;");
        Label hDeaths = new Label("TODE");
        hDeaths.setMinWidth(70);
        hDeaths.setAlignment(Pos.CENTER);
        hDeaths.setStyle("-fx-text-fill: #888888; -fx-font-size: 14px; -fx-font-family: 'Courier New'; -fx-font-weight: bold;");
        Label hKd = new Label("K/D");
        hKd.setMinWidth(70);
        hKd.setAlignment(Pos.CENTER);
        hKd.setStyle("-fx-text-fill: #888888; -fx-font-size: 14px; -fx-font-family: 'Courier New'; -fx-font-weight: bold;");
        header.getChildren().addAll(hName, hKills, hDeaths, hKd);
        gameOverOverlay.getChildren().add(insertIndex++, header);

        List<Player> sorted = new ArrayList<>(players);
        sorted.sort((a, b) -> Integer.compare(b.getKills(), a.getKills()));

        for (Player p : sorted) {
            HBox row = new HBox(20);
            row.setAlignment(Pos.CENTER);
            row.setPadding(new Insets(2, 20, 2, 20));

            String teamSuffix = (p.getTeam() != 0) ? "  [T" + p.getTeam() + "]" : "";
            Label nameLabel = new Label(p.getName() + teamSuffix);
            nameLabel.setMinWidth(160);
            nameLabel.setStyle("-fx-text-fill: " + p.getColor() + "; -fx-font-size: 16px; -fx-font-family: 'Courier New'; -fx-font-weight: bold;");

            Label killsLabel = new Label(String.valueOf(p.getKills()));
            killsLabel.setMinWidth(70);
            killsLabel.setAlignment(Pos.CENTER);
            killsLabel.setStyle("-fx-text-fill: #00FF88; -fx-font-size: 16px; -fx-font-family: 'Courier New'; -fx-font-weight: bold;");

            Label deathsLabel = new Label(String.valueOf(p.getDeaths()));
            deathsLabel.setMinWidth(70);
            deathsLabel.setAlignment(Pos.CENTER);
            deathsLabel.setStyle("-fx-text-fill: #FF6666; -fx-font-size: 16px; -fx-font-family: 'Courier New'; -fx-font-weight: bold;");

            String kdStr = p.getDeaths() == 0
                    ? String.valueOf(p.getKills())
                    : String.format("%.2f", (double) p.getKills() / p.getDeaths());
            Label kdLabel = new Label(kdStr);
            kdLabel.setMinWidth(70);
            kdLabel.setAlignment(Pos.CENTER);
            kdLabel.setStyle("-fx-text-fill: #CCCCCC; -fx-font-size: 16px; -fx-font-family: 'Courier New';");

            row.getChildren().addAll(nameLabel, killsLabel, deathsLabel, kdLabel);
            gameOverOverlay.getChildren().add(insertIndex++, row);
        }
    }

    private void buildLastSurvivorSummary() {
        List<Player> players = gameState.getPlayers();
        List<Player> alive = players.stream().filter(Player::isAlive).toList();

        Label resultLabel;
        if (alive.isEmpty()) {
            resultLabel = new Label("NIEMAND ÜBERLEBT");
            resultLabel.setStyle("-fx-text-fill: #FFD700; -fx-font-size: 30px; -fx-font-family: 'Courier New'; -fx-font-weight: bold;");
        } else if (alive.size() == 1) {
            Player winner = alive.get(0);
            if (winner.getTeam() != 0) {
                resultLabel = new Label("GEWINNER: Team " + winner.getTeam());
                resultLabel.setStyle("-fx-text-fill: #FFD700; -fx-font-size: 30px; -fx-font-family: 'Courier New'; -fx-font-weight: bold;");
            } else {
                resultLabel = new Label("GEWINNER: " + winner.getName());
                resultLabel.setStyle("-fx-text-fill: " + winner.getColor() + "; -fx-font-size: 30px; -fx-font-family: 'Courier New'; -fx-font-weight: bold;");
            }
        } else {
            // Team match: multiple players alive but only one team remains
            int winnerTeam = alive.get(0).getTeam();
            resultLabel = new Label(winnerTeam == 0 ? "MEHRERE ÜBERLEBENDE" : "GEWINNER: Team " + winnerTeam);
            resultLabel.setStyle("-fx-text-fill: #FFD700; -fx-font-size: 30px; -fx-font-family: 'Courier New'; -fx-font-weight: bold;");
        }

        gameOverOverlay.getChildren().add(1, resultLabel);
    }

    private void playDeathSound(Player player) {
        String soundId = player.getEquippedDeathSound();
        if (soundId == null || soundId.isBlank()) return;

        String resourcePath = Catalogs.deathSoundResourcePath(soundId);
        if (resourcePath == null) return;

        AudioClip clip = deathSoundCache.computeIfAbsent(soundId, id -> {
            URL resource = getClass().getResource(resourcePath);
            if (resource == null) {
                LOG.log(Level.WARNING, "Death sound not found: {0}", resourcePath);
                return null;
            }
            try {
                return new AudioClip(resource.toExternalForm());
            } catch (RuntimeException ex) {
                LOG.log(Level.WARNING, "Failed to load death sound " + resourcePath, ex);
                return null;
            }
        });

        if (clip == null) return;
        try {
            clip.play();
        } catch (RuntimeException ex) {
            LOG.log(Level.WARNING, "Failed to play death sound " + soundId, ex);
        }
    }

    private static String formatTime(double totalSeconds) {
        int mins = (int) (totalSeconds / 60);
        int secs = (int) (totalSeconds % 60);
        return String.format("%d:%02d", mins, secs);
    }
}


