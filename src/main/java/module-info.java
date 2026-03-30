module com.example.productivitybuddy {
    requires javafx.controls;
    requires javafx.fxml;
    requires com.github.oshi;
    requires com.google.gson;


    opens com.example.productivitybuddy.main to javafx.graphics;
    opens com.example.productivitybuddy.ui to javafx.fxml;


    exports com.example.productivitybuddy.main;
    exports com.example.productivitybuddy.model;
    exports com.example.productivitybuddy.registry;
    exports com.example.productivitybuddy.scanner;
    exports com.example.productivitybuddy.analytics;
    exports com.example.productivitybuddy.executor;
    exports com.example.productivitybuddy.watcher;
    exports com.example.productivitybuddy.config;
    exports com.example.productivitybuddy.ui;
}