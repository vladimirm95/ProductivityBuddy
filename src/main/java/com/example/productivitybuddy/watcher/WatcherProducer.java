package com.example.productivitybuddy.watcher;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

//izmena -stavlja u queue
public class WatcherProducer implements Runnable {

    private final BlockingQueue<Path> queue;
    private final Path directoryPath;
    private final String watchedFileName;
    private volatile boolean running = true;

    public WatcherProducer(BlockingQueue<Path> queue,
                           Path directoryPath,
                           String watchedFileName) {
        this.queue = queue;
        this.directoryPath = directoryPath;
        this.watchedFileName = watchedFileName;
    }

    @Override
    public void run() {
        WatchService watchService = null;

        try {
            watchService = FileSystems.getDefault().newWatchService();
            directoryPath.register(watchService, StandardWatchEventKinds.ENTRY_MODIFY);

            System.out.println("WatcherProducer prati direktorijum: " + directoryPath);

            while (running) {
                WatchKey watchKey;
                try {
                    // poll sa timeout — omogućava proveru running flaga
                    watchKey = watchService.poll(1, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }

                if (watchKey == null) continue;

                for (WatchEvent<?> event : watchKey.pollEvents()) {
                    if (event.kind() == StandardWatchEventKinds.OVERFLOW) continue;

                    WatchEvent<Path> pathEvent = (WatchEvent<Path>) event;
                    Path changedPath = pathEvent.context();

                    // Filtriramo — samo process_info.json
                    if (changedPath.getFileName().toString().equals(watchedFileName)) {
                        System.out.println("WatcherProducer: detektovana izmena u "
                                + watchedFileName);

                        // offer() ne blokira ako je queue pun — samo preskačemo
                        boolean added = queue.offer(directoryPath.resolve(changedPath));
                        if (!added) {
                            System.out.println("WatcherProducer: queue pun, preskačemo event.");
                        }
                    }
                }

                boolean valid = watchKey.reset();
                if (!valid) {
                    System.err.println("WatcherProducer: WatchKey više nije validan.");
                    break;
                }
            }

        } catch (IOException e) {
            System.err.println("WatcherProducer greška: " + e.getMessage());
        } finally {
            if (watchService != null) {
                try {
                    watchService.close();
                } catch (IOException e) {
                    System.err.println("WatcherProducer: greška pri zatvaranju: "
                            + e.getMessage());
                }
            }
            System.out.println("WatcherProducer zaustavljen.");
        }
    }

    public void stop() {
        running = false;
    }
}