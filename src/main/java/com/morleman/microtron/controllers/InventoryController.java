package com.morleman.microtron.controllers;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.morleman.microtron.audio.AudioManager;
import com.morleman.microtron.catalog.Catalogs;
import com.morleman.microtron.data.SaveManager;
import com.morleman.microtron.rendering.SceneNavigator;

import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * Manages the inventory screen where players can view and toggle their unlocked cosmetics and music.
 */
public class InventoryController {

    private static final Logger LOG = Logger.getLogger(InventoryController.class.getName());

    private static final String STARTUP_SOUND_ITEM_ID = "startup-os";
    private static final String STARTUP_SOUND_LABEL = "startup-os";
    private static final String OWNED_LABEL = "GEKAUFT";
    private static final String ITEM_NAME_STYLE = "-fx-text-fill: #FFFFFF; -fx-font-size: 15px; -fx-font-family: 'Courier New';";
    private static final String HINT_STYLE = "-fx-text-fill: #888888; -fx-font-family: 'Courier New'; -fx-font-size: 10px;";

    private final AudioManager audioManager = AudioManager.getInstance();

    @FXML private VBox itemsBox;

    @FXML
    public void initialize() {
        SaveManager saveManager = SaveManager.getInstance();
        audioManager.syncMenuMusicWithSave();
        itemsBox.getChildren().clear();
        Set<String> unlocked = saveManager.getUnlockedItems();

        HBox columns = new HBox(24);
        columns.setAlignment(Pos.TOP_CENTER);
        columns.setFillHeight(false);
        columns.setMaxWidth(1400);

        VBox startupColumn = createCategoryColumn("STARTUP SOUND");
        VBox musicColumn = createCategoryColumn("MUSIC");
        VBox playerSkinColumn = createCategoryColumn("PLAYER SKIN");
        VBox trailColumn = createCategoryColumn("TRAIL");
        VBox deathSoundColumn = createCategoryColumn("DEATH SOUND");

        addStartupSoundSection(startupColumn, saveManager);
        addMusicSection(musicColumn, collectSorted(unlocked, InventoryController::isMusicItem, InventoryController::getMusicName), saveManager);
        addOwnedSection(playerSkinColumn, collectSorted(unlocked, InventoryController::isPlayerSkin, InventoryController::getPlayerSkinName), InventoryController::getPlayerSkinName, "Noch keine Player-Skins gekauft.");
        addOwnedSection(trailColumn, collectSorted(unlocked, InventoryController::isTrailSkin, InventoryController::getTrailName), InventoryController::getTrailName, "Noch keine Trails gekauft.");
        addOwnedSection(deathSoundColumn, collectSorted(unlocked, InventoryController::isSupportedDeathSound, InventoryController::getDeathSoundName), InventoryController::getDeathSoundName, "Im Moment keine Death-Sounds gekauft.");

        columns.getChildren().addAll(startupColumn, musicColumn, playerSkinColumn, trailColumn, deathSoundColumn);
        itemsBox.getChildren().add(columns);

        Label hint = new Label("Auswahl der gekauften Cosmetics erfolgt in der Lobby pro Spieler.");
        hint.setStyle(HINT_STYLE);
        itemsBox.getChildren().add(hint);
    }

    private VBox createCategoryColumn(String titleText) {
        VBox column = new VBox(10);
        column.setAlignment(Pos.TOP_LEFT);
        column.setPrefWidth(255);
        column.setMinWidth(230);
        column.setStyle("-fx-background-color: rgba(0, 0, 0, 0.35); -fx-border-color: #00FF00; -fx-border-width: 1; -fx-padding: 12;");

        Label title = new Label(titleText);
        title.setStyle("-fx-text-fill: #00FF00; -fx-font-size: 18px; -fx-font-family: 'Courier New'; -fx-font-weight: bold;");
        column.getChildren().add(title);

        return column;
    }

    private void addStartupSoundSection(VBox column, SaveManager saveManager) {
        if (saveManager.hasItem(STARTUP_SOUND_ITEM_ID)) {
            HBox startupRow = new HBox(15);
            startupRow.setAlignment(Pos.CENTER_LEFT);
            startupRow.prefWidthProperty().bind(column.widthProperty());

            Label startupLabel = new Label(STARTUP_SOUND_LABEL);
            startupLabel.setWrapText(true);
            startupLabel.setMinWidth(0);
            startupLabel.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(startupLabel, Priority.ALWAYS);
            startupLabel.setStyle(ITEM_NAME_STYLE);

            Button startupToggleBtn = new Button();
            Runnable refreshStartupToggle = () -> {
                boolean active = saveManager.isActive(STARTUP_SOUND_ITEM_ID);
                startupToggleBtn.setText(active ? "☑" : "☐");
                applyToggleStyle(startupToggleBtn, active);
            };

            refreshStartupToggle.run();
            startupToggleBtn.setOnAction(e -> {
                saveManager.toggleActive(STARTUP_SOUND_ITEM_ID);
                refreshStartupToggle.run();
            });

            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            startupRow.getChildren().addAll(startupLabel, spacer, startupToggleBtn);
            column.getChildren().add(startupRow);

            Label startupHint = new Label("Startup-Sound wird nur abgespielt, wenn das Kästchen aktiviert ist.");
            startupHint.setWrapText(true);
            startupHint.setStyle(HINT_STYLE);
            column.getChildren().add(startupHint);
        } else {
            addEmptyLabel(column, "Noch kein Startup-Sound gekauft.");
        }
    }

    private void addOwnedSection(VBox column, List<String> ids, Function<String, String> labelMapper, String emptyText) {
        if (ids.isEmpty()) {
            addEmptyLabel(column, emptyText);
            return;
        }

        for (String id : ids) {
            HBox row = new HBox(15);
            row.setAlignment(Pos.CENTER_LEFT);
            row.prefWidthProperty().bind(column.widthProperty());

            Label nameLbl = new Label(labelMapper.apply(id));
            nameLbl.setWrapText(true);
            nameLbl.setMinWidth(0);
            nameLbl.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(nameLbl, Priority.ALWAYS);
            nameLbl.setStyle(ITEM_NAME_STYLE);

            Label ownedLbl = new Label(OWNED_LABEL);
            ownedLbl.setMinWidth(Region.USE_PREF_SIZE);
            ownedLbl.setMaxWidth(Region.USE_PREF_SIZE);
            ownedLbl.setStyle("-fx-background-color: #00AA00; -fx-text-fill: #000000; -fx-font-family: 'Courier New'; -fx-font-weight: bold; -fx-padding: 4 8 4 8;");
            HBox.setMargin(ownedLbl, new Insets(0, 0, 0, 2));

            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            row.getChildren().addAll(nameLbl, spacer, ownedLbl);
            column.getChildren().add(row);
        }
    }

    private void addMusicSection(VBox column, List<String> ids, SaveManager saveManager) {
        if (ids.isEmpty()) {
            addEmptyLabel(column, "Noch keine Musik gekauft.");
            return;
        }

        List<Runnable> rowRefreshers = new ArrayList<>();

        for (String id : ids) {
            HBox row = new HBox(15);
            row.setAlignment(Pos.CENTER_LEFT);
            row.prefWidthProperty().bind(column.widthProperty());

            Label nameLbl = new Label(getMusicName(id));
            nameLbl.setWrapText(true);
            nameLbl.setMinWidth(0);
            nameLbl.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(nameLbl, Priority.ALWAYS);
            nameLbl.setStyle(ITEM_NAME_STYLE);

            Button toggleBtn = new Button();
            Runnable refreshToggle = () -> {
                boolean active = saveManager.isActive(id);
                toggleBtn.setText(active ? "☑" : "☐");
                applyToggleStyle(toggleBtn, active);
            };
            rowRefreshers.add(refreshToggle);

            refreshToggle.run();
            toggleBtn.setOnAction(e -> {
                saveManager.toggleActive(id);
                rowRefreshers.forEach(Runnable::run);
                audioManager.syncMenuMusicWithSave();
            });

            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            row.getChildren().addAll(nameLbl, spacer, toggleBtn);
            column.getChildren().add(row);
        }

        Label hint = new Label("Nur ein Musik-Track kann gleichzeitig aktiv sein.");
        hint.setWrapText(true);
        hint.setStyle(HINT_STYLE);
        column.getChildren().add(hint);
    }

    private void addEmptyLabel(VBox column, String text) {
        Label emptyLbl = new Label(text);
        emptyLbl.setWrapText(true);
        emptyLbl.setStyle("-fx-text-fill: #888888; -fx-font-family: 'Courier New';");
        column.getChildren().add(emptyLbl);
    }

    private static void applyToggleStyle(Button toggleButton, boolean active) {
        toggleButton.setStyle(active
                ? "-fx-background-color: #003300; -fx-border-color: #00AA00; -fx-border-width: 2; -fx-text-fill: #00FF00; -fx-font-family: 'Courier New'; -fx-font-weight: bold; -fx-font-size: 18px; -fx-padding: 2 8 2 8; -fx-cursor: hand;"
                : "-fx-background-color: #111111; -fx-border-color: #555555; -fx-border-width: 2; -fx-text-fill: #999999; -fx-font-family: 'Courier New'; -fx-font-weight: bold; -fx-font-size: 18px; -fx-padding: 2 8 2 8; -fx-cursor: hand;");
    }

    private static List<String> collectSorted(Set<String> unlocked, Predicate<String> filter, Function<String, String> displayName) {
        return unlocked.stream()
                .filter(filter)
                .sorted(Comparator.comparing(displayName))
                .toList();
    }

    private static boolean isTrailSkin(String id) {
        return Catalogs.isTrailSkinId(id);
    }

    private static boolean isPlayerSkin(String id) {
        if (!Catalogs.isPlayerSkinId(id)) return false;
        String normalized = Catalogs.normalizePlayerSkinBaseName(id);
        String resourcePath = "/assets/img/player/" + normalized + ".png";
        return InventoryController.class.getResource(resourcePath) != null;
    }

    private static String getTrailName(String skinId) {
        return Catalogs.trailDisplayName(skinId, "Unbekannter Trail");
    }

    private static String getPlayerSkinName(String skinId) {
        if (skinId == null) return "Unbekannter Player-Skin";
        return Catalogs.normalizePlayerSkinBaseName(skinId);
    }

    private static boolean isMusicItem(String id) {
        return Catalogs.isMusicItemId(id);
    }

    private static String getMusicName(String musicId) {
        String baseName = Catalogs.extractMusicBaseName(musicId);
        if (baseName == null) {
            return "Unbekannte Musik";
        }
        String display = Catalogs.humanizeToken(baseName);
        return display.isBlank() ? "Unbekannte Musik" : display;
    }

    @FXML
    public void onBack() {
        Stage stage = (Stage) itemsBox.getScene().getWindow();
        try {
            SceneNavigator.navigateTo(stage, "/com/morleman/microtron/Lobby.fxml");
        } catch (java.io.IOException e) {
            LOG.log(Level.WARNING, "Failed to navigate back to lobby", e);
        }
    }

    private static boolean isSupportedDeathSound(String soundId) {
        return Catalogs.isSupportedDeathSound(soundId);
    }

    private static String getDeathSoundName(String soundId) {
        return Catalogs.deathSoundDisplayName(soundId);
    }
}
