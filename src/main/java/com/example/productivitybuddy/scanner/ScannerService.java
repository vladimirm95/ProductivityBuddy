package com.example.productivitybuddy.scanner;

import com.example.productivitybuddy.config.AppConfig;
import com.example.productivitybuddy.main.DaemonThreadFactory;
import com.example.productivitybuddy.model.ProcessInfo;
import com.example.productivitybuddy.registry.ProcessRegistry;
import oshi.SystemInfo;
import oshi.software.os.OSProcess;
import oshi.software.os.OperatingSystem;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Periodično skenira sve aktivne procese koristeći OSHI i ForkJoinPool.
 * Nakon skeniranja, čisti procese koji su se ugasili iz registry-ja.
 */
public class ScannerService {

    private static final ScannerService INSTANCE = new ScannerService();

    private ForkJoinPool forkJoinPool;
    private ScheduledExecutorService scheduler;

    private final ProcessRegistry registry = ProcessRegistry.getInstance();
    private final AppConfig config = AppConfig.getInstance();

    private final SystemInfo systemInfo = new SystemInfo();
    private final OperatingSystem operatingSystem = systemInfo.getOperatingSystem();

    private ScannerService() {
    }

    public static ScannerService getInstance() {
        return INSTANCE;
    }

    public void start() {
        forkJoinPool = new ForkJoinPool();
        scheduler = Executors.newSingleThreadScheduledExecutor(
                new DaemonThreadFactory("ScannerService-Scheduler")
        );

        int intervalMs = config.getMonitorIntervalMs();

        scheduler.scheduleAtFixedRate(
                new Runnable() {
                    @Override
                    public void run() {
                        runScan();
                    }
                },
                0,
                intervalMs,
                TimeUnit.MILLISECONDS
        );

        System.out.println("ScannerService pokrenut. Interval: " + intervalMs + " ms");
    }

    private void runScan() {
        try {
            List<OSProcess> currentProcessList = operatingSystem.getProcesses();

            if (currentProcessList == null || currentProcessList.isEmpty()) {
                return;
            }

            ProcessScanTask rootTask = new ProcessScanTask(
                    currentProcessList, 0,
                    currentProcessList.size(), operatingSystem
            );
            forkJoinPool.invoke(rootTask);

            removeDeadProcesses(currentProcessList);

        } catch (Exception e) {
            System.err.println("Greška tokom skeniranja: " + e.getMessage());
        }
    }

    /**
     * Uklanja iz registry-ja procese koji više nisu aktivni.
     * Poredi po "ime_pid" ključu — ispravno radi sa višestrukim
     * instancama istog procesa (chrome, svchost itd.)
     */
    private void removeDeadProcesses(List<OSProcess> activeProcesses) {
        // Skupljamo aktivne "ime_pid" parove
        Set<String> activeKeys = new HashSet<>();
        for (OSProcess osProcess : activeProcesses) {
            if (osProcess != null && osProcess.getName() != null) {
                String key = osProcess.getName() + "_" + osProcess.getProcessID();
                activeKeys.add(key);
            }
        }

        // Brišemo iz registry-ja sve koji nisu u aktivnoj listi
        // Radimo na kopiji da ne bismo dobili ConcurrentModificationException
        List<ProcessInfo> allRegistered = registry.getAllProcesses();
        for (ProcessInfo processInfo : allRegistered) {
            String key = processInfo.getOriginalName() + "_" + processInfo.getPid();
            if (!activeKeys.contains(key)) {
                registry.removeProcess(
                        processInfo.getOriginalName(),
                        processInfo.getPid()
                );
                System.out.println("Proces uklonjen: "
                        + processInfo.getOriginalName()
                        + " PID=" + processInfo.getPid());
            }
        }
    }

    public void stop() {
        if (scheduler != null) {
            scheduler.shutdown();
        }
        if (forkJoinPool != null) {
            forkJoinPool.shutdown();
        }
        System.out.println("ScannerService zaustavljen.");
    }
}