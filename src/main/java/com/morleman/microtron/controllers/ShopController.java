package com.morleman.microtron.controllers;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.morleman.microtron.catalog.Catalogs;
import com.morleman.microtron.data.SaveManager;
import com.morleman.microtron.models.ShopItem;
import com.morleman.microtron.rendering.SceneNavigator;

import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.Border;
import javafx.scene.layout.BorderStroke;
import javafx.scene.layout.BorderStrokeStyle;
import javafx.scene.layout.BorderWidths;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.util.Duration;

public class ShopController {

    private static final Logger LOG = Logger.getLogger(ShopController.class.getName());

    private static final String FILTER_ACCENT = "#FFD700";

    @FXML private Label coinsLabel;
    @FXML private FlowPane itemsContainer;
    
    @FXML private Button btnFilterAll;
    @FXML private Button btnFilterPlayerSkins;
    @FXML private Button btnFilterTrails;
    @FXML private Button btnFilterMusic;
    @FXML private Button btnFilterDeathSounds;
    @FXML private Button btnFilterStartupSounds;

    private final List<ShopItem> shopItems = new ArrayList<>();
    private FilterCategory currentFilter = FilterCategory.ALL;

    private enum FilterCategory {
        ALL,
        PLAYER_SKINS,
        TRAILS,
        MUSIC,
        DEATH_SOUNDS,
        STARTUP_SOUNDS
    }

    private void setFilter(FilterCategory filterCategory) {
        currentFilter = filterCategory;
        updateUI();
    }

    @FXML
    public void filterAll() {
        setFilter(FilterCategory.ALL);
    }

    @FXML
    public void filterPlayerSkins() {
        setFilter(FilterCategory.PLAYER_SKINS);
    }

    @FXML
    public void filterTrails() {
        setFilter(FilterCategory.TRAILS);
    }

    @FXML
    public void filterMusic() {
        setFilter(FilterCategory.MUSIC);
    }

    @FXML
    public void filterDeathSounds() {
        setFilter(FilterCategory.DEATH_SOUNDS);
    }

    @FXML
    public void filterStartupSounds() {
        setFilter(FilterCategory.STARTUP_SOUNDS);
    }

    @FXML
    public void initialize() {
        loadShopInventoryFromCatalog();

        updateUI();
    }

    private void loadShopInventoryFromCatalog() {
        shopItems.clear();
        shopItems.addAll(Catalogs.staticShopInventory());
    }

    private static String filterButtonStyle(boolean active) {
        String background = active ? FILTER_ACCENT : "#000000";
        String text = active ? "#000000" : FILTER_ACCENT;
        return "-fx-background-color: " + background + "; "
             + "-fx-border-color: " + FILTER_ACCENT + "; "
             + "-fx-text-fill: " + text + "; "
             + "-fx-font-family: 'Courier New'; "
             + "-fx-font-weight: bold; "
             + "-fx-cursor: hand;";
    }

    private void updateUI() {
        SaveManager saveManager = SaveManager.getInstance();
        coinsLabel.setText("Coins: " + saveManager.getCoins());

        btnFilterAll.setStyle(filterButtonStyle(currentFilter == FilterCategory.ALL));
        btnFilterPlayerSkins.setStyle(filterButtonStyle(currentFilter == FilterCategory.PLAYER_SKINS));
        btnFilterTrails.setStyle(filterButtonStyle(currentFilter == FilterCategory.TRAILS));
        btnFilterMusic.setStyle(filterButtonStyle(currentFilter == FilterCategory.MUSIC));
        btnFilterDeathSounds.setStyle(filterButtonStyle(currentFilter == FilterCategory.DEATH_SOUNDS));
        btnFilterStartupSounds.setStyle(filterButtonStyle(currentFilter == FilterCategory.STARTUP_SOUNDS));
        
        itemsContainer.getChildren().clear();

        List<ShopItem> filteredItems = shopItems.stream()
                .filter(this::matchesCurrentFilter)
                .sorted(Comparator.comparing(ShopItem::getRarity))
                .toList();

        for (ShopItem item : filteredItems) {
            VBox card = new VBox(10);
            card.setAlignment(Pos.CENTER);
            card.setPadding(new Insets(15));
            
            // Set frame color based on rarity
            Color frameColor = Color.web(item.getRarity().getColorHex());
            card.setBorder(new Border(new BorderStroke(frameColor, BorderStrokeStyle.SOLID, new CornerRadii(5), new BorderWidths(3))));
            card.setBackground(new Background(new BackgroundFill(Color.web("#111111"), new CornerRadii(5), Insets.EMPTY)));

            Label nameLabel = new Label(item.getName() + " (" + getDisplayCategory(item) + ")");
            nameLabel.setStyle("-fx-text-fill: white; -fx-font-size: 16px; -fx-font-weight: bold;");

            Button actionButton = new Button();
            boolean isOwned = saveManager.hasItem(item.getId());

            if (isOwned) {
                actionButton.setText("Owned");
                actionButton.setDisable(true);
                actionButton.setStyle("-fx-background-color: #555555; -fx-text-fill: white;");
            } else {
                actionButton.setText(item.getPrice() + " Coins");
                actionButton.setStyle("-fx-background-color: #FFD700; -fx-text-fill: black; -fx-font-weight: bold; -fx-cursor: hand;");
                actionButton.setOnAction(e -> handleBuy(item));
            }

            card.getChildren().addAll(nameLabel, actionButton);
            itemsContainer.getChildren().add(card);
        }
    }

    private static String getDisplayCategory(ShopItem item) {
        if (isStartupSoundItem(item)) return "STARTUP SOUND";
        if (isMusicItem(item)) return "MUSIC";
        if (isDeathSoundItem(item)) return "DEATH SOUND";
        if (item.getType() == ShopItem.Type.SOUND) return "SOUND";
        if (isTrailSkinItem(item)) return "TRAIL";
        if (isPlayerSkinItem(item)) return "PLAYER SKIN";
        return "SKIN";
    }

    private boolean matchesCurrentFilter(ShopItem item) {
        return switch (currentFilter) {
            case ALL -> true;
            case PLAYER_SKINS -> isPlayerSkinItem(item);
            case TRAILS -> isTrailSkinItem(item);
            case MUSIC -> isMusicItem(item);
            case DEATH_SOUNDS -> isDeathSoundItem(item);
            case STARTUP_SOUNDS -> isStartupSoundItem(item);
        };
    }

    private static boolean isPlayerSkinItem(ShopItem item) {
        return Catalogs.isPlayerSkinId(item.getId());
    }

    private static boolean isTrailSkinItem(ShopItem item) {
        return Catalogs.isTrailSkinId(item.getId());
    }

    private static boolean isMusicItem(ShopItem item) {
        return Catalogs.isMusicItemId(item.getId());
    }

    private static boolean isStartupSoundItem(ShopItem item) {
        return Catalogs.STARTUP_SOUND_ITEM_ID.equals(item.getId());
    }

    private static boolean isDeathSoundItem(ShopItem item) {
        return item.getType() == ShopItem.Type.SOUND
                && !isMusicItem(item)
                && !isStartupSoundItem(item);
    }

    private void handleBuy(ShopItem item) {
        SaveManager saveManager = SaveManager.getInstance();
        if (saveManager.tryPurchaseItem(item)) {
            updateUI();
            return;
        }

        // Insufficient funds feedback
        coinsLabel.setStyle("-fx-font-family: 'Courier New'; -fx-font-size: 24px; -fx-font-weight: bold; -fx-effect: dropshadow(gaussian, gold, 10, 0.3, 0, 0);");
        Timeline timeline = new Timeline(
            new KeyFrame(Duration.ZERO, new KeyValue(coinsLabel.textFillProperty(), Color.web("#ff6666"))),
            new KeyFrame(Duration.seconds(0.5), new KeyValue(coinsLabel.textFillProperty(), Color.GOLD))
        );
        timeline.play();
    }

    @FXML
    public void onBack() {
        Stage stage = (Stage) coinsLabel.getScene().getWindow();
        try {
            LobbyController lobbyController = SceneNavigator.navigateTo(stage, "/com/morleman/microtron/Lobby.fxml");
            if (lobbyController != null) {
                lobbyController.onBackToModeSelect();
            }
        } catch (java.io.IOException e) {
            LOG.log(Level.WARNING, "Failed to navigate back to lobby", e);
        }
    }
}
