package com.example.productivitybuddy.main;

import com.example.productivitybuddy.analytics.AnalyticsService;
import com.example.productivitybuddy.config.AppConfig;
import com.example.productivitybuddy.executor.FileExecutorService;
import com.example.productivitybuddy.scanner.ScannerService;
import com.example.productivitybuddy.watcher.WatcherService;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class Main extends Application {

    private static Main instance;

    private ScheduledExecutorService snapshotScheduler;

    @Override
    public void start(Stage primaryStage) throws Exception {

        instance = this;

        AppConfig.getInstance().load();

        ScannerService.getInstance().start();

        //cekaj!
        try {
            Thread.sleep(AppConfig.getInstance().getMonitorIntervalMs() + 500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        //ucitavanje stanja iz json
        FileExecutorService.getInstance().loadDefaultAsync();

        WatcherService.getInstance().start();
        AnalyticsService.getInstance().start();

        int snapshotIntervalSeconds = AppConfig.getInstance().getSnapshotIntervalSeconds();
        snapshotScheduler = Executors.newSingleThreadScheduledExecutor();

        snapshotScheduler.scheduleAtFixedRate(
                new Runnable() {
                    @Override
                    public void run() {
                        AnalyticsService.getInstance().triggerPeriodicSnapshot();
                    }
                },
                snapshotIntervalSeconds,  // prvi snapshot tek nakon prvog intervala
                snapshotIntervalSeconds,
                TimeUnit.SECONDS
        );
        //mainview
        FXMLLoader loader = new FXMLLoader(
                getClass().getResource("/fxml/MainChartView.fxml")
        );
        Scene scene = new Scene(loader.load());
        primaryStage.setTitle("Productivity Buddy");
        primaryStage.setScene(scene);
        primaryStage.show();

        primaryStage.setOnCloseRequest(event -> {
            // spreci trenutno zatvaranje
            event.consume();
            performShutdown(primaryStage);
        });

    }

    public void performShutdown(Stage stage) {

        Thread shutdownThread = new Thread(new Runnable() {
            @Override
            public void run() {
                try {

                    ScannerService.getInstance().stop();
                    WatcherService.getInstance().stop();
                    AnalyticsService.getInstance().stop();

                    if (snapshotScheduler != null) {
                        snapshotScheduler.shutdown();
                    }

                    // Upisujemo finalno stanje u process_info.json
                    FileExecutorService.getInstance().saveAsync();

                    // Čekamo da FileExecutorService završi upis
                    // (shutdown() + awaitTermination() — NE shutdownNow())
                    FileExecutorService.getInstance().shutdownAndWait();

                    System.out.println("Dovidjenja!");

                } catch (Exception e) {
                    System.err.println("Greska tokom shutdown: " + e.getMessage());
                } finally {

                    Platform.runLater(new Runnable() { //gasenje
                        @Override
                        public void run() {
                            Platform.exit();
                        }
                    });
                }
            }
        });

        shutdownThread.setName("Shutdown-Thread");
        shutdownThread.start();
    }
    public static Main getInstance() {
        return instance;
    }

    public static void main(String[] args) {
        launch(args);
    }
}