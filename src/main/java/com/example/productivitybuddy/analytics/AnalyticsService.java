package com.example.productivitybuddy.analytics;

import com.example.productivitybuddy.config.AppConfig;
import com.example.productivitybuddy.executor.FileExecutorService;
import com.example.productivitybuddy.main.DaemonThreadFactory;
import com.example.productivitybuddy.model.ProcessInfo;
import com.example.productivitybuddy.registry.ProcessRegistry;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Pozadinska nit koja periodično računa statistiku i okida snapshot-ove.
 */
public class AnalyticsService {

    private static final AnalyticsService INSTANCE = new AnalyticsService();

    private ScheduledExecutorService scheduler;

    private final ProcessRegistry registry = ProcessRegistry.getInstance();
    private final AppConfig config = AppConfig.getInstance();
    private final FileExecutorService fileExecutorService =
            FileExecutorService.getInstance();

    private final ConcurrentHashMap<String, Long> timeByCategory =
            new ConcurrentHashMap<>();
    private volatile List<ProcessInfo> top10Processes = new ArrayList<>();

    private final ConcurrentHashMap<LocalTime, Boolean> firedSnapshots =
            new ConcurrentHashMap<>();
    private LocalTime lastCheckedMinute = null;

    private AnalyticsService() {
    }

    public static AnalyticsService getInstance() {
        return INSTANCE;
    }

    public void start() {
        scheduler = Executors.newSingleThreadScheduledExecutor(
                new DaemonThreadFactory("AnalyticsService-Scheduler")
        );

        scheduler.scheduleAtFixedRate(
                new Runnable() {
                    @Override
                    public void run() {
                        runAnalytics();
                    }
                },
                0, 1, TimeUnit.SECONDS
        );

        System.out.println("AnalyticsService pokrenut.");
    }

    private void runAnalytics() {
        try {
            List<ProcessInfo> allProcesses = registry.getAllProcesses();
            aggregateTimeByCategory(allProcesses);
            updateTop10(allProcesses);
            checkFixedSnapshotTimes();
        } catch (Exception e) {
            System.err.println("Greška u AnalyticsService: " + e.getMessage());
        }
    }

    // =========================================================
    // AGREGACIJA PO KATEGORIJAMA
    // =========================================================

    private void aggregateTimeByCategory(List<ProcessInfo> allProcesses) {
        Map<String, Long> tempMap = new HashMap<>();

        for (ProcessInfo processInfo : allProcesses) {
            String category = processInfo.getCategory();
            long timeSeconds = processInfo.getAccumulatedTimeSeconds();

            if (tempMap.containsKey(category)) {
                tempMap.put(category, tempMap.get(category) + timeSeconds);
            } else {
                tempMap.put(category, timeSeconds);
            }
        }

        timeByCategory.clear();
        timeByCategory.putAll(tempMap);
    }

    // =========================================================
    // TOP 10 — bez Uncategorized, grupisano po imenu
    // =========================================================

    private void updateTop10(List<ProcessInfo> allProcesses) {
        Map<String, Long> timeByName = new HashMap<>();
        Map<String, ProcessInfo> representativeByName = new HashMap<>();

        for (ProcessInfo processInfo : allProcesses) {
            // Preskačemo Uncategorized u Top 10
            if (processInfo.getCategory().equals("Uncategorized")) {
                continue;
            }

            String name = processInfo.getOriginalName();
            long time = processInfo.getAccumulatedTimeSeconds();

            if (timeByName.containsKey(name)) {
                timeByName.put(name, timeByName.get(name) + time);
            } else {
                timeByName.put(name, time);
                representativeByName.put(name, processInfo);
            }
        }

        List<ProcessInfo> aggregated =
                new ArrayList<>(representativeByName.values());

        Collections.sort(aggregated, new Comparator<ProcessInfo>() {
            @Override
            public int compare(ProcessInfo first, ProcessInfo second) {
                long firstTime = timeByName.getOrDefault(
                        first.getOriginalName(), 0L);
                long secondTime = timeByName.getOrDefault(
                        second.getOriginalName(), 0L);
                return Long.compare(secondTime, firstTime);
            }
        });

        int limit = Math.min(10, aggregated.size());
        top10Processes = new ArrayList<>(aggregated.subList(0, limit));
    }

    // =========================================================
    // FIKSNI SNAPSHOT TERMINI
    // =========================================================

    private void checkFixedSnapshotTimes() {
        LocalTime now = LocalTime.now().withNano(0);

        // Resetujemo fired mapa svake minute
        LocalTime currentMinute = now.withSecond(0);
        if (lastCheckedMinute == null
                || !currentMinute.equals(lastCheckedMinute)) {
            firedSnapshots.clear();
            lastCheckedMinute = currentMinute;
        }

        List<LocalTime> fixedTimes = config.getFixedSnapshotTimes();

        for (LocalTime fixedTime : fixedTimes) {
            LocalTime fixedTimeNoNano = fixedTime.withNano(0);

            // Proveravamo u opsegu ±2 sekunde zbog mogućeg kašnjenja schedulera
            boolean timeMatches = !now.isBefore(fixedTimeNoNano)
                    && now.isBefore(fixedTimeNoNano.plusSeconds(2));

            if (timeMatches && !firedSnapshots.containsKey(fixedTimeNoNano)) {
                System.out.println("Fiksni snapshot termin: " + fixedTimeNoNano);
                fileExecutorService.saveSnapshotAsync();
                firedSnapshots.put(fixedTimeNoNano, true);
            }
        }
    }

    // =========================================================
    // PERIODIČNI SNAPSHOT
    // =========================================================

    public void triggerPeriodicSnapshot() {
        System.out.println("Periodični snapshot okidan.");
        fileExecutorService.saveSnapshotAsync();
    }

    // =========================================================
    // GETTERI
    // =========================================================

    public Map<String, Long> getTimeByCategory() {
        return new HashMap<>(timeByCategory);
    }

    public List<ProcessInfo> getTop10Processes() {
        return new ArrayList<>(top10Processes);
    }

    public long getTimeForCategory(String category) {
        return timeByCategory.getOrDefault(category, 0L);
    }

    public void stop() {
        if (scheduler != null) {
            scheduler.shutdown();
        }
        System.out.println("AnalyticsService zaustavljen.");
    }
}