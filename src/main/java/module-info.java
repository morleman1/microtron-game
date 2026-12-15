@SuppressWarnings("requires-automatic")
module com.morleman.microtron {
    requires transitive javafx.controls;
    requires javafx.fxml;
    requires transitive javafx.graphics;
    requires javafx.media;
    requires java.logging;
    requires jinput;

    opens com.morleman.microtron to javafx.fxml;
    exports com.morleman.microtron;

    exports com.morleman.microtron.controllers;
    opens com.morleman.microtron.controllers to javafx.fxml;

    // Needed for reflective JUnit test discovery/execution in JPMS runtimes
    // that do not inherit Maven Surefire --add-opens arguments.
    opens com.morleman.microtron.catalog;
    opens com.morleman.microtron.data;
    exports com.morleman.microtron.game;
    opens com.morleman.microtron.game;
    exports com.morleman.microtron.input;
    opens com.morleman.microtron.input;
    exports com.morleman.microtron.items;
    opens com.morleman.microtron.items;
    exports com.morleman.microtron.models;
    opens com.morleman.microtron.models;
    exports com.morleman.microtron.rendering;
    opens com.morleman.microtron.rendering;
}