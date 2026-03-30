package com.example.productivitybuddy.executor;

import com.example.productivitybuddy.config.AppConfig;
import com.example.productivitybuddy.main.DaemonThreadFactory;
import com.example.productivitybuddy.model.ProcessInfo;
import com.example.productivitybuddy.registry.ProcessRegistry;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Upravlja svim operacijama sa fajlovima asinhrono.
 * selfWriting flag sprečava WatcherService da reaguje
 * na izmene koje je sama aplikacija napravila.
 */
public class FileExecutorService {

    private static final FileExecutorService INSTANCE = new FileExecutorService();

    private final ExecutorService executor = Executors.newSingleThreadExecutor(
            new DaemonThreadFactory("FileExecutor-Thread")
    );
    private final ProcessRegistry registry = ProcessRegistry.getInstance();
    private final AppConfig config = AppConfig.getInstance();
    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private final ReentrantLock fileLock = new ReentrantLock();

    // Flag koji govori WatcherService-u da ignorišemo sopstveni upis
    private volatile boolean selfWriting = false;

    private FileExecutorService() {
    }

    public static FileExecutorService getInstance() {
        return INSTANCE;
    }

    public boolean isSelfWriting() {
        return selfWriting;
    }

    // =========================================================
    // SAVE
    // =========================================================

    public void saveAsync() {
        executor.submit(new Runnable() {
            @Override
            public void run() {
                saveToFile(config.getMappingFile());
            }
        });
    }

    public void saveToFileAsync(String filePath) {
        executor.submit(new Runnable() {
            @Override
            public void run() {
                saveToFile(filePath);
            }
        });
    }

    private void saveToFile(String filePath) {
        // Označavamo sopstveni upis samo za mapping fajl
        boolean isMappingFile = filePath.equals(
                new File(config.getMappingFile()).getAbsolutePath())
                || filePath.equals(config.getMappingFile());

        if (isMappingFile) {
            selfWriting = true;
        }

        fileLock.lock();
        try {
            List<ProcessInfo> allProcesses = registry.getAllProcesses();

            // Grupišemo po imenu i sumiramo vreme
            // (chrome ima više instanci sa različitim PID-ovima)
            Map<String, ProcessInfoDto> dtoMap = new LinkedHashMap<>();

            for (ProcessInfo processInfo : allProcesses) {
                processInfo.flushSessionTime();
                String name = processInfo.getOriginalName();

                if (dtoMap.containsKey(name)) {
                    // Već postoji — samo dodajemo vreme
                    ProcessInfoDto existing = dtoMap.get(name);
                    existing.totalTimeSeconds += processInfo.getTotalTimeSeconds();
                } else {
                    ProcessInfoDto dto = new ProcessInfoDto(
                            name,
                            processInfo.getAliasName(),
                            processInfo.getCategory(),
                            processInfo.isTrackingFrozen(),
                            processInfo.getTotalTimeSeconds()
                    );
                    dtoMap.put(name, dto);
                }
            }

            ProcessInfoListWrapper wrapper = new ProcessInfoListWrapper(
                    new ArrayList<>(dtoMap.values()));

            FileWriter writer = new FileWriter(filePath);
            gson.toJson(wrapper, writer);
            writer.flush();
            writer.close();

            System.out.println("Stanje sačuvano u: " + filePath);

        } catch (IOException e) {
            System.err.println("Greška pri čuvanju stanja: " + e.getMessage());
        } finally {
            fileLock.unlock();

            // Resetujemo selfWriting flag nakon što WatcherService
            // ima dovoljno vremena da detektuje i preskoči izmenu
            if (isMappingFile) {
                try {
                    Thread.sleep(500);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                selfWriting = false;
            }
        }
    }

    // =========================================================
    // LOAD
    // =========================================================

    public void loadFromFileAsync(String filePath) {
        executor.submit(new Runnable() {
            @Override
            public void run() {
                loadFromFile(filePath);
            }
        });
    }

    public void loadDefaultAsync() {
        executor.submit(new Runnable() {
            @Override
            public void run() {
                loadFromFile(config.getMappingFile());
            }
        });
    }

    private void loadFromFile(String filePath) {
        File file = new File(filePath);
        if (!file.exists()) {
            System.out.println("Fajl ne postoji: " + filePath
                    + " — počinjemo sa praznim stanjem.");
            return;
        }

        fileLock.lock();
        try {
            FileReader reader = new FileReader(filePath);
            ProcessInfoListWrapper wrapper = gson.fromJson(
                    reader, ProcessInfoListWrapper.class);
            reader.close();

            if (wrapper == null || wrapper.processes == null) {
                System.out.println("Fajl je prazan ili neispravan: " + filePath);
                return;
            }

            for (ProcessInfoDto dto : wrapper.processes) {
                if (dto.originalName == null) {
                    continue; // Preskačemo null unose
                }

                ProcessInfo existing = registry.getProcess(dto.originalName);

                if (existing != null) {
                    existing.setAliasName(dto.aliasName);
                    existing.setCategory(dto.category);
                    existing.setTotalTimeSeconds(dto.totalTimeSeconds);
                    existing.setTrackingFrozen(dto.isTrackingFreezed);

                    // Ažuriramo i deljene mape u registry-ju
                    registry.setCategoryForName(dto.originalName, dto.category);
                    if (dto.aliasName != null) {
                        registry.setAliasForName(dto.originalName, dto.aliasName);
                    }
                } else {
                    registry.addPendingMapping(dto.originalName, dto);
                    System.out.println("Pending mapping sačuvan za: "
                            + dto.originalName);
                }
            }

            System.out.println("Stanje učitano iz: " + filePath);

        } catch (IOException e) {
            System.err.println("Greška pri učitavanju stanja: " + e.getMessage());
        } finally {
            fileLock.unlock();
        }
    }

    // =========================================================
    // SNAPSHOT
    // =========================================================

    public void saveSnapshotAsync() {
        executor.submit(new Runnable() {
            @Override
            public void run() {
                saveSnapshot();
            }
        });
    }

    private void saveSnapshot() {
        String timestamp = LocalDateTime.now()
                .format(DateTimeFormatter.ofPattern("yyyy_MM_dd_HH_mm_ss"));
        String fileName = "snapshot_" + timestamp + ".csv";

        fileLock.lock();
        try {
            FileWriter writer = new FileWriter(fileName);

            writer.write("timestamp,pid,process_name,cpu_usage,"
                    + "ram_usage,category,alias_name\n");

            String isoTimestamp = LocalDateTime.now()
                    .format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'"));

            // Grupišemo po imenu za snapshot
            Map<String, ProcessInfo> byName = new LinkedHashMap<>();
            Map<String, Long> totalTime = new LinkedHashMap<>();

            List<ProcessInfo> allProcesses = registry.getAllProcesses();
            for (ProcessInfo p : allProcesses) {
                String name = p.getOriginalName();
                if (!byName.containsKey(name)) {
                    byName.put(name, p);
                    totalTime.put(name, p.getAccumulatedTimeSeconds());
                } else {
                    totalTime.put(name,
                            totalTime.get(name) + p.getAccumulatedTimeSeconds());
                }
            }

            for (String name : byName.keySet()) {
                ProcessInfo p = byName.get(name);
                String line = isoTimestamp + ","
                        + p.getPid() + ","
                        + name + ","
                        + String.format("%.2f", p.getCpuUsage()) + ","
                        + p.getRamUsageMB() + ","
                        + p.getCategory() + ","
                        + p.getAliasName() + "\n";
                writer.write(line);
            }

            writer.flush();
            writer.close();

            System.out.println("Snapshot sačuvan: " + fileName);

        } catch (IOException e) {
            System.err.println("Greška pri čuvanju snapshot-a: " + e.getMessage());
        } finally {
            fileLock.unlock();
        }
    }

    // =========================================================
    // SHUTDOWN
    // =========================================================

    public void shutdownAndWait() {
        executor.shutdown();
        try {
            boolean finished = executor.awaitTermination(30, TimeUnit.SECONDS);
            if (finished) {
                System.out.println("FileExecutorService uredno završio.");
            } else {
                System.err.println("FileExecutorService nije završio u roku!");
            }
        } catch (InterruptedException e) {
            System.err.println("Čekanje prekinuto: " + e.getMessage());
            Thread.currentThread().interrupt();
        }
    }
}