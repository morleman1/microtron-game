package com.morleman.microtron.controllers;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.morleman.microtron.audio.AudioManager;
import com.morleman.microtron.catalog.Catalogs;
import com.morleman.microtron.data.SaveManager;
import com.morleman.microtron.game.GameMode;
import com.morleman.microtron.game.MatchMode;
import com.morleman.microtron.input.GamepadInputController;
import com.morleman.microtron.input.InputManager;
import com.morleman.microtron.models.BotDifficulty;
import com.morleman.microtron.models.Direction;
import com.morleman.microtron.models.PlayerConfig;
import com.morleman.microtron.rendering.SceneNavigator;

import javafx.application.Platform;
import javafx.event.EventHandler;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

public class LobbyController {

    private static final Logger LOG = Logger.getLogger(LobbyController.class.getName());

    @FXML private Label     lblPlayerCount;
    @FXML private Label     startErrorLabel;
    @FXML private VBox      playerListBox;
    @FXML private StackPane rootPane;
    @FXML private Button    btnDecrease;
    @FXML private Button    btnExitApp;
    @FXML private VBox      modeSelectScreen;
    @FXML private VBox      lobbyContent;
    @FXML private Label     lblModeTitle;
    @FXML private HBox      playerCountBox;
    @FXML private HBox      botDifficultyBox;
    @FXML private Button    btnSpeedSlow;
    @FXML private Button    btnSpeedRegular;
    @FXML private Button    btnSpeedFast;
    @FXML private Button    btnBotDifficultyEasy;
    @FXML private Button    btnBotDifficultyRegular;
    @FXML private Button    btnBotDifficultyHard;
    @FXML private Label     headerName;
    @FXML private Label     headerTeam;

    private static final int MIN_PLAYERS_MP = 2;
    private static final int MAX_PLAYERS    = 6;

    private static final String[] PLAYER_COLORS = {
        "#00FFFF", "#FF6D00", "#B2FF59", "#FF4081", "#FFD600", "#EA80FC"
    };

    private static final String[] TEAM_COLORS  = {"#444444", "#00FFFF", "#FF6D00", "#B2FF59"};
    private static final String[] TEAM_LABELS  = {"KEIN TEAM", "TEAM  1", "TEAM  2", "TEAM  3"};

    // Distinct shades per team so teammates are recognisable but clearly in the same colour family
    private static final String[][] TEAM_SHADES = {
        {},
        {"#00FFFF", "#00BBFF", "#0077FF", "#4499FF", "#00EEFF", "#7733FF"},
        {"#FF6D00", "#FF3300", "#FFAA00", "#FF5599", "#FF1144", "#FFCC33"},
        {"#B2FF59", "#00FF88", "#66FF00", "#00FFCC", "#88FF44", "#33FFAA"},
    };

    private static final KeyCode[] DEFAULT_ITEM_KEYS = {
        KeyCode.DIGIT1, KeyCode.MINUS, KeyCode.DIGIT8,
        KeyCode.BACK_SPACE, KeyCode.DIGIT6, KeyCode.B
    };

    enum PlayerSpeed {
        SLOW(350.0),
        REGULAR(450.0),
        FAST(650.0);

        private final double value;

        PlayerSpeed(double value) {
            this.value = value;
        }

        public double value() {
            return value;
        }
    }

    private int      playerCount  = 2;
    private GameMode selectedMode = GameMode.MULTIPLAYER;
    private PlayerSpeed selectedSpeed = PlayerSpeed.REGULAR;
    private BotDifficulty selectedBotDifficulty = BotDifficulty.REGULAR;

    // Parallel lists – one entry per player slot (up to MAX_PLAYERS).
    private final List<TextField>    nameFields       = new ArrayList<>();
    private final List<int[]>        teamSelections   = new ArrayList<>();
    private final List<Button>       teamButtons      = new ArrayList<>();
    private final List<HBox>         teamBoxes        = new ArrayList<>();

    private final List<int[]>        controllerIndex  = new ArrayList<>();
    private final List<Button>       ctrlBtns         = new ArrayList<>();
    // CAVE: availableControllers is scanned at init only! Tom falls for this all the time :)
    private List<String>             availableControllers   = new ArrayList<>();
    private final List<Button>       keyBtns                = new ArrayList<>();
    private final List<Map<Direction, KeyCode>> keyMappings = new ArrayList<>();
    // for keyboard players only
    private final List<KeyCode>     itemUseKeys             = new ArrayList<>();
    private final List<String>      trailSkinSelections     = new ArrayList<>();
    private final List<String>      playerSkinSelections    = new ArrayList<>();
    private final List<String>      deathSoundSelections    = new ArrayList<>();
    private       StackPane                     keyConfigOverlay = null;

    private AudioManager audioManager;

    @FXML
    public void initialize() {
        availableControllers = GamepadInputController.getAvailableGamepadNames();
        setupRootFocusHandling();
        initializePlayerSlots();
        initializeAudioManager();
        LobbySessionStore.State restoredState = restoreSavedSessionState();
        initializeLobbyUi(restoredState != null);
    }

    private void setupRootFocusHandling() {
        Platform.runLater(() -> {
            if (rootPane != null) {
                rootPane.setFocusTraversable(true);
                rootPane.requestFocus();
            }
        });
    }

    private void initializePlayerSlots() {
        for (int i = 0; i < MAX_PLAYERS; i++) {
            nameFields.add(createDefaultNameField(i));
            teamSelections.add(new int[]{0});
            teamButtons.add(new Button(TEAM_LABELS[0]));
            controllerIndex.add(new int[]{-1});
            keyMappings.add(createDefaultDirectionMapping(i));
            itemUseKeys.add(DEFAULT_ITEM_KEYS[i % DEFAULT_ITEM_KEYS.length]);
            trailSkinSelections.add(null);
            playerSkinSelections.add(null);
            deathSoundSelections.add(null);
        }
    }

    private TextField createDefaultNameField(int playerIndex) {
        TextField tf = new TextField("Spieler " + (playerIndex + 1));
        tf.textProperty().addListener((observable, oldValue, newValue) -> {
            if (newValue != null && newValue.length() > 15) { // needed for UI
                tf.setText(oldValue);
            }
        });
        tf.setStyle(nameFieldStyle());
        return tf;
    }

    private Map<Direction, KeyCode> createDefaultDirectionMapping(int playerIndex) {
        Map<KeyCode, Direction> defMap = InputManager.getDefaultKeyMapping(playerIndex);
        Map<Direction, KeyCode> dirMap = new EnumMap<>(Direction.class);
        for (Map.Entry<KeyCode, Direction> kv : defMap.entrySet()) {
            dirMap.put(kv.getValue(), kv.getKey());
        }
        return dirMap;
    }

    private void initializeAudioManager() {
        audioManager = AudioManager.getInstance();
        audioManager.syncMenuMusicWithSave();
    }

    private LobbySessionStore.State restoreSavedSessionState() {
        LobbySessionStore.State state = LobbySessionStore.load();
        if (state == null) {
            lblPlayerCount.setText(String.valueOf(playerCount));
            return null;
        }

        playerCount = state.playerCount();
        lblPlayerCount.setText(String.valueOf(playerCount));
        for (int i = 0; i < MAX_PLAYERS; i++) {
            applySavedStateToSlot(i, state);
        }
        selectedMode = state.gameMode();
        selectedSpeed = state.playerSpeed();
        selectedBotDifficulty = state.botDifficulty();
        return state;
    }

    private void applySavedStateToSlot(int slotIndex, LobbySessionStore.State state) {
        nameFields.get(slotIndex).setText(state.names().get(slotIndex));
        teamSelections.get(slotIndex)[0] = state.teams().get(slotIndex);
        controllerIndex.get(slotIndex)[0] = state.controllerIndices().get(slotIndex);
        keyMappings.get(slotIndex).clear();
        keyMappings.get(slotIndex).putAll(state.keyMaps().get(slotIndex));
        itemUseKeys.set(slotIndex, state.itemUseKeys().get(slotIndex));
        if (slotIndex < state.trailSkins().size()) {
            trailSkinSelections.set(slotIndex, state.trailSkins().get(slotIndex));
        }
        if (slotIndex < state.playerSkins().size()) {
            playerSkinSelections.set(slotIndex, state.playerSkins().get(slotIndex));
        }
        if (slotIndex < state.deathSounds().size()) {
            String restoredSound = state.deathSounds().get(slotIndex);
            deathSoundSelections.set(slotIndex, isSupportedDeathSound(restoredSound) ? restoredSound : null);
        }
    }

    private void initializeLobbyUi(boolean restoredSession) {
        updateSpeedButtons();
        updateBotDifficultyButtons();

        buildAllRows();

        if (btnExitApp != null) {
            btnExitApp.toFront();
        }

        if (restoredSession) {
            showLobby();
        }
        // Otherwise modeSelectScreen is already visible (default in FXML)
    }

    private void saveState() {
        LobbySessionStore.save(captureCurrentSessionState());
    }

    private LobbySessionStore.State captureCurrentSessionState() {
        List<String> names = new ArrayList<>(MAX_PLAYERS);
        List<Integer> teams = new ArrayList<>(MAX_PLAYERS);
        List<Integer> controllerIndices = new ArrayList<>(MAX_PLAYERS);
        List<Map<Direction, KeyCode>> keyMaps = new ArrayList<>(MAX_PLAYERS);
        List<KeyCode> savedItemUseKeys = new ArrayList<>(MAX_PLAYERS);
        List<String> savedTrailSkins = new ArrayList<>(MAX_PLAYERS);
        List<String> savedPlayerSkins = new ArrayList<>(MAX_PLAYERS);
        List<String> savedDeathSounds = new ArrayList<>(MAX_PLAYERS);

        for (int i = 0; i < MAX_PLAYERS; i++) {
            names.add(nameFields.get(i).getText());
            teams.add(teamSelections.get(i)[0]);
            controllerIndices.add(controllerIndex.get(i)[0]);
            keyMaps.add(new EnumMap<>(keyMappings.get(i)));
            savedItemUseKeys.add(itemUseKeys.get(i));
            savedTrailSkins.add(trailSkinSelections.get(i));
            savedPlayerSkins.add(playerSkinSelections.get(i));
            savedDeathSounds.add(deathSoundSelections.get(i));
        }

        return new LobbySessionStore.State(
                playerCount,
                names,
                teams,
                controllerIndices,
                keyMaps,
                savedItemUseKeys,
                savedTrailSkins,
                savedPlayerSkins,
                savedDeathSounds,
                selectedMode,
                selectedSpeed,
                selectedBotDifficulty);
    }

    @FXML
    public void onExit() {
        Stage stage = (Stage) playerListBox.getScene().getWindow();
        stage.close();
    }

    @FXML
    public void onIncrease() {
        if (selectedMode == GameMode.SINGLEPLAYER) return;
        if (playerCount < MAX_PLAYERS) {
            playerCount++;
            // If the newly visible slot's stored controller is already taken, reset it
            int newIdx = playerCount - 1;
            int ci = controllerIndex.get(newIdx)[0];
            if (ci >= 0 && isControllerTaken(ci, newIdx)) {
                controllerIndex.get(newIdx)[0] = -1;
            }
            lblPlayerCount.setText(String.valueOf(playerCount));
            updateVisibility();
        }
    }

    @FXML
    public void onDecrease() {
        if (selectedMode == GameMode.SINGLEPLAYER) return;
        if (playerCount > MIN_PLAYERS_MP) {
            playerCount--;
            lblPlayerCount.setText(String.valueOf(playerCount));
            updateVisibility();
        }
    }

    @FXML
    public void onSelectSpeedSlow() {
        selectedSpeed = PlayerSpeed.SLOW;
        updateSpeedButtons();
    }

    @FXML
    public void onSelectSpeedRegular() {
        selectedSpeed = PlayerSpeed.REGULAR;
        updateSpeedButtons();
    }

    @FXML
    public void onSelectSpeedFast() {
        selectedSpeed = PlayerSpeed.FAST;
        updateSpeedButtons();
    }

    @FXML
    public void onSelectBotDifficultyEasy() {
        selectedBotDifficulty = BotDifficulty.EASY;
        updateBotDifficultyButtons();
    }

    @FXML
    public void onSelectBotDifficultyRegular() {
        selectedBotDifficulty = BotDifficulty.REGULAR;
        updateBotDifficultyButtons();
    }

    @FXML
    public void onSelectBotDifficultyHard() {
        selectedBotDifficulty = BotDifficulty.HARD;
        updateBotDifficultyButtons();
    }

    private void updateSpeedButtons() {
        if (btnSpeedSlow == null || btnSpeedRegular == null || btnSpeedFast == null) return;
        String accent = "#00FFFF";
        btnSpeedSlow.setStyle(neonToggleStyle(accent, selectedSpeed == PlayerSpeed.SLOW));
        btnSpeedRegular.setStyle(neonToggleStyle(accent, selectedSpeed == PlayerSpeed.REGULAR));
        btnSpeedFast.setStyle(neonToggleStyle(accent, selectedSpeed == PlayerSpeed.FAST));
    }

    private void updateBotDifficultyButtons() {
        if (btnBotDifficultyEasy == null || btnBotDifficultyRegular == null || btnBotDifficultyHard == null) return;
        String accent = "#FF00FF";
        btnBotDifficultyEasy.setStyle(neonToggleStyle(accent, selectedBotDifficulty == BotDifficulty.EASY));
        btnBotDifficultyRegular.setStyle(neonToggleStyle(accent, selectedBotDifficulty == BotDifficulty.REGULAR));
        btnBotDifficultyHard.setStyle(neonToggleStyle(accent, selectedBotDifficulty == BotDifficulty.HARD));
    }

    private static String neonToggleStyle(String accentHex, boolean active) {
        String bg = active ? accentHex : "#000000";
        String text = active ? "#000000" : accentHex;
        return "-fx-background-color: " + bg + "; "
             + "-fx-border-color: " + accentHex + "; "
             + "-fx-text-fill: " + text + "; "
             + "-fx-font-family: 'Courier New'; "
             + "-fx-font-weight: bold; "
             + "-fx-cursor: hand;";
    }

    // visibility is controlled later by updateVisibility()
    private void buildAllRows() {
        playerListBox.getChildren().clear();
        ctrlBtns.clear();
        keyBtns.clear();
        teamBoxes.clear();
        for (int i = 0; i < MAX_PLAYERS; i++) {
            playerListBox.getChildren().add(buildRow(i));
        }
    }

    private void updateVisibility() {
        boolean isSP = selectedMode == GameMode.SINGLEPLAYER;
        if (isSP && playerCount != 1) {
            playerCount = 1;
            lblPlayerCount.setText("1");
        }
        normalizeTeamSelectionsForActivePlayers();
        for (int i = 0; i < MAX_PLAYERS; i++) {
            playerListBox.getChildren().get(i).setVisible(i < playerCount);
        }
        if (isSP) {
            // Teams not available in SP
            for (HBox box : teamBoxes) {
                box.setVisible(false);
            }
        } else {
            updateTeamVisibility();
        }
        refreshControllerButtons();
        updateCountButtons();
        // Recompute height after row/team visibility changes to avoid clipping
        updatePlayerListBoxHeight();
    }

    private void updateCountButtons() {
        boolean isSP = selectedMode == GameMode.SINGLEPLAYER;
        boolean canDecrease = !isSP && playerCount > MIN_PLAYERS_MP;
        btnDecrease.setDisable(!canDecrease);
        if (canDecrease) {
            btnDecrease.setStyle(
                "-fx-background-color: #000000; "
              + "-fx-border-color: #00FFFF; "
              + "-fx-border-width: 2; "
              + "-fx-text-fill: #00FFFF; "
              + "-fx-font-size: 16px; "
              + "-fx-font-family: 'Courier New'; "
              + "-fx-cursor: hand; "
              + "-fx-pref-width: 44; -fx-pref-height: 36;");
        } else {
            btnDecrease.setStyle(
                "-fx-background-color: #0a0a0a; "
              + "-fx-border-color: #2a2a2a; "
              + "-fx-border-width: 2; "
              + "-fx-text-fill: #383838; "
              + "-fx-font-size: 16px; "
              + "-fx-font-family: 'Courier New'; "
              + "-fx-cursor: default; "
              + "-fx-pref-width: 44; -fx-pref-height: 36;");
        }
    }

    private void updateTeamVisibility() {
        int maxTeams = availableTeamCount(playerCount);
        boolean showTeams = maxTeams > 0;

        // Provide space constantly by NOT setting managed to false
        headerTeam.setVisible(showTeams);

        for (int i = 0; i < MAX_PLAYERS; i++) {
            HBox box = teamBoxes.get(i);
            boolean showTeamsForRow = showTeams && i < playerCount;
            box.setVisible(showTeamsForRow);

            if (!showTeamsForRow) continue;
            updateTeamBtn(i);
        }

        headerName.setPrefWidth(260);
        for (TextField nameField : nameFields) {
            nameField.setPrefWidth(250);
            nameField.setMaxWidth(250);
        }

        updatePlayerListBoxHeight();
    }

    private static int availableTeamCount(int count) {
        if (count == 4) return 2;
        if (count == 6) return 3;
        return 0;
    }

    private void normalizeTeamSelectionsForActivePlayers() {
        int maxTeams = selectedMode == GameMode.SINGLEPLAYER ? 0 : availableTeamCount(playerCount);
        for (int i = 0; i < playerCount; i++) {
            int team = teamSelections.get(i)[0];
            if (team < 0 || team > maxTeams) {
                teamSelections.get(i)[0] = 0;
            }
        }
    }

    private List<String> getAvailableTrailSkins() {
        List<String> skins = new ArrayList<>();
        skins.add(null);
        for (String id : SaveManager.getInstance().getUnlockedItems()) {
            if (Catalogs.isTrailSkinId(id)) {
                skins.add(id);
            }
        }
        return skins;
    }

    private List<String> getAvailablePlayerSkins() {
        List<String> skins = new ArrayList<>();
        skins.add(null);
        for (String id : SaveManager.getInstance().getUnlockedItems()) {
            if (Catalogs.isPlayerSkinId(id)) {
                skins.add(id);
            }
        }
        return skins;
    }

    private String getPlayerSkinName(String skinId) {
        if (skinId == null) {
            return "Standard";
        }
        String base = Catalogs.normalizePlayerSkinBaseName(skinId);
        String display = Catalogs.humanizeToken(base);
        return display.isBlank() ? base : display;
    }

    private List<String> getAvailableDeathSounds() {
        List<String> sounds = new ArrayList<>();
        sounds.add(null);
        for (String id : SaveManager.getInstance().getUnlockedItems()) {
            if (isSupportedDeathSound(id)) {
                sounds.add(id);
            }
        }
        return sounds;
    }

    private static boolean isSupportedDeathSound(String soundId) {
        return Catalogs.isSupportedDeathSound(soundId);
    }

    private static String getDeathSoundName(String soundId) {
        return Catalogs.deathSoundDisplayName(soundId);
    }

    private void updateTeamBtn(int index) {
        Button btn = teamButtons.get(index);
        int teamIdx = teamSelections.get(index)[0];
        btn.setText(TEAM_LABELS[teamIdx]);
        
        String color = TEAM_COLORS[teamIdx];
        if (teamIdx > 0) {
            btn.setStyle("-fx-background-color: " + color + "; "
                       + "-fx-text-fill: #000000; "
                       + "-fx-font-family: 'Courier New'; "
                       + "-fx-font-size: 14px; "
                       + "-fx-font-weight: bold; "
                       + "-fx-border-color: " + color + "; "
                       + "-fx-border-width: 2; "
                       + "-fx-border-radius: 2; "
                       + "-fx-background-radius: 2; "
                       + "-fx-cursor: hand; "
                       + "-fx-pref-width: 110; "
                       + "-fx-alignment: center; "
                       + "-fx-effect: dropshadow(gaussian, " + color + ", 10, 0.5, 0, 0);");
        } else {
            btn.setStyle("-fx-background-color: #000000; "
                       + "-fx-border-color: " + color + "; "
                       + "-fx-border-width: 2; "
                       + "-fx-border-radius: 2; "
                       + "-fx-background-radius: 2; "
                       + "-fx-text-fill: " + color + "; "
                       + "-fx-font-family: 'Courier New'; "
                       + "-fx-font-size: 14px; "
                       + "-fx-font-weight: bold; "
                       + "-fx-pref-width: 110; "
                       + "-fx-alignment: center; "
                       + "-fx-cursor: hand;");
        }
    }

    private HBox buildRow(int index) {
        String accent = PLAYER_COLORS[index % PLAYER_COLORS.length];

        HBox row = new HBox(0);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(10, 12, 10, 12));
        row.setStyle("-fx-border-color: " + accent + "44; "
                   + "-fx-border-width: 1; "
                   + "-fx-border-radius: 2; "
                   + "-fx-background-color: " + accent + "0A; "
                   + "-fx-background-radius: 2;");

        Label numLabel = new Label("SPIELER  " + (index + 1));
        numLabel.setPrefWidth(175);
        numLabel.setStyle("-fx-font-size: 16px; "
                        + "-fx-font-family: 'Courier New'; "
                        + "-fx-font-weight: bold; "
                        + "-fx-text-fill: " + accent + "; "
                        + "-fx-effect: dropshadow(gaussian, " + accent + ", 2, 0.3, 0, 0);");

        TextField nameField = nameFields.get(index);
        configureNameFieldForRow(nameField);
        HBox.setMargin(nameField, new Insets(0, 10, 0, 0));

        HBox teamBox = new HBox(8);
        teamBox.setAlignment(Pos.CENTER_LEFT);
        teamBox.setPrefWidth(130);
        teamBox.setMinWidth(130);
        teamBox.setMaxWidth(130);

        Button teamBtn = teamButtons.get(index);
        updateTeamBtn(index);
        teamBtn.setOnAction(e -> {
            int maxTeams = availableTeamCount(playerCount);
            if (maxTeams > 0) {
                int nextTeam = (teamSelections.get(index)[0] + 1) % (maxTeams + 1);
                teamSelections.get(index)[0] = nextTeam;
                updateTeamBtn(index);
            }
        });
        teamBox.getChildren().add(teamBtn);

        teamBoxes.add(teamBox);
        row.getChildren().addAll(numLabel, nameField, teamBox);

        addControllerAndKeyControls(row, index);
        addCosmeticControls(row, index);

        return row;
    }

    private void configureNameFieldForRow(TextField nameField) {
        nameField.setPrefWidth(250);
        nameField.setMaxWidth(250);
        nameField.setStyle(nameFieldStyle());

        // Re-check secret music immediately when letters are added/removed in name input
        // Remember: this is one of the key features! :)
        nameField.textProperty().addListener((obs, oldVal, newVal) -> {
            String before = oldVal == null ? "" : oldVal;
            String after = newVal == null ? "" : newVal;
            if (containsLetterChange(before, after)) {
                checkAndManageSecretAudio();
            }
        });
    }

    private void addControllerAndKeyControls(HBox row, int index) {
        Button ctrlBtn = new Button(controllerBtnText(index));
        applyControllerBtnStyle(ctrlBtn, index);
        ctrlBtn.setOnAction(e -> {
            cycleControllerSelection(index);
            syncDefaultNameForController(index);
            refreshControllerButtons();
        });
        HBox.setMargin(ctrlBtn, new Insets(0, 0, 0, 20));
        row.getChildren().add(ctrlBtn);
        ctrlBtns.add(ctrlBtn);

        // visible only when keyboard is active!
        Button keyBtn = new Button("\u2699 Tasten");
        keyBtn.setOnAction(e -> openKeyConfigDialog(index));
        applyKeyBtnStyle(keyBtn, index);
        HBox.setMargin(keyBtn, new Insets(0, 0, 0, 8));
        row.getChildren().add(keyBtn);
        keyBtns.add(keyBtn);
    }

    private void addCosmeticControls(HBox row, int index) {
        Button trailSkinBtn = new Button("\u3030 " + Catalogs.trailDisplayName(trailSkinSelections.get(index), "Standard"));
        trailSkinBtn.setStyle(
            "-fx-background-color: #000000; "
          + "-fx-border-color: #00FFFF; "
          + "-fx-border-width: 2; "
          + "-fx-border-radius: 2; "
          + "-fx-background-radius: 2; "
          + "-fx-text-fill: #00FFFF; "
          + "-fx-font-family: 'Courier New'; "
          + "-fx-font-size: 14px; "
          + "-fx-cursor: hand;");
        trailSkinBtn.setOnAction(e -> {
            List<String> availableSkins = getAvailableTrailSkins();
            String currentSkin = trailSkinSelections.get(index);
            int currentIdx = availableSkins.indexOf(currentSkin);
            int nextIdx = (currentIdx + 1) % availableSkins.size();
            trailSkinSelections.set(index, availableSkins.get(nextIdx));
            trailSkinBtn.setText("\u3030 " + Catalogs.trailDisplayName(trailSkinSelections.get(index), "Standard"));
        });
        HBox.setMargin(trailSkinBtn, new Insets(0, 0, 0, 8));
        row.getChildren().add(trailSkinBtn);

        Button playerSkinBtn = new Button("\u25A3 " + getPlayerSkinName(playerSkinSelections.get(index)));
        playerSkinBtn.setStyle(
                "-fx-background-color: #000000; "
              + "-fx-border-color: #66FFCC; "
              + "-fx-border-width: 2; "
              + "-fx-border-radius: 2; "
              + "-fx-background-radius: 2; "
              + "-fx-text-fill: #66FFCC; "
              + "-fx-font-family: 'Courier New'; "
              + "-fx-font-size: 14px; "
              + "-fx-cursor: hand;");
        playerSkinBtn.setOnAction(e -> {
            List<String> availableSkins = getAvailablePlayerSkins();
            String currentSkin = playerSkinSelections.get(index);
            int currentIdx = availableSkins.indexOf(currentSkin);
            int nextIdx = (currentIdx + 1) % availableSkins.size();
            playerSkinSelections.set(index, availableSkins.get(nextIdx));
            playerSkinBtn.setText("\u25A3 " + getPlayerSkinName(playerSkinSelections.get(index)));
        });
        HBox.setMargin(playerSkinBtn, new Insets(0, 0, 0, 8));
        row.getChildren().add(playerSkinBtn);

        // Also really important feature :)
        if (!isSupportedDeathSound(deathSoundSelections.get(index))) {
            deathSoundSelections.set(index, null);
        }
        Button deathSoundBtn = new Button("\uD83D\uDC80 " + getDeathSoundName(deathSoundSelections.get(index)));
        deathSoundBtn.setStyle(
            "-fx-background-color: #000000; "
          + "-fx-border-color: #FF6666; "
          + "-fx-border-width: 2; "
          + "-fx-border-radius: 2; "
          + "-fx-background-radius: 2; "
          + "-fx-text-fill: #FF6666; "
          + "-fx-font-family: 'Courier New'; "
          + "-fx-font-size: 14px; "
          + "-fx-cursor: hand;");
        deathSoundBtn.setOnAction(e -> {
            List<String> availableSounds = getAvailableDeathSounds();
            String currentSound = deathSoundSelections.get(index);
            int currentIdx = availableSounds.indexOf(currentSound);
            int nextIdx = (currentIdx + 1) % availableSounds.size();
            deathSoundSelections.set(index, availableSounds.get(nextIdx));
            deathSoundBtn.setText("\uD83D\uDC80 " + getDeathSoundName(deathSoundSelections.get(index)));
        });
        HBox.setMargin(deathSoundBtn, new Insets(0, 0, 0, 8));
        row.getChildren().add(deathSoundBtn);
    }

    private static String nameFieldStyle() {
        return "-fx-background-color: #050510; "
             + "-fx-border-color: #005555; "
             + "-fx-border-width: 1.5; "
             + "-fx-border-radius: 2; "
             + "-fx-text-fill: #00FFFF; "
             + "-fx-font-family: 'Courier New'; "
             + "-fx-font-size: 16px; "
             + "-fx-prompt-text-fill: #004444; "
             + "-fx-highlight-fill: #00FFFF33;";
    }

    private String controllerBtnText(int index) {
        int ci = controllerIndex.get(index)[0];
        if (ci == -2) return "Bot";
        if (ci < 0) return "\u2328 Tastatur";
        String name = (ci < availableControllers.size()) ? availableControllers.get(ci) : "Controller " + (ci + 1);
        return "\uD83C\uDFAE " + name;
    }

    private void cycleControllerSelection(int index) {
        int current = controllerIndex.get(index)[0];

        if (selectedMode == GameMode.SINGLEPLAYER) {
            // In singleplayer, keep the cycle between keyboard and available controllers only.
            if (current >= 0) {
                for (int next = current + 1; next < availableControllers.size(); next++) {
                    if (!isControllerTaken(next, index)) {
                        controllerIndex.get(index)[0] = next;
                        return;
                    }
                }
                controllerIndex.get(index)[0] = -1;
                return;
            }

            for (int next = 0; next < availableControllers.size(); next++) {
                if (!isControllerTaken(next, index)) {
                    controllerIndex.get(index)[0] = next;
                    return;
                }
            }
            controllerIndex.get(index)[0] = -1;
            return;
        }
        
        // Complicated part:
        // If it was keyboard (-1), try to go to the first available controller (>= 0)
        // If it was a controller (>= 0), try to go to the next available controller.
        // If no more controllers available, go to Bot (-2).
        // If it was Bot (-2), go back to keyboard (-1).

        if (current == -2) {
            controllerIndex.get(index)[0] = -1; // Bot -> Keyboard
            return;
        }

        // Try controllers after the current one (if current == -1, starts at 0)
        for (int next = current + 1; next < availableControllers.size(); next++) {
            if (!isControllerTaken(next, index)) {
                controllerIndex.get(index)[0] = next;
                return;
            }
        }
        
        // No more controllers, so transition to Bot
        controllerIndex.get(index)[0] = -2;
    }

    private void syncDefaultNameForController(int index) {
        TextField nameField = nameFields.get(index);
        String currentName = nameField.getText() == null ? "" : nameField.getText().trim();
        String playerDefault = "Spieler " + (index + 1);
        String botDefault = "Bot " + (index + 1);

        boolean isDefaultOrEmpty = currentName.isEmpty()
                || currentName.equals(playerDefault)
                || currentName.equals(botDefault);
        if (!isDefaultOrEmpty) return;

        if (controllerIndex.get(index)[0] == -2) {
            nameField.setText(botDefault);
        } else {
            nameField.setText(playerDefault);
        }
    }

    private boolean isControllerTaken(int ci, int excludePlayer) {
        for (int i = 0; i < playerCount; i++) {
            if (i == excludePlayer) continue;
            if (controllerIndex.get(i)[0] == ci) return true;
        }
        return false;
    }

    private void refreshControllerButtons() {
        for (int i = 0; i < ctrlBtns.size(); i++) {
            ctrlBtns.get(i).setText(controllerBtnText(i));
            applyControllerBtnStyle(ctrlBtns.get(i), i);
        }
        refreshKeyButtons();
    }

    private void refreshKeyButtons() {
        for (int i = 0; i < keyBtns.size(); i++) {
            applyKeyBtnStyle(keyBtns.get(i), i);
        }
    }

    private void applyKeyBtnStyle(Button btn, int playerIndex) {
        boolean isKeyboard = controllerIndex.get(playerIndex)[0] == -1;
        btn.setVisible(true);
        btn.setManaged(true);
        btn.setDisable(!isKeyboard);
        btn.setOpacity(isKeyboard ? 1.0 : 0.35);
        btn.setStyle(
            "-fx-background-color: #000000; "
          + "-fx-border-color: #555555; "
          + "-fx-border-width: 2; "
          + "-fx-border-radius: 2; "
          + "-fx-background-radius: 2; "
          + "-fx-text-fill: #aaaaaa; "
          + "-fx-font-family: 'Courier New'; "
          + "-fx-font-size: 14px; "
          + "-fx-cursor: hand;");
    }

    private void applyControllerBtnStyle(Button btn, int playerIndex) {
        int ci = controllerIndex.get(playerIndex)[0];
        boolean active       = ci >= 0;
        boolean isBot        = ci == -2;
        boolean canAdvance   = hasAnyAvailableController(playerIndex) || true; // Can always advance to Bot
        btn.setDisable(!active && !isBot && !canAdvance);
        if (isBot) {
            btn.setStyle(controllerBtnStyleBot());
        } else {
            btn.setStyle(active ? controllerBtnStyle(true)
                       : canAdvance ? controllerBtnStyle(false)
                       : controllerBtnStyleDisabled());
        }
    }

    private boolean hasAnyAvailableController(int playerIndex) {
        for (int ci = 0; ci < availableControllers.size(); ci++) {
            if (!isControllerTaken(ci, playerIndex)) return true;
        }
        return false;
    }

    private static String controllerBtnStyle(boolean active) {
        return neonControllerButtonStyle("#00FFFF", active);
    }

    private static String controllerBtnStyleBot() {
        return neonControllerButtonStyle("#FF00FF", false);
    }

    private static String neonControllerButtonStyle(String accentHex, boolean active) {
        String bg = active ? accentHex : "#000000";
        String text = active ? "#000000" : accentHex;
        int glowRadius = active ? 10 : 8;
        double glowSpread = active ? 0.5 : 0.4;
        return "-fx-background-color: " + bg + "; "
             + "-fx-border-color: " + accentHex + "; "
             + "-fx-border-width: 2; "
             + "-fx-border-radius: 2; "
             + "-fx-background-radius: 2; "
             + "-fx-text-fill: " + text + "; "
             + "-fx-font-family: 'Courier New'; "
             + "-fx-font-size: 14px; "
             + "-fx-font-weight: bold; "
             + "-fx-cursor: hand; "
             + "-fx-effect: dropshadow(gaussian, " + accentHex + ", " + glowRadius + ", " + glowSpread + ", 0, 0);";
    }

    private static String controllerBtnStyleDisabled() {
        return "-fx-background-color: #0a0a0a; "
             + "-fx-border-color: #2a2a2a; "
             + "-fx-border-width: 2; "
             + "-fx-border-radius: 2; "
             + "-fx-background-radius: 2; "
             + "-fx-text-fill: #383838; "
             + "-fx-font-family: 'Courier New'; "
             + "-fx-font-size: 14px; "
             + "-fx-cursor: default;"; 
    }

    @FXML
    public void onSelectSingleplayer() {
        selectedMode = GameMode.SINGLEPLAYER;
        playerCount = 1;
        // Singleplayer must always be human-controlled
        if (controllerIndex.get(0)[0] == -2) {
            controllerIndex.get(0)[0] = -1;
        }
        lblPlayerCount.setText("1");
        showLobby();
    }

    @FXML
    public void onOpenInventory() {
        Stage stage = (Stage) rootPane.getScene().getWindow();
        try {
            SceneNavigator.navigateTo(stage, "/com/morleman/microtron/Inventory.fxml");
        } catch (java.io.IOException e) {
            LOG.log(java.util.logging.Level.SEVERE, "Failed to load Inventory screen", e);
        }
    }

    @FXML
    public void onOpenShop() {
        Stage stage = (Stage) rootPane.getScene().getWindow();
        try {
            com.morleman.microtron.rendering.SceneNavigator.navigateTo(stage, "/com/morleman/microtron/Shop.fxml");
        } catch (java.io.IOException e) {
            LOG.log(java.util.logging.Level.SEVERE, "Failed to load Shop screen", e);
        }
    }

    @FXML
    public void onSelectMultiplayer() {
        selectedMode = GameMode.MULTIPLAYER;
        if (playerCount < MIN_PLAYERS_MP) {
            playerCount = MIN_PLAYERS_MP;
            lblPlayerCount.setText(String.valueOf(playerCount));
        }
        showLobby();
    }

    @FXML
    public void onBackToModeSelect() {
        lobbyContent.setVisible(false);
        modeSelectScreen.setVisible(true);
        if (btnExitApp != null) {
            btnExitApp.setVisible(true);
            btnExitApp.setManaged(true);
            btnExitApp.toFront();
        }
    }

    private void showLobby() {
        modeSelectScreen.setVisible(false);
        lobbyContent.setVisible(true);
        if (btnExitApp != null) {
            btnExitApp.setVisible(false);
            btnExitApp.setManaged(false);
        }
        updateSpeedButtons();

        if (selectedMode == GameMode.SINGLEPLAYER) {
            lblModeTitle.setText("SINGLEPLAYER");
            playerCountBox.setVisible(false);
            playerCountBox.setManaged(false);
            botDifficultyBox.setVisible(false);
            botDifficultyBox.setManaged(false);
        } else {
            lblModeTitle.setText("MULTIPLAYER");
            playerCountBox.setVisible(true);
            playerCountBox.setManaged(true);
            botDifficultyBox.setVisible(true);
            botDifficultyBox.setManaged(true);
        }

        updateColumnLayout();
        updateVisibility();
    }

    private void updateColumnLayout() {
        boolean isSingleplayer = selectedMode == GameMode.SINGLEPLAYER;
        int maxTeams = isSingleplayer ? 0 : availableTeamCount(playerCount);
        boolean showTeams = maxTeams > 0;

        // As alwys: keep them managed so the layout space is reserved and doesn't shift
        // seems that I don´t have a monkey brain even tho I´m working at this studio
        headerTeam.setVisible(showTeams);
        for (HBox teamBox : teamBoxes) {
            teamBox.setVisible(showTeams);
        }

        headerName.setPrefWidth(260);
        for (TextField nameField : nameFields) {
            nameField.setPrefWidth(250);
            nameField.setMaxWidth(250);
        }

        updatePlayerListBoxHeight();
    }

    private void updatePlayerListBoxHeight() {
        int visiblePlayers = playerCount;

        if (selectedMode == GameMode.SINGLEPLAYER) {
            // Singleplayer: only 1 player, smaller box for better visibility of config
            playerListBox.setPrefHeight(80);
        } else {
            // Multiplayer: scale based on player count and team availability
            int maxTeams = availableTeamCount(playerCount);
            int baseHeight = 60 + (visiblePlayers * 54);

            if (maxTeams == 0) {
                // No teams available: more compact, center content better
                baseHeight = Math.min(baseHeight, 250);
            }
            playerListBox.setPrefHeight(baseHeight);
        }
    }

    @FXML
    public void onStart() {
        normalizeTeamSelectionsForActivePlayers();

        String startValidationError = validateStartConfiguration();
        if (startValidationError != null) {
            showStartError(startValidationError);
            return;
        }

        hideStartError();
        startGameFromCurrentMode();
    }

    private String validateStartConfiguration() {
        if (!hasAtLeastOneHumanPlayer()) {
            return "\u26A0 Mindestens ein Spieler darf kein Bot sein!";
        }

        TeamSelectionStats teamSelectionStats = collectTeamSelectionStats();
        return validateTeamDistribution(teamSelectionStats);
    }

    private boolean hasAtLeastOneHumanPlayer() {
        for (int i = 0; i < playerCount; i++) {
            if (controllerIndex.get(i)[0] != -2) {
                return true;
            }
        }
        return false;
    }

    private TeamSelectionStats collectTeamSelectionStats() {
        int playersWithTeam = 0;
        Map<Integer, Integer> teamCounts = new HashMap<>();
        for (int i = 0; i < playerCount; i++) {
            int team = teamSelections.get(i)[0];
            if (team > 0) {
                playersWithTeam++;
                teamCounts.merge(team, 1, Integer::sum);
            }
        }
        return new TeamSelectionStats(playersWithTeam, teamCounts);
    }

    private String validateTeamDistribution(TeamSelectionStats teamSelectionStats) {
        if (teamSelectionStats.playersWithTeam() == 0) {
            return null;
        }

        if (teamSelectionStats.playersWithTeam() != playerCount) {
            return "\u26A0 Alle Spieler m\u00fcssen ein Team ausgew\u00e4hlt haben!";
        }

        if (playerCount == 4 && !isValidFourPlayerTeamDistribution(teamSelectionStats.teamCounts())) {
            return "\u26A0 Bei 4 Spielern: 2 Spieler pro Team erforderlich (z.B. 2 Team1, 2 Team2)";
        }

        if (playerCount == 6 && !isValidSixPlayerTeamDistribution(teamSelectionStats.teamCounts())) {
            return "\u26A0 Bei 6 Spielern: Entweder 3 pro Team (2 Teams) oder 2 pro Team (3 Teams)";
        }

        return null;
    }

    private static boolean isValidFourPlayerTeamDistribution(Map<Integer, Integer> teamCounts) {
        return teamCounts.size() <= 2 && teamCounts.values().stream().allMatch(c -> c == 2);
    }

    private static boolean isValidSixPlayerTeamDistribution(Map<Integer, Integer> teamCounts) {
        if (teamCounts.size() == 2) {
            return teamCounts.values().stream().allMatch(c -> c == 3);
        }
        if (teamCounts.size() == 3) {
            return teamCounts.values().stream().allMatch(c -> c == 2);
        }
        return false;
    }

    private void showStartError(String message) {
        startErrorLabel.setText(message);
        startErrorLabel.setVisible(true);
        startErrorLabel.setManaged(true);
    }

    private void hideStartError() {
        startErrorLabel.setVisible(false);
        startErrorLabel.setManaged(false);
    }

    private void startGameFromCurrentMode() {
        saveState();
        if (selectedMode == GameMode.SINGLEPLAYER) {
            launchGame(MatchMode.SOLO_SURVIVAL);
        } else {
            showMPModeOverlay();
        }
    }

    private record TeamSelectionStats(int playersWithTeam, Map<Integer, Integer> teamCounts) { }

    private StackPane mpModeOverlay;

    private void showMPModeOverlay() {
        if (mpModeOverlay != null) return;

        StackPane overlay = new StackPane();
        overlay.setStyle("-fx-background-color: rgba(0, 0, 0, 0.88);");
        overlay.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);

        VBox dialog = new VBox(24);
        dialog.setAlignment(Pos.CENTER);
        dialog.setMaxWidth(560);
        dialog.setMaxHeight(340);
        dialog.setPadding(new Insets(40, 48, 40, 48));
        dialog.setStyle(
            "-fx-background-color: #050510; "
          + "-fx-border-color: #00FFFF; "
          + "-fx-border-width: 2; "
          + "-fx-border-radius: 6; "
          + "-fx-background-radius: 6;");

        Label title = new Label("SPIELMODUS  WÄHLEN");
        title.setStyle(
            "-fx-font-size: 26px; "
          + "-fx-font-family: 'Courier New'; "
          + "-fx-font-weight: bold; "
          + "-fx-text-fill: #00FFFF; "
          + "-fx-effect: dropshadow(gaussian, #00FFFF, 6, 0.4, 0, 0);");

        Region sep = new Region();
        sep.setPrefHeight(2);
        sep.setMaxWidth(Double.MAX_VALUE);
        sep.setStyle("-fx-background-color: linear-gradient(to right, transparent, #00FFFF 30%, #00FFFF 70%, transparent);");

        Button btnTimed = new Button("SPIEL AUF ZEIT");
        btnTimed.setPrefWidth(340);
        btnTimed.setPrefHeight(60);
        btnTimed.setStyle(mpModeBtnStyle());
        btnTimed.setOnAction(e -> {
            closeMPModeOverlay();
            showTimeSelectionOverlay();
        });

        Button btnLastSurvivor = new Button("LETZTER ÜBERLEBENDER");
        btnLastSurvivor.setPrefWidth(340);
        btnLastSurvivor.setPrefHeight(60);
        btnLastSurvivor.setStyle(mpModeBtnStyle());
        btnLastSurvivor.setOnAction(e -> {
            closeMPModeOverlay();
            launchGame(MatchMode.MULTIPLAYER_LAST_SURVIVOR);
        });

        Button btnKills = new Button("SPIEL AUF KILLS");
        btnKills.setPrefWidth(340);
        btnKills.setPrefHeight(60);
        btnKills.setStyle(mpModeBtnStyle());
        btnKills.setOnAction(e -> {
            closeMPModeOverlay();
            showKillSelectionOverlay();
        });

        Button btnBack = new Button("◀  ZURÜCK");
        btnBack.setStyle(
            "-fx-background-color: #000000; "
          + "-fx-border-color: #555555; "
          + "-fx-border-width: 2; "
          + "-fx-border-radius: 2; "
          + "-fx-background-radius: 2; "
          + "-fx-text-fill: #aaaaaa; "
          + "-fx-font-family: 'Courier New'; "
          + "-fx-font-size: 14px; "
          + "-fx-cursor: hand;");
        btnBack.setOnAction(e -> closeMPModeOverlay());

        dialog.getChildren().addAll(title, sep, btnTimed, btnLastSurvivor, btnKills, btnBack);
        overlay.getChildren().add(dialog);

        rootPane.getChildren().add(overlay);
        mpModeOverlay = overlay;
    }

    private void closeMPModeOverlay() {
        if (mpModeOverlay != null) {
            rootPane.getChildren().remove(mpModeOverlay);
            mpModeOverlay = null;
        }
    }

    private StackPane timeSelectOverlay;
    private int selectedTimeSec = 120; // yes, you could argue that this is a magic number

    private void showTimeSelectionOverlay() {
        if (timeSelectOverlay != null) return;

        StackPane overlay = new StackPane();
        overlay.setStyle("-fx-background-color: rgba(0, 0, 0, 0.88);");
        overlay.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);

        VBox dialog = new VBox(24);
        dialog.setAlignment(Pos.CENTER);
        dialog.setMaxWidth(520);
        dialog.setMaxHeight(400);
        dialog.setPadding(new Insets(40, 48, 40, 48));
        dialog.setStyle(
            "-fx-background-color: #050510; "
          + "-fx-border-color: #00FFFF; "
          + "-fx-border-width: 2; "
          + "-fx-border-radius: 6; "
          + "-fx-background-radius: 6;");

        Label title = new Label("SPIELZEIT  WÄHLEN");
        title.setStyle(
            "-fx-font-size: 26px; "
          + "-fx-font-family: 'Courier New'; "
          + "-fx-font-weight: bold; "
          + "-fx-text-fill: #00FFFF; "
          + "-fx-effect: dropshadow(gaussian, #00FFFF, 6, 0.4, 0, 0);");

        Region sep = new Region();
        sep.setPrefHeight(2);
        sep.setMaxWidth(Double.MAX_VALUE);
        sep.setStyle("-fx-background-color: linear-gradient(to right, transparent, #00FFFF 30%, #00FFFF 70%, transparent);");

        // Time display + buttons
        Label lblTime = new Label(formatTime(selectedTimeSec));
        lblTime.setStyle(
            "-fx-font-size: 48px; "
          + "-fx-font-family: 'Courier New'; "
          + "-fx-font-weight: bold; "
          + "-fx-text-fill: #00FFFF;");

        Button btnMinus = new Button("◀");
        btnMinus.setPrefSize(50, 50);
        btnMinus.setStyle(mpModeBtnStyle());
        btnMinus.setOnAction(e -> {
            if (selectedTimeSec > 30) {
                selectedTimeSec -= 30;
                lblTime.setText(formatTime(selectedTimeSec));
            }
        });

        Button btnPlus = new Button("▶");
        btnPlus.setPrefSize(50, 50);
        btnPlus.setStyle(mpModeBtnStyle());
        btnPlus.setOnAction(e -> {
            if (selectedTimeSec < 600) {
                selectedTimeSec += 30;
                lblTime.setText(formatTime(selectedTimeSec));
            }
        });

        HBox timeRow = new HBox(20, btnMinus, lblTime, btnPlus);
        timeRow.setAlignment(Pos.CENTER);

        HBox presets = new HBox(12);
        presets.setAlignment(Pos.CENTER);
        int[] presetTimes = {60, 120, 180, 300};
        String[] presetLabels = {"1 MIN", "2 MIN", "3 MIN", "5 MIN"};
        for (int p = 0; p < presetTimes.length; p++) {
            final int timeSec = presetTimes[p];
            Button pb = new Button(presetLabels[p]);
            pb.setStyle(
                "-fx-background-color: #000000; "
              + "-fx-border-color: #007A7A; "
              + "-fx-border-width: 2; "
              + "-fx-border-radius: 2; "
              + "-fx-background-radius: 2; "
              + "-fx-text-fill: #00CCCC; "
              + "-fx-font-family: 'Courier New'; "
              + "-fx-font-size: 14px; "
              + "-fx-font-weight: bold; "
              + "-fx-cursor: hand;");
            pb.setOnAction(e -> {
                selectedTimeSec = timeSec;
                lblTime.setText(formatTime(selectedTimeSec));
            });
            presets.getChildren().add(pb);
        }

        Region sep2 = new Region();
        sep2.setPrefHeight(2);
        sep2.setMaxWidth(Double.MAX_VALUE);
        sep2.setStyle("-fx-background-color: linear-gradient(to right, transparent, #00FFFF 30%, #00FFFF 70%, transparent);");

        Button btnStart = new Button("▶  STARTEN");
        btnStart.setPrefWidth(280);
        btnStart.setPrefHeight(54);
        btnStart.setStyle(mpModeBtnStyle());
        btnStart.setOnAction(e -> {
            closeTimeSelectOverlay();
            launchGame(MatchMode.MULTIPLAYER_TIMED, selectedTimeSec);
        });

        Button btnBack = new Button("◀  ZURÜCK");
        btnBack.setStyle(
            "-fx-background-color: #000000; "
          + "-fx-border-color: #555555; "
          + "-fx-border-width: 2; "
          + "-fx-border-radius: 2; "
          + "-fx-background-radius: 2; "
          + "-fx-text-fill: #aaaaaa; "
          + "-fx-font-family: 'Courier New'; "
          + "-fx-font-size: 14px; "
          + "-fx-cursor: hand;");
        btnBack.setOnAction(e -> {
            closeTimeSelectOverlay();
            showMPModeOverlay();
        });

        dialog.getChildren().addAll(title, sep, timeRow, presets, sep2, btnStart, btnBack);
        overlay.getChildren().add(dialog);

        rootPane.getChildren().add(overlay);
        timeSelectOverlay = overlay;
    }

    private void closeTimeSelectOverlay() {
        if (timeSelectOverlay != null) {
            rootPane.getChildren().remove(timeSelectOverlay);
            timeSelectOverlay = null;
        }
    }

    private StackPane killSelectOverlay;
    private int selectedKillTarget = 10;

    private void showKillSelectionOverlay() {
        if (killSelectOverlay != null) return;

        StackPane overlay = new StackPane();
        overlay.setStyle("-fx-background-color: rgba(0, 0, 0, 0.88);");
        overlay.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);

        VBox dialog = new VBox(24);
        dialog.setAlignment(Pos.CENTER);
        dialog.setMaxWidth(520);
        dialog.setMaxHeight(400);
        dialog.setPadding(new Insets(40, 48, 40, 48));
        dialog.setStyle(
            "-fx-background-color: #050510; "
          + "-fx-border-color: #00FFFF; "
          + "-fx-border-width: 2; "
          + "-fx-border-radius: 6; "
          + "-fx-background-radius: 6;");

        Label title = new Label("KILLS  WÄHLEN");
        title.setStyle(
            "-fx-font-size: 26px; "
          + "-fx-font-family: 'Courier New'; "
          + "-fx-font-weight: bold; "
          + "-fx-text-fill: #00FFFF; "
          + "-fx-effect: dropshadow(gaussian, #00FFFF, 6, 0.4, 0, 0);");

        Region sep = new Region();
        sep.setPrefHeight(2);
        sep.setMaxWidth(Double.MAX_VALUE);
        sep.setStyle("-fx-background-color: linear-gradient(to right, transparent, #00FFFF 30%, #00FFFF 70%, transparent);");

        Label lblKills = new Label(String.valueOf(selectedKillTarget));
        lblKills.setStyle(
            "-fx-font-size: 48px; "
          + "-fx-font-family: 'Courier New'; "
          + "-fx-font-weight: bold; "
          + "-fx-text-fill: #00FFFF;");

        Button btnMinus = new Button("◀");
        btnMinus.setPrefSize(50, 50);
        btnMinus.setStyle(mpModeBtnStyle());
        btnMinus.setOnAction(e -> {
            if (selectedKillTarget > 1) {
                selectedKillTarget -= 1;
                lblKills.setText(String.valueOf(selectedKillTarget));
            }
        });

        Button btnPlus = new Button("▶");
        btnPlus.setPrefSize(50, 50);
        btnPlus.setStyle(mpModeBtnStyle());
        btnPlus.setOnAction(e -> {
            if (selectedKillTarget < 50) {
                selectedKillTarget += 1;
                lblKills.setText(String.valueOf(selectedKillTarget));
            }
        });

        HBox killRow = new HBox(20, btnMinus, lblKills, btnPlus);
        killRow.setAlignment(Pos.CENTER);

        HBox presets = new HBox(12);
        presets.setAlignment(Pos.CENTER);
        int[] presetKills = {5, 10, 15, 25};
        String[] presetLabels = {"5", "10", "15", "25"};
        for (int p = 0; p < presetKills.length; p++) {
            final int killVal = presetKills[p];
            Button pb = new Button(presetLabels[p]);
            pb.setStyle(
                "-fx-background-color: #000000; "
              + "-fx-border-color: #007A7A; "
              + "-fx-border-width: 2; "
              + "-fx-border-radius: 2; "
              + "-fx-background-radius: 2; "
              + "-fx-text-fill: #00CCCC; "
              + "-fx-font-family: 'Courier New'; "
              + "-fx-font-size: 14px; "
              + "-fx-font-weight: bold; "
              + "-fx-cursor: hand;");
            pb.setOnAction(e -> {
                selectedKillTarget = killVal;
                lblKills.setText(String.valueOf(selectedKillTarget));
            });
            presets.getChildren().add(pb);
        }

        Region sep2 = new Region();
        sep2.setPrefHeight(2);
        sep2.setMaxWidth(Double.MAX_VALUE);
        sep2.setStyle("-fx-background-color: linear-gradient(to right, transparent, #00FFFF 30%, #00FFFF 70%, transparent);");

        Button btnStart = new Button("▶  STARTEN");
        btnStart.setPrefWidth(280);
        btnStart.setPrefHeight(54);
        btnStart.setStyle(mpModeBtnStyle());
        btnStart.setOnAction(e -> {
            closeKillSelectOverlay();
            launchGame(MatchMode.MULTIPLAYER_KILLS, 0, selectedKillTarget);
        });

        Button btnBack = new Button("◀  ZURÜCK");
        btnBack.setStyle(
            "-fx-background-color: #000000; "
          + "-fx-border-color: #555555; "
          + "-fx-border-width: 2; "
          + "-fx-border-radius: 2; "
          + "-fx-background-radius: 2; "
          + "-fx-text-fill: #aaaaaa; "
          + "-fx-font-family: 'Courier New'; "
          + "-fx-font-size: 14px; "
          + "-fx-cursor: hand;");
        btnBack.setOnAction(e -> {
            closeKillSelectOverlay();
            showMPModeOverlay();
        });

        dialog.getChildren().addAll(title, sep, killRow, presets, sep2, btnStart, btnBack);
        overlay.getChildren().add(dialog);

        rootPane.getChildren().add(overlay);
        killSelectOverlay = overlay;
    }

    private void closeKillSelectOverlay() {
        if (killSelectOverlay != null) {
            rootPane.getChildren().remove(killSelectOverlay);
            killSelectOverlay = null;
        }
    }

    private static String formatTime(int totalSec) {
        int min = totalSec / 60;
        int sec = totalSec % 60;
        return String.format("%d:%02d", min, sec);
    }

    private static String mpModeBtnStyle() {
        return "-fx-background-color: #000000; "
             + "-fx-border-color: #00FFFF; "
             + "-fx-border-width: 3; "
             + "-fx-border-radius: 2; "
             + "-fx-background-radius: 2; "
             + "-fx-text-fill: #00FFFF; "
             + "-fx-font-family: 'Courier New'; "
             + "-fx-font-size: 20px; "
             + "-fx-font-weight: bold; "
             + "-fx-cursor: hand; "
             + "-fx-effect: dropshadow(gaussian, #00FFFF, 8, 0.3, 0, 0);";
    }

    private void launchGame(MatchMode matchMode) {
        launchGame(matchMode, 0, 0);
    }

    private void launchGame(MatchMode matchMode, int timedDurationSec) {
        launchGame(matchMode, timedDurationSec, 0);
    }

    private void launchGame(MatchMode matchMode, int timedDurationSec, int killTarget) {
        normalizeTeamSelectionsForActivePlayers();

        List<PlayerConfig> configs = new ArrayList<>();
        int[] teamShadeIdx = new int[TEAM_COLORS.length];
        for (int i = 0; i < playerCount; i++) {
            String name = nameFields.get(i).getText().trim();
            int ctrlIdx = controllerIndex.get(i)[0];
            if (name.isEmpty()) {
                name = ctrlIdx == -2 ? "Bot " + (i + 1) : "Spieler " + (i + 1);
            }
            int team = teamSelections.get(i)[0];
            String color;
            if (team > 0) {
                String[] shades = TEAM_SHADES[team];
                color = shades[teamShadeIdx[team] % shades.length];
                teamShadeIdx[team]++;
            } else {
                color = PLAYER_COLORS[i % PLAYER_COLORS.length];
            }
            Map<KeyCode, Direction> keyMap = new HashMap<>();
            KeyCode itemUseKey = null;
            if (ctrlIdx < 0) {
                for (Map.Entry<Direction, KeyCode> kv : keyMappings.get(i).entrySet()) {
                    if (kv.getValue() != null) keyMap.put(kv.getValue(), kv.getKey());
                }
                itemUseKey = itemUseKeys.get(i);
            }
                configs.add(new PlayerConfig(name, team, color, ctrlIdx,
                    keyMap.isEmpty() ? null : keyMap, itemUseKey,
                    trailSkinSelections.get(i), playerSkinSelections.get(i), deathSoundSelections.get(i),
                    selectedSpeed.value(), selectedBotDifficulty));
        }

        try {
            Stage stage = (Stage) playerListBox.getScene().getWindow();
            MainController mc = SceneNavigator.navigateTo(
                    stage, "/com/morleman/microtron/Main.fxml");
            mc.startGame(stage, configs, matchMode, timedDurationSec, killTarget);
        } catch (IOException e) {
            LOG.log(Level.SEVERE, "Failed to start game", e);
        }
    }

    private void openKeyConfigDialog(int playerIndex) {
        if (keyConfigOverlay != null) return;
        String accent = PLAYER_COLORS[playerIndex % PLAYER_COLORS.length];
        Map<Direction, KeyCode> mapping = keyMappings.get(playerIndex);
        // Snapshot of original bindings so ESC can restore them
        Map<Direction, KeyCode> originalMapping = new EnumMap<>(mapping);
        KeyCode originalItemUseKey = itemUseKeys.get(playerIndex);

        StackPane overlay = new StackPane();
        overlay.setStyle("-fx-background-color: rgba(0, 0, 0, 0.88);");
        overlay.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        overlay.setFocusTraversable(true);

        VBox dialog = new VBox(14);
        dialog.setAlignment(Pos.CENTER_LEFT);
        dialog.setMaxWidth(460);
        dialog.setMaxHeight(340);
        dialog.setPadding(new Insets(28, 36, 28, 36));
        dialog.setStyle(
            "-fx-background-color: #050510; "
          + "-fx-border-color: " + accent + "; "
          + "-fx-border-width: 2; "
          + "-fx-border-radius: 4; "
          + "-fx-background-radius: 4;");

        Label title = new Label("TASTEN  \u2014  SPIELER " + (playerIndex + 1));
        title.setStyle(
            "-fx-font-size: 16px; "
          + "-fx-font-family: 'Courier New'; "
          + "-fx-font-weight: bold; "
          + "-fx-text-fill: " + accent + "; "
          + "-fx-effect: dropshadow(gaussian, " + accent + ", 4, 0.4, 0, 0);");
        dialog.getChildren().add(title);

        Region sep = new Region();
        sep.setPrefHeight(1);
        sep.setMaxWidth(Double.MAX_VALUE);
        sep.setStyle("-fx-background-color: " + accent + "44;");
        VBox.setMargin(sep, new Insets(2, 0, 6, 0));
        dialog.getChildren().add(sep);

        Direction[]            dirs      = {Direction.UP, Direction.DOWN, Direction.LEFT, Direction.RIGHT};
        String[]               dirLabels = {"\u25b2  HOCH", "\u25bc  RUNTER", "\u25c4  LINKS", "\u25ba  RECHTS"};
        Map<Direction, Button> keyBtnMap = new EnumMap<>(Direction.class);
        boolean[]              capturing    = {false};
        Direction[]            capturingDir = {null};   // Declared early so capture-closures below can reference it
        Label errorLabel = new Label();
        for (int d = 0; d < dirs.length; d++) {
            Direction dir = dirs[d];
            HBox rowBox = new HBox(16);
            rowBox.setAlignment(Pos.CENTER_LEFT);

            Label dirLabel = new Label(dirLabels[d]);
            dirLabel.setPrefWidth(120);
            dirLabel.setStyle(
                "-fx-font-size: 13px; "
              + "-fx-font-family: 'Courier New'; "
              + "-fx-font-weight: bold; "
              + "-fx-text-fill: #aaaaaa;");

            Button kb = new Button(keyName(mapping.get(dir)));
            kb.setPrefWidth(200);
            kb.setStyle(keyBindBtnStyle());
            kb.setOnAction(e -> {
                if (capturing[0]) return;
                capturing[0]    = true;
                capturingDir[0] = dir;
                kb.setText("[ TASTE DR\u00dcCKEN... ]");
                kb.setStyle(keyBindBtnStyleCapturing());
                errorLabel.setVisible(false);
                errorLabel.setManaged(false);
                overlay.requestFocus();
            });
            keyBtnMap.put(dir, kb);

            rowBox.getChildren().addAll(dirLabel, kb);
            dialog.getChildren().add(rowBox);
        }

        HBox itemRowBox = new HBox(16);
        itemRowBox.setAlignment(Pos.CENTER_LEFT);

        Label itemLabel = new Label("ITEM");
        itemLabel.setPrefWidth(120);
        itemLabel.setStyle(
            "-fx-font-size: 13px; "
          + "-fx-font-family: 'Courier New'; "
          + "-fx-font-weight: bold; "
          + "-fx-text-fill: #aaaaaa;");

        Button itemBtn = new Button(keyName(itemUseKeys.get(playerIndex)));
        itemBtn.setPrefWidth(200);
        itemBtn.setStyle(keyBindBtnStyle());
        boolean[] capturingItem = {false};
        itemBtn.setOnAction(e -> {
            if (capturingItem[0]) return;
            capturingItem[0] = true;
            itemBtn.setText("[ TASTE DR\u00dcCKEN... ]");
            itemBtn.setStyle(keyBindBtnStyleCapturing());
            errorLabel.setVisible(false);
            errorLabel.setManaged(false);
            overlay.requestFocus();
        });

        itemRowBox.getChildren().addAll(itemLabel, itemBtn);
        dialog.getChildren().add(itemRowBox);

        Region sep2 = new Region();
        sep2.setPrefHeight(1);
        sep2.setMaxWidth(Double.MAX_VALUE);
        sep2.setStyle("-fx-background-color: " + accent + "44;");
        VBox.setMargin(sep2, new Insets(6, 0, 2, 0));
        dialog.getChildren().add(sep2);

        errorLabel.setWrapText(true);
        errorLabel.setMaxWidth(400);
        errorLabel.setStyle("-fx-text-fill: #FF4444; -fx-font-family: 'Courier New'; -fx-font-size: 11px;");
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);
        dialog.getChildren().add(errorLabel);

        HBox bottomRow = new HBox(16);
        bottomRow.setAlignment(Pos.CENTER_RIGHT);

        Button resetBtn = new Button("STANDARD");
        resetBtn.setStyle(
            "-fx-background-color: #000000; "
          + "-fx-border-color: #555555; "
          + "-fx-border-width: 2; "
          + "-fx-border-radius: 2; "
          + "-fx-background-radius: 2; "
          + "-fx-text-fill: #aaaaaa; "
          + "-fx-font-family: 'Courier New'; "
          + "-fx-font-size: 12px; "
          + "-fx-cursor: hand;");
        resetBtn.setOnAction(e -> {
            capturing[0]    = false;
            capturingDir[0] = null;
            capturingItem[0] = false;
            mapping.clear();
            Map<KeyCode, Direction> defMap = InputManager.getDefaultKeyMapping(playerIndex);
            for (Map.Entry<KeyCode, Direction> entry : defMap.entrySet()) {
                mapping.put(entry.getValue(), entry.getKey());
            }
            for (Direction dir : dirs) {
                keyBtnMap.get(dir).setText(keyName(mapping.get(dir)));
                keyBtnMap.get(dir).setStyle(keyBindBtnStyle());
            }
            KeyCode defaultItemKey = DEFAULT_ITEM_KEYS[playerIndex % DEFAULT_ITEM_KEYS.length];
            itemUseKeys.set(playerIndex, defaultItemKey);
            itemBtn.setText(keyName(defaultItemKey));
            itemBtn.setStyle(keyBindBtnStyle());
            errorLabel.setVisible(false);
            errorLabel.setManaged(false);
        });

        Button okBtn = new Button("OK");
        okBtn.setStyle(
            "-fx-background-color: " + accent + "; "
          + "-fx-text-fill: #000000; "
          + "-fx-font-family: 'Courier New'; "
          + "-fx-font-size: 12px; "
          + "-fx-font-weight: bold; "
          + "-fx-border-color: " + accent + "; "
          + "-fx-border-width: 2; "
          + "-fx-border-radius: 2; "
          + "-fx-background-radius: 2; "
          + "-fx-cursor: hand; "
          + "-fx-effect: dropshadow(gaussian, " + accent + ", 6, 0.4, 0, 0);");

        bottomRow.getChildren().addAll(resetBtn, okBtn);
        dialog.getChildren().add(bottomRow);

        overlay.getChildren().add(dialog);

        // intercepts all key presses while dialog is open
        AtomicReference<EventHandler<KeyEvent>> handlerRef = new AtomicReference<>();
        handlerRef.set(event -> {
            if (!capturing[0] && !capturingItem[0]) {
                if (event.getCode() == KeyCode.ESCAPE) {
                    mapping.clear();
                    mapping.putAll(originalMapping);
                    itemUseKeys.set(playerIndex, originalItemUseKey);
                    closeKeyConfigDialog(overlay, handlerRef.get());
                }
                event.consume();
                return;
            }
            KeyCode code = event.getCode();
            if (code == KeyCode.ESCAPE) {
                if (capturing[0]) {
                    keyBtnMap.get(capturingDir[0]).setText(keyName(mapping.get(capturingDir[0])));
                    keyBtnMap.get(capturingDir[0]).setStyle(keyBindBtnStyle());
                    capturing[0]    = false;
                    capturingDir[0] = null;
                } else if (capturingItem[0]) {
                    itemBtn.setText(keyName(itemUseKeys.get(playerIndex)));
                    itemBtn.setStyle(keyBindBtnStyle());
                    capturingItem[0] = false;
                }
            } else if (capturing[0]) {
                for (Direction d : dirs) {
                    if (code.equals(mapping.get(d))) {
                        mapping.remove(d);
                        keyBtnMap.get(d).setText(keyName(null));
                        keyBtnMap.get(d).setStyle(keyBindBtnStyle());
                    }
                }
                mapping.put(capturingDir[0], code);
                keyBtnMap.get(capturingDir[0]).setText(keyName(code));
                keyBtnMap.get(capturingDir[0]).setStyle(keyBindBtnStyle());
                capturing[0]    = false;
                capturingDir[0] = null;
                errorLabel.setVisible(false);
                errorLabel.setManaged(false);
            } else if (capturingItem[0]) {
                itemUseKeys.set(playerIndex, code);
                itemBtn.setText(keyName(code));
                itemBtn.setStyle(keyBindBtnStyle());
                capturingItem[0] = false;
                errorLabel.setVisible(false);
                errorLabel.setManaged(false);
            }
            event.consume();
        });

        okBtn.setOnAction(e -> {
            resetKeyConflictStyles(dirs, keyBtnMap, itemBtn);
            List<String> conflicts = collectKeyBindingConflicts(playerIndex, dirs, mapping, keyBtnMap, itemBtn);
            if (!conflicts.isEmpty()) {
                errorLabel.setText("\u26A0 Bereits belegt: " + String.join(", ", conflicts));
                errorLabel.setVisible(true);
                errorLabel.setManaged(true);
            } else {
                closeKeyConfigDialog(overlay, handlerRef.get());
            }
        });

        rootPane.getChildren().add(overlay);
        keyConfigOverlay = overlay;
        rootPane.getScene().addEventFilter(KeyEvent.KEY_PRESSED, handlerRef.get());
        Platform.runLater(overlay::requestFocus);
    }

    private static void resetKeyConflictStyles(Direction[] dirs, Map<Direction, Button> keyBtnMap, Button itemBtn) {
        for (Direction d : dirs) {
            if (!keyBtnMap.get(d).getText().equals("[ TASTE DR\u00dcCKEN... ]")) {
                keyBtnMap.get(d).setStyle(keyBindBtnStyle());
            }
        }
        itemBtn.setStyle(keyBindBtnStyle());
    }

    private List<String> collectKeyBindingConflicts(
            int playerIndex,
            Direction[] dirs,
            Map<Direction, KeyCode> mapping,
            Map<Direction, Button> keyBtnMap,
            Button itemBtn) {
        List<String> conflicts = new ArrayList<>();
        KeyCode itemUseKeyCode = itemUseKeys.get(playerIndex);

        for (Direction d : dirs) {
            KeyCode code = mapping.get(d);
            if (code != null && code.equals(itemUseKeyCode)) {
                conflicts.add(itemUseKeyCode.getName() + " (bereits f\u00fcr Richtung verwendet)");
                keyBtnMap.get(d).setStyle(keyBindBtnStyleConflict());
                itemBtn.setStyle(keyBindBtnStyleConflict());
            }
        }

        for (Direction d : dirs) {
            KeyCode code = mapping.get(d);
            if (code == null) continue;
            for (int p = 0; p < MAX_PLAYERS; p++) {
                if (!isOtherActiveNonGamepadPlayer(playerIndex, p)) continue;
                if (keyMappings.get(p).containsValue(code)) {
                    conflicts.add(code.getName() + " (Spieler " + (p + 1) + ")");
                    keyBtnMap.get(d).setStyle(keyBindBtnStyleConflict());
                }
            }
        }

        for (int p = 0; p < MAX_PLAYERS; p++) {
            if (!isOtherActiveNonGamepadPlayer(playerIndex, p)) continue;
            if (keyMappings.get(p).containsValue(itemUseKeyCode)) {
                conflicts.add(itemUseKeyCode.getName() + " (Spieler " + (p + 1) + " Richtung)");
                itemBtn.setStyle(keyBindBtnStyleConflict());
            }
        }

        for (int p = 0; p < MAX_PLAYERS; p++) {
            if (!isOtherActiveNonGamepadPlayer(playerIndex, p)) continue;
            if (itemUseKeyCode.equals(itemUseKeys.get(p))) {
                conflicts.add(itemUseKeyCode.getName() + " (Spieler " + (p + 1) + " Item)");
                itemBtn.setStyle(keyBindBtnStyleConflict());
            }
        }

        return conflicts;
    }

    private boolean isOtherActiveNonGamepadPlayer(int sourcePlayerIndex, int targetPlayerIndex) {
        if (targetPlayerIndex == sourcePlayerIndex) return false;
        if (targetPlayerIndex >= playerCount) return false;
        return controllerIndex.get(targetPlayerIndex)[0] < 0;
    }

    private void closeKeyConfigDialog(StackPane overlay, EventHandler<KeyEvent> handler) {
        if (rootPane.getScene() != null) {
            rootPane.getScene().removeEventFilter(KeyEvent.KEY_PRESSED, handler);
        }
        rootPane.getChildren().remove(overlay);
        keyConfigOverlay = null;
    }

    private static String keyName(KeyCode code) {
        return code != null ? code.getName() : "\u2014";
    }

    private static String keyBindBtnStyle() {
        return "-fx-background-color: #000000; "
             + "-fx-border-color: #005555; "
             + "-fx-border-width: 1.5; "
             + "-fx-border-radius: 2; "
             + "-fx-background-radius: 2; "
             + "-fx-text-fill: #00FFFF; "
             + "-fx-font-family: 'Courier New'; "
             + "-fx-font-size: 13px; "
             + "-fx-cursor: hand;";
    }

    private static String keyBindBtnStyleConflict() {
        return "-fx-background-color: #110000; "
             + "-fx-border-color: #FF4444; "
             + "-fx-border-width: 2; "
             + "-fx-border-radius: 2; "
             + "-fx-background-radius: 2; "
             + "-fx-text-fill: #FF4444; "
             + "-fx-font-family: 'Courier New'; "
             + "-fx-font-size: 13px; "
             + "-fx-cursor: hand;";
    }

    private static String keyBindBtnStyleCapturing() {
        return "-fx-background-color: #001111; "
             + "-fx-border-color: #00FFFF; "
             + "-fx-border-width: 2; "
             + "-fx-border-radius: 2; "
             + "-fx-background-radius: 2; "
             + "-fx-text-fill: #00FFFF; "
             + "-fx-font-family: 'Courier New'; "
             + "-fx-font-size: 12px; "
             + "-fx-cursor: default; "
             + "-fx-effect: dropshadow(gaussian, #00FFFF, 6, 0.5, 0, 0);";
    }

    // again: really important
    private void checkAndManageSecretAudio() {
        boolean hasWitcherName = false;
        for (TextField nameField : nameFields) {
            String name = nameField.getText().trim();
            if (audioManager.isWitcherName(name)) {
                hasWitcherName = true;
            }
            if (hasWitcherName) break;
        }

        if (hasWitcherName) {
            audioManager.startIfNeeded();
        } else {
            audioManager.stopIfNeeded();
        }
    }

    private boolean containsLetterChange(String before, String after) {
        if (before.equals(after)) {
            return false;
        }
        return containsLetter(before) || containsLetter(after);
    }

    private boolean containsLetter(String value) {
        for (int i = 0; i < value.length(); i++) {
            if (Character.isLetter(value.charAt(i))) {
                return true;
            }
        }
        return false;
    }
}
