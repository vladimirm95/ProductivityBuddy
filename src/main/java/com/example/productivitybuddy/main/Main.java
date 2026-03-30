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
    // Scheduler za periodične CSV snapshot-ove
    private ScheduledExecutorService snapshotScheduler;


    @Override
    public void start(Stage primaryStage) throws Exception {

        instance = this;
        // =====================================================
        // KORAK 1: Učitavamo konfiguraciju
        // =====================================================
        AppConfig.getInstance().load();

        // =====================================================
        // KORAK 2: Učitavamo process_info.json ako postoji
        // =====================================================
        // Pokušavamo da učitamo sačuvano stanje iz prethodne sesije.
        // Skener još nije pokrenut pa će se podaci primeniti
        // čim skener popuni registry.
        // Zbog toga loadDefaultAsync() pozivamo POSLE skenera — vidi ispod.

        // =====================================================
        // KORAK 3: Pokrećemo skener (ForkJoinPool)
        // =====================================================
        ScannerService.getInstance().start();

        // Kratko čekamo da skener popuni registry pre učitavanja JSON-a
        // (bez ovoga load ne bi imao na šta da primeni podatke)
        try {
            Thread.sleep(AppConfig.getInstance().getMonitorIntervalMs() + 500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        // =====================================================
        // KORAK 4: Učitavamo sačuvano stanje iz JSON-a
        // =====================================================
        FileExecutorService.getInstance().loadDefaultAsync();

        // =====================================================
        // KORAK 5: Pokrećemo WatcherService
        // =====================================================
        WatcherService.getInstance().start();

        // =====================================================
        // KORAK 6: Pokrećemo AnalyticsService
        // =====================================================
        AnalyticsService.getInstance().start();

        // =====================================================
        // KORAK 7: Pokrećemo periodični snapshot scheduler
        // =====================================================
        int snapshotIntervalSeconds = AppConfig.getInstance().getSnapshotIntervalSeconds();
        snapshotScheduler = Executors.newSingleThreadScheduledExecutor(
                new DaemonThreadFactory("Snapshot-Scheduler")
        );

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

        // =====================================================
        // KORAK 8: Prikazujemo glavni prozor
        // =====================================================
        FXMLLoader loader = new FXMLLoader(
                getClass().getResource("/fxml/MainChartView.fxml")
        );
        Scene scene = new Scene(loader.load());
        primaryStage.setTitle("Productivity Buddy");
        primaryStage.setScene(scene);
        primaryStage.show();

        // =====================================================
        // KORAK 9: Definišemo šta se dešava kada korisnik
        //          klikne X (zatvori prozor)
        // =====================================================
        primaryStage.setOnCloseRequest(event -> {
            // Sprečavamo trenutno zatvaranje — čekamo graceful shutdown
            event.consume();
            performShutdown(primaryStage);
        });

        System.out.println("Productivity Buddy pokrenut.");
    }

    /**
     * Graceful shutdown — poziva se kada korisnik klikne X ili Shutdown dugme.
     *
     * Redosled je važan:
     *   1. Zaustavljamo servise koji prikupljaju podatke
     *   2. Upisujemo finalno stanje na disk
     *   3. Čekamo da upis završi
     *   4. Gasimo aplikaciju
     */
    public void performShutdown(Stage stage) {
        System.out.println("Shutdown pokrenut...");

        // Pokretamo shutdown u posebnoj niti da ne blokiramo UI
        Thread shutdownThread = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    // 1. Zaustavljamo skener — ne prikupljamo više podatke
                    ScannerService.getInstance().stop();

                    // 2. Zaustavljamo watcher — ne reagujemo više na izmene fajla
                    WatcherService.getInstance().stop();

                    // 3. Zaustavljamo analytics — ne računamo više statistiku
                    AnalyticsService.getInstance().stop();

                    // 4. Zaustavljamo periodični snapshot scheduler
                    if (snapshotScheduler != null) {
                        snapshotScheduler.shutdown();
                    }

                    // 5. Upisujemo finalno stanje u process_info.json
                    // flushSessionTime() se poziva unutar saveAsync()
                    FileExecutorService.getInstance().saveAsync();

                    // 6. Čekamo da FileExecutorService završi upis
                    // (shutdown() + awaitTermination() — NE shutdownNow())
                    FileExecutorService.getInstance().shutdownAndWait();

                    System.out.println("Shutdown završen. Doviđenja!");

                } catch (Exception e) {
                    System.err.println("Greška tokom shutdown-a: " + e.getMessage());
                } finally {
                    // 7. Gasimo JavaFX aplikaciju iz UI niti
                    Platform.runLater(new Runnable() {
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

    /**
     * Ulazna tačka programa.
     * Launcher klasa je potrebna zbog JavaFX modularnog sistema.
     */
    public static void main(String[] args) {
        launch(args);
    }
}