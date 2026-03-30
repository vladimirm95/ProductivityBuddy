package com.example.productivitybuddy.config;

import java.io.FileInputStream;
import java.io.IOException;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * Učitava i čuva konfiguraciju iz config.properties fajla.
 * Singleton - jedna instanca za celu aplikaciju.
 */
public class AppConfig {

    private static final AppConfig INSTANCE = new AppConfig();

    private static final String CONFIG_FILE = "config.properties";
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm:ss");

    // Vrednosti iz config.properties
    private int monitorIntervalMs;       // monitor.interval (u milisekundama)
    private String mappingFile;          // mapping.file
    private int snapshotIntervalSeconds; // snapshot.interval (u sekundama)
    private List<LocalTime> fixedSnapshotTimes = new ArrayList<>(); // snapshot.fixed_time_X

    private AppConfig() {

    }

    public static AppConfig getInstance() {
        return INSTANCE;
    }

    /**
     * Čita config.properties i popunjava polja.
     * Poziva se jednom pri pokretanju aplikacije.
     */
    public void load() {
        Properties properties = new Properties();

        try {
            FileInputStream fileInputStream = new FileInputStream(CONFIG_FILE);
            properties.load(fileInputStream);
            fileInputStream.close();
        } catch (IOException e) {
            System.err.println("Nije moguće učitati config.properties: " + e.getMessage());
            System.err.println("Koristiće se podrazumevane vrednosti.");
            loadDefaults();
            return;
        }

        // Čitanje osnovnih vrednosti
        monitorIntervalMs = Integer.parseInt(properties.getProperty("monitor.interval", "3000"));
        mappingFile = properties.getProperty("mapping.file", "process_info.json");
        snapshotIntervalSeconds = Integer.parseInt(properties.getProperty("snapshot.interval", "60"));

        // Čitanje fiksnih vremena za snapshot (snapshot.fixed_time_1, snapshot.fixed_time_2, ...)
        fixedSnapshotTimes.clear();
        int index = 1;
        while (true) {
            String key = "snapshot.fixed_time_" + index;
            String value = properties.getProperty(key);

            if (value == null) {
                // Nema više fiksnih vremena
                break;
            }

            try {
                LocalTime time = LocalTime.parse(value.trim(), TIME_FORMATTER);
                fixedSnapshotTimes.add(time);
                System.out.println("Učitano fiksno vreme za snapshot: " + time);
            } catch (Exception e) {
                System.err.println("Loš format vremena za " + key + ": " + value);
            }

            index++;
        }

        System.out.println("Konfiguracija učitana:");
        System.out.println("  monitor.interval = " + monitorIntervalMs + " ms");
        System.out.println("  mapping.file     = " + mappingFile);
        System.out.println("  snapshot.interval= " + snapshotIntervalSeconds + " s");
        System.out.println("  fiksna vremena   = " + fixedSnapshotTimes);
    }

    /**
     * Podrazumevane vrednosti ako config.properties ne postoji.
     */
    private void loadDefaults() {
        monitorIntervalMs = 3000;
        mappingFile = "process_info.json";
        snapshotIntervalSeconds = 60;
        fixedSnapshotTimes = new ArrayList<>();
    }


    public int getMonitorIntervalMs() {
        return monitorIntervalMs;
    }

    public String getMappingFile() {
        return mappingFile;
    }

    public int getSnapshotIntervalSeconds() {
        return snapshotIntervalSeconds;
    }

    public List<LocalTime> getFixedSnapshotTimes() {
        return fixedSnapshotTimes;
    }
}