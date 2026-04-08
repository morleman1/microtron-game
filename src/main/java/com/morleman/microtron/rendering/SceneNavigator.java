package com.morleman.microtron.rendering;

import java.io.IOException;

import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

/**
 * Centralised helper for FXML-based scene transitions
 * Preserves window size and full-screen state across navigations
 */
public final class SceneNavigator {

    private SceneNavigator() {}

    @SuppressWarnings("unchecked")
    public static <T> T navigateTo(Stage stage, String fxmlResource) throws IOException {
        FXMLLoader loader = new FXMLLoader(SceneNavigator.class.getResource(fxmlResource));
        Parent root = loader.load();
        root.setStyle("-fx-background-color: black;");

        StackPane wrapper = new StackPane(root);
        ConsoleOverlay console = ConsoleOverlay.getInstance();
        wrapper.getChildren().add(console);
        StackPane.setAlignment(console, javafx.geometry.Pos.BOTTOM_LEFT);

        // Swap only the root — keeps the existing Scene/Stage intact and avoids
        // the resize flash caused by constructing and setting a whole new Scene
        stage.getScene().setRoot(wrapper);
        
        // Remove old filter to prevent duplicates
        stage.getScene().removeEventFilter(KeyEvent.ANY, console.getKeyEventHandler());
        stage.getScene().addEventFilter(KeyEvent.ANY, console.getKeyEventHandler());

        return (T) loader.getController();
    }
}
