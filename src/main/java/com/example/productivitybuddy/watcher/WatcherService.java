package com.example.productivitybuddy.watcher;

import com.example.productivitybuddy.config.AppConfig;
import com.example.productivitybuddy.executor.FileExecutorService;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.util.concurrent.TimeUnit;

/**
 * Prati izmene u process_info.json fajlu u realnom vremenu.
 * Ignorišemo izmene koje je aplikacija sama napravila (selfWriting flag).
 */
public class WatcherService {

    private static final WatcherService INSTANCE = new WatcherService();

    private final AppConfig config = AppConfig.getInstance();
    private final FileExecutorService fileExecutorService =
            FileExecutorService.getInstance();

    private Thread watcherThread;
    private volatile boolean running = false;

    private WatcherService() {
    }

    public static WatcherService getInstance() {
        return INSTANCE;
    }

    public void start() {
        running = true;

        watcherThread = new Thread(new Runnable() {
            @Override
            public void run() {
                watchFile();
            }
        });

        watcherThread.setDaemon(true);
        watcherThread.setName("WatcherService-Thread");
        watcherThread.start();

        System.out.println("WatcherService pokrenut. Prati: "
                + config.getMappingFile());
    }

    private void watchFile() {
        String mappingFilePath = config.getMappingFile();
        Path filePath = Paths.get(mappingFilePath).toAbsolutePath();
        Path directoryPath = filePath.getParent();

        if (directoryPath == null) {
            System.err.println("WatcherService: ne mogu odrediti direktorijum.");
            return;
        }

        String watchedFileName = filePath.getFileName().toString();
        WatchService watchService = null;

        try {
            watchService = FileSystems.getDefault().newWatchService();

            directoryPath.register(
                    watchService,
                    StandardWatchEventKinds.ENTRY_MODIFY
            );

            System.out.println("WatcherService prati direktorijum: "
                    + directoryPath);

            while (running) {
                WatchKey watchKey;

                try {
                    watchKey = watchService.poll(1, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    System.out.println("WatcherService prekinut.");
                    Thread.currentThread().interrupt();
                    break;
                }

                if (watchKey == null) {
                    continue;
                }

                for (WatchEvent<?> event : watchKey.pollEvents()) {
                    WatchEvent.Kind<?> eventKind = event.kind();

                    if (eventKind == StandardWatchEventKinds.OVERFLOW) {
                        continue;
                    }

                    WatchEvent<Path> pathEvent = (WatchEvent<Path>) event;
                    String changedFileName = pathEvent.context()
                            .getFileName().toString();

                    if (changedFileName.equals(watchedFileName)) {
                        System.out.println("WatcherService: detektovana izmena u "
                                + watchedFileName);
                        handleFileChanged();
                    }
                }

                boolean valid = watchKey.reset();
                if (!valid) {
                    System.err.println("WatcherService: WatchKey više nije validan.");
                    break;
                }
            }

        } catch (IOException e) {
            System.err.println("WatcherService greška: " + e.getMessage());
        } finally {
            if (watchService != null) {
                try {
                    watchService.close();
                } catch (IOException e) {
                    System.err.println("WatcherService: greška pri zatvaranju: "
                            + e.getMessage());
                }
            }
            System.out.println("WatcherService zaustavljen.");
        }
    }

    private void handleFileChanged() {
        try {
            Thread.sleep(200);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        // Ignorišemo izmene koje je sama aplikacija napravila
        if (fileExecutorService.isSelfWriting()) {
            System.out.println("WatcherService: ignorišemo sopstveni upis.");
            return;
        }

        fileExecutorService.loadFromFileAsync(config.getMappingFile());
    }

    public void stop() {
        running = false;
        if (watcherThread != null) {
            watcherThread.interrupt();
        }
        System.out.println("WatcherService zaustavlja se...");
    }
}