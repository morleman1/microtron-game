package com.morleman.microtron.rendering;

import java.io.IOException;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.stage.Stage;


public class GameWindowFXML extends Application {
    @Override
    public void start(Stage stage){
        try {
            // Open the startup screen first for a premium feel
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/com/morleman/microtron/Startup.fxml"));
            Parent root = loader.load();
            StackPane wrapper = new StackPane(root);
            ConsoleOverlay console = ConsoleOverlay.getInstance();
            wrapper.getChildren().add(console);
            StackPane.setAlignment(console, javafx.geometry.Pos.BOTTOM_LEFT);
            Scene scene = new Scene(wrapper, Color.BLACK);
            scene.addEventFilter(javafx.scene.input.KeyEvent.ANY, console.getKeyEventHandler());
            stage.setScene(scene);

            try {
                Image applicationIcon = new Image(
                    Objects.requireNonNull(getClass().getResourceAsStream("/assets/img/appIcon.png")));
                stage.getIcons().add(applicationIcon);
            } catch (Exception iconEx) {
                Logger.getLogger(getClass().getName()).log(Level.WARNING, "App icon not found", iconEx);
            }

            // Disable default ESC as fullscreen-exit key
            stage.setFullScreenExitHint("");
            stage.setFullScreenExitKeyCombination(KeyCombination.NO_MATCH);
            stage.setTitle("MicroTron");
            stage.show();
            stage.setFullScreen(true);
        } catch(IOException e) {
            Logger.getLogger(getClass().getName()).log(Level.SEVERE, "Failed to initialize lobby", e);
        }
    }
}
