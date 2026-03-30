package com.example.productivitybuddy.main;

import com.example.productivitybuddy.analytics.AnalyticsService;
import com.example.productivitybuddy.config.AppConfig;
import com.example.productivitybuddy.executor.FileExecutorService;
import com.example.productivitybuddy.model.ProcessInfo;
import com.example.productivitybuddy.registry.ProcessRegistry;
import com.example.productivitybuddy.scanner.ScannerService;
import com.example.productivitybuddy.watcher.WatcherService;

import java.util.List;
import java.util.Map;

/**
 * Privremena klasa za testiranje pozadinske logike bez JavaFX-a.
 * Obriši je kada kreneš na UI deo.
 */
public class TestRunner {

    public static void main(String[] args) throws InterruptedException {

        System.out.println("======================================");
        System.out.println("  PRODUCTIVITY BUDDY - TEST RUNNER");
        System.out.println("======================================\n");

        // -----------------------------------------------
        // TEST 1: AppConfig
        // -----------------------------------------------
        System.out.println("--- TEST 1: AppConfig ---");
        AppConfig config = AppConfig.getInstance();
        config.load();

        System.out.println("monitor.interval = " + config.getMonitorIntervalMs() + " ms");
        System.out.println("mapping.file     = " + config.getMappingFile());
        System.out.println("snapshot.interval= " + config.getSnapshotIntervalSeconds() + " s");
        System.out.println("fixed times      = " + config.getFixedSnapshotTimes());
        System.out.println("✓ AppConfig OK\n");

        // -----------------------------------------------
        // TEST 2: ScannerService — punjenje registry-ja
        // -----------------------------------------------
        System.out.println("--- TEST 2: ScannerService ---");
        ScannerService.getInstance().start();

        // Čekamo jedan interval da skener popuni registry
        int waitMs = config.getMonitorIntervalMs() + 1000;
        System.out.println("Čekamo " + waitMs + "ms da skener popuni registry...");
        Thread.sleep(waitMs);

        ProcessRegistry registry = ProcessRegistry.getInstance();
        int processCount = registry.getProcessCount();
        System.out.println("Broj procesa u registry-ju: " + processCount);

        if (processCount > 0) {
            System.out.println("Prvih 5 procesa:");
            List<ProcessInfo> all = registry.getAllProcesses();
            int shown = 0;
            for (ProcessInfo p : all) {
                if (shown >= 5) break;
                System.out.println("  PID=" + p.getPid()
                        + " | " + p.getOriginalName()
                        + " | CPU=" + String.format("%.1f", p.getCpuUsage()) + "%"
                        + " | RAM=" + p.getRamUsageMB() + "MB"
                        + " | kat=" + p.getCategory());
                shown++;
            }
            System.out.println("✓ ScannerService OK\n");
        } else {
            System.out.println("✗ Registry je prazan — proveri OSHI zavisnost!\n");
        }

        // -----------------------------------------------
        // TEST 3: Ručno postavljamo kategorije za test
        // -----------------------------------------------
        System.out.println("--- TEST 3: Kategorije (ručno) ---");
        List<ProcessInfo> allProcesses = registry.getAllProcesses();

        // Prvom procesu dajemo Work, drugom Fun, trećem Other
        if (allProcesses.size() >= 1) {
            allProcesses.get(0).setCategory("Work");
            allProcesses.get(0).setAliasName("TestWork");
            System.out.println("Work -> " + allProcesses.get(0).getOriginalName());
        }
        if (allProcesses.size() >= 2) {
            allProcesses.get(1).setCategory("Fun");
            allProcesses.get(1).setAliasName("TestFun");
            System.out.println("Fun  -> " + allProcesses.get(1).getOriginalName());
        }
        if (allProcesses.size() >= 3) {
            allProcesses.get(2).setCategory("Other");
            System.out.println("Other-> " + allProcesses.get(2).getOriginalName());
        }
        System.out.println("✓ Kategorije postavljene\n");

        // -----------------------------------------------
        // TEST 4: AnalyticsService
        // -----------------------------------------------
        System.out.println("--- TEST 4: AnalyticsService ---");
        AnalyticsService.getInstance().start();

        System.out.println("Čekamo 3s da analitika izračuna...");
        Thread.sleep(3000);

        Map<String, Long> timeByCategory = AnalyticsService.getInstance().getTimeByCategory();
        System.out.println("Vreme po kategorijama:");
        for (Map.Entry<String, Long> entry : timeByCategory.entrySet()) {
            System.out.println("  " + entry.getKey() + " -> " + entry.getValue() + "s");
        }

        List<ProcessInfo> top10 = AnalyticsService.getInstance().getTop10Processes();
        System.out.println("Top 10 procesa po vremenu:");
        for (int i = 0; i < top10.size(); i++) {
            ProcessInfo p = top10.get(i);
            System.out.println("  " + (i + 1) + ". " + p.getOriginalName()
                    + " -> " + p.getAccumulatedTimeSeconds() + "s");
        }
        System.out.println("✓ AnalyticsService OK\n");

        // -----------------------------------------------
        // TEST 5: FileExecutorService — Save
        // -----------------------------------------------
        System.out.println("--- TEST 5: FileExecutorService (Save) ---");
        FileExecutorService.getInstance().saveAsync();
        Thread.sleep(2000);
        System.out.println("Proveri da li je nastao process_info.json u root direktorijumu.");
        System.out.println("✓ Save pokrenut\n");

        // -----------------------------------------------
        // TEST 6: WatcherService
        // -----------------------------------------------
        System.out.println("--- TEST 6: WatcherService ---");
        WatcherService.getInstance().start();
        System.out.println("WatcherService pokrenut.");
        System.out.println("Ručno izmeni process_info.json i sačuvaj — trebalo bi da vidiš poruku.");
        System.out.println("Čekamo 15s...");
        Thread.sleep(15000);
        System.out.println("✓ WatcherService test završen\n");

        // -----------------------------------------------
        // TEST 7: Snapshot
        // -----------------------------------------------
        System.out.println("--- TEST 7: CSV Snapshot ---");
        FileExecutorService.getInstance().saveSnapshotAsync();
        Thread.sleep(2000);
        System.out.println("Proveri da li je nastao snapshot_*.csv fajl.");
        System.out.println("✓ Snapshot pokrenut\n");

        // -----------------------------------------------
        // TEST 8: Graceful Shutdown
        // -----------------------------------------------
        System.out.println("--- TEST 8: Graceful Shutdown ---");
        ScannerService.getInstance().stop();
        WatcherService.getInstance().stop();
        AnalyticsService.getInstance().stop();
        FileExecutorService.getInstance().saveAsync();
        FileExecutorService.getInstance().shutdownAndWait();
        System.out.println("✓ Shutdown OK\n");

        System.out.println("======================================");
        System.out.println("  SVI TESTOVI ZAVRŠENI");
        System.out.println("======================================");
    }
}