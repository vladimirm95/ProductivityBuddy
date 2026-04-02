package com.example.productivitybuddy.config;

import java.io.FileInputStream;
import java.io.IOException;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

public class AppConfig {

    private static final AppConfig INSTANCE = new AppConfig();

    private static final String CONFIG_FILE = "config.properties";
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm:ss");


    private int monitorIntervalMs;
    private String mappingFile;
    private int snapshotIntervalSeconds;
    private List<LocalTime> fixedSnapshotTimes = new ArrayList<>();

    private AppConfig() {

    }

    public static AppConfig getInstance() {
        return INSTANCE;
    }

    public void load() {
        Properties properties = new Properties();

        try {
            FileInputStream fileInputStream = new FileInputStream(CONFIG_FILE);
            properties.load(fileInputStream);
            fileInputStream.close();
        } catch (IOException e) {
            System.err.println("nemoguce ucitati config-properties: " + e.getMessage());
            return;
        }

        monitorIntervalMs = Integer.parseInt(properties.getProperty("monitor.interval", "3000"));
        mappingFile = properties.getProperty("mapping.file", "process_info.json");
        snapshotIntervalSeconds = Integer.parseInt(properties.getProperty("snapshot.interval", "60"));


        fixedSnapshotTimes.clear();
        int index = 1;
        while (true) {
            String key = "snapshot.fixed_time_" + index;
            String value = properties.getProperty(key);

            if (value == null) {
                // Nema fiksnih vremena
                break;
            }

            try {
                LocalTime time = LocalTime.parse(value.trim(), TIME_FORMATTER);
                fixedSnapshotTimes.add(time);
                System.out.println("Ucitano fiksno vreme za snapshot: " + time);
            } catch (Exception e) {
                System.err.println("Los format vremena za " + key + ": " + value);
            }

            index++;
        }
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