package com.morleman.microtron.rendering;

import java.util.LinkedList;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.VBox;

public class ConsoleOverlay extends VBox {
    private static ConsoleOverlay instance;
    private final VBox historyBox;
    private final TextField inputField;
    private final LinkedList<String> history = new LinkedList<>();
    
    private ConsoleOverlay() {
        this.setAlignment(Pos.BOTTOM_LEFT);
        this.setPickOnBounds(false);
        this.setVisible(false);
        this.setPadding(new Insets(10));
        this.setStyle("-fx-background-color: rgba(0, 0, 0, 0.7);"); // Semi-transparent black background
        this.setMaxHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        this.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        this.setMaxWidth(Double.MAX_VALUE);

        historyBox = new VBox(5);
        historyBox.setAlignment(Pos.BOTTOM_LEFT);

        inputField = new TextField();
        inputField.setStyle("-fx-background-color: transparent; -fx-text-fill: white; -fx-font-family: monospace;");
        inputField.setPromptText("Enter command...");
        
        inputField.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                String cmd = inputField.getText().trim();
                if (!cmd.isEmpty()) {
                    processCommand(cmd);
                    inputField.clear();
                }
                e.consume();
            } else if (e.getCode() == KeyCode.ESCAPE) {
                hideConsole();
                e.consume();
            }
        });

        this.getChildren().addAll(historyBox, inputField);
    }

    public static ConsoleOverlay getInstance() {
        if (instance == null) {
            instance = new ConsoleOverlay();
        }
        return instance;
    }

    private final javafx.event.EventHandler<KeyEvent> keyEventHandler = this::processKeyEventWrapper;

    public javafx.event.EventHandler<KeyEvent> getKeyEventHandler() {
        return keyEventHandler;
    }
    
    private long lastTriggerMs = 0;

    public void processKeyEventWrapper(KeyEvent e) {
        if (isTriggerKey(e)) {
            // Never insert the trigger character into the command field
            e.consume();

            // '^' only opens the console. Closing is ESC-only
            if (!this.isVisible() && shouldAcceptTrigger()) {
                showConsole();
            }
            return;
        }

        if (this.isVisible() && e.getEventType() == KeyEvent.KEY_PRESSED && e.getCode() == KeyCode.ESCAPE) {
            hideConsole();
            e.consume();
            return;
        }

        // Keep text input stable even if another node temporarily steals focus.
        if (this.isVisible() && !inputField.isFocused() && e.getEventType() == KeyEvent.KEY_PRESSED) {
            Platform.runLater(inputField::requestFocus);
        }
    }

    private boolean isTriggerKey(KeyEvent e) {
        if (e.getEventType() == KeyEvent.KEY_PRESSED) {
            KeyCode code = e.getCode();
            return code == KeyCode.DEAD_CIRCUMFLEX || code == KeyCode.CIRCUMFLEX || code == KeyCode.BACK_QUOTE || "^".equals(e.getText());
        } else if (e.getEventType() == KeyEvent.KEY_TYPED) {
            return "^".equals(e.getCharacter());
        }
        return false;
    }

    private boolean shouldAcceptTrigger() {
        long now = System.currentTimeMillis();
        if (now - lastTriggerMs < 200) {
            return false;
        }
        lastTriggerMs = now;
        return true;
    }

    private void showConsole() {
        this.setVisible(true);
        this.toFront();
        Platform.runLater(() -> {
            inputField.requestFocus();
            inputField.positionCaret(inputField.getText().length());
        });
    }

    private void hideConsole() {
        this.setVisible(false);
    }

    public boolean isVisibleAndReady() {
        return this.isVisible();
    }

    private void processCommand(String cmd) {
        String response = "Unknown command: " + cmd;
        if (cmd.equalsIgnoreCase("help")) {
            response = "Available commands: help, /give money <amount>";
        } else if (cmd.toLowerCase().startsWith("/give money ")) {
            try {
                int amount = Integer.parseInt(cmd.substring(12).trim());
                com.morleman.microtron.data.SaveManager.getInstance().addCoins(amount);
                response = "Added " + amount + " coins. New balance: " + com.morleman.microtron.data.SaveManager.getInstance().getCoins();
            } catch (NumberFormatException e) {
                response = "Invalid amount. Usage: /give money <amount>";
            }
        }
        
        addHistory("> " + cmd);
        addHistory(response);
    }

    private void addHistory(String entry) {
        history.addLast(entry);
        if (history.size() > 10) { // Keep 5 commands + 5 responses = 10 items
            history.removeFirst();
        }
        updateHistoryView();
    }

    private void updateHistoryView() {
        historyBox.getChildren().clear();
        for (String line : history) {
            Label lbl = new Label(line);
            lbl.setStyle("-fx-text-fill: lightgray; -fx-font-family: monospace;");
            historyBox.getChildren().add(lbl);
        }
    }
}
